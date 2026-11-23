package dev.nx1.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure ownership planner; this class never reads or writes Android settings.
 *
 * The wrapper must persist the original journal first, then a TRANSITIONAL owned
 * journal containing the union of old and new ownership, then write value, and
 * only after success persist/clear these final journals. Writing an empty final
 * journal before releasing a slot would lose crash-recovery ownership.
 *
 * A null blacklist may imply resource defaults. A wrapper may supply those as
 * currentRaw while preseeding originalJournal with NULL_ORIGINAL. The planner
 * preserves remaining explicit defaults; only the wrapper, with exact resource
 * knowledge, may collapse them to raw null after checking for unrelated changes.
 */
public final class NxTunerPlan {
    public static final String NULL_ORIGINAL = "@NX:null";
    private static final String ESCAPED_ORIGINAL = "@NX:raw:";
    private static final List<String> ALLOWED =
            Arrays.asList("wifi", "mobile", "stacked_mobile");

    private NxTunerPlan() { }

    public static final class Plan {
        public final String value;
        public final String originalJournal;
        public final String ownedJournal;

        private Plan(String value, String originalJournal, String ownedJournal) {
            this.value = value;
            this.originalJournal = originalJournal;
            this.ownedJournal = ownedJournal;
        }
    }

    public static Plan update(String currentRaw, String originalJournal,
            String ownedJournal, Set<String> requested) {
        if (requested == null || !ALLOWED.containsAll(requested)) {
            throw new IllegalArgumentException("Only Wi-Fi and mobile slots may be owned");
        }
        Set<String> oldOwned = ownership(originalJournal, ownedJournal);
        List<String> before = tokens(currentRaw);
        List<String> after = new ArrayList<>(before);
        for (String slot : oldOwned) {
            if (!requested.contains(slot)) removeAll(after, slot);
        }
        Set<String> nextOwned = new HashSet<>();
        for (String slot : ALLOWED) {
            if (!requested.contains(slot)) continue;
            if (oldOwned.contains(slot)) nextOwned.add(slot);
            if (!after.contains(slot)) {
                after.add(slot);
                nextOwned.add(slot);
            }
        }
        String original = originalJournal == null ? encodeOriginal(currentRaw) : originalJournal;
        String value = after.equals(before) ? currentRaw : join(after);
        if (nextOwned.isEmpty()) return released(value, original);
        return new Plan(value, original, serializeOwnership(nextOwned));
    }

    public static Plan restore(String currentRaw, String originalJournal, String ownedJournal) {
        Set<String> owned = ownership(originalJournal, ownedJournal);
        List<String> before = tokens(currentRaw);
        List<String> after = new ArrayList<>(before);
        for (String slot : owned) removeAll(after, slot);
        String value = after.equals(before) ? currentRaw : join(after);
        return released(value, originalJournal);
    }

    private static Plan released(String value, String originalJournal) {
        if (originalJournal != null) {
            String original = decodeOriginal(originalJournal);
            // Ordered comparison preserves user reordering and duplicate slots.
            // Empty and null are different when null activates resource defaults.
            // Only the resource-aware wrapper may collapse an explicit result.
            if (value != null && original != null && tokens(value).equals(tokens(original))) value = original;
        }
        return new Plan(value, null, null);
    }

    private static Set<String> ownership(String originalJournal, String ownedJournal) {
        Set<String> owned = new HashSet<>();
        for (String slot : tokens(ownedJournal)) if (ALLOWED.contains(slot)) owned.add(slot);
        if (!owned.isEmpty() && originalJournal == null) {
            throw new IllegalArgumentException("Owned slots require an original journal");
        }
        if (originalJournal != null) {
            // A malformed journal must never claim an explicitly original user slot.
            owned.removeAll(tokens(decodeOriginal(originalJournal)));
        }
        return owned;
    }

    private static String encodeOriginal(String value) {
        if (value == null) return NULL_ORIGINAL;
        return value.startsWith("@NX:") ? ESCAPED_ORIGINAL + value : value;
    }

    private static String decodeOriginal(String value) {
        if (NULL_ORIGINAL.equals(value)) return null;
        return value.startsWith(ESCAPED_ORIGINAL)
                ? value.substring(ESCAPED_ORIGINAL.length()) : value;
    }

    private static List<String> tokens(String raw) {
        return raw == null || raw.isEmpty() ? new ArrayList<>()
                : new ArrayList<>(Arrays.asList(raw.split(",", -1)));
    }

    private static void removeAll(List<String> slots, String target) {
        for (int i = slots.size() - 1; i >= 0; i--) {
            if (slots.get(i).equals(target)) slots.remove(i);
        }
    }

    private static String join(List<String> slots) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < slots.size(); i++) {
            if (i != 0) joined.append(',');
            joined.append(slots.get(i));
        }
        return joined.toString();
    }

    private static String serializeOwnership(Set<String> owned) {
        List<String> ordered = new ArrayList<>();
        for (String slot : ALLOWED) if (owned.contains(slot)) ordered.add(slot);
        return join(ordered);
    }
}
