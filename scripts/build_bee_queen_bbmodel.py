#!/usr/bin/env python3
"""Generate The Bee Queen Boss (bee_queen) — STRICT 64x64 HAND-CRAFTED PIXEL-ART MODEL.
Stage 1 Modeling, Texturing & 31-Bone Rig ONLY (NO animations, NO Java code, NO mod src writes):
  - <artifact_dir>/scratch/bee_queen.geo.json   (Bedrock 1.12.0, 64x64, exact 31-bone rig)
  - bbmodels/bee_queen.png                      (64x64 hand-crafted pixel-art atlas)
  - bbmodels/bee_queen_e.png                    (64x64 emissive mask)

Proportions: harmonious queen_bee_updated silhouette scaled x1.20 (~2.39 blocks to crown of head).
Hair: clean jaw-length ginger bob ("карешка") — NO 3D braid brick!
Wings: proven build_queen_bee_model.py rotation signs (left intact +X, right half-scorched -X).
Weapon: The Hive-Crook staff held cleanly in left hand (+X) in negative space — NO bees!

Pure Python + Pillow (no numpy).
"""

import json
from collections import deque
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ARTIFACT_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46")
SCRATCH_GEO = ARTIFACT_DIR / "scratch" / "bee_queen.geo.json"
BBMODEL_DIR = ROOT / "bbmodels"
TEX_PATH = BBMODEL_DIR / "bee_queen.png"
EMI_PATH = BBMODEL_DIR / "bee_queen_e.png"

TEX_W = 64
TEX_H = 64
S = 1.28  # Minecraft-true head 7.8x7.6x7.6 over chest 7.6x4.0 -> crown Y = 38.02 (2.38 blocks)

# ── Strictly non-overlapping 64x64 Atlas Rectangles: (x, y, w, h) ──
UV = {
    "FACE":             (0,  0,  12, 11),
    "HEAD_SIDE":        (12, 0,  12, 11),
    "HEAD_BACK":        (24, 0,  12, 11),
    "HEAD_TOP":         (36, 0,  12, 12),
    "NECK_AO":          (48, 0,  12, 12),
    "TRANS":            (63, 0,  1,  1),

    "WREATH_BAND":      (0,  12, 12, 2),
    "BOB_BACK":         (16, 12, 12, 11),
    "TORSO_FRONT":      (28, 12, 10, 12),
    "TORSO_BACK":       (38, 12, 10, 12),
    "WOOD":             (48, 12, 6,  8),
    "LEAF":             (54, 12, 4,  3),
    "FLOWER":           (58, 12, 3,  3),

    "CHARM_HIVE":       (48, 20, 6,  6),
    "CHAIN":            (54, 20, 4,  4),
    "STAFF_HIVE":       (58, 20, 6,  6),
    "STAFF_HOLE":       (48, 26, 4,  4),
    "STAFF_DRIP":       (52, 26, 4,  6),
    "CHARCOAL":         (56, 26, 4,  4),

    "WING_LO_INTACT":   (0,  24, 16, 8),
    "WING_LO_SCORCHED": (0,  34, 16, 8),
    "SKIRT_FLAP":       (18, 24, 8,  12),
    "SKIRT_APRON":      (28, 24, 8,  15),
    "SKIRT_CHEVRON":    (36, 24, 12, 10),

    "ARM":              (0,  44, 5,  15),
    "LEG":              (6,  44, 6,  16),
    "BOOT_CUFF":        (12, 44, 6,  4),
    "ARM_WRAP":         (12, 48, 6,  4),
    "BELT":             (12, 52, 4,  4),
    "EAR":              (18, 44, 4,  3),

    "WING_UP_INTACT":   (18, 52, 21, 10),
    "WING_UP_SCORCHED": (39, 52, 21, 10),
    "WREATH_FRONT":     (0,  62, 12, 2),
}

REQUIRED_BONES = [
    "root",
    "body_lower",
    "skirt_front", "skirt_back", "skirt_left", "skirt_right",
    "leg_left", "shin_left",
    "leg_right", "shin_right",
    "torso",
    "chest",
    "head",
    "hair_back",
    "ear_left", "ear_right",
    "antlers", "antler_charm_left", "antler_charm_right",
    "wings_root",
    "wing_left_upper", "wing_left_lower",
    "wing_right_upper", "wing_right_lower",
    "arm_left", "forearm_left", "staff_hive_crook", "staff_chain", "hive_lantern",
    "arm_right", "forearm_right",
]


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


def scale_rgb(c, f, a=None):
    out_a = c[3] if (a is None and len(c) > 3) else (255 if a is None else a)
    return (
        max(0, min(255, int(round(c[0] * f)))),
        max(0, min(255, int(round(c[1] * f)))),
        max(0, min(255, int(round(c[2] * f)))),
        out_a,
    )


def fuv(name, fx0=0.0, fy0=0.0, fx1=1.0, fy1=1.0, flip_u=False):
    x, y, w, h = UV[name]
    u0, u1 = x + w * fx0, x + w * fx1
    v0, v1 = y + h * fy0, y + h * fy1
    if flip_u:
        return {"uv": [round(u1, 3), round(v0, 3)], "uv_size": [round(u0 - u1, 3), round(v1 - v0, 3)]}
    return {"uv": [round(u0, 3), round(v0, 3)], "uv_size": [round(u1 - u0, 3), round(v1 - v0, 3)]}


def rect_uv(u, v, su, sv):
    return {"uv": [round(u, 3), round(v, 3)], "uv_size": [round(su, 3), round(sv, 3)]}


def box_uv(all_uv, north=None, south=None, east=None, west=None, up=None, down=None):
    # Guardrail #8: south NEVER falls back to north!
    return {
        "north": north if north is not None else all_uv,
        "south": south if south is not None else all_uv,
        "east":  east  if east  is not None else all_uv,
        "west":  west  if west  is not None else (east if east is not None else all_uv),
        "up":    up    if up    is not None else all_uv,
        "down":  down  if down  is not None else (up if up is not None else all_uv),
    }


def plane_z(front_uv, back_uv=None):
    t = fuv("TRANS")
    return box_uv(all_uv=t, north=front_uv, south=(back_uv if back_uv is not None else front_uv))


def plane_x(east_uv, west_uv=None):
    t = fuv("TRANS")
    return box_uv(all_uv=t, east=east_uv, west=(west_uv if west_uv is not None else east_uv))


def check_uv_overlaps():
    items = list(UV.items())
    for i in range(len(items)):
        n1, (x1, y1, w1, h1) = items[i]
        assert 0 <= x1 and 0 <= y1 and x1 + w1 <= TEX_W and y1 + h1 <= TEX_H, f"UV OOB: {n1}"
        for j in range(i + 1, len(items)):
            n2, (x2, y2, w2, h2) = items[j]
            ox = min(x1 + w1, x2 + w2) - max(x1, x2)
            oy = min(y1 + h1, y2 + h2) - max(y1, y2)
            assert not (ox > 0 and oy > 0), f"UV overlap: {n1} {UV[n1]} vs {n2} {UV[n2]}"


def bfs_clean_alpha(px, rect, root_max_x=2, min_alpha=32):
    x0, y0, w, h = rect
    visited = set()
    q = deque()
    for ly in range(h):
        for lx in range(min(root_max_x + 1, w)):
            if px[x0 + lx, y0 + ly][3] >= min_alpha:
                visited.add((lx, ly))
                q.append((lx, ly))
    while q:
        lx, ly = q.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = lx + dx, ly + dy
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in visited:
                if px[x0 + nx, y0 + ny][3] >= min_alpha:
                    visited.add((nx, ny))
                    q.append((nx, ny))
    removed = 0
    for ly in range(h):
        for lx in range(w):
            if (lx, ly) not in visited and px[x0 + lx, y0 + ly][3] > 0:
                px[x0 + lx, y0 + ly] = (0, 0, 0, 0)
                removed += 1
    return removed


