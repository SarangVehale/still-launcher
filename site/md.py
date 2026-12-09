"""A small Markdown converter for this repository's own documents (stdlib only).

It handles what those documents use: headings, paragraphs, bullet and numbered lists, tables,
fenced code, block quotes, raw HTML blocks, code spans, bold, italics, links and images.
"""
import html
import re

SLUG = re.compile(r"[^a-z0-9]+")


def slug(text):
    return SLUG.sub("-", re.sub(r"<[^>]+>", "", text).lower()).strip("-")


class Converter:
    def __init__(self, fix_url):
        self.fix = fix_url
        self.headings = []

    # --- inline ---
    def inline(self, text):
        spans = []

        def keep(m):
            spans.append("<code>" + html.escape(m.group(1)) + "</code>")
            return f"\x00{len(spans) - 1}\x00"

        text = re.sub(r"`([^`]+)`", keep, text)
        text = html.escape(text, quote=False)
        text = re.sub(
            r"!\[([^\]]*)\]\(([^)\s]+)\)",
            lambda m: f'<img src="{self.fix(m.group(2))}" alt="{html.escape(m.group(1))}" loading="lazy">',
            text,
        )
        text = re.sub(
            r"\[([^\]]+)\]\(([^)\s]+)\)",
            lambda m: f'<a href="{self.fix(m.group(2))}">{m.group(1)}</a>',
            text,
        )
        text = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", text)
        text = re.sub(r"(?<![\w*])\*([^*\s][^*]*)\*(?![\w*])", r"<em>\1</em>", text)
        return re.sub(r"\x00(\d+)\x00", lambda m: spans[int(m.group(1))], text)

    def raw(self, text):
        return re.sub(
            r'(src|href)="([^"]+)"', lambda m: f'{m.group(1)}="{self.fix(m.group(2))}"', text
        )

    # --- blocks ---
    def convert(self, source):
        lines = source.split("\n")
        out = []
        i = 0
        while i < len(lines):
            line = lines[i]
            if not line.strip():
                i += 1
            elif line.startswith("```"):
                lang = line[3:].strip()
                i += 1
                body = []
                while i < len(lines) and not lines[i].startswith("```"):
                    body.append(lines[i])
                    i += 1
                i += 1
                cls = f' class="language-{html.escape(lang)}"' if lang else ""
                out.append(f"<pre><code{cls}>{html.escape(chr(10).join(body))}</code></pre>")
            elif re.match(r"#{1,6} ", line):
                level = len(line) - len(line.lstrip("#"))
                text = line[level:].strip()
                ident = slug(text)
                if level == 2:
                    self.headings.append((ident, re.sub(r"[`*]", "", text)))
                out.append(f'<h{level} id="{ident}">{self.inline(text)}</h{level}>')
                i += 1
            elif line.startswith("<"):
                block = []
                while i < len(lines) and lines[i].strip():
                    block.append(lines[i])
                    i += 1
                out.append(self.raw("\n".join(block)))
            elif line.startswith("|") and i + 1 < len(lines) and re.match(r"\|[\s:|-]+\|?\s*$", lines[i + 1]):
                rows = []
                while i < len(lines) and lines[i].startswith("|"):
                    rows.append(lines[i])
                    i += 1
                out.append(self.table(rows))
            elif line.startswith(">"):
                body = []
                while i < len(lines) and lines[i].startswith(">"):
                    body.append(lines[i][1:].lstrip())
                    i += 1
                out.append("<blockquote>" + self.convert("\n".join(body)) + "</blockquote>")
            elif re.match(r"\s*([*-]|\d+\.) ", line):
                i, block = self.list(lines, i)
                out.append(block)
            elif re.match(r"-{3,}\s*$", line):
                out.append("<hr>")
                i += 1
            else:
                para = []
                while i < len(lines) and lines[i].strip() and not self.starts_block(lines[i]):
                    para.append(lines[i].strip())
                    i += 1
                out.append("<p>" + self.inline(" ".join(para)) + "</p>")
        return "\n".join(out)

    @staticmethod
    def starts_block(line):
        return bool(
            line.startswith(("```", "<", ">", "|"))
            or re.match(r"#{1,6} ", line)
            or re.match(r"\s*([*-]|\d+\.) ", line)
        )

    def table(self, rows):
        def cells(row):
            return [c.strip() for c in row.strip().strip("|").split("|")]

        head = cells(rows[0])
        body = [cells(r) for r in rows[2:]]
        out = ['<div class="table"><table><thead><tr>']
        out += [f"<th>{self.inline(c)}</th>" for c in head]
        out.append("</tr></thead><tbody>")
        for row in body:
            out.append("<tr>" + "".join(f"<td>{self.inline(c)}</td>" for c in row) + "</tr>")
        out.append("</tbody></table></div>")
        return "".join(out)

    def list(self, lines, i):
        first = re.match(r"(\s*)([*-]|\d+\.) ", lines[i])
        base = len(first.group(1))
        ordered = first.group(2)[0].isdigit()
        items = []
        while i < len(lines):
            m = re.match(r"(\s*)([*-]|\d+\.) (.*)", lines[i])
            if not m or len(m.group(1)) != base:
                break
            body = [m.group(3)]
            i += 1
            while i < len(lines):
                nxt = lines[i]
                if not nxt.strip():
                    # a blank line ends the item unless an indented line follows
                    if i + 1 < len(lines) and re.match(r"\s{" + str(base + 2) + r",}\S", lines[i + 1]):
                        body.append("")
                        i += 1
                        continue
                    break
                if re.match(r"\s*([*-]|\d+\.) ", nxt) and len(nxt) - len(nxt.lstrip()) <= base:
                    break
                body.append(nxt[base + 2:] if nxt.startswith(" " * (base + 2)) else nxt.strip())
                i += 1
            items.append(body)
            while i < len(lines) and not lines[i].strip() and i + 1 < len(lines) and re.match(
                r"\s{%d}([*-]|\d+\.) " % base, lines[i + 1]
            ):
                i += 1
        tag = "ol" if ordered else "ul"
        parts = []
        for body in items:
            nested = any(re.match(r"\s*([*-]|\d+\.) ", b) for b in body[1:])
            text = "\n".join(body)
            if nested or "" in body:
                parts.append("<li>" + self.convert(text).replace("<p>", "", 1).replace("</p>", "", 1) + "</li>")
            else:
                parts.append("<li>" + self.inline(" ".join(b.strip() for b in body)) + "</li>")
        return i, f"<{tag}>" + "".join(parts) + f"</{tag}>"
