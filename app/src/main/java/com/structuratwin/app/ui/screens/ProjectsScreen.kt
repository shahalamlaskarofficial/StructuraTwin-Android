package com.structuratwin.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(state: AppUiState, viewModel: MainViewModel) {
    val context = LocalContext.current
    var showNewDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newAddress by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                viewModel.importProjectJson(raw)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Building Project Manager", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Offline Room database with automatic local JSON backups.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showNewDialog = true }, modifier = Modifier.weight(1f)) { Text("+ New Building") }
                FilledTonalButton(onClick = { viewModel.loadSampleHQProject() }, modifier = Modifier.weight(1f)) { Text("Load HQ Sample") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importLauncher.launch("application/json") }, modifier = Modifier.weight(1f)) { Text("Import JSON") }
                OutlinedButton(onClick = { viewModel.exportAndShare("json") }, modifier = Modifier.weight(1f)) { Text("Backup JSON") }
            }
        }

        item {
            Text("Export Active Project", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { viewModel.exportAndShare("pdf") }, modifier = Modifier.weight(1f)) { Text("PDF Plan") }
                FilledTonalButton(onClick = { viewModel.exportAndShare("png") }, modifier = Modifier.weight(1f)) { Text("PNG Image") }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { viewModel.exportAndShare("obj") }, modifier = Modifier.weight(1f)) { Text("3D .OBJ Model") }
                FilledTonalButton(onClick = { viewModel.exportAndShare("csv") }, modifier = Modifier.weight(1f)) { Text("Inventory CSV") }
            }
        }

        item {
            Text("Saved Projects (${state.projects.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        items(state.projects) { proj ->
            val isActive = proj.id == state.activeProject?.id
            val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(proj.updatedAtMs))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(proj.name, fontWeight = FontWeight.Bold)
                    Text(
                        "${proj.floors.size} floor(s) • ${proj.floors.sumOf { it.elements.size }} assets • Updated $dateStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.openProject(proj) }, enabled = !isActive) {
                            Text(if (isActive) "Active" else "Open")
                        }
                        if (state.projects.size > 1) {
                            OutlinedButton(onClick = { viewModel.deleteProject(proj.id) }) { Text("Delete") }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("Create Building Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Building Name") }, singleLine = true)
                    OutlinedTextField(value = newAddress, onValueChange = { newAddress = it }, label = { Text("Address / Site") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createNewProject(newName, newAddress)
                    newName = ""; newAddress = ""; showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("Cancel") } }
        )
    }
}
