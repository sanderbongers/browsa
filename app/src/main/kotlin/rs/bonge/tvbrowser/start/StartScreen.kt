package rs.bonge.tvbrowser.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtMost
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.browser.SCRIM_ALPHA
import rs.bonge.tvbrowser.browser.isSelect
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.SafeArea
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.components.ActionPanel
import rs.bonge.tvbrowser.design.components.BookmarkTile
import rs.bonge.tvbrowser.design.components.DialogPanel
import rs.bonge.tvbrowser.design.components.EmptyState
import rs.bonge.tvbrowser.design.components.FieldFace
import rs.bonge.tvbrowser.design.components.ReturnFocus
import rs.bonge.tvbrowser.design.components.RowSize
import rs.bonge.tvbrowser.design.components.TvButton
import rs.bonge.tvbrowser.design.components.TvIconButton
import rs.bonge.tvbrowser.design.components.TvRow
import rs.bonge.tvbrowser.design.components.TvTextField
import rs.bonge.tvbrowser.design.components.focusWhenShown
import rs.bonge.tvbrowser.design.components.inert
import rs.bonge.tvbrowser.design.components.lookOf
import rs.bonge.tvbrowser.design.components.rememberInteractionSource
import rs.bonge.tvbrowser.design.components.tryFocus
import rs.bonge.tvbrowser.sites.Site
import rs.bonge.tvbrowser.sites.artwork

/** What the start screen shows (SPEC 5.1, 5.6). Bookmarks are referred to by their place in [bookmarks]. */
data class StartState(
    /** The page that was open last, shown first as Continue. */
    val continueWith: Site? = null,
    val bookmarks: List<Site> = emptyList(),
    /** The bookmark whose actions panel is open. */
    val actionsFor: Int? = null,
    /** The bookmark being moved. */
    val moving: Int? = null,
    /** The bookmark being renamed. */
    val renaming: Int? = null,
    val removing: Int? = null,
    val completedWrite: Int = 0,
    val voiceAvailable: Boolean = true,
    /** Until the bookmarks are read, so the empty state does not flash when the app opens. */
    val loading: Boolean = false,
    /** Another screen or the address overlay is over this one, which then takes no focus. */
    val covered: Boolean = false,
    val editing: Boolean = false,
)

sealed interface StartEvent {
    data object Search : StartEvent

    data object Voice : StartEvent

    data object History : StartEvent

    data object Settings : StartEvent

    /** The Continue tile. */
    data object Continue : StartEvent

    data class Open(
        val site: Site,
    ) : StartEvent

    data class ShowActions(
        val bookmark: Int,
    ) : StartEvent

    data object Rename : StartEvent

    data class SaveName(
        val title: String,
    ) : StartEvent

    data object StartMove : StartEvent

    data object Remove : StartEvent

    /** Left or Right while moving: -1 or 1. */
    data class MoveBy(
        val step: Int,
    ) : StartEvent

    data object Drop : StartEvent

    /** Cancel in the rename dialog. */
    data object Dismiss : StartEvent
}

/**
 * The start screen. Back is the host's: it closes the panel or the dialog, cancels a move or leaves the app. When the
 * panel or the dialog closes, focus returns to the bookmark it was for.
 */
