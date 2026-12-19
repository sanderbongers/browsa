package rs.bonge.tvbrowser

import android.os.Build
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Presses a key of the remote on whatever has focus, [times] in a row. */
fun ComposeTestRule.press(
    key: Key,
    times: Int = 1,
) = repeat(times) { onRoot().performKeyInput { pressKey(key) } }

/**
 * Leaves touch mode, where buttons take no focus and a TV never is. The compose rule turns it on when it starts, so
 * this rule goes inside it, and what is tested is shown after both.
 */
class RemoteRule : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    override fun before() = instrumentation.setInTouchMode(false)

    override fun after() {
        // Before Android 13 there is no default to return to, so it goes back to what the compose rule set.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.resetInTouchMode()
        } else {
            instrumentation.setInTouchMode(true)
        }
    }
}
