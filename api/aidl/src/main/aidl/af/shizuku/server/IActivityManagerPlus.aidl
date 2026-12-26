package af.shizuku.server;

interface IActivityManagerPlus {

    boolean deepForceStop(String packageName);

    boolean setAppStandbyBucket(String packageName, int bucket);

    boolean killAllBackgroundProcesses();

    boolean freezeApp(String packageName);

    boolean unfreezeApp(String packageName);

    boolean isAppFrozen(String packageName);

    void setAppProcessLimit(int limit);

    List<String> getRunningProcesses();

    boolean clearAppCache(String packageName);

    boolean clearAppData(String packageName);
}
