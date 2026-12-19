package rs.bonge.browsa.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rs.bonge.browsa.R
import rs.bonge.browsa.address.VOICE_INPUT
import rs.bonge.browsa.data.bookmarks.BookmarkDao
import rs.bonge.browsa.data.settings.SettingsStore
import rs.bonge.browsa.sites.Site
import rs.bonge.browsa.sites.siteOf
import javax.inject.Inject

/** The stored side of the start screen: the bookmarks in their order, and the last page for Continue (SPEC 5.1). */
@HiltViewModel
class StartViewModel
    @Inject
    constructor(
        private val bookmarks: BookmarkDao,
        settings: SettingsStore,
    ) : ViewModel() {
        private data class Read(
            val completed: Int = 0,
            val committed: Int = 0,
            val attempt: Int = 0,
        )

        private val reload = MutableStateFlow(Read())
        private val writes = Mutex()
        private var nextWrite = 0
        private val message = MutableStateFlow<Int?>(null)
        val notice: StateFlow<Int?> = message
        private val errors = MutableStateFlow(0)
        val failures: StateFlow<Int> = errors
        private var readFailed = false

        @OptIn(ExperimentalCoroutinesApi::class)
        private val rows =
            reload.flatMapLatest { read ->
                readFailed = false
                flow { emitAll(bookmarks.observe()) }
                    .retry(1)
                    .map { rows ->
                        message.compareAndSet(R.string.bookmark_read_failed, null)
                        StartState(
                            bookmarks = rows.map { siteOf(it.url, it.title).copy(bookmark = it) },
                            completedWrite = read.completed,
                        )
                    }.catch {
                        readFailed = true
                        report(R.string.bookmark_read_failed)
                        emit(fallback(read))
                    }
            }

        private fun fallback(read: Read): StartState {
            val previous = state.value
            // A successful write may have removed a tile since the last usable snapshot.
            val safe = if (previous.completedWrite < read.committed) StartState(loading = true) else previous
            return safe.copy(completedWrite = read.completed)
        }

        private fun report(text: Int) {
            errors.value++
            message.value = text
        }

        fun retryRead() {
            if (readFailed) reload.value = reload.value.let { it.copy(attempt = it.attempt + 1) }
        }

        val state: StateFlow<StartState> =
            combine(rows, settings.settings) { stored, saved ->
                stored.copy(
                    continueWith = saved.lastPage?.let { siteOf(it.url, it.title) },
                    voiceAvailable = VOICE_INPUT,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartState(loading = true))

        fun clearNotice() {
            message.value = null
        }

        fun add(site: Site) =
            write {
                val added = bookmarks.addOnce(site.url, site.title, System.currentTimeMillis())
                if (added.inserted) message.value = R.string.bookmark_added
                true
            }

        fun rename(
            site: Site,
            title: String,
        ) = write {
            val row = site.bookmark ?: return@write false
            bookmarks.rename(row.id, title, row.title) == 1
        }

        fun remove(site: Site) =
            write {
                val row = site.bookmark ?: return@write false
                bookmarks.remove(row.id, row.title)
            }

        fun drop(
            original: List<Site>,
            from: Int,
            to: Int,
        ) = write {
            bookmarks.drop(original.map { it.bookmark?.id ?: return@write false }, from, to)
        }

        // A refresh from a previous write must not dismiss a pending edit.
        private fun write(change: suspend () -> Boolean): Int {
            val number = ++nextWrite
            viewModelScope.launch {
                writes.withLock {
                    clearNotice()
                    val saved =
                        try {
                            change()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            false
                        }
                    if (!saved) report(R.string.bookmark_failed)
                    reload.value = Read(number, if (saved) number else reload.value.committed)
                }
            }
            return number
        }
    }
