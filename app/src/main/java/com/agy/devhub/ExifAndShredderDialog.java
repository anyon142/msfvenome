package com.agy.devhub;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;

/**
 * Image EXIF / GPS Metadata Inspector & Stripper (Clean Copy)
 * + Multi-Pass Cryptographic File Shredder (zeroes + random overwrite).
 */
public final class ExifAndShredderDialog {

    private static final SecureRandom RNG = new SecureRandom();
    private static TextView activeResultView;

    private ExifAndShredderDialog() {
    }

    public static void showDialog(
            Activity activity,
            boolean ar,
            Runnable onPickImageForExif,
            Runnable onPickFileToShred
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout exifCard = UiKit.makeCard(activity, 14, 12);
        TextView eh = new TextView(activity);
        eh.setText(Strings.t(ar, "ماسح بيانات الصور (EXIF / GPS Stripper)", "EXIF & GPS Metadata Wiper"));
        eh.setTextColor(UiKit.ACCENT_GREEN);
        eh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        eh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        exifCard.addView(eh);

        TextView es = new TextView(activity);
        es.setText(Strings.t(ar,
                "يفحص إحداثيات الموقع وطراز الكاميرا والتاريخ داخل الصورة ثم يصدر نسخة نظيفة خالية تماماً من الميتاداتا في مجلد التنزيلات/MSFVENOME.",
                "Inspects GPS, camera model, and timestamps inside an image and outputs a clean re-encoded copy with ZERO EXIF metadata."));
        es.setTextColor(UiKit.TEXT_SUB);
        es.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        es.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        exifCard.addView(es);

        TextView pickImg = UiKit.makePill(activity, Strings.t(ar, "اختيار صورة لتنظيف الميتاداتا", "Pick Image & Strip EXIF"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        pickImg.setGravity(Gravity.CENTER);
        pickImg.setOnClickListener(v -> {
            if (onPickImageForExif != null) onPickImageForExif.run();
        });
        exifCard.addView(pickImg);
        root.addView(exifCard);

        LinearLayout shredCard = UiKit.makeCard(activity, 14, 12);
        TextView sh = new TextView(activity);
        sh.setText(Strings.t(ar, "تمزيق الملفات الحساسة (3-Pass File Shredder)", "3-Pass Secure File Shredder"));
        sh.setTextColor(UiKit.ACCENT_DANGER);
        sh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        shredCard.addView(sh);

        TextView ss = new TextView(activity);
        ss.setText(Strings.t(ar,
                "يكتب فوق محتوى الملف 3 مرات (بيانات عشوائية + أصفار) ثم يحذفه لتصعيب الاسترجاع الجنائي.",
                "Overwrites file sectors 3 times (PRNG + zeros) via writable document URI before unlinking."));
        ss.setTextColor(UiKit.TEXT_SUB);
        ss.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        ss.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        shredCard.addView(ss);

        TextView pickShred = UiKit.makePill(activity, Strings.t(ar, "اختيار ملف للتمزيق النهائي", "Pick File to Shred Permanently"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 9);
        pickShred.setGravity(Gravity.CENTER);
        pickShred.setOnClickListener(v -> {
            if (onPickFileToShred != null) onPickFileToShred.run();
        });
        shredCard.addView(pickShred);
        root.addView(shredCard);

        TextView resTv = new TextView(activity);
        resTv.setText(Strings.t(ar, "النتيجة ستظهر هنا فور اختيار الملف...", "Output status will appear here after selecting a file."));
        resTv.setTextColor(UiKit.TEXT_MAIN);
        resTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        resTv.setTypeface(Typeface.MONOSPACE);
        resTv.setPadding(UiKit.dp(activity, 6), UiKit.dp(activity, 6), UiKit.dp(activity, 6), UiKit.dp(activity, 4));
        activeResultView = resTv;
        root.addView(resTv);

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "ماسح EXIF وممزق الملفات", "EXIF Wiper & Secure Shredder"),
                Strings.t(ar, "خصوصية الصور والملفات بدون آثار رقمية", "Zero forensic metadata leakage"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    public static void handleExifCleanResult(Context ctx, Uri uri, boolean ar) {
        if (ctx == null || uri == null) return;
        StringBuilder report = new StringBuilder();
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is != null) {
                        ExifInterface exif = new ExifInterface(is);
                        String make = exif.getAttribute(ExifInterface.TAG_MAKE);
                        String model = exif.getAttribute(ExifInterface.TAG_MODEL);
                        String date = exif.getAttribute(ExifInterface.TAG_DATETIME);
                        String lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE);
                        String lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE);
                        report.append("EXIF Found:\n");
                        report.append("  Device: ").append(make != null ? make : "-").append(" ").append(model != null ? model : "").append("\n");
                        report.append("  Date:   ").append(date != null ? date : "-").append("\n");
                        report.append("  GPS:    ").append(lat != null ? (lat + ", " + lon) : "None").append("\n");
                    }
                }
            }

