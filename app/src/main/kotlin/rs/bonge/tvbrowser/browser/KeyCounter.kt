package rs.bonge.tvbrowser.browser

import android.util.Log
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.R

/** Counts key presses on a page for the decision rule of SPEC 18. A held key counts once. */
class KeyCounter {
    var presses by mutableIntStateOf(0)
        private set

    fun count(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        presses++
        Log.d(TAG, "Key press $presses: ${KeyEvent.keyCodeToString(event.keyCode)}")
    }

    fun reset() {
        presses = 0
    }
}

@Composable
fun KeyCount(
    counter: KeyCounter,
    modifier: Modifier = Modifier,
) {
    Text(
        counter.presses.toString(),
        modifier
            .padding(horizontal = 48.dp, vertical = 27.dp)
            .background(colorResource(R.color.surface))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
    )
}
