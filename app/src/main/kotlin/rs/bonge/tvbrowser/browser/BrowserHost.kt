package rs.bonge.tvbrowser.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebBackForwardList
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import rs.bonge.tvbrowser.data.IconStore
import rs.bonge.tvbrowser.history.HistoryViewModel
import rs.bonge.tvbrowser.navigation.Navigator
import rs.bonge.tvbrowser.navigation.Screen
import rs.bonge.tvbrowser.sites.domainOf

internal const val TAG = "TvBrowser"

// A reserved name (RFC 2606) that no real site has: WebView reports drawn pages under it.
private const val DRAWN_PAGE_ORIGIN = "https://tvbrowser.invalid/"
private const val PAUSE_MEDIA = "window.tvBrowserPauseMedia && tvBrowserPauseMedia()"
private const val MAX_SAVED_STATE = 256 * 1024
private const val KEY_PAGE = "page"
private const val KEY_FIRST = "firstHistoryIndex"
private const val KEY_CURRENT = "currentHistoryIndex"
private const val MAX_UNCLASSIFIED = 64
private const val ENTRY_CHANGE_TIMEOUT_MS = 1_000L

private val entryChangeScript =
    """
    if (self === top && window.navigation) {
        navigation.addEventListener("currententrychange", event => {
            if (event.isTrusted && ["push", "replace", "traverse"].includes(event.navigationType)) {
                entryChange.postMessage(event.navigationType + "\n" + location.href);
            }
        });
    }
    """.trimIndent()

/**
 * Owns the activity's WebView: creates it, replaces it when its renderer dies, pauses it while the app is away, saves
 * and restores its history, and destroys it with the activity (SPEC 11.2).
 */
