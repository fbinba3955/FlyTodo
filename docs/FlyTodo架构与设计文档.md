# FlyTodo 架构与设计文档

> **文档状态**：一期已实现上线（SQLite WAL + 图片/音频附件 + 事件搞定归档 + 浅/深双主题）  
> **技术栈**：Python FastAPI + aiosqlite (SQLite 3 WAL) + Nuxt 4 + Nginx + Docker Compose  
> **适用范围**：一期 Docker 前后端分离服务 & 二期 Android / HarmonyOS NEXT 原生双端扩展预留

---

## 1. 产品定位、核心概念与分期规划

### 1.1 核心痛点与价值

日常工作和生活中，大量待办事项天然以**非结构化图片**的形式出现：微信/企业微信聊天截图、白板会议纪要、纸质便签、活动通知海报、单据拍照等。

**FlyTodo** 面向**小团队私有化自建**场景，围绕“**事件簿 -> 事件（多图+简介） -> 标签 / 总结 / 待办**”构建一套多账户、多模态图片驱动的 TODO 管理工具：
- 单用户内以**事件簿**为顶层组织容器（含不可删除的默认事件簿，支持自定义创建）。
- 每一次提交（1~N 张图片 + 简介）保存为一条**事件**，支持**原样保存**或**大模型分析保存**（配置可用大模型后默认启用 AI 分析）。
- 大模型不仅提取待办事项与生成图片综合总结，还会**优先复用当前事件簿已有标签**并自动总结相关标签，同时永久保留原图、允许用户随时手动编辑单条事件的全部内容。

### 1.2 核心领域术语表

| 术语 | 英文标识 | 定义与规则 |
| :--- | :--- | :--- |
| **事件簿** | `EventBook` (`event_books`) | 单用户内组织事件、待办与标签的基本容器。包含**名字、封面、简介**。每个用户初始自动创建一个**默认事件簿（不可删除）**，未指定归属的提交默认放入其中；用户可自由创建、编辑、删除自定义事件簿。后续团队共享协作也直接以事件簿为授权粒度。 |
| **事件** | `Event` (`events`) | 用户的每一次提交，包含 **1~N 张图片 + 简介**。支持**原样保存**与**大模型分析保存**（已配置可用大模型时默认后者）。单条事件生成后，用户可随时手动修改简介、总结、图片、标签、所属事件簿及关联待办。 |
| **事件簿标签** | `Tag` (`event_book_tags`) | 归属于具体**事件簿**的分类标签。支持用户手动创建/维护，也支持大模型分析时**优先匹配该事件簿已有标签**，必要时自动沉淀新标签。用于按标签筛选事件与待办。 |
| **待办事项** | `Todo` (`todos`) | 具体可执行的任务项。既可由大模型从事件图片中自动拆解生成（绑定对应 `event_id`），也可由用户在某条事件下或事件簿内直接手动新增，支持优先级、截止时间、到期提醒与完成状态流转。 |

### 1.3 分期边界

| 阶段 | 交付目录 | 核心交付物 | 关键目标 |
| :--- | :--- | :--- | :--- |
| **一期（当前重点）** | `docker/` | 后端 API + Web 前端 + Docker Compose 部署包 | 跑通全链路闭环：Docker 首次初始化管理员、多账户独立空间、事件簿管理、事件双模式提交（原样 / AI 分析）、事件簿标签体系与筛选、原图留存、单事件全量手动编辑、待办管理与新建，固化 `/api/v1` 多端接口契约 |
| **二期（原生双端）** | `android/`<br>`harmonyos/` | Android 原生 App（Kotlin + Compose）<br>纯血鸿蒙原生 App（ArkTS + ArkUI） | 复用一期后端 API，补齐**系统分享直传图片**（微信/相册一键转发并选择事件簿）、拍照快记、离线草稿队列、**原生待办到期提醒** |
| **后续扩展（预留）** | `docker/` + 双端 | 事件簿级共享协作、成员角色授权、待办指派 | 直接基于一期预留的 `event_book_members` 与 `todos.assignee_id` 平滑开启，无需重构表结构 |

---

## 2. 项目目录结构规划

整个 `FlyTodo` 工作空间按运行载体拆分为完全独立的子目录，便于独立构建或拆分为独立 Git 仓库：

