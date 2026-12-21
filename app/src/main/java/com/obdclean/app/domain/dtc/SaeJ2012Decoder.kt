package com.obdclean.app.domain.dtc

import com.obdclean.app.domain.model.DtcEntry
import com.obdclean.app.domain.model.DtcSeverity
import com.obdclean.app.domain.model.DtcStatus

/**
 * Complete structural SAE J2012 fallback decoder so NO DTC ever appears unexplained,
 * including manufacturer-specific codes (P1xxx, U1xxx, B1xxx, C1xxx).
 */
object SaeJ2012Decoder {

    fun decodeFallback(code: String, status: DtcStatus): DtcEntry {
        val normalized = code.trim().uppercase()
        val systemChar = normalized.getOrNull(0) ?: 'P'
        val scopeDigit = normalized.getOrNull(1) ?: '0'
        val subDigit = normalized.getOrNull(2) ?: '0'

        val systemName = when (systemChar) {
            'P' -> "Motor e Transmissão (Powertrain)"
            'C' -> "Chassi, Freios ABS e Direção"
            'B' -> "Carroceria, Conforto e Airbag"
            'U' -> "Rede de Comunicação (CAN / Módulos)"
            else -> "Sistema Eletrônico do Veículo"
        }

        val isManufacturerSpecific = scopeDigit == '1' || scopeDigit == '3'
        val scopeLabel = if (isManufacturerSpecific) {
            "Código específico da montadora"
        } else {
            "Código padrão SAE/OBD-II"
        }

        val subsystem = when (systemChar) {
            'P' -> when (subDigit) {
                '0', '1', '2' -> "Medição de Ar e Combustível / Injeção"
                '3' -> "Sistema de Ignição ou Falha de Combustão (Misfire)"
                '4' -> "Controle de Emissões / Catalisador / EVAP"
                '5' -> "Velocidade do Veículo, Marcha Lenta e Tensão"
                '6' -> "Central Eletrônica (ECU) e Circuitos de Saída"
                '7', '8', '9' -> "Transmissão / Câmbio"
                'A', 'B', 'C' -> "Propulsão Híbrida / Elétrica"
                else -> "Gerenciamento do Motor"
            }
            'U' -> when (subDigit) {
                '0', '1' -> "Perda de Comunicação entre Módulos (Rede CAN)"
                '2', '3' -> "Software ou Falha Interna de Rede"
                else -> "Comunicação de Rede"
            }
            'C' -> "Freios ABS, Controle de Tração ou Suspensão"
            'B' -> "Módulos Internos, Painel, Travas ou Airbag"
            else -> "Subsistema Geral"
        }

        val severity = when {
            systemChar == 'C' || (systemChar == 'P' && subDigit == '3') -> DtcSeverity.WARNING
            status == DtcStatus.PENDING -> DtcSeverity.INFO
            else -> DtcSeverity.WARNING
        }

        val title = "$subsystem ($scopeLabel)"
        val explanation = buildString {
            append("$scopeLabel no sistema de $systemName, área: $subsystem. ")
            if (isManufacturerSpecific) {
                append("Como começa com ${systemChar}${scopeDigit}, a definição exata varia conforme a montadora do carro — use o botão 'Copiar Relatório' para consultar com o modelo do veículo.")
            } else {
                append("Recomenda-se verificar os sensores e conectores ligados a este subsistema.")
            }
        }

        val causes = when (systemChar) {
            'U' -> listOf(
                "Bateria fraca ou queda momentânea de tensão na partida",
                "Mau contato em conector da rede CAN ou aterramento",
                "Módulo sem resposta temporária na rede do carro"
            )
            'P' -> listOf(
                "Sensor com leitura fora da faixa ou conector oxidado/solto",
                "Chicote com mau contato ou aterramento deficiente",
                "Componente mecânico/elétrico do subsistema ($subsystem) precisando de inspeção"
            )
            else -> listOf(
                "Sensor ou atuador do subsistema com falha elétrica",
                "Conector solto, umidade ou queda de tensão da bateria"
            )
        }

        return DtcEntry(
            code = normalized,
            status = status,
            title = title,
            explanation = explanation,
            severity = severity,
            commonCauses = causes,
            isCurated = false
        )
    }
}
