"""异步多模态 AI 解析任务队列与 SSE 实时事件广播器（SQLite 版）。"""

from __future__ import annotations

import asyncio
import hashlib
import logging
import sqlite3
from collections import defaultdict
from collections.abc import Iterable
from dataclasses import dataclass
from typing import Any
from uuid import UUID, uuid4

from app.config import settings
from app.database import Database, SqliteConnection, dt_to_iso, utc_now_iso
from app.security import decrypt_secret
from app.services.llm_client import analyze_event_with_llm
from app.services.storage import encode_audio_for_llm, encode_image_for_llm

logger = logging.getLogger("flytodo.ai_worker")

# AI 新建标签使用的柔和调色板
AI_TAG_COLORS = (
    "#2563EB",
    "#0D9488",
    "#7C3AED",
    "#D97706",
    "#059669",
    "#DB2777",
    "#4F46E5",
    "#0284C7",
    "#65A30D",
    "#EA580C",
)


def pick_tag_color(tag_name: str) -> str:
    """根据标签名稳定挑选一个柔和标签色。"""
    digest = hashlib.sha256(tag_name.strip().lower().encode("utf-8")).digest()
    return AI_TAG_COLORS[digest[0] % len(AI_TAG_COLORS)]


def normalize_tag_name(raw_name: str) -> str:
    """清洗单个标签名：去除 # 与首尾空白并截断至 32 字符。"""
    return (raw_name or "").strip().lstrip("#＃").strip()[:32]


class EventBroadcaster:
    """按用户维护内存 SSE 订阅队列，支持一对多实时广播。"""

    def __init__(self) -> None:
        self._subscribers: defaultdict[UUID, set[asyncio.Queue[dict[str, Any]]]] = defaultdict(set)

    def subscribe(self, user_id: UUID) -> asyncio.Queue[dict[str, Any]]:
        queue: asyncio.Queue[dict[str, Any]] = asyncio.Queue(maxsize=100)
        self._subscribers[user_id].add(queue)
        return queue

    def unsubscribe(self, user_id: UUID, queue: asyncio.Queue[dict[str, Any]]) -> None:
        queues = self._subscribers.get(user_id)
        if not queues:
            return
        queues.discard(queue)
        if not queues:
            self._subscribers.pop(user_id, None)

    def publish(self, user_id: UUID, event_type: str, data: dict[str, Any]) -> None:
        queues = self._subscribers.get(user_id)
        if not queues:
            return
        payload = {"event": event_type, "data": data}
        for queue in list(queues):
            if queue.full():
                try:
                    queue.get_nowait()
                except asyncio.QueueEmpty:
                    pass
            try:
                queue.put_nowait(payload)
            except asyncio.QueueFull:
                pass

    def publish_to_users(
        self,
        user_ids: Iterable[UUID],
        event_type: str,
        data: dict[str, Any],
    ) -> None:
        for uid in set(user_ids):
            self.publish(uid, event_type, data)


@dataclass(frozen=True)
class AiTask:
    event_id: UUID
    strategy: str = "replace_uncompleted"
    provider_id: UUID | None = None
    is_reanalyze: bool = False


