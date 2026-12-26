package af.shizuku.server;

interface IOverlayManagerPlus {

    boolean setOverlayEnabled(String packageName, boolean enabled);

    boolean setHighestPriority(String packageName);

    List<String> getAllOverlays();

    boolean injectResourceOverlay(String targetPackage, String resourceName, int type, String value);

    boolean prepareShadowMount(String callingPackage, String partition);

    boolean setActiveThemePackage(String packageName);
}
