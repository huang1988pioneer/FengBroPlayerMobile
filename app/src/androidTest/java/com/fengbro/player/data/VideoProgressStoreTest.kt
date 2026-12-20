package com.fengbro.player.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fengbro.player.core.store.VideoProgress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoProgressStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("test_progress", Context.MODE_PRIVATE)
    private val store = VideoProgressStore(prefs)

    @After fun clear() = store.clear()

    @Test fun reopenFromDifferentMediaProviders() {
        val key = store.key("content://media/external/video/media/34")
        val point = VideoProgress.at(52_111, 300_000)
        store.save(key, point)
        val reopened = VideoProgressStore(prefs)
        assertEquals(point, reopened.read(reopened.key("content://media/external_primary/video/media/34")))
        assertEquals(point, reopened.read(reopened.key("content://com.android.providers.media.documents/document/video%3A34")))
        assertNull(reopened.read(reopened.key("content://media/external/video/media/35")))
    }

    @Test fun folderAndDocumentIdentifyTheSameFileButNotAnotherWithTheSameName() {
        val key = store.key("content://provider/tree/A/document/A%2Ffilm.mp4")
        assertEquals(key, store.key("content://provider/document/A%2Ffilm.mp4"))
        assertNotEquals(key, store.key("content://provider/document/B%2Ffilm.mp4"))
    }

    @Test fun independentVideoPositionsAndHistoryRemoval() {
        val a = store.key("https://example.com/one.mp4")
        val b = store.key("https://example.com/two.mp4")
        store.save(a, VideoProgress.at(2_000, 55_000))
        store.save(b, VideoProgress.at(3_000, 55_000))
        store.save(a, null)
        assertNull(store.read(a))
        assertEquals(3_000L, store.read(b)?.positionMs)
        store.clear()
        assertNull(store.read(b))
    }

    @Test fun updatingAnExistingVideoPreservesOtherEntriesAtTheLimit() {
        val edit = prefs.edit()
        for (i in 1..300) edit.putString("video-$i", "12000,60000,$i")
        edit.apply()
        val point = VideoProgress.at(22_000, 60_000)
        store.save("video-1", point)
        assertEquals(300, prefs.all.size)
        assertEquals(12_000L, store.read("video-2")?.positionMs)

        store.save("video-301", point)
        assertEquals(300, prefs.all.size)
        assertEquals(point, store.read("video-1"))
        assertNull(store.read("video-2"))
        assertEquals(point, store.read("video-301"))
    }

    @Test fun invalidOrCompletedRecordsDoNotPrompt() {
        for (value in listOf("", "1234", "unknown,90000,1", "120000,120000,2")) {
            prefs.edit().putString("bad", value).apply()
            assertNull(store.read("bad"))
        }
    }
}
