package com.fengbro.player.core.gesture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerGestureMathTest {
    @Test
    fun `tap zones split the stage into thirds`() {
        assertEquals(TapZone.Left, PlayerGestureMath.tapZone(10f, 300f))
        assertEquals(TapZone.Center, PlayerGestureMath.tapZone(150f, 300f))
        assertEquals(TapZone.Right, PlayerGestureMath.tapZone(290f, 300f))
        assertEquals(TapZone.Center, PlayerGestureMath.tapZone(0f, 0f))
    }

    @Test
    fun `horizontal drag is seek regardless of starting side`() {
        assertEquals(DragKind.Seek, PlayerGestureMath.classifyDrag(40f, 4f, 20f, 400f))
        assertEquals(DragKind.Seek, PlayerGestureMath.classifyDrag(-40f, 8f, 380f, 400f))
    }

    @Test
    fun `vertical drag is brightness on the left and volume on the right`() {
        assertEquals(DragKind.Brightness, PlayerGestureMath.classifyDrag(4f, -40f, 40f, 400f))
        assertEquals(DragKind.Volume, PlayerGestureMath.classifyDrag(4f, 40f, 360f, 400f))
    }

    @Test
    fun `short clips use proportional jumps relative to the initial position`() {
        assertEquals(45_000L, PlayerGestureMath.seekPositionMs(30_000, 100f, 400f, 60_000))
        assertEquals(15_000L, PlayerGestureMath.seekPositionMs(30_000, -100f, 400f, 60_000))
        assertEquals(30_000L, PlayerGestureMath.seekPositionMs(30_000, 0f, 400f, 60_000))
    }

    @Test
    fun `long movies allow fine scrubbing in either orientation`() {
        assertEquals(630_000L, PlayerGestureMath.seekPositionMs(600_000, 100f, 400f, 7_200_000))
        assertEquals(570_000L, PlayerGestureMath.seekPositionMs(600_000, -200f, 800f, 7_200_000))
        assertEquals(720_000L, PlayerGestureMath.seekPositionMs(600_000, 960f, 800f, 7_200_000))
    }

    @Test
    fun `preview respects endpoints and missing duration`() {
        assertEquals(0L, PlayerGestureMath.seekPositionMs(5_000, -200f, 400f, 60_000))
        assertEquals(60_000L, PlayerGestureMath.seekPositionMs(52_000, 200f, 400f, 60_000))
        assertEquals(5_000L, PlayerGestureMath.seekPositionMs(5_000, 200f, 400f, 0))
        assertEquals(5_000L, PlayerGestureMath.seekPositionMs(5_000, 200f, 0f, 60_000))
    }

    @Test
    fun `vertical direction uses the original side even near the middle`() {
        assertEquals(DragKind.Brightness, PlayerGestureMath.classifyDrag(8f, -48f, 199f, 400f))
        assertEquals(DragKind.Volume, PlayerGestureMath.classifyDrag(-8f, 48f, 200f, 400f))
    }

    @Test
    fun `volume can reach silence while brightness keeps a visible minimum`() {
        assertEquals(0f, PlayerGestureMath.level(.2f, 150f, 200f))
        assertEquals(.01f, PlayerGestureMath.level(.2f, 150f, 200f, .01f))
        assertEquals(1f, PlayerGestureMath.level(.7f, -100f, 200f))
        assertEquals(.75f, PlayerGestureMath.level(.5f, -65f, 400f), .001f)
        assertEquals(.25f, PlayerGestureMath.level(.5f, 65f, 400f), .001f)
        assertEquals(.5f, PlayerGestureMath.level(.5f, 65f, 0f))
    }

    @Test
    fun `upward swipe raises volume or brightness`() {
        val up = PlayerGestureMath.verticalAdjustment(-130f, 200f)
        val down = PlayerGestureMath.verticalAdjustment(130f, 200f)
        assertTrue(up > 0.9f)
        assertTrue(down < -0.9f)
    }

    @Test
    fun `signed seek labels stay compact`() {
        assertEquals("+0:10", PlayerGestureMath.formatSignedSeconds(10.2))
        assertEquals("-0:01", PlayerGestureMath.formatSignedSeconds(-0.5))
        assertEquals("-1:05", PlayerGestureMath.formatSignedSeconds(-65.0))
        assertEquals("+1:01:01", PlayerGestureMath.formatSignedSeconds(3661.0))
    }
}
