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
| `widget` | frontend | Glance widgets and receivers (v1.1: goal progress) |
| `notify` (v1.1) | backend | `ClarityNotifier : Notifier`: channels, notification building, PendingIntents |
| `tile` (v1.1) | backend | `ClarityTileService` (Quick Settings tile) |
| `data/db` (v1.1) | database | Schema v2 + migration, app/ledger/backup DAOs |
| `data/backup` (v1.1) | backend | `BackupRepositoryImpl`; crypto in `security/BackupCrypto` |

Layering: `ui` → `domain` ← `data`/`work`/`widget`/`security`/`notify`/`tile`. `domain/model` and `domain/repository`
depend on nothing but Kotlin, `java.time`, coroutines `Flow` and `java.io`; the single exception is
`android.graphics.Bitmap` in `AppInfoResolver.loadIcon`. `ui` never touches `data`
directly; it reads repositories from `appGraph` / `featureGraph` inside ViewModel factories.

v1.1 contracts live in new files so the v1.0 ones stay source-compatible: `domain/repository/FeatureRepositories.kt`
(interfaces and `FeatureGraph`) and `domain/model/{AppUsageModels,GoalModels,WellbeingModels,ReportAndInsightModels,NotificationModels,BackupModels}.kt`.
`DefaultAppGraph` implements **both** `AppGraph` and `FeatureGraph`; code gets the v1.1 part from `context.featureGraph` (`App.kt`).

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
| junit, androidx-test (`runner`, `ext:junit`, espresso), compose `ui-test-junit4` (+ `ui-test-manifest` in debug) | Unit and instrumented tests (`AndroidJUnitRunner`) |

v1.1 adds **no library**: notifications use `NotificationManagerCompat` (core-ktx), the tile is a framework `TileService`, backup
crypto is JCA (`PBKDF2WithHmacSHA256`, `AES/GCM/NoPadding`) with `java.util.zip.GZIP*`, file access is the Storage Access Framework
(`ActivityResultContracts.CreateDocument/OpenDocument`, no storage permission), icons come from `PackageManager` (no image loader).
Argon2id was considered and rejected: it needs a native library, PBKDF2-HMAC-SHA256 ships with Android.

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
  Declared permissions: `PACKAGE_USAGE_STATS` (Usage Access, granted by the user in system settings), `USE_BIOMETRIC` and, since v1.1,
  `POST_NOTIFICATIONS` (runtime-requested, optional). Nothing else: no `QUERY_ALL_PACKAGES`, no exact-alarm, boot or storage permissions.
- **Encrypted database**: SQLCipher (AES-256). The passphrase is 32 random bytes from `SecureRandom`, wrapped with an AES-256-GCM key
  generated in the **Android Keystore** (`AndroidKeyStore`, alias `clarity_db_wrap_key`, non-exportable, `setUserAuthenticationRequired(false)`
  so background workers can open the DB; StrongBox requested when available, with fallback). The wrapped blob (IV + ciphertext) lives in
  `noBackupFilesDir/db.key`. The passphrase exists in memory only while opening the database and is zeroed afterwards.
- **App lock**: optional, `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`; locked on cold start and after 30 s in background;
  content is replaced by `LockScreen` (and `FLAG_SECURE` is set while locked and in the recents screenshot) so it is never composed before unlock.
  The lock guards the UI; the database stays Keystore-protected regardless.
- **No backups**: `allowBackup=false`, `data_extraction_rules.xml` and `backup_rules.xml` exclude every domain; key file is in `noBackupFilesDir`.
- **Exported components**: only `MainActivity` (launcher), the two widget receivers and, since v1.1, `ClarityTileService`
  (exported only with `android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"` and the `QS_TILE` filter). Library components merged by
  AndroidX (WorkManager, profileinstaller) keep their own protections. Notification taps use explicit-intent `PendingIntent.FLAG_IMMUTABLE` to `MainActivity`.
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

## 9. Database schema (version 1; version 2 is in section 13)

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
v1.1 adds JVM tests for every new use case (section 24) and the backup round trip (section 21).

---

# Clarity v1.1

The app is installed with real data: **extend, never rewrite**. Existing behaviour, tables, settings keys and screens keep working; every
v1.1 contract is additive.

## 12. Build and test setup (v1.1)

