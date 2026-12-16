package rs.bonge.tvbrowser

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * The way from the start screen to a page and back, with the app's own data, so only for an emulator. The page is a port
 * nothing listens on: whether it shows does not depend on the network.
 */
class MainActivityTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private lateinit var activity: MainActivity

    private fun search() = compose.onNodeWithText("Search or type a web address")

    private fun page(): WebView =
        activity.window.decorView
            .find()!!

    private fun View.find(): WebView? =
        this as? WebView ?: (this as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).find() }
        }

    private fun back() = compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun opensATypedAddressAndComesBack() {
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
        search().assertIsFocused()
        assertEquals(View.INVISIBLE, page().visibility)

        // The overlay opens with the field focused, and Back returns to the search field.
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).assertIsFocused()
        back()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        search().assertIsFocused()

        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).performTextInput("http://localhost:9/")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitUntil(5_000) { page().isShown && page().isFocused }
        compose.waitUntil(5_000) { compose.runOnUiThread { page().url } == "http://localhost:9/" }

        back()
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        compose.waitForIdle()
        search().assertIsFocused()
    }
}
