# Аудит «Стопохода»: из эксперимента в продукт

Дата: ревизия кода `app/src` (26 файлов Kotlin, ~2 300 строк, 20 unit-тестов).
Уровень: прототип с хорошими зачатками, **не готов к публикации в Play**.
Обозначения: 🔴 P0 — блокер релиза, 🟠 P1 — обязательно до продукта, 🟡 P2 — улучшение.

## 1. Резюме

| Область | Оценка | Комментарий |
|---|---|---|
| Архитектура | 5/10 | Слои намечены (`data` / `sensor` / `service` / `ui`), но связаны через `Application`-сервис-локатор, логика размазана между `Service`, `ViewModel` и composable-ами |
| Язык Kotlin | 7/10 | Идиоматичный Kotlin, чистые функции, `data class`, `when` по enum; мешают `lateinit`, `runCatching`-глушилки, строки вместо типов, магические числа |
| Паттерны | 5/10 | Репозиторий и MVVM есть формально; отсутствуют Strategy (источники шагов), UDF/UiState, DI, Mapper, UseCase |
| Оптимизация | 4/10 | Работа с датчиками и запись настроек идут в main thread; тяжёлая инициализация в `Application.onCreate`; `NumberFormat` не потокобезопасен; R8/resource shrinking выключены |
| Android best practices | 4/10 | Нет `string resources`/локализации/плюралов, нет UI для отказов в разрешениях, `targetSdk 34`, нет CI, lint, instrumented/UI-тестов, baseline profile |

**Что уже хорошо** (не потерять при рефакторинге):

- чистая, тестируемая арифметика шагов: `data/StepCounter.kt` + `sensor/AccelerometerStepDetector.kt` без Android-зависимостей;
- осмысленные юнит-тесты на граничные случаи (ребут, смена суток, мусорный скачок, гистерезис);
- version catalog (`gradle/libs.versions.toml`), Compose BOM, `collectAsStateWithLifecycle`, edge-to-edge;
- честная документация ограничений в README;
- аккуратный `AccelerometerStepDetector` без аллокаций в горячем пути.

---

## 2. Критические дефекты (P0)

| # | Проблема | Где |
|---|---|---|
| P0-1 | `targetSdk 34` — Play не примет новые сборки/обновления (требуется 35) | `app/build.gradle.kts:20` |
| P0-2 | Release без R8 и shrinking, `versionCode = 1` вручную, отдаётся APK вместо AAB | `app/build.gradle.kts:34-40` |
| P0-3 | Смена суток обрабатывается **только при следующем событии датчика**: если пользователь не ходил после полуночи, «Сегодня» показывает вчерашние шаги, а вчерашний день не попадает в историю | `StepRepository.applyUpdate`, `StepCounter.onRaw` |
| P0-4 | Обработка событий датчиков идёт в **main thread**, и на каждый шаг делается `prefs.edit().apply()` (+ иногда полная перезапись истории) | `registerListener(this, chosen, period)` без `Handler`, `StepRepository.applyUpdate` |
| P0-5 | Общий `NumberFormat` в глобальной переменной — класс не потокобезопасен, при вызове не из main thread возможны битые числа/исключения | `ui/Format.kt:12` |
| P0-6 | `BootReceiver` молча глотает исключение старта FGS (`runCatching`), разрешение `ACTIVITY_RECOGNITION` не проверяется → на Android 14 health-FGS без разрешения бросает `SecurityException`, и подсчёт тихо не работает | `service/BootReceiver.kt:14` |
| P0-7 | Нет UX отказа в разрешениях: нет обоснования, нет ссылки в настройки, нет индикатора «подсчёт выключен». Приложение выглядит рабочим, но шаги не считаются | `MainActivity.ensurePermissions` |
| P0-8 | Все тексты — 85 русских строк в коде (включая `StepSourceType.title/description` и `AppIcon.title` в слое данных). Нет `strings.xml`, плюралов («1 шагов»), локализации | весь проект |
| P0-9 | Сборка невоспроизводима: требуется JDK 17, но нигде не задан toolchain; на JDK 27 `./gradlew testDebugUnitTest` падает с `What went wrong: 27.0.1.1` | `app/build.gradle.kts`, `gradle/wrapper` |
| P0-10 | Нет ни одного теста на `StepsViewModel.report`, `StepRepository`, `SettingsRepository`, сервис; нет CI | `app/src/test` |

