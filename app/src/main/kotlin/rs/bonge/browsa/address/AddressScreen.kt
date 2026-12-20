package rs.bonge.browsa.address

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import rs.bonge.browsa.R
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.components.AddressOverlay
import rs.bonge.browsa.design.components.ListeningState
import rs.bonge.browsa.design.components.RowSize
import rs.bonge.browsa.design.components.TvIconButton
import rs.bonge.browsa.design.components.TvRow
import rs.bonge.browsa.design.components.TvTextField
import rs.bonge.browsa.design.components.focusWhenShown
import rs.bonge.browsa.sites.Site
import rs.bonge.browsa.sites.artwork

/** A row below the field: a bookmark or history entry, or a search the engine suggests (SPEC 5.4). */
sealed interface Suggestion {
    data class Page(
        val site: Site,
    ) : Suggestion

    data class Search(
        val query: String,
    ) : Suggestion
}

/** Voice input does nothing yet, so its button stays hidden. */
const val VOICE_INPUT = false

/** What the overlay shows. [listening] holds the words heard so far while voice input runs, or null. */
data class AddressState(
    val suggestions: List<Suggestion> = emptyList(),
    val listening: String? = null,
    val voiceAvailable: Boolean = true,
)

sealed interface AddressEvent {
    /** The keyboard's action key: open the input as a URL or search for it (SPEC 7.8). */
    data object Submit : AddressEvent

    data class Choose(
        val suggestion: Suggestion,
    ) : AddressEvent

    data object Voice : AddressEvent
}

/**
 * The address and search overlay, drawn over the screen it was opened from. The field sits at the top of the safe area
 * with the suggestions directly below, clear of Gboard as far as they fit. [field] holds the text, the host fills it
 * with the current address. Back is the host's: it closes the keyboard first, then the overlay.
 */
@Composable
fun AddressScreen(
    field: TextFieldState,
    state: AddressState,
    onEvent: (AddressEvent) -> Unit,
    modifier: Modifier = Modifier,
    fromStart: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    val mic = remember { FocusRequester() }
    val listening = state.listening != null
    val size = if (fromStart) Size.SearchField else Size.AddressField
    val top = SafeArea.calculateTopPadding()
    // Keep the panel padding outside the original search field.
    val inset =
        if (fromStart) {
            Modifier.padding(start = Space.S48 - Space.S16, top = top - Space.S16)
        } else {
            Modifier.padding(top = top)
        }
    val alignment = if (fromStart) Alignment.TopStart else Alignment.TopCenter
    val voiceButton = @Composable {
        TvIconButton(
            R.drawable.ic_mic,
            stringResource(R.string.voice),
            onClick = { onEvent(AddressEvent.Voice) },
            modifier = Modifier.focusRequester(mic),
            size = Size.VoiceButton,
        )
    }
    val results: @Composable ColumnScope.() -> Unit = {
        val heard = state.listening
        if (heard != null) {
            ListeningState(
                heard.ifEmpty { stringResource(R.string.listening) },
                Modifier.fillMaxWidth().padding(vertical = Space.S24),
            )
        } else {
            state.suggestions.take(MAX_SUGGESTIONS).forEach { SuggestionRow(it, onEvent) }
        }
    }
    Box(modifier.fillMaxSize().then(inset), contentAlignment = alignment) {
        AddressOverlay(
            fieldWidth = size.width,
            field = {
                TvTextField(
                    field,
                    stringResource(R.string.search_hint),
                    size,
                    Modifier.focusRequester(focus),
                    icon = R.drawable.ic_search,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                            autoCorrectEnabled = false,
                        ),
                    onKeyboardAction = { onEvent(AddressEvent.Submit) },
                )
            },
            voice = if (state.voiceAvailable) voiceButton else null,
            content = if (state.listening == null && state.suggestions.isEmpty()) null else results,
        )
    }
    // While listening, the microphone holds focus, so the keyboard stays closed.
    LaunchedEffect(listening) { if (listening) mic.focusWhenShown() else focus.focusWhenShown() }
}

@Composable
private fun SuggestionRow(
    suggestion: Suggestion,
    onEvent: (AddressEvent) -> Unit,
) {
    val choose = { onEvent(AddressEvent.Choose(suggestion)) }
    when (suggestion) {
        is Suggestion.Page -> {
            TvRow(
                suggestion.site.title,
                choose,
                rowSize = RowSize.Suggestion,
                icon = suggestion.site.artwork().painter,
                tintIcon = false,
                detail = suggestion.site.domain,
            )
        }

        is Suggestion.Search -> {
            TvRow(
                suggestion.query,
                choose,
                rowSize = RowSize.Suggestion,
                icon = painterResource(R.drawable.ic_search),
            )
        }
    }
}
