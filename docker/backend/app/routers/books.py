"""事件簿管理、封面图片维护与事件簿标签 CRUD 接口。"""

from __future__ import annotations

import logging
import sqlite3
from typing import Any, Literal
from uuid import UUID, uuid4

from fastapi import APIRouter, Depends, File, HTTPException, Query, UploadFile, status

from app.config import settings
from app.database import Database, SqliteConnection, utc_now_iso
from app.deps import (
    CurrentUser,
    ensure_default_event_book,
    get_current_user,
    get_db,
    get_system_setting,
    require_book_access,
)
from app.schemas import (
    EventBookCreateRequest,
    EventBookDetailResponse,
    EventBookItem,
    EventBookUpdateRequest,
    TagCreateRequest,
    TagItem,
    TagUpdateRequest,
)
from app.security import sign_image_url

logger = logging.getLogger("flytodo.books")

router = APIRouter(prefix="/api/v1/books", tags=["books"])

_BOOK_SELECT_SQL = """
SELECT
    eb.id,
    eb.name,
    eb.description,
    eb.cover_path,
    eb.cover_thumb_path,
    eb.cover_color,
    eb.is_default,
    eb.visibility,
    eb.sort_order,
    eb.created_at,
    eb.updated_at,
    (
        SELECT COUNT(*)
        FROM events e
        WHERE e.book_id = eb.id
          AND e.deleted_at IS NULL
          AND e.entry_type = 'event'
          AND e.is_archived = 0
    ) AS event_count,
    (
        SELECT COUNT(*)
        FROM events e
        WHERE e.book_id = eb.id
          AND e.deleted_at IS NULL
          AND e.entry_type = 'note'
    ) AS note_count,
    (
        SELECT COUNT(*)
        FROM todos t
        WHERE t.book_id = eb.id
          AND t.deleted_at IS NULL
          AND t.status IN ('pending', 'in_progress')
    ) AS pending_todo_count,
    (
        SELECT COUNT(*)
        FROM event_book_tags tg
        WHERE tg.book_id = eb.id
    ) AS tag_count
FROM event_books eb
"""


def _row_to_book_item(row: dict[str, Any]) -> EventBookItem:
    book_id = row["id"]
    cover_url = (
        sign_image_url(
            settings.app_secret_key,
            "book",
            str(book_id),
            "original",
            settings.image_url_ttl_seconds,
        )
        if row["cover_path"]
        else None
    )
    cover_thumb_url = (
        sign_image_url(
            settings.app_secret_key,
            "book",
            str(book_id),
            "thumb",
            settings.image_url_ttl_seconds,
        )
        if row["cover_thumb_path"]
        else None
    )
    return EventBookItem(
        id=book_id,
        name=row["name"],
        description=row["description"],
        cover_color=row["cover_color"],
        cover_url=cover_url,
        cover_thumb_url=cover_thumb_url,
        is_default=bool(row["is_default"]),
        visibility=row["visibility"],
        sort_order=row["sort_order"],
        event_count=int(row["event_count"] or 0),
        note_count=int(row.get("note_count") or 0),
        pending_todo_count=int(row["pending_todo_count"] or 0),
        tag_count=int(row["tag_count"] or 0),
        created_at=row["created_at"],
        updated_at=row["updated_at"],
    )


async def _fetch_book_item(conn: SqliteConnection, book_id: UUID) -> EventBookItem:
    row = await conn.fetchrow(f"{_BOOK_SELECT_SQL} WHERE eb.id = ?", str(book_id))
    if not row:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件簿不存在")
    return _row_to_book_item(row)


async def _fetch_book_tags(conn: SqliteConnection, book_id: UUID) -> list[TagItem]:
    rows = await conn.fetch(
        """
        SELECT
            t.id,
            t.book_id,
            t.name,
            t.color,
            t.is_ai_created,
            t.created_at,
            COUNT(e.id) AS event_count
        FROM event_book_tags t
        LEFT JOIN event_tags et ON et.tag_id = t.id
        LEFT JOIN events e ON e.id = et.event_id AND e.deleted_at IS NULL
        WHERE t.book_id = ?
        GROUP BY t.id
        ORDER BY event_count DESC, t.created_at ASC
        """,
        str(book_id),
    )
    return [
        TagItem(
            id=row["id"],
            book_id=row["book_id"],
            name=row["name"],
            color=row["color"],
            is_ai_created=bool(row["is_ai_created"]),
            event_count=int(row["event_count"] or 0),
            created_at=row["created_at"],
        )
        for row in rows
    ]


