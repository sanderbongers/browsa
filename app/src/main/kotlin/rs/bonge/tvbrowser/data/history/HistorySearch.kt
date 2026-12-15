package rs.bonge.tvbrowser.data.history

/**
 * The full-text query for what was typed: every word must start a word of the title or address, so "nos nie" finds
 * "NOS Nieuws". Null when nothing typed is a word.
 */
fun ftsQuery(typed: String): String? {
    val words = typed.split(NonWord).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    // Each word is quoted, so it is taken as text and never as an FTS operator such as OR or NEAR. The star inside the
    // quotes makes it a prefix, as FTS4 writes it.
    return words.joinToString(" ") { "\"$it*\"" }
}

/** The LIKE pattern that finds [typed] anywhere in an address, with LIKE's wildcards escaped by a backslash. */
fun likePattern(typed: String): String {
    val escaped =
        typed
            .trim()
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    return "%$escaped%"
}

private val NonWord = Regex("[^\\p{L}\\p{N}]+")
