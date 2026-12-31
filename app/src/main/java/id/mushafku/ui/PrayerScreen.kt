package id.mushafku.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.mushafku.R
import id.mushafku.data.AppServices
import id.mushafku.data.CityPreset
import id.mushafku.data.SavedLocation
import id.mushafku.data.UserStore
import id.mushafku.prayer.AdzanService
import id.mushafku.prayer.IslamicCalendar
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerSlot
import id.mushafku.ui.theme.CardShape
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val IdPrayerDateFmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

private enum class PrayerViewMode(val label: String) {
    TODAY("Hari Ini"),
    IMSAKIYAH("Imsakiyah"),
    CALENDAR("Kalender"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerScreen(
    location: SavedLocation,
    cities: List<CityPreset>,
    citiesError: String? = null,
    alarmModes: Map<PrayerSlot, PrayerAlertMode>,
    offsetMinutes: Int,
    imsakReminderEnabled: Boolean,
    usingCustomRegularMuazin: Boolean = false,
    isActive: Boolean = true,
    bottomClearance: Dp = floatingBarBottomSpace(),
    onSelectCity: (CityPreset) -> Unit,
    onRequestGps: ((Boolean) -> Unit) -> Unit,
    onSetAlarmMode: (PrayerSlot, PrayerAlertMode) -> Unit,
    onOffsetMinutesChange: (Int) -> Unit,
    onImsakReminderChange: (Boolean) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var showCityDialog by remember { mutableStateOf(false) }
    var modePickerSlot by remember { mutableStateOf<PrayerSlot?>(null) }
    var pendingNotifKind by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNotifSlotKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNotifGranted by rememberSaveable { mutableStateOf(false) }
    var gpsLoading by remember { mutableStateOf(false) }
    var canExact by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }
    var isResumed by remember { mutableStateOf(true) }
    var viewModeName by rememberSaveable { mutableStateOf(PrayerViewMode.TODAY.name) }
    val viewMode = remember(viewModeName) {
        PrayerViewMode.entries.firstOrNull { it.name == viewModeName } ?: PrayerViewMode.TODAY
    }
    val adzanRunning by AdzanService.isRunning.collectAsState()
    val adzanLabel by AdzanService.activeLabel.collectAsState()
    val currentAdzanLabel by rememberUpdatedState(adzanLabel)
    var startedTestInDialog by remember { mutableStateOf(false) }
    val isTestAdzanRunning = adzanRunning && adzanLabel?.startsWith("Uji ") == true

    LaunchedEffect(adzanRunning) {
        if (!adzanRunning) startedTestInDialog = false
    }

    val stopTestAdzanIfNeeded: () -> Unit = {
        val label = currentAdzanLabel
        if (label?.startsWith("Uji ") == true || (startedTestInDialog && label == null)) {
            AdzanService.stop(context)
            startedTestInDialog = false
        }
    }

    val closeModePicker: () -> Unit = {
        stopTestAdzanIfNeeded()
        modePickerSlot = null
    }

    DisposableEffect(context) {
        onDispose { stopTestAdzanIfNeeded() }
    }

    LifecycleResumeEffect(context) {
        isResumed = true
        canExact = PrayerScheduler.canScheduleExact(context)
        nowMillis = System.currentTimeMillis()
        resumeTick++
        onPauseOrDispose { isResumed = false }
    }

    LaunchedEffect(isActive, isResumed, viewMode) {
        if (!isActive || !isResumed || viewMode != PrayerViewMode.TODAY) return@LaunchedEffect
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            gpsLoading = true
            onRequestGps { gpsLoading = false }
        } else {
            onMessage("Izin lokasi belum aktif. Pilih kota manual.")
            showCityDialog = true
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            pendingNotifGranted = true
        } else {
            pendingNotifKind = null
            pendingNotifSlotKey = null
            onMessage("Aktifkan izin notifikasi untuk menampilkan pengingat sholat.")
        }
    }

