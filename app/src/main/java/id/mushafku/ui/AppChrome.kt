package id.mushafku.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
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
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class AppTab(val label: String, val iconRes: Int) {
    QURAN("Qur'an", R.drawable.ic_nav_quran),
    PRAYER("Sholat", R.drawable.ic_nav_prayer),
    QIBLA("Kiblat", R.drawable.ic_nav_qibla),
    SAVED("Simpan", R.drawable.ic_bookmark),
    SETTINGS("Setelan", R.drawable.ic_settings),
}

// Bar height above system navigation bar: 52dp min item + 8dp row padding + 28dp outer padding + 8dp clearance.
private val FloatingBarClearance = 96.dp

@Composable
fun floatingBarBottomSpace(): Dp =
    FloatingBarClearance + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }
    val dragStartBounds = remember { mutableStateMapOf<Int, Rect>() }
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
            else -> 16.dp
        }
        val barWidth = minOf(maxWidth - horizontalPad * 2, 420.dp)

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
                            detectDragGestures(
                                onDragStart = { offset ->
                                    itemBounds[currentSelectedIndex]?.let { bounds ->
                                        val pad = with(density) { 20.dp.toPx() }
                                        if (offset.x in (bounds.left - pad)..(bounds.right + pad)) {
                                            // Snapshot bounds so spring weight resizing during scrub does not jitter hit targets.
                                            dragStartBounds.clear()
                                            dragStartBounds.putAll(itemBounds)
                                            isDraggingPill = true
                                            dragTargetIndex = currentSelectedIndex
                                        }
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
                                        val x = change.position.x
                                        val boundsMap = if (dragStartBounds.isNotEmpty()) dragStartBounds else itemBounds
                                        val target = boundsMap.entries.firstOrNull { (_, b) ->
                                            x >= b.left && x < b.right
                                        } ?: boundsMap.entries.minByOrNull { (_, b) ->
                                            abs(x - b.center.x)
                                        }
                                        val nextIdx = target?.key ?: return@detectDragGestures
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
                        val weight by animateFloatAsState(
                            targetValue = if (isSelected) 2.2f else 1f,
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 700f),
                            label = "pillTabWeight",
                        )
                        val containerColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                            animationSpec = spring(dampingRatio = 1f, stiffness = 750f),
                            label = "pillTabColor",
                        )
                        val contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            modifier = Modifier
                                .weight(weight)
                                .onGloballyPositioned { coords ->
                                    val pos = coords.positionInParent()
                                    itemBounds[index] = Rect(
                                        left = pos.x,
                                        top = pos.y,
                                        right = pos.x + coords.size.width,
                                        bottom = pos.y + coords.size.height,
                                    )
                                }
                                .clip(CircleShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = { onSelectTab(tab) },
                                )
                                .semantics {
                                    // Avoid reading the tab name twice when the label Text is visible.
                                    if (!isSelected) contentDescription = tab.label
                                },
                            shape = CircleShape,
                            color = containerColor,
                            contentColor = contentColor,
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = expandHorizontally(
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 750f),
                                    ) + fadeIn(spring(stiffness = 750f)),
                                    exit = shrinkHorizontally(
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 750f),
                                    ) + fadeOut(spring(stiffness = 750f)),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        activeBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    icon = {},
                    label = {
                        Text(
                            mode.displayLabel(),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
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
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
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
                    Switch(checked = dynamicColorEnabled, onCheckedChange = onDynamicColorChange)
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
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    activeBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    inactiveContainerColor = inactiveContainerColor,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                icon = {},
                label = {
                    Text(
                        "Jalur ${ch.label}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = "package:${context.packageName}".toUri()
    }
    runCatching { context.startActivity(intent) }
}

fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun launchApkInstaller(context: Context, apkFile: File, onMessage: (String) -> Unit) {
    if (!context.packageManager.canRequestPackageInstalls()) {
        onMessage("Izinkan 'Instal aplikasi tidak dikenal' di Setelan, lalu ketuk Unduh & Pasang lagi.")
        val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = "package:${context.packageName}".toUri()
        }
        runCatching { context.startActivity(settingsIntent) }
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(installIntent) }
        .onFailure { onMessage("Tidak dapat membuka installer APK: ${it.message}") }
}

/**
 * Prefers NETWORK_PROVIDER (fast indoors) before GPS_PROVIDER, with a 10 s timeout
 * and single-shot guard so callers never hang waiting for a cold GPS fix.
 */
@SuppressLint("MissingPermission")
fun resolveSingleLocation(context: Context, onResult: (Location?) -> Unit) {
    val lm = context.getSystemService(LocationManager::class.java) ?: run {
        onResult(null)
        return
    }
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    val bestLastKnown = providers
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .minByOrNull { it.accuracy }

    if (providers.isEmpty()) {
        onResult(bestLastKnown)
        return
    }

    val done = AtomicBoolean(false)
    val mainHandler = Handler(Looper.getMainLooper())
    var cancelSignal: CancellationSignal? = null
    var legacyListener: LocationListener? = null

    fun finish(loc: Location?) {
        if (!done.compareAndSet(false, true)) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post { onResult(loc ?: bestLastKnown) }
    }

    val timeout = Runnable {
        cancelSignal?.cancel()
        legacyListener?.let { runCatching { lm.removeUpdates(it) } }
        finish(bestLastKnown)
    }
    mainHandler.postDelayed(timeout, 10_000L)

    fun tryProvider(index: Int) {
        if (done.get()) return
        if (index >= providers.size) {
            finish(bestLastKnown)
            return
        }
        val chosen = providers[index]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cancelSignal = signal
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
            legacyListener = listener
            @Suppress("DEPRECATION")
            runCatching {
                lm.requestSingleUpdate(chosen, listener, Looper.getMainLooper())
            }.onFailure { tryProvider(index + 1) }
        }
    }
    tryProvider(0)
}
