"""用户认证、邀请注册、个人资料与多端会话管理接口。"""

from __future__ import annotations

import sqlite3
from datetime import datetime, timedelta, timezone
from typing import Any
from uuid import UUID, uuid4

from fastapi import APIRouter, Depends, HTTPException, Request, status

from app.database import Database, dt_to_iso, utc_now_iso
from app.deps import (
    CurrentUser,
    create_user_session,
    ensure_default_event_book,
    get_client_ip,
    get_current_user,
    get_db,
    get_system_setting,
    parse_dt,
    rate_limiter,
)
from app.schemas import (
    ApiTokenCreateRequest,
    ApiTokenCreateResponse,
    ApiTokenItem,
    AuthTokenResponse,
    LoginRequest,
    RegisterRequest,
    SessionItem,
    UpdateProfileRequest,
    UserProfile,
)
from app.security import create_api_token, hash_password, hash_token, verify_password

router = APIRouter(prefix="/api/v1/auth", tags=["auth"])


def _row_to_user_profile(row: dict[str, Any], default_book_id: UUID) -> UserProfile:
    return UserProfile(
        id=row["id"],
        username=row["username"],
        display_name=row["display_name"],
        role=row["role"],
        timezone=row["timezone"],
        default_book_id=default_book_id,
        is_active=bool(row["is_active"]),
        created_at=row["created_at"],
    )


@router.post("/login", response_model=AuthTokenResponse)
async def login(
    payload: LoginRequest,
    request: Request,
    database: Database = Depends(get_db),
) -> AuthTokenResponse:
    client_ip = get_client_ip(request)
    if not rate_limiter.allow(f"login:{client_ip}", limit=20, window_seconds=60):
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail="登录请求过于频繁，请 1 分钟后再试",
        )

    username = payload.username.strip().lower()
    if not username:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="请输入用户名",
        )

    async with database.acquire() as conn:
        user_row = await conn.fetchrow(
            """
            SELECT id, username, display_name, password_hash, role, timezone, is_active, created_at
            FROM users
            WHERE username = ?
            """,
            username,
        )
        if not user_row or not verify_password(payload.password, user_row["password_hash"]):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="用户名或密码错误",
            )
        if not bool(user_row["is_active"]):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="账号已被禁用，请联系管理员",
            )

        user_uuid = UUID(user_row["id"])
        async with conn.transaction():
            default_book_id = await ensure_default_event_book(conn, user_uuid)
            raw_token, _, expires_at = await create_user_session(
                conn,
                user_uuid,
                device_type=payload.device_type,
                device_name=payload.device_name.strip(),
            )

    return AuthTokenResponse(
        token=raw_token,
        expires_at=expires_at,
        user=_row_to_user_profile(user_row, default_book_id),
    )


