package id.mushafku.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import id.mushafku.R
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.ui.theme.CardShape
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AppTab(val label: String, val iconRes: Int) {
    QURAN("Qur'an", R.drawable.ic_nav_quran),
    PRAYER("Sholat", R.drawable.ic_nav_prayer),
    QIBLA("Kiblat", R.drawable.ic_nav_qibla),
    SAVED("Simpan", R.drawable.ic_bookmark),
    SETTINGS("Setelan", R.drawable.ic_settings),
}

// Bar height above system navigation bar: 52dp min item + 8dp row padding + 28dp outer padding + 8dp clearance.
private val FloatingBarClearance = 96.dp
val MiniPlayerClearance = 76.dp

@Composable
fun floatingBarBottomSpace(showMiniPlayer: Boolean = false): Dp =
    FloatingBarClearance +
        (if (showMiniPlayer) MiniPlayerClearance else 0.dp) +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

internal const val PILL_SELECTED_WEIGHT = 2.2f

internal fun pillTabBoundsPx(
    rowWidthPx: Float,
    tabCount: Int,
    selectedIndex: Int,
    minTabWidthPx: Float = 0f,
): List<Pair<Float, Float>> {
    if (tabCount <= 0 || rowWidthPx <= 0f) return emptyList()
    val safeSelected = selectedIndex.coerceIn(0, tabCount - 1)
    val totalWeight = tabCount + (PILL_SELECTED_WEIGHT - 1f)
    val raw = FloatArray(tabCount) { i ->
        val w = if (i == safeSelected) PILL_SELECTED_WEIGHT else 1f
        rowWidthPx * (w / totalWeight)
    }
    // Mirror Row's widthIn(min = 48.dp) clamping on narrow screens so drag hit targets stay aligned.
    val minW = minTabWidthPx.coerceAtMost(rowWidthPx / tabCount)
    var deficit = 0f
    for (i in 0 until tabCount) {
        if (raw[i] < minW) {
            deficit += minW - raw[i]
            raw[i] = minW
        }
    }
    if (deficit > 0f && raw[safeSelected] > minW) {
        raw[safeSelected] = (raw[safeSelected] - deficit).coerceAtLeast(minW)
    }
    var x = 0f
    return List(tabCount) { i ->
        val start = x
        x += raw[i]
        start to x
    }
}

internal fun resolvePillDragTarget(
    xPx: Float,
    rowWidthPx: Float,
    tabCount: Int,
    selectedIndex: Int,
    minTabWidthPx: Float = 0f,
): Int? {
    val bounds = pillTabBoundsPx(rowWidthPx, tabCount, selectedIndex, minTabWidthPx)
    if (bounds.isEmpty()) return null
    return bounds.indexOfFirst { (l, r) -> xPx >= l && xPx < r }
        .takeIf { it >= 0 }
        ?: bounds.indices.minByOrNull { i ->
            val (l, r) = bounds[i]
            abs(xPx - (l + r) * 0.5f)
        }
}

/**
 * Floating expanding pill navigation bar modeled after KernelSU-Next (GPL-3.0):
 * active tab smoothly expands to show icon + label, unselected tabs stay compact
 * icon circles, and dragging across the active pill scrubs between tabs.
 */
