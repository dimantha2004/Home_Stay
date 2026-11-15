"""
Builds the SmartStay coursework report: report.md -> 358842_SmartStay_Report.html -> PDF (via Microsoft Edge).

Usage (from any folder):  python documentation/report/build_report.py
Standard library only. Code listings are cut from the real Java source files at build time,
so the report always shows the current code with its real line numbers.

Directives understood in report.md (one per line):
  ::toc                                     table of contents from # and ## headings
  ::figure <path> | <caption> | <width %>   image (paths relative to this folder)
  ::listing <java file> | <sig> ;; <sig> | <caption>
                                            code excerpts; <sig> is text from the declaration line,
                                            or *TYPE* for the whole top-level type
  ::include <markdown file> | <section no> | [landscape]
                                            embeds another document, renumbering "## N." as "## <no>.N"
  ::landscape / ::endlandscape              content on A4 landscape pages
"""
import html
import json
import os
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]                       # project root
SOURCE = HERE / "report.md"
OUT_HTML = HERE / "358842_SmartStay_Report.html"
OUT_PDF = Path(os.environ.get("REPORT_PDF", HERE / "358842_SmartStay_Report.pdf"))  # override when the PDF is open/locked
EDGE = Path(r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe")

# ----------------------------------------------------------------------------- inline markdown

def inline(text: str) -> str:
    """Escape HTML, then apply `code`, **bold**, *italic* and [links](url)."""
    parts = re.split(r"(`[^`]+`)", text)
    out = []
    for part in parts:
        if part.startswith("`") and part.endswith("`") and len(part) > 1:
            out.append("<code>" + html.escape(part[1:-1]) + "</code>")
            continue
        s = html.escape(part, quote=False)
        s = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", s)
        s = re.sub(r"(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])", r"<em>\1</em>", s)
        s = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r'<a href="\2">\1</a>', s)
        s = re.sub(r"(?<![\"'>])(https?://[^\s<)]+)", r'<a href="\1">\1</a>', s)
        out.append(s)
    return "".join(out)


def split_row(line: str) -> list[str]:
    line = line.strip().strip("|")
    cells = re.split(r"(?<!\\)\|", line)
    return [c.strip().replace("\\|", "|") for c in cells]


def slug(text: str) -> str:
    return "h-" + re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")

# ----------------------------------------------------------------------------- java listings

JAVA_KEYWORDS = set("""abstract assert boolean break byte case catch char class const continue default do double
else enum extends final finally float for goto if implements import instanceof int interface long native new
package private protected public record return short static strictfp super switch synchronized this throw throws
transient try var void volatile while true false null""".split())

TOKEN = re.compile(r'(?P<comment>/\*.*?\*/|//[^\n]*)|(?P<string>"(?:\\.|[^"\\])*")|(?P<annotation>@\w+)'
                   r'|(?P<number>\b\d[\d_]*(?:\.\d+)?\b)|(?P<word>\b[A-Za-z_]\w*\b)', re.S)


def highlight(code: str) -> str:
    out, pos = [], 0
    for m in TOKEN.finditer(code):
        out.append(html.escape(code[pos:m.start()]))
        kind, value = m.lastgroup, m.group()
        if kind == "word":
            if value in JAVA_KEYWORDS:
                out.append(f'<span class="kw">{value}</span>')
            elif value[0].isupper() and not value.isupper():
                out.append(f'<span class="ty">{value}</span>')
            else:
                out.append(html.escape(value))
        else:
            css = {"comment": "cm", "string": "st", "annotation": "an", "number": "nu"}[kind]
            out.append(f'<span class="{css}">{html.escape(value)}</span>')
        pos = m.end()
    out.append(html.escape(code[pos:]))
    return "".join(out)


