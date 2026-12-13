package rs.bonge.tvbrowser.start

import rs.bonge.tvbrowser.browser.BrowserHost

/** What the stage 1 site picker offers: the test sites of SPEC section 18 and pages that probe the engine. */
sealed interface TestPage {
    val title: String

    fun openIn(host: BrowserHost)

    data class Site(
        override val title: String,
        val url: String,
    ) : TestPage {
        override fun openIn(host: BrowserHost) = host.open(url)
    }

    data class Html(
        override val title: String,
        val html: String,
    ) : TestPage {
        override fun openIn(host: BrowserHost) = host.openHtml(html)
    }
}

val testPages =
    listOf(
        TestPage.Site("bnr.nl", "https://www.bnr.nl/"),
        TestPage.Site("youtube.com", "https://www.youtube.com/"),
        TestPage.Site("dumpert.nl", "https://www.dumpert.nl/"),
        TestPage.Html(
            "Frames",
            """
            <h1>Frames</h1>
            <iframe src="https://example.org/" width="600" height="200"></iframe>
            <iframe srcdoc="<p>Inline frame</p>" width="600" height="80"></iframe>
            """.trimIndent(),
        ),
        TestPage.Html(
            "Keys",
            """
            <button id="button" autofocus style="font-size: 32px">Press Select</button>
            <script>
              const report = (text) => tvBrowser.postMessage("page " + text);
              document.getElementById("button").onclick = () => report("click");
              addEventListener("keydown", (event) => report("keydown " + event.key));
              addEventListener("keyup", (event) => report("keyup " + event.key));
            </script>
            """.trimIndent(),
        ),
        TestPage.Site("Plain http", "http://neverssl.com/"),
        TestPage.Html(
            "Colour scheme",
            """
            <style>
              body { background: #fff; color: #000; font: 32px sans-serif; }
              @media (prefers-color-scheme: dark) { body { background: #000; color: #fff; } }
            </style>
            <p id="scheme"></p>
            <script>
              document.getElementById("scheme").textContent =
                "prefers-color-scheme: " + (matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light");
            </script>
            """.trimIndent(),
        ),
        TestPage.Site("Crash the renderer", "chrome://crash"),
    )
