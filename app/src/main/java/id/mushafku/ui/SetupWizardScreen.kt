package id.mushafku.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.CityPreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.SavedLocation
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.prayer.AdzanService
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerSlot
import id.mushafku.ui.theme.LocalExtraColors
import java.time.Instant
import java.time.ZoneId

private const val TOTAL_STEPS = 4

@Composable
fun SetupWizardScreen(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    updateChannel: UpdateChannel,
    location: SavedLocation,
    cities: List<CityPreset>,
    enabledAlarms: Set<String>,
    alFatihah: SurahSummary?,
    selectedQariId: String,
    downloader: AudioDownloader,
    audioRevision: Int,
    playback: PlaybackState,
    downloadProgress: Float?,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    onSelectCity: (CityPreset) -> Unit,
    onRequestGps: ((Boolean) -> Unit) -> Unit,
    onSetAllAlarms: (Boolean) -> Unit,
    onSelectQari: (String) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
    onFinish: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by remember { mutableIntStateOf(0) }
    var showCityDialog by remember { mutableStateOf(false) }
    var gpsLoading by remember { mutableStateOf(false) }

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

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            gpsLoading = true
            onRequestGps { gpsLoading = false }
        } else {
            onMessage("Izin lokasi ditolak. Pilih kota manual.")
            showCityDialog = true
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
        if (!granted) {
            onMessage("Izin notifikasi belum aktif. Anda tetap bisa mengaktifkannya nanti di Setelan HP.")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Langkah ${step + 1} dari $TOTAL_STEPS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        AdzanService.stop(context)
                        onFinish()
                    },
                ) {
                    Text("Lewati")
                }
            }
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / TOTAL_STEPS.toFloat() },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        HorizontalDivider(color = extra.divider)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (step) {
                0 -> WizardWelcomeStep(
                    themeMode = themeMode,
                    dynamicColorEnabled = dynamicColorEnabled,
                    updateChannel = updateChannel,
                    onThemeChange = onThemeChange,
                    onDynamicColorChange = onDynamicColorChange,
                    onUpdateChannelChange = onUpdateChannelChange,
                )

                1 -> WizardLocationStep(
                    location = location,
                    gpsLoading = gpsLoading,
                    onUseGps = {
                        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (hasFine || hasCoarse) {
                            gpsLoading = true
                            onRequestGps { gpsLoading = false }
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                    },
                    onOpenCityPicker = { showCityDialog = true },
                )

                2 -> WizardPermissionsStep(
                    notifGranted = notifGranted,
                    exactAllowed = exactAllowed,
                    batteryAllowed = batteryAllowed,
                    allAlarmsEnabled = enabledAlarms.size == PrayerSlot.entries.size,
                    onRequestNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenExactSettings = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    },
                    onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
                    onToggleAllAlarms = { checked ->
                        if (checked && !notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onSetAllAlarms(checked)
                    },
                )

                3 -> {
                    Text("Test Suara Adzan & Al-Qur'an", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Naikkan volume alarm dan media, lalu uji suara adzan dan murottal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!notifGranted) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = extra.warningContainer,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_warning),
                                    contentDescription = null,
                                    tint = extra.onWarningContainer,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Izin notifikasi belum aktif. Tombol Hentikan di notifikasi tidak muncul sampai diizinkan; gunakan tombol Hentikan di layar ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.onWarningContainer,
                                )
                            }
                        }
                    }
                    AudioTestSection(
                        alFatihah = alFatihah,
                        selectedQariId = selectedQariId,
                        downloader = downloader,
                        audioRevision = audioRevision,
                        playback = playback,
                        downloadProgress = downloadProgress,
                        onSelectQari = onSelectQari,
                        onPlayTestQuran = onPlayTestQuran,
                        onDownloadTestQuran = onDownloadTestQuran,
                    )
                }
            }
        }

        HorizontalDivider(color = extra.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (step > 0) {
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = {
                        if (step == TOTAL_STEPS - 1) AdzanService.stop(context)
                        step--
                    },
                ) {
                    Text("Kembali")
                }
            }
            Button(
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                onClick = {
                    if (step < TOTAL_STEPS - 1) {
                        step++
                    } else {
                        AdzanService.stop(context)
                        onFinish()
                    }
                },
            ) {
                Text(if (step < TOTAL_STEPS - 1) "Lanjut" else "Selesai & Mulai")
            }
        }
    }

    if (showCityDialog) {
        CityPickerDialog(
            cities = cities,
            onSelectCity = { city ->
                onSelectCity(city)
                showCityDialog = false
            },
            onDismiss = { showCityDialog = false },
        )
    }
}

