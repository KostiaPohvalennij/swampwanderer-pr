#!/usr/bin/env python3
"""
High-detail GeckoLib armor generator for the 5-tier Battle Mage "Lynx" (School of the Cat) line:
  - lynx_t1            (Mid T1 — Standard: SLEEVELESS navy doublet w/ rolled white cuffs & strapped leather bracers + hood)
  - lynx_t2            (Mid T2 — Enhanced: dark quilted sleeves, high collar, leather-trimmed hood, studded doublet)
  - lynx_t3            (Mid T3 — Superior: densely studded brigandine, fine chainmail sleeves w/ crimson ties, knee guards, greaves)
  - mastercrafted_lynx (Late T1 — Azure Duelist: white-silver vest over obsidian, open-front white hood w/ azure lining, 2 chest straps, symmetric bracers, white sabatons)
  - grandmaster_lynx   (Late T2 — Azure Blade Paragon: open-front white hood, compact upper back mantle w/ azure lining & crest, asymmetric crimson right arm / white left gauntlet, diamond kneecaps)

Uses the EXACT same high-res UV budget inside TextureSheet64 (64x64 -> 128x128 NEAREST) as build_tank_berserk_armor.py
(16x16 hood, 16x24 chest front, 8x24 arms/legs, 8x12 boots, shared symmetric backs & caps).
"""

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import (
    C_TRANSPARENT,
    ROOT,
    TextureSheet64,
    make_geo_cube,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo,
)
from build_pyro_cryo_endgame_armor import apply_rimlight
from build_tank_berserk_armor import alloc_symmetric_box
from build_armor_icons import apply_dark_outline, pset, ramp_shade

SCRATCH_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\scratch")
PREVIEW_PATH = SCRATCH_DIR / "battlemage_lynx_armor_preview.png"

# Dedicated 5-stop Witcher 3 School of the Cat palettes (hi2 -> hi1 -> mid -> sh1 -> sh2)
RAMP_CAT_NAVY = (
    (78, 106, 152, 255),
    (52, 74, 114, 255),
    (33, 50, 82, 255),
    (21, 32, 56, 255),
    (12, 19, 34, 255),
)
RAMP_CAT_NAVY_DEEP = (
    (66, 90, 134, 255),
    (42, 58, 92, 255),
    (25, 36, 62, 255),
    (16, 23, 41, 255),
    (9, 13, 25, 255),
)
RAMP_CAT_LEATHER = (
    (176, 114, 66, 255),
    (138, 82, 44, 255),
    (102, 56, 28, 255),
    (68, 36, 18, 255),
    (40, 21, 10, 255),
)
RAMP_CAT_DARK_LEATHER = (
    (118, 84, 58, 255),
    (86, 60, 40, 255),
    (58, 40, 26, 255),
    (38, 26, 17, 255),
    (22, 15, 10, 255),
)
RAMP_CAT_POUCH = (
    (184, 58, 54, 255),
    (144, 38, 36, 255),
    (104, 24, 26, 255),
    (68, 15, 17, 255),
    (40, 9, 11, 255),
)
RAMP_CAT_LINEN = (
    (234, 228, 214, 255),
    (200, 192, 176, 255),
    (162, 154, 138, 255),
    (120, 114, 100, 255),
    (78, 72, 62, 255),
)
RAMP_CAT_QUILT = (
    (78, 82, 94, 255),
    (56, 60, 70, 255),
    (39, 42, 50, 255),
    (26, 28, 35, 255),
    (15, 17, 22, 255),
)
RAMP_CAT_FUR = (
    (232, 216, 190, 255),
    (196, 176, 148, 255),
    (156, 136, 110, 255),
    (114, 96, 74, 255),
    (74, 60, 44, 255),
)
RAMP_CAT_OCHRE = (
    (238, 184, 92, 255),
    (204, 146, 58, 255),
    (162, 106, 34, 255),
    (116, 74, 22, 255),
    (72, 44, 12, 255),
)
RAMP_CAT_STEEL = (
    (226, 234, 244, 255),
    (174, 184, 198, 255),
    (118, 128, 142, 255),
    (72, 80, 92, 255),
    (38, 42, 50, 255),
)
RAMP_CAT_CHAIN = (
    (180, 188, 200, 255),
    (134, 142, 156, 255),
    (92, 98, 112, 255),
    (56, 60, 72, 255),
    (30, 32, 40, 255),
)

# Subtle cool-gold / pale-arcane emissive accents (kept for Mid helpers; Late T1/T2 use Azure ramps below)
C_LYNX_GLOW_CORE = (250, 242, 210, 255)
C_LYNX_GLOW_HI = (176, 218, 248, 255)
C_LYNX_RIM_1 = (66, 98, 134, 255)
C_LYNX_RIM_2 = (36, 54, 82, 255)

# Dedicated 5-stop Royal Arcane Spellsword palettes (Late T1 mastercrafted_lynx & Late T2 grandmaster_lynx)
# Distinct from Cryomancer: midnight-obsidian slate + warm platinum-silver + burnished gold + royal amethyst-violet
RAMP_AZURE_WHITE = (
    (236, 234, 228, 255),  # #ECEAE4 warm platinum-silver specular
    (207, 203, 194, 255),  # #CFCBC2 light platinum
    (158, 154, 146, 255),  # #9E9A92 mid platinum-steel
    (107, 104, 99, 255),   # #6B6863 shadow
    (58, 56, 54, 255),     # #3A3836 deep bevel AO
)
RAMP_AZURE_OBSIDIAN = (
    (68, 72, 98, 255),     # #444862 slate highlight (readable at night)
    (45, 48, 66, 255),     # #2D3042 midnight-obsidian slate
    (30, 32, 46, 255),     # #1E202E base undersuit/hood
    (20, 21, 32, 255),     # #141520 shadow
    (10, 11, 18, 255),     # #0A0B12 deep AO
)
RAMP_AZURE_CYAN = (
    (212, 166, 255, 255),  # #D4A6FF royal amethyst highlight
    (155, 92, 230, 255),   # #9B5CE6 bright violet
    (107, 52, 184, 255),   # #6B34B8 mid royal amethyst
    (69, 30, 128, 255),    # #451E80 deep violet shadow
    (39, 15, 77, 255),     # #270F4D dark amethyst AO
)
RAMP_ARCANE_GOLD = (
    (245, 215, 138, 255),  # #F5D78A bright burnished gold
    (217, 172, 74, 255),   # #D9AC4A warm gold
    (168, 125, 40, 255),   # #A87D28 mid antique gold
    (115, 81, 22, 255),    # #735116 shadow
    (66, 45, 10, 255),     # #422D0A deep AO
)
RAMP_AZURE_CRIMSON = (
    (156, 38, 56, 255),    # #9C2638 crimson sheen
    (115, 24, 38, 255),    # #731826 bright crimson
    (78, 16, 28, 255),     # #4E101C deep crimson sleeve
    (48, 10, 18, 255),     # #300A12 crimson shadow
    (26, 6, 11, 255),      # #1A060B dark obsidian-red AO
)
RAMP_AZURE_LEATHER = (
    (122, 84, 56, 255),    # #7A5438 warm strap highlight
    (94, 62, 40, 255),     # #5E3E28 light brown leather
    (69, 44, 28, 255),     # #452C1C mid leather
    (46, 28, 18, 255),     # #2E1C12 shadow
    (28, 16, 10, 255),     # #1C100A deep seam AO
)
C_AZURE_GLOW_CORE = (232, 212, 255, 255)  # #E8D4FF
C_AZURE_GLOW_HI = (197, 138, 255, 255)    # #C58AFF
C_AZURE_RIM_1 = (92, 52, 148, 255)
C_AZURE_RIM_2 = (48, 26, 82, 255)

# Dedicated 5-stop Achilles / Crimson Vanguard palettes (Mid T1-T3: lynx_t1, lynx_t2, lynx_t3 — no _e glow)
RAMP_VG_SILVER = (
    (238, 242, 247, 255),  # #EEF2F7 polished silver specular
    (206, 214, 226, 255),  # #CED6E2 bright steel
    (155, 166, 184, 255),  # #9BA6B8 mid silver
    (99, 110, 128, 255),   # #636E80 cool shadow
    (49, 56, 69, 255),     # #313845 dark bevel AO
)
RAMP_VG_GUNMETAL = (
    (118, 128, 146, 255),  # #768092 crisp steel-gunmetal highlight
    (88, 96, 112, 255),    # #586070 light gunmetal
    (60, 66, 80, 255),     # #3C4250 cuirass mid (readable at night)
    (38, 42, 52, 255),     # #262A34 shadow
    (20, 23, 30, 255),     # #14171E deep crease AO
)
RAMP_VG_OBSIDIAN = (
    (53, 56, 66, 255),     # #353842 subtle cloth highlight
    (36, 38, 46, 255),     # #24262E light matte black
    (23, 25, 32, 255),     # #171920 trousers/undersuit
    (15, 16, 22, 255),     # #0F1016 shadow
    (8, 9, 13, 255),       # #08090D deep AO
)
RAMP_VG_SCARLET = (
    (245, 117, 74, 255),   # #F5754A vermilion highlight
    (220, 77, 43, 255),    # #DC4D2B bright scarf
    (181, 50, 25, 255),    # #B53219 mid vermilion
    (125, 30, 14, 255),    # #7D1E0E fold shadow
    (74, 16, 8, 255),      # #4A1008 deep AO
)


