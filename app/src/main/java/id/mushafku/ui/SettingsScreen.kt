package id.mushafku.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mushafku.BuildConfig
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.AvailableUpdate
import id.mushafku.data.FontSizePreset
import id.mushafku.data.NavBarStyle
import id.mushafku.data.QariCatalog
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.data.UserStore
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.MuazinInfo
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.CardShape
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AppCredits = listOf(
    "Al-Qur'an, terjemahan, tafsir & 6 qari" to "Kemenag RI via EQuran.id API v2",
    "Hadits harian" to "HR. Bukhari via fawazahmed0/hadith-api",
    "Rekaman adzan" to "Archive.org (PD Mark 1.0): Nasser al Qatami, Majed al Hamathani, Ahmed al Imadi, Mokhtar Hadj Slimane, Misyari Rasyid Al-Afasi",
    "Font Arab" to "Amiri (SIL OFL 1.1)",
    "Jadwal sholat & kiblat" to "adhan2 (MIT)",
    "Data kabupaten/kota" to "cahyadsn/wilayah (MIT, Kepmendagri 2025)",
)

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
    navBarStyle: NavBarStyle = NavBarStyle.PILL,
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
    fcmActive: Boolean = false,
    checkingUpdate: Boolean,
    updateStatus: String?,
    updateIsError: Boolean = false,
    latestFoundUpdate: AvailableUpdate?,
    bottomClearance: Dp = floatingBarBottomSpace(),
    onShowPendingUpdate: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onNavBarStyleChange: (NavBarStyle) -> Unit = {},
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
    onCancelTestQuranDownload: (SurahSummary) -> Unit = {},
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
    onExportBackupJson: () -> String = { "{}" },
    onImportBackupJson: (String) -> Result<Unit> = { Result.success(Unit) },
    onMessage: (String) -> Unit = {},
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
                        "${themeMode.displayLabel()} · Huruf ${fontSizePreset.label} · Nav ${navBarStyle.label}",
                    ),
                    Triple(
                        SettingsSection.VOICES,
                        R.drawable.ic_mic,
                        "${QariCatalog.byId(selectedQariId).name} · ${MuazinCatalog.regularById(selectedRegularMuazinId).name} · ${MuazinCatalog.fajrById(selectedFajrMuazinId).name}",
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
                                        maxLines = 2,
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
                Spacer(Modifier.height(bottomClearance))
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
                            navBarStyle = navBarStyle,
                            fontSizePreset = fontSizePreset,
                            showLatin = showLatin,
                            showTranslation = showTranslation,
                            keepScreenOnReading = keepScreenOnReading,
                            onThemeChange = onThemeChange,
                            onDynamicColorChange = onDynamicColorChange,
                            onNavBarStyleChange = onNavBarStyleChange,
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

                        SettingsSection.PERMISSIONS -> PermissionsChecklist(onMessage = onMessage)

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
                            onCancelTestQuranDownload = onCancelTestQuranDownload,
                            onMessage = onMessage,
                        )

                        SettingsSection.ABOUT -> AboutAndUpdateContent(
                            updateChannel = updateChannel,
                            autoCheckUpdate = autoCheckUpdate,
                            fcmActive = fcmActive,
                            checkingUpdate = checkingUpdate,
                            updateStatus = updateStatus,
                            updateIsError = updateIsError,
                            latestFoundUpdate = latestFoundUpdate,
                            onShowPendingUpdate = onShowPendingUpdate,
                            onUpdateChannelChange = onUpdateChannelChange,
                            onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                            onCheckUpdateNow = onCheckUpdateNow,
                            onExportBackupJson = onExportBackupJson,
                            onImportBackupJson = onImportBackupJson,
                            onMessage = onMessage,
                        )
                    }
                    Spacer(Modifier.navigationBarsPadding().height(16.dp))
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
    navBarStyle: NavBarStyle,
    fontSizePreset: FontSizePreset,
    showLatin: Boolean,
    showTranslation: Boolean,
    keepScreenOnReading: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onNavBarStyleChange: (NavBarStyle) -> Unit,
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
        Text("Navigasi", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val styles = NavBarStyle.entries
            styles.forEachIndexed { index, style ->
                SegmentedButton(
                    selected = navBarStyle == style,
                    onClick = { onNavBarStyleChange(style) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = styles.size),
                    colors = segmentedButtonColors(),
                    icon = {},
                    label = {
                        Text(
                            style.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }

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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = CardShape,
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
            shape = CardShape,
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
internal fun DisplayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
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
        Switch(checked = checked, onCheckedChange = null)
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
    var availableMuazins by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(context, muazinRev) {
        availableMuazins = withContext(Dispatchers.IO) {
            MuazinCatalog.regular
                .filter { MuazinCatalog.isAvailableOffline(context, it) }
                .map { it.id }
                .toSet()
        }
    }
    var pendingDeleteMuazin by remember { mutableStateOf<MuazinInfo?>(null) }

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
            shape = CardShape,
        ) {
            QariRadioList(
                selectedQariId = selectedQariId,
                onSelectQari = onSelectQari,
                showDividers = true,
            )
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
            shape = CardShape,
        ) {
            Column(modifier = Modifier.selectableGroup()) {
                MuazinCatalog.regular.forEachIndexed { idx, muazin ->
                    val muazinLoaded = availableMuazins != null
                    val available = muazin.isBundled || (availableMuazins?.contains(muazin.id) == true)
                    val progress = muazinProgress[muazin.id]
                    val selected = muazin.id == selectedRegularMuazinId
                    val rowModifier = if (available) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelectRegularMuazin(muazin.id) },
                            )
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(enabled = muazinLoaded && progress == null) { onDownloadMuazin(muazin) }
                    }
                    Row(
                        modifier = rowModifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            enabled = available,
                            onClick = null,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(muazin.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                when {
                                    progress != null && progress < 0f -> "Mengunduh..."
                                    progress != null -> "Mengunduh ${(progress * 100).toInt()}%"
                                    muazin.isBundled -> muazin.note
                                    available -> "Tersimpan offline"
                                    else -> muazin.note
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!muazin.isBundled && muazinLoaded) {
                            when {
                                progress != null -> IconButton(
                                    onClick = { onCancelMuazinDownload(muazin) },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (progress < 0f) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                progress = { progress },
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        }
                                        Icon(
                                            painterResource(R.drawable.ic_close),
                                            contentDescription = "Batalkan unduhan ${muazin.name}",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                available -> IconButton(
                                    onClick = { pendingDeleteMuazin = muazin },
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
            shape = CardShape,
        ) {
            Column(modifier = Modifier.selectableGroup()) {
                MuazinCatalog.fajr.forEachIndexed { idx, muazin ->
                    val selected = muazin.id == selectedFajrMuazinId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelectFajrMuazin(muazin.id) },
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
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

    val toDelete = pendingDeleteMuazin
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteMuazin = null },
            title = { Text("Hapus rekaman adzan?") },
            text = { Text("Rekaman ${toDelete.name} akan dihapus dari perangkat.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteMuazin = null
                        onDeleteMuazin(toDelete)
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMuazin = null }) { Text("Batal") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutAndUpdateContent(
    updateChannel: UpdateChannel,
    autoCheckUpdate: Boolean,
    fcmActive: Boolean,
    checkingUpdate: Boolean,
    updateStatus: String?,
    updateIsError: Boolean,
    latestFoundUpdate: AvailableUpdate?,
    onShowPendingUpdate: () -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNow: () -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Result<Unit>,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val json = onExportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Tidak dapat membuka file tujuan.")
                }
            }
            res.onSuccess {
                onMessage("Cadangan bookmark dan setelan disimpan.")
            }.onFailure { err ->
                onMessage("Gagal ekspor cadangan: ${err.message ?: "kesalahan file"}")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readRes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            total += n
                            require(total <= UserStore.MAX_BACKUP_BYTES) { "File cadangan terlalu besar (maks 512 KB)." }
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("Tidak dapat membaca file cadangan.")
                }
            }
            readRes.onSuccess { raw ->
                onImportBackupJson(raw)
                    .onSuccess { onMessage("Data cadangan berhasil dipulihkan.") }
                    .onFailure { err -> onMessage("Gagal impor cadangan: ${err.message ?: "format tidak valid"}") }
            }.onFailure { err ->
                onMessage("Gagal membaca file: ${err.message ?: "kesalahan file"}")
            }
        }
    }
    if (latestFoundUpdate != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CardShape,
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
        shape = CardShape,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Cadangkan & Pulihkan Data", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Simpan atau pulihkan bookmark, terakhir dibaca, lokasi, ihtiyat, dan setelan alarm (tanpa file audio MP3).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = { exportLauncher.launch("mushafku-backup.json") },
                ) {
                    Text("Ekspor JSON")
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                ) {
                    Text("Impor JSON")
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardShape,
    ) {
        Column {
            DisplayToggleRow(
                title = "Cek update otomatis",
                subtitle = if (autoCheckUpdate && fcmActive) {
                    "Notif instan via Google FCM dan cadangan tiap 6 jam."
                } else {
                    "Saat dibuka (jeda 15 mnt) dan tiap 6 jam di background."
                },
                checked = autoCheckUpdate,
                onCheckedChange = onAutoCheckUpdateChange,
            )
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (updateIsError) {
                            Icon(
                                painterResource(R.drawable.ic_warning),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(
                            updateStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateIsError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardShape,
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
                "Aplikasi Al-Qur'an dan pengingat sholat tanpa iklan dan tanpa pelacak.",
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
            shape = CardShape,
        ) {
            Column {
                AppCredits.forEachIndexed { idx, (label, value) ->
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
                    if (idx < AppCredits.lastIndex) HorizontalDivider(color = extra.divider)
                }
            }
        }
    }
}
