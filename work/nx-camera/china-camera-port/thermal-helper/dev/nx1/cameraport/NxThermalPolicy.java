package dev.nx1.cameraport;

/** Foreground camera policy for real public Android aggregate thermal status. */
final class NxThermalPolicy {
    static final int NORMAL = 0;
    static final int WARNING = 1;
    static final int CLOSE = 2;
    static final long GRACE_MILLIS = 30_000L;
    private long deadline = -1L;

    int update(int status, long now, boolean onResume) {
        if (status < 0 || status > 6) {
            throw new IllegalArgumentException("Invalid Android thermal status");
        }
        if (status == 0) {
            reset();
            return NORMAL;
        }
        // The OEM service branch rejects launching an already overheated camera.
        if (onResume) return status >= 5 ? CLOSE : NORMAL;
        // Preserve the OEM THERMAL_BUFFER_VALUE(1) hysteresis after emergency(5).
        if (deadline < 0L) {
            if (status < 5) return NORMAL;
            deadline = now + GRACE_MILLIS;
        }
        return now >= deadline ? CLOSE : WARNING;
    }

    int secondsRemaining(long now) {
        return deadline < 0L ? 30 : (int) Math.max(0L, (deadline - now + 999L) / 1000L);
    }

    void reset() {
        deadline = -1L;
    }
}
