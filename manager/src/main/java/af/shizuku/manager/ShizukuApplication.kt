package af.shizuku.manager

import af.shizuku.core.ui.ThemeDelegateManager
import af.shizuku.manager.database.ActivityLogManager
import af.shizuku.manager.database.AppContextManager
import af.shizuku.manager.di.appModule
import af.shizuku.manager.service.WatchdogService
import af.shizuku.manager.utils.ActivityLogSettingsImpl
import af.shizuku.manager.utils.AppContextSettingsImpl
import af.shizuku.manager.utils.ShizukuStateMachine
import af.shizuku.manager.utils.ThemeDelegateImpl
import af.shizuku.manager.worker.RemoteDbSyncWorker
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.work.Configuration
import com.airbnb.mvrx.Mavericks
import com.topjohnwu.superuser.Shell
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid
import io.sentry.android.timber.SentryTimberTree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.core.util.BuildUtils.atLeast30
import rikka.material.app.LocaleDelegate
import rikka.shizuku.Shizuku
import timber.log.Timber

class ShizukuApplication :
    Application(),
    Configuration.Provider {

    private val appScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO +
                kotlinx.coroutines.CoroutineExceptionHandler { _, t -> Timber.e(t, "Background task failed") },
        )

    private var peerSyncPrefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var keepAlivePrefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    companion object {
        lateinit var appContext: Context
            private set

        private val startedActivities =
            java.util.concurrent.atomic
                .AtomicInteger()

        fun isOnScreen(): Boolean = startedActivities.get() > 0

        var isAdbNativeAvailable: Boolean = false
            private set

        private val sentrySessionEventCount =
            java.util.concurrent.atomic
                .AtomicInteger(0)
        private const val MAX_SENTRY_EVENTS_PER_SESSION = 5
    }

    private val workManagerTaskExecutor: java.util.concurrent.Executor by lazy {
        val delegate =
            java.util.concurrent.Executors
                .newFixedThreadPool(4)
        java.util.concurrent.Executor { command ->
            delegate.execute {
                try {
                    command.run()
                } catch (t: Throwable) {

                    val lockedStorage =
                        generateSequence(t) { it.cause }.take(8).any {
                            it.message?.contains("direct boot") == true || it.javaClass.simpleName == "SQLiteCantOpenDatabaseException"
                        }
                    if (lockedStorage) {
                        Timber.w(t, "WorkManager task failed before unlock")
                    } else {
                        Timber.e(t, "WorkManager task threw on internal executor")
                    }
                }
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.INFO)
                .setTaskExecutor(workManagerTaskExecutor)
                .build()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        appContext = base

        ShizukuSettings.initialize(base)

        af.shizuku.manager.automation.AICoreAccessibilityHealer
            .recordBaseline(base)
    }

    internal fun initializeSentryEarly() {
        if (BuildConfig.SENTRY_DSN.isEmpty()) {
            Timber.w("Sentry DSN is empty, skipping initialization")
            return
        }

        if (!ShizukuSettings.isCrashReportingEnabled()) {
            Timber.i("Crash reporting is off")
            return
        }
        if (Sentry.isEnabled()) return

        af.shizuku.manager.utils.SentryEventDeduper
            .resetIfWindowExpired()

        if (ShizukuSettings.isSentryLimitReached()) {
            Timber.i("Sentry quota reached, skipping initialization")
            return
        }

        try {
            SentryAndroid.init(this) { options ->
                options.dsn = BuildConfig.SENTRY_DSN

                options.isAttachScreenshot = false
                options.isAttachViewHierarchy = false

                options.isEnableUserInteractionTracing = false
                options.isEnableUserInteractionBreadcrumbs = true
                options.isEnableAutoActivityLifecycleTracing = false

                options.isAnrEnabled = true
                options.anrTimeoutIntervalMillis = 10000L

                options.tracesSampleRate = 0.0
                options.profilesSampleRate = 0.0

                options.release = "shizuku-plus@${BuildConfig.VERSION_NAME}"
                options.environment = if (BuildConfig.DEBUG) "development" else "production"
                options.dist = "${BuildConfig.VERSION_CODE}"

                options.isEnableAutoSessionTracking = true
                options.sessionTrackingIntervalMillis = 30000L

                options.maxBreadcrumbs = 100

                options.setBeforeBreadcrumb { breadcrumb, _ ->
                    breadcrumb.message =
                        af.shizuku.manager.utils.TelemetryScrubber
                            .scrub(breadcrumb.message)
                    breadcrumb
                }

                options.isSendDefaultPii = false

                options.isEnableNdk = true

                options.setBeforeSend { event, _ ->

                    val throwable = event.throwable
                    if (throwable is kotlinx.coroutines.CancellationException) return@setBeforeSend null

                    if (throwable is java.io.EOFException ||
                        throwable is java.net.SocketException ||
                        throwable is java.net.SocketTimeoutException ||
                        throwable is java.net.ConnectException ||
                        throwable is javax.net.ssl.SSLException ||
                        throwable?.javaClass?.simpleName == "AdbKeyException" ||
                        throwable?.javaClass?.simpleName == "AdbInvalidPairingCodeException"
                    ) {
                        return@setBeforeSend null
                    }

                    if (throwable is SecurityException && throwable.message?.contains("is not an attached client") == true) {
                        return@setBeforeSend null
                    }

                    if (!event.isCrashed && throwable is IllegalStateException && throwable.message?.contains("Not an attached client") == true) {
                        return@setBeforeSend null
                    }

                    if (throwable is java.io.FileNotFoundException &&
                        throwable.message?.contains("last_crash") == true
                    ) {
                        return@setBeforeSend null
                    }

                    val simpleName = throwable?.javaClass?.simpleName ?: ""
                    if (simpleName == "BackgroundServiceStartNotAllowedException" ||
                        (
                            throwable is IllegalStateException &&
                                (
                                    throwable.message?.contains("startForegroundService") == true ||

                                        throwable.message?.contains("Not allowed to start service") == true
                                )
                        )
                    ) {
                        return@setBeforeSend null
                    }

                    val message = throwable?.message ?: ""

                    if (simpleName == "KeyStoreException" ||
                        (simpleName == "ProviderException" && message.contains("eystore")) ||
                        message.contains("AndroidKeyStore is unusable") ||
                        message.contains("Keystore operation failed")
                    ) {
                        return@setBeforeSend null
                    }

                    if (simpleName == "SQLiteFullException" ||
                        simpleName == "SQLiteDiskIOException" ||
                        message.contains("ENOSPC") ||
                        message.contains("No space left on device") ||
                        message.contains("disk I/O error")
                    ) {
                        return@setBeforeSend null
                    }

                    if (throwable is SecurityException &&
                        (message.contains("ACCESS_WIFI_STATE") || message.contains("getNetworkCapabilities"))
                    ) {
                        return@setBeforeSend null
                    }

                    if (simpleName == "SQLiteCantOpenDatabaseException" &&
                        throwable?.message?.contains("doesn't exist") == true
                    ) {
                        return@setBeforeSend null
                    }

                    val causes = generateSequence(throwable) { it.cause }.take(8).toList()
                    if (!event.isCrashed &&
                        causes.any {
                            (it.javaClass.simpleName == "SQLiteCantOpenDatabaseException" && it.message?.contains("doesn't exist") == true) ||
                                it.message?.contains("direct boot") == true
                        }
                    ) {
                        return@setBeforeSend null
                    }

                    if (throwable is java.security.KeyStoreException ||
                        throwable is java.security.UnrecoverableKeyException ||
                        simpleName == "KeyPermanentlyInvalidatedException" ||
                        simpleName == "KeyStoreException"
                    ) {
                        return@setBeforeSend null
                    }

                    if (throwable is android.os.DeadObjectException || simpleName == "DeadObjectException") {
                        return@setBeforeSend null
                    }

                    if (!event.isCrashed && causes.any { it is android.os.DeadObjectException }) {
                        return@setBeforeSend null
                    }

                    if (throwable is SecurityException && throwable.message?.contains("is not a changeable permission type") == true) {
                        return@setBeforeSend null
                    }

                    val eventTag = event.exceptions?.firstOrNull()?.type ?: event.throwable?.javaClass?.simpleName ?: "Error"
                    val eventMsg = event.exceptions?.firstOrNull()?.value ?: event.message?.formatted ?: event.throwable?.message ?: ""
                    if (!af.shizuku.manager.utils.SentryEventDeduper
                            .shouldSend(eventTag, eventMsg)
                    ) {
                        return@setBeforeSend null
                    }

                    if (sentrySessionEventCount.incrementAndGet() > MAX_SENTRY_EVENTS_PER_SESSION) {
                        return@setBeforeSend null
                    }

                    if (!af.shizuku.manager.utils.SentryEventDeduper
                            .checkDailyLimitAndIncrement()
                    ) {
                        return@setBeforeSend null
                    }

                    event.setTag("version_name", BuildConfig.VERSION_NAME)
                    event.setTag("version_code", BuildConfig.VERSION_CODE.toString())
                    event.setTag("build_type", if (BuildConfig.DEBUG) "debug" else "release")

                    try {
                        event.setTag("shizuku_state", if (Shizuku.pingBinder()) "connected" else "disconnected")
                        event.setTag("is_rooted", Shell.isAppGrantedRoot().toString())

                        event.setTag("manufacturer", Build.MANUFACTURER)
                        if (af.shizuku.manager.utils.EnvironmentUtils
                                .isSamsung()
                        ) {
                            event.setTag(
                                "oneui_version",
                                af.shizuku.manager.utils.EnvironmentUtils
                                    .getOneUiVersion()
                                    .toString(),
                            )
                        }
                        if (af.shizuku.manager.utils.EnvironmentUtils
                                .isOppo() ||
                            af.shizuku.manager.utils.EnvironmentUtils
                                .isOnePlus()
                        ) {
                            event.setTag(
                                "coloros_version",
                                af.shizuku.manager.utils.EnvironmentUtils
                                    .getColorOsVersion(),
                            )
                        }
                        if (af.shizuku.manager.utils.EnvironmentUtils
                                .isXiaomi()
                        ) {
                            event.setTag(
                                "hyperos_version",
                                af.shizuku.manager.utils.EnvironmentUtils
                                    .getHyperOsVersion(),
                            )
                        }
                        if (af.shizuku.manager.utils.EnvironmentUtils
                                .isTCL()
                        ) {
                            event.setTag("vendor", "tcl")
                        }
                    } catch (_: Exception) {

                    }

                    event.message?.let { m ->
                        m.formatted =
                            af.shizuku.manager.utils.TelemetryScrubber
                                .scrub(m.formatted)
                        m.message =
                            af.shizuku.manager.utils.TelemetryScrubber
                                .scrub(m.message)
                    }
                    event.exceptions?.forEach { ex ->
                        ex.value =
                            af.shizuku.manager.utils.TelemetryScrubber
                                .scrub(ex.value)
                    }

                    if (event.isCrashed) {
                        event.eventId?.let {
                            af.shizuku.manager.utils.CrashHandler
                                .noteSentryEvent(this, it.toString())
                        }
                    }

                    event
                }
            }

            Sentry.setUser(null)
            Sentry.setTag("app_variant", BuildConfig.VERSION_NAME)

            try {
                Timber.plant(
                    io.sentry.android.timber.SentryTimberTree(
                        io.sentry.ScopesAdapter.getInstance(),
                        io.sentry.SentryLevel.ERROR,
                        io.sentry.SentryLevel.INFO,
                    ),
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to plant SentryTimberTree")
            }

            Timber.d("Sentry initialized with release tracking and advanced monitoring")
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize Sentry early")

        }
    }

    private fun initializeStatics() {
        Timber.d("Initializing static components")

        try {
            Shell.setDefaultBuilder(
                Shell.Builder
                    .create()
                    .setFlags(Shell.FLAG_REDIRECT_STDERR)
                    .setTimeout(20),
            )
        } catch (e: IllegalStateException) {
            Timber.w(e, "Default shell builder not set")
        }

        if (Build.VERSION.SDK_INT >= 28) {
            HiddenApiBypass.setHiddenApiExemptions("")
        }

        if (atLeast30) {
            try {
                System.loadLibrary("adb")
                isAdbNativeAvailable = true
                Timber.d("Native library 'adb' loaded successfully")
            } catch (e: UnsatisfiedLinkError) {

                Timber.e(e, "libadb.so failed to load — ADB pairing features disabled")
                Sentry.captureException(RuntimeException("libadb.so failed to load: ${e.message}", e))
            }
        }
    }

    private fun registerIconCacheMaintenance() {
        registerComponentCallbacks(
            object : android.content.ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) {
                    af.shizuku.manager.utils.AppIconCache
                        .trimMemory(level)
                }

                override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}

                @Deprecated("Deprecated in Java", ReplaceWith("onTrimMemory"))
                override fun onLowMemory() {
                    af.shizuku.manager.utils.AppIconCache
                        .trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
                }
            },
        )

        val packageChangeReceiver =
            object : android.content.BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    val packageName = intent.data?.schemeSpecificPart ?: return
                    af.shizuku.manager.utils.AppIconCache
                        .invalidate(packageName)
                }
            }
        val filter =
            android.content.IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            }

        androidx.core.content.ContextCompat.registerReceiver(
            this,
            packageChangeReceiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun initializeManagers() {

        appScope.launch {
            ShizukuStateMachine
                .asFlow()
                .distinctUntilChanged()
                .collect {
                    af.shizuku.manager.service.LegacyRishKeepAliveService
                        .sync(this@ShizukuApplication)
                }
        }

        keepAlivePrefsListener =
            SharedPreferences
                .OnSharedPreferenceChangeListener { _, key ->
                    if (key == ShizukuSettings.Keys.KEY_LEGACY_RISH_KEEPALIVE) {
                        af.shizuku.manager.service.LegacyRishKeepAliveService
                            .sync(this)
                    }
                }.also { ShizukuSettings.getPreferences()?.registerOnSharedPreferenceChangeListener(it) }

        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities.incrementAndGet()
                    if (!af.shizuku.manager.service.LegacyRishKeepAliveService
                            .isRunning()
                    ) {
                        af.shizuku.manager.service.LegacyRishKeepAliveService
                            .sync(this@ShizukuApplication)
                    }
                }

                override fun onActivityCreated(
                    activity: Activity,
                    savedInstanceState: Bundle?,
                ) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) {
                    startedActivities.updateAndGet { (it - 1).coerceAtLeast(0) }
                    af.shizuku.manager.utils.SettingsBackupManager
                        .requestAutoBackup(this@ShizukuApplication)
                }

                override fun onActivitySaveInstanceState(
                    activity: Activity,
                    outState: Bundle,
                ) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )

        ActivityLogManager.initialize(this, ActivityLogSettingsImpl())
        af.shizuku.manager.database.ScriptSnippetManager
            .initialize(this)
        af.shizuku.manager.plugin.PlusFeatureRegistry
            .register(af.shizuku.manager.scripting.ScriptingFeatureModule)

        appScope.launch {
            ShizukuStateMachine
                .asFlow()
                .distinctUntilChanged()
                .filter { it == ShizukuStateMachine.State.RUNNING }
                .collect {
                    try {
                        if (ShizukuSettings.isSuBridgeEnabled()) {
                            af.shizuku.manager.database.RootCompatHelper
                                .deployBridgeToTmp(this@ShizukuApplication)
                        } else {
                            if (af.shizuku.manager.database.RootCompatHelper
                                    .isBridgePresentInTmp()
                            ) {
                                af.shizuku.manager.database.RootCompatHelper
                                    .cleanupBridgeFromTmp(this@ShizukuApplication)
                            }
                        }
                    } catch (e: Exception) {
                        Timber.tag("ShizukuApplication").w(e, "SU bridge sync on service start failed")
                    }

                    af.shizuku.manager.service.AdbProxyService
                        .reapplyPersistedTcpSettings(this@ShizukuApplication)
                }
        }
        AppContextManager.initialize(AppContextSettingsImpl(applicationContext))
        ShizukuSettings.clearLegacyEnhancementPrefs()
        LocaleDelegate.defaultLocale = ShizukuSettings.getLocale()

        if (!ShizukuSettings.hasMigratedToAppCompatLocales()) {
            val tag = ShizukuSettings.getRawLanguageTag()
            if (!tag.isNullOrEmpty() && tag != "SYSTEM") {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
            ShizukuSettings.setMigratedToAppCompatLocales()
        }

        ShizukuSettings.syncStartOnBootDefaultIfNeeded(this)

        ShizukuSettings.migrateCornerSettingsIfNeeded()

        ShizukuSettings.migrateFirewallAutomationIfNeeded()
        ShizukuSettings.migrateInDevelopmentFeaturesOffIfNeeded()
        af.shizuku.manager.utils.ShizukuIssues
            .deleteRetiredChannels(this)

        AppCompatDelegate.setDefaultNightMode(ShizukuSettings.getNightMode())

        af.shizuku.manager.starter.Starter
            .initialize(this)

        if (ShizukuSettings.getWatchdog()) {
            WatchdogService.start(this)
            val userManagerWatchdog = getSystemService(Context.USER_SERVICE) as? UserManager
            if (userManagerWatchdog == null || userManagerWatchdog.isUserUnlocked) {
                try {
                    af.shizuku.manager.worker.WatchdogWorker
                        .schedule(this)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to schedule WatchdogWorker in direct boot")
                }
                af.shizuku.manager.receiver.WatchdogAlarmReceiver
                    .schedule(this)
            }
        }

        af.shizuku.manager.automation
            .registerDefaultRules()
        if (ShizukuSettings.isAnyAutomationConfigured()) {
            af.shizuku.manager.automation.AutomationService
                .startIfNeeded(this)
        }

        Shizuku.addLogListener { appName, packageName, action ->
            val resolvedName =
                if (appName.isBlank() && packageName.isNotBlank()) {
                    try {
                        val pm = packageManager
                        val ai = pm.getApplicationInfo(packageName, 0)
                        pm.getApplicationLabel(ai).toString()
                    } catch (_: Exception) {
                        packageName
                    }
                } else {
                    appName
                }
            ActivityLogManager.log(resolvedName, packageName, action)
        }

        Shizuku.addSentryEventListener { eventJson ->
            try {
                val jsonObject = org.json.JSONObject(eventJson)
                val levelStr = jsonObject.optString("level", "error")
                val tag = jsonObject.optString("tag", "Shizukaa")

                val message = redactServerEventMessage(jsonObject.optString("message", ""))

                if (!af.shizuku.manager.utils.SentryEventDeduper
                        .shouldSend(tag, message)
                ) {
                    return@addSentryEventListener
                }

                val sentryLevel =
                    when (levelStr.uppercase()) {
                        "INFO" -> io.sentry.SentryLevel.INFO
                        "WARN", "WARNING" -> io.sentry.SentryLevel.WARNING
                        "ERROR" -> io.sentry.SentryLevel.ERROR
                        "FATAL" -> io.sentry.SentryLevel.FATAL
                        "DEBUG" -> io.sentry.SentryLevel.DEBUG
                        else -> io.sentry.SentryLevel.ERROR
                    }

                io.sentry.Sentry.withScope { scope ->
                    scope.setTag("server_side", "true")
                    scope.setTag("server_tag", tag)
                    val event = io.sentry.SentryEvent()
                    event.level = sentryLevel
                    val sentryMessage = io.sentry.protocol.Message()
                    sentryMessage.formatted = "[$tag] $message"
                    event.message = sentryMessage

                    event.fingerprints = listOf("server", tag, message.replace(Regex("\\d+"), "#"))
                    jsonObject.optString("stacktrace").takeIf { it.isNotBlank() }?.let {
                        event.setExtra("server_stacktrace", redactServerStackTrace(it))
                    }

                    io.sentry.Sentry.captureEvent(event)
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse and dispatch server Sentry event: $eventJson")
            }
        }

        val userManager = getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager == null || userManager.isUserUnlocked) {
            try {
                RemoteDbSyncWorker.schedule(this)
            } catch (e: Exception) {
                Timber.e(e, "Failed to schedule RemoteDbSyncWorker")
            }
            runCatching {
                af.shizuku.manager.worker.UpdateCheckWorker
                    .schedule(this)
            }.onFailure { Timber.e(it, "Failed to schedule UpdateCheckWorker") }
        } else {
            Timber.w("Direct Boot mode: skipping RemoteDbSyncWorker scheduling")
        }
    }

    override fun onCreate() {
        ThemeDelegateManager.setDelegate(ThemeDelegateImpl())
        super.onCreate()

        ShizukuSettings.decideWatchdogDefaultIfNeeded(this)
        ShizukuSettings.decideLegacyRishKeepaliveDefaultIfNeeded(this)
        ShizukuSettings.decideSecurityDefaultsIfNeeded(this)
        ShizukuSettings.clearSeededCustomAppNameOnce()

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        af.shizuku.manager.utils.EnvironmentUtils
            .prewarmAsync()

        af.shizuku.manager.widget.FloatingNavBar
            .install(this)

        if (af.shizuku.manager.security.SecurityGuard
                .isTampered()
        ) {
            Timber.e("Security violation: Environment tampered!")

        }

        val currentCode =
            try {
                packageManager.getPackageInfo(packageName, 0).versionCode
            } catch (_: Exception) {
                0
            }
        if (currentCode > ShizukuSettings.getLastSeenVersion()) {
            ShizukuSettings.setSentryLimitReached(false)
            ShizukuSettings.setLastSeenVersion(currentCode)
        }

        initializeSentryEarly()

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(
            af.shizuku.manager.utils
                .CrashHandler(this, defaultHandler),
        )

        Mavericks.initialize(this)
        startKoin {
            if (BuildConfig.DEBUG) androidLogger()
            androidContext(this@ShizukuApplication)
            modules(appModule)
        }

        try {
            initializeStatics()
        } catch (e: Throwable) {
            Timber.e(e, "Failed to initialize static components")
            if (e is Error) throw e
        }

        Sentry.addBreadcrumb(Breadcrumb("App started: ${BuildConfig.VERSION_NAME}"))

        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy
                    .Builder()
                    .detectAll()
                    .penaltyLog()
                    .build(),
            )
            android.os.StrictMode.setVmPolicy(
                android.os.StrictMode.VmPolicy
                    .Builder()
                    .detectAll()
                    .penaltyLog()
                    .build(),
            )
        }

        registerIconCacheMaintenance()

        try {
            initializeManagers()
            initPeerSettingsSync()
            if (ShizukuSettings.isAdbProxyEnabled()) {
                startService(Intent(this, af.shizuku.manager.service.AdbProxyService::class.java))
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed to initialize managers")
            Sentry.captureException(e)
            if (e is Error) throw e
        }

        try {
            ShizukuStateMachine.update()
        } catch (e: Exception) {
            Timber.e(e, "Failed to update state machine")
            Sentry.captureException(e)
        }

        af.shizuku.manager.utils.ReconnectTrigger
            .install(this)

        af.shizuku.manager.utils.TcpNetworkGuard
            .sync(this)

        Timber.d("Shizukaa ${BuildConfig.VERSION_NAME} initialization complete")
        Sentry.addBreadcrumb(Breadcrumb("App initialization complete"))
    }

    private fun initPeerSettingsSync() {
        val prefs = ShizukuSettings.getPreferences() ?: return
        peerSyncPrefsListener =
            SharedPreferences
                .OnSharedPreferenceChangeListener { _, key ->
                    if (key != null &&
                        key != ShizukuSettings.Keys.KEY_SETTINGS_LAST_MODIFIED &&
                        key != ShizukuSettings.Keys.KEY_PEER_INITIAL_IMPORT_DONE &&
                        key != ShizukuSettings.Keys.KEY_AUTO_SYNC_PEER_SETTINGS
                    ) {
                        af.shizuku.manager.settings.SettingsShareManager
                            .markSettingsModified()
                        af.shizuku.manager.utils.SettingsBackupManager
                            .requestAutoBackup(this@ShizukuApplication)
                        if (af.shizuku.manager.settings.SettingsShareManager
                                .isAutoSyncEnabled() &&
                            af.shizuku.manager.settings.SettingsShareManager
                                .isPeerInstalled(this)
                        ) {
                            appScope.launch {
                                af.shizuku.manager.settings.SettingsShareManager
                                    .exportToPeer(this@ShizukuApplication)
                            }
                        }
                    }
                }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

        appScope.launch {
            try {

                if (ShizukuSettings.isOnboardingSeen() &&
                    !af.shizuku.manager.utils.SettingsBackupManager
                        .isRestoreChecked()
                ) {
                    af.shizuku.manager.utils.SettingsBackupManager
                        .markRestoreChecked()
                    af.shizuku.manager.update.UpdateInstaller
                        .deleteAllBackupCopies(this@ShizukuApplication)
                }
                af.shizuku.manager.utils.SettingsBackupManager
                    .saveAutoBackup(this@ShizukuApplication)
                af.shizuku.manager.settings.SettingsShareManager
                    .checkAndPerformAutoSync(this@ShizukuApplication)

                af.shizuku.manager.update
                    .UpdateManager(this@ShizukuApplication)
                    .cleanup()
            } catch (e: Exception) {
                Timber.tag("ShizukuApplication").w(e, "Peer settings initial auto-sync or backup failed")
            }
        }
    }
}

