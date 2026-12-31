package id.mushafku.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.mushafku.R
import id.mushafku.data.AppServices
import id.mushafku.data.AudioDownloader
import id.mushafku.data.CityPreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.SavedLocation
import id.mushafku.data.SurahSummary
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.data.UserStore
import id.mushafku.prayer.AdzanService
import id.mushafku.prayer.MuazinCatalog
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerSlot
import id.mushafku.ui.theme.CardShape
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

private const val TOTAL_STEPS = 4

@Composable
fun SetupWizardScreen(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    updateChannel: UpdateChannel,
    location: SavedLocation,
    cities: List<CityPreset>,
    citiesError: String? = null,
    alarmModes: Map<PrayerSlot, PrayerAlertMode>,
    alFatihah: SurahSummary?,
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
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
    onCancelTestQuranDownload: (SurahSummary) -> Unit = {},
    onFinish: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { AppServices.store(context) }
    val extra = LocalExtraColors.current

    var step by rememberSaveable { mutableIntStateOf(0) }
    var showCityDialog by rememberSaveable { mutableStateOf(false) }
    var gpsLoading by remember { mutableStateOf(false) }
    var pendingEnableAllAlarms by remember { mutableStateOf(false) }

    BackHandler(enabled = step > 0) {
        if (step == TOTAL_STEPS - 1) AdzanService.stop(context)
        step--
    }

    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAllowed by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }
    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    LifecycleResumeEffect(context) {
        notifGranted = hasNotificationPermission(context)
        exactAllowed = PrayerScheduler.canScheduleExact(context)
        batteryAllowed = isIgnoringBatteryOptimizations(context)
        onPauseOrDispose { }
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
        val shouldEnableAll = pendingEnableAllAlarms
        pendingEnableAllAlarms = false
        notifGranted = granted
        if (granted) {
            if (shouldEnableAll) onSetAllAlarms(true)
        } else {
            onMessage("Izin notifikasi belum aktif. Aktifkan kapan saja di Setelan.")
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
                        } else if (
                            shouldOpenSettingsForPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                store.hasAskedPermission(UserStore.PERM_LOCATION),
                            )
                        ) {
                            onMessage("Izin lokasi ditolak permanen. Aktifkan di Setelan aplikasi atau pilih kota manual.")
                            openAppDetailsSettings(context)
                        } else {
                            store.markPermissionAsked(UserStore.PERM_LOCATION)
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
                    allAlarmsEnabled = alarmModes.values.all { it == PrayerAlertMode.ADZAN },
                    onRequestNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (
                                shouldOpenSettingsForPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                    store.hasAskedPermission(UserStore.PERM_NOTIFICATIONS),
                                )
                            ) {
                                onMessage("Buka Setelan Notifikasi untuk mengaktifkan izin.")
                                openAppNotificationSettings(context)
                            } else {
                                store.markPermissionAsked(UserStore.PERM_NOTIFICATIONS)
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                    onOpenExactSettings = { openExactAlarmSettings(context) },
                    onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
                    onToggleAllAlarms = { checked ->
                        if (checked && !notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (
                                shouldOpenSettingsForPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                    store.hasAskedPermission(UserStore.PERM_NOTIFICATIONS),
                                )
                            ) {
                                onMessage("Aktifkan izin notifikasi di Setelan aplikasi terlebih dahulu.")
                                openAppNotificationSettings(context)
                            } else {
                                store.markPermissionAsked(UserStore.PERM_NOTIFICATIONS)
                                pendingEnableAllAlarms = true
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            onSetAllAlarms(checked)
                        }
                    },
                )

                3 -> {
                    Text("Uji Suara Adzan & Al-Qur'an", style = MaterialTheme.typography.titleLarge)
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
                        selectedRegularMuazinId = selectedRegularMuazinId,
                        selectedFajrMuazinId = selectedFajrMuazinId,
                        downloader = downloader,
                        audioRevision = audioRevision,
                        playback = playback,
                        downloadProgress = downloadProgress,
                        onSelectQari = onSelectQari,
                        onPlayTestQuran = onPlayTestQuran,
                        onDownloadTestQuran = onDownloadTestQuran,
                        onCancelTestQuranDownload = onCancelTestQuranDownload,
                        onMessage = onMessage,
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
            citiesError = citiesError,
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
        "114 surat, terjemahan, tafsir Kemenag RI, jadwal sholat, kiblat, dan 2 suara adzan siap offline.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ThemePreferenceSection(
        themeMode = themeMode,
        dynamicColorEnabled = dynamicColorEnabled,
        onThemeChange = onThemeChange,
        onDynamicColorChange = onDynamicColorChange,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Jalur Update Aplikasi", style = MaterialTheme.typography.titleMedium)
        Text(
            "Stabil untuk rilis akhir; CI untuk versi uji coba terbaru.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        UpdateChannelSegmentedRow(
            updateChannel = updateChannel,
            onUpdateChannelChange = onUpdateChannelChange,
        )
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
    val zoneId = remember(location.tz) { location.resolveZoneId() }
    val today = remember(zoneId) { Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zoneId).toLocalDate() }
    val schedule = remember(location.lat, location.lon, location.tz, today) {
        PrayerCalculator.calculate(location, today)
    }

    Text("Lokasi & Jadwal Sholat", style = MaterialTheme.typography.titleLarge)
    Text(
        "Koordinat menghitung jadwal sholat Kemenag RI dan arah kiblat secara offline.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardShape,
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
                    enabled = !gpsLoading,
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
                    Text("Kota / Kab.")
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
internal fun PermissionsChecklist(onMessage: (String) -> Unit = {}) {
    val context = LocalContext.current
    val store = remember(context) { AppServices.store(context) }
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAllowed by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }
    var batteryAllowed by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    LifecycleResumeEffect(context) {
        notifGranted = hasNotificationPermission(context)
        exactAllowed = PrayerScheduler.canScheduleExact(context)
        batteryAllowed = isIgnoringBatteryOptimizations(context)
        onPauseOrDispose { }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { notifGranted = it }

    PermissionsChecklist(
        notifGranted = notifGranted,
        exactAllowed = exactAllowed,
        batteryAllowed = batteryAllowed,
        onRequestNotif = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (
                    shouldOpenSettingsForPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                        store.hasAskedPermission(UserStore.PERM_NOTIFICATIONS),
                    )
                ) {
                    onMessage("Buka Setelan Notifikasi untuk mengaktifkan izin.")
                    openAppNotificationSettings(context)
                } else {
                    store.markPermissionAsked(UserStore.PERM_NOTIFICATIONS)
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        },
        onOpenExactSettings = { openExactAlarmSettings(context) },
        onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
    )
}

