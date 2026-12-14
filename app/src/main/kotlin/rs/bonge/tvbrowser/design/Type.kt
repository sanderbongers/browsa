package rs.bonge.tvbrowser.design

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import rs.bonge.tvbrowser.R

private fun inter(weight: Int) =
    Font(
        R.font.inter,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

/** Inter, a subset of its variable font with weights 400 to 600 (SPEC 6.2). */
val Inter = FontFamily(inter(400), inter(500), inter(600))

private fun style(
    size: TextUnit,
    weight: Int,
    lineHeight: TextUnit,
) = TextStyle(fontFamily = Inter, fontSize = size, fontWeight = FontWeight(weight), lineHeight = lineHeight)

/** The type scale of SPEC 6.3. */
object Type {
    val Display = style(34.sp, 600, 40.sp)
    val Title = style(24.sp, 600, 30.sp)
    val Headline = style(18.sp, 500, 24.sp)
    val Body = style(15.sp, 400, 21.sp)
    val Callout = style(13.sp, 500, 18.sp)
    val Caption = style(12.sp, 400, 16.sp)
}
