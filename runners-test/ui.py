"""Finds things on the main screen by their text, so tests don't depend on where they sit.
ui.py wait|tap REGEX [seconds]    ui.py texts
Reads the display that was touched last."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET

def adb(*a): return subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace").stdout
def nodes():
    # "uiautomator dump" keeps the old file when it fails, so remove that first.
    x = adb("shell", "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml 2>/dev/null")
    try: root = ET.fromstring(x[x.index("<?xml"):].strip())
    except (ValueError, ET.ParseError): return []
    out = []
    for n in root.iter("node"):
        t = (n.get("text") or n.get("content-desc") or "").strip()
        b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]
        if len(b) == 4 and (t or n.get("checkable") == "true"): out.append((t or "(switch)", b, n.get("package"), n.get("enabled") == "true"))
    return out
def show(all): print("   on screen: " + (" | ".join(f"{t[:60]} {b[0]},{b[1]}-{b[2]},{b[3]}" for t, b, _, _ in all[:80]) or "nothing readable")); print("   from: " + ", ".join(sorted({str(p) for _, _, p, _ in all})), flush=True)

if sys.argv[1] == "texts": show(nodes() or nodes()); sys.exit()
want, end, all = re.compile(sys.argv[2], re.I | re.S), time.time() + float(sys.argv[3] if len(sys.argv) > 3 else 20), []
while True:
    all = nodes()
    slow = [b for t, b, p, _ in all if p == "android" and t == "Wait"] if any("responding" in t for t, *_ in all) else []
    if slow: # this emulator is slow, so wait like Android offers, but say so
        print("::warning::" + all[0][0], flush=True)
        print(adb("shell", """logcat -d | grep -E 'ANR in|Reason:|Load:|%.*(TOTAL|winlator|system_server|surfaceflinger|webview)' | tail -14; f=$(ls -t /data/anr/* | head -1); [ "$f" = "$(cat /data/local/tmp/lastanr)" ] || { echo $f > /data/local/tmp/lastanr; for th in main RenderThread CrRendererMain Chrome_InProcGp JavaBridge Chrome_InProcGpuThread; do sed -n "/^\\"$th\\"/,/^$/p" $f | head -32; done; }""")[:9000], flush=True)
        adb("shell", f"input -d 0 tap {(slow[0][0]+slow[0][2])//2} {(slow[0][1]+slow[0][3])//2}"); time.sleep(3); continue
    hit = [(t, b) for t, b, _, on in all if on and want.fullmatch(t) and b[2] > b[0] and b[3] > b[1]]
    if hit: break
    if time.time() > end: print(f"   didn't find /{sys.argv[2]}/"); show(all); sys.exit(1)
    time.sleep(1)
t, b = hit[-1]
if sys.argv[1] == "tap":
    x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
    adb("shell", f"input -d 0 tap {x} {y}"); print(f"   tapped {t[:40]!r} at {x},{y}", flush=True)