def build_textures():
    """Hand-crafted 64x64 pixel-art atlas using explicit character grids (matching queen_bee_updated craft)."""
    img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    px = img.load()
    epx = emi.load()

    def put_grid(name, rows, pal, emit_chars=None):
        x0, y0, w, h = UV[name]
        assert len(rows) == h, f"Height mismatch for {name}: {len(rows)} vs {h}"
        for ly, row in enumerate(rows):
            assert len(row) == w, f"Width mismatch for {name} row {ly}: {len(row)} vs {w}"
            for lx, ch in enumerate(row):
                c = pal[ch]
                px[x0 + lx, y0 + ly] = c
                if emit_chars and ch in emit_chars and c[3] > 0:
                    epx[x0 + lx, y0 + ly] = emit_chars[ch]

    # ── Warm Rosy-Peach Skin Palette (restored per user feedback — less pale!) ──
    SKIN_HI      = hex_rgba("#F7D8C8")
    SKIN_BASE    = hex_rgba("#EFC5B2")
    SKIN_MID_SH  = hex_rgba("#E0AB98")
    SKIN_JAW_SH  = hex_rgba("#CE9281")
    SKIN_SH      = hex_rgba("#BD7E6E")
    SKIN_DEEP_AO = hex_rgba("#9E6254")
    BLUSH        = hex_rgba("#EA9B8E")
    MOUTH        = hex_rgba("#C27C6D")

    HAIR_GLINT   = hex_rgba("#F7AE4F")  # horizontal crown sheen band (legacy)
    HAIR_BRIGHT  = hex_rgba("#E87E20")  # warm lit ginger lock (legacy)
    HAIR_HI      = hex_rgba("#F29233")  # sunlit ginger strand (legacy)
    HAIR_BASE    = hex_rgba("#D35400")  # core ginger orange (legacy)
    HAIR_SH      = hex_rgba("#A63A00")  # warm strand shadow (legacy)
    HAIR_ROOT    = hex_rgba("#6E2200")  # deep parting / tip AO (legacy)

    # Smooth painterly copper-ginger ramp harmonized with rosy-peach skin
    HAIR_SM_GLINT  = hex_rgba("#E59348")  # warm sunlit top/outer locks
    HAIR_SM_BRIGHT = hex_rgba("#D57835")  # soft bright ginger
    HAIR_SM_BASE   = hex_rgba("#BE5D2C")  # core warm ginger
    HAIR_SM_SH     = hex_rgba("#9C4426")  # warm russet-brown shading between locks
    HAIR_SM_ROOT   = hex_rgba("#7B3122")  # deep warm shadow in vertical grooves / lower tips
    HAIR_SM_PEACH  = hex_rgba("#EEA45E")  # delicate sunlit crown wisp beside parting

    WREATH_DARK  = hex_rgba("#244517")
    WREATH_MID   = hex_rgba("#386E22")
    WREATH_HI    = hex_rgba("#589A31")

    CORSET_LT    = hex_rgba("#5A8F34")
    CORSET_HI    = hex_rgba("#467A2E")
    CORSET_BASE  = hex_rgba("#2E5A1C")
    CORSET_SH    = hex_rgba("#1E3F12")
    CORSET_DP    = hex_rgba("#14290B")

    SKIRT_CHK1   = hex_rgba("#2E5A1C")
    SKIRT_CHK2   = hex_rgba("#437A29")
    SKIRT_GOLD   = hex_rgba("#D4AC0D")
    SKIRT_GOLD_HI = hex_rgba("#F9DE59")
    APRON_BASE   = hex_rgba("#234916")
    APRON_SH     = hex_rgba("#18330F")
    APRON_HI     = hex_rgba("#356920")

    WOOD_BASE    = hex_rgba("#472C24")
    WOOD_SH      = hex_rgba("#2C1914")
    WOOD_HI      = hex_rgba("#644132")

    GOLD_DK      = hex_rgba("#9A7408")
    GOLD_MID     = hex_rgba("#D4AC0D")
    GOLD_BR      = hex_rgba("#F1C40F")
    GOLD_HI      = hex_rgba("#FFF294")
    AMBER        = hex_rgba("#E67E22")
    AMBER_DK     = hex_rgba("#B35307")

    IRON_HI      = hex_rgba("#5E6578")
    IRON_MID     = hex_rgba("#2F323B")
    IRON_DK      = hex_rgba("#181920")

    WING_M1      = hex_rgba("#FFE575", 224)
    WING_M2      = hex_rgba("#F0BE38", 214)
    WING_V       = hex_rgba("#A65C0B", 248)
    WING_E       = hex_rgba("#6E3B07", 252)
    EMBER_HI     = hex_rgba("#FF6F1A", 245)
    EMBER_DK     = hex_rgba("#7D2A05", 242)
    CHAR_MID     = hex_rgba("#2B1E17", 236)
    CHAR_DK      = hex_rgba("#141414", 226)
    CHAR_HOLE    = (0, 0, 0, 0)

    # 1. HEAD_FRONT (12x11) — unified smooth copper-ginger hair bangs; eyes/brows/blush/mouth/skin UNTOUCHED!
    head_front = [
        "hshgHLsgMhhg",  # 00 crown ginger hair + tucked green leaf tips
        "mMdhhLrHhdmM",  # 01 outer 3-col wreath + soft center parting
        "mdhLhLLhLhdm",  # 02 outer 2-col wreath + sunlit smooth curtain bangs
        "sHLhHddHhLHs",  # 03 lush parted bangs gently framing upper forehead
        "hHcjSFFFSchH",  # 04 diagonal temple shadow -> bright forehead
        "HcbbSFFSbbch",  # 05 dark espresso 2x1 brows framed by warm temple shadow
        "hlwAdFFdAwlh",  # 06 upper eye: lash + shaded sclera + burnt amber iris
        "hjWGdSSdGWjh",  # 07 lower eye: pure white sclera + glowing honey-gold iris
        "hBpSSSSSSpBh",  # 08 warm apricot blush + clean face skin
        "sdSSSmmSSSds",  # 09 delicate 2x1 rosy-terracotta mouth
        "hjdSSSSSSdjh",  # 10 clean 1-row sculpted chin
    ]
    pal_face = {
        "L": HAIR_SM_GLINT, "H": HAIR_SM_BRIGHT, "h": HAIR_SM_BASE, "s": HAIR_SM_SH, "r": HAIR_SM_ROOT,
        "F": SKIN_HI, "S": SKIN_BASE, "d": SKIN_MID_SH, "j": SKIN_JAW_SH, "c": SKIN_SH,
        "b": hex_rgba("#3F2415"), "l": hex_rgba("#47291A"),
        "w": hex_rgba("#EAD8C3"), "W": hex_rgba("#FCFBF5"),
        "A": hex_rgba("#C86D01"), "G": hex_rgba("#F4B220"),
        "B": BLUSH, "p": lerp_c(SKIN_BASE, BLUSH, 0.55), "m": MOUTH,
        "g": WREATH_HI, "M": WREATH_MID,
    }
    fx, fy, _, _ = UV["FACE"]
    for y, row in enumerate(head_front):
        for x, ch in enumerate(row):
            if y <= 2 and ch == "m":
                c = WREATH_MID
            elif y <= 2 and ch == "d":
                c = WREATH_DARK
            else:
                c = pal_face[ch]
            px[fx + x, fy + y] = c
            if y in (6, 7) and ch in ("A", "G"):
                epx[fx + x, fy + y] = hex_rgba("#FFE156", 225) if ch == "G" else hex_rgba("#D97A00", 160)

    # 2. HEAD_SIDE (12x11), HEAD_BACK (12x11), HEAD_TOP (12x12), NECK_AO (12x12)
    # Smooth painterly 5-tone vertical ginger locks (no noisy checkerboard, matches user ref)
    hair_pal = {
        ".": (0, 0, 0, 0),
        "p": HAIR_SM_PEACH, "g": HAIR_SM_GLINT, "H": HAIR_SM_BRIGHT, "b": HAIR_SM_BASE, "s": HAIR_SM_SH, "r": HAIR_SM_ROOT,
        "S": SKIN_BASE, "d": SKIN_SH,
    }
    put_grid("HEAD_SIDE", [
        "gggggggggggg",  # 00 smooth sunlit crown
        "gggHHgggHHgg",  # 01 gentle upper volume
        "ggHHggbsHHgg",  # 02 smooth wreath transition
        "gHHggbsHHgHg",  # 03 vertical locks begin
        "SSdgHbsHggHg",  # 04 warm temple skin (x<=2) + clean hair lock
        "SSdgHbrHgbHH",  # 05 mid smooth locks
        "SSdHHsrHgbHH",  # 06 warm russet groove
        "SSdHHsrbbbbb",  # 07 soft lower transition
        "SSdbbsrbbbbs",  # 08 deeper nape shading
        "SSdbbsrsbbss",  # 09 lower bob hem shadow
        "dddsssrssrss",  # 10 deep warm tips
    ], hair_pal)

    put_grid("HEAD_BACK", [
        "gggggggggggg",  # 00 smooth sunlit crown
        "ggggHHHHgggg",  # 01 gentle top brightness
        "ggbsHHHHsbgg",  # 02 soft vertical locks begin
        "ggbsgHHgsbgg",  # 03 clean outer/center lock rhythm
        "gHbsHHHHsbHg",  # 04 smooth upper-mid locks
        "HHbsHbbHsbHH",  # 05 mid copper-ginger flow
        "HHbrHbbHrbHH",  # 06 russet grooves
        "HHsrbbbbsrHH",  # 07 smooth lower gradient
        "bbsrbbbbsrbb",  # 08 warm deepening
        "bbsrsbbsrsbb",  # 09 nape shadow
        "sssrssssrsss",  # 10 deep warm base
    ], hair_pal)

    # Organic warm ginger crown with zigzagging russet parting & sunlit peach-gold wisps (matches user ref)
    put_grid("HEAD_TOP", [
        "ggggHggHgggg",  # 00 back crown edge
        "gggggHbbHggg",  # 01 parting begins
        "gggHpbbsbggg",  # 02 sunlit wisp left of part
        "gggHppsbbggg",  # 03 gentle zigzag
        "gggHHbsbbggg",  # 04 soft warm center
        "ggggHbsbpHgg",  # 05 sunlit wisp right of part
        "ggggHbbpHHgg",  # 06
        "gggpHbbsHggg",  # 07 soft organic turn
        "ggppbsbsHggg",  # 08 warm highlight wisps flanking part
        "gHHbsbsbHHgg",  # 09 deeper transition toward forehead
        "bbbssbsbsbbb",  # 10 soft shaded band meeting bangs/wreath
        "bHsbsgsbsbHb",  # 11 subtle highlight peek right at front edge
    ], hair_pal)

    nx, ny, _, _ = UV["NECK_AO"]
    for y in range(12):
        for x in range(12):
            if y <= 3:
                c = lerp_c(SKIN_DEEP_AO, SKIN_SH, y / 4.0 * 0.6)
            elif y <= 7:
                c = lerp_c(SKIN_SH, SKIN_MID_SH, (y - 3) / 4.0)
            else:
                c = lerp_c(SKIN_MID_SH, SKIN_BASE, (y - 7) / 4.0)
            if x in (0, 11):
                c = lerp_c(c, SKIN_DEEP_AO, 0.25)
            px[nx + x, ny + y] = c

    # 3. Wreath (thin side/back band + OPEN-FRONT band so forehead/bangs are completely open!)
    w_pal = {".": (0, 0, 0, 0), "d": WREATH_DARK, "m": WREATH_MID, "H": WREATH_HI, "M": lerp_c(WREATH_MID, WREATH_HI, 0.5)}
    put_grid("WREATH_BAND", [
        "dHmMdHmMdHmM",
        "mMdHmMdHmMdH",
    ], w_pal)
    put_grid("WREATH_FRONT", [
        "HMd......dMH",
        "md........dm",
    ], w_pal)

    # 4. BOB_BACK (12x11) — Smooth vertical ginger locks with stepped lower hem (NO checkerboard, NO 3D braid!)
    put_grid("BOB_BACK", [
        "ggbsggggsbgg",  # 00 soft shadow under visible green wreath
        "ggbsgHHgsbgg",  # 01 clean bright outer + central locks
        "ggbsHHHHsbgg",  # 02 upper volume
        "gHbsHHHHsbHg",  # 03 smooth gradient
        "HHbrHbbHrbHH",  # 04 warm russet vertical grooves
        "HHsrHbbHrsHH",  # 05 mid hair depth
        "HHsrbbbbsrHH",  # 06 smooth mid-lower copper
        "bbsrbbbbsrbb",  # 07 soft warm shading
        "bbsrsbbsrsbb",  # 08 lower lock depth
        "sssrssssrsss",  # 09 solid warm bob hem
        "..ssrrrrss..",  # 10 clean stepped central lower edge
    ], hair_pal)

    # 5. TORSO_FRONT (10x12) — Rich 5-tone forest-green corset (rows 0-7 on chest) + clean warm midriff (rows 8-11 on torso)
    t_pal = {
        "S": SKIN_BASE, "F": SKIN_HI, "n": SKIN_MID_SH, "a": SKIN_SH, "o": SKIN_DEEP_AO,
        "L": CORSET_LT, "G": CORSET_HI, "g": CORSET_BASE, "d": CORSET_SH, "D": CORSET_DP,
        "Y": GOLD_BR, "y": GOLD_MID, "k": GOLD_DK,
    }
    put_grid("TORSO_FRONT", [
        "nkySFFSykn",  # 00 straps flush at shoulder line + collarbones
        "nkySFFSykn",  # 01 green/gold shoulder straps + upper chest skin
        "kYgGYYGgYk",  # 02 royal gold neckline meeting center diamond top
        "dgGYkkYGgd",  # 03 sculpted emerald cups + symmetric hollow gold diamond clasp
        "dgLGYYGLgd",  # 04 sunlit forest-green corset folds + clasp base
        "dGGggggGGd",  # 05 contoured mid bodice
        "dGGggggGGd",  # 06 extended corset bodice taper
        "DgGgddgGgD",  # 07 lower corset shading
        "DgGgddgGgD",  # 08 corset seam above gold hem
        "kyYYYYYYyk",  # 09 crisp royal gold lower corset hem
        "nSFFFFFFSn",  # 10 slim warm sunlit bare midriff
        "aSSnnnnSSa",  # 11 gentle belt-top AO
    ], t_pal)

    # 6. TORSO_BACK (10x12) — Symmetric extended forest-green corset back + centered 2px gold lacing
    put_grid("TORSO_BACK", [
        "nkySSSSykn",  # 00 symmetric straps flush at shoulders
        "nkySFFSykn",  # 01 bare upper back between straps
        "kYgGYYGgYk",  # 02 gold upper back trim
        "dggdYYdggd",  # 03 centered 2px gold eyelet lacing (cols 4-5)
        "dgGdkkdGgd",  # 04 lacing shadow bridge
        "dgGdYYdGgd",  # 05 centered 2px gold eyelet lacing
        "dggdkkdggd",  # 06 extended lacing down corset back
        "dgGdYYdGgd",  # 07 centered 2px gold eyelet lacing
        "DggdkkdggD",  # 08 lower bodice taper + lace knot
        "kyYYYYYYyk",  # 09 symmetric gold lower hem
        "nSSFFFFSSn",  # 10 slim warm bare lower back
        "aSSnnnnSSa",  # 11 gentle belt-top AO
    ], t_pal)

    # 7. BELT (4x4) — richly shaded gold-trimmed forest waist sash
    put_grid("BELT", [
        "kYYk",
        "dLGd",
        "DggD",
        "kYYk",
    ], {"k": GOLD_DK, "Y": GOLD_BR, "d": CORSET_SH, "D": CORSET_DP, "L": CORSET_LT, "G": CORSET_HI, "g": CORSET_BASE})

    # 8. SKIRT — painterly vertical leaf-petal folds (4-tone woodland emerald + 3-tone royal gold trim, no checkerboard!)
    ff_pal = {
        ".": (0, 0, 0, 0),
        "D": hex_rgba("#17330E"),
        "d": hex_rgba("#264D18"),
        "b": hex_rgba("#396B24"),
        "l": hex_rgba("#4E8231"),
        "k": GOLD_DK,
        "g": SKIRT_GOLD,
        "G": SKIRT_GOLD_HI,
    }
    put_grid("SKIRT_FLAP", [
        "DDDDDDDD",
        "ddbbbddd",
        "dbblbbdd",
        "dbbllbbd",
        "dbbllbbd",
        "kbbllbbd",
        "gbbllbdk",
        ".gbbllkg",
        ".GgbbkGg",
        "..GgkkGg",
        "...GG..G",
        "........",
    ], ff_pal)

    put_grid("SKIRT_CHEVRON", [
        "DDDDDDDDDDDD",
        "ddbbbllbbbdd",
        "dbbbllllbbbd",
        "dbbllbbllbbd",
        "dbbllbbllbbd",
        "dbbbllllbbbd",
        "kgbbllllbbgk",
        "..kgbbbbgk..",
        "....gGGg....",
        "............",
    ], ff_pal)

    # Royal centerpiece tabard (SKIRT_APRON 8x15): gold clasp, dark trim border, emerald-gold center embroidery
    put_grid("SKIRT_APRON", [
        "kYYYYYYk",  # 00 royal gold waist bar
        "DgYGGYgD",  # 01 top gold clasp detail
        "DdbllbdD",  # 02 dark outer contour + emerald body
        "DblyylbD",  # 03 golden-emerald diamond motif top
        "DblYYlbD",  # 04 bright gold diamond center
        "DblyylbD",  # 05 motif taper
        "DdbllbdD",  # 06 clean sunlit leaf rib
        "DdbllbdD",  # 07
        "DdbllbdD",  # 08
        "DdbgybdD",  # 09 lower golden stitch accent
        "kdbGGbdk",  # 10 royal gold diagonal border starts
        ".kgGGgk.",  # 11
        ".kYGGYk.",  # 12
        "..kGGk..",  # 13
        "...GG...",  # 14 bright gold pointed tip
    ], {
        ".": (0, 0, 0, 0),
        "D": ff_pal["D"], "d": ff_pal["d"], "b": ff_pal["b"], "l": ff_pal["l"],
        "k": GOLD_DK, "y": GOLD_MID, "Y": GOLD_BR, "g": SKIRT_GOLD, "G": SKIRT_GOLD_HI,
    })

    # 9. ARM (5x15) — warm skin + upper green/gold armlet + wrist wrap matching concept
    ax0, ay0, _, _ = UV["ARM"]
    for y in range(15):
        for x in range(5):
            if y in (1, 2, 3):
                c = GOLD_MID if y in (1, 3) else CORSET_BASE
            elif y in (9, 10, 11):
                c = GOLD_MID if y in (9, 11) else CORSET_BASE
            elif y in (4, 12):
                c = SKIN_SH if x in (0, 4) else SKIN_JAW_SH
            else:
                c = SKIN_JAW_SH if x in (0, 4) else (SKIN_HI if (x == 2 and y >= 13) else SKIN_BASE)
            px[ax0 + x, ay0 + y] = c

    put_grid("ARM_WRAP", [
        "kyYYyk",
        "dLGLGd",
        "DgGgGD",
        "kyYYyk",
    ], {"k": GOLD_DK, "y": GOLD_MID, "Y": GOLD_BR, "d": CORSET_SH, "D": CORSET_DP, "L": CORSET_LT, "G": CORSET_HI, "g": CORSET_BASE})

    # 10. LEG (6x16) & BOOT_CUFF (6x4) — dark forest-green under-shorts + rosy bare legs + wraps + sandals!
    lx0, ly0, _, _ = UV["LEG"]
    for y in range(16):
        for x in range(6):
            if y <= 1:
                c = CORSET_DP
            elif y <= 4:
                c = CORSET_SH if x in (0, 5) else CORSET_BASE
            elif y == 5:
                c = CORSET_DP
            elif y == 6:
                c = SKIN_SH if x in (0, 5) else SKIN_JAW_SH
            elif y in (10, 11, 12):
                c = GOLD_MID if y == 10 else CORSET_BASE
            elif y >= 14:
                c = WOOD_BASE if (y == 14 and x in (1, 2, 3, 4)) else WOOD_SH
            else:
                c = SKIN_JAW_SH if x in (0, 5) else (SKIN_HI if x in (2, 3) else SKIN_BASE)
            px[lx0 + x, ly0 + y] = c

    put_grid("BOOT_CUFF", [
        "kyYYyk",
        "hWhWhh",
        "dwWWwd",
        "sdssds",
    ], {"k": GOLD_DK, "y": GOLD_MID, "Y": GOLD_BR, "h": WOOD_HI, "W": WOOD_BASE, "w": lerp_c(WOOD_BASE, WOOD_SH, 0.4), "d": WOOD_SH, "s": hex_rgba("#1F110D")})

    # 11. EAR (4x3 alpha-cutout pointed elf ear)
    put_grid("EAR", [
        "cSHH",
        "cdSH",
        "cc..",
    ], {".": (0, 0, 0, 0), "c": SKIN_SH, "d": SKIN_JAW_SH, "S": SKIN_BASE, "H": SKIN_HI})

    # 12. WOOD (6x8), LEAF (4x3), FLOWER (3x3 cross blossom), CHARM_HIVE (6x6), CHAIN (4x4), STAFF_HIVE (6x6), HOLE, DRIP, CHARCOAL
    wx, wy, _, _ = UV["WOOD"]
    for y in range(8):
        for x in range(6):
            px[wx + x, wy + y] = WOOD_HI if (y == 0 or x == 2) else (WOOD_SH if x in (0, 5) else WOOD_BASE)

    put_grid("LEAF", [
        ".HH.",
        "HmmH",
        "dmmd",
    ], {".": (0, 0, 0, 0), "H": WREATH_HI, "m": SKIRT_CHK2, "d": SKIRT_CHK1})

    put_grid("FLOWER", [
        ".R.",
        "RCR",
        ".R.",
    ], {".": (0, 0, 0, 0), "R": hex_rgba("#FFEB3B"), "C": hex_rgba("#FFFFFF")},
        emit_chars={"R": hex_rgba("#FFE54C", 230), "C": hex_rgba("#FFFFFF", 250)})

    ln_pal = {"H": GOLD_HI, "c": GOLD_BR, "o": AMBER}
    put_grid("CHARM_HIVE", [
        "oooooo",
        "HcoHco",
        "HHHHHH",
        "ocHocH",
        "HHHHHH",
        "oooooo",
    ], ln_pal, emit_chars={"H": GOLD_BR, "c": GOLD_HI, "o": scale_rgb(AMBER, 0.85, 190)})

    put_grid("CHAIN", [
        "dHdd",
        "HmdH",
        "dmdH",
        "ddHd",
    ], {"d": IRON_DK, "m": IRON_MID, "H": IRON_HI})

    put_grid("STAFF_HIVE", [
        "aaaaaa",
        "yYYYYy",
        "oCCCCo",
        "yYYYYy",
        "oCCCCo",
        "aaaaaa",
    ], {"a": AMBER_DK, "o": AMBER, "y": GOLD_MID, "Y": GOLD_BR, "C": GOLD_HI},
        emit_chars={"y": scale_rgb(GOLD_MID, 0.9, 175), "Y": GOLD_BR, "C": GOLD_HI, "o": scale_rgb(AMBER, 0.8, 150)})

    put_grid("STAFF_HOLE", [
        "dddd",
        "dddd",
        "dddd",
        "dddd",
    ], {"d": hex_rgba("#120904")})

    put_grid("STAFF_DRIP", [
        "oooo",
        "yyyy",
        "YYYY",
        "YCCY",
        "CCCC",
        ".CC.",
    ], {".": (0, 0, 0, 0), "o": AMBER, "y": GOLD_MID, "Y": GOLD_BR, "C": GOLD_HI},
        emit_chars={"o": AMBER, "y": GOLD_MID, "Y": GOLD_BR, "C": GOLD_HI})

    put_grid("CHARCOAL", [
        "eccc",
        "cdcd",
        "dcdc",
        "ccdd",
    ], {"e": EMBER_HI, "c": CHAR_MID, "d": CHAR_DK},
        emit_chars={"e": EMBER_HI})

    # 13. Translucent Pale-Gold Wings + Ragged Burned-Away Scorched Wings (matches v1 reference!)
    WING_M1_SOFT  = hex_rgba("#F5DF92", 224)
    WING_M2_SOFT  = hex_rgba("#DFBF65", 218)
    WING_V_SOFT   = hex_rgba("#8A602A", 248)
    WING_E_SOFT   = hex_rgba("#5C3C16", 252)
    WING_SINGE    = hex_rgba("#C69F58", 236)
    WING_TOAST    = hex_rgba("#8C5C2B", 244)
    WING_SCORCH   = hex_rgba("#4D2810", 248)
    WING_CHAR     = hex_rgba("#180E08", 250)
    WING_EMBER    = hex_rgba("#F07418", 255)

    wing_up_intact = [
        "..EEEEEEEEEEEEEEE....",
        ".EmmVmmmVmmmVmmmmE...",
        "EmmmVmmmVmmmVmmmmmE..",
        "EmmVmmmmVmmmVmmmmmVE.",
        "EVVVVVVVVVVVVVVVVVmE.",
        "EmmVmmmVmmmVmmmmVmEE.",
        ".EmmVmmVmmmVmmmVmE...",
        "..EVVVVVVVVVVVVmE....",
        "...EmmVmmmVmmmEE.....",
        "....EEEEEEEEEE.......",
    ]
    wing_up_scorched = [
        "..EEEEEEEEEEsbcd.....",
        ".EmmVmmmVmsbcdced....",
        "EmmmVmmmVsbccd.......",
        "EmmVmmmmvsbcd........",
        "EVVVVVVVvsbced.......",
        "EmmVmmmvsbccd........",
        ".EmmVmvsbced.........",
        "..EVVVsbcd...........",
        "...Emvsbcd...........",
        "....EEsbcd...........",
    ]
    wing_lo_intact = [
        "..EEEEEEEEEEE...",
        ".EmmVmmmVmmmmE..",
        "EmmmVmmmVmmmmmE.",
        "EVVVVVVVVVVVVmE.",
        ".EmmVmmmVmmmVmE.",
        "..EmVmmmVmmVmE..",
        "...EmmVmmmVEE...",
        "....EEEEEEE.....",
    ]
    wing_lo_scorched = [
        "..EEEEEEsbcd....",
        ".EmmVmvsbced....",
        "EmmmVmvsbccd....",
        "EVVVVvsbcd......",
        ".Emmvsbced......",
        "..Emvsbccd......",
        "...Esbcd........",
        "....Ecd.........",
    ]
    wing_pal = {
        ".": CHAR_HOLE,
        "E": WING_E_SOFT, "V": WING_V_SOFT, "m": WING_M1_SOFT, "v": WING_M2_SOFT,
        "s": WING_SINGE, "b": WING_TOAST, "c": WING_SCORCH, "d": WING_CHAR, "e": WING_EMBER,
    }
    wing_emit = {
        "V": scale_rgb(GOLD_BR, 0.75, 130),
        "m": scale_rgb(hex_rgba("#F5DF92"), 0.85, 95),
        "e": WING_EMBER,
        "b": scale_rgb(WING_EMBER, 0.55, 85),
    }

    for name, grid in (
        ("WING_UP_INTACT",   wing_up_intact),
        ("WING_UP_SCORCHED", wing_up_scorched),
        ("WING_LO_INTACT",   wing_lo_intact),
        ("WING_LO_SCORCHED", wing_lo_scorched),
    ):
        put_grid(name, grid, wing_pal, emit_chars=wing_emit)
        removed = bfs_clean_alpha(px, UV[name], root_max_x=2, min_alpha=32)
        wx0, wy0, ww, wh = UV[name]
        for ly in range(wh):
            for lx in range(ww):
                if px[wx0 + lx, wy0 + ly][3] == 0:
                    epx[wx0 + lx, wy0 + ly] = (0, 0, 0, 0)
        print(f"Wing {name}: BFS pruned {removed} floating specks")

    return img, emi


