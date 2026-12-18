# Desplegar en una EC2, paso a paso

Esta guía sube la aplicación completa a **una sola máquina de AWS** `t4g.small` por unos **USD 17 al mes**. En el plan gratuito (Free plan) ese costo sale de los créditos de la cuenta, así que no pagas nada. Cada paso trae cuatro partes:

- **Qué hace**: explicado en una frase.
- **Comando**: cópialo tal cual.
- **Qué verás**: un ejemplo de la salida, con valores inventados. Tus IDs serán distintos.
- **Si falla**: los errores típicos.

## Cómo queda

```
                 Internet
                    │  http://54.210.33.17   (IP fija, paso 8)
                    ▼
 ┌──────── EC2 t4g.small (2 GB + 2 GB swap, ARM) ──────┐
 │  firewall: solo puerto 80 (web) y 22 (SSH, tu IP)   │
 │                                                     │
 │   frontend :80 ──► backend ──┐                      │
 │   (Angular + BFF)  simple-backend ──► postgres      │
 │        │                     └──────► rabbitmq      │
 │        ├──► redis (sesiones)                        │
 │        └──► mailpit (correos, solo por túnel SSH)   │
 └─────────────────────────────────────────────────────┘
                    ▲  descarga las imágenes
                    │
             ECR (registro de imágenes) ◄── tu Mac sube las imágenes (paso 3)
```

| Pieza | Costo aproximado al mes (us-east-1) |
| --- | --- |
| EC2 `t4g.small`, encendida 24/7 | USD 12,3 |
| Disco de 20 GB | USD 1,6 |
| IP fija (elástica) | USD 3,7 |
| ECR (imágenes) | ~USD 0,10 |

**Plan gratuito de AWS (Free plan).** En el Free plan solo se pueden crear tipos de instancia de la lista *free-tier eligible*. Los gastos se descuentan de los créditos (USD 100–200) hasta que se acaban o vence el plan. Para ver tus créditos y la fecha de vencimiento:

```sh
aws freetier get-account-plan-state --query '[accountPlanType,accountPlanRemainingCredits.amount,accountPlanExpirationDate]'
```

```
["FREE", 144.95, "2027-02-17T19:54:23+00:00"]
```

Antes de que venza, AWS avisa por correo: puedes pasar al plan de pago o borrar todo (paso 14).

**¿Por qué `t4g.small`?** Es la mayor máquina ARM permitida en el Free plan. Probada con esta pila, usa unos 1,1 GB de sus 2 GB: los límites de memoria de `compose.yaml` y 2 GB de swap le dan margen. Las máquinas x86 más grandes del Free plan (`c7i-flex.large`) obligarían a recompilar las imágenes para x86, y el Docker de Colima no puede hacerlo. Si pasas al plan de pago, puedes usar `t4g.medium` (4 GB) cambiando solo `--instance-type` en el paso 7.

**Limitaciones:**
- Funciona por HTTP sin cifrar: usa solo datos ficticios.
- Si la máquina cae, la aplicación cae.
- Los correos no salen a Internet: Mailpit los captura.

## Antes de empezar

- Abre **una sola terminal** en la raíz del repositorio y haz todo ahí. Cada paso guarda valores en variables que usan los siguientes.
- Si cierras la terminal, el paso 13 explica cómo recuperarlas.
- Para comprobar el valor de una variable: `echo $IP`.

| Variable | Ejemplo | La crea el paso |
| --- | --- | --- |
| `AWS_PROFILE` / `AWS_REGION` | `deployer` / `us-east-1` | 1 |
| `REGISTRY` | `123456789012.dkr.ecr.us-east-1.amazonaws.com` | 3 |
| `TAG` | `21bbad9` (el commit actual) | 3 |
| `SG` | `sg-0a1b2c3d4e5f67890` | 6 |
| `MY_IP` | `181.52.10.7` (tu IP de casa) | 6 |
| `INSTANCE` | `i-0123456789abcdef0` | 7 |
| `ALLOC` / `IP` | `eipalloc-0abc...` / `54.210.33.17` | 8 |

Progreso:

