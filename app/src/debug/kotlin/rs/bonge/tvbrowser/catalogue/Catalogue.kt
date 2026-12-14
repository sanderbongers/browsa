package rs.bonge.tvbrowser.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.SafeArea
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type
import rs.bonge.tvbrowser.design.components.DpadDirection
import rs.bonge.tvbrowser.design.components.LocalDpadDirection
import rs.bonge.tvbrowser.design.components.TvButton
import rs.bonge.tvbrowser.design.components.trackDirection

/** A page of the catalogue: its tab label and its content. */
class CataloguePage(
    val name: String,
    val content: @Composable () -> Unit,
)

val CataloguePages =
    listOf(
        CataloguePage("Tokens") { TokensPage() },
        CataloguePage("Buttons") { ButtonsPage() },
        CataloguePage("Fields") { FieldsPage() },
        CataloguePage("Tiles") { TilesPage() },
        CataloguePage("Rows") { RowsPage() },
        CataloguePage("Settings") { SettingsPage() },
        CataloguePage("Browsing") { BrowsingPage() },
        CataloguePage("Overlay") { OverlayPage() },
        CataloguePage("Dialogs") { DialogsPage() },
        CataloguePage("Errors") { ErrorsPage() },
        CataloguePage("Danger") { DangerPage() },
        CataloguePage("Live") { LivePage() },
    )

/** The catalogue on the TV: focusing a tab shows its page. */
@Composable
fun CatalogueScreen() {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val direction = remember { DpadDirection() }
    val lean = remember(direction) { derivedStateOf { direction.last } }
    CompositionLocalProvider(LocalDpadDirection provides lean) {
        CatalogueLayout(
            page,
            Modifier.trackDirection(direction),
            header = {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Space.S8),
                ) {
                    CataloguePages.forEachIndexed { index, it ->
                        TvButton(
                            it.name,
                            onClick = {},
                            Modifier.onFocusChanged { state ->
                                if (state.isFocused) {
                                    page =
                                        index
                                }
                            },
                        )
                    }
                }
            },
        )
    }
}

/** One page under a plain heading, as the screenshot tests draw it. */
@Composable
fun CatalogueStill(page: Int) {
    CatalogueLayout(
        page,
        header = { Text(CataloguePages[page].name, style = Type.Title, color = Palette.TextSecondary) },
    )
}

@Composable
private fun CatalogueLayout(
    page: Int,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Palette.Background)
            .padding(SafeArea),
        verticalArrangement = Arrangement.spacedBy(Space.S24),
    ) {
        Box(Modifier.height(Size.ButtonHeight), contentAlignment = Alignment.CenterStart) { header() }
        Box(Modifier.fillMaxSize()) { CataloguePages[page].content() }
    }
}
