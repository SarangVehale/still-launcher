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

def head(title, description, root, path, image="screenshots/home.png"):
    full = title if title.startswith("Still") else f"{title} | Still"
    return f"""<!doctype html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src 'self' data:; style-src 'self'; font-src 'self'; media-src 'self'; base-uri 'none'; form-action 'none'">
<meta name="referrer" content="no-referrer">
<title>{esc(full)}</title>
<meta name="description" content="{esc(description)}">
<meta name="theme-color" content="#E0E0E0" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
<link rel="canonical" href="{BASE}{path}">
<link rel="icon" href="{root}assets/icon.png">
<link rel="stylesheet" href="{root}assets/style.css">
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
{link(root + "#privacy", "Privacy", "privacy")}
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
<p class="fine">This site sets no cookies, runs no scripts and loads nothing from other sites. The fonts, Outfit and Space Grotesk, are under the SIL Open Font License 1.1.</p>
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

def tile(icon, title, text):
    return f'<div class="tile"><span class="icon">{icon}</span><h3>{esc(title)}</h3><p>{text}</p></div>'


def build_home(ver, size_kb):
    root = ""
    features = "".join([
        tile("1", "Focus blocks", "One timer, a Pomodoro: set the rounds, the focus time and the break, then slide to start. During a block, Home shows the timer and a dock with the phone, messages and camera."),
        tile("2", "Pause and resume", "Stop the clock to step away and carry on where you left off. Skip a break, start a round again or end. The phone stays locked during a pause unless you set it to open."),
        tile("3", "Phone lock", "While a block runs, opening an app that is not allowed returns you to Still within about a second. The lock uses usage access, not an accessibility service, so payment apps continue to work."),
        tile("4", "Apps that always open", "Phone, messages and camera always open. Music players and banking apps stay open by default. You can choose which music apps, or turn either off."),
        tile("5", "Friction", "Apps such as YouTube and Instagram open after a wait that increases with each open that day. Optionally, Still asks what you are opening the app for, and applies a longer wait once a daily limit is passed."),
        tile("6", "Recent apps", "Apps opened from Still can be kept out of Android's recent apps list, so returning to one means opening it again from Still."),
        tile("7", "Calendar", "Home lists the next seven days of events from the calendars on the phone, with a Join button for meeting links. Access is read only. A widget from a mail, to-do or other work app can stand in its place."),
        tile("8", "Statistics", "Stats show screen time and the most used apps by day, week, month or year, and your focus blocks, with those you finished or ended early."),
        tile("9", "Desk clock and grayscale", "On a charger, a sideways phone shows a full-screen countdown. On Android 15 and later, the screen can turn grey during a block."),
        tile("10", "Foldables and tablets", "Two columns on wide screens. A half folded Flip or Fold puts the countdown on one side of the hinge and the controls on the other, and a small outer screen has its own layout."),
        tile("11", "Search", "Swipe down to search your apps, or type a sum such as 1200*15% to see the answer. A swipe up lists everything from A to Z."),
        tile("12", "Backup", "Save your settings to a file of your choosing and restore them from it. No account is needed."),
    ])
    shots = "".join(
        f'<figure><img src="screenshots/{n}.png" alt="{alt}" loading="lazy"><figcaption>{cap}</figcaption></figure>'
        for n, alt, cap in [
            ("home", "Still's Home tab: a block clock, the week's events and the dock", "Home"),
            ("focus", "The Focus tab with the Pomodoro timer", "Focus"),
            ("block", "A running block: the timer and a dock of essentials", "A block"),
            ("paused", "A paused block with resume and start-again buttons", "Paused"),
            ("stats", "Screen time for a week", "Stats"),
            ("settings", "Searching Settings for the widget row", "Settings search"),
            ("widgets", "The widget list, limited to work apps", "Work widgets"),
            ("unfolded", "Home in two columns on an unfolded screen", "Unfolded"),
            ("tabletop", "A block on a half folded Flip phone", "Half folded"),
            ("book", "A block on a half folded Fold phone", "Held like a book"),
            ("cover", "A block on a small square outer screen", "Outer screen"),
        ]
    )
    perms = [
        ("Calendar", "Shows your week on Home. Read only."),
        ("Usage access", "Shows which app opened, for the phone lock and the wait before an app, and how long apps were in front, for screen time and a daily limit."),
        ("Notification access", "Holds back other apps' notifications during a block. The text of a notification is not read."),
        ("Do Not Disturb access", "Mutes other sounds during a block and, if enabled, turns the screen grey. Calls, alarms and messages still come through."),
    ]
    perm_rows = "".join(f"<li><strong>{esc(a)}</strong><span>{esc(b)}</span></li>" for a, b in perms)
    desc = "Still is an Android launcher for timed focus blocks. It has no network access, no analytics and no accessibility service. Free software under the MIT licence."
    page = head("Still: an Android launcher for timed focus blocks", desc, root, "") + f"""<body>
{nav(root, "home")}
<main>
<section class="hero">
<div class="wrap">
<p class="eyebrow">Android launcher</p>
<h1>Still: a launcher for timed focus blocks.</h1>
<p class="lead">Still replaces your home screen. During a focus block it opens only the apps you have allowed. It has no network access, no analytics and no accessibility service.</p>
<p class="actions"><a class="button" href="download/">Download Still {esc(ver)}</a><a class="button ghost" href="docs/">Read the documentation</a></p>
<p class="muted">Requires Android 8.0 or later. {size_kb} KB. MIT licence.</p>
<div class="shots">{shots}</div>
</div>
</section>

