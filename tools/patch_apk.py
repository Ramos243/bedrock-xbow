#!/usr/bin/env python3
"""Injects the Bedrock Xbow client (dex + libxbowbridge.so) into YOUR copy of the Minecraft APK.

usage: patch_apk.py <base-minecraft.apk> <app-debug.apk> <out.apk>
needs: java, apktool.jar (env APKTOOL, default ./apktool.jar), zipalign + apksigner (Android build-tools in PATH)
"""
import os, re, shutil, subprocess, sys, glob

base_apk, mod_apk, out_apk = sys.argv[1:4]
APKTOOL = os.environ.get("APKTOOL", "apktool.jar")
WORK = "work"
ENTRY = "Lcc/xbow/client/Loader;->init(Landroid/app/Activity;)V"
MAIN = "com/mojang/minecraftpe/MainActivity.smali"


def run(*a):
    print("+", " ".join(a), flush=True)
    subprocess.run(a, check=True)


shutil.rmtree(WORK, ignore_errors=True)
run("java", "-jar", APKTOOL, "d", "-f", "-o", f"{WORK}/base", base_apk)
run("java", "-jar", APKTOOL, "d", "-f", "-o", f"{WORK}/mod", mod_apk)

# 1) smali: copy every smali dir of the client as a new smali_classesN of the base
existing = [int(m.group(1)) for d in os.listdir(f"{WORK}/base")
            if (m := re.fullmatch(r"smali_classes(\d+)", d))]
n = max(existing + [1]) + 1
for d in sorted(glob.glob(f"{WORK}/mod/smali*")):
    shutil.copytree(d, f"{WORK}/base/smali_classes{n}")
    n += 1

# 2) native libs
src = f"{WORK}/mod/lib/arm64-v8a"
dst = f"{WORK}/base/lib/arm64-v8a"
os.makedirs(dst, exist_ok=True)
for so in glob.glob(f"{src}/*.so"):
    shutil.copy(so, dst)

# 3) hook MainActivity.onCreate
target = next((p for p in glob.glob(f"{WORK}/base/smali*/{MAIN}")), None)
if not target:
    sys.exit(f"{MAIN} not found: is this the full Bedrock APK (not a split)?")
text = open(target, encoding="utf-8").read()
m = re.search(r"(\.method [^\n]*onCreate\(Landroid/os/Bundle;\)V.*?)(\n\s*return-void\n\.end method)", text, re.S)
if not m:
    sys.exit("onCreate(Bundle) not found in MainActivity.smali")
if ENTRY in text:
    print("already patched")
else:
    call = f"\n    invoke-static {{p0}}, {ENTRY}\n"
    text = text[:m.end(1)] + call + text[m.start(2):]
    open(target, "w", encoding="utf-8").write(text)

# 4) native libs must be extracted to be dlopen()able
mf = f"{WORK}/base/AndroidManifest.xml"
s = open(mf, encoding="utf-8").read()
if "extractNativeLibs" not in s:
    s = s.replace("<application", '<application android:extractNativeLibs="true"', 1)
    open(mf, "w", encoding="utf-8").write(s)

# 5) rebuild, align, sign
run("java", "-jar", APKTOOL, "b", "-o", f"{WORK}/unsigned.apk", f"{WORK}/base")
run("zipalign", "-f", "-p", "4", f"{WORK}/unsigned.apk", f"{WORK}/aligned.apk")
ks = os.path.expanduser("~/.android/debug.keystore")
if not os.path.exists(ks):
    os.makedirs(os.path.dirname(ks), exist_ok=True)
    run("keytool", "-genkeypair", "-keystore", ks, "-storepass", "android", "-keypass", "android",
        "-alias", "androiddebugkey", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
        "-dname", "CN=Android Debug,O=Android,C=US")
run("apksigner", "sign", "--ks", ks, "--ks-pass", "pass:android", "--key-pass", "pass:android",
    "--out", out_apk, f"{WORK}/aligned.apk")
print("wrote", out_apk)