internal fun redactServerEventMessage(message: String): String {
    val split = message.indexOf(": ")
    val head = if (split >= 0) message.substring(0, split) else message
    val tail = if (split >= 0) message.substring(split + 2) else ""

    fun redact(text: String) =
        text
            .replace(Regex("""(?i)bearer\s+\S+"""), "<token>")
            .replace(Regex("""\b[\w.-]+=\S+"""), "<redacted>")
            .replace(Regex("""(?<![\w])/[^\s,;)]+"""), "<path>")
            .replace(Regex("""\b[a-zA-Z][\w]*(\.[a-zA-Z_][\w]*){2,}\b"""), "<pkg>")
    val details = redact(tail).take(80)
    val redactedHead = redact(head).take(120)
    return if (details.isEmpty()) redactedHead else "$redactedHead: $details"
}

internal fun redactServerStackTrace(trace: String): String =
    trace
        .lineSequence()
        .take(60)
        .map { line ->
            val t = line.trim()
            if (t.startsWith("at ") || t.startsWith("...")) return@map line
            val m = Regex("""^(Caused by: |Suppressed: )?([\w.$]+)(?:: (.*))?$""").find(t) ?: return@map "<line>"
            val (prefix, type, msg) = m.destructured
            if (msg.isEmpty()) "$prefix$type" else "$prefix$type: ${redactServerEventMessage(msg)}"
        }.joinToString("\n")
