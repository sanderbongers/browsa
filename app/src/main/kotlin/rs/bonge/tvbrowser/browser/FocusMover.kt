package rs.bonge.tvbrowser.browser

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import rs.bonge.tvbrowser.BuildConfig

private const val HOLD_DELAY_MS = 400L
private const val REPEAT_MS = 80L

/** The focus model of SPEC 4.2: the D-pad moves a highlight that the injected script (page.js) keeps in the page. */
class FocusMover(
    private val host: BrowserHost,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var held: String? = null

    // Tells a hold's own steps from those of an earlier hold whose page answered late.
    private var hold = 0
    private val repeat = Runnable { step() }

    fun handle(event: KeyEvent): Boolean {
        val direction =
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> "up"
                KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                KeyEvent.KEYCODE_DPAD_LEFT -> "left"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "right"
                else -> return false
            }
        // Holding moves on by itself, as the key repeats do not reach the app at the same rate on every remote.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            release()
            held = direction
            hold++
            move(direction)
            handler.postDelayed(repeat, HOLD_DELAY_MS)
        } else if (event.action == KeyEvent.ACTION_UP && direction == held) {
            release()
        }
        return true
    }

    fun release() {
        held = null
        handler.removeCallbacks(repeat)
    }

    /** Taps the highlighted element, so fields open the keyboard as they do for a finger. */
    fun activate() {
        val view = host.webView
        view.evaluateJavascript("window.tvBrowserFocus?.target()") { result ->
            val at = result.removeSurrounding("[", "]").split(",").mapNotNull { it.trim().toFloatOrNull() }
            if (at.size == 2 && view === host.webView) view.tapAt(Offset(at[0] * view.width, at[1] * view.height))
        }
    }

    private fun step() {
        val direction = held ?: return
        // A key's release goes to the keyboard app once it shows, so the hold ends there.
        if (!host.acceptsPageKeys || host.webView.keyboardShowing) return release()
        val current = hold
        move(direction) { if (hold == current && held == direction) handler.postDelayed(repeat, REPEAT_MS) }
    }

    // The next step of a hold waits for this one, so a slow page is not sent moves faster than it makes them.
    private fun move(
        direction: String,
        then: () -> Unit = {},
    ) {
        host.webView.evaluateJavascript("window.tvBrowserFocus?.move('$direction')") { result ->
            if (BuildConfig.DEBUG) Log.d(TAG, "Focus $direction: $result")
            then()
        }
    }
}
