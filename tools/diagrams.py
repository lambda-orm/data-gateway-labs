#!/usr/bin/env python3
"""The diagrams of a lab: its schema (schema.svg) and how its parts connect (architecture.svg), from the files of the
lab: lab/lambdaORM.yaml, lab/docker-compose.yaml and lab/data-gateway.config.yaml.

    python3 tools/diagrams.py labs/cli/02-extend-model

Needs PyYAML. The SVGs have a white background of their own, so they read the same in a light or a dark page.
"""
import html
import re
import sys
from pathlib import Path

import yaml

FONT = "-apple-system, 'Segoe UI', Helvetica, Arial, sans-serif"
MONO = "ui-monospace, 'SFMono-Regular', Menlo, Consolas, monospace"
INK, MUTED, LINE, PANEL = "#1f2328", "#57606a", "#d0d7de", "#f6f8fa"
ENTITY = "#4f46e5"
# by engine: its color and its name as people say it
ENGINES = {
    "mariadb": ("#0f766e", "MariaDB"),
    "mysql": ("#0f766e", "MySQL"),
    "postgres": ("#1d4ed8", "PostgreSQL"),
    "mongo": ("#15803d", "MongoDB"),
}
DIALECT_ENGINE = {"MariaDB": "mariadb", "MySQL": "mysql", "PostgreSQL": "postgres", "MongoDB": "mongo"}
BADGES = {"PK": ("#fef3c7", "#b45309"), "UK": ("#dbeafe", "#1d4ed8"), "FK": ("#ede9fe", "#7c3aed")}

STYLE = f"""<style>
      .title {{ font-size: 13px; font-weight: 600; fill: {MUTED}; letter-spacing: .04em; }}
      .head {{ font-size: 14px; font-weight: 600; fill: #ffffff; }}
      .sub {{ font-size: 11px; fill: #e0e7ff; }}
      .name {{ font-size: 13px; fill: {INK}; }}
      .rel {{ font-size: 13px; fill: {ENTITY}; }}
      .type {{ font-size: 12px; fill: {MUTED}; font-family: {MONO}; }}
      .badge {{ font-size: 10px; font-weight: 700; }}
      .note {{ font-size: 12px; fill: {MUTED}; }}
      .text {{ font-size: 13px; fill: {INK}; }}
      .mono {{ font-size: 12px; fill: {INK}; font-family: {MONO}; }}
      .port {{ font-size: 12px; font-weight: 600; fill: #ffffff; font-family: {MONO}; }}
      .file {{ font-size: 12px; font-weight: 600; fill: {INK}; font-family: {MONO}; }}
      .pill {{ font-size: 11px; font-weight: 600; fill: #ffffff; }}
    </style>"""


def esc(text):
    return html.escape(str(text), quote=True)


def width(text, size=13, mono=False):
    """About how wide a text is, in px"""
    return len(str(text)) * size * (0.6 if mono else 0.56)


def svg(w, h, title, body):
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" font-family="{FONT}">\n'
        f"  <title>{esc(title)}</title>\n"
        "  <defs>\n"
        '    <marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">\n'
        f'      <path d="M0,0 L10,5 L0,10 z" fill="{MUTED}"/>\n'
        "    </marker>\n"
        f"    {STYLE}\n"
        "  </defs>\n"
        f'  <rect x="0.5" y="0.5" width="{w - 1}" height="{h - 1}" rx="10" fill="#ffffff" stroke="{LINE}"/>\n'
        + "".join(f"  {line}\n" for line in body)
        + "</svg>\n"
    )


def card(x, y, w, h, color, dashed=False, radius=6):
    """A box with a header of color: its frame and its header (34 px)"""
    dash = ' stroke-dasharray="5 4"' if dashed else ""
    return [
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="#ffffff" stroke="{color}" stroke-width="1.5"{dash}/>',
        f'<path d="M{x},{y + radius} a{radius},{radius} 0 0 1 {radius},-{radius} h{w - 2 * radius} a{radius},{radius} 0 0 1 {radius},{radius} v{34 - radius} h-{w} z" fill="{color}"/>',
    ]


def badge(x, y, kind):
    bg, fg = BADGES[kind]
    return [
        f'<rect x="{x}" y="{y - 12}" width="24" height="15" rx="3" fill="{bg}"/>',
        f'<text class="badge" x="{x + 4}" y="{y - 1}" fill="{fg}">{kind}</text>',
    ]


