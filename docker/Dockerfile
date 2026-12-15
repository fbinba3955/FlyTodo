# FlyTodo 单镜像 All-in-One Dockerfile（适合 docker run 一条命令部署，仅需挂载 /data）
# 构建方式：cd docker && docker build -t fbinba3955/flytodo .
# 运行方式：docker run -d --name flytodo -p 8080:80 -v ./data:/data --restart unless-stopped fbinba3955/flytodo:latest

# Stage 1: 构建 Nuxt 4 静态前端（纯静态产物，在宿主机原生架构构建一次复用给多架构目标）
FROM --platform=$BUILDPLATFORM node:24-alpine AS frontend-builder
WORKDIR /src
RUN corepack enable && corepack prepare pnpm@10.14.0 --activate
COPY frontend/package.json frontend/pnpm-lock.yaml* ./
ARG NPM_REGISTRY=https://registry.npmmirror.com
RUN pnpm install --no-frozen-lockfile --registry=${NPM_REGISTRY}
COPY frontend/ ./
RUN pnpm generate

# Stage 2: 合并 FastAPI 后端 + Nginx 网关
FROM python:3.12-slim

LABEL org.opencontainers.image.title="FlyTodo" \
      org.opencontainers.image.description="Self-hosted multimodal TODO & Event Notebook powered by AI and SQLite" \
      org.opencontainers.image.source="https://github.com/fbinba3955/FlyTodo" \
      org.opencontainers.image.licenses="MIT"

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    DATA_DIR=/data \
    MIGRATIONS_DIR=/app/migrations

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends \
    nginx \
    libjpeg-dev \
    zlib1g-dev \
    libwebp-dev \
    curl \
    && rm -rf /var/lib/apt/lists/* \
    && rm -f /etc/nginx/sites-enabled/default /etc/nginx/conf.d/default.conf

COPY backend/requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r /app/requirements.txt

COPY backend/app /app/app
COPY backend/migrations /app/migrations
COPY --from=frontend-builder /src/.output/public /usr/share/nginx/html
COPY deploy/nginx/default.conf /etc/nginx/conf.d/default.conf

# 单容器模式下 Nginx 反代到本机 127.0.0.1:8000，并校验配置
RUN sed -i 's|http://backend:8000|http://127.0.0.1:8000|g' /etc/nginx/conf.d/default.conf \
    && nginx -t \
    && mkdir -p /data

VOLUME ["/data"]
EXPOSE 80

HEALTHCHECK --interval=15s --timeout=5s --retries=5 --start-period=10s \
  CMD curl -fsS http://127.0.0.1:8000/api/v1/system/health || exit 1

CMD ["sh", "-c", "nginx && exec uvicorn app.main:app --host 127.0.0.1 --port 8000"]
