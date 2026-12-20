package rs.bonge.browsa.design.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.browsa.R
import rs.bonge.browsa.design.Focus
import rs.bonge.browsa.design.Palette
import rs.bonge.browsa.design.Radius
import rs.bonge.browsa.design.Size
import rs.bonge.browsa.design.Space
import rs.bonge.browsa.design.Type

/** Secondary text: textSecondary at rest, and on a focused fill, where that fails contrast, a softer onFocusFill. */
internal fun secondaryColor(look: Look) =
    if (look == Look.Focused) Palette.OnFocusFill.copy(alpha = 0.7f) else Palette.TextSecondary

/**
 * The three row sizes. A [compact] row has its detail next to the title. In a panel a focused row does not grow
 * ([grows]), so it keeps its margin to the panel's edge.
 */
enum class RowSize(
    val height: Dp,
    val icon: Dp,
    val padding: Dp = Space.S16,
    val gap: Dp = Space.S16,
    val compact: Boolean = false,
    val grows: Boolean = false,
) {
    List(Size.ListRowHeight, Size.ListRowIcon, grows = true),

    /** Padded as the address field, so icons and titles line up with what is typed. */
    Suggestion(Size.SuggestionRowHeight, Size.SuggestionIcon, Space.S16 + Space.S4, Space.S12, compact = true),
    Action(Size.ActionRowHeight, Size.ActionIcon),
}

/**
 * A row in a list, a menu or the suggestions: an optional [leading] element such as a checkbox, an optional icon, a
 * title with an optional detail, and an optional [trailing] element such as a value or a toggle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rowSize: RowSize = RowSize.List,
    icon: Painter? = null,
    tintIcon: Boolean = true,
    detail: String? = null,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable (Look) -> Unit)? = null,
    trailing: (@Composable (Look) -> Unit)? = null,
) {
    val source = rememberInteractionSource()
    RowFace(
        title,
        lookOf(source, enabled),
        modifier.combinedClickable(
            source,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick,
            onClick = onClick,
        ),
        rowSize,
        icon,
        tintIcon,
        detail,
        leading,
        trailing,
    )
}

@Composable
fun RowFace(
    title: String,
    look: Look,
    modifier: Modifier = Modifier,
    rowSize: RowSize = RowSize.List,
    icon: Painter? = null,
    tintIcon: Boolean = true,
    detail: String? = null,
    leading: (@Composable (Look) -> Unit)? = null,
    trailing: (@Composable (Look) -> Unit)? = null,
) {
    Row(
        modifier
            .focusScale(look, if (rowSize.grows) Focus.BUTTON_SCALE else 1f)
            .alpha(if (look == Look.Disabled) DISABLED_ALPHA else 1f)
            .fillMaxWidth()
            .height(rowSize.height)
            .clip(Radius.Tile)
            .background(if (look == Look.Focused) Palette.FocusFill else Color.Transparent)
            .padding(horizontal = rowSize.padding),
        horizontalArrangement = Arrangement.spacedBy(rowSize.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading(look)
        if (icon != null) {
            Icon(
                icon,
                null,
                Modifier.size(rowSize.icon),
                tint = if (tintIcon) contentColor(look) else Color.Unspecified,
            )
        }
        if (rowSize.compact) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Space.S12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RowTitle(title, look, Modifier.weight(1f, fill = false))
                if (detail != null) RowDetail(detail, look, Modifier.widthIn(max = Size.SuggestionDetailWidth))
            }
        } else {
            Column(Modifier.weight(1f)) {
                RowTitle(title, look)
                if (detail != null) RowDetail(detail, look)
            }
        }
        if (trailing != null) trailing(look)
    }
}

@Composable
private fun RowTitle(
    text: String,
    look: Look,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier,
        style = Type.Body,
        color = contentColor(look),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RowDetail(
    text: String,
    look: Look,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier,
        style = Type.Caption,
        color = secondaryColor(look),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A value at the end of a settings row, such as the chosen search engine. */
@Composable
fun RowValue(
    text: String,
    look: Look,
) {
    Text(text, style = Type.Body, color = secondaryColor(look), maxLines = 1)
}

/** The check at the end of the chosen row in a list of choices. */
@Composable
fun ChosenMark(look: Look) {
    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = contentColor(look))
}

/** The heading above a day's rows in History (SPEC 5.7). */
@Composable
fun DayHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.height(Size.DayHeadingHeight).padding(horizontal = Space.S16), Alignment.CenterStart) {
        Text(text, style = Type.Callout, color = Palette.TextSecondary)
    }
}

/** The panel of actions for a bookmark or history row (SPEC 5.6, 5.7). It holds [RowSize.Action] rows. */
@Composable
fun ActionPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .width(Size.ActionPanelWidth)
            .material(Radius.Panel)
            .padding(Space.S8),
    ) {
        content()
    }
}
