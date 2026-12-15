"""系统健康检查、运行信息、首次初始化及模型选项接口。"""

from __future__ import annotations

import logging
import secrets
import sqlite3
from pathlib import Path
from typing import Literal
from uuid import uuid4

from fastapi import APIRouter, Depends, HTTPException, status
from fastapi.responses import JSONResponse

from app.config import settings
from app.database import Database, utc_now_iso
from app.deps import (
    CurrentUser,
    create_user_session,
    db,
    ensure_default_event_book,
    get_current_user,
    get_db,
    get_system_setting,
)
from app.schemas import (
    AuthTokenResponse,
    BootstrapRequest,
    LlmProviderOption,
    SystemInfoResponse,
    UserProfile,
)
from app.security import hash_password

logger = logging.getLogger("flytodo.system")

VALID_REGISTRATION_MODES: tuple[str, ...] = ("admin_only", "invite_only", "open")

router = APIRouter(prefix="/api/v1/system", tags=["system"])


def _check_upload_dir_writable(upload_dir: Path) -> bool:
    """确认上传目录存在且当前进程可写。"""
    probe_file: Path | None = None
    try:
        upload_dir.mkdir(parents=True, exist_ok=True)
        probe_file = upload_dir / f".healthcheck_{secrets.token_hex(6)}"
        probe_file.write_bytes(b"ok")
        probe_file.unlink(missing_ok=True)
        return True
    except Exception as exc:
        logger.warning("上传目录不可写 (%s): %s", upload_dir, exc)
        if probe_file is not None:
            try:
                probe_file.unlink(missing_ok=True)
            except Exception:
                pass
        return False


def _normalize_registration_mode(value: object) -> Literal["admin_only", "invite_only", "open"]:
    if isinstance(value, str) and value in VALID_REGISTRATION_MODES:
        return value  # type: ignore[return-value]
    return "invite_only"


async def bootstrap_admin_from_env(database: Database) -> bool:
    """当环境变量配置了初始管理员账号且系统尚未初始化时，静默创建首个管理员与默认事件簿。"""
    raw_username = settings.init_admin_username.strip().lower()
    raw_password = settings.init_admin_password
    display_name = settings.init_admin_display_name.strip() or "系统管理员"

    if not raw_username or not raw_password:
        return False

    if len(raw_username) < 2 or len(raw_username) > 64:
        logger.warning("INIT_ADMIN_USERNAME 长度需在 2~64 之间，跳过自动初始化管理员")
        return False

    if len(raw_password) < 6 or len(raw_password) > 128:
        logger.warning("INIT_ADMIN_PASSWORD 长度需在 6~128 之间，跳过自动初始化管理员")
        return False

    async with database.acquire() as conn:
        async with conn.transaction():
            has_admin = bool(
                await conn.fetchval(
                    "SELECT EXISTS(SELECT 1 FROM users WHERE role = 'admin')"
                )
            )
            if has_admin:
                return False

            existing_user = await conn.fetchval(
                "SELECT id FROM users WHERE username = ?",
                raw_username,
            )
            if existing_user:
                logger.warning("INIT_ADMIN_USERNAME '%s' 已被占用，跳过自动初始化管理员", raw_username)
                return False

            password_hash = hash_password(raw_password)
            user_id = uuid4()
            now = utc_now_iso()
            await conn.execute(
                """
                INSERT INTO users(
                    id, username, display_name, password_hash,
                    role, is_active, timezone, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, 'admin', 1, 'Asia/Shanghai', ?, ?)
                """,
                str(user_id),
                raw_username,
                display_name[:64],
                password_hash,
                now,
                now,
            )
            await ensure_default_event_book(conn, user_id)
            logger.info("已通过环境变量静默创建初始管理员账号: %s", raw_username)
            return True


@router.get("/health")
async def health_check():
    db_ok = await db.is_available()
    storage_ok = _check_upload_dir_writable(settings.upload_dir)
    healthy = db_ok and storage_ok
    payload = {
        "status": "ok" if healthy else "degraded",
        "database": db_ok,
        "storage": storage_ok,
        "app_name": settings.app_name,
        "version": settings.app_version,
    }
    if not healthy:
        return JSONResponse(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, content=payload)
    return payload


