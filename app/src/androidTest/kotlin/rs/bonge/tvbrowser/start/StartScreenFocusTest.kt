package rs.bonge.tvbrowser.start

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import rs.bonge.tvbrowser.RemoteRule
import rs.bonge.tvbrowser.address.AddressScreen
import rs.bonge.tvbrowser.address.AddressState
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.press
import rs.bonge.tvbrowser.sites.siteOf

/** The focus order of the start screen with a remote (SPEC 5.1). */
class StartScreenFocusTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private val site = siteOf("https://nos.nl/", "NOS")
    private var state by mutableStateOf(StartState(loading = true))
    private val events = mutableListOf<StartEvent>()

    private fun show() = compose.setContent { TvBrowserTheme { StartScreen(state, { events += it }) } }

    private fun search() = compose.onNodeWithText("Search or type a web address")

    @Test
    fun searchKeepsFocusWhenTheTilesAppear() {
        show()
        search().assertIsFocused()
        state = StartState(continueWith = site, bookmarks = listOf(siteOf("https://bnr.nl/", "BNR")))
        compose.waitForIdle()
        search().assertIsFocused()
    }

    @Test
    fun movesAlongTheTopRowAndTheTiles() {
        state = StartState(continueWith = site, bookmarks = listOf(siteOf("https://bnr.nl/", "BNR")))
        show()
        compose.press(Key.DirectionRight)
        compose.onNodeWithContentDescription("Voice search").assertIsFocused()
        compose.press(Key.DirectionRight)
        compose.onNodeWithContentDescription("History").assertIsFocused()
        compose.press(Key.DirectionRight)
        compose.onNodeWithContentDescription("Settings").assertIsFocused()
        compose.press(Key.DirectionLeft, times = 3)
        search().assertIsFocused()
        compose.press(Key.DirectionCenter)
        compose.press(Key.DirectionDown)
        compose.press(Key.DirectionLeft, times = 2)
        compose.press(Key.DirectionCenter)
        compose.press(Key.DirectionRight)
        compose.press(Key.DirectionCenter)
        assertEquals(
            listOf(StartEvent.Search, StartEvent.Continue, StartEvent.Open(siteOf("https://bnr.nl/", "BNR"))),
            events,
        )
    }

    @Test
    fun returnsToTheRowAfterScrollingBeyondTheFirstTile() {
        state = StartState(bookmarks = (1..15).map { siteOf("https://test.invalid/$it", "Tile $it") })
        show()
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("Tile 1").assertIsFocused()
        compose.press(Key.DirectionRight, times = 14)
        compose.onNodeWithText("Tile 15").assertIsFocused()
        compose.press(Key.DirectionUp)
        compose.press(Key.DirectionLeft, times = 3)
        search().assertIsFocused()
        compose.press(Key.DirectionDown)
        compose.press(Key.DirectionCenter)
        assertTrue(events.single() is StartEvent.Open)
    }

    @Test
    fun takesNoFocusWhileTheOverlayIsOpenAndGivesItBackToSearch() {
        state = StartState(bookmarks = listOf(site))
        compose.setContent {
            TvBrowserTheme {
                StartScreen(state, { events += it })
                if (state.editing) AddressScreen(remember { TextFieldState() }, AddressState(), {}, fromStart = true)
            }
        }
        state = state.copy(covered = true, editing = true)
        compose.onNode(hasSetTextAction()).assertIsFocused()
        listOf(Key.DirectionDown, Key.DirectionRight, Key.DirectionRight, Key.DirectionDown, Key.DirectionUp).forEach {
            compose.press(it)
            compose.press(Key.DirectionCenter)
        }
        assertEquals(emptyList<StartEvent>(), events)
        state = state.copy(covered = false, editing = false)
        search().assertIsFocused()
    }
}
