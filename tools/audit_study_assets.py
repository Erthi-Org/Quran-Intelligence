#!/usr/bin/env python3
"""Check the packaged study assets after AGP expands the source gzip files."""
import gzip
import hashlib
from pathlib import Path
import sys
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1] / "app/src/main/assets/study"
for apk in sys.argv[1:]:
    with ZipFile(apk) as package:
        for source in sorted(root.iterdir()):
            raw = source.read_bytes()
            name = source.name
            if source.suffix == ".gz":
                raw = gzip.decompress(raw)
                name = source.stem
            if package.read(f"assets/study/{name}") != raw:
                raise SystemExit(f"{apk} study bytes differ from {source.name}")
            print(f"{hashlib.sha256(raw).hexdigest()}  {apk} assets/study/{name}")
