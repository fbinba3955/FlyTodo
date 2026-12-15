"""Pydantic 请求与响应数据契约（前后端与二期移动端统一标准）。"""

from __future__ import annotations

from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field


# -------------------- 系统与初始化 --------------------

class SystemInfoResponse(BaseModel):
    app_name: str
    version: str
    initialized: bool
    has_default_llm: bool
    registration_mode: Literal["admin_only", "invite_only", "open"]
    max_images_per_event: int
    max_image_size_mb: int


class BootstrapRequest(BaseModel):
    username: str = Field(min_length=2, max_length=64)
    display_name: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=6, max_length=128)
    timezone: str = Field(default="Asia/Shanghai", max_length=64)


# -------------------- 认证与会话 --------------------

class UserProfile(BaseModel):
    id: UUID
    username: str
    display_name: str
    role: Literal["admin", "member"]
    timezone: str
    default_book_id: UUID
    is_active: bool = True
    created_at: datetime | None = None


class LoginRequest(BaseModel):
    username: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=1, max_length=128)
    device_type: Literal["web", "android", "harmonyos"] = "web"
    device_name: str = Field(default="", max_length=128)


class RegisterRequest(BaseModel):
    username: str = Field(min_length=2, max_length=64)
    display_name: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=6, max_length=128)
    invite_code: str = Field(default="", max_length=32)
    timezone: str = Field(default="Asia/Shanghai", max_length=64)
    device_type: Literal["web", "android", "harmonyos"] = "web"
    device_name: str = Field(default="", max_length=128)


class AuthTokenResponse(BaseModel):
    token: str
    expires_at: datetime
    user: UserProfile


class UpdateProfileRequest(BaseModel):
    display_name: str | None = Field(default=None, min_length=1, max_length=64)
    timezone: str | None = Field(default=None, min_length=1, max_length=64)
    current_password: str | None = None
    new_password: str | None = Field(default=None, min_length=6, max_length=128)


class SessionItem(BaseModel):
    id: UUID
    device_type: str
    device_name: str
    is_current: bool
    last_used_at: datetime
    expires_at: datetime
    created_at: datetime


class ApiTokenCreateRequest(BaseModel):
    name: str = Field(min_length=1, max_length=64)
    expires_days: int | None = Field(default=None, ge=1, le=3650)


class ApiTokenItem(BaseModel):
    id: UUID
    name: str
    token_prefix: str
    expires_at: datetime | None = None
    last_used_at: datetime | None = None
    is_expired: bool = False
    created_at: datetime


class ApiTokenCreateResponse(ApiTokenItem):
    token: str


# -------------------- 事件簿与标签 --------------------

class TagItem(BaseModel):
    id: UUID
    book_id: UUID
    name: str
    color: str
    is_ai_created: bool
    event_count: int = 0
    created_at: datetime


class TagCreateRequest(BaseModel):
    name: str = Field(min_length=1, max_length=32)
    color: str = Field(default="#2563EB", max_length=16)


class TagUpdateRequest(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=32)
    color: str | None = Field(default=None, max_length=16)


class EventBookItem(BaseModel):
    id: UUID
    name: str
    description: str
    cover_color: str
    cover_url: str | None = None
    cover_thumb_url: str | None = None
    is_default: bool
    visibility: Literal["private", "shared"]
    sort_order: int
    event_count: int = 0
    note_count: int = 0
    pending_todo_count: int = 0
    tag_count: int = 0
    created_at: datetime
    updated_at: datetime


class EventBookDetailResponse(EventBookItem):
    tags: list[TagItem] = Field(default_factory=list)


class EventBookCreateRequest(BaseModel):
    name: str = Field(min_length=1, max_length=64)
    description: str = Field(default="", max_length=500)
    cover_color: str = Field(default="#2563EB", max_length=32)


