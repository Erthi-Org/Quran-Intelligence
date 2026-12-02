#!/usr/bin/env python3
"""Extract the licensed Arabic index from the pinned Tanzil metadata XML."""
import argparse
import hashlib
from pathlib import Path
from xml.etree import ElementTree

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("source", type=Path)
parser.add_argument("destination", type=Path)
parser.add_argument("--sha256", required=True)
args = parser.parse_args()
xml = args.source.read_bytes()
if hashlib.sha256(xml).hexdigest() != args.sha256:
    raise SystemExit("Metadata SHA-256 mismatch")
root = ElementTree.fromstring(xml)
rows = ["# Tanzil Quran Metadata 1.0, (C) 2008–2009 Tanzil.info, CC BY",
        "# Source: https://tanzil.net/docs/quran_metadata"]
total = 0
for index, surah in enumerate(root.findall("suras/sura"), 1):
    count = int(surah.attrib["ayas"])
    if int(surah.attrib["index"]) != index or int(surah.attrib["start"]) != total or count <= 0:
        raise SystemExit(f"Invalid metadata at surah {index}")
    name = surah.attrib["name"]
    if not name or any(char in name for char in "\t\n\r"):
        raise SystemExit(f"Invalid name at surah {index}")
    rows.append(f"{index}\t{name}\t{count}")
    total += count
if len(rows) != 116:
    raise SystemExit("Expected 114 surahs")
args.destination.write_bytes(("\n".join(rows) + "\n").encode("utf-8"))
