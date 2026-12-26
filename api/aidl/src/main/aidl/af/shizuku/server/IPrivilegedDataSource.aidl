package af.shizuku.server;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IPrivilegedDataSource {

    ParcelFileDescriptor screenshotAsPfd();

    boolean injectTap(int x, int y);

    boolean injectText(String text);

    boolean injectSwipe(int startX, int startY, int endX, int endY, int durationMs);

    boolean injectKeyEvent(int keyCode);

    List<Bundle> getSmsMessages(String folder, int maxCount);

    boolean sendSms(String recipient, String body);

    List<Bundle> getContacts(int maxCount);

    List<Bundle> getCallLog(int maxCount);

    Bundle getPhoneInfo();

    List<Bundle> getCalendarEvents(int maxCount);

    List<Bundle> getAccounts();

    Bundle getLastKnownLocation();

    boolean setAppOpsMode(String packageName, String op, String mode);

    String getAppOpsMode(String packageName, String op);

    boolean dismissKeyguard();

    List<Bundle> getSavedWifiNetworks();

    String getClipboard();

    boolean setClipboard(String text);

    String getNotifications();
}
