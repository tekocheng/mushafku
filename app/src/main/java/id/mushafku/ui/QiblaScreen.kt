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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.mushafku.R
import id.mushafku.data.SavedLocation
import id.mushafku.prayer.PrayerCalculator
import id.mushafku.qibla.CompassAccuracy
import id.mushafku.qibla.CompassState
import id.mushafku.qibla.HeadingMath
import id.mushafku.qibla.QiblaSensor
import id.mushafku.ui.theme.LocalExtraColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun QiblaScreen(
    location: SavedLocation,
    isActive: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val extra = LocalExtraColors.current

    val qiblaDeg = remember(location.lat, location.lon) {
        PrayerCalculator.qiblaDirectionDegrees(location.lat, location.lon)
    }
    val qiblaCardinal = remember(qiblaDeg) { HeadingMath.cardinalLabel(qiblaDeg) }
    var compass by remember { mutableStateOf(CompassState()) }
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context, location.lat, location.lon, isActive, isResumed) {
        if (!isActive || !isResumed) return@DisposableEffect onDispose { }
        val sensor = QiblaSensor(context, location.lat, location.lon) { state ->
            compass = state
        }
        sensor.start()
        onDispose { sensor.stop() }
    }

    val heading = compass.headingDegrees
    val delta = heading?.let { HeadingMath.shortestAngleDelta(it, qiblaDeg.toFloat()) }
    val aligned = delta != null && abs(delta) <= 5f
    val turnAbs = delta?.let { abs(it).roundToInt() }

    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(aligned) {
        if (aligned && !wasAligned) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasAligned = aligned
    }

    val guidanceBg = when {
        aligned -> MaterialTheme.colorScheme.primaryContainer
        heading == null -> extra.warningContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val guidanceFg = when {
        aligned -> MaterialTheme.colorScheme.onPrimaryContainer
        heading == null -> extra.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val guidanceSub = when {
        aligned -> MaterialTheme.colorScheme.onPrimaryContainer
        heading == null -> extra.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val headline = when {
        delta == null -> "Kompas tidak tersedia"
        aligned -> "Lurus ke kiblat"
        delta < 0f -> "Putar ke kiri"
        else -> "Putar ke kanan"
    }
    val subline = when {
        delta == null -> String.format(Locale.ROOT, "Hadap %.0f° (%s) dari arah Utara.", qiblaDeg, qiblaCardinal)
        aligned -> "Posisi HP sudah mengarah ke Ka'bah."
        else -> "Putar perlahan sampai panah lurus ke atas."
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeArrowColor = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text("Arah Kiblat", style = MaterialTheme.typography.titleLarge)
            Text(
                location.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Primary instruction banner built for immediate reading without decoding a dial.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = if (turnAbs != null && !aligned) {
                        "$headline $turnAbs derajat"
                    } else {
                        "$headline. $subline"
                    }
                },
            color = guidanceBg,
            shape = MaterialTheme.shapes.large,
            border = if (aligned || heading == null) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        aligned -> Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = guidanceFg,
                            modifier = Modifier.size(24.dp),
                        )
                        heading == null -> Icon(
                            painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = guidanceFg,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = headline,
                        style = TextStyle(
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = guidanceFg,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
                if (delta != null && !aligned && turnAbs != null) {
                    Text(
                        text = "$turnAbs°",
                        style = TextStyle(
                            fontSize = 44.sp,
                            lineHeight = 50.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = guidanceSub,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Minimal digital direction indicator: single arrow (straight up = aligned) + center bar.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f - 6.dp.toPx()
                        val c = center
                        drawCircle(
                            color = if (aligned) primaryColor else outlineColor,
                            radius = r,
                            center = c,
                            style = Stroke(width = if (aligned) 2.5.dp.toPx() else 1.5.dp.toPx()),
                        )

                        // Fixed top target tick marking "straight ahead".
                        drawLine(
                            color = primaryColor,
                            start = Offset(c.x, c.y - r - 3.dp.toPx()),
                            end = Offset(c.x, c.y - r + 14.dp.toPx()),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )

                        val arrowAngle = delta ?: 0f
                        rotate(degrees = arrowAngle, pivot = c) {
                            val shaftBottom = c.y + r * 0.42f
                            val tipY = c.y - r * 0.58f
                            drawLine(
                                color = activeArrowColor,
                                start = Offset(c.x, shaftBottom),
                                end = Offset(c.x, tipY + 12.dp.toPx()),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            val head = Path().apply {
                                moveTo(c.x, tipY)
                                lineTo(c.x - 20.dp.toPx(), tipY + 30.dp.toPx())
                                lineTo(c.x + 20.dp.toPx(), tipY + 30.dp.toPx())
                                close()
                            }
                            drawPath(head, color = activeArrowColor)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Kiri",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (aligned) "Tepat" else "Tengah = Kiblat",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Kanan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                    ) {
                        val trackH = 10.dp.toPx()
                        val trackY = (size.height - trackH) / 2f
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(0f, trackY),
                            size = Size(size.width, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                        )
                        val centerX = size.width / 2f
                        drawLine(
                            color = outlineColor,
                            start = Offset(centerX, 2.dp.toPx()),
                            end = Offset(centerX, size.height - 2.dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        if (delta != null) {
                            val clamped = (delta / 90f).coerceIn(-1f, 1f)
                            val dotX = centerX + clamped * (size.width / 2f - 12.dp.toPx())
                            drawCircle(
                                color = if (aligned) primaryColor else activeArrowColor,
                                radius = 10.dp.toPx(),
                                center = Offset(dotX, size.height / 2f),
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = 3.dp.toPx(),
                                center = Offset(dotX, size.height / 2f),
                            )
                        }
                    }
                }
            }
        }

        // Digital readouts side by side.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ReadoutCard(
                modifier = Modifier.weight(1f),
                label = "Arah HP",
                value = if (heading != null) "${heading.roundToInt()}°" else "—",
                caption = if (heading != null) HeadingMath.cardinalLabel(heading.toDouble()) else "Sensor tidak ada",
            )
            ReadoutCard(
                modifier = Modifier.weight(1f),
                label = "Arah Kiblat",
                value = String.format(Locale.ROOT, "%.0f°", qiblaDeg),
                caption = qiblaCardinal,
            )
        }

        val showWarning = compass.accuracy == CompassAccuracy.LOW || compass.accuracy == CompassAccuracy.UNAVAILABLE
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = if (showWarning) extra.warningContainer else MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = if (showWarning) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(if (showWarning) R.drawable.ic_warning else R.drawable.ic_check),
                    contentDescription = null,
                    tint = if (showWarning) extra.onWarningContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        compass.accuracy.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (showWarning) extra.onWarningContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        String.format(Locale.ROOT, "Koreksi magnet wilayah: %+.1f°", compass.declinationDegrees),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (showWarning) extra.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text(
            "Pegang HP datar, jauhkan dari casing magnet atau logam.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = floatingBarBottomSpace()),
        )
    }
}

@Composable
private fun ReadoutCard(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = TextStyle(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            )
            Text(
                caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
