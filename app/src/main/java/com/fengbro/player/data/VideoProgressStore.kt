package com.fengbro.player.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.fengbro.player.core.store.VideoProgress
import java.security.MessageDigest

/** Shared by the player service and UI. apply() publishes in memory before writing to disk. */
class VideoProgressStore(private val storage: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("video_progress", Context.MODE_PRIVATE))

    fun key(source: String): String {
        val uri = Uri.parse(source)
        val parts = uri.pathSegments
        // Match the system document picker, MediaStore, and folder selections without using filenames.
        val identity = when {
            uri.authority == "media" && parts.size == 4 &&
                parts[0] in listOf("external", "external_primary") && parts[1] == "video" && parts[2] == "media" ->
                "video:${parts.last()}"
            uri.scheme == "content" && "document" in parts -> {
                val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                when {
                    id == null -> source
                    uri.authority == "com.android.providers.media.documents" && id.startsWith("video:") -> id
                    else -> "${uri.authority}/document/$id"
                }
            }
            else -> source
        }
        // Do not duplicate file paths or signed stream URLs in the progress store.
        return android.util.Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()), android.util.Base64.NO_WRAP,
        )
    }

    fun read(key: String): VideoProgress? {
        val values = storage.getString(key, null)?.split(',') ?: return null
        return VideoProgress.at(
            values.getOrNull(0)?.toLongOrNull() ?: return null,
            values.getOrNull(1)?.toLongOrNull() ?: return null,
        )
    }

    fun save(key: String, point: VideoProgress?) {
        if (point == null) {
            if (storage.contains(key)) storage.edit().remove(key).apply()
            return
        }
        val edit = storage.edit()
        if (!storage.contains(key)) {
            val entries = storage.all
            if (entries.size >= 300) {
                entries.minByOrNull { it.value.toString().substringAfterLast(',').toLongOrNull() ?: 0L }
                    ?.let { edit.remove(it.key) }
            }
        }
        edit.putString(key, "${point.positionMs},${point.durationMs},${System.currentTimeMillis()}").apply()
    }

    fun clear() = storage.edit().clear().apply()
}
