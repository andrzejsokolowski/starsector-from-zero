"""Cuts a Gemini sheet of square trait icons (a grid with thin black gaps) into 128x128 icons (FZ-60).

    python tools/cut_icons.py <sheet.jpg> <cols>x<rows> <id1> <id2> ...

Each icon becomes graphics/from_zero/traits/<id>.png and a 256 px master in art-source/traits/<id>.png.
"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "graphics", "from_zero", "traits")
MASTERS = os.path.join(ROOT, "art-source", "traits")


def trim_dark(img):
    """Takes off dark gap rows and columns at the edges of a cell."""
    a = np.asarray(img.convert("L"), dtype=np.float32)
    rows = np.where(a.mean(axis=1) > 14)[0]
    cols = np.where(a.mean(axis=0) > 14)[0]
    if len(rows) == 0 or len(cols) == 0:
        return img
    return img.crop((cols[0], rows[0], cols[-1] + 1, rows[-1] + 1))


def runs(flat):
    """Start and end of each run of False in a list of flags (the icons between flat gap lines)."""
    out, start = [], None
    for i, f in enumerate(list(flat) + [True]):
        if not f and start is None:
            start = i
        elif f and start is not None:
            if i - start > 20:
                out.append((start, i))
            start = None
    return out


def main(sheet, grid, ids):
    cols, rows = (int(v) for v in grid.split("x"))
    im = Image.open(sheet).convert("RGB")
    w, h = im.size
    a = np.asarray(im.convert("L"), dtype=np.float32)
    # Gap lines are one flat color the whole way across the sheet; icons never are.
    xs = runs(a.std(axis=0) < 6)
    ys = runs(a.std(axis=1) < 6)
    if len(xs) != cols or len(ys) != rows:
        print("gaps not found cleanly (", len(xs), "x", len(ys), "), cutting evenly")
        xs = [(int(i * w / cols), int((i + 1) * w / cols)) for i in range(cols)]
        ys = [(int(i * h / rows), int((i + 1) * h / rows)) for i in range(rows)]
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(MASTERS, exist_ok=True)
    for n, icon in enumerate(ids):
        if icon in ("", "-"):
            continue
        cx, cy = n % cols, n // cols
        cell = im.crop((xs[cx][0], ys[cy][0], xs[cx][1], ys[cy][1]))
        # Square, from the middle, a little inside so no gap line is left.
        s = min(cell.size)
        inset = max(2, s // 40)
        left = (cell.width - s) // 2 + inset
        top = (cell.height - s) // 2 + inset
        cell = cell.crop((left, top, left + s - 2 * inset, top + s - 2 * inset))
        cell.resize((256, 256), Image.LANCZOS).save(os.path.join(MASTERS, icon + ".png"))
        cell.resize((128, 128), Image.LANCZOS).save(os.path.join(OUT, icon + ".png"))
        print(icon, cell.size)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3:])
