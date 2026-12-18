package com.structuratwin.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.data.model.DataProvenance
import com.structuratwin.app.geometry.GeometryEngine
import com.structuratwin.app.geometry.Point2D
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.EditorTool
import com.structuratwin.app.ui.viewmodel.MainViewModel
import com.structuratwin.app.ui.viewmodel.MeasurementItem
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun Editor2DScreen(
    state: AppUiState,
    viewModel: MainViewModel,
    onSwitch3D: () -> Unit
) {
    val project = state.activeProject ?: return
    val floor = state.activeFloor ?: return

    var camX by remember { mutableFloatStateOf(12f) }
    var camY by remember { mutableFloatStateOf(10f) }
    var scale by remember { mutableFloatStateOf(28f) } // px per meter

    var drawStart by remember { mutableStateOf<Point2D?>(null) }
    var drawCurrent by remember { mutableStateOf<Point2D?>(null) }
    var areaPoints by remember { mutableStateOf<List<Point2D>>(emptyList()) }

    var showAddFloorDialog by remember { mutableStateOf(false) }
    var showLayersDialog by remember { mutableStateOf(false) }
    var showAssetPicker by remember { mutableStateOf(false) }
    var newFloorName by remember { mutableStateOf("") }
    var copyWalls by remember { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Floor & Action Strip
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        project.floors.forEach { fl ->
                            FilterChip(
                                selected = fl.id == floor.id,
                                onClick = { viewModel.setActiveFloor(fl.id) },
                                label = { Text("L${fl.levelIndex}: ${fl.name.take(14)}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        IconButton(onClick = { showAddFloorDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Floor")
                        }
                    }
                    Row {
                        IconButton(onClick = { viewModel.undo() }) { Icon(Icons.Default.Undo, contentDescription = "Undo") }
                        IconButton(onClick = { viewModel.redo() }) { Icon(Icons.Default.Redo, contentDescription = "Redo") }
                        IconButton(onClick = { showLayersDialog = true }) { Icon(Icons.Default.Layers, contentDescription = "Layers") }
                        IconButton(onClick = onSwitch3D) { Icon(Icons.Default.ViewInAr, contentDescription = "3D View") }
                    }
                }

                // Tool Mode Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.editorTool == EditorTool.SELECT,
                        onClick = { viewModel.setEditorTool(EditorTool.SELECT); drawStart = null; areaPoints = emptyList() },
                        label = { Text("Select / Pan") }
                    )
                    FilterChip(
                        selected = state.editorTool == EditorTool.PLACE_ASSET,
                        onClick = { showAssetPicker = true },
                        label = { Text("Add: ${state.activeAssetType.label}") }
                    )
                    FilterChip(
                        selected = state.editorTool == EditorTool.MEASURE_DIST,
                        onClick = { viewModel.setEditorTool(EditorTool.MEASURE_DIST); drawStart = null },
                        label = { Text("Dist (m)") }
                    )
                    FilterChip(
                        selected = state.editorTool == EditorTool.MEASURE_AREA,
                        onClick = { viewModel.setEditorTool(EditorTool.MEASURE_AREA); areaPoints = emptyList() },
                        label = { Text("Area (m²)") }
                    )
                    FilterChip(
                        selected = state.snapGrid,
                        onClick = { viewModel.toggleSnapGrid() },
                        label = { Text("Snap") }
                    )
                    FilterChip(
                        selected = state.showCameraCones,
                        onClick = { viewModel.toggleCameraCones() },
                        label = { Text("CCTV FOV") }
                    )
                }
            }
        }

        // Interactive 2D CAD Canvas
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(Color(0xFF090D16))) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(floor.id, state.editorTool, state.activeAssetType, state.snapGrid, state.snapNode, camX, camY, scale) {
                        detectTapGestures { offset ->
                            val wx = (offset.x - size.width / 2f) / scale + camX
                            val wy = (offset.y - size.height / 2f) / scale + camY
                            val snapped = GeometryEngine.snapPoint(wx, wy, floor.elements, state.snapGrid, state.snapNode)

                            when (state.editorTool) {
                                EditorTool.SELECT -> {
                                    val hit = floor.elements.asReversed().firstOrNull { el ->
                                        el.category in state.visibleCategories && GeometryEngine.hitTest(el, wx, wy, 18f / scale)
                                    }
                                    viewModel.selectElement(hit?.id)
                                }
                                EditorTool.PLACE_ASSET -> {
                                    val type = state.activeAssetType
                                    if (!type.isLinear && !type.isRectangular) {
                                        val tag = UUID.randomUUID().toString().take(4).uppercase()
                                        val el = BuildingElement(
                                            id = "el_$tag",
                                            uid = "${type.name.take(3)}-$tag",
                                            name = type.label,
                                            type = type,
                                            floorId = floor.id,
                                            x = snapped.x,
                                            y = snapped.y,
                                            colorHex = type.category.colorHex,
                                            provenance = DataProvenance.MANUAL
                                        )
                                        viewModel.addElementsToActiveFloor(listOf(el))
                                    } else if (type.isLinear) {
                                        val st = drawStart
                                        if (st == null) {
                                            drawStart = snapped
                                            drawCurrent = snapped
                                        } else {
                                            val tag = UUID.randomUUID().toString().take(4).uppercase()
                                            val el = BuildingElement(
                                                id = "ln_$tag",
                                                uid = "${type.name.take(2)}-$tag",
                                                name = type.label,
                                                type = type,
                                                floorId = floor.id,
                                                x1 = st.x, y1 = st.y, x2 = snapped.x, y2 = snapped.y,
                                                height = floor.ceilingHeightMeters,
                                                thickness = if (type == AssetType.WALL_EXTERIOR) 0.30f else 0.18f,
                                                colorHex = type.category.colorHex,
                                                provenance = DataProvenance.MANUAL
                                            )
                                            viewModel.addElementsToActiveFloor(listOf(el))
                                            drawStart = snapped
                                        }
                                    }
                                }
                                EditorTool.MEASURE_DIST -> {
                                    val st = drawStart
                                    if (st == null) {
                                        drawStart = snapped
                                    } else {
                                        viewModel.addMeasurement(MeasurementItem(isArea = false, points = listOf(st, snapped)))
                                        drawStart = null
                                    }
                                }
                                EditorTool.MEASURE_AREA -> {
                                    areaPoints = areaPoints + snapped
                                    if (areaPoints.size >= 4 && GeometryEngine.distance(snapped.x, snapped.y, areaPoints.first().x, areaPoints.first().y) < 0.8f) {
                                        viewModel.addMeasurement(MeasurementItem(isArea = true, points = areaPoints.dropLast(1)))
                                        areaPoints = emptyList()
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(floor.id, state.editorTool, state.activeAssetType, state.selectedElementId, camX, camY, scale) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val wx = (offset.x - size.width / 2f) / scale + camX
                                val wy = (offset.y - size.height / 2f) / scale + camY
                                val snapped = GeometryEngine.snapPoint(wx, wy, floor.elements, state.snapGrid, state.snapNode)
                                if (state.editorTool == EditorTool.PLACE_ASSET && state.activeAssetType.isRectangular) {
                                    drawStart = snapped
                                    drawCurrent = snapped
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (state.editorTool == EditorTool.PLACE_ASSET && state.activeAssetType.isRectangular) {
                                    val wx = (change.position.x - size.width / 2f) / scale + camX
                                    val wy = (change.position.y - size.height / 2f) / scale + camY
                                    drawCurrent = GeometryEngine.snapPoint(wx, wy, floor.elements, state.snapGrid, state.snapNode)
                                } else {
                                    val sel = state.selectedElement
                                    if (state.editorTool == EditorTool.SELECT && sel != null) {
                                        val dx = dragAmount.x / scale
                                        val dy = dragAmount.y / scale
                                        val moved = if (sel.type.isLinear) {
                                            sel.copy(x1 = sel.x1 + dx, y1 = sel.y1 + dy, x2 = sel.x2 + dx, y2 = sel.y2 + dy)
                                        } else {
                                            sel.copy(x = sel.x + dx, y = sel.y + dy)
                                        }
                                        viewModel.updateElement(moved, recordUndo = false)
                                    } else {
                                        camX -= dragAmount.x / scale
                                        camY -= dragAmount.y / scale
                                    }
                                }
                            },
                            onDragEnd = {
                                val st = drawStart
                                val cur = drawCurrent
                                if (state.editorTool == EditorTool.PLACE_ASSET && state.activeAssetType.isRectangular && st != null && cur != null) {
                                    val w = abs(cur.x - st.x)
                                    val d = abs(cur.y - st.y)
                                    if (w >= 0.5f && d >= 0.5f) {
                                        val type = state.activeAssetType
                                        val tag = UUID.randomUUID().toString().take(4).uppercase()
                                        val el = BuildingElement(
                                            id = "rect_$tag",
                                            uid = "${type.name.take(3)}-$tag",
                                            name = type.label,
                                            type = type,
                                            floorId = floor.id,
                                            x = min(st.x, cur.x),
                                            y = min(st.y, cur.y),
                                            width = w,
                                            depth = d,
                                            height = floor.ceilingHeightMeters,
                                            colorHex = type.category.colorHex,
                                            provenance = DataProvenance.MANUAL
                                        )
                                        viewModel.addElementsToActiveFloor(listOf(el))
                                    }
                                    drawStart = null
                                    drawCurrent = null
                                }
                            }
                        )
                    }
            ) {
                fun toScreen(wx: Float, wy: Float) = Offset(
                    (wx - camX) * scale + size.width / 2f,
                    (wy - camY) * scale + size.height / 2f
                )

                // 1. Metric Grid
                val leftM = ((0f - size.width / 2f) / scale + camX).toInt() - 1
                val rightM = ((size.width / 2f) / scale + camX).toInt() + 1
                val topM = ((0f - size.height / 2f) / scale + camY).toInt() - 1
                val bottomM = ((size.height / 2f) / scale + camY).toInt() + 1

                for (gx in leftM..rightM) {
                    val sx = toScreen(gx.toFloat(), 0f).x
                    drawLine(Color(0x1E94A3B8), Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
                }
                for (gy in topM..bottomM) {
                    val sy = toScreen(0f, gy.toFloat()).y
                    drawLine(Color(0x1E94A3B8), Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
                }

                val walls = floor.elements.filter {
                    it.type == AssetType.WALL_EXTERIOR || it.type == AssetType.WALL_INTERIOR || it.type == AssetType.WALL_FIRE_RATED
                }

                // 2. Rectangular Rooms, Circulation & Restricted Areas
                for (el in floor.elements) {
                    if (!el.type.isRectangular || el.category !in state.visibleCategories) continue
                    val tl = toScreen(el.x, el.y)
                    val rectSize = Size(el.width * scale, el.depth * scale)
                    val baseColor = Color(el.colorHex)
                    val isRestricted = el.category == AssetCategory.RESTRICTED
                    drawRect(baseColor.copy(alpha = if (isRestricted) 0.22f else 0.42f), topLeft = tl, size = rectSize)
                    drawRect(
                        color = if (el.id == state.selectedElementId) Color(0xFF38BDF8) else if (isRestricted) Color(0xFFF43F5E) else Color(0x5594A3B8),
                        topLeft = tl,
                        size = rectSize,
                        style = Stroke(
                            width = if (el.id == state.selectedElementId) 3.5f else 1.5f,
                            pathEffect = if (isRestricted) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null
                        )
                    )
                }

                // 3. Wall-Occluded CCTV Camera Coverage Zones
                if (state.showCameraCones && AssetCategory.SECURITY in state.visibleCategories) {
                    for (el in floor.elements) {
                        if (el.type == AssetType.CCTV_DOME || el.type == AssetType.CCTV_BULLET || el.type == AssetType.CCTV_PTZ) {
                            val poly = GeometryEngine.computeCameraFovPolygon(el, walls, 36)
                            if (poly.size >= 3) {
                                val path = Path()
                                val first = toScreen(poly[0].x, poly[0].y)
                                path.moveTo(first.x, first.y)
                                for (i in 1 until poly.size) {
                                    val pt = toScreen(poly[i].x, poly[i].y)
                                    path.lineTo(pt.x, pt.y)
                                }
                                path.close()
                                val col = Color(el.colorHex)
                                drawPath(path, col.copy(alpha = 0.22f))
                                drawPath(path, col.copy(alpha = 0.7f), style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                            }
                        }
                    }
                }

                // 4. Walls, Evacuation Routes & Utility Conduits
                for (el in floor.elements) {
                    if (!el.type.isLinear || el.category !in state.visibleCategories) continue
                    val p1 = toScreen(el.x1, el.y1)
                    val p2 = toScreen(el.x2, el.y2)
                    val col = when {
                        el.id == state.selectedElementId -> Color(0xFF38BDF8)
                        el.type == AssetType.WALL_FIRE_RATED -> Color(0xFFEA580C)
                        el.type == AssetType.EVACUATION_ROUTE -> Color(0xFF22C55E)
                        el.type == AssetType.UTILITY_CONNECTION -> Color(0xFFEAB308)
                        el.type == AssetType.WALL_EXTERIOR -> Color(0xFFF1F5F9)
                        else -> Color(0xFF94A3B8)
                    }
                    drawLine(
                        color = col,
                        start = p1,
                        end = p2,
                        strokeWidth = (el.thickness * scale).coerceAtLeast(4f),
                        pathEffect = if (el.type == AssetType.EVACUATION_ROUTE) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null
                    )
                }

                // 5. Point Assets (Doors, Windows, Exits, CCTV, Fire, MEP, Labels)
                for (el in floor.elements) {
                    if (el.type.isLinear || el.type.isRectangular || el.category !in state.visibleCategories) continue
                    val p = toScreen(el.x, el.y)
                    val isSel = el.id == state.selectedElementId
                    val col = Color(el.category.colorHex)
                    drawCircle(col.copy(alpha = 0.28f), radius = if (isSel) 20f else 14f, center = p)
                    drawCircle(col, radius = 8f, center = p)
                    if (el.category == AssetCategory.SECURITY || el.category == AssetCategory.OPENING) {
                        val rad = Math.toRadians(el.rotationDeg.toDouble())
                        val dir = Offset(p.x + (cos(rad) * 16f).toFloat(), p.y + (sin(rad) * 16f).toFloat())
                        drawLine(Color.White, p, dir, strokeWidth = 2.5f)
                    }
                    if (isSel) {
                        drawCircle(Color(0xFF38BDF8), radius = 22f, center = p, style = Stroke(width = 2.5f))
                    }
                }

                // 6. Active Preview & Saved Measurements
                val st = drawStart
                val cur = drawCurrent
                if (st != null && cur != null && state.activeAssetType.isRectangular) {
                    val tl = toScreen(min(st.x, cur.x), min(st.y, cur.y))
                    drawRect(
                        Color(0x3338BDF8),
                        topLeft = tl,
                        size = Size(abs(cur.x - st.x) * scale, abs(cur.y - st.y) * scale)
                    )
                }
                for (m in state.measurements) {
                    if (!m.isArea && m.points.size == 2) {
                        drawLine(Color(0xFFFBBF24), toScreen(m.points[0].x, m.points[0].y), toScreen(m.points[1].x, m.points[1].y), strokeWidth = 3f)
                    } else if (m.isArea && m.points.size >= 3) {
                        val path = Path()
                        val f = toScreen(m.points[0].x, m.points[0].y)
                        path.moveTo(f.x, f.y)
                        for (i in 1 until m.points.size) {
                            val pt = toScreen(m.points[i].x, m.points[i].y)
                            path.lineTo(pt.x, pt.y)
                        }
                        path.close()
                        drawPath(path, Color(0x33FBBF24))
                        drawPath(path, Color(0xFFFBBF24), style = Stroke(width = 2.5f))
                    }
                }
            }

            // Zoom Controls Overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC0F172A))
            ) {
                IconButton(onClick = { scale = (scale * 1.2f).coerceAtMost(140f) }) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = Color.White)
                }
                IconButton(onClick = { scale = (scale / 1.2f).coerceAtLeast(8f) }) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = Color.White)
                }
            }

            // Live Measurement Readout Pill
            if (state.measurements.isNotEmpty()) {
                val last = state.measurements.last()
                val label = if (!last.isArea && last.points.size == 2) {
                    "Measured: %.2f m".format(GeometryEngine.distance(last.points[0].x, last.points[0].y, last.points[1].x, last.points[1].y))
                } else {
                    "Area: %.2f m²".format(GeometryEngine.polygonArea(last.points))
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xDD0F172A))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = Color(0xFFFBBF24), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { viewModel.clearMeasurements() }) { Text("Clear") }
                }
            }
        }

        // Selected Element Quick Inspector Bar
        val sel = state.selectedElement
        if (sel != null) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, tonalElevation = 4.dp) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${sel.name} (${sel.uid})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            val meta = when {
                                sel.type.isLinear -> "Length %.2fm • ${sel.provenance.label}".format(GeometryEngine.wallLength(sel))
                                sel.type.isRectangular -> "%.1fm × %.1fm (%.1f m²) • ${sel.provenance.label}".format(sel.width, sel.depth, GeometryEngine.rectArea(sel))
                                else -> "Angle %.0f° • ${sel.provenance.label}".format(sel.rotationDeg)
                            }
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row {
                            IconButton(onClick = { viewModel.updateElement(sel.copy(rotationDeg = (sel.rotationDeg + 15f) % 360f)) }) {
                                Icon(Icons.Default.RotateRight, contentDescription = "Rotate")
                            }
                            IconButton(onClick = { viewModel.deleteElement(sel.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (sel.type == AssetType.CCTV_DOME || sel.type == AssetType.CCTV_BULLET || sel.type == AssetType.CCTV_PTZ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Range %.0fm".format(sel.rangeMeters), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = sel.rangeMeters,
                                onValueChange = { viewModel.updateElement(sel.copy(rangeMeters = it), recordUndo = false) },
                                valueRange = 3f..28f,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Asset Picker Dialog
    if (showAssetPicker) {
        AlertDialog(
            onDismissRequest = { showAssetPicker = false },
            title = { Text("Select Asset to Place / Draw") },
            text = {
                Column(
                    modifier = Modifier.height(380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetCategory.entries.forEach { cat ->
                        Text(cat.displayName, fontWeight = FontWeight.Bold, color = Color(cat.colorHex), style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AssetType.entries.filter { it.category == cat }.forEach { type ->
                                FilterChip(
                                    selected = state.activeAssetType == type,
                                    onClick = {
                                        viewModel.setEditorTool(EditorTool.PLACE_ASSET, type)
                                        drawStart = null
                                        showAssetPicker = false
                                    },
                                    label = { Text(type.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAssetPicker = false }) { Text("Close") } }
        )
    }

    // Add Floor Dialog
    if (showAddFloorDialog) {
        AlertDialog(
            onDismissRequest = { showAddFloorDialog = false },
            title = { Text("Add Building Floor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newFloorName, onValueChange = { newFloorName = it }, label = { Text("Floor Name") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = copyWalls, onCheckedChange = { copyWalls = it })
                        Text("Copy exterior walls & shafts from current floor", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addFloor(newFloorName, 3.6f, copyWalls)
                    newFloorName = ""; showAddFloorDialog = false
                }) { Text("Add Floor") }
            },
            dismissButton = { TextButton(onClick = { showAddFloorDialog = false }) { Text("Cancel") } }
        )
    }

    // Layers Dialog
    if (showLayersDialog) {
        AlertDialog(
            onDismissRequest = { showLayersDialog = false },
            title = { Text("Visibility Layers") },
            text = {
                Column {
                    AssetCategory.entries.forEach { cat ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = cat in state.visibleCategories,
                                onCheckedChange = { viewModel.toggleCategoryVisibility(cat) }
                            )
                            Text(cat.displayName)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLayersDialog = false }) { Text("Done") } }
        )
    }
}
