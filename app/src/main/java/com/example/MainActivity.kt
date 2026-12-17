package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.audio.MainViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ReceiverScreen
import com.example.ui.screens.TransmitterScreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PhaseCheckerTheme

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_TRANSMITTER = "transmitter"
private const val ROUTE_RECEIVER = "receiver"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PhaseCheckerTheme {
                PhaseCheckerApp()
            }
        }
    }
}

@Composable
fun PhaseCheckerApp(
    viewModel: MainViewModel = viewModel()
) {
    val navController = rememberNavController()
    val txState by viewModel.transmitterState.collectAsStateWithLifecycle()
    val rxState by viewModel.receiverState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_DASHBOARD,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(ROUTE_DASHBOARD) {
                DashboardScreen(
                    isTransmitterRunning = txState.isRunning,
                    isReceiverListening = rxState.isListening,
                    onOpenTransmitter = {
                        navController.navigate(ROUTE_TRANSMITTER) {
                            launchSingleTop = true
                        }
                    },
                    onOpenReceiver = {
                        navController.navigate(ROUTE_RECEIVER) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(ROUTE_TRANSMITTER) {
                TransmitterScreen(
                    state = txState,
                    onBack = { navController.popBackStack() },
                    onSelectPolarity = viewModel::setTransmitterPolarity,
                    onVolumeChange = viewModel::setTransmitterVolume,
                    onToggleOutputPreference = viewModel::setTransmitterOutputPreference,
                    onRefreshMediaVolume = viewModel::refreshDeviceMediaVolume,
                    onBoostMediaVolume = viewModel::boostDeviceMediaVolume,
                    onTestSound = viewModel::playTestSound,
                    onStart = viewModel::startTransmitter,
                    onStop = viewModel::stopTransmitter
                )
            }

            composable(ROUTE_RECEIVER) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    onDispose { viewModel.stopReceiver() }
                }
                ReceiverScreen(
                    state = rxState,
                    onBack = {
                        viewModel.stopReceiver()
                        navController.popBackStack()
                    },
                    onRefreshPermission = viewModel::refreshMicPermission,
                    onSelectFilter = viewModel::setReceiverTargetFilter,
                    onCalibrate = viewModel::calibrateReceiver,
                    onStartListening = viewModel::startReceiver,
                    onStopListening = viewModel::stopReceiver
                )
            }
        }
    }
}
