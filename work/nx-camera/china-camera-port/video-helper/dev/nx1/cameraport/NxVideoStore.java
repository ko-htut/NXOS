package dev.nx1.cameraport;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Size;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** App-owned video transactions using ordinary SDK APIs only. */
public final class NxVideoStore {
    private static final String TAG = "NXVideoStore";
    private static final String JOURNAL = "nx_video_pending_v1";
    private static final String PENDING = "created_uris";
    private static final String PREVIEW_PREFIX = "nx-video-preview-";
    private static final Map<Uri, Output> outputs = new HashMap<>();
    private static boolean recovered;

    private NxVideoStore() { }

    /** Strongly retains the original PFD until the recorder has been released. */
    public static final class Output {
        private final ContentResolver resolver;
        private final Uri created;
        private ParcelFileDescriptor writer;
        private boolean writerClosed;
        private boolean recorderFailure;
        private boolean queued;
        private boolean finished;

        private Output(ContentResolver resolver, Uri created) {
            this.resolver = resolver;
            this.created = created;
        }
    }

    private static Context context() {
        Context context = NxSdkCompat.applicationContext();
        if (context == null) throw new IllegalStateException("Camera application is not initialized");
        return context;
    }

    private static SharedPreferences journal() {
        return context().getSharedPreferences(JOURNAL, Context.MODE_PRIVATE);
    }

    private static Set<String> journalRows() {
        return new HashSet<>(journal().getStringSet(PENDING, new HashSet<String>()));
    }

    private static void journalAdd(Uri uri) throws IOException {
        Set<String> rows = journalRows();
        rows.add(uri.toString());
        if (!journal().edit().putStringSet(PENDING, rows).commit()) {
            throw new IOException("Cannot journal newly created video");
        }
    }

    private static void journalRemove(Uri uri) {
        try {
            Set<String> rows = journalRows();
            rows.remove(uri.toString());
            if (!journal().edit().putStringSet(PENDING, rows).commit()) {
                Log.w(TAG, "Could not retire owned video journal entry");
            }
        } catch (RuntimeException error) {
            // Journal maintenance cannot change the result of a committed capture.
            Log.w(TAG, "Could not retire owned video journal entry", error);
        }
    }

    /** A zero delete result is accepted only if an independent query proves gone/committed. */
    private static boolean removePendingCreatedUri(ContentResolver resolver, Uri uri) {
        try (android.database.Cursor cursor = resolver.query(uri,
                new String[] { MediaStore.MediaColumns.IS_PENDING,
                               MediaStore.MediaColumns.OWNER_PACKAGE_NAME },
                null, null, null)) {
            if (cursor == null) return false;
            if (!cursor.moveToFirst()) return true;
            if (cursor.getInt(0) == 0) return true;
            if (!context().getPackageName().equals(cursor.getString(1))) return false;
            if (resolver.delete(uri, MediaStore.MediaColumns.IS_PENDING + "=?",
                    new String[] { "1" }) == 1) return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not delete exact owned pending video", error);
            return false;
        }
        try (android.database.Cursor check = resolver.query(uri,
                new String[] { MediaStore.MediaColumns.IS_PENDING }, null, null, null)) {
            return check != null && (!check.moveToFirst() || check.getInt(0) == 0);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not confirm pending video cleanup", error);
            return false;
        }
    }

    /** Only journaled rows still owned by this app and still pending are removed. */
    private static void recoverOnce() {
        if (recovered) return;
        recovered = true;
        Context app = context();
        ContentResolver resolver = app.getContentResolver();
        for (String text : journalRows()) {
            Uri uri = Uri.parse(text);
            if (outputs.containsKey(uri)) continue;
            boolean retire = false;
            try (android.database.Cursor cursor = resolver.query(uri,
                    new String[] { MediaStore.MediaColumns.IS_PENDING,
                                   MediaStore.MediaColumns.OWNER_PACKAGE_NAME },
                    null, null, null)) {
                if (cursor == null) continue;
                if (!cursor.moveToFirst()) {
                    retire = true;
                } else if (cursor.getInt(0) == 0) {
                    // A committed row can never be deleted by orphan cleanup.
                    retire = true;
                } else if (app.getPackageName().equals(cursor.getString(1))) {
                    retire = removePendingCreatedUri(resolver, uri);
                    if (retire) Log.i(TAG, "Recovered an owned unfinished video transaction");
                } else {
                    // Do not keep retrying or touch a row with a different owner.
                    retire = true;
                }
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not inspect an owned pending video journal entry", error);
            }
            if (retire) journalRemove(uri);
        }
    }

    /** Preview preparation never writes an unregistered file into shared DCIM. */
    public static synchronized String previewPath(String existing) {
        recoverOnce();
        try {
            if (isPreviewFile(existing)) return existing;
            return File.createTempFile(PREVIEW_PREFIX, ".mp4", context().getCacheDir())
                    .getAbsolutePath();
        } catch (IOException error) {
            throw new IllegalStateException("Cannot create private video preview file", error);
        }
    }

    private static boolean isPreviewFile(String path) throws IOException {
        if (path == null) return false;
        File file = new File(path).getCanonicalFile();
        return file.getName().startsWith(PREVIEW_PREFIX)
                && context().getCacheDir().getCanonicalFile().equals(file.getParentFile());
    }

