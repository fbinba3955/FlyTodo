# Stage 1: 构建 Nuxt 4 静态产物（构建上下文为 docker/ 目录）
FROM node:24-alpine AS builder

WORKDIR /src

RUN corepack enable && corepack prepare pnpm@10.14.0 --activate

COPY frontend/package.json frontend/pnpm-lock.yaml* ./
ARG NPM_REGISTRY=https://registry.npmmirror.com
RUN pnpm install --no-frozen-lockfile --registry=${NPM_REGISTRY}

COPY frontend/ ./
RUN pnpm generate

# Stage 2: Nginx 托管静态资源并反向代理 /api/
FROM nginx:alpine

RUN rm -f /etc/nginx/conf.d/default.conf

COPY deploy/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /src/.output/public /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
