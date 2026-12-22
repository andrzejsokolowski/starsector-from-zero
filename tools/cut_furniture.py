"""Cuts a Gemini sheet of furniture (3 columns x 2 rows on flat magenta) into cargo icons.

    python tools/cut_furniture.py <sheet.jpg> <id1> <id2> ... <id6>
    python tools/cut_furniture.py --grid=2x1 <sheet.jpg> <id1> <id2>
    python tools/cut_furniture.py --green ...   (a flat green background, for an item with purple in it)

Each item becomes graphics/icons/cargo/from_zero/<id>.png (80x80, transparent, as Landlordsector's furniture icons)
and a 256 px master in art-source/furniture/<id>.png (art-source is gitignored). Ids are the item ids without "fz_".
"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
ICONS = os.path.join(ROOT, "graphics", "icons", "cargo", "from_zero")
MASTERS = os.path.join(ROOT, "art-source", "furniture")
COLS, ROWS = 3, 2
ICON = 80
FILL = 74  # the item's longer side in the icon, as Landlordsector's pieces


def key_out(rgb):
    """Alpha from how magenta each pixel is, with the magenta spill taken off the soft edges."""
    a = rgb.astype(np.float32)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    magenta = np.minimum(r, b) - g  # about 255 on the background, near 0 or below on the items
    alpha = np.clip((150.0 - magenta) / (150.0 - 60.0), 0.0, 1.0)
    spill = np.clip(np.minimum(r, b) - g, 0, None) * (1.0 - alpha)
    out = np.stack([r - spill, g, b - spill], axis=-1)
    out = np.clip(out, 0, 255)
    return out, alpha


def key_out_green(rgb):
    """The same for a green background."""
    a = rgb.astype(np.float32)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    green = g - np.maximum(r, b)
    alpha = np.clip((150.0 - green) / (150.0 - 60.0), 0.0, 1.0)
    g = np.where(green > 0, np.minimum(g, np.maximum(r, b) + 8), g)
    return np.clip(np.stack([r, g, b], axis=-1), 0, 255), alpha


def cut(sheet_path, ids, cols=COLS, rows=ROWS, key=key_out):
    global COLS, ROWS
    COLS, ROWS = cols, rows
    im = Image.open(sheet_path).convert("RGB")
    rgb, alpha = key(np.array(im))
    h, w = alpha.shape
    os.makedirs(ICONS, exist_ok=True)
    os.makedirs(MASTERS, exist_ok=True)
    for n, item in enumerate(ids):
        if item in ("", "-"):
            continue
        cx, cy = n % COLS, n // COLS
        x0, x1 = cx * w // COLS, (cx + 1) * w // COLS
        y0, y1 = cy * h // ROWS, (cy + 1) * h // ROWS
        cell = alpha[y0:y1, x0:x1]
        ys, xs = np.where(cell > 0.5)
        if len(xs) == 0:
            print("nothing in cell", n + 1, "for", item)
            continue
        bx0, bx1 = xs.min(), xs.max() + 1
        by0, by1 = ys.min(), ys.max() + 1
        pad = 4
        bx0, by0 = max(0, bx0 - pad), max(0, by0 - pad)
        bx1, by1 = min(cell.shape[1], bx1 + pad), min(cell.shape[0], by1 + pad)
        piece = np.dstack([rgb[y0:y1, x0:x1], cell[..., None] * 255.0])[by0:by1, bx0:bx1]
        img = Image.fromarray(piece.astype(np.uint8), "RGBA")
        for size, fill, folder in ((ICON, FILL, ICONS), (256, 236, MASTERS)):
            k = fill / max(img.width, img.height)
            small = img.resize((max(1, round(img.width * k)), max(1, round(img.height * k))), Image.LANCZOS)
            canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
            canvas.alpha_composite(small, ((size - small.width) // 2, (size - small.height) // 2))
            canvas.save(os.path.join(folder, item + ".png"))
        print(item, "from cell", n + 1, "box", (bx1 - bx0, by1 - by0))


if __name__ == "__main__":
    args = sys.argv[1:]
    cols, rows = COLS, ROWS
    key = key_out_green if "--green" in args else key_out
    args = [a for a in args if a != "--green"]
    if args and args[0].startswith("--grid="):
        cols, rows = (int(v) for v in args[0][len("--grid="):].split("x"))
        args = args[1:]
    cut(args[0], args[1:], cols, rows, key)
