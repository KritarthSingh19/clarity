# Clarity — Architecture

Private digital-wellbeing app (package `com.kritarth.clarity`), single `:app` module, Kotlin + Jetpack Compose
(Material 3 as a base, custom glass design system on top). minSdk 31, target/compile SDK 36. Every agent
codes against the contracts in `domain/` and creates exactly the classes listed in "Class contract".

## 1. Package layout (`app/src/main/java/com/kritarth/clarity/`)

| Package | Owner | Contents |
|---|---|---|
| `/` (root) | architecture | `App.kt` (Application + `Context.appGraph`); `MainActivity` (frontend) |
| `data/db` | database | SQLCipher-backed database, schema, DAOs-by-hand, key provider usage |
| `data/usage` | backend | `UsageStatsEventSource` (reads UsageStatsManager) |
| `data/repository` | backend | Implementations of every `domain/repository` interface |
| `data/` | backend | `DefaultAppGraph` (manual DI) |
| `domain/model` | architecture | Immutable data classes / enums (contracts) |
| `domain/repository` | architecture | Repository + service interfaces, `AppGraph` (contracts) |
| `domain/usecase` | backend | Pure logic: session derivation, daily aggregation, wake time, sleep estimation, trend summary, widget snapshot, CSV formatting |
| `work` | backend | WorkManager workers and `WorkScheduler` |
| `security` | backend | Keystore key wrapping, DB passphrase provider, biometric authenticator, `AppLockControllerImpl` |
| `ui/theme` | design | Colors, gradients, typography, spring specs, `ClarityTheme`, glass tokens |
| `ui/components` | design | Glass card, blurred bottom bar, hero ring, charts, timeline, shared composables |
| `ui/screens` | frontend | Today, Trends, Sleep, Settings, lock and onboarding screens + ViewModels |
| `widget` | frontend | Glance widgets and receivers |

Layering: `ui` → `domain` ← `data`/`work`/`widget`/`security`. `domain/model` and `domain/repository`
depend on nothing but Kotlin, `java.time`, coroutines `Flow` and `java.io`. `ui` never touches `data`
directly; it reads repositories from `appGraph` inside ViewModel factories.

## 2. Resources other agents must create (the manifest references them)

| Resource | Who | Notes |
|---|---|---|
| `@style/Theme.Clarity` (`res/values/themes.xml`) | design/frontend | Parent `android:Theme.Material.NoActionBar` in `values/`, light variant in `values-notnight/` (parent `android:Theme.Material.Light.NoActionBar`) or equivalent; transparent-safe window background |
| `@mipmap/ic_launcher`, `@mipmap/ic_launcher_round` | design | Adaptive icons (`mipmap-anydpi/`, foreground/background drawables) |
| `@xml/clarity_widget_small_info` | frontend | `<appwidget-provider>`: 2x2 cells (`minWidth=110dp`, `minHeight=110dp`, `targetCellWidth=2`, `targetCellHeight=2`), `initialLayout=@layout/glance_default_loading_layout`, `updatePeriodMillis=0`, `description=@string/widget_small_description`, `resizeMode=none` |
| `@xml/clarity_widget_medium_info` | frontend | 4x2 cells (`minWidth=250dp`, `minHeight=110dp`, `targetCellWidth=4`, `targetCellHeight=2`), `updatePeriodMillis=0`, `description=@string/widget_medium_description` |

Strings: all user-visible text lives in `res/values/strings.xml` (owned by architecture; already contains the
names used by every screen and widget). Request additions from the architecture agent.

## 3. Class contract (exact names)

- `com.kritarth.clarity.App` — `Application`; exists. `val Context.appGraph: AppGraph`.
- `com.kritarth.clarity.MainActivity` — **extends `androidx.fragment.app.FragmentActivity`** (required by
  `BiometricPrompt`), `setContent { ClarityTheme { ClarityApp(...) } }`, `enableEdgeToEdge()`. Exported launcher.
