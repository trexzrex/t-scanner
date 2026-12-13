"""Checks that every tool in the catalog has an Indonesian title and description."""

import io
import json
import re
import subprocess
import sys

ROOT = r"C:\dev\proyekpdf"
TOOLS = ROOT + r"\app\src\main\java\com\tscanner\Tools.kt"
TEXT = ROOT + r"\app\src\main\java\com\tscanner\ToolText.kt"

src = io.open(TOOLS, encoding="utf-8").read()
body = src[src.index("val TOOLS: List<Tool> = listOf("):]
pattern = re.compile(r'Tool\(\s*"([A-Za-z]+)",\s*(\d+),\s*"([^"]*)",\s*\n?\s*"([^"]*)"')
ids = [m.group(1) for m in pattern.finditer(body)]

text = io.open(TEXT, encoding="utf-8").read()
titles = text[text.index("TOOL_TITLES"):text.index("TOOL_DESCS")]
descs = text[text.index("TOOL_DESCS"):]

missing_titles = [i for i in ids if ('"%s" to' % i) not in titles]
missing_descs = [i for i in ids if ('"%s" to' % i) not in descs]

print("tools:", len(ids))
print("missing titles:", missing_titles)
print("missing descriptions:", missing_descs)
sys.exit(1 if missing_titles or missing_descs else 0)
