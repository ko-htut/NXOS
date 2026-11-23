package dev.nx1.cameraport;

/** Host-only policy boundary tests; does not emulate Android or access a device. */
public final class NxThermalPolicyTest {
    private static int assertions;
    private static void equal(long actual, long expected) {
        assertions++;
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }

    public static void main(String[] args) {
        NxThermalPolicy p = new NxThermalPolicy();
        for (int s = 0; s < 5; s++) equal(p.update(s, 100L, true), NxThermalPolicy.NORMAL);
        equal(p.update(5, 100L, true), NxThermalPolicy.CLOSE);
        equal(p.update(6, 100L, true), NxThermalPolicy.CLOSE);
        p.reset();
        equal(p.update(5, 1000L, false), NxThermalPolicy.WARNING);
        equal(p.secondsRemaining(1000L), 30);
        equal(p.update(6, 1500L, false), NxThermalPolicy.WARNING);
        equal(p.secondsRemaining(1500L), 30);
        equal(p.update(5, 30_999L, false), NxThermalPolicy.WARNING);
        equal(p.secondsRemaining(30_999L), 1);
        equal(p.update(5, 31_000L, false), NxThermalPolicy.CLOSE);
        p.reset();
        equal(p.update(5, 40_000L, false), NxThermalPolicy.WARNING);
        equal(p.update(4, 41_000L, false), NxThermalPolicy.WARNING);
        equal(p.secondsRemaining(41_000L), 29);
        equal(p.update(1, 69_999L, false), NxThermalPolicy.WARNING);
        equal(p.update(1, 70_000L, false), NxThermalPolicy.CLOSE);
        equal(p.update(0, 70_001L, false), NxThermalPolicy.NORMAL);
        equal(p.secondsRemaining(70_001L), 30);
        equal(p.update(4, 70_002L, false), NxThermalPolicy.NORMAL);
        equal(p.update(5, 70_000L, false), NxThermalPolicy.WARNING);
        equal(p.update(5, 99_999L, false), NxThermalPolicy.WARNING);
        equal(p.update(5, 100_000L, false), NxThermalPolicy.CLOSE);
        p.reset();
        equal(p.update(5, 110_000L, false), NxThermalPolicy.WARNING);
        equal(p.update(5, 160_000L, false), NxThermalPolicy.CLOSE);
        p.reset();
        equal(p.secondsRemaining(200_000L), 30);
        for (int invalid : new int[] {-1, 7}) {
            try {
                p.update(invalid, 0L, false);
                throw new AssertionError("Invalid status accepted");
            } catch (IllegalArgumentException expected) { assertions++; }
        }
        System.out.println("PASS: " + assertions + " thermal policy assertions");
    }
}
