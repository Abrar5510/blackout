# usage: ui.py dump | ui.py tap "<text>" ; never taps Call / Send as text controls
import subprocess, sys, re, xml.etree.ElementTree as ET
ADB = "/Volumes/Transend/dev-tools/android-sdk/platform-tools/adb"
BLOCK = ("call ", "send as text", "112", "911")
def dump():
    subprocess.run([ADB, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    return ET.fromstring(subprocess.run([ADB, "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout)
def label(n): return (n.get("text") or n.get("content-desc") or "").strip()
def center(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds"))); return (a + c) // 2, (b + d) // 2
root = dump()
if sys.argv[1] == "dump":
    for n in root.iter("node"):
        if label(n): print(center(n), repr(label(n))[:90])
else:
    want = sys.argv[2].lower()
    if any(b in want for b in BLOCK): sys.exit("refusing to tap a call/SMS control")
    nodes = sorted((n for n in root.iter("node") if label(n)), key=lambda n: label(n).lower() != want)
    for n in nodes:
        if want in label(n).lower() and not any(b in label(n).lower() for b in BLOCK):
            x, y = center(n); subprocess.run([ADB, "shell", "input", "tap", str(x), str(y)]); print("tapped", repr(label(n)), x, y); break
    else: sys.exit("not found: " + want)