- `versionCode` 2, `versionName` "1.1.0". Release: R8 (`isMinifyEnabled` + `isShrinkResources`), no `signingConfig` (FAE signs).
- `app_name` is **generated** (`resValue`, `buildFeatures.resValues = true`): release "Clarity", debug "Clarity (debug)". It is not in `strings.xml` or
  hardcoded in the manifest. Debug has `applicationIdSuffix ".debug"` and `versionNameSuffix "-debug"` so it installs next to the release app (separate data).
- `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`; `androidTestImplementation`: `androidx.test:runner`, `androidx.test.ext:junit`,
  espresso-core, `ui-test-junit4` (Compose BOM); `debugImplementation`: `ui-test-manifest`.
- Versions are unchanged from v1.0 (AGP 9.0.0, Kotlin 2.2.21, Compose BOM 2025.11.01); only `androidx-test-runner` was added to the catalog.
- Manifest additions: `POST_NOTIFICATIONS`, `<queries>` (MAIN+LAUNCHER and MAIN+HOME intents, see section 14), `ClarityTileService`.

## 13. Database schema version 2 and migration (database agent)

`Schema.VERSION = 2`. `Migrations.ALL` gets one step `1 → 2` (purely additive, `CREATE TABLE IF NOT EXISTS`; no table of v1 is touched, so all history survives):

- `app_daily(epoch_day INTEGER NOT NULL, package_name TEXT NOT NULL, foreground_ms INTEGER NOT NULL, first_after_unlock INTEGER NOT NULL, PRIMARY KEY(epoch_day, package_name))` + index on `package_name`
- `notification_ledger(kind INTEGER NOT NULL, epoch_day INTEGER NOT NULL, PRIMARY KEY(kind, epoch_day))` (`kind` is stored as the explicit codes GOAL_SCREEN_TIME=1, GOAL_UNLOCKS=2, BEDTIME_REMINDER=3, WEEKLY_REPORT=4, never as the enum ordinal)

Rules: export `app/schemas/.../2.json`; add a migration test that opens a v1 database containing rows and checks they are intact after upgrade; `Schema.ALL_TABLES` includes
both new tables; `applyRetention()` also deletes `app_daily` and ledger rows older than the window; `deleteAll()` also wipes both. No destructive fallback, ever.
Existing days have no per-app rows (raw events were never stored): per-app data starts with what the OS still keeps at first sync/backfill after the update.

## 14. Feature 1 — Per-app breakdown

- **Source**: `AppEventSource` (`data/usage/AppUsageEventSource`) reads `UsageEvents` `ACTIVITY_RESUMED` → `AppEventType.FOREGROUND` and `ACTIVITY_PAUSED`/`ACTIVITY_STOPPED` →
  `BACKGROUND` (package name + timestamp only). `launcherPackages()` resolves the HOME activities (`PackageManager.queryIntentActivities` with `CATEGORY_HOME`).
- **Calculator** (`domain/usecase/AppUsageCalculator`, pure): input = app events + the existing `RawUsageEvent`s + launcher packages + zone. Per package and local day:
  `foregroundMs` = sum of foreground intervals clipped to screen-on time and split at midnight (an interval left open is closed by the next BACKGROUND of that package,
  `SCREEN_NON_INTERACTIVE`, shutdown, or the query end); launcher packages are ignored. `firstAfterUnlockCount` = for each unlock (`KEYGUARD_HIDDEN`, deduplicated like `DayAggregator`), the first
  non-launcher `FOREGROUND` within 60 s after it; no app inside 60 s means the unlock is not attributed. Sorted by `foregroundMs` descending, then package.
- **Repository**: `AppUsageRepository` (`data/repository/AppUsageRepositoryImpl`) writes `app_daily` in one transaction per sync, reusing the cursor window of `UsageRepository.sync()`.
  `SyncWorker` calls `usageRepository.sync()`, then `appUsageRepository.sync()`; app open calls both `backfill()`s.
- **Names and icons**: `AppInfoResolver` (`data/usage/PackageAppInfoResolver`) calls `PackageManager.getApplicationInfo` / `loadLabel` / `loadIcon` **only** for packages present in `app_daily` of the visible
  range. Android 11+ hides non-visible packages, so the manifest declares `<queries>` for the LAUNCHER and HOME intents (a narrow visibility declaration, not `QUERY_ALL_PACKAGES`). A package that cannot be
  resolved gets `AppInfo(label = packageName, isInstalled = false)`. Icons: `Drawable.toBitmap(sizePx, sizePx)` on `Dispatchers.IO`, cached in an `LruCache<String, Bitmap>` (about 4 MB).
