package com.obdclean.app.domain.model

import com.obdclean.app.obd.model.MilStatus

enum class DtcSeverity(val label: String, val guidance: String) {
    INFO("Informativo", "Acompanhe e leve na próxima revisão."),
    WARNING("Atenção", "Pode rodar com cautela, mas agende diagnóstico."),
    STOP_NOW("Pare o carro", "Risco de dano ao motor ou segurança. Pare assim que possível.")
}

enum class DtcStatus(val label: String) {
    CONFIRMED("Confirmado"),
    PENDING("Pendente")
}

data class DtcEntry(
    val code: String,
    val status: DtcStatus,
    val title: String,
    val explanation: String,
    val severity: DtcSeverity,
    val commonCauses: List<String>,
    val isCurated: Boolean
)

data class DtcScanResult(
    val scannedAtMs: Long = 0L,
    val milStatus: MilStatus? = null,
    val entries: List<DtcEntry> = emptyList(),
    val errorMessage: String? = null
) {
    val confirmedEntries: List<DtcEntry> get() = entries.filter { it.status == DtcStatus.CONFIRMED }
    val pendingEntries: List<DtcEntry> get() = entries.filter { it.status == DtcStatus.PENDING }
}
