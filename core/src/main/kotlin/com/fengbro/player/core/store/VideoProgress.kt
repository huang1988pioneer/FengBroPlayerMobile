package com.fengbro.player.core.store

/** Only an unfinished, seekable video has a meaningful resume point. */
data class VideoProgress private constructor(val positionMs: Long, val durationMs: Long) {
    val fraction: Float get() = positionMs.toFloat() / durationMs

    companion object {
        fun at(positionMs: Long, durationMs: Long): VideoProgress? {
            if (positionMs < 1_000 || durationMs <= positionMs) return null
            // Avoid prompting to play a final fraction of a second. Keep short clips useful.
            val tail = minOf(1_000L, durationMs / 20)
            if (durationMs - positionMs <= tail) return null
            return VideoProgress(positionMs, durationMs)
        }
    }
}
