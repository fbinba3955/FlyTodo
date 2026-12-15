package com.flytodo.android.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.core.model.ThemeMode

@Immutable
data class FlyTodoColors(
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgSubtle: Color,
    val bgPressed: Color,
    val line: Color,
    val lineStrong: Color,
    val ink1: Color,
    val ink2: Color,
    val ink3: Color,
    val btnBg: Color,
    val btnInk: Color,
    val accentBlue: Color,
    val accentBlueSoft: Color,
    val accentBlueBorder: Color,
    val summaryBar: Color,
    val green: Color,
    val greenSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val red: Color,
    val redSoft: Color,
    val chkBorder: Color,
    val avatarBg: Color,
    val backdrop: Color,
    val skeletonStart: Color,
    val skeletonEnd: Color,
)

val LightFlyTodoColors = FlyTodoColors(
    isDark = false,
    bgCanvas = Color(0xFFF5F6F8),
    bgSurface = Color(0xFFFFFFFF),
    bgSubtle = Color(0xFFF7F8FA),
    bgPressed = Color(0xFFF1F3F6),
    line = Color(0xFFE8EBEF),
    lineStrong = Color(0xFFD6DCE4),
    ink1 = Color(0xFF111827),
    ink2 = Color(0xFF4B5563),
    ink3 = Color(0xFF8C95A4),
    btnBg = Color(0xFF18181B),
    btnInk = Color(0xFFFFFFFF),
    accentBlue = Color(0xFF0A59F7),
    accentBlueSoft = Color(0x180A59F7),
    accentBlueBorder = Color(0x400A59F7),
    summaryBar = Color(0xFF0A59F7),
    green = Color(0xFF16A34A),
    greenSoft = Color(0xFFF0FDF4),
    amber = Color(0xFFD97706),
    amberSoft = Color(0xFFFFFBEB),
    red = Color(0xFFDC2626),
    redSoft = Color(0xFFFEF2F2),
    chkBorder = Color(0xFFCBD5E1),
    avatarBg = Color(0xFFE5E7EB),
    backdrop = Color(0x70111827),
    skeletonStart = Color(0xFFECEFF3),
    skeletonEnd = Color(0xFFF5F7FA),
)

val DarkFlyTodoColors = FlyTodoColors(
    isDark = true,
    bgCanvas = Color(0xFF0B0D11),
    bgSurface = Color(0xFF14171E),
    bgSubtle = Color(0xFF101319),
    bgPressed = Color(0xFF1C202A),
    line = Color(0xFF232834),
    lineStrong = Color(0xFF323846),
    ink1 = Color(0xFFF3F4F6),
    ink2 = Color(0xFFA1A9B8),
    ink3 = Color(0xFF6B7280),
    btnBg = Color(0xFFF3F4F6),
    btnInk = Color(0xFF111827),
    accentBlue = Color(0xFF60A5FA),
    accentBlueSoft = Color(0x243B82F6),
    accentBlueBorder = Color(0x5260A5FA),
    summaryBar = Color(0x5960A5FA),
    green = Color(0xFF4ADE80),
    greenSoft = Color(0x2422C55E),
    amber = Color(0xFFFBBF24),
    amberSoft = Color(0x24F59E0B),
    red = Color(0xFFF87171),
    redSoft = Color(0x24EF4444),
    chkBorder = Color(0xFF4B5563),
    avatarBg = Color(0xFF262C38),
    backdrop = Color(0xAD000000),
    skeletonStart = Color(0xFF1A1E27),
    skeletonEnd = Color(0xFF232936),
)

object FlyTodoDimens {
    val pageHorizontal = 16.dp
    val cardSpacing = 12.dp
    val cardPadding = 16.dp
    val radiusSm = 6.dp
    val radiusMd = 8.dp
    val radiusLg = 12.dp
    val radiusCard = 20.dp
    val radiusFab = 16.dp
    val radiusSheet = 20.dp
    val radiusPill = 999.dp
    val bottomListClearance = 88.dp
}

val FlyTodoTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    headlineSmall = TextStyle(
        fontSize = 18.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
    ),
)

val LocalFlyTodoColors = staticCompositionLocalOf { LightFlyTodoColors }

object FlyTodoTheme {
    val colors: FlyTodoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFlyTodoColors.current
}

val PresetPaletteColors = listOf(
    "#2563EB",
    "#0D9488",
    "#16A34A",
    "#D97706",
    "#DC2626",
    "#7C3AED",
    "#DB2777",
    "#475569",
)

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF2563EB)): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color(0xFF000000L or cleaned.toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

@Composable
fun FlyTodoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val flyColors = if (isDark) DarkFlyTodoColors else LightFlyTodoColors

    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = flyColors.accentBlue,
            onPrimary = Color(0xFF0B0D11),
            primaryContainer = flyColors.accentBlueSoft,
            onPrimaryContainer = flyColors.accentBlue,
            secondary = flyColors.btnBg,
            onSecondary = flyColors.btnInk,
            background = flyColors.bgCanvas,
            onBackground = flyColors.ink1,
            surface = flyColors.bgSurface,
            onSurface = flyColors.ink1,
            surfaceVariant = flyColors.bgSubtle,
            onSurfaceVariant = flyColors.ink2,
            outline = flyColors.line,
            outlineVariant = flyColors.lineStrong,
            error = flyColors.red,
            onError = Color.White,
            errorContainer = flyColors.redSoft,
            onErrorContainer = flyColors.red,
        )
    } else {
        lightColorScheme(
            primary = flyColors.accentBlue,
            onPrimary = Color.White,
            primaryContainer = flyColors.accentBlueSoft,
            onPrimaryContainer = flyColors.accentBlue,
            secondary = flyColors.btnBg,
            onSecondary = flyColors.btnInk,
            background = flyColors.bgCanvas,
            onBackground = flyColors.ink1,
            surface = flyColors.bgSurface,
            onSurface = flyColors.ink1,
            surfaceVariant = flyColors.bgSubtle,
            onSurfaceVariant = flyColors.ink2,
            outline = flyColors.line,
            outlineVariant = flyColors.lineStrong,
            error = flyColors.red,
            onError = Color.White,
            errorContainer = flyColors.redSoft,
            onErrorContainer = flyColors.red,
        )
    }

    CompositionLocalProvider(
        LocalFlyTodoColors provides flyColors,
        // 对齐 Flymby Android 规范：避免紧凑型胶囊被 Material3 强行撑大到 48dp 导致行内错位
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = FlyTodoTypography,
            content = content,
        )
    }
}
