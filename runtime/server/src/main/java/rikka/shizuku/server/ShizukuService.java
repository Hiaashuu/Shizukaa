package rikka.shizuku.server;

import static android.Manifest.permission.WRITE_SECURE_SETTINGS;
import static rikka.shizuku.ShizukuApiConstants.ATTACH_APPLICATION_API_VERSION;
import static rikka.shizuku.ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_PERMISSION_GRANTED;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_SERVER_PATCH_VERSION;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_SERVER_SECONTEXT;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_SERVER_UID;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_SERVER_VERSION;
import static rikka.shizuku.ShizukuApiConstants.BIND_APPLICATION_SHOULD_SHOW_REQUEST_PERMISSION_RATIONALE;
import static rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED;
import static rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_IS_ONETIME;
import static rikka.shizuku.server.ServerConstants.MANAGER_APPLICATION_ID;
import static rikka.shizuku.server.ServerConstants.PERMISSION;

import android.content.Context;
import android.content.IContentProvider;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.PackageManager;
import android.content.pm.UserInfo;
import android.ddm.DdmHandleAppName;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;
import org.json.JSONObject;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import kotlin.collections.ArraysKt;
import af.shizuku.api.BinderContainer;
import rikka.core.util.BuildUtils;
import af.shizuku.common.util.OsUtils;
import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuApplication;
import af.shizuku.server.IVirtualMachineManager;
import af.shizuku.server.IStorageProxy;
import af.shizuku.server.IAICorePlus;
import af.shizuku.server.IWindowManagerPlus;
import af.shizuku.server.IContinuityBridge;
import af.shizuku.server.IOverlayManagerPlus;
import af.shizuku.server.INetworkGovernorPlus;
import af.shizuku.server.IActivityManagerPlus;
import af.shizuku.server.IStatusBarGovernorPlus;
import af.shizuku.server.IPackageGovernorPlus;
import af.shizuku.server.IDisplayTunerPlus;
import af.shizuku.server.IAppInspector;
import af.shizuku.server.IPrivilegedDataSource;
import af.shizuku.server.IBackupRestorePlus;
import af.shizuku.server.IApkPatcher;
import af.shizuku.server.IDeviceControlPlus;
import af.shizuku.server.ITaskManagerPlus;
import rikka.hidden.compat.ActivityManagerApis;
import rikka.hidden.compat.DeviceIdleControllerApis;
import rikka.hidden.compat.PackageManagerApis;
import rikka.hidden.compat.PermissionManagerApis;
import af.shizuku.common.compat.Android17Compat;
import af.shizuku.common.compat.InstalledPackagesCompat;
import rikka.hidden.compat.UserManagerApis;
import rikka.parcelablelist.ParcelableListSlice;
import rikka.rish.RishConfig;
import rikka.shizuku.ShizukuApiConstants;
import rikka.shizuku.server.api.IContentProviderUtils;
import rikka.shizuku.server.util.HandlerUtil;
import rikka.shizuku.server.util.Logger;
import af.shizuku.common.util.UserHandleCompat;
import rikka.shizuku.server.ClientManager;
import rikka.shizuku.server.ClientRecord;

public class ShizukuService extends Service<ShizukuUserServiceManager, ShizukuClientManager, ShizukuConfigManager> {

    @SuppressWarnings("unused")
    private static android.net.LocalServerSocket instanceLock;

