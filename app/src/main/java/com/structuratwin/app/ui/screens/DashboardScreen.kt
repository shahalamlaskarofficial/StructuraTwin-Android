package com.structuratwin.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.geometry.GeometryEngine
import com.structuratwin.app.ui.theme.AmberWarn
import com.structuratwin.app.ui.theme.CyanAccent
import com.structuratwin.app.ui.theme.EmeraldOk
import com.structuratwin.app.ui.theme.RoseDanger
import com.structuratwin.app.ui.viewmodel.AppUiState

@Composable
fun DashboardScreen(
    state: AppUiState,
    onNavigate: (String) -> Unit,
    onSelectFloor: (String) -> Unit
) {
    val project = state.activeProject ?: return
    val stats = state.analytics ?: return

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${project.buildingType} • ${project.address.ifBlank { "Offline Digital Twin" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickActionChip("Scan", Icons.Default.CameraAlt, Modifier.weight(1f)) { onNavigate("scan") }
                        QuickActionChip("2D Map", Icons.Default.Edit, Modifier.weight(1f)) { onNavigate("editor") }
                        QuickActionChip("3D Twin", Icons.Default.ViewInAr, Modifier.weight(1f)) { onNavigate("viewer3d") }
                        QuickActionChip("Safety", Icons.Default.Security, Modifier.weight(1f)) { onNavigate("safety") }
                    }
                }
            }
        }

        // KPI Grid
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Floors", "${stats.floorCount}", "Levels Mapped", CyanAccent, Modifier.weight(1f))
                KpiCard("Floor Area", "%.0f m²".format(stats.totalAreaSqM), "${stats.roomCount} Rooms", EmeraldOk, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("CCTV & Sec", "${stats.cctvCount} / ${stats.securityAssetCount}", "${stats.restrictedCount} Restricted", Color(0xFF06B6D4), Modifier.weight(1f))
                KpiCard("Fire & Exits", "${stats.fireAssetCount}", "${stats.emergencyExitCount} Exits", RoseDanger, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Wall Length", "%.1f m".format(stats.totalWallLengthM), "${stats.mepAssetCount} MEP Units", AmberWarn, Modifier.weight(1f))
                KpiCard("Data Sources", "${stats.detectedCount} AR", "${stats.estimatedCount} Est • ${stats.manualCount} Man", Color(0xFFA78BFA), Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Floor-Wise Infrastructure Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FilledTonalButton(onClick = { onNavigate("projects") }) {
                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("Projects")
                }
            }
        }

        items(project.floors) { floor ->
            val area = floor.elements.filter { it.type == AssetType.ROOM || it.type == AssetType.CORRIDOR }
                .sumOf { GeometryEngine.rectArea(it).toDouble() }
            val cams = floor.elements.count { it.type == AssetType.CCTV_DOME || it.type == AssetType.CCTV_BULLET || it.type == AssetType.CCTV_PTZ }
            val exits = floor.elements.count { it.type == AssetType.EMERGENCY_EXIT }
            val isActive = floor.id == project.activeFloorId

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onSelectFloor(floor.id)
                        onNavigate("editor")
                    },
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(floor.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Level ${floor.levelIndex} • ${floor.ceilingHeightMeters}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Area: %.1f m²  •  Assets: %d  •  CCTV: %d  •  Exits: %d".format(area, floor.elements.size, cams, exits),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun QuickActionChip(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun KpiCard(title: String, value: String, subtitle: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent.copy(alpha = 0.2f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(title, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
