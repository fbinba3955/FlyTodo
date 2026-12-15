"""管理员后台接口：成员管理、邀请码、多模态大模型配置、系统开关与概览统计。"""

from __future__ import annotations

import json
import secrets
import sqlite3
from datetime import datetime, timedelta, timezone
from typing import Any, Literal
from uuid import UUID, uuid4

from fastapi import APIRouter, Depends, HTTPException, status

from app.config import settings
from app.database import Database, SqliteConnection, dt_to_iso, utc_now_iso
from app.deps import (
    CurrentUser,
    ensure_default_event_book,
    get_db,
    get_system_setting,
    require_admin,
)
from app.schemas import (
    AdminStatsResponse,
    AdminUserCreateRequest,
    AdminUserItem,
    AdminUserUpdateRequest,
    InviteCodeCreateRequest,
    InviteCodeItem,
    LlmProviderCreateRequest,
    LlmProviderItem,
    LlmProviderUpdateRequest,
    LlmTestResponse,
    SystemSettingsResponse,
    SystemSettingsUpdateRequest,
)
from app.security import decrypt_secret, encrypt_secret, hash_password, mask_api_key

router = APIRouter(
    prefix="/api/v1/admin",
    tags=["admin"],
    dependencies=[Depends(require_admin)],
)

_INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
_VALID_REGISTRATION_MODES: tuple[str, ...] = ("admin_only", "invite_only", "open")

_ADMIN_USER_SELECT_SQL = """
SELECT
    u.id,
    u.username,
    u.display_name,
    u.role,
    u.is_active,
    u.timezone,
    u.created_at,
    (
        SELECT COUNT(*)
        FROM event_books eb
        WHERE eb.owner_id = u.id
    ) AS book_count,
    (
        SELECT COUNT(*)
        FROM events e
        WHERE e.created_by = u.id AND e.deleted_at IS NULL
    ) AS event_count,
    (
        SELECT COUNT(*)
        FROM todos t
        WHERE t.created_by = u.id AND t.deleted_at IS NULL
    ) AS todo_count
FROM users u
"""


def _generate_invite_code() -> str:
    part1 = "".join(secrets.choice(_INVITE_ALPHABET) for _ in range(4))
    part2 = "".join(secrets.choice(_INVITE_ALPHABET) for _ in range(4))
    return f"FLY-{part1}-{part2}"


def _row_to_admin_user_item(row: dict[str, Any]) -> AdminUserItem:
    return AdminUserItem(
        id=row["id"],
        username=row["username"],
        display_name=row["display_name"],
        role=row["role"],
        is_active=bool(row["is_active"]),
        timezone=row["timezone"],
        book_count=int(row["book_count"] or 0),
        event_count=int(row["event_count"] or 0),
        todo_count=int(row["todo_count"] or 0),
        created_at=row["created_at"],
    )


def _row_to_llm_item(row: dict[str, Any]) -> LlmProviderItem:
    plain_key = decrypt_secret(settings.app_secret_key, row["api_key_encrypted"])
    return LlmProviderItem(
        id=row["id"],
        name=row["name"],
        protocol=row["protocol"],
        base_url=row["base_url"],
        api_key_masked=mask_api_key(plain_key),
        model_name=row["model_name"],
        max_image_edge=row["max_image_edge"],
        timeout_seconds=row["timeout_seconds"],
        system_prompt=row["system_prompt"],
        is_default=bool(row["is_default"]),
        is_enabled=bool(row["is_enabled"]),
        created_at=row["created_at"],
        updated_at=row["updated_at"],
    )


def _normalize_registration_mode(value: object) -> Literal["admin_only", "invite_only", "open"]:
    if isinstance(value, str) and value in _VALID_REGISTRATION_MODES:
        return value  # type: ignore[return-value]
    return "invite_only"


async def _fetch_system_settings(conn: SqliteConnection) -> SystemSettingsResponse:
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

    return SystemSettingsResponse(
        registration_mode=registration_mode,
        max_images_per_event=max_images_per_event,
        max_image_size_mb=max_image_size_mb,
    )


