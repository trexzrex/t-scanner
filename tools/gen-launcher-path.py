"""Turns the design's T monogram path into the Android launcher foreground.

The design draws a rounded T 24 wide inside a 40x40 tile; the launcher wants the same
T centred in the 108x108 canvas, so the path is scaled and moved in one go.
"""
import re

SRC = "M3.25 0L20.75 0C22.55 0 24 1.41 24 3.12C24 4.85 22.61 6.15 20.8 6.15L16 6.15" \
      "C15.48 6.15 15.15 6.52 15.15 7.04L15.15 20.25C15.15 22.06 13.88 23.5 12 23.5" \
      "C10.12 23.5 8.85 22.06 8.85 20.25L8.85 7.04C8.85 6.52 8.52 6.15 8 6.15L3.2 6.15" \
      "C1.39 6.15 0 4.85 0 3.12C0 1.41 1.45 0 3.25 0Z"

SCALE = 44.0 / 24.0  # the T spans 44 of the 108 canvas, inside the 66 safe zone
OFFSET_X = 32.0
OFFSET_Y = 32.45
ARGS = {"M": 2, "L": 2, "C": 6, "Z": 0}


def fmt(v: float) -> str:
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return s if s else "0"


tokens = re.findall(r"[A-Za-z]|[-+]?\d*\.?\d+(?:[eE][-+]?\d+)?", SRC)
out = []
i = 0
while i < len(tokens):
    cmd = tokens[i]
    i += 1
    n = ARGS[cmd]
    args = [float(v) for v in tokens[i:i + n]]
    i += n
    moved = []
    for k, v in enumerate(args):
        # every pair is x then y
        dx = OFFSET_X if k % 2 == 0 else OFFSET_Y
        moved.append(fmt(v * SCALE + dx))
    out.append(cmd)
    if moved:
        out.extend(moved)

print(" ".join(out))

