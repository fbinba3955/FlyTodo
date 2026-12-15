<p align="center">
  <img src="./docs/brand/flytodo-icon.svg" width="96" height="96" alt="FlyTodo Logo" />
</p>

<h1 align="center">FlyTodo</h1>

<p align="center">
  <strong>多模态图片 & 音频驱动的私有化多账户事件簿与待办工具</strong>
</p>

<p align="center">
  <img alt="Version" src="https://img.shields.io/badge/Version-v1.0.2-18181B?style=flat-square" />
  <img alt="FastAPI" src="https://img.shields.io/badge/FastAPI-0.116-009688?style=flat-square" />
  <img alt="Nuxt 4" src="https://img.shields.io/badge/Nuxt-4-00DC82?style=flat-square" />
  <img alt="SQLite" src="https://img.shields.io/badge/SQLite-WAL-003B57?style=flat-square" />
  <img alt="Docker" src="https://img.shields.io/badge/Docker%20Hub-fbinba3955%2Fflytodo-2496ED?style=flat-square" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" />
</p>

---

**FlyTodo** 面向个人与小团队自建部署，把日常散落在微信截图、白板照片、语音备忘与单据中的非结构化线索，一键沉淀为**可执行的待办事项 + 可检索的图片总结 + 永久留存的原图/音频附件**。

## 核心特性

- **事件簿 & 笔记体系**：每个账户自带不可删除的「默认事件簿」，支持创建自定义事件簿（名称、简介、主题色/封面图）与独立标签管理；支持将任意事件一键 **「转化为笔记」**（原待办自动转为 Markdown 普通记录并从待办列表消失），笔记挂载在事件簿下且不混入事件流，并在专属「笔记」页统一汇总检索；底层预留 `event_book_members` 权限表以便后续拓展小团队共享。
- **一体化大输入框 & Markdown 录入**：单个大输入框原生支持 **Markdown 书写与实时预览**，支持点选、拖拽或直接 `⌘V / Ctrl+V` 粘贴剪贴板中的**图片与音频文件**作为底部附件提交。
- **全模态双保存模式（AI 分析 / 原样保存）**：
  - 推荐配置支持「文字 + 图片 + 音频」的 OpenAI 兼容**全模态大模型**（例如阿里云百炼 `qwen3.8-omni-flash`），后台异步联合分析文字、图片与音频原声，自动生成**列表一句话简洁总结**、**详情结构化 Markdown 关键信息提取（时间、地点、事件、账号、邮箱、金额/单号等）**、**独立可操作待办**并**优先复用当前事件簿已有标签**，通过 SSE 实时推送。
  - 随时支持切换为 **原样保存**（列表直接展示 Markdown 正文，事后可一键补跑 AI）。
- **笔记式详情、待办管理与手机端适配**：
  - 工作台默认展示「全部待办」，待办事项默认**无截止日期**（按需设置），支持快速状态切换、优先级与筛选。
  - 单条事件支持沉浸式 Markdown 阅读与全量编辑，支持补充/删除图片与音频、一键 **「✓ 搞定归档」**、**「转化为笔记」** 或直接删除。
  - 网页版深度适配手机移动端浏览器（底部对称导航、悬浮快记按钮、底部抽屉弹窗、防 iOS 自动缩放与 PWA 添加到主屏幕）。
- **个人 API Token Key（全量开放接口）**：
  - 每个账号均可在「个人设置 (`/settings`)」创建、管理与吊销自己的 `ftk_...` 密钥（支持永久有效或 30/90/365 天有效期，数据库仅存 SHA-256 哈希，明文仅创建时展示一次）。
  - 支持通过 `Authorization: Bearer ftk_...`、`X-API-Key: ftk_...` 或 `?api_key=ftk_...` 调用全量账号接口（事件簿、标签、事件、笔记、待办、补充图片/音频、AI 重解析、SSE 实时流及受保护附件下载），方便接入快捷指令、自动化脚本或 AI Agent。
- **多账户与隐私安全**：
  - 首次访问 `/setup` 引导创建首个管理员账户（完成后自动锁定，亦支持环境变量静默初始化）；登录页保持纯净仅提供登录，默认由管理员在 `/admin` 统一创建成员账号，并支持多设备会话管理。
  - Argon2id 密码哈希、Fernet 加密存储大模型 API Key、短期 HMAC-SHA256 签名 URL 保护所有图片与音频访问。
- **轻量零依赖 & 双主题**：
  - **SQLite 3（WAL 模式）**单文件数据库，无需额外数据库容器，数据全部集中在 `docker/data/` 目录，迁移备份极简。
  - 简洁大气的 **浅色 / 深色 / 跟随系统** 三态主题。

## 快速开始（Docker 零配置部署，仅需映射 `data` 目录）

