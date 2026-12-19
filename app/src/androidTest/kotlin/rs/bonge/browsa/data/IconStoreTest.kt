package rs.bonge.browsa.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory

class IconStoreTest {
    private val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    private val directory = createTempDirectory(cache.toPath()).toFile()
    private val store = IconStore(directory)
    private val domain = "example.org"

    private fun bitmap(
        size: Int,
        color: Int,
    ) = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }

    private fun png(
        size: Int,
        color: Int,
    ) = ByteArrayOutputStream()
        .apply {
            bitmap(size, color).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()

    private fun serve(
        body: ByteArray,
        beforeReply: suspend () -> Unit = {},
        test: suspend (String, AtomicInteger) -> Unit,
    ) {
        val requests = AtomicInteger()
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    try {
                        server.accept().use { socket ->
                            socket.getInputStream().bufferedReader().readLine()
                            requests.incrementAndGet()
                            runBlocking { beforeReply() }
                            val head = "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                            socket.getOutputStream().write(head.toByteArray() + body)
                        }
                    } catch (_: IOException) {
                        // The client or the test closed the socket.
                    }
                }
            }
            runBlocking { test("http://127.0.0.1:${server.localPort}/touch.png", requests) }
        }
    }

    @Test
    fun touchReplacesSmallFaviconAndSurvivesRestart() =
        serve(png(512, Color.BLUE)) { url, requests ->
            val visit = store.Visit(domain)
            visit.favicon(bitmap(32, Color.RED))
            assertTrue(IconStore(directory).observe(domain).first()!!.small)
            visit.touch(url)
            visit.favicon(bitmap(32, Color.RED))
            val fresh = IconStore(directory)
            val icon = fresh.observe(domain).first()!!
            assertFalse(icon.small)
            assertEquals(192, icon.bitmap.width)
            assertEquals(Color.BLUE, icon.bitmap.getPixel(96, 96))
            assertNotNull(icon.color)
            fresh.Visit(domain).touch(url)
            assertEquals(1, requests.get())
            assertNull(fresh.observe("elsewhere.test").first())

            val file = directory.listFiles()!!.single()
            assertTrue(file.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(31)))
            fresh.Visit(domain).touch(url)
            assertEquals(2, requests.get())
        }

    @Test
    fun invalidOrOversizedTouchKeepsFavicon() {
        val tooLarge = png(256, Color.BLUE).copyOf(1024 * 1024 + 1)
        for ((i, body) in listOf("broken".toByteArray(), tooLarge).withIndex()) {
            val name = "$i.example.org"
            serve(body) { url, requests ->
                val visit = store.Visit(name)
                visit.touch(url)
                assertEquals(1, requests.get())
                visit.favicon(bitmap(95, Color.RED))
                val icon = store.observe(name).first()!!
                assertTrue(icon.small)
                assertEquals(Color.RED, icon.bitmap.getPixel(96, 96))
            }
        }
    }

    @Test
    fun touchWinsWhenAnotherPageSavesAFaviconDuringDownload() =
        serve(png(192, Color.BLUE), beforeReply = { store.Visit(domain).favicon(bitmap(32, Color.RED)) }) { url, _ ->
            store.Visit(domain).touch(url)
            val icon = store.observe(domain).first()!!
            assertEquals(Color.BLUE, icon.bitmap.getPixel(96, 96))
        }

    @Test
    fun lateDownloadDoesNotReplaceNewerTouch() {
        val newer =
            suspend {
                serve(png(192, Color.GREEN)) { url, _ -> store.Visit(domain).touch(url) }
            }
        serve(png(192, Color.BLUE), beforeReply = newer) { url, _ ->
            store.Visit(domain).touch(url)
            val icon = store.observe(domain).first()!!
            assertEquals(Color.GREEN, icon.bitmap.getPixel(96, 96))
        }
    }

    @Test
    fun transparentPlaceholdersLeaveTheLetterOrFaviconVisible() =
        serve(png(1, Color.TRANSPARENT)) { url, _ ->
            val visit = store.Visit(domain)
            visit.favicon(bitmap(32, Color.TRANSPARENT))
            assertNull(store.observe(domain).first())
            visit.favicon(bitmap(32, Color.RED))
            visit.touch(url)
            val icon = store.observe(domain).first()!!
            assertEquals(Color.RED, icon.bitmap.getPixel(96, 96))
        }

    @Test
    fun lateFaviconCannotReplaceTouch() =
        serve(png(96, Color.BLUE)) { url, _ ->
            val visit = store.Visit(domain)
            visit.touch(url)
            visit.favicon(bitmap(32, Color.RED))
            assertEquals(
                Color.BLUE,
                store
                    .observe(domain)
                    .first()!!
                    .bitmap
                    .getPixel(96, 96),
            )
        }

    @Test
    fun brokenFileIsReplacedOnNextVisit() =
        runBlocking {
            store.Visit(domain).favicon(bitmap(96, Color.BLUE))
            directory.listFiles()!!.single().writeText("broken")
            val fresh = IconStore(directory)
            assertNull(fresh.observe(domain).first())
            fresh.Visit(domain).favicon(bitmap(96, Color.GREEN))
            val icon = fresh.observe(domain).first()!!
            assertFalse(icon.small)
            assertEquals(Color.GREEN, icon.bitmap.getPixel(96, 96))
        }

    @Test
    fun keepOnlyDeletesEveryOtherIconFromMemoryAndDisk() =
        runBlocking {
            for (name in listOf("kept.test", "gone.test")) store.Visit(name).favicon(bitmap(96, Color.BLUE))
            store.Visit("small.test").favicon(bitmap(32, Color.RED))
            store.keepOnly(setOf("kept.test"))
            for (icons in listOf(store, IconStore(directory))) {
                assertNotNull(icons.observe("kept.test").first())
                assertNull(icons.observe("gone.test").first())
                assertNull(icons.observe("small.test").first())
            }
            assertEquals(1, directory.listFiles()!!.size)
        }

    @Test
    fun anIconClearedDuringItsDownloadIsNotSavedButTheNextVisitIs() {
        var clear = true
        serve(png(192, Color.BLUE), beforeReply = { if (clear) store.keepOnly(emptySet()) }) { url, _ ->
            val visit = store.Visit(domain)
            visit.touch(url)
            assertNull(store.observe(domain).first())
            assertTrue(directory.listFiles()!!.isEmpty())
            clear = false
            visit.touch(url)
            assertNotNull(store.observe(domain).first())
        }
    }

    @Test
    fun aKeptSiteStillSavesItsIconAfterAClearDuringTheDownload() =
        serve(png(192, Color.BLUE), beforeReply = { store.keepOnly(setOf(domain)) }) { url, _ ->
            store.Visit(domain).touch(url)
            assertNotNull(store.observe(domain).first())
        }
}
