package dev.nx1.cameraport;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

/** Ordinary-app SDK adaptation. Never grants permissions or changes OS policy. */
public final class NxSdkCompat {
    private static final String TAG = "NXCameraSdkCompat";
    private static volatile Context application;

    private NxSdkCompat() { }

    public static void initialize(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        application = app != null ? app : context;
    }

    /** App-owned context for the separate normal-SDK media lifecycle helper. */
    static Context applicationContext() {
        return application;
    }

    /** Replacement for the OEM's unavailable hidden Context.getDisplayId(). */
    public static int displayId(Context context) {
        if (context == null) return Display.DEFAULT_DISPLAY;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Display display = context.getDisplay();
                if (display != null) return display.getDisplayId();
            } catch (UnsupportedOperationException noVisualDisplay) {
                return Display.DEFAULT_DISPLAY;
            }
        }
        WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Display display = manager == null ? null : manager.getDefaultDisplay();
        return display == null ? Display.DEFAULT_DISPLAY : display.getDisplayId();
    }

    /** Checks the real public runtime grants; storage privilege is not assumed. */
    public static boolean cameraPermissionsReady() {
        Context context = application;
        return context != null
            && context.checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Free-space measurement uses an app-owned path, not a public-DCIM write probe. */
    public static long availableSpace() {
        Context context = application;
        if (context == null) return 0L;
        try {
            File directory = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (directory == null) directory = context.getFilesDir();
            return new StatFs(directory.getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot measure the app's available storage", error);
            return 0L;
        }
    }

    /**
     * Save one JPEG through a newly owned pending MediaStore row. No filesystem
     * paths, broad storage permission, or pre-existing media rows are written.
     * Null is returned on failure after deleting only this transaction's row.
     */
    public static Uri savePhoto(ContentResolver resolver, byte[] jpeg, ContentValues input) {
        if (Build.VERSION.SDK_INT < 29 || resolver == null || jpeg == null || jpeg.length == 0) {
            Log.w(TAG, "Photo save rejected: missing data or unsupported SDK");
            return null;
        }
        ContentValues values = input == null ? new ContentValues() : new ContentValues(input);
        String oldPath = values.getAsString(MediaStore.MediaColumns.DATA);
        String displayName = values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME);
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = oldPath == null ? "IMG_" + System.currentTimeMillis() + ".jpg"
                                          : new File(oldPath).getName();
        }
        displayName = new File(displayName).getName().replace("\u0000", "");
        if (displayName.isEmpty() || displayName.equals(".") || displayName.equals("..")) {
            displayName = "IMG_" + System.currentTimeMillis() + ".jpg";
        }
        // These identify/own existing rows or paths and must not be copied into
        // a new normal-app transaction. The provider assigns their values.
        values.remove(MediaStore.MediaColumns.DATA);
        values.remove(MediaStore.MediaColumns._ID);
        values.remove(MediaStore.MediaColumns.OWNER_PACKAGE_NAME);
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        if (!values.containsKey(MediaStore.MediaColumns.MIME_TYPE)) {
            values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        }
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri created = null;
        boolean published = false;
        try {
            Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            created = resolver.insert(collection, values);
            if (created == null) throw new IOException("MediaStore did not create a photo row");
            try (OutputStream output = resolver.openOutputStream(created, "w")) {
                if (output == null) throw new IOException("MediaStore did not open the photo row");
                output.write(jpeg);
                output.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(created, ready, null, null) != 1) {
                throw new IOException("MediaStore did not publish the photo row");
            }
            published = true;
            Log.i(TAG, "Photo published through normal MediaStore; bytes=" + jpeg.length);
            return created;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Photo save failed through normal MediaStore", error);
            return null;
        } finally {
            if (!published && created != null) {
                try {
                    resolver.delete(created, null, null);
                } catch (RuntimeException cleanupError) {
                    Log.w(TAG, "Cannot remove this transaction's pending photo", cleanupError);
                }
            }
        }
    }
}
