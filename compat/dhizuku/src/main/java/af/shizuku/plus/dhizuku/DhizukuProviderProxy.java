package af.shizuku.plus.dhizuku;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

public class DhizukuProviderProxy extends ContentProvider {

    private static final String EXTRA_CLIENT_UID = "af.shizuku.plus.dhizuku.client_uid";

    private static final String[] MANAGER_AUTHORITIES = {
        "com.hiaashuu.shizukaa.dhizuku_server.provider",
        "moe.shizuku.privileged.api.dhizuku_server.provider",
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {

        Bundle forwarded = extras != null ? new Bundle(extras) : new Bundle();
        forwarded.putInt(EXTRA_CLIENT_UID, Binder.getCallingUid());
        for (String authority : MANAGER_AUTHORITIES) {
            try {
                Bundle reply =
                        getContext().getContentResolver().call(Uri.parse("content://" + authority), method, arg, forwarded);
                if (reply != null) return reply;
            } catch (Exception ignored) {

            }
        }
        return null;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
