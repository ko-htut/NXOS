import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.*;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.nio.file.*;
import java.util.*;

/** Host-only exact one-reference edit. No APK assembly or device operations. */
public final class ExactBatteryInvokeRetarget {
    static final String INPUT_SHA = "ac9ae2cc6498ad362afa74adfce374e1287c1005b7b28f39e90352cd7476f006";
    static final String OWNER = "Lcom/android/systemui/statusbar/pipeline/shared/ui/composable/StatusBarRootKt;";
    static final String PROVIDER = "Lcom/android/systemui/dagger/DaggerReferenceGlobalRootComponent$ReferenceSysUIComponentImpl$SwitchingProvider$98;";
    static final String BATTERY = "Lcom/android/systemui/statusbar/pipeline/battery/ui/viewmodel/BatteryViewModel;";
    static final String MODIFIER = "Landroidx/compose/ui/Modifier;";
    static final String COMPOSER = "Landroidx/compose/runtime/Composer;";
    static final String CALLER = OWNER + "->SystemStatusIconsContainer(" + PROVIDER
            + "Lcom/android/systemui/statusbar/phone/domain/interactor/IsAreaDark;"
            + "Lcom/android/systemui/statusbar/systemstatusicons/domain/interactor/SystemStatusIconBlocklistInteractor;"
            + BATTERY + MODIFIER + COMPOSER + "I)V";
    static final String OLD_OWNER = "Lcom/android/systemui/statusbar/pipeline/battery/ui/composable/UnifiedBatteryKt;";
    static final String NEW_OWNER = "Ldev/nx1/status/NxComposeBridge;";
    static final String PARAMS = "(" + BATTERY + "Lkotlin/jvm/functions/Function0;" + MODIFIER + COMPOSER + "I)V";
    static final String OLD = OLD_OWNER + "->UnifiedBattery" + PARAMS;
    static final String NEW = NEW_OWNER + "->UnifiedBattery" + PARAMS;

    static String descriptor(MethodReference m) {
        StringBuilder b = new StringBuilder(m.getDefiningClass()).append("->").append(m.getName()).append('(');
        for (CharSequence p : m.getParameterTypes()) b.append(p);
        return b.append(')').append(m.getReturnType()).toString();
    }

    static Instruction replacement(Instruction i, int address, boolean apply) {
        if (!(i instanceof ReferenceInstruction ri) || !(ri.getReference() instanceof MethodReference m)
                || !descriptor(m).equals(OLD)) return null;
        if (address != 0x168 || i.getOpcode() != Opcode.INVOKE_STATIC || !(i instanceof Instruction35c invoke)
                || invoke.getRegisterCount() != 5 || invoke.getRegisterC() != 8 || invoke.getRegisterD() != 4
                || invoke.getRegisterE() != 2 || invoke.getRegisterF() != 5 || invoke.getRegisterG() != 3
                || i.getCodeUnits() != 3) throw new IllegalArgumentException("Exact instruction contract mismatch");
        if (!apply) return i;
        List<String> params = new ArrayList<>();
        for (CharSequence p : m.getParameterTypes()) params.add(p.toString());
        return new ImmutableInstruction35c(i.getOpcode(), 5, 8, 4, 2, 5, 3,
                new ImmutableMethodReference(NEW_OWNER, m.getName(), params, m.getReturnType()));
    }