@router.post("/register", response_model=AuthTokenResponse)
async def register(
    payload: RegisterRequest,
    request: Request,
    database: Database = Depends(get_db),
) -> AuthTokenResponse:
    client_ip = get_client_ip(request)
    if not rate_limiter.allow(f"register:{client_ip}", limit=15, window_seconds=60):
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail="注册请求过于频繁，请稍后再试",
        )

    username = payload.username.strip().lower()
    display_name = payload.display_name.strip()
    tz_name = payload.timezone.strip() or "Asia/Shanghai"
    invite_code = payload.invite_code.strip().upper()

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

    async with database.acquire() as conn:
        async with conn.transaction():
            registration_mode = await get_system_setting(conn, "registration_mode", "admin_only")
            if registration_mode == "admin_only":
                raise HTTPException(
                    status_code=status.HTTP_403_FORBIDDEN,
                    detail="当前系统仅允许管理员创建成员账号，暂不开放注册",
                )
            if registration_mode not in ("invite_only", "open"):
                raise HTTPException(
                    status_code=status.HTTP_403_FORBIDDEN,
                    detail="当前系统暂不开放自助注册",
                )

            now = utc_now_iso()

            if registration_mode == "invite_only":
                if not invite_code:
                    raise HTTPException(
                        status_code=status.HTTP_400_BAD_REQUEST,
                        detail="当前为邀请码注册模式，请填写有效邀请码",
                    )
                consumed_rows = await conn.execute(
                    """
                    UPDATE invite_codes
                    SET used_count = used_count + 1
                    WHERE UPPER(code) = ?
                      AND is_active = 1
                      AND (expires_at IS NULL OR expires_at > ?)
                      AND used_count < max_uses
                    """,
                    invite_code,
                    now,
                )
                if consumed_rows == 0:
                    raise HTTPException(
                        status_code=status.HTTP_400_BAD_REQUEST,
                        detail="邀请码无效、已过期或已达到使用次数上限",
                    )

            user_id = uuid4()
            try:
                await conn.execute(
                    """
                    INSERT INTO users(
                        id, username, display_name, password_hash,
                        role, is_active, timezone, created_at, updated_at
                    )
                    VALUES (?, ?, ?, ?, 'member', 1, ?, ?, ?)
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
                    detail="该用户名已被注册，请更换其他用户名",
                )

            default_book_id = await ensure_default_event_book(conn, user_id)
            raw_token, _, expires_at = await create_user_session(
                conn,
                user_id,
                device_type=payload.device_type,
                device_name=payload.device_name.strip(),
            )

    return AuthTokenResponse(
        token=raw_token,
        expires_at=expires_at,
        user=UserProfile(
            id=user_id,
            username=username,
            display_name=display_name,
            role="member",
            timezone=tz_name,
            default_book_id=default_book_id,
            is_active=True,
            created_at=now,
        ),
    )


@router.post("/logout")
async def logout(
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    if user.auth_type == "api_token":
        return {"ok": True, "message": "API Token 无需退出登录，如需停用请直接吊销"}
    async with database.acquire() as conn:
        await conn.execute(
            """
            UPDATE user_sessions
            SET revoked_at = ?
            WHERE id = ? AND user_id = ? AND revoked_at IS NULL
            """,
            utc_now_iso(),
            str(user.session_id),
            str(user.id),
        )
    return {"ok": True, "message": "已安全退出登录"}


@router.get("/me", response_model=UserProfile)
async def get_me(
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> UserProfile:
    async with database.acquire() as conn:
        row = await conn.fetchrow(
            """
            SELECT id, username, display_name, role, timezone, is_active, created_at
            FROM users
            WHERE id = ?
            """,
            str(user.id),
        )
    if not row:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="用户不存在")
    return _row_to_user_profile(row, user.default_book_id)


@router.patch("/me", response_model=UserProfile)
async def update_me(
    payload: UpdateProfileRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> UserProfile:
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

    if payload.timezone is not None:
        cleaned_tz = payload.timezone.strip()
        if not cleaned_tz:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="时区不能为空",
            )
        params.append(cleaned_tz)
        updates.append("timezone = ?")

    async with database.acquire() as conn:
        if payload.new_password is not None:
            if not payload.current_password:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="修改密码时必须提供当前密码",
                )
            current_hash = await conn.fetchval(
                "SELECT password_hash FROM users WHERE id = ?",
                str(user.id),
            )
            if not current_hash or not verify_password(payload.current_password, current_hash):
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="当前密码不正确",
                )
            params.append(hash_password(payload.new_password))
            updates.append("password_hash = ?")

        if updates:
            params.extend([utc_now_iso(), str(user.id)])
            sql = f"UPDATE users SET {', '.join(updates)}, updated_at = ? WHERE id = ?"
            await conn.execute(sql, *params)

        row = await conn.fetchrow(
            """
            SELECT id, username, display_name, role, timezone, is_active, created_at
            FROM users
            WHERE id = ?
            """,
            str(user.id),
        )

    if not row:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="用户不存在")
    return _row_to_user_profile(row, user.default_book_id)


@router.get("/sessions", response_model=list[SessionItem])
async def list_sessions(
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[SessionItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            """
            SELECT id, device_type, device_name, last_used_at, expires_at, created_at
            FROM user_sessions
            WHERE user_id = ?
              AND revoked_at IS NULL
              AND expires_at > ?
            ORDER BY last_used_at DESC, created_at DESC
            """,
            str(user.id),
            utc_now_iso(),
        )
    current_session_str = str(user.session_id)
    return [
        SessionItem(
            id=row["id"],
            device_type=row["device_type"],
            device_name=row["device_name"],
            is_current=(str(row["id"]) == current_session_str),
            last_used_at=row["last_used_at"],
            expires_at=row["expires_at"],
            created_at=row["created_at"],
        )
        for row in rows
    ]


@router.delete("/sessions/{session_id}")
async def revoke_session(
    session_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        revoked_rows = await conn.execute(
            """
            UPDATE user_sessions
            SET revoked_at = ?
            WHERE id = ?
              AND user_id = ?
              AND revoked_at IS NULL
            """,
            utc_now_iso(),
            str(session_id),
            str(user.id),
        )
    if revoked_rows == 0:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="会话不存在或已被撤销",
        )
    return {"ok": True, "message": "设备会话已撤销"}


MAX_ACTIVE_API_TOKENS_PER_USER = 20


def _row_to_api_token_item(row: dict[str, Any], now_dt: datetime) -> ApiTokenItem:
    exp = parse_dt(row["expires_at"]) if row["expires_at"] is not None else None
    is_expired = exp is not None and exp <= now_dt
    return ApiTokenItem(
        id=row["id"],
        name=row["name"],
        token_prefix=row["token_prefix"],
        expires_at=row["expires_at"],
        last_used_at=row["last_used_at"],
        is_expired=is_expired,
        created_at=row["created_at"],
    )


@router.get("/api-tokens", response_model=list[ApiTokenItem])
async def list_api_tokens(
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[ApiTokenItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            """
            SELECT id, name, token_prefix, expires_at, last_used_at, created_at
            FROM user_api_tokens
            WHERE user_id = ? AND revoked_at IS NULL
            ORDER BY created_at DESC
            """,
            str(user.id),
        )
    now_dt = datetime.now(timezone.utc)
    return [_row_to_api_token_item(row, now_dt) for row in rows]


@router.post("/api-tokens", response_model=ApiTokenCreateResponse, status_code=status.HTTP_201_CREATED)
async def create_user_api_token(
    payload: ApiTokenCreateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> ApiTokenCreateResponse:
    cleaned_name = payload.name.strip()
    if not cleaned_name:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Token 名称不能为空",
        )

    now_dt = datetime.now(timezone.utc)
    now_iso = dt_to_iso(now_dt)
    expires_at_dt = (now_dt + timedelta(days=payload.expires_days)) if payload.expires_days else None
    expires_at_iso = dt_to_iso(expires_at_dt) if expires_at_dt else None

    raw_token, token_prefix = create_api_token()
    token_digest = hash_token(raw_token)
    token_id = uuid4()

    async with database.acquire() as conn:
        active_count = await conn.fetchval(
            "SELECT COUNT(*) FROM user_api_tokens WHERE user_id = ? AND revoked_at IS NULL",
            str(user.id),
        )
        if int(active_count or 0) >= MAX_ACTIVE_API_TOKENS_PER_USER:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"单个账号最多保留 {MAX_ACTIVE_API_TOKENS_PER_USER} 个有效 API Token，请先吊销不再使用的密钥",
            )

        await conn.execute(
            """
            INSERT INTO user_api_tokens(
                id, user_id, name, token_prefix, token_hash,
                expires_at, last_used_at, revoked_at, created_at
            )
            VALUES (?, ?, ?, ?, ?, ?, NULL, NULL, ?)
            """,
            str(token_id),
            str(user.id),
            cleaned_name,
            token_prefix,
            token_digest,
            expires_at_iso,
            now_iso,
        )

    return ApiTokenCreateResponse(
        id=token_id,
        name=cleaned_name,
        token_prefix=token_prefix,
        expires_at=expires_at_dt,
        last_used_at=None,
        is_expired=False,
        created_at=now_dt,
        token=raw_token,
    )


@router.delete("/api-tokens/{token_id}")
async def revoke_api_token(
    token_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        revoked_rows = await conn.execute(
            """
            UPDATE user_api_tokens
            SET revoked_at = ?
            WHERE id = ?
              AND user_id = ?
              AND revoked_at IS NULL
            """,
            utc_now_iso(),
            str(token_id),
            str(user.id),
        )
    if revoked_rows == 0:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="API Token 不存在或已被吊销",
        )
    return {"ok": True, "message": "API Token 已吊销"}
