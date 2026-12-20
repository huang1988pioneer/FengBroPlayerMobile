package com.fengbro.player.core.store

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VideoProgressTest {
    @Test
    fun `keeps millisecond precision and displays the watched fraction`() {
        val point = requireNotNull(VideoProgress.at(61_234, 244_936))
        assertEquals(61_234L, point.positionMs)
        assertEquals(.25f, point.fraction)
    }

    @Test
    fun `opening and immediately leaving a video does not create a prompt`() {
        assertNull(VideoProgress.at(0, 120_000))
        assertNull(VideoProgress.at(999, 120_000))
        assertEquals(1_000L, VideoProgress.at(1_000, 120_000)?.positionMs)
    }

    @Test
    fun `invalid or completed positions are not resumable`() {
        assertNull(VideoProgress.at(21_000, 0))
        assertNull(VideoProgress.at(2_000, -1))
        assertNull(VideoProgress.at(118_000, 108_000))
        assertNull(VideoProgress.at(120_000, 120_000))
        assertNull(VideoProgress.at(119_300, 120_000))
    }

    @Test
    fun `short clips and long movies both retain meaningful progress`() {
        assertEquals(3_500L, VideoProgress.at(3_500, 4_000)?.positionMs)
        assertNull(VideoProgress.at(3_900, 4_000))
        assertEquals(7_198_000L, VideoProgress.at(7_198_000, 7_200_000)?.positionMs)
    }
}
