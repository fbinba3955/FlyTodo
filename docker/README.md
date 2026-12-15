# FlyTodo Docker 版（一期 · SQLite 轻量版）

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

```bash
cd docker
docker compose up -d --build
```

也支持单镜像 `docker run` 一条命令运行：

```bash
cd docker
docker build -t flytodo .
docker run -d --name flytodo -p 8080:80 -v ./data:/data flytodo
```

启动完成后访问 `http://localhost:8080`（端口可在 `.env` 中通过 `APP_PORT` 修改）：
1. 首次访问会自动进入 `/setup` 初始化向导，创建首个超级管理员账户（并自动初始化不可删除的“默认事件簿”）。
2. 可在向导第 2 步或进入管理后台 `/admin` 配置 OpenAI 兼容多模态视觉大模型（如通义千问 VL、GPT-4o、智谱 GLM-4V、本地 Ollama）并点击“测试视觉连通性”。
3. 配置可用默认模型后，提交事件（1~9 张图片 + 简介）默认选中“大模型分析保存”，也可随时切换为“原样保存”。

## 数据持久化与备份

持久化数据全部位于 `docker/data/`（容器内挂载 `/data`）：
- `docker/data/flytodo.db`：SQLite 数据库单文件（开启 WAL 与外键约束）
- `docker/data/uploads/`：事件原图、WebP 缩略图与事件簿封面图

执行在线备份：
```bash
./deploy/backup/backup.sh
```