@Composable
private fun WizardWelcomeStep(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    updateChannel: UpdateChannel,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
) {
    Text("Selamat datang di Mushafku", style = MaterialTheme.typography.titleLarge)
    Text(
        "Teks 114 surat, terjemahan Indonesia, tafsir Kemenag, jadwal sholat, kompas kiblat, dan 2 suara adzan sudah siap dipakai offline.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tema Tampilan", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                ThemeMode.SYSTEM to "Sistem",
                ThemeMode.LIGHT to "Terang",
                ThemeMode.DARK to "Gelap",
            ).forEach { (mode, label) ->
                val selected = themeMode == mode
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tema dinamis (Monet)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Ikuti warna wallpaper Material You.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = dynamicColorEnabled, onCheckedChange = onDynamicColorChange)
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Jalur Update Aplikasi", style = MaterialTheme.typography.titleMedium)
        Text(
            "Stabil untuk rilis akhir; CI untuk versi uji coba terbaru.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UpdateChannel.entries.forEach { ch ->
                val selected = updateChannel == ch
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    onClick = { onUpdateChannelChange(ch) },
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Text(
                        ch.label,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun WizardLocationStep(
    location: SavedLocation,
    gpsLoading: Boolean,
    onUseGps: () -> Unit,
    onOpenCityPicker: () -> Unit,
) {
    val extra = LocalExtraColors.current
    val zoneId = remember(location.tz) {
        runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
    }
    val today = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zoneId).toLocalDate()
    val schedule = remember(location.lat, location.lon, location.tz, today) {
        PrayerCalculator.calculate(location, today)
    }

    Text("Lokasi & Jadwal Sholat", style = MaterialTheme.typography.titleLarge)
    Text(
        "Koordinat dipakai offline untuk menghitung waktu sholat Kemenag dan arah kiblat.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_location),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(location.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        location.tz,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onUseGps,
                ) {
                    Text(if (gpsLoading) "Mencari..." else "Pakai GPS")
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onOpenCityPicker,
                ) {
                    Text("Pilih Kota")
                }
            }
            HorizontalDivider(color = extra.divider)
            Text("Pratinjau Hari Ini", style = MaterialTheme.typography.labelMedium)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PrayerSlot.entries.forEach { slot ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            slot.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            schedule.formatTime(schedule.prayers.getValue(slot)),
                            style = TextStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardPermissionsStep(
    notifGranted: Boolean,
    exactAllowed: Boolean,
    batteryAllowed: Boolean,
    allAlarmsEnabled: Boolean,
    onRequestNotif: () -> Unit,
    onOpenExactSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onToggleAllAlarms: (Boolean) -> Unit,
) {
    val extra = LocalExtraColors.current
    Text("Izin Notifikasi, Alarm & Baterai", style = MaterialTheme.typography.titleLarge)
    Text(
        "Izin ini menjaga alarm adzan berbunyi tepat waktu dan menampilkan tombol Hentikan.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    PermissionCard(
        title = "Izin Notifikasi",
        description = if (notifGranted) "Aktif" else "Diperlukan pada Android 13+ agar tombol Hentikan adzan muncul.",
        granted = notifGranted,
        actionLabel = "Izinkan Notifikasi",
        onAction = onRequestNotif,
    )

    PermissionCard(
        title = "Alarm Presisi",
        description = if (exactAllowed) "Aktif" else "Diperlukan pada Android 12+ agar adzan tidak terlambat saat layar mati.",
        granted = exactAllowed,
        actionLabel = "Buka Setelan Alarm",
        onAction = onOpenExactSettings,
    )

    PermissionCard(
        title = "Baterai Latar Belakang",
        description = if (batteryAllowed) "Tidak dibatasi" else "Izinkan berjalan di latar belakang agar adzan dan audio tidak dimatikan sistem.",
        granted = batteryAllowed,
        actionLabel = "Izinkan Baterai Tanpa Batas",
        onAction = onOpenBatterySettings,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Aktifkan alarm 5 waktu sholat", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Bisa diubah per waktu nanti di tab Sholat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = allAlarmsEnabled, onCheckedChange = onToggleAllAlarms)
        }
    }
    if (allAlarmsEnabled && !exactAllowed) {
        Text(
            "Tanpa alarm presisi, sistem memakai mode hemat daya sehingga adzan bisa bergeser beberapa menit.",
            style = MaterialTheme.typography.bodySmall,
            color = extra.onWarningContainer,
        )
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val extra = LocalExtraColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (granted) MaterialTheme.colorScheme.surface else extra.warningContainer,
        shape = MaterialTheme.shapes.large,
        border = if (granted) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(if (granted) R.drawable.ic_check else R.drawable.ic_warning),
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.primary else extra.onWarningContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (granted) "$title · Aktif" else "$title · Belum aktif",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (granted) MaterialTheme.colorScheme.onSurface else extra.onWarningContainer,
                )
            }
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.onSurfaceVariant else extra.onWarningContainer,
            )
            if (!granted) {
                OutlinedButton(
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, extra.onWarningContainer),
                    onClick = onAction,
                ) {
                    Text(actionLabel, color = extra.onWarningContainer)
                }
            }
        }
    }
}

