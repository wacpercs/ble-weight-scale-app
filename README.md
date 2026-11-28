# ВесыТрекер (`ble-weight-scale-app`)

Мобильное Android-приложение для подключения к напольным электронным Bluetooth-весам и весовым терминалам (включая протокол **ПВ-26К**), фиксации результатов взвешивания, локального хранения истории и визуализации динамики изменения массы тела.

Проект выполнен в рамках производственной практики по профессиональному модулю **ПМ.03 «Ревьюирование программных модулей»** (КузГТУ, специальность 09.02.07 «Информационные системы и программирование», база практики — ООО «ИЦ «АСИ»).

---

## Основные возможности

- **Подключение к весам и терминалам ПВ-26К (BLE и Bluetooth Classic)**:
  - **Bluetooth Classic SPP (`RFCOMM 00001101`)** для сопряжённых весовых терминалов **ПВ-26К** (`AndroidClassicSppManager`).
  - **BLE UART** (`Nordic UART Service 6E400001-...`, прозрачный мост `HM-10 FFE0/FFE1` и fallback на кастомный Notify + Write сервис) для беспроводных адаптеров ПВ-26К.
  - Стандартные профили **Bluetooth SIG BLE GATT**:
    - **Weight Scale Service (`0x181D`)** / характеристика `Weight Measurement` (`0x2A9D`);
    - **Body Composition Service (`0x181B`)** / характеристика `Body Composition Measurement` (`0x2A9C`).
  - Автоматическая запись стабилизированного результата взвешивания (`ScaleAutoRecorder`; для ПВ-26К записывается вес **нетто `N`** при `isStabilized && !isOverload && weightKg >= 5.0`).
- **Протокол обмена и команды терминала ПВ-26К (`Pv26kProtocolCodec`)**:
  - Потоковая склейка фрагментированных кадров (`Pv26kFrameBuffer`) и разбор ASCII-пакетов формата:
    `G=+000.00,T=+000.00,N=+000.00,B=+000100,o,z,t,h,s;$0D$0A`
  - Отображение телеметрии в реальном времени на главном экране: **Брутто (`G`)**, **Тара (`T`)**, **Нетто (`N`)**, **заряд аккумулятора (`B%`)** и индикаторы **НОЛЬ (`Z`)**, **ТАРА (`T`)**, **HOLD (`H`)**, **ПЕРЕГРУЗ (`O`)**, **СТАБ (`S`)**.
  - Поддержка терминальных команд управления: `MSV?;`, `SET_ZERO;`, `SET_TARE;`, `SET_HOLD;` и `PWR_OFF;` (с подтверждением выключения), а также переключатели **Автоопрос `MSV?;` (500 мс)** и завершения строк **`CR+LF`**.
- **Встроенный симулятор ПВ-26К (`ИЦ АСИ ПВ-26К (Демо)`) и ручной ввод**:
  - Эмулирует генерацию реальных ASCII-кадров ПВ-26К и выполнение всех 5 команд управления без подключения физического оборудования.
- **Отслеживание веса и аналитика**:
  - Интерактивный линейный график динамики веса на **Jetpack Compose `Canvas`** с градиентной заливкой, пунктирной линией целевого веса и выбором точки касанием.
  - Фильтрация по периодам: `7 дней`, `30 дней`, `90 дней`, `Всё время`.
  - Сводная статистика: минимум, максимум, средний вес, дельта за период и к предыдущему измерению, остаток до цели, расчёт **ИМТ** по классификации ВОЗ.
- **История и экспорт**:
  - Журнал взвешиваний с заметками, удалением с отменой (`Undo`), переключением единиц (`кг` / `lb`), генератором тестовых данных за 30 дней и экспортом в CSV (UTF-8 с BOM).

---

## Технологический стек

- **Язык**: Kotlin (`2.3.20`)
- **UI**: Jetpack Compose + Material Design 3 + Navigation Compose + Compose `Canvas`
- **Архитектура**: MVVM + Repository + Data Sources (`StateFlow` / `Flow` / Coroutines)
- **База данных**: Room (`2.8.5`, SQLite) + KSP (`2.3.6`)
- **Сборка**: Gradle `9.1.0`, Android Gradle Plugin `9.0.1`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`
- **Контроль качества (ПМ.03)**: JUnit 4 (24 модульных теста), `kotlinx-coroutines-test`, Android Lint (0 ошибок), Detekt (`2.0.0-alpha.6`, 0 замечаний)

---

## Структура проекта

```text
app/src/main/java/ru/icasi/weighttracker/
├── domain/
│   ├── model/         # WeightRecord, UserProfile, ConnectionState, Pv26kTelemetry, ScaleCommand
│   └── usecase/       # BmiCalculator, WeightStatisticsCalculator
├── data/
│   ├── ble/           # BleConstants, Pv26kProtocolCodec, AndroidBleScaleManager,
│   │                  # AndroidClassicSppManager, ScalePacketParser, SimulatedScaleManager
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

# Запуск модульных тестов (24 unit-теста)
.\gradlew.bat testDebugUnitTest

# Статический анализ кода (Android Lint и Detekt)
.\gradlew.bat lintDebug detekt
```
