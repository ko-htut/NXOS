package dev.nx1.status;

import android.app.Application;
import android.os.SystemClock;
import androidx.compose.animation.SingleValueAnimationKt;
import androidx.compose.animation.core.AnimateAsState;
import androidx.compose.animation.core.FiniteAnimationSpec;
import androidx.compose.animation.core.SnapSpec;
import androidx.compose.runtime.Composer;

/**
 * QS tile colours (audit round 9). The QS tiles animate their background, icon and label colours with
 * animateColorAsState. After a theme change the tiles keep the old palette until the shade opens, so the first pull
 * showed the old colours crossing to the new ones (~150 ms). Every tile colour call comes here instead: for a short
 * window after the system palette changes the colour snaps to its target; at all other times (tapping a tile on or
 * off) the original spring animation is unchanged.
 *
 * The DEX method reference is rewritten from animateColorAsState_euL9pac to the real animateColorAsState-euL9pac
 * (a JVM name Java cannot spell) by NxQsColorRetarget.
 */
public final class NxQsColorBridge {
    private static final long SNAP_WINDOW_MS = 1500;
    private static final int DEFAULT_SPEC = 0x2;
    private static final SnapSpec SNAP = new SnapSpec(0);
    private static Application app;
    private static int lastPalette;
    private static long snapUntil;

    private NxQsColorBridge() {}

    public static AnimateAsState animateColor(long color, FiniteAnimationSpec spec, String label, Composer composer,
            int changed, int defaults) {
        if (snapNow()) {
            spec = SNAP;
            defaults &= ~DEFAULT_SPEC;
        }
        return SingleValueAnimationKt.animateColorAsState_euL9pac(color, spec, label, composer, changed, defaults);
    }

    private static boolean snapNow() {
        try {
            if (app == null) {
                app = (Application) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
                if (app == null) return false;
            }
            int palette = app.getColor(android.R.color.system_accent1_500) * 31
                    + app.getColor(android.R.color.system_neutral1_100) * 17
                    + app.getColor(android.R.color.system_accent3_500);
            long now = SystemClock.uptimeMillis();
            if (palette != lastPalette) {
                // The first change seen is process start; snapping then is harmless.
                lastPalette = palette;
                snapUntil = now + SNAP_WINDOW_MS;
            }
            return now < snapUntil;
        } catch (Throwable t) {
            return false;
        }
    }
}
