package moe.shizuku.privileged.api;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

public class ShizukuProviderProxy extends ContentProvider {

    private static final String REAL_AUTHORITY = "com.hiaashuu.shizukaa.shizuku";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        try {
            Uri realUri = Uri.parse("content://" + REAL_AUTHORITY);
            return getContext().getContentResolver().call(realUri, method, arg, extras);
        } catch (Exception e) {
            return null;
        }
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
