package rs.bonge.tvbrowser.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.browser.Navigation

/** Stands in for the start screen during stage 1, until task 2.8 builds it. Without [navigation], no model switch. */
@Composable
fun SitePicker(
    onOpen: (TestPage) -> Unit,
    navigation: Navigation?,
    onSwitchNavigation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    Column(
        modifier
            .fillMaxSize()
            .background(colorResource(R.color.background))
            .padding(horizontal = 48.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        testPages.forEachIndexed { index, page ->
            Button(
                onClick = { onOpen(page) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
            ) {
                Text(page.title)
            }
        }
        if (navigation != null) {
            Button(onClick = onSwitchNavigation) {
                Text("Navigation: ${navigation.name.lowercase()}")
            }
        }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}