@Composable
internal fun PermissionsChecklist(
    notifGranted: Boolean,
    exactAllowed: Boolean,
    batteryAllowed: Boolean,
    onRequestNotif: () -> Unit,
    onOpenExactSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    PermissionCard(
        title = "Izin Notifikasi",
        description = if (notifGranted) "" else "Wajib di Android 13+ agar pengingat sholat dan tombol Hentikan tampil.",
        granted = notifGranted,
        actionLabel = "Izinkan Notifikasi",
        onAction = onRequestNotif,
    )

    PermissionCard(
        title = "Alarm Presisi",
        description = if (exactAllowed) "" else "Wajib di Android 12+ agar waktu adzan tidak bergeser saat layar mati.",
        granted = exactAllowed,
        actionLabel = "Buka Setelan Alarm",
        onAction = onOpenExactSettings,
    )

    PermissionCard(
        title = "Baterai Latar Belakang",
        description = if (batteryAllowed) "Tidak dibatasi" else "Izinkan aplikasi berjalan di latar belakang agar sistem tidak menghentikan adzan dan audio.",
        granted = batteryAllowed,
        actionLabel = "Izinkan Baterai Tanpa Batas",
        onAction = onOpenBatterySettings,
    )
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
        "Aktifkan agar adzan berbunyi tepat waktu dan tombol Hentikan muncul di notifikasi.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    PermissionsChecklist(
        notifGranted = notifGranted,
        exactAllowed = exactAllowed,
        batteryAllowed = batteryAllowed,
        onRequestNotif = onRequestNotif,
        onOpenExactSettings = onOpenExactSettings,
        onOpenBatterySettings = onOpenBatterySettings,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardShape,
    ) {
        DisplayToggleRow(
            title = "Aktifkan alarm 5 waktu sholat",
            subtitle = "Bisa diatur per waktu (Mati / Notif saja / Adzan) di tab Sholat.",
            checked = allAlarmsEnabled,
            onCheckedChange = onToggleAllAlarms,
        )
    }
    if (allAlarmsEnabled && !exactAllowed) {
        Text(
            "Tanpa alarm presisi, waktu adzan bisa bergeser beberapa menit.",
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
        color = if (granted) MaterialTheme.colorScheme.surfaceContainer else extra.warningContainer,
        shape = CardShape,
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
            if (description.isNotEmpty()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (granted) MaterialTheme.colorScheme.onSurfaceVariant else extra.onWarningContainer,
                )
            }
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
 * Used in both Setup Wizard step 4 and Settings.
 */
@Composable
fun AudioTestSection(
    alFatihah: SurahSummary?,
    selectedQariId: String,
    selectedRegularMuazinId: String,
    selectedFajrMuazinId: String,
    downloader: AudioDownloader,
    audioRevision: Int,
    playback: PlaybackState,
    downloadProgress: Float?,
    onSelectQari: (String) -> Unit,
    onPlayTestQuran: (SurahSummary) -> Unit,
    onDownloadTestQuran: (SurahSummary) -> Unit,
    onCancelTestQuranDownload: (SurahSummary) -> Unit = {},
    onMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val regularMuazin = MuazinCatalog.regularById(selectedRegularMuazinId)
    val fajrMuazin = MuazinCatalog.fajrById(selectedFajrMuazinId)
    val adzanRunning by AdzanService.isRunning.collectAsState()
    val adzanLabel by AdzanService.activeLabel.collectAsState()
    val currentAdzanLabel by rememberUpdatedState(adzanLabel)
    var showQariDialog by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        onDispose {
            if (currentAdzanLabel?.startsWith("Uji ") == true) {
                AdzanService.stop(context)
            }
        }
    }

    val mediaId = "$selectedQariId:1"
    val isQuranPlaying = playback.mediaId == mediaId && playback.isPlaying
    var isDownloaded by remember(selectedQariId, downloader) { mutableStateOf(false) }
    LaunchedEffect(selectedQariId, audioRevision, downloader) {
        isDownloaded = withContext(Dispatchers.IO) {
            downloader.isDownloaded(selectedQariId, 1)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardShape,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Suara Adzan", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (adzanRunning) "Sedang memutar: ${adzanLabel ?: "Adzan"}" else "Putar lewat volume alarm untuk mengecek suara dan tombol Hentikan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Dzuhur–Isya: ${regularMuazin.name} · Subuh: ${if (fajrMuazin.id == MuazinCatalog.FAJR_FOLLOW_REGULAR_ID) regularMuazin.name else fajrMuazin.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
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
                        onClick = {
                            if (!AdzanService.startTest(context, PrayerSlot.DZUHUR)) {
                                onMessage("Gagal memulai uji adzan. Periksa izin notifikasi.")
                            }
                        },
                    ) {
                        Text("Dzuhur–Isya")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = {
                            if (!AdzanService.startTest(context, PrayerSlot.SUBUH)) {
                                onMessage("Gagal memulai uji adzan Subuh. Periksa izin notifikasi.")
                            }
                        },
                    ) {
                        Text("Adzan Subuh")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = {
                        if (!hasNotificationPermission(context)) {
                            onMessage("Aktifkan izin notifikasi terlebih dahulu untuk menguji Notif adzan.")
                        } else {
                            AdzanService.showAdzanNotification(context, PrayerSlot.DZUHUR)
                            onMessage("Notif adzan dikirim. Geser notifikasi untuk menghentikan suara.")
                        }
                    },
                ) {
                    Text("Uji Notif Adzan")
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = {
                        if (!hasNotificationPermission(context)) {
                            onMessage("Aktifkan izin notifikasi terlebih dahulu untuk menguji notifikasi biasa.")
                        } else {
                            AdzanService.showNormalReminder(context, PrayerSlot.DZUHUR)
                            onMessage("Notif biasa dikirim.")
                        }
                    },
                ) {
                    Text("Uji Notif Biasa")
                }
            }

            HorizontalDivider(color = extra.divider)

            val audioStateLabel = when {
                downloadProgress != null -> "Mengunduh..."
                isDownloaded -> "Siap offline"
                else -> "Streaming online"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Audio Al-Qur'an (Al-Fatihah)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${QariCatalog.byId(selectedQariId).name} · $audioStateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showQariDialog = true }) {
                    Text("Ganti Qari")
                }
            }
            if (downloadProgress != null) {
                if (downloadProgress < 0f) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "Mengunduh Al-Fatihah...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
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
                if (downloadProgress != null) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = alFatihah != null,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { alFatihah?.let(onCancelTestQuranDownload) },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Batal")
                    }
                } else if (!isDownloaded) {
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
        QariPickerDialog(
            selectedQariId = selectedQariId,
            onSelectQari = { id ->
                onSelectQari(id)
                showQariDialog = false
            },
            onDismiss = { showQariDialog = false },
        )
    }
}
