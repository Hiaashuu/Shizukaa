package rikka.shizuku.server;

import static rikka.shizuku.server.ServerConstants.PERMISSION;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.system.ErrnoException;
import android.system.Os;
import android.util.AtomicFile;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import kotlin.collections.ArraysKt;
import af.shizuku.common.compat.Android17Compat;
import af.shizuku.common.compat.InstalledPackagesCompat;
import rikka.shizuku.server.ktx.HandlerKt;

public class ShizukuConfigManager extends ConfigManager {

    private static final Gson GSON_IN = new GsonBuilder()
            .create();
    private static final Gson GSON_OUT = new GsonBuilder()
            .setVersion(ShizukuConfig.LATEST_VERSION)
            .create();

    private static final long WRITE_DELAY = 10 * 1000;

    private static final long RETRY_FIRST_DELAY = 1000;

    private static final int FAILURE_LOG_EVERY = 60;

    private static final int WRITE_NONE = 0;

    private static final int WRITE_DELAYED = 1;

    private static final int WRITE_PROMPT = 2;

    private static final File FILE = getConfigFile();
    private static final AtomicFile ATOMIC_FILE = new AtomicFile(FILE);

    private static File getConfigFile() {
        File shellFile = new File("/data/user_de/0/com.android.shell/shizuku.json");
        if (shellFile.exists()) {
            return shellFile;
        }
        try {
            File parent = shellFile.getParentFile();
            if (parent != null && parent.exists() && parent.canWrite()) {
                return shellFile;
            }
        } catch (Throwable ignored) {}
        return new File("/data/local/tmp/shizuku.json");
    }

    public static ShizukuConfig load() {
        FileInputStream stream;
        try {
            stream = ATOMIC_FILE.openRead();
        } catch (FileNotFoundException e) {
            LOGGER.i("no existing config file " + ATOMIC_FILE.getBaseFile() + "; starting empty");
            return new ShizukuConfig();
        }

        ShizukuConfig config = null;
        try {
            config = GSON_IN.fromJson(new InputStreamReader(stream), ShizukuConfig.class);
        } catch (Throwable tr) {
            LOGGER.e(tr, "load config");
        } finally {
            try {
                stream.close();
            } catch (IOException e) {
                LOGGER.w("failed to close: " + e);
            }
        }
        if (config != null) return config;
        return new ShizukuConfig();
    }

    static void writeJson(String json) throws IOException {
        synchronized (ATOMIC_FILE) {
            saveConfig(ATOMIC_FILE, json.getBytes());
            LOGGER.v("config saved to " + ATOMIC_FILE.getBaseFile().getAbsolutePath());
        }
    }

    static void saveConfig(AtomicFile file, byte[] bytes) throws IOException {
        try {
            writeAtomically(file, bytes);
        } finally {
            setConfigFileMode(file.getBaseFile());
        }
    }

    static void setConfigFileMode(File file) {

        if (!file.exists()) {
            return;
        }
        try {
            Os.chmod(file.getAbsolutePath(), 0660);
            Os.chown(file.getAbsolutePath(), -1, android.os.Process.SHELL_UID);
        } catch (ErrnoException | RuntimeException e) {
            LOGGER.w("failed to set permissions on " + file.getAbsolutePath() + ": " + e);
        }
    }

    static int sdkInt() {
        return Build.VERSION.SDK_INT;
    }

    static void writeAtomically(AtomicFile file, byte[] bytes) throws IOException {
        synchronized (file) {
            FileOutputStream stream = file.startWrite();
            try {
                stream.write(bytes);
                stream.getFD().sync();
            } catch (Throwable tr) {
                file.failWrite(stream);
                throw tr;
            }
            file.finishWrite(stream);

            File base = file.getBaseFile();
            File newFile = new File(base.getPath() + ".new");
            File backup = new File(base.getPath() + ".bak");
            String problem = null;

            if (sdkInt() >= 30 && newFile.exists()) {
                problem = "the new file was not renamed into place";

                if (!newFile.delete()) {
                    LOGGER.w("cannot delete " + newFile);
                }
            } else if (backup.exists()) {
                problem = "the backup is still in place";
            } else if (base.length() != bytes.length) {
                problem = "it holds " + base.length() + " bytes of " + bytes.length;
            }
            if (problem != null) {
                throw new IOException("can't save " + base + ": " + problem);
            }
        }
    }

