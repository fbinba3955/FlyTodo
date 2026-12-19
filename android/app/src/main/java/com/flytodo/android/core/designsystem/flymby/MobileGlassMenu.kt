package com.flytodo.android.core.designsystem.flymby

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val MENU_BLUR_DOWNSCALE = 4
private const val MENU_BLUR_RADIUS_CRYSTAL = 11

/** 对齐 Flymby Android「M2 · 冰晶清透（紧凑同心结构）」弹出菜单规范。 */
object MobileGlassMenuDefaults {
    val shape: Shape = RoundedCornerShape(14.dp)
    val minWidth: Dp = 144.dp
    val itemMinHeight: Dp = 38.dp
    val itemContentPadding: PaddingValues = PaddingValues(horizontal = 10.dp)
    val itemFontSize: TextUnit = 14.sp
    val itemLineHeight: TextUnit = 18.sp
    val itemCornerRadius: Dp = 10.dp

    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    /** M2 冰晶清透底色：深色 45% 烟熏透光、浅色 68% 冰晶纯白。 */
    @Composable
    fun containerColor(darkTheme: Boolean = isDarkTheme()): Color =
        if (darkTheme) Color(0x73141822) else Color(0xADFFFFFF)
}

/** 菜单逻辑分组之间的冰晶细分隔线（仅用于分组边界，带 3dp 精致呼吸留白）。 */
@Composable
fun MobileGlassMenuGroupDivider(darkTheme: Boolean = MobileGlassMenuDefaults.isDarkTheme()) {
    val lineColor = if (darkTheme) Color.White.copy(alpha = 0.16f) else Color(0xFF0F172A).copy(alpha = 0.10f)
    val lineHeight = with(LocalDensity.current) { maxOf(0.5.dp, 1.toDp()) }
    Spacer(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .height(lineHeight)
            .background(lineColor),
    )
}

/**
 * FlyTodo 统一「M2 · 冰晶清透」弹出菜单：
 * - 局部 PixelCopy 11px 丝绒高斯模糊 + 45%/68% 冰晶半透底色 + 0.6dp 顶缘微丝光；
 * - 外 14dp / 内 10dp 同心圆角 + 38dp 紧凑行高 + 沿锚点平滑缩放展开动画。
 */
@Composable
fun FlyGlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    shape: Shape = MobileGlassMenuDefaults.shape,
    containerColor: Color = MobileGlassMenuDefaults.containerColor(),
    alignToTrailingAnchor: Boolean = true,
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded
    if (!expandedState.currentState && !expandedState.targetState && expandedState.isIdle) return

    val transition = rememberTransition(expandedState, label = "FlyGlassMenuTransition")
    val expansion by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(155, easing = FastOutSlowInEasing) else tween(100)
        },
        label = "expansion",
    ) { if (it) 1f else 0f }
    val alpha by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(155, easing = FastOutSlowInEasing) else tween(90)
        },
        label = "alpha",
    ) { if (it) 1f else 0f }

    val density = LocalDensity.current
    val origin = remember { mutableStateOf(TransformOrigin.Center) }
    val positionProvider = remember(offset, density, alignToTrailingAnchor) {
        FlyGlassMenuPositionProvider(
            contentOffset = offset,
            density = density,
            alignToTrailingAnchor = alignToTrailingAnchor,
            onOriginComputed = { origin.value = it },
        )
    }

    val darkSurface = containerColor.luminance() < 0.5f
    val contentColor = if (darkSurface) Color(0xFFF6F8FC) else Color(0xFF171D28)
    val menuTextStyle = LocalTextStyle.current.copy(
        fontSize = MobileGlassMenuDefaults.itemFontSize,
        lineHeight = MobileGlassMenuDefaults.itemLineHeight,
        fontWeight = FontWeight.Medium,
        shadow = if (darkSurface) {
            Shadow(color = Color(0x5A000000), offset = Offset(0f, 1.5f), blurRadius = 6f)
        } else null,
    )

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val s = 0.92f + 0.08f * expansion.coerceIn(0f, 1f)
                scaleX = s
                scaleY = s
                this.alpha = alpha
                transformOrigin = origin.value
            },
        ) {
            CompositionLocalProvider(
                LocalContentColor provides contentColor,
                LocalTextStyle provides menuTextStyle,
            ) {
                Column(
                    modifier = modifier
                        .defaultMinSize(minWidth = MobileGlassMenuDefaults.minWidth)
                        .flyGlassMenuBackdrop(shape = shape, tintColor = containerColor)
                        .padding(4.dp)
                        .width(IntrinsicSize.Max)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * 轻量自研紧凑菜单项（38dp 行高、14sp 字号、10dp 同心内圆角），支持内嵌冰晶选中高亮胶囊与按压缩放反馈。
 */
@Composable
fun FlyGlassDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    contentColor: Color? = null,
    contentPadding: PaddingValues = MobileGlassMenuDefaults.itemContentPadding,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val darkTheme = MobileGlassMenuDefaults.isDarkTheme()
    val itemShape = RoundedCornerShape(MobileGlassMenuDefaults.itemCornerRadius)
    val baseColor = contentColor ?: LocalContentColor.current
    val effectiveColor = if (enabled) baseColor else baseColor.copy(alpha = 0.42f)
    val selectedBg = if (selected) {
        if (darkTheme) Color.White.copy(alpha = 0.16f) else Color(0xFF0F172A).copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = mobilePressScaleModifier(modifier, interactionSource, enabled)
            .fillMaxWidth()
            .clip(itemShape)
            .background(selectedBg, itemShape)
            .defaultMinSize(minHeight = MobileGlassMenuDefaults.itemMinHeight)
            .foundationClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides effectiveColor.copy(alpha = if (enabled) 0.86f else 0.38f)) {
                Box(contentAlignment = Alignment.Center) {
                    leadingIcon()
                }
            }
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides effectiveColor,
                LocalTextStyle provides LocalTextStyle.current.copy(
                    fontSize = MobileGlassMenuDefaults.itemFontSize,
                    lineHeight = MobileGlassMenuDefaults.itemLineHeight,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                content = text,
            )
        }
        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides effectiveColor) {
                Box(contentAlignment = Alignment.Center) {
                    trailingIcon()
                }
            }
        }
    }
}

