"""Rasterize the Android launcher's M/L/C/Z path at its visible 72dp crop."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw


def launcher_mark(size):
    source = Path(__file__).resolve().parents[1] / 'app/src/main/res/drawable/ic_launcher_foreground.xml'
    path = ET.parse(source).getroot().find('path')
    android = '{http://schemas.android.com/apk/res/android}'
    points = []
    for token in re.findall(r'[A-Za-z][^A-Za-z]*', path.get(android + 'pathData').strip()):
        if token == 'Z':
            break
        coords = [(float(v) - 18) * size / 72 for v in token[1:].replace(',', ' ').split()]
        if token[0] in 'ML':
            points.append(tuple(coords))
        elif token[0] == 'C':
            start = points[-1]
            for step in range(1, 33):
                t = step / 32
                s = 1 - t
                points.append(tuple(s**3 * start[i] + 3*s*s*t * coords[i] +
                                    3*s*t*t * coords[i+2] + t**3 * coords[i+4] for i in (0, 1)))
        else:
            raise ValueError(f'Unexpected launcher path command: {token}')
    tile = Image.new('RGBA', (size, size))
    ImageDraw.Draw(tile).polygon(points, fill='#' + path.get(android + 'fillColor')[-6:])
    return tile
