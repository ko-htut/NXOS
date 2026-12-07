#!/usr/bin/env python3
"""Build and audit the resource-only NX1 overlay. Never connects to a device."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import re
import shutil
import ssl
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile

PROJECT = Path(__file__).resolve().parent
AUDIT_ROOT = PROJECT.parent.parent
TASK_WORK = AUDIT_ROOT.parent
PACKAGE = "dev.nx1.overlay.framework.cutout"
# 0.2.0: the real camera hole, a 220x68 px stadium at (160,21)-(380,89), radius 34 (work/nx-island/GEOMETRY.md).
# 0.1.0 shipped China's "M 0,20 L -110,20 L -110,58 L 110,58 L 110,20 Z", only the hole's top 38 px.
CUTOUT = "M -76,21 L 76,21 A 34,34 0 0 1 76,89 L -76,89 A 34,34 0 0 1 -76,21 Z"
# Bounding rect and safe insets are built from the approximation, so keep it a plain rect around the stadium.
APPROX = "M -110,21 L 110,21 L 110,89 L -110,89 Z"
TARGET_SHA = "07e8eef9f777195fe91bd60b0e699d869bd2033b5efffe02dd0a89a11fe0dd1c"
CERT_SHA = "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"
KEY_SHA = "1ad8ef556870edb70f69a9d3c112544c07de5162ba440d84d33f8bb0c5962875"
PEM_SHA = "9837de028f460c35cc8d3fa45f14eecce30f6fbfe4b93d399aef1acb80c20d14"
EXPECTED = {
    "string/config_mainBuiltInDisplayCutout": ("0x010402e6", "@string/nx1_cutout_path"),
    "string/config_mainBuiltInDisplayCutoutRectApproximation": ("0x010402e7", "@string/nx1_cutout_approximation"),
    "dimen/status_bar_height_default": ("0x01050367", "@dimen/nx1_status_bar_height_default"),
    "dimen/status_bar_height_portrait": ("0x01050369", "@dimen/nx1_status_bar_height_portrait"),
}
ANDROID = "{http://schemas.android.com/apk/res/android}"


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def run(argv):
    process = subprocess.run([str(v) for v in argv], capture_output=True, timeout=60)
    if process.returncode:
        raise RuntimeError(process.stderr.decode(errors="replace") or "Host build tool failed")
    return process.stdout.decode(errors="replace")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk-root", type=Path,
                        default=Path.home() / "Library/Android/sdk")
    parser.add_argument("--framework-apk", type=Path,
                        default=TASK_WORK / "nx1-cutout/GSI17Framework-res.apk")
    parser.add_argument("--signing-dir", type=Path,
                        default=AUDIT_ROOT / "aosp-development-signing")
    args = parser.parse_args()
    manifest_source = ET.parse(PROJECT / "AndroidManifest.xml").getroot()
    assert manifest_source.get("package") == PACKAGE
    assert not manifest_source.findall("uses-permission")
    overlay = manifest_source.find("overlay")
    assert overlay is not None
    assert overlay.get(ANDROID + "targetPackage") == "android"
    assert overlay.get(ANDROID + "category") == "dev.nx1.overlay.cutout"
    assert overlay.get(ANDROID + "targetName") is None
    assert overlay.get(ANDROID + "resourcesMap") == "@xml/overlays"
    application = manifest_source.find("application")
    assert application is not None and application.get(ANDROID + "hasCode") == "false"
    assert all(node.tag == "meta-data" for node in application)
    resource_map = ET.parse(PROJECT / "res/xml/overlays.xml").getroot()
    assert len(resource_map) == 4
    assert {node.get("target"): node.get("value") for node in resource_map} == {
        name: value for name, (_, value) in EXPECTED.items()
    }
    strings = ET.parse(PROJECT / "res/values/strings.xml").getroot()
    values = {node.get("name"): node.text for node in strings}
    assert values["nx1_cutout_path"] == CUTOUT
    assert values["nx1_cutout_approximation"] == APPROX
    tools = args.sdk_root / "build-tools/36.1.0"
    aapt = tools / "aapt2"
    android_jar = args.sdk_root / "platforms/android-36/android.jar"
    key = args.signing_dir / "platform.pk8"
    cert = args.signing_dir / "platform.x509.pem"
    assert digest(args.framework_apk) == TARGET_SHA, "Wrong framework target"
    assert digest(key) == KEY_SHA and digest(cert) == PEM_SHA, "Wrong public AOSP development key"
    assert hashlib.sha256(ssl.PEM_cert_to_DER_cert(cert.read_text())).hexdigest() == CERT_SHA
    assert run(["openssl", "pkey", "-inform", "DER", "-in", key, "-pubout"]) == run(
        ["openssl", "x509", "-in", cert, "-pubkey", "-noout"]
    ), "Signing key does not match verified target certificate"

    manifest = ET.parse(PROJECT / "AndroidManifest.xml").getroot()
    assert manifest.get("package") == PACKAGE
    assert not manifest.findall("uses-permission")
    overlay = manifest.find("overlay")
    assert overlay is not None and overlay.get(ANDROID + "targetPackage") == "android"
    assert overlay.get(ANDROID + "targetName") is None
    assert overlay.get(ANDROID + "isStatic") == "false"
    assert overlay.get(ANDROID + "category") == "dev.nx1.overlay.cutout"
    app = manifest.find("application")
    assert app is not None and app.get(ANDROID + "hasCode") == "false"
    assert not list(app.findall("activity")) + list(app.findall("service")) + list(app.findall("receiver"))
    mapping = {x.get("target"): x.get("value") for x in ET.parse(
        PROJECT / "res/xml/overlays.xml").getroot()}
    assert mapping == {name: value for name, (_, value) in EXPECTED.items()}
    assert len(ET.parse(PROJECT / "res/xml/overlays.xml").getroot()) == 4
    strings = {x.get("name"): x.text for x in ET.parse(
        PROJECT / "res/values/strings.xml").getroot()}
    assert strings["nx1_cutout_path"] == CUTOUT
    assert strings["nx1_cutout_approximation"] == APPROX
    dimensions = ET.parse(PROJECT / "res/values-port/dimens.xml").getroot()
    assert {x.get("name"): x.text for x in dimensions} == {
        "nx1_status_bar_height_default": "60dp",
        "nx1_status_bar_height_portrait": "60dp",
    }
    assert not list((PROJECT / "res/values").glob("*dimen*"))
    target_dump = run([aapt, "dump", "resources", args.framework_apk])
    target_ids = {name: rid for rid, name in re.findall(
        r"^\s*resource (0x[0-9a-f]{8}) (\S+)", target_dump, re.MULTILINE)}
    for name, (rid, _) in EXPECTED.items():
        assert target_ids.get(name) == rid, f"Target resource binding mismatch: {name}"

    output_root = PROJECT / "out"
    output_root.mkdir(exist_ok=True)
    build_dir = Path(tempfile.mkdtemp(prefix="build-", dir=output_root))
    compiled = build_dir / "compiled.zip"
    unsigned = build_dir / "unsigned.apk"
    aligned = build_dir / "aligned.apk"
    signed = build_dir / "nx1-framework.apk"
    run([aapt, "compile", "--dir", PROJECT / "res", "-o", compiled])
    run([aapt, "link", "-I", android_jar, "--manifest", PROJECT / "AndroidManifest.xml",
         "--min-sdk-version", "29", "--target-sdk-version", "36", "--auto-add-overlay",
         "--no-resource-deduping", "--no-resource-removal", "-o", unsigned, compiled])
    run([tools / "zipalign", "-f", "4", unsigned, aligned])
    run([tools / "apksigner", "sign", "--key", key, "--cert", cert, "--out", signed, aligned])
    cert_report = run([tools / "apksigner", "verify", "--verbose", "--print-certs", signed])
    assert "certificate SHA-256 digest: " + CERT_SHA in cert_report
    manifest_dump = run([aapt, "dump", "xmltree", signed, "--file", "AndroidManifest.xml"])
    map_dump = run([aapt, "dump", "xmltree", signed, "--file", "res/xml/overlays.xml"])
    resources = run([aapt, "dump", "resources", signed])
    assert "uses-permission" not in manifest_dump
    assert "android:targetName" not in manifest_dump
    for name in EXPECTED:
        assert map_dump.count('"' + name + '"') >= 1, name
    for name in ("nx1_status_bar_height_default", "nx1_status_bar_height_portrait"):
        block = re.search(r"resource \S+ dimen/" + name + r"\n(.*?)(?=\n\s*resource |\n  type |\Z)",
                          resources, re.DOTALL).group(1)
        assert re.search(r"\(port\) 60\.0+dp", block), block
        assert "()" not in block and "(land)" not in block, "Unexpected orientation override"
    with zipfile.ZipFile(signed) as archive:
        entries = archive.namelist()
    assert not any(re.fullmatch(r"classes\d*\.dex", x) or x.startswith("lib/") for x in entries)
    for name, text in [("manifest.txt", manifest_dump), ("resource-map.txt", map_dump),
                       ("resources.txt", resources), ("signature.txt", cert_report)]:
        (build_dir / name).write_text(text)
    audit = {
        "schema": "nx1-framework-signature-rro-build-audit-v1",
        "package": PACKAGE,
        "target_package": "android",
        "target_apk": str(args.framework_apk.resolve()),
        "target_apk_sha256": TARGET_SHA,
        "category": "dev.nx1.overlay.cutout",
        "no_code_no_permissions": True,
        "runtime_enable_tested": False,
        "signer_certificate_sha256": CERT_SHA,
        "signer_policy": "SIGNATURE matching the actual framework target; intentionally public AOSP development key",
        "source_files": {str(x.relative_to(PROJECT)): digest(x)
                         for x in sorted(PROJECT.rglob("*"))
                         if x.is_file() and "out" not in x.relative_to(PROJECT).parts and x.suffix != ".pyc"},
        "target_resource_map": {name: {"target_resource_id": rid, "overlay_value": value}
                                for name, (rid, value) in EXPECTED.items()},
        "expected_after": {
            "cutout_path": CUTOUT,
            "cutout_approximation": APPROX,
            "portrait_status_bar_height_default_dp": 60,
            "portrait_status_bar_height_portrait_dp": 60,
            "non_portrait_height": "No overlay configuration; retain target resource fallback",
            "native_geometry_ratio_1": {"bounding_rect_px": [160, 21, 380, 89], "safe_top_px": 89},
            "at_270dpi_portrait_statusbar_px": 101,
        },
        "rollback_package": PACKAGE,
        "signed_apk": str(signed),
        "signed_apk_sha256": digest(signed),
        "signed_apk_bytes": signed.stat().st_size,
        "host_only": True,
    }
    audit_file = build_dir / "audit.json"
    audit_file.write_text(json.dumps(audit, indent=2) + "\n")
    for source, name in [(signed, "nx1-framework.apk"), (audit_file, "audit.json")]:
        pending = output_root / (name + ".tmp")
        shutil.copyfile(source, pending)
        os.replace(pending, output_root / name)
    print(json.dumps({"apk": str(output_root / "nx1-framework.apk"),
                      "apk_sha256": audit["signed_apk_sha256"],
                      "audit": str(output_root / "audit.json"),
                      "audit_sha256": digest(output_root / "audit.json")}, indent=2))


if __name__ == "__main__":
    main()
