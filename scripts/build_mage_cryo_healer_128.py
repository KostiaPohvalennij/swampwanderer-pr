#!/usr/bin/env python3
"""
Builds 4 native 128x128 (uniform 2 px/unit) Endgame Mage armor sets:
  - Cryomancer T1: frostweaver
  - Cryomancer T2: glacial_paragon
  - Healer T1:     dawnweaver
  - Healer T2:     celestial_paragon

Outputs via save_armor_set() from mage_armor_128_lib.py:
  - geo/armor/{name}.geo.json
  - textures/models/armor/{name}.png, {name}_e.png
  - bbmodels/{name}.bbmodel
  - textures/item/{name}_{slot}.png (16x16 dark-outlined icons)
  - models/item/{name}_{slot}.json
"""

from __future__ import annotations

import math
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import (
    C_TRANSPARENT,
    TextureSheet128,
    make_geo_cube_128,
    make_slot_icons_helper,
    make_standard_armor_bones,
    pset,
    ramp_shade,
    save_armor_set,
)

# ==============================================================================
# COLOR RAMPS (5-stop hue-shifted pixel-art ramps: 0=specular .. 4=deep AO)
# ==============================================================================

# --- Cryomancer (Glacial deep navy, snow-white wolf fur, frosted silver, ice) ---
RAMP_NAVY = (
    (66, 94, 138, 255),
    (46, 68, 106, 255),
    (31, 48, 79, 255),
    (20, 32, 56, 255),
    (12, 19, 36, 255),
)
RAMP_NAVY_DEEP = (
    (48, 70, 104, 255),
    (34, 51, 79, 255),
    (23, 35, 58, 255),
    (15, 23, 40, 255),
    (9, 14, 26, 255),
)
RAMP_FUR = (
    (244, 248, 255, 255),
    (216, 226, 238, 255),
    (178, 192, 210, 255),
    (132, 149, 171, 255),
    (86, 102, 124, 255),
)
RAMP_SILVER = (
    (234, 242, 252, 255),
    (188, 202, 222, 255),
    (136, 152, 176, 255),
    (88, 102, 124, 255),
    (48, 58, 74, 255),
)
RAMP_ICE = (
    (226, 250, 255, 255),
    (156, 226, 252, 255),
    (92, 184, 232, 255),
    (46, 128, 188, 255),
    (22, 74, 124, 255),
)
RAMP_COLD_LEATHER = (
    (96, 88, 92, 255),
    (70, 62, 68, 255),
    (48, 42, 48, 255),
    (32, 28, 34, 255),
    (19, 16, 21, 255),
)
C_ICE_CORE = (232, 252, 255, 255)
C_ICE_HI = (132, 226, 255, 255)
C_ICE_MID = (56, 176, 240, 255)
C_RIM_ICE_1 = (72, 152, 204, 255)
C_RIM_ICE_2 = (44, 96, 142, 255)

# --- Healer (Pearl ivory, royal plum-violet, burnished gold, warm sun emissive) ---
RAMP_IVORY = (
    (255, 251, 242, 255),
    (238, 228, 210, 255),
    (210, 196, 174, 255),
    (168, 150, 128, 255),
    (118, 102, 84, 255),
)
RAMP_PLUM = (
    (152, 74, 124, 255),
    (118, 48, 96, 255),
    (84, 31, 70, 255),
    (56, 19, 48, 255),
    (34, 10, 30, 255),
)
RAMP_GOLD = (
    (255, 244, 186, 255),
    (242, 202, 98, 255),
    (208, 154, 48, 255),
    (152, 102, 24, 255),
    (92, 56, 12, 255),
)
RAMP_ROSE_GOLD = (
    (255, 226, 186, 255),
    (226, 176, 118, 255),
    (184, 126, 74, 255),
    (132, 80, 42, 255),
    (78, 44, 22, 255),
)
RAMP_PARCHMENT = (
    (226, 204, 172, 255),
    (188, 160, 124, 255),
    (144, 116, 84, 255),
    (98, 76, 52, 255),
    (60, 44, 28, 255),
)
C_SUN_CORE = (255, 252, 220, 255)
C_SUN_HI = (255, 218, 96, 255)
C_SUN_MID = (242, 162, 36, 255)
C_RIM_SUN_1 = (206, 148, 56, 255)
C_RIM_SUN_2 = (142, 94, 34, 255)


# ==============================================================================
# HELPERS (exact 2 px/unit sizing + bespoke surface painters)
# ==============================================================================

def uvd(size_val: float) -> int:
    """Computes native 128x128 UV pixel count at uniform 2 px/unit."""
    if size_val < 1.0:
        return max(1, min(3, int(round(size_val * 2.0))))
    return int(round(size_val * 2.0))


def box_uv(
    sheet: TextureSheet128,
    size: tuple[float, float, float],
    symmetric: bool = False,
    share_caps: bool = True,
    share_sides: bool = True,
    share_back: bool = False,
) -> dict[str, tuple[int, int, int, int]]:
    w, h, d = uvd(size[0]), uvd(size[1]), uvd(size[2])
    if symmetric:
        return sheet.alloc_symmetric_box(w, h, d, share_caps=share_caps, share_sides=share_sides, share_back=share_back)
    return sheet.alloc_box(w, h, d)


def unique_rects(uvs: dict[str, tuple[int, int, int, int]]) -> list[tuple[int, int, int, int]]:
    seen = set()
    out = []
    for r in uvs.values():
        if r not in seen:
            seen.add(r)
            out.append(r)
    return out


def clear_rect_transparent(sheet: TextureSheet128, rect, rx0: int, ry0: int, rx1: int, ry1: int):
    x, y, w, h = rect
    for ry in range(max(0, ry0), min(h, ry1)):
        for rx in range(max(0, rx0), min(w, rx1)):
            sheet._base_px[x + rx, y + ry] = C_TRANSPARENT
            sheet._em_px[x + rx, y + ry] = C_TRANSPARENT


def paint_fur_box(sheet: TextureSheet128, uvs, ramp=RAMP_FUR, direction: str = "down"):
    for f, r in uvs.items():
        if f in ("up", "down"):
            sheet.shade_fur_panel(r, ramp, direction="right")
        else:
            sheet.shade_fur_panel(r, ramp, direction=direction)


def paint_crystal_face(sheet: TextureSheet128, rect, ramp, em_core, em_hi, em_mid, bright_tip: bool = True):
    """Paints a crisp faceted glacial crystal face with glowing spine and dark base AO."""
    _, _, w, h = rect
    em_coords = []
    mid_x = w * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            # Facet ridge down left-center for icy beveled contrast
            dx = abs((rx + 0.5) - mid_x) / max(0.5, mid_x)
            if v > 0.86 and h >= 5:
                col = ramp[4]
                is_em = False
            elif bright_tip and v < 0.25 and dx < 0.65:
                col = em_core if (v < 0.14 or dx < 0.3) else em_hi
                is_em = True
            elif rx < mid_x:
                if dx < 0.28 and v < 0.72:
                    col = em_hi if v < 0.45 else em_mid
                    is_em = True
                else:
                    col = ramp[1] if v < 0.55 else ramp[2]
                    is_em = False
            else:
                col = ramp[2] if v < 0.45 else ramp[3]
                is_em = False
            if rx == 0 and h >= 4 and ry < h - 1 and not is_em:
                col = ramp[0]
            sheet.set_px(rect, rx, ry, col, emissive=is_em)
            if is_em:
                em_coords.append((rx, ry))
    if em_coords:
        sheet.apply_rimlight(rect, em_coords, C_RIM_ICE_1, C_RIM_ICE_2)


def paint_quilted_cloth(sheet: TextureSheet128, rect, ramp, trim_ramp=None, frost_em=None):
    """Tailored winter quilted fabric with clean diamond stitching (no noisy speckles)."""
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            d1 = (rx + ry) % 6
            d2 = (rx - ry) % 6
            is_seam = (d1 == 0 or d2 == 0) and w >= 5 and h >= 5
            if ry == 0 and h >= 6:
                idx = 4
            elif ry == h - 1 and h >= 6:
                idx = 4
            elif is_seam:
                idx = 3 if v < 0.7 else 4
            elif d1 in (2, 3) and d2 in (2, 3):
                idx = 0 if v < 0.35 else 1
            elif v < 0.25:
                idx = 1
            elif v > 0.78:
                idx = 3
            else:
                idx = 2
            sheet.set_px(rect, rx, ry, ramp[idx])
    if trim_ramp is not None and h >= 6:
        sheet.paint_beveled_trim(rect, trim_ramp, horizontal=True, pos=h - 2, thickness=1)
    if frost_em is not None and w >= 6 and h >= 8:
        em = []
        cy = h - 4
        for cx in range(2, w - 2, 4):
            sheet.set_px(rect, cx, cy, frost_em, emissive=True)
            em.append((cx, cy))
            if cy - 1 >= 2:
                sheet.set_px(rect, cx, cy - 1, C_ICE_MID, emissive=True)
                em.append((cx, cy - 1))
        sheet.apply_rimlight(rect, em, C_RIM_ICE_1, C_RIM_ICE_2)


