package com.fengbro.player.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import com.fengbro.player.core.media.MediaMetadata
import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.core.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class LibraryEntry(
    val item: MediaItem,
    val folder: String = "已開啟的檔案",
    val album: String = "未知專輯",
    val modified: Long = 0,
    val size: Long = 0,
    val durationMs: Long = 0,
)

object DeviceLibrary {
    fun permissions(video: Boolean): Array<String> = when {
        Build.VERSION.SDK_INT < 33 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        !video -> arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        else -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
    }

    fun allowed(context: Context, video: Boolean) = permissions(video).any {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    // Only query the requested media collection. SAF selections work without these permissions.
    suspend fun read(context: Context, video: Boolean): List<LibraryEntry> = withContext(Dispatchers.IO) {
        if (!allowed(context, video)) return@withContext emptyList()
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val path = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH
            else MediaStore.MediaColumns.DATA
        val columns = arrayOf("_id", "_display_name", "duration", "date_modified", "_size", path) +
            if (video) arrayOf("width", "height") else arrayOf("artist", "album", "title")
        val results = mutableListOf<LibraryEntry>()
        context.contentResolver.query(base, columns, null, null, null)?.use { cursor ->
            fun label(column: Int) = cursor.getString(column)?.takeUnless { it.isBlank() || it == "<unknown>" }
            while (cursor.moveToNext()) {
                ensureActive()
                val uri = ContentUris.withAppendedId(base, cursor.getLong(0)).toString()
                val name = label(1) ?: continue
                val duration = cursor.getLong(2)
                val location = label(5).orEmpty()
                val folder = if (Build.VERSION.SDK_INT >= 29) location.trimEnd('/')
                    else File(location).parent.orEmpty()
                val format = MediaMetadata.extensionLabel(name)
                val item = MediaItem(
                    id = uri, index = 0, kind = if (video) MediaKind.Video else MediaKind.Audio,
                    title = (if (video) null else label(8)) ?: MediaMetadata.displayStem(name),
                    subtitle = if (video) "本機影片 · $format" else label(6) ?: "未知演出者",
                    filePath = uri, displayName = name, format = format,
                    duration = MediaMetadata.formatDuration(duration),
                    videoWidth = if (video) cursor.getInt(6) else 0,
                    videoHeight = if (video) cursor.getInt(7) else 0,
                )
                results.add(LibraryEntry(item, folder.ifBlank { "內部儲存空間" },
                    if (video) "" else label(7) ?: "未知專輯", cursor.getLong(3), cursor.getLong(4), duration))
            }
        }
        results
    }
}
