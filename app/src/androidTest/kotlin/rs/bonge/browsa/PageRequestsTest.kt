package rs.bonge.browsa

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/**
 * What a page can ask of the browser: dialogs, signing in, downloads and links for other apps. With the app's own
 * data, so only for an emulator. Its pages come from a server in the test.
 */
class PageRequestsTest {
    @get:Rule(order = 0)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 1)
    val remote = RemoteRule()

    private lateinit var activity: MainActivity
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val base = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            try {
                while (true) {
                    val socket = server.accept()
                    thread(isDaemon = true) {
                        val reader = socket.getInputStream().bufferedReader()
                        val request = reader.readLine().orEmpty()
                        // Read to the end, or closing the socket can reset the connection.
                        var header = reader.readLine()
                        while (!header.isNullOrEmpty()) header = reader.readLine()
                        socket.use {
                            it.getOutputStream().write(
                                response(request.split(" ").getOrNull(1)).toByteArray(),
                            )
                        }
                    }
                }
            } catch (_: SocketException) {
                // The test closed the server.
            }
        }
    }

    private fun response(path: String?): String {
        val close = "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        return when (path) {
            "/file" -> {
                "HTTP/1.1 200 OK\r\nContent-Disposition: attachment; filename=a.bin\r\n${close}data"
            }

            "/secret" -> {
                "HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Basic realm=\"test\"\r\n${close}Refused"
            }

            "/alert" -> {
                page("<script>alert('Hello from the page'); document.title = 'After alert'</script>")
            }

            "/confirm" -> {
                page("<script>document.title = 'Answer ' + confirm('Sure?')</script>")
            }

            "/prompt" -> {
                page("<script>document.title = 'Answer ' + prompt('Name?', 'Ada')</script>")
            }

            "/full" -> {
                page(
                    "<div style='position:fixed;inset:0' onclick='this.requestFullscreen()'>Full</div><script>" +
                        "document.onfullscreenchange = () =>" +
                        " document.title = document.fullscreenElement ? 'On' : 'Off'" +
                        "</script>",
                )
            }

            "/video" -> {
                page(
                    "<div id=player style='position:fixed;inset:0' onclick='this.requestFullscreen()'>" +
                        "<video width=10></video><div id=host></div></div>" +
                        "<canvas id=canvas></canvas><script>" +
                        "const video = document.createElement('video');" +
                        "video.muted = video.autoplay = true; video.width = 600;" +
                        "host.attachShadow({ mode: 'open' }).append(video);" +
                        "const pen = canvas.getContext('2d');" +
                        "setInterval(() => pen.fillRect(Math.random() * 99, 0, 9, 9), 50);" +
                        "video.srcObject = canvas.captureStream();" +
                        "const tell = () => document.title =" +
                        " (document.fullscreenElement ? 'Full ' : 'Page ') + (video.paused ? 'paused' : 'playing');" +
                        "video.onplay = video.onpause = document.onfullscreenchange = tell" +
                        "</script>",
                )
            }

            "/framed" -> {
                page(
                    "<iframe src='/video' allow='fullscreen; autoplay' style='position:fixed;inset:0;" +
                        "width:100%;height:100%'></iframe><script>" +
                        "setInterval(() => document.title = frames[0].document.title, 50)</script>",
                )
            }

            "/auto" -> {
                page(
                    "<script>location = 'nosuchscheme://nowhere';" +
                        "setTimeout(() => document.title = 'Waited', 500)</script>",
                )
            }

            else -> {
                page("<p>Text")
            }
        }
    }

    private fun page(body: String) =
        "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n" +
            "<title>Page</title>$body"

    @After
    fun closeServer() = server.close()

    // An address nothing listens on: a port that was free a moment ago.
    private val refused = "http://127.0.0.1:${ServerSocket(0).use { it.localPort }}/"

    private fun page(): WebView =
        activity.window.decorView
            .find()!!

    private fun View.find(): WebView? =
        this as? WebView ?: (this as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).find() }
        }

    private fun open(address: String) {
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).performTextInput(address)
        compose.onNode(hasSetTextAction()).performImeAction()
    }

    private fun awaitText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitGone(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun awaitTitle(title: String) =
        compose.waitUntil(10_000) { compose.runOnUiThread { page().title } == title }

    private fun back() = compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun alertShowsUnderTheSitesNameAndTheScriptContinuesAfterOk() {
        open("$base/alert")
        awaitText("Hello from the page")
        compose.onNodeWithText("127.0.0.1").assertExists()
        compose.onNodeWithText("OK").assertIsFocused()
        compose.press(Key.DirectionCenter)
        awaitGone("Hello from the page")
        awaitTitle("After alert")
        compose.waitUntil(5_000) { page().isFocused }
    }

    @Test
    fun backCancelsAConfirmAndThePageStaysOpen() {
        open("$base/confirm")
        awaitText("Sure?")
        back()
        awaitGone("Sure?")
        awaitTitle("Answer false")
        assertEquals(View.VISIBLE, page().visibility)
    }

    @Test
    fun promptReturnsItsFieldsText() {
        open("$base/prompt")
        awaitText("Name?")
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitTitle("Answer Ada")
    }

    @Test
    fun signInIsAskedInTheAppAndCancellingShowsTheSitesRefusal() {
        open("$base/secret")
        awaitText("This site asks you to sign in.")
        compose.onNodeWithText("User name").assertIsFocused()
        back()
        awaitGone("This site asks you to sign in.")
        compose.waitUntil(5_000) { page().isFocused }
    }

    private fun pressSelect() =
        compose.runOnUiThread {
            val now = SystemClock.uptimeMillis()
            activity.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
            activity.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        }

    @Test
    fun aPageGoesFullScreenAndBackLeavesItOnTheSamePage() {
        open("$base/full")
        awaitTitle("Page")
        compose.waitUntil(5_000) { page().isFocused }
        pressSelect()
        awaitTitle("On")
        back()
        awaitTitle("Off")
        assertEquals("$base/full", compose.runOnUiThread { page().url })
        assertEquals(View.VISIBLE, page().visibility)
    }

    private fun awaitScreenKeptOn(on: Boolean) =
        compose.waitUntil(10_000) {
            val output =
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys window")
            val held = ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
            Regex("mHoldScreenWindow=Window.*rs\\.bonge\\.browsa").containsMatchIn(held) == on
        }

    private fun selectPlaysAndPausesFullScreen(url: String) {
        open(url)
        awaitTitle("Page playing")
        compose.waitUntil(5_000) { page().isFocused }
        pressSelect()
        awaitTitle("Full playing")
        awaitScreenKeptOn(true)
        pressSelect()
        awaitTitle("Full paused")
        awaitScreenKeptOn(false)
        pressSelect()
        awaitTitle("Full playing")
        back()
        awaitTitle("Page playing")
        // What full screen held is let go of a moment later.
        SystemClock.sleep(2_000)
        awaitScreenKeptOn(true)
    }

    @Test
    fun selectPlaysAndPausesAVideoShownFullScreen() = selectPlaysAndPausesFullScreen("$base/video")

    @Test
    fun selectPlaysAndPausesAVideoShownFullScreenFromAFrame() = selectPlaysAndPausesFullScreen("$base/framed")

    @Test
    fun aDownloadShowsANoticeAndNothingElse() {
        open("$base/")
        awaitTitle("Page")
        compose.runOnUiThread { page().loadUrl("$base/file") }
        awaitText("Downloads aren't supported")
        awaitGone("Downloads aren't supported")
    }

    @Test
    fun anAddressForAnotherAppLeavesThePageAndItsHistoryForContinue() {
        open("$base/first")
        awaitTitle("Page")
        compose.runOnUiThread { page().loadUrl("$base/second") }
        compose.waitUntil(10_000) { compose.runOnUiThread { page().url } == "$base/second" }
        compose.waitForIdle()
        back()
        compose.waitUntil(10_000) { compose.runOnUiThread { page().url } == "$base/first" }
        back()
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        compose.waitForIdle()
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).performTextInput("nosuchscheme://nowhere")
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitText("Can't open this kind of link")
        back()
        awaitGone("Can't open this kind of link")
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        assertEquals("$base/first", compose.runOnUiThread { page().url })
        assertEquals(true, compose.runOnUiThread { page().canGoForward() })
    }

    @Test
    fun aFailedFirstPageIsNotAPageToContinueWith() {
        open(refused)
        awaitText("No connection")
        back()
        awaitGone("No connection")
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        compose.waitForIdle()
        assertNoFailedPageToContinueWith()
    }

    @Test
    fun retryingAFirstPageThatFailsAgainStillLeavesWithOneBack() {
        open(refused)
        awaitText("No connection")
        compose.onNodeWithText("Retry").assertIsFocused()
        compose.press(Key.DirectionCenter)
        compose.waitUntil(10_000) { compose.runOnUiThread { page().progress } == 100 }
        awaitText("No connection")
        back()
        awaitGone("No connection")
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        compose.waitForIdle()
        assertNoFailedPageToContinueWith()
    }

    // A page from an earlier test may be there to continue with, under its own title.
    private fun assertNoFailedPageToContinueWith() =
        listOf("Continue: 127.0.0.1", "Continue: Webpage").forEach {
            assertEquals(0, compose.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().size)
        }

    @Test
    fun goBackFromAFailedLinkReturnsToThePageBefore() {
        open("$base/first")
        awaitTitle("Page")
        compose.waitForIdle()
        compose.runOnUiThread { page().loadUrl(refused) }
        awaitText("No connection")
        compose.press(Key.DirectionRight)
        compose.onNodeWithText("Go back").assertIsFocused()
        compose.press(Key.DirectionCenter)
        awaitGone("No connection")
        compose.waitUntil(10_000) { compose.runOnUiThread { page().url } == "$base/first" }
        assertEquals(View.VISIBLE, page().visibility)
    }

    @Test
    fun anUnknownSiteIsReportedAsNotFound() {
        open("http://nosuchsite.invalid/")
        awaitText("Site not found")
    }

    @Test
    fun aLinkFromAnotherAppOpensAsThePageAndBackLeavesItForContinue() {
        val link =
            Intent(Intent.ACTION_VIEW, "$base/first".toUri())
                .setClass(InstrumentationRegistry.getInstrumentation().targetContext, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(link).onActivity { activity = it }
        awaitTitle("Page")
        compose.waitUntil(5_000) { page().isShown && page().isFocused }
        back()
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        assertEquals("$base/first", compose.runOnUiThread { page().url })
    }

    @Test
    fun clearingBrowsingDataAlsoRemovesThePageToContinueWithAndIconsWithoutABookmark() {
        open("$base/first")
        awaitTitle("Page")
        compose.waitUntil(5_000) { page().isShown && page().isFocused }
        back()
        compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Continue", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val icon = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        icon.eraseColor(Color.MAGENTA)

        val sites = listOf("pinned.invalid", "127.0.0.1")

        fun withIcon() = runBlocking { sites.filter { activity.icons.observe(it).first() != null } }
        runBlocking { sites.forEach { activity.icons.Visit(it).favicon(icon) } }
        assertEquals(sites, withIcon())
        val bookmark = runBlocking { activity.bookmarks.add("https://pinned.invalid/", "Pinned", 1) }

        compose.onNodeWithContentDescription("Settings").requestFocus()
        compose.press(Key.DirectionCenter)
        compose.onNodeWithText("Clear browsing data").requestFocus()
        compose.press(Key.DirectionCenter)
        awaitText("Cookies and site data")
        compose.onNodeWithText("Clear").requestFocus()
        compose.press(Key.DirectionCenter)
        awaitGone("Cookies and site data")
        back()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Continue", substring = true).fetchSemanticsNodes().isEmpty()
        }
        try {
            compose.waitUntil(5_000) { withIcon() == listOf("pinned.invalid") }
        } finally {
            runBlocking { activity.bookmarks.remove(bookmark) }
        }
        compose.onNodeWithContentDescription("Settings").assertExists()
    }

    @Test
    fun aPageCannotStartAnotherAppByItself() {
        open("$base/auto")
        awaitTitle("Waited")
        assertEquals(0, compose.onAllNodesWithText("Can't open this kind of link").fetchSemanticsNodes().size)
        assertEquals(View.VISIBLE, page().visibility)
    }

    @Test
    fun aLinkNoAppOpensShowsAnErrorAndGoBackReturnsToStart() {
        open("nosuchscheme://nowhere")
        awaitText("Can't open this kind of link")
        compose.onNodeWithText("Retry").assertIsFocused()
        compose.press(Key.DirectionRight)
        compose.onNodeWithText("Go back").assertIsFocused()
        compose.press(Key.DirectionCenter)
        awaitGone("Can't open this kind of link")
        compose.waitForIdle()
        compose.onNodeWithText("Search or type a web address").assertIsFocused()
    }
}
