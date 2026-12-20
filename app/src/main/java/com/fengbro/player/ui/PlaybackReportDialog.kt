package com.fengbro.player.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.playback.PlaybackDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PlaybackReportDialog(item: MediaItem?, player: Player?, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolver = context.contentResolver
    val source by produceState("讀取中…", item?.filePath) {
        val path = item?.filePath
        value = if (path == null) "無本機檔案" else withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(path)
                val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                    if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
                }
                val mime = resolver.getType(uri)?.takeIf { it.matches(Regex("[a-zA-Z0-9.+/-]+")) }
                "檔案  ${size ?: "未知"} bytes / ${mime ?: "未知"}"
            }.getOrDefault("無法讀取檔案資訊")
        }
    }
    val status by produceState(PlaybackDiagnostics.report(player), player) {
        while (true) {
            value = PlaybackDiagnostics.report(player)
            delay(500)
        }
    }
    val report = "$source\n$status"
    var snapshot by rememberSaveable { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(snapshot) }
                }.isSuccess
            }
            Toast.makeText(context, if (ok) "已匯出" else "匯出失敗", Toast.LENGTH_SHORT).show()
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("播放診斷") },
        text = {
            Text("${item?.displayName.orEmpty()}\n檔名和路徑不會列入報告\n\n$report",
                modifier = Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("關閉") } },
        confirmButton = {
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("播放診斷", report))
                Toast.makeText(context, "已複製報告", Toast.LENGTH_SHORT).show()
            }) { Text("複製") }
            TextButton(onClick = {
                snapshot = report
                export.launch("FengBro-diagnostics.txt")
            }) { Text("匯出") }
        },
    )
}
