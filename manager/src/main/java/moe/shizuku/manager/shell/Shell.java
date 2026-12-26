package moe.shizuku.manager.shell;

import android.os.Handler;
import android.os.IBinder;

public final class Shell {

    private Shell() {
    }

    public static void main(String[] args, String packageName, IBinder binder, Handler handler) {
        af.shizuku.manager.shell.Shell.main(args, packageName, binder, handler);
    }
}
