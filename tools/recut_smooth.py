"""Cuts a frame master again with a smoothed outline (FZ-63): thin bits sticking out of the hull (rail ends, a few
pixels wide in the master) are taken off before the picture is shrunk, so they do not turn into broken specks.

    python tools/recut_smooth.py art-source/frames/spindle_master.png spindle [radius]
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "art-source", "frames"))
from process_frames import cut_green, MAX_SIDE, OUT_DIR  # noqa: E402


def shift_all(m, op):
    out = m.copy()
    for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        s = np.roll(np.roll(m, dy, axis=0), dx, axis=1)
        out = op(out, s)
    return out


def opening(mask, r):
    m = mask.copy()
    for _ in range(r):
        m = shift_all(m, np.logical_and)
    for _ in range(r):
        m = shift_all(m, np.logical_or)
    return m


def main(master, frame_id, r):
    hull = cut_green(Image.open(master))
    a = np.array(hull)
    solid = a[..., 3] > 24
    kept = opening(solid, r)
    # Keep the soft edge where the outline survives; drop what the opening took off.
    a[..., 3] = np.where(kept | (solid & opening(solid, max(1, r - 1))), a[..., 3], 0)
    hull = Image.fromarray(a, "RGBA")
    box = hull.getchannel("A").point(lambda v: 255 if v > 24 else 0).getbbox()
    hull = hull.crop(box)
    k = MAX_SIDE / max(hull.width, hull.height)
    out = hull.resize((max(1, round(hull.width * k)), max(1, round(hull.height * k))), Image.LANCZOS)
    path = os.path.join(OUT_DIR, frame_id + ".png")
    out.save(path, optimize=True)
    print(frame_id, out.size, path)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 3)
