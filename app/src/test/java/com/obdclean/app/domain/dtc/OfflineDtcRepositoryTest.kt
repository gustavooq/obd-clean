package com.obdclean.app.domain.dtc

import com.obdclean.app.domain.model.DtcScanResult
import com.obdclean.app.domain.model.DtcSeverity
import com.obdclean.app.domain.model.DtcStatus
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.MilStatus
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OfflineDtcRepositoryTest {

    private fun loadRepoFromRealAsset(): OfflineDtcRepository {
        val candidates = listOf(
            File("src/main/assets/dtc_ptbr.json"),
            File("app/src/main/assets/dtc_ptbr.json")
        )
        val file = candidates.first { it.exists() }
        return OfflineDtcRepository.fromJsonString(file.readText(Charsets.UTF_8))
    }

    @Test
    fun `asset dtc_ptbr json parses cleanly and contains curated codes`() {
        val repo = loadRepoFromRealAsset()
        assertTrue("Expected at least 150 curated codes, got ${repo.curatedCount}", repo.curatedCount >= 150)

        val p0300 = repo.resolve("P0300", DtcStatus.CONFIRMED)
        assertTrue(p0300.isCurated)
        assertEquals(DtcSeverity.STOP_NOW, p0300.severity)
        assertTrue(p0300.commonCauses.isNotEmpty())

        val p0171 = repo.resolve("p0171", DtcStatus.PENDING)
        assertTrue(p0171.isCurated)
        assertEquals("P0171", p0171.code)
        assertEquals(DtcStatus.PENDING, p0171.status)
    }

    @Test
    fun `unknown manufacturer codes use SAE J2012 structural decoder`() {
        val repo = loadRepoFromRealAsset()

        val p1 = repo.resolve("P1345", DtcStatus.CONFIRMED)
        assertFalse(p1.isCurated)
        assertTrue(p1.title.contains("Ignição") || p1.title.contains("montadora"))
        assertTrue(p1.explanation.contains("P1"))

        val u1 = repo.resolve("U1120", DtcStatus.PENDING)
        assertFalse(u1.isCurated)
        assertTrue(u1.explanation.contains("CAN"))
    }

    @Test
    fun `buildShareableReport formats vehicle, DTCs, and live sensors in PT-BR`() {
        val repo = loadRepoFromRealAsset()
        val entries = repo.resolveList(listOf("P0300"), listOf("P0420"))
        val report = repo.buildShareableReport(
            scanResult = DtcScanResult(
                scannedAtMs = 1_700_000_000_000L,
                milStatus = MilStatus(true, 1),
                entries = entries
            ),
            profile = VehicleProfile(name = "Polo TSI", displacementLiters = 1.0),
            snapshot = ObdSnapshot(
                values = mapOf(
                    ObdPidId.COOLANT_TEMP to 92.0,
                    ObdPidId.BATTERY_VOLTAGE to 14.1
                )
            )
        )

        assertTrue(report.contains("Polo TSI"))
        assertTrue(report.contains("P0300"))
        assertTrue(report.contains("P0420"))
        assertTrue(report.contains("92 °C"))
        assertTrue(report.contains("14,1 V"))
    }
}
