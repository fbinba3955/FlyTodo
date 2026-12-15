"""待办事项 CRUD、多维筛选、增量同步与提醒拉取接口。"""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Any, Literal
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import APIRouter, Depends, HTTPException, Query, status

from app.config import settings
from app.database import Database, SqliteConnection, dt_to_iso, utc_now_iso
from app.deps import CurrentUser, get_current_user, get_db, require_book_access
from app.schemas import TodoCreateRequest, TodoItem, TodoListResponse, TodoUpdateRequest
from app.security import sign_image_url

router = APIRouter(prefix="/api/v1/todos", tags=["todos"])

_TODO_SELECT_SQL = """
SELECT
    t.id,
    t.book_id,
    eb.name AS book_name,
    t.event_id,
    e.title AS event_title,
    (
        SELECT ei.id
        FROM event_images ei
        WHERE ei.event_id = e.id
        ORDER BY ei.sort_order ASC, ei.created_at ASC
        LIMIT 1
    ) AS first_image_id,
    t.assignee_id,
    t.title,
    t.description,
    t.status,
    t.priority,
    t.due_at,
    t.remind_at,
    t.is_ai_generated,
    t.completed_at,
    t.sort_order,
    t.created_at,
    t.updated_at,
    t.deleted_at
FROM todos t
JOIN event_books eb ON eb.id = t.book_id
JOIN event_book_members m ON m.book_id = t.book_id AND m.user_id = ?
LEFT JOIN events e ON e.id = t.event_id AND e.deleted_at IS NULL
"""


def _resolve_timezone(tz_name: str):
    try:
        return ZoneInfo(tz_name)
    except (ZoneInfoNotFoundError, KeyError, ValueError):
        try:
            return ZoneInfo("Asia/Shanghai")
        except Exception:
            return timezone.utc


def _row_to_todo_item(row: dict[str, Any]) -> TodoItem:
    first_image_id = row["first_image_id"]
    event_thumb_url = (
        sign_image_url(
            settings.app_secret_key,
            "event",
            str(first_image_id),
            "thumb",
            settings.image_url_ttl_seconds,
        )
        if first_image_id is not None
        else None
    )
    return TodoItem(
        id=row["id"],
        book_id=row["book_id"],
        book_name=row["book_name"],
        event_id=row["event_id"],
        event_title=row["event_title"],
        event_thumb_url=event_thumb_url,
        assignee_id=row["assignee_id"],
        title=row["title"],
        description=row["description"],
        status=row["status"],
        priority=row["priority"],
        due_at=row["due_at"],
        remind_at=row["remind_at"],
        is_ai_generated=bool(row["is_ai_generated"]),
        completed_at=row["completed_at"],
        sort_order=row["sort_order"],
        created_at=row["created_at"],
        updated_at=row["updated_at"],
        deleted_at=row["deleted_at"],
    )


def _parse_tag_ids(raw: str | None) -> list[UUID]:
    if not raw:
        return []
    result: list[UUID] = []
    for part in raw.split(","):
        cleaned = part.strip()
        if not cleaned:
            continue
        try:
            result.append(UUID(cleaned))
        except ValueError:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"无效的标签 ID 格式: {cleaned}",
            )
    return result


async def _fetch_todo_for_user(
    conn: SqliteConnection,
    user_id: UUID,
    todo_id: UUID,
) -> TodoItem:
    row = await conn.fetchrow(
        f"{_TODO_SELECT_SQL} WHERE t.id = ? AND t.deleted_at IS NULL",
        str(user_id),
        str(todo_id),
    )
    if not row:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="待办事项不存在或无权访问",
        )
    return _row_to_todo_item(row)


@router.post("", response_model=TodoItem)
async def create_todo(
    payload: TodoCreateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TodoItem:
    title = payload.title.strip()
    if not title:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="待办标题不能为空")

    async with database.acquire() as conn:
        if payload.event_id is not None:
            event_row = await conn.fetchrow(
                "SELECT id, book_id FROM events WHERE id = ? AND deleted_at IS NULL",
                str(payload.event_id),
            )
            if not event_row:
                raise HTTPException(
                    status_code=status.HTTP_404_NOT_FOUND,
                    detail="关联的事件不存在或已删除",
                )
            target_book_id = UUID(event_row["book_id"])
            await require_book_access(conn, target_book_id, user.id, write=True)
        else:
            target_book_id = payload.book_id or user.default_book_id
            await require_book_access(conn, target_book_id, user.id, write=True)

        todo_id = uuid4()
        now = utc_now_iso()
        await conn.execute(
            """
            INSERT INTO todos(
                id,
                book_id,
                event_id,
                created_by,
                assignee_id,
                title,
                description,
                status,
                priority,
                due_at,
                remind_at,
                is_ai_generated,
                sort_order,
                created_at,
                updated_at
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, 'pending', ?, ?, ?, 0, 0, ?, ?)
            """,
            str(todo_id),
            str(target_book_id),
            str(payload.event_id) if payload.event_id is not None else None,
            str(user.id),
            str(user.id),
            title,
            payload.description.strip(),
            payload.priority,
            dt_to_iso(payload.due_at),
            dt_to_iso(payload.remind_at),
            now,
            now,
        )
        return await _fetch_todo_for_user(conn, user.id, todo_id)