- `com.kritarth.clarity.data.DefaultAppGraph(context: Context) : AppGraph` — everything built with `by lazy`;
  its constructor must not open the database or touch the Keystore.
- `com.kritarth.clarity.data.usage.UsageStatsEventSource : UsageEventSource`
- `com.kritarth.clarity.data.db.ClarityDatabase` (SQLCipher `SupportOpenHelperFactory` + `androidx.sqlite`
  `SupportSQLiteOpenHelper`; hand-written DAO classes; no Room/KSP)
- `com.kritarth.clarity.data.repository.UsageRepositoryImpl`, `SleepRepositoryImpl`, `SettingsRepositoryImpl`
  (DataStore Preferences), `DataRepositoryImpl`
- `com.kritarth.clarity.security.KeystoreKeyManager`, `DatabasePassphraseProvider`,
  `BiometricAuthenticator`, `AppLockControllerImpl : AppLockController`
- `com.kritarth.clarity.work.SyncWorker : CoroutineWorker`, `com.kritarth.clarity.work.WorkScheduler : BackgroundScheduler`
- `com.kritarth.clarity.widget.ClaritySmallWidget : GlanceAppWidget`, `ClaritySmallWidgetReceiver : GlanceAppWidgetReceiver`,
  `ClarityMediumWidget : GlanceAppWidget`, `ClarityMediumWidgetReceiver : GlanceAppWidgetReceiver`,
  `GlanceWidgetRefresher : WidgetRefresher` — receivers are declared in the manifest under these names.
- `com.kritarth.clarity.ui.theme.ClarityTheme`
- `com.kritarth.clarity.ui.screens.{today.TodayScreen, trends.TrendsScreen, sleep.SleepScreen, settings.SettingsScreen, lock.LockScreen, onboarding.UsageAccessScreen}` each with a ViewModel in the same package.
- Use cases in `domain.usecase` (plain classes taking interfaces, unit-testable on the JVM): `SessionBuilder`,
  `DailyStatsCalculator`, `SleepEstimator`, `TrendCalculator`, `WidgetSnapshotProvider`, `CsvFormatter`.

## 4. Dependencies (all from `gradle/libs.versions.toml`)

| Library | Why |
|---|---|
| AGP 9.0 (built-in Kotlin), Kotlin 2.2 + Compose compiler plugin | Build; no kapt/KSP anywhere |
| Compose BOM: ui, foundation, animation, material3, graphics, tooling(-preview) | UI; Material 3 base components, custom glass on top (`Modifier.blur` / `RenderEffect`, available on API 31+) |
| activity-compose, fragment-ktx | `ComponentActivity` host; `FragmentActivity` for BiometricPrompt |
| lifecycle-runtime-compose, lifecycle-viewmodel-compose | `collectAsStateWithLifecycle`, ViewModels |
| navigation-compose | Four-tab navigation |
| work-runtime-ktx | Periodic and one-off sync |
| biometric | App lock (BIOMETRIC_STRONG or DEVICE_CREDENTIAL) |
| datastore-preferences | Settings (non-sensitive) |
| glance-appwidget, glance-material3 | Small and medium widgets |
| sqlcipher-android + androidx.sqlite | Encrypted database (AES-256) behind the standard `SupportSQLiteOpenHelper` API |
| profileinstaller | Installs baseline profile / dex layout for smooth first frames outside Play |
| kotlinx-coroutines-android (+ test) | Concurrency |
| junit, androidx-test, compose ui-test | Tests |

No Room (would need KSP; the schema is tiny), no Hilt (manual `AppGraph`), no chart library (custom Canvas
charts), no image loader, no network library, no analytics/crash SDK.

## 5. Data flow