---

## 3. Архитектура

### 3.1. Текущая схема

```
MainActivity ──► MainScreen ──► 4 экрана ──► StepsViewModel ──┐
                      │                    (общий на всё app)  │
                      └──↘                                    ▼
                    StepCounterService ──────────► StopokhodApplication
                    (датчики + нотификация)          stepRepository
                    BootReceiver                     settingsRepository
```

Проблемы:

- 🔴 **A1. Сервис-локатор вместо DI.** `StopokhodApplication.stepRepository/settingsRepository` + `lateinit`, `application as StopokhodApplication` в `StepsViewModel:31` и `Service:56`. Любой тест/превью/второй процесс ломается, зависимости не подменяемы, порядок инициализации неявный.
- 🔴 **A2. Слой `data` — не слой.** `SettingsRepository` сам лезет в `PackageManager` (`AppIconManager.apply`), `DeviceCapabilities` работает с `SensorManager`, `StepSourceType`/`AppIcon` содержат UI-тексты. Нет границы «домен ↔ инфраструктура».
- 🟠 **A3. Сервис нарушает SRP:** выбор источника, конфигурация датчика, детектор, персистентность, нотификация, подписка на настройки — в одном классе на 220 строк. Нет Strategy/Sealed-абстракции источника.
- 🟠 **A4. Нет UDF/UiState.** Экраны собирают несколько `StateFlow` и считают бизнес-величины прямо в композиции: `TodayScreen:42-44` (`distanceKm`, `calories`, `progress`). Расчёт калорий — бизнес-правило, которое нельзя протестировать и которое пересчитывается на каждую рекомпозицию.
- 🟠 **A5. ViewModel как свалка:** pass-through геттеры репозиториев, форматирование (`label = formatWeekdayShort(...)` в `StepsViewModel:67` — UI-забота), доменный расчёт отчёта (`report()`), отладочный API `debugAddSteps` (едет в release APK). Нет `SavedStateHandle`, нет фабрики.
- 🟠 **A6. Один ViewModel на всё приложение** (`MainScreen:46`) — допустимо для MVP, но не даёт экранных состояний, событий (`sealed interface UiEvent`) и приводит к тому, что все экраны перерисовываются на любое изменение.
- 🟠 **A7. Навигация строками** (`Routes.TODAY`) вместо type-safe routes (Navigation 2.8 умеет `@Serializable`). Нет deep link'а из нотификации на конкретный экран.
- 🟠 **A8. `activeSource: StepSourceType` со значением `NONE` в двух смыслах** — «ещё не определён» и «датчиков нет». На старте UI успевает показать «Нет подходящего датчика». Нужен `Unknown`/`null`.
- 🟡 **A9. `String`-даты как ключи истории** (`Map<String, Int>`) вместо `Map<LocalDate, Int>`; UI получает карту из persisted-формата — утечка деталей хранения наружу. Плюс `LocalDate.now()` без `Clock` → непроверяемо и зависит от TZ.
- 🟡 **A10. Нет `domain`-модуля и границ видимости**: `internal` не используется, всё публично.
- 🟡 **A11. Инициализация в `Application.onCreate`:** загрузка prefs + `applyStoredIcon()` = 4 IPC в `PackageManager` на main thread при каждом запуске приложения. Достаточно делать это на `MY_PACKAGE_REPLACED`.
- 🟡 **A12. `allowBackup=true` без `dataExtractionRules`/`fullBackupContent`** — история и настройки бесконтрольно бэкапятся/восстанавливаются.

### 3.2. Целевая архитектура

