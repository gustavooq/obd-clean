package com.obdclean.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdclean.app.domain.model.ActiveAlert
import com.obdclean.app.domain.model.AlertSeverity
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.ui.components.OemStatusBadge
import com.obdclean.app.ui.dashboard.DashboardScreen
import com.obdclean.app.ui.diagnostics.DiagnosticsScreen
import com.obdclean.app.ui.settings.SettingsScreen
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.ui.trip.TripScreen
import com.obdclean.app.viewmodel.ObdUiState
import com.obdclean.app.viewmodel.ObdViewModel
import java.util.Locale

enum class MainDestination(val label: String, val icon: ImageVector) {
    DASHBOARD("Painel", Icons.Rounded.Speed),
    TRIP("Viagem", Icons.Rounded.Route),
    DIAGNOSTICS("Diagnóstico", Icons.Rounded.Build),
    SETTINGS("Ajustes", Icons.Rounded.Settings)
}

@Composable
fun ObdCleanApp(
    uiState: ObdUiState,
    viewModel: ObdViewModel,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val oem = LocalOemTheme.current
    var currentDest by rememberSaveable { mutableStateOf(MainDestination.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(oem.palette.background)
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 600.dp

        Scaffold(
            containerColor = oem.palette.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isLandscape) {
                    NavigationBar(
                        containerColor = oem.palette.surface,
                        tonalElevation = 0.dp
                    ) {
                        MainDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        fontFamily = oem.uiFont,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = oem.accent,
                                    selectedTextColor = oem.accent,
                                    unselectedIconColor = oem.palette.textSecondary,
                                    unselectedTextColor = oem.palette.textSecondary,
                                    indicatorColor = oem.accentSoft
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isLandscape) {
                    NavigationRail(
                        containerColor = oem.palette.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .border(width = 1.dp, color = oem.palette.border)
                            .width(88.dp)
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "OBD Clean",
                            tint = oem.accent,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        MainDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        fontFamily = oem.uiFont,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = oem.accent,
                                    selectedTextColor = oem.accent,
                                    unselectedIconColor = oem.palette.textSecondary,
                                    unselectedTextColor = oem.palette.textSecondary,
                                    indicatorColor = oem.accentSoft
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    TopTelemetryBar(
                        uiState = uiState,
                        isLandscape = isLandscape,
                        onToggleConnection = {
                            if (uiState.connectionState is ConnectionState.Disconnected ||
                                uiState.connectionState is ConnectionState.Error
                            ) {
                                viewModel.reconnectLastOrSimulator()
                            } else {
                                viewModel.disconnect()
                            }
                        },
                        onOpenSettings = { currentDest = MainDestination.SETTINGS }
                    )

                    val visibleAlert = uiState.activeAlerts.firstOrNull { !it.isSilenced }
                    AnimatedVisibility(visible = visibleAlert != null) {
                        if (visibleAlert != null) {
                            InAppAlertStrip(
                                alert = visibleAlert,
                                onSilence = { viewModel.silenceAlert(visibleAlert.type) },
                                onOpenDiagnostics = { currentDest = MainDestination.DIAGNOSTICS }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (currentDest) {
                            MainDestination.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                isLandscape = isLandscape,
                                onSelectPreset = viewModel::setLayoutPreset,
                                onUpdateSlot = viewModel::updateSlotPid,
                                onResetSlots = viewModel::resetLayoutSlots,
                                onEnableSimulator = { viewModel.setSimulatorEnabled(true) },
                                onOpenSettings = { currentDest = MainDestination.SETTINGS }
                            )
                            MainDestination.TRIP -> TripScreen(
                                uiState = uiState,
                                isLandscape = isLandscape,
                                onSelectFuel = viewModel::setFuelTypeQuick,
                                onResetTrip = viewModel::resetTrip,
                                onOpenSettings = { currentDest = MainDestination.SETTINGS }
                            )
                            MainDestination.DIAGNOSTICS -> DiagnosticsScreen(
                                uiState = uiState,
                                isLandscape = isLandscape,
                                onScan = viewModel::scanDtcs,
                                onClear = viewModel::clearDtcs,
                                onCopyReport = viewModel::copyDtcReportToClipboard,
                                onShareReport = viewModel::shareDtcReport
                            )
                            MainDestination.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                isLandscape = isLandscape,
                                viewModel = viewModel,
                                onRequestBluetoothPermission = onRequestBluetoothPermission,
                                onRequestNotificationPermission = onRequestNotificationPermission
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopTelemetryBar(
    uiState: ObdUiState,
    isLandscape: Boolean,
    onToggleConnection: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val oem = LocalOemTheme.current
    val (statusText, dotColor) = when (val s = uiState.connectionState) {
        is ConnectionState.Disconnected -> "Desconectado" to oem.palette.textTertiary
        is ConnectionState.Connecting -> "Conectando ${s.deviceName}..." to oem.palette.warning
        is ConnectionState.InitializingElm -> "Inicializando ELM327..." to oem.palette.warning
        is ConnectionState.DiscoveringPids -> "Lendo PIDs do carro..." to oem.palette.warning
        is ConnectionState.Streaming -> {
            val hzText = if (s.pollHz > 0.4) {
                " • ${String.format(Locale.US, "%.1f Hz", s.pollHz).replace('.', ',')}"
            } else {
                ""
            }
            val label = if (s.isSimulator) "Simulador$hzText" else "${s.deviceName}$hzText"
            label to oem.palette.ok
        }
        is ConnectionState.WaitingIgnition -> {
            val v = s.voltageVolts?.let { " • ${String.format(Locale.US, "%.1fV", it).replace('.', ',')}" } ?: ""
            "Aguardando ignição$v" to oem.palette.warning
        }
        is ConnectionState.Reconnecting -> "Reconectando (#${s.attempt})..." to oem.palette.warning
        is ConnectionState.Error -> "Erro de conexão" to oem.palette.critical
    }

    val isConnectedOrBusy = uiState.connectionState !is ConnectionState.Disconnected &&
        uiState.connectionState !is ConnectionState.Error

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isLandscape) 16.dp else 14.dp,
                vertical = if (isLandscape) 8.dp else 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiState.settings.vehicleProfile.name,
                color = oem.palette.textPrimary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (isLandscape) 16.sp else 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (uiState.connectionState is ConnectionState.Error) {
                Text(
                    text = uiState.connectionState.message,
                    color = oem.palette.critical,
                    fontFamily = oem.uiFont,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "${String.format(Locale.US, "%.1f", uiState.settings.vehicleProfile.displacementLiters)}L • ${uiState.settings.vehicleProfile.fuelType.shortLabel}",
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OemStatusBadge(
                text = statusText,
                dotColor = dotColor,
                onClick = onOpenSettings
            )

            val btnShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .clip(btnShape)
                    .background(if (isConnectedOrBusy) oem.palette.surfaceElevated else oem.accent)
                    .border(
                        1.dp,
                        if (isConnectedOrBusy) oem.palette.border else oem.accent,
                        btnShape
                    )
                    .clickable(onClick = onToggleConnection)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isConnectedOrBusy) "Parar" else "Conectar",
                    color = if (isConnectedOrBusy) oem.palette.textPrimary else Color.White,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun InAppAlertStrip(
    alert: ActiveAlert,
    onSilence: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val oem = LocalOemTheme.current
    val accent = if (alert.severity == AlertSeverity.CRITICAL) oem.palette.critical else oem.palette.warning
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(shape)
            .background(accent.copy(alpha = if (oem.isDark) 0.22f else 0.14f))
            .border(1.5.dp, accent, shape)
            .clickable {
                if (alert.type == com.obdclean.app.domain.model.AlertType.MIL_ACTIVE) {
                    onOpenDiagnostics()
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = alert.title,
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = alert.metricBadge,
                    color = Color.White,
                    fontFamily = oem.numericFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                )
            }
            Text(
                text = alert.message,
                color = oem.palette.textSecondary,
                fontFamily = oem.uiFont,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(oem.palette.surface)
                .border(1.dp, oem.palette.border, RoundedCornerShape(12.dp))
                .clickable(onClick = onSilence)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsOff,
                    contentDescription = "Silenciar",
                    tint = oem.palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Silenciar",
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp
                )
            }
        }
    }
}
