package dev.nx1.cameradiag;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;

/** Normal Camera2 API probe. JPEG bytes stay in memory and are never written. */
public final class MainActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final JSONObject report = new JSONObject();
    private TextureView preview;
    private TextView status;
    private CameraManager manager;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Surface previewSurface;
    private CameraCharacteristics characteristics;
    private String lens = "back";
    private String cameraId;
    private Size previewSize;
    private Size jpegSize;
    private boolean begun;
    private boolean opening;
    private boolean completed;
    private boolean stillRequested;
    private int previewFrames;
    private int previewFailures;
    private int previewTextureUpdates;
    private long firstPreviewTimestamp;
    private long lastPreviewTimestamp;
    private boolean previewTimestampsMonotonic = true;
    private long startElapsed;

    private final Runnable deadline = new Runnable() {
        @Override public void run() { finishResult("timeout", "Test exceeded 20 seconds"); }
    };

    private void put(JSONObject object, String key, Object value) {
        try { object.put(key, value == null ? JSONObject.NULL : value); }
        catch (Exception ignored) { }
    }

    private String facing(Integer value) {
        if (value == null) return "unknown";
        if (value == CameraCharacteristics.LENS_FACING_BACK) return "back";
        if (value == CameraCharacteristics.LENS_FACING_FRONT) return "front";
        if (value == CameraCharacteristics.LENS_FACING_EXTERNAL) return "external";
        return "unknown_" + value;
    }

    private JSONArray sizeArray(Size[] sizes) {
        JSONArray array = new JSONArray();
        if (sizes != null) for (Size size : sizes) array.put(size.toString());
        return array;
    }

    private Size chooseJpeg(Size[] sizes) {
        Size best = null;
        if (sizes == null) return null;
        for (Size size : sizes) {
            long area = (long)size.getWidth() * size.getHeight();
            if (area > 5000000) continue;
            if ((size.getWidth() == 1920 && size.getHeight() == 1080) ||
                (size.getWidth() == 1080 && size.getHeight() == 1920)) return size;
            if (best == null || area > (long)best.getWidth() * best.getHeight()) best = size;
        }
        return best;
    }

    private Size choosePreview(Size[] sizes, Size jpeg) {
        Size best = null;
        Size bestAspect = null;
        if (sizes == null) return null;
        double aspect = (double)Math.max(jpeg.getWidth(), jpeg.getHeight()) /
            Math.min(jpeg.getWidth(), jpeg.getHeight());
        for (Size size : sizes) {
            int width = Math.max(size.getWidth(), size.getHeight());
            int height = Math.min(size.getWidth(), size.getHeight());
            if (width > 1280 || height > 720) continue;
            long area = (long)width * height;
            if (best == null || area > (long)best.getWidth() * best.getHeight()) best = size;
            if (Math.abs((double)width / height - aspect) < 0.03 &&
                (bestAspect == null || area > (long)bestAspect.getWidth() * bestAspect.getHeight())) {
                bestAspect = size;
            }
        }
        return bestAspect != null ? bestAspect : best;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String requested = getIntent().getStringExtra("lens");
        if (requested != null) lens = requested.toLowerCase(java.util.Locale.ROOT);
        startElapsed = SystemClock.elapsedRealtime();
        put(report, "schema", "nx1-camera2-probe-v1");
        put(report, "requested_lens", lens);
        put(report, "started_unix_ms", System.currentTimeMillis());
        put(report, "build_fingerprint", Build.FINGERPRINT);
        put(report, "sdk", Build.VERSION.SDK_INT);
        put(report, "model", Build.MODEL);
        put(report, "jpeg_persisted", false);
        put(report, "media_store_written", false);
        put(report, "minimum_preview_frames", 20);
        put(report, "timeout_ms", 20000);
        new File(getFilesDir(), "result.json").delete();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setTextSize(17);
        status.setPadding(20, 24, 20, 16);
        status.setText("NX camera test — " + lens + "\nWaiting for camera permission / preview…");
        content.addView(status, new LinearLayout.LayoutParams(-1, -2));
        preview = new TextureView(this);
        content.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(content);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) { openWhenReady(); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                if (begun && !completed) finishResult("surface_destroyed", "Preview surface was destroyed");
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {
                if (!completed) previewTextureUpdates++;
            }
        });
        manager = (CameraManager)getSystemService(CAMERA_SERVICE);
        main.postDelayed(deadline, 20000);
        if (!lens.equals("back") && !lens.equals("front")) {
            finishResult("invalid_lens", "Use lens=back or lens=front");
        } else if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        } else begin();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == 1) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) begin();
            else finishResult("permission_denied", "Normal CAMERA permission was not granted");
        }
    }

    private void begin() {
        if (begun || completed) return;
        begun = true;
        try {
            String[] ids = manager.getCameraIdList();
            JSONArray devices = new JSONArray();
            for (String id : ids) {
                CameraCharacteristics c = manager.getCameraCharacteristics(id);
                JSONObject device = new JSONObject();
                String direction = facing(c.get(CameraCharacteristics.LENS_FACING));
                put(device, "id", id);
                put(device, "lens_facing", direction);
                put(device, "sensor_orientation", c.get(CameraCharacteristics.SENSOR_ORIENTATION));
                Size pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                put(device, "pixel_array", pixels == null ? null : pixels.toString());
                android.graphics.Rect active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                put(device, "active_array", active == null ? null : active.toShortString());
                put(device, "hardware_level", c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL));
                StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                put(device, "available_jpeg_sizes", sizeArray(map == null ? null : map.getOutputSizes(ImageFormat.JPEG)));
                put(device, "available_preview_sizes", sizeArray(map == null ? null : map.getOutputSizes(SurfaceTexture.class)));
                devices.put(device);
                if (cameraId == null && lens.equals(direction)) { cameraId = id; characteristics = c; }
            }
            put(report, "camera_count", ids.length);
            put(report, "available_cameras", devices);
            if (cameraId == null) {
                finishResult("requested_lens_unavailable", "No camera enumerated with lens facing " + lens);
                return;
            }
            put(report, "selected_camera_id", cameraId);
            put(report, "selected_lens_facing", facing(characteristics.get(CameraCharacteristics.LENS_FACING)));
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) throw new IllegalStateException("No stream configuration map");
            jpegSize = chooseJpeg(map.getOutputSizes(ImageFormat.JPEG));
            if (jpegSize == null) throw new IllegalStateException("No supported JPEG size at or below 5 MP");
            previewSize = choosePreview(map.getOutputSizes(SurfaceTexture.class), jpegSize);
            if (previewSize == null) throw new IllegalStateException("No supported preview at or below 1280x720");
            put(report, "jpeg_size", jpegSize.toString());
            put(report, "preview_size", previewSize.toString());
            openWhenReady();
        } catch (Exception error) { finishResult("enumeration_failed", error.toString()); }
    }

    private void openWhenReady() {
        if (completed || !begun || opening || cameraId == null || !preview.isAvailable()) return;
        opening = true;
        try {
            reader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(), ImageFormat.JPEG, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader source) { inspectJpeg(source); }
            }, main);
            SurfaceTexture texture = preview.getSurfaceTexture();
            if (texture == null) throw new IllegalStateException("Preview texture missing");
            texture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            previewSurface = new Surface(texture);
            status.setText("NX " + lens + " camera " + cameraId + "\nOpening preview " + previewSize);
            manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    if (completed) { device.close(); return; }
                    camera = device;
                    createSession();
                }
                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    if (!completed) finishResult("camera_disconnected", "CameraDevice disconnected");
                }
                @Override public void onError(CameraDevice device, int code) {
                    put(report, "camera_error_code", code);
                    device.close();
                    if (!completed) finishResult("camera_error", "CameraDevice error " + code);
                }
            }, main);
        } catch (Exception error) { finishResult("open_failed", error.toString()); }
    }

    private boolean contains(int[] modes, int mode) {
        if (modes != null) for (int value : modes) if (value == mode) return true;
        return false;
    }

    private void controls(CaptureRequest.Builder request) {
        request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
        if (contains(characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES), CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)) {
            request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        }
        if (contains(characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES), CaptureRequest.CONTROL_AE_MODE_ON)) {
            request.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
        }
        if (contains(characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES), CaptureRequest.CONTROL_AWB_MODE_AUTO)) {
            request.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO);
        }
    }

    private void createSession() {
        try {
            camera.createCaptureSession(Arrays.asList(previewSurface, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession ready) {
                    if (completed) { ready.close(); return; }
                    session = ready;
                    try {
                        CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        request.addTarget(previewSurface);
                        controls(request);
                        session.setRepeatingRequest(request.build(), new CameraCaptureSession.CaptureCallback() {
                            @Override public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest r, TotalCaptureResult result) {
                                if (completed) return;
                                previewFrames++;
                                Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
                                if (timestamp == null || timestamp <= 0) previewTimestampsMonotonic = false;
                                else {
                                    if (previewFrames == 1) firstPreviewTimestamp = timestamp;
                                    if (lastPreviewTimestamp > 0 && timestamp <= lastPreviewTimestamp) previewTimestampsMonotonic = false;
                                    lastPreviewTimestamp = timestamp;
                                }
                                put(report, "last_preview_sensor_timestamp_ns", timestamp);
                                put(report, "last_preview_frame_number", result.getFrameNumber());
                                if (previewFrames >= 20 && !stillRequested) captureJpeg();
                            }
                            @Override public void onCaptureFailed(CameraCaptureSession s, CaptureRequest r, CaptureFailure failure) {
                                if (completed) return;
                                previewFailures++;
                                put(report, "last_preview_failure_reason", failure.getReason());
                            }
                        }, main);
                    } catch (Exception error) { finishResult("preview_failed", error.toString()); }
                }
                @Override public void onConfigureFailed(CameraCaptureSession s) {
                    s.close();
                    if (!completed) finishResult("session_configuration_failed", "JPEG and preview session rejected");
                }
            }, main);
        } catch (Exception error) { finishResult("session_creation_failed", error.toString()); }
    }

    private void captureJpeg() {
        if (completed || stillRequested) return;
        stillRequested = true;
        put(report, "still_capture_requested", true);
        put(report, "preview_frames_before_still", previewFrames);
        status.setText("NX " + lens + " camera " + cameraId + "\nPreview completed " + previewFrames + " frames. Testing one JPEG in memory…");
        try {
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            request.addTarget(reader.getSurface());
            controls(request);
            Integer orientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
            if (orientation != null) request.set(CaptureRequest.JPEG_ORIENTATION, orientation);
            session.capture(request.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest r, TotalCaptureResult result) {
                    if (completed) return;
                    put(report, "still_sensor_timestamp_ns", result.get(CaptureResult.SENSOR_TIMESTAMP));
                    put(report, "still_frame_number", result.getFrameNumber());
                }
                @Override public void onCaptureFailed(CameraCaptureSession s, CaptureRequest r, CaptureFailure failure) {
                    if (completed) return;
                    put(report, "still_failure_reason", failure.getReason());
                    finishResult("still_capture_failed", "CaptureFailure " + failure.getReason());
                }
            }, main);
        } catch (Exception error) { finishResult("still_request_failed", error.toString()); }
    }

    private void inspectJpeg(ImageReader source) {
        if (completed) return;
        Image image = null;
        String failure = null;
        boolean valid = false;
        try {
            image = source.acquireLatestImage();
            if (image == null) return;
            put(report, "jpeg_image_timestamp_ns", image.getTimestamp());
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            put(report, "jpeg_bytes", bytes.length);
            StringBuilder hex = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            put(report, "jpeg_sha256", hex.toString());
            boolean soi = bytes.length > 2 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216;
            put(report, "jpeg_soi_valid", soi);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            put(report, "decoded_width", bounds.outWidth);
            put(report, "decoded_height", bounds.outHeight);
            put(report, "decoded_mime_type", bounds.outMimeType);
            BitmapFactory.Options sampled = new BitmapFactory.Options();
            sampled.inSampleSize = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sampled.inSampleSize > 64) sampled.inSampleSize *= 2;
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, sampled);
            put(report, "sample_bitmap_decoded", bitmap != null);
            if (bitmap != null) {
                int minimum = 255, maximum = 0;
                for (int y = 0; y < bitmap.getHeight(); y++) for (int x = 0; x < bitmap.getWidth(); x++) {
                    int pixel = bitmap.getPixel(x, y);
                    int gray = (((pixel >> 16) & 255) + ((pixel >> 8) & 255) + (pixel & 255)) / 3;
                    minimum = Math.min(minimum, gray);
                    maximum = Math.max(maximum, gray);
                }
                put(report, "sample_min_luma", minimum);
                put(report, "sample_max_luma", maximum);
                put(report, "sample_nonuniform", maximum > minimum);
                bitmap.recycle();
            }
            valid = stillRequested && previewFrames >= 20 && previewTimestampsMonotonic &&
                firstPreviewTimestamp > 0 && lastPreviewTimestamp > firstPreviewTimestamp && soi && bytes.length > 256 &&
                bounds.outWidth > 0 && bounds.outHeight > 0 && bitmap != null;
            if (!valid) failure = "JPEG did not satisfy requested preview/decode conditions";
            // No JPEG bytes are written, exported, logged, or sent to another app.
        } catch (Exception error) { failure = error.toString(); }
        finally { if (image != null) image.close(); }
        finishResult(valid ? "success" : "jpeg_validation_failed", failure);
    }

    private void finishResult(String code, String error) {
        if (completed) return;
        completed = true;
        main.removeCallbacks(deadline);
        put(report, "status", code);
        put(report, "pass", "success".equals(code));
        put(report, "error", error);
        put(report, "preview_completed_frames", previewFrames);
        put(report, "preview_failed_frames", previewFailures);
        put(report, "preview_texture_updates", previewTextureUpdates);
        put(report, "first_preview_sensor_timestamp_ns", firstPreviewTimestamp);
        put(report, "last_preview_sensor_timestamp_ns", lastPreviewTimestamp);
        put(report, "preview_sensor_timestamps_strictly_increasing", previewTimestampsMonotonic);
        put(report, "still_capture_requested", stillRequested);
        put(report, "duration_ms", SystemClock.elapsedRealtime() - startElapsed);
        closeCamera();
        File temporary = new File(getFilesDir(), "result.json.tmp");
        File result = new File(getFilesDir(), "result.json");
        try {
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                output.write((report.toString(2) + "\n").getBytes("UTF-8"));
                output.getFD().sync();
            }
            if (!temporary.renameTo(result)) throw new IllegalStateException("Could not rename result JSON");
            status.setText("NX " + lens + " camera: " + code + "\n" +
                "Preview frames: " + previewFrames + "\n" +
                (error == null ? "One JPEG validated in memory. No photo saved." : error) +
                "\nCamera closed. Diagnostic JSON saved.");
        } catch (Exception persistenceError) {
            status.setText("Diagnostic persistence failed: " + persistenceError);
        }
    }

    private void closeCamera() {
        if (session != null) {
            try { session.stopRepeating(); } catch (Exception ignored) { }
            session.close();
            session = null;
        }
        if (camera != null) { camera.close(); camera = null; }
        if (reader != null) { reader.close(); reader = null; }
        if (previewSurface != null) { previewSurface.release(); previewSurface = null; }
    }

    @Override protected void onStop() {
        if (begun && !completed) finishResult("activity_stopped", "Activity left the foreground before completion");
        super.onStop();
    }

    @Override protected void onDestroy() {
        main.removeCallbacks(deadline);
        closeCamera();
        super.onDestroy();
    }
}
