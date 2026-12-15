package rs.bonge.tvbrowser.sites

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteTest {
    @Test
    fun takesTheDomainFromTheAddress() {
        fun domain(url: String) = siteOf(url, "Title").domain
        assertEquals("nos.nl", domain("https://www.nos.nl/nieuws?page=2#top"))
        assertEquals("localhost", domain("http://localhost:8080/"))
        assertEquals("example.com", domain("https://user:secret@example.com?q=a@b"))
        assertEquals("[::1]", domain("http://[::1]:8080/"))
        assertEquals("about:blank", domain("about:blank"))
    }

    @Test
    fun namesAPageWithoutATitleAfterItsDomain() {
        assertEquals("nos.nl", siteOf("https://nos.nl/", " ").title)
        assertEquals("NOS", siteOf("https://nos.nl/", "NOS").title)
    }
}
