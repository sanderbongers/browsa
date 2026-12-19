package rs.bonge.tvbrowser.browser

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.data.settings.SettingsStore
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Type
import rs.bonge.tvbrowser.navigation.Navigator
import rs.bonge.tvbrowser.navigation.Screen
import rs.bonge.tvbrowser.sites.siteOf
import rs.bonge.tvbrowser.start.StartViewModel

private const val HINT_MS = 2_000L
private const val NOTICE_MS = 3_000L

/** The browsing view of SPEC 5.2 and 5.3: the page, what the app draws over it, and the crash state. */
@Composable
fun BrowserScreen(
    host: BrowserHost,
    navigator: Navigator,
    cursor: Cursor,
    settings: SettingsStore,
    keyCounter: KeyCounter?,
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
            PageChrome(host, navigator, settings, start, onBack)
            if (crashed && navigator.typing == null) CrashMessage(onRetry = host::retry)
            if (keyCounter != null) KeyCount(keyCounter, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** The browsing chrome with the page's state: loading, the address hint, the controls and the zoom level. */
@Composable
private fun PageChrome(
    host: BrowserHost,
    navigator: Navigator,
    settings: SettingsStore,
    start: StartViewModel,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    // The page the controls name, so the zoom is kept for that one, also while it is still loading.
    val url = host.openingUrl ?: host.pageUrl.orEmpty()
    val site = siteOf(url, if (host.openingUrl == null) host.pageTitle else "")
    val stored by start.state.collectAsStateWithLifecycle()
    LaunchedEffect(navigator.controls) { if (navigator.controls) start.retryRead() }
    val bookmarked = stored.bookmarks.any { it.url == url }
    val canBookmark = !stored.loading && host.openingUrl == null && url.isNotEmpty()
    val bookmarkNotice by start.notice.collectAsStateWithLifecycle()
    val domain = site.domain.takeIf { url.isNotEmpty() }
    LaunchedEffect(host.webView, domain) { host.zoom = domain?.let { settings.zoom(it).first() } ?: DEFAULT_ZOOM }

    // Not for a page that had already loaded when it was shown again.
    val loadedBefore = remember { host.pagesLoaded }
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(host.pagesLoaded) {
        if (host.pagesLoaded == loadedBefore) return@LaunchedEffect
        hint = true
        delay(HINT_MS)
        hint = false
    }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        delay(NOTICE_MS)
        notice = null
    }
    LaunchedEffect(host.notice) {
        if (host.notice == null) return@LaunchedEffect
        delay(NOTICE_MS)
        host.clearNotice()
    }

    val loading = host.progress < 100
    // Under the address overlay they wait, so they take no focus from it.
    val covered = navigator.typing != null
    val dialog = host.dialog.takeIf { !covered }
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
            notice = (bookmarkNotice ?: host.notice)?.let { stringResource(it) } ?: notice,
            error = host.error.takeIf { !covered },
            dialog = dialog,
        ),
        onEvent = { event ->
            when (event) {
                BrowsingEvent.OpenAddress -> {
                    navigator.type(url)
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
                        notice = null
                        start.add(site)
                    }
                }

                BrowsingEvent.Zoom -> {
                    start.clearNotice()
                    val zoom = nextZoom(host.zoom)
                    host.zoom = zoom
                    notice = resources.getString(R.string.zoom_level, zoom)
                    if (domain != null) scope.launch { settings.setZoom(domain, zoom.takeIf { it != DEFAULT_ZOOM }) }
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
                    host.retryError()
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

/** Stands in for the Page crashed state of task 2.16. */
@Composable
private fun CrashMessage(onRetry: () -> Unit) {
    val retry = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.page_crashed), style = Type.Title)
        Button(onClick = onRetry, modifier = Modifier.focusRequester(retry)) {
            Text(stringResource(R.string.retry))
        }
    }
    LaunchedEffect(Unit) { retry.requestFocus() }
}
