"""事件提交、多图管理、手动编辑、重解析、删除与 SSE 实时推送路由（SQLite 版）。"""

from __future__ import annotations

import asyncio
import json
import logging
import re
import sqlite3
from collections import defaultdict
from collections.abc import AsyncIterator
from typing import Any
from uuid import UUID, uuid4

from fastapi import APIRouter, Body, Depends, File, Form, HTTPException, Query, Request, UploadFile, status
from fastapi.responses import StreamingResponse

from app.config import settings
from app.database import Database, SqliteConnection, utc_now_iso
from app.deps import CurrentUser, get_current_user, get_db, get_system_setting, require_book_access
from app.schemas import (
    EventAnalyzeRequest,
    EventAudioItem,
    EventImageItem,
    EventItem,
    EventListResponse,
    EventTagRef,
    EventUpdateRequest,
    ReorderImagesRequest,
    TodoItem,
)
from app.security import sign_image_url
from app.services.ai_worker import ai_worker, normalize_tag_name, pick_tag_color
from app.services.storage import (
    StoredAudio,
    StoredImage,
    delete_relative_file,
    save_event_audio,
    save_event_image,
)

logger = logging.getLogger("flytodo.events")

router = APIRouter(prefix="/api/v1/events", tags=["events"])


def _placeholders(count: int) -> str:
    return ", ".join("?" for _ in range(count))


def _parse_optional_uuid(raw: str | None, field_name: str) -> UUID | None:
    cleaned = (raw or "").strip()
    if not cleaned:
        return None
    try:
        return UUID(cleaned)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"字段 {field_name} 不是合法的 UUID",
        ) from exc


def _parse_uuid_list(raw: str | None, field_name: str = "tag_ids") -> list[UUID]:
    cleaned = (raw or "").strip()
    if not cleaned:
        return []

    raw_items: list[str]
    if cleaned.startswith("["):
        try:
            loaded = json.loads(cleaned)
        except json.JSONDecodeError as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"字段 {field_name} JSON 格式无效",
            ) from exc
        if not isinstance(loaded, list):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"字段 {field_name} 必须是数组",
            )
        raw_items = [str(item).strip() for item in loaded if str(item).strip()]
    else:
        raw_items = [part.strip() for part in cleaned.split(",") if part.strip()]

    result: list[UUID] = []
    seen: set[UUID] = set()
    for item in raw_items:
        try:
            uid = UUID(item)
        except ValueError as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"字段 {field_name} 包含非法 UUID: {item}",
            ) from exc
        if uid not in seen:
            seen.add(uid)
            result.append(uid)
    return result


def _parse_string_list(raw: str | None, field_name: str = "new_tags") -> list[str]:
    cleaned = (raw or "").strip()
    if not cleaned:
        return []

    raw_items: list[str]
    if cleaned.startswith("["):
        try:
            loaded = json.loads(cleaned)
        except json.JSONDecodeError as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"字段 {field_name} JSON 格式无效",
            ) from exc
        if not isinstance(loaded, list):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"字段 {field_name} 必须是数组",
            )
        raw_items = [str(item) for item in loaded if item is not None]
    else:
        raw_items = re.split(r"[,，]+", cleaned)

    result: list[str] = []
    seen: set[str] = set()
    for item in raw_items:
        tag_name = normalize_tag_name(item)
        if not tag_name:
            continue
        key = tag_name.lower()
        if key not in seen:
            seen.add(key)
            result.append(tag_name)
    return result