def paint_brigandine_panel(sheet: TextureSheet64, rect, base_ramp, stud_density=1, quilted=False):
    """High-res pixel-art navy leather/brigandine with crisp folds, panel stitching & metallic studs."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            # Soft cylindrical curvature + subtle vertical fabric seam folds
            cx = abs(rx - (w - 1) / 2.0) / max(1.0, w / 2.0)
            fold = ((rx + ry) % 6 == 0) if quilted else ((rx % 5 == 0) and (ry % 2 == 0))
            if ry == 0 or ry == h - 1 or rx == 0 or rx == w - 1:
                idx = 4
            elif cx > 0.78:
                idx = 3
            elif ry <= 2 or (cx < 0.35 and ry < h // 2):
                idx = 1
            else:
                idx = 2
            if fold and idx < 4:
                idx = min(4, idx + 1)
            if quilted and (rx + ry) % 6 == 3 and idx > 0:
                idx = max(0, idx - 1)
            sheet.set_px(rect, rx, ry, base_ramp[idx])

    if stud_density > 0:
        sx = 4 if stud_density == 1 else 3
        sy = 4 if stud_density == 1 else 3
        for ry in range(2, h - 2, sy):
            off = (sx // 2) if ((ry // sy) % 2 == 1) else 0
            for rx in range(2 + off, w - 2, sx):
                sheet.set_px(rect, rx, ry, RAMP_CAT_STEEL[0 if ry < h // 2 else 1])
                if rx + 1 < w:
                    sheet.set_px(rect, rx + 1, ry, base_ramp[4])
                if ry + 1 < h:
                    sheet.set_px(rect, rx, ry + 1, base_ramp[4])


def paint_fine_chainmail(sheet: TextureSheet64, rect):
    """Crisp high-res interlocking steel rings with soft top/bottom AO."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            pat = (rx + ry * 2) % 4
            if ry == 0 or ry == h - 1:
                c = RAMP_CAT_CHAIN[4] if pat in (1, 3) else RAMP_CAT_CHAIN[3]
            elif pat == 0:
                c = RAMP_CAT_CHAIN[0 if ry < h // 2 else 1]
            elif pat == 2:
                c = RAMP_CAT_CHAIN[2]
            else:
                c = RAMP_CAT_CHAIN[4]
            sheet.set_px(rect, rx, ry, c)


def paint_leather_band(sheet: TextureSheet64, rect, leather, buckles=True):
    """Stitched leather strap band with specular edge and steel buckle/rivets."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if ry == 0:
                c = leather[0]
            elif ry == h - 1:
                c = leather[4]
            elif ry == 1 and rx % 3 == 1:
                c = leather[1]
            else:
                c = leather[2]
            sheet.set_px(rect, rx, ry, c)
    if buckles and w >= 6 and h >= 2:
        for bx in (w // 4, (3 * w) // 4):
            sheet.set_px(rect, bx, 0, RAMP_CAT_STEEL[0])
            if h > 1:
                sheet.set_px(rect, bx, 1, RAMP_CAT_STEEL[2])


def paint_diag_bandolier(sheet: TextureSheet64, rect, leather, thickness=3, buckle_at=0.55):
    """Crisp diagonal leather sword-belt across high-res chest/back."""
    _, _, w, h = rect
    for ry in range(h):
        cx = int(round((ry / max(1, h - 1)) * (w - thickness)))
        for dt in range(thickness):
            rx = cx + dt
            if 0 <= rx < w:
                if dt == 0:
                    c = leather[0 if ry % 3 != 0 else 1]
                elif dt == thickness - 1:
                    c = leather[4]
                else:
                    c = leather[2 if ry % 2 == 0 else 1]
                sheet.set_px(rect, rx, ry, c)
    if buckle_at >= 0.0:
        by = int(h * buckle_at)
        bx = int(round((by / max(1, h - 1)) * (w - thickness)))
        for dy in range(2):
            for dx in range(min(3, w - bx)):
                if 0 <= bx + dx < w and 0 <= by + dy < h:
                    c = RAMP_CAT_STEEL[0 if (dx == 0 or dy == 0) else 3]
                    if dx == 1 and dy == 1:
                        c = leather[4]
                    sheet.set_px(rect, bx + dx, by + dy, c)


def paint_hood_16x16(sheet: TextureSheet64, hn, hs, hside, hup, base_ramp, trim_ramp,
                     studs=False, fur_trim=False, ochre_lining=False, glow_runes=False):
    """High-res 16x16 multi-fold Witcher hood with overhanging brow, cowl flanges, trim & inner lining."""
    for r in (hs, hside, hup):
        paint_brigandine_panel(sheet, r, base_ramp, stud_density=(1 if studs else 0))

    # Crisp diagonal hood fold creases along side & top
    for i in range(2, 14):
        sheet.set_px(hside, i, min(14, 2 + i // 2), base_ramp[1])
        sheet.set_px(hside, i, min(15, 3 + i // 2), base_ramp[4])
    for rx in (4, 11):
        for ry in range(1, 15):
            sheet.set_px(hup, rx, ry, base_ramp[1])
            sheet.set_px(hup, rx + (1 if rx < 8 else -1), ry, base_ramp[4])

    edge = RAMP_CAT_FUR if fur_trim else trim_ramp
    # Thick overhanging rim along front edges of top/side faces
    sheet.paint_beveled_trim(hup, edge, horizontal=True, pos=0)
    sheet.hline(hup, 1, edge[1])
    sheet.hline(hup, 2, base_ramp[4])
    sheet.paint_beveled_trim(hside, edge, horizontal=False, pos=0)
    sheet.vline(hside, 1, edge[2], 0, 16)
    sheet.paint_beveled_trim(hs, base_ramp, horizontal=True, pos=15)
    # Center stitched hood seam down the back
    for ry in range(1, 15):
        sheet.set_px(hs, 7, ry, edge[2] if ry % 3 == 0 else base_ramp[4])
        sheet.set_px(hs, 8, ry, base_ramp[1] if ry % 3 == 0 else base_ramp[3])

    # Wide-open transparent face window (ry=2..15 open, slim cowl frame)
    sheet.fill_face(hn, C_TRANSPARENT)
    # Slim 2-row top brow rim (ry=0..1)
    for ry in range(2):
        for rx in range(16):
            if ry == 0:
                c = edge[0 if 4 <= rx <= 11 else 1]
            else:
                c = edge[2] if rx in (0, 1, 14, 15) else base_ramp[1]
            sheet.set_px(hn, rx, ry, c)
    # Upper corner cowl bevel (ry=2..3: 2px wide)
    for ry in (2, 3):
        sheet.set_px(hn, 0, ry, base_ramp[2])
        sheet.set_px(hn, 1, ry, edge[2] if ry == 2 else base_ramp[4])
        sheet.set_px(hn, 14, ry, edge[2] if ry == 2 else base_ramp[4])
        sheet.set_px(hn, 15, ry, base_ramp[2])
    # Slim 1px cheek frame along sides (ry=4..15)
    for ry in range(4, 16):
        c = edge[2] if ry < 10 else base_ramp[2]
        sheet.set_px(hn, 0, ry, c)
        sheet.set_px(hn, 15, ry, c)

    # Grandmaster golden-ochre inner hood lining tucked compactly at lower corners
    if ochre_lining:
        for ry in range(13, 16):
            sheet.set_px(hn, 1, ry, RAMP_CAT_OCHRE[1 if ry < 15 else 3])
            sheet.set_px(hn, 14, ry, RAMP_CAT_OCHRE[1 if ry < 15 else 3])
        sheet.set_px(hn, 2, 15, RAMP_CAT_OCHRE[2])
        sheet.set_px(hn, 13, 15, RAMP_CAT_OCHRE[2])

    if glow_runes:
        # Subtle glowing crest runes on brow center and side temples
        for rx, c in ((7, C_LYNX_GLOW_HI), (8, C_LYNX_GLOW_CORE)):
            sheet.set_px(hn, rx, 0, c, emissive=True)
            sheet.set_px(hn, rx, 1, C_LYNX_GLOW_HI, emissive=True)
        apply_rimlight(sheet, hn, ((7, 0), (8, 0), (7, 1), (8, 1)), C_LYNX_RIM_1, C_LYNX_RIM_2, (edge[0],))
        for ry in (4, 5, 6):
            sheet.set_px(hside, 4, ry, C_LYNX_GLOW_HI if ry != 5 else C_LYNX_GLOW_CORE, emissive=True)


def paint_lynx_body_16x24(sheet: TextureSheet64, fn, fs, fside, navy, leather, tier: int):
    """High-res 16x24 chest front: studs, horizontal buckles, diagonal bandolier, collar, double belt."""
    glow = tier >= 4
    paint_brigandine_panel(sheet, fn, navy, stud_density=(0 if tier == 1 else (1 if tier == 2 else 2)))
    paint_brigandine_panel(sheet, fside, navy, stud_density=(1 if tier >= 3 else 0))
    paint_brigandine_panel(sheet, fs, navy, stud_density=(1 if tier >= 3 else 0))

    # Central doublet split seam + 3 horizontal leather buckle straps
    for ry in range(3, 18):
        sheet.set_px(fn, 7, ry, navy[4])
        sheet.set_px(fn, 8, ry, navy[1])
    for sy in (5, 9, 13):
        for rx in range(4, 12):
            sheet.set_px(fn, rx, sy, leather[1 if sy == 5 else 2])
            sheet.set_px(fn, rx, sy + 1, leather[4])
        sheet.set_px(fn, 7, sy, RAMP_CAT_STEEL[0])
        sheet.set_px(fn, 8, sy, RAMP_CAT_STEEL[2])

    # Collar styling per tier (upper 3 rows)
    if tier == 1:
        for ry in range(2):
            for rx in range(5, 11):
                sheet.set_px(fn, rx, ry, RAMP_CAT_LINEN[0 if ry == 0 else 2])
    elif tier == 2:
        for ry in range(3):
            for rx in range(3, 13):
                sheet.set_px(fn, rx, ry, RAMP_CAT_QUILT[0 if ry == 0 else (2 if ry == 1 else 4)])
    elif tier == 3:
        for ry in range(3):
            for rx in range(3, 13):
                sheet.set_px(fn, rx, ry, RAMP_CAT_STEEL[1] if ry == 0 else RAMP_CAT_QUILT[2 if ry == 1 else 4])
    elif tier == 4:
        for ry in range(3):
            for rx in range(2, 14):
                tuft = (rx + ry) % 2 == 0
                sheet.set_px(fn, rx, ry, RAMP_CAT_FUR[0 if tuft and ry == 0 else (1 if tuft else 3)])
    else:  # Grandmaster golden-ochre V-collar
        for ry in range(4):
            pad = ry
            for rx in range(2 + pad // 2, 14 - pad // 2):
                sheet.set_px(fn, rx, ry, RAMP_CAT_OCHRE[0 if ry == 0 else (1 if ry == 1 else 3)])

    # Iconic diagonal leather sword-belt (both front 16x24 and clean subtle back 8x12)
    paint_diag_bandolier(sheet, fn, leather, thickness=3, buckle_at=0.46)
    paint_diag_bandolier(sheet, fs, leather, thickness=2, buckle_at=-1.0)

    # Double studded waist belt at bottom of torso (rows 17..22)
    for rx in range(16):
        sheet.set_px(fn, rx, 17, leather[0])
        sheet.set_px(fn, rx, 18, leather[2])
        sheet.set_px(fn, rx, 19, leather[4])
        if tier >= 4:
            sheet.set_px(fn, rx, 20, RAMP_CAT_DARK_LEATHER[1 if rx % 2 else 2])
            sheet.set_px(fn, rx, 21, RAMP_CAT_DARK_LEATHER[4])
            if rx % 3 == 1:
                sheet.set_px(fn, rx, 20, RAMP_CAT_STEEL[1])
    for rx in range(7, 10):
        sheet.set_px(fn, rx, 17, RAMP_CAT_STEEL[0])
        sheet.set_px(fn, rx, 18, RAMP_CAT_STEEL[2])
    sheet.hline(fside, 17, leather[1])
    sheet.hline(fside, 18, leather[3])
    sheet.hline(fs, 8, leather[1])
    sheet.hline(fs, 9, leather[3])

    # Crisp white Witcher tie-lace emblem on left hip of Mastercrafted/Grandmaster
    if tier >= 4:
        sheet.set_px(fn, 13, 21, RAMP_CAT_LINEN[0])
        sheet.set_px(fn, 12, 22, RAMP_CAT_LINEN[1])
        sheet.set_px(fn, 14, 22, RAMP_CAT_LINEN[1])
    if glow:
        sheet.set_px(fn, 7, 6, C_LYNX_GLOW_CORE, emissive=True)
        sheet.set_px(fn, 8, 6, C_LYNX_GLOW_HI, emissive=True)
        apply_rimlight(sheet, fn, ((7, 6), (8, 6)), C_LYNX_RIM_1, C_LYNX_RIM_2, (RAMP_CAT_STEEL[0],))


def paint_azure_hood_16x16(sheet: TextureSheet64, hn, hs, hside, hup, is_paragon: bool):
    """Smooth, clean 16x16 midnight-obsidian open-front hood w/ gold brow rim & royal purple lining."""
    # Smooth curved cloth shading (zero noisy speckle)
    for r in (hs, hside, hup):
        _, _, w, h = r
        for ry in range(h):
            for rx in range(w):
                cx = abs(rx - (w - 1) / 2.0) / max(1.0, w / 2.0)
                cy = ry / max(1.0, h - 1)
                if ry in (0, h - 1) or rx in (0, w - 1):
                    idx = 4
                elif cx < 0.32 and cy < 0.48:
                    idx = 1
                elif cx > 0.80 or cy > 0.84:
                    idx = 3
                else:
                    idx = 2
                sheet.set_px(r, rx, ry, RAMP_AZURE_OBSIDIAN[idx])

    # Single clean gold brow band & subtle purple lining edge on top/sides
    sheet.paint_beveled_trim(hup, RAMP_ARCANE_GOLD, horizontal=True, pos=0)
    sheet.hline(hup, 1, RAMP_AZURE_CYAN[2])
    sheet.paint_beveled_trim(hside, RAMP_ARCANE_GOLD, horizontal=False, pos=0)
    sheet.vline(hside, 1, RAMP_AZURE_CYAN[2], 0, 16)
    sheet.hline(hside, 15, RAMP_AZURE_OBSIDIAN[4], 0, 16)

    # Clean rear hood center seam & single subtle gold-purple emblem on T2
    sheet.paint_beveled_trim(hs, RAMP_ARCANE_GOLD, horizontal=True, pos=15)
    for ry in range(1, 15):
        sheet.set_px(hs, 7, ry, RAMP_AZURE_OBSIDIAN[4])
        sheet.set_px(hs, 8, ry, RAMP_AZURE_OBSIDIAN[1])
    if is_paragon:
        for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
            sheet.set_px(hs, 7 + dx, 10 + dy, RAMP_ARCANE_GOLD[1])
        sheet.set_px(hs, 7, 10, C_AZURE_GLOW_CORE, emissive=True)
        sheet.set_px(hs, 8, 10, C_AZURE_GLOW_HI, emissive=True)

    # Wide-open transparent face window (ry=2..15 open: 2px top rim, 2px upper corners, 1px side rim)
    sheet.fill_face(hn, C_TRANSPARENT)
    for ry in range(2):
        for rx in range(16):
            c = RAMP_ARCANE_GOLD[0 if 4 <= rx <= 11 else 1] if ry == 0 else RAMP_AZURE_OBSIDIAN[1]
            sheet.set_px(hn, rx, ry, c)
    for ry in (2, 3):
        sheet.set_px(hn, 0, ry, RAMP_AZURE_OBSIDIAN[1])
        sheet.set_px(hn, 1, ry, RAMP_AZURE_CYAN[1] if ry == 3 else RAMP_ARCANE_GOLD[2])
        sheet.set_px(hn, 14, ry, RAMP_AZURE_CYAN[1] if ry == 3 else RAMP_ARCANE_GOLD[2])
        sheet.set_px(hn, 15, ry, RAMP_AZURE_OBSIDIAN[1])
    for ry in range(4, 16):
        c = RAMP_AZURE_CYAN[1 if ry >= 11 else 2] if ry >= 9 else RAMP_AZURE_OBSIDIAN[1 if ry < 7 else 2]
        sheet.set_px(hn, 0, ry, c)
        sheet.set_px(hn, 15, ry, c)
    for ry in range(12, 16):
        sheet.set_px(hn, 1, ry, RAMP_AZURE_CYAN[1 if ry < 15 else 3])
        sheet.set_px(hn, 14, ry, RAMP_AZURE_CYAN[1 if ry < 15 else 3])
    sheet.set_px(hn, 2, 15, RAMP_AZURE_CYAN[2])
    sheet.set_px(hn, 13, 15, RAMP_AZURE_CYAN[2])

    # Single clean center brow gem + 1 clean side temple rune (no scattered rivets)
    sheet.set_px(hn, 7, 0, C_AZURE_GLOW_CORE, emissive=True)
    sheet.set_px(hn, 8, 0, C_AZURE_GLOW_HI if not is_paragon else C_AZURE_GLOW_CORE, emissive=True)
    sheet.set_px(hside, 5, 5, C_AZURE_GLOW_CORE if is_paragon else C_AZURE_GLOW_HI, emissive=True)
    if is_paragon:
        sheet.set_px(hside, 5, 6, C_AZURE_GLOW_HI, emissive=True)


def paint_azure_body_16x24(sheet: TextureSheet64, fn, fs, fside, is_paragon: bool):
    """Clean, smooth 16x24 FRONT & BACK midnight-obsidian cuirass w/ bold white lapels, gold buckles & purple rune line."""
    # Smooth matte obsidian base (NO quilted checkerboard noise!)
    for r in (fn, fs, fside):
        _, _, w, h = r
        for ry in range(h):
            for rx in range(w):
                cx = abs(rx - (w - 1) / 2.0) / max(1.0, w / 2.0)
                if rx in (0, w - 1) or ry == h - 1:
                    idx = 4
                elif cx < 0.35 and ry < 10:
                    idx = 1
                elif cx > 0.78:
                    idx = 3
                else:
                    idx = 2
                sheet.set_px(r, rx, ry, RAMP_AZURE_OBSIDIAN[idx])

    # === FRONT ONLY: Smooth bold white-platinum lapel bands (rx 3..4, 11..12) + clean purple central line ===
    for ry in range(1, 17):
        sheet.set_px(fn, 3, ry, RAMP_AZURE_WHITE[0 if ry <= 6 else (1 if ry <= 12 else 2)])
        sheet.set_px(fn, 4, ry, RAMP_AZURE_WHITE[1 if ry <= 8 else 2])
        sheet.set_px(fn, 11, ry, RAMP_AZURE_WHITE[1 if ry <= 8 else 2])
        sheet.set_px(fn, 12, ry, RAMP_AZURE_WHITE[0 if ry <= 6 else (1 if ry <= 12 else 2)])
        sheet.set_px(fn, 5, ry, RAMP_AZURE_OBSIDIAN[4])
        sheet.set_px(fn, 10, ry, RAMP_AZURE_OBSIDIAN[4])
        if is_paragon and 2 <= ry <= 15:
            sheet.set_px(fn, 5, ry, RAMP_AZURE_CYAN[2])
            sheet.set_px(fn, 10, ry, RAMP_AZURE_CYAN[2])
    for rx in range(4, 12):
        sheet.set_px(fn, rx, 0, RAMP_AZURE_OBSIDIAN[3])
        sheet.set_px(fn, rx, 1, RAMP_AZURE_WHITE[1] if rx in (4, 11) else RAMP_AZURE_OBSIDIAN[4])

    # Clean single vertical royal purple arcane line down center chest (fn)
    for ry in ((3, 4, 7, 8, 9, 13, 14) if is_paragon else (4, 8, 13)):
        sheet.set_px(fn, 7, ry, C_AZURE_GLOW_CORE if ry in (8, 13) else C_AZURE_GLOW_HI, emissive=True)
        sheet.set_px(fn, 8, ry, RAMP_AZURE_CYAN[1], emissive=is_paragon)

    # 2 clean brown-leather chest straps with simple gold buckles (FRONT ONLY)
    for sy in (5, 11):
        for rx in range(1, 15):
            sheet.set_px(fn, rx, sy, RAMP_AZURE_LEATHER[1])
            sheet.set_px(fn, rx, sy + 1, RAMP_AZURE_LEATHER[3])
        for bx in (4, 10):
            sheet.set_px(fn, bx, sy, RAMP_ARCANE_GOLD[0])
            sheet.set_px(fn, bx + 1, sy, RAMP_ARCANE_GOLD[2])

    # === BACK (fs 16x24): Clean mage-style obsidian canvas + 2D glowing royal-purple arcane sigil ===
    for rx in range(4, 12):
        sheet.set_px(fs, rx, 0, RAMP_ARCANE_GOLD[1 if rx in (4, 5, 10, 11) else 2])
        sheet.set_px(fs, rx, 1, RAMP_AZURE_OBSIDIAN[4])
    if not is_paragon:
        # Late T1: crisp compact glowing diamond-blade rune
        em_back = [
            (7, 4), (8, 4),
            (6, 5), (9, 5),
            (5, 6), (7, 6), (8, 6), (10, 6),
            (6, 7), (9, 7),
            (7, 8), (8, 8),
            (7, 9), (8, 9),
            (7, 10), (8, 10),
            (6, 11), (9, 11),
            (7, 12), (8, 12),
        ]
        gold_corners = ((4, 3), (11, 3), (4, 13), (11, 13))
    else:
        # Late T2: grand ornate glowing arcane blade-and-star sigil (matches Stormweaver/Cinderweaver energy!)
        em_back = [
            (7, 3), (8, 3),
            (6, 4), (7, 4), (8, 4), (9, 4),
            (4, 5), (7, 5), (8, 5), (11, 5),
            (3, 6), (5, 6), (6, 6), (9, 6), (10, 6), (12, 6),
            (4, 7), (7, 7), (8, 7), (11, 7),
            (5, 8), (7, 8), (8, 8), (10, 8),
            (6, 9), (7, 9), (8, 9), (9, 9),
            (7, 10), (8, 10),
            (6, 11), (9, 11),
            (5, 12), (7, 12), (8, 12), (10, 12),
            (7, 13), (8, 13),
            (7, 14), (8, 14),
        ]
        gold_corners = ((3, 3), (12, 3), (3, 14), (12, 14), (2, 8), (13, 8))
    for rx, ry in gold_corners:
        sheet.set_px(fs, rx, ry, RAMP_ARCANE_GOLD[0 if ry <= 4 else 1])
    for rx, ry in em_back:
        core = (rx in (7, 8) and 6 <= ry <= 10)
        sheet.set_px(fs, rx, ry, C_AZURE_GLOW_CORE if core else C_AZURE_GLOW_HI, emissive=True)
    apply_rimlight(sheet, fs, em_back, C_AZURE_RIM_1, C_AZURE_RIM_2, (RAMP_ARCANE_GOLD[0],))

    # Clean waist belt w/ single center gold-amethyst clasp & clean lower hem (rows 17..23)
    for r in (fn, fs):
        for rx in range(16):
            sheet.set_px(r, rx, 17, RAMP_AZURE_LEATHER[1])
            sheet.set_px(r, rx, 18, RAMP_AZURE_LEATHER[2])
            sheet.set_px(r, rx, 19, RAMP_AZURE_LEATHER[4])
            sheet.set_px(r, rx, 20, RAMP_AZURE_OBSIDIAN[4])
            sheet.set_px(r, rx, 21, RAMP_AZURE_OBSIDIAN[2])
            sheet.set_px(r, rx, 22, RAMP_AZURE_CYAN[2 if not is_paragon else 1] if 3 <= rx <= 12 else RAMP_AZURE_OBSIDIAN[3])
            sheet.set_px(r, rx, 23, RAMP_AZURE_OBSIDIAN[4])
        for rx in range(6, 10):
            sheet.set_px(r, rx, 17, RAMP_ARCANE_GOLD[0 if rx in (6, 7) else 2])
            sheet.set_px(r, rx, 18, RAMP_AZURE_OBSIDIAN[3] if rx in (7, 8) else RAMP_ARCANE_GOLD[1])
            sheet.set_px(r, rx, 19, RAMP_ARCANE_GOLD[3])
        if r is fn:
            sheet.set_px(r, 7, 18, C_AZURE_GLOW_CORE if is_paragon else C_AZURE_GLOW_HI, emissive=True)
            sheet.set_px(r, 8, 18, C_AZURE_GLOW_HI, emissive=is_paragon)

    # Clean sides (8x24): waist belt only (no upper chest straps wrapping onto clean mage back!) + slim purple seam
    for sy in (17, 18):
        sheet.hline(fside, sy, RAMP_AZURE_LEATHER[1 if sy == 17 else 3], 1, 7)
    sheet.vline(fside, 3, RAMP_AZURE_CYAN[2], 2, 16)
    sheet.hline(fside, 22, RAMP_AZURE_CYAN[2], 1, 7)


def build_azure_battlemage_model(tier: int, is_paragon: bool):
    """Builds clean, uncluttered Late T1 (mastercrafted_lynx) & Late T2 (grandmaster_lynx) — smooth obsidian + crisp white + gold + purple."""
    sheet = TextureSheet64()

    dark_cap = sheet.alloc_rect(1, 1)
    sheet.set_px(dark_cap, 0, 0, C_TRANSPARENT)

    # === 1. HEAD: Smooth open-front 16x16 midnight-obsidian hood w/ gold rim & purple lining ===
    hn = sheet.alloc_rect(16, 16)
    hside = sheet.alloc_rect(16, 16)
    hs = sheet.alloc_rect(16, 16)
    hup = sheet.alloc_rect(16, 16)
    paint_azure_hood_16x16(sheet, hn, hs, hside, hup, is_paragon=is_paragon)
    hood_uvs = {"north": hn, "south": hs, "east": hside, "west": hside, "up": hup, "down": dark_cap}

    tail_uvs = alloc_symmetric_box(sheet, 6, 3, 3)
    for f in ("north", "south", "east", "west", "up"):
        sheet.fill_face(tail_uvs[f], RAMP_AZURE_OBSIDIAN[2])
    sheet.paint_beveled_trim(tail_uvs["south"], RAMP_ARCANE_GOLD, horizontal=True, pos=2)

    # Opaque dark obsidian cuff cap closing hollow sleeve/bracer undersides
    sleeve_cap = sheet.alloc_rect(4, 4)
    for ry in range(4):
        for rx in range(4):
            c = RAMP_ARCANE_GOLD[2] if (rx in (0, 3) or ry in (0, 3)) else RAMP_AZURE_OBSIDIAN[3]
            sheet.set_px(sleeve_cap, rx, ry, c)

    # === 2. BODY: Clean high-res 16x24 FRONT + 16x24 BACK cuirass (NO extra 3D medallion/pouches!) ===
    fn = sheet.alloc_rect(16, 24)
    fside = sheet.alloc_rect(8, 24)
    fs = sheet.alloc_rect(16, 24)
    paint_azure_body_16x24(sheet, fn, fs, fside, is_paragon=is_paragon)
    body_uvs = {"north": fn, "south": fs, "east": fside, "west": fside, "up": dark_cap, "down": dark_cap}

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    sheet.fill_face(waist_fb, RAMP_AZURE_OBSIDIAN[2])
    sheet.fill_face(waist_side, RAMP_AZURE_OBSIDIAN[2])
    sheet.paint_beveled_trim(waist_fb, RAMP_AZURE_LEATHER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_AZURE_LEATHER, horizontal=True, pos=0)
    waist_uvs = {"up": dark_cap, "down": dark_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    body_extras = []

    # === 3. PAULDRONS: Clean 2-tier overlapping obsidian lames, white bevels, gold rim & purple gem ===
    sh_fb = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            if rx in (0, 7) or ry == 0:
                c = RAMP_AZURE_OBSIDIAN[4]
            elif ry == 3:
                c = RAMP_AZURE_OBSIDIAN[4]  # clean lame overlap groove
            elif ry == 1 or (ry == 2 and rx in (1, 6)):
                c = RAMP_AZURE_WHITE[0 if (ry == 1 and 2 <= rx <= 5) else 1]
            elif ry == 4:
                c = RAMP_AZURE_OBSIDIAN[1]  # catchlight on lower lame
            elif ry == 7:
                c = RAMP_ARCANE_GOLD[0 if (is_paragon and 3 <= rx <= 4) else (1 if is_paragon else 2)]
            else:
                c = RAMP_AZURE_OBSIDIAN[1 if (2 <= rx <= 5 and ry <= 2) else 2]
            sheet.set_px(sh_fb, rx, ry, c)
    if is_paragon:
        sheet.set_px(sh_fb, 2, 5, RAMP_ARCANE_GOLD[1])
        sheet.set_px(sh_fb, 5, 5, RAMP_ARCANE_GOLD[1])
        sheet.set_px(sh_fb, 3, 5, C_AZURE_GLOW_CORE, emissive=True)
        sheet.set_px(sh_fb, 4, 5, C_AZURE_GLOW_HI, emissive=True)

    sh_top = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            dist = max(abs(rx - 3.5) / 3.5, abs(ry - 3.5) / 3.5)
            if dist > 0.90:
                c = RAMP_AZURE_OBSIDIAN[4]
            elif dist > 0.72:
                c = RAMP_AZURE_WHITE[1]
            else:
                c = RAMP_AZURE_OBSIDIAN[2 if dist > 0.40 else 1]
            sheet.set_px(sh_top, rx, ry, c)
    sheet.set_px(sh_top, 3, 0, RAMP_ARCANE_GOLD[1])
    sheet.set_px(sh_top, 4, 0, RAMP_ARCANE_GOLD[1])
    sheet.set_px(sh_top, 3, 7, RAMP_ARCANE_GOLD[1])
    sheet.set_px(sh_top, 4, 7, RAMP_ARCANE_GOLD[1])
    if is_paragon:
        sheet.set_px(sh_top, 3, 3, RAMP_AZURE_CYAN[0], emissive=True)
        sheet.set_px(sh_top, 4, 4, RAMP_AZURE_CYAN[1], emissive=True)
    sh_uvs = {"north": sh_fb, "south": sh_fb, "east": sh_fb, "west": sh_fb, "up": sh_top, "down": dark_cap}

    # === 4. ARMS: Smooth obsidian sleeves w/ buckled brown-leather strap + cohesive detailed gauntlets ===
    def make_smooth_sleeve(cuff_purple: bool):
        r = sheet.alloc_rect(8, 20)
        for ry in range(20):
            for rx in range(8):
                cx = abs(rx - 3.5) / 3.5
                c = RAMP_AZURE_OBSIDIAN[4 if rx in (0, 7) else (1 if cx < 0.35 and ry < 14 else (3 if cx > 0.72 else 2))]
                sheet.set_px(r, rx, ry, c)
        # Clean horizontal brown-leather bicep/elbow strap w/ gold buckle (ties into cuirass!)
        sheet.hline(r, 9, RAMP_AZURE_LEATHER[1], 1, 7)
        sheet.hline(r, 10, RAMP_AZURE_LEATHER[3], 1, 7)
        sheet.set_px(r, 3, 9, RAMP_ARCANE_GOLD[0])
        sheet.set_px(r, 4, 9, RAMP_ARCANE_GOLD[2])
        sheet.hline(r, 11, RAMP_AZURE_CYAN[1] if cuff_purple else RAMP_AZURE_WHITE[2], 1, 7)
        sheet.hline(r, 12, RAMP_AZURE_OBSIDIAN[4], 1, 7)
        return {"north": r, "south": r, "east": r, "west": r, "up": sleeve_cap, "down": sleeve_cap}

    if not is_paragon:
        arm_uvs = make_smooth_sleeve(cuff_purple=False)

        bracer_fb = sheet.alloc_rect(8, 8)
        for ry in range(8):
            for rx in range(8):
                if rx in (0, 7) or ry == 7:
                    c = RAMP_AZURE_OBSIDIAN[4]
                elif ry == 0:
                    c = RAMP_ARCANE_GOLD[1]
                elif ry == 1:
                    c = RAMP_AZURE_WHITE[1]
                elif ry == 4:
                    c = RAMP_AZURE_LEATHER[1]
                elif ry == 5:
                    c = RAMP_AZURE_LEATHER[3]
                elif ry == 6:
                    c = RAMP_AZURE_WHITE[2]
                else:
                    c = RAMP_AZURE_OBSIDIAN[1 if 2 <= rx <= 5 else 2]
                sheet.set_px(bracer_fb, rx, ry, c)
        sheet.set_px(bracer_fb, 3, 4, RAMP_ARCANE_GOLD[0])
        sheet.set_px(bracer_fb, 4, 4, RAMP_ARCANE_GOLD[2])
        sheet.set_px(bracer_fb, 3, 2, C_AZURE_GLOW_HI, emissive=True)
        sheet.set_px(bracer_fb, 4, 3, C_AZURE_GLOW_CORE, emissive=True)
        bracer_uvs = {"north": bracer_fb, "south": bracer_fb, "east": bracer_fb, "west": bracer_fb, "up": sleeve_cap, "down": sleeve_cap}

        right_arm_cubes = [
            make_geo_cube([-7.6, 12.0, -2.0], [3.6, 12.0, 4.0], arm_uvs, inflate=0.20),
            make_geo_cube([-7.6, 12.0, -2.0], [3.6, 4.0, 4.0], bracer_uvs, inflate=0.26),
            make_geo_cube([-7.8, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.34),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 12.0, -2.0], [3.6, 12.0, 4.0], arm_uvs, inflate=0.20),
            make_geo_cube([4.0, 12.0, -2.0], [3.6, 4.0, 4.0], bracer_uvs, inflate=0.26),
            make_geo_cube([4.0, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.34),
        ]
    else:
        arm_r_uvs = make_smooth_sleeve(cuff_purple=False)
        arm_l_uvs = make_smooth_sleeve(cuff_purple=True)

        bracer_r_fb = sheet.alloc_rect(8, 8)
        for ry in range(8):
            for rx in range(8):
                if rx in (0, 7) or ry == 7:
                    c = RAMP_AZURE_OBSIDIAN[4]
                elif ry == 0:
                    c = RAMP_ARCANE_GOLD[0 if 2 <= rx <= 5 else 1]
                elif ry == 1:
                    c = RAMP_AZURE_WHITE[1]
                elif ry == 4:
                    c = RAMP_AZURE_LEATHER[1]
                elif ry == 5:
                    c = RAMP_AZURE_LEATHER[3]
                elif ry == 6:
                    c = RAMP_AZURE_WHITE[1]
                else:
                    c = RAMP_AZURE_OBSIDIAN[1 if 2 <= rx <= 5 else 2]
                sheet.set_px(bracer_r_fb, rx, ry, c)
        sheet.set_px(bracer_r_fb, 3, 4, RAMP_ARCANE_GOLD[0])
        sheet.set_px(bracer_r_fb, 4, 4, RAMP_ARCANE_GOLD[2])
        sheet.set_px(bracer_r_fb, 2, 2, RAMP_ARCANE_GOLD[1])
        sheet.set_px(bracer_r_fb, 5, 2, RAMP_ARCANE_GOLD[1])
        sheet.set_px(bracer_r_fb, 3, 2, C_AZURE_GLOW_CORE, emissive=True)
        sheet.set_px(bracer_r_fb, 4, 3, C_AZURE_GLOW_HI, emissive=True)
        bracer_r_uvs = {"north": bracer_r_fb, "south": bracer_r_fb, "east": bracer_r_fb, "west": bracer_r_fb, "up": sleeve_cap, "down": sleeve_cap}

        bracer_l_fb = sheet.alloc_rect(8, 10)
        for ry in range(10):
            for rx in range(8):
                if rx in (0, 7) or ry == 9:
                    c = RAMP_AZURE_OBSIDIAN[4]
                elif ry == 0:
                    c = RAMP_ARCANE_GOLD[0]
                elif ry == 6:
                    c = RAMP_AZURE_LEATHER[1]
                elif ry == 7:
                    c = RAMP_AZURE_LEATHER[3]
                elif ry == 8:
                    c = RAMP_AZURE_WHITE[1]
                elif rx in (3, 4):
                    c = RAMP_AZURE_WHITE[0 if ry < 5 else 1]
                else:
                    c = RAMP_AZURE_OBSIDIAN[1 if (2 <= rx <= 5 and ry < 5) else 2]
                sheet.set_px(bracer_l_fb, rx, ry, c)
        sheet.set_px(bracer_l_fb, 3, 6, RAMP_ARCANE_GOLD[0])
        sheet.set_px(bracer_l_fb, 4, 6, RAMP_ARCANE_GOLD[2])
        for ry in (2, 3, 4, 5):
            sheet.set_px(bracer_l_fb, 3, ry, C_AZURE_GLOW_CORE if ry in (3, 4) else C_AZURE_GLOW_HI, emissive=True)
            sheet.set_px(bracer_l_fb, 4, ry, RAMP_AZURE_CYAN[0], emissive=True)
        bracer_l_uvs = {"north": bracer_l_fb, "south": bracer_l_fb, "east": bracer_l_fb, "west": bracer_l_fb, "up": sleeve_cap, "down": sleeve_cap}

        right_arm_cubes = [
            make_geo_cube([-7.6, 12.0, -2.0], [3.6, 12.0, 4.0], arm_r_uvs, inflate=0.20),
            make_geo_cube([-7.6, 12.0, -2.0], [3.6, 4.0, 4.0], bracer_r_uvs, inflate=0.26),
            make_geo_cube([-7.8, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.38),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 12.0, -2.0], [3.6, 12.0, 4.0], arm_l_uvs, inflate=0.20),
            make_geo_cube([4.0, 12.0, -2.0], [3.6, 5.2, 4.0], bracer_l_uvs, inflate=0.28),
            make_geo_cube([4.0, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.38),
        ]

    # === 5. LEGS & BOOTS: Clean obsidian w/ thigh plate bevel + buckled leather strap (NO vertical front stripes!) ===
    leg_fb = sheet.alloc_rect(8, 16)
    leg_side = sheet.alloc_rect(8, 16)
    for r in (leg_fb, leg_side):
        for ry in range(16):
            for rx in range(8):
                cx = abs(rx - 3.5) / 3.5
                if rx in (0, 7) or ry == 15:
                    c = RAMP_AZURE_OBSIDIAN[4]
                elif ry == 0:
                    c = RAMP_ARCANE_GOLD[1]
                elif cx < 0.35 and ry < 13:
                    c = RAMP_AZURE_OBSIDIAN[1]
                else:
                    c = RAMP_AZURE_OBSIDIAN[2]
                sheet.set_px(r, rx, ry, c)
    # === FRONT/BACK: upper thigh cuisse arch, raised leather strap, 2D knee pad, calf strap & gold ankle hem ===
    sheet.hline(leg_fb, 1, RAMP_AZURE_WHITE[1 if is_paragon else 2], 2, 6)
    for ry in (2, 3):
        sheet.set_px(leg_fb, 2, ry, RAMP_AZURE_WHITE[1 if is_paragon else 2])
        sheet.set_px(leg_fb, 5, ry, RAMP_AZURE_WHITE[1 if is_paragon else 2])
    sheet.set_px(leg_fb, 3, 2, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1], emissive=is_paragon)
    sheet.set_px(leg_fb, 4, 2, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1], emissive=is_paragon)
    # Sculpted 2D knee pad (backs T2 3D poleyn and renders directly on T1)
    sheet.hline(leg_fb, 6, RAMP_ARCANE_GOLD[0] if is_paragon else RAMP_AZURE_WHITE[1], 2, 6)
    sheet.set_px(leg_fb, 3, 7, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1], emissive=is_paragon)
    sheet.set_px(leg_fb, 4, 7, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1], emissive=is_paragon)
    sheet.set_px(leg_fb, 3, 8, RAMP_AZURE_WHITE[0 if is_paragon else 1])
    sheet.set_px(leg_fb, 4, 8, RAMP_AZURE_WHITE[1 if is_paragon else 2])
    sheet.hline(leg_fb, 9, RAMP_AZURE_OBSIDIAN[4], 1, 7)
    # Lower shin highlight & gold ankle hem
    sheet.set_px(leg_fb, 3, 13, RAMP_AZURE_WHITE[2])
    sheet.set_px(leg_fb, 4, 13, RAMP_AZURE_WHITE[2])
    sheet.hline(leg_fb, 14, RAMP_ARCANE_GOLD[2], 2, 6)
    # Single sleek centered outer seam on east/west ONLY (matching other endgame mages)
    sheet.vline(leg_side, 3, RAMP_AZURE_CYAN[1 if is_paragon else 2], 1, 15)
    sheet.vline(leg_side, 4, RAMP_ARCANE_GOLD[1] if is_paragon else RAMP_AZURE_WHITE[2], 1, 15)
    # Wrap both buckled brown-leather straps (upper thigh above knee + lower calf) cleanly around all faces
    for r in (leg_fb, leg_side):
        for sy in (4, 11):
            sheet.hline(r, sy, RAMP_AZURE_LEATHER[1], 1, 7)
            sheet.hline(r, sy + 1, RAMP_AZURE_LEATHER[3], 1, 7)
    for sy in (4, 11):
        sheet.set_px(leg_fb, 3, sy, RAMP_ARCANE_GOLD[0])
        sheet.set_px(leg_fb, 4, sy, RAMP_ARCANE_GOLD[2])
    leg_uvs = {"north": leg_fb, "south": leg_fb, "east": leg_side, "west": leg_side, "up": dark_cap, "down": dark_cap}

    knee_fb = sheet.alloc_rect(8, 6)
    for ry in range(6):
        for rx in range(8):
            if rx in (0, 7) or ry == 5:
                c = RAMP_AZURE_OBSIDIAN[4]
            elif rx in (1, 6):
                c = RAMP_AZURE_OBSIDIAN[3 if ry < 4 else 4]
            elif ry == 0:
                c = RAMP_ARCANE_GOLD[0 if rx in (3, 4) else 1]
            elif ry in (1, 2) and 2 <= rx <= 5:
                c = RAMP_AZURE_WHITE[0 if rx in (3, 4) else 1]
            elif ry in (3, 4) and rx in (3, 4):
                c = RAMP_AZURE_WHITE[0 if ry == 3 else 1]
            else:
                c = RAMP_AZURE_OBSIDIAN[2]
            sheet.set_px(knee_fb, rx, ry, c)
    if is_paragon:
        sheet.set_px(knee_fb, 3, 2, C_AZURE_GLOW_CORE, emissive=True)
        sheet.set_px(knee_fb, 4, 2, C_AZURE_GLOW_HI, emissive=True)
    knee_uvs = {"north": knee_fb, "south": dark_cap, "east": knee_fb, "west": knee_fb, "up": knee_fb, "down": dark_cap}

    boot_h = 6.8 if not is_paragon else 7.2
    boot_fb = sheet.alloc_rect(8, 10)
    for ry in range(10):
        for rx in range(8):
            if ry == 0:
                c = RAMP_ARCANE_GOLD[0 if 2 <= rx <= 5 else 1]
            elif ry == 6:
                c = RAMP_AZURE_LEATHER[1]  # clean ankle strap tying to cuirass
            elif ry in (5, 7, 9):
                c = RAMP_AZURE_OBSIDIAN[4]
            elif ry == 8:
                c = RAMP_AZURE_WHITE[0 if 2 <= rx <= 5 else (1 if 1 <= rx <= 6 else 3)]
            elif rx in (0, 7):
                c = RAMP_AZURE_OBSIDIAN[4]
            elif rx in (3, 4):
                c = RAMP_AZURE_WHITE[0 if ry <= 4 else 1]
            elif rx in (2, 5) and 1 <= ry <= 4:
                c = RAMP_AZURE_WHITE[2] if ry == 1 else RAMP_AZURE_OBSIDIAN[1]
            else:
                c = RAMP_AZURE_OBSIDIAN[2]
            sheet.set_px(boot_fb, rx, ry, c)
    sheet.set_px(boot_fb, 3, 6, RAMP_ARCANE_GOLD[0])
    sheet.set_px(boot_fb, 4, 6, RAMP_ARCANE_GOLD[2])
    # 1 clean purple rune line on shin
    for ry in ((2, 3, 4) if is_paragon else (2, 3)):
        sheet.set_px(boot_fb, 3, ry, C_AZURE_GLOW_CORE if ry == 2 else C_AZURE_GLOW_HI, emissive=True)
        sheet.set_px(boot_fb, 4, ry, RAMP_AZURE_CYAN[0], emissive=is_paragon)
    boot_uvs = {"north": boot_fb, "south": boot_fb, "east": boot_fb, "west": boot_fb, "up": dark_cap, "down": dark_cap}

    left_leg_cubes = [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.44)]
    right_leg_cubes = [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.44)]
    if is_paragon:
        # Single sleek low-profile knee plate on T2 (no extra spike cubes!)
        left_leg_cubes.append(make_geo_cube([0.0, 5.5, -2.35], [4.0, 2.2, 0.65], knee_uvs, inflate=0.10))
        right_leg_cubes.append(make_geo_cube([-4.0, 5.5, -2.35], [4.0, 2.2, 0.65], knee_uvs, inflate=0.10))

    left_boot_cubes = [make_geo_cube([0, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.68)]
    right_boot_cubes = [make_geo_cube([-4, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.68)]

    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.58),
        make_geo_cube([-3.0, 28.6, 3.8], [6.0, 3.2, 3.0], tail_uvs, inflate=0.22),
    ]

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
        ] + body_extras},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_leg_cubes},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_leg_cubes},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


def paint_vanguard_helm_16x16(sheet: TextureSheet64, hn, hs, hside, hup, tier: int):
    """High-res 16x16 armored battlemage hood w/ silver brow diadem, violet arcane gem & vermilion inner corners (non-emissive)."""
    # Smooth dark obsidian-slate cloth hood across top, side & back faces
    for r in (hs, hside, hup):
        _, _, w, h = r
        for ry in range(h):
            for rx in range(w):
                cx = abs(rx - (w - 1) / 2.0) / max(1.0, w / 2.0)
                cy = ry / max(1.0, h - 1)
                if ry in (0, h - 1) or rx in (0, w - 1):
                    idx = 4
                elif cx < 0.30 and cy < 0.45:
                    idx = 1
                elif cx > 0.78 or cy > 0.84:
                    idx = 3
                else:
                    idx = 2
                sheet.set_px(r, rx, ry, RAMP_VG_OBSIDIAN[idx])

    # Soft cloth fold creases on sides & top
    for i in range(3, 13):
        sheet.set_px(hside, i, min(14, 3 + i // 2), RAMP_VG_OBSIDIAN[1])
        sheet.set_px(hside, i, min(15, 4 + i // 2), RAMP_VG_OBSIDIAN[4])
    # Silver armored brow rim + violet arcane trim along hood opening edge (non-emissive)
    sheet.paint_beveled_trim(hup, RAMP_VG_SILVER, horizontal=True, pos=0)
    sheet.hline(hup, 1, RAMP_AZURE_CYAN[2])
    sheet.paint_beveled_trim(hside, RAMP_VG_SILVER, horizontal=False, pos=0)
    sheet.vline(hside, 1, RAMP_AZURE_CYAN[2], 0, 16)
    sheet.hline(hside, 15, RAMP_VG_OBSIDIAN[4], 0, 16)
    # Clean rear hood center seam + vermilion bottom hem trim
    sheet.hline(hs, 14, RAMP_VG_SCARLET[2], 1, 15)
    sheet.hline(hs, 15, RAMP_VG_OBSIDIAN[4], 0, 16)
    for ry in range(1, 14):
        sheet.set_px(hs, 7, ry, RAMP_VG_OBSIDIAN[4])
        sheet.set_px(hs, 8, ry, RAMP_VG_SILVER[2] if ry % 3 == 0 else RAMP_VG_OBSIDIAN[1])

    # Crisp silver-and-violet arcane rune trim on hood sides (scaling T1 -> T2 -> T3, non-emissive)
    sheet.set_px(hside, 5, 5, RAMP_AZURE_CYAN[1])
    sheet.set_px(hside, 6, 5, RAMP_VG_SILVER[1])
    if tier >= 2:
        for ry in (4, 6):
            sheet.set_px(hside, 5, ry, RAMP_AZURE_CYAN[2])
        for i in range(4):
            sheet.set_px(hside, 7 + i, 6 + i, RAMP_VG_SILVER[1])
        if tier == 3:
            sheet.set_px(hside, 10, 9, RAMP_AZURE_CYAN[0])
            sheet.set_px(hside, 10, 10, RAMP_VG_SCARLET[1])

    # Wide-open transparent face window (ry=2..15 open, face clearly readable!)
    sheet.fill_face(hn, C_TRANSPARENT)
    # Sculpted silver armored brow circlet/diadem (ry=0..1)
    for ry in range(2):
        for rx in range(16):
            if ry == 0:
                c = RAMP_VG_SILVER[0 if 3 <= rx <= 12 else 1]
            else:
                c = RAMP_VG_OBSIDIAN[3] if rx in (2, 13) else RAMP_VG_SILVER[2 if rx in (0, 1, 14, 15) else 1]
            sheet.set_px(hn, rx, ry, c)
    # Center painted royal-violet arcane crystal inlaid in diadem
    sheet.set_px(hn, 7, 0, RAMP_AZURE_CYAN[0])
    sheet.set_px(hn, 8, 0, RAMP_AZURE_CYAN[1])
    if tier >= 2:
        # Pointed silver diadem V-crest above face
        sheet.set_px(hn, 7, 1, RAMP_AZURE_CYAN[1])
        sheet.set_px(hn, 8, 1, RAMP_AZURE_CYAN[2])
        sheet.set_px(hn, 7, 2, RAMP_VG_SILVER[0])
        sheet.set_px(hn, 8, 2, RAMP_VG_SILVER[2])
    if tier == 3:
        sheet.set_px(hn, 5, 0, RAMP_VG_SILVER[0])
        sheet.set_px(hn, 10, 0, RAMP_VG_SILVER[0])
        sheet.set_px(hn, 6, 1, RAMP_VG_SCARLET[1])
        sheet.set_px(hn, 9, 1, RAMP_VG_SCARLET[1])

    # Cloth hood cheek framing (ry=2..15) + vermilion inner hood lining in lower corners
    for ry in (2, 3):
        sheet.set_px(hn, 0, ry, RAMP_VG_OBSIDIAN[1])
        sheet.set_px(hn, 1, ry, RAMP_VG_SILVER[2] if ry == 2 else RAMP_VG_OBSIDIAN[4])
        sheet.set_px(hn, 14, ry, RAMP_VG_SILVER[2] if ry == 2 else RAMP_VG_OBSIDIAN[4])
        sheet.set_px(hn, 15, ry, RAMP_VG_OBSIDIAN[1])
    for ry in range(4, 16):
        c = RAMP_VG_SCARLET[2 if ry >= 13 else 3] if ry >= 11 else RAMP_VG_OBSIDIAN[1 if ry < 8 else 2]
        sheet.set_px(hn, 0, ry, c)
        sheet.set_px(hn, 15, ry, c)
    for ry in range(12, 16):
        sheet.set_px(hn, 1, ry, RAMP_VG_SCARLET[1 if ry < 14 else 3])
        sheet.set_px(hn, 14, ry, RAMP_VG_SCARLET[1 if ry < 14 else 3])
    sheet.set_px(hn, 2, 15, RAMP_VG_SCARLET[2])
    sheet.set_px(hn, 13, 15, RAMP_VG_SCARLET[2])


def paint_vanguard_body_16x24(sheet: TextureSheet64, fn, fs, fside, tier: int):
    """High-res 16x24 FRONT & 16x24 BACK sculpted metallic cuirass w/ pecs/abs/shoulder blades, rivets & shaded scarf."""
    # Deep obsidian undersuit base on front/back + layered gunmetal on sides
    paint_brigandine_panel(sheet, fn, RAMP_VG_OBSIDIAN, stud_density=0)
    paint_brigandine_panel(sheet, fs, RAMP_VG_OBSIDIAN, stud_density=0)
    paint_brigandine_panel(sheet, fside, RAMP_VG_GUNMETAL, stud_density=0)

    # === FRONT (16x24): Sculpted pectoral plates + abdominal lames + silver bevel framing ===
    for ry in range(1, 16):
        inset = 0 if ry < 9 else (1 if ry < 13 else 2)
        for rx in range(1 + inset, 15 - inset):
            edge = rx in (1 + inset, 14 - inset) or ry in (1, 15)
            near_edge = rx in (2 + inset, 13 - inset)
            if edge:
                c = RAMP_VG_SILVER[0 if ry < 5 else (1 if ry < 11 else 2)]
            elif near_edge:
                c = RAMP_VG_GUNMETAL[4]  # baked AO seam beside silver trim
            elif ry <= 7:
                # Sculpted anatomical pectoral bevels (top specular, recessed center sternum, lower curve shadow)
                if rx in (7, 8):
                    c = RAMP_VG_GUNMETAL[4 if ry >= 4 else 3]
                elif ry == 2:
                    c = RAMP_VG_GUNMETAL[0]
                elif ry == 3:
                    c = RAMP_VG_GUNMETAL[0 if rx in (4, 5, 10, 11) else 1]
                elif ry in (4, 5):
                    c = RAMP_VG_GUNMETAL[1 if rx in (4, 5, 6, 9, 10, 11) else 2]
                elif ry == 6:
                    c = RAMP_VG_GUNMETAL[2 if rx in (5, 6, 9, 10) else 3]
                else:
                    c = RAMP_VG_GUNMETAL[4]  # crisp lower pec crease
            else:
                # Segmented abdominal lames (ry=8..14)
                lame_row = (ry - 8) % 3
                if lame_row == 2:
                    c = RAMP_VG_GUNMETAL[4]  # horizontal plate overlap shadow
                elif lame_row == 0:
                    c = RAMP_VG_GUNMETAL[1 if 5 <= rx <= 10 else 2]
                else:
                    c = RAMP_VG_GUNMETAL[2 if 5 <= rx <= 10 else 3]
                if rx in (7, 8) and lame_row != 2:
                    c = RAMP_VG_GUNMETAL[0 if lame_row == 0 else 1]  # central ridge catchlight
            sheet.set_px(fn, rx, ry, c)

    # Corner armor rivets along silver front framing
    for rx, ry in ((2, 2), (13, 2), (2, 7), (13, 7), (3, 11), (12, 11), (4, 14), (11, 14)):
        sheet.set_px(fn, rx, ry, RAMP_VG_SILVER[0])

    # Crisp obsidian collar neck cutout + silver gorget rim
    for rx in range(5, 11):
        sheet.set_px(fn, rx, 0, RAMP_VG_OBSIDIAN[3])
        sheet.set_px(fn, rx, 1, RAMP_VG_SILVER[0] if rx in (5, 10) else RAMP_VG_OBSIDIAN[2])

    # Crisp silver winged-leaf chest crest inlaid w/ painted royal-violet arcane crystal (non-emissive)
    for dx, dy, si in (
        (-3, 0, 1), (-2, 0, 0), (2, 0, 0), (3, 0, 1),
        (-2, 1, 1), (-1, 1, 0), (0, 1, 0), (1, 1, 0), (2, 1, 1),
        (-1, 2, 1), (0, 2, 1), (1, 2, 1),
        (0, 3, 2),
    ):
        sheet.set_px(fn, 8 + dx, 3 + dy, RAMP_VG_SILVER[si])
    sheet.set_px(fn, 7, 4, RAMP_AZURE_CYAN[0])
    sheet.set_px(fn, 8, 4, RAMP_AZURE_CYAN[1])
    sheet.set_px(fn, 7, 5, RAMP_AZURE_CYAN[1])
    sheet.set_px(fn, 8, 5, RAMP_AZURE_CYAN[2])

    # === BACK (16x24): Clean mage-style obsidian/gunmetal back w/ 2D painted violet & silver spell-sigil ===
    for ry in range(1, 16):
        inset = 0 if ry < 9 else (1 if ry < 13 else 2)
        for rx in range(1 + inset, 15 - inset):
            edge = rx in (1 + inset, 14 - inset) or ry in (1, 15)
            near_edge = rx in (2 + inset, 13 - inset)
            if edge:
                c = RAMP_VG_SILVER[0 if ry < 5 else (1 if ry < 11 else 2)]
            elif near_edge:
                c = RAMP_VG_GUNMETAL[4]
            elif ry <= 7:
                c = RAMP_VG_GUNMETAL[1 if ry <= 3 else 2]
            else:
                c = RAMP_VG_GUNMETAL[2 if (ry % 3 != 0) else 3]
            sheet.set_px(fs, rx, ry, c)
    # 2D painted royal-violet & silver arcane spell-sigil (bridges straight into Late T1-T2 glowing sigil!)
    if tier == 1:
        sigil_pts = ((7, 5), (8, 5), (6, 6), (9, 6), (5, 7), (10, 7), (6, 8), (9, 8), (7, 9), (8, 9))
    else:
        sigil_pts = (
            (7, 3), (8, 3), (6, 4), (9, 4), (4, 5), (7, 5), (8, 5), (11, 5),
            (5, 6), (10, 6), (6, 7), (7, 7), (8, 7), (9, 7),
            (5, 8), (10, 8), (6, 9), (9, 9), (7, 10), (8, 10), (7, 11), (8, 11),
        )
    for rx, ry in sigil_pts:
        sheet.set_px(fs, rx, ry, RAMP_AZURE_CYAN[0 if (rx in (7, 8)) else 1])
    sheet.set_px(fs, 7, 7, RAMP_VG_SILVER[0])
    sheet.set_px(fs, 8, 7, RAMP_VG_SILVER[1])
    if tier >= 2:
        for rx, ry in ((3, 3), (12, 3), (3, 12), (12, 12)):
            sheet.set_px(fs, rx, ry, RAMP_VG_SILVER[0])

    # Shared ornate V-shaped silver-beveled waist belt & tasset trim (rows 16..23 on BOTH fn & fs)
    for r in (fn, fs):
        for rx in range(16):
            sheet.set_px(r, rx, 16, RAMP_VG_GUNMETAL[4])
            sheet.set_px(r, rx, 17, RAMP_VG_SILVER[0 if 4 <= rx <= 11 else 2])
            sheet.set_px(r, rx, 18, RAMP_VG_GUNMETAL[1 if rx % 4 == 2 else 2])
            sheet.set_px(r, rx, 19, RAMP_VG_GUNMETAL[4])
            if 1 <= rx <= 14:
                sheet.set_px(r, rx, 20, RAMP_VG_SILVER[1 if 4 <= rx <= 11 else 2])
            # Recessed segmented skirt plates below belt w/ subtle violet arcane hem piping
            if rx in (5, 6, 7, 8, 9, 10):
                sheet.set_px(r, rx, 21, RAMP_VG_GUNMETAL[1 if rx in (7, 8) else 2])
                sheet.set_px(r, rx, 22, RAMP_AZURE_CYAN[2] if rx in (6, 7, 8, 9) else RAMP_VG_SILVER[1])
            else:
                sheet.set_px(r, rx, 21, RAMP_VG_OBSIDIAN[3])
                sheet.set_px(r, rx, 22, RAMP_AZURE_CYAN[3] if 3 <= rx <= 12 else RAMP_VG_OBSIDIAN[4])
            if rx in (3, 12):
                sheet.set_px(r, rx, 18, RAMP_VG_SILVER[0])
        # Center silver diamond buckle inlaid w/ violet arcane crystal
        sheet.set_px(r, 7, 17, RAMP_VG_SILVER[0])
        sheet.set_px(r, 8, 17, RAMP_VG_SILVER[0])
        sheet.set_px(r, 7, 18, RAMP_AZURE_CYAN[0])
        sheet.set_px(r, 8, 18, RAMP_AZURE_CYAN[1])
        sheet.set_px(r, 7, 19, RAMP_VG_SILVER[2])
        sheet.set_px(r, 8, 19, RAMP_VG_SILVER[4])

    # === Rich multi-tone diagonal vermilion scarf w/ cloth folds & 1px cast shadow ===
    scarf_w = 3 if tier == 1 else 4
    for r, flip in ((fn, False), (fs, True)):
        for ry in range(0, 17):
            base_sx = int(round((ry / 16.0) * (15 - scarf_w)))
            sx = (15 - scarf_w - base_sx) if flip else base_sx
            # Soft 1px cast shadow below scarf onto metal plate
            sh_rx = sx + scarf_w if not flip else sx - 1
            if 0 <= sh_rx < 16:
                sheet.set_px(r, sh_rx, ry, RAMP_VG_GUNMETAL[4])
            for dt in range(scarf_w):
                rx = sx + dt
                if 0 <= rx < 16:
                    if dt == 0:
                        c = RAMP_VG_SCARLET[0 if (ry % 4 != 2) else 1]
                    elif dt == scarf_w - 1:
                        c = RAMP_VG_SCARLET[4]
                    elif (ry + dt) % 3 == 0:
                        c = RAMP_VG_SCARLET[1]  # crisp cloth fold ridge
                    else:
                        c = RAMP_VG_SCARLET[2 if (ry % 2 == 0) else 3]
                    sheet.set_px(r, rx, ry, c)

    # === SIDES (8x24): Layered rib plates + silver strap buckles connecting front & back seamlessly ===
    for ry in range(24):
        for rx in range(8):
            if rx in (0, 7):
                c = RAMP_VG_GUNMETAL[4]
            elif ry in (1, 15, 17, 20):
                c = RAMP_VG_SILVER[1 if rx in (3, 4) else 2]
            elif ry in (5, 9, 12, 16, 19):
                c = RAMP_VG_GUNMETAL[4]
            elif ry in (4, 8, 11):
                c = RAMP_VG_GUNMETAL[1]
            else:
                c = RAMP_VG_GUNMETAL[2 if rx in (2, 3, 4, 5) else 3]
            sheet.set_px(fside, rx, ry, c)
    for sy in (6, 13):
        sheet.hline(fside, sy, RAMP_VG_SILVER[1], 1, 7)
        sheet.set_px(fside, 3, sy, RAMP_VG_SILVER[0])
        sheet.set_px(fside, 4, sy, RAMP_VG_SILVER[0])


def build_vanguard_battlemage_model(tier: int):
    """Builds Mid T1-T3 (lynx_t1..t3) in the Achilles / Crimson Vanguard style (no emissives)."""
    sheet = TextureSheet64()

    dark_cap = sheet.alloc_rect(1, 1)
    sheet.set_px(dark_cap, 0, 0, C_TRANSPARENT)

    # === 1. HEAD: Armored battlemage hood + folded rear hood tail (+ vermilion crest plume on T3) ===
    hn = sheet.alloc_rect(16, 16)
    hside = sheet.alloc_rect(16, 16)
    hs = sheet.alloc_rect(16, 16)
    hup = sheet.alloc_rect(16, 16)
    paint_vanguard_helm_16x16(sheet, hn, hs, hside, hup, tier)
    hood_uvs = {"north": hn, "south": hs, "east": hside, "west": hside, "up": hup, "down": dark_cap}
    tail_uvs = alloc_symmetric_box(sheet, 6, 3, 2)
    for f in ("north", "south", "east", "west", "up"):
        sheet.shade_cloth_panel(tail_uvs[f], RAMP_VG_OBSIDIAN, folds=True, ao_top=False, ao_bottom=True)
    # Sleek silver hem + centered violet arcane accent (avoids loud red bar slicing hood back)
    sheet.hline(tail_uvs["south"], 2, RAMP_VG_SILVER[2], 0, 6)
    sheet.set_px(tail_uvs["south"], 2, 2, RAMP_AZURE_CYAN[2])
    sheet.set_px(tail_uvs["south"], 3, 2, RAMP_AZURE_CYAN[2])
    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.52),
        make_geo_cube([-2.8, 28.6, 3.9], [5.6, 3.2, 1.8], tail_uvs, inflate=0.18),
    ]

    if tier == 3:
        plume_side = sheet.alloc_rect(4, 8)
        plume_front = sheet.alloc_rect(4, 8)
        plume_cap = sheet.alloc_rect(4, 4)
        for ry in range(8):
            for rx in range(4):
                sheet.set_px(plume_side, rx, ry, RAMP_VG_SCARLET[0 if ry < 2 else (1 if ry < 5 else (2 if ry < 7 else 4))])
                sheet.set_px(plume_front, rx, ry, RAMP_VG_SCARLET[0 if (rx in (1, 2) and ry < 4) else (2 if ry < 6 else 4)])
        sheet.fill_face(plume_cap, RAMP_VG_SCARLET[0])
        plume_uvs = {"north": plume_front, "south": plume_front, "east": plume_side, "west": plume_side, "up": plume_cap, "down": dark_cap}
        head_cubes.append(
            make_geo_cube([-1.1, 27.0, 5.5], [2.2, 4.8, 1.8], plume_uvs, inflate=0.05, rotation=[18, 0, 0], pivot=[0.0, 31.6, 5.7])
        )

    # === 2. BODY: High-res 16x24 FRONT + 16x24 BACK sculpted gunmetal cuirass + shaded scarf ===
    fn = sheet.alloc_rect(16, 24)
    fside = sheet.alloc_rect(8, 24)
    fs = sheet.alloc_rect(16, 24)
    paint_vanguard_body_16x24(sheet, fn, fs, fside, tier)
    body_uvs = {"north": fn, "south": fs, "east": fside, "west": fside, "up": dark_cap, "down": dark_cap}

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    paint_brigandine_panel(sheet, waist_fb, RAMP_VG_OBSIDIAN, stud_density=0)
    paint_brigandine_panel(sheet, waist_side, RAMP_VG_OBSIDIAN, stud_density=0)
    sheet.paint_beveled_trim(waist_fb, RAMP_VG_SILVER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_VG_SILVER, horizontal=True, pos=0)
    waist_uvs = {"up": dark_cap, "down": dark_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    body_extras = []
    if tier == 3:
        # Compact 3D trailing vermilion scarf tail behind right shoulder (ends cleanly above waist!)
        scarf_out = sheet.alloc_rect(6, 12)
        scarf_edge = sheet.alloc_rect(6, 2)
        for ry in range(12):
            for rx in range(6):
                fold = (rx in (1, 2) and ry % 4 != 3)
                if ry == 0:
                    c = RAMP_VG_SCARLET[1]
                elif ry == 11:
                    c = RAMP_VG_SCARLET[4]
                elif rx in (0, 5):
                    c = RAMP_VG_SCARLET[3]
                else:
                    c = RAMP_VG_SCARLET[0 if fold and ry < 5 else (1 if fold else 2)]
                sheet.set_px(scarf_out, rx, ry, c)
        sheet.hline(scarf_out, 10, RAMP_VG_SCARLET[4])
        for ry in range(2):
            for rx in range(6):
                sheet.set_px(scarf_edge, rx, ry, RAMP_VG_SCARLET[3 if ry == 1 else 2])
        scarf_uvs = {"north": scarf_out, "south": scarf_out, "east": scarf_edge, "west": scarf_edge, "up": scarf_edge, "down": scarf_edge}
        body_extras.append(
            make_geo_cube(
                [-6.6, 13.8, 2.35],
                [3.8, 9.4, 0.7],
                scarf_uvs,
                inflate=0.04,
                rotation=[16, 0, 0],
                pivot=[-4.7, 23.2, 2.55],
            )
        )

    # === 3. ARMS: Snug gloves w/ closed top cap + properly seated pauldrons w/ domed metallic top ===
    bracer_fb = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            c = RAMP_VG_OBSIDIAN[1 if ry in (2, 5) else (2 if ry >= 3 else 3)]
            if rx in (0, 7):
                c = RAMP_VG_OBSIDIAN[4]
            sheet.set_px(bracer_fb, rx, ry, c)
    # Sculpted silver filigree cuff + diagonal wrist straps + rivets
    sheet.hline(bracer_fb, 0, RAMP_VG_SILVER[0])
    sheet.hline(bracer_fb, 1, RAMP_VG_SILVER[2])
    sheet.hline(bracer_fb, 4, RAMP_VG_SILVER[1])
    for rx in range(8):
        if (rx + 1) % 3 == 0:
            sheet.set_px(bracer_fb, rx, 2, RAMP_VG_SILVER[0])
            sheet.set_px(bracer_fb, rx, 3, RAMP_VG_SILVER[2])
        if tier >= 2 and rx in (2, 5):
            sheet.set_px(bracer_fb, rx, 5, RAMP_VG_SILVER[0])
        if tier == 3 and rx % 2 == 0:
            sheet.set_px(bracer_fb, rx, 6, RAMP_VG_SILVER[2])
    # Violet spell-channeling gem centered on silver filigree wrist guard (non-emissive)
    sheet.set_px(bracer_fb, 3, 2, RAMP_AZURE_CYAN[0])
    sheet.set_px(bracer_fb, 4, 2, RAMP_AZURE_CYAN[1])
    sheet.set_px(bracer_fb, 3, 3, RAMP_AZURE_CYAN[1])
    sheet.set_px(bracer_fb, 4, 3, RAMP_AZURE_CYAN[2])
    bracer_cap = sheet.alloc_rect(4, 4)
    for ry in range(4):
        for rx in range(4):
            c = RAMP_VG_SILVER[2] if (rx in (0, 3) or ry in (0, 3)) else RAMP_VG_OBSIDIAN[3]
            sheet.set_px(bracer_cap, rx, ry, c)
    bracer_uvs = {"north": bracer_fb, "south": bracer_fb, "east": bracer_fb, "west": bracer_fb, "up": bracer_cap, "down": bracer_cap}

    # Pauldron side (smooth overlapping steel lames w/ AO shadows & violet arcane gem on T2-T3)
    sh_fb = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            if ry in (2, 5):
                c = RAMP_VG_GUNMETAL[4]  # crisp overlap shadow under each lame
            elif ry == 7:
                c = RAMP_VG_SCARLET[2] if tier == 3 else RAMP_VG_SILVER[3]
            elif ry in (0, 3, 6):
                c = RAMP_VG_SILVER[0 if 2 <= rx <= 5 else 1]
            else:
                c = RAMP_VG_SILVER[2 if 2 <= rx <= 5 else 3]
            if rx in (0, 7):
                c = RAMP_VG_GUNMETAL[4]
            sheet.set_px(sh_fb, rx, ry, c)
    for rx in (1, 6):
        sheet.set_px(sh_fb, rx, 1, RAMP_VG_SILVER[0])
        sheet.set_px(sh_fb, rx, 4, RAMP_VG_SILVER[0])
    if tier >= 2:
        sheet.set_px(sh_fb, 3, 6, RAMP_AZURE_CYAN[0])
        sheet.set_px(sh_fb, 4, 6, RAMP_AZURE_CYAN[1])
    # Dedicated curved metallic dome texture for pauldron TOP (no zebra stripes!)
    sh_top = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            dx = abs(rx - 3.5) / 3.5
            dy = abs(ry - 3.5) / 3.5
            dist = max(dx, dy)
            if dist > 0.9:
                c = RAMP_VG_GUNMETAL[4]
            elif dist > 0.68:
                c = RAMP_VG_SILVER[2]
            elif dist > 0.42:
                c = RAMP_VG_SILVER[1]
            else:
                c = RAMP_VG_SILVER[0]
            sheet.set_px(sh_top, rx, ry, c)
    for cx, cy in ((1, 1), (6, 1), (1, 6), (6, 6)):
        sheet.set_px(sh_top, cx, cy, RAMP_VG_SILVER[0])
    sh_uvs = {"north": sh_fb, "south": sh_fb, "east": sh_fb, "west": sh_fb, "up": sh_top, "down": dark_cap}

    if tier == 1:
        right_arm_cubes = [
            make_geo_cube([-7.7, 21.8, -2.0], [3.7, 2.4, 4.0], sh_uvs, inflate=0.18),
            make_geo_cube([-7.4, 12.0, -2.0], [3.4, 3.2, 4.0], bracer_uvs, inflate=0.12),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 21.8, -2.0], [3.7, 2.4, 4.0], sh_uvs, inflate=0.18),
            make_geo_cube([4.0, 12.0, -2.0], [3.4, 3.2, 4.0], bracer_uvs, inflate=0.12),
        ]
    elif tier == 2:
        right_arm_cubes = [
            make_geo_cube([-7.8, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.26),
            make_geo_cube([-7.4, 12.0, -2.0], [3.4, 3.6, 4.0], bracer_uvs, inflate=0.14),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 20.4, -2.05], [3.8, 3.8, 4.1], sh_uvs, inflate=0.26),
            make_geo_cube([4.0, 12.0, -2.0], [3.4, 3.6, 4.0], bracer_uvs, inflate=0.14),
        ]
    else:
        right_arm_cubes = [
            make_geo_cube([-7.9, 20.2, -2.05], [3.9, 4.0, 4.1], sh_uvs, inflate=0.32),
            make_geo_cube([-7.4, 12.0, -2.0], [3.4, 4.0, 4.0], bracer_uvs, inflate=0.16),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 20.2, -2.05], [3.9, 4.0, 4.1], sh_uvs, inflate=0.32),
            make_geo_cube([4.0, 12.0, -2.0], [3.4, 4.0, 4.0], bracer_uvs, inflate=0.16),
        ]

    # === 4. LEGS & BOOTS: Obsidian trousers + twin silver thigh straps + clean silver-lattice greaves ===
    leg_fb = sheet.alloc_rect(8, 16)
    paint_brigandine_panel(sheet, leg_fb, RAMP_VG_OBSIDIAN, stud_density=0)
    for sy in (4, 8):
        sheet.hline(leg_fb, sy, RAMP_VG_SILVER[1])
        sheet.hline(leg_fb, sy + 1, RAMP_VG_GUNMETAL[3])
        sheet.set_px(leg_fb, 3, sy, RAMP_VG_SILVER[0])
        sheet.set_px(leg_fb, 4, sy, RAMP_VG_SILVER[2])
    leg_uvs = {"north": leg_fb, "south": leg_fb, "east": leg_fb, "west": leg_fb, "up": dark_cap, "down": dark_cap}

    boot_h = 5.2 if tier == 1 else (6.4 if tier == 2 else 7.2)
    boot_fb = sheet.alloc_rect(8, 12)
    for ry in range(12):
        for rx in range(8):
            cx = abs(rx - 3.5) / 3.5
            if ry == 0:
                c = RAMP_VG_SILVER[0 if cx < 0.5 else 2]
            elif ry == 1:
                c = RAMP_VG_GUNMETAL[4]
            elif ry == 11:
                c = RAMP_VG_OBSIDIAN[4]
            elif rx in (0, 7):
                c = RAMP_VG_SILVER[3]
            else:
                # Smoother vertical shin-plate metallic shading underneath lattice
                c = RAMP_VG_GUNMETAL[1 if (cx < 0.38 and ry < 7) else (2 if cx < 0.72 else 3)]
            sheet.set_px(boot_fb, rx, ry, c)
    # Clean crisp silver crisscross lattice (less noisy diamond weave)
    for ry, xs in (
        (2, (2, 5)), (3, (3, 4)), (4, (2, 5)), (5, (1, 6)),
        (6, (2, 5)), (7, (3, 4)), (8, (2, 5)),
    ):
        for x in xs:
            sheet.set_px(boot_fb, x, ry, RAMP_VG_SILVER[0 if ry <= 5 else 1])
    # Crisp painted royal-violet arcane focus pip inside silver shin lattice (non-emissive)
    sheet.set_px(boot_fb, 3, 4, RAMP_AZURE_CYAN[0])
    sheet.set_px(boot_fb, 4, 4, RAMP_AZURE_CYAN[1])
    sheet.set_px(boot_fb, 3, 5, RAMP_AZURE_CYAN[1])
    sheet.set_px(boot_fb, 4, 5, RAMP_AZURE_CYAN[2])
    # Sculpted silver toe cap & heel bevel
    sheet.hline(boot_fb, 9, RAMP_VG_SILVER[1], 1, 7)
    sheet.hline(boot_fb, 10, RAMP_VG_SILVER[2], 1, 7)
    sheet.set_px(boot_fb, 3, 9, RAMP_VG_SILVER[0])
    sheet.set_px(boot_fb, 4, 9, RAMP_VG_SILVER[0])
    boot_uvs = {"north": boot_fb, "south": boot_fb, "east": boot_fb, "west": boot_fb, "up": dark_cap, "down": dark_cap}

    left_leg_cubes = [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.42)]
    right_leg_cubes = [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.42)]
    if tier >= 2:
        knee_fb = sheet.alloc_rect(8, 6)
        for ry in range(6):
            for rx in range(8):
                c = RAMP_VG_SILVER[0 if (ry == 0 or (rx in (3, 4) and ry <= 3)) else (1 if ry < 4 else 3)]
                if rx in (0, 7):
                    c = RAMP_VG_GUNMETAL[3]
                sheet.set_px(knee_fb, rx, ry, c)
        knee_uvs = {"north": knee_fb, "south": dark_cap, "east": knee_fb, "west": knee_fb, "up": knee_fb, "down": dark_cap}
        left_leg_cubes.append(make_geo_cube([-0.1, 5.6, -2.55], [4.2, 2.0, 1.2], knee_uvs, inflate=0.18))
        right_leg_cubes.append(make_geo_cube([-4.1, 5.6, -2.55], [4.2, 2.0, 1.2], knee_uvs, inflate=0.18))

    left_boot_cubes = [make_geo_cube([0, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.66)]
    right_boot_cubes = [make_geo_cube([-4, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.66)]

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.50),
        ] + body_extras},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.42),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_leg_cubes},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_leg_cubes},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


def build_lynx_tier_model(tier: int):
    """Builds one of the 5 Battle Mage armor tiers (T1-T3 Crimson Vanguard; T4-T5 Azure Duelist/Paragon)."""
    if tier in (1, 2, 3):
        return build_vanguard_battlemage_model(tier)
    if tier == 4:
        return build_azure_battlemage_model(tier, is_paragon=False)
    if tier == 5:
        return build_azure_battlemage_model(tier, is_paragon=True)

    sheet = TextureSheet64()
    navy = RAMP_CAT_NAVY if tier <= 3 else RAMP_CAT_NAVY_DEEP
    leather = RAMP_CAT_LEATHER if tier in (1, 4, 5) else RAMP_CAT_DARK_LEATHER
    glow = tier >= 4

    dark_cap = sheet.alloc_rect(1, 1)
    sheet.set_px(dark_cap, 0, 0, C_TRANSPARENT)

    # === 1. HEAD: High-res 16x16 Multi-Part 3D Hood Helmet (all 5 tiers!) ===
    hn = sheet.alloc_rect(16, 16)
    hside = sheet.alloc_rect(16, 16)
    hs = sheet.alloc_rect(16, 16)
    hup = sheet.alloc_rect(16, 16)
    paint_hood_16x16(
        sheet, hn, hs, hside, hup,
        base_ramp=navy,
        trim_ramp=(RAMP_CAT_DARK_LEATHER if tier == 2 else (RAMP_CAT_STEEL if tier == 3 else RAMP_CAT_LEATHER)),
        studs=(tier >= 3),
        fur_trim=(tier == 4),
        ochre_lining=(tier == 5),
        glow_runes=glow,
    )
    hood_uvs = {"north": hn, "south": hs, "east": hside, "west": hside, "up": hup, "down": dark_cap}

    tail_uvs = alloc_symmetric_box(sheet, 6, 3, 3)
    for f in ("north", "south", "east", "west", "up"):
        sheet.shade_cloth_panel(tail_uvs[f], navy, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(tail_uvs["south"], (RAMP_CAT_FUR if tier == 4 else (RAMP_CAT_OCHRE if tier == 5 else leather)), horizontal=True, pos=2)

    # === 2. BODY: High-res 16x24 Doublet / Brigandine ===
    fn = sheet.alloc_rect(16, 24)
    fside = sheet.alloc_rect(8, 24)
    fs = sheet.alloc_rect(8, 12)
    paint_lynx_body_16x24(sheet, fn, fs, fside, navy, leather, tier)
    body_uvs = {"north": fn, "south": fs, "east": fside, "west": fside, "up": dark_cap, "down": dark_cap}

    # Waistband (leggings torso layer — shared clean caps, zero clipping!)
    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    paint_brigandine_panel(sheet, waist_fb, navy, stud_density=(1 if tier >= 3 else 0))
    paint_brigandine_panel(sheet, waist_side, navy, stud_density=(1 if tier >= 3 else 0))
    sheet.paint_beveled_trim(waist_fb, leather, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, leather, horizontal=True, pos=0)
    waist_uvs = {"up": dark_cap, "down": dark_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    # === 3. 3D EXTRAS (Medallion, Crimson Hip Pouch, Left Utility Pouch, Raised Bandolier, Collar, Tassets) ===
    med_face = sheet.alloc_rect(4, 4)
    for ry in range(4):
        for rx in range(4):
            sheet.set_px(med_face, rx, ry, RAMP_CAT_STEEL[0 if (rx in (1, 2) and ry in (1, 2)) else 2])
    if glow:
        for rx, ry, c in ((1, 1, C_LYNX_GLOW_CORE), (2, 1, C_LYNX_GLOW_HI), (1, 2, C_LYNX_GLOW_HI), (2, 2, C_LYNX_GLOW_CORE)):
            sheet.set_px(med_face, rx, ry, c, emissive=True)
    med_uvs = {"north": med_face, "south": med_face, "east": med_face, "west": med_face, "up": med_face, "down": med_face}

    pouch_fb = sheet.alloc_rect(6, 6)
    pouch_side = sheet.alloc_rect(4, 6)
    for ry in range(6):
        for rx in range(6):
            sheet.set_px(pouch_fb, rx, ry, RAMP_CAT_POUCH[0 if ry == 0 else (2 if ry < 3 else (3 if ry < 5 else 4))])
    sheet.hline(pouch_fb, 2, RAMP_CAT_POUCH[4])
    sheet.set_px(pouch_fb, 2, 2, RAMP_CAT_STEEL[0])
    sheet.set_px(pouch_fb, 3, 2, RAMP_CAT_STEEL[2])
    sheet.shade_cloth_panel(pouch_side, RAMP_CAT_POUCH, folds=False, ao_top=True, ao_bottom=True)
    pouch_uvs = {"north": pouch_fb, "south": pouch_fb, "east": pouch_side, "west": pouch_side, "up": pouch_side, "down": pouch_side}

    strap_uv = sheet.alloc_rect(4, 12)
    paint_leather_band(sheet, strap_uv, leather, buckles=True)
    strap_uvs = {f: strap_uv for f in ("north", "south", "east", "west", "up", "down")}

    fur_uv = sheet.alloc_rect(8, 3)
    col_ramp = RAMP_CAT_FUR if tier == 4 else (RAMP_CAT_OCHRE if tier == 5 else (RAMP_CAT_QUILT if tier == 2 else RAMP_CAT_STEEL))
    for ry in range(3):
        for rx in range(8):
            c = col_ramp[0 if (rx + ry) % 2 == 0 and ry == 0 else (1 if ry == 1 else 3)]
            sheet.set_px(fur_uv, rx, ry, c)
    col_uvs = {f: fur_uv for f in ("north", "south", "east", "west", "up", "down")}

    body_extras = [
        # Flush 3D sculpted Lynx medallion badge (diagonal bandolier lives cleanly on 16x24 chest texture)
        make_geo_cube([-0.8, 19.6, -2.75], [1.6, 1.6, 0.45], med_uvs, inflate=0.02),
        # 3D crimson belt pouch (right hip — iconic Cat School detail on ALL 5 tiers!)
        make_geo_cube([-5.0, 10.6, -2.6], [3.0, 3.0, 2.2], pouch_uvs, inflate=0.05),
        # 3D leather utility/potion pouch (left hip)
        make_geo_cube([2.2, 10.8, -2.5], [2.4, 2.4, 1.8], strap_uvs, inflate=0.04),
    ]

    if tier >= 2:
        # Cleanly seated 3D high collar (lowered slightly so it frames neck without covering chin!)
        body_extras.append(make_geo_cube([-4.0, 22.0, -2.1], [8.0, 1.7, 4.2], col_uvs, inflate=0.48))

    # === 4. ARMS: T1 SLEEVELESS (short white linen cuffs + strapped leather bracers ONLY!) ===
    right_arm_cubes = []
    left_arm_cubes = []

    bracer_fb = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            band = ry in (0, 1, 2, 4, 5, 6)
            c = leather[1 if ry in (0, 4) else (2 if band else 4)]
            if rx in (0, 7):
                c = leather[4]
            sheet.set_px(bracer_fb, rx, ry, c)
    # 2 metal buckles down forearm bracer (shortened from 3 sections to 2)
    for ry in (1, 5):
        sheet.set_px(bracer_fb, 3, ry, RAMP_CAT_STEEL[0])
        sheet.set_px(bracer_fb, 4, ry, RAMP_CAT_STEEL[2])
    if glow:
        sheet.set_px(bracer_fb, 2, 3, C_LYNX_GLOW_HI, emissive=True)
        sheet.set_px(bracer_fb, 5, 3, C_LYNX_GLOW_CORE, emissive=True)
    bracer_uvs = {"north": bracer_fb, "south": bracer_fb, "east": bracer_fb, "west": bracer_fb, "up": dark_cap, "down": dark_cap}

    if tier == 1:
        # SLEEVELESS Standard Feline! Bare upper arms, snug white linen cuffs + compact 2-band leather bracers
        cuff_uv = sheet.alloc_rect(8, 4)
        for ry in range(4):
            for rx in range(8):
                sheet.set_px(cuff_uv, rx, ry, RAMP_CAT_LINEN[0 if ry == 1 else (1 if ry == 0 else (2 if ry == 2 else 3))])
        cuff_uvs = {f: cuff_uv for f in ("north", "south", "east", "west", "up", "down")}
        right_arm_cubes = [
            make_geo_cube([-8.0, 20.6, -2.0], [4.0, 2.2, 4.0], cuff_uvs, inflate=0.28),
            make_geo_cube([-8.0, 12.0, -2.0], [4.0, 3.8, 4.0], bracer_uvs, inflate=0.22),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 20.6, -2.0], [4.0, 2.2, 4.0], cuff_uvs, inflate=0.28),
            make_geo_cube([4.0, 12.0, -2.0], [4.0, 3.8, 4.0], bracer_uvs, inflate=0.22),
        ]
    else:
        arm_fb = sheet.alloc_rect(8, 20)
        if tier == 2:
            paint_brigandine_panel(sheet, arm_fb, RAMP_CAT_QUILT, stud_density=0, quilted=True)
        else:
            paint_fine_chainmail(sheet, arm_fb)
        # Crimson Witcher lacing wraps on T3–T4 upper arms
        if tier in (3, 4):
            for ry in (3, 4, 5):
                sheet.hline(arm_fb, ry, RAMP_CAT_POUCH[1 if ry == 4 else 2], 1, 7)
        arm_uvs = {"north": arm_fb, "south": arm_fb, "east": arm_fb, "west": arm_fb, "up": dark_cap, "down": dark_cap}
        right_arm_cubes = [
            make_geo_cube([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
            make_geo_cube([-8.0, 12.0, -2.0], [4.0, 4.0, 4.0], bracer_uvs, inflate=0.36),
        ]
        left_arm_cubes = [
            make_geo_cube([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
            make_geo_cube([4.0, 12.0, -2.0], [4.0, 4.0, 4.0], bracer_uvs, inflate=0.36),
        ]
        # Thick beige fur elbow cuffs on BOTH Mastercrafted & Grandmaster (matches W3 reference!)
        if tier >= 4:
            elbow_fur_uv = sheet.alloc_rect(8, 3)
            for ry in range(3):
                for rx in range(8):
                    sheet.set_px(elbow_fur_uv, rx, ry, RAMP_CAT_FUR[0 if (rx + ry) % 2 == 0 and ry == 0 else (1 if ry == 1 else 3)])
            elbow_fur_uvs = {f: elbow_fur_uv for f in ("north", "south", "east", "west", "up", "down")}
            right_arm_cubes.append(make_geo_cube([-8.1, 16.0, -2.1], [4.2, 1.6, 4.2], elbow_fur_uvs, inflate=0.42))
            left_arm_cubes.append(make_geo_cube([3.9, 16.0, -2.1], [4.2, 1.6, 4.2], elbow_fur_uvs, inflate=0.42))
            # Studded navy shoulder pauldrons (+ vertical leather straps on Grandmaster!)
            sh_fb = sheet.alloc_rect(8, 8)
            paint_brigandine_panel(sheet, sh_fb, navy, stud_density=2)
            sheet.paint_beveled_trim(sh_fb, leather, horizontal=True, pos=7)
            if tier == 5:
                for vx in (1, 4, 6):
                    sheet.vline(sh_fb, vx, leather[1], 0, 7)
                    sheet.set_px(sh_fb, vx, 2, RAMP_CAT_STEEL[0])
            sh_uvs = {"north": sh_fb, "south": sh_fb, "east": sh_fb, "west": sh_fb, "up": sh_fb, "down": dark_cap}
            right_arm_cubes.append(make_geo_cube([-8.3, 20.2, -2.1], [4.3, 4.0, 4.2], sh_uvs, inflate=0.62))
            left_arm_cubes.append(make_geo_cube([4.0, 20.2, -2.1], [4.3, 4.0, 4.2], sh_uvs, inflate=0.62))

    # === 5. LEGS & BOOTS: High-res trousers + 3D Ribbed Knee Guards (T3–T5) + Tall Strapped Greaves ===
    leg_fb = sheet.alloc_rect(8, 16)
    paint_brigandine_panel(sheet, leg_fb, navy, stud_density=(0 if tier <= 2 else 1))
    # Subtle side leather piping
    sheet.vline(leg_fb, 0, leather[3], 0, 16)
    sheet.vline(leg_fb, 7, leather[3], 0, 16)
    leg_uvs = {"north": leg_fb, "south": leg_fb, "east": leg_fb, "west": leg_fb, "up": dark_cap, "down": dark_cap}

    boot_h = 5.0 if tier <= 2 else (6.0 if tier == 3 else 6.8)
    boot_fb = sheet.alloc_rect(8, 10)
    for ry in range(10):
        for rx in range(8):
            c = leather[0 if ry == 0 else (1 if ry in (1, 5) else (4 if ry == 9 else 2))]
            if tier >= 3 and rx in (3, 4) and 1 <= ry <= 8:
                c = RAMP_CAT_STEEL[0 if ry <= 2 else (1 if ry <= 5 else 2)]
            elif rx in (0, 7):
                c = RAMP_CAT_DARK_LEATHER[4]
            sheet.set_px(boot_fb, rx, ry, c)
    if tier >= 3:
        sheet.hline(boot_fb, 2, leather[3])
        sheet.hline(boot_fb, 6, leather[3])
        sheet.set_px(boot_fb, 1, 2, RAMP_CAT_STEEL[1])
        sheet.set_px(boot_fb, 6, 6, RAMP_CAT_STEEL[1])
    boot_uvs = {"north": boot_fb, "south": boot_fb, "east": boot_fb, "west": boot_fb, "up": dark_cap, "down": dark_cap}

    left_leg_cubes = [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.44)]
    right_leg_cubes = [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.44)]
    if tier >= 3:
        # 3D articulated ribbed Cat-School knee guards
        knee_uvs = {"north": bracer_fb, "south": dark_cap, "east": bracer_fb, "west": bracer_fb, "up": bracer_fb, "down": dark_cap}
        left_leg_cubes.append(make_geo_cube([-0.1, 5.4, -2.55], [4.2, 2.3, 1.3], knee_uvs, inflate=0.22))
        right_leg_cubes.append(make_geo_cube([-4.1, 5.4, -2.55], [4.2, 2.3, 1.3], knee_uvs, inflate=0.22))

    left_boot_cubes = [make_geo_cube([0, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.70)]
    right_boot_cubes = [make_geo_cube([-4, 0, -2], [4, boot_h, 4], boot_uvs, inflate=0.70)]

    # Clean open-front 3D hood + rear folded tail (bulky brow overhang removed)
    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.58),
        make_geo_cube([-3.0, 28.6, 3.8], [6.0, 3.2, 3.0], tail_uvs, inflate=0.22),
    ]

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
        ] + body_extras},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_leg_cubes},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_leg_cubes},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


def make_azure_icons(is_paragon: bool):
    """Creates 4 sculpted 16x16 dark-outlined icons for Late T1 (Arcane Duelist) & Late T2 (Arcane Blade Paragon)."""
    # 1. Sculpted hooded cowl icon w/ pointed crown, gold brow trim & royal-purple inner cowl lining
    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    hood_rows = {
        2: (6, 10), 3: (4, 12), 4: (3, 13), 5: (3, 13),
        6: (2, 14), 7: (2, 14), 8: (2, 14), 9: (2, 14), 10: (2, 14),
        11: (3, 13), 12: (3, 13), 13: (5, 11),
    }
    for y, (x0, x1) in hood_rows.items():
        for x in range(x0, x1):
            in_face = (
                (y == 6 and 6 <= x <= 9)
                or (7 <= y <= 10 and 5 <= x <= 10)
                or (y == 11 and 6 <= x <= 9)
            )
            if in_face:
                pset(helm, x, y, (10, 8, 18, 255))
            elif y == 2:
                pset(helm, x, y, RAMP_ARCANE_GOLD[0 if is_paragon else 2] if is_paragon else RAMP_AZURE_OBSIDIAN[1])
            elif y == 3:
                pset(helm, x, y, RAMP_ARCANE_GOLD[0 if 6 <= x <= 9 else 1])
            elif y == 4 and 5 <= x <= 10:
                pset(helm, x, y, RAMP_ARCANE_GOLD[1 if x in (5, 10) else 2])
            elif (y == 10 and x in (4, 11)) or (y == 11 and x in (4, 5, 10, 11)):
                pset(helm, x, y, C_AZURE_GLOW_HI if (is_paragon and x in (4, 11)) else RAMP_AZURE_CYAN[0 if is_paragon else 1])
            elif y == 12 and 4 <= x <= 11:
                pset(helm, x, y, RAMP_AZURE_CYAN[1 if is_paragon else 2] if x in (4, 5, 10, 11) else RAMP_AZURE_OBSIDIAN[2])
            elif y == 13:
                pset(helm, x, y, RAMP_ARCANE_GOLD[2] if x in (5, 10) else RAMP_AZURE_CYAN[2 if is_paragon else 3])
            else:
                pset(helm, x, y, ramp_shade(RAMP_AZURE_OBSIDIAN, (x - 2) / 11.0, (y - 2) / 11.0))
    # Center amethyst brow crystal (brighter crest on T2 Paragon)
    pset(helm, 7, 3, C_AZURE_GLOW_CORE)
    pset(helm, 8, 3, C_AZURE_GLOW_HI)
    pset(helm, 7, 4, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1])
    pset(helm, 8, 4, C_AZURE_GLOW_CORE if is_paragon else RAMP_AZURE_CYAN[2])
    if is_paragon:
        pset(helm, 7, 2, RAMP_ARCANE_GOLD[0])
        pset(helm, 8, 2, RAMP_ARCANE_GOLD[0])
    helm = apply_dark_outline(helm)

    # 2. Tapered heroic cuirass icon w/ broad pauldrons, white lapels, leather straps & gold belt
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    chest_rows = {
        2: (1, 15), 3: (1, 15), 4: (1, 15), 5: (1, 15), 6: (1, 15),
        7: (3, 13), 8: (3, 13), 9: (3, 13), 10: (3, 13), 11: (3, 13),
        12: (4, 12), 13: (4, 12),
    }
    for y, (x0, x1) in chest_rows.items():
        for x in range(x0, x1):
            if y == 2 and 6 <= x <= 9:
                continue
            if y == 3 and x in (7, 8):
                continue
            is_pauldron = x in (1, 2, 3, 12, 13, 14) and y <= 6
            if is_pauldron:
                if y == 2:
                    pset(chest, x, y, RAMP_AZURE_WHITE[0 if x in (2, 13) else 1])
                elif y == 5:
                    pset(chest, x, y, RAMP_ARCANE_GOLD[0 if is_paragon else 1])
                elif y == 6:
                    pset(chest, x, y, RAMP_AZURE_OBSIDIAN[4])
                elif is_paragon and x in (2, 13) and y == 4:
                    pset(chest, x, y, C_AZURE_GLOW_HI)
                else:
                    pset(chest, x, y, ramp_shade(RAMP_AZURE_OBSIDIAN, (x - 1) / 13.0, (y - 2) / 5.0))
            elif y in (6, 9, 11):
                pset(chest, x, y, RAMP_AZURE_LEATHER[1 if (x in (5, 10) or y == 11) else 2])
            elif x in (5, 10) and 3 <= y <= 10:
                pset(chest, x, y, RAMP_AZURE_WHITE[0 if y < 7 else 1])
            elif x in (6, 9) and is_paragon and 4 <= y <= 10:
                pset(chest, x, y, RAMP_AZURE_CYAN[1])
            elif y == 13:
                pset(chest, x, y, RAMP_AZURE_CYAN[2 if is_paragon else 3] if 5 <= x <= 10 else RAMP_AZURE_OBSIDIAN[4])
            elif y == 12 and x in (7, 8):
                pset(chest, x, y, RAMP_AZURE_WHITE[1])
            else:
                pset(chest, x, y, ramp_shade(RAMP_AZURE_OBSIDIAN, (x - 3) / 9.0, (y - 2) / 11.0))
    for sy in (6, 9):
        pset(chest, 5, sy, RAMP_ARCANE_GOLD[0])
        pset(chest, 10, sy, RAMP_ARCANE_GOLD[1])
    pset(chest, 7, 4, C_AZURE_GLOW_CORE if is_paragon else C_AZURE_GLOW_HI)
    pset(chest, 8, 4, C_AZURE_GLOW_HI if is_paragon else RAMP_AZURE_CYAN[1])
    if is_paragon:
        pset(chest, 7, 7, C_AZURE_GLOW_HI)
        pset(chest, 8, 7, C_AZURE_GLOW_CORE)
    pset(chest, 7, 11, RAMP_ARCANE_GOLD[0])
    pset(chest, 8, 11, C_AZURE_GLOW_HI if is_paragon else RAMP_ARCANE_GOLD[1])
    chest = apply_dark_outline(chest)

    # 3. Rounded-waist leggings icon w/ thigh straps, sculpted kneecaps, calf straps & gold cuffs
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 14):
        if y == 2:
            xs = range(4, 12)
        elif y <= 6:
            xs = range(3, 13)
        elif y <= 12:
            xs = [3, 4, 5, 6, 9, 10, 11, 12]
        else:
            xs = [4, 5, 10, 11]
        for x in xs:
            if y <= 3:
                if y == 2 and x in (7, 8):
                    pset(legs, x, y, RAMP_ARCANE_GOLD[0])
                else:
                    pset(legs, x, y, RAMP_AZURE_LEATHER[1 if y == 2 else 3])
            elif y == 5:
                if x in (4, 11):
                    pset(legs, x, y, RAMP_ARCANE_GOLD[0])
                else:
                    pset(legs, x, y, RAMP_AZURE_LEATHER[1 if x in (5, 10) else 2])
            elif y == 4 and x in (4, 5, 10, 11):
                pset(legs, x, y, RAMP_AZURE_WHITE[1 if is_paragon else 2])
            elif y in (8, 9) and x in (4, 5, 10, 11):
                pset(legs, x, y, RAMP_AZURE_WHITE[0 if (y == 8 and x in (4, 11)) else 1])
            elif y == 11:
                pset(legs, x, y, RAMP_AZURE_LEATHER[1 if x in (4, 11) else 2])
            elif y == 13:
                pset(legs, x, y, RAMP_ARCANE_GOLD[1 if is_paragon else 2])
            else:
                pset(legs, x, y, ramp_shade(RAMP_AZURE_OBSIDIAN, (x - 3) / 9.0, (y - 2) / 11.0))
    if is_paragon:
        pset(legs, 4, 8, C_AZURE_GLOW_CORE)
        pset(legs, 11, 8, C_AZURE_GLOW_CORE)
        pset(legs, 5, 8, C_AZURE_GLOW_HI)
        pset(legs, 10, 8, C_AZURE_GLOW_HI)
    legs = apply_dark_outline(legs)

    # 4. Flared L-shaped Minecraft sabaton boots w/ gold cuff, white shin ridge, leather strap & purple crystal
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    boot_rows = {
        4: ((3, 7), (9, 13)),
        5: ((3, 7), (9, 13)),
        6: ((3, 7), (9, 13)),
        7: ((3, 7), (9, 13)),
        8: ((2, 7), (9, 14)),
        9: ((1, 7), (9, 15)),
        10: ((1, 7), (9, 15)),
        11: ((1, 7), (9, 15)),
        12: ((2, 7), (9, 14)),
    }
    for y, spans in boot_rows.items():
        for side_i, (x0, x1) in enumerate(spans):
            shin_x = 5 if side_i == 0 else 10
            toe_x = 2 if side_i == 0 else 13
            for x in range(x0, x1):
                if y == 4:
                    pset(boots, x, y, RAMP_ARCANE_GOLD[0 if (is_paragon or x == shin_x) else 1])
                elif y == 12:
                    pset(boots, x, y, RAMP_AZURE_OBSIDIAN[4])
                elif y == 9:
                    pset(boots, x, y, RAMP_ARCANE_GOLD[0] if x == shin_x else RAMP_AZURE_LEATHER[1 if x in (shin_x - 1, shin_x + 1) else 2])
                elif x == shin_x and y <= 10:
                    pset(boots, x, y, RAMP_AZURE_WHITE[0 if y <= 8 else 1])
                elif y in (10, 11) and x in (toe_x, toe_x + (1 if side_i == 0 else -1)):
                    pset(boots, x, y, RAMP_AZURE_WHITE[0 if y == 10 else 1])
                else:
                    pset(boots, x, y, ramp_shade(RAMP_AZURE_OBSIDIAN, (x - x0) / max(1.0, x1 - x0 - 1), (y - 4) / 8.0))
        # Glowing amethyst shin crystal (taller on T2 Paragon)
        pset(boots, 5, 5, C_AZURE_GLOW_CORE if is_paragon else C_AZURE_GLOW_HI)
        pset(boots, 10, 5, C_AZURE_GLOW_CORE if is_paragon else C_AZURE_GLOW_HI)
        if is_paragon:
            pset(boots, 5, 6, C_AZURE_GLOW_HI)
            pset(boots, 10, 6, C_AZURE_GLOW_HI)
    boots = apply_dark_outline(boots)

    return {"helmet": helm, "chestplate": chest, "leggings": legs, "boots": boots}


def make_vanguard_icons(tier: int):
    """Creates 4 sculpted 16x16 dark-outlined icons for Mid T1-T3 (Crimson Vanguard — Battle Mage hybrid)."""
    # 1. Sculpted dark obsidian battlemage hood cowl w/ silver diadem, violet gem & vermilion corners (+ T3 crest)
    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    hood_rows = {
        2: (6, 10), 3: (4, 12), 4: (3, 13), 5: (3, 13),
        6: (2, 14), 7: (2, 14), 8: (2, 14), 9: (2, 14), 10: (2, 14),
        11: (3, 13), 12: (3, 13), 13: (5, 11),
    }
    for y, (x0, x1) in hood_rows.items():
        for x in range(x0, x1):
            in_face = (
                (y == 6 and 6 <= x <= 9)
                or (7 <= y <= 10 and 5 <= x <= 10)
                or (y == 11 and 6 <= x <= 9)
            )
            if in_face:
                pset(helm, x, y, (12, 10, 20, 255))
            elif y == 2:
                pset(helm, x, y, RAMP_VG_SILVER[1 if tier >= 2 else 2])
            elif y == 3:
                pset(helm, x, y, RAMP_VG_SILVER[0 if 6 <= x <= 9 else 1])
            elif y == 4 and 5 <= x <= 10:
                pset(helm, x, y, RAMP_VG_SILVER[1 if x in (5, 10) else 2])
            elif (y == 10 and x in (4, 11)) or (y == 11 and x in (4, 5, 10, 11)):
                pset(helm, x, y, RAMP_VG_SCARLET[1 if y == 10 else 2])
            elif y == 12 and 4 <= x <= 11:
                pset(helm, x, y, RAMP_VG_SCARLET[2] if x in (4, 5, 10, 11) else RAMP_VG_OBSIDIAN[2])
            elif y == 13:
                pset(helm, x, y, RAMP_VG_SCARLET[3] if 5 <= x <= 10 else RAMP_VG_OBSIDIAN[4])
            else:
                pset(helm, x, y, ramp_shade(RAMP_VG_OBSIDIAN, (x - 2) / 11.0, (y - 2) / 11.0))
    pset(helm, 7, 3, RAMP_AZURE_CYAN[0])
    pset(helm, 8, 3, RAMP_AZURE_CYAN[1])
    if tier >= 2:
        pset(helm, 7, 4, RAMP_AZURE_CYAN[1])
        pset(helm, 8, 4, RAMP_VG_SILVER[0])
    if tier == 3:
        for y in (1, 2):
            pset(helm, 7, y, RAMP_VG_SCARLET[0 if y == 1 else 1])
            pset(helm, 8, y, RAMP_VG_SCARLET[1 if y == 1 else 2])
    helm = apply_dark_outline(helm)

    # 2. Tapered gunmetal & silver cuirass w/ diagonal vermilion scarf & violet crystal (+ pauldrons on T2-T3)
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    chest_rows = {
        2: (2, 14) if tier == 1 else (1, 15),
        3: (2, 14) if tier == 1 else (1, 15),
        4: (2, 14) if tier == 1 else (1, 15),
        5: (3, 13) if tier == 1 else (1, 15),
        6: (3, 13) if tier == 1 else (1, 15),
        7: (3, 13), 8: (3, 13), 9: (3, 13), 10: (3, 13), 11: (3, 13),
        12: (4, 12), 13: (4, 12),
    }
    for y, (x0, x1) in chest_rows.items():
        for x in range(x0, x1):
            if y == 2 and 6 <= x <= 9:
                continue
            if y == 3 and x in (7, 8):
                continue
            is_pauldron = (x < 4 or x > 11) and y <= (4 if tier == 1 else 6)
            if is_pauldron:
                if tier == 3 and y == 6:
                    pset(chest, x, y, RAMP_VG_SCARLET[2])
                elif y in (2, 4):
                    pset(chest, x, y, RAMP_VG_SILVER[0])
                elif y == 6:
                    pset(chest, x, y, RAMP_VG_SILVER[2])
                else:
                    pset(chest, x, y, RAMP_VG_SILVER[1])
            elif x in (4, 11) or y in (3, 12) or (y == 13 and x in (4, 11)):
                pset(chest, x, y, RAMP_VG_SILVER[1 if y < 8 else 2])
            elif y == 13:
                pset(chest, x, y, RAMP_AZURE_CYAN[2] if 5 <= x <= 10 else RAMP_VG_SILVER[2])
            else:
                pset(chest, x, y, ramp_shade(RAMP_VG_GUNMETAL, (x - 4) / 7.0, (y - 3) / 10.0))
    for i in range(0, 8):
        x = 4 + i
        y = 3 + i
        if y <= 11:
            pset(chest, x, y, RAMP_VG_SCARLET[0 if i < 3 else 1])
            if x + 1 <= 11:
                pset(chest, x + 1, y, RAMP_VG_SCARLET[2])
    pset(chest, 7, 5, RAMP_AZURE_CYAN[0])
    pset(chest, 8, 5, RAMP_AZURE_CYAN[1])
    pset(chest, 7, 11, RAMP_AZURE_CYAN[1])
    pset(chest, 8, 11, RAMP_VG_SILVER[1])
    chest = apply_dark_outline(chest)

    # 3. Rounded-waist obsidian trousers w/ silver waistband & twin silver thigh straps
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 14):
        if y == 2:
            xs = range(4, 12)
        elif y <= 6:
            xs = range(3, 13)
        elif y <= 12:
            xs = [3, 4, 5, 6, 9, 10, 11, 12]
        else:
            xs = [4, 5, 10, 11]
        for x in xs:
            if y == 2:
                pset(legs, x, y, RAMP_VG_SILVER[0 if x in (7, 8) else 1])
            elif y in (6, 10):
                pset(legs, x, y, RAMP_VG_SILVER[0 if x in (4, 11) else 2])
            elif y == 13:
                pset(legs, x, y, RAMP_VG_SILVER[2])
            else:
                pset(legs, x, y, ramp_shade(RAMP_VG_OBSIDIAN, (x - 3) / 9.0, (y - 2) / 11.0))
    legs = apply_dark_outline(legs)

    # 4. Flared L-shaped sabaton boots w/ silver filigree lattice, toe cap & painted violet focus gem
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    top_y = 5 if tier == 1 else 4
    boot_rows = {
        4: ((3, 7), (9, 13)),
        5: ((3, 7), (9, 13)),
        6: ((3, 7), (9, 13)),
        7: ((3, 7), (9, 13)),
        8: ((2, 7), (9, 14)),
        9: ((1, 7), (9, 15)),
        10: ((1, 7), (9, 15)),
        11: ((1, 7), (9, 15)),
        12: ((2, 7), (9, 14)),
    }
    for y in range(top_y, 13):
        for side_i, (x0, x1) in enumerate(boot_rows[y]):
            shin_x = 5 if side_i == 0 else 10
            toe_x = 2 if side_i == 0 else 13
            for x in range(x0, x1):
                if y == top_y:
                    pset(boots, x, y, RAMP_VG_SILVER[0 if x == shin_x else 1])
                elif y == 12:
                    pset(boots, x, y, RAMP_VG_OBSIDIAN[4])
                elif y in (10, 11) and x in (toe_x, toe_x + (1 if side_i == 0 else -1)):
                    pset(boots, x, y, RAMP_VG_SILVER[0 if y == 10 else 1])
                elif (x + y) % 3 == 0:
                    pset(boots, x, y, RAMP_VG_SILVER[1])
                else:
                    pset(boots, x, y, ramp_shade(RAMP_VG_GUNMETAL, (x - x0) / max(1.0, x1 - x0 - 1), (y - top_y) / 8.0))
        pset(boots, 5, top_y + 2, RAMP_AZURE_CYAN[0])
        pset(boots, 10, top_y + 2, RAMP_AZURE_CYAN[0])
    boots = apply_dark_outline(boots)

    return {"helmet": helm, "chestplate": chest, "leggings": legs, "boots": boots}


def make_lynx_icons(tier: int):
    """Creates 4 sculpted 16x16 dark-outlined icons for each Battle Mage armor tier."""
    if tier in (1, 2, 3):
        return make_vanguard_icons(tier)
    if tier == 4:
        return make_azure_icons(is_paragon=False)
    if tier == 5:
        return make_azure_icons(is_paragon=True)

    navy = RAMP_CAT_NAVY if tier <= 3 else RAMP_CAT_NAVY_DEEP
    leather = RAMP_CAT_LEATHER if tier in (1, 4, 5) else RAMP_CAT_DARK_LEATHER
    trim = RAMP_CAT_FUR if tier == 4 else (RAMP_CAT_OCHRE if tier == 5 else (RAMP_CAT_STEEL if tier == 3 else leather))
    glow = tier >= 4

    # 1. Hood helmet icon (all 5 tiers)
    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(3, 13):
        x0 = 4 if y == 3 else (3 if y <= 5 else (2 if y <= 9 else 3))
        x1 = 12 if y == 3 else (13 if y <= 5 else (14 if y <= 9 else 13))
        for x in range(x0, x1):
            if 6 <= y <= 11 and 5 <= x <= 10:
                pset(helm, x, y, (14, 14, 20, 255))
            elif y in (11, 12) and 4 <= x <= 11 and tier == 5:
                pset(helm, x, y, RAMP_CAT_OCHRE[1 if x in (5, 10) else 2])
            elif y in (4, 5) and 5 <= x <= 10 and tier == 4:
                pset(helm, x, y, RAMP_CAT_FUR[0 if y == 4 else 2])
            else:
                pset(helm, x, y, ramp_shade(navy, (x - 2) / 11.0, (y - 3) / 9.0))
    pset(helm, 5, 4, trim[0])
    pset(helm, 10, 4, trim[1])
    if tier >= 3:
        for sx in (3, 12):
            pset(helm, sx, 7, RAMP_CAT_STEEL[1])
    if glow:
        pset(helm, 7, 4, C_LYNX_GLOW_CORE)
        pset(helm, 8, 4, C_LYNX_GLOW_HI)
    helm = apply_dark_outline(helm)

    # 2. Chestplate icon (SLEEVELESS vest w/ small white shoulder caps on T1!)
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 14):
        for x in range(2, 14):
            if tier == 1:
                if (x < 4 or x > 11) and y > 4:
                    continue
                if x in (2, 3, 12, 13) and y in (2, 3, 4):
                    pset(chest, x, y, RAMP_CAT_LINEN[1 if y < 4 else 3])
                    continue
            else:
                if (x < 4 or x > 11) and y > 7:
                    continue
            if y == 2 and 6 <= x <= 9:
                continue
            if y == 3 and x in (6, 9):
                pset(chest, x, y, trim[1])
            elif (x in (2, 3, 12, 13)) and y <= 7:
                if tier == 2:
                    pset(chest, x, y, RAMP_CAT_QUILT[1 if y < 5 else 3])
                elif tier >= 4 and y in (6, 7):
                    pset(chest, x, y, RAMP_CAT_FUR[1 if y == 6 else 2])
                elif tier >= 4 and y in (2, 3):
                    pset(chest, x, y, navy[1])
                else:
                    pset(chest, x, y, RAMP_CAT_CHAIN[(x + y) % 3])
            else:
                pset(chest, x, y, ramp_shade(navy, (x - 2) / 11.0, (y - 2) / 11.0))
    for i in range(4, 12):
        pset(chest, i - 1, i, leather[1])
    pset(chest, 7, 5, C_LYNX_GLOW_CORE if glow else RAMP_CAT_STEEL[0])
    pset(chest, 8, 5, C_LYNX_GLOW_HI if glow else RAMP_CAT_STEEL[2])
    for x in range(4, 12):
        pset(chest, x, 11, leather[2])
    pset(chest, 4, 12, RAMP_CAT_POUCH[1])
    pset(chest, 5, 12, RAMP_CAT_POUCH[2])
    chest = apply_dark_outline(chest)

    # 3. Leggings icon
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 14):
        for x in range(3, 13):
            if y >= 7 and x in (7, 8):
                continue
            if y <= 3:
                pset(legs, x, y, leather[1 if y == 2 else 3])
            elif y in (8, 9) and tier >= 3:
                pset(legs, x, y, leather[1] if y == 8 else RAMP_CAT_STEEL[1 if x in (4, 11) else 2])
            else:
                pset(legs, x, y, ramp_shade(navy, (x - 3) / 9.0, (y - 2) / 11.0))
    if tier >= 4:
        pset(legs, 3, 5, trim[1])
        pset(legs, 12, 5, trim[1])
    legs = apply_dark_outline(legs)

    # 4. Boots icon
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    top_y = 6 if tier <= 2 else 4
    for side_x in (2, 9):
        for y in range(top_y, 13):
            for x in range(side_x, side_x + 5):
                if y < 10 and (x == side_x or x == side_x + 4) and tier <= 2:
                    continue
                if y == top_y:
                    pset(boots, x, y, (RAMP_CAT_STEEL if tier >= 4 else leather)[0])
                elif y == 12:
                    pset(boots, x, y, RAMP_CAT_DARK_LEATHER[4])
                else:
                    pset(boots, x, y, ramp_shade(leather, (x - side_x) / 4.0, (y - top_y) / 9.0))
        if tier >= 3:
            for y in range(top_y + 1, 11):
                pset(boots, side_x + 2, y, RAMP_CAT_STEEL[1 if y < 8 else 2])
    boots = apply_dark_outline(boots)

    return {"helmet": helm, "chestplate": chest, "leggings": legs, "boots": boots}


def main():
    sets = [
        ("lynx_t1", 1, False),
        ("lynx_t2", 2, False),
        ("lynx_t3", 3, False),
        ("mastercrafted_lynx", 4, True),
        ("grandmaster_lynx", 5, True),
    ]

    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels/armor"
    item_tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    item_model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    for d in (geo_dir, tex_dir, bb_dir, item_tex_dir, item_model_dir, SCRATCH_DIR):
        d.mkdir(parents=True, exist_ok=True)

    row_h = 440
    preview = Image.new("RGBA", (1320, row_h * len(sets)), (18, 22, 30, 255))
    draw = ImageDraw.Draw(preview)

    for idx, (name, tier, has_em) in enumerate(sets):
        bones, sheet = build_lynx_tier_model(tier)
        geo_obj = to_geckolib_json(bones)
        validate_geo(geo_obj, name)

        geo_path = geo_dir / f"{name}.geo.json"
        geo_path.write_text(json.dumps(geo_obj, indent=2), encoding="utf-8")

        tex_128 = sheet.base.resize((128, 128), Image.Resampling.NEAREST)
        em_128 = sheet.emissive.resize((128, 128), Image.Resampling.NEAREST)
        tex_128.save(tex_dir / f"{name}.png", "PNG")
        if has_em:
            em_128.save(tex_dir / f"{name}_e.png", "PNG")

        bb_obj = to_bbmodel_json(name, bones, tex_128)
        (bb_dir / f"{name}.bbmodel").write_text(json.dumps(bb_obj, indent=2), encoding="utf-8")

        icons = make_lynx_icons(tier)
        for slot, ic in icons.items():
            ic.save(item_tex_dir / f"{name}_{slot}.png", "PNG")
            model_json = {
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"swampwanderer:item/{name}_{slot}"},
            }
            (item_model_dir / f"{name}_{slot}.json").write_text(json.dumps(model_json, indent=2), encoding="utf-8")

        y_off = idx * row_h
        role_note = (
            f", CRIMSON VANGUARD {tier}" if tier in (1, 2, 3)
            else (", ARCANE DUELIST" if tier == 4 else ", ARCANE PARAGON")
        )
        draw.text((22, y_off + 8), f"T{tier}: {name} ({'glow _e' if has_em else 'no glow'}{role_note})", fill=(224, 232, 244, 255))
        for col_i, (yaw, pitch) in enumerate(((155, 8), (180, 2), (25, 8))):
            r_img = render_model_preview(bones, tex_128, em_128 if has_em else Image.new("RGBA", (128, 128), C_TRANSPARENT), yaw, pitch, out_w=290, out_h=400)
            preview.alpha_composite(r_img, (20 + col_i * 295, y_off + 28))

        preview.alpha_composite(tex_128.resize((160, 160), Image.Resampling.NEAREST), (925, y_off + 36))
        em_bg = Image.new("RGBA", (160, 160), (10, 14, 20, 255))
        if has_em:
            em_bg.alpha_composite(em_128.resize((160, 160), Image.Resampling.NEAREST))
        preview.alpha_composite(em_bg, (1105, y_off + 36))
        draw.text((925, y_off + 202), "128x128 (high-res 64x64 x2)", fill=(180, 194, 210, 255))
        draw.text((1105, y_off + 202), "emissive _e" if has_em else "(no glow)", fill=(180, 194, 210, 255))

        for ii, slot in enumerate(("helmet", "chestplate", "leggings", "boots")):
            ic_big = icons[slot].resize((64, 64), Image.Resampling.NEAREST)
            preview.alpha_composite(ic_big, (925 + ii * 80, y_off + 240))
        draw.text((925, y_off + 314), "16x16 icons (hood / brigandine / legs / boots)", fill=(180, 194, 210, 255))

        assert not geo_path.read_bytes().startswith(b"\xef\xbb\xbf")
        assert Image.open(tex_dir / f"{name}.png").size == (128, 128)
        print(f"OK {name}: high-res 128x128 geo/tex, bbmodel 5.0, 4x 16x16 icons")

    preview.convert("RGB").save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
