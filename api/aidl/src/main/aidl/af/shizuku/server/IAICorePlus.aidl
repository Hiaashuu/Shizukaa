package af.shizuku.server;

import android.os.Bundle;
import android.graphics.Bitmap;

interface IAICorePlus {

    int getPixelColor(int x, int y);

    Bundle scheduleNPULoad(in Bundle taskData);

    Bitmap captureLayer(int layerId);

    Bundle getSystemContext();

    boolean simulateTouch(float x, float y);

    boolean simulateSwipe(float x1, float y1, float x2, float y2, int duration);

    boolean simulateText(String text);

    String getWindowHierarchy();

    Bundle getServerStats();
}
