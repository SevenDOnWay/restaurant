# DocDiagram

A small text language for box-and-arrow diagrams whose output is sized to fit a **Google Docs page**.
You write a `.docd` file and the compiler writes two files next to it:

| File | Use it for |
|------|------------|
| `name.png` | Google Docs: **Insert → Image → Upload from computer**. It is exactly the page's content width at 2x resolution, so Docs fits it from margin to margin and it stays sharp in print and PDF export. |
| `name.svg` | The repo: link it from Markdown and GitHub renders it. |

```powershell
npm run diagrams
```

That compiles every `.docd` in `docs/diagrams/`. The compiler is a single Node script with no npm dependencies. PNGs are rendered with your installed Chrome or Edge; set `DOCDIAGRAM_BROWSER` to point at another Chromium. Other options:

```powershell
node tools/docdiagram/docdiagram.mjs docs/diagrams/architecture.docd --no-png --out build/
```

## Why it fits Google Docs

- **Width:** the canvas is the page's content width (page minus Docs' default 1-inch margins):
  `letter` 624 px, `a4` 602 px, `letter-landscape` 864 px, `a4-landscape` 930 px (96 px = 1 inch).
- **Height:** the compiler warns when a diagram is taller than one page's content area, because Docs would shrink it.
- **Type:** Arial, the Docs default. Box titles are 13 px and notes 11 px, close to 11 pt body text, so the diagram reads like the text around it.
- **Colours:** soft fills with dark outlines from the Google palette, readable on screen and in black-and-white print.

## Language

```text
# Comments start with "#".
page letter                       # letter | a4 | letter-landscape | a4-landscape | 600px
title "Restaurant system architecture"
caption "Optional note under the diagram"

row "Browsers"                    # a row of boxes; the quoted label is optional
  spa  "React frontend"  sub "Customer screens"  blue round
  _                               # an empty slot, to push boxes left or right
  kds  "Kitchen display"          blue round

row "Data"
  db   "PostgreSQL" sub "Neon"    db purple
  smtp "SMTP server"              ext orange

group "Cloud" green : db smtp      # dashed frame around nodes

spa -> db   "JDBC"                 # arrow
spa --> kds "SSE"                  # dashed arrow
spa <-> smtp "both ways"           # arrow at each end (<--> for dashed)
spa -> kds "alert" red             # coloured edge
spa -> db "save" step 4            # numbered badge, to match a numbered list in the doc
rowgap 96                          # more space between rows (default 72)
```

**Layout.** Rows stack from top to bottom. Each row is split into equal slots, one per item (`_` included), and each box is centred in its slot. Line rows up by giving them the same number of slots. A row with one box puts it in the centre.

**Nodes** are written as `id "Label" [sub "note"] [shape] [colour]`, indented under a `row`. Write `\n` in a label to force a line break; long labels wrap on their own.

- Shapes: `box` (default), `round`, `db` (cylinder), `ext` (dashed outline, for third-party services).
- Colours: `blue`, `green`, `orange`, `red`, `purple`, `teal`, `gray` (default).
- `step 3` puts a numbered badge on the box's corner. On an edge, `step 3` puts it in front of the label.

**Edges** are written as `from OP to ["label"] [colour] [dashed]`, where OP is `->`, `-->`, `<->` or `<-->`. Edges are straight lines between box borders. When several edges join the same two boxes, they are drawn side by side. Each label goes to the first spot that doesn't cover a box or another label.

**Groups** are written as `group "Label" [colour] : id id ...` and draw a dashed frame around the listed nodes. Keep the members next to each other, because the frame is their bounding box.

## ER diagrams from Mermaid

A page can read the tables and relationships from a Mermaid `erDiagram` file, so the diagram never drifts from `database/er.mmd`:

```text
page letter
title "ER diagram 1/4: users and access"
er "../../database/er.mmd"          # path relative to this .docd file
columns keys                        # keys (default): PK/FK/UK columns only | all | none
legend                              # crow's-foot key under the diagram

row
  permissions  blue
  roles        blue
row
  users        teal
  orders       ref                  # defined on another page: dashed header only
  u2 "users"   ref                  # a ref table may be placed twice; links go to the nearest copy
skip users orders                   # leave out a relationship on this page
```

Write a table's name under a row to place it. Relationships between the tables on the page are then drawn automatically, with crow's-foot ends for exactly one, zero or one, one or many, and zero or many. Relationships between two `ref` tables are left out, because they belong to another page. A relationship is named only when the line alone is ambiguous: two links between the same tables, or a self-reference. A self-reference is drawn as a loop over the table.

In `keys` mode, the `created_by` / `updated_by` audit columns are hidden, because `er.mmd` draws no relationship for them. A column documented as `"ref <table>, no DB FK"` is tagged `FK*`, and its relationship is drawn dashed.

Large schemas: split them into one page per domain and place the neighbouring tables from other domains as `ref`. Three columns of tables fit a portrait page.

## Tips

- Two or three rows of two or three boxes fit comfortably on a portrait page. For wider diagrams use `page letter-landscape`, and put the diagram in a landscape section of the doc.
- Edges are straight lines, so an edge that skips a row can cross a box in between. Use `_` slots to keep a clear path.
- After you change a diagram, re-run `npm run diagrams`. In Docs, right-click the image and choose **Replace image** to keep its position.