class EventBookUpdateRequest(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=64)
    description: str | None = Field(default=None, max_length=500)
    cover_color: str | None = Field(default=None, max_length=32)
    sort_order: int | None = None


# -------------------- 事件与图片 --------------------

class EventImageItem(BaseModel):
    id: UUID
    sort_order: int
    original_filename: str
    mime_type: str
    file_size: int
    width: int
    height: int
    thumb_url: str
    original_url: str
    created_at: datetime


class EventAudioItem(BaseModel):
    id: UUID
    sort_order: int
    original_filename: str
    mime_type: str
    file_size: int
    duration_seconds: float = 0
    audio_url: str
    created_at: datetime


class EventTagRef(BaseModel):
    id: UUID
    name: str
    color: str
    source: Literal["user", "ai"] = "user"


class TodoItem(BaseModel):
    id: UUID
    book_id: UUID
    book_name: str = ""
    event_id: UUID | None = None
    event_title: str | None = None
    event_thumb_url: str | None = None
    assignee_id: UUID | None = None
    title: str
    description: str
    status: Literal["pending", "in_progress", "done", "archived"]
    priority: Literal["low", "medium", "high"]
    due_at: datetime | None = None
    remind_at: datetime | None = None
    is_ai_generated: bool
    completed_at: datetime | None = None
    sort_order: int = 0
    created_at: datetime
    updated_at: datetime
    deleted_at: datetime | None = None


class EventItem(BaseModel):
    id: UUID
    book_id: UUID
    book_name: str = ""
    entry_type: Literal["event", "note"] = "event"
    source: str
    title: str
    note: str
    save_mode: Literal["raw", "ai"]
    ai_status: Literal["none", "pending", "processing", "completed", "failed"]
    ai_brief: str = ""
    ai_summary: str
    ai_error: str
    ai_provider_id: UUID | None = None
    ai_provider_name: str | None = None
    ai_tokens_used: int = 0
    ai_duration_ms: int = 0
    is_archived: bool = False
    archived_at: datetime | None = None
    converted_to_note_at: datetime | None = None
    images: list[EventImageItem] = Field(default_factory=list)
    audios: list[EventAudioItem] = Field(default_factory=list)
    tags: list[EventTagRef] = Field(default_factory=list)
    todos: list[TodoItem] = Field(default_factory=list)
    created_at: datetime
    updated_at: datetime


class EventListResponse(BaseModel):
    items: list[EventItem]
    total: int
    page: int
    page_size: int


class EventUpdateRequest(BaseModel):
    title: str | None = Field(default=None, max_length=120)
    note: str | None = Field(default=None, max_length=5000)
    ai_brief: str | None = Field(default=None, max_length=300)
    ai_summary: str | None = Field(default=None, max_length=5000)
    book_id: UUID | None = None
    tag_ids: list[UUID] | None = None
    new_tags: list[str] | None = None
    is_archived: bool | None = None
    archive_todos: bool = False


class EventAnalyzeRequest(BaseModel):
    provider_id: UUID | None = None
    strategy: Literal["append", "replace_uncompleted"] = "replace_uncompleted"


class ReorderImagesRequest(BaseModel):
    image_ids: list[UUID]


# -------------------- 待办请求 --------------------

class TodoCreateRequest(BaseModel):
    book_id: UUID | None = None
    event_id: UUID | None = None
    title: str = Field(min_length=1, max_length=255)
    description: str = Field(default="", max_length=3000)
    priority: Literal["low", "medium", "high"] = "medium"
    due_at: datetime | None = None
    remind_at: datetime | None = None


class TodoUpdateRequest(BaseModel):
    title: str | None = Field(default=None, min_length=1, max_length=255)
    description: str | None = Field(default=None, max_length=3000)
    status: Literal["pending", "in_progress", "done", "archived"] | None = None
    priority: Literal["low", "medium", "high"] | None = None
    due_at: datetime | None = None
    remind_at: datetime | None = None
    clear_due_at: bool = False
    clear_remind_at: bool = False
    sort_order: int | None = None


