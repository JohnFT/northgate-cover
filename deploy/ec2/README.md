# Deploy on one EC2 machine, step by step

This guide puts the whole application on **a single AWS machine**
(`t4g.small`) for about **USD 17 a month**. On the AWS Free plan that cost comes
out of the account credits, so you pay nothing. Each step has four parts:

- **What it does**: one sentence.
- **Command**: copy it as is.
- **What you will see**: sample output with made-up values. Your ids will differ.
- **If it fails**: the usual errors.

## What you get

```
 Browser ──► Umami Cloud and Hotjar (optional, step 18)
                 Internet
                    │
                    ▼
 ┌──────── EC2 t4g.small (2 GB + 2 GB swap, ARM) ──────┐
 │  firewall: 80 (web), 22 (SSH, your IP)              │
 │            443 (optional, step 17)                  │
 │   caddy :80/:443                                    │
 │        ▼                                            │
 │   frontend :4000 ► backend ──┐                      │
 │   (Angular + BFF)  simple-backend ──► postgres      │
 │        │                     └──────► rabbitmq      │
 │        ├──► redis (sessions)                        │
 │        └──► mailpit (emails, only through SSH tunnel)│
 └─────────────────────────────────────────────────────┘
                    ▲  pulls the images
                    │
             ECR (image registry) ◄── your Mac pushes the images (step 3)
```

| Item | Approximate monthly cost (us-east-1) |
| --- | --- |
| EC2 `t4g.small`, on 24/7 | USD 12.3 |
| 20 GB disk | USD 1.6 |
| Fixed (Elastic) IP | USD 3.7 |
| ECR (images) | ~USD 0.10 |

**AWS Free plan.** On the Free plan you can only launch instance types from the
*free-tier eligible* list. Costs are taken from the credits (USD 100–200) until
they run out or the plan expires. To see your credits and the expiry date:

```sh
aws freetier get-account-plan-state --query '[accountPlanType,accountPlanRemainingCredits.amount,accountPlanExpirationDate]'
```

```
["FREE", 150.0, "2027-01-01T00:00:00+00:00"]
```

Before it expires, AWS sends an email: you can move to the paid plan or delete
everything (step 14).

**Why `t4g.small`?** It is the largest ARM machine allowed on the Free plan.
Tested with this stack, it uses about 1.1 GB of its 2 GB: the memory limits in
`compose.yaml` and 2 GB of swap leave room. The largest x86 machines on the
Free plan (`c7i-flex.large`) would require rebuilding the images for x86, which
Colima's Docker cannot do. On the paid plan you can use `t4g.medium` (4 GB) by
changing only `--instance-type` in step 7.

**Limitations:**
- Plain, unencrypted HTTP: use made-up data only.
- If the machine goes down, the application goes down.
- Mailpit catches emails on the machine unless you enable real email (step 20).

## Before you start

- Open **one terminal** at the repository root and do everything there. Each
  step stores values in variables that later steps use.
- If you close the terminal, step 13 explains how to recover them.
- To check a variable: `echo $IP`.

| Variable | Example | Created in step |
| --- | --- | --- |
| `AWS_PROFILE` / `AWS_REGION` | `deployer` / `us-east-1` | 1 |
| `REGISTRY` | `123456789012.dkr.ecr.us-east-1.amazonaws.com` | 3 |
| `TAG` | `21bbad9` (the current commit) | 3 |
| `SG` | `sg-0a1b2c3d4e5f67890` | 6 |
| `MY_IP` | `198.51.100.7` (your home IP) | 6 |
| `INSTANCE` | `i-0123456789abcdef0` | 7 |
| `ALLOC` / `IP` | `eipalloc-0abc...` / `203.0.113.10` | 8 |

Progress:

- [ ] 1. IAM user
- [ ] 2. Budget alert
- [ ] 3. Images in ECR
- [ ] 4. Machine role
- [ ] 5. SSH key
- [ ] 6. Firewall
- [ ] 7. Create the machine
- [ ] 8. Fixed IP
- [ ] 9. Copy files
- [ ] 10. Start
- [ ] 11. Test

---

## Step 1. IAM user for the CLI

**What it does:** creates a `deployer` user so you never work with the root
keys, which control everything.

1. In the console (as root), go to **IAM → Users → Create user**.
   - User name: `deployer`.
   - Do not tick *Provide user access to the AWS Management Console*: it only
     uses the CLI.
2. Under **Permissions options**, choose **Attach policies directly**, find and
   tick `AdministratorAccess`, then **Next → Create user**.
3. Open the user and go to **Security credentials → Create access key**.
   - Use case: **Command Line Interface (CLI)**. Tick the confirmation box.
   - Description tag: for example `CLI on my Mac - Northgate EC2 deploy`.
   - Copy the **Access key** and the **Secret access key**. The secret is only
     shown once.
4. In the terminal:

```sh
aws configure --profile deployer
```

**What you will see.** Answer the four questions:

```
AWS Access Key ID [None]: AKIA4XXXXXXXXXXXXXXX          ← paste the Access key
AWS Secret Access Key [None]: wJalrXXXXXXXXXXXXXXXXXXXX  ← paste the Secret
Default region name [None]: us-east-1
Default output format [None]: json
```

Then activate the profile and check who you are:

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

The `Arn` must end in **`user/deployer`**. If it ends in `:root`, the `export`
is missing.

5. Back in the console, under root's **IAM → Security credentials**, delete its
   access keys and turn on **MFA**.

