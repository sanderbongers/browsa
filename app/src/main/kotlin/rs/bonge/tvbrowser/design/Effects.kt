package rs.bonge.tvbrowser.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The focus treatment of SPEC 6.6. */
object Focus {
    const val TILE_SCALE = 1.08f
    val TileShadowBlur = 24.dp
    const val TILE_SHADOW_ALPHA = 0.4f
    val TileHighlightShift = 4.dp
    const val BUTTON_SCALE = 1.04f
    val FieldOutline = 2.dp
}

/** The page cursor of SPEC 6.6, tuned in task 1.3. */
object CursorStyle {
    val Ring = 24.dp
    val Outline = 2.dp
    val Halo = 6.dp
    val HaloColor = Color.Black.copy(alpha = 0.5f)
    const val TAP_SCALE = 0.8f
    const val IDLE_MILLIS = 5_000L
}

/** The material of SPEC 6.7: a still, blurred capture of the page under the surface colour. */
object Material {
    const val CAPTURE_SCALE = 0.25f
    val Blur = 40.dp
    const val SURFACE_ALPHA = 0.72f
    const val FALLBACK_ALPHA = 0.92f
}

/** The motion of SPEC 6.8. Callers make changes instant when the system's animation scale is 0. */
object Motion {
    private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    fun <T> focus() = spring<T>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)

    fun <T> overlay() = tween<T>(durationMillis = 220, easing = LinearOutSlowInEasing)

    val OverlayRise = 8.dp

    fun <T> noticeIn() = tween<T>(durationMillis = 180, easing = LinearOutSlowInEasing)

    fun <T> noticeOut() = tween<T>(durationMillis = 240, easing = EaseInOut)

    fun <T> listeningPulse() = tween<T>(durationMillis = 600, easing = EaseInOut)

    const val LISTENING_SCALE = 1.12f

    fun <T> cursorFade() = tween<T>(durationMillis = 240, easing = EaseInOut)
}
