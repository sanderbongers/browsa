package rs.bonge.tvbrowser.sites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rs.bonge.tvbrowser.data.IconStore
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Type

val LocalIcons = staticCompositionLocalOf<IconStore?> { null }

data class Artwork(
    val painter: Painter,
    val tint: Color,
    val small: Boolean = false,
)

@Composable
fun Site.artwork(): Artwork =
    key(domain) {
        val store = LocalIcons.current
        val icon =
            if (store != null) {
                val flow = remember(store, domain) { store.observe(domain) }
                val value by flow.collectAsStateWithLifecycle(null)
                value
            } else {
                null
            }
        if (icon == null) {
            Artwork(letter(domain, tint), tint)
        } else {
            remember(icon, tint) {
                Artwork(BitmapPainter(icon.bitmap.asImageBitmap()), icon.color?.let { Color(it) } ?: tint, icon.small)
            }
        }
    }

@Composable
private fun letter(
    domain: String,
    tint: Color,
): Painter {
    val measurer = rememberTextMeasurer()
    val initial = domain.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    return remember(measurer, initial, tint) {
        object : Painter() {
            override val intrinsicSize = Size.Unspecified

            override fun DrawScope.onDraw() {
                drawRoundRect(tint, cornerRadius = CornerRadius(size.minDimension * 0.22f))
                val ink = if (tint.luminance() > 0.18f) Palette.OnFocusFill else Palette.TextPrimary
                val style =
                    Type.Display.copy(
                        color = ink,
                        fontSize = (size.height * 0.62f).toSp(),
                        lineHeight = size.height.toSp(),
                    )
                val text = measurer.measure(initial, style)
                drawText(
                    text,
                    topLeft =
                        Offset(
                            (size.width - text.size.width) / 2f,
                            (size.height - text.size.height) / 2f,
                        ),
                )
            }
        }
    }
}
