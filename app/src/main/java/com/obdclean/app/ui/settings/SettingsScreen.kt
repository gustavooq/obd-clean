package com.obdclean.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdclean.app.domain.model.FuelType
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.ui.components.OemCard
import com.obdclean.app.ui.components.OemSectionTitle
import com.obdclean.app.ui.components.OemSegmentedRow
import com.obdclean.app.ui.components.OemStatusBadge
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.ui.theme.OemPalettes
import com.obdclean.app.ui.theme.ThemeColorMode
import com.obdclean.app.viewmodel.ObdUiState
import com.obdclean.app.viewmodel.ObdViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: ObdUiState,
    isLandscape: Boolean,
    viewModel: ObdViewModel,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val oem = LocalOemTheme.current
    val settings = uiState.settings
    val profile = settings.vehicleProfile
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = if (isLandscape) 16.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Adaptador ELM327 & Bluetooth Classic (SPP)
        OemCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OemSectionTitle(
                    title = "Adaptador OBD-II (Bluetooth SPP)",
                    subtitle = "Lista dispositivos já pareados sem exigir permissão de GPS.",
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = viewModel::refreshEnvironment,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar", modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = viewModel::openBluetoothSettings,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.SettingsBluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Parear", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!uiState.permissions.hasBluetoothConnect) {
                PermissionPromptRow(
                    title = "Permissão Bluetooth necessária",
                    description = "Conceda BLUETOOTH_CONNECT para listar e conectar ao seu adaptador ELM327.",
                    buttonLabel = "Permitir Bluetooth",
                    onClick = onRequestBluetoothPermission
                )
            } else if (uiState.pairedDevices.isEmpty()) {
                Text(
                    text = "Nenhum dispositivo Bluetooth pareado encontrado. Toque em 'Parear' para parear seu adaptador ELM327 nas configurações do Android (PIN geralmente 1234 ou 0000).",
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontSize = 12.5.sp
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.pairedDevices.forEach { device ->
                        val isSaved = device.address == settings.lastDeviceAddress
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(if (isSaved) oem.accentSoft else oem.palette.surfaceElevated)
                                .border(1.dp, if (isSaved) oem.accent else oem.palette.border, shape)
                                .clickable { viewModel.connectBluetooth(device) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = if (device.isLikelyObd || isSaved) oem.accent else oem.palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = device.name,
                                            color = oem.palette.textPrimary,
                                            fontFamily = oem.uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (device.isLikelyObd) {
                                            Text(
                                                text = "OBD",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(oem.accent)
                                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = device.address,
                                        color = oem.palette.textTertiary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Text(
                                text = if (isSaved) "Conectar" else "Selecionar",
                                color = oem.accent,
                                fontFamily = oem.uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = oem.palette.border)
            Spacer(modifier = Modifier.height(8.dp))

            SettingsToggleRow(
                title = "Reconexão automática ao abrir",
                subtitle = "Conecta automaticamente ao último adaptador salvo quando o app abrir.",
                checked = settings.autoReconnectOnStart,
                onCheckedChange = viewModel::setAutoReconnect
            )

            SettingsToggleRow(
                title = "Modo Compatibilidade Clones (v2.1)",
                subtitle = "Desativa modo rápido CAN (+1) e ATAT1 para adaptadores baratos instáveis.",
                checked = settings.cloneCompatMode,
                onCheckedChange = viewModel::setCloneCompatMode
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(oem.palette.surfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Diagnóstico ELM327 • ${uiState.deviceInfo.elmVersion}",
                        color = oem.palette.textPrimary,
                        fontFamily = oem.uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp
                    )
                    val infoLine = buildString {
                        append(uiState.deviceInfo.protocolName)
                        if (uiState.deviceInfo.fastCanSuffixEnabled) append(" • Rápido +1")
                        if (uiState.deviceInfo.usesAtrvFallback) append(" • Bateria via ATRV")
                        append(" • ${uiState.elmLogs.size} eventos")
                    }
                    Text(
                        text = infoLine,
                        color = oem.palette.textSecondary,
                        fontSize = 11.5.sp
                    )
                }
                OutlinedButton(
                    onClick = viewModel::copyElmLogToClipboard,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Copiar Log ELM", fontSize = 12.sp)
                }
            }
        }

        // 2. Modo Simulador (Sem Carro)
        OemCard(contentPadding = PaddingValues(16.dp)) {
            OemSectionTitle(
                title = "Modo Simulador (Sem Carro)",
                subtitle = "Roda direto no app sem exigir permissão Bluetooth para testar painel, consumo, alertas e DTCs."
            )
            Spacer(modifier = Modifier.height(10.dp))

            SettingsToggleRow(
                title = "Ativar Simulador OBD-II",
                subtitle = "Substitui o adaptador físico por uma ECU virtual realista.",
                checked = settings.simulatorEnabled,
                onCheckedChange = viewModel::setSimulatorEnabled
            )

            Spacer(modifier = Modifier.height(8.dp))

            val scenarioRows = SimulatorScenario.entries.chunked(if (isLandscape) 3 else 2)
            scenarioRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { scenario ->
                        val selected = settings.simulatorScenario == scenario
                        val shape = RoundedCornerShape(14.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (selected) oem.accentSoft else oem.palette.surfaceElevated)
                                .border(1.dp, if (selected) oem.accent else oem.palette.border, shape)
                                .clickable { viewModel.setSimulatorScenario(scenario) }
                                .padding(10.dp)
                        ) {
                            Text(
                                text = scenario.label,
                                color = if (selected) oem.accent else oem.palette.textPrimary,
                                fontFamily = oem.uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = scenario.description,
                                color = oem.palette.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = viewModel::testFloatingBanner,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = oem.accent),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Testar Banner Flutuante", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 3. Alertas, Segundo Plano & Permissões
        OemCard(contentPadding = PaddingValues(16.dp)) {
            OemSectionTitle(
                title = "Alertas Inteligentes & Segundo Plano",
                subtitle = "Continua monitorando sobre Waze/Maps com auto-encerramento (3 min sem BT ou 15 min ignição OFF)."
            )
            Spacer(modifier = Modifier.height(10.dp))

            SettingsToggleRow(
                title = "Monitorar em segundo plano (Bluetooth real)",
                subtitle = "Mantém o Foreground Service ativo enquanto você navega em outros apps.",
                checked = settings.backgroundMonitoringEnabled,
                onCheckedChange = viewModel::setBackgroundMonitoring
            )

            SettingsToggleRow(
                title = "Alerta sonoro em eventos críticos",
                subtitle = "Toca bipe curto abaixando brevemente a música em superaquecimento ou falha de alternador.",
                checked = settings.criticalAlertAudioEnabled,
                onCheckedChange = viewModel::setCriticalAlertAudio
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = oem.palette.border)
            Spacer(modifier = Modifier.height(10.dp))

            // Permission cards
            PermissionStatusItem(
                label = "Banner Flutuante (SYSTEM_ALERT_WINDOW)",
                granted = uiState.permissions.canDrawOverlays,
                hint = if (uiState.permissions.canDrawOverlays) {
                    "Ativo — exibe alertas OEM Clean por cima do Waze/Maps."
                } else {
                    "Sem permissão: o app usará notificação heads-up automaticamente."
                },
                actionLabel = if (uiState.permissions.canDrawOverlays) "Abrir" else "Conceder",
                onAction = viewModel::openOverlaySettings
            )

            if (!uiState.permissions.canDrawOverlays && uiState.permissions.isAndroid13OrHigher) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(oem.palette.warning.copy(alpha = 0.14f))
                        .border(1.dp, oem.palette.warning.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Android 13+ (APK instalado direto): se 'Sobrepor a outros apps' aparecer bloqueado, toque em Info do App → menu ⋮ → 'Permitir configurações restritas'.",
                        color = oem.palette.textPrimary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = viewModel::openAppDetailsSettings,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Info do App", fontSize = 11.5.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            PermissionStatusItem(
                label = "Notificações (Fallback & Serviço)",
                granted = uiState.permissions.hasPostNotifications,
                hint = "Necessária para notificação persistente e fallback de alertas.",
                actionLabel = if (uiState.permissions.hasPostNotifications) "OK" else "Permitir",
                onAction = onRequestNotificationPermission
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = oem.palette.border)
            Spacer(modifier = Modifier.height(10.dp))

            // Alert thresholds
            IntStepperRow(
                label = "Aviso de Temperatura Alta",
                valueText = "${profile.coolantWarningC} °C",
                onDecrement = {
                    viewModel.updateVehicleProfile(profile.copy(coolantWarningC = (profile.coolantWarningC - 1).coerceAtLeast(92)))
                },
                onIncrement = {
                    val next = (profile.coolantWarningC + 1).coerceAtMost(profile.coolantCriticalC - 3)
                    viewModel.updateVehicleProfile(profile.copy(coolantWarningC = next))
                }
            )
            IntStepperRow(
                label = "Alerta Crítico de Superaquecimento",
                valueText = "${profile.coolantCriticalC} °C",
                onDecrement = {
                    val next = (profile.coolantCriticalC - 1).coerceAtLeast(profile.coolantWarningC + 3)
                    viewModel.updateVehicleProfile(profile.copy(coolantCriticalC = next))
                },
                onIncrement = {
                    viewModel.updateVehicleProfile(profile.copy(coolantCriticalC = (profile.coolantCriticalC + 1).coerceAtMost(125)))
                }
            )
            IntStepperRow(
                label = "Limite de RPM com Motor Frio (< 60 °C)",
                valueText = "${profile.coldEngineRpmLimit} rpm",
                onDecrement = {
                    viewModel.updateVehicleProfile(profile.copy(coldEngineRpmLimit = (profile.coldEngineRpmLimit - 250).coerceAtLeast(2250)))
                },
                onIncrement = {
                    viewModel.updateVehicleProfile(profile.copy(coldEngineRpmLimit = (profile.coldEngineRpmLimit + 250).coerceAtMost(5000)))
                }
            )
        }

        // 4. Perfil do Veículo (Brasil Flex)
        OemCard(contentPadding = PaddingValues(16.dp)) {
            OemSectionTitle(
                title = "Perfil do Veículo",
                subtitle = "Usado no cálculo de consumo (Speed-Density MAP / MAF) e no relatório de diagnóstico."
            )
            Spacer(modifier = Modifier.height(12.dp))

            var nameDraft by remember(profile.name) { mutableStateOf(profile.name) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Nome / Modelo do carro") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.updateVehicleProfile(profile.copy(name = nameDraft)) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = oem.accent)
                ) {
                    Text("Salvar", fontSize = 12.5.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OemSegmentedRow(
                items = FuelType.entries.map { it.name to it.label },
                selectedKey = profile.fuelType.name,
                onSelect = { key ->
                    viewModel.updateVehicleProfile(profile.copy(fuelType = FuelType.valueOf(key)))
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            IntStepperRow(
                label = "Cilindrada do Motor",
                valueText = String.format(Locale.US, "%.1f L", profile.displacementLiters).replace('.', ','),
                onDecrement = {
                    val next = ((profile.displacementLiters * 10).roundToInt() - 1).coerceAtLeast(8) / 10.0
                    viewModel.updateVehicleProfile(profile.copy(displacementLiters = next))
                },
                onIncrement = {
                    val next = ((profile.displacementLiters * 10).roundToInt() + 1).coerceAtMost(60) / 10.0
                    viewModel.updateVehicleProfile(profile.copy(displacementLiters = next))
                }
            )

            IntStepperRow(
                label = "Calibração de Consumo (bomba vs app)",
                valueText = "${profile.fuelCalibrationPercent}%",
                onDecrement = {
                    viewModel.updateVehicleProfile(
                        profile.copy(fuelCalibrationPercent = (profile.fuelCalibrationPercent - 2).coerceAtLeast(60))
                    )
                },
                onIncrement = {
                    viewModel.updateVehicleProfile(
                        profile.copy(fuelCalibrationPercent = (profile.fuelCalibrationPercent + 2).coerceAtMost(140))
                    )
                }
            )

            IntStepperRow(
                label = "Faixa Vermelha do Conta-giros (Redline)",
                valueText = "${profile.redlineRpm} rpm",
                onDecrement = {
                    viewModel.updateVehicleProfile(
                        profile.copy(redlineRpm = (profile.redlineRpm - 500).coerceAtLeast(4500))
                    )
                },
                onIncrement = {
                    viewModel.updateVehicleProfile(
                        profile.copy(redlineRpm = (profile.redlineRpm + 500).coerceAtMost(8500))
                    )
                }
            )
        }

        // 5. Aparência OEM Clean
        OemCard(contentPadding = PaddingValues(16.dp)) {
            OemSectionTitle(
                title = "Aparência OEM Clean",
                subtitle = "Mesmo DNA visual do car-launcher-minimal."
            )
            Spacer(modifier = Modifier.height(12.dp))

            OemSegmentedRow(
                items = ThemeColorMode.entries.map { it.name to it.label },
                selectedKey = settings.themeColorMode.name,
                onSelect = { key -> viewModel.setThemeMode(ThemeColorMode.valueOf(key)) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "COR DE ACENTO",
                color = oem.palette.textSecondary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OemPalettes.accentSwatches.forEach { (name, colorLong) ->
                    val selected = settings.accentColorLong == colorLong
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(colorLong))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) oem.palette.textPrimary else oem.palette.border,
                                shape = CircleShape
                            )
                            .clickable { viewModel.setAccentColor(colorLong) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = name,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val oem = LocalOemTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = oem.palette.textPrimary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp
            )
            Text(
                text = subtitle,
                color = oem.palette.textSecondary,
                fontFamily = oem.uiFont,
                fontSize = 11.5.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = oem.accent
            )
        )
    }
}

@Composable
private fun PermissionPromptRow(
    title: String,
    description: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    val oem = LocalOemTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(oem.accentSoft)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = oem.palette.textPrimary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
            Text(
                text = description,
                color = oem.palette.textSecondary,
                fontSize = 12.sp
            )
        }
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = oem.accent)
        ) {
            Text(buttonLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PermissionStatusItem(
    label: String,
    granted: Boolean,
    hint: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val oem = LocalOemTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(oem.palette.surfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = label,
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
                OemStatusBadge(
                    text = if (granted) "Ativa" else "Pendente",
                    dotColor = if (granted) oem.palette.ok else oem.palette.warning
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = hint,
                color = oem.palette.textSecondary,
                fontSize = 11.5.sp
            )
        }
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun IntStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val oem = LocalOemTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = oem.palette.textPrimary,
            fontFamily = oem.uiFont,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(oem.palette.surfaceElevated)
                    .border(1.dp, oem.palette.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Diminuir", tint = oem.palette.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = valueText,
                color = oem.palette.textPrimary,
                fontFamily = oem.numericFont,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(oem.palette.surfaceElevated)
                    .border(1.dp, oem.palette.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Aumentar", tint = oem.palette.textPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
