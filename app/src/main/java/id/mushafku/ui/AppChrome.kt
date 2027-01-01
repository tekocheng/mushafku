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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import id.mushafku.R
import id.mushafku.data.NavBarStyle
import id.mushafku.data.ThemeMode
import id.mushafku.data.UpdateChannel
import id.mushafku.ui.theme.CardShape
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

enum class AppTab(val label: String, val iconRes: Int) {
    QURAN("Qur'an", R.drawable.ic_nav_quran),
    PRAYER("Sholat", R.drawable.ic_nav_prayer),
    QIBLA("Kiblat", R.drawable.ic_nav_qibla),
    SAVED("Simpan", R.drawable.ic_bookmark),
    SETTINGS("Setelan", R.drawable.ic_settings),
}

// Bar height above system navigation bar: 56dp pill + 20dp vertical pad + 8dp clearance, or 64dp docked bar + 8dp.
private val FloatingBarClearance = 84.dp
private val CompactBarClearance = 72.dp
val MiniPlayerClearance = 76.dp

@Composable
fun floatingBarBottomSpace(
    showMiniPlayer: Boolean = false,
    navBarStyle: NavBarStyle = NavBarStyle.PILL,
): Dp =
    (if (navBarStyle == NavBarStyle.BAR) CompactBarClearance else FloatingBarClearance) +
        (if (showMiniPlayer) MiniPlayerClearance else 0.dp) +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * Compact floating icon pill modeled after Kuro's MinimalPillNavBar:
 * equal-width tabs stay stationary while one indicator tracks HorizontalPager in the draw phase.
 */
@Composable
fun FloatingPillNavBar(
    selectedIndex: Int,
    pagePositionProvider: () -> Float,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = AppTab.entries
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val pillSurface = scheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.95f else 0.97f)
    val pillBorder = scheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.45f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .height(56.dp),
            shape = CircleShape,
            color = pillSurface,
            border = BorderStroke(0.75.dp, pillBorder),
            // Single focal floating element per antislop-ui.
            shadowElevation = 6.dp,
            tonalElevation = 0.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val tabWidthDp = maxWidth / tabs.size
                val tabWidthPx = with(density) { tabWidthDp.toPx() }
                val indicatorWidth = (tabWidthDp - 4.dp).coerceAtLeast(48.dp)

                Box(
                    modifier = Modifier
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val pos = pagePositionProvider().coerceIn(0f, tabs.lastIndex.toFloat())
                            translationX = dir * pos * tabWidthPx
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = indicatorWidth, height = 44.dp)
                            .clip(CircleShape)
                            .background(scheme.secondaryContainer),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val selected = idx == selectedIndex
                        val iconColor by animateColorAsState(
                            targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = 180),
                            label = "pillIconColor",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    onClick = { onSelectTab(tab) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = tab.label,
                                tint = iconColor,
                                modifier = Modifier.size(if (selected) 22.dp else 20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactBottomNavBar(
    selectedIndex: Int,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = AppTab.entries
    val scheme = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = scheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = extra.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex
                    val indicatorColor by animateColorAsState(
                        targetValue = if (selected) scheme.secondaryContainer else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "compactNavIndicator",
                    )
                    val iconColor by animateColorAsState(
                        targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        animationSpec = tween(durationMillis = 180),
                        label = "compactNavIcon",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                        animationSpec = tween(durationMillis = 180),
                        label = "compactNavText",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelectTab(tab) },
                            )
                            .padding(horizontal = 2.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 26.dp)
                                .clip(CircleShape)
                                .background(indicatorColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
