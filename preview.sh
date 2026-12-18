#!/bin/sh
set -eu
cd "$(dirname "$0")"
# Compose prefers shell variables over --env-file: never let the development
# environment (DB_PASSWORD...) leak into the preview.
unset PREVIEW_UID PREVIEW_GID DB_PASSWORD RABBITMQ_PASSWORD REDIS_PASSWORD \
  BFF_SESSION_SECRET PREVIEW_PASSWORD BFF_SERVICE_KEY SIMPLE_JWT_SECRET
compose() {
  docker compose --env-file secrets/preview/.env -f compose.preview.yaml "$@"
}
case "${1:-up}" in
  stop|start|ps|logs|down) compose "$@"; exit ;;
  up) ;;
  *) echo "Usage: ./preview.sh [up|start|stop|ps|logs|down]" >&2; exit 2 ;;
esac
(
  umask 077
  mkdir -p secrets/preview/jwt
  cd secrets/preview
  if [ ! -f .env ]; then
    cat > .env <<ENV
PREVIEW_UID=$(id -u)
PREVIEW_GID=$(id -g)
DB_PASSWORD=$(openssl rand -hex 24)
RABBITMQ_PASSWORD=$(openssl rand -hex 24)
REDIS_PASSWORD=$(openssl rand -hex 24)
BFF_SESSION_SECRET=$(openssl rand -base64 32)
PREVIEW_PASSWORD=Ng!$(openssl rand -hex 12)7
ENV
  fi
  # Added after the first version: appended to existing .env files too
  grep -q '^BFF_SERVICE_KEY=' .env || echo "BFF_SERVICE_KEY=$(openssl rand -hex 32)" >> .env
  grep -q '^SIMPLE_JWT_SECRET=' .env || echo "SIMPLE_JWT_SECRET=$(openssl rand -hex 32)" >> .env
  if [ ! -f jwt/private.pem ]; then
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out jwt/private.pem
  fi
  openssl pkey -in jwt/private.pem -pubout -out jwt/public.pem
)
compose config -q
(cd prueba/src/backend && ./gradlew bootJar)
(cd prueba/src/simple-backend && ./gradlew bootJar)
(
  cd prueba/src/frontend
  if [ ! -d node_modules ]; then npm ci; fi
  npm run build
  # SSR external packages need their production dependencies, including Express.
  cp package.json package-lock.json dist/frontend/server/
  (cd dist/frontend/server && npm ci --omit=dev --ignore-scripts --prefer-offline --no-audit --no-fund)
)
compose up -d --build --wait --wait-timeout 240
# The bootstrap only creates the admin on an empty database: give an admin
# created before emails existed the preview address (idempotent).
compose exec -T postgres psql -q -U northgate -d northgate -c \
  "UPDATE write_model.users SET email = 'admin@northgate.test' WHERE username = 'admin' AND email IS NULL"
echo 'http://127.0.0.1:4201/login — admin or admin@northgate.test (PREVIEW_PASSWORD in secrets/preview/.env)'
echo 'http://127.0.0.1:8026 — Mailpit: the emails the preview sends'
