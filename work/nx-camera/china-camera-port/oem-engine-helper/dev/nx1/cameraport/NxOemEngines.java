package dev.nx1.cameraport;

import android.util.Log;

/** Availability of the original, app-packaged OEM processing engines. */
public final class NxOemEngines {
    private static final String TAG = "NXOemEngines";
    private static final String[] ENGINE_CLASSES = {
            "com.bingcoo.BCR",
            "com.colorreco.libface.CRFaceV4",
            "com.gm.Monkey",
            "com.sc.util.GLFunc",
            "com.sc.util.BcCoder"
    };
    private static boolean checked;
    private static boolean ready;

    private NxOemEngines() { }

    /** Class initialization performs each original System.loadLibrary/JNI registration. */
    public static synchronized boolean isReady() {
        if (checked) return ready;
        checked = true;
        String current = "";
        try {
            ClassLoader loader = NxOemEngines.class.getClassLoader();
            for (String name : ENGINE_CLASSES) {
                current = name;
                Class.forName(name, true, loader);
            }
            ready = true;
            Log.i(TAG, "Original five JNI classes loaded");
        } catch (ClassNotFoundException | LinkageError | RuntimeException error) {
            ready = false;
            Log.w(TAG, "Original processing engine unavailable: " + current, error);
        }
        return ready;
    }

    public static void recordMonkeyInitStatus(int status) {
        Log.i(TAG, "Monkey.InitGM returned " + status);
    }

    public static void recordFaceInitState(int state) {
        Log.i(TAG, "Face worker native state=" + state + " (ready state is 1)");
    }
}