def paint_pleated_liturgical_cloth(sheet: TextureSheet128, rect, ivory_ramp, plum_ramp, gold_ramp, plum_band_h: int = 3, em_col=None):
    """Crisp pleated ivory robe panel with royal-plum lower band and burnished gold trim."""
    _, _, w, h = rect
    for ry in range(h):
        in_plum = (h >= 7) and (h - 1 - ry < plum_band_h)
        r = plum_ramp if in_plum else ivory_ramp
        v = ry / max(1, h - 1)
        for rx in range(w):
            pleat = rx % 4
            if ry == 0 and h >= 6:
                idx = 3
            elif pleat == 0:
                idx = 3
            elif pleat == 2:
                idx = 0 if v < 0.55 else 1
            elif pleat == 1:
                idx = 1 if v < 0.65 else 2
            else:
                idx = 2 if v < 0.72 else 3
            if in_plum and ry == h - 1:
                idx = 4
            sheet.set_px(rect, rx, ry, r[idx])
    if h >= 7:
        band_top = h - plum_band_h - 1
        if band_top >= 1:
            sheet.paint_beveled_trim(rect, gold_ramp, horizontal=True, pos=band_top, thickness=1)
        if h >= 10:
            sheet.paint_beveled_trim(rect, gold_ramp, horizontal=True, pos=h - 1, thickness=1)
    if em_col is not None and w >= 6 and h >= 10:
        em = []
        ry = max(2, h - plum_band_h - 3)
        for rx in range(2, w - 2, 4):
            sheet.set_px(rect, rx, ry, em_col, emissive=True)
            em.append((rx, ry))
        sheet.apply_rimlight(rect, em, C_RIM_SUN_1, C_RIM_SUN_2)


def paint_gold_feather_blade(sheet: TextureSheet128, rect, gold_ramp, ivory_ramp, em_hi=None, em_core=None):
    """Paints a sculpted seraphic pinion blade: burnished gold leading edge, ivory vanes, sunlit tip."""
    _, _, w, h = rect
    em = []
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            # Outer/top rim is forged gold; inner body has crisp angled feather vanes
            if ry == 0 or rx == w - 1:
                idx = 0 if (ry == 0 and u > 0.35) else (1 if ry == 0 else 2)
                sheet.set_px(rect, rx, ry, gold_ramp[idx])
            elif ry == h - 1 or rx == 0:
                sheet.set_px(rect, rx, ry, gold_ramp[4 if ry == h - 1 else 3])
            else:
                vane = (rx + ry) % 3
                if vane == 0:
                    col = ivory_ramp[0 if v < 0.45 else 1]
                elif vane == 1:
                    col = ivory_ramp[1 if v < 0.6 else 2]
                else:
                    col = ivory_ramp[3]
                sheet.set_px(rect, rx, ry, col)
    if em_hi is not None and w >= 4 and h >= 3:
        tx = w - 2
        sheet.set_px(rect, tx, 1, em_core or em_hi, emissive=True)
        em.append((tx, 1))
        if w >= 6:
            sheet.set_px(rect, tx - 1, 1, em_hi, emissive=True)
            em.append((tx - 1, 1))
        sheet.apply_rimlight(rect, em, C_RIM_SUN_1, C_RIM_SUN_2)


def paint_sun_core_plate(sheet: TextureSheet128, rect, gold_ramp, plum_ramp, core=C_SUN_CORE, hi=C_SUN_HI, mid=C_SUN_MID):
    """Paints an ornate gilded reliquary / chest sun-crest medallion."""
    _, _, w, h = rect
    sheet.shade_metal_plate(rect, gold_ramp, rivets=False, bevel=True)
    cx = (w - 1) * 0.5
    cy = (h - 1) * 0.5
    em = []
    for ry in range(h):
        for rx in range(w):
            dist = abs(rx - cx) + abs(ry - cy)
            if dist <= 1.0:
                sheet.set_px(rect, rx, ry, core, emissive=True)
                em.append((rx, ry))
            elif dist <= 2.1:
                sheet.set_px(rect, rx, ry, hi, emissive=True)
                em.append((rx, ry))
            elif dist <= 3.0 and (rx == int(round(cx)) or ry == int(round(cy))):
                sheet.set_px(rect, rx, ry, mid, emissive=True)
                em.append((rx, ry))
            elif 0 < rx < w - 1 and 0 < ry < h - 1 and abs(rx - cx) >= 1.5 and abs(ry - cy) >= 1.5:
                sheet.set_px(rect, rx, ry, plum_ramp[2])
    sheet.apply_rimlight(rect, em, C_RIM_SUN_1, C_RIM_SUN_2)


def paint_snowflake_emblem(sheet: TextureSheet128, rect, cx: int, cy: int, radius: int, core=C_ICE_CORE, mid=C_ICE_MID):
    """Draws a crisp pixel snowflake/frost sigil on a cloth face."""
    em = []
    sheet.set_px(rect, cx, cy, core, emissive=True)
    em.append((cx, cy))
    for d in range(1, radius + 1):
        col = C_ICE_HI if d == 1 else mid
        for dx, dy in ((d, 0), (-d, 0), (0, d), (0, -d)):
            sheet.set_px(rect, cx + dx, cy + dy, col, emissive=True)
            em.append((cx + dx, cy + dy))
        if d <= max(1, radius - 1):
            for dx, dy in ((d, d), (-d, d), (d, -d), (-d, -d)):
                sheet.set_px(rect, cx + dx, cy + dy, mid, emissive=True)
                em.append((cx + dx, cy + dy))
    sheet.apply_rimlight(rect, em, C_RIM_ICE_1, C_RIM_ICE_2)


