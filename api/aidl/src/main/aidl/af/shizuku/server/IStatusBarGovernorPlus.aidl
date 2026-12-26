package af.shizuku.server;

interface IStatusBarGovernorPlus {

    boolean disableExpansion();

    boolean enableExpansion();

    boolean clickTile(String component);

    String getCurrentTiles();

    boolean setTiles(String tileList);

    boolean collapse();

    boolean expandSettings();

    boolean addTile(String tileSpec);

    boolean removeTile(String tileSpec);

    boolean moveTileToPosition(String tileSpec, int position);
}
