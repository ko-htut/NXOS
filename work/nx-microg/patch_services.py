#!/usr/bin/env python3
"""NX OS microG support: restricted signature spoofing patched into the GSI's services.jar.

  python3 -I patch_services.py --gms-apk ../../firmware/microg/com.google.android.gms-252432036.apk --out out

What it does (every step is checked, nothing is assumed):
  1. dumps /system/framework/services.jar from the GSI system.img (debugfs, read-only);
  2. baksmali's the dex holding com.android.server.pm.ComputerEngine;
  3. inserts one call before each of the two non-null `return-object` of generatePackageInfo():
         pi = NxSigSpoof.apply(pi, flags)
     (anchors must match exactly once, or it stops);
  4. smali's it back, baksmali's the result again and diffs the whole dex against the original:
     only ComputerEngine.smali may differ, and only by the inserted lines;
  5. compiles NxSigSpoof (Google cert + microG cert hash read from the microG APK itself) into a new classesN.dex;
  6. writes services.jar (dex stored + zipaligned like the original) and a receipt.

The build script then puts services.jar into the system image and deletes the stale services.{odex,vdex,art}.
"""
import argparse
import difflib
import hashlib
import json
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
WORK = HERE.parent
GSI = WORK / "dsu-android17/system.img"
DEBUGFS = "/opt/homebrew/opt/e2fsprogs/sbin/debugfs"
SDK = Path.home() / "Library/Android/sdk"
BT = SDK / "build-tools/36.1.0"
ANDROID_JAR = SDK / "platforms/android-36/android.jar"
LIB = WORK / "nx-systemui-integration/dex-tooling/lib"      # pinned Google smali 3.0.10 (see its provenance json)
TOOLS = WORK / "nx-camera/china-camera-port/tools"           # smali assembler + antlr (download-provenance.json)
CP = ":".join([str(LIB / j) for j in ("smali-baksmali-3.0.10.jar", "smali-util-3.0.10.jar", "smali-dexlib2-3.0.10.jar",
                                      "guava-31.1-android.jar", "jcommander-1.85.jar", "jsr305-3.0.2.jar")]
              + [str(TOOLS / j) for j in ("smali-3.0.10.jar", "antlr-3.5.2.jar", "antlr-runtime-3.5.2.jar",
                                          "stringtemplate-3.2.1.jar")])
TARGET = "Lcom/android/server/pm/ComputerEngine;"
API = 36
SMALI_API = 28            # smali 3.0.10 maps API->dex version only up to 28 (dex 039 = the GSI's own version)

HOOK = ("    invoke-static {{{pi}, {lo}, {hi}}}, Lcom/android/server/pm/NxSigSpoof;->apply"
        "(Landroid/content/pm/PackageInfo;J)Landroid/content/pm/PackageInfo;\n\n"
        "    move-result-object {pi}\n\n")


def run(*a, **kw):
    p = subprocess.run([str(x) for x in a], capture_output=True, text=True, **kw)
    if p.returncode:
        raise SystemExit(f"FAILED: {' '.join(map(str, a))}\n{p.stdout}\n{p.stderr}")
    return p.stdout


def sha(p):
    return hashlib.sha256(Path(p).read_bytes()).hexdigest()


def baksmali(dex, out):
    shutil.rmtree(out, ignore_errors=True)
    run("java", "-cp", CP, "com.android.tools.smali.baksmali.Main", "d", "-a", SMALI_API, dex, "-o", out)


LABEL = re.compile(r":(cond|goto|try_start|try_end|catch|catchall|pswitch|pswitch_data|sswitch|sswitch_data|array)_[0-9a-f]+\b")


def canon(text):
    """Smali text with offset-based label names renumbered by first use within each method, and redundant
    default initial values of static fields dropped (smali omits trailing default encoded values; the runtime
    default is the same null/false/0)."""
    def relabel(chunk):
        names = {}
        return LABEL.sub(lambda m: names.setdefault(m.group(0), f":{m.group(1)}_L{len(names)}"), chunk)
    text = "\n.method ".join(relabel(c) for c in text.split("\n.method "))
    return re.sub(r"^(\.field [^\n]*?) = (null|false|0x0|0x0L|0x0t|0x0s|0.0f|0.0)$", r"\1", text, flags=re.M)