    static Method rewrite(Method m, boolean apply, int[] found) {
        if (!descriptor(m).equals(CALLER)) return m;
        MethodImplementation impl = m.getImplementation();
        if (impl == null || (m.getAccessFlags() & 8) == 0) throw new IllegalArgumentException("Caller must be concrete/static");
        List<Instruction> instructions = new ArrayList<>();
        int address = 0;
        for (Instruction i : impl.getInstructions()) {
            Instruction changed = replacement(i, address, apply);
            if (changed != null) found[0]++;
            instructions.add(changed == null ? i : changed);
            address += i.getCodeUnits();
        }
        if (!apply) return m;
        MethodImplementation changed = new ImmutableMethodImplementation(impl.getRegisterCount(), instructions,
                impl.getTryBlocks(), impl.getDebugItems());
        return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(), m.getReturnType(),
                m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), changed);
    }

    static DexFile rewrite(DexFile input, boolean apply) {
        Set<ClassDef> classes = new LinkedHashSet<>();
        int[] found = {0};
        for (ClassDef c : input.getClasses()) {
            if (!c.getType().equals(OWNER)) { classes.add(c); continue; }
            List<Method> direct = new ArrayList<>(), virtual = new ArrayList<>();
            for (Method m : c.getDirectMethods()) direct.add(rewrite(m, apply, found));
            for (Method m : c.getVirtualMethods()) virtual.add(rewrite(m, apply, found));
            classes.add(new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
                    c.getSourceFile(), c.getAnnotations(), c.getStaticFields(), c.getInstanceFields(), direct, virtual));
        }
        if (found[0] != 1) throw new IllegalArgumentException("Expected exactly one matching caller/invoke, found " + found[0]);
        return new ImmutableDexFile(input.getOpcodes(), classes);
    }

    static void verifyBridge(Path path, String expectedSha) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        if (!DexRoundTrip.hash(bytes).equals(expectedSha)) throw new IllegalArgumentException("Explicit bridge DEX SHA mismatch");
        int version = Integer.parseInt(new String(bytes, 4, 3, java.nio.charset.StandardCharsets.US_ASCII));
        DexFile bridge = DexFileFactory.loadDexFile(path.toFile(), Opcodes.forDexVersion(version));
        int found = 0;
        for (ClassDef c : bridge.getClasses()) if (c.getType().equals(NEW_OWNER)) {
            if ((c.getAccessFlags() & 1) == 0) throw new IllegalArgumentException("Bridge class must be public");
            for (Method m : c.getMethods()) if (descriptor(m).equals(NEW)) {
                if ((m.getAccessFlags() & 9) != 9 || (m.getAccessFlags() & 0x500) != 0 || m.getImplementation() == null)
                    throw new IllegalArgumentException("Bridge ABI must be concrete public/static");
                found++;
            }
        }
        if (found != 1) throw new IllegalArgumentException("Expected one exact typed bridge method");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1 && !(args.length == 5 && args[1].equals("--apply")))
            throw new IllegalArgumentException("INPUT_DEX [--apply BRIDGE_DEX BRIDGE_SHA256 NEW_OUTPUT_DIR]");
        Path source = Path.of(args[0]);
        if (!DexRoundTrip.hash(Files.readAllBytes(source)).equals(INPUT_SHA)) throw new IllegalArgumentException("Pinned original DEX mismatch");
        DexFile original = DexFileFactory.loadDexFile(source.toFile(), Opcodes.forDexVersion(39));
        rewrite(original, false);
        System.out.println("INSPECT PASS: exactly one static35c invoke at0x168, registers8,4,2,5,3; " + CALLER);
        if (args.length == 1) return;  // Default is inspection only: no feature patch or output DEX.
        Path bridge = Path.of(args[2]);
        verifyBridge(bridge, args[3]);
        Path out = Path.of(args[4]);
        if (Files.exists(out)) throw new IllegalArgumentException("Use a new output directory");
        Files.createDirectories(out);
        DexFile changed = rewrite(original, true);
        if (!DexRoundTrip.stats(original).equals(DexRoundTrip.stats(changed))) throw new IllegalStateException("Pre-write structural counts changed");
        Path candidate = out.resolve("classes2.candidate.dex");
        DexPool.writeTo(candidate.toString(), changed);
        DexFile reread = DexFileFactory.loadDexFile(candidate.toFile(), Opcodes.forDexVersion(39));
        if (!DexRoundTrip.stats(original).equals(DexRoundTrip.stats(reread))) throw new IllegalStateException("Post-write structural counts changed");
        BaksmaliOptions options = new BaksmaliOptions();
        options.debugInfo = true; options.accessorComments = false; options.sequentialLabels = true;
        Path before = out.resolve("canonical-before"), after = out.resolve("canonical-after");
        if (!Baksmali.disassembleDexFile(original, before.toFile(), 4, options)
                || !Baksmali.disassembleDexFile(reread, after.toFile(), 4, options)) throw new IllegalStateException("Canonical disassembly failed");
        Map<String,String> a = DexRoundTrip.tree(before), b = DexRoundTrip.tree(after);
        if (!a.keySet().equals(b.keySet())) throw new IllegalStateException("Class file set changed");
        List<String> differences = new ArrayList<>();
        for (String name : a.keySet()) if (!a.get(name).equals(b.get(name))) differences.add(name);
        String expectedFile = OWNER.substring(1, OWNER.length()-1) + ".smali";
        if (!differences.equals(List.of(expectedFile))) throw new IllegalStateException("Unexpected changed classes: " + differences);
        String oldText = Files.readString(before.resolve(expectedFile));
        String newText = Files.readString(after.resolve(expectedFile));
        if (oldText.split(java.util.regex.Pattern.quote(OLD), -1).length != 2
                || !oldText.replace(OLD, NEW).equals(newText)) throw new IllegalStateException("Changes exceed the exact one-reference allowlist");
        if (!DexRoundTrip.hash(Files.readAllBytes(source)).equals(INPUT_SHA)
                || !DexRoundTrip.hash(Files.readAllBytes(bridge)).equals(args[3])) throw new IllegalStateException("Input changed during audit");
        String report = "source_sha256=" + INPUT_SHA + "\noutput_sha256=" + DexRoundTrip.hash(Files.readAllBytes(candidate))
                + "\nbridge_sha256=" + args[3] + "\ncounts=" + DexRoundTrip.stats(reread)
                + "\ncanonical_classes=" + a.size() + "\nchanged_classes=" + differences
                + "\nexact_one_reference_only=true\nold=" + OLD + "\nnew=" + NEW
                + "\nregisters_opcodes_instruction_lengths_tries_debug_preserved=true\n"
                + "apk_modified=false\ndevice_operations=false\nruntime_tested=false\n";
        Files.writeString(out.resolve("retarget-audit.txt"), report);
        System.out.println(report);
    }
}
