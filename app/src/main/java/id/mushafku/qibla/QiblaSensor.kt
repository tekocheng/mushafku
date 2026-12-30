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
    INITIALIZING("Menyiapkan sensor kompas..."),
    HIGH("Akurasi tinggi"),
    MEDIUM("Akurasi sedang"),
    LOW("Akurasi rendah: gerakkan HP membentuk angka 8"),
    UNAVAILABLE("Sensor kompas tidak tersedia di perangkat ini"),
}

data class CompassState(
    val headingDegrees: Float? = null,
    val accuracy: CompassAccuracy = CompassAccuracy.INITIALIZING,
    val declinationDegrees: Float = 0f,
)

object HeadingMath {
    private val CARDINALS = listOf(
        "Utara", "Timur Laut", "Timur", "Tenggara",
        "Selatan", "Barat Daya", "Barat", "Barat Laut",
    )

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
        val idx = (((norm + 22.5) % 360.0) / 45.0).toInt()
        return CARDINALS[idx.coerceIn(0, CARDINALS.lastIndex)]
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
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val accelSensor: Sensor? =
        if (rotationSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
    private val magSensor: Sensor? =
        if (rotationSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) else null
    private val usingFallbackPair: Boolean = rotationSensor == null && accelSensor != null && magSensor != null
    private val hasSensor: Boolean = rotationSensor != null || usingFallbackPair

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasGeomagnetic = false

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val declination = runCatching {
        GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
    }.getOrDefault(0f)

    private var smoothedHeading: Float? = null
    private var lastEmittedHeading: Float? = null
    private var currentAccuracy = if (hasSensor) CompassAccuracy.INITIALIZING else CompassAccuracy.UNAVAILABLE

    fun start() {
        val sm = sensorManager
        if (sm == null || !hasSensor) {
            onUpdate(CompassState(null, CompassAccuracy.UNAVAILABLE, declination))
            return
        }
        onUpdate(CompassState(null, CompassAccuracy.INITIALIZING, declination))
        if (rotationSensor != null) {
            sm.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
        smoothedHeading = null
        lastEmittedHeading = null
        hasGravity = false
        hasGeomagnetic = false
    }

    private fun displayRotation(): Int {
        val fromCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { displayContextRef.get()?.display?.rotation }.getOrNull()
        } else {
            null
        }
        return fromCtx
            ?: runCatching {
                appContext.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            }.getOrNull()
            ?: Surface.ROTATION_0
    }

    override fun onSensorChanged(event: SensorEvent) {
        val type = event.sensor.type
        when {
            rotationSensor != null && type == rotationSensor.type -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            }
            usingFallbackPair && type == Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, gravity, 0, 3)
                hasGravity = true
                if (!hasGeomagnetic || !SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) return
            }
            usingFallbackPair && type == Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                hasGeomagnetic = true
                if (!hasGravity || !SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) return
            }
            else -> return
        }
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
        if (!trueAzimuth.isFinite()) return
        if (currentAccuracy == CompassAccuracy.INITIALIZING) currentAccuracy = CompassAccuracy.MEDIUM
        val next = smoothedHeading?.let { HeadingMath.smoothAngle(it, trueAzimuth) } ?: trueAzimuth
        smoothedHeading = next
        val prev = lastEmittedHeading
        if (prev == null || abs(HeadingMath.shortestAngleDelta(prev, next)) >= 0.5f) {
            lastEmittedHeading = next
            onUpdate(CompassState(next, currentAccuracy, declination))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val type = sensor?.type ?: return
        val relevant = if (rotationSensor != null) type == rotationSensor.type else (type == Sensor.TYPE_MAGNETIC_FIELD || type == Sensor.TYPE_ACCELEROMETER)
        if (!relevant) return
        currentAccuracy = when (accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> CompassAccuracy.HIGH
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> CompassAccuracy.MEDIUM
            SensorManager.SENSOR_STATUS_ACCURACY_LOW,
            SensorManager.SENSOR_STATUS_UNRELIABLE,
            SensorManager.SENSOR_STATUS_NO_CONTACT,
            -> CompassAccuracy.LOW
            else -> currentAccuracy
        }
        onUpdate(CompassState(smoothedHeading, currentAccuracy, declination))
    }
}
