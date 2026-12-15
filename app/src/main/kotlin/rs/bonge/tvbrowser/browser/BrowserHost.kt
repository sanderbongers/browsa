package rs.bonge.tvbrowser.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

internal const val TAG = "TvBrowser"

// A reserved name (RFC 2606) that no real site has: WebView reports drawn pages under it.
private const val DRAWN_PAGE_ORIGIN = "https://tvbrowser.invalid/"
private const val PAUSE_MEDIA = "window.tvBrowserPauseMedia && tvBrowserPauseMedia()"
private const val MAX_SAVED_STATE = 256 * 1024
private const val KEY_PAGE = "page"
private const val KEY_FIRST = "firstHistoryIndex"
private const val KEY_CURRENT = "currentHistoryIndex"

/**
 * Owns the activity's WebView: creates it, replaces it when its renderer dies, pauses it while the app is away, saves
 * and restores its history, and destroys it with the activity (SPEC 11.2).
 */
class BrowserHost(
    private val context: Context,
    private val onRemoteKey: (KeyEvent) -> Boolean,
    /** A page finished loading, for Continue (SPEC 8.4). The title is empty when the page has none. */
    private val onPageLoaded: (url: String, title: String) -> Unit,
) {
    private val script =
        context.assets
            .open("page.js")
            .bufferedReader()
            .use { it.readText() }
    private val documentStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    var progress by mutableIntStateOf(100)
        private set

    /** Whether the page is on screen, as the back stack decides. */
    var showingPage by mutableStateOf(false)

    /** The address of the page in the WebView, which stays loaded while other screens show. */
    var pageUrl by mutableStateOf<String?>(null)
        private set
    var pageTitle by mutableStateOf("")
        private set
    var crashedUrl by mutableStateOf<String?>(null)
        private set
    var longPresses by mutableIntStateOf(0)
        private set
    var webView by mutableStateOf(createWebView())
        private set

    // Where the page opened from the start screen entered the history, or null until it has. Back from there returns
    // to the start screen. A reload or a replaced entry adds no index, so it is read when the history changes.
    private var firstHistoryIndex: Int? = null
    private var paused = false

    val acceptsPageKeys get() = showingPage && crashedUrl == null

    fun open(url: String) {
        startPage()
        webView.loadUrl(url)
    }

    /**
     * Shows [html] under [DRAWN_PAGE_ORIGIN], so it has a web origin and the page script runs in it, but is never taken
     * for a page to return to.
     */
    fun openHtml(html: String) {
        startPage()
        webView.loadDataWithBaseURL(DRAWN_PAGE_ORIGIN, html, "text/html", "utf-8", null)
    }

    /**
     * Back on a page: one step back in its history. False on the first page, where Back returns to the start screen
     * and the page stays loaded for Continue (SPEC 4.3).
     */
    fun back(): Boolean {
        val first = firstHistoryIndex
        if (crashedUrl == null && first != null && webView.copyBackForwardList().currentIndex > first) {
            webView.goBack()
            return true
        }
        if (first == null) webView.stopLoading()
        crashedUrl = null
        return false
    }

    /** Pauses media, the page and its timers while the app is not on screen (C11). */
    fun pause() {
        if (paused) return
        paused = true
        webView.evaluateJavascript(PAUSE_MEDIA, null)
        webView.onPause()
        webView.pauseTimers()
    }

    fun resume() {
        if (!paused) return
        paused = false
        webView.resumeTimers()
        webView.onResume()
    }

    /**
     * Saves the page's history from where it was opened, without forward entries, if the WebView can keep it under
     * [MAX_SAVED_STATE]: the whole saved state must stay under Android's 1 MB limit.
     */
    fun saveState(out: Bundle) {
        val first = firstHistoryIndex ?: return
        if (crashedUrl != null || !WebViewFeature.isFeatureSupported(WebViewFeature.SAVE_STATE)) return
        val page = Bundle()
        WebViewCompat.saveState(webView, page, MAX_SAVED_STATE, false)
        if (page.isEmpty) return
        out.putBundle(KEY_PAGE, page)
        out.putInt(KEY_FIRST, first)
        out.putInt(KEY_CURRENT, webView.copyBackForwardList().currentIndex)
    }

    /** Restores what [saveState] saved after the process was killed, and returns whether a page came back. */
    fun restoreState(saved: Bundle): Boolean {
        val page = saved.getBundle(KEY_PAGE) ?: return false
        val restored = webView.restoreState(page) ?: return false
        // Known now, so Continue returns to the restored page instead of loading it again.
        pageUrl = restored.currentItem?.url?.takeIf(::isWebAddress)
        pageTitle = restored.currentItem?.title.orEmpty()
        // Entries that did not fit were dropped from the oldest end, which moves the first page's place.
        val dropped = saved.getInt(KEY_CURRENT) + 1 - restored.size
        firstHistoryIndex = (saved.getInt(KEY_FIRST) - dropped).coerceAtLeast(0)
        return true
    }

    fun retry() {
        val url = crashedUrl ?: return
        open(url)
    }

    fun markLongPress() {
        longPresses++
    }

    fun destroy() = discard(webView)

    private fun startPage() {
        crashedUrl = null
        firstHistoryIndex = null
    }

    @SuppressLint("SetJavaScriptEnabled") // A browser runs the scripts of the pages it shows.
    private fun createWebView() =
        PageWebView(context, onRemoteKey).apply {
            // With the wrap_content height a view gets by default, WebView lays pages out at zero height: 100vh is 0.
            layoutParams =
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // By default a page shown again scrolls to its first link, which gets the focus.
            settings.setNeedInitialFocus(false)
            webViewClient = Client()
            webChromeClient = ChromeClient()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(
                    this,
                    "tvBrowser",
                    setOf("*"),
                ) { _, message, origin, isMainFrame, _ ->
                    Log.d(TAG, "Script ran: ${message.data} (origin $origin, main frame $isMainFrame)")
                }
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, script, setOf("*"))
            }
            Log.d(TAG, "WebView created, document start script supported: $documentStartScript")
        }

    // about:blank and pages the app draws are not pages to return to.
    private fun isWebAddress(url: String) =
        (url.startsWith("https://") || url.startsWith("http://")) && !url.startsWith(DRAWN_PAGE_ORIGIN)

    private fun discard(view: WebView) {
        // Without this, what Compose focuses next works but is not drawn as focused (seen after chrome://crash).
        view.clearFocus()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private inner class Client : WebViewClient() {
        override fun doUpdateVisitedHistory(
            view: WebView,
            url: String?,
            isReload: Boolean,
        ) {
            if (view !== webView) return
            if (firstHistoryIndex == null) firstHistoryIndex = view.copyBackForwardList().currentIndex
            pageUrl = url?.takeIf(::isWebAddress)
            pageTitle = view.title.orEmpty()
        }

        override fun onPageFinished(
            view: WebView,
            url: String?,
        ) {
            if (view !== webView || url == null) return
            pageTitle = view.title.orEmpty()
            if (isWebAddress(url)) onPageLoaded(url, pageTitle)
        }

        override fun onPageStarted(
            view: WebView,
            url: String?,
            favicon: Bitmap?,
        ) {
            if (!documentStartScript) view.evaluateJavascript(script, null)
        }

        // Without this the renderer's death takes the app down with it.
        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail,
        ): Boolean {
            Log.w(TAG, "Renderer gone, crashed: ${detail.didCrash()}, url: ${view.url}")
            val current = view === webView
            val url = view.url
            discard(view)
            if (current) {
                crashedUrl = url ?: "about:blank"
                progress = 100
                // The new WebView is blank, so Continue must load the page again instead of showing it.
                pageUrl = null
                pageTitle = ""
                firstHistoryIndex = null
                webView = createWebView()
            }
            return true
        }
    }

    private inner class ChromeClient : WebChromeClient() {
        override fun onProgressChanged(
            view: WebView,
            newProgress: Int,
        ) {
            if (view === webView) progress = newProgress
        }

        override fun onReceivedTitle(
            view: WebView,
            title: String?,
        ) {
            if (view === webView) pageTitle = title.orEmpty()
        }
    }
}
