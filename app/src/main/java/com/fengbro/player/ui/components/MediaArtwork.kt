package com.fengbro.player.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.core.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbnails = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

@Composable
fun MediaArtwork(item: MediaItem, modifier: Modifier) {
    val context = LocalContext.current
    val key = item.identityKey
    val video = item.kind == MediaKind.Video
    val image by produceState(thumbnails.get(key), key, item.coverArt) {
        value = thumbnails.get(key)
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = item.coverArt
                val uri = item.filePath?.let(Uri::parse)
                if (bytes != null) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    options.inJustDecodeBounds = false
                    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 576) {
                        options.inSampleSize *= 2
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                } else if (Build.VERSION.SDK_INT >= 29 && uri?.scheme == "content") {
                    context.contentResolver.loadThumbnail(uri, Size(288, 180), null)
                } else null
            }.getOrNull()?.also { thumbnails.put(key, it) }
        }
    }
    val tint = if (video) Color(0xFF2575CD) else Color(0xFF8855CA)
    Box(modifier.background(if (video) Color(0xFFDAEDFF) else Color(0xFFECE4FA)), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(if (video) Icons.Filled.Movie else Icons.Filled.MusicNote, null, Modifier.size(26.dp), tint)
    }
}

fun shareMedia(context: Context, item: MediaItem) {
    val share = Intent(Intent.ACTION_SEND)
    val uri = item.filePath?.let(Uri::parse)
    if (uri?.scheme == "content") {
        share.type = if (item.kind == MediaKind.Video) "video/*" else "audio/*"
        share.clipData = ClipData.newRawUri(item.title, uri)
        share.putExtra(Intent.EXTRA_STREAM, uri)
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else if (item.sourceUrl != null) {
        share.type = "text/plain"
        share.putExtra(Intent.EXTRA_TEXT, item.sourceUrl)
    } else {
        Toast.makeText(context, "請重新選取要分享的檔案", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching { context.startActivity(Intent.createChooser(share, "分享媒體")) }
        .onFailure { Toast.makeText(context, "無法分享，請重新選取檔案", Toast.LENGTH_SHORT).show() }
}
