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

/** 对齐 Flymby Android 方案 A（平薄光幕）：统一操作按钮语义变体。 */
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
    val containerColor: Color,
    val borderColor: Color,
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

    /** 方案 A 平薄光幕按钮色板：Primary 为唯一高对比无边实心，次要按钮为 0.5dp 发丝平薄面，语义按钮为低饱和轻色渍。 */
    fun visualSpec(
        variant: MobileGlassButtonVariant,
        darkTheme: Boolean,
    ): MobileGlassButtonVisualSpec = when (variant) {
        MobileGlassButtonVariant.Normal -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x14FFFFFF),
                borderColor = Color(0x24FFFFFF),
                contentColor = Color(0xFFF3F5FA),
                fontWeight = FontWeight.Medium,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0xC7FFFFFF),
                borderColor = Color(0x1C0F172A),
                contentColor = Color(0xFF171D28),
                fontWeight = FontWeight.Medium,
            )
        }

        MobileGlassButtonVariant.Primary -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0xFFF4F6FA),
                borderColor = Color.Transparent,
                contentColor = Color(0xFF11151D),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0xFF171C26),
                borderColor = Color.Transparent,
                contentColor = Color(0xFFFFFFFF),
                fontWeight = FontWeight.SemiBold,
            )
        }

        MobileGlassButtonVariant.Emphasized -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x29FFFFFF),
                borderColor = Color(0x3DFFFFFF),
                contentColor = Color(0xFFFFFFFF),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x17171C26),
                borderColor = Color(0x240F172A),
                contentColor = Color(0xFF171C26),
                fontWeight = FontWeight.SemiBold,
            )
        }

        MobileGlassButtonVariant.Danger -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x29EF4444),
                borderColor = Color(0x4DF87171),
                contentColor = Color(0xFFFCA5A5),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x1ADC2626),
                borderColor = Color(0x38DC2626),
                contentColor = Color(0xFFDC2626),
                fontWeight = FontWeight.SemiBold,
            )
        }

        MobileGlassButtonVariant.Warning -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x26F59E0B),
                borderColor = Color(0x47FBBF24),
                contentColor = Color(0xFFFCD34D),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x1AD97706),
                borderColor = Color(0x38D97706),
                contentColor = Color(0xFFB45309),
                fontWeight = FontWeight.SemiBold,
            )
        }

        MobileGlassButtonVariant.Success -> if (darkTheme) {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x2622C55E),
                borderColor = Color(0x474ADE80),
                contentColor = Color(0xFF86EFAC),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            MobileGlassButtonVisualSpec(
                containerColor = Color(0x1A16A34A),
                borderColor = Color(0x3816A34A),
                contentColor = Color(0xFF15803D),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    fun liquidGlassPalette(
        variant: MobileGlassButtonVariant,
        darkTheme: Boolean,
    ): MobileLiquidGlassPalette {
        val spec = visualSpec(variant = variant, darkTheme = darkTheme)
        return MobileLiquidGlassPalette(
            fillColor = spec.containerColor,
            topSheenColor = Color.Transparent,
            bottomSheenColor = Color.Transparent,
            rimBaseColor = spec.borderColor,
            rimTopLeftColor = Color.Transparent,
            rimBottomRightColor = Color.Transparent,
            innerGlowColor = Color.Transparent,
            shadowColor = Color.Transparent,
            borderWidth = if (spec.borderColor.alpha > 0.001f) 0.5.dp else 0.dp,
        )
    }
}

/** 方案 A 平薄光幕胶囊操作按钮（0.5dp 发丝细边 / 高对比实心主钮 + 0.97 按压缩放）。 */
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
    val basePalette = MobileGlassButtonDefaults.liquidGlassPalette(variant = variant, darkTheme = darkTheme)
    val effectivePalette = if (border != null) {
        basePalette.copy(rimBaseColor = Color.Transparent, borderWidth = 0.dp)
    } else {
        basePalette
    }
    val interactionSource = remember { MutableInteractionSource() }
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = spec.fontWeight)

    Row(
        modifier = mobilePressScaleModifier(modifier, interactionSource, enabled)
            .semantics { role = Role.Button }
            .alpha(if (enabled) 1f else MobileGlassButtonDefaults.DisabledAlpha)
            .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
            .mobileLiquidGlassSurface(shape = shape, palette = effectivePalette)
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

/** 单行文字快捷版平薄光幕胶囊按钮。 */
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
