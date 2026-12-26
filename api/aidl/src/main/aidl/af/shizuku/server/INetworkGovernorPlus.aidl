package af.shizuku.server;

interface INetworkGovernorPlus {

    boolean setPrivateDns(String mode, String hostname);

    boolean restrictAppNetwork(String packageName, boolean restricted);

    boolean isAppNetworkRestricted(String packageName);
}
