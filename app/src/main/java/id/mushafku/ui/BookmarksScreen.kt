package id.mushafku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.BookmarkEntry
import id.mushafku.data.QariCatalog
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntry>,
    downloader: AudioDownloader,
    selectedQariId: String,
    audioRevision: Int,
    onOpenBookmark: (BookmarkEntry) -> Unit,
    onRemoveBookmark: (BookmarkEntry) -> Unit,
    onDeleteQariAudio: (String) -> Unit,
) {
    val extra = LocalExtraColors.current
    var qariStats by remember { mutableStateOf<Map<String, Pair<Int, Long>>?>(null) }
    var pendingDeleteQari by remember { mutableStateOf<Triple<String, String, Pair<Int, Long>>?>(null) }

    LaunchedEffect(audioRevision, downloader) {
        qariStats = withContext(Dispatchers.IO) {
            QariCatalog.all.associate { it.id to downloader.statsForQari(it.id) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Simpan", style = MaterialTheme.typography.titleLarge)
        Text(
            "Bookmark ayat dan file murottal offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Text("Bookmark Ayat", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            if (bookmarks.isEmpty()) {
                Text(
                    "Belum ada bookmark. Ketuk ikon bookmark pada ayat untuk menyimpan.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    bookmarks.forEachIndexed { idx, bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenBookmark(bm) }
                                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${bm.surahName} · Ayat ${bm.ayat}",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    bm.previewArab.replace("\u08D6", "ع"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onRemoveBookmark(bm) }) {
                                Icon(
                                    painterResource(R.drawable.ic_trash),
                                    contentDescription = "Hapus bookmark ${bm.surahName} ayat ${bm.ayat}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (idx < bookmarks.lastIndex) HorizontalDivider(color = extra.divider)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Audio Offline per Qari", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Column {
                QariCatalog.all.forEachIndexed { idx, qari ->
                    val stats = qariStats?.get(qari.id)
                    val count = stats?.first ?: 0
                    val bytes = stats?.second ?: 0L
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (qari.id == selectedQariId) "${qari.name} (aktif)" else qari.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when {
                                    qariStats == null -> "Menghitung..."
                                    count == 0 -> "Belum ada audio diunduh"
                                    else -> "$count file · ${AudioDownloader.formatBytes(bytes)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (count > 0) {
                            IconButton(
                                onClick = {
                                    pendingDeleteQari = Triple(qari.id, qari.name, count to bytes)
                                },
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_trash),
                                    contentDescription = "Hapus semua audio ${qari.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (idx < QariCatalog.all.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
        Spacer(Modifier.height(floatingBarBottomSpace()))
    }

    val confirmTarget = pendingDeleteQari
    if (confirmTarget != null) {
        val (qariId, qariName, stats) = confirmTarget
        AlertDialog(
            onDismissRequest = { pendingDeleteQari = null },
            title = { Text("Hapus audio $qariName?") },
            text = {
                Text(
                    "Menghapus ${stats.first} file (${AudioDownloader.formatBytes(stats.second)}) dari penyimpanan offline.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteQari = null }) { Text("Batal") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteQari = null
                        onDeleteQariAudio(qariId)
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
