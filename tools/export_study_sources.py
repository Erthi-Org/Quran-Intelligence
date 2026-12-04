#!/usr/bin/env python3
"""Export only the licensed Arabic interpretation and selected public-domain narrations."""
import gzip
import hashlib
import json
from pathlib import Path
import sqlite3
import sys

TAFSIR_SHA = "10e61f615ab5e6a3440e8ecc8ba1dc2273d12cd9048752760fe53a44d191cc27"


def export(source, destination):
    tafsir = source / "tafsir.db"
    with tafsir.open("rb") as stream:
        assert hashlib.file_digest(stream, "sha256").hexdigest() == TAFSIR_SHA
    with sqlite3.connect(tafsir.resolve().as_uri() + "?mode=ro", uri=True) as db:
        rows = db.execute(
            "select surahNo, ayahNo, Mukhtasarar from QuranTafseer order by surahNo, ayahNo"
        ).fetchall()
    assert len(rows) == len({(s, a) for s, a, _ in rows}) == 6236
    assert all(isinstance(text, str) and text.strip() for _, _, text in rows)
    serialized = json.dumps(rows, ensure_ascii=False, separators=(",", ":")).encode()
    (destination / "mukhtasar-ar.json.gz").write_bytes(gzip.compress(serialized, mtime=0))

    def entries(name, sha256):
        original = (source / name).read_bytes()
        assert hashlib.sha256(original).hexdigest() == sha256
        return {entry["hadithnumber"]: entry for entry in json.loads(original)["hadiths"]}

    bukhari = entries("bukhari.json", "e34a3402889ca378871da3c5984b7875c680920e93f1c8738ac7afe502179562")
    muslim = entries("muslim.json", "194073b24090c5368e4d14a3f55c9e0ef144c7437bd7e5aa83aa4d2bc54a8ea0")

    def quote(entry, start, end):
        text = entry["text"]
        first = text.index(start)
        return text[first:text.index(end, first)].rstrip(' ‏"')

    def hadith(entry, ref, title, url):
        return {"ref": ref, "title": title, "text": entry["text"], "grade": "صحيح", "url": url}

    def dhikr(source_entry, ref, title, section, text, url, repeat=None):
        assert text in source_entry["text"]
        return {"ref": ref, "title": title, "section": section, "text": text, "url": url, "repeat": repeat}

    sayyid = quote(bukhari[6306], "اللَّهُمَّ", "‏\"‏‏.‏")
    sleep = quote(bukhari[6324], "بِاسْمِكَ", "‏\"‏‏.‏")
    evening = quote(muslim[6907], "أَمْسَيْنَا", "‏\"")
    after_prayer = quote(muslim[1352], "مَنْ سَبَّحَ", "‏\"")
    result = {
        "hadith": [
            hadith(bukhari[7405], "صحيح البخاري 7405", "ذكر الله وحسن الظن به", "https://sunnah.com/bukhari:7405"),
            hadith(bukhari[6502], "صحيح البخاري 6502", "التقرب إلى الله بالفرائض والنوافل", "https://sunnah.com/bukhari:6502"),
            hadith(muslim[6572], "صحيح مسلم 2577a", "تحريم الظلم", "https://sunnah.com/muslim:2577a"),
        ],
        "dhikr": [
            dhikr(bukhari[6306], "صحيح البخاري 6306", "سيّد الاستغفار", "الصباح", sayyid, "https://sunnah.com/bukhari:6306"),
            dhikr(muslim[6907], "صحيح مسلم 2723a", "أمسينا وأمسى الملك لله · المقطع الأول من الرواية", "المساء",
                  evening, "https://sunnah.com/muslim:2723a"),
            dhikr(bukhari[6324], "صحيح البخاري 6324", "دعاء النوم", "النوم", sleep,
                  "https://sunnah.com/bukhari:6324"),
            dhikr(muslim[1352], "صحيح مسلم 597a", "التسبيح والتحميد والتكبير · ٣٣ لكل صيغة", "بعد الصلاة",
                  after_prayer, "https://sunnah.com/muslim:597a", 33),
        ],
    }
    (destination / "hadith-dhikr-ar.json").write_text(
        json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )


if __name__ == "__main__":
    export(Path(sys.argv[1]), Path(sys.argv[2]))
