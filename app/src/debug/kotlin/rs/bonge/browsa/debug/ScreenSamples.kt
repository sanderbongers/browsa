package rs.bonge.browsa.debug

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import rs.bonge.browsa.R
import rs.bonge.browsa.address.AddressScreen
import rs.bonge.browsa.address.AddressState
import rs.bonge.browsa.address.Suggestion
import rs.bonge.browsa.browser.BrowsingChrome
import rs.bonge.browsa.browser.BrowsingState
import rs.bonge.browsa.browser.PageDialog
import rs.bonge.browsa.browser.PageError
import rs.bonge.browsa.browser.PageInfo
import rs.bonge.browsa.history.HistoryDay
import rs.bonge.browsa.history.HistoryScreen
import rs.bonge.browsa.history.HistoryState
import rs.bonge.browsa.history.Visit
import rs.bonge.browsa.settings.SettingsPanel
import rs.bonge.browsa.settings.SettingsScreen
import rs.bonge.browsa.settings.SettingsState
import rs.bonge.browsa.sites.Site
import rs.bonge.browsa.start.StartScreen
import rs.bonge.browsa.start.StartState

/** A screen in one state, with sample data, for the debug menu and the screenshot tests. */
class ScreenSample(
    val name: String,
    val content: @Composable () -> Unit,
)

private val Nos = Site("NOS Nieuws", "nos.nl", "https://nos.nl/", tint = Color(0xFFE5484D))
private val Bnr =
    Site("Zakendoen | BNR Nieuwsradio", "bnr.nl", "https://www.bnr.nl/podcast/zakendoen", tint = Color(0xFFF2C200))
private val YouTube = Site("YouTube", "youtube.com", "https://www.youtube.com/", tint = Color(0xFFFF2D2D))
private val Dumpert = Site("Dumpert", "dumpert.nl", "https://www.dumpert.nl/", tint = Color(0xFF30A46C))
private val Weather = Site("Buienradar", "buienradar.nl", "https://www.buienradar.nl/", tint = Color(0xFF3E8BFF))
private val Wiki = Site("Wikipedia", "nl.wikipedia.org", "https://nl.wikipedia.org/", tint = Color(0xFFB0B4BA))
private val Long =
    Site(
        "Het complete overzicht van alle wedstrijden, uitslagen en standen van dit seizoen",
        "voetbal.example.nl",
        "https://voetbal.example.nl/",
        tint = Color(0xFF8E4EC6),
    )

private val Bookmarks = listOf(Nos, YouTube, Dumpert, Weather, Wiki, Long)

private val Page = PageInfo(Bnr, canGoBack = true)

private val Licences =
    listOf(
        "Inter" to "OFL 1.1",
        "Material Symbols" to "Apache 2.0",
        "AndroidX" to "Apache 2.0",
        "Hilt" to "Apache 2.0",
        "Kotlin" to "Apache 2.0",
    )

private val Settings = SettingsState(version = "0.1.0", licences = Licences)

private val History =
    HistoryState(
        listOf(
            HistoryDay("Today", visits(1, Bnr, Nos, Long)),
            HistoryDay("Yesterday", visits(4, YouTube, Weather, YouTube)),
            HistoryDay("Friday 12 December", visits(7, Dumpert, Wiki)),
        ),
    )

private fun visits(
    first: Long,
    vararg sites: Site,
) = sites.mapIndexed { index, site -> Visit(first + index, site) }

@Composable
private fun OverPage(
    state: BrowsingState,
    dark: Boolean = false,
) {
    Box {
        StandInPage(dark)
        BrowsingChrome(state, onEvent = {})
    }
}

