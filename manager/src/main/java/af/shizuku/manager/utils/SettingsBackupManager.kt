package af.shizuku.manager.utils

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.update.UpdateInstaller
import android.content.Context
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber

object SettingsBackupManager {
    private const val VERSION_KEY = "_version"
    private const val BACKUP_VERSION = 1

    private val EXCLUDED_KEYS =
        setOf(

            "adbkey",

            "in_dev_features_review",

            ShizukuSettings.Keys.KEY_LAST_DB_UPDATE,
            ShizukuSettings.Keys.KEY_REMOTE_DB_JSON,
            ShizukuSettings.Keys.KEY_REMOTE_DB_ETAG,
            ShizukuSettings.Keys.KEY_REMOTE_DB_LAST_MODIFIED,

            ShizukuSettings.Keys.KEY_LAST_UPDATE_CHECK,
            ShizukuSettings.Keys.KEY_LAST_CHECK_FAILED,

            ShizukuSettings.Keys.KEY_MIGRATION_OFFERED,
            ShizukuSettings.Keys.KEY_HOME_NOTIF_PERMISSION_REQUESTED,
            ShizukuSettings.Keys.KEY_MIGRATED_APPCOMPAT_LOCALES,
            ShizukuSettings.Keys.KEY_LAST_SEEN_VERSION,
            ShizukuSettings.Keys.KEY_LAST_SEEN_CHANGELOG_VERSION,
            ShizukuSettings.Keys.KEY_SYNCED_START_ON_BOOT_DEFAULT,
            ShizukuSettings.Keys.KEY_WATCHDOG_DEFAULT,

            ShizukuSettings.Keys.KEY_LEGACY_RISH_KEEPALIVE,
            ShizukuSettings.Keys.KEY_CUSTOM_APP_NAME_SEED_CLEARED,
            "firewall_automation_migrated",
            "retired_problem_channels_deleted",

            ShizukuSettings.Keys.KEY_AICORE_A11Y_USER_ENABLED,
            ShizukuSettings.Keys.KEY_SECURITY_DEFAULTS_DECIDED,
            ShizukuSettings.Keys.KEY_CRASH_REPORTING,
            ShizukuSettings.Keys.KEY_CRASH_REPORTING_ASKED,
            ShizukuSettings.Keys.KEY_WATCHDOG_EXEMPTION_PENDING,
            ShizukuSettings.Keys.KEY_WATCHDOG_VENDOR_BATTERY_REPORTED,

            ShizukuSettings.Keys.KEY_SENTRY_LIMIT_REACHED,
            ShizukuSettings.Keys.KEY_SERVER_STARTED_BUILD,
            ShizukuSettings.Keys.KEY_LAST_SETTLED_STATE,
            af.shizuku.manager.doctor.StartFailureLog.KEY_KIND,
            af.shizuku.manager.doctor.StartFailureLog.KEY_COUNT,
            af.shizuku.manager.doctor.StartFailureLog.KEY_TIME,

            "auth_token",

            af.shizuku.manager.update.UpdateInstaller.KEY_RESTORED_BACKUP_FINGERPRINT,
            KEY_RESTORE_CHECKED,
            KEY_LEGACY_COPIES_REMOVED,

            ShizukuSettings.Keys.KEY_EXPORT_DIR_URI,

            ShizukuSettings.Keys.KEY_SETTINGS_LAST_MODIFIED,
            ShizukuSettings.Keys.KEY_PEER_INITIAL_IMPORT_DONE,
        )

    fun export(
        @Suppress("UNUSED_PARAMETER") context: Context,
    ): String {

        val prefs = ShizukuSettings.getPreferences() ?: return "{}"
        val json = JSONObject()
        json.put(VERSION_KEY, BACKUP_VERSION)
        for ((key, value) in prefs.all) {
            if (key in EXCLUDED_KEYS) continue
            when (value) {
                is Boolean -> json.put(key, value)
                is Int -> json.put(key, value)
                is Long -> json.put(key, value)
                is Float -> json.put(key, value)
                is String -> json.put(key, value)
                is Set<*> -> json.put(key, org.json.JSONArray(value.toList()))
            }
        }
        return json.toString(2)
    }

