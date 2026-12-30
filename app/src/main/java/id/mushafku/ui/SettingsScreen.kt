package id.mushafku.ui

import android.Manifest
import android.os.Build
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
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
import id.mushafku.data.AvailableUpdate
import id.mushafku.data.FontSizePreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.MuazinInfo
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.LocalExtraColors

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
    showLatin: Boolean,
    showTranslation: Boolean,
    keepScreenOnReading: Boolean,
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
    downloader: AudioDownloader,
    audioRevision: Int,
    muazinRev: Int,
    muazinProgress: Map<String, Float>,
    alFatihah: SurahSummary?,
    playback: PlaybackState,
    testQuranDownloadProgress: Float?,
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    latestFoundUpdate: AvailableUpdate?,
    onShowPendingUpdate: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontSizeChange: (FontSizePreset) -> Unit,
    onShowLatinChange: (Boolean) -> Unit,
    onShowTranslationChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onSelectQari: (String) -> Unit,
    onSelectRegularMuazin: (String) -> Unit,
    onSelectFajrMuazin: (String) -> Unit,
    onDownloadMuazin: (MuazinInfo) -> Unit,
    onCancelMuazinDownload: (MuazinInfo) -> Unit,
    onDeleteMuazin: (MuazinInfo) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
) {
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
                Spacer(Modifier.height(16.dp))

                val aboutSubtitle = if (latestFoundUpdate != null) {
                    "Tersedia ${latestFoundUpdate.tagName} · Jalur ${updateChannel.label}"
                } else {
                    "v${BuildConfig.VERSION_NAME} · Jalur ${updateChannel.label} · ${if (autoCheckUpdate) "Auto" else "Manual"}"
                }
                val rows = listOf(
                    Triple(
                        SettingsSection.DISPLAY,
                        R.drawable.ic_palette,
                        "${themeMode.displayLabel()} · Huruf ${fontSizePreset.label}",
                    ),
                    Triple(
                        SettingsSection.VOICES,
                        R.drawable.ic_mic,
                        "${QariCatalog.byId(selectedQariId).name} · ${MuazinCatalog.regularById(selectedRegularMuazinId).name}",
                    ),
                    Triple(
                        SettingsSection.PERMISSIONS,
                        R.drawable.ic_bell,
                        "Notifikasi, alarm presisi, dan baterai",
                    ),
                    Triple(
                        SettingsSection.AUDIO_TEST,
                        R.drawable.ic_volume,
                        "Adzan Dzuhur–Isya, Subuh, dan murottal",
                    ),
                    Triple(
                        SettingsSection.ABOUT,
                        R.drawable.ic_info,
                        aboutSubtitle,
                    ),
                )

                // Tonal grouped cards without wireframe borders (24dp outer / 6dp inner corners, 2dp gap).
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    rows.forEachIndexed { idx, (target, iconRes, subtitle) ->
                        val top = if (idx == 0) 24.dp else 6.dp
                        val bottom = if (idx == rows.lastIndex) 24.dp else 6.dp
                        val hasUpdate = target == SettingsSection.ABOUT && latestFoundUpdate != null
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(
                                topStart = top,
                                topEnd = top,
                                bottomStart = bottom,
                                bottomEnd = bottom,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 68.dp)
                                    .clickable { onOpenSection(target) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    tint = if (hasUpdate) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasUpdate) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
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
                Spacer(Modifier.height(floatingBarBottomSpace()))
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    navigationIcon = {
                        IconButton(onClick = { onOpenSection(null) }) {
                            Icon(painterResource(R.drawable.ic_back), contentDescription = "Kembali ke Setelan")
                        }
                    },
                    title = { Text(activeSection.title, style = MaterialTheme.typography.titleMedium) },
                )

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
                            showLatin = showLatin,
                            showTranslation = showTranslation,
                            keepScreenOnReading = keepScreenOnReading,
                            onThemeChange = onThemeChange,
                            onDynamicColorChange = onDynamicColorChange,
                            onFontSizeChange = onFontSizeChange,
                            onShowLatinChange = onShowLatinChange,
                            onShowTranslationChange = onShowTranslationChange,
                            onKeepScreenOnChange = onKeepScreenOnChange,
                        )

                        SettingsSection.VOICES -> VoicesSettingsContent(
                            selectedQariId = selectedQariId,
                            selectedRegularMuazinId = selectedRegularMuazinId,
                            selectedFajrMuazinId = selectedFajrMuazinId,
                            muazinRev = muazinRev,
                            muazinProgress = muazinProgress,
                            onSelectQari = onSelectQari,
                            onSelectRegularMuazin = onSelectRegularMuazin,
                            onSelectFajrMuazin = onSelectFajrMuazin,
                            onDownloadMuazin = onDownloadMuazin,
                            onCancelMuazinDownload = onCancelMuazinDownload,
                            onDeleteMuazin = onDeleteMuazin,
                        )

                        SettingsSection.PERMISSIONS -> PermissionsSettingsContent()

                        SettingsSection.AUDIO_TEST -> AudioTestSection(
                            alFatihah = alFatihah,
                            selectedQariId = selectedQariId,
                            selectedRegularMuazinId = selectedRegularMuazinId,
                            selectedFajrMuazinId = selectedFajrMuazinId,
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
                            latestFoundUpdate = latestFoundUpdate,
                            onShowPendingUpdate = onShowPendingUpdate,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisplaySettingsContent(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    fontSizePreset: FontSizePreset,
    showLatin: Boolean,
    showTranslation: Boolean,
    keepScreenOnReading: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontSizeChange: (FontSizePreset) -> Unit,
    onShowLatinChange: (Boolean) -> Unit,
    onShowTranslationChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
) {
    val extra = LocalExtraColors.current
    ThemePreferenceSection(
        themeMode = themeMode,
        dynamicColorEnabled = dynamicColorEnabled,
        onThemeChange = onThemeChange,
        onDynamicColorChange = onDynamicColorChange,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ukuran Huruf Al-Qur'an", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val presets = FontSizePreset.entries
            presets.forEachIndexed { index, preset ->
                SegmentedButton(
                    selected = fontSizePreset == preset,
                    onClick = { onFontSizeChange(preset) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = presets.size),
                    colors = segmentedButtonColors(),
                    icon = {},
                    label = {
                        Text(
                            preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Pratinjau",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${fontSizePreset.arabSp} sp",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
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
                if (showLatin) {
                    Text(
                        text = "Bismillāhir-raḥmānir-raḥīm(i).",
                        fontSize = fontSizePreset.latinSp.sp,
                        lineHeight = (fontSizePreset.latinSp + 6).sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (showTranslation) {
                    Text(
                        text = "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang.",
                        fontSize = fontSizePreset.translationSp.sp,
                        lineHeight = (fontSizePreset.translationSp + 6).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tampilan Bacaan", style = MaterialTheme.typography.titleMedium)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column {
                DisplayToggleRow(
                    title = "Transliterasi Latin",
                    subtitle = "Tampilkan bacaan Latin di bawah teks Arab.",
                    checked = showLatin,
                    onCheckedChange = onShowLatinChange,
                )
                HorizontalDivider(color = extra.divider)
                DisplayToggleRow(
                    title = "Terjemahan Indonesia",
                    subtitle = "Tampilkan arti Kemenag RI di mode kartu.",
                    checked = showTranslation,
                    onCheckedChange = onShowTranslationChange,
                )
                HorizontalDivider(color = extra.divider)
                DisplayToggleRow(
                    title = "Layar tetap menyala",
                    subtitle = "Cegah layar meredup saat membaca Al-Qur'an.",
                    checked = keepScreenOnReading,
                    onCheckedChange = onKeepScreenOnChange,
                )
            }
        }
    }
}

@Composable
private fun DisplayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VoicesSettingsContent(
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
    muazinRev: Int,
    muazinProgress: Map<String, Float>,
    onSelectQari: (String) -> Unit,
    onSelectRegularMuazin: (String) -> Unit,
    onSelectFajrMuazin: (String) -> Unit,
    onDownloadMuazin: (MuazinInfo) -> Unit,
    onCancelMuazinDownload: (MuazinInfo) -> Unit,
    onDeleteMuazin: (MuazinInfo) -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pembaca Al-Qur'an (6 Qari)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Dipakai untuk audio full surat dan per ayat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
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
        Text("Muazin Dzuhur–Isya (4 Pilihan)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Dipakai pada Dzuhur, Ashar, Maghrib, dan Isya.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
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
                                progress != null -> IconButton(
                                    onClick = { onCancelMuazinDownload(muazin) },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.size(26.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Icon(
                                            painterResource(R.drawable.ic_close),
                                            contentDescription = "Batalkan unduhan ${muazin.name}",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                available -> IconButton(
                                    onClick = { onDeleteMuazin(muazin) },
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_trash),
                                        contentDescription = "Hapus rekaman ${muazin.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                else -> IconButton(
                                    onClick = { onDownloadMuazin(muazin) },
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
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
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
        description = if (notifGranted) "Aktif" else "Wajib di Android 13+ agar pengingat sholat dan tombol Hentikan tampil.",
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
        description = if (exactAllowed) "Aktif" else "Wajib di Android 12+ agar waktu adzan tidak bergeser saat layar mati.",
        granted = exactAllowed,
        actionLabel = "Buka Setelan Alarm",
        onAction = { openExactAlarmSettings(context) },
    )

    PermissionCard(
        title = "Baterai Latar Belakang",
        description = if (batteryAllowed) "Tidak dibatasi" else "Izinkan aplikasi berjalan di latar belakang agar sistem tidak menghentikan adzan dan audio.",
        granted = batteryAllowed,
        actionLabel = "Izinkan Baterai Tanpa Batas",
        onAction = { openBatteryOptimizationSettings(context) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutAndUpdateContent(
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    latestFoundUpdate: AvailableUpdate?,
    onShowPendingUpdate: () -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
) {
    if (latestFoundUpdate != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Tersedia ${latestFoundUpdate.tagName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "Jalur ${if (latestFoundUpdate.isPrerelease) "CI" else "Stabil"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Button(onClick = onShowPendingUpdate) {
                    Text("Pasang")
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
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
                        "Setiap 6 jam saat aplikasi dibuka.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoCheckUpdate, onCheckedChange = onAutoCheckUpdateChange)
            }
            UpdateChannelSegmentedRow(
                updateChannel = updateChannel,
                onUpdateChannelChange = onUpdateChannelChange,
                inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            )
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

    val extra = LocalExtraColors.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Mushafku", style = MaterialTheme.typography.titleMedium)
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            Text(
                "Muhammad Rezky mengembangkan Mushafku tanpa iklan dan tanpa pelacak.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(color = extra.divider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Pengembang",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Muhammad Rezky",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Lisensi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "GNU GPL v3.0",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sumber & Lisensi", style = MaterialTheme.typography.titleMedium)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            val credits = listOf(
                "Al-Qur'an, terjemahan, tafsir & 6 qari" to "Kemenag RI via EQuran.id API v2",
                "Hadits harian" to "HR. Bukhari via fawazahmed0/hadith-api",
                "Rekaman adzan" to "Archive.org (PD Mark 1.0): Nasser al Qatami, Majed al Hamathani, Ahmed al Imadi, Mokhtar Hadj Slimane, Misyari Rasyid Al-Afasi",
                "Font Arab" to "Amiri (SIL OFL 1.1)",
                "Jadwal sholat & kiblat" to "adhan2 (MIT)",
                "Data kabupaten/kota" to "cahyadsn/wilayah (MIT, Kepmendagri 2025)",
            )
            Column {
                credits.forEachIndexed { idx, (label, value) ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            value,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (idx < credits.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
    }
}
