package rikka.shizuku.server;

public class ServerConstants {

    public static final int MANAGER_APP_NOT_FOUND = 50;

    public static final String PERMISSION = "af.shizuku.plus.permission.API_V23";
    public static final String PERMISSION_LEGACY = "af.shizuku.manager.permission.API_V23";
    public static final String PERMISSION_ORIGINAL = "moe.shizuku.manager.permission.API_V23";

    public static boolean isApiPermission(String permission) {
        return PERMISSION.equals(permission)
                || PERMISSION_LEGACY.equals(permission)
                || PERMISSION_ORIGINAL.equals(permission);
    }

    public static String MANAGER_APPLICATION_ID = "com.hiaashuu.shizukaa";
    public static final String PLUS_APPLICATION_ID = "com.hiaashuu.shizukaa";
    public static final String DROPIN_APPLICATION_ID = "moe.shizuku.privileged.api";

    public static String getRequestPermissionAction() {
        return MANAGER_APPLICATION_ID + ".intent.action.REQUEST_PERMISSION";
    }

    public static final int BINDER_TRANSACTION_getApplications = 10001;
    public static final int BINDER_TRANSACTION_isCustomApiEnabled = 10002;
    public static final int BINDER_TRANSACTION_getDhizukuBinder = 10003;

    public static final int BINDER_TRANSACTION_getServerPatchVersion = 10004;

    public static final int BINDER_TRANSACTION_grantRuntimePermission = 10005;
    public static final int BINDER_TRANSACTION_revokeRuntimePermission = 10006;
}
