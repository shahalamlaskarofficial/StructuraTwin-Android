package com.structuratwin.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.structuratwin.app.scanner.ArScanController
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.MainViewModel

@Composable
fun SettingsScreen(state: AppUiState, viewModel: MainViewModel) {
    val context = LocalContext.current
    val caps = remember { ArScanController(context).probeHardware() }
    var camGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camGranted = it }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Permissions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance & Storage", fontWeight = FontWeight.SemiBold)
                SettingToggleRow("Dark Glassmorphic Theme", state.darkTheme) { viewModel.toggleDarkTheme() }
                SettingToggleRow("Automatic Local JSON Backups", state.autoBackupEnabled) { viewModel.toggleAutoBackup() }
                SettingToggleRow("2D Metric Grid Snapping (0.25m)", state.snapGrid) { viewModel.toggleSnapGrid() }
                SettingToggleRow("Wall Endpoint Node Snapping", state.snapNode) { viewModel.toggleSnapNode() }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Runtime Permissions", fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Camera (AR Scanning & Asset Photos)")
                        Text(if (camGranted) "Granted" else "Not granted — requested only when needed", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!camGranted) {
                        Button(onClick = { camLauncher.launch(Manifest.permission.CAMERA) }) { Text("Grant") }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Device Scanning Hardware Report", fontWeight = FontWeight.SemiBold)
                Text("Recommended Mode: ${caps.recommendedMode}", style = MaterialTheme.typography.bodySmall)
                Text("ARCore Supported: ${caps.arCoreSupported}  |  Installed: ${caps.arCoreInstalled}", style = MaterialTheme.typography.bodySmall)
                Text("ARCore Depth API: ${caps.depthApiSupported}", style = MaterialTheme.typography.bodySmall)
                Text("Gyroscope: ${caps.hasGyroscope}  |  Accelerometer: ${caps.hasAccelerometer}  |  Rotation Vector: ${caps.hasRotationVector}", style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
