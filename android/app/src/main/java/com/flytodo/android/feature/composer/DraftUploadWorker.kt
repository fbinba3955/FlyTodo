package com.flytodo.android.feature.composer

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.flytodo.android.FlyTodoApplication
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.DraftStateMachine
import com.flytodo.android.core.model.DraftStatus
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 离线草稿串行幂等上传 Worker（对齐设计文档 3.7 & 5.3 节）：
 * - NetworkType.CONNECTED + 指数退避（初始 30s）；
 * - enqueueUniqueWork 串行消费当前激活 profile 下的 QUEUED / FAILED_RETRYABLE 草稿；
 * - 携带固定 client_request_id 保证断网重发绝对不产生重复事件。
 */
class DraftUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FlyTodoApplication ?: return Result.success()
        val repo = app.container.repository
        val profile = app.container.preferencesStore.snapshotActiveProfile() ?: return Result.success()
        if (!profile.isLoggedIn) return Result.success()

        val drafts = repo.getUploadableDrafts(profile.profileId)
        if (drafts.isEmpty()) return Result.success()

        var needsRetry = false

        for (draft in drafts) {
            repo.updateDraftStatus(
                draftId = draft.draftId,
                status = DraftStatus.UPLOADING,
                retryCount = draft.retryCount,
                lastError = null,
            )

            try {
                val textPlain = "text/plain".toMediaTypeOrNull()
                val imageParts = draft.attachments
                    .filter { it.type == AttachmentType.IMAGE }
                    .sortedBy { it.sortOrder }
                    .mapNotNull { att ->
                        val f = File(att.localPath)
                        if (!f.exists()) null else {
                            val mime = att.mimeType.ifBlank { "image/jpeg" }.toMediaTypeOrNull()
                            MultipartBody.Part.createFormData(
                                "images",
                                att.fileName.ifBlank { f.name },
                                f.asRequestBody(mime),
                            )
                        }
                    }

                val audioParts = draft.attachments
                    .filter { it.type == AttachmentType.AUDIO }
                    .sortedBy { it.sortOrder }
                    .mapNotNull { att ->
                        val f = File(att.localPath)
                        if (!f.exists()) null else {
                            val mime = att.mimeType.ifBlank { "audio/mp4" }.toMediaTypeOrNull()
                            MultipartBody.Part.createFormData(
                                "audios",
                                att.fileName.ifBlank { f.name },
                                f.asRequestBody(mime),
                            )
                        }
                    }

                val created = app.container.api.createEvent(
                    bookId = draft.bookId?.takeIf { it.isNotBlank() }?.toRequestBody(textPlain),
                    title = draft.title.toRequestBody(textPlain),
                    note = draft.note.toRequestBody(textPlain),
                    saveMode = draft.saveMode.toRequestBody(textPlain),
                    entryType = draft.entryType.ifBlank { "event" }.toRequestBody(textPlain),
                    providerId = draft.providerId?.takeIf { it.isNotBlank() }?.toRequestBody(textPlain),
                    tagIds = draft.tagIds.joinToString(",").toRequestBody(textPlain),
                    newTags = draft.newTags.joinToString(",").toRequestBody(textPlain),
                    source = draft.source.toRequestBody(textPlain),
                    clientRequestId = draft.clientRequestId.toRequestBody(textPlain),
                    images = imageParts,
                    audios = audioParts,
                )

                // 上传成功：写入事件缓存，清理沙箱媒体与草稿记录
                repo.onDraftUploadedSuccess(profile.profileId, draft.draftId, created)
            } catch (e: HttpException) {
                val code = e.code()
                val nextStatus = DraftStateMachine.classifyHttpFailure(code)
                val errBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                val msg = repo.extractReadableError(e, errBody)
                repo.updateDraftStatus(
                    draftId = draft.draftId,
                    status = nextStatus,
                    retryCount = draft.retryCount + 1,
                    lastError = msg,
                )
                if (code == 401) {
                    // Token 失效，停止本次队列消费但保留所有草稿
                    return Result.success()
                }
                if (nextStatus == DraftStatus.FAILED_RETRYABLE) {
                    needsRetry = true
                }
            } catch (e: Exception) {
                repo.updateDraftStatus(
                    draftId = draft.draftId,
                    status = DraftStatus.FAILED_RETRYABLE,
                    retryCount = draft.retryCount + 1,
                    lastError = e.message ?: "网络连接中断，等待恢复后重试",
                )
                needsRetry = true
            }
        }

        return if (needsRetry) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "flytodo_draft_upload"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<DraftUploadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            )
        }
    }
}
