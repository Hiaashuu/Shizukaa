package moe.shizuku.privileged.api;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class ForwardActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent original = getIntent();
        Intent forward = new Intent(original);

        forward.setPackage(null);

        forward.setClassName("com.hiaashuu.shizukaa", "af.shizuku.manager.authorization.RequestPermissionActivity");

        if (original.getExtras() != null) {
            forward.putExtras(original.getExtras());
        }

        forward.setFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT);

        try {
            startActivity(forward);
        } catch (Exception e) {

        }

        finish();
    }
}
