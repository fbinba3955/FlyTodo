<p align="center">
  <img src="./docs/brand/flytodo-icon.svg" width="96" height="96" alt="FlyTodo Logo" />
</p>

<h1 align="center">FlyTodo</h1>

<p align="center">
  <strong>多模态图片 & 音频驱动的私有化多账户事件簿与待办工具</strong>
</p>

<p align="center">
  <img alt="FastAPI" src="https://img.shields.io/badge/FastAPI-0.116-009688?style=flat-square" />
  <img alt="Nuxt 4" src="https://img.shields.io/badge/Nuxt-4-00DC82?style=flat-square" />
  <img alt="SQLite" src="https://img.shields.io/badge/SQLite-WAL-003B57?style=flat-square" />
  <img alt="Docker" src="https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" />
</p>

---

**FlyTodo** 面向个人与小团队自建部署，把日常散落在微信截图、白板照片、语音备忘与单据中的非结构化线索，一键沉淀为**可执行的待办事项 + 可检索的图片总结 + 永久留存的原图/音频附件**。

## 核心特性

- **事件簿组织体系**：每个账户自带不可删除的「默认事件簿」，支持创建自定义事件簿（名称、简介、主题色/封面图），并按事件簿维度独立维护与筛选标签；底层已预留 `event_book_members` 权限表以便后续平滑拓展共享事件簿。
- **一体化大输入框 & 附件记录**：单个大输入框自由书写事件内容，支持点选、拖拽或直接 `⌘V / Ctrl+V` 粘贴剪贴板中的**图片与音频文件**作为底部附件提交。
- **双保存模式（AI 分析 / 原样保存）**：
  - 配置可用的 OpenAI 兼容视觉大模型（GPT-4o、通义千问 Qwen-VL、智谱 GLM-4V、聚合网关或本地 Ollama）后默认启用 **AI 分析保存**，后台异步提取待办、生成图片综合总结，并**优先复用当前事件簿已有标签**，通过 SSE 实时无刷新推送结果。
  - 随时支持切换为 **原样保存**（零模型消耗，事后可一键补跑 AI）。
- **笔记式事件详情 & 一键搞定归档**：
  - 单条事件支持沉浸式笔记阅读与全量手动编辑（标题、简介、AI 总结、标签、增删/排序图片、增删/播放音频、跨事件簿迁移、关联待办管理）。
  - 整篇事件支持一键标记 **「✓ 搞定」** 放入归档，随时在「进行中 / 已归档」间切换回顾或恢复。
- **多账户与隐私安全**：
  - 首次访问 `/setup` 引导创建首个管理员账户（完成后自动锁定，亦支持环境变量静默初始化）；支持管理员建号、团队邀请码注册与多设备会话管理。
  - Argon2id 密码哈希、Fernet 加密存储大模型 API Key、短期 HMAC-SHA256 签名 URL 保护所有图片与音频访问。
- **轻量零依赖 & 双主题**：
  - **SQLite 3（WAL 模式）**单文件数据库，无需额外数据库容器，数据全部集中在 `docker/data/` 目录，迁移备份极简。
  - 简洁大气的 **浅色 / 深色 / 跟随系统** 三态主题。

## 快速开始（Docker 零配置部署，仅需映射 `data` 目录）

无需配置数据库、无需手动创建 `.env`（首次启动会自动在 `/data/.secret_key` 生成持久化加密密钥，数据库与图片/音频全部存放在 `/data`）：

### 方式一：Docker Compose（推荐）

```bash
git clone https://github.com/fbinba3955/FlyTodo.git
cd FlyTodo/docker
docker compose up -d --build
```

### 方式二：单容器 `docker run`

```bash
cd FlyTodo/docker
docker build -t flytodo .
docker run -d --name flytodo -p 8080:80 -v ./data:/data flytodo
```

启动后访问 `http://localhost:8080`：
1. 首次打开自动跳转 `/setup`，创建首个管理员账户并自动初始化「默认事件簿」。
2. 在向导第二步或管理后台 `/admin` 配置 OpenAI 兼容视觉大模型并点击「测试视觉连通性」。
3. 返回工作台即可粘贴截图/上传音频开始使用。

> 如需自定义端口或静默初始化管理员，可参考 [docker/.env.example](./docker/.env.example)。

### 数据备份

```bash
cd docker
./deploy/backup/backup.sh
```

## 本地直接运行（前后端热更新，无需 Docker）

### 后端（Python 3.11+）

```bash
cd docker/backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```

### 前端（Node.js >= 20.19 & pnpm）

```bash
cd docker/frontend
pnpm install
pnpm dev
```

开发模式下访问 `http://localhost:3000`，`/api/*` 会自动代理至 `http://127.0.0.1:8000`。

## 仓库目录结构

```text
FlyTodo/
├── docs/
│   ├── FlyTodo架构与设计文档.md      # 架构、数据模型、API 契约与扩展蓝图
│   ├── brand/                        # 品牌矢量图标与展示页
│   └── prototype/                    # 浅色/深色交互原型
├── docker/                           # 【一期】前后端分离 Docker 服务（FastAPI + SQLite + Nuxt 4 + Nginx）
│   ├── backend/
│   ├── frontend/
│   ├── deploy/
│   └── docker-compose.yml
├── android/                          # 【二期】Android 原生客户端（Kotlin + Jetpack Compose）
└── harmonyos/                        # 【二期】纯血鸿蒙原生客户端（HarmonyOS NEXT / ArkTS）
```

## 路线图

- [x] **一期（已完成）**：Docker 前后端分离版（多账户初始化、事件簿与标签、大输入框图文/音频附件、异步多模态 AI 提取与已有标签复用、笔记式编辑、一键搞定归档、浅/深双主题）
- [ ] **二期（规划中）**：Android 原生客户端（系统分享直传图片、离线草稿队列、本地到期提醒）
- [ ] **二期（规划中）**：HarmonyOS NEXT 纯血鸿蒙原生客户端（Share Kit 直传、后台代理提醒）
- [ ] **后续拓展**：事件簿级小团队共享与待办指派

## License

本项目基于 [MIT License](./LICENSE) 开源。
