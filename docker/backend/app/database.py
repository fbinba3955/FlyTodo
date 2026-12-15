"""SQLite (aiosqlite + WAL) 异步连接管理、写锁保护与顺序 SQL 自动迁移。"""

from __future__ import annotations

import asyncio
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, AsyncIterator
from uuid import UUID

import aiosqlite

logger = logging.getLogger("flytodo.database")


def utc_now_iso() -> str:
    """返回标准 ISO-8601 UTC 时间字符串（可按字典序直接排序比较）。"""
    return datetime.now(timezone.utc).isoformat()


def dt_to_iso(value: datetime | str | None) -> str | None:
    if value is None:
        return None
    if isinstance(value, str):
        return value
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    else:
        value = value.astimezone(timezone.utc)
    return value.isoformat()


def _normalize_param(value: Any) -> Any:
    if isinstance(value, UUID):
        return str(value)
    if isinstance(value, datetime):
        return dt_to_iso(value)
    if isinstance(value, bool):
        return 1 if value else 0
    return value


class SqliteConnection:
    """对 aiosqlite.Connection 的轻量封装，提供 fetch/fetchrow/fetchval/execute/transaction。"""

    def __init__(self, raw: aiosqlite.Connection, write_lock: asyncio.Lock) -> None:
        self._raw = raw
        self._write_lock = write_lock
        self._in_tx = False

    async def fetch(self, sql: str, *params: Any) -> list[dict[str, Any]]:
        args = tuple(_normalize_param(p) for p in params)
        async with self._raw.execute(sql, args) as cursor:
            rows = await cursor.fetchall()
            return [dict(row) for row in rows]

    async def fetchrow(self, sql: str, *params: Any) -> dict[str, Any] | None:
        args = tuple(_normalize_param(p) for p in params)
        async with self._raw.execute(sql, args) as cursor:
            row = await cursor.fetchone()
            return dict(row) if row is not None else None

    async def fetchval(self, sql: str, *params: Any) -> Any:
        args = tuple(_normalize_param(p) for p in params)
        async with self._raw.execute(sql, args) as cursor:
            row = await cursor.fetchone()
            if row is None:
                return None
            return row[0]

    async def execute(self, sql: str, *params: Any) -> int:
        args = tuple(_normalize_param(p) for p in params)
        if self._in_tx:
            cursor = await self._raw.execute(sql, args)
            return cursor.rowcount
        async with self._write_lock:
            cursor = await self._raw.execute(sql, args)
            await self._raw.commit()
            return cursor.rowcount

    async def executescript(self, script: str) -> None:
        async with self._write_lock:
            await self._raw.executescript(script)
            await self._raw.commit()

    @asynccontextmanager
    async def transaction(self) -> AsyncIterator[None]:
        if self._in_tx:
            yield
            return
        async with self._write_lock:
            self._in_tx = True
            await self._raw.execute("BEGIN IMMEDIATE")
            try:
                yield
                await self._raw.commit()
            except Exception:
                await self._raw.rollback()
                raise
            finally:
                self._in_tx = False


class Database:
    """SQLite 数据库管理器（WAL 模式，单进程协程安全）。"""

    def __init__(self, sqlite_path: Path) -> None:
        self.sqlite_path = sqlite_path
        self._raw: aiosqlite.Connection | None = None
        self._conn: SqliteConnection | None = None
        self._write_lock = asyncio.Lock()

    async def connect(self) -> None:
        self.sqlite_path.parent.mkdir(parents=True, exist_ok=True)
        raw = await aiosqlite.connect(
            str(self.sqlite_path),
            isolation_level=None,
            timeout=30.0,
        )
        raw.row_factory = aiosqlite.Row
        await raw.execute("PRAGMA journal_mode = WAL;")
        await raw.execute("PRAGMA synchronous = NORMAL;")
        await raw.execute("PRAGMA foreign_keys = ON;")
        await raw.execute("PRAGMA busy_timeout = 5000;")
        self._raw = raw
        self._conn = SqliteConnection(raw, self._write_lock)
        logger.info("SQLite 数据库已连接: %s (WAL 模式)", self.sqlite_path)

    async def close(self) -> None:
        if self._raw is not None:
            await self._raw.close()
            self._raw = None
            self._conn = None

    def require_conn(self) -> SqliteConnection:
        if self._conn is None:
            raise RuntimeError("SQLite 数据库尚未初始化")
        return self._conn

    @asynccontextmanager
    async def acquire(self) -> AsyncIterator[SqliteConnection]:
        yield self.require_conn()

    async def is_available(self) -> bool:
        try:
            val = await self.require_conn().fetchval("SELECT 1")
            return val == 1
        except Exception:
            return False

    async def run_migrations(self, migrations_dir: Path) -> None:
        """按文件名顺序幂等执行 migrations/*.sql。"""
        if not migrations_dir.exists():
            logger.warning("迁移目录不存在: %s", migrations_dir)
            return

        conn = self.require_conn()
        await conn.execute(
            """
            CREATE TABLE IF NOT EXISTS schema_migrations (
                filename TEXT PRIMARY KEY,
                applied_at TEXT NOT NULL
            )
            """
        )
        applied = {
            row["filename"]
            for row in await conn.fetch("SELECT filename FROM schema_migrations")
        }
        for sql_file in sorted(migrations_dir.glob("*.sql")):
            if sql_file.name in applied:
                continue
            sql_text = sql_file.read_text(encoding="utf-8")
            logger.info("执行 SQLite 迁移: %s", sql_file.name)
            await conn.executescript(sql_text)
            await conn.execute(
                "INSERT INTO schema_migrations(filename, applied_at) VALUES (?, ?)",
                sql_file.name,
                utc_now_iso(),
            )
