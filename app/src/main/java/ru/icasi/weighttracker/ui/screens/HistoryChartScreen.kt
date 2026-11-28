package ru.icasi.weighttracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.icasi.weighttracker.domain.model.TimePeriod
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightStatistics
import ru.icasi.weighttracker.domain.model.WeightUnit
import ru.icasi.weighttracker.ui.components.NoteEditDialog
import ru.icasi.weighttracker.ui.components.WeightChart
import ru.icasi.weighttracker.ui.components.formatFullDateTime
import ru.icasi.weighttracker.ui.components.formatSignedDelta
import ru.icasi.weighttracker.ui.components.formatWeight
import ru.icasi.weighttracker.ui.viewmodel.HistoryViewModel
import java.util.Locale

@Composable
fun HistoryChartScreen(
    viewModel: HistoryViewModel,
    onShowUndoDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var recordToEditNote by remember { mutableStateOf<WeightRecord?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PeriodSelectorRow(
                selected = state.selectedPeriod,
                onSelect = viewModel::selectPeriod
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("График изменения веса", style = MaterialTheme.typography.titleMedium)
                    WeightChart(
                        recordsAsc = state.chartRecordsAsc,
                        unit = state.profile.unit,
                        targetWeightKg = state.profile.targetWeightKg,
                        chartHeight = 230.dp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (state.statistics.recordCount > 0) {
            item {
                StatisticsSummaryGrid(
                    stats = state.statistics,
                    unit = state.profile.unit
                )
            }
        }

        item {
            Text(
                text = "Журнал взвешиваний (${state.filteredRecordsDesc.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(state.filteredRecordsDesc, key = { it.id }) { record ->
            HistoryRecordItem(
                record = record,
                unit = state.profile.unit,
                onEditNote = { recordToEditNote = record },
                onDelete = {
                    viewModel.deleteRecord(record)
                    onShowUndoDelete()
                }
            )
        }
    }

    recordToEditNote?.let { target ->
        NoteEditDialog(
            initialNote = target.note,
            onDismiss = { recordToEditNote = null },
            onSave = { updated -> viewModel.updateNote(target.id, updated) }
        )
    }
}

@Composable
private fun PeriodSelectorRow(
    selected: TimePeriod,
    onSelect: (TimePeriod) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (period in TimePeriod.entries) {
            FilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(period.label) }
            )
        }
    }
}

@Composable
private fun StatisticsSummaryGrid(
    stats: WeightStatistics,
    unit: WeightUnit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTile(
                label = "Минимум",
                value = stats.minWeightKg?.let { formatWeight(it, unit) } ?: "—",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Максимум",
                value = stats.maxWeightKg?.let { formatWeight(it, unit) } ?: "—",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTile(
                label = "Средний вес",
                value = stats.averageWeightKg?.let { formatWeight(it, unit) } ?: "—",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "За период",
                value = stats.deltaOverPeriodKg?.let { formatSignedDelta(it, unit) } ?: "—",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun HistoryRecordItem(
    record: WeightRecord,
    unit: WeightUnit,
    onEditNote: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatWeight(record.weightKg, unit),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    record.bmi?.let { bmiVal ->
                        Text(
                            text = String.format(Locale.getDefault(), "ИМТ %.1f", bmiVal),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "${formatFullDateTime(record.timestampEpochMs)} · ${record.source.displayLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (record.note.isNotBlank()) {
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onEditNote) {
                Icon(Icons.Default.EditNote, contentDescription = "Редактировать заметку")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить запись")
            }
        }
    }
}
