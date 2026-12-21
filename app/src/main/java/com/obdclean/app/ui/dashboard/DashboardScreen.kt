package com.obdclean.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.obdclean.app.domain.model.DashboardLayoutPreset
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.obd.model.ObdPidCatalog
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import com.obdclean.app.ui.components.OemArcGauge
import com.obdclean.app.ui.components.OemCard
import com.obdclean.app.ui.components.OemNumericValue
import com.obdclean.app.ui.components.OemProgressBar
import com.obdclean.app.ui.components.OemSegmentedRow
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.viewmodel.ObdUiState

@Composable
fun DashboardScreen(
    uiState: ObdUiState,
    isLandscape: Boolean,
    onSelectPreset: (DashboardLayoutPreset) -> Unit,
    onUpdateSlot: (DashboardLayoutPreset, Int, ObdPidId) -> Unit,
    onResetSlots: (DashboardLayoutPreset) -> Unit,
    onEnableSimulator: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val oem = LocalOemTheme.current
    val preset = uiState.settings.layoutPreset
    val slots = uiState.settings.activeSlots
    var isEditingSlots by remember { mutableStateOf(false) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = if (isLandscape) 16.dp else 14.dp,
                vertical = if (isLandscape) 4.dp else 6.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 10.dp else 12.dp)
    ) {
        // Layout selector + Edit slots button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OemSegmentedRow(
                items = listOf(
                    DashboardLayoutPreset.CLUSTER.name to "Cluster",
                    DashboardLayoutPreset.TECH_GRID.name to "Grade Técnica",
                    DashboardLayoutPreset.MINIMAL_ROAD.name to "Estrada"
                ),
                selectedKey = preset.name,
                onSelect = { key ->
                    isEditingSlots = false
                    onSelectPreset(DashboardLayoutPreset.valueOf(key))
                },
                modifier = Modifier.weight(1f)
            )

            val editShape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .clip(editShape)
                    .background(if (isEditingSlots) oem.accent else oem.palette.surfaceElevated)
                    .border(1.dp, if (isEditingSlots) oem.accent else oem.palette.border, editShape)
                    .clickable { isEditingSlots = !isEditingSlots }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Editar Slots",
                    tint = if (isEditingSlots) Color.White else oem.palette.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isEditingSlots) "Concluir" else "Slots",
                    color = if (isEditingSlots) Color.White else oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp
                )
            }
        }

        if (isEditingSlots) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(oem.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Toque em qualquer mostrador ou cartão para trocar o sensor exibido.",
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onResetSlots(preset) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Padrão", fontSize = 12.sp)
                }
            }
        }

        // Quick onboarding banner when Disconnected and no data yet
        if (uiState.connectionState is ConnectionState.Disconnected && uiState.snapshot.values.isEmpty()) {
            DisconnectedQuickStartCard(
                hasSavedAdapter = uiState.settings.lastDeviceAddress.isNotBlank(),
                savedAdapterName = uiState.settings.lastDeviceName,
                onEnableSimulator = onEnableSimulator,
                onOpenSettings = onOpenSettings
            )
        }

        val onSlotSelect: (Int) -> Unit = { idx -> editingSlotIndex = idx }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (preset) {
                DashboardLayoutPreset.CLUSTER -> ClusterLayout(
                    slots = slots,
                    snapshot = uiState.snapshot,
                    profile = uiState.settings.vehicleProfile,
                    isLandscape = isLandscape,
                    isEditing = isEditingSlots,
                    onSlotTapEdit = onSlotSelect
                )
                DashboardLayoutPreset.TECH_GRID -> TechGridLayout(
                    slots = slots,
                    snapshot = uiState.snapshot,
                    profile = uiState.settings.vehicleProfile,
                    isLandscape = isLandscape,
                    isEditing = isEditingSlots,
                    onSlotTapEdit = onSlotSelect
                )
                DashboardLayoutPreset.MINIMAL_ROAD -> MinimalRoadLayout(
                    slots = slots,
                    snapshot = uiState.snapshot,
                    profile = uiState.settings.vehicleProfile,
                    isLandscape = isLandscape,
                    isEditing = isEditingSlots,
                    onSlotTapEdit = onSlotSelect
                )
            }
        }
    }

    val targetSlot = editingSlotIndex
    if (targetSlot != null && targetSlot in slots.indices) {
        PidPickerDialog(
            currentPid = slots[targetSlot],
            supportedMode01Pids = uiState.supportedPids,
            onSelect = { chosen ->
                onUpdateSlot(preset, targetSlot, chosen)
                editingSlotIndex = null
            },
            onDismiss = { editingSlotIndex = null }
        )
    }
}

