package rs.bonge.tvbrowser.address

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The address overlay with its data, starting with [current]: [onOpen] gets the address to open, [onClose] is Back. */
@Composable
fun Address(
    model: AddressViewModel,
    current: String,
    fromStart: Boolean,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    // Selected, so typing replaces it.
    val field = rememberTextFieldState(current, TextRange(0, current.length))
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // The current address needs no suggestions.
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect {
            model.type(
                if (it ==
                    current
                ) {
                    ""
                } else {
                    it
                },
            )
        }
    }
    // Gboard drops the selection when it opens.
    LaunchedEffect(field) {
        val dropped =
            withTimeoutOrNull(KEYBOARD_OPENS_MS) { snapshotFlow { field.selection }.first { it.collapsed } }
        if (dropped != null && field.text.toString() == current) field.edit { selectAll() }
    }
    // So the next time it opens, it does not start with these suggestions.
    DisposableEffect(model) { onDispose { model.type("") } }
    BackHandler(onBack = onClose)
    AddressScreen(field, state, fromStart = fromStart, onEvent = { event ->
        when (event) {
            AddressEvent.Submit -> {
                scope.launch { model.addressFor(field.text.toString())?.let(onOpen) }
            }

            is AddressEvent.Choose -> {
                scope.launch { onOpen(model.addressFor(event.suggestion)) }
            }

            // Voice comes with task 2.10.
            AddressEvent.Voice -> {}
        }
    })
}

private const val KEYBOARD_OPENS_MS = 1_000L