- **UI** (`ui/screens/apps`): `TopAppsCard` on Today (top 5 apps: icon, name, time, a proportional bar, "n unlocks started here"; "See all apps" opens `AppsScreen` for the selected day);
  tapping a row opens `AppDetailScreen` with the 7-day bar chart (`AppTrend`), average per day and first-after-unlock total. Per-day: Today's day selection / Trends day selection passes a `LocalDate`.
  Icons load lazily per visible row (`produceState` + `appInfoResolver.loadIcon`), placeholder = rounded glass tile with the first letter.

## 15. Feature 2 — Daily goals with gentle nudges

- Settings: `WellbeingSettings.goals` (`GoalSettings`, both `null` = off by default). Bounds: 15 min–16 h, 5–500 unlocks. Editor: `GoalsScreen` (Settings → Goals and reminders; also the `DEST_GOALS` link), wheel/slider
  pickers with an "Off" choice. Changing a limit never deletes history.
- Progress: `GoalsRepository.observeProgress(date)` combines `UsageRepository.observeDay` and the settings; `GoalProgress.fraction` drives a thin progress bar on Today (`GoalsCard`, shown only when a goal is active, spring-animated)
  and the widgets (`WidgetSnapshot.goalProgress`, small widget: one line "42% of goal"; medium: two bars). Exceeded is `current > limit`; the bar stops at 100 % and turns to a calm accent, never red.
- Nudge: `SyncWorker` (every ≤ 15 min, after sync) calls `goalsRepository.notifyIfExceeded()`: for each active goal that is exceeded today, if `notifier.canPost()` and `notificationLedger.tryClaim(kind, today)` is true →
  `notifier.postGoalExceeded(progress)`. **At most one notification per goal per day**; no repeats, no escalation, no sound/vibration (channel `clarity_goals`, `IMPORTANCE_LOW`). If the permission is missing nothing is
  claimed or posted (so granting it later the same day can still deliver the single note). The foreground app does not post while Clarity is visible (the UI already shows it).
- Streaks: `GoalStreakCalculator` (pure) over `observeHistory` days with data; shown on Today (small flame-less "n days in a row" chip) and in the weekly report.

## 16. Feature 3 — Bedtime wind-down

- Settings: `WellbeingSettings.bedtime` (`BedtimeSettings`: `enabled`, `bedtime` (default 23:00), `reminderLeadMinutes` ∈ {15, 30, 45, 60, 90}); the reminder time shown to the user is `reminderTime`.
  UI: `WindDownSettingsCard` on the Sleep screen (time picker via Material 3 `TimePicker` in a glass dialog) and in Settings.
- Reminder: unique one-off work `clarity_bedtime_reminder` (`BedtimeReminderWorker`) with an initial delay to the next occurrence of `reminderTime` (DST-safe: computed with `ZonedDateTime` in the default zone). When it runs it posts
  `notifier.postBedtimeReminder(bedtime)` (claimed in the ledger once per day with `BEDTIME_REMINDER`), then enqueues the next day. Scheduling is inexact (no exact-alarm permission): expect up to a few minutes' delay.
  Re-applied by `NudgeScheduler.apply` on every settings change and by `ensureNudgesScheduled()` at app start.
- After-bedtime count: `AfterBedtimeCalculator` (pure; `WindDownRepositoryImpl`) uses stored `screen_session` and `unlock` rows. Rules are in the KDoc of `AfterBedtimeUsage`
  (bedtime ≥ 12:00 belongs to the previous evening; the night ends at the sleep window end, else bedtime + 8 h; sessions clipped; unlocks counted inside). It reads the *effective* window (user correction wins).
  Shown on the Sleep screen under the night timeline (`AfterBedtimeCard`: minutes, unlocks, and the explanation line) and as "Recent nights" list. Off state shows `wind_down_after_off`.

## 17. Feature 4 — Sleep insights

All from `SleepRepository.observeSleepRange` (so user corrections are included) and the sleep target setting. `SleepInsightsCalculator` (pure):

- Points: for each night with a window, local bedtime/wake minute of day (`SleepRegularityPoint`). Wake = `SleepWindow.endMs`.
- Consistency (`SleepConsistency`, 7 and 30 days ending today): population standard deviation (minutes) of `bedtimeOffsetFrom18h` and of `wakeMinuteOfDay` (wake times cluster in the morning, no wrapping needed);
  score formula in the KDoc of `SleepConsistency`; needs ≥ 3 nights, otherwise `null` and the UI shows `sleep_consistency_need_more`. Levels: ≥ 80 regular, 60–79 fairly, < 60 irregular.
