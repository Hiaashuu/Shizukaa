package af.shizuku.server;

import android.os.Bundle;

interface IContinuityBridge {

    boolean syncData(String targetDeviceId, String key, in Bundle data);

    void registerContinuityListener(IBinder listener);

    List<String> listEligibleDevices();

    boolean requestHandoff(String targetDeviceId, in Bundle taskState);
}
