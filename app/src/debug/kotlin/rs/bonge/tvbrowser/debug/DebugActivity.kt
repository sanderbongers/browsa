package rs.bonge.tvbrowser.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import rs.bonge.tvbrowser.catalogue.CatalogueScreen
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.SafeArea
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.design.components.ScreenTitle
import rs.bonge.tvbrowser.design.components.TvRow

/**
 * The debug menu: the component catalogue, the test pages, and every screen state with sample data (SPEC 18, tasks 2.3,
 * 2.4 and 2.7).
 */
class DebugActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TvBrowserTheme { DebugMenu() } }
    }
}

private const val CATALOGUE = "Component catalogue"
private const val TEST_PAGES = "Test pages"

@Composable
private fun DebugMenu() {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var last by rememberSaveable { mutableStateOf(CATALOGUE) }
    when (val name = open) {
        null -> {
            Menu(last) { picked ->
                last = picked
                open = picked
            }
        }

        CATALOGUE -> {
            CatalogueScreen()
        }

        TEST_PAGES -> {
            val context = LocalContext.current
            SitePicker(onOpen = { page -> context.startActivity(page.intent(context)) })
        }

        else -> {
            ScreenSamples.first { it.name == name }.content()
        }
    }
    BackHandler(enabled = open != null) { open = null }
}

@Composable
private fun Menu(
    focused: String,
    onOpen: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Palette.Background).padding(SafeArea)) {
        ScreenTitle("Debug menu")
        LazyColumn(Modifier.width(520.dp).align(Alignment.TopCenter).padding(top = Space.S48 + Space.S16)) {
            items(listOf(CATALOGUE, TEST_PAGES) + ScreenSamples.map { it.name }) { name ->
                TvRow(name, { onOpen(name) }, if (name == focused) Modifier.focusRequester(focus) else Modifier)
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