    val store = remember(context) { AppServices.store(context) }
    val applyAlertMode: (PrayerSlot, PrayerAlertMode) -> Unit = { slot, option ->
        when (option) {
            PrayerAlertMode.OFF -> {
                stopTestAdzanIfNeeded()
                AdzanService.cancelReminder(context, slot)
                onSetAlarmMode(slot, option)
                modePickerSlot = null
            }
            PrayerAlertMode.SILENT -> {
                stopTestAdzanIfNeeded()
                onSetAlarmMode(slot, option)
                AdzanService.cancelReminder(context, slot)
                AdzanService.showNormalReminder(context, slot)
                onMessage("Contoh notif biasa ${slot.label} dikirim.")
            }
            PrayerAlertMode.NOTIF_ADZAN -> {
                stopTestAdzanIfNeeded()
                onSetAlarmMode(slot, option)
                AdzanService.cancelReminder(context, slot)
                AdzanService.showAdzanNotification(context, slot)
                onMessage("Contoh notif adzan ${slot.label} dikirim. Geser untuk hentikan.")
            }
            PrayerAlertMode.ADZAN -> {
                onSetAlarmMode(slot, option)
                AdzanService.cancelReminder(context, slot)
                val started = AdzanService.startTest(context, slot)
                startedTestInDialog = started
                if (!started) {
                    onMessage("Gagal memulai uji adzan. Periksa izin notifikasi.")
                }
            }
        }
    }

    LaunchedEffect(pendingNotifGranted) {
        if (!pendingNotifGranted) return@LaunchedEffect
        val kind = pendingNotifKind
        val slotKey = pendingNotifSlotKey
        pendingNotifGranted = false
        pendingNotifKind = null
        pendingNotifSlotKey = null
        when {
            kind == "IMSAK" -> onImsakReminderChange(true)
            kind != null && slotKey != null -> {
                val slot = PrayerSlot.entries.firstOrNull { it.key == slotKey } ?: return@LaunchedEffect
                val mode = PrayerAlertMode.entries.firstOrNull { it.name == kind } ?: return@LaunchedEffect
                applyAlertMode(slot, mode)
            }
        }
    }

