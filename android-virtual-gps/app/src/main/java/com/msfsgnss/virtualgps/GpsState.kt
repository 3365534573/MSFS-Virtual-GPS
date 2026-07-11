package com.msfsgnss.virtualgps

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** UI-facing state, shared between the foreground service and the Activity. */
data class AppState(
    val running: Boolean = false,
    val port: Int = 29900,
    val packetCount: Int = 0,
    val lastGnss: GnssData? = null,
    val lastUpdateTime: Long = 0L,
    val mockLocationOk: Boolean = false,
    val error: String? = null
)

/** Singleton so the service can publish state and the Activity can observe it across recreate. */
object GpsState {
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    fun update(transform: (AppState) -> AppState) {
        _state.value = transform(_state.value)
    }
}
