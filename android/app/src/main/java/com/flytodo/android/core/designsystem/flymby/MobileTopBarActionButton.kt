package com.flytodo.android.core.designsystem.flymby

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 复用自 Flymby Android：1:1 液态玻璃圆形操作按钮（用于顶栏 `#` / 搜索 / 封面墙 / 返回等圆形操作）。 */
@Composable
fun MobileTopBarActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    circleSize: Dp = 36.dp,
    touchTargetSize: Dp = 40.dp,
    contentColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = if (darkTheme) {
        MobileLiquidGlassDefaults.neutralDark()
    } else {
        MobileLiquidGlassDefaults.neutralLight().copy(
            fillColor = Color(0xDCEAECEF),
            rimBaseColor = Color(0x140F172A),
        )
    }
    val foreground = contentColor ?: if (darkTheme) Color(0xFFF4F2F6) else Color(0xFF18202A)
    Box(
        modifier = modifier
            .size(touchTargetSize)
            .alpha(if (enabled) 1f else 0.42f)
            .flymbyClickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .mobileLiquidGlassSurface(shape = CircleShape, palette = palette),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides foreground) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    content()
                }
            }
        }
    }
}