    val runWithNotifPermission: (String, String?, () -> Unit) -> Unit = { kind, slotKey, action ->
        if (!hasNotificationPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (shouldOpenSettingsForPermission(context, Manifest.permission.POST_NOTIFICATIONS, store.hasAskedPermission(UserStore.PERM_NOTIFICATIONS))) {
                onMessage("Buka Setelan Notifikasi untuk mengaktifkan pengingat sholat.")
                openAppNotificationSettings(context)
            } else {
                store.markPermissionAsked(UserStore.PERM_NOTIFICATIONS)
                pendingNotifKind = kind
                pendingNotifSlotKey = slotKey
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            action()
        }
    }

    val zoneId = remember(location.tz) { location.resolveZoneId() }
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val schedule = remember(location.lat, location.lon, location.tz, today, offsetMinutes) {
        PrayerCalculator.calculate(location, today, offsetMinutes)
    }
    var next by remember(location.lat, location.lon, location.tz, today, offsetMinutes, resumeTick) {
        mutableStateOf(PrayerCalculator.nextPrayer(location, nowMillis, offsetMinutes))
    }
    LaunchedEffect(nowMillis, next.epochMillis) {
        if (nowMillis >= next.epochMillis) {
            next = PrayerCalculator.nextPrayer(location, nowMillis, offsetMinutes)
        }
    }
    val dateLabel = remember(today) { today.format(IdPrayerDateFmt) }
    val todayHijri = remember(today) { IslamicCalendar.toHijri(today) }
    var ramadhanYear by rememberSaveable { mutableIntStateOf(IslamicCalendar.ramadhanYearFor(today)) }
    var calendarYear by rememberSaveable { mutableIntStateOf(todayHijri?.year ?: IslamicCalendar.ramadhanYearFor(today)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Jadwal Sholat", style = MaterialTheme.typography.titleLarge)
        Text(
            todayHijri?.let { "$dateLabel · ${it.format()}" } ?: dateLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = PrayerViewMode.entries
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = viewMode == mode,
                    onClick = { viewModeName = mode.name },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    colors = segmentedButtonColors(),
                    icon = {},
                    label = {
                        Text(
                            mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (viewMode) {
            PrayerViewMode.IMSAKIYAH -> ImsakiyahView(
                location = location,
                today = today,
                ramadhanYear = ramadhanYear,
                offsetMinutes = offsetMinutes,
                onYearChange = { ramadhanYear = it },
            )
            PrayerViewMode.CALENDAR -> MuslimCalendarView(
                today = today,
                hijriYear = calendarYear,
                onYearChange = { calendarYear = it },
            )
            PrayerViewMode.TODAY -> {

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = CardShape,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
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
                            if (offsetMinutes == 0) {
                                "${location.tz} · Kemenag RI (offline)"
                            } else {
                                val sign = if (offsetMinutes > 0) "+" else ""
                                "${location.tz} · Kemenag RI ($sign$offsetMinutes mnt)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = !gpsLoading,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = {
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
                    ) {
                        Text(if (gpsLoading) "Memuat GPS..." else "Pakai GPS")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { showCityDialog = true },
                    ) {
                        Text("Kota / Kab.")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CardShape,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Waktu berikutnya · ${next.slot.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    formatCountdown((next.epochMillis - nowMillis).coerceAtLeast(0L)),
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                Text(
                    "Imsak ${schedule.formatTime(schedule.imsakMillis)} · Terbit ${schedule.formatTime(schedule.sunriseMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        val needsExact = imsakReminderEnabled ||
            alarmModes.values.any { it != PrayerAlertMode.OFF }
        if (needsExact && !canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = extra.warningContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = extra.onWarningContainer,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Waktu pengingat bisa bergeser beberapa menit tanpa izin alarm presisi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.onWarningContainer,
                        )
                    }
                    TextButton(
                        onClick = { openExactAlarmSettings(context) },
                    ) {
                        Text("Buka Setelan Alarm", color = extra.onWarningContainer)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = CardShape,
        ) {
            Column {
                PrayerSlot.entries.forEachIndexed { idx, slot ->
                    val timeText = schedule.formatTime(schedule.prayers.getValue(slot))
                    val isNext = next.slot == slot
                    val mode = alarmModes[slot] ?: PrayerAlertMode.OFF
                    val modeDesc = if (mode == PrayerAlertMode.NOTIF_ADZAN && usingCustomRegularMuazin) {
                        "${mode.description}. Muazin unduhan hanya untuk Alarm adzan."
                    } else {
                        mode.description
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable { modePickerSlot = slot }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(
                                when (mode) {
                                    PrayerAlertMode.OFF -> R.drawable.ic_bell_off
                                    PrayerAlertMode.SILENT -> R.drawable.ic_nav_prayer
                                    PrayerAlertMode.NOTIF_ADZAN -> R.drawable.ic_volume
                                    PrayerAlertMode.ADZAN -> R.drawable.ic_bell
                                },
                            ),
                            contentDescription = null,
                            tint = if (mode == PrayerAlertMode.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (isNext) "${slot.label} (berikutnya)" else slot.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            Text(
                                modeDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                timeText,
                                style = TextStyle(
                                    fontSize = 17.sp,
                                    fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            Text(
                                mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (mode == PrayerAlertMode.OFF) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                    if (idx < PrayerSlot.entries.lastIndex) {
                        HorizontalDivider(color = extra.divider)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = CardShape,
        ) {
            Column {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Koreksi jadwal (ihtiyat)", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Geser semua waktu jika beda dengan masjid lokal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            enabled = offsetMinutes > PrayerCalculator.MIN_OFFSET_MIN,
                            modifier = Modifier.semantics { contentDescription = "Kurangi koreksi 1 menit" },
                            onClick = { onOffsetMinutesChange(offsetMinutes - 1) },
                        ) {
                            Text("−")
                        }
                        Text(
                            if (offsetMinutes > 0) "+$offsetMinutes mnt" else "$offsetMinutes mnt",
                            style = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                        TextButton(
                            enabled = offsetMinutes < PrayerCalculator.MAX_OFFSET_MIN,
                            modifier = Modifier.semantics { contentDescription = "Tambah koreksi 1 menit" },
                            onClick = { onOffsetMinutesChange(offsetMinutes + 1) },
                        ) {
                            Text("+")
                        }
                    }
                }
                HorizontalDivider(color = extra.divider)
                DisplayToggleRow(
                    title = "Pengingat Imsak",
                    subtitle = "Notifikasi 10 menit sebelum Subuh (${schedule.formatTime(schedule.imsakMillis)}).",
                    checked = imsakReminderEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            runWithNotifPermission("IMSAK", null) { onImsakReminderChange(true) }
                        } else {
                            onImsakReminderChange(false)
                        }
                    },
                )
            }
        }
            }
        }
        Spacer(Modifier.height(bottomClearance))
    }

    val activeSlot = modePickerSlot
    if (activeSlot != null) {
        val currentMode = alarmModes[activeSlot] ?: PrayerAlertMode.OFF
        val selectMode: (PrayerAlertMode) -> Unit = { option ->
            if (option == PrayerAlertMode.OFF) {
                applyAlertMode(activeSlot, option)
            } else {
                runWithNotifPermission(option.name, activeSlot.key) {
                    applyAlertMode(activeSlot, option)
                }
            }
        }
        AlertDialog(
            onDismissRequest = closeModePicker,
            title = { Text("Pengingat ${activeSlot.label}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Pilih opsi untuk langsung menguji notifikasi atau suaranya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Column(modifier = Modifier.selectableGroup()) {
                        PrayerAlertMode.entries.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .selectable(
                                        selected = option == currentMode,
                                        role = Role.RadioButton,
                                        onClick = { selectMode(option) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = option == currentMode,
                                    onClick = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        if (option == PrayerAlertMode.NOTIF_ADZAN && usingCustomRegularMuazin) {
                                            "${option.description}. Muazin unduhan hanya dipakai di Alarm adzan."
                                        } else {
                                            option.description
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = if (isTestAdzanRunning) {
                {
                    TextButton(onClick = stopTestAdzanIfNeeded) {
                        Text("Hentikan")
                    }
                }
            } else {
                null
            },
            confirmButton = {
                TextButton(onClick = closeModePicker) { Text("Tutup") }
            },
        )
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
fun CityPickerDialog(
    cities: List<CityPreset>,
    citiesError: String? = null,
    onSelectCity: (CityPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val extra = LocalExtraColors.current
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = remember(cities, search) {
        if (search.isBlank()) cities else cities.filter { matchesRegionQuery(it, search) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Kabupaten / Kota") },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Cari kabupaten, kota, atau provinsi") },
                    trailingIcon = if (search.isNotEmpty()) {
                        {
                            IconButton(onClick = { search = "" }) {
                                Icon(
                                    painterResource(R.drawable.ic_close),
                                    contentDescription = "Hapus pencarian",
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
                Spacer(Modifier.height(8.dp))
                when {
                    citiesError != null && cities.isEmpty() -> Row(
                        modifier = Modifier.padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            citiesError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    cities.isEmpty() -> Row(
                        modifier = Modifier.padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            "Memuat daftar wilayah...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    filtered.isEmpty() -> Text(
                        "Wilayah tidak ditemukan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    else -> LazyColumn {
                        items(filtered, key = { "${it.name}-${it.province}" }) { city ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectCity(city) }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(city.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${city.province} · ${city.tz}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = extra.divider)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

internal fun matchesRegionQuery(city: CityPreset, query: String): Boolean {
    val q = normalizeRegionText(query)
    if (q.isEmpty()) return true
    return normalizeRegionText(city.name).contains(q) ||
        normalizeRegionText(city.province).contains(q)
}

private fun normalizeRegionText(value: String): String =
    value.trim().lowercase(Locale.ROOT).replace("kabupaten", "kab").replace(".", "")

private fun formatCountdown(remainingMillis: Long): String {
    val totalSec = remainingMillis / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s)
}
