package com.flytodo.android.core.designsystem.flymby

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.flow.MutableStateFlow

internal data class MobileGlassSourceFrame(
    val session: Long,
    val geometry: Long,
    val revision: Long,
    val size: IntSize,
)

private data class MobileGlassSourceValidity(val session: Long, val geometry: Long, val size: IntSize)

/** 复用自 Flymby Android：玻璃正文绘制层采样源。 */
class MobileGlassBlurSource(val layer: GraphicsLayer) {
    internal val frames = MutableStateFlow<MobileGlassSourceFrame?>(null)
    internal var coordinates: LayoutCoordinates? = null
        private set

    private var owner: Any? = null
    private var session = 0L
    private var geometry = 0L
    private var revision = 0L
    private var measuredSize = IntSize.Zero
    private var recorded = false
    private var validity by mutableStateOf<MobileGlassSourceValidity?>(null)

    internal fun attach(newOwner: Any) {
        owner = newOwner
        session += 1L
        geometry += 1L
        measuredSize = IntSize.Zero
        coordinates = null
        recorded = false
        validity = null
        frames.value = null
    }

    internal fun detach(previousOwner: Any) {
        if (owner !== previousOwner) return
        owner = null
        session += 1L
        coordinates = null
        recorded = false
        validity = null
        frames.value = null
    }

    internal fun resize(currentOwner: Any, size: IntSize) {
        if (owner !== currentOwner || measuredSize == size) return
        measuredSize = size
        geometry += 1L
        recorded = false
        validity = null
        frames.value = null
    }

    internal fun place(currentOwner: Any, position: LayoutCoordinates) {
        if (owner !== currentOwner) return
        resize(currentOwner, position.size)
        coordinates = position
    }

    internal fun canRecord(currentOwner: Any): Boolean = owner === currentOwner &&
        coordinates?.isAttached == true && !layer.isReleased &&
        measuredSize.width > 0 && measuredSize.height > 0

    internal fun recorded(currentOwner: Any) {
        if (!canRecord(currentOwner) || layer.size != measuredSize) return
        recorded = true
        publishFrame()
        validity = MobileGlassSourceValidity(session, geometry, measuredSize)
    }

    internal fun drawn(currentOwner: Any) {
        if (!recorded || !canRecord(currentOwner) || layer.size != measuredSize) return
        publishFrame()
    }

    internal fun isCurrent(frame: MobileGlassSourceFrame): Boolean {
        val current = validity ?: return false
        return owner != null && recorded && coordinates?.isAttached == true && !layer.isReleased &&
            frame.session == current.session && frame.geometry == current.geometry &&
            frame.size == current.size && frame.size == measuredSize && layer.size == frame.size
    }

    internal fun currentFrame(): MobileGlassSourceFrame? {
        val current = validity ?: return null
        return frames.value?.takeIf {
            it.session == current.session && it.geometry == current.geometry &&
                it.size == current.size && isCurrent(it)
        }
    }

    private fun publishFrame() {
        revision += 1L
        frames.value = MobileGlassSourceFrame(session, geometry, revision, measuredSize)
    }
}

data class MobileGlassCaptureParams(
    val source: MobileGlassBlurSource,
    val view: View,
    val onPosition: (Offset) -> Unit,
)

fun mobileGlassCaptureModifier(params: MobileGlassCaptureParams): Modifier = Modifier
    .graphicsLayer()
    .then(MobileGlassCaptureElement(params))

private data class MobileGlassCaptureElement(val params: MobileGlassCaptureParams) :
    ModifierNodeElement<MobileGlassCaptureNode>() {
    override fun create(): MobileGlassCaptureNode = MobileGlassCaptureNode(params)
    override fun update(node: MobileGlassCaptureNode) = node.update(params)
    override fun InspectorInfo.inspectableProperties() {
        name = "mobileGlassCapture"
    }
}

private class MobileGlassCaptureNode(private var params: MobileGlassCaptureParams) :
    Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    private var observer: ViewTreeObserver? = null
    private var latestCoordinates: LayoutCoordinates? = null
    private var latestSize = IntSize.Zero
    private val drawListener = ViewTreeObserver.OnDrawListener {
        if (isAttached && params.source.canRecord(this)) {
            publishPosition()
            params.source.drawn(this)
        }
    }

    override fun onAttach() {
        params.source.attach(this)
        addDrawListener()
    }

    override fun onDetach() {
        removeDrawListener()
        params.source.detach(this)
        latestCoordinates = null
        latestSize = IntSize.Zero
    }

    fun update(next: MobileGlassCaptureParams) {
        val changedSource = params.source !== next.source || params.view !== next.view
        if (isAttached && changedSource) {
            removeDrawListener()
            params.source.detach(this)
        }
        params = next
        if (isAttached && changedSource) {
            params.source.attach(this)
            params.source.resize(this, latestSize)
            latestCoordinates?.takeIf { it.isAttached }?.let { params.source.place(this, it) }
            addDrawListener()
        }
    }

    override fun onRemeasured(size: IntSize) {
        latestSize = size
        params.source.resize(this, size)
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        latestCoordinates = coordinates
        params.source.place(this, coordinates)
        publishPosition()
    }

    override fun ContentDrawScope.draw() {
        if (!params.source.canRecord(this@MobileGlassCaptureNode)) {
            drawContent()
            return
        }
        params.source.layer.record { this@draw.drawContent() }
        params.source.recorded(this@MobileGlassCaptureNode)
        drawLayer(params.source.layer)
    }

    private fun addDrawListener() {
        val current = params.view.viewTreeObserver
        if (!current.isAlive) return
        observer = current
        current.addOnDrawListener(drawListener)
    }

    private fun removeDrawListener() {
        val current = observer?.takeIf { it.isAlive } ?: params.view.viewTreeObserver.takeIf { it.isAlive }
        current?.removeOnDrawListener(drawListener)
        observer = null
    }

    private fun publishPosition() {
        val position = latestCoordinates?.takeIf { it.isAttached } ?: return
        if (!params.source.canRecord(this)) return
        val screenPosition = position.localToScreen(Offset.Zero)
        if (screenPosition.x.isFinite() && screenPosition.y.isFinite()) {
            params.onPosition(screenPosition)
            return
        }
        val screen = IntArray(2)
        val window = IntArray(2)
        params.view.getLocationOnScreen(screen)
        params.view.getLocationInWindow(window)
        params.onPosition(
            position.positionInWindow() +
                Offset((screen[0] - window[0]).toFloat(), (screen[1] - window[1]).toFloat()),
        )
    }
}
