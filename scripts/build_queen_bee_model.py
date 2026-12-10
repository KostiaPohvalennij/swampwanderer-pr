import argparse
import json
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")
GEO_PATH = os.path.join(RES, "geo", "entity", "queen_bee.geo.json")
TEX_PATH = os.path.join(RES, "textures", "entity", "queen_bee.png")
ANIM_PATH = os.path.join(RES, "animations", "entity", "queen_bee.animation.json")


def write_png_rgba(path, width, height, pixels):
    def chunk(tag, data):
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    raw = bytearray()
    for y in range(height):
        raw.append(0)
        row = pixels[y]
        for x in range(width):
            r, g, b, a = row[x]
            raw.extend((r & 255, g & 255, b & 255, a & 255))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def hex_rgba(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def lerp_c(c1, c2, t, a=None):
    t = max(0.0, min(1.0, float(t)))
    out_a = c1[3] if (a is None and len(c1) > 3) else (255 if a is None else a)
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
        int(round(out_a)),
    )


def scale_rgb(c, factor, a=None):
    out_a = c[3] if (a is None and len(c) > 3) else (255 if a is None else a)
    return (
        max(0, min(255, int(round(c[0] * factor)))),
        max(0, min(255, int(round(c[1] * factor)))),
        max(0, min(255, int(round(c[2] * factor)))),
        out_a,
    )


