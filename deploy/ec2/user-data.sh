#!/bin/bash
# Runs once, as root, on the instance's first boot (EC2 "user data").
# Installs Docker and the Compose plugin on Amazon Linux 2023 (ARM).
set -euxo pipefail
dnf install -y docker
mkdir -p /usr/libexec/docker/cli-plugins
curl -fsSL -o /usr/libexec/docker/cli-plugins/docker-compose \
  https://github.com/docker/compose/releases/latest/download/docker-compose-linux-aarch64
chmod +x /usr/libexec/docker/cli-plugins/docker-compose
systemctl enable --now docker
usermod -aG docker ec2-user
mkdir -p /home/ec2-user/northgate
chown ec2-user:ec2-user /home/ec2-user/northgate
