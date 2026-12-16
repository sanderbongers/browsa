package rs.bonge.tvbrowser.address

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.system.measureTimeMillis

class EngineSuggestionsTest {
    private val engine = EngineSuggestions()

    private fun server() = ServerSocket(0, 1, InetAddress.getLoopbackAddress())

    private val ServerSocket.url get() = "http://127.0.0.1:$localPort/"

    @Test
    fun cancellingDoesNotWaitForASlowEngine() =
        runBlocking {
            server().use { silent ->
                val asking = launch(Dispatchers.Default) { engine.suggest(silent.url) }
                // Returns once the request is under way, and the engine never answers it.
                silent.accept().use {
                    val waited = measureTimeMillis { asking.cancelAndJoin() }
                    assertTrue("waited $waited ms", waited < 1_000)
                }
            }
        }

    @Test
    fun anEngineOutOfReachIsAnIOException() {
        val closed = server().also { it.close() }
        assertThrows(IOException::class.java) { runBlocking { engine.suggest(closed.url) } }
    }
}
