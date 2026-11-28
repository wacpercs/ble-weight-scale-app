package ru.icasi.weighttracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.data.repository.WeightRepository
import ru.icasi.weighttracker.domain.model.TimePeriod
import ru.icasi.weighttracker.domain.model.UserProfile
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightStatistics
import ru.icasi.weighttracker.domain.usecase.WeightStatisticsCalculator

data class HistoryUiState(
    val profile: UserProfile = UserProfile(),
    val selectedPeriod: TimePeriod = TimePeriod.MONTH_30,
    val filteredRecordsDesc: List<WeightRecord> = emptyList(),
    val chartRecordsAsc: List<WeightRecord> = emptyList(),
    val statistics: WeightStatistics = WeightStatistics()
)

/**
 * ViewModel экрана аналитики: фильтрация по периодам, данные для графика и управление историей.
 */
class HistoryViewModel(
    private val repository: WeightRepository
) : ViewModel() {

    private val selectedPeriod = MutableStateFlow(TimePeriod.MONTH_30)
    private var lastDeletedRecord: WeightRecord? = null

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeProfile(),
        repository.observeWeightRecords(),
        selectedPeriod
    ) { profile, allRecords, period ->
        val cutoffMs = period.cutoffEpochMs(System.currentTimeMillis())
        val filteredDesc = if (cutoffMs == null) {
            allRecords
        } else {
            allRecords.filter { it.timestampEpochMs >= cutoffMs }
        }
        val chartAsc = filteredDesc.sortedBy { it.timestampEpochMs }
        val stats = WeightStatisticsCalculator.calculate(chartAsc, profile.targetWeightKg)

        HistoryUiState(
            profile = profile,
            selectedPeriod = period,
            filteredRecordsDesc = filteredDesc,
            chartRecordsAsc = chartAsc,
            statistics = stats
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = HistoryUiState()
    )

    fun selectPeriod(period: TimePeriod) {
        selectedPeriod.value = period
    }

    fun updateNote(recordId: Long, note: String) {
        viewModelScope.launch {
            repository.updateNote(recordId, note)
        }
    }

    fun deleteRecord(record: WeightRecord) {
        lastDeletedRecord = record
        viewModelScope.launch {
            repository.deleteRecord(record.id)
        }
    }

    fun undoLastDelete() {
        val record = lastDeletedRecord ?: return
        lastDeletedRecord = null
        viewModelScope.launch {
            repository.restoreRecord(record.copy(id = 0L))
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
