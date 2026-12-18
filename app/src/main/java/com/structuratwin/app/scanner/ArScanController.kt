package com.structuratwin.app.scanner

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.data.model.DataProvenance
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class HardwareScanCapabilities(
    val arCoreSupported: Boolean,
    val arCoreInstalled: Boolean,
    val depthApiSupported: Boolean,
    val hasGyroscope: Boolean,
    val hasAccelerometer: Boolean,
    val hasRotationVector: Boolean,
    val recommendedMode: String,
    val summary: String
)

data class LiveScanSnapshot(
    val isTracking: Boolean = false,
    val usingDepthApi: Boolean = false,
    val horizontalFloorPlanes: Int = 0,
    val horizontalCeilingPlanes: Int = 0,
    val verticalWallPlanes: Int = 0,
    val estimatedWidthM: Float = 0f,
    val estimatedDepthM: Float = 0f,
    val estimatedCeilingHeightM: Float = 0f,
    val accuracyMeters: Float = 0.25f,
    val statusMessage: String = "Ready to scan"
)

class ArScanController(private val context: Context) {

    private var session: Session? = null
    private var depthEnabled: Boolean = false

    fun probeHardware(): HardwareScanCapabilities {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val hasGyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        val hasAccel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasRot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null

        val availability = runCatching {
            ArCoreApk.getInstance().checkAvailability(context)
        }.getOrDefault(ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE)

        val arSupported = availability.isSupported
        val arInstalled = availability == ArCoreApk.Availability.SUPPORTED_INSTALLED

        var depthSupported = false
        if (arInstalled) {
            runCatching {
                val probeSession = Session(context)
                depthSupported = probeSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
                probeSession.close()
            }
        }

        val mode = when {
            arInstalled && depthSupported -> "ARCore + Depth API (High Precision)"
            arInstalled -> "ARCore Motion Tracking + Plane Detection"
            hasRot || (hasGyro && hasAccel) -> "Fallback Sensor + CameraX Mode"
            else -> "Manual Calibration Mode"
        }

        val summary = when {
            arInstalled && depthSupported ->
                "Full ARCore & Depth API available. Real-time wall, floor, and ceiling geometry will be tagged as AR Detected."
            arInstalled ->
                "ARCore supported without hardware Depth API. Planes and room boundaries will be detected via visual-inertial odometry."
            arSupported ->
                "Device supports ARCore, but Google Play Services for AR is not installed. Using Fallback Sensor + CameraX mode until installed."
            else ->
                "ARCore not supported on this device. Automatically using Fallback Motion Sensor + CameraX mode (tagged as Sensor Estimated)."
        }

        return HardwareScanCapabilities(
            arCoreSupported = arSupported,
            arCoreInstalled = arInstalled,
            depthApiSupported = depthSupported,
            hasGyroscope = hasGyro,
            hasAccelerometer = hasAccel,
            hasRotationVector = hasRot,
            recommendedMode = mode,
            summary = summary
        )
    }

    fun startArSession(): Result<Boolean> = runCatching {
        val s = Session(context)
        val config = Config(s).apply {
            planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            focusMode = Config.FocusMode.AUTO
            depthEnabled = s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
            depthMode = if (depthEnabled) Config.DepthMode.AUTOMATIC else Config.DepthMode.DISABLED
        }
        s.configure(config)
        s.resume()
        session = s
        depthEnabled
    }

