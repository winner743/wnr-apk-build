#!/usr/bin/env python3
"""Adds the floating mod menu (Java + libwrenchmod.so) to a single Among Us APK you provide.

Needs on PATH: apktool, zipalign, apksigner, keytool (Android build-tools + a JDK).
Usage:
  python3 patch_apk.py --module app-release-unsigned.apk --target "Among Us.apk" --out AmongUs-menu.apk
"""
import argparse
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

HOOK = "invoke-static {p0}, Lcom/wrench/amongustool/ModMenu;->start(Landroid/app/Activity;)V"
ANDROID = "{http://schemas.android.com/apk/res/android}"
KS_PASS = "wrenchmod"


def run(cmd):
    print("+", " ".join(str(c) for c in cmd))
    subprocess.run([str(c) for c in cmd], check=True)


def smali_dirs(root: Path):
    dirs = [p for p in root.iterdir() if p.is_dir() and (p.name == "smali" or re.fullmatch(r"smali_classes\d+", p.name))]
    return sorted(dirs, key=lambda p: (p.name != "smali", int(re.sub(r"\D", "", p.name) or 0)))


def next_smali_dir(root: Path) -> Path:
    nums = [int(re.sub(r"\D", "", p.name) or 1) for p in smali_dirs(root)]
    return root / f"smali_classes{max(nums + [1]) + 1}"


def launcher_activity(manifest: Path) -> str:
    tree = ET.parse(manifest)
    app_root = tree.getroot()
    package = app_root.get("package", "")
    app = app_root.find("application")
    if app is None:
        sys.exit("no <application> in the target manifest")

    def is_launcher(node):
        for f in node.findall("intent-filter"):
            actions = [a.get(ANDROID + "name") for a in f.findall("action")]
            cats = [c.get(ANDROID + "name") for c in f.findall("category")]
            if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in cats:
                return True
        return False

    for tag in ("activity", "activity-alias"):
        for node in app.findall(tag):
            if is_launcher(node):
                name = node.get(ANDROID + ("targetActivity" if tag == "activity-alias" else "name"))
                if name.startswith("."):
                    name = package + name
                elif "." not in name:
                    name = package + "." + name
                return name
    sys.exit("could not find the launcher activity in the target manifest")


def find_smali(root: Path, cls: str):
    rel = cls.replace(".", "/") + ".smali"
    for d in smali_dirs(root):
        p = d / rel
        if p.exists():
            return p
    return None


ONCREATE = re.compile(r"\.method [^\n]*onCreate\(Landroid/os/Bundle;\)V.*?\.end method", re.DOTALL)
SUPER_CALL = re.compile(r"^[ \t]*invoke-super \{p0, p1\}, L[^;]+;->onCreate\(Landroid/os/Bundle;\)V[ \t]*$", re.MULTILINE)


def patch_smali(root: Path, cls: str):
    for _ in range(12):  # walk up the class hierarchy until an onCreate that calls super is found
        path = find_smali(root, cls)
        if path is None:
            sys.exit(f"no smali for {cls}; the launcher activity has no onCreate to patch")
        text = path.read_text(encoding="utf-8")
        if "ModMenu;->start" in text:
            print(f"already patched: {path}")
            return
        m = ONCREATE.search(text)
        if m:
            body = m.group(0)
            sc = SUPER_CALL.search(body)
            if sc:
                new_body = body[: sc.end()] + "\n\n    " + HOOK + body[sc.end():]
                path.write_text(text[: m.start()] + new_body + text[m.end():], encoding="utf-8")
                print(f"patched {path}")
                return
        sup = re.search(r"^\.super L([^;]+);", text, re.MULTILINE)
        if not sup:
            break
        cls = sup.group(1).replace("/", ".")
    sys.exit("could not find an onCreate(Bundle) that calls super to patch")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--module", required=True, type=Path, help="module APK built by Gradle (assembleRelease)")
    ap.add_argument("--target", required=True, type=Path, help="the original Among Us APK (single APK)")
    ap.add_argument("--out", required=True, type=Path)
    ap.add_argument("--work", type=Path, default=Path("work"))
    ap.add_argument("--apktool", default="apktool")
    ap.add_argument("--keystore", type=Path, default=Path("wrench.keystore"))
    args = ap.parse_args()

    if args.work.exists():
        shutil.rmtree(args.work)
    mod_dir, tgt_dir = args.work / "mod", args.work / "target"
    run([args.apktool, "d", "-f", args.module, "-o", mod_dir])
    run([args.apktool, "d", "-f", args.target, "-o", tgt_dir])

    # 1) Java part: copy every module smali tree into a brand-new dex of the target.
    dest = next_smali_dir(tgt_dir)
    for d in smali_dirs(mod_dir):
        shutil.copytree(d, dest, dirs_exist_ok=True)
    print(f"module smali -> {dest.name}")

    # 2) Native part: only for ABIs the game already ships.
    copied = 0
    for abi_dir in (mod_dir / "lib").iterdir():
        so = abi_dir / "libwrenchmod.so"
        target_abi = tgt_dir / "lib" / abi_dir.name
        if so.exists() and target_abi.is_dir():
            shutil.copy2(so, target_abi / "libwrenchmod.so")
            print(f"lib -> {target_abi}")
            copied += 1
    if copied == 0:
        sys.exit("target has none of the module's ABIs under lib/ (arm64-v8a, armeabi-v7a); nothing to load")

    # 3) Hook the launcher activity.
    patch_smali(tgt_dir, launcher_activity(tgt_dir / "AndroidManifest.xml"))

    # 4) Rebuild, align, sign.
    unsigned = args.work / "unsigned.apk"
    aligned = args.work / "aligned.apk"
    run([args.apktool, "b", tgt_dir, "-o", unsigned])
    run(["zipalign", "-f", "-p", "4", unsigned, aligned])
    if not args.keystore.exists():
        run(["keytool", "-genkeypair", "-keystore", args.keystore, "-alias", "wrench", "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "10000", "-storepass", KS_PASS, "-keypass", KS_PASS,
             "-dname", "CN=Wrench"])
    run(["apksigner", "sign", "--ks", args.keystore, "--ks-key-alias", "wrench", "--ks-pass", f"pass:{KS_PASS}",
         "--key-pass", f"pass:{KS_PASS}", "--out", args.out, aligned])
    print(f"done: {args.out}")


if __name__ == "__main__":
    main()
