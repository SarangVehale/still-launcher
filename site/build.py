#!/usr/bin/env python3
"""Builds the Still website into the output directory (default: ../_site).

Usage: python3 site/build.py [output-dir] [release-assets-dir]

Standard library only. The documents are the repository's own Markdown files, so the site and
the repository cannot drift apart. The APK and its checksum come from the release assets
directory (or dist/), so the download is the released file.
"""
import html
import os
import re
import shutil
import sys
from datetime import date
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import bunny  # noqa: E402
from md import Converter  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "_site"
ASSETS = Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT / "dist"
BASE = "https://sarangvehale.github.io/still-launcher/"
REPO = "https://github.com/SarangVehale/still-launcher"
CERT = "36909ad19bd60b35a029bcec680bf4034c4e5f353b2acc707f5a719c8fbcc2f6"

# slug -> (title, source file, one-line summary)
DOCS = {
    "guide": ("User guide", "README.md", "Everything Still does, tab by tab, and how the phone lock works."),
    "walkthrough": ("Walkthrough", "docs/WALKTHROUGH.md", "Setting up and a day of use, with screenshots."),
    "privacy": ("Privacy and permissions", "docs/PRIVACY.md", "What is asked for, why, and what is read."),
    "security-review": ("Security review", "docs/SECURITY_REVIEW.md", "What was checked, what is accepted, how to run it again."),
    "security-policy": ("Reporting a vulnerability", "SECURITY.md", "How to report a problem privately."),
    "design": ("Design", "docs/DESIGN.md", "Technology choices, code layout, visual rules and limits."),
    "testing": ("Testing", "docs/TESTING.md", "What has been tried, where, and what has not."),
    "performance": ("Performance", "docs/PERFORMANCE.md", "Measurements of size, start-up and memory."),
    "releasing": ("Releasing", "docs/RELEASING.md", "Branches, versions and signing."),
    "contributing": ("Contributing", "CONTRIBUTING.md", "Setting up and the project's rules."),
    "changelog": ("Changelog", "CHANGELOG.md", "What changed in each version."),
}
GROUPS = [
    ("Use Still", ["guide", "walkthrough", "privacy", "changelog"]),
    ("Trust", ["security-review", "security-policy", "testing", "performance"]),
    ("Build and contribute", ["design", "contributing", "releasing"]),
]
FILE_TO_SLUG = {Path(src).name: slug for slug, (_, src, _) in DOCS.items()}


def version():
    """The newest released APK in the assets directory, else the version in the Gradle file."""
    found = []
    for folder in (ASSETS, ROOT / "dist"):
        for apk in folder.glob("still-*.apk"):
            m = re.fullmatch(r"still-(\d+)\.(\d+)\.(\d+)\.apk", apk.name)
            if m:
                found.append(tuple(int(x) for x in m.groups()))
        if found:
            return ".".join(map(str, max(found)))
    text = (ROOT / "app/build.gradle.kts").read_text()
    return re.search(r'versionName = "([^"]+)"', text).group(1)


def esc(text):
    return html.escape(text, quote=True)


def fix_url(url, root, source_dir):
    """Rewrites a link or image in a Markdown file so that it works on the site."""
    if re.match(r"([a-z]+:|#|//)", url):
        return url
    path, _, frag = url.partition("#")
    frag = "#" + frag if frag else ""
    name = Path(path).name
    if path.endswith(".md") and name in FILE_TO_SLUG:
        return f"{root}docs/{FILE_TO_SLUG[name]}/{frag}"
    target = (source_dir / path).resolve() if path else None
    if target and target.is_relative_to(ROOT):
        rel = target.relative_to(ROOT).as_posix()
        if rel.startswith("docs/screenshots/") or rel.startswith("docs/media/"):
            return root + rel[len("docs/"):] + frag
        if target.is_dir():
            return f"{REPO}/tree/main/{rel}{frag}"
        return f"{REPO}/blob/main/{rel}{frag}"
    return url


# --- page chrome ---

def head(title, description, root, path, image="screenshots/home.png", home=False):
    """The home page alone may run one script of the site's own, for the bunny."""
    scripts = " script-src 'self';" if home else ""
    extra = (f'\n<link rel="stylesheet" href="{root}assets/home.css">'
             f'\n<script src="{root}assets/bunny.js" defer></script>') if home else ""
    full = title if title.startswith("Still") else f"{title} | Still"
    return f"""<!doctype html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none';{scripts} img-src 'self' data:; style-src 'self'; font-src 'self'; media-src 'self'; base-uri 'none'; form-action 'none'">
<meta name="referrer" content="no-referrer">
<title>{esc(full)}</title>
<meta name="description" content="{esc(description)}">
<meta name="theme-color" content="#E0E0E0" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
<link rel="canonical" href="{BASE}{path}">
<link rel="icon" href="{root}assets/icon.png">
<link rel="stylesheet" href="{root}assets/style.css">{extra}
<meta property="og:title" content="{esc(full)}">
<meta property="og:description" content="{esc(description)}">
<meta property="og:type" content="website">
<meta property="og:url" content="{BASE}{path}">
<meta property="og:image" content="{BASE}{image}">
<meta name="twitter:card" content="summary_large_image">
</head>
"""


