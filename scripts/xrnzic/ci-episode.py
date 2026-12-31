#!/usr/bin/env python3
"""Photographs a podcast's page and an episode's player on the emulator, the size of a real phone. It gets there
through a search: YouTube asks GitHub's machines to sign in when a link names the episode, and it plays them
nothing, but the page and the player show. A step that finds nothing is written down and ends the tour."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET


def adb(*args):
    try:
        return subprocess.run(["adb", *args], capture_output=True, timeout=40).stdout
    except subprocess.TimeoutExpired:  # an emulator that has died
        return b""


def shell(*args, wait=0):
    adb("shell", *args)
    time.sleep(wait)


def nodes():
    shell("rm", "-f", "/sdcard/episode.xml")
    shell("uiautomator", "dump", "/sdcard/episode.xml")
    try:
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/episode.xml"))
    except ET.ParseError:
        return
    for node in tree.iter("node"):
        left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        yield node.get("text") or node.get("content-desc") or "", (left + right) // 2, (top + bottom) // 2


def find(want, below=0, above=1600, meanwhile=lambda: None):
    end = time.time() + 40
    while time.time() < end:
        for text, x, y in nodes():
            if re.search(want, text) and below < y < above:
                return x, y
        meanwhile()
        time.sleep(1)
    shot("missed")
    sys.exit(f"not on the screen: {want}")


def tap(want, wait=4, **where):
    shell("input", "tap", *map(str, find(want, **where)), wait=wait)


def shot(name):
    with open(f"start/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


shell("wm", "size", "720x1600")
shell("wm", "density", "293", wait=5)
shell("monkey", "-p", "com.xern.xrnzic", "-c", "android.intent.category.LAUNCHER", "1", wait=10)
tap("^Search$")
tap("^Search for")
shell("input", "text", "lex%sfridman%spodcast", wait=2)
shell("input", "keyevent", "ENTER", wait=10)
# Podcasts is the last of the chips. The headings further down have the same names.
row = str(find("^Albums$", above=380)[1])
find("^Podcasts$", above=380, meanwhile=lambda: shell("input", "swipe", "620", row, "80", row, "400", wait=1))
tap("^Podcasts$", wait=8, above=380)
tap("^Lex Fridman Podcast$", wait=15, below=380)
shot("podcast")
# The first episode's own line: its day, length and views, each once.
line = next((t for t, _, _ in nodes() if re.search(r" • .*views$", t)), "")
print("an episode's line:", line)
if line.count("views") != 1:
    sys.exit(f"not an episode's line: {line}")
tap(r" • .*views$", wait=15)
tap("^Lex Fridman$", below=1300)
shot("episode")
tap("^1x$")
shot("speeds")
