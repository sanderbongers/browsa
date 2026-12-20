package rs.bonge.browsa.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import rs.bonge.browsa.R
import rs.bonge.browsa.browser.SCRIM_ALPHA
import rs.bonge.browsa.data.settings.isSearchTemplate
import rs.bonge.browsa.design.Palette
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.Type
import rs.bonge.browsa.design.components.Checkbox
import rs.bonge.browsa.design.components.ChosenMark
import rs.bonge.browsa.design.components.DialogPanel
import rs.bonge.browsa.design.components.Look
import rs.bonge.browsa.design.components.ReturnFocus
import rs.bonge.browsa.design.components.RowFace
import rs.bonge.browsa.design.components.RowValue
import rs.bonge.browsa.design.components.ScreenTitle
import rs.bonge.browsa.design.components.Toggle
import rs.bonge.browsa.design.components.TvButton
import rs.bonge.browsa.design.components.TvRow
import rs.bonge.browsa.design.components.TvTextField
import rs.bonge.browsa.design.components.focusWhenShown
import rs.bonge.browsa.design.components.inert
import rs.bonge.browsa.design.components.tryFocus

/** The settings of SPEC 5.8 and 8.4, as the screen shows them. */
data class SettingsState(
    val engines: List<String> = listOf("DuckDuckGo", "Google", "Kagi"),
    /** The chosen engine: a place in [engines], or one past the end for the custom template. */
    val engine: Int = 0,
    val customTemplate: String = "",
    val suggestions: Boolean = false,
    val blockAds: Boolean = true,
    val hideCookieBanners: Boolean = true,
    /** Whether the two blocking rows show. */
    val blockingAvailable: Boolean = true,
    val defaultBrowser: Boolean = false,
    val version: String = "",
    /** The bundled works and their licences, for About (C10). */
    val licences: List<Pair<String, String>> = emptyList(),
    val panel: SettingsPanel? = null,
)

/** A dialog or the About screen open over the settings. */
sealed interface SettingsPanel {
    data object Engines : SettingsPanel

    /** Entering the custom engine's address template. */
    data object CustomEngine : SettingsPanel

    data class ClearData(
        val history: Boolean = true,
        val cookies: Boolean = false,
        val cache: Boolean = true,
    ) : SettingsPanel

    data object About : SettingsPanel

    /** The bundled works and their licences, over About. */
    data object Licences : SettingsPanel

    /** The licence text of the bundled work at [index] in [SettingsState.licences], over the list. */
    data class Licence(
        val index: Int,
        val name: String,
        val text: String,
    ) : SettingsPanel
}

enum class Toggleable { Suggestions, BlockAds, HideCookieBanners }

enum class BrowsingData { History, Cookies, Cache }

sealed interface SettingsEvent {
    data object ChooseEngine : SettingsEvent

    /** An engine chosen. Choosing the custom template (index past [SettingsState.engines]) opens its dialog. */
    data class Engine(
        val index: Int,
    ) : SettingsEvent

    data class SaveTemplate(
        val template: String,
    ) : SettingsEvent

    /** Cancel in the engine and template dialogs. */
    data object Dismiss : SettingsEvent

    data class Toggle(
        val setting: Toggleable,
    ) : SettingsEvent

    data object DefaultBrowser : SettingsEvent

    data object ChooseData : SettingsEvent

    data class ToggleData(
        val data: BrowsingData,
    ) : SettingsEvent

    data class ClearData(
        val confirmed: Boolean,
    ) : SettingsEvent

    data object About : SettingsEvent

    /** Opens the app's page on GitHub. */
    data object GitHub : SettingsEvent

    data object Licences : SettingsEvent

    data class Licence(
        val index: Int,
    ) : SettingsEvent
}

/**
 * Settings, one centred column of rows. Back is the host's: it closes a dialog or About, then the screen. When a
 * dialog or About closes, focus returns to the row that opened it.
 */
@Composable
fun SettingsScreen(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember { SettingsRows() }
    // Where focus returns in About and in the list of licences.
    var readLicences by remember { mutableStateOf(false) }
    var readLicence by remember { mutableIntStateOf(0) }
    Box(modifier.fillMaxSize().background(Palette.Background).padding(SafeArea)) {
        when (val panel = state.panel) {
            SettingsPanel.About -> {
                About(state, onEvent, readLicences)
            }

            SettingsPanel.Licences -> {
                readLicences = true
                Licences(state, onEvent, readLicence)
            }

            is SettingsPanel.Licence -> {
                readLicence = panel.index
                LicenceText(panel)
            }

            else -> {
                readLicences = false
                readLicence = 0
                Box(Modifier.inert(panel != null)) { Main(state, onEvent, rows) }
            }
        }
        when (val panel = state.panel) {
            SettingsPanel.Engines -> Engines(state, onEvent)
            SettingsPanel.CustomEngine -> CustomEngine(state, onEvent)
            is SettingsPanel.ClearData -> ClearData(panel, onEvent)
            else -> Unit
        }
    }
    ReturnFocus(state.panel) {
        when (it) {
            SettingsPanel.About, SettingsPanel.Licences, is SettingsPanel.Licence -> rows.about
            is SettingsPanel.ClearData -> rows.clearData
            else -> rows.engine
        }.tryFocus()
    }
}

