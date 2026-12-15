package com.flytodo.android.core.designsystem.flymby

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 复用自 Flymby Android：统一按压缩放规格（100ms 缩至 0.97，160ms 恢复）。 */
data class MobilePressFeedback(
    val pressedScale: Float = 0.97f,
    val pressDurationMs: Int = 100,
    val releaseDurationMs: Int = 160,
)

@Composable
internal fun mobilePressScaleModifier(
    modifier: Modifier,
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    feedback: MobilePressFeedback = MobilePressFeedback(),
): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, enabled, feedback) {
        scale.snapTo(1f)
        if (!enabled) return@LaunchedEffect
        val activePresses = mutableSetOf<PressInteraction.Press>()
        var animation: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    activePresses.add(interaction)
                    animation?.cancel()
                    animation = launch { scale.animateTo(feedback.pressedScale, tween(feedback.pressDurationMs)) }
                }
                is PressInteraction.Release -> {
                    activePresses.remove(interaction.press)
                    if (activePresses.isEmpty()) {
                        val pressAnimation = animation
                        animation = launch {
                            pressAnimation?.join()
                            scale.animateTo(1f, tween(feedback.releaseDurationMs))
                        }
                    }
                }
                is PressInteraction.Cancel -> {
                    activePresses.remove(interaction.press)
                    if (activePresses.isEmpty()) {
                        animation?.cancel()
                        animation = launch { scale.animateTo(1f, tween(feedback.releaseDurationMs)) }
                    }
                }
            }
        }
    }
    return Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.then(modifier)
}

/** 复用自 Flymby Android：以按压缩放替代水波纹涟漪。 */
fun Modifier.flymbyClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressFeedback: MobilePressFeedback = MobilePressFeedback(),
    onClick: () -> Unit,
): Modifier = Modifier.composed {
    val interactionSource = remember { MutableInteractionSource() }
    mobilePressScaleModifier(this@flymbyClickable, interactionSource, enabled, pressFeedback).foundationClickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}
