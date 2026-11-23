package dev.nx1.status;

import android.util.Log;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/** A real Compose snapshot read: the native caller recomposes when ownership changes. */
public final class NxComposeState {
    public static final int BATTERY = 4;
    private static Object state;
    private static Method read, write, requiredSize;
    private static WeakReference<NxStatusView> host = new WeakReference<>(null);
    private static int published;
    private NxComposeState() { }

    private static synchronized boolean ensure() {
        if (state != null) return true;
        try {
            ClassLoader loader = NxComposeState.class.getClassLoader();
            Class<?> policy = Class.forName("androidx.compose.runtime.SnapshotMutationPolicy", false, loader);
            Object equality = Class.forName("androidx.compose.runtime.StructuralEqualityPolicy", false, loader)
                    .getField("INSTANCE").get(null);
            Class<?> mutable = Class.forName("androidx.compose.runtime.ParcelableSnapshotMutableState", false, loader);
            Object candidate = mutable.getConstructor(Object.class, policy).newInstance(Integer.valueOf(0), equality);
            Method getter = mutable.getMethod("getValue");
            Method setter = mutable.getMethod("setValue", Object.class);
            Class<?> modifier = Class.forName("androidx.compose.ui.Modifier", false, loader);
            Method size = Class.forName("androidx.compose.foundation.layout.SizeKt", false, loader)
                    .getMethod("requiredSize-3ABfNKs", modifier, float.class);
            read = getter; write = setter; requiredSize = size; state = candidate;
            Log.i("NXStatus", "native Compose state/requiredSize ABI bound");
            return true;
        } catch (Throwable unavailable) {
            Log.w("NXStatus", "Compose bridge unavailable: " + unavailable.getClass().getSimpleName());
            return false;
        }
    }

    public static void publish(NxStatusView view, int flags) {
        if (!ensure()) return;
        if (flags != 0) host = new WeakReference<>(view);
        else if (host.get() != view) return;
        if (published == flags) return;
        try {
            write.invoke(state, Integer.valueOf(flags));
            published = flags;
            Log.i("NXStatus", "Compose ownership=" + flags);
        } catch (Throwable unavailable) { Log.w("NXStatus", "Compose ownership write failed"); }
    }

    public static Object batteryModifier(Object original) {
        if (!ensure()) return original;
        try {
            // Must run inside the original composition, even when ownership is zero.
            int flags = ((Integer) read.invoke(state)).intValue();
            NxStatusView view = host.get();
            if ((flags & BATTERY) == 0 || view == null || !view.canReplaceNativeBattery()) return original;
            return requiredSize.invoke(null, original, Float.valueOf(0));
        } catch (Throwable unavailable) { return original; }
    }
}
