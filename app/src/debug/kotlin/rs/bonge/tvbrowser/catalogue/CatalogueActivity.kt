package rs.bonge.tvbrowser.catalogue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import rs.bonge.tvbrowser.design.TvBrowserTheme

/** Shows every component in every state, for design review on the TV (SPEC 18, task 2.3). */
class CatalogueActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TvBrowserTheme { CatalogueScreen() } }
    }
}