class BrowserHost(
    private val context: Context,
    private val navigator: Navigator,
    private val icons: IconStore,
    private val scope: CoroutineScope,
    private val onRemoteKey: (KeyEvent) -> Boolean,
    /** A page finished loading, for Continue (SPEC 8.4). The title is empty when the page has none. */
    private val onPageLoaded: (url: String, title: String) -> Unit,
    private val history: HistoryViewModel,
) {
    private val script =
        context.assets
            .open("page.js")
            .bufferedReader()
            .use { it.readText() }
    private val documentStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    private val observesEntryChanges = WebViewFeature.isFeatureSupported(WebViewFeature.JS_INJECTION_IN_FRAME_AND_WORLD)
    private val unclassified = ArrayDeque<HistoryCommit>()
    private val main = Handler(Looper.getMainLooper())
    private val missingChanges = Runnable { finishUnclassified() }

    private data class HistoryCommit(
        val url: String,
        val title: String,
        val visible: Boolean,
        val restoring: Boolean,
        val generation: Long,
        val stackChanged: Boolean,
    )

    var progress by mutableIntStateOf(100)
        private set

    /** The address opened from the start screen until its page shows, which can take a while. */
    var openingUrl by mutableStateOf<String?>(null)
        private set

    /** The address of the page in the WebView, which stays loaded while other screens show. */
    var pageUrl by mutableStateOf<String?>(null)
        private set
    var pageTitle by mutableStateOf("")
        private set
    var crashedUrl by mutableStateOf<String?>(null)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set

    /** Counts the pages that finished loading, for the address hint (SPEC 5.2). */
    var pagesLoaded by mutableIntStateOf(0)
        private set
    var webView by mutableStateOf(createWebView())
        private set

    // Where the page opened from the start screen entered the history, or null until it has. Back from there returns
    // to the start screen. A reload or a replaced entry adds no index, so it is read when the history changes.
    private var firstHistoryIndex: Int? = null
    private var paused = false
    private var iconVisit: IconStore.Visit? = null
    private var restoring = false
    private var previousStack: WebBackForwardList? = null
    private var startedUrl: String? = null

    init {
        // Timers are paused for every WebView of the process, also by a browser that was closed before this one.
        webView.resumeTimers()
    }

    private val pageVisible get() = navigator.showingPage && !paused

    /** Whether the remote works the page, with nothing over it. */
    val acceptsPageKeys get() = navigator.inFront(Screen.Browsing) && crashedUrl == null

    /** The text size of the pages in percent (SPEC 5.3). */
    var zoom: Int
        get() = webView.settings.textZoom
        set(percent) {
            webView.settings.textZoom = percent
        }

    /** Opens [url] from the start screen, where Back returns to from it. */
    fun open(
        url: String,
        restoringSession: Boolean = false,
    ) {
        startPage(if (restoringSession) url else null)
        restoring = restoringSession
        openingUrl = url
        webView.loadUrl(url)
    }

    /** Opens [url] from the page, where Back returns to from it. */
    fun openFromPage(url: String) {
        restoring = false
        if (crashedUrl == null) webView.loadUrl(url) else open(url)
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
        restoring = false
        if (crashedUrl == null && canGoBack) {
            webView.goBack()
            return true
        }
        leave()
        return false
    }

    fun forward() {
        restoring = false
        webView.goForward()
    }

    fun reload() {
        restoring = false
        openingUrl?.let(webView::loadUrl) ?: webView.reload()
    }

    fun stop() {
        webView.stopLoading()
        if (pageUrl != null) openingUrl = null
    }

    /** For when the start screen takes over: the page stays loaded, but one that has not shown yet is given up. */
    fun leave() {
        if (firstHistoryIndex == null) webView.stopLoading()
        openingUrl = null
        crashedUrl = null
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
        recordShownPage()
    }

    fun recordShownPage() {
        if (pageVisible && crashedUrl == null && unclassified.isEmpty()) {
            pageUrl?.let { history.pageShown(it, pageTitle) }
        }
    }

    /**
     * Saves the page's history from where it was opened, without forward entries, if the WebView can keep it under
     * [MAX_SAVED_STATE]: the whole saved state must stay under Android's 1 MB limit.
     */
    fun saveState(out: Bundle) {
        finishUnclassified()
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
        restoring = pageUrl != null
        previousStack = restored
        history.restorePage(pageUrl)
        pageTitle = restored.currentItem?.title.orEmpty()
        // Entries that did not fit were dropped from the oldest end, which moves the first page's place.
        val dropped = saved.getInt(KEY_CURRENT) + 1 - restored.size
        firstHistoryIndex = (saved.getInt(KEY_FIRST) - dropped).coerceAtLeast(0)
        readHistory()
        return true
    }

    fun retry() {
        val url = crashedUrl ?: return
        open(url)
    }

    fun destroy() {
        main.removeCallbacks(missingChanges)
        unclassified.clear()
        discard(webView)
    }

    private fun startPage(restoredUrl: String? = null) {
        restoring = false
        history.restorePage(restoredUrl)
        unclassified.clear()
        previousStack = null
        startedUrl = null
        crashedUrl = null
        openingUrl = null
        firstHistoryIndex = null
        readHistory()
    }

    private fun readHistory(index: Int = webView.copyBackForwardList().currentIndex) {
        val first = firstHistoryIndex
        canGoBack = first != null && index > first
        canGoForward = first != null && webView.canGoForward()
    }

    @SuppressLint("SetJavaScriptEnabled") // A browser runs the scripts of the pages it shows.
    private fun createWebView(): PageWebView =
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
            if (WebViewFeature.isFeatureSupported(WebViewFeature.JS_INJECTION_IN_FRAME_AND_WORLD)) {
                val world = WebViewCompat.getExecutionWorld(this, "history")
                WebViewCompat.addWebMessageListener(
                    this,
                    "entryChange",
                    setOf("*"),
                    world,
                ) { view, msg, origin, main, _ ->
                    if (view === webView && main) classifyEntry(msg.data, origin)
                }
                WebViewCompat.addJavaScriptOnEvent(
                    this,
                    entryChangeScript,
                    WebViewCompat.INJECTION_EVENT_DOCUMENT_START,
                    setOf("*"),
                    world,
                )
            }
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

    private fun classifyEntry(
        message: String?,
        origin: Uri,
    ) {
        if (message == null || unclassified.isEmpty()) return
        val url = message.substringAfter('\n')
        val address = url.toUri()
        if (address.scheme != origin.scheme || address.host != origin.host || port(address) != port(origin)) return
        val newVisit =
            when (message.substringBefore('\n')) {
                "push", "traverse" -> true
                "replace" -> false
                else -> return
            }
        val index = unclassified.indexOfFirst { it.url == url }
        if (index < 0) return
        repeat(index) { finishFirstUnclassified() }
        val commit = unclassified.removeFirst()
        // A page can add an entry before its restored document finishes loading.
        recordCommit(if (message.startsWith("push\n")) commit.copy(restoring = false) else commit, newVisit)
        if (unclassified.isEmpty()) main.removeCallbacks(missingChanges)
    }

    private fun port(uri: Uri): Int =
        if (uri.port != -1) {
            uri.port
        } else if (uri.scheme == "https") {
            443
        } else {
            80
        }

    private fun finishFirstUnclassified() {
        val commit = unclassified.removeFirst()
        recordCommit(commit, commit.stackChanged)
    }

    private fun finishUnclassified() {
        main.removeCallbacks(missingChanges)
        while (unclassified.isNotEmpty()) finishFirstUnclassified()
    }

    private fun recordCommit(
        commit: HistoryCommit,
        newVisit: Boolean,
    ) {
        if (commit.generation != history.pageGeneration) return
        if (newVisit && !commit.restoring) history.newVisit(commit.url) else history.updatePendingAddress(commit.url)
        if (commit.visible || (pageVisible && pageUrl == commit.url && unclassified.isEmpty())) {
            history.pageShown(commit.url, commit.title)
        }
    }

    private fun discard(view: WebView) {
        // Without this, what Compose focuses next works but is not drawn as focused (seen after chrome://crash).
        view.clearFocus()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            if (view === webView && request.isForMainFrame && request.hasGesture() && !request.isRedirect) {
                restoring = false
            }
            return false
        }

        override fun doUpdateVisitedHistory(
            view: WebView,
            url: String?,
            isReload: Boolean,
        ) {
            if (view !== webView) return
            val stack = view.copyBackForwardList()
            val index = stack.currentIndex
            val previous = previousStack
            val documentCommit = previous == null || isReload || (startedUrl != null && startedUrl == url)
            if (firstHistoryIndex == null) firstHistoryIndex = index
            previousStack = stack
            if (url == startedUrl) startedUrl = null
            pageUrl = url?.takeIf(::isWebAddress)
            pageTitle = view.title.orEmpty()
            openingUrl = null
            readHistory(index)
            val address = pageUrl
            if (address == null) {
                unclassified.clear()
                history.discardPage()
                return
            }
            val stackChanged =
                documentCommit || index != previous.currentIndex ||
                    (0 until index).any { stack.getItemAtIndex(it).url != previous.getItemAtIndex(it).url }
            val commit = HistoryCommit(address, pageTitle, pageVisible, restoring, history.pageGeneration, stackChanged)
            if (unclassified.size == MAX_UNCLASSIFIED) finishFirstUnclassified()
            unclassified.addLast(commit)
            if (observesEntryChanges && !documentCommit) {
                // A push and a replacement can leave identical snapshots when the back stack is full.
                main.removeCallbacks(missingChanges)
                main.postDelayed(missingChanges, ENTRY_CHANGE_TIMEOUT_MS)
            } else {
                finishUnclassified()
            }
        }

        override fun onPageFinished(
            view: WebView,
            url: String?,
        ) {
            if (view !== webView || url == null) return
            if (url == view.url) restoring = false
            pageTitle = view.title.orEmpty()
            if (isWebAddress(url)) {
                if (pageVisible && url == pageUrl) history.title(url, pageTitle)
                pagesLoaded++
                onPageLoaded(url, pageTitle)
            }
        }

        override fun onPageStarted(
            view: WebView,
            url: String?,
            favicon: Bitmap?,
        ) {
            if (view === webView) {
                startedUrl = url
                iconVisit = null
            }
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
                openingUrl = null
                firstHistoryIndex = null
                history.discardPage()
                unclassified.clear()
                previousStack = null
                startedUrl = null
                webView = createWebView()
                readHistory()
            }
            return true
        }
    }

    private inner class ChromeClient : WebChromeClient() {
        private fun visit(view: WebView): IconStore.Visit? {
            if (view !== webView) return null
            // The touch icon can arrive before doUpdateVisitedHistory sets pageUrl.
            val domain = view.url?.takeIf(::isWebAddress)?.let(::domainOf) ?: return null
            return iconVisit?.takeIf { it.domain == domain } ?: icons.Visit(domain).also { iconVisit = it }
        }

        override fun onReceivedIcon(
            view: WebView,
            icon: Bitmap,
        ) {
            val visit = visit(view) ?: return
            scope.launch { visit.favicon(icon) }
        }

        override fun onReceivedTouchIconUrl(
            view: WebView,
            url: String,
            precomposed: Boolean,
        ) {
            val visit = visit(view) ?: return
            scope.launch { visit.touch(url) }
        }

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
            if (view !== webView) return
            pageTitle = title.orEmpty()
            pageUrl?.takeIf { pageVisible && it == view.url }?.let { history.title(it, pageTitle) }
        }
    }
}
