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
    private var previousGap = Float.NaN
    private var previousTimeNs = 0L
    private var closingVelocity = 0f

    /**
     * Gap is thumb-to-index distance divided by palm size. A short velocity prediction
     * anticipates a closing pinch, while separate press/release thresholds provide hysteresis.
     */
    fun update(tips: FloatArray, gap: Float, depth: Float, palm: Float = 0f) {
        missing = 0
        seen = true
        val normalizedGap = gap.coerceIn(0f, 1.5f)
        val now = System.nanoTime()

        if (previousTimeNs != 0L && !previousGap.isNaN()) {
            val dt = ((now - previousTimeNs) / 1_000_000_000f).coerceIn(1f / 120f, 0.12f)
            // Negative velocity means the thumb and index finger are moving together.
            val measuredVelocity = ((normalizedGap - previousGap) / dt).coerceIn(-4f, 4f)
            closingVelocity += (measuredVelocity - closingVelocity) * 0.42f
        } else {
            closingVelocity = 0f
        }
        previousGap = normalizedGap
        previousTimeNs = now

        // Match the reference's "soon" prediction: only predict when already near the pinch zone.
        val predictedGap = if (normalizedGap < PINCH_GAP + PREDICTION_WINDOW) {
            (normalizedGap + closingVelocity * PREDICTION_SECONDS).coerceAtLeast(0f)
        } else normalizedGap

        val closeness = ((RELEASE_GAP - normalizedGap) / (RELEASE_GAP - PINCH_GAP)).coerceIn(0f, 1f)
        sink.onHand(tips, closeness, depth, palm)

        if (!down) {
            closedFrames = if (predictedGap <= PINCH_GAP) closedFrames + 1 else 0
            if (closedFrames >= PRESS_FRAMES) {
                down = true
                openFrames = 0
                sink.onPinchDown()
            }
        } else {
            // Do not release on a transient tracking spike: require a clearly open pinch
            // for several consecutive frames, as in the reference video.
            openFrames = if (normalizedGap >= RELEASE_GAP) openFrames + 1 else 0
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
        previousGap = Float.NaN
        previousTimeNs = 0L
        closingVelocity = 0f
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
        const val PINCH_GAP = 0.28f
        const val RELEASE_GAP = 0.80f
        const val PREDICTION_WINDOW = 0.16f
        const val PREDICTION_SECONDS = 0.04f
        const val PRESS_FRAMES = 2
        const val RELEASE_FRAMES = 3
    }
}