    val PRIVILEGED_KEYS: Map<String, Int> =
        mapOf(
            ShizukuSettings.Keys.KEY_SU_BRIDGE_ENABLED to R.string.settings_fake_su,
            ShizukuSettings.Keys.KEY_ROOT_AUTO_GRANT_ENABLED to R.string.settings_root_auto_grant,
            ShizukuSettings.Keys.KEY_TCP_MODE to R.string.privileged_setting_tcp_mode,
            ShizukuSettings.Keys.KEY_STEALTH_MODE to R.string.settings_stealth_mode_pkg_query,
            ShizukuSettings.Keys.KEY_SHADOW_BINDER_ENABLED to R.string.settings_shadow_binder,
            ShizukuSettings.Keys.KEY_DHIZUKU_MODE to R.string.settings_dhizuku_mode,
            ShizukuSettings.Keys.KEY_ROOT_MAGISK_MOCKING_ENABLED to R.string.settings_root_magisk_mocking,
            ShizukuSettings.Keys.KEY_SPOOF_DEVICE_ENABLED to R.string.settings_spoof_device_experimental,
            ShizukuSettings.Keys.KEY_ALLOW_AUTOMATION_PLUGIN to R.string.settings_allow_automation_plugin_title,
            ShizukuSettings.Keys.KEY_SAMSUNG_SYSTEM_UID_ESCALATION_ENABLED to R.string.settings_samsung_uid_escalation,
            ShizukuSettings.Keys.KEY_SOFTWARE_KEYSTORE_FALLBACK_ENABLED to R.string.settings_keystore_fallback,
            ShizukuSettings.Keys.KEY_EXPERIMENTAL_ROOT_COMPAT to R.string.settings_experimental_root_experimental,
            ShizukuSettings.Keys.KEY_UNRESTRICTED_APP_DATA to R.string.settings_unrestricted_app_data_title,
            ShizukuSettings.Keys.KEY_UNRESTRICTED_PERSONAL_DATA to R.string.settings_unrestricted_personal_data_title,
            ShizukuSettings.Keys.KEY_ON_DEVICE_ADB_TCP to R.string.settings_on_device_adb_tcp,
            ShizukuSettings.Keys.KEY_ADB_PROXY_ENABLED to R.string.settings_adb_proxy,
            "custom_su_path" to R.string.settings_custom_su_path,
            ShizukuSettings.Keys.KEY_ROOT_FILE_INTERCEPTOR_ENABLED to R.string.settings_root_file_interceptor,
            ShizukuSettings.Keys.KEY_ROOT_BUSYBOX_MOCKING_ENABLED to R.string.settings_root_busybox_mocking,
            ShizukuSettings.Keys.KEY_ROOT_BUILD_PROP_REDIRECT_ENABLED to R.string.settings_root_build_prop_redirect,
            ShizukuSettings.Keys.KEY_ROOT_IPTABLES_MOCKING_ENABLED to R.string.settings_root_iptables_mocking,
            ShizukuSettings.Keys.KEY_BOOTLOADER_FLASH_OTA_ENABLED to R.string.settings_bootloader_flash_ota,
            ShizukuSettings.Keys.KEY_BOOTLOADER_FASTBOOTD_REBOOT_ENABLED to R.string.settings_bootloader_fastbootd,
            ShizukuSettings.Keys.KEY_OVERLAY_FS_PROXY_ENABLED to R.string.settings_overlay_fs_proxy,
            ShizukuSettings.Keys.KEY_ROOT_KERNEL_GHOSTING_ENABLED to R.string.settings_root_kernel_ghosting,
            ShizukuSettings.Keys.KEY_ROOT_PARTITION_GHOSTING_ENABLED to R.string.settings_root_partition_ghosting,
            ShizukuSettings.Keys.KEY_ROOT_POWER_GHOSTING_ENABLED to R.string.settings_root_power_ghosting,

            ShizukuSettings.Keys.KEY_DOCTOR_HEAL_PAIRING_HELPER to R.string.doctor_heal_pairing_helper_title,

            ShizukuSettings.Keys.KEY_PLUS_LOG_ACCESS to R.string.settings_plus_log_access_title,
            ShizukuSettings.Keys.KEY_PLUS_LOG_SHOW_COMMANDS to R.string.settings_plus_log_show_commands_title,
        )

    data class RestoreNotes(
        val newerBackup: Boolean = false,
        val skippedValues: Int = 0,
        val layout: af.shizuku.manager.settings.LayoutRestoreNotes =
            af.shizuku.manager.settings
                .LayoutRestoreNotes(false, 0, 0),
    ) {
        val isEmpty get() = !newerBackup && skippedValues == 0 && layout.isEmpty
    }

    @Volatile
    var restoreNotes: RestoreNotes = RestoreNotes()
        private set

    fun consumeRestoreNotes(): RestoreNotes = restoreNotes.also { restoreNotes = RestoreNotes() }

    @Volatile
    var heldBack: Map<String, Any> = emptyMap()
        private set

