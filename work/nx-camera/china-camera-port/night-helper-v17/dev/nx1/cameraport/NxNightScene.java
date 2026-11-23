package dev.nx1.cameraport;

import android.content.Context;
import android.os.SystemClock;
import java.util.WeakHashMap;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

/** Genuine public Camera2 NIGHT scene for the original app's rear-camera mode. */
public final class NxNightScene {
    private static final String TAG = "NXNightScene";
    private static final String REAR_ID = "0";
    // Weak session identities keep diagnostics once per actual session, without retaining it.
    private static final WeakHashMap<CameraCaptureSession, Long> PREVIEW_SESSIONS =
            new WeakHashMap<>();

    private NxNightScene() { }

    private static boolean contains(int[] values, int value) {
        if (values != null) for (int item : values) if (item == value) return true;
        return false;
    }

    private static boolean supports(CameraCharacteristics characteristics) {
        return characteristics != null
                && Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                        characteristics.get(CameraCharacteristics.LENS_FACING))
                && contains(characteristics.get(CameraCharacteristics.CONTROL_AVAILABLE_MODES),
                        CaptureRequest.CONTROL_MODE_USE_SCENE_MODE)
                && contains(characteristics.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES),
                        CaptureRequest.CONTROL_SCENE_MODE_NIGHT);
    }

    /** NightMode.getCameraIdByFacing("back") in this app resolves the numeric ID0. */
    public static String[] supportedCameraIds(Context context) {
        try {
            CameraManager manager = context.getSystemService(CameraManager.class);
            if (manager == null) return new String[0];
            boolean present = false;
            for (String id : manager.getCameraIdList()) present |= REAR_ID.equals(id);
            if (present && supports(manager.getCameraCharacteristics(REAR_ID))) {
                Log.i(TAG, "Night available: rear camera0 advertises scene5 and controlMode2");
                return new String[] { REAR_ID };
            }
        } catch (CameraAccessException | RuntimeException error) {
            Log.w(TAG, "Cannot verify rear Night capability", error);
        }
        return new String[0];
    }

    public static boolean isSupported(Context context) {
        return supportedCameraIds(context).length == 1;
    }

    /** Called only after the original builder has applied all setting restrictions. */
    public static void apply(CameraCharacteristics characteristics, CaptureRequest.Builder builder,
            int template, String cameraId) {
        if (builder == null || template != CameraDevice.TEMPLATE_STILL_CAPTURE) return;
        if (!REAR_ID.equals(cameraId) || !supports(characteristics)) {
            throw new IllegalArgumentException("Night capture is unavailable for this camera");
        }
        builder.set(CaptureRequest.CONTROL_CAPTURE_INTENT,
                CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE);
        java.util.List<CaptureRequest.Key<?>> requestKeys =
                characteristics.getAvailableCaptureRequestKeys();
        boolean zslKeyAvailable = requestKeys != null
                && requestKeys.contains(CaptureRequest.CONTROL_ENABLE_ZSL);
        if (zslKeyAvailable) builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, false);
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);
        builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_NIGHT);
        Log.i(TAG, "NIGHT_REQUEST camera=" + cameraId + " template=" + template
                + " control=" + builder.get(CaptureRequest.CONTROL_MODE)
                + " scene=" + builder.get(CaptureRequest.CONTROL_SCENE_MODE)
                + " intent=" + builder.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                + " zsl_key_available=" + zslKeyAvailable
                + " zsl=" + builder.get(CaptureRequest.CONTROL_ENABLE_ZSL));
    }

    /** Called at both repeating-preview submission sites, after existing setup. */
    public static void applyPreview(CameraCharacteristics characteristics,
            CaptureRequest.Builder builder, String cameraId) {
        if (builder == null) return;
        if (!REAR_ID.equals(cameraId) || !supports(characteristics)) {
            throw new IllegalArgumentException("Night preview is unavailable for this camera");
        }
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);
        builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_NIGHT);
        java.util.List<CaptureRequest.Key<?>> keys = characteristics.getAvailableCaptureRequestKeys();
        boolean zslAvailable = keys != null && keys.contains(CaptureRequest.CONTROL_ENABLE_ZSL);
        if (zslAvailable) builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, false);
        Log.i(TAG, "NIGHT_PREVIEW_REQUEST camera=" + cameraId
                + " control=" + builder.get(CaptureRequest.CONTROL_MODE)
                + " scene=" + builder.get(CaptureRequest.CONTROL_SCENE_MODE)
                + " intent=" + builder.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                + " zsl_key_available=" + zslAvailable
                + " zsl=" + builder.get(CaptureRequest.CONTROL_ENABLE_ZSL));
    }

    private static boolean shouldLogPreview(CameraCaptureSession session, boolean matching) {
        if (session == null) return false;
        long now = SystemClock.elapsedRealtime();
        synchronized (PREVIEW_SESSIONS) {
            Long first = PREVIEW_SESSIONS.get(session);
            if (first != null && first == Long.MIN_VALUE) return false;
            if (matching || (first != null && now - first >= 2000L)) {
                PREVIEW_SESSIONS.put(session, Long.MIN_VALUE);
                return true;
            }
            if (first == null) PREVIEW_SESSIONS.put(session, now);
            return false;
        }
    }

    /** Observe actual HAL results; never changes or synthesizes result metadata. */
    public static void record(CameraCaptureSession session, CaptureRequest request,
            TotalCaptureResult result) {
        if (request == null || result == null) return;
        Integer intent = request.get(CaptureRequest.CONTROL_CAPTURE_INTENT);
        boolean still = Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(intent)
                || Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(
                        result.get(CaptureResult.CONTROL_CAPTURE_INTENT));
        boolean matching = Integer.valueOf(CaptureRequest.CONTROL_MODE_USE_SCENE_MODE).equals(
                result.get(CaptureResult.CONTROL_MODE))
                && Integer.valueOf(CaptureRequest.CONTROL_SCENE_MODE_NIGHT).equals(
                        result.get(CaptureResult.CONTROL_SCENE_MODE));
        if (!still && !shouldLogPreview(session, matching)) return;
        try {
            JSONObject data = new JSONObject();
            data.put("camera", session == null ? JSONObject.NULL : session.getDevice().getId());
            data.put("frame", result.getFrameNumber());
            data.put("request_control", value(request.get(CaptureRequest.CONTROL_MODE)));
            data.put("request_scene", value(request.get(CaptureRequest.CONTROL_SCENE_MODE)));
            data.put("request_intent", value(request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)));
            data.put("request_zsl", value(request.get(CaptureRequest.CONTROL_ENABLE_ZSL)));
            data.put("result_control", value(result.get(CaptureResult.CONTROL_MODE)));
            data.put("result_scene", value(result.get(CaptureResult.CONTROL_SCENE_MODE)));
            data.put("result_intent", value(result.get(CaptureResult.CONTROL_CAPTURE_INTENT)));
            data.put("result_zsl", value(result.get(CaptureResult.CONTROL_ENABLE_ZSL)));
            data.put("exposure_ns", value(result.get(CaptureResult.SENSOR_EXPOSURE_TIME)));
            data.put("sensitivity_iso", value(result.get(CaptureResult.SENSOR_SENSITIVITY)));
            if (!still) data.put("ae_state", value(result.get(CaptureResult.CONTROL_AE_STATE)));
            Log.i(TAG, (still ? "NIGHT_RESULT " : "NIGHT_PREVIEW_RESULT ") + data.toString());
        } catch (JSONException | RuntimeException error) {
            Log.w(TAG, "Could not report Night capture result", error);
        }
    }

    private static Object value(Object value) {
        return value == null ? JSONObject.NULL : value;
    }
}
