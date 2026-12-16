package rs.bonge.tvbrowser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.ExternalResource

/**
 * Gives view models a main dispatcher. A view model still reading its database when that goes away fails whichever test
 * runs next, so those passed to [track] are stopped first. Call [stop] before closing a database they read.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelRule : ExternalResource() {
    private val started = mutableListOf<ViewModel>()

    fun <T : ViewModel> track(model: T): T = model.also { started += it }

    fun stop() =
        runBlocking {
            started.forEach {
                it.viewModelScope.coroutineContext.job
                    .cancelAndJoin()
            }
        }

    override fun before() = Dispatchers.setMain(UnconfinedTestDispatcher())

    override fun after() {
        stop()
        Dispatchers.resetMain()
    }
}