- Debt (`SleepDebt`): last 7 days, nights with data only, target = `WellbeingSettings.sleepTargetMs` (default 8 h, steps of 15 min, 5–12 h). The UI always shows the numbers behind the statement (`sleep_debt_explain`).
- Regularity chart (`ui/components/RegularityChart`): up to 30 nights, bedtime and wake as two dot/line series on a 18:00-based axis, drawn on one `Canvas`, touch shows `sleep_regularity_tooltip`.
- UI: `SleepInsightsSection` below the night timeline on the Sleep screen.

## 18. Feature 5 — Weekly report card

- Report week = Monday..Sunday; `WeeklyReport.latestWeekEnd(today)` is the most recent Sunday ≤ today. `WeeklyReportRepository.observeReport(weekEnd)` computes from `daily_stats` (+ sleep, goal streaks);
  nothing new is stored. Metrics: totals/averages (days with data only), unlocks, calmest and busiest day (least/most screen time, need ≥ 2 days), average sleep, goal streaks, change vs previous week (`screenTimeChangePercent`, `unlocksChangePercent`; `null` without previous data).
- Screen: `WeeklyReportScreen` (route `weekly_report/{weekEndEpochDay}`), glass cards, arrows for previous/next week (never beyond the latest week end). Entry points: Today card "Weekly report" (visible from Sunday evening to the next Saturday) and Settings.
- Notification: unique work `clarity_weekly_report` (`WeeklyReportWorker`), Sunday 18:00 local (`WeeklyReport.NOTIFY_TIME`), claimed once per week via the ledger (`WEEKLY_REPORT`, day = Sunday). Posts only when
  `weeklyReportNotificationEnabled`, the week has data and `canPost()`. Tapping opens `MainActivity` with `AppLinks.DEST_WEEKLY_REPORT` and `EXTRA_WEEK_END_EPOCH_DAY` (applied after unlock when the app lock is on).

## 19. Feature 6 — Insights

`InsightsCalculator` (pure) over the last 30 days of `daily_stats` + `app_daily`. Shown only when `daysOfData ≥ 7` (`InsightsReport.isAvailable`), otherwise a quiet hint (`insights_needs_data`). Each insight card shows a headline and the numbers behind it:

- `PeakUnlockHour`: the hour with the most unlocks summed over `hourlyUnlocks`; ties choose the earlier hour; needs ≥ 20 unlocks.
- `WeekdayVsWeekend`: average screen time Mon–Fri vs Sat–Sun, days with data only, needs ≥ 2 days of each kind; "about the same" when the difference is < 10 %.
- `FollowingApp`: the package with the highest summed `firstAfterUnlockCount` (needs ≥ 10 attributed unlocks); the label is resolved with `AppInfoResolver`.
UI: `InsightsSection` (1–3 glass cards) on Today and Trends. Insights never use judgemental or medical wording.

## 20. Feature 7 — Quick Settings tile

`com.kritarth.clarity.tile.ClarityTileService : TileService`, declared in the manifest with `android:exported="true"`, `android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"`, the `QS_TILE` intent filter and
`ACTIVE_TILE=true`. `onStartListening()` (main thread) launches a coroutine on a service-scoped `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` that loads today's totals via `WidgetSnapshotProvider`
(database work on IO inside the repositories), then sets `qsTile.label` = "Clarity", `subtitle` = `tile_subtitle` ("2h 14m · 38 unlocks") and `state = STATE_ACTIVE` (or `tile_needs_access` + `STATE_INACTIVE` without Usage Access)
and calls `updateTile()`. The scope is cancelled in `onDestroy()`. `SyncWorker` calls `TileService.requestListeningState(context, ComponentName(context, ClarityTileService::class.java))` after each sync.
`onClick()` opens `MainActivity`: `startActivityAndCollapse(PendingIntent)` on API 34+, `startActivityAndCollapse(Intent)` below (annotated `@Suppress("DEPRECATION")` with a comment); the intent is explicit, `FLAG_ACTIVITY_NEW_TASK`.
With the app lock on the tile shows only the totals the widgets already show; opening Clarity requires unlock as usual.

## 21. Feature 8 — Encrypted backup and restore

