import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import java.nio.file.*;

/** Canonical read-only dump with the exact same options as the baseline proof. */
public final class CanonicalDump {
  public static void main(String[] args) throws Exception {
    if (args.length != 2) throw new IllegalArgumentException("INPUT_DEX NEW_OUTPUT_DIR");
    Path input = Path.of(args[0]), output = Path.of(args[1]);
    if (Files.exists(output)) throw new IllegalArgumentException("Use a fresh output directory");
    byte[] bytes = Files.readAllBytes(input);
    int version = Integer.parseInt(new String(bytes, 4, 3, java.nio.charset.StandardCharsets.US_ASCII));
    var dex = DexFileFactory.loadDexFile(input.toFile(), Opcodes.forDexVersion(version));
    BaksmaliOptions options = new BaksmaliOptions();
    options.apiLevel = 23;
    options.debugInfo = true;
    options.parameterRegisters = true;
    options.sequentialLabels = true;
    options.accessorComments = false;
    if (!Baksmali.disassembleDexFile(dex, output.toFile(), 4, options))
      throw new IllegalStateException("Disassembly failed");
    System.out.println("Decoded DEX" + version + " classes=" + dex.getClasses().size());
  }
}
