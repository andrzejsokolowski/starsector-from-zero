"""From Zero 0.4.0 interface art.

python tools/make_ui_art.py <starsector folder>

- graphics/from_zero/grades/<property>_<grade>.png: Landlordsector's grade badges (its colors per grade), with the
  letter centered on top and the property's name centered under it (the author, 2026-12-13).
- graphics/from_zero/ui/crew.png: the game's crew icon (graphics/icons/cargo/crew02.png) with the suit painted blue
  (the author: "the vanilla crew, but ... I think blue is best").
"""
import colorsys
import os
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
SIZE = 128
GRADES = ["S+", "S", "A", "B", "C", "D", "E", "F"]
# The same colors as Landlordsector's tools/art-maker/icons.py GRADE_BG (the author's picks there).
GRADE_BG = {"S+": (52, 138, 186), "S": (30, 98, 50), "A": (66, 150, 58), "B": (176, 150, 28), "C": (196, 106, 30),
            "D": (112, 76, 44), "E": (196, 78, 70), "F": (118, 22, 24)}
FG = (225, 230, 220)
# 0.5.0: weight shows as its number (no letter). 0.7.0: Engines (the frame's push in the drive bubble).
PROPERTIES = [("fuel", "EFFICIENCY"), ("stealth", "STEALTH"), ("maintenance", "MAINTENANCE"), ("engines", "ENGINES")]


def font(size):
    for f in ["consolab.ttf", "arialbd.ttf"]:
        p = os.path.join("C:/Windows/Fonts", f)
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def badge(path, letter, word):
    im = Image.new("RGBA", (SIZE, SIZE), GRADE_BG[letter] + (255,))
    d = ImageDraw.Draw(im)
    big = font(78 if len(letter) == 1 else 62)
    b = d.textbbox((0, 0), letter, font=big)
    lw, lh = b[2] - b[0], b[3] - b[1]
    d.text(((SIZE - lw) / 2 - b[0], 14 - b[1]), letter, font=big, fill=FG)
    # One label size for every badge: the longest word sets it.
    size = 26
    small = font(size)
    longest = max((w for _, w in PROPERTIES), key=len)
    while d.textbbox((0, 0), longest, font=small)[2] > SIZE - 14 and size > 10:
        size -= 1
        small = font(size)
    s = d.textbbox((0, 0), word, font=small)
    d.text(((SIZE - (s[2] - s[0])) / 2 - s[0], SIZE - (s[3] - s[1]) - 12 - s[1]), word, font=small, fill=FG)
    im.save(path, optimize=True)


def blue_crew(game, path):
    src = os.path.join(game, "starsector-core", "graphics", "icons", "cargo", "crew02.png")
    im = Image.open(src).convert("RGBA")
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
            # The orange suit (hue about 10 to 45 degrees) becomes blue; skin, visor and grey parts stay.
            if 0.02 <= h <= 0.13 and s > 0.35:
                nr, ng, nb = colorsys.hsv_to_rgb(0.60, min(1.0, s * 0.95), v)
                px[x, y] = (int(nr * 255), int(ng * 255), int(nb * 255), a)
    # No empty margin, square: the icon is drawn small on modules.
    im = im.crop(im.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox())
    side = max(im.width, im.height) + 2
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.alpha_composite(im, ((side - im.width) // 2, (side - im.height) // 2))
    sq.save(path, optimize=True)


def white_crew(game, path):
    """0.7.0: the crew icon in light grays, so a tint shows as that color (a clear yellow for idle crew)."""
    src = os.path.join(game, "starsector-core", "graphics", "icons", "cargo", "crew02.png")
    im = Image.open(src).convert("RGBA")
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            lum = 0.299 * r + 0.587 * g + 0.114 * b
            v = int(min(255, 70 + lum * 0.85))
            px[x, y] = (v, v, v, a)
    im = im.crop(im.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox())
    side = max(im.width, im.height) + 2
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.alpha_composite(im, ((side - im.width) // 2, (side - im.height) // 2))
    sq.save(path, optimize=True)


def weight_icon(path):
    """A scale weight: a trapezoid with a ring on top, white so the game can tint it (the author's sketch)."""
    s = 4
    n = 64 * s
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    white = (255, 255, 255, 255)
    d.polygon([(14 * s, 24 * s), (50 * s, 24 * s), (60 * s, 60 * s), (4 * s, 60 * s)], fill=white)
    d.ellipse([22 * s, 4 * s, 42 * s, 24 * s], outline=white, width=5 * s)
    im.resize((64, 64), Image.LANCZOS).save(path, optimize=True)


def stability_icon(path):
    """0.21.8 (the author: "use self-made icons for stability"): a balance on a stand, white so the game can tint it."""
    s = 4
    n = 64 * s
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    white = (255, 255, 255, 255)

    def p(*xy):
        return [v * s for v in xy]

    d.ellipse(p(28, 4, 36, 12), fill=white)
    d.rectangle(p(30, 10, 34, 54), fill=white)
    d.polygon(p(18, 54, 46, 54, 50, 61, 14, 61), fill=white)
    d.rectangle(p(6, 14, 58, 18), fill=white)
    for cx in (11, 53):
        d.line(p(cx, 18, cx - 8, 38), fill=white, width=2 * s)
        d.line(p(cx, 18, cx + 8, 38), fill=white, width=2 * s)
        d.chord(p(cx - 10, 30, cx + 10, 46), 0, 180, fill=white)
    im.resize((64, 64), Image.LANCZOS).save(path, optimize=True)


def cargo_icon(path):
    """0.21.8 (the author: "self-made icons ... for the fleet space (cargo, not hauler)"): three crates stacked, white."""
    s = 4
    n = 64 * s
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    white = (255, 255, 255, 255)
    clear = (0, 0, 0, 0)
    for x0, y0 in ((4, 34), (34, 34), (19, 6)):
        x1, y1 = x0 + 26, y0 + 25
        d.rectangle([x0 * s, y0 * s, x1 * s, y1 * s], fill=white)
        # A wooden crate: its frame, open inside, one brace corner to corner.
        d.rectangle([(x0 + 4) * s, (y0 + 4) * s, (x1 - 4) * s, (y1 - 4) * s], fill=clear)
        d.line([(x0 + 4) * s, (y1 - 4) * s, (x1 - 4) * s, (y0 + 4) * s], fill=white, width=4 * s)
    im.resize((64, 64), Image.LANCZOS).save(path, optimize=True)


def main():
    game = sys.argv[1]
    out = os.path.join(ROOT, "graphics", "from_zero", "grades")
    os.makedirs(out, exist_ok=True)
    for old in os.listdir(out):
        if old.startswith("weight_"):
            os.remove(os.path.join(out, old))
    for prop, word in PROPERTIES:
        for g in GRADES:
            badge(os.path.join(out, "%s_%s.png" % (prop, g.lower().replace("+", "plus"))), g, word)
    ui = os.path.join(ROOT, "graphics", "from_zero", "ui")
    os.makedirs(ui, exist_ok=True)
    blue_crew(game, os.path.join(ui, "crew.png"))
    white_crew(game, os.path.join(ui, "crew_white.png"))
    weight_icon(os.path.join(ui, "weight.png"))
    stability_icon(os.path.join(ui, "stability.png"))
    cargo_icon(os.path.join(ui, "cargo.png"))
    print("badges and crew icon written")


if __name__ == "__main__":
    main()