@router.get("/info", response_model=SystemInfoResponse)
async def get_system_info(database: Database = Depends(get_db)) -> SystemInfoResponse:
    async with database.acquire() as conn:
        initialized = bool(
            await conn.fetchval("SELECT EXISTS(SELECT 1 FROM users WHERE role = 'admin')")
        )
        has_default_llm = bool(
            await conn.fetchval(
                """
                SELECT EXISTS(
                    SELECT 1 FROM llm_providers
                    WHERE is_enabled = 1 AND is_default = 1
                )
                """
            )
        )
        registration_mode = _normalize_registration_mode(
            await get_system_setting(conn, "registration_mode", "invite_only")
        )
        max_images_raw = await get_system_setting(
            conn, "max_images_per_event", settings.max_images_per_event
        )
        max_size_raw = await get_system_setting(
            conn, "max_image_size_mb", settings.max_image_size_mb
        )

    try:
        max_images_per_event = int(max_images_raw)
    except (TypeError, ValueError):
        max_images_per_event = settings.max_images_per_event

    try:
        max_image_size_mb = int(max_size_raw)
    except (TypeError, ValueError):
        max_image_size_mb = settings.max_image_size_mb

    return SystemInfoResponse(
        app_name=settings.app_name,
        version=settings.app_version,
        initialized=initialized,
        has_default_llm=has_default_llm,
        registration_mode=registration_mode,
        max_images_per_event=max_images_per_event,
        max_image_size_mb=max_image_size_mb,
    )


@router.post("/bootstrap", response_model=AuthTokenResponse)
async def bootstrap_system(
    payload: BootstrapRequest,
    database: Database = Depends(get_db),
) -> AuthTokenResponse:
    username = payload.username.strip().lower()
    display_name = payload.display_name.strip()
    tz_name = payload.timezone.strip() or "Asia/Shanghai"

    if len(username) < 2:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="管理员用户名至少需要 2 个非空字符",
        )
    if not display_name:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="显示名称不能为空",
        )

    password_hash = hash_password(payload.password)

    async with database.acquire() as conn:
        async with conn.transaction():
            has_admin = bool(
                await conn.fetchval(
                    "SELECT EXISTS(SELECT 1 FROM users WHERE role = 'admin')"
                )
            )
            if has_admin:
                raise HTTPException(
                    status_code=status.HTTP_403_FORBIDDEN,
                    detail="系统已完成初始化，禁止重复创建初始管理员",
                )

            user_id = uuid4()
            now = utc_now_iso()
            try:
                await conn.execute(
                    """
                    INSERT INTO users(
                        id, username, display_name, password_hash,
                        role, is_active, timezone, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, 'admin', 1, ?, ?, ?)
                    """,
                    str(user_id),
                    username,
                    display_name,
                    password_hash,
                    tz_name,
                    now,
                    now,
                )
            except sqlite3.IntegrityError:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="该用户名已存在，请更换其他用户名",
                )

            default_book_id = await ensure_default_event_book(conn, user_id)
            raw_token, _, expires_at = await create_user_session(
                conn,
                user_id,
                device_type="web",
                device_name="系统初始化浏览器",
            )

    return AuthTokenResponse(
        token=raw_token,
        expires_at=expires_at,
        user=UserProfile(
            id=user_id,
            username=username,
            display_name=display_name,
            role="admin",
            timezone=tz_name,
            default_book_id=default_book_id,
            is_active=True,
            created_at=now,
        ),
    )


@router.get("/llm-options", response_model=list[LlmProviderOption])
async def list_llm_options(
    _: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[LlmProviderOption]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            """
            SELECT id, name, model_name, is_default
            FROM llm_providers
            WHERE is_enabled = 1
            ORDER BY is_default DESC, created_at ASC
            """
        )
    return [
        LlmProviderOption(
            id=row["id"],
            name=row["name"],
            model_name=row["model_name"],
            is_default=bool(row["is_default"]),
        )
        for row in rows
    ]
