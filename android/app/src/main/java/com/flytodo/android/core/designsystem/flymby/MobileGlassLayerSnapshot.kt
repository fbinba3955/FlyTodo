package com.flytodo.android.core.designsystem.flymby

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resumeWithException

private class MobileGlassPendingCapture(
    val reader: ImageReader,
    val continuation: CancellableContinuation<Bitmap>,
)

/** 复用自 Flymby Android：API 26–30 离屏 Surface 采样工具。 */
internal class MobileGlassLayerSnapshot {
    private var imageThread: HandlerThread? = null
    private var imageHandler: Handler? = null
    private var reader: ImageReader? = null
    private var surface: Surface? = null
    private var readerSize = IntSize.Zero
    private val pending = AtomicReference<MobileGlassPendingCapture?>(null)
    private var capturing = false
    private var closed = false

    suspend fun capture(
        layer: GraphicsLayer,
        density: Density,
        direction: LayoutDirection,
        size: IntSize,
    ): Bitmap {
        checkMobileGlassSnapshotMainThread()
        check(!closed) { "玻璃截图会话已关闭" }
        check(!capturing) { "同一玻璃截图会话不能并发采样" }
        capturing = true
        var completed: Bitmap? = null
        var delivered = false
        try {
            currentCoroutineContext().ensureActive()
            check(!layer.isReleased) { "玻璃来源图层已释放" }
            require(size.width > 0 && size.height > 0) { "玻璃采样尺寸必须大于零" }
            val sourceSize = layer.size
            check(sourceSize.width > 0 && sourceSize.height > 0) { "玻璃来源图层尚未完成记录" }
            obtainReader(size)
            completed = captureSurface(layer, density, direction, size, sourceSize)
            currentCoroutineContext().ensureActive()
            val result = checkNotNull(completed)
            delivered = true
            return result
        } catch (error: Throwable) {
            releaseReader()
            throw error
        } finally {
            pending.set(null)
            capturing = false
            if (!delivered) completed?.recycle()
        }
    }

    fun close() {
        checkMobileGlassSnapshotMainThread()
        if (closed) return
        closed = true
        val waiting = pending.getAndSet(null)?.continuation
        try {
            releaseReader()
        } finally {
            imageThread?.quitSafely()
            imageThread = null
            imageHandler = null
            waiting?.cancel(CancellationException("玻璃截图会话已关闭"))
        }
    }

    private fun obtainImageHandler(): Handler {
        imageHandler?.let { return it }
        val thread = HandlerThread("MobileGlassLayerSnapshot").apply { start() }
        val handler = Handler(thread.looper)
        imageThread = thread
        imageHandler = handler
        return handler
    }

    private fun obtainReader(size: IntSize) {
        if (reader != null && readerSize == size) return
        releaseReader()
        val handler = obtainImageHandler()
        val created = ImageReader.newInstance(size.width, size.height, PixelFormat.RGBA_8888, 2)
        reader = created
        try {
            surface = created.surface
            readerSize = size
            created.setOnImageAvailableListener({ available ->
                val active = pending.get()
                if (active != null && active.reader === available) {
                    completeMobileGlassSnapshot(available, active, pending)
                } else {
                    runCatching { available.acquireLatestImage()?.close() }
                }
            }, handler)
        } catch (error: Throwable) {
            releaseReader()
            throw error
        }
    }

