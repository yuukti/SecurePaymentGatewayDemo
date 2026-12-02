# Stage 1: Build Angular 19 Production Bundle
FROM node:22.14.0-alpine AS builder
WORKDIR /app
COPY package.json ./
RUN npm install
COPY . .
RUN npm run build

# Stage 2: Minimal Node Runtime Serving Angular SPA + HMAC BFF Signer
FROM node:22.14.0-alpine
WORKDIR /app
RUN addgroup -S appgroup && adduser -S -u 1002 -G appgroup appuser
COPY package.json server.mjs ./
RUN npm install --omit=dev express
COPY --from=builder --chown=appuser:appgroup /app/dist ./dist
USER appuser
EXPOSE 4200
CMD ["node", "server.mjs"]
