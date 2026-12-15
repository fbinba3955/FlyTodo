package com.flytodo.android.core.designsystem.flymby

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** 复用自 Flymby Android：与鸿蒙 IMMERSIVE_GRADIENT_BLUR 对齐的顶栏三阶渐进模糊背景。 */
val MOBILE_TITLE_BAR_BLUR_END_OFFSET: Dp = 48.dp
val MOBILE_TITLE_BAR_BLUR_RADIUS: Dp = 20.dp

@Stable
class MobileTitleBarBlurState internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var sourceCoordinates: LayoutCoordinates? = null
    internal var recordedSize: IntSize = IntSize.Zero
    internal var hasRecorded: Boolean = false
}

@Composable
fun rememberMobileTitleBarBlurState(): MobileTitleBarBlurState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MobileTitleBarBlurState(layer) }
}

@Composable
fun rememberMobileTitleBarScrollFraction(
    listState: LazyListState,
    endOffset: Dp = MOBILE_TITLE_BAR_BLUR_END_OFFSET,
): () -> Float {
    val endPx = with(LocalDensity.current) { endOffset.toPx().coerceAtLeast(1f) }
    return remember(listState, endPx) {
        {
            val index = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            if (index > 0) 1f else (offset.toFloat() / endPx).coerceIn(0f, 1f)
        }
    }
}

@Composable
fun rememberMobileTitleBarScrollFraction(
    gridState: LazyGridState,
    endOffset: Dp = MOBILE_TITLE_BAR_BLUR_END_OFFSET,
): () -> Float {
    val endPx = with(LocalDensity.current) { endOffset.toPx().coerceAtLeast(1f) }
    return remember(gridState, endPx) {
        {
            val index = gridState.firstVisibleItemIndex
            val offset = gridState.firstVisibleItemScrollOffset
            if (index > 0) 1f else (offset.toFloat() / endPx).coerceIn(0f, 1f)
        }
    }
}

@Composable
fun rememberMobileTitleBarScrollFraction(
    scrollState: ScrollState,
    endOffset: Dp = MOBILE_TITLE_BAR_BLUR_END_OFFSET,
): () -> Float {
    val endPx = with(LocalDensity.current) { endOffset.toPx().coerceAtLeast(1f) }
    return remember(scrollState, endPx) {
        { (scrollState.value.toFloat() / endPx).coerceIn(0f, 1f) }
    }
}

fun Modifier.mobileTitleBarBlurSource(
    state: MobileTitleBarBlurState,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    return this
        .onGloballyPositioned { coordinates ->
            state.sourceCoordinates = coordinates
        }
        .drawWithContent {
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()
            if (width > 0 && height > 0 && !state.layer.isReleased) {
                state.layer.record(size = IntSize(width, height)) {
                    this@drawWithContent.drawContent()
                }
                state.recordedSize = IntSize(width, height)
                state.hasRecorded = true
                drawLayer(state.layer)
            } else {
                drawContent()
            }
        }
}