class TodoListResponse(BaseModel):
    items: list[TodoItem]
    total: int
    server_time: datetime


# -------------------- 管理员后台 --------------------

class AdminUserItem(BaseModel):
    id: UUID
    username: str
    display_name: str
    role: Literal["admin", "member"]
    is_active: bool
    timezone: str
    book_count: int = 0
    event_count: int = 0
    todo_count: int = 0
    created_at: datetime


class AdminUserCreateRequest(BaseModel):
    username: str = Field(min_length=2, max_length=64)
    display_name: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=6, max_length=128)
    role: Literal["admin", "member"] = "member"
    timezone: str = Field(default="Asia/Shanghai", max_length=64)


class AdminUserUpdateRequest(BaseModel):
    display_name: str | None = Field(default=None, min_length=1, max_length=64)
    role: Literal["admin", "member"] | None = None
    is_active: bool | None = None
    new_password: str | None = Field(default=None, min_length=6, max_length=128)


class InviteCodeItem(BaseModel):
    code: str
    max_uses: int
    used_count: int
    expires_at: datetime | None = None
    is_active: bool
    created_at: datetime


class InviteCodeCreateRequest(BaseModel):
    max_uses: int = Field(default=10, ge=1, le=1000)
    expires_days: int | None = Field(default=30, ge=1, le=3650)


class LlmProviderItem(BaseModel):
    id: UUID
    name: str
    protocol: str
    base_url: str
    api_key_masked: str
    model_name: str
    max_image_edge: int
    timeout_seconds: int
    system_prompt: str
    is_default: bool
    is_enabled: bool
    created_at: datetime
    updated_at: datetime


class LlmProviderOption(BaseModel):
    """供普通用户选择可用模型的精简信息（不含敏感配置）。"""
    id: UUID
    name: str
    model_name: str
    is_default: bool


class LlmProviderCreateRequest(BaseModel):
    name: str = Field(min_length=1, max_length=64)
    protocol: Literal["openai_compatible"] = "openai_compatible"
    base_url: str = Field(min_length=1, max_length=500)
    api_key: str = Field(default="", max_length=500)
    model_name: str = Field(min_length=1, max_length=128)
    max_image_edge: int = Field(default=1536, ge=512, le=4096)
    timeout_seconds: int = Field(default=60, ge=10, le=300)
    system_prompt: str = Field(default="", max_length=4000)
    is_default: bool = False
    is_enabled: bool = True


class LlmProviderUpdateRequest(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=64)
    base_url: str | None = Field(default=None, min_length=1, max_length=500)
    api_key: str | None = Field(default=None, max_length=500)
    model_name: str | None = Field(default=None, min_length=1, max_length=128)
    max_image_edge: int | None = Field(default=None, ge=512, le=4096)
    timeout_seconds: int | None = Field(default=None, ge=10, le=300)
    system_prompt: str | None = Field(default=None, max_length=4000)
    is_default: bool | None = None
    is_enabled: bool | None = None


class LlmTestResponse(BaseModel):
    ok: bool
    duration_ms: int
    message: str
    sample_output: str = ""


class SystemSettingsResponse(BaseModel):
    registration_mode: Literal["admin_only", "invite_only", "open"]
    max_images_per_event: int
    max_image_size_mb: int


class SystemSettingsUpdateRequest(BaseModel):
    registration_mode: Literal["admin_only", "invite_only", "open"] | None = None
    max_images_per_event: int | None = Field(default=None, ge=1, le=20)
    max_image_size_mb: int | None = Field(default=None, ge=1, le=50)


class AdminStatsResponse(BaseModel):
    user_count: int
    book_count: int
    event_count: int
    image_count: int
    storage_bytes: int
    todo_total: int
    todo_done: int
    ai_completed: int
    ai_failed: int
    ai_tokens_total: int
