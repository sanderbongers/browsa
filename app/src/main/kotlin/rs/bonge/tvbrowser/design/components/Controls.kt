package rs.bonge.tvbrowser.design.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.Motion
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Radius
import rs.bonge.tvbrowser.design.Size

/** An on and off switch at the end of a settings row. The row takes the focus and the click. */
@Composable
fun Toggle(
    on: Boolean,
    modifier: Modifier = Modifier,
) {
    val inset = (Size.Toggle.height - Size.ToggleThumb) / 2
    val travel = Size.Toggle.width - Size.ToggleThumb - inset * 2
    val x by animateDpAsState(if (on) travel else 0.dp, Motion.focus(), label = "thumb")
    Box(
        modifier
            .size(Size.Toggle)
            .clip(CircleShape)
            .background(if (on) Palette.Accent else Palette.TextSecondary.copy(alpha = 0.5f))
            .padding(inset),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .size(Size.ToggleThumb)
                .clip(CircleShape)
                .background(Palette.TextPrimary),
        )
    }
}

/** A checkbox at the start of a row, for Clear browsing data (SPEC 5.8). The row takes the focus and the click. */
@Composable
fun Checkbox(
    checked: Boolean,
    look: Look,
    modifier: Modifier = Modifier,
) {
    val box = modifier.size(Size.Checkbox).clip(Radius.Checkbox)
    if (checked) {
        Box(box.background(Palette.Accent), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = Palette.OnFocusFill)
        }
    } else {
        Box(box.border(2.dp, secondaryColor(look), Radius.Checkbox))
    }
}
