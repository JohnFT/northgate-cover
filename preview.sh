#!/bin/sh
# Local preview of the whole stack in Docker (see PREVIEW.md).
# Needs only Docker (Compose v2) and OpenSSL: the images compile the code.
set -eu
cd "$(dirname "$0")"

ENV_FILE=secrets/preview/.env

# Compose prefers shell variables over --env-file: never let the development
# environment (DB_PASSWORD...) leak into the preview.
unset DB_PASSWORD RABBITMQ_PASSWORD REDIS_PASSWORD JWT_SECRET SIMPLE_JWT_SECRET \
  BFF_SESSION_SECRET BFF_SERVICE_KEY PREVIEW_PASSWORD

compose() {
  docker compose --env-file "$ENV_FILE" -f preview/compose.yaml "$@"
}

case "${1:-up}" in
  stop|start|ps|logs|down) compose "$@"; exit ;;
  up) ;;
  *) echo "Usage: ./preview.sh [up|start|stop|ps|logs|down]" >&2; exit 2 ;;
esac

# 1. Secrets: generated once, kept in secrets/preview/.env (git-ignored).
#    Adds any variable an older file lacks; never changes existing values.
(
  umask 077
  mkdir -p "$(dirname "$ENV_FILE")"
  touch "$ENV_FILE"
  add() { # add NAME VALUE COMMENT
    grep -q "^$1=" "$ENV_FILE" || printf '# %s\n%s=%s\n' "$3" "$1" "$2" >> "$ENV_FILE"
  }
  add DB_PASSWORD "$(openssl rand -hex 24)" "PostgreSQL password (backend, simple-backend)"
  add RABBITMQ_PASSWORD "$(openssl rand -hex 24)" "RabbitMQ password (backend, simple-backend)"
  add REDIS_PASSWORD "$(openssl rand -hex 24)" "Redis password (frontend BFF sessions)"
  add JWT_SECRET "$(openssl rand -base64 48)" "backend: HS256 key that signs access tokens"
  add SIMPLE_JWT_SECRET "$(openssl rand -hex 32)" "simple-backend: HS256 key that signs its tokens"
  add BFF_SESSION_SECRET "$(openssl rand -base64 32)" "frontend BFF: encrypts the session cookie"
  add BFF_SERVICE_KEY "$(openssl rand -hex 32)" "shared by the BFF and both backends (X-Service-Key)"
  add PREVIEW_PASSWORD "Ng!$(openssl rand -hex 12)7" "password of the admin user (admin / admin@northgate.test)"
  # No longer used: the containers no longer run as the host user.
  sed -i.bak '/^PREVIEW_[UG]ID=/d' "$ENV_FILE" && rm -f "$ENV_FILE.bak"
)

# 2. Build the images and start everything.
compose config -q
compose up -d --build --wait --wait-timeout 600

echo 'http://127.0.0.1:4201/login — admin or admin@northgate.test (PREVIEW_PASSWORD in secrets/preview/.env)'
echo 'http://localhost:4202/login — the same app on the simple backend'
echo 'http://127.0.0.1:8026 — Mailpit: the emails the preview sends'
