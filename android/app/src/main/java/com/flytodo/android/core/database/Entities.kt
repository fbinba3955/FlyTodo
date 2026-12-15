package com.flytodo.android.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_books",
    primaryKeys = ["profile_id", "book_id"],
    indices = [Index("profile_id")],
)
data class CachedBookEntity(
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
    tableName = "cached_events",
    primaryKeys = ["profile_id", "event_id"],
    indices = [Index("profile_id"), Index("book_id"), Index("entry_type")],
)
data class CachedEventEntity(
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "event_id") val eventId: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "entry_type") val entryType: String = "event",
    @ColumnInfo(name = "is_archived") val isArchived: Boolean,
    @ColumnInfo(name = "ai_status") val aiStatus: String,
    @ColumnInfo(name = "created_at_iso") val createdAtIso: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
    tableName = "cached_todos",
    primaryKeys = ["profile_id", "todo_id"],
    indices = [Index("profile_id"), Index("book_id"), Index("event_id")],
)
data class CachedTodoEntity(
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "todo_id") val todoId: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "event_id") val eventId: String?,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "due_at_iso") val dueAtIso: String?,
    @ColumnInfo(name = "remind_at_iso") val remindAtIso: String?,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
    tableName = "draft_events",
    indices = [
        Index("profile_id"),
        Index(value = ["client_request_id"], unique = true),
    ],
)
data class DraftEventEntity(
    @PrimaryKey
    @ColumnInfo(name = "draft_id") val draftId: String,
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "client_request_id") val clientRequestId: String,
    @ColumnInfo(name = "book_id") val bookId: String?,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "note") val note: String,
    @ColumnInfo(name = "save_mode") val saveMode: String,
    @ColumnInfo(name = "entry_type") val entryType: String = "event",
    @ColumnInfo(name = "provider_id") val providerId: String?,
    @ColumnInfo(name = "tag_ids_json") val tagIdsJson: String,
    @ColumnInfo(name = "new_tags_json") val newTagsJson: String,
    @ColumnInfo(name = "source") val source: String,
    @ColumnInfo(name = "attachments_json") val attachmentsJson: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "retry_count") val retryCount: Int,
    @ColumnInfo(name = "last_error") val lastError: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "scheduled_reminders",
    indices = [Index("profile_id")],
)
data class ScheduledReminderEntity(
    @PrimaryKey
    @ColumnInfo(name = "todo_id") val todoId: String,
    @ColumnInfo(name = "profile_id") val profileId: String,
    @ColumnInfo(name = "request_code") val requestCode: Int,
    @ColumnInfo(name = "trigger_at_ms") val triggerAtMs: Long,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "event_id") val eventId: String?,
    @ColumnInfo(name = "event_title") val eventTitle: String?,
)
