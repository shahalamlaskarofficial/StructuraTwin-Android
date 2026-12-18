package com.structuratwin.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingProject
import com.structuratwin.app.data.model.FloorPlan
import com.structuratwin.app.geometry.GeometryEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExportManager(private val context: Context) {

    private val json = Json { prettyPrint = true; encodeDefaults = true }

    private fun exportDir(): File = File(context.filesDir, "exports").apply { mkdirs() }

    private fun slug(name: String): String =
        name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "building" }

    fun exportProjectJson(project: BuildingProject): File {
        val file = File(exportDir(), "${slug(project.name)}.stwin.json")
        file.writeText(json.encodeToString(project))
        return file
    }

    fun exportInventoryCsv(project: BuildingProject): File {
        val file = File(exportDir(), "${slug(project.name)}_inventory.csv")
        val sb = StringBuilder()
        sb.appendLine("Floor,UID,Name,Category,Type,RoomLocation,Dimensions,Status,Provenance,AccuracyM,InstallDate,Notes")
        for (fl in project.floors) {
            for (el in fl.elements) {
                val dim = when {
                    el.type.isLinear -> "%.2fm x %.1fm".format(GeometryEngine.wallLength(el), el.height)
                    el.type.isRectangular -> "%.2fm x %.2fm (%.1f m2)".format(el.width, el.depth, GeometryEngine.rectArea(el))
                    el.category == AssetCategory.SECURITY -> "FOV %.0f deg / Range %.1fm".format(el.fovDeg, el.rangeMeters)
                    else -> "Width %.1fm".format(el.width)
                }
                val row = listOf(
                    fl.name, el.uid, el.name, el.category.displayName, el.type.label,
                    el.roomLocation, dim, el.status, el.provenance.label,
                    el.accuracyMeters?.let { "%.2f".format(it) } ?: "",
                    el.installDate, el.notes
                ).joinToString(",") { ""${it.replace(""", """")}"" }
                sb.appendLine(row)
            }
        }
        file.writeText(sb.toString())
        return file
    }

    fun exportFloorPng(project: BuildingProject, floor: FloorPlan): File {
        val bmp = Bitmap.createBitmap(1600, 1100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawBlueprintToCanvas(canvas, project, floor, 1600, 1100)
        val file = File(exportDir(), "${slug(project.name)}_${slug(floor.name)}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()
        return file
    }

    fun exportFloorPdf(project: BuildingProject, floor: FloorPlan): File {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(1190, 842, 1).create() // A3 Landscape pts
        val page = pdf.startPage(pageInfo)
        drawBlueprintToCanvas(page.canvas, project, floor, 1190, 842)
        pdf.finishPage(page)

        val file = File(exportDir(), "${slug(project.name)}_${slug(floor.name)}.pdf")
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    /**
     * Exports the entire multi-floor building as a standard Wavefront .OBJ 3D mesh
     * compatible with Blender, MeshLab, AutoCAD, and online 3D viewers.
     */
    fun exportBuildingObj3D(project: BuildingProject): File {
        val file = File(exportDir(), "${slug(project.name)}_3d_model.obj")
        val sb = StringBuilder()
        sb.appendLine("# StructuraTwin 3D Digital Twin Export")
        sb.appendLine("# Project: ${project.name}")
        var vOffset = 1
        var cumY = 0f

        fun appendBox(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float) {
            sb.appendLine("v $x0 $y0 $z0")
            sb.appendLine("v $x1 $y0 $z0")
            sb.appendLine("v $x1 $y1 $z0")
            sb.appendLine("v $x0 $y1 $z0")
            sb.appendLine("v $x0 $y0 $z1")
            sb.appendLine("v $x1 $y0 $z1")
            sb.appendLine("v $x1 $y1 $z1")
            sb.appendLine("v $x0 $y1 $z1")
            val i = vOffset
            sb.appendLine("f $i ${i + 1} ${i + 2} ${i + 3}")
            sb.appendLine("f ${i + 4} ${i + 7} ${i + 6} ${i + 5}")
            sb.appendLine("f $i ${i + 4} ${i + 5} ${i + 1}")
            sb.appendLine("f ${i + 2} ${i + 6} ${i + 7} ${i + 3}")
            sb.appendLine("f $i ${i + 3} ${i + 7} ${i + 4}")
            sb.appendLine("f ${i + 1} ${i + 5} ${i + 6} ${i + 2}")
            vOffset += 8
        }

        for (fl in project.floors) {
            sb.appendLine("g Floor_${fl.levelIndex}_${slug(fl.name)}")
            val h = fl.ceilingHeightMeters
            for (el in fl.elements) {
                if (el.type.isRectangular) {
                    val topY = if (el.category == AssetCategory.CIRCULATION) cumY + h else cumY + 0.15f
                    appendBox(el.x, cumY, el.y, el.x + el.width, topY, el.y + el.depth)
                } else if (el.type.isLinear && el.category == AssetCategory.ARCHITECTURE) {
                    val minX = minOf(el.x1, el.x2) - el.thickness / 2f
                    val maxX = maxOf(el.x1, el.x2) + el.thickness / 2f
                    val minZ = minOf(el.y1, el.y2) - el.thickness / 2f
                    val maxZ = maxOf(el.y1, el.y2) + el.thickness / 2f
                    appendBox(minX, cumY, minZ, maxX, cumY + el.height, maxZ)
                }
            }
            cumY += h
        }

        file.writeText(sb.toString())
        return file
    }

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun drawBlueprintToCanvas(canvas: Canvas, project: BuildingProject, floor: FloorPlan, width: Int, height: Int) {
        val bgPaint = Paint().apply { color = Color.parseColor("#0B1120") }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val footerH = 92f
        val drawH = height - footerH
        val bounds = GeometryEngine.computeFloorBounds(floor.elements)
        val scale = minOf((width * 0.86f) / bounds.width.coerceAtLeast(6f), (drawH * 0.84f) / bounds.height.coerceAtLeast(6f))
        val offX = width / 2f - bounds.centerX * scale
        val offY = drawH / 2f - bounds.centerY * scale
        fun sx(x: Float) = x * scale + offX
        fun sy(y: Float) = y * scale + offY

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            textAlign = Paint.Align.CENTER
        }

        val walls = floor.elements.filter {
            it.type == AssetType.WALL_EXTERIOR || it.type == AssetType.WALL_INTERIOR || it.type == AssetType.WALL_FIRE_RATED
        }

        // Rooms
        for (el in floor.elements) {
            if (!el.type.isRectangular) continue
            fillPaint.color = el.colorHex.toInt()
            fillPaint.alpha = if (el.category == AssetCategory.RESTRICTED) 55 else 110
            canvas.drawRect(sx(el.x), sy(el.y), sx(el.x + el.width), sy(el.y + el.depth), fillPaint)
            strokePaint.color = if (el.category == AssetCategory.RESTRICTED) Color.parseColor("#F43F5E") else Color.parseColor("#64748B")
            strokePaint.strokeWidth = 2f
            strokePaint.pathEffect = if (el.category == AssetCategory.RESTRICTED) DashPathEffect(floatArrayOf(10f, 6f), 0f) else null
            canvas.drawRect(sx(el.x), sy(el.y), sx(el.x + el.width), sy(el.y + el.depth), strokePaint)
            strokePaint.pathEffect = null

            textPaint.textSize = 14f
            canvas.drawText(el.name, sx(el.x + el.width / 2f), sy(el.y + el.depth / 2f), textPaint)
        }

        // CCTV Cones
        for (el in floor.elements) {
            if (el.type == AssetType.CCTV_DOME || el.type == AssetType.CCTV_BULLET || el.type == AssetType.CCTV_PTZ) {
                val poly = GeometryEngine.computeCameraFovPolygon(el, walls, 36)
                if (poly.size >= 3) {
                    val path = Path()
                    path.moveTo(sx(poly[0].x), sy(poly[0].y))
                    for (i in 1 until poly.size) path.lineTo(sx(poly[i].x), sy(poly[i].y))
                    path.close()
                    fillPaint.color = el.colorHex.toInt()
                    fillPaint.alpha = 55
                    canvas.drawPath(path, fillPaint)
                }
            }
        }

        // Walls & Routes
        for (el in floor.elements) {
            if (!el.type.isLinear) continue
            strokePaint.color = when (el.type) {
                AssetType.WALL_FIRE_RATED -> Color.parseColor("#EA580C")
                AssetType.EVACUATION_ROUTE -> Color.parseColor("#22C55E")
                AssetType.UTILITY_CONNECTION -> Color.parseColor("#EAB308")
                else -> Color.parseColor("#E2E8F0")
            }
            strokePaint.strokeWidth = (el.thickness * scale).coerceAtLeast(3f)
            canvas.drawLine(sx(el.x1), sy(el.y1), sx(el.x2), sy(el.y2), strokePaint)
        }

        // Point Assets
        for (el in floor.elements) {
            if (el.type.isLinear || el.type.isRectangular) continue
            fillPaint.color = el.category.colorHex.toInt()
            fillPaint.alpha = 255
            canvas.drawCircle(sx(el.x), sy(el.y), 9f, fillPaint)
            textPaint.textSize = 11f
            canvas.drawText(el.uid, sx(el.x), sy(el.y) + 21f, textPaint)
        }

        // Architectural Title Block
        fillPaint.color = Color.parseColor("#0F172A")
        fillPaint.alpha = 255
        canvas.drawRect(0f, drawH, width.toFloat(), height.toFloat(), fillPaint)
        strokePaint.color = Color.parseColor("#38BDF8")
        strokePaint.strokeWidth = 3f
        canvas.drawLine(0f, drawH, width.toFloat(), drawH, strokePaint)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 22f
        textPaint.color = Color.WHITE
        canvas.drawText("${project.name}  —  ${floor.name}", 24f, drawH + 36f, textPaint)

        textPaint.textSize = 14f
        textPaint.color = Color.parseColor("#94A3B8")
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        canvas.drawText(
            "Level ${floor.levelIndex}  |  Ceiling: ${floor.ceilingHeightMeters}m  |  Assets on Floor: ${floor.elements.size}  |  Exported: $dateStr",
            24f,
            drawH + 68f,
            textPaint
        )
    }
}
