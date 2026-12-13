package rs.bonge.tvbrowser.browser

import android.view.KeyEvent

/** The keys that click what has focus: the centre of the D-pad on a remote, Enter on a keyboard. */
fun KeyEvent.isSelect() =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

/**
 * Holds Select back from the page: a short press reaches the page when the key is released, and a long press reaches
 * only [onLongPress].
 */
class SelectKey(
    private val onShortPress: (down: KeyEvent, up: KeyEvent) -> Unit,
    private val onLongPress: () -> Unit,
) {
    private var down: KeyEvent? = null
    private var longPressed = false

    fun handle(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    down = KeyEvent(event)
                    longPressed = false
                } else if (event.isLongPress && !longPressed) {
                    longPressed = true
                    onLongPress()
                }
            }

            KeyEvent.ACTION_UP -> {
                val pressed = down
                down = null
                if (pressed != null && !longPressed && !event.isCanceled) onShortPress(pressed, KeyEvent(event))
            }
        }
        return true
    }
}
