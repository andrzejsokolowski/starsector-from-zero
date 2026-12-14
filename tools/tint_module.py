"""Tints a module picture's deck plates with a leading color, keeping its dark frame and its lights.

0.11.1 (FZ-25 Changes, the author: "Can you make all trading posts yellow? The labs, can you make them purple-ish? Quarters
are blue. Birthing is white. I'm talking about the leading colors"). Run after art-source/modules/process_shapes.py:

    python tools/tint_module.py graphics/from_zero/modules/trading_post.png E0A82E 0.55

Light, gray pixels (the plates) take the color at their own brightness; dark pixels (frames, seams) and pixels that already
have a color (lights, screens) are left mostly as they are.
"""
import sys

import numpy as np
from PIL import Image


def tint(path, hex_color, strength, out=None, value=1.0):
    img = Image.open(path).convert("RGBA")
    a = np.asarray(img).astype(np.float32) / 255.0
    rgb = a[..., :3]
    lum = rgb @ np.array([0.299, 0.587, 0.114], dtype=np.float32)
    mx = rgb.max(axis=2)
    mn = rgb.min(axis=2)
    sat = np.where(mx > 1e-4, (mx - mn) / np.maximum(mx, 1e-4), 0.0)
    color = np.array([int(hex_color[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32) / 255.0
    clum = float(color @ np.array([0.299, 0.587, 0.114], dtype=np.float32))
    # The color at each pixel's own brightness.
    tinted = np.clip(color[None, None, :] * (lum / max(clum, 1e-4))[..., None] * value, 0.0, 1.0)
    # Plates: from a quarter brightness up; gray only.
    light = np.clip((lum - 0.22) / 0.25, 0.0, 1.0)
    gray = np.clip(1.0 - sat / 0.35, 0.0, 1.0)
    w = (strength * light * gray)[..., None]
    rgb2 = rgb * (1.0 - w) + tinted * w
    a[..., :3] = rgb2
    Image.fromarray((a * 255.0 + 0.5).astype(np.uint8), "RGBA").save(out or path)


if __name__ == "__main__":
    if len(sys.argv) < 3:
        print("usage: tint_module.py <png> <RRGGBB> [strength 0..1] [out or -] [value, 1 = same brightness]")
        sys.exit(1)
    out_arg = sys.argv[4] if len(sys.argv) > 4 and sys.argv[4] != "-" else None
    tint(sys.argv[1], sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 0.5, out_arg,
         float(sys.argv[5]) if len(sys.argv) > 5 else 1.0)
