import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.*;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction3rc;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.rewriter.*;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.nio.file.*;
import java.util.*;

/**
 * Audit round 9: QS tile colours snap after a palette change.
 *
 * classes2: in infinitegrid/TileKt (1 call) and infinitegrid/CommonTileKt (4 calls), every
 *   invoke-static/range {..}, SingleValueAnimationKt->animateColorAsState-euL9pac(J FiniteAnimationSpec String Composer I I)AnimateAsState
 * becomes the same instruction (same format, registers and width) calling
 *   dev/nx1/status/NxQsColorBridge->animateColor(same parameters)AnimateAsState.
 * Exactly 5 instructions change; the canonical diff guard rejects anything else.
 *
 * bridge (classes4): the Java-spellable reference animateColorAsState_euL9pac is renamed to the real JVM name.
 * Input: classes2 of NX SystemUI 0.3.0 (pinned SHA).
 */
public final class NxQsColorRetarget {
    static final String INPUT_SHA = "0aa4121992ad32a5c2eade9a98e57ef9ab8ae53cea909ce11e2163a42bfe1bcb";
    static final String PKG = "Lcom/android/systemui/qs/panels/ui/compose/infinitegrid/";
    static final Map<String,Integer> OWNERS = Map.of(PKG + "TileKt;", 1, PKG + "CommonTileKt;", 4);
    static final String KT = "Landroidx/compose/animation/SingleValueAnimationKt;";
    static final List<String> PARAMS = List.of("J", "Landroidx/compose/animation/core/FiniteAnimationSpec;",
            "Ljava/lang/String;", "Landroidx/compose/runtime/Composer;", "I", "I");
    static final String RET = "Landroidx/compose/animation/core/AnimateAsState;";
    static final String REAL_NAME = "animateColorAsState-euL9pac";
    static final String JAVA_NAME = "animateColorAsState_euL9pac";
    static final String BRIDGE = "Ldev/nx1/status/NxQsColorBridge;";
    static final MethodReference OLD_REF = new ImmutableMethodReference(KT, REAL_NAME, PARAMS, RET);
    static final MethodReference NEW_REF = new ImmutableMethodReference(BRIDGE, "animateColor", PARAMS, RET);
    static final String OLD = KT + "->" + REAL_NAME + "(JLandroidx/compose/animation/core/FiniteAnimationSpec;Ljava/lang/String;Landroidx/compose/runtime/Composer;II)" + RET;
    static final String NEW = BRIDGE + "->animateColor(JLandroidx/compose/animation/core/FiniteAnimationSpec;Ljava/lang/String;Landroidx/compose/runtime/Composer;II)" + RET;

    static String descriptor(MethodReference m) {
        StringBuilder b = new StringBuilder(m.getDefiningClass()).append("->").append(m.getName()).append('(');
        for (CharSequence p : m.getParameterTypes()) b.append(p);
        return b.append(')').append(m.getReturnType()).toString();
    }

    static Instruction replacement(Instruction i) {
        if (!(i instanceof ReferenceInstruction ri) || !(ri.getReference() instanceof MethodReference m)
                || !descriptor(m).equals(OLD)) return null;
        if (i.getOpcode() == Opcode.INVOKE_STATIC_RANGE && i instanceof Instruction3rc r && r.getRegisterCount() == 7)
            return new ImmutableInstruction3rc(Opcode.INVOKE_STATIC_RANGE, r.getStartRegister(), 7, NEW_REF);
        throw new IllegalArgumentException("Unexpected call form: " + i.getOpcode());
    }

