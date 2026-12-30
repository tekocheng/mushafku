package id.mushafku.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mushafku.R
import id.mushafku.data.SavedLocation
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.qibla.CompassAccuracy
import id.mushafku.qibla.CompassState
import id.mushafku.qibla.HeadingMath
import id.mushafku.qibla.QiblaSensor
import id.mushafku.ui.theme.LocalExtraColors
import java.util.Locale

@Composable
fun QiblaScreen(
    location: SavedLocation,
) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val qiblaDeg = remember(location.lat, location.lon) {
        PrayerCalculator.qiblaDirectionDegrees(location.lat, location.lon)
    }
    var compass by remember { mutableStateOf(CompassState()) }

    DisposableEffect(context, location.lat, location.lon) {
        val sensor = QiblaSensor(context, location.lat, location.lon) { state ->
            compass = state
        }
        sensor.start()
        onDispose { sensor.stop() }
    }

    val heading = compass.headingDegrees
    val aligned = heading != null && HeadingMath.isAligned(heading, qiblaDeg)
    val dialRotation = if (heading != null) -heading else 0f

    val outlineColor = MaterialTheme.colorScheme.outline
    val dividerColor = extra.divider
    val primaryColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Arah Kiblat",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            location.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))

        Box(modifier = Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 12.dp.toPx()
                val c = center
                drawCircle(
                    color = outlineColor,
                    radius = r,
                    center = c,
                    style = Stroke(width = 1.75.dp.toPx()),
                )

                rotate(degrees = dialRotation, pivot = c) {
                    for (deg in 0 until 360 step 15) {
                        val major = deg % 90 == 0
                        val inner = r - if (major) 14.dp.toPx() else 7.dp.toPx()
                        rotate(degrees = deg.toFloat(), pivot = c) {
                            drawLine(
                                color = if (deg == 0) textColor else dividerColor,
                                start = Offset(c.x, c.y - r),
                                end = Offset(c.x, c.y - inner),
                                strokeWidth = if (major) 2.2.dp.toPx() else 1.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    // Pointer for Ka'bah bearing relative to True North on the rotating dial.
                    rotate(degrees = qiblaDeg.toFloat(), pivot = c) {
                        drawLine(
                            color = primaryColor,
                            start = Offset(c.x, c.y + r * 0.2f),
                            end = Offset(c.x, c.y - r + 22.dp.toPx()),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        val tip = Path().apply {
                            moveTo(c.x, c.y - r + 14.dp.toPx())
                            lineTo(c.x - 9.dp.toPx(), c.y - r + 32.dp.toPx())
                            lineTo(c.x + 9.dp.toPx(), c.y - r + 32.dp.toPx())
                            close()
                        }
                        drawPath(tip, color = primaryColor)
                    }
                }

                // Fixed top phone-heading marker.
                drawCircle(color = textColor, radius = 4.dp.toPx(), center = Offset(c.x, c.y - r))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    String.format(Locale.ROOT, "%.1f°", qiblaDeg),
                    style = TextStyle(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                )
                Text(
                    "dari Utara sejati",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        if (aligned) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Sejajar arah kiblat",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        val showWarning = compass.accuracy == CompassAccuracy.LOW || compass.accuracy == CompassAccuracy.UNAVAILABLE
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = if (showWarning) extra.warningContainer else MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = if (showWarning) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showWarning) {
                        Icon(
                            painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = extra.onWarningContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        compass.accuracy.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (showWarning) extra.onWarningContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    if (heading != null) {
                        String.format(
                            Locale.ROOT,
                            "Arah HP saat ini: %.0f° · Koreksi deklinasi magnetik: %+.1f°",
                            heading,
                            compass.declinationDegrees,
                        )
                    } else {
                        String.format(
                            Locale.ROOT,
                            "Mode statis: hadap %.1f° searah jarum jam dari Utara sejati.",
                            qiblaDeg,
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (showWarning) extra.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Jauhkan perangkat dari casing magnet atau benda logam agar pembacaan tetap akurat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
