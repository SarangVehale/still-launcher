#!/usr/bin/env python3
"""Fails if the built site has a broken internal link, a script, or an em or en dash."""
import glob
import os
import re
import sys

root = sys.argv[1]
bad = []
for page in glob.glob(os.path.join(root, "**/*.html"), recursive=True):
    text = open(page, encoding="utf-8").read()
    markup = re.sub(r"<(code|pre)>.*?</\1>", "", text, flags=re.S)
    if re.search(r"<script|href=.javascript:|\son[a-z]+=", markup):
        bad.append(f"{page}: script")
    if "—" in text or "–" in text:
        bad.append(f"{page}: em or en dash")
    for m in re.finditer(r'(?:href|src)="([^"]+)"', text):
        url = m.group(1)
        if re.match(r"(https?:|#|mailto:)", url) or url.startswith("/still-launcher/"):
            continue
        target = os.path.normpath(os.path.join(os.path.dirname(page), url.split("#")[0]))
        if os.path.isdir(target):
            target = os.path.join(target, "index.html")
        if not os.path.exists(target):
            bad.append(f"{page}: broken link {url}")
for line in bad:
    print(line)
sys.exit(1 if bad else 0)