**If it fails:** *"The config profile (deployer) could not be found"* means
`aws configure` did not finish. Run it again.

## Step 2. Budget alert

**What it does:** emails you if spending goes over USD 40. It is free.

In the console: **Billing and Cost Management → Budgets → Create budget**.

- Template: **Use a template → Monthly cost budget**.
- Budget amount: `40`.
- Email recipients: your email.

Click **Create budget**.

## Step 3. Build and push the images

**What it does:** builds the backend, the simple backend and the frontend on
your Mac and pushes them to ECR, AWS's private image registry. The machine
pulls them from there.

```sh
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh
```

**What you will see.** It takes 5 to 10 minutes the first time and ends like
this:

```
Login Succeeded
...
Successfully tagged 123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-backend:21bbad9
The push refers to repository [123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-backend]
21bbad9: digest: sha256:4f1c... size: 1785
...  (the same for simple-backend and frontend)
Pushed tag 21bbad9 to 123456789012.dkr.ecr.us-east-1.amazonaws.com/northgate-{backend,simple-backend,frontend}
Registry: 123456789012.dkr.ecr.us-east-1.amazonaws.com  Tag: 21bbad9  Platform: linux/arm64
```

Store those two values in variables:

```sh
REGISTRY=$(aws sts get-caller-identity --query Account --output text).dkr.ecr.$AWS_REGION.amazonaws.com
TAG=$(git rev-parse --short HEAD)
echo "$REGISTRY  $TAG"
```

**If it fails:**
- *"Cannot connect to the Docker daemon"*: Colima is not running. Run
  `colima start`.
- *"Unable to locate credentials"*: the `export AWS_PROFILE=...` from step 1 is
  missing.

## Step 4. Machine role

**What it does:** lets the EC2 machine **read** ECR without copying keys to the
server. `ec2-trust-policy.json` says that only EC2 machines can use this role.

```sh
aws iam create-role --role-name northgate-ec2 \
  --assume-role-policy-document file://deploy/ec2/ec2-trust-policy.json
aws iam attach-role-policy --role-name northgate-ec2 \
  --policy-arn arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly
aws iam create-instance-profile --instance-profile-name northgate-ec2
aws iam add-role-to-instance-profile --instance-profile-name northgate-ec2 --role-name northgate-ec2
```

**What you will see:**
- `create-role` and `create-instance-profile` print JSON with
  `"RoleName": "northgate-ec2"`. Press `q` if it stays in a pager.
- `attach-role-policy` and `add-role-to-instance-profile` **print nothing**.
  That is correct.

**If it fails:** *"EntityAlreadyExists"* means you created it before. Go on to
the next command.

## Step 5. SSH key

**What it does:** creates the key to log in to the machine. AWS keeps the
public part and you keep the private one.

```sh
aws ec2 create-key-pair --key-name northgate --key-type ed25519 \
  --query KeyMaterial --output text > ~/.ssh/northgate.pem
chmod 400 ~/.ssh/northgate.pem
head -1 ~/.ssh/northgate.pem
```

**What you will see:**

```
-----BEGIN OPENSSH PRIVATE KEY-----
```

This key cannot be downloaded again: do not delete `~/.ssh/northgate.pem`.

## Step 6. Firewall (security group)

**What it does:** opens port 80 (web) to everyone and port 22 (SSH) only to
your IP.

```sh
VPC=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
SG=$(aws ec2 create-security-group --group-name northgate --description "Northgate web + SSH" \
  --vpc-id "$VPC" --query GroupId --output text)
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 80 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
echo "VPC=$VPC SG=$SG MY_IP=$MY_IP"
```

**What you will see.** Each `authorize` prints JSON with `"Return": true`, and
at the end:

```
VPC=vpc-0fedcba9876543210 SG=sg-0a1b2c3d4e5f67890 MY_IP=198.51.100.7
```

**If it fails:** *"InvalidGroup.Duplicate"* means the group already exists.
Recover it with
`SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)`.

## Step 7. Create the machine

**What it does:** starts a `t4g.small` EC2 machine with Amazon Linux for ARM,
your key, the firewall, the role and an encrypted 20 GB disk. On first boot,
`user-data.sh` installs Docker and creates 2 GB of swap.

First check that `$SG` has a value. If you opened another terminal, this line
recovers it:

```sh
[ -n "$SG" ] || SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)
echo "SG=$SG"        # must show sg-..., never empty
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

**What you will see.** After about 30 seconds:

```
i-0123456789abcdef0 running
```

In the console it appears under **EC2 → Instances** with the name `northgate`.

**If it fails:**
- *"Invalid IAM Instance Profile name"*: IAM takes a few seconds to propagate
  the role from step 4. Wait 10 seconds and retry.
- *"When specifying a security group you must specify one of group id or group
  name"*: `$SG` is empty. Run the two lines above and retry.
- *"The request must contain the parameter InstanceId"*: `run-instances` failed
  earlier, so `$INSTANCE` is empty. Fix the first error and rerun the whole
  block.
- *"The specified instance type is not eligible for Free Tier"*: your account is
  on the Free plan and that type is not allowed. Use `t4g.small`, as in the
  command above.
- *"VcpuLimitExceeded"*: the account is new and has limits. Ask in **Service
  Quotas** to raise *Running On-Demand Standard instances*.

## Step 8. Fixed IP

**What it does:** reserves a public IP that does not change when you stop and
start the machine.

```sh
ALLOC=$(aws ec2 allocate-address --query AllocationId --output text)
aws ec2 associate-address --instance-id "$INSTANCE" --allocation-id "$ALLOC"
IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
echo "http://$IP"
```

**What you will see:**

```json
{ "AssociationId": "eipassoc-0f1e2d3c4b5a69788" }
```
```
http://203.0.113.10
```

That is your application's address.

## Step 9. Copy the files to the server

**What it does:** waits until the machine has finished installing Docker and
copies the four files it needs.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cloud-init status --wait'
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml deploy/ec2/Caddyfile deploy/ec2/make-env.sh deploy/ec2/update.sh \
  ec2-user@${IP}:northgate/
```