```text
FlyTodo/
├── README.md
├── docs/
│   └── FlyTodo架构与设计文档.md
├── docker/                             # 【一期】前后端分离 Docker 项目
│   ├── docker-compose.yml              # 编排 web(nginx) / backend / postgres
│   ├── .env.example                    # 部署环境变量模板
│   ├── deploy/
│   │   ├── nginx/
│   │   │   └── default.conf            # 静态站点托管 + /api/ 反代 + 上传限额
│   │   └── backup/
│   │       └── backup.sh               # 数据库 + 图片目录备份脚本
│   ├── backend/                        # Python FastAPI 后端
│   │   ├── Dockerfile
│   │   ├── requirements.txt
│   │   ├── migrations/                 # 顺序编号 .sql 迁移脚本（启动自动执行）
│   │   │   └── 001_init_schema.sql
│   │   └── app/
│   │       ├── main.py                 # FastAPI 入口、生命周期、路由注册
│   │       ├── config.py               # 环境变量与配置解析
│   │       ├── database.py             # asyncpg 连接池与迁移执行器
│   │       ├── security.py             # Argon2、Opaque Token、Fernet、图片签名、限流
│   │       ├── schemas.py              # Pydantic 请求/响应模型
│   │       ├── routers/                # 按领域拆分的路由模块
│   │       │   ├── system.py           # 初始化状态、创建首个管理员、服务能力信息
│   │       │   ├── auth.py             # 登录、邀请码注册、登出、设备会话管理
│   │       │   ├── admin.py            # 用户管理、邀请码、大模型配置与测试、统计
│   │       │   ├── books.py            # 事件簿 CRUD、封面上传、事件簿标签管理
│   │       │   ├── events.py           # 事件提交(原样/AI)、单事件全量编辑、图片增删、重解析、SSE
│   │       │   ├── images.py           # 签名图片下载（事件原图/缩略图、事件簿封面）
│   │       │   └── todos.py            # 待办 CRUD、筛选搜索、增量同步、提醒拉取
│   │       └── services/               # 业务逻辑与后台任务
│   │           ├── storage.py          # 本地文件存储与 Pillow 图像处理
│   │           ├── llm_client.py       # 多模态大模型调用适配器与结构化解析
│   │           └── ai_worker.py        # 进程内异步任务队列 + 重启任务恢复
│   └── frontend/                       # Nuxt 4 + Vue 3 + TypeScript 前端
│       ├── Dockerfile                  # 构建静态产物并打包至 Nginx 镜像
│       ├── package.json
│       ├── nuxt.config.ts
│       └── app/
│           ├── pages/                  # /setup /login / /books/[id] /events/[id] /admin /settings
│           ├── components/             # 事件簿卡片、提交弹窗(原样/AI)、标签筛选器、原图灯箱、待办面板
│           ├── composables/            # API 封装、认证状态、事件簿状态、SSE 监听
│           └── types/                  # TypeScript 类型定义
├── android/                            # 【二期】Android 原生工程（独立目录）
└── harmonyos/                          # 【二期】HarmonyOS NEXT 原生工程（独立目录）
```

---

## 3. 系统架构与技术选型

### 3.1 总体架构图

```mermaid
flowchart TB
    subgraph Clients["客户端层"]
        Web["Web 浏览器 (一期 Nuxt 4 SPA)"]
        Android["Android 原生 App (二期 Kotlin)"]
        Harmony["纯血鸿蒙 App (二期 ArkTS)"]
    end

    subgraph Docker["Docker Compose 部署层 (一期)"]
        Nginx["Nginx 网关\n/ 静态页面 | /api/ 反向代理"]
        Backend["FastAPI 后端服务\n鉴权 / 事件簿与事件API / SSE / 图片签名"]
        Worker["异步 AI Worker\nPillow 预处理 + 多模态推理 + 标签匹配"]
        PG[("PostgreSQL 16\n事件簿 / 事件 / 标签 / 待办 / 配置")]
        Disk[("宿主机挂载卷 /data/uploads\n事件原图 / 缩略图 / 事件簿封面")]
    end

    subgraph External["外部 / 本地大模型服务"]
        VLM["OpenAI 兼容视觉大模型\nGPT-4o / Qwen-VL / GLM-4V / Ollama 等"]
    end

    Web --> Nginx
    Android --> Nginx
    Harmony --> Nginx
    Nginx --> Backend
    Backend --> PG
    Backend --> Disk
    Backend --> Worker
    Worker --> Disk
    Worker --> PG
    Worker --> VLM
```

### 3.2 技术选型清单

| 模块 | 选型 | 说明 |
| :--- | :--- | :--- |
| **Web 框架** | `FastAPI` + `uvicorn[standard]` | 异步原生支持多图/音频上传、SSE 推送与后台协程任务 |
| **数据库访问** | `SQLite 3 (WAL)` + `aiosqlite` | 零外部数据库依赖，顺序编号 `.sql` 迁移自动执行，单目录持久化极简备份 |
| **密码与加解密** | `pwdlib[argon2]` + `cryptography` | Argon2id 哈希用户密码；Fernet 对称加密落盘大模型 `api_key` |
| **会话与鉴权** | Opaque Token（SHA-256 存库）+ `SlidingWindowRateLimiter` | 不存明文 Token，天然支持 Web/Android/鸿蒙多设备独立吊销 |
| **图像处理** | `Pillow` | 自动按 EXIF 旋转纠偏、生成 WebP 缩略图、按需缩放推理图降低 Token 消耗 |
| **HTTP 客户端** | `httpx` | 异步超时可控，调用 OpenAI 兼容多模态大模型接口 |
| **前端框架** | `Nuxt 4` + `Vue 3` + `TypeScript` + `pnpm` | `pnpm generate` 静态输出，前后端彻底分离，支持浅色/深色/跟随系统三态主题 |

---

## 4. 核心数据模型设计（PostgreSQL）

### 4.1 建模原则

1. **事件簿为顶层组织容器（兼作未来共享粒度）**：每个用户创建时自动生成 1 个 `is_default = TRUE` 的“默认事件簿”（接口与数据库双重保护禁止删除）。事件簿拥有**名字、封面、简介**，并通过 `event_book_members` 表管理访问权限——一期仅本人拥有 `owner` 权限（完全个人独立），未来开放团队共享时直接向某事件簿添加成员即可，粒度精准且零表结构重构。
2. **标签按事件簿独立管理**：使用独立表 `event_book_tags` + 关联表 `event_tags`，严格将标签作用域绑定到事件簿。AI 推理前注入该事件簿现有标签列表以优先复用；用户在事件簿维度按标签筛选事件与关联待办。
3. **事件支持双保存模式与全量手动编辑**：`events` 记录 `save_mode ('raw' | 'ai')` 与 `ai_status`；原图、简介、AI 总结、标签、所属事件簿、衍生待办均支持用户后续手动修改。
4. **二期原生同步与提醒预留**：`todos` 内置 `due_at`、`remind_at`、`updated_at`、`deleted_at`，`events` 内置 `client_request_id` 幂等键。

