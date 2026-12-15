"""全局共享状态、鉴权依赖与事件簿权限辅助函数（SQLite 版）。"""

from __future__ import annotations

import json
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import Depends, Header, HTTPException, Request, status

from app.config import settings
from app.database import Database, SqliteConnection, dt_to_iso, utc_now_iso
from app.security import API_TOKEN_PREFIX, SlidingWindowRateLimiter, create_opaque_token, hash_token

db = Database(settings.sqlite_path)
rate_limiter = SlidingWindowRateLimiter()


@dataclass
class CurrentUser:
    id: UUID
    username: str
    display_name: str
    role: str
    timezone: str
    session_id: UUID
    default_book_id: UUID
    auth_type: str = "session"
    api_token_id: UUID | None = None


async def get_db() -> Database:
    return db


def parse_dt(value: Any) -> datetime | None:
    if value is None:
        return None
    if isinstance(value, datetime):
        return value if value.tzinfo else value.replace(tzinfo=timezone.utc)
    text = str(value).strip()
    if not text:
        return None
    if text.endswith("Z"):
        text = text[:-1] + "+00:00"
    dt = datetime.fromisoformat(text)
    return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)


def extract_bearer_token(authorization: str | None) -> str | None:
    if not authorization:
        return None
    parts = authorization.strip().split(" ", 1)
    if len(parts) == 2 and parts[0].lower() == "bearer" and parts[1].strip():
        return parts[1].strip()
    return None


async def resolve_user_by_token(database: Database, raw_token: str) -> CurrentUser | None:
    cleaned = raw_token.strip()
    if not cleaned:
        return None
    token_digest = hash_token(cleaned)
    async with database.acquire() as conn:
        if cleaned.startswith(API_TOKEN_PREFIX):
            row = await conn.fetchrow(
                """
                SELECT
                    u.id,
                    u.username,
                    u.display_name,
                    u.role,
                    u.timezone,
                    u.is_active,
                    t.id AS api_token_id,
                    t.expires_at,
                    t.revoked_at,
                    (
                        SELECT eb.id
                        FROM event_books eb
                        WHERE eb.owner_id = u.id AND eb.is_default = 1
                        LIMIT 1
                    ) AS default_book_id
                FROM user_api_tokens t
                JOIN users u ON u.id = t.user_id
                WHERE t.token_hash = ?
                """,
                token_digest,
            )
            if not row:
                return None
            if not bool(row["is_active"]) or row["revoked_at"] is not None:
                return None
            if row["expires_at"] is not None:
                exp = parse_dt(row["expires_at"])
                if exp is None or exp <= datetime.now(timezone.utc):
                    return None
            user_uuid = UUID(row["id"])
            default_book_id_raw = row["default_book_id"]
            if default_book_id_raw is None:
                default_book_id = await ensure_default_event_book(conn, user_uuid)
            else:
                default_book_id = UUID(default_book_id_raw)
            await conn.execute(
                "UPDATE user_api_tokens SET last_used_at = ? WHERE id = ?",
                utc_now_iso(),
                row["api_token_id"],
            )
            return CurrentUser(
                id=user_uuid,
                username=row["username"],
                display_name=row["display_name"],
                role=row["role"],
                timezone=row["timezone"],
                session_id=UUID(int=0),
                default_book_id=default_book_id,
                auth_type="api_token",
                api_token_id=UUID(row["api_token_id"]),
            )

        row = await conn.fetchrow(
            """
            SELECT
                u.id,
                u.username,
                u.display_name,
                u.role,
                u.timezone,
                u.is_active,
                s.id AS session_id,
                s.expires_at,
                s.revoked_at,
                (
                    SELECT eb.id
                    FROM event_books eb
                    WHERE eb.owner_id = u.id AND eb.is_default = 1
                    LIMIT 1
                ) AS default_book_id
            FROM user_sessions s
            JOIN users u ON u.id = s.user_id
            WHERE s.token_hash = ?
            """,
            token_digest,
        )
        if not row:
            return None
        if not bool(row["is_active"]) or row["revoked_at"] is not None:
            return None
        exp = parse_dt(row["expires_at"])
        if exp is None or exp <= datetime.now(timezone.utc):
            return None
        user_uuid = UUID(row["id"])
        default_book_id_raw = row["default_book_id"]
        if default_book_id_raw is None:
            default_book_id = await ensure_default_event_book(conn, user_uuid)
        else:
            default_book_id = UUID(default_book_id_raw)
        await conn.execute(
            "UPDATE user_sessions SET last_used_at = ? WHERE id = ?",
            utc_now_iso(),
            row["session_id"],
        )
        return CurrentUser(
            id=user_uuid,
            username=row["username"],
            display_name=row["display_name"],
            role=row["role"],
            timezone=row["timezone"],
            session_id=UUID(row["session_id"]),
            default_book_id=default_book_id,
            auth_type="session",
            api_token_id=None,
        )