**What you will see.** The first time, SSH asks whether you trust the server.
Type `yes`:

```
The authenticity of host '203.0.113.10' can't be established.
ED25519 key fingerprint is SHA256:Xk3...
Are you sure you want to continue connecting (yes/no/[fingerprint])? yes
.....................
status: done
compose.yaml          100% 5120   45.1KB/s   00:00
Caddyfile             100%  300    3.0KB/s   00:00
make-env.sh           100% 1532   14.0KB/s   00:00
update.sh             100% 1024    9.8KB/s   00:00
```

**If it fails:**
- *"Connection refused"*: the machine is still booting. Wait 30 seconds and
  retry.
- *"Connection timed out"*: your IP is not the one you allowed in step 6. Some
  Internet providers change your outgoing IP on every connection. Check it by
  running `curl -s https://checkip.amazonaws.com` three times. If you get a
  different IP each time (for example `198.51.100.98`, `.99`, `.100`), allow
  the whole `/24` block instead of one IP:
  `aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr 198.51.100.0/24`,
  using your first three numbers. If the IP does not change, go to step 13.
- *"status: error"*: the Docker installation failed. Read the log with
  `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'sudo tail -50 /var/log/cloud-init-output.log'`.

## Step 10. Start the application

**What it does:** on the server, `make-env.sh` creates the `.env` file with new
secrets, different from your local ones. Then `update.sh` pulls the images from
ECR and starts the 8 containers.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP \
  "cd northgate && sh make-env.sh $REGISTRY $TAG http://$IP && sh update.sh"
```

**What you will see.** It takes 3 or 4 minutes. With 2 GB of RAM the backends
take longer to start the first time:

```
Created .env. Admin password: grep ADMIN_PASSWORD .env
Login Succeeded
[+] Pulling 8/8
 ✔ backend Pulled   ✔ frontend Pulled   ✔ postgres Pulled ...
[+] Running 8/8
 ✔ Container northgate-postgres-1        Healthy
 ✔ Container northgate-rabbitmq-1        Healthy
 ✔ Container northgate-backend-1         Healthy
 ✔ Container northgate-simple-backend-1  Healthy
 ✔ Container northgate-frontend-1        Healthy
 ✔ Container northgate-caddy-1           Started
SERVICE          STATUS
backend          Up 2 minutes (healthy)
frontend         Up 1 minute (healthy)
...
Running tag 21bbad9 at http://203.0.113.10/login
```

The server's `.env` looks like this (placeholder values):

```sh
REGISTRY=123456789012.dkr.ecr.us-east-1.amazonaws.com
TAG=21bbad9
PUBLIC_URL=http://203.0.113.10
DB_PASSWORD=<random>          # PostgreSQL password
JWT_SECRET=<random>           # signs the backend's tokens (HS256)
SIMPLE_JWT_SECRET=<random>    # signs the simple backend's tokens
BFF_SESSION_SECRET=<random>   # encrypts the session cookie
BFF_SERVICE_KEY=<random>      # key shared by the BFF and the backends
ADMIN_PASSWORD=<random>       # password of the admin user
```

**If it fails:**
- *"no basic auth credentials"* or *"denied"*: the machine has no role. Check
  step 4 and the `--iam-instance-profile` in step 7.
- *"manifest unknown"*: the `TAG` is not in ECR. Run `echo $TAG` and repeat
  step 3.
- *"exec format error"*: you pushed x86 images. Repeat step 3 with
  `PLATFORM=linux/arm64`.
- *"dependency failed to start"*: a service did not start. See why with
  `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose logs --tail 50 backend'`.

## Step 11. Test

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'grep ADMIN_PASSWORD northgate/.env'
open "http://$IP/login"
```

**What you will see:**

```
ADMIN_PASSWORD=<generated password>
```

The browser opens the login page. Sign in as **`admin`** with that password.

**Emails (Mailpit).** Open a tunnel in another terminal and leave it open.
With the tunnel up, visit http://127.0.0.1:8025. There you see, for example,
the "forgot password" email.

```sh
ssh -i ~/.ssh/northgate.pem -N -L 8025:127.0.0.1:8025 ec2-user@<your IP>
```

Type the IP by hand in that new terminal: the variables only exist in the
first one.

---

## Step 12. Day to day

| I want to… | Command |
| --- | --- |
| Publish my latest changes | `PLATFORM=linux/arm64 ./deploy/aws/push-images.sh`, then `ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh $(git rev-parse --short HEAD)"` |
| Go back to a previous version | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh 7c260a1"`, with the old tag |
| Check everything is healthy | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose ps'` |
| See the backend logs | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose logs --tail 80 backend'` |
| Stop to save credits (~USD 5 a month while stopped) | `aws ec2 stop-instances --instance-ids "$INSTANCE"` |
| Start (the containers start by themselves) | `aws ec2 start-instances --instance-ids "$INSTANCE"` |
| Copy the database to my Mac | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && docker compose exec -T postgres pg_dump -U northgate northgate' > northgate-$(date +%F).sql` |
| Log in to the machine | `ssh -i ~/.ssh/northgate.pem ec2-user@$IP` |

