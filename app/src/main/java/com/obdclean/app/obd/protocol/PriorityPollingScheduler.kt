package com.obdclean.app.obd.protocol

import com.obdclean.app.obd.model.ObdPidCatalog
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.PidPriority

/**
 * Pure priority scheduler that picks the next hardware PID to poll based on:
 * - currently visible dashboard PIDs
 * - mandatory safety & trip-computer PIDs
 * - vehicle's discovered supported Mode 01 PIDs
 * - Fast / Medium / Slow cadence intervals
 */
class PriorityPollingScheduler {
    private val lastPolledAtMs = mutableMapOf<ObdPidId, Long>()
    private var fastRoundRobinIndex = 0
    private var lastMilPolledAtMs = 0L

    fun reset() {
        lastPolledAtMs.clear()
        fastRoundRobinIndex = 0
        lastMilPolledAtMs = 0L
    }

    fun resolveActiveHardwarePids(
        visibleDashboardPids: Collection<ObdPidId>,
        supportedMode01Pids: Set<Int>
    ): List<ObdPidId> {
        val wanted = linkedSetOf<ObdPidId>()

        // Always keep core safety + trip PIDs active
        wanted.add(ObdPidId.RPM)
        wanted.add(ObdPidId.SPEED)
        wanted.add(ObdPidId.COOLANT_TEMP)
        wanted.add(ObdPidId.BATTERY_VOLTAGE)

        // Pick best fuel-estimation sensor available on this vehicle
        when {
            0x5E in supportedMode01Pids -> wanted.add(ObdPidId.FUEL_RATE)
            0x10 in supportedMode01Pids -> wanted.add(ObdPidId.MAF_RATE)
            else -> {
                if (0x0B in supportedMode01Pids) wanted.add(ObdPidId.MAP_PRESSURE)
                if (0x0F in supportedMode01Pids) wanted.add(ObdPidId.INTAKE_TEMP)
            }
        }
        // Throttle helps DFCO (cut-off) detection when supported
        if (0x11 in supportedMode01Pids) {
            wanted.add(ObdPidId.THROTTLE_POS)
        }

        // Expand visible dashboard PIDs (including derived dependencies)
        visibleDashboardPids.forEach { pid ->
            when (pid) {
                ObdPidId.BOOST_PRESSURE -> {
                    wanted.add(ObdPidId.MAP_PRESSURE)
                    if (0x33 in supportedMode01Pids) wanted.add(ObdPidId.BARO_PRESSURE)
                }
                ObdPidId.INSTANT_FUEL, ObdPidId.AVG_FUEL -> {
                    // Already satisfied by fuel sensors above
                }
                else -> wanted.add(pid)
            }
        }

        // Filter to hardware PIDs actually supported (BATTERY_VOLTAGE always kept via ATRV fallback)
        return wanted.filter { pid ->
            if (pid == ObdPidId.BATTERY_VOLTAGE) return@filter true
            val code = ObdPidCatalog.get(pid).mode01Pid ?: return@filter false
            supportedMode01Pids.isEmpty() || code in supportedMode01Pids
        }
    }

    fun shouldPollMil(nowMs: Long, supportedMode01Pids: Set<Int>): Boolean {
        if (supportedMode01Pids.isNotEmpty() && 0x01 !in supportedMode01Pids) return false
        return lastMilPolledAtMs == 0L || (nowMs - lastMilPolledAtMs) >= MIL_INTERVAL_MS
    }

    fun markMilPolled(nowMs: Long) {
        lastMilPolledAtMs = nowMs
    }

    fun nextPid(
        nowMs: Long,
        visibleDashboardPids: Collection<ObdPidId>,
        supportedMode01Pids: Set<Int>
    ): ObdPidId? {
        val active = resolveActiveHardwarePids(visibleDashboardPids, supportedMode01Pids)
        if (active.isEmpty()) return null

        // 1. Check overdue SLOW / MEDIUM PIDs first (so coolant & voltage never starve)
        val duePeriodic = active
            .filter { ObdPidCatalog.get(it).priority != PidPriority.FAST }
            .filter { pid ->
                val last = lastPolledAtMs[pid] ?: return@filter true
                val interval = ObdPidCatalog.get(pid).priority.intervalMs
                (nowMs - last) >= interval
            }
            .maxByOrNull { pid ->
                val last = lastPolledAtMs[pid] ?: 0L
                val interval = ObdPidCatalog.get(pid).priority.intervalMs
                (nowMs - last) - interval
            }

        if (duePeriodic != null) {
            lastPolledAtMs[duePeriodic] = nowMs
            return duePeriodic
        }

        // 2. Round-robin FAST PIDs
        val fastPids = active.filter { ObdPidCatalog.get(it).priority == PidPriority.FAST }
        if (fastPids.isNotEmpty()) {
            val selected = fastPids[fastRoundRobinIndex % fastPids.size]
            fastRoundRobinIndex = (fastRoundRobinIndex + 1) % fastPids.size
            lastPolledAtMs[selected] = nowMs
            return selected
        }

        // 3. Fallback: least recently polled
        val fallback = active.minByOrNull { lastPolledAtMs[it] ?: 0L } ?: return null
        lastPolledAtMs[fallback] = nowMs
        return fallback
    }

    companion object {
        const val MIL_INTERVAL_MS = 10_000L
    }
}
