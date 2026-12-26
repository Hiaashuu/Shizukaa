package af.shizuku.server;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IBackupRestorePlus {

    List<Bundle> listInstalledPackages(boolean includeSystem);

    List<String> getApkPaths(String packageName);

    ParcelFileDescriptor streamApk(String packageName);

    Bundle getAppDataSize(String packageName);

    boolean forceStop(String packageName);

    boolean clearAppData(String packageName);

    ParcelFileDescriptor backupAppData(String packageName, boolean includeApk, boolean includeShared);

    boolean restoreAppData(in ParcelFileDescriptor backupStream);

    ParcelFileDescriptor backupExternalData(String packageName);

    boolean restoreExternalData(String packageName, in ParcelFileDescriptor tarStream);

    int createInstallSession(String packageName);

    boolean writeApkToSession(int sessionId, String splitName, in ParcelFileDescriptor apkData);

    boolean commitInstallSession(int sessionId);

    void abandonInstallSession(int sessionId);

    List<Bundle> getPermissionState(String packageName);

    int restorePermissions(String packageName, in List<Bundle> permissions);

    boolean isBackupEnabled();

    boolean requestBmgrBackup(String packageName);

    List<Bundle> listBmgrBackupSets();

    String getActiveBackupTransport();

    Bundle dumpSettings(String namespace);

    int restoreSettings(String namespace, in Bundle settings);

    ParcelFileDescriptor backupObbData(String packageName);

    boolean restoreObbData(String packageName, in ParcelFileDescriptor tarStream);

    Bundle getPackageMetadata(String packageName);

    List<Bundle> listApkSplits(String packageName);

    ParcelFileDescriptor streamApkSplit(String packageName, String fileName);

    boolean freezeApp(String packageName);

    boolean unfreezeApp(String packageName);

    boolean isAppFrozen(String packageName);

    int insertSmsMessages(in List<Bundle> messages);

    boolean revokeRuntimePermission(String packageName, String permission);

    boolean grantRuntimePermission(String packageName, String permission);
}
