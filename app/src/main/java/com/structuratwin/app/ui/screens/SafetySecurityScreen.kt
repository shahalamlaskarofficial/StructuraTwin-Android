package com.structuratwin.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.AssetType
import com.structuratwin.app.ui.theme.CyanAccent
import com.structuratwin.app.ui.theme.RoseDanger
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.MainViewModel

@Composable
fun SafetySecurityScreen(state: AppUiState, viewModel: MainViewModel) {
    val project = state.activeProject ?: return

    val cameras = project.floors.flatMap { fl ->
        fl.elements.filter { it.type == AssetType.CCTV_DOME || it.type == AssetType.CCTV_BULLET || it.type == AssetType.CCTV_PTZ }
            .map { fl.name to it }
    }
    val restricted = project.floors.flatMap { fl ->
        fl.elements.filter { it.category == AssetCategory.RESTRICTED }.map { fl.name to it }
    }
    val fireItems = project.floors.flatMap { fl ->
        fl.elements.filter { it.category == AssetCategory.FIRE_SAFETY || it.type == AssetType.EMERGENCY_EXIT }
            .map { fl.name to it }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Security & Emergency Command", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("CCTV coverage, restricted clearance zones, emergency exits & fire equipment audits.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            Text("CCTV Surveillance Network (${cameras.size})", style = MaterialTheme.typography.titleMedium, color = CyanAccent, fontWeight = FontWeight.SemiBold)
        }
        items(cameras) { (flName, cam) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${cam.uid} — ${cam.name}", fontWeight = FontWeight.Bold)
                        Text(cam.status, style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    }
                    Text("$flName • FOV ${cam.fovDeg.toInt()}° • Range ${cam.rangeMeters.toInt()}m • ${cam.description}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(onClick = { viewModel.addMaintenanceRecord(cam, "Security Officer", "Lens & stream check passed", "Recording 4K") }) {
                        Text("Log Camera Check")
                    }
                }
            }
        }

        item {
            Text("Restricted Clearance Zones (${restricted.size})", style = MaterialTheme.typography.titleMedium, color = RoseDanger, fontWeight = FontWeight.SemiBold)
        }
        items(restricted) { (flName, zone) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("LVL ${zone.clearanceLevel} • ${zone.name} (${zone.uid})", fontWeight = FontWeight.Bold)
                    Text("$flName • ${zone.description.ifBlank { "Authorized Personnel Only" }}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            Text("Emergency & Fire Safety Equipment (${fireItems.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        items(fireItems) { (flName, item) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${item.uid} — ${item.name}", fontWeight = FontWeight.SemiBold)
                        Text(item.status, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("${item.type.label} • $flName • Audits: ${item.maintenanceHistory.size}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(onClick = { viewModel.addMaintenanceRecord(item, "Fire Marshal", "Safety inspection passed", "Verified OK") }) {
                        Text("Log Safety Inspection")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}
