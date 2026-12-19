package rs.bonge.tvbrowser.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rs.bonge.tvbrowser.data.settings.SearchEngine
import rs.bonge.tvbrowser.data.settings.Settings
import rs.bonge.tvbrowser.data.settings.SettingsStore
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val store: SettingsStore,
        @ApplicationContext context: Context,
    ) : ViewModel() {
        /** Null until the stored settings are read. */
        val settings = store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as Settings?)

        val works =
            flow { emit(readBundledWorks(context)) }
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

        fun setEngine(engine: SearchEngine) = change { setSearchEngine(engine) }

        /** Saves the custom engine's address and chooses it. */
        fun setCustomEngine(template: String) =
            change {
                setCustomTemplate(template)
                setSearchEngine(SearchEngine.Custom)
            }

        fun toggle(setting: Toggleable) {
            val current = settings.value ?: return
            change {
                when (setting) {
                    Toggleable.Suggestions -> setSearchSuggestions(!current.searchSuggestions)
                    Toggleable.BlockAds -> setBlockAds(!current.blockAds)
                    Toggleable.HideCookieBanners -> setHideCookieBanners(!current.hideCookieBanners)
                }
            }
        }

        private fun change(write: suspend SettingsStore.() -> Unit) {
            viewModelScope.launch { store.write() }
        }
    }