@router.get("", response_model=TodoListResponse)
async def list_todos(
    book_id: UUID | None = Query(default=None),
    event_id: UUID | None = Query(default=None),
    tag_ids: str | None = Query(default=None),
    status_filter: Literal["pending", "in_progress", "done", "archived"] | None = Query(
        default=None, alias="status"
    ),
    priority: Literal["low", "medium", "high"] | None = Query(default=None),
    view: Literal["today", "upcoming", "overdue", "all", "completed"] | None = Query(
        default=None
    ),
    q: str | None = Query(default=None),
    updated_since: datetime | None = Query(default=None),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TodoListResponse:
    parsed_tag_ids = _parse_tag_ids(tag_ids)

    params: list[object] = [str(user.id)]
    conditions: list[str] = []

    if updated_since is not None:
        params.append(dt_to_iso(updated_since))
        conditions.append("t.updated_at >= ?")
    else:
        conditions.append("t.deleted_at IS NULL")

    if book_id is not None:
        params.append(str(book_id))
        conditions.append("t.book_id = ?")

    if event_id is not None:
        params.append(str(event_id))
        conditions.append("t.event_id = ?")

    if parsed_tag_ids:
        placeholders = ",".join(["?"] * len(parsed_tag_ids))
        params.extend(str(tid) for tid in parsed_tag_ids)
        conditions.append(
            f"""
            EXISTS (
                SELECT 1
                FROM event_tags et
                WHERE et.event_id = t.event_id
                  AND et.tag_id IN ({placeholders})
            )
            """
        )

    if status_filter is not None:
        params.append(status_filter)
        conditions.append("t.status = ?")

    if priority is not None:
        params.append(priority)
        conditions.append("t.priority = ?")

    if q is not None and q.strip():
        pattern = f"%{q.strip().lower()}%"
        params.extend([pattern, pattern])
        conditions.append("(LOWER(t.title) LIKE ? OR LOWER(t.description) LIKE ?)")

    now_utc = datetime.now(timezone.utc)
    if view == "today":
        tz = _resolve_timezone(user.timezone)
        local_now = now_utc.astimezone(tz)
        today_start = local_now.replace(hour=0, minute=0, second=0, microsecond=0)
        today_end = today_start + timedelta(days=1)
        params.extend([dt_to_iso(today_start), dt_to_iso(today_end)])
        conditions.append("t.status IN ('pending', 'in_progress')")
        conditions.append("t.due_at >= ? AND t.due_at < ?")
    elif view == "upcoming":
        tz = _resolve_timezone(user.timezone)
        local_now = now_utc.astimezone(tz)
        today_end = local_now.replace(hour=0, minute=0, second=0, microsecond=0) + timedelta(days=1)
        params.append(dt_to_iso(today_end))
        conditions.append("t.status IN ('pending', 'in_progress')")
        conditions.append("t.due_at IS NOT NULL AND t.due_at >= ?")
    elif view == "overdue":
        params.append(dt_to_iso(now_utc))
        conditions.append("t.status IN ('pending', 'in_progress')")
        conditions.append("t.due_at IS NOT NULL AND t.due_at < ?")
    elif view == "completed":
        conditions.append("t.status = 'done'")

    where_clause = f" WHERE {' AND '.join(conditions)}" if conditions else ""

    if view == "completed":
        order_clause = (
            " ORDER BY CASE WHEN t.completed_at IS NULL THEN 1 ELSE 0 END ASC, "
            "t.completed_at DESC, t.updated_at DESC"
        )
    elif updated_since is not None:
        order_clause = " ORDER BY t.updated_at ASC, t.created_at ASC"
    else:
        order_clause = """
        ORDER BY
            CASE WHEN t.status IN ('done', 'archived') THEN 1 ELSE 0 END ASC,
            CASE WHEN t.due_at IS NULL THEN 1 ELSE 0 END ASC,
            t.due_at ASC,
            CASE t.priority WHEN 'high' THEN 0 WHEN 'medium' THEN 1 ELSE 2 END ASC,
            t.sort_order ASC,
            t.created_at DESC
        """

    async with database.acquire() as conn:
        rows = await conn.fetch(f"{_TODO_SELECT_SQL}{where_clause}{order_clause}", *params)

    items = [_row_to_todo_item(row) for row in rows]
    return TodoListResponse(
        items=items,
        total=len(items),
        server_time=datetime.now(timezone.utc),
    )


@router.get("/reminders", response_model=list[TodoItem])
async def list_todo_reminders(
    within_hours: int = Query(default=168, ge=1, le=8760),
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> list[TodoItem]:
    cutoff = dt_to_iso(datetime.now(timezone.utc) + timedelta(hours=within_hours))
    async with database.acquire() as conn:
        rows = await conn.fetch(
            f"""
            {_TODO_SELECT_SQL}
            WHERE t.deleted_at IS NULL
              AND t.status NOT IN ('done', 'archived')
              AND t.remind_at IS NOT NULL
              AND t.remind_at <= ?
            ORDER BY t.remind_at ASC
            """,
            str(user.id),
            cutoff,
        )
    return [_row_to_todo_item(row) for row in rows]


@router.get("/{todo_id}", response_model=TodoItem)
async def get_todo(
    todo_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TodoItem:
    async with database.acquire() as conn:
        return await _fetch_todo_for_user(conn, user.id, todo_id)


@router.patch("/{todo_id}", response_model=TodoItem)
async def update_todo(
    todo_id: UUID,
    payload: TodoUpdateRequest,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> TodoItem:
    updates: list[str] = []
    params: list[object] = []
    now = utc_now_iso()

    if payload.title is not None:
        cleaned_title = payload.title.strip()
        if not cleaned_title:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="待办标题不能为空",
            )
        params.append(cleaned_title)
        updates.append("title = ?")

    if payload.description is not None:
        params.append(payload.description.strip())
        updates.append("description = ?")

    if payload.status is not None:
        params.append(payload.status)
        updates.append("status = ?")
        if payload.status == "done":
            params.append(now)
            updates.append("completed_at = ?")
        else:
            updates.append("completed_at = NULL")

    if payload.priority is not None:
        params.append(payload.priority)
        updates.append("priority = ?")

    if payload.clear_due_at:
        updates.append("due_at = NULL")
    elif payload.due_at is not None:
        params.append(dt_to_iso(payload.due_at))
        updates.append("due_at = ?")

    if payload.clear_remind_at:
        updates.append("remind_at = NULL")
    elif payload.remind_at is not None:
        params.append(dt_to_iso(payload.remind_at))
        updates.append("remind_at = ?")

    if payload.sort_order is not None:
        params.append(payload.sort_order)
        updates.append("sort_order = ?")

    async with database.acquire() as conn:
        access_row = await conn.fetchrow(
            """
            SELECT t.id, m.role AS member_role
            FROM todos t
            JOIN event_book_members m ON m.book_id = t.book_id AND m.user_id = ?
            WHERE t.id = ? AND t.deleted_at IS NULL
            """,
            str(user.id),
            str(todo_id),
        )
        if not access_row:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="待办事项不存在或无权访问",
            )
        if access_row["member_role"] not in ("owner", "editor"):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="当前角色无写入权限",
            )

        if updates:
            params.extend([now, str(todo_id)])
            sql = f"UPDATE todos SET {', '.join(updates)}, updated_at = ? WHERE id = ?"
            await conn.execute(sql, *params)

        return await _fetch_todo_for_user(conn, user.id, todo_id)


@router.delete("/{todo_id}")
async def delete_todo(
    todo_id: UUID,
    user: CurrentUser = Depends(get_current_user),
    database: Database = Depends(get_db),
) -> dict[str, object]:
    async with database.acquire() as conn:
        access_row = await conn.fetchrow(
            """
            SELECT t.id, m.role AS member_role
            FROM todos t
            JOIN event_book_members m ON m.book_id = t.book_id AND m.user_id = ?
            WHERE t.id = ? AND t.deleted_at IS NULL
            """,
            str(user.id),
            str(todo_id),
        )
        if not access_row:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="待办事项不存在或无权访问",
            )
        if access_row["member_role"] not in ("owner", "editor"):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="当前角色无写入权限",
            )

        now = utc_now_iso()
        await conn.execute(
            "UPDATE todos SET deleted_at = ?, updated_at = ? WHERE id = ?",
            now,
            now,
            str(todo_id),
        )

    return {"ok": True, "message": "待办事项已删除"}
