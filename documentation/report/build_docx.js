/*
 * Builds an editable Word version of the report (358842_SmartStay_Report.docx) from the same
 * source as the PDF. The expanded Markdown (report.md with the test document merged in) is produced by
 * build_report.py's expand() function.
 *
 * Usage:  node build_docx.js <expanded.md> <output.docx>
 * Needs the "docx" npm package (npm install docx@9).
 */
const fs = require("fs");
const path = require("path");
const {
  AlignmentType, BorderStyle, Document, ExternalHyperlink, Footer, HeightRule, ImageRun, LevelFormat,
  Packer, PageNumber, PageOrientation, Paragraph, ShadingType, Table, TableCell, TableOfContents, TableRow,
  TabStopType, TextRun, VerticalAlign, WidthType,
} = require("docx");

const REPORT_DIR = __dirname;
const [, , SRC, OUT] = process.argv;
const lines = fs.readFileSync(SRC, "utf8").split(/\r?\n/);

const NAVY = "000000", TEAL = "000000", BORDER = "000000", MUTED = "000000";
const BODY = "Times New Roman", MONO = "Times New Roman";

// A4 page geometry in twips (1 cm = 567)
const A4W = 11906, A4H = 16838;
const PORTRAIT_MARGIN = { top: 1134, bottom: 1134, left: 1020, right: 1020, footer: 567 };
const LANDSCAPE_MARGIN = { top: 737, bottom: 794, left: 737, right: 737, footer: 397 };
const PORTRAIT_W = A4W - PORTRAIT_MARGIN.left - PORTRAIT_MARGIN.right;
const LANDSCAPE_W = A4H - LANDSCAPE_MARGIN.left - LANDSCAPE_MARGIN.right;
const PORTRAIT_H = A4H - PORTRAIT_MARGIN.top - PORTRAIT_MARGIN.bottom;
const LANDSCAPE_H = A4W - LANDSCAPE_MARGIN.top - LANDSCAPE_MARGIN.bottom;

// ------------------------------------------------------------------ inline Markdown -> runs
function inline(text, o = {}) {
  const size = o.size || 24;
  const base = { font: BODY, size, bold: o.bold, italics: o.italics, color: o.color };
  const out = [];
  for (const part of text.split(/(`[^`]+`)/)) {
    if (!part) continue;
    if (part.startsWith("`") && part.endsWith("`") && part.length > 1) {
      out.push(new TextRun({ ...base, text: part.slice(1, -1), font: MONO, size, color: "000000" }));
      continue;
    }
    const re = /\*\*(.+?)\*\*|(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])|\[([^\]]+)\]\(([^)]+)\)|(https?:\/\/[^\s)<]+)/g;
    let last = 0, m;
    while ((m = re.exec(part))) {
      if (m.index > last) out.push(new TextRun({ ...base, text: part.slice(last, m.index) }));
      if (m[1] !== undefined) out.push(...inline(m[1], { ...o, bold: true }));
      else if (m[2] !== undefined) out.push(...inline(m[2], { ...o, italics: true }));
      else {
        const label = m[3] || m[5], url = m[4] || m[5];
        out.push(new ExternalHyperlink({ link: url, children: [new TextRun({ ...base, text: label, color: "000000" })] }));
      }
      last = re.lastIndex;
    }
    if (last < part.length) out.push(new TextRun({ ...base, text: part.slice(last) }));
  }
  return out;
}

const splitRow = (line) => line.trim().replace(/^\|/, "").replace(/\|$/, "").split(/(?<!\\)\|/).map((c) => c.trim().replace(/\\\|/g, "|"));

// ------------------------------------------------------------------ blocks
const cellBorder = { style: BorderStyle.SINGLE, size: 4, color: BORDER };
const borders = { top: cellBorder, bottom: cellBorder, left: cellBorder, right: cellBorder };

function columnWidths(rows, total) {
  const n = rows[0].length;
  const weights = [];
  for (let c = 0; c < n; c++) {
    let maxLen = 0, sum = 0;
    for (const r of rows) { const len = (r[c] || "").replace(/[`*]/g, "").length; maxLen = Math.max(maxLen, len); sum += len; }
    const avg = sum / rows.length;
    weights.push(Math.max(4, Math.min(60, 0.35 * maxLen + 0.65 * avg)) + 2);
  }
  const totalWeight = weights.reduce((a, b) => a + b, 0);
  let widths = weights.map((w) => Math.max(1000, Math.round((w / totalWeight) * total)));
  const scale = total / widths.reduce((a, b) => a + b, 0);
  widths = widths.map((w) => Math.floor(w * scale));
  widths[widths.length - 1] += total - widths.reduce((a, b) => a + b, 0);
  return widths;
}