async def _resolve_or_create_book_tag(
    conn: SqliteConnection,
    book_id: UUID,
    name: str,
    created_by: UUID,
    color: str | None = None,
    is_ai_created: bool = False,
) -> UUID | None:
    cleaned = normalize_tag_name(name)
    if not cleaned:
        return None
    existing = await conn.fetchval(
        """
        SELECT id
        FROM event_book_tags
        WHERE book_id = ? AND LOWER(name) = LOWER(?)
        """,
        str(book_id),
        cleaned,
    )
    if existing is not None:
        return UUID(existing)

    new_tag_id = uuid4()
    now = utc_now_iso()
    try:
        await conn.execute(
            """
            INSERT INTO event_book_tags(
                id, book_id, name, color, is_ai_created, created_by, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            str(new_tag_id),
            str(book_id),
            cleaned,
            color or pick_tag_color(cleaned),
            1 if is_ai_created else 0,
            str(created_by),
            now,
            now,
        )
        return new_tag_id
    except sqlite3.IntegrityError:
        found = await conn.fetchval(
            """
            SELECT id
            FROM event_book_tags
            WHERE book_id = ? AND LOWER(name) = LOWER(?)
            """,
            str(book_id),
            cleaned,
        )
        return UUID(found) if found is not None else None


async def _bind_event_tags(
    conn: SqliteConnection,
    event_id: UUID,
    book_id: UUID,
    user_id: UUID,
    tag_ids: list[UUID],
    new_tags: list[str],
    replace_existing: bool = False,
) -> None:
    if replace_existing:
        await conn.execute("DELETE FROM event_tags WHERE event_id = ?", str(event_id))

    final_tag_ids: list[UUID] = []
    seen: set[UUID] = set()

    if tag_ids:
        tag_id_strs = [str(tid) for tid in tag_ids]
        placeholders = _placeholders(len(tag_id_strs))
        valid_rows = await conn.fetch(
            f"""
            SELECT id
            FROM event_book_tags
            WHERE book_id = ? AND id IN ({placeholders})
            """,
            str(book_id),
            *tag_id_strs,
        )
        valid_set = {UUID(row["id"]) for row in valid_rows}
        for tid in tag_ids:
            if tid in valid_set and tid not in seen:
                seen.add(tid)
                final_tag_ids.append(tid)

    for tag_name in new_tags:
        tid = await _resolve_or_create_book_tag(
            conn,
            book_id=book_id,
            name=tag_name,
            created_by=user_id,
            is_ai_created=False,
        )
        if tid is not None and tid not in seen:
            seen.add(tid)
            final_tag_ids.append(tid)

    now = utc_now_iso()
    for tid in final_tag_ids:
        await conn.execute(
            """
            INSERT OR IGNORE INTO event_tags(event_id, tag_id, source, created_at)
            VALUES (?, ?, 'user', ?)
            """,
            str(event_id),
            str(tid),
            now,
        )


async def _assemble_events(
    conn: SqliteConnection,
    event_rows: list[dict[str, Any]],
) -> list[EventItem]:
    """批量装配事件列表的图片（含短期签名 URL）、标签与待办事项。"""
    if not event_rows:
        return []

    event_ids = [str(row["id"]) for row in event_rows]
    placeholders = _placeholders(len(event_ids))

    image_rows = await conn.fetch(
        f"""
        SELECT
            id,
            event_id,
            sort_order,
            original_filename,
            mime_type,
            file_size,
            width,
            height,
            created_at
        FROM event_images
        WHERE event_id IN ({placeholders})
        ORDER BY sort_order ASC, created_at ASC
        """,
        *event_ids,
    )

    audio_rows = await conn.fetch(
        f"""
        SELECT
            id,
            event_id,
            sort_order,
            original_filename,
            mime_type,
            file_size,
            duration_seconds,
            created_at
        FROM event_audios
        WHERE event_id IN ({placeholders})
        ORDER BY sort_order ASC, created_at ASC
        """,
        *event_ids,
    )

    tag_rows = await conn.fetch(
        f"""
        SELECT
            et.event_id,
            t.id,
            t.name,
            t.color,
            et.source
        FROM event_tags et
        JOIN event_book_tags t ON t.id = et.tag_id
        WHERE et.event_id IN ({placeholders})
        ORDER BY et.created_at ASC, t.name ASC
        """,
        *event_ids,
    )

    todo_rows = await conn.fetch(
        f"""
        SELECT
            id,
            book_id,
            event_id,
            assignee_id,
            title,
            description,
            status,
            priority,
            due_at,
            remind_at,
            is_ai_generated,
            completed_at,
            sort_order,
            created_at,
            updated_at,
            deleted_at
        FROM todos
        WHERE event_id IN ({placeholders}) AND deleted_at IS NULL
        ORDER BY sort_order ASC, created_at ASC
        """,
        *event_ids,
    )

    images_map: defaultdict[str, list[EventImageItem]] = defaultdict(list)
    for img in image_rows:
        img_id_str = str(img["id"])
        images_map[str(img["event_id"])].append(
            EventImageItem(
                id=img["id"],
                sort_order=img["sort_order"],
                original_filename=img["original_filename"],
                mime_type=img["mime_type"],
                file_size=img["file_size"],
                width=img["width"],
                height=img["height"],
                thumb_url=sign_image_url(
                    settings.app_secret_key,
                    "event",
                    img_id_str,
                    "thumb",
                    settings.image_url_ttl_seconds,
                ),
                original_url=sign_image_url(
                    settings.app_secret_key,
                    "event",
                    img_id_str,
                    "original",
                    settings.image_url_ttl_seconds,
                ),
                created_at=img["created_at"],
            )
        )

    audios_map: defaultdict[str, list[EventAudioItem]] = defaultdict(list)
    for aud in audio_rows:
        aud_id_str = str(aud["id"])
        audios_map[str(aud["event_id"])].append(
            EventAudioItem(
                id=aud["id"],
                sort_order=aud["sort_order"],
                original_filename=aud["original_filename"],
                mime_type=aud["mime_type"],
                file_size=aud["file_size"],
                duration_seconds=float(aud["duration_seconds"] or 0),
                audio_url=sign_image_url(
                    settings.app_secret_key,
                    "audio",
                    aud_id_str,
                    "original",
                    settings.image_url_ttl_seconds,
                ),
                created_at=aud["created_at"],
            )
        )

    tags_map: defaultdict[str, list[EventTagRef]] = defaultdict(list)
    for tag in tag_rows:
        tags_map[str(tag["event_id"])].append(
            EventTagRef(
                id=tag["id"],
                name=tag["name"],
                color=tag["color"],
                source=tag["source"],
            )
        )

    event_meta = {
        str(row["id"]): (
            row["book_name"],
            row["title"],
            images_map[str(row["id"])][0].thumb_url if images_map[str(row["id"])] else None,
        )
        for row in event_rows
    }

    todos_map: defaultdict[str, list[TodoItem]] = defaultdict(list)
    for todo in todo_rows:
        ev_id = str(todo["event_id"])
        book_name, event_title, event_thumb_url = event_meta.get(ev_id, ("", "", None))
        todos_map[ev_id].append(
            TodoItem(
                id=todo["id"],
                book_id=todo["book_id"],
                book_name=book_name,
                event_id=todo["event_id"],
                event_title=event_title,
                event_thumb_url=event_thumb_url,
                assignee_id=todo["assignee_id"],
                title=todo["title"],
                description=todo["description"],
                status=todo["status"],
                priority=todo["priority"],
                due_at=todo["due_at"],
                remind_at=todo["remind_at"],
                is_ai_generated=bool(todo["is_ai_generated"]),
                completed_at=todo["completed_at"],
                sort_order=todo["sort_order"],
                created_at=todo["created_at"],
                updated_at=todo["updated_at"],
                deleted_at=todo["deleted_at"],
            )
        )

    items: list[EventItem] = []
    for row in event_rows:
        ev_id = str(row["id"])
        items.append(
            EventItem(
                id=row["id"],
                book_id=row["book_id"],
                book_name=row["book_name"],
                entry_type=row.get("entry_type") or "event",
                source=row["source"],
                title=row["title"],
                note=row["note"],
                save_mode=row["save_mode"],
                ai_status=row["ai_status"],
                ai_brief=row.get("ai_brief") or "",
                ai_summary=row["ai_summary"],
                ai_error=row["ai_error"],
                ai_provider_id=row["ai_provider_id"],
                ai_provider_name=row["ai_provider_name"],
                ai_tokens_used=row["ai_tokens_used"],
                ai_duration_ms=row["ai_duration_ms"],
                is_archived=bool(row.get("is_archived", 0)),
                archived_at=row.get("archived_at"),
                converted_to_note_at=row.get("converted_to_note_at"),
                images=images_map[ev_id],
                audios=audios_map[ev_id],
                tags=tags_map[ev_id],
                todos=todos_map[ev_id],
                created_at=row["created_at"],
                updated_at=row["updated_at"],
            )
        )
    return items


async def _fetch_single_event_row(conn: SqliteConnection, event_id: UUID) -> dict[str, Any] | None:
    return await conn.fetchrow(
        """
        SELECT
            e.*,
            eb.name AS book_name,
            lp.name AS ai_provider_name
        FROM events e
        JOIN event_books eb ON eb.id = e.book_id
        LEFT JOIN llm_providers lp ON lp.id = e.ai_provider_id
        WHERE e.id = ? AND e.deleted_at IS NULL
        """,
        str(event_id),
    )


async def _load_event_for_user(
    conn: SqliteConnection,
    event_id: UUID,
    user_id: UUID,
    write: bool = False,
) -> dict[str, Any]:
    row = await _fetch_single_event_row(conn, event_id)
    if not row:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="事件不存在或已删除")
    await require_book_access(conn, UUID(row["book_id"]), user_id, write=write)
    return row


async def _resolve_enabled_provider(
    conn: SqliteConnection,
    provider_id: UUID | None,
    not_found_msg: str,
) -> UUID:
    if provider_id is not None:
        found = await conn.fetchval(
            "SELECT id FROM llm_providers WHERE id = ? AND is_enabled = 1",
            str(provider_id),
        )
        if found is None:
            raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="指定的大模型服务不存在或未启用")
        return UUID(found)

    default_id = await conn.fetchval(
        """
        SELECT id
        FROM llm_providers
        WHERE is_enabled = 1
        ORDER BY is_default DESC, created_at ASC
        LIMIT 1
        """
    )
    if default_id is None:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=not_found_msg)
    return UUID(default_id)


async def _save_uploaded_files(
    uploads: list[UploadFile],
    user_id: UUID,
    max_size_mb: int,
) -> list[StoredImage]:
    stored: list[StoredImage] = []
    try:
        for upload in uploads:
            content = await upload.read()
            saved = await asyncio.to_thread(
                save_event_image,
                user_id,
                content,
                upload.filename or "",
                max_size_mb,
            )
            stored.append(saved)
    except ValueError as exc:
        for item in stored:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc
    except Exception:
        for item in stored:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        raise
    return stored


async def _save_uploaded_audios(
    uploads: list[UploadFile],
    user_id: UUID,
    max_size_mb: int,
) -> list[StoredAudio]:
    stored: list[StoredAudio] = []
    try:
        for upload in uploads:
            content = await upload.read()
            saved = await asyncio.to_thread(
                save_event_audio,
                user_id,
                content,
                upload.filename or "",
                upload.content_type,
                max_size_mb,
            )
            stored.append(saved)
    except ValueError as exc:
        for item in stored:
            delete_relative_file(item.original_path)
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc
    except Exception:
        for item in stored:
            delete_relative_file(item.original_path)
        raise
    return stored


# -------------------- SSE 实时推送 --------------------

@router.get("/stream")
async def stream_events(
    request: Request,
    user: CurrentUser = Depends(get_current_user),
) -> StreamingResponse:
    """SSE 实时事件推送接口（支持 Bearer Token 或 ?token= 查询参数）。"""
    queue = ai_worker.broadcaster.subscribe(user.id)

    async def event_generator() -> AsyncIterator[str]:
        try:
            yield 'event: connected\ndata: {"ok": true}\n\n'
            while True:
                if await request.is_disconnected():
                    break
                try:
                    message = await asyncio.wait_for(queue.get(), timeout=25.0)
                except asyncio.TimeoutError:
                    yield ": keepalive\n\n"
                    continue

                event_name = message.get("event", "message")
                data_json = json.dumps(message.get("data", {}), ensure_ascii=False)
                yield f"event: {event_name}\ndata: {data_json}\n\n"
        finally:
            ai_worker.broadcaster.unsubscribe(user.id, queue)

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )


# -------------------- 创建事件 --------------------

@router.post("", response_model=EventItem, status_code=status.HTTP_201_CREATED)
async def create_event(
    book_id: str | None = Form(default=None),
    title: str = Form(default=""),
    note: str = Form(default=""),
    save_mode: str = Form(default="ai"),
    entry_type: str = Form(default="event"),
    provider_id: str | None = Form(default=None),
    tag_ids: str = Form(default=""),
    new_tags: str = Form(default=""),
    source: str = Form(default="web"),
    client_request_id: str | None = Form(default=None),
    images: list[UploadFile] | None = File(default=None),
    audios: list[UploadFile] | None = File(default=None),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    cleaned_mode = (save_mode or "ai").strip().lower()
    if cleaned_mode not in ("ai", "raw"):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="save_mode 仅支持 ai 或 raw")

    cleaned_entry_type = (entry_type or "event").strip().lower()
    if cleaned_entry_type not in ("event", "note"):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="entry_type 仅支持 event 或 note")

    cleaned_req_id = (client_request_id or "").strip()[:64] or None
    parsed_book_id = _parse_optional_uuid(book_id, "book_id") or user.default_book_id
    parsed_provider_id = _parse_optional_uuid(provider_id, "provider_id")
    parsed_tag_ids = _parse_uuid_list(tag_ids, "tag_ids")
    parsed_new_tags = _parse_string_list(new_tags, "new_tags")

    cleaned_title = (title or "").strip()[:120]
    cleaned_note = (note or "").strip()[:5000]
    cleaned_source = ((source or "web").strip() or "web")[:24]

    valid_uploads = [u for u in (images or []) if u and (u.filename or (u.size or 0) > 0)]
    valid_audios = [u for u in (audios or []) if u and (u.filename or (u.size or 0) > 0)]

    async with database.acquire() as conn:
        # 幂等键检查：命中已有记录直接返回
        if cleaned_req_id:
            existing_id = await conn.fetchval(
                """
                SELECT id
                FROM events
                WHERE created_by = ? AND client_request_id = ? AND deleted_at IS NULL
                """,
                str(user.id),
                cleaned_req_id,
            )
            if existing_id is not None:
                existing_row = await _fetch_single_event_row(conn, UUID(existing_id))
                if existing_row is not None:
                    return (await _assemble_events(conn, [existing_row]))[0]

        await require_book_access(conn, parsed_book_id, user.id, write=True)

        if not valid_uploads and not valid_audios and not cleaned_note:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="请至少填写内容，或附加图片/音频文件",
            )

        max_images = int(await get_system_setting(conn, "max_images_per_event", settings.max_images_per_event))
        max_size_mb = int(await get_system_setting(conn, "max_image_size_mb", settings.max_image_size_mb))

        if len(valid_uploads) > max_images:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"单个事件最多上传 {max_images} 张图片",
            )
        if len(valid_audios) > 5:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="单个事件最多上传 5 个音频附件",
            )

        resolved_provider_id: UUID | None = None
        if cleaned_mode == "ai":
            resolved_provider_id = await _resolve_enabled_provider(
                conn,
                parsed_provider_id,
                "尚未配置可用大模型，请选择原样保存或联系管理员配置",
            )

    stored_images = await _save_uploaded_files(valid_uploads, user.id, max_size_mb)
    try:
        stored_audios = await _save_uploaded_audios(valid_audios, user.id, max(30, max_size_mb))
    except Exception:
        for item in stored_images:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        raise
    ai_status = "pending" if cleaned_mode == "ai" else "none"

    created_event_id = uuid4()
    now = utc_now_iso()
    try:
        async with database.acquire() as conn:
            async with conn.transaction():
                await conn.execute(
                    """
                    INSERT INTO events(
                        id,
                        book_id,
                        created_by,
                        client_request_id,
                        entry_type,
                        source,
                        title,
                        note,
                        save_mode,
                        ai_status,
                        ai_provider_id,
                        converted_to_note_at,
                        created_at,
                        updated_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    str(created_event_id),
                    str(parsed_book_id),
                    str(user.id),
                    cleaned_req_id,
                    cleaned_entry_type,
                    cleaned_source,
                    cleaned_title,
                    cleaned_note,
                    cleaned_mode,
                    ai_status,
                    str(resolved_provider_id) if resolved_provider_id is not None else None,
                    now if cleaned_entry_type == "note" else None,
                    now,
                    now,
                )

                for idx, stored in enumerate(stored_images):
                    await conn.execute(
                        """
                        INSERT INTO event_images(
                            id,
                            event_id,
                            book_id,
                            sort_order,
                            original_filename,
                            mime_type,
                            file_size,
                            width,
                            height,
                            original_path,
                            thumb_path,
                            sha256,
                            created_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        str(uuid4()),
                        str(created_event_id),
                        str(parsed_book_id),
                        idx,
                        stored.original_filename,
                        stored.mime_type,
                        stored.file_size,
                        stored.width,
                        stored.height,
                        stored.original_path,
                        stored.thumb_path,
                        stored.sha256,
                        now,
                    )

                for idx, stored_aud in enumerate(stored_audios):
                    await conn.execute(
                        """
                        INSERT INTO event_audios(
                            id,
                            event_id,
                            book_id,
                            sort_order,
                            original_filename,
                            mime_type,
                            file_size,
                            duration_seconds,
                            original_path,
                            sha256,
                            created_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        str(uuid4()),
                        str(created_event_id),
                        str(parsed_book_id),
                        idx,
                        stored_aud.original_filename,
                        stored_aud.mime_type,
                        stored_aud.file_size,
                        0,
                        stored_aud.original_path,
                        stored_aud.sha256,
                        now,
                    )

                if parsed_tag_ids or parsed_new_tags:
                    await _bind_event_tags(
                        conn,
                        event_id=created_event_id,
                        book_id=parsed_book_id,
                        user_id=user.id,
                        tag_ids=parsed_tag_ids,
                        new_tags=parsed_new_tags,
                        replace_existing=False,
                    )

            row = await _fetch_single_event_row(conn, created_event_id)
            assert row is not None
            event_item = (await _assemble_events(conn, [row]))[0]
    except sqlite3.IntegrityError:
        for item in stored_images:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        for aud in stored_audios:
            delete_relative_file(aud.original_path)
        if cleaned_req_id:
            async with database.acquire() as conn:
                existing_id = await conn.fetchval(
                    """
                    SELECT id
                    FROM events
                    WHERE created_by = ? AND client_request_id = ? AND deleted_at IS NULL
                    """,
                    str(user.id),
                    cleaned_req_id,
                )
                if existing_id is not None:
                    existing_row = await _fetch_single_event_row(conn, UUID(existing_id))
                    if existing_row is not None:
                        return (await _assemble_events(conn, [existing_row]))[0]
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="重复提交的事件请求")
    except Exception:
        for item in stored_images:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        for aud in stored_audios:
            delete_relative_file(aud.original_path)
        raise

    if cleaned_mode == "ai":
        ai_worker.enqueue(
            created_event_id,
            strategy="replace_uncompleted",
            provider_id=resolved_provider_id,
            is_reanalyze=False,
        )

    return event_item


# -------------------- 事件列表与详情 --------------------

@router.get("", response_model=EventListResponse)
async def list_events(
    book_id: UUID | None = Query(default=None),
    tag_ids: str | None = Query(default=None),
    ai_status: str | None = Query(default=None),
    save_mode: str | None = Query(default=None),
    entry_type: str = Query(default="event"),
    archived: str = Query(default="active"),
    q: str | None = Query(default=None),
    page: int = Query(default=1, ge=1),
    page_size: int = Query(default=20, ge=1, le=100),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventListResponse:
    parsed_tag_ids = _parse_uuid_list(tag_ids, "tag_ids")

    async with database.acquire() as conn:
        if book_id is not None:
            await require_book_access(conn, book_id, user.id, write=False)

        conditions = ["e.deleted_at IS NULL"]
        params: list[Any] = [str(user.id)]

        if book_id is not None:
            conditions.append("e.book_id = ?")
            params.append(str(book_id))

        if ai_status and ai_status.strip():
            conditions.append("e.ai_status = ?")
            params.append(ai_status.strip())

        if save_mode and save_mode.strip():
            conditions.append("e.save_mode = ?")
            params.append(save_mode.strip())

        cleaned_entry_type = (entry_type or "event").strip().lower()
        if cleaned_entry_type in ("event", "note"):
            conditions.append("e.entry_type = ?")
            params.append(cleaned_entry_type)

        cleaned_archived = (archived or "active").strip().lower()
        if cleaned_entry_type != "note":
            if cleaned_archived == "active":
                conditions.append("e.is_archived = 0")
            elif cleaned_archived == "archived":
                conditions.append("e.is_archived = 1")

        if q and q.strip():
            keyword = f"%{q.strip().lower()}%"
            conditions.append(
                "(LOWER(e.title) LIKE ? OR LOWER(e.note) LIKE ? OR LOWER(e.ai_brief) LIKE ? OR LOWER(e.ai_summary) LIKE ?)"
            )
            params.extend([keyword, keyword, keyword, keyword])

        if parsed_tag_ids:
            tag_id_strs = [str(tid) for tid in parsed_tag_ids]
            placeholders = _placeholders(len(tag_id_strs))
            conditions.append(
                f"""(
                    SELECT COUNT(DISTINCT et.tag_id)
                    FROM event_tags et
                    WHERE et.event_id = e.id AND et.tag_id IN ({placeholders})
                ) = ?"""
            )
            params.extend(tag_id_strs)
            params.append(len(tag_id_strs))

        where_sql = " AND ".join(conditions)

        total = await conn.fetchval(
            f"""
            SELECT COUNT(*)
            FROM events e
            JOIN event_book_members m ON m.book_id = e.book_id AND m.user_id = ?
            WHERE {where_sql}
            """,
            *params,
        )

        offset = (page - 1) * page_size
        list_params = [*params, page_size, offset]

        rows = await conn.fetch(
            f"""
            SELECT
                e.*,
                eb.name AS book_name,
                lp.name AS ai_provider_name
            FROM events e
            JOIN event_book_members m ON m.book_id = e.book_id AND m.user_id = ?
            JOIN event_books eb ON eb.id = e.book_id
            LEFT JOIN llm_providers lp ON lp.id = e.ai_provider_id
            WHERE {where_sql}
            ORDER BY e.created_at DESC
            LIMIT ? OFFSET ?
            """,
            *list_params,
        )

        items = await _assemble_events(conn, rows)

    return EventListResponse(
        items=items,
        total=int(total or 0),
        page=page,
        page_size=page_size,
    )


@router.get("/{event_id}", response_model=EventItem)
async def get_event_detail(
    event_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        row = await _load_event_for_user(conn, event_id, user.id, write=False)
        return (await _assemble_events(conn, [row]))[0]


# -------------------- 手动修改事件（含跨事件簿迁移与标签重建） --------------------

@router.patch("/{event_id}", response_model=EventItem)
async def update_event(
    event_id: UUID,
    payload: EventUpdateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        async with conn.transaction():
            current = await _load_event_for_user(conn, event_id, user.id, write=True)
            current_book_id = UUID(current["book_id"])
            target_book_id = payload.book_id or current_book_id
            book_changed = target_book_id != current_book_id

            if book_changed:
                await require_book_access(conn, target_book_id, user.id, write=True)

            new_title = payload.title.strip()[:120] if payload.title is not None else current["title"]
            new_note = payload.note.strip()[:5000] if payload.note is not None else current["note"]
            new_brief = (
                payload.ai_brief.strip()[:300]
                if payload.ai_brief is not None
                else (current.get("ai_brief") or "")
            )
            new_summary = (
                payload.ai_summary.strip()[:5000] if payload.ai_summary is not None else current["ai_summary"]
            )
            now = utc_now_iso()

            if payload.is_archived is not None:
                next_is_archived = 1 if payload.is_archived else 0
                next_archived_at = now if payload.is_archived else None
            else:
                next_is_archived = int(current.get("is_archived") or 0)
                next_archived_at = current.get("archived_at")

            await conn.execute(
                """
                UPDATE events
                SET book_id = ?,
                    title = ?,
                    note = ?,
                    ai_brief = ?,
                    ai_summary = ?,
                    is_archived = ?,
                    archived_at = ?,
                    updated_at = ?
                WHERE id = ?
                """,
                str(target_book_id),
                new_title,
                new_note,
                new_brief,
                new_summary,
                next_is_archived,
                next_archived_at,
                now,
                str(event_id),
            )

            if payload.is_archived is True and payload.archive_todos:
                await conn.execute(
                    """
                    UPDATE todos
                    SET status = 'done',
                        completed_at = COALESCE(completed_at, ?),
                        updated_at = ?
                    WHERE event_id = ? AND deleted_at IS NULL AND status != 'done'
                    """,
                    now,
                    now,
                    str(event_id),
                )

            if book_changed:
                await conn.execute(
                    "UPDATE event_images SET book_id = ? WHERE event_id = ?",
                    str(target_book_id),
                    str(event_id),
                )
                await conn.execute(
                    "UPDATE event_audios SET book_id = ? WHERE event_id = ?",
                    str(target_book_id),
                    str(event_id),
                )
                await conn.execute(
                    "UPDATE todos SET book_id = ?, updated_at = ? WHERE event_id = ?",
                    str(target_book_id),
                    now,
                    str(event_id),
                )

            explicit_tags = payload.tag_ids is not None or payload.new_tags is not None
            if explicit_tags:
                cleaned_new_tags = [
                    normalize_tag_name(t) for t in (payload.new_tags or []) if normalize_tag_name(t)
                ]
                await _bind_event_tags(
                    conn,
                    event_id=event_id,
                    book_id=target_book_id,
                    user_id=user.id,
                    tag_ids=payload.tag_ids or [],
                    new_tags=cleaned_new_tags,
                    replace_existing=True,
                )
            elif book_changed:
                # 跨事件簿迁移时自动按标签名在目标事件簿匹配或补建并重建关联
                old_tags = await conn.fetch(
                    """
                    SELECT t.name, t.color, t.is_ai_created, et.source
                    FROM event_tags et
                    JOIN event_book_tags t ON t.id = et.tag_id
                    WHERE et.event_id = ?
                    ORDER BY et.created_at ASC
                    """,
                    str(event_id),
                )
                await conn.execute("DELETE FROM event_tags WHERE event_id = ?", str(event_id))
                for old_tag in old_tags:
                    mapped_tag_id = await _resolve_or_create_book_tag(
                        conn,
                        book_id=target_book_id,
                        name=old_tag["name"],
                        created_by=user.id,
                        color=old_tag["color"],
                        is_ai_created=bool(old_tag["is_ai_created"]),
                    )
                    if mapped_tag_id is not None:
                        await conn.execute(
                            """
                            INSERT OR IGNORE INTO event_tags(event_id, tag_id, source, created_at)
                            VALUES (?, ?, ?, ?)
                            """,
                            str(event_id),
                            str(mapped_tag_id),
                            old_tag["source"],
                            now,
                        )

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        return (await _assemble_events(conn, [refreshed]))[0]


# -------------------- 事件图片补充、排序、删除 --------------------

@router.post("/{event_id}/images", response_model=EventItem)
async def append_event_images(
    event_id: UUID,
    images: list[UploadFile] = File(...),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    valid_uploads = [u for u in images if u and (u.filename or (u.size or 0) > 0)]
    if not valid_uploads:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="请至少选择一张图片上传")

    async with database.acquire() as conn:
        current = await _load_event_for_user(conn, event_id, user.id, write=True)
        existing_count = int(
            await conn.fetchval("SELECT COUNT(*) FROM event_images WHERE event_id = ?", str(event_id)) or 0
        )
        max_images = int(await get_system_setting(conn, "max_images_per_event", settings.max_images_per_event))
        max_size_mb = int(await get_system_setting(conn, "max_image_size_mb", settings.max_image_size_mb))

        if existing_count + len(valid_uploads) > max_images:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"单个事件最多包含 {max_images} 张图片（当前已有 {existing_count} 张）",
            )

    stored_images = await _save_uploaded_files(valid_uploads, user.id, max_size_mb)
    try:
        async with database.acquire() as conn:
            async with conn.transaction():
                base_order = int(
                    await conn.fetchval(
                        "SELECT COALESCE(MAX(sort_order), -1) + 1 FROM event_images WHERE event_id = ?",
                        str(event_id),
                    )
                    or 0
                )
                now = utc_now_iso()
                for idx, stored in enumerate(stored_images):
                    await conn.execute(
                        """
                        INSERT INTO event_images(
                            id,
                            event_id,
                            book_id,
                            sort_order,
                            original_filename,
                            mime_type,
                            file_size,
                            width,
                            height,
                            original_path,
                            thumb_path,
                            sha256,
                            created_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        str(uuid4()),
                        str(event_id),
                        current["book_id"],
                        base_order + idx,
                        stored.original_filename,
                        stored.mime_type,
                        stored.file_size,
                        stored.width,
                        stored.height,
                        stored.original_path,
                        stored.thumb_path,
                        stored.sha256,
                        now,
                    )
                await conn.execute("UPDATE events SET updated_at = ? WHERE id = ?", now, str(event_id))

            refreshed = await _fetch_single_event_row(conn, event_id)
            assert refreshed is not None
            return (await _assemble_events(conn, [refreshed]))[0]
    except Exception:
        for item in stored_images:
            delete_relative_file(item.original_path)
            delete_relative_file(item.thumb_path)
        raise


@router.patch("/{event_id}/images/reorder", response_model=EventItem)
async def reorder_event_images(
    event_id: UUID,
    payload: ReorderImagesRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        async with conn.transaction():
            await _load_event_for_user(conn, event_id, user.id, write=True)
            rows = await conn.fetch(
                "SELECT id FROM event_images WHERE event_id = ? ORDER BY sort_order ASC, created_at ASC",
                str(event_id),
            )
            existing_ids = [UUID(row["id"]) for row in rows]
            existing_set = set(existing_ids)

            ordered: list[UUID] = []
            seen: set[UUID] = set()
            for img_id in payload.image_ids:
                if img_id not in existing_set:
                    raise HTTPException(
                        status_code=status.HTTP_400_BAD_REQUEST,
                        detail=f"图片 {img_id} 不属于该事件",
                    )
                if img_id not in seen:
                    seen.add(img_id)
                    ordered.append(img_id)

            for img_id in existing_ids:
                if img_id not in seen:
                    ordered.append(img_id)

            for idx, img_id in enumerate(ordered):
                await conn.execute(
                    "UPDATE event_images SET sort_order = ? WHERE id = ? AND event_id = ?",
                    idx,
                    str(img_id),
                    str(event_id),
                )

            await conn.execute("UPDATE events SET updated_at = ? WHERE id = ?", utc_now_iso(), str(event_id))

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        return (await _assemble_events(conn, [refreshed]))[0]


@router.delete("/{event_id}/images/{image_id}", response_model=EventItem)
async def delete_event_image(
    event_id: UUID,
    image_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        async with conn.transaction():
            await _load_event_for_user(conn, event_id, user.id, write=True)
            img_row = await conn.fetchrow(
                """
                SELECT original_path, thumb_path
                FROM event_images
                WHERE id = ? AND event_id = ?
                """,
                str(image_id),
                str(event_id),
            )
            if not img_row:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="图片不存在")

            await conn.execute(
                "DELETE FROM event_images WHERE id = ? AND event_id = ?",
                str(image_id),
                str(event_id),
            )
            await conn.execute("UPDATE events SET updated_at = ? WHERE id = ?", utc_now_iso(), str(event_id))

        delete_relative_file(img_row["original_path"])
        delete_relative_file(img_row["thumb_path"])

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        return (await _assemble_events(conn, [refreshed]))[0]


# -------------------- 事件音频补充与删除 --------------------

@router.post("/{event_id}/audios", response_model=EventItem)
async def append_event_audios(
    event_id: UUID,
    audios: list[UploadFile] = File(...),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    valid_audios = [u for u in audios if u and (u.filename or (u.size or 0) > 0)]
    if not valid_audios:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="请至少选择一个音频文件上传")

    async with database.acquire() as conn:
        current = await _load_event_for_user(conn, event_id, user.id, write=True)
        existing_count = int(
            await conn.fetchval("SELECT COUNT(*) FROM event_audios WHERE event_id = ?", str(event_id)) or 0
        )
        max_size_mb = int(await get_system_setting(conn, "max_image_size_mb", settings.max_image_size_mb))
        if existing_count + len(valid_audios) > 5:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"单个事件最多包含 5 个音频附件（当前已有 {existing_count} 个）",
            )

    stored_audios = await _save_uploaded_audios(valid_audios, user.id, max(30, max_size_mb))
    try:
        async with database.acquire() as conn:
            async with conn.transaction():
                base_order = int(
                    await conn.fetchval(
                        "SELECT COALESCE(MAX(sort_order), -1) + 1 FROM event_audios WHERE event_id = ?",
                        str(event_id),
                    )
                    or 0
                )
                now = utc_now_iso()
                for idx, stored_aud in enumerate(stored_audios):
                    await conn.execute(
                        """
                        INSERT INTO event_audios(
                            id, event_id, book_id, sort_order, original_filename,
                            mime_type, file_size, duration_seconds, original_path, sha256, created_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        str(uuid4()),
                        str(event_id),
                        current["book_id"],
                        base_order + idx,
                        stored_aud.original_filename,
                        stored_aud.mime_type,
                        stored_aud.file_size,
                        0,
                        stored_aud.original_path,
                        stored_aud.sha256,
                        now,
                    )
                await conn.execute("UPDATE events SET updated_at = ? WHERE id = ?", now, str(event_id))

            refreshed = await _fetch_single_event_row(conn, event_id)
            assert refreshed is not None
            return (await _assemble_events(conn, [refreshed]))[0]
    except Exception:
        for aud in stored_audios:
            delete_relative_file(aud.original_path)
        raise


@router.delete("/{event_id}/audios/{audio_id}", response_model=EventItem)
async def delete_event_audio(
    event_id: UUID,
    audio_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        async with conn.transaction():
            await _load_event_for_user(conn, event_id, user.id, write=True)
            aud_row = await conn.fetchrow(
                "SELECT original_path FROM event_audios WHERE id = ? AND event_id = ?",
                str(audio_id),
                str(event_id),
            )
            if not aud_row:
                raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="音频附件不存在")

            await conn.execute(
                "DELETE FROM event_audios WHERE id = ? AND event_id = ?",
                str(audio_id),
                str(event_id),
            )
            await conn.execute("UPDATE events SET updated_at = ? WHERE id = ?", utc_now_iso(), str(event_id))

        delete_relative_file(aud_row["original_path"])

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        return (await _assemble_events(conn, [refreshed]))[0]


# -------------------- 触发或重新执行 AI 解析 --------------------

@router.post("/{event_id}/analyze", response_model=EventItem)
async def analyze_event(
    event_id: UUID,
    payload: EventAnalyzeRequest | None = Body(default=None),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    req = payload or EventAnalyzeRequest()

    if ai_worker.is_processing(event_id):
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="该事件正在 AI 解析中，请稍候")

    async with database.acquire() as conn:
        async with conn.transaction():
            current = await _load_event_for_user(conn, event_id, user.id, write=True)
            resolved_provider_id = await _resolve_enabled_provider(
                conn,
                req.provider_id,
                "尚未配置可用大模型，请联系管理员配置",
            )

            was_analyzed_before = current["ai_status"] in ("completed", "failed")
            await conn.execute(
                """
                UPDATE events
                SET save_mode = 'ai',
                    ai_status = 'pending',
                    ai_error = '',
                    ai_provider_id = ?,
                    updated_at = ?
                WHERE id = ?
                """,
                str(resolved_provider_id),
                utc_now_iso(),
                str(event_id),
            )

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        item = (await _assemble_events(conn, [refreshed]))[0]

    ai_worker.enqueue(
        event_id,
        strategy=req.strategy,
        provider_id=resolved_provider_id,
        is_reanalyze=was_analyzed_before,
    )
    return item


# -------------------- 一键将事件移入笔记（待办转为普通记录并移除待办项） --------------------

@router.post("/{event_id}/convert-to-note", response_model=EventItem)
async def convert_event_to_note(
    event_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> EventItem:
    async with database.acquire() as conn:
        async with conn.transaction():
            current = await _load_event_for_user(conn, event_id, user.id, write=True)
            if (current.get("entry_type") or "event") == "note":
                return (await _assemble_events(conn, [current]))[0]

            todo_rows = await conn.fetch(
                """
                SELECT id, title, description, status, due_at
                FROM todos
                WHERE event_id = ? AND deleted_at IS NULL
                ORDER BY sort_order ASC, created_at ASC
                """,
                str(event_id),
            )

            now = utc_now_iso()
            existing_note = (current.get("note") or "").strip()

            if todo_rows:
                record_lines: list[str] = ["### 原待办记录"]
                for row in todo_rows:
                    mark = "x" if row["status"] == "done" else " "
                    line = f"- [{mark}] {str(row['title'] or '').strip()}"
                    desc = str(row["description"] or "").strip()
                    if desc:
                        line += f" — {desc}"
                    due_val = str(row["due_at"] or "").strip()
                    if due_val:
                        line += f"（截止：{due_val[:10]}）"
                    record_lines.append(line)

                todo_markdown = "\n".join(record_lines)
                merged_note = f"{existing_note}\n\n{todo_markdown}" if existing_note else todo_markdown
                merged_note = merged_note[:5000]

                await conn.execute(
                    """
                    UPDATE todos
                    SET deleted_at = ?, updated_at = ?
                    WHERE event_id = ? AND deleted_at IS NULL
                    """,
                    now,
                    now,
                    str(event_id),
                )
            else:
                merged_note = existing_note

            await conn.execute(
                """
                UPDATE events
                SET entry_type = 'note',
                    converted_to_note_at = ?,
                    note = ?,
                    is_archived = 0,
                    archived_at = NULL,
                    updated_at = ?
                WHERE id = ?
                """,
                now,
                merged_note,
                now,
                str(event_id),
            )

        refreshed = await _fetch_single_event_row(conn, event_id)
        assert refreshed is not None
        return (await _assemble_events(conn, [refreshed]))[0]


# -------------------- 删除事件 --------------------

@router.delete("/{event_id}")
async def delete_event(
    event_id: UUID,
    delete_todos: bool = Query(default=True),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        async with conn.transaction():
            await _load_event_for_user(conn, event_id, user.id, write=True)
            image_rows = await conn.fetch(
                "SELECT original_path, thumb_path FROM event_images WHERE event_id = ?",
                str(event_id),
            )
            audio_rows = await conn.fetch(
                "SELECT original_path FROM event_audios WHERE event_id = ?",
                str(event_id),
            )

            now = utc_now_iso()
            await conn.execute(
                "UPDATE events SET deleted_at = ?, updated_at = ? WHERE id = ?",
                now,
                now,
                str(event_id),
            )

            if delete_todos:
                await conn.execute(
                    """
                    UPDATE todos
                    SET deleted_at = ?, updated_at = ?
                    WHERE event_id = ? AND deleted_at IS NULL
                    """,
                    now,
                    now,
                    str(event_id),
                )
            else:
                await conn.execute(
                    """
                    UPDATE todos
                    SET event_id = NULL, updated_at = ?
                    WHERE event_id = ? AND deleted_at IS NULL
                    """,
                    now,
                    str(event_id),
                )

            await conn.execute("DELETE FROM event_tags WHERE event_id = ?", str(event_id))
            await conn.execute("DELETE FROM event_images WHERE event_id = ?", str(event_id))
            await conn.execute("DELETE FROM event_audios WHERE event_id = ?", str(event_id))

    for img in image_rows:
        delete_relative_file(img["original_path"])
        delete_relative_file(img["thumb_path"])
    for aud in audio_rows:
        delete_relative_file(aud["original_path"])

    return {"ok": True, "deleted_id": str(event_id)}
