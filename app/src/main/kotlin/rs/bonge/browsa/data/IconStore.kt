package rs.bonge.browsa.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AtomicFile
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class SiteIcon(
    val bitmap: Bitmap,
    val small: Boolean,
    val color: Int?,
)

/** The icons of SPEC 8.3. Only WebView visits can fetch one. */
class IconStore(
    private val directory: File,
) {
    private val changes = MutableSharedFlow<String>()
    private val memory = LruCache<String, SiteIcon>(24)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val downloads = Dispatchers.IO.limitedParallelism(2)
    private val pending = mutableListOf<Visit>()

    fun observe(domain: String): Flow<SiteIcon?> =
        changes
            .onSubscription { emit(domain) }
            .filter { it == domain }
            .map { read(domain) }
            .flowOn(disk)

    /** Both callbacks belong to one page, in either order. The touch icon wins if it decodes. */
    inner class Visit(
        val domain: String,
    ) {
        private var savedFavicon = false
        private var savedTouch = false

        suspend fun favicon(bitmap: Bitmap) {
            save(bitmap, touch = false)
        }

        suspend fun touch(url: String) {
            withContext(disk) {
                if (savedTouch || (!savedFavicon && !needsRefresh())) return@withContext
                pending.add(this@Visit)
                try {
                    val bitmap = withContext(downloads) { download(url) } ?: return@withContext
                    // Cleared during the download.
                    if (this@Visit !in pending) return@withContext
                    save(bitmap, touch = true)
                } finally {
                    pending.remove(this@Visit)
                }
            }
        }

        private fun needsRefresh(): Boolean {
            val file = existing(domain) ?: return true
            return System.currentTimeMillis() - file.lastModified() > MAX_AGE || read(domain) == null
        }

        private suspend fun save(
            bitmap: Bitmap,
            touch: Boolean,
        ) {
            val changed =
                withContext(disk) {
                    if (savedTouch || bitmap.isRecycled) return@withContext false
                    // A favicon saved during the download must not displace a touch icon.
                    if (!touch && (savedFavicon || !needsRefresh())) return@withContext false
                    val small = minOf(bitmap.width, bitmap.height) < SMALL
                    val scaled = square(bitmap)
                    if (!scaled.hasContent()) return@withContext false
                    val target = file(domain, small)
                    if (!write(target, scaled)) return@withContext false
                    file(domain, !small).delete()
                    memory.put(domain, icon(scaled, small))
                    if (touch) {
                        // Supersede older downloads for this domain only after a successful write.
                        for (visit in pending) {
                            if (visit.domain == domain) visit.savedTouch = true
                            if (visit === this@Visit) break
                        }
                    } else {
                        savedFavicon = true
                    }
                    true
                }
            if (changed) changes.emit(domain)
        }
    }

    /** Deletes the icons of all sites but [domains], including those still being downloaded. */
    suspend fun keepOnly(domains: Set<String>) =
        withContext(disk) {
            pending.removeAll { it.domain !in domains }
            for (domain in memory.snapshot().keys) if (domain !in domains) memory.remove(domain)
            val kept = domains.map(::key).toSet()
            val files = directory.listFiles().orEmpty().filter { it.name.substringBefore('.') !in kept }
            // Tries them all before reporting one that stayed.
            if (files.count { !it.delete() } > 0) throw IOException("Could not delete every icon")
        }

    private fun read(domain: String): SiteIcon? {
        memory.get(domain)?.let { return it }
        val file = existing(domain) ?: return null
        val bitmap =
            try {
                file.inputStream().use { decode(it.readAtMost(MAX_BYTES + 1)) }
            } catch (_: IOException) {
                null
            } ?: return null
        if (bitmap.width != SIZE || bitmap.height != SIZE || !bitmap.hasContent()) return null
        return icon(bitmap, file.name.endsWith(".small.png")).also { memory.put(domain, it) }
    }

    private fun existing(domain: String) =
        listOf(file(domain, false), file(domain, true)).filter { it.isFile }.maxByOrNull { it.lastModified() }

    // The PNG is always 192 px, so keep its original size class in the name.
    private fun file(
        domain: String,
        small: Boolean,
    ): File {
        val key = key(domain)
        return File(directory, if (small) "$key.small.png" else "$key.png")
    }

    private fun key(domain: String) =
        MessageDigest.getInstance("SHA-256").digest(domain.encodeToByteArray()).toHexString()

    private fun write(
        target: File,
        bitmap: Bitmap,
    ): Boolean {
        val file = AtomicFile(target)
        return try {
            val output = file.startWrite()
            try {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException()
                file.finishWrite(output)
                true
            } catch (e: IOException) {
                file.failWrite(output)
                false
            }
        } catch (_: IOException) {
            false
        }
    }
}

private fun icon(
    bitmap: Bitmap,
    small: Boolean,
): SiteIcon {
    val palette = Palette.from(bitmap).generate()
    return SiteIcon(bitmap, small, palette.vibrantSwatch?.rgb ?: palette.mutedSwatch?.rgb)
}

private fun Bitmap.hasContent(): Boolean {
    if (!hasAlpha()) return true
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return pixels.any { it ushr 24 != 0 }
}

private fun square(source: Bitmap): Bitmap {
    val result = createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val ratio = SIZE.toFloat() / maxOf(source.width, source.height)
    val x = (SIZE - source.width * ratio) / 2
    val y = (SIZE - source.height * ratio) / 2
    Canvas(result).drawBitmap(source, null, RectF(x, y, SIZE - x, SIZE - y), Paint(Paint.FILTER_BITMAP_FLAG))
    return result
}

private fun download(address: String): Bitmap? {
    try {
        val url = URL(address)
        if (url.protocol !in setOf("https", "http") || url.host.isBlank() || url.userInfo != null) return null
        val connection = url.openConnection() as HttpURLConnection
        try {
            val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                connection.contentLengthLong > MAX_BYTES
            ) {
                return null
            }
            return connection.inputStream.use { input ->
                val bytes = ByteArray(MAX_BYTES + 1)
                var count = 0
                while (count <= MAX_BYTES && SystemClock.elapsedRealtime() < deadline) {
                    val n = input.read(bytes, count, bytes.size - count)
                    if (n < 0) return decode(bytes.copyOf(count))
                    count += n
                }
                null
            }
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
}

private fun decode(bytes: ByteArray): Bitmap? {
    if (bytes.size > MAX_BYTES) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth !in 1..MAX_SIDE || options.outHeight !in 1..MAX_SIDE) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > SIZE * 2) options.inSampleSize *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private const val TIMEOUT_MS = 4_000
private const val MAX_BYTES = 1024 * 1024
private const val MAX_SIDE = 4096
private const val SIZE = 192
private const val SMALL = 96
private val MAX_AGE = TimeUnit.DAYS.toMillis(30)
