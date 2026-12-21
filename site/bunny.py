"""The bunny of the home page, drawn as SVG the way the app draws it.

No style attributes: the site's content security policy refuses them, so every animation and
pivot is a class in assets/home.css.
"""
INK, CREAM, PINK, BLUSH, NOSE, ACCENT = "#4A3B38", "#FFF9F1", "#FFC2CC", "#FF8FA3", "#E8707F", "#F55314"


def path(d, fill="none", stroke=INK, w=2, cls=""):
    extra = f' class="{cls}"' if cls else ""
    return f'<path d="{d}" fill="{fill}" stroke="{stroke}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"{extra}/>'


def oval(cx, cy, rx, ry, fill=CREAM, stroke=INK, w=2, cls=""):
    extra = f' class="{cls}"' if cls else ""
    return f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="{ry}" fill="{fill}" stroke="{stroke}" stroke-width="{w}"{extra}/>'


def rect(x, y, w, h, fill="#fff", r=3, sw=2):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}" stroke="{INK}" stroke-width="{sw}"/>'


def group(cls, inner):
    return f'<g class="{cls}">{inner}</g>'


def shadow(cy, rx):
    return f'<ellipse cx="60" cy="{cy}" rx="{rx}" ry="3.2" fill="currentColor" opacity=".12"/>'


def body(x, ground, w, h):
    top = ground - h

    def at(a, b):
        return f"{x + a * w:.1f},{top + b * h:.1f}"

    return path(
        f"M{at(0, 0)} C{at(.29, 0)} {at(.45, .19)} {at(.45, .43)} C{at(.45, .54)} {at(.52, .63)} {at(.51, .78)} "
        f"C{at(.50, .93)} {at(.40, 1)} {at(.24, 1)} L{at(-.24, 1)} C{at(-.40, 1)} {at(-.50, .93)} {at(-.51, .78)} "
        f"C{at(-.52, .63)} {at(-.45, .54)} {at(-.45, .43)} C{at(-.45, .19)} {at(-.29, 0)} {at(0, 0)} Z", CREAM)


def ear_up(x, y, a=-8):
    return (f'<g transform="rotate({a} {x} {y})"><g class="ear">'
            + path(f"M{x-7},{y+5} C{x-10},{y-12} {x-8},{y-25} {x},{y-25} C{x+8},{y-25} {x+10},{y-12} {x+7},{y+5}", CREAM)
            + path(f"M{x-3},{y-3} C{x-5},{y-13} {x-4},{y-20} {x},{y-20} C{x+4},{y-20} {x+5},{y-13} {x+3},{y-3} Z", PINK, "none", 0)
            + "</g></g>")


def ear_flop(x, y):
    return group("flop",
                 path(f"M{x-7},{y+4} C{x-8},{y-14} {x+1},{y-22} {x+11},{y-19} C{x+21},{y-16} {x+25},{y-4} {x+19},{y-1} "
                      f"C{x+13},{y+2} {x+10},{y-9} {x+6},{y-9} C{x+6},{y-4} {x+7},{y} {x+7},{y+4}", CREAM)
                 + path(f"M{x+9},{y-14} C{x+15},{y-13} {x+20},{y-7} {x+18},{y-4} C{x+15},{y-3} {x+13},{y-11} {x+9},{y-14} Z", PINK, "none", 0))


def face(x, y, eyes):
    out = ""
    for side in (-1, 1):
        e = x + side * 11.5
        out += f'<ellipse cx="{x + side * 17}" cy="{y + 4.8}" rx="5.2" ry="3.1" fill="{BLUSH}" opacity=".55"/>'
        if eyes == "open":
            out += group("eye", f'<ellipse cx="{e}" cy="{y}" rx="2.3" ry="2.7" fill="{INK}"/><circle cx="{e - .7}" cy="{y - 1}" r=".8" fill="#fff"/>')
        elif eyes == "shut":
            out += path(f"M{e-3},{y} Q{e},{y+2.4} {e+3},{y}", w=1.6)
        else:
            out += path(f"M{e-3},{y+1} Q{e},{y-3} {e+3},{y+1}", w=1.6)
    m = y + 3.6
    out += path(f"M{x-3.4},{m} Q{x-1.7},{m+2.8} {x},{m+.4} Q{x+1.7},{m+2.8} {x+3.4},{m}", w=1.3)
    return out + f'<ellipse cx="{x}" cy="{m - .3}" rx="1.3" ry=".9" fill="{NOSE}"/>'


def bunny(x, ground, w, h, eyes="open"):
    top = ground - h
    return ear_up(x - 13, top + 9) + ear_flop(x + 11, top + 9) + body(x, ground, w, h) + face(x, ground - h * .5, eyes)


def heart(x, y, r, cls=""):
    return path(f"M{x},{y+r} C{x-2*r},{y-r*.4} {x-r*.6},{y-r*1.6} {x},{y-r*.5} "
                f"C{x+r*.6},{y-r*1.6} {x+2*r},{y-r*.4} {x},{y+r} Z", BLUSH, w=1.2, cls=cls)


def drink(x, g):
    return (path(f"M{x-7},{g-17} L{x+7},{g-17} L{x+5},{g} L{x-5},{g} Z", "#fff")
            + f'<path d="M{x-6},{g-11} L{x+6},{g-11} L{x+4.5},{g-1} L{x-4.5},{g-1} Z" fill="#F3C9A0"/>'
            + path(f"M{x+1},{g-10} L{x+3},{g-17}", w=1.8)
            + path(f"M{x+3},{g-17} L{x+6},{g-27} L{x+10},{g-27}", stroke="currentColor", w=1.8))