@Composable
fun FloatingPillNavBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = AppTab.entries
    val selectedIndex = activeTab.ordinal
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    var isDraggingPill by remember { mutableStateOf(false) }
    var dragTargetIndex by remember { mutableIntStateOf(selectedIndex) }
    var dragOriginSelectedIndex by remember { mutableIntStateOf(selectedIndex) }
    var dragRowWidthPx by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
    ) {
        val horizontalPad = when {
            maxWidth > 600.dp -> 32.dp
            maxWidth > 400.dp -> 24.dp
            else -> 12.dp
        }
        val barWidth = minOf(maxWidth - horizontalPad * 2, 440.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.width(barWidth),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                // Single focal floating element per antislop-ui; tonal surface replaces wireframe border.
                shadowElevation = 4.dp,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp)
                        .selectableGroup()
                        .pointerInput(Unit) {
                            val minTabWidthPx = with(density) { 48.dp.toPx() }
                            val pad = with(density) { 20.dp.toPx() }
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val rowW = size.width.toFloat()
                                    val bounds = pillTabBoundsPx(rowW, tabs.size, currentSelectedIndex, minTabWidthPx)
                                    val activeBounds = bounds.getOrNull(currentSelectedIndex) ?: return@detectDragGestures
                                    if (offset.x in (activeBounds.first - pad)..(activeBounds.second + pad)) {
                                        // Use settled weights instead of mid-spring layout bounds so fast grabs stay accurate.
                                        dragOriginSelectedIndex = currentSelectedIndex
                                        dragRowWidthPx = rowW
                                        isDraggingPill = true
                                        dragTargetIndex = currentSelectedIndex
                                    }
                                },
                                onDragEnd = {
                                    if (isDraggingPill) {
                                        currentOnSelectTab(tabs[dragTargetIndex])
                                        isDraggingPill = false
                                    }
                                },
                                onDragCancel = { isDraggingPill = false },
                                onDrag = { change, _ ->
                                    if (isDraggingPill) {
                                        change.consume()
                                        val nextIdx = resolvePillDragTarget(
                                            xPx = change.position.x,
                                            rowWidthPx = dragRowWidthPx,
                                            tabCount = tabs.size,
                                            selectedIndex = dragOriginSelectedIndex,
                                            minTabWidthPx = minTabWidthPx,
                                        ) ?: return@detectDragGestures
                                        if (nextIdx != dragTargetIndex) {
                                            dragTargetIndex = nextIdx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = index == if (isDraggingPill) dragTargetIndex else selectedIndex
                        // Drive weight, surface, tint, and label from one critically damped spring so nothing pops or desyncs.
                        val selectionFraction by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = 550f),
                            label = "pillTabSelection",
                        )
                        val clamped = selectionFraction.coerceIn(0f, 1f)
                        val weight = 1f + (PILL_SELECTED_WEIGHT - 1f) * clamped
                        val containerColor = lerp(
                            Color.Transparent,
                            MaterialTheme.colorScheme.secondaryContainer,
                            clamped,
                        )
                        val contentColor = lerp(
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                            clamped,
                        )
                        val labelReveal = ((clamped - 0.35f) / 0.65f).coerceIn(0f, 1f)

                        Surface(
                            selected = isSelected,
                            onClick = { onSelectTab(tab) },
                            modifier = Modifier
                                .weight(weight)
                                .widthIn(min = 48.dp)
                                .semantics {
                                    role = Role.Tab
                                    // Avoid reading the tab name twice when the label Text is visible.
                                    contentDescription = tab.label
                                },
                            shape = CircleShape,
                            color = containerColor,
                            contentColor = contentColor,
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (labelReveal > 0.01f) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clipToBounds()
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints.copy(minWidth = 0))
                                                val width = (placeable.width * labelReveal).roundToInt()
                                                layout(width, placeable.height) {
                                                    placeable.placeRelative(0, 0)
                                                }
                                            }
                                            .graphicsLayer { alpha = labelReveal }
                                            .clearAndSetSemantics {},
                                    ) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun ThemeMode.displayLabel(): String = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Terang"
    ThemeMode.DARK -> "Gelap"
}

@ExperimentalMaterial3Api
@Composable
fun segmentedButtonColors(
    inactiveContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    activeBorderColor = MaterialTheme.colorScheme.outline,
    inactiveContainerColor = inactiveContainerColor,
    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveBorderColor = MaterialTheme.colorScheme.outline,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePreferenceSection(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tema", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = ThemeMode.entries
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = themeMode == mode,
                    onClick = { onThemeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    colors = segmentedButtonColors(),
                    icon = {},
                    label = {
                        Text(
                            mode.displayLabel(),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CardShape,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = dynamicColorEnabled,
                            role = Role.Switch,
                            onValueChange = onDynamicColorChange,
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Tema dinamis (Monet)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Ikuti warna wallpaper Material You.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = dynamicColorEnabled, onCheckedChange = null)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateChannelSegmentedRow(
    updateChannel: UpdateChannel,
    onUpdateChannelChange: (UpdateChannel) -> Unit,
    inactiveContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val channels = UpdateChannel.entries
        channels.forEachIndexed { index, ch ->
            SegmentedButton(
                selected = updateChannel == ch,
                onClick = { onUpdateChannelChange(ch) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = channels.size),
                colors = segmentedButtonColors(inactiveContainerColor = inactiveContainerColor),
                icon = {},
                label = {
                    Text(
                        "Jalur ${ch.label}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
fun GlobalMiniPlayer(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 16.dp),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onOpen)
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isBuffering) "Memuat audio... · $subtitle" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (isPlaying) "Jeda murottal" else "Putar murottal",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onStop) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Hentikan murottal",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = "package:${context.packageName}".toUri()
    }
    runCatching { context.startActivity(intent) }
}

fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    if (runCatching { context.startActivity(intent) }.isFailure) {
        openAppDetailsSettings(context)
    }
}

fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    runCatching { context.startActivity(intent) }
}

fun shouldOpenSettingsForPermission(
    context: Context,
    permission: String,
    askedBefore: Boolean,
): Boolean {
    if (!askedBefore) return false
    val activity = context.findActivity() ?: return false
    return !activity.shouldShowRequestPermissionRationale(permission)
}

fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) ?: true

@SuppressLint("BatteryLife")
fun openBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = "package:${context.packageName}".toUri()
    }
    if (runCatching { context.startActivity(requestIntent) }.isFailure) {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}

