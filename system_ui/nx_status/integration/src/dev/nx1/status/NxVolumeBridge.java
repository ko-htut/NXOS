package dev.nx1.status;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;
import com.android.systemui.volume.panel.domain.interactor.VolumePanelGlobalStateInteractor;
import com.android.systemui.volume.panel.shared.model.VolumePanelGlobalStateChangedSource;

/**
 * C5: the volume dialog's settings button opens the NX volume panel (NX Quickstep) instead of the stock
 * full-screen bottom sheet. Exact CP3A ABI: retargets the single invoke in
 * VolumeDialogSettingsButtonViewBinder$bind$4.onClick (invoke-virtual -> invoke-static, same registers).
 * Falls back to the stock panel when NX Quickstep's service is missing, fails, or
 * Settings.Secure nx_volume_panel_enabled = 0.
 */
public final class NxVolumeBridge {
    private static final String TAG = "NXVolume";
    private NxVolumeBridge() { }

    public static void setVisible(VolumePanelGlobalStateInteractor interactor, boolean visible,
            VolumePanelGlobalStateChangedSource source) {
        if (visible && openNxPanel()) return;
        interactor.setVisible(visible, source);
    }

    private static boolean openNxPanel() {
        try {
            Context context = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (context == null) return false;
            if (Settings.Secure.getInt(context.getContentResolver(), "nx_volume_panel_enabled", 1) == 0) return false;
            Intent intent = new Intent().setComponent(
                    new ComponentName("dev.nx1.quickstep", "dev.nx1.quickstep.NxVolumePanelService"));
            if (context.getPackageManager().resolveService(intent, 0) == null) return false;
            return context.startService(intent) != null;
        } catch (Throwable error) {
            Log.w(TAG, "NX volume panel unavailable; stock panel", error);
            return false;
        }
    }
}
