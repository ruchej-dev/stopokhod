# План рефакторинга «Стопохода» → продуктовое состояние

Документ для разработчика (русский). Код, комментарии, KDoc, коммиты и ключи ресурсов — **только
по-английски**. Приложение поддерживает **два языка: английский и русский** (en — базовый
`values/`, ru — `values-ru/`). Основание: `docs/AUDIT.md` (идентификаторы находок P0-*, A*, L*,
O*, B* используются ниже для трассировки). Правила работы агента: `AGENTS.md`; профильные
скиллы: `.pi/skills/*`.

---

## 0. Прогресс (обновляется по мере выполнения)

| Задача | Статус | Примечание |
|---|---|---|
| R0.1 toolchain | ✅ | toolchain 17, Gradle 9.9.4 + checksum, foojay-resolver, daemon работает на JDK 27 |
| R0.2 SDK/тулчейн | ✅ | AGP 9.5.3 (встроенный Kotlin), Kotlin 2.5, Compose BOM 2026.12, `compileSdk 37.2`, `targetSdk 36`; матрица устройств API 26/36 перенесена в R4.2 |
| R0.3 release | ✅ | R8 + shrinkResources, AAB, `version.properties`, подпись с понятной ошибкой, `resConfigs` → `localeFilters`; APK 1.5 МБ вместо 9.9, AAB 3.3 МБ, 16 KB-выравнивание OK |
| R0.4 git/гигиена | ✅ | `git init`, `.gitignore` (build/, dist/, keystores), первый коммит |
| R0.5 статический анализ | ✅ | lint (0 errors, 38 в baseline), detekt 2.0 + baseline (5), ktlint + spotless, форматирование применено |
| R1.1 смена суток | ✅ | `Clock`, `StepCounter.onDayChange`, `syncDay` при старте/резюме/broadcast, защита `resetToday`; проверено на эмуляторе подменой дня |
| R1.2 потоки датчиков | ✅ | `HandlerThread`, буфер шагов (флеш 3 с / 100 шагов), debug-проверка «не main thread»; 19 шагов с синтетической ходьбы |
| R1.3 локализация | ✅ | en/ru, плюралы (ru one/few/many/other), `@StringRes` в enum, 0 кириллицы в Kotlin, `generateLocaleConfig` |
| R1.4 форматтеры | ✅ | локаль из `LocalConfiguration`, без общего `NumberFormat`, `DayStat` без `label` |
| R1.5 разрешения | ✅ | карточка «подсчёт выключен», однократный автозапрос, «открыть настройки» после отказа, проверка в сервисе и BootReceiver |
| R1.6 ошибки | ✅ | `Result` + английские логи для иконки/сервиса/истории, ошибка смены иконки видна в настройках |
| R2.1 Room для истории | ✅ | `steps_day(date TEXT PK, steps, updated_at)` + `meta`, `exportSchema` в `app/schemas`, retention 365 дн., однократный идемпотентный импорт старого `step_store.xml`, нули для пропущенных дней; 55 тестов (35 новых), проверено на эмуляторе на «грязной» установке |
| R2.2 DataStore для настроек | ✅ | `settings.proto` + `schema_version`, миграция из `SharedPreferences` ровно один раз, `updateData` вместо `apply()`; иконка — через `AppIconGateway` вне main thread, ошибка записи видна на экране; проверено на эмуляторе: импорт, удаление старого файла, идемпотентность, смена иконки |
| R2.3 типы и SettingsSpec | ✅ | `Goal`/`Weight`/`StepLength`/`Sensitivity` — value classes с приватным конструктором и `of()`; `SettingsSpec`/`NumberSetting` — единственный источник диапазона/шага/точности для слайдеров; `maxDelta()` целочисленный; проверено на эмуляторе (сетка 500 шагов, сохранение на диск) |
| R2.4 домен и мапперы | ✅ | `StepRepository.today`/`history` — `StepDay`/`List<StepDay>`, `Map<LocalDate, Int>` из домена убран; `StepDayEntity.toStepDay()`/`StepDay.toEntity()` — единственные мапперы (entity↔domain), `UserSettings` переехал в `domain`; UI-модели (`ReportBar`, `*UiState`) собираются в ui-мапперах; строковых дат вне `data/local` нет |
| R2.5 use cases и UiState | ✅ | `CalculateMetrics` (дистанция/калории/процент) и `BuildReport` (неделя/месяц/лучший день) — чистые, с тестами; 4 экрана → 4 `UiState` + 4 `ViewModel` (`ui/{today,report,profile,settings}`), `combine` + `stateIn(WhileSubscribed(5_000))`; арифметики в composable нет (проценты, доли столбиков, `monthMax` — в состоянии); `LocalDate.now()` из ViewModel убран; 117 тестов (17 новых) |
| R2.6 буферизация/идемпотентность | ✅ | единственная копия состояния — `MutableStateFlow<StepDay>` (`today`): зеркало `_todaySteps` и поля `day`/`steps` удалены; запись сравнивает снапшот с последней успешной и не переписывает неизменившееся; сбой записи возвращает закрытые дни в очередь; проверено: 5 обновлений подряд → одна запись с полной суммой, сбой → повтор без потери и без удвоения |
| R3.1 модульная структура | ✅ | `:core:{model,data,sensor,tracking,designsystem}` + `:feature:{today,report,profile,settings}`; общая конфигурация в корне; строки и ресурсы разнесены по модулям, `internal` на источниках данных; тесты по модулям (117) |
| R3.2 Hilt | ✅ | `@HiltAndroidApp` без полей, `@HiltViewModel` с конструкторной инъекцией, модули Hilt в `core`-модулях, `EntryPoint` для Application/Activity/Service/Receiver — ни одного `lateinit` и `application as`; выполнен перед R3.1 (см. ниже) |
| R3.3 Strategy источников | ✅ | `SensorGateway`/`SensorListener`, `StepSource` + 3 стратегии + `StepSourceFactory`, `StepOutput`; `when` по датчикам только в фабрике; сервис — тонкая оболочка (79 строк) над `StepTrackingSession`/`StepSourceController`/`StepRecorder`/`StepBuffer`/`StepNotification`; 8 тестов с `FakeSensorGateway` + 4 теста буфера |
| R3.4 TrackingState и сервис | ✅ | `TrackingState` (`Idle/Stopped/Running/PermissionRequired/NoSensor/Failed`), `StepSourceType.NONE` удалён; `TrackingStateStore` в `core:data`, `TrackingController` + `ServiceTrackingController`; поле proto `tracking_paused = 7`; «Стоп/Старт» на «Сегодня» и в нотификации, `stopForeground(REMOVE)`, идемпотентный `onStartCommand`, нотификация с актуальным числом шагов; проверено на эмуляторе (стоп из UI и нотификации переживает `force-stop`, старт возвращает `Running`, нотификация при старте — 19 steps today, `feed_walk.py`: 19→39) |
| R3.5 Type-safe навигация | ✅ | `@Serializable` destinations `TodayDestination`/`ReportDestination`/`ProfileDestination`/`SettingsDestination`, строковых маршрутов нет; `TrackingIntents.EXTRA_OPEN_TODAY` в нотификации, `singleTop` + `onNewIntent` в `MainActivity`; проверено: тап по нотификации с экрана «Отчёт» открывает «Сегодня» |
| R3.6 Тема и превью | ✅ | `StopokhodTheme(darkTheme, dynamicColor=false)` + `StopokhodTypography`/`StopokhodShapes`; `values-night` + `Theme.Stopokhod.Starting`/SplashScreen API; monochrome-слой в `mipmap-anydpi-v33`; `ImmutableList` в `ReportUiState`, отчёт на `LazyColumn` с ключами; `@Preview` (light/dark/ru/font 200%) + `@PreviewParameter` для всех экранов; inline `fontSize`/`Color(...)` в экранах нет; проверено на эмуляторе (тёмная тема + шрифт 200% запускаются без падений) |
| R3.7 Доступность | ✅ | `contentDescription` для `ProgressRing`/`WeeklyChart`/`DayRow` из ресурсов, `testTag` на состояниях и кнопках, цели ≥48dp, `InfoRow` и строки отчёта на весах вместо фиксированных ширин (200% шрифта), декоративные превью иконок без озвучки; `uiautomator dump` подтверждает `0% of the daily goal`; полный ручной обход TalkBack остаётся в релизном чек-листе |
| R4.1 тестовая база | ✅ | Kover 0.9.11 с порогом 70% на `core:*` (факт: model 79%, data 81%, sensor 74%, tracking 87% без Android-обвязки); `StepRepository`/`SettingsRepository` стали интерфейсами (`RoomStepRepository`/`DataStoreSettingsRepository`) ради ручных фейков; Turbine + `coroutines-test` во всех feature-модулях, тесты 4 ViewModel, 4 экранов Compose под Robolectric, `ServiceTrackingController`/`StepRecorder`/`StepSourceController`/`StepNotification`/`TrackingPermissions`/`AndroidSensorGateway`, `MigrationTestHelper` на Room v1; 190 тестов, 0 падений |
| R4.2 CI | ✅ | `.github/workflows/ci.yml`: job `quality` (JDK 17, кэш Gradle, unit-тесты, lint/detekt/spotless, Kover-порог, `assembleDebug`, артефакты отчётов) и matrix `emulator-smoke` API 26/36 (`tools/ci-emulator-smoke.sh`: установка, разрешения, запуск, foreground-сервис, рестарт после `force-stop`, отсутствие fatal в logcat); включение branch protection остаётся настройкой репозитория на GitHub |
| R4.3 Screenshot-тесты | ✅ | Roborazzi 1.82.0 в 4 feature-модулях: 32 эталона (`feature/*/src/test/screenshots`) — en/ru × light/dark × шрифт 100/200%; проверка `./gradlew verifyRoborazziDebug` в CI, обновление `./gradlew recordRoborazziDebug`; `roborazzi.record.filePathStrategy` кладёт эталоны в `outputDir` |
| R4.4 Производительность | ✅ | `androidx.profileinstaller` 1.4.1 в `:app`, `:baselineprofile` (`BaselineProfileRule`: холодный старт + «Отчёт»/скролл) сгенерировал `app/src/release/generated/baselineProfiles/{baseline,startup}-prof.txt` (закоммичены, `dexLayoutOptimization`); `:benchmark` (`MacrobenchmarkRule`: холодный старт и скролл отчёта, `benchmark` build type) + `benchmark/budgets.json` и `tools/check_benchmark_budget.py`; бюджеты проверяются в CI на API 36; на эмуляторе API 34: старт median 524 мс (бюджет 1500), скролл P90 66.6 мс CPU / 68.8 мс overrun (бюджеты 100/120); попутно найден и исправлен R8-баг protobuf-lite (`schemaVersion_`) в `app/proguard-rules.pro`; AAB 3.8 МБ |
| R4.5 Наблюдаемость | ✅ | локальный crash reporting без сети и PII (`CrashReporter`: только классы/стек/версия/время/метка `app`/`service`, файл в app-private, opt-out по умолчанию включён; отключение удаляет отчёт), просмотр и удаление отчёта в «Настройки → Диагностика» (en/ru, превью и скриншот `settings_en_light_diagnostics.png`), локальная аналитика только opt-in (4 обезличенных события, off by default), поля proto 8/9, `docs/PRIVACY.md` + раздел в README/README.ru; внешний сервис не нужен, т.к. у приложения нет `INTERNET` permission; 240 тестов |
| R5.1 экспорт/удаление | ✅ | CSV-экспорт (`StepHistoryCsv`, SAF без разрешений) и «удалить все данные» с подтверждением: Room (`steps_day`+`meta`), сброс DataStore и иконки, crash-отчёт, легаси-файлы; сброс in-memory состояния репозитория; правила бэкапа `dataExtractionRules`/`fullBackupContent` (только история и настройки); тесты и скриншоты обновлены |
| R5.2 политика и Play | ✅ | `docs/PRIVACY.md` актуализирован; пакет `docs/play/`: Data Safety, обоснование `ACTIVITY_RECOGNITION` и FGS, content rating, листинг en+ru, release notes ru, чек-лист; `CHANGELOG.md`; загрузка в Play Console и формы — вручную по чек-листу |
| R5.3 полировка UX | ✅ | Дисклеймер B16 («шаги до старта подсчёта не восстанавливаются») в «Сегодня» и «Профиле»; подсказка B5 про Doze/OEM-энергосбережение; пустое состояние отчёта; понятнее текст разрешения; демо-панель `+500/+2 000` и её строки/хук перенесены в `src/debug` (L10), в release — no-op; обновлены превью и скриншоты |
| R5.4 релиз | ✅ | `versionCode 2`, `versionName 1.1.0`, `CHANGELOG.md`, release notes ru; полный прогон quality gates, release APK/AAB (R8 + shrinking), smoke minified-сборки на эмуляторе и проверка обновления без потери данных; выгрузка в треки Play — вручную по `docs/play/release-checklist.md` |

