-- 005: 事件表支持区分「事件(event)」与「笔记(note)」
PRAGMA foreign_keys = ON;

ALTER TABLE events ADD COLUMN entry_type TEXT NOT NULL DEFAULT 'event'
    CHECK (entry_type IN ('event', 'note'));
ALTER TABLE events ADD COLUMN converted_to_note_at TEXT;

CREATE INDEX IF NOT EXISTS idx_events_entry_type_created
    ON events(entry_type, book_id, created_at DESC)
    WHERE deleted_at IS NULL;