```
UsageStatsManager ─▶ UsageStatsEventSource ─▶ SessionBuilder ─▶ DailyStatsCalculator ─▶ ClarityDatabase (SQLCipher)
                                                       └────────▶ SleepEstimator ──────▶        │
SyncWorker / App open (backfill) ─▶ UsageRepository.sync()/backfill() ─▶ GlanceWidgetRefresher   │
ViewModels ◀── Flow (observeDay / observeRange / observeSleep) ◀────────────────────────────────┘
```

Definitions (device default time zone, DST-safe: day bounds from `LocalDate.atStartOfDay(zone)`):
- **Session**: SCREEN_INTERACTIVE → next SCREEN_NON_INTERACTIVE (or DEVICE_SHUTDOWN/DEVICE_STARTUP). A session still open
  "now" ends at the query end time. Sessions crossing midnight are split per day for day totals/hourly buckets.
- **Unlock**: KEYGUARD_HIDDEN event; deduplicated within 1 s. **Sessions**: count of sessions starting that day.
- **Longest session**: max (clipped) session duration of the day.
- **Hourly timeline**: 24 buckets of screen-on ms and unlock counts.
- **Wake time**: first unlock (else first screen-on) after the night's sleep window end; if no window, first unlock
  at/after 04:00.
- **Sleep window**: longest gap between consecutive sessions (or session-less span) overlapping 21:00–11:00, clipped to
  that range, minimum 3 h (`SleepWindow.MIN_ESTIMATE_MS`). Keyed by the morning it ends on. User corrections (`SleepSource.USER`)
  are never overwritten.
- **Backfill**: on app open (when Usage Access is granted and on first run) `UsageRepository.backfill()` reads from
  `now - retentionDays` forward in 24 h chunks; the OS usually only returns the last several days, and empty results are fine.
- **Sync**: `sync()` reads from the stored cursor (minus the current day start) to now and rewrites affected days in one transaction.
- **CSV**: format documented on `DataRepository.exportCsv`; written through the Storage Access Framework
  (`ActivityResultContracts.CreateDocument("text/csv")`), no storage permission.

## 6. Threading model

- Main thread: composition, input, animation only. No I/O, no database, no Keystore, no UsageStatsManager calls.
- `Dispatchers.IO` (injected via `withContext` inside repositories, never in ViewModels or composables): database,
  UsageStatsManager, DataStore, CSV. Pure computation (session building, estimation) uses `Dispatchers.Default`.
- Repositories expose `Flow`s (cold, backed by an invalidation tracker the database layer implements) and `suspend` functions;
  every `suspend` function is main-safe.
- ViewModels use `viewModelScope`, convert to `StateFlow` with `stateIn(WhileSubscribed(5_000))`; UI uses
  `collectAsStateWithLifecycle`.
- Writes are serialized by a single `Mutex` in the database layer; one transaction per sync.
- 120 Hz: no allocation in draw/scroll paths, stable immutable UI models, `graphicsLayer` for animated properties
  (phase reads in draw/layout lambdas, not composition), `Modifier.blur` only on small, static backdrops
  (render the blurred gradient once, glass cards use translucent fills + hairline borders + a cached blur layer),
  springs from `ClarityMotion` in `ui/theme`, `LazyColumn` keys everywhere, charts drawn on a single `Canvas`.
- WorkManager: `SyncWorker` (`CoroutineWorker`) runs unique periodic work `clarity_sync` (15 min minimum interval,
  `setRequiresBatteryNotLow(true)`), one-off `clarity_sync_now` on app open/boot; it calls `sync()`, `applyRetention()`, then `widgetRefresher.updateAll()`.
  Exceptions propagate (result `Result.retry()` only for transient database-locked errors, otherwise failure is logged via `Log.e` and rethrown).

## 7. Security model

- **No network**: no `INTERNET`/`ACCESS_NETWORK_STATE` permission, `usesCleartextTraffic=false`, no network libraries, no analytics, no trackers, no ads.
  Declared permissions: `PACKAGE_USAGE_STATS` (Usage Access, granted by the user in system settings) and `USE_BIOMETRIC`. Nothing else.
