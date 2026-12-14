package rs.bonge.tvbrowser.browser

import android.view.KeyEvent

/** The keys that click what has focus: the centre of the D-pad on a remote, Enter on a keyboard. */
fun KeyEvent.isSelect() =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

/**
 * Holds Select back from the page: a short press reaches [onShortPress] when the key is released, and a long press
 * reaches only [onLongPress].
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

    fun handle(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    pressed = true
                    longPressed = false
                } else if (event.isLongPress && !longPressed) {
                    longPressed = true
                    onLongPress()
                }
            }

            KeyEvent.ACTION_UP -> {
                if (pressed && !longPressed && !event.isCanceled) onShortPress()
                pressed = false
            }
        }
        return true
    }
}
