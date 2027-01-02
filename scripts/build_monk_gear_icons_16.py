#!/usr/bin/env python3
"""
Generates crisp 16x16 RGBA pixel-art icons for the Monk class weapon & Curios:
  - combat_wraps.png
  - ascetic_prayer_beads.png
  - cracked_bell.png
  - seal_of_initiation.png
"""

from __future__ import annotations

from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "item"


def blank() -> Image.Image:
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def apply_outline(img: Image.Image, color=(20, 18, 22, 255)) -> Image.Image:
    px = img.load()
    out = img.copy()
    opx = out.load()
    for y in range(16):
        for x in range(16):
            if px[x, y][3] == 0:
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and px[nx, ny][3] > 0:
                        opx[x, y] = color
                        break
    return out


def make_combat_wraps() -> Image.Image:
    img = blank()
    px = img.load()
    linen_hi = (212, 204, 184, 255)
    linen_mid = (168, 158, 138, 255)
    linen_sh = (118, 110, 96, 255)
    charcoal = (66, 62, 58, 255)
    leather = (96, 64, 42, 255)
    leather_hi = (128, 88, 56, 255)
    bone = (232, 222, 196, 255)
    gold = (196, 164, 92, 255)

    # Diagonal wrapped gauntlet silhouette from (3,12) up-right to (12,3)
    for x in range(3, 13):
        for y in range(3, 13):
            s = x + y
            d = x - y
            if 11 <= s <= 19 and -5 <= d <= 5:
                # Top-right bone knuckles
                if s >= 17 and (x % 2 == 0):
                    px[x, y] = bone
                elif s in (13, 16):
                    px[x, y] = leather_hi if d < 0 else leather
                elif s == 14 and d in (-1, 1):
                    px[x, y] = gold
                elif (x + y * 2) % 3 == 0:
                    px[x, y] = linen_hi if d <= 0 else linen_mid
                elif (x - y) % 3 == 0:
                    px[x, y] = linen_sh
                else:
                    px[x, y] = charcoal if d > 2 else linen_mid
    # Small cuff hollow at bottom-left
    for p in ((4, 11), (5, 11), (4, 12)):
        px[p[0], p[1]] = (36, 32, 30, 255)
    # Trailing bandage tail
    for p in ((10, 12), (11, 13), (12, 13)):
        px[p[0], p[1]] = linen_sh
    return apply_outline(img)


def make_ascetic_beads() -> Image.Image:
    img = blank()
    px = img.load()
    wood_hi = (120, 86, 62, 255)
    wood_dk = (74, 52, 38, 255)
    bone = (218, 206, 180, 255)
    gold = (198, 168, 96, 255)
    cord = (146, 122, 68, 255)

    # Diagonal oval loop of beads
    beads = [
        (5, 3, wood_hi), (7, 2, bone), (9, 2, wood_hi), (11, 3, wood_dk),
        (12, 5, bone), (12, 7, wood_hi), (11, 9, wood_dk), (9, 10, bone),
        (7, 11, wood_hi), (5, 11, wood_dk), (3, 9, bone), (3, 7, wood_hi),
        (4, 5, wood_dk),
    ]
    for x, y, c in beads:
        px[x, y] = c
        if 0 <= x + 1 < 16 and px[x + 1, y][3] == 0:
            pass
    # Cord links
    for x, y in ((6, 2), (10, 2), (12, 6), (10, 10), (6, 11), (3, 8), (3, 6), (4, 4)):
        if px[x, y][3] == 0:
            px[x, y] = cord
    # Tassel at bottom-left
    px[5, 12] = gold
    px[4, 13] = bone
    px[5, 13] = wood_hi
    px[3, 14] = bone
    px[4, 14] = (164, 152, 128, 255)
    return apply_outline(img)


def make_cracked_bell() -> Image.Image:
    img = blank()
    px = img.load()
    br_hi = (194, 158, 94, 255)
    br_mid = (146, 114, 64, 255)
    br_sh = (96, 74, 44, 255)
    verdi = (88, 106, 86, 255)
    crack = (28, 22, 20, 255)
    cord = (138, 124, 100, 255)
    gold = (210, 178, 98, 255)

    # Top handle ring wrapped in linen
    for p in ((7, 2), (8, 2), (6, 3), (9, 3), (7, 4), (8, 4)):
        px[p[0], p[1]] = cord if p[1] == 2 else (78, 72, 66, 255)
    px[8, 2] = gold
    # Bell body
    rows = {
        5: (6, 9),
        6: (5, 10),
        7: (5, 10),
        8: (5, 10),
        9: (4, 11),
        10: (4, 11),
        11: (3, 12),
        12: (3, 12),
    }
    for y, (x0, x1) in rows.items():
        for x in range(x0, x1 + 1):
            if x <= x0 + 1:
                c = br_hi
            elif x >= x1 - 1:
                c = br_sh
            elif y >= 11:
                c = br_sh if (x % 2 == 0) else verdi
            else:
                c = br_mid if (x + y) % 4 != 0 else br_hi
            px[x, y] = c
    # Prominent jagged crack
    for p in ((9, 7), (8, 8), (9, 9), (8, 10), (9, 11), (10, 12)):
        px[p[0], p[1]] = crack
    # Clapper
    px[7, 13] = br_sh
    px[8, 13] = br_mid
    return apply_outline(img)


