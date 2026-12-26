package rikka.shizuku;

import android.os.Bundle;
import android.hardware.HardwareBuffer;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.graphics.Bitmap;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import af.shizuku.server.IActivityManagerPlus;
import af.shizuku.server.IAICorePlus;
import af.shizuku.server.IContinuityBridge;
import af.shizuku.server.INetworkGovernorPlus;
import af.shizuku.server.IOverlayManagerPlus;
import af.shizuku.server.IStatusBarGovernorPlus;
import af.shizuku.server.IPackageGovernorPlus;
import af.shizuku.server.IDisplayTunerPlus;
import af.shizuku.server.IAppInspector;
import af.shizuku.server.IPrivilegedDataSource;
import af.shizuku.server.IBackupRestorePlus;
import af.shizuku.server.IApkPatcher;
import af.shizuku.server.IDeviceControlPlus;
import af.shizuku.server.ITaskManagerPlus;
import moe.shizuku.server.IShizukuService;
import af.shizuku.server.IStorageProxy;
import af.shizuku.server.IVirtualMachineManager;
import af.shizuku.server.IWindowManagerPlus;

public class ShizukuPlusAPI {
    private static final String TAG = "Shizuku+API";

    private static final long SHELL_TIMEOUT_SECONDS = 30;

    public static boolean isEnhancedApiSupported() {
        return Shizuku.isCustomApiEnabled();
    }

    @Nullable
    private static <T extends android.os.IInterface> T checked(@Nullable T service, @NonNull String descriptor) {
        if (service == null) return null;
        try {

            String actual = service.asBinder().getInterfaceDescriptor();
            if (actual == null || actual.isEmpty() || descriptor.equals(actual)) return service;
            Log.w(TAG, "Server returned " + actual + " for " + descriptor + "; is it an older Shizuku+?");
        } catch (RemoteException | RuntimeException e) {
            Log.w(TAG, "checked " + descriptor, e);
        }
        return null;
    }

    @Nullable
    private static IShizukuService getShizukuService() {
        try {
            IBinder binder = Shizuku.getBinder();
            if (binder == null || !binder.isBinderAlive()) return null;
            return IShizukuService.Stub.asInterface(binder);
        } catch (Exception e) {
            Log.w(TAG, "getShizukuService: failed to obtain binder", e);
            return null;
        }
    }

    @Nullable
    private static IShizukuService requirePlusService() {
        if (!isEnhancedApiSupported()) return null;
        return getShizukuService();
    }

    public static class CommandResult {
        public final int exitCode;
        @NonNull public final String output;
        @NonNull public final String error;

        public CommandResult(int exitCode, @NonNull String output, @NonNull String error) {
            this.exitCode = exitCode;
            this.output = output;
            this.error = error;
        }

        public boolean isSuccess() { return exitCode == 0; }
    }

    @NonNull
    public static CommandResult executeShell(@NonNull String command) {
        return executeShell(new String[]{"sh", "-c", command});
    }

    @Nullable
    public static ShizukuRemoteProcess executeShellDetached(@NonNull String command) {
        return executeShellDetached(new String[]{"sh", "-c", command}, null, null);
    }

    @Nullable
    public static ShizukuRemoteProcess executeShellDetached(@NonNull String[] cmd, @Nullable String[] env, @Nullable String dir) {
        String[] detachedEnv;
        if (env == null || env.length == 0) {
            detachedEnv = new String[]{"SHIZUKU_DETACHED=1"};
        } else {
            detachedEnv = java.util.Arrays.copyOf(env, env.length + 1);
            detachedEnv[env.length] = "SHIZUKU_DETACHED=1";
        }
        return Shizuku.newProcess(cmd, detachedEnv, dir);
    }