    fun applyRestoredLive(context: Context) {
        val app = context.applicationContext
        val prefs = ShizukuSettings.getPreferences() ?: return
        runCatching {
            androidx.appcompat.app.AppCompatDelegate
                .setDefaultNightMode(ShizukuSettings.getNightMode())
        }
        runCatching {
            val tag = ShizukuSettings.getRawLanguageTag()
            val locales =
                if (tag.isNullOrEmpty() || tag == "SYSTEM") {
                    androidx.core.os.LocaleListCompat
                        .getEmptyLocaleList()
                } else {
                    androidx.core.os.LocaleListCompat
                        .forLanguageTags(tag)
                }
            androidx.appcompat.app.AppCompatDelegate
                .setApplicationLocales(locales)
        }
        runCatching {
            if (prefs.contains(ShizukuSettings.Keys.KEY_START_ON_BOOT)) {
                ShizukuSettings.setStartOnBoot(app, prefs.getBoolean(ShizukuSettings.Keys.KEY_START_ON_BOOT, true))
            }
        }
        runCatching { AppAliasManager.applyAlias(app, ShizukuSettings.getAppIconAlias()) }
        runCatching {
            if (ShizukuSettings.getWatchdog()) {
                af.shizuku.manager.service.WatchdogService
                    .start(app)
            }
        }
        ShizukuSettings.syncAllPlusFeaturesToServer()
    }

    fun applyHeldBack() {
        val pending = heldBack
        heldBack = emptyMap()
        if (pending.isEmpty()) return
        val editor = ShizukuSettings.getPreferences()?.edit() ?: return
        pending.forEach { (key, v) ->
            when (v) {
                is Boolean -> editor.putBoolean(key, v)
                is String -> editor.putString(key, v)
            }
        }
        editor.apply()
        ShizukuSettings.syncAllPlusFeaturesToServer()
    }

    fun discardHeldBack() {
        heldBack = emptyMap()
    }

    fun import(
        @Suppress("UNUSED_PARAMETER") context: Context,
        json: String,
        trustPrivileged: Boolean = false,
    ): Boolean =
        importInternal(json, synchronous = false, trustPrivileged = trustPrivileged)

    fun importAndCommit(
        @Suppress("UNUSED_PARAMETER") context: Context,
        json: String,
        trustPrivileged: Boolean = false,
    ): Boolean =
        importInternal(json, synchronous = true, trustPrivileged = trustPrivileged)

    private val SECRET_KEYS =
        setOf(
            ShizukuSettings.Keys.KEY_VIRUSTOTAL_API_KEY,
            ShizukuSettings.Keys.KEY_PITHUS_API_KEY,

            ShizukuSettings.Keys.KEY_SHADOW_BINDER_HIDDEN_PACKAGES,

            ShizukuSettings.Keys.KEY_AUTOMATION_TRUSTED_NETWORKS,
        )

    const val KEY_RESTORE_CHECKED = "backup_restore_checked"

    private const val KEY_LEGACY_COPIES_REMOVED = "legacy_backup_copies_removed"

    @Volatile
    private var lastReinstallCopyHash = 0

    fun matchesCurrent(
        context: Context,
        json: String,
    ): Boolean =
        runCatching {
            val backup = JSONObject(json)
            val current = JSONObject(export(context))
            val keys =
                backup
                    .keys()
                    .asSequence()
                    .filter { it != VERSION_KEY && it !in EXCLUDED_KEYS }
                    .toList()
            keys.all { k -> current.has(k) && current.get(k).toString() == backup.get(k).toString() }
        }.getOrDefault(false)

    fun isRestoreChecked(): Boolean = runCatching { ShizukuSettings.getPreferences().getBoolean(KEY_RESTORE_CHECKED, false) }.getOrDefault(false)

    fun markRestoreChecked() {
        runCatching {
            ShizukuSettings
                .getPreferences()
                .edit()
                .putBoolean(KEY_RESTORE_CHECKED, true)
                .apply()
        }
    }

    private val backupRequests =
        kotlinx.coroutines.flow.MutableSharedFlow<Context>(
            extraBufferCapacity = 1,
            onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
        )

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private val backupWriter by lazy {
        kotlinx.coroutines
            .CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
            .launch { backupRequests.debounce(BACKUP_DEBOUNCE_MS).collect { saveAutoBackup(it) } }
    }

    fun requestAutoBackup(context: Context) {
        backupWriter
        backupRequests.tryEmit(context.applicationContext)
    }

    private const val BACKUP_DEBOUNCE_MS = 2_000L

    fun withoutSecrets(json: String): String = JSONObject(json).apply { SECRET_KEYS.forEach { remove(it) } }.toString(2)

