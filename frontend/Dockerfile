FROM node:22-alpine AS dependencias
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

FROM node:22-alpine AS build
WORKDIR /app
COPY --from=dependencias /app/node_modules node_modules
COPY . .
# O endereco da API entra no repasse de /api na hora do build (next.config.ts), por isso
# chega como argumento de build, e nao so como variavel em tempo de execucao.
ARG API_URL=http://backend:8080
ENV NEXT_TELEMETRY_DISABLED=1 API_URL=$API_URL
RUN npm run build

# Imagem final: so o servidor "standalone" do Next, sem node_modules de desenvolvimento.
FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
COPY --from=build /app/.next/standalone ./
COPY --from=build /app/.next/static .next/static
COPY --from=build /app/public public
USER node
EXPOSE 3000
CMD ["node", "server.js"]
