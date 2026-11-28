package ru.icasi.weighttracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.data.export.CsvExporter
import ru.icasi.weighttracker.data.repository.WeightRepository
import ru.icasi.weighttracker.domain.model.UserProfile
import ru.icasi.weighttracker.domain.model.WeightUnit
import java.io.OutputStream

data class ProfileUiState(
    val profile: UserProfile = UserProfile(),
    val totalRecordsCount: Int = 0
)

/**
 * ViewModel экрана настроек профиля, единиц измерения, экспорта CSV и тестовых данных.
 */
class ProfileViewModel(
    private val repository: WeightRepository,
    private val csvExporter: CsvExporter = CsvExporter()
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        repository.observeProfile(),
        repository.observeWeightRecords()
    ) { profile, records ->
        ProfileUiState(
            profile = profile,
            totalRecordsCount = records.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ProfileUiState()
    )

    fun saveProfileSettings(
        name: String,
        heightCm: Float,
        targetWeightInCurrentUnit: Float,
        unit: WeightUnit
    ) {
        val sanitizedHeight = heightCm.coerceIn(MIN_HEIGHT_CM, MAX_HEIGHT_CM)
        val targetKg = unit.toKg(targetWeightInCurrentUnit).coerceIn(MIN_TARGET_KG, MAX_TARGET_KG)
        val cleanName = name.trim().ifEmpty { "Пользователь" }
        viewModelScope.launch {
            repository.saveProfile(
                uiState.value.profile.copy(
                    name = cleanName,
                    heightCm = sanitizedHeight,
                    targetWeightKg = targetKg,
                    unit = unit
                )
            )
        }
    }

    fun updateUnit(unit: WeightUnit) {
        val current = uiState.value.profile
        if (current.unit == unit) return
        viewModelScope.launch {
            repository.saveProfile(current.copy(unit = unit))
        }
    }

    fun seedTestDataset() {
        viewModelScope.launch {
            repository.seedDemoDataset()
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllRecords()
        }
    }

    suspend fun exportCsvToStream(outputStream: OutputStream): Int {
        val records = repository.getAllRecordsOnce()
        csvExporter.writeToStream(records, outputStream)
        return records.size
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MIN_HEIGHT_CM = 80f
        const val MAX_HEIGHT_CM = 250f
        const val MIN_TARGET_KG = 20f
        const val MAX_TARGET_KG = 250f
    }
}