### 4.2 ER 关系图

```mermaid
erDiagram
    users ||--o{ user_sessions : "has"
    users ||--o{ event_book_members : "accesses"
    event_books ||--o{ event_book_members : "grants"
    event_books ||--o{ event_book_tags : "defines"
    event_books ||--o{ events : "contains"
    event_books ||--o{ todos : "contains"
    events ||--o{ event_images : "attaches"
    events ||--o{ event_tags : "tagged_by"
    event_book_tags ||--o{ event_tags : "applied_to"
    events ||--o{ todos : "extracts"
    llm_providers ||--o{ events : "analyzes"
```

### 4.3 核心表结构定义

#### 1) `users`（用户表）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 用户唯一标识 |
| `username` | `VARCHAR(64) UNIQUE NOT NULL` | 登录用户名（小写归一化） |
| `display_name` | `VARCHAR(64) NOT NULL` | 显示昵称 |
| `password_hash` | `TEXT NOT NULL` | Argon2 密码摘要 |
| `role` | `VARCHAR(16) NOT NULL` | `admin` / `member` |
| `is_active` | `BOOLEAN NOT NULL DEFAULT TRUE` | 禁用后立刻拒绝所有接口访问 |
| `timezone` | `VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai'` | 用于 AI 相对时间解析（如“明天下午3点”） |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | 时间戳 |

#### 2) `user_sessions`（多端会话表）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 会话 ID |
| `user_id` | `UUID FK -> users(id)` | 所属用户 |
| `token_hash` | `CHAR(64) UNIQUE NOT NULL` | Opaque Token 的 SHA-256 摘要 |
| `device_type` | `VARCHAR(24) NOT NULL` | `web` / `android` / `harmonyos` |
| `device_name` | `VARCHAR(128)` | 浏览器 UA 摘要或手机型号 |
| `expires_at` / `last_used_at` / `revoked_at` | `TIMESTAMPTZ` | 过期、活跃与吊销时间 |

#### 3) `event_books` & `event_book_members`（事件簿与成员权限表）
| 字段 (`event_books`) | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 事件簿 ID |
| `owner_id` | `UUID FK -> users(id)` | 创建者 / 所有者 |
| `name` | `VARCHAR(64) NOT NULL` | 事件簿名称（默认事件簿初始名如“默认事件簿”，可改名但不可删除） |
| `description` | `TEXT NOT NULL DEFAULT ''` | 事件簿简介 |
| `cover_path` | `TEXT` | 封面图片相对存储路径（为空时前端使用预设渐变/主题色） |
| `cover_thumb_path` | `TEXT` | 封面缩略图路径 |
| `cover_color` | `VARCHAR(32) NOT NULL DEFAULT '#4F46E5'` | 无封面图时的预设主题色 |
| `is_default` | `BOOLEAN NOT NULL DEFAULT FALSE` | 是否为用户的默认事件簿（部分唯一索引 `UNIQUE(owner_id) WHERE is_default = TRUE`，禁止删除） |
| `visibility` | `VARCHAR(16) NOT NULL DEFAULT 'private'` | **预留字段**：`private`（一期固定）/ `shared`（未来共享事件簿） |
| `sort_order` | `INT NOT NULL DEFAULT 0` | 展示排序权重（默认事件簿置顶） |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | 时间戳 |

- **`event_book_members`（共享拓展预留表）**：`book_id (FK)`, `user_id (FK)`, `role ('owner' | 'editor' | 'viewer')`, `joined_at`，联合主键 `(book_id, user_id)`。创建事件簿时自动写入 `(book_id, owner_id, 'owner')`，所有鉴权统一校验该表。

#### 4) `event_book_tags` & `event_tags`（事件簿标签体系）
| 字段 (`event_book_tags`) | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 标签 ID |
| `book_id` | `UUID FK -> event_books(id) ON DELETE CASCADE` | 归属事件簿 |
| `name` | `VARCHAR(32) NOT NULL` | 标签名称（去除首尾空格，同一 `book_id` 下不区分大小写唯一：`UNIQUE(book_id, LOWER(name))`） |
| `color` | `VARCHAR(16) NOT NULL DEFAULT '#6366F1'` | 标签色（自动分配或用户自定义） |
| `is_ai_created` | `BOOLEAN NOT NULL DEFAULT FALSE` | 标记是否由大模型自动新建（用户可随时重命名或删除） |
| `created_by` | `UUID FK -> users(id)` | 创建人 |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | 时间戳 |

- **`event_tags`（多对多关联表）**：`event_id (FK -> events ON DELETE CASCADE)`, `tag_id (FK -> event_book_tags ON DELETE CASCADE)`, `source ('user' | 'ai')`, `created_at`，联合主键 `(event_id, tag_id)`。

#### 5) `llm_providers`（大模型服务配置表）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 模型配置 ID |
| `name` | `VARCHAR(64) NOT NULL` | 展示名称（如“通义千问 Qwen2.5-VL”“GPT-4o”） |
| `protocol` | `VARCHAR(32) NOT NULL DEFAULT 'openai_compatible'` | 协议类型（一期 `openai_compatible`，预留 `gemini`/`anthropic`） |
| `base_url` | `TEXT NOT NULL` | 接口根地址（如 `https://api.openai.com/v1` 或 Ollama 地址） |
| `api_key_encrypted` | `TEXT NOT NULL` | Fernet 加密后的 API Key（本地 Ollama 可为空串加密） |
| `model_name` | `VARCHAR(128) NOT NULL` | 模型标识（如 `gpt-4o-mini`、`qwen-vl-max`） |
| `max_image_edge` | `INT NOT NULL DEFAULT 1536` | 发给模型前的图片最长边限制（像素） |
| `timeout_seconds` | `INT NOT NULL DEFAULT 60` | 单次推理超时秒数 |
| `system_prompt` | `TEXT` | 自定义提示词模板（为空则使用内置模板） |
| `is_default` | `BOOLEAN NOT NULL DEFAULT FALSE` | 系统默认视觉模型（部分唯一索引确保至多一个默认） |
| `is_enabled` | `BOOLEAN NOT NULL DEFAULT TRUE` | 是否启用 |
| `created_by` | `UUID FK -> users(id)` | 创建管理员 |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | 时间戳 |

