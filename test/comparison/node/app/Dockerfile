FROM node:22-slim
ARG CLIENT_VERSION=0.13.0
ARG PRISMA_VERSION=7.10.1
ARG TYPEORM_VERSION=1.1.4
RUN apt-get update -qq && apt-get install -qq -y openssl > /dev/null
WORKDIR /app
RUN npm init -y > /dev/null && npm install --no-audit --no-fund @lambdaorm/data-gateway-client-node@${CLIENT_VERSION} \
  prisma@${PRISMA_VERSION} @prisma/client@${PRISMA_VERSION} @prisma/adapter-pg@${PRISMA_VERSION} \
  typeorm@${TYPEORM_VERSION} reflect-metadata pg@8.23.1 pg-query-stream
COPY schema.prisma prisma.config.mjs ./
RUN npx prisma generate
COPY *.mjs ./
ENV NODE_ENV=production CLIENT="data-gateway-client-node ${CLIENT_VERSION}, Prisma ${PRISMA_VERSION}, TypeORM ${TYPEORM_VERSION} (Node 22)"
CMD ["node", "main.mjs"]
