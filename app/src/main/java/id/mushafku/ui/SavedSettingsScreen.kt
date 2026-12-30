package id.mushafku.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.mushafku.BuildConfig
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.BookmarkEntry
import id.mushafku.data.FontSizePreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.LocalExtraColors

@Composable
fun SavedSettingsScreen(
    bookmarks: List<BookmarkEntry>,
    downloader: AudioDownloader,
    selectedQariId: String,
    audioRevision: Int,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    fontSizePreset: FontSizePreset,
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    alFatihah: SurahSummary?,
    playback: PlaybackState,
    testQuranDownloadProgress: Float?,
    onOpenBookmark: (BookmarkEntry) -> Unit,
    onRemoveBookmark: (BookmarkEntry) -> Unit,
    onDeleteQariAudio: (String) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontSizeChange: (FontSizePreset) -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
    onSelectQari: (String) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extra = LocalExtraColors.current
    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var qariStats by remember { mutableStateOf<Map<String, Pair<Int, Long>>>(emptyMap()) }

    LaunchedEffect(audioRevision, downloader) {
        qariStats = withContext(Dispatchers.IO) {
            QariCatalog.all.associate { it.id to downloader.statsForQari(it.id) }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryAllowed = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Tersimpan & Setelan", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))

        Text("Bookmark Ayat", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                    bm.previewArab,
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
        Text("Audio Offline", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                QariCatalog.all.forEachIndexed { idx, qari ->
                    val stats = qariStats[qari.id]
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
                                if (count == 0) "Belum ada audio diunduh" else "$count file · ${AudioDownloader.formatBytes(bytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (count > 0) {
                            IconButton(onClick = { onDeleteQariAudio(qari.id) }) {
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

        Spacer(Modifier.height(20.dp))
        Text("Tema Tampilan", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val options = listOf(
                ThemeMode.SYSTEM to "Sistem",
                ThemeMode.LIGHT to "Terang",
                ThemeMode.DARK to "Gelap",
            )
            options.forEach { (mode, label) ->
                val selected = themeMode == mode
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { onThemeChange(mode) },
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Text(
                        label,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Tema dinamis (Monet)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Ikuti warna wallpaper Material You.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = dynamicColorEnabled, onCheckedChange = onDynamicColorChange)
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Ukuran Huruf Al-Qur'an", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FontSizePreset.entries.forEach { preset ->
                val selected = fontSizePreset == preset
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    onClick = { onFontSizeChange(preset) },
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Text(
                        preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                        modifier = Modifier.fillMaxWidth(),
                        fontFamily = AmiriFontFamily,
                        fontSize = fontSizePreset.arabSp.sp,
                        lineHeight = fontSizePreset.arabLineHeightSp.sp,
                        textAlign = TextAlign.Right,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang.",
                    fontSize = fontSizePreset.translationSp.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Latar Belakang & Baterai", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        PermissionCard(
            title = "Baterai Latar Belakang",
            description = if (batteryAllowed) "Tidak dibatasi" else "Izinkan berjalan di latar belakang agar alarm adzan dan audio tidak dimatikan sistem.",
            granted = batteryAllowed,
            actionLabel = "Izinkan Baterai Tanpa Batas",
            onAction = { openBatteryOptimizationSettings(context) },
        )

        Spacer(Modifier.height(20.dp))
        Text("Pembaruan Aplikasi", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cek update otomatis", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Maksimal 1x setiap 6 jam saat aplikasi dibuka",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoCheckUpdate,
                        onCheckedChange = onAutoCheckUpdateChange,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UpdateChannel.entries.forEach { ch ->
                        val selected = updateChannel == ch
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdateChannelChange(ch) },
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                        ) {
                            Text(
                                "Jalur ${ch.label}",
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !checkingUpdate,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onCheckUpdateNow,
                ) {
                    Text(if (checkingUpdate) "Memeriksa..." else "Cek Update Sekarang")
                }
                if (updateStatus != null) {
                    Text(
                        updateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Uji Suara", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        AudioTestSection(
            alFatihah = alFatihah,
            selectedQariId = selectedQariId,
            downloader = downloader,
            audioRevision = audioRevision,
            playback = playback,
            downloadProgress = testQuranDownloadProgress,
            onSelectQari = onSelectQari,
            onPlayTestQuran = onPlayTestQuran,
            onDownloadTestQuran = onDownloadTestQuran,
        )

        Spacer(Modifier.height(20.dp))
        Text("Tentang & Sumber", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Mushafku v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Teks Al-Qur'an, terjemahan, tafsir, dan murottal: Kementerian Agama RI melalui EQuran.id API v2.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Adzan (Public Domain Mark 1.0): Archive.org — Nasser al Qatami & Misyari Rasyid Al-Afasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Font Arab: Amiri (SIL OFL 1.1). Jadwal sholat & kiblat: adhan2 (MIT).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
