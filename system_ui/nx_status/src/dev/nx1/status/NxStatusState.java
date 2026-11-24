package dev.nx1.status;

/** Immutable input from the selected, current SystemUI connectivity/battery models. */
public final class NxStatusState {
    public final int batteryPercent;
    public final boolean charging;
    public final boolean wifiConnected;
    public final int wifiLevel;
    public final boolean wifiValidated;
    /** Whether wifiLevel is a current measurement, independent of network validation. */
    public final boolean wifiSignalKnown;
    public final boolean simPresent;
    public final int simLevel;
    /** Whether simLevel is a current measurement for the selected cellular subscription. */
    public final boolean signalKnown;
    /** The selected cellular subscription is roaming. */
    public final boolean roaming;
    /** Mobile data label ("5G", "4G", "3G", "E", "G") while mobile data carries traffic; else null. */
    public final String dataType;

    public NxStatusState(int batteryPercent, boolean charging,
            boolean wifiConnected, int wifiLevel, boolean wifiValidated,
            boolean simPresent, int simLevel, boolean signalKnown) {
        this(batteryPercent, charging, wifiConnected, wifiLevel, wifiValidated,
                wifiConnected, simPresent, simLevel, signalKnown);
    }

    public NxStatusState(int batteryPercent, boolean charging,
            boolean wifiConnected, int wifiLevel, boolean wifiValidated,
            boolean wifiSignalKnown, boolean simPresent, int simLevel, boolean signalKnown) {
        this(batteryPercent, charging, wifiConnected, wifiLevel, wifiValidated, wifiSignalKnown,
                simPresent, simLevel, signalKnown, false, null);
    }

    public NxStatusState(int batteryPercent, boolean charging,
            boolean wifiConnected, int wifiLevel, boolean wifiValidated,
            boolean wifiSignalKnown, boolean simPresent, int simLevel, boolean signalKnown,
            boolean roaming, String dataType) {
        if (batteryPercent < -1 || batteryPercent > 100) {
            throw new IllegalArgumentException("batteryPercent must be -1 or 0..100");
        }
        requireLevel("wifiLevel", wifiLevel);
        requireLevel("simLevel", simLevel);
        if (!wifiConnected && (wifiLevel != 0 || wifiValidated || wifiSignalKnown)) {
            throw new IllegalArgumentException("Disconnected Wi-Fi needs level 0 and false flags");
        }
        if (!wifiSignalKnown && wifiLevel != 0) {
            throw new IllegalArgumentException("Unknown Wi-Fi signal needs level 0");
        }
        if (!simPresent && (simLevel != 0 || signalKnown)) {
            throw new IllegalArgumentException("Absent SIM needs level 0 and unknown signal");
        }
        if (!signalKnown && simLevel != 0) {
            throw new IllegalArgumentException("Unknown cellular signal needs level 0");
        }
        this.batteryPercent = batteryPercent;
        this.charging = charging;
        this.wifiConnected = wifiConnected;
        this.wifiLevel = wifiLevel;
        this.wifiValidated = wifiValidated;
        this.wifiSignalKnown = wifiSignalKnown;
        this.simPresent = simPresent;
        this.simLevel = simLevel;
        this.signalKnown = signalKnown;
        this.roaming = simPresent && roaming;
        this.dataType = simPresent ? dataType : null;
    }

    private static void requireLevel(String name, int value) {
        if (value < 0 || value > 4) {
            throw new IllegalArgumentException(name + " must be 0..4");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof NxStatusState)) return false;
        NxStatusState s = (NxStatusState) other;
        return batteryPercent == s.batteryPercent && charging == s.charging
                && wifiConnected == s.wifiConnected && wifiLevel == s.wifiLevel
                && wifiValidated == s.wifiValidated && wifiSignalKnown == s.wifiSignalKnown
                && simPresent == s.simPresent
                && simLevel == s.simLevel && signalKnown == s.signalKnown
                && roaming == s.roaming && java.util.Objects.equals(dataType, s.dataType);
    }

    @Override
    public int hashCode() {
        int result = batteryPercent;
        result = 31 * result + (charging ? 1 : 0);
        result = 31 * result + (wifiConnected ? 1 : 0);
        result = 31 * result + wifiLevel;
        result = 31 * result + (wifiValidated ? 1 : 0);
        result = 31 * result + (wifiSignalKnown ? 1 : 0);
        result = 31 * result + (simPresent ? 1 : 0);
        result = 31 * result + simLevel;
        result = 31 * result + (signalKnown ? 1 : 0);
        result = 31 * result + (roaming ? 1 : 0);
        return 31 * result + java.util.Objects.hashCode(dataType);
    }
}