    fun pollFrameMetrics(): LiveScanSnapshot {
        val s = session ?: return LiveScanSnapshot(statusMessage = "ARCore session not active")
        return runCatching {
            val frame = s.update()
            val tracking = frame.camera.trackingState == TrackingState.TRACKING
            val planes = s.getAllTrackables(Plane::class.java).filter { it.trackingState == TrackingState.TRACKING }

            var floorPlanes = 0
            var ceilingPlanes = 0
            var wallPlanes = 0
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY
            var floorY = Float.POSITIVE_INFINITY
            var ceilingY = Float.NEGATIVE_INFINITY

            for (p in planes) {
                val pose = p.centerPose
                val ex = p.extentX / 2f
                val ez = p.extentZ / 2f
                when (p.type) {
                    Plane.Type.HORIZONTAL_UPWARD_FACING -> {
                        floorPlanes++
                        floorY = min(floorY, pose.ty())
                        minX = min(minX, pose.tx() - ex)
                        maxX = max(maxX, pose.tx() + ex)
                        minZ = min(minZ, pose.tz() - ez)
                        maxZ = max(maxZ, pose.tz() + ez)
                    }
                    Plane.Type.HORIZONTAL_DOWNWARD_FACING -> {
                        ceilingPlanes++
                        ceilingY = max(ceilingY, pose.ty())
                    }
                    Plane.Type.VERTICAL -> {
                        wallPlanes++
                        minX = min(minX, pose.tx() - ex)
                        maxX = max(maxX, pose.tx() + ex)
                        minZ = min(minZ, pose.tz() - ez)
                        maxZ = max(maxZ, pose.tz() + ez)
                    }
                }
            }

            val estW = if (maxX > minX) (maxX - minX).coerceIn(0f, 100f) else 0f
            val estD = if (maxZ > minZ) (maxZ - minZ).coerceIn(0f, 100f) else 0f
            val estH = if (ceilingY > floorY && ceilingPlanes > 0 && floorPlanes > 0) {
                abs(ceilingY - floorY).coerceIn(2.0f, 10.0f)
            } else 0f

            LiveScanSnapshot(
                isTracking = tracking,
                usingDepthApi = depthEnabled,
                horizontalFloorPlanes = floorPlanes,
                horizontalCeilingPlanes = ceilingPlanes,
                verticalWallPlanes = wallPlanes,
                estimatedWidthM = estW,
                estimatedDepthM = estD,
                estimatedCeilingHeightM = estH,
                accuracyMeters = if (depthEnabled) 0.04f else 0.12f,
                statusMessage = if (tracking) {
                    "Tracking active — $wallPlanes wall planes, $floorPlanes floor planes"
                } else {
                    "Move phone slowly across well-lit surfaces to initialize tracking"
                }
            )
        }.getOrElse {
            LiveScanSnapshot(statusMessage = "AR frame wait: ${it.message ?: "initializing"}")
        }
    }

    /**
     * Converts verified real ARCore detected plane extents into room + perimeter wall elements.
     * Never fabricates geometry if no planes have been detected.
     */
    fun buildDetectedRoomElements(
        floorId: String,
        roomName: String,
        offsetX: Float,
        offsetY: Float,
        snapshot: LiveScanSnapshot
    ): List<BuildingElement> {
        if (snapshot.estimatedWidthM < 0.8f || snapshot.estimatedDepthM < 0.8f) {
            return emptyList()
        }
        val w = snapshot.estimatedWidthM
        val d = snapshot.estimatedDepthM
        val h = if (snapshot.estimatedCeilingHeightM >= 2.0f) snapshot.estimatedCeilingHeightM else 3.2f
        val prov = if (snapshot.usingDepthApi) DataProvenance.DETECTED else DataProvenance.ESTIMATED
        val tag = UUID.randomUUID().toString().take(4).uppercase()

        return listOf(
            BuildingElement(
                id = "scan_rm_$tag",
                uid = "AR-RM-$tag",
                name = roomName,
                type = AssetType.ROOM,
                floorId = floorId,
                x = offsetX,
                y = offsetY,
                width = w,
                depth = d,
                height = h,
                colorHex = 0xFF164E63,
                description = "Captured via ${if (snapshot.usingDepthApi) "ARCore Depth API" else "ARCore Plane Tracking"}",
                provenance = prov,
                accuracyMeters = snapshot.accuracyMeters
            ),
            BuildingElement("scan_w1_$tag", "AR-W1-$tag", "$roomName North Wall", AssetType.WALL_INTERIOR, floorId, x1 = offsetX, y1 = offsetY, x2 = offsetX + w, y2 = offsetY, height = h, provenance = prov, accuracyMeters = snapshot.accuracyMeters),
            BuildingElement("scan_w2_$tag", "AR-W2-$tag", "$roomName East Wall", AssetType.WALL_INTERIOR, floorId, x1 = offsetX + w, y1 = offsetY, x2 = offsetX + w, y2 = offsetY + d, height = h, provenance = prov, accuracyMeters = snapshot.accuracyMeters),
            BuildingElement("scan_w3_$tag", "AR-W3-$tag", "$roomName South Wall", AssetType.WALL_INTERIOR, floorId, x1 = offsetX + w, y1 = offsetY + d, x2 = offsetX, y2 = offsetY + d, height = h, provenance = prov, accuracyMeters = snapshot.accuracyMeters),
            BuildingElement("scan_w4_$tag", "AR-W4-$tag", "$roomName West Wall", AssetType.WALL_INTERIOR, floorId, x1 = offsetX, y1 = offsetY + d, x2 = offsetX, y2 = offsetY, height = h, provenance = prov, accuracyMeters = snapshot.accuracyMeters)
        )
    }

    fun stopArSession() {
        runCatching {
            session?.pause()
            session?.close()
        }
        session = null
    }
}
