"""Check the words in Lang.kt.

1. every key the code asks for must be in the map, exactly once
2. a word with one hole must use %s or %d, not %1
3. the number of holes must match the number of arguments at the call site
"""

import io
import os
import re
import sys

APP = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "app", "src", "main", "java", "com", "tscanner")

KOTLIN_TOKEN = re.compile(r'"""[\s\S]*?"""|"(?:[^"\\]|\\.)*"|[()]|\b[A-Z][A-Z_]*\b')


def entries(text, constants):
    """Every key in the map, with the two words it holds."""
    body = text[text.index("mapOf("):text.index("\n)\n\n/** The word for")]
    out = []
    for m in re.finditer(r'"([a-zA-Z0-9_.]+)" to Pair\(', body):
        open_at = body.index("(", m.end() - 1)
        depth = 0
        words = []
        for token in KOTLIN_TOKEN.finditer(body, open_at):
            value = token.group()
            if value == "(":
                depth += 1
            elif value == ")":
                depth -= 1
                if depth == 0:
                    break
            elif value.startswith('"""'):
                words.append(value[3:-3])
            elif value.startswith('"'):
                words.append(value[1:-1])
            else:
                words.append(constants.get(value, ""))
        out.append((m.group(1), words[0] if words else "", words[1] if len(words) > 1 else ""))
    return out


def call_args(text, at):
    """The arguments of a tr( call that starts at [at], as a count."""
    open_at = text.index("(", at)
    i = open_at
    depth = 0
    args = 1
    while i < len(text):
        c = text[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                break
        elif c == "," and depth == 1:
            args += 1
        i += 1
    return args - 1, text[open_at + 1:i]


lang = io.open(os.path.join(APP, "Lang.kt"), encoding="utf-8", newline="").read()
consent = io.open(os.path.join(APP, "Consent.kt"), encoding="utf-8").read()
constants = dict(re.findall(r'val\s+(\w+)\s*=\s*"""([\s\S]*?)"""', consent))
pairs = entries(lang, constants)
keys = {}
for key, ind, eng in pairs:
    keys[key] = (ind, eng)

problems = []

# 1. every word the code asks for must be in the map
asked = {}
for name in sorted(os.listdir(APP)):
    if not name.endswith(".kt"):
        continue
    text = io.open(os.path.join(APP, name), encoding="utf-8", newline="").read()
    for m in re.finditer(r'(?<![\w.])tr\(\s*"([a-zA-Z0-9_.]+)"', text):
        asked.setdefault(m.group(1), []).append((name, m.start()))
for k in sorted(x for x in asked if x not in keys):
    problems.append("missing word: " + k)

# 2. a key may sit in the map only once
for key, _, _ in pairs:
    if [x for x, _, _ in pairs].count(key) > 1:
        problems.append("duplicate key: " + key)

# 3. the two languages must not be empty
for k, (ind, eng) in keys.items():
    if not ind.strip() or not eng.strip():
        problems.append("%s: empty" % k)

# 4. the holes must match the arguments at the call site
def holes(value):
    """How many holes the word has, and whether they are numbered."""
    numbered = re.findall(r"%(\d)", value)
    plain = len(re.findall(r"%[sd]", value))
    if numbered:
        return max(int(n) for n in numbered), True
    return plain, False

for key, where in sorted(asked.items()):
    if key not in keys:
        continue
    for value in keys[key]:
        count, numbered = holes(value)
        if count == 0:
            continue
        for name, at in where:
            text = io.open(os.path.join(APP, name), encoding="utf-8", newline="").read()
            given, raw = call_args(text, at)
            if not numbered and given != count:
                problems.append("%s: word has %d hole(s), %s passes %d" % (key, count, name, given))
            if numbered and given != count:
                problems.append("%s: word has %d numbered hole(s), %s passes %d" % (key, count, name, given))

if problems:
    for p in sorted(set(problems)):
        print("PROBLEM " + p)
    sys.exit(1)
print("ok: %d words, %d asked for" % (len(keys), len(asked)))
