#!/bin/bash
# Runs once, as root, on the instance's first boot (EC2 "user data").
# Installs Docker and the Compose plugin on Amazon Linux 2023 (ARM or x86).
set -euxo pipefail
dnf install -y docker
mkdir -p /usr/libexec/docker/cli-plugins
curl -fsSL -o /usr/libexec/docker/cli-plugins/docker-compose \
  https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)
chmod +x /usr/libexec/docker/cli-plugins/docker-compose
systemctl enable --now docker
# 2 GB of swap: a safety margin for small instances (t4g.small has 2 GB RAM)
if [ ! -f /swapfile ]; then
  dd if=/dev/zero of=/swapfile bs=1M count=2048
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap defaults 0 0' >> /etc/fstab
fi
usermod -aG docker ec2-user
mkdir -p /home/ec2-user/northgate
chown ec2-user:ec2-user /home/ec2-user/northgate