    static DexFile rewrite(DexFile input, Map<String,Integer> counts) {
        Set<ClassDef> classes = new LinkedHashSet<>();
        for (ClassDef c : input.getClasses()) {
            if (!OWNERS.containsKey(c.getType())) { classes.add(c); continue; }
            List<Method> direct = new ArrayList<>(), virtual = new ArrayList<>();
            for (Method m : c.getDirectMethods()) direct.add(rewrite(c.getType(), m, counts));
            for (Method m : c.getVirtualMethods()) virtual.add(rewrite(c.getType(), m, counts));
            classes.add(new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
                    c.getSourceFile(), c.getAnnotations(), c.getStaticFields(), c.getInstanceFields(), direct, virtual));
        }
        return new ImmutableDexFile(input.getOpcodes(), classes);
    }

    static Method rewrite(String owner, Method m, Map<String,Integer> counts) {
        MethodImplementation impl = m.getImplementation();
        if (impl == null) return m;
        List<Instruction> out = new ArrayList<>();
        boolean any = false;
        for (Instruction i : impl.getInstructions()) {
            Instruction r = replacement(i);
            if (r != null) { any = true; counts.merge(owner, 1, Integer::sum); }
            out.add(r == null ? i : r);
        }
        if (!any) return m;
        return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(), m.getReturnType(),
                m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(),
                new ImmutableMethodImplementation(impl.getRegisterCount(), out, impl.getTryBlocks(), impl.getDebugItems()));
    }

    /** Renames the bridge's Java-spellable reference to the real Compose JVM name. */
    static DexFile renameBridge(DexFile bridge) {
        DexRewriter rewriter = new DexRewriter(new RewriterModule() {
            @Override public Rewriter<MethodReference> getMethodReferenceRewriter(Rewriters rewriters) {
                return value -> value.getDefiningClass().equals(KT) && value.getName().equals(JAVA_NAME)
                        ? new ImmutableMethodReference(KT, REAL_NAME, value.getParameterTypes(), value.getReturnType()) : value;
            }
        });
        return rewriter.getDexFileRewriter().rewrite(bridge);
    }

    static Map<String,String> canonical(DexFile dex, Path dir) throws Exception {
        BaksmaliOptions o = new BaksmaliOptions();
        o.debugInfo = true; o.accessorComments = false; o.sequentialLabels = true;
        if (!Baksmali.disassembleDexFile(dex, dir.toFile(), 4, o)) throw new IllegalStateException("disassembly failed");
        return DexRoundTrip.tree(dir);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("CLASSES2_DEX BRIDGE_DEX NEW_OUTPUT_DIR");
        Path source = Path.of(args[0]), bridgePath = Path.of(args[1]), out = Path.of(args[2]);
        if (!DexRoundTrip.hash(Files.readAllBytes(source)).equals(INPUT_SHA)) throw new IllegalArgumentException("Pinned input DEX mismatch");
        if (Files.exists(out)) throw new IllegalArgumentException("Use a new output directory");
        Files.createDirectories(out);

        // Bridge: rename, then require exactly one public static NxQsColorBridge.animateColor with the exact ABI.
        DexFile bridge = renameBridge(DexFileFactory.loadDexFile(bridgePath.toFile(), Opcodes.forDexVersion(39)));
        Path bridgeOut = out.resolve("classes4.dex");
        DexPool.writeTo(bridgeOut.toString(), bridge);
        DexFile bridgeRead = DexFileFactory.loadDexFile(bridgeOut.toFile(), Opcodes.forDexVersion(39));
        int abi = 0, javaNames = 0, realCalls = 0;
        for (ClassDef c : bridgeRead.getClasses()) {
            for (Method m : c.getMethods()) {
                if (descriptor(m).equals(NEW) && (m.getAccessFlags() & 9) == 9 && m.getImplementation() != null) abi++;
                if (m.getImplementation() == null) continue;
                for (Instruction i : m.getImplementation().getInstructions())
                    if (i instanceof ReferenceInstruction ri && ri.getReference() instanceof MethodReference r && r.getDefiningClass().equals(KT)) {
                        if (r.getName().equals(JAVA_NAME)) javaNames++;
                        if (descriptor(r).equals(OLD)) realCalls++;
                    }
            }
        }
        if (abi != 1 || javaNames != 0 || realCalls != 1) throw new IllegalStateException("Bridge check failed: abi=" + abi + " java=" + javaNames + " real=" + realCalls);

        DexFile original = DexFileFactory.loadDexFile(source.toFile(), Opcodes.forDexVersion(39));
        Map<String,Integer> counts = new TreeMap<>();
        DexFile changed = rewrite(original, counts);
        if (!counts.equals(new TreeMap<>(OWNERS))) throw new IllegalStateException("Call count mismatch: " + counts);
        Path candidate = out.resolve("classes2.dex");
        DexPool.writeTo(candidate.toString(), changed);
        DexFile reread = DexFileFactory.loadDexFile(candidate.toFile(), Opcodes.forDexVersion(39));
        Map<String,String> a = canonical(original, out.resolve("canonical-before")), b = canonical(reread, out.resolve("canonical-after"));
        if (!a.keySet().equals(b.keySet())) throw new IllegalStateException("Class set changed");
        List<String> diff = new ArrayList<>(), jumbo = new ArrayList<>();
        for (String n : a.keySet()) if (!a.get(n).equals(b.get(n))) diff.add(n);
        // Two new strings push a few strings past index 0xFFFF; DexPool then widens their const-string to
        // const-string/jumbo (same semantics, symbolic labels). Allow exactly that change outside the owners.
        for (String n : new ArrayList<>(diff)) {
            if (OWNERS.keySet().stream().anyMatch(o -> n.equals(o.substring(1, o.length() - 1) + ".smali"))) continue;
            String before = Files.readString(out.resolve("canonical-before").resolve(n));
            String after = Files.readString(out.resolve("canonical-after").resolve(n));
            if (!after.replace("const-string/jumbo ", "const-string ").equals(before.replace("const-string/jumbo ", "const-string ")))
                throw new IllegalStateException("Non-jumbo change in " + n);
            diff.remove(n); jumbo.add(n);
        }
        List<String> expected = new ArrayList<>();
        for (String o : OWNERS.keySet()) expected.add(o.substring(1, o.length() - 1) + ".smali");
        Collections.sort(expected); Collections.sort(diff);
        if (!diff.equals(expected)) throw new IllegalStateException("Unexpected changed classes: " + diff);
        for (String f : expected) {
            String before = Files.readString(out.resolve("canonical-before").resolve(f));
            String after = Files.readString(out.resolve("canonical-after").resolve(f));
            if (!before.replace(OLD, NEW).equals(after)) throw new IllegalStateException("Changes exceed the call allowlist in " + f);
        }
        String report = "source_sha256=" + INPUT_SHA + "\noutput_sha256=" + DexRoundTrip.hash(Files.readAllBytes(candidate))
                + "\nbridge_in_sha256=" + DexRoundTrip.hash(Files.readAllBytes(bridgePath))
                + "\nbridge_out_sha256=" + DexRoundTrip.hash(Files.readAllBytes(bridgeOut))
                + "\ncounts_before=" + DexRoundTrip.stats(original) + "\ncounts_after=" + DexRoundTrip.stats(reread)
                + "\nchanged_classes=" + diff + "\njumbo_only_classes=" + jumbo + "\nchanged_calls=" + counts + "\nold=" + OLD + "\nnew=" + NEW + "\n";
        Files.writeString(out.resolve("retarget-audit.txt"), report);
        System.out.println(report);
    }
}