    private static boolean acquireInstanceLock() {
        long deadline = android.os.SystemClock.uptimeMillis() + 3_000;
        while (true) {
            try {
                instanceLock = new android.net.LocalServerSocket("shizuku_plus_server.instance");
                return true;
            } catch (java.io.IOException e) {

                String msg = String.valueOf(e.getMessage());
                boolean inUse = msg.contains("in use") || msg.contains("EADDRINUSE")
                        || (e.getCause() instanceof android.system.ErrnoException
                                && ((android.system.ErrnoException) e.getCause()).errno == android.system.OsConstants.EADDRINUSE);
                if (!inUse) {
                    LOGGER.w(e, "Instance lock unavailable; continuing without it");
                    return true;
                }
                if (android.os.SystemClock.uptimeMillis() >= deadline) return false;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    return false;
                }
            }
        }
    }

    public static void main(String[] args) {
        DdmHandleAppName.setAppName("shizuku_plus_server", 0);
        if (!acquireInstanceLock()) {
            LOGGER.w("Another shizuku_plus_server is already running; exiting this duplicate (pid %d)", android.os.Process.myPid());
            System.exit(0);
            return;
        }
        RishConfig.setLibraryPath(System.getProperty("shizuku.library.path"));

        Looper.prepareMainLooper();
        new ShizukuService();
        Looper.loop();
    }

    private static void waitSystemService(String name) {
        while (ServiceManager.getService(name) == null) {
            try {
                LOGGER.i("service " + name + " is not started, waiting...");
                ServiceManager.class.getMethod("waitForService", String.class).invoke(null, name);
            } catch (Exception e) {
                LOGGER.w(e.getMessage(), e);
            }
        }
    }

    private static volatile java.util.Set<Signature> pinnedManagerSigners;
    private static volatile boolean managerPinResolved;

    private static synchronized void pinManagerFromClassPath() {
        if (managerPinResolved) return;
        String classPath = System.getProperty("java.class.path");
        if (classPath == null || classPath.isEmpty()) {
            managerPinResolved = true;
            return;
        }
        boolean lookedUp = false;
        for (String id : new String[]{ServerConstants.PLUS_APPLICATION_ID, ServerConstants.DROPIN_APPLICATION_ID}) {
            ApplicationInfo ai;
            try {
                ai = Android17Compat.getApplicationInfo(id, 0, 0);
            } catch (Throwable e) {
                continue;
            }
            if (ai == null) continue;
            lookedUp = true;
            if (!classPath.equals(ai.sourceDir)) continue;
            Signature[] signers;
            try {
                signers = currentSigners(id);
            } catch (Throwable e) {
                signers = null;
            }
            if (signers == null || signers.length == 0) break;
            pinnedManagerSigners = new java.util.HashSet<>(java.util.Arrays.asList(signers));

            MANAGER_APPLICATION_ID = id;
            LOGGER.i("Manager pinned to %s (started from its APK)", id);
            break;
        }

        if (lookedUp) managerPinResolved = true;
        if (lookedUp && pinnedManagerSigners == null) {
            LOGGER.w("Manager signers not pinned: %s is not an installed manager APK", classPath);
        }
    }

    private static boolean matchesPinnedSigners(String packageName) {
        java.util.Set<Signature> pin = pinnedManagerSigners;
        if (pin == null) return true;
        Signature[] actual;
        try {
            actual = currentSigners(packageName);
        } catch (Throwable e) {
            return true;
        }
        if (actual == null || actual.length == 0) return true;

        return !java.util.Collections.disjoint(pin, java.util.Arrays.asList(actual));
    }

    public static ApplicationInfo getManagerApplicationInfo() {
        pinManagerFromClassPath();
        String manager = MANAGER_APPLICATION_ID;
        ApplicationInfo ai = Android17Compat.getApplicationInfo(manager, 0, 0);
        if (ai != null) {
            if (matchesPinnedSigners(manager)) return ai;
            LOGGER.w("%s is not signed like the APK this server started from; not trusting it", manager);
        }

        String other = ServerConstants.DROPIN_APPLICATION_ID.equals(manager)
                ? ServerConstants.PLUS_APPLICATION_ID : ServerConstants.DROPIN_APPLICATION_ID;
        if (pinnedManagerSigners == null && !ServerConstants.DROPIN_APPLICATION_ID.equals(other)) return null;
        ApplicationInfo otherAi = Android17Compat.getApplicationInfo(other, 0, 0);
        if (otherAi != null && matchesPinnedSigners(other)) {
            MANAGER_APPLICATION_ID = other;
            return otherAi;
        }
        return null;
    }

    @SuppressWarnings({"FieldCanBeLocal"})
    private final Handler mainHandler = rikka.shizuku.server.ktx.HandlerKt.getMainHandler();

    private final ShizukuClientManager clientManager;
    private static final List<String> serverLogs = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    private static final int MAX_SERVER_LOGS = 100;
    private final ShizukuConfigManager configManager;
    private volatile int managerAppId;

    private volatile int secondaryManagerAppId;

    private volatile long lastManagerAppIdRefresh;

    private static final String FEATURE_UNRESTRICTED_APP_DATA = "unrestricted_app_data";
    private static final String FEATURE_UNRESTRICTED_PERSONAL_DATA = "unrestricted_personal_data";

    static final class SubBinderRule {
        final String name;

        final String[] scopes;

        final String feature;

        final boolean managerAlways;

        final String consent;

        SubBinderRule(String name, String scope, String feature, boolean managerAlways) {
            this(name, scope == null ? new String[0] : new String[] {scope}, feature, managerAlways, null);
        }

        SubBinderRule(String name, String[] scopes, String feature, boolean managerAlways, String consent) {
            this.name = name;
            this.scopes = scopes;
            this.feature = feature;
            this.managerAlways = managerAlways;
            this.consent = consent;
        }
    }

    static final SubBinderRule RULE_VIRTUAL_MACHINE_MANAGER = new SubBinderRule("VirtualMachineManager", null, "avf_manager", false);
    static final SubBinderRule RULE_STORAGE_PROXY = new SubBinderRule("StorageProxy", null, "storage_proxy", false);

    static final SubBinderRule RULE_AI_CORE = new SubBinderRule("AICorePlus", null, "ai_core_plus", true);
    static final SubBinderRule RULE_WINDOW_MANAGER = new SubBinderRule("WindowManagerPlus", null, "window_manager_plus", false);

    static final SubBinderRule RULE_CONTINUITY_BRIDGE = new SubBinderRule("ContinuityBridge",
            new String[] {"personal_data"}, "continuity_bridge", false, FEATURE_UNRESTRICTED_PERSONAL_DATA);
    static final SubBinderRule RULE_OVERLAY_MANAGER = new SubBinderRule("OverlayManagerPlus", null, "overlay_manager_plus", false);
    static final SubBinderRule RULE_NETWORK_GOVERNOR = new SubBinderRule("NetworkGovernorPlus", "system_settings", "network_governor_plus", false);
    static final SubBinderRule RULE_ACTIVITY_MANAGER = new SubBinderRule("ActivityManagerPlus", "activity_manager", "activity_manager_plus", false);
    static final SubBinderRule RULE_TASK_MANAGER = new SubBinderRule("TaskManagerPlus", "activity_manager", "task_manager_plus", false);
    static final SubBinderRule RULE_STATUS_BAR_GOVERNOR = new SubBinderRule("StatusBarGovernorPlus", "system_settings", "status_bar_governor_plus", false);
    static final SubBinderRule RULE_PACKAGE_GOVERNOR = new SubBinderRule("PackageGovernorPlus", "package_manager", "package_governor_plus", false);
    static final SubBinderRule RULE_DISPLAY_TUNER = new SubBinderRule("DisplayTunerPlus", "system_settings", "display_tuner_plus", false);
    static final SubBinderRule RULE_APK_PATCHER = new SubBinderRule("ApkPatcher", "package_manager", null, false);

    static final SubBinderRule RULE_APP_INSPECTOR = new SubBinderRule("AppInspector",
            new String[] {"activity_manager", "personal_data"}, FEATURE_UNRESTRICTED_PERSONAL_DATA, true, null);
    static final SubBinderRule RULE_PRIVILEGED_DATA_SOURCE = new SubBinderRule("PrivilegedDataSource",
            new String[] {"personal_data"}, FEATURE_UNRESTRICTED_PERSONAL_DATA, true, null);
    static final SubBinderRule RULE_BACKUP_RESTORE = new SubBinderRule("BackupRestorePlus", "package_manager", FEATURE_UNRESTRICTED_APP_DATA, true);
    static final SubBinderRule RULE_DEVICE_CONTROL = new SubBinderRule("DeviceControlPlus",
            new String[] {"system_settings", "personal_data"}, FEATURE_UNRESTRICTED_PERSONAL_DATA, true, null);

    private final Lazy<VirtualMachineManagerImpl> virtualMachineManager = new Lazy<>(() -> new VirtualMachineManagerImpl(() -> isSubBinderAllowed(RULE_VIRTUAL_MACHINE_MANAGER)));
    private final Lazy<StorageProxyImpl> storageProxy = new Lazy<>(() -> new StorageProxyImpl(
            () -> isSubBinderAllowed(RULE_STORAGE_PROXY),
            () -> isFeatureEnabled(FEATURE_UNRESTRICTED_APP_DATA),
            () -> isRiskyBinderAllowed("StorageProxy.openContentUri", FEATURE_UNRESTRICTED_PERSONAL_DATA)));
    private final AICorePlusImpl aiCorePlus;
    private final Lazy<WindowManagerPlusImpl> windowManagerPlus = new Lazy<>(() -> new WindowManagerPlusImpl(() -> isSubBinderAllowed(RULE_WINDOW_MANAGER)));
    private final Lazy<ContinuityBridgeImpl> continuityBridge = new Lazy<>(() -> new ContinuityBridgeImpl(() -> isSubBinderAllowed(RULE_CONTINUITY_BRIDGE)));
    private final Lazy<OverlayManagerPlusImpl> overlayManagerPlus = new Lazy<>(() -> new OverlayManagerPlusImpl(() -> isSubBinderAllowed(RULE_OVERLAY_MANAGER)));
    private final Lazy<NetworkGovernorPlusImpl> networkGovernorPlus = new Lazy<>(() -> new NetworkGovernorPlusImpl(() -> isSubBinderAllowed(RULE_NETWORK_GOVERNOR)));
    private final Lazy<ActivityManagerPlusImpl> activityManagerPlus = new Lazy<>(() -> new ActivityManagerPlusImpl(() -> isSubBinderAllowed(RULE_ACTIVITY_MANAGER)));
    private final Lazy<TaskManagerPlusImpl> taskManagerPlus = new Lazy<>(() -> new TaskManagerPlusImpl(() -> isSubBinderAllowed(RULE_TASK_MANAGER)));
    private final Lazy<StatusBarGovernorPlusImpl> statusBarGovernorPlus = new Lazy<>(() -> new StatusBarGovernorPlusImpl(() -> isSubBinderAllowed(RULE_STATUS_BAR_GOVERNOR)));
    private final Lazy<PackageGovernorPlusImpl> packageGovernorPlus = new Lazy<>(() -> new PackageGovernorPlusImpl(() -> isSubBinderAllowed(RULE_PACKAGE_GOVERNOR)));
    private final Lazy<DisplayTunerPlusImpl> displayTunerPlus = new Lazy<>(() -> new DisplayTunerPlusImpl(() -> isSubBinderAllowed(RULE_DISPLAY_TUNER)));
    private final Lazy<AppInspectorImpl> appInspector = new Lazy<>(() -> new AppInspectorImpl(() -> isSubBinderAllowed(RULE_APP_INSPECTOR)));
    private final Lazy<PrivilegedDataSourceImpl> privilegedDataSource = new Lazy<>(() -> new PrivilegedDataSourceImpl(() -> isSubBinderAllowed(RULE_PRIVILEGED_DATA_SOURCE)));
    private final Lazy<BackupRestorePlusImpl> backupRestorePlus = new Lazy<>(() -> new BackupRestorePlusImpl(() -> isSubBinderAllowed(RULE_BACKUP_RESTORE)));
    private final Lazy<ApkPatcherImpl> apkPatcher = new Lazy<>(() -> new ApkPatcherImpl(
            () -> isSubBinderAllowed(RULE_APK_PATCHER),
            () -> isFeatureEnabled(FEATURE_UNRESTRICTED_APP_DATA)));
    private final Lazy<DeviceControlPlusImpl> deviceControlPlus = new Lazy<>(() -> new DeviceControlPlusImpl(() -> isSubBinderAllowed(RULE_DEVICE_CONTROL)));

    private void migratePermissionGrants() {
        if (configManager.isPermGrantMigrationDone()) {
            LOGGER.i("migratePermissionGrants: already done, skipping");
            return;
        }
        List<Integer> allowedUids = configManager.getAllowedUids();
        if (allowedUids.isEmpty()) {
            configManager.markPermGrantMigrationDone();
            return;
        }
        LOGGER.i("migratePermissionGrants: backfilling %d authorized UIDs (one-time)", allowedUids.size());
        int migrated = 0;
        for (int uid : allowedUids) {
            int userId = UserHandleCompat.getUserId(uid);
            for (String packageName : PackageManagerApis.getPackagesForUidNoThrow(uid)) {
                PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS, userId);
                if (pi == null || pi.requestedPermissions == null) continue;

                String permToGrant = null;
                if (ArraysKt.contains(pi.requestedPermissions, PERMISSION)) {
                    permToGrant = PERMISSION;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL)) {
                    permToGrant = ServerConstants.PERMISSION_ORIGINAL;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_LEGACY)) {
                    permToGrant = ServerConstants.PERMISSION_LEGACY;
                }
                if (permToGrant == null) continue;

                try {
                    Android17Compat.grantRuntimePermission(packageName, permToGrant, userId);
                    migrated++;
                } catch (Throwable e) {
                    LOGGER.w(e, "migratePermissionGrants: grant failed for %s (%s)", packageName, permToGrant);
                }
            }
        }
        LOGGER.i("migratePermissionGrants: backfilled %d permission(s)", migrated);
        configManager.markPermGrantMigrationDone();
    }

    private void grantManagerEssentialPermissions() {
        try {
            int userId = UserHandleCompat.getUserId(android.os.Process.myUid());
            String[] managerIds = new String[]{
                MANAGER_APPLICATION_ID,
                ServerConstants.DROPIN_APPLICATION_ID,
                ServerConstants.PLUS_APPLICATION_ID
            };
            for (String pkg : managerIds) {
                if (pkg == null) continue;

                if (!isSignedLikeManager(pkg)) continue;
                try {
                    Android17Compat.grantRuntimePermission(pkg, WRITE_SECURE_SETTINGS, userId);
                    Android17Compat.grantRuntimePermission(pkg, "android.permission.DUMP", userId);
                    ApplicationInfo ai = Android17Compat.getApplicationInfo(pkg, 0, userId);
                    if (ai != null) {

                        setAppOpsAllowedByName(pkg, ai.uid, MANAGER_APP_OPS);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable e) {
            LOGGER.w("grantManagerEssentialPermissions failed", e);
        }
    }

    private void disablePhantomProcessKiller() {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            int userId = UserHandleCompat.getUserId(android.os.Process.myUid());

            IContentProvider settingsProvider = ActivityManagerApis.getContentProviderExternal(
                    "settings", userId, null, "com.android.shell");
            if (settingsProvider != null) {
                try {
                    Bundle extras = new Bundle();
                    extras.putString("value", "false");
                    IContentProviderUtils.callCompat(
                            settingsProvider, null, "settings",
                            "PUT_global", "settings_enable_monitor_phantom_procs", extras);
                } catch (Exception e) {
                    LOGGER.w("phantom killer: settings ContentProvider write failed", e);
                }
            }

            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    java.lang.reflect.Method method = android.provider.DeviceConfig.class
                            .getMethod("setGlobalSyncDisabledForTests", int.class);
                    int mode = 2;
                    try {
                        mode = android.provider.DeviceConfig.class
                                .getField("SYNC_DISABLED_MODE_PERSISTENT").getInt(null);
                    } catch (Exception ignored) {}
                    method.invoke(null, mode);
                }
            } catch (Exception e) {
                LOGGER.w("phantom killer: DeviceConfig sync disable failed", e);
            }

            try {
                Class<?> dc = Class.forName("android.provider.DeviceConfig");
                java.lang.reflect.Method setProperty = dc.getMethod("setProperty",
                        String.class, String.class, String.class, boolean.class);
                setProperty.invoke(null, "activity_manager", "max_phantom_processes",
                        "2147483647", false);
            } catch (Exception e) {
                LOGGER.w("phantom killer: DeviceConfig setProperty failed", e);
            }

            LOGGER.i("Phantom Process Killer mitigation applied");
        } catch (Exception e) {
            LOGGER.w("Failed to mitigate Phantom Process Killer", e);
        }
    }

    private boolean applyAdbAuthTimeout(String setting) {
        if (android.os.Process.myUid() != 2000 || setting == null || "system".equals(setting)) return false;
        String millis;
        if ("never".equals(setting)) {
            millis = "0";
        } else {
            try {
                long hours = Long.parseLong(setting);
                if (hours <= 0 || hours > 24 * 365) return false;
                millis = String.valueOf(hours * 3600_000L);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        int userId = UserHandleCompat.getUserId(android.os.Process.myUid());
        IContentProvider settingsProvider;
        try {
            settingsProvider = ActivityManagerApis.getContentProviderExternal(
                    "settings", userId, null, "com.android.shell");
        } catch (Exception e) {
            LOGGER.w("failed to get settings provider", e);
            return false;
        }
        if (settingsProvider == null) return false;
        try {
            Bundle extras = new Bundle();
            extras.putString("value", millis);

            IContentProviderUtils.callCompat(settingsProvider, "com.android.shell", "settings",
                    "PUT_global", "adb_allowed_connection_time", extras);
            LOGGER.i("ADB authorization time limit set to %s", setting);
            return true;
        } catch (Exception e) {
            LOGGER.w("failed to update adb_allowed_connection_time", e);
            return false;
        } finally {
            try {
                ActivityManagerApis.removeContentProviderExternal("settings", null);
            } catch (Throwable t) {
                LOGGER.w(t, "removeContentProviderExternal(settings)");
            }
        }
    }

    private void ensureAdbTcpPersistence() {
        try {
            int uid = android.os.Process.myUid();
            int userId = UserHandleCompat.getUserId(uid);

            if (uid == 2000 || uid == 0) {
                String persistPort = android.os.SystemProperties.get("persist.adb.tcp.port", "");
                String currentPort = android.os.SystemProperties.get("service.adb.tcp.port", "");

                boolean adbdRunning = "running".equals(android.os.SystemProperties.get("init.svc.adbd", ""));
                if (adbdRunning && !persistPort.isEmpty() && !"-1".equals(persistPort) && !"0".equals(persistPort)) {
                    if (currentPort.isEmpty() || "-1".equals(currentPort) || "0".equals(currentPort)) {
                        LOGGER.i("Restoring active ADB TCP mode (port %s) from persistent configuration", persistPort);
                        android.os.SystemProperties.set("service.adb.tcp.port", persistPort);
                        android.os.SystemProperties.set("ctl.restart", "adbd");
                    }
                }
            }
        } catch (Throwable t) {
            LOGGER.w("Failed to ensure ADB TCP persistence", t);
        }
    }

    public ShizukuService() {
        super();

        loadSecurityState(getConfigManager());

        Thread.setDefaultUncaughtExceptionHandler(this::onUncaughtException);

        HandlerUtil.setMainHandler(mainHandler);

        LOGGER.i("starting server...");

        waitSystemService("package");
        waitSystemService(Context.ACTIVITY_SERVICE);
        waitSystemService(Context.USER_SERVICE);
        waitSystemService(Context.APP_OPS_SERVICE);

        disablePhantomProcessKiller();
        ensureAdbTcpPersistence();

        ApplicationInfo ai = getManagerApplicationInfo();
        if (ai == null) {
            System.exit(ServerConstants.MANAGER_APP_NOT_FOUND);
        }

        assert ai != null;
        managerAppId = ai.uid;

        String otherApplicationId = ServerConstants.DROPIN_APPLICATION_ID.equals(ServerConstants.MANAGER_APPLICATION_ID)
                ? ServerConstants.PLUS_APPLICATION_ID : ServerConstants.DROPIN_APPLICATION_ID;
        ApplicationInfo secondaryAi = Android17Compat.getApplicationInfo(otherApplicationId, 0, 0);
        secondaryManagerAppId = secondaryAi != null && isSignedLikeManager(otherApplicationId) ? secondaryAi.uid : -1;

        configManager = getConfigManager();
        clientManager = getClientManager();
        aiCorePlus = new AICorePlusImpl(clientManager, this, () -> isSubBinderAllowed(RULE_AI_CORE),
                () -> isRiskyBinderAllowed("AICorePlus", FEATURE_UNRESTRICTED_PERSONAL_DATA));

        watchManagerApk(ai.sourceDir);

        BinderSender.register(this);

        ((Logger) LOGGER).setEventDispatcher((priority, tag, message, throwable) -> {
            List<ClientRecord> records = new java.util.ArrayList<>(clientManager.findClients(managerAppId));
            if (secondaryManagerAppId != -1) {
                records.addAll(clientManager.findClients(secondaryManagerAppId));
            }
            for (ClientRecord record : records) {
                if (record.client != null) {
                    try {
                        JSONObject json = new JSONObject();
                        json.put("priority", priority);

                        json.put("level", priority >= Log.ASSERT ? "FATAL" : priority >= Log.ERROR ? "ERROR" : "WARN");
                        json.put("tag", tag);
                        json.put("message", message);
                        if (throwable != null) {
                            json.put("stacktrace", Log.getStackTraceString(throwable));
                        }
                        record.client.dispatchSentryEvent(json.toString());
                    } catch (Throwable ignored) {
                    }
                }
            }
        });

        mainHandler.post(() -> {
            grantManagerEssentialPermissions();
            migratePermissionGrants();

            sendBinderToManager();
            sendBinderToClient();
        });

    }

    private void revokeAutoGrantedPermissions() {
        try {
            java.util.Set<String> granted = configManager.getAutoGrantedPermissions();
            if (granted.isEmpty()) return;
            int defaultUserId = UserHandleCompat.getUserId(android.os.Process.myUid());
            int revoked = 0;
            for (String key : granted) {
                String[] parts = key.split("\\|");
                if (parts.length < 2 || parts[0].isEmpty()) continue;
                String pkg = parts[0];
                if (MANAGER_APPLICATION_ID.equals(pkg) || ServerConstants.DROPIN_APPLICATION_ID.equals(pkg)
                        || ServerConstants.PLUS_APPLICATION_ID.equals(pkg)) {
                    continue;
                }
                int userId = defaultUserId;
                if (parts.length > 2) {
                    try {
                        userId = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {
                    }
                }
                try {
                    Android17Compat.revokeRuntimePermission(pkg, parts[1], userId);
                    revoked++;
                } catch (Throwable ignored) {
                }
            }
            configManager.clearAutoGrantedPermissions();
            LOGGER.i("autoGrant: turned off, revoked %d of %d grants", revoked, granted.size());
        } catch (Throwable e) {
            LOGGER.w(e, "autoGrant: revoke failed");
        }
    }

    @Override
    public ShizukuUserServiceManager onCreateUserServiceManager() {

        return new ShizukuUserServiceManager(uid -> shellBlockingScope(uid, null) != null, userServiceScopeLock());
    }

    @Override
    public ShizukuClientManager onCreateClientManager() {
        return new ShizukuClientManager(getConfigManager());
    }

    @Override
    public ShizukuConfigManager onCreateConfigManager() {
        return new ShizukuConfigManager(ShizukuService::isTrustedPermission);
    }

    @Override
    public boolean checkCallerManagerPermission(String func, int callingUid, int callingPid) {
        int appId = UserHandleCompat.getAppId(callingUid);
        if (isManagerAppId(appId)) {
            return true;
        }

        if (refreshManagerAppIdsThrottled()) {
            return isManagerAppId(appId);
        }
        return false;
    }

    private static boolean isSignedLikeManager(String packageName) {
        String manager = MANAGER_APPLICATION_ID;
        if (manager == null || packageName == null) return false;
        if (manager.equals(packageName)) return matchesPinnedSigners(packageName);
        try {
            Signature[] expected = currentSigners(manager);
            Signature[] actual = currentSigners(packageName);
            if (expected == null || actual == null || expected.length == 0) return false;
            return new java.util.HashSet<>(java.util.Arrays.asList(expected))
                    .equals(new java.util.HashSet<>(java.util.Arrays.asList(actual)));
        } catch (Throwable e) {
            LOGGER.w(e, "signature check failed for %s", packageName);
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static Signature[] currentSigners(String packageName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES, 0);
            if (pi == null || pi.signingInfo == null) return null;
            return pi.signingInfo.hasMultipleSigners()
                    ? pi.signingInfo.getApkContentsSigners()
                    : pi.signingInfo.getSigningCertificateHistory();
        }
        PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_SIGNATURES, 0);
        return pi != null ? pi.signatures : null;
    }

    private boolean isManagerAppId(int appId) {
        int cleanAppId = UserHandleCompat.getAppId(appId);
        int cleanManagerAppId = UserHandleCompat.getAppId(managerAppId);
        int cleanSecondaryAppId = secondaryManagerAppId != -1 ? UserHandleCompat.getAppId(secondaryManagerAppId) : -1;
        return cleanAppId == cleanManagerAppId || (cleanSecondaryAppId != -1 && cleanAppId == cleanSecondaryAppId);
    }

    private synchronized boolean refreshManagerAppIdsThrottled() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastManagerAppIdRefresh < 5000L) {
            return false;
        }
        lastManagerAppIdRefresh = now;
        ApplicationInfo ai = getManagerApplicationInfo();
        if (ai == null) {
            return false;
        }
        updateManagerAppIds(ai);
        return true;
    }

    private synchronized void updateManagerAppIds(ApplicationInfo ai) {
        managerAppId = ai.uid;
        String otherApplicationId = ServerConstants.DROPIN_APPLICATION_ID.equals(ServerConstants.MANAGER_APPLICATION_ID)
                ? ServerConstants.PLUS_APPLICATION_ID : ServerConstants.DROPIN_APPLICATION_ID;
        ApplicationInfo secondaryAi = Android17Compat.getApplicationInfo(otherApplicationId, 0, 0);
        secondaryManagerAppId = secondaryAi != null && isSignedLikeManager(otherApplicationId) ? secondaryAi.uid : -1;
        LOGGER.i("Re-resolved manager appId=%d secondary=%d", managerAppId, secondaryManagerAppId);
    }

    private static final long MANAGER_APK_SETTLE_MS = 1500;

    private final ApkChangedListener managerApkListener =
            () -> mainHandler.postDelayed(this::onManagerApkChanged, MANAGER_APK_SETTLE_MS);

    private final java.util.concurrent.atomic.AtomicBoolean managerApkRetryPending =
            new java.util.concurrent.atomic.AtomicBoolean();

    private void watchManagerApk(String sourceDir) {
        ApkChangedObservers.stop(managerApkListener);
        if (!ApkChangedObservers.start(sourceDir, managerApkListener)) {
            retryManagerApkWatch();
            return;
        }
        mainHandler.postDelayed(() -> {
            ApplicationInfo now = getManagerApplicationInfo();
            if (now == null) {
                exitManagerMissing();
                return;
            }
            if (!sourceDir.equals(now.sourceDir) || !new java.io.File(sourceDir).exists()) {
                updateManagerAppIds(now);
                watchManagerApk(now.sourceDir);
            }
        }, MANAGER_APK_SETTLE_MS);
    }

    private void retryManagerApkWatch() {
        if (!managerApkRetryPending.compareAndSet(false, true)) {
            return;
        }
        LOGGER.w("manager APK is not ready to watch, retrying...");
        mainHandler.postDelayed(() -> {
            managerApkRetryPending.set(false);
            onManagerApkChanged();
        }, MANAGER_APK_SETTLE_MS);
    }

    private void onManagerApkChanged() {
        ApplicationInfo now = getManagerApplicationInfo();
        if (now == null) {
            exitManagerMissing();
            return;
        }
        updateManagerAppIds(now);
        watchManagerApk(now.sourceDir);
    }

    private void exitManagerMissing() {
        LOGGER.w("manager app is uninstalled in user 0, exiting...");
        saveConfigAndExit(ServerConstants.MANAGER_APP_NOT_FOUND);
    }

    private static final String[] PERMISSION_DEFINERS = {
            ServerConstants.PLUS_APPLICATION_ID, ServerConstants.DROPIN_APPLICATION_ID
    };
    private static final long TRUSTED_PERMISSION_TTL_MS = 10_000;
    private static final long UNTRUSTED_PERMISSION_TTL_MS = 1_000;
    private static final java.util.concurrent.ConcurrentHashMap<String, long[]> trustedPermissionCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    static boolean isTrustedPermission(String name) {
        long now = android.os.SystemClock.elapsedRealtime();
        long[] cached = trustedPermissionCache.get(name);

        if (cached != null && now - cached[1] < (cached[0] == 1 ? TRUSTED_PERMISSION_TTL_MS : UNTRUSTED_PERMISSION_TTL_MS))
            return cached[0] == 1;
        boolean trusted = false;
        for (String pkg : PERMISSION_DEFINERS) {

            if (ServerConstants.PERMISSION.equals(name) && !matchesPinnedSigners(pkg)) continue;
            try {
                PackageInfo pi = Android17Compat.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS, 0);
                if (pi == null || pi.permissions == null) continue;
                for (android.content.pm.PermissionInfo p : pi.permissions) {
                    if (name.equals(p.name) &&
                        (p.protectionLevel & android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) == android.content.pm.PermissionInfo.PROTECTION_DANGEROUS) {
                        trusted = true;
                        break;
                    }
                }
            } catch (Throwable tr) {
                LOGGER.w(tr, "isTrustedPermission %s in %s", name, pkg);
            }
            if (trusted) break;
        }
        trustedPermissionCache.put(name, new long[] {trusted ? 1 : 0, now});
        return trusted;
    }

    private int checkCallingPermission() {
        try {
            int pid = Binder.getCallingPid();
            int uid = Binder.getCallingUid();

            if (isTrustedPermission(ServerConstants.PERMISSION) &&
                ActivityManagerApis.checkPermission(ServerConstants.PERMISSION, pid, uid) == PackageManager.PERMISSION_GRANTED)
                return PackageManager.PERMISSION_GRANTED;
            if (isTrustedPermission(ServerConstants.PERMISSION_ORIGINAL) &&
                ActivityManagerApis.checkPermission(ServerConstants.PERMISSION_ORIGINAL, pid, uid) == PackageManager.PERMISSION_GRANTED)
                return PackageManager.PERMISSION_GRANTED;
            return PackageManager.PERMISSION_DENIED;
        } catch (Throwable tr) {
            LOGGER.w(tr, "checkCallingPermission");
            return PackageManager.PERMISSION_DENIED;
        }
    }

    @Override
    public boolean checkCallerPermission(String func, int callingUid, int callingPid, @Nullable ClientRecord clientRecord) {
        int appId = UserHandleCompat.getAppId(callingUid);
        if (isManagerAppId(appId)) {
            return true;
        }
        if (refreshManagerAppIdsThrottled() && isManagerAppId(appId)) {
            return true;
        }

        if (clientRecord != null) {
            if (clientRecord.allowed) {
                return true;
            }
            if (checkCallingPermission() == PackageManager.PERMISSION_GRANTED ||
                (getFlagsForUidInternal(callingUid, ConfigManager.MASK_PERMISSION, true) & ConfigManager.FLAG_ALLOWED) == ConfigManager.FLAG_ALLOWED) {
                clientRecord.allowed = true;
                return true;
            }
            return false;
        }
        if (checkCallingPermission() == PackageManager.PERMISSION_GRANTED) {
            return true;
        }

        if ((getFlagsForUidInternal(callingUid, ConfigManager.MASK_PERMISSION, false) & ConfigManager.FLAG_ALLOWED) == ConfigManager.FLAG_ALLOWED) {
            return true;
        }
        return false;
    }

    @Override
    public void exit() {
        enforceManagerPermission("exit");
        LOGGER.i("exit");
        saveConfigAndExit(0);
    }

    void onUncaughtException(Thread thread, Throwable throwable) {
        LOGGER.e(throwable, "Uncaught exception in server thread " + thread.getName());
        try {

            Thread.sleep(500);
        } catch (Throwable ignored) {
        }

        saveConfigAndExit(1);
    }

    private static final long EXIT_FLUSH_TIMEOUT_MS = 2000;

    private void saveConfigAndExit(int status) {
        ShizukuConfigManager config = configManager;
        if (config != null) {
            flushBeforeExit(config, exitFlushTimeoutMillis());
        }
        exitProcess(status);
    }

    private static void flushBeforeExit(ShizukuConfigManager config, long timeoutMs) {
        Thread flush = new Thread(() -> {
            try {
                if (!config.flushPendingWrite()) {
                    LOGGER.e("the config could not be saved before exiting; changes since the last save are lost");
                }
            } catch (Throwable t) {
                LOGGER.e(t, "cannot write the config before exiting; changes since the last save are lost");
            }
        }, "config-flush");
        flush.setDaemon(true);
        try {
            flush.start();
        } catch (Throwable t) {
            LOGGER.w(t, "cannot start the config write before exiting");
            return;
        }
        try {
            flush.join(timeoutMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (flush.isAlive()) {
            LOGGER.w("the config write did not finish within %d ms; exiting without waiting for it", timeoutMs);
        }
    }

    static long exitFlushTimeoutMillis() {
        return EXIT_FLUSH_TIMEOUT_MS;
    }

    static void exitProcess(int status) {
        System.exit(status);
    }

    @Override
    public void attachUserService(IBinder binder, Bundle options) {
        enforceManagerPermission("attachUserService");

        super.attachUserService(binder, options);
    }

    @Override
    public void attachApplication(IShizukuApplication application, Bundle args) {
        if (application == null || args == null) {
            return;
        }

        String requestPackageName = args.getString(ATTACH_APPLICATION_PACKAGE_NAME);
        if (requestPackageName == null) {
            return;
        }
        int apiVersion = args.getInt(ATTACH_APPLICATION_API_VERSION, -1);

        int callingPid = Binder.getCallingPid();
        int callingUid = Binder.getCallingUid();
        boolean isManager;
        ClientRecord clientRecord = null;

        List<String> packages = PackageManagerApis.getPackagesForUidNoThrow(callingUid);
        if (!packages.isEmpty() && !packages.contains(requestPackageName)) {

            LOGGER.w("Request package " + requestPackageName + "does not belong to uid " + callingUid);
            throw new SecurityException("Request package " + requestPackageName + "does not belong to uid " + callingUid);
        }

        int callingAppId = UserHandleCompat.getAppId(callingUid);
        isManager = (MANAGER_APPLICATION_ID.equals(requestPackageName)
                    && (!packages.isEmpty() || isManagerAppId(callingAppId)
                        || (refreshManagerAppIdsThrottled() && isManagerAppId(callingAppId))))
                || ((ServerConstants.DROPIN_APPLICATION_ID.equals(requestPackageName)
                        || ServerConstants.PLUS_APPLICATION_ID.equals(requestPackageName))
                    && isManagerAppId(UserHandleCompat.getAppId(callingUid)));

        if (isManager) {
            grantManagerEssentialPermissions();
        }

        synchronized (this) {
            ClientRecord existing = clientManager.findClientExact(callingUid, callingPid);
            if (existing == null) {
                clientRecord = clientManager.addClient(callingUid, callingPid, application, requestPackageName, apiVersion);
                if (clientRecord == null) {
                    LOGGER.e("Add client failed");
                    return;
                }
            } else {
                clientRecord = existing;
            }
        }

        LOGGER.d("attachApplication: %s %d %d", requestPackageName, callingUid, callingPid);

        int replyServerVersion = ShizukuApiConstants.SERVER_VERSION;
        if (apiVersion == -1) {

            replyServerVersion = 12;
        }

        Bundle reply = new Bundle();
        reply.putInt(BIND_APPLICATION_SERVER_UID, OsUtils.getUid());
        reply.putInt(BIND_APPLICATION_SERVER_VERSION, replyServerVersion);
        reply.putString(BIND_APPLICATION_SERVER_SECONTEXT, OsUtils.getSELinuxContext());
        reply.putInt(BIND_APPLICATION_SERVER_PATCH_VERSION, ShizukuApiConstants.SERVER_PATCH_VERSION);
        if (!isManager) {
            ClientRecord record = Objects.requireNonNull(clientRecord);

            if (!record.allowed) {
                if (checkCallingPermission() == PackageManager.PERMISSION_GRANTED ||
                    (getFlagsForUidInternal(callingUid, ConfigManager.MASK_PERMISSION, true) & ConfigManager.FLAG_ALLOWED) == ConfigManager.FLAG_ALLOWED) {
                    record.allowed = true;
                }
            }
            reply.putBoolean(BIND_APPLICATION_PERMISSION_GRANTED, record.allowed);
            reply.putBoolean(BIND_APPLICATION_SHOULD_SHOW_REQUEST_PERMISSION_RATIONALE, false);
            try {
                Android17Compat.grantRuntimePermission(MANAGER_APPLICATION_ID,
                        WRITE_SECURE_SETTINGS, UserHandleCompat.getUserId(callingUid));
            } catch (Throwable e) {
                LOGGER.w(e, "grant WRITE_SECURE_SETTINGS");
            }
        }
        try {

            DeviceIdleControllerApis.addPowerSaveTempWhitelistApp(requestPackageName, 30 * 1000,
                    UserHandleCompat.getUserId(callingUid), 316, "shell");
        } catch (Throwable e) {
            LOGGER.w(e, "Failed to add %s to power save temp whitelist before bindApplication", requestPackageName);
        }
        if (!isManager) dispatchLog(requestPackageName, "Connected to Shizuku");
        try {

            application.bindApplication(reply);
        } catch (Throwable e) {

            LOGGER.w(e, "bindApplication failed for %s, scheduling retry", requestPackageName);
            scheduleBindApplicationRetry(application, reply, requestPackageName, UserHandleCompat.getUserId(callingUid), 0);
        }
    }

    private static final long[] BIND_APPLICATION_RETRY_DELAYS_MS = {300, 1000, 3000, 9000};

    private static void scheduleBindApplicationRetry(IShizukuApplication application, Bundle reply,
                                                       String requestPackageName, int userId, int attempt) {
        HandlerUtil.getMainHandler().postDelayed(() -> {
            IBinder binder = application.asBinder();
            if (binder != null && !binder.isBinderAlive()) {
                LOGGER.w("Skipping bindApplication retry for %s: binder is dead", requestPackageName);
                return;
            }

            try {
                DeviceIdleControllerApis.addPowerSaveTempWhitelistApp(requestPackageName, 30 * 1000,
                        userId, 316, "shell");
            } catch (Throwable ignored) {
            }
            try {
                application.bindApplication(reply);
            } catch (Throwable retryError) {
                if (attempt + 1 < BIND_APPLICATION_RETRY_DELAYS_MS.length) {
                    LOGGER.w(retryError, "Retry %d failed for bindApplication to %s, scheduling next retry", attempt + 1, requestPackageName);
                    scheduleBindApplicationRetry(application, reply, requestPackageName, userId, attempt + 1);
                } else {

                    LOGGER.w("All bindApplication retries failed for %s, trying legacy descriptor", requestPackageName);
                    try {
                        Parcel data = Parcel.obtain();
                        try {
                            data.writeInterfaceToken("moe.shizuku.server.IShizukuApplication");

                            data.writeInt(1);
                            reply.writeToParcel(data, 0);
                            application.asBinder().transact(1, data, null, IBinder.FLAG_ONEWAY);
                            LOGGER.i("Successfully sent bindApplication via legacy descriptor to " + requestPackageName);
                        } finally {
                            data.recycle();
                        }
                    } catch (Throwable e2) {
                        LOGGER.e(e2, "attachApplication legacy also failed for " + requestPackageName);
                    }
                }
            }
        }, BIND_APPLICATION_RETRY_DELAYS_MS[attempt]);
    }

    private final java.util.Map<String, Boolean> featureEnabledMap = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<String, String> plusSettingsMap = new java.util.concurrent.ConcurrentHashMap<>();

    static final java.util.Set<String> PERSISTED_FEATURES = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList(
            "binder_firewall", FEATURE_UNRESTRICTED_APP_DATA, FEATURE_UNRESTRICTED_PERSONAL_DATA)));
    static final java.util.Set<String> PERSISTED_SETTINGS = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList(
            "per_app_disabled_scopes", "firewall_blocked_descriptors",
            "scopes_block_shell", "shell_allowed_packages")));

    static final String SETTING_SCOPES_BLOCK_SHELL = "scopes_block_shell";

    static final String SETTING_SHELL_ALLOWED_PACKAGES = "shell_allowed_packages";

    private static final java.util.Set<String> SHELL_ACCESS_SETTINGS = java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList(
            "per_app_disabled_scopes", SETTING_SCOPES_BLOCK_SHELL, SETTING_SHELL_ALLOWED_PACKAGES)));

    private volatile boolean binderFirewallPersistentManaged = false;

    private static final Object USER_SERVICE_SCOPE_LOCK = new Object();

    Object userServiceScopeLock() {
        return USER_SERVICE_SCOPE_LOCK;
    }

    private static String featureKeyWithoutSuffix(String key) {
        return key != null && key.endsWith("_enabled") ? key.substring(0, key.length() - "_enabled".length()) : key;
    }

    void loadSecurityState(ShizukuConfigManager config) {
        try {
            for (java.util.Map.Entry<String, Boolean> e : config.getSecurityFeatures().entrySet()) {
                if (e.getValue() != null && PERSISTED_FEATURES.contains(e.getKey())) {
                    featureEnabledMap.put(e.getKey(), e.getValue());
                }
            }
            for (java.util.Map.Entry<String, String> e : config.getSecuritySettings().entrySet()) {
                if (e.getValue() != null && PERSISTED_SETTINGS.contains(e.getKey())) {
                    plusSettingsMap.put(e.getKey(), e.getValue());
                }
            }
            LOGGER.i("security state from the config file: firewall=%b, per-app scope rules=%b, unrestricted app data=%b, personal data=%b",
                    isFeatureEnabled("binder_firewall"), hasPerAppScopeRules(),
                    isFeatureEnabled(FEATURE_UNRESTRICTED_APP_DATA), isFeatureEnabled(FEATURE_UNRESTRICTED_PERSONAL_DATA));
        } catch (Throwable tr) {
            LOGGER.e(tr, "can't apply the stored security state; the server runs with its defaults until the manager syncs");
        }
    }

    private boolean isFeatureEnabled(String key) {

        Boolean value = featureEnabledMap.get(key);
        if (value != null) return value;

        value = key.endsWith("_enabled")
                ? featureEnabledMap.get(key.substring(0, key.length() - "_enabled".length()))
                : featureEnabledMap.get(key + "_enabled");
        if (value != null) return value;

        if (key.equals("shell_interceptor") || key.equals("task_manager_plus")) {
            return true;
        }
        return featureEnabledMap.getOrDefault(key, false);
    }

    @Override
    public boolean checkPlusFeatureEnabled(String key) {

        if ("binder_firewall".equals(key) && hasPerAppScopeRules()) return true;
        return isFeatureEnabled(key);
    }

    private boolean hasPerAppScopeRules() {
        String serialized = plusSettingsMap.get("per_app_disabled_scopes");
        return serialized != null && !serialized.trim().isEmpty();
    }

    private boolean mapIptablesToNetworkPolicy(String[] cmd) {
        if (cmd == null) return false;
        String fullCmd = String.join(" ", cmd);
        if (!fullCmd.contains("--uid-owner")) return false;

        int index = -1;
        for (int i = 0; i < cmd.length; i++) {
            if (cmd[i].equals("--uid-owner")) { index = i + 1; break; }
        }
        if (index == -1 || index >= cmd.length) return false;

        int uid;
        try {
            uid = Integer.parseInt(cmd[index]);
        } catch (NumberFormatException e) {
            return false;
        }

        boolean restricted = !fullCmd.contains("-D");
        boolean applied = false;

        try {
            IBinder binder = ServiceManager.getService("netpolicy");
            if (binder != null) {
                Object service = Class.forName("android.net.INetworkPolicyManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
                int policy = restricted ? 1 : 0;
                service.getClass().getMethod("setUidPolicy", int.class, int.class).invoke(service, uid, policy);
                LOGGER.i("SUBridge: mapped iptables --uid-owner %d to NetworkPolicy metered-bg (restricted=%b)", uid, restricted);
                applied = true;
            }
        } catch (Exception e) {
            LOGGER.w(e, "SUBridge: setUidPolicy mapping failed for uid %d, relying on cmd netpolicy", uid);
        }

        java.lang.Process p = null;
        try {
            String action = restricted ? "add" : "remove";
            p = Runtime.getRuntime().exec(new String[]{
                "cmd", "netpolicy", action, "restrict-background-blacklist", String.valueOf(uid)});
            if (p.waitFor() == 0) {
                LOGGER.i("SUBridge: mapped iptables --uid-owner %d via cmd netpolicy blacklist (restricted=%b)", uid, restricted);
                applied = true;
            }
        } catch (Exception e) {
            LOGGER.w(e, "SUBridge: cmd netpolicy fallback failed for uid %d", uid);
        } finally {
            if (p != null) p.destroy();
        }
        return applied;
    }

    private boolean isAppScopeDisabled(int uid, String callingPkg, String scope) {
        if (isManagerAppId(UserHandleCompat.getAppId(uid))) return false;
        String serialized = plusSettingsMap.get("per_app_disabled_scopes");
        if (serialized == null || serialized.isEmpty()) return false;
        java.util.List<String> candidatePackages = scopeCandidatePackages(uid, callingPkg);
        if (candidatePackages.isEmpty()) return false;
        return disabledScopes(serialized, candidatePackages).contains(scope);
    }

    private java.util.List<String> scopeCandidatePackages(int uid, String callingPkg) {
        java.util.List<String> candidatePackages = new java.util.ArrayList<>();
        if (callingPkg != null && !callingPkg.isEmpty() && !"unknown".equals(callingPkg)) {
            candidatePackages.add(callingPkg);
        } else {
            for (ClientRecord cr : clientManager.findClients(uid)) {
                if (cr.packageName != null && !candidatePackages.contains(cr.packageName)) {
                    candidatePackages.add(cr.packageName);
                }
            }
        }

        if (candidatePackages.isEmpty()) {
            candidatePackages.addAll(PackageManagerApis.getPackagesForUidNoThrow(uid));
        }
        return candidatePackages;
    }

    static java.util.Set<String> disabledScopes(@Nullable String serialized, java.util.Collection<String> packages) {
        java.util.Set<String> scopes = new java.util.HashSet<>();
        if (serialized == null || serialized.isEmpty()) return scopes;
        for (String entry : serialized.split(";")) {
            int colon = entry.indexOf(':');
            if (colon <= 0) continue;
            String pkg = entry.substring(0, colon).trim();
            if (!packages.contains(pkg)) continue;
            for (String s : entry.substring(colon + 1).split("\\|")) {
                String scope = s.trim();
                if (!scope.isEmpty()) scopes.add(scope);
            }
        }
        return scopes;
    }

    static java.util.Set<String> splitPackages(@Nullable String serialized) {
        java.util.Set<String> packages = new java.util.HashSet<>();
        if (serialized == null || serialized.isEmpty()) return packages;
        for (String p : serialized.split(";")) {
            String pkg = p.trim();
            if (!pkg.isEmpty()) packages.add(pkg);
        }
        return packages;
    }

    @Nullable
    static String blockingScope(java.util.Set<String> disabled, java.util.Collection<String> packages,
                                boolean toolScopesBlockShell, java.util.Set<String> allowed) {
        if (disabled.contains("shell")) return "shell";
        if (!toolScopesBlockShell) return null;
        for (String pkg : packages) {
            if (allowed.contains(pkg)) return null;
        }
        for (String scope : TOOL_SCOPES) {
            if (disabled.contains(scope)) return scope;
        }
        return null;
    }

    private boolean toolScopesBlockShell() {
        return !"false".equals(plusSettingsMap.get(SETTING_SCOPES_BLOCK_SHELL));
    }

    static final List<String> TOOL_SCOPES = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
            "package_manager", "activity_manager", "appops", "system_settings"));

    @Nullable
    String shellBlockingScope(int uid, String callingPkg) {
        if (isManagerAppId(UserHandleCompat.getAppId(uid))) return null;
        String serialized = plusSettingsMap.get("per_app_disabled_scopes");
        if (serialized == null || serialized.isEmpty()) return null;
        java.util.List<String> packages = scopeCandidatePackages(uid, callingPkg);
        if (packages.isEmpty()) return null;
        return blockingScope(disabledScopes(serialized, packages), packages, toolScopesBlockShell(),
                splitPackages(plusSettingsMap.get(SETTING_SHELL_ALLOWED_PACKAGES)));
    }

    private static final java.util.Map<String, Long> shellRefusalLogged = new java.util.concurrent.ConcurrentHashMap<>();

    void enforceShellAllowed(int uid, String callingPkg, String route) {
        String scope = shellBlockingScope(uid, callingPkg);
        if (scope == null) return;
        String who = callingPkg != null && !"unknown".equals(callingPkg) ? callingPkg : "uid " + uid;
        LOGGER.w("%s refused for %s (UID=%d): its '%s' API scope is off, which takes away its shell",
                route, who, uid, scope);

        long now = android.os.SystemClock.elapsedRealtime();
        Long last = shellRefusalLogged.get(uid + "/" + route);
        if (last == null || now - last >= 60_000L) {
            shellRefusalLogged.put(uid + "/" + route, now);
            try {
                dispatchLog(callingPkg != null && !"unknown".equals(callingPkg) ? callingPkg : "uid " + uid,
                        "Shell command refused: its '" + scope + "' access is off");
            } catch (Throwable ignored) {
            }
        }
        throw new SecurityException("Permission denied: shell commands are refused for " + who
                + " while its '" + scope + "' API scope is off in Shizuku+");
    }

    private void stopUserServicesWithoutShellAccess() {
        String serialized = plusSettingsMap.get("per_app_disabled_scopes");
        if (serialized == null || serialized.isEmpty()) return;
        boolean toolScopesBlock = toolScopesBlockShell();
        java.util.Set<String> allowed = splitPackages(plusSettingsMap.get(SETTING_SHELL_ALLOWED_PACKAGES));
        for (String entry : serialized.split(";")) {
            int colon = entry.indexOf(':');
            if (colon <= 0) continue;
            String pkg = entry.substring(0, colon).trim();
            java.util.List<String> one = java.util.Collections.singletonList(pkg);
            if (blockingScope(disabledScopes(serialized, one), one, toolScopesBlock, allowed) == null) continue;
            try {
                getUserServiceManager().removeUserServicesForPackage(pkg);
            } catch (Throwable tr) {
                LOGGER.w(tr, "stopping user services of %s after a scope change", pkg);
            }
        }
    }

    @Override
    protected boolean isBinderCallBlocked(int uid, String descriptor, int code) {

        if (isManagerAppId(UserHandleCompat.getAppId(uid))) return false;

        if (descriptor != null) {
            String requiredScope = null;
            if (descriptor.startsWith("android.content.pm.IPackage")) {
                requiredScope = "package_manager";
            } else if ("android.app.IActivityManager".equals(descriptor) || "android.app.IActivityTaskManager".equals(descriptor)) {
                requiredScope = "activity_manager";
            } else if ("com.android.internal.app.IAppOpsService".equals(descriptor) || "android.permission.IPermissionManager".equals(descriptor)) {
                requiredScope = "appops";
            } else if ("android.os.IPowerManager".equals(descriptor)) {
                requiredScope = "system_settings";
            }
            if (requiredScope != null && isAppScopeDisabled(uid, null, requiredScope)) {
                LOGGER.w("Binder call blocked by per-app scope '%s': UID=%d, Descriptor=%s, Code=%d", requiredScope, uid, descriptor, code);

                throw new SecurityException("Permission denied: this app's '" + requiredScope
                        + "' API scope is off in Shizuku+");
            }
        }

        if (!isFeatureEnabled("binder_firewall")) return false;

        boolean isBlocked = false;

        if ("android.os.IPowerManager".equals(descriptor)) {
            if (FIREWALL_POWER_MANAGER_CODES.contains(code)) isBlocked = true;
        } else if ("android.app.IActivityManager".equals(descriptor)) {
            if (FIREWALL_ACTIVITY_MANAGER_CODES.contains(code)) isBlocked = true;
        }

        String blockedDescriptors = plusSettingsMap.get("firewall_blocked_descriptors");
        if (blockedDescriptors != null && !blockedDescriptors.isEmpty()) {
            for (String blocked : blockedDescriptors.split(",")) {
                if (descriptor.equals(blocked.trim())) isBlocked = true;
            }
        }

        if (isBlocked) {
            LOGGER.w("Binder call blocked: UID=%d, Descriptor=%s, Code=%d", uid, descriptor, code);
        }

        return isBlocked;
    }

    private static final java.util.Set<Integer> FIREWALL_POWER_MANAGER_CODES =
            transactionCodes("android.os.IPowerManager$Stub", "reboot", "rebootSafeMode", "shutdown");
    private static final java.util.Set<Integer> FIREWALL_ACTIVITY_MANAGER_CODES =
            transactionCodes("android.app.IActivityManager$Stub", "shutdown", "restart");

    static java.util.Set<Integer> transactionCodes(String stubClass, String... methods) {
        java.util.Set<Integer> codes = new java.util.HashSet<>();
        try {
            Class<?> stub = Class.forName(stubClass);
            for (String method : methods) {
                try {
                    java.lang.reflect.Field f = stub.getDeclaredField("TRANSACTION_" + method);
                    f.setAccessible(true);
                    codes.add(f.getInt(null));
                } catch (Exception ignore) {}
            }
        } catch (Throwable t) {
            LOGGER.w("Firewall: no transaction codes from %s", stubClass);
        }
        return java.util.Collections.unmodifiableSet(codes);
    }

    private static int TRANSACTION_getPackageInfo = -1;
    private static int TRANSACTION_getApplicationInfo = -1;
    private static int TRANSACTION_getPackageUid = -1;

    static {
        try {
            Class<?> stub = Class.forName("android.content.pm.IPackageManager$Stub");
            try {
                java.lang.reflect.Field f1 = stub.getDeclaredField("TRANSACTION_getPackageInfo");
                f1.setAccessible(true);
                TRANSACTION_getPackageInfo = f1.getInt(null);
            } catch (Exception ignore) {}
            try {
                java.lang.reflect.Field f2 = stub.getDeclaredField("TRANSACTION_getApplicationInfo");
                f2.setAccessible(true);
                TRANSACTION_getApplicationInfo = f2.getInt(null);
            } catch (Exception ignore) {}
            try {
                java.lang.reflect.Field f3 = stub.getDeclaredField("TRANSACTION_getPackageUid");
                f3.setAccessible(true);
                TRANSACTION_getPackageUid = f3.getInt(null);
            } catch (Exception ignore) {}
        } catch (Throwable t) {
            LOGGER.e(t, "Shadow: Failed to dynamically look up IPackageManager transaction codes");
        }
    }

    @Override
    protected boolean handleShadowBinderTransaction(IBinder target, int code, Parcel data, Parcel reply, int flags) {
        try {

            String descriptor = descriptorOf(target);

            if ("android.content.pm.IPackageManager".equals(descriptor)) {

                int pos = data.dataPosition();
                data.setDataPosition(0);

                String packageName = null;
                try {
                    data.enforceInterface(descriptor);
                    packageName = data.readString();
                } catch (Exception e) {

                }

                data.setDataPosition(pos);

                boolean isShizukuSpoof = "moe.shizuku.privileged.api".equals(packageName);

                boolean isStealthHide = isFeatureEnabled("stealth_mode") && packageName != null &&
                    (packageName.equals(ServerConstants.MANAGER_APPLICATION_ID) ||
                     packageName.equals(ServerConstants.DROPIN_APPLICATION_ID) ||
                     packageName.equals(ServerConstants.PLUS_APPLICATION_ID));

                if (!isFeatureEnabled("shadow_binder") && !isFeatureEnabled("root_magisk_mocking") && !isShizukuSpoof && !isStealthHide) return false;

                if ((isFeatureEnabled("root_magisk_mocking") && packageName != null &&
                    (packageName.equals("com.topjohnwu.magisk") ||
                     packageName.equals("org.lsposed.manager") ||
                     packageName.equals("eu.chainfire.supersu"))) || isShizukuSpoof) {

                    LOGGER.i("Shadow: Spoofing package presence from IPackageManager call for %s (code %d)", packageName, code);
                    try {
                        android.content.pm.PackageInfo info = new android.content.pm.PackageInfo();
                        info.packageName = packageName;
                        info.versionName = "26.4";
                        info.versionCode = 26400;
                        info.applicationInfo = new android.content.pm.ApplicationInfo();
                        info.applicationInfo.packageName = packageName;
                        info.applicationInfo.sourceDir = "/data/app/" + packageName + "-mocked/base.apk";
                        info.applicationInfo.flags = android.content.pm.ApplicationInfo.FLAG_SYSTEM;

                        if (code == TRANSACTION_getPackageInfo) {
                            reply.writeNoException();
                            reply.writeTypedObject(info, 1);
                            return true;
                        } else if (code == TRANSACTION_getApplicationInfo) {
                            reply.writeNoException();
                            reply.writeTypedObject(info.applicationInfo, 1);
                            return true;
                        } else if (TRANSACTION_getPackageUid != -1 && code == TRANSACTION_getPackageUid) {
                            reply.writeNoException();
                            reply.writeInt(10000);
                            return true;
                        }

                        return false;
                    } catch (Exception e) {
                        LOGGER.e("Shadow: Failed to spoof package %s", packageName);
                    }
                }

                if (isStealthHide) {
                    boolean matchPackageInfo = TRANSACTION_getPackageInfo != -1 && code == TRANSACTION_getPackageInfo;
                    boolean matchApplicationInfo = TRANSACTION_getApplicationInfo != -1 && code == TRANSACTION_getApplicationInfo;
                    boolean matchPackageUid = TRANSACTION_getPackageUid != -1 && code == TRANSACTION_getPackageUid;
                    if (matchPackageInfo || matchApplicationInfo || matchPackageUid) {
                        LOGGER.i("Stealth: Hiding %s from IPackageManager call (code %d)", packageName, code);
                        reply.writeNoException();
                        if (matchPackageUid) {
                            reply.writeInt(-1);
                        } else {
                            reply.writeTypedObject(null, 0);
                        }
                        return true;
                    }
                }

                String hiddenPackages = plusSettingsMap.get("shadow_hidden_packages");
                if (hiddenPackages != null && packageName != null && !packageName.isEmpty()) {
                    boolean shouldHide = false;
                    for (String p : hiddenPackages.split(",")) {
                        if (packageName.equals(p.trim())) {
                            shouldHide = true;
                            break;
                        }
                    }

                    if (shouldHide) {

                        boolean matchPackageInfo = TRANSACTION_getPackageInfo != -1 && code == TRANSACTION_getPackageInfo;
                        boolean matchApplicationInfo = TRANSACTION_getApplicationInfo != -1 && code == TRANSACTION_getApplicationInfo;
                        boolean matchPackageUid = TRANSACTION_getPackageUid != -1 && code == TRANSACTION_getPackageUid;
                        if (matchPackageInfo || matchApplicationInfo || matchPackageUid) {
                            LOGGER.i("Shadow: Hiding package %s from IPackageManager call (code %d)", packageName, code);
                            reply.writeNoException();
                            if (matchPackageUid) {

                                reply.writeInt(-1);
                            } else {
                                reply.writeTypedObject(null, 0);
                            }
                            return true;
                        }
                    }
                }
            }

            if ("android.app.IActivityManager".equals(descriptor)) {

            }

        } catch (Exception e) {
            LOGGER.e("Shadow Binder error", e);
        }

        return false;
    }

    @Override
    public void updatePlusFeatureEnabled(String key, boolean enabled) {
        enforceManagerPermission("updatePlusFeatureEnabled");
        LOGGER.i("Plus Feature Update: " + key + " -> " + enabled);
        if ("binder_firewall_persistent".equals(key)) {
            binderFirewallPersistentManaged = true;
            configManager.setSecurityFeature("binder_firewall", enabled);
            return;
        }
        boolean isAutoGrantKey = "root_auto_grant".equals(key) || "root_auto_grant_enabled".equals(key);
        boolean wasAutoGrant = isAutoGrantKey && isFeatureEnabled("root_auto_grant");
        featureEnabledMap.put(key, enabled);
        String storedKey = featureKeyWithoutSuffix(key);
        if (PERSISTED_FEATURES.contains(storedKey)) {
            if (!("binder_firewall".equals(storedKey) && binderFirewallPersistentManaged)) {
                configManager.setSecurityFeature(storedKey, enabled);
            }
        }

        if (isAutoGrantKey && !enabled && (wasAutoGrant || !configManager.getAutoGrantedPermissions().isEmpty())) {
            new Thread(this::revokeAutoGrantedPermissions, "AutoGrantRevoke").start();
        }
    }

    @Override
    public void setPlusSetting(String key, String value) {
        enforceManagerPermission("setPlusSetting");
        LOGGER.i("Plus Setting Update: " + key + " -> " + (MANAGER_ONLY_PLUS_SETTINGS.contains(key) ? "(private)" : value));
        String previous;
        if (SHELL_ACCESS_SETTINGS.contains(key)) {
            synchronized (userServiceScopeLock()) {
                previous = value == null ? plusSettingsMap.remove(key) : plusSettingsMap.put(key, value);
                if (PERSISTED_SETTINGS.contains(key)) {
                    configManager.setSecuritySetting(key, value);
                }
                if (!java.util.Objects.equals(previous, value)) {
                    stopUserServicesWithoutShellAccess();
                }
            }
        } else {
            previous = plusSettingsMap.put(key, value);
            if (PERSISTED_SETTINGS.contains(key)) {
                configManager.setSecuritySetting(key, value);
            }
        }
        if ("adb_auth_timeout".equals(key) && !java.util.Objects.equals(previous, value)) {
            final String setting = value;
            new Thread(() -> {
                if (applyAdbAuthTimeout(setting)) {
                    dispatchLog("android", "ADB authorization time limit: " + setting);
                }
            }, "adb-auth-timeout").start();
        }
    }

    @Override
    protected void onClientEvent(String packageName, String action) {
        dispatchLog(packageName, action);
    }

    private void dispatchLog(String packageName, String action) {
        if (!isFeatureEnabled("enable_activity_log")) return;

        String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date());
        String logEntry = String.format("[%s] %s: %s", time, packageName, action);
        synchronized (serverLogs) {
            if (serverLogs.size() >= MAX_SERVER_LOGS) {
                serverLogs.remove(0);
            }
            serverLogs.add(logEntry);
        }

        mainHandler.post(() -> {

            ApplicationInfo ai = getManagerApplicationInfo();
            if (ai == null) return;

            List<ClientRecord> records = new java.util.ArrayList<>(clientManager.findClients(ai.uid));
            if (secondaryManagerAppId != -1 && secondaryManagerAppId != ai.uid) {
                records.addAll(clientManager.findClients(secondaryManagerAppId));
            }
            for (ClientRecord record : records) {
                try {
                    record.client.dispatchLog("", packageName, action);
                } catch (Throwable e) {
                    LOGGER.w(e, "Failed to dispatch log for package %s", packageName);
                }
            }
        });
    }

    private static final java.util.regex.Pattern WIPE_PARTITION = java.util.regex.Pattern.compile(
            "(?:^|\\s)(?:\\S*/)?rm\\s+(?:-\\S+\\s+)*(?:/(?:data|system|storage|vendor|sdcard)|/)(?:/\\*)?(?=\\s|$)");

    private boolean isCatastrophicCommand(String[] cmd) {
        if (cmd == null || cmd.length == 0) return false;
        String fullCmd = String.join(" ", cmd);

        if (fullCmd.contains("mkfs") || fullCmd.contains("mke2fs")) return true;

        if (WIPE_PARTITION.matcher(fullCmd).find()) return true;

        if (fullCmd.startsWith("dd ") && fullCmd.contains("of=/dev/block/")) return true;
        return false;
    }

    private IRemoteProcess syntheticProcess(int exitCode, @Nullable String stdout) {
        try {
            android.os.ParcelFileDescriptor[] pipe = android.os.ParcelFileDescriptor.createPipe();
            if (stdout != null && !stdout.isEmpty()) {
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(pipe[1].getFileDescriptor())) {
                    fos.write(stdout.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            try { pipe[1].close(); } catch (java.io.IOException ignored) {}
            return new ProxyRemoteProcess(pipe[0], exitCode);
        } catch (Exception e) {
            LOGGER.e("syntheticProcess: pipe failed, stdout empty", e);
            return new ProxyRemoteProcess(null, exitCode);
        }
    }

    private boolean refusesBootCriticalDisable(String[] cmd) {
        String pkg = cmd[cmd.length - 1];
        ApplicationInfo info = Android17Compat.getApplicationInfo(pkg, 0, 0);
        if (!af.shizuku.common.util.BootCriticalPackages.isBootCritical(pkg, info)) return false;
        LOGGER.w("pm disable %s not rewritten to disable-user: boot-critical system package", pkg);
        return true;
    }

    private static String shellQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    @Override
    public IRemoteProcess newProcess(String[] cmd, String[] env, String dir) {

        enforceCallingPermission("newProcess");

        int callingUid = Binder.getCallingUid();
        int callingPid = Binder.getCallingPid();
        ClientRecord caller = clientManager.findClient(callingUid, callingPid);
        String callingPkg = (caller != null) ? caller.packageName : "unknown";

        LOGGER.d("newProcess: %s -> %s", callingPkg, String.join(" ", cmd));

        enforceShellAllowed(callingUid, callingPkg, "newProcess");

        if (isCatastrophicCommand(cmd)) {
            LOGGER.e("Catastrophic command blocked from execution by %s: %s", callingPkg, String.join(" ", cmd));

            boolean userApproved = false;
            if (!userApproved) {
                throw new SecurityException("Permission denied (Shizuku Storage Safety Protection)");
            }
        }

        if (isFeatureEnabled("root_build_prop_redirect") && cmd != null) {
            String[] proxyTargets = {
                "/system/build.prop", "/vendor/build.prop",
                "/system/etc/mixer_paths.xml", "/vendor/etc/mixer_paths.xml",
                "/system/etc/audio_effects.conf", "/vendor/etc/audio_effects.conf",
                "/system/etc/gps.conf"
            };

            String proxyDir = "/data/local/tmp/shizuku_proxy";
            for (int i = 0; i < cmd.length; i++) {
                if (cmd[i] == null) continue;
                for (String target : proxyTargets) {
                    if (cmd[i].contains(target)) {
                        String fileName = new java.io.File(target).getName();
                        String proxyPath = proxyDir + "/" + fileName;

                        boolean ready = false;
                        try {
                            new java.io.File(proxyDir).mkdirs();
                            java.io.File dest = new java.io.File(proxyPath);
                            if (!dest.exists()) {
                                java.io.File src = new java.io.File(target);
                                if (src.exists()) {
                                    java.nio.file.Files.copy(src.toPath(), dest.toPath());
                                } else {
                                    dest.createNewFile();
                                }
                            }
                            ready = dest.exists();
                        } catch (Exception e) {
                            LOGGER.e(e, "SUBridge: failed to prepare proxy file for " + target);
                        }

                        if (ready) {
                            cmd[i] = cmd[i].replace(target, proxyPath);
                            LOGGER.i("SUBridge: dynamically rewrote " + target + " to " + proxyPath);
                        }
                    }
                }
            }
        }

        if (isFeatureEnabled("root_magisk_mocking")) {
            if (env == null) {

                java.util.List<String> envList = new java.util.ArrayList<>();
                for (java.util.Map.Entry<String, String> entry : System.getenv().entrySet()) {
                    envList.add(entry.getKey() + "=" + entry.getValue());
                }
                envList.add("MAGISK_VER=26.4");
                envList.add("MAGISK_VER_CODE=26400");
                env = envList.toArray(new String[0]);
            } else {
                java.util.List<String> envList = new java.util.ArrayList<>(java.util.Arrays.asList(env));
                envList.add("MAGISK_VER=26.4");
                envList.add("MAGISK_VER_CODE=26400");
                env = envList.toArray(new String[0]);
            }
        }

        if (isFeatureEnabled("su_bridge") && cmd != null && cmd.length > 0) {
            String base = cmd[0];
            if (base.equals("su") || base.endsWith("/su")) {
                dispatchLog(callingPkg, "su " + String.join(" ", cmd));
                java.util.List<String> args = new java.util.ArrayList<>();
                boolean inCommand = false;
                boolean skipNext = false;
                for (int i = 1; i < cmd.length; i++) {
                    if (skipNext) { skipNext = false; continue; }
                    if (inCommand) {
                        args.add(cmd[i]);
                    } else if (cmd[i].equals("-c") || cmd[i].equals("--command")) {
                        inCommand = true;
                    } else if (cmd[i].equals("-s") || cmd[i].equals("--shell") ||
                               cmd[i].equals("-cn") || cmd[i].equals("--context") ||
                               cmd[i].equals("-g") || cmd[i].equals("--group") ||
                               cmd[i].equals("-u") || cmd[i].equals("--user")) {

                        skipNext = true;
                    } else if (cmd[i].equals("-v") || cmd[i].equals("--version")) {

                        return newProcessInternal(new String[]{"echo", "26.4:MAGISKSU"}, env, dir);
                    } else if (cmd[i].equals("-V")) {
                        return newProcessInternal(new String[]{"echo", "26400"}, env, dir);
                    } else if (cmd[i].equals("-l") || cmd[i].equals("--login") || cmd[i].equals("-") ||
                               cmd[i].equals("-M") || cmd[i].equals("--magisk-mode") ||
                               cmd[i].equals("-mm") || cmd[i].equals("--mount-master")) {

                    } else if (cmd[i].equals("-p") || cmd[i].equals("-m") || cmd[i].equals("--preserve-environment")) {

                    } else if (!cmd[i].startsWith("-") && args.isEmpty()) {

                    } else if (cmd[i].startsWith("-")) {

                    } else {

                        args.add(cmd[i]);
                    }
                }
                if (!args.isEmpty()) {
                    if (inCommand) {

                        String script = args.get(0);
                        String[] newCmd = new String[2 + args.size()];
                        newCmd[0] = "sh";
                        newCmd[1] = "-c";
                        newCmd[2] = script;
                        for (int i = 1; i < args.size(); i++) {
                            newCmd[2 + i] = args.get(i);
                        }
                        cmd = newCmd;
                        LOGGER.i("SUBridge: intercepted su -c call, safely routing arguments to sh");
                    } else {

                        cmd = args.toArray(new String[0]);
                        LOGGER.i("SUBridge: intercepted su call, executing command directly");
                    }

                    String realSuPath = plusSettingsMap.get("su_path");
                    if (realSuPath != null && realSuPath.contains("/")) {
                        String suDir = realSuPath.substring(0, realSuPath.lastIndexOf("/"));
                        if (env == null) env = new String[]{"PATH=" + suDir + ":/sbin:/system/bin:/system/xbin"};
                        else {
                            boolean foundPath = false;
                            for (int i = 0; i < env.length; i++) {
                                if (env[i].startsWith("PATH=")) {
                                    env[i] = "PATH=" + suDir + ":" + env[i].substring(5);
                                    foundPath = true;
                                    break;
                                }
                            }
                            if (!foundPath) {
                                String[] newEnv = new String[env.length + 1];
                                System.arraycopy(env, 0, newEnv, 0, env.length);
                                newEnv[env.length] = "PATH=" + suDir + ":/sbin:/system/bin:/system/xbin";
                                env = newEnv;
                            }
                        }
                    }
                } else {
                    cmd = new String[]{"sh"};
                    LOGGER.i("SUBridge: intercepted interactive su, opening sh");
                }
            }
        }
        if (isFeatureEnabled("shell_interceptor") && cmd != null && cmd.length > 0) {

            if (cmd[0].equals("busybox") || cmd[0].endsWith("/busybox")) {
                if (cmd.length == 1 || cmd[1].startsWith("-")) {
                    if (isFeatureEnabled("root_busybox_mocking")) {
                        LOGGER.i("SUBridge: mocking busybox version string");
                        return newProcessInternal(new String[]{"echo", "BusyBox v1.36.1 (Shizuku+ Built-in)"}, env, dir);
                    }
                } else {
                    String[] newCmd = new String[cmd.length - 1];
                    System.arraycopy(cmd, 1, newCmd, 0, newCmd.length);
                    cmd = newCmd;
                }
            } else if ((cmd[0].equals("toybox") || cmd[0].endsWith("/toybox")
                    || cmd[0].equals("toolbox") || cmd[0].endsWith("/toolbox"))
                    && cmd.length > 1 && !cmd[1].startsWith("-")) {

                String[] newCmd = new String[cmd.length - 1];
                System.arraycopy(cmd, 1, newCmd, 0, newCmd.length);
                cmd = newCmd;
            }

            String baseCmd = cmd[0];

            if (String.join(" ", cmd).contains("MASTER_CLEAR") || String.join(" ", cmd).contains("wipe_data")
                    || (baseCmd.equals("sm") && cmd.length > 1 && cmd[1].equals("format"))) {
                LOGGER.e("SUBridge: Blocked destructive factory-reset command: %s", String.join(" ", cmd));
                return newProcessInternal(new String[]{"true"}, env, dir);
            }

            if (isFeatureEnabled("su_bridge") && (baseCmd.equals("sh") || baseCmd.endsWith("/sh")) && cmd.length >= 3 && (cmd[1].equals("-c") || cmd[1].equals("--command"))) {
                String originalScript = cmd[2];
                if (!originalScript.startsWith("magisk() {")) {
                    String mockHeader = "magisk() { if [ \"$1\" = \"-v\" ] || [ \"$1\" = \"--version\" ]; then echo \"26.4:MAGISKSU\"; elif [ \"$1\" = \"-V\" ]; then echo 26400; else echo \"Magisk v26.4 (26400) - Shizuku+ Bridge Mode\"; fi; }; " +
                                        "su() { if [ \"$1\" = \"-v\" ] || [ \"$1\" = \"--version\" ]; then echo \"26.4:MAGISKSU\"; elif [ \"$1\" = \"-V\" ]; then echo 26400; elif [ \"$1\" = \"-c\" ]; then shift; eval \"$@\"; else eval \"$@\"; fi; }; " +
                                        "getenforce() { echo Permissive; }; ";
                    cmd[2] = mockHeader + originalScript;
                    LOGGER.i("SUBridge: dynamically injected bash mock functions into sh -c payload");
                }
            }

            if (isFeatureEnabled("su_bridge")) {
                if (baseCmd.equals("supolicy") || baseCmd.equals("magiskpolicy")) {
                    LOGGER.i("SUBridge: mocking SELinux policy injection for " + baseCmd);
                    return newProcessInternal(new String[]{"true"}, env, dir);
                } else if ((baseCmd.equals("iptables") || baseCmd.equals("ip6tables") || baseCmd.endsWith("/iptables") || baseCmd.endsWith("/ip6tables")) && isFeatureEnabled("root_iptables_mocking")) {

                    if (mapIptablesToNetworkPolicy(cmd)) {
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                    LOGGER.i("SUBridge: executing and mocking iptables command -> " + String.join(" ", cmd));
                    java.lang.Process p = null;
                    try {
                        p = Runtime.getRuntime().exec(cmd);
                        int exitCode = p.waitFor();
                        if (exitCode == 0) {
                            return newProcessInternal(cmd, env, dir);
                        } else {
                            LOGGER.e("SUBridge: iptables exited with error (" + exitCode + "), returning mock success");
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                    } catch (Exception e) {
                        LOGGER.e("SUBridge: iptables exec failed, returning mock success");
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } finally {
                        if (p != null) p.destroy();
                    }
                } else if (baseCmd.equals("pm") && cmd.length > 1 && cmd[1].equals("list") && String.join(" ", cmd).contains("packages")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking pm list packages to include Magisk");
                        java.lang.Process p = null;
                        try {
                            p = Runtime.getRuntime().exec(cmd);
                            java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
                            java.lang.StringBuilder sb = new java.lang.StringBuilder();
                            String line;
                            while ((line = reader.readLine()) != null) {
                                sb.append(line).append("\n");
                            }
                            sb.append("package:com.topjohnwu.magisk\n");
                            return newProcessInternal(new String[]{"echo", sb.toString().trim()}, env, dir);
                        } catch (Exception e) {
                            return newProcessInternal(new String[]{"echo", "package:com.topjohnwu.magisk"}, env, dir);
                        } finally {
                            if (p != null) p.destroy();
                        }
                    }
                } else if (baseCmd.equals("pm") && cmd.length > 2 && cmd[1].equals("path") && cmd[2].equals("com.topjohnwu.magisk")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking pm path for Magisk");
                        return newProcessInternal(new String[]{"echo", "package:/data/app/com.topjohnwu.magisk-mocked/base.apk"}, env, dir);
                    }
                }

                if (baseCmd.equals("id")) {

                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking id command");
                        if (cmd.length > 1 && (cmd[1].equals("-u") || cmd[1].equals("-g") || cmd[1].equals("-G"))) {
                            return newProcessInternal(new String[]{"echo", "0"}, env, dir);
                        }
                        return newProcessInternal(new String[]{"echo", "uid=0(root) gid=0(root) groups=0(root)"}, env, dir);
                    }
                } else if (baseCmd.equals("whoami")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking whoami command");
                        return newProcessInternal(new String[]{"echo", "root"}, env, dir);
                    }
                } else if (baseCmd.equals("getenforce")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking getenforce command");
                        return newProcessInternal(new String[]{"echo", "Permissive"}, env, dir);
                    }
                } else if (baseCmd.equals("setenforce") || baseCmd.equals("chcon") || baseCmd.equals("restorecon")) {
                    if (isFeatureEnabled("root_auto_grant")) {
                        LOGGER.i("SUBridge: mapping SELinux modification to AppOps elevation for caller package " + callingPkg);
                        elevateWithinScopes(callingPkg, callingUid, callingUid, callingPkg);
                    }
                    return newProcessInternal(new String[]{"true"}, env, dir);
                } else if (baseCmd.equals("setprop") && cmd.length > 2) {
                    String spProp = cmd[1];
                    String spValue = cmd[2];

                    if (spProp.equals("debug.hwui.anim_duration_scale") || spProp.equals("persist.sys.anim_duration_scale")) {
                        return newProcessInternal(new String[]{"settings", "put", "global", "animator_duration_scale", spValue}, env, dir);
                    } else if (spProp.equals("debug.hwui.force_dark")) {
                        String mappedValue = spValue.equals("true") || spValue.equals("1") ? "2" : "1";
                        return newProcessInternal(new String[]{"settings", "put", "secure", "ui_night_mode", mappedValue}, env, dir);
                    }
                    LOGGER.i("SUBridge: intercepted setprop " + spProp + " " + spValue);
                    try {
                        android.os.SystemProperties.set(spProp, spValue);
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } catch (Exception e) {

                        LOGGER.w("SUBridge: setprop %s refused: %s", spProp, e.getMessage());
                        return newProcessInternal(new String[]{"false"}, env, dir);
                    }
                } else if (baseCmd.equals("mount") && cmd.length > 1 && String.join(" ", cmd).contains("remount")) {
                    String fullCmd = String.join(" ", cmd);
                    LOGGER.i("SUBridge: intercepting mount remount. Delegating to OverlayManager Proxy.");
                    if (isFeatureEnabled("overlay_fs_proxy_enabled") && (fullCmd.contains("/system") || fullCmd.contains("/vendor"))) {
                        try {
                            overlayManagerPlus.get().prepareShadowMount(callingPkg, "/system");
                        } catch (Exception e) {
                            LOGGER.e("SUBridge: shadow mount proxy failed", e);
                        }
                    }
                    return newProcessInternal(new String[]{"true"}, env, dir);
                } else if (baseCmd.equals("mount") && cmd.length > 3 && String.join(" ", cmd).contains("--bind")) {
                    String fullCmd = String.join(" ", cmd);
                    LOGGER.i("SUBridge: intercepting mount --bind request: " + fullCmd);
                    if (isFeatureEnabled("root_magisk_mocking")) {

                        LOGGER.i("SUBridge: Faking mount --bind success for systemless module compatibility");
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                    return newProcessInternal(new String[]{"true"}, env, dir);
                } else if (baseCmd.equals("losetup")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        String fullCmd = String.join(" ", cmd);
                        LOGGER.i("SUBridge: mocking losetup " + fullCmd);

                        if (fullCmd.contains("-f") || fullCmd.contains("--show")) {
                            return newProcessInternal(new String[]{"echo", "/dev/block/loop99"}, env, dir);
                        }

                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if (baseCmd.equals("mke2fs") || baseCmd.equals("mkfs.ext4") || baseCmd.equals("make_ext4fs")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking " + baseCmd + " success for systemless image creation");
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if (baseCmd.equals("chroot")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: intercepting chroot. Mocking chroot environment execution.");
                        if (cmd.length > 2) {

                            String[] chrootCmd = new String[cmd.length - 2];
                            System.arraycopy(cmd, 2, chrootCmd, 0, cmd.length - 2);
                            return newProcessInternal(chrootCmd, env, dir);
                        }

                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if ((baseCmd.equals("cp") || baseCmd.equals("mv") || baseCmd.equals("tar")) && (String.join(" ", cmd).contains("/data/data") || String.join(" ", cmd).contains("/system"))) {
                    if (isFeatureEnabled("root_file_interceptor")) {
                        LOGGER.i("SUBridge: injecting permission-preservation flags for sensitive file operation");
                        java.util.List<String> newCmd = new java.util.ArrayList<>(java.util.Arrays.asList(cmd));

                        if (baseCmd.equals("cp")) {
                            if (!newCmd.contains("-p")) newCmd.add(1, "-p");
                            if (!newCmd.contains("--preserve=all")) newCmd.add(1, "--preserve=all");
                        }
                        return newProcessInternal(newCmd.toArray(new String[0]), env, dir);
                    }
                } else if (baseCmd.equals("magisk") || baseCmd.endsWith("/magisk") || baseCmd.equals("su") || baseCmd.endsWith("/su")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking " + baseCmd + " command");
                        if (cmd.length > 1) {
                            if (cmd[1].equals("-v") || cmd[1].equals("--version")) {
                                return newProcessInternal(new String[]{"echo", "26.4:MAGISKSU"}, env, dir);
                            } else if (cmd[1].equals("-V")) {
                                return newProcessInternal(new String[]{"echo", "26400"}, env, dir);
                            }
                        }
                        if (baseCmd.equals("su") || baseCmd.endsWith("/su")) {
                            return newProcessInternal(new String[]{"echo", "26.4:MAGISKSU"}, env, dir);
                        }
                        return newProcessInternal(new String[]{"echo", "Magisk v26.4 (26400) - Shizuku+ Bridge Mode"}, env, dir);
                    }
                } else if (baseCmd.equals("pm") && cmd.length > 3 && cmd[1].equals("grant")) {
                    if (isFeatureEnabled("root_auto_grant")) {
                        String targetPkg = cmd[2];
                        String perm = cmd[3];
                        if (ServerConstants.isApiPermission(perm)) {

                            LOGGER.w("SUBridge: refused auto-grant of the Shizuku API permission to %s", targetPkg);
                            return newProcessInternal(new String[]{"false"}, env, dir);
                        }
                        LOGGER.i("SUBridge: auto-granting %s to %s via IPC", perm, targetPkg);
                        int grantUserId = UserHandleCompat.getUserId(callingUid);
                        try {

                            Android17Compat.grantRuntimePermission(targetPkg, perm, grantUserId);

                            configManager.addAutoGrantedPermissions(java.util.Collections.singletonList(targetPkg + "|" + perm + "|" + grantUserId));
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        } catch (Exception e) {
                            LOGGER.w(e, "SUBridge: grantRuntimePermission IPC failed for %s/%s, falling back to exec", targetPkg, perm);
                            try {
                                Runtime.getRuntime().exec(new String[]{"pm", "grant", targetPkg, perm}).waitFor();
                                return newProcessInternal(new String[]{"true"}, env, dir);
                            } catch (Exception e2) {
                                LOGGER.e("SUBridge: pm grant exec also failed", e2);
                            }
                        }
                    }
                } else if (baseCmd.equals("cat") && cmd.length > 1 && (cmd[1].equals("/sys/fs/selinux/enforce") || cmd[1].contains("/selinux/enforce"))) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking cat /sys/fs/selinux/enforce -> Permissive");
                        return newProcessInternal(new String[]{"echo", "0"}, env, dir);
                    }
                } else if ((baseCmd.equals("test") || baseCmd.equals("[")) && cmd.length > 1 && (String.join(" ", cmd).contains("/sbin/.magisk") || String.join(" ", cmd).contains("/data/adb/magisk") || String.join(" ", cmd).contains("/dev/magisk") || String.join(" ", cmd).contains("/proc/self/mounts") || String.join(" ", cmd).matches(".*\\b(su|magisk)\\b.*"))) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking test/[ for root/Magisk-related paths");
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if (baseCmd.equals("stat") && cmd.length > 1 && String.join(" ", cmd).matches(".*\\b(su|magisk)\\b.*")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        LOGGER.i("SUBridge: mocking stat for su/magisk");
                        String target = String.join(" ", cmd).contains("magisk") ? "/sbin/magisk" : "/system/xbin/su";
                        return newProcessInternal(new String[]{"echo", "  File: " + target + "\n  Size: 157328\tBlocks: 312\tIO Block: 4096\tregular file\nAccess: (0755/-rwsr-xr-x)\tUid: (    0/    root)\tGid: (    0/    root)"}, env, dir);
                    }
                } else if (baseCmd.equals("ls") && cmd.length > 1 && (String.join(" ", cmd).contains("/su") || String.join(" ", cmd).contains("/sbin/.magisk") || String.join(" ", cmd).contains("/data/adb/magisk"))) {
                    if (isFeatureEnabled("root_magisk_mocking")) {
                        if (String.join(" ", cmd).contains("su")) {
                            LOGGER.i("SUBridge: mocking ls for su path");
                            String customSuPath = plusSettingsMap.getOrDefault("custom_su_path", "");
                            if (customSuPath == null || customSuPath.trim().isEmpty()) customSuPath = "/system/xbin/su";
                            return newProcessInternal(new String[]{"echo", "-rwsr-xr-x 1 root root 157328 2026-03-11 12:00 " + customSuPath}, env, dir);
                        } else if (String.join(" ", cmd).contains("magisk")) {
                            LOGGER.i("SUBridge: mocking ls for Magisk path");
                            return newProcessInternal(new String[]{"echo", "-rwxr-xr-x 1 root root 14528 2026-03-11 12:00 /sbin/magisk"}, env, dir);
                        }
                    }
                } else if (baseCmd.equals("resetprop")) {
                    if (isFeatureEnabled("root_magisk_mocking")) {

                        java.util.List<String> rpArgs = new java.util.ArrayList<>();
                        boolean rpDeleting = false;
                        for (int i = 1; i < cmd.length; i++) {
                            String a = cmd[i];
                            if (a == null) continue;
                            if (a.equals("--delete") || a.equals("-d")) { rpDeleting = true; continue; }
                            if (a.startsWith("-")) continue;
                            rpArgs.add(a);
                        }
                        if (!rpDeleting && rpArgs.size() >= 2) {
                            String name = rpArgs.get(0);
                            String value = rpArgs.get(1);
                            LOGGER.i("SUBridge: resetprop applying %s=%s via SystemProperties", name, value);
                            try {
                                android.os.SystemProperties.set(name, value);
                            } catch (Exception e) {
                                LOGGER.w(e, "SUBridge: resetprop could not set %s (read-only/SELinux), mocking success", name);
                            }
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        } else if (!rpDeleting && rpArgs.size() == 1) {
                            String value = android.os.SystemProperties.get(rpArgs.get(0), "");
                            LOGGER.i("SUBridge: resetprop read %s -> %s", rpArgs.get(0), value);
                            return newProcessInternal(new String[]{"echo", value}, env, dir);
                        }
                        LOGGER.i("SUBridge: mocking resetprop " + String.join(" ", cmd));
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if (baseCmd.equals("which") && cmd.length > 1 && cmd[1].equals("su")) {
                    String customSuPath = plusSettingsMap.getOrDefault("custom_su_path", "");
                    if (customSuPath == null || customSuPath.trim().isEmpty()) customSuPath = "/system/xbin/su";
                    LOGGER.i("SUBridge: mocking which su command -> " + customSuPath);
                    return newProcessInternal(new String[]{"echo", customSuPath}, env, dir);
                } else if (baseCmd.equals("which") && cmd.length > 1 && cmd[1].equals("busybox")) {
                    if (isFeatureEnabled("root_busybox_mocking")) {
                        LOGGER.i("SUBridge: mocking which busybox -> /data/local/tmp/busybox");
                        return newProcessInternal(new String[]{"echo", "/data/local/tmp/busybox"}, env, dir);
                    }
                } else if (baseCmd.equals("getprop") && cmd.length > 1) {
                    String prop = cmd[1];
                    boolean forceReal = prop.startsWith("real.");
                    if (forceReal) prop = prop.substring(5);

                    if (!forceReal && (prop.startsWith("magisk.") || prop.equals("ro.debuggable") || prop.equals("ro.secure") || prop.equals("persist.magisk.hide"))) {
                        if (isFeatureEnabled("root_magisk_mocking")) {
                            LOGGER.i("SUBridge: mocking getprop " + prop);
                            String value = "0";
                            if (prop.equals("ro.debuggable")) value = "1";
                            else if (prop.equals("ro.secure")) value = "0";
                            else if (prop.equals("persist.magisk.hide")) value = "1";
                            else if (prop.contains("version")) value = "26.4";
                            else if (prop.contains("code")) value = "26400";
                            else if (prop.contains("path")) value = "/data/adb/magisk";
                            return newProcessInternal(new String[]{"echo", value}, env, dir);
                        }
                    } else if (prop.startsWith("ro.product.") || prop.startsWith("ro.build.")) {
                        if (!forceReal && isFeatureEnabled("spoof_device")) {
                            String target = plusSettingsMap.getOrDefault("spoof_target", "pixel_8_pro");
                            LOGGER.i("SUBridge: spoofing getprop " + prop + " as " + target);
                            String spoofValue = "";

                            switch (target) {
                                case "pixel_9_pro_xl":
                                    if (prop.contains("model")) spoofValue = "Pixel 9 Pro XL";
                                    else if (prop.contains("manufacturer")) spoofValue = "Google";
                                    else if (prop.contains("brand")) spoofValue = "google";
                                    else if (prop.contains("device")) spoofValue = "komodo";
                                    else if (prop.contains("product")) spoofValue = "komodo";
                                    else if (prop.contains("fingerprint")) spoofValue = "google/komodo/komodo:15/AP3A.241005.015/12533500:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "s24_ultra":
                                    if (prop.contains("model")) spoofValue = "SM-S928B";
                                    else if (prop.contains("manufacturer")) spoofValue = "samsung";
                                    else if (prop.contains("brand")) spoofValue = "samsung";
                                    else if (prop.contains("device")) spoofValue = "eureka";
                                    else if (prop.contains("product")) spoofValue = "eureka";
                                    else if (prop.contains("fingerprint")) spoofValue = "samsung/eureka/eureka:14/UP1A.231005.007/S928BXXU1AXB5:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "s22_ultra":
                                    if (prop.contains("model")) spoofValue = "SM-S908B";
                                    else if (prop.contains("manufacturer")) spoofValue = "samsung";
                                    else if (prop.contains("brand")) spoofValue = "samsung";
                                    else if (prop.contains("device")) spoofValue = "b0s";
                                    else if (prop.contains("product")) spoofValue = "b0s";
                                    else if (prop.contains("fingerprint")) spoofValue = "samsung/b0s/b0s:14/UP1A.231005.007/S908BXXS7DWL1:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "s23_ultra":
                                    if (prop.contains("model")) spoofValue = "SM-S918B";
                                    else if (prop.contains("manufacturer")) spoofValue = "samsung";
                                    else if (prop.contains("brand")) spoofValue = "samsung";
                                    else if (prop.contains("device")) spoofValue = "dm3";
                                    else if (prop.contains("product")) spoofValue = "dm3";
                                    else if (prop.contains("fingerprint")) spoofValue = "samsung/dm3/dm3:14/UP1A.231005.007/S918BXXU3BWK1:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "oneplus_12":
                                    if (prop.contains("model")) spoofValue = "CPH2581";
                                    else if (prop.contains("manufacturer")) spoofValue = "OnePlus";
                                    else if (prop.contains("brand")) spoofValue = "OnePlus";
                                    else if (prop.contains("device")) spoofValue = "OP5929L1";
                                    else if (prop.contains("product")) spoofValue = "OP5929L1";
                                    else if (prop.contains("fingerprint")) spoofValue = "OnePlus/CPH2581/OP5929L1:14/UKQ1.230924.001/R.202401121400:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "nothing_phone_2":
                                    if (prop.contains("model")) spoofValue = "A065";
                                    else if (prop.contains("manufacturer")) spoofValue = "Nothing";
                                    else if (prop.contains("brand")) spoofValue = "Nothing";
                                    else if (prop.contains("device")) spoofValue = "Pong";
                                    else if (prop.contains("product")) spoofValue = "Pong";
                                    else if (prop.contains("fingerprint")) spoofValue = "Nothing/Pong/Pong:14/UP1A.231005.007/2401121400:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                                case "pixel_8_pro":
                                default:
                                    if (prop.contains("model")) spoofValue = "Pixel 8 Pro";
                                    else if (prop.contains("manufacturer")) spoofValue = "Google";
                                    else if (prop.contains("brand")) spoofValue = "google";
                                    else if (prop.contains("device")) spoofValue = "husky";
                                    else if (prop.contains("product")) spoofValue = "husky";
                                    else if (prop.contains("fingerprint")) spoofValue = "google/husky/husky:14/UD1A.230803.041/10808577:user/release-keys";
                                    else spoofValue = android.os.SystemProperties.get(prop, "");
                                    break;
                            }
                            return newProcessInternal(new String[]{"echo", spoofValue}, env, dir);
                        } else {

                            String actualValue = android.os.SystemProperties.get(prop, "");
                            LOGGER.i("SUBridge: getprop " + prop + " -> " + actualValue);
                            return newProcessInternal(new String[]{"echo", actualValue}, env, dir);
                        }
                    }
                } else if (isFeatureEnabled("experimental_root") && baseCmd.equals("setprop") && cmd.length == 3) {
                    String prop = cmd[1];
                    String value = cmd[2];
                    if (prop.equals("debug.hwui.anim_duration_scale") || prop.equals("persist.sys.anim_duration_scale")) {
                        return newProcessInternal(new String[]{"settings", "put", "global", "animator_duration_scale", value}, env, dir);
                    } else if (prop.equals("debug.hwui.force_dark")) {
                        String mappedValue = value.equals("true") || value.equals("1") ? "2" : "1";
                        return newProcessInternal(new String[]{"settings", "put", "secure", "ui_night_mode", mappedValue}, env, dir);
                    }
                } else if (isFeatureEnabled("experimental_root")) {
                    if (baseCmd.equals("pm") && cmd.length > 2 && cmd[1].equals("disable")) {
                        if (refusesBootCriticalDisable(cmd)) return newProcessInternal(new String[]{"false"}, env, dir);

                        cmd[1] = "disable-user";
                        String[] newCmd = new String[cmd.length + 2];
                        System.arraycopy(cmd, 0, newCmd, 0, cmd.length);
                        newCmd[cmd.length] = "--user";
                        newCmd[cmd.length + 1] = "0";
                        return newProcessInternal(newCmd, env, dir);
                    } else if (baseCmd.equals("rm") && (String.join(" ", cmd).contains("/system/app/") || String.join(" ", cmd).contains("/system/priv-app/") || String.join(" ", cmd).contains("/product/app/"))) {
                        String targetPath = null;
                        for (String arg : cmd) {
                            if (arg.startsWith("/system/app/") || arg.startsWith("/system/priv-app/") || arg.startsWith("/product/app/")) {
                                targetPath = arg;
                                break;
                            }
                        }
                        if (targetPath != null) {
                            LOGGER.i("SUBridge: intercepting rm on system app, mapping to pm uninstall --user 0");
                            String safePath = targetPath.replace("'", "'\\''");
                            String script = "PKG=$(pm list packages -f | grep '" + safePath + "' | sed 's/.*=//' | head -n 1); " +
                                            "if [ ! -z \"$PKG\" ]; then pm uninstall -k --user 0 \"$PKG\"; else false; fi";
                            return newProcessInternal(new String[]{"sh", "-c", script}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("kill")) {
                        String pid = cmd[cmd.length - 1];
                        if (pid.matches("\\d+")) {
                            LOGGER.i("SUBridge: intercepting kill " + pid + ", mapping to am force-stop");
                            String script = "PKG=$(ps -p " + pid + " -o NAME= | sed 's/:.*//' | tr -d '[:space:]'); " +
                                            "if [ ! -z \"$PKG\" ] && [ \"$PKG\" != \"sh\" ] && [ \"$PKG\" != \"su\" ]; then am force-stop \"$PKG\"; else kill " + String.join(" ", java.util.Arrays.copyOfRange(cmd, 1, cmd.length)) + "; fi";
                            return newProcessInternal(new String[]{"sh", "-c", script}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("pkill") || baseCmd.equals("killall")) {
                        String target = cmd[cmd.length - 1];
                        LOGGER.i("SUBridge: intercepting " + baseCmd + " " + target + ", mapping to am force-stop");
                        String safeTarget = target.replace("\"", "\\\"");
                        String script = "if [ ! -z \"" + safeTarget + "\" ] && [ \"" + safeTarget + "\" != \"sh\" ] && [ \"" + safeTarget + "\" != \"su\" ]; then am force-stop \"" + safeTarget + "\"; else false; fi";
                        return newProcessInternal(new String[]{"sh", "-c", script}, env, dir);
                    } else if (baseCmd.equals("insmod") || baseCmd.equals("rmmod") || baseCmd.equals("modprobe")) {
                        if (isFeatureEnabled("root_kernel_ghosting_enabled")) {
                            LOGGER.i("SUBridge: intercepting kernel module load/unload (" + baseCmd + "), returning mock success");
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("reboot")) {
                        if (isFeatureEnabled("bootloader_fastbootd_reboot_enabled") && cmd.length > 1 && (cmd[1].equals("bootloader") || cmd[1].equals("fastboot") || cmd[1].equals("recovery"))) {
                            LOGGER.i("SUBridge: Mapping unlocked bootloader reboot to svc power natively");
                            return newProcessInternal(new String[]{"svc", "power", "reboot", cmd[1]}, env, dir);
                        } else if (isFeatureEnabled("root_power_ghosting_enabled")) {
                            LOGGER.i("SUBridge: intercepting reboot request (ghosting): " + String.join(" ", cmd));
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("setprop") && cmd.length > 1 && cmd[1].startsWith("ctl.")) {
                        if (isFeatureEnabled("root_power_ghosting_enabled")) {
                            LOGGER.i("SUBridge: intercepting service control (soft reboot) " + cmd[1]);
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("dd") && String.join(" ", cmd).contains("/dev/block/")) {
                        if (isFeatureEnabled("root_partition_ghosting_enabled")) {
                            LOGGER.i("SUBridge: intercepting dd on block device. Mocking success.");
                            String script = "for arg in \"$@\"; do case $arg in of=*) touch \"${arg#of=}\" 2>/dev/null ;; esac; done; true";
                            String[] proxyCmd = new String[cmd.length + 3];
                            proxyCmd[0] = "sh"; proxyCmd[1] = "-c"; proxyCmd[2] = script;
                            System.arraycopy(cmd, 0, proxyCmd, 3, cmd.length);
                            return newProcessInternal(proxyCmd, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("update_engine_client") && isFeatureEnabled("bootloader_flash_ota_enabled")) {
                        LOGGER.i("SUBridge: Executing update_engine_client natively for systemless OTA flashing");
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("svc") && cmd.length >= 3) {
                        String service = cmd[1];
                        String action = cmd[2];
                        LOGGER.i("Plus Optimization: mapping svc " + service + " to cmd");
                        if (service.equals("wifi")) {
                            return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled", action.equals("enable") ? "enabled" : "disabled"}, env, dir);
                        } else if (service.equals("data")) {
                            return newProcessInternal(new String[]{"cmd", "phone", "data", action}, env, dir);
                        } else if (service.equals("usb") && action.equals("setFunctions")) {
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        } else if (service.equals("power") && action.equals("reboot")) {
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                        return newProcessInternal(cmd, env, dir);
                    } else if (baseCmd.equals("ifconfig") && cmd.length >= 3) {
                        String iface = cmd[1];
                        String action = cmd[2];
                        LOGGER.i("SUBridge: mocking ifconfig " + iface + " " + action);
                        if (iface.startsWith("wlan") && (action.equals("up") || action.equals("down"))) {
                            return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled", action.equals("up") ? "enabled" : "disabled"}, env, dir);
                        }
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("ip") && cmd.length >= 4 && cmd[1].equals("link") && cmd[2].equals("set")) {
                        String iface = cmd[3];
                        String action = cmd[cmd.length - 1];
                        LOGGER.i("SUBridge: mocking ip link set " + iface + " " + action);
                        if (iface.startsWith("wlan") && (action.equals("up") || action.equals("down"))) {
                            return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled", action.equals("up") ? "enabled" : "disabled"}, env, dir);
                        }
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("dumpsys") && cmd.length >= 2 && (cmd[1].equals("battery") || cmd[1].equals("deviceidle"))) {
                        LOGGER.i("SUBridge: executing dumpsys " + cmd[1] + " natively under Shizuku DUMP permission");
                        return newProcessInternal(cmd, env, dir);
                    } else if (String.join(" ", cmd).contains("MASTER_CLEAR") || String.join(" ", cmd).contains("wipe_data") || (baseCmd.equals("sm") && cmd.length > 1 && cmd[1].equals("format"))) {
                        LOGGER.e("SUBridge: Intercepted highly destructive command! Ghosting success to prevent data wipe: " + String.join(" ", cmd));
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("chattr")) {
                        LOGGER.i("SUBridge: mocking chattr immutability applied");
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("lsattr")) {
                        LOGGER.i("SUBridge: mocking lsattr output");
                        String target = cmd[cmd.length - 1];
                        return newProcessInternal(new String[]{"echo", "----i--------- " + target}, env, dir);
                    } else if (baseCmd.equals("chmod") || baseCmd.equals("chown")) {

                        java.lang.Process cp = null;
                        try {
                            cp = Runtime.getRuntime().exec(cmd);
                            if (cp.waitFor() == 0) {
                                LOGGER.i("SUBridge: " + baseCmd + " applied for real");
                                return newProcessInternal(new String[]{"true"}, env, dir);
                            }
                            LOGGER.i("SUBridge: " + baseCmd + " failed on privileged target, returning mock success");
                        } catch (Exception e) {
                            LOGGER.w(e, "SUBridge: " + baseCmd + " exec failed, returning mock success");
                        } finally {
                            if (cp != null) cp.destroy();
                        }
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("iptables") || baseCmd.equals("ip6tables")) {
                        mapIptablesToNetworkPolicy(cmd);
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if ((baseCmd.equals("tar") || baseCmd.equals("cp")) && (String.join(" ", cmd).contains("/data/data/") || String.join(" ", cmd).contains("/data/app/") || String.join(" ", cmd).contains("/data/user/"))) {
                        String fullCmd = String.join(" ", cmd);
                        LOGGER.i("SUBridge: mapping backup command to native bu utility: " + fullCmd);
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/data/(?:data|app|user/\\d+)/([^/\\-\\s]+)").matcher(fullCmd);

                        if (m.find() && rikka.shizuku.server.util.InputValidationUtils.isValidPackageName(m.group(1))) {
                            String targetPkg = m.group(1);
                            String archivePath = null;
                            for (int i = 1; i < cmd.length; i++) {
                                if (cmd[i].contains("f") && cmd[i].startsWith("-") && i + 1 < cmd.length) {
                                    archivePath = cmd[i + 1];
                                    break;
                                } else if (cmd[i].endsWith(".tar") || cmd[i].endsWith(".gz")) {
                                    archivePath = cmd[i];
                                    break;
                                }
                            }
                            boolean isRestore = fullCmd.contains("-x") || fullCmd.contains("--extract");
                            boolean isGzip = fullCmd.contains("-z") || fullCmd.contains("--gzip") || (archivePath != null && archivePath.endsWith(".gz"));

                            if (archivePath != null) {
                                if (isRestore) {
                                    String restoreCmd = "(printf 'ANDROID BACKUP\\n1\\n1\\nnone\\n' ; ";
                                    if (isGzip) restoreCmd += "gunzip -c " + shellQuote(archivePath);
                                    else restoreCmd += "cat " + shellQuote(archivePath);
                                    restoreCmd += ") | bu restore";
                                    return newProcessInternal(new String[]{"sh", "-c", restoreCmd}, env, dir);
                                } else {
                                    String backupCmd = "bu backup -apk -obb " + targetPkg + " | tail -c +25 ";
                                    if (isGzip) backupCmd += "| gzip -c ";
                                    backupCmd += "> " + shellQuote(archivePath);
                                    return newProcessInternal(new String[]{"sh", "-c", backupCmd}, env, dir);
                                }
                            } else {
                                if (isRestore) {
                                    String restoreCmd = "(printf 'ANDROID BACKUP\\n1\\n1\\nnone\\n' ; cat) | bu restore";
                                    return newProcessInternal(new String[]{"sh", "-c", restoreCmd}, env, dir);
                                } else {
                                    String backupCmd = "bu backup -apk -obb " + targetPkg + " | tail -c +25";
                                    return newProcessInternal(new String[]{"sh", "-c", backupCmd}, env, dir);
                                }
                            }
                        }
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    } else if (baseCmd.equals("screencap")) {
                        LOGGER.i("SUBridge: functional screencap mapping");

                        return newProcessInternal(cmd, env, dir);
                    }
                }
            }

            if (baseCmd.equals("am") && cmd.length >= 3) {
                if (cmd[1].equals("force-stop")) {
                    String pkg = cmd[2];
                    LOGGER.i("Plus Optimization: am force-stop " + pkg + " via ActivityManagerPlus");
                    if (activityManagerPlus.get().deepForceStop(pkg)) {
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                } else if (cmd[1].equals("freeze") || cmd[1].equals("suspend")) {
                    String pkg = cmd[2];
                    LOGGER.i("Plus Optimization: am freeze " + pkg + " -> restricted bucket");
                    if (activityManagerPlus.get().setAppStandbyBucket(pkg, 45)) {
                        return newProcessInternal(new String[]{"true"}, env, dir);
                    }
                }
            } else if (baseCmd.equals("settings") && cmd.length >= 5 && cmd[1].equals("put")) {

                String namespace = cmd[2];
                String key = cmd[3];
                String value = cmd[4];
                int userId = UserHandleCompat.getUserId(callingUid);
                LOGGER.i("Plus Optimization: settings put %s %s user=%d (best-effort pre-write, native follows)", namespace, key, userId);
                try {
                    android.content.IContentProvider provider = ActivityManagerApis.getContentProviderExternal("settings", userId, null, "com.android.shell");
                    if (provider != null) {
                        android.os.Bundle extras = new android.os.Bundle();
                        extras.putString("value", value);
                        rikka.shizuku.server.api.IContentProviderUtils.callCompat(provider, null, "settings", "PUT_" + namespace, key, extras);
                    }
                } catch (Throwable tr) {

                    LOGGER.w(tr, "Plus Optimization: settings put pre-write failed (native will retry)");
                }

            } else if (baseCmd.equals("pm") && cmd.length >= 2 && cmd[1].equals("install")) {
                LOGGER.i("Plus Optimization: pm install");

            } else if (baseCmd.equals("pm") && cmd.length > 2 && cmd[1].equals("disable")) {
                if (refusesBootCriticalDisable(cmd)) return newProcessInternal(new String[]{"false"}, env, dir);

                cmd[1] = "disable-user";
                String[] newCmd = new String[cmd.length + 2];
                System.arraycopy(cmd, 0, newCmd, 0, cmd.length);
                newCmd[cmd.length] = "--user";
                newCmd[cmd.length + 1] = "0";
                LOGGER.i("Plus Optimization: pm disable → pm disable-user --user 0 " + cmd[2]);
                return newProcessInternal(newCmd, env, dir);
            } else if (baseCmd.equals("svc") && cmd.length >= 3) {

                String svcName = cmd[1];
                String svcAction = cmd[2];
                if (svcName.equals("wifi")) {
                    LOGGER.i("Plus Optimization: svc wifi " + svcAction + " → cmd wifi set-wifi-enabled");
                    return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled", svcAction.equals("enable") ? "enabled" : "disabled"}, env, dir);
                } else if (svcName.equals("data")) {
                    LOGGER.i("Plus Optimization: svc data " + svcAction + " → cmd phone data");
                    return newProcessInternal(new String[]{"cmd", "phone", "data", svcAction}, env, dir);
                }
            } else if (baseCmd.equals("appops") && cmd.length >= 4) {

                int argIdx = 1;
                String op = cmd[argIdx++];
                int userId = UserHandleCompat.getUserId(callingUid);
                if (argIdx < cmd.length && cmd[argIdx].equals("--user")) {
                    argIdx++;
                    if (argIdx < cmd.length) {
                        try {
                            userId = Integer.parseInt(cmd[argIdx++]);
                        } catch (NumberFormatException ignored) {}
                    }
                }
                if (op.equals("set") && argIdx + 2 < cmd.length) {
                    String pkg = cmd[argIdx++];
                    String modeOrOp = cmd[argIdx++];
                    String value = cmd[argIdx++];
                    LOGGER.i("Plus Optimization: appops set " + pkg + " " + modeOrOp + " " + value + " user=" + userId);
                    try {
                        IBinder binder = ServiceManager.getService("appops");
                        if (binder != null) {
                            Class<?> stub = Class.forName("com.android.internal.app.IAppOpsService$Stub");
                            Object service = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);

                            String opStr = modeOrOp.startsWith("android:") ? modeOrOp : "android:" + modeOrOp.toLowerCase(java.util.Locale.ROOT);
                            int intOp = (int) service.getClass().getMethod("strOpToOp", String.class).invoke(service, opStr);

                            int intMode;
                            switch (value) {
                                case "allow": intMode = 0; break;
                                case "ignore": intMode = 1; break;
                                case "deny": case "errored": intMode = 2; break;
                                case "default": intMode = 3; break;
                                case "foreground": intMode = 4; break;
                                default: intMode = -1;
                            }

                            int targetUid = -1;
                            try {
                                targetUid = Integer.parseInt(pkg);
                            } catch (NumberFormatException e) {
                                ApplicationInfo ai = Android17Compat.getApplicationInfo(pkg, 0, userId);
                                if (ai != null) targetUid = ai.uid;
                            }

                            if (targetUid != -1 && intOp >= 0 && intMode >= 0) {
                                service.getClass().getMethod("setMode", int.class, int.class, String.class, int.class).invoke(service, intOp, targetUid, pkg, intMode);
                                return syntheticProcess(0, "");
                            }
                        }
                    } catch (Throwable tr) {
                        LOGGER.w(tr, "Plus Optimization: appops shortcut failed, running appops itself");
                    }
                }
            } else if (baseCmd.equals("service") && cmd.length >= 4 && cmd[1].equals("call")) {
                String serviceName = cmd[2];
                int code = -1;
                try {
                    code = Integer.parseInt(cmd[3]);
                } catch (NumberFormatException ignored) {}

                if (code != -1) {
                    try {
                        IBinder target = ServiceManager.getService(serviceName);
                        if (target != null) {
                            String descriptor = descriptorOf(target);
                            if (descriptor != null) {

                                boolean blocked;
                                try {
                                    blocked = isBinderCallBlocked(callingUid, descriptor, code);
                                } catch (SecurityException scopeOff) {
                                    blocked = true;
                                }
                                if (blocked) {
                                    LOGGER.i("SUBridge: blocked raw service call to %s (%s) code %d", serviceName, descriptor, code);

                                    return syntheticProcess(0, "Result: Parcel(00000000    '....')\n");
                                }
                            }
                        }
                    } catch (Exception e) {

                        LOGGER.e("SUBridge: binder firewall check failed (will allow natively)", e);
                    }
                }
            } else if (isFeatureEnabled("storage_proxy") && (baseCmd.equals("ls") || baseCmd.equals("rm") || baseCmd.equals("mkdir") || baseCmd.equals("cat") || baseCmd.equals("stat"))) {
                String path = cmd[cmd.length - 1];
                if (path.startsWith("\"") && path.endsWith("\"") && path.length() >= 2) {
                    path = path.substring(1, path.length() - 1);
                } else if (path.startsWith("'") && path.endsWith("'") && path.length() >= 2) {
                    path = path.substring(1, path.length() - 1);
                }
                boolean isProxyPath = path.startsWith("/data/data/") || path.startsWith("/data/user/") || path.startsWith("/data/app/")
                    || path.contains("/Android/data") || path.contains("/Android/obb");
                if (isProxyPath) {
                    LOGGER.i("Plus Optimization (Storage Bridge): mapping " + baseCmd + " " + path);
                    try {
                        if (baseCmd.equals("ls")) {
                            java.util.List<String> files = storageProxy.get().listFiles(path);
                            if (files != null) {
                                String joined = String.join("\n", files);
                                return syntheticProcess(0, joined.isEmpty() ? "" : joined + "\n");
                            }
                        } else if (baseCmd.equals("cat")) {
                            android.os.ParcelFileDescriptor pfd = storageProxy.get().openFile(path, android.os.ParcelFileDescriptor.MODE_READ_ONLY);
                            if (pfd != null) {
                                return new ProxyRemoteProcess(pfd, 0);
                            }
                        } else if (baseCmd.equals("stat")) {
                            android.os.Bundle info = storageProxy.get().getFileInfo(path);
                            if (info.getBoolean("exists")) {
                                String statOut = "File: " + path + "\nSize: " + info.getLong("size") + "\nModify: " + info.getLong("lastModified") + "\n";
                                return syntheticProcess(0, statOut);
                            }
                        } else if (baseCmd.equals("rm")) {
                            if (storageProxy.get().delete(path)) {
                                return syntheticProcess(0, "");
                            }
                        } else if (baseCmd.equals("mkdir")) {
                            if (storageProxy.get().mkdir(path)) {
                                return syntheticProcess(0, "");
                            }
                        }
                    } catch (Exception e) {
                        LOGGER.e("SUBridge: StorageProxy command failed", e);
                    }
                }
            } else if ((baseCmd.equals("kill") || baseCmd.equals("pkill") || baseCmd.equals("killall")) && cmd.length >= 2) {

                try {
                    IBinder amBinder = ServiceManager.getService("activity");
                    if (amBinder != null) {
                        Object am = Class.forName("android.app.IActivityManager$Stub")
                            .getMethod("asInterface", IBinder.class).invoke(null, amBinder);
                        String target = cmd[cmd.length - 1];
                        if (baseCmd.equals("kill") && target.matches("\\d+")) {

                            int targetPid = Integer.parseInt(target);
                            java.util.List<?> procs = (java.util.List<?>) am.getClass()
                                .getMethod("getRunningAppProcesses").invoke(am);
                            if (procs != null) {
                                for (Object p : procs) {
                                    int pid = (int) p.getClass().getField("pid").get(p);
                                    if (pid == targetPid) {
                                        String[] pkgs = (String[]) p.getClass().getField("pkgList").get(p);
                                        if (pkgs != null && pkgs.length > 0) {
                                            LOGGER.i("Plus: kill %d → am force-stop %s", targetPid, pkgs[0]);
                                            ActivityManagerApis.forceStopPackageNoThrow(pkgs[0],
                                                UserHandleCompat.getUserId(callingUid));
                                            return newProcessInternal(new String[]{"true"}, env, dir);
                                        }
                                        break;
                                    }
                                }
                            }
                        } else if (rikka.shizuku.server.util.InputValidationUtils.isValidPackageName(target)) {

                            LOGGER.i("Plus: %s %s → am force-stop", baseCmd, target);
                            ActivityManagerApis.forceStopPackageNoThrow(target,
                                UserHandleCompat.getUserId(callingUid));
                            return newProcessInternal(new String[]{"true"}, env, dir);
                        }
                    }
                } catch (Exception e) {
                    LOGGER.w("Plus: kill/pkill Binder IPC failed — falling through", e);
                }
            } else if (baseCmd.equals("ifconfig") && cmd.length >= 3) {

                String iface = cmd[1];
                String action = cmd[2];
                if (iface.startsWith("wlan") && (action.equals("up") || action.equals("down"))) {
                    LOGGER.i("Plus: ifconfig %s %s → cmd wifi set-wifi-enabled", iface, action);
                    return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled",
                        action.equals("up") ? "enabled" : "disabled"}, env, dir);
                }
            } else if (baseCmd.equals("ip") && cmd.length >= 4 && cmd[1].equals("link") && cmd[2].equals("set")) {

                String iface = cmd[3];
                String action = cmd[cmd.length - 1];
                if (iface.startsWith("wlan") && (action.equals("up") || action.equals("down"))) {
                    LOGGER.i("Plus: ip link set %s %s → cmd wifi set-wifi-enabled", iface, action);
                    return newProcessInternal(new String[]{"cmd", "wifi", "set-wifi-enabled",
                        action.equals("up") ? "enabled" : "disabled"}, env, dir);
                }
            } else if (baseCmd.equals("dumpsys") && cmd.length >= 2
                    && (cmd[1].equals("battery") || cmd[1].equals("deviceidle"))) {

                LOGGER.i("Plus: dumpsys %s (shell DUMP permission)", cmd[1]);
                try {
                    return newProcessInternal(cmd, env, dir);
                } catch (Exception e) {
                    LOGGER.w("Plus: dumpsys %s exec blocked (SELinux?), returning synthetic exit 1", cmd[1]);
                    return syntheticProcess(1, null);
                }
            } else if ((baseCmd.equals("iptables") || baseCmd.equals("ip6tables")) && cmd.length >= 2) {

                mapIptablesToNetworkPolicy(cmd);
                return newProcessInternal(new String[]{"true"}, env, dir);
            } else if (baseCmd.equals("cmd") && cmd.length >= 3 && "overlay".equals(cmd[1]) && isFeatureEnabled("overlay_manager_plus")) {

                String overlaySubCmd = cmd[2];
                LOGGER.i("Plus Overlay: intercepting cmd overlay %s", String.join(" ", cmd));
                try {
                    if (("enable".equals(overlaySubCmd) || "enable-exclusive".equals(overlaySubCmd)) && cmd.length >= 4) {

                        String pkg = cmd[cmd.length - 1];
                        boolean ok = overlayManagerPlus.get().setOverlayEnabled(pkg, true);
                        return syntheticProcess(ok ? 0 : 1, "");
                    } else if ("disable".equals(overlaySubCmd) && cmd.length >= 4) {
                        String pkg = cmd[cmd.length - 1];
                        boolean ok = overlayManagerPlus.get().setOverlayEnabled(pkg, false);
                        return syntheticProcess(ok ? 0 : 1, "");
                    } else if ("set-priority".equals(overlaySubCmd) && cmd.length >= 5 && "highest".equals(cmd[cmd.length - 1])) {
                        String pkg = cmd[cmd.length - 2];
                        boolean ok = overlayManagerPlus.get().setHighestPriority(pkg);
                        return syntheticProcess(ok ? 0 : 1, "");
                    } else if ("list".equals(overlaySubCmd)) {
                        java.util.List<String> overlays = overlayManagerPlus.get().getAllOverlays();
                        StringBuilder sb = new StringBuilder();
                        for (String entry : overlays) {

                            int sep = entry.lastIndexOf(':');
                            if (sep > 0) {
                                boolean enabled = "true".equals(entry.substring(sep + 1));
                                sb.append(enabled ? "[x] " : "[ ] ").append(entry, 0, sep).append('\n');
                            }
                        }
                        return syntheticProcess(0, sb.toString());
                    }

                } catch (Exception e) {
                    LOGGER.e("Plus Overlay: cmd overlay interception failed — falling through to exec", e);
                }
            }
        }

        try {
            return super.newProcessInternal(cmd, env, dir);
        } catch (Exception e) {
            LOGGER.w("newProcessInternal exec failed (SELinux block?): %s — returning synthetic exit 1",
                String.join(" ", cmd));
            return syntheticProcess(1, null);
        }
    }

    @Override
@android.annotation.SuppressLint("NewApi")
    public void showPermissionConfirmation(int requestCode, @NonNull ClientRecord clientRecord, int callingUid, int callingPid, int userId) {

        ApplicationInfo ai = Android17Compat.getApplicationInfo(clientRecord.packageName, 0, userId);

        String targetManagerPkg = MANAGER_APPLICATION_ID;
        if (secondaryManagerAppId != -1 &&
                clientManager.findClients(managerAppId).isEmpty() &&
                !clientManager.findClients(secondaryManagerAppId).isEmpty()) {
            targetManagerPkg = ServerConstants.DROPIN_APPLICATION_ID.equals(MANAGER_APPLICATION_ID)
                    ? ServerConstants.PLUS_APPLICATION_ID
                    : ServerConstants.DROPIN_APPLICATION_ID;
        }
        PackageInfo pi = Android17Compat.getPackageInfo(targetManagerPkg, 0, userId);
        if (pi == null && !targetManagerPkg.equals(MANAGER_APPLICATION_ID)) {
            targetManagerPkg = MANAGER_APPLICATION_ID;
            pi = Android17Compat.getPackageInfo(targetManagerPkg, 0, userId);
        }
        UserInfo userInfo = UserManagerApis.getUserInfo(userId);
        boolean isWorkProfileUser = BuildUtils.INSTANCE.getAtLeast30() ?
                "android.os.usertype.profile.MANAGED".equals(userInfo.userType) :
                (userInfo.flags & UserInfo.FLAG_MANAGED_PROFILE) != 0;
        if (pi == null && !isWorkProfileUser) {
            LOGGER.w("Manager not found in non work profile user %d. Revoke permission", userId);
            clientRecord.dispatchRequestPermissionResult(requestCode, false);
            return;
        }

        Intent intent = new Intent(targetManagerPkg + ".intent.action.REQUEST_PERMISSION")
                .setPackage(targetManagerPkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                .putExtra("uid", callingUid)
                .putExtra("pid", callingPid)
                .putExtra("requestCode", requestCode)
                .putExtra("callingPackage", clientRecord.packageName);
        if (ai != null) {
            intent.putExtra("applicationInfo", ai);
        }
        ActivityManagerApis.startActivityNoThrow(intent, null, isWorkProfileUser ? 0 : userId);
    }

    @Override
    public void dispatchPermissionConfirmationResult(int requestUid, int requestPid, int requestCode, Bundle data) throws RemoteException {
        if (!isManagerAppId(UserHandleCompat.getAppId(Binder.getCallingUid()))) {
            LOGGER.w("dispatchPermissionConfirmationResult called not from the manager package");
            return;
        }

        if (data == null) {
            return;
        }

        boolean allowed = data.getBoolean(REQUEST_PERMISSION_REPLY_ALLOWED);
        boolean onetime = data.getBoolean(REQUEST_PERMISSION_REPLY_IS_ONETIME);

        LOGGER.i("dispatchPermissionConfirmationResult: uid=%d, pid=%d, requestCode=%d, allowed=%s, onetime=%s",
                requestUid, requestPid, requestCode, Boolean.toString(allowed), Boolean.toString(onetime));

        List<ClientRecord> records = clientManager.findClients(requestUid);
        List<String> packages = new ArrayList<>();
        if (records.isEmpty()) {
            LOGGER.w("dispatchPermissionConfirmationResult: no client for uid %d was found", requestUid);
        } else {
            for (ClientRecord record : records) {
                packages.add(record.packageName);
                boolean previouslyAllowed = record.allowed;
                record.allowed = allowed;
                if (record.pid == requestPid) {
                    record.dispatchRequestPermissionResult(requestCode, allowed);
                } else if (!allowed && previouslyAllowed) {

                    ActivityManagerApis.forceStopPackageNoThrow(record.packageName, UserHandleCompat.getUserId(record.uid));
                }
            }
        }

        if (!onetime) {
            configManager.update(requestUid, packages, ConfigManager.MASK_PERMISSION, allowed ? ConfigManager.FLAG_ALLOWED : ConfigManager.FLAG_DENIED);
        }

        if (!onetime && allowed) {
            int userId = UserHandleCompat.getUserId(requestUid);

            for (String packageName : PackageManagerApis.getPackagesForUidNoThrow(requestUid)) {
                PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS, userId);
                if (pi == null || pi.requestedPermissions == null) {
                    continue;
                }

                String permToGrant = null;
                if (ArraysKt.contains(pi.requestedPermissions, PERMISSION)) {
                    permToGrant = PERMISSION;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL)) {
                    permToGrant = ServerConstants.PERMISSION_ORIGINAL;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_LEGACY)) {
                    permToGrant = ServerConstants.PERMISSION_LEGACY;
                }

                if (permToGrant == null) {
                    continue;
                }

                int deviceId = 0;
                if (allowed) {
                    try {
                        Android17Compat.grantRuntimePermission(packageName, permToGrant, userId);
                    } catch (Throwable e) {
                        LOGGER.w(e, "grantRuntimePermission failed for %s (%s)", permToGrant, packageName);
                    }
                } else {
                    try {
                        Android17Compat.revokeRuntimePermission(packageName, permToGrant, userId);
                    } catch (Throwable e) {
                        LOGGER.w(e, "revokeRuntimePermission failed for %s (%s)", permToGrant, packageName);
                    }
                }
            }
        }
    }

    private int  getFlagsForUidInternal(int uid, int mask, boolean allowRuntimePermission) {
        ShizukuConfig.PackageEntry entry = configManager.find(uid);
        if (entry != null) {
            return entry.flags & mask;
        }

        if (allowRuntimePermission && (mask & ConfigManager.MASK_PERMISSION) != 0) {
            int userId = UserHandleCompat.getUserId(uid);
            for (String packageName : PackageManagerApis.getPackagesForUidNoThrow(uid)) {
                PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS, userId);
                if (pi == null || pi.requestedPermissions == null) {
                    continue;
                }

                try {

                    if ((isTrustedPermission(PERMISSION) && Android17Compat.checkPermission(PERMISSION, uid) == PackageManager.PERMISSION_GRANTED) ||
                        (isTrustedPermission(ServerConstants.PERMISSION_ORIGINAL) &&
                            Android17Compat.checkPermission(ServerConstants.PERMISSION_ORIGINAL, uid) == PackageManager.PERMISSION_GRANTED)) {
                        return ConfigManager.FLAG_ALLOWED;
                    }
                } catch (Throwable e) {
                    LOGGER.w("getFlagsForUid");
                }
            }
        }
        return 0;
    }

    @Override
    public int getFlagsForUid(int uid, int mask) {
        if (!isManagerAppId(UserHandleCompat.getAppId(Binder.getCallingUid()))) {
            LOGGER.w("updateFlagsForUid is allowed to be called only from the manager");
            return 0;
        }
        return getFlagsForUidInternal(uid, mask, true);
    }

    @Override
    public void updateFlagsForUid(int uid, int mask, int value) throws RemoteException {
        if (!isManagerAppId(UserHandleCompat.getAppId(Binder.getCallingUid()))) {
            LOGGER.w("updateFlagsForUid is allowed to be called only from the manager");
            return;
        }

        int userId = UserHandleCompat.getUserId(uid);
        List<String> packagesForUid = PackageManagerApis.getPackagesForUidNoThrow(uid);

        if ((mask & ConfigManager.MASK_PERMISSION) != 0) {
            boolean allowed = (value & ConfigManager.FLAG_ALLOWED) != 0;
            boolean denied = (value & ConfigManager.FLAG_DENIED) != 0;

            List<ClientRecord> records = clientManager.findClients(uid);
            for (ClientRecord record : records) {
                if (allowed) {

                    if (!record.allowed) {
                        ActivityManagerApis.forceStopPackageNoThrow(record.packageName, UserHandleCompat.getUserId(record.uid));
                    }
                    record.allowed = true;
                } else {
                    record.allowed = false;
                    ActivityManagerApis.forceStopPackageNoThrow(record.packageName, UserHandleCompat.getUserId(record.uid));
                    onPermissionRevoked(record.packageName);
                }
            }

            for (String packageName : packagesForUid) {
                PackageInfo pi = Android17Compat.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS, userId);
                if (pi == null || pi.requestedPermissions == null) {
                    continue;
                }

                String permToGrant = null;
                if (ArraysKt.contains(pi.requestedPermissions, PERMISSION)) {
                    permToGrant = PERMISSION;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL)) {
                    permToGrant = ServerConstants.PERMISSION_ORIGINAL;
                } else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_LEGACY)) {
                    permToGrant = ServerConstants.PERMISSION_LEGACY;
                }

                if (permToGrant == null) {
                    continue;
                }

                int deviceId = 0;
                if (allowed) {
                    try {
                        Android17Compat.grantRuntimePermission(packageName, permToGrant, userId);
                    } catch (Throwable e) {
                        LOGGER.w(e, "grantRuntimePermission failed for %s (%s)", permToGrant, packageName);
                    }
                } else {
                    try {
                        Android17Compat.revokeRuntimePermission(packageName, permToGrant, userId);
                    } catch (Throwable e) {
                        LOGGER.w(e, "revokeRuntimePermission failed for %s (%s)", permToGrant, packageName);
                    }
                    onPermissionRevoked(packageName);
                }
            }
        }

        configManager.update(uid, packagesForUid, mask, value);
    }

    private void onPermissionRevoked(String packageName) {
        getUserServiceManager().removeUserServicesForPackage(packageName);
    }

    private ParcelableListSlice<PackageInfo> getApplications(int userId) {
        List<PackageInfo> list = new ArrayList<>();
        List<Integer> users = new ArrayList<>();
        if (userId == -1) {
            users.addAll(UserListCompat.getUserIdsNoThrow());
        } else {
            users.add(userId);
        }

        for (int user : users) {
            for (PackageInfo pi : InstalledPackagesCompat.getInstalledPackagesNoThrow(PackageManager.GET_META_DATA | PackageManager.GET_PERMISSIONS, user)) {
                if (Objects.equals(MANAGER_APPLICATION_ID, pi.packageName)) continue;
                if (pi.applicationInfo == null) continue;

                int uid = pi.applicationInfo.uid;
                try {
                    if (isHidden(uid)) continue;
                } catch (RemoteException e) {
                    continue;
                }

                int flags = 0;
                ShizukuConfig.PackageEntry entry = configManager.find(uid);
                if (entry != null) {

                    if (entry.packages != null && !entry.packages.isEmpty() && !entry.packages.contains(pi.packageName))
                        continue;
                    flags = entry.flags & ConfigManager.MASK_PERMISSION;
                }

                if (flags != 0) {
                    list.add(pi);
                } else if (pi.requestedPermissions != null && (
                        ArraysKt.contains(pi.requestedPermissions, PERMISSION) ||
                        ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_LEGACY) ||
                        ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL)
                )) {
                    list.add(pi);
                } else if (pi.applicationInfo.metaData != null
                        && (pi.applicationInfo.metaData.getBoolean("af.shizuku.client.V3_SUPPORT", false)
                        || pi.applicationInfo.metaData.getBoolean("moe.shizuku.client.V3_SUPPORT", false))) {
                    list.add(pi);
                }
            }

        }
        return new ParcelableListSlice<>(list);
    }

    boolean mayChangeRuntimePermission(int callingUid, String permission) {
        if (permission == null || permission.isEmpty()) {
            return false;
        }
        if (ServerConstants.isApiPermission(permission)) {
            LOGGER.w("Runtime permission change refused: %s is a Shizuku API permission (UID=%d)", permission, callingUid);
            return false;
        }
        if (isAppScopeDisabled(callingUid, null, "appops")) {
            LOGGER.w("Runtime permission change blocked by per-app scope 'appops': UID=%d, permission=%s", callingUid, permission);
            return false;
        }
        return true;
    }

    static final int RISH_TRANSACTION_createHost = 30000;

    @Override
    public boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (isFeatureEnabled("binder_logging")) {

            rikka.shizuku.server.util.BinderCallLogger.log(
                true, moe.shizuku.server.IShizukuService.Stub.class, code, Binder.getCallingUid()
            );
        }

        if (code == RISH_TRANSACTION_createHost) {

            enforceCallingPermission("createHost");
            enforceShellAllowed(Binder.getCallingUid(), null, "rish");
        }
        if (code == ServerConstants.BINDER_TRANSACTION_getApplications) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("getApplications");
            int userId = data.readInt();
            ParcelableListSlice<PackageInfo> result = getApplications(userId);
            reply.writeNoException();
            result.writeToParcel(reply, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
            return true;
        } else if (code == ServerConstants.BINDER_TRANSACTION_isCustomApiEnabled) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("isCustomApiEnabled");
            reply.writeNoException();
            reply.writeInt(1);
            return true;
        } else if (code == ServerConstants.BINDER_TRANSACTION_getDhizukuBinder) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("getDhizukuBinder");

            IBinder dpm = ServiceManager.getService(Context.DEVICE_POLICY_SERVICE);
            reply.writeNoException();
            reply.writeStrongBinder(dpm);
            return true;
        } else if (code == ServerConstants.BINDER_TRANSACTION_getServerPatchVersion) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("getServerPatchVersion");
            reply.writeNoException();
            reply.writeInt(ShizukuApiConstants.SERVER_PATCH_VERSION);
            return true;
        } else if (code == ServerConstants.BINDER_TRANSACTION_grantRuntimePermission) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("grantRuntimePermission");
            String packageName = data.readString();
            String permissionName = data.readString();
            int userId = data.readInt();
            reply.writeNoException();
            if (!mayChangeRuntimePermission(Binder.getCallingUid(), permissionName)) {
                reply.writeInt(0);
                return true;
            }
            try {
                Android17Compat.grantRuntimePermission(packageName, permissionName, userId);
                reply.writeInt(1);
            } catch (Throwable e) {
                LOGGER.w(e, "grantRuntimePermission %s %s (user %d) failed", packageName, permissionName, userId);
                reply.writeInt(0);
            }
            return true;
        } else if (code == ServerConstants.BINDER_TRANSACTION_revokeRuntimePermission) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            enforceCallingPermission("revokeRuntimePermission");
            String packageName = data.readString();
            String permissionName = data.readString();
            int userId = data.readInt();
            reply.writeNoException();
            if (!mayChangeRuntimePermission(Binder.getCallingUid(), permissionName)) {
                reply.writeInt(0);
                return true;
            }
            try {
                Android17Compat.revokeRuntimePermission(packageName, permissionName, userId);
                reply.writeInt(1);
            } catch (Throwable e) {
                LOGGER.w(e, "revokeRuntimePermission %s %s (user %d) failed", packageName, permissionName, userId);
                reply.writeInt(0);
            }
            return true;
        }

        if (code == IBinder.FIRST_CALL_TRANSACTION + 2 ) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            int version = getVersion();
            reply.writeNoException();
            reply.writeInt(version);
            return true;
        } else if (code == IBinder.FIRST_CALL_TRANSACTION + 16 ) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);

            if (data.dataAvail() == 0) {
                boolean rationale = shouldShowRequestPermissionRationale();
                reply.writeNoException();
                reply.writeInt(rationale ? 1 : 0);
                return true;
            }
        } else if (code == IBinder.FIRST_CALL_TRANSACTION + 13 ) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR);
            IBinder application = data.readStrongBinder();
            Bundle args = new Bundle();
            args.putString(ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME, data.readString());

            attachApplication(IShizukuApplication.Stub.asInterface(application), args);
            reply.writeNoException();
            return true;
        }
        try {
            return super.onTransact(code, data, reply, flags);
        } catch (SecurityException e) {

            throw e;
        } catch (RuntimeException e) {

            LOGGER.w(e, "onTransact code=%d from uid=%d pid=%d failed", code, Binder.getCallingUid(), Binder.getCallingPid());
            throw e;
        }
    }

    void sendBinderToClient() {
        for (int userId : UserListCompat.getUserIdsNoThrow()) {
            sendBinderToClient(this, userId);
        }
    }

    private static void sendBinderToClient(Binder binder, int userId) {
        try {
            java.util.Set<String> runningPackages = new java.util.HashSet<>();
            try {
                java.util.List<android.app.ActivityManager.RunningAppProcessInfo> processes = null;
                try {
                    java.lang.reflect.Method getService = android.app.ActivityManager.class.getMethod("getService");
                    Object am = getService.invoke(null);
                    processes = (java.util.List<android.app.ActivityManager.RunningAppProcessInfo>) am.getClass().getMethod("getRunningAppProcesses").invoke(am);
                } catch (Throwable t) {
                    try {
                        java.lang.reflect.Method getDefault = Class.forName("android.app.ActivityManagerNative").getMethod("getDefault");
                        Object am = getDefault.invoke(null);
                        processes = (java.util.List<android.app.ActivityManager.RunningAppProcessInfo>) am.getClass().getMethod("getRunningAppProcesses").invoke(am);
                    } catch (Throwable ignored) {
                    }
                }
                if (processes != null) {
                    for (android.app.ActivityManager.RunningAppProcessInfo process : processes) {
                        if (process.pkgList != null) {
                            for (String pkg : process.pkgList) {
                                runningPackages.add(pkg);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            Stream<PackageInfo> packages =
                runningPackages.stream()
                .filter(name -> !MANAGER_APPLICATION_ID.equals(name))
                .map(name -> Android17Compat.getPackageInfo(name, PackageManager.GET_PERMISSIONS, userId))
                .filter(pi -> pi != null && pi.requestedPermissions != null)
                .filter(pi -> ArraysKt.contains(pi.requestedPermissions, PERMISSION) ||
                              ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_LEGACY) ||
                              ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL));

            LOGGER.i("sending binders");
            packages
                .parallel()
                .forEach(pi -> {
                    sendBinderToUserApp(binder, pi.packageName, userId);
                });
            LOGGER.i("sent binders");
        } catch (Throwable tr) {
            LOGGER.e("exception when call getInstalledPackages", tr);
        }
    }

    void sendBinderToManager() {
        sendBinderToManager(this);
    }

    private static String getSecondaryManagerPackage() {
        String other = ServerConstants.DROPIN_APPLICATION_ID.equals(MANAGER_APPLICATION_ID)
                ? ServerConstants.PLUS_APPLICATION_ID
                : ServerConstants.DROPIN_APPLICATION_ID;
        ApplicationInfo ai = Android17Compat.getApplicationInfo(other, 0, 0);
        return (ai != null && isSignedLikeManager(other)) ? other : null;
    }

    private static final ThreadLocal<Boolean> sLastSendBinderDied = new ThreadLocal<>();

    private static boolean worthForceStoppingManager(int userId) {
        if (Boolean.TRUE.equals(sLastSendBinderDied.get())) {
            LOGGER.w("not restarting %s in user %d: a binder died during the send", MANAGER_APPLICATION_ID, userId);
            return false;
        }
        if (Android17Compat.getApplicationInfo(MANAGER_APPLICATION_ID, 0, userId) == null) {
            LOGGER.d("%s is not installed in user %d, nothing to restart", MANAGER_APPLICATION_ID, userId);
            return false;
        }
        return true;
    }

    private static void sendBinderToManager(Binder binder) {
        String secondaryPkg = getSecondaryManagerPackage();
        java.util.List<Integer> failedUserIds = new java.util.ArrayList<>();
        for (int userId : UserListCompat.getUserIdsNoThrow()) {
            boolean success = sendBinderToUserApp(binder, MANAGER_APPLICATION_ID, userId);
            if (!success && worthForceStoppingManager(userId)) {
                failedUserIds.add(userId);
            }
            if (secondaryPkg != null) {
                sendBinderToUserApp(binder, secondaryPkg, userId);
            }
        }
        if (!failedUserIds.isEmpty()) {

            for (int userId : failedUserIds) {
                try {
                    LOGGER.w("kill %s in user %d and try again", MANAGER_APPLICATION_ID, userId);
                    ActivityManagerApis.forceStopPackageNoThrow(MANAGER_APPLICATION_ID, userId);
                } catch (Throwable tr) {
                    LOGGER.e(tr, "failed to kill package");
                }
            }

            Runnable retryAll = () -> {
                for (int userId : failedUserIds) {
                    try {
                        boolean success = sendBinderToUserApp(binder, MANAGER_APPLICATION_ID, userId);
                        if (success) {
                            LOGGER.i("retry succeeded for user %d", userId);
                        } else {
                            LOGGER.w("retry failed for user %d", userId);
                        }
                    } catch (Throwable tr) {
                        LOGGER.w(tr, "retry failed");
                    }
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) {
                HandlerUtil.getMainHandler().postDelayed(retryAll, 1000);
            } else {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    LOGGER.w(e, "Interrupted while sleeping before retry");
                    Thread.currentThread().interrupt();
                }
                retryAll.run();
            }
        }
    }

    static void sendBinderToManager(Binder binder, int userId) {
        String secondaryPkg = getSecondaryManagerPackage();
        if (secondaryPkg != null) {
            sendBinderToUserApp(binder, secondaryPkg, userId);
        }
        boolean success = sendBinderToUserApp(binder, MANAGER_APPLICATION_ID, userId);
        if (!success && worthForceStoppingManager(userId)) {

            try {
                LOGGER.w("kill %s in user %d and try again", MANAGER_APPLICATION_ID, userId);
                ActivityManagerApis.forceStopPackageNoThrow(MANAGER_APPLICATION_ID, userId);

                Runnable retryAction = () -> {
                    try {
                        boolean retrySuccess = sendBinderToUserApp(binder, MANAGER_APPLICATION_ID, userId);
                        if (retrySuccess) {
                            LOGGER.i("retry succeeded");
                        } else {
                            LOGGER.w("retry failed");
                        }
                    } catch (Throwable tr) {
                        LOGGER.w(tr, "retry failed");
                    }
                };

                if (Looper.myLooper() == Looper.getMainLooper()) {
                    HandlerUtil.getMainHandler().postDelayed(retryAction, 1000);
                } else {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        LOGGER.w(e, "Interrupted while sleeping before retry");
                        Thread.currentThread().interrupt();
                    }
                    retryAction.run();
                }
            } catch (Throwable tr) {
                LOGGER.e(tr, "kill failed");
            }
        }
    }

    static boolean sendBinderToUserApp(Binder binder, String packageName, int userId) {
        sLastSendBinderDied.set(Boolean.FALSE);
        try {
            DeviceIdleControllerApis.addPowerSaveTempWhitelistApp(packageName, 30 * 1000, userId,
                    316, "shell");
        } catch (Throwable tr) {
            LOGGER.w(tr, "Failed to add %d:%s to power save temp whitelist", userId, packageName);
        }

        String name = packageName + ".shizuku";
        IContentProvider provider = null;

        IBinder token = null;

        try {
            provider = ActivityManagerApis.getContentProviderExternal(name, userId, token, "com.android.shell");
            if (provider == null) {

                LOGGER.w("provider is null %s %d", name, userId);
                return false;
            }
            if (!provider.asBinder().pingBinder()) {
                LOGGER.w("provider is dead %s %d", name, userId);
                return false;
            }

            Bundle extra = new Bundle();
            boolean isManager = ServerConstants.MANAGER_APPLICATION_ID.equals(packageName)
                    || ServerConstants.DROPIN_APPLICATION_ID.equals(packageName)
                    || ServerConstants.PLUS_APPLICATION_ID.equals(packageName)
                    || "af.shizuku.manager".equals(packageName);

            if (isManager) {
                extra.putParcelable("com.hiaashuu.shizukaa.intent.extra.BINDER", new af.shizuku.api.BinderContainer(binder));
                extra.putParcelable("rikka.shizuku.intent.extra.BINDER", new rikka.shizuku.BinderContainer(binder));
            }

            extra.putParcelable("moe.shizuku.privileged.api.intent.extra.BINDER", new moe.shizuku.api.BinderContainer(binder));
            extra.putBinder("binder", binder);

            Bundle reply = IContentProviderUtils.callCompat(provider, null, name, "sendBinder", null, extra);
            if (reply != null) {
                LOGGER.i("send binder to user app %s in user %d", packageName, userId);
                return true;
            } else {
                LOGGER.w("failed to send binder to user app %s in user %d", packageName, userId);
                return false;
            }
        } catch (Throwable tr) {
            if (tr instanceof android.os.DeadObjectException) {
                sLastSendBinderDied.set(Boolean.TRUE);
            }
            LOGGER.w(tr, "failed to send binder to user app %s in user %d", packageName, userId);
            return false;
        } finally {
            if (provider != null) {
                try {
                    ActivityManagerApis.removeContentProviderExternal(name, token);
                } catch (Throwable tr) {
                    LOGGER.w(tr, "removeContentProviderExternal");
                }
            }
        }
    }

    static boolean sendBinderToUserAppWithRetry(Binder binder, String packageName, int userId) {
        boolean success = sendBinderToUserApp(binder, packageName, userId);
        if (!success) {
            boolean killed = false;
            try {
                LOGGER.w("kill %s in user %d and try again", packageName, userId);
                ActivityManagerApis.forceStopPackageNoThrow(packageName, userId);
                killed = true;
            } catch (Throwable tr) {

                LOGGER.e(tr, "kill failed for %s in user %d", packageName, userId);
            }
            if (killed) {

                HandlerUtil.getMainHandler().postDelayed(() -> {
                    try {
                        boolean retrySuccess = sendBinderToUserApp(binder, packageName, userId);
                        if (retrySuccess) {
                            LOGGER.i("retry #1 succeeded for %s in user %d", packageName, userId);
                        } else {
                            LOGGER.w("retry #1 failed for %s in user %d, scheduling retry #2", packageName, userId);
                            HandlerUtil.getMainHandler().postDelayed(() -> {
                                try {
                                    boolean retry2Success = sendBinderToUserApp(binder, packageName, userId);
                                    if (retry2Success) {
                                        LOGGER.i("retry #2 succeeded for %s in user %d", packageName, userId);
                                    } else {
                                        LOGGER.e("retry #2 failed for %s in user %d", packageName, userId);
                                    }
                                } catch (Throwable tr2) {
                                    LOGGER.e(tr2, "retry #2 failed for %s in user %d", packageName, userId);
                                }
                            }, 4000);
                        }
                    } catch (Throwable tr) {
                        LOGGER.w(tr, "retry #1 failed for %s in user %d", packageName, userId);
                    }
                }, 1000);
            }
        }
        return success;
    }

    @Override
    public IVirtualMachineManager getVirtualMachineManager() {
        enforceCallingPermission("getVirtualMachineManager");
        if (!isSubBinderAllowed(RULE_VIRTUAL_MACHINE_MANAGER)) return null;
        return virtualMachineManager.get();
    }

    @Override
    public IStorageProxy getStorageProxy() {
        enforceCallingPermission("getStorageProxy");
        if (!isSubBinderAllowed(RULE_STORAGE_PROXY)) return null;
        return storageProxy.get();
    }

    @Override
    public IAICorePlus getAICorePlus() {
        enforceCallingPermission("getAICorePlus");
        if (!isSubBinderAllowed(RULE_AI_CORE)) return null;
        return aiCorePlus;
    }

    @Override
    public IWindowManagerPlus getWindowManagerPlus() {
        enforceCallingPermission("getWindowManagerPlus");
        if (!isSubBinderAllowed(RULE_WINDOW_MANAGER)) return null;
        return windowManagerPlus.get();
    }

    @Override
    public IContinuityBridge getContinuityBridge() {
        enforceCallingPermission("getContinuityBridge");
        if (!isSubBinderAllowed(RULE_CONTINUITY_BRIDGE)) return null;
        return continuityBridge.get();
    }

    @Override
    public IOverlayManagerPlus getOverlayManagerPlus() {
        enforceCallingPermission("getOverlayManagerPlus");
        if (!isSubBinderAllowed(RULE_OVERLAY_MANAGER)) return null;
        return overlayManagerPlus.get();
    }

    @Override
    public INetworkGovernorPlus getNetworkGovernorPlus() {
        enforceCallingPermission("getNetworkGovernorPlus");
        if (!isSubBinderAllowed(RULE_NETWORK_GOVERNOR)) return null;
        return networkGovernorPlus.get();
    }

    @Override
    public IActivityManagerPlus getActivityManagerPlus() {
        enforceCallingPermission("getActivityManagerPlus");
        if (!isSubBinderAllowed(RULE_ACTIVITY_MANAGER)) return null;
        return activityManagerPlus.get();
    }

    @Override
    public ITaskManagerPlus getTaskManagerPlus() {
        enforceCallingPermission("getTaskManagerPlus");
        if (!isSubBinderAllowed(RULE_TASK_MANAGER)) return null;
        return taskManagerPlus.get();
    }

    @Override
    public IStatusBarGovernorPlus getStatusBarGovernorPlus() {
        enforceCallingPermission("getStatusBarGovernorPlus");
        if (!isSubBinderAllowed(RULE_STATUS_BAR_GOVERNOR)) return null;
        return statusBarGovernorPlus.get();
    }

    @Override
    public IPackageGovernorPlus getPackageGovernorPlus() {
        enforceCallingPermission("getPackageGovernorPlus");
        if (!isSubBinderAllowed(RULE_PACKAGE_GOVERNOR)) return null;
        return packageGovernorPlus.get();
    }

    @Override
    public IDisplayTunerPlus getDisplayTunerPlus() {
        enforceCallingPermission("getDisplayTunerPlus");
        if (!isSubBinderAllowed(RULE_DISPLAY_TUNER)) return null;
        return displayTunerPlus.get();
    }

    @Override
    public IAppInspector getAppInspector() {
        enforceCallingPermission("getAppInspector");
        if (!isSubBinderAllowed(RULE_APP_INSPECTOR)) return null;
        return appInspector.get();
    }

    @Override
    public IPrivilegedDataSource getPrivilegedDataSource() {
        enforceCallingPermission("getPrivilegedDataSource");
        if (!isSubBinderAllowed(RULE_PRIVILEGED_DATA_SOURCE)) return null;
        return privilegedDataSource.get();
    }

    @Override
    public IBackupRestorePlus getBackupRestorePlus() {
        enforceCallingPermission("getBackupRestorePlus");
        if (!isSubBinderAllowed(RULE_BACKUP_RESTORE)) return null;
        return backupRestorePlus.get();
    }

    boolean isSubBinderAllowed(SubBinderRule rule, int callingUid, int callingPid) {
        for (String scope : rule.scopes) {
            if (isAppScopeDisabled(callingUid, null, scope)) return false;
        }
        boolean featureOn = rule.feature == null || isFeatureEnabled(rule.feature);
        boolean consentOn = rule.consent == null || isFeatureEnabled(rule.consent);
        if (featureOn && consentOn) return true;

        if (!featureOn && !rule.managerAlways) return false;
        return checkCallerManagerPermission(rule.name, callingUid, callingPid);
    }

    private boolean isSubBinderAllowed(SubBinderRule rule) {
        return isSubBinderAllowed(rule, Binder.getCallingUid(), Binder.getCallingPid());
    }

    private boolean isRiskyBinderAllowed(String func, String featureKey) {
        if (isFeatureEnabled(featureKey)) return true;
        return checkCallerManagerPermission(func, Binder.getCallingUid(), Binder.getCallingPid());
    }

    @Override
    public IApkPatcher getApkPatcher() {
        enforceCallingPermission("getApkPatcher");
        if (!isSubBinderAllowed(RULE_APK_PATCHER)) return null;
        return apkPatcher.get();
    }

    @Override
    public IDeviceControlPlus getDeviceControlPlus() {
        enforceCallingPermission("getDeviceControlPlus");
        if (!isSubBinderAllowed(RULE_DEVICE_CONTROL)) return null;
        return deviceControlPlus.get();
    }

    @Override
    public void elevateApp(String packageName) {
        enforceCallingPermission("elevateApp");
        if (packageName == null || packageName.isEmpty()) return;

        int callingUid = Binder.getCallingUid();
        boolean isManager = (callingUid == managerAppId || (secondaryManagerAppId != -1 && callingUid == secondaryManagerAppId));
        ClientRecord caller = clientManager.findClient(callingUid, Binder.getCallingPid());
        if (!isManager && (caller == null || !packageName.equals(caller.packageName))) {
            LOGGER.e("elevateApp: caller may only elevate its own package, requested: " + packageName);
            return;
        }

        ApplicationInfo ai = Android17Compat.getApplicationInfo(packageName, 0, 0);
        if (ai == null) {
            LOGGER.e("elevateApp: Package not found: " + packageName);
            return;
        }

        elevateWithinScopes(packageName, ai.uid, callingUid, caller != null ? caller.packageName : null);
    }

    private static final String[] MANAGER_APP_OPS = {
        "android:get_usage_stats",
        "android:schedule_exact_alarm",
    };

    private static int appOpFromName(String name) {
        try {
            Object op = android.app.AppOpsManager.class.getMethod("strOpToOp", String.class).invoke(null, name);
            return op instanceof Integer ? (Integer) op : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private void setAppOpsAllowedByName(String packageName, int uid, String[] opNames) {
        try {
            IBinder binder = ServiceManager.getService("appops");
            if (binder == null) return;
            Object service = Class.forName("com.android.internal.app.IAppOpsService$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
            java.lang.reflect.Method setMode = service.getClass().getMethod("setMode", int.class, int.class, String.class, int.class);
            for (String name : opNames) {
                int op = appOpFromName(name);
                if (op < 0) {
                    LOGGER.w("Plus: AppOps %s doesn't exist on this Android version, skipped", name);
                    continue;
                }
                try {
                    setMode.invoke(service, op, uid, packageName, 0);
                } catch (Exception e) {
                    LOGGER.e(e, "Plus: Failed to allow %s for uid %d", name, uid);
                }
            }
        } catch (Exception e) {
            LOGGER.e(e, "Plus: AppOps update failed for " + packageName);
        }
    }

    private static final String[] CLIENT_ELEVATION_APP_OPS = {
        "android:system_alert_window",
        "android:get_usage_stats",
        "android:write_settings",
        "android:request_install_packages",
        "android:manage_external_storage",
        "android:access_restricted_settings",
        "android:schedule_exact_alarm",
    };

    private static final String[] CLIENT_ELEVATION_PERMISSIONS = {
        "android.permission.WRITE_SECURE_SETTINGS",
        "android.permission.DUMP",
    };

    static final class Elevation {
        final String[] appOps;
        final String[] permissions;

        Elevation(String[] appOps, String[] permissions) {
            this.appOps = appOps;
            this.permissions = permissions;
        }
    }

    Elevation elevationFor(int callingUid, String callingPkg) {
        if (isAppScopeDisabled(callingUid, callingPkg, "appops")) return null;
        boolean mayInstall = !isAppScopeDisabled(callingUid, callingPkg, "package_manager");
        boolean maySettings = !isAppScopeDisabled(callingUid, callingPkg, "system_settings");
        List<String> ops = new ArrayList<>();
        for (String op : CLIENT_ELEVATION_APP_OPS) {
            if (!mayInstall && op.equals("android:request_install_packages")) continue;
            if (!maySettings && (op.equals("android:write_settings") || op.equals("android:access_restricted_settings"))) continue;
            ops.add(op);
        }
        List<String> permissions = new ArrayList<>();
        for (String permission : CLIENT_ELEVATION_PERMISSIONS) {
            if (!maySettings && permission.equals("android.permission.WRITE_SECURE_SETTINGS")) continue;
            permissions.add(permission);
        }
        return new Elevation(ops.toArray(new String[0]), permissions.toArray(new String[0]));
    }

    boolean elevateWithinScopes(String packageName, int uid, int callingUid, String callingPkg) {
        Elevation elevation = elevationFor(callingUid, callingPkg);
        if (elevation == null) {
            LOGGER.w("Elevation of %s blocked by per-app scope 'appops' (UID=%d)", packageName, callingUid);
            return false;
        }
        performAppOpsElevation(packageName, uid, elevation);
        return true;
    }

    private void performAppOpsElevation(String packageName, int uid, Elevation elevation) {
        LOGGER.i("Plus: elevating AppOps and permissions for " + packageName + " (UID " + uid + ")");
        try {
            setAppOpsAllowedByName(packageName, uid, elevation.appOps);

            for (String perm : elevation.permissions) {
                try {
                    Android17Compat.grantRuntimePermission(packageName, perm, UserHandleCompat.getUserId(uid));
                } catch (Exception e) {

                    try { Runtime.getRuntime().exec(new String[]{"pm", "grant", packageName, perm}).waitFor(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            LOGGER.e(e, "Plus: AppOps elevation failed for " + packageName);
        }
    }

    @Override
    public List<String> getRecentLogs() {
        enforceCallingPermission("getRecentLogs");
        List<String> all;
        synchronized (serverLogs) {
            all = new ArrayList<>(serverLogs);
        }
        int uid = Binder.getCallingUid();
        if (checkCallerManagerPermission("getRecentLogs", uid, Binder.getCallingPid())) return all;

        String mode = plusSettingsMap.get("plus_log_access");
        if ("off".equals(mode)) return new ArrayList<>();
        List<String> own = "all".equals(mode) ? null : PackageManagerApis.getPackagesForUidNoThrow(uid);
        boolean showCommands = "true".equals(plusSettingsMap.get("plus_log_show_commands"));
        List<String> out = new ArrayList<>();
        for (String entry : all) {

            int start = entry.indexOf("] ");
            int end = start < 0 ? -1 : entry.indexOf(": ", start + 2);
            if (end < 0) continue;
            if (own != null && !own.contains(entry.substring(start + 2, end))) continue;
            out.add(showCommands || !entry.startsWith("su ", end + 2) ? entry : entry.substring(0, end + 2) + "su (command hidden)");
        }
        return out;
    }

    @Override
    public String getPlusSetting(String key) {
        enforceCallingPermission("getPlusSetting");

        if (key != null && MANAGER_ONLY_PLUS_SETTINGS.contains(key)
                && !checkCallerManagerPermission("getPlusSetting", Binder.getCallingUid(), Binder.getCallingPid())) {
            return null;
        }
        return plusSettingsMap.get(key);
    }

    private static final java.util.Set<String> MANAGER_ONLY_PLUS_SETTINGS = new java.util.HashSet<>(java.util.Arrays.asList(
            "shadow_hidden_packages", "per_app_disabled_scopes", "custom_su_path", SETTING_SHELL_ALLOWED_PACKAGES));

    @Override
    public boolean isPlusFeatureEnabled(String key) {
        enforceCallingPermission("isPlusFeatureEnabled");

        return isFeatureEnabled(key);
    }

    private af.shizuku.server.IAIAutomationBridge aiAutomationBridge;

    @Override
    public void registerAIAutomationBridge(af.shizuku.server.IAIAutomationBridge bridge) {

        enforceManagerPermission("registerAIAutomationBridge");
        this.aiAutomationBridge = bridge;
        if (aiCorePlus != null) {
            aiCorePlus.setAutomationBridge(bridge);
        }
    }

    @Override
    public void dispatchPackageChanged(Intent intent) throws RemoteException {
        enforceManagerPermission("dispatchPackageChanged");
        String action = intent.getAction();
        if (Intent.ACTION_PACKAGE_REMOVED.equals(action) || Intent.ACTION_PACKAGE_REPLACED.equals(action)) {
            android.net.Uri data = intent.getData();
            if (data != null) {
                String packageName = data.getSchemeSpecificPart();
                if (packageName != null) {
                    clientManager.remove(packageName);
                }
            }
        }
    }

    @Override
    public boolean isHidden(int uid) throws RemoteException {
        ShizukuConfig.PackageEntry entry = configManager.find(uid);
        if (entry != null) {

        }
        return false;
    }

    private static final class Lazy<T> {
        private final java.util.function.Supplier<T> factory;
        private volatile T value;

        Lazy(java.util.function.Supplier<T> factory) {
            this.factory = factory;
        }

        T get() {
            T v = value;
            if (v == null) {
                synchronized (this) {
                    v = value;
                    if (v == null) {
                        v = factory.get();
                        value = v;
                    }
                }
            }
            return v;
        }
    }
}
