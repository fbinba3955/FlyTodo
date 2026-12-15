-- 004: 事件增加大模型简洁总结字段（供列表卡片快速浏览）
PRAGMA foreign_keys = ON;

ALTER TABLE events ADD COLUMN ai_brief TEXT NOT NULL DEFAULT '';
