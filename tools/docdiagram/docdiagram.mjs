#!/usr/bin/env node
// DocDiagram — a tiny diagram language whose output is sized for a Google Docs page.
//
//   node tools/docdiagram/docdiagram.mjs docs/diagrams            # every .docd in a folder
//   node tools/docdiagram/docdiagram.mjs docs/diagrams/x.docd --no-png
//
// Each .docd file becomes <name>.svg (for the repo/README) and <name>.png (for Google Docs).
// The PNG is the page's content width at 2x, so Docs fits it margin-to-margin and it stays sharp.
// No npm dependencies: PNGs are rendered with a local headless Chrome or Edge.
// Language reference: tools/docdiagram/README.md

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';

// ---------------------------------------------------------------- page sizes
// Content area = page minus Google Docs' default 1-inch margins, in CSS px (96 per inch).
const PAGES = {
  'letter':           { w: 624, h: 864 },  // 8.5x11 in  -> 6.5 x 9 in
  'a4':               { w: 602, h: 930 },  // 8.27x11.69 -> 6.27 x 9.69 in
  'letter-landscape': { w: 864, h: 624 },
  'a4-landscape':     { w: 930, h: 602 },
};

// Google-ish palette: soft fills that still print well, dark strokes for contrast.
const COLORS = {
  blue:   { fill: '#E8F0FE', stroke: '#1A73E8' },
  green:  { fill: '#E6F4EA', stroke: '#188038' },
  orange: { fill: '#FEF3E0', stroke: '#E37400' },
  red:    { fill: '#FCE8E6', stroke: '#D93025' },
  purple: { fill: '#F3E8FD', stroke: '#8430CE' },
  teal:   { fill: '#E4F7FB', stroke: '#007B83' },
  gray:   { fill: '#F1F3F4', stroke: '#5F6368' },
};
const SHAPES = new Set(['box', 'round', 'db', 'ext']);
const INK = '#202124', MUTED = '#5F6368', EDGE = '#5F6368';

// Layout constants (CSS px). Font sizes sit near Docs' 11pt body text so the
// diagram reads like the page around it.
const L = {
  pad: 16, titleSize: 16, labelSize: 13, subSize: 11, edgeSize: 11, rowLabelSize: 10,
  rowGap: 72, rowLabelH: 18, slotGap: 28, maxNodeW: 240, minNodeH: 48, nodePadX: 10, nodePadY: 10,
  groupPad: 12,
};