    private suspend fun captureSurface(
        layer: GraphicsLayer,
        density: Density,
        direction: LayoutDirection,
        size: IntSize,
        sourceSize: IntSize,
    ): Bitmap {
        val activeReader = checkNotNull(reader)
        val target = checkNotNull(surface)
        return suspendCancellableCoroutine { continuation ->
            val capture = MobileGlassPendingCapture(activeReader, continuation)
            pending.set(capture)
            continuation.invokeOnCancellation { pending.compareAndSet(capture, null) }
            if (!continuation.isActive) {
                pending.compareAndSet(capture, null)
                return@suspendCancellableCoroutine
            }
            try {
                val canvas = target.lockHardwareCanvas()
                try {
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    continuation.context.ensureActive()
                    CanvasDrawScope().draw(density, direction, ComposeCanvas(canvas), size.toSize()) {
                        scale(
                            scaleX = size.width.toFloat() / sourceSize.width,
                            scaleY = size.height.toFloat() / sourceSize.height,
                            pivot = Offset.Zero,
                        ) {
                            drawLayer(layer)
                        }
                    }
                } finally {
                    target.unlockCanvasAndPost(canvas)
                }
            } catch (error: Throwable) {
                pending.compareAndSet(capture, null)
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun releaseReader() {
        val previous = reader ?: return
        reader = null
        surface = null
        readerSize = IntSize.Zero
        pending.set(null)
        val posted = imageHandler?.post {
            runCatching { previous.setOnImageAvailableListener(null, null) }
            runCatching { previous.close() }
        } == true
        if (!posted) {
            runCatching { previous.setOnImageAvailableListener(null, null) }
            runCatching { previous.close() }
        }
    }
}

private fun checkMobileGlassSnapshotMainThread() {
    check(Looper.myLooper() == Looper.getMainLooper()) { "玻璃截图必须在主线程顺序调用" }
}

private fun completeMobileGlassSnapshot(
    reader: ImageReader,
    capture: MobileGlassPendingCapture,
    pending: AtomicReference<MobileGlassPendingCapture?>,
) {
    val continuation = capture.continuation
    var unclaimed: Bitmap? = null
    try {
        val image = reader.acquireLatestImage() ?: return
        pending.compareAndSet(capture, null)
        try {
            if (!continuation.isActive) return
            unclaimed = copyMobileGlassRgbaImage(image, continuation.context)
        } finally {
            image.close()
        }
        val result = checkNotNull(unclaimed)
        continuation.resume(result) { _, undelivered, _ -> undelivered.recycle() }
        unclaimed = null
    } catch (error: Throwable) {
        pending.compareAndSet(capture, null)
        unclaimed?.recycle()
        if (continuation.isActive) continuation.resumeWithException(error)
    }
}

private fun copyMobileGlassRgbaImage(image: Image, cancellation: CoroutineContext): Bitmap {
    cancellation.ensureActive()
    check(image.format == PixelFormat.RGBA_8888 && image.planes.size == 1) { "玻璃采样没有返回 RGBA 图像" }
    val plane = image.planes[0]
    val width = image.width
    val height = image.height
    val pixelStride = plane.pixelStride
    val rowStride = plane.rowStride
    check(pixelStride >= 4 && rowStride > 0) { "玻璃采样的像素步长无效" }

    val input = plane.buffer.duplicate()
    val inputStart = input.position()
    val requiredEnd = inputStart.toLong() + (height - 1L) * rowStride + (width - 1L) * pixelStride + 4L
    check(requiredEnd <= input.limit().toLong()) { "玻璃采样的像素缓冲不完整" }

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    var completed = false
    try {
        bitmap.setPremultiplied(true)
        bitmap.density = Bitmap.DENSITY_NONE
        val packed = ByteArray(bitmap.byteCount)
        val outputRowStride = bitmap.rowBytes
        for (row in 0 until height) {
            cancellation.ensureActive()
            val rowStart = inputStart + row * rowStride
            val outputStart = row * outputRowStride
            if (pixelStride == 4) {
                input.position(rowStart)
                input.get(packed, outputStart, width * 4)
            } else {
                for (column in 0 until width) {
                    val inputOffset = rowStart + column * pixelStride
                    val outputOffset = outputStart + column * 4
                    packed[outputOffset] = input.get(inputOffset)
                    packed[outputOffset + 1] = input.get(inputOffset + 1)
                    packed[outputOffset + 2] = input.get(inputOffset + 2)
                    packed[outputOffset + 3] = input.get(inputOffset + 3)
                }
            }
        }
        cancellation.ensureActive()
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(packed))
        cancellation.ensureActive()
        completed = true
        return bitmap
    } finally {
        if (!completed) bitmap.recycle()
    }
}