```
:app                  MainActivity, Hilt, NavHost, permissions flow, Splash
:core:model           LocalDate-модели, value class Sensitivity/Steps/Goal, Clock
:core:data            Room (days/steps), DataStore Proto (settings), репозитории, мапперы
:core:sensor          SensorGateway (интерфейс), StepSource strategies, AccelerometerStepDetector
:core:tracking        Foreground service, notification, day-rollover scheduler
:core:designsystem    Theme, Typography, shapes, общие компоненты, иконки, previews
:feature:today|report|profile|settings   Screen + ViewModel + UiState + мапперы
```

Правила: `feature → core:{model,data,sensor,designsystem}`; `core:data → core:model`; `core:sensor → core:model`; `:app` — единственное место сборки графа. Тесты на `core:*` — чистые JVM.

Слои внутри фичи:

```
Sensor/DB/DataStore  →  Repository  →  UseCase (GetTodayUiState, GetReport)
        →  ViewModel (combine → UiState)  →  Composable (только рендер)
```

---

## 4. Язык Kotlin

| # | Замечание | Где | Как правильно |
|---|---|---|---|
| L1 🔴 | `lateinit` + проверка `::isInitialized` в сервисе и `Application` | `StepCounterService:44-46,165`, `StopokhodApplication:9` | `by lazy`, nullable с явной обработкой, либо конструктор/DI |
| L2 🔴 | `runCatching { }` без логирования и результата — немой отказ (старт сервиса, смена иконки) | `BootReceiver:14`, `AppIcon:44,53` | `Result` + `Log`/таймер + видимая пользователю ошибка |
| L3 🟠 | `Int` + `coerceIn` вместо типизированного значения; лимиты продублированы в репозитории и в UI (цель: 1_000..50_000 vs слайдер 1_000..30_000; вес: 30..200 vs 30..150) — уже разъехались | `SettingsRepository:34-47`, `SettingsScreen:65,88` | `@JvmInline value class Sensitivity private constructor(val value: Int)` + `init { require(...) }`, единый `SettingsSpec` как источник правды для диапазона и подписи |
| L4 🟠 | Магические числа в формулах и UI (`200f + 48f * s`, `2.4f - 0.016f * s`, `0.5f` в калориях, `steps = 57`) | `Sensitivity.kt`, `TodayScreen:43` | именованные константы с комментарием/ссылкой на источник + `steps` вычислять из шага диапазона |
| L5 🟠 | Float/Int смешаны: `maxDelta()` возвращает `Float`, `addSteps` берёт `.toInt()` | `StepRepository:48` | целочисленный `maxDelta`, типы домена — `Int` |
| L6 🟠 | UI-строки в enum'ах слоя данных | `StepSourceType`, `AppIcon` | `@StringRes titleRes/descRes` |
| L7 🟡 | `MediaPlayer`-подобные значения `tags`/`closedSteps` в `Update` — норм, но `StepCounter.State.lastRaw = -1f` как «нет значения» | `StepCounter:17` | `Float?` |
| L8 🟡 | Нет `explicitApi`, `allWarningsAsErrors`, `compilerOptions` (используется устаревший `kotlinOptions`) | `app/build.gradle.kts:56` | `compilerOptions { jvmTarget = JVM_17; allWarningsAsErrors = true }`, `-Xexplicit-api=strict` для `core:*` |
| L9 🟡 | `object` с чистыми функциями | `Sensitivity`, `AppIconManager` | ок для статeless-логики; для `Sensitivity` лучше value class + companion |
| L10 🟡 | `BuildConfig.DEBUG` используется в UI, а `debugAddSteps` живёт в release-коде | `TodayScreen:131`, `StepsViewModel:58` | отладочный код — в `src/debug/java` (флейвор/сорс-сет), в release его быть не должно |

В целом синтаксис и стиль Kotlin — современные (`entries`, `buildList`, trailing lambdas, `when` исчерпывающий, никаких `!!`, нет `GlobalScope`). Правки нужны не «про язык», а про типы, границы и обработку ошибок.

---

