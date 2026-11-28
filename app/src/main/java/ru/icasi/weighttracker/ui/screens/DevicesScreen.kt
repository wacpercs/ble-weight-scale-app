package ru.icasi.weighttracker.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.icasi.weighttracker.domain.model.ConnectionState
import ru.icasi.weighttracker.domain.model.DiscoveredScaleDevice
import ru.icasi.weighttracker.domain.model.ScaleDevice
import ru.icasi.weighttracker.ui.components.formatFullDateTime
import ru.icasi.weighttracker.ui.viewmodel.DevicesUiState
import ru.icasi.weighttracker.ui.viewmodel.DevicesViewModel

private data class DevicesScreenActions(
    val onStartDemo: () -> Unit,
    val onRequestPermissions: () -> Unit,
    val onEnableBluetooth: () -> Unit,
    val onStartScan: () -> Unit,
    val onStopScan: () -> Unit,
    val onRefreshPaired: () -> Unit,
    val onToggleFilter: (Boolean) -> Unit,
    val onClearError: () -> Unit,
    val onConnectDiscovered: (DiscoveredScaleDevice) -> Unit,
    val onConnectSaved: (ScaleDevice) -> Unit
)

@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onWeighInStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val requiredPermissions = remember { requiredBluetoothPermissions() }
    var permissionsGranted by remember {
        mutableStateOf(hasAllPermissions(context, requiredPermissions))
    }

    LaunchedEffect(permissionsGranted) {
        if (permissionsGranted) {
            viewModel.refreshBluetoothState()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it } && hasAllPermissions(context, requiredPermissions)
        if (permissionsGranted) {
            viewModel.refreshBluetoothState()
            viewModel.startScan()
        }
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshBluetoothState() }

    val actions = DevicesScreenActions(
        onStartDemo = {
            viewModel.startDemoWeighIn()
            onWeighInStarted()
        },
        onRequestPermissions = { permissionLauncher.launch(requiredPermissions) },
        onEnableBluetooth = { enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
        onStartScan = viewModel::startScan,
        onStopScan = viewModel::stopScan,
        onRefreshPaired = viewModel::refreshBluetoothState,
        onToggleFilter = viewModel::toggleFilterOnlySupported,
        onClearError = viewModel::clearError,
        onConnectDiscovered = { device ->
            viewModel.connectToDiscovered(device)
            onWeighInStarted()
        },
        onConnectSaved = { saved ->
            viewModel.connectToSaved(saved)
            onWeighInStarted()
        }
    )

    DevicesListContent(
        state = state,
        permissionsGranted = permissionsGranted,
        actions = actions,
        modifier = modifier
    )
}

@Composable
private fun DevicesListContent(
    state: DevicesUiState,
    permissionsGranted: Boolean,
    actions: DevicesScreenActions,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SimulatorBannerCard(onStartDemo = actions.onStartDemo) }
        item {
            BleControlsCard(
                state = state,
                permissionsGranted = permissionsGranted,
                actions = actions
            )
        }
        if (state.pairedClassicDevices.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Сопряжённые (Bluetooth SPP / ПВ-26К)", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = actions.onRefreshPaired) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить сопряжённые")
                    }
                }
            }
            items(state.pairedClassicDevices, key = { "spp_${it.macAddress}" }) { device ->
                DiscoveredDeviceRow(device = device, onConnect = { actions.onConnectDiscovered(device) })
            }
        }
        if (state.discoveredDevices.isNotEmpty()) {
            item { Text("Найденные BLE-устройства", style = MaterialTheme.typography.titleMedium) }
            items(state.discoveredDevices, key = { it.macAddress }) { device ->
                DiscoveredDeviceRow(device = device, onConnect = { actions.onConnectDiscovered(device) })
            }
        }
        if (state.savedDevices.isNotEmpty()) {
            item { Text("Ранее использованные весы", style = MaterialTheme.typography.titleMedium) }
            items(state.savedDevices, key = { it.macAddress }) { saved ->
                SavedDeviceRow(device = saved, onConnect = { actions.onConnectSaved(saved) })
            }
        }
    }
}

@Composable
private fun SimulatorBannerCard(onStartDemo: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Memory, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("ИЦ АСИ ПВ-26К (Демо-симулятор)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Имитация протокола ПВ-26К (Брутто/Тара/Нетто, заряд, индикаторы и команды " +
                    "MSV?;, SET_ZERO;, SET_TARE;, SET_HOLD;).",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onStartDemo) {
                Text("Подключить и взвеситься")
            }
        }
    }
}

@Composable
private fun BleControlsCard(
    state: DevicesUiState,
    permissionsGranted: Boolean,
    actions: DevicesScreenActions
) {
    val isScanning = state.connectionState is ConnectionState.Scanning
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Bluetooth-подключение (BLE и Classic SPP)", style = MaterialTheme.typography.titleMedium)
            }

            when {
                !state.bluetoothSupported -> Text(
                    "На данном устройстве отсутствует модуль Bluetooth. Используйте симулятор выше.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                !permissionsGranted -> {
                    Text(
                        "Для поиска и подключения весов требуются разрешения Bluetooth.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = actions.onRequestPermissions) { Text("Выдать разрешения") }
                }

                !state.bluetoothEnabled -> {
                    Text("Адаптер Bluetooth выключен.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = actions.onEnableBluetooth) { Text("Включить Bluetooth") }
                }

                else -> ScanButtonsRow(
                    isScanning = isScanning,
                    onlySupported = state.showOnlySupportedScales,
                    onStartScan = actions.onStartScan,
                    onStopScan = actions.onStopScan,
                    onToggleFilter = actions.onToggleFilter
                )
            }

            if (isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            val err = state.connectionState as? ConnectionState.Error
            if (err != null) {
                Text(err.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = actions.onClearError) { Text("Понятно") }
            }
        }
    }
}

@Composable
private fun ScanButtonsRow(
    isScanning: Boolean,
    onlySupported: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onToggleFilter: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isScanning) {
            OutlinedButton(onClick = onStopScan) { Text("Остановить") }
        } else {
            Button(onClick = onStartScan) {
                Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Сканировать BLE")
            }
        }
        FilterChip(
            selected = onlySupported,
            onClick = { onToggleFilter(!onlySupported) },
            label = { Text("Только весы") }
        )
    }
}

@Composable
private fun DiscoveredDeviceRow(
    device: DiscoveredScaleDevice,
    onConnect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                val rssiPart = if (device.rssi != 0) " · ${device.rssi} дБм" else ""
                Text(
                    text = "${device.macAddress} · ${device.protocolType.displayLabel}$rssiPart",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onConnect) { Text("Выбрать") }
        }
    }
}

@Composable
private fun SavedDeviceRow(
    device: ScaleDevice,
    onConnect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${device.protocolType.displayLabel} · ${formatFullDateTime(device.lastConnectedAtEpochMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onConnect) { Text("Подключить") }
        }
    }
}

private fun requiredBluetoothPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    }

private fun hasAllPermissions(context: Context, permissions: Array<String>): Boolean =
    permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
