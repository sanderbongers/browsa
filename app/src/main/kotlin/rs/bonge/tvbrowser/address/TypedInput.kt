package rs.bonge.tvbrowser.address

/** What typed input means (SPEC 7.8). */
sealed interface TypedInput {
    data class Address(
        val url: String,
    ) : TypedInput

    data class Search(
        val terms: String,
    ) : TypedInput

    /** Nothing to open: blank input, or `javascript:`, which would run in the page that is open. */
    data object None : TypedInput
}

fun readInput(typed: String): TypedInput {
    val input = typed.trim()
    return when {
        input.isEmpty() || input.startsWith("javascript:", ignoreCase = true) -> TypedInput.None

        HasScheme.containsMatchIn(input) -> TypedInput.Address(input.replace(" ", "%20"))

        input.none(
            Char::isWhitespace,
        ) && isHost(input.takeWhile { it !in "/?#" }) -> TypedInput.Address("https://$input")

        else -> TypedInput.Search(input)
    }
}

/** Whether typed text could be the start of an address, such as "mybank.c" or "nas/photos". */
fun mayBecomeAddress(typed: String): Boolean {
    val input = typed.trim()
    return input.none(Char::isWhitespace) && input.any { it in "./:@" }
}

/** Whether [text] is a host to open, optionally with a port: a domain name, `localhost` or an IP address. */
private fun isHost(text: String): Boolean {
    val host = text.replace(Port, "")
    val ipv4 = Ipv4.matchEntire(host)
    return when {
        ipv4 != null -> ipv4.groupValues.drop(1).all { it.toInt() <= 255 }
        else -> host.equals("localhost", ignoreCase = true) || Ipv6.matches(host) || DomainName.matches(host)
    }
}

// Without "//" only these are schemes, so "site:nos.nl" and "localhost:8080" are not.
private val HasScheme =
    Regex("^([a-z][a-z0-9+.-]*://[^\\s/]|(about|data|intent|mailto|tel):\\S)", RegexOption.IGNORE_CASE)
private val Port = Regex(":\\d{1,5}$")
private val Ipv4 = Regex("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})")
private val Ipv6 = Regex("\\[[0-9a-fA-F:.]*:[0-9a-fA-F:.]*]")

// The last part is two or more letters, or the encoded form of a name in another script.
private val DomainName = Regex("([\\p{L}\\p{N}_-]+\\.)+(\\p{L}{2,}|xn--[a-zA-Z0-9-]+)\\.?")
