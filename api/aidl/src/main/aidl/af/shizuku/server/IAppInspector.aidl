package af.shizuku.server;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IAppInspector {

    ParcelFileDescriptor backupViaSystemAgent(String packageName);

    boolean dumpHeap(int pid, String destPath);

    String readLogcat(String packageName, int maxLines);

    List<String> getOpenFiles(int pid);

    List<String> getExportedProviders(String packageName);

    Bundle callContentProvider(String uri, String method, String arg);

    List<Bundle> queryContentProvider(String uri, String projection);

    String getDumpsys(String serviceName);

    String readProcFile(int pid, String filename);

    Bundle getRunningAppPids();
}