## 5. Паттерны проектирования

Сейчас присутствуют: Repository (`StepRepository`), Observer через `StateFlow`, MVVM (номинально), Service Locator (антипаттерн), Builder/Factory в нотификации и в `PendingIntent`.

Чего не хватает для продукта:

1. **Strategy — источники шагов.** Сейчас `when (sourceType)` размазан по `registerBestSource` и `onSensorChanged`. Нужно:
   ```kotlin
   interface StepSource {
       val type: StepSourceType
       fun attach(): Boolean
       fun detach()
       fun onEvent(event: SensorEvent): Int  // 0 — шагов нет
   }
   class StepCounterSource(...) : StepSource
   class StepDetectorSource(...) : StepSource
   class AccelerometerSource(...) : StepSource
   ```
   Выбор — `StepSourceFactory(capabilities, settings)`. `when` остаётся только в фабрике, сервис перестаёт знать про датчики.
2. **Gateway/Adapter** вокруг `SensorManager`, `PackageManager`, `SharedPreferences` — иначе стратегии не тестируются. (`SensorGateway` с 8 методами достаточно.)
3. **UDF + Immutable UiState**: `data class TodayUiState(steps, goal, progress, distanceKm, calories, source, trackingState)`, собранный через `combine(...)`. Composable получает один объект и не считает ничего.
4. **UseCase** для бизнес-расчётов (`CalculateMetrics`, `BuildReport`) — сейчас `report()` в VM, `calories` в UI; туда же тесты.
5. **Mapper**: `StepDayEntity (Room) ↔ DayStat (domain) ↔ DayStatUi`.
6. **Sealed-состояния вместо флагов**: `TrackingState = Idle | PermissionRequired | Running(source) | NoSensor | Error(cause)` — закрывает размытый `StepSourceType.NONE`.
7. **DI (Hilt)**: `@HiltAndroidApp`, `@HiltViewModel`, `@Singleton` репозитории, `@Binds` для gateway/clock. Альтернатива без кодогена — ручной `AppContainer` + `ViewModelProvider.Factory`, но Hilt лучше масштабируется.
8. **WorkManager** для периодических задач (закрытие суток, флаш буфера шагов) вместо «повезёт, если придёт событие датчика».
9. **State holder / remember**: `derivedStateOf` для производных значений в композиции.
10. **Builder** — уже есть (нотификация), оставить; **Singleton** — сделать через scope графа, а не через `lateinit` поля `Application`.

Антипаттерны, которые надо убрать: Service Locator, God Service, God ViewModel, логика в composable, «тихий» `runCatching`.

---

## 6. Оптимизация

### 6.1. Потоки и I/O — 🔴 главное узкое место

- **O1. Датчики в main thread.** `sensorManager.registerListener(this, sensor, period)` — колбэки идут в main looper. Для `TYPE_STEP_COUNTER` это редко (раз в минуту), но для акселерометра — 50 Гц: каждые 20 мс в главном потоке выполняется sqrt, фильтр + запись в SharedPreferences. На слабых устройствах это заметные пропуски кадров и ANR-риск при флаше истории. Решение: `HandlerThread("sensor")` + `registerListener(this, sensor, period, handler)`, шаг-логика и запись — там же; наружу только `StateFlow` (потокобезопасный).
- **O2. Запись на каждый шаг.** `prefs.edit()...apply()` + иногда `readHistory()`/`writeHistory()` (полная пересборка строки на 90 дней) на каждый шаг. Нужен буфер в памяти + флаш раз в 5–10 с и при `onDestroy` (и `commit` в `onDestroy`, а не `apply`), или Room/DataStore, которые сами сериализуют запись.
- **O3. Инициализация на старте.** `Application.onCreate` → чтение prefs, парсинг истории, 4 IPC в `PackageManager` (`applyStoredIcon`). Перенести `applyStoredIcon` на `MY_PACKAGE_REPLACED`, остальное — в `App Startup`/фоновый скоуп.
- **O4. `SystemClock` vs `Clock`:** сейчас `LocalDate.now()` вызывается в репозитории на каждое событие и в отчёте — переход через полночь между вызовами может дать несогласованные данные в рамках одного апдейта. Один `Clock` через DI + один `today` на операцию.