    @NonNull
    public static CommandResult executeShell(@NonNull String[] cmd) {
        try {

            ShizukuRemoteProcess process = Shizuku.newProcess(cmd, null, null);
            if (process == null) {
                return new CommandResult(-1, "", "Process creation returned null");
            }

            final StringBuilder output = new StringBuilder();
            final StringBuilder error  = new StringBuilder();

            Thread stderrThread = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        error.append(line).append('\n');
                    }
                } catch (Exception ignored) {}
            }, "shizuku-stderr");
            stderrThread.setDaemon(true);
            stderrThread.start();

            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }

            stderrThread.join(TimeUnit.SECONDS.toMillis(SHELL_TIMEOUT_SECONDS));
            int exitCode = process.waitFor();
            return new CommandResult(exitCode, output.toString().trim(), error.toString().trim());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CommandResult(-1, "", "Interrupted");
        } catch (Exception e) {
            return new CommandResult(-1, "", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    public static class Settings {

        public static boolean putSystem(@NonNull String key, @NonNull String value) {
            return executeShell(new String[]{"settings", "put", "system", key, value}).isSuccess();
        }

        public static boolean putSecure(@NonNull String key, @NonNull String value) {
            return executeShell(new String[]{"settings", "put", "secure", key, value}).isSuccess();
        }

        public static boolean putGlobal(@NonNull String key, @NonNull String value) {
            return executeShell(new String[]{"settings", "put", "global", key, value}).isSuccess();
        }

        @NonNull
        public static String getSystem(@NonNull String key) {
            return executeShell(new String[]{"settings", "get", "system", key}).output;
        }

        @NonNull
        public static String getSecure(@NonNull String key) {
            return executeShell(new String[]{"settings", "get", "secure", key}).output;
        }

        @NonNull
        public static String getGlobal(@NonNull String key) {
            return executeShell(new String[]{"settings", "get", "global", key}).output;
        }
    }

    public static class PackageManager {

        public static boolean installPackage(@NonNull String apkFilePath) {
            return executeShell(new String[]{"pm", "install", "-r", apkFilePath}).isSuccess();
        }

        public static boolean uninstallPackage(@NonNull String packageName) {
            return executeShell(new String[]{"pm", "uninstall", packageName}).isSuccess();
        }

        public static boolean clearPackageData(@NonNull String packageName) {
            return executeShell(new String[]{"pm", "clear", packageName}).isSuccess();
        }
    }

    public static class OverlayManager {

        @Nullable
        private static IOverlayManagerPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getOverlayManagerPlus(), "af.shizuku.server.IOverlayManagerPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getOverlayManagerPlus", e); return null; }
        }

        public static boolean enableOverlay(@NonNull String packageName) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.setOverlayEnabled(packageName, true); }
                catch (RemoteException e) { Log.w(TAG, "enableOverlay " + packageName, e); }
            }
            return executeShell(new String[]{"cmd", "overlay", "enable", "--user", "current", packageName}).isSuccess();
        }

        public static boolean disableOverlay(@NonNull String packageName) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.setOverlayEnabled(packageName, false); }
                catch (RemoteException e) { Log.w(TAG, "disableOverlay " + packageName, e); }
            }
            return executeShell(new String[]{"cmd", "overlay", "disable", "--user", "current", packageName}).isSuccess();
        }

        public static boolean setHighestPriority(@NonNull String packageName) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.setHighestPriority(packageName); }
                catch (RemoteException e) { Log.w(TAG, "setHighestPriority " + packageName, e); }
            }
            return false;
        }

        @NonNull
        public static List<String> getAllOverlays() {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.getAllOverlays(); }
                catch (RemoteException e) { Log.w(TAG, "getAllOverlays", e); }
            }
            return Collections.emptyList();
        }

        public static boolean injectResourceOverlay(
                @NonNull String targetPackage, @NonNull String resourceName,
                int type, @NonNull String value) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.injectResourceOverlay(targetPackage, resourceName, type, value); }
                catch (RemoteException e) { Log.w(TAG, "injectResourceOverlay " + targetPackage, e); }
            }
            return false;
        }

        public static boolean prepareShadowMount(@NonNull String callingPackage, @NonNull String partition) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.prepareShadowMount(callingPackage, partition); }
                catch (RemoteException e) { Log.w(TAG, "prepareShadowMount", e); }
            }
            return false;
        }

        public static boolean setActiveThemePackage(@Nullable String packageName) {
            IOverlayManagerPlus s = getService();
            if (s != null) {
                try { return s.setActiveThemePackage(packageName); }
                catch (RemoteException e) { Log.w(TAG, "setActiveThemePackage " + packageName, e); }
            }
            return false;
        }
    }

    public static class ActivityManager {

        @Nullable
        private static IActivityManagerPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getActivityManagerPlus(), "af.shizuku.server.IActivityManagerPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getActivityManagerPlus", e); return null; }
        }

        public static boolean deepForceStop(@NonNull String packageName) {
            IActivityManagerPlus s = getService();
            if (s != null) {
                try { return s.deepForceStop(packageName); }
                catch (RemoteException e) { Log.w(TAG, "deepForceStop " + packageName, e); }
            }
            return executeShell(new String[]{"am", "force-stop", packageName}).isSuccess();
        }

        public static boolean killAllBackgroundProcesses() {
            IActivityManagerPlus s = getService();
            if (s == null) return false;
            try { return s.killAllBackgroundProcesses(); }
            catch (RemoteException e) { Log.w(TAG, "killAllBackgroundProcesses", e); return false; }
        }

        public static boolean setAppStandbyBucket(@NonNull String packageName, int bucket) {
            IActivityManagerPlus s = getService();
            if (s == null) return false;
            try { return s.setAppStandbyBucket(packageName, bucket); }
            catch (RemoteException e) { Log.w(TAG, "setAppStandbyBucket " + packageName, e); return false; }
        }
    }

    public static class WindowManager {

        @Nullable
        private static IWindowManagerPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getWindowManagerPlus(), "af.shizuku.server.IWindowManagerPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getWindowManagerPlus", e); return null; }
        }

        public static void forceResizable(@NonNull String packageName, boolean enabled) {
            IWindowManagerPlus s = getService();
            if (s == null) return;
            try { s.forceResizable(packageName, enabled); }
            catch (RemoteException e) { Log.w(TAG, "forceResizable " + packageName, e); }
        }

        public static void setAlwaysOnTop(int taskId, boolean enabled) {
            IWindowManagerPlus s = getService();
            if (s == null) return;
            try { s.setAlwaysOnTop(taskId, enabled); }
            catch (RemoteException e) { Log.w(TAG, "setAlwaysOnTop task=" + taskId, e); }
        }
    }

    public static class NetworkGovernor {

        @Nullable
        private static INetworkGovernorPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getNetworkGovernorPlus(), "af.shizuku.server.INetworkGovernorPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getNetworkGovernorPlus", e); return null; }
        }

        public static boolean setPrivateDns(@Nullable String mode, @Nullable String hostname) {
            INetworkGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.setPrivateDns(mode, hostname); }
            catch (RemoteException e) { Log.w(TAG, "setPrivateDns", e); return false; }
        }

        public static boolean restrictAppNetwork(@NonNull String packageName, boolean restricted) {
            INetworkGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.restrictAppNetwork(packageName, restricted); }
            catch (RemoteException e) { Log.w(TAG, "restrictAppNetwork " + packageName, e); return false; }
        }

        public static boolean isAppNetworkRestricted(@NonNull String packageName) {
            INetworkGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.isAppNetworkRestricted(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isAppNetworkRestricted " + packageName, e); return false; }
        }
    }

    public static class StatusBarGovernor {

        @Nullable
        private static IStatusBarGovernorPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getStatusBarGovernorPlus(), "af.shizuku.server.IStatusBarGovernorPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getStatusBarGovernorPlus", e); return null; }
        }

        public static boolean disableExpansion() {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.disableExpansion(); }
            catch (RemoteException e) { Log.w(TAG, "disableExpansion", e); return false; }
        }

        public static boolean enableExpansion() {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.enableExpansion(); }
            catch (RemoteException e) { Log.w(TAG, "enableExpansion", e); return false; }
        }

        public static boolean clickTile(@NonNull String component) {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.clickTile(component); }
            catch (RemoteException e) { Log.w(TAG, "clickTile " + component, e); return false; }
        }

        @Nullable
        public static String getCurrentTiles() {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return null;
            try { return s.getCurrentTiles(); }
            catch (RemoteException e) { Log.w(TAG, "getCurrentTiles", e); return null; }
        }

        public static boolean setTiles(@NonNull String tileList) {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.setTiles(tileList); }
            catch (RemoteException e) { Log.w(TAG, "setTiles", e); return false; }
        }

        public static boolean collapse() {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.collapse(); }
            catch (RemoteException e) { Log.w(TAG, "collapse", e); return false; }
        }

        public static boolean expandSettings() {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.expandSettings(); }
            catch (RemoteException e) { Log.w(TAG, "expandSettings", e); return false; }
        }

        public static boolean addTile(@NonNull String tileSpec) {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.addTile(tileSpec); }
            catch (RemoteException e) { Log.w(TAG, "addTile " + tileSpec, e); return false; }
        }

        public static boolean removeTile(@NonNull String tileSpec) {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.removeTile(tileSpec); }
            catch (RemoteException e) { Log.w(TAG, "removeTile " + tileSpec, e); return false; }
        }

        public static boolean moveTileToPosition(@NonNull String tileSpec, int position) {
            IStatusBarGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.moveTileToPosition(tileSpec, position); }
            catch (RemoteException e) { Log.w(TAG, "moveTileToPosition " + tileSpec, e); return false; }
        }
    }

    public static class AICore {

        @Nullable
        private static IAICorePlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getAICorePlus(), "af.shizuku.server.IAICorePlus"); }
            catch (RemoteException e) { Log.w(TAG, "getAICorePlus", e); return null; }
        }

        public static int getPixelColor(int x, int y) {
            IAICorePlus s = getService();
            if (s == null) return 0;
            try { return s.getPixelColor(x, y); }
            catch (RemoteException e) { Log.w(TAG, "getPixelColor", e); return 0; }
        }

        @Nullable
        public static Bundle scheduleNPULoad(@NonNull Bundle taskData) {
            IAICorePlus s = getService();
            if (s == null) return null;
            try { return s.scheduleNPULoad(taskData); }
            catch (RemoteException e) { Log.w(TAG, "scheduleNPULoad", e); return null; }
        }

        @Nullable
        public static Bitmap captureLayer(int layerId) {
            IAICorePlus s = getService();
            if (s == null) return null;
            try { return s.captureLayer(layerId); }
            catch (RemoteException e) { Log.w(TAG, "captureLayer " + layerId, e); return null; }
        }

        @Nullable
        public static Bundle getSystemContext() {
            IAICorePlus s = getService();
            if (s == null) return null;
            try { return s.getSystemContext(); }
            catch (RemoteException e) { Log.w(TAG, "getSystemContext", e); return null; }
        }

        public static boolean simulateTouch(float x, float y) {
            IAICorePlus s = getService();
            if (s == null) return false;
            try { return s.simulateTouch(x, y); }
            catch (RemoteException e) { Log.w(TAG, "simulateTouch", e); return false; }
        }

        public static boolean simulateSwipe(float x1, float y1, float x2, float y2, int durationMs) {
            IAICorePlus s = getService();
            if (s == null) return false;
            try { return s.simulateSwipe(x1, y1, x2, y2, durationMs); }
            catch (RemoteException e) { Log.w(TAG, "simulateSwipe", e); return false; }
        }

        public static boolean simulateText(@NonNull String text) {
            IAICorePlus s = getService();
            if (s == null) return false;
            try { return s.simulateText(text); }
            catch (RemoteException e) { Log.w(TAG, "simulateText", e); return false; }
        }

        @Nullable
        public static String getWindowHierarchy() {
            IAICorePlus s = getService();
            if (s == null) return null;
            try { return s.getWindowHierarchy(); }
            catch (RemoteException e) { Log.w(TAG, "getWindowHierarchy", e); return null; }
        }
    }

    public static class Continuity {

        @Nullable
        private static IContinuityBridge getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getContinuityBridge(), "af.shizuku.server.IContinuityBridge"); }
            catch (RemoteException e) { Log.w(TAG, "getContinuityBridge", e); return null; }
        }

        @NonNull
        public static List<String> listEligibleDevices() {
            IContinuityBridge s = getService();
            if (s == null) return Collections.emptyList();
            try { return s.listEligibleDevices(); }
            catch (RemoteException e) { Log.w(TAG, "listEligibleDevices", e); return Collections.emptyList(); }
        }
    }

    public static class VirtualMachine {

        @Nullable
        private static IVirtualMachineManager getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getVirtualMachineManager(), "af.shizuku.server.IVirtualMachineManager"); }
            catch (RemoteException e) { Log.w(TAG, "getVirtualMachineManager", e); return null; }
        }

        @NonNull
        public static List<String> list() {
            IVirtualMachineManager s = getService();
            if (s == null) return Collections.emptyList();
            try { return s.list(); }
            catch (RemoteException e) { Log.w(TAG, "vm list", e); return Collections.emptyList(); }
        }

        public static boolean start(@NonNull String name) {
            IVirtualMachineManager s = getService();
            if (s == null) return false;
            try { return s.start(name); }
            catch (RemoteException e) { Log.w(TAG, "vm start " + name, e); return false; }
        }

        public static boolean stop(@NonNull String name) {
            IVirtualMachineManager s = getService();
            if (s == null) return false;
            try { return s.stop(name); }
            catch (RemoteException e) { Log.w(TAG, "vm stop " + name, e); return false; }
        }

        public static boolean create(@NonNull String name, @NonNull Bundle config) {
            IVirtualMachineManager s = getService();
            if (s == null) return false;
            try { return s.create(name, config); }
            catch (RemoteException e) { Log.w(TAG, "vm create " + name, e); return false; }
        }

        public static boolean delete(@NonNull String name) {
            IVirtualMachineManager s = getService();
            if (s == null) return false;
            try { return s.delete(name); }
            catch (RemoteException e) { Log.w(TAG, "vm delete " + name, e); return false; }
        }

        @Nullable
        public static String getStatus(@NonNull String name) {
            IVirtualMachineManager s = getService();
            if (s == null) return null;
            try { return s.getStatus(name); }
            catch (RemoteException e) { Log.w(TAG, "vm status " + name, e); return null; }
        }
    }

    public static class StorageProxy {

        @Nullable
        private static IStorageProxy getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getStorageProxy(), "af.shizuku.server.IStorageProxy"); }
            catch (RemoteException e) { Log.w(TAG, "getStorageProxy", e); return null; }
        }

        public static boolean exists(@NonNull String path) {
            IStorageProxy s = getService();
            if (s == null) return false;
            try { return s.exists(path); }
            catch (RemoteException e) { Log.w(TAG, "exists " + path, e); return false; }
        }

        public static boolean delete(@NonNull String path) {
            IStorageProxy s = getService();
            if (s == null) return false;
            try { return s.delete(path); }
            catch (RemoteException e) { Log.w(TAG, "delete " + path, e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor openFile(@NonNull String path, int mode) {
            IStorageProxy s = getService();
            if (s == null) return null;
            try { return s.openFile(path, mode); }
            catch (RemoteException e) { Log.w(TAG, "openFile " + path, e); return null; }
        }

        @Nullable
        public static List<String> listFiles(@NonNull String path) {
            IStorageProxy s = getService();
            if (s == null) return null;
            try { return s.listFiles(path); }
            catch (RemoteException e) { Log.w(TAG, "listFiles " + path, e); return null; }
        }

        @Nullable
        public static Bundle getFileInfo(@NonNull String path) {
            IStorageProxy s = getService();
            if (s == null) return null;
            try { return s.getFileInfo(path); }
            catch (RemoteException e) { Log.w(TAG, "getFileInfo " + path, e); return null; }
        }

        public static boolean copyFile(@NonNull String srcPath, @NonNull String destPath) {
            IStorageProxy s = getService();
            if (s == null) return false;
            try { return s.copyFile(srcPath, destPath); }
            catch (RemoteException e) { Log.w(TAG, "copyFile " + srcPath, e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor openContentUri(@NonNull String contentUri) {
            IStorageProxy s = getService();
            if (s == null) return null;
            try { return s.openContentUri(contentUri); }
            catch (RemoteException e) { Log.w(TAG, "openContentUri " + contentUri, e); return null; }
        }

        @Nullable
        public static ParcelFileDescriptor tarDirectory(@NonNull String dirPath, @Nullable String packageName) {
            IStorageProxy s = getService();
            if (s == null) return null;
            try { return s.tarDirectory(dirPath, packageName); }
            catch (RemoteException e) { Log.w(TAG, "tarDirectory " + dirPath, e); return null; }
        }

        public static boolean restoreTarDirectory(@NonNull String destDirPath, @Nullable String packageName, @NonNull ParcelFileDescriptor tarPfd) {
            IStorageProxy s = getService();
            if (s == null) return false;
            try { return s.restoreTarDirectory(destDirPath, packageName, tarPfd); }
            catch (RemoteException e) { Log.w(TAG, "restoreTarDirectory " + destDirPath, e); return false; }
        }
    }

    public static class Dhizuku {

        @Nullable
        public static IBinder getBinder() {
            return Shizuku.Dhizuku.getBinder();
        }

        public static boolean isAvailable() {
            return getBinder() != null;
        }
    }

    public static class PackageGovernor {

        @Nullable
        private static IPackageGovernorPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getPackageGovernorPlus(), "af.shizuku.server.IPackageGovernorPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getPackageGovernorPlus", e); return null; }
        }

        public static boolean grantPermission(@NonNull String packageName, @NonNull String permission) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.grantPermission(packageName, permission); }
            catch (RemoteException e) { Log.w(TAG, "grantPermission " + packageName + "/" + permission, e); return false; }
        }

        public static boolean revokePermission(@NonNull String packageName, @NonNull String permission) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.revokePermission(packageName, permission); }
            catch (RemoteException e) { Log.w(TAG, "revokePermission " + packageName + "/" + permission, e); return false; }
        }

        @NonNull
        public static List<String> getGrantedPermissions(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<String> result = s.getGrantedPermissions(packageName);
                return result != null ? result : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getGrantedPermissions " + packageName, e); return Collections.emptyList(); }
        }

        public static boolean uninstallForUser(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.uninstallForUser(packageName); }
            catch (RemoteException e) { Log.w(TAG, "uninstallForUser " + packageName, e); return false; }
        }

        public static boolean restoreSystemApp(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.restoreSystemApp(packageName); }
            catch (RemoteException e) { Log.w(TAG, "restoreSystemApp " + packageName, e); return false; }
        }

        public static boolean suspendApp(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.suspendApp(packageName); }
            catch (RemoteException e) { Log.w(TAG, "suspendApp " + packageName, e); return false; }
        }

        public static boolean unsuspendApp(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.unsuspendApp(packageName); }
            catch (RemoteException e) { Log.w(TAG, "unsuspendApp " + packageName, e); return false; }
        }

        public static boolean isAppSuspended(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.isAppSuspended(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isAppSuspended " + packageName, e); return false; }
        }

        public static boolean installApk(@NonNull String apkPath) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.installApk(apkPath); }
            catch (RemoteException e) { Log.w(TAG, "installApk " + apkPath, e); return false; }
        }

        public static boolean isAppDebuggable(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.isAppDebuggable(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isAppDebuggable " + packageName, e); return false; }
        }

        public static boolean isBackupAllowed(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return false;
            try { return s.isBackupAllowed(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isBackupAllowed " + packageName, e); return false; }
        }

        @Nullable
        public static String getAppDataDir(@NonNull String packageName) {
            IPackageGovernorPlus s = getService();
            if (s == null) return null;
            try { return s.getAppDataDir(packageName); }
            catch (RemoteException e) { Log.w(TAG, "getAppDataDir " + packageName, e); return null; }
        }
    }

    public static class DisplayTuner {

        @Nullable
        private static IDisplayTunerPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getDisplayTunerPlus(), "af.shizuku.server.IDisplayTunerPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getDisplayTunerPlus", e); return null; }
        }

        public static boolean setDisplaySize(int width, int height) {
            IDisplayTunerPlus s = getService();
            if (s == null) return false;
            try { return s.setDisplaySize(width, height); }
            catch (RemoteException e) { Log.w(TAG, "setDisplaySize", e); return false; }
        }

        public static boolean resetDisplaySize() {
            IDisplayTunerPlus s = getService();
            if (s == null) return false;
            try { return s.resetDisplaySize(); }
            catch (RemoteException e) { Log.w(TAG, "resetDisplaySize", e); return false; }
        }

        public static boolean setDisplayDensity(int dpi) {
            IDisplayTunerPlus s = getService();
            if (s == null) return false;
            try { return s.setDisplayDensity(dpi); }
            catch (RemoteException e) { Log.w(TAG, "setDisplayDensity", e); return false; }
        }

        public static boolean resetDisplayDensity() {
            IDisplayTunerPlus s = getService();
            if (s == null) return false;
            try { return s.resetDisplayDensity(); }
            catch (RemoteException e) { Log.w(TAG, "resetDisplayDensity", e); return false; }
        }

        @Nullable
        public static Bundle getDisplaySize() {
            IDisplayTunerPlus s = getService();
            if (s == null) return null;
            try { return s.getDisplaySize(); }
            catch (RemoteException e) { Log.w(TAG, "getDisplaySize", e); return null; }
        }

        public static int getDisplayDensity() {
            IDisplayTunerPlus s = getService();
            if (s == null) return -1;
            try { return s.getDisplayDensity(); }
            catch (RemoteException e) { Log.w(TAG, "getDisplayDensity", e); return -1; }
        }

        public static int getPhysicalDensity() {
            IDisplayTunerPlus s = getService();
            if (s == null) return -1;
            try { return s.getPhysicalDensity(); }
            catch (RemoteException e) { Log.w(TAG, "getPhysicalDensity", e); return -1; }
        }
    }

    public static class AppInspector {

        @Nullable
        private static IAppInspector getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getAppInspector(), "af.shizuku.server.IAppInspector"); }
            catch (RemoteException e) { Log.w(TAG, "getAppInspector", e); return null; }
        }

        @Nullable
        public static ParcelFileDescriptor backupViaSystemAgent(@NonNull String packageName) {
            IAppInspector s = getService();
            if (s == null) return null;
            try { return s.backupViaSystemAgent(packageName); }
            catch (RemoteException e) { Log.w(TAG, "backupViaSystemAgent " + packageName, e); return null; }
        }

        public static boolean dumpHeap(int pid, @NonNull String destPath) {
            IAppInspector s = getService();
            if (s == null) return false;
            try { return s.dumpHeap(pid, destPath); }
            catch (RemoteException e) { Log.w(TAG, "dumpHeap " + pid, e); return false; }
        }

        @NonNull
        public static String readLogcat(@Nullable String packageName, int maxLines) {
            IAppInspector s = getService();
            if (s == null) return "";
            try {
                String r = s.readLogcat(packageName, maxLines);
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "readLogcat", e); return ""; }
        }

        @NonNull
        public static List<String> getOpenFiles(int pid) {
            IAppInspector s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<String> r = s.getOpenFiles(pid);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getOpenFiles " + pid, e); return Collections.emptyList(); }
        }

        @NonNull
        public static List<String> getExportedProviders(@NonNull String packageName) {
            IAppInspector s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<String> r = s.getExportedProviders(packageName);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getExportedProviders " + packageName, e); return Collections.emptyList(); }
        }

        @NonNull
        public static Bundle callContentProvider(@NonNull String uri, @Nullable String method, @Nullable String arg) {
            IAppInspector s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.callContentProvider(uri, method, arg);
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "callContentProvider " + uri, e); return Bundle.EMPTY; }
        }

        @NonNull
        public static List<Bundle> queryContentProvider(@NonNull String uri, @Nullable String projection) {
            IAppInspector s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.queryContentProvider(uri, projection);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "queryContentProvider " + uri, e); return Collections.emptyList(); }
        }

        @NonNull
        public static String getDumpsys(@NonNull String serviceName) {
            IAppInspector s = getService();
            if (s == null) return "";
            try {
                String r = s.getDumpsys(serviceName);
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "getDumpsys " + serviceName, e); return ""; }
        }

        @NonNull
        public static String readProcFile(int pid, @NonNull String filename) {
            IAppInspector s = getService();
            if (s == null) return "";
            try {
                String r = s.readProcFile(pid, filename);
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "readProcFile " + pid + "/" + filename, e); return ""; }
        }

        @NonNull
        public static Bundle getRunningAppPids() {
            IAppInspector s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.getRunningAppPids();
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "getRunningAppPids", e); return Bundle.EMPTY; }
        }
    }

    public static class PrivilegedDataSource {

        @Nullable
        private static IPrivilegedDataSource getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getPrivilegedDataSource(), "af.shizuku.server.IPrivilegedDataSource"); }
            catch (RemoteException e) { Log.w(TAG, "getPrivilegedDataSource", e); return null; }
        }

        @Nullable
        public static ParcelFileDescriptor screenshotAsPfd() {
            IPrivilegedDataSource s = getService();
            if (s == null) return null;
            try { return s.screenshotAsPfd(); }
            catch (RemoteException e) { Log.w(TAG, "screenshotAsPfd", e); return null; }
        }

        public static boolean injectTap(int x, int y) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.injectTap(x, y); }
            catch (RemoteException e) { Log.w(TAG, "injectTap", e); return false; }
        }

        public static boolean injectText(@NonNull String text) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.injectText(text); }
            catch (RemoteException e) { Log.w(TAG, "injectText", e); return false; }
        }

        public static boolean injectSwipe(int startX, int startY, int endX, int endY, int durationMs) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.injectSwipe(startX, startY, endX, endY, durationMs); }
            catch (RemoteException e) { Log.w(TAG, "injectSwipe", e); return false; }
        }

        public static boolean injectKeyEvent(int keyCode) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.injectKeyEvent(keyCode); }
            catch (RemoteException e) { Log.w(TAG, "injectKeyEvent", e); return false; }
        }

        @NonNull
        public static List<Bundle> getSmsMessages(@Nullable String folder, int maxCount) {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getSmsMessages(folder, maxCount);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getSmsMessages", e); return Collections.emptyList(); }
        }

        public static boolean sendSms(@NonNull String recipient, @NonNull String body) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.sendSms(recipient, body); }
            catch (RemoteException e) { Log.w(TAG, "sendSms", e); return false; }
        }

        @NonNull
        public static List<Bundle> getContacts(int maxCount) {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getContacts(maxCount);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getContacts", e); return Collections.emptyList(); }
        }

        @NonNull
        public static List<Bundle> getCallLog(int maxCount) {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getCallLog(maxCount);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getCallLog", e); return Collections.emptyList(); }
        }

        @NonNull
        public static Bundle getPhoneInfo() {
            IPrivilegedDataSource s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.getPhoneInfo();
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "getPhoneInfo", e); return Bundle.EMPTY; }
        }

        @NonNull
        public static List<Bundle> getCalendarEvents(int maxCount) {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getCalendarEvents(maxCount);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getCalendarEvents", e); return Collections.emptyList(); }
        }

        @NonNull
        public static List<Bundle> getAccounts() {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getAccounts();
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getAccounts", e); return Collections.emptyList(); }
        }

        @NonNull
        public static Bundle getLastKnownLocation() {
            IPrivilegedDataSource s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.getLastKnownLocation();
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "getLastKnownLocation", e); return Bundle.EMPTY; }
        }

        public static boolean setAppOpsMode(@NonNull String packageName, @NonNull String op,
                @NonNull String mode) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.setAppOpsMode(packageName, op, mode); }
            catch (RemoteException e) { Log.w(TAG, "setAppOpsMode", e); return false; }
        }

        @NonNull
        public static String getAppOpsMode(@NonNull String packageName, @NonNull String op) {
            IPrivilegedDataSource s = getService();
            if (s == null) return "";
            try {
                String r = s.getAppOpsMode(packageName, op);
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "getAppOpsMode", e); return ""; }
        }

        public static boolean dismissKeyguard() {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.dismissKeyguard(); }
            catch (RemoteException e) { Log.w(TAG, "dismissKeyguard", e); return false; }
        }

        @NonNull
        public static List<Bundle> getSavedWifiNetworks() {
            IPrivilegedDataSource s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getSavedWifiNetworks();
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getSavedWifiNetworks", e); return Collections.emptyList(); }
        }

        @NonNull
        public static String getClipboard() {
            IPrivilegedDataSource s = getService();
            if (s == null) return "";
            try {
                String r = s.getClipboard();
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "getClipboard", e); return ""; }
        }

        public static boolean setClipboard(@NonNull String text) {
            IPrivilegedDataSource s = getService();
            if (s == null) return false;
            try { return s.setClipboard(text); }
            catch (RemoteException e) { Log.w(TAG, "setClipboard", e); return false; }
        }

        @NonNull
        public static String getNotifications() {
            IPrivilegedDataSource s = getService();
            if (s == null) return "";
            try {
                String r = s.getNotifications();
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "getNotifications", e); return ""; }
        }
    }

    public static class BackupRestorePlus {

        @Nullable
        private static IBackupRestorePlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getBackupRestorePlus(), "af.shizuku.server.IBackupRestorePlus"); }
            catch (RemoteException e) { Log.w(TAG, "getBackupRestorePlus", e); return null; }
        }

        @NonNull
        public static List<Bundle> listInstalledPackages(boolean includeSystem) {
            IBackupRestorePlus s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.listInstalledPackages(includeSystem);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "listInstalledPackages", e); return Collections.emptyList(); }
        }

        @NonNull
        public static List<String> getApkPaths(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<String> r = s.getApkPaths(packageName);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getApkPaths " + packageName, e); return Collections.emptyList(); }
        }

        @Nullable
        public static ParcelFileDescriptor streamApk(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return null;
            try { return s.streamApk(packageName); }
            catch (RemoteException e) { Log.w(TAG, "streamApk " + packageName, e); return null; }
        }

        @NonNull
        public static Bundle getAppDataSize(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.getAppDataSize(packageName);
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "getAppDataSize " + packageName, e); return Bundle.EMPTY; }
        }

        public static boolean forceStop(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.forceStop(packageName); }
            catch (RemoteException e) { Log.w(TAG, "forceStop " + packageName, e); return false; }
        }

        public static boolean clearAppData(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.clearAppData(packageName); }
            catch (RemoteException e) { Log.w(TAG, "clearAppData " + packageName, e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor backupAppData(@NonNull String packageName,
                boolean includeApk, boolean includeShared) {
            IBackupRestorePlus s = getService();
            if (s == null) return null;
            try { return s.backupAppData(packageName, includeApk, includeShared); }
            catch (RemoteException e) { Log.w(TAG, "backupAppData " + packageName, e); return null; }
        }

        public static boolean restoreAppData(@NonNull ParcelFileDescriptor backupStream) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.restoreAppData(backupStream); }
            catch (RemoteException e) { Log.w(TAG, "restoreAppData", e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor backupExternalData(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return null;
            try { return s.backupExternalData(packageName); }
            catch (RemoteException e) { Log.w(TAG, "backupExternalData " + packageName, e); return null; }
        }

        public static boolean restoreExternalData(@NonNull String packageName,
                @NonNull ParcelFileDescriptor tarStream) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.restoreExternalData(packageName, tarStream); }
            catch (RemoteException e) { Log.w(TAG, "restoreExternalData " + packageName, e); return false; }
        }

        public static int createInstallSession(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return -1;
            try { return s.createInstallSession(packageName); }
            catch (RemoteException e) { Log.w(TAG, "createInstallSession " + packageName, e); return -1; }
        }

        public static boolean writeApkToSession(int sessionId, @NonNull String splitName,
                @NonNull ParcelFileDescriptor apkData) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.writeApkToSession(sessionId, splitName, apkData); }
            catch (RemoteException e) { Log.w(TAG, "writeApkToSession", e); return false; }
        }

        public static boolean commitInstallSession(int sessionId) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.commitInstallSession(sessionId); }
            catch (RemoteException e) { Log.w(TAG, "commitInstallSession", e); return false; }
        }

        public static void abandonInstallSession(int sessionId) {
            IBackupRestorePlus s = getService();
            if (s == null) return;
            try { s.abandonInstallSession(sessionId); }
            catch (RemoteException e) { Log.w(TAG, "abandonInstallSession", e); }
        }

        @NonNull
        public static List<Bundle> getPermissionState(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.getPermissionState(packageName);
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "getPermissionState " + packageName, e); return Collections.emptyList(); }
        }

        public static int restorePermissions(@NonNull String packageName,
                @NonNull List<Bundle> permissions) {
            IBackupRestorePlus s = getService();
            if (s == null) return 0;
            try { return s.restorePermissions(packageName, permissions); }
            catch (RemoteException e) { Log.w(TAG, "restorePermissions " + packageName, e); return 0; }
        }

        public static boolean isBackupEnabled() {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.isBackupEnabled(); }
            catch (RemoteException e) { Log.w(TAG, "isBackupEnabled", e); return false; }
        }

        public static boolean requestBmgrBackup(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.requestBmgrBackup(packageName); }
            catch (RemoteException e) { Log.w(TAG, "requestBmgrBackup " + packageName, e); return false; }
        }

        @NonNull
        public static List<Bundle> listBmgrBackupSets() {
            IBackupRestorePlus s = getService();
            if (s == null) return Collections.emptyList();
            try {
                List<Bundle> r = s.listBmgrBackupSets();
                return r != null ? r : Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "listBmgrBackupSets", e); return Collections.emptyList(); }
        }

        @NonNull
        public static String getActiveBackupTransport() {
            IBackupRestorePlus s = getService();
            if (s == null) return "";
            try {
                String r = s.getActiveBackupTransport();
                return r != null ? r : "";
            }
            catch (RemoteException e) { Log.w(TAG, "getActiveBackupTransport", e); return ""; }
        }

        @NonNull
        public static Bundle dumpSettings(@NonNull String namespace) {
            IBackupRestorePlus s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.dumpSettings(namespace);
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "dumpSettings " + namespace, e); return Bundle.EMPTY; }
        }

        public static int restoreSettings(@NonNull String namespace, @NonNull Bundle settings) {
            IBackupRestorePlus s = getService();
            if (s == null) return 0;
            try { return s.restoreSettings(namespace, settings); }
            catch (RemoteException e) { Log.w(TAG, "restoreSettings " + namespace, e); return 0; }
        }

        @Nullable
        public static ParcelFileDescriptor backupObbData(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return null;
            try { return s.backupObbData(packageName); }
            catch (RemoteException e) { Log.w(TAG, "backupObbData " + packageName, e); return null; }
        }

        public static boolean restoreObbData(@NonNull String packageName, @NonNull ParcelFileDescriptor tarStream) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.restoreObbData(packageName, tarStream); }
            catch (RemoteException e) { Log.w(TAG, "restoreObbData " + packageName, e); return false; }
        }

        @NonNull
        public static Bundle getPackageMetadata(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle r = s.getPackageMetadata(packageName);
                return r != null ? r : Bundle.EMPTY;
            }
            catch (RemoteException e) { Log.w(TAG, "getPackageMetadata " + packageName, e); return Bundle.EMPTY; }
        }

        @NonNull
        public static List<Bundle> listApkSplits(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return java.util.Collections.emptyList();
            try {
                List<Bundle> r = s.listApkSplits(packageName);
                return r != null ? r : java.util.Collections.emptyList();
            }
            catch (RemoteException e) { Log.w(TAG, "listApkSplits " + packageName, e); return java.util.Collections.emptyList(); }
        }

        @Nullable
        public static ParcelFileDescriptor streamApkSplit(@NonNull String packageName, @NonNull String fileName) {
            IBackupRestorePlus s = getService();
            if (s == null) return null;
            try { return s.streamApkSplit(packageName, fileName); }
            catch (RemoteException e) { Log.w(TAG, "streamApkSplit " + packageName + "/" + fileName, e); return null; }
        }

        public static boolean freezeApp(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.freezeApp(packageName); }
            catch (RemoteException e) { Log.w(TAG, "freezeApp " + packageName, e); return false; }
        }

        public static boolean unfreezeApp(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.unfreezeApp(packageName); }
            catch (RemoteException e) { Log.w(TAG, "unfreezeApp " + packageName, e); return false; }
        }

        public static boolean isAppFrozen(@NonNull String packageName) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.isAppFrozen(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isAppFrozen " + packageName, e); return false; }
        }

        public static int insertSmsMessages(@NonNull List<Bundle> messages) {
            IBackupRestorePlus s = getService();
            if (s == null) return 0;
            try { return s.insertSmsMessages(messages); }
            catch (RemoteException e) { Log.w(TAG, "insertSmsMessages", e); return 0; }
        }

        public static boolean revokeRuntimePermission(@NonNull String packageName, @NonNull String permission) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.revokeRuntimePermission(packageName, permission); }
            catch (RemoteException e) { Log.w(TAG, "revokeRuntimePermission", e); return false; }
        }

        public static boolean grantRuntimePermission(@NonNull String packageName, @NonNull String permission) {
            IBackupRestorePlus s = getService();
            if (s == null) return false;
            try { return s.grantRuntimePermission(packageName, permission); }
            catch (RemoteException e) { Log.w(TAG, "grantRuntimePermission", e); return false; }
        }
    }

    public static class ApkPatcher {

        private static IApkPatcher getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getApkPatcher(), "af.shizuku.server.IApkPatcher"); }
            catch (RemoteException e) { Log.w(TAG, "getApkPatcher", e); return null; }
        }

        public static boolean prepareTempDebug(@NonNull String packageName) {
            IApkPatcher s = getService();
            if (s == null) return false;
            try { return s.prepareTempDebug(packageName); }
            catch (RemoteException e) { Log.w(TAG, "prepareTempDebug " + packageName, e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor streamDataDir(@NonNull String packageName) {
            IApkPatcher s = getService();
            if (s == null) return null;
            try { return s.streamDataDir(packageName); }
            catch (RemoteException e) { Log.w(TAG, "streamDataDir " + packageName, e); return null; }
        }

        public static boolean restoreDataDir(@NonNull String packageName, @NonNull ParcelFileDescriptor tarStream) {
            IApkPatcher s = getService();
            if (s == null) return false;
            try { return s.restoreDataDir(packageName, tarStream); }
            catch (RemoteException e) { Log.w(TAG, "restoreDataDir " + packageName, e); return false; }
        }

        public static boolean restoreOriginal(@NonNull String packageName) {
            IApkPatcher s = getService();
            if (s == null) return false;
            try { return s.restoreOriginal(packageName); }
            catch (RemoteException e) { Log.w(TAG, "restoreOriginal " + packageName, e); return false; }
        }

        @Nullable
        public static ParcelFileDescriptor streamOriginalApk(@NonNull String packageName) {
            IApkPatcher s = getService();
            if (s == null) return null;
            try { return s.streamOriginalApk(packageName); }
            catch (RemoteException e) { Log.w(TAG, "streamOriginalApk " + packageName, e); return null; }
        }

        public static boolean isTempDebugging(@NonNull String packageName) {
            IApkPatcher s = getService();
            if (s == null) return false;
            try { return s.isTempDebugging(packageName); }
            catch (RemoteException e) { Log.w(TAG, "isTempDebugging " + packageName, e); return false; }
        }

        public static void cleanupAllTempDebug() {
            IApkPatcher s = getService();
            if (s == null) return;
            try { s.cleanupAllTempDebug(); }
            catch (RemoteException e) { Log.w(TAG, "cleanupAllTempDebug", e); }
        }
    }

    public static class DeviceControl {

        @Nullable
        private static IDeviceControlPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getDeviceControlPlus(), "af.shizuku.server.IDeviceControlPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getDeviceControlPlus", e); return null; }
        }

        public static boolean setAirplaneModeEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setAirplaneModeEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setAirplaneModeEnabled", e); return false; }
        }

        public static boolean setWifiEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setWifiEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setWifiEnabled", e); return false; }
        }

        public static boolean setBluetoothEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setBluetoothEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setBluetoothEnabled", e); return false; }
        }

        public static boolean setMobileDataEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setMobileDataEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setMobileDataEnabled", e); return false; }
        }

        public static boolean setNfcEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setNfcEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setNfcEnabled", e); return false; }
        }

        public static boolean setUsbFunction(@NonNull String function) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setUsbFunction(function); }
            catch (RemoteException e) { Log.w(TAG, "setUsbFunction", e); return false; }
        }

        public static boolean reboot(@Nullable String reason) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.reboot(reason); }
            catch (RemoteException e) { Log.w(TAG, "reboot", e); return false; }
        }

        public static boolean shutdown() {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.shutdown(); }
            catch (RemoteException e) { Log.w(TAG, "shutdown", e); return false; }
        }

        public static boolean setScreenBrightness(int level) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setScreenBrightness(level); }
            catch (RemoteException e) { Log.w(TAG, "setScreenBrightness", e); return false; }
        }

        public static boolean setAutoBrightnessEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setAutoBrightnessEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setAutoBrightnessEnabled", e); return false; }
        }

        public static boolean setScreenTimeout(int ms) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setScreenTimeout(ms); }
            catch (RemoteException e) { Log.w(TAG, "setScreenTimeout", e); return false; }
        }

        public static boolean setAutoRotateEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setAutoRotateEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setAutoRotateEnabled", e); return false; }
        }

        public static boolean setStreamVolume(int stream, int level) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setStreamVolume(stream, level); }
            catch (RemoteException e) { Log.w(TAG, "setStreamVolume", e); return false; }
        }

        public static int getStreamVolume(int stream) {
            IDeviceControlPlus s = getService(); if (s == null) return -1;
            try { return s.getStreamVolume(stream); }
            catch (RemoteException e) { Log.w(TAG, "getStreamVolume", e); return -1; }
        }

        public static boolean setFontScale(float scale) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setFontScale(scale); }
            catch (RemoteException e) { Log.w(TAG, "setFontScale", e); return false; }
        }

        public static boolean setAnimationsEnabled(boolean enabled) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.setAnimationsEnabled(enabled); }
            catch (RemoteException e) { Log.w(TAG, "setAnimationsEnabled", e); return false; }
        }

        public static boolean putSetting(@NonNull String namespace, @NonNull String key, @NonNull String value) {
            IDeviceControlPlus s = getService(); if (s == null) return false;
            try { return s.putSetting(namespace, key, value); }
            catch (RemoteException e) { Log.w(TAG, "putSetting", e); return false; }
        }

        @Nullable
        public static String getSetting(@NonNull String namespace, @NonNull String key) {
            IDeviceControlPlus s = getService(); if (s == null) return null;
            try { return s.getSetting(namespace, key); }
            catch (RemoteException e) { Log.w(TAG, "getSetting", e); return null; }
        }
    }

    public static class Tasks {

        public static final String KEY_TASK_IDS = "taskIds";

        public static final String KEY_COMPONENTS = "components";

        public static final String KEY_BUFFER = "buffer";

        @Nullable
        private static ITaskManagerPlus getService() {
            IShizukuService svc = requirePlusService();
            if (svc == null) return null;
            try { return checked(svc.getTaskManagerPlus(), "af.shizuku.server.ITaskManagerPlus"); }
            catch (RemoteException e) { Log.w(TAG, "getTaskManagerPlus", e); return null; }
        }

        @NonNull
        public static Bundle getRecentTasks(int maxNum, int flags) {
            ITaskManagerPlus s = getService();
            if (s == null) return Bundle.EMPTY;
            try {
                Bundle b = s.getRecentTasks(maxNum, flags);
                return b != null ? b : Bundle.EMPTY;
            } catch (RemoteException e) { Log.w(TAG, "getRecentTasks", e); return Bundle.EMPTY; }
        }

        @Nullable
        public static HardwareBuffer getTaskThumbnail(int taskId) {
            ITaskManagerPlus s = getService();
            if (s == null) return null;
            try {
                Bundle b = s.getTaskThumbnail(taskId);
                if (b == null) return null;
                b.setClassLoader(HardwareBuffer.class.getClassLoader());
                return b.getParcelable(KEY_BUFFER);
            } catch (RemoteException | RuntimeException e) { Log.w(TAG, "getTaskThumbnail " + taskId, e); return null; }
        }

        public static boolean startTaskFromRecents(int taskId, @Nullable Bundle options) {
            ITaskManagerPlus s = getService();
            if (s == null) return false;
            try { return s.startTaskFromRecents(taskId, options); }
            catch (RemoteException e) { Log.w(TAG, "startTaskFromRecents " + taskId, e); return false; }
        }

        public static boolean removeTask(int taskId) {
            ITaskManagerPlus s = getService();
            if (s == null) return false;
            try { return s.removeTask(taskId); }
            catch (RemoteException e) { Log.w(TAG, "removeTask " + taskId, e); return false; }
        }
    }
}