# -------------------- 成员管理 --------------------


@router.get("/users", response_model=list[AdminUserItem])
async def list_users(database: Database = Depends(get_db)) -> list[AdminUserItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(f"{_ADMIN_USER_SELECT_SQL} ORDER BY u.created_at ASC")
    return [_row_to_admin_user_item(row) for row in rows]


@router.post("/users", response_model=AdminUserItem)
async def create_user(
    payload: AdminUserCreateRequest,
    database: Database = Depends(get_db),
) -> AdminUserItem:
    username = payload.username.strip().lower()
    display_name = payload.display_name.strip()
    tz_name = payload.timezone.strip() or "Asia/Shanghai"

    if len(username) < 2:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="用户名至少需要 2 个非空字符",
        )
    if not display_name:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="显示名称不能为空",
        )

    password_hash = hash_password(payload.password)
    user_id = uuid4()
    now = utc_now_iso()

    async with database.acquire() as conn:
        async with conn.transaction():
            try:
                await conn.execute(
                    """
                    INSERT INTO users(
                        id, username, display_name, password_hash,
                        role, is_active, timezone, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?)
                    """,
                    str(user_id),
                    username,
                    display_name,
                    password_hash,
                    payload.role,
                    tz_name,
                    now,
                    now,
                )
            except sqlite3.IntegrityError:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="该用户名已存在，请更换其他用户名",
                )

            await ensure_default_event_book(conn, user_id)

        row = await conn.fetchrow(f"{_ADMIN_USER_SELECT_SQL} WHERE u.id = ?", str(user_id))

    return _row_to_admin_user_item(row)


@router.patch("/users/{user_id}", response_model=AdminUserItem)
async def update_user(
    user_id: UUID,
    payload: AdminUserUpdateRequest,
    admin_user: CurrentUser = Depends(require_admin),
    database: Database = Depends(get_db),
) -> AdminUserItem:
    if user_id == admin_user.id:
        if payload.is_active is False:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="不能禁用当前登录的管理员账号",
            )
        if payload.role is not None and payload.role != "admin":
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="不能降级当前登录的管理员角色",
            )

    updates: list[str] = []
    params: list[object] = []

    if payload.display_name is not None:
        cleaned_name = payload.display_name.strip()
        if not cleaned_name:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="显示名称不能为空",
            )
        params.append(cleaned_name)
        updates.append("display_name = ?")

    if payload.role is not None:
        params.append(payload.role)
        updates.append("role = ?")

    if payload.is_active is not None:
        params.append(1 if payload.is_active else 0)
        updates.append("is_active = ?")

    if payload.new_password is not None:
        params.append(hash_password(payload.new_password))
        updates.append("password_hash = ?")

    async with database.acquire() as conn:
        async with conn.transaction():
            exists = bool(
                await conn.fetchval(
                    "SELECT EXISTS(SELECT 1 FROM users WHERE id = ?)",
                    str(user_id),
                )
            )
            if not exists:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="用户不存在")

            now = utc_now_iso()
            if updates:
                params.extend([now, str(user_id)])
                sql = f"UPDATE users SET {', '.join(updates)}, updated_at = ? WHERE id = ?"
                await conn.execute(sql, *params)

            if payload.is_active is False:
                await conn.execute(
                    """
                    UPDATE user_sessions
                    SET revoked_at = ?
                    WHERE user_id = ? AND revoked_at IS NULL
                    """,
                    now,
                    str(user_id),
                )

        row = await conn.fetchrow(f"{_ADMIN_USER_SELECT_SQL} WHERE u.id = ?", str(user_id))

    return _row_to_admin_user_item(row)


# -------------------- 邀请码管理 --------------------


@router.get("/invites", response_model=list[InviteCodeItem])
async def list_invites(database: Database = Depends(get_db)) -> list[InviteCodeItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            """
            SELECT code, max_uses, used_count, expires_at, is_active, created_at
            FROM invite_codes
            ORDER BY created_at DESC
            """
        )
    return [
        InviteCodeItem(
            code=row["code"],
            max_uses=row["max_uses"],
            used_count=row["used_count"],
            expires_at=row["expires_at"],
            is_active=bool(row["is_active"]),
            created_at=row["created_at"],
        )
        for row in rows
    ]


