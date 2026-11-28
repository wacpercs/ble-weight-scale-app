package ru.icasi.weighttracker

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.icasi.weighttracker.data.ble.AndroidBleScaleManager
import ru.icasi.weighttracker.data.ble.AndroidClassicSppManager
import ru.icasi.weighttracker.data.ble.CompositeScaleConnectionManager
import ru.icasi.weighttracker.data.ble.ScaleConnectionManager
import ru.icasi.weighttracker.data.export.CsvExporter
import ru.icasi.weighttracker.data.local.AppDatabase
import ru.icasi.weighttracker.data.repository.ScaleAutoRecorder
import ru.icasi.weighttracker.data.repository.WeightRepository

/**
 * Контейнер зависимостей приложения (manual DI).
 */
class AppContainer(context: Context) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database = AppDatabase.getInstance(context)

    val repository: WeightRepository = WeightRepository(
        userProfileDao = database.userProfileDao(),
        scaleDeviceDao = database.scaleDeviceDao(),
        weightRecordDao = database.weightRecordDao()
    )

    val connectionManager: ScaleConnectionManager = CompositeScaleConnectionManager(
        bleManager = AndroidBleScaleManager(context),
        sppManager = AndroidClassicSppManager(context)
    )

    val csvExporter: CsvExporter = CsvExporter()

    val autoRecorder: ScaleAutoRecorder = ScaleAutoRecorder(
        connectionManager = connectionManager,
        repository = repository,
        scope = appScope
    )

    init {
        appScope.launch {
            repository.ensureDefaultProfile()
        }
        autoRecorder.start()
    }
}

/**
 * Класс Application, инициализирующий граф зависимостей приложения.
 */
class WeightTrackerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
