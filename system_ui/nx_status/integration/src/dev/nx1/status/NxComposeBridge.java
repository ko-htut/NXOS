package dev.nx1.status;

import androidx.compose.runtime.Composer;
import androidx.compose.ui.Modifier;
import com.android.systemui.statusbar.pipeline.battery.ui.composable.UnifiedBatteryKt;
import com.android.systemui.statusbar.pipeline.battery.ui.viewmodel.BatteryViewModel;
import kotlin.jvm.functions.Function0;

/** Exact CP3A ABI. Only the unlocked status-bar callsite is retargeted here. */
public final class NxComposeBridge {
    private NxComposeBridge() { }

    public static void UnifiedBattery(BatteryViewModel viewModel, Function0<?> colorProvider,
            Modifier modifier, Composer composer, int flags) {
        Object filtered = NxComposeState.batteryModifier(modifier);
        Modifier actual = filtered instanceof Modifier ? (Modifier) filtered : modifier;
        // The original callee retains all native groups, state, drawing and descriptions.
        UnifiedBatteryKt.UnifiedBattery(viewModel, colorProvider, actual, composer, flags);
    }
}