#### 6) `events`（事件表 —— 用户的每一次提交）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 事件 ID |
| `book_id` | `UUID FK -> event_books(id)` | 所属事件簿（提交未传时自动归入用户默认事件簿） |
| `created_by` | `UUID FK -> users(id)` | 提交人 |
| `client_request_id` | `VARCHAR(64)` | 客户端幂等键（联合 `(created_by, client_request_id)` 唯一） |
| `source` | `VARCHAR(24) NOT NULL DEFAULT 'web'` | `web` / `android_share` / `android_app` / `harmony_share` / `harmony_app` |
| `title` | `VARCHAR(120) NOT NULL DEFAULT ''` | 事件简标题（AI 自动提炼或用户手动填写，可为空则前端回退展示简介/日期） |
| `note` | `TEXT NOT NULL DEFAULT ''` | 用户提交时填写的**事件简介**（支持事后手动修改） |
| `save_mode` | `VARCHAR(16) NOT NULL` | `raw`（原样保存）/ `ai`（大模型分析保存） |
| `ai_status` | `VARCHAR(16) NOT NULL` | `none`（原样保存）/ `pending` / `processing` / `completed` / `failed` |
| `ai_summary` | `TEXT NOT NULL DEFAULT ''` | 大模型生成的图片综合总结（支持用户事后手动修改） |
| `ai_error` | `TEXT` | 解析失败原因 |
| `ai_provider_id` | `UUID FK -> llm_providers(id)` | 使用的大模型配置 |
| `ai_raw_response` | `TEXT` | 原始返回文本（便于排错） |
| `ai_tokens_used` / `ai_duration_ms` | `INT` | 审计统计 |
| `created_at` / `updated_at` / `deleted_at` | `TIMESTAMPTZ` | 软删除预留 |

#### 7) `event_images`（事件图片留存表）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 图片 ID |
| `event_id` | `UUID FK -> events(id) ON DELETE CASCADE` | 所属事件 |
| `book_id` | `UUID FK -> event_books(id)` | 冗余事件簿 ID 便于权限校验与统计 |
| `sort_order` | `SMALLINT NOT NULL DEFAULT 0` | 多图排序（用户编辑时可调整） |
| `original_filename` | `VARCHAR(255)` | 原始文件名 |
| `mime_type` | `VARCHAR(64) NOT NULL` | 实际存储 MIME 类型 |
| `file_size` | `BIGINT NOT NULL` | 原图字节数 |
| `width` / `height` | `INT` | EXIF 纠偏后的实际宽高 |
| `original_path` / `thumb_path` | `TEXT NOT NULL` | 相对 `/data/uploads` 的原图与 WebP 缩略图路径 |
| `sha256` | `CHAR(64) NOT NULL` | 文件摘要 |
| `created_at` | `TIMESTAMPTZ` | 上传时间 |

#### 8) `todos`（待办事项表）
| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `id` | `UUID PK` | 待办 ID |
| `book_id` | `UUID FK -> event_books(id)` | 所属事件簿（与所属事件保持一致；独立手工待办默认归入当前/默认事件簿） |
| `event_id` | `UUID FK -> events(id) ON DELETE SET NULL` | 来源事件（手工独立待办时为 `NULL`） |
| `created_by` | `UUID FK -> users(id)` | 创建人 |
| `assignee_id` | `UUID FK -> users(id)` | **预留字段**：负责人（一期默认等于 `created_by`） |
| `title` | `VARCHAR(255) NOT NULL` | 待办标题 |
| `description` | `TEXT NOT NULL DEFAULT ''` | 补充说明 |
| `status` | `VARCHAR(16) NOT NULL DEFAULT 'pending'` | `pending` / `in_progress` / `done` / `archived` |
| `priority` | `VARCHAR(16) NOT NULL DEFAULT 'medium'` | `low` / `medium` / `high` |
| `due_at` | `TIMESTAMPTZ` | 截止时间 |
| `remind_at` | `TIMESTAMPTZ` | 提醒时间（二期原生通知核心字段） |
| `is_ai_generated` | `BOOLEAN NOT NULL DEFAULT FALSE` | 是否由大模型自动生成 |
| `completed_at` | `TIMESTAMPTZ` | 完成时间 |
| `sort_order` | `INT NOT NULL DEFAULT 0` | 排序权重 |
| `created_at` / `updated_at` / `deleted_at` | `TIMESTAMPTZ` | 软删除与增量同步字段 |

#### 9) `invite_codes` & `system_settings`（小团队管理辅助表）
- **`invite_codes`**：`code (PK)`, `max_uses`, `used_count`, `expires_at`, `created_by`, `is_active`, `created_at`。
- **`system_settings`**：`key (PK)`, `value_json`, `updated_at`（`registration_mode`、`max_images_per_event`、`max_image_size_mb` 等）。

---

## 5. 关键业务流程与边界规则

### 5.1 Docker 初始化与用户默认事件簿创建