A full update example: you make a change, `git commit`, then:

```sh
PLATFORM=linux/arm64 ./deploy/aws/push-images.sh        # pushes the tag, e.g. 9d8e7f6
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate && sh update.sh 9d8e7f6"
# ... Running tag 9d8e7f6 at http://203.0.113.10/login
```

If you change `compose.yaml` or a script in this folder, copy them again with
the `scp` from step 9 before `update.sh`.

## Step 13. If you closed the terminal

Paste this block to recover every variable:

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

**My home IP changed and SSH does not connect (timeout):**

```sh
MY_IP=$(curl -s https://checkip.amazonaws.com)
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "$MY_IP/32"
```

Then delete the old rule in the console: **EC2 → Security Groups → northgate →
Inbound rules**.

## Step 14. Delete everything

Run the commands in order. **The data is lost**: take the copy from step 12
first if you need it. If you followed step 19, disable the policy and delete
any snapshots and detached disks you no longer need to avoid ongoing charges.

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
# only if you did step 15 (continuous deployment):
aws ssm delete-document --name northgate-update
aws iam delete-role-policy --role-name northgate-github-deploy --policy-name northgate-deploy
aws iam delete-role --role-name northgate-github-deploy
```

The following month, check under **Billing → Bills** that there are no more
charges.

## Step 15. Continuous deployment from GitHub (optional)

**What it does:** every merge into `main` builds the images and deploys them to this machine by itself
([.github/workflows/deploy.yml](../../.github/workflows/deploy.yml)). Same
result as step 12, without your Mac.

```
PR into main ─► CI (tests + regression) ─► merge ─► 3 ARM images to ECR ─► SSM: update.sh <commit> ─► check /login
```

**Why it is safe:**
- GitHub gets temporary AWS credentials through OIDC, and only for this
  repository's `main` branch. No access keys are stored in GitHub.
- Those credentials can push `northgate-*` images and run **one** SSM document,
  `northgate-update`, on **this** instance. The document only runs
  `update.sh <tag>`, and the tag must be 7 to 40 hex characters, so no other
  command can get through.
- SSH stays closed to the Internet: SSM uses the AWS API, not port 22.
- Every run is recorded in SSM and CloudTrail.

Run these in the terminal from the previous steps (step 13 recovers the
variables):

```sh
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
REPO=JohnFT/northgate-cover        # your GitHub owner/repository
echo "ACCOUNT=$ACCOUNT INSTANCE=$INSTANCE IP=$IP"
```

**15.1 Let SSM reach the machine.** Adds the AWS-managed SSM policy to the
machine's role and restarts the agent so it picks it up:

```sh
aws iam attach-role-policy --role-name northgate-ec2 \
  --policy-arn arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'sudo systemctl restart amazon-ssm-agent'
sleep 60
aws ssm describe-instance-information --query 'InstanceInformationList[].[InstanceId,PingStatus]' --output text
```

You should see `i-0123456789abcdef0  Online`. If the list is empty, wait a
minute and repeat the last command.

**15.2 The only command GitHub may run:**

```sh
aws ssm create-document --name northgate-update --document-type Command \
  --document-format JSON --content file://deploy/ec2/github/ssm-update-document.json
```

**15.3 Trust GitHub (once per AWS account):**

```sh
aws iam create-open-id-connect-provider --url https://token.actions.githubusercontent.com \
  --client-id-list sts.amazonaws.com
```

If it answers *"EntityAlreadyExists"*, it was already there: go on.

**15.4 The role GitHub assumes, with only those permissions:**

GitHub names the caller in the token's `sub` claim. New repositories use an
immutable form with numeric ids (`repo:owner@123/name@456`), older ones
`repo:owner/name`. Ask GitHub which one yours uses:

```sh
SUB=$(gh api "repos/$REPO/actions/oidc/customization/sub" -q '.sub_claim_prefix // empty')
SUB=${SUB:-repo:$REPO}
echo "$SUB"
sed -e "s/ACCOUNT_ID/$ACCOUNT/" -e "s#SUB_PREFIX#${SUB}#g" \
  deploy/ec2/github/github-trust-policy.json > /tmp/northgate-trust.json
sed -e "s/ACCOUNT_ID/$ACCOUNT/g" -e "s/REGION/$AWS_REGION/g" -e "s/INSTANCE_ID/$INSTANCE/" \
  deploy/ec2/github/github-deploy-policy.json > /tmp/northgate-deploy.json
aws iam create-role --role-name northgate-github-deploy \
  --assume-role-policy-document file:///tmp/northgate-trust.json --query Role.Arn --output text
aws iam put-role-policy --role-name northgate-github-deploy --policy-name northgate-deploy \
  --policy-document file:///tmp/northgate-deploy.json
```

`create-role` prints `arn:aws:iam::123456789012:role/northgate-github-deploy`.

The trust policy lists two subjects: the image jobs run as `ref:refs/heads/main`
and the deploy job, which uses the `production` environment, as
`environment:production`. If a run fails with *"Not authorized to perform
sts:AssumeRoleWithWebIdentity"*, the subject does not match: rebuild the file
as above and apply it with
`aws iam update-assume-role-policy --role-name northgate-github-deploy --policy-document file:///tmp/northgate-trust.json`.