    boolean flushPendingWrite() {
        writePending();
        synchronized (this) {
            return pendingWrite == WRITE_NONE;
        }
    }

    private void writePending() {
        synchronized (ATOMIC_FILE) {
            String json;
            synchronized (this) {

                if (pendingWrite == WRITE_NONE) {
                    return;
                }
                HandlerKt.getWorkerHandler().removeCallbacks(mWriteRunner);

                pendingWrite = WRITE_NONE;
                try {
                    json = GSON_OUT.toJson(config);
                } catch (Throwable tr) {
                    writeFailedLocked(tr);
                    return;
                }
            }
            Throwable failure = null;
            try {
                writeJson(json);
            } catch (Throwable tr) {
                failure = tr;
            }
            synchronized (this) {
                if (failure != null) {
                    writeFailedLocked(failure);
                } else if (writeFailures > 0) {
                    LOGGER.i("config saved to %s after %d failed attempts", ATOMIC_FILE.getBaseFile(), writeFailures);
                    writeFailures = 0;
                }
            }
        }
    }

    private void writeFailedLocked(Throwable failure) {
        writeFailures++;
        if (writeFailures % FAILURE_LOG_EVERY == 0) {
            LOGGER.w("%s still not saved after %d failed attempts: %s", ATOMIC_FILE.getBaseFile(), writeFailures, failure);
        }
        if (pendingWrite == WRITE_PROMPT) {
            if (writeFailures == 1) {
                LOGGER.e(failure, "can't save %s; the previous config is kept, trying again now",
                        ATOMIC_FILE.getBaseFile());
            }
            return;
        }
        long delay = retryDelay(writeFailures);
        if (writeFailures == 1) {
            LOGGER.e(failure, "can't save %s; the previous config is kept, trying again in %d ms",
                    ATOMIC_FILE.getBaseFile(), delay);
        }
        Handler handler = HandlerKt.getWorkerHandler();
        handler.removeCallbacks(mWriteRunner);
        handler.postDelayed(mWriteRunner, delay);
        pendingWrite = WRITE_DELAYED;
    }

    private static long retryDelay(int failures) {
        int doublings = Math.min(Math.max(failures - 1, 0), 16);
        return Math.min(WRITE_DELAY, RETRY_FIRST_DELAY << doublings);
    }

    private final Runnable mWriteRunner = new Runnable() {

        @Override
        public void run() {
            writePending();
        }
    };

    private final ShizukuConfig config;

    private int pendingWrite = WRITE_NONE;

    private int writeFailures = 0;

    private final Predicate<String> trustedPermission;

    @androidx.annotation.VisibleForTesting
    ShizukuConfigManager() {
        this(name -> !ServerConstants.PERMISSION_LEGACY.equals(name));
    }