def type_of(prop):
    kind = prop.get("type", "string")
    if prop.get("length") and kind == "string":
        return f"{kind}({prop['length']})"
    return kind


def engine_of(text):
    for key in ENGINES:
        if key in str(text).lower():
            return key
    return None


def entities_of(condition, names):
    """The entities a condition of a stage takes: entity == "X", entity.in([...]); none: it is not about entities"""
    if not condition:
        return list(names)
    m = re.fullmatch(r'\s*entity\s*==\s*"([^"]+)"\s*', condition)
    if m:
        return [m.group(1)]
    m = re.fullmatch(r"\s*entity\.in\(\[(.*)\]\)\s*", condition)
    if m:
        return re.findall(r'"([^"]+)"', m.group(1))
    return None


# ── schema.svg ────────────────────────────────────────────────────────────────────────────────────────────────────


def entity_rows(entity, entities):
    """The rows of an entity: (badge, name, type, is relation)"""
    pk = entity.get("primaryKey") or []
    uk = entity.get("uniqueKey") or []
    rows = []
    for p in entity.get("properties") or []:
        mark = "PK" if p["name"] in pk else "UK" if uk == [p["name"]] else None
        rows.append((mark, p["name"], type_of(p), False))
    for r in entity.get("relations") or []:
        many = r.get("type") in ("manyToOne", "oneToMany")
        target = r["entity"] + ("[]" if many else "")
        if r.get("composite"):
            target += " ◆"
        rows.append((None, r["name"], target, True))
    return rows