    /** This allocator's cache filenames only; arbitrary shared paths are ignored. */
    public static synchronized void deletePreview(String path) {
        try {
            if (isPreviewFile(path)) {
                File file = new File(path);
                if (file.exists() && !file.delete()) Log.w(TAG, "Private preview file cleanup failed");
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Private preview file cleanup failed", error);
        }
    }

    public static synchronized Output begin(ContentValues input) {
        recoverOnce();
        ContentResolver resolver = context().getContentResolver();
        ContentValues values = new ContentValues();
        String name = input == null ? null
                : input.getAsString(MediaStore.MediaColumns.DISPLAY_NAME);
        if (name != null) name = new File(name).getName().replace("\u0000", "");
        if (name == null || name.trim().isEmpty() || name.equals(".") || name.equals("..")) {
            name = "VID_" + System.currentTimeMillis() + ".mp4";
        }
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".mp4")) name += ".mp4";
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        copyPositiveInteger(input, values, MediaStore.MediaColumns.WIDTH);
        copyPositiveInteger(input, values, MediaStore.MediaColumns.HEIGHT);

        Output output = null;
        try {
            Uri collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            Uri uri = resolver.insert(collection, values);
            if (uri == null) throw new IOException("MediaStore did not create video");
            output = new Output(resolver, uri);
            outputs.put(uri, output);
            journalAdd(uri);
            output.writer = resolver.openFileDescriptor(uri, "rw");
            if (output.writer == null) throw new IOException("MediaStore did not open video");
            Log.i(TAG, "Opened owned pending video");
            return output;
        } catch (IOException | RuntimeException error) {
            if (output != null) abortInternal(output);
            throw new IllegalStateException("Cannot start owned video output", error);
        }
    }

    private static void copyPositiveInteger(ContentValues from, ContentValues to, String key) {
        if (from == null) return;
        try {
            Integer value = from.getAsInteger(key);
            if (value != null && value > 0) to.put(key, value);
        } catch (RuntimeException ignored) {
            // Optional metadata never invalidates a supported normal capture.
        }
    }

    public static synchronized FileDescriptor descriptor(Output output) {
        requireOwned(output);
        if (output.finished || output.queued || output.writerClosed || output.writer == null) {
            throw new IllegalStateException("Video writer is no longer open");
        }
        return output.writer.getFileDescriptor();
    }

    public static synchronized Uri uri(Output output) {
        requireOwned(output);
        return output.created;
    }

    private static void requireOwned(Output output) {
        if (output == null || outputs.get(output.created) != output) {
            throw new IllegalStateException("No owned video transaction");
        }
    }

    /** Caller must reset/release the native recorder before closing our original PFD. */
    public static synchronized boolean closeWriter(Output output) {
        if (output == null || output.writerClosed) return true;
        ParcelFileDescriptor writer = output.writer;
        output.writer = null;
        output.writerClosed = true;
        if (writer != null) {
            try {
                writer.close();
            } catch (IOException | RuntimeException error) {
                output.recorderFailure = true;
                Log.w(TAG, "Could not close original video descriptor", error);
                return false;
            }
        }
        return true;
    }

    public static synchronized void recorderFailed(Output output) {
        if (output != null) output.recorderFailure = true;
    }

    /** Only the successful-stop hook calls this after recorder release and PFD close. */
    public static synchronized Uri detachStopped(Output output) {
        requireOwned(output);
        if (output.finished || output.queued || !output.writerClosed || output.recorderFailure) {
            throw new IllegalStateException("Video did not finish cleanly");
        }
        output.queued = true;
        return output.created;
    }

    /** Attached owner abort cannot delete a transaction already handed to the save queue. */
    public static synchronized void abort(Output output) {
        if (output == null || output.finished || output.queued) return;
        if (outputs.get(output.created) == output) abortInternal(output);
    }

    /** Only for a queueing failure, after the owner has explicitly handed it off. */
    public static synchronized void abortQueued(Uri uri) {
        Output output = outputs.get(uri);
        if (output != null && output.queued && !output.finished) abortInternal(output);
    }

    private static void abortInternal(Output output) {
        closeWriter(output);
        if (removePendingCreatedUri(output.resolver, output.created)) {
            journalRemove(output.created);
        } else {
            // Leave the exact created Uri journaled for the next-process recovery.
            Log.w(TAG, "Could not confirm this transaction's pending video cleanup");
        }
        output.finished = true;
        outputs.remove(output.created);
        Log.i(TAG, "Aborted owned pending video");
    }

    /** Runs in the existing MediaSaver worker, returning null on a real failure. */
    public static synchronized Uri publish(ContentResolver ignoredResolver, Uri uri) {
        Output output = outputs.get(uri);
        if (output == null || !output.queued || output.finished
                || !output.writerClosed || output.recorderFailure) {
            Log.w(TAG, "Video publication rejected: no clean stopped owned transaction");
            return null;
        }
        boolean published = false;
        try {
            ContentValues ready = new ContentValues();
            try (MediaMetadataRetriever metadata = new MediaMetadataRetriever()) {
                metadata.setDataSource(context(), uri);
                String duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (duration != null) {
                    long millis = Long.parseLong(duration);
                    if (millis >= 0) ready.put(MediaStore.Video.VideoColumns.DURATION, millis);
                }
            } catch (IOException | RuntimeException metadataError) {
                Log.w(TAG, "Optional video duration unavailable", metadataError);
            }
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (output.resolver.update(uri, ready, null, null) != 1) {
                throw new IOException("MediaStore did not publish owned video");
            }
            published = true;
            output.finished = true;
            outputs.remove(uri);
            journalRemove(uri);
            Log.i(TAG, "Published owned video through normal MediaStore");
            return uri;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Owned video publication failed", error);
            return null;
        } finally {
            if (!published) abortInternal(output);
        }
    }

    public static Bitmap thumbnail(Uri uri, int width) {
        if (uri == null) return null;
        try {
            int size = Math.max(1, width);
            return context().getContentResolver().loadThumbnail(uri, new Size(size, size), null);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Video thumbnail unavailable", error);
            return null;
        }
    }
}
