"""Removes small loose specks around a frame picture: bits of background removal left floating beside the hull.

    python tools/clean_islands.py [--min=600] [--write] graphics/from_zero/frames/*.png

Without --write it only reports. A speck is a group of touching visible pixels smaller than --min pixels that is not
the main hull (the biggest group). Plain numpy, no scipy.
"""
import sys
from collections import deque

import numpy as np
from PIL import Image


def label(mask):
    """Groups of touching True pixels (8 neighbours): a label per pixel (0 = none) and each group's size."""
    h, w = mask.shape
    labels = np.zeros((h, w), dtype=np.int32)
    sizes = [0]
    for y0, x0 in zip(*np.nonzero(mask)):
        if labels[y0, x0]:
            continue
        n = len(sizes)
        labels[y0, x0] = n
        q = deque([(y0, x0)])
        count = 0
        while q:
            y, x = q.popleft()
            count += 1
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    yy, xx = y + dy, x + dx
                    if 0 <= yy < h and 0 <= xx < w and mask[yy, xx] and not labels[yy, xx]:
                        labels[yy, xx] = n
                        q.append((yy, xx))
        sizes.append(count)
    return labels, sizes


def grow(mask, steps):
    out = mask.copy()
    for _ in range(steps):
        g = out.copy()
        g[1:, :] |= out[:-1, :]
        g[:-1, :] |= out[1:, :]
        g[:, 1:] |= out[:, :-1]
        g[:, :-1] |= out[:, 1:]
        out = g
    return out


def clean(path, min_px, write):
    im = Image.open(path).convert("RGBA")
    a = np.array(im)
    mask = a[..., 3] > 8
    labels, sizes = label(mask)
    if len(sizes) <= 2:
        print(path, "one piece")
        return
    biggest = int(np.argmax(sizes))
    small = [i for i in range(1, len(sizes)) if sizes[i] < min_px and i != biggest]
    print(path, "pieces", len(sizes) - 1, "specks", len(small), "pixels", sum(sizes[i] for i in small))
    if write and small:
        kill = np.isin(labels, small)
        # Their faint halo too: semi-transparent pixels next to a removed speck.
        kill = kill | (grow(kill, 2) & (a[..., 3] < 250) & ~np.isin(labels, [biggest]))
        a[kill, 3] = 0
        Image.fromarray(a, "RGBA").save(path)


if __name__ == "__main__":
    min_px, write, files = 600, False, []
    for arg in sys.argv[1:]:
        if arg.startswith("--min="):
            min_px = int(arg[6:])
        elif arg == "--write":
            write = True
        else:
            files.append(arg)
    for f in files:
        clean(f, min_px, write)