private data class CapturedMenuBlur(
    val bitmap: Bitmap,
    val imageBitmap: ImageBitmap,
    val decorLeftOnScreen: Int,
    val decorTopOnScreen: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
)

@Composable
private fun Modifier.flyGlassMenuBackdrop(
    shape: Shape,
    tintColor: Color,
): Modifier {
    val context = LocalContext.current
    val hostView = LocalView.current
    val darkTint = tintColor.luminance() < 0.5f
    val palette = remember(tintColor, darkTint) {
        MobileLiquidGlassDefaults.popupMenu(tintColor = tintColor, darkTheme = darkTint)
    }
    var captured by remember { mutableStateOf<CapturedMenuBlur?>(null) }
    var coordsState by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootPosState by remember { mutableStateOf(Offset.Unspecified) }
    val viewLoc = remember { IntArray(2) }

    LaunchedEffect(context) {
        captured = captureDecorBlurredMenuBackground(context)
    }
    DisposableEffect(Unit) {
        onDispose { captured = null }
    }

    return this
        .onGloballyPositioned { coords ->
            coordsState = coords
            if (coords.isAttached) rootPosState = coords.positionInRoot()
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val shapePath = Path().apply { addOutline(outline) }
            val cornerRadii = extractLiquidGlassCornerRadiiPx(outline, size)

            onDrawBehind {
                val frame = captured?.takeIf { !it.bitmap.isRecycled && it.sourceWidth > 0 && it.sourceHeight > 0 }
                val rootPos = when {
                    coordsState != null && coordsState!!.isAttached -> coordsState!!.positionInRoot()
                    rootPosState != Offset.Unspecified -> rootPosState
                    else -> null
                }
                if (frame != null && rootPos != null) {
                    hostView.getLocationOnScreen(viewLoc)
                    val screenX = viewLoc[0] + rootPos.x
                    val screenY = viewLoc[1] + rootPos.y
                    val dstOffsetX = (frame.decorLeftOnScreen - screenX).roundToInt()
                    val dstOffsetY = (frame.decorTopOnScreen - screenY).roundToInt()
                    clipPath(shapePath) {
                        drawImage(
                            image = frame.imageBitmap,
                            dstOffset = IntOffset(dstOffsetX, dstOffsetY),
                            dstSize = IntSize(frame.sourceWidth, frame.sourceHeight),
                            alpha = 1f,
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
                drawFallbackLiquidGlassChrome(
                    shapePath = shapePath,
                    cornerRadii = cornerRadii,
                    palette = palette,
                )
            }
        }
        .clip(shape)
}

private fun Context.findHostActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private suspend fun captureDecorBlurredMenuBackground(context: Context): CapturedMenuBlur? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val window: Window = context.findHostActivity()?.window ?: return null
    val decor = window.decorView
    val w = decor.width
    val h = decor.height
    if (w <= 0 || h <= 0) return null

    val scaledW = (w / MENU_BLUR_DOWNSCALE).coerceAtLeast(1)
    val scaledH = (h / MENU_BLUR_DOWNSCALE).coerceAtLeast(1)
    val loc = IntArray(2)
    decor.getLocationOnScreen(loc)

    val bitmap = runCatching {
        Bitmap.createBitmap(scaledW, scaledH, Bitmap.Config.ARGB_8888)
    }.getOrNull() ?: return null

    val copied = suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                window,
                bitmap,
                { res -> if (cont.isActive) cont.resume(res == PixelCopy.SUCCESS) },
                Handler(Looper.getMainLooper()),
            )
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(false)
        }
    }
    if (!copied) {
        bitmap.recycle()
        return null
    }

    return try {
        withContext(Dispatchers.Default) {
            fastMenuGaussianBlurInPlace(bitmap, MENU_BLUR_RADIUS_CRYSTAL)
        }
        CapturedMenuBlur(
            bitmap = bitmap,
            imageBitmap = bitmap.asImageBitmap(),
            decorLeftOnScreen = loc[0],
            decorTopOnScreen = loc[1],
            sourceWidth = w,
            sourceHeight = h,
        )
    } catch (_: Throwable) {
        bitmap.recycle()
        null
    }
}

