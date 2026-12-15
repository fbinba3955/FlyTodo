package com.flytodo.android.core.designsystem.flymby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 复用自 Flymby Android：统一液态玻璃按钮语义变体。 */
enum class MobileGlassButtonVariant {
    Normal,
    Primary,
    Emphasized,
    Danger,
    Warning,
    Success,
}

@Immutable
data class MobileGlassButtonVisualSpec(
    val contentColor: Color,
    val fontWeight: FontWeight,
)

object MobileGlassButtonDefaults {
    val Shape: Shape = RoundedCornerShape(50)
    val ContentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    val CompactContentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    val MinWidth: Dp = 56.dp
    val MinHeight: Dp = 40.dp
    const val DisabledAlpha: Float = 0.45f

    fun visualSpec(
        variant: MobileGlassButtonVariant,
        darkTheme: Boolean,
    ): MobileGlassButtonVisualSpec = when (variant) {
        MobileGlassButtonVariant.Normal -> MobileGlassButtonVisualSpec(
            contentColor = if (darkTheme) Color(0xFFF5F5F5) else Color(0xFF0B1220),
            fontWeight = FontWeight.Medium,
        )
        MobileGlassButtonVariant.Emphasized -> MobileGlassButtonVisualSpec(
            contentColor = if (darkTheme) Color(0xFFF5F5F5) else Color(0xFF202020),
            fontWeight = FontWeight.SemiBold,
        )
        MobileGlassButtonVariant.Primary,
        MobileGlassButtonVariant.Danger,
        MobileGlassButtonVariant.Warning,
        MobileGlassButtonVariant.Success,
        -> MobileGlassButtonVisualSpec(
            contentColor = Color.White,
            fontWeight = FontWeight.SemiBold,
        )
    }

    fun liquidGlassPalette(
        variant: MobileGlassButtonVariant,
        darkTheme: Boolean,
    ): MobileLiquidGlassPalette = when (variant) {
        MobileGlassButtonVariant.Normal -> if (darkTheme) {
            MobileLiquidGlassDefaults.neutralDark()
        } else {
            MobileLiquidGlassDefaults.neutralLight()
        }
        MobileGlassButtonVariant.Emphasized -> if (darkTheme) {
            MobileLiquidGlassDefaults.neutralDark().copy(
                fillColor = Color(0x2CFFFFFF),
                rimTopLeftColor = Color(0xCEFFFFFF),
                rimBottomRightColor = Color(0xA2FFFFFF),
            )
        } else {
            MobileLiquidGlassDefaults.neutralLight().copy(fillColor = Color(0xB0FFFFFF))
        }
        MobileGlassButtonVariant.Primary -> MobileLiquidGlassDefaults.tinted(
            tintColor = Color(0xFF0A59F7),
            darkTheme = darkTheme,
        ).let {
            if (darkTheme) it.copy(fillColor = Color(0xCC0A59F7)) else it.copy(fillColor = Color(0xE60A59F7))
        }
        MobileGlassButtonVariant.Danger -> MobileLiquidGlassDefaults.tinted(
            tintColor = if (darkTheme) Color(0xFFD32F2F) else Color(0xFFC62828),
            darkTheme = darkTheme,
        ).let {
            if (darkTheme) it.copy(fillColor = Color(0xB8D32F2F)) else it.copy(fillColor = Color(0xDEC62828))
        }
        MobileGlassButtonVariant.Warning -> MobileLiquidGlassDefaults.tinted(
            tintColor = if (darkTheme) Color(0xFFBF6720) else Color(0xFFA65316),
            darkTheme = darkTheme,
        )
        MobileGlassButtonVariant.Success -> MobileLiquidGlassDefaults.tinted(
            tintColor = if (darkTheme) Color(0xFF277B50) else Color(0xFF216A45),
            darkTheme = darkTheme,
        )
    }
}

/** 复用自 Flymby Android：1:1 液态玻璃胶囊操作按钮（含 AGSL 双峰镜面描边 + 0.97 按压缩放）。 */
@Composable
fun MobileGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: MobileGlassButtonVariant = MobileGlassButtonVariant.Normal,
    shape: Shape = MobileGlassButtonDefaults.Shape,
    contentPadding: PaddingValues = MobileGlassButtonDefaults.ContentPadding,
    border: BorderStroke? = null,
    minWidth: Dp = MobileGlassButtonDefaults.MinWidth,
    minHeight: Dp = MobileGlassButtonDefaults.MinHeight,
    content: @Composable RowScope.() -> Unit,
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val spec = MobileGlassButtonDefaults.visualSpec(variant = variant, darkTheme = darkTheme)
    val palette = MobileGlassButtonDefaults.liquidGlassPalette(variant = variant, darkTheme = darkTheme)
    val interactionSource = remember { MutableInteractionSource() }
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = spec.fontWeight)

    Row(
        modifier = mobilePressScaleModifier(modifier, interactionSource, enabled)
            .semantics { role = Role.Button }
            .alpha(if (enabled) 1f else MobileGlassButtonDefaults.DisabledAlpha)
            .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
            .mobileLiquidGlassSurface(shape = shape, palette = palette)
            .clip(shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .foundationClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides spec.contentColor,
            LocalTextStyle provides labelStyle,
        ) {
            content()
        }
    }
}

/** 单行文字快捷版液态玻璃胶囊按钮。 */
@Composable
fun MobileGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: MobileGlassButtonVariant = MobileGlassButtonVariant.Normal,
    shape: Shape = MobileGlassButtonDefaults.Shape,
    fontSize: TextUnit = 14.sp,
    contentPadding: PaddingValues = MobileGlassButtonDefaults.ContentPadding,
    minWidth: Dp = MobileGlassButtonDefaults.MinWidth,
    minHeight: Dp = MobileGlassButtonDefaults.MinHeight,
) {
    MobileGlassButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        variant = variant,
        shape = shape,
        contentPadding = contentPadding,
        minWidth = minWidth,
        minHeight = minHeight,
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
