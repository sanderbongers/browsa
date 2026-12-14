package rs.bonge.tvbrowser.browser

import android.annotation.SuppressLint
import android.content.Context
import android.view.KeyEvent
import android.view.WindowInsets
import android.webkit.WebView

/**
 * A WebView that offers the remote's D-pad keys to [onRemoteKey] before the keyboard app sees them, unless the
 * keyboard is showing. Once a field on the page has focus, the keyboard app takes these keys even while it is hidden,
 * and reopens itself.
 */
@SuppressLint("ViewConstructor") // Created only in code, never inflated.
class PageWebView(
    context: Context,
    private val onRemoteKey: (KeyEvent) -> Boolean,
) : WebView(context) {
    val keyboardShowing get() = rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true

    override fun dispatchKeyEventPreIme(event: KeyEvent): Boolean =
        (!keyboardShowing && event.isDpadKey() && onRemoteKey(event)) || super.dispatchKeyEventPreIme(event)
}

private fun KeyEvent.isDpadKey() =
    when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        -> true

        else -> false
    }
