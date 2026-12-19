package rs.bonge.tvbrowser.data

import java.io.InputStream

/** Reads up to [limit] bytes, fewer when the stream ends before. */
internal fun InputStream.readAtMost(limit: Int): ByteArray {
    val bytes = ByteArray(limit)
    var size = 0
    while (size < limit) {
        val read = read(bytes, size, limit - size)
        if (read < 0) break
        size += read
    }
    return bytes.copyOf(size)
}
