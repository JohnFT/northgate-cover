#!/bin/sh
# Run ON THE SERVER, once, inside ~/northgate:
#   sh make-env.sh <registry> <tag> <public-url>
#   sh make-env.sh 123456789012.dkr.ecr.us-east-1.amazonaws.com a1b2c3d http://3.90.1.2
# Creates .env with the image location and freshly generated secrets.
# Never overwrites an existing .env: the database keeps using its passwords.
set -eu
[ $# -eq 3 ] || { echo "Usage: sh make-env.sh <registry> <tag> <public-url>" >&2; exit 2; }
[ ! -f .env ] || { echo ".env already exists; edit it instead (e.g. TAG=...)" >&2; exit 1; }

secret() { openssl rand -base64 48 | tr -d '\n/+=' | cut -c1-48; }

umask 077
cat > .env <<ENV
# --- Which images to run (change TAG to deploy another version)
REGISTRY=$1
TAG=$2
# --- Public address of the site (browser Origin check of the BFF)
PUBLIC_URL=$3

# --- Secrets, generated on $(date -u +%Y-%m-%d). Keep this file; never commit it.
# PostgreSQL password (backend, simple-backend)
DB_PASSWORD=$(secret)
# RabbitMQ password (backend, simple-backend)
RABBITMQ_PASSWORD=$(secret)
# Redis password (frontend BFF sessions)
REDIS_PASSWORD=$(secret)
# backend: HS256 key that signs access tokens
JWT_SECRET=$(secret)
# simple-backend: HS256 key that signs its tokens
SIMPLE_JWT_SECRET=$(secret)
# frontend BFF: encrypts the session cookie (base64, 32 bytes)
BFF_SESSION_SECRET=$(openssl rand -base64 32)
# shared by the BFF and both backends (X-Service-Key)
BFF_SERVICE_KEY=$(secret)
# password of the user "admin", created on the first start
ADMIN_PASSWORD=Ng!$(openssl rand -hex 12)7
ENV
echo "Created .env. Admin password: grep ADMIN_PASSWORD .env"