async def get_current_user(
    request: Request,
    authorization: str | None = Header(default=None),
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
    database: Database = Depends(get_db),
) -> CurrentUser:
    raw_token = (
        extract_bearer_token(authorization)
        or (x_api_key.strip() if x_api_key else None)
        or request.query_params.get("token")
        or request.query_params.get("api_key")
    )
    if not raw_token:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="未登录或登录已过期")
    user = await resolve_user_by_token(database, raw_token)
    if user is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="登录凭证无效或已过期")
    return user


async def require_admin(user: CurrentUser = Depends(get_current_user)) -> CurrentUser:
    if user.role != "admin":
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="仅管理员可执行该操作")
    return user


async def ensure_default_event_book(conn: SqliteConnection, user_id: UUID) -> UUID:
    """确保用户拥有唯一的默认事件簿（不可删除）及 owner 成员记录。"""
    now = utc_now_iso()
    existing = await conn.fetchval(
        "SELECT id FROM event_books WHERE owner_id = ? AND is_default = 1",
        str(user_id),
    )
    if existing:
        await conn.execute(
            """
            INSERT OR IGNORE INTO event_book_members(book_id, user_id, role, joined_at)
            VALUES (?, ?, 'owner', ?)
            """,
            existing,
            str(user_id),
            now,
        )
        return UUID(existing)

    book_id = uuid4()
    await conn.execute(
        """
        INSERT INTO event_books(
            id, owner_id, name, description, cover_color,
            is_default, visibility, sort_order, created_at, updated_at
        )
        VALUES (?, ?, '默认事件簿', '所有未指定归属的事件与待办默认存放在这里', '#475569', 1, 'private', -100, ?, ?)
        """,
        str(book_id),
        str(user_id),
        now,
        now,
    )
    await conn.execute(
        """
        INSERT OR IGNORE INTO event_book_members(book_id, user_id, role, joined_at)
        VALUES (?, ?, 'owner', ?)
        """,
        str(book_id),
        str(user_id),
        now,
    )
    return book_id


async def create_user_session(
    conn: SqliteConnection,
    user_id: UUID,
    device_type: str = "web",
    device_name: str = "",
) -> tuple[str, UUID, datetime]:
    """创建新会话并返回 (明文 token, session_id, expires_at)。"""
    raw_token = create_opaque_token()
    token_digest = hash_token(raw_token)
    days = settings.session_ttl_days_web if device_type == "web" else settings.session_ttl_days_app
    now_dt = datetime.now(timezone.utc)
    expires_at = now_dt + timedelta(days=days)
    now_iso = dt_to_iso(now_dt)
    session_id = uuid4()
    await conn.execute(
        """
        INSERT INTO user_sessions(
            id, user_id, token_hash, device_type, device_name,
            expires_at, last_used_at, created_at
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        str(session_id),
        str(user_id),
        token_digest,
        device_type[:24],
        device_name[:128],
        dt_to_iso(expires_at),
        now_iso,
        now_iso,
    )
    return raw_token, session_id, expires_at


async def require_book_access(
    conn: SqliteConnection,
    book_id: UUID,
    user_id: UUID,
    write: bool = False,
) -> dict[str, Any]:
    """校验当前用户是否对目标事件簿具备读/写权限。"""
    row = await conn.fetchrow(
        """
        SELECT eb.*, m.role AS member_role
        FROM event_books eb
        JOIN event_book_members m ON m.book_id = eb.id AND m.user_id = ?
        WHERE eb.id = ?
        """,
        str(user_id),
        str(book_id),
    )
    if not row:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件簿不存在或无权访问")
    if write and row["member_role"] not in ("owner", "editor"):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="当前角色无写入权限")
    return row


async def get_system_setting(conn: SqliteConnection, key: str, default: Any) -> Any:
    raw = await conn.fetchval("SELECT value_json FROM system_settings WHERE key = ?", key)
    if raw is None:
        return default
    if isinstance(raw, str):
        try:
            return json.loads(raw)
        except json.JSONDecodeError:
            return raw
    return raw


def get_client_ip(request: Request) -> str:
    forwarded = request.headers.get("x-forwarded-for", "").split(",")[0].strip()
    if forwarded:
        return forwarded
    return request.client.host if request.client else "unknown"
