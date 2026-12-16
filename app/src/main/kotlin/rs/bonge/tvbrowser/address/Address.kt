package rs.bonge.tvbrowser.address

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/** The address overlay with its data: [onOpen] gets the address to open, and [onClose] is Back. */
@Composable
fun Address(
    model: AddressViewModel,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    val field = rememberTextFieldState()
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(model::type) }
    // So the next time it opens, it does not start with these suggestions.
    DisposableEffect(model) { onDispose { model.type("") } }
    BackHandler(onBack = onClose)
    AddressScreen(field, state, onEvent = { event ->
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
