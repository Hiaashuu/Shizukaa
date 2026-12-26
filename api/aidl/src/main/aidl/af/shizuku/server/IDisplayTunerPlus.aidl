package af.shizuku.server;

import android.os.Bundle;

interface IDisplayTunerPlus {

    boolean setDisplaySize(int width, int height);

    boolean resetDisplaySize();

    boolean setDisplayDensity(int dpi);

    boolean resetDisplayDensity();

    Bundle getDisplaySize();

    int getDisplayDensity();

    int getPhysicalDensity();
}
