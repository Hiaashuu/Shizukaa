package af.shizuku.manager;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import timber.log.Timber;
import android.text.TextUtils;
import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AppCompatDelegate;
import java.lang.annotation.Retention;
import java.util.Locale;
import af.shizuku.manager.service.WatchdogService;
import af.shizuku.manager.receiver.BootCompleteReceiver;
import af.shizuku.manager.utils.Token;
import af.shizuku.manager.utils.EmptySharedPreferencesImpl;
import af.shizuku.manager.utils.EnvironmentUtils;
import af.shizuku.manager.utils.InputValidationUtils;
import static java.lang.annotation.RetentionPolicy.SOURCE;

public class ShizukuSettings {

    public static final String NAME = "settings";
    public static class Keys {
        public static final String KEY_START_ON_BOOT = "start_on_boot";
        public static final String KEY_SYNCED_START_ON_BOOT_DEFAULT = "synced_start_on_boot_default";
        public static final String KEY_WATCHDOG = "watchdog";
        public static final String KEY_WATCHDOG_DEFAULT = "watchdog_default";
        public static final String KEY_WATCHDOG_EXEMPTION_PENDING = "watchdog_exemption_pending";
        public static final String KEY_WATCHDOG_VENDOR_BATTERY_REPORTED = "watchdog_vendor_battery_reported";
        public static final String KEY_TCP_MODE = "tcp_mode";
        public static final String KEY_TCP_PORT = "tcp_port";
        public static final String KEY_LAST_PORT = "last_adb_port";
        public static final String KEY_TCP_AUTO_CLOSE_PORT = "tcp_auto_close_port";
        public static final String KEY_AUTO_DISABLE_USB_DEBUGGING = "auto_disable_usb_debugging";
        public static final String KEY_AUTO_ENABLE_USB_DEBUGGING = "auto_enable_usb_debugging";
        public static final String KEY_STOP_ON_WIRELESS_ADB_OFF = "stop_on_wireless_adb_off";
        public static final String KEY_LANGUAGE = "language";
        public static final String KEY_LIGHT_THEME = "light_theme";
        public static final String KEY_NIGHT_MODE = "night_mode";
        public static final String KEY_BLACK_NIGHT_THEME = "black_night_theme";
        public static final String KEY_USE_SYSTEM_COLOR = "use_system_color";
        public static final String KEY_HELP = "help";
        public static final String KEY_REPORT_BUG = "report_bug";
        public static final String KEY_LEGACY_PAIRING = "legacy_pairing";
        public static final String KEY_NUMERICAL_PAIRING_KEYBOARD = "numerical_pairing_keyboard";
        public static final String KEY_SWIPE_GESTURES_ENABLED = "swipe_gestures_enabled";
        public static final String KEY_APPLY_CORNER_ROUNDING_TO_HOME = "apply_corner_rounding_to_home";

        public static final String KEY_SHOW_TERMINAL_HOME = "show_terminal_home";
        public static final String KEY_SHOW_AUTOMATION_HOME = "show_automation_home";
        public static final String KEY_SHOW_LEARN_MORE_HOME = "show_learn_more_home";
        public static final String KEY_SHOW_ACTIVITY_LOG_HOME = "show_activity_log_home";
        public static final String KEY_ENABLE_ACTIVITY_LOG = "enable_activity_log";
        public static final String KEY_ACTIVITY_LOG_RETENTION = "activity_log_retention";
        public static final String KEY_LAST_DB_UPDATE = "last_db_update";
        public static final String KEY_REMOTE_DB_JSON = "remote_db_json";
        public static final String KEY_REMOTE_DB_ETAG = "remote_db_etag";
        public static final String KEY_REMOTE_DB_LAST_MODIFIED = "remote_db_last_modified";

        public static final String KEY_DHIZUKU_MODE = "dhizuku_mode";
        public static final String KEY_CUSTOM_API_ENABLED = "custom_api_enabled";
        public static final String KEY_SHELL_INTERCEPTOR_ENABLED = "shell_interceptor_enabled";
        public static final String KEY_AVF_MANAGER_ENABLED = "avf_manager_enabled";
        public static final String KEY_STORAGE_PROXY_ENABLED = "storage_proxy_enabled";
        public static final String KEY_CONTINUITY_BRIDGE_ENABLED = "continuity_bridge_enabled";
        public static final String KEY_AI_CORE_PLUS_ENABLED = "ai_core_plus_enabled";
        public static final String KEY_AI_CORE_MASTER_ENABLED = "ai_core_master_enabled";
        public static final String KEY_AI_CORE_EXPERIMENTAL_ENABLED = "ai_core_experimental_enabled";
        public static final String KEY_NPU_ACCELERATION_ENABLED = "npu_acceleration_enabled";
        public static final String KEY_NATIVE_WINDOW_CRAWLER_ENABLED = "native_window_crawler_enabled";
        public static final String KEY_WINDOW_MANAGER_PLUS_ENABLED = "window_manager_plus_enabled";
        public static final String KEY_OVERLAY_MANAGER_PLUS_ENABLED = "overlay_manager_plus_enabled";
        public static final String KEY_NETWORK_GOVERNOR_PLUS_ENABLED = "network_governor_plus_enabled";
        public static final String KEY_ACTIVITY_MANAGER_PLUS_ENABLED = "activity_manager_plus_enabled";
        public static final String KEY_TASK_MANAGER_PLUS_ENABLED = "task_manager_plus_enabled";
        public static final String KEY_STATUS_BAR_GOVERNOR_PLUS_ENABLED = "status_bar_governor_plus_enabled";
        public static final String KEY_PACKAGE_GOVERNOR_PLUS_ENABLED = "package_governor_plus_enabled";
        public static final String KEY_DISPLAY_TUNER_PLUS_ENABLED = "display_tuner_plus_enabled";
        public static final String KEY_EXPERIMENTAL_ROOT_COMPAT = "experimental_root_compat";
        public static final String KEY_UNRESTRICTED_APP_DATA = "unrestricted_app_data_enabled";
        public static final String KEY_UNRESTRICTED_PERSONAL_DATA = "unrestricted_personal_data_enabled";
        public static final String KEY_SPOOF_DEVICE_ENABLED = "spoof_device_enabled";
        public static final String KEY_SPOOF_TARGET = "spoof_target";
        public static final String KEY_PLUS_LOG_ACCESS = "plus_log_access";
        public static final String KEY_PLUS_LOG_SHOW_COMMANDS = "plus_log_show_commands";
        public static final String KEY_VECTOR_ENABLED = "vector_enabled";
        public static final String KEY_HIDE_DISABLED_PLUS_FEATURES = "hide_disabled_plus_features";

        public static final String KEY_SHOW_START_ADB_HOME = "show_start_adb_home";
        public static final String KEY_SHOW_BACKUP_HOME = "show_backup_home";
        public static final String KEY_DEVICE_CONTROL_HOME_ENABLED = "device_control_home_enabled";
        public static final String KEY_CARD_ORDER = "home_card_order";
        public static final String KEY_HIDDEN_HOME_CARDS = "hidden_home_cards";

        public static final String KEY_ADB_PROXY_ENABLED = "adb_proxy_enabled";
        public static final String KEY_BINDER_FIREWALL_ENABLED = "binder_firewall_enabled";
        public static final String KEY_BINDER_LOGGING_ENABLED = "binder_logging_enabled";
        public static final String KEY_SHADOW_BINDER_ENABLED = "shadow_binder_enabled";
        public static final String KEY_SHADOW_BINDER_HIDDEN_PACKAGES = "shadow_binder_hidden_packages";

        public static final String KEY_AUTOMATION_TRUSTED_NETWORKS = "automation_trusted_networks";
        public static final String KEY_AUTOMATION_AUTO_HIDE_PACKAGES = "automation_auto_hide_packages";
        public static final String KEY_AUTOMATION_APP_PROFILES_JSON = "automation_app_profiles_json";
        public static final String KEY_HIDE_BACKUP_SETTINGS = "hide_backup_settings";
        public static final String KEY_CUSTOM_APP_LABEL = "custom_app_label";
        public static final String KEY_ON_DEVICE_ADB_TCP = "on_device_adb_tcp";
        public static final String KEY_ADB_AUTH_TIMEOUT = "adb_auth_timeout";
        public static final String KEY_FORCE_START_WADB = "force_start_wadb";
        public static final String KEY_USB_PHONE_SWITCH_NOTIFY = "usb_phone_switch_notify";
        public static final String KEY_SU_BRIDGE_ENABLED = "su_bridge_enabled";
        public static final String KEY_ROOT_MAGISK_MOCKING_ENABLED = "root_magisk_mocking_enabled";
        public static final String KEY_ROOT_AUTO_GRANT_ENABLED = "root_auto_grant_enabled";
        public static final String KEY_ROOT_FILE_INTERCEPTOR_ENABLED = "root_file_interceptor_enabled";
        public static final String KEY_ROOT_BUSYBOX_MOCKING_ENABLED = "root_busybox_mocking_enabled";
        public static final String KEY_ROOT_BUILD_PROP_REDIRECT_ENABLED = "root_build_prop_redirect_enabled";
        public static final String KEY_ROOT_IPTABLES_MOCKING_ENABLED = "root_iptables_mocking_enabled";
        public static final String KEY_EXPORT_DIR_URI = "export_dir_uri";

        public static final String KEY_SAMSUNG_SYSTEM_UID_ESCALATION_ENABLED = "samsung_system_uid_escalation_enabled";
        public static final String KEY_SOFTWARE_KEYSTORE_FALLBACK_ENABLED = "software_keystore_fallback_enabled";
        public static final String KEY_OVERLAY_FS_PROXY_ENABLED = "overlay_fs_proxy_enabled";
        public static final String KEY_ROOT_KERNEL_GHOSTING_ENABLED = "root_kernel_ghosting_enabled";
        public static final String KEY_ROOT_PARTITION_GHOSTING_ENABLED = "root_partition_ghosting_enabled";
        public static final String KEY_ROOT_POWER_GHOSTING_ENABLED = "root_power_ghosting_enabled";
        public static final String KEY_BOOTLOADER_FLASH_OTA_ENABLED = "bootloader_flash_ota_enabled";
        public static final String KEY_BOOTLOADER_FASTBOOTD_REBOOT_ENABLED = "bootloader_fastbootd_reboot_enabled";
        public static final String KEY_LP_OPEN_APP = "lp_open_app";
        public static final String KEY_LP_APP_INFO = "lp_app_info";
        public static final String KEY_LP_TOGGLE_PERMISSION = "lp_toggle_permission";
        public static final String KEY_LP_HIDE_FROM_LIST = "lp_hide_from_list";
        public static final String KEY_THEMED_ICON_WANTED = "themed_icon_wanted";

        public static final String KEY_SWIPE_RIGHT_ACTION = "swipe_right_action";
        public static final String KEY_SWIPE_LEFT_ACTION = "swipe_left_action";
        public static final String KEY_SWIPE_SETTINGS_SANDBOX = "swipe_settings_sandbox";

        public static final String KEY_VIRUSTOTAL_API_KEY = "virustotal_api_key";
        public static final String KEY_PITHUS_API_KEY = "pithus_api_key";

        public static final String KEY_SETTINGS_LAST_MODIFIED = "settings_last_modified_timestamp";
        public static final String KEY_AUTO_SYNC_PEER_SETTINGS = "auto_sync_peer_settings";
        public static final String KEY_PEER_INITIAL_IMPORT_DONE = "peer_initial_import_done";

        public static final String KEY_EXPRESSIVE_SHAPES = "expressive_shapes";
        public static final String KEY_SENTRY_LIMIT_REACHED = "sentry_limit_reached";
        public static final String KEY_EXPRESSIVE_ANIMATIONS = "expressive_animations";
        public static final String KEY_CHANGELOG_STYLE = "changelog_style";
        public static final String KEY_HAPTIC_FEEDBACK = "haptic_feedback";
        public static final String KEY_ICON_STYLE = "icon_style";
        public static final String KEY_ICON_COLOR_MODE = "icon_color_mode";
        public static final String KEY_PALETTE_STYLE = "palette_style";
        public static final String KEY_SHAPE_STYLE = "shape_style";
        public static final String KEY_ROUNDED_EDGES = "rounded_edges_enabled";
        public static final String KEY_ANIMATION_INTENSITY = "animation_intensity";
        public static final String KEY_EDGE_TO_EDGE = "edge_to_edge_enabled";
        public static final String KEY_BLUR_UI = "blur_ui_enabled";
        public static final String KEY_EXPRESSIVE_DIALOGS = "expressive_dialogs";
        public static final String KEY_ONEUI_THEME = "oneui_theme_enabled";
        public static final String KEY_ONE_HANDED_MODE = "one_handed_mode";
        public static final String KEY_APPS_CONTROLS_BOTTOM = "apps_controls_bottom";
        public static final String KEY_APPS_DOCK_STYLE = "apps_dock_style";
        public static final String KEY_BOLD_TYPOGRAPHY = "bold_typography";
        public static final String KEY_EXPANDED_HEADERS = "expanded_headers_enabled";
        public static final String KEY_CORNER_ROUNDING_OVERRIDE = "corner_rounding_override";
        public static final String KEY_FOLLOW_SYSTEM_ANIMATIONS = "follow_system_animations";
        public static final String KEY_FOLLOW_SYSTEM_HAPTICS = "follow_system_haptics";