- Format: `BackupFormat` in `domain/model/BackupModels.kt` is authoritative (magic `CLRB`, version, KDF id, iterations, salt, nonce, ciphertext+tag; header = AAD). **PBKDF2-HMAC-SHA256, 600 000 iterations**,
  random 16-byte salt, random 12-byte nonce (both `SecureRandom`, new for each export), AES-256-GCM. Iterations are read from the header but must be within 100 000–5 000 000.
- Classes: `security/BackupCrypto` (derive key, encrypt, decrypt; `Dispatchers.Default`; zeroes the key bytes and the password `CharArray`), `domain/usecase/BackupCodec` (pure: `BackupData` ⇄ GZIP(`DataOutputStream`) bytes, sections in this order:
  `createdAtMs`, daily stats, sessions, unlocks, sleep windows (with source), `app_daily`; each section is a count then fixed-width fields; strings are modified UTF-8 via `writeUTF`; decoding enforces counts ≤ 5 000 000 and
  `BackupFormat.MAX_PLAINTEXT_BYTES`), `data/backup/BackupRepositoryImpl : BackupRepository`.
- Export: the UI picks the destination with `ActivityResultContracts.CreateDocument(BackupFormat.MIME_TYPE)` and `BackupFormat.suggestedFileName(today)`, asks for a password twice (≥ `MIN_PASSWORD_LENGTH`, shown strength-free, no hints stored),
  then calls `export(output, password)` in `viewModelScope`; progress is indeterminate. The password lives only in a `CharArray` and is never logged, stored or put in saved state.
- Restore: `OpenDocument(arrayOf("*/*"))` → password → `inspect()` validates magic, version, KDF/iterations, GCM tag and payload structure **without changing data** → confirmation dialog showing days, date range and creation date
  (`backup_restore_confirm_*`) → `restore()` decrypts again and replaces `screen_session`, `daily_stats`, `unlock`, `sleep_window`, `app_daily` in **one transaction** (any failure rolls back, existing data untouched), deletes the sync cursor,
  then runs `usageRepository.backfill()` + `appUsageRepository.backfill()` + `widgetRefresher.updateAll()`. A backfilled day must never replace a restored day that is more complete (compare `complete` and totals). Settings are not part of a backup.
- Errors are `BackupException(BackupError)`: wrong password and a tampered file are indistinguishable by design (`WRONG_PASSWORD_OR_CORRUPT`). Verification: JVM round-trip, wrong password, flipped header byte, flipped ciphertext byte, truncated file, future version.
- Not network: files are written/read only through the picker's streams; the user decides where the file goes.

## 22. Notifications and scheduling (shared)

- Channels (`NotificationChannels`): `clarity_goals`, `clarity_wind_down`, `clarity_weekly`, all `IMPORTANCE_LOW`, no vibration, no badge, `VISIBILITY_PRIVATE`. Small icon `R.drawable.ic_donut_large`. Texts are in `strings.xml` (`notif_*`, `wind_down_notification_*`, `report_notification_*`, `channel_*`).
- Permission: `POST_NOTIFICATIONS` is requested **in context** with `ActivityResultContracts.RequestPermission` the first time the user sets a goal, enables wind-down or keeps the weekly report on from the explainer dialog (`notifications_permission_*`).
  A denial is respected: no re-prompting loop; Settings shows `notifications_denied_hint` with an "Open notification settings" action (`Settings.ACTION_APP_NOTIFICATION_SETTINGS`). Every post is guarded by `Notifier.canPost()`.
- Dedup: `NotificationLedger.tryClaim` (table `notification_ledger`), pruned to 14 days after each sync. No notification is ever posted twice for the same (kind, day).
- Scheduling: WorkManager only; unique names `clarity_sync` (existing), `clarity_sync_now` (existing), `clarity_nudge_setup`, `clarity_bedtime_reminder`, `clarity_weekly_report`. Workers extend `CoroutineWorker`, are listed in the R8 rules via the existing `ListenableWorker` rule.
  Exceptions propagate exactly as in `SyncWorker` (log class and message only, never usage data).

## 23. Navigation and UI contract

- Tabs unchanged (Today, Trends, Sleep, Settings). New destinations (NavHost routes): `apps/{epochDay}`, `app/{packageName}/{epochDay}`, `goals`, `weekly_report/{weekEndEpochDay}`, `wind_down`, `backup`.
  `MainActivity` maps `AppLinks.EXTRA_DESTINATION` (cold start and `onNewIntent`) to these routes.
