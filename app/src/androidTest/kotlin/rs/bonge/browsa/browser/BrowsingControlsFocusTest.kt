package rs.bonge.browsa.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import rs.bonge.browsa.RemoteRule
import rs.bonge.browsa.design.BrowsaTheme
import rs.bonge.browsa.press
import rs.bonge.browsa.sites.siteOf

/** The focus order of the browsing controls, also while the page under them changes (SPEC 5.3). */
class BrowsingControlsFocusTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private val events = mutableListOf<BrowsingEvent>()
    private var page by mutableStateOf(PageInfo(siteOf("https://nos.nl/", "NOS")))

    private var choosing by mutableStateOf(false)

    private fun show() =
        compose.setContent {
            BrowsaTheme {
                BrowsingChrome(
                    BrowsingState(page, showControls = true, choosingTextSize = choosing),
                    onEvent = { events += it },
                )
            }
        }

    private fun button(label: String) = compose.onNodeWithContentDescription(label)

    @Test
    fun movesFromTheAddressPastTheButtonsThatCanBeUsed() {
        show()
        compose.onNodeWithText("NOS").assertIsFocused()
        repeat(7) {
            compose.press(Key.DirectionCenter)
            compose.press(Key.DirectionRight)
        }
        assertEquals(
            listOf(
                BrowsingEvent.OpenAddress,
                BrowsingEvent.Reload,
                BrowsingEvent.AddBookmark,
                BrowsingEvent.TextSize,
                BrowsingEvent.Home,
                BrowsingEvent.History,
                BrowsingEvent.Settings,
            ),
            events,
        )
        button("Settings").assertIsFocused()
    }

    @Test
    fun keepsFocusWhenThePageFinishesLoading() {
        page = page.copy(loading = true)
        show()
        compose.press(Key.DirectionRight)
        button("Stop").assertIsFocused()
        page = page.copy(loading = false)
        button("Reload").assertIsFocused()
    }

    @Test
    fun returnsToTheAddressWhenTheFocusedButtonCanNoLongerBeUsed() {
        page = page.copy(canGoForward = true)
        show()
        compose.press(Key.DirectionRight)
        button("Forward").assertIsFocused()
        page = page.copy(canGoForward = false)
        compose.onNodeWithText("NOS").assertIsFocused()
    }

    @Test
    fun theTextSizeMenuKeepsFocusAndGivesItBackToItsButton() {
        show()
        button("Text size").requestFocus()
        choosing = true
        compose.onNodeWithText("100%").assertIsFocused()
        compose.press(Key.DirectionUp)
        compose.onNodeWithText("100%").assertIsFocused()
        compose.press(Key.DirectionDown, times = 2)
        compose.press(Key.DirectionCenter)
        compose.press(Key.DirectionLeft)
        compose.onNodeWithText("150%").assertIsFocused()
        assertEquals(listOf(BrowsingEvent.SetTextSize(150)), events)
        choosing = false
        button("Text size").assertIsFocused()
        compose.press(Key.DirectionDown)
        assertEquals(BrowsingEvent.CloseControls, events.last())
    }
}
