# FlyTodo Docker 版（v1.0.2 · SQLite 轻量版）

FlyTodo 一期前后端分离 Docker 项目，无需外部数据库，所有数据单目录持久化：
- **后端**：Python 3.12 + FastAPI + Uvicorn + **SQLite 3（aiosqlite + WAL 模式）** + Pillow + httpx + cryptography + pwdlib[argon2]
- **前端**：Nuxt 4 + Vue 3 + TypeScript（`pnpm`，简洁大气浅色 / 深色 / 跟随系统双主题）
- **网关与编排**：Nginx + Docker Compose（仅 `backend` + `web` 两个轻量容器）

## 目录结构

```text
docker/
├── docker-compose.yml        # 一键编排 backend / web(nginx)
├── .env.example              # 环境变量配置模板
├── backend/                  # FastAPI 后端与 SQLite 迁移脚本
│   ├── Dockerfile
│   ├── requirements.txt
│   ├── migrations/
│   └── app/
├── frontend/                 # Nuxt 4 SPA 前端
│   ├── Dockerfile
│   ├── package.json
│   └── app/
└── deploy/
    ├── nginx/default.conf    # 静态托管 + /api/ 反代 + SSE 长连接配置
    └── backup/backup.sh      # SQLite 在线备份与原图目录归档脚本
```

## 快速启动（仅需映射 `./data:/data`，零额外配置）

无需手动配置数据库或 `.env`：首次启动会自动在 `/data/.secret_key` 生成并持久化加密密钥，SQLite 数据库（`flytodo.db`）和全部原图/缩略图/音频（`uploads/`）均存储在 `/data` 目录中。

### 直接使用 Docker Hub 镜像（支持 `linux/amd64` 与 `linux/arm64`）

```bash
docker run -d \
  --name flytodo \
  -p 8080:80 \
  -v ./data:/data \
  --restart unless-stopped \
  fbinba3955/flytodo:latest
```

### 源码构建（Docker Compose 双容器）

```bash
cd docker
docker compose up -d --build
```

启动完成后访问 `http://localhost:8080`（端口可通过 `APP_PORT=18080` 或 `-p 18080:80` 任意映射）：
1. 首次访问会自动进入 `/setup` 初始化向导，创建首个超级管理员账户（并自动初始化不可删除的“默认事件簿”）；日常登录页仅提供登录，成员账号由管理员在 `/admin` 统一创建。
2. 可在向导第 2 步或进入管理后台 `/admin` 配置 OpenAI 兼容全模态大模型（推荐使用支持图片 + 音频 + 文字的 `qwen3.8-omni-flash`）并测试连通性。
3. 配置可用默认模型后，提交事件（文字 / 图片 / 音频）默认启用“AI 分析保存”，也可随时切换“原样保存”，并支持将事件一键「转化为笔记」。
4. 每个账号均可在「个人设置 (`/settings`)」创建个人 **API Token Key (`ftk_...`)**，通过 `Authorization: Bearer`、`X-API-Key` 或 `?api_key=` 调用全量接口读取和编辑数据。

## 数据持久化与备份

持久化数据全部位于 `docker/data/`（容器内挂载 `/data`）：
- `docker/data/flytodo.db`：SQLite 数据库单文件（开启 WAL 与外键约束）
- `docker/data/uploads/`：事件原图、WebP 缩略图与事件簿封面图

执行在线备份：
```bash
./deploy/backup/backup.sh
```
