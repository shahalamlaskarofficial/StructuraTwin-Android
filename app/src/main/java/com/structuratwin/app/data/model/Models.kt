package com.structuratwin.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class DataProvenance(val label: String) {
    DETECTED("AR Detected"),
    ESTIMATED("Sensor Estimated"),
    MANUAL("Manual Entry")
}

@Serializable
enum class AssetCategory(val displayName: String, val colorHex: Long) {
    ARCHITECTURE("Architecture", 0xFF38BDF8),
    OPENING("Doors, Windows & Exits", 0xFF22C55E),
    CIRCULATION("Stairs & Elevators", 0xFFA78BFA),
    SECURITY("Security & CCTV", 0xFF06B6D4),
    FIRE_SAFETY("Emergency & Fire", 0xFFF97316),
    UTILITY_MEP("Building Infrastructure", 0xFFEAB308),
    RESTRICTED("Restricted Areas", 0xFFF43F5E),
    ANNOTATION("Labels & Routes", 0xFFFACC15)
}

@Serializable
enum class AssetType(
    val label: String,
    val category: AssetCategory,
    val isLinear: Boolean = false,
    val isRectangular: Boolean = false
) {
    // Architecture
    WALL_EXTERIOR("Exterior Wall", AssetCategory.ARCHITECTURE, isLinear = true),
    WALL_INTERIOR("Interior Partition", AssetCategory.ARCHITECTURE, isLinear = true),
    WALL_FIRE_RATED("Fire-Rated Wall", AssetCategory.ARCHITECTURE, isLinear = true),
    ROOM("Room / Space", AssetCategory.ARCHITECTURE, isRectangular = true),
    CORRIDOR("Corridor / Hallway", AssetCategory.ARCHITECTURE, isRectangular = true),

    // Openings
    DOOR_STANDARD("Standard Door", AssetCategory.OPENING),
    DOOR_DOUBLE("Double Entrance Door", AssetCategory.OPENING),
    ACCESS_CONTROL_POINT("Access-Control Door", AssetCategory.OPENING),
    WINDOW("Window", AssetCategory.OPENING),
    GLASS_FACADE("Glass Curtain Wall", AssetCategory.OPENING),
    EMERGENCY_EXIT("Emergency Exit", AssetCategory.OPENING),

    // Vertical Circulation
    STAIRCASE("Staircase", AssetCategory.CIRCULATION, isRectangular = true),
    EMERGENCY_STAIRCASE("Emergency Staircase", AssetCategory.CIRCULATION, isRectangular = true),
    ELEVATOR_PASSENGER("Passenger Elevator", AssetCategory.CIRCULATION, isRectangular = true),
    ELEVATOR_FREIGHT("Freight / Service Lift", AssetCategory.CIRCULATION, isRectangular = true),

    // Security Infrastructure
    CCTV_DOME("CCTV Dome Camera", AssetCategory.SECURITY),
    CCTV_BULLET("CCTV Bullet Camera", AssetCategory.SECURITY),
    CCTV_PTZ("CCTV PTZ 360°", AssetCategory.SECURITY),
    SECURITY_CONTROL_ROOM("Security Monitoring Room", AssetCategory.SECURITY, isRectangular = true),
    SECURITY_OFFICE("Security Office", AssetCategory.SECURITY, isRectangular = true),
    SECURITY_EQUIPMENT("Security Equipment / NVR", AssetCategory.SECURITY),

    // Restricted Areas
    RESTRICTED_AREA("Restricted Area", AssetCategory.RESTRICTED, isRectangular = true),

    // Emergency & Fire Safety
    FIRE_EXTINGUISHER("Fire Extinguisher", AssetCategory.FIRE_SAFETY),
    FIRE_ALARM("Fire Alarm Call Point", AssetCategory.FIRE_SAFETY),
    SMOKE_DETECTOR("Smoke Detector", AssetCategory.FIRE_SAFETY),
    FIRE_HYDRANT("Fire Hydrant / Hose Reel", AssetCategory.FIRE_SAFETY),
    FIRST_AID_STATION("First-Aid / AED Station", AssetCategory.FIRE_SAFETY),
    ASSEMBLY_POINT("Assembly Point", AssetCategory.FIRE_SAFETY),
    EVACUATION_ROUTE("Evacuation Route", AssetCategory.FIRE_SAFETY, isLinear = true),

    // Building Infrastructure (MEP & IT)
    ELECTRICAL_ROOM("Electrical Room", AssetCategory.UTILITY_MEP, isRectangular = true),
    DISTRIBUTION_PANEL("Distribution Panel", AssetCategory.UTILITY_MEP),
    WATER_SUPPLY("Water Supply System", AssetCategory.UTILITY_MEP),
    PLUMBING_RISER("Plumbing Infrastructure", AssetCategory.UTILITY_MEP),
    HVAC_UNIT("HVAC System", AssetCategory.UTILITY_MEP),
    SERVER_ROOM("Server / Data Room", AssetCategory.UTILITY_MEP, isRectangular = true),
    NETWORK_EQUIPMENT("Network Switch / Rack", AssetCategory.UTILITY_MEP),
    MAINTENANCE_ROOM("Maintenance Room", AssetCategory.UTILITY_MEP, isRectangular = true),
    STORAGE_AREA("Storage Area", AssetCategory.UTILITY_MEP, isRectangular = true),
    UTILITY_CONNECTION("Utility Conduit / Pipe", AssetCategory.UTILITY_MEP, isLinear = true),

    // Annotations
    TEXT_LABEL("Text Label", AssetCategory.ANNOTATION)
}

