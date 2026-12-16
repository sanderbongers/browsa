package rs.bonge.tvbrowser.browser

import android.view.KeyEvent

/** The Select keys: the centre of the D-pad on a remote, Enter on a keyboard. */
fun KeyEvent.isSelect() =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

/**
 * Tells a short press of Select from a long one. On a page both are held back: a short press reaches [onShortPress]
 * when the key is released. Over the page a short press goes to what has focus. A long press reaches [onLongPress],
 * and the rest of it reaches nothing, whatever it opened or closed.
 */
class SelectKey(
    private val onShortPress: () -> Unit,
    private val onLongPress: () -> Unit,
) {
    private var pressed = false
    private var longPressed = false

    /** Forgets a press whose release may never arrive here. */
    fun reset() {
        pressed = false
        longPressed = false
    }

    /** Returns whether the key is used up here. [onPage] is whether the page would get it otherwise. */
    fun handle(
        event: KeyEvent,
        onPage: Boolean,
    ): Boolean {
        val held = longPressed
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    pressed = onPage
                    longPressed = false
                    return onPage
                } else if (event.isLongPress && !longPressed) {
                    longPressed = true
                    onLongPress()
                    return true
                }
            }

            KeyEvent.ACTION_UP -> {
                if (pressed && !longPressed && !event.isCanceled) onShortPress()
                reset()
            }
        }
        return onPage || held
    }
}
