package com.obdclean.app.ui.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdclean.app.domain.model.FuelEstimationMethod
import com.obdclean.app.domain.model.FuelType
import com.obdclean.app.ui.components.OemCard
import com.obdclean.app.ui.components.OemNumericValue
import com.obdclean.app.ui.components.OemSegmentedRow
import com.obdclean.app.ui.components.OemStatusBadge
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.viewmodel.ObdUiState
import java.util.Locale

@Composable
fun TripScreen(
    uiState: ObdUiState,
    isLandscape: Boolean,
    onSelectFuel: (FuelType) -> Unit,
    onResetTrip: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val oem = LocalOemTheme.current
    val trip = uiState.tripState
    val profile = uiState.settings.vehicleProfile
    var showResetDialog by remember { mutableStateOf(false) }

    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = if (isLandscape) 16.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero consumption + Quick Flex fuel toggle
        OemCard(contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalGasStation,
                        contentDescription = null,
                        tint = oem.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "CONSUMO INSTANTÂNEO",
                        color = oem.palette.textSecondary,
                        fontFamily = oem.uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trip.isCutOffActive) {
                        OemStatusBadge(
                            text = "CUT-OFF • 0 L/h",
                            dotColor = oem.palette.ok
                        )
                    }
                    OemStatusBadge(
                        text = trip.fuelMethod.label,
                        dotColor = when (trip.fuelMethod) {
                            FuelEstimationMethod.ECU_FUEL_RATE, FuelEstimationMethod.MAF -> oem.palette.ok
                            FuelEstimationMethod.MAP_SPEED_DENSITY -> oem.accent
                            FuelEstimationMethod.UNAVAILABLE -> oem.palette.textTertiary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val showKmPerL = trip.instantKmPerL != null
            val heroValue = when {
                showKmPerL -> formatDec(trip.instantKmPerL!!, 1)
                trip.instantLitersPerHour != null -> formatDec(trip.instantLitersPerHour, 1)
                else -> "--"
            }
            val heroUnit = when {
                showKmPerL -> "km/L"
                trip.instantLitersPerHour != null -> "L/h (parado)"
                else -> "km/L"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                OemNumericValue(
                    value = heroValue,
                    unit = heroUnit,
                    fontSize = 54.sp,
                    unitFontSize = 16.sp,
                    color = if (trip.isCutOffActive) oem.palette.ok else oem.palette.textPrimary
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "MÉDIA DA VIAGEM",
                        color = oem.palette.textSecondary,
                        fontFamily = oem.uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                    OemNumericValue(
                        value = trip.averageKmPerL?.let { formatDec(it, 1) } ?: "--",
                        unit = "km/L",
                        fontSize = 32.sp,
                        unitFontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Flex fuel switcher right on the Trip screen
            OemSegmentedRow(
                items = FuelType.entries.map { it.name to it.label },
                selectedKey = profile.fuelType.name,
                onSelect = { key -> onSelectFuel(FuelType.valueOf(key)) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Trip metrics grid (3x2 in landscape, 2x3 in portrait)
        val cards = listOf(
            TripMetricItem("Distância", formatDec(trip.distanceKm, 1), "km"),
            TripMetricItem("Combustível Usado", formatDec(trip.fuelUsedLiters, 2), "L"),
            TripMetricItem("Tempo de Viagem", formatDuration(trip.elapsedSeconds), "ativo"),
            TripMetricItem("Em Movimento", formatDuration(trip.movingSeconds), "rodando"),
            TripMetricItem(
                "Velocidade Média / Máx",
                "${trip.averageSpeedKmh.toInt()} / ${trip.maxSpeedKmh.toInt()}",
                "km/h"
            ),
            TripMetricItem(
                "Temp. Máx. da Água",
                trip.maxCoolantC?.toInt()?.toString() ?: "--",
                "°C",
                highlightColor = trip.maxCoolantC?.let { c ->
                    when {
                        c >= profile.coolantCriticalC -> oem.palette.critical
                        c >= profile.coolantWarningC -> oem.palette.warning
                        else -> null
                    }
                }
            )
        )

        val cols = if (isLandscape) 3 else 2
        cards.chunked(cols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { item ->
                    OemCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = item.label.uppercase(),
                            color = oem.palette.textSecondary,
                            fontFamily = oem.uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 0.6.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OemNumericValue(
                            value = item.value,
                            unit = item.unit,
                            fontSize = 32.sp,
                            unitFontSize = 13.sp,
                            color = item.highlightColor ?: oem.palette.textPrimary
                        )
                    }
                }
            }
        }

        // Footer actions: Calibration hint + Reset trip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(oem.palette.surface)
                .border(1.dp, oem.palette.border, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Calibração de consumo: ${profile.fuelCalibrationPercent}% • Motor ${formatDec(profile.displacementLiters, 1)}L",
                    color = oem.palette.textPrimary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp
                )
                Text(
                    text = "A viagem é salva automaticamente a cada 30 s e só zera quando você tocar em Zerar.",
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontSize = 11.5.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Calibrar", fontSize = 12.sp)
                }
                Button(
                    onClick = { showResetDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = oem.palette.surfaceElevated),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = oem.palette.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Zerar Viagem", color = oem.palette.textPrimary, fontSize = 12.sp)
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = oem.palette.surface,
            titleContentColor = oem.palette.textPrimary,
            textContentColor = oem.palette.textSecondary,
            title = { Text("Zerar viagem atual?") },
            text = { Text("Distância, tempo, consumo médio e máxima de temperatura serão zerados e os alertas silenciados voltarão a ficar ativos.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetTrip()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = oem.accent)
                ) {
                    Text("Zerar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private data class TripMetricItem(
    val label: String,
    val value: String,
    val unit: String,
    val highlightColor: Color? = null
)

private fun formatDec(v: Double, decimals: Int): String {
    return String.format(Locale.US, "%.${decimals}f", v).replace('.', ',')
}

private fun formatDuration(totalSeconds: Double): String {
    val sec = totalSeconds.toLong().coerceAtLeast(0L)
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) {
        String.format(Locale.US, "%dh%02d", h, m)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