@router.get("", response_model=list[EventBookItem])
async def list_books(
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[EventBookItem]:
    async with database.acquire() as conn:
        rows = await conn.fetch(
            f"""
            {_BOOK_SELECT_SQL}
            JOIN event_book_members m ON m.book_id = eb.id AND m.user_id = ?
            ORDER BY eb.is_default DESC, eb.sort_order ASC, eb.created_at ASC
            """,
            str(user.id),
        )
    return [_row_to_book_item(row) for row in rows]


@router.post("", response_model=EventBookItem)
async def create_book(
    payload: EventBookCreateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventBookItem:
    name = payload.name.strip()
    if not name:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="事件簿名称不能为空")
    description = payload.description.strip()
    cover_color = payload.cover_color.strip() or "#2563EB"

    book_id = uuid4()
    now = utc_now_iso()

    async with database.acquire() as conn:
        async with conn.transaction():
            await conn.execute(
                """
                INSERT INTO event_books(
                    id, owner_id, name, description, cover_color,
                    is_default, visibility, sort_order, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?, 0, 'private', 0, ?, ?)
                """,
                str(book_id),
                str(user.id),
                name,
                description,
                cover_color,
                now,
                now,
            )
            await conn.execute(
                """
                INSERT OR IGNORE INTO event_book_members(book_id, user_id, role, joined_at)
                VALUES (?, ?, 'owner', ?)
                """,
                str(book_id),
                str(user.id),
                now,
            )
        return await _fetch_book_item(conn, book_id)


@router.get("/{book_id}", response_model=EventBookDetailResponse)
async def get_book_detail(
    book_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventBookDetailResponse:
    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=False)
        book_item = await _fetch_book_item(conn, book_id)
        tags = await _fetch_book_tags(conn, book_id)
    return EventBookDetailResponse(**book_item.model_dump(), tags=tags)


@router.patch("/{book_id}", response_model=EventBookItem)
async def update_book(
    book_id: UUID,
    payload: EventBookUpdateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventBookItem:
    updates: list[str] = []
    params: list[object] = []

    if payload.name is not None:
        cleaned_name = payload.name.strip()
        if not cleaned_name:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="事件簿名称不能为空",
            )
        params.append(cleaned_name)
        updates.append("name = ?")

    if payload.description is not None:
        params.append(payload.description.strip())
        updates.append("description = ?")

    if payload.cover_color is not None:
        cleaned_color = payload.cover_color.strip() or "#2563EB"
        params.append(cleaned_color)
        updates.append("cover_color = ?")

    if payload.sort_order is not None:
        params.append(payload.sort_order)
        updates.append("sort_order = ?")

    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=True)
        if updates:
            params.extend([utc_now_iso(), str(book_id)])
            sql = f"UPDATE event_books SET {', '.join(updates)}, updated_at = ? WHERE id = ?"
            await conn.execute(sql, *params)
        return await _fetch_book_item(conn, book_id)


@router.post("/{book_id}/cover", response_model=EventBookItem)
async def upload_book_cover(
    book_id: UUID,
    file: UploadFile = File(...),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventBookItem:
    from app.services.storage import delete_relative_file, save_book_cover

    content = await file.read()
    if not content:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="上传的封面图片不能为空")

    async with database.acquire() as conn:
        book_row = await require_book_access(conn, book_id, user.id, write=True)
        max_size_raw = await get_system_setting(
            conn, "max_image_size_mb", settings.max_image_size_mb
        )
        try:
            max_size_mb = int(max_size_raw)
        except (TypeError, ValueError):
            max_size_mb = settings.max_image_size_mb

        if len(content) > max_size_mb * 1024 * 1024:
            raise HTTPException(
                status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                detail=f"封面图片大小不能超过 {max_size_mb} MB",
            )

        try:
            new_cover_path, new_cover_thumb_path = save_book_cover(
                book_id,
                content,
                file.filename or "cover.jpg",
            )
        except ValueError as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=str(exc) or "不支持的封面图片格式",
            )
        except Exception as exc:
            logger.exception("保存事件簿封面失败: %s", exc)
            raise HTTPException(
                status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
                detail="保存封面图片失败，请稍后重试",
            )

        old_cover_path = book_row["cover_path"]
        old_cover_thumb_path = book_row["cover_thumb_path"]

        try:
            await conn.execute(
                """
                UPDATE event_books
                SET cover_path = ?, cover_thumb_path = ?, updated_at = ?
                WHERE id = ?
                """,
                new_cover_path,
                new_cover_thumb_path,
                utc_now_iso(),
                str(book_id),
            )
        except Exception:
            delete_relative_file(new_cover_path)
            delete_relative_file(new_cover_thumb_path)
            raise

        if old_cover_path and old_cover_path != new_cover_path:
            delete_relative_file(old_cover_path)
        if old_cover_thumb_path and old_cover_thumb_path != new_cover_thumb_path:
            delete_relative_file(old_cover_thumb_path)

        return await _fetch_book_item(conn, book_id)


