-- 007: 个人账号 API Token Key（允许每个账号创建、查看、吊销用于接口调用的个人访问密钥）
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS user_api_tokens (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    token_prefix TEXT NOT NULL,
    token_hash TEXT NOT NULL UNIQUE,
    expires_at TEXT,
    last_used_at TEXT,
    revoked_at TEXT,
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_api_tokens_user_active
    ON user_api_tokens(user_id, revoked_at, created_at DESC);
