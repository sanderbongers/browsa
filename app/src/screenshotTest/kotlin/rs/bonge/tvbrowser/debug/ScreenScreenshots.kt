package rs.bonge.tvbrowser.debug

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.android.tools.screenshot.PreviewTest
import rs.bonge.tvbrowser.design.TvBrowserTheme

/** Every screen state of the debug menu, by name. The image for a state is numbered by its place in the list. */
class ScreenSampleNames : PreviewParameterProvider<String> {
    override val values = ScreenSamples.map { it.name }.asSequence()
}

@PreviewTest
@Preview(device = "spec:width=1920px,height=1080px,dpi=320")
@Composable
fun Screen(
    @PreviewParameter(ScreenSampleNames::class) name: String,
) {
    TvBrowserTheme { ScreenSamples.first { it.name == name }.content() }
}