1. **自动迁移**：后端启动时检查 `schema_migrations` 并顺序执行 `migrations/*.sql`。
2. **管理员初始化（双模式）**：
   - 环境变量 `INIT_ADMIN_USERNAME` + `INIT_ADMIN_PASSWORD` 静默初始化；
   - 未设置时 Web 首次打开自动跳转 `/setup` 引导创建首个管理员（PostgreSQL 事务 + Advisory Lock 防并发重复初始化，完成后接口永久锁定返回 `403`），Step 2 引导配置首个大模型（可跳过）。
3. **默认事件簿自动初始化**：
   - 无论是首次初始化管理员、管理员新建成员，还是成员通过邀请码注册，都在**同一数据库事务**中自动创建 1 个 `is_default = TRUE` 的“默认事件簿”及对应 `event_book_members(role='owner')` 记录。
   - **默认事件簿保护规则**：允许修改它的名称、封面、简介，**严禁删除**（API 返回 `400 Bad Request`）。
   - **删除自定义事件簿的安全规则**：删除时必须传 `delete_strategy`：
     - `move_to_default`（默认推荐）：将该事件簿下的所有事件与待办自动迁移至“默认事件簿”，原标签按名称自动在默认事件簿中匹配或补建，避免误删珍贵图片。
     - `cascade_delete`：显式二次确认后连同事件、待办、标签及磁盘图片彻底清理。

### 5.2 事件提交：原样保存 vs 大模型分析保存

客户端提交事件前，通过 `GET /api/v1/system/info` 可得知 `has_default_llm: boolean`：
- **已配置可用大模型时**：前端默认选中 **`ai`（大模型分析保存）**，用户仍可一键切换为 **`raw`（原样保存）**。
- **尚未配置大模型时**：前端默认选中 **`raw`（原样保存）**，并温和提示“管理员配置大模型后可自动识别图片待办与标签”。
- **提交参数**：`book_id`（不传则自动使用当前用户的默认事件簿）、`images[]`（1~9 张图）、`note`（事件简介）、`save_mode`（`ai` / `raw`）、`tag_ids[]`（用户提交时也可预先勾选已有标签）、`new_tags[]`（用户提交时随手输入的新标签）、`provider_id`（可选指定模型）。

### 5.3 大模型异步分析与“已有标签优先”机制

```mermaid
sequenceDiagram
    participant U as 客户端 (Web / 二期 App)
    participant API as FastAPI 后端
    participant FS as /data/uploads
    participant DB as PostgreSQL
    participant W as 异步 AI Worker
    participant VLM as 多模态大模型 API

    U->>API: POST /api/v1/events (book_id + 多图 + 简介 + save_mode + 手动标签)
    API->>FS: Pillow EXIF纠偏 -> 保存原图 + WebP缩略图
    API->>DB: 写入 events + event_images + 用户手动标签
    alt save_mode == raw
        API-->>U: 201 Created (ai_status=none，直接完成)
    else save_mode == ai
        API->>W: 推入异步解析队列
        API-->>U: 201 Created (ai_status=pending，前端立即展示卡片)
        W->>DB: 更新 ai_status=processing，读取该事件簿已有标签列表(Top 50)
        W->>FS: 读取原图并按 max_image_edge 缩放转 Base64
        W->>VLM: 单次多图请求 [SystemPrompt + 已有标签列表 + 当前时间/时区 + 简介 + 全部图片]
        VLM-->>W: 返回严格 JSON (title, summary, tags[], todos[])
        W->>DB: 事务写入 title/ai_summary + 匹配/新建 event_book_tags + 绑定 event_tags + 批量生成 todos
        API-->>U: SSE 推送 event.ai_completed，界面无刷新呈现结果
    end
```

#### 标签优先复用算法（保证事件簿标签干净不泛滥）
1. **Prompt 注入**：推理前查询目标事件簿的现有标签（按关联事件数倒序取 Top 50），写入提示词：
   > “当前事件簿已有标签：`["采购", "会议纪要", "研发需求", "发票报销"]`。请优先从中选择 1~4 个最匹配的标签；只有在现有标签完全无法准确概括时，才可补充不超过 2 个简短的新标签（2~6 个字）。”
2. **标准 JSON 输出规范**：
   ```json
   {
     "title": "不超过20字的事件简标题",
     "summary": "对所有图片的精炼综合总结（提炼核心信息、时间、人物、结论）",
     "tags": ["会议纪要", "前端联调"],
     "todos": [
       {
         "title": "可执行待办标题",
         "description": "补充细节",
         "priority": "high | medium | low",
         "due_at": "2026-12-16T18:00:00+08:00"
       }
     ]
   }
   ```
3. **落库归一化**：后端将模型返回的标签去除 `#` 与首尾空白 -> 在当前 `event_book_tags` 按 `LOWER(name)` 精确匹配 -> 命中直接复用 `tag_id`，未命中则自动新建 `event_book_tags(is_ai_created=TRUE)` 并绑定至 `event_tags`（不覆盖用户提交时已手动选定的标签，取并集）。

### 5.4 单事件手动修改与移动规则

用户对任意一条事件（无论是“原样保存”还是“AI 分析保存”）都拥有完整的手动控制权：
- **内容编辑**：可随时修改 `title`、`note`（事件简介）、`ai_summary`（图片总结）。
- **标签管理**：可在事件详情页随时勾选/取消事件簿已有标签，或直接输入新标签名回车创建并绑定。
- **图片增删改序**：支持向该事件追加上传新图片、删除某张图片（若删至 0 张则允许保留纯文字记录或提示确认）、拖拽调整图片顺序。
- **待办维护**：在该事件内直接新增待办、编辑/勾选/删除 AI 提取的待办。
- **切换/补跑 AI 分析**：
  - 原样保存的事件，事后随时可点击“用大模型分析”；
  - 已分析的事件，可点击“重新分析”（支持切换模型、选择策略：`append` 追加待办 / `replace_uncompleted` 仅替换未完成的 AI 待办，**永不误删用户手动修改或已完成的待办**）。
