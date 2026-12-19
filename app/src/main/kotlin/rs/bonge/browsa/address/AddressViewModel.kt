package rs.bonge.browsa.address

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import rs.bonge.browsa.data.bookmarks.BookmarkDao
import rs.bonge.browsa.data.history.HistoryDao
import rs.bonge.browsa.data.history.matchesTyped
import rs.bonge.browsa.data.settings.Settings
import rs.bonge.browsa.data.settings.SettingsStore
import rs.bonge.browsa.data.settings.searchUrl
import rs.bonge.browsa.data.settings.suggestUrl
import rs.bonge.browsa.sites.siteOf
import java.io.IOException
import javax.inject.Inject

/** The suggestions for what is typed in the address overlay, and the address each choice opens (SPEC 5.4, 7.8). */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class AddressViewModel
    @Inject
    constructor(
        private val bookmarks: BookmarkDao,
        private val history: HistoryDao,
        private val settings: SettingsStore,
        private val engine: SuggestionSource,
    ) : ViewModel() {
        private val typed = MutableStateFlow("")

        private val pages: Flow<Found<Suggestion.Page>> = typed.mapLatest { Found(it, pagesFor(it)) }

        private val searches: Flow<Found<Suggestion.Search>> =
            combine(typed, settings.settings.map { it.copy(lastPage = null) }.distinctUntilChanged(), ::Pair)
                .mapLatest { (text, saved) -> Found(text, searchesFor(text, saved)) }
                .onStart { emit(Found("", emptyList())) }

        val state: StateFlow<AddressState> =
            combine(pages, searches) { pages, searches ->
                // The engine answers later, so until then its last answer stays as far as it fits what is typed now.
                val fitting =
                    searches.items.filter {
                        searches.typed == pages.typed ||
                            (pages.typed.isNotBlank() && it.query.startsWith(pages.typed.trim(), ignoreCase = true))
                    }
                AddressState((pages.items + fitting).take(MAX_SUGGESTIONS), voiceAvailable = VOICE_INPUT)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddressState(voiceAvailable = VOICE_INPUT))

        fun type(text: String) {
            typed.value = text
        }

        /** The address to open for typed [input], or null when there is nothing to open. */
        suspend fun addressFor(input: String): String? =
            when (val read = readInput(input)) {
                is TypedInput.Address -> read.url
                is TypedInput.Search -> settings.settings.first().searchUrl(read.terms)
                TypedInput.None -> null
            }

        suspend fun addressFor(suggestion: Suggestion): String =
            when (suggestion) {
                is Suggestion.Page -> suggestion.site.url
                is Suggestion.Search -> settings.settings.first().searchUrl(suggestion.query)
            }

        /** Bookmarks in their order, then history without the bookmarked pages. */
        private suspend fun pagesFor(text: String): List<Suggestion.Page> {
            if (text.isBlank()) return emptyList()
            val stored = bookmarks.observe().first()
            val marked = stored.filter { matchesTyped(text, it.title, it.url) }.take(MAX_SUGGESTIONS)
            val urls = marked.mapTo(mutableSetOf()) { it.url }
            val visited =
                try {
                    history.suggest(text, MAX_SUGGESTIONS - marked.size, urls)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
            val byUrl = stored.associateBy { it.url }
            val bookmarkSites = marked.map { siteOf(it.url, it.title) }
            val historySites = visited.map { siteOf(it.url, byUrl[it.url]?.title ?: it.title) }
            return (bookmarkSites + historySites).map(Suggestion::Page)
        }

        /** The engine's suggestions, when they are on. What may become an address is not sent (SPEC 8.4). */
        private suspend fun searchesFor(
            text: String,
            saved: Settings,
        ): List<Suggestion.Search> {
            if (!saved.searchSuggestions || readInput(text) !is TypedInput.Search || mayBecomeAddress(text)) {
                return emptyList()
            }
            val url = saved.suggestUrl(text.trim()) ?: return emptyList()
            delay(TYPING_PAUSE_MS)
            return try {
                engine.suggest(url).distinct().map(Suggestion::Search)
            } catch (_: IOException) {
                // Offline or refused: the pages above still show.
                emptyList()
            }
        }

        private class Found<T>(
            val typed: String,
            val items: List<T>,
        )
    }

/** Up to six rows, of which four stay above Gboard (SPEC 5.4). */
const val MAX_SUGGESTIONS = 6

private const val TYPING_PAUSE_MS = 200L
