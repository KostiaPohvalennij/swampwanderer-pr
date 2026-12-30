#!/usr/bin/env python3
"""
Native 128x128 (uniform ~2.0 px/unit, inflate=0.0) GeckoLib armor generator
for the 5-tier Battle Mage "Lynx" (Witcher 3 School of the Cat / Feline Gear) line:
  - lynx_t1            (Standard Feline: sleeveless navy doublet, white linen collar/cuffs, leather bracers, hood; NO _e.png)
  - lynx_t2            (Enhanced Feline: quilted sleeves, high 3D collar, studded doublet, dark leather hood trim; NO _e.png)
  - lynx_t3            (Superior Feline: chainmail sleeves w/ crimson ties, dense studs, steel trim, 3D knee guards; NO _e.png)
  - mastercrafted_lynx (Mastercrafted Feline: beige fur collar/hood trim/elbow cuffs, stitched pauldrons, subtle _e.png)
  - grandmaster_lynx   (Grandmaster Feline: golden-ochre hood lining/V-collar, strapped pauldrons, knee guards, subtle _e.png)

Reuses scripts/mage_armor_128_lib.py without modifying it.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import (
    C_TRANSPARENT,
    ROOT,
    TextureSheet128,
    make_geo_cube_128,
    make_standard_armor_bones,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo_and_density,
)

PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\battlemage_lynx_128_preview.png"
)

# 5-stop Witcher 3 School of the Cat palettes (hi2 -> hi1 -> mid -> sh1 -> sh2)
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

# Subtle arcane-gold / pale-cyan emissive accents (Late T1 & Late T2 only)
C_LYNX_GLOW_CORE = (250, 242, 210, 255)
C_LYNX_GLOW_HI = (176, 218, 248, 255)
C_LYNX_RIM_1 = (66, 98, 134, 255)
C_LYNX_RIM_2 = (36, 54, 82, 255)

TIER_CONFIGS = [
    ("lynx_t1", 1, False),
    ("lynx_t2", 2, False),
    ("lynx_t3", 3, False),
    ("mastercrafted_lynx", 4, True),
    ("grandmaster_lynx", 5, True),
]


def _hash2(x: int, y: int, seed: int = 0) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def paint_brigandine_128(
    sheet: TextureSheet128,
    rect,
    ramp,
    stud_density: int = 0,
    quilted: bool = False,
    seed: int = 11,
):
    """Native 128x128 brigandine/navy leather with subtle weave, folds, edge AO & crisp studs."""
    _, _, w, h = rect
    cx_mid = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            cx = abs(rx - cx_mid) / max(1.0, cx_mid)
            grain = (_hash2(rx, ry, seed) % 100)
            if ry == 0 or ry == h - 1 or rx == 0 or rx == w - 1:
                idx = 4
            elif cx > 0.80:
                idx = 3
            elif ry <= 2 or (cx < 0.36 and v < 0.45):
                idx = 1
            else:
                idx = 2
            # Subtle fabric/grain variation so every 2x2 block is natively textured without speckles
            if grain < 10 and idx < 4:
                idx += 1
            elif grain > 93 and idx > 0:
                idx -= 1
            if quilted:
                d1 = (rx + ry) % 6
                d2 = (rx - ry) % 6
                if d1 == 0 or d2 == 0:
                    idx = min(4, idx + 1)
                elif d1 == 3 and d2 == 3:
                    idx = max(0, idx - 1)
            elif rx % 6 == 0 and ry % 2 == 0 and idx < 4:
                idx += 1
            sheet.set_px(rect, rx, ry, ramp[idx])

    if stud_density > 0 and w >= 8 and h >= 8:
        # Subtle tarnished-steel rivets (Witcher brigandine read, never bright white starry dots)
        step_x = 5 if stud_density == 1 else 4
        step_y = 5 if stud_density == 1 else 4
        for ry in range(3, h - 3, step_y):
            off = (step_x // 2) if ((ry // step_y) % 2 == 1) else 0
            for rx in range(2 + off, w - 2, step_x):
                stud_col = RAMP_CAT_STEEL[2 if (ry < h // 2 and stud_density >= 2) else 3]
                sheet.set_px(rect, rx, ry, stud_col)
                if ry + 1 < h - 1:
                    sheet.set_px(rect, rx, ry + 1, ramp[4])


def paint_chainmail_128(sheet: TextureSheet128, rect, seed: int = 23):
    """Crisp interlocking steel mail rings at native 128x128 density."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            pat = (rx + ry * 2) % 4
            g = _hash2(rx, ry, seed) % 10
            if ry == 0 or ry == h - 1:
                c = RAMP_CAT_CHAIN[4] if pat in (1, 3) else RAMP_CAT_CHAIN[3]
            elif pat == 0:
                c = RAMP_CAT_CHAIN[0 if (ry < h // 2 and g > 2) else 1]
            elif pat == 2:
                c = RAMP_CAT_CHAIN[2 if g > 1 else 3]
            else:
                c = RAMP_CAT_CHAIN[4 if g < 7 else 3]
            sheet.set_px(rect, rx, ry, c)


def paint_leather_palm_128(sheet: TextureSheet128, rect, leather):
    """100% opaque sculpted leather glove palm with cuff bevel, grip crease & knuckle highlight."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if rx in (0, w - 1) or ry in (0, h - 1):
                c = leather[4]
            elif ry == 1 or ry == h - 2:
                c = leather[2] if (rx % 2 == 0) else leather[3]
            elif ry == h // 2:
                c = leather[4] if (2 <= rx <= w - 3) else leather[3]
            elif ry < h // 2:
                c = leather[1 if (2 <= rx <= w - 3) else 2]
            else:
                c = leather[2 if (rx % 3 != 0) else 3]
            # Thumb-pad specular accent
            if 1 <= rx <= 3 and 2 <= ry <= 4:
                c = leather[0 if (rx == 2 and ry == 3) else 1]
            sheet.set_px(rect, rx, ry, c)
    # Tiny stitched seam across palm edge
    for rx in range(2, w - 2, 2):
        sheet.set_px(rect, rx, h - 2, RAMP_CAT_DARK_LEATHER[4])


def paint_diag_bandolier(sheet: TextureSheet128, rect, leather, thickness: int = 3, buckle_at: float = 0.46):
    """Iconic diagonal Witcher sword-belt bandolier with stitched edges and steel buckle."""
    _, _, w, h = rect
    for ry in range(h):
        t = ry / max(1, h - 1)
        cx = int(round((w - 2) * (1.0 - t)))
        for off in range(-thickness // 2, thickness // 2 + 1):
            rx = cx + off
            if 0 <= rx < w:
                if off == -thickness // 2:
                    c = leather[4]
                elif off == thickness // 2:
                    c = leather[0 if (ry % 3 == 0) else 1]
                else:
                    c = leather[2 if (rx + ry) % 4 != 0 else 1]
                sheet.set_px(rect, rx, ry, c)
        if buckle_at > 0 and abs(t - buckle_at) < 0.065:
            for bx in range(max(0, cx - 2), min(w, cx + 3)):
                is_edge = bx in (cx - 2, cx + 2)
                sheet.set_px(rect, bx, ry, RAMP_CAT_STEEL[0 if is_edge else 2])
            if 0 <= cx < w:
                sheet.set_px(rect, cx, ry, leather[3])


def paint_hood_tail_128(sheet: TextureSheet128, rect, ramp, seed: int = 71):
    """Seamless navy hood tail cloth matching the main hood grain with NO dark border outline."""
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            grain = _hash2(rx, ry, seed) % 100
            if v < 0.28:
                idx = 2
            elif v < 0.72:
                idx = 2 if (rx % 5 != 0) else 3
            else:
                idx = 3
            # Gentle vertical fold shading, zero hard dark border seam where tail meets hood
            if rx % 6 == 0 and ry % 2 == 0 and idx < 4:
                idx += 1
            if grain < 10 and idx < 4:
                idx += 1
            elif grain > 93 and idx > 1:
                idx -= 1
            sheet.set_px(rect, rx, ry, ramp[idx])


def paint_hood_18x18(
    sheet: TextureSheet128,
    hn,
    hs,
    heast,
    hwest,
    hup,
    hdown,
    base_ramp,
    trim_ramp,
    tier: int,
):
    """18x18 multi-fold open-front Witcher hood with properly mirrored east/west front trim."""
    fur_trim = tier == 4
    ochre_lining = tier == 5
    glow = tier >= 4

    for r, sd in ((hs, 31), (hwest, 37), (hup, 41)):
        # Keep hood cloth clean & tailored (no noisy studs on hood)
        paint_brigandine_128(sheet, r, base_ramp, stud_density=0, quilted=(tier == 2), seed=sd)

    # Diagonal draped hood folds along west side (front is rx=0..1, back is rx=17) & top
    for i in range(2, 16):
        sheet.set_px(hwest, i, min(16, 2 + i // 2), base_ramp[1])
        sheet.set_px(hwest, i, min(17, 3 + i // 2), base_ramp[4])
        if tier >= 2 and i % 4 == 0:
            sheet.set_px(hwest, i, min(16, 8 + i // 3), base_ramp[3])
    for rx in (4, 13):
        for ry in range(1, 15):
            sheet.set_px(hup, rx, ry, base_ramp[1])
            sheet.set_px(hup, rx + (1 if rx < 9 else -1), ry, base_ramp[4])

    # Remove harsh dark borders along back edges (+Z) where hood meets the sloped tail
    for rx in range(18):
        sheet.set_px(hup, rx, 0, base_ramp[2 if (rx % 5 != 0) else 3])
        sheet.set_px(hs, rx, 0, base_ramp[2 if (rx % 5 != 0) else 3])
        sheet.set_px(hs, rx, 1, base_ramp[2 if (rx % 6 != 0) else 3])
    for ry in range(18):
        sheet.set_px(hwest, 17, ry, base_ramp[2 if (ry % 4 != 0) else 3])
        sheet.set_px(hwest, 16, ry, base_ramp[2 if (ry % 5 != 0) else 3])

    # Ground-truth GeckoLib front-edge UV orientation (verified from cryomancer_t1.png):
    #   up:   front (-Z) = ry=16..17 (bottom)
    #   west: front (-Z) = rx=0..1   (left)
    #   east: front (-Z) = rx=16..17 (right, mirrored from west)
    edge = RAMP_CAT_FUR if fur_trim else (RAMP_CAT_OCHRE if ochre_lining else trim_ramp)
    if fur_trim:
        for rx in range(18):
            sheet.set_px(hup, rx, 17, edge[0 if rx % 2 == 0 else 2])
            sheet.set_px(hup, rx, 16, edge[1 if rx % 3 != 0 else 3])
        sheet.hline(hup, 15, base_ramp[3])
        for ry in range(18):
            sheet.set_px(hwest, 0, ry, edge[0 if ry % 2 == 0 else 2])
            sheet.set_px(hwest, 1, ry, edge[1 if ry % 3 != 0 else 3])
    else:
        sheet.paint_beveled_trim(hup, edge, horizontal=True, pos=17)
        sheet.hline(hup, 16, edge[2])
        sheet.hline(hup, 15, base_ramp[3])
        sheet.paint_beveled_trim(hwest, edge, horizontal=False, pos=0)
        sheet.vline(hwest, 1, edge[2], 0, 18)

    # Back of hood stays pure seamless navy cloth (trim stays strictly at the front near the face)
    for ry in range(18):
        for rx in range(18):
            g = _hash2(rx, ry, 31) % 100
            idx = 2 if (ry < 13 and rx % 5 != 0) else 3
            if g < 10 and idx < 4:
                idx += 1
            elif g > 93 and idx > 1:
                idx -= 1
            sheet.set_px(hs, rx, ry, base_ramp[idx])

    # Wide-open transparent face window (ry=3..17, rx=2..15 transparent)
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.fill_face(hdown, C_TRANSPARENT)

    # Sculpted overhanging brow rim (ry=0..2)
    for ry in range(3):
        for rx in range(18):
            if ry == 0:
                c = edge[0 if 4 <= rx <= 13 else 1]
            elif ry == 1:
                c = edge[2] if rx in (0, 1, 16, 17) else base_ramp[1 if rx % 3 != 0 else 2]
            else:
                if rx in (0, 1, 16, 17):
                    c = base_ramp[2]
                elif rx in (2, 15):
                    c = edge[2]
                else:
                    c = base_ramp[3 if (rx % 4 == 0) else 4]
            sheet.set_px(hn, rx, ry, c)
    # Angled upper cowl bevel corners (ry=3..4)
    for ry in (3, 4):
        sheet.set_px(hn, 0, ry, base_ramp[2])
        sheet.set_px(hn, 1, ry, edge[2] if ry == 3 else base_ramp[4])
        sheet.set_px(hn, 16, ry, edge[2] if ry == 3 else base_ramp[4])
        sheet.set_px(hn, 17, ry, base_ramp[2])
    # Slim 1-2px side cheek flaps (ry=5..17) so player face is completely readable
    for ry in range(5, 18):
        c_outer = base_ramp[2] if ry >= 10 else edge[2]
        sheet.set_px(hn, 0, ry, c_outer)
        sheet.set_px(hn, 17, ry, c_outer)
        if ry in (5, 16, 17) or ochre_lining:
            if ochre_lining and ry >= 11:
                c_in = RAMP_CAT_OCHRE[0 if ry < 14 else (1 if ry < 16 else 3)]
            elif fur_trim and ry >= 15:
                c_in = RAMP_CAT_FUR[1 if ry == 16 else 3]
            else:
                c_in = base_ramp[3]
            sheet.set_px(hn, 1, ry, c_in)
            sheet.set_px(hn, 16, ry, c_in)
    # Extra inner ochre fold tucked at bottom corners on Grandmaster
    if ochre_lining:
        sheet.set_px(hn, 2, 16, RAMP_CAT_OCHRE[2])
        sheet.set_px(hn, 15, 16, RAMP_CAT_OCHRE[2])
        sheet.set_px(hn, 2, 17, RAMP_CAT_OCHRE[3])
        sheet.set_px(hn, 15, 17, RAMP_CAT_OCHRE[3])

    # Subtle restrained emissive runes on Mastercrafted & Grandmaster
    if glow:
        sheet.set_px(hn, 8, 0, C_LYNX_GLOW_HI, emissive=True)
        sheet.set_px(hn, 9, 0, C_LYNX_GLOW_CORE, emissive=True)
        sheet.set_px(hn, 8, 1, C_LYNX_GLOW_CORE, emissive=True)
        sheet.set_px(hn, 9, 1, C_LYNX_GLOW_HI, emissive=True)
        sheet.apply_rimlight(hn, ((8, 0), (9, 0), (8, 1), (9, 1)), C_LYNX_RIM_1, C_LYNX_RIM_2, (edge[0],))
        for ry in (5, 6, 7):
            sheet.set_px(hwest, 5, ry, C_LYNX_GLOW_CORE if ry == 6 else C_LYNX_GLOW_HI, emissive=True)

    # Mirror west horizontally into east so BOTH sides have front trim on -Z (never on +Z by the tail)
    for ry in range(18):
        for rx in range(18):
            col = sheet.get_px(hwest, rx, ry)
            is_e = sheet.is_em(hwest, rx, ry)
            sheet.set_px(heast, 17 - rx, ry, col, emissive=is_e)


def paint_doublet_18x25(
    sheet: TextureSheet128,
    fn,
    fs,
    fside,
    fup,
    navy,
    leather,
    tier: int,
):
    """Native 128x128 doublet front/back/sides with split seam, buckles, diagonal belt & tier collar."""
    glow = tier >= 4
    stud_d = 0 if tier == 1 else (1 if tier in (2, 3) else 2)
    paint_brigandine_128(sheet, fn, navy, stud_density=stud_d, seed=53)
    paint_brigandine_128(sheet, fs, navy, stud_density=(1 if tier >= 4 else 0), seed=59)
    paint_brigandine_128(sheet, fside, navy, stud_density=0, seed=61)
    paint_brigandine_128(sheet, fup, navy, stud_density=0, seed=67)

    # Central doublet split seam + 3 horizontal leather buckle straps
    for ry in range(4, 19):
        sheet.set_px(fn, 8, ry, navy[4])
        sheet.set_px(fn, 9, ry, navy[1])
    for sy in (6, 10, 14):
        for rx in range(5, 13):
            sheet.set_px(fn, rx, sy, leather[1 if sy == 6 else 2])
            sheet.set_px(fn, rx, sy + 1, leather[4])
        sheet.set_px(fn, 8, sy, RAMP_CAT_STEEL[0])
        sheet.set_px(fn, 9, sy, RAMP_CAT_STEEL[2])

    # Tier collar progression at top of chest front (rows 0..4)
    if tier == 1:
        # Open white linen shirt V-collar
        for ry in range(4):
            pad = ry
            for rx in range(5 + pad, 13 - pad):
                sheet.set_px(fn, rx, ry, RAMP_CAT_LINEN[0 if ry == 0 else (1 if rx % 2 == 0 else 2)])
    elif tier == 2:
        for ry in range(3):
            for rx in range(3, 15):
                sheet.set_px(fn, rx, ry, RAMP_CAT_QUILT[0 if ry == 0 else (2 if ry == 1 else 4)])
    elif tier == 3:
        for ry in range(3):
            for rx in range(3, 15):
                c = RAMP_CAT_STEEL[1 if rx % 2 == 0 else 2] if ry == 0 else RAMP_CAT_QUILT[2 if ry == 1 else 4]
                sheet.set_px(fn, rx, ry, c)
    elif tier == 4:
        # Fluffy beige fur V-collar framing medallion
        for ry in range(4):
            for rx in range(2 + ry // 2, 16 - ry // 2):
                tuft = (rx + ry) % 2 == 0
                sheet.set_px(fn, rx, ry, RAMP_CAT_FUR[0 if tuft and ry == 0 else (1 if tuft else 3)])
    else:
        # Grandmaster golden-ochre V-collar
        for ry in range(5):
            pad = ry
            for rx in range(2 + pad // 2, 16 - pad // 2):
                sheet.set_px(fn, rx, ry, RAMP_CAT_OCHRE[0 if ry == 0 else (1 if ry <= 2 else 3)])

    # Iconic diagonal leather sword-belt (both front and back)
    paint_diag_bandolier(sheet, fn, leather, thickness=3, buckle_at=0.45)
    paint_diag_bandolier(sheet, fs, leather, thickness=2, buckle_at=0.42)

    # Double studded waist belt along bottom rows (18..24)
    for rx in range(18):
        sheet.set_px(fn, rx, 18, leather[0])
        sheet.set_px(fn, rx, 19, leather[2])
        sheet.set_px(fn, rx, 20, leather[4])
        if tier >= 2:
            sheet.set_px(fn, rx, 21, RAMP_CAT_DARK_LEATHER[1 if rx % 2 else 2])
            sheet.set_px(fn, rx, 22, RAMP_CAT_DARK_LEATHER[4])
            if tier >= 4 and rx % 3 == 1:
                sheet.set_px(fn, rx, 21, RAMP_CAT_STEEL[1])
        if tier == 5:
            sheet.set_px(fn, rx, 23, navy[3])
            sheet.set_px(fn, rx, 24, RAMP_CAT_OCHRE[2 if rx % 2 == 0 else 3])
    # Main front belt buckle
    for rx in range(8, 11):
        sheet.set_px(fn, rx, 18, RAMP_CAT_STEEL[0])
        sheet.set_px(fn, rx, 19, RAMP_CAT_STEEL[2])
    sheet.set_px(fn, 9, 19, leather[3])
    # Continue belt onto sides & back
    for r in (fs, fside):
        sheet.hline(r, 18, leather[1])
        sheet.hline(r, 19, leather[2])
        sheet.hline(r, 20, leather[4])
        if tier >= 2:
            sheet.hline(r, 21, RAMP_CAT_DARK_LEATHER[2])
            sheet.hline(r, 22, RAMP_CAT_DARK_LEATHER[4])

    # Signature white Witcher tie-lace emblem on lower left hip (Mastercrafted & Grandmaster)
    if tier >= 4:
        sheet.set_px(fn, 14, 22, RAMP_CAT_LINEN[0])
        sheet.set_px(fn, 13, 23, RAMP_CAT_LINEN[1])
        sheet.set_px(fn, 15, 23, RAMP_CAT_LINEN[1])
        sheet.set_px(fn, 14, 24, RAMP_CAT_LINEN[2])

    # Subtle glowing glint around Cat medallion on Late T1/T2
    if glow:
        sheet.set_px(fn, 8, 6, C_LYNX_GLOW_CORE, emissive=True)
        sheet.set_px(fn, 9, 6, C_LYNX_GLOW_HI, emissive=True)
        sheet.apply_rimlight(fn, ((8, 6), (9, 6)), C_LYNX_RIM_1, C_LYNX_RIM_2, (RAMP_CAT_STEEL[0],))


def build_lynx_128(name: str, tier: int, has_emissive: bool):
    sheet = TextureSheet128()
    navy = RAMP_CAT_NAVY if tier <= 3 else RAMP_CAT_NAVY_DEEP
    leather = RAMP_CAT_LEATHER if tier in (1, 4, 5) else RAMP_CAT_DARK_LEATHER
    glow = has_emissive

    # === 1. HEAD: 3D open-front Witcher hood + seamless Shadowwalker tail (all 5 tiers) ===
    hn = sheet.alloc_rect(18, 18)
    heast = sheet.alloc_rect(18, 18)
    hwest = sheet.alloc_rect(18, 18)
    hs = sheet.alloc_rect(18, 18)
    hup = sheet.alloc_rect(18, 18)
    hdown = sheet.alloc_rect(18, 18)
    hood_trim = RAMP_CAT_DARK_LEATHER if tier == 2 else (RAMP_CAT_STEEL if tier == 3 else RAMP_CAT_LEATHER)
    paint_hood_18x18(sheet, hn, hs, heast, hwest, hup, hdown, navy, hood_trim, tier)
    hood_uvs = {"north": hn, "south": hs, "east": heast, "west": hwest, "up": hup, "down": hdown}

    tail_uvs = sheet.alloc_symmetric_box(18, 7, 9, share_caps=True, share_sides=True, share_back=False)
    for f, sd in (("north", 71), ("south", 73), ("east", 79), ("up", 83)):
        paint_hood_tail_128(sheet, tail_uvs[f], navy, seed=sd)

    head_cubes = [
        make_geo_cube_128([-4.58, 23.42, -4.58], [9.16, 9.16, 9.16], hood_uvs),
        make_geo_cube_128(
            [-4.56, 28.58, 2.43],
            [9.12, 3.7, 4.5],
            tail_uvs,
            rotation=[-22.0, 0.0, 0.0],
            pivot=[0.0, 29.0, 4.5],
        ),
    ]

    # === 2. BODY: doublet + 3D Cat medallion + crimson right-hip pouch + left utility pouch + T2-T5 collar ===
    body_uvs = sheet.alloc_symmetric_box(18, 25, 10, share_caps=True, share_sides=True, share_back=False)
    paint_doublet_18x25(
        sheet,
        body_uvs["north"],
        body_uvs["south"],
        body_uvs["east"],
        body_uvs["up"],
        navy,
        leather,
        tier,
    )
    body_cubes = [make_geo_cube_128([-4.52, 11.5, -2.52], [9.04, 12.6, 5.04], body_uvs)]

    # 3D sculpted Cat medallion badge on upper chest
    med_face = sheet.alloc_rect(4, 4)
    med_edge = sheet.alloc_rect(1, 4)
    med_cap = sheet.alloc_rect(4, 1)
    for ry in range(4):
        for rx in range(4):
            sheet.set_px(med_face, rx, ry, RAMP_CAT_STEEL[0 if (rx in (1, 2) and ry in (1, 2)) else (2 if (rx in (0, 3) and ry in (0, 3)) else 3)])
    sheet.fill_face(med_edge, RAMP_CAT_STEEL[3])
    sheet.fill_face(med_cap, RAMP_CAT_STEEL[1])
    if glow:
        sheet.set_px(med_face, 1, 1, C_LYNX_GLOW_CORE, emissive=True)
        sheet.set_px(med_face, 2, 1, C_LYNX_GLOW_HI, emissive=True)
        sheet.set_px(med_face, 1, 2, C_LYNX_GLOW_HI, emissive=True)
        sheet.set_px(med_face, 2, 2, C_LYNX_GLOW_CORE, emissive=True)
    med_uvs = {"north": med_face, "south": med_face, "east": med_edge, "west": med_edge, "up": med_cap, "down": med_cap}
    body_cubes.append(make_geo_cube_128([-0.9, 19.6, -2.9], [1.8, 1.8, 0.5], med_uvs))

    # 3D crimson leather pouch (right hip, ox >= -4.8)
    pouch_uvs = sheet.alloc_symmetric_box(5, 5, 4, share_caps=True, share_sides=True, share_back=True)
    sheet.shade_leather_panel(pouch_uvs["north"], RAMP_CAT_POUCH, stitched=False)
    sheet.hline(pouch_uvs["north"], 2, RAMP_CAT_POUCH[4])
    sheet.set_px(pouch_uvs["north"], 2, 2, RAMP_CAT_STEEL[0])
    sheet.shade_leather_panel(pouch_uvs["east"], RAMP_CAT_POUCH, stitched=False)
    sheet.shade_leather_panel(pouch_uvs["up"], RAMP_CAT_POUCH, stitched=False)
    body_cubes.append(make_geo_cube_128([-4.75, 11.6, -2.8], [2.6, 2.6, 1.8], pouch_uvs))

    # 3D brown leather utility/potion pouch (left hip, ox+sx <= 4.8)
    upouch_uvs = sheet.alloc_symmetric_box(5, 5, 3, share_caps=True, share_sides=True, share_back=True)
    sheet.shade_leather_panel(upouch_uvs["north"], leather, stitched=False)
    sheet.hline(upouch_uvs["north"], 2, leather[4])
    sheet.set_px(upouch_uvs["north"], 2, 2, RAMP_CAT_STEEL[1])
    sheet.shade_leather_panel(upouch_uvs["east"], leather, stitched=False)
    sheet.shade_leather_panel(upouch_uvs["up"], leather, stitched=False)
    body_cubes.append(make_geo_cube_128([2.2, 11.7, -2.7], [2.4, 2.4, 1.7], upouch_uvs))

    # T2-T5 raised 3D high collar ring (strictly Y >= 22.6)
    if tier >= 2:
        col_uvs = sheet.alloc_symmetric_box(18, 3, 10, share_caps=True, share_sides=True, share_back=True)
        if tier == 4:
            sheet.shade_fur_panel(col_uvs["north"], RAMP_CAT_FUR, direction="down")
            sheet.shade_fur_panel(col_uvs["east"], RAMP_CAT_FUR, direction="down")
            sheet.shade_fur_panel(col_uvs["up"], RAMP_CAT_FUR, direction="down")
        else:
            col_ramp = RAMP_CAT_OCHRE if tier == 5 else RAMP_CAT_QUILT
            for f in ("north", "east", "up"):
                paint_brigandine_128(sheet, col_uvs[f], col_ramp, stud_density=0, quilted=(tier in (2, 3)), seed=83)
            if tier == 3:
                sheet.paint_beveled_trim(col_uvs["north"], RAMP_CAT_STEEL, horizontal=True, pos=0)
                sheet.paint_beveled_trim(col_uvs["east"], RAMP_CAT_STEEL, horizontal=True, pos=0)
            elif tier == 5:
                sheet.paint_beveled_trim(col_uvs["north"], RAMP_CAT_OCHRE, horizontal=True, pos=0)
                sheet.paint_beveled_trim(col_uvs["east"], RAMP_CAT_OCHRE, horizontal=True, pos=0)
        body_cubes.append(make_geo_cube_128([-4.6, 22.6, -2.72], [9.2, 1.4, 5.44], col_uvs))

    # Waistband (armorLeggingTorsoLayer)
    waist_uvs = sheet.alloc_symmetric_box(18, 10, 10, share_caps=True, share_sides=True, share_back=True)
    paint_brigandine_128(sheet, waist_uvs["north"], navy, stud_density=0, seed=89)
    paint_brigandine_128(sheet, waist_uvs["east"], navy, stud_density=0, seed=97)
    sheet.paint_beveled_trim(waist_uvs["north"], leather, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_uvs["east"], leather, horizontal=True, pos=0)
    sheet.fill_face(waist_uvs["up"], navy[4])
    leg_torso_cubes = [make_geo_cube_128([-4.44, 11.8, -2.44], [8.88, 5.0, 4.88], waist_uvs)]

    # === 3. ARMS: T1 SLEEVELESS (rolled white linen cuffs + 2-strap leather bracers) ===
    rarm_cubes: list[dict] = []
    larm_cubes: list[dict] = []

    if tier == 1:
        # Raised & slimmed linen shoulder cuffs hugging slim/classic arms cleanly (Y=21.5..24.1)
        cuff_uvs = sheet.alloc_symmetric_box(7, 5, 9, share_caps=True, share_sides=True, share_back=True)
        sheet.shade_cloth_panel(cuff_uvs["north"], RAMP_CAT_LINEN, folds=True, ao_top=True, ao_bottom=True)
        sheet.shade_cloth_panel(cuff_uvs["east"], RAMP_CAT_LINEN, folds=True, ao_top=True, ao_bottom=True)
        sheet.fill_face(cuff_uvs["up"], RAMP_CAT_LINEN[1])
        rarm_cubes.append(make_geo_cube_128([-7.55, 21.5, -2.14], [3.65, 2.6, 4.28], cuff_uvs))
        larm_cubes.append(make_geo_cube_128([3.9, 21.5, -2.14], [3.65, 2.6, 4.28], cuff_uvs))

        # Slim forearm bracers hugging wrist closely w/ dedicated opaque down palms per arm
        br_face = sheet.alloc_rect(7, 8)
        br_side = sheet.alloc_rect(8, 8)
        br_up = sheet.alloc_rect(7, 8)
        br_rdown = sheet.alloc_rect(7, 8)
        br_ldown = sheet.alloc_rect(7, 8)
        for r in (br_face, br_side):
            sheet.shade_leather_panel(r, leather, stitched=False)
            for sy in (2, 6):
                sheet.hline(r, sy, RAMP_CAT_DARK_LEATHER[4])
                sheet.hline(r, sy - 1, leather[0])
        sheet.set_px(br_face, 3, 2, RAMP_CAT_STEEL[0])
        sheet.set_px(br_face, 3, 6, RAMP_CAT_STEEL[1])
        sheet.set_px(br_side, 3, 2, RAMP_CAT_STEEL[0])
        sheet.set_px(br_side, 4, 2, RAMP_CAT_STEEL[2])
        sheet.set_px(br_side, 3, 6, RAMP_CAT_STEEL[1])
        sheet.set_px(br_side, 4, 6, RAMP_CAT_STEEL[3])
        sheet.fill_face(br_up, leather[4])
        paint_leather_palm_128(sheet, br_rdown, leather)
        paint_leather_palm_128(sheet, br_ldown, leather)
        rbr_uvs = {"north": br_face, "south": br_face, "east": br_side, "west": br_side, "up": br_up, "down": br_rdown}
        lbr_uvs = {"north": br_face, "south": br_face, "east": br_side, "west": br_side, "up": br_up, "down": br_ldown}
        rarm_cubes.append(make_geo_cube_128([-7.38, 11.85, -2.11], [3.45, 3.8, 4.22], rbr_uvs))
        larm_cubes.append(make_geo_cube_128([3.93, 11.85, -2.11], [3.45, 3.8, 4.22], lbr_uvs))
    else:
        # Snug full sleeves (T2 quilted gambeson; T3-T5 chainmail w/ crimson bicep ties on T3-T4)
        sl_face = sheet.alloc_rect(8, 24)
        sl_up = sheet.alloc_rect(8, 8)
        sl_down = sheet.alloc_rect(8, 8)
        if tier == 2:
            paint_brigandine_128(sheet, sl_face, RAMP_CAT_QUILT, stud_density=0, quilted=True, seed=101)
            sheet.fill_face(sl_up, RAMP_CAT_QUILT[3])
        else:
            paint_chainmail_128(sheet, sl_face, seed=103)
            sheet.fill_face(sl_up, RAMP_CAT_CHAIN[3])
            if tier in (3, 4):
                for ry in (5, 6, 7):
                    sheet.hline(sl_face, ry, RAMP_CAT_POUCH[1 if ry == 6 else 2], 1, 7)
                sheet.set_px(sl_face, 4, 6, RAMP_CAT_LINEN[1])
        paint_leather_palm_128(sheet, sl_down, leather)
        sl_uvs = {"north": sl_face, "south": sl_face, "east": sl_face, "west": sl_face, "up": sl_up, "down": sl_down}
        rarm_cubes.append(make_geo_cube_128([-8.12, 11.88, -2.12], [4.24, 12.24, 4.24], sl_uvs))
        larm_cubes.append(make_geo_cube_128([3.88, 11.88, -2.12], [4.24, 12.24, 4.24], sl_uvs))

        # Sleek forearm leather bracers w/ dedicated opaque down palms
        br_face = sheet.alloc_rect(9, 8)
        br_up = sheet.alloc_rect(9, 9)
        br_rdown = sheet.alloc_rect(9, 9)
        br_ldown = sheet.alloc_rect(9, 9)
        sheet.shade_leather_panel(br_face, leather, stitched=False)
        for sy in (2, 6):
            sheet.hline(br_face, sy, RAMP_CAT_DARK_LEATHER[4])
            sheet.hline(br_face, sy - 1, leather[0])
        sheet.set_px(br_face, 4, 2, RAMP_CAT_STEEL[0])
        sheet.set_px(br_face, 4, 6, RAMP_CAT_STEEL[1])
        if glow:
            sheet.set_px(br_face, 2, 4, C_LYNX_GLOW_HI, emissive=True)
            sheet.set_px(br_face, 6, 4, C_LYNX_GLOW_CORE, emissive=True)
        sheet.fill_face(br_up, leather[4])
        paint_leather_palm_128(sheet, br_rdown, leather)
        paint_leather_palm_128(sheet, br_ldown, leather)
        rbr_uvs = {"north": br_face, "south": br_face, "east": br_face, "west": br_face, "up": br_up, "down": br_rdown}
        lbr_uvs = {"north": br_face, "south": br_face, "east": br_face, "west": br_face, "up": br_up, "down": br_ldown}
        rarm_cubes.append(make_geo_cube_128([-8.16, 11.85, -2.16], [4.32, 3.9, 4.32], rbr_uvs))
        larm_cubes.append(make_geo_cube_128([3.84, 11.85, -2.16], [4.32, 3.9, 4.32], lbr_uvs))

        # T4-T5 slim fur elbow cuffs + naturally seated navy shoulder pauldrons
        if tier >= 4:
            ef_uvs = sheet.alloc_symmetric_box(9, 3, 9, share_caps=True, share_sides=True, share_back=True)
            sheet.shade_fur_panel(ef_uvs["north"], RAMP_CAT_FUR, direction="down")
            sheet.shade_fur_panel(ef_uvs["east"], RAMP_CAT_FUR, direction="down")
            sheet.shade_fur_panel(ef_uvs["up"], RAMP_CAT_FUR, direction="down")
            rarm_cubes.append(make_geo_cube_128([-8.26, 16.0, -2.26], [4.52, 1.5, 4.52], ef_uvs))
            larm_cubes.append(make_geo_cube_128([3.74, 16.0, -2.26], [4.52, 1.5, 4.52], ef_uvs))

            sh_uvs = sheet.alloc_symmetric_box(8, 7, 9, share_caps=True, share_sides=True, share_back=True)
            paint_brigandine_128(sheet, sh_uvs["north"], navy, stud_density=0, seed=107)
            paint_brigandine_128(sheet, sh_uvs["east"], navy, stud_density=0, seed=109)
            paint_brigandine_128(sheet, sh_uvs["up"], navy, stud_density=0, seed=113)
            for sx in (2, 5):
                sheet.set_px(sh_uvs["north"], sx, 2, RAMP_CAT_STEEL[2])
                sheet.set_px(sh_uvs["north"], sx, 4, RAMP_CAT_STEEL[3])
            for sx in (2, 6):
                sheet.set_px(sh_uvs["east"], sx, 2, RAMP_CAT_STEEL[2])
                sheet.set_px(sh_uvs["east"], sx, 4, RAMP_CAT_STEEL[3])
            trim_p = RAMP_CAT_OCHRE if tier == 5 else leather
            sheet.paint_beveled_trim(sh_uvs["north"], trim_p, horizontal=True, pos=6)
            sheet.paint_beveled_trim(sh_uvs["east"], trim_p, horizontal=True, pos=6)
            if tier == 4:
                # White Witcher cross-stitching on Mastercrafted pauldrons
                for sx in (2, 5):
                    sheet.set_px(sh_uvs["north"], sx, 1, RAMP_CAT_LINEN[0])
                for sx in (2, 6):
                    sheet.set_px(sh_uvs["east"], sx, 1, RAMP_CAT_LINEN[0])
            else:
                # Grandmaster vertical buckled leather straps over pauldrons
                for vx in (1, 4, 6):
                    sheet.vline(sh_uvs["north"], vx, leather[1], 0, 6)
                    sheet.set_px(sh_uvs["north"], vx, 3, RAMP_CAT_STEEL[0])
                for vx in (2, 4, 7):
                    sheet.vline(sh_uvs["east"], vx, leather[1], 0, 6)
                    sheet.set_px(sh_uvs["east"], vx, 3, RAMP_CAT_STEEL[0])
            rarm_cubes.append(make_geo_cube_128([-8.45, 20.2, -2.32], [4.1, 3.7, 4.64], sh_uvs))
            larm_cubes.append(make_geo_cube_128([4.35, 20.2, -2.32], [4.1, 3.7, 4.64], sh_uvs))

    # === 4. LEGS & BOOTS (Y_max <= 12.0) — paint ALL faces including east/west! ===
    leg_uvs = sheet.alloc_symmetric_box(9, 24, 9, share_caps=True, share_sides=True, share_back=True)
    for f, sd in (("north", 127), ("east", 131)):
        paint_brigandine_128(sheet, leg_uvs[f], navy, stud_density=0, seed=sd)
        sheet.vline(leg_uvs[f], 0, leather[3], 0, 24)
        sheet.vline(leg_uvs[f], 8, leather[3], 0, 24)
    sheet.fill_face(leg_uvs["up"], navy[4])
    rleg_cubes = [make_geo_cube_128([-4.22, 0.0, -2.22], [4.44, 12.0, 4.44], leg_uvs)]
    lleg_cubes = [make_geo_cube_128([-0.22, 0.0, -2.22], [4.44, 12.0, 4.44], leg_uvs)]

    if tier >= 3:
        # 3D articulated ribbed Cat-School knee guards
        knee_uvs = sheet.alloc_symmetric_box(9, 5, 3, share_caps=True, share_sides=True, share_back=True)
        sheet.shade_leather_panel(knee_uvs["north"], leather, stitched=False)
        sheet.hline(knee_uvs["north"], 2, RAMP_CAT_STEEL[1])
        sheet.set_px(knee_uvs["north"], 4, 2, RAMP_CAT_STEEL[0])
        sheet.fill_face(knee_uvs["east"], leather[3])
        sheet.fill_face(knee_uvs["up"], leather[1])
        rleg_cubes.append(make_geo_cube_128([-4.3, 5.2, -2.95], [4.6, 2.4, 1.3], knee_uvs))
        lleg_cubes.append(make_geo_cube_128([-0.3, 5.2, -2.95], [4.6, 2.4, 1.3], knee_uvs))

    boot_h = 5.2 if tier <= 2 else (6.0 if tier == 3 else 6.8)
    boot_uv_h = int(round(boot_h * 2.0))
    boot_uvs = sheet.alloc_symmetric_box(10, boot_uv_h, 10, share_caps=True, share_sides=True, share_back=False)
    ankle_y = max(4, boot_uv_h - 5)
    for fname in ("north", "south", "east"):
        bf = boot_uvs[fname]
        is_front = fname == "north"
        for ry in range(boot_uv_h):
            for rx in range(10):
                cx = abs(rx - 4.5) / 4.5
                g = _hash2(rx, ry, 149 + (1 if is_front else 0)) % 100
                # Cylindrical oiled leather base with subtle grain & vertical folds
                if rx in (0, 9):
                    c = RAMP_CAT_DARK_LEATHER[4]
                elif ry == boot_uv_h - 1:
                    c = RAMP_CAT_DARK_LEATHER[4]
                elif ry in (0, 1):
                    # Folded top boot cuff w/ stitched hem
                    c = leather[0 if (ry == 0 and rx % 2 == 0) else (1 if ry == 0 else 2)]
                elif ry == 2:
                    # Crisp recessed shadow directly under folded cuff
                    c = RAMP_CAT_DARK_LEATHER[4]
                elif ry in (boot_uv_h - 3, boot_uv_h - 2):
                    # Reinforced dark-leather toe cap w/ instep specular on front
                    if is_front and ry == boot_uv_h - 3 and 3 <= rx <= 6:
                        c = leather[1 if rx in (4, 5) else 2]
                    else:
                        c = RAMP_CAT_DARK_LEATHER[2 if cx < 0.45 else (3 if cx < 0.8 else 4)]
                else:
                    idx = 1 if (cx < 0.35 and g > 30) else (2 if cx < 0.72 else 3)
                    if g < 14 and idx < 4:
                        idx += 1
                    elif g > 90 and idx > 1:
                        idx -= 1
                    c = leather[idx]
                sheet.set_px(bf, rx, ry, c)

        # Tier-specific front shin details & wrapping buckled leather straps
        if tier <= 2:
            # Criss-cross Witcher boot lacing down center front
            if is_front:
                for ly in range(3, ankle_y):
                    lx = 4 if ((ly % 2) == 0) else 5
                    sheet.set_px(bf, lx, ly, RAMP_CAT_DARK_LEATHER[4])
                    sheet.set_px(bf, 9 - lx, ly, RAMP_CAT_LINEN[2 if tier == 1 else 3])
            # Single buckled ankle strap wrapping all sides
            sheet.hline(bf, ankle_y, RAMP_CAT_DARK_LEATHER[4], 1, 9)
            sheet.hline(bf, ankle_y - 1, leather[1], 1, 9)
            if is_front:
                sheet.set_px(bf, 4, ankle_y - 1, RAMP_CAT_STEEL[0])
                sheet.set_px(bf, 5, ankle_y - 1, RAMP_CAT_STEEL[2])
        else:
            # Forged steel shin plate (narrow strip on T3, full beveled plate on T4-T5)
            if is_front:
                x_lo, x_hi = (4, 6) if tier == 3 else (3, 7)
                for ry in range(3, boot_uv_h - 3):
                    for rx in range(x_lo, x_hi):
                        if rx in (4, 5):
                            sc = RAMP_CAT_STEEL[0 if ry <= 4 else (1 if ry <= boot_uv_h // 2 + 1 else 2)]
                        else:
                            sc = RAMP_CAT_STEEL[2 if rx == x_lo else 3]
                        sheet.set_px(bf, rx, ry, sc)
            # Two wrapping horizontal leather straps w/ steel clasps
            for sy in (4, ankle_y):
                if 3 <= sy < boot_uv_h - 2:
                    sheet.hline(bf, sy, RAMP_CAT_DARK_LEATHER[4], 1, 9)
                    sheet.hline(bf, sy - 1, leather[1], 1, 9)
                    if is_front:
                        sheet.set_px(bf, 2, sy - 1, RAMP_CAT_STEEL[0])
                        sheet.set_px(bf, 7, sy - 1, RAMP_CAT_STEEL[1])
    sheet.fill_face(boot_uvs["up"], leather[4])
    rboot_cubes = [make_geo_cube_128([-4.38, 0.0, -2.38], [4.76, boot_h, 4.76], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.38, 0.0, -2.38], [4.76, boot_h, 4.76], boot_uvs)]

    bones = make_standard_armor_bones(
        head=head_cubes,
        body=body_cubes,
        leg_torso=leg_torso_cubes,
        rarm=rarm_cubes,
        larm=larm_cubes,
        rleg=rleg_cubes,
        lleg=lleg_cubes,
        rboot=rboot_cubes,
        lboot=lboot_cubes,
    )
    return bones, sheet


def save_lynx_model(name: str, bones: list[dict], sheet: TextureSheet128, has_emissive: bool) -> dict:
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    bb_armor_dir = ROOT / "bbmodels/armor"
    for d in (geo_dir, tex_dir, bb_dir, bb_armor_dir):
        d.mkdir(parents=True, exist_ok=True)

    geo_obj = to_geckolib_json(bones)
    stats = validate_geo_and_density(geo_obj, name)

    # Guard: every non-head face must be painted (prevents transparent side faces like legs/boots)
    px = sheet.base.load()
    for b in bones:
        if b["name"] == "armorHead":
            continue
        for ci, c in enumerate(b.get("cubes", [])):
            for fname, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                opaque = any(
                    px[xx, yy][3] > 200
                    for yy in range(v, v + sv)
                    for xx in range(u, u + su)
                )
                assert opaque, f"{name} {b['name']}[{ci}].{fname} is completely transparent!"

    with open(geo_dir / f"{name}.geo.json", "w", encoding="utf-8") as f:
        json.dump(geo_obj, f, indent=2)

    sheet.base.save(tex_dir / f"{name}.png")
    em_path = tex_dir / f"{name}_e.png"
    if has_emissive:
        sheet.emissive.save(em_path)
    elif em_path.exists():
        em_path.unlink()

    bb_obj = to_bbmodel_json(name, bones, sheet.base)
    with open(bb_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
        json.dump(bb_obj, f, indent=2)
    with open(bb_armor_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
        json.dump(bb_obj, f, indent=2)

    stats["used_rows"] = sheet.used_rows()
    stats["usage_pct"] = round(sheet.usage_pct(), 1)
    stats["has_emissive"] = has_emissive
    return stats


def main():
    cols = [("front", 0.0, 8.0), ("3/4", 35.0, 10.0), ("side", 90.0, 6.0), ("back", 180.0, 8.0)]
    cell_w, cell_h = 260, 340
    label_w = 180
    sheet_img = Image.new(
        "RGBA",
        (label_w + len(cols) * cell_w + 16, 32 + len(TIER_CONFIGS) * cell_h + 16),
        (28, 31, 38, 255),
    )
    dr = ImageDraw.Draw(sheet_img)
    for ci, (clabel, _, _) in enumerate(cols):
        dr.text((label_w + ci * cell_w + 100, 10), clabel.upper(), fill=(210, 218, 232, 255))

    for ri, (name, tier, has_em) in enumerate(TIER_CONFIGS):
        bones, tex_sheet = build_lynx_128(name, tier, has_em)
        stats = save_lynx_model(name, bones, tex_sheet, has_em)
        print(
            f"[OK] {stats['name']}: cubes={stats['cubes']}, "
            f"density=[{stats['min_density']}, {stats['max_density']}], "
            f"rows={stats['used_rows']}/128 ({stats['usage_pct']}%), em={stats['has_emissive']}"
        )
        y0 = 32 + ri * cell_h
        dr.text((12, y0 + cell_h // 2 - 12), f"{name}\nT{tier} | em={'yes' if has_em else 'no'}", fill=(238, 224, 186, 255))
        for ci, (_, yaw, pitch) in enumerate(cols):
            em_img = tex_sheet.emissive if has_em else Image.new("RGBA", (128, 128), C_TRANSPARENT)
            ren = render_model_preview(bones, tex_sheet.base, em_img, yaw, pitch, out_w=cell_w, out_h=cell_h)
            sheet_img.alpha_composite(ren, (label_w + ci * cell_w, y0))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet_img.save(PREVIEW_PATH)
    print(f"[OK] Preview saved: {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
