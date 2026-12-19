package rs.bonge.browsa

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import rs.bonge.browsa.data.DataModule
import rs.bonge.browsa.data.bookmarks.BookmarkDatabase
import rs.bonge.browsa.data.history.HistoryDatabase
import rs.bonge.browsa.data.history.HistoryEntry
import rs.bonge.browsa.data.settings.LastPage
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.concurrent.thread

/** SPEC 2.14, 4.3, 5.4, 5.7 and 8.2. Only for a disposable emulator install. */
class HistoryAcceptanceTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var database: HistoryDatabase
    private val history get() = database.history()
    private lateinit var bookmarks: BookmarkDatabase
    private lateinit var previous: List<HistoryEntry>
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity
    private lateinit var server: ServerSocket
    private val origin get() = "http://127.0.0.1:${server.localPort}"
    private val pinned = "https://pinned.invalid/"
    private val art = "https://www.picture.invalid/one"

    @Before
    fun isolate() {
        check(Build.HARDWARE in setOf("ranchu", "goldfish") && BuildConfig.DEBUG)
        database = DataModule.historyDatabase(instrumentation.targetContext)
        bookmarks = DataModule.bookmarkDatabase(instrumentation.targetContext)
        check(runBlocking { bookmarks.bookmarks().ordered().isEmpty() }) { "Requires an empty bookmark database" }

        // Other tests in this install visit loopback pages.
        val loopback = Regex("""http://(127\.0\.0\.1|localhost):\d+/(first|second|new|icons|silent)?""")
        val existing = saved()
        check(existing.all { loopback.matches(it.url) }) { "Requires disposable test history" }
        previous = existing
        runBlocking { existing.forEach { history.remove(it.id) } }
        assertTrue(saved().isEmpty())
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        if (::server.isInitialized) server.close()
        if (::previous.isInitialized) {
            runBlocking {
                saved().forEach { history.remove(it.id) }
                previous.forEach { history.insert(it) }
                bookmarks.bookmarks().find(pinned)?.let { bookmarks.bookmarks().remove(it.id) }
            }
        }
        if (::database.isInitialized) database.close()
        if (::bookmarks.isInitialized) bookmarks.close()
    }

    private fun saved() = runBlocking { history.observe().first() }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = it }
        await("Search or type a web address").assertIsFocused()
    }

    private fun await(text: String) =
        compose.onNodeWithText(text).also {
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }
            it.assertIsDisplayed()
        }

    private fun gone(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    }

    private fun back() {
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun select() = compose.press(Key.DirectionCenter)

    private fun holdSelect() {
        val down = SystemClock.uptimeMillis()

        fun send(
            action: Int,
            repeat: Int,
            flags: Int = 0,
        ) = instrumentation.sendKeySync(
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
            ),
        )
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

    private fun openHistory() {
        compose.onNodeWithContentDescription("History").requestFocus().assertIsFocused()
        select()
        await("History")
    }

    private fun twoVisits(): List<HistoryEntry> {
        val now = System.currentTimeMillis()
        runBlocking {
            history.recordVisit(art, "Earlier", now - 60_000)
            history.recordVisit("https://radio.invalid/", "Latest", now)
        }
        val rows = saved()
        assertEquals(listOf("Latest", "Earlier"), rows.map { it.title })
        launch()
        openHistory()
        await("Latest").assertIsFocused()
        return rows
    }

    private fun offerRemove() {
        compose.press(Key.DirectionDown)
        await("Earlier").assertIsFocused()
        holdSelect()
        await("Remove").assertIsFocused()
    }

    private fun askClear() {
        await("Clear history").requestFocus().assertIsFocused()
        select()
        await("Clear history?")
        await("Cancel").assertIsFocused()
    }

    private fun confirmClear() {
        compose.press(Key.DirectionRight)
        await("Clear").assertIsFocused()
        select()
        gone("Clear history?")
    }

    private fun serve() {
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

    private fun enter(path: String) {
        select()
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement(origin + path)
        field.performImeAction()
        waitForPage(path)
    }

    @Test
    fun selectingAVisitReopensThePageAndUpdatesOneRow() {
        serve()
        launch()
        enter("/first")
        compose.waitUntil(5_000) { saved().singleOrNull()?.title == "Page /first" }
        val first = saved().single()
        assertEquals("$origin/first", first.url)
        assertEquals(1, first.visitCount)
        back()
        openHistory()
        await("Page /first").assertIsFocused().assert(hasText("127.0.0.1"))
        select()
        waitForPage("/first")
        compose.waitUntil(5_000) { saved().singleOrNull()?.visitCount == 2 }
        val again = saved().single()
        assertTrue(again.visitedAt > first.visitedAt)
        assertEquals(first.copy(visitedAt = again.visitedAt, visitCount = 2), again)
        back()
        await("Search or type a web address").assertIsFocused()
        assertEquals(listOf(again), saved())
    }

    @Test
    fun visitsStraddlingLocalMidnightShowTheRightHeadingDomainAndIcon() {
        val midnight =
            LocalDate
                .now()
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        runBlocking {
            history.recordVisit(art, "Dawn", midnight)
            history.recordVisit("https://radio.invalid/", "Late", midnight - 1)
            history.recordVisit("https://news.invalid/", "Evening", midnight - 60_000)
        }
        launch()
        val icon = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        icon.eraseColor(Color.MAGENTA)
        runBlocking { activity.icons.Visit("picture.invalid").favicon(icon) }
        openHistory()
        val titles = listOf("Today", "Dawn", "Yesterday", "Late", "Evening")
        val tops = titles.map { await(it).fetchSemanticsNode().boundsInRoot.top }
        assertTrue("Expected $titles in order, got $tops", tops.zipWithNext().all { (a, b) -> a < b })
        await("Dawn").assert(hasText("picture.invalid"))
        await("Late").assert(hasText("radio.invalid"))

        fun hasIcon(title: String): Boolean {
            val pixels = compose.onNodeWithText(title).captureToImage().toPixelMap()
            val sample = pixels[pixels.width / 20, pixels.height / 2]
            return sample.red > 0.9f && sample.blue > 0.9f && sample.green < 0.1f
        }

        compose.waitUntil(5_000) { hasIcon("Dawn") }
        assertFalse(hasIcon("Late"))
    }

    @Test
    fun backCancelsRemoveAndExplicitSelectRemovesOnlyTheChosenPage() {
        val before = twoVisits()
        offerRemove()
        back()
        gone("Remove")
        await("Earlier").assertIsFocused()
        assertEquals(before, saved())
        holdSelect()
        await("Remove").assertIsFocused()
        select()
        gone("Earlier")
        gone("Remove")
        await("Latest").assertIsFocused()
        assertEquals(before.take(1), saved())
    }

    @Test
    fun aStaleRemoveCannotDeleteANewVisitAtTheSameAddress() {
        val before = twoVisits()
        offerRemove()
        runBlocking {
            history.remove(before.last().id)
            history.recordVisit(art, "Replacement", before.first().visitedAt + 1)
        }
        val changed = saved()
        assertEquals(listOf("Replacement", "Latest"), changed.map { it.title })
        await("Remove").assertIsFocused()
        select()
        gone("Remove")
        scenario.close()
        launch()
        openHistory()
        await("Replacement")
        assertEquals(changed, saved())
    }

    @Test
    fun straySelectBackAndInterruptionLeaveAllVisitsIntact() {
        val before = twoVisits()
        askClear()
        select()
        gone("Clear history?")
        await("Clear history").assertIsFocused()
        assertEquals(before, saved())

        askClear()
        compose.press(Key.DirectionRight)
        await("Clear").assertIsFocused()
        back()
        gone("Clear history?")
        await("Clear history").assertIsFocused()
        assertEquals(before, saved())

        askClear()
        compose.press(Key.DirectionRight)
        await("Clear").assertIsFocused()
        scenario.close()
        launch()
        openHistory()
        await("Latest").assertIsFocused()
        await("Earlier")
        assertEquals(before, saved())
    }

    @Test
    fun clearCannotEraseAVisitAddedAfterTheQuestionWasShown() {
        val before = twoVisits()
        askClear()
        runBlocking { history.recordVisit("https://extra.invalid/", "Additional", before.first().visitedAt + 1) }
        val changed = saved()
        val added = changed.first()
        assertEquals("Additional", added.title)
        assertEquals(before, changed.drop(1))
        await("Cancel").assertIsFocused()
        confirmClear()
        scenario.close()
        launch()
        openHistory()
        await("Additional")
        assertTrue(added in saved())
        assertEquals(changed, saved())
    }

    @Test
    fun reloadingTheCurrentPageWithoutWebViewStateDoesNotRestoreClearedHistory() {
        serve()
        launch()
        enter("/first")
        compose.waitUntil(5_000) { saved().singleOrNull()?.title == "Page /first" }
        holdSelect()
        openHistory()
        await("Page /first")
        askClear()
        confirmClear()
        await("Pages you visit appear here.")
        assertTrue(saved().isEmpty())
        back()
        waitForPage("/first")

        var removedPage = false
        scenario.onActivity {
            it.registerActivityLifecycleCallbacks(
                object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityPostSaveInstanceState(
                        activity: Activity,
                        outState: Bundle,
                    ) {
                        removedPage = outState.containsKey("page")
                        outState.remove("page")
                    }

                    override fun onActivityCreated(
                        activity: Activity,
                        savedInstanceState: Bundle?,
                    ) = Unit

                    override fun onActivityStarted(activity: Activity) = Unit

                    override fun onActivityResumed(activity: Activity) = Unit

                    override fun onActivityPaused(activity: Activity) = Unit

                    override fun onActivityStopped(activity: Activity) = Unit

                    override fun onActivitySaveInstanceState(
                        activity: Activity,
                        outState: Bundle,
                    ) = Unit

                    override fun onActivityDestroyed(activity: Activity) = Unit
                },
            )
        }
        scenario.recreate()
        scenario.onActivity { activity = it }
        assertTrue("Expected to discard saved WebView state", removedPage)
        waitForPage("/first")
        holdSelect()
        openHistory()
        await("Pages you visit appear here.")
        assertTrue(saved().isEmpty())
        back()
        waitForPage("/first")

        // Wait for a later visit to commit before ruling out a delayed write for the reload.
        holdSelect()
        await("Page /first").assertIsFocused()
        enter("/second")
        compose.waitUntil(5_000) { saved().any { it.title == "Page /second" } }
        assertEquals(listOf("$origin/second"), saved().map { it.url })
    }

    @Test
    fun clearRemovesHistoryItsSuggestionsAndIconsButKeepsBookmarksContinueAndThePageStack() {
        serve()
        runBlocking { bookmarks.bookmarks().add(pinned, "Page pinned", 1) }
        val marks = runBlocking { bookmarks.bookmarks().ordered() }
        assertEquals(pinned, marks.single().url)
        launch()
        enter("/first")
        holdSelect()
        await("Page /first").assertIsFocused()
        enter("/second")
        val current = LastPage("$origin/second", "Page /second")
        compose.waitUntil(5_000) {
            runBlocking {
                activity.settings.settings
                    .first()
                    .lastPage
            } == current
        }
        holdSelect()
        openHistory()
        await("Page /first")
        await("Page /second")
        assertEquals(2, saved().size)
        val icon = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        icon.eraseColor(Color.MAGENTA)
        val sites = listOf("pinned.invalid", "127.0.0.1", "picture.invalid")

        fun withIcon() = runBlocking { sites.filter { activity.icons.observe(it).first() != null } }
        runBlocking { sites.forEach { activity.icons.Visit(it).favicon(icon) } }
        assertEquals(sites, withIcon())
        back()
        waitForPage("/second")
        holdSelect()
        select()
        compose.onNode(hasSetTextAction()).performTextReplacement("page")
        await("Page /first")
        await("Page /second")
        await("Page pinned")
        back()
        waitForPage("/second")
        holdSelect()
        openHistory()
        askClear()
        confirmClear()
        await("Pages you visit appear here.")
        assertTrue(saved().isEmpty())
        compose.waitUntil(5_000) { withIcon() == sites.take(2) }
        assertEquals(marks, runBlocking { bookmarks.bookmarks().ordered() })
        assertEquals(
            current,
            runBlocking {
                activity.settings.settings
                    .first()
                    .lastPage
            },
        )
        back()
        waitForPage("/second")
        holdSelect()
        select()
        compose.onNode(hasSetTextAction()).performTextReplacement("page")
        await("Page pinned")
        compose.onNodeWithText("Page /first").assertDoesNotExist()
        compose.onNodeWithText("Page /second").assertDoesNotExist()
        back()
        waitForPage("/second")
        assertTrue(saved().isEmpty())
        back()
        waitForPage("/first")
        back()
        await("Continue: Page /first")
        await("Page pinned")
        // Other tests expect no icon for their own pages yet.
        runBlocking { activity.icons.keepOnly(emptySet()) }
    }

    @Test
    fun applicationStartupExpiresOnlyVisitsOlderThanNinetyDays() {
        val cutoff = Instant.now().minus(90, ChronoUnit.DAYS)
        runBlocking {
            history.recordVisit(art, "Expired", cutoff.minusSeconds(600).toEpochMilli())
            history.recordVisit("https://radio.invalid/", "Retained", cutoff.plusSeconds(600).toEpochMilli())
        }
        val before = saved()
        assertEquals(listOf("Retained", "Expired"), before.map { it.title })
        val app = instrumentation.targetContext.applicationContext as Application
        // Instrumentation starts the application before test fixtures can be inserted.
        instrumentation.runOnMainSync { instrumentation.callApplicationOnCreate(app) }
        compose.waitUntil(5_000) { saved() == before.take(1) }
    }
}
