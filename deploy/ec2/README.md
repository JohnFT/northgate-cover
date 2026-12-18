# Desplegar en una EC2, paso a paso

Toda la aplicación corre en **una sola máquina EC2** con Docker Compose: PostgreSQL, RabbitMQ, Redis, Mailpit, los dos backends y el frontend. Es la misma pila que la vista previa local, pero las imágenes vienen de ECR, el registro de imágenes de AWS. Solo el frontend es público, en el puerto 80.

| Pieza | Para qué | Costo aproximado al mes (us-east-1) |
| --- | --- | --- |
| EC2 `t4g.medium` (2 vCPU ARM, 4 GB) | Ejecuta todos los contenedores | USD 24,5 encendida 24/7 |
| Disco gp3 de 20 GB | Sistema, imágenes y datos | USD 1,6 |
| IP elástica | Dirección fija | USD 3,7 |
| ECR | Guarda las imágenes | ~USD 0,10 |
| **Total** | | **~USD 30**, o ~USD 5 si la apagas cuando no la usas |

**Limitaciones de este despliegue**
- Funciona por HTTP sin cifrar: úsalo solo con datos ficticios.
- No hay alta disponibilidad: si la máquina cae, la aplicación cae.
- Los correos no salen a Internet. Los captura Mailpit y los ves por un túnel SSH.

Archivos de esta carpeta:

| Archivo | Dónde se ejecuta | Qué hace |
| --- | --- | --- |
| `compose.yaml` | Servidor | Define los 7 contenedores |
| `user-data.sh` | Servidor, solo en el primer arranque | Instala Docker y Compose |
| `make-env.sh` | Servidor, una vez | Crea `.env` con la versión, la URL y secretos nuevos |
| `update.sh` | Servidor | Inicia sesión en ECR, descarga las imágenes y arranca o actualiza |
| `ec2-trust-policy.json` | Tu Mac, paso 4 | Permite que la EC2 use un rol de IAM |
| `../aws/push-images.sh` | Tu Mac | Construye las imágenes y las sube a ECR |

Ejecuta todos los comandos desde la raíz del repositorio y **en la misma terminal**: cada paso guarda valores en variables (`$SG`, `$IP`...) que usan los pasos siguientes. Si cierras la terminal, el paso 13 explica cómo recuperarlas.

---

## Paso 1. Usuario IAM para la CLI

Las claves de la cuenta root lo controlan todo. Mejor trabajar con un usuario propio.

1. Entra a la consola con root y ve a **IAM → Users → Create user**. Nombre: `deployer`.
2. En **Permissions**, elige *Attach policies directly* y marca `AdministratorAccess`.
3. Abre el usuario y ve a **Security credentials → Create access key → Command Line Interface (CLI)**. Copia el *Access key* y el *Secret*.
4. En tu Mac:
   ```sh
   aws configure --profile deployer      # pega las dos claves; región us-east-1; formato json
   export AWS_PROFILE=deployer AWS_REGION=us-east-1
   aws sts get-caller-identity           # debe mostrar ...:user/deployer, no :root
   ```
5. Ve a **IAM → Security credentials** de root: borra sus access keys y activa **MFA**.

> Las variables `export` duran lo que dura la terminal. En una terminal nueva, repite la línea `export AWS_PROFILE=...`.

## Paso 2. Alerta de presupuesto

Es gratis y avisa por correo si el gasto se dispara.

Ve a **Billing and Cost Management → Budgets → Create budget → Use a template → Monthly cost budget**. Pon USD 40 y tu correo, y crea el presupuesto.

## Paso 3. Construir y subir las imágenes a ECR

La `t4g` usa procesador ARM, igual que tu Mac, así que las imágenes se compilan nativas, sin emulación.

```sh
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock   # Docker de Colima
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh
```

El script crea los repositorios `northgate-*` en ECR, compila las tres imágenes (tarda unos minutos) y las sube con la **etiqueta del commit actual**. Guarda los dos valores para los pasos siguientes:

