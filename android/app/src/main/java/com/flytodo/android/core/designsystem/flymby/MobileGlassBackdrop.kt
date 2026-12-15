package com.flytodo.android.core.designsystem.flymby

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** 复用自 Flymby Android：背景绘制唯一输入。 */
data class MobileGlassBackdropParams(
    val source: MobileGlassBlurSource,
    val sourceOrigin: () -> Offset,
    val radius: Dp,
    val shape: Shape = RectangleShape,
    val tint: Color = Color.Transparent,
    val session: MobileGlassBackdropSession? = null,
    val animationProgress: () -> Float = { 1f },
)

/** 复用自 Flymby Android：仅绘制玻璃背景；坐标换算、透明度及模糊均不作用于前景文字。 */
@Composable
fun mobileGlassBackdropModifier(params: MobileGlassBackdropParams): Modifier {
    val radius = with(LocalDensity.current) { params.radius.toPx() }
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val session = params.session ?: rememberMobileGlassBackdropSession(
        MobileGlassBackdropSessionParams(params.source, listOf(params.radius)),
    )
    val target = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val blurredLayer = if (modern) rememberGraphicsLayer() else null
    val compositeLayer = if (!modern) rememberGraphicsLayer() else null
    val effect = remember(radius, modern) { if (modern) BlurEffect(radius, radius, TileMode.Clamp) else null }
    return Modifier.onGloballyPositioned { target.value = it }.drawWithCache {
        val outline = Path().apply { addOutline(params.shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val sourceToTarget = Matrix()
        val cropRect = IntArray(4)
        onDrawWithContent {
            val progress = params.animationProgress()
            val origin = params.sourceOrigin()
            val sourceCoordinates = params.source.coordinates
            val targetCoordinates = target.value
            val active = params.source.currentFrame()
            val coordinatesReady = progress.isFinite() && origin.x.isFinite() && origin.y.isFinite() &&
                sourceCoordinates != null && targetCoordinates != null &&
                mobileGlassSourceToTarget(sourceCoordinates, targetCoordinates, sourceToTarget)
            if (coordinatesReady && active != null && params.source.isCurrent(active)) {
                clipPath(outline) {
                    if (modern) {
                        val layer = checkNotNull(blurredLayer)
                        computeMobileGlassCropRect(sourceToTarget, size.width, size.height, active.size, radius, cropRect)
                        val cropLeft = cropRect[0]
                        val cropTop = cropRect[1]
                        val cropWidth = cropRect[2]
                        val cropHeight = cropRect[3]
                        if (cropWidth > 0 && cropHeight > 0) {
                            layer.renderEffect = effect
                            layer.record(size = IntSize(cropWidth, cropHeight)) {
                                if (cropLeft != 0 || cropTop != 0) {
                                    translate(left = -cropLeft.toFloat(), top = -cropTop.toFloat()) {
                                        drawLayer(params.source.layer)
                                    }
                                } else {
                                    drawLayer(params.source.layer)
                                }
                            }
                            withTransform({
                                transform(sourceToTarget)
                                if (cropLeft != 0 || cropTop != 0) {
                                    translate(left = cropLeft.toFloat(), top = cropTop.toFloat())
                                }
                            }) {
                                drawLayer(layer)
                            }
                        }
                        if (params.tint != Color.Transparent) drawRect(params.tint)
                    } else {
                        val layer = checkNotNull(compositeLayer)
                        val batch = session.frame.value
                        val image = batch?.images?.get(radius)
                        if (batch != null && image != null && params.source.isCurrent(batch.sourceFrame)) {
                            layer.alpha = session.appearance.value
                            layer.record {
                                withTransform({ transform(sourceToTarget) }) { drawImage(image, dstSize = batch.sourceFrame.size) }
                                if (params.tint != Color.Transparent) drawRect(params.tint)
                            }
                            drawLayer(layer)
                        }
                    }
                }
            }
            drawContent()
        }
    }
}

private fun computeMobileGlassCropRect(
    sourceToTarget: Matrix,
    targetWidth: Float,
    targetHeight: Float,
    sourceSize: IntSize,
    blurRadiusPx: Float,
    outRect: IntArray,
) {
    val sourceWidth = sourceSize.width
    val sourceHeight = sourceSize.height
    val m00 = sourceToTarget[0, 0]
    val m01 = sourceToTarget[0, 1]
    val m10 = sourceToTarget[1, 0]
    val m11 = sourceToTarget[1, 1]
    val m30 = sourceToTarget[3, 0]
    val m31 = sourceToTarget[3, 1]
    val det = m00 * m11 - m01 * m10
    if (!det.isFinite() || abs(det) < 1e-6f || !targetWidth.isFinite() || !targetHeight.isFinite()) {
        outRect[0] = 0
        outRect[1] = 0
        outRect[2] = sourceWidth
        outRect[3] = sourceHeight
        return
    }
    val invDet = 1f / det
    val dx0 = -m30
    val dy0 = -m31
    val sx0 = (m11 * dx0 - m10 * dy0) * invDet
    val sy0 = (-m01 * dx0 + m00 * dy0) * invDet

    val dx1 = targetWidth - m30
    val sx1 = (m11 * dx1 - m10 * dy0) * invDet
    val sy1 = (-m01 * dx1 + m00 * dy0) * invDet

    val dy2 = targetHeight - m31
    val sx2 = (m11 * dx0 - m10 * dy2) * invDet
    val sy2 = (-m01 * dx0 + m00 * dy2) * invDet

    val sx3 = (m11 * dx1 - m10 * dy2) * invDet
    val sy3 = (-m01 * dx1 + m00 * dy2) * invDet

    val minSx = minOf(sx0, sx1, sx2, sx3)
    val maxSx = maxOf(sx0, sx1, sx2, sx3)
    val minSy = minOf(sy0, sy1, sy2, sy3)
    val maxSy = maxOf(sy0, sy1, sy2, sy3)
    if (!minSx.isFinite() || !maxSx.isFinite() || !minSy.isFinite() || !maxSy.isFinite()) {
        outRect[0] = 0
        outRect[1] = 0
        outRect[2] = sourceWidth
        outRect[3] = sourceHeight
        return
    }
    val pad = if (blurRadiusPx.isFinite() && blurRadiusPx > 0f) ceil(blurRadiusPx * 3f) else 0f
    val left = floor((minSx - pad).coerceIn(0f, sourceWidth.toFloat())).toInt()
    val top = floor((minSy - pad).coerceIn(0f, sourceHeight.toFloat())).toInt()
    val right = ceil((maxSx + pad).coerceIn(left.toFloat(), sourceWidth.toFloat())).toInt()
    val bottom = ceil((maxSy + pad).coerceIn(top.toFloat(), sourceHeight.toFloat())).toInt()
    outRect[0] = left
    outRect[1] = top
    outRect[2] = right - left
    outRect[3] = bottom - top
}
