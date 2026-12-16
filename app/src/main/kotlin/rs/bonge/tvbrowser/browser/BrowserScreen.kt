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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
    modifier: Modifier = Modifier,
) {
    val crashed = host.crashedUrl != null
    LaunchedEffect(crashed) { if (crashed) navigator.closeControls() }
    Box(modifier.fillMaxSize()) {
        val pageShown = navigator.showingPage && !crashed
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
        if (navigator.showingPage) {
            PageChrome(host, navigator, settings)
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
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    // The page the controls name, so the zoom is kept for that one, also while it is still loading.
    val url = host.openingUrl ?: host.pageUrl.orEmpty()
    val domain = if (url.isEmpty()) null else siteOf(url, "").domain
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

    val loading = host.progress < 100
    BrowsingChrome(
        BrowsingState(
            PageInfo(
                siteOf(url, if (host.openingUrl == null) host.pageTitle else ""),
                secure = url.startsWith("https://"),
                canGoBack = host.canGoBack,
                canGoForward = host.canGoForward,
                loading = loading,
            ),
            progress = if (loading) host.progress / 100f else null,
            showHint = hint,
            showControls = navigator.controls && host.crashedUrl == null,
            notice = notice,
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

                BrowsingEvent.Zoom -> {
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

                // Bookmarks come with task 2.13, dialogs with 2.15 and errors with 2.16.
                else -> {}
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
