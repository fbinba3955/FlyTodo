package com.flytodo.android.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// -------------------- 系统与初始化 --------------------

@Serializable
data class SystemInfoResponse(
    @SerialName("app_name") val appName: String = "",
    val version: String = "",
    val initialized: Boolean = false,
    @SerialName("has_default_llm") val hasDefaultLlm: Boolean = false,
    @SerialName("registration_mode") val registrationMode: String = "invite_only",
    @SerialName("max_images_per_event") val maxImagesPerEvent: Int = 9,
    @SerialName("max_image_size_mb") val maxImageSizeMb: Int = 10,
)

@Serializable
data class LlmProviderOption(
    val id: String,
    val name: String,
    @SerialName("model_name") val modelName: String,
    @SerialName("is_default") val isDefault: Boolean = false,
)

// -------------------- 认证与会话 --------------------

@Serializable
data class UserProfile(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val role: String = "member",
    val timezone: String = "Asia/Shanghai",
    @SerialName("default_book_id") val defaultBookId: String,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    @SerialName("device_type") val deviceType: String = "android",
    @SerialName("device_name") val deviceName: String = "",
)

@Serializable
data class RegisterRequest(
    val username: String,
    @SerialName("display_name") val displayName: String,
    val password: String,
    @SerialName("invite_code") val inviteCode: String = "",
    val timezone: String = "Asia/Shanghai",
    @SerialName("device_type") val deviceType: String = "android",
    @SerialName("device_name") val deviceName: String = "",
)

@Serializable
data class AuthTokenResponse(
    val token: String,
    @SerialName("expires_at") val expiresAt: String,
    val user: UserProfile,
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("display_name") val displayName: String? = null,
    val timezone: String? = null,
    @SerialName("current_password") val currentPassword: String? = null,
    @SerialName("new_password") val newPassword: String? = null,
)

@Serializable
data class SessionItem(
    val id: String,
    @SerialName("device_type") val deviceType: String,
    @SerialName("device_name") val deviceName: String = "",
    @SerialName("is_current") val isCurrent: Boolean = false,
    @SerialName("last_used_at") val lastUsedAt: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("created_at") val createdAt: String,
)

// -------------------- 事件簿与标签 --------------------

