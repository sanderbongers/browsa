package rs.bonge.tvbrowser.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDao
import rs.bonge.tvbrowser.data.settings.SettingsStore
import rs.bonge.tvbrowser.sites.siteOf
import javax.inject.Inject

/** The stored side of the start screen: the bookmarks in their order, and the last page for Continue (SPEC 5.1). */
@HiltViewModel
class StartViewModel
    @Inject
    constructor(
        bookmarks: BookmarkDao,
        settings: SettingsStore,
    ) : ViewModel() {
        val state: StateFlow<StartState> =
            combine(bookmarks.observe(), settings.settings) { stored, saved ->
                StartState(
                    continueWith = saved.lastPage?.let { siteOf(it.url, it.title) },
                    bookmarks = stored.map { siteOf(it.url, it.title) },
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartState(loading = true))
    }
