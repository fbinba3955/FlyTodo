package com.flytodo.android.core.designsystem.flymby

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 复用自 Flymby Android：1:1 液态玻璃材质配色规格。 */
@Immutable
data class MobileLiquidGlassPalette(
    val fillColor: Color,
    val topSheenColor: Color,
    val bottomSheenColor: Color,
    val rimBaseColor: Color,
    val rimTopLeftColor: Color,
    val rimBottomRightColor: Color,
    val innerGlowColor: Color,
    val shadowColor: Color,
    val borderWidth: Dp = 1.dp,
)

/** 复用自 Flymby Android：液态玻璃预设色板。 */
object MobileLiquidGlassDefaults {
    fun neutralDark(): MobileLiquidGlassPalette = MobileLiquidGlassPalette(
        fillColor = Color(0x22FFFFFF),
        topSheenColor = Color(0x16FFFFFF),
        bottomSheenColor = Color(0x0AFFFFFF),
        rimBaseColor = Color(0x20FFFFFF),
        rimTopLeftColor = Color(0xC2FFFFFF),
        rimBottomRightColor = Color(0x96FFFFFF),
        innerGlowColor = Color(0x28FFFFFF),
        shadowColor = Color(0x47000000),
        borderWidth = 0.95.dp,
    )

    fun neutralLight(): MobileLiquidGlassPalette = MobileLiquidGlassPalette(
        fillColor = Color(0x78FFFFFF),
        topSheenColor = Color(0x26FFFFFF),
        bottomSheenColor = Color.Transparent,
        rimBaseColor = Color(0x1A0F172A),
        rimTopLeftColor = Color(0x96FFFFFF),
        rimBottomRightColor = Color(0x4DFFFFFF),
        innerGlowColor = Color(0x1AFFFFFF),
        shadowColor = Color(0x0C000000),
        borderWidth = 0.8.dp,
    )

    fun tinted(tintColor: Color, darkTheme: Boolean): MobileLiquidGlassPalette = if (darkTheme) {
        MobileLiquidGlassPalette(
            fillColor = tintColor.copy(alpha = 0.30f),
            topSheenColor = Color.White.copy(alpha = 0.16f),
            bottomSheenColor = tintColor.copy(alpha = 0.10f),
            rimBaseColor = tintColor.copy(alpha = 0.36f),
            rimTopLeftColor = lerp(tintColor, Color.White, 0.76f).copy(alpha = 0.88f),
            rimBottomRightColor = lerp(tintColor, Color.White, 0.38f).copy(alpha = 0.74f),
            innerGlowColor = tintColor.copy(alpha = 0.28f),
            shadowColor = Color(0x42000000),
            borderWidth = 0.95.dp,
        )
    } else {
        MobileLiquidGlassPalette(
            fillColor = tintColor.copy(alpha = 0.54f),
            topSheenColor = Color.White.copy(alpha = 0.30f),
            bottomSheenColor = Color.Black.copy(alpha = 0.05f),
            rimBaseColor = tintColor.copy(alpha = 0.32f),
            rimTopLeftColor = Color.White.copy(alpha = 0.92f),
            rimBottomRightColor = lerp(tintColor, Color.White, 0.55f).copy(alpha = 0.72f),
            innerGlowColor = Color.White.copy(alpha = 0.30f),
            shadowColor = tintColor.copy(alpha = 0.20f),
            borderWidth = 1.dp,
        )
    }

    /** 用于已带实时模糊底图的悬浮底栏 / 圆形快记按钮叠加对角高光描边。 */
    fun chromeOverlay(darkTheme: Boolean): MobileLiquidGlassPalette = if (darkTheme) {
        MobileLiquidGlassPalette(
            fillColor = Color.Transparent,
            topSheenColor = Color(0x08FFFFFF),
            bottomSheenColor = Color.Transparent,
            rimBaseColor = Color(0x24FFFFFF),
            rimTopLeftColor = Color(0xA6FFFFFF),
            rimBottomRightColor = Color(0x78FFFFFF),
            innerGlowColor = Color(0x0CFFFFFF),
            shadowColor = Color.Transparent,
            borderWidth = 0.85.dp,
        )
    } else {
        MobileLiquidGlassPalette(
            fillColor = Color.Transparent,
            topSheenColor = Color(0x16FFFFFF),
            bottomSheenColor = Color.Transparent,
            rimBaseColor = Color(0x180F172A),
            rimTopLeftColor = Color(0xEBFFFFFF),
            rimBottomRightColor = Color(0xB3FFFFFF),
            innerGlowColor = Color(0x16FFFFFF),
            shadowColor = Color.Transparent,
            borderWidth = 0.9.dp,
        )
    }
}

