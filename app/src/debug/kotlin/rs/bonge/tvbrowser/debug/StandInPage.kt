package rs.bonge.tvbrowser.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/**
 * A web page drawn by the app, for screen states shown over a page: screenshot tests cannot render a WebView. The light
 * one is the hard case for the material, the dark one for the progress line and the hint.
 */
@Composable
fun StandInPage(dark: Boolean = false) {
    val background = if (dark) Color(0xFF121417) else Color.White
    val ink = if (dark) Color(0xFFE6E6E6) else Color(0xFF1A1A1A)
    val muted = if (dark) Color(0xFF3A3D42) else Color(0xFFE3E5E8)
    val accent = if (dark) Color(0xFFFFB000) else Color(0xFFE4002B)
    Column(Modifier.fillMaxSize().background(background)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(accent)
                .padding(horizontal = 48.dp),
        ) {}
        Row(
            Modifier.padding(horizontal = 96.dp, vertical = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Column(Modifier.width(480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nieuwe kabinetsplannen voor de energierekening", style = Headline.copy(color = ink))
                repeat(6) {
                    Box(
                        Modifier
                            .fillMaxWidth(
                                if (it ==
                                    5
                                ) {
                                    0.6f
                                } else {
                                    1f
                                },
                            ).height(10.dp)
                            .clip(Rounded)
                            .background(muted),
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(Rounded)
                        .background(muted),
                )
                repeat(4) {
                    Box(
                        Modifier
                            .fillMaxWidth(
                                if (it ==
                                    3
                                ) {
                                    0.4f
                                } else {
                                    1f
                                },
                            ).height(10.dp)
                            .clip(Rounded)
                            .background(muted),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { Box(Modifier.size(240.dp, 72.dp).clip(Rounded).background(muted)) }
            }
        }
    }
}

private val Rounded = RoundedCornerShape(4.dp)

private val Headline =
    TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp)
