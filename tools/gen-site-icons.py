"""Prepare the tool icons for the landing page.

The icons in tools/icons are the ones the app draws: one path per tool on a
24 by 24 grid, stroked. For the web they are cleaned up so they can sit
anywhere: the clip that does nothing is dropped, the parts are unwrapped, and
the stroke colour becomes currentColor so the colour comes from the page.

They are written as markup into a small JavaScript file rather than as image
files, because a stroke of currentColor cannot work inside an <img>: it is
always the same colour there, and it cannot follow the dark theme.

Usage: python tools/gen-site-icons.py
"""

import io
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE = os.path.join(ROOT, "tools", "icons")
TARGET = os.path.join(ROOT, "site", "assets", "icons.js")

TEMPLATE = (
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" '
    'aria-hidden="true" focusable="false">%s</svg>'
)


def clean(svg):
    """Take the drawing out of the file: the paths, with currentColor."""
    # drop the clip and the group that carries it
    svg = re.sub(r"<defs>.*?</defs>", "", svg, flags=re.S)
    svg = re.sub(r"<g[^>]*>", "", svg)
    svg = svg.replace("</g>", "")
    # the clip-path reference would point at nothing now
    svg = re.sub(r'\s+clip-path="url\(#[^"]+\)"', "", svg)
    # the colour comes from the page now
    svg = svg.replace('stroke="#254FC3"', 'stroke="currentColor"')
    # the size comes from the page too
    svg = re.sub(r'\s+width="24"', "", svg)
    svg = re.sub(r'\s+height="24"', "", svg)
    # keep only what draws
    body = "".join(re.findall(r"<path[^>]*/>", svg))
    return TEMPLATE % body


def main():
    icons = {}
    for name in sorted(n for n in os.listdir(SOURCE) if n.endswith(".svg")):
        svg = io.open(os.path.join(SOURCE, name), encoding="utf-8").read()
        icons[name[:-4]] = clean(svg)
    os.makedirs(os.path.dirname(TARGET), exist_ok=True)
    io.open(TARGET, "w", encoding="utf-8", newline="\n").write(
        "// The tool icons of T-Scanner, taken from the drawings the app uses.\n"
        "window.TSCANNER_ICONS = " + json.dumps(icons, ensure_ascii=False, indent=1) + ";\n")
    print("icons: %d" % len(icons))
    print("written:", TARGET)


if __name__ == "__main__":
    main()
