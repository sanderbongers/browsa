package rs.bonge.tvbrowser.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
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

/** Owns the activity's WebView: creates it, replaces it when its renderer dies, and destroys it with the activity. */
class BrowserHost(
    private val context: Context,
    private val onRemoteKey: (KeyEvent) -> Boolean,
) {
    private val script =
        context.assets
            .open("page.js")
            .bufferedReader()
            .use { it.readText() }
    private val documentStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    var progress by mutableIntStateOf(100)
        private set
    var showingPage by mutableStateOf(false)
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

    val acceptsPageKeys get() = showingPage && crashedUrl == null

    fun open(url: String) {
        showPage()
        webView.loadUrl(url)
    }

    /** Shows [html] as if it came from example.com, so it has a web origin and the page script runs in it. */
    fun openHtml(html: String) {
        showPage()
        webView.loadDataWithBaseURL("https://example.com/", html, "text/html", "utf-8", null)
    }

    /** Back on a page: one step back in its history, then the start screen (SPEC 4.3). */
    fun back() {
        val first = firstHistoryIndex
        if (crashedUrl == null && first != null && webView.copyBackForwardList().currentIndex > first) {
            webView.goBack()
        } else {
            if (first == null) webView.stopLoading()
            crashedUrl = null
            showingPage = false
        }
    }

    fun retry() {
        val url = crashedUrl ?: return
        open(url)
    }

    fun markLongPress() {
        longPresses++
    }

    fun destroy() = discard(webView)

    private fun showPage() {
        crashedUrl = null
        showingPage = true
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
            if (view === webView && firstHistoryIndex == null) {
                firstHistoryIndex = view.copyBackForwardList().currentIndex
            }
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
    }
}
