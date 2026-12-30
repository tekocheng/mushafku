package id.mushafku.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import id.mushafku.R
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

val FloatingBarBottomSpace = 100.dp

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
    var isDraggingPill by remember { mutableStateOf(false) }
    var dragTargetIndex by remember { mutableIntStateOf(selectedIndex) }
    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }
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
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                // Single focal floating element per antislop-ui.
                shadowElevation = 4.dp,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp)
                        .selectableGroup()
                        .pointerInput(selectedIndex) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    itemBounds[selectedIndex]?.let { bounds ->
                                        val pad = with(density) { 20.dp.toPx() }
                                        if (offset.x in (bounds.left - pad)..(bounds.right + pad)) {
                                            isDraggingPill = true
                                            dragTargetIndex = selectedIndex
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (isDraggingPill) {
                                        onSelectTab(tabs[dragTargetIndex])
                                        isDraggingPill = false
                                    }
                                },
                                onDragCancel = { isDraggingPill = false },
                                onDrag = { change, _ ->
                                    if (isDraggingPill) {
                                        change.consume()
                                        val x = change.position.x
                                        val target = itemBounds.entries.firstOrNull { (_, b) ->
                                            x >= b.left && x < b.right
                                        } ?: itemBounds.entries.minByOrNull { (_, b) ->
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
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
                            label = "pillTabWeight",
                        )
                        val containerColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                            animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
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
                                .semantics { contentDescription = tab.label },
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
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 450f),
                                    ) + fadeIn(),
                                    exit = shrinkHorizontally(
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
                                    ) + fadeOut(),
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

fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

fun launchApkInstaller(context: Context, apkFile: File, onMessage: (String) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        onMessage("Izinkan 'Instal aplikasi tidak dikenal' di Setelan, lalu ketuk Unduh & Pasang lagi.")
        val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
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

    val chosen = providers.first()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val signal = CancellationSignal()
        cancelSignal = signal
        runCatching {
            lm.getCurrentLocation(chosen, signal, ContextCompat.getMainExecutor(context)) { loc ->
                finish(loc)
            }
        }.onFailure { finish(bestLastKnown) }
    } else {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = finish(location)
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = finish(bestLastKnown)
        }
        legacyListener = listener
        @Suppress("DEPRECATION")
        runCatching {
            lm.requestSingleUpdate(chosen, listener, Looper.getMainLooper())
        }.onFailure { finish(bestLastKnown) }
    }
}
