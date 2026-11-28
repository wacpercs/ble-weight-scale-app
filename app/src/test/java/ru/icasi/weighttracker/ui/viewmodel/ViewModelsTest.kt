@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package ru.icasi.weighttracker.ui.viewmodel

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.icasi.weighttracker.domain.model.ScaleCommand
import ru.icasi.weighttracker.domain.model.TimePeriod
import ru.icasi.weighttracker.domain.model.WeightUnit
import ru.icasi.weighttracker.testutil.FakeScaleConnectionManager
import ru.icasi.weighttracker.testutil.MainDispatcherRule
import ru.icasi.weighttracker.testutil.createTestRepository

class ViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `dashboard viewmodel converts manual pounds input to kilograms`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        repo.ensureDefaultProfile()
        val fakeBle = FakeScaleConnectionManager()
        val vm = DashboardViewModel(repo, fakeBle)

        val collectJob = backgroundScope.launch { vm.uiState.collect { } }
        repo.saveProfile(vm.uiState.value.profile.copy(unit = WeightUnit.LB))

        vm.addManualWeight(inputValue = 165.3467f, note = "В фунтах")

        val records = repo.getAllRecordsOnce()
        assertEquals(1, records.size)
        assertEquals(75.0f, records.first().weightKg, 0.1f)
        collectJob.cancel()
    }

    @Test
    fun `history viewmodel filters by period and supports undo delete`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        val now = System.currentTimeMillis()
        repo.saveManualMeasurement(80.0f, "Старый", timestampEpochMs = now - 40L * 86_400_000L)
        repo.saveManualMeasurement(76.0f, "Недавний", timestampEpochMs = now - 2L * 86_400_000L)

        val vm = HistoryViewModel(repo)
        val collectJob = backgroundScope.launch { vm.uiState.collect { } }

        vm.selectPeriod(TimePeriod.WEEK_7)
        val weekState = vm.uiState.first { it.selectedPeriod == TimePeriod.WEEK_7 }
        assertEquals(1, weekState.filteredRecordsDesc.size)

        vm.selectPeriod(TimePeriod.ALL)
        val allState = vm.uiState.first { it.selectedPeriod == TimePeriod.ALL && it.filteredRecordsDesc.size == 2 }
        val toDelete = allState.filteredRecordsDesc.first()
        vm.deleteRecord(toDelete)
        assertEquals(1, repo.getAllRecordsOnce().size)

        vm.undoLastDelete()
        assertEquals(2, repo.getAllRecordsOnce().size)
        collectJob.cancel()
    }

    @Test
    fun `profile viewmodel clamps unrealistic height and updates unit`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        repo.ensureDefaultProfile()
        val vm = ProfileViewModel(repo)
        val collectJob = backgroundScope.launch { vm.uiState.collect { } }

        vm.saveProfileSettings(
            name = "Никитин Н.Д.",
            heightCm = 500f,
            targetWeightInCurrentUnit = 74f,
            unit = WeightUnit.KG
        )
        val updated = vm.uiState.first { it.profile.heightCm == 250f }
        assertEquals(250f, updated.profile.heightCm, 0.01f)
        assertEquals("Никитин Н.Д.", updated.profile.name)
        collectJob.cancel()
    }

    @Test
    fun `dashboard viewmodel forwards PV-26K commands and polling toggles`() = runTest(UnconfinedTestDispatcher()) {
        val repo = createTestRepository()
        repo.ensureDefaultProfile()
        val fakeBle = FakeScaleConnectionManager()
        val vm = DashboardViewModel(repo, fakeBle)
        val collectJob = backgroundScope.launch { vm.uiState.collect { } }

        vm.sendScaleCommand(ScaleCommand.REQUEST_WEIGHT)
        vm.sendScaleCommand(ScaleCommand.SET_TARE)
        vm.setAutoPollEnabled(true)
        vm.setAppendCrLfToCommands(true)

        val updated = vm.uiState.first { it.autoPollEnabled && it.appendCrLfToCommands }
        assertTrue(updated.autoPollEnabled)
        assertTrue(updated.appendCrLfToCommands)
        assertEquals(listOf(ScaleCommand.REQUEST_WEIGHT, ScaleCommand.SET_TARE), fakeBle.sentCommands)
        collectJob.cancel()
    }
}
