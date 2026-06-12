import json
import re
from pathlib import Path

import requests


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/fh6_labsgg_roads.json"


def extract_js_value(html: str, name: str) -> str:
    start = html.index(f"const {name} = ") + len(f"const {name} = ")
    depth = 0
    in_string = False
    escape = False
    for i in range(start, len(html)):
        ch = html[i]
        if in_string:
            if escape:
                escape = False
            elif ch == "\\":
                escape = True
            elif ch == '"':
                in_string = False
            continue
        if ch == '"':
            in_string = True
        elif ch in "[{":
            depth += 1
        elif ch in "]}":
            depth -= 1
        elif ch == ";" and depth == 0:
            return html[start:i]
    raise ValueError(f"Could not parse {name}")


def main() -> None:
    html = requests.get("https://forza.labsgg.com/interactive-map", timeout=30).text
    roads = json.loads(extract_js_value(html, "roads"))
    meta_match = re.search(r"const mapMeta = (\{.*?\});", html)
    if not meta_match:
        raise ValueError("mapMeta not found")
    map_meta = json.loads(meta_match.group(1))
    route_nodes = json.loads(extract_js_value(html, "routeNodes"))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(
        json.dumps(
            {"source": "https://forza.labsgg.com/interactive-map", "mapMeta": map_meta, "roads": roads, "routeNodes": route_nodes},
            separators=(",", ":"),
        ),
        encoding="utf-8",
    )
    print(f"Wrote {OUT} with {len(roads)} roads and {len(route_nodes)} route nodes")


if __name__ == "__main__":
    main()