/** The rows that open a dialog or About, for focus to return to. */
private class SettingsRows {
    val engine = FocusRequester()
    val clearData = FocusRequester()
    val about = FocusRequester()
}

@Composable
private fun Main(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    rows: SettingsRows,
) {
    Box(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.settings))
        Column(
            Modifier.width(Size.SettingsColumnWidth).align(Alignment.TopCenter).padding(top = Space.S48 + Space.S16),
        ) {
            TvRow(
                stringResource(R.string.search_engine),
                { onEvent(SettingsEvent.ChooseEngine) },
                Modifier.focusRequester(rows.engine),
                trailing = {
                    RowValue(
                        state.engines.getOrElse(state.engine) { stringResource(R.string.custom_engine) },
                        it,
                    )
                },
            )
            ToggleRow(
                R.string.search_suggestions,
                state.suggestions,
            ) { onEvent(SettingsEvent.Toggle(Toggleable.Suggestions)) }
            ToggleRow(R.string.default_browser, state.defaultBrowser) { onEvent(SettingsEvent.DefaultBrowser) }
            if (state.blockingAvailable) {
                ToggleRow(R.string.block_ads, state.blockAds) { onEvent(SettingsEvent.Toggle(Toggleable.BlockAds)) }
                ToggleRow(R.string.hide_cookie_banners, state.hideCookieBanners) {
                    onEvent(SettingsEvent.Toggle(Toggleable.HideCookieBanners))
                }
            }
            TvRow(
                stringResource(R.string.clear_browsing_data),
                { onEvent(SettingsEvent.ChooseData) },
                Modifier.focusRequester(rows.clearData),
            )
            TvRow(
                stringResource(R.string.about),
                { onEvent(SettingsEvent.About) },
                Modifier.focusRequester(rows.about),
            )
        }
    }
    LaunchedEffect(Unit) { if (state.panel == null) rows.engine.focusWhenShown() }
}

@Composable
private fun ToggleRow(
    title: Int,
    on: Boolean,
    onClick: () -> Unit,
) {
    TvRow(stringResource(title), onClick, trailing = { Toggle(on) })
}

/** The engines to choose from, the chosen one checked, with focus on it. */
@Composable
private fun Engines(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
) {
    val chosen = remember { FocusRequester() }
    val names = state.engines + stringResource(R.string.custom_engine)
    // An engine no longer offered counts as the first, so the dialog always has a focused row.
    val current = state.engine.takeIf { it in names.indices } ?: 0
    Scrim {
        DialogPanel(
            stringResource(R.string.search_engine),
            text = null,
            field = {
                Column {
                    names.forEachIndexed { index, name ->
                        TvRow(
                            name,
                            { onEvent(SettingsEvent.Engine(index)) },
                            if (index == current) Modifier.focusRequester(chosen) else Modifier,
                            trailing = { look -> if (index == current) ChosenMark(look) },
                        )
                    }
                }
            },
        ) {
            TvButton(stringResource(R.string.cancel), { onEvent(SettingsEvent.Dismiss) })
        }
    }
    LaunchedEffect(Unit) { chosen.focusWhenShown() }
}

/** The custom engine's address, with %s where the search terms go (SPEC 8.4). */
@Composable
private fun CustomEngine(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
) {
    val template = rememberTextFieldState(state.customTemplate)
    val field = remember { FocusRequester() }
    val valid = isSearchTemplate(template.text.toString())
    val save = { if (valid) onEvent(SettingsEvent.SaveTemplate(template.text.toString())) }
    Scrim {
        DialogPanel(
            stringResource(R.string.custom_engine),
            stringResource(R.string.custom_engine_text),
            field = {
                TvTextField(
                    template,
                    stringResource(R.string.custom_engine_hint),
                    DpSize(Size.DialogWidth - Space.S48, Size.DialogFieldHeight),
                    Modifier.focusRequester(field),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    onKeyboardAction = { save() },
                )
            },
        ) {
            TvButton(stringResource(R.string.cancel), { onEvent(SettingsEvent.Dismiss) })
            TvButton(stringResource(R.string.save), save, enabled = valid)
        }
    }
    LaunchedEffect(Unit) { field.focusWhenShown() }
}

