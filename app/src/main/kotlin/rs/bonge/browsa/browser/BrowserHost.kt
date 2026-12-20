package rs.bonge.browsa.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebBackForwardList
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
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
import kotlinx.coroutines.suspendCancellableCoroutine
import rs.bonge.browsa.R
import rs.bonge.browsa.data.IconStore
import rs.bonge.browsa.history.HistoryViewModel
import rs.bonge.browsa.navigation.Navigator
import rs.bonge.browsa.navigation.Screen
import rs.bonge.browsa.sites.domainOf
import kotlin.coroutines.resume

private const val TAG = "Browsa"
private const val BLANK = "about:blank"

// A reserved name (RFC 2606) that no real site has: WebView reports drawn pages under it.
private const val DRAWN_PAGE_ORIGIN = "https://browsa.invalid/"
private const val PAUSE_MEDIA = "window.browsaPauseMedia && browsaPauseMedia()"
private const val TOGGLE_VIDEO = "window.browsaToggleVideo && browsaToggleVideo()"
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

    /** What went wrong with the page, drawn over it until Retry or Go back. */
    var error by mutableStateOf<PageError?>(null)
        private set

    /** A dialog the page asked for, until [answerDialog]. */
    var dialog by mutableStateOf<PageDialog?>(null)
        private set

    /** A message to show briefly, as a string resource. */
    var notice by mutableStateOf<Int?>(null)
        private set

    /** The view a page shows full screen, such as a video. */
    var fullScreen by mutableStateOf<View?>(null)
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

    // Its icons, or the end of its loading, can still arrive after the page was closed.
    private var pageClosed = false
    private var restoring = false
    private var previousStack: WebBackForwardList? = null
    private var startedUrl: String? = null
    private var errorUrl: String? = null

    // Whether the failed address was the first of its visit, so nothing of it is left to go back to.
    private var errorLeaves = false

    // Whether the WebView put its own error page in the history for the failed address.
    private var errorCommitted = false

    // The address of a load that failed, until that load finishes.
    private var failedUrl: String? = null
    private var answer: ((ok: Boolean, values: List<String>) -> Unit)? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null

    // The address the main frame is loading, to tell its certificate errors from those of what it embeds.
    private var mainRequest: String? = null

    // Whether the person started the navigation under way, which its redirects inherit.
    private var askedFor = false

    init {
        // Timers are paused for every WebView of the process, also by a browser that was closed before this one.
        webView.resumeTimers()
    }

    private val pageVisible get() = navigator.showingPage && !paused

    // On screen with nothing of the app over it, so what the page asks for is seen.
    private val pageInFront get() = pageVisible && navigator.typing == null

    /** Whether the remote works the page, with nothing over it. */
    val acceptsPageKeys
        get() =
            navigator.inFront(Screen.Browsing) && crashedUrl == null && error == null && dialog == null &&
                fullScreen == null

    private var shownTextSize by mutableIntStateOf(DEFAULT_TEXT_SIZE)

    /** The text size of the pages in percent. */
    var textSize: Int
        get() = shownTextSize
        set(percent) {
            shownTextSize = percent
            webView.settings.textZoom = percent
        }

    /**
     * Opens [url] from the start screen, where Back returns to from it. False when another app took the address, so
     * there is no page to show.
     */
    fun open(
        url: String,
        restoringSession: Boolean = false,
    ): Boolean {
        // Decided first, so an address another app takes leaves the page kept for Continue as it was.
        val target =
            if (loadsInPage(url)) {
                url
            } else {
                when (val result = openInOtherApp(context, url)) {
                    LinkResult.Opened -> {
                        return false
                    }

                    is LinkResult.Fallback -> {
                        result.url
                    }

                    LinkResult.Unhandled -> {
                        fail(PageError.CantOpenLink, url, leaves = true)
                        return true
                    }
                }
            }
        startPage(if (restoringSession) target else null)
        restoring = restoringSession
        openingUrl = target
        load(target)
        return true
    }

    /** Opens [url] from the page, where Back returns to from it. */
    fun openFromPage(url: String) {
        restoring = false
        when {
            crashedUrl != null -> open(url)
            loadsInPage(url) -> load(url)
            else -> follow(url)
        }
    }

    // The site a dialog is from. A frame without a web address of its own speaks for the page it is in.
    private fun siteAsking(url: String) = domainOf(url.takeIf(::isWebAddress) ?: pageUrl.orEmpty())

    /** Answers [asked] if it is still the dialog shown: OK with the [values] of its fields, or cancelled. */
    fun answerDialog(
        asked: PageDialog?,
        ok: Boolean,
        values: List<String> = emptyList(),
    ) {
        if (asked == null || asked !== dialog) return
        val pending = answer
        dialog = null
        answer = null
        pending?.invoke(ok, values)
    }

    /** Plays or pauses the video shown full screen. */
    fun toggleVideo() = webView.evaluateJavascript(TOGGLE_VIDEO, null)

    fun leaveFullScreen() {
        val callback = fullScreenCallback
        endFullScreen()
        callback?.onCustomViewHidden()
    }

    private fun endFullScreen() {
        val left = fullScreen != null
        fullScreen = null
        fullScreenCallback = null
        // The WebView keeps the screen on for a video, but forgets to when it plays on after full screen, until the
        // page is hidden and shown.
        if (left) {
            main.post {
                if (!paused) {
                    webView.onPause()
                    webView.onResume()
                }
            }
        }
    }

    /** What Back did to what the page had opened over itself. */
    enum class Dismissed { Nothing, Closed, LeavePage }

    /** Back first closes what the page opened over itself, when the page is in front. */
    fun dismiss(): Dismissed =
        when {
            !navigator.showingPage || navigator.typing != null -> {
                Dismissed.Nothing
            }

            dialog != null -> {
                answerDialog(dialog, ok = false)
                Dismissed.Closed
            }

            fullScreen != null -> {
                leaveFullScreen()
                Dismissed.Closed
            }

            error != null -> {
                val leaves = errorLeaves
                val committed = errorCommitted
                clearError()
                when {
                    // What the WebView shows for the failure is not a page to continue with or to go back from.
                    leaves || (committed && !canGoBack) -> {
                        if (committed) forgetPage()
                        Dismissed.LeavePage
                    }

                    committed -> {
                        if (canGoBack) webView.goBack()
                        Dismissed.Closed
                    }

                    else -> {
                        Dismissed.Closed
                    }
                }
            }

            else -> {
                Dismissed.Nothing
            }
        }

    fun retryError() {
        val url = errorUrl ?: return
        val leaves = errorLeaves
        val committed = errorCommitted
        clearError()
        when {
            committed -> webView.reload()
            loadsInPage(url) -> load(url)
            else -> follow(url, leaves)
        }
    }

    fun clearNotice() {
        notice = null
    }

    /** Removes the cookies and what sites stored on this TV. */
    suspend fun clearSiteData() {
        suspendCancellableCoroutine { done -> CookieManager.getInstance().removeAllCookies { done.resume(Unit) } }
        // Written out now, so the cookies do not return when the app is stopped soon after.
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    fun clearCache() = webView.clearCache(true)

    /**
     * Shows [html] under [DRAWN_PAGE_ORIGIN], so it has a web origin and the page script runs in it, but is never taken
     * for a page to return to.
     */
    fun openHtml(html: String) {
        startPage()
        pageClosed = false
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
        closePageOverlays()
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

    private fun load(url: String) {
        mainRequest = url
        askedFor = true
        pageClosed = false
        webView.loadUrl(url)
    }

    /** Hands [url] from the page to another app, or shows what the browser has for it instead. */
    private fun follow(
        url: String,
        leaves: Boolean = firstHistoryIndex == null,
    ) {
        when (val result = openInOtherApp(context, url)) {
            LinkResult.Opened -> {}

            is LinkResult.Fallback -> {
                load(result.url)
            }

            LinkResult.Unhandled -> {
                fail(PageError.CantOpenLink, url, leaves)
            }
        }
    }

    /** Shows [failure] for [url]. With [leaves], nothing of this visit is left to go back to. */
    private fun fail(
        failure: PageError,
        url: String,
        leaves: Boolean = firstHistoryIndex == null,
    ) {
        closePageOverlays()
        navigator.closeControls()
        error = failure
        errorUrl = url
        errorLeaves = leaves
        openingUrl = null
    }

    private fun clearError() {
        error = null
        errorUrl = null
        errorCommitted = false
    }

    /** Lets go of the page, so nothing of it is left to continue with or to go back to. */
    fun closePage() {
        leave()
        clearError()
        forgetPage()
        iconVisit = null
        pageClosed = true
        webView.loadUrl(BLANK)
    }

    private fun forgetPage() {
        pageUrl = null
        pageTitle = ""
        firstHistoryIndex = null
        previousStack = null
        history.discardPage()
        unclassified.clear()
        readHistory()
    }

    private fun online() = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    private fun closePageOverlays() {
        answerDialog(dialog, ok = false)
        leaveFullScreen()
        clearError()
    }

    /** Shows [request] if the page is in front with no dialog open, and returns whether it did. */
    private fun ask(
        request: PageDialog,
        onAnswer: (ok: Boolean, values: List<String>) -> Unit,
    ): Boolean {
        if (dialog != null || !pageInFront) return false
        // The remote works nothing but the video there.
        leaveFullScreen()
        dialog = request
        answer = onAnswer
        return true
    }

    private fun startPage(restoredUrl: String? = null) {
        closePageOverlays()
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
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            setDownloadListener { _, _, _, _, _ -> if (pageInFront) notice = R.string.downloads_unsupported }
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
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, script, setOf("*"))
            }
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
            val current = view === webView && request.isForMainFrame
            if (current && request.hasGesture() && !request.isRedirect) restoring = false
            val url = request.url.toString()
            if (current && !request.isRedirect) askedFor = request.hasGesture()
            if (loadsInPage(url)) {
                if (current) mainRequest = url
                return false
            }
            // Never by itself or unseen: a page could otherwise start other apps without being asked.
            if (current && askedFor && pageInFront) follow(url)
            return true
        }

        // Never offers to proceed: only the page's own address counts, what it embeds is just left out.
        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            sslError: SslError,
        ) {
            handler.cancel()
            if (view === webView && sslError.url == mainRequest && pageVisible) fail(PageError.NotSecure, sslError.url)
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            failure: WebResourceError,
        ) {
            if (view !== webView || !request.isForMainFrame) return
            failedUrl = request.url.toString()
            if (error != null) return
            val state =
                when (failure.errorCode) {
                    ERROR_HOST_LOOKUP -> if (online()) PageError.SiteNotFound else PageError.NoConnection

                    ERROR_CONNECT, ERROR_IO -> PageError.NoConnection

                    ERROR_TIMEOUT -> PageError.TookTooLong

                    ERROR_FAILED_SSL_HANDSHAKE -> PageError.NotSecure

                    // Anything else keeps what the WebView shows about it.
                    else -> return
                }
            fail(state, request.url.toString())
        }

        override fun onReceivedHttpAuthRequest(
            view: WebView,
            handler: HttpAuthHandler,
            host: String,
            realm: String?,
        ) {
            val asked =
                view === webView &&
                    ask(PageDialog.SignIn(host)) { ok, values ->
                        if (ok && values.size == 2) handler.proceed(values[0], values[1]) else handler.cancel()
                    }
            if (!asked) handler.cancel()
        }

        override fun doUpdateVisitedHistory(
            view: WebView,
            url: String?,
            isReload: Boolean,
        ) {
            if (view !== webView || (pageClosed && url != BLANK)) return
            val stack = view.copyBackForwardList()
            val index = stack.currentIndex
            val previous = previousStack
            val documentCommit = previous == null || isReload || (startedUrl != null && startedUrl == url)
            val shownAsError = error != null && url == errorUrl
            val failed = shownAsError || (url != null && url == failedUrl)
            // A first page that failed stays the first: trying it again and failing again still leaves the page.
            if (firstHistoryIndex == null && !shownAsError && url != BLANK) firstHistoryIndex = index
            previousStack = stack
            // Not for an address the page before only rewrote, nor for the WebView's own page about the failure.
            if (shownAsError) {
                errorCommitted = true
            } else if (documentCommit) {
                clearError()
            }
            if (url == startedUrl) startedUrl = null
            pageUrl = url?.takeIf(::isWebAddress)
            pageTitle = view.title.orEmpty()
            openingUrl = null
            readHistory(index)
            val address = pageUrl
            if (address == null || failed) {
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
            val failed = error != null || url == failedUrl
            failedUrl = null
            // A load that failed also finishes, and is not a page to continue with.
            if (isWebAddress(url) && !failed && !pageClosed) {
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
                mainRequest = url
                iconVisit = null
            }
            if (!documentStartScript) view.evaluateJavascript(script, null)
        }

        // Without this the renderer's death takes the app down with it.
        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail,
        ): Boolean {
            Log.w(TAG, "Renderer gone, crashed: ${detail.didCrash()}")
            val current = view === webView
            val url = view.url
            discard(view)
            if (current) {
                // Its answers would go to a renderer that is gone.
                dialog = null
                answer = null
                fullScreen = null
                fullScreenCallback = null
                clearError()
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
            if (view !== webView || pageClosed) return null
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

        override fun onJsAlert(
            view: WebView,
            url: String,
            message: String,
            result: JsResult,
        ): Boolean = askScript(view, PageDialog.Alert(siteAsking(url), message), result)

        override fun onJsConfirm(
            view: WebView,
            url: String,
            message: String,
            result: JsResult,
        ): Boolean = askScript(view, PageDialog.Confirm(siteAsking(url), message), result)

        override fun onJsPrompt(
            view: WebView,
            url: String,
            message: String,
            defaultValue: String?,
            result: JsPromptResult,
        ): Boolean {
            val request = PageDialog.Prompt(siteAsking(url), message, defaultValue.orEmpty())
            val asked =
                view === webView &&
                    ask(
                        request,
                    ) { ok, values -> if (ok) result.confirm(values.firstOrNull().orEmpty()) else result.cancel() }
            if (!asked) result.cancel()
            return true
        }

        // Leaving is never held up by a page.
        override fun onJsBeforeUnload(
            view: WebView,
            url: String,
            message: String,
            result: JsResult,
        ): Boolean {
            result.confirm()
            return true
        }

        private fun askScript(
            view: WebView,
            request: PageDialog,
            result: JsResult,
        ): Boolean {
            val asked = view === webView && ask(request) { ok, _ -> if (ok) result.confirm() else result.cancel() }
            if (!asked) result.cancel()
            return true
        }

        // Overridden to grant protected media, so every other resource is denied here too.
        override fun onPermissionRequest(request: PermissionRequest) {
            val protectedMedia = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            if (protectedMedia in request.resources) request.grant(arrayOf(protectedMedia)) else request.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback,
        ) = callback.invoke(origin, false, false)

        override fun onShowFileChooser(
            view: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams,
        ): Boolean {
            callback.onReceiveValue(null)
            if (pageInFront) notice = R.string.uploads_unsupported
            return true
        }

        // Without these a page cannot go full screen, and players hide their full-screen button.
        override fun onShowCustomView(
            view: View,
            callback: CustomViewCallback,
        ) {
            if (fullScreen != null || !pageInFront) {
                callback.onCustomViewHidden()
                return
            }
            fullScreen = view
            fullScreenCallback = callback
        }

        override fun onHideCustomView() = endFullScreen()
    }
}
