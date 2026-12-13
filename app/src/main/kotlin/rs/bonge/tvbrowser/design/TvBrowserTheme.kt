package rs.bonge.tvbrowser.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.colorResource
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import rs.bonge.tvbrowser.R

/** The app's theme until task 2.2 puts the design system's tokens in it. */
@Composable
fun TvBrowserTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        // Text outside a tv-material Surface would otherwise default to black on the dark background.
        CompositionLocalProvider(LocalContentColor provides colorResource(R.color.text_primary), content = content)
    }
}
