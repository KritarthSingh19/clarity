package com.kritarth.clarity.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.data.backup.BackupRepositoryImpl
import com.kritarth.clarity.data.repository.AppUsageRepositoryImpl
import com.kritarth.clarity.data.repository.DataRepositoryImpl
import com.kritarth.clarity.data.repository.DayAggregator
import com.kritarth.clarity.data.repository.GoalsRepositoryImpl
import com.kritarth.clarity.data.repository.InsightsRepositoryImpl
import com.kritarth.clarity.data.repository.NotificationLedgerImpl
import com.kritarth.clarity.data.repository.SettingsRepositoryImpl
import com.kritarth.clarity.data.repository.SleepInsightsRepositoryImpl
import com.kritarth.clarity.data.repository.SleepRepositoryImpl
import com.kritarth.clarity.data.repository.UsageRepositoryImpl
import com.kritarth.clarity.data.repository.WeeklyReportRepositoryImpl
import com.kritarth.clarity.data.repository.WellbeingSettingsRepositoryImpl
import com.kritarth.clarity.data.repository.WindDownRepositoryImpl
import com.kritarth.clarity.data.usage.AppUsageEventSource
import com.kritarth.clarity.data.usage.PackageAppInfoResolver
import com.kritarth.clarity.data.usage.UsageStatsEventSource
import com.kritarth.clarity.domain.repository.AppEventSource
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.domain.repository.AppLockController
import com.kritarth.clarity.domain.repository.AppUsageRepository
import com.kritarth.clarity.domain.repository.BackgroundScheduler
import com.kritarth.clarity.domain.repository.BackupRepository
import com.kritarth.clarity.domain.repository.DataRepository
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.domain.repository.GoalsRepository
import com.kritarth.clarity.domain.repository.InsightsRepository
import com.kritarth.clarity.domain.repository.NotificationLedger
import com.kritarth.clarity.domain.repository.Notifier
import com.kritarth.clarity.domain.repository.NudgeScheduler
import com.kritarth.clarity.domain.repository.SettingsRepository
import com.kritarth.clarity.domain.repository.SleepInsightsRepository
import com.kritarth.clarity.domain.repository.SleepRepository
import com.kritarth.clarity.domain.repository.UsageEventSource
import com.kritarth.clarity.domain.repository.UsageRepository
import com.kritarth.clarity.domain.repository.WeeklyReportRepository
import com.kritarth.clarity.domain.repository.WellbeingSettingsRepository
import com.kritarth.clarity.domain.repository.WidgetRefresher
import com.kritarth.clarity.domain.repository.WindDownRepository
import com.kritarth.clarity.domain.usecase.AppUsageCalculator
import com.kritarth.clarity.domain.usecase.BackupCodec
import com.kritarth.clarity.domain.usecase.CsvFormatter
import com.kritarth.clarity.domain.usecase.DailyStatsCalculator
import com.kritarth.clarity.domain.usecase.SessionBuilder
import com.kritarth.clarity.domain.usecase.SleepEstimator
import com.kritarth.clarity.notify.ClarityNotifier
import com.kritarth.clarity.security.AppLockControllerImpl
import com.kritarth.clarity.security.BackupCrypto
import com.kritarth.clarity.security.DatabasePassphraseProvider
import com.kritarth.clarity.security.KeystoreKeyManager
import com.kritarth.clarity.widget.GlanceWidgetRefresher
import com.kritarth.clarity.work.NudgeWorkScheduler
import com.kritarth.clarity.work.WorkScheduler
import kotlinx.coroutines.flow.first

/**
 * Manual dependency container. Everything is created lazily: the constructor never opens the database or touches
 * the Keystore, so Application start-up stays cheap and main-safe.
 */
class DefaultAppGraph(context: Context) : AppGraph, FeatureGraph {

    private val appContext: Context = context.applicationContext

    private val keyManager: KeystoreKeyManager by lazy { KeystoreKeyManager() }

    private val passphraseProvider: DatabasePassphraseProvider by lazy {
        DatabasePassphraseProvider(appContext, keyManager)
    }

