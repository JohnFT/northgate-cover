#!/bin/sh
set -eu
cd "$(dirname "$0")"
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
  if [ ! -f jwt/private.pem ]; then
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out jwt/private.pem
  fi
  openssl pkey -in jwt/private.pem -pubout -out jwt/public.pem
)
compose config -q
(cd backend && ./gradlew bootJar)
(
  cd frontend
  if [ ! -d node_modules ]; then npm ci; fi
  npm run build
  # SSR external packages need their production dependencies, including Express.
  cp package.json package-lock.json dist/frontend/server/
  (cd dist/frontend/server && npm ci --omit=dev --ignore-scripts --prefer-offline --no-audit --no-fund)
)
compose up -d --build --wait --wait-timeout 240
echo 'http://127.0.0.1:4201/login — admin (PREVIEW_PASSWORD in secrets/preview/.env)'
