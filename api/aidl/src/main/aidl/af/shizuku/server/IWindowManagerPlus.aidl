package af.shizuku.server;

import android.graphics.Rect;
import android.os.Bundle;

interface IWindowManagerPlus {

    void forceResizable(String packageName, boolean enabled);

    void pinToRegion(int taskId, in Rect region);

    void setAsBubble(int taskId, boolean enabled);

    void configureBubbleBar(in Bundle settings);

    void setAlwaysOnTop(int taskId, boolean enabled);

    void setImmersiveMode(boolean enabled);

    void setDexHighRefreshRate(boolean enabled);

    Bundle getVisibleWindows();
}