    fun saveAutoBackup(context: Context) {
        try {
            if (!isRestoreChecked()) return
            val json = export(context)
            if (json.isBlank() || json == "{}" || json.length < 20) return
            if (!runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false)) return
            removeLegacyCopies(context)
            val sanitized = withoutSecrets(json)
            val hash = sanitized.hashCode()
            if (hash == lastReinstallCopyHash) return
            val dir = UpdateInstaller.REINSTALL_BACKUP_DIR
            val target = UpdateInstaller.reinstallBackupFile(context).absolutePath
            val script = "mkdir -p $dir && chmod 755 $dir && cat > $target.tmp && chmod 644 $target.tmp && mv -f $target.tmp $target"
            val process = rikka.shizuku.Shizuku.newProcess(arrayOf("sh", "-c", script), null, null)
            process.outputStream.use { it.write(sanitized.toByteArray()) }
            if (process.waitFor() == 0) lastReinstallCopyHash = hash
        } catch (e: Exception) {
            Timber.w(e, "Failed to persist auto backup")
        }
    }

    private fun removeLegacyCopies(context: Context) {
        val prefs = ShizukuSettings.getPreferences() ?: return
        if (prefs.getBoolean(KEY_LEGACY_COPIES_REMOVED, false)) return
        val files =
            UpdateInstaller.publicBackupCandidates().map { it.absolutePath }.distinct() +
                listOfNotNull(
                    context
                        .getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
                        ?.let { java.io.File(it, UpdateInstaller.AUTO_BACKUP_FILENAME).absolutePath },
                )

        prefs.edit().putBoolean(KEY_LEGACY_COPIES_REMOVED, true).apply()
        runCatching {
            rikka.shizuku.Shizuku
                .newProcess(arrayOf("rm", "-f") + files, null, null)
                .waitFor()
        }
    }

    private fun importInternal(
        json: String,
        synchronous: Boolean,
        trustPrivileged: Boolean = false,
    ): Boolean {
        return try {
            val obj = JSONObject(json)
            val version = obj.optInt(VERSION_KEY, -1)
            if (version < 1) return false

            val prefs = ShizukuSettings.getPreferences() ?: return false
            val editor = prefs.edit()

            val held = mutableMapOf<String, Any>()
            var skippedValues = 0
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == VERSION_KEY || key in EXCLUDED_KEYS) continue
                if (key in PRIVILEGED_KEYS && !trustPrivileged) {

                    when (val v = obj.get(key)) {
                        false -> editor.putBoolean(key, false)
                        true -> if (!prefs.getBoolean(key, false)) held[key] = true

                        is String ->
                            if (key == ShizukuSettings.Keys.KEY_PLUS_LOG_ACCESS && v != "all") {
                                editor.putString(key, v)
                            } else if (v.isNotEmpty() && v != prefs.getString(key, "")) {
                                held[key] = v
                            }
                    }
                    continue
                }
                when (val v = obj.get(key)) {
                    is Boolean -> editor.putBoolean(key, v)
                    is Int -> editor.putInt(key, v)
                    is Long -> editor.putLong(key, v)
                    is Double -> editor.putFloat(key, v.toFloat())
                    is String -> editor.putString(key, v)
                    is org.json.JSONArray -> {
                        val set = (0 until v.length()).map { v.getString(it) }.toSet()
                        editor.putStringSet(key, set)
                    }

                    else -> skippedValues++
                }
            }

            if (!obj.has(ShizukuSettings.Keys.KEY_WATCHDOG) && !prefs.contains(ShizukuSettings.Keys.KEY_WATCHDOG)) {
                editor.putBoolean(ShizukuSettings.Keys.KEY_WATCHDOG, false)
            }
            heldBack = held
            restoreNotes =
                RestoreNotes(
                    newerBackup = version > BACKUP_VERSION,
                    skippedValues = skippedValues,
                    layout =
                        af.shizuku.manager.settings.SettingsLayoutStore.inspectRestored(
                            obj.optString(af.shizuku.manager.settings.SettingsLayoutStore.PREF_KEY).takeIf { it.isNotEmpty() },
                            obj.optString(af.shizuku.manager.settings.SettingsLayoutStore.PROFILES_KEY).takeIf { it.isNotEmpty() },
                        ),
                )
            val written =
                if (synchronous) {
                    editor.commit()
                } else {
                    editor.apply()
                    true
                }

            ShizukuSettings.migrateCornerSettingsIfNeeded()
            ShizukuSettings.syncAllPlusFeaturesToServer()
            written
        } catch (e: Exception) {
            false
        }
    }
}