def schema_svg(schema, title):
    domain = schema.get("domain") or {}
    entities = domain.get("entities") or []
    names = [e["name"] for e in entities]
    infra = schema.get("infrastructure") or {}
    sources = {s["name"]: s for s in infra.get("sources") or []}
    stages = infra.get("stages") or []
    cols = min(3, max(1, len(entities)))
    cw, gap, row_h, left, top = 236, 22, 26, 40, 62
    # where each entity is, in the stage that spreads them (more than one source)
    spread = next((s for s in stages if len(s.get("sources") or []) > 1), None)
    place = {}
    if spread:
        for src in spread["sources"]:
            taken = entities_of(src.get("condition"), names)
            for name in taken or []:
                place.setdefault(name, src["name"])
    body = [f'<text class="title" x="{left}" y="38">DOMAIN · lambdaORM.yaml</text>']
    heights = []
    for e in entities:
        n = len(entity_rows(e, entities)) + (1 if e.get("extends") else 0)
        heights.append(34 + 10 + n * row_h + (18 if len(e.get("uniqueKey") or []) > 1 else 0))
    y = top
    bottom = top
    for i in range(0, len(entities), cols):
        row = entities[i : i + cols]
        h_row = max(heights[i : i + cols])
        for j, e in enumerate(row):
            x = left + j * (cw + gap)
            h = heights[i + j]
            abstract = e.get("abstract", False)
            color = "#8c959f" if abstract else ENTITY
            body += card(x, y, cw, h, color, dashed=abstract)
            body.append(f'<text class="head" x="{x + 14}" y="{y + 23}">{esc(e["name"])}</text>')
            if abstract:
                body.append(f'<text class="sub" x="{x + cw - 12}" y="{y + 22}" text-anchor="end">abstract</text>')
            elif e["name"] in place:
                src = sources.get(place[e["name"]], {})
                fill = ENGINES.get(DIALECT_ENGINE.get(src.get("dialect")), ("#24292f",))[0]
                label = place[e["name"]]
                pw = width(label, 11) + 14
                body.append(f'<rect x="{x + cw - pw - 8}" y="{y + 9}" width="{pw}" height="17" rx="8" fill="{fill}" stroke="#ffffff"/>')
                body.append(f'<text class="pill" x="{x + cw - pw / 2 - 8}" y="{y + 21}" text-anchor="middle">{esc(label)}</text>')
            ry = y + 34 + 6 + 17
            if e.get("extends"):
                body.append(f'<text class="note" x="{x + 44}" y="{ry}" font-style="italic">extends {esc(e["extends"])}</text>')
                ry += row_h
            for mark, name, kind, relation in entity_rows(e, entities):
                if mark:
                    body += badge(x + 12, ry, mark)
                cls = "rel" if relation else "name"
                arrow = "↳ " if relation else ""
                body.append(f'<text class="{cls}" x="{x + 44}" y="{ry}">{arrow}{esc(name)}</text>')
                body.append(f'<text class="type" x="{x + cw - 14}" y="{ry}" text-anchor="end">{esc(kind)}</text>')
                ry += row_h
            uk = e.get("uniqueKey") or []
            if len(uk) > 1:
                body.append(f'<text class="note" x="{x + 14}" y="{ry - 4}">UK ({esc(", ".join(uk))})</text>')
        y += h_row + gap
        bottom = y
    grid_w = left + min(cols, len(entities)) * (cw + gap) - gap
    # the stages: where each source is and what it takes
    px = grid_w + 40
    pw = 300
    py = top
    body.append(f'<text class="title" x="{px}" y="38">STAGES · where the data is</text>')
    for st in stages:
        lines = []
        for src in st.get("sources") or []:
            s = sources.get(src["name"], {})
            dialect = s.get("dialect", "")
            taken = entities_of(src.get("condition"), names)
            if taken is None:
                cond = src.get("condition") or ""
                m = re.fullmatch(r'\s*action\s*==\s*"(\w+)"\s*', cond)
                what = ("the reads (select)" if m.group(1) == "select" else f"the {m.group(1)}s") if m else cond
            elif not src.get("condition"):
                what = "every entity"
            else:
                what = ", ".join(taken)
            mapping = s.get("mapping")
            lines.append((src["name"], dialect, what, mapping))
        h = 34 + 12 + len(lines) * 44
        body += card(px, py, pw, h, "#24292f")
        body.append(f'<text class="head" x="{px + 14}" y="{py + 23}">{esc(st["name"])}</text>')
        ly = py + 34 + 24
        for name, dialect, what, mapping in lines:
            color = ENGINES.get(DIALECT_ENGINE.get(dialect), ("#24292f",))[0]
            body.append(f'<circle cx="{px + 18}" cy="{ly - 4}" r="5" fill="{color}"/>')
            extra = f" · mapping {mapping}" if mapping and mapping not in ("default",) else ""
            body.append(f'<text class="text" x="{px + 30}" y="{ly}">{esc(name)} <tspan class="note">{esc(dialect)}{esc(extra)}</tspan></text>')
            body.append(f'<text class="note" x="{px + 30}" y="{ly + 17}">{esc(what)}</text>')
            ly += 44
        py += h + 16
    # the listeners of the application: what they do after an action
    app = schema.get("application") or {}
    listeners = list(app.get("listeners") or [])

    def of_projects(elements):
        for el in elements or []:
            if el.get("type") == "listener":
                listeners.append(el)
            of_projects(el.get("content"))

    for project in app.get("projects") or []:
        of_projects(project.get("content"))
    if listeners:
        body.append(f'<text class="title" x="{px}" y="{py + 18}">LISTENERS</text>')
        py += 30
        for ln in listeners:
            # YAML 1.1 reads the key on as true
            on = ln.get("on") or ln.get(True) or []
            fields = [
                ("on", ", ".join(on) if isinstance(on, list) else str(on)),
                ("when", ln.get("condition") or "always"),
                ("then", (ln.get("after") or ln.get("before") or "").strip()),
            ]
            # each value in lines that fit in the box (mono, about 7.2 px a letter)
            per = int((pw - 70) / 7.2)
            lines = []
            for k, v in fields:
                # cut after a comma or a space, never inside a word
                chunks = [""]
                for token in re.findall(r"[^,\s]+[,\s]*|[,\s]+", v):
                    if chunks[-1] and len(chunks[-1]) + len(token) > per:
                        chunks.append("")
                    chunks[-1] += token
                chunks = [c.rstrip() for c in chunks]
                lines += [(k if i == 0 else "", c) for i, c in enumerate(chunks)]
            h = 34 + 12 + len(lines) * 20
            body += card(px, py, pw, h, "#7c3aed")
            body.append(f'<text class="head" x="{px + 14}" y="{py + 23}">{esc(ln.get("name", "listener"))}</text>')
            ly = py + 34 + 22
            for k, v in lines:
                body.append(f'<text class="note" x="{px + 14}" y="{ly}">{k}</text>')
                body.append(f'<text class="type" x="{px + 56}" y="{ly}">{esc(v)}</text>')
                ly += 20
            py += h + 16
    w = int(px + pw + 30)
    h = int(max(bottom, py) + 24)
    legend = "↳ relation · Target[] many · ◆ composite: exported and imported with its parent"
    body.append(f'<text class="note" x="{left}" y="{h - 14}">{esc(legend)}</text>')
    return svg(w, h + 6, title, body)