<section class="facts"><div class="wrap">
<div><strong>0</strong><span>Network permissions</span></div>
<div><strong>9</strong><span>Permissions declared, none required to start</span></div>
<div><strong>{size_kb} KB</strong><span>APK size</span></div>
<div><strong>MIT</strong><span>Licence. Source on GitHub</span></div>
</div></section>

<section id="features" class="wrap section">
<h2>Features</h2>
<p class="lead">Still has four tabs: Home, Focus, Allowed and Stats. This is a summary of what each part does. The <a href="docs/guide/">user guide</a> has the details.</p>
<div class="grid4">{features}</div>
</section>

<section class="wrap section">
<h2>Walkthrough</h2>
<div class="media">
<video controls preload="metadata" poster="screenshots/home.png" width="270">
<source src="media/still-walkthrough.mp4" type="video/mp4">
<a href="media/still-walkthrough.mp4">Watch the walkthrough video</a>
</video>
<div class="steps">
<h3>A typical block</h3>
<p class="muted">A recording of about a minute and a half: search, Settings, Stats, the wait before an app opens and a block, using sample data.</p>
<ol>
<li>On the Allowed tab, choose the apps that stay open.</li>
<li>On the Focus tab, tap the time to set your Pomodoro, then slide to start.</li>
<li>Other apps return you to Still until the block ends. Their notifications are held back.</li>
<li>Afterwards, Stats shows your focused time and the apps that were turned away.</li>
</ol>
<p><a class="textlink" href="docs/walkthrough/">Read the walkthrough</a></p>
</div>
</div>
</section>

<section id="privacy" class="wrap section">
<h2>Privacy and security</h2>
<p class="lead">Still does not request the INTERNET permission, so it cannot send data off the phone. Each permission below is used only after you grant it.</p>
<div class="two">
<ul class="perms">{perm_rows}</ul>
<div class="tile">
<h3>Verification</h3>
<p>The release process runs a script that fails if the APK requests network access, is debuggable, allows backups, or exports a component other than the home screen and the notification listener. The build is reproducible: a clean checkout builds the same files as the release, apart from the signature. The security review lists what was checked and what is accepted.</p>
<p><a class="textlink" href="docs/privacy/">Privacy and permissions</a> &nbsp; <a class="textlink" href="docs/security-review/">Security review</a></p>
</div>
</div>
</section>

<section class="wrap section">
<div class="tile cta">
<div><h2>Install Still {esc(ver)}</h2><p>Keep your current launcher installed while you try Still, so you can switch back.</p></div>
<a class="button" href="download/">Download</a>
</div>
</section>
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
