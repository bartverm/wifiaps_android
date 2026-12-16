#!/usr/bin/env python3
"""Build app/src/main/assets/oui.bin (gzipped TSV) from the IEEE OUI list (hwdata / ieee-data).

One line per OUI: "aabbcc<TAB>Short vendor". Vendor names are shortened the same way the
desktop wifiaps does ('TP-LINK TECHNOLOGIES CO.,LTD.' -> 'TP-LINK').
Usage: tools/make_oui.py [path/to/oui.txt]
"""
import gzip
import os
import re
import sys

SRC = ["/usr/share/hwdata/oui.txt", "/usr/share/ieee-data/oui.txt", "/usr/share/misc/oui.txt"]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "oui.bin")
_LEGAL = re.compile(r"[\s,.]*\b(inc|incorporated|ltd|limited|llc|gmbh|co|corp|corporation|company|ag|sa|bv|"
                    r"oy|ab|pte|plc|technologies|technology)\b\.?$", re.I)


def short_vendor(name):
    while True:
        s = _LEGAL.sub("", name).rstrip(" ,.")
        if s == name or not s:
            return name
        name = s


def main():
    paths = sys.argv[1:] or [p for p in SRC if os.path.exists(p)][:1]
    if not paths:
        sys.exit("no oui.txt found; install hwdata or pass a path")
    oui = {}
    with open(paths[0], encoding="utf-8", errors="replace") as f:
        for line in f:
            m = re.match(r"\s*([0-9A-Fa-f]{2})-([0-9A-Fa-f]{2})-([0-9A-Fa-f]{2})\s+\(hex\)\s+(.*\S)", line)
            if m:
                oui[(m[1] + m[2] + m[3]).lower()] = short_vendor(m[4].strip()).replace("\t", " ")
    with gzip.open(OUT, "wt", encoding="utf-8", compresslevel=9) as f:
        for k in sorted(oui):
            f.write(f"{k}\t{oui[k]}\n")
    print(f"{len(oui)} OUIs -> {os.path.normpath(OUT)}")


if __name__ == "__main__":
    main()
