package dev.nx1.status;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class NxTunerPlanTest {
    private static int checks;

    public static void main(String[] args) {
        NxTunerPlan.Plan p = update(null, null, null, "wifi");
        eq(p.value, "wifi", "take first slot");
        eq(p.originalJournal, "@NX:null", "capture first raw null");
        eq(p.ownedJournal, "wifi", "journal actual ownership");
        restored(NxTunerPlan.restore(p.value, p.originalJournal, p.ownedJournal), "",
                "explicit release remains for resource-aware null collapse");
        restored(NxTunerPlan.restore(null, p.originalJournal, p.ownedJournal), null,
                "crash before blacklist write is harmless");

        p = update("wifi,alarm", null, null, "wifi", "mobile");
        eq(p.value, "wifi,alarm,mobile", "merge preserves user order");
        eq(p.ownedJournal, "mobile", "pre-hidden Wi-Fi never owned");
        restored(NxTunerPlan.restore(p.value, p.originalJournal, p.ownedJournal),
                "wifi,alarm", "user-hidden Wi-Fi survives restore");
        restored(NxTunerPlan.restore("vpn,wifi,alarm,mobile,privacy", p.originalJournal,
                p.ownedJournal), "vpn,wifi,alarm,privacy", "unrelated additions/order survive");

        p = update("alarm,wifi", "alarm", "wifi", "mobile");
        eq(p.value, "alarm,mobile", "release and retake in one transition");
        eq(p.originalJournal, "alarm", "first-period original retained");
        eq(p.ownedJournal, "mobile", "only final ownership returned");
        restored(NxTunerPlan.restore("alarm,wifi", "alarm", "wifi,mobile"), "alarm",
                "transitional union recovers crash before replacement");
        restored(NxTunerPlan.restore("alarm,mobile", "alarm", "wifi,mobile"), "alarm",
                "transitional union recovers crash after replacement");
        restored(update(p.value, p.originalJournal, p.ownedJournal), "alarm",
                "empty request clears journals");

        p = update("alarm,wifi,vpn", "alarm", "wifi", "mobile");
        eq(p.value, "alarm,vpn,mobile", "release preserves unrelated addition");
        NxTunerPlan.Plan release = update(p.value, p.originalJournal, p.ownedJournal);
        restored(release, "alarm,vpn", "release keeps intervening user choice");
        p = update(release.value, release.originalJournal, release.ownedJournal, "wifi");
        eq(p.originalJournal, "alarm,vpn", "new period captures current original");
        eq(p.value, "alarm,vpn,wifi", "new take appends after preserved choices");

        restored(NxTunerPlan.restore("vpn,battery,privacy,wifi", "vpn,battery,privacy",
                "wifi,battery,vpn,privacy,made_up"), "vpn,battery,privacy",
                "unknown/disallowed journal entries never removed");
        restored(NxTunerPlan.restore("wifi,alarm", "wifi,alarm", "wifi"), "wifi,alarm",
                "malformed ownership cannot remove original user slot");
        restored(NxTunerPlan.restore("vpn,alarm,wifi", "alarm,vpn", "wifi"), "vpn,alarm",
                "user reordering is not overwritten by old original");
        restored(NxTunerPlan.restore("alarm,,wifi,vpn", "alarm,,vpn", "wifi"), "alarm,,vpn",
                "unrelated empty fields preserved");
        restored(NxTunerPlan.restore("wifi,wifi,vpn", "vpn", "wifi"), "vpn",
                "all copies of owned name released");

        p = update("rotate", "@NX:null", null, "wifi");
        eq(p.originalJournal, "@NX:null", "preseeded raw-null original retained");
        eq(p.value, "rotate,wifi", "effective resource defaults preserved");
        restored(NxTunerPlan.restore(p.value, p.originalJournal, p.ownedJournal), "rotate",
                "wrapper must collapse exact resource defaults to null");
        restored(NxTunerPlan.restore("wifi", p.originalJournal, p.ownedJournal), "",
                "removing default rotate while owned must not reactivate defaults");
        restored(NxTunerPlan.restore(null, "", "wifi"), null,
                "user reset to raw defaults must not become old explicit empty");

        p = update("@NX:null", null, null, "wifi");
        restored(NxTunerPlan.restore(p.value, p.originalJournal, p.ownedJournal), "@NX:null",
                "literal original sentinel safely escaped");
        p = update("", null, null, "wifi");
        restored(NxTunerPlan.restore(p.value, p.originalJournal, p.ownedJournal), "",
                "explicit empty original remains empty");
        restored(update(null, null, null), null, "no ownership leaves null untouched");
        p = update("wifi,vpn", null, null, "wifi");
        restored(p, "wifi,vpn", "only pre-hidden requests do not create ownership");
        rejects(() -> update("vpn", null, null, "battery"));
        rejects(() -> update("vpn", null, null, "vpn"));
        rejects(() -> NxTunerPlan.restore("wifi", null, "wifi"));
        System.out.println("NxTunerPlan: " + checks + " checks passed");
    }

    private static NxTunerPlan.Plan update(String raw, String original, String owned,
            String... requested) {
        Set<String> names = new HashSet<>(Arrays.asList(requested));
        return NxTunerPlan.update(raw, original, owned, names);
    }

    private static void restored(NxTunerPlan.Plan p, String value, String message) {
        eq(p.value, value, message);
        eq(p.originalJournal, null, message + ": original journal cleared");
        eq(p.ownedJournal, null, message + ": ownership journal cleared");
    }

    private static void eq(Object actual, Object expected, String message) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError(message + ": expected " + expected + ", got " + actual);
        }
        checks++;
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Unsafe plan was accepted");
    }
}
