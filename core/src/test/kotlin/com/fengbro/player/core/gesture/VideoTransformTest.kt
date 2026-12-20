package com.fengbro.player.core.gesture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VideoTransformTest {
    private val wide = VideoFrame(1200, 800, 1200, 600)

    @Test
    fun `zoom preserves the point between fingers while allowing simultaneous pan`() {
        val zoom = VideoTransform().transform(wide, 2f, 850f, 300f, 50f, 20f)
        assertEquals(2f, zoom.scale)
        assertEquals(-200f, zoom.translationX(wide), .001f)
        assertEquals(120f, zoom.translationY(wide), .001f)
    }

    @Test
    fun `drag stops at the visible edges and cannot reveal new black space`() {
        val zoom = VideoTransform().transform(wide, 2f, 600f, 400f, 0f, 0f)
        val moved = zoom.transform(wide, 1f, 0f, 0f, -800f, 600f)
        assertEquals(-600f, moved.translationX(wide))
        assertEquals(200f, moved.translationY(wide))
        val reverse = moved.transform(wide, 1f, 0f, 0f, 25f, -20f)
        assertEquals(-575f, reverse.translationX(wide), .001f)
        assertEquals(180f, reverse.translationY(wide), .001f)
    }

    @Test
    fun `letterboxed image stays centered on the short axis`() {
        val phone = VideoFrame(600, 1200, 600, 300)
        val zoom = VideoTransform().transform(phone, 2f, 300f, 500f, 60f, 400f)
        assertEquals(60f, zoom.translationX(phone), .001f)
        assertEquals(0f, zoom.translationY(phone), .001f)
    }

    @Test
    fun `pan scales and clamps when orientation changes`() {
        val zoom = VideoTransform().transform(wide, 2f, 600f, 400f, 300f, 150f)
        val portrait = VideoFrame(800, 1200, 800, 400)
        assertEquals(200f, zoom.translationX(portrait), .001f)
        assertEquals(0f, zoom.translationY(portrait), .001f)
        assertEquals(150f, zoom.translationY(wide), .001f)
    }

    @Test
    fun `zoom is capped and pinching back to original clears pan even in fill mode`() {
        val fill = VideoFrame(1000, 800, 1600, 800)
        val zoom = VideoTransform().transform(fill, 6f, 100f, 300f, 400f, 0f)
        assertEquals(4f, zoom.scale)
        assertEquals(VideoTransform(), zoom.transform(fill, .2f, 300f, 100f, 500f, 400f))
        assertEquals(VideoTransform(), VideoTransform().transform(fill, 1f, 0f, 0f, 200f, 0f))
    }

    @Test
    fun `unmeasured frames and invalid scale factors are ignored`() {
        val initial = VideoTransform()
        assertEquals(initial, initial.transform(wide.copy(videoWidth = 0), 2f, 1f, 1f, 0f, 0f))
        assertEquals(initial, initial.transform(wide, Float.NaN, 1f, 1f, 0f, 0f))
    }
}
