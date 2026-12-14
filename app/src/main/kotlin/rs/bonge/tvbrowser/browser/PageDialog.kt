package rs.bonge.tvbrowser.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.components.DialogPanel
import rs.bonge.tvbrowser.design.components.TvButton
import rs.bonge.tvbrowser.design.components.TvTextField
import rs.bonge.tvbrowser.design.components.focusWhenShown
import rs.bonge.tvbrowser.design.components.tryFocus

/** A dialog a page asked for. Its title is the site's domain, so a page cannot pose as the app (SPEC 5.10). */
sealed interface PageDialog {
    val domain: String

    data class Alert(
        override val domain: String,
        val message: String,
    ) : PageDialog

    data class Confirm(
        override val domain: String,
        val message: String,
    ) : PageDialog

    data class Prompt(
        override val domain: String,
        val message: String,
        val default: String = "",
    ) : PageDialog

    /** HTTP authentication. */
    data class SignIn(
        override val domain: String,
    ) : PageDialog
}

@Composable
internal fun PageDialogOverlay(
    dialog: PageDialog,
    onEvent: (BrowsingEvent) -> Unit,
) {
    // Each dialog starts afresh: a second prompt does not keep the first one's text.
    key(dialog) { DialogContent(dialog, onEvent) }
}

@Composable
private fun DialogContent(
    dialog: PageDialog,
    onEvent: (BrowsingEvent) -> Unit,
) {
    val first = remember { FocusRequester() }
    val password = remember { FocusRequester() }
    val fieldSize = DpSize(Size.DialogWidth - Space.S48, Size.DialogFieldHeight)
    val fields: List<TextFieldState> =
        when (dialog) {
            is PageDialog.Prompt -> listOf(rememberTextFieldState(dialog.default))
            is PageDialog.SignIn -> listOf(rememberTextFieldState(), rememberTextFieldState())
            else -> emptyList()
        }
    val text =
        when (dialog) {
            is PageDialog.Alert -> dialog.message
            is PageDialog.Confirm -> dialog.message
            is PageDialog.Prompt -> dialog.message
            is PageDialog.SignIn -> stringResource(R.string.sign_in_text)
        }
    val ok = { onEvent(BrowsingEvent.DialogAnswer(ok = true, values = fields.map { it.text.toString() })) }
    val cancel = { onEvent(BrowsingEvent.DialogAnswer(ok = false)) }
    Box(
        Modifier.fillMaxSize().background(Palette.Background.copy(alpha = SCRIM_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        DialogPanel(
            dialog.domain,
            text,
            field =
                fields.takeIf { it.isNotEmpty() }?.let {
                    {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.S12)) {
                            if (dialog is PageDialog.SignIn) {
                                TvTextField(
                                    it[0],
                                    stringResource(R.string.user_name),
                                    fieldSize,
                                    Modifier.focusRequester(first),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    onKeyboardAction = { password.tryFocus() },
                                )
                                TvTextField(
                                    it[1],
                                    stringResource(R.string.password),
                                    fieldSize,
                                    Modifier.focusRequester(password),
                                    keyboardOptions =
                                        KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done,
                                        ),
                                    onKeyboardAction = { ok() },
                                    secure = true,
                                )
                            } else {
                                TvTextField(
                                    it[0],
                                    "",
                                    fieldSize,
                                    Modifier.focusRequester(first),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    onKeyboardAction = { ok() },
                                )
                            }
                        }
                    }
                },
        ) {
            if (dialog !is PageDialog.Alert) TvButton(stringResource(R.string.cancel), cancel)
            val label = if (dialog is PageDialog.SignIn) R.string.sign_in else R.string.ok
            val okModifier = if (fields.isEmpty()) Modifier.focusRequester(first) else Modifier
            TvButton(stringResource(label), ok, okModifier)
        }
    }
    LaunchedEffect(Unit) { first.focusWhenShown() }
}
