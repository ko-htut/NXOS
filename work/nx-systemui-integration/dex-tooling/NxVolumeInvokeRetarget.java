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

/**
 * C5: host-only exact one-instruction edit, same audit model as ExactBatteryInvokeRetarget.
 *
 * In VolumeDialogSettingsButtonViewBinder$bind$4.onClick(View), at 0x000b:
 *   invoke-virtual {v0, v1, v2}, VolumePanelGlobalStateInteractor->setVisible(Z, Source)V
 * becomes
 *   invoke-static  {v0, v1, v2}, dev/nx1/status/NxVolumeBridge->setVisible(Interactor, Z, Source)V
 * Same 35c format, width 3 and registers; the receiver becomes the first argument.
 * Input: the battery-retargeted classes2 of NX SystemUI 0.2.x (pinned SHA).
 */
public final class NxVolumeInvokeRetarget {
    static final String INPUT_SHA = "4790fd861b2f3d874bb6c028598dc2a86adea65fb308c3c2b2a36ca1f8402fa4";
    static final String OWNER = "Lcom/android/systemui/volume/dialog/settings/ui/binder/VolumeDialogSettingsButtonViewBinder$bind$4;";
    static final String CALLER = OWNER + "->onClick(Landroid/view/View;)V";
    static final String INTERACTOR = "Lcom/android/systemui/volume/panel/domain/interactor/VolumePanelGlobalStateInteractor;";
    static final String SOURCE = "Lcom/android/systemui/volume/panel/shared/model/VolumePanelGlobalStateChangedSource;";
    static final String OLD = INTERACTOR + "->setVisible(Z" + SOURCE + ")V";
    static final String NEW_OWNER = "Ldev/nx1/status/NxVolumeBridge;";
    static final String NEW = NEW_OWNER + "->setVisible(" + INTERACTOR + "Z" + SOURCE + ")V";

    static String descriptor(MethodReference m) {
        StringBuilder b = new StringBuilder(m.getDefiningClass()).append("->").append(m.getName()).append('(');
        for (CharSequence p : m.getParameterTypes()) b.append(p);
        return b.append(')').append(m.getReturnType()).toString();
    }

    static Instruction replacement(Instruction i, int address, boolean apply) {
        if (!(i instanceof ReferenceInstruction ri) || !(ri.getReference() instanceof MethodReference m)
                || !descriptor(m).equals(OLD)) return null;
        if (address != 0x0b || i.getOpcode() != Opcode.INVOKE_VIRTUAL || !(i instanceof Instruction35c invoke)
                || invoke.getRegisterCount() != 3 || invoke.getRegisterC() != 0 || invoke.getRegisterD() != 1
                || invoke.getRegisterE() != 2 || i.getCodeUnits() != 3)
            throw new IllegalArgumentException("Exact instruction contract mismatch");
        if (!apply) return i;
        return new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 3, 0, 1, 2, 0, 0,
                new ImmutableMethodReference(NEW_OWNER, "setVisible", List.of(INTERACTOR, "Z", SOURCE), "V"));
    }

    static Method rewrite(Method m, boolean apply, int[] found) {
        if (!descriptor(m).equals(CALLER)) return m;
        MethodImplementation impl = m.getImplementation();
        if (impl == null) throw new IllegalArgumentException("Caller must be concrete");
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
                if ((m.getAccessFlags() & 9) != 9 || m.getImplementation() == null)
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
        if (!DexRoundTrip.hash(Files.readAllBytes(source)).equals(INPUT_SHA)) throw new IllegalArgumentException("Pinned input DEX mismatch");
        DexFile original = DexFileFactory.loadDexFile(source.toFile(), Opcodes.forDexVersion(39));
        rewrite(original, false);
        System.out.println("INSPECT PASS: exactly one virtual35c invoke at 0x0b, registers 0,1,2; " + CALLER);
        if (args.length == 1) return;
        Path bridge = Path.of(args[2]);
        verifyBridge(bridge, args[3]);
        Path out = Path.of(args[4]);
        if (Files.exists(out)) throw new IllegalArgumentException("Use a new output directory");
        Files.createDirectories(out);
        DexFile changed = rewrite(original, true);
        Path candidate = out.resolve("classes2.candidate.dex");
        DexPool.writeTo(candidate.toString(), changed);
        DexFile reread = DexFileFactory.loadDexFile(candidate.toFile(), Opcodes.forDexVersion(39));
        // One new method reference and one new type are expected (the bridge); everything else must match.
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
        String oldLine = "invoke-virtual {v0, v1, v2}, " + OLD;
        String newLine = "invoke-static {v0, v1, v2}, " + NEW;
        if (oldText.split(java.util.regex.Pattern.quote(oldLine), -1).length != 2
                || !oldText.replace(oldLine, newLine).equals(newText)) throw new IllegalStateException("Changes exceed the exact one-instruction allowlist");
        String report = "source_sha256=" + INPUT_SHA + "\noutput_sha256=" + DexRoundTrip.hash(Files.readAllBytes(candidate))
                + "\nbridge_sha256=" + args[3] + "\ncounts_before=" + DexRoundTrip.stats(original)
                + "\ncounts_after=" + DexRoundTrip.stats(reread)
                + "\ncanonical_classes=" + a.size() + "\nchanged_classes=" + differences
                + "\nold=" + oldLine + "\nnew=" + newLine + "\n";
        Files.writeString(out.resolve("retarget-audit.txt"), report);
        System.out.println(report);
    }
}
