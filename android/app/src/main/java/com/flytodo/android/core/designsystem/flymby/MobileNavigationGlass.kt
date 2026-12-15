package com.flytodo.android.core.designsystem.flymby

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/** 复用自 Flymby Android：悬浮底栏与右侧独立圆钮共享的实时正文采样源。 */
class MobileNavigationBackdrop(val layer: GraphicsLayer, private val view: View) {
    var sourceOrigin by mutableStateOf(Offset.Zero)
    val blurSource = MobileGlassBlurSource(layer)

    fun captureModifier(): Modifier = mobileGlassCaptureModifier(
        MobileGlassCaptureParams(blurSource, view) { sourceOrigin = it },
    )
}

@Composable
fun rememberMobileNavigationBackdrop(): MobileNavigationBackdrop {
    val layer = rememberGraphicsLayer()
    val view = LocalView.current
    return remember(layer, view) { MobileNavigationBackdrop(layer, view) }
}

/** 复用自 Flymby Android：将正文平移到导航栏坐标后做 16dp 实时模糊，再叠加轻薄通透玻璃底色。 */
@Composable
fun MobileNavigationGlassBackground(
    backdrop: MobileNavigationBackdrop,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tint = if (dark) Color(0xFF141820).copy(alpha = 0.54f) else Color(0xFFFDFEFF).copy(alpha = 0.72f)
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .then(
                    mobileGlassBackdropModifier(
                        MobileGlassBackdropParams(
                            source = backdrop.blurSource,
                            sourceOrigin = { backdrop.sourceOrigin },
                            radius = 16.dp,
                        ),
                    ),
                ),
        )
        Box(Modifier.matchParentSize().background(tint))
    }
}

/** 复用自 Flymby Android：悬浮底栏胶囊与右侧独立圆形 `+` 按钮共用液态玻璃壳体。 */
@Composable
fun MobileNavigationGlassCapsule(
    backdrop: MobileNavigationBackdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(percent = 50),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val themeColors = MaterialTheme.colorScheme
    val darkGlass = themeColors.background.luminance() < 0.5f
    val glassShadow = Color.Black.copy(alpha = if (darkGlass) 0.24f else 0.10f)
    Box(
        modifier = modifier
            .shadow(6.dp, shape, ambientColor = glassShadow, spotColor = glassShadow)
            .clip(shape),
        contentAlignment = contentAlignment,
    ) {
        MobileNavigationGlassBackground(backdrop = backdrop, modifier = Modifier.matchParentSize())
        Box(
            modifier = Modifier
                .matchParentSize()
                .mobileLiquidGlassSurface(
                    shape = shape,
                    palette = MobileLiquidGlassDefaults.chromeOverlay(darkGlass),
                ),
        )
        CompositionLocalProvider(LocalContentColor provides themeColors.onSurface) {
            content()
        }
    }
}

/** 复用自 Flymby Android：从条目中心向外揭示选中态浅蓝光感胶囊。 */
fun Modifier.mobileNavigationSelection(
    progress: State<Float>,
    dark: Boolean,
    accentColor: Color = Color(0xFF0A59F7),
): Modifier = drawWithCache {
    val corner = CornerRadius(size.minDimension / 2f)
    val fillColor = if (dark) accentColor.copy(alpha = 0.20f) else accentColor.copy(alpha = 0.10f)
    val edgeColor = if (dark) accentColor.copy(alpha = 0.18f) else accentColor.copy(alpha = 0.12f)
    val edge = Stroke(0.5.dp.toPx())
    val revealPath = Path()
    val maxRadius = (size.maxDimension + edge.width) / 2f
    onDrawBehind {
        val fraction = progress.value
        if (fraction <= 0f) return@onDrawBehind
        revealPath.rewind()
        revealPath.addOval(Rect(center, maxRadius * fraction))
        clipPath(revealPath) {
            drawRoundRect(fillColor, cornerRadius = corner)
            drawRoundRect(edgeColor, cornerRadius = corner, style = edge)
        }
    }
}
