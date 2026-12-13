"""List the sentences that still sit in the source as plain strings.

These are the words that do not change when the language changes, so the screen
they reach has to be checked by hand.
"""

import io
import os
import re

APP = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "app", "src", "main", "java", "com", "tscanner")
FILES = ["Files.kt", "PhoneFiles.kt", "Settings.kt", "Scanner.kt", "HomeScreen.kt",
         "Home.kt", "App.kt", "ToolText.kt", "Shortcuts.kt"]

# a word that starts with a capital and holds a space: a sentence
SENTENCE = re.compile(r'"([A-Z][A-Za-z0-9 ,.!?/:%\'’-]{4,})"')

# strings that are not words on screen
SKIP = ("PdfBox", "T-Scanner", "Barcode", "application/", "text/", "image/", "OK")


def main():
    total = 0
    for name in FILES:
        path = os.path.join(APP, name)
        if not os.path.exists(path):
            continue
        text = io.open(path, encoding="utf-8", newline="").read()
        for no, line in enumerate(text.split("\n"), 1):
            stripped = line.strip()
            if stripped.startswith("//") or stripped.startswith("*"):
                continue
            if "tr(" in line:
                continue
            for m in SENTENCE.finditer(line):
                value = m.group(1)
                if any(value.startswith(s) for s in SKIP):
                    continue
                total += 1
                print("%s:%d %s" % (name, no, stripped[:120]))
    print("--- %d sentences" % total)


if __name__ == "__main__":
    main()