@Serializable
data class TagItem(
    val id: String,
    @SerialName("book_id") val bookId: String,
    val name: String,
    val color: String = "#2563EB",
    @SerialName("is_ai_created") val isAiCreated: Boolean = false,
    @SerialName("event_count") val eventCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class TagCreateRequest(
    val name: String,
    val color: String = "#2563EB",
)

@Serializable
data class TagUpdateRequest(
    val name: String? = null,
    val color: String? = null,
)

@Serializable
data class EventBookItem(
    val id: String,
    val name: String,
    val description: String = "",
    @SerialName("cover_color") val coverColor: String = "#2563EB",
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_thumb_url") val coverThumbUrl: String? = null,
    @SerialName("is_default") val isDefault: Boolean = false,
    val visibility: String = "private",
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("event_count") val eventCount: Int = 0,
    @SerialName("note_count") val noteCount: Int = 0,
    @SerialName("pending_todo_count") val pendingTodoCount: Int = 0,
    @SerialName("tag_count") val tagCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class EventBookDetailResponse(
    val id: String,
    val name: String,
    val description: String = "",
    @SerialName("cover_color") val coverColor: String = "#2563EB",
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_thumb_url") val coverThumbUrl: String? = null,
    @SerialName("is_default") val isDefault: Boolean = false,
    val visibility: String = "private",
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("event_count") val eventCount: Int = 0,
    @SerialName("note_count") val noteCount: Int = 0,
    @SerialName("pending_todo_count") val pendingTodoCount: Int = 0,
    @SerialName("tag_count") val tagCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val tags: List<TagItem> = emptyList(),
)

@Serializable
data class EventBookCreateRequest(
    val name: String,
    val description: String = "",
    @SerialName("cover_color") val coverColor: String = "#2563EB",
)

@Serializable
data class EventBookUpdateRequest(
    val name: String? = null,
    val description: String? = null,
    @SerialName("cover_color") val coverColor: String? = null,
    @SerialName("sort_order") val sortOrder: Int? = null,
)

// -------------------- 事件、图片、音频与待办 --------------------

@Serializable
data class EventImageItem(
    val id: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("original_filename") val originalFilename: String = "",
    @SerialName("mime_type") val mimeType: String = "image/jpeg",
    @SerialName("file_size") val fileSize: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("thumb_url") val thumbUrl: String = "",
    @SerialName("original_url") val originalUrl: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class EventAudioItem(
    val id: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("original_filename") val originalFilename: String = "",
    @SerialName("mime_type") val mimeType: String = "audio/mp4",
    @SerialName("file_size") val fileSize: Long = 0L,
    @SerialName("duration_seconds") val durationSeconds: Double = 0.0,
    @SerialName("audio_url") val audioUrl: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class EventTagRef(
    val id: String,
    val name: String,
    val color: String = "#2563EB",
    val source: String = "user",
)

@Serializable
data class TodoItem(
    val id: String,
    @SerialName("book_id") val bookId: String,
    @SerialName("book_name") val bookName: String = "",
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("event_title") val eventTitle: String? = null,
    @SerialName("event_thumb_url") val eventThumbUrl: String? = null,
    @SerialName("assignee_id") val assigneeId: String? = null,
    val title: String,
    val description: String = "",
    val status: String = "pending",
    val priority: String = "medium",
    @SerialName("due_at") val dueAt: String? = null,
    @SerialName("remind_at") val remindAt: String? = null,
    @SerialName("is_ai_generated") val isAiGenerated: Boolean = false,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    val isDone: Boolean get() = status == "done"
}

@Serializable
data class EventItem(
    val id: String,
    @SerialName("book_id") val bookId: String,
    @SerialName("book_name") val bookName: String = "",
    @SerialName("entry_type") val entryType: String = "event",
    val source: String = "android_app",
    val title: String = "",
    val note: String = "",
    @SerialName("save_mode") val saveMode: String = "ai",
    @SerialName("ai_status") val aiStatus: String = "none",
    @SerialName("ai_brief") val aiBrief: String = "",
    @SerialName("ai_summary") val aiSummary: String = "",
    @SerialName("ai_error") val aiError: String = "",
    @SerialName("ai_provider_id") val aiProviderId: String? = null,
    @SerialName("ai_provider_name") val aiProviderName: String? = null,
    @SerialName("ai_tokens_used") val aiTokensUsed: Int = 0,
    @SerialName("ai_duration_ms") val aiDurationMs: Int = 0,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("converted_to_note_at") val convertedToNoteAt: String? = null,
    val images: List<EventImageItem> = emptyList(),
    val audios: List<EventAudioItem> = emptyList(),
    val tags: List<EventTagRef> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
) {
    val isNote: Boolean get() = entryType.equals("note", ignoreCase = true)
}

@Serializable
data class EventListResponse(
    val items: List<EventItem> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
)

@Serializable
data class EventUpdateRequest(
    val title: String? = null,
    val note: String? = null,
    @SerialName("ai_brief") val aiBrief: String? = null,
    @SerialName("ai_summary") val aiSummary: String? = null,
    @SerialName("book_id") val bookId: String? = null,
    @SerialName("tag_ids") val tagIds: List<String>? = null,
    @SerialName("new_tags") val newTags: List<String>? = null,
    @SerialName("is_archived") val isArchived: Boolean? = null,
    @SerialName("archive_todos") val archiveTodos: Boolean? = null,
)

@Serializable
data class EventAnalyzeRequest(
    @SerialName("provider_id") val providerId: String? = null,
    val strategy: String = "replace_uncompleted",
)

@Serializable
data class ReorderImagesRequest(
    @SerialName("image_ids") val imageIds: List<String>,
)

@Serializable
data class TodoCreateRequest(
    @SerialName("book_id") val bookId: String? = null,
    @SerialName("event_id") val eventId: String? = null,
    val title: String,
    val description: String = "",
    val priority: String = "medium",
    @SerialName("due_at") val dueAt: String? = null,
    @SerialName("remind_at") val remindAt: String? = null,
)

@Serializable
data class TodoUpdateRequest(
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val priority: String? = null,
    @SerialName("due_at") val dueAt: String? = null,
    @SerialName("remind_at") val remindAt: String? = null,
    @SerialName("clear_due_at") val clearDueAt: Boolean? = null,
    @SerialName("clear_remind_at") val clearRemindAt: Boolean? = null,
    @SerialName("sort_order") val sortOrder: Int? = null,
)

@Serializable
data class TodoListResponse(
    val items: List<TodoItem> = emptyList(),
    val total: Int = 0,
    @SerialName("server_time") val serverTime: String = "",
)

@Serializable
data class OkMessageResponse(
    val ok: Boolean = true,
    val message: String = "",
    @SerialName("deleted_id") val deletedId: String? = null,
    val strategy: String? = null,
)

@Serializable
data class ApiErrorResponse(
    val detail: String = "",
)
