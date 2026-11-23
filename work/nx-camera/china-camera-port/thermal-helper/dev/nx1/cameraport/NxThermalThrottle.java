package dev.nx1.cameraport;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import com.mediatek.camera.common.app.IApp;
import com.mediatek.camera.common.thermal.IThermalThrottle;
import com.mediatek.camera.common.thermal.WarningDialog;
import com.mediatek.camera.common.utils.CpuBoost;

/** Public-SDK replacement for the OEM private thermal Binder service branch. */
public final class NxThermalThrottle implements IThermalThrottle, Runnable {
    private static final String TAG = "NXThermal";
    private final Activity activity;
    private final Handler main;
    private final PowerManager power;
    private final WarningDialog warning;
    private final NxThermalPolicy policy = new NxThermalPolicy();
    private boolean resumed;
    private boolean destroyed;
    private boolean registered;
    private boolean warningIssued;
    private int generation;
    private PowerManager.OnThermalStatusChangedListener listener;

    public NxThermalThrottle(IApp app) {
        activity = app.getActivity();
        main = new Handler(activity.getMainLooper());
        power = activity.getSystemService(PowerManager.class);
        warning = new WarningDialog(app);
    }

    @Override public void resume() {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(this::resume);
            return;
        }
        if (destroyed || resumed) return;
        resumed = true;
        final int session = ++generation;
        policy.reset();
        if (!readStatus(true)) return;
        listener = status -> {
            if (resumed && !destroyed && generation == session) acceptStatus(status, false);
        };
        try {
            power.addThermalStatusListener(activity.getMainExecutor(), listener);
            registered = true;
        } catch (RuntimeException error) {
            // A real current-status query remains active once a second.
            Log.w(TAG, "Thermal listener unavailable; using public status polling", error);
        }
        main.postDelayed(this, 1000L);
    }

    @Override public void run() {
        if (!resumed || destroyed) return;
        // Polling also prevents a missed listener callback from extending the grace period.
        if (readStatus(false) && resumed && !destroyed) main.postDelayed(this, 1000L);
    }

    private boolean readStatus(boolean onResume) {
        try {
            if (power == null) throw new IllegalStateException("PowerManager unavailable");
            acceptStatus(power.getCurrentThermalStatus(), onResume);
            return resumed;
        } catch (RuntimeException error) {
            Log.e(TAG, "Cannot read real thermal status", error);
            close(false);
            return false;
        }
    }

    private void acceptStatus(int status, boolean onResume) {
        final int action;
        final long now = SystemClock.elapsedRealtime();
        try {
            action = policy.update(status, now, onResume);
        } catch (IllegalArgumentException invalid) {
            Log.e(TAG, "Invalid thermal service status", invalid);
            close(false);
            return;
        }
        // Both original CPU and skin listeners disable optional boosts at SEVERE(3).
        if (status >= PowerManager.THERMAL_STATUS_SEVERE) CpuBoost.getInstance().canBoost(false);
        Log.d(TAG, "Aggregate thermal status=" + status + ", action=" + action);
        if (action == NxThermalPolicy.CLOSE) {
            close(true);
        } else if (action == NxThermalPolicy.WARNING) {
            warning.setCountDownTime(Integer.toString(policy.secondsRemaining(now)));
            if (!warningIssued && !activity.isFinishing() && !activity.isDestroyed()) {
                warningIssued = true;
                warning.show();
            }
        } else {
            warningIssued = false;
            if (warning.isShowing()) warning.hide();
            warning.setCountDownTime("30");
        }
    }

    private void close(boolean overheated) {
        pause();
        if (activity.isFinishing() || activity.isDestroyed()) return;
        int message = overheated ? activity.getResources().getIdentifier(
                "pref_thermal_dialog_content_launch", "string", activity.getPackageName()) : 0;
        if (message != 0) {
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(activity, overheated
                    ? "Camera is too hot. Please let the device cool down."
                    : "Temperature monitoring is unavailable. Please reopen Camera.",
                    Toast.LENGTH_LONG).show();
        }
        activity.finish();
    }

    @Override public void pause() {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(this::pause);
            return;
        }
        resumed = false;
        generation++;
        main.removeCallbacks(this);
        if (registered) {
            registered = false;
            try {
                power.removeThermalStatusListener(listener);
            } catch (RuntimeException error) {
                // Any already-queued callback is still rejected by resumed/destroyed guards.
                Log.w(TAG, "Thermal listener removal failed", error);
            }
        }
        listener = null;
        warningIssued = false;
        policy.reset();
        if (warning.isShowing()) warning.hide();
        warning.setCountDownTime("30");
    }

    @Override public void destroy() {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(this::destroy);
            return;
        }
        if (destroyed) return;
        pause();
        destroyed = true;
        warning.uninitView();
    }
}