**15.5 Tell GitHub where to deploy.** These are identifiers, not secrets:

```sh
gh variable set AWS_DEPLOY_ROLE_ARN --repo $REPO --body "arn:aws:iam::${ACCOUNT}:role/northgate-github-deploy"
gh variable set AWS_REGION --repo $REPO --body "$AWS_REGION"
gh variable set EC2_INSTANCE_ID --repo $REPO --body "$INSTANCE"
gh variable set PUBLIC_URL --repo $REPO --body "http://$IP"
```

**15.6 Protect `main`** (GitHub → Settings → Branches → Add branch ruleset for
`main`): require a pull request, and require the CI checks to pass. The deploy
does not run the tests again (they ran on the pull request), so this rule is
what keeps untested code out of production.

**15.7 First deploy:** merge a pull request into `main`, or run it by hand:
`gh workflow run Deploy --repo $REPO --ref main`. Follow it with
`gh run watch --repo $REPO`. Each deploy is tagged with the full commit id;
to go back, run step 12's `update.sh` with an older tag.

**If it fails:**
- *"Not authorized to perform sts:AssumeRoleWithWebIdentity"*: the run is not
  on `main`, or `REPO` in 15.4 does not match the repository.
- *"InvalidInstanceId"*: SSM does not see the machine yet. Repeat 15.1.
- *"AccessDeniedException ... ssm:SendCommand"*: `INSTANCE` was empty in 15.4.
  Rerun 15.4 with the variable set.
- The SSM step prints the `update.sh` output, the same as step 10.

## Step 16. Logs and metrics in Grafana Cloud (optional)

**What it does:** a small Grafana Alloy container (128 MB) on the machine
sends every container's logs and both backends' metrics to a free Grafana
Cloud stack, so you can search production logs and see the *Northgate
overview* dashboard from any browser. Nothing else changes: without step 16.3
Alloy does not start. More in [docs/OBSERVABILITY.md](../../docs/OBSERVABILITY.md).

**16.1 Create the Grafana Cloud stack** (free plan: 50 GB of logs and 10k
metric series a month, 14 days of retention).

1. Sign up at <https://grafana.com> and create a stack (any name; pick the
   region closest to `AWS_REGION`).
2. *My Account → your stack → **Loki** → Details*: note the **URL** (add
   `/loki/api/v1/push` if it is not there) and the **User** (a number).
3. *Your stack → **Prometheus** → Details*: note the **Remote Write
   Endpoint** (ends in `/api/prom/push`) and its **User** (another number).
4. *My Account → **Access Policies** → Create access policy* named
   `northgate-ec2`, realm your stack, scopes **logs:write** and
   **metrics:write**. Then *Add token* and copy it (`glc_…`): it is shown once.

**16.2 Copy the files from step 9 again** (the Alloy config is new):

```sh
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml deploy/ec2/Caddyfile deploy/ec2/alloy.alloy \
  ec2-user@$IP:northgate/
```

**16.3 Add the credentials to the server's `.env`** and start Alloy. Replace
the five values with yours (keep the quotes):

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate && cat >> .env <<"ENV"
# --- Grafana Cloud (step 16): Alloy ships logs and metrics
COMPOSE_PROFILES=grafana-cloud
GRAFANA_CLOUD_LOGS_URL=https://logs-prod-000.grafana.net/loki/api/v1/push
GRAFANA_CLOUD_LOGS_USER=123456
GRAFANA_CLOUD_METRICS_URL=https://prometheus-prod-00-prod-us-east-0.grafana.net/api/prom/push
GRAFANA_CLOUD_METRICS_USER=1234567
GRAFANA_CLOUD_TOKEN=glc_replace_me
ENV
sh update.sh'
```

`.env` is readable only by `ec2-user` and never leaves the machine; the
token can only write logs and metrics, not read them.

**16.4 Check it.** `ssh … 'cd northgate && docker compose logs --tail 20 alloy'`
must show no `level=error` lines. In Grafana Cloud:

- *Explore → Logs data source*: `{env="production", service="backend"}`.
- *Dashboards → New → Import*, upload
  [preview/observability/grafana/dashboards/northgate-overview.json](../../preview/observability/grafana/dashboards/northgate-overview.json)
  and pick your `grafanacloud-…-prom` and `grafanacloud-…-logs` data sources
  in the *Metrics* and *Logs* selectors at the top.

**To stop it:** remove the `COMPOSE_PROFILES` line from `.env` and run
`docker compose --profile grafana-cloud stop alloy`.

## Step 17. HTTPS (optional)

**What it does:** Caddy gets a free Let's Encrypt certificate and renews it
automatically. Every plain-HTTP request, including the bare IP
(`http://32.199.106.84`), redirects to `https://<host>`. The app marks its cookies as `Secure`.

You need a hostname. In this setup, Let's Encrypt does not issue a certificate
for a bare IP. You can use sslip.io for free without buying a domain.
Any prefix works: `northgate.32-199-106-84.sslip.io` resolves to
`32.199.106.84`. Use your own Elastic IP. If you own a domain, create an A record pointing
to that IP and use that name instead.

**Command.** Run these steps on your Mac.

