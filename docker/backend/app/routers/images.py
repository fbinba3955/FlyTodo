"""短期签名与鉴权图片安全访问路由（SQLite 版）。"""

from __future__ import annotations

import mimetypes
from pathlib import Path
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from fastapi.responses import FileResponse

from app.config import settings
from app.database import Database
from app.deps import extract_bearer_token, get_db, require_book_access, resolve_user_by_token
from app.security import verify_image_signature
from app.services.storage import resolve_upload_path

router = APIRouter(prefix="/api/v1/images", tags=["images"])


def _guess_mime_type(file_path: Path, fallback: str = "application/octet-stream") -> str:
    ext = file_path.suffix.lower()
    if ext == ".webp":
        return "image/webp"
    if ext in (".jpg", ".jpeg"):
        return "image/jpeg"
    if ext == ".png":
        return "image/png"
    guessed, _ = mimetypes.guess_type(str(file_path))
    return guessed or fallback


@router.get("/{kind}/{target_id}/{variant}")
async def get_protected_image(
    kind: str,
    target_id: UUID,
    variant: str,
    request: Request,
    exp: int | None = Query(default=None),
    sig: str | None = Query(default=None),
    authorization: str | None = Header(default=None),
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
    database: Database = Depends(get_db),
) -> FileResponse:
    """提供事件原图/缩略图与事件簿封面的安全下载（支持短期签名、Bearer Token 或 X-API-Key 鉴权）。"""
    if kind not in ("event", "book", "audio"):
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="不支持的媒体类别")
    if variant not in ("thumb", "original"):
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="不支持的媒体规格")

    signature_valid = (
        exp is not None
        and bool(sig)
        and verify_image_signature(
            settings.app_secret_key,
            kind,
            str(target_id),
            variant,
            exp,
            sig or "",
        )
    )

    user = None
    if not signature_valid:
        raw_token = (
            extract_bearer_token(authorization)
            or (x_api_key.strip() if x_api_key else None)
            or request.query_params.get("token")
            or request.query_params.get("api_key")
        )
        if raw_token:
            user = await resolve_user_by_token(database, raw_token)
        if user is None:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="图片访问签名无效、已过期或未登录",
            )

    async with database.acquire() as conn:
        if kind == "event":
            row = await conn.fetchrow(
                """
                SELECT
                    ei.book_id,
                    ei.original_path,
                    ei.thumb_path,
                    ei.mime_type
                FROM event_images ei
                JOIN events e ON e.id = ei.event_id
                WHERE ei.id = ? AND e.deleted_at IS NULL
                """,
                str(target_id),
            )
            if not row:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件图片不存在")
            book_id = UUID(row["book_id"])
            if not signature_valid:
                assert user is not None
                await require_book_access(conn, book_id, user.id, write=False)

            if variant == "thumb":
                rel_path = row["thumb_path"]
                media_type = "image/webp"
            else:
                rel_path = row["original_path"]
                media_type = row["mime_type"] or "application/octet-stream"
        elif kind == "audio":
            row = await conn.fetchrow(
                """
                SELECT
                    ea.book_id,
                    ea.original_path,
                    ea.mime_type
                FROM event_audios ea
                JOIN events e ON e.id = ea.event_id
                WHERE ea.id = ? AND e.deleted_at IS NULL
                """,
                str(target_id),
            )
            if not row:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件音频不存在")
            book_id = UUID(row["book_id"])
            if not signature_valid:
                assert user is not None
                await require_book_access(conn, book_id, user.id, write=False)
            rel_path = row["original_path"]
            media_type = row["mime_type"] or "audio/mpeg"
        else:
            row = await conn.fetchrow(
                """
                SELECT id, cover_path, cover_thumb_path
                FROM event_books
                WHERE id = ?
                """,
                str(target_id),
            )
            if not row:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件簿不存在")
            if not signature_valid:
                assert user is not None
                await require_book_access(conn, UUID(row["id"]), user.id, write=False)

            rel_path = (row["cover_thumb_path"] or row["cover_path"]) if variant == "thumb" else row["cover_path"]
            if not rel_path:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="该事件簿未设置封面")
            media_type = ""

    try:
        file_path = resolve_upload_path(rel_path)
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="图片路径无效") from exc

    if not file_path.is_file():
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="图片文件不存在")

    resolved_media_type = media_type or _guess_mime_type(file_path)
    return FileResponse(
        path=file_path,
        media_type=resolved_media_type,
        headers={"Cache-Control": "private, max-age=3600"},
    )
