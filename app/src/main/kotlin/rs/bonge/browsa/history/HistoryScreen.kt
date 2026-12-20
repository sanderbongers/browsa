package rs.bonge.browsa.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import rs.bonge.browsa.R
import rs.bonge.browsa.browser.SCRIM_ALPHA
import rs.bonge.browsa.browser.isSelect
import rs.bonge.browsa.design.Palette
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.components.ActionPanel
import rs.bonge.browsa.design.components.DayHeading
import rs.bonge.browsa.design.components.DialogPanel
import rs.bonge.browsa.design.components.EmptyState
import rs.bonge.browsa.design.components.ReturnFocus
import rs.bonge.browsa.design.components.RowSize
import rs.bonge.browsa.design.components.ScreenTitle
import rs.bonge.browsa.design.components.TvButton
import rs.bonge.browsa.design.components.TvRow
import rs.bonge.browsa.design.components.focusWhenShown
import rs.bonge.browsa.design.components.inert
import rs.bonge.browsa.design.components.tryFocus
import rs.bonge.browsa.sites.Site
import rs.bonge.browsa.sites.artwork

/** The most recent visit to a URL. */
data class Visit(
    val id: Long,
    val site: Site,
)

/** One day of history, newest first, under a heading such as "Today" (SPEC 5.7). */
data class HistoryDay(
    val heading: String,
    val visits: List<Visit>,
)

data class HistoryState(
    val days: List<HistoryDay> = emptyList(),
    /** The visit whose Remove panel is open. */
    val removing: Long? = null,
    val confirmClear: Boolean = false,
    val failed: Boolean = false,
)

sealed interface HistoryEvent {
    data class Open(
        val site: Site,
    ) : HistoryEvent

    data class ShowRemove(
        val visit: Long,
    ) : HistoryEvent

    data class Remove(
        val visit: Long,
    ) : HistoryEvent

    data object AskClear : HistoryEvent

    data class Clear(
        val confirmed: Boolean,
    ) : HistoryEvent
}

/**
 * History, grouped by day. Back is the host's: it closes the panel or the dialog, then the screen. When the panel or
 * the dialog closes, focus returns to the row or the button it came from, or to the first row when that is gone.
 */
