# ВесыТрекер (`ble-weight-scale-app`)

Мобильное Android-приложение для подключения к напольным электронным Bluetooth-весам (BLE), фиксации результатов взвешивания, локального хранения истории и визуализации динамики изменения массы тела.

Проект выполнен в рамках производственной практики по профессиональному модулю **ПМ.03 «Ревьюирование программных модулей»** (КузГТУ, специальность 09.02.07 «Информационные системы и программирование», база практики — ООО «ИЦ «АСИ»).

---

## Основные возможности

- **Подключение к напольным BLE-весам**:
  - Сканирование BLE-устройств поблизости (с фильтром поддерживаемых весов и отображением RSSI).
  - Подключение по `BluetoothGatt` и подписка на стандартные профили Bluetooth SIG:
    - **Weight Scale Service (`0x181D`)** / характеристика `Weight Measurement` (`0x2A9D`);
    - **Body Composition Service (`0x181B`)** / характеристика `Body Composition Measurement` (`0x2A9C`).
  - Расширяемая архитектура парсеров (`ScalePacketParser`) для добавления проприетарных протоколов конкретных моделей весов.
  - Автоматическая запись стабилизированного результата взвешивания (`ScaleAutoRecorder`) с защитой от дублирования повторных пакетов.
- **Встроенный симулятор весов (Демо-весы BLE) и ручной ввод**:
  - Позволяет полностью протестировать процесс подключения, стабилизации показаний и сохранения результата без физических весов (в том числе на эмуляторе).
- **Отслеживание веса и аналитика**:
  - Интерактивный линейный график динамики веса на **Jetpack Compose `Canvas`** с градиентной заливкой, пунктирной линией целевого веса и выбором точки касанием.
  - Фильтрация по периодам: `7 дней`, `30 дней`, `90 дней`, `Всё время`.
  - Сводная статистика: минимум, максимум, средний вес, дельта за период и к предыдущему измерению, остаток до цели.
  - Расчёт ИМТ (индекса массы тела) по классификации ВОЗ на основе роста из профиля.
- **История и экспорт**:
  - Журнал взвешиваний с заметками и удалением с поддержкой отмены (`Undo`).
  - Настройка единиц отображения (`кг` / `lb`).
  - Экспорт истории в CSV (UTF-8 с BOM для корректного открытия в Excel) через Storage Access Framework.
  - Генератор демонстрационного набора данных за 30 дней для тестирования.

---

## Технологический стек

- **Язык**: Kotlin (`2.3.20`)
- **UI**: Jetpack Compose + Material Design 3 + Navigation Compose + Compose `Canvas`
- **Архитектура**: MVVM + Repository + Data Sources (`StateFlow` / `Flow` / Coroutines)
- **База данных**: Room (`2.8.5`, SQLite) + KSP (`2.3.6`)
- **Сборка**: Gradle `9.1.0`, Android Gradle Plugin `9.0.1`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`
- **Контроль качества (ПМ.03)**: JUnit 4, `kotlinx-coroutines-test`, Android Lint, Detekt (`2.0.0-alpha.6`)

---

## Структура проекта

```text
app/src/main/java/ru/icasi/weighttracker/
├── domain/
│   ├── model/         # Доменные модели (WeightRecord, UserProfile, ConnectionState и др.)
│   └── usecase/       # BmiCalculator, WeightStatisticsCalculator
├── data/
│   ├── ble/           # BleConstants, ScalePacketParser, AndroidBleScaleManager, SimulatedScaleManager
│   ├── local/         # Room AppDatabase, Entities, Daos, Mappers
│   ├── export/        # CsvExporter
│   └── repository/    # WeightRepository, ScaleAutoRecorder
├── ui/
│   ├── components/    # WeightChart (Canvas), диалоги и форматтеры
│   ├── screens/       # DashboardScreen, DevicesScreen, HistoryChartScreen, ProfileScreen
│   ├── viewmodel/     # ViewModel экранов и AppViewModelFactory
│   └── theme/         # Материальная тема (светлая / тёмная)
├── WeightTrackerApplication.kt  # AppContainer и класс Application
└── MainActivity.kt
```

---

## Сборка и проверка качества

> Требуется JDK 17+ (рекомендуется встроенный JBR Android Studio) и Android SDK.

```powershell
# Сборка debug APK
.\gradlew.bat assembleDebug

# Запуск модульных тестов (15 unit-тестов)
.\gradlew.bat testDebugUnitTest

# Статический анализ кода (Android Lint и Detekt)
.\gradlew.bat lintDebug detekt
```