### 6.2. Память и CPU

- **O5. `NumberFormat` — не потокобезопасен** (P0-5). Замена: `ThreadLocal<NumberFormat>` или `android.icu.text.NumberFormat` (API 24+, потокобезопасный) или просто `NumberFormat.getIntegerInstance(locale).format(v)` (дешевле, чем кажется) с кэшем на поток.
- **O6. Hot path детектора — без аллокаций** ✅ сохранить; не добавлять сюда лямбды/`data class` на каждый сэмпл.
- **O7. Отчёт:** `report()` создаёт 30 `DayStat` + 30 `String`-лейблов на каждое изменение `history`/`steps`, при этом `label` в месячном списке не используется (`ReportScreen` для месяца берёт `formatDate(day.date)`), а `formatWeekdayShort` вызывается 30 раз зря. Считать лейбл на слой UI и только для недели.
- **O8. `ReportScreen` — 30 строк в `verticalScroll(Column)`**, все композитятся сразу, без `key`. Для истории 90/365 дней нужен `LazyColumn` + `key = { it.date }`; сейчас 30 — терпимо, но это потолок.
- **O9. Нотификация** пересоздаётся целиком (включая новый `PendingIntent`) каждые 30 с/100 шагов, при старте показывает `0 шагов` вместо значения из репозитория (`buildNotification(0)`), и `notify` идёт даже если текст не изменился. Нужны: начальное значение из репозитория, `setOnlyAlertOnce(true)`, обновление без пересоздания `PendingIntent`.
- **O10. Compose-стабильность:** `DayStat`, `Report`, `DeviceCapabilities` содержат непримитивы (`LocalDate`) и не помечены — Compose считает их нестабильными, `@Immutable`/`@Stable` + `ImmutableList`/`kotlinx.collections.immutable` для списков дадут реальный выигрыш на перерисовке графиков. В Kotlin 2.0 strong skipping включён по умолчанию — но аннотации всё равно нужны для корректных `equals`-пропусков и для будущих версий.
- **O11. `SettingSlider`** держит локальный стейт и `LaunchedEffect(value)` — ок, но `format` лямбда пересоздаётся на каждую рекомпозицию; вынести в `remember`/сделать `@Composable` параметром. Плюс изменение применяется только по `onValueChangeFinished` — при уходе с экрана во время драга значение теряется.

### 6.3. Размер и скорость сборки

- **O12. `isMinifyEnabled = false`, `isShrinkResources = false`** → APK 7 МБ, нет обфускации, не удаляются неиспользуемые ресурсы (в проекте лежат 40 PNG иконок в 5 плотностях). Включить R8 (`proguard-android-optimize.txt` уже подключён, но пустой `proguard-rules.pro`), resource shrinking, `android.enableR8.fullMode=true`.
- **O13. Нет `androidx.profileinstaller`/baseline profile** — Compose-приложению это даёт 20–30 % к скорости старта и меньше jank. Добавить `baselineprofile`-модуль + macrobenchmark.
- **O14. Нет AAB/сплитов** (`.aab` + `bundle { language/density/abi { enableSplit = true } }`), `versionCode` вручную.
- **O15. `dist/*.apk` (7 + 10 МБ) лежат в проекте** — артефакты сборки не должны быть в репозитории; `dist/` в `.gitignore`, раздача — через CI-артефакты/Play.

---

## 7. Android best practices / продуктовые пробелы

