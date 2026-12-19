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

/** 方案 A 平薄光幕：将正文平移到导航栏坐标后做 16dp 实时模糊，再叠加平薄均匀玻璃底色。 */
@Composable
fun MobileNavigationGlassBackground(
    backdrop: MobileNavigationBackdrop,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tint = if (dark) Color(0xFF14171F).copy(alpha = 0.70f) else Color(0xFFFFFFFF).copy(alpha = 0.84f)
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

/** 方案 A 平薄光幕：悬浮底栏胶囊与右侧独立圆形 `+` 按钮共用无阴影 0.5dp 发丝边壳体。 */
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
    Box(
        modifier = modifier.clip(shape),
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

/** 方案 A 平薄光幕：无彩色极简选中态胶囊（深色 14% 柔白 / 浅色 8% 深炭），0.5dp 轻描边。 */
fun Modifier.mobileNavigationSelection(
    progress: State<Float>,
    dark: Boolean,
    accentColor: Color = Color(0xFF0A59F7),
): Modifier = drawWithCache {
    @Suppress("UNUSED_VARIABLE")
    val ignoredAccent = accentColor
    val corner = CornerRadius(size.minDimension / 2f)
    val fillColor = if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.08f)
    val edgeColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Transparent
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
            if (edgeColor.alpha > 0.001f) {
                drawRoundRect(edgeColor, cornerRadius = corner, style = edge)
            }
        }
    }
}