```sh
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
REGISTRY=$ACCOUNT.dkr.ecr.$AWS_REGION.amazonaws.com
TAG=$(git rev-parse --short HEAD)
echo "$REGISTRY  $TAG"
```

## Paso 4. Rol de la máquina (leer ECR sin claves)

La EC2 necesita permiso para descargar imágenes. En vez de copiar claves al servidor, le asignas un **rol**:

```sh
aws iam create-role --role-name northgate-ec2 \
  --assume-role-policy-document file://deploy/ec2/ec2-trust-policy.json
aws iam attach-role-policy --role-name northgate-ec2 \
  --policy-arn arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly
aws iam create-instance-profile --instance-profile-name northgate-ec2
aws iam add-role-to-instance-profile --instance-profile-name northgate-ec2 --role-name northgate-ec2
```

`ec2-trust-policy.json` dice que este rol solo lo pueden usar máquinas EC2. La política adjunta solo permite *leer* ECR.

## Paso 5. Clave SSH

```sh
aws ec2 create-key-pair --key-name northgate --key-type ed25519 \
  --query KeyMaterial --output text > ~/.ssh/northgate.pem
chmod 400 ~/.ssh/northgate.pem
```

AWS guarda la parte pública y tú la privada (`~/.ssh/northgate.pem`). No se puede volver a descargar: no la pierdas.

## Paso 6. Firewall (security group)

```sh
VPC=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
SG=$(aws ec2 create-security-group --group-name northgate --description "Northgate web + SSH" \
  --vpc-id "$VPC" --query GroupId --output text)
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 80 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
```

El puerto 80 (la web) queda abierto a todos. El 22 (SSH) solo a tu IP actual. Si tu IP cambia, el paso 13 explica cómo actualizarla.

## Paso 7. Crear la máquina

```sh
INSTANCE=$(aws ec2 run-instances \
  --image-id resolve:ssm:/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64 \
  --instance-type t4g.medium \
  --key-name northgate \
  --security-group-ids "$SG" \
  --iam-instance-profile Name=northgate-ec2 \
  --user-data file://deploy/ec2/user-data.sh \
  --block-device-mappings 'DeviceName=/dev/xvda,Ebs={VolumeSize=20,VolumeType=gp3,Encrypted=true}' \
  --metadata-options HttpTokens=required \
  --tag-specifications 'ResourceType=instance,Tags=[{Key=Name,Value=northgate}]' \
  --query 'Instances[0].InstanceId' --output text)
aws ec2 wait instance-running --instance-ids "$INSTANCE" && echo "$INSTANCE running"
```

- **image-id**: la última imagen de Amazon Linux 2023 para ARM.
- **user-data**: `user-data.sh` instala Docker en el primer arranque.
- **Disco**: 20 GB cifrados.
- **HttpTokens=required**: activa IMDSv2, la forma segura de que la máquina obtenga las credenciales de su rol.

> Si falla con *"The specified instance profile does not exist"*, espera 10 segundos y repítelo: IAM tarda un poco en propagar el rol del paso 4.

## Paso 8. IP fija

```sh
ALLOC=$(aws ec2 allocate-address --query AllocationId --output text)
aws ec2 associate-address --instance-id "$INSTANCE" --allocation-id "$ALLOC"
IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
echo "http://$IP"
```

Sin IP elástica, la dirección cambiaría cada vez que apagas y enciendes la máquina.

## Paso 9. Copiar los archivos al servidor

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cloud-init status --wait'   # espera a que termine user-data.sh
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml deploy/ec2/make-env.sh deploy/ec2/update.sh \
  ec2-user@$IP:northgate/
```

La primera vez SSH pregunta si confías en el servidor: responde `yes`. Si responde *Connection refused*, la máquina aún está arrancando: espera 30 segundos y repite.

## Paso 10. Primer arranque

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP \
  "cd northgate && sh make-env.sh $REGISTRY $TAG http://$IP && sh update.sh"
```