@Composable
private fun DisconnectedQuickStartCard(
    hasSavedAdapter: Boolean,
    savedAdapterName: String,
    onEnableSimulator: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val oem = LocalOemTheme.current
    OemCard(
        elevated = true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                contentDescription = null,
                tint = oem.accent,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasSavedAdapter) "Adaptador salvo: $savedAdapterName" else "Nenhum adaptador OBD-II conectado",
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
                Text(
                    text = "Teste o painel agora no Simulador ou selecione seu ELM327 pareado nos Ajustes.",
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Adaptador", fontSize = 12.sp)
            }
            Button(
                onClick = onEnableSimulator,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = oem.accent)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Simular", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ClusterLayout(
    slots: List<ObdPidId>,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isLandscape: Boolean,
    isEditing: Boolean,
    onSlotTapEdit: (Int) -> Unit
) {
    val safeSlots = List(6) { idx -> slots.getOrElse(idx) { ObdPidId.RPM } }

    if (isLandscape) {
        // Head-unit landscape: 2 big Arc Gauges (58%) + 2x2 metric cards (42%) — never clips on 1024x600!
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGaugeSlotCard(
                    pidId = safeSlots[0],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    onEdit = { onSlotTapEdit(0) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HeroGaugeSlotCard(
                    pidId = safeSlots[1],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    onEdit = { onSlotTapEdit(1) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricSlotCard(
                        pidId = safeSlots[2],
                        snapshot = snapshot,
                        profile = profile,
                        isEditing = isEditing,
                        compact = true,
                        onEdit = { onSlotTapEdit(2) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MetricSlotCard(
                        pidId = safeSlots[3],
                        snapshot = snapshot,
                        profile = profile,
                        isEditing = isEditing,
                        compact = true,
                        onEdit = { onSlotTapEdit(3) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricSlotCard(
                        pidId = safeSlots[4],
                        snapshot = snapshot,
                        profile = profile,
                        isEditing = isEditing,
                        compact = true,
                        onEdit = { onSlotTapEdit(4) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MetricSlotCard(
                        pidId = safeSlots[5],
                        snapshot = snapshot,
                        profile = profile,
                        isEditing = isEditing,
                        compact = true,
                        onEdit = { onSlotTapEdit(5) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    } else {
        // Phone portrait: 2 arc gauges on top + 2x2 grid below
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGaugeSlotCard(
                    pidId = safeSlots[0],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    onEdit = { onSlotTapEdit(0) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HeroGaugeSlotCard(
                    pidId = safeSlots[1],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    onEdit = { onSlotTapEdit(1) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricSlotCard(
                    pidId = safeSlots[2],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    compact = false,
                    onEdit = { onSlotTapEdit(2) },
                    modifier = Modifier.weight(1f)
                )
                MetricSlotCard(
                    pidId = safeSlots[3],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    compact = false,
                    onEdit = { onSlotTapEdit(3) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricSlotCard(
                    pidId = safeSlots[4],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    compact = false,
                    onEdit = { onSlotTapEdit(4) },
                    modifier = Modifier.weight(1f)
                )
                MetricSlotCard(
                    pidId = safeSlots[5],
                    snapshot = snapshot,
                    profile = profile,
                    isEditing = isEditing,
                    compact = false,
                    onEdit = { onSlotTapEdit(5) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TechGridLayout(
    slots: List<ObdPidId>,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isLandscape: Boolean,
    isEditing: Boolean,
    onSlotTapEdit: (Int) -> Unit
) {
    val safeSlots = List(8) { idx -> slots.getOrElse(idx) { ObdPidId.RPM } }
    val cols = if (isLandscape) 4 else 2
    val rows = safeSlots.chunked(cols)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (!isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEachIndexed { rowIdx, rowPids ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.weight(1f) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowPids.forEachIndexed { colIdx, pid ->
                    val slotIdx = rowIdx * cols + colIdx
                    MetricSlotCard(
                        pidId = pid,
                        snapshot = snapshot,
                        profile = profile,
                        isEditing = isEditing,
                        compact = isLandscape,
                        onEdit = { onSlotTapEdit(slotIdx) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier)
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalRoadLayout(
    slots: List<ObdPidId>,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isLandscape: Boolean,
    isEditing: Boolean,
    onSlotTapEdit: (Int) -> Unit
) {
    val safeSlots = List(4) { idx -> slots.getOrElse(idx) { ObdPidId.SPEED } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MinimalHeroTile(
                pidId = safeSlots[0],
                snapshot = snapshot,
                profile = profile,
                isEditing = isEditing,
                onEdit = { onSlotTapEdit(0) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            MinimalHeroTile(
                pidId = safeSlots[1],
                snapshot = snapshot,
                profile = profile,
                isEditing = isEditing,
                onEdit = { onSlotTapEdit(1) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MinimalHeroTile(
                pidId = safeSlots[2],
                snapshot = snapshot,
                profile = profile,
                isEditing = isEditing,
                onEdit = { onSlotTapEdit(2) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            MinimalHeroTile(
                pidId = safeSlots[3],
                snapshot = snapshot,
                profile = profile,
                isEditing = isEditing,
                onEdit = { onSlotTapEdit(3) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun HeroGaugeSlotCard(
    pidId: ObdPidId,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isEditing: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    val def = ObdPidCatalog.get(pidId)
    val value = snapshot.values[pidId]
    val maxVal = if (pidId == ObdPidId.RPM) profile.redlineRpm.toDouble() else def.maxValue
    val fraction = if (value != null && maxVal > def.minValue) {
        ((value - def.minValue) / (maxVal - def.minValue)).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val warnFrac = when (pidId) {
        ObdPidId.RPM -> 0.85f
        ObdPidId.COOLANT_TEMP -> (profile.coolantWarningC / def.maxValue).toFloat().coerceIn(0.6f, 0.92f)
        else -> null
    }
    val accent = resolveMetricAccent(pidId, value, profile)

    OemCard(
        modifier = modifier,
        borderColor = if (isEditing) oem.accent else null,
        contentPadding = PaddingValues(12.dp),
        onClick = if (isEditing) onEdit else null,
        onLongClick = onEdit
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            OemArcGauge(
                label = def.shortLabel,
                formattedValue = def.formatValue(value),
                unit = def.unit,
                fraction = fraction,
                accentColor = accent,
                warningFraction = warnFrac,
                subtitle = if (isEditing) "Toque para trocar" else null,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun MetricSlotCard(
    pidId: ObdPidId,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isEditing: Boolean,
    compact: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    val def = ObdPidCatalog.get(pidId)
    val value = snapshot.values[pidId]
    val accent = resolveMetricAccent(pidId, value, profile)

    OemCard(
        modifier = modifier,
        borderColor = if (isEditing) oem.accent else if (accent == oem.palette.critical) oem.palette.critical else null,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
        onClick = if (isEditing) onEdit else null,
        onLongClick = onEdit
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = def.shortLabel.uppercase(),
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isEditing) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = oem.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

            OemNumericValue(
                value = def.formatValue(value),
                unit = def.unit,
                fontSize = if (compact) 34.sp else 38.sp,
                unitFontSize = 13.sp,
                color = if (accent == oem.palette.critical || accent == oem.palette.warning) accent else oem.palette.textPrimary
            )

            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

            OemProgressBar(
                fraction = def.progressFraction(value),
                color = accent,
                height = 5.dp
            )
        }
    }
}

@Composable
private fun MinimalHeroTile(
    pidId: ObdPidId,
    snapshot: ObdSnapshot,
    profile: VehicleProfile,
    isEditing: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    val def = ObdPidCatalog.get(pidId)
    val value = snapshot.values[pidId]
    val accent = resolveMetricAccent(pidId, value, profile)

    OemCard(
        modifier = modifier,
        borderColor = if (isEditing) oem.accent else if (accent == oem.palette.critical) oem.palette.critical else null,
        contentPadding = PaddingValues(18.dp),
        onClick = if (isEditing) onEdit else null,
        onLongClick = onEdit
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = def.label.uppercase(),
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isEditing) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = oem.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            OemNumericValue(
                value = def.formatValue(value),
                unit = def.unit,
                fontSize = 56.sp,
                unitFontSize = 18.sp,
                color = if (accent == oem.palette.critical || accent == oem.palette.warning) accent else oem.palette.textPrimary
            )

            OemProgressBar(
                fraction = def.progressFraction(value),
                color = accent,
                height = 6.dp
            )
        }
    }
}

@Composable
private fun resolveMetricAccent(pidId: ObdPidId, value: Double?, profile: VehicleProfile): Color {
    val oem = LocalOemTheme.current
    if (value == null) return oem.accent
    return when (pidId) {
        ObdPidId.COOLANT_TEMP -> when {
            value >= profile.coolantCriticalC -> oem.palette.critical
            value >= profile.coolantWarningC -> oem.palette.warning
            value < 60.0 -> Color(0xFF38BDF8) // Cold blue tint
            else -> oem.palette.ok
        }
        ObdPidId.BATTERY_VOLTAGE -> when {
            value < 12.2 || value > 15.0 -> oem.palette.critical
            value < 13.0 -> oem.palette.warning
            else -> oem.palette.ok
        }
        ObdPidId.RPM -> when {
            value >= profile.redlineRpm * 0.90 -> oem.palette.critical
            value >= profile.redlineRpm * 0.78 -> oem.palette.warning
            else -> oem.accent
        }
        else -> oem.accent
    }
}

@Composable
private fun PidPickerDialog(
    currentPid: ObdPidId,
    supportedMode01Pids: Set<Int>,
    onSelect: (ObdPidId) -> Unit,
    onDismiss: () -> Unit
) {
    val oem = LocalOemTheme.current
    val sortedPids = remember(supportedMode01Pids) {
        ObdPidCatalog.all.sortedByDescending { def ->
            def.isDerived || def.id == ObdPidId.BATTERY_VOLTAGE ||
                supportedMode01Pids.isEmpty() || (def.mode01Pid in supportedMode01Pids)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = oem.palette.surface,
        titleContentColor = oem.palette.textPrimary,
        title = {
            Text(
                text = "Escolher Sensor do Slot",
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sortedPids, key = { it.id.name }) { def ->
                    val isSupported = def.isDerived ||
                        def.id == ObdPidId.BATTERY_VOLTAGE ||
                        supportedMode01Pids.isEmpty() ||
                        (def.mode01Pid in supportedMode01Pids)
                    val isSelected = def.id == currentPid
                    val shape = RoundedCornerShape(14.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (isSelected) oem.accentSoft else oem.palette.surfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) oem.accent else oem.palette.border,
                                shape
                            )
                            .clickable { onSelect(def.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = def.label,
                                color = if (isSupported) oem.palette.textPrimary else oem.palette.textTertiary,
                                fontFamily = oem.uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            val meta = buildString {
                                append(def.unit.ifBlank { "—" })
                                if (def.command != null) append(" • PID ${def.command}")
                                else append(" • Calculado")
                                if (!isSupported) append(" • não detectado neste carro")
                            }
                            Text(
                                text = meta,
                                color = oem.palette.textSecondary,
                                fontFamily = oem.uiFont,
                                fontSize = 11.5.sp
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selecionado",
                                tint = oem.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}