        public static final String KEY_LAST_GRANTED_APP_COUNT = "last_granted_app_count";
        public static final String KEY_SHOW_ADVANCED_SETTINGS = "show_advanced_settings";
        public static final String KEY_DOCTOR_ADAPTIVE_AUTO_HEAL = "doctor_adaptive_auto_heal";
        public static final String KEY_DOCTOR_HEAL_PAIRING_HELPER = "doctor_heal_pairing_helper";
        public static final String KEY_WATCHDOG_AUTO_RESTART = "watchdog_auto_restart";
        public static final String KEY_AUTO_RESTART_AFTER_UPDATE = "auto_restart_after_update";
        public static final String KEY_TOASTS_OVER_OTHER_APPS = "toasts_over_other_apps";
        public static final String KEY_PROBLEMS_ON_HOME = "problems_on_home";
        public static final String KEY_STOP_IN_TOP_BAR = "stop_in_top_bar";
        public static final String KEY_HOME_DRAG_STYLE = "home_drag_style";
        public static final String KEY_DOCTOR_REPORT_FAILED_FIXES = "doctor_report_failed_fixes";
        public static final String KEY_FLOATING_NAV_BAR_ENABLED = "floating_nav_enabled";
        public static final String KEY_HIDE_LAUNCHER_ICON = "hide_launcher_icon";
        public static final String KEY_APP_ICON_ALIAS = "app_icon_alias";
        public static final String KEY_SHOW_HOME_CARDS_OUTLINE = "show_home_cards_outline";
        public static final String KEY_DEV_OPTIONS_UNLOCKED = "dev_options_unlocked";
        public static final String KEY_SHOW_UNAVAILABLE_SETTINGS = "show_unavailable_settings";
        public static final String KEY_CUSTOM_APP_NAME = "custom_app_name";
        public static final String KEY_CUSTOM_APP_NAME_SEED_CLEARED = "custom_app_name_seed_cleared";
        public static final String KEY_AICORE_A11Y_USER_ENABLED = "aicore_a11y_user_enabled";
        public static final String KEY_AICORE_A11Y_INHERITED = "aicore_a11y_inherited";
        public static final String KEY_ALLOW_AUTOMATION_PLUGIN = "allow_automation_plugin";
        public static final String KEY_SECURITY_DEFAULTS_DECIDED = "security_defaults_decided";
        public static final String KEY_FORCE_RESIZABLE_PACKAGES = "force_resizable_packages";
        public static final String KEY_ADAPTIVE_RECOMMENDATIONS_ENABLED = "adaptive_recommendations_enabled";
        public static final String KEY_ROOT_TO_ADB_FALLBACK_ENABLED = "root_to_adb_fallback_enabled";
        public static final String KEY_ADB_LOOPBACK_PROBE_ENABLED = "adb_loopback_probe_enabled";
        public static final String KEY_SHOW_APP_DESCRIPTIONS = "show_app_descriptions";
        public static final String KEY_SHOW_PLUS_FEATURE_HINTS = "show_plus_feature_hints";
        public static final String KEY_DPM_FREEZE_ENABLED = "dpm_freeze_enabled";
        public static final String KEY_LP_API_SCOPES = "lp_api_scopes";
        public static final String KEY_LP_SELECT_MULTIPLE = "lp_select_multiple";
        public static final String KEY_LP_FREEZE_APP = "lp_freeze_app";
        public static final String KEY_LP_FREEFORM_RESIZE = "lp_freeform_resize";
        public static final String KEY_CRASH_REPORTING = "crash_reporting_enabled";
        public static final String KEY_CRASH_REPORTING_ASKED = "crash_reporting_asked";
        public static final String KEY_EXPERIMENTAL_APP_IDENTITY = "experimental_app_identity";

        public static final String KEY_EXPERIMENTAL_COLOR_SCHEMES = "experimental_color_schemes";

        public static final String KEY_EXPERIMENTAL_SCREEN_TRANSITIONS = "experimental_screen_transitions";
        public static final String KEY_EXPRESSIVE_CONTROLS_PREVIEW = "expressive_controls_preview";

        public static final String KEY_EXPRESSIVE_MOTION_SCHEME = "expressive_motion_scheme";

        public static final String KEY_WAVY_PROGRESS = "wavy_progress";

        public static final String KEY_HOME_QUICK_MOVE = "home_quick_move";

        public static final String KEY_TERMINAL_EXPORT_SU = "terminal_export_su";

        public static final String KEY_HOME_COMPACT_CARDS = "home_compact_cards";
        public static final String KEY_DHIZUKU_LIMITED_MODE = "dhizuku_limited_mode";

        public static final String KEY_GRAYSCALE_OFF_ICONS = "grayscale_off_icons";

        public static final String KEY_SWITCH_MATCH_ICON_COLOR = "switch_match_icon_color";
        public static final String KEY_SETTINGS_LAYOUT_EDITOR = "settings_layout_editor";
        public static final String KEY_FLOATING_NAV_LABEL_MODE = "floating_nav_label_mode";
        public static final String KEY_FLOATING_NAV_AUTOHIDE = "floating_nav_autohide";
        public static final String KEY_HIGH_CONTRAST = "high_contrast_mode";
        public static final String KEY_SETTING_DISABLING_OPTIONAL = "setting_disabling_optional";
        public static final String KEY_HIDE_TOP_SETTINGS_WITH_NAVBAR = "hide_top_settings_with_navbar";

        public static final String KEY_MIGRATION_OFFERED = "migration_offered";
        public static final String KEY_HOME_NOTIF_PERMISSION_REQUESTED = "home_notif_permission_requested";

        public static final String KEY_MIGRATED_APPCOMPAT_LOCALES = "migrated_appcompat_locales";

        public static final String KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled";
        public static final String KEY_AUTO_INSTALL_ENABLED = "auto_install_enabled";
        public static final String KEY_LAST_UPDATE_CHECK = "last_update_check_time";
        public static final String KEY_LAST_CHECK_FAILED = "last_check_failed";
        public static final String KEY_UPDATE_CHANNEL = "update_channel";
        public static final String KEY_UPDATE_CHECK_INTERVAL = "update_check_interval";
        public static final String KEY_LAST_NOTIFIED_UPDATE_CODE = "last_notified_update_code";
        public static final String KEY_LAST_SEEN_VERSION = "last_seen_version";
        public static final String KEY_LAST_SEEN_CHANGELOG_VERSION = "last_seen_changelog_version";
        public static final String KEY_LAST_SEEN_ONBOARDING_VERSION = "last_seen_onboarding_version";
        public static final String KEY_SERVER_STARTED_BUILD = "server_started_build";
        public static final String KEY_LAST_SETTLED_STATE = "last_settled_shizuku_state";

        public static final String KEY_SHOW_STATUS_CARD_OUTLINE = "show_status_card_outline";
        public static final String KEY_STATUS_CARD_OUTLINE_STYLE = "status_card_outline_style";

        public static final String KEY_AMOLED_PLUS = "amoled_plus_enabled";

        public static final String KEY_COMPANION_MODE = "companion_mode";
        public static final String KEY_COMPANION_FALLBACK = "companion_fallback";
        public static final String KEY_LIVE_ACTIVITY_ENABLED = "live_activity_enabled";
        public static final String KEY_AUTO_RECONNECT_MDNS = "auto_reconnect_mdns";
        public static final String KEY_STEALTH_MODE = "stealth_mode";
        public static final String KEY_DEVICE_HARDENING_ENABLED = "device_hardening_enabled";
        public static final String KEY_WATCHDOG_CRASH_ALERTS = "watchdog_crash_alerts";
        public static final String KEY_HELPER_NOTIFICATIONS = "helper_notifications";
        public static final String KEY_NOTIFICATION_SYSTEM_ENABLED = "notification_system_enabled";
        public static final String KEY_LOCK_HOME_LAYOUT = "lock_home_layout";
        public static final String KEY_PER_APP_DISABLED_SCOPES = "per_app_disabled_scopes";

        public static final String KEY_SCOPES_BLOCK_SHELL = "scopes_block_shell";

        public static final String KEY_SHELL_ALLOWED_PACKAGES = "shell_allowed_packages";

        public static final String KEY_LEGACY_RISH_KEEPALIVE = "legacy_rish_keepalive";
    }

    private static SharedPreferences sPreferences;
    private static Context sContext;

    public static int getLastSeenVersion() {
        return getPreferences().getInt(Keys.KEY_LAST_SEEN_VERSION, -1);
    }

    public static void setLastSeenVersion(int versionCode) {
        getPreferences().edit().putInt(Keys.KEY_LAST_SEEN_VERSION, versionCode).apply();
    }

    public static int getLastSeenChangelogVersion() {
        return getPreferences().getInt(Keys.KEY_LAST_SEEN_CHANGELOG_VERSION, -1);
    }

    public static void setLastSeenChangelogVersion(int versionCode) {
        getPreferences().edit().putInt(Keys.KEY_LAST_SEEN_CHANGELOG_VERSION, versionCode).apply();
    }

    public static int getLastSeenOnboardingVersion() {
        return getPreferences().getInt(Keys.KEY_LAST_SEEN_ONBOARDING_VERSION, -1);
    }

    public static void setLastSeenOnboardingVersion(int versionCode) {
        getPreferences().edit().putInt(Keys.KEY_LAST_SEEN_ONBOARDING_VERSION, versionCode).apply();
    }

    public static int getServerStartedBuild() {
        return getPreferences().getInt(Keys.KEY_SERVER_STARTED_BUILD, 0);
    }

    public static void setServerStartedBuild(int versionCode) {
        getPreferences().edit().putInt(Keys.KEY_SERVER_STARTED_BUILD, versionCode).apply();
    }

    public static String getLastSettledState() {
        SharedPreferences p = getPreferences();
        int savedBoot = p.getInt(KEY_LAST_SETTLED_BOOT, -1);
        int boot = currentBootCount();
        if (boot >= 0 && savedBoot != boot) return null;
        return p.getString(Keys.KEY_LAST_SETTLED_STATE, null);
    }

    public static void setLastSettledState(String stateName) {
        getPreferences().edit()
                .putString(Keys.KEY_LAST_SETTLED_STATE, stateName)
                .putInt(KEY_LAST_SETTLED_BOOT, currentBootCount())
                .apply();
    }

    private static final String KEY_LAST_SETTLED_BOOT = "last_settled_state_boot";