@Immutable
internal data class MobileLiquidGlassCornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
)

internal fun extractLiquidGlassCornerRadiiPx(outline: Outline, size: Size): MobileLiquidGlassCornerRadii {
    val maxRadius = size.minDimension * 0.5f
    return when (outline) {
        is Outline.Rounded -> {
            val rr = outline.roundRect
            MobileLiquidGlassCornerRadii(
                topLeft = rr.topLeftCornerRadius.x.coerceIn(0f, maxRadius),
                topRight = rr.topRightCornerRadius.x.coerceIn(0f, maxRadius),
                bottomRight = rr.bottomRightCornerRadius.x.coerceIn(0f, maxRadius),
                bottomLeft = rr.bottomLeftCornerRadius.x.coerceIn(0f, maxRadius),
            )
        }
        is Outline.Rectangle -> MobileLiquidGlassCornerRadii(0f, 0f, 0f, 0f)
        is Outline.Generic -> MobileLiquidGlassCornerRadii(maxRadius, maxRadius, maxRadius, maxRadius)
    }
}

/** 复用自 Flymby Android：Android 13+ AGSL SDF 双峰液态玻璃高光壳层 + API 26–32 回退。 */
@Composable
fun Modifier.mobileLiquidGlassSurface(
    shape: Shape = CircleShape,
    palette: MobileLiquidGlassPalette,
): Modifier {
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val agslHolder = remember(useAgsl) {
        if (useAgsl) MobileLiquidGlassAgslHolder() else null
    }
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shapePath = Path().apply { addOutline(outline) }
        val cornerRadii = extractLiquidGlassCornerRadiiPx(outline, size)
        val borderPx = palette.borderWidth.toPx().coerceAtLeast(1f)

        onDrawBehind {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@onDrawBehind
            if (useAgsl && agslHolder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val drewAgsl = agslHolder.drawShell(
                    canvas = drawContext.canvas.nativeCanvas,
                    width = w,
                    height = h,
                    cornerRadii = cornerRadii,
                    borderPx = borderPx,
                    palette = palette,
                )
                if (drewAgsl) return@onDrawBehind
            }
            drawFallbackLiquidGlassChrome(
                shapePath = shapePath,
                cornerRadii = cornerRadii,
                palette = palette,
            )
        }
    }
}

