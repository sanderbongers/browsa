package rs.bonge.browsa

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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rs.bonge.browsa.address.Address
import rs.bonge.browsa.address.AddressViewModel
import rs.bonge.browsa.browser.BrowserHost
import rs.bonge.browsa.browser.BrowserScreen
import rs.bonge.browsa.browser.Cursor
import rs.bonge.browsa.browser.SelectKey
import rs.bonge.browsa.browser.isSelect
import rs.bonge.browsa.data.IconStore
import rs.bonge.browsa.data.bookmarks.BookmarkDao
import rs.bonge.browsa.data.settings.LastPage
import rs.bonge.browsa.data.settings.SettingsStore
import rs.bonge.browsa.design.BrowsaTheme
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.components.Notice
import rs.bonge.browsa.history.History
import rs.bonge.browsa.history.HistoryViewModel
import rs.bonge.browsa.navigation.Navigator
import rs.bonge.browsa.navigation.Screen
import rs.bonge.browsa.settings.BrowsingData
import rs.bonge.browsa.settings.Settings
import rs.bonge.browsa.settings.SettingsViewModel
import rs.bonge.browsa.sites.domainOf
import rs.bonge.browsa.sites.siteOf
import rs.bonge.browsa.start.Start
import rs.bonge.browsa.start.StartEvent
import rs.bonge.browsa.start.StartViewModel
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsStore

    @Inject lateinit var icons: IconStore

    @Inject lateinit var bookmarks: BookmarkDao

    private val start: StartViewModel by viewModels()
    private val address: AddressViewModel by viewModels()
    private val history: HistoryViewModel by viewModels()
    private val settingsModel: SettingsViewModel by viewModels()

    private lateinit var navigator: Navigator
    private lateinit var host: BrowserHost
    private lateinit var cursor: Cursor
    private val selectKey =
        SelectKey(
            onShortPress = { cursor.tap() },
            onLongPress = { navigator.toggleControls() },
        )

    // The intent that started or reached the activity, until its page is opened: a link from another app, or a debug
    // test page.
    private var incoming by mutableStateOf<Intent?>(null)

    // Whether the page was opened by another app, which Back from its first page returns to.
    private var fromOtherApp = false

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
                history = history,
            )
        cursor = Cursor(host, resources.displayMetrics.density, onPastTop = { navigator.toggleControls() })
        val restored = savedInstanceState?.let(host::restoreState) == true
        if (savedInstanceState == null) incoming = intent
        setContent {
            BrowsaTheme(icons) {
                LaunchedEffect(Unit) {
                    // After the process was killed with a page open whose history could not be saved: the last page.
                    if (Screen.Browsing in navigator.backStack && !restored) {
                        val page = settings.settings.first().lastPage
                        if (page != null) host.open(page.url, restoringSession = true) else navigator.showStart()
                    }
                }
                LaunchedEffect(incoming) { incoming?.let(::openIncoming) }
                val notice by start.notice.collectAsStateWithLifecycle()
                val failures by start.failures.collectAsStateWithLifecycle()
                LaunchedEffect(notice, failures) {
                    if (notice != null) {
                        delay(3_000)
                        start.clearNotice()
                    }
                }
                BrowserScreen(host, navigator, cursor, settings, start, onBack = ::goBack)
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
                val error by history.error.collectAsStateWithLifecycle()
                error?.let { message ->
                    Box(Modifier.fillMaxSize()) {
                        Notice(getString(message), Modifier.align(Alignment.BottomCenter).padding(SafeArea))
                    }
                    LaunchedEffect(message) {
                        delay(3_000)
                        history.error.compareAndSet(message, null)
                    }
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

                        StartEvent.ClosePage -> {
                            fromOtherApp = false
                            host.closePage()
                            lifecycleScope.launch { settings.clearLastPage() }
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

            Screen.History -> {
                History(history, navigator.inFront(Screen.History), ::forgetIconsButOpenPage) { url ->
                    if (navigator.inFront(Screen.History)) openPage(url)
                }
            }

            Screen.Settings -> {
                Settings(settingsModel, navigator.inFront(Screen.Settings), ::clearData, ::openPage)
            }
        }
    }

    private fun openPage(url: String) {
        fromOtherApp = false
        cursor.reset()
        if (navigator.showingPage) {
            host.openFromPage(url)
        } else if (!host.open(url)) {
            // Another app took the address.
            navigator.back { false }
            return
        }
        navigator.showPage()
    }

    private suspend fun clearData(chosen: Set<BrowsingData>) =
        // Finished even when the settings screen goes away meanwhile, so nothing chosen is left behind.
        withContext(NonCancellable) {
            if (BrowsingData.History in chosen) {
                // The page to continue with is part of where the person has been.
                host.closePage()
                navigator.dropPage()
                history.clearAll { forgetIcons() }
                settings.clearLastPage()
            }
            if (BrowsingData.Cookies in chosen) host.clearSiteData()
            if (BrowsingData.Cache in chosen) host.clearCache()
        }

    private suspend fun forgetIconsButOpenPage() =
        forgetIcons(
            listOfNotNull(
                host.pageUrl,
                host.openingUrl,
                host.crashedUrl,
                settings.settings
                    .first()
                    .lastPage
                    ?.url,
            ),
        )

    /** Deletes the icons that show where the person has been: all but those of bookmarks and of [shown] pages. */
    private suspend fun forgetIcons(shown: List<String> = emptyList()) {
        val kept = bookmarks.ordered().map { it.url } + shown
        icons.keepOnly(kept.map(::domainOf).toSet())
    }

    private fun goBack() {
        when (host.dismiss()) {
            BrowserHost.Dismissed.Closed -> {}

            BrowserHost.Dismissed.LeavePage -> {
                host.leave()
                navigator.showStart()
                returnToOtherApp()
            }

            BrowserHost.Dismissed.Nothing -> {
                val onPage = navigator.showingPage
                navigator.back(host::back)
                if (onPage && !navigator.showingPage) returnToOtherApp()
            }
        }
    }

    private fun returnToOtherApp() {
        if (!fromOtherApp) return
        fromOtherApp = false
        moveTaskToBack(true)
    }

    private fun openIncoming(intent: Intent) {
        incoming = null
        val link = intent.dataString?.takeIf { intent.action == Intent.ACTION_VIEW }
        // Any app can send this, so only what the manifest announces is opened.
        if (link != null && (link.startsWith("https://") || link.startsWith("http://"))) {
            cursor.reset()
            host.open(link)
            navigator.showPage()
            fromOtherApp = true
        } else {
            // Opened again from the launcher, so Back no longer belongs to the app that sent a link.
            if (intent.action == Intent.ACTION_MAIN) fromOtherApp = false
            openDebugPage(intent)
        }
    }

    private fun openDebugPage(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val url = intent.getStringExtra(EXTRA_DEBUG_URL)
        val html = intent.getStringExtra(EXTRA_DEBUG_HTML)
        if (url == null && html == null) return
        fromOtherApp = false
        cursor.reset()
        if (url != null) host.open(url) else host.openHtml(html!!)
        navigator.showPage()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = intent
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
        host.saveState(outState)
        navigator.save(outState)
        // Save the model's pending visit after the host has settled outstanding WebView callbacks.
        super.onSaveInstanceState(outState)
    }

    // The restriction Lint reports is on androidx's own override, not on the platform method this overrides.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handlePageKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    // On a page the D-pad moves the cursor, and Select taps only after a press is told from a long press (SPEC 4.2).
    // With the controls open, only holding Select is taken, which closes them, as Down does in the bar itself.
    // Keys arrive here before the keyboard app while it is hidden (PageWebView). While it shows, the page gets them.
    private fun handlePageKey(event: KeyEvent): Boolean {
        // A page shown full screen gets no D-pad keys of its own. Select plays or pauses its video.
        if (host.fullScreen != null) {
            if (event.isSelect() && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) host.toggleVideo()
            return event.isSelect() || event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        }
        if (navigator.controls && event.isSelect()) return selectKey.handle(event, onPage = false)
        if (!host.acceptsPageKeys) return false
        if (host.webView.keyboardShowing) {
            selectKey.reset()
            return false
        }
        return if (event.isSelect()) selectKey.handle(event, onPage = true) else cursor.handle(event)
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
        const val EXTRA_DEBUG_URL = "rs.bonge.browsa.DEBUG_URL"
        const val EXTRA_DEBUG_HTML = "rs.bonge.browsa.DEBUG_HTML"
    }
}
