package af.shizuku.plus.dhizuku;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class ForwardPermissionActivity extends Activity {

    private static final String[] MANAGER_PACKAGES = {"com.hiaashuu.shizukaa", "moe.shizuku.privileged.api"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle extras = getIntent().getExtras();
        for (String pkg : MANAGER_PACKAGES) {
            Intent forward = new Intent(pkg + ".action.REQUEST_DHIZUKU_PERMISSION")
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (extras != null) forward.putExtras(extras);
            try {
                startActivity(forward);
                break;
            } catch (Exception ignored) {

            }
        }

        finish();
    }
}
