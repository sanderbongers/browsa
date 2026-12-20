package rs.bonge.browsa.browser

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import rs.bonge.browsa.R
import rs.bonge.browsa.design.Motion
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.components.ActionPanel
import rs.bonge.browsa.design.components.AddressHint
import rs.bonge.browsa.design.components.BarAddress
import rs.bonge.browsa.design.components.ChosenMark
import rs.bonge.browsa.design.components.ControlsBar
import rs.bonge.browsa.design.components.Notice
import rs.bonge.browsa.design.components.ProgressLine
import rs.bonge.browsa.design.components.RowSize
import rs.bonge.browsa.design.components.TvIconButton
import rs.bonge.browsa.design.components.TvRow
import rs.bonge.browsa.design.components.focusWhenShown
import rs.bonge.browsa.design.components.inert
import rs.bonge.browsa.sites.Site
import rs.bonge.browsa.sites.artwork
import kotlin.math.roundToInt

/** The page open now, as the browsing controls show it (SPEC 5.3). */
data class PageInfo(
    val site: Site,
    val secure: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val loading: Boolean = false,
    val bookmarked: Boolean = false,
    val canBookmark: Boolean = true,
)

/** What is drawn over the page (SPEC 5.2, 5.3, 5.9, 5.10). */
data class BrowsingState(
    val page: PageInfo,
    /** Loading progress from 0 to 1, or null when the page has loaded. */
    val progress: Float? = null,
    val showHint: Boolean = false,
    val showControls: Boolean = false,
    /** The page's text size in percent, and whether the menu to choose another is open. */
    val textSize: Int = DEFAULT_TEXT_SIZE,
    val choosingTextSize: Boolean = false,
    val notice: String? = null,
    val error: PageError? = null,
    val dialog: PageDialog? = null,
)

sealed interface BrowsingEvent {
    data object OpenAddress : BrowsingEvent

    /** Down from the controls bar, back to the page. */
    data object CloseControls : BrowsingEvent

    data object Back : BrowsingEvent

    data object Forward : BrowsingEvent

    data object Reload : BrowsingEvent

    data object Stop : BrowsingEvent

    data object AddBookmark : BrowsingEvent

    /** Opens the menu with the text sizes. */
    data object TextSize : BrowsingEvent

    data class SetTextSize(
        val percent: Int,
    ) : BrowsingEvent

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
    val rise = with(LocalDensity.current) { Motion.OverlayRise.roundToPx() }
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(
            state.progress != null,
            Modifier.align(Alignment.TopStart),
            enter = EnterTransition.None,
            exit = fadeOut(Motion.noticeOut()),
        ) {
            val fraction by animateFloatAsState(state.progress ?: 1f, label = "progress")
            ProgressLine(fraction)
        }
        AnimatedVisibility(
            state.showHint && !state.showControls,
            enter = fadeIn(Motion.noticeIn()),
            exit = fadeOut(Motion.noticeOut()),
        ) {
            AddressHint(state.page.site.domain, state.page.secure, Modifier.padding(SafeArea))
        }
        // Gone at once when it closes, because the page takes the focus.
        AnimatedVisibility(
            state.showControls,
            enter = fadeIn(Motion.overlay()) + slideInVertically(Motion.overlay()) { rise },
            exit = ExitTransition.None,
        ) {
            Controls(state, onEvent, blocked = state.error != null || state.dialog != null)
        }
        AnimatedContent(
            state.notice,
            Modifier.align(Alignment.BottomCenter),
            transitionSpec = { fadeIn(Motion.noticeIn()) togetherWith fadeOut(Motion.noticeOut()) using null },
            contentAlignment = Alignment.Center,
            label = "notice",
        ) { notice ->
            if (notice != null) Notice(notice, Modifier.padding(SafeArea))
        }
        state.error?.let { ErrorOverlay(it, onEvent) }
        state.dialog?.let { PageDialogOverlay(it, onEvent) }
    }
}

