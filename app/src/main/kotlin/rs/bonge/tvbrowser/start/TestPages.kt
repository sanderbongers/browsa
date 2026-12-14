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
            "Pointer",
            """
            <style>
              body { margin: 0; font: 32px sans-serif; background: #fff; color: #000; }
              #first { height: 540px; display: flex; flex-direction: column; align-items: center; justify-content: center; }
              button, input { font: inherit; margin: 16px; }
              button:hover { background: #4d9cff; }
              #panel { width: 600px; height: 200px; overflow: auto; border: 2px solid #888; margin: 24px; }
              #wide { width: 4000px; height: 200px; background: linear-gradient(to right, #ccc, #333); }
              #tall { height: 4000px; background: linear-gradient(#eee, #555); }
            </style>
            <div id="first"><button id="button">Tap</button><input id="field" placeholder="Field"></div>
            <div id="panel"><div style="height: 2000px">Scrolling panel</div></div>
            <div id="wide"></div>
            <div id="tall"></div>
            <script>
              const report = (text) => tvBrowser.postMessage("page " + text);
              const button = document.getElementById("button");
              const panel = document.getElementById("panel");
              button.onclick = () => report("click");
              button.onmouseenter = () => report("hover");
              document.getElementById("field").onfocus = () => report("field focused");
              addEventListener("pointerdown", (e) => report(`pointerdown ${'$'}{e.pointerType} ${'$'}{e.clientX},${'$'}{e.clientY}`));
              addEventListener("keydown", (event) => report("keydown " + event.key));
              document.addEventListener("scrollend", (e) => report(e.target === panel
                ? "panel scrolled to " + panel.scrollTop
                : `page scrolled to ${'$'}{scrollX},${'$'}{scrollY}`), true);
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
