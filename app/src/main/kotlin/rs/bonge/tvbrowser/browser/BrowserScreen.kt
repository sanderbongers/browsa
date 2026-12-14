package rs.bonge.tvbrowser.browser

import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import rs.bonge.tvbrowser.R

/** The browsing view of SPEC 5.2: the page with its progress line, and the crash state over it. No [cursor] hides it. */
@Composable
fun BrowserScreen(
    host: BrowserHost,
    cursor: Cursor?,
    keyCounter: KeyCounter?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        val pageFocused = host.acceptsPageKeys
        key(host.webView) {
            AndroidView(
                factory = { host.webView },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    // An invisible WebView cannot hold focus, so whatever is drawn over it can take it.
                    view.visibility = if (pageFocused) View.VISIBLE else View.INVISIBLE
                    if (pageFocused) view.requestFocus()
                },
            )
        }
        if (pageFocused && cursor != null) CursorPointer(cursor)
        ProgressLine(host.progress, Modifier.align(Alignment.TopStart))
        if (host.showingPage && host.crashedUrl != null) CrashMessage(onRetry = host::retry)
        LongPressMarker(host.longPresses, Modifier.align(Alignment.TopStart))
        if (keyCounter != null && host.showingPage) KeyCount(keyCounter, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun ProgressLine(
    progress: Int,
    modifier: Modifier = Modifier,
) {
    val fraction by animateFloatAsState(progress / 100f, label = "progress")
    val alpha by animateFloatAsState(if (progress < 100) 1f else 0f, label = "progressAlpha")
    Box(
        modifier
            .fillMaxWidth(fraction)
            .height(2.dp)
            .graphicsLayer { this.alpha = alpha }
            .background(colorResource(R.color.accent)),
    )
}

/** Stands in for the Page crashed state of task 2.16. */
@Composable
private fun CrashMessage(onRetry: () -> Unit) {
    val retry = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxSize()
            .background(colorResource(R.color.background)),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.page_crashed), style = MaterialTheme.typography.titleLarge)
        Button(onClick = onRetry, modifier = Modifier.focusRequester(retry)) {
            Text(stringResource(R.string.retry))
        }
    }
    LaunchedEffect(Unit) { retry.requestFocus() }
}

/** Stands in for the browsing controls of task 2.11. */
@Composable
private fun LongPressMarker(
    longPresses: Int,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(longPresses) {
        if (longPresses == 0) return@LaunchedEffect
        visible = true
        delay(1500)
        visible = false
    }
    if (visible) {
        Text(
            stringResource(R.string.long_press_marker),
            modifier
                .padding(horizontal = 48.dp, vertical = 27.dp)
                .background(colorResource(R.color.surface))
                .padding(8.dp),
        )
    }
}
