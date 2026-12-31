package com.lumora.wallpapers.ads

enum class LoadMode { PRELOAD, ON_DEMAND }

data class PlacementPolicy(
    val loadMode: LoadMode = LoadMode.ON_DEMAND,
    val minIntervalSec: Long = 30,
    val backoffSec: List<Long> = listOf(30, 60, 120),
    val maxRetries: Int = 3,
    val maxAgeSec: Long = 3600,
)

/** waitMs: 0 when allowed, -1 when blocked until the configuration changes. */
data class Decision(val allowed: Boolean, val reason: String = "", val waitMs: Long = 0)

/**
 * The single place that decides whether a request may be sent. Main thread only.
 * In-flight and failure backoff are shared per ad unit; minimum interval is per placement.
 */
class RequestGate(private val now: () -> Long) {
    private class Unit_ { var inFlight: String? = null; var failures = 0; var nextAt = 0L; var blocked = false }
    private val units = HashMap<String, Unit_>()
    private val lastByPlacement = HashMap<String, Long>()
    private fun unit(id: String) = units.getOrPut(id) { Unit_() }

    fun begin(placement: String, unitId: String, p: PlacementPolicy): Decision {
        val u = unit(unitId)
        if (u.blocked) return Decision(false, "config_error", -1)
        if (u.inFlight != null) return Decision(false, "in_flight", 1_000)
        val t = now()
        val intervalEnd = lastByPlacement["$placement|$unitId"]?.plus(p.minIntervalSec * 1000) ?: 0L
        val wait = maxOf(u.nextAt, intervalEnd) - t
        if (wait > 0) return Decision(false, "cooldown", wait)
        u.inFlight = placement
        lastByPlacement["$placement|$unitId"] = t
        return Decision(true)
    }

    fun success(unitId: String) = unit(unitId).run { inFlight = null; failures = 0; nextAt = 0L }

    fun failure(unitId: String, code: Int, p: PlacementPolicy) {
        val u = unit(unitId)
        u.inFlight = null
        // 1 invalid request, 8 app ID missing, 10 request ID mismatch, 11 invalid ad string
        if (code == 1 || code == 8 || code == 10 || code == 11) { u.blocked = true; return }
        u.failures++
        val delay = p.backoffSec.getOrNull(u.failures - 1) ?: p.backoffSec.lastOrNull() ?: 30L
        u.nextAt = now() + delay * 1000
    }

    /** For a request whose callbacks will never arrive (its view was destroyed). */
    fun cancel(placement: String, unitId: String) = unit(unitId).run { if (inFlight == placement) inFlight = null }

    fun unblock() = units.values.forEach { it.blocked = false }
}