package rs.bonge.tvbrowser.browser

const val DEFAULT_ZOOM = 100

private val ZoomLevels = listOf(DEFAULT_ZOOM, 125, 150, 175)

/** The level after [zoom] in percent, and the first one after the last (SPEC 5.3). */
fun nextZoom(zoom: Int): Int = ZoomLevels.firstOrNull { it > zoom } ?: ZoomLevels.first()