    private val database: ClarityDatabase by lazy {
        ClarityDatabase(appContext, passphraseProvider = { passphraseProvider.passphrase() })
    }

    private val settingsStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { appContext.preferencesDataStoreFile(SETTINGS_STORE_NAME) },
        )
    }

    private val dayAggregator: DayAggregator by lazy {
        DayAggregator(
            database = database,
            calculator = DailyStatsCalculator(),
            estimator = SleepEstimator(),
            zone = { java.time.ZoneId.systemDefault() },
        )
    }

    override val usageEventSource: UsageEventSource by lazy { UsageStatsEventSource(appContext) }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(settingsStore, pruneRetention = { dataRepository.applyRetention() })
    }

    override val usageRepository: UsageRepository by lazy {
        UsageRepositoryImpl(
            database = database,
            source = usageEventSource,
            aggregator = dayAggregator,
            sessionBuilder = SessionBuilder(),
            retentionDays = { settingsRepository.settings.first().retentionDays },
        )
    }

    override val sleepRepository: SleepRepository by lazy { SleepRepositoryImpl(database, dayAggregator) }

    override val dataRepository: DataRepository by lazy {
        DataRepositoryImpl(database, settingsRepository, CsvFormatter())
    }

    override val appLock: AppLockController by lazy { AppLockControllerImpl() }

    override val scheduler: BackgroundScheduler by lazy { WorkScheduler(appContext) }

    override val widgetRefresher: WidgetRefresher by lazy { GlanceWidgetRefresher(appContext) }

    // ---- v1.1 (FeatureGraph) ----

    private val wellbeingStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { appContext.preferencesDataStoreFile(WELLBEING_STORE_NAME) },
        )
    }

    override val appEventSource: AppEventSource by lazy { AppUsageEventSource(appContext) }

    override val appInfoResolver: AppInfoResolver by lazy { PackageAppInfoResolver(appContext) }

    override val appUsageRepository: AppUsageRepository by lazy {
        AppUsageRepositoryImpl(
            database = database,
            appSource = appEventSource,
            usageSource = usageEventSource,
            calculator = AppUsageCalculator(),
            retentionDays = { settingsRepository.settings.first().retentionDays },
        )
    }

    override val wellbeingSettings: WellbeingSettingsRepository by lazy {
        WellbeingSettingsRepositoryImpl(wellbeingStore, onChanged = { nudgeScheduler.apply(it) })
    }

    override val notificationLedger: NotificationLedger by lazy { NotificationLedgerImpl(database) }

    override val notifier: Notifier by lazy { ClarityNotifier(appContext) }

    override val nudgeScheduler: NudgeScheduler by lazy { NudgeWorkScheduler(appContext) }

    override val goalsRepository: GoalsRepository by lazy {
        GoalsRepositoryImpl(usageRepository, wellbeingSettings, notificationLedger, notifier)
    }

    override val windDownRepository: WindDownRepository by lazy {
        WindDownRepositoryImpl(database, wellbeingSettings)
    }

    override val sleepInsightsRepository: SleepInsightsRepository by lazy {
        SleepInsightsRepositoryImpl(sleepRepository, wellbeingSettings)
    }

    override val weeklyReportRepository: WeeklyReportRepository by lazy {
        WeeklyReportRepositoryImpl(usageRepository, sleepRepository, goalsRepository)
    }

    override val insightsRepository: InsightsRepository by lazy {
        InsightsRepositoryImpl(usageRepository, appUsageRepository)
    }

    override val backupRepository: BackupRepository by lazy {
        BackupRepositoryImpl(
            database = database,
            codec = BackupCodec(),
            crypto = BackupCrypto(),
            usage = usageRepository,
            appUsage = appUsageRepository,
            widgets = widgetRefresher,
        )
    }

    private companion object {
        const val SETTINGS_STORE_NAME = "settings"
        const val WELLBEING_STORE_NAME = "wellbeing"
    }
}
