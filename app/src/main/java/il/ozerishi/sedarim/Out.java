package il.ozerishi.sedarim;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** הוצאת קבצים: שמירה בתיקיית ההורדות, ושליחה לאפליקציה אחרת. */
final class Out {
    private Out() { }

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** שומר בהורדות ומחזיר איפה. */
    static String save(Context c, String name, String mime, byte[] data) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver r = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("insert");
            try (OutputStream o = r.openOutputStream(u)) {
                o.write(data);
            }
            return "בתיקיית ההורדות: " + name;
        }
        File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!d.isDirectory() && !d.mkdirs()) d = Files.dataDir(c);
        write(new File(d, name), data);
        return "בתיקייה " + d.getName() + ": " + name;
    }

    private static void write(File f, byte[] data) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(data);
        } finally {
            o.close();
        }
    }

    private static File dir(Context c) {
        File d = new File(c.getCacheDir(), "share");
        d.mkdirs();
        return d;
    }

    static void share(Activity a, String name, String mime, byte[] data) throws IOException {
        write(new File(dir(a), name), data);
        Uri u = new Uri.Builder().scheme("content").authority("il.ozerishi.sedarim.files").appendPath(name).build();
        Intent i = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(name, u));
        if (!start(a, i)) throw new IOException("אין בטלפון אפליקציה שיכולה לשלוח קובץ");
    }

    /** שולח טקסט, ואם אין למי, מעתיק. מחזיר הודעה או null. */
    static String text(Activity a, String s) {
        if (start(a, new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s))) return null;
        copy(a, s);
        return "אין אפליקציה לשליחה. הסיכום הועתק, ואפשר להדביק אותו.";
    }

    static void copy(Context c, String s) {
        ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("שמירת סדרים", s));
    }

    private static boolean start(Activity a, Intent i) {
        try {
            if (a.getPackageManager().queryIntentActivities(i, 0).isEmpty()) return false;
            a.startActivity(Intent.createChooser(i, "שליחה"));
            return true;
        } catch (Throwable t) {
            Files.log("שליחה: " + t);
            return false;
        }
    }

    /** מגיש לאפליקציה שנבחרה את הקובץ שנשלח, ורק אותו. */
    public static final class Provider extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        private File file(Uri u) throws FileNotFoundException {
            String n = u.getLastPathSegment();
            if (n == null || n.contains("/") || n.contains("..")) throw new FileNotFoundException();
            File f = new File(dir(getContext()), n);
            if (!f.isFile()) throw new FileNotFoundException();
            return f;
        }

        @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
        }

        @Override public String getType(Uri u) {
            return String.valueOf(u).endsWith(".xlsx") ? XLSX : "application/json";
        }

        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
            try {
                File f = file(u);
                MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
                c.addRow(new Object[]{f.getName(), f.length()});
                return c;
            } catch (FileNotFoundException e) {
                return null;
            }
        }

        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }
}
