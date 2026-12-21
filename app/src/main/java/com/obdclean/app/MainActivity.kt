package com.obdclean.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.ui.ObdCleanApp
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.ui.theme.ObdCleanTheme
import com.obdclean.app.viewmodel.ObdViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ObdViewModel by viewModels()

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshEnvironment()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshEnvironment()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            ObdCleanTheme(
                colorMode = uiState.settings.themeColorMode,
                accentColorLong = uiState.settings.accentColorLong
            ) {
                val oem = LocalOemTheme.current

                // Match status/navigation bars to OEM Clean palette
                LaunchedEffect(oem.isDark, oem.palette.background) {
                    val bgArgb = oem.palette.background.toArgb()
                    @Suppress("DEPRECATION")
                    window.statusBarColor = bgArgb
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = bgArgb
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !oem.isDark
                        isAppearanceLightNavigationBars = !oem.isDark
                    }
                }

                // Keep screen awake while actively streaming telemetry
                val isStreaming = uiState.connectionState is ConnectionState.Streaming
                LaunchedEffect(isStreaming) {
                    if (isStreaming) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                ObdCleanApp(
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestBluetoothPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            viewModel.refreshEnvironment()
                        }
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.refreshEnvironment()
                        }
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as? ObdCleanApplication)?.coordinator?.onAppForegroundChanged(true)
        viewModel.refreshEnvironment()
    }

    override fun onStop() {
        super.onStop()
        (application as? ObdCleanApplication)?.coordinator?.onAppForegroundChanged(false)
    }
}
