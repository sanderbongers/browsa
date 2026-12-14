package rs.bonge.tvbrowser.design.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.design.Focus
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type

/** Disabled components keep their place but fade, and take no focus. */
internal const val DISABLED_ALPHA = 0.38f

/** Text and icons: textPrimary, or onFocusFill on a focused fill. */
fun contentColor(look: Look) = if (look == Look.Focused) Palette.OnFocusFill else Palette.TextPrimary

/** A capsule button with a label and an optional icon (SPEC 6.5). */
@Composable
fun TvButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    ButtonFace(
        label,
        lookOf(source, enabled),
        modifier.clickable(source, indication = null, enabled = enabled, onClick = onClick),
        icon,
    )
}

@Composable
fun ButtonFace(
    label: String,
    look: Look,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val fill = if (look == Look.Focused) Palette.FocusFill else Palette.SurfaceRaised
    Row(
        modifier
            .focusScale(look, Focus.BUTTON_SCALE)
            .alpha(if (look == Look.Disabled) DISABLED_ALPHA else 1f)
            .height(Size.ButtonHeight)
            .clip(CircleShape)
            .background(fill)
            .padding(horizontal = Size.ButtonPadding),
        horizontalArrangement = Arrangement.spacedBy(Space.S8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = contentColor(look))
        Text(label, style = Type.Callout, color = contentColor(look), maxLines = 1)
    }
}

/**
 * A round button with only an icon. [raised] gives it a fill at rest, for use on the page background. Without it the
 * button is bare at rest, for use on the material.
 */
@Composable
fun TvIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Size.IconButton,
    raised: Boolean = true,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    IconButtonFace(
        icon,
        label,
        lookOf(source, enabled),
        modifier.clickable(source, indication = null, enabled = enabled, onClick = onClick),
        size,
        raised,
    )
}

@Composable
fun IconButtonFace(
    @DrawableRes icon: Int,
    label: String,
    look: Look,
    modifier: Modifier = Modifier,
    size: Dp = Size.IconButton,
    raised: Boolean = true,
) {
    val fill =
        when {
            look == Look.Focused -> Palette.FocusFill
            raised -> Palette.SurfaceRaised
            else -> Color.Transparent
        }
    Box(
        modifier
            .focusScale(look, Focus.BUTTON_SCALE)
            .alpha(if (look == Look.Disabled) DISABLED_ALPHA else 1f)
            .size(size)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, Modifier.size(size / 2), tint = contentColor(look))
    }
}
