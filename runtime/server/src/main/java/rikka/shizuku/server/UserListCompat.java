package rikka.shizuku.server;

import android.content.pm.UserInfo;
import android.os.Build;
import android.os.IUserManager;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import rikka.hidden.compat.util.SystemServiceBinder;
import rikka.shizuku.server.util.Logger;

public final class UserListCompat {

    private static final Logger LOGGER = new Logger("UserListCompat");

    private static final SystemServiceBinder<IUserManager> USER_MANAGER =
            new SystemServiceBinder<>("user", IUserManager.Stub::asInterface);

    static final int UNKNOWN = 0;
    static final int THREE_ARGS = 1;
    static final int ONE_ARG = 2;

    private static volatile int variant = UNKNOWN;
    private static volatile boolean failureLogged;

    @VisibleForTesting
    static int sdkInt = Build.VERSION.SDK_INT;

    private UserListCompat() {
    }

    @NonNull
    public static List<UserInfo> getUsers(boolean excludePartial, boolean excludeDying, boolean excludePreCreated)
            throws RemoteException {
        IUserManager um = USER_MANAGER.get();
        if (um == null) {
            throw new RemoteException("user service is not available");
        }
        return getUsers(um, excludePartial, excludeDying, excludePreCreated);
    }

    @NonNull
    public static Collection<Integer> getUserIdsNoThrow() {
        IUserManager um;
        try {
            um = USER_MANAGER.get();
        } catch (Throwable tr) {
            um = null;
        }
        return getUserIdsNoThrow(um, true, true, true);
    }

    @VisibleForTesting
    @NonNull
    static Collection<Integer> getUserIdsNoThrow(IUserManager um, boolean excludePartial, boolean excludeDying, boolean excludePreCreated) {

        Set<Integer> result = new LinkedHashSet<>();
        try {
            if (um == null) {
                throw new RemoteException("user service is not available");
            }
            for (UserInfo it : getUsers(um, excludePartial, excludeDying, excludePreCreated)) {
                result.add(it.id);
            }
        } catch (Throwable tr) {
            logFailure(tr);
            result.add(0);
        }

        if (result.isEmpty()) {
            result.add(0);
        }
        return result;
    }

    @VisibleForTesting
    @NonNull
    static List<UserInfo> getUsers(@NonNull IUserManager um, boolean excludePartial, boolean excludeDying, boolean excludePreCreated)
            throws RemoteException {
        int known = variant;
        if (known != UNKNOWN) {
            return call(um, known, excludePartial, excludeDying, excludePreCreated);
        }

        int expected = sdkInt >= 30 && sdkInt < 37 ? THREE_ARGS : ONE_ARG;
        int other = expected == THREE_ARGS ? ONE_ARG : THREE_ARGS;
        IncompatibleClassChangeError missing = null;
        for (int candidate : new int[]{expected, other}) {
            try {
                List<UserInfo> list = call(um, candidate, excludePartial, excludeDying, excludePreCreated);
                variant = candidate;
                if (candidate != expected) {
                    LOGGER.w("IUserManager.getUsers has the %s form on API %d; using it",
                            candidate == ONE_ARG ? "one-argument" : "three-argument", sdkInt);
                }
                return list;
            } catch (IncompatibleClassChangeError e) {

                missing = e;
            }
        }
        throw missing;
    }

    private static List<UserInfo> call(IUserManager um, int form, boolean excludePartial, boolean excludeDying, boolean excludePreCreated)
            throws RemoteException {
        List<UserInfo> list;
        if (form == THREE_ARGS) {
            list = um.getUsers(excludePartial, excludeDying, excludePreCreated);
        } else {

            list = withoutExcluded(um.getUsers(excludeDying), excludePartial, excludePreCreated);
        }
        return list != null ? list : Collections.<UserInfo>emptyList();
    }

    @VisibleForTesting
    @NonNull
    static List<UserInfo> withoutExcluded(List<UserInfo> list, boolean excludePartial, boolean excludePreCreated) {
        if (list == null) return Collections.emptyList();
        if (!excludePartial && !excludePreCreated) return list;
        List<UserInfo> kept = new ArrayList<>(list.size());
        for (UserInfo ui : list) {
            if (ui == null) continue;
            if (excludePartial && booleanField(ui, "partial")) continue;
            if (excludePreCreated && booleanField(ui, "preCreated")) continue;
            kept.add(ui);
        }
        return kept;
    }

    private static boolean booleanField(UserInfo ui, String name) {
        try {
            Field f = ui.getClass().getField(name);
            return f.getType() == boolean.class && f.getBoolean(ui);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static void logFailure(Throwable tr) {

        if (failureLogged) return;
        failureLogged = true;
        LOGGER.e(tr, "cannot list users on API %d; only user 0 will be served", sdkInt);
    }

    @VisibleForTesting
    static void resetForTesting() {
        variant = UNKNOWN;
        failureLogged = false;
        sdkInt = Build.VERSION.SDK_INT;
    }
}
