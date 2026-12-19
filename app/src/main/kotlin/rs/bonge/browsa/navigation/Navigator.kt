package rs.bonge.browsa.navigation

import android.os.Bundle
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList

private const val KEY_SCREENS = "screens"
private const val KEY_TYPING = "typing"

/** Which screen shows and what is open over it, and so what Back closes first (SPEC 4.3). */
@Stable
class Navigator(
    screens: List<Screen> = listOf(Screen.Start),
    typing: String? = null,
) {
    private val screens = screens.toMutableStateList()

    /** From the start screen to the one that shows. */
    val backStack: List<Screen> get() = screens

    /** Whether the browsing controls are open over the page. */
    var controls by mutableStateOf(false)
        private set

    /** The address the address overlay opened with, empty from the start screen, or null while it is closed. */
    var typing by mutableStateOf(typing)
        private set

    val showingPage get() = screens.last() == Screen.Browsing
    val editingStart get() = screens.last() == Screen.Start && typing != null

    /** Whether [screen] shows with nothing open over it, so the remote works it. */
    fun inFront(screen: Screen) = screens.last() == screen && typing == null && !controls

    fun showStart() = replace(Screen.Start)

    /** Shows the page, with the start screen behind it. */
    fun showPage() = replace(Screen.Start, Screen.Browsing)

    /** Takes the page out from behind the screen that shows, so Back returns to the start screen. */
    fun dropPage() {
        if (!showingPage) screens.remove(Screen.Browsing)
    }

    /** Shows [screen] over the current one. */
    fun show(screen: Screen) {
        closeOverlays()
        if (screens.last() != screen) screens.add(screen)
    }

    fun toggleControls() {
        controls = !controls && inFront(Screen.Browsing)
    }

    fun closeControls() {
        controls = false
    }

    /** Opens the address overlay with [address] in its field, in place of the browsing controls. */
    fun type(address: String = "") {
        controls = false
        typing = address
    }

    /** Back: closes what is open, then goes back in the page with [pageBack] if it can, then leaves the screen. */
    fun back(pageBack: () -> Boolean) {
        when {
            typing != null -> {
                typing = null
            }

            controls -> {
                controls = false
            }

            showingPage && pageBack() -> {}

            screens.size > 1 -> {
                screens.removeAt(screens.lastIndex)
            }
        }
    }

    fun save(out: Bundle) {
        out.putStringArrayList(KEY_SCREENS, screens.mapTo(ArrayList()) { it.name })
        out.putString(KEY_TYPING, typing)
    }

    private fun replace(vararg shown: Screen) {
        closeOverlays()
        screens.clear()
        screens.addAll(shown)
    }

    private fun closeOverlays() {
        controls = false
        typing = null
    }

    companion object {
        /** What [save] saved, or the start screen when nothing was. */
        fun restore(saved: Bundle?): Navigator {
            val names = saved?.getStringArrayList(KEY_SCREENS) ?: return Navigator()
            return Navigator(names.map(Screen::valueOf), saved.getString(KEY_TYPING))
        }
    }
}
