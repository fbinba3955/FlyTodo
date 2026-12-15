-- 002: 事件音频附件表（与 event_images 并列，支持录音/音频文件留存与播放）
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS event_audios (
    id TEXT PRIMARY KEY,
    event_id TEXT NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    book_id TEXT NOT NULL REFERENCES event_books(id) ON DELETE CASCADE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    original_filename TEXT NOT NULL DEFAULT '',
    mime_type TEXT NOT NULL,
    file_size INTEGER NOT NULL,
    duration_seconds REAL NOT NULL DEFAULT 0,
    original_path TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_event_audios_event_id ON event_audios(event_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_event_audios_book_id ON event_audios(book_id);
