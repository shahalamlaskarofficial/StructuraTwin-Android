package com.structuratwin.app.ui.screens

import android.opengl.GLSurfaceView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.structuratwin.app.ui.viewmodel.AppUiState
import com.structuratwin.app.viewer3d.Building3DRenderer
import com.structuratwin.app.viewer3d.CameraViewMode3D

@Composable
fun Viewer3DScreen(
    state: AppUiState,
    onSwitch2D: () -> Unit
) {
    val project = state.activeProject ?: return
    val renderer = remember { Building3DRenderer() }
    var visibleFloorIds by remember(project.id) { mutableStateOf(project.floors.map { it.id }.toSet()) }
    var explodeGap by remember { mutableFloatStateOf(0f) }
    var showCones by remember { mutableStateOf(true) }
    var camMode by remember { mutableStateOf(CameraViewMode3D.ORBIT_ISO) }

    LaunchedEffect(project, visibleFloorIds, explodeGap, showCones) {
        renderer.project = project
        renderer.visibleFloorIds = visibleFloorIds
        renderer.explodeSpacing = explodeGap
        renderer.showCameraCones = showCones
        renderer.invalidateScene()
    }

    Column(Modifier.fillMaxSize()) {
        // 3D Floor Visibility & Camera Mode Bar
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(onClick = onSwitch2D) { Text("← 2D Editor") }
                    FilterChip(
                        selected = camMode == CameraViewMode3D.ORBIT_ISO,
                        onClick = { camMode = CameraViewMode3D.ORBIT_ISO; renderer.applyPreset(camMode) },
                        label = { Text("Isometric") }
                    )
                    FilterChip(
                        selected = camMode == CameraViewMode3D.TOP_DOWN,
                        onClick = { camMode = CameraViewMode3D.TOP_DOWN; renderer.applyPreset(camMode) },
                        label = { Text("Top-Down") }
                    )
                    FilterChip(
                        selected = camMode == CameraViewMode3D.FIRST_PERSON,
                        onClick = { camMode = CameraViewMode3D.FIRST_PERSON; renderer.applyPreset(camMode) },
                        label = { Text("First-Person") }
                    )
                    FilterChip(
                        selected = showCones,
                        onClick = { showCones = !showCones },
                        label = { Text("CCTV Cones") }
                    )
                }

                // Floor Hide/Show Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    project.floors.forEach { fl ->
                        val shown = fl.id in visibleFloorIds
                        FilterChip(
                            selected = shown,
                            onClick = {
                                visibleFloorIds = if (shown && visibleFloorIds.size > 1) visibleFloorIds - fl.id else visibleFloorIds + fl.id
                            },
                            label = { Text("L${fl.levelIndex} ${if (shown) "●" else "○"}") }
                        )
                    }
                }
            }
        }

        // OpenGL ES 3D Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(camMode) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        renderer.yawDeg -= drag.x * 0.35f
                        renderer.pitchDeg = (renderer.pitchDeg + drag.y * 0.25f).coerceIn(-80f, 86f)
                    }
                }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    }
                }
            )
        }

        // Explode Floors & Zoom Controls
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, tonalElevation = 3.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Explode %.1fm".format(explodeGap), style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = explodeGap,
                    onValueChange = { explodeGap = it },
                    valueRange = 0f..6f,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = { renderer.distance = (renderer.distance * 0.85f).coerceAtLeast(10f) }) { Text("+") }
                FilledTonalButton(onClick = { renderer.distance = (renderer.distance * 1.15f).coerceAtMost(90f) }) { Text("−") }
            }
        }
    }
}
