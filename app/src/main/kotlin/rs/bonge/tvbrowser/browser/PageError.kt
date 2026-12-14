package rs.bonge.tvbrowser.browser

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.components.ErrorPanel
import rs.bonge.tvbrowser.design.components.TvButton
import rs.bonge.tvbrowser.design.components.focusWhenShown
import rs.bonge.tvbrowser.design.components.tryFocus

/** The states of SPEC 5.9 the app draws over the page. Dangerous site is WebView's own page. */
enum class PageError(
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    val danger: Boolean = false,
) {
    NoConnection(R.drawable.ic_wifi_off, R.string.error_no_connection, R.string.error_no_connection_text),
    SiteNotFound(R.drawable.ic_search_off, R.string.error_not_found, R.string.error_not_found_text),
    TookTooLong(R.drawable.ic_hourglass_empty, R.string.error_timeout, R.string.error_timeout_text),
    NotSecure(R.drawable.ic_warning, R.string.error_not_secure, R.string.error_not_secure_text, danger = true),
    CantOpenLink(R.drawable.ic_link_off, R.string.error_unknown_link, R.string.error_unknown_link_text),
    PageCrashed(R.drawable.ic_error, R.string.page_crashed, R.string.error_crashed_text),
}

/** The error panel over a dimmed page, with Retry focused. A crashed page has nothing left to show behind it. */
@Composable
internal fun ErrorOverlay(
    error: PageError,
    onEvent: (BrowsingEvent) -> Unit,
) {
    val retry = remember { FocusRequester() }
    val dim = if (error == PageError.PageCrashed) 1f else SCRIM_ALPHA
    Box(Modifier.fillMaxSize().background(Palette.Background.copy(alpha = dim)), contentAlignment = Alignment.Center) {
        ErrorPanel(error.icon, stringResource(error.title), stringResource(error.text), danger = error.danger) {
            TvButton(stringResource(R.string.retry), { onEvent(BrowsingEvent.Retry) }, Modifier.focusRequester(retry))
            TvButton(stringResource(R.string.go_back), { onEvent(BrowsingEvent.GoBack) })
        }
    }
    LaunchedEffect(error) { retry.focusWhenShown() }
}

/** How much the page darkens behind an error or a dialog, so the panel reads on any page. */
internal const val SCRIM_ALPHA = 0.9f