**17.1 Open port 443** in the security group. TCP serves HTTPS. UDP enables
HTTP/3. Keep port 80 open for the certificate challenge and redirects.

```sh
SG=$(aws ec2 describe-security-groups --group-names northgate --query 'SecurityGroups[0].GroupId' --output text)
aws ec2 authorize-security-group-ingress --group-id $SG --protocol tcp --port 443 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id $SG --protocol udp --port 443 --cidr 0.0.0.0/0
```

**17.2 Choose the host.** With `IP=203.0.113.10`, this prints
`northgate.203-0-113-10.sslip.io`. For your own domain, set `HOST=app.example.com`
with your name instead.

```sh
HOST=northgate.$(echo "$IP" | tr . -).sslip.io
echo $HOST
```

**17.3 Copy the two files** to the server.

```sh
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml deploy/ec2/Caddyfile \
  ec2-user@${IP}:northgate/
```

**17.4 Update the server's `.env` and restart.** Your Mac fills in `$HOST`
before SSH runs the command.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate &&
sed -i '/^PUBLIC_URL=/d; /^SITE_ADDRESS=/d; /^COOKIE_SECURE=/d' .env &&
printf '%s\\n' 'PUBLIC_URL=https://$HOST' 'SITE_ADDRESS=$HOST' 'COOKIE_SECURE=true' >> .env &&
sh update.sh"
```

**17.5 Tell GitHub** if you use step 15. The deploy's smoke check uses this URL.

```sh
gh variable set PUBLIC_URL --repo $REPO --body "https://$HOST"
```

**What you will see.** HTTP, by name or by IP, redirects to HTTPS. The login
page returns 200.

```sh
curl -sI http://$HOST/login
curl -sI http://$IP/login
curl -sI https://$HOST/login
```

```
HTTP/1.1 308 Permanent Redirect
Location: https://northgate.203-0-113-10.sslip.io/login
...

HTTP/1.1 308 Permanent Redirect
Location: https://northgate.203-0-113-10.sslip.io/login
...

HTTP/2 200
...
```

Everyone is logged out once. The session cookie becomes `__Host-ng_session`.

**If it fails:**
- Certificate errors in `docker compose logs caddy` (run in `~/northgate` on
  the server). Check that ports 80 and 443 are open. On your Mac,
  `dig +short $HOST` should print your Elastic IP.
- *"Too many certificates"*. You hit a Let's Encrypt rate limit. Wait or use
  your own domain.
- Login returns 403. Check that `PUBLIC_URL` in `.env` matches the address
  in the browser exactly, including `https://`.

**To go back to HTTP**, run this on your Mac. Skip the last command if you
skipped step 15.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate &&
sed -i '/^PUBLIC_URL=/d; /^SITE_ADDRESS=/d; /^COOKIE_SECURE=/d' .env &&
printf '%s\\n' 'PUBLIC_URL=http://$IP' >> .env &&
sh update.sh"
gh variable set PUBLIC_URL --repo $REPO --body "http://$IP"
```

## Step 18. Visitor analytics: Umami and Hotjar (optional)

**What it does.** Umami Cloud shows visits, pages, countries, cities, browsers
and devices. It uses no cookies and is free up to 100,000 events a month.
Hotjar shows where people click and scroll through heatmaps and session
recordings. The app uses both anonymously and never tells either service who
is logged in. Hotjar masks what people type in form fields by default.
Enable text suppression in Hotjar settings to hide displayed personal data too.

**Command.** After merging, deploy the updated images via step 15 or steps
10 and 12. Make sure the server also has the updated `compose.yaml` (step 17.3).

**18.1 Umami.** Sign up at https://cloud.umami.is, choose **Add website**,
enter the `HOST` from step 17 as the domain and copy the Website ID (a UUID).

**18.2 Hotjar / Contentsquare.** Sign up at https://www.hotjar.com and add the
site URL (`https://$HOST`). New accounts land in **Contentsquare** (Hotjar's
owner; same heatmaps and session replays): choose *Install tag → Manual* and
copy the tag id, the hex part of `https://t.contentsquare.net/uxa/<id>.js`,
into `ANALYTICS_CONTENTSQUARE_TAG_ID`. Older Hotjar accounts show a numeric
Site ID (`hjid`) instead: use `ANALYTICS_HOTJAR_SITE_ID`. Do not paste the
snippet anywhere: the app loads it.

**18.3 Update the server's `.env` and restart.** Replace the placeholders
before running this command. Leave a value empty to skip that service.

```sh
ssh -i ~/.ssh/northgate.pem ec2-user@$IP "cd northgate &&
sed -i '/^ANALYTICS_/d' .env &&
printf '%s\\n' 'ANALYTICS_UMAMI_WEBSITE_ID=YOUR_WEBSITE_UUID' 'ANALYTICS_CONTENTSQUARE_TAG_ID=YOUR_TAG_ID' >> .env &&
sh update.sh"
```

**What you will see.** This prints JavaScript containing your IDs.

```sh
curl -s https://$HOST/analytics.js
```

Visit the site. Your visit appears in Umami's realtime view, and the
Contentsquare home stops showing *No data detected* after a few minutes.

**If it fails.** Ad blockers can block both scripts. Try a private window
without extensions. If an ID is missing from `analytics.js`, its format is
wrong (for example pasted twice): the site keeps working without that service,
and `docker compose logs frontend | grep ANALYTICS` shows which one. To turn analytics off, delete the `ANALYTICS_` lines
from the server's `.env` and run `sh update.sh` again.

