package com.obdclean.app.domain.dtc

import android.content.Context
import com.obdclean.app.domain.model.DtcEntry
import com.obdclean.app.domain.model.DtcScanResult
import com.obdclean.app.domain.model.DtcSeverity
import com.obdclean.app.domain.model.DtcStatus
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdPidCatalog
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CuratedDtcRecord(
    val code: String,
    val title: String,
    val explanation: String,
    val severity: DtcSeverity,
    val causes: List<String>
)

class OfflineDtcRepository(
    private val curatedMap: Map<String, CuratedDtcRecord>
) {
    val curatedCount: Int get() = curatedMap.size

    fun resolve(code: String, status: DtcStatus): DtcEntry {
        val normalized = code.trim().uppercase()
        val curated = curatedMap[normalized]
        return if (curated != null) {
            DtcEntry(
                code = normalized,
                status = status,
                title = curated.title,
                explanation = curated.explanation,
                severity = curated.severity,
                commonCauses = curated.causes,
                isCurated = true
            )
        } else {
            SaeJ2012Decoder.decodeFallback(normalized, status)
        }
    }

    fun resolveList(
        confirmedCodes: List<String>,
        pendingCodes: List<String>
    ): List<DtcEntry> {
        val result = mutableListOf<DtcEntry>()
        val seenConfirmed = confirmedCodes.map { it.trim().uppercase() }.toSet()
        confirmedCodes.distinct().forEach { code ->
            result.add(resolve(code, DtcStatus.CONFIRMED))
        }
        pendingCodes.distinct()
            .filterNot { it.trim().uppercase() in seenConfirmed }
            .forEach { code ->
                result.add(resolve(code, DtcStatus.PENDING))
            }
        return result.sortedWith(
            compareByDescending<DtcEntry> { it.severity == DtcSeverity.STOP_NOW }
                .thenByDescending { it.status == DtcStatus.CONFIRMED }
                .thenBy { it.code }
        )
    }

    /**
     * Generates a clean Portuguese report ready to paste into an AI assistant or send to a mechanic via WhatsApp.
     */
    fun buildShareableReport(
        scanResult: DtcScanResult,
        profile: VehicleProfile,
        snapshot: ObdSnapshot
    ): String {
        val dateStr = if (scanResult.scannedAtMs > 0L) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(scanResult.scannedAtMs))
        } else {
            "Agora"
        }

        return buildString {
            appendLine("=== RELATÓRIO DE DIAGNÓSTICO OBD CLEAN ===")
            appendLine("Data: $dateStr")
            appendLine("Veículo: ${profile.name} (${String.format(Locale.US, "%.1f", profile.displacementLiters)}L • ${profile.fuelType.label})")
            val milText = when (scanResult.milStatus?.milOn) {
                true -> "ACESA (${scanResult.milStatus.dtcCount} falha(s) reportada(s))"
                false -> "Apagada"
                null -> "Não informada"
            }
            appendLine("Luz da injeção (MIL): $milText")
            appendLine()

            if (scanResult.entries.isEmpty()) {
                appendLine("Códigos de erro: Nenhuma falha confirmada ou pendente encontrada.")
            } else {
                appendLine("Códigos encontrados (${scanResult.entries.size}):")
                scanResult.entries.forEach { entry ->
                    appendLine("- ${entry.code} [${entry.status.label} | ${entry.severity.label}]: ${entry.title}")
                    appendLine("  Significado: ${entry.explanation}")
                    if (entry.commonCauses.isNotEmpty()) {
                        appendLine("  Causas comuns: ${entry.commonCauses.joinToString("; ")}")
                    }
                }
            }

            appendLine()
            appendLine("Leitura dos sensores no momento:")
            val keyPids = listOf(
                ObdPidId.COOLANT_TEMP,
                ObdPidId.BATTERY_VOLTAGE,
                ObdPidId.RPM,
                ObdPidId.ENGINE_LOAD,
                ObdPidId.STFT_B1,
                ObdPidId.LTFT_B1,
                ObdPidId.MAP_PRESSURE,
                ObdPidId.INTAKE_TEMP
            )
            var anySensor = false
            keyPids.forEach { pidId ->
                val value = snapshot.values[pidId]
                if (value != null) {
                    val def = ObdPidCatalog.get(pidId)
                    appendLine("• ${def.label}: ${def.formatValue(value)} ${def.unit}")
                    anySensor = true
                }
            }
            if (!anySensor) {
                appendLine("• Nenhum sensor ao vivo capturado neste momento.")
            }
        }
    }

    companion object {
        fun fromJsonString(jsonText: String): OfflineDtcRepository {
            val map = linkedMapOf<String, CuratedDtcRecord>()
            val arr = JSONArray(jsonText)
            for (i in 0 until arr.length()) {
                val obj: JSONObject = arr.getJSONObject(i)
                val code = obj.getString("code").trim().uppercase()
                val title = obj.getString("title")
                val explanation = obj.getString("explanation")
                val severity = runCatching {
                    DtcSeverity.valueOf(obj.optString("severity", "WARNING").uppercase())
                }.getOrDefault(DtcSeverity.WARNING)
                val causesArr = obj.optJSONArray("causes")
                val causes = buildList {
                    if (causesArr != null) {
                        for (j in 0 until causesArr.length()) {
                            add(causesArr.getString(j))
                        }
                    }
                }
                map[code] = CuratedDtcRecord(code, title, explanation, severity, causes)
            }
            return OfflineDtcRepository(map)
        }

        fun fromAssets(context: Context): OfflineDtcRepository {
            val json = context.assets.open("dtc_ptbr.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            return fromJsonString(json)
        }
    }
}
