package com.fengbro.player.playback

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Player
import com.fengbro.player.core.store.VideoProgress
import com.fengbro.player.data.VideoProgressStore

/** Follow the service player, including playback from notifications and picture-in-picture. */
internal class VideoProgressTracker(
    private val player: Player,
    private val store: VideoProgressStore,
) : Player.Listener {
    private val handler = Handler(player.applicationLooper)
    private var key: String? = null
    private var seekableVideo = false
    private val checkpoint = object : Runnable {
        override fun run() {
            if (!player.isPlaying || !seekableVideo) return
            save()
            handler.postDelayed(this, 3_000)
        }
    }

    init { player.addListener(this) }

    fun beforeChange() {
        save()
        key = null
        seekableVideo = false
        handler.removeCallbacks(checkpoint)
    }

    fun begin(source: String) {
        key = store.key(source)
    }

    fun save() {
        val id = key ?: return
        if (!seekableVideo || player.duration <= 0 || player.currentMediaItem == null) return
        val point = if (player.playbackState == Player.STATE_ENDED) null
            else VideoProgress.at(player.currentPosition, player.duration)
        store.save(id, point)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val id = key ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            store.save(id, null)
            seekableVideo = false
            handler.removeCallbacks(checkpoint)
            return
        }
        if (player.playbackState == Player.STATE_READY) {
            seekableVideo = player.isCurrentMediaItemSeekable && !player.isCurrentMediaItemLive &&
                player.duration > 0 && player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
        }
        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_TRACKS_CHANGED)) {
            handler.removeCallbacks(checkpoint)
            if (seekableVideo && player.isPlaying) handler.postDelayed(checkpoint, 3_000)
            save()
        }
    }

    fun release() {
        beforeChange()
        player.removeListener(this)
    }
}
