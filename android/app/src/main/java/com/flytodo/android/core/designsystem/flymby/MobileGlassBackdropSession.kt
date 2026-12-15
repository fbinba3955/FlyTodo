package com.flytodo.android.core.designsystem.flymby

import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 复用自 Flymby Android：旧系统后台低分辨率玻璃模糊会话。 */
data class MobileGlassBackdropSessionParams(val source: MobileGlassBlurSource, val radii: List<Dp>)

class MobileGlassBackdropSession internal constructor() {
    internal val frame = mutableStateOf<MobileGlassFrameBatch?>(null)
    internal val appearance = Animatable(0f)
}

internal data class MobileGlassFrameBatch(
    val sourceFrame: MobileGlassSourceFrame,
    val images: Map<Float, ImageBitmap>,
)

private class MobileGlassPendingFrame(val pixels: IntArray) {
    val images = linkedMapOf<Float, Bitmap>()
    fun recycle() {
        images.values.forEach { it.recycle() }
        images.clear()
    }
}

@Composable
fun rememberMobileGlassBackdropSession(params: MobileGlassBackdropSessionParams): MobileGlassBackdropSession {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val radii = params.radii.map { with(density) { it.toPx() } }.distinct()
    val session = remember(params.source, radii, density, direction) { MobileGlassBackdropSession() }
    LaunchedEffect(session) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return@LaunchedEffect
        var previousPixels: IntArray? = null
        var previousFrame: MobileGlassSourceFrame? = null
        var lastSampled: MobileGlassSourceFrame? = null
        var lastStarted = 0L
        val snapshot = MobileGlassLayerSnapshot()
        try {
            params.source.frames.collect { requested ->
                if (requested == null) {
                    session.frame.value = null
                    session.appearance.snapTo(0f)
                    previousPixels = null
                    previousFrame = null
                    lastSampled = null
                    return@collect
                }
                val remaining = 80L - (SystemClock.uptimeMillis() - lastStarted)
                if (remaining > 0L) delay(remaining)
                withFrameNanos { }
                val sourceFrame = params.source.frames.value ?: return@collect
                if (sourceFrame == lastSampled || !params.source.isCurrent(sourceFrame)) return@collect
                lastStarted = SystemClock.uptimeMillis()
                val sourceSize = sourceFrame.size
                val sampleScale = min(0.25f, 480f / max(sourceSize.width, sourceSize.height))
                val sampleSize = IntSize(
                    max(1, (sourceSize.width * sampleScale).roundToInt()),
                    max(1, (sourceSize.height * sampleScale).roundToInt()),
                )
                var captured: Bitmap? = null
                var pending: MobileGlassPendingFrame? = null
                var published = false
                try {
                    val input = snapshotMobileGlassWithRetry(snapshot, params.source, sourceFrame, density, direction, sampleSize) ?: return@collect
                    captured = input
                    lastSampled = sourceFrame
                    val oldPixels = previousPixels
                    val oldFrame = previousFrame
                    withContext(Dispatchers.Default) {
                        val pixels = IntArray(input.width * input.height)
                        input.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
                        val sameGeometry = oldFrame != null && oldFrame.session == sourceFrame.session &&
                            oldFrame.geometry == sourceFrame.geometry && oldFrame.size == sourceSize
                        val unchanged = sameGeometry && oldPixels != null && oldPixels.contentEquals(pixels)
                        val work = MobileGlassPendingFrame(pixels)
                        pending = work
                        if (!unchanged) {
                            for (radius in radii) work.images[radius] = blurMobileGlassBitmap(input, radius * sampleScale)
                        }
                    }
                    val completed = checkNotNull(pending)
                    if (params.source.isCurrent(sourceFrame)) {
                        previousPixels = completed.pixels
                        previousFrame = sourceFrame
                        if (completed.images.isNotEmpty()) {
                            val hadFrame = session.frame.value?.let { params.source.isCurrent(it.sourceFrame) } == true
                            if (!hadFrame) session.appearance.snapTo(0f)
                            session.frame.value = MobileGlassFrameBatch(sourceFrame, completed.images.mapValues { it.value.asImageBitmap() })
                            published = true
                            if (!hadFrame) launch { session.appearance.animateTo(1f, tween(100)) }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: IllegalStateException) {
                } catch (_: IllegalArgumentException) {
                } finally {
                    captured?.recycle()
                    if (!published) pending?.recycle()
                }
            }
        } finally {
            snapshot.close()
        }
    }
    DisposableEffect(session) {
        onDispose { session.frame.value = null }
    }
    return session
}

private suspend fun snapshotMobileGlassWithRetry(
    snapshot: MobileGlassLayerSnapshot,
    source: MobileGlassBlurSource,
    frame: MobileGlassSourceFrame,
    density: Density,
    direction: LayoutDirection,
    size: IntSize,
): Bitmap? {
    for (attempt in 0..1) {
        if (!source.isCurrent(frame)) return null
        try {
            return snapshot.capture(source.layer, density, direction, size)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: RuntimeException) {
            if (error !is IllegalStateException && error !is IllegalArgumentException &&
                error !is Surface.OutOfResourcesException
            ) throw error
            if (attempt == 1) return null
            delay(80)
        }
    }
    return null
}
