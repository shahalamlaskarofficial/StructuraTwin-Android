package com.structuratwin.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structuratwin.app.data.model.AssetCategory
import com.structuratwin.app.data.model.BuildingElement
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.MainViewModel

@Composable
fun InventoryScreen(state: AppUiState, viewModel: MainViewModel) {
    val project = state.activeProject ?: return
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var inspectedElement by remember { mutableStateOf<BuildingElement?>(null) }

    val allItems = remember(project, query, selectedCategory) {
        project.floors.flatMap { fl -> fl.elements.map { fl.name to it } }.filter { (_, el) ->
            val catOk = selectedCategory == null || el.category == selectedCategory
            val q = query.trim().lowercase()
            val qOk = q.isEmpty() ||
                el.name.lowercase().contains(q) ||
                el.uid.lowercase().contains(q) ||
                el.type.label.lowercase().contains(q) ||
                el.roomLocation.lowercase().contains(q) ||
                el.status.lowercase().contains(q)
            catOk && qOk
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Smart Asset Inventory (${allItems.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search UID, name, room, CCTV, status...") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = selectedCategory == null, onClick = { selectedCategory = null }, label = { Text("All") })
            AssetCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat.displayName) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(allItems) { (floorName, el) ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { inspectedElement = el },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${el.name} • ${el.uid}", fontWeight = FontWeight.SemiBold)
                            Text(el.provenance.label, style = MaterialTheme.typography.labelSmall, color = Color(el.category.colorHex))
                        }
                        Text(
                            "${el.type.label}  •  $floorName${if (el.roomLocation.isNotBlank()) " (${el.roomLocation})" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Status: ${el.status}  •  Installed: ${el.installDate}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    // Smart Asset Inspector & Maintenance Log Dialog
    inspectedElement?.let { el ->
        var editName by remember(el.id) { mutableStateOf(el.name) }
        var editRoom by remember(el.id) { mutableStateOf(el.roomLocation) }
        var editDesc by remember(el.id) { mutableStateOf(el.description) }
        var editStatus by remember(el.id) { mutableStateOf(el.status) }
        var editNotes by remember(el.id) { mutableStateOf(el.notes) }
        var logSummary by remember(el.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { inspectedElement = null },
            title = { Text("${el.uid} — ${el.type.label}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Asset Name") }, singleLine = true)
                    OutlinedTextField(value = editRoom, onValueChange = { editRoom = it }, label = { Text("Room Location") }, singleLine = true)
                    OutlinedTextField(value = editStatus, onValueChange = { editStatus = it }, label = { Text("Operational Status") }, singleLine = true)
                    OutlinedTextField(value = editDesc, onValueChange = { editDesc = it }, label = { Text("Description / Specs") })
                    OutlinedTextField(value = editNotes, onValueChange = { editNotes = it }, label = { Text("Editable Notes") })
                    OutlinedTextField(value = logSummary, onValueChange = { logSummary = it }, label = { Text("Add Maintenance / Inspection Note") }, singleLine = true)
                    if (el.maintenanceHistory.isNotEmpty()) {
                        Text("Maintenance History (${el.maintenanceHistory.size})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                        el.maintenanceHistory.take(3).forEach { rec ->
                            Text("• ${rec.date}: ${rec.summary} (${rec.status})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = el.copy(name = editName, roomLocation = editRoom, status = editStatus, description = editDesc, notes = editNotes)
                    viewModel.updateElement(updated)
                    if (logSummary.isNotBlank()) {
                        viewModel.addMaintenanceRecord(updated, "Field Engineer", logSummary, editStatus)
                    }
                    inspectedElement = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { viewModel.deleteElement(el.id); inspectedElement = null }) { Text("Delete") }
                    TextButton(onClick = { inspectedElement = null }) { Text("Close") }
                }
            }
        )
    }
}
