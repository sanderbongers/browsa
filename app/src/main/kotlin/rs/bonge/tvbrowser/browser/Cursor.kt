package rs.bonge.tvbrowser.browser

import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import rs.bonge.tvbrowser.R

private const val STEP_DP = 8f
private const val EDGE_DP = 24f
private const val SCROLL_STEP_DP = 80f
private const val HOLD_DELAY_MS = 400L
private const val RAMP_MS = 600f

// Speeds in dp per millisecond: 24 and 40 dp per frame at 60 Hz once the ramp ends.
private const val MOVE_START_SPEED = 0.36f
private const val MOVE_SPEED = 1.44f
private const val SCROLL_START_SPEED = 0.6f
private const val SCROLL_SPEED = 2.4f

/**
 * The cursor model of SPEC 4.2: the D-pad moves a pointer over the page, Select taps at it, and moving it into an edge
 * scrolls the page.
 */
class Cursor(
    private val host: BrowserHost,
    private val density: Float,
) {
    /** Where the pointer is, in pixels from the WebView's top left corner, unspecified until the WebView has a size. */
    var position by mutableStateOf(Offset.Unspecified)
        private set

    private var held: Direction? = null
    private var heldSince = 0L
    private var lastFrame = 0L
    private val frame = Choreographer.FrameCallback(::onFrame)

    /** Puts the pointer in the middle of the page. */
    fun reset() {
        release()
        position = if (host.webView.width > 0) centre() else Offset.Unspecified
    }

    /** Takes the D-pad keys, and returns false for any other key. */
    fun handle(event: KeyEvent): Boolean {
        val direction = Direction.of(event.keyCode) ?: return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) press(direction, event.downTime)
            KeyEvent.ACTION_UP -> if (direction == held) release()
        }
        return true
    }

    /** Stops a held movement, for when the key's release may never arrive. */
    fun release() {
        held = null
        Choreographer.getInstance().removeFrameCallback(frame)
    }

    fun tap() = host.webView.tapAt(current())

    private fun press(
        direction: Direction,
        time: Long,
    ) {
        held = direction
        heldSince = time
        lastFrame = time
        move(direction, STEP_DP * density, SCROLL_STEP_DP * density)
        Choreographer.getInstance().removeFrameCallback(frame)
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun onFrame(frameTimeNanos: Long) {
        val direction = held ?: return
        // A key's release goes to the keyboard app once it shows, so the hold ends there.
        if (!host.acceptsPageKeys || host.webView.keyboardShowing) return release()
        // Frame times and key event times share the uptime clock.
        val now = frameTimeNanos / 1_000_000
        val elapsed = (now - heldSince).toFloat()
        val interval = (now - lastFrame).coerceIn(0, 50).toFloat()
        lastFrame = now
        if (elapsed >= HOLD_DELAY_MS) {
            val ramp = ((elapsed - HOLD_DELAY_MS) / RAMP_MS).coerceAtMost(1f)
            val move = MOVE_START_SPEED + (MOVE_SPEED - MOVE_START_SPEED) * ramp
            val scroll = SCROLL_START_SPEED + (SCROLL_SPEED - SCROLL_START_SPEED) * ramp
            move(direction, move * interval * density, scroll * interval * density)
        }
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun move(
        direction: Direction,
        distance: Float,
        scrollDistance: Float,
    ) {
        val view = host.webView
        if (view.width == 0 || view.height == 0) return
        val from = current()
        val to =
            Offset(
                (from.x + direction.x * distance).coerceIn(0f, view.width - 1f),
                (from.y + direction.y * distance).coerceIn(0f, view.height - 1f),
            )
        position = to
        dispatchGeneric(pointerEvent(MotionEvent.ACTION_HOVER_MOVE, to, SystemClock.uptimeMillis()))
        val edge = EDGE_DP * density
        val atEdge =
            when (direction) {
                Direction.Left -> to.x < edge
                Direction.Right -> to.x > view.width - edge
                Direction.Up -> to.y < edge
                Direction.Down -> to.y > view.height - edge
            }
        if (atEdge) scroll(to, direction.x * scrollDistance, direction.y * scrollDistance)
    }

    // A mouse wheel at the pointer, so the page scrolls whatever is under it, panels and frames included.
    private fun scroll(
        at: Offset,
        dx: Float,
        dy: Float,
    ) {
        val config = ViewConfiguration.get(host.webView.context)
        val event =
            pointerEvent(MotionEvent.ACTION_SCROLL, at, SystemClock.uptimeMillis()) {
                setAxisValue(MotionEvent.AXIS_HSCROLL, dx / config.scaledHorizontalScrollFactor)
                setAxisValue(MotionEvent.AXIS_VSCROLL, -dy / config.scaledVerticalScrollFactor)
            }
        dispatchGeneric(event)
    }

    private fun dispatchGeneric(event: MotionEvent) {
        host.webView.dispatchGenericMotionEvent(event)
        event.recycle()
    }

    private fun current() = if (position.isSpecified) position else centre()

    private fun centre() = Offset(host.webView.width / 2f, host.webView.height / 2f)

    private enum class Direction(
        val x: Int,
        val y: Int,
    ) {
        Left(-1, 0),
        Right(1, 0),
        Up(0, -1),
        Down(0, 1),
        ;

        companion object {
            fun of(keyCode: Int) =
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> Left
                    KeyEvent.KEYCODE_DPAD_RIGHT -> Right
                    KeyEvent.KEYCODE_DPAD_UP -> Up
                    KeyEvent.KEYCODE_DPAD_DOWN -> Down
                    else -> null
                }
        }
    }
}

/** Sends a touch tap at [at], in the view's pixels. */
fun WebView.tapAt(at: Offset) {
    val time = SystemClock.uptimeMillis()
    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
        val event = pointerEvent(action, at, time, MotionEvent.TOOL_TYPE_FINGER, InputDevice.SOURCE_TOUCHSCREEN)
        dispatchTouchEvent(event)
        event.recycle()
    }
}

private fun pointerEvent(
    action: Int,
    at: Offset,
    time: Long,
    toolType: Int = MotionEvent.TOOL_TYPE_MOUSE,
    source: Int = InputDevice.SOURCE_MOUSE,
    axes: MotionEvent.PointerCoords.() -> Unit = {},
): MotionEvent {
    val properties =
        MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
    val coords =
        MotionEvent.PointerCoords().apply {
            x = at.x
            y = at.y
            pressure = 1f
            size = 1f
            axes()
        }
    return MotionEvent.obtain(
        time,
        time,
        action,
        1,
        arrayOf(properties),
        arrayOf(coords),
        0,
        0,
        1f,
        1f,
        0,
        0,
        source,
        0,
    )
}

private val Halo = Color.Black.copy(alpha = 0.5f)

/** Draws the cursor's pointer: a ring with a dark halo, so it shows on light and dark pages. */
@Composable
fun CursorPointer(
    cursor: Cursor,
    modifier: Modifier = Modifier,
) {
    val outline = colorResource(R.color.text_primary)
    Spacer(
        modifier.fillMaxSize().drawBehind {
            val at = cursor.position
            if (!at.isSpecified) return@drawBehind
            val radius = 11.dp.toPx()
            drawCircle(Halo, radius, at, style = Stroke(6.dp.toPx()))
            drawCircle(outline, radius, at, style = Stroke(2.dp.toPx()))
        },
    )
}
