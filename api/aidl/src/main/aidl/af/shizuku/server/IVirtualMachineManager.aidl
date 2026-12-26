package af.shizuku.server;

import android.os.Bundle;

interface IVirtualMachineManager {

    boolean create(String name, in Bundle config);

    boolean start(String name);

    boolean stop(String name);

    boolean delete(String name);

    String getStatus(String name);

    List<String> list();
}
