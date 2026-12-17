package rs.bonge.tvbrowser.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.Focus
import rs.bonge.tvbrowser.design.Motion
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Radius
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type

fun tileFill(tint: Color) = tint.copy(alpha = 0.24f).compositeOver(Palette.Surface)

/** A bookmark tile with the site icon large and the title below (SPEC 6.5). Long-press opens its actions (5.6). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkTile(
    title: String,
    icon: Painter,
    tint: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    lifted: Boolean = false,
    smallIcon: Boolean = false,
) {
    val source = rememberInteractionSource()
    val direction = LocalDpadDirection.current
    TileFace(
        title,
        icon,
        tint,
        lookOf(source, enabled = true),
        modifier.combinedClickable(source, indication = null, onLongClick = onLongClick, onClick = onClick),
        lifted,
        smallIcon,
        lean = { direction.value },
    )
}

/**
 * The tile's look. A focused tile grows, casts a shadow and carries a soft highlight shifted towards [lean], the
 * direction of the last D-pad press, so it seems to tilt. [lean] is read while drawing, so a D-pad press redraws only
 * the focused tile. A lifted tile, being moved, has an accent outline and
 * chevrons on both sides.
 */
@Composable
fun TileFace(
    title: String,
    icon: Painter,
    tint: Color,
    look: Look,
    modifier: Modifier = Modifier,
    lifted: Boolean = false,
    smallIcon: Boolean = false,
    lean: () -> Offset = { Offset.Zero },
) {
    val focused = look == Look.Focused
    val shadow by animateFloatAsState(if (focused) Focus.TILE_SHADOW_ALPHA else 0f, Motion.focus(), label = "shadow")
    Column(
        modifier.zIndex(if (focused || lifted) 1f else 0f).width(Size.Tile.width),
        verticalArrangement = Arrangement.spacedBy(Space.S12),
    ) {
        Box {
            Box(
                Modifier
                    .focusScale(look, Focus.TILE_SCALE)
                    // A blurred shadow costs a draw even when invisible, so tiles at rest have none.
                    .then(
                        if (shadow > 0f) {
                            Modifier.dropShadow(
                                Radius.Tile,
                                Shadow(Focus.TileShadowBlur, Color.Black.copy(alpha = shadow)),
                            )
                        } else {
                            Modifier
                        },
                    ).size(Size.Tile)
                    .clip(Radius.Tile)
                    .background(tileFill(tint))
                    .drawWithContent {
                        drawContent()
                        if (!focused) return@drawWithContent
                        val shift = Focus.TileHighlightShift.toPx()
                        val centre = Offset(size.width / 2, size.height * 0.3f) + lean() * shift
                        drawRect(Brush.radialGradient(Highlight, centre, size.width * 0.75f))
                    }.then(if (lifted) Modifier.border(Size.LiftedOutline, Palette.Accent, Radius.Tile) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                val size = if (smallIcon) Size.TileIcon / 2 else Size.TileIcon
                Icon(icon, null, Modifier.size(size), tint = Color.Unspecified)
            }
            if (lifted) {
                val reach = Size.Chevron + Space.S4
                Chevron(R.drawable.ic_chevron_left, Modifier.align(Alignment.CenterStart).offset(x = -reach))
                Chevron(R.drawable.ic_chevron_right, Modifier.align(Alignment.CenterEnd).offset(x = reach))
            }
        }
        Text(
            title,
            style = Type.Headline,
            color = if (focused || lifted) Palette.TextPrimary else Palette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val Highlight = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)

@Composable
private fun Chevron(
    icon: Int,
    modifier: Modifier,
) {
    Icon(painterResource(icon), null, modifier.size(Size.Chevron), tint = Palette.Accent)
}
