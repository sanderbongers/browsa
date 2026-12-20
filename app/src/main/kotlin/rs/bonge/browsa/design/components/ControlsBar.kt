package rs.bonge.browsa.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.browsa.design.Palette
import rs.bonge.browsa.design.Radius
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.Type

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
            .padding(start = Space.S12, end = Size.ControlsBarPadding),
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
    val source = rememberInteractionSource()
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
            .height(Size.BarAddressHeight)
            .clip(Radius.Tile)
            .background(if (look == Look.Focused) Palette.FocusFill else Color.Transparent)
            .padding(start = Space.S8, end = Space.S16),
        horizontalArrangement = Arrangement.spacedBy(Space.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(Size.BarIcon), tint = if (tintIcon) contentColor(look) else Color.Unspecified)
        // The line heights leave more room above the title than below the domain.
        Column(Modifier.offset(y = -Size.BarTitleLift).widthIn(max = Size.BarTitleWidth)) {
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
