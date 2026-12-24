package ir.bazarban.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** ذخیره‌ی خروجی اکسل، و دانلود و نصب نسخه‌ی تازه. */
final class Files {
    private Files() {}

    // آدرس ثابت است و از صفحه گرفته نمی‌شود تا فقط APK همین ریپو نصب شود
    private static final String APK = "https://github.com/alirezahasheminezhad/Bazarban/releases/download/android-latest/Bazarban.apk";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    static void save(Activity a, String name, String mime, byte[] bytes) {
        try {
            String safe = new File(name).getName();
            File dir = new File(a.getCacheDir(), "exports");
            dir.mkdirs();
            File copy = new File(dir, safe);
            try (OutputStream out = new FileOutputStream(copy)) {
                out.write(bytes);
            }
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".fileprovider", copy);
            String where = "فایل آماده است.";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, safe);
                v.put(MediaStore.Downloads.MIME_TYPE, mime);
                Uri saved = a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                try (OutputStream out = a.getContentResolver().openOutputStream(saved)) {
                    out.write(bytes);
                }
                uri = saved;
                where = "در پوشه‌ی دانلودها (Download) ذخیره شد.";
            }
            final Uri file = uri;
            new AlertDialog.Builder(a)
                    .setTitle(safe)
                    .setMessage(where)
                    .setPositiveButton("باز کردن", (d, w) -> open(a, file, mime))
                    .setNeutralButton("اشتراک‌گذاری", (d, w) -> a.startActivity(Intent.createChooser(
                            new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, file)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "اشتراک‌گذاری")))
                    .setNegativeButton("بستن", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(a, "ذخیره‌ی فایل نشد: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void open(Activity a, Uri uri, String mime) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            Toast.makeText(a, "برنامه‌ای برای باز کردن این فایل نصب نیست", Toast.LENGTH_LONG).show();
        }
    }

    private static void install(Activity a, Uri apk) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "اجازه‌ی «نصب از این منبع» را روشن کنید، برگردید و دوباره «نصب» را بزنید", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        open(a, apk, APK_MIME);
    }

    static void update(Activity a, String build, String notes) {
        String name = "Bazarban-" + build.replaceAll("\\D", "") + ".apk";
        DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView text = new TextView(a);
        text.setText(notes.length() > 600 ? notes.substring(0, 600) + "…" : notes);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView state = new TextView(a);
        box.addView(text);
        box.addView(bar);
        box.addView(state);

        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("نسخه‌ی جدید بازاربان")
                .setView(box)
                .setPositiveButton("دانلود", null)
                .setNegativeButton("بستن", null)
                .show();

        // دکمه‌ی اصلی دستی وصل می‌شود تا با زدنش پنجره بسته نشود
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(start -> {
            start.setEnabled(false);
            File old = new File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name);
            old.delete();
            long id = dm.enqueue(new DownloadManager.Request(Uri.parse(APK))
                    .setTitle("بازاربان " + build)
                    .setMimeType(APK_MIME)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS, name));
            Handler handler = new Handler(Looper.getMainLooper());
            handler.post(new Runnable() {
                @Override
                public void run() {
                    if (a.isDestroyed() || !dialog.isShowing()) return;  // دانلود ادامه دارد؛ از اعلان گوشی نصب می‌شود
                    int status = DownloadManager.STATUS_FAILED;
                    long done = 0, total = -1;
                    try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
                        if (c.moveToFirst()) {
                            status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        }
                    }
                    if (total > 0) bar.setProgress((int) (done * 100 / total));
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        bar.setProgress(100);
                        state.setText("دانلود شد ✓");
                        Uri apk = dm.getUriForDownloadedFile(id);
                        ((TextView) start).setText("نصب");
                        start.setEnabled(true);
                        start.setOnClickListener(v -> install(a, apk));
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        state.setText("دانلود نشد. اینترنت یا VPN را بررسی کنید.");
                        dm.remove(id);
                    } else {
                        state.setText(status == DownloadManager.STATUS_PAUSED ? "منتظر اینترنت…" : "در حال دانلود…");
                        handler.postDelayed(this, 500);
                    }
                }
            });
        });
    }
}
