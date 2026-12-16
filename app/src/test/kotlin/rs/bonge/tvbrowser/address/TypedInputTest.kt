package rs.bonge.tvbrowser.address

import org.junit.Assert.assertEquals
import org.junit.Test

class TypedInputTest {
    private fun opens(
        typed: String,
        url: String,
    ) = assertEquals(typed, TypedInput.Address(url), readInput(typed))

    private fun searches(typed: String) = assertEquals(typed, TypedInput.Search(typed.trim()), readInput(typed))

    @Test
    fun opensAddressesWithAScheme() {
        opens("https://nos.nl/nieuws?a=b#c", "https://nos.nl/nieuws?a=b#c")
        opens("  http://nos.nl ", "http://nos.nl")
        opens("HTTPS://nos.nl", "HTTPS://nos.nl")
        opens("http://router/", "http://router/")
        opens("https://nos.nl/a b", "https://nos.nl/a%20b")
        opens("market://details?id=a.b", "market://details?id=a.b")
        opens("intent:#Intent;end", "intent:#Intent;end")
    }

    @Test
    fun addsHttpsToHosts() {
        opens("nos.nl", "https://nos.nl")
        opens("www.bnr.nl/nieuws", "https://www.bnr.nl/nieuws")
        opens("nos.nl?q=1.5", "https://nos.nl?q=1.5")
        opens("nos.nl:8080/a", "https://nos.nl:8080/a")
        opens("youtube.com/@nos", "https://youtube.com/@nos")
        opens("münchen.de", "https://münchen.de")
        opens("пример.рф", "https://пример.рф")
        opens("example.xn--p1ai", "https://example.xn--p1ai")
        opens("localhost", "https://localhost")
        opens("localhost:8080", "https://localhost:8080")
        opens("192.168.1.7", "https://192.168.1.7")
        opens("192.168.1.7:80/a", "https://192.168.1.7:80/a")
        opens("[::1]:8080", "https://[::1]:8080")
    }

    @Test
    fun searchesForTheRest() {
        listOf(
            "weer",
            "weer amsterdam",
            "nos.nl nieuws",
            "what is nos.nl",
            "3.14",
            "1.2.3",
            "300.1.1.1",
            "nos.",
            ".nl",
            "a..nl",
            "x.y",
            "site:nos.nl",
            "c: drive",
            "name@example.com",
            "https://",
            "wat is https://",
            "[abc]",
            "and/or",
            "?",
        ).forEach(::searches)
    }

    @Test
    fun ignoresBlankInputAndScripts() {
        listOf("", "   ", "javascript:alert(1)", " JavaScript:alert(1)", "javascript://nos.nl/%0aalert(1)").forEach {
            assertEquals(it, TypedInput.None, readInput(it))
        }
    }
}
