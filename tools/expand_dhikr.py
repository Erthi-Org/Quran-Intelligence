#!/usr/bin/env python3
"""Reproduce the devotional selections from the pinned Arabic digital editions."""
import hashlib
import json
from pathlib import Path
from collections import Counter
import sys

SHA = {
    "bukhari": "e34a3402889ca378871da3c5984b7875c680920e93f1c8738ac7afe502179562",
    "muslim": "194073b24090c5368e4d14a3f55c9e0ef144c7437bd7e5aa83aa4d2bc54a8ea0",
    "abudawud": "216139c5f40a8147e700d62ffa3b5b2fe45d0e034f86941a193c598c10056189",
    "tirmidhi": "408028cd56329ed78edbe3ad443beb96b58e16c3e5bd49f9bc7b0eac77c8820f",
}
NAMES = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم",
         "abudawud": "سنن أبي داود", "tirmidhi": "جامع الترمذي"}
MORNING, EVENING, SLEEP, PRAYER = "الصباح", "المساء", "النوم", "بعد الصلاة"
BOTH = (MORNING, EVENING)


def expand(source, destination):
    originals = {}
    for book, digest in SHA.items():
        data = (source / f"{book}.json").read_bytes()
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f"Unverified source: {book}")
        originals[book] = {item["hadithnumber"]: item for item in json.loads(data)["hadiths"]}
    previous = json.loads(destination.read_text())
    rows = []

    def add(book, item, number, title, sections, quote=None, start=None, end=None, repeat=None, per_phrase=False):
        source_item = originals[book][item]
        original = source_item["text"]
        text = original if quote is None else original.split('"')[2 * quote + 1].strip(" \u200f")
        if start is not None:
            text = text[text.index(start):]
        if end is not None:
            text = text[:text.index(end)].rstrip(" \u200f")
        assert text and text in original
        grade = "صحيح"
        if book not in ("bukhari", "muslim"):
            values = {i["name"]: i["grade"] for i in source_item["grades"]}
            grade = {"Sahih": "صحيح", "Hasan": "حسن", "Hasan Sahih": "حسن صحيح"}[values["Al-Albani"]] + " · الألباني"
        for section in sections:
            rows.append(dict(ref=f"{NAMES[book]} {number}", title=title, section=section, text=text,
                             url=f"https://sunnah.com/{book}:{number}", repeat=repeat, grade=grade,
                             perPhrase=per_phrase))

    add("bukhari", 6306, "6306", "سيّد الاستغفار", BOTH, 0, "اللَّهُمَّ")
    add("tirmidhi", 3391, "3391", "اللهم بك أصبحنا", (MORNING,), 0, "اللَّهُمَّ", "\u200f.\u200f")
    add("tirmidhi", 3391, "3391", "اللهم بك أمسينا", (EVENING,), 0, "اللَّهُمَّ بِكَ أَمْسَيْنَا")
    add("tirmidhi", 3388, "3388", "بسم الله الذي لا يضر مع اسمه شيء", BOTH, 0,
        "بِسْمِ اللَّهِ", " ثَلاَثَ مَرَّاتٍ", 3)
    add("tirmidhi", 3392, "3392", "اللهم عالم الغيب والشهادة", (*BOTH, SLEEP), 0, "اللَّهُمَّ", " قَالَ قُلْهُ")
    add("abudawud", 5074, "5074", "العفو والعافية صباحًا ومساءً", BOTH)
    add("abudawud", 5082, "5082", "الإخلاص والمعوّذتان صباحًا ومساءً", BOTH, repeat=3, per_phrase=True)
    add("muslim", 6913, "2726a", "سبحان الله وبحمده عدد خلقه", (MORNING,), 1, "سُبْحَانَ اللَّهِ", repeat=3)
    add("muslim", 6907, "2723a", "أمسينا وأمسى الملك لله", (EVENING,))
    add("bukhari", 6324, "6324", "دعاء النوم", (SLEEP,), 0)
    add("bukhari", 6311, "6311", "اللهم أسلمت وجهي إليك", (SLEEP,), 0, "اللَّهُمَّ", " فَإِنْ مُتَّ")
    add("bukhari", 5017, "5017", "الإخلاص والمعوّذتان عند النوم", (SLEEP,), repeat=3, per_phrase=True)
    add("bukhari", 3113, "3113", "تسبيح النوم", (SLEEP,))
    add("muslim", 6889, "2713a", "اللهم رب السماوات ورب الأرض", (SLEEP,), 0)
    add("muslim", 6892, "2714a", "بك وضعت جنبي", (SLEEP,), 0, "سُبْحَانَكَ اللَّهُمَّ")
    add("muslim", 1352, "597a", "التسبيح والتحميد والتكبير · ٣٣ لكل صيغة", (PRAYER,), 0, repeat=33, per_phrase=True)
    add("muslim", 1334, "591", "اللهم أنت السلام", (PRAYER,), 0)
    add("muslim", 1338, "593a", "اللهم لا مانع لما أعطيت", (PRAYER,), 0)
    add("abudawud", 1522, "1522", "اللهم أعنّي على ذكرك", (PRAYER,), 1, "اللَّهُمَّ")
    add("muslim", 1349, "596a", "تسبيح الصلاة · صيغة ٣٣، ٣٣، ٣٤", (PRAYER,), 0)
    previous["dhikr"] = rows
    destination.write_text(json.dumps(previous, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(dict(Counter(r["section"] for r in rows)))


if __name__ == "__main__":
    expand(Path(sys.argv[1]), Path(sys.argv[2]))
