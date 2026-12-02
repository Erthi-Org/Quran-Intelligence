#!/usr/bin/env python3
"""Report licenses declared in cached Maven POMs and their parent POMs."""
import argparse
import csv
from pathlib import Path
import re
import xml.etree.ElementTree as ET

IDENTIFIER = re.compile(r"[A-Za-z0-9_][A-Za-z0-9_.+-]*")


def declarations(cache, coordinates, visited=frozenset()):
    if coordinates in visited or not all(IDENTIFIER.fullmatch(part) for part in coordinates):
        return set(), set()
    group, module, version = coordinates
    licenses, evidence = set(), set()
    candidates = sorted((cache / group / module / version).glob(f"*/{module}-{version}.pom"))
    for path in candidates:
        pom = ET.parse(path).getroot()
        direct = set()
        for node in pom.findall("./{*}licenses/{*}license"):
            values = [" ".join((node.findtext(f"{{*}}{field}") or "").split()) for field in ("name", "url")]
            if any(values):
                direct.add(" · ".join(filter(None, values)))
        if direct:
            licenses.update(direct)
            evidence.add(":".join(coordinates))
        else:
            parent = pom.find("./{*}parent")
            if parent is not None:
                ancestor = tuple((parent.findtext(f"{{*}}{key}") or "").strip()
                                 for key in ("groupId", "artifactId", "version"))
                inherited, origins = declarations(cache, ancestor, visited | {coordinates})
                licenses.update(inherited)
                evidence.update(origins)
    return licenses, evidence


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("inventory", type=Path)
    parser.add_argument("gradle_cache", type=Path, help="Gradle modules-2/files-2.1 directory")
    args = parser.parse_args()
    with args.inventory.open(encoding="utf-8") as source:
        entries = csv.DictReader(source, delimiter="\t")
        print("variant\tgroup\tmodule\tversion\tdeclared_licenses\tevidence_pom")
        for entry in entries:
            coordinates = tuple(entry[key] for key in ("group", "module", "version"))
            licenses, evidence = declarations(args.gradle_cache, coordinates)
            print("\t".join((entry["variant"], *coordinates, " | ".join(sorted(licenses)) or "REVIEW REQUIRED",
                             ", ".join(sorted(evidence)) or "no declaration found")))
