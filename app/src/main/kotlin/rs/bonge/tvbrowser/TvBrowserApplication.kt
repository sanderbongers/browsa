package rs.bonge.tvbrowser

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import rs.bonge.tvbrowser.data.history.HistoryDao
import rs.bonge.tvbrowser.data.history.historyCutoff
import java.time.Instant
import javax.inject.Inject

@HiltAndroidApp
class TvBrowserApplication : Application() {
    @Inject lateinit var history: HistoryDao

    override fun onCreate() {
        super.onCreate()
        // History older than the retention period goes when the app starts, as there is no background work (SPEC 8.2).
        // A failure, such as a full disk, is logged and retried at the next start instead of closing the app.
        val logFailure = CoroutineExceptionHandler { _, error -> Log.w(TAG, "History retention failed", error) }
        CoroutineScope(SupervisorJob() + Dispatchers.IO + logFailure).launch {
            history.deleteVisitedBefore(historyCutoff(Instant.now()))
        }
    }

    private companion object {
        const val TAG = "TvBrowser"
    }
}
