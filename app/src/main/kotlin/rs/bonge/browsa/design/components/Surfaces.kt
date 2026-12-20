package rs.bonge.browsa.design.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.browsa.R
import rs.bonge.browsa.design.Material
import rs.bonge.browsa.design.Motion
import rs.bonge.browsa.design.Palette
import rs.bonge.browsa.design.Radius
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.Type

/** The material of SPEC 6.7. Until task 2.5 decides on the blur, it is the solid fallback. */
fun Modifier.material(
    shape: Shape,
    alpha: Float = Material.ALPHA,
): Modifier = clip(shape).background(Palette.Surface.copy(alpha = alpha))

/**
 * The address and search overlay: the field, with the voice button to its right if there is one, and the suggestions
 * or the listening state below.
 */
@Composable
fun AddressOverlay(
    field: @Composable () -> Unit,
    voice: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    fieldWidth: Dp = Size.AddressField.width,
    content: (@Composable ColumnScope.() -> Unit)?,
) {
    val voiceWidth = if (voice == null) 0.dp else Size.VoiceButtonGap + Size.VoiceButton
    Column(
        modifier
            .width(fieldWidth + voiceWidth + Space.S16 * 2)
            .material(Radius.Panel, Material.LIST_ALPHA)
            .padding(Space.S16),
        verticalArrangement = Arrangement.spacedBy(Space.S8),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Size.VoiceButtonGap)) {
            field()
            if (voice != null) voice()
        }
        // As wide as the field, so a focused row lines up with it.
        if (content != null) Column(Modifier.width(fieldWidth), content = content)
    }
}

/** A short message at the bottom of the screen that takes no focus (SPEC 5.9). */
@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .height(Size.NoticeHeight)
            .material(CircleShape)
            .padding(horizontal = Size.ButtonPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.Callout, color = Palette.TextPrimary, maxLines = 1)
    }
}

/** A dialog: a title, an optional sentence, optional fields or rows, and buttons at the end (SPEC 5.10). */
@Composable
fun DialogPanel(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    field: (@Composable () -> Unit)? = null,
    buttons: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier
            .width(Size.DialogWidth)
            .material(Radius.Panel)
            .padding(Space.S24),
        verticalArrangement = Arrangement.spacedBy(Space.S12),
    ) {
        Text(title, style = Type.Title, color = Palette.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (text != null) Text(text, style = Type.Body, color = Palette.TextSecondary)
        if (field != null) field()
        Row(
            Modifier.fillMaxWidth().padding(top = Space.S12),
            horizontalArrangement = Arrangement.spacedBy(Space.S12, Alignment.End),
            content = buttons,
        )
    }
}

/** The panel over the page for an error, with an icon, a title, one sentence and two buttons (SPEC 5.9). */
@Composable
fun ErrorPanel(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    buttons: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier
            .width(Size.ErrorPanelWidth)
            .material(Radius.Panel)
            .padding(Size.ErrorPanelPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.S12),
    ) {
        Icon(
            painterResource(icon),
            null,
            Modifier.size(Size.ErrorIcon),
            tint = if (danger) Palette.Danger else Palette.TextSecondary,
        )
        Text(title, style = Type.Title, color = Palette.TextPrimary, textAlign = TextAlign.Center)
        Text(text, style = Type.Body, color = Palette.TextSecondary, textAlign = TextAlign.Center)
        Row(
            Modifier.padding(top = Space.S12),
            horizontalArrangement = Arrangement.spacedBy(Size.ErrorButtonGap),
            content = buttons,
        )
    }
}

/** The label at the top left for 2 seconds after a page loads: a lock and the domain (SPEC 5.2). */
@Composable
fun AddressHint(
    domain: String,
    secure: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .height(Size.AddressHintHeight)
            .material(CircleShape)
            .padding(horizontal = Size.AddressHintPadding),
        horizontalArrangement = Arrangement.spacedBy(Space.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (secure) R.drawable.ic_lock else R.drawable.ic_warning),
            null,
            Modifier.size(Size.Lock),
            tint = if (secure) Palette.TextSecondary else Palette.Danger,
        )
        Text(domain, style = Type.Callout, color = Palette.TextPrimary, maxLines = 1)
    }
}

/** The loading line along the top edge (SPEC 5.2). [fraction] runs from 0 to 1. */
@Composable
fun ProgressLine(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().height(Size.ProgressLine)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(Size.ProgressLine).background(Palette.Accent))
    }
}

/** The title of History and Settings (SPEC 6.5). */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = Type.Display, color = Palette.TextPrimary)
}

/** The line in place of a list that is empty. */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = Type.Body, color = Palette.TextSecondary, maxLines = 1)
}

/** Voice input listening: a pulsing microphone and the words heard so far (SPEC 5.5). */
@Composable
fun ListeningState(
    partial: String,
    modifier: Modifier = Modifier,
    pulse: Boolean = true,
) {
    val scale =
        if (pulse) {
            rememberInfiniteTransition(label = "listening")
                .animateFloat(
                    1f,
                    Motion.LISTENING_SCALE,
                    infiniteRepeatable(Motion.listeningPulse(), RepeatMode.Reverse),
                    "pulse",
                ).value
        } else {
            1f
        }
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.S16),
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }.size(Size.ListeningCircle)
                .clip(CircleShape)
                .background(Palette.Accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(32.dp), tint = Palette.OnFocusFill)
        }
        Text(partial, style = Type.Title, color = Palette.TextPrimary, textAlign = TextAlign.Center, maxLines = 2)
    }
}
