package rs.bonge.browsa

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

private const val TOP_HINT = "Press Up again for the menu"

/**
 * The way from the start screen to a page and back, with the app's own data, so only for an emulator. Its pages do
 * not depend on the network: a port nothing listens on, or a server in the test.
 */
class MainActivityTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private lateinit var activity: MainActivity
    private val touchRequested = AtomicBoolean()
    private val redirectFirst = AtomicBoolean()
    private val slowPage = AtomicBoolean()
    private val releaseImage = CountDownLatch(1)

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
        val fieldBounds = search().getUnclippedBoundsInRoot()
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(fieldBounds, search().getUnclippedBoundsInRoot())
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

    /** A web server on the device, whose pages are titled after their path. It never answers for /silent. */
    private fun serve(): ServerSocket {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            try {
                while (true) answer(server.accept())
            } catch (_: SocketException) {
                // The test closed the server.
            }
        }
        return server
    }

    private fun answer(socket: Socket) {
        thread(isDaemon = true) {
            val request =
                socket
                    .getInputStream()
                    .bufferedReader()
                    .readLine()
                    .orEmpty()
            val path = request.split(" ").getOrNull(1)
            if (path == "/silent") return@thread
            if (path == "/slow.gif") {
                socket.use { releaseImage.await(15, TimeUnit.SECONDS) }
                return@thread
            }
            if (path == "/first" && redirectFirst.get()) {
                socket.use {
                    it.getOutputStream().write(
                        "HTTP/1.1 302 Found\r\nLocation: /second\r\nConnection: close\r\n\r\n".toByteArray(),
                    )
                }
                return@thread
            }
            if (path == "/touch.png" || path == "/small.png") {
                val touch = path == "/touch.png"
                if (touch) touchRequested.set(true)
                val size = if (touch) 192 else 32
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(if (touch) Color.BLUE else Color.RED)
                socket.use {
                    val out = it.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nConnection: close\r\n\r\n".toByteArray())
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                return@thread
            }
            val links =
                if (path == "/icons") {
                    """<link rel="icon" href="/small.png"><link rel="apple-touch-icon" href="/touch.png">"""
                } else {
                    ""
                }
            val head =
                "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n" +
                    "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
            val body =
                if (slowPage.get() && path == "/first") {
                    """<a id="next" style="position:fixed;inset:0" href="/new">Next</a><img src="/slow.gif">"""
                } else if (path == "/panel") {
                    """<div id="panel" style="position:fixed;inset:0;overflow:auto"><p style="height:9999px">Text</div>"""
                } else if (path == "/tall") {
                    """<p style="height:9999px">Text"""
                } else {
                    "<p>Text"
                }
            socket.use { it.getOutputStream().write("$head<title>Page $path</title>$links$body".toByteArray()) }
        }
    }

    private fun openFromStart(url: String) {
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
        enterAddress(url)
    }

    private fun enterAddress(url: String) {
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).performTextInput(url)
        compose.onNode(hasSetTextAction()).performImeAction()
    }

    @Test
    fun usesTheTouchIconBeforeTheFirstHistoryUpdate(): Unit =
        serve().use { server ->
            val url = "http://127.0.0.1:${server.localPort}/icons"
            ActivityScenario.launch(MainActivity::class.java).onActivity {
                activity = it
                // WebView can report the icon before doUpdateVisitedHistory.
                page().webViewClient = WebViewClient()
            }
            assertNull(runBlocking { activity.icons.observe("127.0.0.1").first() })
            enterAddress(url)
            waitForPage(url)
            val icon =
                runBlocking {
                    withTimeout(5_000) { activity.icons.observe("127.0.0.1").first { it != null && !it.small } }
                }
            assertTrue(touchRequested.get())
            assertEquals(Color.BLUE, icon!!.bitmap.getPixel(96, 96))
        }

    private fun waitForTextSize(percent: Int) =
        compose.waitUntil(5_000) { compose.runOnUiThread { page().settings.textZoom } == percent }

    /** Holds Select as a remote does: the key repeats, and Android marks one of the repeats as the long press. */
    private fun holdSelect() {
        val down = SystemClock.uptimeMillis()

        fun send(
            action: Int,
            repeat: Int,
            flags: Int = 0,
        ) = InstrumentationRegistry.getInstrumentation().sendKeySync(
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
        send(KeyEvent.ACTION_DOWN, 1, KeyEvent.FLAG_LONG_PRESS)
        compose.waitForIdle()
        repeat(3) { send(KeyEvent.ACTION_DOWN, 2 + it) }
        send(KeyEvent.ACTION_UP, 0)
        compose.waitForIdle()
    }

    private fun waitForPage(url: String) =
        compose.waitUntil(10_000) {
            compose.runOnUiThread { page().url == url && page().progress == 100 && page().isFocused }
        }

    @Test
    fun opensTheControlsOverThePageAndGoesBackInOrder(): Unit =
        serve().use { server ->
            val first = "http://127.0.0.1:${server.localPort}/first"
            // Another site, for the text size.
            val second = "http://localhost:${server.localPort}/second"
            openFromStart(first)
            waitForPage(first)
            assertEquals("\"undefined\"", javascript("typeof browsa"))

            // Letting go of Select opens nothing, and holding it again closes the controls.
            holdSelect()
            val address = compose.onNodeWithText("Page /first")
            address.assertIsFocused()
            assertEquals(View.VISIBLE, page().visibility)
            compose.onNode(hasSetTextAction()).assertDoesNotExist()
            holdSelect()
            address.assertDoesNotExist()
            waitForPage(first)

            // Back closes the text size menu, then the controls and not the page.
            holdSelect()
            compose.onNodeWithContentDescription("Text size").requestFocus()
            compose.press(Key.DirectionCenter)
            compose.onNodeWithText("100%").assertIsFocused()
            compose.press(Key.DirectionDown, times = 3)
            compose.press(Key.DirectionCenter)
            waitForTextSize(175)
            compose.press(Key.DirectionUp, times = 2)
            compose.press(Key.DirectionCenter)
            waitForTextSize(125)
            back()
            compose.waitForIdle()
            compose.onNodeWithText("125%").assertDoesNotExist()
            compose.onNodeWithContentDescription("Text size").assertIsFocused()
            back()
            compose.waitForIdle()
            address.assertDoesNotExist()
            waitForPage(first)

            // An address opened from the page can be left for that page.
            holdSelect()
            compose.press(Key.DirectionCenter)
            compose.onNode(hasSetTextAction()).assert(hasText(first))
            compose.onNode(hasSetTextAction()).performTextInput(second)
            compose.onNode(hasSetTextAction()).performImeAction()
            waitForPage(second)
            waitForTextSize(100)
            back()
            waitForPage(first)
            waitForTextSize(125)
            back()
            compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
            compose.waitForIdle()
            search().assertIsFocused()
        }

    /** Presses a key of the remote on whatever has the focus, the page included, and lets go after [holdMs]. */
    private fun pressOnPage(
        keyCode: Int,
        holdMs: Long = 0,
        beforeRelease: () -> Unit = {},
    ) {
        val down = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            InstrumentationRegistry.getInstrumentation().sendKeySync(
                KeyEvent(down, SystemClock.uptimeMillis(), action, keyCode, 0),
            )
            if (action == KeyEvent.ACTION_DOWN) {
                SystemClock.sleep(holdMs)
                beforeRelease()
            }
        }
        compose.waitForIdle()
    }

    private fun controlsOpen() = compose.onAllNodesWithContentDescription("Reload").fetchSemanticsNodes().isNotEmpty()

    /** Holds Up until the pointer is at the top edge, then waits for a late answer that would open the controls. */
    private fun holdUpToTheTop() {
        // The closing keyboard would end the hold early.
        compose.waitUntil(5_000) {
            compose.runOnUiThread { page().rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == false }
        }
        pressOnPage(KeyEvent.KEYCODE_DPAD_UP, holdMs = 2_000) { compose.onNodeWithText(TOP_HINT).assertExists() }
        SystemClock.sleep(300)
        compose.waitForIdle()
        assertTrue(!controlsOpen())
    }

    @Test
    fun upAtTheTopOfThePageOpensTheControlsAndDownClosesThem(): Unit =
        serve().use { server ->
            val url = "http://127.0.0.1:${server.localPort}/tall"
            openFromStart(url)
            waitForPage(url)
            holdUpToTheTop()
            compose.onNodeWithText(TOP_HINT).assertExists()
            compose.waitUntil(5_000) { compose.onAllNodesWithText(TOP_HINT).fetchSemanticsNodes().isEmpty() }

            javascript("scrollTo(0, 2000)")
            compose.waitUntil(5_000) { compose.runOnUiThread { page().canScrollVertically(-1) } }
            pressOnPage(KeyEvent.KEYCODE_DPAD_UP)
            SystemClock.sleep(300)
            compose.waitForIdle()
            assertTrue(!controlsOpen())
            compose.onNodeWithText(TOP_HINT).assertDoesNotExist()

            javascript("scrollTo(0, 0)")
            compose.waitUntil(5_000) { !compose.runOnUiThread { page().canScrollVertically(-1) } }
            pressOnPage(KeyEvent.KEYCODE_DPAD_UP)
            compose.waitUntil(5_000) { controlsOpen() }
            compose.onNodeWithText("Page /tall").assertIsFocused()

            pressOnPage(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.waitUntil(5_000) { !controlsOpen() }
            waitForPage(url)
        }

    @Test
    fun upScrollsAPanelAtTheTopOfThePageBeforeItOpensTheControls(): Unit =
        serve().use { server ->
            val url = "http://127.0.0.1:${server.localPort}/panel"
            openFromStart(url)
            waitForPage(url)
            holdUpToTheTop()

            javascript("panel.scrollTop = 60")
            // Input is handled apart from scripts, so it can miss a scroll position set just before.
            SystemClock.sleep(300)
            pressOnPage(KeyEvent.KEYCODE_DPAD_UP)
            compose.waitUntil(5_000) { javascript("panel.scrollTop") == "0" }
            assertTrue(!controlsOpen())

            pressOnPage(KeyEvent.KEYCODE_DPAD_UP)
            compose.waitUntil(5_000) { controlsOpen() }
        }

    private fun tip() = compose.onAllNodesWithText("Hold Select for the menu").fetchSemanticsNodes()

    private fun tipDone() =
        runBlocking {
            activity.settings.settings
                .first()
                .controlsTipDone
        }

    private fun openWithTheTipDue(url: String) {
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
        runBlocking { activity.settings.setControlsTipDone(false) }
        enterAddress(url)
        waitForPage(url)
        compose.waitUntil(5_000) { tip().isNotEmpty() }
    }

    @Test
    fun tellsOnceHowToOpenTheControls(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            openWithTheTipDue("$base/first")
            assertTrue(!tipDone())
            compose.mainClock.advanceTimeBy(6_500)
            compose.waitUntil(5_000) { tipDone() && tip().isEmpty() }
            compose.runOnUiThread { page().loadUrl("$base/second") }
            waitForPage("$base/second")
            compose.waitForIdle()
            assertEquals(0, tip().size)
        }

    @Test
    fun openingTheControlsEndsTheTip(): Unit =
        serve().use { server ->
            openWithTheTipDue("http://127.0.0.1:${server.localPort}/first")
            holdSelect()
            compose.onNodeWithContentDescription("Reload").assertExists()
            compose.waitUntil(5_000) { tipDone() }
            holdSelect()
            compose.waitForIdle()
            assertEquals(0, tip().size)
        }

    private fun tapLoadingLink() {
        val linkReady = AtomicBoolean()
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                page().evaluateJavascript("document.elementFromPoint(10, 10)?.id") {
                    linkReady.set(it == "\"next\"")
                }
            }
            linkReady.get()
        }
        compose.runOnUiThread {
            assertTrue(page().progress < 100)
            val down = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val tap = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 24f, 24f, 0)
                page().dispatchTouchEvent(tap)
                tap.recycle()
            }
        }
    }

    @Test
    fun followingALinkWhileTheRestoredPageIsStillLoadingRecordsTheDestination(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity = it }
                enterAddress("$base/first")
                waitForPage("$base/first")
                slowPage.set(true)
                try {
                    scenario.recreate()
                    scenario.onActivity { activity = it }
                    tapLoadingLink()
                    waitForPage("$base/new")
                    val dao = (activity.application as BrowsaApplication).history
                    compose.waitUntil(5_000) {
                        runBlocking { dao.ordered().any { it.url == "$base/new" && it.title == "Page /new" } }
                    }
                } finally {
                    releaseImage.countDown()
                }
            }
        }

    @Test
    fun redirectWhileRestoringThePageStackDoesNotRecordAVisit(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            val first = "$base/first"
            val second = "$base/second"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity = it }
                enterAddress(second)
                waitForPage(second)
                compose.runOnUiThread { page().loadUrl(first) }
                waitForPage(first)
                val dao = (activity.application as BrowsaApplication).history

                fun rows() = runBlocking { dao.ordered().filter { it.url.startsWith("$base/") } }
                compose.waitUntil(5_000) { rows().firstOrNull()?.title == "Page /first" }
                val before = rows()
                assertEquals(listOf(first, second), before.map { it.url })

                redirectFirst.set(true)
                scenario.recreate()
                scenario.onActivity { activity = it }
                waitForPage(second)
                assertTrue(compose.runOnUiThread { page().canGoBack() })
                holdSelect()
                enterAddress("$base/new")
                waitForPage("$base/new")
                compose.waitUntil(5_000) { rows().firstOrNull()?.title == "Page /new" }
                assertEquals(before, rows().drop(1))
            }
        }

    private val history get() = (activity.application as BrowsaApplication).history

    private fun visits(base: String) = runBlocking { history.ordered().filter { it.url.startsWith("$base/") } }

    private fun awaitCount(
        url: String,
        count: Int,
    ) = compose.waitUntil(5_000) {
        runBlocking { history.ordered().singleOrNull { it.url == url }?.visitCount } == count
    }

    private fun withFirstPage(check: (String) -> Unit) =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity = it }
                enterAddress("$base/first")
                waitForPage("$base/first")
                compose.waitUntil(5_000) { visits(base).singleOrNull()?.title == "Page /first" }
                awaitCount("$base/first", 1)
                check(base)
            }
        }

    private fun showPageHistory() {
        holdSelect()
        compose.onNodeWithContentDescription("History").requestFocus()
        compose.press(Key.DirectionCenter)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Clear history").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun askToClear() {
        compose.onNodeWithText("Clear history").requestFocus()
        compose.press(Key.DirectionCenter)
        compose.onNodeWithText("Cancel").assertIsFocused()
    }

    private fun confirmClear() {
        compose.press(Key.DirectionRight)
        compose.onNodeWithText("Clear").assertIsFocused()
        compose.press(Key.DirectionCenter)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Clear history?").fetchSemanticsNodes().isEmpty() }
    }

    private fun javascript(script: String): String {
        val result = AtomicReference<String>()
        compose.runOnUiThread { page().evaluateJavascript(script, result::set) }
        compose.waitUntil(5_000) { result.get() != null }
        return result.get()
    }

    private fun awaitHiddenPage(url: String) {
        compose.waitUntil(10_000) {
            compose.runOnUiThread { page().url == url && page().progress == 100 } &&
                runBlocking {
                    activity.settings.settings
                        .first()
                        .lastPage
                        ?.url == url
                }
        }
    }

    @Test
    fun hiddenPageCannotChangeHistoryUnderAnOpenDialog() =
        withFirstPage { base ->
            val first = "$base/first"
            val second = "$base/second"
            val before = visits(base)
            showPageHistory()
            askToClear()
            javascript("document.title = 'Changed'; location.href = '/second'")
            awaitHiddenPage(second)
            assertEquals(before, visits(base))
            compose.onNodeWithText("Cancel").assertIsFocused()
            compose.press(Key.DirectionCenter)
            compose.onNodeWithText("Clear history").assertIsFocused()
            assertEquals(before, visits(base))
            back()
            waitForPage(second)
            awaitCount(second, 1)
            assertEquals(before, visits(base).filter { it.url == first })

            showPageHistory()
            back()
            waitForPage(second)
            holdSelect()
            assertEquals(1, visits(base).single { it.url == second }.visitCount)
            compose.onNodeWithContentDescription("Reload").requestFocus()
            compose.press(Key.DirectionCenter)
            waitForPage(second)
            awaitCount(second, 2)

            holdSelect()
            enterAddress("$base/new")
            waitForPage("$base/new")
            awaitCount("$base/new", 1)
            assertEquals(2, visits(base).single { it.url == second }.visitCount)
            val previous =
                compose.runOnUiThread {
                    val stack = page().copyBackForwardList()
                    stack.getItemAtIndex(stack.currentIndex - 1)?.url
                }
            assertEquals(second, previous)
            back()
            waitForPage(second)
            awaitCount(second, 3)
            assertEquals(before, visits(base).filter { it.url == first })
        }

    @Test
    fun onlyTheLatestUnseenPageCountsWhenHistoryCloses() =
        withFirstPage { base ->
            val before = visits(base)
            showPageHistory()
            javascript("location.href = '/second'")
            awaitHiddenPage("$base/second")
            javascript("location.href = '/new'")
            awaitHiddenPage("$base/new")
            assertEquals(before, visits(base))
            back()
            waitForPage("$base/new")
            awaitCount("$base/new", 1)
            assertEquals(before, visits(base).filter { it.url != "$base/new" })
        }

    @Test
    fun clearDropsTheUnseenPageAndAllowsALaterBackVisit() =
        withFirstPage { base ->
            // Clear affects every origin on the disposable emulator.
            val before = runBlocking { history.ordered() }
            check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish") && BuildConfig.DEBUG)
            check(before.all { it.url.startsWith("http://127.0.0.1:") || it.url.startsWith("http://localhost:") })
            try {
                showPageHistory()
                askToClear()
                javascript("location.href = '/second'")
                awaitHiddenPage("$base/second")
                confirmClear()
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("No history").fetchSemanticsNodes().isNotEmpty()
                }
                back()
                waitForPage("$base/second")
                compose.runOnUiThread { page().loadUrl("$base/new") }
                waitForPage("$base/new")
                awaitCount("$base/new", 1)
                assertEquals(listOf("$base/new"), visits(base).map { it.url })
                back()
                waitForPage("$base/second")
                awaitCount("$base/second", 1)
            } finally {
                runBlocking {
                    val remaining = history.ordered().map { it.url }.toSet()
                    before
                        .filter {
                            !it.url.startsWith(
                                "$base/",
                            ) && it.url !in remaining
                        }.forEach { history.insert(it) }
                }
            }
        }

    @Test
    fun rejectedClearKeepsTheUnseenVisitForReveal() =
        withFirstPage { base ->
            showPageHistory()
            askToClear()
            javascript("location.href = '/second'")
            awaitHiddenPage("$base/second")
            runBlocking { history.recordVisit("$base/icons", "Added while confirming", System.currentTimeMillis()) }
            val changed = visits(base)
            confirmClear()
            val conflict = activity.getString(R.string.history_changed)
            compose.waitUntil(5_000) { compose.onAllNodesWithText(conflict).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(changed, visits(base))
            back()
            compose.waitUntil(5_000) { compose.onAllNodesWithText(conflict).fetchSemanticsNodes().isEmpty() }
            if (!compose.runOnUiThread { page().isShown }) {
                compose.onNodeWithText("Added while confirming").assertExists()
                back()
            }
            waitForPage("$base/second")
            awaitCount("$base/second", 1)
            assertEquals(changed, visits(base).filter { it.url != "$base/second" })
        }

    @Test
    fun hiddenReloadOfTheSameAddressCountsOnlyWhenRevealed() =
        withFirstPage { base ->
            val first = "$base/first"
            showPageHistory()
            javascript("window.beforeReload = true")
            compose.runOnUiThread { page().reload() }
            compose.waitUntil(10_000) {
                javascript(
                    "!window.beforeReload && document.readyState === 'complete' && document.title === 'Page /first'",
                ) ==
                    "true"
            }
            awaitHiddenPage(first)
            assertEquals(1, visits(base).single().visitCount)
            back()
            waitForPage(first)
            awaitCount(first, 2)
        }

    @Test
    fun onlyNewBackStackEntriesCountAfterAnInPlaceAddressRewrite() =
        withFirstPage { base ->
            showPageHistory()
            val index = compose.runOnUiThread { page().copyBackForwardList().currentIndex }
            javascript("history.replaceState(null, '', '/second')")
            compose.waitUntil(5_000) { compose.runOnUiThread { page().url == "$base/second" } }
            assertEquals(index, compose.runOnUiThread { page().copyBackForwardList().currentIndex })
            back()
            waitForPage("$base/second")
            showPageHistory()
            val beforePush = visits(base)
            assertEquals(1, beforePush.sumOf { it.visitCount })
            javascript("history.pushState(null, '', '/new')")
            compose.waitUntil(
                5_000,
            ) { compose.runOnUiThread { page().copyBackForwardList().currentIndex == index + 1 } }
            assertEquals(beforePush, visits(base))
            back()
            waitForPage("$base/new")
            awaitCount("$base/new", 1)
            assertEquals(2, visits(base).sumOf { it.visitCount })
        }

    @Test
    fun visibleAddressReplacementsAddNoVisitsAndEveryPushedEntryCounts() =
        withFirstPage { base ->
            fun index() = compose.runOnUiThread { page().copyBackForwardList().currentIndex }

            val firstIndex = index()
            for (path in listOf("/second", "/icons")) {
                javascript("history.replaceState(null, '', '$path')")
                waitForPage(base + path)
                assertEquals(firstIndex, index())
            }

            val pushed = "$base/new"
            for (offset in 1..2) {
                javascript("history.pushState(null, '', '/new')")
                waitForPage(pushed)
                compose.waitUntil(5_000) { index() == firstIndex + offset }
            }

            compose.runOnUiThread { page().loadUrl("$base/") }
            waitForPage("$base/")
            awaitCount("$base/", 1)
            assertEquals(
                mapOf("$base/first" to 1, pushed to 2, "$base/" to 1),
                visits(base).associate { it.url to it.visitCount },
            )
        }

    @Test
    fun recreatingHistoryKeepsTheUnseenPageUntilItsFirstReveal(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            val first = "$base/first"
            val second = "$base/second"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity = it }
                enterAddress(first)
                waitForPage(first)
                compose.waitUntil(5_000) { visits(base).singleOrNull()?.title == "Page /first" }
                val before = visits(base)
                showPageHistory()
                javascript("location.href = '/second'")
                awaitHiddenPage(second)
                assertEquals(before, visits(base))

                scenario.recreate()
                scenario.onActivity { activity = it }
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("Clear history").fetchSemanticsNodes().isNotEmpty()
                }
                awaitHiddenPage(second)
                assertTrue(compose.runOnUiThread { !page().isShown })
                assertEquals(before, visits(base))

                back()
                waitForPage(second)
                awaitCount(second, 1)
                showPageHistory()
                back()
                waitForPage(second)
                compose.runOnUiThread { page().loadUrl("$base/new") }
                waitForPage("$base/new")
                awaitCount("$base/new", 1)
                assertEquals(before, visits(base).filter { it.url == first })
                assertEquals(1, visits(base).single { it.url == second }.visitCount)
            }
        }

    @Test
    fun pushedAddressesCountAfterTheWebViewBackStackRolls(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            val first = "$base/first"
            val fragments = (1..52).map { "$first#visit-$it" }
            val rewritten = "$first#rewrite"
            val last = "$first#last"
            val committed = "$base/new"

            fun stackUrls() =
                compose.runOnUiThread {
                    val stack = page().copyBackForwardList()
                    (0 until stack.size).map { stack.getItemAtIndex(it).url }
                }

            try {
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    scenario.onActivity { activity = it }
                    enterAddress(first)
                    waitForPage(first)
                    awaitCount(first, 1)
                    for (url in fragments) {
                        javascript("history.pushState(null, '', '$url')")
                        waitForPage(url)
                    }
                    val retained = stackUrls()
                    assertEquals(fragments.takeLast(50), retained)

                    javascript("history.replaceState(null, '', '$rewritten')")
                    waitForPage(rewritten)
                    val afterRewrite = retained.dropLast(1) + rewritten
                    assertEquals(afterRewrite, stackUrls())
                    javascript("history.pushState(null, '', '$last')")
                    waitForPage(last)
                    assertEquals(afterRewrite.drop(1) + last, stackUrls())

                    compose.runOnUiThread { page().loadUrl(committed) }
                    waitForPage(committed)
                    awaitCount(committed, 1)
                    val expected = (fragments + listOf(first, last, committed)).associateWith { 1 }
                    assertEquals(expected, visits(base).associate { it.url to it.visitCount })
                }
            } finally {
                if (::activity.isInitialized) {
                    runBlocking {
                        history.ordered().filter { it.url.startsWith("$first#") }.forEach { history.remove(it.id) }
                    }
                }
            }
        }

    @Test
    fun rollingIdenticalBackStackEntriesDistinguishRewritesFromPushes() =
        withFirstPage { base ->
            val first = "$base/first"
            val rewritten = "$base/icons"
            val second = "$base/second"
            val committed = "$base/new"

            fun stackUrls() =
                compose.runOnUiThread {
                    val stack = page().copyBackForwardList()
                    (0 until stack.size).map { stack.getItemAtIndex(it).url }
                }

            for (step in 1 until 50) {
                javascript("history.pushState($step, '', '$first')")
            }
            val full = List(50) { first }
            assertEquals(full, stackUrls())
            awaitCount(first, 50)

            javascript("history.replaceState('renamed', '', '$rewritten')")
            waitForPage(rewritten)
            assertEquals(full.dropLast(1) + rewritten, stackUrls())
            javascript("history.replaceState('restored', '', '$first')")
            waitForPage(first)
            assertEquals(full, stackUrls())
            assertEquals(mapOf(first to 50), visits(base).associate { it.url to it.visitCount })

            javascript("history.pushState('same', '', '$first')")
            assertEquals("\"same\"", javascript("history.state"))
            assertEquals(full, stackUrls())
            javascript("history.pushState('different', '', '$second')")
            waitForPage(second)
            assertEquals(full.drop(1) + second, stackUrls())
            compose.runOnUiThread { page().loadUrl(committed) }
            waitForPage(committed)
            awaitCount(committed, 1)
            assertEquals(
                mapOf(first to 51, second to 1, committed to 1),
                visits(base).associate { it.url to it.visitCount },
            )
        }

    @Test
    fun interleavedPushesInOneScriptCountOnceEachAndSyntheticEventsAddNoVisit() =
        withFirstPage { base ->
            val first = "$base/first"
            val second = "$base/second"
            val next = "$base/new"
            val committed = "$base/"
            val synthetic =
                javascript(
                    """
                    const event = new NavigationCurrentEntryChangeEvent('currententrychange', {
                        navigationType: 'push', from: navigation.currentEntry
                    });
                    navigation.dispatchEvent(event) && !event.isTrusted
                    """.trimIndent(),
                )
            assertEquals("true", synthetic)
            val index = compose.runOnUiThread { page().copyBackForwardList().currentIndex }
            javascript(
                """
                history.pushState(1, '', '/second');
                history.replaceState(2, '', '/icons');
                history.pushState(3, '', '/new');
                history.pushState(4, '', '/new');
                history.replaceState(5, '', '/icons');
                history.pushState(6, '', '/second');
                """.trimIndent(),
            )
            waitForPage(second)
            assertEquals(index + 4, compose.runOnUiThread { page().copyBackForwardList().currentIndex })
            compose.runOnUiThread { page().loadUrl(committed) }
            waitForPage(committed)
            awaitCount(committed, 1)
            assertEquals(
                mapOf(first to 1, second to 2, next to 2, committed to 1),
                visits(base).associate { it.url to it.visitCount },
            )
        }

    @Test
    fun tappingASameDocumentLinkDuringRestoreRecordsTheNewEntry(): Unit =
        serve().use { server ->
            val base = "http://127.0.0.1:${server.localPort}"
            val first = "$base/first"
            val second = "$base/second"
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity = it }
                enterAddress(first)
                waitForPage(first)
                awaitCount(first, 1)
                slowPage.set(true)
                try {
                    scenario.recreate()
                    scenario.onActivity { activity = it }
                    compose.waitUntil(5_000) {
                        javascript("document.elementFromPoint(10, 10)?.id") == "\"next\""
                    }
                    javascript(
                        """
                        document.getElementById('next').addEventListener('click', event => {
                            event.preventDefault();
                            if (event.isTrusted) history.pushState('clicked', '', '/second');
                        });
                        """.trimIndent(),
                    )
                    tapLoadingLink()
                    compose.waitUntil(5_000) { compose.runOnUiThread { page().url == second } }
                    assertEquals("\"clicked\"", javascript("history.state"))
                    assertTrue(compose.runOnUiThread { page().isShown && page().progress < 100 })
                    awaitCount(second, 1)
                    assertTrue(compose.runOnUiThread { page().progress < 100 })
                    assertEquals(mapOf(first to 1, second to 1), visits(base).associate { it.url to it.visitCount })
                } finally {
                    releaseImage.countDown()
                }
            }
        }

    @Test
    fun stopsAPageThatDoesNotAnswer(): Unit =
        serve().use { server ->
            openFromStart("http://127.0.0.1:${server.localPort}/silent")
            compose.waitUntil(5_000) { page().isFocused }
            holdSelect()
            compose.onAllNodesWithText("127.0.0.1").onFirst().assertExists()
            compose.onNodeWithContentDescription("Stop").requestFocus()
            compose.press(Key.DirectionCenter)
            compose.waitForIdle()
            holdSelect()
            compose.onNodeWithContentDescription("Reload").assertExists()
        }
}
