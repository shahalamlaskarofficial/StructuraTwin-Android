package com.structuratwin.app.data.repository

import android.content.Context
import com.structuratwin.app.data.db.AppDatabase
import com.structuratwin.app.data.db.ProjectEntity
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.data.model.BuildingAnalytics
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.data.model.BuildingProject
import com.structuratwin.app.data.model.DataProvenance
import com.structuratwin.app.data.model.FloorPlan
import com.structuratwin.app.data.model.MaintenanceRecord
import com.structuratwin.app.geometry.GeometryEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProjectRepository(private val context: Context) {

    private val dao = AppDatabase.getInstance(context).projectDao()

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeProjects(): Flow<List<BuildingProject>> {
        return dao.observeAll().map { entities ->
            entities.mapNotNull { runCatching { json.decodeFromString<BuildingProject>(it.payloadJson) }.getOrNull() }
        }
    }

    suspend fun getAllProjects(): List<BuildingProject> = withContext(Dispatchers.IO) {
        dao.getAllOnce().mapNotNull { runCatching { json.decodeFromString<BuildingProject>(it.payloadJson) }.getOrNull() }
    }

    suspend fun saveProject(project: BuildingProject, writeLocalBackup: Boolean = true) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAtMs = System.currentTimeMillis())
        val encoded = json.encodeToString(updated)
        dao.upsert(ProjectEntity(updated.id, updated.name, updated.updatedAtMs, encoded))
        if (writeLocalBackup) {
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            File(backupDir, "${updated.id}_autobackup.json").writeText(encoded)
        }
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun ensureSeedProject(): BuildingProject = withContext(Dispatchers.IO) {
        val existing = getAllProjects()
        if (existing.isNotEmpty()) return@withContext existing.first()
        val sample = createSampleHQProject()
        saveProject(sample)
        sample
    }

    fun computeAnalytics(project: BuildingProject): BuildingAnalytics {
        var rooms = 0
        var totalArea = 0f
        var wallLen = 0f
        var cctv = 0
        var secTotal = 0
        var fire = 0
        var exits = 0
        var mep = 0
        var restricted = 0
        var detected = 0
        var estimated = 0
        var manual = 0

        for (fl in project.floors) {
            for (el in fl.elements) {
                when (el.provenance) {
                    DataProvenance.DETECTED -> detected++
                    DataProvenance.ESTIMATED -> estimated++
                    DataProvenance.MANUAL -> manual++
                }
                when (el.type) {
                    AssetType.ROOM, AssetType.CORRIDOR -> {
                        rooms++
                        totalArea += GeometryEngine.rectArea(el)
                    }
                    AssetType.WALL_EXTERIOR, AssetType.WALL_INTERIOR, AssetType.WALL_FIRE_RATED -> {
                        wallLen += GeometryEngine.wallLength(el)
                    }
                    AssetType.CCTV_DOME, AssetType.CCTV_BULLET, AssetType.CCTV_PTZ -> {
                        cctv++; secTotal++
                    }
                    AssetType.EMERGENCY_EXIT -> {
                        exits++; fire++
                    }
                    else -> {
                        when (el.category) {
                            AssetCategory.SECURITY -> secTotal++
                            AssetCategory.FIRE_SAFETY -> fire++
                            AssetCategory.UTILITY_MEP -> mep++
                            AssetCategory.RESTRICTED -> restricted++
                            else -> Unit
                        }
                    }
                }
            }
        }
        return BuildingAnalytics(
            floorCount = project.floors.size,
            roomCount = rooms,
            totalAreaSqM = totalArea,
            totalWallLengthM = wallLen,
            cctvCount = cctv,
            securityAssetCount = secTotal,
            fireAssetCount = fire,
            emergencyExitCount = exits,
            mepAssetCount = mep,
            restrictedCount = restricted,
            detectedCount = detected,
            estimatedCount = estimated,
            manualCount = manual
        )
    }

    fun createBlankProject(name: String, address: String = ""): BuildingProject {
        return BuildingProject(
            id = "proj_" + UUID.randomUUID().toString().take(8),
            name = name.ifBlank { "New Building Project" },
            address = address,
            activeFloorId = "floor_0",
            floors = listOf(
                FloorPlan(
                    id = "floor_0",
                    name = "Ground Floor",
                    levelIndex = 0,
                    ceilingHeightMeters = 3.6f,
                    elements = emptyList()
                )
            )
        )
    }

    fun createSampleHQProject(): BuildingProject {
        val f0 = "floor_0"
        val f1 = "floor_1"
        val f2 = "floor_2"
        val defaultMaint = listOf(
            MaintenanceRecord("m1", "2026-11-12", "R. Sharma", "Quarterly compliance & calibration passed", "Passed")
        )

        val floor0Elements = listOf(
            // Rooms
            BuildingElement("r01", "RM-G01", "Main Atrium Lobby", AssetType.ROOM, f0, "Zone A", 0f, 0f, 14f, 9f, colorHex = 0xFF1E3A5F, description = "Public visitor lobby & reception"),
            BuildingElement("r02", "RM-G02", "Security Monitoring Room (SOC)", AssetType.SECURITY_CONTROL_ROOM, f0, "Zone B", 14f, 0f, 10f, 7f, colorHex = 0xFF164E63, description = "24/7 CCTV video wall & access hub", maintenanceHistory = defaultMaint),
            BuildingElement("r03", "RM-G03", "Security Office & Screening", AssetType.SECURITY_OFFICE, f0, "Zone B", 14f, 7f, 10f, 5f, colorHex = 0xFF1E293B, description = "Visitor badge verification desk"),
            BuildingElement("r04", "RM-G04", "Main Spine Corridor", AssetType.CORRIDOR, f0, "Core", 0f, 9f, 14f, 3.5f, colorHex = 0xFF27272A, description = "Primary egress hallway"),
            BuildingElement("r05", "MEP-G01", "Main Electrical & BMS Room", AssetType.ELECTRICAL_ROOM, f0, "Zone C", 0f, 12.5f, 8f, 7.5f, colorHex = 0xFF451A03, description = "LT/HT Switchgear & UPS backup"),
            BuildingElement("r06", "STR-G01", "Central Storage & Dock", AssetType.STORAGE_AREA, f0, "Zone C", 8f, 12.5f, 10f, 7.5f, colorHex = 0xFF3F3F46),
            BuildingElement("r07", "MNT-G01", "Maintenance & Plumbing Core", AssetType.MAINTENANCE_ROOM, f0, "Zone D", 18f, 12f, 6f, 8f, colorHex = 0xFF134E4A),

            // Restricted Areas
            BuildingElement("res01", "SEC-Z01", "SOC Biometric Vault", AssetType.RESTRICTED_AREA, f0, "RM-G02", 14.3f, 0.3f, 9.4f, 6.4f, clearanceLevel = 4, colorHex = 0xFFE11D48, description = "Biometric + Dual PIN Required"),
            BuildingElement("res02", "SEC-Z02", "High-Voltage Restricted Zone", AssetType.RESTRICTED_AREA, f0, "MEP-G01", 0.3f, 12.8f, 7.4f, 6.9f, clearanceLevel = 3, colorHex = 0xFFF97316, description = "Arc-flash PPE mandatory"),

            // Perimeter & Interior Walls
            BuildingElement("w01", "W-G01", "North Facade", AssetType.WALL_EXTERIOR, f0, x1 = 0f, y1 = 0f, x2 = 24f, y2 = 0f, thickness = 0.30f, height = 4.0f),
            BuildingElement("w02", "W-G02", "East Facade", AssetType.WALL_EXTERIOR, f0, x1 = 24f, y1 = 0f, x2 = 24f, y2 = 20f, thickness = 0.30f, height = 4.0f),
            BuildingElement("w03", "W-G03", "South Facade", AssetType.WALL_EXTERIOR, f0, x1 = 24f, y1 = 20f, x2 = 0f, y2 = 20f, thickness = 0.30f, height = 4.0f),
            BuildingElement("w04", "W-G04", "West Facade", AssetType.WALL_EXTERIOR, f0, x1 = 0f, y1 = 20f, x2 = 0f, y2 = 0f, thickness = 0.30f, height = 4.0f),
            BuildingElement("w05", "W-G05", "SOC Fire Wall W", AssetType.WALL_FIRE_RATED, f0, x1 = 14f, y1 = 0f, x2 = 14f, y2 = 12f, thickness = 0.25f, height = 4.0f),
            BuildingElement("w06", "W-G06", "SOC Fire Wall S", AssetType.WALL_FIRE_RATED, f0, x1 = 14f, y1 = 7f, x2 = 24f, y2 = 7f, thickness = 0.25f, height = 4.0f),
            BuildingElement("w07", "W-G07", "Lobby Partition", AssetType.WALL_INTERIOR, f0, x1 = 0f, y1 = 9f, x2 = 10f, y2 = 9f, thickness = 0.16f, height = 4.0f),
            BuildingElement("w08", "W-G08", "Electrical Fire Barrier", AssetType.WALL_FIRE_RATED, f0, x1 = 0f, y1 = 12.5f, x2 = 18f, y2 = 12.5f, thickness = 0.25f, height = 4.0f),
            BuildingElement("w09", "W-G09", "Electrical East Wall", AssetType.WALL_FIRE_RATED, f0, x1 = 8f, y1 = 12.5f, x2 = 8f, y2 = 20f, thickness = 0.25f, height = 4.0f),
            BuildingElement("w10", "W-G10", "Maintenance Wall", AssetType.WALL_INTERIOR, f0, x1 = 18f, y1 = 12f, x2 = 18f, y2 = 20f, thickness = 0.16f, height = 4.0f),

            // Doors, Windows & Exits
            BuildingElement("op01", "DR-G01", "Main Glass Entrance", AssetType.DOOR_DOUBLE, f0, "Main Lobby", x = 7f, y = 0f, width = 2.4f, rotationDeg = 0f),
            BuildingElement("op02", "AC-G01", "SOC Biometric Airlock", AssetType.ACCESS_CONTROL_POINT, f0, "SOC", x = 14f, y = 3.5f, width = 1.2f, rotationDeg = 90f, status = "Armed — Biometric"),
            BuildingElement("op03", "EX-G01", "West Emergency Exit", AssetType.EMERGENCY_EXIT, f0, "Corridor", x = 0f, y = 10.75f, width = 1.6f, rotationDeg = 90f, maintenanceHistory = defaultMaint),
            BuildingElement("op04", "EX-G02", "East Emergency Exit", AssetType.EMERGENCY_EXIT, f0, "Zone B", x = 24f, y = 9.5f, width = 1.6f, rotationDeg = 90f, maintenanceHistory = defaultMaint),
            BuildingElement("op05", "WIN-G01", "North Curtain Glass", AssetType.GLASS_FACADE, f0, "Main Lobby", x = 2.5f, y = 0f, width = 3.6f, rotationDeg = 0f),

            // Vertical Circulation
            BuildingElement("cir01", "ST-G01", "Pressurized Fire Stair A", AssetType.EMERGENCY_STAIRCASE, f0, "Core", x = 1.0f, y = 5.2f, width = 3.2f, depth = 3.4f),
            BuildingElement("cir02", "EL-G01", "Passenger Lift Bank 1", AssetType.ELEVATOR_PASSENGER, f0, "Core", x = 10.5f, y = 5.8f, width = 2.4f, depth = 2.4f),
            BuildingElement("cir03", "EL-G02", "Freight / Fire Lift B", AssetType.ELEVATOR_FREIGHT, f0, "Storage", x = 15.0f, y = 14.0f, width = 2.6f, depth = 2.8f),

            // CCTV Cameras & Security Equipment
            BuildingElement("cam01", "CAM-G01", "Main Lobby Dome 4K", AssetType.CCTV_DOME, f0, "Main Lobby", x = 0.7f, y = 0.7f, rotationDeg = 35f, fovDeg = 95f, rangeMeters = 13f, colorHex = 0xFF06B6D4, status = "Recording 4K", description = "PoE+ IR 30m, IP 10.20.1.101", maintenanceHistory = defaultMaint),
            BuildingElement("cam02", "CAM-G02", "Spine Corridor Bullet", AssetType.CCTV_BULLET, f0, "Corridor", x = 13.4f, y = 10.7f, rotationDeg = 180f, fovDeg = 62f, rangeMeters = 14f, colorHex = 0xFF38BDF8, status = "Recording 4K", description = "ANPR / Low-light, IP 10.20.1.102"),
            BuildingElement("cam03", "CAM-G03", "Loading Dock PTZ", AssetType.CCTV_PTZ, f0, "Storage", x = 8.6f, y = 13.2f, rotationDeg = 38f, fovDeg = 115f, rangeMeters = 11f, colorHex = 0xFF818CF8, status = "Auto-Patrol", description = "360° PTZ, IP 10.20.1.103"),
            BuildingElement("sec01", "NVR-G01", "Primary NVR & Access Rack", AssetType.SECURITY_EQUIPMENT, f0, "SOC", x = 22.0f, y = 2.0f, status = "Online — 64TB RAID6"),

            // Emergency & Fire Safety
            BuildingElement("fr01", "FE-G01", "Lobby CO2 Extinguisher", AssetType.FIRE_EXTINGUISHER, f0, "Main Lobby", x = 5.2f, y = 8.4f, status = "Charged", maintenanceHistory = defaultMaint),
            BuildingElement("fr02", "FH-G01", "Corridor Hydrant Reel", AssetType.FIRE_HYDRANT, f0, "Corridor", x = 9.0f, y = 11.9f, status = "Pressurized 7 Bar"),
            BuildingElement("fr03", "SD-G01", "Atrium Smoke Detector", AssetType.SMOKE_DETECTOR, f0, "Main Lobby", x = 7.0f, y = 4.5f, status = "Active"),
            BuildingElement("fr04", "FA-G01", "West Exit Alarm Pull", AssetType.FIRE_ALARM, f0, "Corridor", x = 0.8f, y = 9.6f, status = "Armed"),
            BuildingElement("fr05", "AID-G01", "Reception First-Aid & AED", AssetType.FIRST_AID_STATION, f0, "Main Lobby", x = 13.0f, y = 1.2f, status = "Stocked + AED"),
            BuildingElement("fr06", "EVAC-G01", "West Egress Path", AssetType.EVACUATION_ROUTE, f0, "Corridor", x1 = 12.5f, y1 = 10.75f, x2 = 0.5f, y2 = 10.75f, thickness = 0.2f),

            // MEP & Utility Infrastructure
            BuildingElement("mep01", "DB-G01", "Main LT Distribution Panel", AssetType.DISTRIBUTION_PANEL, f0, "Electrical Room", x = 2.0f, y = 15.0f, status = "415V 3-Phase Active"),
            BuildingElement("mep02", "WTR-G01", "Domestic Water Booster", AssetType.WATER_SUPPLY, f0, "Maintenance", x = 20.0f, y = 15.0f, status = "Nominal 4.2 Bar"),
            BuildingElement("mep03", "HVAC-G01", "Chiller AHU-01", AssetType.HVAC_UNIT, f0, "Maintenance", x = 22.0f, y = 18.0f, status = "Running — 21.5°C")
        )

        val floor1Elements = listOf(
            BuildingElement("r11", "RM-101", "Operations Floor", AssetType.ROOM, f1, "Zone A", 0f, 0f, 14f, 12f, colorHex = 0xFF1E293B),
            BuildingElement("r12", "SRV-101", "Tier-3 Server & Data Center", AssetType.SERVER_ROOM, f1, "Zone B", 14f, 0f, 10f, 10f, colorHex = 0xFF4C1D95, description = "Hot/cold aisle racks + FM200"),
            BuildingElement("r13", "RM-102", "Command Briefing Room", AssetType.ROOM, f1, "Zone C", 0f, 12f, 10f, 8f, colorHex = 0xFF312E81),
            BuildingElement("r14", "RM-103", "Staff Lounge & Utility", AssetType.ROOM, f1, "Zone D", 10f, 12f, 14f, 8f, colorHex = 0xFF422006),
            BuildingElement("res11", "SEC-Z11", "Data Center Tier-5 Vault", AssetType.RESTRICTED_AREA, f1, "SRV-101", 14.3f, 0.3f, 9.4f, 9.4f, clearanceLevel = 5, colorHex = 0xFFBE123C),
            BuildingElement("w11", "W-101", "North Wall", AssetType.WALL_EXTERIOR, f1, x1 = 0f, y1 = 0f, x2 = 24f, y2 = 0f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w12", "W-102", "East Wall", AssetType.WALL_EXTERIOR, f1, x1 = 24f, y1 = 0f, x2 = 24f, y2 = 20f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w13", "W-103", "South Wall", AssetType.WALL_EXTERIOR, f1, x1 = 24f, y1 = 20f, x2 = 0f, y2 = 20f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w14", "W-104", "West Wall", AssetType.WALL_EXTERIOR, f1, x1 = 0f, y1 = 20f, x2 = 0f, y2 = 0f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w15", "W-105", "Data Center Fire Wall W", AssetType.WALL_FIRE_RATED, f1, x1 = 14f, y1 = 0f, x2 = 14f, y2 = 10f, thickness = 0.25f, height = 3.6f),
            BuildingElement("w16", "W-106", "Data Center Fire Wall S", AssetType.WALL_FIRE_RATED, f1, x1 = 14f, y1 = 10f, x2 = 24f, y2 = 10f, thickness = 0.25f, height = 3.6f),
            BuildingElement("op11", "AC-101", "Data Center Mantrap", AssetType.ACCESS_CONTROL_POINT, f1, "SRV-101", x = 14f, y = 5f, width = 1.2f, rotationDeg = 90f),
            BuildingElement("op12", "EX-101", "Floor 1 Fire Exit", AssetType.EMERGENCY_EXIT, f1, "Ops", x = 0f, y = 10f, width = 1.5f, rotationDeg = 90f),
            BuildingElement("cir11", "ST-101", "Pressurized Fire Stair A", AssetType.EMERGENCY_STAIRCASE, f1, "Core", x = 1.0f, y = 5.2f, width = 3.2f, depth = 3.4f),
            BuildingElement("cir12", "EL-101", "Passenger Lift Bank 1", AssetType.ELEVATOR_PASSENGER, f1, "Core", x = 10.5f, y = 5.8f, width = 2.4f, depth = 2.4f),
            BuildingElement("cam11", "CAM-101", "Data Center Dome", AssetType.CCTV_DOME, f1, "SRV-101", x = 14.8f, y = 0.8f, rotationDeg = 45f, fovDeg = 105f, rangeMeters = 12f, colorHex = 0xFFF43F5E),
            BuildingElement("net11", "NET-101", "Core Fiber Distribution Rack", AssetType.NETWORK_EQUIPMENT, f1, "SRV-101", x = 19.0f, y = 4.5f, status = "100GbE Active"),
            BuildingElement("fr11", "FE-101", "Clean-Agent Extinguisher", AssetType.FIRE_EXTINGUISHER, f1, "SRV-101", x = 14.8f, y = 9.0f, status = "Charged FM-200")
        )

        val floor2Elements = listOf(
            BuildingElement("r21", "RM-201", "Executive Boardroom", AssetType.ROOM, f2, "North", 0f, 0f, 12f, 10f, colorHex = 0xFF312E81),
            BuildingElement("r22", "RM-202", "Director Suite", AssetType.ROOM, f2, "North", 12f, 0f, 12f, 10f, colorHex = 0xFF1E3A5F),
            BuildingElement("r23", "RM-203", "Executive Gallery & Terrace", AssetType.ROOM, f2, "South", 0f, 10f, 24f, 10f, colorHex = 0xFF1E293B),
            BuildingElement("w21", "W-201", "North Wall", AssetType.WALL_EXTERIOR, f2, x1 = 0f, y1 = 0f, x2 = 24f, y2 = 0f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w22", "W-202", "East Wall", AssetType.WALL_EXTERIOR, f2, x1 = 24f, y1 = 0f, x2 = 24f, y2 = 20f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w23", "W-203", "South Wall", AssetType.WALL_EXTERIOR, f2, x1 = 24f, y1 = 20f, x2 = 0f, y2 = 20f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w24", "W-204", "West Wall", AssetType.WALL_EXTERIOR, f2, x1 = 0f, y1 = 20f, x2 = 0f, y2 = 0f, thickness = 0.30f, height = 3.6f),
            BuildingElement("w25", "W-205", "Suite Divider", AssetType.WALL_INTERIOR, f2, x1 = 12f, y1 = 0f, x2 = 12f, y2 = 10f, thickness = 0.16f, height = 3.6f),
            BuildingElement("w26", "W-206", "Gallery Wall", AssetType.WALL_INTERIOR, f2, x1 = 0f, y1 = 10f, x2 = 24f, y2 = 10f, thickness = 0.16f, height = 3.6f),
            BuildingElement("op21", "EX-201", "Roof Egress Exit", AssetType.EMERGENCY_EXIT, f2, "Gallery", x = 0f, y = 12f, width = 1.5f, rotationDeg = 90f),
            BuildingElement("cir21", "ST-201", "Pressurized Fire Stair A", AssetType.EMERGENCY_STAIRCASE, f2, "Core", x = 1.0f, y = 5.2f, width = 3.2f, depth = 3.4f),
            BuildingElement("cir22", "EL-201", "Passenger Lift Bank 1", AssetType.ELEVATOR_PASSENGER, f2, "Core", x = 10.5f, y = 5.8f, width = 2.4f, depth = 2.4f),
            BuildingElement("cam21", "CAM-201", "Executive Gallery Dome", AssetType.CCTV_DOME, f2, "Gallery", x = 23.0f, y = 11.0f, rotationDeg = 150f, fovDeg = 100f, rangeMeters = 15f, colorHex = 0xFF06B6D4),
            BuildingElement("fr21", "SD-201", "Boardroom Smoke Detector", AssetType.SMOKE_DETECTOR, f2, "Boardroom", x = 6.0f, y = 5.0f, status = "Active")
        )

        return BuildingProject(
            id = "proj_aegis_twin_hq",
            name = "Aegis Tower — Digital Twin HQ",
            address = "Sector 4 Infrastructure Park",
            buildingType = "High-Security Operations & Data Center",
            activeFloorId = f0,
            floors = listOf(
                FloorPlan(f0, "Ground Floor — Lobby & SOC", "Main Tower", 0, 4.0f, floor0Elements),
                FloorPlan(f1, "1st Floor — Ops & Data Center", "Main Tower", 1, 3.6f, floor1Elements),
                FloorPlan(f2, "2nd Floor — Executive Wing", "Main Tower", 2, 3.6f, floor2Elements)
            )
        )
    }
}