@Composable
private fun ClearData(
    panel: SettingsPanel.ClearData,
    onEvent: (SettingsEvent) -> Unit,
) {
    val first = remember { FocusRequester() }
    Scrim {
        DialogPanel(
            stringResource(R.string.clear_browsing_data),
            text = null,
            field = {
                Column {
                    DataRow(R.string.data_history, panel.history, Modifier.focusRequester(first)) {
                        onEvent(SettingsEvent.ToggleData(BrowsingData.History))
                    }
                    DataRow(
                        R.string.data_cookies,
                        panel.cookies,
                    ) { onEvent(SettingsEvent.ToggleData(BrowsingData.Cookies)) }
                    DataRow(R.string.data_cache, panel.cache) { onEvent(SettingsEvent.ToggleData(BrowsingData.Cache)) }
                }
            },
        ) {
            TvButton(stringResource(R.string.cancel), { onEvent(SettingsEvent.ClearData(confirmed = false)) })
            TvButton(
                stringResource(R.string.clear),
                { onEvent(SettingsEvent.ClearData(confirmed = true)) },
                enabled = panel.history || panel.cookies || panel.cache,
            )
        }
    }
    LaunchedEffect(Unit) { first.focusWhenShown() }
}

@Composable
private fun DataRow(
    title: Int,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TvRow(stringResource(title), onClick, modifier, leading = { Checkbox(checked, it) })
}

/** About: the app's name and version, its licence, its address and the licences of what it bundles (C10). */
@Composable
private fun About(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    readLicences: Boolean,
) {
    val first = remember { FocusRequester() }
    val focused = Modifier.focusRequester(first)
    Box(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.about))
        Column(
            Modifier.width(Size.SettingsColumnWidth).align(Alignment.TopCenter).padding(top = Space.S48 + Space.S16),
        ) {
            RowFace(stringResource(R.string.app_name), Look.Resting, trailing = { RowValue(state.version, it) })
            RowFace(
                stringResource(R.string.licence),
                Look.Resting,
                trailing = { RowValue(stringResource(R.string.licence_mit), it) },
            )
            TvRow(
                stringResource(R.string.github),
                { onEvent(SettingsEvent.GitHub) },
                if (readLicences) Modifier else focused,
                trailing = { RowValue(stringResource(R.string.github_address), it) },
            )
            TvRow(
                stringResource(R.string.open_source_licences),
                { onEvent(SettingsEvent.Licences) },
                if (readLicences) focused else Modifier,
            )
        }
    }
    LaunchedEffect(Unit) { first.focusWhenShown() }
}

/** The bundled works by name, each with its licence, which Select opens. */
@Composable
private fun Licences(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    readLicence: Int,
) {
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.open_source_licences))
        LazyColumn(
            Modifier.width(Size.SettingsColumnWidth).align(Alignment.TopCenter).padding(top = Space.S48 + Space.S16),
            state = rememberLazyListState(readLicence),
        ) {
            items(state.licences.size) { index ->
                val (name, licence) = state.licences[index]
                TvRow(
                    name,
                    { onEvent(SettingsEvent.Licence(index)) },
                    if (index == readLicence) Modifier.focusRequester(first) else Modifier,
                    trailing = { RowValue(licence, it) },
                )
            }
        }
    }
    // The list is read when About first shows, so it can still be empty here.
    val loaded = state.licences.isNotEmpty()
    LaunchedEffect(loaded) { if (loaded) first.focusWhenShown() }
}

/** A licence text to read, which Up and Down scroll. */
@Composable
private fun LicenceText(panel: SettingsPanel.Licence) {
    val text = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { Size.LicenceScrollStep.toPx() }
    Box(Modifier.fillMaxSize()) {
        ScreenTitle(panel.name)
        Text(
            panel.text,
            Modifier
                .width(Size.SettingsColumnWidth)
                .align(Alignment.TopCenter)
                .padding(top = Space.S48 + Space.S16)
                .focusRequester(text)
                .onPreviewKeyEvent { event ->
                    val by =
                        when (event.key) {
                            Key.DirectionDown -> step
                            Key.DirectionUp -> -step
                            else -> return@onPreviewKeyEvent false
                        }
                    if (event.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(by) }
                    true
                }.focusable()
                .verticalScroll(scroll),
            style = Type.Body,
            color = Palette.TextSecondary,
        )
    }
    LaunchedEffect(Unit) { text.focusWhenShown() }
}

@Composable
private fun Scrim(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Palette.Background.copy(alpha = SCRIM_ALPHA)),
        contentAlignment = Alignment.Center,
    ) { content() }
}
