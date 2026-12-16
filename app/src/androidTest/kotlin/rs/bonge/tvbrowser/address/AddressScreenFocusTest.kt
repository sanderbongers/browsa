package rs.bonge.tvbrowser.address

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import rs.bonge.tvbrowser.RemoteRule
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.press
import rs.bonge.tvbrowser.sites.siteOf
import java.io.IOException

/** The focus order of the address overlay with a remote, once the keyboard is closed (SPEC 5.4). */
class AddressScreenFocusTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private val events = mutableListOf<AddressEvent>()

    @Test
    fun movesFromTheFieldToTheSuggestionsAndTheVoiceButton() {
        val page = Suggestion.Page(siteOf("https://nos.nl/", "NOS"))
        val search = Suggestion.Search("nos journaal")
        compose.setContent {
            TvBrowserTheme {
                AddressScreen(
                    TextFieldState("nos"),
                    AddressState(listOf(page, search)),
                    { events += it },
                )
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused()
        field.performImeAction()
        compose.press(Key.DirectionDown)
        compose.press(Key.DirectionCenter)
        compose.press(Key.DirectionDown)
        compose.press(Key.DirectionCenter)
        assertEquals(
            listOf(AddressEvent.Submit, AddressEvent.Choose(page), AddressEvent.Choose(search)),
            events,
        )
        compose.press(Key.DirectionUp, times = 2)
        field.assertIsFocused()
        compose.press(Key.DirectionRight)
        compose.onNodeWithContentDescription("Voice search").assertIsFocused()
    }

    /** Here and not with the unit tests, because org.json is part of Android. */
    @Test
    fun readsWhatTheEnginesAnswer() {
        val google = """["nos",["nos","nos journaal",""],[],{"google:suggestsubtypes":[[512]]}]"""
        assertEquals(listOf("nos", "nos journaal"), parseSuggestions(google))
        assertEquals(emptyList<String>(), parseSuggestions("""["nos",[]]"""))
        assertEquals(listOf("nos"), parseSuggestions("""["nos",[null,{"a":1},7,"nos"]]"""))
        listOf("", "<html>", "{}", "[]", """["nos"]""").forEach {
            assertThrows(it, IOException::class.java) { parseSuggestions(it) }
        }
    }
}
