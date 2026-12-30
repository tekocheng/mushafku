package id.mushafku.qibla

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Surface
import java.lang.ref.WeakReference
import kotlin.math.abs

enum class CompassAccuracy(val label: String) {
    HIGH("Akurasi tinggi"),
    MEDIUM("Akurasi sedang"),
    LOW("Akurasi rendah — gerakkan HP membentuk angka 8"),
    UNAVAILABLE("Sensor kompas tidak tersedia di perangkat ini"),
}

data class CompassState(
    val headingDegrees: Float? = null,
    val accuracy: CompassAccuracy = CompassAccuracy.UNAVAILABLE,
    val declinationDegrees: Float = 0f,
)

object HeadingMath {
    fun normalizeDegrees(deg: Double): Double {
        val m = deg % 360.0
        return if (m < 0.0) m + 360.0 else m
    }

    fun normalizeDegrees(deg: Float): Float = normalizeDegrees(deg.toDouble()).toFloat()

    /**
     * Shortest signed delta in [-180, 180] so 359° -> 1° moves +2° instead of -358°.
     */
    fun shortestAngleDelta(from: Float, to: Float): Float {
        var delta = (to - from) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    fun smoothAngle(current: Float, target: Float, alpha: Float = 0.18f): Float =
        normalizeDegrees(current + alpha * shortestAngleDelta(current, target))

    fun isAligned(heading: Float, qibla: Double, toleranceDeg: Float = 5f): Boolean =
        abs(shortestAngleDelta(heading, qibla.toFloat())) <= toleranceDeg

    fun cardinalLabel(deg: Double): String {
        val norm = normalizeDegrees(deg)
        val dirs = listOf(
            "Utara", "Timur Laut", "Timur", "Tenggara",
            "Selatan", "Barat Daya", "Barat", "Barat Laut",
        )
        val idx = (((norm + 22.5) % 360.0) / 45.0).toInt()
        return dirs[idx.coerceIn(0, dirs.lastIndex)]
    }
}

class QiblaSensor(
    context: Context,
    private val lat: Double,
    private val lon: Double,
    private val onUpdate: (CompassState) -> Unit,
) : SensorEventListener {
    private val appContext = context.applicationContext
    private val displayContextRef = WeakReference(context)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val declination = runCatching {
        GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
    }.getOrDefault(0f)

    private var smoothedHeading: Float? = null
    private var lastEmittedHeading: Float? = null
    private var currentAccuracy = if (rotationSensor != null) CompassAccuracy.MEDIUM else CompassAccuracy.UNAVAILABLE

    fun start() {
        val sensor = rotationSensor
        if (sensorManager == null || sensor == null) {
            onUpdate(CompassState(null, CompassAccuracy.UNAVAILABLE, declination))
            return
        }
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    private fun displayRotation(): Int = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            displayContextRef.get()?.display?.rotation
                ?: appContext.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        } else {
            appContext.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        }
    }.getOrNull() ?: Surface.ROTATION_0

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        val matrix = when (displayRotation()) {
            Surface.ROTATION_90 -> {
                SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remappedMatrix)
                remappedMatrix
            }
            Surface.ROTATION_180 -> {
                SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remappedMatrix)
                remappedMatrix
            }
            Surface.ROTATION_270 -> {
                SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remappedMatrix)
                remappedMatrix
            }
            else -> rotationMatrix
        }
        SensorManager.getOrientation(matrix, orientationAngles)
        val magneticAzimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        val trueAzimuth = HeadingMath.normalizeDegrees(magneticAzimuth + declination)
        val next = smoothedHeading?.let { HeadingMath.smoothAngle(it, trueAzimuth) } ?: trueAzimuth
        smoothedHeading = next
        val prev = lastEmittedHeading
        if (prev == null || abs(HeadingMath.shortestAngleDelta(prev, next)) >= 0.5f) {
            lastEmittedHeading = next
            onUpdate(CompassState(next, currentAccuracy, declination))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        currentAccuracy = when (accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> CompassAccuracy.HIGH
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> CompassAccuracy.MEDIUM
            SensorManager.SENSOR_STATUS_ACCURACY_LOW,
            SensorManager.SENSOR_STATUS_UNRELIABLE,
            -> CompassAccuracy.LOW
            else -> currentAccuracy
        }
        onUpdate(CompassState(smoothedHeading, currentAccuracy, declination))
    }
}
