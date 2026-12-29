package dev.kurucan.vision

/** Converts tracked hand motion into a stable pointer, pinch click, and pinch-drag input. */
class PinchDetector(private val sink: Sink) {
    interface Sink {
        fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float)
        fun onPinchDown()
        fun onPinchUp()
        fun onHandLost()
    }

    private var seen = false
    private var down = false
    private var closedFrames = 0
    private var openFrames = 0
    private var missing = 0

    /** Gap is thumb-to-index distance divided by palm size, so the thresholds adapt to hand size. */
    fun update(tips: FloatArray, gap: Float, depth: Float, palm: Float = 0f) {
        missing = 0
        seen = true
        val normalizedGap = gap.coerceIn(0f, 1.5f)
        val closeness = ((RELEASE_GAP - normalizedGap) / (RELEASE_GAP - PINCH_GAP)).coerceIn(0f, 1f)
        sink.onHand(tips, closeness, depth, palm)

        if (!down) {
            closedFrames = if (normalizedGap < PINCH_GAP) closedFrames + 1 else 0
            if (closedFrames >= PRESS_FRAMES) {
                down = true
                openFrames = 0
                sink.onPinchDown()
            }
        } else {
            openFrames = if (normalizedGap > RELEASE_GAP) openFrames + 1 else 0
            if (openFrames >= RELEASE_FRAMES) release()
        }
    }

    /** Brief tracking dropouts are tolerated; an active drag is never released on one bad frame. */
    fun lost() {
        if (seen && ++missing >= if (down) 15 else 8) reset()
    }

    fun reset() {
        release()
        if (seen) sink.onHandLost()
        seen = false
        missing = 0
        closedFrames = 0
        openFrames = 0
    }

    private fun release() {
        closedFrames = 0
        if (down) {
            down = false
            openFrames = 0
            sink.onPinchUp()
        }
    }

    private companion object {
        // Engage while the fingertips are still slightly apart. Keep the pinch held
        // through small tracking fluctuations and release only after a clear separation.
        const val PINCH_GAP = 0.36f
        const val RELEASE_GAP = 0.58f
        const val PRESS_FRAMES = 2
        const val RELEASE_FRAMES = 3
    }
}
