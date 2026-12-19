package rs.bonge.tvbrowser.address

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONException
import rs.bonge.tvbrowser.data.readAtMost
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** Where the search engine's own suggestions come from. Throws [IOException] when they cannot be read. */
fun interface SuggestionSource {
    suspend fun suggest(url: String): List<String>
}

/**
 * Fetches suggestions from a search engine (SPEC 8.4), without cookies. Cancelling returns at once: the request cannot
 * be interrupted, and waiting for it would hold up the suggestions for what is typed next.
 */
class EngineSuggestions
    @Inject
    constructor() : SuggestionSource {
        override suspend fun suggest(url: String): List<String> =
            suspendCancellableCoroutine { waiting ->
                val io = Dispatchers.IO.asExecutor()
                val connection = URL(url).openConnection() as HttpURLConnection
                waiting.invokeOnCancellation { io.execute(connection::disconnect) }
                io.execute { waiting.resumeWith(runCatching { parseSuggestions(read(connection)) }) }
            }

        private fun read(connection: HttpURLConnection): String =
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.inputStream.use { it.readAtMost(MAX_ANSWER).decodeToString() }
            } finally {
                connection.disconnect()
            }
    }

/** Reads the OpenSearch format all engines answer in: `["typed", ["suggestion", ...], ...]`. */
fun parseSuggestions(body: String): List<String> =
    try {
        val found = JSONArray(body).getJSONArray(1)
        List(found.length(), found::opt).filterIsInstance<String>().filter { it.isNotBlank() }
    } catch (e: JSONException) {
        throw IOException("Not a list of suggestions", e)
    }

private const val TIMEOUT_MS = 2_000
private const val MAX_ANSWER = 64 * 1024
