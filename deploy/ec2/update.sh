#!/bin/sh
# Run ON THE SERVER inside ~/northgate. Starts or updates the stack:
#   sh update.sh            # run the TAG already in .env
#   sh update.sh a1b2c3d    # switch .env to that image tag first
set -eu
cd "$(dirname "$0")"
[ -f .env ] || { echo "No .env: run make-env.sh first" >&2; exit 1; }

if [ $# -ge 1 ]; then
  sed -i "s/^TAG=.*/TAG=$1/" .env
fi
REGISTRY=$(grep '^REGISTRY=' .env | cut -d= -f2)
REGION=$(echo "$REGISTRY" | cut -d. -f4)

# 1. Log in to ECR with the instance role (no keys on the server)
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRY"
# 2. Download the images of TAG and (re)start what changed
docker compose pull
docker compose up -d --wait --wait-timeout 600
# 3. Free the disk from old image versions
docker image prune -f
docker compose ps --format 'table {{.Service}}\t{{.Status}}'
echo "Running tag $(grep '^TAG=' .env | cut -d= -f2) at $(grep '^PUBLIC_URL=' .env | cut -d= -f2)/login"
