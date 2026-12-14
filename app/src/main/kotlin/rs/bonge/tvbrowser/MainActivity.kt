package rs.bonge.tvbrowser

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import rs.bonge.tvbrowser.browser.BrowserHost
import rs.bonge.tvbrowser.browser.BrowserScreen
import rs.bonge.tvbrowser.browser.Cursor
import rs.bonge.tvbrowser.browser.FocusMover
import rs.bonge.tvbrowser.browser.KeyCounter
import rs.bonge.tvbrowser.browser.Navigation
import rs.bonge.tvbrowser.browser.SelectKey
import rs.bonge.tvbrowser.browser.isSelect
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.start.SitePicker

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var host: BrowserHost
    private lateinit var cursor: Cursor
    private lateinit var focusMover: FocusMover
    private var navigation by mutableStateOf(Navigation.Cursor)
    private val keyCounter = if (BuildConfig.DEBUG) KeyCounter() else null
    private val selectKey =
        SelectKey(
            onShortPress = { if (navigation == Navigation.Cursor) cursor.tap() else focusMover.activate() },
            onLongPress = { host.markLongPress() },
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        host = BrowserHost(this, onRemoteKey = ::handlePageKey)
        cursor = Cursor(host, resources.displayMetrics.density)
        focusMover = FocusMover(host)
        setContent {
            TvBrowserTheme {
                BackHandler(enabled = host.showingPage) { host.back() }
                BrowserScreen(host, cursor.takeIf { navigation == Navigation.Cursor }, keyCounter)
                if (!host.showingPage) {
                    SitePicker(
                        onOpen = { page ->
                            keyCounter?.reset()
                            cursor.reset()
                            focusMover.release()
                            page.openIn(host)
                        },
                        navigation = navigation.takeIf { BuildConfig.DEBUG },
                        onSwitchNavigation = {
                            navigation = Navigation.entries[(navigation.ordinal + 1) % Navigation.entries.size]
                        },
                    )
                }
            }
        }
    }

    // The restriction Lint reports is on androidx's own override, not on the platform method this overrides.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handlePageKey(event)) return true
        if (host.showingPage) keyCounter?.count(event)
        return super.dispatchKeyEvent(event)
    }

    // On a page the D-pad moves the cursor or the focus, and Select acts only once a press is told from a long press.
    // Keys arrive here before the keyboard app while it is hidden (PageWebView). While it shows, the page gets them.
    private fun handlePageKey(event: KeyEvent): Boolean {
        if (!host.acceptsPageKeys) return false
        if (host.webView.keyboardShowing) {
            selectKey.reset()
            return false
        }
        val handled =
            when {
                event.isSelect() -> selectKey.handle(event)
                navigation == Navigation.Cursor -> cursor.handle(event)
                else -> focusMover.handle(event)
            }
        if (handled) keyCounter?.count(event)
        return handled
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            cursor.release()
            focusMover.release()
            selectKey.reset()
        }
    }

    override fun onDestroy() {
        host.destroy()
        super.onDestroy()
    }
}
