package rs.bonge.tvbrowser.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.SafeArea
import rs.bonge.tvbrowser.design.components.AddressHint
import rs.bonge.tvbrowser.design.components.BarAddress
import rs.bonge.tvbrowser.design.components.ControlsBar
import rs.bonge.tvbrowser.design.components.Notice
import rs.bonge.tvbrowser.design.components.ProgressLine
import rs.bonge.tvbrowser.design.components.TvIconButton
import rs.bonge.tvbrowser.design.components.focusWhenShown
import rs.bonge.tvbrowser.design.components.inert
import rs.bonge.tvbrowser.design.components.tryFocus
import rs.bonge.tvbrowser.sites.Site
import rs.bonge.tvbrowser.sites.iconPainter

/** The page open now, as the browsing controls show it (SPEC 5.3). */
data class PageInfo(
    val site: Site,
    val secure: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val loading: Boolean = false,
    val bookmarked: Boolean = false,
)

/** What is drawn over the page (SPEC 5.2, 5.3, 5.9, 5.10). */
data class BrowsingState(
    val page: PageInfo,
    /** Loading progress from 0 to 1, or null when the page has loaded. */
    val progress: Float? = null,
    val showHint: Boolean = false,
    val showControls: Boolean = false,
    val notice: String? = null,
    val error: PageError? = null,
    val dialog: PageDialog? = null,
)

sealed interface BrowsingEvent {
    data object OpenAddress : BrowsingEvent

    data object Back : BrowsingEvent

    data object Forward : BrowsingEvent

    data object Reload : BrowsingEvent

    data object Stop : BrowsingEvent

    data object ToggleBookmark : BrowsingEvent

    data object Zoom : BrowsingEvent

    data object Home : BrowsingEvent

    data object History : BrowsingEvent

    data object Settings : BrowsingEvent

    data object Retry : BrowsingEvent

    data object GoBack : BrowsingEvent

    /** A page dialog was answered: OK with the fields' values, or cancelled. */
    data class DialogAnswer(
        val ok: Boolean,
        val values: List<String> = emptyList(),
    ) : BrowsingEvent
}

/** Everything the app draws over the page. The page itself is drawn below it by the host. */
@Composable
fun BrowsingChrome(
    state: BrowsingState,
    onEvent: (BrowsingEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        state.progress?.let { ProgressLine(it, Modifier.align(Alignment.TopStart)) }
        if (state.showHint && !state.showControls) {
            AddressHint(state.page.site.domain, state.page.secure, Modifier.padding(SafeArea))
        }
        if (state.showControls) {
            Controls(state.page, onEvent, Modifier.inert(state.error != null || state.dialog != null).padding(SafeArea))
        }
        state.notice?.let { Notice(it, Modifier.align(Alignment.BottomCenter).padding(SafeArea)) }
        state.error?.let { ErrorOverlay(it, onEvent) }
        state.dialog?.let { PageDialogOverlay(it, onEvent) }
    }
}

/** The browsing controls bar, with focus starting on the address (SPEC 5.3). */
@Composable
private fun Controls(
    page: PageInfo,
    onEvent: (BrowsingEvent) -> Unit,
    modifier: Modifier,
) {
    val address = remember { FocusRequester() }
    ControlsBar(
        address = {
            BarAddress(
                page.site.iconPainter(),
                page.site.title,
                page.site.domain,
                onClick = { onEvent(BrowsingEvent.OpenAddress) },
                modifier = Modifier.focusRequester(address),
                tintIcon = page.site.icon == null,
            )
        },
        modifier = modifier,
    ) {
        BarButton(R.drawable.ic_arrow_back, R.string.back, page.canGoBack) { onEvent(BrowsingEvent.Back) }
        BarButton(R.drawable.ic_arrow_forward, R.string.forward, page.canGoForward) { onEvent(BrowsingEvent.Forward) }
        if (page.loading) {
            BarButton(R.drawable.ic_close, R.string.stop) { onEvent(BrowsingEvent.Stop) }
        } else {
            BarButton(R.drawable.ic_refresh, R.string.reload) { onEvent(BrowsingEvent.Reload) }
        }
        if (page.bookmarked) {
            BarButton(R.drawable.ic_bookmark_filled, R.string.bookmarked) { onEvent(BrowsingEvent.ToggleBookmark) }
        } else {
            BarButton(R.drawable.ic_bookmark, R.string.bookmark) { onEvent(BrowsingEvent.ToggleBookmark) }
        }
        BarButton(R.drawable.ic_zoom_in, R.string.zoom) { onEvent(BrowsingEvent.Zoom) }
        BarButton(R.drawable.ic_home, R.string.home) { onEvent(BrowsingEvent.Home) }
        BarButton(R.drawable.ic_history, R.string.history) { onEvent(BrowsingEvent.History) }
        BarButton(R.drawable.ic_settings, R.string.settings) { onEvent(BrowsingEvent.Settings) }
    }
    LaunchedEffect(Unit) { address.focusWhenShown() }
}

@Composable
private fun BarButton(
    icon: Int,
    label: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TvIconButton(icon, stringResource(label), onClick, raised = false, enabled = enabled)
}