### 7.1. Разрешения и фоновая работа
- **B1 🔴** Нет `shouldShowRequestPermissionRationale`, нет баннера «разрешение отклонено», нет кнопки «Открыть настройки приложения», нет отписки «не спрашивать». Автозапрос на каждом `onCreate` после двух отказов ничего не делает, и пользователь не понимает, почему 0 шагов.
- **B2 🔴** Сервис не проверяет `ACTIVITY_RECOGNITION` перед `registerListener`: на части устройств датчик есть в `SensorManager`, но события не приходят без разрешения — UI при этом уверенно пишет «Аппаратный счётчик шагов».
- **B3 🟠** `BootReceiver` стартует health-FGS без проверки разрешения и без логирования ошибки (P0-6). На Android 14+ это `ForegroundServiceStartNotAllowedException`/`SecurityException`; поведение надо проверить и на targetSdk 35 (ограничения запуска FGS из `BOOT_COMPLETED`).
- **B4 🟠** Нет пользовательского «Стоп»/паузы подсчёта — для приложения, которое постоянно висит в статус-баре и слушает датчики, это требование здравого смысла (и ревью Play).
- **B5 🟠** Нет подсказки про агрессивные OEM-оптимизации батареи и Doze (акселерометр засыпает → пропуски), нет `setWakeMode`.
- **B6 🟡** `START_STICKY` без обработки `null` intent'а и без `stopForeground(STOP_FOREGROUND_REMOVE)` при остановке.

### 7.2. Ресурсы, локализация, тема
- **B7 🔴** 85 hardcoded строк; нужны `strings.xml`, `plurals` (`%d шаг/шага/шагов`), `stringResource`/`pluralStringResource`, `resConfigs`, и позже — другие языки. Сейчас даже `"Назад"`/`"Настройки"` в `contentDescription` зашиты.
- **B8 🟠** Тема: `android:Theme.Material.Light.NoActionBar` + `windowBackground = white` — в тёмной теме при старте белая вспышка, фон не следует `DayNight`. Нужен `Theme.Stopokhod` с `values-night`, `Theme.SplashScreen` (core-splashscreen), `windowSplashScreenBackground`.
- **B9 🟠** `dynamicColor` (Material You) не поддержан, `Typography`/`Shapes` не переопределены — все размеры задаются на месте (`fontSize = 48.sp` в `TodayScreen`).
- **B10 🟠** Нет monochrome-слоя адаптивной иконки (Android 13+) — README это признаёт; для продукта нужно.
- **B11 🟡** Нет `@Preview` ни одной composable, хотя `ui-tooling-preview` в зависимостях есть. Без превью/скриншот-тестов дизайн-ревью и рефакторинг UI вслепую.
- **B12 🟡** `contentDescription = null` для иконок таб-бара — допустимо (есть `label`), но графики (`WeeklyChart`, `DayRow`, `ProgressRing`) не имеют `semantics`/`contentDescription` и `testTag` → недоступны TalkBack и не тестируются.
- **B13 🟡** Нет `android:enableOnBackInvokedCallback` (предсказуемый back), нет `localeConfig`.

### 7.3. Данные
- **B14 🟠** История — строка `дд:шагов;...` в `SharedPreferences`, лимит 90 дней, полная перезапись при закрытии дня, битые записи молча теряются (`readHistory` → `emptyMap`). Для продукта: Room (`days(date TEXT PRIMARY KEY, steps INT)`) или DataStore Proto + версионирование схемы. Нет миграций настроек → любое переименование ключа обнулит пользовательские данные.
- **B15 🟠** Пропущенные дни: при выключенном телефоне/убитом приложении промежуточные дни не пишутся вообще, только последний активный. Нужна явная политика (заполнять 0 и/или помечать `isGap`).
- **B16 🟠** Шаги «до первого запуска за день» не восстанавливаются (README признаёт) — для продукта это Health Connect или `TYPE_STEP_COUNTER` + досчёт при первом событии; как минимум честный дисклеймер в UI, а не только в README.
- **B17 🟡** `resetToday()` не трогает `KEY_DAY` и историю: если день уже сменился, сброс затрёт вчерашний результат в истории нулём.
- **B18 🟡** Нет экспорта данных (CSV/Health Connect) и нет удаления данных — для health-приложения это ожидаемая функция и требование к приватности.

