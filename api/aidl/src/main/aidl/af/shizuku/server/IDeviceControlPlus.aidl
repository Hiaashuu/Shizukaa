package af.shizuku.server;

interface IDeviceControlPlus {

    boolean setAirplaneModeEnabled(boolean enabled);

    boolean setWifiEnabled(boolean enabled);

    boolean setBluetoothEnabled(boolean enabled);

    boolean setMobileDataEnabled(boolean enabled);

    boolean setNfcEnabled(boolean enabled);

    boolean setUsbFunction(String function);

    boolean reboot(String reason);

    boolean shutdown();

    boolean setScreenBrightness(int level);

    boolean setAutoBrightnessEnabled(boolean enabled);

    boolean setScreenTimeout(int ms);

    boolean setAutoRotateEnabled(boolean enabled);

    boolean setStreamVolume(int stream, int level);

    int getStreamVolume(int stream);

    boolean setFontScale(float scale);

    boolean setAnimationsEnabled(boolean enabled);

    boolean putSetting(String namespace, String key, String value);

    String getSetting(String namespace, String key);
}
