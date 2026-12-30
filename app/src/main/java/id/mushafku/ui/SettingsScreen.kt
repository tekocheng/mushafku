package id.mushafku.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import id.mushafku.BuildConfig
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.FontSizePreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch

enum class SettingsSection(val title: String) {
    DISPLAY("Tampilan"),
    VOICES("Qari & Muazin"),
    PERMISSIONS("Notifikasi & Izin"),
    AUDIO_TEST("Uji Suara"),
    ABOUT("Pembaruan & Tentang"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    section: SettingsSection?,
    onOpenSection: (SettingsSection?) -> Unit,
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    fontSizePreset: FontSizePreset,
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
    downloader: AudioDownloader,
    audioRevision: Int,
    alFatihah: SurahSummary?,
    playback: PlaybackState,
    testQuranDownloadProgress: Float?,
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontSizeChange: (FontSizePreset) -> Unit,
    onSelectQari: (String) -> Unit,
    onSelectRegularMuazin: (String) -> Unit,
    onSelectFajrMuazin: (String) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val extra = LocalExtraColors.current

    AnimatedContent(
        targetState = section,
        transitionSpec = {
            val forward = targetState != null
            val sign = if (forward) 1 else -1
            (slideInHorizontally(tween(260)) { it * sign / 3 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(240)) { -it * sign / 4 } + fadeOut(tween(180)))
        },
        label = "settingsSectionTransition",
    ) { activeSection ->
        if (activeSection == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text("Setelan", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Tampilan, suara, izin, dan pembaruan aplikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))

                val rows = listOf(
                    Triple(
                        SettingsSection.DISPLAY,
                        R.drawable.ic_nav_quran,
                        "${themeMode.displayLabel()} · Huruf ${fontSizePreset.label}",
                    ),
                    Triple(
                        SettingsSection.VOICES,
                        R.drawable.ic_play,
                        "${QariCatalog.byId(selectedQariId).name} · ${MuazinCatalog.regularById(selectedRegularMuazinId).name}",
                    ),
                    Triple(
                        SettingsSection.PERMISSIONS,
                        R.drawable.ic_bell,
                        "Notifikasi, alarm presisi, dan baterai",
                    ),
                    Triple(
                        SettingsSection.AUDIO_TEST,
                        R.drawable.ic_nav_prayer,
                        "Uji adzan biasa, Subuh, dan murottal",
                    ),
                    Triple(
                        SettingsSection.ABOUT,
                        R.drawable.ic_download,
                        "v${BuildConfig.VERSION_NAME} · Jalur ${updateChannel.label}",
                    ),
                )

                // Grouped stack shape modeled after KernelSU-Next (28dp outer / 8dp inner corners).
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    rows.forEachIndexed { idx, (target, iconRes, subtitle) ->
                        val top = if (idx == 0) 24.dp else 8.dp
                        val bottom = if (idx == rows.lastIndex) 24.dp else 8.dp
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(
                                topStart = top,
                                topEnd = top,
                                bottomStart = bottom,
                                bottomEnd = bottom,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 66.dp)
                                    .clickable { onOpenSection(target) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FloatingBarBottomSpace))
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(onClick = { onOpenSection(null) }) {
                            Icon(painterResource(R.drawable.ic_back), contentDescription = "Kembali ke Setelan")
                        }
                    },
                    title = { Text(activeSection.title, style = MaterialTheme.typography.titleMedium) },
                )
                HorizontalDivider(color = extra.divider)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (activeSection) {
                        SettingsSection.DISPLAY -> DisplaySettingsContent(
                            themeMode = themeMode,
                            dynamicColorEnabled = dynamicColorEnabled,
                            fontSizePreset = fontSizePreset,
                            onThemeChange = onThemeChange,
                            onDynamicColorChange = onDynamicColorChange,
                            onFontSizeChange = onFontSizeChange,
                        )

                        SettingsSection.VOICES -> VoicesSettingsContent(
                            selectedQariId = selectedQariId,
                            selectedRegularMuazinId = selectedRegularMuazinId,
                            selectedFajrMuazinId = selectedFajrMuazinId,
                            downloader = downloader,
                            onSelectQari = onSelectQari,
                            onSelectRegularMuazin = onSelectRegularMuazin,
                            onSelectFajrMuazin = onSelectFajrMuazin,
                            onMessage = onMessage,
                        )

                        SettingsSection.PERMISSIONS -> PermissionsSettingsContent()

                        SettingsSection.AUDIO_TEST -> AudioTestSection(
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

                        SettingsSection.ABOUT -> AboutAndUpdateContent(
                            updateChannel = updateChannel,
                            autoCheckUpdate = autoCheckUpdate,
                            checkingUpdate = checkingUpdate,
                            updateStatus = updateStatus,
                            onUpdateChannelChange = onUpdateChannelChange,
                            onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                            onCheckUpdateNow = onCheckUpdateNow,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

private fun ThemeMode.displayLabel(): String = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Terang"
    ThemeMode.DARK -> "Gelap"
}

@Composable
private fun DisplaySettingsContent(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    fontSizePreset: FontSizePreset,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontSizeChange: (FontSizePreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                val selected = themeMode == mode
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    onClick = { onThemeChange(mode) },
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Text(
                        mode.displayLabel(),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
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
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ukuran Huruf Al-Qur'an", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontSizePreset.entries.forEach { preset ->
                val selected = fontSizePreset == preset
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    onClick = { onFontSizeChange(preset) },
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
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
    }
}

@Composable
private fun VoicesSettingsContent(
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
    downloader: AudioDownloader,
    onSelectQari: (String) -> Unit,
    onSelectRegularMuazin: (String) -> Unit,
    onSelectFajrMuazin: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val scope = rememberCoroutineScope()
    var muazinRev by remember { mutableIntStateOf(0) }
    val muazinProgress = remember { mutableStateMapOf<String, Float>() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pembaca Al-Qur'an (6 Qari)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Berlaku untuk pemutaran full surat dan per ayat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                QariCatalog.all.forEachIndexed { idx, qari ->
                    val selected = qari.id == selectedQariId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { onSelectQari(qari.id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = { onSelectQari(qari.id) })
                        Spacer(Modifier.width(8.dp))
                        Text(qari.name, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (idx < QariCatalog.all.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Muazin Adzan Biasa (4 Pilihan)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Dipakai pada waktu Dzuhur, Ashar, Maghrib, dan Isya.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                MuazinCatalog.regular.forEachIndexed { idx, muazin ->
                    val available = remember(muazin.id, muazinRev) {
                        MuazinCatalog.isAvailableOffline(context, muazin)
                    }
                    val progress = muazinProgress[muazin.id]
                    val selected = muazin.id == selectedRegularMuazinId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(enabled = available) { onSelectRegularMuazin(muazin.id) }
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            enabled = available,
                            onClick = { onSelectRegularMuazin(muazin.id) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(muazin.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                when {
                                    progress != null -> "Mengunduh ${(progress * 100).toInt()}%"
                                    muazin.isBundled -> muazin.note
                                    available -> "Tersimpan offline"
                                    else -> muazin.note
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!muazin.isBundled) {
                            when {
                                progress != null -> Box(
                                    modifier = Modifier.size(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                                available -> IconButton(
                                    onClick = {
                                        if (selected) onSelectRegularMuazin(MuazinCatalog.DEFAULT_REGULAR_ID)
                                        MuazinCatalog.deleteDownloaded(context, muazin.id)
                                        muazinRev++
                                        onMessage("Rekaman ${muazin.name} dihapus.")
                                    },
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_trash),
                                        contentDescription = "Hapus rekaman ${muazin.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                else -> IconButton(
                                    onClick = {
                                        val url = muazin.downloadUrl ?: return@IconButton
                                        muazinProgress[muazin.id] = 0f
                                        scope.launch {
                                            val target = MuazinCatalog.localFile(context, muazin.id)
                                            val res = downloader.downloadToTarget(target, url) { p ->
                                                scope.launch {
                                                    if (muazinProgress.containsKey(muazin.id)) muazinProgress[muazin.id] = p
                                                }
                                            }
                                            muazinProgress.remove(muazin.id)
                                            res.onSuccess {
                                                muazinRev++
                                                onSelectRegularMuazin(muazin.id)
                                                onMessage("${muazin.name} siap digunakan.")
                                            }.onFailure { err ->
                                                onMessage("Unduhan gagal: ${err.message ?: "kesalahan jaringan"}")
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_download),
                                        contentDescription = "Unduh rekaman ${muazin.name}",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    if (idx < MuazinCatalog.regular.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Adzan Subuh", style = MaterialTheme.typography.titleMedium)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                MuazinCatalog.fajr.forEachIndexed { idx, muazin ->
                    val selected = muazin.id == selectedFajrMuazinId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { onSelectFajrMuazin(muazin.id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = { onSelectFajrMuazin(muazin.id) })
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(muazin.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                muazin.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (idx < MuazinCatalog.fajr.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
    }
}

@Composable
private fun PermissionsSettingsContent() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAllowed by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }
    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = hasNotificationPermission(context)
                exactAllowed = PrayerScheduler.canScheduleExact(context)
                batteryAllowed = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { notifGranted = it }

    PermissionCard(
        title = "Izin Notifikasi",
        description = if (notifGranted) "Aktif" else "Diperlukan pada Android 13+ agar pengingat sholat dan tombol Hentikan adzan tampil.",
        granted = notifGranted,
        actionLabel = "Izinkan Notifikasi",
        onAction = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
    )

    PermissionCard(
        title = "Alarm Presisi",
        description = if (exactAllowed) "Aktif" else "Diperlukan pada Android 12+ agar alarm sholat tidak bergeser saat layar mati.",
        granted = exactAllowed,
        actionLabel = "Buka Setelan Alarm",
        onAction = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }
            }
        },
    )

    PermissionCard(
        title = "Baterai Latar Belakang",
        description = if (batteryAllowed) "Tidak dibatasi" else "Izinkan berjalan di latar belakang agar alarm adzan dan audio tidak dimatikan sistem.",
        granted = batteryAllowed,
        actionLabel = "Izinkan Baterai Tanpa Batas",
        onAction = { openBatteryOptimizationSettings(context) },
    )
}

@Composable
private fun AboutAndUpdateContent(
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
) {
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Cek update otomatis", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Maksimal 1x setiap 6 jam saat aplikasi dibuka",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoCheckUpdate, onCheckedChange = onAutoCheckUpdateChange)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UpdateChannel.entries.forEach { ch ->
                    val selected = updateChannel == ch
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        onClick = { onUpdateChannelChange(ch) },
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mushafku v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            Text(
                "Kode aplikasi: GNU GPL v3.0.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Teks Al-Qur'an, terjemahan, tafsir, dan 6 qari: Kementerian Agama RI melalui EQuran.id API v2.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Hadits harian: kutipan matan HR. Bukhari melalui fawazahmed0/hadith-api.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Adzan (Public Domain Mark 1.0): Archive.org — Nasser al Qatami, Majed al Hamathani, Ahmed al Imadi, Mokhtar Hadj Slimane, dan Misyari Rasyid Al-Afasi.",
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
}
