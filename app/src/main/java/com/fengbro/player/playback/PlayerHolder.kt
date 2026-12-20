package com.fengbro.player.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.fengbro.player.core.model.ResolvedStream
import com.fengbro.player.data.VideoProgressStore
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

internal class PlayerHolder(context: Context) {
    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val httpFactory = OkHttpDataSource.Factory(httpClient)
        .setUserAgent(USER_AGENT)

    private val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
    private val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

    // Goldfish may return black textures for AVC on the arm64 emulator.
    // Keep all device codecs in their platform order, with Goldfish AVC last.
    private val renderers = DefaultRenderersFactory(appContext).setMediaCodecSelector { mime, secure, tunneled ->
        val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneled)
        if (mime == MimeTypes.VIDEO_H264 && !secure && !tunneled) {
            codecs.sortedBy { it.name == "c2.goldfish.h264.decoder" }
        } else codecs
    }

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderers)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            playWhenReady = true
            volume = 1f
        }

    private val progress = VideoProgressTracker(exoPlayer, VideoProgressStore(appContext))
    val sessionPlayer = PlaylistAwarePlayer(exoPlayer)
    val player: Player get() = sessionPlayer

    val isPlaying: Boolean get() = exoPlayer.isPlaying
    val hasMedia: Boolean get() = exoPlayer.mediaItemCount > 0 && exoPlayer.currentMediaItem != null
    val length: Long get() = exoPlayer.duration.coerceAtLeast(0)
    val time: Long get() = exoPlayer.currentPosition.coerceAtLeast(0)

    var lastError: String? = null
        private set

    init {
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime, decoderName: String,
                initializedTimestampMs: Long, initializationDurationMs: Long,
            ) {
                PlaybackDiagnostics.decoder = decoderName
                PlaybackDiagnostics.record("音訊解碼器 $decoderName")
            }
        })
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                PlaybackDiagnostics.record("${PlaybackDiagnostics.stateName(playbackState)} @ ${exoPlayer.currentPosition} ms")
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                PlaybackDiagnostics.record("isPlaying=$isPlaying @ ${exoPlayer.currentPosition} ms")
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                PlaybackDiagnostics.focus = if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
                    "暫時失去焦點" else "未受焦點事件抑制"
                PlaybackDiagnostics.record("suppression=$playbackSuppressionReason")
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
                    PlaybackDiagnostics.focus = "失去焦點"
                PlaybackDiagnostics.record("playWhenReady=$playWhenReady reason=$reason")
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                val index = group?.let { (0 until it.length).firstOrNull(it::isTrackSelected) }
                val format = if (index != null) group.getTrackFormat(index) else null
                PlaybackDiagnostics.audio = format?.let {
                    "${it.sampleMimeType} / ${it.sampleRate} Hz / ${it.channelCount} 聲道"
                } ?: "—"
            }

            override fun onPlayerError(error: PlaybackException) {
                PlaybackDiagnostics.failure(error)
                lastError = error.message ?: error.errorCodeName
            }
        })
    }

    fun playUri(
        uri: String,
        mimeType: String? = null,
        subtitleUri: String? = null,
        title: String? = null,
        artist: String? = null,
        artwork: ByteArray? = null,
        mediaId: String? = null,
        isVideo: Boolean = false,
        startMs: Long = 0,
    ) {
        progress.beforeChange()
        PlaybackDiagnostics.record("開始載入媒體")
        PlaybackDiagnostics.focus = "未收到焦點異常"
        lastError = null
        httpFactory.setDefaultRequestProperties(emptyMap())
        val builder = MediaItem.Builder().setUri(uri)
        if (!mediaId.isNullOrBlank()) builder.setMediaId(mediaId)
        if (!mimeType.isNullOrBlank()) builder.setMimeType(mimeType)
        builder.setMediaMetadata(buildMetadata(title, artist, artwork, isVideo))
        if (!subtitleUri.isNullOrBlank()) {
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUri))
                        .setMimeType(guessSubtitleMime(subtitleUri))
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        if (startMs > 0) exoPlayer.setMediaItem(builder.build(), startMs)
        else exoPlayer.setMediaItem(builder.build())
        progress.begin(uri)
        if (!subtitleUri.isNullOrBlank()) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setSelectUndeterminedTextLanguage(true)
                .build()
        }
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun playResolved(
        stream: ResolvedStream,
        preferVideo: Boolean,
        title: String? = null,
        artist: String? = null,
        startMs: Long = 0,
    ) {
        progress.beforeChange()
        PlaybackDiagnostics.record("開始載入媒體")
        PlaybackDiagnostics.focus = "未收到焦點異常"
        lastError = null
        val headers = mutableMapOf("User-Agent" to USER_AGENT)
        stream.referrer?.let { headers["Referer"] = it }
        httpFactory.setDefaultRequestProperties(headers)

        val displayTitle = title?.ifBlank { null } ?: stream.title
        val metadata = buildMetadata(displayTitle, artist ?: stream.uploader, artwork = null, isVideo = preferVideo && !stream.isAudioOnly)
        val videoUrl = stream.primaryUrl
        val audioUrl = stream.audioUrl
        if (!audioUrl.isNullOrBlank() && preferVideo && !stream.isAudioOnly) {
            val videoItem = MediaItem.Builder().setUri(videoUrl).setMediaMetadata(metadata).build()
            val audioItem = MediaItem.fromUri(audioUrl)
            val videoSource = mediaSourceFactory.createMediaSource(videoItem)
            val audioSource = mediaSourceFactory.createMediaSource(audioItem)
            val merged = MergingMediaSource(videoSource, audioSource)
            if (startMs > 0) exoPlayer.setMediaSource(merged, startMs) else exoPlayer.setMediaSource(merged)
        } else {
            val url = if (!preferVideo && !audioUrl.isNullOrBlank()) audioUrl else videoUrl
            val item = MediaItem.Builder().setUri(url).setMediaMetadata(metadata).build()
            if (startMs > 0) exoPlayer.setMediaItem(item, startMs) else exoPlayer.setMediaItem(item)
        }
        progress.begin(stream.pageUrl)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun saveProgress() = progress.save()

    fun pause() {
        exoPlayer.pause()
    }

    fun resume() {
        exoPlayer.play()
    }

    fun stop() {
        progress.beforeChange()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
    }

    fun togglePause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun setRate(rate: Float) {
        exoPlayer.setPlaybackSpeed(rate.coerceIn(0.25f, 4f))
    }

    var volume: Float
        get() = exoPlayer.volume
        set(value) {
            exoPlayer.volume = value.coerceIn(0f, 1f)
        }

    fun seekRatio(ratio: Double) {
        val duration = exoPlayer.duration
        if (duration > 0) {
            exoPlayer.seekTo((duration * ratio.coerceIn(0.0, 1.0)).roundToLong())
        }
    }

    fun seekBySeconds(seconds: Double) {
        val duration = exoPlayer.duration
        val next = (exoPlayer.currentPosition + (seconds * 1000).toLong())
        if (duration > 0) {
            exoPlayer.seekTo(next.coerceIn(0, duration))
        } else {
            exoPlayer.seekTo(next.coerceAtLeast(0))
        }
    }

    fun progressRatio(): Float {
        val duration = exoPlayer.duration
        if (duration <= 0) return 0f
        return (exoPlayer.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
    }

    fun release() {
        progress.release()
        sessionPlayer.onPlayNext = null
        sessionPlayer.onPlayPrevious = null
        exoPlayer.release()
    }

    private fun buildMetadata(
        title: String?,
        artist: String?,
        artwork: ByteArray?,
        isVideo: Boolean,
    ): MediaMetadata {
        val builder = MediaMetadata.Builder()
            .setTitle(title?.ifBlank { null } ?: appContext.getString(com.fengbro.player.R.string.app_name))
            .setArtist(artist?.ifBlank { null })
            .setAlbumTitle(appContext.getString(com.fengbro.player.R.string.app_name))
            .setIsPlayable(true)
            .setMediaType(
                if (isVideo) MediaMetadata.MEDIA_TYPE_VIDEO else MediaMetadata.MEDIA_TYPE_MUSIC,
            )
        if (artwork != null && artwork.size > 64) {
            builder.setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return builder.build()
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        fun guessSubtitleMime(path: String): String = when {
            path.endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
            path.endsWith(".ass", true) || path.endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}
