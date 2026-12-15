-- 006: 默认账号注册策略收敛为仅管理员创建（admin_only）
PRAGMA foreign_keys = ON;

UPDATE system_settings
SET value_json = '"admin_only"'
WHERE key = 'registration_mode';
