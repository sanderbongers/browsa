package rs.bonge.browsa.settings

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import rs.bonge.browsa.BuildConfig
import rs.bonge.browsa.R
import rs.bonge.browsa.data.settings.SearchEngine
import android.provider.Settings as AndroidSettings

/** Too short for anyone to have seen and declined a dialog. */
private const val UNSEEN_MS = 1_000L

/**
 * Settings with the stored values. [active] is whether the screen is in front, [clear] removes the chosen browsing
 * data, and [openPage] leaves Settings for a page.
 */
@Composable
fun Settings(
    model: SettingsViewModel,
    active: Boolean,
    clear: suspend (Set<BrowsingData>) -> Unit,
    openPage: (String) -> Unit,
) {
    val stored = model.settings.collectAsStateWithLifecycle().value ?: return
    val works by model.works.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf<SettingsPanel?>(null) }
    var clearing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val roles = context.getSystemService(RoleManager::class.java)
    var defaultBrowser by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val openDefaultApps = {
        try {
            context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            // A TV without this screen: the role is then set over ADB.
        }
    }
    val github = stringResource(R.string.github_address)
    var askedAt by remember { mutableLongStateOf(0) }
    val askRole =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            defaultBrowser = roles.isRoleHeld(RoleManager.ROLE_BROWSER)
            // Once declined for good, the system answers at once without showing its dialog.
            if (!defaultBrowser && SystemClock.elapsedRealtime() - askedAt < UNSEEN_MS) openDefaultApps()
        }
    // The role can also change in the system's settings while the app is away.
    LifecycleResumeEffect(roles) {
        defaultBrowser = roles.isRoleHeld(RoleManager.ROLE_BROWSER)
        onPauseOrDispose {}
    }

    BackHandler(enabled = active && panel != null) {
        if (!clearing) {
            panel =
                when (panel) {
                    is SettingsPanel.Licence -> SettingsPanel.Licences
                    SettingsPanel.Licences -> SettingsPanel.About
                    else -> null
                }
        }
    }
    val engines = SearchEngine.entries.filter { it != SearchEngine.Custom }
    SettingsScreen(
        SettingsState(
            engine = stored.searchEngine.ordinal,
            customTemplate = stored.customTemplate,
            suggestions = stored.searchSuggestions,
            blockAds = stored.blockAds,
            hideCookieBanners = stored.hideCookieBanners,
            blockingAvailable = false,
            defaultBrowser = defaultBrowser,
            version = BuildConfig.VERSION_NAME,
            licences = works.map { it.name to it.licence },
            panel = panel,
        ),
        onEvent = { event ->
            if (!active || clearing) return@SettingsScreen
            when (event) {
                SettingsEvent.ChooseEngine -> {
                    panel = SettingsPanel.Engines
                }

                is SettingsEvent.Engine -> {
                    val engine = engines.getOrNull(event.index)
                    if (engine == null) {
                        panel = SettingsPanel.CustomEngine
                    } else {
                        model.setEngine(engine)
                        panel = null
                    }
                }

                is SettingsEvent.SaveTemplate -> {
                    model.setCustomEngine(event.template)
                    panel = null
                }

                SettingsEvent.Dismiss -> {
                    panel = null
                }

                is SettingsEvent.Toggle -> {
                    model.toggle(event.setting)
                }

                SettingsEvent.DefaultBrowser -> {
                    // An app can ask for the role but not give it up, so turning it off happens in the system's screen.
                    if (defaultBrowser || !roles.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                        openDefaultApps()
                    } else {
                        askedAt = SystemClock.elapsedRealtime()
                        try {
                            askRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                        } catch (_: ActivityNotFoundException) {
                            openDefaultApps()
                        }
                    }
                }

                SettingsEvent.ChooseData -> {
                    panel = SettingsPanel.ClearData()
                }

                is SettingsEvent.ToggleData -> {
                    (panel as? SettingsPanel.ClearData)?.let {
                        panel =
                            when (event.data) {
                                BrowsingData.History -> it.copy(history = !it.history)
                                BrowsingData.Cookies -> it.copy(cookies = !it.cookies)
                                BrowsingData.Cache -> it.copy(cache = !it.cache)
                            }
                    }
                }

                is SettingsEvent.ClearData -> {
                    val chosen = panel as? SettingsPanel.ClearData
                    if (!event.confirmed || chosen == null) {
                        panel = null
                    } else {
                        clearing = true
                        scope.launch {
                            clear(
                                setOfNotNull(
                                    BrowsingData.History.takeIf { chosen.history },
                                    BrowsingData.Cookies.takeIf { chosen.cookies },
                                    BrowsingData.Cache.takeIf { chosen.cache },
                                ),
                            )
                            panel = null
                            clearing = false
                        }
                    }
                }

                SettingsEvent.About -> {
                    panel = SettingsPanel.About
                }

                SettingsEvent.GitHub -> {
                    openPage("https://$github")
                }

                SettingsEvent.Licences -> {
                    panel = SettingsPanel.Licences
                }

                is SettingsEvent.Licence -> {
                    works.getOrNull(event.index)?.let { panel = SettingsPanel.Licence(event.index, it.name, it.text) }
                }
            }
        },
    )
}
