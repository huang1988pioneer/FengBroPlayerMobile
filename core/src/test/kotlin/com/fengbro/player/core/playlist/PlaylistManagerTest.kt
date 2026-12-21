package com.fengbro.player.core.playlist

import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.core.model.MediaKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaylistManagerTest {
    @Test
    fun `queueing a new stream makes it reachable after folder playback`() {
        val manager = PlaylistManager()
        val clip = PlaylistManager.fromLocalPath("/folder/clip.mp4")!!
        manager.prioritize(listOf(clip))
        val url = "https://example.com/live.m3u8"
        val queued = manager.addNetworkUrl(url, playImmediately = false)
        val stream = requireNotNull(queued.item)
        assertNull(queued.shouldSelect)
        assertEquals(stream, manager.findPlayable(0, 1))

        manager.prioritize(listOf(clip))
        assertTrue(manager.addNetworkUrl(url, playImmediately = false).alreadyExisted)
        assertEquals(clip, manager.findPlayable(0, 1))
        assertEquals(2, manager.size)
    }

    @Test
    fun `enqueueing a duplicate preserves folder playback until a new item is added`() {
        val manager = PlaylistManager()
        val first = PlaylistManager.fromLocalPath("/folder/a.mp4")!!
        val last = PlaylistManager.fromLocalPath("/folder/b.mp4")!!
        val other = PlaylistManager.fromLocalPath("/other/c.mp4")!!
        manager.add(other)
        manager.prioritize(listOf(first, last))

        val duplicate = manager.importPrepared(listOf(first.copy(id = "scan")), selectFirst = false)
        assertEquals(0, duplicate.added)
        assertNull(duplicate.shouldSelect)
        assertEquals("已在播放清單中", duplicate.statusMessage)
        assertEquals(first, manager.findPlayable(1, 1))
        assertEquals(last, manager.findPlayable(0, -1))

        val extra = PlaylistManager.fromLocalPath("/other/d.mp4")!!
        manager.importPrepared(listOf(first, extra), selectFirst = false)
        assertEquals(other, manager.findPlayable(1, 1))
        assertEquals(extra, manager.findPlayable(0, -1))
    }

    @Test
    fun `document ids that differ by case select distinct videos`() {
        val manager = PlaylistManager()
        val first = PlaylistManager.fromLocalPath("content://example.com/document/Clip.mp4")!!
        val second = PlaylistManager.fromLocalPath("content://example.com/document/clip.mp4")!!
        manager.importPrepared(listOf(first, second), selectFirst = true)
        assertEquals(2, manager.size)
        assertEquals(second, manager.findByIdentity(filePath = second.filePath))
        val repeated = manager.importPrepared(listOf(second), selectFirst = true)
        assertEquals(0, repeated.added)
        assertEquals(second, repeated.shouldSelect)
    }

    @Test
    fun `stream paths and query values preserve case while host names ignore it`() {
        val manager = PlaylistManager()
        fun enqueue(url: String) = manager.addNetworkUrl(url, playImmediately = false)
        val first = enqueue("https://example.com/Clip.mp4?id=A")
        assertEquals(false, enqueue("https://example.com/clip.mp4?id=A").alreadyExisted)
        assertEquals(false, enqueue("https://example.com/Clip.mp4?id=a").alreadyExisted)
        assertEquals(first.item, enqueue("https://EXAMPLE.com/Clip.mp4?id=A").item)
        assertEquals(3, manager.size)
    }

    @Test
    fun `clearing a folder releases its playback scope when reopening all videos`() {
        val manager = PlaylistManager()
        val a = PlaylistManager.fromLocalPath("/one/a.mp4")!!
        val b = PlaylistManager.fromLocalPath("/two/b.mp4")!!
        manager.add(b)
        manager.prioritize(listOf(a))
        assertEquals(a, manager.findPlayable(0, 1))
        manager.clear()
        assertNull(manager.firstPlayable())
        assertNull(manager.findPlayable(0, -1))
        manager.add(a)
        manager.add(b)
        assertEquals(b, manager.findPlayable(0, 1))
    }

    @Test
    fun `playing a visible collection keeps queued metadata and does not duplicate files`() {
        val manager = PlaylistManager()
        val a = PlaylistManager.fromLocalPath("/old/a.mp3")!!
        val b = PlaylistManager.fromLocalPath("/new/b.mp3")!!
        val c = PlaylistManager.fromLocalPath("/new/c.mp3")!!
        manager.add(a)
        manager.add(c)
        manager.prioritize(listOf(c.copy(id = "scan"), b, b))
        assertEquals(listOf(c, b, a), manager.snapshot)
        assertEquals(listOf(1, 2, 3), manager.snapshot.map { it.index })
        assertEquals(c, manager.findPlayable(1, 1))
        assertEquals(b, manager.findPlayable(0, -1))
        assertEquals(b, manager.findPlayable(0, 1, shuffle = true))
        manager.endCollection()
        assertEquals(a, manager.findPlayable(1, 1))
    }

    @Test
    fun `import only auto-selects first new playable item`() {
        val manager = PlaylistManager()
        val first = PlaylistManager.fromLocalPath("/music/a.mp3")!!
        val second = PlaylistManager.fromLocalPath("/video/b.mp4")!!
        val result = manager.importPrepared(listOf(first, second), selectFirst = true)
        assertEquals(2, result.added)
        assertEquals(first.title, result.shouldSelect?.title)
        assertEquals(2, manager.size)
        assertEquals(1, manager.snapshot[0].index)
        assertEquals(2, manager.snapshot[1].index)
    }

    @Test
    fun `reopening existing path selects it instead of duplicating`() {
        val manager = PlaylistManager()
        val item = PlaylistManager.fromLocalPath("/music/a.mp3")!!
        manager.importPrepared(listOf(item), selectFirst = true)
        val again = PlaylistManager.fromLocalPath("/music/a.mp3")!!
        val result = manager.importPrepared(listOf(again), selectFirst = true)
        assertEquals(0, result.added)
        assertEquals(1, manager.size)
        assertEquals(item.id, result.shouldSelect?.id)
    }

    @Test
    fun `next and previous skip unplayable demo rows`() {
        val manager = PlaylistManager()
        val demo = MediaItem(index = 1, title = "demo", kind = MediaKind.Audio)
        val playable = PlaylistManager.fromLocalPath("/music/a.mp3")!!
        manager.add(demo)
        manager.add(playable)
        val next = manager.findPlayable(fromIndex = 0, direction = 1)
        assertEquals(playable.id, next?.id)
        val prev = manager.findPlayable(fromIndex = 1, direction = -1)
        assertEquals(playable.id, prev?.id)
    }

    @Test
    fun `network url is prepended when playing immediately`() {
        val manager = PlaylistManager()
        manager.add(PlaylistManager.fromLocalPath("/music/a.mp3")!!)
        val result = manager.addNetworkUrl("youtu.be/abc123", playImmediately = true)
        assertEquals("https://youtu.be/abc123", result.normalizedUrl)
        assertEquals(MediaKind.Video, result.item?.kind)
        assertEquals(result.item?.id, manager.snapshot.first().id)
        assertTrue(result.item?.title?.contains("YouTube") == true)
    }

    @Test
    fun `invalid network url is rejected`() {
        val manager = PlaylistManager()
        val result = manager.addNetworkUrl("not a url with spaces", playImmediately = true)
        assertNull(result.item)
        assertTrue(result.statusMessage.contains("有效"))
    }
}