    private static int currentBootCount() {
        try {
            return android.provider.Settings.Global.getInt(
                    af.shizuku.manager.ShizukuApplication.Companion.getAppContext().getContentResolver(),
                    android.provider.Settings.Global.BOOT_COUNT, -1);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean isSentryLimitReached() {
        return getPreferences().getBoolean(Keys.KEY_SENTRY_LIMIT_REACHED, false);
    }

    public static void setSentryLimitReached(boolean reached) {
        getPreferences().edit().putBoolean(Keys.KEY_SENTRY_LIMIT_REACHED, reached).apply();
    }

    public static boolean hasRequestedHomeNotificationPermission() {
        return getPreferences().getBoolean(Keys.KEY_HOME_NOTIF_PERMISSION_REQUESTED, false);
    }

    public static void setRequestedHomeNotificationPermission(boolean requested) {
        getPreferences().edit().putBoolean(Keys.KEY_HOME_NOTIF_PERMISSION_REQUESTED, requested).apply();
    }

    public static boolean isRoundedEdgesEnabled() {
        SharedPreferences p = getPreferences();
        if (p == null) return true;
        if ("sharp".equals(p.getString(Keys.KEY_CORNER_ROUNDING_OVERRIDE, "default"))) return false;
        return p.getBoolean(Keys.KEY_ROUNDED_EDGES, true);
    }

    public static void migrateCornerSettingsIfNeeded() {
        SharedPreferences p = getPreferences();
        if (p == null) return;
        SharedPreferences.Editor e = p.edit();
        boolean changed = false;
        if (p.contains(Keys.KEY_ROUNDED_EDGES)) {
            if (!p.getBoolean(Keys.KEY_ROUNDED_EDGES, true)) {
                e.putString(Keys.KEY_CORNER_ROUNDING_OVERRIDE, "sharp");
            }
            e.remove(Keys.KEY_ROUNDED_EDGES);
            changed = true;
        }
        for (String key : new String[] {"home_card_corner_style", "settings_card_corner_style"}) {
            if (p.contains(key)) {
                e.remove(key);
                changed = true;
            }
        }
        if (changed) e.apply();
    }

    public static boolean isExpressiveShapesEnabled() {
        return getPreferences().getBoolean(Keys.KEY_EXPRESSIVE_SHAPES, true);
    }

    public static String getChangelogStyle() {
        return getPreferences().getString(Keys.KEY_CHANGELOG_STYLE, "timeline");
    }

    public static void setChangelogStyle(String style) {
        getPreferences().edit().putString(Keys.KEY_CHANGELOG_STYLE, style).apply();
    }

    public static boolean isChangelogStylePrompted() {
        return getPreferences().contains("changelog_style_prompted");
    }

    public static void setChangelogStylePrompted() {
        getPreferences().edit().putBoolean("changelog_style_prompted", true).apply();
    }

    public static boolean isReturningUser() {
        return getPreferences().getBoolean("onboarding_seen", false) || getLastSeenChangelogVersion() != -1;
    }

    public static boolean isExpressiveAnimationsEnabled() {
        return getPreferences().getBoolean(Keys.KEY_EXPRESSIVE_ANIMATIONS, true);
    }

    public static boolean isExpressiveMotionScheme() {
        return isExpressiveAnimationsEnabled()
                && getPreferences().getBoolean(Keys.KEY_EXPRESSIVE_MOTION_SCHEME, true);
    }

    public static boolean isHapticFeedbackEnabled() {
        if (isFollowSystemHapticsEnabled() && sContext != null) {
            int systemHaptic = Settings.System.getInt(
                sContext.getContentResolver(), Settings.System.HAPTIC_FEEDBACK_ENABLED, 1);
            if (systemHaptic == 0) return false;
        }
        return getPreferences().getBoolean(Keys.KEY_HAPTIC_FEEDBACK, true);
    }

    public static String getIconStyle() {
        return getPreferences().getString(Keys.KEY_ICON_STYLE, "twotone");
    }

    public static String getIconColorMode() {
        return getPreferences().getString(Keys.KEY_ICON_COLOR_MODE, "uniform");
    }

    public static String getPaletteStyle() {
        return getPreferences().getString(Keys.KEY_PALETTE_STYLE, "shizuku");
    }

    public static String getIconMorphShape() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString("icon_morph_shape", "off") : "off";
    }

    @NonNull
    public static String getIconMorphOffShape() {
        SharedPreferences p = getPreferences();
        String v = p != null ? p.getString("icon_morph_off_shape", "circle") : "circle";
        return v != null ? v : "circle";
    }

    @NonNull
    public static String getIconMorphMode() {
        SharedPreferences p = getPreferences();
        String v = p != null ? p.getString("icon_morph_mode", "spin") : "spin";
        return v != null ? v : "spin";
    }

    @NonNull
    public static String getSwitchRowDesign() {
        SharedPreferences p = getPreferences();
        String v = p != null ? p.getString("switch_row_design", "standard") : "standard";
        return v != null ? v : "standard";
    }

    public static boolean isIconMorphOnToggle() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean("icon_morph_on_toggle", true);
    }

    public static String getShapeStyle() {
        return getPreferences().getString(Keys.KEY_SHAPE_STYLE, "modern");
    }

    public static boolean isEdgeToEdgeEnabled() {
        return getPreferences().getBoolean(Keys.KEY_EDGE_TO_EDGE, true);
    }

    public static boolean isBlurUiEnabled() {
        return getPreferences().getBoolean(Keys.KEY_BLUR_UI, false);
    }

    public static boolean isExpressiveDialogsEnabled() {
        return getPreferences().getBoolean(Keys.KEY_EXPRESSIVE_DIALOGS, true);
    }

    public static boolean isAmoledPlusEnabled() {
        return getPreferences().getBoolean(Keys.KEY_AMOLED_PLUS, false);
    }

    public static boolean isOneUiThemeEnabled() {
        return getPreferences().getBoolean(Keys.KEY_ONEUI_THEME, false);
    }

    public static boolean isOneHandedModeEnabled() {
        return getPreferences().getBoolean(Keys.KEY_ONE_HANDED_MODE, false);
    }

    public static boolean isLegacyRishKeepaliveEnabled() {
        return getPreferences().getBoolean(
            Keys.KEY_LEGACY_RISH_KEEPALIVE, "dropin".equals(BuildConfig.FLAVOR));
    }

