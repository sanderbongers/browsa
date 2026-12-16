package rs.bonge.tvbrowser.data.history

import java.text.Normalizer

/**
 * The full-text query for what was typed: every word must start a word of the title or address, so "nos nie" finds
 * "NOS Nieuws". Null when nothing typed is a word.
 */
fun ftsQuery(typed: String): String? {
    val words = wordsOf(typed)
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

/**
 * Whether a page matches what was typed by the rules of [HistoryDao.suggest], except that the "https://" and "www."
 * most addresses start with count only when typed. Otherwise "h" and "w" would match nearly every page.
 */
fun matchesTyped(
    typed: String,
    title: String,
    url: String,
): Boolean {
    if (typed.isBlank()) return false
    val start = typed.trim()
    val address = if ("://" in start) url else url.substringAfter("://")
    val shown = if (start.startsWith("www", ignoreCase = true)) address else address.removePrefix("www.")
    if (shown.contains(start, ignoreCase = true)) return true
    val words = wordsOf(typed).map(::fold)
    val page = wordsOf("$title $shown").map(::fold)
    return words.isNotEmpty() && words.all { word -> page.any { it.startsWith(word) } }
}

private fun wordsOf(text: String): List<String> = text.split(NonWord).filter { it.isNotEmpty() }

/** Without case and accents, as the index's unicode61 tokenizer folds them. */
private fun fold(word: String): String =
    Normalizer.normalize(word, Normalizer.Form.NFD).replace(Accents, "").lowercase()

private val Accents = Regex("\\p{Mn}+")
private val NonWord = Regex("[^\\p{L}\\p{N}]+")
