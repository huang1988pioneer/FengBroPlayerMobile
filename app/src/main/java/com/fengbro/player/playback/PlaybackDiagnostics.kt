package com.fengbro.player.playback

import android.os.Build
import android.os.SystemClock
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.fengbro.player.BuildConfig

/** Main thread only. Never store paths, URLs, raw exception messages or artwork. */
internal object PlaybackDiagnostics {
    private val events = ArrayDeque<String>()
    var decoder = "—"
    var audio = "—"
    var error = "—"
    var focus = "尚未收到事件"

    fun record(message: String) {
        if (events.size >= 100) events.removeFirst()
        events.addLast("${SystemClock.elapsedRealtime()} ms  $message")
    }

    fun failure(exception: PlaybackException) {
        val causes = generateSequence<Throwable>(exception) { it.cause }.take(6)
            .joinToString(" → ") { it.javaClass.simpleName }
        error = "${exception.errorCodeName} (${exception.errorCode}) $causes"
        record(error)
    }

    fun report(player: Player?): String = buildString {
        appendLine("鋒兄播放器 ${BuildConfig.VERSION_NAME}  ${Build.MODEL} / Android ${Build.VERSION.RELEASE}")
        appendLine("MediaController  " + if (player == null) "未連線" else "已連線")
        if (player != null) {
            appendLine("狀態  ${stateName(player.playbackState)}")
            appendLine("playWhenReady=${player.playWhenReady}  isPlaying=${player.isPlaying}")
            appendLine("suppression=${player.playbackSuppressionReason}  音量=${player.volume}")
            appendLine("位置 / 長度 / 緩衝 (ms)")
            appendLine("${player.currentPosition} / ${player.duration.takeIf { it >= 0 } ?: "未知"} / ${player.bufferedPosition}")
        }
        appendLine("音訊焦點  $focus")
        appendLine("音軌  $audio")
        appendLine("解碼器  $decoder")
        appendLine("最近錯誤  $error")
        appendLine("事件（開機後毫秒）")
        events.reversed().forEach { appendLine(it) }
    }

    fun stateName(state: Int) = when (state) {
        Player.STATE_READY -> "READY"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_ENDED -> "ENDED"
        else -> "IDLE"
    }
}
