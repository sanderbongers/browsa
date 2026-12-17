package rs.bonge.tvbrowser

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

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
        val voiceBounds = compose.onNodeWithContentDescription("Voice search").getUnclippedBoundsInRoot()
        compose.press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(fieldBounds, search().getUnclippedBoundsInRoot())
        assertEquals(voiceBounds, compose.onNodeWithContentDescription("Voice search").getUnclippedBoundsInRoot())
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
            val head = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n"
            socket.use { it.getOutputStream().write("$head<title>Page $path</title>$links<p>Text".toByteArray()) }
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

    private fun waitForZoom(percent: Int) =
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
            // Another site, for the zoom.
            val second = "http://localhost:${server.localPort}/second"
            openFromStart(first)
            waitForPage(first)

            // Letting go of Select opens nothing, and holding it again closes the controls.
            holdSelect()
            val address = compose.onNodeWithText("Page /first")
            address.assertIsFocused()
            assertEquals(View.VISIBLE, page().visibility)
            compose.onNode(hasSetTextAction()).assertDoesNotExist()
            holdSelect()
            address.assertDoesNotExist()
            waitForPage(first)

            // Back closes the controls and not the page.
            holdSelect()
            compose.onNodeWithContentDescription("Zoom").requestFocus()
            compose.press(Key.DirectionCenter)
            compose.onNodeWithText("Zoom 125%").assertExists()
            waitForZoom(125)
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
            waitForZoom(100)
            back()
            waitForPage(first)
            waitForZoom(125)
            back()
            compose.waitUntil(5_000) { page().visibility == View.INVISIBLE }
            compose.waitForIdle()
            search().assertIsFocused()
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
