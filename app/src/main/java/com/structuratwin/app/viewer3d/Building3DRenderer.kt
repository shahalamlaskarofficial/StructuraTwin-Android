package com.structuratwin.app.viewer3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingProject
import com.structuratwin.app.geometry.GeometryEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class CameraViewMode3D { ORBIT_ISO, TOP_DOWN, FIRST_PERSON }

/**
 * Pure Kotlin OpenGL ES 2.0/3.0 multi-floor 3D Building Digital Twin Renderer.
 * Renders extruded walls, room slabs, openings, staircases, elevators, CCTV cameras + FOV cones,
 * fire safety units, MEP equipment, and restricted volumes with directional lighting.
 */
class Building3DRenderer : GLSurfaceView.Renderer {

    @Volatile var project: BuildingProject? = null
    @Volatile var visibleFloorIds: Set<String> = emptySet()
    @Volatile var explodeSpacing: Float = 0f
    @Volatile var showCameraCones: Boolean = true
    @Volatile var cameraMode: CameraViewMode3D = CameraViewMode3D.ORBIT_ISO

    // Orbit / FP camera parameters
    @Volatile var yawDeg: Float = 42f
    @Volatile var pitchDeg: Float = 36f
    @Volatile var distance: Float = 36f
    @Volatile var targetX: Float = 12f
    @Volatile var targetY: Float = 3.5f
    @Volatile var targetZ: Float = 10f

    // First-person walk position
    @Volatile var fpX: Float = 7f
    @Volatile var fpY: Float = 1.7f
    @Volatile var fpZ: Float = 4f

    @Volatile private var dirtyGeometry: Boolean = true

    private var programId = 0
    private var posHandle = 0
    private var normHandle = 0
    private var colHandle = 0
    private var mvpHandle = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    // Interleaved buffer: x, y, z, nx, ny, nz, r, g, b, a (10 floats per vertex)
    private var vertexBuffer: FloatBuffer? = null
    private var vertexCount: Int = 0

    fun invalidateScene() {
        dirtyGeometry = true
    }

    fun applyPreset(mode: CameraViewMode3D) {
        cameraMode = mode
        when (mode) {
            CameraViewMode3D.ORBIT_ISO -> {
                yawDeg = 42f; pitchDeg = 36f; distance = 36f
            }
            CameraViewMode3D.TOP_DOWN -> {
                yawDeg = 0f; pitchDeg = 85f; distance = 42f
            }
            CameraViewMode3D.FIRST_PERSON -> {
                yawDeg = 0f; pitchDeg = 0f; fpX = 7f; fpY = 1.7f; fpZ = 4f
            }
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.035f, 0.051f, 0.086f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vShader)
            GLES20.glAttachShader(it, fShader)
            GLES20.glLinkProgram(it)
        }
        posHandle = GLES20.glGetAttribLocation(programId, "aPosition")
        normHandle = GLES20.glGetAttribLocation(programId, "aNormal")
        colHandle = GLES20.glGetAttribLocation(programId, "aColor")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        dirtyGeometry = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 48f, ratio, 0.2f, 250f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (dirtyGeometry) {
            rebuildBuffers()
            dirtyGeometry = false
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.coerceIn(-85f, 88f).toDouble())

        if (cameraMode == CameraViewMode3D.FIRST_PERSON) {
            val lookX = fpX + (sin(yawRad) * cos(pitchRad)).toFloat()
            val lookY = fpY + sin(pitchRad).toFloat()
            val lookZ = fpZ + (cos(yawRad) * cos(pitchRad)).toFloat()
            Matrix.setLookAtM(viewMatrix, 0, fpX, fpY, fpZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        } else {
            val camX = targetX + (distance * cos(pitchRad) * sin(yawRad)).toFloat()
            val camY = targetY + (distance * sin(pitchRad)).toFloat()
            val camZ = targetZ + (distance * cos(pitchRad) * cos(yawRad)).toFloat()
            Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        }

        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val vb = vertexBuffer ?: return
        if (vertexCount <= 0) return

        GLES20.glUseProgram(programId)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, vpMatrix, 0)