@Composable
fun StartScreen(
    state: StartState,
    onEvent: (StartEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val search = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    val tileFocus = remember { mutableMapOf<Int, FocusRequester>() }
    val tileBounds = remember { mutableStateMapOf<Int, Rect>() }
    val actions = state.actionsFor?.takeIf { it in state.bookmarks.indices }
    val anchor = actions?.let { tileBounds[it] }
    val renaming = state.renaming?.takeIf { it in state.bookmarks.indices }
    // A held Select can change focus before its repeats and key-up arrive.
    val select = remember { BookmarkSelect() }
    BoxWithConstraints(
        modifier.fillMaxSize().background(Palette.Background).onPreviewKeyEvent {
            select.consumeRemainder(it.nativeKeyEvent)
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .inert(anchor != null || renaming != null || state.covered)
                .padding(top = SafeArea.calculateTopPadding()),
        ) {
            TopRow(state, onEvent, search, first)
            // The tile row's own padding leaves room for a focused tile's growth and shadow.
            Spacer(Modifier.height(Size.TileRowTop - TileRowPadding))
            if (state.continueWith == null && state.bookmarks.isEmpty()) {
                if (!state.loading && !state.editing) {
                    EmptyState(stringResource(R.string.no_bookmarks), Modifier.padding(horizontal = Space.S48))
                }
            } else {
                Tiles(state, onEvent, first, select, { tileFocus.getOrPut(it) { FocusRequester() } }) { index, rect ->
                    tileBounds[index] = rect
                }
            }
        }
        if (actions != null && anchor != null) {
            val density = LocalDensity.current
            // Below the tile and its title, kept inside the safe area.
            val x = with(density) { anchor.left.toDp() }.coerceAtMost(maxWidth - Size.ActionPanelWidth - Space.S48)
            val y = with(density) { anchor.bottom.toDp() } + Space.S8
            BookmarkActions(actions, state.bookmarks[actions], onEvent, Modifier.offset(x = x, y = y))
        }
        if (renaming != null) RenameDialog(renaming, state.bookmarks[renaming], onEvent)
    }
    LaunchedEffect(state.covered) {
        if (!state.covered) search.focusWhenShown()
    }
    // A removed bookmark's tile is gone, so focus goes to the search field.
    ReturnFocus((actions ?: renaming ?: state.removing)?.let { state.bookmarks[it] }) { previous ->
        if (!state.covered) {
            val index =
                state.bookmarks.indexOfFirst {
                    it.bookmark?.id == previous.bookmark?.id &&
                        it.url == previous.url
                }
            if (tileFocus[index]?.tryFocus() != true) search.tryFocus()
        }
    }
}

@Composable
private fun TopRow(
    state: StartState,
    onEvent: (StartEvent) -> Unit,
    search: FocusRequester,
    first: FocusRequester,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.S48),
        horizontalArrangement = Arrangement.spacedBy(Size.VoiceButtonGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.editing) {
            Spacer(Modifier.height(Size.SearchField.height))
        } else {
            val source = rememberInteractionSource()
            FieldFace(
                text = "",
                placeholder = stringResource(R.string.search_hint),
                look = lookOf(source, enabled = true),
                size = Size.SearchField,
                modifier =
                    Modifier
                        .focusRequester(search)
                        .onPreviewKeyEvent {
                            // Fall back to the visible row when its first tile is scrolled out.
                            it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && first.tryFocus()
                        }.clickable(source, indication = null) { onEvent(StartEvent.Search) },
                icon = R.drawable.ic_search,
            )
            if (state.voiceAvailable) {
                TvIconButton(
                    R.drawable.ic_mic,
                    stringResource(R.string.voice),
                    onClick = { onEvent(StartEvent.Voice) },
                    size = Size.VoiceButton,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
            TvIconButton(R.drawable.ic_history, stringResource(R.string.history), { onEvent(StartEvent.History) })
            TvIconButton(R.drawable.ic_settings, stringResource(R.string.settings), { onEvent(StartEvent.Settings) })
        }
    }
}

@Composable
private fun Tiles(
    state: StartState,
    onEvent: (StartEvent) -> Unit,
    first: FocusRequester,
    select: BookmarkSelect,
    focusFor: (Int) -> FocusRequester,
    onBounds: (Int, Rect) -> Unit,
) {
    val moving = state.moving
    val list = rememberLazyListState()
    // Keyed by address, and by how many earlier bookmarks share it, so a moved tile keeps its element and its focus.
    val keys =
        remember(state.bookmarks) {
            val seen = mutableMapOf<String, Int>()
            state.bookmarks.map { site ->
                val n = seen.merge(site.url, 1, Int::plus)
                "${site.url} $n"
            }
        }
    val lifted = remember { BringIntoViewRequester() }
    LaunchedEffect(moving) {
        if (moving == null) return@LaunchedEffect
        focusFor(moving).focusWhenShown()
        lifted.bringIntoView()
    }
    LazyRow(
        Modifier.onPreviewKeyEvent {
            // While a tile is lifted, Left and Right move it, Select drops it, and Up and Down do nothing (SPEC 5.6).
            if (moving == null) return@onPreviewKeyEvent false
            val event = it.nativeKeyEvent
            if (event.isSelect()) {
                if (it.type == KeyEventType.KeyDown && event.repeatCount == 0) select.dropKey = event.keyCode
                if (it.type == KeyEventType.KeyUp) {
                    val matching = select.dropKey == event.keyCode
                    select.dropKey = null
                    if (matching && !event.isCanceled) onEvent(StartEvent.Drop)
                }
                return@onPreviewKeyEvent true
            }
            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (it.key) {
                Key.DirectionLeft -> {
                    onEvent(StartEvent.MoveBy(-1))
                }

                Key.DirectionRight -> {
                    onEvent(StartEvent.MoveBy(1))
                }

                Key.DirectionUp, Key.DirectionDown -> {}

                else -> {
                    return@onPreviewKeyEvent false
                }
            }
            true
        },
        state = list,
        contentPadding = PaddingValues(horizontal = Space.S48, vertical = TileRowPadding),
        horizontalArrangement = Arrangement.spacedBy(Size.TileGap),
    ) {
        state.continueWith?.let { site ->
            item(key = "continue") {
                val art = site.artwork()
                BookmarkTile(
                    stringResource(R.string.continue_tile, site.title),
                    art.painter,
                    art.tint,
                    smallIcon = art.small,
                    onClick = { onEvent(StartEvent.Continue) },
                    onLongClick = {},
                    modifier = Modifier.focusRequester(first),
                )
            }
        }
        itemsIndexed(state.bookmarks, key = { index, _ -> keys[index] }) { index, site ->
            val art = site.artwork()
            BookmarkTile(
                site.title,
                art.painter,
                art.tint,
                smallIcon = art.small,
                onClick = { onEvent(StartEvent.Open(site)) },
                onLongClick = { onEvent(StartEvent.ShowActions(index)) },
                modifier =
                    Modifier
                        .onGloballyPositioned { onBounds(index, it.boundsInRoot()) }
                        .onPreviewKeyEvent { key ->
                            val event = key.nativeKeyEvent
                            if (!event.isSelect() || moving != null) return@onPreviewKeyEvent false
                            if (key.type == KeyEventType.KeyDown && event.repeatCount == 0) select.pressed = site
                            if (select.pressed != site) return@onPreviewKeyEvent true
                            if (event.isLongPress) {
                                select.held = true
                                select.pressed = null
                                onEvent(StartEvent.ShowActions(index))
                            } else if (key.type == KeyEventType.KeyUp) {
                                select.pressed = null
                                if (!event.isCanceled) onEvent(StartEvent.Open(site))
                            }
                            true
                        }.focusRequester(focusFor(index))
                        .then(
                            if (index == 0 &&
                                state.continueWith == null
                            ) {
                                Modifier.focusRequester(first)
                            } else {
                                Modifier
                            },
                        ).then(if (index == moving) Modifier.bringIntoViewRequester(lifted) else Modifier),
                lifted = index == moving,
            )
        }
    }
}

/** The actions panel, opening below the tile it acts on with Open focused (SPEC 5.6). */
@Composable
private fun BookmarkActions(
    bookmark: Int,
    site: Site,
    onEvent: (StartEvent) -> Unit,
    modifier: Modifier,
) {
    val first = remember { FocusRequester() }
    ActionPanel(modifier) {
        TvRow(
            stringResource(R.string.open),
            onClick = { onEvent(StartEvent.Open(site)) },
            modifier = Modifier.focusRequester(first),
            rowSize = RowSize.Action,
            icon = painterResource(R.drawable.ic_open_in_new),
        )
        TvRow(
            stringResource(R.string.rename),
            onClick = { onEvent(StartEvent.Rename) },
            rowSize = RowSize.Action,
            icon = painterResource(R.drawable.ic_edit),
        )
        TvRow(
            stringResource(R.string.move),
            onClick = { onEvent(StartEvent.StartMove) },
            rowSize = RowSize.Action,
            icon = painterResource(R.drawable.ic_swap_horiz),
        )
        TvRow(
            stringResource(R.string.remove),
            onClick = { onEvent(StartEvent.Remove) },
            rowSize = RowSize.Action,
            icon = painterResource(R.drawable.ic_delete),
        )
    }
    LaunchedEffect(bookmark) { first.focusWhenShown() }
}

/** Rename: the title in a field with the keyboard open (SPEC 5.6). */
@Composable
private fun RenameDialog(
    bookmark: Int,
    site: Site,
    onEvent: (StartEvent) -> Unit,
) {
    key(bookmark) {
        val title = rememberTextFieldState(site.title)
        val field = remember { FocusRequester() }
        val save = { onEvent(StartEvent.SaveName(title.text.toString())) }
        Box(
            Modifier.fillMaxSize().background(Palette.Background.copy(alpha = SCRIM_ALPHA)),
            contentAlignment = Alignment.Center,
        ) {
            DialogPanel(
                stringResource(R.string.rename_bookmark),
                text = null,
                field = {
                    TvTextField(
                        title,
                        site.title,
                        DpSize(Size.DialogWidth - Space.S48, Size.DialogFieldHeight),
                        Modifier.focusRequester(field),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onKeyboardAction = { save() },
                    )
                },
            ) {
                TvButton(stringResource(R.string.cancel), { onEvent(StartEvent.Dismiss) })
                TvButton(stringResource(R.string.save), save, enabled = title.text.isNotBlank())
            }
        }
        LaunchedEffect(Unit) { field.focusWhenShown() }
    }
}

private class BookmarkSelect {
    var held = false
    var pressed: Site? = null
    var dropKey: Int? = null

    fun consumeRemainder(event: android.view.KeyEvent): Boolean {
        if (!event.isSelect()) return false
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            held = false
            dropKey = null
            pressed = null
        }
        if (!held) return false
        if (event.action == android.view.KeyEvent.ACTION_UP) held = false
        return true
    }
}

private val TileRowPadding = Space.S24
