package io.github.blackorange.themes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

// Hands the built theme zip to the system's theme service for a direct apply. The service checks the authority starts with a
// maker it trusts (cn.nubia.theme…), so the authority is named for that, not for this app. Only the system can read it
public final class ThemeProvider extends ContentProvider {
    static final String AUTHORITY = "cn.nubia.theme.nt";
    static File file(android.content.Context c) { return new File(c.getFilesDir(), "theme_now.zip"); }

    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException { return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public String getType(Uri uri) { return "application/zip"; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