fun Modifier.mobileTitleBarBlurBackdrop(
    state: MobileTitleBarBlurState?,
    blurFraction: () -> Float,
    blurRadius: Dp = MOBILE_TITLE_BAR_BLUR_RADIUS,
    tintColor: Color = Color.Unspecified,
    featherBottom: Boolean = true,
): Modifier = composed {
    val backgroundColor = MaterialTheme.colorScheme.background
    val isDark = backgroundColor.luminance() < 0.4f
    val resolvedTint = when {
        tintColor != Color.Unspecified -> tintColor
        isDark -> backgroundColor.copy(alpha = 0.60f)
        else -> backgroundColor.copy(alpha = 0.78f)
    }
    val fallbackBase = if (tintColor != Color.Unspecified) tintColor.copy(alpha = 1f) else backgroundColor
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && state != null
    val radiusPx = with(LocalDensity.current) { blurRadius.toPx().coerceAtLeast(1f) }
    val extraBottomFeatherPx = with(LocalDensity.current) { if (featherBottom) 24.dp.toPx() else 0f }
    val strongBlurLayer = if (modern) rememberGraphicsLayer() else null
    val mediumBlurLayer = if (modern) rememberGraphicsLayer() else null
    val lightBlurLayer = if (modern) rememberGraphicsLayer() else null
    val compositeLayer = if (modern) rememberGraphicsLayer() else null
    val strongBlurEffect = remember(radiusPx, modern) {
        if (modern) BlurEffect(radiusPx, radiusPx, TileMode.Clamp) else null
    }
    val mediumBlurEffect = remember(radiusPx, modern) {
        val mediumRadiusPx = (radiusPx * 0.45f).coerceAtLeast(1f)
        if (modern) BlurEffect(mediumRadiusPx, mediumRadiusPx, TileMode.Clamp) else null
    }
    val lightBlurEffect = remember(radiusPx, modern) {
        val lightRadiusPx = (radiusPx * 0.15f).coerceAtLeast(1f)
        if (modern) BlurEffect(lightRadiusPx, lightRadiusPx, TileMode.Clamp) else null
    }
    val targetCoordinatesState = remember { mutableStateOf<LayoutCoordinates?>(null) }

    this
        .onGloballyPositioned { coordinates -> targetCoordinatesState.value = coordinates }
        .drawWithContent {
            val fraction = blurFraction().coerceIn(0f, 1f)
            if (fraction > 0.002f && size.width > 0f && size.height > 0f) {
                val drawHeight = size.height + extraBottomFeatherPx
                var drewBlur = false
                if (modern && state != null &&
                    strongBlurLayer != null && mediumBlurLayer != null && lightBlurLayer != null && compositeLayer != null &&
                    state.hasRecorded && !state.layer.isReleased &&
                    !strongBlurLayer.isReleased && !mediumBlurLayer.isReleased &&
                    !lightBlurLayer.isReleased && !compositeLayer.isReleased
                ) {
                    val sourceCoords = state.sourceCoordinates
                    val targetCoords = targetCoordinatesState.value
                    val sourceSize = state.recordedSize
                    if (sourceCoords != null && sourceCoords.isAttached &&
                        targetCoords != null && targetCoords.isAttached &&
                        sourceSize.width > 0 && sourceSize.height > 0
                    ) {
                        val targetInSource = sourceCoords.localPositionOf(targetCoords, Offset.Zero)
                        if (targetInSource.x.isFinite() && targetInSource.y.isFinite()) {
                            val pad = ceil(radiusPx * 3f).toInt()
                            val cropLeft = (floor(targetInSource.x).toInt() - pad).coerceIn(0, sourceSize.width)
                            val cropTop = (floor(targetInSource.y).toInt() - pad).coerceIn(0, sourceSize.height)
                            val cropRight = (ceil(targetInSource.x + size.width).toInt() + pad).coerceIn(cropLeft, sourceSize.width)
                            val cropBottom = (ceil(targetInSource.y + drawHeight).toInt() + pad).coerceIn(cropTop, sourceSize.height)
                            val cropWidth = cropRight - cropLeft
                            val cropHeight = cropBottom - cropTop
                            val targetW = size.width.roundToInt()
                            val targetH = drawHeight.roundToInt()
                            if (cropWidth > 0 && cropHeight > 0 && targetW > 0 && targetH > 0) {
                                val cropSize = IntSize(cropWidth, cropHeight)
                                strongBlurLayer.renderEffect = strongBlurEffect
                                mediumBlurLayer.renderEffect = mediumBlurEffect
                                lightBlurLayer.renderEffect = lightBlurEffect
                                mediumBlurLayer.blendMode = BlendMode.DstOver
                                lightBlurLayer.blendMode = BlendMode.DstOver
                                recordTitleBarCrop(strongBlurLayer, state.layer, cropSize, cropLeft, cropTop)
                                recordTitleBarCrop(mediumBlurLayer, state.layer, cropSize, cropLeft, cropTop)
                                recordTitleBarCrop(lightBlurLayer, state.layer, cropSize, cropLeft, cropTop)
                                compositeLayer.compositingStrategy = CompositingStrategy.Offscreen
                                compositeLayer.alpha = fraction
                                compositeLayer.record(size = IntSize(targetW, targetH)) {
                                    val sampleLeft = cropLeft.toFloat() - targetInSource.x
                                    val sampleTop = cropTop.toFloat() - targetInSource.y
                                    translate(left = sampleLeft, top = sampleTop) { drawLayer(strongBlurLayer) }
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.00f to Color.Black,
                                            0.22f to Color.Black.copy(alpha = 0.90f),
                                            0.46f to Color.Black.copy(alpha = 0.34f),
                                            0.64f to Color.Transparent,
                                            startY = 0f,
                                            endY = drawHeight,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                    translate(left = sampleLeft, top = sampleTop) { drawLayer(mediumBlurLayer) }
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.00f to Color.Black,
                                            0.48f to Color.Black.copy(alpha = 0.94f),
                                            0.68f to Color.Black.copy(alpha = 0.44f),
                                            0.84f to Color.Transparent,
                                            startY = 0f,
                                            endY = drawHeight,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                    translate(left = sampleLeft, top = sampleTop) { drawLayer(lightBlurLayer) }
                                    if (resolvedTint.alpha > 0f) {
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0.00f to resolvedTint,
                                                0.52f to resolvedTint.copy(alpha = resolvedTint.alpha * 0.72f),
                                                0.78f to resolvedTint.copy(alpha = resolvedTint.alpha * 0.25f),
                                                1.00f to Color.Transparent,
                                                startY = 0f,
                                                endY = drawHeight,
                                            ),
                                        )
                                    }
                                    if (featherBottom) {
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0.00f to Color.Black,
                                                0.62f to Color.Black,
                                                0.78f to Color.Black.copy(alpha = 0.56f),
                                                0.90f to Color.Black.copy(alpha = 0.16f),
                                                1.00f to Color.Transparent,
                                                startY = 0f,
                                                endY = drawHeight,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                }
                                drawLayer(compositeLayer)
                                drewBlur = true
                            }
                        }
                    }
                }
                if (!drewBlur) {
                    val topAlpha = (if (isDark) 0.86f else 0.94f) * fraction
                    val midAlpha = (if (isDark) 0.60f else 0.72f) * fraction
                    drawRect(
                        size = size.copy(height = drawHeight),
                        brush = Brush.verticalGradient(
                            0.00f to fallbackBase.copy(alpha = topAlpha),
                            0.62f to fallbackBase.copy(alpha = midAlpha),
                            1.00f to Color.Transparent,
                            startY = 0f,
                            endY = drawHeight,
                        ),
                    )
                }
            }
            drawContent()
        }
}

private fun DrawScope.recordTitleBarCrop(
    target: GraphicsLayer,
    source: GraphicsLayer,
    size: IntSize,
    left: Int,
    top: Int,
) {
    target.record(size = size) {
        translate(left = -left.toFloat(), top = -top.toFloat()) {
            drawLayer(source)
        }
    }
}