def member_range(lines: list[str], signature: str) -> tuple[int, int]:
    """0-based inclusive range of the member whose declaration contains `signature`,
    including its Javadoc/annotations. Type declarations stop before the first method."""
    if signature == "*TYPE*":
        start = next(i for i, l in enumerate(lines) if re.match(r"(public |)(abstract |final |)(class|interface|enum|record) ", l))
        end = len(lines) - 1
        while not lines[end].strip():
            end -= 1
    else:
        start = next((i for i, l in enumerate(lines) if signature in l), None)
        if start is None:
            raise SystemExit(f"Signature not found: {signature!r}")
        is_type = re.search(r"\b(class|interface|enum|record)\s+[A-Z]", lines[start]) is not None
        if is_type:
            end = start + 1
            while end < len(lines) and not lines[end].rstrip().endswith("{"):
                end += 1
            end -= 1
            while end > start and (lines[end].strip() == "" or lines[end].strip().startswith(("/**", "*", "@"))):
                end -= 1
        else:
            depth, end, opened = 0, start, False
            for i in range(start, len(lines)):
                code_part = re.sub(r'"(?:\\.|[^"\\])*"', '""', lines[i].split("//")[0])
                for ch in code_part:
                    if ch == "{":
                        depth += 1
                        opened = True
                    elif ch == "}":
                        depth -= 1
                if (opened and depth == 0) or (not opened and code_part.rstrip().endswith(";")):
                    end = i
                    break
    # walk upwards over annotations and the Javadoc/comment block
    i = start - 1
    while i >= 0:
        s = lines[i].strip()
        if s.startswith("@"):
            i -= 1
        elif s.endswith("*/"):
            while i >= 0 and not lines[i].strip().startswith(("/**", "/*")):
                i -= 1
            i -= 1
        else:
            break
    return i + 1, end


def listing(path: str, signatures: str, caption: str) -> str:
    file = ROOT / path
    lines = file.read_text(encoding="utf-8").splitlines()
    blocks = []
    for sig in [s.strip() for s in signatures.split(";;")]:
        a, b = member_range(lines, sig)
        blocks.append((a, b))
    gutter, code = [], []
    previous_end = None
    for a, b in blocks:
        if previous_end is not None and a > previous_end + 1:
            gutter.append("")
            code.append('<span class="gap">    \u22ee</span>')
        chunk = "\n".join(lines[a:b + 1])
        indent = min((len(l) - len(l.lstrip()) for l in lines[a:b + 1] if l.strip()), default=0)
        chunk = "\n".join(l[indent:] for l in lines[a:b + 1])
        code.append(highlight(chunk))
        gutter.extend(str(n + 1) for n in range(a, b + 1))
        previous_end = b
    rel = path.replace("src/main/java/", "")
    return (f'<figure class="listing"><div class="code-head"><span class="dot"></span>{html.escape(rel)}</div>'
            f'<div class="code-body"><pre class="gutter">{chr(10).join(gutter)}</pre>'
            f'<pre class="code">{chr(10).join(code)}</pre></div>'
            f'<figcaption>{inline(caption)}</figcaption></figure>')

# ----------------------------------------------------------------------------- block markdown

def include(path: str, number: str) -> list[str]:
    text = (HERE / path).read_text(encoding="utf-8").splitlines()
    first = next(i for i, l in enumerate(text) if l.startswith("## "))
    result = []
    for line in text[first:]:
        line = re.sub(r"^## (\d+)\. ", rf"## {number}.\1 ", line)
        line = re.sub(r"^### (\d+)\.(\d+) ", rf"### {number}.\1.\2 ", line)
        line = re.sub(r"\bSection (\d)\b", rf"Section {number}.\1", line)
        if line.strip() == "---":
            continue
        result.append(line)
    return result


def expand(lines: list[str]) -> list[str]:
    out = []
    for line in lines:
        if line.startswith("::include "):
            args = [a.strip() for a in line[len("::include "):].split("|")]
            body = include(args[0], args[1])
            if len(args) > 2 and args[2] == "landscape":
                out += ["::landscape"] + body + ["::endlandscape"]
            else:
                out += body
        else:
            out.append(line)
    return out