/** The browsing controls bar, with focus starting on the address, and the text size menu below its button. */
@Composable
private fun Controls(
    state: BrowsingState,
    onEvent: (BrowsingEvent) -> Unit,
    blocked: Boolean,
) {
    val page = state.page
    val choosing = state.choosingTextSize
    val address = remember { FocusRequester() }
    val textSize = remember { FocusRequester() }
    var textSizeLeft by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    var returnToTextSize by remember { mutableStateOf(false) }
    ControlsBar(
        address = {
            BarAddress(
                page.site.artwork().painter,
                page.site.title,
                page.site.domain,
                onClick = { onEvent(BrowsingEvent.OpenAddress) },
                modifier = Modifier.focusRequester(address),
            )
        },
        modifier =
            Modifier
                .onFocusChanged { focused = it.hasFocus }
                .onPreviewKeyEvent {
                    val down = it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown
                    if (down) onEvent(BrowsingEvent.CloseControls)
                    down
                }.inert(blocked || choosing)
                .padding(SafeArea),
    ) {
        BarButton(R.drawable.ic_arrow_back, R.string.back, enabled = page.canGoBack) { onEvent(BrowsingEvent.Back) }
        BarButton(R.drawable.ic_arrow_forward, R.string.forward, enabled = page.canGoForward) {
            onEvent(BrowsingEvent.Forward)
        }
        // One button that changes, because a button that is replaced loses the focus.
        BarButton(
            if (page.loading) R.drawable.ic_close else R.drawable.ic_refresh,
            if (page.loading) R.string.stop else R.string.reload,
        ) { onEvent(if (page.loading) BrowsingEvent.Stop else BrowsingEvent.Reload) }
        BarButton(
            if (page.bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            if (page.bookmarked) R.string.bookmarked else R.string.bookmark,
            enabled = page.canBookmark,
        ) { onEvent(BrowsingEvent.AddBookmark) }
        BarButton(
            R.drawable.ic_format_size,
            R.string.text_size,
            modifier =
                Modifier
                    .onGloballyPositioned { textSizeLeft = it.boundsInRoot().left.roundToInt() }
                    .focusRequester(textSize),
        ) { onEvent(BrowsingEvent.TextSize) }
        BarButton(R.drawable.ic_home, R.string.home) { onEvent(BrowsingEvent.Home) }
        BarButton(R.drawable.ic_history, R.string.history) { onEvent(BrowsingEvent.History) }
        BarButton(R.drawable.ic_settings, R.string.settings) { onEvent(BrowsingEvent.Settings) }
    }
    if (choosing) {
        val top = SafeArea.calculateTopPadding() + Size.ControlsBarHeight + Space.S8
        TextSizeMenu(
            state.textSize,
            onEvent,
            Modifier.offset { IntOffset(textSizeLeft, top.roundToPx()) }.inert(blocked),
        )
    }
    // Also when the focused button can no longer be used, as Forward after the page moved on.
    LaunchedEffect(focused, blocked, choosing) {
        when {
            choosing -> {
                returnToTextSize = true
            }

            blocked -> {}

            // Even when something has focus: Compose moves it to the address when the menu goes.
            returnToTextSize -> {
                textSize.focusWhenShown()
                returnToTextSize = false
            }

            !focused -> {
                address.focusWhenShown()
            }
        }
    }
}

/** The text sizes, with focus on the current one. Choosing one keeps the menu open, to compare them on the page. */
@Composable
private fun TextSizeMenu(
    current: Int,
    onEvent: (BrowsingEvent) -> Unit,
    modifier: Modifier,
) {
    val chosen = remember { FocusRequester() }
    ActionPanel(modifier.width(Size.TextSizeMenuWidth)) {
        TextSizes.forEach { percent ->
            TvRow(
                stringResource(R.string.text_size_level, percent),
                { onEvent(BrowsingEvent.SetTextSize(percent)) },
                if (percent == current) Modifier.focusRequester(chosen) else Modifier,
                rowSize = RowSize.Action,
                trailing = { look -> if (percent == current) ChosenMark(look) },
            )
        }
    }
    LaunchedEffect(Unit) { chosen.focusWhenShown() }
}

@Composable
private fun BarButton(
    icon: Int,
    label: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TvIconButton(icon, stringResource(label), onClick, modifier, raised = false, enabled = enabled)
}
