package rs.bonge.tvbrowser.design.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.design.Focus
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type

/**
 * A text field: the address field, the search field on the start screen and fields in dialogs (SPEC 6.5). A [secure]
 * field shows dots instead of what is typed, for passwords.
 */
@Composable
fun TvTextField(
    state: TextFieldState,
    placeholder: String,
    size: DpSize,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    secure: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val look = lookOf(source, enabled = true)
    val textStyle = Type.Body.copy(color = Palette.TextPrimary)
    val cursor = SolidColor(Palette.Accent)
    val decorator =
        TextFieldDecorator { field ->
            // The inner field holds focus, the cursor and the keyboard connection, so it is always composed.
            FieldFrame(look, size, icon) {
                if (state.text.isEmpty()) Placeholder(placeholder)
                Box(Modifier.fillMaxWidth()) { field() }
            }
        }
    if (secure) {
        BasicSecureTextField(
            state,
            modifier,
            onKeyboardAction = onKeyboardAction,
            interactionSource = source,
            cursorBrush = cursor,
            decorator = decorator,
            keyboardOptions = keyboardOptions,
            textStyle = textStyle,
        )
    } else {
        BasicTextField(
            state,
            modifier,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
            interactionSource = source,
            cursorBrush = cursor,
            decorator = decorator,
        )
    }
}

/** The field's look with fixed text, for the catalogue and for fields that open an overlay on Select. */
@Composable
fun FieldFace(
    text: String,
    placeholder: String,
    look: Look,
    size: DpSize,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    FieldFrame(look, size, icon, modifier) {
        if (text.isEmpty()) {
            Placeholder(placeholder)
        } else {
            Text(text, style = Type.Body, color = Palette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FieldFrame(
    look: Look,
    size: DpSize,
    @DrawableRes icon: Int?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Palette.SurfaceRaised)
            .border(Focus.FieldOutline, if (look == Look.Focused) Palette.Accent else Color.Transparent, CircleShape)
            .padding(horizontal = Space.S16 + Space.S4),
        horizontalArrangement = Arrangement.spacedBy(Space.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Palette.TextSecondary)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun Placeholder(text: String) {
    Text(text, style = Type.Body, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
