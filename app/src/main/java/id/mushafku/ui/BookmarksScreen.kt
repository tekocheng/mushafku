package id.mushafku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.BookmarkEntry
import id.mushafku.data.QariCatalog
import id.mushafku.data.normalizeKemenagArabic
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.CardShape
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PendingQariDelete(
    val qariId: String,
    val qariName: String,
    val fileCount: Int,
    val totalBytes: Long,
)

@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntry>,
    downloader: AudioDownloader,
    selectedQariId: String,
    audioRevision: Int,
    onOpenBookmark: (BookmarkEntry) -> Unit,
    onRemoveBookmark: (BookmarkEntry) -> Unit,
    onDeleteQariAudio: (String) -> Unit,
    onBrowseSurahs: () -> Unit = {},
    bottomClearance: Dp = floatingBarBottomSpace(),
    listState: LazyListState = rememberLazyListState(),
) {
    val extra = LocalExtraColors.current
    var qariStats by remember { mutableStateOf<Map<String, Pair<Int, Long>>?>(null) }
    var pendingDeleteQari by remember { mutableStateOf<PendingQariDelete?>(null) }

    LaunchedEffect(audioRevision, downloader) {
        qariStats = withContext(Dispatchers.IO) {
            QariCatalog.all.associate { it.id to downloader.statsForQari(it.id) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomClearance,
        ),
    ) {
        item(key = "header") {
            Column {
                Text("Simpan", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Bookmark ayat dan file murottal offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Text("Bookmark Ayat", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
            }
        }

        if (bookmarks.isEmpty()) {
            item(key = "bookmarks_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = CardShape,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Belum ada bookmark. Ketuk ikon bookmark pada ayat untuk menyimpan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onBrowseSurahs) {
                            Text("Buka Daftar Surat")
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = bookmarks,
                key = { _, bm -> "bm:${bm.surah}:${bm.ayat}" },
            ) { idx, bm ->
                val shape = when {
                    bookmarks.size == 1 -> CardShape
                    idx == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                    idx == bookmarks.lastIndex -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = shape,
                ) {
                    Column {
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
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        normalizeKemenagArabic(bm.previewArab),
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = AmiriFontFamily,
                                            fontSize = 18.sp,
                                            lineHeight = 32.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Right,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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

        item(key = "audio_section") {
            Column {
                Spacer(Modifier.height(20.dp))
                Text("Audio Offline per Qari", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = CardShape,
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            qari.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (qari.id == selectedQariId) {
                                            Text(
                                                "(aktif)",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    if (qariStats == null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(top = 2.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.5.dp,
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "Menghitung...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    } else {
                                        Text(
                                            if (count == 0) "Belum ada audio diunduh"
                                            else "$count file · ${AudioDownloader.formatBytes(bytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (count > 0) {
                                    IconButton(
                                        onClick = {
                                            pendingDeleteQari = PendingQariDelete(qari.id, qari.name, count, bytes)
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
            }
        }
    }

    val confirmTarget = pendingDeleteQari
    if (confirmTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteQari = null },
            title = { Text("Hapus audio ${confirmTarget.qariName}?") },
            text = {
                Text(
                    "Menghapus ${confirmTarget.fileCount} file (${AudioDownloader.formatBytes(confirmTarget.totalBytes)}) dari penyimpanan offline.",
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
                        onDeleteQariAudio(confirmTarget.qariId)
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
