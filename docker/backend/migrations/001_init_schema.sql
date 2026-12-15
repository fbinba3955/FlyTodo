-- FlyTodo 初始数据库结构迁移 (SQLite 3 + WAL 模式)
PRAGMA foreign_keys = ON;

-- 1. 用户表
CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    display_name TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('admin', 'member')),
    is_active INTEGER NOT NULL DEFAULT 1,
    timezone TEXT NOT NULL DEFAULT 'Asia/Shanghai',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

-- 2. 多端会话表
CREATE TABLE IF NOT EXISTS user_sessions (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash TEXT NOT NULL UNIQUE,
    device_type TEXT NOT NULL DEFAULT 'web',
    device_name TEXT NOT NULL DEFAULT '',
    expires_at TEXT NOT NULL,
    last_used_at TEXT NOT NULL,
    revoked_at TEXT,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_user_sessions_user_id ON user_sessions(user_id);

-- 3. 事件簿表（单用户顶层容器，兼作后续共享授权粒度）
CREATE TABLE IF NOT EXISTS event_books (
    id TEXT PRIMARY KEY,
    owner_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    cover_path TEXT,
    cover_thumb_path TEXT,
    cover_color TEXT NOT NULL DEFAULT '#2563EB',
    is_default INTEGER NOT NULL DEFAULT 0,
    visibility TEXT NOT NULL DEFAULT 'private' CHECK (visibility IN ('private', 'shared')),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_event_books_owner_default
    ON event_books(owner_id) WHERE is_default = 1;
CREATE INDEX IF NOT EXISTS idx_event_books_owner_id ON event_books(owner_id);

-- 4. 事件簿成员权限表（一期默认仅 owner 本人，二期共享直接复用）
CREATE TABLE IF NOT EXISTS event_book_members (
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role TEXT NOT NULL CHECK (role IN ('owner', 'editor', 'viewer')),
    joined_at TEXT NOT NULL,
    PRIMARY KEY (book_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_event_book_members_user_id ON event_book_members(user_id);

-- 5. 事件簿标签表（作用域严格归属具体事件簿）
CREATE TABLE IF NOT EXISTS event_book_tags (
    id TEXT PRIMARY KEY,
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    color TEXT NOT NULL DEFAULT '#2563EB',
    is_ai_created INTEGER NOT NULL DEFAULT 0,
    created_by TEXT REFERENCES users(id) ON DELETE SET NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_event_book_tags_book_name
    ON event_book_tags(book_id, LOWER(name));
CREATE INDEX IF NOT EXISTS idx_event_book_tags_book_id ON event_book_tags(book_id);

-- 6. 多模态大模型服务配置表
CREATE TABLE IF NOT EXISTS llm_providers (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    protocol TEXT NOT NULL DEFAULT 'openai_compatible',
    base_url TEXT NOT NULL,
    api_key_encrypted TEXT NOT NULL,
    model_name TEXT NOT NULL,
    max_image_edge INTEGER NOT NULL DEFAULT 1536,
    timeout_seconds INTEGER NOT NULL DEFAULT 60,
    system_prompt TEXT NOT NULL DEFAULT '',
    is_default INTEGER NOT NULL DEFAULT 0,
    is_enabled INTEGER NOT NULL DEFAULT 1,
    created_by TEXT REFERENCES users(id) ON DELETE SET NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_llm_providers_default
    ON llm_providers(is_default) WHERE is_default = 1;

-- 7. 事件表（用户的每一次提交：1~N 张图 + 简介）
CREATE TABLE IF NOT EXISTS events (
    id TEXT PRIMARY KEY,
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    created_by TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    client_request_id TEXT,
    source TEXT NOT NULL DEFAULT 'web',
    title TEXT NOT NULL DEFAULT '',
    note TEXT NOT NULL DEFAULT '',
    save_mode TEXT NOT NULL CHECK (save_mode IN ('raw', 'ai')),
    ai_status TEXT NOT NULL DEFAULT 'none'
        CHECK (ai_status IN ('none', 'pending', 'processing', 'completed', 'failed')),
    ai_summary TEXT NOT NULL DEFAULT '',
    ai_error TEXT NOT NULL DEFAULT '',
    ai_provider_id TEXT REFERENCES llm_providers(id) ON DELETE SET NULL,
    ai_raw_response TEXT NOT NULL DEFAULT '',
    ai_tokens_used INTEGER NOT NULL DEFAULT 0,
    ai_duration_ms INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    deleted_at TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_events_client_req
    ON events(created_by, client_request_id) WHERE client_request_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_events_book_created ON events(book_id, created_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_events_ai_pending ON events(ai_status) WHERE ai_status IN ('pending', 'processing') AND deleted_at IS NULL;

-- 8. 事件图片留存表
CREATE TABLE IF NOT EXISTS event_images (
    id TEXT PRIMARY KEY,
    event_id TEXT NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    original_filename TEXT NOT NULL DEFAULT '',
    mime_type TEXT NOT NULL,
    file_size INTEGER NOT NULL,
    width INTEGER NOT NULL DEFAULT 0,
    height INTEGER NOT NULL DEFAULT 0,
    original_path TEXT NOT NULL,
    thumb_path TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_event_images_event_id ON event_images(event_id, sort_order);

-- 9. 事件-标签关联表
CREATE TABLE IF NOT EXISTS event_tags (
    event_id TEXT NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    tag_id TEXT NOT NULL REFERENCES event_book_tags(id) ON DELETE CASCADE,
    source TEXT NOT NULL DEFAULT 'user' CHECK (source IN ('user', 'ai')),
    created_at TEXT NOT NULL,
    PRIMARY KEY (event_id, tag_id)
);
CREATE INDEX IF NOT EXISTS idx_event_tags_tag_id ON event_tags(tag_id);

-- 10. 待办事项表（支持 AI 提取或手工独立创建，预留 assignee_id 与增量同步）
CREATE TABLE IF NOT EXISTS todos (
    id TEXT PRIMARY KEY,
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    event_id TEXT REFERENCES events(id) ON DELETE SET NULL,
    created_by TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    assignee_id TEXT REFERENCES users(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'in_progress', 'done', 'archived')),
    priority TEXT NOT NULL DEFAULT 'medium'
        CHECK (priority IN ('low', 'medium', 'high')),
    due_at TEXT,
    remind_at TEXT,
    is_ai_generated INTEGER NOT NULL DEFAULT 0,
    completed_at TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    deleted_at TEXT
);
CREATE INDEX IF NOT EXISTS idx_todos_book_status ON todos(book_id, status, due_at) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_todos_event_id ON todos(event_id) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_todos_updated_at ON todos(updated_at);
CREATE INDEX IF NOT EXISTS idx_todos_remind_at ON todos(remind_at) WHERE deleted_at IS NULL AND status != 'done' AND remind_at IS NOT NULL;

-- 11. 团队邀请码表
CREATE TABLE IF NOT EXISTS invite_codes (
    code TEXT PRIMARY KEY,
    max_uses INTEGER NOT NULL DEFAULT 10,
    used_count INTEGER NOT NULL DEFAULT 0,
    expires_at TEXT,
    is_active INTEGER NOT NULL DEFAULT 1,
    created_by TEXT REFERENCES users(id) ON DELETE SET NULL,
    created_at TEXT NOT NULL
);

-- 12. 系统配置表
CREATE TABLE IF NOT EXISTS system_settings (
    key TEXT PRIMARY KEY,
    value_json TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

INSERT OR IGNORE INTO system_settings(key, value_json, updated_at) VALUES
    ('registration_mode', '"invite_only"', '2026-01-01T00:00:00+00:00'),
    ('max_images_per_event', '9', '2026-01-01T00:00:00+00:00'),
    ('max_image_size_mb', '15', '2026-01-01T00:00:00+00:00');
