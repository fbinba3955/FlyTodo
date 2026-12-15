package com.flytodo.android.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
data class ServerProfile(
    val profileId: String,
    val alias: String,
    val baseUrl: String,
    val allowInsecureHttp: Boolean = true,
    val userId: String? = null,
    val username: String? = null,
    val displayName: String? = null,
    val timezone: String = "Asia/Shanghai",
    val role: String = "member",
    val defaultBookId: String? = null,
    val lastActiveBookId: String? = null,
    val tokenRefKey: String,
    val serverCapabilities: SystemInfoResponse = SystemInfoResponse(),
    val lastConnectedAtMs: Long = System.currentTimeMillis(),
) {
    val isLoggedIn: Boolean
        get() = !userId.isNullOrBlank()
}

@Serializable
enum class DraftStatus {
    LOCAL_DRAFT,
    QUEUED,
    UPLOADING,
    FAILED_RETRYABLE,
    FAILED_FATAL,
    SYNCED,
}

@Serializable
enum class AttachmentType {
    IMAGE,
    AUDIO,
}

@Serializable
data class DraftAttachment(
    val id: String,
    val type: AttachmentType,
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val sortOrder: Int = 0,
)

data class DraftEvent(
    val draftId: String,
    val profileId: String,
    val clientRequestId: String,
    val bookId: String?,
    val title: String,
    val note: String,
    val saveMode: String,
    val entryType: String = "event",
    val providerId: String?,
    val tagIds: List<String>,
    val newTags: List<String>,
    val source: String,
    val attachments: List<DraftAttachment>,
    val status: DraftStatus,
    val retryCount: Int,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

enum class TodoViewFilter(val apiValue: String, val label: String) {
    ALL("all", "全部"),
    TODAY("today", "今日"),
    UPCOMING("upcoming", "即将到期"),
    OVERDUE("overdue", "已逾期"),
    COMPLETED("completed", "已完成"),
}

enum class ArchivedFilter(val apiValue: String, val label: String) {
    ACTIVE("active", "进行中"),
    ARCHIVED("archived", "已归档"),
}

enum class BookStreamSegment(val label: String) {
    ACTIVE("进行中"),
    ARCHIVED("已归档"),
    NOTES("笔记"),
}

enum class QuickCaptureAction(val key: String) {
    NOTE("note"),
    CAMERA("camera"),
    AUDIO("audio");

    companion object {
        fun fromKey(key: String?): QuickCaptureAction = when (key?.lowercase()) {
            "camera" -> CAMERA
            "audio" -> AUDIO
            else -> NOTE
        }
    }
}

data class ReminderSettings(
    val enabled: Boolean = true,
    val defaultLeadMinutes: Int = 15,
)

data class PlaybackState(
    val activeAudioId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
)

sealed class SseEvent {
    data object Connected : SseEvent()
    data class AiProcessing(
        val eventId: String,
        val bookId: String,
        val providerName: String?,
    ) : SseEvent()

    data class AiCompleted(
        val eventId: String,
        val bookId: String,
        val title: String,
        val todoCount: Int,
    ) : SseEvent()

    data class AiFailed(
        val eventId: String,
        val bookId: String,
        val aiError: String,
    ) : SseEvent()
}