class AiWorkerManager:
    """后台多模态 AI 解析 Worker 管理器。"""

    def __init__(self) -> None:
        self.broadcaster = EventBroadcaster()
        self._db: Database | None = None
        self._queue: asyncio.Queue[AiTask] | None = None
        self._workers: list[asyncio.Task[None]] = []
        self._active_events: set[UUID] = set()
        self._event_locks: dict[UUID, asyncio.Lock] = {}
        self._running = False

    def _get_queue(self) -> asyncio.Queue[AiTask]:
        if self._queue is None:
            self._queue = asyncio.Queue()
        return self._queue

    def is_processing(self, event_id: UUID) -> bool:
        return event_id in self._active_events

    async def start(self, database: Database) -> None:
        """启动并发 worker 并自动恢复数据库里未完成的遗留解析任务。"""
        if self._running:
            return
        self._db = database
        self._queue = asyncio.Queue()
        self._running = True

        concurrency = max(1, settings.ai_worker_concurrency)
        for idx in range(concurrency):
            task = asyncio.create_task(self._worker_loop(idx + 1), name=f"flytodo-ai-worker-{idx + 1}")
            self._workers.append(task)

        try:
            async with database.acquire() as conn:
                rows = await conn.fetch(
                    """
                    SELECT id, ai_provider_id
                    FROM events
                    WHERE ai_status IN ('pending', 'processing')
                      AND deleted_at IS NULL
                    ORDER BY created_at ASC
                    """
                )
            for row in rows:
                self.enqueue(
                    event_id=UUID(row["id"]),
                    strategy="replace_uncompleted",
                    provider_id=UUID(row["ai_provider_id"]) if row["ai_provider_id"] else None,
                    is_reanalyze=False,
                )
            if rows:
                logger.info("已恢复 %d 个未完成的 AI 解析任务", len(rows))
        except Exception:
            logger.exception("扫描遗留 AI 解析任务失败")

    async def stop(self) -> None:
        """优雅停止所有后台 worker。"""
        self._running = False
        if not self._workers:
            return
        for worker in self._workers:
            worker.cancel()
        await asyncio.gather(*self._workers, return_exceptions=True)
        self._workers.clear()
        self._active_events.clear()
        self._event_locks.clear()

    def enqueue(
        self,
        event_id: UUID,
        strategy: str = "replace_uncompleted",
        provider_id: UUID | None = None,
        is_reanalyze: bool = False,
    ) -> None:
        """将事件解析任务推入异步队列。"""
        normalized_strategy = strategy if strategy in ("append", "replace_uncompleted") else "replace_uncompleted"
        self._get_queue().put_nowait(
            AiTask(
                event_id=event_id,
                strategy=normalized_strategy,
                provider_id=provider_id,
                is_reanalyze=is_reanalyze,
            )
        )

    async def _worker_loop(self, worker_idx: int) -> None:
        logger.info("AI 解析 worker-%d 已启动", worker_idx)
        queue = self._get_queue()
        while self._running:
            try:
                task = await queue.get()
            except asyncio.CancelledError:
                break

            try:
                await self._handle_task(task)
            except asyncio.CancelledError:
                raise
            except Exception:
                logger.exception("AI worker-%d 处理事件 %s 时出现未捕获异常", worker_idx, task.event_id)
            finally:
                queue.task_done()

        logger.info("AI 解析 worker-%d 已停止", worker_idx)

    async def _get_notify_user_ids(
        self,
        conn: SqliteConnection,
        book_id: UUID,
        created_by: UUID,
    ) -> list[UUID]:
        rows = await conn.fetch(
            "SELECT user_id FROM event_book_members WHERE book_id = ?",
            str(book_id),
        )
        uids = {UUID(row["user_id"]) for row in rows}
        uids.add(created_by)
        return list(uids)

    async def _resolve_provider(
        self,
        conn: SqliteConnection,
        requested_provider_id: UUID | None,
        event_provider_id: UUID | None,
    ) -> dict[str, Any] | None:
        if requested_provider_id is not None:
            row = await conn.fetchrow(
                "SELECT * FROM llm_providers WHERE id = ? AND is_enabled = 1",
                str(requested_provider_id),
            )
            if row:
                return row

        if event_provider_id is not None and event_provider_id != requested_provider_id:
            row = await conn.fetchrow(
                "SELECT * FROM llm_providers WHERE id = ? AND is_enabled = 1",
                str(event_provider_id),
            )
            if row:
                return row

        return await conn.fetchrow(
            """
            SELECT *
            FROM llm_providers
            WHERE is_enabled = 1
            ORDER BY is_default DESC, created_at ASC
            LIMIT 1
            """
        )

    async def _mark_failed(
        self,
        database: Database,
        event_id: UUID,
        book_id: UUID | None,
        notify_users: list[UUID],
        error_message: str,
    ) -> None:
        cleaned_err = (error_message or "AI 解析失败").strip()[:1000]
        try:
            async with database.acquire() as conn:
                await conn.execute(
                    """
                    UPDATE events
                    SET ai_status = 'failed',
                        ai_error = ?,
                        updated_at = ?
                    WHERE id = ? AND deleted_at IS NULL
                    """,
                    cleaned_err,
                    utc_now_iso(),
                    str(event_id),
                )
        except Exception:
            logger.exception("写入 AI 失败状态出错 event_id=%s", event_id)

        if notify_users:
            self.broadcaster.publish_to_users(
                notify_users,
                "event.ai_failed",
                {
                    "event_id": str(event_id),
                    "book_id": str(book_id) if book_id else "",
                    "ai_status": "failed",
                    "ai_error": cleaned_err,
                },
            )

    async def _handle_task(self, task: AiTask) -> None:
        database = self._db
        if database is None:
            logger.warning("AI worker 数据库未就绪，跳过事件 %s", task.event_id)
            return

        lock = self._event_locks.setdefault(task.event_id, asyncio.Lock())
        async with lock:
            self._active_events.add(task.event_id)
            book_id: UUID | None = None
            notify_users: list[UUID] = []
            try:
                async with database.acquire() as conn:
                    event_row = await conn.fetchrow(
                        """
                        SELECT e.*, u.timezone AS creator_timezone
                        FROM events e
                        JOIN users u ON u.id = e.created_by
                        WHERE e.id = ? AND e.deleted_at IS NULL
                        """,
                        str(task.event_id),
                    )
                    if not event_row:
                        logger.info("事件 %s 不存在或已删除，跳过 AI 解析", task.event_id)
                        return

                    book_id = UUID(event_row["book_id"])
                    created_by = UUID(event_row["created_by"])
                    event_provider_id = (
                        UUID(event_row["ai_provider_id"]) if event_row["ai_provider_id"] else None
                    )
                    notify_users = await self._get_notify_user_ids(conn, book_id, created_by)

                    provider = await self._resolve_provider(
                        conn,
                        task.provider_id,
                        event_provider_id,
                    )
                    if provider is None:
                        await self._mark_failed(
                            database,
                            task.event_id,
                            book_id,
                            notify_users,
                            "未配置可用的默认大模型服务",
                        )
                        return

                    # 更新为 processing 并推送 SSE
                    await conn.execute(
                        """
                        UPDATE events
                        SET ai_status = 'processing',
                            ai_provider_id = ?,
                            ai_error = '',
                            updated_at = ?
                        WHERE id = ?
                        """,
                        provider["id"],
                        utc_now_iso(),
                        str(task.event_id),
                    )

                    image_rows = await conn.fetch(
                        """
                        SELECT id, original_path
                        FROM event_images
                        WHERE event_id = ?
                        ORDER BY sort_order ASC, created_at ASC
                        """,
                        str(task.event_id),
                    )

                    audio_rows = await conn.fetch(
                        """
                        SELECT id, original_path, mime_type, original_filename
                        FROM event_audios
                        WHERE event_id = ?
                        ORDER BY sort_order ASC, created_at ASC
                        """,
                        str(task.event_id),
                    )

                    tag_rows = await conn.fetch(
                        """
                        SELECT t.name, COUNT(et.event_id) AS use_count
                        FROM event_book_tags t
                        LEFT JOIN event_tags et ON et.tag_id = t.id
                        WHERE t.book_id = ?
                        GROUP BY t.id, t.name
                        ORDER BY use_count DESC, t.created_at ASC
                        LIMIT 50
                        """,
                        str(book_id),
                    )

                self.broadcaster.publish_to_users(
                    notify_users,
                    "event.ai_processing",
                    {
                        "event_id": str(task.event_id),
                        "book_id": str(book_id),
                        "ai_status": "processing",
                        "provider_id": str(provider["id"]),
                        "provider_name": provider["name"],
                    },
                )

                # 在线程池中读取并编码图片与音频，避免阻塞事件循环
                encoded_images: list[tuple[str, str]] = []
                max_edge = int(provider["max_image_edge"] or 1536)
                for img_row in image_rows:
                    encoded = await asyncio.to_thread(
                        encode_image_for_llm,
                        img_row["original_path"],
                        max_edge,
                    )
                    encoded_images.append(encoded)

                encoded_audios: list[tuple[str, str, str]] = []
                skipped_audio_names: list[str] = []
                for aud_row in audio_rows:
                    try:
                        encoded_audio = await asyncio.to_thread(
                            encode_audio_for_llm,
                            aud_row["original_path"],
                            aud_row["mime_type"] or "",
                            aud_row["original_filename"] or "",
                        )
                        encoded_audios.append(encoded_audio)
                    except Exception as aud_exc:
                        logger.warning(
                            "编码事件音频失败，已跳过 audio_id=%s: %s",
                            aud_row["id"],
                            aud_exc,
                        )
                        if aud_row["original_filename"]:
                            skipped_audio_names.append(aud_row["original_filename"])

                api_key = decrypt_secret(settings.app_secret_key, provider["api_key_encrypted"] or "")
                existing_tag_names = [row["name"] for row in tag_rows]

                note_for_llm = event_row["note"] or ""
                if audio_rows:
                    audio_names = "、".join(r["original_filename"] for r in audio_rows if r["original_filename"])
                    if audio_names:
                        note_for_llm = f"{note_for_llm}\n[附带音频附件: {audio_names}]".strip()
                if skipped_audio_names:
                    note_for_llm = (
                        f"{note_for_llm}\n[注：以下音频因体积超限或读取失败未附带原声: {'、'.join(skipped_audio_names)}]"
                    ).strip()

                analysis = await analyze_event_with_llm(
                    base_url=provider["base_url"],
                    api_key=api_key,
                    model_name=provider["model_name"],
                    timeout_seconds=int(provider["timeout_seconds"] or 60),
                    system_prompt=provider["system_prompt"] or "",
                    images=encoded_images,
                    audios=encoded_audios,
                    note=note_for_llm,
                    existing_title=event_row["title"] or "",
                    existing_tags=existing_tag_names,
                    user_timezone=event_row["creator_timezone"] or "Asia/Shanghai",
                    entry_type=event_row.get("entry_type") or "event",
                )

                # 事务落库
                async with database.acquire() as conn:
                    async with conn.transaction():
                        fresh_event = await conn.fetchrow(
                            """
                            SELECT id, book_id, created_by, title, entry_type, deleted_at
                            FROM events
                            WHERE id = ?
                            """,
                            str(task.event_id),
                        )
                        if not fresh_event or fresh_event["deleted_at"] is not None:
                            logger.info("事件 %s 在 AI 解析期间已被删除，放弃落库", task.event_id)
                            return

                        current_book_id = UUID(fresh_event["book_id"])
                        current_title = (fresh_event["title"] or "").strip()
                        if analysis.title and (not current_title or task.is_reanalyze):
                            final_title = analysis.title
                        else:
                            final_title = fresh_event["title"] or ""

                        now = utc_now_iso()
                        await conn.execute(
                            """
                            UPDATE events
                            SET title = ?,
                                ai_brief = ?,
                                ai_summary = ?,
                                ai_status = 'completed',
                                ai_provider_id = ?,
                                ai_tokens_used = ?,
                                ai_duration_ms = ?,
                                ai_raw_response = ?,
                                ai_error = '',
                                updated_at = ?
                            WHERE id = ?
                            """,
                            final_title,
                            analysis.brief,
                            analysis.summary,
                            provider["id"],
                            analysis.tokens_used,
                            analysis.duration_ms,
                            analysis.raw_response[:20000],
                            now,
                            str(task.event_id),
                        )

                        # 标签归一化、优先复用并保留用户手工标签（并集）
                        for raw_tag in analysis.tags:
                            clean_tag = normalize_tag_name(raw_tag)
                            if not clean_tag:
                                continue
                            tag_id = await conn.fetchval(
                                """
                                SELECT id
                                FROM event_book_tags
                                WHERE book_id = ? AND LOWER(name) = LOWER(?)
                                """,
                                str(current_book_id),
                                clean_tag,
                            )
                            if tag_id is None:
                                new_tag_id = str(uuid4())
                                try:
                                    await conn.execute(
                                        """
                                        INSERT INTO event_book_tags(
                                            id, book_id, name, color, is_ai_created,
                                            created_by, created_at, updated_at
                                        )
                                        VALUES (?, ?, ?, ?, 1, ?, ?, ?)
                                        """,
                                        new_tag_id,
                                        str(current_book_id),
                                        clean_tag,
                                        pick_tag_color(clean_tag),
                                        fresh_event["created_by"],
                                        now,
                                        now,
                                    )
                                    tag_id = new_tag_id
                                except sqlite3.IntegrityError:
                                    tag_id = await conn.fetchval(
                                        """
                                        SELECT id
                                        FROM event_book_tags
                                        WHERE book_id = ? AND LOWER(name) = LOWER(?)
                                        """,
                                        str(current_book_id),
                                        clean_tag,
                                    )
                            if tag_id is not None:
                                await conn.execute(
                                    """
                                    INSERT OR IGNORE INTO event_tags(event_id, tag_id, source, created_at)
                                    VALUES (?, ?, 'ai', ?)
                                    """,
                                    str(task.event_id),
                                    str(tag_id),
                                    now,
                                )

                        # 待办入库策略（仅「事件」类型写入独立待办表，「笔记」类型不生成待办项）
                        is_note_entry = (fresh_event.get("entry_type") or "event") == "note"
                        if not is_note_entry:
                            if task.strategy == "replace_uncompleted":
                                await conn.execute(
                                    """
                                    UPDATE todos
                                    SET deleted_at = ?, updated_at = ?
                                    WHERE event_id = ?
                                      AND is_ai_generated = 1
                                      AND status != 'done'
                                      AND deleted_at IS NULL
                                    """,
                                    now,
                                    now,
                                    str(task.event_id),
                                )

                            base_sort = (
                                await conn.fetchval(
                                    """
                                    SELECT COALESCE(MAX(sort_order), -1) + 1
                                    FROM todos
                                    WHERE event_id = ? AND deleted_at IS NULL
                                    """,
                                    str(task.event_id),
                                )
                                or 0
                            )
                            for idx, todo in enumerate(analysis.todos):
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
                                        is_ai_generated,
                                        sort_order,
                                        created_at,
                                        updated_at
                                    )
                                    VALUES (?, ?, ?, ?, ?, ?, ?, 'pending', ?, ?, 1, ?, ?, ?)
                                    """,
                                    str(uuid4()),
                                    str(current_book_id),
                                    str(task.event_id),
                                    fresh_event["created_by"],
                                    fresh_event["created_by"],
                                    todo.title,
                                    todo.description,
                                    todo.priority,
                                    dt_to_iso(todo.due_at),
                                    base_sort + idx,
                                    now,
                                    now,
                                )

                self.broadcaster.publish_to_users(
                    notify_users,
                    "event.ai_completed",
                    {
                        "event_id": str(task.event_id),
                        "book_id": str(current_book_id),
                        "ai_status": "completed",
                        "title": final_title,
                        "todo_count": 0 if is_note_entry else len(analysis.todos),
                        "tokens_used": analysis.tokens_used,
                        "duration_ms": analysis.duration_ms,
                    },
                )
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                logger.exception("事件 %s AI 解析失败: %s", task.event_id, exc)
                await self._mark_failed(database, task.event_id, book_id, notify_users, str(exc))
            finally:
                self._active_events.discard(task.event_id)
                if not lock.locked():
                    self._event_locks.pop(task.event_id, None)


ai_worker = AiWorkerManager()