@router.post("/invites", response_model=InviteCodeItem)
async def create_invite(
    payload: InviteCodeCreateRequest,
    admin_user: CurrentUser = Depends(require_admin),
    database: Database = Depends(get_db),
) -> InviteCodeItem:
    expires_at = (
        datetime.now(timezone.utc) + timedelta(days=payload.expires_days)
        if payload.expires_days is not None
        else None
    )
    expires_at_iso = dt_to_iso(expires_at)
    now = utc_now_iso()

    async with database.acquire() as conn:
        created_code: str | None = None
        for _ in range(5):
            code = _generate_invite_code()
            try:
                await conn.execute(
                    """
                    INSERT INTO invite_codes(
                        code, max_uses, used_count, expires_at,
                        is_active, created_by, created_at
                    )
                    VALUES (?, ?, 0, ?, 1, ?, ?)
                    """,
                    code,
                    payload.max_uses,
                    expires_at_iso,
                    str(admin_user.id),
                    now,
                )
                created_code = code
                break
            except sqlite3.IntegrityError:
                continue

    if created_code is None:
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="生成唯一邀请码失败，请重试",
        )

    return InviteCodeItem(
        code=created_code,
        max_uses=payload.max_uses,
        used_count=0,
        expires_at=expires_at_iso,
        is_active=True,
        created_at=now,
    )


@router.delete("/invites/{code}")
async def delete_invite(
    code: str,
    database: Database = Depends(get_db),
) -> dict[str, object]:
    cleaned_code = code.strip().upper()
    async with database.acquire() as conn:
        deleted_rows = await conn.execute(
            "DELETE FROM invite_codes WHERE UPPER(code) = ?",
            cleaned_code,
        )
    if deleted_rows == 0:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="邀请码不存在")
    return {"ok": True, "message": "邀请码已删除"}


# -------------------- 大模型服务配置 --------------------


@router.get("/llm-providers", response_model=list[LlmProviderItem])
async def list_llm_providers(database: Database = Depends(get_db)) -> list[LlmProviderItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            """
            SELECT *
            FROM llm_providers
            ORDER BY is_default DESC, created_at ASC
            """
        )
    return [_row_to_llm_item(row) for row in rows]