- [ ] 1. Usuario IAM
- [ ] 2. Alerta de presupuesto
- [ ] 3. Imágenes en ECR
- [ ] 4. Rol de la máquina
- [ ] 5. Clave SSH
- [ ] 6. Firewall
- [ ] 7. Crear la máquina
- [ ] 8. IP fija
- [ ] 9. Copiar archivos
- [ ] 10. Arrancar
- [ ] 11. Probar

---

## Paso 1. Usuario IAM para la CLI

**Qué hace:** crea un usuario `deployer` para trabajar sin usar las claves de root, que lo controlan todo.

1. En la consola (con root), ve a **IAM → Users → Create user**.
   - User name: `deployer`.
   - No marques *Provide user access to the AWS Management Console*: solo usará la CLI.
2. En **Permissions options**, elige **Attach policies directly**, busca y marca `AdministratorAccess`, y pulsa **Next → Create user**.
3. Abre el usuario y ve a **Security credentials → Create access key**.
   - Use case: **Command Line Interface (CLI)**. Marca la casilla de confirmación.
   - Description tag: por ejemplo `CLI en mi Mac - despliegue Northgate EC2 - 2026-12-18`.
   - Copia el **Access key** y el **Secret access key**. El secret solo se muestra una vez.
4. En la terminal:

```sh
aws configure --profile deployer
```

**Qué verás.** Rellena las cuatro preguntas:

```
AWS Access Key ID [None]: AKIA4XXXXXXXXXXXXXXX          ← pega el Access key
AWS Secret Access Key [None]: wJalrXXXXXXXXXXXXXXXXXXXX  ← pega el Secret
Default region name [None]: us-east-1
Default output format [None]: json
```

Después activa el perfil y comprueba quién eres:

```sh
export AWS_PROFILE=deployer AWS_REGION=us-east-1
aws sts get-caller-identity
```

```json
{
    "UserId": "AIDA4XXXXXXXXXXXXXXXX",
    "Account": "123456789012",
    "Arn": "arn:aws:iam::123456789012:user/deployer"
}
```

El `Arn` debe terminar en **`user/deployer`**. Si termina en `:root`, falta el `export`.

5. Vuelve a la consola: en **IAM → Security credentials** de root, borra sus *access keys* y activa **MFA**.

**Si falla:** *"The config profile (deployer) could not be found"* indica que el `aws configure` no se completó. Repítelo.

## Paso 2. Alerta de presupuesto

**Qué hace:** te avisa por correo si el gasto pasa de USD 40. Es gratis.

En la consola: **Billing and Cost Management → Budgets → Create budget**.

- Plantilla: **Use a template → Monthly cost budget**.
- Budget amount: `40`.
- Email recipients: tu correo.

Pulsa **Create budget**.

## Paso 3. Construir y subir las imágenes

**Qué hace:** compila backend, backend simple y frontend en tu Mac y los sube a ECR, el registro privado de imágenes de AWS. La máquina los descargará de ahí.

```sh
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh
```

**Qué verás.** Tarda de 5 a 10 minutos la primera vez y termina así:

```
Login Succeeded
...
Successfully tagged 123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-backend:21bbad9
The push refers to repository [123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-backend]
21bbad9: digest: sha256:4f1c... size: 1785
...  (lo mismo para simple-backend y frontend)
Pushed tag 21bbad9 to 123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-{backend,simple-backend,frontend}
Registry: 123456789012.dkr.ecr.us-east-1.amazonaws.com  Tag: 21bbad9  Platform: linux/arm64
```

Guarda esos dos valores en variables:

```sh
REGISTRY=$(aws sts get-caller-identity --query Account --output text).dkr.ecr.$AWS_REGION.amazonaws.com
TAG=$(git rev-parse --short HEAD)
echo "$REGISTRY  $TAG"
```

**Si falla:**
- *"Cannot connect to the Docker daemon"*: Colima no está corriendo. Ejecuta `colima start`.
- *"Unable to locate credentials"*: falta el `export AWS_PROFILE=...` del paso 1.

## Paso 4. Rol de la máquina

**Qué hace:** da a la EC2 permiso para **leer** ECR sin copiar claves al servidor. El archivo `ec2-trust-policy.json` dice que solo las máquinas EC2 pueden usar este rol.

