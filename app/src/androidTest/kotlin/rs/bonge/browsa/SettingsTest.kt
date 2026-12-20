package rs.bonge.browsa

import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/** Settings with the app's own data, so only for an emulator. */
class SettingsTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private fun openSettings(): ActivityScenario<MainActivity> {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithContentDescription("Settings").requestFocus()
        compose.press(Key.DirectionCenter)
        compose.onNodeWithText("Search engine").assertIsFocused()
        return scenario
    }

    private fun awaitText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    /** Chooses the engine [down] rows below the first, whichever was chosen before. */
    private fun chooseEngine(down: Int) {
        compose.press(Key.DirectionCenter)
        compose.press(Key.DirectionUp, times = 3)
        // The settings row behind the dialog can name the same engine.
        compose.onNode(hasText("DuckDuckGo") and isFocused()).assertExists()
        compose.press(Key.DirectionDown, times = down)
        compose.press(Key.DirectionCenter)
    }

    @Test
    fun theChosenSearchEngineIsKeptWhenTheAppOpensAgain() {
        val first = openSettings()
        chooseEngine(down = 2)
        awaitText("Kagi")
        compose.onNodeWithText("Search engine").assertIsFocused()
        first.close()

        openSettings()
        awaitText("Kagi")
        // As it was, for the tests that search.
        chooseEngine(down = 0)
        awaitText("DuckDuckGo")
    }

    @Test
    fun aboutOpensTheBundledLicencesAndBackReturnsStepByStep() {
        openSettings()
        compose.press(Key.DirectionDown, times = 4)
        compose.onNodeWithText("About").assertIsFocused()
        compose.press(Key.DirectionCenter)
        awaitFocus("GitHub")
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("Open source licences").assertIsFocused()
        compose.press(Key.DirectionCenter)
        awaitFocus("Inter")
        compose.press(Key.DirectionDown)
        compose.press(Key.DirectionCenter)
        awaitText("Apache License", substring = true)

        back()
        awaitFocus("Material Symbols")
        back()
        awaitFocus("Open source licences")
        back()
        awaitFocus("About")
    }

    private fun back() = InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

    private fun awaitFocus(text: String) =
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }

    private fun awaitText(
        text: String,
        substring: Boolean,
    ) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }
}
