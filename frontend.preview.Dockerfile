FROM node:24-alpine
WORKDIR /app
COPY browser ./browser
COPY server ./server
USER node
CMD ["node","server/server.mjs"]
