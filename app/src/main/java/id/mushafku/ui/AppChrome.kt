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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import id.mushafku.R
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class AppTab(val label: String, val iconRes: Int) {
    QURAN("Qur'an", R.drawable.ic_nav_quran),
    PRAYER("Sholat", R.drawable.ic_nav_prayer),
    QIBLA("Kiblat", R.drawable.ic_nav_qibla),
    SAVED("Simpan", R.drawable.ic_bookmark),
    SETTINGS("Setelan", R.drawable.ic_settings),
}

val FloatingBarBottomSpace = 96.dp

@Composable
fun FloatingPillNavBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            // Single focal elevation element allowed by antislop-ui so the pill truly floats over content.
            shadowElevation = 6.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    val contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val pillShape = RoundedCornerShape(24.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(pillShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                            )
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { onSelectTab(tab) }
                            .padding(horizontal = 2.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = contentColor,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
