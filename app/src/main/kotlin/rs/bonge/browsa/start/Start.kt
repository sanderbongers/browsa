package rs.bonge.browsa.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rs.bonge.browsa.R
import rs.bonge.browsa.design.SafeArea
import rs.bonge.browsa.design.components.Notice
import rs.bonge.browsa.sites.Site

private sealed interface Edit {
    data object ContinueMenu : Edit

    data class Menu(
        val index: Int,
    ) : Edit

    data class Rename(
        val index: Int,
    ) : Edit

    data class Move(
        val from: Int,
        val to: Int,
    ) : Edit
}

private data class Saving(
    val write: Int,
    val tiles: List<Site>,
    val removing: Int? = null,
)

/** A menu belongs to the saved row that opened it. Discard its preview when the row changes. */
@Composable
fun Start(
    model: StartViewModel,
    state: StartState,
    onEvent: (StartEvent) -> Unit,
) {
    val saved = state.bookmarks
    var edit by remember(saved) { mutableStateOf<Edit?>(null) }
    var pending by remember { mutableStateOf<Saving?>(null) }
    val saving = pending?.takeIf { it.write > state.completedWrite }
    BackHandler(enabled = edit != null && !state.covered) { edit = null }
    val move = edit as? Edit.Move
    val tiles =
        saving?.tiles ?: if (move == null) saved else saved.toMutableList().apply { add(move.to, removeAt(move.from)) }
    val notice by model.notice.collectAsStateWithLifecycle()
    LaunchedEffect(state.covered) { if (!state.covered) model.retryRead() }
    LaunchedEffect(state.completedWrite) {
        if ((pending?.write ?: 0) <= state.completedWrite) pending = null
    }
    Box(Modifier.fillMaxSize()) {
        StartScreen(
            state.copy(
                bookmarks = tiles,
                actionsFor = (edit as? Edit.Menu)?.index,
                continueActions = edit == Edit.ContinueMenu,
                renaming = (edit as? Edit.Rename)?.index,
                moving = move?.to,
                removing = saving?.removing,
            ),
            onEvent = { event ->
                if (state.covered || (pending?.write ?: 0) > state.completedWrite) return@StartScreen
                when (val current = edit) {
                    null -> {
                        when (event) {
                            is StartEvent.ShowActions -> edit = Edit.Menu(event.bookmark)
                            StartEvent.ShowContinueActions -> edit = Edit.ContinueMenu
                            else -> onEvent(event)
                        }
                    }

                    Edit.ContinueMenu -> {
                        edit = null
                        onEvent(event)
                    }

                    is Edit.Menu -> {
                        val index = current.index
                        when (event) {
                            is StartEvent.Open -> {
                                edit = null
                                onEvent(StartEvent.Open(saved[index]))
                            }

                            StartEvent.Rename -> {
                                edit = Edit.Rename(index)
                            }

                            StartEvent.StartMove -> {
                                edit = Edit.Move(index, index)
                            }

                            StartEvent.Remove -> {
                                edit = null
                                pending = Saving(model.remove(saved[index]), saved, removing = index)
                            }

                            else -> {}
                        }
                    }

                    is Edit.Rename -> {
                        when (event) {
                            is StartEvent.SaveName -> {
                                val title = event.title.trim()
                                if (title.isNotEmpty()) {
                                    val site = saved[current.index]
                                    if (title == site.bookmark?.title) {
                                        edit = null
                                    } else {
                                        edit = null
                                        pending = Saving(model.rename(site, title), saved)
                                    }
                                }
                            }

                            StartEvent.Dismiss -> {
                                edit = null
                            }

                            else -> {}
                        }
                    }

                    is Edit.Move -> {
                        when (event) {
                            is StartEvent.MoveBy -> {
                                edit =
                                    current.copy(to = (current.to + event.step).coerceIn(saved.indices))
                            }

                            StartEvent.Drop -> {
                                if (current.from == current.to) {
                                    edit = null
                                } else {
                                    edit = null
                                    pending = Saving(model.drop(saved, current.from, current.to), tiles)
                                }
                            }

                            else -> {}
                        }
                    }
                }
            },
        )
        notice?.takeIf { it != R.string.bookmark_added && !state.covered }?.let {
            Notice(stringResource(it), Modifier.align(Alignment.BottomCenter).padding(SafeArea))
        }
    }
}