def nav(root, current):
    def link(href, label, key):
        cls = ' aria-current="page"' if current == key else ""
        return f'<a href="{href}"{cls}>{label}</a>'

    return f"""<header class="top">
<div class="wrap bar">
<a class="brand" href="{root}" aria-label="Still, home"><span class="mark"></span>still</a>
<nav aria-label="Main">
{link(root + "#features", "Features", "features")}
{link(root + "docs/privacy/", "Privacy", "privacy")}
{link(root + "docs/", "Docs", "docs")}
<a class="button small" href="{root}download/">Download</a>
</nav>
</div>
</header>
"""


def footer(root):
    return f"""<footer class="foot">
<div class="wrap">
<div class="cols">
<div><strong>Still</strong><p>An Android launcher for timed focus blocks. Free software under the MIT licence.</p></div>
<div><strong>Use</strong><a href="{root}download/">Download</a><a href="{root}docs/guide/">User guide</a><a href="{root}docs/walkthrough/">Walkthrough</a><a href="{root}docs/changelog/">Changelog</a></div>
<div><strong>Trust</strong><a href="{root}docs/privacy/">Privacy and permissions</a><a href="{root}docs/security-review/">Security review</a><a href="{root}docs/security-policy/">Report a vulnerability</a></div>
<div><strong>Project</strong><a href="{REPO}">Source code</a><a href="{REPO}/releases">Releases</a><a href="{REPO}/issues">Issues</a><a href="{REPO}/blob/main/LICENSE">Licence</a></div>
</div>
<p class="fine">This site sets no cookies and loads nothing from other sites. The home page runs one small script of its own, which moves the bunny; no other page runs any. The fonts, Outfit and Space Grotesk, are under the SIL Open Font License 1.1.</p>
</div>
</footer>
"""


def write(path, content):
    target = OUT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(content, encoding="utf-8")


# --- documents ---

def sidebar(root, current):
    out = ['<nav class="side" aria-label="Documentation">']
    out.append(f'<a class="all" href="{root}docs/">All documentation</a>')
    for title, slugs in GROUPS:
        out.append(f"<h2>{esc(title)}</h2><ul>")
        for slug in slugs:
            cls = ' aria-current="page"' if slug == current else ""
            out.append(f'<li><a href="{root}docs/{slug}/"{cls}>{esc(DOCS[slug][0])}</a></li>')
        out.append("</ul>")
    out.append("</nav>")
    return "\n".join(out)


def doc_source(slug):
    title, src, _ = DOCS[slug]
    text = (ROOT / src).read_text(encoding="utf-8")
    if slug == "guide":
        # The README opens with badges and screenshots, which the product page shows instead.
        text = text[text.index("## Using it"):]
        text = re.sub(r"## Documentation\n.*?(?=\n## )", "", text, flags=re.S)
    else:
        text = re.sub(r"\A# .*\n", "", text)
    return text


def build_doc(slug):
    title, src, summary = DOCS[slug]
    root = "../../"
    source_dir = (ROOT / src).parent
    conv = Converter(lambda u: fix_url(u, root, source_dir))
    body = conv.convert(doc_source(slug))
    toc = ""
    if len(conv.headings) > 2:
        toc = '<aside class="toc" aria-label="On this page"><strong>On this page</strong><ul>' + "".join(
            f'<li><a href="#{i}">{esc(t)}</a></li>' for i, t in conv.headings
        ) + "</ul></aside>"
    page = head(title, summary, root, f"docs/{slug}/") + f"""<body>
{nav(root, "docs")}
<main class="wrap docs">
{sidebar(root, slug)}
<article class="prose">
<p class="crumb"><a href="{root}docs/">Docs</a></p>
<h1>{esc(title)}</h1>
{body}
<p class="edit"><a href="{REPO}/blob/main/{src}">Edit this page on GitHub</a></p>
</article>
{toc}
</main>
{footer(root)}</body>
</html>
"""
    write(f"docs/{slug}/index.html", page)


