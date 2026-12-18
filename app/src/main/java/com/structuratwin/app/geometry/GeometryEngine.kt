package com.structuratwin.app.geometry

import com.structuratwin.app.data.model.BuildingElement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

data class Point2D(val x: Float, val y: Float)

data class Bounds2D(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f
}

object GeometryEngine {

    const val GRID_STEP_M = 0.25f

    fun snap(value: Float, step: Float = GRID_STEP_M): Float = round(value / step) * step

    fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float = hypot(x2 - x1, y2 - y1)

    fun wallLength(el: BuildingElement): Float = distance(el.x1, el.y1, el.x2, el.y2)

    fun rectArea(el: BuildingElement): Float = abs(el.width * el.depth)

    fun polygonArea(points: List<Point2D>): Float {
        if (points.size < 3) return 0f
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2f
    }

    fun pointToSegmentDistance(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
    }

    fun snapPoint(
        wx: Float,
        wy: Float,
        elements: List<BuildingElement>,
        snapGrid: Boolean,
        snapNode: Boolean,
        nodeThreshold: Float = 0.4f
    ): Point2D {
        if (snapNode) {
            var best: Point2D? = null
            var bestD = nodeThreshold
            for (el in elements) {
                if (el.type.isLinear) {
                    val d1 = distance(wx, wy, el.x1, el.y1)
                    if (d1 < bestD) { bestD = d1; best = Point2D(el.x1, el.y1) }
                    val d2 = distance(wx, wy, el.x2, el.y2)
                    if (d2 < bestD) { bestD = d2; best = Point2D(el.x2, el.y2) }
                }
            }
            if (best != null) return best
        }
        return if (snapGrid) Point2D(snap(wx), snap(wy)) else Point2D(wx, wy)
    }

    fun hitTest(el: BuildingElement, wx: Float, wy: Float, tolerance: Float = 0.55f): Boolean {
        return when {
            el.type.isLinear -> {
                pointToSegmentDistance(wx, wy, el.x1, el.y1, el.x2, el.y2) <= max(el.thickness / 2f + 0.25f, tolerance)
            }
            el.type.isRectangular -> {
                wx >= el.x && wx <= el.x + el.width && wy >= el.y && wy <= el.y + el.depth
            }
            else -> {
                distance(wx, wy, el.x, el.y) <= max(0.65f, tolerance)
            }
        }
    }

    fun computeFloorBounds(elements: List<BuildingElement>): Bounds2D {
        if (elements.isEmpty()) return Bounds2D(-2f, -2f, 24f, 18f)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (el in elements) {
            if (el.type.isLinear) {
                minX = min(minX, min(el.x1, el.x2))
                minY = min(minY, min(el.y1, el.y2))
                maxX = max(maxX, max(el.x1, el.x2))
                maxY = max(maxY, max(el.y1, el.y2))
            } else if (el.type.isRectangular) {
                minX = min(minX, el.x)
                minY = min(minY, el.y)
                maxX = max(maxX, el.x + el.width)
                maxY = max(maxY, el.y + el.depth)
            } else {
                minX = min(minX, el.x - 1f)
                minY = min(minY, el.y - 1f)
                maxX = max(maxX, el.x + 1f)
                maxY = max(maxY, el.y + 1f)
            }
        }
        return Bounds2D(minX - 2f, minY - 2f, maxX + 2f, maxY + 2f)
    }

    private fun raySegmentIntersect(
        ox: Float, oy: Float, dx: Float, dy: Float,
        x1: Float, y1: Float, x2: Float, y2: Float,
        maxDist: Float
    ): Float? {
        val vx = x2 - x1
        val vy = y2 - y1
        val denom = dx * vy - dy * vx
        if (abs(denom) < 1e-6f) return null
        val qpx = x1 - ox
        val qpy = y1 - oy
        val t = (qpx * vy - qpy * vx) / denom
        val u = (qpx * dy - qpy * dx) / denom
        return if (t in 0.05f..maxDist && u in 0f..1f) t else null
    }

    /**
     * Computes a wall-occluded CCTV Field-of-View coverage polygon in world meters.
     */
    fun computeCameraFovPolygon(
        cam: BuildingElement,
        walls: List<BuildingElement>,
        rays: Int = 40
    ): List<Point2D> {
        val ox = cam.x
        val oy = cam.y
        val range = cam.rangeMeters.coerceIn(1f, 35f)
        val fovRad = Math.toRadians(cam.fovDeg.coerceIn(15f, 360f).toDouble())
        val rotRad = Math.toRadians(cam.rotationDeg.toDouble())
        val startAngle = rotRad - fovRad / 2.0

        val pts = ArrayList<Point2D>(rays + 2)
        pts.add(Point2D(ox, oy))
        for (i in 0..rays) {
            val angle = startAngle + (fovRad * i) / rays
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            var minT = range
            for (w in walls) {
                val hit = raySegmentIntersect(ox, oy, dx, dy, w.x1, w.y1, w.x2, w.y2, minT)
                if (hit != null && hit < minT) minT = hit
            }
            pts.add(Point2D(ox + dx * minT, oy + dy * minT))
        }
        return pts
    }
}
