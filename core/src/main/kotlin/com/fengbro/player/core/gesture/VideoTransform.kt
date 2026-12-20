package com.fengbro.player.core.gesture

/** Measured video surface (after fit/fill) and its visible window, in pixels. */
data class VideoFrame(
    val width: Int,
    val height: Int,
    val videoWidth: Int,
    val videoHeight: Int,
)

/** Store the pan as a fraction of the image so the same subject stays in view on rotation. */
data class VideoTransform private constructor(
    val scale: Float,
    private val xFraction: Float,
    private val yFraction: Float,
) {
    constructor() : this(1f, 0f, 0f)

    fun translationX(frame: VideoFrame) = bounded(xFraction * frame.videoWidth * scale,
        frame.videoWidth * scale, frame.width)

    fun translationY(frame: VideoFrame) = bounded(yFraction * frame.videoHeight * scale,
        frame.videoHeight * scale, frame.height)

    /** The focus is the previous finger midpoint in window coordinates, before applying pan. */
    fun transform(
        frame: VideoFrame,
        factor: Float,
        focusX: Float,
        focusY: Float,
        panX: Float,
        panY: Float,
    ): VideoTransform {
        if (frame.width <= 0 || frame.height <= 0 || frame.videoWidth <= 0 || frame.videoHeight <= 0 ||
            !factor.isFinite() || factor <= 0f) return this
        val next = (scale * factor).coerceIn(1f, MAX_SCALE)
        if (next == 1f) return VideoTransform()
        val ratio = next / scale
        val x = translationX(frame) * ratio + (focusX - frame.width / 2f) * (1f - ratio) + panX
        val y = translationY(frame) * ratio + (focusY - frame.height / 2f) * (1f - ratio) + panY
        val w = frame.videoWidth * next
        val h = frame.videoHeight * next
        return VideoTransform(next, bounded(x, w, frame.width) / w, bounded(y, h, frame.height) / h)
    }

    private fun bounded(value: Float, content: Float, viewport: Int): Float {
        val limit = ((content - viewport) / 2f).coerceAtLeast(0f)
        return value.coerceIn(-limit, limit)
    }

    companion object {
        const val MAX_SCALE = 4f
    }
}
