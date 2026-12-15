"""后端环境变量与运行配置（SQLite 单文件数据版）。"""

from __future__ import annotations

import os
import secrets
from dataclasses import dataclass
from pathlib import Path

from dotenv import load_dotenv

load_dotenv()


def _resolve_secret_key(data_dir: Path) -> str:
    """优先读取环境变量 APP_SECRET_KEY；未配置时自动在 data_dir/.secret_key 生成并持久化高熵密钥。"""
    env_secret = os.getenv("APP_SECRET_KEY", "").strip()
    if env_secret:
        return env_secret

    data_dir.mkdir(parents=True, exist_ok=True)
    key_file = data_dir / ".secret_key"
    if key_file.is_file():
        stored = key_file.read_text(encoding="utf-8").strip()
        if stored:
            return stored

    generated = secrets.token_urlsafe(48)
    key_file.write_text(generated + "\n", encoding="utf-8")
    try:
        os.chmod(key_file, 0o600)
    except OSError:
        pass
    return generated


def _parse_int(name: str, default: int) -> int:
    raw = os.getenv(name, "").strip()
    if not raw:
        return default
    try:
        return int(raw)
    except ValueError:
        return default


def _parse_origins(raw: str) -> list[str]:
    items = [part.strip() for part in raw.split(",") if part.strip()]
    return items or ["*"]


@dataclass(frozen=True)
class Settings:
    app_name: str
    app_version: str
    sqlite_path: Path
    app_secret_key: str
    upload_dir: Path
    migrations_dir: Path
    cors_origins: list[str]
    max_image_size_mb: int
    max_images_per_event: int
    image_url_ttl_seconds: int
    session_ttl_days_web: int
    session_ttl_days_app: int
    ai_worker_concurrency: int
    init_admin_username: str
    init_admin_password: str
    init_admin_display_name: str


def load_settings() -> Settings:
    backend_root = Path(__file__).resolve().parent.parent
    data_dir = Path(os.getenv("DATA_DIR", str(backend_root / "data"))).resolve()
    sqlite_path = Path(os.getenv("SQLITE_PATH", str(data_dir / "flytodo.db"))).resolve()
    upload_dir = Path(os.getenv("UPLOAD_DIR", str(data_dir / "uploads"))).resolve()
    migrations_dir = Path(os.getenv("MIGRATIONS_DIR", str(backend_root / "migrations"))).resolve()

    secret = _resolve_secret_key(data_dir)

    return Settings(
        app_name="FlyTodo",
        app_version="1.0.2",
        sqlite_path=sqlite_path,
        app_secret_key=secret,
        upload_dir=upload_dir,
        migrations_dir=migrations_dir,
        cors_origins=_parse_origins(os.getenv("CORS_ORIGINS", "*")),
        max_image_size_mb=_parse_int("MAX_IMAGE_SIZE_MB", 15),
        max_images_per_event=_parse_int("MAX_IMAGES_PER_EVENT", 9),
        image_url_ttl_seconds=_parse_int("IMAGE_URL_TTL_SECONDS", 7200),
        session_ttl_days_web=_parse_int("SESSION_TTL_DAYS_WEB", 14),
        session_ttl_days_app=_parse_int("SESSION_TTL_DAYS_APP", 90),
        ai_worker_concurrency=max(1, _parse_int("AI_WORKER_CONCURRENCY", 2)),
        init_admin_username=os.getenv("INIT_ADMIN_USERNAME", "").strip(),
        init_admin_password=os.getenv("INIT_ADMIN_PASSWORD", "").strip(),
        init_admin_display_name=os.getenv("INIT_ADMIN_DISPLAY_NAME", "系统管理员").strip() or "系统管理员",
    )


settings = load_settings()
