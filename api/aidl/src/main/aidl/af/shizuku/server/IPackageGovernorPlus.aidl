package af.shizuku.server;

interface IPackageGovernorPlus {

    boolean grantPermission(String packageName, String permission);

    boolean revokePermission(String packageName, String permission);

    List<String> getGrantedPermissions(String packageName);

    boolean uninstallForUser(String packageName);

    boolean restoreSystemApp(String packageName);

    boolean suspendApp(String packageName);

    boolean unsuspendApp(String packageName);

    boolean isAppSuspended(String packageName);

    boolean installApk(String apkPath);

    boolean isAppDebuggable(String packageName);

    boolean isBackupAllowed(String packageName);

    String getAppDataDir(String packageName);
}
