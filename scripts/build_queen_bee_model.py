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

    # --- Refined Concept Palette: Warm Peach Skin with Rich Terracotta Cast Shadows & Golden-Wheat Blonde Hair ---
    SKIN_HI = hex_rgba("#ECCBAE")       # Soft sunlit center forehead, nose bridge, shin & knuckle highlight
    SKIN_BASE = hex_rgba("#E4C0A6")     # Warm creamy-peach main skin tone
    SKIN_MID_SH = hex_rgba("#D4A78B")   # Soft peach-tan contour (temples, outer cheeks, lower chin)
    SKIN_JAW_SH = hex_rgba("#C2957A")   # Rounded jawline & cylindrical limb edge shadow
    SKIN_SH = hex_rgba("#B68B6E")       # Rich warm cast shadow (under bangs, under cuffs, upper calves)
    SKIN_DEEP_AO = hex_rgba("#8E644D")  # Deep head-cast shadow on upper neck & deep under-skirt AO
    BLUSH = hex_rgba("#E0A587")         # Warm apricot-rose cheek blush
    NOSE = hex_rgba("#CFA084")          # Delicate soft peach-tan 2x1 nose shadow (y02 sampled #DAAF90)
    MOUTH = hex_rgba("#B4775D")         # Expressive dark rosy-terracotta lips matching concept (#C38A6C / #B4775D)!
    BROW = hex_rgba("#855E4B")

    EYE_AMBER = hex_rgba("#9E4700")
    EYE_GOLD = hex_rgba("#FFB300")
    EYE_GOLD_HI = hex_rgba("#FFD95A")
    EYE_WHITE = hex_rgba("#FFF8E6")

    HAIR_HI = hex_rgba("#F3DDA8")       # Warm sunlit cream-gold highlight
    HAIR_BASE = hex_rgba("#E3CA96")     # Honey-wheat blonde base
    HAIR_SH = hex_rgba("#C9AE7A")       # Golden-sand strand shadow
    HAIR_ROOT = hex_rgba("#AD8F5E")     # Deep caramel-sand hair parting & root AO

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

    # 1. (0, 0, 12, 11): Head Front — 12x11 Squarer Chibi Proportion matching uploaded concept close-up 1:1!
    # - Asymmetric diagonal blonde curtain bangs on forehead + crown leaf accents
    # - High-contrast dark espresso 2x1 eyebrows (#3F2415) + crisp outer upper eyelashes (#47291A)
    # - Eyes lowered by 1 full row (rows 6..7 out of 0..10 -> only 3 rows below eyes!)
    # - Zero nose, unchanged 2x1 expressive rosy-terracotta mouth (#B4775D) at row 9, 1 clean chin row at row 10
    # Note: Blockbench 'north' maps u=0 to viewer's left and u=11 to viewer's right!
    head_front = [
        "hshghHsgMhhg",  # 00  top crown blonde hair + tucked green leaf tips
        "mMdhhHrHhdmM",  # 01  outer 3-col wreath + high asymmetric blonde part (part root 'r' at col 6!)
        "mdhHhcjcHhdm",  # 02  outer 2-col wreath + thick diagonal blonde bangs + warm V-part shadow
        "hHHhcdddchHH",  # 03  thick 4-col/3-col bright blonde curtain bangs sweeping across upper forehead!
        "hHcjSFFFSchH",  # 04  2-col side bangs + diagonal warm cast-shadow right above brows -> lit forehead
        "HcbbSFFSbbch",  # 05  rich dark espresso 2x1 eyebrows ('bb' #3F2415) framed by warm temple shadow 'c'
        "hlwAdFFdAwlh",  # 06  lowered upper eye: dark outer lash 'l' + shaded upper sclera 'w' + rich burnt-amber iris 'A'
        "hjWGdSSdGWjh",  # 07  lowered lower eye: temple contour 'j' + pure white sclera 'W' + bright honey-gold iris 'G'
        "hBpSSSSSSpBh",  # 08  warm apricot cheek blush + smooth clean face skin (NO nose!)
        "sdSSSmmSSSds",  # 09  unchanged 2x1 expressive mouth ('mm' #B4775D)!
        "hjdSSSSSSdjh",  # 10  clean 1-row sculpted chin (makes head squarer & eyes sit lower!)
    ]
    pal_face = {
        "h": HAIR_BASE,
        "H": HAIR_HI,
        "s": HAIR_SH,
        "r": hex_rgba("#AD8263"),
        "F": SKIN_HI,
        "S": SKIN_BASE,
        "d": SKIN_MID_SH,
        "j": SKIN_JAW_SH,
        "c": SKIN_SH,
        "b": hex_rgba("#3F2415"),       # Crisp dark espresso eyebrow matching concept (#3E2415 / #442713)!
        "l": hex_rgba("#47291A"),       # Crisp dark espresso outer upper eyelash!
        "w": hex_rgba("#EAD8C3"),       # Soft lid-shaded upper sclera
        "W": hex_rgba("#FCFBF5"),       # Pure bright lower sclera
        "A": hex_rgba("#C86D01"),       # Rich burnt-amber upper iris
        "G": hex_rgba("#F4B220"),       # Glowing honey-gold lower iris
        "B": BLUSH,
        "p": lerp_c(SKIN_BASE, BLUSH, 0.55),
        "m": MOUTH,                     # Unchanged mouth color (#B4775D)!
        "g": WREATH_HI,
        "M": WREATH_MID,
        "d_w": WREATH_DARK,
    }
    pal_face["m_w"] = WREATH_MID
    # Map 'm' to MOUTH on row 9 and WREATH_MID on rows 1..2
    for y, row in enumerate(head_front):
        for x, ch in enumerate(row):
            if y <= 2 and ch == "m":
                img[y][x] = WREATH_MID
            elif y <= 2 and ch == "d":
                img[y][x] = WREATH_DARK
            else:
                img[y][x] = pal_face[ch]

    # 2. (12, 0, 12, 11): Head Side (12x11 squarer head side)
    for y in range(11):
        for x in range(12):
            if x <= 2 and y >= 4:
                if y == 10 or x == 2:
                    img[y][12 + x] = SKIN_SH if y >= 9 else SKIN_MID_SH
                else:
                    img[y][12 + x] = SKIN_BASE
            else:
                stripe = (x + (y // 4)) % 3
                base = HAIR_HI if (y <= 1 or stripe == 0) else (HAIR_BASE if stripe == 1 else HAIR_SH)
                if y == 10:
                    base = lerp_c(base, HAIR_ROOT, 0.5)
                img[y][12 + x] = base

    # 3. (24, 0, 12, 11): Head Back (12x11 vertical golden-wheat hair strands)
    for y in range(11):
        for x in range(12):
            stripe = x % 4
            base = HAIR_HI if stripe == 1 else (HAIR_SH if stripe == 3 else HAIR_BASE)
            if y == 0:
                base = lerp_c(base, HAIR_HI, 0.45)
            elif y >= 9:
                base = lerp_c(base, HAIR_ROOT, 0.45)
            img[y][24 + x] = base

    # 4. (36, 0, 12, 12): Head Top (+15% top highlight + warm caramel center parting)
    for y in range(12):
        for x in range(12):
            if x in (5, 6):
                img[y][36 + x] = HAIR_ROOT if y < 7 else HAIR_SH
            else:
                stripe = x % 3
                img[y][36 + x] = HAIR_HI if stripe != 2 else HAIR_BASE

    # 5. (48, 0, 12, 12): Head Bottom & Sculpted Neck (deep warm head-cast shadow #8E644D -> #B68B6E -> #D4A78B!)
    for y in range(12):
        for x in range(12):
            edge_ao = 0.25 if x in (0, 11) else 0.0
            if y <= 3:
                col = lerp_c(SKIN_DEEP_AO, SKIN_SH, y / 4.0 * 0.6)
            elif y <= 7:
                col = lerp_c(SKIN_SH, SKIN_MID_SH, (y - 3) / 4.0)
            else:
                col = lerp_c(SKIN_MID_SH, SKIN_BASE, (y - 7) / 4.0)
            if edge_ao > 0:
                col = lerp_c(col, SKIN_DEEP_AO, edge_ao)
            img[y][48 + x] = col

    # 6. (0, 12, 12, 2): 3D Green Leaf Wreath Side/Back Band & (0, 60, 12, 2): Dedicated Non-Overlapping Front Wreath!
    # Wide 6-col/8-col front opening so the diagonal blonde curtain bangs sweep cleanly up to the crown 1:1 like the art!
    wreath_rows = [
        "dHmMdHmMdHmM",
        "mMdHmMdHmMdH",
    ]
    wreath_front_rows = [
        "HMd......dMH",
        "md........dm",
    ]
    w_pal = {".": (0, 0, 0, 0), "d": WREATH_DARK, "m": WREATH_MID, "H": WREATH_HI, "M": lerp_c(WREATH_MID, WREATH_HI, 0.5)}
    for y, row in enumerate(wreath_rows):
        for x, ch in enumerate(row):
            img[12 + y][x] = w_pal[ch]
    for y, row in enumerate(wreath_front_rows):
        for x, ch in enumerate(row):
            img[60 + y][x] = w_pal[ch]

    # 7. (12, 12, 4, 10): Sleek Face-Framing Side Locks & Collarbone Strands (tapered golden-wheat locks!)
    lock_rows = [
        "sHHh",
        "sHHh",
        "hHHs",
        "hHhs",
        "hHhs",
        "sHhs",
        "sHhs",
        "shhr",
        ".hhs",
        ".hs.",
    ]
    lk_pal = {".": (0, 0, 0, 0), "H": HAIR_HI, "h": HAIR_BASE, "s": HAIR_SH, "r": HAIR_ROOT}
    for y, row in enumerate(lock_rows):
        for x, ch in enumerate(row):
            img[12 + y][12 + x] = lk_pal[ch]

    # 8. (16, 12, 12, 12): Clean Bob Haircut ("Карешка") Back & Side Layer (sleek strands + neat layered bob tips at bottom!)
    bob_tip_cut = [10, 11, 11, 10, 11, 11, 11, 11, 10, 11, 11, 10]
    for y in range(12):
        for x in range(12):
            if y > bob_tip_cut[x]:
                continue
            stripe = x % 3
            col = HAIR_HI if stripe == 1 else (HAIR_SH if stripe == 2 else HAIR_BASE)
            if y == bob_tip_cut[x]:
                col = lerp_c(col, HAIR_ROOT, 0.50)  # Neat shaded bob cut line at nape!
            elif y == bob_tip_cut[x] - 1:
                col = lerp_c(col, HAIR_SH, 0.25)
            elif y <= 1:
                col = lerp_c(col, HAIR_HI, 0.30)
            img[12 + y][16 + x] = col

    # 9. (28, 12, 10, 12): Torso Front (10x12 — Deep Stepped V-Neck Collar + Narrow 2px Brown Center + Sculpted Emerald Bust Cups!)
    # Matches scratch/concept_lips_collar_bust.png pixel-for-pixel!
    torso_front = [
        "dHraaaarHd",  # 0  Y=23.7 under jaw: sleek 1px blonde lock + dark V-collar rim (#3A291B) + deep neck AO (#96725B)
        "tHrnSSnrHt",  # 1  blonde lock + dark V-collar rim + warm shaded neck (#C2987D -> #E3BEA0)
        "tHtrSSrtHt",  # 2  emerald shoulder + blonde lock + stepped V-collar + lit collarbone skin
        "thtrSSrtht",  # 3  deep V-neckline tapering down toward chest
        "thTTllTTht",  # 4  V-collar meets narrow 2px brown center (#42291D) + top bust cup highlight!
        "ThTTLLTThT",  # 5  full sunlit emerald bust cups (#4F6E40) + 2px lit brown center (#5B3D2B) + sleek 1px lock
        "tsttLLttst",  # 6  rounded mid-cup emerald (#3B5432) + shaded lock
        "dpddllddpd",  # 7  rounded lower-cup contour (#263822) + tapered lock tips (#967E5E)
        "DDDDkkDDDD",  # 8  crisp continuous under-bust shadow (#192519 / #24150E) sculpting the bust!
        "ddddkkdddd",  # 9  smooth dark forest ribcage below bust (no bright patches!)
        "dDDDkkDDDd",  # 10 tapered waist shadow above belt
        "DDDDkkDDDD",  # 11 belt seam AO
    ]
    t_pal = {
        "T": hex_rgba("#4D6A3E"),
        "t": hex_rgba("#395231"),
        "d": hex_rgba("#263822"),
        "D": hex_rgba("#1B271B"),
        "r": hex_rgba("#3A291B"),
        "L": hex_rgba("#5B3D2B"),
        "l": hex_rgba("#42291D"),
        "k": hex_rgba("#26160F"),
        "a": hex_rgba("#96725B"),
        "n": hex_rgba("#C2987D"),
        "S": hex_rgba("#E3BEA0"),
        "H": hex_rgba("#EDD4A2"),
        "h": hex_rgba("#D8BE8B"),
        "s": hex_rgba("#B89D6F"),
        "p": hex_rgba("#967E5E"),
    }
    for y, row in enumerate(torso_front):
        for x, ch in enumerate(row):
            img[12 + y][28 + x] = t_pal[ch]

    # 10. (38, 12, 10, 12): Torso Back & Sides (smooth fabric shading, ZERO flat bright-green top strip!)
    for y in range(12):
        for x in range(10):
            if y == 0 or y >= 10 or x in (0, 9):
                col = TUNIC_SH
            elif x in (4, 5):
                col = lerp_c(TUNIC_BASE, TUNIC_SH, 0.45)
            else:
                t_v = 1.0 - (y / 11.0) * 0.45
                col = lerp_c(TUNIC_SH, TUNIC_BASE, t_v)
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

    # 18. (0, 44, 5, 15): Arm Base (Green Sleeve -> Warm Cuff-Cast Shadow -> Sculpted Hand)
    for y in range(15):
        for x in range(5):
            if y < 11:
                col = TUNIC_SH if (y <= 1 or x in (0, 4)) else TUNIC_BASE
            elif y == 11:
                # Warm cast shadow right below the leather cuff!
                col = SKIN_SH if x in (0, 4) else SKIN_JAW_SH
            else:
                col = SKIN_JAW_SH if x in (0, 4) else (SKIN_HI if (x == 2 and y >= 13) else SKIN_BASE)
            img[44 + y][x] = col

    # 19. (6, 44, 5, 7): 3D Leather Forearm Bracer/Cuff (inflate: 0.2, jagged top edge #4E342E)
    for y in range(7):
        for x in range(5):
            if y == 0 and (x % 2 == 1):
                continue
            col = BELT_SH if y in (0, 6) else (BARK_HI if x == 2 else LACING)
            img[44 + y][6 + x] = col

    # 20. (12, 44, 6, 18): Leg Base (Under-skirt shorts -> Rich Skirt-Cast Shadow Gradient -> Sculpted Calves -> Boots)
    for y in range(18):
        for x in range(6):
            if y <= 2:
                img[44 + y][12 + x] = TUNIC_SH
            elif y >= 15:
                img[44 + y][12 + x] = BARK_BASE if y < 17 else BARK_SH
            elif y <= 4:
                img[44 + y][12 + x] = SKIN_DEEP_AO if y == 3 else SKIN_SH
            elif y <= 6:
                img[44 + y][12 + x] = SKIN_SH if x in (0, 5) else SKIN_JAW_SH
            elif y == 7:
                img[44 + y][12 + x] = SKIN_JAW_SH if x in (0, 5) else SKIN_MID_SH
            elif y == 14:
                # Subtle warm ankle shadow right above boot rim
                img[44 + y][12 + x] = SKIN_SH if x in (0, 5) else SKIN_MID_SH
            else:
                col = SKIN_JAW_SH if x in (0, 5) else (SKIN_MID_SH if x in (1, 4) and y <= 9 else (SKIN_HI if x in (2, 3) else SKIN_BASE))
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

    # 22. (26, 44, 4, 3): Pointed Elf Ear (rich warm inner concha shadow -> sunlit elven tip!)
    ear_rows = [
        "cSHH",
        "cdSH",
        "cc..",
    ]
    e_pal = {".": (0, 0, 0, 0), "c": SKIN_SH, "d": SKIN_JAW_SH, "S": SKIN_BASE, "H": SKIN_HI}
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

    # Fine native 128x128 facial micro-details from uploaded concept close-up (media_1797016553825_b285de8a.png):
    # - Crisp 1x1 bright golden-cream iris catchlight spark (#FFE26A) at inner-center of each iris (row 13, cols 7 & 16)!
    # - Subtle brow &bangs sub-pixel shading polish
    IRIS_SPARK = hex_rgba("#FFE26A")
    IRIS_WARM = hex_rgba("#DC7E04")
    img128[13][7] = IRIS_SPARK
    img128[13][6] = IRIS_WARM
    img128[13][16] = IRIS_SPARK
    img128[13][17] = IRIS_WARM

    # Paint native 128x128 1px-vein enlarged fairy wings (Healthy Pair + Fire-Singed/Burned Pair!):
    # - Healthy Upper Wing (42x20) at (38, 104) -> pre-2x UV (19, 52, 21, 10)
    # - Singed  Upper Wing (42x20) at (80, 104) -> pre-2x UV (40, 52, 21, 10)
    # - Healthy Lower Wing (32x16) at (0, 48)   -> pre-2x UV (0, 24, 16, 8)
    # - Singed  Lower Wing (32x16) at (0, 64)   -> pre-2x UV (0, 32, 16, 8)
    CHAR_BLACK = hex_rgba("#1C130F", 252)
    CHAR_DARK = hex_rgba("#322017", 248)
    SCORCH_EMBER = hex_rgba("#8A3D14", 244)
    SCORCH_GLOW = hex_rgba("#C8641C", 245)
    SMOKE_SEPIA = hex_rgba("#AD8B5C", 236)

    def paint_wing_128(ox, oy, ww, wh, is_upper=True, singed=False):
        # In Blockbench (.bbmodel), x=0 (u=0.0) is ALWAYS the INNER ROOT attached to her back,
        # and x=ww-1 (u=1.0) is ALWAYS the OUTER WINGTIP!
        # Burn bites (cx_norm, cy_norm, rx_norm, ry_norm) eat ragged fire-charred notches strictly out of the OUTER tip & outer trailing edge (u=0.60..1.02)!
        if singed and is_upper:
            bites = [
                (1.00, 0.45, 0.21, 0.50),  # Burned-off ragged outer upper wingtip (covers lower-outer corner cleanly!)
                (0.81, 0.84, 0.14, 0.31),  # Deep outer trailing-edge fire bite
                (0.62, 0.88, 0.09, 0.23),  # Mid-outer trailing singe notch
                (0.73, 0.44, 0.055, 0.11), # Small burned-through hole near outer tip!
            ]
        elif singed and not is_upper:
            bites = [
                (1.00, 0.54, 0.18, 0.42),  # Singed outer lower wingtip (cleanly overlaps trailing bite)
                (0.77, 0.85, 0.12, 0.27),  # Outer trailing scorch notch
            ]
        else:
            bites = []

        for y in range(wh):
            for x in range(ww):
                u = x / float(ww - 1)
                v = (y - wh * 0.46) / (wh * 0.5)
                top_curve = 0.20 + 0.78 * math.sin(u * math.pi * 0.86)
                scallop = 0.05 * math.sin(u * math.pi * (5.0 if is_upper else 4.0))
                bot_curve = -(0.16 + 0.74 * math.sin(u * math.pi * 0.92) * (1.0 - 0.22 * u * u)) + scallop
                if v > top_curve or v < bot_curve:
                    continue

                yn = y / float(wh - 1)
                min_bite_d = 99.0
                if bites:
                    for bx, by, brx, bry in bites:
                        d = math.sqrt(((u - bx) / brx) ** 2 + ((yn - by) / bry) ** 2)
                        if d < min_bite_d:
                            min_bite_d = d
                    if min_bite_d < 1.0:
                        continue  # Burned away by fire!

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
                    col = WING_EDGE
                elif v_main1 or v_main2 or cross_rib:
                    col = WING_VEIN
                else:
                    col = lerp_c(WING_MEM1, WING_MEM2, u)

                # Apply realistic char, ash, ember, and smoke-stain gradient strictly on the outer wingtip & margin (u > 0.46)!
                if bites:
                    heat = max(0.0, (u - 0.46) / 0.54)
                    if min_bite_d < 1.24:
                        col = CHAR_BLACK
                    elif min_bite_d < 1.46:
                        col = SCORCH_GLOW if ((x + y * 3) % 5 == 0) else CHAR_DARK
                    elif min_bite_d < 1.78:
                        col = lerp_c(SCORCH_EMBER, SMOKE_SEPIA, (min_bite_d - 1.46) / 0.32)
                    elif min_bite_d < 2.35:
                        col = lerp_c(SMOKE_SEPIA, col, (min_bite_d - 1.78) / 0.57)
                    elif heat > 0.25:
                        col = lerp_c(col, SMOKE_SEPIA, min(0.55, (heat - 0.25) * 0.65))

                img128[oy + y][ox + x] = col

        # Guarantee ZERO floating pixels or diagonal-only stray crumbs on singed wings:
        # Keep strictly the main 4-connected wing component anchored to the inner root (x <= 3).
        if singed:
            visited = set()
            queue = []
            for sy in range(wh):
                for sx in range(min(4, ww)):
                    if img128[oy + sy][ox + sx][3] > 0:
                        visited.add((sx, sy))
                        queue.append((sx, sy))
            while queue:
                cx, cy = queue.pop()
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = cx + dx, cy + dy
                    if 0 <= nx < ww and 0 <= ny < wh and (nx, ny) not in visited:
                        if img128[oy + ny][ox + nx][3] > 0:
                            visited.add((nx, ny))
                            queue.append((nx, ny))
            for sy in range(wh):
                for sx in range(ww):
                    if img128[oy + sy][ox + sx][3] > 0 and (sx, sy) not in visited:
                        img128[oy + sy][ox + sx] = (0, 0, 0, 0)
            # Also prune any 1-pixel dangling spurs (<=1 4-neighbor) so edges have zero stray single pixels
            changed = True
            while changed:
                changed = False
                for sy in range(wh):
                    for sx in range(4, ww):
                        if img128[oy + sy][ox + sx][3] > 0:
                            nbrs = sum(
                                1
                                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))
                                if 0 <= sx + dx < ww and 0 <= sy + dy < wh and img128[oy + sy + dy][ox + sx + dx][3] > 0
                            )
                            if nbrs <= 1:
                                img128[oy + sy][ox + sx] = (0, 0, 0, 0)
                                changed = True

    for y in range(48, 80):
        for x in range(34):
            img128[y][x] = (0, 0, 0, 0)
    for y in range(104, 126):
        for x in range(38, 122):
            img128[y][x] = (0, 0, 0, 0)
    paint_wing_128(38, 104, 42, 20, is_upper=True, singed=False)
    paint_wing_128(80, 104, 42, 20, is_upper=True, singed=True)
    paint_wing_128(0, 48, 32, 16, is_upper=False, singed=False)
    paint_wing_128(0, 64, 32, 16, is_upper=False, singed=True)

    # Paint native 128x128 (20x24) Torso Front at (56, 24) & (20x12) Torso Top Collar/Shoulders at (100, 72):
    # Richly detailed emerald dress collar lapels, diagonal fabric folds above the bust, soft AO under the 3D hair locks,
    # and a silky-smooth monotonic fade down the waist!
    tf_pal = {
        "a": hex_rgba("#8E654F"),  # deep under-chin neck AO
        "b": hex_rgba("#AA7F67"),  # upper neck shadow
        "n": hex_rgba("#C59A7F"),  # mid neck warm skin
        "s": hex_rgba("#DCB297"),  # lower neck transition
        "S": hex_rgba("#E4C0A5"),  # lit collarbone skin in V-tip
        "r": hex_rgba("#382619"),  # dark espresso V-collar piping
        "c": hex_rgba("#4C3323"),  # warm brown inner collar / lacing border
        "L": hex_rgba("#634330"),  # lit center brown bodice
        "l": hex_rgba("#4E3424"),  # mid brown bodice
        "m": hex_rgba("#3D271B"),  # lower brown bodice
        "k": hex_rgba("#2D1B12"),  # under-bust & waist brown AO
        "P": hex_rgba("#587A48"),  # embroidered V-collar lapel highlight
        "E": hex_rgba("#4E6E40"),  # sunlit upper cup & lapel fold
        "G": hex_rgba("#435F36"),  # upper-mid emerald fabric
        "g": hex_rgba("#39522F"),  # mid emerald base
        "t": hex_rgba("#314729"),  # lower cup emerald & outer fold
        "f": hex_rgba("#2A3E23"),  # crease fold & waist step 1
        "e": hex_rgba("#263820"),  # waist step 2
        "d": hex_rgba("#22321D"),  # waist step 3
        "v": hex_rgba("#1E2C1A"),  # waist step 4 & soft hair-cast AO on fabric
        "u": hex_rgba("#1B2717"),  # waist step 5
        "D": hex_rgba("#162114"),  # belt-seam AO
    }
    torso_left10_rows = [
        "dttfrbaaab",  # 00  Y=23.7 shoulder seam: clean emerald shoulder (no chest hair shadow!) + dark piping 'r' + neck AO
        "tggErbbnnb",  # 01  diagonal emerald lapel 'E' framing V-collar piping
        "tggPErsssn",  # 02  sculpted collar lapel 'PE' + V-collar step + shaded neck
        "tggPErsSSS",  # 03  diagonal dress fold 'gPE' framing the V-neck + warm collarbone skin
        "gtfgPErSSS",  # 04  clean emerald shoulder & lapel continuing down toward upper chest
        "gttgPErcSS",  # 05  diagonal pleat 'tgPE' flowing into upper bodice
        "gGtgEPErSS",  # 06  double lapel fold 'EPE' converging above bust
        "gGGgEPErcS",  # 07  collar base meeting above sternum
        "gGGEEGEcrl",  # 08  upper bodice slope: diagonal folds open smoothly into emerald bust cups!
        "tGEEEEGgcl",  # 09  sunlit upper bust cup 'EEEE' + narrow brown center 'cl'
        "tGEEEEGgcL",  # 10  rounded bust apex highlight + lit brown center 'cL'
        "tgGEEEGtcl",  # 11  smooth mid-upper cup contour
        "ftgGGGgtcl",  # 12  smooth mid cup
        "fftgggtfcm",  # 13  rounded lower cup curve
        "feftttfelm",  # 14  lower cup transition into waist
        "defffffedm",  # 15  soft under-bust transition
        "dedddddedm",  # 16  waist step 1
        "vdddddddv" + "m",  # 17  waist step 2
        "vvdddddvv" + "k",  # 18  waist step 3
        "uvvvvvvvu" + "k",  # 19  waist step 4
        "uuvvvvuuu" + "k",  # 20  waist step 5
        "DuuuuuuuD" + "k",  # 21  waist step 6
        "DDuuuuuDD" + "k",  # 22  waist step 7
        "DDDDDDDDD" + "k",  # 23  belt seam AO
    ]
    for y, l10 in enumerate(torso_left10_rows):
        full20 = l10 + l10[::-1]
        for x, ch in enumerate(full20):
            img128[24 + y][56 + x] = tf_pal[ch]

    # Dedicated (100, 72, 20, 12) Torso Top ('up' face, pre-2x UV (50, 36, 10, 6)):
    torso_up_left10 = [
        "DDDDddaaaa",  # 00 back (+Z)
        "DDDDddaaaa",  # 01
        "DDDdfdaaaa",  # 02
        "DDdffdbaaa",  # 03
        "DDdffdbbaa",  # 04
        "Ddftfdbbba",  # 05 mid
        "Ddftgdbbbb",  # 06
        "dftggdrbbb",  # 07
        "dftgEdrnnn",  # 08 collar lapel fold wraps over shoulder top!
        "dftgPErnnn",  # 09
        "dftgPErnss",  # 10 near front (-Z)
        "dttfPErssS",  # 11 front edge (-Z)
    ]
    for y, l10 in enumerate(torso_up_left10):
        full20 = l10 + l10[::-1]
        for x, ch in enumerate(full20):
            img128[72 + y][100 + x] = tf_pal[ch]

    # =========================================================================
    # UNIFIED NATIVE 128x128 SHADING & PALETTE HARMONIZATION PASS
    # Brings EVERY body part (skirt, apron, bark, belt, sleeves, bracers, hands,
    # pauldrons, legs, boots, torso back, hair, horns, lanterns) up to the exact
    # same 128x128 pixel density, top-down lighting, AO, and woodland-emerald
    # color family as torso_front!
    # =========================================================================

    # A. Safety bottom margin at y=22..23 across head front/side/back (0..72) so even an old 12x12 UV never shows a gap:
    for x in range(72):
        img128[22][x] = scale_rgb(img128[21][x], 0.88)
        img128[23][x] = scale_rgb(img128[21][x], 0.80)

    # B. Native 128x128 Hair Strand Detail on Head Side (24,0,24,22), Head Back (48,0,24,22), Head Top (72,0,24,24) & Bob Back (32,24,24,22)
    H_HI2 = hex_rgba("#F6E3B4")
    H_HI1 = hex_rgba("#EDD6A2")
    H_MID = hex_rgba("#E1C792")
    H_SH1 = hex_rgba("#CBB07C")
    H_SH2 = hex_rgba("#B59866")
    H_ROOT = hex_rgba("#997B4E")
    strand_ramp = (H_SH1, H_MID, H_HI1, H_HI2, H_HI1, H_MID, H_SH2, H_MID)

    # Head Side (24, 0, 24, 22): preserve cheek skin at x < 6, y >= 8 with smooth 1px temple AO, refine 1px hair strands elsewhere
    for y in range(22):
        v_t = y / 21.0
        for x in range(24):
            if x < 6 and y >= 8:
                if x == 5 or y >= 20:
                    col = SKIN_SH
                elif x == 4 or y == 8 or y == 19:
                    col = SKIN_JAW_SH
                elif x == 3:
                    col = SKIN_MID_SH
                else:
                    col = lerp_c(SKIN_BASE, SKIN_MID_SH, v_t * 0.45)
            else:
                base = strand_ramp[(x + (y // 7)) % 8]
                if y <= 3:
                    base = lerp_c(H_HI2, base, y / 4.0)
                elif y >= 18:
                    base = lerp_c(base, H_ROOT, (y - 17) / 5.0 * 0.65)
                col = base
            img128[y][24 + x] = col

    # Head Back (48, 0, 24, 22)
    for y in range(22):
        for x in range(24):
            base = strand_ramp[(x + ((y // 8) % 2)) % 8]
            if y <= 3:
                base = lerp_c(H_HI2, base, y / 4.0)
            elif y >= 18:
                base = lerp_c(base, H_ROOT, (y - 17) / 5.0 * 0.6)
            img128[y][48 + x] = base

    # Head Top (72, 0, 24, 24): center parting + radiating 1px wheat-gold strands
    for y in range(24):
        for x in range(24):
            dist_c = abs(x - 12.5)
            if dist_c < 1.2:
                col = H_ROOT if y < 15 else H_SH2
            elif dist_c < 2.4:
                col = H_SH1
            else:
                col = strand_ramp[(x + (y // 6)) % 8]
                col = lerp_c(col, H_HI2, 0.25)
            img128[y][72 + x] = col

    # Clean Bob Back ("Карешка") at (32, 24, 24, 22): silky 1px strands + crisp layered bob cut tips
    bob_cut_24 = [19, 20, 21, 21, 20, 21, 21, 20, 21, 21, 21, 20, 20, 21, 21, 21, 20, 21, 21, 20, 21, 21, 20, 19]
    for y in range(22):
        for x in range(24):
            img128[24 + y][32 + x] = (0, 0, 0, 0)
            cut_y = bob_cut_24[x]
            if y > cut_y:
                continue
            base = strand_ramp[(x + (y // 9)) % 8]
            if y <= 3:
                base = lerp_c(base, H_HI2, (3 - y) * 0.12)
            elif y == cut_y:
                base = lerp_c(base, H_ROOT, 0.70)
            elif y == cut_y - 1:
                base = lerp_c(base, H_SH2, 0.45)
            img128[24 + y][32 + x] = base

    # C. Native 128x128 Torso Back & Sides (76, 24, 20, 24) — exact tf_pal emerald gradient + sculpted back lacing seam!
    tb_ramp = [
        tf_pal["d"], tf_pal["t"], tf_pal["g"], tf_pal["G"], tf_pal["G"], tf_pal["g"],
        tf_pal["g"], tf_pal["t"], tf_pal["t"], tf_pal["f"], tf_pal["f"], tf_pal["e"],
        tf_pal["e"], tf_pal["d"], tf_pal["d"], tf_pal["v"], tf_pal["v"], tf_pal["u"],
        tf_pal["u"], tf_pal["u"], tf_pal["D"], tf_pal["D"], tf_pal["D"], tf_pal["D"],
    ]
    for y in range(24):
        row_c = tb_ramp[y]
        for x in range(20):
            dx = abs(x - 9.5)
            if dx < 1.0:
                col = lerp_c(tf_pal["l"], tf_pal["k"], y / 23.0)
            elif dx < 2.0:
                col = lerp_c(tf_pal["c"], tf_pal["D"], y / 23.0 * 0.85)
            elif x in (0, 19):
                col = scale_rgb(row_c, 0.82)
            elif 4.0 <= dx <= 6.5 and 2 <= y <= 11:
                col = scale_rgb(row_c, 1.10)  # subtle shoulder-blade fabric sheen
            else:
                col = row_c
            img128[24 + y][76 + x] = col

    # D. Native 128x128 Sculpted Leather Corset Belt (96, 24, 20, 10)
    BL_RIM = hex_rgba("#21130C")
    BL_SH = hex_rgba("#382216")
    BL_MID = hex_rgba("#4E3222")
    BL_LIT = hex_rgba("#65432E")
    BL_HI = hex_rgba("#7D553B")
    BL_GOLD = hex_rgba("#C88A2E")
    for y in range(10):
        for x in range(20):
            dx = abs(x - 9.5)
            if y in (0, 9):
                col = BL_RIM
            elif y in (1, 8):
                col = BL_GOLD if (dx < 2.6 and y == 1) else (BL_SH if (x % 2 == 0) else BL_MID)
            else:
                # Center carved bronze-trimmed corset buckle + cylindrical leather folds
                if 1.5 <= dx <= 2.6 and 2 <= y <= 7:
                    col = BL_GOLD if y <= 4 else hex_rgba("#8F5D1B")
                elif dx < 1.5 and 3 <= y <= 6:
                    col = BL_RIM if y in (3, 6) else BL_SH
                elif x in (0, 19) or int(dx) == 5:
                    col = BL_SH
                elif y in (3, 4):
                    col = BL_HI if dx > 6 else BL_LIT
                else:
                    col = BL_MID
            img128[24 + y][96 + x] = col

    # E. Native 128x128 Crisp Golden Honeycomb Pauldrons — Side (96, 34, 14, 14) & Top (110, 34, 14, 14)
    P_BEV_HI = hex_rgba("#FFF5A6")
    P_BEV_MID = hex_rgba("#FFD954")
    P_RIB = hex_rgba("#F2AE14")
    P_RIB_SH = hex_rgba("#C47400")
    P_CELL_DEEP = hex_rgba("#9E4D00")
    P_CELL_MID = hex_rgba("#D97A00")
    P_CELL_GLOW = hex_rgba("#FFB81C")
    for y in range(14):
        for x in range(14):
            if y == 0 or x == 0:
                c = P_BEV_HI if (y == 0 and x < 12) else P_BEV_MID
            elif y == 13 or x == 13:
                c = P_RIB_SH
            elif y in (1, 6, 7, 12) or x in (1, 6, 7, 12):
                c = P_BEV_MID if (y == 1 or x == 1) else (P_RIB if (y + x) < 18 else P_RIB_SH)
            else:
                # Inside one of the 4 sculpted 4x4 honeycomb cells (2..5, 8..11)
                cx_i = (x - 2) if x < 6 else (x - 8)
                cy_i = (y - 2) if y < 6 else (y - 8)
                if cx_i == 0 and cy_i == 0:
                    c = P_RIB  # rounded hex corner
                elif cx_i == 3 and cy_i == 3:
                    c = P_BEV_HI  # crisp 1px honey droplet glint!
                elif cy_i <= 1 and cx_i <= 2:
                    c = P_CELL_DEEP
                elif cy_i == 3 or cx_i == 3:
                    c = P_CELL_GLOW
                else:
                    c = P_CELL_MID
            img128[34 + y][96 + x] = c
            img128[34 + y][110 + x] = scale_rgb(c, 1.10)

    # F. Native 128x128 Harmonized Woodland-Emerald Checkered Skirt!
    # Matches torso_front's olive-emerald hue family, starts with baked under-belt AO (#172315 -> #24361F),
    # drapes with subtle vertical cloth pleats, and finishes in a crisp 4-tone golden embroidered edge!
    SK_DARK_TOP = hex_rgba("#21321D")
    SK_DARK_BOT = hex_rgba("#385230")
    SK_LITE_TOP = hex_rgba("#31492B")
    SK_LITE_BOT = hex_rgba("#527542")
    G_STITCH = hex_rgba("#7D4900")
    G_DEEP = hex_rgba("#CF8200")
    G_BRIGHT = hex_rgba("#FFBF1F")
    G_SPEC = hex_rgba("#FFF29C")

    def skirt_check_col(x, y, w, h):
        vt = min(1.0, max(0.0, (y - 2.0) / max(1.0, h - 5.0)))
        chk = ((x // 3) + (y // 3)) % 2
        c_dark = lerp_c(SK_DARK_TOP, SK_DARK_BOT, vt)
        c_lite = lerp_c(SK_LITE_TOP, SK_LITE_BOT, vt)
        base = c_lite if chk == 1 else c_dark
        # Subtle 1px weave texture + vertical cloth pleat wave
        pleat = 0.93 + 0.13 * math.sin((x / max(1.0, w - 1.0)) * math.pi * 2.5)
        if (x % 3 == 2) or (y % 3 == 2):
            pleat *= 0.96
        if y == 0:
            return hex_rgba("#162114")  # exact match with torso_front bottom belt-seam AO!
        if y == 1:
            return scale_rgb(base, 0.62)
        if y == 2:
            return scale_rgb(base, 0.80)
        return scale_rgb(base, pleat)

    # F1. Front Checkered Skirt Flap (36, 48, 16, 24): diagonal inner V-slit on left (x=0) + stepped leaf-gold points at bottom
    for y in range(24):
        for x in range(16):
            img128[48 + y][36 + x] = (0, 0, 0, 0)
            # Diagonal inner slit + two organic leaf-tip points along bottom
            slit_x = max(0.0, (y - 9.0) * 0.52)
            hem_y = 18.2 + 2.4 * math.sin(x * 0.62) + (x / 15.0) * 1.6
            if x < slit_x or y > hem_y + 2.2:
                continue
            d_edge = min(x - slit_x, (hem_y + 2.2) - y)
            if y >= 9 and d_edge < 0.95:
                col = G_SPEC if (y > hem_y + 0.6) else G_BRIGHT
            elif y >= 9 and d_edge < 1.9:
                col = G_DEEP
            elif y >= 9 and d_edge < 2.6:
                col = lerp_c(G_STITCH, skirt_check_col(x, y, 16, 24), 0.35)
            else:
                col = skirt_check_col(x, y, 16, 24)
            img128[48 + y][36 + x] = col

    # F2. Side & Back Checkered Skirt Chevron (72, 48, 24, 20): symmetric V-chevron with 1px golden embroidery
    for y in range(20):
        for x in range(24):
            img128[48 + y][72 + x] = (0, 0, 0, 0)
            dx = abs(x - 11.5)
            hem_y = 17.6 - dx * 0.46
            if y > hem_y:
                continue
            d_hem = hem_y - y
            if d_hem < 1.0:
                col = G_SPEC if dx < 2.5 else G_BRIGHT
            elif d_hem < 2.0:
                col = G_DEEP
            elif d_hem < 2.7:
                col = lerp_c(G_STITCH, skirt_check_col(x, y, 24, 20), 0.35)
            else:
                col = skirt_check_col(x, y, 24, 20)
            img128[48 + y][72 + x] = col

    # G. Native 128x128 Center Pointed Apron (56, 48, 16, 30) — exact tf_pal emerald box-pleat & flap cast-shadow!
    for y in range(30):
        vt = y / 29.0
        for x in range(16):
            img128[48 + y][56 + x] = (0, 0, 0, 0)
            dx = abs(x - 7.5)
            cutoff = 28.6 - dx * 1.35
            if y > cutoff:
                continue
            # Sculpted vertical pleat + baked cast shadow from overlapping outer checkered flaps at upper sides
            flap_ao = max(0.0, 1.0 - max(0.0, (y - 3.0) * 0.08) - max(0.0, (6.5 - dx) * 0.22))
            if y == 0:
                col = tf_pal["D"]
            elif cutoff - y < 1.1 or dx >= 6.4:
                col = tf_pal["u"]
            elif dx < 1.3:
                col = lerp_c(tf_pal["G"], tf_pal["E"], 0.55 * (1.0 - vt * 0.35))
            elif dx < 3.0:
                col = lerp_c(tf_pal["g"], tf_pal["t"], vt * 0.5)
            elif dx < 4.8:
                col = lerp_c(tf_pal["f"], tf_pal["d"], vt * 0.6)
            else:
                col = tf_pal["v"]
            if y <= 2:
                col = lerp_c(tf_pal["D"], col, y / 3.0)
            if flap_ao > 0.05:
                col = lerp_c(col, tf_pal["D"], min(0.75, flap_ao * 0.65))
            img128[48 + y][56 + x] = col

    # H. Native 128x128 Woody Bark/Root Under-Skirt Ribbons (100, 48, 20, 24)
    BK_DEEP = hex_rgba("#1A0F0C")
    BK_DARK = hex_rgba("#2B1914")
    BK_MID = hex_rgba("#3E261E")
    BK_HI = hex_rgba("#54362B")
    ribbon_len = [18, 19, 17, 13, 19, 21, 20, 14, 21, 22, 22, 21, 14, 20, 21, 19, 13, 17, 19, 18]
    for y in range(24):
        for x in range(20):
            img128[48 + y][100 + x] = (0, 0, 0, 0)
            max_y = ribbon_len[x]
            if y > max_y:
                continue
            if y >= 13 and x in (3, 7, 12, 16) and y > max_y - 3:
                continue
            grain = (x * 3 + (y // 3)) % 5
            if y <= 2:
                col = BK_DEEP
            elif y <= 4 or y >= max_y - 1 or x in (3, 7, 12, 16):
                col = BK_DARK
            elif grain in (1, 2):
                col = BK_HI
            elif grain == 0:
                col = BK_DARK
            else:
                col = BK_MID
            img128[48 + y][100 + x] = col

    # I. Native 128x128 Sleeves & Hands (0, 88, 10, 30) + Sculpted Leather Forearm Bracers (12, 88, 10, 14)
    for y in range(30):
        for x in range(10):
            dx = abs(x - 4.5)
            if y < 22:
                # Woodland emerald sleeve matching torso_front 1:1
                vt = y / 21.0
                if y <= 2:
                    col = tf_pal["D"]  # under-pauldron baked AO
                elif y <= 4:
                    col = lerp_c(tf_pal["v"], tf_pal["t"], (y - 2) / 3.0)
                else:
                    if dx < 1.2:
                        col = lerp_c(tf_pal["E"], tf_pal["g"], vt * 0.65)
                    elif dx < 2.6:
                        col = lerp_c(tf_pal["G"], tf_pal["t"], vt * 0.7)
                    elif dx < 3.8:
                        col = lerp_c(tf_pal["t"], tf_pal["d"], vt * 0.7)
                    else:
                        col = tf_pal["v"]
                    # Subtle diagonal sleeve crease
                    if abs((x - 2) - (y - 6) * 0.35) < 0.7 and 6 <= y <= 16:
                        col = scale_rgb(col, 0.86)
            else:
                # Finely shaded 128x128 hand & fingers below bracer
                hy = y - 22
                if hy == 0:
                    col = SKIN_DEEP_AO if dx > 3.0 else SKIN_SH
                elif hy == 1:
                    col = SKIN_SH if dx > 2.8 else SKIN_JAW_SH
                elif dx > 3.5:
                    col = SKIN_JAW_SH
                elif hy >= 5 and x in (2, 5, 7):
                    col = SKIN_MID_SH  # delicate 1px finger separation
                elif dx < 2.0 and 3 <= hy <= 6:
                    col = SKIN_HI
                else:
                    col = SKIN_BASE
            img128[88 + y][x] = col

    # Sculpted Leather Forearm Bracer (12, 88, 10, 14): leaf-notched top rim + bevel + cross-laced cord!
    for y in range(14):
        for x in range(10):
            img128[88 + y][12 + x] = (0, 0, 0, 0)
            notch = (y == 0 and x in (2, 3, 6, 7)) or (y == 1 and x in (2, 7))
            if notch:
                continue
            is_top_rim = (y == 0) or (y == 1 and x in (3, 6)) or (y == 2 and x in (2, 7))
            dx = abs(x - 4.5)
            if y == 13:
                col = BL_RIM
            elif is_top_rim:
                col = BL_HI if dx < 3.5 else BL_MID
            elif dx < 0.9 and 3 <= y <= 11:
                col = BL_HI if (y % 3 == 1) else BL_RIM  # crisp cross-lacing knots!
            elif dx < 1.8 and 3 <= y <= 11 and (y % 3 == 0):
                col = BL_SH
            elif dx > 3.6:
                col = BL_SH
            elif dx < 2.6:
                col = lerp_c(BL_LIT, BL_MID, y / 13.0)
            else:
                col = lerp_c(BL_MID, BL_SH, y / 13.0 * 0.7)
            img128[88 + y][12 + x] = col

    # J. Native 128x128 Smooth Cylindrical Legs & Woodland Leather Boots (24, 88, 12, 36) + Boot Cuffs (38, 88, 12, 8)
    for y in range(36):
        for x in range(12):
            dx = abs(x - 5.5)
            if y <= 5:
                col = tf_pal["D"]
            elif y < 30:
                # Smooth warm skirt-cast AO gradient down into sunlit sculpted shins
                lt = (y - 6) / 23.0
                if dx > 4.4:
                    base = SKIN_JAW_SH
                elif dx > 3.0:
                    base = SKIN_MID_SH
                elif dx > 1.5:
                    base = SKIN_BASE
                else:
                    base = SKIN_HI
                if lt < 0.38:
                    ao_t = lt / 0.38
                    cast = lerp_c(SKIN_DEEP_AO, SKIN_SH, ao_t)
                    col = lerp_c(cast, base, ao_t * 0.75)
                elif y >= 28:
                    col = lerp_c(base, SKIN_SH, (y - 27) * 0.25)  # soft ankle AO above boot cuff
                else:
                    col = base
            else:
                # Boot base (y = 30..35)
                by = y - 30
                if by == 5:
                    col = BK_DEEP
                elif by == 0:
                    col = BL_HI if dx < 2.5 else BL_MID
                elif dx < 2.0 and by <= 3:
                    col = BL_LIT
                elif dx > 4.2:
                    col = BK_DARK
                else:
                    col = BK_MID
            img128[88 + y][24 + x] = col

    # 3D Boot Cuff (38, 88, 12, 8)
    for y in range(8):
        for x in range(12):
            dx = abs(x - 5.5)
            if y == 0:
                col = BL_HI if dx < 3.5 else BL_MID
            elif y == 7:
                col = BK_DEEP
            elif y == 1 and dx < 2.5:
                col = BL_GOLD if dx < 1.0 else BL_HI  # tiny warm buckle/stitch glint at boot front!
            elif dx > 4.2:
                col = BK_DARK
            elif dx < 2.2:
                col = BL_MID
            else:
                col = BK_MID
            img128[88 + y][38 + x] = col

    # K. Native 128x128 Wood-Grain Horns (62, 88, 12, 16) & Glowing Honeycomb Lanterns (94, 88, 12, 12)
    for y in range(16):
        for x in range(12):
            dx = abs(x - 5.5)
            grain = (x * 2 + (y // 4)) % 4
            if dx > 4.2:
                col = HORN_SH
            elif dx < 2.0 or y == 0:
                col = lerp_c(HORN_HI, hex_rgba("#8D6758"), 0.4 if grain == 1 else 0.0)
            else:
                col = HORN_SH if grain == 0 else HORN_BASE
            img128[88 + y][62 + x] = col

    for y in range(12):
        for x in range(12):
            if y in (0, 11) or x in (0, 11):
                col = P_BEV_HI if y == 0 else P_RIB
            elif y in (4, 7) or x in (4, 7):
                col = P_BEV_MID
            else:
                col = P_BEV_HI if ((x + y) % 3 == 0) else P_CELL_GLOW
            img128[88 + y][94 + x] = col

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
        # 2. Torso (Seamless flush-top double-wedge bodice cups with ZERO top/bottom horizontal bars,
        # plus 3D contoured collarbone-to-chest blonde hair locks flowing naturally from the head!)
        {
            "name": "torso",
            "pivot": [0, 15.0, 0],
            "parent": "waist",
            "cubes": [
                make_cube(
                    [-3.5, 15.0, -2.0],
                    [7.0, 8.7, 4.0],
                    (38, 12, 10, 12),
                    face_overrides={
                        "north": {"uv": [28, 12], "uv_size": [10, 12]},
                        "up": {"uv": [50, 36], "uv_size": [10, 6]},
                        "down": {"uv": [38, 21], "uv_size": [10, 3]},
                    },
                ),
                # Flush-Top Sloped Upper Bust Cups (Note: +X in geo becomes -X in Blockbench, so +X uses right half UV [34,15] and -X uses left half UV [28,15]!)
                make_cube(
                    [0.70, 18.625, -2.00],
                    [2.78, 2.90, 0.32],
                    (38, 15, 4, 4),
                    pivot=[2.1, 21.525, -2.00],
                    rotation=[-5.0, 0, 0],
                    face_overrides={
                        "north": {"uv": [34, 15], "uv_size": [4, 4]},
                        "up": TRANS_1X1,
                        "down": TRANS_1X1,
                    },
                ),
                make_cube(
                    [-3.48, 18.625, -2.00],
                    [2.78, 2.90, 0.32],
                    (38, 15, 4, 4),
                    pivot=[-2.1, 21.525, -2.00],
                    rotation=[-5.0, 0, 0],
                    face_overrides={
                        "north": {"uv": [28, 15], "uv_size": [4, 4]},
                        "up": TRANS_1X1,
                        "down": TRANS_1X1,
                    },
                ),
                # Flush-Bottom Lower Bust Return Wedges
                make_cube(
                    [0.70, 17.55, -2.00],
                    [2.78, 1.10, 0.28],
                    (38, 19, 4, 1.5),
                    pivot=[2.1, 17.55, -2.00],
                    rotation=[13.2, 0, 0],
                    face_overrides={
                        "north": {"uv": [34, 19], "uv_size": [4, 1.5]},
                        "up": TRANS_1X1,
                        "down": TRANS_1X1,
                    },
                ),
                make_cube(
                    [-3.48, 17.55, -2.00],
                    [2.78, 1.10, 0.28],
                    (38, 19, 4, 1.5),
                    pivot=[-2.1, 17.55, -2.00],
                    rotation=[13.2, 0, 0],
                    face_overrides={
                        "north": {"uv": [28, 19], "uv_size": [4, 1.5]},
                        "up": TRANS_1X1,
                        "down": TRANS_1X1,
                    },
                ),
            ],
        },
        # 3. Head with Clean Jaw-Length Bob Haircut ("Карешка" — zero hair below neck/on chest, ZERO neck-to-head gap!)
        {
            "name": "head",
            "pivot": [0, 23.80, 0],
            "parent": "torso",
            "cubes": [
                # Enlarged deep-seated throat/neck core (Y=23.05..24.50, X=-2.15..+2.15, Z=-1.97..+1.91)
                # Sinks 0.65 into torso and 0.70 up into head so NO slit or gap is ever visible from any angle!
                make_cube([-2.15, 23.05, -1.97], [4.30, 1.45, 3.88], (48, 0, 12, 6)),
                # Main head cube (8.8 x 8.0 x 8.4 seated snugly at Y=23.80, just 0.10 above shoulders!)
                make_cube(
                    [-4.4, 23.80, -4.2],
                    [8.8, 8.0, 8.4],
                    (12, 0, 12, 11),
                    face_overrides={
                        "north": {"uv": [0, 0], "uv_size": [12, 11]},
                        "south": {"uv": [24, 0], "uv_size": [12, 11]},
                        "east": {"uv": [12, 0], "uv_size": [12, 11]},
                        "west": {"uv": [24, 0], "uv_size": [-12, 11]},
                        "up": {"uv": [36, 0], "uv_size": [12, 12]},
                        "down": {"uv": [48, 0], "uv_size": [12, 4]},
                    },
                ),
                # Subtle 3D Green Leaf Wreath on rows 1..2 (inflate=0.18, wide front opening at UV (0, 60, 12, 2) with ZERO overlap!)
                make_cube(
                    [-4.4, 29.62, -4.2],
                    [8.8, 1.45, 8.4],
                    (0, 12, 12, 2),
                    inflate=0.18,
                    face_overrides={
                        "north": {"uv": [0, 60], "uv_size": [12, 2]},
                        "up": TRANS_1X1,
                        "down": TRANS_1X1,
                    },
                ),
                # Subtle crown & temple leaf tips matching concept art
                make_cube([-2.05, 31.65, -4.18], [0.75, 0.58, 0.22], (38, 44, 4, 3), pivot=[-1.7, 31.7, -4.05], rotation=[0, 0, 4], face_overrides=PLANE_Z_CLEAN),
                make_cube([4.25, 30.95, -1.2], [1.25, 0.75, 0.22], (38, 44, 4, 3), pivot=[4.35, 31.3, -1.1], rotation=[0, 0, -14], face_overrides=PLANE_Z_CLEAN),
                make_cube([-5.50, 30.95, -1.2], [1.25, 0.75, 0.22], (38, 44, 4, 3), pivot=[-4.35, 31.3, -1.1], rotation=[0, 0, 14], face_overrides=PLANE_Z_CLEAN),
                # Subtle lower-jaw bob tips at outer corners (Y=23.50..25.15, zero vertical strip cutting across forehead bangs!)
                make_cube(
                    [3.66, 23.50, -4.20], [0.74, 1.65, 0.44], (12, 16, 4, 3), inflate=0.02,
                    face_overrides={"down": {"uv": [13, 19], "uv_size": [2, 1]}},
                ),
                make_cube(
                    [-4.40, 23.50, -4.20], [0.74, 1.65, 0.44], (12, 16, 4, 3), inflate=0.02,
                    face_overrides={"down": {"uv": [13, 19], "uv_size": [2, 1]}},
                ),
            ],
        },
    ]

    # Elven Ears aligned with lowered brow/eye rows (Y=25.95..27.60, angled back 15 deg & up 10 deg)
    for side, sgn in (("l", 1), ("r", -1)):
        ear_uv = {
            "north": {"uv": [26 if sgn > 0 else 30, 44], "uv_size": [4 * sgn, 3]},
            "south": {"uv": [30 if sgn > 0 else 26, 44], "uv_size": [-4 * sgn, 3]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox = 4.3 * sgn if sgn > 0 else -4.3 - 2.3
        bones.append({
            "name": f"ear_{side}",
            "pivot": [4.35 * sgn, 26.8, -0.8],
            "parent": "head",
            "rotation": [0, -15 * sgn, -10 * sgn],
            "cubes": [
                make_cube([ox, 25.95, -1.0], [2.3, 1.65, 0.45], (26, 44, 4, 3), face_overrides=ear_uv),
            ],
        })

    # Back Hair — Neat Jaw/Nape-Length Bob Haircut ("Карешка" — top + inflate = 31.78 <= 31.80 so it NEVER elongates the head!)
    bones.append({
        "name": "hair_back",
        "pivot": [0, 27.8, 3.8],
        "parent": "head",
        "cubes": [
            make_cube(
                [-4.4, 23.70, 0.2],
                [8.8, 7.82, 4.0],
                (16, 12, 12, 11),
                inflate=0.26,
                face_overrides={
                    "north": TRANS_1X1,
                    "south": {"uv": [16, 12], "uv_size": [12, 11]},
                    "east": {"uv": [16, 12], "uv_size": [8, 11]},
                    "west": {"uv": [24, 12], "uv_size": [-8, 11]},
                    "up": {"uv": [36, 4], "uv_size": [12, 8]},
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

    # Clean Tailored 360-degree A-Line Skirt with True Physical Z-Layering (skirt_fl/fr strictly 0.30..0.55 units ahead of skirt_front!)
    bones.append({
        "name": "skirt_front",
        "pivot": [0, 12.5, -1.80],
        "parent": "waist",
        "rotation": [-7, 0, 0],
        "cubes": [
            make_cube([-1.75, 2.5, -1.86], [3.50, 10.2, 0.16], (28, 24, 8, 15), face_overrides=PLANE_Z_CLEAN),
        ],
    })
    bones.append({
        "name": "skirt_back",
        "pivot": [0, 12.5, 1.85],
        "parent": "waist",
        "rotation": [9, 0, 0],
        "cubes": [
            make_cube(
                [-3.35, 5.2, 1.76],
                [6.70, 7.8, 0.30],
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
            make_cube([-2.1, 3.3, 1.52], [4.2, 8.8, 0.16], (28, 24, 8, 15), face_overrides=PLANE_Z_CLEAN),
            make_cube([0.95, 3.2, 1.48], [2.35, 6.0, 0.16], (50, 24, 10, 12), pivot=[0.95, 12.4, 1.5], rotation=[0, 0, -10], face_overrides=PLANE_Z_CLEAN),
            make_cube([-3.30, 3.2, 1.48], [2.35, 6.0, 0.16], (50, 24, 10, 12), pivot=[-0.95, 12.4, 1.5], rotation=[0, 0, 10], face_overrides=PLANE_Z_CLEAN),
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
        fx = 0.12 if sgn > 0 else -3.37
        fbx = 1.05 if sgn > 0 else -3.30
        bones.append({
            "name": f"skirt_f{side}",
            "pivot": [1.75 * sgn, 12.5, -2.02],
            "parent": "waist",
            "rotation": [-9, -3 * sgn, -14 * sgn],
            "cubes": [
                # Outer Front A-line checkered leaf flap (Z=-2.15..-1.91, strictly in front of skirt_front Z=-1.86!)
                make_cube([fx, 5.2, -2.15], [3.25, 7.8, 0.24], (18, 24, 8, 12), face_overrides=flap_uv),
                # Chunky bark ribbon strictly behind green flap (Z=-1.92) & outside skirt_front lower taper!
                make_cube([fbx, 3.2, -1.92], [2.25, 6.0, 0.14], (50, 24, 10, 12), face_overrides=PLANE_Z_CLEAN),
            ],
        })

        # Side Chevron Panel positioned cleanly outside thigh (+-3.30) and tucked inside front/back Z-planes (-2.04..+2.04)!
        sx_green = (3.24 * sgn) if sgn > 0 else (-3.24 - 0.30)
        sx_bark = (3.04 * sgn) if sgn > 0 else (-3.04 - 0.16)
        bones.append({
            "name": f"skirt_bark_{side}",
            "pivot": [3.38 * sgn, 12.5, 0.0],
            "parent": "waist",
            "rotation": [0, 0, -13 * sgn],
            "cubes": [
                make_cube([sx_green, 5.3, -2.04], [0.30, 7.9, 4.08], (36, 24, 12, 10), face_overrides=PLANE_X_CLEAN),
                make_cube([sx_bark, 3.1, -1.86], [0.16, 6.3, 3.72], (50, 24, 10, 12), face_overrides=PLANE_X_CLEAN),
            ],
        })

    # 4 Enlarged Fairy/Bee Wings: Left pair healthy ('l', sgn=+1), Right pair fire-singed & slightly drooping ('r', sgn=-1)!
    for side, sgn in (("l", 1), ("r", -1)):
        is_burned = (side == "r")
        up_u0 = 40 if is_burned else 19
        up_uv = {
            "north": {"uv": [up_u0 if sgn > 0 else up_u0 + 21, 52], "uv_size": [21 * sgn, 10]},
            "south": {"uv": [up_u0 + 21 if sgn > 0 else up_u0, 52], "uv_size": [-21 * sgn, 10]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox_up = 1.4 if sgn > 0 else -1.4 - 20.5
        up_lift = -26 * sgn if is_burned else -33 * sgn  # Burned right upper wing droops slightly!
        bones.append({
            "name": f"wings_upper_{side}",
            "pivot": [1.4 * sgn, 21.3, 2.40],
            "parent": "torso",
            "rotation": [0, -20 * sgn, up_lift],
            "cubes": [
                make_cube([ox_up, 17.0, 2.35], [20.5, 9.8, 0.2], (up_u0, 52, 21, 10), face_overrides=up_uv),
            ],
        })

        lo_v0 = 32 if is_burned else 24
        lo_uv = {
            "north": {"uv": [0 if sgn > 0 else 16, lo_v0], "uv_size": [16 * sgn, 8]},
            "south": {"uv": [16 if sgn > 0 else 0, lo_v0], "uv_size": [-16 * sgn, 8]},
            "east": TRANS_1X1,
            "west": TRANS_1X1,
            "up": TRANS_1X1,
            "down": TRANS_1X1,
        }
        ox_lo = 1.4 if sgn > 0 else -1.4 - 15.8
        lo_drop = 28 * sgn if is_burned else 24 * sgn
        bones.append({
            "name": f"wings_lower_{side}",
            "pivot": [1.4 * sgn, 18.2, 2.40],
            "parent": "torso",
            "rotation": [0, -15 * sgn, lo_drop],
            "cubes": [
                make_cube([ox_lo, 14.6, 2.35], [15.8, 7.6, 0.2], (0, lo_v0, 16, 8), face_overrides=lo_uv),
            ],
        })

    # Tree-Branch Horns (4-5 segments thickness 1.2-1.5, angles 25-40 deg, total height ~43) + Leaves (2x1x0.2) + 3x3 Glowing Cross-Sparks!
    horn_cubes = []
    for sgn in (1, -1):
        horn_cubes.extend([
            # Base trunk rising outward at 38 deg (rooted at Y=31.3 inside the Y=31.80 crown!)
            make_cube([2.3 * sgn - 0.7, 31.3, -0.9], [1.4, 4.5, 1.4], (31, 44, 6, 8), pivot=[2.3 * sgn, 31.6, -0.2], rotation=[-4, 0, 38 * sgn]),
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
                for k, fd in list(uv.items()):
                    uv[k] = {
                        "uv": [fd["uv"][0] * 2, fd["uv"][1] * 2],
                        "uv_size": [fd["uv_size"][0] * 2, fd["uv_size"][1] * 2],
                    }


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
                    "skirt_front": {"rotation": {"0.0": [0, 0, 0], "1.5": [-1.5, 0, 0], "3.0": [0, 0, 0]}},
                    "skirt_fl": {"rotation": {"0.0": [0, 0, 0], "1.5": [-2.0, 0, -1.0], "3.0": [0, 0, 0]}},
                    "skirt_fr": {"rotation": {"0.0": [0, 0, 0], "1.5": [-2.0, 0, 1.0], "3.0": [0, 0, 0]}},
                    "skirt_back": {"rotation": {"0.0": [0, 0, 0], "1.5": [2.0, 0, 0], "3.0": [0, 0, 0]}},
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
                    "waist": {"position": {"0.0": [0, 0, 0], "0.3": [0, 0.45, 0], "0.6": [0, 0, 0], "0.9": [0, 0.45, 0], "1.2": [0, 0, 0]}},
                    "left_leg": {"rotation": {"0.0": [-12, 0, 0], "0.3": [0, 0, 0], "0.6": [12, 0, 0], "0.9": [0, 0, 0], "1.2": [-12, 0, 0]}},
                    "right_leg": {"rotation": {"0.0": [12, 0, 0], "0.3": [0, 0, 0], "0.6": [-12, 0, 0], "0.9": [0, 0, 0], "1.2": [12, 0, 0]}},
                    # Strictly ordered layered cloth keyframes:
                    # Outer flaps (skirt_fl & skirt_fr) ALWAYS pitch >= inner apron (skirt_front) at every instant t,
                    # and side hip panels (skirt_bark_l/r) NEVER pitch in X! Zero layer-to-layer or leg-to-skirt clipping!
                    "skirt_front": {
                        "rotation": {
                            "0.0": [-10, 0, 0],
                            "0.3": [-3, 0, 0],
                            "0.6": [-10, 0, 0],
                            "0.9": [-3, 0, 0],
                            "1.2": [-10, 0, 0],
                        }
                    },
                    "skirt_fl": {
                        "rotation": {
                            "0.0": [-12, 0, -2],
                            "0.3": [-4, 0, -1],
                            "0.6": [-10, 0, 0],
                            "0.9": [-4, 0, -1],
                            "1.2": [-12, 0, -2],
                        }
                    },
                    "skirt_fr": {
                        "rotation": {
                            "0.0": [-10, 0, 0],
                            "0.3": [-4, 0, 1],
                            "0.6": [-12, 0, 2],
                            "0.9": [-4, 0, 1],
                            "1.2": [-10, 0, 0],
                        }
                    },
                    "skirt_back": {
                        "rotation": {
                            "0.0": [12, 0, 1],
                            "0.3": [4, 0, 0],
                            "0.6": [12, 0, -1],
                            "0.9": [4, 0, 0],
                            "1.2": [12, 0, 1],
                        }
                    },
                    "skirt_bark_l": {
                        "rotation": {
                            "0.0": [0, 0, -2],
                            "0.3": [0, 0, -0.5],
                            "0.6": [0, 0, -1],
                            "0.9": [0, 0, -0.5],
                            "1.2": [0, 0, -2],
                        }
                    },
                    "skirt_bark_r": {
                        "rotation": {
                            "0.0": [0, 0, 1],
                            "0.3": [0, 0, 0.5],
                            "0.6": [0, 0, 2],
                            "0.9": [0, 0, 0.5],
                            "1.2": [0, 0, 1],
                        }
                    },
                    "left_arm": {"rotation": {"0.0": [11, 0, 0], "0.6": [-11, 0, 0], "1.2": [11, 0, 0]}},
                    "right_arm": {"rotation": {"0.0": [-11, 0, 0], "0.6": [11, 0, 0], "1.2": [-11, 0, 0]}},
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
                    "skirt_front": {"rotation": {"0.0": [0, 0, 0], "0.6": [-5, 0, 0], "1.2": [-6, 0, 0], "1.8": [0, 0, 0]}},
                    "skirt_fl": {"rotation": {"0.0": [0, 0, 0], "0.6": [-7, 0, -3], "1.2": [-8, 0, -4], "1.8": [0, 0, 0]}},
                    "skirt_fr": {"rotation": {"0.0": [0, 0, 0], "0.6": [-7, 0, 3], "1.2": [-8, 0, 4], "1.8": [0, 0, 0]}},
                    "skirt_back": {"rotation": {"0.0": [0, 0, 0], "0.6": [6, 0, 0], "1.2": [7, 0, 0], "1.8": [0, 0, 0]}},
                    "skirt_bark_l": {"rotation": {"0.0": [0, 0, 0], "0.6": [0, 0, -3], "1.2": [0, 0, -4], "1.8": [0, 0, 0]}},
                    "skirt_bark_r": {"rotation": {"0.0": [0, 0, 0], "0.6": [0, 0, 3], "1.2": [0, 0, 4], "1.8": [0, 0, 0]}},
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
                    "skirt_front": {"rotation": {"0.0": [0, 0, 0], "0.35": [-7, 0, 0], "0.9": [0, 0, 0]}},
                    "skirt_fl": {"rotation": {"0.0": [0, 0, 0], "0.35": [-9, 0, -3], "0.9": [0, 0, 0]}},
                    "skirt_fr": {"rotation": {"0.0": [0, 0, 0], "0.35": [-9, 0, 3], "0.9": [0, 0, 0]}},
                    "skirt_back": {"rotation": {"0.0": [0, 0, 0], "0.35": [6, 0, 0], "0.9": [0, 0, 0]}},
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