- `make-env.sh` crea `~/northgate/.env` en el servidor con la versión (`TAG`), la URL pública y **secretos nuevos y distintos de los locales**: contraseñas, `JWT_SECRET`, `SIMPLE_JWT_SECRET`, `BFF_SESSION_SECRET` y `BFF_SERVICE_KEY`. Ese archivo solo existe en el servidor.
- `update.sh` inicia sesión en ECR con el rol de la máquina, descarga las imágenes y arranca todo. Espera hasta que los 7 servicios están sanos, unos 2 minutos.

## Paso 11. Probar

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'grep ADMIN_PASSWORD northgate/.env'
open "http://$IP/login"
```

Entra con el usuario `admin` (o `admin@northgate.test`) y esa contraseña.

**Correos (Mailpit)**: abre un túnel y, mientras siga abierto, visita http://127.0.0.1:8025.

```sh
ssh -i ~/.ssh/northgate.pem -N -L 8025:127.0.0.1:8025 ec2-user@$IP
```

---

## Paso 12. Uso diario

**Publicar una versión nueva** (después de hacer commit):

```sh
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh $(git rev-parse --short HEAD)"
```

`update.sh <tag>` cambia `TAG` en el `.env` del servidor y reinicia solo lo que cambió. Para volver a la versión anterior, ejecútalo con la etiqueta anterior.

Si cambias `compose.yaml` o algún script, vuelve a copiarlos con el `scp` del paso 9 antes de ejecutar `update.sh`.

**Ver estado y logs:**

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose ps'
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose logs --tail 80 backend'
```

**Apagar para ahorrar.** Mientras está apagada solo pagas el disco y la IP, ~USD 5 al mes. Al encenderla, los contenedores arrancan solos.

```sh
aws ec2 stop-instances --instance-ids "$INSTANCE"
aws ec2 start-instances --instance-ids "$INSTANCE"
```

**Copia de la base de datos**, guardada en tu Mac:

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP \
  'cd northgate && docker compose exec -T postgres pg_dump -U northgate northgate' > northgate-$(date +%F).sql
```

## Paso 13. Si cerraste la terminal

```sh
export AWS_PROFILE=deployer AWS_REGION=us-east-1
INSTANCE=$(aws ec2 describe-instances --filters Name=tag:Name,Values=northgate Name=instance-state-name,Values=running,stopped \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)
ALLOC=$(aws ec2 describe-addresses --filters Name=instance-id,Values=$INSTANCE --query 'Addresses[0].AllocationId' --output text)
IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)
```

Si SSH deja de responder porque cambió tu IP, cambia la regla del puerto 22:

```sh
aws ec2 revoke-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"   # la IP anterior, si la conoces
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
```

## Paso 14. Borrar todo

Ejecuta los comandos en este orden. **Se pierden los datos**: haz antes la copia del paso 12 si la necesitas.

```sh
aws ec2 terminate-instances --instance-ids "$INSTANCE"
aws ec2 wait instance-terminated --instance-ids "$INSTANCE"
aws ec2 release-address --allocation-id "$ALLOC"
aws ec2 delete-security-group --group-id "$SG"
aws ec2 delete-key-pair --key-name northgate && rm -f ~/.ssh/northgate.pem
aws iam remove-role-from-instance-profile --instance-profile-name northgate-ec2 --role-name northgate-ec2
aws iam delete-instance-profile --instance-profile-name northgate-ec2
aws iam detach-role-policy --role-name northgate-ec2 \
  --policy-arn arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly
aws iam delete-role --role-name northgate-ec2
for r in backend simple-backend frontend; do aws ecr delete-repository --repository-name northgate-$r --force; done
```

Comprueba en **Billing → Bills** al mes siguiente que ya no hay cargos.

## Siguiente paso: dominio y HTTPS

Con un dominio, pon delante un proxy con certificado gratuito (por ejemplo, Caddy en la misma máquina). Después cambia `PUBLIC_URL` a `https://...`, quita los `"false"` de las cookies en `compose.yaml` y abre el puerto 443. Para producción con alta disponibilidad, consulta [../aws/README.md](../aws/README.md) (ECS Fargate).
