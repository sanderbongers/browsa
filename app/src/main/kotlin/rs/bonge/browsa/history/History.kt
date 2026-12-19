package rs.bonge.browsa.history

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import rs.bonge.browsa.R
import rs.bonge.browsa.data.history.HistoryEntry
import rs.bonge.browsa.data.history.groupByDay
import rs.bonge.browsa.sites.siteOf
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Prompt(
    val entries: List<HistoryEntry>,
    val removing: HistoryEntry? = null,
)

private fun localDay(): Pair<ZoneId, LocalDate> {
    val zone = ZoneId.systemDefault()
    return zone to LocalDate.now(zone)
}

@Composable
fun History(
    model: HistoryViewModel,
    active: Boolean,
    forgetIcons: suspend () -> Unit,
    openPage: (String) -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = active && prompt != null) { if (!busy) prompt = null }
    // Read a fresh snapshot after a write, including a rejected write from a stale menu.
    val rows = key(refresh) { model.rows.collectAsStateWithLifecycle(initialValue = null).value } ?: return
    val entries = prompt?.entries ?: rows.entries
    val today = stringResource(R.string.today)
    val yesterday = stringResource(R.string.yesterday)
    val context = LocalContext.current
    var calendar by remember { mutableStateOf(localDay()) }
    LifecycleResumeEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    calendar = localDay()
                }
            }
        val changes =
            IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        calendar = localDay()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    val days =
        remember(entries, today, yesterday, calendar) {
            val (zone, now) = calendar
            val format = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
            groupByDay(entries, zone).map { day ->
                val heading =
                    when (day.date) {
                        now -> today
                        now.minusDays(1) -> yesterday
                        else -> day.date.format(format)
                    }
                HistoryDay(heading, day.entries.map { Visit(it.id, siteOf(it.url, it.title)) })
            }
        }

    fun submit(change: suspend () -> Unit) {
        busy = true
        scope.launch {
            change()
            prompt = null
            refresh++
            busy = false
        }
    }

    HistoryScreen(
        HistoryState(
            days = days,
            removing = prompt?.removing?.id,
            confirmClear = prompt != null && prompt?.removing == null,
            failed = rows.failed,
        ),
        onEvent = { event ->
            if (!active || busy) return@HistoryScreen
            val question = prompt
            when {
                question == null -> {
                    when (event) {
                        is HistoryEvent.Open -> {
                            openPage(event.site.url)
                        }

                        is HistoryEvent.ShowRemove -> {
                            entries.find { it.id == event.visit }?.let {
                                prompt =
                                    Prompt(entries, it)
                            }
                        }

                        HistoryEvent.AskClear -> {
                            prompt = Prompt(entries)
                        }

                        else -> {}
                    }
                }

                event is HistoryEvent.Remove && event.visit == question.removing?.id -> {
                    submit { model.remove(question.removing) }
                }

                event is HistoryEvent.Clear && question.removing == null -> {
                    if (event.confirmed) submit { model.clear(question.entries, forgetIcons) } else prompt = null
                }
            }
        },
    )
}