- **Encrypted database**: SQLCipher (AES-256). The passphrase is 32 random bytes from `SecureRandom`, wrapped with an AES-256-GCM key
  generated in the **Android Keystore** (`AndroidKeyStore`, alias `clarity_db_wrap_key`, non-exportable, `setUserAuthenticationRequired(false)`
  so background workers can open the DB; StrongBox requested when available, with fallback). The wrapped blob (IV + ciphertext) lives in
  `noBackupFilesDir/db.key`. The passphrase exists in memory only while opening the database and is zeroed afterwards.
- **App lock**: optional, `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`; locked on cold start and after 30 s in background;
  content is replaced by `LockScreen` (and `FLAG_SECURE` is set while locked and in the recents screenshot) so it is never composed before unlock.
  The lock guards the UI; the database stays Keystore-protected regardless.
- **No backups**: `allowBackup=false`, `data_extraction_rules.xml` and `backup_rules.xml` exclude every domain; key file is in `noBackupFilesDir`.
- **Exported components**: only `MainActivity` (launcher) and the two widget receivers. Library components merged by AndroidX (WorkManager,
  profileinstaller) keep their own protections.
- **No secrets** in code, resources or Gradle files. The release APK is signed by FAE outside Gradle (no `signingConfig`).
- **Logging**: never log timestamps, counts or any usage data; log only error classes/messages.
- **Release**: R8 with `isMinifyEnabled` + `isShrinkResources`; rules in `app/proguard-rules.pro`.
- **Widgets** show today's totals on the home screen regardless of app lock; the user chooses whether to place them.

## 8. Data retention

- Default 90 days; options 30/90/180/365 (`AppSettings.RETENTION_OPTIONS_DAYS`).
- `applyRetention()` deletes day rows, sessions, and sleep windows older than the window (user sleep corrections included);
  it runs after every periodic sync and immediately when the setting is lowered.
- "Delete all data" wipes every table and the sync cursor in one transaction, then runs `VACUUM`; settings (lock, retention) are kept.
- Raw events are not stored; only derived sessions, daily aggregates and sleep windows.

## 9. Database schema (version 1)

- `screen_session(start_ms INTEGER PRIMARY KEY, end_ms INTEGER NOT NULL)`
- `daily_stats(epoch_day INTEGER PRIMARY KEY, unlocks INTEGER, screen_ms INTEGER, sessions INTEGER, longest_ms INTEGER, wake_ms INTEGER NULL, complete INTEGER, hourly_screen TEXT, hourly_unlocks TEXT)` (hourly columns: 24 comma-separated numbers)
- `unlock(ts_ms INTEGER PRIMARY KEY)`
- `sleep_window(night_epoch_day INTEGER PRIMARY KEY, start_ms INTEGER, end_ms INTEGER, source INTEGER)` (0 estimated, 1 user)
- `meta(key TEXT PRIMARY KEY, value INTEGER)` (e.g. `sync_cursor_ms`)
- Database file `clarity.db` in `noBackupFilesDir`-adjacent `getDatabasePath` (excluded from backup by the rules above).

## 10. Design language (design agent)

Original "glass" look: full-screen vibrant gradient backdrop (animated slow hue drift, paused when not visible), frosted cards
(translucent fill + blur of the backdrop layer + 1 dp gradient hairline + soft shadow), translucent floating bottom bar,
hero ring with spring-animated sweep, light and dark palettes (system-driven), tabular figures for numbers, spring animations for
press, appearance and value changes, edge-to-edge with correct insets, accessible contrast (≥ 4.5:1 for text on glass), content descriptions on charts.

## 11. Verification expectations

JVM unit tests for `SessionBuilder`, `DailyStatsCalculator`, `SleepEstimator` (midnight crossing, DST, open session, <3 h gap),
`TrendCalculator`, `CsvFormatter`; instrumented tests optional. Privacy gate: merged manifest has no network permission and `allowBackup=false`.
