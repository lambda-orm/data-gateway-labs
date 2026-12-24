FROM node:22-slim
ARG CLIENT_VERSION=0.12.0
WORKDIR /app
RUN npm init -y > /dev/null && npm install --no-audit --no-fund @lambdaorm/data-gateway-client-node@${CLIENT_VERSION}
COPY main.mjs .
ENV CLIENT="@lambdaorm/data-gateway-client-node ${CLIENT_VERSION} (Node 22)"
CMD ["node", "main.mjs"]