Технические решения R0, которые надо учитывать дальше:

- **detekt 2.0.0-alpha.8** — единственная ветка, работающая на JDK 27; после выхода стабильной 2.x обновиться.
- `compileSdk 37` + `compileSdkMinor 2` (AndroidX 2026 требует 37.1+), `targetSdk 36` — требование Play, `targetSdk 37` ожидается с 31.08.2027.
- AGP 9 включает Kotlin сам: плагин `org.jetbrains.kotlin.android` больше не применяется.
- `lint-baseline.xml` (33 предупреждения + 1 hint) и `config/detekt/baseline.xml` (5) — легаси; записи удаляются по мере исправления в R2–R3, новые нарушения блокируют сборку.
- Язык приложения: системный per-app переключатель работает через `generateLocaleConfig` (Android 13+); собственный переключатель в настройках реализован в R5 (см. технические решения R5).
- Release после R2.1: APK 1.6 МБ, 55 юнит-тестов (10 из них — Room под Robolectric), lint/detekt/spotless зелёные.

Технические решения R2.1:

- **Room 2.8.5 + KSP 2.3.15**: KSP перешёл на собственную нумерацию (`2.3.x`), версия Kotlin в номере больше не участвует; связка с Kotlin 2.5.0 работает, схема генерируется плагином `ksp { arg("room.schemaLocation", ...) }`.
- **`app/schemas/` коммитится**: JSON схемы — контракт для будущих migration-тестов; `fallbackToDestructiveMigration()` не используется.
- **Слои данных**: `StepRepository` (в памяти, синхронно для сенсорного потока) → `StepDayStore` (Room + `meta`, ошибки логируются, отмену пробрасывает) → DAO. `StepCounter` и `StepDay` работают с `LocalDate`, строк в домене больше нет (часть A9/L7 закрыта досрочно).
- **`meta`-таблица** (`last_raw`, `last_day`, `legacy_imported_at`) вместо новых ключей в `SharedPreferences`: бейзлайн счётчика переживает смерть процесса, пропущенные дни добиваются нулями, повторный импорт исключён маркером.
- **Запись** идёт через `Channel.CONFLATED` и один писатель; до завершения `initialize()` запись подавлена, чтобы событие датчика не затёрло восстановленное значение.
- **Тесты хранилища**: Robolectric 4.18.1 (`@Config(sdk = [34])`) + настоящий SQLite; в JVM-тестах `unitTests.isReturnDefaultValues = true`, поэтому `android.util.Log` не роняет тесты.
- **Старый `step_store.xml` только читается**: файл остаётся как fallback на один релиз, удаляется в R5.1 вместе с экспортом/удалением данных.

Технические решения R2.2:

- **DataStore 1.3.0 + protobuf-lite 4.37.0**, плагин `com.google.protobuf` 0.10.1 применяется вместе с AGP 9 (реестр вариантов современный), `protoc` запинен той же версией, что и рантайм.
- **`app/src/main/proto/settings.proto` — единственный контракт формата**: номера полей не переиспользуются, `schema_version = 1`, у enum'а иконки явные номера, чтобы переименование Kotlin-enum не меняло смысл записанного значения.
- **Proto не выходит за пределы `data/settings`**: над ним `UserSettings` (домен), маппер применяет дефолты, потому что в proto3 ноль = «не задано». Диапазоны и дефолты собраны в `UserSettings.Companion` (R2.3 превратит их в `SettingsSpec`).
- **Запись — `suspend` + `updateData`** (атомарно, вне main thread), возвращает `Result`; `StepsViewModel` показывает ошибку сохранения — новая строка `settings_save_error` в en/ru. `SettingSlider` сохраняет по отпусканию, а не на каждый пиксель.
- **Миграция идемпотентна по `schema_version`**: пока в файле 0 — импортируем `settings.xml` и удаляем его; если процесс умер между записью и удалением, следующий старт видит версию 1 и только дочищает файл, не перетирая новые значения.
- **Битый файл** заменяется дефолтами через `ReplaceFileCorruptionHandler` с `Log.e`, приложение не падает на каждом старте.
- **`AppIconGateway`** — интерфейс над `PackageManager`: переключение alias'ов и восстановление иконки при старте идут на `Dispatchers.IO`, а не в `Application.onCreate` на main thread (часть O3). Иконка сохраняется только после успешного переключения.
- **Тесты (15 новых)**: Robolectric + настоящий файл DataStore, каждому тесту свой файл (DataStore держит process-wide реестр активных файлов); чтение `SharedPreferences` в тесте — только после `all`, иначе Robolectric теряет запись из-за фоновой загрузки файла. Lint-baseline похудел на 5 записей (удалён старый `SettingsRepository.kt`).
- **ADR**: `docs/adr/0001-settings-storage-proto-datastore.md` — почему Proto, а не Preferences DataStore и не JSON.
- **Проверено на эмуляторе (API 34)**: «обновление» — подложен `shared_prefs/settings.xml` со всеми пятью ключами; после старта в логе `Imported the legacy settings into DataStore`, `protoc --decode` по `files/datastore/settings.pb` показывает `schema_version: 1` и перенесённые значения, старый файл удалён, alias переключён на `LauncherChibi`; второй старт с подложенным устаревшим `settings.xml` ничего не импортирует, но дочищает файл; UI показывает цель 12 345 из DataStore. Release после R2.2: APK 1.7 МБ, AAB 3.5 МБ, 70 юнит-тестов.

Технические решения R2.3:

- **`Goal` (1 000..30 000), `Weight` (30..200 кг), `StepLength` (40..120 см), `Sensitivity` (1..100)** — `@JvmInline value class` с приватным конструктором и `require`, снаружи только `of(raw)` с клэмпом: значение вне диапазона создать нельзя. `Weight.of`/`StepLength.of` для `NaN`/`Infinity` возвращают дефолт, иначе получались бы `NaN`-калории.
- **Диапазоны разъехались и унифицированы**: вес — по хранилищу 30..200 (слайдер был 30..150), цель — 30 000 как в старом слайдере (в хранилище было 50 000). Легаси-значения за пределами теперь зажимаются при импорте.
- **`SettingsSpec` + `NumberSetting`** (диапазон, шаг, число знаков) — единственный источник для слайдеров; сам спек проверяет, что диапазон кратен шагу. Подписи остались в UI (локализованный текст), диапазоны — в value class'ах.
- **Ловушка Compose: `Slider.steps` — это число тиков МЕЖДУ концами**, а не интервалов (`positions = steps + 2`). Первая версия передавала `intervals` и сетка съехала: эмулятор выдал 16 237 при шаге 500. Теперь `NumberSetting.sliderSteps = intervals - 1`, а тест `the slider ticks divide the range into whole steps` фиксирует связь.
- **L5**: `Sensitivity.maxDelta()` теперь `Int`, `StepCounter` принимает `Int` и `DEFAULT_MAX_DELTA` больше не дублирует число, а берётся из `Sensitivity.Default.maxDelta()`.
- **L4**: `0.5f` калорий — именованная константа с пояснением, почему оценка грубая; треть диапазона чувствительности — `Sensitivity.band()` с `@StringRes` в `SensitivityBand` вместо `if (sensitivity <= 33)` в экране.
- **Тесты (15 новых, 85 всего)**: клэмпы `of()`, `NaN`/`Infinity`, сетка слайдеров, отказ от некорректного `NumberSetting`, бэнды чувствительности. Русские имена/комментарии в `SensitivityTest` и `AccelerometerStepDetectorTest` переведены на английский.
- **Проверено на эмуляторе (API 34)**: в настройках цель после перетаскивания стала 16 000 (кратно 500), вес доехал до 200; после `force-stop` в `settings.pb`: `goal: 16000`, `weight_kg: 200`, после рестарта UI показывает «of 16,000 steps».
- **Попутно (A11)**: `AppIconManager.current()` возвращал один alias и не учитывал `COMPONENT_ENABLED_STATE_DEFAULT`, поэтому после обновления (alias'ы сброшены к манифесту) приложение считало иконку уже применённой и оставляло включёнными два alias'а. Теперь `AppIconManager.enabled()` возвращает список видимых иконок с учётом манифеста, а восстановление применяет иконку, если видимых иконок не ровно одна и это не сохранённая. Тесты: Robolectric на `AppIconManager` (включая сброс состояния до манифеста) + кейс «две включённые иконки» в `SettingsRepositoryTest`.
- **Иконки (B10/B11)**: генератор вписывал рисунок в 70 % canvas по bounding box, из-за чего силуэт выходил за безопасный круг (66dp из 108dp): радиус 220 px при допустимых 156 — лаунчер срезал черепашку. Теперь масштаб считается по максимальному радиусу силуэта до safe zone (с запасом 1 %), декоративная тень убрана из foreground (маска её всё равно срезала), а превью `-circle`/`-squircle` и превью в настройках режут canvas как лаунчер (центральные 72dp). Проверено численно по всем плотностям и скриншотом лаунчера.
- **AVD переименован**: `Pedometer` → `Stopokhod` (старое имя проекта), иначе оно светилось в логах эмулятора и `adb install`; `run-pc.sh`/`run-emulator.sh` по умолчанию используют `Stopokhod`, `AVD_NAME` по-прежнему переопределяет.
- **Скрипты запуска на ПК**: `run-pc.sh`/`run-emulator.sh` искали SDK только в `~/Android/Sdk`, из-за чего на этой машине (`sdk.dir=/home/alx/android-env/sdk`) не работали. Общая логика вынесена в `tools/android-env.sh`: SDK из `sdk.dir` в `local.properties` → `ANDROID_HOME` → `~/Android/Sdk`, понятные ошибки, ожидание загрузки с таймаутом и хвостом лога, `run-pc.sh` больше не оставляет сжатый экран после `run-emulator.sh`.

Технические решения R2.4–R2.6:

- **Домен — пакет `com.stopokhod.app.domain`** (до модулей R3.1): `UserSettings`, `StepMetrics`, `StepReport`, `CalculateMetrics`, `BuildReport`. Ни Android-типов, ни форматирования, ни чтения системных часов: опорный день передаётся параметром.
- **`StepRepository.today: StateFlow<StepDay>`** вместо `todaySteps: StateFlow<Int>`: дата известна при создании репозитория (из `Clock`), поэтому состояние «день ещё не известен» исчезло. Отчёт берёт опорный день оттуда, а не из `LocalDate.now()`, и переключается вместе с закрытием дня.
- **`history: StateFlow<List<StepDay>>`** вместо `Map<LocalDate, Int>`: наружу отдаются доменные объекты, строковые ключи остаются в `data/local`.
- **Идемпотентность записи**: снапшот (`today` + `lastRaw`) сравнивается с последним успешным (`lastWritten`), при сбое закрытые дни возвращаются в очередь. Репозиторий всегда пишет полное значение, а не дельту, поэтому conflated-сигнал не теряет и не двоит шаги.
- **UiState на экран**: 4 ViewModel'а вместо `StepsViewModel` (A5/A6 частично закрыты), каждый — `combine` + `stateIn(..., WhileSubscribed(5_000), initial)`, где `initial` собирается синхронно из `.value` репозиториев, чтобы экран не мигал пустотой.
- **UI-модели несут готовые числа**: проценты, доли столбиков (`ReportBar.fraction`; минимумы 5 % для недели и 2 % для месяца), `weekAverage`; `WeeklyChart`/`DayRow` только рисуют.
- **Округление вместо отбрасывания**: процент и ккал считаются `roundToInt` (было `toInt`), поэтому 2 000 из 16 000 → 13 %, а не 12 %. Это осознанное изменение поведения.
- **`ReportDay.isToday`** вычисляется в домене от опорного дня; UI-модель лишь копирует флаг.
- **Проверено на эмуляторе (API 34, 14→15 декабря)**: рестарт процесса восстанавливает 2 019 шагов; кнопки `+500`/`+2 000` и Room дают одну строку `2026-12-15`; смена даты (`adb shell date` + `DATE_CHANGED`) закрывает 14 декабря (2 500 сохранены) и заводит 15 декабря нулём; отчёт пересчитывается на новую дату; синтетическая ходьба (`tools/feed_walk.py`) даёт 19 шагов и в UI, и в БД; «сброс за сегодня» обнуляет только текущий день.
- **Известные остатки**: текст нотификации обновляется только по сенсорному событию, поэтому после смены суток показывает прошлое число (B6 → R3.4); зависимости ViewModel всё ещё берутся из `StopokhodApplication` (A1), а `DeviceCapabilities` считается в двух ViewModel — закрывается Hilt в R3.2.
- **Release после R2.6**: APK 1.7 МБ, 117 юнит-тестов, lint/detekt/spotless зелёные.

Технические решения R3.1–R3.2:

- **Порядок R3.2 → R3.1**: Hilt внедрён сначала в монолитном `:app`, потому что сервис и
  ViewModel'и держались за `StopokhodApplication`; без инъекции `core:tracking` нельзя было
  вынести из `:app` без временного сервис-локатора. Оба этапа в истории отдельными коммитами.
- **Граф модулей**: `:core:model` — чистый Kotlin/JVM (`Goal`, `Weight`, `StepLength`,
  `Sensitivity`, `StepDay`, `Clock`, `StepCounter`, `AppIcon`, `StepSourceType`, `UserSettings`,
  `CalculateMetrics`, `BuildReport`; без Android-типов и `R`); `:core:data` — Room, Proto
  DataStore, репозитории, мапперы, Hilt-модули и `DataInitializer`; `:core:sensor` —
  `DeviceCapabilities` и детектор шагов + `SensorModule`; `:core:tracking` — сервис, ресиверы,
  `TrackingPermissions`, манифест-компоненты, нотификационные строки и иконка; `:core:designsystem`
  — тема, общие компоненты, форматтеры, общие строки/плюралы и маппинг `StepSourceType` → строки;
  `:feature:{today,report,profile,settings}` — экран + ViewModel + UiState + свои строки/ресурсы;
  `:app` — только `MainActivity`, `MainScreen`, permission flow, манифест, иконки и подпись.
- **Hilt 2.61 + KSP + AGP 9**: в каждом модуле с Hilt применяется плагин `hilt.android` и
  `ksp(hilt-compiler)`. Hilt 2.61 несёт metadata-reader с потолком Kotlin 2.4, поэтому в
  `annotationProcessor` добавлен `kotlin-metadata-jvm` версии Kotlin 2.5 — иначе падает
  `hiltJavaCompile` на метаданных Kotlin 2.5. `hilt-navigation-compose` 1.4.0: `hiltViewModel()`
  переехал в `androidx.hilt.lifecycle.viewmodel.compose`.
- **Без `lateinit` и кастов**: `StopokhodApplication` пустой `@HiltAndroidApp`, стартовая
  инициализация — `DataInitializer` через `AppEntryPoint`; `MainActivity` берёт репозиторий через
  `EntryPoints`, сервис и ресиверы — через `TrackingEntryPoint`; ViewModel'и получают
  `StepRepository`, `SettingsRepository`, `DeviceCapabilities` конструктором. В сервисе
  `lateinit` заменены на `getSystemService`-геттеры/`lazy`/nullable `Handler`.
- **Манифест-компоненты в `core:tracking`**: сервис и ресиверы объявлены в манифесте библиотеки
  (мержатся в `:app`), `ic_stat_head` (силуэт головы черепашки) и строки нотификации переехали туда же. Нотификация
  открывает приложение через `PackageManager.getLaunchIntentForPackage`, чтобы `core:tracking`
  не зависел от `:app` и `MainActivity`; клик проверен на эмуляторе. `FOREGROUND_SERVICE_TYPE_HEALTH`
  используется только на API 34+ (на 30–33 передаётся 0) — это заодно закрыло lint `InlinedApi`.
  `TrackingPermissions.missing(context)` собирает недостающие разрешения с проверками версии.
- **Ресурсы по модулям**: каждый модуль держит свои `values/` + `values-ru/` (паритет ключей);
  общие строки (единицы, плюралы, `value_*`, `source_*`, `action_back/settings`) — в
  `core:designsystem`. Доменные enum'ы больше не носят `@StringRes` (в `core:model` нет Android):
  `StepSourceType` → `StepSourceText.kt` в designsystem, `SensitivityBand` и `AppIcon` → маппинги
  в `feature:settings` (`AppIconUi.kt`, `SensitivityText.kt`), превью иконок — в `res` settings.
  При `nonTransitiveRClass=true` фичи берут общие строки через `DesignR`-алиас.
- **Сборка**: общие настройки (detekt, spotless, `com.android.library`: compileSdk 37.2, minSdk 26,
  JDK 17 compileOptions, lint с `MissingTranslation`/`HardcodedText` = error, `testOptions`) — в
  корневом `subprojects {}`; модули объявляют только namespace/фичи/зависимости. В
  `core:data` остались Room KSP (схема переехала в `core/data/schemas`, JSON идентичен) и
  protobuf (`java_package` = `com.stopokhod.app.core.data.settings`, формат на диске не изменился).
  `failOnNoDiscoveredTests = false` — у модулей без тестов Gradle 9.9 иначе валит `testDebugUnitTest`.
  После смены classpath у KSP бывает «Number of loaded files in snapshots differs» — лечится
  `clean`, в коде это не баг.
- **Видимость**: `internal` для DAO/сущностей/`StepDayStore`/фабрик БД и DataStore/сериализатора/
  мапперов/`Legacy*`/`AppIconGateway`, конструкторы репозиториев и `DataInitializer`; Hilt-модули
  и их провайдеры тоже `internal` (проверено: Hilt с этим собирается). Публичными остались
  контракты, которые нужны другим модулям: репозитории, `SettingsSpec`, `NumberSetting`,
  `AppIconManager` (его Robolectric-тест живёт в `:app`, где объявлены alias'ы манифеста).
- **Тесты и Robolectric**: тесты разложены по `src/test` своих модулей (117 шт.). Robolectric-тесты
  хранилищ переведены на `@Config(application = android.app.Application::class)`, чтобы не
  поднимать Hilt-приложение и его инициализацию в каждом кейсе.
- **Lint baseline**: `app/lint-baseline.xml` похудел с 29 до 25 записей; переехавшие находки
  исправлены по существу (порядок `modifier` в `InfoRow`/`WideInfoRow`, `mutableFloatStateOf`
  в слайдере, `InlinedApi` в сервисе и permission-списке). Библиотечные модули линтуются без
  `checkDependencies`, `:app` — с ним.
- **Проверено**: `./gradlew testDebugUnitTest :core:model:test lintDebug detekt spotlessCheck`
  зелёные (117 тестов, 0 падений), `:app:assembleDebug`, `:app:assembleRelease`,
  `:app:bundleRelease` (APK 1.7 МБ, AAB 3.5 МБ). На эмуляторе (API 34): запуск через alias,
  все четыре экрана и настройки открываются на Hilt-инъекции, сервис стартует из
  `core:tracking`, `feed_walk.py` даёт 19 шагов, после `force-stop` шаги и сервис
  восстанавливаются, тап по нотификации открывает приложение.

Технические решения R3.3–R3.7:

- **Strategy источников**: `SensorGateway` (с `SensorListener` без Android `SensorEvent` в сигнатуре,
  чтобы стратегии тестировались на чистом JVM) и `StepSource` (`start/stop/onSensorEvent`);
  `StepCounterSource`/`StepDetectorSource`/`AccelerometerSource` выбираются в `StepSourceFactory`.
  `when` по типам датчиков остался только в фабрике и в `DeviceCapabilities`.
- **Сервис — оболочка**: `StepCounterService` (79 строк) только транслирует lifecycle и действие
  `ACTION_STOP`; сессия (`StepTrackingSession`), активный источник (`StepSourceController`),
  маршрутизация событий (`StepRecorder`), батчинг (`StepBuffer`) и нотификация (`StepNotification`)
  вынесены в отдельные классы. `StepNotification` переиспользует builder/PendingIntent, поэтому
  тики не пересоздают их каждый раз (O9).
- **TrackingState**: `sealed interface` в `core:model` без Android-типов; причина отказа —
  `enum TrackingFailure`, строка выбирается в UI. `TrackingStateStore` — in-memory `StateFlow`
  в `core:data`; `TrackingController` — интерфейс в `core:data`, реализация в `core:tracking`
  (фичи не зависят от сервисного модуля). Пауза пользователя хранится в proto (`tracking_paused = 7`),
  аддитивное поле, старые файлы читаются как `false`; `MainActivity`, `BootReceiver` и сервис
  стартуют через контроллер и уважают паузу.
- **Нотификация**: заголовок/действие из ресурсов, начальный текст берётся из репозитория
  (не 0), действие Stop отправляет `ACTION_STOP` в сервис; `onStartCommand` идемпотентен,
  `START_NOT_STICKY` для остановленной/не поднявшейся сессии, `stopForeground(REMOVE)` в остановке.
- **Навигация**: типизированные destinations в `:app`; deep-link из нотификации — флаг
  `EXTRA_OPEN_TODAY`, который `MainActivity` (`singleTop`, `onNewIntent`) передаёт в `MainScreen`
  и сбрасывает после перехода, чтобы поворот экрана не возвращал на «Сегодня».
- **Тема/превью**: brand-палитра по умолчанию, `dynamicColor` — параметр темы (по умолчанию выключен);
  DayNight сделан через `values-night`, splash — через `core-splashscreen` (`Theme.SplashScreen`,
  `installSplashScreen()` до `super.onCreate`). Monochrome-слой добавлен в `mipmap-anydpi-v33`
  (на API 33+ лаунчер берёт альфа-канал foreground). Превью-фикстуры — `*StateProvider.kt` в каждом
  feature-модуле; `ReportUiState` хранит `ImmutableList`, список дней — `LazyColumn` с `key = date`.
- **Доступность**: `ReportScreen`/`WeeklyChart`/`ProgressRing`/`DayRow` отдают `contentDescription`
  из строк/плюралов (en/ru), состояния помечены `testTag`, кастомные кнопки имеют `heightIn(min=48.dp)`,
  фиксированные ширины в строках отчёта заменены на `weight`, чтобы 200% шрифта не обрезал текст.
- **Проверка**: `./gradlew testDebugUnitTest :core:model:test lintDebug detekt spotlessCheck` зелёные
  (131 тест, 14 новых); `assembleDebug`, `assembleRelease` (APK 1.8 МБ), `bundleRelease` (AAB 3.8 МБ).
  Эмулятор API 34: splash/запуск, все экраны, «Стоп» из UI и из нотификации, пауза после `force-stop`,
  «Старт», `feed_walk.py` (19→39 шагов), тап по нотификации с «Отчёта» открывает «Сегодня»,
  тёмная тема и `font_scale 2.0` без падений.

Технические решения R4.1:

- **Репозитории — интерфейсы**: `StepRepository` и `SettingsRepository` в `core:data` стали
  интерфейсами, реализации — `RoomStepRepository` и `DataStoreSettingsRepository` (конструкторы
  `internal`). Это позволило тестировать ViewModel'и и `ServiceTrackingController` ручными
  фейками без MockK и без Robolectric на каждый тест (docs/REFACTOR_PLAN.md R4.1, скилл
  `android-architecture` §5).
- **Kover 0.9.11** применяется ко всем модулям из корня (`subprojects`), порог `minBound(70)`
  включён только для `core:*`. Из покрытия исключены генерируемые классы (Hilt `*_Factory`,
  Room `*_Impl`, proto `Settings`/`AppIconVariant`, `R`/`BuildConfig`) и Android-обвязка
  `core:tracking` (`StepCounterService`, `StepTrackingSession`, `TrackingForeground`,
  `BootReceiver`, `DayChangeReceiver`) — её логика вынесена в покрытые классы и проверяется на
  эмуляторе. Фактическое покрытие: `core:model` 79%, `core:data` 81%, `core:sensor` 74%,
  `core:tracking` 87%.
- **`StepSourceController`** принимает фабрику `(Sensitivity, Handler, StepOutput) -> StepSource?`
  вместо конкретного `StepSourceFactory`, поэтому стратегии подменяются в тестах без доступа к
  `internal`-конструктору соседнего модуля.
- **Compose UI-тесты** идут под Robolectric (`@GraphicsMode(NATIVE)`, `qualifiers = "w411dp-h891dp-xhdpi"`):
  проверяют состояния экранов, `contentDescription` прогресса/графика, `testTag` и колбэки.
  Тексты ожидаются из ресурсов модуля, поэтому тесты не ломаются при смене en/ru.
- **Migration-тесты**: `MigrationTestHelper` из `room-testing` работает под Robolectric, если
  `core/data/schemas` подключён как test assets; текущая схема v1 проверяется на создание и
  `runMigrationsAndValidate`. При добавлении v2 достаточно добавить `Migration` и тест-кейс.
- **Проверено**: `./gradlew testDebugUnitTest :core:model:test lintDebug detekt spotlessCheck`
  и `koverVerify` по всем `core:*` зелёные; 190 тестов (59 новых), 0 падений.

Технические решения R4.2:

- **`quality` и `emulator-smoke` — отдельные job'ы**: быстрые проверки не ждут эмулятора, а
  падение одного API в матрице не скрывает результат другого (`fail-fast: false`).
- **Эмулятор — только smoke, а не instrumented-тесты**: в проекте пока нет `androidTest`;
  скрипт ставит debug APK, выдаёт `ACTIVITY_RECOGNITION`/`POST_NOTIFICATIONS` (с учётом версии
  API), запускает `MainActivity`, проверяет окно и `StepCounterService`, делает `force-stop` и
  повторный запуск, затем ищет `FATAL EXCEPTION` в logcat. API 26 — минимальный поддерживаемый,
  API 36 — текущий `targetSdk`.
- **Артефакты**: отчёты тестов/покрытия/lint и (при падении) logcat эмулятора загружаются
  artifact'ами на 14/7 дней; `GRADLE_OPTS=-Dorg.gradle.daemon=false` для предсказуемого CI.
- **Branch protection**: «PR не мержится с красным CI» — настройка GitHub (required status checks
  `Quality gates` и `Emulator smoke (API 26/36)`), в репозитории её зафиксировать нельзя.
- **Проверено локально**: YAML валиден, `bash -n tools/ci-emulator-smoke.sh` проходит; сам
  workflow запускается только на GitHub Actions (в этой среде нет runner'а).

Технические решения R4.3:

- **Roborazzi 1.82.0 + Robolectric Native Graphics** работает в тех же feature-модулях, где
  живут экраны: плагин `io.github.takahirom.roborazzi` и зависимости `roborazzi`,
  `roborazzi-compose`, `roborazzi-junit-rule` только в `testImplementation`.
- **Эталоны в репозитории**: `roborazzi { outputDir.set(file("src/test/screenshots")) }` в каждом
  feature-модуле и `roborazzi.record.filePathStrategy=relativePathFromRoborazziContextOutputDirectory`
  в `gradle.properties`; 32 PNG (4 экрана × en/ru × light/dark × шрифт 100/200%).
- **Локаль — через `@Config(qualifiers = "...")`, тема — параметром `StopokhodTheme(darkTheme=...)`,
  масштаб шрифта — через `LocalDensity`**: не зависит от системных настроек и не требует
  перезапуска теста. `@GraphicsMode(NATIVE)` даёт реальный рендер Compose.
- **Обновление эталонов — явная команда** `./gradlew recordRoborazziDebug`; CI запускает
  `verifyRoborazziDebug` и падает на любом расхождении. Отчёт Roborazzi загружается артефактом.
- **Найдено превью**: на 200% шрифта в `SettingsScreen` значение слайдера переносится по цифрам
  (видно на `settings_ru_light_200.png`); исправление вынесено отдельным коммитом после R4.3.
- **Проверено**: `./gradlew verifyRoborazziDebug` зелёный на 32 эталонах; эталоны просмотрены
  (Today/Report/Settings ru 200%) — светлая/тёмная темы и оба языка рендерятся корректно.

Технические решения R4.4:

- **Baseline profile генерируется на устройстве и лежит в репозитории**: плагин
  `androidx.baselineprofile` 1.5.0 (1.4.1 несовместим с AGP 9.5.3 — падает на `TestExtension`;
  в 1.5 DSL переехал: `saveInSrc`/`dexLayoutOptimization` в `:app`, `useConnectedDevices` в
  producer-модуле). `./gradlew :app:generateBaselineProfile` прогнал `:baselineprofile` на
  эмуляторе API 34 и записал `baseline-prof.txt` (старт + «Отчёт»/скролл, 21k правил) и
  `startup-prof.txt` (старт, `includeInStartupProfile = true`); `profileinstaller` установлен в
  `:app`, поэтому правила попадают в AAB (`assets/dexopt/baseline.prof`).
- **R8-баг, найденный макробенчмарком**: в minified-сборке protobuf-lite падал с
  `Field schemaVersion_ for ... not found` при чтении DataStore (broadcast установки профиля
  стартует процесс). В `app/proguard-rules.pro` добавлены правила сохранения полей
  `GeneratedMessageLite`/`Builder`; после этого benchmark-вариант запускается без падений.
- **Macrobenchmark**: модуль `:benchmark` (`com.android.test`, `targetProjectPath = ":app"`,
  build type `benchmark` в `:app` — `initWith(release)`, debug-подпись, без `isDebuggable`),
  `CompilationMode.Partial()`, 5 итераций; `coldStartup` меряет `StartupTimingMetric`, `settingsScroll`
  — `FrameTimingMetric` при трёх свайпах по «Отчету». В `:app` добавлен `<profileable shell="true">`.
- **Бюджеты**: `benchmark/budgets.json` (старт: median ≤ 1500 мс, max ≤ 2500 мс; скролл:
  `frameDurationCpuMs` P90 ≤ 100 мс, `frameOverrunMs` P90 ≤ 120 мс — с запасом на CI-эмулятор);
  `tools/check_benchmark_budget.py` читает JSON Macrobenchmark и падает при превышении/пропаже
  метрики. CI запускает это на API 36 в том же job'е, что и smoke (эмулятор живёт только внутри
  `android-emulator-runner`), результаты и logcat загружаются артефактами.
- **Локальный прогон (эмулятор API 34)**: `coldStartup.timeToInitialDisplayMs` median 524 мс,
  max 613 мс; `reportScroll.frameDurationCpuMs` P90 66.6 мс, `frameOverrunMs` P90 68.8 мс;
  `check_benchmark_budget.py` — 4/4 OK. `:app:assembleRelease`/`:app:bundleRelease` зелёные,
  APK 1.88 МБ, AAB 3.99 МБ (baseline.prof внутри, ~9 КБ в сжатом виде).

Технические решения R4.5:

- **Внешнего crash-сервиса нет и не требуется**: пользователь подтвердил, что аккаунтов/ключей
  нет, а у приложения нет даже разрешения `INTERNET`. Поэтому отчёты о падениях пишутся в
  app-private файл `files/crash_reports/last_crash.txt`, переживают перезапуск, видны в
  «Настройки → Диагностика» и удаляются оттуда же.
- **Приватность по построению**: в отчёт попадают только время, версия, метка компонента
  (`app`/`service` через `CrashContext`, которую выставляет `MainActivity`/`StepCounterService`),
  имя потока, класс исключения и stack frames. Тексты исключений (могут содержать пользовательские
  данные) и причины (`cause`) сохраняются только именами классов; размер ограничен 32 КБ.
  `CrashReportTest` проверяет, что «секретные» сообщения и числа шагов не попадают в файл.
- **Opt-out по умолчанию включён**: поле proto `crash_reports_opt_out = 8` (аддитивное, старые
  файлы читаются как `false`), переключатель в настройках; выключение сбора удаляет сохранённый
  отчёт (`CrashReporting.clear()`), сам обработчик сохраняет прежний платформенный
  `UncaughtExceptionHandler` и пробрасывает исключение дальше. Установка — в
  `StopokhodApplication.onCreate` через `AppEntryPoint`, без полей в Application (A1/A11).
- **Аналитика только opt-in**: поле `analytics_opt_in = 9`, по умолчанию `false`;
  `LocalAnalyticsTracker` пишет только имена четырёх событий (`APP_OPENED`, `REPORT_OPENED`,
  `TRACKING_STARTED`, `TRACKING_STOPPED`) в logcat и память, без параметров и сети; при
  выключенном флаге `track()` — no-op. События подключены в `MainActivity`, `ReportViewModel` и
  `ServiceTrackingController`, покрыты тестами с фейковым трекером.
- **UI**: секция «Диагностика» с пояснением приватности, двумя switch'ами, последним отчётом
  (selectable monospace, до 12 строк) и кнопкой удаления; строки en/ru, `@Preview` с отчётом и
  новый эталон `settings_en_light_diagnostics.png`; `SettingsViewModel` получает `CrashReporting`
  через интерфейс, поэтому тестируется без файлов и handler'а.
- **Документация**: `docs/PRIVACY.md` (что хранится, что не попадает в отчёты, opt-in/opt-out,
  разрешения, отсутствие сети) + раздел «Privacy/Приватность» в обоих README.
- **Проверено**: `./gradlew testDebugUnitTest :core:model:test lintDebug detekt spotlessCheck
  verifyRoborazziDebug` и Kover-порог по `core:*` зелёные; новые тесты: `CrashReportTest`,
  `CrashReporterTest`, `LocalAnalyticsTrackerTest`, `SettingsRepositoryTest` (флаги приватности),
  `SettingsViewModelTest`, `SettingsScreenTest`, `ServiceTrackingControllerTest`, `ReportViewModelTest`.
  Итого 240 тестов (0 падений), 33 эталона Roborazzi; также локально прогнан `tools/ci-emulator-smoke.sh`
  на эмуляторе API 34 (запуск через `resolve-activity` лаунчер-алиаса, т.к. `MainActivity` не
  экспортирована).

Технические решения R5:

- **Экспорт — чистый формат + SAF**: `StepHistoryCsv` в `:core:model` (ISO-даты, RFC 4180, UTF-8,
  без локали), запись в выбранный пользователем документ идёт через `ContentResolver` в
  `RoomDataManagement` на `Dispatchers.IO`; разрешений на хранилище не добавляется, file name —
  `stopokhod-history-<date>.csv`.
- **Удаление всего — одна операция `DataManagement.deleteAllData()`**: `StepRepository.deleteAll()`
  (сброс состояния под тем же `Mutex`, что и писатель, чтобы отложенный conflated-сигнал не
  воскресил удалённые строки) → `SettingsRepository.resetToDefaults()` (сначала возврат иконки,
  потом сброс proto) → очистка легаси-файлов и локального crash-отчёта. Ошибка возвращается в
  `Result` и показывается в настройках, а не глотается.
- **Правила бэкапа**: `dataExtractionRules` (API 31+) и `fullBackupContent` (API ≤30) включают
  только `stopokhod.db` и `datastore/settings.pb`; `crash_reports/` и легаси `shared_prefs`
  исключены из облачного бэкапа и переноса между устройствами.
- **L10**: демо-панель и её строки живут в `feature/today/src/debug`, в `src/release` — пустая
  заглушка и no-op `DebugStepControls`; `BuildConfig` больше не используется в UI.
- **Play-пакет**: `docs/play/*` (Data Safety, permissions, content rating, листинг en/ru,
  release notes, чек-лист) и `CHANGELOG.md`; внешние шаги (Play Console, публикация политики по
  HTTPS, промоушен треков) остаются ручными и перечислены в чек-листе.
- **Переключатель языка (закрыт пропуск R3.6/R5.3)**: `AppLanguage` (`ENGLISH`/`RUSSIAN`) +
  поле `app_language = 10` в `settings.proto` (enum с явными номерами, `0` = ещё не выбран).
  При первом запуске `DataStoreSettingsRepository.initialize()` определяет язык по системе
  (`ru` → русский, всё остальное, включая неподдерживаемые языки, → английский) и сохраняет
  выбор; дальше явный выбор пользователя главнее системного языка. Применение —
  `AppLanguageGateway`: `LocaleManager` на API 33+ и `AppCompatDelegate` (AppCompatActivity +
  `autoStoreLocales`) на API 26–32; тема переведена на `Theme.AppCompat.*`, добавлена
  зависимость `androidx.appcompat 1.8.0` в каталог. В настройках секция «Язык» с двумя
  вариантами и ошибкой смены; в манифесте — `AppLocalesMetadataHolderService` с
  `autoStoreLocales=true`, чтобы холодный старт сразу шёл на выбранном языке. Проверено на
  эмуляторе: первый запуск на `en-US` → `app_language = ENGLISH`, переключение на русский
  пересоздаёт Activity и даёт `[ru]` в `cmd locale get-app-locales` и русский UI; после
  `force-stop` выбор сохраняется.
- **Follow-up 1.2.0**: раздел «О приложении» (версия + проверка обновлений по GitHub Releases
  API, только по нажатию, `INTERNET` больше ни для чего не используется), `UpdateChecker` в
  `core:data/update` с `HttpURLConnection`/`JSONObject` без новых зависимостей; релизный процесс
  автоматизирован (`tools/make_release.sh`, `tools/changelog_section.py`,
  `.github/workflows/release.yml`, `docs/RELEASING.md`); `ksp.incremental=false` из-за ложных
  падений KSP-кэша при смене зависимостей; вычищены неиспользуемые скриншоты и вариант иконки
  `03-dynamic`, структура проекта в README приведена к текущим модулям.
- **Проверка R5 на эмуляторе API 34**: обновление установленной 1.0.0 → 1.1.0 без потери данных
  (`steps_day` 2000 шагов и `settings.pb` на месте); экспорт CSV через DocumentsUI дал
  `date,steps\r\n2026-12-14,2000\r\n`; «удалить все данные» очистило `steps_day`/`meta`,
  сбросило настройки и удалило crash-отчёт; minified release APK запускается, сервис и
  нотификация работают, в logcat нет fatal, в APK нет debug-строк/ресурсов, в манифесте есть
  `fullBackupContent`/`dataExtractionRules` и нет `INTERNET`. Размеры: APK 2.0 МБ, AAB 4.4 МБ
  (из них 2.5 МБ — `proguard.map` в `BUNDLE-METADATA` для Play; полезный payload ~1.9 МБ),
  262 теста.

Технические решения R6.3:

- **Серия не хранится**: она целиком выводится из `steps_day` и живой строки за сегодня
  (`BuildGoalStreak`). Хранимый счётчик пришлось бы сбрасывать при смене цели и мигрировать
  Room; вычисление всегда честное и не требует схемы. Сегодняшний недопройденный день не рвёт
  серию — отсчёт идёт от вчера, а как только цель достигнута, день входит в серию сразу.
- **Празднование — одноразовое событие, а не флаг состояния**: `TodayViewModel` эмитит
  `TodayEvent.GoalReached` в `SharedFlow` только на переходе «не достигнуто → достигнуто»;
  `TodayRoute` по событию даёт `HapticFeedback` и увеличивает `celebrationTick`, по которому
  бейдж масштабируется `Animatable` (600 мс). Открытие экрана с уже выполненной целью не
  вибрирует; статический бейдж «Цель выполнена!» виден всегда, когда цель достигнута.

Технические решения R6.4:

- **Флаг онбординга — аддитивное поле proto `onboarding_completed = 15`**: старые файлы читают
  его как `false`, поэтому после обновления онбординг покажется один раз; схема не ломается.
- **Видимость онбординга определяется через `SettingsRepository.current()`**, а не через поток
  настроек: поток стартует с дефолтов и мигнул бы онбордингом на каждом холодном старте
  существующего пользователя. Пока флаг читается, `OnboardingState.Loading` не показывает
  ничего и не запускает автозапрос разрешений.
- **Разрешения запрашиваются после объяснения**: `MainActivity` запускает автоматический
  запрос только когда онбординг скрыт; кнопки онбординга («Разрешить и продолжить» / «Не
  сейчас») выставляют флаг «уже спрашивали», чтобы отказ не приводил к повторному диалогу.
- **Батарея**: кнопка открывает системный список оптимизации батареи
  (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) — без разрешения
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (политика Play); при отсутствии экрана или отказе
  доступа открываются настройки приложения.

Технические решения R6.5:

- **Выбранный день — отдельный `MutableStateFlow<LocalDate?>` в ViewModel**: поток отчёта
  (`history` + `today` + настройки) комбинируется с выбранной датой, поэтому карточка дня
  обновляется вместе с живыми шагами и сменой цели/веса, а закрытие листа — просто `null`.
- **Числа дня считает `dayDetailOf()`** (чистая функция в `feature:report`): сегодня берётся из
  живой строки `StepRepository.today`, прошлые дни — из истории, отсутствующий день — нули;
  форматирование остаётся в composable.
- **Тап по всем трём представлениям дня**: столбик недельного графика, ячейка календаря и
  строка списка получили `clickable(role = Button, onClickLabel = ...)`; у графика убран
  `mergeDescendants`, чтобы кликабельные столбики не растворялись в общем `contentDescription`.

Технические решения R6.7:

- **CSV-разбор живёт в `:core:model`** (`StepHistoryCsv.parse`) и симметричен экспорту: заголовок
  обязателен, строки `date,steps`, ISO-даты, шаги `0..1 000 000`, дубли дат отклоняются; ошибка
  содержит номер строки. BOM, LF/CRLF и пустые строки допускаются.
- **Импорт в два шага**: `DataManagement.readHistoryCsv()` только читает и валидирует файл (без
  записи, с лимитом 1 МБ и проверкой будущих дат), экран настроек показывает подтверждение
  «сколько дней и за какой период, существующие дни будут перезаписаны», и лишь затем
  `StepRepository.importDays()` пишет строки под тем же мьютексом, что и периодический писатель.
- **Ручная правка дня**: `setDaySteps(date, steps)` для сегодняшнего дня идёт через обычный
  snapshot-путь (`_today` + `persist`), сохраняя raw-базу счётчика, чтобы следующие события
  датчика добавляли только дельту; прошлый день пишется напрямую через `StepDayStore.writeDays`.
  Будущие дни отклоняются и в репозитории, и при чтении CSV.
- **Пустые дни в отчёте**: `ReportUiState.visibleMonth` — это `month` без дней с нулём шагов,
  если `showEmptyDays = false` (дефолт); флаг хранится в proto (`show_empty_days = 16`) и
  переключается галочкой над списком «Последние 30 дней». Календарь-хитмап и «Топ-3» не зависят
  от галочки.

Технические решения R6.8:

- **Политика — чистый класс** (`AccelerometerPowerPolicy`): время передаётся параметром
  (монотонные метки событий датчика), поэтому границы покоя, сброс шагом и пробуждение
  значимым движением проверяются без Android.
- **Источник `RestingAccelerometerSource`** использует два слушателя одного `SensorGateway`:
  акселерометр (50 Гц) и одноразовый `TYPE_SIGNIFICANT_MOTION`. По истечении покоя
  акселерометр снимается, взводится significant motion; если платформа отказала в регистрации
  significant motion, источник остаётся на акселерометре, чтобы не потерять шаги. Тип источника
  наружу остаётся `ACCELEROMETER` — UI и `DeviceCapabilities` не меняются.
- **Выбор источника** — только в `StepSourceFactory`: resting-вариант берётся, когда есть и
  акселерометр, и significant motion; иначе обычный `AccelerometerSource`.
- **Проверка**: 13 JVM-тестов (политика + источник с `FakeSensorGateway`, включая отказ
  регистрации и `stop`); на эмуляторе ветка не проверяется — в AVD нет `TYPE_SIGNIFICANT_MOTION`,
  расход батареи измеряется вручную `dumpsys batterystats` на реальном устройстве.

Технические решения R6.6:

- **Два слоя**: `HealthConnectGateway` изолирует `HealthConnectClient` (его легко подменить
  фейком), `DefaultHealthConnectSync` содержит правила импорта/экспорта и проверяется
  JVM-тестами с фейковыми репозиторием и настройками; `AndroidHealthConnectGateway` — тонкая
  Android-обёртка (исключена из Kover-покрытия, как сервисные обвязки).
- **Opt-in в данных, а не только в UI**: `HealthConnectSync` отказывается работать, пока
  `health_connect_enabled = 17` в proto не выставлен; флаг ставится только после того, как
  системный диалог вернул разрешения и `gateway.hasPermissions()` подтвердил их. Кнопка
  выключения сбрасывает только флаг; разрешения отзываются в приложении Health Connect (в UI
  есть подсказка).
- **Импорт не перезаписывает свои данные**: берутся только даты раньше сегодняшней, где
  локальный счётчик равен нулю, а Health Connect знает > 0 шагов (закрывает B16 без риска
  испортить посчитанные дни); экспорт пишет все дни с шагами > 0, заменяя строку сегодня на
  живую.
- **Разрешения и манифест**: `PermissionController.createRequestPermissionResultContract()`
  запускается только с экрана Health Connect; в манифесте объявлены `health.READ_STEPS`,
  `health.WRITE_STEPS`, `<queries>` для `com.google.android.apps.healthdata` и intent-filter
  `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` на `MainActivity` (открывает `PRIVACY.md`
  в браузере). `docs/PRIVACY.md` и `docs/play/data-safety.md` обновлены.
- **Проверка**: JVM-тесты синхронизации, ViewModel и Compose-экрана, скриншоты
  `health_connect_*`; реальный обмен с Health Connect требует установленного приложения
  Health Connect на устройстве и остаётся ручной проверкой.

---

## 1. Цель и границы

**Цель:** приложение, которое можно опубликовать в Google Play, поддерживать и развивать:
корректные данные, отсутствие работы в main thread, двуязычный UI, тесты и CI, сборка
воспроизводима.

**Критерии успеха (измеримые):**

| Метрика | Сейчас | Цель |
|---|---|---|
| `targetSdk` | 34 | актуальный по требованиям Play (на декабрь 2026 — 36), проверять перед каждым релизом |
| Release-сборка | APK 7 МБ, R8 выключен | AAB, R8 + shrinkResources, minified-сборка проверена на устройстве |
| I/O и логика датчиков в main thread | есть (P0-4) | нет; StrictMode в debug чист |
| Захардкоженных строк в Kotlin | 85 | 0 |
| Языков UI | 1 (ru) | 2 (en, ru), паритет ключей в CI |
| Покрытие `core:model`/`core:data`/`core:sensor` | ~0 (только чистая логика) | ≥ 70 % |
| Тестов | 20 unit | ≥ 120 unit + UI/screenshot + migration |
| CI | нет | lint + detekt + unit + assemble на каждый PR |
| Холодный старт | не измерен | бюджет зафиксирован macrobenchmark + baseline profile |
| Смена суток | по событию датчика | по расписанию + при старте, покрыто тестами |

**Вне рамок этого плана** (отдельные решения): Health Connect, Wear OS, виджеты, облачная
синхронизация, монетизация, iOS/KMP.

---

## 2. Принципы выполнения

1. **Один этап = один PR = одна тема.** Рефакторинг и изменение поведения — разными коммитами.
2. **Сначала страховка, потом перекладка.** Перед переносом логики (R2–R3) добавляются тесты,
   фиксирующие текущее поведение (characterization tests), чтобы отличить баг от регрессии.
3. **Никаких «попутных» правок.** Форматирование, переименования и переезды файлов — отдельно.
4. **Каждая задача закрывается проверкой на устройстве/эмуляторе**, если трогает датчики,
   сервис, разрешения, нотификацию или иконку.
5. **Обратная совместимость данных.** Миграции SharedPreferences → DataStore/Room выполняются
   с однократным, идемпотентным импортом и проверяются на «грязной» установке (обновление, не
   чистая установка).
6. **Общение с разработчиком — по-русски**, отчёт по задаче: что сделано, где, как проверено,
   риски.

---

## 3. Целевая структура (кратко)

```
:app                  MainActivity, Hilt, NavHost, permission flow, splash
:core:model           домен: LocalDate-модели, value classes, Clock, StepDay, TrackingState
:core:data            Room (steps_day), DataStore Proto (settings), репозитории, мапперы
:core:sensor          SensorGateway, StepSource (Strategy), AccelerometerStepDetector
:core:tracking        FGS, нотификация, расписание смены суток
:core:designsystem    тема, типографика, shapes, общие компоненты, previews
:feature:today|report|profile|settings   Screen + ViewModel + UiState
```

Правила зависимостей и слоёв — `.pi/skills/android-architecture/SKILL.md`. Полный переезд на
модули выполняется в R3; до этого те же границы соблюдаются пакетами внутри `:app`.

---

## 4. Этапы, задачи и критерии приёмки

Оценки — в человеко-днях одного разработчика, без учёта ревью.

### R0. Фундамент: сборка, репозиторий, гигиена (≈5 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R0.1 | JDK toolchain и воспроизводимость | `kotlin { jvmToolchain(17) }`, `java.toolchain`, `org.gradle.java.installations.auto-download=false`, pin Gradle wrapper + `distributionSha256Sum`; исправить падение на JDK 27 (`P0-9`) | `./gradlew testDebugUnitTest` зелёный на машине без ручного `JAVA_HOME`; в README одна команда | 0.5 |
| R0.2 | Обновление тулчейна | `compileSdk/targetSdk = 36` (`P0-1`), AGP/Gradle/Kotlin/Compose BOM/lifecycle/navigation — актуальные стабильные через version catalog; прочитать behavior changes 35/36 (edge-to-edge, FGS, predictive back) | `assembleDebug` + `assembleRelease` на SDK 36; приложение запускается на API 36 и на API 26 | 1.5 |
| R0.3 | Release-сборка | R8 + `shrinkResources` (`P0-2`, `O12`), `versionCode/versionName` из `version.properties`, `bundleRelease`, `resConfigs("en","ru")`, `signingConfig` только при наличии `keystore.properties` с понятной ошибкой (`B23`) | minified release ставится и проходит smoke (старт, навигация, сервис, смена иконки); AAB < 4 МБ | 1.5 |
| R0.4 | Git и гигиена репозитория | `git init`, первый коммит текущего состояния, `.gitignore` (build/, dist/, .kotlin/, *.apk, *.aab), убрать артефакты из индекса (`O15`); ветки `main`/`feature/*` | Чистый `git status`; артефакты не отслеживаются | 0.5 |
| R0.5 | Статический анализ | Lint (`abortOnError`, `warningsAsErrors`, baseline только для легаси), detekt (конфиг в `config/detekt/`), ktlint через spotless; правила `HardcodedText`/`MissingTranslation` включить после R1.3 | `./gradlew lintDebug detekt spotlessCheck` зелёные | 1 |

**Итог R0:** сборка воспроизводима, релиз технически возможен (но ещё не продуктовый).

---

### R1. Корректность, потоки, двуязычность (≈9 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R1.1 | Смена суток без датчика | `Clock` (интерфейс + системная реализация), закрытие дня при старте приложения, в репозитории и периодической задачей `WorkManager`; правила для пропущенных дней (`P0-3`, `B15`, `O4`) | Тесты: переход через полночь без событий; телефон выключен 3 дня; `resetToday` после смены суток не портит историю (`B17`) | 2 |
| R1.2 | Потоки датчиков и запись | `HandlerThread` + `registerListener(..., handler)`, буферизация шагов, флаш раз в 5–10 с и в `onDestroy`, без `prefs.apply()` на каждый шаг (`P0-4`, `O1`, `O2`) | StrictMode в debug не фиксирует I/O в main; 1000 шагов → корректное число строк, kill процесса не теряет данные | 2 |
| R1.3 | Ресурсы и локализация | Все 85 строк → `strings.xml` + `values-ru` (`P0-8`), плюралы для шагов/дней/ккал, `@StringRes` в `StepSourceType`/`AppIcon`, локаль в форматтерах, `resConfigs`, `localeConfig`, переключатель языка в настройках (`B7`, `B13`) | `grep '"[А-Яа-я]' app/src/main` → 0; lint `MissingTranslation`=error; оба языка проверены на устройстве | 3 |
| R1.4 | Форматтеры и потокобезопасность | Убрать общий `NumberFormat` (`P0-5`, `O5`), форматирование по текущей локали, даты через локаль, никаких конкатенаций (`B7`) | Тест форматирования en/ru для чисел и дат, в т.ч. из фонового потока | 0.5 |
| R1.5 | Разрешения и состояния трекинга | Rationale, отказ, «не спрашивать», ссылка в настройки приложения, индикатор «подсчёт выключен»; сервис сам проверяет `ACTIVITY_RECOGNITION`; никаких повторных автозапросов (`P0-6`, `P0-7`, `B1`, `B2`) | Сценарии: разрешение выдано / отклонено / отклонено навсегда / отозвано в настройках — UI честно показывает состояние | 2 |
| R1.6 | Ошибки вместо тишины | `runCatching` → `Result` + английский лог + видимая ошибка (`L2`), `BootReceiver` проверяет разрешение и логирует (`B3`), `AppIconManager` сообщает о неудаче | Ни один отказ не проглатывается; тесты/логи подтверждают | 0.5 |

**Итог R1:** приложение перестаёт «врать» о состоянии, данные за день не теряются, UI на двух
языках.

---

### R2. Данные и домен (≈10 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R2.1 | Room для истории | `steps_day(date TEXT PK, steps, updated_at)`, DAO, `exportSchema`, миграции, retention 365 дн., запись пропущенных дней как 0 (`B14`, `B15`, `B18`) | Migration-тесты, импорт старой строки истории ровно один раз | 2.5 |
| R2.2 | DataStore Proto для настроек | Схема `Settings` + `schema_version`, миграция из SharedPreferences, типизированные потоки, атомарные `updateData` (`B14`) | Тест идемпотентной миграции; значения сохраняются после перезапуска/обновления | 2 |
| R2.3 | Типы вместо примитивов | `Sensitivity`, `Goal`, `Weight`, `StepLength` как `value class` с валидацией; единый `SettingsSpec` (диапазон/шаг/подпись/формат) как источник правды для слайдеров и валидации (`L3`, `L4`, `L5`) | Невозможно создать значение вне диапазона; UI и репозиторий берут диапазоны из одного места | 1.5 |
| R2.4 | Доменные модели и мапперы | `StepDay(LocalDate, Int)`, `Map<LocalDate, Int>` вместо строк (`A9`), мапперы entity↔domain↔ui | Ни один слой выше data не видит `String`-дату | 1 |
| R2.5 | Use cases и UiState | `GetTodayUiState`, `BuildReport`, `CalculateMetrics` (дистанция, калории, прогресс) — чистые и покрытые тестами; один `UiState` на экран, `combine` + `stateIn` (`A4`, `A5`) | В composable нет арифметики; тесты метрик и отчёта | 2 |
| R2.6 | Буферизация и идемпотентность записи | Repository — единственный владелец состояния; убрать тройное хранение (`_todaySteps` + prefs + `StepCounter.State`) (`O2`, `A9`) | Повторная запись не двоит шаги; kill между флашами не теряет данные | 1 |

**Итог R2:** данные в нормальном хранилище, домен типизирован и покрыт тестами.

---

### R3. Архитектура и UI-основа (≈12 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R3.1 | Модульная структура | `:core:{model,data,sensor,tracking,designsystem}`, `:feature:*` (`A10`); правила зависимостей; `internal` наружу не течёт | `./gradlew projects` соответствует схеме; сборка инкрементальная, циклов нет | 3 |
| R3.2 | Hilt | `@HiltAndroidApp`, `@HiltViewModel`, модули для репозиториев/Clock/SensorGateway; убрать поля из `StopokhodApplication` и касты `application as` (`A1`, `A11`) | Ни одного `lateinit` в Application/Service/Activity; тесты подменяют зависимости | 2 |
| R3.3 | Strategy источников шагов | `StepSource` + `StepCounterSource`/`StepDetectorSource`/`AccelerometerSource`, `StepSourceFactory`, `SensorGateway` (`A3`, `O1`) | Сервис ≤ 120 строк и не знает типов датчиков; стратегии тестируются с fake-gateway | 2 |
| R3.4 | TrackingState и сервис | `sealed TrackingState` вместо `StepSourceType.NONE` (`A8`), «Стоп/Старт» подсчёта (`B4`), корректный `stopForeground`, идемпотентный `onStartCommand`, нотификация из ресурсов с актуальным числом (`O9`, `B6`) | На экране «Сегодня» видно реальное состояние; нотификация не показывает 0 на старте | 1.5 |
| R3.5 | Навигация type-safe | `@Serializable` routes, deep link из нотификации на «Сегодня» (`A7`) | Нет строковых маршрутов; переход из нотификации проверен | 1 |
| R3.6 | Тема и превью | DayNight-тема + SplashScreen API (`B8`), `Typography`/`Shapes` (`B9`), dynamic color как опция, monochrome-иконка (`B10`), `@Preview` для всех экранов и состояний (`B11`), `@Immutable`/`ImmutableList` (`O10`), `LazyColumn` в отчёте (`O8`) | Нет inline-цветов/`fontSize`; превью для en/ru/light/dark/fontScale | 2.5 |
| R3.7 | Доступность | `semantics`/`contentDescription` для графиков и кнопок, `testTag`, цели ≥48dp, проверка TalkBack и 200 % шрифта (`B12`) | Accessibility Scanner без critical; TalkBack проходит все экраны | 1 |

**Итог R3:** архитектура соответствует современным практикам, UI-основа готова к продуктовой
полировке.

---

### R4. Качество и процесс (≈8 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R4.1 | Тестовая база | Turbine, `coroutines-test`, fakes (`FakeClock`, `FakeSensorGateway`), Robolectric для хранилищ, migration-тесты, Compose UI-тесты (`B20`, `P0-10`) | ≥ 120 тестов, покрытие `core:*` ≥ 70 %, тесты детерминированы и офлайн | 3 |
| R4.2 | CI | GitHub Actions: lint, detekt, spotless, unit, assemble, артефакты отчётов; матрица API 26 + актуальный на эмуляторе (`B19`) | PR не мержится с красным CI; время ≤ 30 мин | 1.5 |
| R4.3 | Screenshot-тесты | Roborazzi: en/ru × light/dark × fontScale, эталоны в репозитории | Диффы в PR, эталоны обновляются явной командой | 1.5 |
| R4.4 | Производительность | `profileinstaller` + baseline profile, macrobenchmark холодного старта и скролла отчёта (`O13`) | Budget зафиксирован, регрессия ловится в CI | 1 |
| R4.5 | Наблюдаемость | Crash reporting с opt-out, без PII/шагов; события аналитики только opt-in (`B21`) | Отчёт о крашах сервиса виден, приватность описана | 1 |

**Итог R4:** изменения защищены тестами и автоматикой, регрессии видны.

---

### R5. Продуктовая полировка и релиз (≈6 дн)

| ID | Задача | Детали | Приёмка | Оценка |
|---|---|---|---|---|
| R5.1 | Экспорт и удаление данных | CSV-экспорт, «удалить все данные», правила бэкапа `dataExtractionRules`/`fullBackupContent` (`B16`, `B18`, `A12`) | Экспорт открывается, удаление очищает Room/DataStore и UI | 1.5 |
| R5.2 | Политика и Play | Privacy policy, Data Safety (activity data), обоснование `ACTIVITY_RECOGNITION`, content rating, листинг en+ru со скриншотами | Черновик в Play Console проходит предупреждения | 1.5 |
| R5.3 | Полировка UX | Пустые состояния, ошибки, объяснение «шаги до первого запуска не восстанавливаются» (`B16`), обучение разрешениям, splash | Продуктовый ревью пройден | 1.5 |
| R5.4 | Релиз | Внутренний трек → закрытый → продакшн; чек-лист из `android-release-quality` §10 | Обновление с предыдущей версии без потери данных | 1.5 |

---

## 5. Трассировка находок аудита → задачи

| Находка | Задачи |
|---|---|
| P0-1 targetSdk | R0.2 |
| P0-2 release/R8/AAB/versionCode | R0.3 |
| P0-3 смена суток | R1.1, R2.1 |
| P0-4 main thread датчиков | R1.2, R3.3 |
| P0-5 NumberFormat | R1.4 |
| P0-6 BootReceiver/FGS | R1.5, R1.6 |
| P0-7 UX разрешений | R1.5 |
| P0-8 строки/локализация | R1.3 |
| P0-9 JDK/toolchain | R0.1 |
| P0-10 тесты | R4.1, R2.5 |
| A1 сервис-локатор | R3.2 |
| A2 «data» не слой | R2.4, R3.1 |
| A3 god service | R3.3, R3.4 |
| A4 нет UDF | R2.5 |
| A5 god ViewModel | R2.5, R2.6 |
| A6 один VM | R2.5, R3.1 |
| A7 строковая навигация | R3.5 |
| A8 NONE в двух смыслах | R3.4 |
| A9 String-даты / LocalDate.now | R1.1, R2.3, R2.4 |
| A10 нет модулей/internal | R3.1 |
| A11 инициализация в Application | R2.5, R3.2 |
| A12 allowBackup | R5.1 |
| L1 lateinit | R3.2, R3.4 |
| L2 runCatching | R1.6 |
| L3 диапазоны/типы | R2.3 |
| L4 магические числа | R2.3 |
| L5 Float/Int | R2.3, R2.5 |
| L6 UI-строки в enum | R1.3 |
| L7 sentinel-значения | R2.4 |
| L8 compilerOptions | R0.5 |
| L9 object-логика | R2.3 |
| L10 debug в main | R0.3 (src/debug), R5.3 |
| O1 датчики в main | R1.2 |
| O2 запись на каждый шаг | R1.2, R2.6 |
| O3 инициализация на старте | R1.5, R3.2 |
| O4 Clock/LocalDate.now | R1.1 |
| O5 NumberFormat | R1.4 |
| O6 аллокации в hot path | R3.3 (сохранить) |
| O7 лишние лейблы отчёта | R2.5 |
| O8 30 строк в Column | R3.6 |
| O9 нотификация | R3.4 |
| O10 Compose stability | R3.6 |
| O11 slider | R3.6 |
| O12 R8/ресурсы | R0.3 |
| O13 baseline profile | R4.4 |
| O14 AAB/сплиты | R0.3 |
| O15 dist/ в репо | R0.4 |
| B1 разрешения UX | R1.5 |
| B2 сервис не проверяет разрешение | R1.5 |
| B3 FGS из BOOT_COMPLETED | R1.6 |
| B4 нет «Стоп» | R3.4 |
| B5 Doze/OEM | R5.3 |
| B6 START_STICKY/stopForeground | R3.4 |
| B7 строки/плюралы | R1.3 |
| B8 тема/splash | R3.6 |
| B9 typography/shapes/dynamic color | R3.6 |
| B10 monochrome-иконка | R3.6 |
| B11 previews | R3.6, R4.3 |
| B12 доступность | R3.7 |
| B13 predictive back/localeConfig | R0.2, R1.3 |
| B14 история в SharedPreferences | R2.1, R2.2 |
| B15 пропущенные дни | R1.1, R2.1 |
| B16 данные до первого запуска | R5.3 |
| B17 resetToday | R1.1 |
| B18 экспорт/удаление | R5.1 |
| B19 CI/статический анализ | R0.5, R4.2 |
| B20 тесты | R4.1, R4.3 |
| B21 crash/политики | R4.5, R5.2 |
| B22 debug-инструменты | R4.1 (StrictMode, LeakCanary) |
| B23 signing config | R0.3 |
| B24 устаревшие версии | R0.2 |

---

## 5.1. Продуктовый бэклог (R6)

Идеи развития после завершения R0–R5. Статусы обновляются по мере реализации.

| Задача | Статус | Описание / критерии готовности |
|---|---|---|
| R6.1 Виджет на домашний экран | ✅ | Glance 1.2.0, 2×2: кольцо прогресса с процентом, шаги за сегодня и цель; клик открывает приложение; light/dark цвета из `Stopokhod*Colors`; обновление через `StepsWidgetUpdater` (conflate + throttle 10 с, пока жив процесс, плюс системный период 30 мин) и при resume `MainActivity`; 30-минутный `updatePeriodMillis`; проверено на эмуляторе (light/dark, данные 11 500 шагов, цель 10 000) |
| R6.2 Календарь-хитмап за 30 дней | ✅ | В «Отчёте» под «Последние 30 дней»: сетка пн–вс с ведущими пустыми ячейками, день месяца, 4 уровня выполнения цели (`0`, `<50%`, `50–99%`, `100%+`), легенда, рамка и жирный шрифт для сегодня, `contentDescription` на каждую ячейку (`дата: шаги, % от цели`); уровни считаются в `ReportUiState` через `CalculateMetrics`; тесты маппинга и экрана |
| R6.3 Серия дней и празднование цели | ✅ | `BuildGoalStreak` в `:core:model` считает серию из истории и живой строки за сегодня (не хранится: смена цели честно пересчитывает серию, недопройденный сегодня не рвёт серию, пропущенный день рвёт); `TodayUiState.streakDays`/`goalReached`, `TodayEvent.GoalReached` эмитится только на переходе (открытие экрана с уже выполненной целью молчит), на «Сегодня» — плюральная подпись серии, бейдж «Цель выполнена!» с масштабной анимацией и haptic feedback; 9 тестов на границы серии + тесты ViewModel/экрана |
| R6.4 Онбординг разрешений и батареи | ✅ | Первый запуск: полноэкранный `OnboardingScreen` в `:app` объясняет физическую активность, уведомления и батарею до системных диалогов; `OnboardingViewModel` читает `settings.current()` (без мигания дефолтом) и хранит флаг `onboarding_completed = 15` в proto; автозапрос разрешения в `MainActivity` ждёт окончания онбординга и срабатывает один раз за процесс; в «Информации» — кнопка «Открыть настройки батареи» (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с фолбэком в настройки приложения, без запроса `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) и обновлённый текст про OEM-энергосбережение; тесты экрана и VM онбординга, репозитория и Info |
| R6.5 Детали дня по тапу | ✅ | `DayDetail` + `dayDetailOf()` (живая строка за сегодня, история за прошлые дни, `CalculateMetrics` для дистанции/калорий/процента); `ReportViewModel.selectDay/clearSelection`; тап по столбику недели, ячейке календаря и строке дня открывает `ModalBottomSheet` с шагами, дистанцией, калориями и % дневной цели; у всех трёх целей `clickable` с `onClickLabel` и `contentDescription`, кнопка «Закрыть»; тесты ViewModel, маппинга, экрана и a11y |
| R6.6 Health Connect (opt-in) | ✅ | `connect-client` 1.1.0; `HealthConnectGateway` (статус, разрешения, чтение дневных сумм шагов, запись агрегатов) + `AndroidHealthConnectGateway` (обёртка над `HealthConnectClient`, вынесена из покрытия); `DefaultHealthConnectSync`: импорт только прошлых дней, где у приложения 0 шагов, а в Health Connect > 0 (не перезаписывает свои дни, закрывает B16), экспорт истории и живой строки сегодня, всё только при opt-in `health_connect_enabled = 17` в proto; отдельный экран `HealthConnectScreen` (`HealthConnectDestination`) из «Настройки → Health Connect»: статус провайдера, объяснение и приватность, кнопка «Разрешить в Health Connect» (системный диалог через `PermissionController`), импорт/экспорт/выключение, сообщения о результате; в манифесте `health.READ_STEPS`/`WRITE_STEPS`, `<queries>` пакета Health Connect и intent-filter `ACTION_SHOW_PERMISSIONS_RATIONALE` (открывает PRIVACY); тесты `DefaultHealthConnectSync`, ViewModel и экрана, скриншоты; обновлены `PRIVACY.md` и `docs/play/data-safety.md` |
| R6.7 Ручная корректировка и импорт CSV | ✅ | `StepRepository.setDaySteps(date, steps)` (прошлый день пишется сразу, сегодняшний обновляет живой счётчик с сохранением raw-базы, будущие дни отклоняются, значение зажимается) и `importDays(days)`; `StepHistoryCsv.parse()` — строгий разбор с BOM/LF/CRLF, проверкой заголовка, ISO-дат, диапазона и дублей с номером строки; `DataManagement.readHistoryCsv()` читает файл через SAF с лимитом размера и отклоняет будущие даты; в настройках — кнопка «Импорт CSV» с диалогом подтверждения (сколько дней и диапазон дат) и сообщениями об успехе/ошибке; в карточке дня отчёта — редактирование шагов с валидацией 0..1 000 000 и ошибкой сохранения; попутно в отчёте список «Последние 30 дней» по умолчанию скрывает дни с 0 шагов, галочка «Показывать дни с 0 шагов» хранится в proto (`show_empty_days = 16`) |
| R6.9 Тренировка и калибровка шага | ✅ | Вкладка «Тренировка»: два вида — «Свободная» (дистанция по шагам) и «По кругу» (длина круга вводится вручную, по умолчанию 400 м, цель по кругам, автокруг включён по умолчанию + ручная кнопка «Круг»; дистанция круга и его средняя скорость точные); шаги, скорость (км/ч, м/мин), темп шагов (шаг/мин), график дистанции/скорости, история в Room v3 (`workout_session` с kind/lap_length_m/goal_laps, `workout_lap`, `workout_sample`, миграции 1→2 и 2→3); отдельный foreground-сервис `:core:workout` снимает датчики при паузе/финише; калибровка длины шага в «Профиле» по введённому расстоянию (2+ раунда, медиана, разброс, сброс к 75 см); без GPS; тесты движка, репозитория, ViewModel, экранов и скриншоты |
| R6.10 Маршрут на карте и GPS | ✅ | Необязательная запись маршрута по галочке (GPS через платформенный `LocationManager`, разрешения FINE/COARSE + FGS `location`), точки в Room v4 (`workout_track_point`, миграция 3→4), кнопка «Показать маршрут» в деталях с картой на Compose Canvas (тайлы с кешем, панорама/зум/fit, старт/финиш, атрибуция, офлайн-режим без подложки); провайдеры OpenStreetMap/OpenTopoMap и CARTO/Google с пользовательским API-ключом в «Настройки → Карта»; шаринг ссылок, внешние Google/Яндекс Карты и сохранение GPX; частота точек (экономно/обычно/подробно) в настройках; переключатель GPS-дистанции/скорости для «Свободной» тренировки; справка в «Информации»; приватность и Data Safety обновлены |
| R6.8 Энергосбережение акселерометра | ✅ | `AccelerometerPowerPolicy` (чистая машина состояний, покой 2 мин без шага → сон) и `RestingAccelerometerSource`: после покоя акселерометр снимается с регистрации и взводится одноразовый `TYPE_SIGNIFICANT_MOTION`, по событию акселерометр возвращается; при отказе регистрации significant motion источник остаётся на акселерометре (не «глохнет»); `StepSourceFactory` выбирает его только при `hasAccelerometer && hasSignificantMotion`, тип источника для UI остаётся `ACCELEROMETER`; обновлена справка в «Информации»; 13 тестов политики и источника. Замер расхода батареи на реальном устройстве (`dumpsys batterystats`) остаётся ручным пунктом релизного чек-листа: в AVD нет `TYPE_SIGNIFICANT_MOTION` |
| R6.11 График тренировки: курсор, зум и справка | ✅ | Курсор по тапу или горизонтальному перетаскиванию на общем графике дистанции и скорости: подпись точки «время · дистанция · скорость» (`chartReadoutAt`, интерполяция между сэмплами), вертикальная линия и точка на обеих сериях, `contentDescription` с выбранной точкой; кнопки «−»/«+» (`chartZoomLevels`, шаг ×2) приближают общую ось времени до окна в 5 минут (`ChartWindow`, зум вокруг курсора или центра); при зуме перетаскивание сдвигает окно, на 1× двигает курсор; горизонтальный жест по карточке графика не перелистывает тренировки в деталях; юнит-тесты `chartReadoutAt`, уровней зума и окна, Compose-тесты курсора, зума и свайпа; кнопка справки на блоках стала тихой тональной иконкой-кнопкой 32 dp в touch-target 48 dp; настройки акселерометра и напоминаний вынесены из свёрнутой «Карты и маршрута» в видимую группу «Тренировка → Движение и напоминания» |
| R7 UI/UX-аудит | ✅ | Полный разбор интерфейса (`docs/UI_AUDIT.md`) и пакет правок (`docs/UI_FIX_PLAN.md`, 45 пунктов): контраст AA и полная M3-схема, тёплая палитра и семантические цвета, типографическая шкала и токены отступов, плоские карточки; «Сегодня» (правка шагов, тап по кольцу, статус-точка, компактный баннер, фикс `canRequest` после «Not now»), «Отчёт» (пустое состояние с CTA, линия цели, объединённый лучший день, календарь 48 dp и локаль), «Тренировка» (закреплённые Пауза/Завершить, 4 метрики, раздельные графики, чистые детали), карта (подписанные кнопки + меню, легенда, theme-aware плашка), настройки (группы, строки данных, snackbar ошибок, Health Connect со свитчем), профиль-хаб и «Информация» без лишних датчиков, доступные `SwitchRow`/слайдеры, виджет 2×1; 4 новых регрессионных теста, обновлены Compose-тесты, 32+ Roborazzi-эталона, скриншоты README и Play, `docs/social-preview.png` |

---

## 5.2. Бэклог R8: акселерометр, остановки и маршруты

Задачи по полезному использованию акселерометра во время тренировок. Базовая запись уже
сделана (R8.0); остальные задачи независимы и могут браться по приоритету.

| Задача | Статус | Описание / критерии готовности |
|---|---|---|
| R8.0 Базовая запись движения | ✅ | Настройка «Записывать акселерометр» в «Настройки → Тренировка → Движение и напоминания» (вместе с высокой частотой и напоминаниями, вынесена из свёрнутой «Карты и маршрута»; включена по умолчанию, proto `accelerometer_recording_disabled = 27`); `AndroidAccelerometerMonitor` снимает `TYPE_ACCELEROMETER` ~10 Гц на sensor-handler потоке, считает `|a|−g`; `WorkoutEngine` пишет RMS `motionMps2` в каждый 5-секундный `WorkoutSample`; Room v7 (`workout_sample.motion_mps2`), JSON `samples[].motionMps2`, тесты и остановка датчика на паузе/финише |
| R8.1 Валидация GPS и пропусков по акселерометру | ✅ | Сравнивать движение по GPS с `motionMps2`/сырым сигналом: помечать «призрачные» GPS-сегменты (GPS показывает движение, акселерометр — покой) и подтверждать реальное движение внутри GPS-пропусков. Сырые точки не удалять, хранить флаг/уверенность; показывать на карте/в деталях «движение подтверждено»/«не подтверждено», не считать такой участок достоверным расстоянием. Модель — чистая функция с порогами (окно, порог покоя), тесты на синтетике: покой, ходьба, машина, глушение GPS |
| R8.2 Определение транспорта и тип маршрута | ✅ | Классифицировать `WALK / BIKE / CAR` по шагам и каденции, RMS/пикам акселерометра и скорости GPS; использовать как подтверждение иконки машины (сейчас `vehicleSuspected` только по скорости ≥45 км/ч), добавить иконку велосипеда и тип в историю/детали. Не смешивать с `WorkoutKind` (`FREE/LAPS`), хранить отдельным полем с миграцией Room и additive-полем JSON, обновить справку и тесты; акселерометр должен ловить транспорт и при глушении GPS |
| R8.3 Авто-остановки и время пребывания | ✅ | Определять остановки без ручной паузы/этапа: пользователь долго находится в небольшом радиусе (старт: 50 м, 3 мин), даже если внутри магазина/дома продолжает ходить (шаги и акселерометр активны). GPS-дрейф и глушение не должны давать ложные остановки; для остановки хранить старт/конец, длительность, шаги/дистанцию внутри, координату и радиус. Показывать в деталях и на карте («Остановка · 12 мин»), не исключать время из тренировки и не искажать дистанцию; сохранять в Room/JSON (миграция), пороги — константы/настройки; тесты на сценарии «магазин», «дом», «светофор», «глушение GPS» |
| R8.4 Терминология и ручные отметки в FREE | ✅ | В «Свободной» тренировке переименовать кнопку «Круг» в «Этап» (и строки «Этап 1», «Этапы»), в режиме «По кругу» оставить «Круг/Круги» (это стадионный круг с длиной); автоматические стоянки называть «Остановка». Обновить en/ru-строки (`Stage`/`Stages`, `Stop`), справку, подписи карты, тесты и скриншоты; данные и `WorkoutLap`/`WorkoutKind` не ломать, для старых FREE-сессий показывать «Этапы» |
| R8.5 Пиковые ускорения, ориентация и частота | ✅ | Дополнительно к RMS хранить пиковое ускорение, число пиков выше порога, при наличии — линейное ускорение/`RotationVector` для проекции на оси и оценки боковых ускорений. Высокая частота (50–100 Гц) только по явному режиму/настройке с бюджетом батареи; писать только агрегаты, не сырой поток; поля additive в JSON/БД, тесты и замер батареи на устройстве |
| R8.6 Авто-пауза и предупреждения о несоответствии датчиков | ✅ | Если тренировка активна, но акселерометр и шаги показывают долгий покой — предлагать авто-паузу/напоминание (настраиваемо); обратное — шаги/движение есть, датчик шагов молчит. Не путать с остановкой из R8.3: остановка — часть маршрута, пауза — исключение времени. Предупреждения не должны срабатывать в машине на светофоре и при глушении GPS; тесты и ручная проверка на устройстве |
| R8.7 Отображение и экспорт движения/остановок | ✅ | В деталях тренировки показывать энергию движения/подтверждение GPS и список остановок с временем пребывания; в JSON-экспорт добавить остановки и агрегаты движения, в GPX/KML — метки остановок (опционально); обновить `docs/PROTOCOL.md`, `PRIVACY.md`, тесты импорта/экспорта и скриншоты. Сырые 10-Гц данные не экспортировать |

**Порядок-предложение:** R8.1 → R8.4 (быстрый UX-эффект) → R8.3 → R8.2 → R8.7 → R8.6 → R8.5.

**Терминология для R8.4 (черновик):** в походах — «точка маршрута», «контрольная точка (КП)»,
«путевая точка», «привал/стоянка», участок между ними — «этап/переход»; в велоспорте —
«контрольная точка/чекпоинт», «отсечка/сплит», «этап» (в многодневке), «круг» — только
трек/стадион; в трекинговых приложениях — «waypoint/POI». Для приложения предлагается:
кнопка FREE — «Этап» (коротко и точно для закрываемого участка), список — «Этапы», LAPS —
«Круг/Круги», автоматические стоянки — «Остановка».

---

Технические решения R7 (UI/UX-аудит):

- **Тема**: `StopokhodLightColors.primary = #C2410C` (5.18:1 с белым), `BrandOrange` оставлен
  только для декоративных заливок; `ColorScheme` задана полностью (тёплые `secondaryContainer`,
  `surfaceContainer*`, `outline*`, `tertiary*`, `error*`). Семантические роли
  (`success`, `chartDistance`, `chartSpeed`, `markerStart`, `markerFinish`) вынесены в
  `ExtendedColors`/`LocalExtendedColors`. Полная типографическая шкала — в `Type.kt`, токены
  отступов — в `Spacing.kt`/`Dimensions`, карточки и плитки плоские (`Surface` без elevation).
- **Оболочка**: `MainScreen` центрирует контент в `widthIn(max = 640.dp)`; `i` и шестерёнка
  остались только на «Сегодня», «Профиль» — хаб со строками «Настройки» и «Помощь и
  информация». Флаг «разрешение уже запрашивали» хранится в приватном `SharedPreferences`
  (`permission_state`, запись с IO-потока) и различает «ещё не спрашивали» и «запретили
  навсегда» (`PermissionUiState.of`). `setKeepOnScreenCondition` держит сплэш до ответа
  онбординга.
- **Отчёт**: `ReportUiState` больше не зависит от `WorkoutRepository` (мёртвая средняя скорость
  удалена), добавлены `goalFraction` и `weekdayOrder` (`WeekFields.of(locale)`); календарь
  строится от первого дня недели локали, ячейка — 48 dp с внутренней плашкой 34 dp и точкой для
  GOAL; пустое состояние эксклюзивно и ведёт на «Сегодня».
- **Тренировка**: нижняя панель `ActiveControls` вынесена в `Surface` поверх `LazyColumn`
  (контент получает нижний отступ 112 dp); live-плитки — 4 ключевых метрики; `WorkoutChart`
  рисует два независимых спарклайна; диалоги вынесены в `WorkoutDialogs.kt`.
- **Карта**: `RouteShareButtons` — две подписанные кнопки + `DropdownMenu` для копирования и
  внешних карт; плашка атрибуции на `surface.copy(alpha = 0.88f)` с `onSurfaceVariant`, легенда с
  цветными точками; длительность подписана.
- **Прочее**: `SwitchRow` (toggleable-строка, `Role.Switch`, 48 dp) в настройках, тренировке,
  Health Connect и отладке; `SettingSlider` отдаёт `stateDescription`; `TaggedSnackbarHost` для
  ошибок сохранения; `DayDetailSheet` с `imePadding`; `PermissionCard` — компактный баннер;
  `setTodaySteps` на «Сегодня» пишет через `setDaySteps` и показывает ошибку; виджет 2×1
  разводит шаги и процент по вертикали.
- **Проверка**: `ThemeContrastTest` (WCAG AA для ключевых пар light/dark + «тёплость»
  контейнеров), `PermissionUiStateTest`; обновлены Compose-тесты (тач-цель календаря, sticky-
  панель, пустой отчёт, строки данных, меню карты, snackbar, слайдер); перегенерированы все
  Roborazzi-эталоны (фон через `Surface(background)`), обновлены `docs/screenshot-*.png`,
  `docs/play/screenshots/*`, `docs/social-preview.png`; гейты `testDebugUnitTest`,
  `:core:model:test`, `lintDebug`, `detekt`, `spotlessCheck`, `verifyRoborazziDebug` зелёные.

## 6. Двуязычность: отдельный трек (внутри R1.3, R3.6, R5.2)

**Правила:** en — базовый `values/`, ru — `values-ru/`; паритет ключей обязателен; все числа,
даты, единицы и плюралы — через ресурсы и локаль; язык приложения переключается в настройках
(System / English / Русский) и хранится в DataStore.

**Словарь ключей (фрагмент, чтобы не изобретать заново):**

| Ключ | en | ru |
|---|---|---|
| `app_name` | Stopokhod | Стопоход |
| `nav_today` / `nav_report` / `nav_profile` | Today / Report / Profile | Сегодня / Отчёт / Профиль |
| `settings_title` | Settings | Настройки |
| `steps_count` (plurals) | %d step / %d steps | %d шаг / %d шага / %d шагов |
| `today_goal_of` | of %1$s steps | из %1$s шагов |
| `metric_distance` / `metric_calories` | Distance / Burned | Дистанция / Сожжено |
| `source_step_counter` / `_step_detector` / `_accelerometer` / `_none` | Hardware step counter / Step detector / Accelerometer (computed) / No step sensor | Аппаратный счётчик шагов / Детектор шагов / Акселерометр (расчёт) / Нет датчика шагов |
| `tracking_running` / `tracking_off` / `tracking_permission_required` | Tracking · %1$s / Tracking is off / Permission required | Подсчёт · %1$s / Подсчёт выключен / Нужно разрешение |
| `permission_rationale_body` | … | … |
| `error_no_sensor` | No step sensor on this device | На этом телефоне нет датчика шагов |
| `action_stop_tracking` / `action_export_csv` / `action_delete_all_data` | Stop tracking / Export CSV / Delete all data | Остановить подсчёт / Экспорт CSV / Удалить все данные |

**Проверки:** `lint MissingTranslation` = error; `@Preview(locale="ru")` для каждого экрана;
ручной прогон en/ru × light/dark × 100 %/200 % шрифта; псевдолокаль для проверки обрезки;
скриншоты листинга на обоих языках.

---

## 7. Риски и меры

| Риск | Мера |
|---|---|
| Миграция данных теряет историю пользователей | Идемпотентный импорт + тест на «грязной» установке + старые prefs не удаляются в первом релизе |
| R8 ломает reflection (Room/Hilt/serialization) | `-keep` правила, smoke minified-сборки в R0.3, тест release-варианта в CI |
| Bump `targetSdk` 36 меняет поведение (edge-to-edge, FGS) | Отдельная задача R0.2 с прогоном матрицы устройств/эмуляторов |
| Модуляризация ломает сборку | R3.1 выполняется после зелёного CI (R4.2 переносится раньше при необходимости) |
| Датчики нельзя проверить в CI | Контракт `SensorGateway` + fake; ручной чек-лист на устройстве |
| Эмулятор без step counter маскирует баги | Тест-план с реальным устройством для релизных кандидатов |
| Нехватка времени на всё | Порядок R0 → R1 → R2 обязателен; R3–R5 можно вести параллельно после R2 |

---

## 8. Порядок исполнения и контроль

```
R0.1 → R0.4 → R0.2 → R0.3 → R0.5 → R1.1 → R1.2 → R1.3 → R1.4 → R1.5 → R1.6
     → R2.1 → R2.2 → R2.3 → R2.6 → R2.4 → R2.5
     → R3.1 → R3.2 → R3.3 → R3.4 → R3.5 → R3.6 → R3.7
     → R4.1 → R4.2 → R4.3 → R4.4 → R4.5
     → R5.1 → R5.2 → R5.3 → R5.4
```

- После каждого этапа — демо на устройстве и обновление `docs/AUDIT.md` (что закрыто).
- Ветка на задачу: `feature/r1-1-day-rollover` (английский, kebab-case).
- Коммит: `feat(tracking): close day without sensor events` — Conventional Commits, английский.
- Definition of Done на задачу — `AGENTS.md` §5.

**Суммарная оценка:** ≈50 человеко-дней; при одном разработчике — 10–11 недель, при
параллельной работе над R3–R5 после R2 — 7–8 недель.

---

## 9. Чек-лист «готово к продакшену»

- [ ] `./gradlew lint detekt spotlessCheck testDebugUnitTest assembleRelease bundleRelease` зелёные в CI на JDK 17.
- [ ] `targetSdk` = требование Play; AAB < 4 МБ; R8 включён; baseline profile есть.
- [ ] 0 захардкоженных строк; en/ru-паритет; плюралы корректны для обоих языков.
- [ ] Нет I/O и логики датчиков в main thread; StrictMode чист.
- [ ] Смена суток, ребут, отзыв разрешения, kill процесса — покрыты тестами и проверены вручную.
- [ ] Пользователь всегда видит состояние: разрешение, трекинг, ошибку; есть «Стоп» и удаление данных.
- [ ] Данные: Room + DataStore, миграции протестированы, обновление с прошлой версии без потерь.
- [ ] Доступность: TalkBack, 200 % шрифт, контраст, RTL — проверено.
- [ ] Crash reporting и приватность настроены; Data Safety заполнен; листинг на en и ru.
- [ ] Релиз прошёл внутренний → закрытый → продакшн-трек.
