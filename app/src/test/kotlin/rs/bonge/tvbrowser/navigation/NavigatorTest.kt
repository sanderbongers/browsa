package rs.bonge.tvbrowser.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Back closes or leaves, in the order of SPEC 4.3. */
class NavigatorTest {
    private val start = listOf(Screen.Start)
    private val page = listOf(Screen.Start, Screen.Browsing)

    private val navigator = Navigator()

    // The pages behind the one that shows.
    private var history = 0

    private fun back() = navigator.back { (history > 0).also { if (it) history-- } }

    @Test
    fun goesBackThroughThePagesToTheStartScreen() {
        navigator.showPage()
        history = 2
        back()
        back()
        assertEquals(0, history)
        assertEquals(page, navigator.backStack)
        back()
        assertEquals(start, navigator.backStack)
        back()
        assertEquals(start, navigator.backStack)
    }

    @Test
    fun closesTheControlsBeforeGoingBackInThePage() {
        navigator.showPage()
        history = 1
        navigator.toggleControls()
        assertTrue(navigator.controls)
        assertFalse(navigator.inFront(Screen.Browsing))
        back()
        assertFalse(navigator.controls)
        assertEquals(1, history)
        assertTrue(navigator.inFront(Screen.Browsing))
    }

    @Test
    fun closesTheAddressOverlayToWhereItWasOpened() {
        navigator.type()
        back()
        assertNull(navigator.typing)
        assertEquals(start, navigator.backStack)

        navigator.showPage()
        history = 1
        navigator.toggleControls()
        navigator.type("https://nos.nl/")
        assertFalse(navigator.controls)
        back()
        assertNull(navigator.typing)
        assertEquals(1, history)
        assertTrue(navigator.inFront(Screen.Browsing))
    }

    @Test
    fun returnsFromHistoryToThePageWithoutTouchingIt() {
        navigator.showPage()
        history = 1
        navigator.toggleControls()
        navigator.show(Screen.History)
        navigator.show(Screen.History)
        back()
        assertEquals(1, history)
        assertTrue(navigator.inFront(Screen.Browsing))
    }

    @Test
    fun opensTheControlsOnlyOverThePage() {
        navigator.toggleControls()
        assertFalse(navigator.controls)
        navigator.showPage()
        navigator.type("https://nos.nl/")
        navigator.toggleControls()
        assertFalse(navigator.controls)
    }
}