### 7.4. Качество и процесс
- **B19 🔴** Нет CI (`.github/workflows` отсутствует, проект вообще не под git в этой копии), нет `lint { abortOnError = true; warningsAsErrors = true }`, нет ktlint/detekt/spotless.
- **B20 🔴** Тестовое покрытие: 20 unit-тестов только на чистую логику. Нет тестов на репозитории (Robolectric), `report()`, `SettingsRepository`, `AppIconManager`, нет `androidTest`/Compose UI-тестов, нет screenshot-тестов (Roborazzi/Paparazzi), нет macrobenchmark.
- **B21 🟠** Нет crash-reporting/аналитики (Crashlytics/Sentry), нет privacy policy, нет Data Safety декларации для Play (health-данные), нет `CHANGELOG`/`LICENSE`/`CONTRIBUTING`.
- **B22 🟠** Нет `debug`-инструментов: StrictMode, LeakCanary, `--profile` инструкций.
- **B23 🟡** `keystore.properties` читается на этапе конфигурации; если файла нет, `storeFile` подставится, а пароли будут `null` → непонятная ошибка сборки. Нужно явное «подпись не настроена» или `signingConfig` только при наличии файла.
- **B24 🟡** `compileSdk/AGP/Kotlin/Compose BOM/navigation` отстают на год+; нужен `versions`-плагин и регулярный апдейт (Compose BOM 2024.09 → актуальный, AGP 8.5 → 8.7+, Gradle 8.7 → 8.9+).

---

## 8. План вывода в продукт

### Спринт 0 — «можно ставить на телефон» (1–2 недели)
1. Bump `targetSdk 35`, `compileSdk 35`, AGP/Gradle/Compose BOM, тулчейн JDK 17 (`jvmToolchain(17)`), зафиксировать версии.
2. Включить R8 + resource shrinking, `versionCode/versionName` из `version.properties`, собирать AAB, `.gitignore` для `dist/`.
3. Вынести все строки в `strings.xml` + `plurals`; `@StringRes` в enum'ах данных.
4. UI разрешений: rationale, состояние «отслеживание выключено», переход в настройки; проверка разрешения в сервисе; осмысленный `Result` вместо `runCatching` в `BootReceiver`/`AppIconManager`.
5. Починить смену суток (P0-3): закрывать день по `Clock`/`WorkManager`/при старте приложения, а не только по событию датчика.
6. Вынести обработку датчиков с main thread (HandlerThread) и буферизовать запись шагов.
7. Потокобезопасное форматирование, `@Immutable` на моделях.

### Спринт 1 — «данные не теряются» (2 недели)
8. Room для истории + DataStore Proto для настроек, миграции, `Map<LocalDate, Int>`.
9. `Sensitivity`/`Goal`/`Weight` как value class с валидацией, единый `SettingsSpec` (диапазон/шаг/подпись) — слайдеры и репозиторий читают из него.
10. `UiState` + `combine`, `UseCase` для расчётов (дистанция, калории, отчёт) + юнит-тесты на них.
11. `TrackingState` (sealed) вместо `StepSourceType.NONE`, честный индикатор в UI.
12. Кнопка «остановить подсчёт», политика пропущенных дней, `resetToday` без порчи истории.

### Спринт 2 — «архитектура» (2–3 недели)
13. Модули `:core:{model,data,sensor,tracking,designsystem}` + `:feature:*`, Hilt.
14. Strategy для источников шагов + `SensorGateway` → тесты стратегий без устройства.
15. Type-safe Navigation + deep link из нотификации.
16. Тема: DayNight, SplashScreen API, `Typography`/`Shapes`, dynamic color, monochrome-иконка.
17. `@Preview` для всех экранов, `LazyColumn` в отчёте, baseline profile + `profileinstaller`.

### Спринт 3 — «качество» (постоянно)
18. CI: `lint` + `detekt` + `ktlint` + `testDebugUnitTest` + `assembleRelease` на каждый PR, Kover с порогом.
19. Robolectric-тесты репозиториев, Compose UI-тесты, Roborazzi-скриншоты, macrobenchmark старта.
20. Crashlytics/Sentry, privacy policy, Data Safety, `CHANGELOG`, `SECURITY.md`.
21. Health Connect / экспорт CSV / удаление данных.

