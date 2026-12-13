"""Foreman portraits (0.6.0, FZ-54): Gemini pictures to 256x256 PNGs in graphics/from_zero/portraits.

python tools/make_portraits.py <folder with fw_*.png from Gemini>

Each picture is cropped to its centred square and shrunk. The masters are copied to art-source/portraits (gitignored).
"""
import os
import shutil
import sys

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
OUT = os.path.join(ROOT, "graphics", "from_zero", "portraits")
MASTERS = os.path.join(ROOT, "art-source", "portraits")
SIZE = 256


def main():
    src = sys.argv[1]
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(MASTERS, exist_ok=True)
    done = []
    for name in sorted(os.listdir(src)):
        if not (name.startswith("fw_") and name.endswith(".png")):
            continue
        im = Image.open(os.path.join(src, name)).convert("RGB")
        side = min(im.size)
        left = (im.width - side) // 2
        top = (im.height - side) // 2
        im = im.crop((left, top, left + side, top + side)).resize((SIZE, SIZE), Image.LANCZOS)
        im.save(os.path.join(OUT, name), optimize=True)
        shutil.copy(os.path.join(src, name), os.path.join(MASTERS, name))
        done.append(name[:-4])
    print(len(done), "portraits:", ", ".join(done))


if __name__ == "__main__":
    main()
