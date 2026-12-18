package com.structuratwin.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.structuratwin.app.data.model.ScanCheckpoint
import com.structuratwin.app.scanner.ArScanController
import com.structuratwin.app.scanner.FallbackSensorScanner
import com.structuratwin.app.scanner.LiveScanSnapshot
import com.structuratwin.app.ui.theme.AmberWarn
import com.structuratwin.app.ui.theme.CyanAccent
import com.structuratwin.app.ui.theme.EmeraldOk
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import java.util.UUID

@Composable
fun ScannerScreen(state: AppUiState, viewModel: MainViewModel, onOpenEditor: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    val arController = remember { ArScanController(context) }
    val fallbackScanner = remember { FallbackSensorScanner(context) }
    val capabilities = remember { arController.probeHardware() }
    val fallbackTelemetry by fallbackScanner.telemetry.collectAsState()

    var useArCoreMode by remember { mutableStateOf(capabilities.arCoreInstalled) }
    var isScanning by remember { mutableStateOf(false) }
    var arSnapshot by remember { mutableStateOf(LiveScanSnapshot()) }
    var roomName by remember { mutableStateOf("Scanned Room 1") }

    DisposableEffect(Unit) {
        onDispose {
            arController.stopArSession()
            fallbackScanner.stop()
        }
    }

    LaunchedEffect(isScanning, useArCoreMode) {
        if (isScanning && useArCoreMode) {
            val res = arController.startArSession()
            if (res.isFailure) {
                viewModel.showBanner("ARCore unavailable: switching to Fallback Sensor Mode")
                useArCoreMode = false
                fallbackScanner.start()
            } else {
                while (isScanning && useArCoreMode) {
                    arSnapshot = arController.pollFrameMetrics()
                    delay(250L)
                }
            }
        } else if (isScanning && !useArCoreMode) {
            arController.stopArSession()
            fallbackScanner.start()
        } else {
            arController.stopArSession()
            fallbackScanner.stop()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Building Auto-Scanner", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // Hardware Diagnostics Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(capabilities.recommendedMode, fontWeight = FontWeight.Bold, color = CyanAccent)
                Text(capabilities.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    "ARCore: ${if (capabilities.arCoreInstalled) "Installed" else if (capabilities.arCoreSupported) "Supported" else "Unsupported"}  •  Depth API: ${if (capabilities.depthApiSupported) "Yes" else "No"}  •  IMU: ${if (capabilities.hasRotationVector) "OK" else "Limited"}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // CameraX Live Viewfinder (when permission granted)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF060A12)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPermission && !useArCoreMode) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    }
                )
            } else if (!hasCameraPermission) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Text("Camera permission is requested only when scanning.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera Permission")
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Text(
                        if (isScanning) arSnapshot.statusMessage else "ARCore Session Ready — Tap Start Scan",
                        color = CyanAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Walls: ${arSnapshot.verticalWallPlanes}  •  Floors: ${arSnapshot.horizontalFloorPlanes}  •  Ceilings: ${arSnapshot.horizontalCeilingPlanes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }

            // Accuracy Pill Overlay
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val accText = if (useArCoreMode) "AR ±%.2fm".format(arSnapshot.accuracyMeters) else "IMU Est ±0.35m"
                Text(accText, style = MaterialTheme.typography.labelSmall, color = if (useArCoreMode) EmeraldOk else AmberWarn)
            }
        }

        // Mode Switch & Start/Stop
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (!hasCameraPermission) {
                        permLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        isScanning = !isScanning
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isScanning) "Stop Scan" else "Start Live Scan")
            }
            OutlinedButton(
                onClick = {
                    useArCoreMode = !useArCoreMode
                    if (!capabilities.arCoreInstalled && useArCoreMode) {
                        useArCoreMode = false
                        viewModel.showBanner("ARCore not installed on this device; staying in Fallback Sensor Mode")
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (useArCoreMode) "Switch to IMU" else "Try ARCore")
            }
        }

        // Live Telemetry & Corner Capture (Fallback Sensor Mode)
        if (!useArCoreMode) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fallback Motion & Heading Telemetry (Sensor Estimated)", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Heading: %.0f°  •  Steps: %d  •  Pos: (%.1fm, %.1fm)  •  Corners: %d".format(
                            fallbackTelemetry.headingDeg,
                            fallbackTelemetry.stepCount,
                            fallbackTelemetry.currentX,
                            fallbackTelemetry.currentY,
                            fallbackTelemetry.capturedCorners.size
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { fallbackScanner.markCornerWaypoint() }, enabled = isScanning, modifier = Modifier.weight(1f)) {
                            Text("Mark Corner (${fallbackTelemetry.capturedCorners.size})")
                        }
                        OutlinedButton(onClick = { fallbackScanner.clearWaypoints() }, modifier = Modifier.weight(1f)) {
                            Text("Reset Walk")
                        }
                    }
                }
            }
        }

        // Commit Scanned Room to Active Floor
        OutlinedTextField(
            value = roomName,
            onValueChange = { roomName = it },
            label = { Text("Room Label for Captured Geometry") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Button(
            onClick = {
                val floor = state.activeFloor ?: return@Button
                val elements = if (useArCoreMode) {
                    arController.buildDetectedRoomElements(floor.id, roomName, 2f, 2f, arSnapshot)
                } else {
                    fallbackScanner.buildEstimatedRoomFromWaypoints(floor.id, roomName, floor.ceilingHeightMeters, 2f, 2f)
                }
                if (elements.isEmpty()) {
                    viewModel.showBanner(
                        if (useArCoreMode) "No verified AR planes detected yet. Walk slowly across walls & floor first."
                        else "Walk and mark at least 3 room corners first (no fake scan geometry is generated)."
                    )
                } else {
                    val cp = ScanCheckpoint(
                        id = "cp_" + UUID.randomUUID().toString().take(6),
                        floorId = floor.id,
                        timestampMs = System.currentTimeMillis(),
                        modeLabel = if (useArCoreMode) "ARCore" else "IMU Fallback",
                        detectedPlanes = arSnapshot.verticalWallPlanes + arSnapshot.horizontalFloorPlanes,
                        estimatedAreaSqM = elements.first().width * elements.first().depth,
                        accuracyMeters = if (useArCoreMode) arSnapshot.accuracyMeters else 0.35f,
                        notes = "Captured $roomName"
                    )
                    viewModel.addElementsToActiveFloor(elements, cp)
                    viewModel.showBanner("Saved $roomName to ${floor.name}")
                    onOpenEditor()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Commit Verified Scan to Active Floor")
        }

        // Saved Scan Checkpoints
        val checkpoints = state.activeProject?.scanCheckpoints.orEmpty()
        if (checkpoints.isNotEmpty()) {
            Text("Saved Scan Checkpoints (${checkpoints.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            checkpoints.takeLast(5).reversed().forEach { cp ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${cp.modeLabel} • ${cp.notes}", fontWeight = FontWeight.Medium)
                        Text("Area %.1f m² • Accuracy ±%.2fm".format(cp.estimatedAreaSqM, cp.accuracyMeters), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(80.dp))
    }
}