# ── architecture.svg ──────────────────────────────────────────────────────────────────────────────────────────────


def architecture_svg(compose, config, schema, route, title):
    services = compose.get("services") or {}
    gateway = services.get("data-gateway") or {}
    databases = [(name, s) for name, s in services.items() if name != "data-gateway"]
    transports = config.get("transports") or {}
    http = (transports.get("http") or {}).get("port", 9291)
    management = (transports.get("management") or {}).get("port", 9292)
    project = compose.get("name", "lab")
    stages = [s["name"] for s in (schema.get("infrastructure") or {}).get("stages") or []]
    sources = (schema.get("infrastructure") or {}).get("sources") or []
    body = []
    # dgw
    body.append('<text class="title" x="30" y="38">YOUR TERMINAL</text>')
    body += card(30, 56, 200, 190, "#24292f", radius=8)
    body.append('<text class="head" x="44" y="79">dgw</text>')
    for i, (flag, value) in enumerate(
        [("--url", f"localhost:{http}/{route}"), ("--admin-url", f"localhost:{management}"), ("--api-key-env", "LAB_API_KEY")]
    ):
        y = 132 + i * 40
        body.append(f'<text class="mono" x="44" y="{y}">{flag}</text>')
        body.append(f'<text class="note" x="44" y="{y + 16}">{esc(value)}</text>')
    body.append('<text class="note" x="44" y="112">profile lab</text>')
    # the gateway
    db_h, db_gap = 116, 14
    stack = len(databases) * db_h + (len(databases) - 1) * db_gap
    gw_h = max(214 if stages else 196, stack)
    gx, gy, gw = 300, 76, 296
    body += card(gx, gy, gw, gw_h, ENTITY, radius=8)
    body.append(f'<text class="head" x="{gx + 14}" y="{gy + 23}">data-gateway</text>')
    for i, (port, label, note) in enumerate(
        [(http, "data", "dgw execute, with the API key"), (management, "management", "login, push, export, import, drop")]
    ):
        y = gy + 48 + i * 44
        body.append(f'<rect x="{gx - 10}" y="{y}" width="64" height="22" rx="4" fill="{ENTITY}"/>')
        body.append(f'<text class="port" x="{gx + 22}" y="{y + 15}" text-anchor="middle">:{port}</text>')
        body.append(f'<text class="text" x="{gx + 66}" y="{y + 8}">{label}</text>')
        body.append(f'<text class="note" x="{gx + 66}" y="{y + 24}">{note}</text>')
        body.append(f'<line x1="230" y1="{y + 11}" x2="{gx - 14}" y2="{y + 11}" stroke="{MUTED}" stroke-width="1.5" marker-end="url(#arrow)"/>')
    sy = gy + 144
    body.append(f'<line x1="{gx + 14}" y1="{sy}" x2="{gx + gw - 14}" y2="{sy}" stroke="{LINE}"/>')
    body.append(f'<text class="text" x="{gx + 14}" y="{sy + 22}">schema {esc(route)}</text>')
    body.append(f'<text class="mono" x="{gx + 14}" y="{sy + 40}">/workspace/{esc(route)}</text>')
    if stages:
        body.append(f'<text class="note" x="{gx + 14}" y="{sy + 60}">stages: {esc(", ".join(stages))}</text>')
    # the databases
    dx, dw = 690, 176
    dy = gy + max(0, (gw_h - stack) // 2)
    for name, s in databases:
        image = s.get("image", "")
        engine = engine_of(image) or engine_of(name)
        color = ENGINES.get(engine, ("#24292f",))[0]
        body += card(dx, dy, dw, db_h, color, radius=8)
        body.append(f'<text class="head" x="{dx + 14}" y="{dy + 23}">{esc(image.replace(":", " "))}</text>')
        port = {"mariadb": "3306", "mysql": "3306", "postgres": "5432", "mongo": "27017"}.get(engine, "")
        mine = [x for x in sources if engine and DIALECT_ENGINE.get(x.get("dialect")) == engine]
        names = [x["name"] for x in mine]
        body.append(f'<text class="note" x="{dx + 14}" y="{dy + 56}">{esc("sources " + ", ".join(names) if names else "")}</text>')
        body.append(f'<text class="mono" x="{dx + 14}" y="{dy + 78}">{esc(name)}:{esc(port)}</text>')
        # the variables of their connections
        var = ", ".join(sorted({v for x in mine for v in re.findall(r"\$\{(\w+)\}", str(x.get("connection", "")))}))
        ay = dy + db_h // 2
        body.append(f'<line x1="{gx + gw}" y1="{ay}" x2="{dx - 4}" y2="{ay}" stroke="{MUTED}" stroke-width="1.5" marker-end="url(#arrow)"/>')
        body.append(f'<text class="note" x="{dx + 14}" y="{dy + 100}">{esc(var)}</text>')
        dy += db_h + db_gap
    # the files of the lab, mounted in the gateway
    mounts = []
    for v in gateway.get("volumes") or []:
        host, target = str(v).split(":")[:2]
        host = host[2:] if host.startswith("./") else host
        name = Path(host).name or "."
        # a file is mounted in a folder: where it goes is that folder
        folder = target if not Path(target).suffix and not Path(target).name.startswith(".") else str(Path(target).parent)
        mounts.append((name if host not in (".", "") else ".", folder))
    fy = gy + gw_h + 48
    chips, x, row_y = [], 302, fy + 38
    for host, target in mounts:
        label = host if host != "." else "lab/"
        cw = max(width(label, 12, True), width("→ " + target, 12)) + 26
        if x + cw > 866:
            x, row_y = 302, row_y + 60
        chips.append((x, row_y, cw, label, target))
        x += cw + 8
    fh = row_y - fy + 66
    body.append(f'<rect x="290" y="{fy}" width="586" height="{fh}" rx="8" fill="{PANEL}" stroke="{MUTED}" stroke-width="1.2"/>')
    body.append(f'<text class="title" x="306" y="{fy + 24}">THE FOLDER lab/ · VOLUMES OF THE GATEWAY</text>')
    for cx, cy, cw, label, target in chips:
        stroke = ENTITY if label in ("lambdaORM.yaml", ".env", "lab/") else LINE
        body.append(f'<rect x="{cx}" y="{cy}" width="{cw}" height="52" rx="6" fill="#ffffff" stroke="{stroke}"/>')
        body.append(f'<text class="file" x="{cx + 12}" y="{cy + 22}">{esc(label)}</text>')
        body.append(f'<text class="note" x="{cx + 12}" y="{cy + 40}">→ {esc(target)}</text>')
    body.append(f'<line x1="{gx + 155}" y1="{fy}" x2="{gx + 155}" y2="{gy + gw_h + 4}" stroke="{MUTED}" stroke-width="1.5" marker-end="url(#arrow)"/>')
    body.append(f'<text class="note" x="{gx + 165}" y="{gy + gw_h + 30}">mounted</text>')
    h = fy + fh + 30
    frame = [
        f'<rect x="262" y="24" width="626" height="{h - 44}" rx="10" fill="none" stroke="#8c959f" stroke-dasharray="6 5"/>',
        f'<text class="title" x="280" y="48">DOCKER COMPOSE · {esc(project)}</text>',
    ]
    return svg(900, h, title, frame + body)


def main(lab_dir):
    lab = Path(lab_dir)
    schema = yaml.safe_load((lab / "lab" / "lambdaORM.yaml").read_text())
    compose = yaml.safe_load((lab / "lab" / "docker-compose.yaml").read_text())
    config = yaml.safe_load((lab / "lab" / "data-gateway.config.yaml").read_text())
    route = ((config.get("orm") or {}).get("schemas") or [{}])[0].get("path", "lab")
    (lab / "schema.svg").write_text(schema_svg(schema, f"The schema of the lab {lab.name}: its entities and where their data is"))
    (lab / "architecture.svg").write_text(
        architecture_svg(compose, config, schema, route, f"The lab {lab.name}: dgw, the Data Gateway, its databases and the files mounted in it")
    )
    print(f"{lab}/schema.svg, {lab}/architecture.svg")


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        main(arg)
