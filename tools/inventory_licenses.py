#!/usr/bin/env python3
"""Report license declarations from verified Maven POMs already in the Gradle cache."""
import argparse
import csv
from pathlib import Path
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("inventory", type=Path)
parser.add_argument("gradle_cache", type=Path, help="Gradle modules-2/files-2.1 directory")
args = parser.parse_args()
with args.inventory.open(encoding="utf-8") as source:
    entries = csv.DictReader(source, delimiter="\t")
    print("variant\tgroup\tmodule\tversion\tdeclared_licenses\tevidence")
    for entry in entries:
        group, module, version = (entry[key] for key in ("group", "module", "version"))
        candidates = sorted((args.gradle_cache / group / module / version).glob(f"*/{module}-{version}.pom"))
        declarations = set()
        for path in candidates:
            for license_node in ET.parse(path).getroot().findall("./{*}licenses/{*}license"):
                name = (license_node.findtext("{*}name") or "").strip()
                url = (license_node.findtext("{*}url") or "").strip()
                if name or url:
                    declarations.add(" · ".join(part for part in (name, url) if part))
        license_text = " | ".join(sorted(declarations)) or "REVIEW REQUIRED"
        evidence = "direct POM declaration" if declarations else "no direct declaration in cached POM"
        print("\t".join((entry["variant"], group, module, version, license_text, evidence)))
