import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction21c;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.immutable.*;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.nio.file.*;
import java.util.*;

/**
 * NX OS 1.2: the flashlight QS tile does nothing on the NX1.
 *
 * Android 17's FlashlightTileUserActionInteractor acts on a Click only for torches with strength levels
 * (FlashlightModel$Available$Level: turn on + slider dialog). The NX1 torch is on/off (Binary, maxLevel=1),
 * which only a ToggleClick handles. In FlashlightTileWithLevel.handleClick(Expandable):
 *   new-instance v0, QSTileUserAction$Click          ->  QSTileUserAction$ToggleClick
 *   invoke-direct {v0, p1}, Click-><init>(Expandable) ->  ToggleClick-><init>(Expandable)
 * Both classes are final, implement QSTileUserAction and have the same constructor. Same formats and registers.
 * Input: classes2 of NX SystemUI 0.3.1 (pinned SHA).
 */
public final class NxFlashlightClickRetarget {
    static final String INPUT_SHA = "c4ab26754f9ecd645e230b2d1d14a31189751846a165767c9081e9b8f915d064";
    static final String OWNER = "Lcom/android/systemui/qs/tiles/FlashlightTileWithLevel;";
    static final String METHOD = "handleClick";
    static final String M = "Lcom/android/systemui/qs/tiles/base/shared/model/QSTileUserAction$";
    static final String CLICK = M + "Click;", TOGGLE = M + "ToggleClick;";
    static final String EXPANDABLE = "Lcom/android/systemui/animation/Expandable;";

    static Instruction replacement(Instruction i, int[] found) {
        if (i.getOpcode() == Opcode.NEW_INSTANCE && i instanceof Instruction21c n
                && n.getReference() instanceof TypeReference t && t.getType().equals(CLICK)) {
            found[0]++;
            return new ImmutableInstruction21c(Opcode.NEW_INSTANCE, n.getRegisterA(), new ImmutableTypeReference(TOGGLE));
        }
        if (i.getOpcode() == Opcode.INVOKE_DIRECT && i instanceof Instruction35c c
                && c.getReference() instanceof MethodReference m && m.getDefiningClass().equals(CLICK) && m.getName().equals("<init>")) {
            if (c.getRegisterCount() != 2 || !m.getParameterTypes().stream().map(CharSequence::toString).toList().equals(List.of(EXPANDABLE)))
                throw new IllegalArgumentException("Unexpected constructor call");
            found[1]++;
            return new ImmutableInstruction35c(Opcode.INVOKE_DIRECT, 2, c.getRegisterC(), c.getRegisterD(), 0, 0, 0,
                    new ImmutableMethodReference(TOGGLE, "<init>", List.of(EXPANDABLE), "V"));
        }
        return null;
    }

    static DexFile rewrite(DexFile input, int[] found) {
        Set<ClassDef> classes = new LinkedHashSet<>();
        for (ClassDef c : input.getClasses()) {
            if (!c.getType().equals(OWNER)) { classes.add(c); continue; }
            List<Method> direct = new ArrayList<>(), virtual = new ArrayList<>();
            for (Method m : c.getDirectMethods()) direct.add(m);
            for (Method m : c.getVirtualMethods()) virtual.add(m.getName().equals(METHOD) ? rewrite(m, found) : m);
            classes.add(new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
                    c.getSourceFile(), c.getAnnotations(), c.getStaticFields(), c.getInstanceFields(), direct, virtual));
        }
        return new ImmutableDexFile(input.getOpcodes(), classes);
    }

    static Method rewrite(Method m, int[] found) {
        MethodImplementation impl = m.getImplementation();
        List<Instruction> out = new ArrayList<>();
        for (Instruction i : impl.getInstructions()) { Instruction r = replacement(i, found); out.add(r == null ? i : r); }
        return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(), m.getReturnType(),
                m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(),
                new ImmutableMethodImplementation(impl.getRegisterCount(), out, impl.getTryBlocks(), impl.getDebugItems()));
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("CLASSES2_DEX NEW_OUTPUT_DIR");
        Path source = Path.of(args[0]), out = Path.of(args[1]);
        if (!DexRoundTrip.hash(Files.readAllBytes(source)).equals(INPUT_SHA)) throw new IllegalArgumentException("Pinned input DEX mismatch");
        if (Files.exists(out)) throw new IllegalArgumentException("Use a new output directory");
        Files.createDirectories(out);
        DexFile original = DexFileFactory.loadDexFile(source.toFile(), Opcodes.forDexVersion(39));
        int[] found = {0, 0};
        DexFile changed = rewrite(original, found);
        if (found[0] != 1 || found[1] != 1) throw new IllegalStateException("Expected one new-instance and one <init>: " + Arrays.toString(found));
        Path candidate = out.resolve("classes2.dex");
        DexPool.writeTo(candidate.toString(), changed);
        DexFile reread = DexFileFactory.loadDexFile(candidate.toFile(), Opcodes.forDexVersion(39));
        BaksmaliOptions o = new BaksmaliOptions();
        o.debugInfo = true; o.accessorComments = false; o.sequentialLabels = true;
        Path before = out.resolve("canonical-before"), after = out.resolve("canonical-after");
        if (!Baksmali.disassembleDexFile(original, before.toFile(), 4, o) || !Baksmali.disassembleDexFile(reread, after.toFile(), 4, o))
            throw new IllegalStateException("disassembly failed");
        Map<String,String> a = DexRoundTrip.tree(before), b = DexRoundTrip.tree(after);
        if (!a.keySet().equals(b.keySet())) throw new IllegalStateException("Class set changed");
        List<String> diff = new ArrayList<>();
        for (String n : a.keySet()) if (!a.get(n).equals(b.get(n))) diff.add(n);
        String file = OWNER.substring(1, OWNER.length() - 1) + ".smali";
        if (!diff.equals(List.of(file))) throw new IllegalStateException("Unexpected changed classes: " + diff);
        String oldText = Files.readString(before.resolve(file)), newText = Files.readString(after.resolve(file));
        if (!oldText.replace(CLICK, TOGGLE).equals(newText)) throw new IllegalStateException("Changes exceed the allowlist");
        String report = "source_sha256=" + INPUT_SHA + "\noutput_sha256=" + DexRoundTrip.hash(Files.readAllBytes(candidate))
                + "\ncounts_before=" + DexRoundTrip.stats(original) + "\ncounts_after=" + DexRoundTrip.stats(reread)
                + "\nchanged_classes=" + diff + "\nold=" + CLICK + "\nnew=" + TOGGLE + "\n";
        Files.writeString(out.resolve("retarget-audit.txt"), report);
        System.out.println(report);
    }
}