def build_queen_bee_texture():
    """
    Builds a strict 1:1 square-texel pixel-art atlas on a 64x64 logical grid
    (nearest-neighbor upscaled 2x -> 128x128 PNG, zero blur, zero stretching)
    following the exact HEX palette and shading rules of the Forest Fairy / Dryad spec.
    """
    W, H = 64, 64
    img = [[(0, 0, 0, 0) for _ in range(W)] for _ in range(H)]

    # --- Exact HEX Palette from Technical Specification ---
    SKIN_BASE = hex_rgba("#E5BEA6")
    SKIN_SH = hex_rgba("#C4967D")
    SKIN_HI = hex_rgba("#F2D2BD")
    BLUSH = hex_rgba("#DCA28E")
    NOSE = hex_rgba("#C89D84")
    MOUTH = lerp_c(SKIN_BASE, hex_rgba("#B87A68"), 0.38)  # Delicate soft peach-rose hint (never dark/heavy)
    BROW = hex_rgba("#8D6E63")   # Exact spec light-ash-brown eyebrow

    EYE_AMBER = hex_rgba("#9E4700")
    EYE_GOLD = hex_rgba("#FFB300")
    EYE_GOLD_HI = hex_rgba("#FFD54F")
    EYE_WHITE = hex_rgba("#FFF8E1")

    HAIR_BASE = hex_rgba("#E6CE9A")
    HAIR_SH = hex_rgba("#C2A46B")
    HAIR_HI = hex_rgba("#F7E8C3")

    WREATH_DARK = hex_rgba("#2E4A1C")
    WREATH_MID = hex_rgba("#4A7031")
    WREATH_HI = hex_rgba("#689F38")

    TUNIC_BASE = hex_rgba("#2D5A36")
    TUNIC_SH = hex_rgba("#1E3F24")
    TUNIC_HI = hex_rgba("#437A4E")
    LACING = hex_rgba("#4E342E")
    LACING_SH = hex_rgba("#362216")

    BELT_BASE = hex_rgba("#4A3222")
    BELT_SH = hex_rgba("#362216")
    BELT_HI = hex_rgba("#5E402C")

    SKIRT_CHK1 = hex_rgba("#3B6E3C")
    SKIRT_CHK2 = hex_rgba("#558B2F")
    SKIRT_GOLD = hex_rgba("#FFB300")
    SKIRT_GOLD_HI = hex_rgba("#FFE082")
    APRON_BASE = hex_rgba("#254B2D")
    APRON_SH = scale_rgb(APRON_BASE, 0.78)
    APRON_HI = hex_rgba("#31613B")

    BARK_BASE = hex_rgba("#3E2723")
    BARK_SH = hex_rgba("#281815")
    BARK_HI = hex_rgba("#4E342E")

    COMB_CELL_SH = hex_rgba("#CC7400")
    COMB_CELL = hex_rgba("#FFA000")
    COMB_RIB = hex_rgba("#FFCA28")
    COMB_BEVEL = hex_rgba("#FFF59D")

    HORN_BASE = hex_rgba("#5D4037")
    HORN_SH = hex_rgba("#3E2723")
    HORN_HI = hex_rgba("#795548")

    WING_MEM1 = hex_rgba("#F3E5AB", 232)
    WING_MEM2 = hex_rgba("#E6D293", 222)
    WING_VEIN = hex_rgba("#8D6E63", 248)
    WING_EDGE = hex_rgba("#6D4C41", 252)

    # 1. (0, 0, 12, 12): Head Front (12x12 exact pixel grid matching concept3_face_full.png & Section 3!)
    # Eyes at rows 6..7 (rows 5..6 from bottom — strictly below top half, 5 rows of forehead/bangs above!)
    head_front = [
        "hHhhsHHshHhh",  # 0  top parted hair crown
        "hhHhsFFshHhh",  # 1  parted bangs peak
        "hHhsFFFFshHh",  # 2  open forehead highlight (#F2D2BD)
        "hhsFFFFFFshh",  # 3  forehead
        "hsSFFFFFFSsh",  # 4  wide warm forehead
        "hSbbSSSSbbSh",  # 5  thin 2x1 eyebrows (#8D6E63) above 2x2 eyes
        "hlWASSSSAWlh",  # 6  upper 2x2 eye: outer white spark (#FFF8E1) + inner dark amber (#9E4700)
        "hScGSSSSGcSh",  # 7  lower 2x2 eye: warm gold glow + bright honey gold (#FFB300/#FFD54F)
        "hBpSSnnSSpBh",  # 8  1 row below eyes: outer blush (#DCA28E) + 2x1 nose (#C89D84)
        "hSSSSSSSSSSh",  # 9  clean warm skin philtrum
        "hSSSSmmSSSSh",  # 10 2 rows below nose/eyes: subtle muted peach mouth (#C68B78)
        "ssSSSSSSSSss",  # 11 1px warm chin bottom with soft corner shading
    ]
    pal_face = {
        "h": HAIR_BASE,
        "H": HAIR_HI,
        "s": HAIR_SH,
        "F": SKIN_HI,
        "S": SKIN_BASE,
        "d": SKIN_SH,
        "b": BROW,
        "l": hex_rgba("#6D4C41"),
        "W": EYE_WHITE,
        "A": EYE_AMBER,
        "G": EYE_GOLD,
        "c": EYE_GOLD_HI,
        "B": BLUSH,
        "p": lerp_c(SKIN_BASE, BLUSH, 0.5),
        "n": NOSE,
        "m": MOUTH,
    }
    for y, row in enumerate(head_front):
        for x, ch in enumerate(row):
            col = pal_face[ch]
            if y == 11 and ch == "S":
                col = lerp_c(SKIN_BASE, SKIN_SH, 0.35)
            img[y][x] = col

    # 2. (12, 0, 12, 12): Head Side (cheek skin at front 3 cols -> layered vertical blonde strands)
    for y in range(12):
        for x in range(12):
            if x <= 2 and y >= 4:
                img[y][12 + x] = SKIN_SH if y == 11 else (SKIN_BASE if x < 2 else HAIR_SH)
            else:
                stripe = (x + (y // 4)) % 3
                base = HAIR_HI if (y <= 1 or stripe == 0) else (HAIR_BASE if stripe == 1 else HAIR_SH)
                if y == 11:
                    base = lerp_c(base, HAIR_SH, 0.5)
                img[y][12 + x] = base

    # 3. (24, 0, 12, 12): Head Back (vertical blonde hair strands)
    for y in range(12):
        for x in range(12):
            stripe = x % 4
            base = HAIR_HI if stripe == 1 else (HAIR_SH if stripe == 3 else HAIR_BASE)
            if y == 0:
                base = lerp_c(base, HAIR_HI, 0.45)
            elif y >= 10:
                base = lerp_c(base, HAIR_SH, 0.4)
            img[y][24 + x] = base

    # 4. (36, 0, 12, 12): Head Top (+15% top highlight + center parting)
    for y in range(12):
        for x in range(12):
            if x in (5, 6):
                img[y][36 + x] = HAIR_SH if y < 6 else HAIR_BASE
            else:
                stripe = x % 3
                img[y][36 + x] = HAIR_HI if stripe != 2 else HAIR_BASE

    # 5. (48, 0, 12, 12): Head Bottom & Neck (-20% under-chin AO shadow #C4967D)
    for y in range(12):
        for x in range(12):
            t = 0.25 if y < 4 else 0.65
            img[y][48 + x] = lerp_c(SKIN_SH, SKIN_BASE, t * 0.45)

    # 6. (0, 12, 12, 4): 3D Green Leaf Wreath Band (inflate: 0.45, organic waving leaves + dark contour)
    wreath_rows = [
        "..dH..d..Hd.",
        "dHmMdHmMdHmM",
        "mMdHmMdHmMdH",
        ".d..dH..d..d",
    ]
    w_pal = {".": (0, 0, 0, 0), "d": WREATH_DARK, "m": WREATH_MID, "H": WREATH_HI, "M": lerp_c(WREATH_MID, WREATH_HI, 0.5)}
    for y, row in enumerate(wreath_rows):
        for x, ch in enumerate(row):
            img[12 + y][x] = w_pal[ch]

    # 7. (12, 12, 4, 10): Cheek-Framing Front Side Hair Locks (width 2px, stops at collarbone!)
    for y in range(10):
        for x in range(4):
            if y == 9 and x in (0, 3):
                continue
            col = HAIR_HI if x == 1 else (HAIR_SH if x == 3 else HAIR_BASE)
            if y >= 8:
                col = lerp_c(col, HAIR_HI, 0.35)
            img[12 + y][12 + x] = col

    # 8. (16, 12, 12, 12): 3D Back Hair Drape (inflate: 0.35, stepped bottom edge differing by 1-2 px!)
    step_heights = [9, 10, 11, 10, 11, 9, 11, 10, 11, 10, 11, 9]
    for y in range(12):
        for x in range(12):
            if y > step_heights[x]:
                continue
            stripe = x % 3
            col = HAIR_HI if stripe == 1 else (HAIR_SH if stripe == 2 else HAIR_BASE)
            if y == step_heights[x]:
                col = lerp_c(col, HAIR_SH, 0.35)
            elif y <= 1:
                col = lerp_c(col, HAIR_HI, 0.3)
            img[12 + y][16 + x] = col

    # 9. (28, 12, 10, 11): Torso Front (Emerald #2D5A36 + V-neck + #4E342E center lacing + flat collarbone hair tips + AO)
    torso_front = [
        "tHdsSSsdHt",  # 0  collarbone V-neck + subtle flat hair tip at cols 1,8
        "tHdSSSSdHt",  # 1  warm skin V-neck
        "thddSSddht",  # 2  dark green V-collar rim
        "TTtLLLLtTT",  # 3  upper chest highlight (#437A4E) + brown center lacing (#4E342E)
        "TTtlLLltTT",  # 4  bust highlight
        "tttlLLlttt",  # 5  mid emerald (#2D5A36)
        "dddlLLlddd",  # 6  under-bust -20% AO (#1E3F24)
        "tttlLLlttt",  # 7
        "tttlLLlttt",  # 8
        "dddlLLlddd",  # 9  above-belt AO
        "ddddlllddd",  # 10 waist seam AO
    ]
    t_pal = {
        "t": TUNIC_BASE,
        "T": TUNIC_HI,
        "d": TUNIC_SH,
        "L": LACING,
        "l": LACING_SH,
        "S": SKIN_BASE,
        "s": SKIN_SH,
        "H": HAIR_HI,
        "h": HAIR_BASE,
    }
    for y, row in enumerate(torso_front):
        for x, ch in enumerate(row):
            img[12 + y][28 + x] = t_pal[ch]

    # 10. (38, 12, 10, 11): Torso Back & Sides
    for y in range(11):
        for x in range(10):
            if y <= 1:
                col = TUNIC_HI
            elif y >= 9 or x in (0, 9):
                col = TUNIC_SH
            else:
                col = lerp_c(TUNIC_BASE, TUNIC_SH, 0.25 if x in (4, 5) else 0.0)
            img[12 + y][38 + x] = col

    # 11. (48, 12, 10, 5): Leather Corset Belt (inflate: 0.25, #4A3222 + #362216 folds/buckle)
    belt_rows = [
        "ssssssssss",
        "sbbBHBBbbs",
        "sbBBssBBbs",
        "sbbBHBBbbs",
        "ssssssssss",
    ]
    b_pal = {"s": BELT_SH, "b": BELT_BASE, "B": BELT_HI, "H": hex_rgba("#6D4C38")}
    for y, row in enumerate(belt_rows):
        for x, ch in enumerate(row):
            img[12 + y][48 + x] = b_pal[ch]

    # 12. (48, 17, 7, 7) Pauldron Side & (55, 17, 7, 7) Pauldron Top — CRISP GEOMETRIC HONEYCOMB (ZERO NOISE!)
    pauldron_side = [
        "BBBBBBB",
        "BdcRdcR",
        "BccRccR",
        "BRRRRRR",
        "BdcRdcR",
        "BccRccR",
        "RRRRRRR",
    ]
    p_pal = {"B": COMB_BEVEL, "R": COMB_RIB, "c": COMB_CELL, "d": COMB_CELL_SH}
    for y, row in enumerate(pauldron_side):
        for x, ch in enumerate(row):
            c = p_pal[ch]
            img[17 + y][48 + x] = c
            img[17 + y][55 + x] = scale_rgb(c, 1.12)  # +12% brighter top facet

    # 13. (0, 24, 18, 10) Upper Wing & (0, 34, 14, 8) Lower Wing — Crisp 1px Veins & Dragonfly/Bee Cells!
    upper_wing = [
        "..EEEEEEEEEEEEE...",
        ".EmmmmVmmmmVmmmE..",
        "EmmmmmVmmmmVmmmmE.",
        "EVVVVVVVVVVVVVmmE.",
        "EmmmVmmmmVmmmmVmE.",
        ".EmmVmmmmVmmmmVEE.",
        "..EVVVVVVVVVVVmE..",
        "...EmmmVmmmmVmmE..",
        "....EEmmVmmmVEE...",
        "......EEEEEEE.....",
    ]
    lower_wing = [
        "..EEEEEEEEEE..",
        ".EmmmVmmmVmmE.",
        "EmmmmVmmmVmmmE",
        "EVVVVVVVVVVVmE",
        ".EmmVmmmmVmmE.",
        "..EmVmmmmVmEE.",
        "...EEEEEEEE...",
        "..............",
    ]
    for y, row in enumerate(upper_wing):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "E":
                img[24 + y][x] = WING_EDGE
            elif ch == "V":
                img[24 + y][x] = WING_VEIN
            else:
                t = x / 17.0
                img[24 + y][x] = lerp_c(WING_MEM1, WING_MEM2, t)

    for y, row in enumerate(lower_wing):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "E":
                img[34 + y][x] = WING_EDGE
            elif ch == "V":
                img[34 + y][x] = WING_VEIN
            else:
                t = x / 13.0
                img[34 + y][x] = lerp_c(WING_MEM1, WING_MEM2, t)

    # 14. (18, 24, 8, 12): Upper Front Checkered Skirt Flap (2x2 moss checkerboard + golden inner slit & leaf points!)
    front_flap_rows = [
        "dddddddd",  # 0  under-belt -20% AO
        "aabbaabb",  # 1  2x2 moss checkerboard (#3B6E3C & #558B2F)
        "aabbaabb",  # 2
        "bbaabbaa",  # 3
        "bbaabbaa",  # 4
        "gaabbaab",  # 5  golden inner V-slit edge starts
        "ggaabbaa",  # 6
        ".gbbaabb",  # 7
        ".Ggbbaag",  # 8  stepped golden leaf points (#FFB300 / #FFE082)
        "..GgaaGg",  # 9
        "...GG..G",  # 10
        "........",  # 11
    ]
    ff_pal = {
        ".": (0, 0, 0, 0),
        "d": scale_rgb(SKIRT_CHK1, 0.76),
        "a": SKIRT_CHK1,
        "b": SKIRT_CHK2,
        "g": SKIRT_GOLD,
        "G": SKIRT_GOLD_HI,
    }
    for y, row in enumerate(front_flap_rows):
        for x, ch in enumerate(row):
            img[24 + y][18 + x] = ff_pal[ch]

    # 15. (28, 24, 8, 15): Pointed Dark-Green Center Apron (#254B2D)
    for y in range(15):
        for x in range(8):
            dist = abs(x - 3.5)
            cutoff = 14.2 - dist * 1.3
            if y > cutoff:
                continue
            if y == 0 or dist >= 2.8 or y >= cutoff - 0.9:
                img[24 + y][28 + x] = APRON_SH
            elif dist <= 1.0:
                img[24 + y][28 + x] = APRON_HI
            else:
                img[24 + y][28 + x] = APRON_BASE

    # 16. (36, 24, 12, 10): Symmetric 2x2 Checkered Skirt Chevron + Crisp 1px Stepped Gold Hem (Side & Back 1:1!)
    chevron_rows = [
        "dddddddddddd",  # 0  under-belt -20% AO
        "aabbaabbaabb",  # 1  2x2 moss checkerboard
        "aabbaabbaabb",  # 2
        "bbaabbaabbaa",  # 3
        "bbaabbaabbaa",  # 4
        "aabbaabbaabb",  # 5
        "ggbbaabbaagg",  # 6  outer golden step
        "..ggaaaagg..",  # 7  mid golden step
        "....gGGg....",  # 8  center golden chevron point
        "............",  # 9
    ]
    for y, row in enumerate(chevron_rows):
        for x, ch in enumerate(row):
            img[24 + y][36 + x] = ff_pal[ch]

    # 17. (50, 24, 10, 12): Chunky Voxel Bark/Root Tabs (broad 2-3px bark ribbons, NO spiky 1px comb teeth!)
    bark_rows = [
        "ssssssssss",
        "ssbbHHbbss",
        "sbbbHHbbbs",
        "sbbssbbHbs",
        "sbbssbbHbs",
        "bbssbbssbb",
        "bbssbbssbb",
        "bb.sbbssbb",
        "bb..bb..bb",
        "b...bb...b",
        "....b.....",
        "..........",
    ]
    bk_pal = {".": (0, 0, 0, 0), "s": BARK_SH, "b": BARK_BASE, "H": BARK_HI}
    for y, row in enumerate(bark_rows):
        for x, ch in enumerate(row):
            img[24 + y][50 + x] = bk_pal[ch]

    # 18. (0, 44, 5, 15): Arm Base (Green Sleeve -> Bare Hand)
    for y in range(15):
        for x in range(5):
            if y < 11:
                col = TUNIC_SH if (y <= 1 or x in (0, 4)) else TUNIC_BASE
            else:
                col = SKIN_SH if x == 0 else (SKIN_HI if x == 2 else SKIN_BASE)
            img[44 + y][x] = col

    # 19. (6, 44, 5, 7): 3D Leather Forearm Bracer/Cuff (inflate: 0.2, jagged top edge #4E342E)
    for y in range(7):
        for x in range(5):
            if y == 0 and (x % 2 == 1):
                continue
            col = BELT_SH if y in (0, 6) else (BARK_HI if x == 2 else LACING)
            img[44 + y][6 + x] = col

    # 20. (12, 44, 6, 18): Leg Base (Dark green under-skirt shorts top -> AO -> Peach Skin -> Boot Base)
    for y in range(18):
        for x in range(6):
            if y <= 2:
                img[44 + y][12 + x] = TUNIC_SH  # Dark forest under-skirt shorts at hip joint so raw skin never pokes out!
            elif y >= 15:
                img[44 + y][12 + x] = BARK_BASE if y < 17 else BARK_SH
            elif y <= 4:
                img[44 + y][12 + x] = scale_rgb(SKIN_SH, 0.88)
            else:
                col = SKIN_SH if x in (0, 5) else (SKIN_HI if x in (2, 3) else SKIN_BASE)
                img[44 + y][12 + x] = col

    # 21. (19, 44, 6, 4): 3D Boot Cuff (inflate: 0.08, #3E2723)
    for y in range(4):
        for x in range(6):
            if y == 3:
                img[44 + y][19 + x] = BARK_SH
            elif y == 0:
                img[44 + y][19 + x] = BARK_HI if x in (2, 3) else BARK_BASE
            else:
                img[44 + y][19 + x] = BARK_BASE

    # 22. (26, 44, 4, 3): Pointed Elf Ear (darkened at base -> bright tip)
    ear_rows = [
        "sSHH",
        "sSSH",
        "ss..",
    ]
    e_pal = {".": (0, 0, 0, 0), "s": SKIN_SH, "S": SKIN_BASE, "H": SKIN_HI}
    for y, row in enumerate(ear_rows):
        for x, ch in enumerate(row):
            img[44 + y][26 + x] = e_pal[ch]

    # 23. (31, 44, 6, 8): Tree-Branch Horn Wood (#5D4037 base, #3E2723 shadow, #795548 highlight)
    for y in range(8):
        for x in range(6):
            col = HORN_HI if (y == 0 or x == 2) else (HORN_SH if x in (0, 5) else HORN_BASE)
            img[44 + y][31 + x] = col

    # 24. (38, 44, 4, 3): Horn Small Green Leaf (#558B2F / #3B6E3C)
    leaf_rows = [
        ".HH.",
        "HmmH",
        "dmmd",
    ]
    l_pal = {".": (0, 0, 0, 0), "H": WREATH_HI, "m": SKIRT_CHK2, "d": SKIRT_CHK1}
    for y, row in enumerate(leaf_rows):
        for x, ch in enumerate(row):
            img[44 + y][38 + x] = l_pal[ch]

    # 25. (43, 44, 3, 3): Glowing 3x3 Cross-Spark (transparent corners, #FFFFFF center, #FFEB3B rays!)
    spark_rows = [
        ".R.",
        "RCR",
        ".R.",
    ]
    sp_pal = {".": (0, 0, 0, 0), "R": hex_rgba("#FFEB3B"), "C": hex_rgba("#FFFFFF")}
    for y, row in enumerate(spark_rows):
        for x, ch in enumerate(row):
            img[44 + y][43 + x] = sp_pal[ch]

    # 26. (47, 44, 6, 6): Glowing Hanging Honeycomb Lantern (#FFB300 / #FFE082)
    lantern_rows = [
        "HHHHHH",
        "HcoHco",
        "HHHHHH",
        "ocHocH",
        "HHHHHH",
        "oooooo",
    ]
    ln_pal = {"H": SKIRT_GOLD_HI, "c": COMB_BEVEL, "o": SKIRT_GOLD}
    for y, row in enumerate(lantern_rows):
        for x, ch in enumerate(row):
            img[44 + y][47 + x] = ln_pal[ch]

    # Nearest-neighbor 2x upscale -> 128x128 PNG (strict integer pixel blocks, zero blur!)
    img128 = [[img[y // 2][x // 2] for x in range(128)] for y in range(128)]

    # Paint native 128x128 1px-vein enlarged fairy wings:
    # - Upper Wing (42x20) at (52, 104) -> pre-2x UV (26, 52, 21, 10)
    # - Lower Wing (32x16) at (0, 48)   -> pre-2x UV (0, 24, 16, 8)
    def paint_wing_128(ox, oy, ww, wh, is_upper=True):
        for y in range(wh):
            for x in range(ww):
                u = x / float(ww - 1)
                v = (y - wh * 0.46) / (wh * 0.5)
                top_curve = 0.20 + 0.78 * math.sin(u * math.pi * 0.86)
                scallop = 0.05 * math.sin(u * math.pi * (5.0 if is_upper else 4.0))
                bot_curve = -(0.16 + 0.74 * math.sin(u * math.pi * 0.92) * (1.0 - 0.22 * u * u)) + scallop
                if v > top_curve or v < bot_curve:
                    continue
                is_outer = (
                    (v > top_curve - (2.1 / wh))
                    or (v < bot_curve + (2.0 / wh))
                    or (x == ww - 1)
                    or (x == 0 and abs(v) < 0.35)
                )
                v_main1 = abs(y - (wh * 0.34 - u * wh * 0.10)) < 0.55 and u < 0.88
                v_main2 = abs(y - (wh * 0.56 + u * wh * 0.12)) < 0.55 and (0.10 < u < 0.86)
                ribs = (11, 20, 29, 36) if is_upper else (10, 19, 26)
                cross_rib = (x in ribs) and ((wh * 0.22) <= y <= (wh * 0.76))
                if is_outer:
                    img128[oy + y][ox + x] = WING_EDGE
                elif v_main1 or v_main2 or cross_rib:
                    img128[oy + y][ox + x] = WING_VEIN
                else:
                    img128[oy + y][ox + x] = lerp_c(WING_MEM1, WING_MEM2, u)

    for y in range(48, 84):
        for x in range(36):
            img128[y][x] = (0, 0, 0, 0)
    for y in range(104, 126):
        for x in range(52, 98):
            img128[y][x] = (0, 0, 0, 0)
    paint_wing_128(52, 104, 42, 20, is_upper=True)
    paint_wing_128(0, 48, 32, 16, is_upper=False)

    write_png_rgba(TEX_PATH, 128, 128, img128)
    print(f"Wrote crisp 128x128 Dryad/Nymph texture: {TEX_PATH}")


def box_uv_dict(u, v, uw, vh):
    return {
        "north": {"uv": [u, v], "uv_size": [uw, vh]},
        "south": {"uv": [u, v], "uv_size": [uw, vh]},
        "east": {"uv": [u, v], "uv_size": [uw, vh]},
        "west": {"uv": [u, v], "uv_size": [uw, vh]},
        "up": {"uv": [u, v], "uv_size": [uw, vh]},
        "down": {"uv": [u, v], "uv_size": [uw, vh]},
    }


def make_cube(origin, size, uv_rect=(0, 0, 8, 8), pivot=None, rotation=None, inflate=0.0, face_overrides=None):
    uv = box_uv_dict(*uv_rect)
    if face_overrides:
        for k, val in face_overrides.items():
            uv[k] = val
    c = {
        "origin": [round(float(v), 3) for v in origin],
        "size": [round(float(v), 3) for v in size],
        "uv": uv,
    }
    if pivot is not None:
        c["pivot"] = [round(float(v), 3) for v in pivot]
    if rotation is not None:
        c["rotation"] = [round(float(v), 3) for v in rotation]
    if inflate:
        c["inflate"] = round(float(inflate), 3)
    return c


def build_model_bones():
    """
    Builds the exact Forest Fairy / Dryad hierarchy, dimensions, pivots, inflates,
    and angles specified in Sections 1-7 of the Technical Specification.
    """
    TRANS_1X1 = {"uv": [61, 61], "uv_size": [2, 2]}
    PLANE_Z_CLEAN = {"east": TRANS_1X1, "west": TRANS_1X1, "up": TRANS_1X1, "down": TRANS_1X1}
    PLANE_X_CLEAN = {"north": TRANS_1X1, "south": TRANS_1X1, "up": TRANS_1X1, "down": TRANS_1X1}

    bones = [
        # 1. Root & Waist (Y=12)
        {"name": "root", "pivot": [0, 0, 0]},
        {
            "name": "waist",
            "pivot": [0, 12.0, 0],
            "parent": "root",
            "cubes": [
                # Inner waist core (6.5 x 3.2 x 3.8)
                make_cube([-3.25, 12.0, -1.9], [6.5, 3.2, 3.8], (38, 12, 10, 5)),
                # Wide leather belt with mandatory inflate: 0.28 (covers full hip width +-3.63!)
                make_cube([-3.35, 12.35, -1.95], [6.7, 2.5, 3.9], (48, 12, 10, 5), inflate=0.28),
            ],
        },
        # 2. Torso (Upper body 7 x 7.5 x 4, subtle feminine waist taper & bust)
        {
            "name": "torso",
            "pivot": [0, 15.0, 0],
            "parent": "waist",
            "cubes": [
                make_cube(
                    [-3.5, 15.0, -2.0],
                    [7.0, 7.6, 4.0],
                    (38, 12, 10, 11),
                    face_overrides={
                        "north": {"uv": [28, 12], "uv_size": [10, 11]},
                        "up": {"uv": [38, 12], "uv_size": [10, 6]},
                        "down": {"uv": [38, 20], "uv_size": [10, 3]},
                    },
                ),
                # Subtle feminine chest volume matching Side View
                make_cube(
                    [-3.2, 17.8, -2.55],
                    [6.4, 3.2, 0.9],
                    (38, 12, 10, 5),
                    pivot=[0, 19.4, -2.0],
                    rotation=[11, 0, 0],
                    face_overrides={
                        "north": {"uv": [28, 15], "uv_size": [10, 5]},
                    },
                ),
            ],
        },
        # 3. Head (8.4 x 8.4 x 8.4 -> 12x12x12 texels, pivot [0, 24, 0], total height ~32.4 without horns)
        {
            "name": "head",
            "pivot": [0, 24.0, 0],
            "parent": "torso",
            "cubes": [
                # Shaded neck under chin (-20% AO)
                make_cube([-1.6, 22.3, -1.5], [3.2, 2.0, 3.0], (48, 0, 6, 4)),
                # Main head cube (8.4 x 8.4 x 8.4)
                make_cube(
                    [-4.2, 24.0, -4.2],
                    [8.4, 8.4, 8.4],
                    (12, 0, 12, 12),
                    face_overrides={
                        "north": {"uv": [0, 0], "uv_size": [12, 12]},
                        "south": {"uv": [24, 0], "uv_size": [12, 12]},
                        "east": {"uv": [12, 0], "uv_size": [12, 12]},
                        "west": {"uv": [24, 0], "uv_size": [-12, 12]},
                        "up": {"uv": [36, 0], "uv_size": [12, 12]},
                        "down": {"uv": [48, 0], "uv_size": [12, 12]},
                    },
                ),
                # 3D Green Leaf Wreath around upper head (mandatory inflate: 0.45, height ~1.4 so blonde crown & forehead stay visible!)
                make_cube(
                    [-4.2, 30.0, -4.2],
                    [8.4, 1.35, 8.4],
                    (0, 12, 12, 4),
                    inflate=0.48,
                    face_overrides={"up": TRANS_1X1, "down": TRANS_1X1},
                ),
                # Small organic top leaf sprouts poking above the wreath
                make_cube([1.4, 32.2, -4.1], [1.1, 0.9, 0.25], (38, 44, 4, 3), pivot=[1.9, 32.2, -4.0], rotation=[0, 0, -14], face_overrides=PLANE_Z_CLEAN),
                make_cube([-2.5, 32.2, -4.1], [1.1, 0.9, 0.25], (38, 44, 4, 3), pivot=[-1.9, 32.2, -4.0], rotation=[0, 0, 14], face_overrides=PLANE_Z_CLEAN),
                # Cheek-framing front side hair locks (hug outer cheeks without covering eyes, stop at collarbone Y=23.0 — NEVER hang on chest!)
                make_cube([3.15, 23.0, -4.22], [1.05, 6.5, 0.5], (12, 12, 4, 10), inflate=0.25),
                make_cube([-4.20, 23.0, -4.22], [1.05, 6.5, 0.5], (12, 12, 4, 10), inflate=0.25),
            ],
        },
    ]

    # Elven Ears (2 x 1 x 0.5 flat cubes on sides of head at eye level Y=26.6..28.0, angled back 15 deg & up 10 deg)
    for side, sgn in (("l", 1), ("r", -1)):
        ear_uv = {
            "north": {"uv": [26 if sgn > 0 else 30, 44], "uv_size": [4 * sgn, 3]},
            "south": {"uv": [30 if sgn > 0 else 26, 44], "uv_size": [-4 * sgn, 3]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox = 4.1 * sgn if sgn > 0 else -4.1 - 2.3
        bones.append({
            "name": f"ear_{side}",
            "pivot": [4.15 * sgn, 27.3, -0.8],
            "parent": "head",
            "rotation": [0, -15 * sgn, -10 * sgn],
            "cubes": [
                make_cube([ox, 26.5, -1.0], [2.3, 1.5, 0.45], (26, 44, 4, 3), face_overrides=ear_uv),
            ],
        })

    # Back Hair (upper outer layer inflate: 0.35 + lower shoulder-blade cascade hugging the upper back with stepped uneven tips!)
    bones.append({
        "name": "hair_back",
        "pivot": [0, 24.4, 3.8],
        "parent": "head",
        "cubes": [
            # Upper head back hair hood (inflate: 0.35, sits cleanly UNDER wreath inflate: 0.48)
            make_cube(
                [-4.2, 24.0, 0.4],
                [8.4, 8.4, 3.8],
                (24, 0, 12, 12),
                inflate=0.35,
                face_overrides={
                    "north": TRANS_1X1,
                    "south": {"uv": [24, 0], "uv_size": [12, 12]},
                    "east": {"uv": [15, 0], "uv_size": [9, 12]},
                    "west": {"uv": [24, 0], "uv_size": [-9, 12]},
                    "up": {"uv": [36, 4], "uv_size": [12, 8]},
                    "down": TRANS_1X1,
                },
            ),
            # Lower stepped hair cascade draping down to Y=17.8 between shoulder blades (both north & south stepped so cutout tips render cleanly!)
            make_cube(
                [-4.1, 17.8, 2.25],
                [8.2, 7.2, 0.5],
                (16, 12, 12, 12),
                pivot=[0, 24.5, 2.6],
                rotation=[10, 0, 0],
                inflate=0.30,
                face_overrides={
                    "north": {"uv": [16, 12], "uv_size": [12, 12]},
                    "south": {"uv": [16, 12], "uv_size": [12, 12]},
                    "east": TRANS_1X1,
                    "west": TRANS_1X1,
                    "up": TRANS_1X1,
                    "down": TRANS_1X1,
                },
            ),
        ],
    })

    # Honeycomb Pauldrons (3.6 x 3.2 x 3.6 on top of shoulders tilted 10 deg outward!)
    for side, sgn in (("left", 1), ("right", -1)):
        px = 4.5 * sgn
        bones.append({
            "name": f"{side}_pauldron",
            "pivot": [px, 22.2, 0.0],
            "parent": "torso",
            "rotation": [0, 0, 10 * sgn],
            "cubes": [
                make_cube(
                    [px - 1.8, 20.4, -1.8],
                    [3.6, 3.2, 3.6],
                    (48, 17, 7, 7),
                    face_overrides={
                        "up": {"uv": [55, 17], "uv_size": [7, 7]},
                    },
                )
            ],
        })

    # Arms (left_arm, right_arm: 3 x 10 x 3 slender female arms + 3D leather cuff with inflate: 0.2)
    # Fix: override 'down' face of arm to pure hand skin (0, 55, 5, 4) and 'up' face to sleeve green (0, 44, 5, 5)!
    for side, sgn in (("left", 1), ("right", -1)):
        ax = 4.7 * sgn
        bones.append({
            "name": f"{side}_arm",
            "pivot": [ax, 21.8, 0.0],
            "parent": "torso",
            "rotation": [0, 0, -10 * sgn],
            "cubes": [
                make_cube(
                    [ax - 1.5, 12.0, -1.5],
                    [3.0, 10.0, 3.0],
                    (0, 44, 5, 15),
                    face_overrides={
                        "up": {"uv": [0, 44], "uv_size": [5, 5]},
                        "down": {"uv": [0, 55], "uv_size": [5, 4]},
                    },
                ),
                make_cube(
                    [ax - 1.5, 14.0, -1.5],
                    [3.0, 4.4, 3.0],
                    (6, 44, 5, 7),
                    inflate=0.2,
                    face_overrides={"up": TRANS_1X1, "down": {"uv": [6, 50], "uv_size": [5, 1]}},
                ),
            ],
        })

    # Legs (left_leg, right_leg: tucked to +-3.30 at hip so outer thigh NEVER protrudes past belt or side skirt!)
    for side, sgn in (("left", 1), ("right", -1)):
        lx = 1.65 * sgn
        bones.append({
            "name": f"{side}_leg",
            "pivot": [lx, 12.0, 0.0],
            "parent": "waist",
            "cubes": [
                make_cube(
                    [lx - 1.65, 0.0, -1.65],
                    [3.3, 12.2, 3.3],
                    (12, 44, 6, 18),
                    face_overrides={
                        "up": {"uv": [12, 44], "uv_size": [6, 3]},
                        "down": {"uv": [19, 47], "uv_size": [6, 1]},
                    },
                ),
                make_cube(
                    [lx - 1.65, 0.0, -1.75],
                    [3.3, 2.1, 3.5],
                    (19, 44, 6, 4),
                    inflate=0.08,
                    face_overrides={
                        "up": {"uv": [19, 44], "uv_size": [6, 2]},
                        "down": {"uv": [19, 47], "uv_size": [6, 1]},
                    },
                ),
            ],
        })

    # Clean Tailored 360-degree A-Line Skirt (zero protruding hip skin under belt, zero overlapping double-gold fringes on side!)
    bones.append({
        "name": "skirt_front",
        "pivot": [0, 12.5, -1.85],
        "parent": "waist",
        "rotation": [-7, 0, 0],
        "cubes": [
            make_cube([-1.95, 2.5, -1.96], [3.9, 10.2, 0.20], (28, 24, 8, 15), face_overrides=PLANE_Z_CLEAN),
        ],
    })
    bones.append({
        "name": "skirt_back",
        "pivot": [0, 12.5, 1.85],
        "parent": "waist",
        "rotation": [8, 0, 0],
        "cubes": [
            # Clean symmetric back checkered chevron tucked under belt (no protruding jagged corners on Side View!)
            make_cube(
                [-3.35, 5.2, 1.72],
                [6.70, 7.8, 0.34],
                (36, 24, 12, 10),
                face_overrides={
                    "north": TRANS_1X1,
                    "south": {"uv": [36, 24], "uv_size": [12, 10]},
                    "east": {"uv": [36, 25], "uv_size": [2, 6]},
                    "west": {"uv": [46, 25], "uv_size": [2, 6]},
                    "up": TRANS_1X1,
                    "down": TRANS_1X1,
                },
            ),
            # Dark-green pointed under-tail strictly behind chevron (Y=3.3..12.0)
            make_cube([-2.2, 3.3, 1.50], [4.4, 8.8, 0.18], (28, 24, 8, 15), face_overrides=PLANE_Z_CLEAN),
            # Chunky outer bark tabs emerging cleanly below left/right steps of back chevron
            make_cube([0.9, 3.2, 1.46], [2.4, 6.0, 0.18], (50, 24, 10, 12), pivot=[0.9, 12.4, 1.5], rotation=[0, 0, -10], face_overrides=PLANE_Z_CLEAN),
            make_cube([-3.3, 3.2, 1.46], [2.4, 6.0, 0.18], (50, 24, 10, 12), pivot=[-0.9, 12.4, 1.5], rotation=[0, 0, 10], face_overrides=PLANE_Z_CLEAN),
        ],
    })

    for side, sgn in (("l", 1), ("r", -1)):
        outer_face = "east" if sgn > 0 else "west"
        inner_face = "west" if sgn > 0 else "east"
        flap_uv = {
            "north": {"uv": [18 if sgn > 0 else 26, 24], "uv_size": [8 * sgn, 12]},
            "south": TRANS_1X1,
            outer_face: {"uv": [22, 25], "uv_size": [2, 7]},
            inner_face: TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        fx = 0.10 if sgn > 0 else -3.35
        fbx = 0.90 if sgn > 0 else -3.30
        bones.append({
            "name": f"skirt_f{side}",
            "pivot": [1.75 * sgn, 12.5, -1.85],
            "parent": "waist",
            "rotation": [-7, -3 * sgn, -14 * sgn],
            "cubes": [
                # Front A-line checkered leaf flap tucked up inside belt (Z=-2.04..-1.70, doesn't poke past side skirt!)
                make_cube([fx, 5.2, -2.04], [3.25, 7.8, 0.34], (18, 24, 8, 12), face_overrides=flap_uv),
                # Chunky bark ribbon tucked strictly behind green flap, emerging down to Y=3.2
                make_cube([fbx, 3.2, -1.66], [2.40, 6.0, 0.18], (50, 24, 10, 12), face_overrides=PLANE_Z_CLEAN),
            ],
        })

        # Side Chevron Panel positioned at X=+-3.32..3.56 (strictly outside +-3.30 thigh right from under the belt Y=13.2!)
        sx_green = (3.22 * sgn) if sgn > 0 else (-3.22 - 0.32)
        sx_bark = (3.00 * sgn) if sgn > 0 else (-3.00 - 0.18)
        bones.append({
            "name": f"skirt_bark_{side}",
            "pivot": [3.38 * sgn, 12.5, 0.0],
            "parent": "waist",
            "rotation": [0, 0, -13 * sgn],
            "cubes": [
                make_cube([sx_green, 5.3, -2.18], [0.32, 7.9, 4.36], (36, 24, 12, 10), face_overrides=PLANE_X_CLEAN),
                make_cube([sx_bark, 3.1, -1.96], [0.18, 6.3, 3.92], (50, 24, 10, 12), face_overrides=PLANE_X_CLEAN),
            ],
        })

    # 4 Enlarged Fairy/Bee Wings (~24% larger span matching concept art, thickness 0.2, double-sided, crisp 1px veins!)
    for side, sgn in (("l", 1), ("r", -1)):
        up_uv = {
            "north": {"uv": [26 if sgn > 0 else 47, 52], "uv_size": [21 * sgn, 10]},
            "south": {"uv": [47 if sgn > 0 else 26, 52], "uv_size": [-21 * sgn, 10]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox_up = 1.4 if sgn > 0 else -1.4 - 20.5
        bones.append({
            "name": f"wings_upper_{side}",
            "pivot": [1.4 * sgn, 21.3, 2.25],
            "parent": "torso",
            "rotation": [0, -20 * sgn, -33 * sgn],
            "cubes": [
                make_cube([ox_up, 17.0, 2.2], [20.5, 9.8, 0.2], (26, 52, 21, 10), face_overrides=up_uv),
            ],
        })

        lo_uv = {
            "north": {"uv": [0 if sgn > 0 else 16, 24], "uv_size": [16 * sgn, 8]},
            "south": {"uv": [16 if sgn > 0 else 0, 24], "uv_size": [-16 * sgn, 8]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox_lo = 1.4 if sgn > 0 else -1.4 - 15.8
        bones.append({
            "name": f"wings_lower_{side}",
            "pivot": [1.4 * sgn, 18.2, 2.25],
            "parent": "torso",
            "rotation": [0, -15 * sgn, 24 * sgn],
            "cubes": [
                make_cube([ox_lo, 14.6, 2.2], [15.8, 7.6, 0.2], (0, 24, 16, 8), face_overrides=lo_uv),
            ],
        })

    # Tree-Branch Horns (4-5 segments thickness 1.2-1.5, angles 25-40 deg, total height ~43) + Leaves (2x1x0.2) + 3x3 Glowing Cross-Sparks!
    horn_cubes = []
    for sgn in (1, -1):
        horn_cubes.extend([
            # Base trunk rising outward at 38 deg
            make_cube([2.3 * sgn - 0.7, 31.8, -0.9], [1.4, 4.0, 1.4], (31, 44, 6, 8), pivot=[2.3 * sgn, 32.0, -0.2], rotation=[-4, 0, 38 * sgn]),
            # Mid outer sweep at 58 deg
            make_cube([4.6 * sgn - 0.65, 34.4, -0.85], [1.3, 4.2, 1.3], (31, 44, 6, 8), pivot=[4.6 * sgn, 34.6, -0.2], rotation=[-2, 0, 58 * sgn]),
            # Upper outer tine curving upward at 12 deg (reaches Y ~ 42.8)
            make_cube([8.0 * sgn - 0.6, 36.4, -0.8], [1.2, 5.4, 1.2], (31, 44, 6, 8), pivot=[8.0 * sgn, 36.6, -0.2], rotation=[3, 0, 12 * sgn]),
            # Inner upward tine (-14 deg)
            make_cube([4.6 * sgn - 0.55, 34.5, -0.8], [1.15, 4.8, 1.15], (31, 44, 6, 8), pivot=[4.6 * sgn, 34.7, -0.2], rotation=[-5, 0, -14 * sgn]),
            # Small inner-lower sprout (-28 deg)
            make_cube([3.1 * sgn - 0.45, 33.4, -0.75], [0.9, 2.4, 0.9], (31, 44, 6, 8), pivot=[3.1 * sgn, 33.6, -0.2], rotation=[-5, 0, -28 * sgn]),
            # Flat 2 x 1 x 0.2 green leaves along outer & inner branches
            make_cube([8.7 * sgn - (0.0 if sgn > 0 else 2.0), 37.6, -0.3], [2.0, 1.0, 0.2], (38, 44, 4, 3), pivot=[8.7 * sgn, 38.0, -0.2], rotation=[0, 0, -22 * sgn], face_overrides=PLANE_Z_CLEAN),
            make_cube([9.0 * sgn - (0.0 if sgn > 0 else 2.0), 39.8, -0.3], [2.0, 1.0, 0.2], (38, 44, 4, 3), pivot=[9.0 * sgn, 40.2, -0.2], rotation=[0, 0, -18 * sgn], face_overrides=PLANE_Z_CLEAN),
            make_cube([2.2 * sgn - (2.0 if sgn > 0 else 0.0), 35.0, -0.3], [2.0, 1.0, 0.2], (38, 44, 4, 3), pivot=[2.2 * sgn, 35.4, -0.2], rotation=[0, 0, 26 * sgn], face_overrides=PLANE_Z_CLEAN),
        ])

    # 3 Glowing 3x3 Cross-Sparks (2.1 x 2.1 x 0.2 alpha-cutout cross planes, white center #FFFFFF + yellow rays #FFEB3B)
    for sx, sy, sz in ((-3.6, 39.6, -0.35), (-2.1, 36.8, -0.4), (3.6, 39.6, -0.35)):
        horn_cubes.append(
            make_cube([sx - 1.05, sy - 1.05, sz], [2.1, 2.1, 0.2], (43, 44, 3, 3), face_overrides=PLANE_Z_CLEAN)
        )

    bones.append({"name": "crown_horns", "pivot": [0, 32.0, -0.2], "parent": "head", "cubes": horn_cubes})

    # 2 Hanging Honeycomb Lanterns on thin threads (0.4 x 1.5 x 0.4): one smaller (1.5 x 2.0 x 1.5), one larger (2.0 x 2.8 x 2.0)
    bones.append({
        "name": "comb_hang_r",
        "pivot": [-6.4, 35.8, -0.2],
        "parent": "crown_horns",
        "cubes": [
            make_cube([-6.6, 34.3, -0.4], [0.4, 1.5, 0.4], (31, 44, 2, 4)),
            make_cube([-7.15, 32.3, -0.95], [1.5, 2.0, 1.5], (47, 44, 6, 6)),
        ],
    })
    bones.append({
        "name": "comb_hang_l",
        "pivot": [6.5, 35.8, -0.2],
        "parent": "crown_horns",
        "cubes": [
            make_cube([6.3, 34.3, -0.4], [0.4, 1.5, 0.4], (31, 44, 2, 4)),
            make_cube([5.8, 33.7, -0.9], [1.4, 0.6, 1.4], (47, 44, 6, 6)),
            make_cube([5.5, 30.9, -1.2], [2.0, 2.8, 2.0], (47, 44, 6, 6)),
            make_cube([5.8, 30.3, -0.9], [1.4, 0.6, 1.4], (47, 44, 6, 6)),
        ],
    })

    return bones


def scale_geo_uvs_2x(bones):
    for b in bones:
        for c in b.get("cubes", []):
            uv = c.get("uv")
            if isinstance(uv, dict):
                for fd in uv.values():
                    fd["uv"] = [fd["uv"][0] * 2, fd["uv"][1] * 2]
                    fd["uv_size"] = [fd["uv_size"][0] * 2, fd["uv_size"][1] * 2]


def save_geo(bones):
    scale_geo_uvs_2x(bones)
    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.queen_bee",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": 4,
                    "visible_bounds_offset": [0, 1.5, 0],
                },
                "bones": bones,
            }
        ],
    }
    os.makedirs(os.path.dirname(GEO_PATH), exist_ok=True)
    with open(GEO_PATH, "w", encoding="utf-8") as f:
        json.dump(geo, f, indent=2)
    cube_count = sum(len(b.get("cubes", [])) for b in bones)
    print(f"Wrote 128x128 geo: {GEO_PATH} ({len(bones)} bones, {cube_count} cubes)")


def save_animations():
    anims = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True,
                "animation_length": 3.0,
                "bones": {
                    "waist": {"position": {"0.0": [0, 0, 0], "1.5": [0, 0.4, 0], "3.0": [0, 0, 0]}},
                    "torso": {"rotation": {"0.0": [0, 0, 0], "1.5": [2.0, 0, 0], "3.0": [0, 0, 0]}},
                    "head": {"rotation": {"0.0": [0, 0, 0], "1.5": [-2.0, 3.0, 0], "3.0": [0, 0, 0]}},
                    "left_arm": {"rotation": {"0.0": [0, 0, 0], "1.5": [2.5, 0, -3.0], "3.0": [0, 0, 0]}},
                    "right_arm": {"rotation": {"0.0": [0, 0, 0], "1.5": [-2.5, 0, 3.0], "3.0": [0, 0, 0]}},
                    "wings_upper_l": {"rotation": {"0.0": [0, 0, 0], "0.75": [0, 12, 4], "1.5": [0, -5, -2], "2.25": [0, 12, 4], "3.0": [0, 0, 0]}},
                    "wings_upper_r": {"rotation": {"0.0": [0, 0, 0], "0.75": [0, -12, -4], "1.5": [0, 5, 2], "2.25": [0, -12, -4], "3.0": [0, 0, 0]}},
                    "wings_lower_l": {"rotation": {"0.0": [0, 0, 0], "0.75": [0, 9, -3], "1.5": [0, -4, 2], "2.25": [0, 9, -3], "3.0": [0, 0, 0]}},
                    "wings_lower_r": {"rotation": {"0.0": [0, 0, 0], "0.75": [0, -9, 3], "1.5": [0, 4, -2], "2.25": [0, -9, 3], "3.0": [0, 0, 0]}},
                    "comb_hang_l": {"rotation": {"0.0": [0, 0, -2], "1.5": [0, 0, 3], "3.0": [0, 0, -2]}},
                    "comb_hang_r": {"rotation": {"0.0": [0, 0, 2], "1.5": [0, 0, -3], "3.0": [0, 0, 2]}},
                },
            },
            "walk": {
                "loop": True,
                "animation_length": 1.2,
                "bones": {
                    "waist": {"position": {"0.0": [0, 0, 0], "0.3": [0, 0.5, 0], "0.6": [0, 0, 0], "0.9": [0, 0.5, 0], "1.2": [0, 0, 0]}},
                    "left_leg": {"rotation": {"0.0": [-14, 0, 0], "0.3": [0, 0, 0], "0.6": [14, 0, 0], "0.9": [0, 0, 0], "1.2": [-14, 0, 0]}},
                    "right_leg": {"rotation": {"0.0": [14, 0, 0], "0.3": [0, 0, 0], "0.6": [-14, 0, 0], "0.9": [0, 0, 0], "1.2": [14, 0, 0]}},
                    # Skirt cloth follow-through preventing any leg clipping across the entire walk cycle!
                    "skirt_front": {
                        "rotation": {
                            "0.0": [-13, 0, -3],
                            "0.3": [-4, 0, 0],
                            "0.6": [-13, 0, 3],
                            "0.9": [-4, 0, 0],
                            "1.2": [-13, 0, -3],
                        }
                    },
                    "skirt_fl": {
                        "rotation": {
                            "0.0": [-14, 0, -3],
                            "0.3": [-4, 0, -1],
                            "0.6": [-3, 0, 0],
                            "0.9": [-4, 0, -1],
                            "1.2": [-14, 0, -3],
                        }
                    },
                    "skirt_fr": {
                        "rotation": {
                            "0.0": [-3, 0, 0],
                            "0.3": [-4, 0, 1],
                            "0.6": [-14, 0, 3],
                            "0.9": [-4, 0, 1],
                            "1.2": [-3, 0, 0],
                        }
                    },
                    "skirt_back": {
                        "rotation": {
                            "0.0": [13, 0, 2],
                            "0.3": [4, 0, 0],
                            "0.6": [13, 0, -2],
                            "0.9": [4, 0, 0],
                            "1.2": [13, 0, 2],
                        }
                    },
                    "skirt_bark_l": {
                        "rotation": {
                            "0.0": [-6, 0, -3],
                            "0.3": [0, 0, -1],
                            "0.6": [6, 0, -2],
                            "0.9": [0, 0, -1],
                            "1.2": [-6, 0, -3],
                        }
                    },
                    "skirt_bark_r": {
                        "rotation": {
                            "0.0": [6, 0, 2],
                            "0.3": [0, 0, 1],
                            "0.6": [-6, 0, 3],
                            "0.9": [0, 0, 1],
                            "1.2": [6, 0, 2],
                        }
                    },
                    "left_arm": {"rotation": {"0.0": [12, 0, 0], "0.6": [-12, 0, 0], "1.2": [12, 0, 0]}},
                    "right_arm": {"rotation": {"0.0": [-12, 0, 0], "0.6": [12, 0, 0], "1.2": [-12, 0, 0]}},
                    "wings_upper_l": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, 14, 4], "0.6": [0, 0, 0], "0.9": [0, 14, 4], "1.2": [0, 0, 0]}},
                    "wings_upper_r": {"rotation": {"0.0": [0, 0, 0], "0.3": [0, -14, -4], "0.6": [0, 0, 0], "0.9": [0, -14, -4], "1.2": [0, 0, 0]}},
                },
            },
            "cast_swarm_hover": {
                "loop": False,
                "animation_length": 1.8,
                "bones": {
                    "waist": {"position": {"0.0": [0, 0, 0], "0.6": [0, 4.0, 0], "1.2": [0, 4.5, 0], "1.8": [0, 0, 0]}},
                    "torso": {"rotation": {"0.0": [0, 0, 0], "0.6": [-10, 0, 0], "1.2": [-12, 0, 0], "1.8": [0, 0, 0]}},
                    "head": {"rotation": {"0.0": [0, 0, 0], "0.6": [-12, 0, 0], "1.2": [6, 0, 0], "1.8": [0, 0, 0]}},
                    "left_arm": {"rotation": {"0.0": [0, 0, 0], "0.6": [-115, 15, -20], "1.2": [-125, 25, -30], "1.8": [0, 0, 0]}},
                    "right_arm": {"rotation": {"0.0": [0, 0, 0], "0.6": [-115, -15, 20], "1.2": [-125, -25, 30], "1.8": [0, 0, 0]}},
                    "wings_upper_l": {"rotation": {"0.0": [0, 0, 0], "0.2": [0, 24, 8], "0.4": [0, -12, -4], "0.6": [0, 24, 8], "0.8": [0, -12, -4], "1.0": [0, 24, 8], "1.4": [0, -8, -2], "1.8": [0, 0, 0]}},
                    "wings_upper_r": {"rotation": {"0.0": [0, 0, 0], "0.2": [0, -24, -8], "0.4": [0, 12, 4], "0.6": [0, -24, -8], "0.8": [0, 12, 4], "1.0": [0, -24, -8], "1.4": [0, 8, 2], "1.8": [0, 0, 0]}},
                },
            },
            "dash_evade": {
                "loop": False,
                "animation_length": 0.9,
                "bones": {
                    "waist": {"position": {"0.0": [0, 0, 0], "0.35": [0, 2.5, 3.0], "0.9": [0, 0, 0]}},
                    "torso": {"rotation": {"0.0": [0, 0, 0], "0.35": [18, 0, 0], "0.9": [0, 0, 0]}},
                    "left_arm": {"rotation": {"0.0": [0, 0, 0], "0.35": [28, 0, -18], "0.9": [0, 0, 0]}},
                    "right_arm": {"rotation": {"0.0": [0, 0, 0], "0.35": [28, 0, 18], "0.9": [0, 0, 0]}},
                    "wings_upper_l": {"rotation": {"0.0": [0, 0, 0], "0.25": [0, 28, 10], "0.5": [0, -10, -4], "0.9": [0, 0, 0]}},
                    "wings_upper_r": {"rotation": {"0.0": [0, 0, 0], "0.25": [0, -28, -10], "0.5": [0, 10, 4], "0.9": [0, 0, 0]}},
                },
            },
            "death": {
                "loop": "hold_on_last_frame",
                "animation_length": 1.5,
                "bones": {
                    "waist": {
                        "position": {"0.0": [0, 0, 0], "0.9": [0, -9.5, 0], "1.5": [0, -10.0, 0]},
                        "rotation": {"0.0": [0, 0, 0], "1.2": [-82, 0, 0], "1.5": [-88, 0, 0]},
                    },
                    "head": {"rotation": {"0.0": [0, 0, 0], "1.2": [18, 12, 0], "1.5": [22, 15, 0]}},
                    "left_arm": {"rotation": {"0.0": [0, 0, 0], "1.2": [15, 0, -35], "1.5": [15, 0, -42]}},
                    "right_arm": {"rotation": {"0.0": [0, 0, 0], "1.2": [15, 0, 35], "1.5": [15, 0, 42]}},
                },
            },
        },
    }
    os.makedirs(os.path.dirname(ANIM_PATH), exist_ok=True)
    with open(ANIM_PATH, "w", encoding="utf-8") as f:
        json.dump(anims, f, indent=2)
    print(f"Wrote animations: {ANIM_PATH}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--stage", default="textured")
    parser.parse_args()

    build_queen_bee_texture()
    bones = build_model_bones()
    save_geo(bones)
    save_animations()


if __name__ == "__main__":
    main()