        val stride = 10 * 4
        vb.position(0)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, stride, vb)
        GLES20.glEnableVertexAttribArray(posHandle)

        vb.position(3)
        GLES20.glVertexAttribPointer(normHandle, 3, GLES20.GL_FLOAT, false, stride, vb)
        GLES20.glEnableVertexAttribArray(normHandle)

        vb.position(6)
        GLES20.glVertexAttribPointer(colHandle, 4, GLES20.GL_FLOAT, false, stride, vb)
        GLES20.glEnableVertexAttribArray(colHandle)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun rebuildBuffers() {
        val proj = project ?: return
        val data = ArrayList<Float>(16384)
        val activeFloors = if (visibleFloorIds.isEmpty()) proj.floors else proj.floors.filter { it.id in visibleFloorIds }

        var cumY = 0f
        for ((idx, fl) in activeFloors.withIndex()) {
            val baseY = cumY + idx * explodeSpacing
            val floorH = fl.ceilingHeightMeters
            val walls = fl.elements.filter {
                it.type == AssetType.WALL_EXTERIOR || it.type == AssetType.WALL_INTERIOR || it.type == AssetType.WALL_FIRE_RATED
            }

            // 1. Rooms & Rectangular Zones
            for (el in fl.elements) {
                if (el.type.isRectangular) {
                    val (r, g, b) = hexToRgb(el.colorHex)
                    when (el.category) {
                        AssetCategory.ARCHITECTURE, AssetCategory.UTILITY_MEP -> {
                            addBox(data, el.x + el.width / 2f, baseY + 0.08f, el.y + el.depth / 2f, el.width, 0.16f, el.depth, 0f, r, g, b, 0.95f)
                        }
                        AssetCategory.CIRCULATION -> {
                            if (el.type == AssetType.STAIRCASE || el.type == AssetType.EMERGENCY_STAIRCASE) {
                                val steps = 8
                                val stepH = floorH / steps
                                val stepD = el.depth / steps
                                for (s in 0 until steps) {
                                    addBox(data, el.x + el.width / 2f, baseY + stepH * (s + 1) / 2f, el.y + stepD * (s + 0.5f), el.width, stepH * (s + 1), stepD * 0.92f, 0f, 0.55f, 0.36f, 0.96f, 0.92f)
                                }
                            } else {
                                addBox(data, el.x + el.width / 2f, baseY + floorH / 2f, el.y + el.depth / 2f, el.width, floorH, el.depth, 0f, 0.65f, 0.54f, 0.98f, 0.38f)
                            }
                        }
                        AssetCategory.SECURITY -> {
                            addBox(data, el.x + el.width / 2f, baseY + 0.6f, el.y + el.depth / 2f, el.width, 1.2f, el.depth, 0f, 0.05f, 0.57f, 0.70f, 0.85f)
                        }
                        AssetCategory.RESTRICTED -> {
                            addBox(data, el.x + el.width / 2f, baseY + floorH * 0.3f, el.y + el.depth / 2f, el.width, floorH * 0.6f, el.depth, 0f, 0.95f, 0.25f, 0.37f, 0.20f)
                        }
                        else -> Unit
                    }
                }
            }

            // 2. Walls & Linear Routes
            for (w in walls) {
                val dx = w.x2 - w.x1
                val dz = w.y2 - w.y1
                val len = hypot(dx, dz)
                if (len < 0.05f) continue
                val angle = -atan2(dz, dx)
                val h = if (w.height > 0.5f) w.height else floorH
                val (r, g, b) = when (w.type) {
                    AssetType.WALL_FIRE_RATED -> Triple(0.92f, 0.35f, 0.05f)
                    AssetType.WALL_EXTERIOR -> Triple(0.78f, 0.84f, 0.90f)
                    else -> Triple(0.45f, 0.53f, 0.64f)
                }
                addBox(data, (w.x1 + w.x2) / 2f, baseY + h / 2f, (w.y1 + w.y2) / 2f, len, h, w.thickness.coerceAtLeast(0.14f), angle, r, g, b, 0.88f)
            }

            // 3. Openings, CCTV, Fire & MEP Point Assets
            for (el in fl.elements) {
                if (el.type.isLinear || el.type.isRectangular) continue
                when (el.category) {
                    AssetCategory.OPENING -> {
                        val isGlass = el.type == AssetType.WINDOW || el.type == AssetType.GLASS_FACADE
                        val isExit = el.type == AssetType.EMERGENCY_EXIT
                        val h = if (isGlass) 1.8f else 2.25f
                        val yOff = if (el.type == AssetType.WINDOW) 1.6f else h / 2f
                        val (r, g, b, a) = when {
                            isExit -> Quad(0.13f, 0.77f, 0.37f, 0.95f)
                            isGlass -> Quad(0.22f, 0.74f, 0.97f, 0.50f)
                            el.type == AssetType.ACCESS_CONTROL_POINT -> Quad(0.96f, 0.25f, 0.37f, 0.95f)
                            else -> Quad(0.96f, 0.62f, 0.04f, 0.95f)
                        }
                        addBox(data, el.x, baseY + yOff, el.y, el.width.coerceAtLeast(0.8f), h, 0.34f, -Math.toRadians(el.rotationDeg.toDouble()).toFloat(), r, g, b, a)
                    }
                    AssetCategory.SECURITY -> {
                        val (r, g, b) = hexToRgb(el.colorHex)
                        addBox(data, el.x, baseY + floorH - 0.35f, el.y, 0.45f, 0.35f, 0.45f, 0f, r, g, b, 1f)
                        if (showCameraCones && (el.type == AssetType.CCTV_DOME || el.type == AssetType.CCTV_BULLET || el.type == AssetType.CCTV_PTZ)) {
                            val poly = GeometryEngine.computeCameraFovPolygon(el, walls, 28)
                            val coneY = baseY + 0.24f
                            for (i in 1 until poly.size - 1) {
                                addTri(
                                    data,
                                    poly[0].x, coneY, poly[0].y,
                                    poly[i].x, coneY, poly[i].y,
                                    poly[i + 1].x, coneY, poly[i + 1].y,
                                    0f, 1f, 0f, r, g, b, 0.24f
                                )
                            }
                        }
                    }
                    AssetCategory.FIRE_SAFETY -> {
                        val isGreen = el.type == AssetType.FIRST_AID_STATION || el.type == AssetType.ASSEMBLY_POINT
                        addBox(data, el.x, baseY + 0.55f, el.y, 0.4f, 1.1f, 0.4f, 0f, if (isGreen) 0.13f else 0.94f, if (isGreen) 0.77f else 0.26f, if (isGreen) 0.37f else 0.20f, 1f)
                    }
                    AssetCategory.UTILITY_MEP -> {
                        addBox(data, el.x, baseY + 0.75f, el.y, 0.7f, 1.5f, 0.7f, 0f, 0.92f, 0.70f, 0.03f, 0.95f)
                    }
                    else -> Unit
                }
            }
            cumY += floorH
        }

        vertexCount = data.size / 10
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        for (v in data) fb.put(v)
        fb.position(0)
        vertexBuffer = fb
    }

    private data class Quad(val r: Float, val g: Float, val b: Float, val a: Float)

    private fun hexToRgb(hex: Long): Triple<Float, Float, Float> {
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val b = (hex and 0xFF) / 255f
        return Triple(r, g, b)
    }

    private fun addTri(
        out: MutableList<Float>,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        out.add(x1); out.add(y1); out.add(z1); out.add(nx); out.add(ny); out.add(nz); out.add(r); out.add(g); out.add(b); out.add(a)
        out.add(x2); out.add(y2); out.add(z2); out.add(nx); out.add(ny); out.add(nz); out.add(r); out.add(g); out.add(b); out.add(a)
        out.add(x3); out.add(y3); out.add(z3); out.add(nx); out.add(ny); out.add(nz); out.add(r); out.add(g); out.add(b); out.add(a)
    }

    private fun addBox(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rotYRad: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        val hx = sx / 2f; val hy = sy / 2f; val hz = sz / 2f
        val c = cos(rotYRad); val s = sin(rotYRad)
        fun tx(lx: Float, lz: Float) = cx + lx * c - lz * s
        fun tz(lx: Float, lz: Float) = cz + lx * s + lz * c

        val p000 = Triple(tx(-hx, -hz), cy - hy, tz(-hx, -hz))
        val p100 = Triple(tx(hx, -hz), cy - hy, tz(hx, -hz))
        val p110 = Triple(tx(hx, -hz), cy + hy, tz(hx, -hz))
        val p010 = Triple(tx(-hx, -hz), cy + hy, tz(-hx, -hz))
        val p001 = Triple(tx(-hx, hz), cy - hy, tz(-hx, hz))
        val p101 = Triple(tx(hx, hz), cy - hy, tz(hx, hz))
        val p111 = Triple(tx(hx, hz), cy + hy, tz(hx, hz))
        val p011 = Triple(tx(-hx, hz), cy + hy, tz(-hx, hz))

        fun face(a1: Triple<Float, Float, Float>, a2: Triple<Float, Float, Float>, a3: Triple<Float, Float, Float>, a4: Triple<Float, Float, Float>, nx: Float, ny: Float, nz: Float) {
            addTri(out, a1.first, a1.second, a1.third, a2.first, a2.second, a2.third, a3.first, a3.second, a3.third, nx, ny, nz, r, g, b, a)
            addTri(out, a1.first, a1.second, a1.third, a3.first, a3.second, a3.third, a4.first, a4.second, a4.third, nx, ny, nz, r, g, b, a)
        }

        // Top, Front, Back, Left, Right
        face(p010, p110, p111, p011, 0f, 1f, 0f)
        face(p001, p101, p111, p011, 0f, 0f, 1f)
        face(p100, p000, p010, p110, 0f, 0f, -1f)
        face(p000, p001, p011, p010, -1f, 0f, 0f)
        face(p101, p100, p110, p111, 1f, 0f, 0f)
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        return id
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec4 aColor;
            varying vec4 vColor;
            void main() {
                vec3 lightDir = normalize(vec3(0.45, 0.85, 0.35));
                float diff = max(dot(normalize(aNormal), lightDir), 0.0);
                float shade = 0.45 + 0.55 * diff;
                vColor = vec4(aColor.rgb * shade, aColor.a);
                gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """
    }
}
