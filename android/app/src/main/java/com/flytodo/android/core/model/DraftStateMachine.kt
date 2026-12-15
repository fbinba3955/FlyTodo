package com.flytodo.android.core.model

/**
 * 离线草稿上传状态机（纯逻辑，支持严格单测覆盖）。
 *
 * 状态流转严格对齐《FlyTodo移动端功能与架构设计文档》3.7 节：
 * - LOCAL_DRAFT -> QUEUED (用户点击立即上传/重新提交)
 * - QUEUED -> UPLOADING (Worker 获取执行权)
 * - UPLOADING -> SYNCED (HTTP 201 或幂等命中)
 * - UPLOADING -> FAILED_RETRYABLE (断网 / 超时 / 5xx / 429)
 * - UPLOADING -> FAILED_FATAL (HTTP 400 / 403 / 413)
 * - FAILED_RETRYABLE -> QUEUED (网络恢复 / 退避到期 / 手动重试)
 * - FAILED_FATAL -> LOCAL_DRAFT (用户编辑修正后重发)
 */
object DraftStateMachine {

    fun canTransition(from: DraftStatus, to: DraftStatus): Boolean {
        if (from == to) return true
        return when (from) {
            DraftStatus.LOCAL_DRAFT -> to == DraftStatus.QUEUED
            DraftStatus.QUEUED -> to == DraftStatus.UPLOADING || to == DraftStatus.LOCAL_DRAFT
            DraftStatus.UPLOADING -> to in setOf(
                DraftStatus.SYNCED,
                DraftStatus.FAILED_RETRYABLE,
                DraftStatus.FAILED_FATAL,
                DraftStatus.QUEUED,
            )
            DraftStatus.FAILED_RETRYABLE -> to in setOf(
                DraftStatus.QUEUED,
                DraftStatus.UPLOADING,
                DraftStatus.LOCAL_DRAFT,
            )
            DraftStatus.FAILED_FATAL -> to in setOf(
                DraftStatus.LOCAL_DRAFT,
                DraftStatus.QUEUED,
            )
            DraftStatus.SYNCED -> false
        }
    }

    fun classifyHttpFailure(httpCode: Int?): DraftStatus {
        return when (httpCode) {
            null -> DraftStatus.FAILED_RETRYABLE // IO / DNS / Timeout
            in 500..599, 408, 429 -> DraftStatus.FAILED_RETRYABLE
            401 -> DraftStatus.FAILED_RETRYABLE // Token 过期暂停，重登后继续，不丢草稿
            400, 403, 404, 413, 422 -> DraftStatus.FAILED_FATAL
            else -> DraftStatus.FAILED_RETRYABLE
        }
    }

    fun computeNextBackoffSeconds(retryCount: Int, baseSeconds: Long = 30L, maxSeconds: Long = 900L): Long {
        val safeRetry = retryCount.coerceAtLeast(0).coerceAtMost(10)
        val multiplier = 1L shl safeRetry
        return (baseSeconds * multiplier).coerceAtMost(maxSeconds)
    }

    fun isUploadable(status: DraftStatus): Boolean {
        return status == DraftStatus.QUEUED || status == DraftStatus.FAILED_RETRYABLE
    }
}