    public static void setLegacyRishKeepaliveEnabled(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_LEGACY_RISH_KEEPALIVE, enabled).apply();
    }

    public static void decideLegacyRishKeepaliveDefaultIfNeeded(Context context) {
        try {
            SharedPreferences prefs = getPreferences();
            if (prefs == null || prefs.contains(Keys.KEY_LEGACY_RISH_KEEPALIVE)) return;
            prefs.edit()
                .putBoolean(Keys.KEY_LEGACY_RISH_KEEPALIVE, "dropin".equals(BuildConfig.FLAVOR))
                .apply();
        } catch (Exception e) {
            Timber.w(e, "Legacy rish keep-alive default: could not decide");
        }
    }
    public static boolean isBoldTypographyEnabled() {
        return getPreferences().getBoolean(Keys.KEY_BOLD_TYPOGRAPHY, false);
    }

    public static boolean isExpandedHeadersEnabled() {
        return getPreferences().getBoolean(Keys.KEY_EXPANDED_HEADERS, false);
    }

    public static String getCornerRoundingOverride() {
        return getPreferences().getString(Keys.KEY_CORNER_ROUNDING_OVERRIDE, "default");
    }

    public static boolean isFollowSystemAnimations() {
        return getPreferences().getBoolean(Keys.KEY_FOLLOW_SYSTEM_ANIMATIONS, false);
    }

    public static boolean isFollowSystemHapticsEnabled() {
        return getPreferences().getBoolean(Keys.KEY_FOLLOW_SYSTEM_HAPTICS, false);
    }

    public static int getAnimationIntensity() {
        try {
            SharedPreferences prefs = getPreferences();
            if (prefs == null) return 2;
            Object raw = prefs.getAll().get(Keys.KEY_ANIMATION_INTENSITY);
            if (raw instanceof Integer) {
                return (Integer) raw;
            } else if (raw instanceof String) {
                return Integer.parseInt((String) raw);
            } else if (raw instanceof Number) {
                return ((Number) raw).intValue();
            }
        } catch (Exception ignored) {
        }
        return 2;
    }

    public static float getAnimationDurationScale() {
        if (!isExpressiveAnimationsEnabled()) {
            return 0f;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                return 0f;
            }
        }
        if (isFollowSystemAnimations() && sContext != null) {
            try {
                String raw = Settings.Global.getString(
                    sContext.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE);
                if (raw != null) return Float.parseFloat(raw);
            } catch (Exception ignored) {}
        }
        switch (getAnimationIntensity()) {
            case 0: return 0.4f;
            case 1: return 0.7f;
            case 3: return 1.35f;
            case 2:
            default: return 1.0f;
        }
    }

    public static long scaledAnimationDuration(long baseMs) {
        float scale = getAnimationDurationScale();
        if (scale <= 0f) return 0L;
        return Math.max(1L, (long) (baseMs * scale));
    }

    public static SharedPreferences getPreferences() {
        return sPreferences;
    }

    @androidx.annotation.VisibleForTesting
    public static void setPreferencesForTesting(SharedPreferences preferences) {
        sPreferences = preferences;
    }

    @NonNull
    private static Context getSettingsStorageContext(@NonNull Context context) {
        Context storageContext;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            storageContext = context.createDeviceProtectedStorageContext();
        } else {
            storageContext = context;
        }

        storageContext = new ContextWrapper(storageContext) {
            @Override
            public SharedPreferences getSharedPreferences(String name, int mode) {
                try {
                    return super.getSharedPreferences(name, mode);
                } catch (IllegalStateException e) {

                    return new EmptySharedPreferencesImpl();
                }
            }
        };

        return storageContext;
    }

    public static void initialize(Context context) {
        if (sPreferences == null) {
            sPreferences = getSettingsStorageContext(context)
                .getSharedPreferences(NAME, Context.MODE_PRIVATE);
        }
        if (sContext == null) {
            sContext = context.getApplicationContext();
        }
    }

    @IntDef({
        LaunchMethod.UNKNOWN,
        LaunchMethod.ROOT,
        LaunchMethod.ADB,
    })
    @Retention(SOURCE)
    public @interface LaunchMethod {
        int UNKNOWN = -1;
        int ROOT = 0;
        int ADB = 1;
    }

    @LaunchMethod
    public static int getLastLaunchMode() {
        return getPreferences().getInt("mode", LaunchMethod.UNKNOWN);
    }

    public static void setLastLaunchMode(@LaunchMethod int method) {
        getPreferences().edit().putInt("mode", method).apply();
    }

    public static boolean getAutoEnableUsbDebugging() {
        return getPreferences().getBoolean(Keys.KEY_AUTO_ENABLE_USB_DEBUGGING, true);
    }

    public static boolean getAutoDisableUsbDebugging() {
        return getPreferences().getBoolean(Keys.KEY_AUTO_DISABLE_USB_DEBUGGING, false);
    }

    public static boolean isStopOnWirelessAdbOffEnabled() {
        return getPreferences().getBoolean(Keys.KEY_STOP_ON_WIRELESS_ADB_OFF, true);
    }

    public static boolean isUsbPhoneSwitchNotifyEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_USB_PHONE_SWITCH_NOTIFY, false);
    }

    public static void setUsbPhoneSwitchNotifyEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit().putBoolean(Keys.KEY_USB_PHONE_SWITCH_NOTIFY, enabled).apply();
        }
    }

    public static String getAuthToken() {
        String authToken = getPreferences().getString("auth_token", null);
        if (authToken == null || authToken.isEmpty()) {
            authToken = generateAuthToken();
        }
        return authToken;
    }

    public static String generateAuthToken() {
        String token = Token.generateToken();
        getPreferences().edit().putString("auth_token", token).apply();
        return token;
    }

    public static boolean isSamsungSystemUidEscalationEnabled() {

        int oneUiVersion = af.shizuku.common.util.EnvironmentUtils.getOneUiVersion();
        return af.shizuku.common.util.EnvironmentUtils.isSamsung()
                && (oneUiVersion >= 1 && oneUiVersion <= 6)
                && getPreferences().getBoolean(Keys.KEY_SAMSUNG_SYSTEM_UID_ESCALATION_ENABLED, false);
    }

    public static boolean isSoftwareKeystoreFallbackEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SOFTWARE_KEYSTORE_FALLBACK_ENABLED, false);
    }

    public static boolean isOverlayFsProxyEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_OVERLAY_FS_PROXY_ENABLED, false);
    }

    public static boolean isRootKernelGhostingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_KERNEL_GHOSTING_ENABLED, false);
    }

    public static boolean isRootPartitionGhostingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_PARTITION_GHOSTING_ENABLED, false);
    }

    public static boolean isRootPowerGhostingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_POWER_GHOSTING_ENABLED, false);
    }

    public static boolean isBootloaderFlashOtaEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_BOOTLOADER_FLASH_OTA_ENABLED, false);
    }

    public static boolean isBootloaderFastbootdRebootEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_BOOTLOADER_FASTBOOTD_REBOOT_ENABLED, false);
    }

    public static boolean getStartOnBoot(Context context) {
        ComponentName bootCompleteReceiver = new ComponentName(context.getPackageName(), BootCompleteReceiver.class.getName());
        int state = context.getPackageManager().getComponentEnabledSetting(bootCompleteReceiver);

        if (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            return true;
        }
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    public static void setStartOnBoot(Context context, boolean enable) {
        ComponentName bootCompleteReceiver = new ComponentName(context.getPackageName(), BootCompleteReceiver.class.getName());
        context.getPackageManager().setComponentEnabledSetting(
            bootCompleteReceiver,
            enable ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        );
        getPreferences().edit().putBoolean(Keys.KEY_START_ON_BOOT, enable).apply();
    }

    public static void syncStartOnBootDefaultIfNeeded(Context context) {
        SharedPreferences prefs = getPreferences();
        if (prefs == null || prefs.getBoolean(Keys.KEY_SYNCED_START_ON_BOOT_DEFAULT, false)) return;

        ComponentName receiver = new ComponentName(context.getPackageName(), BootCompleteReceiver.class.getName());
        int state = context.getPackageManager().getComponentEnabledSetting(receiver);
        if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            setStartOnBoot(context, true);
        }
        prefs.edit().putBoolean(Keys.KEY_SYNCED_START_ON_BOOT_DEFAULT, true).apply();
    }

    public static boolean getWatchdog() {
        return getPreferences().getBoolean(Keys.KEY_WATCHDOG, false);
    }

    private static final String WATCHDOG_DEFAULT_PENDING = "pending";

    private static final String WATCHDOG_DEFAULT_SETTLED = "settled";

    private static final String[] EARLIER_BUILD_KEYS = {
        "mode",
        "onboarding_seen",
        Keys.KEY_LAST_SETTLED_STATE,
        Keys.KEY_SERVER_STARTED_BUILD,
        Keys.KEY_SYNCED_START_ON_BOOT_DEFAULT,
        Keys.KEY_MIGRATED_APPCOMPAT_LOCALES,
        Keys.KEY_LAST_SEEN_VERSION,
    };

    public static void decideSecurityDefaultsIfNeeded(Context context) {
        try {
            SharedPreferences prefs = getPreferences();
            if (prefs == null || prefs.getBoolean(Keys.KEY_SECURITY_DEFAULTS_DECIDED, false)) return;
            boolean existing = isUpgradedInstall(context) || hasEarlierBuildSettings(prefs);
            SharedPreferences.Editor editor = prefs.edit();
            if (!prefs.contains(Keys.KEY_TCP_MODE)) editor.putBoolean(Keys.KEY_TCP_MODE, existing);
            if (!prefs.contains(Keys.KEY_ALLOW_AUTOMATION_PLUGIN)) {
                editor.putBoolean(Keys.KEY_ALLOW_AUTOMATION_PLUGIN, existing);
            }
            editor.putBoolean(Keys.KEY_SECURITY_DEFAULTS_DECIDED, true).apply();
        } catch (Exception e) {
            Timber.w(e, "Security defaults: could not decide");
        }
    }

    public static boolean isCrashReportingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_CRASH_REPORTING_ASKED, false)
                && p.getBoolean(Keys.KEY_CRASH_REPORTING, false);
    }

    public static boolean isCrashReportingAsked() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_CRASH_REPORTING_ASKED, false);
    }

    public static void setCrashReportingEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit()
                    .putBoolean(Keys.KEY_CRASH_REPORTING, enabled)
                    .putBoolean(Keys.KEY_CRASH_REPORTING_ASKED, true)
                    .apply();
        }
    }

    public static boolean isAutomationPluginAllowed() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ALLOW_AUTOMATION_PLUGIN, false);
    }

    public static void decideWatchdogDefaultIfNeeded(Context context) {
        try {
            SharedPreferences prefs = getPreferences();
            if (prefs == null || prefs.contains(Keys.KEY_WATCHDOG_DEFAULT)) return;
            decideWatchdogDefault(isUpgradedInstall(context));
        } catch (Exception e) {

            Timber.w(e, "Watchdog default: could not decide");
        }
    }

    @VisibleForTesting
    public static void decideWatchdogDefault(boolean upgraded) {
        SharedPreferences prefs = getPreferences();
        if (prefs == null || prefs.contains(Keys.KEY_WATCHDOG_DEFAULT)) return;
        SharedPreferences.Editor editor = prefs.edit();
        if (prefs.contains(Keys.KEY_WATCHDOG)) {
            editor.putString(Keys.KEY_WATCHDOG_DEFAULT, WATCHDOG_DEFAULT_SETTLED);
        } else if (upgraded || hasEarlierBuildSettings(prefs)) {
            editor.putBoolean(Keys.KEY_WATCHDOG, false);
            editor.putString(Keys.KEY_WATCHDOG_DEFAULT, WATCHDOG_DEFAULT_SETTLED);
        } else {
            editor.putString(Keys.KEY_WATCHDOG_DEFAULT, WATCHDOG_DEFAULT_PENDING);
        }
        editor.apply();
    }

    private static boolean hasEarlierBuildSettings(SharedPreferences prefs) {
        for (String key : EARLIER_BUILD_KEYS) {
            if (prefs.contains(key)) return true;
        }
        return false;
    }

    public static boolean isWatchdogDefaultPending() {
        SharedPreferences p = getPreferences();
        return p != null
            && !p.contains(Keys.KEY_WATCHDOG)
            && WATCHDOG_DEFAULT_PENDING.equals(p.getString(Keys.KEY_WATCHDOG_DEFAULT, null));
    }

    public static synchronized boolean applyWatchdogDefaultOnFirstRun(Context context) {
        SharedPreferences prefs = getPreferences();
        if (prefs == null || !WATCHDOG_DEFAULT_PENDING.equals(prefs.getString(Keys.KEY_WATCHDOG_DEFAULT, null))) {
            return false;
        }
        if (prefs.contains(Keys.KEY_WATCHDOG)) {

            prefs.edit().putString(Keys.KEY_WATCHDOG_DEFAULT, WATCHDOG_DEFAULT_SETTLED).apply();
            return false;
        }

        prefs.edit()
            .putString(Keys.KEY_WATCHDOG_DEFAULT, WATCHDOG_DEFAULT_SETTLED)
            .putBoolean(Keys.KEY_WATCHDOG_EXEMPTION_PENDING, true)
            .apply();
        setWatchdog(context, true);
        return true;
    }

    public static boolean isWatchdogExemptionPending() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_WATCHDOG_EXEMPTION_PENDING, false);
    }

    public static void clearWatchdogExemptionPending() {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().remove(Keys.KEY_WATCHDOG_EXEMPTION_PENDING).apply();
    }

    public static boolean isUpgradedInstall(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.lastUpdateTime != info.firstInstallTime;
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean isWatchdogRunning() {
        return WatchdogService.isRunning();
    }

    public static void setWatchdog(Context context, boolean enable) {
        if (enable) {
            WatchdogService.start(context);
            af.shizuku.manager.receiver.WatchdogAlarmReceiver.schedule(context);
        } else {

            try {
                context.stopService(new Intent(context, af.shizuku.manager.service.ShizukuLiveService.class));
                af.shizuku.manager.utils.LiveActivityNotificationManager.INSTANCE.dismiss(context);
            } catch (Exception ignored) {
            }
            WatchdogService.stop(context);
            af.shizuku.manager.receiver.WatchdogAlarmReceiver.cancel(context);
        }
        getPreferences().edit().putBoolean(Keys.KEY_WATCHDOG, enable).apply();
        return;
    }

    public static String getHelperNotificationLevel() {
        SharedPreferences p = getPreferences();
        if (p == null) return "stopped";
        String level = p.getString(Keys.KEY_HELPER_NOTIFICATIONS, null);
        if (level != null) return level;
        return p.getBoolean(Keys.KEY_WATCHDOG_CRASH_ALERTS, true) ? "stopped" : "off";
    }

    public static void setHelperNotificationLevel(String level) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_HELPER_NOTIFICATIONS, level).apply();
    }

    public static boolean isNotificationSystemEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_NOTIFICATION_SYSTEM_ENABLED, true);
    }

    public static void setNotificationSystemEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit().putBoolean(Keys.KEY_NOTIFICATION_SYSTEM_ENABLED, enable).apply();
        }
    }

    public static boolean getTcpMode() {
        return getPreferences().getBoolean(Keys.KEY_TCP_MODE, true);
    }

    public static void setTcpMode(boolean enable) {
        getPreferences().edit().putBoolean(Keys.KEY_TCP_MODE, enable).apply();
    }

    public static boolean isDiagnosticsEnabled() {
        return getPreferences().getBoolean("diagnostics_enabled", true);
    }

    public static void setDiagnosticsEnabled(boolean enable) {
        getPreferences().edit().putBoolean("diagnostics_enabled", enable).apply();
    }

    public static boolean isAdaptiveDoctorAutoHealEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_DOCTOR_ADAPTIVE_AUTO_HEAL, true);
    }

    public static boolean isAutoRestartAfterUpdateEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AUTO_RESTART_AFTER_UPDATE, false);
    }

    public static boolean isWatchdogAutoRestartEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_WATCHDOG_AUTO_RESTART, true);
    }

    public static boolean isProblemsOnHomeEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_PROBLEMS_ON_HOME, true);
    }

    public static String getHomeDragStyle() {
        SharedPreferences p = getPreferences();
        String v = p != null ? p.getString(Keys.KEY_HOME_DRAG_STYLE, "fluid") : "fluid";
        return v != null ? v : "fluid";
    }

    public static boolean isHomeDragFluid() {
        String s = getHomeDragStyle();
        return "fluid".equals(s) || "fluid_compact".equals(s);
    }

    public static boolean isHomeDragCompact() {
        String s = getHomeDragStyle();
        return "compact".equals(s) || "fluid_compact".equals(s);
    }

    public static boolean isStopInTopBarEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_STOP_IN_TOP_BAR, false);
    }

    public static boolean isToastsOverOtherAppsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_TOASTS_OVER_OTHER_APPS, false);
    }

    public static boolean isDoctorHealPairingHelperEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DOCTOR_HEAL_PAIRING_HELPER, false);
    }

    public static void setDoctorHealPairingHelperEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DOCTOR_HEAL_PAIRING_HELPER, enable).apply();
    }

    public static boolean isDoctorReportFailedFixesEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DOCTOR_REPORT_FAILED_FIXES, false);
    }

    public static void setDoctorReportFailedFixesEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DOCTOR_REPORT_FAILED_FIXES, enable).apply();
    }

    public static void setAdaptiveDoctorAutoHealEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DOCTOR_ADAPTIVE_AUTO_HEAL, enable).apply();
    }

    public static void setAutoReconnectMdnsEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_AUTO_RECONNECT_MDNS, enable).apply();
    }

    public static int getTcpPort() {
        try {
            return Integer.parseInt(getPreferences().getString(Keys.KEY_TCP_PORT, "5555"));
        } catch (NumberFormatException e) {
            return 5555;
        }
    }

    public static void setTcpPort(@Nullable Integer port) {
        if (port != null) {
            getPreferences().edit().putString(Keys.KEY_TCP_PORT, Integer.toString(port)).apply();
        } else {
            getPreferences().edit().remove(Keys.KEY_TCP_PORT).apply();
        }

    }

    public static boolean isAutoCloseTcpPortEnabled() {
        return getPreferences().getBoolean(Keys.KEY_TCP_AUTO_CLOSE_PORT, false);
    }

    public static int getLastPort() {
        return getPreferences().getInt(Keys.KEY_LAST_PORT, 0);
    }

    public static void setLastPort(int port) {
        getPreferences().edit().putInt(Keys.KEY_LAST_PORT, port).apply();
    }

    public static boolean getLegacyPairing() {
        return getPreferences().getBoolean(Keys.KEY_LEGACY_PAIRING, false);
    }

    public static boolean isNumericalPairingKeyboardEnabled() {
        return getPreferences().getBoolean(Keys.KEY_NUMERICAL_PAIRING_KEYBOARD, true);
    }

    public static void setNumericalPairingKeyboardEnabled(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_NUMERICAL_PAIRING_KEYBOARD, enabled).apply();
    }

    public static boolean isShowUnavailableSettings() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SHOW_UNAVAILABLE_SETTINGS, false);
    }

    public static boolean isSwipeGesturesEnabled() {
        return getPreferences().getBoolean(Keys.KEY_SWIPE_GESTURES_ENABLED, true);
    }

    public static void setSwipeGesturesEnabled(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_SWIPE_GESTURES_ENABLED, enabled).apply();
    }

    public static boolean isCornerRoundingAppliedToHome() {
        return getPreferences().getBoolean(Keys.KEY_APPLY_CORNER_ROUNDING_TO_HOME, false);
    }

    public static void setCornerRoundingAppliedToHome(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_APPLY_CORNER_ROUNDING_TO_HOME, enabled).apply();
    }

    @AppCompatDelegate.NightMode
    public static int getNightMode() {
        int defValue = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (EnvironmentUtils.isWatch()) {
            defValue = AppCompatDelegate.MODE_NIGHT_YES;
        }
        return getPreferences().getInt(Keys.KEY_NIGHT_MODE, defValue);
    }

    public static boolean getLongPressOpenApp() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_OPEN_APP, true);
    }

    public static boolean getLongPressAppInfo() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_APP_INFO, true);
    }

    public static boolean getLongPressTogglePermission() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_TOGGLE_PERMISSION, true);
    }

    public static boolean getLongPressHideFromList() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_LP_HIDE_FROM_LIST, false);
    }

    public static boolean getLongPressApiScopes() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_API_SCOPES, true);
    }

    public static boolean getLongPressSelectMultiple() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_SELECT_MULTIPLE, true);
    }

    public static boolean getLongPressFreezeApp() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LP_FREEZE_APP, true);
    }

    public static boolean getLongPressFreeformResize() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_LP_FREEFORM_RESIZE, false);
    }

    public static String getSwipeRightAction() {
        SharedPreferences p = getPreferences();
        return p == null ? "open_app" : p.getString(Keys.KEY_SWIPE_RIGHT_ACTION, "open_app");
    }

    public static String getSwipeLeftAction() {
        SharedPreferences p = getPreferences();
        return p == null ? "app_info" : p.getString(Keys.KEY_SWIPE_LEFT_ACTION, "app_info");
    }

    public static boolean isSwipeSettingsSandboxEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SWIPE_SETTINGS_SANDBOX, false);
    }

    public static String getVirusTotalApiKey() {
        return getPreferences().getString(Keys.KEY_VIRUSTOTAL_API_KEY, "");
    }

    public static void setVirusTotalApiKey(String key) {
        getPreferences().edit().putString(Keys.KEY_VIRUSTOTAL_API_KEY, key).apply();
    }

    public static String getPithusApiKey() {
        return getPreferences().getString(Keys.KEY_PITHUS_API_KEY, "");
    }

    public static void setPithusApiKey(String key) {
        getPreferences().edit().putString(Keys.KEY_PITHUS_API_KEY, key).apply();
    }

    public static boolean showActivityLogHome() {
        SharedPreferences p = getPreferences();
        return (p == null || p.getBoolean(Keys.KEY_SHOW_ACTIVITY_LOG_HOME, true)) && isActivityLogEnabled();
    }

    public static boolean isShowStatusCardOutlineEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_SHOW_STATUS_CARD_OUTLINE, true);
    }

    public static void setShowStatusCardOutlineEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_STATUS_CARD_OUTLINE, enabled).apply();
    }

    public static boolean isShowHomeCardsOutlineEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SHOW_HOME_CARDS_OUTLINE, false);
    }

    public static void setShowHomeCardsOutlineEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_HOME_CARDS_OUTLINE, enabled).apply();
    }

    public static String getAppIconAlias() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_APP_ICON_ALIAS, "default") : "default";
    }

    public static void setAppIconAlias(String alias) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_APP_ICON_ALIAS, alias).apply();
    }

    public static String getStatusCardOutlineStyle() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_STATUS_CARD_OUTLINE_STYLE, "material") : "material";
    }

    public static boolean isActivityLogEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_ENABLE_ACTIVITY_LOG, true);
    }

    public static int getActivityLogRetention() {
        SharedPreferences p = getPreferences();
        return p == null ? 100 : p.getInt(Keys.KEY_ACTIVITY_LOG_RETENTION, 100);
    }

    public static void setActivityLogRetention(int retention) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putInt(Keys.KEY_ACTIVITY_LOG_RETENTION, retention).apply();
    }

    public static String getRemoteDbJson() {
        SharedPreferences p = getPreferences();
        return p == null ? null : p.getString(Keys.KEY_REMOTE_DB_JSON, null);
    }

    public static void setRemoteDbJson(String json) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_REMOTE_DB_JSON, json).apply();
    }

    public static long getLastDbUpdate() {
        SharedPreferences p = getPreferences();
        return p == null ? 0 : p.getLong(Keys.KEY_LAST_DB_UPDATE, 0);
    }

    public static void setLastDbUpdate(long time) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putLong(Keys.KEY_LAST_DB_UPDATE, time).apply();
    }

    public static String getRemoteDbEtag() {
        return getPreferences().getString(Keys.KEY_REMOTE_DB_ETAG, null);
    }

    public static void setRemoteDbEtag(String etag) {
        getPreferences().edit().putString(Keys.KEY_REMOTE_DB_ETAG, etag).apply();
    }

    public static String getRemoteDbLastModified() {
        return getPreferences().getString(Keys.KEY_REMOTE_DB_LAST_MODIFIED, null);
    }

    public static void setRemoteDbLastModified(String lastModified) {
        getPreferences().edit().putString(Keys.KEY_REMOTE_DB_LAST_MODIFIED, lastModified).apply();
    }

    public static void clearLegacyEnhancementPrefs() {
        SharedPreferences p = getPreferences();
        if (p == null || p.getBoolean("enh_prefs_cleared", false)) return;
        SharedPreferences.Editor e = p.edit();
        for (String key : p.getAll().keySet()) {
            if (key.startsWith("enh_")) e.remove(key);
        }
        e.putBoolean("enh_prefs_cleared", true).apply();
    }

    public static boolean isOnboardingSeen() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean("onboarding_seen", false);
    }

    public static void setOnboardingSeen() {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean("onboarding_seen", true).apply();
    }

    public static boolean isOnboardingV2Seen() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean("onboarding_v2_seen", false);
    }

    public static void setOnboardingV2Seen() {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean("onboarding_v2_seen", true).apply();
    }

    public static Locale getLocale() {
        String tag = getPreferences().getString(Keys.KEY_LANGUAGE, null);
        if (TextUtils.isEmpty(tag) || "SYSTEM".equals(tag)) {
            return Locale.getDefault();
        }
        return Locale.forLanguageTag(tag);
    }

    public static String getRawLanguageTag() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_LANGUAGE, null) : null;
    }

    public static boolean hasMigratedToAppCompatLocales() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_MIGRATED_APPCOMPAT_LOCALES, false);
    }

    public static void setMigratedToAppCompatLocales() {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_MIGRATED_APPCOMPAT_LOCALES, true).apply();
    }

    public static boolean isDhizukuModeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DHIZUKU_MODE, false);
    }

    public static void setDhizukuModeEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DHIZUKU_MODE, enable).apply();
    }

    public static boolean isThemedIconWanted() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_THEMED_ICON_WANTED, true);
    }

    public static void setThemedIconWanted(boolean wanted) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_THEMED_ICON_WANTED, wanted).apply();
    }

    public static boolean isCustomApiEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_CUSTOM_API_ENABLED, true);
    }

    public static void setCustomApiEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_CUSTOM_API_ENABLED, enable).apply();
    }

    public static boolean isShellInterceptorEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_SHELL_INTERCEPTOR_ENABLED, true);
    }

    public static boolean isAvfManagerEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AVF_MANAGER_ENABLED, false);
    }

    public static boolean isStorageProxyEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_STORAGE_PROXY_ENABLED, true);
    }

    public static boolean isContinuityBridgeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_CONTINUITY_BRIDGE_ENABLED, false);
    }

    public static boolean isAICorePlusEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AI_CORE_PLUS_ENABLED, false);
    }

    public static boolean isAICoreAccessibilityUserEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AICORE_A11Y_USER_ENABLED, false);
    }

    public static void recordAICoreAccessibilityBaselineIfNeeded(boolean enabledNow) {
        SharedPreferences p = getPreferences();
        if (p != null && !p.contains(Keys.KEY_AICORE_A11Y_INHERITED)) {
            p.edit().putBoolean(Keys.KEY_AICORE_A11Y_INHERITED, enabledNow).apply();
        }
    }

    public static void clearAICoreAccessibilityInherited() {
        SharedPreferences p = getPreferences();
        if (p != null && p.getBoolean(Keys.KEY_AICORE_A11Y_INHERITED, false)) {
            p.edit().putBoolean(Keys.KEY_AICORE_A11Y_INHERITED, false).apply();
        }
    }

    public static boolean isAICoreAccessibilityInherited() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AICORE_A11Y_INHERITED, false);
    }

    public static void markAICoreAccessibilityUserEnabled() {
        SharedPreferences p = getPreferences();
        if (p != null && !p.getBoolean(Keys.KEY_AICORE_A11Y_USER_ENABLED, false)) {
            p.edit().putBoolean(Keys.KEY_AICORE_A11Y_USER_ENABLED, true).apply();
        }
    }

    public static void setAICorePlusEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_AI_CORE_PLUS_ENABLED, enabled).apply();
    }

    public static boolean isAiCoreMasterEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AI_CORE_MASTER_ENABLED, false);
    }

    public static void setAiCoreMasterEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_AI_CORE_MASTER_ENABLED, enabled).apply();
    }

    public static boolean isAICoreExperimentalEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_AI_CORE_EXPERIMENTAL_ENABLED, false);
    }

    public static void setAICoreExperimentalEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_AI_CORE_EXPERIMENTAL_ENABLED, enabled).apply();
    }

    public static boolean isNpuAccelerationEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_NPU_ACCELERATION_ENABLED, false);
    }

    public static boolean isNativeWindowCrawlerEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_NATIVE_WINDOW_CRAWLER_ENABLED, false);
    }

    public static boolean isWindowManagerPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_WINDOW_MANAGER_PLUS_ENABLED, false);
    }

    public static boolean isOverlayManagerPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_OVERLAY_MANAGER_PLUS_ENABLED, false);
    }

    public static boolean isNetworkGovernorPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_NETWORK_GOVERNOR_PLUS_ENABLED, true);
    }

    public static boolean isStatusBarGovernorPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_STATUS_BAR_GOVERNOR_PLUS_ENABLED, true);
    }

    public static boolean isPackageGovernorPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_PACKAGE_GOVERNOR_PLUS_ENABLED, true);
    }

    public static boolean isDisplayTunerPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_DISPLAY_TUNER_PLUS_ENABLED, false);
    }

    public static boolean isActivityManagerPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_ACTIVITY_MANAGER_PLUS_ENABLED, true);
    }

    public static boolean isTaskManagerPlusEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_TASK_MANAGER_PLUS_ENABLED, true);
    }

    public static boolean isAdbProxyEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ADB_PROXY_ENABLED, false);
    }

    public static boolean isBinderFirewallEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_BINDER_FIREWALL_ENABLED, false);
    }

    public static void migrateFirewallAutomationIfNeeded() {
        SharedPreferences p = getPreferences();
        if (p == null || p.getBoolean(KEY_FIREWALL_AUTOMATION_MIGRATED, false)) return;
        SharedPreferences.Editor e = p.edit().putBoolean(KEY_FIREWALL_AUTOMATION_MIGRATED, true);
        if (!getTrustedNetworksSet().isEmpty()) e.putBoolean(Keys.KEY_BINDER_FIREWALL_ENABLED, true);
        e.apply();
    }

    private static final String KEY_FIREWALL_AUTOMATION_MIGRATED = "firewall_automation_migrated";

    public static final String[] IN_DEVELOPMENT_PLUS_KEYS = {
            Keys.KEY_WINDOW_MANAGER_PLUS_ENABLED,
            Keys.KEY_OVERLAY_MANAGER_PLUS_ENABLED,
            Keys.KEY_AI_CORE_PLUS_ENABLED,
            Keys.KEY_AVF_MANAGER_ENABLED,
            Keys.KEY_CONTINUITY_BRIDGE_ENABLED};

    public static void migrateInDevelopmentFeaturesOffIfNeeded() {
        SharedPreferences p = getPreferences();
        if (p == null || p.getBoolean(KEY_IN_DEV_FEATURES_OFF_MIGRATED, false)) return;
        SharedPreferences.Editor e = p.edit().putBoolean(KEY_IN_DEV_FEATURES_OFF_MIGRATED, true);
        java.util.Set<String> wasOn = new java.util.HashSet<>();
        for (String key : IN_DEVELOPMENT_PLUS_KEYS) {

            if (p.getBoolean(key, true)) wasOn.add(key);
            e.remove(key);
        }

        if (isOnboardingSeen() && !wasOn.isEmpty()) e.putStringSet(KEY_IN_DEV_FEATURES_REVIEW, wasOn);
        e.apply();
    }

    public static java.util.Set<String> getInDevelopmentFeaturesToReview() {
        SharedPreferences p = getPreferences();
        java.util.Set<String> s = p == null ? null : p.getStringSet(KEY_IN_DEV_FEATURES_REVIEW, null);
        return s == null ? java.util.Collections.emptySet() : new java.util.HashSet<>(s);
    }

    public static void finishInDevelopmentFeaturesReview(java.util.Set<String> keep) {
        SharedPreferences p = getPreferences();
        if (p == null) return;
        SharedPreferences.Editor e = p.edit().remove(KEY_IN_DEV_FEATURES_REVIEW);
        for (String key : keep) e.putBoolean(key, true);
        e.apply();
        syncAllPlusFeaturesToServer();
    }

    private static final String KEY_IN_DEV_FEATURES_OFF_MIGRATED = "in_dev_features_off_migrated";
    private static final String KEY_IN_DEV_FEATURES_REVIEW = "in_dev_features_review";

    private static volatile boolean onTrustedNetwork = false;
    @Nullable
    private static volatile Boolean appFirewallOverride = null;

    public static void setOnTrustedNetwork(boolean trusted) {
        onTrustedNetwork = trusted;
    }

    public static boolean isOnTrustedNetwork() {
        return onTrustedNetwork;
    }

    public static void setAppFirewallOverride(@Nullable Boolean enabled) {
        appFirewallOverride = enabled;
    }

    @Nullable
    public static Boolean getAppFirewallOverride() {
        return appFirewallOverride;
    }

    public static void clearAutomationFirewallState() {
        boolean changed = onTrustedNetwork || appFirewallOverride != null;
        onTrustedNetwork = false;
        appFirewallOverride = null;
        if (changed) syncAllPlusFeaturesToServer();
    }

    public static boolean isBinderFirewallEffective() {
        Boolean override = appFirewallOverride;
        if (override != null) return override;
        return isBinderFirewallEnabled() && !onTrustedNetwork;
    }

    public static boolean isBinderLoggingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_BINDER_LOGGING_ENABLED, false);
    }

    public static boolean isShadowBinderEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SHADOW_BINDER_ENABLED, false);
    }

    public static String getShadowBinderHiddenPackages() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_SHADOW_BINDER_HIDDEN_PACKAGES, "") : "";
    }

    public static String getTrustedNetworks() {
        SharedPreferences p = getPreferences();
        if (p == null) return "";
        try {
            return p.getString(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, "");
        } catch (ClassCastException e) {

            java.util.Set<String> old = null;
            try { old = p.getStringSet(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, null); } catch (Exception ignored) {}
            String migrated = old != null ? TextUtils.join(",", old) : "";
            p.edit().putString(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, migrated).apply();
            return migrated;
        }
    }

    public static void setTrustedNetworks(String commaSeparatedSsids) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, commaSeparatedSsids).apply();
    }

    public static java.util.Set<String> getTrustedNetworksSet() {
        return splitCsv(getTrustedNetworks());
    }

    public static String getAutoHidePackages() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_AUTOMATION_AUTO_HIDE_PACKAGES, "") : "";
    }

    public static java.util.Set<String> getAutoHidePackagesSet() {
        return splitCsv(getAutoHidePackages());
    }

    private static java.util.Set<String> splitCsv(String csv) {
        java.util.Set<String> result = new java.util.HashSet<>();
        if (csv == null) return result;
        for (String s : csv.split(",")) {
            String trimmed = s.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }

    public static boolean isAnyAutomationConfigured() {
        if (!getTrustedNetworksSet().isEmpty() || !getAutoHidePackagesSet().isEmpty()) return true;
        SharedPreferences p = getPreferences();
        if (p == null) return false;
        String appProfiles = p.getString(Keys.KEY_AUTOMATION_APP_PROFILES_JSON, "{}");
        return appProfiles != null && appProfiles.length() > 2 && !appProfiles.equals("{}");
    }

    public static String computeEffectiveShadowHiddenPackages(@Nullable String currentForegroundPackage) {
        java.util.LinkedHashSet<String> effective = new java.util.LinkedHashSet<>(splitCsv(getShadowBinderHiddenPackages()));
        if (currentForegroundPackage != null && getAutoHidePackagesSet().contains(currentForegroundPackage)) {
            effective.add(currentForegroundPackage);
        }
        return String.join(",", effective);
    }

    public static void pushShadowHiddenPackagesToServer(@Nullable String currentForegroundPackage) {
        if (!rikka.shizuku.Shizuku.pingBinder()) return;
        String effective = computeEffectiveShadowHiddenPackages(currentForegroundPackage);
        new Thread(() -> {
            try {
                android.os.IBinder binder = (android.os.IBinder) rikka.shizuku.Shizuku.getBinder();
                if (binder == null) return;
                moe.shizuku.server.IShizukuService service = moe.shizuku.server.IShizukuService.Stub.asInterface(binder);
                service.setPlusSetting("shadow_hidden_packages", effective);
            } catch (Exception e) {
                Timber.tag("ShizukuSettings").w(e, "Failed to push effective shadow hidden packages");
            }
        }).start();
    }

    public static void setAdbProxyEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ADB_PROXY_ENABLED, enable).apply();
    }

    public static String getAdbAuthTimeout() {
        SharedPreferences p = getPreferences();
        String v = p == null ? null : p.getString(Keys.KEY_ADB_AUTH_TIMEOUT, "system");
        return v == null || v.isEmpty() ? "system" : v;
    }

    public static boolean isOnDeviceAdbTcpEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ON_DEVICE_ADB_TCP, false);
    }

    public static boolean isForceStartWadbEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_FORCE_START_WADB, false);
    }

    public static void setForceStartWadbEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_FORCE_START_WADB, enable).apply();
    }

    public static boolean isVectorEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_VECTOR_ENABLED, false);
    }

    public static boolean isDevOptionsUnlocked() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DEV_OPTIONS_UNLOCKED, false);
    }

    public static void setDevOptionsUnlocked(boolean unlocked) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DEV_OPTIONS_UNLOCKED, unlocked).apply();
    }

    public static boolean isHideLauncherIconEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HIDE_LAUNCHER_ICON, false);
    }

    public static void setHideLauncherIconEnabled(boolean hide) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_HIDE_LAUNCHER_ICON, hide).apply();
    }

    public static boolean isExperimentalRootCompatEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_EXPERIMENTAL_ROOT_COMPAT, false);
    }

    public static boolean isUnrestrictedAppDataEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_UNRESTRICTED_APP_DATA, false);
    }

    public static boolean isUnrestrictedPersonalDataEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_UNRESTRICTED_PERSONAL_DATA, false);
    }

    public static boolean isSpoofDeviceEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SPOOF_DEVICE_ENABLED, false);
    }

    public static void setSpoofDeviceEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SPOOF_DEVICE_ENABLED, enable).apply();
    }

    public static String getSpoofTarget() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_SPOOF_TARGET, "pixel_8_pro") : "pixel_8_pro";
    }

    public static void setSpoofTarget(String target) {
        if (!InputValidationUtils.isValidSpoofTarget(target)) {
            throw new IllegalArgumentException(
                "Invalid spoof target: " + target + ". Valid targets are: " +
                InputValidationUtils.getValidSpoofTargets()
            );
        }
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_SPOOF_TARGET, target).apply();
    }

    public static boolean isSuBridgeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SU_BRIDGE_ENABLED, false);
    }

    public static void setSuBridgeEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SU_BRIDGE_ENABLED, enable).apply();
    }

    public static String getCustomSuPath() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString("custom_su_path", "") : "";
    }

    public static boolean isRootMagiskMockingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_MAGISK_MOCKING_ENABLED, false);
    }

    public static void setRootMagiskMockingEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ROOT_MAGISK_MOCKING_ENABLED, enable).apply();
    }

    public static boolean isRootAutoGrantEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_AUTO_GRANT_ENABLED, false);
    }

    public static boolean isRootFileInterceptorEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_FILE_INTERCEPTOR_ENABLED, false);
    }

    public static boolean isRootBusyboxMockingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_BUSYBOX_MOCKING_ENABLED, false);
    }

    public static void setRootBusyboxMockingEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ROOT_BUSYBOX_MOCKING_ENABLED, enable).apply();
    }

    public static boolean isStealthModeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_STEALTH_MODE, false);
    }

    public static void setStealthModeEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_STEALTH_MODE, enable).apply();
    }

    public static boolean isRootBuildPropRedirectEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_BUILD_PROP_REDIRECT_ENABLED, false);
    }

    public static boolean isRootIptablesMockingEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_ROOT_IPTABLES_MOCKING_ENABLED, false);
    }

    @Nullable
    public static String getCardOrder() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_CARD_ORDER, null) : null;
    }

    public static void setCardOrder(@Nullable String order) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_CARD_ORDER, order).apply();
    }

    public static java.util.Set<String> getHiddenHomeCards() {
        SharedPreferences p = getPreferences();

        java.util.Set<String> defaultHidden = new java.util.HashSet<>(java.util.Arrays.asList("6"));
        return p != null ? p.getStringSet(Keys.KEY_HIDDEN_HOME_CARDS, defaultHidden) : defaultHidden;
    }

    public static void setHiddenHomeCards(java.util.Set<String> hidden) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putStringSet(Keys.KEY_HIDDEN_HOME_CARDS, hidden).apply();
    }

    public static boolean isBackupCardVisible() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SHOW_BACKUP_HOME, false);
    }

    public static void setBackupCardVisible(boolean visible) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_BACKUP_HOME, visible).apply();
    }

    public static boolean isDeviceControlHomeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DEVICE_CONTROL_HOME_ENABLED, false);
    }

    public static void setDeviceControlHomeEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DEVICE_CONTROL_HOME_ENABLED, enabled).apply();
    }

    @Nullable
    public static String getExportDirUri() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getString(Keys.KEY_EXPORT_DIR_URI, null) : null;
    }

    public static void setExportDirUri(@Nullable String uri) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_EXPORT_DIR_URI, uri).apply();
    }

    public static boolean isHideDisabledPlusFeaturesEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HIDE_DISABLED_PLUS_FEATURES, false);
    }

    public static void setHideDisabledPlusFeaturesEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_HIDE_DISABLED_PLUS_FEATURES, enable).apply();
    }

    private static final java.util.concurrent.ExecutorService PLUS_SYNC_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "PlusFeatureSync"));
    private static final java.util.concurrent.atomic.AtomicBoolean PLUS_SYNC_QUEUED = new java.util.concurrent.atomic.AtomicBoolean(false);

    private static volatile android.os.Handler sMainHandler;

    private static android.os.Handler mainHandler() {
        android.os.Handler h = sMainHandler;
        if (h == null) {
            synchronized (ShizukuSettings.class) {
                if (sMainHandler == null) sMainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                h = sMainHandler;
            }
        }
        return h;
    }

    public static void syncAllPlusFeaturesToServer() {
        if (!PLUS_SYNC_QUEUED.compareAndSet(false, true)) return;
        mainHandler().post(() -> PLUS_SYNC_EXECUTOR.execute(() -> {
            PLUS_SYNC_QUEUED.set(false);
            syncAllPlusFeaturesNow();
        }));
    }

    private static void syncAllPlusFeaturesNow() {
        if (!rikka.shizuku.Shizuku.pingBinder()) return;
        {
            try {
                android.os.IBinder binder = (android.os.IBinder) rikka.shizuku.Shizuku.getBinder();
                if (binder == null) return;
                moe.shizuku.server.IShizukuService service = moe.shizuku.server.IShizukuService.Stub.asInterface(binder);
                service.updatePlusFeatureEnabled("custom_api", isCustomApiEnabled());
                service.updatePlusFeatureEnabled("shell_interceptor", isShellInterceptorEnabled());
                service.updatePlusFeatureEnabled("avf_manager", isAvfManagerEnabled());
                service.updatePlusFeatureEnabled("storage_proxy", isStorageProxyEnabled());
                service.updatePlusFeatureEnabled("continuity_bridge", isContinuityBridgeEnabled());
                service.updatePlusFeatureEnabled("ai_core_plus", isAICorePlusEnabled());
                service.updatePlusFeatureEnabled("ai_core_master", isAiCoreMasterEnabled());
                service.updatePlusFeatureEnabled("ai_core_experimental", isAICoreExperimentalEnabled());
                service.updatePlusFeatureEnabled("npu_acceleration", isNpuAccelerationEnabled());
                service.updatePlusFeatureEnabled("native_window_crawler", isNativeWindowCrawlerEnabled());
                service.updatePlusFeatureEnabled("window_manager_plus", isWindowManagerPlusEnabled());
                service.updatePlusFeatureEnabled("overlay_manager_plus", isOverlayManagerPlusEnabled());
                service.updatePlusFeatureEnabled("network_governor_plus", isNetworkGovernorPlusEnabled());
                service.updatePlusFeatureEnabled("status_bar_governor_plus", isStatusBarGovernorPlusEnabled());
                service.updatePlusFeatureEnabled("package_governor_plus", isPackageGovernorPlusEnabled());
                service.updatePlusFeatureEnabled("display_tuner_plus", isDisplayTunerPlusEnabled());
                service.updatePlusFeatureEnabled("activity_manager_plus", isActivityManagerPlusEnabled());
                service.updatePlusFeatureEnabled("task_manager_plus", isTaskManagerPlusEnabled());
                service.updatePlusFeatureEnabled("su_bridge", isSuBridgeEnabled());
                service.setPlusSetting("custom_su_path", getCustomSuPath());
                service.updatePlusFeatureEnabled("root_magisk_mocking", isRootMagiskMockingEnabled());
                service.updatePlusFeatureEnabled("root_auto_grant", isRootAutoGrantEnabled());
                service.updatePlusFeatureEnabled("root_file_interceptor", isRootFileInterceptorEnabled());
                service.updatePlusFeatureEnabled("root_busybox_mocking", isRootBusyboxMockingEnabled());
                service.updatePlusFeatureEnabled("root_build_prop_redirect", isRootBuildPropRedirectEnabled());
                service.updatePlusFeatureEnabled("root_iptables_mocking", isRootIptablesMockingEnabled());
                service.updatePlusFeatureEnabled("experimental_root", isExperimentalRootCompatEnabled());
                service.updatePlusFeatureEnabled("unrestricted_app_data", isUnrestrictedAppDataEnabled());
                service.updatePlusFeatureEnabled("unrestricted_personal_data", isUnrestrictedPersonalDataEnabled());
                service.updatePlusFeatureEnabled("spoof_device", isSpoofDeviceEnabled());
                service.setPlusSetting("spoof_target", getSpoofTarget());
                service.setPlusSetting("plus_log_access", getPlusLogAccess());
                service.setPlusSetting("adb_auth_timeout", getAdbAuthTimeout());
                service.setPlusSetting("plus_log_show_commands", String.valueOf(isPlusLogShowCommandsEnabled()));
                service.updatePlusFeatureEnabled("enable_activity_log", isActivityLogEnabled());

                service.updatePlusFeatureEnabled("binder_firewall_persistent", isBinderFirewallEnabled());
                service.updatePlusFeatureEnabled("binder_firewall", isBinderFirewallEffective());
                service.updatePlusFeatureEnabled("binder_logging", isBinderLoggingEnabled());
                service.updatePlusFeatureEnabled("shadow_binder", isShadowBinderEnabled());
                service.setPlusSetting("shadow_hidden_packages", getShadowBinderHiddenPackages());

                service.setPlusSetting("scopes_block_shell", String.valueOf(isScopesBlockShellEnabled()));
                service.setPlusSetting("shell_allowed_packages", getShellAllowedPackagesSerialized());
                service.setPlusSetting("per_app_disabled_scopes", getPerAppDisabledScopesSerialized());
                if (isCustomApiEnabled() && isWindowManagerPlusEnabled()) {
                    try {
                        af.shizuku.server.IWindowManagerPlus wmPlus = service.getWindowManagerPlus();
                        if (wmPlus != null) {
                            for (String pkg : getForceResizablePackages()) {
                                wmPlus.forceResizable(pkg, true);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                service.updatePlusFeatureEnabled("samsung_system_uid_escalation", isSamsungSystemUidEscalationEnabled());
                service.updatePlusFeatureEnabled("software_keystore_fallback", isSoftwareKeystoreFallbackEnabled());
                service.updatePlusFeatureEnabled("overlay_fs_proxy", isOverlayFsProxyEnabled());
                service.updatePlusFeatureEnabled("root_kernel_ghosting", isRootKernelGhostingEnabled());
                service.updatePlusFeatureEnabled("root_partition_ghosting", isRootPartitionGhostingEnabled());
                service.updatePlusFeatureEnabled("root_power_ghosting", isRootPowerGhostingEnabled());
                service.updatePlusFeatureEnabled("bootloader_flash_ota", isBootloaderFlashOtaEnabled());
                service.updatePlusFeatureEnabled("bootloader_fastbootd_reboot", isBootloaderFastbootdRebootEnabled());
                service.updatePlusFeatureEnabled("stealth_mode", isStealthModeEnabled());

                String suPathUri = getExportDirUri();
                if (suPathUri != null) {
                    try {
                        android.net.Uri uri = android.net.Uri.parse(suPathUri);
                        String docId = android.provider.DocumentsContract.getTreeDocumentId(uri);
                        if (docId != null && docId.startsWith("raw:")) {
                            docId = docId.substring("raw:".length());
                        }
                        String resolvedPath = null;
                        if (docId.startsWith("primary:")) {
                            String relative = docId.substring("primary:".length());
                            resolvedPath = "/storage/emulated/0/" + (relative.isEmpty() ? "" : relative + "/") + "su";
                        } else if (docId.contains(":")) {
                            String[] parts = docId.split(":");
                            if (parts.length > 1) {
                                resolvedPath = "/storage/" + parts[0] + "/" + parts[1] + "/su";
                            }
                        } else if (docId.startsWith("Download") || docId.startsWith("Documents") || docId.startsWith("Movies")) {
                            resolvedPath = "/storage/emulated/0/" + docId + "/su";
                        }

                        if (resolvedPath != null) {
                            service.setPlusSetting("su_path", resolvedPath);
                        }
                    } catch (Exception e) {
                        Timber.tag("ShizukuSettings").w(e, "failed to update su_path");
                    }
                }
            } catch (Throwable tr) {
                Timber.tag("ShizukuSettings").w(tr, "failed to sync plus features");
            }
        }
    }

    public static boolean isAutoUpdateEnabled() {
        return getPreferences().getBoolean(Keys.KEY_AUTO_UPDATE_ENABLED, true);
    }

    public static void setAutoUpdateEnabled(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_AUTO_UPDATE_ENABLED, enabled).apply();
    }

    public static boolean isAutoInstallEnabled() {
        return getPreferences().getBoolean(Keys.KEY_AUTO_INSTALL_ENABLED, false);
    }

    public static void setAutoInstallEnabled(boolean enabled) {
        getPreferences().edit().putBoolean(Keys.KEY_AUTO_INSTALL_ENABLED, enabled).apply();
    }

    public static int getUpdateCheckIntervalHours() {
        try {
            return Integer.parseInt(getPreferences().getString(Keys.KEY_UPDATE_CHECK_INTERVAL, "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    public static int getLastNotifiedUpdateCode() {
        return getPreferences().getInt(Keys.KEY_LAST_NOTIFIED_UPDATE_CODE, 0);
    }

    public static void setLastNotifiedUpdateCode(int code) {
        getPreferences().edit().putInt(Keys.KEY_LAST_NOTIFIED_UPDATE_CODE, code).apply();
    }

    public static long getLastUpdateCheckTime() {
        return getPreferences().getLong(Keys.KEY_LAST_UPDATE_CHECK, 0);
    }

    public static void setLastUpdateCheckTime(long time) {
        getPreferences().edit().putLong(Keys.KEY_LAST_UPDATE_CHECK, time).apply();
    }

    public static boolean wasLastUpdateCheckFailed() {
        return getPreferences().getBoolean(Keys.KEY_LAST_CHECK_FAILED, false);
    }

    public static void setLastUpdateCheckFailed(boolean failed) {
        getPreferences().edit().putBoolean(Keys.KEY_LAST_CHECK_FAILED, failed).apply();
    }

    public static String getUpdateChannel() {
        return getPreferences().getString(Keys.KEY_UPDATE_CHANNEL, "stable");
    }

    public static void setUpdateChannel(String channel) {
        getPreferences().edit().putString(Keys.KEY_UPDATE_CHANNEL, channel).apply();
    }

    public static boolean isCompanionModeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_COMPANION_MODE, false);
    }

    public static void setCompanionModeEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_COMPANION_MODE, enable).apply();
    }

    public static boolean isCompanionFallbackEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_COMPANION_FALLBACK, true);
    }

    public static void setCompanionFallbackEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_COMPANION_FALLBACK, enable).apply();
    }

    public static boolean isLiveActivityEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_LIVE_ACTIVITY_ENABLED, true);
    }
    public static void setLiveActivityEnabled(boolean enable) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_LIVE_ACTIVITY_ENABLED, enable).apply();
    }

    public static boolean isAutoReconnectMdnsEnabled() {
        SharedPreferences p = getPreferences();

        return p != null && p.getBoolean(Keys.KEY_AUTO_RECONNECT_MDNS, false);
    }

    public static boolean isDeviceHardeningEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_DEVICE_HARDENING_ENABLED, true);
    }

    public static void setDeviceHardeningEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_DEVICE_HARDENING_ENABLED, enabled).apply();
    }

    public static boolean isHideBackupSettingsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HIDE_BACKUP_SETTINGS, false);
    }

    public static void setHideBackupSettingsEnabled(boolean hide) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_HIDE_BACKUP_SETTINGS, hide).apply();
    }

    @Nullable
    public static String getCustomAppLabel() {
        SharedPreferences p = getPreferences();
        String label = p != null ? p.getString(Keys.KEY_CUSTOM_APP_LABEL, null) : null;
        return (label != null && !label.isEmpty()) ? label : null;
    }

    public static boolean hasAnyAutomationRulesConfigured() {
        SharedPreferences p = getPreferences();
        if (p == null) return false;

        String trustedNetworks;
        try {
            trustedNetworks = p.getString(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, "");
        } catch (ClassCastException e) {
            java.util.Set<String> old = null;
            try { old = p.getStringSet(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, null); } catch (Exception ignored) {}
            trustedNetworks = old != null ? TextUtils.join(",", old) : "";
            p.edit().putString(Keys.KEY_AUTOMATION_TRUSTED_NETWORKS, trustedNetworks).apply();
        }
        String autoHide = p.getString(Keys.KEY_AUTOMATION_AUTO_HIDE_PACKAGES, "");
        String appProfiles = p.getString(Keys.KEY_AUTOMATION_APP_PROFILES_JSON, "{}");
        boolean hasNetworks = trustedNetworks != null && !trustedNetworks.trim().isEmpty();
        boolean hasAutoHide = autoHide != null && !autoHide.trim().isEmpty();
        boolean hasProfiles = appProfiles != null && appProfiles.length() > 2 && !appProfiles.equals("{}");
        return hasNetworks || hasAutoHide || hasProfiles;
    }

    @NonNull
    public static String getAutomationAppProfilesJson() {
        SharedPreferences p = getPreferences();
        if (p == null) return "{}";
        String json = p.getString(Keys.KEY_AUTOMATION_APP_PROFILES_JSON, "{}");
        return json != null ? json : "{}";
    }

    public static void setAutomationAppProfilesJson(@NonNull String json) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_AUTOMATION_APP_PROFILES_JSON, json).apply();
    }

    public static boolean isAutoSyncPeerSettingsEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_AUTO_SYNC_PEER_SETTINGS, true);
    }

    public static void setAutoSyncPeerSettingsEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_AUTO_SYNC_PEER_SETTINGS, enabled).apply();
    }

    public static long getSettingsLastModified() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getLong(Keys.KEY_SETTINGS_LAST_MODIFIED, 0L) : 0L;
    }

    public static void setSettingsLastModified(long timestamp) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putLong(Keys.KEY_SETTINGS_LAST_MODIFIED, timestamp).apply();
    }

    public static int getLastGrantedAppCount() {
        SharedPreferences p = getPreferences();
        return p != null ? p.getInt(Keys.KEY_LAST_GRANTED_APP_COUNT, -1) : -1;
    }

    public static void setLastGrantedAppCount(int count) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putInt(Keys.KEY_LAST_GRANTED_APP_COUNT, count).apply();
    }

    public static boolean isShowAdvancedSettingsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SHOW_ADVANCED_SETTINGS, false);
    }

    public static void setShowAdvancedSettingsEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_ADVANCED_SETTINGS, enabled).apply();
    }

    public static boolean isFloatingNavBarEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_FLOATING_NAV_BAR_ENABLED, false);
    }

    public static void setFloatingNavBarEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_FLOATING_NAV_BAR_ENABLED, enabled).apply();
    }

    @NonNull
    public static String getCustomAppName(Context context) {
        SharedPreferences p = getPreferences();
        String custom = p != null ? p.getString(Keys.KEY_CUSTOM_APP_NAME, "") : "";
        if (custom != null && !custom.trim().isEmpty()) {
            return custom.trim();
        }
        return context != null ? context.getString(R.string.app_name) : "Shizukaa";
    }

    public static boolean isExperimentalScreenTransitionsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_EXPERIMENTAL_SCREEN_TRANSITIONS, false);
    }

    public static boolean isTerminalExportSuEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_TERMINAL_EXPORT_SU, false);
    }

    public static void setTerminalExportSuEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_TERMINAL_EXPORT_SU, enabled).apply();
    }

    public static boolean isHomeQuickMoveEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HOME_QUICK_MOVE, false);
    }

    public static boolean isGrayscaleOffIconsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_GRAYSCALE_OFF_ICONS, false);
    }

    public static boolean isSettingsLayoutEditorEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SETTINGS_LAYOUT_EDITOR, false);
    }

    public static boolean isSwitchMatchIconColorEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SWITCH_MATCH_ICON_COLOR, false);
    }

    public static boolean isDhizukuLimitedModeEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_DHIZUKU_LIMITED_MODE, false);
    }

    public static boolean isHomeCompactCardsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HOME_COMPACT_CARDS, false);
    }

    public static boolean isWavyProgressEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && (p.getBoolean(Keys.KEY_WAVY_PROGRESS, false)
                || p.getBoolean(Keys.KEY_EXPRESSIVE_CONTROLS_PREVIEW, false));
    }

    public static boolean isExpressiveControlsPreviewEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_EXPRESSIVE_CONTROLS_PREVIEW, false);
    }

    public static boolean isExperimentalColorSchemesEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_EXPERIMENTAL_COLOR_SCHEMES, false);
    }

    public static boolean isExperimentalAppIdentityEnabled() {
        SharedPreferences p = getPreferences();
        if (p == null) return false;
        if (p.contains(Keys.KEY_EXPERIMENTAL_APP_IDENTITY)) {
            return p.getBoolean(Keys.KEY_EXPERIMENTAL_APP_IDENTITY, false);
        }
        String alias = p.getString(Keys.KEY_APP_ICON_ALIAS, "default");
        String name = p.getString(Keys.KEY_CUSTOM_APP_NAME, "");
        return !"default".equals(alias) || (name != null && !name.trim().isEmpty());
    }

    public static void setExperimentalAppIdentityEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_EXPERIMENTAL_APP_IDENTITY, enabled).apply();
    }

    public static void clearSeededCustomAppNameOnce() {
        SharedPreferences p = getPreferences();
        if (p == null || p.getBoolean(Keys.KEY_CUSTOM_APP_NAME_SEED_CLEARED, false)) return;
        String name = p.getString(Keys.KEY_CUSTOM_APP_NAME, "");
        SharedPreferences.Editor editor = p.edit().putBoolean(Keys.KEY_CUSTOM_APP_NAME_SEED_CLEARED, true);
        if (name != null && ("Shizukaa".equals(name.trim()) || "Shizuku".equals(name.trim()))) {
            editor.remove(Keys.KEY_CUSTOM_APP_NAME);
        }
        editor.apply();
    }

    public static void setCustomAppName(String name) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_CUSTOM_APP_NAME, name != null ? name.trim() : "").apply();
    }

    @NonNull
    public static String getFloatingNavLabelMode() {
        SharedPreferences p = getPreferences();
        String mode = p != null ? p.getString(Keys.KEY_FLOATING_NAV_LABEL_MODE, "labeled") : "labeled";
        return mode != null ? mode : "labeled";
    }

    public static void setFloatingNavLabelMode(String mode) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putString(Keys.KEY_FLOATING_NAV_LABEL_MODE, mode).apply();
    }

    public static boolean isAppsControlsAtBottom() {
        return getPreferences().getBoolean(Keys.KEY_APPS_CONTROLS_BOTTOM, false);
    }

    public static String getAppsDockStyle() {
        return getPreferences().getString(Keys.KEY_APPS_DOCK_STYLE, "card");
    }

    public static boolean isFloatingNavAutohideEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_FLOATING_NAV_AUTOHIDE, true);
    }

    public static void setFloatingNavAutohideEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_FLOATING_NAV_AUTOHIDE, enabled).apply();
    }

    public static boolean isHighContrastEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_HIGH_CONTRAST, false);
    }

    public static void setHighContrastEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_HIGH_CONTRAST, enabled).apply();
    }

    public static boolean isHomeLayoutLocked() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_LOCK_HOME_LAYOUT, false);
    }

    public static void setHomeLayoutLocked(boolean locked) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_LOCK_HOME_LAYOUT, locked).apply();
    }

    @NonNull
    public static String getPerAppDisabledScopesSerialized() {
        SharedPreferences p = getPreferences();
        if (p == null) return "";
        String val = p.getString(Keys.KEY_PER_APP_DISABLED_SCOPES, "");
        return val != null ? val : "";
    }

    @NonNull
    public static java.util.Set<String> getAppDisabledScopes(String packageName) {
        java.util.Set<String> result = new java.util.HashSet<>();
        if (packageName == null || packageName.isEmpty()) return result;
        String serialized = getPerAppDisabledScopesSerialized();
        if (serialized.isEmpty()) return result;
        String prefix = packageName + ":";
        for (String entry : serialized.split(";")) {
            if (entry.startsWith(prefix)) {
                String scopesPart = entry.substring(prefix.length());
                for (String s : scopesPart.split("\\|")) {
                    if (!s.trim().isEmpty()) {
                        result.add(s.trim());
                    }
                }
            }
        }
        return result;
    }

    public static boolean isScopesBlockShellEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_SCOPES_BLOCK_SHELL, true);
    }

    public static void setScopesBlockShellEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p == null) return;
        p.edit().putBoolean(Keys.KEY_SCOPES_BLOCK_SHELL, enabled).apply();
        syncAllPlusFeaturesToServer();
    }

    @NonNull
    public static java.util.Set<String> getShellAllowedPackages() {
        java.util.Set<String> packages = new java.util.TreeSet<>();
        SharedPreferences p = getPreferences();
        if (p == null) return packages;
        for (String pkg : p.getString(Keys.KEY_SHELL_ALLOWED_PACKAGES, "").split(";")) {
            if (!pkg.trim().isEmpty()) packages.add(pkg.trim());
        }
        return packages;
    }

    @Nullable
    private static String getShellAllowedPackagesSerialized() {
        java.util.Set<String> packages = getShellAllowedPackages();
        return packages.isEmpty() ? null : android.text.TextUtils.join(";", packages);
    }

    public static boolean isShellAllowedForApp(String packageName) {
        return getShellAllowedPackages().contains(packageName);
    }

    public static void setAppScopeRules(String packageName, java.util.Set<String> disabledScopes, boolean keepShell) {
        if (packageName == null || packageName.isEmpty()) return;
        SharedPreferences p = getPreferences();
        if (p == null) return;
        java.util.Set<String> allowed = getShellAllowedPackages();
        if (keepShell ? allowed.add(packageName) : allowed.remove(packageName)) {
            p.edit().putString(Keys.KEY_SHELL_ALLOWED_PACKAGES, android.text.TextUtils.join(";", allowed)).apply();
        }
        setAppDisabledScopes(packageName, disabledScopes);
    }

    public static void setAppDisabledScopes(String packageName, java.util.Set<String> disabledScopes) {
        if (packageName == null || packageName.isEmpty()) return;
        SharedPreferences p = getPreferences();
        if (p == null) return;
        String serialized = getPerAppDisabledScopesSerialized();
        java.util.List<String> entries = new java.util.ArrayList<>();
        String prefix = packageName + ":";
        if (!serialized.isEmpty()) {
            for (String entry : serialized.split(";")) {
                if (!entry.trim().isEmpty() && !entry.startsWith(prefix)) {
                    entries.add(entry.trim());
                }
            }
        }
        if (disabledScopes != null && !disabledScopes.isEmpty()) {
            entries.add(prefix + android.text.TextUtils.join("|", disabledScopes));
        }
        String updated = android.text.TextUtils.join(";", entries);
        p.edit().putString(Keys.KEY_PER_APP_DISABLED_SCOPES, updated).apply();
        syncAllPlusFeaturesToServer();
    }

    @NonNull
    public static java.util.Set<String> getForceResizablePackages() {
        SharedPreferences p = getPreferences();
        if (p == null) return new java.util.HashSet<>();
        java.util.Set<String> stored = p.getStringSet(Keys.KEY_FORCE_RESIZABLE_PACKAGES, null);
        return stored != null ? new java.util.HashSet<>(stored) : new java.util.HashSet<>();
    }

    public static boolean isAppForceResizable(String packageName) {
        if (packageName == null || packageName.isEmpty()) return false;
        return getForceResizablePackages().contains(packageName);
    }

    public static void setAppForceResizable(String packageName, boolean enabled) {
        if (packageName == null || packageName.isEmpty()) return;
        SharedPreferences p = getPreferences();
        if (p == null) return;
        java.util.Set<String> current = getForceResizablePackages();
        if (enabled) {
            current.add(packageName);
        } else {
            current.remove(packageName);
        }
        p.edit().putStringSet(Keys.KEY_FORCE_RESIZABLE_PACKAGES, current).apply();
    }

    public static boolean isAdaptiveRecommendationsEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_ADAPTIVE_RECOMMENDATIONS_ENABLED, true);
    }

    public static void setAdaptiveRecommendationsEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ADAPTIVE_RECOMMENDATIONS_ENABLED, enabled).apply();
    }

    public static boolean isRootToAdbFallbackEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_ROOT_TO_ADB_FALLBACK_ENABLED, true);
    }

    public static void setRootToAdbFallbackEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ROOT_TO_ADB_FALLBACK_ENABLED, enabled).apply();
    }

    public static boolean isAdbLoopbackProbeEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_ADB_LOOPBACK_PROBE_ENABLED, true);
    }

    public static void setAdbLoopbackProbeEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_ADB_LOOPBACK_PROBE_ENABLED, enabled).apply();
    }

    public static String getPlusLogAccess() {
        SharedPreferences p = getPreferences();
        String v = p == null ? null : p.getString(Keys.KEY_PLUS_LOG_ACCESS, "own");
        return "off".equals(v) || "all".equals(v) ? v : "own";
    }

    public static boolean isPlusLogShowCommandsEnabled() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_PLUS_LOG_SHOW_COMMANDS, false);
    }

    public static boolean isShowAppDescriptionsEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_SHOW_APP_DESCRIPTIONS, true);
    }

    public static void setShowAppDescriptionsEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_APP_DESCRIPTIONS, enabled).apply();
    }

    public static boolean isShowPlusFeatureHintsEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_SHOW_PLUS_FEATURE_HINTS, true);
    }

    public static void setShowPlusFeatureHintsEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) p.edit().putBoolean(Keys.KEY_SHOW_PLUS_FEATURE_HINTS, enabled).apply();
    }

    public static boolean isDpmFreezeEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_DPM_FREEZE_ENABLED, true);
    }

    public static void setDpmFreezeEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit().putBoolean(Keys.KEY_DPM_FREEZE_ENABLED, enabled).apply();
        }
    }

    public static boolean isSettingDisablingOptional() {
        SharedPreferences p = getPreferences();
        return p != null && p.getBoolean(Keys.KEY_SETTING_DISABLING_OPTIONAL, false);
    }

    public static void setSettingDisablingOptional(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit().putBoolean(Keys.KEY_SETTING_DISABLING_OPTIONAL, enabled).apply();
        }
    }

    public static boolean isHideTopSettingsWithNavbarEnabled() {
        SharedPreferences p = getPreferences();
        return p == null || p.getBoolean(Keys.KEY_HIDE_TOP_SETTINGS_WITH_NAVBAR, true);
    }

    public static void setHideTopSettingsWithNavbarEnabled(boolean enabled) {
        SharedPreferences p = getPreferences();
        if (p != null) {
            p.edit().putBoolean(Keys.KEY_HIDE_TOP_SETTINGS_WITH_NAVBAR, enabled).apply();
        }
    }
}