function table(rows, total) {
  const header = rows[0], body = rows.slice(2);
  const wide = header.length >= 7;
  const size = 24;
  const widths = columnWidths([header, ...body], total);
  const cell = (text, i, isHeader) => new TableCell({
    width: { size: widths[i], type: WidthType.DXA },
    borders,
    margins: { top: 50, bottom: 50, left: 80, right: 80 },
    verticalAlign: isHeader ? VerticalAlign.BOTTOM : VerticalAlign.TOP,
    children: [new Paragraph({ spacing: { after: 0 }, children: inline(text, { size, bold: isHeader || undefined, color: "000000" }) })],
  });
  return new Table({
    width: { size: total, type: WidthType.DXA },
    columnWidths: widths,
    rows: [
      new TableRow({ tableHeader: true, cantSplit: true, children: header.map((t, i) => cell(t, i, true)) }),
      ...body.map((r) => new TableRow({ cantSplit: true, children: header.map((_, i) => cell(r[i] || "", i, false)) })),
    ],
  });
}

function codeBlock(codeLines, total) {
  return new Table({
    width: { size: total, type: WidthType.DXA },
    columnWidths: [total],
    rows: [new TableRow({ children: [new TableCell({
      width: { size: total, type: WidthType.DXA }, borders,
      margins: { top: 100, bottom: 100, left: 140, right: 140 },
      children: codeLines.map((l) => new Paragraph({ spacing: { after: 0, line: 240 }, children: [new TextRun({ text: l || " ", font: MONO, size: 18 })] })),
    })] })],
  });
}

function figure(relPath, caption, pct, landscape) {
  const data = fs.readFileSync(path.resolve(REPORT_DIR, relPath));
  const w = data.readUInt32BE(16), h = data.readUInt32BE(20);              // PNG IHDR
  const maxW = ((landscape ? LANDSCAPE_W : PORTRAIT_W) / 15) * (pct / 100); // twips -> px (96 dpi)
  const maxH = (landscape ? LANDSCAPE_H : PORTRAIT_H) / 15 - 70;           // leave room for the caption
  const scale = Math.min(maxW / w, maxH / h);
  return [
    new Paragraph({ alignment: AlignmentType.CENTER, keepNext: true, spacing: { before: 120, after: 60 },
      children: [new ImageRun({ type: "png", data, transformation: { width: Math.round(w * scale), height: Math.round(h * scale) } })] }),
    new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 200 }, children: inline(caption, { size: 22, italics: true, color: "000000" }) }),
  ];
}

// ------------------------------------------------------------------ parse into sections
const sections = [];
let current = { landscape: false, children: [] };
let listInstance = 0;
const flush = () => { if (current.children.length) sections.push(current); };