def build_docs_index():
    root = "../"
    cards = []
    for title, slugs in GROUPS:
        cards.append(f"<h2>{esc(title)}</h2><div class=\"grid3\">")
        for slug in slugs:
            t, _, summary = DOCS[slug]
            cards.append(f'<a class="card" href="{slug}/"><h3>{esc(t)}</h3><p>{esc(summary)}</p></a>')
        cards.append("</div>")
    page = head("Documentation", "Guides, privacy, security and project documents for Still.", root, "docs/") + f"""<body>
{nav(root, "docs")}
<main class="wrap narrow">
<h1>Documentation</h1>
<p class="lead">Guides, privacy information and project documents for Still. If you are new, start with the walkthrough, and read the privacy page before you grant any permission.</p>
{"".join(cards)}
</main>
{footer(root)}</body>
</html>
"""
    write("docs/index.html", page)


# --- download ---

def release_files(ver):
    apk = next((p for p in [ASSETS / f"still-{ver}.apk", ROOT / "dist" / f"still-{ver}.apk"] if p.exists()), None)
    if apk is None:
        sys.exit(f"still-{ver}.apk not found in {ASSETS} or dist/")
    sha_file = apk.with_name(apk.name + ".sha256")
    digest = sha_file.read_text().split()[0] if sha_file.exists() else None
    if digest is None:
        import hashlib
        digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    return apk, digest


def build_download(ver, apk, digest, size_kb):
    root = "../"
    name = f"still-{ver}.apk"
    page = head("Download Still", f"Download Still {ver} for Android 8.0 and later. About {size_kb} KB, with a checksum.", root, "download/") + f"""<body>
{nav(root, "download")}
<main class="wrap narrow prose">
<h1>Download Still</h1>
<div class="tile dl">
<div>
<p class="eyebrow">Latest release</p>
<p class="big">Still {esc(ver)}</p>
<p class="muted">Requires Android 8.0 or later. {size_kb} KB.</p>
</div>
<a class="button" href="{name}" download>Download the APK</a>
</div>

<h2>Check the file</h2>
<p>The SHA-256 checksum of <code>{name}</code> is:</p>
<pre><code>{digest}</code></pre>
<p>On Linux or macOS: <code>sha256sum {name}</code>. On Windows: <code>certutil -hashfile {name} SHA256</code>. The result must match the line above and the <a href="{REPO}/releases/tag/v{ver}">release page</a>.</p>
<p>Every release is signed with the same key. Its certificate fingerprint (SHA-256) is:</p>
<pre><code>{CERT}</code></pre>
<p>Check it with <code>apksigner verify --print-certs {name}</code>. If it differs, do not install the file.</p>

<h2>Install</h2>
<ol>
<li>Copy the APK to the phone and open it, or run <code>adb install -r {name}</code>. Android asks you to allow installs from your browser or file manager the first time.</li>
<li>Open <strong>Still</strong> once, tap <strong>Set as default launcher</strong> and confirm.</li>
<li>Follow the setup screen. Every permission on it is optional.</li>
</ol>
<p>To go back, open Android Settings, then Apps, Default apps, Home app. Keep another launcher installed while you try Still. If Android calls a setting restricted for an app installed this way: App info, the three dots, <strong>Allow restricted settings</strong>.</p>

<h2>Updates and other sources</h2>
<ul>
<li><a href="{REPO}/releases">GitHub Releases</a> has every version.</li>
<li><a href="https://github.com/ImranR98/Obtainium">Obtainium</a>: add <code>{REPO}</code> as a source and it fetches new versions for you.</li>
<li><strong>F-Droid:</strong> not yet. F-Droid asks for three months of public development, and this project went public on 9 December 2026. The build recipe is ready and will be submitted again from March 2027.</li>
</ul>

<h2>Coming from 1.x</h2>
<p>Version 2.0 has a new application ID, so it installs beside the old app. Back up your settings in the old one, restore them in the new one, grant the permissions again, then uninstall the old one.</p>
<p><a href="{root}docs/changelog/">What changed in each version</a></p>
</main>
{footer(root)}</body>
</html>
"""
    write("download/index.html", page)


# --- home ---

# pose, what the bunny says, heading, one line, screenshot, what the screenshot shows
MOMENTS = [
    ("type", "Heads down. I am typing too.", "Slide to start.", "One Pomodoro. While it runs, your home screen is the timer and a small dock.", "assets/home/running.png", "a running focus round"),
    ("bathe", "Break. Bath time.", "Breaks are yours.", "Everything opens in a break, and held notifications arrive. Skipping it is free.", "assets/home/break.png", "a five minute break"),
    ("wait", "Five seconds. Still want it?", "Nothing pulls you away.", "Apps you did not allow send you back. Tempting ones make you wait first.", "screenshots/friction.png", "the pause before a tempting app"),
    ("stats", "Look how much you did.", "See where the time went.", "Screen time, most used apps and focused time, by day, week, month or year.", "screenshots/stats.png", "a week of screen time"),
]
REST = [
    ("Three parachutes", "End a block early when you must."),
    ("Routines", "Blocks that start on your days."),
    ("Sounds", "Rain, waves, campfire and more."),
    ("Desk clock", "Turn it sideways on a charger."),
    ("Search", "Swipe down. It does sums too."),
    ("No network permission", "Still cannot send data off your phone."),
]


