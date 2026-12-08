#!/usr/bin/env python3
"""Small adb UI driver used for smoke testing. Usage: ui.py <command> [args] ..."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

ADB = os.environ.get("ADB", os.path.expanduser("~/Android/Sdk/platform-tools/adb"))
PKG = "io.github.sarangvehale.still"


def adb(*args, binary=False):
    out = subprocess.run([ADB, *args], capture_output=True, check=False, timeout=90).stdout
    return out if binary else out.decode(errors="replace")


def sh(command):
    return adb("shell", command)


def nodes():
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml).iter("node"))
        time.sleep(1)
    raise SystemExit("could not read the UI")


def texts():
    return [n.get("text") for n in nodes() if n.get("text")]


def find(pattern):
    for n in nodes():
        if re.fullmatch(pattern, n.get("text", "")) or re.fullmatch(pattern, n.get("content-desc", "")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(pattern, hold=False, scroll=True):
    for _ in range(8 if scroll else 1):
        at = find(pattern)
        if at:
            if hold:
                sh(f"input swipe {at[0]} {at[1]} {at[0]} {at[1]} 900")
            else:
                sh(f"input tap {at[0]} {at[1]}")
            time.sleep(0.8)
            return
        if scroll:
            swipe("scrollup")
    raise SystemExit(f"not found: {pattern}; on screen: {texts()}")


def size():
    w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    return w, h


def swipe(direction):
    w, h = size()
    x, y, d = w // 2, h // 2, w // 3
    ends = {
        "down": (x, int(h * .3), x, int(h * .65)), "up": (x, int(h * .65), x, int(h * .3)),
        "left": (x + d, y, x - d, y), "right": (x - d, y, x + d, y),
        "scrollup": (x, int(h * .75), x, int(h * .4)),
    }[direction]
    sh("input swipe %d %d %d %d %d" % (*ends, 600 if direction == "scrollup" else 200))
    time.sleep(0.8)


def main(argv):
    i = 0
    while i < len(argv):
        cmd = argv[i]
        if cmd in ("tap", "hold"):
            tap(argv[i + 1], hold=cmd == "hold"); i += 2
        elif cmd == "swipe":
            swipe(argv[i + 1]); i += 2
        elif cmd == "type":
            sh("input text '%s'" % argv[i + 1].replace(" ", "%s")); time.sleep(0.8); i += 2
        elif cmd == "key":
            sh("input keyevent KEYCODE_" + argv[i + 1]); time.sleep(1); i += 2
        elif cmd == "shot":
            open(argv[i + 1], "wb").write(adb("exec-out", "screencap", "-p", binary=True)); i += 2
        elif cmd == "texts":
            print(" | ".join(texts())); i += 1
        elif cmd == "wait":
            time.sleep(float(argv[i + 1])); i += 2
        elif cmd == "focus":
            print(re.findall(r"mCurrentFocus=.*", sh("dumpsys window"))); i += 1
        else:
            raise SystemExit("unknown command " + cmd)


if __name__ == "__main__":
    main(sys.argv[1:])
