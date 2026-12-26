package af.shizuku.server;

import android.os.ParcelFileDescriptor;

interface IApkPatcher {

    boolean prepareTempDebug(String packageName);

    ParcelFileDescriptor streamDataDir(String packageName);

    boolean restoreDataDir(String packageName, in ParcelFileDescriptor tarStream);

    boolean restoreOriginal(String packageName);

    ParcelFileDescriptor streamOriginalApk(String packageName);

    boolean isTempDebugging(String packageName);

    void cleanupAllTempDebug();
}
