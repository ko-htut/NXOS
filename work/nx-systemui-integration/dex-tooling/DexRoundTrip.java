import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;

/** Unchanged host-only rewrite/disassembly proof. Does not modify or create an APK. */
public final class DexRoundTrip {
  static final String APK_SHA = "8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789";

  static String hash(byte[] data) throws Exception {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
  }

  static Map<String, Long> stats(DexFile file) {
    Map<String, Long> s = new TreeMap<>();
    String[] keys = {"classes", "fields", "methods", "implementations", "registers", "instructions",
        "code_units", "try_blocks", "handlers", "debug_items", "annotations"};
    for (String key : keys) s.put(key, 0L);
    for (ClassDef c : file.getClasses()) {
      add(s,"classes",1); add(s,"annotations",c.getAnnotations().size());
      for (Field f : c.getFields()) { add(s,"fields",1); add(s,"annotations",f.getAnnotations().size()); }
      for (Method m : c.getMethods()) {
        add(s,"methods",1); add(s,"annotations",m.getAnnotations().size());
        for (MethodParameter p : m.getParameters()) add(s,"annotations",p.getAnnotations().size());
        MethodImplementation impl = m.getImplementation();
        if (impl == null) continue;
        add(s,"implementations",1); add(s,"registers",impl.getRegisterCount());
        for (Instruction i : impl.getInstructions()) { add(s,"instructions",1); add(s,"code_units",i.getCodeUnits()); }
        for (TryBlock<? extends ExceptionHandler> t : impl.getTryBlocks()) {
          add(s,"try_blocks",1); add(s,"handlers",t.getExceptionHandlers().size());
        }
        for (Object d : impl.getDebugItems()) add(s,"debug_items",1);
      }
    }
    return s;
  }

  static void add(Map<String,Long> s,String key,long n) { s.put(key,s.get(key)+n); }

  static Map<String,String> tree(Path path) throws Exception {
    Map<String,String> map = new TreeMap<>();
    try (var files = Files.walk(path)) {
      for (Path file : files.filter(Files::isRegularFile).toList())
        map.put(path.relativize(file).toString(), hash(Files.readAllBytes(file)));
    }
    return map;
  }

  public static void main(String[] args) throws Exception {
    if (args.length < 2 || args.length > 3) throw new IllegalArgumentException("APK OUTPUT_DIR [classesN.dex]");
    Path apk = Path.of(args[0]), out = Path.of(args[1]);
    if (!hash(Files.readAllBytes(apk)).equals(APK_SHA)) throw new IllegalArgumentException("Pinned APK mismatch");
    Files.createDirectories(out);
    List<String> names = args.length == 3 ? List.of(args[2]) : List.of("classes.dex","classes2.dex","classes3.dex");
    try (ZipFile zip = new ZipFile(apk.toFile())) {
      for (String name : names) {
        if (!List.of("classes.dex","classes2.dex","classes3.dex").contains(name)) throw new IllegalArgumentException("DEX allowlist");
        Path dir = out.resolve(name); Files.createDirectories(dir);
        Path source = dir.resolve("source.dex"), rewritten = dir.resolve("rewritten.dex");
        if (Files.exists(source) || Files.exists(rewritten)) throw new IllegalArgumentException("Use fresh output directory");
        byte[] raw = zip.getInputStream(zip.getEntry(name)).readAllBytes(); Files.write(source,raw);
        if (!Arrays.equals(Arrays.copyOf(raw,8), new byte[]{'d','e','x','\n','0','3','9',0})) throw new IllegalArgumentException("Expected DEX039");
        DexFile before = DexFileFactory.loadDexFile(source.toFile(),Opcodes.forDexVersion(39));
        Map<String,Long> first = stats(before);
        DexPool.writeTo(rewritten.toString(), before);
        DexFile after = DexFileFactory.loadDexFile(rewritten.toFile(),Opcodes.forDexVersion(39));
        Map<String,Long> second = stats(after);
        if (!first.equals(second)) throw new IllegalStateException("Round-trip counts differ: "+first+" vs "+second);
        BaksmaliOptions options = new BaksmaliOptions();
        options.apiLevel=28; options.debugInfo=true; options.parameterRegisters=true;
        options.sequentialLabels=true; options.accessorComments=false;
        Path originalText=dir.resolve("original-smali"), rewrittenText=dir.resolve("rewritten-smali");
        if (!Baksmali.disassembleDexFile(before,originalText.toFile(),4,options)
            || !Baksmali.disassembleDexFile(after,rewrittenText.toFile(),4,options))
          throw new IllegalStateException("Canonical disassembly failed");
        Map<String,String> a=tree(originalText), b=tree(rewrittenText);
        Set<String> changed=new TreeSet<>(); changed.addAll(a.keySet()); changed.addAll(b.keySet());
        changed.removeIf(k -> Objects.equals(a.get(k),b.get(k)));
        StringBuilder report=new StringBuilder();
        report.append("source_sha256=").append(hash(raw)).append('\n');
        report.append("rewritten_sha256=").append(hash(Files.readAllBytes(rewritten))).append('\n');
        report.append("counts=").append(first).append('\n');
        report.append("canonical_smali_files=").append(a.size()).append('\n');
        report.append("changed_smali_files=").append(changed.size()).append('\n');
        report.append("changed_paths=").append(changed).append('\n');
        Files.writeString(dir.resolve("roundtrip-result.txt"),report.toString());
        System.out.println(name+" "+report.toString().replace('\n',' '));
        if (!changed.isEmpty()) throw new IllegalStateException("Canonical semantics differ; inspect report");
      }
    }
    if (!hash(Files.readAllBytes(apk)).equals(APK_SHA)) throw new IllegalStateException("Source changed during proof");
  }
}
