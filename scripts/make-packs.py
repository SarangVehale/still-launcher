#!/usr/bin/env python3
"""Builds the language files that go with a release, one per folder under languages/.

Still ships in English only. Each languages/<code>/strings.xml is checked against the English
app/src/main/res/values/strings.xml with the same rules the app applies, then written as
dist/packs/still-lang-<tag>.pack (format: app/.../core/LanguagePack.kt).
Usage: scripts/make-packs.py [outdir]
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ENGLISH = ROOT / "app/src/main/res/values/strings.xml"
NAMES = {
    "de": ("de", "Deutsch"), "es": ("es", "Español"), "fr": ("fr", "Français"),
    "hi": ("hi", "हिन्दी"), "in": ("id", "Bahasa Indonesia"), "it": ("it", "Italiano"),
    "ja": ("ja", "日本語"), "ko": ("ko", "한국어"), "mr": ("mr", "मराठी"),
    "pt": ("pt", "Português"), "ru": ("ru", "Русский"), "tr": ("tr", "Türkçe"),
    "zh": ("zh", "简体中文"),
}
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([sd%])")
MAX_BYTES = 512 * 1024


def android_text(raw):
    """What aapt makes of the text in a <string>: quotes keep spacing, escapes are resolved."""
    text = raw or ""
    if len(text) >= 2 and text.startswith('"') and text.endswith('"'):
        text = text[1:-1]
    else:
        text = re.sub(r"\s+", " ", text.strip())
    out, i = [], 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            n = text[i + 1]
            if n == "n":
                out.append("\n")
            elif n == "t":
                out.append("\t")
            elif n == "u":
                out.append(chr(int(text[i + 2:i + 6], 16)))
                i += 4
            else:
                out.append(n)
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def read(path):
    strings, plurals = {}, {}
    for node in ET.parse(path).getroot():
        if node.get("translatable") == "false":
            continue
        if node.tag == "string":
            strings[node.get("name")] = android_text(node.text)
        elif node.tag == "plurals":
            for item in node:
                plurals[f'{node.get("name")}#{item.get("quantity")}'] = android_text(item.text)
    return strings, plurals


def placeholders(text):
    found, nxt = [], 1
    for m in PLACEHOLDER.finditer(text):
        if m.group(2) == "%":
            continue
        pos = m.group(1) or str(nxt)
        if not m.group(1):
            nxt += 1
        found.append(f"{pos}:{m.group(2)}")
    if "%" in PLACEHOLDER.sub("", text):
        raise ValueError(f"stray % in {text!r}")
    return sorted(found)


def escape(text):
    return text.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "dist/packs"
    out.mkdir(parents=True, exist_ok=True)
    en_strings, en_plurals = read(ENGLISH)
    en_plural_names = {}
    for key, text in en_plurals.items():
        en_plural_names.setdefault(key.split("#")[0], set()).update(placeholders(text))
    failed = False
    for folder in sorted((ROOT / "languages").iterdir()):
        if not folder.is_dir():
            continue
        tag, label = NAMES[folder.name]
        strings, plurals = read(folder / "strings.xml")
        lines = ["#still-language 1", f"#lang {tag}", f"#name {label}"]
        problems, missing = [], 0
        for name, text in strings.items():
            if name not in en_strings:
                continue
            try:
                if placeholders(text) != placeholders(en_strings[name]):
                    problems.append(f"{name}: placeholders differ")
            except ValueError as e:
                problems.append(f"{name}: {e}")
            lines.append(f"{name}\t{escape(text)}")
        for key, text in plurals.items():
            name = key.split("#")[0]
            if name not in en_plural_names:
                continue
            try:
                if not set(placeholders(text)) <= en_plural_names[name]:
                    problems.append(f"{key}: extra placeholder")
            except ValueError as e:
                problems.append(f"{key}: {e}")
            lines.append(f"{key}\t{escape(text)}")
        missing = len(set(en_strings) - set(strings))
        data = "\n".join(lines) + "\n"
        if len(data.encode()) > MAX_BYTES:
            problems.append("file too large")
        if problems:
            failed = True
            print(f"{folder.name}: FAILED", *problems[:5], sep="\n  ")
            continue
        (out / f"still-lang-{tag}.pack").write_text(data, encoding="utf-8")
        print(f"{folder.name}: {len(strings)} strings, {len(plurals)} plural forms, {missing} still English -> still-lang-{tag}.pack")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