def make_seal_of_initiation() -> Image.Image:
    img = blank()
    px = img.load()
    br_hi = (178, 146, 86, 255)
    br_mid = (128, 100, 58, 255)
    br_sh = (82, 64, 38, 255)
    slate = (62, 68, 74, 255)
    slate_hi = (88, 94, 102, 255)
    gold = (224, 192, 110, 255)

    # Ring band (lower oval)
    for y in range(6, 14):
        for x in range(3, 13):
            dx = (x - 7.5) / 4.8
            dy = (y - 9.8) / 3.6
            r = dx * dx + dy * dy
            if 0.38 <= r <= 1.05:
                px[x, y] = br_hi if x < 7 else (br_mid if y < 12 else br_sh)
    # Signet bezel face (top)
    for y in range(3, 8):
        for x in range(5, 11):
            if (x in (5, 10) and y in (3, 7)):
                continue
            if x in (5, 10) or y in (3, 7):
                px[x, y] = br_hi if y <= 4 else br_mid
            else:
                px[x, y] = slate_hi if (x + y) <= 10 else slate
    # Engraved golden-ash monk emblem
    for p in ((7, 4), (8, 4), (6, 5), (9, 5), (7, 6), (8, 6)):
        px[p[0], p[1]] = gold
    return apply_outline(img)


def make_combat_wraps_3d() -> Image.Image:
    """32x32 atlas for the 3D blocky hand-wrap sleeve model (combat_wraps.json)."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()
    linen_hi = (212, 204, 184, 255)
    linen_mid = (168, 158, 138, 255)
    linen_sh = (118, 110, 96, 255)
    charcoal = (66, 62, 58, 255)
    leather_hi = (128, 88, 56, 255)
    leather = (92, 60, 38, 255)
    leather_dk = (58, 38, 24, 255)
    bone_hi = (240, 232, 210, 255)
    bone_sh = (190, 178, 152, 255)
    gold = (204, 172, 96, 255)

    # [0..16, 0..16]: wrapped linen cloth w/ leather straps & gold-ash thread
    for y in range(16):
        for x in range(16):
            if y in (0, 1, 14, 15):
                px[x, y] = leather_hi if y in (0, 14) else leather_dk
            elif y in (6, 7):
                px[x, y] = gold if (x % 3 == 0) else leather
            elif y == 11:
                px[x, y] = gold
            elif (x + y * 2) % 4 == 0:
                px[x, y] = linen_hi
            elif (x - y) % 3 == 0:
                px[x, y] = linen_sh
            elif (x + y) % 5 == 0:
                px[x, y] = charcoal
            else:
                px[x, y] = linen_mid

    # [16..32, 0..16]: darker leather strap + inner cuff
    for y in range(16):
        for x in range(16, 32):
            if y in (4, 11):
                px[x, y] = gold if x % 4 == 0 else leather_hi
            elif (x + y) % 3 == 0:
                px[x, y] = leather_dk
            else:
                px[x, y] = leather

    # [0..16, 16..32]: bone knuckle plates
    for y in range(16, 32):
        for x in range(16):
            if x % 4 == 0:
                px[x, y] = leather_dk
            elif y < 22:
                px[x, y] = bone_hi
            else:
                px[x, y] = bone_sh
    return img


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    icons = {
        "combat_wraps.png": make_combat_wraps(),
        "ascetic_prayer_beads.png": make_ascetic_beads(),
        "cracked_bell.png": make_cracked_bell(),
        "seal_of_initiation.png": make_seal_of_initiation(),
    }
    for name, img in icons.items():
        path = OUT_DIR / name
        img.save(path)
        assert img.size == (16, 16) and img.mode == "RGBA"
        print(f"wrote {path}")
    tex3d = make_combat_wraps_3d()
    p3d = OUT_DIR / "combat_wraps_3d.png"
    tex3d.save(p3d)
    assert tex3d.size == (32, 32) and tex3d.mode == "RGBA"
    print(f"wrote {p3d}")


if __name__ == "__main__":
    main()