@Serializable
data class MaintenanceRecord(
    val id: String,
    val date: String,
    val inspector: String,
    val summary: String,
    val status: String
)

@Serializable
data class BuildingElement(
    val id: String,
    val uid: String,
    val name: String,
    val type: AssetType,
    val floorId: String,
    val roomLocation: String = "",
    // Point / Rect geometry in meters
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 1.2f,
    val depth: Float = 1.2f,
    // Linear geometry (walls, evacuation routes, utility conduits) in meters
    val x1: Float = 0f,
    val y1: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val thickness: Float = 0.22f,
    val height: Float = 3.4f,
    val rotationDeg: Float = 0f,
    // Security / CCTV parameters
    val fovDeg: Float = 95f,
    val rangeMeters: Float = 12f,
    val clearanceLevel: Int = 3,
    val colorHex: Long = 0xFF1E3A5F,
    // Smart Asset Management metadata
    val description: String = "",
    val photoPath: String? = null,
    val installDate: String = "2026-01-15",
    val status: String = "Operational",
    val notes: String = "",
    val maintenanceHistory: List<MaintenanceRecord> = emptyList(),
    // Provenance & scanning accuracy
    val provenance: DataProvenance = DataProvenance.MANUAL,
    val accuracyMeters: Float? = null
) {
    val category: AssetCategory get() = type.category
}

@Serializable
data class FloorPlan(
    val id: String,
    val name: String,
    val sectionName: String = "Main Wing",
    val levelIndex: Int = 0,
    val ceilingHeightMeters: Float = 3.6f,
    val elements: List<BuildingElement> = emptyList()
)

@Serializable
data class ScanCheckpoint(
    val id: String,
    val floorId: String,
    val timestampMs: Long,
    val modeLabel: String,
    val detectedPlanes: Int,
    val estimatedAreaSqM: Float,
    val accuracyMeters: Float,
    val notes: String = ""
)

@Serializable
data class BuildingProject(
    val id: String,
    val name: String,
    val address: String = "",
    val buildingType: String = "Commercial / Security HQ",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val activeFloorId: String = "floor_0",
    val floors: List<FloorPlan> = emptyList(),
    val scanCheckpoints: List<ScanCheckpoint> = emptyList()
)

data class BuildingAnalytics(
    val floorCount: Int,
    val roomCount: Int,
    val totalAreaSqM: Float,
    val totalWallLengthM: Float,
    val cctvCount: Int,
    val securityAssetCount: Int,
    val fireAssetCount: Int,
    val emergencyExitCount: Int,
    val mepAssetCount: Int,
    val restrictedCount: Int,
    val detectedCount: Int,
    val estimatedCount: Int,
    val manualCount: Int
)
