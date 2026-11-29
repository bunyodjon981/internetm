package com.example.vpn

import com.example.model.BoostPhase
import com.example.model.BoostTier
import com.example.model.DnsLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class BoosterEngineState(
    val phase: BoostPhase = BoostPhase.IDLE,
    val activeTier: BoostTier = BoostTier.FIVE_X,
    val totalQueries: Long = 0L,
    val cacheHits: Long = 0L,
    val avgLatencyMs: Long = 0L,
    val lastLatencySavedMs: Long = 0L,
    val activeSinceMs: Long? = null,
    val recentLogs: List<DnsLogEntry> = emptyList(),
    val errorMessage: String? = null,
)

object BoosterStatsRepository {
    private val _state = MutableStateFlow(BoosterEngineState())
    val state: StateFlow<BoosterEngineState> = _state.asStateFlow()

    private val logIdCounter = AtomicLong(1L)
    private var cumulativeLatencyMs = 0L
    private var latencySamples = 0L

    fun setReconnecting(tier: BoostTier) {
        _state.update {
            it.copy(
                phase = BoostPhase.RECONNECTING,
                activeTier = tier,
                errorMessage = null,
            )
        }
    }

    fun setActive(tier: BoostTier) {
        _state.update {
            it.copy(
                phase = BoostPhase.ACTIVE,
                activeTier = tier,
                activeSinceMs = System.currentTimeMillis(),
                errorMessage = null,
            )
        }
    }

    fun setIdle() {
        _state.update {
            it.copy(
                phase = BoostPhase.IDLE,
                activeSinceMs = null,
                errorMessage = null,
            )
        }
    }

    fun setError(message: String) {
        _state.update {
            it.copy(
                phase = BoostPhase.ERROR,
                activeSinceMs = null,
                errorMessage = message,
            )
        }
    }

    fun recordDnsResolution(
        domain: String,
        latencyMs: Long,
        fromCache: Boolean,
        resolver: String,
    ) {
        val cleanDomain = domain.trimEnd('.').ifBlank { "unknown" }
        cumulativeLatencyMs += latencyMs
        latencySamples += 1L
        val avg = if (latencySamples > 0) cumulativeLatencyMs / latencySamples else latencyMs
        val entry = DnsLogEntry(
            id = logIdCounter.getAndIncrement(),
            domain = cleanDomain,
            latencyMs = latencyMs,
            fromCache = fromCache,
            resolver = resolver,
            timestampMs = System.currentTimeMillis(),
        )
        _state.update { current ->
            val updatedLogs = (listOf(entry) + current.recentLogs).take(40)
            current.copy(
                totalQueries = current.totalQueries + 1L,
                cacheHits = current.cacheHits + if (fromCache) 1L else 0L,
                avgLatencyMs = avg,
                recentLogs = updatedLogs,
            )
        }
    }

    fun resetSessionCounters() {
        cumulativeLatencyMs = 0L
        latencySamples = 0L
        _state.update {
            it.copy(
                totalQueries = 0L,
                cacheHits = 0L,
                avgLatencyMs = 0L,
                recentLogs = emptyList(),
            )
        }
    }
}