val ScreenSamples =
    listOf(
        ScreenSample("Start") { StartScreen(StartState(continueWith = Bnr, bookmarks = Bookmarks), {}) },
        ScreenSample("Start, first run") { StartScreen(StartState(), {}) },
        ScreenSample("Start, no voice input") {
            StartScreen(StartState(Bnr, Bookmarks, voiceAvailable = false), {})
        },
        ScreenSample("Start, bookmark actions") { StartScreen(StartState(Bnr, Bookmarks, actionsFor = 3), {}) },
        ScreenSample("Start, Continue actions") {
            StartScreen(StartState(Bnr, Bookmarks, continueActions = true), {})
        },
        ScreenSample("Start, moving a bookmark") { StartScreen(StartState(Bnr, Bookmarks, moving = 2), {}) },
        ScreenSample("Start, renaming a bookmark") { StartScreen(StartState(Bnr, Bookmarks, renaming = 0), {}) },
        ScreenSample("Page") { OverPage(BrowsingState(Page)) },
        ScreenSample("Page, loading") { OverPage(BrowsingState(Page, progress = 0.45f)) },
        ScreenSample("Page, address hint") { OverPage(BrowsingState(Page, showHint = true)) },
        ScreenSample("Page, address hint, not secure, dark page") {
            OverPage(BrowsingState(Page.copy(secure = false), showHint = true), dark = true)
        },
        ScreenSample("Controls") { OverPage(BrowsingState(Page.copy(bookmarked = true), showControls = true)) },
        ScreenSample("Controls, loading, dark page") {
            OverPage(BrowsingState(Page.copy(loading = true), progress = 0.7f, showControls = true), dark = true)
        },
        ScreenSample("Controls, text size") {
            OverPage(BrowsingState(Page, showControls = true, textSize = 125, choosingTextSize = true))
        },
        ScreenSample("Notice, download") {
            OverPage(BrowsingState(Page, notice = stringResource(R.string.downloads_unsupported)))
        },
        ScreenSample("Address") {
            Box {
                StandInPage()
                AddressScreen(rememberTextFieldState(Bnr.url), AddressState(), {})
            }
        },
        ScreenSample("Address, typing") {
            Box {
                StandInPage()
                AddressScreen(
                    rememberTextFieldState("bn"),
                    AddressState(
                        listOf(
                            Suggestion.Page(Bnr),
                            Suggestion.Page(Site("BNR Nieuws", "bnr.nl", "https://www.bnr.nl/nieuws")),
                            Suggestion.Search("bnr"),
                            Suggestion.Search("bnr zakendoen"),
                            Suggestion.Search("bnr podcast"),
                            Suggestion.Search("bnr live"),
                            Suggestion.Search("bnr nieuwsradio frequentie"),
                            Suggestion.Page(Long),
                        ),
                    ),
                    {},
                )
            }
        },
        ScreenSample("Address, no voice input") {
            Box {
                StandInPage()
                AddressScreen(rememberTextFieldState(), AddressState(voiceAvailable = false), {})
            }
        },
        ScreenSample("Voice input") {
            Box {
                StandInPage()
                AddressScreen(rememberTextFieldState(), AddressState(listening = "weer in Amster"), {})
            }
        },
        ScreenSample("History") { HistoryScreen(History, {}) },
        ScreenSample("History, remove") { HistoryScreen(History.copy(removing = 2), {}) },
        ScreenSample("History, clear") { HistoryScreen(History.copy(confirmClear = true), {}) },
        ScreenSample("History, empty") { HistoryScreen(HistoryState(), {}) },
        ScreenSample("Settings") { SettingsScreen(Settings, {}) },
        ScreenSample("Settings, other choices") {
            SettingsScreen(
                Settings.copy(engine = 3, suggestions = true, blockAds = false, defaultBrowser = true),
                {},
            )
        },
        ScreenSample("Settings, search engine") { SettingsScreen(Settings.copy(panel = SettingsPanel.Engines), {}) },
        ScreenSample("Settings, custom search engine") {
            SettingsScreen(
                Settings.copy(
                    customTemplate = "https://www.startpage.com/do/search?q=%s",
                    panel = SettingsPanel.CustomEngine,
                ),
                {},
            )
        },
        ScreenSample("Settings, clear browsing data") {
            SettingsScreen(Settings.copy(panel = SettingsPanel.ClearData()), {})
        },
        ScreenSample("About") { SettingsScreen(Settings.copy(panel = SettingsPanel.About), {}) },
        ScreenSample("About, licences") { SettingsScreen(Settings.copy(panel = SettingsPanel.Licences), {}) },
    ) +
        PageError.entries.map { error ->
            ScreenSample("Error, ${error.name}") { OverPage(BrowsingState(Page, error = error)) }
        } +
        listOf(
            ScreenSample("Dialog, alert") {
                OverPage(BrowsingState(Page, dialog = PageDialog.Alert("bnr.nl", "Je sessie is verlopen.")))
            },
            ScreenSample("Dialog, confirm") {
                OverPage(BrowsingState(Page, dialog = PageDialog.Confirm("bnr.nl", "Wil je deze pagina verlaten?")))
            },
            ScreenSample("Dialog, prompt") {
                OverPage(BrowsingState(Page, dialog = PageDialog.Prompt("example.com", "What is your name?", "Sander")))
            },
            ScreenSample("Dialog, sign-in") {
                OverPage(BrowsingState(Page, dialog = PageDialog.SignIn("router.local")))
            },
        )
