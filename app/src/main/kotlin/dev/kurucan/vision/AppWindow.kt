package dev.kurucan.vision

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.sqrt

/** A virtual display plus its 3D window. Texture work happens on the GL thread. */
class AppWindow(val app: AppEntry, startWide: Boolean, private val shell: ShellClient) {
    val panel = Panel(dist = 2f, free = true)
    val tex = Gl.externalTexture()
    val texMatrix = FloatArray(16)
    private val texture = SurfaceTexture(tex)
    val surface = Surface(texture)
    private val frameReady = AtomicBoolean()
    /** Keep Binder input off the GL/render thread while preserving DOWN/MOVE/UP order. */
    private val inputQueue: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "Vision-Input").apply { priority = Thread.MAX_PRIORITY } }

    @Volatile var displayId = -1
    @Volatile var closed = false
    val launchedAt = SystemClock.uptimeMillis()
    var hadContent = false
    var hasFrame = false
        private set
    /** Curvature of the rendered virtual display; 0 is flat, up to about 160 degrees. */
    var curvature = 0f
    var size = 1f
    var movedByUser = false
    /** Distance when placed (meters). */
    var distance = 2f
    private var lastFlip = 0L

    /** Pixel size of the virtual display; freely resizable from the corner. */
    var pixelW = if (startWide) LONG else SHORT
        private set
    var pixelH = if (startWide) SHORT else LONG
        private set
    val wide get() = pixelW > pixelH
    /** Size shown while dragging the corner, until released (meters). */
    var preview: FloatArray? = null
    val width get() = preview?.get(0) ?: (pixelW * METERS_PER_PX * size)
    val height get() = preview?.get(1) ?: (pixelH * METERS_PER_PX * size)

    /** Converts the requested size in meters to pixels; the app re-lays out for the new size. */
    fun resizeTo(widthM: Float, heightM: Float) {
        val w = pixelsFor(widthM)
        val h = pixelsFor(heightM)
        if (w == pixelW && h == pixelH) return
        pixelW = w
        pixelH = h
        texture.setDefaultBufferSize(pixelW, pixelH)
        inputQueue.execute { shell.call { it.resizeDisplay(displayId, pixelW, pixelH, DPI) } }
    }

    /** Select a familiar screen shape while keeping approximately the same pixel area. */
    fun setAspectRatio(ratio: Float) {
        val area = pixelW.toFloat() * pixelH.toFloat()
        val w = sqrt(area * ratio).toInt().coerceIn(MIN_PX, MAX_PX)
        val h = (w / ratio).toInt().coerceIn(MIN_PX, MAX_PX)
        if (w == pixelW && h == pixelH) return
        pixelW = w
        pixelH = h
        texture.setDefaultBufferSize(pixelW, pixelH)
        inputQueue.execute { shell.call { it.resizeDisplay(displayId, pixelW, pixelH, DPI) } }
    }

    /** Closest size within limits (meters). */
    fun clampMeters(m: Float) = pixelsFor(m) * METERS_PER_PX * size

    private fun pixelsFor(m: Float) = ((m / (METERS_PER_PX * size)).toInt().coerceIn(MIN_PX, MAX_PX) / 2) * 2

    private var downTime = 0L
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var deadZone = 26f

    init {
        texture.setDefaultBufferSize(pixelW, pixelH)
        texture.setOnFrameAvailableListener { frameReady.set(true) }
    }

    fun updateTexture() {
        if (frameReady.getAndSet(false)) {
            texture.updateTexImage()
            texture.getTransformMatrix(texMatrix)
            hasFrame = true
        }
    }

    /** The window follows the app's requested orientation; rate-limited so it doesn't flip back and forth. */
    fun flip(force: Boolean): Boolean {
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastFlip < 1200) return false
        lastFlip = now
        pixelW = pixelH.also { pixelH = pixelW }
        texture.setDefaultBufferSize(pixelW, pixelH)
        inputQueue.execute { shell.call { it.resizeDisplay(displayId, pixelW, pixelH, DPI) } }
        return true
    }

    /** u,v: 0..1 inside the window, from the top-left corner. */
    fun touchDown(u: Float, v: Float, hand: Boolean) {
        deadZone = if (hand) 20f else 12f
        downTime = SystemClock.uptimeMillis()
        startX = u * pixelW
        startY = v * pixelH
        dragging = false
        send(MotionEvent.ACTION_DOWN, startX, startY)
    }

    fun touchMove(u: Float, v: Float) {
        val x = u * pixelW
        val y = v * pixelH
        // Natural head jitter must not turn a tap into a scroll.
        if (!dragging) {
            if (hypot(x - startX, y - startY) < deadZone) return
            dragging = true
        }
        send(MotionEvent.ACTION_MOVE, x, y)
        lastX = x
        lastY = y
    }

    private var lastX = 0f
    private var lastY = 0f

    fun touchUp() = if (dragging) send(MotionEvent.ACTION_UP, lastX, lastY) else send(MotionEvent.ACTION_UP, startX, startY)

    private fun send(action: Int, x: Float, y: Float) {
        val px = x.coerceIn(0f, pixelW - 1f)
        val py = y.coerceIn(0f, pixelH - 1f)
        val time = downTime
        inputQueue.execute { shell.call { it.touch(displayId, action, px, py, time) } }
    }

    fun scroll(u: Float, v: Float, h: Float, amount: Float) {
        val x = u * pixelW
        val y = v * pixelH
        inputQueue.execute { shell.call { it.scroll(displayId, x, y, h, amount) } }
    }

    fun releaseTexture() {
        inputQueue.shutdown()
        surface.release()
        texture.release()
        Gl.delete(tex)
    }

    companion object {
        const val LONG = 1200
        const val SHORT = 720
        const val DPI = 270
        const val METERS_PER_PX = 0.00132f
        const val MIN_PX = 400
        const val MAX_PX = 2000
    }
}