## Step 19. Daily disk backups (optional)

**What it does.** Amazon Data Lifecycle Manager (DLM) schedules a disk snapshot
every day at 03:00 UTC and keeps the last 7. The database, broker, certificates
and `.env` all live on this disk, so you can restore the whole server. Protect
snapshots like secrets. The first snapshot stores the used blocks, then only
changed blocks are added. At about USD 0.05 per GB-month stored, expect
under USD 1/month here with light use.

Snapshots are crash-consistent. PostgreSQL recovers as it would after a power
cut. For a portable copy, keep using `pg_dump` in the **Copy the database to
my Mac** row of [step 12](#step-12-day-to-day).

**19.1 Create the service role.** Run this once per AWS account from your Mac.

```sh
aws dlm create-default-role --resource-type snapshot
```

**19.2 Tag the disk.** This machine has one volume.

```sh
INSTANCE=$(aws ec2 describe-instances --filters Name=tag:Name,Values=northgate Name=instance-state-name,Values=running --query 'Reservations[0].Instances[0].InstanceId' --output text)
VOL=$(aws ec2 describe-instances --instance-ids $INSTANCE --query 'Reservations[0].Instances[0].BlockDeviceMappings[0].Ebs.VolumeId' --output text)
aws ec2 create-tags --resources $VOL --tags Key=Backup,Value=northgate
```

**19.3 Create the policy.** Save the policy ID.

```sh
ROLE_ARN=$(aws iam get-role --role-name AWSDataLifecycleManagerDefaultRole --query Role.Arn --output text)
aws dlm create-lifecycle-policy --description "northgate daily disk snapshot" \
  --state ENABLED --execution-role-arn "$ROLE_ARN" \
  --policy-details '{"PolicyType":"EBS_SNAPSHOT_MANAGEMENT","ResourceTypes":["VOLUME"],"TargetTags":[{"Key":"Backup","Value":"northgate"}],"Schedules":[{"Name":"daily","CreateRule":{"Interval":24,"IntervalUnit":"HOURS","Times":["03:00"]},"RetainRule":{"Count":7},"CopyTags":true}]}'
```

```json
{"PolicyId": "policy-0123456789abcdef0"}
```

**What you will see.** The next day, look for a row marked `completed`.

```sh
aws ec2 describe-snapshots --owner-ids self --filters Name=tag:Backup,Values=northgate --query 'Snapshots[].[StartTime,State,VolumeSize]' --output table
```

**To restore.** In EC2 → Snapshots, copy the ID of the completed snapshot
you want. Replace the example below. Check that `$INSTANCE` and `$VOL` still
identify the machine and its current root disk (step 19.2). This takes the
site offline and rolls everything back to the snapshot. The Elastic IP stays.

```sh
SNAP=snap-0123456789abcdef0
AZ=$(aws ec2 describe-instances --instance-ids "$INSTANCE" --query 'Reservations[0].Instances[0].Placement.AvailabilityZone' --output text)
NEW=$(aws ec2 create-volume --snapshot-id "$SNAP" --availability-zone "$AZ" --volume-type gp3 --query VolumeId --output text) &&
aws ec2 wait volume-available --volume-ids "$NEW" &&
aws ec2 stop-instances --instance-ids "$INSTANCE" &&
aws ec2 wait instance-stopped --instance-ids "$INSTANCE" &&
aws ec2 detach-volume --volume-id "$VOL" &&
aws ec2 wait volume-available --volume-ids "$VOL" &&
aws ec2 attach-volume --volume-id "$NEW" --instance-id "$INSTANCE" --device /dev/xvda &&
aws ec2 wait volume-in-use --volume-ids "$NEW" &&
aws ec2 start-instances --instance-ids "$INSTANCE"
```

Once the site works, move the backup tag to the new disk. Keep the old disk
until you are sure you no longer need it.

```sh
aws ec2 create-tags --resources "$NEW" --tags Key=Backup,Value=northgate &&
aws ec2 delete-tags --resources "$VOL" --tags Key=Backup &&
VOL=$NEW
```

**If it fails.** `AccessDenied` on `iam:CreateRole` or `dlm:*` means the deployer
lacks permissions. Use an admin profile once for 19.1 or ask an administrator
to run the denied command. No snapshots after a day? Check that the volume
has the tag `Backup=northgate` and run `aws dlm get-lifecycle-policies`.

**To stop.** Replace the example ID with yours. Delete old snapshots by hand.

```sh
aws dlm update-lifecycle-policy --policy-id policy-0123456789abcdef0 --state DISABLED
```

## Step 20. Real email for forgotten passwords (optional)

**What it does.** By default Mailpit catches password reset emails inside
the server and nobody receives them. This sends them through Amazon SES, in
the same AWS account. Cost: USD 0.10 per 1,000 emails, taken from the account
credits like the machine.

Two SES rules shape this step:

- **Sender.** With an `sslip.io` host you cannot add DNS records, so you
  verify one email address (yours) instead of a domain. Mail from a free
  address like Gmail sent through SES may land in spam. With your own domain
  later, verify the domain instead (SES gives three DNS records).
- **Sandbox.** A new SES account sends only *to* verified addresses, at most
  200 a day. That is enough to test with your own addresses (20.1). To email
  any user, request production access (20.4); AWS answers within a day.

Run the commands from your Mac with the same profile and region as the rest
of the guide.

**20.1 Verify the sender** (and, in the sandbox, every test recipient).
SES emails a link to the address: click it.

```sh
aws sesv2 create-email-identity --email-identity you@example.com
aws sesv2 get-email-identity --email-identity you@example.com --query VerifiedForSendingStatus
```

The second command prints `true` after you click the link.

**20.2 Create the SMTP credentials** in the console: **Amazon SES → SMTP
settings → Create SMTP credentials → Create user**. It creates an IAM user
that can only send email and shows its **SMTP user name** (`AKIA…`) and
**SMTP password** once: download the `.csv`. **The password is a secret.**
Save it only in the server's `.env`. Never paste it into chats or commit it.
Note the **SMTP endpoint** on the same page:
`email-smtp.<region>.amazonaws.com` (for us-east-1,
`email-smtp.us-east-1.amazonaws.com`).

**20.3 Copy Compose to the server and restart.** Run this from the repository
on your Mac after setting up HTTPS (step 17).

```sh
scp -i ~/.ssh/northgate.pem deploy/ec2/compose.yaml ec2-user@${IP}:northgate/
```

Then run this: it asks for the user name, the password and the verified
sender. Python URL-encodes the credentials (the password can contain `+` or
`/`) and passes them to SSH without putting them in shell history.

```sh
python3 -c '
from getpass import getpass
from urllib.parse import quote
user = quote(getpass("SMTP user name: "), safe="")
password = quote(getpass("SMTP password: "), safe="")
sender = getpass("Verified sender address: ")
region = getpass("Region (e.g. us-east-1): ")
print(f"SMTP_URL=smtp://{user}:{password}@email-smtp.{region}.amazonaws.com:587")
print(f"MAIL_FROM=\x27Northgate Cover <{sender}>\x27")
' | ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'cd northgate &&
read -r smtp && read -r sender &&
sed -i "/^SMTP_URL=/d; /^MAIL_FROM=/d" .env &&
printf "%s\n" "$smtp" "$sender" >> .env &&
sh update.sh'
```

The two lines look like this. Compose removes the single quotes around the
sender. Nodemailer switches to TLS (STARTTLS) on port 587 by itself.

```dotenv
SMTP_URL=smtp://<encoded-user>:<encoded-password>@email-smtp.us-east-1.amazonaws.com:587
MAIL_FROM='Northgate Cover <you@example.com>'
```

**20.4 Leave the sandbox** (to email any user). Describe the use honestly:
transactional email only, a few messages a day.

```sh
aws sesv2 put-account-details --production-access-enabled --mail-type TRANSACTIONAL \
  --website-url "https://$HOST" --contact-language EN \
  --use-case-description "Password reset emails for the users of a small insurance web application. Transactional only, a few messages a day, no marketing. Bounces and complaints are monitored in SES."
aws sesv2 get-account --query '[ProductionAccessEnabled,Details.ReviewDetails.Status]'
```

`[true, "GRANTED"]` means approved. AWS may ask for more detail by email, or
refuse while the site has no domain of its own; then keep the sandbox and
verify each recipient (20.1).

**What you will see.** Choose **Forgot password** at `https://$HOST/login`
and enter the email of a user whose address is verified (in the sandbox) or
any user (after 20.4). Check the inbox and the spam folder. In the console,
**Amazon SES → Account dashboard** counts the sent emails.

**If it fails.** On the server, in `~/northgate`, run:

```sh
docker compose logs --tail 30 frontend | grep -i -e smtp -e mail
```

- **535 Authentication Credentials Invalid**: wrong user name or password
  (use the SMTP ones from 20.2, not an access key), or the region in the URL
  is not the one where you created them.
- **Email address is not verified**: in the sandbox, the *recipient* must be
  verified too (20.1); otherwise the sender in `MAIL_FROM` is not verified.
- To go back to Mailpit, run this in the same directory:

```sh
sed -i '/^SMTP_URL=/d; /^MAIL_FROM=/d' .env && sh update.sh
```

## Files in this folder

See [CONFIGURATION.md](../../docs/CONFIGURATION.md) for the server environment variables.

| File | Runs on | What it does |
| --- | --- | --- |
| `compose.yaml` | Server | Defines the 8 containers (plus the optional `alloy`, step 16): automatic restart, memory limits, capped logs and optional SMTP (step 20) |
| `Caddyfile` | Server | Sends requests to the frontend and handles HTTPS (step 17) |
| `user-data.sh` | Server, first boot only | Installs Docker and Compose |
| `make-env.sh` | Server, once | Creates `.env` with the version, the URL and new secrets. Never overwrites an existing one |
| `update.sh` | Server | Logs in to ECR, pulls the images and starts or updates |
| `alloy.alloy` | Server, step 16 | Grafana Alloy: sends logs and metrics to Grafana Cloud |
| `ec2-trust-policy.json` | Your Mac, step 4 | Lets the EC2 machine use the role |
| `../aws/push-images.sh` | Your Mac | Builds the images and pushes them to ECR |
| `github/ssm-update-document.json` | AWS, step 15 | The only command GitHub may run on the machine |
| `github/github-trust-policy.json` | AWS, step 15 | Lets only this repository's `main` and its `production` environment assume the deploy role |
| `github/github-deploy-policy.json` | AWS, step 15 | Push `northgate-*` images and run that document on this instance |

## Next step

For production with high availability, see [../aws/README.md](../aws/README.md)
(ECS Fargate).
