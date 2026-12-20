package rs.bonge.browsa.browser

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import rs.bonge.browsa.R
import rs.bonge.browsa.data.settings.SettingsStore
import rs.bonge.browsa.navigation.Navigator
import rs.bonge.browsa.navigation.Screen
import rs.bonge.browsa.sites.siteOf
import rs.bonge.browsa.start.StartViewModel

private const val HINT_MS = 2_000L
private const val NOTICE_MS = 3_000L
private const val TIP_MS = 6_000L

/** The browsing view of SPEC 5.2 and 5.3: the page, what the app draws over it, and the crash state. */
@Composable
fun BrowserScreen(
    host: BrowserHost,
    navigator: Navigator,
    cursor: Cursor,
    settings: SettingsStore,
    start: StartViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val crashed = host.crashedUrl != null
    LaunchedEffect(crashed) { if (crashed) navigator.closeControls() }
    Box(modifier.fillMaxSize()) {
        val pageShown = navigator.showingPage && !crashed
        LaunchedEffect(pageShown) { if (pageShown) host.recordShownPage() }
        val pageFocused = host.acceptsPageKeys
        key(host.webView) {
            AndroidView(
                factory = { host.webView },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.visibility = if (pageShown) View.VISIBLE else View.INVISIBLE
                    // So whatever is drawn over the page can take the focus, and the page cannot take it back.
                    view.isFocusableInTouchMode = pageFocused
                    view.isFocusable = pageFocused
                    if (pageFocused) view.requestFocus()
                },
            )
        }
        if (pageFocused) CursorPointer(cursor)
        LaunchedEffect(pageShown) { if (!pageShown) host.leaveFullScreen() }
        host.fullScreen?.let { view ->
            key(view) { AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().background(Color.Black)) }
        }
        if (navigator.showingPage) {
            PageChrome(host, navigator, cursor, settings, start, onBack)
        }
    }
}

/** The browsing chrome with the page's state: loading, the address hint, the controls and the text size. */
@Composable
private fun PageChrome(
    host: BrowserHost,
    navigator: Navigator,
    cursor: Cursor,
    settings: SettingsStore,
    start: StartViewModel,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // The page the controls name, so the text size is kept for that one, also while it is still loading.
    val url = host.openingUrl ?: host.pageUrl.orEmpty()
    val site = siteOf(url, if (host.openingUrl == null) host.pageTitle else "")
    val stored by start.state.collectAsStateWithLifecycle()
    LaunchedEffect(navigator.controls) { if (navigator.controls) start.retryRead() }
    val bookmarked = stored.bookmarks.any { it.url == url }
    val canBookmark = !stored.loading && host.openingUrl == null && url.isNotEmpty()
    val bookmarkNotice by start.notice.collectAsStateWithLifecycle()
    val domain = site.domain.takeIf { url.isNotEmpty() }
    LaunchedEffect(host.webView, domain) {
        host.textSize = domain?.let { settings.zoom(it).first() } ?: DEFAULT_TEXT_SIZE
    }

    // Not for a page that had already loaded when it was shown again.
    val loadedBefore = remember { host.pagesLoaded }
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(host.pagesLoaded) {
        if (host.pagesLoaded == loadedBefore) return@LaunchedEffect
        hint = true
        delay(HINT_MS)
        hint = false
    }
    LaunchedEffect(host.notice) {
        if (host.notice == null) return@LaunchedEffect
        delay(NOTICE_MS)
        host.clearNotice()
    }

    LaunchedEffect(cursor.restingAtTop) {
        if (!cursor.restingAtTop) return@LaunchedEffect
        delay(NOTICE_MS)
        cursor.clearRestingAtTop()
    }

    // Nothing on the page shows the way to the controls, so it is told once, unless it was found already.
    val tipDone by remember(settings) { settings.settings.map { it.controlsTipDone } }.collectAsState(true)
    val topHint = R.string.controls_top_hint.takeIf { cursor.restingAtTop && host.acceptsPageKeys }
    val noticeShown = bookmarkNotice ?: host.notice ?: topHint
    val showTip =
        !tipDone && noticeShown == null && host.pagesLoaded > 0 && host.pageUrl != null && host.acceptsPageKeys
    LaunchedEffect(showTip) {
        if (!showTip) return@LaunchedEffect
        delay(TIP_MS)
        settings.setControlsTipDone(true)
    }
    LaunchedEffect(navigator.controls) { if (navigator.controls) settings.setControlsTipDone(true) }

    val loading = host.progress < 100
    // Under the address overlay they wait, so they take no focus from it.
    val covered = navigator.typing != null
    val dialog = host.dialog.takeIf { !covered }
    var choosingTextSize by remember(navigator.controls, dialog != null) { mutableStateOf(false) }
    if (choosingTextSize) BackHandler { choosingTextSize = false }
    BrowsingChrome(
        BrowsingState(
            PageInfo(
                site,
                bookmarked = bookmarked,
                canBookmark = canBookmark,
                secure = url.startsWith("https://"),
                canGoBack = host.canGoBack,
                canGoForward = host.canGoForward,
                loading = loading,
            ),
            progress = if (loading) host.progress / 100f else null,
            showHint = hint,
            showControls = navigator.controls && host.crashedUrl == null,
            textSize = host.textSize,
            choosingTextSize = choosingTextSize,
            notice =
                (noticeShown ?: R.string.controls_tip.takeIf { showTip })?.let { stringResource(it) },
            error = (if (host.crashedUrl != null) PageError.PageCrashed else host.error).takeIf { !covered },
            dialog = dialog,
        ),
        onEvent = { event ->
            when (event) {
                BrowsingEvent.OpenAddress -> {
                    navigator.type(url)
                }

                BrowsingEvent.CloseControls -> {
                    navigator.closeControls()
                }

                BrowsingEvent.Back -> {
                    navigator.closeControls()
                    host.back()
                }

                BrowsingEvent.Forward -> {
                    navigator.closeControls()
                    host.forward()
                }

                BrowsingEvent.Reload -> {
                    navigator.closeControls()
                    host.reload()
                }

                BrowsingEvent.Stop -> {
                    navigator.closeControls()
                    host.stop()
                }

                BrowsingEvent.AddBookmark -> {
                    if (navigator.controls && canBookmark &&
                        host.openingUrl == null && url == host.pageUrl
                    ) {
                        start.add(site)
                    }
                }

                BrowsingEvent.TextSize -> {
                    choosingTextSize = true
                }

                is BrowsingEvent.SetTextSize -> {
                    host.textSize = event.percent
                    if (domain != null) {
                        scope.launch { settings.setZoom(domain, event.percent.takeIf { it != DEFAULT_TEXT_SIZE }) }
                    }
                }

                BrowsingEvent.Home -> {
                    host.leave()
                    navigator.showStart()
                }

                BrowsingEvent.History -> {
                    navigator.show(Screen.History)
                }

                BrowsingEvent.Settings -> {
                    navigator.show(Screen.Settings)
                }

                BrowsingEvent.Retry -> {
                    if (host.crashedUrl != null) host.retry() else host.retryError()
                }

                BrowsingEvent.GoBack -> {
                    onBack()
                }

                is BrowsingEvent.DialogAnswer -> {
                    host.answerDialog(dialog, event.ok, event.values)
                }
            }
        },
    )
}
