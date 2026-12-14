package rs.bonge.tvbrowser.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.design.Focus
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Radius
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type

/** The browsing controls bar: the page's address on the left, its buttons on the right (SPEC 5.3). */
@Composable
fun ControlsBar(
    address: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    buttons: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(Size.ControlsBarHeight)
            .material(Radius.Panel)
            .padding(horizontal = Size.ControlsBarPadding),
        horizontalArrangement = Arrangement.spacedBy(Size.BarButtonGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        address()
        Spacer(Modifier.weight(1f))
        buttons()
    }
}

/** The page's icon, title and domain in the bar. Select opens the address overlay. */
@Composable
fun BarAddress(
    icon: Painter,
    title: String,
    domain: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tintIcon: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    BarAddressFace(
        icon,
        title,
        domain,
        lookOf(source, enabled = true),
        modifier.clickable(source, indication = null, onClick = onClick),
        tintIcon,
    )
}

@Composable
fun BarAddressFace(
    icon: Painter,
    title: String,
    domain: String,
    look: Look,
    modifier: Modifier = Modifier,
    tintIcon: Boolean = false,
) {
    Row(
        modifier
            .focusScale(look, Focus.BUTTON_SCALE)
            .clip(Radius.Tile)
            .background(if (look == Look.Focused) Palette.FocusFill else Color.Transparent)
            .padding(horizontal = Space.S12, vertical = Space.S4),
        horizontalArrangement = Arrangement.spacedBy(Space.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(Size.BarIcon), tint = if (tintIcon) contentColor(look) else Color.Unspecified)
        Column(Modifier.widthIn(max = Size.BarTitleWidth)) {
            Text(
                title,
                style = Type.Headline,
                color = contentColor(look),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(domain, style = Type.Caption, color = secondaryColor(look), maxLines = 1)
        }
    }
}
