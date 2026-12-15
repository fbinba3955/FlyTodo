package com.flytodo.android.core.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.DraftAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 沙箱文件管理器：将外部 content:// URI 立即拷贝至 files/drafts/{draftId}/，
 * 彻底规避分享 Activity 关闭后 Worker 读取外部 URI 触发 SecurityException。
 */
class SandboxFileManager(private val context: Context) {

    private val draftsRoot: File
        get() = File(context.filesDir, "drafts").apply { mkdirs() }

    private val cameraCacheDir: File
        get() = File(context.cacheDir, "camera").apply { mkdirs() }

    fun draftDir(draftId: String): File = File(draftsRoot, draftId).apply { mkdirs() }

    fun createCameraCaptureFileAndUri(): Pair<File, Uri> {
        val file = File(cameraCacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return file to uri
    }

    suspend fun copyUriToDraftSandbox(
        uri: Uri,
        draftId: String,
        type: AttachmentType,
        sortOrder: Int,
        maxSizeMb: Int = if (type == AttachmentType.IMAGE) 10 else 30,
    ): Result<DraftAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)
                ?: if (type == AttachmentType.IMAGE) "image/jpeg" else "audio/mp4"
            val originalName = queryDisplayName(uri) ?: buildDefaultFileName(type, detectedMime)
            val safeName = "${UUID.randomUUID().toString().take(8)}_${sanitizeFileName(originalName)}"
            val targetFile = File(draftDir(draftId), safeName)

            resolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("无法读取所选文件")

            val finalFile = if (type == AttachmentType.IMAGE) {
                ImageCompressor.compressIfNeeded(targetFile, maxSizeMb)
            } else {
                targetFile
            }

            val maxBytes = maxSizeMb.toLong() * 1024L * 1024L
            if (finalFile.length() > maxBytes) {
                finalFile.delete()
                error("文件超过上限 ${maxSizeMb}MB")
            }

            DraftAttachment(
                id = UUID.randomUUID().toString(),
                type = type,
                localPath = finalFile.absolutePath,
                fileName = originalName,
                mimeType = detectedMime,
                fileSizeBytes = finalFile.length(),
                sortOrder = sortOrder,
            )
        }
    }

    suspend fun copyLocalFileToDraftSandbox(
        sourceFile: File,
        draftId: String,
        type: AttachmentType,
        mimeType: String,
        sortOrder: Int,
        durationMs: Long = 0L,
        maxSizeMb: Int = if (type == AttachmentType.IMAGE) 10 else 30,
    ): Result<DraftAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = draftDir(draftId)
            val targetFile = if (sourceFile.parentFile == dir) {
                sourceFile
            } else {
                val dest = File(dir, "${UUID.randomUUID().toString().take(8)}_${sanitizeFileName(sourceFile.name)}")
                sourceFile.copyTo(dest, overwrite = true)
                dest
            }
            val finalFile = if (type == AttachmentType.IMAGE) {
                ImageCompressor.compressIfNeeded(targetFile, maxSizeMb)
            } else {
                targetFile
            }
            DraftAttachment(
                id = UUID.randomUUID().toString(),
                type = type,
                localPath = finalFile.absolutePath,
                fileName = sourceFile.name,
                mimeType = mimeType,
                fileSizeBytes = finalFile.length(),
                durationMs = durationMs,
                sortOrder = sortOrder,
            )
        }
    }

    fun deleteDraftDir(draftId: String) {
        val dir = File(draftsRoot, draftId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    /**
     * 启动时巡检：清理数据库中已无记录且超过 24 小时的孤儿草稿目录。
     */
    suspend fun cleanupOrphanDirs(activeDraftIds: Set<String>) = withContext(Dispatchers.IO) {
        val cutoffMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        draftsRoot.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name !in activeDraftIds && child.lastModified() < cutoffMs) {
                child.deleteRecursively()
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun buildDefaultFileName(type: AttachmentType, mimeType: String): String {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: if (type == AttachmentType.IMAGE) "jpg" else "m4a"
        val prefix = if (type == AttachmentType.IMAGE) "photo" else "audio"
        return "${prefix}_${System.currentTimeMillis()}.$ext"
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_").take(80).ifBlank { "file.bin" }
    }
}
