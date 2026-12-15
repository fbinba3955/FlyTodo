package com.flytodo.android.core.designsystem.flymby

import android.graphics.Bitmap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.CoroutineContext
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 复用自 Flymby Android：三次滑动窗口均值滤波近似高斯，供 API 26–30 回退使用。 */
internal suspend fun blurMobileGlassBitmap(source: Bitmap, radius: Float): Bitmap {
    val cancellation = currentCoroutineContext()
    cancellation.ensureActive()
    require(!source.isRecycled) { "玻璃背景位图已释放" }
    require(radius.isFinite() && radius >= 0f) { "玻璃模糊半径必须是有限的非负数" }

    val result = source.copy(Bitmap.Config.ARGB_8888, true)
        ?: throw IllegalStateException("无法创建玻璃模糊的软件位图")
    var completed = false
    try {
        cancellation.ensureActive()
        if (radius > 0f) {
            val width = result.width
            val height = result.height
            val pixels = IntArray(width * height)
            val scratch = IntArray(pixels.size)
            result.getPixels(pixels, 0, width, 0, 0, width, height)
            premultiplyMobileGlassPixels(pixels, cancellation)

            val sigma = radius.toDouble().coerceAtMost(max(width, height).toDouble())
            for (boxRadius in mobileGlassBoxRadii(sigma)) {
                cancellation.ensureActive()
                if (boxRadius == 0) continue
                blurMobileGlassHorizontal(pixels, scratch, width, height, boxRadius, cancellation)
                blurMobileGlassVertical(scratch, pixels, width, height, boxRadius, cancellation)
            }

            unpremultiplyMobileGlassPixels(pixels, cancellation)
            cancellation.ensureActive()
            result.setPixels(pixels, 0, width, 0, 0, width, height)
        }
        cancellation.ensureActive()
        completed = true
        return result
    } finally {
        if (!completed) result.recycle()
    }
}

private fun mobileGlassBoxRadii(sigma: Double): IntArray {
    val idealWidth = sqrt(4.0 * sigma * sigma + 1.0)
    var lowerWidth = floor(idealWidth).toInt().coerceAtLeast(1)
    if (lowerWidth % 2 == 0) lowerWidth -= 1
    val upperWidth = lowerWidth + 2
    val lower = lowerWidth.toDouble()
    val lowerCount = ((12.0 * sigma * sigma - 3.0 * lower * lower - 12.0 * lower - 9.0) /
        (-4.0 * lower - 4.0)).roundToInt().coerceIn(0, 3)
    return IntArray(3) { index -> ((if (index < lowerCount) lowerWidth else upperWidth) - 1) / 2 }
}

private fun premultiplyMobileGlassPixels(pixels: IntArray, cancellation: CoroutineContext) {
    for (index in pixels.indices) {
        if (index and 4095 == 0) cancellation.ensureActive()
        val color = pixels[index]
        val alpha = color ushr 24
        if (alpha == 255) continue
        val red = ((color ushr 16 and 255) * alpha + 127) / 255
        val green = ((color ushr 8 and 255) * alpha + 127) / 255
        val blue = ((color and 255) * alpha + 127) / 255
        pixels[index] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }
}

private fun unpremultiplyMobileGlassPixels(pixels: IntArray, cancellation: CoroutineContext) {
    for (index in pixels.indices) {
        if (index and 4095 == 0) cancellation.ensureActive()
        val color = pixels[index]
        val alpha = color ushr 24
        if (alpha == 255) continue
        if (alpha == 0) {
            pixels[index] = 0
            continue
        }
        val red = (((color ushr 16 and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        val green = (((color ushr 8 and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        val blue = (((color and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        pixels[index] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }
}

private fun blurMobileGlassHorizontal(
    input: IntArray,
    output: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    cancellation: CoroutineContext,
) {
    val window = radius.toLong() * 2L + 1L
    for (row in 0 until height) {
        cancellation.ensureActive()
        val rowStart = row * width
        val first = input[rowStart]
        val repeatedFirst = radius.toLong() + 1L
        var alpha = (first ushr 24) * repeatedFirst
        var red = (first ushr 16 and 255) * repeatedFirst
        var green = (first ushr 8 and 255) * repeatedFirst
        var blue = (first and 255) * repeatedFirst
        val visibleRadius = min(radius, width - 1)
        for (column in 1..visibleRadius) {
            val color = input[rowStart + column]
            alpha += color ushr 24
            red += color ushr 16 and 255
            green += color ushr 8 and 255
            blue += color and 255
        }
        val repeatedLast = (radius - visibleRadius).toLong()
        val last = input[rowStart + width - 1]
        alpha += (last ushr 24) * repeatedLast
        red += (last ushr 16 and 255) * repeatedLast
        green += (last ushr 8 and 255) * repeatedLast
        blue += (last and 255) * repeatedLast

        for (column in 0 until width) {
            output[rowStart + column] = mobileGlassAveragePixel(alpha, red, green, blue, window)
            val leaving = input[rowStart + (column - radius).coerceAtLeast(0)]
            val enteringColumn = if (radius >= width - column - 1) width - 1 else column + radius + 1
            val entering = input[rowStart + enteringColumn]
            alpha += (entering ushr 24) - (leaving ushr 24)
            red += (entering ushr 16 and 255) - (leaving ushr 16 and 255)
            green += (entering ushr 8 and 255) - (leaving ushr 8 and 255)
            blue += (entering and 255) - (leaving and 255)
        }
    }
}

private fun blurMobileGlassVertical(
    input: IntArray,
    output: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    cancellation: CoroutineContext,
) {
    val window = radius.toLong() * 2L + 1L
    for (column in 0 until width) {
        cancellation.ensureActive()
        val first = input[column]
        val repeatedFirst = radius.toLong() + 1L
        var alpha = (first ushr 24) * repeatedFirst
        var red = (first ushr 16 and 255) * repeatedFirst
        var green = (first ushr 8 and 255) * repeatedFirst
        var blue = (first and 255) * repeatedFirst
        val visibleRadius = min(radius, height - 1)
        for (row in 1..visibleRadius) {
            val color = input[row * width + column]
            alpha += color ushr 24
            red += color ushr 16 and 255
            green += color ushr 8 and 255
            blue += color and 255
        }
        val repeatedLast = (radius - visibleRadius).toLong()
        val last = input[(height - 1) * width + column]
        alpha += (last ushr 24) * repeatedLast
        red += (last ushr 16 and 255) * repeatedLast
        green += (last ushr 8 and 255) * repeatedLast
        blue += (last and 255) * repeatedLast

        for (row in 0 until height) {
            output[row * width + column] = mobileGlassAveragePixel(alpha, red, green, blue, window)
            val leaving = input[(row - radius).coerceAtLeast(0) * width + column]
            val enteringRow = if (radius >= height - row - 1) height - 1 else row + radius + 1
            val entering = input[enteringRow * width + column]
            alpha += (entering ushr 24) - (leaving ushr 24)
            red += (entering ushr 16 and 255) - (leaving ushr 16 and 255)
            green += (entering ushr 8 and 255) - (leaving ushr 8 and 255)
            blue += (entering and 255) - (leaving and 255)
        }
    }
}

private fun mobileGlassAveragePixel(alpha: Long, red: Long, green: Long, blue: Long, window: Long): Int {
    val rounding = window / 2L
    return (((alpha + rounding) / window).toInt() shl 24) or
        (((red + rounding) / window).toInt() shl 16) or
        (((green + rounding) / window).toInt() shl 8) or
        ((blue + rounding) / window).toInt()
}