无需配置数据库、无需手动创建 `.env`（首次启动会自动在 `/data/.secret_key` 生成持久化加密密钥，数据库与图片/音频全部存放在 `/data`）：

### 方式一：直接拉取 Docker Hub 官方镜像（最简推荐，支持 `amd64` / `arm64`）

```bash
docker run -d \
  --name flytodo \
  -p 8080:80 \
  -v ./data:/data \
  --restart unless-stopped \
  fbinba3955/flytodo:latest
```

或使用极简 `docker-compose.yml`：

```yaml
services:
  flytodo:
    image: fbinba3955/flytodo:latest
    container_name: flytodo
    restart: unless-stopped
    ports:
      - "8080:80"   # 宿主机端口可按需修改
    volumes:
      - ./data:/data
```

### 方式二：源码构建 Docker Compose（前后端分离双容器）

```bash
git clone https://github.com/fbinba3955/FlyTodo.git
cd FlyTodo/docker
docker compose up -d --build
```

启动后访问 `http://localhost:8080`：
1. 首次打开自动跳转 `/setup`，创建首个管理员账户并自动初始化「默认事件簿」。
2. 在向导第二步或管理后台 `/admin` 配置 OpenAI 兼容全模态大模型（推荐 `qwen3.8-omni-flash`）并点击测试连通性。
3. 返回工作台即可粘贴截图、上传音频或直接输入 Markdown 开始使用。

> 如需自定义端口或静默初始化管理员，可参考 [docker/.env.example](./docker/.env.example)。

### 数据备份

```bash
cd docker
./deploy/backup/backup.sh
```

## 个人 API Token Key 调用示例

每个账号登录后，在 **个人设置 (`/settings`) -> API Token Key** 即可创建 `ftk_...` 密钥，支持 `Authorization: Bearer <KEY>`、`X-API-Key: <KEY>` 或 `?api_key=<KEY>` 访问所属账号的全部读写接口：

```bash
# 1. 获取事件簿列表
curl -s "http://localhost:8080/api/v1/books" \
  -H "Authorization: Bearer ftk_你的密钥"

# 2. 获取全部待办 / 事件 / 笔记（entry_type=event 或 note）
curl -s "http://localhost:8080/api/v1/todos?view=all" -H "X-API-Key: ftk_你的密钥"
curl -s "http://localhost:8080/api/v1/events?entry_type=note" -H "X-API-Key: ftk_你的密钥"

# 3. 新增待办 / 编辑待办
curl -s -X POST "http://localhost:8080/api/v1/todos" \
  -H "X-API-Key: ftk_你的密钥" -H "Content-Type: application/json" \
  -d '{"title":"整理本周需求","priority":"medium"}'

curl -s -X PATCH "http://localhost:8080/api/v1/todos/<TODO_ID>" \
  -H "X-API-Key: ftk_你的密钥" -H "Content-Type: application/json" \
  -d '{"status":"done"}'

# 4. 提交图文事件 / 给已有事件补充图片 / 修改内容 / 转化为笔记
curl -s -X POST "http://localhost:8080/api/v1/events" \
  -H "X-API-Key: ftk_你的密钥" \
  -F "note=会议纪要截图" -F "save_mode=ai" -F "images=@/path/to/photo.png"

curl -s -X POST "http://localhost:8080/api/v1/events/<EVENT_ID>/images" \
  -H "X-API-Key: ftk_你的密钥" \
  -F "images=@/path/to/extra.png"

curl -s -X PATCH "http://localhost:8080/api/v1/events/<EVENT_ID>" \
  -H "X-API-Key: ftk_你的密钥" -H "Content-Type: application/json" \
  -d '{"title":"更新后的标题","note":"更新后的 Markdown 正文"}'

curl -s -X POST "http://localhost:8080/api/v1/events/<EVENT_ID>/convert-to-note" \
  -H "X-API-Key: ftk_你的密钥"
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

- [x] **一期（已完成 · v1.0.2）**：Docker 前后端分离版与单镜像版（管理员初始化与统一建号、事件簿与标签管理、大输入框图文/音频附件与 Markdown 录入、全模态大模型提取与已有标签复用、笔记体系与一键转化、默认无截止日期待办、个人 API Token Key 全量开放接口、移动端 Web 适配、浅/深双主题）
- [ ] **二期（开发中）**：Android 原生客户端（Kotlin + Jetpack Compose，系统分享直传、草稿箱、事件簿/待办/笔记）
- [ ] **二期（开发中）**：HarmonyOS NEXT 纯血鸿蒙原生客户端（ArkTS，沉浸光感视觉、事件簿/待办/笔记）
- [ ] **后续拓展**：事件簿级小团队共享与待办指派

## License

本项目基于 [MIT License](./LICENSE) 开源。