    public ShizukuConfigManager(Predicate<String> trustedPermission) {
        this.trustedPermission = trustedPermission;
        this.config = load();

        boolean changed = false;

        if (config.packages == null) {
            config.packages = new ArrayList<>();
            changed = true;
        }

        Map<Integer, List<String>> packagesByUid = new HashMap<>();
        List<PackageInfo> allPackages = new ArrayList<>();

        for (int userId : UserListCompat.getUserIdsNoThrow()) {
            for (PackageInfo pi : InstalledPackagesCompat.getInstalledPackagesNoThrow(PackageManager.GET_PERMISSIONS, userId)) {
                if (pi == null || pi.applicationInfo == null) continue;
                allPackages.add(pi);

                List<String> list = packagesByUid.get(pi.applicationInfo.uid);
                if (list == null) {
                    list = new ArrayList<>();
                    packagesByUid.put(pi.applicationInfo.uid, list);
                }
                list.add(pi.packageName);
            }
        }

        if (packagesByUid.isEmpty()) {
            LOGGER.w("packagesByUid is empty, skipping config pruning to avoid wiping authorizations");
            return;
        }

        for (ShizukuConfig.PackageEntry entry : new ArrayList<>(config.packages)) {
            if (entry.packages == null) {
                entry.packages = new ArrayList<>();
            }

            List<String> packages = packagesByUid.get(entry.uid);
            if (packages == null || packages.isEmpty()) {
                List<String> livePackages = rikka.hidden.compat.PackageManagerApis.getPackagesForUidNoThrow(entry.uid);
                if (livePackages != null && !livePackages.isEmpty()) {
                    packages = livePackages;
                    packagesByUid.put(entry.uid, livePackages);
                } else {
                    LOGGER.i("remove config for uid %d since it has gone", entry.uid);
                    config.packages.remove(entry);
                    changed = true;
                    continue;
                }
            }

            if (entry.packages.isEmpty()) {

                LOGGER.i("backfilling empty packages list for uid %d from current package manager state", entry.uid);
                entry.packages.addAll(packages);
                changed = true;
                continue;
            }

            boolean packagesChanged = true;

            for (String packageName : entry.packages) {
                if (packages.contains(packageName)) {
                    packagesChanged = false;
                    break;
                }
            }

            final int rawSize = entry.packages.size();
            Set<String> s = new LinkedHashSet<>(entry.packages);
            entry.packages.clear();
            entry.packages.addAll(s);
            final int shrunkSize = entry.packages.size();
            if (shrunkSize < rawSize) {
                LOGGER.w("entry.packages has duplicate! Shrunk. (%d -> %d)", rawSize, shrunkSize);
            }

            if (packagesChanged) {
                LOGGER.i("remove config for uid %d since the packages for it changed", entry.uid);
                config.packages.remove(entry);
                changed = true;
            }
        }

        for (PackageInfo pi : allPackages) {
            if (pi.requestedPermissions == null) {
                continue;
            }

                String activePerm = null;
                if (ArraysKt.contains(pi.requestedPermissions, PERMISSION) && trustedPermission.test(PERMISSION)) activePerm = PERMISSION;
                else if (ArraysKt.contains(pi.requestedPermissions, ServerConstants.PERMISSION_ORIGINAL) && trustedPermission.test(ServerConstants.PERMISSION_ORIGINAL)) activePerm = ServerConstants.PERMISSION_ORIGINAL;

                if (activePerm == null) continue;

                int uid = pi.applicationInfo.uid;
                boolean allowed;
                try {
                    allowed = Android17Compat.checkPermission(activePerm, uid) == PackageManager.PERMISSION_GRANTED;
                } catch (Throwable e) {
                    LOGGER.w("checkPermission");
                    continue;
                }

                if (allowed) {
                    List<String> packages = new ArrayList<>();
                    packages.add(pi.packageName);
                    updateLocked(uid, packages, ConfigManager.MASK_PERMISSION, ConfigManager.FLAG_ALLOWED);
                    changed = true;
                }
        }

        if (changed) {

            synchronized (this) {
                scheduleWriteLocked(false);
            }
        }
    }

    private void scheduleWriteLocked(boolean prompt) {
        if (pendingWrite == WRITE_PROMPT || (pendingWrite == WRITE_DELAYED && !prompt)) {
            return;
        }
        Handler handler = HandlerKt.getWorkerHandler();
        if (prompt) {
            handler.removeCallbacks(mWriteRunner);
            handler.post(mWriteRunner);
            pendingWrite = WRITE_PROMPT;
        } else {
            handler.postDelayed(mWriteRunner, WRITE_DELAY);
            pendingWrite = WRITE_DELAYED;
        }
    }

    private ShizukuConfig.PackageEntry findLocked(int uid) {
        for (ShizukuConfig.PackageEntry entry : config.packages) {
            if (uid == entry.uid) {
                return entry;
            }
        }
        return null;
    }

    @Nullable
    public ShizukuConfig.PackageEntry find(int uid) {
        synchronized (this) {
            return findLocked(uid);
        }
    }