@Composable
fun HistoryScreen(
    state: HistoryState,
    onEvent: (HistoryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val clear = remember { FocusRequester() }
    val rowFocus = remember { mutableMapOf<Long, FocusRequester>() }
    val empty = state.days.all { it.visits.isEmpty() }
    Box(modifier.fillMaxSize().background(Palette.Background)) {
        Column(Modifier.fillMaxSize().inert(state.confirmClear).padding(SafeArea)) {
            Row(
                Modifier.fillMaxWidth().inert(state.removing != null),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScreenTitle(stringResource(R.string.history))
                Spacer(Modifier.weight(1f))
                if (!empty) {
                    TvButton(
                        stringResource(R.string.clear_history),
                        { onEvent(HistoryEvent.AskClear) },
                        Modifier.focusRequester(clear),
                        icon = R.drawable.ic_delete,
                    )
                }
            }
            if (empty) {
                EmptyState(
                    stringResource(if (state.failed) R.string.history_read_failed else R.string.no_history),
                    Modifier.padding(top = Space.S32),
                )
            } else {
                Entries(state, onEvent, first) { rowFocus.getOrPut(it) { FocusRequester() } }
            }
        }
        if (state.confirmClear) ClearDialog(onEvent)
    }
    LaunchedEffect(empty) { if (!empty) first.focusWhenShown() }
    ReturnFocus(state.removing) { if (rowFocus[it]?.tryFocus() != true) first.tryFocus() }
    ReturnFocus(state.confirmClear.takeIf { it }) { clear.tryFocus() }
}

@Composable
private fun Entries(
    state: HistoryState,
    onEvent: (HistoryEvent) -> Unit,
    first: FocusRequester,
    focusFor: (Long) -> FocusRequester,
) {
    val firstVisit = state.days.firstNotNullOfOrNull { it.visits.firstOrNull() }?.id
    LazyColumn(
        // Out by the rows' padding, so icons and headings line up with the screen title.
        Modifier.offset(x = -Space.S16).width(Size.HistoryColumnWidth),
        contentPadding = PaddingValues(vertical = Space.S16),
    ) {
        state.days.forEach { day ->
            item(key = "day " + day.heading) { DayHeading(day.heading) }
            items(day.visits, key = { it.id }) { visit ->
                val site = visit.site
                val modifier =
                    Modifier
                        .focusRequester(focusFor(visit.id))
                        .then(if (visit.id == firstVisit) Modifier.focusRequester(first) else Modifier)
                        .remoteSelect(
                            onPress = { onEvent(HistoryEvent.Open(site)) },
                            onHold = { onEvent(HistoryEvent.ShowRemove(visit.id)) },
                        )
                Column {
                    // While the Remove panel is open, only the panel takes focus.
                    Box(Modifier.inert(state.removing != null)) {
                        TvRow(
                            site.title,
                            { onEvent(HistoryEvent.Open(site)) },
                            modifier,
                            icon = site.artwork().painter,
                            tintIcon = false,
                            detail = site.domain,
                            onLongClick = { onEvent(HistoryEvent.ShowRemove(visit.id)) },
                        )
                    }
                    if (state.removing == visit.id) RemovePanel(visit.id, onEvent)
                }
            }
        }
    }
}

/** Long-press on a row offers Remove, in the action panel below the row (SPEC 5.7). */
@Composable
private fun RemovePanel(
    visit: Long,
    onEvent: (HistoryEvent) -> Unit,
) {
    val remove = remember { FocusRequester() }
    ActionPanel(Modifier.padding(start = Space.S48, top = Space.S4, bottom = Space.S8)) {
        TvRow(
            stringResource(R.string.remove),
            { onEvent(HistoryEvent.Remove(visit)) },
            Modifier.focusRequester(remove).remoteSelect({ onEvent(HistoryEvent.Remove(visit)) }),
            rowSize = RowSize.Action,
            icon = painterResource(R.drawable.ic_delete),
        )
    }
    LaunchedEffect(visit) { remove.focusWhenShown() }
}

@Composable
private fun ClearDialog(onEvent: (HistoryEvent) -> Unit) {
    val cancel = remember { FocusRequester() }
    Box(
        Modifier.fillMaxSize().background(Palette.Background.copy(alpha = SCRIM_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        DialogPanel(stringResource(R.string.clear_history_question), stringResource(R.string.clear_history_text)) {
            TvButton(stringResource(R.string.cancel), {
                onEvent(HistoryEvent.Clear(confirmed = false))
            }, Modifier.focusRequester(cancel))
            val confirm = { onEvent(HistoryEvent.Clear(confirmed = true)) }
            TvButton(stringResource(R.string.clear), confirm, Modifier.remoteSelect(confirm))
        }
    }
    // Cancel takes focus, so a stray Select does not wipe history.
    LaunchedEffect(Unit) { cancel.focusWhenShown() }
}

// A hold moves focus to Remove. Its repeats and release must never confirm the action.
@Composable
private fun Modifier.remoteSelect(
    onPress: () -> Unit,
    onHold: (() -> Unit)? = null,
): Modifier {
    val press = remember { SelectPress() }
    return onFocusChanged { if (!it.isFocused) press.down = null }
        .onPreviewKeyEvent {
            val event = it.nativeKeyEvent
            if (!event.isSelect()) return@onPreviewKeyEvent false
            when (event.action) {
                android.view.KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) press.down = event.keyCode
                    if (event.isLongPress && press.down == event.keyCode) {
                        press.down = null
                        onHold?.invoke()
                    }
                }

                android.view.KeyEvent.ACTION_UP -> {
                    val pressed = press.down == event.keyCode
                    press.down = null
                    if (pressed && !event.isCanceled) onPress()
                }
            }
            true
        }
}

private class SelectPress {
    var down: Int? = null
}
