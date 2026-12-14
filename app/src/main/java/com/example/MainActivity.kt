package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.MotionCraftViewModel
import com.example.ui.screens.Camera2DScreen
import com.example.ui.screens.Camera3DScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.EffectsScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.GraphEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MaskEditorScreen
import com.example.ui.screens.MyLibraryScreen
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import com.example.ui.theme.MotionCraftTheme

object MotionCraftRoutes {
    const val ROUTE_HOME = "home"
    const val ROUTE_EDITOR = "editor"
    const val ROUTE_CAMERA_3D = "camera_3d"
    const val ROUTE_CAMERA_2D = "camera_2d"
    const val ROUTE_EFFECTS = "effects"
    const val ROUTE_EXPORT = "export"
    const val ROUTE_LIBRARY = "library"
    const val ROUTE_GRAPH_EDITOR = "graph_editor"
    const val ROUTE_MASK_EDITOR = "mask_editor"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MotionCraftTheme {
                MotionCraftApp()
            }
        }
    }
}

@Composable
fun MotionCraftApp(
    viewModel: MotionCraftViewModel = viewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MotionCraftRoutes.ROUTE_HOME
        ) {
            composable(MotionCraftRoutes.ROUTE_HOME) {
                HomeScreen(
                    viewModel = viewModel,
                    onOpenEditor = {
                        navController.navigate(MotionCraftRoutes.ROUTE_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onOpenLibrary = {
                        navController.navigate(MotionCraftRoutes.ROUTE_LIBRARY) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(MotionCraftRoutes.ROUTE_EDITOR) {
                EditorScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenExport = {
                        navController.navigate(MotionCraftRoutes.ROUTE_EXPORT) {
                            launchSingleTop = true
                        }
                    },
                    onOpenCamera3D = {
                        navController.navigate(MotionCraftRoutes.ROUTE_CAMERA_3D) {
                            launchSingleTop = true
                        }
                    },
                    onOpenCamera2D = {
                        navController.navigate(MotionCraftRoutes.ROUTE_CAMERA_2D) {
                            launchSingleTop = true
                        }
                    },
                    onOpenEffects = {
                        navController.navigate(MotionCraftRoutes.ROUTE_EFFECTS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenLibrary = {
                        navController.navigate(MotionCraftRoutes.ROUTE_LIBRARY) {
                            launchSingleTop = true
                        }
                    },
                    onOpenGraph = {
                        navController.navigate(MotionCraftRoutes.ROUTE_GRAPH_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onOpenMask = {
                        navController.navigate(MotionCraftRoutes.ROUTE_MASK_EDITOR) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(MotionCraftRoutes.ROUTE_CAMERA_3D) {
                Camera3DScreen(
                    viewModel = viewModel,
                    onDone = { navController.popBackStack() },
                    onOpenGraph = {
                        navController.navigate(MotionCraftRoutes.ROUTE_GRAPH_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onSwitchTo2D = {
                        navController.popBackStack()
                    }
                )
            }
            composable(MotionCraftRoutes.ROUTE_CAMERA_2D) {
                Camera2DScreen(
                    viewModel = viewModel,
                    onDone = { navController.popBackStack() },
                    onOpenGraph = {
                        navController.navigate(MotionCraftRoutes.ROUTE_GRAPH_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onSwitchTo3D = {
                        navController.popBackStack()
                    }
                )
            }
            composable(MotionCraftRoutes.ROUTE_EFFECTS) {
                EffectsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onEffectApplied = { navController.popBackStack() }
                )
            }
            composable(MotionCraftRoutes.ROUTE_EXPORT) {
                ExportScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(MotionCraftRoutes.ROUTE_LIBRARY) {
                MyLibraryScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(MotionCraftRoutes.ROUTE_GRAPH_EDITOR) {
                GraphEditorScreen(
                    viewModel = viewModel,
                    onDone = { navController.popBackStack() }
                )
            }
            composable(MotionCraftRoutes.ROUTE_MASK_EDITOR) {
                MaskEditorScreen(
                    viewModel = viewModel,
                    onDone = { navController.popBackStack() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = McSurfaceElevated,
                contentColor = McWhite,
                actionColor = McPurpleVibrant
            )
        }
    }
}
