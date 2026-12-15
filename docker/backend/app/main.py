"""FlyTodo FastAPI 应用入口、生命周期管理与路由注册（SQLite 单文件数据版）。"""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.config import settings
from app.deps import db
from app.routers import admin, auth, books, events, images, system, todos
from app.services.ai_worker import ai_worker
from app.services.storage import ensure_upload_dir

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger("flytodo.main")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    ensure_upload_dir()
    await db.connect()
    await db.run_migrations(settings.migrations_dir)
    await system.bootstrap_admin_from_env(db)
    await ai_worker.start(db)
    logger.info(
        "FlyTodo 后端服务启动完成 (version=%s, sqlite=%s)",
        settings.app_version,
        settings.sqlite_path,
    )
    try:
        yield
    finally:
        await ai_worker.stop()
        await db.close()
        logger.info("FlyTodo 后端服务已停止")


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(system.router)
app.include_router(auth.router)
app.include_router(books.router)
app.include_router(events.router)
app.include_router(images.router)
app.include_router(todos.router)
app.include_router(admin.router)