@router.delete("/{book_id}/cover", response_model=EventBookItem)
async def delete_book_cover(
    book_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventBookItem:
    from app.services.storage import delete_relative_file

    async with database.acquire() as conn:
        book_row = await require_book_access(conn, book_id, user.id, write=True)
        old_cover_path = book_row["cover_path"]
        old_cover_thumb_path = book_row["cover_thumb_path"]

        await conn.execute(
            """
            UPDATE event_books
            SET cover_path = NULL, cover_thumb_path = NULL, updated_at = ?
            WHERE id = ?
            """,
            utc_now_iso(),
            str(book_id),
        )

        delete_relative_file(old_cover_path)
        delete_relative_file(old_cover_thumb_path)

        return await _fetch_book_item(conn, book_id)


@router.delete("/{book_id}")
async def delete_book(
    book_id: UUID,
    strategy: Literal["move_to_default", "cascade_delete"] = Query(default="move_to_default"),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    from app.services.storage import delete_relative_file

    files_to_delete: list[str] = []

    async with database.acquire() as conn:
        book_row = await require_book_access(conn, book_id, user.id, write=True)
        if book_row["member_role"] != "owner":
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="仅事件簿所有者可删除该事件簿",
            )
        if bool(book_row["is_default"]):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="默认事件簿不可删除",
            )

        if book_row["cover_path"]:
            files_to_delete.append(book_row["cover_path"])
        if book_row["cover_thumb_path"]:
            files_to_delete.append(book_row["cover_thumb_path"])

        async with conn.transaction():
            if strategy == "move_to_default":
                owner_uuid = UUID(book_row["owner_id"])
                target_book_id = await ensure_default_event_book(conn, owner_uuid)
                if target_book_id == book_id:
                    raise HTTPException(
                        status_code=status.HTTP_400_BAD_REQUEST,
                        detail="默认事件簿不可删除",
                    )

                now = utc_now_iso()
                source_tags = await conn.fetch(
                    """
                    SELECT DISTINCT
                        t.id,
                        t.name,
                        t.color,
                        t.is_ai_created,
                        t.created_by
                    FROM event_book_tags t
                    JOIN event_tags et ON et.tag_id = t.id
                    JOIN events e ON e.id = et.event_id
                    WHERE e.book_id = ?
                    """,
                    str(book_id),
                )

                for tag_row in source_tags:
                    target_tag_id = await conn.fetchval(
                        """
                        SELECT id
                        FROM event_book_tags
                        WHERE book_id = ? AND LOWER(name) = LOWER(?)
                        """,
                        str(target_book_id),
                        tag_row["name"],
                    )
                    if target_tag_id is None:
                        target_tag_id = str(uuid4())
                        await conn.execute(
                            """
                            INSERT INTO event_book_tags(
                                id, book_id, name, color, is_ai_created,
                                created_by, created_at, updated_at
                            )
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                            target_tag_id,
                            str(target_book_id),
                            tag_row["name"],
                            tag_row["color"],
                            1 if bool(tag_row["is_ai_created"]) else 0,
                            tag_row["created_by"],
                            now,
                            now,
                        )

                    await conn.execute(
                        """
                        INSERT OR IGNORE INTO event_tags(event_id, tag_id, source, created_at)
                        SELECT et.event_id, ?, et.source, et.created_at
                        FROM event_tags et
                        JOIN events e ON e.id = et.event_id
                        WHERE e.book_id = ? AND et.tag_id = ?
                        """,
                        target_tag_id,
                        str(book_id),
                        tag_row["id"],
                    )

                await conn.execute(
                    "UPDATE events SET book_id = ?, updated_at = ? WHERE book_id = ?",
                    str(target_book_id),
                    now,
                    str(book_id),
                )
                await conn.execute(
                    "UPDATE event_images SET book_id = ? WHERE book_id = ?",
                    str(target_book_id),
                    str(book_id),
                )
                await conn.execute(
                    "UPDATE event_audios SET book_id = ? WHERE book_id = ?",
                    str(target_book_id),
                    str(book_id),
                )
                await conn.execute(
                    "UPDATE todos SET book_id = ?, updated_at = ? WHERE book_id = ?",
                    str(target_book_id),
                    now,
                    str(book_id),
                )
                await conn.execute("DELETE FROM event_books WHERE id = ?", str(book_id))
            else:
                image_rows = await conn.fetch(
                    "SELECT original_path, thumb_path FROM event_images WHERE book_id = ?",
                    str(book_id),
                )
                audio_rows = await conn.fetch(
                    "SELECT original_path FROM event_audios WHERE book_id = ?",
                    str(book_id),
                )
                for img in image_rows:
                    if img["original_path"]:
                        files_to_delete.append(img["original_path"])
                    if img["thumb_path"]:
                        files_to_delete.append(img["thumb_path"])
                for aud in audio_rows:
                    if aud["original_path"]:
                        files_to_delete.append(aud["original_path"])
                await conn.execute("DELETE FROM event_books WHERE id = ?", str(book_id))

    for rel_path in files_to_delete:
        try:
            delete_relative_file(rel_path)
        except Exception as exc:
            logger.warning("清理事件簿关联文件失败 (%s): %s", rel_path, exc)

    return {"ok": True, "message": "事件簿已删除", "strategy": strategy}


@router.get("/{book_id}/tags", response_model=list[TagItem])
async def list_book_tags(
    book_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[TagItem]:
    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=False)
        return await _fetch_book_tags(conn, book_id)


@router.post("/{book_id}/tags", response_model=TagItem)
async def create_book_tag(
    book_id: UUID,
    payload: TagCreateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TagItem:
    name = payload.name.strip()
    if not name:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="标签名称不能为空")
    color = payload.color.strip() or "#2563EB"

    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=True)
        exists = bool(
            await conn.fetchval(
                """
                SELECT EXISTS(
                    SELECT 1 FROM event_book_tags
                    WHERE book_id = ? AND LOWER(name) = LOWER(?)
                )
                """,
                str(book_id),
                name,
            )
        )
        if exists:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="该事件簿中已存在同名标签",
            )

        tag_id = uuid4()
        now = utc_now_iso()
        try:
            await conn.execute(
                """
                INSERT INTO event_book_tags(
                    id, book_id, name, color, is_ai_created,
                    created_by, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, 0, ?, ?, ?)
                """,
                str(tag_id),
                str(book_id),
                name,
                color,
                str(user.id),
                now,
                now,
            )
        except sqlite3.IntegrityError:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="该事件簿中已存在同名标签",
            )

    return TagItem(
        id=tag_id,
        book_id=book_id,
        name=name,
        color=color,
        is_ai_created=False,
        event_count=0,
        created_at=now,
    )


@router.patch("/{book_id}/tags/{tag_id}", response_model=TagItem)
async def update_book_tag(
    book_id: UUID,
    tag_id: UUID,
    payload: TagUpdateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TagItem:
    updates: list[str] = []
    params: list[object] = []
    cleaned_name: str | None = None

    if payload.name is not None:
        cleaned_name = payload.name.strip()
        if not cleaned_name:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="标签名称不能为空",
            )
        params.append(cleaned_name)
        updates.append("name = ?")

    if payload.color is not None:
        cleaned_color = payload.color.strip() or "#2563EB"
        params.append(cleaned_color)
        updates.append("color = ?")

    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=True)
        existing = await conn.fetchrow(
            """
            SELECT id, book_id, name, color, is_ai_created, created_at
            FROM event_book_tags
            WHERE id = ? AND book_id = ?
            """,
            str(tag_id),
            str(book_id),
        )
        if not existing:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="标签不存在")

        if cleaned_name is not None:
            duplicate = bool(
                await conn.fetchval(
                    """
                    SELECT EXISTS(
                        SELECT 1 FROM event_book_tags
                        WHERE book_id = ? AND LOWER(name) = LOWER(?) AND id != ?
                    )
                    """,
                    str(book_id),
                    cleaned_name,
                    str(tag_id),
                )
            )
            if duplicate:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="该事件簿中已存在同名标签",
                )

        if updates:
            params.extend([utc_now_iso(), str(tag_id), str(book_id)])
            sql = (
                f"UPDATE event_book_tags SET {', '.join(updates)}, updated_at = ? "
                "WHERE id = ? AND book_id = ?"
            )
            try:
                await conn.execute(sql, *params)
            except sqlite3.IntegrityError:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="该事件簿中已存在同名标签",
                )
            row = await conn.fetchrow(
                """
                SELECT id, book_id, name, color, is_ai_created, created_at
                FROM event_book_tags
                WHERE id = ? AND book_id = ?
                """,
                str(tag_id),
                str(book_id),
            )
        else:
            row = existing

        event_count = await conn.fetchval(
            """
            SELECT COUNT(e.id)
            FROM event_tags et
            JOIN events e ON e.id = et.event_id AND e.deleted_at IS NULL
            WHERE et.tag_id = ?
            """,
            str(tag_id),
        )

    return TagItem(
        id=row["id"],
        book_id=row["book_id"],
        name=row["name"],
        color=row["color"],
        is_ai_created=bool(row["is_ai_created"]),
        event_count=int(event_count or 0),
        created_at=row["created_at"],
    )


@router.delete("/{book_id}/tags/{tag_id}")
async def delete_book_tag(
    book_id: UUID,
    tag_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        await require_book_access(conn, book_id, user.id, write=True)
        deleted_rows = await conn.execute(
            "DELETE FROM event_book_tags WHERE id = ? AND book_id = ?",
            str(tag_id),
            str(book_id),
        )
    if deleted_rows == 0:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="标签不存在")
    return {"ok": True, "message": "标签已删除"}