def compare_trees(orig, check, expected):
    """Every class must re-disassemble identically (canonically) to the original, except `expected` files,
    which must equal the given patched text. Returns the list of mismatching relative paths."""
    a = {str(f.relative_to(orig)) for f in orig.rglob("*.smali")}
    b = {str(f.relative_to(check)) for f in check.rglob("*.smali")}
    bad = sorted(a ^ b)
    for rel in sorted(a & b):
        want = expected.get(rel, (orig / rel).read_text())
        if canon((check / rel).read_text()) != canon(want):
            bad.append(rel)
    return bad


def patch_method(text):
    """Inserts the hook before both non-null returns of generatePackageInfo(PackageStateInternal, long, int)."""
    sig = ".method public final generatePackageInfo(Lcom/android/server/pm/pkg/PackageStateInternal;JI)Landroid/content/pm/PackageInfo;\n"
    assert text.count(sig) == 1, "generatePackageInfo signature not found exactly once"
    start = text.index(sig)
    end = text.index(".end method\n", start) + len(".end method\n")
    body = text[start:end]
    assert "    .registers 19\n" in body, "unexpected register count (method changed in this GSI?)"
    # p2:p3 = flags (long) is v16:v17 here (19 regs, 5 param words) -> copy to a free low pair before the call.
    # Path 1 (installed package): result in v1, only v1 live after :cond_c9.
    a1 = "    :cond_c9\n    return-object v1\n"
    # Path 2 (uninstalled, data kept): result in v0, v1/v2 free after setArchiveTimeMillis / :cond_175.
    a2 = "    :cond_175\n    return-object v0\n"
    assert body.count(a1) == 1 and body.count(a2) == 1, "return anchors not found exactly once"
    assert body.count("return-object v1\n") == 1 and body.count("return-object v0\n") == 1
    new = body.replace(a1, "    :cond_c9\n    move-wide/from16 v2, p2\n\n" + HOOK.format(pi="v1", lo="v2", hi="v3")
                       + "    return-object v1\n")
    new = new.replace(a2, "    :cond_175\n    move-wide/from16 v1, p2\n\n" + HOOK.format(pi="v0", lo="v1", hi="v2")
                      + "    return-object v0\n")
    return text[:start] + new + text[end:], body, new