    public List<Integer> getAllowedUids() {
        synchronized (this) {
            List<Integer> result = new ArrayList<>();
            for (ShizukuConfig.PackageEntry entry : config.packages) {
                if ((entry.flags & ConfigManager.FLAG_ALLOWED) != 0) {
                    result.add(entry.uid);
                }
            }
            return result;
        }
    }

    public boolean isPermGrantMigrationDone() {
        synchronized (this) {
            return config.permGrantMigrationDone;
        }
    }

    public java.util.Set<String> getAutoGrantedPermissions() {
        synchronized (this) {
            if (config.autoGrantedPermissions == null) config.autoGrantedPermissions = new java.util.ArrayList<>();
            return new java.util.HashSet<>(config.autoGrantedPermissions);
        }
    }

    public void addAutoGrantedPermissions(java.util.Collection<String> keys) {
        if (keys.isEmpty()) return;
        synchronized (this) {
            if (config.autoGrantedPermissions == null) config.autoGrantedPermissions = new java.util.ArrayList<>();
            java.util.Set<String> merged = new java.util.LinkedHashSet<>(config.autoGrantedPermissions);
            merged.addAll(keys);
            config.autoGrantedPermissions = new java.util.ArrayList<>(merged);
            scheduleWriteLocked(true);
        }
    }

    public void clearAutoGrantedPermissions() {
        synchronized (this) {
            if (config.autoGrantedPermissions == null || config.autoGrantedPermissions.isEmpty()) return;
            config.autoGrantedPermissions = new java.util.ArrayList<>();
            scheduleWriteLocked(true);
        }
    }

    public Map<String, Boolean> getSecurityFeatures() {
        synchronized (this) {
            return config.securityFeatures == null ? new HashMap<>() : new HashMap<>(config.securityFeatures);
        }
    }

    public Map<String, String> getSecuritySettings() {
        synchronized (this) {
            return config.securitySettings == null ? new HashMap<>() : new HashMap<>(config.securitySettings);
        }
    }

    public void setSecurityFeature(String key, boolean enabled) {
        synchronized (this) {
            if (config.securityFeatures == null) config.securityFeatures = new HashMap<>();
            Boolean previous = config.securityFeatures.put(key, enabled);
            if (previous == null || previous != enabled) {
                scheduleWriteLocked(true);
            }
        }
    }

    public void setSecuritySetting(String key, String value) {
        synchronized (this) {
            boolean changed;
            if (value == null || value.isEmpty()) {
                changed = config.securitySettings != null && config.securitySettings.remove(key) != null;
            } else {
                if (config.securitySettings == null) config.securitySettings = new HashMap<>();
                changed = !value.equals(config.securitySettings.put(key, value));
            }
            if (changed) {
                scheduleWriteLocked(true);
            }
        }
    }

    public void markPermGrantMigrationDone() {
        synchronized (this) {
            if (config.permGrantMigrationDone) {
                return;
            }
            config.permGrantMigrationDone = true;

            scheduleWriteLocked(true);
        }
    }

    private boolean updateLocked(int uid, List<String> packages, int mask, int values) {
        ShizukuConfig.PackageEntry entry = findLocked(uid);
        if (entry == null) {
            entry = new ShizukuConfig.PackageEntry(uid, mask & values);
            config.packages.add(entry);
        } else {
            int newValue = (entry.flags & ~mask) | (mask & values);
            if (newValue == entry.flags) {
                return false;
            }
            entry.flags = newValue;
        }
        if (packages != null) {
            for (String packageName : packages) {
                if (entry.packages.contains(packageName)) {
                    continue;
                }
                entry.packages.add(packageName);
            }
        }
        return true;
    }

    public void update(int uid, List<String> packages, int mask, int values) {
        synchronized (this) {
            if (updateLocked(uid, packages, mask, values)) {

                scheduleWriteLocked(true);
            }
        }
    }

    private void removeLocked(int uid) {
        ShizukuConfig.PackageEntry entry = findLocked(uid);
        if (entry == null) {
            return;
        }
        config.packages.remove(entry);

        scheduleWriteLocked(true);
    }

    public void remove(int uid) {
        synchronized (this) {
            removeLocked(uid);
        }
    }
}
