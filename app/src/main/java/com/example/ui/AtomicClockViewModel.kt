package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClockFaceStyle
import com.example.data.ClockPreferencesRepository
import com.example.data.ClockSettings
import com.example.ntp.NtpServerOption
import com.example.ntp.NtpSyncClient
import com.example.ntp.NtpSyncResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface SyncState {
    val activeResult: NtpSyncResult?

    data class Syncing(override val activeResult: NtpSyncResult? = null) : SyncState
    data class Synced(val result: NtpSyncResult) : SyncState {
        override val activeResult: NtpSyncResult = result
    }

    data class Error(
        val message: String,
        override val activeResult: NtpSyncResult? = null
    ) : SyncState
}

data class AtomicClockUiState(
    val syncState: SyncState = SyncState.Syncing(),
    val settings: ClockSettings = ClockSettings()
)

class AtomicClockViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = ClockPreferencesRepository(application.applicationContext)
    private val ntpSyncClient = NtpSyncClient()

    private val _uiState = MutableStateFlow(AtomicClockUiState())
    val uiState: StateFlow<AtomicClockUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            val initialSettings = preferencesRepository.settingsFlow.first()
            _uiState.update { it.copy(settings = initialSettings) }
            syncNow(initialSettings.selectedServer)

            preferencesRepository.settingsFlow.collect { updated ->
                val serverChanged = updated.selectedServer != _uiState.value.settings.selectedServer
                _uiState.update { it.copy(settings = updated) }
                if (serverChanged) {
                    syncNow(updated.selectedServer)
                }
            }
        }

        // Periodic background re-sync every 15 minutes to prevent oscillator drift.
        viewModelScope.launch {
            while (isActive) {
                delay(AUTO_RESYNC_INTERVAL_MS)
                syncNow(_uiState.value.settings.selectedServer)
            }
        }
    }

    fun syncNow(serverOption: NtpServerOption = _uiState.value.settings.selectedServer) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val previous = _uiState.value.syncState.activeResult
            _uiState.update { it.copy(syncState = SyncState.Syncing(previous)) }

            val outcome = ntpSyncClient.sync(serverOption)
            outcome.fold(
                onSuccess = { result ->
                    _uiState.update { it.copy(syncState = SyncState.Synced(result)) }
                },
                onFailure = { err ->
                    val reason = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: err.javaClass.simpleName
                    _uiState.update {
                        it.copy(
                            syncState = SyncState.Error(
                                message = reason,
                                activeResult = previous
                            )
                        )
                    }
                }
            )
        }
    }

    fun setClockFaceStyle(style: ClockFaceStyle) {
        viewModelScope.launch { preferencesRepository.setClockFaceStyle(style) }
    }

    fun setUse24HourFormat(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUse24HourFormat(enabled) }
    }

    fun setShowMilliseconds(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowMilliseconds(enabled) }
    }

    fun setShowUtcReference(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowUtcReference(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setKeepScreenOn(enabled) }
    }

    fun setTickSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setTickSoundEnabled(enabled) }
    }

    fun setSelectedServer(option: NtpServerOption) {
        viewModelScope.launch { preferencesRepository.setSelectedServer(option) }
    }

    companion object {
        private const val AUTO_RESYNC_INTERVAL_MS = 15L * 60L * 1000L
    }
}