def holding(item, eyes="open"):
    """Sitting, with something in its paws."""
    paws = oval(43, 80, 6.5, 5.5) + oval(77, 80, 6.5, 5.5)
    return (shadow(93, 36) + group("breathe", bunny(60, 90, 60, 50, eyes) + oval(44, 88.5, 8, 5.5) + oval(76, 88.5, 8, 5.5)
            + f'<g transform="translate(0 6)">{item}{paws}</g>'))


def _sit():
    return (shadow(91, 34) + group("breathe", bunny(60, 90, 60, 50)
            + oval(47, 88.5, 8, 5.5) + oval(73, 88.5, 8, 5.5)
            + oval(47, 89.2, 3.4, 2.5, PINK, "none", 0) + oval(73, 89.2, 3.4, 2.5, PINK, "none", 0)
            + path("M45,70 Q45,78 52,77") + path("M75,70 Q75,78 68,77")) + heart(22, 48, 3.4, "rise"))


def _type():
    glasses = "".join(f'<circle cx="{c}" cy="57.5" r="6.4" fill="none" stroke="{INK}" stroke-width="1.3"/>' for c in (50.5, 73.5))
    return (group("breathe", bunny(62, 82, 60, 49) + glasses + path("M56.9,57 Q62,54.5 67.1,57", w=1.3))
            + path("M8,86 L112,86", stroke="currentColor") + path("M44,70.5 L80,70.5 L77.5,86 L46.5,86 Z", ACCENT) + heart(62, 78, 2.8)
            + group("tapL", oval(40, 84, 7, 5)) + group("tapR", oval(84, 84, 7, 5)) + drink(18, 86))


def _nap():
    zeds = "".join(group(f"zed d{i}", path(f"M{x},{y} h{s} l-{s},{s} h{s}", stroke="currentColor", w=1.6))
                   for i, (x, y, s) in enumerate([(82, 38, 4), (91, 26, 5), (101, 14, 6)]))
    cloud = path("M18,86 C6,86 8,70 22,72 C22,62 40,60 46,68 C56,58 80,58 86,68 C100,62 116,72 108,80 "
                 "C116,86 104,92 94,90 L26,90 C20,92 14,90 18,86 Z", "#DCEBFF")
    head = f'<g transform="rotate(-9 54 70)">{ear_up(42, 52, -62)}{ear_flop(58, 50)}{body(54, 82, 62, 36)}{face(52, 66, "shut")}</g>'
    return cloud + group("deep", head) + oval(42, 79, 6.5, 4.5) + oval(66, 78, 6.5, 4.5) + oval(59, 69, 5, 5, "#CFEAFF", INK, 1.1, "bubble") + zeds


def _bathe():
    foam = "".join(oval(x, y, r, r, "#EAF6FF", INK, 1.4, f"foam d{i % 3}")
                   for i, (x, y, r) in enumerate([(22, 69, 7), (32, 66, 8), (44, 70, 6), (78, 69, 7), (90, 66, 8), (100, 70, 5)]))
    cap = (path("M46,38 C46,30 74,30 74,38 C74,43 46,43 46,38 Z", "#fff")
           + path("M50,35 L51,41", stroke=ACCENT, w=1.8) + path("M70,35 L69,41", stroke=ACCENT, w=1.8))
    duck = (oval(93, 56, 6, 5, "#FFD95A") + oval(97, 50, 4, 3.8, "#FFD95A") + f'<circle cx="98" cy="49.5" r=".8" fill="{INK}"/>'
            + path("M100,50 L104,51 L100,52.5 Z", ACCENT, w=1))
    return (group("bob", group("breathe", bunny(60, 82, 54, 44, "happy") + cap))
            + path("M16,70 L104,70 C104,88 94,92 84,92 L36,92 C26,92 16,88 16,70 Z", "#fff") + path("M19,80 L101,80", stroke=ACCENT, w=2.5)
            + foam + oval(46, 70, 6, 5) + oval(74, 70, 6, 5) + group("duck", duck))


def _wait():
    glass = (rect(48, 66, 24, 4, ACCENT, 2) + rect(48, 92, 24, 4, ACCENT, 2)
             + path("M51,70 H69 Q69,77 62,81 Q69,85 69,92 H51 Q51,85 58,81 Q51,77 51,70 Z", "#fff")
             + path("M54,73 H66 L60,79 Z", "#FFD95A", "none", 0) + path("M53,91 Q60,83 67,91 Z", "#FFD95A", "none", 0)
             + group("grain", oval(60, 82, 1, 1, "#E5B93C", "none", 0)))
    return holding(glass)


def _stats():
    bars = "".join(rect(x, 92 - h, 6, h, c, 1, 1.4) for x, h, c in [(47, 8, "#DCEBFF"), (57, 14, "#DCEBFF"), (67, 19, ACCENT)])
    return holding(rect(42, 68, 36, 28) + bars)


def _box():
    lock = rect(54, 80, 12, 11, ACCENT, 2) + path("M56,80 v-3 a4,4 0 0,1 8,0 v3")
    return holding(rect(40, 74, 40, 22, "#F3C9A0") + rect(37, 68, 46, 9, "#F3C9A0") + lock, "happy")


POSES = {"sit": _sit, "type": _type, "nap": _nap, "bathe": _bathe, "wait": _wait, "stats": _stats, "box": _box}


def svg(pose, label="Still's bunny"):
    return f'<svg class="bun" viewBox="0 -22 120 122" role="img" aria-label="{label}">{POSES[pose]()}</svg>'
