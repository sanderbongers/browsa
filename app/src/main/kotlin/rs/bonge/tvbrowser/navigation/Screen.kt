package rs.bonge.tvbrowser.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList

/** The app's screens, the keys of its Navigation 3 back stack (SPEC 4.3). Browsing shows the page under the others. */
enum class Screen { Start, Browsing, History, Settings }

/** The back stack, starting on the start screen. Saved by name, so it survives the process being killed. */
@Composable
fun rememberBackStack(): SnapshotStateList<Screen> =
    rememberSaveable(saver = BackStackSaver) { listOf(Screen.Start).toMutableStateList() }

private val BackStackSaver =
    listSaver<SnapshotStateList<Screen>, String>(
        save = { stack -> stack.map { it.name } },
        restore = { names -> names.map(Screen::valueOf).toMutableStateList() },
    )
