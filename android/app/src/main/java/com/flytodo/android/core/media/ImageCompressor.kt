package com.flytodo.android.core.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ImageCompressor {

    private const val MAX_EDGE_PX = 2560

    /**
     * 当图片超过大小上限或长边过大时，按原比例压缩并修正 EXIF 方向（不强制裁切）。
     */
    fun compressIfNeeded(file: File, maxSizeMb: Int): File {
        val maxBytes = maxSizeMb.toLong() * 1024L * 1024L
        if (!file.exists()) return file

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawWidth = bounds.outWidth
        val rawHeight = bounds.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return file

        val needsResize = maxOf(rawWidth, rawHeight) > MAX_EDGE_PX || file.length() > maxBytes
        if (!needsResize) return file

        var sampleSize = 1
        while (maxOf(rawWidth / sampleSize, rawHeight / sampleSize) > MAX_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return file
        val rotated = applyExifRotation(file, decoded)

        val outFile = if (file.extension.equals("jpg", ignoreCase = true) ||
            file.extension.equals("jpeg", ignoreCase = true)
        ) {
            file
        } else {
            File(file.parentFile, "${file.nameWithoutExtension}.jpg")
        }

        var quality = 88
        do {
            FileOutputStream(outFile).use { fos ->
                rotated.compress(Bitmap.CompressFormat.JPEG, quality, fos)
            }
            quality -= 10
        } while (outFile.length() > maxBytes && quality >= 50)

        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()
        if (outFile != file) file.delete()
        return outFile
    }

    private fun applyExifRotation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val angle = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (angle == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(angle) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    suspend fun saveBytesToGallery(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String = "image/jpeg",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FlyTodo")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法写入系统相册")
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("相册输出流打开失败")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        }
    }
}
