package com.structuratwin.app.scanner

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.data.model.DataProvenance
import com.structuratwin.app.geometry.Point2D
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class FallbackTelemetry(
    val active: Boolean = false,
    val headingDeg: Float = 0f,
    val stepCount: Int = 0,
    val currentX: Float = 0f,
    val currentY: Float = 0f,
    val capturedCorners: List<Point2D> = emptyList(),
    val strideLengthM: Float = 0.72f
)

/**
 * Real IMU-based fallback scanner for Android devices without ARCore or Depth API.
 * Uses Android Rotation Vector (heading) + Accelerometer peak detection (stride dead-reckoning).
 * All generated geometry is explicitly labeled DataProvenance.ESTIMATED.
 */
class FallbackSensorScanner(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _telemetry = MutableStateFlow(FallbackTelemetry())
    val telemetry: StateFlow<FallbackTelemetry> = _telemetry.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var lastStepTimeMs = 0L
    private var filteredAccel = 9.81f

    fun start(strideLengthM: Float = 0.72f) {
        _telemetry.value = FallbackTelemetry(active = true, strideLengthM = strideLengthM)
        rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        _telemetry.value = _telemetry.value.copy(active = false)
    }

    fun markCornerWaypoint() {
        val cur = _telemetry.value
        val pt = Point2D(cur.currentX, cur.currentY)
        _telemetry.value = cur.copy(capturedCorners = cur.capturedCorners + pt)
    }

    fun clearWaypoints() {
        val cur = _telemetry.value
        _telemetry.value = cur.copy(stepCount = 0, currentX = 0f, currentY = 0f, capturedCorners = emptyList())
    }

    fun buildEstimatedRoomFromWaypoints(
        floorId: String,
        roomName: String,
        ceilingHeightM: Float,
        offsetX: Float,
        offsetY: Float
    ): List<BuildingElement> {
        val pts = _telemetry.value.capturedCorners
        if (pts.size < 3) return emptyList()

        val tag = UUID.randomUUID().toString().take(4).uppercase()
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts) {
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
        }

        val w = (maxX - minX).coerceAtLeast(1.0f)
        val d = (maxY - minY).coerceAtLeast(1.0f)
        val out = mutableListOf<BuildingElement>()

        out += BuildingElement(
            id = "imu_rm_$tag",
            uid = "EST-RM-$tag",
            name = roomName,
            type = AssetType.ROOM,
            floorId = floorId,
            x = offsetX,
            y = offsetY,
            width = w,
            depth = d,
            height = ceilingHeightM,
            colorHex = 0xFF312E81,
            description = "Estimated from ${pts.size} IMU walk-through corner waypoints",
            provenance = DataProvenance.ESTIMATED,
            accuracyMeters = 0.35f
        )

        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            out += BuildingElement(
                id = "imu_w${i}_$tag",
                uid = "EST-W${i + 1}-$tag",
                name = "$roomName Wall ${i + 1}",
                type = AssetType.WALL_INTERIOR,
                floorId = floorId,
                x1 = offsetX + (a.x - minX),
                y1 = offsetY + (a.y - minY),
                x2 = offsetX + (b.x - minX),
                y2 = offsetY + (b.y - minY),
                height = ceilingHeightM,
                provenance = DataProvenance.ESTIMATED,
                accuracyMeters = 0.35f
            )
        }
        return out
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val azimuthDeg = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
                _telemetry.value = _telemetry.value.copy(headingDeg = azimuthDeg)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val mag = sqrt(
                    event.values[0] * event.values[0] +
                    event.values[1] * event.values[1] +
                    event.values[2] * event.values[2]
                )
                filteredAccel = 0.85f * filteredAccel + 0.15f * mag
                val now = System.currentTimeMillis()
                // Detect footstep peak above gravity threshold with debounce
                if (mag - filteredAccel > 1.85f && now - lastStepTimeMs > 380L) {
                    lastStepTimeMs = now
                    val cur = _telemetry.value
                    val rad = Math.toRadians(cur.headingDeg.toDouble())
                    val nx = cur.currentX + (sin(rad) * cur.strideLengthM).toFloat()
                    val ny = cur.currentY - (cos(rad) * cur.strideLengthM).toFloat()
                    _telemetry.value = cur.copy(
                        stepCount = cur.stepCount + 1,
                        currentX = nx,
                        currentY = ny
                    )
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
