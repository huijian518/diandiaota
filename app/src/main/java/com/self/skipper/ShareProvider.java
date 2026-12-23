package com.self.skipper;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 极简文件分享 Provider：把应用私有 files 目录下的文件通过 content:// URI 授权读出，
 * 供系统分享面板（微信等）发送。不引入 androidx 依赖。
 */
public class ShareProvider extends ContentProvider {

    public static final String AUTHORITY = "com.self.skipper.fileprovider";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        String p = uri.getPath();
        if (p != null && p.endsWith(".apk")) return "application/vnd.android.package-archive";
        return "text/plain";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String path = uri.getPath();
        if (path == null || path.contains("..")) throw new FileNotFoundException("invalid path");
        if (path.startsWith("/")) path = path.substring(1);
        File base = getContext().getFilesDir();
        File f = new File(base, path);
        if (!f.exists()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}