```sh
aws iam create-role --role-name northgate-ec2 \
  --assume-role-policy-document file://deploy/ec2/ec2-trust-policy.json
aws iam attach-role-policy --role-name northgate-ec2 \
  --policy-arn arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly
aws iam create-instance-profile --instance-profile-name northgate-ec2
aws iam add-role-to-instance-profile --instance-profile-name northgate-ec2 --role-name northgate-ec2
```

**Qué verás:**
- `create-role` y `create-instance-profile` muestran un JSON con `"RoleName": "northgate-ec2"`. Pulsa `q` si se queda en un visor.
- `attach-role-policy` y `add-role-to-instance-profile` **no muestran nada**. Eso es correcto.

**Si falla:** *"EntityAlreadyExists"* significa que ya lo creaste antes. Sigue al siguiente comando.

## Paso 5. Clave SSH

**Qué hace:** crea la llave para entrar a la máquina. AWS guarda la parte pública y tú la privada.

```sh
aws ec2 create-key-pair --key-name northgate --key-type ed25519 \
  --query KeyMaterial --output text > ~/.ssh/northgate.pem
chmod 400 ~/.ssh/northgate.pem
head -1 ~/.ssh/northgate.pem
```

**Qué verás:**

```
-----BEGIN OPENSSH PRIVATE KEY-----
```

Esa clave no se puede volver a descargar: no borres `~/.ssh/northgate.pem`.

## Paso 6. Firewall (security group)

**Qué hace:** abre el puerto 80 (la web) a todo el mundo y el 22 (SSH) solo a tu IP.

```sh
VPC=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
SG=$(aws ec2 create-security-group --group-name northgate --description "Northgate web + SSH" \
  --vpc-id "$VPC" --query GroupId --output text)
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 80 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
echo "VPC=$VPC SG=$SG MY_IP=$MY_IP"
```

**Qué verás.** Cada `authorize` imprime un JSON con `"Return": true`, y al final:

```
VPC=vpc-0fedcba9876543210 SG=sg-0a1b2c3d4e5f67890 MY_IP=181.52.10.7
```

**Si falla:** *"InvalidGroup.Duplicate"* significa que el grupo ya existe. Recupéralo con `SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)`.

## Paso 7. Crear la máquina

**Qué hace:** enciende una EC2 `t4g.small` con Amazon Linux para ARM, tu clave, el firewall, el rol y un disco cifrado de 20 GB. En el primer arranque, `user-data.sh` instala Docker y crea 2 GB de swap.

Antes, comprueba que `$SG` tiene valor. Si abriste otra terminal, esta línea lo recupera:

```sh
[ -n "$SG" ] || SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)
echo "SG=$SG"        # debe mostrar sg-..., nunca vacío
```

```sh
INSTANCE=$(aws ec2 run-instances \
  --image-id resolve:ssm:/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64 \
  --instance-type t4g.small \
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

**Qué verás.** Tras unos 30 segundos:

```
i-0123456789abcdef0 running
```

En la consola aparece en **EC2 → Instances** con el nombre `northgate`.

**Si falla:**
- *"Invalid IAM Instance Profile name"*: IAM tarda unos segundos en propagar el rol del paso 4. Espera 10 segundos y repite.
- *"When specifying a security group you must specify one of group id or group name"*: `$SG` está vacío. Ejecuta las dos líneas de arriba y repite.
- *"The request must contain the parameter InstanceId"*: `run-instances` falló antes, así que `$INSTANCE` quedó vacío. Corrige el primer error y repite el bloque completo.
- *"The specified instance type is not eligible for Free Tier"*: tu cuenta está en el Free plan y el tipo no está permitido. Usa `t4g.small`, como en el comando de arriba.
- *"VcpuLimitExceeded"*: la cuenta es nueva y tiene límites. Pide en **Service Quotas** que aumenten *Running On-Demand Standard instances*.

## Paso 8. IP fija

**Qué hace:** reserva una IP pública que no cambia aunque apagues y enciendas la máquina.

```sh
ALLOC=$(aws ec2 allocate-address --query AllocationId --output text)
aws ec2 associate-address --instance-id "$INSTANCE" --allocation-id "$ALLOC"
IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
echo "http://$IP"
```

**Qué verás:**

```json
{ "AssociationId": "eipassoc-0f1e2d3c4b5a69788" }
```
```
http://54.210.33.17
```

Esa es la dirección de tu aplicación.

## Paso 9. Copiar los archivos al servidor

**Qué hace:** espera a que la máquina termine de instalar Docker y le copia los tres archivos que necesita.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cloud-init status --wait'
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml deploy/ec2/make-env.sh deploy/ec2/update.sh \
  ec2-user@$IP:northgate/
```

