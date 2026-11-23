package dev.nx1.status;

public final class NxStatusStateTest {
    private static int checks;
    public static void main(String[] args) {
        for (int level = 0; level <= 4; level++) {
            NxStatusState state = new NxStatusState(50, false, true, level, true, true, level, true);
            check(state.wifiLevel == level && state.simLevel == level, "measured levels preserved");
        }
        NxStatusState unknown = new NxStatusState(-1, false, true, 0, true, false, true, 0, false);
        check(unknown.batteryPercent == -1 && !unknown.signalKnown, "unknown is not full/zero measurement");
        check(unknown.wifiConnected && !unknown.wifiSignalKnown && unknown.wifiValidated,
                "network validation is independent of RSSI availability");
        NxStatusState zeroWifi = new NxStatusState(-1, false, true, 0, true, true, true, 0, false);
        check(!unknown.equals(zeroWifi), "known zero differs from unknown Wi-Fi signal");
        NxStatusState absent = new NxStatusState(0, false, false, 0, false, false, 0, false);
        check(!absent.simPresent && absent.batteryPercent == 0, "zero and absent valid");
        NxStatusState full = new NxStatusState(100, true, true, 4, false, true, 4, true);
        check(full.charging && !full.wifiValidated, "charging and captive/unvalidated Wi-Fi coexist");
        NxStatusState copy = new NxStatusState(100, true, true, 4, false, true, 4, true);
        check(full.equals(copy) && full.hashCode() == copy.hashCode(), "value equality");
        check(!full.equals(absent) && !full.equals(null), "distinct states");
        rejects(() -> new NxStatusState(-2, false, false, 0, false, false, 0, false));
        rejects(() -> new NxStatusState(101, false, false, 0, false, false, 0, false));
        rejects(() -> new NxStatusState(50, false, true, -1, true, true, 0, false));
        rejects(() -> new NxStatusState(50, false, true, 5, true, true, 0, false));
        rejects(() -> new NxStatusState(50, false, false, 1, false, true, 0, false));
        rejects(() -> new NxStatusState(50, false, false, 0, true, true, 0, false));
        rejects(() -> new NxStatusState(50, false, false, 0, false, true, true, 0, false));
        rejects(() -> new NxStatusState(50, false, true, 1, true, false, true, 0, false));
        rejects(() -> new NxStatusState(50, false, false, 0, false, true, -1, true));
        rejects(() -> new NxStatusState(50, false, false, 0, false, true, 5, true));
        rejects(() -> new NxStatusState(50, false, false, 0, false, false, 1, false));
        rejects(() -> new NxStatusState(50, false, false, 0, false, false, 0, true));
        rejects(() -> new NxStatusState(50, false, false, 0, false, true, 1, false));
        System.out.println("NxStatusState: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Invalid state was accepted");
    }
}
