# Northgate frontend: Angular SSR server with the BFF (port 4000).
# This is the only container that should be public (behind HTTPS).
#
# Build:   docker build -t northgate-frontend prueba/src/frontend
# For AWS from an ARM Mac add: --platform linux/amd64
#
# Runtime environment (secrets marked *):
#   BFF_PUBLIC_ORIGINS     public URL(s) of the site, comma separated (https://app.example.com)
#   BFF_BACKEND_URL        main backend, e.g. http://backend:8080
#   BFF_SIMPLE_BACKEND_URL simple backend, e.g. http://simple-backend:8081
#   BFF_BACKEND            current (default) or simple: which backend the app uses
#   BFF_SESSION_SECRET *   session cookie key, base64 >= 32 bytes (openssl rand -base64 32)
#   BFF_SERVICE_KEY *      same value as the backends
#   BFF_REDIS_URL *        redis://:password@host:6379 (rediss:// for TLS); sessions
#   BFF_SMTP_URL *         smtp(s)://user:password@host:port; forgotten-password emails
#   BFF_MAIL_FROM          sender address
#   BFF_COOKIE_SECURE      default true; false only for plain-HTTP local use
#   BFF_TRUST_PROXY        behind a load balancer (AWS ALB): 1
#   BFF_DEFAULT_LOCALE (es|en), BFF_CURRENCY (EUR)

# --- 1. Build Angular (browser bundle + SSR server) ---
FROM node:24-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# --- 2. Run it with production dependencies only ---
FROM node:24-alpine
WORKDIR /app
COPY --from=build /src/dist/frontend/browser ./browser
COPY --from=build /src/dist/frontend/server ./server
# The SSR bundle keeps some packages external (Express among them).
COPY package.json package-lock.json ./server/
RUN cd server && npm ci --omit=dev --ignore-scripts --no-audit --no-fund
ENV NODE_ENV=production PORT=4000
EXPOSE 4000
USER node
HEALTHCHECK --interval=10s --timeout=4s --start-period=20s --retries=5 \
  CMD node -e "fetch('http://127.0.0.1:4000/api/auth/csrf').then(r=>process.exit(r.ok?0:1),()=>process.exit(1))"
CMD ["node", "server/server.mjs"]