- **跨事件簿移动**：修改事件的 `book_id` 时，后端事务同步更新：
  1. `events.book_id` 与该事件下所有 `event_images.book_id`、`todos.book_id`；
  2. 将该事件原有的标签按名称在目标事件簿中查找匹配（不存在则自动在目标事件簿创建同名标签）并重建 `event_tags`。

### 5.5 图片安全访问（短期签名 URL）

所有图片（事件原图、事件缩略图、事件簿封面）均不走公开静态目录，统一通过后端签发的短期 HMAC-SHA256 签名 URL 访问：
- `/api/v1/images/event/{image_id}/{thumb|original}?exp={ts}&sig={hmac}`
- `/api/v1/images/book/{book_id}/{thumb|original}?exp={ts}&sig={hmac}`

既防止跨账户越权访问，又能让浏览器 `<img>`、Android Coil/Glide 与纯血鸿蒙 `Image` 直接加载与本地缓存。

---

## 6. REST API 契约规划（`/api/v1`）

### 6.1 系统与初始化
| 方法 | 路径 | 权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/system/health` | 公开 | 健康检查（PostgreSQL + 存储目录） |
| `GET` | `/api/v1/system/info` | 公开 | 返回 `initialized`、`has_default_llm`、`registration_mode`、单次最大图数与大小限制、服务版本 |
| `POST` | `/api/v1/system/bootstrap` | 仅未初始化 | 创建首个管理员（同步建默认事件簿）并返回登录凭证，完成后永久锁定 |

### 6.2 认证与会话
| 方法 | 路径 | 权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | 公开 | 账号密码登录（滑动窗口限流），返回 Bearer Token、用户信息与默认事件簿 ID |
| `POST` | `/api/v1/auth/register` | 公开(受开关) | 邀请码注册/开放注册（同步建默认事件簿） |
| `POST` | `/api/v1/auth/logout` | 登录 | 吊销当前会话 |
| `GET` / `PATCH` | `/api/v1/auth/me` | 登录 | 获取/更新昵称、时区、密码 |
| `GET` / `DELETE` | `/api/v1/auth/sessions[/{id}]` | 登录 | 查看已登录设备 / 远程登出其他设备 |

### 6.3 事件簿与事件簿标签
| 方法 | 路径 | 权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/books` | 登录 | 获取当前用户的事件簿列表（默认事件簿置顶，附带事件数、未完成待办数、标签数、封面签名 URL） |
| `POST` | `/api/v1/books` | 登录 | 创建自定义事件簿（`name`、`description`、`cover_color`、可选封面图） |
| `GET` | `/api/v1/books/{book_id}` | 登录 | 获取事件簿详情（含全部标签列表及各标签关联事件计数） |
| `PATCH` | `/api/v1/books/{book_id}` | 登录 | 修改事件簿名称、简介、主题色、排序 |
| `POST` / `DELETE` | `/api/v1/books/{book_id}/cover` | 登录 | 上传/替换或清除事件簿封面图片 |
| `DELETE` | `/api/v1/books/{book_id}` | 登录 | 删除自定义事件簿（默认事件簿禁止删除；支持 `strategy=move_to_default\|cascade_delete`） |
| `GET` / `POST` | `/api/v1/books/{book_id}/tags` | 登录 | 获取该事件簿全部标签 / 手动新增标签（名称+颜色） |
| `PATCH` / `DELETE` | `/api/v1/books/{book_id}/tags/{tag_id}` | 登录 | 重命名/改色标签 / 删除标签（级联解除 `event_tags` 绑定，不删事件） |

### 6.4 事件与图片（核心）
| 方法 | 路径 | 权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/events` | 登录 | `multipart/form-data` 提交新事件：`book_id`(默认归入默认事件簿)、`images[]`、`note`、`save_mode`(`ai`/`raw`)、`tag_ids[]`、`new_tags[]`、`provider_id`、`source`、`client_request_id` |
| `GET` | `/api/v1/events` | 登录 | 分页查询事件列表：支持按 `book_id`、`tag_ids[]`（多标签 AND/OR 筛选）、`ai_status`、`save_mode`、`q`（全文搜索标题/简介/总结）筛选 |
| `GET` | `/api/v1/events/{event_id}` | 登录 | 获取单条事件完整详情（原图/缩略图签名 URL、简介、AI 总结、标签、关联待办列表） |
| `PATCH` | `/api/v1/events/{event_id}` | 登录 | **单事件手动修改**：修改 `title`、`note`、`ai_summary`、`book_id`（支持移动事件簿）、`tag_ids[]`、`new_tags[]` |
| `POST` | `/api/v1/events/{event_id}/images` | 登录 | 为既有事件补充上传图片 |
| `PATCH` / `DELETE` | `/api/v1/events/{event_id}/images/{image_id}` | 登录 | 调整图片排序 / 删除事件中的某张图片 |
| `DELETE` | `/api/v1/events/{event_id}` | 登录 | 删除事件（可选参数 `delete_todos` 决定是否连带删除衍生待办） |
| `POST` | `/api/v1/events/{event_id}/analyze` | 登录 | 对原样事件触发 AI 分析，或对已有事件切换模型重新分析（`strategy=append\|replace_uncompleted`） |
| `GET` | `/api/v1/events/stream` | 登录 | SSE 实时推送当前用户的 AI 解析进度变更 |
| `GET` | `/api/v1/images/{kind}/{id}/{variant}` | 签名/登录 | 输出 `event` 或 `book` 的 `thumb`/`original` 图片流 |

### 6.5 待办事项（兼顾 Web 与二期原生同步提醒）
| 方法 | 路径 | 权限 | 说明 |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/todos` | 登录 | 手动新增待办（可挂在指定 `event_id` 下，或直接挂在指定 `book_id` / 默认事件簿下） |
| `GET` | `/api/v1/todos` | 登录 | 筛选查询待办：支持 `book_id`、`event_id`、`tag_ids[]`（通过关联事件标签筛选）、`status`、`priority`、`view`(`today`/`upcoming`/`overdue`/`all`/`completed`)、`q`、`updated_since`（二期增量同步游标） |
| `GET` | `/api/v1/todos/{todo_id}` | 登录 | 待办详情（附带来源事件标题、总结与图片缩略图） |
| `PATCH` | `/api/v1/todos/{todo_id}` | 登录 | 修改标题、描述、完成状态、优先级、截止时间 `due_at`、提醒时间 `remind_at` |
| `DELETE` | `/api/v1/todos/{todo_id}` | 登录 | 软删除待办 |
| `GET` | `/api/v1/todos/reminders` | 登录 | 拉取未来指定窗口内未完成且设置了 `remind_at` 的待办（二期原生提醒专用） |