---

## 9. Definition of Done для «продуктового» состояния

- `./gradlew lint detekt testDebugUnitTest assembleRelease bundleRelease` зелёные в CI на JDK 17 из toolchain.
- 0 hardcoded строк, все размеры/цвета — из темы, все состояния — из `UiState`.
- Покрытие `core:data`, `core:sensor`, `core:model` ≥ 70 %, есть UI-тесты навигации и разрешений.
- `targetSdk` = актуальный, AAB < 4 МБ, R8 включён, baseline profile на месте.
- Никакой I/O и логики датчиков в main thread; StrictMode в debug не даёт нарушений.
- Пользователь видит: состояние разрешений, состояние трекинга, кнопку «стоп», ошибки — а не тишину.
- Данные: Room/DataStore с миграциями, восстановление после сбоя, отсутствие «дыр» в истории.
- Release-подпись не может «молча» собраться без ключа; секреты вне репозитория.

---

## 10. Быстрый список «поправить сегодня» (по 1–3 строки кода)

| Файл | Правка |
|---|---|
| `app/build.gradle.kts` | `targetSdk 35`, `isMinifyEnabled = true`, `isShrinkResources = true`, `jvmToolchain(17)`, `lint { abortOnError = true }` |
| `ui/Format.kt` | убрать общий `NumberFormat`, создать per-call/ThreadLocal |
| `service/StepCounterService.kt` | `registerListener(..., HandlerThread)`; `lateinit` → nullable/DI; проверка `ACTIVITY_RECOGNITION`; начальные шаги в нотификацию |
| `service/BootReceiver.kt` | убрать `runCatching`, проверять разрешение, логировать причину |
| `StopokhodApplication.kt` | `applyStoredIcon()` перенести на `MY_PACKAGE_REPLACED` |
| `data/SettingsRepository.kt` | `context.applicationContext.getSharedPreferences(...)`, диапазоны — из одного места |
| `ui/StepsViewModel.kt` | `report()` → UseCase; `label` — в UI; `debugAddSteps` — в `src/debug` |
| `ui/screens/TodayScreen.kt` | расчёты `distanceKm/calories/progress` → `UiState` |
| `ui/screens/ReportScreen.kt` | `Column+verticalScroll` → `LazyColumn` с `key` |
| `AndroidManifest.xml` | `dataExtractionRules`, `enableOnBackInvokedCallback`, `localeConfig` |

---

## 11. Статус после R5 (закрыто)

| Находка | Как закрыто |
|---|---|
| A12 `allowBackup` без правил | `dataExtractionRules` + `fullBackupContent`: только `stopokhod.db` и `datastore/settings.pb`; crash-отчёты и легаси-prefs исключены (R5.1) |
| L10 debug в main | Демо-панель, её строки и хук синтетических шагов вынесены в `feature/today/src/debug`; в `src/release` — no-op; `BuildConfig.DEBUG` из UI убран (R5.3) |
| B5 Doze/OEM | Подсказка в «Профиле» про энергосбережение и Doze (R5.3); `setWakeMode`/wake lock сознательно не добавлены — приложение не держит CPU в Doze, чтобы не жечь батарею |
| B16 шаги до первого запуска | Честный дисклеймер в «Сегодня» и «Профиле» (R5.3); восстановление задним числом без Health Connect невозможно |
| B18 экспорт/удаление | CSV-экспорт через SAF и «удалить все данные» с подтверждением: Room, DataStore, иконка, crash-отчёт, легаси-файлы (R5.1) |
| B21 политика/Play | `docs/PRIVACY.md` обновлён, `docs/play/*` (Data Safety, permissions, content rating, листинг en/ru), `CHANGELOG.md`; заполнение Play Console — вручную по чек-листу (R5.2) |