private fun fastMenuGaussianBlurInPlace(bitmap: Bitmap, radius: Int) {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 2 || h < 2 || radius <= 0) return
    val r = radius.coerceAtMost(minOf(w, h) - 1)
    val src = IntArray(w * h)
    val tmp = IntArray(w * h)
    bitmap.getPixels(src, 0, w, 0, 0, w, h)
    repeat(3) {
        boxBlurH(src, tmp, w, h, r)
        boxBlurV(tmp, src, w, h, r)
    }
    bitmap.setPixels(src, 0, w, 0, 0, w, h)
}

private fun boxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var rs = 0; var gs = 0; var bs = 0
        for (i in -r..r) {
            val px = src[row + i.coerceIn(0, w - 1)]
            rs += (px ushr 16) and 0xFF
            gs += (px ushr 8) and 0xFF
            bs += px and 0xFF
        }
        for (x in 0 until w) {
            dst[row + x] = (0xFF shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
            val addPx = src[row + (x + r + 1).coerceAtMost(w - 1)]
            val remPx = src[row + (x - r).coerceAtLeast(0)]
            rs += ((addPx ushr 16) and 0xFF) - ((remPx ushr 16) and 0xFF)
            gs += ((addPx ushr 8) and 0xFF) - ((remPx ushr 8) and 0xFF)
            bs += (addPx and 0xFF) - (remPx and 0xFF)
        }
    }
}

private fun boxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (x in 0 until w) {
        var rs = 0; var gs = 0; var bs = 0
        for (i in -r..r) {
            val px = src[i.coerceIn(0, h - 1) * w + x]
            rs += (px ushr 16) and 0xFF
            gs += (px ushr 8) and 0xFF
            bs += px and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] = (0xFF shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
            val addPx = src[(y + r + 1).coerceAtMost(h - 1) * w + x]
            val remPx = src[(y - r).coerceAtLeast(0) * w + x]
            rs += ((addPx ushr 16) and 0xFF) - ((remPx ushr 16) and 0xFF)
            gs += ((addPx ushr 8) and 0xFF) - ((remPx ushr 8) and 0xFF)
            bs += (addPx and 0xFF) - (remPx and 0xFF)
        }
    }
}

private class FlyGlassMenuPositionProvider(
    private val contentOffset: DpOffset,
    private val density: Density,
    private val alignToTrailingAnchor: Boolean,
    private val onOriginComputed: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val marginV = with(density) { 24.dp.roundToPx() }
        val marginH = with(density) { 10.dp.roundToPx() }
        val gap = with(density) { 8.dp.roundToPx() }
        val offsetX = with(density) { contentOffset.x.roundToPx() }
        val offsetY = with(density) { contentOffset.y.roundToPx() }

        val toRight = anchorBounds.left + offsetX
        val toLeft = anchorBounds.right - popupContentSize.width + offsetX
        val x = (if (alignToTrailingAnchor) toLeft else if (toRight + popupContentSize.width <= windowSize.width - marginH) toRight else toLeft)
            .coerceIn(marginH, (windowSize.width - popupContentSize.width - marginH).coerceAtLeast(marginH))

        val toBottom = anchorBounds.bottom + gap + offsetY
        val toTop = anchorBounds.top - gap - popupContentSize.height + offsetY
        val showBelow = toBottom + popupContentSize.height <= windowSize.height - marginV
        val y = (if (showBelow) toBottom else toTop)
            .coerceIn(marginV, (windowSize.height - popupContentSize.height - marginV).coerceAtLeast(marginV))

        val pivotX = if (alignToTrailingAnchor) 0.9f else 0.1f
        val pivotY = if (showBelow) 0f else 1f
        onOriginComputed(TransformOrigin(pivotX, pivotY))
        return IntOffset(x, y)
    }
}