**Qué verás.** La primera vez SSH pregunta si confías en el servidor. Escribe `yes`:

```
The authenticity of host '54.210.33.17' can't be established.
ED25519 key fingerprint is SHA256:Xk3...
Are you sure you want to continue connecting (yes/no/[fingerprint])? yes
.....................
status: done
compose.yaml          100% 5120   45.1KB/s   00:00
make-env.sh           100% 1532   14.0KB/s   00:00
update.sh             100% 1024    9.8KB/s   00:00
```

**Si falla:**
- *"Connection refused"*: la máquina sigue arrancando. Espera 30 segundos y repite.
- *"Connection timed out"*: tu IP no es la que permitiste en el paso 6. Algunos proveedores de internet cambian la IP de salida en cada conexión. Compruébalo ejecutando tres veces `curl -s https://checkip.amazonaws.com`. Si sale una IP distinta cada vez (por ejemplo `179.51.107.98`, `.99`, `.100`), permite todo el bloque `/24` en vez de una sola IP: `aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr 179.51.107.0/24`, poniendo tus tres primeros números. Si la IP no cambia, ve al paso 13.
- *"status: error"*: falló la instalación de Docker. Mira el log con `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'sudo tail -50 /var/log/cloud-init-output.log'`.

## Paso 10. Arrancar la aplicación

**Qué hace:** en el servidor, `make-env.sh` crea el archivo `.env` con secretos nuevos, distintos de los de tu máquina local. Después `update.sh` descarga las imágenes de ECR y levanta los 7 contenedores.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP \
  "cd northgate && sh make-env.sh $REGISTRY $TAG http://$IP && sh update.sh"
```

**Qué verás.** Tarda unos 3 o 4 minutos. Con 2 GB de RAM, los backends tardan más en arrancar la primera vez:

```
Created .env. Admin password: grep ADMIN_PASSWORD .env
Login Succeeded
[+] Pulling 7/7
 ✔ backend Pulled   ✔ frontend Pulled   ✔ postgres Pulled ...
[+] Running 7/7
 ✔ Container northgate-postgres-1        Healthy
 ✔ Container northgate-rabbitmq-1        Healthy
 ✔ Container northgate-backend-1         Healthy
 ✔ Container northgate-simple-backend-1  Healthy
 ✔ Container northgate-frontend-1        Healthy
SERVICE          STATUS
backend          Up 2 minutes (healthy)
frontend         Up 1 minute (healthy)
...
Running tag 21bbad9 at http://54.210.33.17/login
```

Así queda el `.env` del servidor (valores de ejemplo):

```sh
REGISTRY=123456789012.dkr.ecr.us-east-1.amazonaws.com
TAG=21bbad9
PUBLIC_URL=http://54.210.33.17
DB_PASSWORD=Qm7tR2...          # contraseña de PostgreSQL
JWT_SECRET=6oeykK...           # firma los tokens del backend (HS256)
SIMPLE_JWT_SECRET=KFSoj3...    # firma los tokens del backend simple
BFF_SESSION_SECRET=MO5xeY...   # cifra la cookie de sesión
BFF_SERVICE_KEY=DxH51J...      # clave compartida BFF ↔ backends
ADMIN_PASSWORD=Ng!8a7f...7     # contraseña del usuario admin
```

**Si falla:**
- *"no basic auth credentials"* o *"denied"*: la máquina no tiene el rol. Revisa el paso 4 y el `--iam-instance-profile` del paso 7.
- *"manifest unknown"*: el `TAG` no está en ECR. Ejecuta `echo $TAG` y repite el paso 3.
- *"exec format error"*: subiste imágenes x86. Repite el paso 3 con `PLATFORM=linux/arm64`.
- *"dependency failed to start"*: un servicio no arrancó. Mira por qué con `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose logs --tail 50 backend'`.