private fun DrawScope.drawFallbackLiquidGlassChrome(
    shapePath: Path,
    cornerRadii: MobileLiquidGlassCornerRadii,
    palette: MobileLiquidGlassPalette,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val minDim = size.minDimension
    val maxR = minDim * 0.5f
    val rTL = cornerRadii.topLeft.coerceIn(0f, maxR)
    val rTR = cornerRadii.topRight.coerceIn(0f, maxR)
    val rBR = cornerRadii.bottomRight.coerceIn(0f, maxR)
    val rBL = cornerRadii.bottomLeft.coerceIn(0f, maxR)
    val strokePx = palette.borderWidth.toPx().coerceAtLeast(1f)
    val inset = strokePx * 0.5f
    val innerRect = Rect(inset, inset, (w - inset).coerceAtLeast(inset), (h - inset).coerceAtLeast(inset))
    val borderPath = Path().apply {
        addRoundRect(
            RoundRect(
                rect = innerRect,
                topLeft = CornerRadius((rTL - inset).coerceAtLeast(0f)),
                topRight = CornerRadius((rTR - inset).coerceAtLeast(0f)),
                bottomRight = CornerRadius((rBR - inset).coerceAtLeast(0f)),
                bottomLeft = CornerRadius((rBL - inset).coerceAtLeast(0f)),
            ),
        )
    }

    clipPath(shapePath) {
        drawRect(color = palette.fillColor)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to palette.topSheenColor,
                0.38f to Color.Transparent,
                0.76f to Color.Transparent,
                1.00f to palette.bottomSheenColor,
            ),
        )
        if (palette.innerGlowColor.alpha > 0.001f) {
            val tlAnchor = Offset(rTL * 0.45f, rTL * 0.45f)
            val brAnchor = Offset(w - rBR * 0.45f, h - rBR * 0.45f)
            drawRect(
                brush = Brush.radialGradient(
                    0.0f to palette.innerGlowColor,
                    0.55f to palette.innerGlowColor.copy(alpha = palette.innerGlowColor.alpha * 0.25f),
                    1.0f to Color.Transparent,
                    center = tlAnchor,
                    radius = (minDim * 0.92f).coerceAtLeast(1f),
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    0.0f to palette.innerGlowColor.copy(alpha = palette.innerGlowColor.alpha * 0.72f),
                    0.55f to palette.innerGlowColor.copy(alpha = palette.innerGlowColor.alpha * 0.16f),
                    1.0f to Color.Transparent,
                    center = brAnchor,
                    radius = (minDim * 0.85f).coerceAtLeast(1f),
                ),
            )
        }
    }

    val strokeStyle = Stroke(width = strokePx)
    if (palette.rimBaseColor.alpha > 0.001f) {
        drawPath(path = borderPath, color = palette.rimBaseColor, style = strokeStyle)
    }

    val tlCenter = Offset(rTL * 0.28f, rTL * 0.22f)
    val tlRadius = (minDim * 1.06f + (w - h).coerceAtLeast(0f) * 0.14f).coerceAtLeast(1f)
    drawPath(
        path = borderPath,
        brush = Brush.radialGradient(
            0.00f to palette.rimTopLeftColor,
            0.34f to palette.rimTopLeftColor.copy(alpha = palette.rimTopLeftColor.alpha * 0.58f),
            0.68f to palette.rimTopLeftColor.copy(alpha = palette.rimTopLeftColor.alpha * 0.12f),
            1.00f to Color.Transparent,
            center = tlCenter,
            radius = tlRadius,
        ),
        style = strokeStyle,
    )

    val brCenter = Offset(w - rBR * 0.28f, h - rBR * 0.22f)
    val brRadius = (minDim * 0.98f + (w - h).coerceAtLeast(0f) * 0.12f).coerceAtLeast(1f)
    drawPath(
        path = borderPath,
        brush = Brush.radialGradient(
            0.00f to palette.rimBottomRightColor,
            0.32f to palette.rimBottomRightColor.copy(alpha = palette.rimBottomRightColor.alpha * 0.52f),
            0.66f to palette.rimBottomRightColor.copy(alpha = palette.rimBottomRightColor.alpha * 0.10f),
            1.00f to Color.Transparent,
            center = brCenter,
            radius = brRadius,
        ),
        style = strokeStyle,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class MobileLiquidGlassAgslHolder {
    private val shellShader: RuntimeShader? = runCatching { RuntimeShader(LIQUID_GLASS_SHELL_AGSL) }.getOrNull()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawShell(
        canvas: android.graphics.Canvas,
        width: Float,
        height: Float,
        cornerRadii: MobileLiquidGlassCornerRadii,
        borderPx: Float,
        palette: MobileLiquidGlassPalette,
    ): Boolean {
        val shader = shellShader ?: return false
        return runCatching {
            shader.setFloatUniform("uResolution", width, height)
            shader.setFloatUniform(
                "uCornerRadii",
                cornerRadii.topRight,
                cornerRadii.bottomRight,
                cornerRadii.topLeft,
                cornerRadii.bottomLeft,
            )
            shader.setFloatUniform("uBorderWidth", borderPx)
            shader.setColorUniformVec4("uFillColor", palette.fillColor)
            shader.setColorUniformVec4("uTopSheen", palette.topSheenColor)
            shader.setColorUniformVec4("uBottomSheen", palette.bottomSheenColor)
            shader.setColorUniformVec4("uRimBase", palette.rimBaseColor)
            shader.setColorUniformVec4("uRimTL", palette.rimTopLeftColor)
            shader.setColorUniformVec4("uRimBR", palette.rimBottomRightColor)
            shader.setColorUniformVec4("uInnerGlow", palette.innerGlowColor)
            paint.shader = shader
            canvas.drawRect(0f, 0f, width, height, paint)
            true
        }.getOrDefault(false)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setColorUniformVec4(name: String, color: Color) {
    setFloatUniform(name, color.red, color.green, color.blue, color.alpha)
}

private const val LIQUID_GLASS_SHELL_AGSL = """
uniform float2 uResolution;
uniform float4 uCornerRadii;
uniform float uBorderWidth;
uniform float4 uFillColor;
uniform float4 uTopSheen;
uniform float4 uBottomSheen;
uniform float4 uRimBase;
uniform float4 uRimTL;
uniform float4 uRimBR;
uniform float4 uInnerGlow;

float sdRoundBox(float2 p, float2 b, float4 r) {
    float2 rx = (p.x > 0.0) ? r.xy : r.zw;
    float rad = (p.y > 0.0) ? rx.y : rx.x;
    float2 q = abs(p) - b + float2(rad);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - rad;
}

float2 calcNormal(float2 p, float2 b, float4 r) {
    float e = 0.75;
    float dx = sdRoundBox(p + float2(e, 0.0), b, r) - sdRoundBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundBox(p + float2(0.0, e), b, r) - sdRoundBox(p - float2(0.0, e), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 1e-4 ? g / len : float2(0.0, -1.0);
}

float4 overPremul(float4 dst, float3 srcRgb, float srcA) {
    float a = clamp(srcA, 0.0, 1.0);
    return float4(srcRgb * a + dst.rgb * (1.0 - a), a + dst.a * (1.0 - a));
}

half4 main(float2 fragCoord) {
    float2 halfSize = uResolution * 0.5;
    float maxR = min(halfSize.x, halfSize.y);
    float4 r = clamp(uCornerRadii, float4(0.0), float4(maxR));
    float4 innerR = max(r - float4(0.5), float4(0.0));
    float2 p = fragCoord - halfSize;
    float d = sdRoundBox(p, halfSize - float2(0.5), innerR);
    float shapeAlpha = smoothstep(0.65, -0.65, d);
    if (shapeAlpha <= 0.001) {
        return half4(0.0);
    }
    float innerDist = max(-d, 0.0);
    float2 normal = calcNormal(p, halfSize - float2(0.5), innerR);

    float4 outColor = overPremul(float4(0.0), uFillColor.rgb, uFillColor.a);
    float v = clamp(fragCoord.y / max(uResolution.y, 1.0), 0.0, 1.0);
    float topMask = pow(clamp(1.0 - v * 2.2, 0.0, 1.0), 1.8);
    float bottomMask = pow(clamp((v - 0.62) / 0.38, 0.0, 1.0), 1.7);
    outColor = overPremul(outColor, uTopSheen.rgb, uTopSheen.a * topMask);
    outColor = overPremul(outColor, uBottomSheen.rgb, uBottomSheen.a * bottomMask);

    float2 normPos = p / max(halfSize, float2(1.0));
    float normPosLen = length(normPos);
    float2 specDir = normPosLen > 1e-4 ? (normPos / normPosLen) : normal;

    float2 lightDir = float2(-0.70710678, -0.70710678);
    float dotTL = max(0.0, dot(specDir, lightDir));
    float dotBR = max(0.0, dot(specDir, -lightDir));

    float specTL = pow(dotTL, 2.05) + pow(dotTL, 7.0) * 0.28;
    float specBR = pow(dotBR, 2.35) + pow(dotBR, 7.5) * 0.20;

    float glowSpan = clamp(min(halfSize.x, halfSize.y) * 0.26, uBorderWidth * 4.8, uBorderWidth * 14.0);
    float glowFalloff = pow(clamp(1.0 - innerDist / glowSpan, 0.0, 1.0), 2.35);
    float glowWeight = clamp(0.18 + specTL * 0.72 + specBR * 0.50, 0.0, 1.0);
    outColor = overPremul(outColor, uInnerGlow.rgb, uInnerGlow.a * glowFalloff * glowWeight);

    float rimMask = smoothstep(uBorderWidth + 0.65, max(uBorderWidth * 0.28, 0.15), innerDist);
    outColor = overPremul(outColor, uRimBase.rgb, uRimBase.a * rimMask);
    outColor = overPremul(outColor, uRimTL.rgb, uRimTL.a * clamp(specTL, 0.0, 1.0) * rimMask);
    outColor = overPremul(outColor, uRimBR.rgb, uRimBR.a * clamp(specBR, 0.0, 1.0) * rimMask);

    return half4(outColor * shapeAlpha);
}
"""
