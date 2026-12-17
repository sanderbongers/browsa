package rs.bonge.tvbrowser

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import rs.bonge.tvbrowser.address.Address
import rs.bonge.tvbrowser.address.AddressViewModel
import rs.bonge.tvbrowser.browser.BrowserHost
import rs.bonge.tvbrowser.browser.BrowserScreen
import rs.bonge.tvbrowser.browser.Cursor
import rs.bonge.tvbrowser.browser.KeyCounter
import rs.bonge.tvbrowser.browser.SelectKey
import rs.bonge.tvbrowser.browser.isSelect
import rs.bonge.tvbrowser.data.IconStore
import rs.bonge.tvbrowser.data.settings.LastPage
import rs.bonge.tvbrowser.data.settings.SettingsStore
import rs.bonge.tvbrowser.design.TvBrowserTheme
import rs.bonge.tvbrowser.history.HistoryScreen
import rs.bonge.tvbrowser.history.HistoryState
import rs.bonge.tvbrowser.navigation.Navigator
import rs.bonge.tvbrowser.navigation.Screen
import rs.bonge.tvbrowser.settings.SettingsScreen
import rs.bonge.tvbrowser.settings.SettingsState
import rs.bonge.tvbrowser.sites.siteOf
import rs.bonge.tvbrowser.start.Start
import rs.bonge.tvbrowser.start.StartEvent
import rs.bonge.tvbrowser.start.StartViewModel
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsStore

    @Inject lateinit var icons: IconStore

    private val start: StartViewModel by viewModels()
    private val address: AddressViewModel by viewModels()

    private lateinit var navigator: Navigator
    private lateinit var host: BrowserHost
    private lateinit var cursor: Cursor
    private val keyCounter = if (BuildConfig.DEBUG) KeyCounter() else null
    private val selectKey =
        SelectKey(
            onShortPress = { cursor.tap() },
            onLongPress = { navigator.toggleControls() },
        )

    // A debug test page to open, from the intent that started or reached the activity.
    private var debugIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        navigator = Navigator.restore(savedInstanceState)
        host =
            BrowserHost(
                this,
                navigator,
                icons,
                lifecycleScope,
                onRemoteKey = ::handlePageKey,
                onPageLoaded = ::rememberPage,
            )
        cursor = Cursor(host, resources.displayMetrics.density)
        val restored = savedInstanceState?.let(host::restoreState) == true
        if (savedInstanceState == null) debugIntent = intent
        setContent {
            TvBrowserTheme(icons) {
                LaunchedEffect(Unit) {
                    // After the process was killed with a page open whose history could not be saved: the last page.
                    if (Screen.Browsing in navigator.backStack && !restored) {
                        val page = settings.settings.first().lastPage
                        if (page != null) host.open(page.url) else navigator.showStart()
                    }
                }
                LaunchedEffect(debugIntent) { debugIntent?.let(::openDebugPage) }
                val notice by start.notice.collectAsStateWithLifecycle()
                val failures by start.failures.collectAsStateWithLifecycle()
                LaunchedEffect(notice, failures) {
                    if (notice != null) {
                        delay(3_000)
                        start.clearNotice()
                    }
                }
                BrowserScreen(host, navigator, cursor, settings, keyCounter, start)
                NavDisplay(
                    backStack = navigator.backStack,
                    onBack = ::goBack,
                    entryProvider = { screen -> NavEntry(screen) { Content(screen) } },
                )
                navigator.typing?.let { current ->
                    Address(
                        address,
                        current,
                        fromStart = navigator.editingStart,
                        onOpen = { url ->
                            // A second press can arrive before the overlay is gone.
                            if (navigator.typing != null) openPage(url)
                        },
                        onClose = ::goBack,
                    )
                }
            }
        }
    }

    @Composable
    private fun Content(screen: Screen) {
        when (screen) {
            Screen.Start -> {
                val stored by start.state.collectAsStateWithLifecycle()
                // The page still loaded, or the last one when the app has just started.
                val open = host.pageUrl?.let { siteOf(it, host.pageTitle) } ?: stored.continueWith
                val covered = !navigator.inFront(Screen.Start)
                val state = stored.copy(continueWith = open, covered = covered, editing = navigator.editingStart)
                Start(start, state, onEvent = { event ->
                    // While this screen fades out it still has focus, and a second press must not open a page twice.
                    if (!navigator.inFront(Screen.Start)) return@Start
                    when (event) {
                        StartEvent.Search -> {
                            navigator.type()
                        }

                        StartEvent.Continue -> {
                            // The loaded page is shown as it was left, with its history.
                            if (host.pageUrl == null) open?.let { openPage(it.url) } else navigator.showPage()
                        }

                        is StartEvent.Open -> {
                            openPage(event.site.url)
                        }

                        StartEvent.History -> {
                            navigator.show(Screen.History)
                        }

                        StartEvent.Settings -> {
                            navigator.show(Screen.Settings)
                        }

                        else -> {}
                    }
                })
            }

            // The page is drawn under the back stack by BrowserScreen, so it stays loaded while other screens show.
            Screen.Browsing -> {
                Box(Modifier.fillMaxSize())
            }

            // History and settings are wired to their data in tasks 2.14 and 2.18.
            Screen.History -> {
                HistoryScreen(HistoryState(), onEvent = {})
            }

            Screen.Settings -> {
                SettingsScreen(SettingsState(version = BuildConfig.VERSION_NAME), onEvent = {})
            }
        }
    }

    private fun openPage(url: String) {
        cursor.reset()
        if (navigator.showingPage) host.openFromPage(url) else host.open(url)
        navigator.showPage()
    }

    private fun goBack() = navigator.back(host::back)

    private fun openDebugPage(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val url = intent.getStringExtra(EXTRA_DEBUG_URL)
        val html = intent.getStringExtra(EXTRA_DEBUG_HTML)
        if (url == null && html == null) return
        keyCounter?.reset()
        cursor.reset()
        if (url != null) host.open(url) else host.openHtml(html!!)
        navigator.showPage()
        debugIntent = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        debugIntent = intent
    }

    private fun rememberPage(
        url: String,
        title: String,
    ) {
        lifecycleScope.launch { settings.setLastPage(LastPage(url, title)) }
    }

    override fun onStart() {
        super.onStart()
        host.resume()
    }

    override fun onStop() {
        host.pause()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        navigator.save(outState)
        host.saveState(outState)
    }

    // The restriction Lint reports is on androidx's own override, not on the platform method this overrides.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handlePageKey(event)) return true
        if (navigator.showingPage) keyCounter?.count(event)
        return super.dispatchKeyEvent(event)
    }

    // On a page the D-pad moves the cursor, and Select taps only after a press is told from a long press (SPEC 4.2).
    // With the controls open, only holding Select is taken, which closes them.
    // Keys arrive here before the keyboard app while it is hidden (PageWebView). While it shows, the page gets them.
    private fun handlePageKey(event: KeyEvent): Boolean {
        if (navigator.controls && event.isSelect()) return selectKey.handle(event, onPage = false)
        if (!host.acceptsPageKeys) return false
        if (host.webView.keyboardShowing) {
            selectKey.reset()
            return false
        }
        val handled = if (event.isSelect()) selectKey.handle(event, onPage = true) else cursor.handle(event)
        if (handled) keyCounter?.count(event)
        return handled
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            cursor.release()
            selectKey.reset()
        }
    }

    override fun onDestroy() {
        host.destroy()
        super.onDestroy()
    }

    companion object {
        /** Debug builds only: a test page's address or markup, from the debug menu. */
        const val EXTRA_DEBUG_URL = "rs.bonge.tvbrowser.DEBUG_URL"
        const val EXTRA_DEBUG_HTML = "rs.bonge.tvbrowser.DEBUG_HTML"
    }
}