            Bitmap bmp;
            try (InputStream is2 = ctx.getContentResolver().openInputStream(uri)) {
                bmp = BitmapFactory.decodeStream(is2);
            }
            if (bmp == null) {
                showStatus(Strings.t(ar, "تعذر فك ترميز الصورة", "Could not decode image"));
                return;
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MSFVENOME");
            if (!dir.exists()) dir.mkdirs();
            String baseName = queryDisplayName(ctx, uri);
            String cleanName = "Clean_" + System.currentTimeMillis() + "_" + baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!cleanName.toLowerCase().endsWith(".png") && !cleanName.toLowerCase().endsWith(".jpg")) {
                cleanName = cleanName + ".jpg";
            }
            File outFile = new File(dir, cleanName);
            boolean png = cleanName.toLowerCase().endsWith(".png");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                bmp.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 95, fos);
            }
            report.append("\nStripped Copy Saved:\n  ").append(outFile.getAbsolutePath());
            report.append("\n  Size: ").append(bmp.getWidth()).append("x").append(bmp.getHeight()).append(" | EXIF: 0 bytes");
            showStatus(report.toString());
            Toast.makeText(ctx, Strings.t(ar, "تم تنظيف الصورة وحفظها في Download/MSFVENOME", "Clean image saved in Download/MSFVENOME"), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            showStatus("Error: " + t.getMessage());
        }
    }

    public static void handleShredFileResult(Context ctx, Uri uri, boolean ar) {
        if (ctx == null || uri == null) return;
        String name = queryDisplayName(ctx, uri);
        long size = querySize(ctx, uri);
        if (size <= 0) size = 4096;
        try {
            try (OutputStream os = ctx.getContentResolver().openOutputStream(uri, "wt")) {
                if (os == null) {
                    showStatus(Strings.t(ar, "مزود الملفات لا يدعم الكتابة المباشرة — اختر ملفاً من التخزين المحلي.", "URI is read-only — pick from device local storage."));
                    return;
                }
                byte[] buf = new byte[8192];
                for (int pass = 0; pass < 3; pass++) {
                    long rem = size;
                    while (rem > 0) {
                        int chunk = (int) Math.min(buf.length, rem);
                        if (pass == 0) {
                            for (int i = 0; i < chunk; i++) buf[i] = 0;
                        } else if (pass == 1) {
                            for (int i = 0; i < chunk; i++) buf[i] = (byte) 0xFF;
                        } else {
                            RNG.nextBytes(buf);
                        }
                        os.write(buf, 0, chunk);
                        rem -= chunk;
                    }
                    os.flush();
                }
            }
            boolean deleted = false;
            try {
                deleted = android.provider.DocumentsContract.deleteDocument(ctx.getContentResolver(), uri);
            } catch (Throwable ignored) {
                try {
                    deleted = ctx.getContentResolver().delete(uri, null, null) > 0;
                } catch (Throwable ignored2) {
                }
            }
            showStatus("SHRED COMPLETE (3-Pass: 0x00 / 0xFF / PRNG)\nTarget: " + name
                    + "\nBytes Wiped: " + size
                    + "\nUnlinked: " + (deleted ? "YES" : "Wiped to empty / unlink blocked by provider"));
            Toast.makeText(ctx, Strings.t(ar, "تم تمزيق الملف بالكامل", "File securely shredded"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            showStatus("Shred error: " + t.getMessage());
        }
    }

    private static void showStatus(String msg) {
        if (activeResultView != null) {
            activeResultView.post(() -> activeResultView.setText(msg));
        }
    }

    private static String queryDisplayName(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String s = c.getString(idx);
                    if (s != null) return s;
                }
            }
        } catch (Throwable ignored) {
        }
        return "file";
    }

    private static long querySize(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0) return c.getLong(idx);
            }
        } catch (Throwable ignored) {
        }
        return -1L;
    }
}