## Paso 11. Probar

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'grep ADMIN_PASSWORD northgate/.env'
open "http://$IP/login"
```

**Qué verás:**

```
ADMIN_PASSWORD=Ng!8a7f3c21b9e04d5f6a1c27
```

Se abre el navegador en la página de login. Entra con el usuario **`admin`** y esa contraseña.

**Correos (Mailpit).** Abre un túnel en otra terminal y déjala abierta. Con el túnel activo, visita http://127.0.0.1:8025. Ahí ves, por ejemplo, el correo de "olvidé mi contraseña".

```sh
ssh -i ~/.ssh/northgate.pem -N -L 8025:127.0.0.1:8025 ec2-user@54.210.33.17
```

En esa terminal nueva escribe la IP a mano: las variables solo existen en la primera terminal.

---

## Paso 12. Uso diario

| Quiero… | Comando |
| --- | --- |
| Publicar mis últimos cambios | `PLATFORM=linux/arm64 ./deploy/aws/push-images.sh` y luego `ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh $(git rev-parse --short HEAD)"` |
| Volver a una versión anterior | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh 7c260a1"`, con la etiqueta antigua |
| Ver si todo está sano | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose ps'` |
| Ver los logs del backend | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose logs --tail 80 backend'` |
| Apagar para ahorrar créditos (~USD 5 al mes apagada) | `aws ec2 stop-instances --instance-ids "$INSTANCE"` |
| Encender (los contenedores arrancan solos) | `aws ec2 start-instances --instance-ids "$INSTANCE"` |
| Copia de la base de datos en mi Mac | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose exec -T postgres pg_dump -U northgate northgate' > northgate-$(date +%F).sql` |
| Entrar a la máquina | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP` |

Ejemplo completo de una actualización: haces un cambio, `git commit`, y luego:

```sh
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh        # sube la etiqueta, p. ej. 9d8e7f6
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh 9d8e7f6"
# ... Running tag 9d8e7f6 at http://54.210.33.17/login
```

Si cambias `compose.yaml` o algún script de esta carpeta, cópialos otra vez con el `scp` del paso 9 antes de `update.sh`.

## Paso 13. Si cerraste la terminal

Pega este bloque y recuperas todas las variables:

```sh
export AWS_PROFILE=deployer AWS_REGION=us-east-1
REGISTRY=$(aws sts get-caller-identity --query Account --output text).dkr.ecr.$AWS_REGION.amazonaws.com
INSTANCE=$(aws ec2 describe-instances --filters Name=tag:Name,Values=northgate Name=instance-state-name,Values=running,stopped \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)
ALLOC=$(aws ec2 describe-addresses --filters Name=instance-id,Values=$INSTANCE --query 'Addresses[0].AllocationId' --output text)
IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)
echo "INSTANCE=$INSTANCE IP=$IP SG=$SG"
```

**Mi IP de casa cambió y SSH no conecta (timeout):**

```sh
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
```

Luego borra la regla vieja en la consola: **EC2 → Security Groups → northgate → Inbound rules**.

## Paso 14. Borrar todo

Ejecuta los comandos en orden. **Se pierden los datos**: haz antes la copia del paso 12 si la necesitas.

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

Al mes siguiente, revisa en **Billing → Bills** que ya no haya cargos.

## Archivos de esta carpeta

| Archivo | Dónde se ejecuta | Qué hace |
| --- | --- | --- |
| `compose.yaml` | Servidor | Define los 7 contenedores: reinicio automático, límites de memoria y logs acotados |
| `user-data.sh` | Servidor, solo en el primer arranque | Instala Docker y Compose |
| `make-env.sh` | Servidor, una vez | Crea `.env` con la versión, la URL y secretos nuevos. Nunca sobrescribe uno existente |
| `update.sh` | Servidor | Inicia sesión en ECR, descarga las imágenes y arranca o actualiza |
| `ec2-trust-policy.json` | Tu Mac, paso 4 | Permite que la EC2 use el rol |
| `../aws/push-images.sh` | Tu Mac | Construye las imágenes y las sube a ECR |

## Siguiente paso: dominio y HTTPS

Con un dominio, se pone delante un proxy con certificado gratuito, por ejemplo Caddy en la misma máquina. Después:

- `PUBLIC_URL` pasa a `https://...`.
- Se quitan los `"false"` de las cookies en `compose.yaml`.
- Se abre el puerto 443.

Para producción con alta disponibilidad, consulta [../aws/README.md](../aws/README.md) (ECS Fargate).
