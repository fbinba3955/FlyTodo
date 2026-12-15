package com.flytodo.android.core.designsystem.flymby

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.layout.LayoutCoordinates

private const val MOBILE_GLASS_COORDINATE_BASIS = 100f

/** 复用自 Flymby Android：将源层局部像素映射到目标绘制局部像素。 */
internal fun mobileGlassSourceToTarget(
    source: LayoutCoordinates,
    target: LayoutCoordinates,
    matrix: Matrix,
): Boolean {
    matrix.reset()
    if (!source.isAttached || !target.isAttached || matrix.values.size < 16) return false

    return try {
        val sourceOriginOnScreen = source.localToScreen(Offset.Zero)
        val sourceXOnScreen = source.localToScreen(Offset(MOBILE_GLASS_COORDINATE_BASIS, 0f))
        val sourceYOnScreen = source.localToScreen(Offset(0f, MOBILE_GLASS_COORDINATE_BASIS))
        if (!sourceOriginOnScreen.isMobileGlassFinite() || !sourceXOnScreen.isMobileGlassFinite() ||
            !sourceYOnScreen.isMobileGlassFinite()
        ) return false

        val targetOrigin = target.screenToLocal(sourceOriginOnScreen)
        val targetX = target.screenToLocal(sourceXOnScreen)
        val targetY = target.screenToLocal(sourceYOnScreen)
        if (!targetOrigin.isMobileGlassFinite() || !targetX.isMobileGlassFinite() ||
            !targetY.isMobileGlassFinite() || !source.isAttached || !target.isAttached
        ) return false

        val xBasis = (targetX - targetOrigin) / MOBILE_GLASS_COORDINATE_BASIS
        val yBasis = (targetY - targetOrigin) / MOBILE_GLASS_COORDINATE_BASIS
        val determinant = xBasis.x * yBasis.y - xBasis.y * yBasis.x
        if (!xBasis.isMobileGlassFinite() || !yBasis.isMobileGlassFinite() ||
            !determinant.isFinite() || determinant == 0f
        ) return false

        matrix[0, 0] = xBasis.x
        matrix[0, 1] = xBasis.y
        matrix[1, 0] = yBasis.x
        matrix[1, 1] = yBasis.y
        matrix[3, 0] = targetOrigin.x
        matrix[3, 1] = targetOrigin.y
        true
    } catch (_: IllegalStateException) {
        matrix.reset()
        false
    }
}

private fun Offset.isMobileGlassFinite(): Boolean = x.isFinite() && y.isFinite()