// ---------------------------------------------------------------- parsing
function tokenize(line) {
  const out = [];
  const re = /"((?:[^"\\]|\\.)*)"|(\S+)/g;
  let m;
  while ((m = re.exec(line))) out.push(m[1] !== undefined ? { q: m[1].replace(/\\"/g, '"') } : m[2]);
  return out;
}
const str = (t) => (typeof t === 'object' ? t.q : t);
const isQ = (t) => typeof t === 'object';

// ---------------------------------------------------------------- Mermaid erDiagram import
// Reads entities (columns with PK/FK/UK) and relationships with their cardinalities.
// Cardinality at one end of a relationship: one | zeroOne | many1 | many0.
const CARD = { '||': 'one', '|o': 'zeroOne', 'o|': 'zeroOne', '}|': 'many1', '|{': 'many1', '}o': 'many0', 'o{': 'many0' };
export function parseMermaidEr(src, file) {
  const entities = new Map(), rels = [];
  let cur = null;
  for (const [i, raw] of src.split(/\r?\n/).entries()) {
    const line = raw.trim();
    if (!line || line.startsWith('%%') || line === 'erDiagram') continue;
    let m;
    if (cur) {
      if (line === '}') { cur = null; continue; }
      m = line.match(/^(\S+)\s+(\w+)(?:\s+([A-Z,]+))?(?:\s+"([^"]*)")?/);
      if (!m) throw new Error(`${file}:${i + 1}: cannot read column "${line}"`);
      const keys = m[3] ? m[3].split(',') : [];
      // A column documented as "ref <table>, no DB FK" is a reference the database does not enforce.
      if (!keys.includes('FK') && /^ref\b/.test(m[4] ?? '')) keys.push('FK*');
      cur.cols.push({ type: m[1], name: m[2], keys, comment: m[4] ?? '' });
    } else if ((m = line.match(/^(\w+)\s*\{$/))) {
      cur = { name: m[1], cols: [] };
      entities.set(cur.name, cur);
    } else if ((m = line.match(/^(\w+)\s+([|}o][|o])(--|\.\.)([|o][|{o])\s+(\w+)\s*:\s*"?([^"]*)"?$/))) {
      if (!CARD[m[2]] || !CARD[m[4]]) throw new Error(`${file}:${i + 1}: unknown cardinality in "${line}"`);
      rels.push({ a: m[1], b: m[5], ca: CARD[m[2]], cb: CARD[m[4]], dashed: m[3] === '..', label: m[6] });
    }
  }
  return { entities, rels };
}

const EDGE_OPS = { '->': {}, '-->': { dashed: true }, '<->': { both: true }, '<-->': { both: true, dashed: true } };

export function parse(src, file = '<input>') {
  const d = { page: 'letter', width: null, title: null, caption: null, font: 'Arial', rows: [], groups: [], edges: [], nodes: new Map(),
    er: null, columns: 'keys', skip: [], legend: false };
  let row = null;
  const fail = (n, msg) => { throw new Error(`${file}:${n}: ${msg}`); };
  const stepArg = (tok, n) => {
    const s = tok === undefined ? '' : str(tok);
    if (!/^[0-9A-Za-z]{1,2}$/.test(s)) fail(n, 'step needs a short number or letter, e.g. step 3');
    return s;
  };

  src.split(/\r?\n/).forEach((raw, i) => {
    const n = i + 1;
    const line = raw.replace(/(^|\s)#.*$/, '').trimEnd();
    if (!line.trim()) return;
    const indented = /^\s/.test(line);
    const t = tokenize(line.trim());
    const kw = str(t[0]);

    // Edge: a -> b "label" [color] [dashed] [step N]
    if (t.length >= 3 && EDGE_OPS[str(t[1])]) {
      const e = { from: str(t[0]), to: str(t[2]), label: null, color: null, step: null, ...EDGE_OPS[str(t[1])], line: n };
      for (let k = 3; k < t.length; k++) {
        const x = t[k];
        if (isQ(x)) e.label = x.q;
        else if (COLORS[x]) e.color = COLORS[x].stroke;
        else if (x === 'dashed') e.dashed = true;
        else if (x === 'step') e.step = stepArg(t[++k], n);
        else fail(n, `unknown edge option "${x}"`);
      }
      d.edges.push(e);
      return;
    }

    if (!indented) {
      switch (kw) {
        case 'page':
          if (PAGES[str(t[1])]) d.page = str(t[1]);
          else if (/^\d+(px)?$/.test(str(t[1]))) d.width = parseInt(str(t[1]), 10);
          else fail(n, `page must be one of ${Object.keys(PAGES).join(', ')} or a width like 600px`);
          return;
        case 'title': d.title = str(t[1]); return;
        case 'caption': d.caption = str(t[1]); return;
        case 'er': {
          // er "path/to/file.mmd": rows may then place its tables by name; relationships come along.
          const p = path.resolve(path.dirname(file), str(t[1] ?? ''));
          if (!fs.existsSync(p)) fail(n, `cannot find ER file ${p}`);
          d.er = parseMermaidEr(fs.readFileSync(p, 'utf8'), p);
          return;
        }
        case 'columns':
          if (!['keys', 'all', 'none'].includes(str(t[1] ?? ''))) fail(n, 'columns must be keys, all or none');
          d.columns = str(t[1]);
          return;
        case 'skip':
          // skip a b: leave out the relationship(s) between two tables
          if (t.length !== 3) fail(n, 'skip needs two table names, e.g. skip users orders');
          d.skip.push([str(t[1]), str(t[2])]);
          return;
        case 'legend': d.legend = true; return;
        case 'rowgap':
          if (!/^\d+$/.test(str(t[1] ?? ''))) fail(n, 'rowgap needs a number of px, e.g. rowgap 96');
          d.rowGap = parseInt(str(t[1]), 10);
          return;
        case 'font': d.font = t.slice(1).map(str).join(' '); return;
        case 'row':
          row = { label: t[1] ? str(t[1]) : null, items: [] };
          d.rows.push(row);
          return;
        case 'group': {
          // group <id> "Label" : a b c   (id optional)
          const colon = t.findIndex((x) => x === ':');
          if (colon < 0) fail(n, 'group needs ":" before its members, e.g. group "Cloud" : api db');
          const head = t.slice(1, colon);
          const g = { label: str(head.find(isQ) ?? ''), color: null, members: t.slice(colon + 1).map(str), line: n };
          for (const x of head) if (!isQ(x) && COLORS[x]) g.color = COLORS[x].stroke;
          d.groups.push(g);
          return;
        }
      }
      fail(n, `unknown statement "${kw}" (node lines must be indented under a row)`);
    }

    // Indented: a node (or "_" spacer) in the current row.
    if (!row) fail(n, 'node outside a row — add a "row" line above it');
    if (kw === '_') { row.items.push(null); return; }
    if (d.nodes.has(kw)) fail(n, `node "${kw}" defined twice`);
    const node = { id: kw, label: kw, sub: null, shape: 'box', color: COLORS.gray, line: n };
    let k = 1;
    if (isQ(t[k])) node.label = t[k++].q;
    while (k < t.length) {
      const x = t[k++];
      if (x === 'sub') { if (!isQ(t[k])) fail(n, 'sub needs a "quoted" text'); node.sub = t[k++].q; }
      else if (x === 'step') node.step = stepArg(t[k++], n);
      else if (x === 'ref') node.ref = true;
      else if (SHAPES.has(x)) node.shape = x;
      else if (COLORS[x]) node.color = COLORS[x];
      else fail(n, `unknown node option "${str(x)}"`);
    }
    // A table is placed by its name, or by a quoted label (so a "ref" table can appear twice: u2 "users" ref).
    const entName = d.er?.entities.has(node.label) ? node.label : node.id;
    if (d.er?.entities.has(entName)) {
      node.entity = d.er.entities.get(entName);
      node.label = entName;
      if (node.ref) node.color = COLORS.gray;
    } else if (node.ref) fail(n, `"ref" is for ER tables, and "${node.id}" is not in the er file`);
    row.items.push(node);
    d.nodes.set(node.id, node);
  });

  for (const e of d.edges) for (const id of [e.from, e.to]) if (!d.nodes.has(id)) fail(e.line, `edge refers to unknown node "${id}"`);
  for (const g of d.groups) for (const id of g.members) if (!d.nodes.has(id)) fail(g.line, `group refers to unknown node "${id}"`);
  return d;
}

// ---------------------------------------------------------------- text measuring
// Rough Arial advance widths (em). Good enough to wrap; boxes get slack anyway.
function textW(s, size, bold = false) {
  let w = 0;
  for (const c of s) {
    if ('il.,:;|!\'ítj'.includes(c)) w += 0.28;
    else if ('frI()[] /'.includes(c)) w += 0.36;
    else if ('mwMW@'.includes(c)) w += 0.85;
    else if (/[A-Z]/.test(c)) w += 0.68;
    else if (/[0-9]/.test(c)) w += 0.56;
    else w += 0.53;
  }
  return w * size * (bold ? 1.07 : 1);
}
function wrap(text, size, maxW, bold) {
  const lines = [];
  for (const para of text.split('\\n')) {
    let cur = '';
    for (const word of para.split(/\s+/).filter(Boolean)) {
      const next = cur ? `${cur} ${word}` : word;
      if (cur && textW(next, size, bold) > maxW) { lines.push(cur); cur = word; } else cur = next;
    }
    lines.push(cur);
  }
  return lines;
}
// ER relationships between tables placed on a page are drawn automatically, not between two
// "ref" tables (those belong to another page). When a table is placed more than once, each
// relationship goes to the nearest pair of copies. Runs after layout, which it needs for distances.
function addErEdges(d) {
  const byName = new Map();
  for (const n of d.nodes.values()) if (n.entity) byName.set(n.entity.name, [...(byName.get(n.entity.name) ?? []), n]);
  const skipped = (a, b) => d.skip.some(([x, y]) => (x === a && y === b) || (x === b && y === a));
  const added = [];
  for (const r of d.er.rels) {
    if (skipped(r.a, r.b)) continue;
    let best = null;
    for (const A of byName.get(r.a) ?? []) for (const B of byName.get(r.b) ?? []) {
      if (A.ref && B.ref) continue;
      if (r.a === r.b && A !== B) continue;
      // Prefer copies whose straight line crosses no other table, then the shortest line.
      const dist = Math.hypot(A.cx - B.cx, A.cy - B.cy) + 100000 * crossings(d, A, B);
      if (!best || dist < best.dist) best = { A, B, dist };
    }
    if (best) added.push({ from: best.A.id, to: best.B.id, label: r.label, color: null, step: null, dashed: r.dashed, er: { from: r.ca, to: r.cb } });
  }
  // Name a relationship only when the line alone is ambiguous: two links between the same tables, or a self-link.
  const k = (e) => [e.from, e.to].sort().join(' ');
  const count = new Map();
  for (const e of added) count.set(k(e), (count.get(k(e)) ?? 0) + 1);
  for (const e of added) if (e.from !== e.to && count.get(k(e)) < 2) e.label = null;
  d.edges.push(...added);
}

// How many other nodes the straight line between two nodes passes through (sampled).
function crossings(d, A, B) {
  let hits = 0;
  for (const n of d.nodes.values()) {
    if (n === A || n === B) continue;
    for (let i = 1; i < 60; i++) {
      const x = A.cx + (B.cx - A.cx) * i / 60, y = A.cy + (B.cy - A.cy) * i / 60;
      if (Math.abs(x - n.cx) < n.w / 2 + 2 && Math.abs(y - n.cy) < n.h / 2 + 2) { hits++; break; }
    }
  }
  return hits;
}

// ER table geometry (px).
const ER = { head: 24, line: 15, tagW: 30, foot: 12, spread: 7, slotGap: 64 };

// Crow's-foot symbol at point (px,py) where a line meets a table; (ux,uy) points into the table.
function crowsFoot(px, py, ux, uy, kind, color) {
  const nx = -uy, ny = ux;                         // perpendicular
  const at = (dist) => [px - ux * dist, py - uy * dist];
  const bar = (dist) => { const [x, y] = at(dist); return `M${(x + nx * 6).toFixed(1)},${(y + ny * 6).toFixed(1)} L${(x - nx * 6).toFixed(1)},${(y - ny * 6).toFixed(1)}`; };
  const crow = () => {
    const [ax, ay] = at(ER.foot);
    return [1, 0, -1].map((s) => `M${ax.toFixed(1)},${ay.toFixed(1)} L${(px + nx * ER.spread * s).toFixed(1)},${(py + ny * ER.spread * s).toFixed(1)}`).join(' ');
  };
  const ring = (dist) => { const [x, y] = at(dist); return `<circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="4" fill="#fff" stroke="${color}" stroke-width="1.5"/>`; };
  const paths = { one: [bar(7), bar(12)], zeroOne: [bar(7)], many1: [crow(), bar(16)], many0: [crow()] }[kind];
  const rings = { zeroOne: ring(17), many0: ring(20) }[kind] ?? '';
  return `<path d="${paths.join(' ')}" stroke="${color}" stroke-width="1.5" fill="none"/>${rings}`;
}

// A table: coloured header with the name, then key tag | column | type per line.
// A "ref" table (defined on another page) is a dashed header only.
function entitySvg(node, x, y) {
  const { fill, stroke } = node.color, w = node.w, h = node.h;
  const out = [`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="4" fill="#fff" stroke="${stroke}" stroke-width="1.5"${node.ref ? ' stroke-dasharray="5 3"' : ''}/>`];
  const headH = node.cols.length ? ER.head : h;
  out.push(`<path d="M${x + 0.75},${y + headH} V${y + 4} a3.25,3.25 0 0 1 3.25,-3.25 H${x + w - 4} a3.25,3.25 0 0 1 3.25,3.25 V${y + headH} z" fill="${fill}"/>`);
  if (node.cols.length) out.push(`<line x1="${x}" y1="${y + headH}" x2="${x + w}" y2="${y + headH}" stroke="${stroke}" stroke-width="1"/>`);
  let hs = 12; // shrink long table names to fit the header
  while (hs > 9 && textW(node.label, hs, true) > w - 10) hs -= 0.5;
  out.push(`<text x="${x + w / 2}" y="${y + headH / 2 + 4.5}" text-anchor="middle" font-size="${hs}" font-weight="bold" fill="${node.ref ? MUTED : INK}">${esc(node.label)}</text>`);
  node.cols.forEach((c, i) => {
    const ly = y + ER.head + 3 + i * ER.line + 11;
    const tag = c.keys.filter((k) => k !== 'UK' || c.keys.length === 1).join(' ') || '';
    const isPk = c.keys.includes('PK');
    if (tag) out.push(`<text x="${x + 6}" y="${ly}" font-size="8.5" font-weight="bold" fill="${stroke}">${esc(tag)}</text>`);
    const nameX = x + ER.tagW + 6;
    out.push(`<text x="${nameX}" y="${ly}" font-size="11" fill="${INK}"${isPk ? ' font-weight="bold"' : ''}>${esc(c.name)}</text>`);
    // Type only when it fits beside the name.
    if (nameX + textW(c.name, 11, isPk) + 8 + textW(c.type, 10) < x + w - 6) {
      out.push(`<text x="${x + w - 6}" y="${ly}" text-anchor="end" font-size="10" fill="${MUTED}">${esc(c.type)}</text>`);
    }
  });
  return out.join('');
}

// Legend for crow's-foot ends, drawn under ER diagrams with "legend".
function erLegend(x, y, W) {
  const items = [['one', 'exactly one'], ['zeroOne', 'zero or one'], ['many1', 'one or many'], ['many0', 'zero or many']];
  const step = (W - 2 * x) / items.length;
  return items.map(([k, label], i) => {
    const x0 = x + i * step, xe = x0 + 40;
    return `<line x1="${x0}" y1="${y}" x2="${xe}" y2="${y}" stroke="${EDGE}" stroke-width="1.5"/>` + crowsFoot(xe, y, 1, 0, k, EDGE) +
      `<rect x="${xe}" y="${y - 8}" width="7" height="16" rx="1.5" fill="${COLORS.gray.fill}" stroke="${MUTED}" stroke-width="1"/>` +
      `<text x="${xe + 14}" y="${y + 4}" font-size="11" fill="${INK}">${label}</text>`;
  }).join('');
}

// Numbered circle, used to tie boxes and edges to a numbered list in the doc text.
const BADGE_R = 9;
const badge = (cx, cy, n, color) =>
  `<circle cx="${cx.toFixed(1)}" cy="${cy.toFixed(1)}" r="${BADGE_R}" fill="${color}" stroke="#fff" stroke-width="1.5"/>` +
  `<text x="${cx.toFixed(1)}" y="${(cy + 4).toFixed(1)}" text-anchor="middle" font-size="11" font-weight="bold" fill="#fff">${esc(String(n))}</text>`;
const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

// ---------------------------------------------------------------- layout + render
export function render(d) {
  const page = PAGES[d.page];
  const W = d.width ?? page.w;
  const inner = W - 2 * L.pad;
  let y = L.pad;
  const parts = [];
  const obstacles = []; // [x0, y0, x1, y1] boxes edge labels must avoid

  if (d.title) {
    parts.push(`<text x="${L.pad}" y="${y + L.titleSize}" font-size="${L.titleSize}" font-weight="bold" fill="${INK}">${esc(d.title)}</text>`);
    y += L.titleSize + 18;
  }

  // Place nodes: each row is split into equal slots, boxes centered in their slot.
  for (const [ri, row] of d.rows.entries()) {
    if (ri > 0) y += d.rowGap ?? L.rowGap;
    else if (d.er && row.items.some((n) => n && d.er.rels.some((r) => r.a === r.b && r.a === n.label))) y += 34; // self-loop room
    if (row.label) {
      obstacles.push([L.pad, y - 2, L.pad + textW(row.label.toUpperCase(), L.rowLabelSize, true) * 1.1 + 4, y + L.rowLabelH - 2]);
      parts.push(`<text x="${L.pad}" y="${y + L.rowLabelSize}" font-size="${L.rowLabelSize}" font-weight="bold" letter-spacing="0.6" fill="${MUTED}">${esc(row.label.toUpperCase())}</text>`);
      y += L.rowLabelH;
    }
    const slots = Math.max(row.items.length, 1);
    const slotW = inner / slots;
    // ER pages need wider gaps: both crow's-foot ends must fit between neighbouring tables.
    const nodeW = Math.min(slotW - (d.er ? ER.slotGap : L.slotGap), L.maxNodeW);
    let rowH = L.minNodeH;
    for (const [si, node] of row.items.entries()) {
      if (!node) continue;
      const tw = nodeW - 2 * L.nodePadX;
      node.lines = wrap(node.label, L.labelSize, tw, true);
      node.subLines = node.sub ? wrap(node.sub, L.subSize, tw, false) : [];
      node.w = nodeW;
      node.cx = L.pad + slotW * si + slotW / 2;
      if (node.entity) {
        // Table: header + one line per shown column. "keys" leaves out plain columns and the
        // created_by / updated_by audit links (er.mmd draws no relationship for those).
        const all = node.entity.cols;
        node.cols = node.ref || d.columns === 'none' ? []
          : d.columns === 'all' ? all
          : all.filter((c) => c.keys.length && !['created_by', 'updated_by'].includes(c.name));
        node.h = ER.head + (node.cols.length ? node.cols.length * ER.line + 6 : 0);
      } else {
        node.h = Math.max(L.minNodeH, 2 * L.nodePadY + node.lines.length * 16 + node.subLines.length * 14 + (node.shape === 'db' ? 10 : 0));
      }
      rowH = Math.max(rowH, node.h);
    }
    // Plain boxes stretch to the row height; tables keep their own height, centred in the row.
    for (const node of row.items) if (node) { if (!node.entity) node.h = rowH; node.cy = y + rowH / 2; }
    y += rowH;
  }
  const bodyBottom = y;

  if (d.er) addErEdges(d);

  // Groups first so they sit behind everything.
  const groupSvg = d.groups.map((g) => {
    const ms = g.members.map((id) => d.nodes.get(id));
    const x0 = Math.min(...ms.map((m) => m.cx - m.w / 2)) - L.groupPad;
    const x1 = Math.max(...ms.map((m) => m.cx + m.w / 2)) + L.groupPad;
    const y0 = Math.min(...ms.map((m) => m.cy - m.h / 2)) - L.groupPad - 6;
    const y1 = Math.max(...ms.map((m) => m.cy + m.h / 2)) + L.groupPad;
    const c = g.color ?? MUTED;
    const lw = textW(g.label, L.edgeSize, true) + 10;
    return `<rect x="${x0}" y="${y0}" width="${x1 - x0}" height="${y1 - y0}" rx="10" fill="none" stroke="${c}" stroke-dasharray="5 4"/>` +
      (g.label ? `<rect x="${x0 + 10}" y="${y0 - 8}" width="${lw}" height="16" fill="#fff"/><text x="${x0 + 15}" y="${y0 + 4}" font-size="${L.edgeSize}" font-weight="bold" fill="${c}">${esc(g.label)}</text>` : '');
  });

  // Edges. Several edges between the same pair are fanned out side by side.
  const pairCount = new Map(), pairSeen = new Map();
  const key = (e) => [e.from, e.to].sort().join('\u0000');
  for (const e of d.edges) pairCount.set(key(e), (pairCount.get(key(e)) ?? 0) + 1);
  const markers = new Set();
  const edgeSvg = [], labelSvg = [];
  for (const m of d.nodes.values()) obstacles.push([m.cx - m.w / 2, m.cy - m.h / 2, m.cx + m.w / 2, m.cy + m.h / 2]);
  for (const e of d.edges) {
    const a = d.nodes.get(e.from), b = d.nodes.get(e.to);
    if (a === b) {
      // Self-reference: a loop over the table's top edge, label above it. Keep such a table out of the first row.
      const color = e.color ?? EDGE, top = a.cy - a.h / 2, xs = a.cx + a.w / 2 - 54, xe = a.cx + a.w / 2 - 18;
      edgeSvg.push(`<path d="M${xs},${top} v-20 H${xe} v20" fill="none" stroke="${color}" stroke-width="1.5"${e.dashed ? ' stroke-dasharray="6 4"' : ''}/>`);
      if (e.er) labelSvg.push(crowsFoot(xs, top, 0, 1, e.er.from, color), crowsFoot(xe, top, 0, 1, e.er.to, color));
      if (e.label) {
        const lw = textW(e.label, L.edgeSize) + 8, lx = Math.min((xs + xe) / 2, W - L.pad - lw / 2);
        labelSvg.push(`<rect x="${(lx - lw / 2).toFixed(1)}" y="${top - 38}" width="${lw.toFixed(1)}" height="15" rx="3" fill="#fff"/>` +
          `<text x="${lx.toFixed(1)}" y="${top - 27}" text-anchor="middle" font-size="${L.edgeSize}" fill="${INK}">${esc(e.label)}</text>`);
        obstacles.push([lx - lw / 2, top - 40, lx + lw / 2, top]);
      }
      continue;
    }
    const k = key(e), n = pairCount.get(k), i = pairSeen.get(k) ?? 0;
    pairSeen.set(k, i + 1);
    let dx = b.cx - a.cx, dy = b.cy - a.cy;
    const len = Math.hypot(dx, dy) || 1;
    // Perpendicular offset, always measured in the pair's canonical direction so
    // a->b and b->a fan to opposite sides instead of on top of each other.
    const sign = e.from < e.to ? 1 : -1;
    const off = (i - (n - 1) / 2) * 16 * sign;
    const px = (-dy / len) * off, py = (dx / len) * off;
    const clip = (node, ux, uy) => {
      const t = Math.min(node.w / 2 / Math.abs(ux || 1e-9), node.h / 2 / Math.abs(uy || 1e-9));
      return [node.cx + px + ux * (t + gap), node.cy + py + uy * (t + gap)];
    };
    const gap = e.er ? 0 : 4; // ER lines touch the table so the crow's foot sits on its border
    const ux = dx / len, uy = dy / len;
    const [x1, y1] = clip(a, ux, uy);
    const [x2, y2] = clip(b, -ux, -uy);
    const color = e.color ?? EDGE;
    const mid = `arrow-${color.slice(1)}`;
    const dash = e.dashed ? ' stroke-dasharray="6 4"' : '';
    if (e.er) {
      edgeSvg.push(`<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${color}" stroke-width="1.5"${dash}/>`,
        crowsFoot(x1, y1, -ux, -uy, e.er.from, color), crowsFoot(x2, y2, ux, uy, e.er.to, color));
    } else {
      markers.add(color);
      edgeSvg.push(`<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${color}" stroke-width="1.5"${dash} marker-end="url(#${mid})"${e.both ? ` marker-start="url(#${mid})"` : ''}/>`);
    }
    if (e.label || e.step) {
      const lines = e.label ? wrap(e.label, L.edgeSize, 190, false) : [];
      const bw = e.step ? BADGE_R * 2 + (lines.length ? 4 : 0) : 0; // room for the step badge
      const lw = (lines.length ? Math.max(...lines.map((s) => textW(s, L.edgeSize))) + 8 : 4) + bw;
      const lh = Math.max(lines.length * 13 + 4, e.step ? BADGE_R * 2 + 2 : 0);
      // Candidate spots: on the line at several points, and beside it on either side
      // (sideways for steep lines, above/below for flat ones). Fanned edges try their
      // outer side first so two labels on one pair never stack. First spot that hits
      // no box, no row label and no earlier label wins.
      const side = (t, dir) => {
        const cx = x1 + (x2 - x1) * t, cy = y1 + (y2 - y1) * t;
        return Math.abs(uy) > 0.3
          ? [cx + dir * (lw / 2 + 6 + (lh / 2) * Math.abs(ux / uy)), cy]
          : [cx, cy + dir * (lh / 2 + 6 + (lw / 2) * Math.abs(uy / (ux || 1e-9)))];
      };
      const outer = off === 0 ? 1 : Math.sign(Math.abs(uy) > 0.3 ? -uy * Math.sign(off) : ux * Math.sign(off));
      const ts = [0.5, 0.4, 0.6, 0.3, 0.7];
      const cands = [
        ...(off !== 0 ? ts.map((t) => side(t, outer)) : []),
        ...ts.map((t) => [x1 + (x2 - x1) * t, y1 + (y2 - y1) * t]),
        ...ts.flatMap((t) => [side(t, outer), side(t, -outer)]),
      ];
      const fits = ([cx, cy]) => {
        const r = [cx - lw / 2, cy - lh / 2, cx + lw / 2, cy + lh / 2];
        return r[0] >= 0 && r[2] <= W && !obstacles.some((o) => r[0] < o[2] && r[2] > o[0] && r[1] < o[3] && r[3] > o[1]);
      };
      const [lx, ly] = cands.find(fits) ?? cands[0];
      obstacles.push([lx - lw / 2 - 2, ly - lh / 2 - 2, lx + lw / 2 + 2, ly + lh / 2 + 2]);
      const tx = lx + bw / 2, ty0 = ly - (lines.length * 13) / 2 - 2;
      labelSvg.push(`<rect x="${(lx - lw / 2).toFixed(1)}" y="${(ly - lh / 2).toFixed(1)}" width="${lw.toFixed(1)}" height="${lh}" rx="3" fill="#fff" fill-opacity="0.92"/>` +
        (e.step ? badge(lx - lw / 2 + BADGE_R + 2, ly, e.step, color) : '') +
        lines.map((s, j) => `<text x="${tx.toFixed(1)}" y="${(ty0 + 13 + j * 13).toFixed(1)}" text-anchor="middle" font-size="${L.edgeSize}" fill="${color === EDGE ? INK : color}">${esc(s)}</text>`).join(''));
    }
  }

  // Nodes.
  const nodeSvg = [];
  for (const node of d.nodes.values()) {
    const x = node.cx - node.w / 2, yTop = node.cy - node.h / 2, { fill, stroke } = node.color;
    if (node.entity) { nodeSvg.push(entitySvg(node, x, yTop)); continue; }
    if (node.shape === 'db') {
      const ry = 7;
      nodeSvg.push(`<path d="M${x},${yTop + ry} v${node.h - 2 * ry} a${node.w / 2},${ry} 0 0 0 ${node.w},0 v${-(node.h - 2 * ry)}" fill="${fill}" stroke="${stroke}" stroke-width="1.5"/>` +
        `<ellipse cx="${node.cx}" cy="${yTop + ry}" rx="${node.w / 2}" ry="${ry}" fill="${fill}" stroke="${stroke}" stroke-width="1.5"/>`);
    } else {
      const rx = node.shape === 'round' ? Math.min(node.h / 2, 18) : 6;
      nodeSvg.push(`<rect x="${x}" y="${yTop}" width="${node.w}" height="${node.h}" rx="${rx}" fill="${fill}" stroke="${stroke}" stroke-width="1.5"${node.shape === 'ext' ? ' stroke-dasharray="5 3"' : ''}/>`);
    }
    const textH = node.lines.length * 16 + node.subLines.length * 14;
    let ty = node.cy - textH / 2 + (node.shape === 'db' ? 5 : 0);
    for (const s of node.lines) { nodeSvg.push(`<text x="${node.cx}" y="${(ty + 12).toFixed(1)}" text-anchor="middle" font-size="${L.labelSize}" font-weight="bold" fill="${INK}">${esc(s)}</text>`); ty += 16; }
    for (const s of node.subLines) { nodeSvg.push(`<text x="${node.cx}" y="${(ty + 11).toFixed(1)}" text-anchor="middle" font-size="${L.subSize}" fill="${MUTED}">${esc(s)}</text>`); ty += 14; }
    if (node.step) nodeSvg.push(badge(x + 2, yTop + 2, node.step, stroke)); // sits on the top-left corner
  }

  y = bodyBottom + L.pad + (d.groups.length ? L.groupPad : 0); // a group frame reaches below the last row
  if (d.legend) {
    y += 12;
    parts.push(erLegend(L.pad + 8, y, W));
    y += 14;
  }
  if (d.caption) {
    y += 6;
    parts.push(`<text x="${W / 2}" y="${y + 11}" text-anchor="middle" font-size="11" font-style="italic" fill="${MUTED}">${esc(d.caption)}</text>`);
    y += 11 + L.pad;
  }
  const H = Math.ceil(y);

  const defs = [...markers].map((c) => `<marker id="arrow-${c.slice(1)}" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="${c}"/></marker>`).join('');
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" font-family="${esc(d.font)}, Helvetica, sans-serif">` +
    `<defs>${defs}</defs><rect width="100%" height="100%" fill="#fff"/>` +
    [...groupSvg, ...edgeSvg, ...nodeSvg, ...labelSvg, ...parts].join('\n') + '</svg>\n';

  const warnings = [];
  const maxH = d.width ? Infinity : page.h;
  if (H > maxH) warnings.push(`diagram is ${H}px tall; a ${d.page} page only has ${maxH}px of content height — Docs will shrink it. Use fewer rows or a landscape page.`);
  return { svg, width: W, height: H, warnings };
}

// ---------------------------------------------------------------- PNG via headless Chrome/Edge
function findBrowser() {
  if (process.env.DOCDIAGRAM_BROWSER) return process.env.DOCDIAGRAM_BROWSER;
  const c = process.platform === 'win32'
    ? [`${process.env['PROGRAMFILES']}\\Google\\Chrome\\Application\\chrome.exe`, `${process.env['PROGRAMFILES(X86)']}\\Google\\Chrome\\Application\\chrome.exe`,
       `${process.env.LOCALAPPDATA}\\Google\\Chrome\\Application\\chrome.exe`, `${process.env['PROGRAMFILES(X86)']}\\Microsoft\\Edge\\Application\\msedge.exe`]
    : process.platform === 'darwin'
      ? ['/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge']
      : ['/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/chromium-browser', '/usr/bin/microsoft-edge'];
  return c.find((p) => p && fs.existsSync(p));
}

function toPng(svg, width, height, outFile, scale) {
  const browser = findBrowser();
  if (!browser) throw new Error('no Chrome or Edge found for PNG output; set DOCDIAGRAM_BROWSER or use --no-png');
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'docdiagram-'));
  try {
    const html = path.join(tmp, 'd.html');
    fs.writeFileSync(html, `<!DOCTYPE html><html><head><meta charset="utf-8"><style>html,body{margin:0;background:#fff}svg{display:block}</style></head><body>${svg}</body></html>`);
    execFileSync(browser, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', `--user-data-dir=${path.join(tmp, 'profile')}`,
      `--force-device-scale-factor=${scale}`, `--window-size=${width},${height}`, '--default-background-color=FFFFFFFF',
      `--screenshot=${path.resolve(outFile)}`, pathToFileURL(html).href], { stdio: 'ignore', timeout: 60000 });
  } finally {
    fs.rmSync(tmp, { recursive: true, force: true });
  }
}

// ---------------------------------------------------------------- CLI
function main(argv) {
  const opts = { png: true, scale: 2, out: null };
  const inputs = [];
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--no-png') opts.png = false;
    else if (a === '--scale') opts.scale = Number(argv[++i]);
    else if (a === '--out') opts.out = argv[++i];
    else if (a === '-h' || a === '--help') { console.log('usage: docdiagram <file.docd|folder>... [--out dir] [--scale 2] [--no-png]'); return 0; }
    else inputs.push(a);
  }
  const files = inputs.flatMap((p) => fs.statSync(p).isDirectory()
    ? fs.readdirSync(p).filter((f) => f.endsWith('.docd')).map((f) => path.join(p, f)) : [p]);
  if (!files.length) { console.error('no .docd files given'); return 1; }

  let status = 0;
  for (const f of files) {
    try {
      const d = parse(fs.readFileSync(f, 'utf8'), f);
      const { svg, width, height, warnings } = render(d);
      const base = path.join(opts.out ?? path.dirname(f), path.basename(f, '.docd'));
      fs.mkdirSync(path.dirname(base), { recursive: true });
      fs.writeFileSync(`${base}.svg`, svg);
      if (opts.png) toPng(svg, width, height, `${base}.png`, opts.scale);
      console.log(`${f} -> ${base}.svg${opts.png ? ` + ${base}.png (${width * opts.scale}x${height * opts.scale})` : ''}`);
      for (const w of warnings) console.warn(`  warning: ${w}`);
    } catch (err) {
      console.error(String(err.message ?? err));
      status = 1;
    }
  }
  return status;
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) process.exitCode = main(process.argv.slice(2));
