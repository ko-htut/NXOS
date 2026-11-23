package dev.nx1.engineprobe;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Ordinary-app library-loader probe only. Never opens a camera or processing API. */
public final class MainActivity extends Activity {
    private final JSONObject report = new JSONObject();
    private final JSONArray attempts = new JSONArray();
    private JSONArray libraries;
    private TextView status;
    private String selection = "all";
    private String mode = "direct";
    private long started;

    private void put(JSONObject object, String key, Object value) {
        try { object.put(key, value == null ? JSONObject.NULL : value); }
        catch (Exception ignored) { }
    }

    private String sha256(InputStream input) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[65536];
        int count;
        while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 255));
        return result.toString();
    }

    /** Atomic checkpoint before native loading remains readable if native code aborts. */
    private void checkpoint(String phase, String current) throws Exception {
        put(report, "phase", phase);
        put(report, "current_library", current);
        put(report, "elapsed_ms", SystemClock.elapsedRealtime() - started);
        File temporary = new File(getFilesDir(), "result.json.tmp");
        File result = new File(getFilesDir(), "result.json");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write((report.toString(2) + "\n").getBytes("UTF-8"));
            output.getFD().sync();
        }
        if (!temporary.renameTo(result)) throw new IllegalStateException("Cannot checkpoint own diagnostic JSON");
        status.setText("NX Engine Loader Probe\n" + phase + " — " + current +
            "\nMode: " + mode + " | PID: " + Process.myPid() +
            "\nNo camera or engine-processing calls.\n\n" + attempts.toString(2));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        started = SystemClock.elapsedRealtime();
        String requested = getIntent().getStringExtra("library");
        if (requested != null && !requested.isEmpty()) selection = requested;
        String requestedMode = getIntent().getStringExtra("mode");
        if (requestedMode != null && !requestedMode.isEmpty()) mode = requestedMode;
        ScrollView scroll = new ScrollView(this);
        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(24, 32, 24, 24);
        status.setText("Preparing permission-free native-loader probe…");
        scroll.addView(status);
        setContentView(scroll);
        put(report, "schema", "nx1-oem-engine-load-probe-v1");
        put(report, "selection", selection);
        put(report, "mode", mode);
        put(report, "started_unix_ms", System.currentTimeMillis());
        put(report, "build_fingerprint", Build.FINGERPRINT);
        put(report, "sdk", Build.VERSION.SDK_INT);
        put(report, "target_sdk", getApplicationInfo().targetSdkVersion);
        put(report, "pid", Process.myPid());
        put(report, "uid", Process.myUid());
        put(report, "process_is_64bit", Process.is64Bit());
        put(report, "supported_abis", new JSONArray(java.util.Arrays.asList(Build.SUPPORTED_ABIS)));
        put(report, "native_library_directory", getApplicationInfo().nativeLibraryDir);
        put(report, "camera_opened", false);
        put(report, "engine_processing_methods_called", false);
        put(report, "explicit_owner_initialization_requested", mode.equals("owner-first"));
        put(report, "load_success_is_processing_success", false);
        put(report, "requested_permissions", new JSONArray());
        put(report, "attempts", attempts);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = getAssets().open("libraries.json")) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
            }
            JSONObject provenance = new JSONObject(new String(bytes.toByteArray(), "UTF-8"));
            libraries = provenance.getJSONArray("libraries");
            put(report, "packaged_source_image_sha256", provenance.getString("source_image_sha256"));
            put(report, "original_secondary_dex_sha256", provenance.getString("original_secondary_dex_sha256"));
            put(report, "original_oem_application_started", false);
            checkpoint("created", "none");
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() { runProbe(); }
            });
        } catch (Throwable failure) {
            put(report, "fatal_java_error", Log.getStackTraceString(failure));
            try { checkpoint("probe_setup_failed", "none"); }
            catch (Exception ignored) { status.setText("Probe setup failed: " + failure); }
        }
    }

    private void runProbe() {
        try {
            if (!mode.equals("direct") && !mode.equals("owner-first")) {
                throw new IllegalArgumentException("mode must be direct or owner-first");
            }
            boolean matched = false;
            int successes = 0;
            int failures = 0;
            for (int index = 0; index < libraries.length(); index++) {
                JSONObject source = libraries.getJSONObject(index);
                String name = source.getString("load_name");
                if (!selection.equals("all") && !selection.equals(name)) continue;
                matched = true;
                JSONObject result = new JSONObject();
                attempts.put(result);
                put(result, "library", name);
                put(result, "file_name", source.getString("name"));
                put(result, "source_path", source.getString("source_path"));
                put(result, "expected_sha256", source.getString("sha256"));
                put(result, "expected_bytes", source.getLong("bytes"));
                put(result, "java_owner", source.getString("java_owner"));
                put(result, "state", "preflight");
                put(result, "load_succeeded", false);
                put(result, "explicit_system_load_library_called", false);
                checkpoint("before_preflight", name);
                long attemptStarted = SystemClock.elapsedRealtime();
                try {
                    File file = new File(getApplicationInfo().nativeLibraryDir, source.getString("name"));
                    put(result, "actual_file_exists", file.isFile());
                    put(result, "actual_file_bytes", file.length());
                    String actual;
                    try (InputStream input = new FileInputStream(file)) { actual = sha256(input); }
                    put(result, "actual_file_sha256", actual);
                    boolean same = actual.equals(source.getString("sha256")) && file.length() == source.getLong("bytes");
                    put(result, "actual_file_matches_verified_source", same);
                    if (!same) throw new IllegalStateException("Extracted native file differs from verified source; load refused");
                    try {
                        Class.forName(source.getString("java_owner"), false, getClassLoader());
                        put(result, "original_java_owner_resolves", true);
                    } catch (Throwable ownerError) {
                        put(result, "original_java_owner_resolves", false);
                        put(result, "java_owner_resolve_error", Log.getStackTraceString(ownerError));
                    }
                    put(result, "state", "native_load_in_progress");
                    checkpoint("before_load", name);
                    if (mode.equals("owner-first")) {
                        Class.forName(source.getString("java_owner"), true, getClassLoader());
                        put(result, "owner_initialization_succeeded", true);
                        checkpoint("owner_initialized", name);
                    }
                    put(result, "explicit_system_load_library_called", true);
                    checkpoint("before_explicit_system_load_library", name);
                    System.loadLibrary(name);
                    put(result, "load_succeeded", true);
                    put(result, "state", "load_succeeded");
                    successes++;
                } catch (Throwable error) {
                    put(result, "state", "load_failed");
                    put(result, "error_class", error.getClass().getName());
                    put(result, "error_message", error.getMessage());
                    put(result, "error_stack", Log.getStackTraceString(error));
                    failures++;
                }
                put(result, "duration_ms", SystemClock.elapsedRealtime() - attemptStarted);
                checkpoint("after_attempt", name);
            }
            if (!matched) throw new IllegalArgumentException("Unknown library selection: " + selection);
            put(report, "load_success_count", successes);
            put(report, "load_failure_count", failures);
            put(report, "completed", true);
            checkpoint("completed", "none");
        } catch (Throwable error) {
            put(report, "fatal_java_error", Log.getStackTraceString(error));
            try { checkpoint("probe_failed", "none"); }
            catch (Exception checkpointError) { status.setText("Probe failed: " + error + " / " + checkpointError); }
        }
    }
}
