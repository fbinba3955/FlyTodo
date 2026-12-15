-- 003: 事件支持标记“搞定”并归档
PRAGMA foreign_keys = ON;

ALTER TABLE events ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0;
ALTER TABLE events ADD COLUMN archived_at TEXT;

CREATE INDEX IF NOT EXISTS idx_events_book_archived
    ON events(book_id, is_archived, created_at DESC)
    WHERE deleted_at IS NULL;
