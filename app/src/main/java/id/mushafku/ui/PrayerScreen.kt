package id.mushafku.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import id.mushafku.data.CityPreset
import id.mushafku.data.SavedLocation
import id.mushafku.prayer.PrayerAlertMode
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.prayer.PrayerScheduler
import id.mushafku.prayer.PrayerSlot
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PrayerScreen(
    location: SavedLocation,
    cities: List<CityPreset>,
    alarmModes: Map<PrayerSlot, PrayerAlertMode>,
    onSelectCity: (CityPreset) -> Unit,
    onRequestGps: ((Boolean) -> Unit) -> Unit,
    onSetAlarmMode: (PrayerSlot, PrayerAlertMode) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extra = LocalExtraColors.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCityDialog by remember { mutableStateOf(false) }
    var modePickerSlot by remember { mutableStateOf<PrayerSlot?>(null) }
    var pendingNotifRequest by remember { mutableStateOf<Pair<PrayerSlot, PrayerAlertMode>?>(null) }
    var gpsLoading by remember { mutableStateOf(false) }
    var canExact by remember { mutableStateOf(PrayerScheduler.canScheduleExact(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canExact = PrayerScheduler.canScheduleExact(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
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
        val pending = pendingNotifRequest
        pendingNotifRequest = null
        if (granted && pending != null) {
            onSetAlarmMode(pending.first, pending.second)
        } else if (!granted) {
            onMessage("Izin notifikasi diperlukan untuk pengingat sholat.")
        }
    }

    val zoneId = remember(location.tz) {
        runCatching { ZoneId.of(location.tz) }.getOrDefault(ZoneId.systemDefault())
    }
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val schedule = remember(location.lat, location.lon, location.tz, today) {
        PrayerCalculator.calculate(location, today)
    }
    val next = remember(location.lat, location.lon, location.tz, nowMillis / 60_000L) {
        PrayerCalculator.nextPrayer(location, nowMillis)
    }
    val dateLabel = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID")))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Jadwal Sholat", style = MaterialTheme.typography.titleLarge)
        Text(
            dateLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            "${location.tz} · Kemenag RI (offline)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = {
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
                    ) {
                        Text(if (gpsLoading) "Memuat GPS..." else "Pakai GPS")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        onClick = { showCityDialog = true },
                    ) {
                        Text("Pilih Kota")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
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

        val hasAnyAdzan = alarmModes.values.any { it == PrayerAlertMode.ADZAN }
        if (hasAnyAdzan && !canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
                            "Alarm adzan bisa bergeser beberapa menit tanpa izin ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.onWarningContainer,
                        )
                    }
                    TextButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Text("Buka Setelan Alarm", color = extra.onWarningContainer)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                PrayerSlot.entries.forEachIndexed { idx, slot ->
                    val timeText = schedule.formatTime(schedule.prayers.getValue(slot))
                    val isNext = next.slot == slot
                    val mode = alarmModes[slot] ?: PrayerAlertMode.OFF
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
                                mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
        Spacer(Modifier.height(FloatingBarBottomSpace))
    }

    val activeSlot = modePickerSlot
    if (activeSlot != null) {
        val currentMode = alarmModes[activeSlot] ?: PrayerAlertMode.OFF
        AlertDialog(
            onDismissRequest = { modePickerSlot = null },
            title = { Text("Pengingat ${activeSlot.label}") },
            text = {
                Column {
                    PrayerAlertMode.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable {
                                    modePickerSlot = null
                                    if (option != PrayerAlertMode.OFF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            pendingNotifRequest = activeSlot to option
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            return@clickable
                                        }
                                    }
                                    onSetAlarmMode(activeSlot, option)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = option == currentMode,
                                onClick = {
                                    modePickerSlot = null
                                    if (option != PrayerAlertMode.OFF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            pendingNotifRequest = activeSlot to option
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            return@RadioButton
                                        }
                                    }
                                    onSetAlarmMode(activeSlot, option)
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    option.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { modePickerSlot = null }) { Text("Tutup") }
            },
        )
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
fun CityPickerDialog(
    cities: List<CityPreset>,
    onSelectCity: (CityPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val extra = LocalExtraColors.current
    var search by remember { mutableStateOf("") }
    val filtered = remember(cities, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) cities else cities.filter {
            it.name.lowercase().contains(q) || it.province.lowercase().contains(q)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Kota") },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Cari kota atau provinsi") },
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn {
                    items(filtered, key = { "${it.name}-${it.province}" }) { city ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

private fun formatCountdown(remainingMillis: Long): String {
    val totalSec = remainingMillis / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s)
}
