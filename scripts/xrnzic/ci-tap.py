#!/usr/bin/env python3
"""Taps what the emulator's screen shows by its text or description, waiting up to half a minute for
it. "corner" taps the button nearest the top right, --below the first button under the text. Exits with 1 when it never appears."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET


def adb(*args):
    try:
        return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=30).stdout
    except subprocess.TimeoutExpired:  # an emulator that has died
        return ""


def nodes():
    adb("shell", "rm", "-f", "/sdcard/tap.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/tap.xml")
    try:
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/tap.xml"))
    except ET.ParseError:
        return
    for node in tree.iter("node"):
        left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        yield node, (left + right) // 2, (top + bottom) // 2


want, look = sys.argv[1], "--look" in sys.argv
end = time.time() + (90 if look else 30)
while time.time() < end:
    found = list(nodes())
    if want == "corner":
        hits = sorted((n for n in found if n[0].get("clickable") == "true" and n[2] < 300), key=lambda n: -n[1])
    else:
        hits = [n for n in found if want in (n[0].get("text"), n[0].get("content-desc"))]
    if hits and "--below" in sys.argv:
        top = hits[0][2]
        hits = sorted((n for n in found if n[0].get("clickable") == "true" and n[2] > top), key=lambda n: (n[2], n[1]))
    if hits:
        if not look:
            adb("shell", "input", "tap", str(hits[0][1]), str(hits[0][2]))
        sys.exit(0)
    time.sleep(2)
sys.exit(f"not on the screen: {want}")