def render(lines: list[str]) -> tuple[str, list[tuple[int, str, str]]]:
    html_out, headings = [], []
    i = 0
    while i < len(lines):
        line = lines[i]
        stripped = line.strip()
        if not stripped:
            i += 1
            continue
        if stripped.startswith("::"):
            name, _, rest = stripped[2:].partition(" ")
            args = [a.strip() for a in rest.split("|")] if rest else []
            if name == "toc":
                html_out.append("<!--TOC-->")
            elif name == "landscape":
                html_out.append('<section class="landscape">')
            elif name == "endlandscape":
                html_out.append("</section>")
            elif name == "figure":
                width = args[2] if len(args) > 2 else "100"
                html_out.append(f'<figure class="fig"><img src="{html.escape(args[0])}" style="max-width:{width}%">'
                                f'<figcaption>{inline(args[1])}</figcaption></figure>')
            elif name == "listing":
                html_out.append(listing(args[0], args[1], args[2]))
            else:
                raise SystemExit(f"Unknown directive: {line}")
            i += 1
            continue
        m = re.match(r"^(#{1,4}) (.*)$", stripped)
        if m:
            level, text = len(m.group(1)), m.group(2)
            anchor = slug(text)
            headings.append((level, text, anchor))
            html_out.append(f'<h{level} id="{anchor}">{inline(text)}</h{level}>')
            i += 1
            continue
        if stripped.startswith("```"):
            j = i + 1
            while not lines[j].strip().startswith("```"):
                j += 1
            html_out.append('<pre class="plain">' + html.escape("\n".join(lines[i + 1:j])) + "</pre>")
            i = j + 1
            continue
        if stripped.startswith("|"):
            j = i
            while j < len(lines) and lines[j].strip().startswith("|"):
                j += 1
            rows = [split_row(l) for l in lines[i:j]]
            header, body = rows[0], rows[2:]
            cls = "wide" if len(header) >= 7 else ""
            t = [f'<table class="{cls}"><thead><tr>' + "".join(f"<th>{inline(c)}</th>" for c in header) + "</tr></thead><tbody>"]
            for r in body:
                cells = "".join(f'<td class="nw">{inline(c)}</td>' if len(c) <= 10 and " " not in c else f"<td>{inline(c)}</td>" for c in r)
                t.append(f"<tr>{cells}</tr>")
            t.append("</tbody></table>")
            html_out.append("".join(t))
            i = j
            continue
        if re.match(r"^(\s*)([-*]|\d+\.) ", line):
            j = i
            items = []
            while j < len(lines) and re.match(r"^(\s*)([-*]|\d+\.) ", lines[j]):
                mm = re.match(r"^(\s*)([-*]|\d+\.) (.*)$", lines[j])
                items.append((len(mm.group(1)) // 2, "ol" if mm.group(2)[0].isdigit() else "ul", mm.group(3)))
                j += 1
            html_out.append(nested_list(items))
            i = j
            continue
        # paragraph: consecutive non-special lines
        j = i
        para = []
        while j < len(lines) and lines[j].strip() and not re.match(r"^(#{1,4} |\||::|```|\s*([-*]|\d+\.) )", lines[j].strip()):
            para.append(lines[j].strip())
            j += 1
        html_out.append("<p>" + inline(" ".join(para)) + "</p>")
        i = j
    return "\n".join(html_out), headings


def nested_list(items: list[tuple[int, str, str]]) -> str:
    out, stack = [], []
    for level, kind, text in items:
        while len(stack) > level + 1:
            out.append(f"</li></{stack.pop()}>")
        if len(stack) == level + 1:
            out.append("</li>")
        while len(stack) < level + 1:
            out.append(f"<{kind}>")
            stack.append(kind)
        out.append(f"<li>{inline(text)}")
    while stack:
        out.append(f"</li></{stack.pop()}>")
    return "".join(out)

# ----------------------------------------------------------------------------- page

COVER = """
<section class="cover">
  <div class="cover-uni">Kingston University</div>
  <div class="cover-uni2">BSc (Hons) (Top-up)</div>
  <div class="cover-module">CI6115 Programming III - Patterns and Algorithms</div>
  <div class="cover-rule"></div>
  <div class="cover-kicker">Coursework 1 - Individual Assignment</div>
  <h1 class="cover-title">SmartStay Hotel Booking System</h1>
  <div class="cover-sub">Class Diagram and Discussion &middot; Source Code &middot; Test Cases</div>
  <div class="cover-rule"></div>
  <table class="cover-meta">
    <tr><th>Student name</th><td>N.M.Dimantha Nishshanka</td></tr>
    <tr><th>Student ID</th><td>00358842</td></tr>
    <tr><th>Module code</th><td>CI6115</td></tr>
    <tr><th>Module name</th><td>Programming III - Patterns and Algorithms</td></tr>
    <tr><th>Assignment</th><td>Coursework 1 (50%)</td></tr>
    <tr><th>Module leader</th><td>Ms. Karishani Bamunawita</td></tr>
    <tr><th>Date due</th><td>24 November 2026, 3:55 pm</td></tr>
    <tr><th>Technology</th><td>Java 17, JavaFX 21, MySQL 8 (JDBC), Maven, PlantUML</td></tr>
  </table>
</section>
"""

FOOT = "font: 10pt 'Times New Roman', Times, serif; color: #000;"
CSS = """
@page { size: A4; margin: 20mm 18mm 20mm 18mm;
  @bottom-left { content: "SmartStay"; FOOT }
  @bottom-center { content: "Student ID: 00358842"; FOOT }
  @bottom-right { content: "Page " counter(page); FOOT } }
@page landscape { size: A4 landscape; margin: 14mm 14mm 17mm 14mm; }
@page cover { @bottom-left { content: none; } @bottom-center { content: none; } @bottom-right { content: none; } }
* { box-sizing: border-box; font-family: 'Times New Roman', Times, serif !important; color: #000 !important; }
html { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
body { font-size: 12pt; line-height: 1.45; margin: 0; background: #fff; }
h1 { font-size: 16pt; margin: 0 0 10pt; padding-bottom: 4pt; border-bottom: 1.5px solid #000; break-before: page; break-after: avoid; }
h2 { font-size: 14pt; margin: 16pt 0 6pt; break-after: avoid; }
h3 { font-size: 12pt; margin: 12pt 0 5pt; break-after: avoid; }
h4 { font-size: 12pt; font-style: italic; margin: 10pt 0 4pt; break-after: avoid; }
p { margin: 0 0 8pt; text-align: justify; }
ul, ol { margin: 0 0 8pt; padding-left: 20pt; } li { margin: 2pt 0; }
a { text-decoration: none; }
code { font-size: inherit; }
table { width: 100%; border-collapse: collapse; margin: 4pt 0 10pt; font-size: 12pt; break-inside: auto; }
thead { display: table-header-group; }
tr { break-inside: avoid; }
th { background: none; text-align: left; font-weight: bold; padding: 4pt 5pt; vertical-align: bottom; border: 1px solid #000; }
td { padding: 3.5pt 5pt; border: 1px solid #000; vertical-align: top; }
table.wide { font-size: 12pt; } table.wide td, table.wide th { padding: 3pt 4pt; }
table.wide td:first-child, td.nw { white-space: nowrap; }
td code, th code { font-size: inherit; }
pre.plain { font-size: 9pt; line-height: 1.3; border: 1px solid #000; padding: 7pt 9pt; white-space: pre-wrap; break-inside: auto; }
figure { margin: 6pt 0 12pt; }
figure.fig { text-align: center; break-inside: avoid; }
figure.fig img { border: 1px solid #000; }
figcaption { font-size: 11pt; margin-top: 4pt; font-style: italic; text-align: center; }
.landscape { page: landscape; }
.landscape figure.fig img { max-height: 160mm; }
.landscape h2:first-child, .landscape h3:first-child { margin-top: 0; }
figure.listing { border: 1px solid #000; break-inside: auto; }
.code-head { border-bottom: 1px solid #000; font-size: 10pt; padding: 4pt 8pt; } .code-head .dot { display: none; }
.code-body { display: flex; }
.code-body pre { margin: 0; font-size: 9pt; line-height: 1.3; white-space: pre; }
pre.gutter { text-align: right; padding: 5pt 6pt; border-right: 1px solid #000; }
pre.code { padding: 5pt 8pt; flex: 1; overflow: hidden; }
figure.listing figcaption { border-top: 1px solid #000; padding: 4pt 8pt; margin: 0; text-align: left; }
.toc { break-after: page; } .toc h1 { break-before: auto; }
.toc ol { list-style: none; padding-left: 0; } .toc li { margin: 3pt 0; } .toc li.l1 { font-weight: bold; margin-top: 6pt; }
.toc li.l2 { padding-left: 18pt; font-weight: normal; }
.toc li a { display: flex; align-items: baseline; gap: 4pt; }
.toc .dots { flex: 1; border-bottom: 1pt dotted #000; margin-bottom: 3pt; }
.cover { page: cover; height: 257mm; display: flex; flex-direction: column; align-items: center; text-align: center; padding-top: 18mm; }
.cover-uni { font-size: 22pt; font-weight: bold; }
.cover-uni2 { font-size: 14pt; margin-top: 4pt; }
.cover-module { font-size: 14pt; margin-top: 14pt; }
.cover-rule { width: 70%; border-top: 1.5px solid #000; margin: 26pt 0; }
.cover-kicker { font-size: 13pt; text-transform: uppercase; letter-spacing: 1pt; }
.cover-title { font-size: 28pt; border: none; margin: 10pt 0 8pt; padding: 0; break-before: auto; line-height: 1.15; }
.cover-sub { font-size: 13pt; font-style: italic; }
.cover-meta { width: 80%; font-size: 12pt; margin: 0 auto; }
.cover-meta th, .cover-meta td { border: 1px solid #000; padding: 6pt 10pt; text-align: left; vertical-align: middle; }
.cover-meta td { background: none; }
.cover-meta th { width: 38%; }
.cover-note { margin-top: auto; font-size: 11pt; font-style: italic; }
""".replace("FOOT", FOOT)


def build_toc(headings) -> str:
    pages_file = HERE / "toc_pages.json"
    pages = json.loads(pages_file.read_text(encoding="utf-8")) if pages_file.exists() else {}
    items = []
    for level, text, anchor in headings:
        if level <= 2 and text != "Contents":
            pg = pages.get(anchor, "")
            tail = f'<span class="dots"></span><span class="pg">{pg}</span>' if pg else ""
            items.append(f'<li class="l{level}"><a href="#{anchor}"><span>{inline(text)}</span>{tail}</a></li>')
    return '<section class="toc"><h1 id="contents">Contents</h1><ol>' + "".join(items) + "</ol></section>"


def main() -> None:
    lines = expand(SOURCE.read_text(encoding="utf-8").splitlines())
    body, headings = render(lines)
    # headings inside the included test document stay out of the TOC below level 2
    body = body.replace("<!--TOC-->", build_toc(headings))
    page = (f'<!doctype html><html lang="en"><head><meta charset="utf-8">'
            f'<title>SmartStay Hotel Booking System - 358842</title><style>{CSS}</style></head>'
            f'<body>{COVER}{body}</body></html>')
    OUT_HTML.write_text(page, encoding="utf-8")
    print(f"HTML written: {OUT_HTML}")
    if "--no-pdf" in sys.argv:
        return
    subprocess.run([str(EDGE), "--headless=new", "--disable-gpu", "--no-pdf-header-footer",
                    "--allow-file-access-from-files", f"--print-to-pdf={OUT_PDF}", OUT_HTML.as_uri()],
                   check=True, capture_output=True, timeout=180)
    print(f"PDF written:  {OUT_PDF} ({OUT_PDF.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
