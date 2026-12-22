#!/usr/bin/env python3
"""Fails when words that people read are written into the Kotlin code instead of strings.xml.

Run from the repository root. Text with no words in it (separators, numbers, date patterns) and
the few names below are fine; everything else belongs in app/src/main/res/values/strings.xml.
"""
import glob, re, sys

ROOT = "app/src/main/java/app/still/launcher/"
FILES = sorted(glob.glob(ROOT + "ui/*.kt")) + [ROOT + "block/LockService.kt", ROOT + "data/CalendarSource.kt"]
ALLOWED = {
    "UTF-8",
    "Still: grey in blocks",  # the name of a rule that Android keeps in its own settings
    "index",
    # Matched against the messages that `core` raises, then shown through strings.xml.
    "Not a Still backup file",
    "Backup is from a newer version",
    "Backup contains no settings",
    "File is damaged or not a backup",
}
LIT = r'"(?:[^"\\\n]|\\.)*"'
CAT = re.compile(LIT + r'(?:\s*\+\s*' + LIT + r')*')
SKIP = re.compile(r'^\s*(//|\*|/\*|@|import |package )|Log\.[ewdi]\(|Regex\(|ofPattern\(|fonts/|FontVariation|TAG\b|Instances\.')


def strip_templates(raw):
    out, i = [], 0
    while i < len(raw):
        if raw.startswith("${", i):
            depth, i = 1, i + 2
            while i < len(raw) and depth:
                depth += (raw[i] == "{") - (raw[i] == "}")
                i += 1
            out.append(" ")
        else:
            out.append(raw[i])
            i += 1
    return re.sub(r"\$[A-Za-z_]+", " ", "".join(out))


def words(raw):
    return re.search(r"[A-Za-z]{3,}", strip_templates(raw)) is not None


bad = []
for f in FILES:
    text = open(f).read()
    for m in CAT.finditer(text):
        ls = text.rfind("\n", 0, m.start()) + 1
        ctx = text[ls:text.find("\n", m.start())]
        if SKIP.search(ctx):
            continue
        raw = "".join(p[1:-1] for p in re.findall(LIT, m.group(0)))
        if raw in ALLOWED or not words(raw):
            continue
        # Keys, class names and identifiers, such as "waiting" or "android.widget.Button".
        stripped = strip_templates(raw)
        if " " not in stripped.strip() and (stripped[:1].islower() or "." in stripped):
            continue
        if re.fullmatch(r"[A-Z_0-9]+", raw):
            continue
        if re.fullmatch(r"[EdMyHhmsaLk' :./,\-]+", raw):
            continue
        bad.append(f"{f}:{text.count(chr(10), 0, m.start()) + 1}: {raw[:70]!r}")

if bad:
    print("Words written in the code. Move them to strings.xml:")
    print("\n".join(bad))
    sys.exit(1)
print(f"No words in the code of {len(FILES)} files.")