for (let i = 0; i < lines.length;) {
  const line = lines[i], s = line.trim();
  const total = current.landscape ? LANDSCAPE_W : PORTRAIT_W;
  if (!s) { i++; continue; }
  if (s.startsWith("::")) {
    const [name, ...rest] = s.slice(2).split(" ");
    const args = rest.join(" ").split("|").map((a) => a.trim());
    if (name === "toc") {
      current.children.push(new Paragraph({ spacing: { after: 200 }, border: { bottom: { style: BorderStyle.SINGLE, size: 12, color: TEAL, space: 4 } },
        children: [new TextRun({ text: "Contents", font: BODY, size: 32, bold: true, color: "000000" })] }));
      current.children.push(new TableOfContents("Contents", { hyperlink: true, headingStyleRange: "1-2" }));
    } else if (name === "landscape" || name === "endlandscape") {
      flush(); current = { landscape: name === "landscape", children: [] };
    } else if (name === "figure") {
      current.children.push(...figure(args[0], args[1], Number(args[2] || 100), current.landscape));
    } else throw new Error("Unknown directive " + s);
    i++; continue;
  }
  const h = s.match(/^(#{1,4}) (.*)$/);
  if (h) {
    const level = h[1].length;
    const firstInSection = current.children.length === 0;
    current.children.push(new Paragraph({
      heading: ["Heading1", "Heading2", "Heading3", "Heading4"][level - 1],
      pageBreakBefore: level === 1 && !firstInSection,
      children: inline(h[2], { size: [32, 28, 24, 24][level - 1], bold: true, italics: level === 4 || undefined, color: "000000" }),
    }));
    i++; continue;
  }
  if (s.startsWith("```")) {
    let j = i + 1; while (!lines[j].trim().startsWith("```")) j++;
    current.children.push(codeBlock(lines.slice(i + 1, j), total), new Paragraph({ spacing: { after: 120 }, children: [] }));
    i = j + 1; continue;
  }
  if (s.startsWith("|")) {
    let j = i; while (j < lines.length && lines[j].trim().startsWith("|")) j++;
    current.children.push(table(lines.slice(i, j).map(splitRow), total), new Paragraph({ spacing: { after: 120 }, children: [] }));
    i = j; continue;
  }
  if (/^(\s*)([-*]|\d+\.) /.test(line)) {
    listInstance++;
    let j = i;
    while (j < lines.length && /^(\s*)([-*]|\d+\.) /.test(lines[j])) {
      const m = lines[j].match(/^(\s*)([-*]|\d+\.) (.*)$/);
      const level = Math.min(1, Math.floor(m[1].length / 2));
      const ordered = /\d/.test(m[2]);
      current.children.push(new Paragraph({
        numbering: ordered ? { reference: "numbers", level, instance: listInstance } : { reference: "bullets", level },
        spacing: { after: 40 }, children: inline(m[3]),
      }));
      j++;
    }
    current.children.push(new Paragraph({ spacing: { after: 60 }, children: [] }));
    i = j; continue;
  }
  const para = [];
  let j = i;
  while (j < lines.length && lines[j].trim() && !/^(#{1,4} |\||::|```|\s*([-*]|\d+\.) )/.test(lines[j].trim())) { para.push(lines[j].trim()); j++; }
  current.children.push(new Paragraph({ alignment: AlignmentType.JUSTIFIED, spacing: { after: 140 }, children: inline(para.join(" ")) }));
  i = j;
}
flush();

// ------------------------------------------------------------------ cover page
const cp = (text, o = {}) => new Paragraph({ alignment: AlignmentType.CENTER, spacing: { before: o.before ?? 0, after: o.after ?? 120 },
  border: o.rule ? { bottom: { style: BorderStyle.SINGLE, size: 12, color: "000000", space: 1 } } : undefined,
  children: text ? [new TextRun({ text, font: BODY, size: o.size || 24, bold: o.bold, italics: o.italics, allCaps: o.caps, color: "000000" })] : [] });
const metaW = [3000, 5400];
const metaRow = (label, value) => new TableRow({ children: [label, value].map((t, i) => new TableCell({
  width: { size: metaW[i], type: WidthType.DXA },
  borders: { top: cellBorder, bottom: cellBorder, left: cellBorder, right: cellBorder },
  verticalAlign: VerticalAlign.CENTER,
  margins: { top: 100, bottom: 100, left: 140, right: 140 },
  children: [new Paragraph({ children: [new TextRun({ text: t, font: BODY, size: 24, bold: i === 0, color: "000000" })] })],
})) });
const cover = [
  cp("Kingston University", { size: 44, bold: true, before: 600, after: 80 }),
  cp("BSc (Hons) (Top-up)", { size: 28, after: 240 }),
  cp("CI6115 Programming III - Patterns and Algorithms", { size: 28, after: 0 }),
  cp("", { rule: true, after: 520 }),
  cp("Coursework 1 - Individual Assignment", { size: 26, caps: true, after: 200 }),
  cp("SmartStay Hotel Booking System", { size: 56, bold: true, after: 160 }),
  cp("Class Diagram and Discussion · Source Code · Test Cases", { size: 26, italics: true, after: 0 }),
  cp("", { rule: true, after: 520 }),
  new Table({ width: { size: 8400, type: WidthType.DXA }, columnWidths: metaW, alignment: AlignmentType.CENTER, rows: [
    metaRow("Student name", "N.M.Dimantha Nishshanka"),
    metaRow("Student ID", "00358842"),
    metaRow("Module code", "CI6115"),
    metaRow("Module name", "Programming III - Patterns and Algorithms"),
    metaRow("Assignment", "Coursework 1 (50%)"),
    metaRow("Module leader", "Ms. Karishani Bamunawita"),
    metaRow("Date due", "24 November 2026, 3:55 pm"),
    metaRow("Technology", "Java 17, JavaFX 21, MySQL 8 (JDBC), Maven, PlantUML"),
  ] }),
];

// ------------------------------------------------------------------ document
const footer = (landscape) => {
  const w = landscape ? LANDSCAPE_W : PORTRAIT_W;
  const run = (o) => new TextRun({ font: BODY, size: 20, color: "000000", ...o });
  return new Footer({ children: [new Paragraph({
    tabStops: [{ type: TabStopType.CENTER, position: Math.round(w / 2) }, { type: TabStopType.RIGHT, position: w }],
    children: [run({ text: "SmartStay" }), run({ text: "\tStudent ID: 00358842" }), run({ children: ["\tPage ", PageNumber.CURRENT] })],
  })] });
};

const pageProps = (landscape) => ({
  page: {
    size: { width: A4W, height: A4H, orientation: landscape ? PageOrientation.LANDSCAPE : PageOrientation.PORTRAIT },
    margin: landscape ? LANDSCAPE_MARGIN : PORTRAIT_MARGIN,
  },
});

const heading = (size, extra = {}) => ({
  run: { font: BODY, size, bold: true, color: NAVY },
  paragraph: { spacing: { before: extra.before ?? 240, after: extra.after ?? 120 }, keepNext: true, keepLines: true, ...extra.paragraph },
});

const doc = new Document({
  creator: "Student 00358842",
  title: "SmartStay Hotel Booking System - 358842",
  features: { updateFields: true },
  styles: {
    default: {
      document: { run: { font: BODY, size: 24, color: "000000" }, paragraph: { spacing: { line: 264 } } },
      heading1: heading(32, { before: 0, after: 200, paragraph: { border: { bottom: { style: BorderStyle.SINGLE, size: 12, color: TEAL, space: 4 } } } }),
      heading2: heading(28, { before: 320, after: 120 }),
      heading3: heading(24, { before: 240, after: 100 }),
      heading4: heading(24, { before: 200, after: 80 }),
    },
  },
  numbering: {
    config: [
      { reference: "bullets", levels: [
        { level: 0, format: LevelFormat.BULLET, text: "•", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 400, hanging: 260 } } } },
        { level: 1, format: LevelFormat.BULLET, text: "◦", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 800, hanging: 260 } } } },
      ] },
      { reference: "numbers", levels: [
        { level: 0, format: LevelFormat.DECIMAL, text: "%1.", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 400, hanging: 300 } } } },
        { level: 1, format: LevelFormat.BULLET, text: "◦", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 800, hanging: 260 } } } },
      ] },
    ],
  },
  sections: [
    { properties: { page: { size: { width: A4W, height: A4H }, margin: PORTRAIT_MARGIN } }, children: cover },
    ...sections.map((sec) => ({ properties: pageProps(sec.landscape), footers: { default: footer(sec.landscape) }, children: sec.children })),
  ],
});

