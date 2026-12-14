package rs.bonge.tvbrowser.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.zIndex
import rs.bonge.tvbrowser.design.Motion

/** How a component is drawn. Live components derive it from focus, the catalogue sets it. */
enum class Look { Resting, Focused, Disabled }

/** The look of a live component: disabled, focused or resting. */
@Composable
fun lookOf(
    source: InteractionSource,
    enabled: Boolean,
): Look {
    val focused by source.collectIsFocusedAsState()
    return when {
        !enabled -> Look.Disabled
        focused -> Look.Focused
        else -> Look.Resting
    }
}

/** Scales a component up while it has focus, with the focus spring of SPEC 6.8. */
@Composable
internal fun Modifier.focusScale(
    look: Look,
    scale: Float,
): Modifier {
    val current by animateFloatAsState(if (look == Look.Focused) scale else 1f, Motion.focus(), label = "focus scale")
    // Drawn above its siblings while focused, so the grown element is not covered by its neighbours.
    return zIndex(if (look == Look.Focused) 1f else 0f).graphicsLayer {
        scaleX = current
        scaleY = current
    }
}

/** The direction of the last D-pad press, which tiles lean their highlight towards (SPEC 6.6). */
class DpadDirection {
    var last by mutableStateOf(Offset.Zero)
        private set

    fun record(key: Key) {
        last =
            when (key) {
                Key.DirectionLeft -> Offset(-1f, 0f)
                Key.DirectionRight -> Offset(1f, 0f)
                Key.DirectionUp -> Offset(0f, -1f)
                Key.DirectionDown -> Offset(0f, 1f)
                else -> last
            }
    }
}

val LocalDpadDirection = compositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

/** Records D-pad presses inside this element for [LocalDpadDirection]. */
fun Modifier.trackDirection(direction: DpadDirection): Modifier =
    onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) direction.record(it.key)
        false
    }

/** Keeps focus out of this element while a dialog or panel is open over it, so the D-pad stays in the dialog. */
fun Modifier.inert(blocked: Boolean): Modifier =
    if (blocked) focusProperties { onEnter = { cancelFocusChange() } }.focusGroup() else this

/** Moves focus to this requester's element and says whether it could: not when the element is not shown. */
fun FocusRequester.tryFocus(): Boolean =
    try {
        requestFocus()
    } catch (_: IllegalStateException) {
        false
    }

/**
 * Returns focus to where a panel or dialog came from when it closes: [open] is what is open, or null, and [onClose]
 * moves focus for what was open last.
 */
@Composable
fun <T : Any> ReturnFocus(
    open: T?,
    onClose: (T) -> Unit,
) {
    val last = remember { arrayOfNulls<Any>(1) }
    LaunchedEffect(open) {
        @Suppress("UNCHECKED_CAST")
        val closed = last[0] as T?
        last[0] = open
        if (open == null && closed != null) onClose(closed)
    }
}