def paint_gold_cross_filigree(sheet: TextureSheet128, rect, gold_ramp, em_core=None, em_hi=None, start_y: int = 2, cross_y: int | None = None):
    """Paints a tall liturgical gold cross / sunburst emblem along a scapular panel."""
    _, _, w, h = rect
    mx = w // 2
    cy = (h // 2 - 2) if cross_y is None else cross_y
    em = []
    for ry in range(start_y, h - 2):
        sheet.set_px(rect, mx, ry, gold_ramp[0 if abs(ry - cy) <= 2 else 1])
        if w % 2 == 0:
            sheet.set_px(rect, mx - 1, ry, gold_ramp[2])
    if 1 <= cy < h - 1:
        for rx in range(max(1, mx - 3), min(w - 1, mx + 3 + (0 if w % 2 == 0 else 1))):
            sheet.set_px(rect, rx, cy, gold_ramp[1])
            if cy + 1 < h - 1 and abs(rx - mx) <= 1:
                sheet.set_px(rect, rx, cy + 1, gold_ramp[3])
    if em_core is not None and 0 <= cy < h:
        sheet.set_px(rect, mx, cy, em_core, emissive=True)
        em.append((mx, cy))
        if w % 2 == 0:
            sheet.set_px(rect, mx - 1, cy, em_hi or em_core, emissive=True)
            em.append((mx - 1, cy))
        for dx, dy in ((0, -1), (0, 1), (-1 if w % 2 else 1, 0), (1, 0)):
            if em_hi is not None:
                nx = mx + dx
                ny = cy + dy
                if 0 <= nx < w and 0 <= ny < h:
                    sheet.set_px(rect, nx, ny, em_hi, emissive=True)
                    em.append((nx, ny))
        sheet.apply_rimlight(rect, em, C_RIM_SUN_1, C_RIM_SUN_2)


# ==============================================================================
# CRYOMANCER ARMOR BUILDER (frostweaver T1 & glacial_paragon T2)
# ==============================================================================

def build_cryomancer(is_t2: bool):
    sheet = TextureSheet128()

    # 1. Head Hood shell (8x8x8 -> 16x16x16)
    head_uv = box_uv(sheet, (8, 8, 8))
    for f, r in head_uv.items():
        if f == "down":
            sheet.fill_face(r, C_TRANSPARENT)
        elif f == "north":
            # Deep winter hood arch fully open under the chin (no floating tactical chin-strap)
            sheet.shade_cloth_panel(r, RAMP_NAVY, folds=False, ao_top=True, ao_bottom=False)
            clear_rect_transparent(sheet, r, 2, 3, 14, 16)
            # Soft dark inner cowl shadow edge & frosted lining accent
            sheet.hline(r, 2, RAMP_SILVER[2], 3, 13)
            sheet.hline(r, 1, RAMP_NAVY_DEEP[4], 2, 14)
            sheet.vline(r, 1, RAMP_NAVY_DEEP[4], 2, 16)
            sheet.vline(r, 14, RAMP_NAVY_DEEP[4], 2, 16)
            if is_t2:
                sheet.hline(r, 2, C_ICE_MID, 6, 10, emissive=True)
        else:
            sheet.shade_cloth_panel(r, RAMP_NAVY, folds=True, ao_top=True, ao_bottom=True)
            if f == "south":
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=7, start=2, end=14)
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=8, start=2, end=14)
                if is_t2:
                    paint_snowflake_emblem(sheet, r, 7, 9, 2)
            elif f in ("east", "west"):
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=13, start=1, end=15)
                if is_t2:
                    sheet.hline(r, 12, C_ICE_MID, 4, 12, emissive=True)
                    sheet.apply_rimlight(r, [(x, 12) for x in range(4, 12)], C_RIM_ICE_1, C_RIM_ICE_2)
            elif f == "up":
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=7, start=0, end=16)
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=8, start=0, end=16)

    # Thick 3D fur face ruff (brow + cheeks + chin collar) — shared fur strip UV
    fur_brow_uv = box_uv(sheet, (9.5, 1.5, 1.5), symmetric=True, share_back=True)
    paint_fur_box(sheet, fur_brow_uv, RAMP_FUR, direction="down")
    fur_cheek_uv = box_uv(sheet, (1.5, 7.0, 1.5), symmetric=True, share_back=True)
    paint_fur_box(sheet, fur_cheek_uv, RAMP_FUR, direction="right")

    # Silver brow circlet
    circ_uv = box_uv(sheet, (8.5, 1.0, 1.0), symmetric=True, share_back=True)
    for r in unique_rects(circ_uv):
        sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=0, thickness=2)
    sheet.set_px(circ_uv["north"], 8, 0, C_ICE_CORE, emissive=True)
    sheet.set_px(circ_uv["north"], 8, 1, C_ICE_HI, emissive=True)
    sheet.set_px(circ_uv["north"], 7, 1, C_ICE_MID, emissive=True)
    sheet.set_px(circ_uv["north"], 9, 1, C_ICE_MID, emissive=True)
    sheet.apply_rimlight(circ_uv["north"], [(8, 0), (8, 1), (7, 1), (9, 1)], C_RIM_ICE_1, C_RIM_ICE_2)

    # Rear draped hood tail (2 stepped tapered cubes)
    htail1_uv = box_uv(sheet, (5.5, 4.5, 3.0), symmetric=True, share_caps=True, share_sides=True)
    for f, r in htail1_uv.items():
        sheet.shade_cloth_panel(r, RAMP_NAVY, folds=True)
        if f == "south":
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=5, start=0, end=9)
            if is_t2:
                sheet.vline(r, 5, C_ICE_HI, 1, 7, emissive=True)
                sheet.apply_rimlight(r, [(5, y) for y in range(1, 7)], C_RIM_ICE_1, C_RIM_ICE_2)
    htail2_uv = box_uv(sheet, (3.5, 3.5, 2.0), symmetric=True, share_caps=True, share_sides=True)
    for r in unique_rects(htail2_uv):
        sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=False)
        sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=6, thickness=1)

    # 2. Body winter coat (8x12x4 -> 16x24x8)
    body_uv = box_uv(sheet, (8, 12, 4))
    for f, r in body_uv.items():
        if f in ("up", "down"):
            sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=False)
        elif f == "north":
            # Tailored double-breasted naval coat with frog clasps & central frost stole
            paint_quilted_cloth(sheet, r, RAMP_NAVY)
            # Central vertical stole in deep navy trimmed with silver
            sheet.fill_rect(r, 6, 0, 10, 24, RAMP_NAVY_DEEP[3])
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=5, start=0, end=24)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=10, start=0, end=24)
            # Horizontal silver frog-clasps (short tailored frogs with dark seam gap)
            for cy in (7, 11, 15):
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=cy, start=3, end=6)
                sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=cy, start=10, end=13)
                sheet.set_px(r, 3, cy, RAMP_SILVER[0])
                sheet.set_px(r, 12, cy, RAMP_SILVER[0])
                sheet.set_px(r, 5, cy, RAMP_SILVER[0])
                sheet.set_px(r, 10, cy, RAMP_SILVER[0])
            # Frosted winter belt at ry=18..21
            sheet.fill_rect(r, 0, 18, 16, 22, RAMP_COLD_LEATHER[2])
            sheet.hline(r, 18, RAMP_COLD_LEATHER[4], 0, 16)
            sheet.hline(r, 21, RAMP_COLD_LEATHER[4], 0, 16)
            # Silver belt buckle + ice core
            sheet.fill_rect(r, 6, 18, 10, 22, RAMP_SILVER[2])
            sheet.border_rect(r, RAMP_SILVER[0], top=True, bottom=False, left=True, right=False)
            sheet.set_px(r, 7, 19, C_ICE_CORE if is_t2 else C_ICE_HI, emissive=True)
            sheet.set_px(r, 8, 19, C_ICE_HI, emissive=True)
            sheet.set_px(r, 7, 20, C_ICE_MID, emissive=True)
            sheet.set_px(r, 8, 20, C_ICE_MID, emissive=True)
            if is_t2:
                # Glowing vertical frost runes down central stole
                em = [(7, 9), (8, 9), (7, 13), (8, 13), (7, 19), (8, 19), (7, 20), (8, 20)]
                for ex, ey in em[:4]:
                    sheet.set_px(r, ex, ey, C_ICE_HI, emissive=True)
                sheet.apply_rimlight(r, em, C_RIM_ICE_1, C_RIM_ICE_2)
        elif f == "south":
            paint_quilted_cloth(sheet, r, RAMP_NAVY)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=7, start=2, end=18)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=False, pos=8, start=2, end=18)
            sheet.fill_rect(r, 0, 18, 16, 22, RAMP_COLD_LEATHER[2])
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=19, start=5, end=11)
            paint_snowflake_emblem(sheet, r, 7, 9, 2 if not is_t2 else 3)
        else:
            paint_quilted_cloth(sheet, r, RAMP_NAVY)
            sheet.fill_rect(r, 0, 18, 8, 22, RAMP_COLD_LEATHER[2])
            sheet.hline(r, 18, RAMP_COLD_LEATHER[4])

    # Narrowed wolf-fur collar on torso (no arm collision — shoulder fur sits on arm bones!)
    mantle_uv = box_uv(sheet, (8.6, 2.5, 5.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    paint_fur_box(sheet, mantle_uv, RAMP_FUR, direction="down")
    mantle_arm_uv = box_uv(sheet, (4.5, 2.5, 5.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    paint_fur_box(sheet, mantle_arm_uv, RAMP_FUR, direction="down")

    # Chest wolf-clasp / T2 frost-core medallion
    clasp_uv = box_uv(sheet, (3.0, 2.0, 1.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in clasp_uv.items():
        sheet.shade_metal_plate(r, RAMP_SILVER, rivets=False, bevel=True)
    cn = clasp_uv["north"]
    if is_t2:
        sheet.fill_rect(cn, 1, 1, 5, 3, C_ICE_MID, emissive=True)
        sheet.set_px(cn, 2, 1, C_ICE_CORE, emissive=True)
        sheet.set_px(cn, 3, 1, C_ICE_CORE, emissive=True)
        sheet.set_px(cn, 2, 2, C_ICE_HI, emissive=True)
        sheet.set_px(cn, 3, 2, C_ICE_HI, emissive=True)
        sheet.apply_rimlight(cn, [(2, 1), (3, 1), (2, 2), (3, 2)], C_RIM_ICE_1, C_RIM_ICE_2)
    else:
        sheet.set_px(cn, 2, 1, C_ICE_CORE, emissive=True)
        sheet.set_px(cn, 3, 1, C_ICE_HI, emissive=True)
        sheet.apply_rimlight(cn, [(2, 1), (3, 1)], C_RIM_ICE_1, C_RIM_ICE_2)

    # Shorter unified winter cloak/coat-tail attached to armorBody (axis-aligned for Epic Fight safety)
    coat_h = 5.5 if is_t2 else 4.5
    coat_back_uv = box_uv(sheet, (7.6, coat_h, 0.8), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in coat_back_uv.items():
        if f in ("north", "south"):
            paint_quilted_cloth(sheet, r, RAMP_NAVY, trim_ramp=RAMP_SILVER, frost_em=C_ICE_HI if is_t2 else C_ICE_MID)
            _, _, rw, rh = r
            sheet.fill_rect(r, 0, rh - 2, rw, rh, RAMP_FUR[1])
            sheet.hline(r, rh - 1, RAMP_FUR[0])
            sheet.hline(r, rh - 3, RAMP_SILVER[2])
        else:
            sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=False)

    # 3. Legging torso layer (8x4x4)
    ltorso_uv = box_uv(sheet, (8, 4, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in ltorso_uv.items():
        if f == "up" or f == "down":
            sheet.fill_face(r, C_TRANSPARENT)
        else:
            sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=True)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=1, thickness=1)

    # 4. Arms (4x12x4) — shared left/right
    arm_uv = box_uv(sheet, (4, 12, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in arm_uv.items():
        if f in ("up", "down"):
            sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=False)
        else:
            paint_quilted_cloth(sheet, r, RAMP_NAVY)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=16, thickness=1)
            if is_t2:
                sheet.hline(r, 15, C_ICE_MID, 1, 7, emissive=True)
                sheet.apply_rimlight(r, [(x, 15) for x in range(1, 7)], C_RIM_ICE_1, C_RIM_ICE_2)

    cuff_uv = box_uv(sheet, (5.0, 2.0, 5.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    paint_fur_box(sheet, cuff_uv, RAMP_FUR, direction="down")

    # 5. Legs (4x10x4) + side quilted winter skirt panel
    leg_uv = box_uv(sheet, (4, 10, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in leg_uv.items():
        if f in ("up", "down"):
            sheet.fill_face(r, C_TRANSPARENT)
        else:
            paint_quilted_cloth(sheet, r, RAMP_NAVY_DEEP, trim_ramp=RAMP_SILVER)

    skirt_h = 7.0 if is_t2 else 5.5
    skirt_uv = box_uv(sheet, (1.0, skirt_h, 4.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in skirt_uv.items():
        if f in ("east", "west"):
            paint_quilted_cloth(sheet, r, RAMP_NAVY, trim_ramp=RAMP_SILVER, frost_em=C_ICE_HI if is_t2 else C_ICE_MID)
            _, _, rw, rh = r
            sheet.fill_rect(r, 0, rh - 2, rw, rh, RAMP_FUR[1])
            sheet.hline(r, rh - 1, RAMP_FUR[0])
        else:
            sheet.shade_cloth_panel(r, RAMP_NAVY_DEEP, folds=False)

    # 6. Boots (4x5.5x4) + fur cuff + forged silver crampon toe plate
    boot_uv = box_uv(sheet, (4, 5.5, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in boot_uv.items():
        if f == "up":
            sheet.fill_face(r, C_TRANSPARENT)
        elif f == "down":
            sheet.shade_metal_plate(r, RAMP_SILVER, rivets=False, bevel=True)
        else:
            sheet.shade_leather_panel(r, RAMP_COLD_LEATHER, stitched=True)
            sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=8, thickness=1)

    bcuff_uv = box_uv(sheet, (4.8, 1.5, 4.8), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    paint_fur_box(sheet, bcuff_uv, RAMP_FUR, direction="down")

    crampon_uv = box_uv(sheet, (4.5, 2.0, 1.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for r in unique_rects(crampon_uv):
        sheet.shade_metal_plate(r, RAMP_SILVER, rivets=False, bevel=True)
    sheet.set_px(crampon_uv["north"], 4, 1, C_ICE_HI if is_t2 else C_ICE_MID, emissive=True)
    sheet.set_px(crampon_uv["north"], 5, 1, C_ICE_CORE if is_t2 else C_ICE_HI, emissive=True)

    # T2 Glacial Paragon Ice-Crystal Diadem, Shoulder Crests, Arm Bracer Fins, Heel Spurs
    head_extra = []
    body_extra = []
    rarm_extra = []
    larm_extra = []
    rboot_extra = []
    lboot_extra = []
    if is_t2:
        c_big_uv = box_uv(sheet, (1.5, 5.0, 1.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for r in unique_rects(c_big_uv):
            paint_crystal_face(sheet, r, RAMP_ICE, C_ICE_CORE, C_ICE_HI, C_ICE_MID, bright_tip=True)
        c_med_uv = box_uv(sheet, (1.5, 3.5, 1.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for r in unique_rects(c_med_uv):
            paint_crystal_face(sheet, r, RAMP_ICE, C_ICE_CORE, C_ICE_HI, C_ICE_MID, bright_tip=True)
        c_sm_uv = box_uv(sheet, (1.0, 2.5, 1.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for r in unique_rects(c_sm_uv):
            paint_crystal_face(sheet, r, RAMP_ICE, C_ICE_CORE, C_ICE_HI, C_ICE_MID, bright_tip=True)

        # Ice-crystal diadem emerging cleanly from top/sides of fur hood (flared OUTWARD in-game)
        head_extra += [
            make_geo_cube_128([-0.75, 31.8, -4.6], [1.5, 5.0, 1.5], c_big_uv, rotation=[10, 0, 0], pivot=[0, 31.8, -3.8]),
            make_geo_cube_128([-3.2, 31.4, -4.3], [1.5, 3.5, 1.5], c_med_uv, rotation=[8, 0, -24], pivot=[-2.4, 31.4, -3.5]),
            make_geo_cube_128([1.7, 31.4, -4.3], [1.5, 3.5, 1.5], c_med_uv, rotation=[8, 0, 24], pivot=[2.4, 31.4, -3.5]),
            make_geo_cube_128([-4.8, 30.8, -3.2], [1.0, 2.5, 1.0], c_sm_uv, rotation=[4, 0, -40], pivot=[-4.3, 30.8, -2.7]),
            make_geo_cube_128([3.8, 30.8, -3.2], [1.0, 2.5, 1.0], c_sm_uv, rotation=[4, 0, 40], pivot=[4.3, 30.8, -2.7]),
        ]
        # Rear ice-crystal collar ridge cradling the hood tail (swept back + outward in-game)
        body_extra += [
            make_geo_cube_128([-2.9, 23.2, 2.1], [1.5, 3.5, 1.5], c_med_uv, rotation=[24, 0, -20], pivot=[-2.1, 23.2, 2.8]),
            make_geo_cube_128([1.4, 23.2, 2.1], [1.5, 3.5, 1.5], c_med_uv, rotation=[24, 0, 20], pivot=[2.1, 23.2, 2.8]),
        ]
        # Layered ice-crystal shoulder crests fanning OUTWARD in-game (clear of cheeks/face)
        rarm_extra += [
            make_geo_cube_128([-8.4, 23.6, -0.75], [1.5, 5.0, 1.5], c_big_uv, rotation=[8, 0, -28], pivot=[-7.6, 23.6, 0.0]),
            make_geo_cube_128([-9.1, 22.8, -0.6], [1.5, 3.5, 1.5], c_med_uv, rotation=[6, 0, -48], pivot=[-8.3, 22.8, 0.1]),
            make_geo_cube_128([-6.7, 23.3, 0.7], [1.0, 2.5, 1.0], c_sm_uv, rotation=[18, 0, -22], pivot=[-6.2, 23.3, 1.2]),
            # Forearm ice fin flaring outward
            make_geo_cube_128([-8.9, 15.8, -0.5], [1.0, 2.5, 1.0], c_sm_uv, rotation=[0, 0, -22], pivot=[-8.4, 15.8, 0]),
        ]
        larm_extra += [
            make_geo_cube_128([6.9, 23.6, -0.75], [1.5, 5.0, 1.5], c_big_uv, rotation=[8, 0, 28], pivot=[7.6, 23.6, 0.0]),
            make_geo_cube_128([7.6, 22.8, -0.6], [1.5, 3.5, 1.5], c_med_uv, rotation=[6, 0, 48], pivot=[8.3, 22.8, 0.1]),
            make_geo_cube_128([5.7, 23.3, 0.7], [1.0, 2.5, 1.0], c_sm_uv, rotation=[18, 0, 22], pivot=[6.2, 23.3, 1.2]),
            make_geo_cube_128([7.9, 15.8, -0.5], [1.0, 2.5, 1.0], c_sm_uv, rotation=[0, 0, 22], pivot=[8.4, 15.8, 0]),
        ]
        # Heel ice spurs angling back-up
        rboot_extra.append(make_geo_cube_128([-2.5, 1.0, 2.0], [1.0, 2.5, 1.0], c_sm_uv, rotation=[48, 0, 0], pivot=[-2.0, 1.0, 2.2]))
        lboot_extra.append(make_geo_cube_128([1.5, 1.0, 2.0], [1.0, 2.5, 1.0], c_sm_uv, rotation=[48, 0, 0], pivot=[2.0, 1.0, 2.2]))

    head_cubes = [
        make_geo_cube_128([-4, 24, -4], [8, 8, 8], head_uv, inflate=0.52),
        # Thick fluffy 3D wolf-fur ruff framing the face opening (-Z)
        make_geo_cube_128([-4.75, 31.3, -5.0], [9.5, 1.5, 1.5], fur_brow_uv),
        make_geo_cube_128([-5.0, 24.4, -4.9], [1.5, 7.0, 1.5], fur_cheek_uv),
        make_geo_cube_128([3.5, 24.4, -4.9], [1.5, 7.0, 1.5], fur_cheek_uv),
        # Silver frost brow circlet
        make_geo_cube_128([-4.25, 30.2, -4.75], [8.5, 1.0, 1.0], circ_uv),
        # Draped winter hood tail (+Z, angled gently backward)
        make_geo_cube_128([-2.75, 26.2, 3.6], [5.5, 4.5, 3.0], htail1_uv, rotation=[-20, 0, 0], pivot=[0, 30.2, 4.0]),
        make_geo_cube_128([-1.75, 23.4, 5.2], [3.5, 3.5, 2.0], htail2_uv, rotation=[-34, 0, 0], pivot=[0, 26.8, 5.6]),
    ] + head_extra

    coat_y = 12.2 - coat_h
    body_cubes = [
        make_geo_cube_128([-4, 12, -2], [8, 12, 4], body_uv, inflate=0.38),
        # Narrowed wolf-fur collar wrapping chest/neck cleanly inside torso bounds
        make_geo_cube_128([-4.3, 21.8, -2.75], [8.6, 2.5, 5.5], mantle_uv),
        # Center silver wolf clasp / frost-core brooch
        make_geo_cube_128([-1.5, 21.4, -3.25], [3.0, 2.0, 1.0], clasp_uv),
        # Restored unified shorter winter cloak on armorBody (axis-aligned, zero Epic Fight artifacts)
        make_geo_cube_128([-3.8, coat_y, 2.15], [7.6, coat_h, 0.8], coat_back_uv),
    ] + body_extra

    leg_torso_cubes = [
        make_geo_cube_128([-4, 11.2, -2], [8, 4.0, 4], ltorso_uv, inflate=0.32),
    ]

    rarm_cubes = [
        make_geo_cube_128([-8, 12, -2], [4, 12, 4], arm_uv, inflate=0.32),
        # Fur mantle drape aligned flush with torso collar (Y=21.8)
        make_geo_cube_128([-8.5, 21.8, -2.5], [4.5, 2.5, 5.0], mantle_arm_uv),
        # Thick fur wrist cuff
        make_geo_cube_128([-8.5, 13.0, -2.5], [5.0, 2.0, 5.0], cuff_uv),
    ] + rarm_extra

    larm_cubes = [
        make_geo_cube_128([4, 12, -2], [4, 12, 4], arm_uv, inflate=0.32),
        make_geo_cube_128([4.0, 21.8, -2.5], [4.5, 2.5, 5.0], mantle_arm_uv),
        make_geo_cube_128([3.5, 13.0, -2.5], [5.0, 2.0, 5.0], cuff_uv),
    ] + larm_extra

    skirt_y = 11.8 - skirt_h
    rleg_cubes = [
        make_geo_cube_128([-4, 1.5, -2], [4, 10.0, 4], leg_uv, inflate=0.25),
        make_geo_cube_128([-4.7, skirt_y, -2.25], [1.0, skirt_h, 4.5], skirt_uv, rotation=[0, 0, 7], pivot=[-4.2, 11.8, 0]),
    ]
    lleg_cubes = [
        make_geo_cube_128([0, 1.5, -2], [4, 10.0, 4], leg_uv, inflate=0.25),
        make_geo_cube_128([3.7, skirt_y, -2.25], [1.0, skirt_h, 4.5], skirt_uv, rotation=[0, 0, -7], pivot=[4.2, 11.8, 0]),
    ]

    rboot_cubes = [
        make_geo_cube_128([-4, 0, -2], [4, 5.5, 4], boot_uv, inflate=0.45),
        make_geo_cube_128([-4.4, 4.7, -2.4], [4.8, 1.5, 4.8], bcuff_uv),
        make_geo_cube_128([-4.25, 0.0, -3.1], [4.5, 2.0, 1.5], crampon_uv),
    ] + rboot_extra
    lboot_cubes = [
        make_geo_cube_128([0, 0, -2], [4, 5.5, 4], boot_uv, inflate=0.45),
        make_geo_cube_128([-0.4, 4.7, -2.4], [4.8, 1.5, 4.8], bcuff_uv),
        make_geo_cube_128([-0.25, 0.0, -3.1], [4.5, 2.0, 1.5], crampon_uv),
    ] + lboot_extra

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes,
        rleg_cubes, lleg_cubes,
        rboot_cubes, lboot_cubes,
    )
    return bones, sheet


# ==============================================================================
# HEALER ARMOR BUILDER (dawnweaver T1 & celestial_paragon T2)
# ==============================================================================

def build_healer(is_t2: bool):
    sheet = TextureSheet128()

    # 1. Head sleek ivory-and-gold veil-cowl (8x8x8)
    head_uv = box_uv(sheet, (8, 8, 8))
    for f, r in head_uv.items():
        if f == "down":
            sheet.fill_face(r, C_TRANSPARENT)
        elif f == "north":
            # Wide clean transparent face opening framed by sleek ivory veil + gold edge
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=False, ao_top=False, ao_bottom=False)
            clear_rect_transparent(sheet, r, 2, 3, 14, 16)
            sheet.hline(r, 2, RAMP_GOLD[1], 2, 14)
            sheet.hline(r, 1, RAMP_PLUM[2], 1, 15)
            sheet.vline(r, 1, RAMP_GOLD[2], 2, 16)
            sheet.vline(r, 14, RAMP_GOLD[2], 2, 16)
        elif f == "south":
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=True)
            sheet.fill_rect(r, 5, 0, 11, 16, RAMP_PLUM[2])
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=4, start=0, end=16)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=11, start=0, end=16)
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE if is_t2 else C_SUN_HI, em_hi=C_SUN_HI if is_t2 else None, start_y=2, cross_y=7)
        else:
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=True)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=14, start=0, end=16)
            sheet.hline(r, 13, RAMP_PLUM[2], 0, 16)
            if f == "up":
                sheet.fill_rect(r, 5, 0, 11, 16, RAMP_PLUM[2])
                sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=4)
                sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=11)

    # Compact pointed clerical mitre-crest (2 sleek gold-and-ivory tiers on brow)
    mitre1_uv = box_uv(sheet, (5.0, 2.0, 1.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in mitre1_uv.items():
        if f in ("north", "south"):
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=False)
            sheet.border_rect(r, RAMP_GOLD[1])
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE, em_hi=C_SUN_HI, start_y=1, cross_y=2)
        else:
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
    mitre2_uv = box_uv(sheet, (3.0, 1.5, 1.2), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in mitre2_uv.items():
        if f in ("north", "south"):
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=False)
            sheet.border_rect(r, RAMP_GOLD[0])
            sheet.set_px(r, 2, 1, C_SUN_CORE, emissive=True)
            sheet.set_px(r, 3, 1, C_SUN_HI, emissive=True)
            sheet.apply_rimlight(r, [(2, 1), (3, 1)], C_RIM_SUN_1, C_RIM_SUN_2)
        else:
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)

    # Sleek golden circlet encircling brow
    circ_uv = box_uv(sheet, (8.5, 1.0, 1.0), symmetric=True, share_back=True)
    for r in unique_rects(circ_uv):
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=0, thickness=2)
    sheet.set_px(circ_uv["north"], 8, 0, C_SUN_CORE, emissive=True)
    sheet.set_px(circ_uv["north"], 8, 1, C_SUN_HI, emissive=True)

    # Flowing veil strips down the back (+Z), clamped above torso so head pitch never clips chest
    veil_h = 7.4 if is_t2 else 6.8
    veil_c_uv = box_uv(sheet, (4.5, veil_h, 0.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in veil_c_uv.items():
        if f in ("north", "south"):
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=4, em_col=C_SUN_HI if is_t2 else None)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=0)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=r[2] - 1)
        else:
            sheet.fill_face(r, RAMP_GOLD[2])
    veil_s_uv = box_uv(sheet, (1.5, veil_h - 1.0, 0.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in veil_s_uv.items():
        if f in ("north", "south"):
            sheet.shade_cloth_panel(r, RAMP_PLUM, folds=False)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=1)
            sheet.hline(r, r[3] - 2, C_SUN_HI if is_t2 else RAMP_GOLD[0], emissive=is_t2)
        else:
            sheet.fill_face(r, RAMP_GOLD[2])

    # 2. Body liturgical ivory robe (8x12x4)
    body_uv = box_uv(sheet, (8, 12, 4))
    for f, r in body_uv.items():
        if f in ("up", "down"):
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=False)
        elif f == "north":
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=3)
            # Royal plum & gold scapular tabard stripe down center
            sheet.fill_rect(r, 5, 0, 11, 24, RAMP_PLUM[2])
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=4, start=0, end=24)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=11, start=0, end=24)
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE, em_hi=C_SUN_HI, start_y=2, cross_y=8)
            # Cincture belt band at ry=18..21
            sheet.fill_rect(r, 0, 18, 16, 21, RAMP_GOLD[2])
            sheet.hline(r, 18, RAMP_GOLD[0])
            sheet.hline(r, 20, RAMP_GOLD[4])
        elif f == "south":
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=3)
            sheet.fill_rect(r, 5, 0, 11, 24, RAMP_PLUM[2])
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=4, start=0, end=24)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=11, start=0, end=24)
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE if is_t2 else C_SUN_HI, em_hi=C_SUN_HI, start_y=2, cross_y=10)
            sheet.fill_rect(r, 0, 18, 16, 21, RAMP_GOLD[2])
        else:
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=3)
            sheet.fill_rect(r, 0, 18, 8, 21, RAMP_GOLD[2])

    # Standing gilded clerical collar
    collar_uv = box_uv(sheet, (9.0, 2.0, 1.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for r in unique_rects(collar_uv):
        sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
        sheet.hline(r, 2, RAMP_PLUM[2], 1, max(2, r[2] - 1))

    # Hanging liturgical scapular panels split onto leg bones so they swing with walking
    ban_h = 8.5 if is_t2 else 6.8
    banner_uv = box_uv(sheet, (2.2, ban_h, 0.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in banner_uv.items():
        if f in ("north", "south"):
            sheet.shade_cloth_panel(r, RAMP_PLUM, folds=True)
            sheet.border_rect(r, RAMP_GOLD[1], top=False, bottom=True, left=True, right=True)
            sheet.hline(r, r[3] - 2, RAMP_IVORY[1], 1, r[2] - 1)
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE if is_t2 else C_SUN_HI, em_hi=C_SUN_HI if is_t2 else None, start_y=2, cross_y=r[3] // 2)
        else:
            sheet.fill_face(r, RAMP_GOLD[2])

    # Waist sun-reliquary orb (bezel + glowing sun gem)
    orb_uv = box_uv(sheet, (3.0, 2.5, 1.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for r in unique_rects(orb_uv):
        sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
    paint_sun_core_plate(sheet, orb_uv["north"], RAMP_GOLD, RAMP_PLUM)

    # Winged gilded pauldron-mantle (NO fur!)
    pauldron_uv = box_uv(sheet, (5.0, 2.0, 5.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in pauldron_uv.items():
        if f == "down":
            sheet.shade_cloth_panel(r, RAMP_PLUM, folds=False)
        else:
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
            if f in ("east", "west", "up"):
                sheet.hline(r, r[3] // 2, RAMP_IVORY[0], 1, r[2] - 1)
                if is_t2 and f in ("east", "west"):
                    sheet.set_px(r, r[2] // 2, r[3] // 2, C_SUN_CORE, emissive=True)
    pw_uv = box_uv(sheet, (2.5, 1.5, 4.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for r in unique_rects(pw_uv):
        paint_gold_feather_blade(sheet, r, RAMP_GOLD, RAMP_IVORY, em_hi=C_SUN_HI if is_t2 else None, em_core=C_SUN_CORE if is_t2 else None)

    # 3. Legging torso layer
    ltorso_uv = box_uv(sheet, (8, 4, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in ltorso_uv.items():
        if f in ("up", "down"):
            sheet.fill_face(r, C_TRANSPARENT)
        else:
            sheet.shade_cloth_panel(r, RAMP_PLUM, folds=False)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=1, thickness=1)

    # 4. Wide ceremonial arms (4x12x4) + plum-and-gold hanging prayer ribbons
    arm_uv = box_uv(sheet, (4, 12, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in arm_uv.items():
        if f in ("up", "down"):
            sheet.shade_cloth_panel(r, RAMP_IVORY, folds=False)
        else:
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=4)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=10, thickness=1)
            if is_t2:
                sheet.hline(r, 17, C_SUN_HI, 1, 7, emissive=True)
                sheet.apply_rimlight(r, [(x, 17) for x in range(1, 7)], C_RIM_SUN_1, C_RIM_SUN_2)

    stole_h = 4.5 if is_t2 else 4.0
    stole_uv = box_uv(sheet, (0.5, stole_h, 2.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in stole_uv.items():
        if f in ("east", "west"):
            sheet.shade_cloth_panel(r, RAMP_PLUM, folds=False)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=0)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=r[2] - 1)
            sheet.hline(r, r[3] - 2, C_SUN_HI if is_t2 else RAMP_GOLD[0], emissive=is_t2)
        else:
            sheet.fill_face(r, RAMP_GOLD[2])

    # 5. Pleated liturgical robe-skirt legs (4x10x4) + outer pleated side drapes
    leg_uv = box_uv(sheet, (4, 10, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in leg_uv.items():
        if f in ("up", "down"):
            sheet.fill_face(r, C_TRANSPARENT)
        else:
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=5, em_col=C_SUN_HI if is_t2 else None)

    drape_h = 7.5 if is_t2 else 6.0
    drape_uv = box_uv(sheet, (0.8, drape_h, 4.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in drape_uv.items():
        if f in ("east", "west"):
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=4, em_col=C_SUN_CORE if is_t2 else None)
        else:
            sheet.fill_face(r, RAMP_GOLD[2])

    # 6. Gilded sanctuary greaves/boots (4x5.5x4) + sunlit front clasp
    boot_uv = box_uv(sheet, (4, 5.5, 4), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in boot_uv.items():
        if f == "up":
            sheet.fill_face(r, C_TRANSPARENT)
        elif f == "down":
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
        else:
            sheet.shade_metal_plate(r, RAMP_IVORY, rivets=False, bevel=True)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=0, thickness=2)
            sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=9, thickness=2)
            if f == "north":
                sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=3, start=1, end=10)
                sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=False, pos=4, start=1, end=10)
                sheet.set_px(r, 3, 4, C_SUN_CORE if is_t2 else C_SUN_HI, emissive=True)
                sheet.set_px(r, 4, 4, C_SUN_HI, emissive=True)

    # T2 Celestial Paragon Extras: Sun-Ray Crown + Floating Segmented Golden Halo + Seraphic Shoulder-Wings + Chest Sun-Crest
    head_extra = []
    body_extra = []
    if is_t2:
        # Compact sun-ray crown spikes framing the smaller mitre (fanned OUTWARD in-game)
        ray_uv = box_uv(sheet, (0.8, 1.8, 0.5), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for r in unique_rects(ray_uv):
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=False)
            sheet.hline(r, 0, C_SUN_CORE, emissive=True)
            sheet.hline(r, 1, C_SUN_HI, emissive=True)
        head_extra += [
            make_geo_cube_128([-0.4, 34.0, -3.6], [0.8, 1.8, 0.5], ray_uv),
            make_geo_cube_128([-2.1, 33.3, -3.6], [0.8, 1.8, 0.5], ray_uv, rotation=[0, 0, -26], pivot=[-1.7, 33.3, -3.35]),
            make_geo_cube_128([1.3, 33.3, -3.6], [0.8, 1.8, 0.5], ray_uv, rotation=[0, 0, 26], pivot=[1.7, 33.3, -3.35]),
            make_geo_cube_128([-3.6, 32.0, -3.3], [0.8, 1.8, 0.5], ray_uv, rotation=[0, 0, -50], pivot=[-3.2, 32.0, -3.05]),
            make_geo_cube_128([2.8, 32.0, -3.3], [0.8, 1.8, 0.5], ray_uv, rotation=[0, 0, 50], pivot=[3.2, 32.0, -3.05]),
        ]

        # Floating horizontal octagonal golden halo levitating ABOVE the head (Y=36.8, rotY=+ang verified via bytecode)
        halo_uv = box_uv(sheet, (3.4, 0.8, 0.8), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for f, r in halo_uv.items():
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=False)
            sheet.hline(r, 0, C_SUN_CORE, 1, max(2, r[2] - 1), emissive=True)
            if r[3] >= 2:
                sheet.hline(r, 1, C_SUN_HI, 0, r[2], emissive=True)
        halo_cy = 36.8
        halo_rad = 4.0
        for i in range(8):
            ang = i * 45.0
            ar = math.radians(ang)
            hx = math.sin(ar) * halo_rad
            hz = math.cos(ar) * halo_rad
            head_extra.append(
                make_geo_cube_128(
                    [hx - 1.7, halo_cy - 0.4, hz - 0.4],
                    [3.4, 0.8, 0.8],
                    halo_uv,
                    rotation=[0, ang, 0],
                    pivot=[hx, halo_cy, hz],
                )
            )

        # Sleek golden Back Sun-Reliquary Crest centered on spine (|X| <= 2.2, zero arm clipping)
        back_sun_uv = box_uv(sheet, (4.4, 4.4, 0.9), symmetric=True, share_caps=True, share_sides=True, share_back=False)
        for f, r in back_sun_uv.items():
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
        paint_sun_core_plate(sheet, back_sun_uv["south"], RAMP_GOLD, RAMP_PLUM)
        body_extra.append(make_geo_cube_128([-2.2, 17.6, 2.25], [4.4, 4.4, 0.9], back_sun_uv))

        # Radiant sun-crest chest core
        chest_sun_uv = box_uv(sheet, (4.0, 4.0, 1.0), symmetric=True, share_caps=True, share_sides=True, share_back=True)
        for r in unique_rects(chest_sun_uv):
            sheet.shade_metal_plate(r, RAMP_GOLD, rivets=False, bevel=True)
        paint_sun_core_plate(sheet, chest_sun_uv["north"], RAMP_GOLD, RAMP_PLUM)
        body_extra.append(make_geo_cube_128([-2.0, 17.6, -3.15], [4.0, 4.0, 1.0], chest_sun_uv))

    head_cubes = [
        make_geo_cube_128([-4, 24, -4], [8, 8, 8], head_uv, inflate=0.45),
        # Sleek golden brow circlet
        make_geo_cube_128([-4.25, 29.8, -4.65], [8.5, 1.0, 1.0], circ_uv),
        # Compact pointed clerical mitre-crest
        make_geo_cube_128([-2.5, 31.0, -4.1], [5.0, 2.0, 1.5], mitre1_uv, rotation=[-6, 0, 0], pivot=[0, 31.0, -3.35]),
        make_geo_cube_128([-1.5, 32.8, -3.9], [3.0, 1.5, 1.2], mitre2_uv, rotation=[-6, 0, 0], pivot=[0, 32.8, -3.3]),
        # Flowing veil strips down the back (+Z, clamped above torso)
        make_geo_cube_128([-2.25, 30.6 - veil_h, 4.15], [4.5, veil_h, 0.5], veil_c_uv, rotation=[-9, 0, 0], pivot=[0, 30.6, 4.35]),
        make_geo_cube_128([-4.0, 30.6 - (veil_h - 1.0), 4.05], [1.5, veil_h - 1.0, 0.5], veil_s_uv, rotation=[-11, 0, 5], pivot=[-3.25, 30.6, 4.25]),
        make_geo_cube_128([2.5, 30.6 - (veil_h - 1.0), 4.05], [1.5, veil_h - 1.0, 0.5], veil_s_uv, rotation=[-11, 0, -5], pivot=[3.25, 30.6, 4.25]),
    ] + head_extra

    # Unified shorter liturgical back cloak on armorBody (matching glacial_paragon, axis-aligned)
    back_h = 5.5 if is_t2 else 4.5
    back_cloak_uv = box_uv(sheet, (6.6, back_h, 0.7), symmetric=True, share_caps=True, share_sides=True, share_back=True)
    for f, r in back_cloak_uv.items():
        if f in ("north", "south"):
            paint_pleated_liturgical_cloth(sheet, r, RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, plum_band_h=3, em_col=C_SUN_HI if is_t2 else None)
            sheet.border_rect(r, RAMP_GOLD[1], top=False, bottom=True, left=True, right=True)
            paint_gold_cross_filigree(sheet, r, RAMP_GOLD, em_core=C_SUN_CORE if is_t2 else C_SUN_HI, em_hi=C_SUN_HI if is_t2 else None, start_y=1, cross_y=max(2, r[3] // 2 - 1))
        else:
            sheet.fill_face(r, RAMP_GOLD[2])

    ban_y = 12.0 - ban_h
    body_cubes = [
        make_geo_cube_128([-4, 12, -2], [8, 12, 4], body_uv, inflate=0.32),
        # Standing gilded clerical collar (axis-aligned back wrap)
        make_geo_cube_128([-4.5, 23.0, 1.9], [9.0, 2.0, 1.0], collar_uv),
        # Waist sun-reliquary orb
        make_geo_cube_128([-1.5, 12.2, -3.0], [3.0, 2.5, 1.0], orb_uv),
        # Restored unified shorter liturgical back cloak (axis-aligned)
        make_geo_cube_128([-3.3, 12.2 - back_h, 2.15], [6.6, back_h, 0.7], back_cloak_uv),
    ] + body_extra

    leg_torso_cubes = [
        make_geo_cube_128([-4, 11.2, -2], [8, 4.0, 4], ltorso_uv, inflate=0.28),
    ]

    stole_y = 16.5 - stole_h
    rarm_cubes = [
        make_geo_cube_128([-8, 12, -2], [4, 12, 4], arm_uv, inflate=0.30),
        # Winged gilded pauldron-mantle
        make_geo_cube_128([-8.6, 21.8, -2.5], [5.0, 2.0, 5.0], pauldron_uv, rotation=[0, 0, -14], pivot=[-6.0, 22.8, 0]),
        make_geo_cube_128([-10.2, 22.8, -2.25], [2.5, 1.5, 4.5], pw_uv, rotation=[0, 0, -28], pivot=[-8.0, 23.2, 0]),
        # Hanging plum-and-gold prayer ribbon (clamped >= 12.0 so it never dangles below hand)
        make_geo_cube_128([-8.65, stole_y, -1.0], [0.5, stole_h, 2.0], stole_uv, rotation=[0, 0, 5], pivot=[-8.4, 16.5, 0]),
    ]
    larm_cubes = [
        make_geo_cube_128([4, 12, -2], [4, 12, 4], arm_uv, inflate=0.30),
        make_geo_cube_128([3.6, 21.8, -2.5], [5.0, 2.0, 5.0], pauldron_uv, rotation=[0, 0, 14], pivot=[6.0, 22.8, 0]),
        make_geo_cube_128([7.7, 22.8, -2.25], [2.5, 1.5, 4.5], pw_uv, rotation=[0, 0, 28], pivot=[8.0, 23.2, 0]),
        make_geo_cube_128([8.15, stole_y, -1.0], [0.5, stole_h, 2.0], stole_uv, rotation=[0, 0, -5], pivot=[8.4, 16.5, 0]),
    ]

    drape_y = 11.8 - drape_h
    rleg_cubes = [
        make_geo_cube_128([-4, 1.5, -2], [4, 10.0, 4], leg_uv, inflate=0.25),
        make_geo_cube_128([-4.6, drape_y, -2.25], [0.8, drape_h, 4.5], drape_uv, rotation=[0, 0, 6], pivot=[-4.2, 11.8, 0]),
        # Split front liturgical scapular panel attached to leg bone (back cloak is now unified on armorBody)
        make_geo_cube_128([-2.3, ban_y, -2.62], [2.2, ban_h, 0.5], banner_uv, rotation=[7, 0, 0], pivot=[-1.2, 12.0, -2.35]),
    ]
    lleg_cubes = [
        make_geo_cube_128([0, 1.5, -2], [4, 10.0, 4], leg_uv, inflate=0.25),
        make_geo_cube_128([3.8, drape_y, -2.25], [0.8, drape_h, 4.5], drape_uv, rotation=[0, 0, -6], pivot=[4.2, 11.8, 0]),
        make_geo_cube_128([0.1, ban_y, -2.62], [2.2, ban_h, 0.5], banner_uv, rotation=[7, 0, 0], pivot=[1.2, 12.0, -2.35]),
    ]

    rboot_cubes = [make_geo_cube_128([-4, 0, -2], [4, 5.5, 4], boot_uv, inflate=0.42)]
    lboot_cubes = [make_geo_cube_128([0, 0, -2], [4, 5.5, 4], boot_uv, inflate=0.42)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes,
        rleg_cubes, lleg_cubes,
        rboot_cubes, lboot_cubes,
    )
    return bones, sheet


# ==============================================================================
# 16 BESPOKE 16x16 DARK-OUTLINED ITEM ICONS
# ==============================================================================

def _draw_cryo_helm(im: Image.Image, is_t2: bool):
    # Fur-framed winter cowl hood (optionally crowned with glacial ice spires)
    for y in range(5, 13):
        x0 = 3 if y in (5, 12) else 2
        x1 = 13 if y in (5, 12) else 14
        for x in range(x0, x1):
            col = ramp_shade(RAMP_NAVY, (x - 2) / 11.0, (y - 5) / 7.0)
            pset(im, x, y, col)
    # Dark hollow face inside
    for y in range(7, 12):
        for x in range(5, 11):
            pset(im, x, y, (14, 18, 28, 255))
    # Fluffy wolf-fur ruff framing face opening
    for x in range(4, 12):
        pset(im, x, 6, RAMP_FUR[0 if x % 2 == 0 else 1])
    for y in range(7, 13):
        pset(im, 4, y, RAMP_FUR[1 if y % 2 else 0])
        pset(im, 11, y, RAMP_FUR[2 if y % 2 else 1])
    for x in range(5, 11):
        pset(im, x, 12, RAMP_FUR[2 if x % 2 else 1])
    # Silver circlet gem on brow
    for x in range(5, 11):
        pset(im, x, 5, RAMP_SILVER[1 if x in (7, 8) else 2])
    pset(im, 7, 5, C_ICE_CORE if is_t2 else C_ICE_HI)
    pset(im, 8, 5, C_ICE_HI)
    # Glowing eyes inside hood
    pset(im, 6, 9, C_ICE_CORE if is_t2 else C_ICE_HI)
    pset(im, 9, 9, C_ICE_CORE if is_t2 else C_ICE_HI)
    # T2 dramatic faceted glacial ice crown
    if is_t2:
        for y, c in ((4, C_ICE_MID), (3, C_ICE_HI), (2, C_ICE_CORE), (1, C_ICE_CORE)):
            pset(im, 7, y, c)
            if y >= 3:
                pset(im, 8, y, RAMP_ICE[1])
        pset(im, 4, 4, C_ICE_HI)
        pset(im, 3, 3, C_ICE_CORE)
        pset(im, 5, 4, RAMP_ICE[2])
        pset(im, 11, 4, C_ICE_HI)
        pset(im, 12, 3, C_ICE_CORE)
        pset(im, 10, 4, RAMP_ICE[2])


def _draw_cryo_chest(im: Image.Image, is_t2: bool):
    # Tailored navy double-breasted coat + massive white-silver wolf-fur mantle
    for y in range(4, 14):
        x0 = 4 if y >= 10 else 3
        x1 = 12 if y >= 10 else 13
        for x in range(x0, x1):
            col = ramp_shade(RAMP_NAVY, (x - 3) / 10.0, (y - 4) / 9.0)
            pset(im, x, y, col)
    # Sleeves
    for y in range(5, 11):
        pset(im, 2, y, RAMP_NAVY[2])
        pset(im, 13, y, RAMP_NAVY[3])
    # Fur wrist cuffs
    for x in (2, 3):
        pset(im, x, 10, RAMP_FUR[1])
    for x in (12, 13):
        pset(im, x, 10, RAMP_FUR[2])
    # Plush shoulder wolf-fur mantle / pelisse
    for y in (3, 4, 5):
        for x in range(2 if y >= 4 else 3, 14 if y >= 4 else 13):
            idx = 0 if (y == 3 and x % 2 == 0) else (1 if y == 4 else 2)
            if y == 5 and x in (6, 7, 8, 9):
                continue
            pset(im, x, y, RAMP_FUR[idx])
    # Silver frog-clasps & vertical stole
    for y in range(6, 13):
        pset(im, 7, y, RAMP_SILVER[2])
        pset(im, 8, y, RAMP_SILVER[1])
    for cy in (7, 9):
        for x in (5, 6, 9, 10):
            pset(im, x, cy, RAMP_SILVER[1 if x in (6, 9) else 2])
    # Belt & fur hem
    for x in range(4, 12):
        pset(im, x, 11, RAMP_COLD_LEATHER[2])
        pset(im, x, 13, RAMP_FUR[1 if x % 2 else 2])
    pset(im, 7, 11, C_ICE_CORE if is_t2 else C_ICE_HI)
    pset(im, 8, 11, C_ICE_HI)
    # T2 ice-crystal shoulder crests & glowing chest clasp
    if is_t2:
        pset(im, 7, 5, C_ICE_CORE)
        pset(im, 8, 5, C_ICE_CORE)
        pset(im, 7, 6, C_ICE_HI)
        pset(im, 8, 6, C_ICE_HI)
        pset(im, 2, 2, C_ICE_CORE)
        pset(im, 3, 2, C_ICE_HI)
        pset(im, 1, 3, C_ICE_MID)
        pset(im, 13, 2, C_ICE_CORE)
        pset(im, 12, 2, C_ICE_HI)
        pset(im, 14, 3, C_ICE_MID)


def _draw_cryo_legs(im: Image.Image, is_t2: bool):
    # Waist band
    for x in range(4, 12):
        pset(im, x, 2, RAMP_COLD_LEATHER[2])
        pset(im, x, 3, RAMP_NAVY[1])
    pset(im, 7, 2, RAMP_SILVER[0])
    pset(im, 8, 2, RAMP_SILVER[1])
    # Split quilted winter coat skirt panels
    for y in range(4, 13):
        for x in range(3, 13):
            if y >= 8 and x in (7, 8):
                continue
            col = ramp_shade(RAMP_NAVY if x in (3, 4, 11, 12) else RAMP_NAVY_DEEP, (x - 3) / 10.0, (y - 4) / 8.0)
            pset(im, x, y, col)
    # Silver vertical trim + fur hem
    for y in range(4, 12):
        pset(im, 4, y, RAMP_SILVER[2])
        pset(im, 11, y, RAMP_SILVER[3])
    for x in (3, 4, 5, 6, 9, 10, 11, 12):
        pset(im, x, 12, RAMP_FUR[0 if x % 2 == 0 else 1])
    if is_t2:
        for x in (5, 10):
            pset(im, x, 10, C_ICE_HI)
            pset(im, x, 11, C_ICE_MID)


def _draw_cryo_boots(im: Image.Image, is_t2: bool):
    for sx in (2, 9):
        # Fur top cuff
        for x in range(sx, sx + 5):
            pset(im, x, 5, RAMP_FUR[0 if x % 2 == 0 else 1])
            pset(im, x, 6, RAMP_FUR[2])
        # Boot shaft
        for y in range(7, 12):
            for x in range(sx, sx + 4):
                pset(im, x, y, ramp_shade(RAMP_COLD_LEATHER, (x - sx) / 4.0, (y - 7) / 5.0))
        # Forged silver crampon toe plate
        toe_x = sx - 1 if sx == 2 else sx + 1
        for x in range(sx, sx + 5):
            pset(im, x, 12, RAMP_SILVER[1 if x == sx + 1 else 2])
            pset(im, x, 13, RAMP_SILVER[3])
        pset(im, sx + (0 if sx == 2 else 4), 12, C_ICE_CORE if is_t2 else C_ICE_HI)
        if is_t2:
            pset(im, sx + 2, 9, C_ICE_HI)
            pset(im, sx + 2, 10, C_ICE_MID)


def _draw_healer_helm(im: Image.Image, is_t2: bool):
    # Optional T2 floating radiant golden halo behind head
    if is_t2:
        for x in range(4, 12):
            pset(im, x, 1, C_SUN_CORE if x in (6, 7, 8, 9) else C_SUN_HI)
        for y in range(2, 7):
            pset(im, 2, y, C_SUN_HI if y in (2, 3) else RAMP_GOLD[1])
            pset(im, 13, y, C_SUN_HI if y in (2, 3) else RAMP_GOLD[1])
        pset(im, 3, 2, C_SUN_CORE)
        pset(im, 12, 2, C_SUN_CORE)
    # Tall pointed clerical ivory-and-gold mitre
    for y in range(2, 8):
        half = min(4, max(1, (y - 1)))
        for x in range(8 - half, 8 + half):
            col = RAMP_GOLD[1] if x in (8 - half, 7 + half) or y == 7 else ramp_shade(RAMP_IVORY, (x - 4) / 8.0, (y - 2) / 6.0)
            pset(im, x, y, col)
    # Sun-gold cross inlay on mitre
    pset(im, 7, 4, C_SUN_CORE)
    pset(im, 8, 4, C_SUN_HI)
    pset(im, 7, 5, C_SUN_HI)
    pset(im, 7, 6, RAMP_GOLD[0])
    # Veil-cowl sides framing open face
    for y in range(7, 13):
        pset(im, 4, y, RAMP_IVORY[1])
        pset(im, 11, y, RAMP_IVORY[2])
        pset(im, 3, y, RAMP_PLUM[2])
        pset(im, 12, y, RAMP_PLUM[3])
    # Open hollow face
    for y in range(8, 12):
        for x in range(5, 11):
            pset(im, x, y, (28, 22, 32, 255))
    # Flowing veil bottoms
    pset(im, 3, 13, RAMP_GOLD[1])
    pset(im, 12, 13, RAMP_GOLD[1])


def _draw_healer_chest(im: Image.Image, is_t2: bool):
    # Optional T2 seraphic golden shoulder wings swept behind
    if is_t2:
        for (x, y, c) in (
            (1, 2, C_SUN_CORE), (2, 2, RAMP_GOLD[0]), (1, 3, RAMP_GOLD[1]), (2, 3, RAMP_IVORY[0]),
            (1, 5, RAMP_GOLD[1]), (2, 5, RAMP_IVORY[1]), (14, 2, C_SUN_CORE), (13, 2, RAMP_GOLD[0]),
            (14, 3, RAMP_GOLD[1]), (13, 3, RAMP_IVORY[0]), (14, 5, RAMP_GOLD[1]), (13, 5, RAMP_IVORY[1]),
        ):
            pset(im, x, y, c)
    # Liturgical ivory robe torso
    for y in range(4, 14):
        x0 = 4 if y >= 10 else 3
        x1 = 12 if y >= 10 else 13
        for x in range(x0, x1):
            pset(im, x, y, ramp_shade(RAMP_IVORY, (x - 3) / 10.0, (y - 4) / 9.0))
    # Royal plum scapular tabard center
    for y in range(4, 14):
        for x in (6, 7, 8, 9):
            pset(im, x, y, RAMP_PLUM[1 if y < 7 else 2])
        pset(im, 5, y, RAMP_GOLD[2])
        pset(im, 10, y, RAMP_GOLD[2])
    # Gold cross / T2 radiant sun core
    for y in range(5, 11):
        pset(im, 7, y, RAMP_GOLD[0])
        pset(im, 8, y, RAMP_GOLD[1])
    for x in (6, 7, 8, 9):
        pset(im, x, 7, RAMP_GOLD[1])
    if is_t2:
        pset(im, 7, 6, C_SUN_CORE)
        pset(im, 8, 6, C_SUN_HI)
        pset(im, 7, 7, C_SUN_CORE)
        pset(im, 8, 7, C_SUN_CORE)
    # Winged gilded pauldron-mantle
    for x in (2, 3, 4, 5):
        pset(im, x, 3, RAMP_GOLD[0 if x in (2, 3) else 1])
        pset(im, x, 4, RAMP_GOLD[2])
    for x in (10, 11, 12, 13):
        pset(im, x, 3, RAMP_GOLD[0 if x in (12, 13) else 1])
        pset(im, x, 4, RAMP_GOLD[2])
    # Waist sun-reliquary orb
    pset(im, 7, 11, C_SUN_CORE)
    pset(im, 8, 11, C_SUN_HI)
    # Prayer ribbon cuffs
    for x in (2, 13):
        for y in range(7, 11):
            pset(im, x, y, RAMP_PLUM[2] if y < 10 else RAMP_GOLD[1])


def _draw_healer_legs(im: Image.Image, is_t2: bool):
    # Plum & gold cincture
    for x in range(4, 12):
        pset(im, x, 2, RAMP_GOLD[1 if x in (7, 8) else 2])
        pset(im, x, 3, RAMP_PLUM[2])
    # Pleated ivory & royal plum liturgical robe-skirt
    for y in range(4, 13):
        for x in range(3, 13):
            if y >= 10 and x in (7, 8):
                continue
            in_plum = y >= 9 or x in (7, 8)
            r = RAMP_PLUM if in_plum else RAMP_IVORY
            pset(im, x, y, r[1 if x % 2 == 0 else 2])
    # Gold vertical banding & sunlit hem
    for y in range(4, 13):
        pset(im, 3, y, RAMP_GOLD[2])
        pset(im, 12, y, RAMP_GOLD[2])
    for x in range(3, 13):
        if x not in (7, 8):
            pset(im, x, 9, RAMP_GOLD[0 if is_t2 else 1])
            pset(im, x, 12, C_SUN_HI if (is_t2 and x % 2 == 0) else RAMP_GOLD[1])


def _draw_healer_boots(im: Image.Image, is_t2: bool):
    for sx in (2, 9):
        # Gilded sanctuary greave with plum cuff trim and sunlit clasp
        for x in range(sx, sx + 4):
            pset(im, x, 5, RAMP_GOLD[0 if x == sx else 1])
            pset(im, x, 6, RAMP_PLUM[2])
        for y in range(7, 12):
            for x in range(sx, sx + 4):
                pset(im, x, y, RAMP_GOLD[1] if x == sx + 1 else RAMP_IVORY[1 if y < 9 else 2])
        for x in range(sx, sx + 5):
            pset(im, x, 12, RAMP_GOLD[1 if x != sx + 4 else 0])
            pset(im, x, 13, RAMP_GOLD[4])
        pset(im, sx + 1, 9, C_SUN_CORE if is_t2 else C_SUN_HI)
        if is_t2:
            pset(im, sx + (0 if sx == 2 else 4), 5, C_SUN_CORE)
            pset(im, sx + (0 if sx == 2 else 4), 6, C_SUN_HI)


def main():
    configs = [
        ("frostweaver", build_cryomancer, False, _draw_cryo_helm, _draw_cryo_chest, _draw_cryo_legs, _draw_cryo_boots),
        ("glacial_paragon", build_cryomancer, True, _draw_cryo_helm, _draw_cryo_chest, _draw_cryo_legs, _draw_cryo_boots),
        ("dawnweaver", build_healer, False, _draw_healer_helm, _draw_healer_chest, _draw_healer_legs, _draw_healer_boots),
        ("celestial_paragon", build_healer, True, _draw_healer_helm, _draw_healer_chest, _draw_healer_legs, _draw_healer_boots),
    ]
    for name, builder, is_t2, dh, dc, dl, db in configs:
        bones, sheet = builder(is_t2)
        icons = make_slot_icons_helper(
            lambda im, fn=dh, t=is_t2: fn(im, t),
            lambda im, fn=dc, t=is_t2: fn(im, t),
            lambda im, fn=dl, t=is_t2: fn(im, t),
            lambda im, fn=db, t=is_t2: fn(im, t),
            name,
        )
        stats = save_armor_set(name, bones, sheet, icons, has_emissive=True)
        print(
            f"[OK] {stats['name']}: cubes={stats['cubes']}, "
            f"density=[{stats['min_density']}, {stats['max_density']}] px/unit, "
            f"atlas={stats['usage_pct']}% ({stats['used_rows']}/128 rows)"
        )


if __name__ == "__main__":
    main()