### 6.6 管理后台（仅 `admin` 角色）
| 方法 | 路径 | 说明 |
| :--- | :--- | :--- |
| `GET` / `POST` / `PATCH` | `/api/v1/admin/users[/{id}]` | 团队成员列表、新建成员（自动建默认事件簿）、启停账号、重置密码、修改角色 |
| `GET` / `POST` / `DELETE` | `/api/v1/admin/invites[/{code}]` | 邀请码管理 |
| `GET` / `POST` / `PATCH` / `DELETE` | `/api/v1/admin/llm-providers[/{id}]` | 大模型服务配置 CRUD（API Key 加密落盘、接口掩码返回）、设置默认模型 |
| `POST` | `/api/v1/admin/llm-providers/{id}/test` | 发送内置测试图校验视觉识别与 JSON 结构化输出连通性 |
| `GET` / `PATCH` | `/api/v1/admin/settings` | 注册策略、上传张数/大小限制等系统开关 |
| `GET` | `/api/v1/admin/stats` | 成员数、事件簿/事件/待办总数、图片存储占用、AI 调用成功率与 Token 统计 |

---

## 7. 一期 Web 前端页面与交互规划（Nuxt 4）

### 7.0 视觉风格与双主题规范（已确认）
- **设计方向**：简洁大气、高留白、低视觉噪声（参考 `docs/prototype/flytodo-minimal-clean.html`）。
- **主题模式**：原生支持 **浅色（Light）**、**深色（Dark）** 与 **跟随系统（System）** 一键切换并持久化到浏览器本地存储；基于语义 CSS 变量统一驱动，避免多层框套框与过度装饰。

### 7.1 信息架构与核心页面

1. **初始化向导 (`/setup`)**：仅未初始化时可见；创建管理员 + 可选配置首个大模型并测试连通。
2. **登录 / 邀请注册页 (`/login`)**：账号密码登录；若开启邀请码/开放注册提供注册切换。
3. **主工作台 (`/`) —— 左右分栏布局**：
   - **左侧边栏**：
     - 快捷聚合视图：**全部待办 / 今日到期 / 即将到来 / 已完成**。
     - **我的事件簿列表**：顶部固定**默认事件簿**（带锁定徽章表示不可删），下方展示用户自建事件簿（展示封面缩略图、名称与未完成待办计数），底部提供“+ 新建事件簿”入口（弹窗配置名字、封面上传/选色、简介）。
   - **右侧主区域**：
     - 顶部快捷操作：**“+ 记录新事件（图片+简介）”** 按钮 & **“+ 快速新建文字待办”** 输入框（支持页面内任意位置 `Ctrl+V / Cmd+V` 直接粘贴截图唤起提交弹窗）。
     - 待办清单区：支持一键勾选、优先级与到期日调整、搜索筛选；来源图片的待办带有缩略图角标，点击直接展开**单事件溯源/编辑抽屉**。
4. **事件簿详情页 (`/books/[id]`) —— 核心沉淀视图**：
   - **事件簿头部卡片**：展示封面图、名字、简介、统计数据、编辑事件簿信息/封面按钮、删除按钮（默认事件簿隐藏删除）。
   - **标签筛选与管理栏**：横向展示该事件簿全部标签（带颜色与事件计数），支持**点击一个或多个标签实时筛选**，以及“管理标签”（新建、改名、改色、删除）。
   - **双 Tab 视图切换**：
     - **事件流 Tab**：按时间倒序展示每次提交的事件卡片（多图网格、简介、AI 总结、标签胶囊、AI 解析状态徽章、关联待办进度），支持卡片内直接勾选待办或点进单事件编辑。
     - **待办列表 Tab**：汇总展示该事件簿下全部待办（同样受上方标签筛选联动），方便集中处理与新增。
5. **新事件提交弹窗（全局可用）**：
   - 目标事件簿选择器（默认选中当前所在事件簿，或在首页默认选中“默认事件簿”）。
   - 多图上传区（点击选图 / 拖拽 / 粘贴截图，实时预览与删改排序）。
   - 事件简介输入框。
   - **保存模式切换**：
     - **大模型分析保存**（系统已配置默认模型时自动默认勾选，可选切换具体模型）
     - **原样保存**（不调大模型，直接归档图片与简介）
   - 可选预选/新建该事件簿标签。
