package rs.bonge.browsa.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rs.bonge.browsa.R
import rs.bonge.browsa.data.history.HistoryDao
import rs.bonge.browsa.data.history.HistoryEntry
import javax.inject.Inject

data class HistoryRows(
    val entries: List<HistoryEntry>,
    val failed: Boolean = false,
)

@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val history: HistoryDao,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        private val writes = Mutex()
        private var pendingUrl: String?
            get() = saved["pendingHistoryUrl"]
            set(value) {
                saved["pendingHistoryUrl"] = value
            }
        private var latestUrl: String? = null
        private var latestTime = 0L
        private var completedClears = 0L
        var pageGeneration = 0L
            private set
        val error = MutableStateFlow<Int?>(null)
        val rows =
            history
                .observe()
                .retry(1)
                .map { HistoryRows(it) }
                .catch { emit(HistoryRows(emptyList(), failed = true)) }

        fun newVisit(url: String) {
            latestUrl = null
            pendingUrl = url
        }

        fun updatePendingAddress(url: String) {
            if (pendingUrl != null) pendingUrl = url
        }

        fun restorePage(url: String?) {
            latestUrl = null
            if (pendingUrl != url) discardPage()
        }

        fun pageShown(
            url: String,
            title: String,
        ) {
            if (pendingUrl == url) visit(url, title)
        }

        fun discardPage() {
            pageGeneration++
            latestUrl = null
            pendingUrl = null
        }

        fun visit(
            url: String,
            title: String,
        ) {
            val time = System.currentTimeMillis()
            pendingUrl = null
            latestUrl = url
            latestTime = time
            val clears = completedClears
            record { if (clears == completedClears) history.recordVisit(url, title, time) }
        }

        // A title can arrive after Clear. Never recreate the visit.
        fun title(
            url: String,
            title: String,
        ) {
            if (url != latestUrl) return
            val time = latestTime
            record { history.updateTitle(url, time, title) }
        }

        private fun record(change: suspend () -> Unit) {
            viewModelScope.launch {
                try {
                    writes.withLock { change() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error.value = R.string.history_record_failed
                }
            }
        }

        suspend fun remove(entry: HistoryEntry) =
            delete {
                history.removeVisit(entry.id, entry.url, entry.title, entry.visitedAt, entry.visitCount) == 1
            }

        /** Clears [entries] unless they changed, then runs [forgetIcons]. */
        suspend fun clear(
            entries: List<HistoryEntry>,
            forgetIcons: suspend () -> Unit,
        ) = delete(forgetIcons) {
            history.clearIfUnchanged(entries).also { cleared ->
                if (cleared) {
                    completedClears++
                    discardPage()
                }
            }
        }

        /** Clears everything, whatever a screen last showed, then runs [forgetIcons]. */
        suspend fun clearAll(forgetIcons: suspend () -> Unit) =
            delete(forgetIcons) {
                history.clear()
                completedClears++
                discardPage()
                true
            }

        private suspend fun delete(
            forgetIcons: suspend () -> Unit = {},
            change: suspend () -> Boolean,
        ) {
            // A confirmed change must finish when activity recreation cancels the screen's coroutine.
            viewModelScope
                .async {
                    var failure = R.string.history_delete_failed
                    error.value =
                        try {
                            if (writes.withLock { change() }) {
                                failure = R.string.icons_delete_failed
                                forgetIcons()
                                null
                            } else {
                                R.string.history_changed
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failure
                        }
                }.await()
        }
    }