def moment(pose, say, text, image, shows, extra=""):
    return (f'<section class="moment wrap{extra}" data-pose="{pose}" data-say="{esc(say)}"><div class="say-text">{text}</div>'
            f'<figure class="phone"><img src="{image}" alt="Screenshot of Still: {esc(shows)}"></figure></section>')


def build_home(ver, size_kb):
    root = ""
    download = f'<a class="button" href="download/">Download Still {esc(ver)}</a>'
    hero = moment("sit", "Hello.", '<h1>A home screen that keeps you company<span class="dot">.</span></h1>'
                  f'<p>Still is an Android launcher for focus blocks.</p>{download}',
                  "screenshots/home.png", "the home screen", " first")
    moments = "".join(moment(pose, say, f"<h2>{esc(title)}</h2><p>{esc(line)}</p>", image, shows)
                      for pose, say, title, line, image, shows in MOMENTS)
    moments = moments.replace("<section ", '<section id="features" ', 1)
    rest = "".join(f"<li><b>{esc(a)}</b>{esc(b)}</li>" for a, b in REST)
    poses = "".join(f'<div data-name="{name}">{bunny.svg(name)}</div>' for name in bunny.POSES)
    desc = "Still is an Android launcher for timed focus blocks. It has no network access, no analytics and no accessibility service. Free software under the MIT licence."
    page = head("Still: an Android launcher for timed focus blocks", desc, root, "", home=True) + f"""<body>
{nav(root, "home")}
<main>
{hero}
{moments}
<section class="wrap rest" data-pose="box" data-say="And it all stays here.">
<ul>{rest}</ul>
<p><a class="textlink" href="docs/walkthrough/">Walkthrough</a> &nbsp; <a class="textlink" href="docs/guide/">User guide</a> &nbsp; <a class="textlink" href="docs/privacy/">Privacy and permissions</a></p>
</section>
<section class="wrap home-end">
{bunny.svg("sit")}
<h2>Ready when you are<span class="dot">.</span></h2>
<p>Android 8.0 or later. {size_kb} KB. MIT licence.</p>
{download}
</section>
<aside id="pal" hidden><div id="say" role="status">Hello.</div><button id="hop" type="button" aria-label="Poke the bunny"><span id="face">{bunny.svg("sit")}</span></button></aside>
<div id="poses" aria-hidden="true">{poses}</div>
</main>
{footer(root)}</body>
</html>
"""
    write("index.html", page)


def build_404():
    root = "/still-launcher/"
    page = head("Page not found", "That page does not exist.", root, "404.html") + f"""<body>
{nav(root, "")}
<main class="wrap narrow"><h1>Page not found</h1><p class="lead">That page does not exist. Try the <a href="{root}docs/">documentation</a> or the <a href="{root}">home page</a>.</p></main>
{footer(root)}</body>
</html>
"""
    write("404.html", page)


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)
    ver = version()
    apk, digest = release_files(ver)
    size_kb = round(apk.stat().st_size / 1024)

    shutil.copytree(Path(__file__).parent / "assets", OUT / "assets")
    shutil.copytree(ROOT / "docs/screenshots", OUT / "screenshots")
    shutil.copytree(ROOT / "docs/media", OUT / "media")
    shutil.copy(ROOT / "fastlane/metadata/android/en-US/images/icon.png", OUT / "assets/icon.png")
    fonts = OUT / "assets/fonts"
    fonts.mkdir()
    for f in ["fonts/outfit.ttf", "fonts/space_grotesk.ttf", "licenses/outfit-OFL.txt", "licenses/space-grotesk-OFL.txt"]:
        shutil.copy(ROOT / "app/src/main/assets" / f, fonts / Path(f).name)
    (OUT / "download").mkdir()
    shutil.copy(apk, OUT / "download" / apk.name)
    (OUT / "download" / (apk.name + ".sha256")).write_text(f"{digest}  {apk.name}\n")

    build_home(ver, size_kb)
    build_download(ver, apk, digest, size_kb)
    build_docs_index()
    for slug in DOCS:
        build_doc(slug)
    build_404()

    urls = ["", "download/", "docs/"] + [f"docs/{s}/" for s in DOCS]
    write("sitemap.xml", '<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
          + "".join(f"<url><loc>{BASE}{u}</loc><lastmod>{date.today()}</lastmod></url>\n" for u in urls) + "</urlset>\n")
    write("robots.txt", f"User-agent: *\nAllow: /\nSitemap: {BASE}sitemap.xml\n")
    write(".nojekyll", "")
    print(f"Built {len(urls) + 1} pages for Still {ver} in {OUT}")


if __name__ == "__main__":
    main()
