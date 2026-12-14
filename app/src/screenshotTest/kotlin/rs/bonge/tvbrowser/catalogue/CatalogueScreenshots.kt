package rs.bonge.tvbrowser.catalogue

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import rs.bonge.tvbrowser.design.TvBrowserTheme

// One test per catalogue page, at the TV's 960 by 540 dp. The Live page is left out: it shows live focus.

/** The Chromecast with Google TV: 1920 by 1080 pixels at density 2. */
private const val CHROMECAST = "spec:width=1920px,height=1080px,dpi=320"

@Composable
private fun Page(name: String) {
    TvBrowserTheme { CatalogueStill(CataloguePages.indexOfFirst { it.name == name }) }
}

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Tokens() = Page("Tokens")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Buttons() = Page("Buttons")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Fields() = Page("Fields")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Tiles() = Page("Tiles")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Rows() = Page("Rows")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Settings() = Page("Settings")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Browsing() = Page("Browsing")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Overlay() = Page("Overlay")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Dialogs() = Page("Dialogs")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Errors() = Page("Errors")

@PreviewTest
@Preview(device = CHROMECAST)
@Composable
fun Danger() = Page("Danger")