def sc(v):
    return round(v * S, 3)


def mk_cube(origin, size, uv, inflate=0.0, rotation=None, pivot=None):
    c = {
        "origin": [sc(v) for v in origin],
        "size":   [sc(v) for v in size],
        "uv":     uv,
    }
    if inflate != 0.0:
        c["inflate"] = sc(inflate)
    if rotation is not None:
        c["rotation"] = [round(v, 3) for v in rotation]
    if pivot is not None:
        c["pivot"] = [sc(v) for v in pivot]
    return c


def build_geo():
    """Exact 31-bone rig, classic Minecraft seated head + flush torso/chest (x1.26, ~2.37 blocks to crown)."""
    bones = []

    def add_bone(name, parent, pivot, cubes=None, rotation=None):
        b = {"name": name, "pivot": [sc(v) for v in pivot]}
        if parent is not None:
            b["parent"] = parent
        if rotation is not None:
            b["rotation"] = [round(v, 3) for v in rotation]
        if cubes:
            b["cubes"] = cubes
        bones.append(b)

    add_bone("root", None, [0, 0, 0])

    # ── LOWER BODY / PELVIS (base waist Y=12.0 -> scaled 15.36, solid dark-green shorts underneath!) ──
    add_bone("body_lower", "root", [0, 12.0, 0], cubes=[
        mk_cube([-3.8, 11.4, -2.0], [7.6, 1.8, 4.0], box_uv(all_uv=fuv("BELT")), inflate=0.10),
        mk_cube([-3.7, 10.6, -1.9], [7.4, 1.4, 3.8], box_uv(all_uv=fuv("LEG", fx0=0.2, fx1=0.8, fy0=0.0, fy1=0.25))),
    ])

    # Layered skirt panels with prominent royal centerpiece tabard IN FRONT of parted side flaps
    add_bone("skirt_front", "body_lower", [0, 12.4, -1.95], rotation=[-4, 0, 0], cubes=[
        mk_cube([-1.70, 2.8, -2.30], [3.40, 9.8, 0.16], plane_z(fuv("SKIRT_APRON"))),
        mk_cube([0.55, 5.4, -2.10], [3.35, 7.6, 0.22], plane_z(fuv("SKIRT_FLAP")),
                rotation=[-1, -2, -7], pivot=[2.15, 12.4, -2.02]),
        mk_cube([-3.90, 5.4, -2.10], [3.35, 7.6, 0.22], plane_z(fuv("SKIRT_FLAP", flip_u=True)),
                rotation=[-1, 2, 7], pivot=[-2.15, 12.4, -2.02]),
    ])
    add_bone("skirt_back", "body_lower", [0, 12.4, 1.98], rotation=[5, 0, 0], cubes=[
        mk_cube([-3.68, 5.4, 1.90], [7.36, 7.6, 0.22], plane_z(fuv("SKIRT_CHEVRON"))),
        mk_cube([-2.20, 3.6, 1.66], [4.40, 8.6, 0.16], plane_z(fuv("SKIRT_APRON"))),
    ])
    add_bone("skirt_left", "body_lower", [3.72, 12.4, 0.0], rotation=[0, 0, -6], cubes=[
        mk_cube([3.58, 5.4, -2.12], [0.22, 7.7, 4.24], plane_x(fuv("SKIRT_CHEVRON"))),
    ])
    add_bone("skirt_right", "body_lower", [-3.72, 12.4, 0.0], rotation=[0, 0, 6], cubes=[
        mk_cube([-3.80, 5.4, -2.12], [0.22, 7.7, 4.24], plane_x(fuv("SKIRT_CHEVRON"))),
    ])

    # Harmonious legs with fitted dark-green shorts on upper thighs
    for side, sgn in (("left", 1), ("right", -1)):
        lx = 1.85 * sgn
        add_bone(f"leg_{side}", "body_lower", [lx, 12.0, 0.0], cubes=[
            mk_cube([lx - 1.80, 6.0, -1.80], [3.6, 6.2, 3.6],
                    box_uv(all_uv=fuv("LEG", fy0=0.0, fy1=0.45))),
        ])
        add_bone(f"shin_{side}", f"leg_{side}", [lx, 6.0, 0.0], cubes=[
            mk_cube([lx - 1.80, 0.0, -1.80], [3.6, 6.2, 3.6],
                    box_uv(all_uv=fuv("LEG", fy0=0.42, fy1=1.0),
                           down=rect_uv(12, 47, 6, 1))),
            mk_cube([lx - 1.80, 0.0, -1.90], [3.6, 2.0, 3.8],
                    box_uv(all_uv=fuv("BOOT_CUFF")), inflate=0.08),
        ])

    # ── TORSO (bare midriff) & CHEST (green corset) — exact flush 7.6 x 4.0 matching head width! ──
    add_bone("torso", "root", [0, 12.5, 0], cubes=[
        mk_cube([-3.8, 12.0, -2.0], [7.6, 4.0, 4.0],
                box_uv(all_uv=fuv("TORSO_BACK", fy0=8.0/12.0, fy1=1.0),
                       north=fuv("TORSO_FRONT", fy0=8.0/12.0, fy1=1.0),
                       south=fuv("TORSO_BACK", fy0=8.0/12.0, fy1=1.0))),
    ])
    add_bone("chest", "torso", [0, 16.0, 0], cubes=[
        mk_cube([-3.8, 16.0, -2.0], [7.6, 6.0, 4.0],
                box_uv(all_uv=fuv("TORSO_BACK", fy0=0.0, fy1=8.0/12.0),
                       north=fuv("TORSO_FRONT", fy0=0.0, fy1=8.0/12.0),
                       south=fuv("TORSO_BACK", fy0=0.0, fy1=8.0/12.0),
                       up=fuv("TORSO_FRONT", fy0=0.0, fy1=1.0/12.0))),
    ])

    # ── HEAD (Minecraft-true 7.8x7.6x7.6 flush over 7.6x4.0 torso, seated at Y=22.10!) ──
    add_bone("head", "chest", [0, 22.10, 0], cubes=[
        # Concealed slim neck joint tucked under jaw & inside chest
        mk_cube([-1.6, 21.4, -1.5], [3.2, 1.1, 3.0], box_uv(all_uv=fuv("NECK_AO"))),
        # Main head cube (7.8 x 7.6 x 7.6 -> scaled top = 38.02 units = 2.38 blocks!)
        mk_cube([-3.9, 22.10, -3.8], [7.8, 7.6, 7.6],
                box_uv(all_uv=fuv("HEAD_SIDE"),
                       north=fuv("FACE"),
                       south=fuv("HEAD_BACK"),
                       west=fuv("HEAD_SIDE", flip_u=True),
                       up=fuv("HEAD_TOP"),
                       down=fuv("NECK_AO", fy0=0.0, fy1=0.33))),
        # Thin open-front green leaf wreath (inflate 0.26 so it wraps visibly over hair_back!)
        mk_cube([-3.9, 27.60, -3.8], [7.8, 1.40, 7.6],
                box_uv(all_uv=fuv("WREATH_BAND"),
                       north=fuv("WREATH_FRONT"),
                       up=fuv("TRANS"), down=fuv("TRANS")),
                inflate=0.26),
        # Tiny flat crown/temple leaf sprigs
        mk_cube([-1.85, 29.55, -3.78], [0.70, 0.55, 0.20], plane_z(fuv("LEAF")),
                rotation=[0, 0, 4], pivot=[-1.5, 29.6, -3.65]),
        mk_cube([3.75, 28.90, -1.1], [1.15, 0.72, 0.20], plane_z(fuv("LEAF")),
                rotation=[0, 0, -14], pivot=[3.85, 29.25, -1.0]),
        mk_cube([-4.90, 28.90, -1.1], [1.15, 0.72, 0.20], plane_z(fuv("LEAF")),
                rotation=[0, 0, 14], pivot=[-3.85, 29.25, -1.0]),
    ])

    # Neat jaw-length ginger bob haircut sitting cleanly below the green wreath (zero 3D braid!)
    add_bone("hair_back", "head", [0, 25.9, 3.4], cubes=[
        mk_cube([-3.9, 21.05, 0.4], [7.8, 7.0, 3.4],
                box_uv(all_uv=fuv("BOB_BACK", fx0=0.0, fx1=0.66),
                       north=fuv("TRANS"),
                       south=fuv("BOB_BACK"),
                       west=fuv("BOB_BACK", fx0=0.0, fx1=0.66, flip_u=True),
                       up=fuv("HEAD_TOP", fy0=0.33, fy1=1.0),
                       down=fuv("TRANS")),
                inflate=0.18),
    ])

    # Pointed alpha-cutout elf ears
    for side, sgn in (("left", 1), ("right", -1)):
        ox = 3.8 * sgn if sgn > 0 else -3.8 - 2.1
        add_bone(f"ear_{side}", "head", [3.85 * sgn, 24.9, -0.7],
                 rotation=[0, -15 * sgn, -10 * sgn], cubes=[
            mk_cube([ox, 24.10, -0.9], [2.1, 1.55, 0.35],
                    plane_z(fuv("EAR", flip_u=(sgn < 0)), fuv("EAR", flip_u=(sgn > 0)))),
        ])

    # ── ANTLERS (seated solidly on 7.8x7.6x7.6 head top Y=29.70, shifted -0.40!) ──
    antler_cubes = []
    for sgn in (1, -1):
        antler_cubes.extend([
            mk_cube([2.1 * sgn - 0.7, 29.2, -0.9], [1.4, 4.5, 1.4], box_uv(all_uv=fuv("WOOD")),
                    rotation=[-4, 0, 38 * sgn], pivot=[2.1 * sgn, 29.5, -0.2]),
            mk_cube([4.4 * sgn - 0.65, 32.3, -0.85], [1.3, 4.2, 1.3], box_uv(all_uv=fuv("WOOD")),
                    rotation=[-2, 0, 58 * sgn], pivot=[4.4 * sgn, 32.5, -0.2]),
            mk_cube([7.8 * sgn - 0.6, 34.3, -0.8], [1.2, 5.4, 1.2], box_uv(all_uv=fuv("WOOD")),
                    rotation=[3, 0, 12 * sgn], pivot=[7.8 * sgn, 34.5, -0.2]),
            mk_cube([4.4 * sgn - 0.55, 32.4, -0.8], [1.15, 4.8, 1.15], box_uv(all_uv=fuv("WOOD")),
                    rotation=[-5, 0, -14 * sgn], pivot=[4.4 * sgn, 32.6, -0.2]),
            mk_cube([2.9 * sgn - 0.45, 31.3, -0.75], [0.9, 2.4, 0.9], box_uv(all_uv=fuv("WOOD")),
                    rotation=[-5, 0, -28 * sgn], pivot=[2.9 * sgn, 31.5, -0.2]),
            # Flat 2 x 1 x 0.2 green leaves
            mk_cube([8.5 * sgn - (0.0 if sgn > 0 else 2.0), 35.5, -0.3], [2.0, 1.0, 0.2], plane_z(fuv("LEAF")),
                    rotation=[0, 0, -22 * sgn], pivot=[8.5 * sgn, 35.9, -0.2]),
            mk_cube([8.8 * sgn - (0.0 if sgn > 0 else 2.0), 37.7, -0.3], [2.0, 1.0, 0.2], plane_z(fuv("LEAF")),
                    rotation=[0, 0, -18 * sgn], pivot=[8.8 * sgn, 38.1, -0.2]),
            mk_cube([2.0 * sgn - (2.0 if sgn > 0 else 0.0), 32.9, -0.3], [2.0, 1.0, 0.2], plane_z(fuv("LEAF")),
                    rotation=[0, 0, 26 * sgn], pivot=[2.0 * sgn, 33.3, -0.2]),
        ])
    # Flat 3x3 cross-spark glowing yellow blossoms
    for fx, fy, fz in ((-3.4, 37.5, -0.35), (-1.9, 34.7, -0.4), (3.4, 37.5, -0.35)):
        antler_cubes.append(mk_cube([fx - 1.05, fy - 1.05, fz], [2.1, 2.1, 0.2], plane_z(fuv("FLOWER"))))

    add_bone("antlers", "head", [0, 29.4, -0.2], cubes=antler_cubes)

    # 2 independent hanging golden honeycomb charms (one on each outer branch)
    add_bone("antler_charm_left", "antlers", [6.3, 33.7, -0.2], cubes=[
        mk_cube([6.1, 32.2, -0.4], [0.4, 1.5, 0.4], box_uv(all_uv=fuv("CHAIN"))),
        mk_cube([5.55, 30.2, -0.95], [1.5, 2.0, 1.5], box_uv(all_uv=fuv("CHARM_HIVE"))),
    ])
    add_bone("antler_charm_right", "antlers", [-6.3, 33.7, -0.2], cubes=[
        mk_cube([-6.5, 32.2, -0.4], [0.4, 1.5, 0.4], box_uv(all_uv=fuv("CHAIN"))),
        mk_cube([-7.05, 30.2, -0.95], [1.5, 2.0, 1.5], box_uv(all_uv=fuv("CHARM_HIVE"))),
    ])

    # ── WINGS (anchored flush to chest back Z=2.00 via mount sockets, NO floating charcoal cubes!) ──
    add_bone("wings_root", "chest", [0, 18.2, 2.00], cubes=[
        mk_cube([0.8, 16.2, 1.65], [1.4, 3.0, 0.95], box_uv(all_uv=fuv("WOOD"))),
        mk_cube([-2.2, 16.2, 1.65], [1.4, 3.0, 0.95], box_uv(all_uv=fuv("WOOD"))),
    ])

    # Left (+X) = INTACT translucent pale-gold wings (viewer's RIGHT on Front View)
    add_bone("wing_left_upper", "wings_root", [1.7, 18.2, 2.35], rotation=[0, -40, -22], cubes=[
        mk_cube([1.3, 14.0, 2.25], [20.5, 8.0, 0.2],
                plane_z(fuv("WING_UP_INTACT"), fuv("WING_UP_INTACT", flip_u=True))),
    ])
    add_bone("wing_left_lower", "wings_root", [1.7, 16.8, 2.35], rotation=[0, -28, 24], cubes=[
        mk_cube([1.3, 13.4, 2.25], [15.8, 6.8, 0.2],
                plane_z(fuv("WING_LO_INTACT"), fuv("WING_LO_INTACT", flip_u=True))),
    ])

    # Right (-X) = HALF-SCORCHED ragged burned-away wings (viewer's LEFT on Front View, slightly drooping!)
    add_bone("wing_right_upper", "wings_root", [-1.7, 18.2, 2.35], rotation=[0, 40, 20], cubes=[
        mk_cube([-21.8, 14.0, 2.25], [20.5, 8.0, 0.2],
                plane_z(fuv("WING_UP_SCORCHED", flip_u=True), fuv("WING_UP_SCORCHED"))),
    ])
    add_bone("wing_right_lower", "wings_root", [-1.7, 16.8, 2.35], rotation=[0, 28, -26], cubes=[
        mk_cube([-17.1, 13.4, 2.25], [15.8, 6.8, 0.2],
                plane_z(fuv("WING_LO_SCORCHED", flip_u=True), fuv("WING_LO_SCORCHED"))),
    ])

    # ── ARMS (flush against 7.6x4.0 chest sides at ±3.8, natural upright staff grip!) ──
    add_bone("arm_left", "chest", [5.3, 21.8, 0.0], rotation=[-10, 0, -10], cubes=[
        mk_cube([3.8, 16.8, -1.5], [3.0, 5.2, 3.0],
                box_uv(all_uv=fuv("ARM", fy0=0.0, fy1=0.45))),
        mk_cube([3.8, 19.6, -1.5], [3.0, 1.8, 3.0], box_uv(all_uv=fuv("ARM_WRAP")), inflate=0.12),
    ])
    add_bone("forearm_left", "arm_left", [5.3, 16.8, 0.0], rotation=[-24, 0, 0], cubes=[
        mk_cube([3.8, 12.0, -1.5], [3.0, 5.0, 3.0],
                box_uv(all_uv=fuv("ARM", fy0=0.45, fy1=1.0), down=rect_uv(0, 55, 5, 4))),
        mk_cube([3.8, 13.6, -1.5], [3.0, 2.0, 3.0], box_uv(all_uv=fuv("ARM_WRAP")), inflate=0.14),
    ])

    # ── PORTED PLAYER WEAPON: THE HIVE-CROOK (exact build_hive_crook_models.py geometry, K=0.78, Z mirrored!) ──
    K = 0.78
    sx, sy, sz = 5.3, 12.8, -0.6
    hx_hc = 12.90

    def hc_pt(x, y, z):
        return [sx + (x - 6.80) * K, sy + (y - 5.0) * K, sz - (z - 8.0) * K]

    def hc_box(x1, y1, z1, x2, y2, z2, uv):
        p1 = hc_pt(x1, y1, z2)
        p2 = hc_pt(x2, y2, z1)
        ox, oy, oz = min(p1[0], p2[0]), min(p1[1], p2[1]), min(p1[2], p2[2])
        sx_b, sy_b, sz_b = abs(p2[0] - p1[0]), abs(p2[1] - p1[1]), abs(p2[2] - p1[2])
        return mk_cube([ox, oy, oz], [sx_b, sy_b, sz_b], uv)

    wood_uv = box_uv(all_uv=fuv("WOOD"))
    leaf_uv = box_uv(all_uv=fuv("LEAF"))
    chain_uv = box_uv(all_uv=fuv("CHAIN"))
    hive_uv = box_uv(all_uv=fuv("STAFF_HIVE"))
    hole_uv = box_uv(all_uv=fuv("STAFF_HOLE"))
    drip_uv = box_uv(all_uv=fuv("STAFF_DRIP"))
    drop_uv = box_uv(all_uv=fuv("CHARM_HIVE"))

    staff_cubes = [
        # 5-segment gnarled shaft
        hc_box(5.65, -11.0, 7.36, 6.95, -6.2, 8.64, wood_uv),
        hc_box(5.95, -6.3, 7.38, 7.25, -1.0, 8.62, wood_uv),
        hc_box(6.15, -1.0, 7.38, 7.45, 11.6, 8.62, wood_uv),
        hc_box(5.90, 11.4, 7.38, 7.20, 16.0, 8.62, wood_uv),
        hc_box(5.65, 15.8, 7.36, 6.95, 20.2, 8.64, wood_uv),
        # 8-segment angular spiral shepherd's crook
        hc_box(5.35, 20.0, 7.36, 6.72, 24.4, 8.64, wood_uv),
        hc_box(5.90, 24.1, 7.36, 8.20, 26.2, 8.64, wood_uv),
        hc_box(7.85, 26.0, 7.36, 13.45, 27.4, 8.64, wood_uv),
        hc_box(12.95, 24.8, 7.36, 15.10, 26.9, 8.64, wood_uv),
        hc_box(14.15, 22.0, 7.38, 15.60, 25.1, 8.62, wood_uv),
        hc_box(12.00, 21.1, 7.40, 14.90, 22.5, 8.60, wood_uv),
        hc_box(11.15, 22.0, 7.42, 12.60, 23.6, 8.58, wood_uv),
        hc_box(11.65, 23.2, 7.45, 13.10, 24.45, 8.55, wood_uv),
        # Stepped pixel-art green sprouts matching player weapon
        hc_box(4.85, 18.85, 7.68, 5.70, 19.65, 8.32, leaf_uv),
        hc_box(4.65, 23.40, 7.68, 5.45, 24.30, 8.32, leaf_uv),
        hc_box(3.95, 24.15, 7.66, 4.82, 25.05, 8.34, leaf_uv),
        hc_box(3.25, 24.90, 7.68, 4.10, 25.75, 8.32, leaf_uv),
        hc_box(7.20, 26.15, 7.68, 7.95, 27.15, 8.32, leaf_uv),
        hc_box(6.65, 27.05, 7.68, 7.45, 27.95, 8.32, leaf_uv),
    ]
    add_bone("staff_hive_crook", "forearm_left", [sx, 12.6, sz], rotation=[32, 0, 10], cubes=staff_cubes)

    chain_cubes = [
        # Tight iron clamp around crook_curl_bot
        hc_box(hx_hc - 0.36, 20.95, 8.58, hx_hc + 0.36, 22.66, 8.84, chain_uv),
        hc_box(hx_hc - 0.36, 20.95, 7.16, hx_hc + 0.36, 22.66, 7.42, chain_uv),
        hc_box(hx_hc - 0.36, 22.44, 7.16, hx_hc + 0.36, 22.72, 8.84, chain_uv),
        hc_box(hx_hc - 0.36, 20.88, 7.16, hx_hc + 0.36, 21.14, 8.84, chain_uv),
        # Open hollow rectangular iron link
        hc_box(hx_hc - 0.22, 18.85, 7.38, hx_hc + 0.22, 20.96, 7.66, chain_uv),
        hc_box(hx_hc - 0.22, 18.85, 8.34, hx_hc + 0.22, 20.96, 8.62, chain_uv),
        hc_box(hx_hc - 0.22, 18.70, 7.38, hx_hc + 0.22, 19.00, 8.62, chain_uv),
        # Bail loop anchored into beehive lantern roof
        hc_box(hx_hc - 0.56, 17.55, 7.78, hx_hc - 0.28, 19.12, 8.22, chain_uv),
        hc_box(hx_hc + 0.28, 17.55, 7.78, hx_hc + 0.56, 19.12, 8.22, chain_uv),
        hc_box(hx_hc - 0.56, 18.86, 7.78, hx_hc + 0.56, 19.16, 8.22, chain_uv),
        hc_box(hx_hc - 0.68, 17.42, 7.32, hx_hc + 0.68, 17.78, 8.68, chain_uv),
    ]
    add_bone("staff_chain", "staff_hive_crook", hc_pt(hx_hc, 21.1, 8.0), cubes=chain_cubes)

    lantern_cubes = [
        # Cubic glowing skep lantern with recessed front doorway (-Z after Z-mirror!)
        hc_box(hx_hc - 1.32, 16.70, 6.68, hx_hc + 1.32, 17.48, 9.32, hive_uv),
        hc_box(hx_hc - 2.30, 12.65, 5.70, hx_hc + 2.30, 16.72, 9.68, hive_uv),
        hc_box(hx_hc - 0.62, 13.75, 9.65, hx_hc + 0.62, 15.65, 9.86, hole_uv),
        hc_box(hx_hc - 2.30, 12.65, 9.66, hx_hc - 0.60, 16.72, 10.30, hive_uv),
        hc_box(hx_hc + 0.60, 12.65, 9.66, hx_hc + 2.30, 16.72, 10.30, hive_uv),
        hc_box(hx_hc - 0.62, 15.60, 9.66, hx_hc + 0.62, 16.72, 10.30, hive_uv),
        hc_box(hx_hc - 0.62, 12.65, 9.66, hx_hc + 0.62, 13.78, 10.30, hive_uv),
        hc_box(hx_hc - 1.70, 11.75, 6.30, hx_hc + 1.70, 12.68, 9.70, hive_uv),
        # Volumetric honey drips + centered falling droplet
        hc_box(hx_hc - 1.25, 10.45, 8.20, hx_hc - 0.58, 11.82, 8.88, drip_uv),
        hc_box(hx_hc - 1.18, 9.85, 8.27, hx_hc - 0.65, 10.50, 8.81, drip_uv),
        hc_box(hx_hc + 0.58, 10.15, 8.15, hx_hc + 1.25, 11.82, 8.83, drip_uv),
        hc_box(hx_hc + 0.65, 9.45, 8.22, hx_hc + 1.18, 10.20, 8.76, drip_uv),
        hc_box(hx_hc - 0.34, 10.95, 7.65, hx_hc + 0.34, 11.82, 8.35, drip_uv),
        hc_box(hx_hc - 0.36, 8.10, 7.64, hx_hc + 0.36, 8.82, 8.36, drop_uv),
    ]
    add_bone("hive_lantern", "staff_chain", hc_pt(hx_hc, 17.55, 8.0), cubes=lantern_cubes)

    add_bone("arm_right", "chest", [-5.3, 21.8, 0.0], rotation=[0, 0, 10], cubes=[
        mk_cube([-6.8, 16.8, -1.5], [3.0, 5.2, 3.0],
                box_uv(all_uv=fuv("ARM", fy0=0.0, fy1=0.45))),
        mk_cube([-6.8, 19.6, -1.5], [3.0, 1.8, 3.0], box_uv(all_uv=fuv("ARM_WRAP")), inflate=0.12),
    ])
    add_bone("forearm_right", "arm_right", [-5.3, 16.8, 0.0], rotation=[-6, 0, 2], cubes=[
        mk_cube([-6.8, 12.0, -1.5], [3.0, 5.0, 3.0],
                box_uv(all_uv=fuv("ARM", fy0=0.45, fy1=1.0), down=rect_uv(0, 55, 5, 4))),
        mk_cube([-6.8, 13.6, -1.5], [3.0, 2.0, 3.0], box_uv(all_uv=fuv("ARM_WRAP")), inflate=0.14),
    ])

    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.bee_queen",
                "texture_width": TEX_W,
                "texture_height": TEX_H,
                "visible_bounds_width": 4.8,
                "visible_bounds_height": 4.2,
                "visible_bounds_offset": [0, 1.8, 0],
            },
            "bones": bones,
        }],
    }


