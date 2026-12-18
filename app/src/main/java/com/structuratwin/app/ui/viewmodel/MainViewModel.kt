package com.structuratwin.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingAnalytics
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.data.model.BuildingProject
import com.structuratwin.app.data.model.FloorPlan
import com.structuratwin.app.data.model.MaintenanceRecord
import com.structuratwin.app.data.model.ScanCheckpoint
import com.structuratwin.app.data.repository.ProjectRepository
import com.structuratwin.app.export.ExportManager
import com.structuratwin.app.geometry.Point2D
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class EditorTool(val label: String) {
    SELECT("Select"),
    MEASURE_DIST("Measure Dist"),
    MEASURE_AREA("Measure Area"),
    PLACE_ASSET("Place / Draw")
}

data class MeasurementItem(
    val isArea: Boolean,
    val points: List<Point2D>
)

data class AppUiState(
    val projects: List<BuildingProject> = emptyList(),
    val activeProject: BuildingProject? = null,
    val analytics: BuildingAnalytics? = null,
    val selectedElementId: String? = null,
    val editorTool: EditorTool = EditorTool.SELECT,
    val activeAssetType: AssetType = AssetType.WALL_EXTERIOR,
    val snapGrid: Boolean = true,
    val snapNode: Boolean = true,
    val showCameraCones: Boolean = true,
    val visibleCategories: Set<AssetCategory> = AssetCategory.entries.toSet(),
    val measurements: List<MeasurementItem> = emptyList(),
    val darkTheme: Boolean = true,
    val autoBackupEnabled: Boolean = true,
    val statusBanner: String? = null
) {
    val activeFloor: FloorPlan?
        get() = activeProject?.let { p -> p.floors.find { it.id == p.activeFloorId } ?: p.floors.firstOrNull() }

    val selectedElement: BuildingElement?
        get() = activeFloor?.elements?.find { it.id == selectedElementId }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = ProjectRepository(application)
    val exporter = ExportManager(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<BuildingProject>()
    private val redoStack = ArrayDeque<BuildingProject>()

    init {
        viewModelScope.launch {
            val seed = repository.ensureSeedProject()
            setProjectInternal(seed, recordUndo = false)
            repository.observeProjects().collect { list ->
                _uiState.update { it.copy(projects = list) }
            }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun showBanner(msg: String) {
        _uiState.update { it.copy(statusBanner = msg) }
    }

    private fun setProjectInternal(proj: BuildingProject, recordUndo: Boolean = true) {
        if (recordUndo) {
            _uiState.value.activeProject?.let { prev ->
                undoStack.addLast(prev)
                if (undoStack.size > 40) undoStack.removeFirst()
                redoStack.clear()
            }
        }
        val stats = repository.computeAnalytics(proj)
        _uiState.update { it.copy(activeProject = proj, analytics = stats) }
        viewModelScope.launch {
            repository.saveProject(proj, _uiState.value.autoBackupEnabled)
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) {
            showBanner("Nothing to undo")
            return
        }
        _uiState.value.activeProject?.let { redoStack.addLast(it) }
        val prev = undoStack.removeLast()
        setProjectInternal(prev, recordUndo = false)
        _uiState.update { it.copy(selectedElementId = null) }
    }

    fun redo() {
        if (redoStack.isEmpty()) {
            showBanner("Nothing to redo")
            return
        }
        _uiState.value.activeProject?.let { undoStack.addLast(it) }
        val next = redoStack.removeLast()
        setProjectInternal(next, recordUndo = false)
        _uiState.update { it.copy(selectedElementId = null) }
    }

    fun openProject(project: BuildingProject) {
        undoStack.clear()
        redoStack.clear()
        setProjectInternal(project, recordUndo = false)
        _uiState.update { it.copy(selectedElementId = null, measurements = emptyList()) }
        showBanner("Opened ${project.name}")
    }

    fun createNewProject(name: String, address: String) {
        val proj = repository.createBlankProject(name, address)
        openProject(proj)
    }

    fun loadSampleHQProject() {
        val sample = repository.createSampleHQProject().copy(id = "proj_hq_" + UUID.randomUUID().toString().take(6))
        openProject(sample)
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            val remaining = repository.getAllProjects()
            if (_uiState.value.activeProject?.id == id) {
                val next = remaining.firstOrNull() ?: repository.ensureSeedProject()
                setProjectInternal(next, recordUndo = false)
            }
            showBanner("Project deleted")
        }
    }

    fun importProjectJson(rawJson: String) {
        runCatching {
            val decoded = repository.json.decodeFromString<BuildingProject>(rawJson)
            openProject(decoded)
            showBanner("Imported ${decoded.name}")
        }.onFailure {
            showBanner("Import failed: ${it.message}")
        }
    }

    fun setActiveFloor(floorId: String) {
        val proj = _uiState.value.activeProject ?: return
        if (proj.floors.none { it.id == floorId }) return
        _uiState.update { it.copy(activeProject = proj.copy(activeFloorId = floorId), selectedElementId = null) }
    }

    fun addFloor(name: String, ceilingHeightM: Float = 3.6f, copyWallsFromActive: Boolean = true) {
        val proj = _uiState.value.activeProject ?: return
        val newId = "floor_" + UUID.randomUUID().toString().take(6)
        val copied = if (copyWallsFromActive) {
            _uiState.value.activeFloor?.elements?.filter {
                it.type == AssetType.WALL_EXTERIOR || it.category == AssetCategory.CIRCULATION
            }?.map {
                it.copy(id = "el_" + UUID.randomUUID().toString().take(6), floorId = newId)
            }.orEmpty()
        } else emptyList()

        val newFloor = FloorPlan(
            id = newId,
            name = name.ifBlank { "Floor ${proj.floors.size}" },
            levelIndex = proj.floors.size,
            ceilingHeightMeters = ceilingHeightM,
            elements = copied
        )
        setProjectInternal(proj.copy(activeFloorId = newId, floors = proj.floors + newFloor))
        showBanner("Added ${newFloor.name}")
    }

    fun deleteFloor(floorId: String) {
        val proj = _uiState.value.activeProject ?: return
        if (proj.floors.size <= 1) {
            showBanner("Cannot delete the only floor")
            return
        }
        val kept = proj.floors.filterNot { it.id == floorId }.mapIndexed { i, f -> f.copy(levelIndex = i) }
        val nextActive = if (proj.activeFloorId == floorId) kept.first().id else proj.activeFloorId
        setProjectInternal(proj.copy(activeFloorId = nextActive, floors = kept))
        showBanner("Floor removed")
    }

    fun addElementsToActiveFloor(elements: List<BuildingElement>, checkpoint: ScanCheckpoint? = null) {
        val proj = _uiState.value.activeProject ?: return
        val activeId = proj.activeFloorId
        val updatedFloors = proj.floors.map { fl ->
            if (fl.id == activeId) fl.copy(elements = fl.elements + elements) else fl
        }
        val checkpoints = if (checkpoint != null) proj.scanCheckpoints + checkpoint else proj.scanCheckpoints
        setProjectInternal(proj.copy(floors = updatedFloors, scanCheckpoints = checkpoints))
        if (elements.size == 1) {
            _uiState.update { it.copy(selectedElementId = elements.first().id) }
        }
    }

    fun updateElement(updated: BuildingElement, recordUndo: Boolean = true) {
        val proj = _uiState.value.activeProject ?: return
        val updatedFloors = proj.floors.map { fl ->
            if (fl.id == updated.floorId) {
                fl.copy(elements = fl.elements.map { if (it.id == updated.id) updated else it })
            } else fl
        }
        setProjectInternal(proj.copy(floors = updatedFloors), recordUndo = recordUndo)
    }

    fun deleteElement(elementId: String) {
        val proj = _uiState.value.activeProject ?: return
        val updatedFloors = proj.floors.map { fl ->
            fl.copy(elements = fl.elements.filterNot { it.id == elementId })
        }
        setProjectInternal(proj.copy(floors = updatedFloors))
        if (_uiState.value.selectedElementId == elementId) {
            _uiState.update { it.copy(selectedElementId = null) }
        }
    }

    fun addMaintenanceRecord(element: BuildingElement, inspector: String, summary: String, status: String) {
        val rec = MaintenanceRecord(
            id = "mnt_" + UUID.randomUUID().toString().take(6),
            date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()),
            inspector = inspector.ifBlank { "Facility Engineer" },
            summary = summary.ifBlank { "Routine inspection completed" },
            status = status
        )
        updateElement(element.copy(status = status, maintenanceHistory = listOf(rec) + element.maintenanceHistory))
        showBanner("Inspection logged for ${element.uid}")
    }

    fun selectElement(id: String?) {
        _uiState.update { it.copy(selectedElementId = id) }
    }

    fun setEditorTool(tool: EditorTool, assetType: AssetType? = null) {
        _uiState.update {
            it.copy(
                editorTool = tool,
                activeAssetType = assetType ?: it.activeAssetType
            )
        }
    }

    fun toggleSnapGrid() = _uiState.update { it.copy(snapGrid = !it.snapGrid) }
    fun toggleSnapNode() = _uiState.update { it.copy(snapNode = !it.snapNode) }
    fun toggleCameraCones() = _uiState.update { it.copy(showCameraCones = !it.showCameraCones) }
    fun toggleDarkTheme() = _uiState.update { it.copy(darkTheme = !it.darkTheme) }
    fun toggleAutoBackup() = _uiState.update { it.copy(autoBackupEnabled = !it.autoBackupEnabled) }

    fun toggleCategoryVisibility(cat: AssetCategory) {
        _uiState.update { state ->
            val next = state.visibleCategories.toMutableSet()
            if (!next.add(cat)) next.remove(cat)
            state.copy(visibleCategories = next)
        }
    }

    fun addMeasurement(item: MeasurementItem) {
        _uiState.update { it.copy(measurements = it.measurements + item) }
    }

    fun clearMeasurements() {
        _uiState.update { it.copy(measurements = emptyList()) }
    }

    fun exportAndShare(format: String) {
        val proj = _uiState.value.activeProject ?: return
        val floor = _uiState.value.activeFloor ?: return
        viewModelScope.launch {
            runCatching {
                val (file, mime): Pair<File, String> = when (format) {
                    "pdf" -> exporter.exportFloorPdf(proj, floor) to "application/pdf"
                    "png" -> exporter.exportFloorPng(proj, floor) to "image/png"
                    "obj" -> exporter.exportBuildingObj3D(proj) to "text/plain"
                    "csv" -> exporter.exportInventoryCsv(proj) to "text/csv"
                    else -> exporter.exportProjectJson(proj) to "application/json"
                }
                showBanner("Exported ${file.name}")
                exporter.shareFile(file, mime)
            }.onFailure {
                showBanner("Export failed: ${it.message}")
            }
        }
    }
}
