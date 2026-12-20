package rs.bonge.browsa.baselineprofile

import android.content.Intent
import android.net.Uri
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PACKAGE = "rs.bonge.browsa"
private const val PAGE = "https://example.com/"
private const val TIMEOUT_MS = 10_000L

/** Records the code that starting and using Browsa runs, for Android to compile when the app is installed. */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() =
        rule.collect(PACKAGE, includeInStartupProfile = true) {
            startToStartScreen()
        }

    @Test
    fun browsing() =
        rule.collect(PACKAGE) {
            startActivityAndWait(Intent(Intent.ACTION_VIEW, Uri.parse(PAGE)).setPackage(PACKAGE))
            device.executeShellCommand("input keyevent --longpress KEYCODE_DPAD_CENTER")
            // The controls show the page's title once it has loaded.
            awaitText("Example Domain")
            awaitDescription("Home")
            device.findObject(By.desc("Home")).click()
            // The start screen now has a Continue tile to draw.
            awaitText("Search or type a web address")
            killProcess()
            startToStartScreen()
            device.findObject(By.desc("Settings")).click()
            awaitText("Search engine")
            device.pressBack()
            awaitText("Search or type a web address")
            device.findObject(By.text("Search or type a web address")).click()
            device.waitForIdle()
        }

    private fun MacrobenchmarkScope.startToStartScreen() {
        pressHome()
        startActivityAndWait()
        awaitText("Search or type a web address")
    }

    private fun MacrobenchmarkScope.awaitText(text: String) {
        check(device.wait(Until.hasObject(By.text(text)), TIMEOUT_MS)) { "\"$text\" did not appear" }
    }

    private fun MacrobenchmarkScope.awaitDescription(description: String) {
        check(device.wait(Until.hasObject(By.desc(description)), TIMEOUT_MS)) { "\"$description\" did not appear" }
    }
}