def self_check(geo: dict, tex: Image.Image, emi: Image.Image):
    check_uv_overlaps()
    assert tex.size == (TEX_W, TEX_H) and tex.mode == "RGBA"
    assert emi.size == (TEX_W, TEX_H) and emi.mode == "RGBA"

    tpx, epx = tex.load(), emi.load()
    emi_count = 0
    for y in range(TEX_H):
        for x in range(TEX_W):
            if epx[x, y][3] > 0:
                assert tpx[x, y][3] > 0, f"Emissive pixel at transparent texel ({x},{y})"
                emi_count += 1
    assert emi_count >= 250, f"Emissive mask unexpectedly sparse: {emi_count}"

    bones = geo["minecraft:geometry"][0]["bones"]
    names = [b["name"] for b in bones]
    assert set(names) == set(REQUIRED_BONES), (
        f"Bone mismatch! missing={set(REQUIRED_BONES) - set(names)}, extra={set(names) - set(REQUIRED_BONES)}"
    )
    assert len(names) == len(set(names)), "Duplicate bone name!"
    name_set = set(names)
    cube_count = 0
    for b in bones:
        if "parent" in b:
            assert b["parent"] in name_set, f"Missing parent {b['parent']} for {b['name']}"
        for c in b.get("cubes", []):
            cube_count += 1
            for fn, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                assert 0.0 <= min(u, u + su) <= max(u, u + su) <= TEX_W, f"U OOB: {b['name']}.{fn} {fd}"
                assert 0.0 <= min(v, v + sv) <= max(v, v + sv) <= TEX_H, f"V OOB: {b['name']}.{fn} {fd}"

    raw_geo = SCRATCH_GEO.read_bytes()
    assert not raw_geo.startswith(b"\xef\xbb\xbf"), "UTF-8 BOM detected!"
    json.loads(raw_geo.decode("utf-8"))

    print(f"Bones: {len(bones)}, Cubes: {cube_count}, Emissive px: {emi_count}")
    print("ALL SELF-CHECKS PASSED.")


def main():
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)
    SCRATCH_GEO.parent.mkdir(parents=True, exist_ok=True)

    tex, emi = build_textures()
    tex.save(TEX_PATH, "PNG")
    emi.save(EMI_PATH, "PNG")

    geo = build_geo()
    SCRATCH_GEO.write_text(json.dumps(geo, indent=2), encoding="utf-8")

    self_check(geo, tex, emi)
    print(f"WROTE: {SCRATCH_GEO}")
    print(f"WROTE: {TEX_PATH}")
    print(f"WROTE: {EMI_PATH}")


if __name__ == "__main__":
    main()