@router.post("/llm-providers", response_model=LlmProviderItem)
async def create_llm_provider(
    payload: LlmProviderCreateRequest,
    admin_user: CurrentUser = Depends(require_admin),
    database: Database = Depends(get_db),
) -> LlmProviderItem:
    name = payload.name.strip()
    base_url = payload.base_url.strip()
    model_name = payload.model_name.strip()
    raw_api_key = payload.api_key.strip()

    if not name:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="模型配置名称不能为空")
    if not base_url:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="模型接口地址不能为空")
    if not model_name:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="模型标识不能为空")

    encrypted_key = encrypt_secret(settings.app_secret_key, raw_api_key) if raw_api_key else ""
    provider_id = uuid4()
    now = utc_now_iso()

    async with database.acquire() as conn:
        async with conn.transaction():
            has_default = bool(
                await conn.fetchval(
                    "SELECT EXISTS(SELECT 1 FROM llm_providers WHERE is_default = 1)"
                )
            )
            should_be_default = payload.is_default or (not has_default)
            if should_be_default:
                await conn.execute(
                    """
                    UPDATE llm_providers
                    SET is_default = 0, updated_at = ?
                    WHERE is_default = 1
                    """,
                    now,
                )

            await conn.execute(
                """
                INSERT INTO llm_providers(
                    id,
                    name,
                    protocol,
                    base_url,
                    api_key_encrypted,
                    model_name,
                    max_image_edge,
                    timeout_seconds,
                    system_prompt,
                    is_default,
                    is_enabled,
                    created_by,
                    created_at,
                    updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                str(provider_id),
                name,
                payload.protocol,
                base_url,
                encrypted_key,
                model_name,
                payload.max_image_edge,
                payload.timeout_seconds,
                payload.system_prompt,
                1 if should_be_default else 0,
                1 if payload.is_enabled else 0,
                str(admin_user.id),
                now,
                now,
            )
            row = await conn.fetchrow(
                "SELECT * FROM llm_providers WHERE id = ?",
                str(provider_id),
            )

    return _row_to_llm_item(row)


@router.patch("/llm-providers/{provider_id}", response_model=LlmProviderItem)
async def update_llm_provider(
    provider_id: UUID,
    payload: LlmProviderUpdateRequest,
    database: Database = Depends(get_db),
) -> LlmProviderItem:
    updates: list[str] = []
    params: list[object] = []

    if payload.name is not None:
        cleaned_name = payload.name.strip()
        if not cleaned_name:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="模型配置名称不能为空",
            )
        params.append(cleaned_name)
        updates.append("name = ?")

    if payload.base_url is not None:
        cleaned_url = payload.base_url.strip()
        if not cleaned_url:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="模型接口地址不能为空",
            )
        params.append(cleaned_url)
        updates.append("base_url = ?")

    if payload.api_key is not None and payload.api_key.strip():
        params.append(encrypt_secret(settings.app_secret_key, payload.api_key.strip()))
        updates.append("api_key_encrypted = ?")

    if payload.model_name is not None:
        cleaned_model = payload.model_name.strip()
        if not cleaned_model:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="模型标识不能为空",
            )
        params.append(cleaned_model)
        updates.append("model_name = ?")

    if payload.max_image_edge is not None:
        params.append(payload.max_image_edge)
        updates.append("max_image_edge = ?")

    if payload.timeout_seconds is not None:
        params.append(payload.timeout_seconds)
        updates.append("timeout_seconds = ?")

    if payload.system_prompt is not None:
        params.append(payload.system_prompt)
        updates.append("system_prompt = ?")

    if payload.is_default is not None:
        params.append(1 if payload.is_default else 0)
        updates.append("is_default = ?")

    if payload.is_enabled is not None:
        params.append(1 if payload.is_enabled else 0)
        updates.append("is_enabled = ?")

    async with database.acquire() as conn:
        async with conn.transaction():
            existing = await conn.fetchrow(
                "SELECT * FROM llm_providers WHERE id = ?",
                str(provider_id),
            )
            if not existing:
                raise HTTPException(
                    status_code=status.HTTP_404_NOT_FOUND,
                    detail="大模型服务配置不存在",
                )

            now = utc_now_iso()
            if payload.is_default is True:
                await conn.execute(
                    """
                    UPDATE llm_providers
                    SET is_default = 0, updated_at = ?
                    WHERE is_default = 1 AND id != ?
                    """,
                    now,
                    str(provider_id),
                )

            if updates:
                params.extend([now, str(provider_id)])
                sql = (
                    f"UPDATE llm_providers SET {', '.join(updates)}, updated_at = ? "
                    "WHERE id = ?"
                )
                await conn.execute(sql, *params)
                row = await conn.fetchrow(
                    "SELECT * FROM llm_providers WHERE id = ?",
                    str(provider_id),
                )
            else:
                row = existing

    return _row_to_llm_item(row)


@router.delete("/llm-providers/{provider_id}")
async def delete_llm_provider(
    provider_id: UUID,
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        deleted_rows = await conn.execute(
            "DELETE FROM llm_providers WHERE id = ?",
            str(provider_id),
        )
    if deleted_rows == 0:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="大模型服务配置不存在",
        )
    return {"ok": True, "message": "大模型服务配置已删除"}


@router.post("/llm-providers/{provider_id}/test", response_model=LlmTestResponse)
async def test_llm_provider_endpoint(
    provider_id: UUID,
    database: Database = Depends(get_db),
) -> LlmTestResponse:
    from app.services.llm_client import test_llm_provider

    async with database.acquire() as conn:
        row = await conn.fetchrow(
            "SELECT base_url, api_key_encrypted, model_name, timeout_seconds FROM llm_providers WHERE id = ?",
            str(provider_id),
        )
    if not row:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="大模型服务配置不存在",
        )

    api_key = decrypt_secret(settings.app_secret_key, row["api_key_encrypted"])
    ok, duration_ms, message, sample_output = await test_llm_provider(
        base_url=row["base_url"],
        api_key=api_key,
        model_name=row["model_name"],
        timeout_seconds=row["timeout_seconds"],
    )
    return LlmTestResponse(
        ok=ok,
        duration_ms=duration_ms,
        message=message,
        sample_output=sample_output,
    )


# -------------------- 系统设置与概览统计 --------------------


@router.get("/settings", response_model=SystemSettingsResponse)
async def get_settings(database: Database = Depends(get_db)) -> SystemSettingsResponse:
    async with database.acquire() as conn:
        return await _fetch_system_settings(conn)


@router.patch("/settings", response_model=SystemSettingsResponse)
async def update_settings(
    payload: SystemSettingsUpdateRequest,
    database: Database = Depends(get_db),
) -> SystemSettingsResponse:
    to_save: list[tuple[str, object]] = []
    if payload.registration_mode is not None:
        to_save.append(("registration_mode", payload.registration_mode))
    if payload.max_images_per_event is not None:
        to_save.append(("max_images_per_event", payload.max_images_per_event))
    if payload.max_image_size_mb is not None:
        to_save.append(("max_image_size_mb", payload.max_image_size_mb))

    async with database.acquire() as conn:
        if to_save:
            now = utc_now_iso()
            async with conn.transaction():
                for key, value in to_save:
                    await conn.execute(
                        """
                        INSERT INTO system_settings(key, value_json, updated_at)
                        VALUES (?, ?, ?)
                        ON CONFLICT(key) DO UPDATE
                        SET value_json = excluded.value_json,
                            updated_at = excluded.updated_at
                        """,
                        key,
                        json.dumps(value),
                        now,
                    )
        return await _fetch_system_settings(conn)


@router.get("/stats", response_model=AdminStatsResponse)
async def get_admin_stats(database: Database = Depends(get_db)) -> AdminStatsResponse:
    async with database.acquire() as conn:
        row = await conn.fetchrow(
            """
            SELECT
                (SELECT COUNT(*) FROM users) AS user_count,
                (SELECT COUNT(*) FROM event_books) AS book_count,
                (SELECT COUNT(*) FROM events WHERE deleted_at IS NULL) AS event_count,
                (SELECT COUNT(*) FROM event_images) AS image_count,
                (SELECT COALESCE(SUM(file_size), 0) FROM event_images) AS storage_bytes,
                (SELECT COUNT(*) FROM todos WHERE deleted_at IS NULL) AS todo_total,
                (SELECT COUNT(*) FROM todos WHERE deleted_at IS NULL AND status = 'done') AS todo_done,
                (SELECT COUNT(*) FROM events WHERE deleted_at IS NULL AND ai_status = 'completed') AS ai_completed,
                (SELECT COUNT(*) FROM events WHERE deleted_at IS NULL AND ai_status = 'failed') AS ai_failed,
                (SELECT COALESCE(SUM(ai_tokens_used), 0) FROM events WHERE deleted_at IS NULL) AS ai_tokens_total
            """
        )

    return AdminStatsResponse(
        user_count=int(row["user_count"] or 0),
        book_count=int(row["book_count"] or 0),
        event_count=int(row["event_count"] or 0),
        image_count=int(row["image_count"] or 0),
        storage_bytes=int(row["storage_bytes"] or 0),
        todo_total=int(row["todo_total"] or 0),
        todo_done=int(row["todo_done"] or 0),
        ai_completed=int(row["ai_completed"] or 0),
        ai_failed=int(row["ai_failed"] or 0),
        ai_tokens_total=int(row["ai_tokens_total"] or 0),
    )