- New composables follow the glass language (`ui/components`): `GlassCard`, springs from `ClarityMotion`, no allocation in draw paths, `LazyColumn` keys (`packageName`, date), charts on a single `Canvas`,
  `graphicsLayer` for animated values, content descriptions on every chart and icon (`apps_a11y_icon`, `*_summary` strings). Only today's visible rows load icons. No `Modifier.blur` on scrolling content.
- Progress/ring colours for goals use the existing accent gradient; exceeded goals use the calm secondary accent, never alarm red.

## 24. Class contract v1.1 (exact names)

| Class (package `com.kritarth.clarity.…`) | Kind / implements | Owner |
|---|---|---|
| `domain.model.*` (`AppUsageEntry`, `AppDayUsage`, `AppTrend`, `AppInfo`, `RawAppEvent`, `GoalSettings`, `GoalProgress`, `DailyGoalResult`, `GoalStreaks`, `BedtimeSettings`, `WellbeingSettings`, `AfterBedtimeUsage`, `SleepConsistency`, `SleepDebt`, `SleepInsights`, `WeeklyReport`, `Insight`, `InsightsReport`, `BackupFormat`, `BackupData`, `NotificationKind`, `AppLinks`) | contracts, exist | architecture |
| `domain.repository.FeatureRepositories.kt` (`AppEventSource`, `AppInfoResolver`, `AppUsageRepository`, `WellbeingSettingsRepository`, `GoalsRepository`, `WindDownRepository`, `SleepInsightsRepository`, `WeeklyReportRepository`, `InsightsRepository`, `BackupRepository`, `NotificationLedger`, `Notifier`, `NudgeScheduler`, `FeatureGraph`) | contracts, exist | architecture |
| `data.DefaultAppGraph` | now `: AppGraph, FeatureGraph` (all `by lazy`) | backend |
| `data.usage.AppUsageEventSource` | `AppEventSource` | backend |
| `data.usage.PackageAppInfoResolver` | `AppInfoResolver` | backend |
| `data.repository.AppUsageRepositoryImpl`, `WellbeingSettingsRepositoryImpl` (DataStore file `wellbeing`, constructor takes `onChanged: (WellbeingSettings) -> Unit` wired to `nudgeScheduler.apply`), `GoalsRepositoryImpl`, `WindDownRepositoryImpl`, `SleepInsightsRepositoryImpl`, `WeeklyReportRepositoryImpl`, `InsightsRepositoryImpl`, `NotificationLedgerImpl` | implementations | backend |
| `data.backup.BackupRepositoryImpl`, `security.BackupCrypto`, `domain.usecase.BackupCodec` | backup | backend |
| `domain.usecase.AppUsageCalculator`, `GoalStreakCalculator`, `AfterBedtimeCalculator`, `SleepInsightsCalculator`, `WeeklyReportCalculator`, `InsightsCalculator` | pure, JVM-tested | backend |
| `data.db.ClarityDatabase` + `Schema`/`Migrations` v2, DAOs for `app_daily`, `notification_ledger`, backup read/replace | database | database |
| `notify.ClarityNotifier` | `Notifier` | backend |
| `work.NudgeSetupWorker`, `work.BedtimeReminderWorker`, `work.WeeklyReportWorker` (`CoroutineWorker`), `work.NudgeWorkScheduler` | `NudgeScheduler` | backend |
| `work.SyncWorker` (extended) | also: `appUsageRepository.sync()`, `goalsRepository.notifyIfExceeded()`, ledger prune, tile refresh | backend |
| `tile.ClarityTileService` | `TileService`, declared in the manifest | backend |
| `ui.screens.apps.{AppsScreen, AppDetailScreen, AppsViewModel, AppDetailViewModel}`, `ui.screens.goals.{GoalsScreen, GoalsViewModel}`, `ui.screens.report.{WeeklyReportScreen, WeeklyReportViewModel}`, `ui.screens.backup.{BackupScreen, BackupViewModel}`, `ui.screens.sleep.WindDownSettingsCard` | frontend | frontend |
| `ui.components.{TopAppsCard, GoalsCard, InsightsSection, AfterBedtimeCard, SleepInsightsSection, RegularityChart, AppIcon}` | composables | design/frontend |
| `MainActivity` (extended) | handles `AppLinks` intents, `onNewIntent` | frontend |
| `widget.WidgetContent` (extended) | renders `WidgetSnapshot.goalProgress` | frontend |

Existing v1.0 classes keep their names and behaviour. Unit tests required: every pure use case above, the 1 → 2 migration (instrumented or Robolectric-free JVM test of the SQL via the helper), `BackupCodec` and `BackupCrypto` round trip.
