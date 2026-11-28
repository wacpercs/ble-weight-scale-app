package ru.icasi.weighttracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.data.ble.ScaleConnectionManager
import ru.icasi.weighttracker.data.repository.WeightRepository
import ru.icasi.weighttracker.domain.model.BmiResult
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.UserProfile
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightStatistics
import ru.icasi.weighttracker.domain.usecase.BmiCalculator
import ru.icasi.weighttracker.domain.usecase.WeightStatisticsCalculator

data class DashboardUiState(
    val profile: UserProfile = UserProfile(),
    val latestRecord: WeightRecord? = null,
    val recentRecords: List<WeightRecord> = emptyList(),
    val statistics: WeightStatistics = WeightStatistics(),
    val latestBmi: BmiResult? = null,
    val connectionState: ConnectionState = ConnectionState.Disconnected
)

/**
 * ViewModel главного экрана: отображение последнего веса, ИМТ, живого взвешивания и ручного ввода.
 */
class DashboardViewModel(
    private val repository: WeightRepository,
    private val connectionManager: ScaleConnectionManager
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.observeProfile(),
        repository.observeWeightRecords(),
        connectionManager.connectionState
    ) { profile, records, connectionState ->
        val latest = records.firstOrNull()
        val stats = WeightStatisticsCalculator.calculate(records, profile.targetWeightKg)
        val bmi = latest?.let { BmiCalculator.calculate(it.weightKg, profile.heightCm) }
        val previewAscending = records.take(PREVIEW_POINTS_LIMIT).sortedBy { it.timestampEpochMs }

        DashboardUiState(
            profile = profile,
            latestRecord = latest,
            recentRecords = previewAscending,
            statistics = stats,
            latestBmi = bmi,
            connectionState = connectionState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DashboardUiState()
    )

    fun startSimulatedWeighIn() {
        val referenceKg = uiState.value.latestRecord?.weightKg ?: uiState.value.profile.targetWeightKg
        connectionManager.startSimulatedWeighIn(referenceKg)
    }

    fun disconnectScale() {
        connectionManager.disconnect()
    }

    fun clearConnectionError() {
        connectionManager.clearError()
    }

    fun addManualWeight(inputValue: Float, note: String) {
        val unit = uiState.value.profile.unit
        val weightKg = unit.toKg(inputValue)
        if (weightKg !in MIN_MANUAL_KG..MAX_MANUAL_KG) return
        viewModelScope.launch {
            repository.saveManualMeasurement(
                weightKg = weightKg,
                note = note.trim()
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val PREVIEW_POINTS_LIMIT = 14
        const val MIN_MANUAL_KG = 5f
        const val MAX_MANUAL_KG = 350f
    }
}
