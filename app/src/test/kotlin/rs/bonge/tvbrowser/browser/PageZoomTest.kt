package rs.bonge.tvbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class PageZoomTest {
    @Test
    fun goesThroughTheLevelsAndStartsAgain() {
        assertEquals(listOf(100, 125, 150, 175, 100), generateSequence(100, ::nextZoom).take(5).toList())
    }
}
