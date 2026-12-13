package rs.bonge.tvbrowser

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import rs.bonge.tvbrowser.browser.BrowserHost
import rs.bonge.tvbrowser.browser.BrowserScreen
import rs.bonge.tvbrowser.browser.SelectKey
import rs.bonge.tvbrowser.browser.isSelect
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.start.SitePicker

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var host: BrowserHost
    private val selectKey =
        SelectKey(
            onShortPress = { down, up -> host.sendToPage(down, up) },
            onLongPress = { host.markLongPress() },
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        host = BrowserHost(this)
        setContent {
            TvBrowserTheme {
                BackHandler(enabled = host.showingPage) { host.back() }
                BrowserScreen(host)
                if (!host.showingPage) SitePicker(onOpen = { page -> page.openIn(host) })
            }
        }
    }

    // The page sees Select only after this decides between a press and a long press (SPEC 4.2). The restriction Lint
    // reports is on androidx's own override, not on the platform method this overrides.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        if (host.acceptsPageKeys && event.isSelect()) selectKey.handle(event) else super.dispatchKeyEvent(event)

    override fun onDestroy() {
        host.destroy()
        super.onDestroy()
    }
}
