package com.obdclean.app.ui.diagnostics

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdclean.app.domain.model.DtcEntry
import com.obdclean.app.domain.model.DtcSeverity
import com.obdclean.app.domain.model.DtcStatus
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.ui.components.OemCard
import com.obdclean.app.ui.components.OemStatusBadge
import com.obdclean.app.ui.theme.LocalOemTheme
import com.obdclean.app.viewmodel.ObdUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    uiState: ObdUiState,
    isLandscape: Boolean,
    onScan: () -> Unit,
    onClear: () -> Unit,
    onCopyReport: () -> Unit,
    onShareReport: (Context) -> Unit
) {
    val oem = LocalOemTheme.current
    val context = LocalContext.current
    val scan = uiState.dtcScanResult
    val isConnected = uiState.connectionState is ConnectionState.Streaming
    var showClearDialog by remember { mutableStateOf(false) }
    var engineOffConfirmed by remember { mutableStateOf(false) }

    val milOn = scan?.milStatus?.milOn ?: uiState.snapshot.milStatus?.milOn ?: false
    val milDtcCount = scan?.milStatus?.dtcCount ?: uiState.snapshot.milStatus?.dtcCount ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = if (isLandscape) 16.dp else 14.dp,
            vertical = 8.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header MIL status + scan/report/clear actions
        item {
            OemCard(
                borderColor = if (milOn) oem.palette.warning else null,
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (milOn) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (milOn) oem.palette.warning else oem.palette.ok,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = if (milOn) "Luz da Injeção Acesa (MIL)" else "Luz da Injeção Apagada",
                                color = oem.palette.textPrimary,
                                fontFamily = oem.uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            val sub = when {
                                scan == null -> "Banco 100% offline em PT-BR pronto. Toque em Escanear Erros."
                                scan.errorMessage != null -> scan.errorMessage
                                scan.entries.isEmpty() -> {
                                    val time = formatTime(scan.scannedAtMs)
                                    "Nenhuma falha encontrada ($time)."
                                }
                                else -> {
                                    val time = formatTime(scan.scannedAtMs)
                                    "${scan.confirmedEntries.size} confirmada(s) • ${scan.pendingEntries.size} pendente(s) ($time)"
                                }
                            }
                            Text(
                                text = sub,
                                color = if (scan?.errorMessage != null) oem.palette.critical else oem.palette.textSecondary,
                                fontFamily = oem.uiFont,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    if (milOn && milDtcCount > 0) {
                        OemStatusBadge(
                            text = "$milDtcCount DTC",
                            dotColor = oem.palette.warning
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action buttons row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onScan,
                        enabled = !uiState.isScanningDtcs,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = oem.accent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (uiState.isScanningDtcs) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isScanningDtcs) "Escaneando..." else "Escanear Erros",
                            fontFamily = oem.uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }

                    OutlinedButton(
                        onClick = onCopyReport,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Copiar", fontSize = 12.5.sp)
                    }

                    OutlinedButton(
                        onClick = { onShareReport(context) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        if (isLandscape) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Compartilhar", fontSize = 12.5.sp)
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    OutlinedButton(
                        onClick = {
                            engineOffConfirmed = false
                            showClearDialog = true
                        },
                        enabled = isConnected && !uiState.isScanningDtcs,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = "Limpar Códigos",
                            tint = if (isConnected) oem.palette.critical else oem.palette.textTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Limpar",
                            color = if (isConnected) oem.palette.critical else oem.palette.textTertiary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }

        // Empty state or DTC list
        if (scan == null) {
            item {
                OemCard(elevated = true, contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "Como funciona o diagnóstico offline",
                        color = oem.palette.textPrimary,
                        fontFamily = oem.uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Lê códigos confirmados (Mode 03), pendentes (Mode 07) e status da luz da injeção (0101).\n" +
                            "• Traduz automaticamente em português claro com severidade e causas prováveis sem precisar de internet.\n" +
                            "• Gera relatório pronto para enviar ao mecânico ou colar numa IA.",
                        color = oem.palette.textSecondary,
                        fontFamily = oem.uiFont,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        } else if (scan.entries.isEmpty() && scan.errorMessage == null) {
            item {
                OemCard(elevated = true, contentPadding = PaddingValues(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = oem.palette.ok,
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = "Tudo limpo na central eletrônica",
                                color = oem.palette.textPrimary,
                                fontFamily = oem.uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Nenhum código de falha confirmado ou pendente foi reportado pela ECU.",
                                color = oem.palette.textSecondary,
                                fontFamily = oem.uiFont,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            items(scan.entries, key = { "${it.code}_${it.status.name}" }) { entry ->
                DtcEntryCard(entry = entry)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = oem.palette.surface,
            titleContentColor = oem.palette.textPrimary,
            textContentColor = oem.palette.textSecondary,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = oem.palette.critical
                )
            },
            title = {
                Text(
                    text = "Limpar códigos de erro (Mode 04)?",
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "A limpeza apaga a luz da injeção (MIL), zera os códigos armazenados e reinicia os monitores internos de emissões da ECU. Não conserta falhas físicas — se o defeito persistir, o código voltará.",
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(oem.palette.surfaceElevated)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = engineOffConfirmed,
                            onCheckedChange = { engineOffConfirmed = it }
                        )
                        Text(
                            text = "Confirmo que o veículo está parado, com ignição ligada e motor desligado (ou no simulador).",
                            color = oem.palette.textPrimary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClear()
                    },
                    enabled = engineOffConfirmed,
                    colors = ButtonDefaults.buttonColors(containerColor = oem.palette.critical)
                ) {
                    Text("Confirmar Limpeza")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun DtcEntryCard(entry: DtcEntry) {
    val oem = LocalOemTheme.current
    val sevColor = when (entry.severity) {
        DtcSeverity.STOP_NOW -> oem.palette.critical
        DtcSeverity.WARNING -> oem.palette.warning
        DtcSeverity.INFO -> oem.accent
    }

    OemCard(
        borderColor = if (entry.severity == DtcSeverity.STOP_NOW) oem.palette.critical else null,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(sevColor)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = entry.code,
                        color = Color.White,
                        fontFamily = oem.numericFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }

                OemStatusBadge(
                    text = entry.severity.label,
                    dotColor = sevColor
                )

                OemStatusBadge(
                    text = entry.status.label,
                    dotColor = if (entry.status == DtcStatus.CONFIRMED) oem.palette.warning else oem.palette.textSecondary
                )
            }

            if (!entry.isCurated) {
                Text(
                    text = "SAE J2012",
                    color = oem.palette.textTertiary,
                    fontFamily = oem.uiFont,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = entry.title,
            color = oem.palette.textPrimary,
            fontFamily = oem.uiFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = entry.explanation,
            color = oem.palette.textSecondary,
            fontFamily = oem.uiFont,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(sevColor.copy(alpha = if (oem.isDark) 0.14f else 0.10f))
                .border(1.dp, sevColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Orientação: ${entry.severity.guidance}",
                color = oem.palette.textPrimary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp
            )
        }

        if (entry.commonCauses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "CAUSAS MAIS COMUNS",
                color = oem.palette.textTertiary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            entry.commonCauses.forEach { cause ->
                Text(
                    text = "• $cause",
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
        }
    }
}

private fun formatTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date(epochMs))
}
