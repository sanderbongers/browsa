package rs.bonge.browsa

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import rs.bonge.browsa.data.DataModule
import rs.bonge.browsa.data.bookmarks.Bookmark
import rs.bonge.browsa.data.bookmarks.BookmarkDatabase
import rs.bonge.browsa.data.settings.LastPage
import rs.bonge.browsa.design.BrowsaTheme
import rs.bonge.browsa.sites.siteOf
import rs.bonge.browsa.start.StartEvent
import rs.bonge.browsa.start.StartScreen
import rs.bonge.browsa.start.StartState
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** SPEC 5.1, 5.3, 5.6 and 8.1. Uses an empty, disposable emulator install, like MainActivityTest. */
class BookmarkAcceptanceTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var database: BookmarkDatabase
    private val dao get() = database.bookmarks()
    private lateinit var server: ServerSocket
    private val origin get() = "http://127.0.0.1:${server.localPort}"
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity
    private lateinit var initial: List<Bookmark>

    @Before
    fun seed() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish")) { "Only run on a disposable Android emulator" }
        database = DataModule.bookmarkDatabase(instrumentation.targetContext)
        assertEquals("Requires an empty bookmark database", emptyList<Bookmark>(), saved())
        server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        socket.soTimeout = 2_000
                        val request =
                            socket
                                .getInputStream()
                                .bufferedReader()
                                .readLine()
                                .orEmpty()
                        val path = request.split(" ").getOrNull(1)
                        val headers = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write("$headers<title>Page $path</title><p>Hello".toByteArray())
                    }
                } catch (_: IOException) {
                    // The WebView or test closed the connection.
                }
            }
        }
        runBlocking {
            dao.add("$origin/first", "First", 1)
            dao.add("$origin/second", "My title", 2)
            dao.add("https://art.invalid/", "Third", 3)
        }
        initial = saved()
        assertEquals(listOf("First", "My title", "Third"), initial.map { it.title })
        launch()
        runBlocking { activity.settings.setLastPage(LastPage("$origin/new", "Previous")) }
        awaitText("Continue: Previous")
        search().assertIsFocused()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        if (::server.isInitialized) server.close()
        if (::initial.isInitialized) {
            val fixtures = initial.map { it.url } + "$origin/new"
            val remaining = saved().filter { it.url in fixtures }
            runBlocking { remaining.forEach { dao.remove(it.id) } }
        }
        if (::database.isInitialized) database.close()
    }

    private fun saved() = runBlocking { dao.observe().first() }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = it }
        awaitText("First")
    }

    private fun search() = compose.onNodeWithText("Search or type a web address")

    private fun awaitText(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun back() {
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun select() = compose.press(Key.DirectionCenter)

    /** Sent to the app itself: a keyboard that is still closing would take keys sent through the system. */
    private fun holdSelect() {
        val down = SystemClock.uptimeMillis()

        fun send(
            action: Int,
            repeat: Int,
            flags: Int = 0,
        ) {
            val event =
                KeyEvent(
                    down,
                    SystemClock.uptimeMillis(),
                    action,
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    repeat,
                    0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD,
                    0,
                    flags,
                    InputDevice.SOURCE_KEYBOARD,
                )
            compose.runOnUiThread { activity.dispatchKeyEvent(event) }
        }
        send(KeyEvent.ACTION_DOWN, 0)
        try {
            compose.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout().toLong() + 100)
            send(KeyEvent.ACTION_DOWN, 1, KeyEvent.FLAG_LONG_PRESS)
            compose.waitForIdle()
            send(KeyEvent.ACTION_DOWN, 2)
        } finally {
            send(KeyEvent.ACTION_UP, 0)
        }
        compose.waitForIdle()
    }

    private fun focusSecond() {
        compose.onNodeWithText("My title").requestFocus().assertIsFocused()
    }

    private fun awaitMenu() =
        compose.waitUntil(5_000) { compose.onNode(hasText("Open").and(isFocused())).isDisplayed() }

    private fun menu(label: String) {
        holdSelect()
        awaitMenu()
        val choices = listOf("Open", "Rename", "Move", "Remove")
        choices.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Open").assertIsFocused()
        compose.press(Key.DirectionDown, choices.indexOf(label))
        compose.onNodeWithText(label).assertIsFocused()
    }

    private fun waitForPage(path: String) {
        compose.waitUntil(10_000) {
            compose.runOnUiThread {
                val page = activity.currentFocus as? WebView
                page != null && page.isShown && page.url == origin + path && page.progress == 100 &&
                    page.title == "Page $path"
            }
        }
    }

    private fun bookmarkButton(filled: Boolean) {
        val label = if (filled) "Bookmarked" else "Bookmark"
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().size == 1 }
        val button = compose.onNodeWithContentDescription(label).assertIsFocused()
        val pixels = button.captureToImage().toPixelMap()
        // The focused button is light, the symbol dark. Only the filled symbol paints the centre.
        assertEquals("Filled bookmark", filled, pixels[pixels.width / 2, pixels.height / 2].luminance() < 0.5f)
    }

    private fun controls(path: String) {
        waitForPage(path)
        holdSelect()
        compose.onNodeWithText("Page $path").assertIsFocused()
        compose.press(Key.DirectionRight, 2)
    }

    @Test
    fun bookmarkAppendsOnceAndShowsTheFilledButtonAndNotice() {
        compose.onNodeWithText("Continue: Previous").requestFocus().assertIsFocused()
        select()
        controls("/new")
        bookmarkButton(filled = false)
        select()
        awaitText("Added to bookmarks")
        bookmarkButton(filled = true)
        val added = saved()
        assertEquals(initial, added.dropLast(1))
        assertEquals("$origin/new", added.last().url)
        assertEquals("Page /new", added.last().title)
        assertEquals(3, added.last().position)
        select()
        back()
        waitForPage("/new")
        back()
        search().assertIsFocused()
        compose.onNodeWithText("Continue: Page /new").requestFocus().assertIsFocused()
        compose.press(Key.DirectionRight, 4)
        compose.onNodeWithText("Page /new").assertIsFocused()
        assertEquals(added, saved())
    }

    @Test
    fun openActionLoadsTheRightPageAndBookmarkPreservesItsCustomNameAndPlace() {
        focusSecond()
        menu("Open")
        select()
        controls("/second")
        bookmarkButton(filled = true)
        select()
        bookmarkButton(filled = true)
        back()
        waitForPage("/second")
        back()
        awaitText("My title")
        assertEquals(initial, saved())
    }

    @Test
    fun holdingContinueOpensAMenuThatCanCloseThePageForGood() {
        fun lastPage() =
            runBlocking {
                activity.settings.settings
                    .first()
                    .lastPage
            }
        val tile = compose.onNodeWithText("Continue: Previous").requestFocus().assertIsFocused()
        holdSelect()
        awaitMenu()
        back()
        tile.assertIsFocused()
        select()
        waitForPage("/new")
        back()

        val loaded = compose.onNodeWithText("Continue: Page /new").requestFocus().assertIsFocused()
        holdSelect()
        awaitMenu()
        select()
        waitForPage("/new")
        back()
        loaded.requestFocus().assertIsFocused()
        holdSelect()
        awaitMenu()
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("Close page").assertIsFocused()
        select()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Continue", substring = true).fetchSemanticsNodes().isEmpty() &&
                lastPage() == null
        }
        search().assertIsFocused()
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                activity.window.decorView
                    .webView()
                    ?.url
            } == "about:blank"
        }
        assertEquals(null, lastPage())
        assertEquals(initial, saved())
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("First").assertIsFocused()
        select()
        waitForPage("/first")
        back()
        compose.onNodeWithText("Continue: Page /first").assertExists()
    }

    private fun View.webView(): WebView? =
        this as? WebView ?: (this as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).webView() }
        }

    @Test
    fun downRightAndSelectOpenTheFirstBookmark() {
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("Continue: Previous").assertIsFocused()
        compose.press(Key.DirectionRight)
        compose.onNodeWithText("First").assertIsFocused()
        select()
        waitForPage("/first")
        back()
        search().assertIsFocused()
        assertEquals(initial, saved())
    }

    @Test
    fun withoutContinueDownAndSelectOpenTheFirstBookmark() {
        // Other tests leave a last page in DataStore, so exercise the screen with an explicit initial state.
        val sites = initial.map { siteOf(it.url, it.title) }
        val events = mutableListOf<StartEvent>()
        scenario.onActivity { host ->
            host.setContent {
                BrowsaTheme { StartScreen(StartState(bookmarks = sites), { events += it }) }
            }
        }
        search().assertIsFocused()
        compose.onNodeWithText("Continue: Previous").assertDoesNotExist()
        compose.press(Key.DirectionDown)
        compose.onNodeWithText("First").assertIsFocused()
        select()
        compose.waitForIdle()
        assertEquals(listOf(StartEvent.Open(sites.first())), events)
    }

    @Test
    fun aStoredSiteIconAppearsOnItsOwnTile() {
        val icon = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        icon.eraseColor(Color.MAGENTA)
        runBlocking { activity.icons.Visit("art.invalid").favicon(icon) }

        fun magenta(title: String): Boolean {
            val pixels = compose.onNodeWithText(title).captureToImage().toPixelMap()
            val sample = pixels[pixels.width / 2, pixels.height / 3]
            return sample.red > 0.9f && sample.blue > 0.9f && sample.green < 0.1f
        }

        compose.waitUntil(5_000) { magenta("Third") }
        assertTrue("Another domain must not use this icon", !magenta("First"))
    }

    @Test
    fun cancellingTheMenuAndRenameRestoresFocusAndOnlySavingChangesTheTitle() {
        focusSecond()
        menu("Remove")
        back()
        compose.onNodeWithText("My title").assertIsFocused()
        assertEquals(initial, saved())

        val field = compose.onNode(hasSetTextAction())
        menu("Rename")
        select()
        field.assertIsFocused().assert(hasText("My title")).performTextReplacement("Discard")
        compose.onNodeWithText("Cancel").requestFocus()
        select()
        compose.onNodeWithText("My title").assertIsFocused()
        assertEquals(initial, saved())

        menu("Rename")
        select()
        field.assertIsFocused().assert(hasText("My title")).performTextReplacement("Keep")
        field.performImeAction()
        awaitText("Keep")
        compose.onNodeWithText("Keep").assertIsFocused()
        assertEquals(initial.map { if (it == initial[1]) it.copy(title = "Keep") else it }, saved())
    }

    @Test
    fun backDiscardsTheDraftAndReopeningRenameStartsWithTheSavedTitle() {
        focusSecond()
        menu("Rename")
        select()
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().assert(hasText("My title")).performTextReplacement("Discard")
        back()
        field.assertDoesNotExist()
        compose.onNodeWithText("My title").assertIsFocused()
        menu("Rename")
        select()
        field.assertIsFocused().assert(hasText("My title"))
        assertEquals(initial, saved())
    }

    @Test
    fun savingAStaleRenamePreservesTheNewerTitle() {
        focusSecond()
        menu("Rename")
        select()
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().assert(hasText("My title")).performTextReplacement("My draft")
        runBlocking { dao.rename(initial[1].id, "Newer title") }
        val expected = listOf(initial[0], initial[1].copy(title = "Newer title"), initial[2])
        assertEquals(expected, saved())
        field.assert(hasText("My draft")).performImeAction()
        awaitText("Couldn’t save bookmark changes")
        awaitText("Newer title")
        assertOrder("First", "Newer title", "Third")
        assertEquals(expected, saved())
    }

    private fun assertOrder(vararg titles: String) {
        val left = titles.map { compose.onNodeWithText(it).fetchSemanticsNode() }.map { it.boundsInRoot.left }
        assertTrue("Expected ${titles.toList()} in that order, got $left", left.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun backDiscardsPreviewAndSelectCommitsOnlyTheIntendedMove() {
        focusSecond()
        menu("Move")
        select()
        compose.press(Key.DirectionLeft, 2)
        compose.onNodeWithText("My title").assertIsFocused()
        assertOrder("Continue: Previous", "My title", "First", "Third")
        assertEquals(initial, saved())
        back()
        compose.onNodeWithText("My title").assertIsFocused()
        assertOrder("First", "My title", "Third")
        assertEquals(initial, saved())

        menu("Move")
        select()
        compose.press(Key.DirectionRight, 2)
        assertOrder("First", "Third", "My title")
        compose.onNodeWithText("My title").assertIsFocused()
        assertEquals(initial, saved())
        select()
        val expected = listOf(initial[0], initial[2].copy(position = 1), initial[1].copy(position = 2))
        compose.waitUntil(5_000) { saved() == expected }
        compose.onNodeWithText("My title").assertIsFocused()
        scenario.close()
        launch()
        assertOrder("First", "Third", "My title")
        assertEquals(expected, saved())
    }

    @Test
    fun leavingDuringAMoveKeepsTheOriginalOrder() {
        focusSecond()
        menu("Move")
        select()
        compose.press(Key.DirectionRight)
        assertOrder("First", "Third", "My title")
        scenario.close()
        launch()
        assertOrder("First", "My title", "Third")
        assertEquals(initial, saved())
    }

    @Test
    fun cancelledSelectAndUnmatchedReleaseLeaveTheTileLifted() {
        focusSecond()
        menu("Move")
        select()
        compose.press(Key.DirectionRight)
        assertOrder("First", "Third", "My title")
        val press = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        val release = KeyEvent.changeAction(press, KeyEvent.ACTION_UP)
        scenario.onActivity {
            it.dispatchKeyEvent(press)
            it.dispatchKeyEvent(KeyEvent.changeFlags(release, KeyEvent.FLAG_CANCELED))
            it.dispatchKeyEvent(release)
        }
        compose.press(Key.DirectionLeft)
        compose.onNodeWithText("My title").assertIsFocused()
        assertOrder("First", "My title", "Third")
        compose.press(Key.DirectionLeft)
        assertOrder("My title", "First", "Third")
        assertEquals(initial, saved())
        val valid = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        scenario.onActivity {
            it.dispatchKeyEvent(valid)
            it.dispatchKeyEvent(KeyEvent.changeAction(valid, KeyEvent.ACTION_UP))
        }
        val expected = listOf(initial[1].copy(position = 0), initial[0].copy(position = 1), initial[2])
        compose.waitUntil(5_000) { saved() == expected }
    }

    @Test
    fun removeClosesOnlyTheSelectedGap() {
        focusSecond()
        menu("Remove")
        select()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("My title").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Remove").assertDoesNotExist()
        assertOrder("Continue: Previous", "First", "Third")
        search().assertIsFocused()
        assertEquals(listOf(initial[0], initial[2].copy(position = 1)), saved())
        compose.mainClock.advanceTimeBy(500)
        search().assertIsFocused()
    }

    @Test
    fun staleRemoveCannotDeleteTheBookmarkThatReplacedItsTarget() {
        focusSecond()
        menu("Remove")
        // A separate writer removes the target before the user's Select reaches the app.
        runBlocking { dao.remove(initial[1].id) }
        val survivors = listOf(initial[0], initial[2].copy(position = 1))
        assertEquals(survivors, saved())
        compose.onNodeWithText("Remove").assertIsFocused()
        select()
        awaitText("Couldn’t save bookmark changes")
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("My title").fetchSemanticsNodes().isEmpty() }
        assertOrder("Continue: Previous", "First", "Third")
        assertEquals(survivors, saved())
        scenario.close()
        launch()
        assertOrder("First", "Third")
        assertEquals(survivors, saved())
    }
}
