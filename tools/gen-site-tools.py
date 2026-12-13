"""Build the tool list the landing page shows.

The catalogue in the app (Tools.kt) and the words in ToolText.kt are the source
of truth, so the page never drifts from the app. For every tool this writes:
the id, the section it belongs to, the title and a one-line description in
both languages, and the name of the icon file.

Usage: python tools/gen-site-tools.py
"""

import io
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP = os.path.join(ROOT, "app", "src", "main", "java", "com", "tscanner")
OUT = os.path.join(ROOT, "site", "assets")

SECTIONS = ["Capture", "Combine & split", "Arrange pages", "Fill & mark up",
            "Protect & shrink", "Convert", "Automate"]
SECTION_WORDS = [("Ambil", "Capture"), ("Gabung & Pisah", "Combine & split"),
                 ("Atur Halaman", "Arrange pages"), ("Isi & Tandai", "Fill & mark up"),
                 ("Lindungi & Perkecil", "Protect & shrink"), ("Konversi", "Convert"),
                 ("Otomatis", "Automate")]


def read(name):
    return io.open(os.path.join(APP, name), encoding="utf-8").read()


def catalogue():
    """The tools, in the order the app shows them."""
    src = read("Tools.kt")
    body = src[src.index("val TOOLS: List<Tool> = listOf("):]
    pattern = re.compile(r'Tool\(\s*"([A-Za-z]+)",\s*(\d+),\s*"([^"]*)",\s*\n?\s*"([^"]*)"')
    tools = []
    for m in pattern.finditer(body):
        tools.append({"id": m.group(1), "section": int(m.group(2)),
                      "title_en": m.group(3), "desc_en": m.group(4)})
    return tools


def words():
    """The Indonesian titles and descriptions, and the section names."""
    text = read("ToolText.kt")
    titles_block = text[text.index("TOOL_TITLES"):text.index("TOOL_DESCS")]
    descs_block = text[text.index("TOOL_DESCS"):text.index("/** The tool's title")]
    titles = {}
    for m in re.finditer(r'"([A-Za-z]+)" to Pair\("([^"]*)", "([^"]*)"\)', titles_block):
        titles[m.group(1)] = {"id": m.group(2), "en": m.group(3)}
    descs = dict(re.findall(r'"([A-Za-z]+)" to "([^"]*)"', descs_block))
    return titles, descs


def short(text):
    """The first sentence of a description, for a card."""
    text = " ".join(text.split())
    cut = re.search(r"(?<=[.?])\s", text)
    if cut:
        text = text[: cut.start()]
    return text


def main():
    tools = catalogue()
    titles, descs = words()
    out = []
    for tool in tools:
        title = titles.get(tool["id"], {})
        out.append({
            "id": tool["id"],
            "section": tool["section"],
            "icon": tool["id"],
            "title": {"id": title.get("id", tool["title_en"]), "en": title.get("en", tool["title_en"])},
            "desc": {"id": short(descs.get(tool["id"], tool["desc_en"])),
                     "en": short(tool["desc_en"])},
        })
    data = {"sections": [{"id": s[0], "en": s[1]} for s in SECTION_WORDS], "tools": out}
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, "tools.js")
    io.open(path, "w", encoding="utf-8", newline="\n").write(
        "// The tool catalogue of T-Scanner, read from the app's own list.\n"
        "window.TSCANNER_TOOLS = " + json.dumps(data, ensure_ascii=False, indent=1) + ";\n")
    print("tools: %d" % len(out))
    for tool in out:
        if tool["id"] not in titles:
            print("  missing title:", tool["id"])
    print("written:", path)


if __name__ == "__main__":
    main()