def apk_certs(apk):
    """(Google cert hex from microG's fake_signature string, sha256 of microG's own signing cert)."""
    res = run(BT / "aapt2", "dump", "resources", apk)
    m = re.search(r'string/fake_signature[^\n]*\n(?:[^\n]*\n)*?\s*\(\) "([0-9a-fA-F]+)"', res)
    if not m:
        m = re.search(r'string/fake_signature[\s\S]{0,400}?"([0-9a-fA-F]{200,})"', res)
    assert m, "fake_signature not found in the microG APK"
    google = m.group(1).lower()
    certs = run(BT / "apksigner", "verify", "--print-certs", apk)
    digests = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", certs)
    assert len(set(digests)) == 1, f"expected exactly one microG signer, got {digests}"
    return google, digests[0]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--gsi", type=Path, default=GSI)
    ap.add_argument("--gms-apk", type=Path, required=True)
    ap.add_argument("--out", type=Path, default=HERE / "out")
    a = ap.parse_args()
    out = a.out.resolve()
    shutil.rmtree(out, ignore_errors=True)
    (out / "tmp").mkdir(parents=True)
    tmp = out / "tmp"

    src = tmp / "services.orig.jar"
    # debugfs splits its -R command on spaces: dump to a bare name in cwd (the project path has spaces).
    run(DEBUGFS, "-R", f"dump /system/framework/services.jar {src.name}", a.gsi.resolve(), cwd=tmp)
    zin = zipfile.ZipFile(src)
    dexes = sorted(n for n in zin.namelist() if re.fullmatch(r"classes\d*\.dex", n))
    host = next(n for n in dexes if TARGET[1:-1].encode() in zin.read(n))
    print(f"services.jar {sha(src)[:12]}: {dexes}, {TARGET} in {host}", flush=True)
    (tmp / host).write_bytes(zin.read(host))

    print("baksmali original…", flush=True)
    baksmali(tmp / host, tmp / "orig")
    shutil.copytree(tmp / "orig", tmp / "patched")
    ce = tmp / "patched/com/android/server/pm/ComputerEngine.smali"
    text, old_body, new_body = patch_method(ce.read_text())
    ce.write_text(text)

    print("smali patched…", flush=True)
    new_dex = tmp / ("new-" + host)
    run("java", "-cp", CP, "com.android.tools.smali.smali.Main", "a", "-a", SMALI_API, tmp / "patched", "-o", new_dex)
    print("round-trip check…", flush=True)
    baksmali(new_dex, tmp / "check")
    bad = compare_trees(tmp / "orig", tmp / "check", {"com/android/server/pm/ComputerEngine.smali": text})
    assert not bad, f"unexpected dex changes: {bad[:10]}"
    udiff = "".join(difflib.unified_diff(old_body.splitlines(True), new_body.splitlines(True), "orig", "patched"))
    added = [l for l in udiff.splitlines() if l.startswith("+") and not l.startswith("+++")]
    removed = [l for l in udiff.splitlines() if l.startswith("-") and not l.startswith("---")]
    assert not removed and len([l for l in added if l.strip("+ ")]) == 6, udiff

    google, microg = apk_certs(a.gms_apk)
    gder = bytes.fromhex(google)
    subj = subprocess.run(
        ["openssl", "x509", "-inform", "der", "-noout", "-subject", "-fingerprint", "-sha1"],
        input=gder, capture_output=True).stdout.decode()
    print("spoofed cert:", " ".join(subj.split()), flush=True)
    assert "38:91:8A:45:3D:07:19:93:54:F8:B1:9A:F0:5E:C6:56:2C:ED:57:88" in subj, \
        "fake_signature is not Google's well-known GMS release certificate"

    java = tmp / "java/com/android/server/pm/NxSigSpoof.java"
    java.parent.mkdir(parents=True)
    java.write_text((HERE / "spoof/NxSigSpoof.java.in").read_text()
                    .replace("@GOOGLE_CERT@", google).replace("@MICROG_CERT_SHA256@", microg))
    (tmp / "cls").mkdir()
    run("javac", "--release", "17", "-cp", ANDROID_JAR, "-d", tmp / "cls", java)
    (tmp / "d8").mkdir()
    run(BT / "d8", "--release", "--min-api", API, "--lib", ANDROID_JAR, "--output", tmp / "d8",
        *sorted((tmp / "cls").rglob("*.class")))
    helper_name = f"classes{len(dexes) + 1}.dex"
    helper = tmp / "d8/classes.dex"

    unaligned = tmp / "services.unaligned.jar"
    with zipfile.ZipFile(unaligned, "w") as zout:
        for info in zin.infolist():
            data = new_dex.read_bytes() if info.filename == host else zin.read(info)
            zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zout.writestr(zi, data)
            if info.filename == dexes[-1]:
                zh = zipfile.ZipInfo(helper_name, date_time=info.date_time)
                zh.compress_type = zipfile.ZIP_STORED
                zh.external_attr = info.external_attr
                zout.writestr(zh, helper.read_bytes())
    final = out / "services.jar"
    run(BT / "zipalign", "-f", "-p", "4", unaligned, final)
    run(BT / "zipalign", "-c", "-p", "4", final)
    zf = zipfile.ZipFile(final)
    assert zf.testzip() is None
    assert [n for n in zf.namelist() if n.endswith(".dex")] == dexes + [helper_name]

    receipt = {
        "gsi": str(a.gsi), "services_jar_orig_sha256": sha(src), "patched_dex": host,
        "patched_dex_sha256": sha(new_dex), "helper_dex": helper_name, "helper_dex_sha256": sha(helper),
        "services_jar_sha256": sha(final), "gms_apk": str(a.gms_apk), "gms_apk_sha256": sha(a.gms_apk),
        "microg_signer_sha256": microg, "spoofed_cert_sha256": hashlib.sha256(gder).hexdigest(),
        "spoofed_packages": ["com.google.android.gms", "com.android.vending", "com.google.android.gsf"],
        "conditions": "FLAG_SYSTEM and real signer == microg_signer_sha256",
        "smali_diff": udiff,
    }
    (out / "receipt.json").write_text(json.dumps(receipt, indent=2))
    shutil.rmtree(tmp)
    print(f"OK {final} {receipt['services_jar_sha256'][:12]}")


if __name__ == "__main__":
    sys.exit(main())
