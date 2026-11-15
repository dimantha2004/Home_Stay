"""Pass 2 of the PDF build: find the page each TOC heading lands on in the rendered
PDF, write toc_pages.json, so the next build_report.py run prints page numbers
in the Contents. Run: build_report.py -> toc_pages.py -> build_report.py."""
import json
import re
from pathlib import Path
from pypdf import PdfReader

from build_report import expand, render, SOURCE, HERE, OUT_PDF

def norm(s: str) -> str:
    return re.sub(r"[^a-z0-9]+", "", s.lower())

_, headings = render(expand(SOURCE.read_text(encoding="utf-8").splitlines()))
reader = PdfReader(str(OUT_PDF))
page_texts = [norm(p.extract_text() or "") for p in reader.pages]

pages, start = {}, 2  # skip cover (1) and Contents page(s)
missing = []
for level, text, anchor in headings:
    if level > 2 or text == "Contents":
        continue
    needle = norm(text)
    for i in range(start, len(page_texts)):
        if needle in page_texts[i]:
            pages[anchor] = i + 1
            start = i
            break
    else:
        missing.append(text)

(HERE / "toc_pages.json").write_text(json.dumps(pages, indent=1), encoding="utf-8")
print(f"{len(pages)} headings mapped; missing: {missing or 'none'}")
