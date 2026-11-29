import korlibs.event.*
import korlibs.time.*
import korlibs.korge.view.*
import korlibs.math.geom.*
import kotlin.math.abs
import kotlin.math.sqrt

/** Something on screen that reacts to a tap: buttons and overlays. */
interface Tappable {
    val view: View

    /** Higher wins when several tappables overlap (overlays sit above the HUD). */
    val priority: Int

    fun onTap()

    /** Press held still for [PointerInput.LONG_PRESS] seconds (or right click); true when handled, which cancels the tap. */
    fun onLongPress(): Boolean = false
}

/** A plain view that reacts to taps (or just swallows them, when [handler] does nothing). */
class TapArea(override val view: View, override val priority: Int, private val handler: () -> Unit) : Tappable {
    override fun onTap() = handler()
}

/** Receives the gestures that did not start on a [Tappable]: the map. */
interface GestureTarget {
    fun onTap(x: Double, y: Double)
    fun onPan(dx: Double, dy: Double)
    fun onZoom(factor: Double, cx: Double, cy: Double)
}

/**
 * Single input path for touch and mouse.
 *
 * KorGE 6 emulates the mouse from touches, but it only decides which view is under the pointer on the
 * next frame, so a quick tap that does not move never produces a click. We read the raw events on the
 * stage instead and do our own hit testing, tap slop, panning and two-finger pinch.
 */
object PointerInput {
    private lateinit var views: Views
    private val tappables = ArrayList<Tappable>()
    var gestureTarget: GestureTarget? = null

    val devicePixelRatio: Double get() = if (::views.isInitialized) views.devicePixelRatio.coerceAtLeast(1.0) else 1.0

    /** Movement (in stage pixels) after which a press becomes a drag. */
    private val slop get() = 10.0 * devicePixelRatio

    // gesture state
    private val active = LinkedHashMap<Int, Point>()
    private var downPos = Point()
    private var lastPos = Point()
    private var pressed: Tappable? = null
    private var moved = false
    private var multi = false
    private var pinchDist = 0.0
    private var pinchMid = Point()
    private var mouseDown = false
    private var pressTime = 0.0
    private var clock = 0.0
    private var longFired = false

    /** Seconds a still press needs to become a long press. */
    const val LONG_PRESS = 0.45

    fun install(stage: Stage) {
        views = stage.views
        stage.onEvents(*TouchEvent.Type.ALL) { onTouch(it) }
        stage.onEvents(*MouseEvent.Type.ALL) { onMouse(it) }
        stage.addUpdater { dt ->
            clock += dt.seconds
            val t = pressed
            if (t != null && !moved && !multi && !longFired && clock - pressTime >= LONG_PRESS && isShown(t.view)) {
                longFired = t.onLongPress()
            }
        }
    }

    fun register(t: Tappable) {
        tappables.add(t)
    }

    private fun isShown(v: View): Boolean {
        if (v.stage == null) return false
        var cur: View? = v
        while (cur != null) {
            if (!cur.visible || cur.alpha <= 0.0) return false
            cur = cur.parent
        }
        return true
    }

    private fun hit(p: Point): Tappable? {
        tappables.removeAll { it.view.stage == null && it.view.parent == null }
        var best: Tappable? = null
        var bestIndex = -1
        for ((i, t) in tappables.withIndex()) {
            if (!isShown(t.view)) continue
            if (!t.view.getGlobalBounds().contains(p)) continue
            if (best == null || t.priority > best.priority || (t.priority == best.priority && i > bestIndex)) {
                best = t
                bestIndex = i
            }
        }
        return best
    }

    // ------------------------------------------------------------------ touch

    private fun onTouch(e: TouchEvent) {
        val now = LinkedHashMap<Int, Point>()
        for (t in e.touches) if (t.status != Touch.Status.REMOVE) now[t.id] = t.p
        val lastKnown = e.touches.lastOrNull()?.p ?: lastPos
        val prevCount = active.size

        when {
            now.size >= 2 -> {
                val pts = now.values.toList()
                val a = pts[0]
                val b = pts[1]
                val d = dist(a, b)
                val mid = Point((a.x + b.x) / 2, (a.y + b.y) / 2)
                if (!multi || prevCount < 2) {
                    multi = true
                    pressed = null
                    if (prevCount == 0) downPos = mid
                } else {
                    val target = gestureTarget
                    if (target != null) {
                        if (pinchDist > 0) target.onZoom(d / pinchDist, mid.x, mid.y)
                        target.onPan(mid.x - pinchMid.x, mid.y - pinchMid.y)
                    }
                }
                pinchDist = d
                pinchMid = mid
            }
            now.size == 1 -> {
                val p = now.values.first()
                when {
                    prevCount == 0 -> begin(p)
                    prevCount >= 2 -> lastPos = p // one finger lifted from a pinch: re-anchor, no jump
                    else -> move(p)
                }
            }
            else -> if (prevCount > 0) end(lastKnown)
        }
        active.clear()
        active.putAll(now)
    }

    // ------------------------------------------------------------------ mouse

    private fun onMouse(e: MouseEvent) {
        if (e.emulated) return // generated from a touch, already handled above
        val p = views.input.mousePos
        when (e.type) {
            MouseEvent.Type.DOWN -> {
                if (e.button == MouseButton.RIGHT) {
                    hit(p)?.onLongPress()
                    return
                }
                mouseDown = true
                begin(p)
            }
            MouseEvent.Type.MOVE, MouseEvent.Type.DRAG -> if (mouseDown) move(p)
            MouseEvent.Type.UP -> if (mouseDown) {
                mouseDown = false
                end(p)
            }
            MouseEvent.Type.SCROLL -> {
                val dy = e.scrollDeltaYPixels
                if (abs(dy) > 0.01) gestureTarget?.onZoom(if (dy > 0) 1 / 1.12 else 1.12, p.x, p.y)
            }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ shared

    private fun begin(p: Point) {
        downPos = p
        lastPos = p
        moved = false
        multi = false
        pinchDist = 0.0
        pressed = hit(p)
        pressTime = clock
        longFired = false
    }

    private fun move(p: Point) {
        if (!moved && dist(p, downPos) > slop) moved = true
        if (moved && pressed == null && !multi) {
            gestureTarget?.onPan(p.x - lastPos.x, p.y - lastPos.y)
            lastPos = p
        }
    }

    private fun end(p: Point) {
        val t = pressed
        pressed = null
        if (multi) {
            multi = false
            return
        }
        if (longFired) {
            longFired = false
            return
        }
        if (t != null) {
            // a finger may wander a bit on a button: still a tap if it ends on it
            if (isShown(t.view) && t.view.getGlobalBounds().contains(p)) t.onTap()
            return
        }
        if (!moved) gestureTarget?.onTap(p.x, p.y)
    }

    private fun dist(a: Point, b: Point): Double {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }
}

/**
 * UI scale factor in stage pixels. The layout was designed for a 540 px wide screen at 1x;
 * phones get at least 0.8 of that (in CSS pixels) so touch targets stay finger-sized.
 */
fun uiScale(w: Double, h: Double): Double {
    val dpr = PointerInput.devicePixelRatio
    val css = minOf(w, h) / dpr
    return dpr * (css / 540.0).coerceIn(0.8, 1.3)
}
