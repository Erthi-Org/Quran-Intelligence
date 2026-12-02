#!/usr/bin/env python3
"""Verify publisher bytes, verse order and independently reproduce shipped counts."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import unicodedata
import zipfile

ASSET = "assets/corpus/verses.txt"
HASH = "bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8"
DOWNLOAD = "https://tanzil.net/pub/download/index.php?quranType=uthmani&outType=txt-2&agree=true"


def records(raw):
    for line in raw.decode("utf-8", errors="strict").split("\n"):
        line = line.removesuffix("\r")
        if re.match(r"[0-9]+\|", line):
            surah, verse, text = line.split("|", 2)
            yield int(surah), int(verse), text


def count_text(text):
    # ASCII white space and Unicode separators match the documented BMP corpus rule.
    parts = re.split(r"[ \t\n\v\f\r\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+", text)
    words = sum(any(c.isalpha() or c.isdecimal() for c in part) for part in parts)
    letters = sum(c.isalpha() and c != "\u0640" and not "\u06d6" <= c <= "\u06ed" for c in text)
    return words, letters


def audit(repo, publisher, apks):
    raw = (repo / "app/src/main/assets/corpus/verses.txt").read_bytes()
    assert hashlib.sha256(raw).hexdigest() == HASH, "Pinned Quran SHA-256 mismatch"
    assert raw == publisher.read_bytes(), "Publisher bytes differ"
    for apk in apks:
        with zipfile.ZipFile(apk) as package:
            assert raw == package.read(ASSET), f"Corpus bytes differ in {apk}"
    tsv = (repo / "app/src/main/assets/corpus/surahs.tsv").read_text(encoding="utf-8")
    metadata = [line.split("\t") for line in tsv.splitlines() if line and not line.startswith("#")]
    expected = [(int(surah), verse) for surah, _, count in metadata for verse in range(1, int(count) + 1)]
    verses = list(records(raw))
    assert len(metadata) == 114 and [int(row[0]) for row in metadata] == list(range(1, 115))
    assert len(expected) == 6236 and [(s, a) for s, a, _ in verses] == expected
    opening = verses[0][2]
    variants = (opening, opening.replace("بِ", "بِّ", 1))
    totals = {s: [0, 0] for s in range(1, 115)}
    for surah, verse, text in verses:
        if verse == 1 and surah not in (1, 9):
            first, second, third, fourth, remainder = text.split(" ", 4)
            prefix = " ".join((first, second, third, fourth))
            assert prefix in variants and text == prefix + " " + remainder
            text = remainder
        words, letters = count_text(text)
        totals[surah][0] += words
        totals[surah][1] += letters
    words, letters = (sum(value[i] for value in totals.values()) for i in range(2))
    assert (words, letters) == (77433, 325386)
    assert totals[1] == [29, 139]
    return {
        "publisher": DOWNLOAD, "sha256": HASH, "surahs": len(metadata), "ayahs": len(verses),
        "words": words, "letters": letters, "unicode_version": unicodedata.unidata_version,
        "samples_words_letters": {s: totals[s] for s in (1, 2, 9, 27, 114)},
        "apks": [path.name for path in apks],
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("publisher", type=Path)
    parser.add_argument("apk", nargs="*", type=Path)
    args = parser.parse_args()
    print(json.dumps(audit(Path(__file__).resolve().parents[1], args.publisher, args.apk), indent=2))