fun canInstallApk(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

fun promptInstallUnknownApps(context: Context, onMessage: (String) -> Unit) {
    onMessage("Izinkan 'Instal aplikasi tidak dikenal' di Setelan, lalu ketuk Unduh & Pasang lagi.")
    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
        data = "package:${context.packageName}".toUri()
    }
    runCatching { context.startActivity(settingsIntent) }
}

fun launchApkInstaller(context: Context, apkFile: File, onMessage: (String) -> Unit): Boolean {
    if (!canInstallApk(context)) {
        promptInstallUnknownApps(context, onMessage)
        return false
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }.onFailure {
        onMessage("Tidak dapat membuka installer APK: ${it.message}")
    }.isSuccess
}

/**
 * Prefers NETWORK_PROVIDER (fast indoors) before GPS_PROVIDER, with a 10 s timeout,
 * cancellation cleanup, and single-shot guard so callers never hang or leak listeners.
 */
@SuppressLint("MissingPermission")
suspend fun resolveSingleLocation(context: Context): Location? = suspendCancellableCoroutine { cont ->
    val lm = context.getSystemService(LocationManager::class.java) ?: run {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    val minLastKnownTimeMs = System.currentTimeMillis() - 60L * 60L * 1000L
    val bestLastKnown = providers
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .filter { it.hasAccuracy() && it.time >= minLastKnownTimeMs }
        .minByOrNull { it.accuracy }

    if (providers.isEmpty()) {
        cont.resume(bestLastKnown)
        return@suspendCancellableCoroutine
    }

    val done = AtomicBoolean(false)
    val lock = Any()
    val mainHandler = Handler(Looper.getMainLooper())
    var cancelSignal: CancellationSignal? = null
    var legacyListener: LocationListener? = null

    fun cleanup() {
        val signal: CancellationSignal?
        val listener: LocationListener?
        synchronized(lock) {
            signal = cancelSignal
            cancelSignal = null
            listener = legacyListener
            legacyListener = null
        }
        mainHandler.removeCallbacksAndMessages(null)
        signal?.cancel()
        listener?.let { runCatching { lm.removeUpdates(it) } }
    }

    fun finish(loc: Location?) {
        if (!done.compareAndSet(false, true)) return
        cleanup()
        if (cont.isActive) cont.resume(loc ?: bestLastKnown)
    }

    cont.invokeOnCancellation {
        if (done.compareAndSet(false, true)) cleanup()
    }

    mainHandler.postDelayed({ finish(bestLastKnown) }, 10_000L)

    fun tryProvider(index: Int) {
        val previous: LocationListener?
        synchronized(lock) {
            if (done.get()) return
            previous = legacyListener
            legacyListener = null
        }
        previous?.let { runCatching { lm.removeUpdates(it) } }
        if (index >= providers.size) {
            finish(bestLastKnown)
            return
        }
        val chosen = providers[index]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            val cancelled = synchronized(lock) {
                if (done.get()) true else {
                    cancelSignal = signal
                    false
                }
            }
            if (cancelled) {
                signal.cancel()
                return
            }
            runCatching {
                lm.getCurrentLocation(chosen, signal, ContextCompat.getMainExecutor(context)) { loc ->
                    if (loc != null) finish(loc) else tryProvider(index + 1)
                }
            }.onFailure { tryProvider(index + 1) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = finish(location)
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = tryProvider(index + 1)
            }
            val cancelled = synchronized(lock) {
                if (done.get()) true else {
                    legacyListener = listener
                    false
                }
            }
            if (cancelled) return
            @Suppress("DEPRECATION")
            runCatching {
                lm.requestSingleUpdate(chosen, listener, Looper.getMainLooper())
            }.onFailure { tryProvider(index + 1) }
        }
    }
    tryProvider(0)
}