/**
 * Shared test controls for adzan (regular + Fajr) and Al-Fatihah murottal.
 * Used in both Setup Wizard step 4 and Saved/Settings.
 */
@Composable
fun AudioTestSection(
    alFatihah: SurahSummary?,
    selectedQariId: String,
    downloader: AudioDownloader,
    audioRevision: Int,
    playback: PlaybackState,
    downloadProgress: Float?,
    onSelectQari: (String) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val adzanRunning by AdzanService.isRunning.collectAsState()
    val adzanLabel by AdzanService.activeLabel.collectAsState()
    var showQariDialog by remember { mutableStateOf(false) }

    val mediaId = "$selectedQariId:1"
    val isQuranPlaying = playback.mediaId == mediaId && playback.isPlaying
    val isDownloaded = remember(selectedQariId, audioRevision) {
        downloader.isDownloaded(selectedQariId, 1)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Suara Adzan (offline, volume alarm)", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (adzanRunning) "Sedang memutar: ${adzanLabel ?: "Adzan"}" else "Putar adzan biasa atau Subuh untuk memastikan volume alarm dan tombol Hentikan bekerja.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (adzanRunning) {
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = { AdzanService.stop(context) },
                ) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Hentikan Adzan")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { AdzanService.startTest(context, PrayerSlot.DZUHUR) },
                    ) {
                        Text("Adzan Biasa")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { AdzanService.startTest(context, PrayerSlot.SUBUH) },
                    ) {
                        Text("Adzan Subuh")
                    }
                }
            }

            HorizontalDivider(color = extra.divider)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showQariDialog = true }
                    .padding(vertical = 2.dp),
            ) {
                Text("Audio Al-Qur'an (Al-Fatihah)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${QariCatalog.byId(selectedQariId).name} · ${if (isDownloaded) "Siap offline" else "Streaming online"} · Ketuk ganti qari",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "Mengunduh Al-Fatihah (${(downloadProgress * 100).toInt()}%)...",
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
                    enabled = alFatihah != null,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = { alFatihah?.let(onPlayTestQuran) },
                ) {
                    Icon(
                        painterResource(if (isQuranPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isQuranPlaying) "Jeda" else "Putar")
                }
                if (!isDownloaded && downloadProgress == null) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = alFatihah != null,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { alFatihah?.let(onDownloadTestQuran) },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh")
                    }
                }
            }
        }
    }

    if (showQariDialog) {
        AlertDialog(
            onDismissRequest = { showQariDialog = false },
            title = { Text("Pilih Qari") },
            text = {
                Column {
                    QariCatalog.all.forEach { qari ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectQari(qari.id)
                                    showQariDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = qari.id == selectedQariId,
                                onClick = {
                                    onSelectQari(qari.id)
                                    showQariDialog = false
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(qari.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQariDialog = false }) { Text("Tutup") }
            },
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife")
fun openBatteryOptimizationSettings(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    runCatching { context.startActivity(direct) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}