// The docx library leaves word/fontTable.xml unreferenced and writes folder entries into the ZIP;
// Word can report either as corruption, so both are fixed before saving.
const JSZip = require("jszip");
Packer.toBuffer(doc).then(async (buf) => {
  const zip = await JSZip.loadAsync(buf);
  const relPath = "word/_rels/document.xml.rels";
  let rels = await zip.file(relPath).async("string");
  if (!rels.includes("fontTable")) {
    rels = rels.replace("</Relationships>", '<Relationship Id="rIdFontTable1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/fontTable" Target="fontTable.xml"/></Relationships>');
  }
  const stylesPath = "word/styles.xml";
  const styles = (await zip.file(stylesPath).async("string"))
    .replace(/<w:color w:val="[0-9A-Fa-f]{6}"/g, '<w:color w:val="000000"')
    .replace(/ w:themeColor="[^"]*"/g, "");
  const clean = new JSZip();
  for (const [name, entry] of Object.entries(zip.files)) {
    if (entry.dir) continue;
    const content = name === relPath ? rels : name === stylesPath ? styles : await entry.async("uint8array");
    clean.file(name, content, { createFolders: false });
  }
  const out = await clean.generateAsync({ type: "nodebuffer", compression: "DEFLATE" });
  fs.writeFileSync(OUT, out);
  console.log(`DOCX written: ${OUT} (${Math.round(out.length / 1024)} KB), ${sections.length} body sections`);
});