6. **单事件详情与编辑页 / 抽屉 (`/events/[id]`)**：
   - **图片画廊区**：缩略图浏览、全屏灯箱缩放与原图下载、**追加上传图片 / 删除单张图片 / 调整顺序**。
   - **完全可编辑内容区**：
     - 修改事件标题、简介（`note`）、AI 总结（`ai_summary`）；
     - 增删当前事件簿标签或新建标签；
     - 切换所属事件簿（迁移）；
     - 触发“大模型分析”（原样事件）或“重新分析”（已有分析事件）。
   - **事件关联待办区**：勾选完成、行内修改任意字段、手动新增一条关联待办、删除待办。
7. **管理后台 (`/admin`，仅管理员)**：大模型配置与一键测试、小团队成员与邀请码管理、系统参数与存储/AI 统计。
8. **个人设置 (`/settings`)**：昵称/时区/密码修改、已登录设备管理。

---

## 8. Docker 部署与数据持久化方案

### 8.1 容器编排 (`docker/docker-compose.yml`)

- **`postgres`**：`postgres:16-alpine`，数据持久化至 `./data/postgres`。
- **`backend`**：Python 3.12 运行 FastAPI + Uvicorn + 异步 AI Worker，原图/缩略图/封面持久化至 `./data/uploads`。
- **`web`**：`nginx:alpine` 托管 Nuxt 4 静态产物，对外暴露端口（默认 `8080:80`）：
  - `/` -> SPA 静态资源与路由回退
  - `/api/` -> 反代至 `http://backend:8000`（`client_max_body_size 50m`，对 `/api/v1/events/stream` 关闭 `proxy_buffering` 以保障 SSE 实时到达）

### 8.2 关键环境变量 (`.env.example`)

| 变量名 | 必填 | 说明 |
| :--- | :--- | :--- |
| `APP_PORT` | 否 | 对外暴露端口，默认 `8080` |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_DB` | 是 | PostgreSQL 凭据 |
| `APP_SECRET_KEY` | 是 | 主密钥（派生大模型 API Key 的 Fernet 加密密钥与图片签名密钥） |
| `INIT_ADMIN_USERNAME` / `INIT_ADMIN_PASSWORD` | 否 | 可选静默初始化管理员（留空则走 Web `/setup` 引导） |
| `MAX_IMAGE_SIZE_MB` / `MAX_IMAGES_PER_EVENT` | 否 | 单图上限（默认 `15` MB）与单事件最大图数（默认 `9` 张） |
| `AI_WORKER_CONCURRENCY` | 否 | 并发调用大模型 Worker 数（小团队默认 `2`） |

---

## 9. 二期原生双端扩展蓝图（Android + 纯血鸿蒙）

| 能力维度 | Android 原生 (`android/`) | 纯血鸿蒙原生 (`harmonyos/`) | 复用的一期后端契约 |
| :--- | :--- | :--- | :--- |
| **技术栈** | Kotlin + Jetpack Compose + Retrofit/OkHttp + Coil + Room | ArkTS + ArkUI + `@kit.NetworkKit` + RDB | 统一 `/api/v1/*` + Bearer Token |
| **系统分享直传** | 注册 `ACTION_SEND` / `ACTION_SEND_MULTIPLE`，弹出半屏面板选择**事件簿**、填**简介**、选**原样/AI 保存**与标签，一键提交 | 通过 `module.json5` 接入系统分享接收，弹出提交面板选择事件簿与保存模式一键提交 | `POST /api/v1/events`（multipart + `client_request_id` 幂等） |
| **事件簿与标签** | 完整展示事件簿封面墙、标签筛选条、单事件图文编辑 | 同左 | `/api/v1/books*`、`/api/v1/events*` |
| **原图展示缓存** | Coil 直接加载后端短期签名缩略图/原图 URL | ArkUI `Image` 加载短期签名 URL | `GET /api/v1/images/{kind}/{id}/{variant}` |
| **本地到期提醒** | `WorkManager` 增量同步 + `AlarmManager` 精准本地通知 | 周期同步 + `reminderAgentManager` 后台代理提醒 | `GET /api/v1/todos?updated_since=...`<br>`GET /api/v1/todos/reminders` |
| **离线草稿队列** | 本地 Room 保存待传图路径与参数，联网按 `client_request_id` 自动续传 | 本地 RDB + 沙箱暂存待传图，联网自动续传 | 后端基于 `client_request_id` 幂等防重 |

---

## 10. 一期实施里程碑

1. **M1 工程骨架与初始化**：搭建 `docker/` 前后端分离结构、Docker Compose 编排、SQL 自动迁移、健康检查、首个管理员 `/setup` 初始化（自动创建默认事件簿）。
2. **M2 账户体系与大模型后台**：完成多端会话鉴权、小团队成员/邀请码管理、大模型配置（Fernet 加密）与视觉连通性测试。
3. **M3 事件簿、标签与事件双模式链路**：完成事件簿 CRUD（含封面上传与默认事件簿防删保护）、事件簿标签体系、多图+简介提交（原样保存 / 异步 AI 分析保存 + 已有标签优先匹配）、原图签名访问与 SSE 状态推送。
4. **M4 单事件编辑与待办管理**：完成单事件全量手动修改（简介/总结/标签/图片增删/跨事件簿移动/补跑或重跑 AI）与待办多维筛选处理。
5. **M5 Web 前端打磨与 Docker 端到端验收**：完成全部页面与粘贴截图体验，使用 `docker compose up --build` 完成全链路真实模型验证与容器重启持久化验收。
