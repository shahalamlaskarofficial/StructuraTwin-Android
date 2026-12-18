package com.structuratwin.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.structuratwin.app.ui.screens.DashboardScreen
import com.structuratwin.app.ui.screens.Editor2DScreen
import com.structuratwin.app.ui.screens.InventoryScreen
import com.structuratwin.app.ui.screens.ProjectsScreen
import com.structuratwin.app.ui.screens.SafetySecurityScreen
import com.structuratwin.app.ui.screens.ScannerScreen
import com.structuratwin.app.ui.screens.SettingsScreen
import com.structuratwin.app.ui.screens.Viewer3DScreen
import com.structuratwin.app.ui.theme.StructuraTwinTheme
import com.structuratwin.app.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StructuraTwinApp()
        }
    }
}

private data class NavTab(val route: String, val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StructuraTwinApp(vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var activeRoute by remember { mutableStateOf("dashboard") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    val navTabs = listOf(
        NavTab("dashboard", "Home", Icons.Default.Dashboard),
        NavTab("scan", "Scan", Icons.Default.CameraAlt),
        NavTab("editor", "2D Map", Icons.Default.Edit),
        NavTab("viewer3d", "3D", Icons.Default.ViewInAr),
        NavTab("inventory", "Assets", Icons.Default.Inventory2)
    )

    StructuraTwinTheme(darkTheme = state.darkTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (activeRoute) {
                                "dashboard" -> "StructuraTwin"
                                "scan" -> "Auto-Scanner"
                                "editor" -> "2D Floor Editor"
                                "viewer3d" -> "3D Digital Twin"
                                "inventory" -> "Smart Assets"
                                "safety" -> "Security & Fire"
                                "projects" -> "Projects & Export"
                                else -> "Settings"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        IconButton(onClick = { activeRoute = "safety" }) {
                            Icon(Icons.Default.Security, contentDescription = "Security & Safety")
                        }
                        IconButton(onClick = { activeRoute = "settings" }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    navTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = activeRoute == tab.route,
                            onClick = { activeRoute = tab.route },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (activeRoute) {
                    "dashboard" -> DashboardScreen(
                        state = state,
                        onNavigate = { activeRoute = it },
                        onSelectFloor = { vm.setActiveFloor(it) }
                    )
                    "scan" -> ScannerScreen(state = state, viewModel = vm, onOpenEditor = { activeRoute = "editor" })
                    "editor" -> Editor2DScreen(state = state, viewModel = vm, onSwitch3D = { activeRoute = "viewer3d" })
                    "viewer3d" -> Viewer3DScreen(state = state, onSwitch2D = { activeRoute = "editor" })
                    "inventory" -> InventoryScreen(state = state, viewModel = vm)
                    "safety" -> SafetySecurityScreen(state = state, viewModel = vm)
                    "projects" -> ProjectsScreen(state = state, viewModel = vm)
                    "settings" -> SettingsScreen(state = state, viewModel = vm)
                }
            }
        }
    }
}
