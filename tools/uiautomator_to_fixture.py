"""Convert a uiautomator XML dump into a text-free Unrot screen fixture (SnapJson format).

Keeps only view IDs, classes, bounds and the visible/selected/scrollable flags. ALL text and
content descriptions are dropped, so no usernames, captions or messages end up in the repo.

Usage: python3 -I tools/uiautomator_to_fixture.py IN.xml OUT.json SCREEN_W SCREEN_H
"""
import json
import re
import sys
import xml.etree.ElementTree as ET


def convert(el):
    x1, y1, x2, y2 = map(int, re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", el.get("bounds")).groups())
    node = {"cls": el.get("class") or None, "b": [x1, y1, x2, y2], "v": True}
    if el.get("resource-id"):
        node["id"] = el.get("resource-id")
    if el.get("selected") == "true":
        node["sel"] = True
    if el.get("scrollable") == "true":
        node["s"] = True
    kids = [convert(k) for k in el if k.tag == "node"]
    if kids:
        node["kids"] = kids
    return node


def main():
    src, out, w, h = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
    top = [n for n in ET.parse(src).getroot() if n.tag == "node"]
    pkg = top[0].get("package")
    root = convert(top[0]) if len(top) == 1 else {"cls": "root", "b": [0, 0, w, h], "v": True, "kids": [convert(n) for n in top]}
    dump = {"package": pkg, "screen": [w, h], "savedAt": "text-free fixture from uiautomator", "root": root}
    with open(out, "w", encoding="utf-8") as f:
        json.dump(dump, f, indent=1)
    print(out, pkg)


if __name__ == "__main__":
    main()
