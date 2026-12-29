#!/usr/bin/env python3
"""
Builds 4 high-craft native 128x128 (uniform 2 px/unit) Endgame Mage armor sets:
  - Electromancer (stormweaver T1 / high_voltage_paragon T2):
      High-fantasy Lightning Archmage — midnight storm navy silk, royal violet lapels,
      braided silver-platinum filigree, faceted storm-crystal brooch, lightning runes.
      ZERO steampunk (no copper/brass/brown leather/goggles).
  - Pyromancer (cinderweaver T1 / infernal_paragon T2):
      Victorian Steampunk Fire-Artificer — tall sleek velvet Top Hat with crimson silk
      band & brass goggles (T2: pressure gauge + taller steam vents), charcoal frock-coat
      over royal-crimson waistcoat with brass buttons & pocket-watch chain, octagonal brass
      ember medallion, tailored frock-coat tail, epaulette pauldrons, T2 twin back boiler.

Epic Fight safe: ZERO rotated cubes in armorBody below Y=22.5, NO hoods/masks covering face.
"""

from __future__ import annotations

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
    save_armor_set,
)

# ---------------------------------------------------------------------------
# ELECTROMANCER PALETTES (Silk, Royal Violet, Platinum Silver, Lightning)
# ---------------------------------------------------------------------------
RAMP_STORM_NAVY = (
    (54, 72, 114, 255),
    (36, 50, 84, 255),
    (24, 34, 60, 255),
    (15, 22, 42, 255),
    (9, 13, 28, 255),
)
RAMP_STORM_VIOLET = (
    (108, 80, 166, 255),
    (80, 56, 130, 255),
    (56, 38, 96, 255),
    (36, 22, 66, 255),
    (20, 12, 42, 255),
)
RAMP_STORM_SILVER = (
    (206, 218, 236, 255),
    (160, 176, 202, 255),
    (112, 128, 158, 255),
    (72, 86, 112, 255),
    (40, 50, 70, 255),
)
C_LIGHT_CORE = (242, 254, 255, 255)
C_LIGHT_HI = (132, 238, 255, 255)
C_LIGHT_MID = (56, 192, 246, 255)
C_RIM_LIGHT_1 = (40, 92, 128, 255)
C_RIM_LIGHT_2 = (24, 54, 84, 255)

# ---------------------------------------------------------------------------
# PYROMANCER PALETTES (Victorian Velvet, Royal Crimson, Gunmetal, Brass, Copper)
# ---------------------------------------------------------------------------
RAMP_VELVET = (
    (76, 70, 78, 255),
    (54, 49, 56, 255),
    (36, 33, 39, 255),
    (24, 21, 27, 255),
    (14, 12, 17, 255),
)
RAMP_CRIMSON = (
    (208, 62, 68, 255),
    (168, 36, 44, 255),
    (124, 20, 30, 255),
    (82, 12, 20, 255),
    (48, 7, 13, 255),
)
RAMP_GUNMETAL = (
    (126, 126, 138, 255),
    (90, 90, 100, 255),
    (58, 58, 66, 255),
    (36, 36, 42, 255),
    (21, 20, 25, 255),
)
RAMP_COPPER = (
    (255, 216, 180, 255),
    (234, 156, 96, 255),
    (194, 114, 56, 255),
    (138, 72, 34, 255),
    (74, 36, 16, 255),
)
RAMP_BRASS = (
    (255, 244, 194, 255),
    (234, 190, 94, 255),
    (190, 140, 48, 255),
    (134, 90, 28, 255),
    (72, 46, 14, 255),
)
RAMP_OXBLOOD = (
    (120, 74, 54, 255),
    (90, 52, 36, 255),
    (62, 34, 23, 255),
    (40, 21, 14, 255),
    (24, 12, 8, 255),
)
C_EMBER_CORE = (255, 248, 198, 255)
C_EMBER_HI = (255, 180, 56, 255)
C_EMBER_MID = (232, 88, 30, 255)
C_RIM_EMBER_1 = (118, 48, 26, 255)
C_RIM_EMBER_2 = (74, 30, 18, 255)


# ---------------------------------------------------------------------------
# SHARED TEXTURE HELPERS
# ---------------------------------------------------------------------------
def shade_silk_cloth(sheet: TextureSheet128, rect, ramp, ao_top: bool = True, ao_bottom: bool = True, sheen: bool = True):
    """Smooth woven silk/velvet without rigid stripes — rich top-down falloff & subtle sheen."""
    _, _, w, h = rect
    mid_x = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            if ao_top and h >= 6 and ry == 0:
                idx = 4
            elif ao_top and h >= 12 and ry == 1:
                idx = 3
            elif ao_bottom and h >= 6 and ry == h - 1:
                idx = 4
            elif ao_bottom and h >= 12 and ry == h - 2:
                idx = 3
            else:
                idx = 1 if v < 0.25 else (3 if v > 0.78 else 2)
                if sheen and w >= 8:
                    d_norm = abs(rx - mid_x) / max(1.0, mid_x)
                    if d_norm > 0.85 and idx < 4:
                        idx += 1
                    elif d_norm < 0.28 and v < 0.45 and idx > 0:
                        idx -= 1
                    if (rx + ry * 2) % 9 == 0 and idx == 2:
                        idx = 1
            sheet.set_px(rect, rx, ry, ramp[idx])


def paint_lightning_bolt(sheet: TextureSheet128, rect, x_mid: int, y0: int, y1: int):
    """Crisp zigzag white-cyan lightning rune with soft bounce rimlight."""
    em = []
    for ry in range(y0, y1):
        step = (ry - y0) % 4
        dx = 0 if step in (0, 2) else (-1 if step == 1 else 1)
        rx = x_mid + dx
        col = C_LIGHT_CORE if (ry - y0) in (2, 3, 4) else (C_LIGHT_HI if step in (1, 3) else C_LIGHT_MID)
        sheet.set_px(rect, rx, ry, col, emissive=True)
        em.append((rx, ry))
    sheet.apply_rimlight(rect, em, C_RIM_LIGHT_1, C_RIM_LIGHT_2)


def paint_diamond_gem(sheet: TextureSheet128, rect, cx: int, cy: int, frame_ramp, core, hi, mid, rim1, rim2):
    """Paints a crisp faceted diamond gem inside a beveled metallic bezel (no blocky squares)."""
    em = [(cx, cy)]
    sheet.set_px(rect, cx, cy, core, emissive=True)
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        sheet.set_px(rect, cx + dx, cy + dy, hi if dy <= 0 else mid, emissive=True)
        em.append((cx + dx, cy + dy))
    for dx, dy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        sheet.set_px(rect, cx + dx, cy + dy, frame_ramp[0 if dy < 0 else 3])
    for dx, dy in ((0, -2), (0, 2), (-2, 0), (2, 0)):
        sheet.set_px(rect, cx + dx, cy + dy, frame_ramp[1 if dy <= 0 else 4])
    sheet.apply_rimlight(rect, em, rim1, rim2, skip_cols=(frame_ramp[0],))


# ===========================================================================
# 1. ELECTROMANCER (stormweaver T1 / high_voltage_paragon T2)
#    Polished High-Fantasy Lightning Archmage — Filigree, Silk, Crystal, Silver
# ===========================================================================
def build_electromancer(is_t2: bool):
    sheet = TextureSheet128()

    # --- Head: Classic 4-cube silk wizard hat with braided silver cord & rune embroidery ---
    bp = 32
    brim_top = sheet.alloc_rect(bp, bp)
    brim_edge = sheet.alloc_rect(bp, 2)
    shade_silk_cloth(sheet, brim_top, RAMP_STORM_NAVY, ao_top=False, ao_bottom=False, sheen=False)
    for ry in range(bp):
        for rx in range(bp):
            d_edge = min(rx, bp - 1 - rx, ry, bp - 1 - ry)
            if 8 <= rx <= 23 and 8 <= ry <= 23:
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_NAVY[4])
            elif 6 <= rx <= 25 and 6 <= ry <= 25:
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_NAVY[3])
            elif d_edge == 3 and (rx + ry) % 4 == 0:
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_SILVER[2])
            elif d_edge == 2:
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_VIOLET[1 if (rx + ry) % 2 == 0 else 2])
            elif d_edge == 1:
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_SILVER[3])
            elif d_edge == 0:
                mid_d = min(abs(rx - 16), abs(ry - 16))
                sheet.set_px(brim_top, rx, ry, RAMP_STORM_SILVER[0 if mid_d <= 2 else (1 if is_t2 else 2)])
    if is_t2:
        for cx, cy in ((3, 3), (28, 3), (3, 28), (28, 28)):
            sheet.set_px(brim_top, cx, cy, C_LIGHT_HI, emissive=True)
    sheet.paint_beveled_trim(brim_edge, RAMP_STORM_SILVER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(brim_edge, RAMP_STORM_VIOLET, horizontal=True, pos=1, dark_ends=False)
    brim_uvs = {"up": brim_top, "down": brim_top, "north": brim_edge, "south": brim_edge, "east": brim_edge, "west": brim_edge}

    base_cap = sheet.alloc_rect(19, 19)
    base_front = sheet.alloc_rect(19, 10)
    base_side = sheet.alloc_rect(19, 10)
    shade_silk_cloth(sheet, base_cap, RAMP_STORM_NAVY, ao_top=False, ao_bottom=False, sheen=False)
    for r in (base_front, base_side):
        shade_silk_cloth(sheet, r, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
        # Braided silver cord + violet silk band with fine rune stitches
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=4, thickness=1)
        sheet.fill_rect(r, 0, 5, 19, 8, RAMP_STORM_VIOLET[2])
        for rx in range(1, 18, 2):
            sheet.set_px(r, rx, 6, RAMP_STORM_SILVER[1 if rx % 4 == 1 else 3])
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=8, thickness=1)
        sheet.set_px(r, 2, 2, RAMP_STORM_SILVER[2])
        sheet.set_px(r, 16, 2, RAMP_STORM_SILVER[2])
    paint_diamond_gem(sheet, base_front, 9, 6, RAMP_STORM_SILVER, C_LIGHT_CORE, C_LIGHT_HI, C_LIGHT_MID, C_RIM_LIGHT_1, C_RIM_LIGHT_2)
    if is_t2:
        for rx in (3, 5, 13, 15):
            sheet.set_px(base_front, rx, 6, C_LIGHT_HI if rx in (5, 13) else RAMP_STORM_SILVER[0], emissive=(rx in (5, 13)))
    base_uvs = {"up": base_cap, "down": base_cap, "north": base_front, "south": base_side, "east": base_side, "west": base_side}

    sp_cap = sheet.alloc_rect(10, 10)
    sp_front = sheet.alloc_rect(10, 15)
    sp_side = sheet.alloc_rect(10, 15)
    shade_silk_cloth(sheet, sp_cap, RAMP_STORM_NAVY, ao_top=False, ao_bottom=False, sheen=False)
    for r in (sp_front, sp_side):
        shade_silk_cloth(sheet, r, RAMP_STORM_NAVY, ao_top=True, ao_bottom=False)
        sheet.paint_beveled_trim(r, RAMP_STORM_VIOLET, horizontal=True, pos=12, thickness=1, dark_ends=False)
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=13, thickness=2)
        # Fine vertical side silver seams
        sheet.vline(r, 0, RAMP_STORM_SILVER[3], 2, 12)
        sheet.vline(r, 9, RAMP_STORM_SILVER[3], 2, 12)
    paint_lightning_bolt(sheet, sp_front, 5, 2, 12)
    if is_t2:
        sheet.vline(sp_side, 4, RAMP_STORM_VIOLET[1], 3, 12)
        sheet.vline(sp_side, 5, RAMP_STORM_SILVER[0], 4, 11)
    spire_uvs = {"up": sp_cap, "down": sp_cap, "north": sp_front, "south": sp_side, "east": sp_side, "west": sp_side}

    tip_cap = sheet.alloc_rect(6, 6)
    tip_side = sheet.alloc_rect(6, 7)
    shade_silk_cloth(sheet, tip_cap, RAMP_STORM_VIOLET, ao_top=False, ao_bottom=False, sheen=False)
    sheet.set_px(tip_cap, 2, 2, RAMP_STORM_SILVER[0])
    shade_silk_cloth(sheet, tip_side, RAMP_STORM_NAVY, ao_top=False, ao_bottom=False, sheen=False)
    sheet.hline(tip_side, 0, RAMP_STORM_SILVER[1])
    sheet.set_px(tip_side, 2, 2, C_LIGHT_HI, emissive=True)
    sheet.set_px(tip_side, 3, 2, C_LIGHT_CORE if is_t2 else C_LIGHT_MID, emissive=True)
    tip_uvs = {"up": tip_cap, "down": tip_cap, "north": tip_side, "south": tip_side, "east": tip_side, "west": tip_side}

    head_cubes = [
        make_geo_cube_128([-8.0, 29.0, -8.0], [16.0, 1.0, 16.0], brim_uvs, rotation=[5, 0, 0], pivot=[0, 29.6, 0]),
        make_geo_cube_128([-4.75, 29.25, -4.75], [9.5, 4.75, 9.5], base_uvs),
        make_geo_cube_128([-2.6, 33.4, -2.6], [5.2, 7.6, 5.2], spire_uvs, rotation=[-17.5, 0, 0], pivot=[0, 33.4, -2.0]),
        make_geo_cube_128([-1.4, 39.6, 0.7], [2.8, 3.6, 2.8], tip_uvs, rotation=[-32, 0, 0], pivot=[0, 39.6, 2.1]),
    ]
    if is_t2:
        wing_uvs = sheet.alloc_symmetric_box(2, 6, 3, share_caps=True, share_sides=False, share_back=True)
        for f in ("north", "east", "west"):
            sheet.shade_metal_plate(wing_uvs[f], RAMP_STORM_SILVER, rivets=False)
            sheet.hline(wing_uvs[f], 0, C_LIGHT_CORE, emissive=True)
            sheet.hline(wing_uvs[f], 1, C_LIGHT_HI, emissive=True)
            sheet.hline(wing_uvs[f], 5, RAMP_STORM_VIOLET[1])
        sheet.fill_face(wing_uvs["up"], C_LIGHT_CORE, emissive=True)
        head_cubes.append(
            make_geo_cube_128([-5.7, 30.2, -1.0], [1.0, 3.0, 1.5], wing_uvs, rotation=[0, 0, -18], pivot=[-4.75, 30.4, -0.25])
        )
        head_cubes.append(
            make_geo_cube_128([4.7, 30.2, -1.0], [1.0, 3.0, 1.5], wing_uvs, rotation=[0, 0, 18], pivot=[4.75, 30.4, -0.25])
        )

    # --- Body: Double-breasted silk lapels + filigree scrollwork + violet sash + storm brooch ---
    body_uvs = sheet.alloc_symmetric_box(16, 24, 8, share_caps=True, share_sides=True, share_back=False)
    for f in ("north", "south", "east"):
        shade_silk_cloth(sheet, body_uvs[f], RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
    sheet.fill_face(body_uvs["up"], RAMP_STORM_NAVY[4])

    fn = body_uvs["north"]
    # Layered royal-violet V-lapels with silver filigree edging
    sheet.fill_rect(fn, 0, 0, 16, 3, RAMP_STORM_VIOLET[2])
    sheet.paint_beveled_trim(fn, RAMP_STORM_SILVER, horizontal=True, pos=2, start=0, end=16, thickness=1)
    for ry in range(3, 17):
        w_lap = max(1, 4 - (ry - 3) // 4)
        for dx in range(w_lap):
            sheet.set_px(fn, dx, ry, RAMP_STORM_VIOLET[2 if dx < w_lap - 1 else 1])
            sheet.set_px(fn, 15 - dx, ry, RAMP_STORM_VIOLET[2 if dx < w_lap - 1 else 1])
        sheet.set_px(fn, w_lap, ry, RAMP_STORM_SILVER[0 if ry % 4 == 0 else 2])
        sheet.set_px(fn, 15 - w_lap, ry, RAMP_STORM_SILVER[0 if ry % 4 == 0 else 2])
    # Center arcane tunic seam + diagonal violet-silver sash
    em_n = []
    sheet.vline(fn, 7, RAMP_STORM_NAVY[4], 3, 17)
    sheet.vline(fn, 8, RAMP_STORM_SILVER[2], 3, 17)
    for ry in range(2, 18):
        cx = int(round(2.0 + (ry - 2) * 0.60))
        if 0 <= cx < 16:
            sheet.set_px(fn, cx, ry, RAMP_STORM_VIOLET[1])
            if cx - 1 >= 0:
                sheet.set_px(fn, cx - 1, ry, RAMP_STORM_SILVER[1])
            if cx + 1 < 16:
                sheet.set_px(fn, cx + 1, ry, RAMP_STORM_SILVER[3])
        if ry in (5, 9, 13) and is_t2 and 0 <= cx < 16:
            sheet.set_px(fn, cx, ry, C_LIGHT_HI, emissive=True)
            em_n.append((cx, ry))
    # Ornate belt + silver filigree tassels along lower hem
    sheet.fill_rect(fn, 0, 17, 16, 20, RAMP_STORM_VIOLET[3])
    sheet.paint_beveled_trim(fn, RAMP_STORM_SILVER, horizontal=True, pos=17, thickness=1)
    sheet.paint_beveled_trim(fn, RAMP_STORM_SILVER, horizontal=True, pos=19, thickness=1)
    sheet.fill_rect(fn, 6, 17, 10, 20, RAMP_STORM_SILVER[1])
    sheet.set_px(fn, 7, 18, C_LIGHT_CORE, emissive=True)
    sheet.set_px(fn, 8, 18, C_LIGHT_HI, emissive=True)
    for tx in (3, 12):
        sheet.vline(fn, tx, RAMP_STORM_SILVER[1], 20, 23)
    sheet.apply_rimlight(fn, em_n + [(7, 18), (8, 18)], C_RIM_LIGHT_1, C_RIM_LIGHT_2, skip_cols=(RAMP_STORM_SILVER[0],))

    fs = body_uvs["south"]
    sheet.fill_rect(fs, 0, 0, 16, 3, RAMP_STORM_VIOLET[2])
    sheet.paint_beveled_trim(fs, RAMP_STORM_SILVER, horizontal=True, pos=2, start=2, end=14, thickness=1)
    for ry in (5, 9, 13):
        sheet.set_px(fs, 3, ry, RAMP_STORM_SILVER[2])
        sheet.set_px(fs, 12, ry, RAMP_STORM_SILVER[2])
    paint_lightning_bolt(sheet, fs, 7, 4, 16)
    sheet.fill_rect(fs, 0, 17, 16, 20, RAMP_STORM_VIOLET[3])
    sheet.paint_beveled_trim(fs, RAMP_STORM_SILVER, horizontal=True, pos=17, thickness=1)

    # Faceted diamond storm-crystal brooch (platinum bezel)
    brooch_uvs = sheet.alloc_symmetric_box(5, 5, 2, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(brooch_uvs["north"], RAMP_STORM_NAVY[4])
    paint_diamond_gem(sheet, brooch_uvs["north"], 2, 2, RAMP_STORM_SILVER, C_LIGHT_CORE, C_LIGHT_HI, C_LIGHT_MID, C_RIM_LIGHT_1, C_RIM_LIGHT_2)
    sheet.fill_face(brooch_uvs["up"], RAMP_STORM_SILVER[0])
    sheet.fill_face(brooch_uvs["east"], RAMP_STORM_SILVER[3])

    # Unified short storm-silk back cloak on armorBody (axis-aligned)
    cloak_h = 5.5 if is_t2 else 4.5
    cloak_uvs = sheet.alloc_symmetric_box(14, cloak_h * 2, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("north", "south"):
        r = cloak_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
        sheet.border_rect(r, RAMP_STORM_SILVER[2], top=False, bottom=True, left=True, right=True)
        sheet.hline(r, r[3] - 2, RAMP_STORM_VIOLET[1], 1, r[2] - 1)
        for rx in (3, 10):
            sheet.set_px(r, rx, r[3] - 3, RAMP_STORM_SILVER[1])
        if is_t2:
            paint_lightning_bolt(sheet, r, 7, 1, r[3] - 2)
    sheet.fill_face(cloak_uvs["up"], RAMP_STORM_SILVER[2])
    sheet.fill_face(cloak_uvs["east"], RAMP_STORM_VIOLET[3])

    body_cubes = [
        make_geo_cube_128([-4.0, 12.0, -2.0], [8.0, 12.0, 4.0], body_uvs, inflate=0.38),
        make_geo_cube_128([-1.25, 17.7, -2.8], [2.5, 2.5, 0.8], brooch_uvs),
        make_geo_cube_128([-3.6, 12.2 - cloak_h, 2.15], [7.2, cloak_h, 0.7], cloak_uvs),
    ]
    if is_t2:
        crest_uvs = sheet.alloc_symmetric_box(8, 8, 2, share_caps=True, share_sides=True, share_back=False)
        for f, r in crest_uvs.items():
            sheet.shade_metal_plate(r, RAMP_STORM_SILVER, rivets=False)
        cs = crest_uvs["south"]
        sheet.fill_rect(cs, 1, 1, 7, 7, RAMP_STORM_VIOLET[3])
        paint_lightning_bolt(sheet, cs, 4, 1, 7)
        sheet.set_px(cs, 2, 3, C_LIGHT_HI, emissive=True)
        sheet.set_px(cs, 5, 4, C_LIGHT_HI, emissive=True)
        body_cubes.append(make_geo_cube_128([-2.0, 17.8, 2.2], [4.0, 4.0, 0.8], crest_uvs))

    waist_uvs = sheet.alloc_symmetric_box(16, 8, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    for f in ("north", "east"):
        shade_silk_cloth(sheet, waist_uvs[f], RAMP_STORM_VIOLET, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(waist_uvs[f], RAMP_STORM_SILVER, horizontal=True, pos=0, thickness=1)
    leg_torso_cubes = [
        make_geo_cube_128([-4.0, 11.5, -2.0], [8.0, 4.0, 4.0], waist_uvs, inflate=0.28),
    ]

    # --- Arms: Silk mantle shoulders + filigree cuffs with diamond runes ---
    arm_uvs = sheet.alloc_symmetric_box(8, 24, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], RAMP_STORM_NAVY[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
        sheet.vline(r, 3, RAMP_STORM_VIOLET[3], 6, 14)
        # Subtle dark-violet elbow wrap with 1px dark-silver upper stitch
        sheet.fill_rect(r, 0, 10, 8, 12, RAMP_STORM_VIOLET[3])
        sheet.hline(r, 10, RAMP_STORM_SILVER[3])
        sheet.fill_rect(r, 0, 15, 8, 24, RAMP_STORM_VIOLET[2])
        shade_silk_cloth(sheet, (r[0], r[1] + 15, 8, 9), RAMP_STORM_VIOLET, ao_top=True, ao_bottom=True, sheen=False)
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=14, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=22, thickness=2)
        if is_t2:
            paint_diamond_gem(sheet, r, 4, 18, RAMP_STORM_SILVER, C_LIGHT_CORE, C_LIGHT_HI, C_LIGHT_MID, C_RIM_LIGHT_1, C_RIM_LIGHT_2)

    mantle_uvs = sheet.alloc_symmetric_box(10, 5, 10, share_caps=True, share_sides=True, share_back=True)
    shade_silk_cloth(sheet, mantle_uvs["up"], RAMP_STORM_VIOLET, ao_top=False, ao_bottom=False, sheen=False)
    sheet.border_rect(mantle_uvs["up"], RAMP_STORM_SILVER[1])
    sheet.fill_rect(mantle_uvs["up"], 2, 2, 8, 8, RAMP_STORM_NAVY[3])
    for cx, cy in ((2, 2), (7, 2), (2, 7), (7, 7)):
        sheet.set_px(mantle_uvs["up"], cx, cy, RAMP_STORM_SILVER[2])
    for f in ("north", "east"):
        rm = mantle_uvs[f]
        shade_silk_cloth(sheet, rm, RAMP_STORM_VIOLET, ao_top=False, ao_bottom=True, sheen=False)
        sheet.paint_beveled_trim(rm, RAMP_STORM_SILVER, horizontal=True, pos=0, thickness=1)
        sheet.paint_beveled_trim(rm, RAMP_STORM_SILVER, horizontal=True, pos=4, thickness=1)
        sheet.set_px(rm, 1, 2, RAMP_STORM_SILVER[2])
        sheet.set_px(rm, 8, 2, RAMP_STORM_SILVER[2])
        sheet.set_px(rm, 3, 2, RAMP_STORM_SILVER[3])
        sheet.set_px(rm, 6, 2, RAMP_STORM_SILVER[3])
        if is_t2:
            sheet.set_px(rm, 4, 2, C_LIGHT_HI, emissive=True)
            sheet.set_px(rm, 5, 2, C_LIGHT_CORE, emissive=True)
        else:
            sheet.set_px(rm, 4, 2, RAMP_STORM_SILVER[1])
            sheet.set_px(rm, 5, 2, RAMP_STORM_SILVER[2])

    rarm_cubes = [
        make_geo_cube_128([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
        make_geo_cube_128([-8.4, 21.4, -2.4], [4.8, 2.6, 4.8], mantle_uvs, inflate=0.20),
    ]
    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
        make_geo_cube_128([3.6, 21.4, -2.4], [4.8, 2.6, 4.8], mantle_uvs, inflate=0.20),
    ]

    leg_uvs = sheet.alloc_symmetric_box(8, 20, 8, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], RAMP_STORM_NAVY[4])

    ln = leg_uvs["north"]
    shade_silk_cloth(sheet, ln, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
    # Upper thigh: subtle diagonal dark-violet coat-tail fold + thigh strap & buckle
    for ry in range(0, 4):
        x_end = max(1, 5 - ry)
        for rx in range(0, x_end):
            sheet.set_px(ln, rx, ry, RAMP_STORM_VIOLET[4 if ry == 0 else 3])
    sheet.fill_rect(ln, 0, 4, 8, 6, RAMP_STORM_VIOLET[3])
    sheet.set_px(ln, 3, 4, RAMP_STORM_SILVER[2])
    sheet.set_px(ln, 4, 4, RAMP_STORM_SILVER[3])
    # Tailored side seam piping
    sheet.vline(ln, 1, RAMP_STORM_VIOLET[4], 5, 19)
    for ry in range(5, 20):
        sheet.set_px(ln, 6, ry, RAMP_STORM_SILVER[2 if ry % 2 == 0 else 3])
    # Sculpted kneeguard (y=7..13)
    sheet.fill_rect(ln, 2, 8, 6, 13, RAMP_STORM_VIOLET[3])
    for rx in (3, 4):
        sheet.set_px(ln, rx, 7, RAMP_STORM_SILVER[1])
        sheet.set_px(ln, rx, 13, RAMP_STORM_SILVER[3])
    for cx, cy, ci in ((2, 8, 1), (5, 8, 1), (2, 12, 3), (5, 12, 3)):
        sheet.set_px(ln, cx, cy, RAMP_STORM_SILVER[ci])
    if is_t2:
        em_knee = []
        for ry in (9, 10, 11):
            col_l = C_LIGHT_CORE if ry == 10 else C_LIGHT_HI
            sheet.set_px(ln, 3, ry, col_l, emissive=True)
            sheet.set_px(ln, 4, ry, C_LIGHT_HI if ry == 10 else C_LIGHT_MID, emissive=True)
            em_knee.extend([(3, ry), (4, ry)])
        sheet.apply_rimlight(ln, em_knee, C_RIM_LIGHT_1, C_RIM_LIGHT_2, skip_cols=(RAMP_STORM_SILVER[1],))
    else:
        sheet.set_px(ln, 3, 9, RAMP_STORM_SILVER[1])
        sheet.set_px(ln, 4, 9, RAMP_STORM_SILVER[2])
        sheet.set_px(ln, 3, 10, RAMP_STORM_SILVER[2])
        sheet.set_px(ln, 4, 10, RAMP_STORM_SILVER[3])
    # Lower shin quilted greave pleats + fine center silver stitch
    sheet.hline(ln, 15, RAMP_STORM_NAVY[4])
    sheet.hline(ln, 17, RAMP_STORM_NAVY[4])
    for ry in (16, 18):
        sheet.set_px(ln, 3, ry, RAMP_STORM_SILVER[2])
        sheet.set_px(ln, 4, ry, RAMP_STORM_SILVER[3])

    le = leg_uvs["east"]
    shade_silk_cloth(sheet, le, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
    sheet.fill_rect(le, 3, 0, 5, 20, RAMP_STORM_VIOLET[3])
    for ry in range(0, 20, 2):
        sheet.set_px(le, 2, ry, RAMP_STORM_SILVER[3])
        sheet.set_px(le, 5, ry, RAMP_STORM_SILVER[3])
    sheet.fill_rect(le, 0, 4, 8, 6, RAMP_STORM_VIOLET[3])
    sheet.fill_rect(le, 0, 9, 8, 12, RAMP_STORM_VIOLET[3])

    ls = leg_uvs["south"]
    shade_silk_cloth(sheet, ls, RAMP_STORM_NAVY, ao_top=True, ao_bottom=True)
    sheet.vline(ls, 3, RAMP_STORM_NAVY[4], 0, 20)
    sheet.vline(ls, 4, RAMP_STORM_NAVY[4], 0, 20)
    sheet.fill_rect(ls, 0, 4, 8, 6, RAMP_STORM_VIOLET[3])
    sheet.fill_rect(ls, 0, 9, 8, 12, RAMP_STORM_VIOLET[3])

    boot_uvs = sheet.alloc_symmetric_box(8, 10, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], RAMP_STORM_NAVY[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_STORM_VIOLET, ao_top=True, ao_bottom=True, sheen=False)
        sheet.paint_beveled_trim(r, RAMP_STORM_SILVER, horizontal=True, pos=0, thickness=2)
        sheet.fill_rect(r, 0, 7, 8, 10, RAMP_STORM_SILVER[2])
        sheet.hline(r, 7, RAMP_STORM_SILVER[0], 1, 7)
        sheet.hline(r, 9, RAMP_STORM_SILVER[4])
        if f == "north":
            sheet.fill_rect(r, 3, 4, 5, 6, RAMP_STORM_SILVER[0])
        if is_t2:
            sheet.hline(r, 6, C_LIGHT_HI if f == "north" else C_LIGHT_MID, 1, 7, emissive=True)

    rleg_cubes = [make_geo_cube_128([-4.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.22)]
    lleg_cubes = [make_geo_cube_128([0.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.22)]
    rboot_cubes = [make_geo_cube_128([-4.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.42)]
    lboot_cubes = [make_geo_cube_128([0.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.42)]

    return make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    ), sheet


# ===========================================================================
# 2. PYROMANCER (cinderweaver T1 / infernal_paragon T2)
#    Victorian Steampunk Fire-Artificer — TALL Top Hat, Crimson Waistcoat,
#    Brass Buttons, Pocket-Watch Chain, Clockwork Medallion, Frock-Coat Tail!
# ===========================================================================
def build_pyromancer(is_t2: bool):
    sheet = TextureSheet128()

    # --- Head: TALL Sleek Victorian Steampunk Top Hat (8.6u crown vs old squat 6.2u!) ---
    brim_top = sheet.alloc_rect(26, 26)
    brim_edge = sheet.alloc_rect(26, 2)
    shade_silk_cloth(sheet, brim_top, RAMP_VELVET, ao_top=False, ao_bottom=False, sheen=False)
    for ry in range(26):
        for rx in range(26):
            d_edge = min(rx, 25 - rx, ry, 25 - ry)
            if 5 <= rx <= 20 and 5 <= ry <= 20:
                sheet.set_px(brim_top, rx, ry, RAMP_VELVET[4])
            elif d_edge == 2:
                sheet.set_px(brim_top, rx, ry, RAMP_CRIMSON[3])
            elif d_edge == 1:
                sheet.set_px(brim_top, rx, ry, RAMP_COPPER[4])
            elif d_edge == 0:
                sheet.set_px(brim_top, rx, ry, RAMP_COPPER[1 if (rx + ry) % 4 == 0 else 2])
    sheet.paint_beveled_trim(brim_edge, RAMP_COPPER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(brim_edge, RAMP_BRASS, horizontal=True, pos=1, dark_ends=True)
    brim_uvs = {"up": brim_top, "down": brim_top, "north": brim_edge, "south": brim_edge, "east": brim_edge, "west": brim_edge}

    # Tall sleek velvet crown (8.4 x 8.6 x 8.4 -> 17 x 17 x 17)
    crown_uvs = sheet.alloc_symmetric_box(17, 17, 17, share_caps=True, share_sides=True, share_back=False)
    shade_silk_cloth(sheet, crown_uvs["up"], RAMP_VELVET, ao_top=False, ao_bottom=False, sheen=False)
    for f in ("north", "south", "east"):
        r = crown_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_VELVET, ao_top=True, ao_bottom=True)
        # Pleated royal-crimson silk hatband + riveted brass strap
        sheet.fill_rect(r, 0, 11, 17, 15, RAMP_CRIMSON[2])
        shade_silk_cloth(sheet, (r[0], r[1] + 11, 17, 4), RAMP_CRIMSON, ao_top=True, ao_bottom=True, sheen=False)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=10, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=15, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_COPPER, horizontal=True, pos=16, thickness=1)
        for rx in (2, 6, 10, 14):
            sheet.set_px(r, rx, 10, RAMP_BRASS[0])
            sheet.set_px(r, rx, 15, RAMP_BRASS[0])
        if is_t2:
            # Fine vertical brass stitching seams climbing the tall crown
            sheet.vline(r, 1, RAMP_COPPER[4], 2, 10)
            sheet.vline(r, 15, RAMP_COPPER[4], 2, 10)

    # Flared Victorian bell top-rim (9.2 x 1.1 x 9.2 -> 18 x 2 x 18)
    toprim_cap = sheet.alloc_rect(18, 18)
    toprim_edge = sheet.alloc_rect(18, 2)
    shade_silk_cloth(sheet, toprim_cap, RAMP_VELVET, ao_top=False, ao_bottom=False, sheen=False)
    sheet.border_rect(toprim_cap, RAMP_BRASS[1 if is_t2 else 2])
    sheet.paint_beveled_trim(toprim_edge, RAMP_BRASS, horizontal=True, pos=0)
    sheet.paint_beveled_trim(toprim_edge, RAMP_COPPER, horizontal=True, pos=1)
    toprim_uvs = {"up": toprim_cap, "down": toprim_cap, "north": toprim_edge, "south": toprim_edge, "east": toprim_edge, "west": toprim_edge}

    # Refined 3D Brass Furnace Goggles perched cleanly on the crimson band
    gog_uvs = sheet.alloc_symmetric_box(5, 4, 2, share_caps=True, share_sides=True, share_back=True)
    gn = gog_uvs["north"]
    sheet.shade_metal_plate(gn, RAMP_BRASS, rivets=False)
    sheet.fill_rect(gn, 1, 1, 4, 3, C_EMBER_HI, emissive=True)
    sheet.set_px(gn, 2, 1, C_EMBER_CORE, emissive=True)
    sheet.set_px(gn, 1, 2, C_EMBER_MID, emissive=True)
    sheet.fill_face(gog_uvs["up"], RAMP_COPPER[1])
    sheet.fill_face(gog_uvs["east"], RAMP_COPPER[2])

    head_cubes = [
        make_geo_cube_128([-6.4, 29.0, -6.4], [12.8, 1.0, 12.8], brim_uvs, rotation=[3, 0, 0], pivot=[0, 29.5, 0]),
        make_geo_cube_128([-4.2, 29.5, -4.2], [8.4, 8.6, 8.4], crown_uvs),
        make_geo_cube_128([-4.6, 37.6, -4.6], [9.2, 1.1, 9.2], toprim_uvs),
        make_geo_cube_128([-3.1, 30.6, -5.0], [2.4, 1.9, 1.0], gog_uvs),
        make_geo_cube_128([0.7, 30.6, -5.0], [2.4, 1.9, 1.0], gog_uvs),
    ]
    if is_t2:
        gauge_uvs = sheet.alloc_symmetric_box(2, 4, 4, share_caps=True, share_sides=False, share_back=True)
        for f in ("east", "west"):
            sheet.shade_metal_plate(gauge_uvs[f], RAMP_BRASS, rivets=False)
            sheet.fill_rect(gauge_uvs[f], 1, 1, 3, 3, C_EMBER_CORE, emissive=True)
            sheet.set_px(gauge_uvs[f], 2, 2, RAMP_GUNMETAL[4])
        sheet.fill_face(gauge_uvs["north"], RAMP_COPPER[2])
        sheet.fill_face(gauge_uvs["up"], RAMP_BRASS[0])
        head_cubes.append(make_geo_cube_128([-4.9, 31.2, -1.0], [0.8, 2.0, 2.0], gauge_uvs))

        pipe_uvs = sheet.alloc_symmetric_box(2, 10, 2, share_caps=True, share_sides=True, share_back=True)
        for f in ("north", "east"):
            sheet.shade_metal_plate(pipe_uvs[f], RAMP_BRASS, rivets=False)
            sheet.hline(pipe_uvs[f], 0, RAMP_COPPER[0])
            sheet.hline(pipe_uvs[f], 3, RAMP_GUNMETAL[3])
            sheet.hline(pipe_uvs[f], 7, RAMP_COPPER[2])
        sheet.fill_face(pipe_uvs["up"], C_EMBER_HI, emissive=True)
        head_cubes.append(make_geo_cube_128([4.1, 31.2, -0.6], [0.9, 4.8, 0.9], pipe_uvs))
        head_cubes.append(make_geo_cube_128([-5.0, 31.2, 1.0], [0.9, 4.8, 0.9], pipe_uvs))

    # --- Body: Charcoal Velvet Victorian Frock-Coat over Royal-Crimson Waistcoat ---
    body_uvs = sheet.alloc_symmetric_box(16, 24, 8, share_caps=True, share_sides=True, share_back=False)
    for f in ("north", "south", "east"):
        shade_silk_cloth(sheet, body_uvs[f], RAMP_VELVET, ao_top=True, ao_bottom=True)
    sheet.fill_face(body_uvs["up"], RAMP_VELVET[4])

    fn = body_uvs["north"]
    # Royal-crimson silk waistcoat opening down center
    sheet.fill_rect(fn, 4, 2, 12, 18, RAMP_CRIMSON[2])
    shade_silk_cloth(sheet, (fn[0] + 4, fn[1] + 2, 8, 16), RAMP_CRIMSON, ao_top=True, ao_bottom=True, sheen=False)
    # Tailored velvet frock-coat lapels with crimson lining & twin columns of brass buttons
    for ry in range(0, 18):
        l_in = 3 if ry < 8 else 4
        sheet.vline(fn, l_in, RAMP_CRIMSON[0 if ry % 3 == 0 else 1], ry, ry + 1)
        sheet.vline(fn, 15 - l_in, RAMP_CRIMSON[0 if ry % 3 == 0 else 1], ry, ry + 1)
    for ry in (4, 8, 12, 15):
        sheet.set_px(fn, 2, ry, RAMP_BRASS[0])
        sheet.set_px(fn, 13, ry, RAMP_BRASS[0])
        sheet.set_px(fn, 2, ry + 1, RAMP_BRASS[4])
        sheet.set_px(fn, 13, ry + 1, RAMP_BRASS[4])
    # Draping golden pocket-watch chain across right waistcoat
    for rx, ry in ((5, 13), (6, 14), (7, 14), (8, 15), (9, 14), (10, 13)):
        sheet.set_px(fn, rx, ry, RAMP_BRASS[0 if ry == 14 else 1])
    # High collar & riveted Victorian leather-and-brass belt
    sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=2, end=14, thickness=1)
    sheet.fill_rect(fn, 0, 17, 16, 20, RAMP_OXBLOOD[2])
    sheet.hline(fn, 17, RAMP_OXBLOOD[4])
    sheet.hline(fn, 19, RAMP_OXBLOOD[4])
    sheet.fill_rect(fn, 6, 17, 10, 20, RAMP_BRASS[1])
    sheet.set_px(fn, 7, 18, C_EMBER_CORE, emissive=True)
    sheet.set_px(fn, 8, 18, C_EMBER_HI, emissive=True)
    # Coat bottom crimson trim
    sheet.paint_beveled_trim(fn, RAMP_CRIMSON, horizontal=True, pos=22, thickness=1, dark_ends=False)
    sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=23, thickness=1)

    fs = body_uvs["south"]
    sheet.paint_beveled_trim(fs, RAMP_BRASS, horizontal=True, pos=0, start=2, end=14, thickness=1)
    sheet.fill_rect(fs, 3, 4, 13, 16, RAMP_VELVET[3])
    sheet.vline(fs, 7, RAMP_CRIMSON[2], 3, 17)
    sheet.vline(fs, 8, RAMP_CRIMSON[3], 3, 17)
    for ry in (6, 11, 15):
        sheet.set_px(fs, 5, ry, RAMP_BRASS[1])
        sheet.set_px(fs, 10, ry, RAMP_BRASS[1])
    sheet.fill_rect(fs, 0, 17, 16, 20, RAMP_OXBLOOD[2])

    # Sculpted octagonal Brass Clockwork Ember-Core Medallion on chest
    med_uvs = sheet.alloc_symmetric_box(6, 6, 2, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(med_uvs["north"], RAMP_GUNMETAL[4])
    paint_diamond_gem(sheet, med_uvs["north"], 3, 3, RAMP_BRASS, C_EMBER_CORE, C_EMBER_HI, C_EMBER_MID, C_RIM_EMBER_1, C_RIM_EMBER_2)
    sheet.fill_face(med_uvs["up"], RAMP_BRASS[1])
    sheet.fill_face(med_uvs["east"], RAMP_COPPER[3])

    # Tailored short Steampunk Frock-Coat Tail on armorBody (axis-aligned, zero Epic Fight bugs!)
    tail_h = 5.5 if is_t2 else 4.5
    tail_uvs = sheet.alloc_symmetric_box(14, tail_h * 2, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("north", "south"):
        r = tail_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_VELVET, ao_top=True, ao_bottom=True)
        sheet.border_rect(r, RAMP_CRIMSON[2], top=False, bottom=True, left=True, right=True)
        sheet.hline(r, r[3] - 1, RAMP_BRASS[2], 1, r[2] - 1)
        sheet.vline(r, 7, RAMP_VELVET[4], 3, r[3] - 1)
        sheet.set_px(r, 4, 2, RAMP_BRASS[0])
        sheet.set_px(r, 9, 2, RAMP_BRASS[0])
        if is_t2:
            sheet.set_px(r, 4, r[3] - 3, C_EMBER_HI, emissive=True)
            sheet.set_px(r, 9, r[3] - 3, C_EMBER_HI, emissive=True)
    sheet.fill_face(tail_uvs["up"], RAMP_VELVET[4])
    sheet.fill_face(tail_uvs["east"], RAMP_CRIMSON[3])

    body_cubes = [
        make_geo_cube_128([-4.0, 12.0, -2.0], [8.0, 12.0, 4.0], body_uvs, inflate=0.38),
        make_geo_cube_128([-1.4, 17.6, -2.8], [2.8, 2.8, 0.8], med_uvs),
        make_geo_cube_128([-3.6, 12.2 - tail_h, 2.15], [7.2, tail_h, 0.7], tail_uvs),
    ]
    if is_t2:
        boil_uvs = sheet.alloc_symmetric_box(5, 12, 4, share_caps=True, share_sides=True, share_back=False)
        for f in ("north", "south", "east"):
            r = boil_uvs[f]
            sheet.shade_metal_plate(r, RAMP_GUNMETAL, rivets=False)
            for ry in (0, 4, 8, 11):
                sheet.paint_beveled_trim(r, RAMP_BRASS if ry in (0, 11) else RAMP_COPPER, horizontal=True, pos=ry, thickness=1)
            if f == "south":
                sheet.fill_rect(r, 1, 5, 4, 8, C_EMBER_HI, emissive=True)
                sheet.set_px(r, 2, 6, C_EMBER_CORE, emissive=True)
                sheet.set_px(r, 2, 1, C_EMBER_MID, emissive=True)
        sheet.shade_metal_plate(boil_uvs["up"], RAMP_BRASS, rivets=False)
        sheet.set_px(boil_uvs["up"], 2, 2, C_EMBER_HI, emissive=True)
        body_cubes.append(make_geo_cube_128([-3.2, 16.2, 2.25], [2.4, 6.2, 1.9], boil_uvs))
        body_cubes.append(make_geo_cube_128([0.8, 16.2, 2.25], [2.4, 6.2, 1.9], boil_uvs))

    waist_uvs = sheet.alloc_symmetric_box(16, 8, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    for f in ("north", "east"):
        shade_silk_cloth(sheet, waist_uvs[f], RAMP_VELVET, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(waist_uvs[f], RAMP_BRASS, horizontal=True, pos=0, thickness=1)
    leg_torso_cubes = [
        make_geo_cube_128([-4.0, 11.5, -2.0], [8.0, 4.0, 4.0], waist_uvs, inflate=0.28),
    ]

    # --- Arms: Tailored velvet sleeves + gunmetal/brass epaulette pauldrons + clockwork gauntlets ---
    arm_uvs = sheet.alloc_symmetric_box(8, 24, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], RAMP_VELVET[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_VELVET, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(r, RAMP_CRIMSON, horizontal=True, pos=9, thickness=2, dark_ends=False)
        sheet.shade_leather_panel((r[0], r[1] + 13, 8, 11), RAMP_OXBLOOD, stitched=True)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=13, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_COPPER, horizontal=True, pos=14, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=22, thickness=2)
        if is_t2:
            paint_diamond_gem(sheet, r, 4, 18, RAMP_BRASS, C_EMBER_CORE, C_EMBER_HI, C_EMBER_MID, C_RIM_EMBER_1, C_RIM_EMBER_2)

    sh_uvs = sheet.alloc_symmetric_box(10, 6, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.shade_metal_plate(sh_uvs["up"], RAMP_GUNMETAL, rivets=True)
    sheet.border_rect(sh_uvs["up"], RAMP_BRASS[1])
    for f in ("north", "east"):
        sheet.shade_metal_plate(sh_uvs[f], RAMP_GUNMETAL, rivets=True)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=0, thickness=1)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_CRIMSON, horizontal=True, pos=4, thickness=1, dark_ends=False)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=5, thickness=1)
        if is_t2:
            sheet.set_px(sh_uvs[f], 4, 2, C_EMBER_HI, emissive=True)
            sheet.set_px(sh_uvs[f], 5, 2, C_EMBER_CORE, emissive=True)

    rarm_cubes = [
        make_geo_cube_128([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
        make_geo_cube_128([-8.4, 21.3, -2.4], [4.8, 2.8, 4.8], sh_uvs, inflate=0.22),
    ]
    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.28),
        make_geo_cube_128([3.6, 21.3, -2.4], [4.8, 2.8, 4.8], sh_uvs, inflate=0.22),
    ]

    # --- Legs & Boots: Clean Victorian charcoal trousers (NO muddy apron!) + buckled copper-toed boots ---
    leg_uvs = sheet.alloc_symmetric_box(8, 20, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(leg_uvs["up"], RAMP_VELVET[4])
    for f in ("north", "east"):
        r = leg_uvs[f]
        shade_silk_cloth(sheet, r, RAMP_VELVET, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(r, RAMP_CRIMSON, horizontal=False, pos=0, start=0, end=19, thickness=1, dark_ends=False)
        if f == "north":
            sheet.fill_rect(r, 2, 7, 6, 12, RAMP_GUNMETAL[2])
            sheet.border_rect((r[0] + 2, r[1] + 7, 4, 5), RAMP_BRASS[1])
            sheet.set_px(r, 3, 9, RAMP_BRASS[0])
            if is_t2:
                sheet.set_px(r, 4, 9, C_EMBER_HI, emissive=True)

    boot_uvs = sheet.alloc_symmetric_box(8, 10, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], RAMP_VELVET[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        sheet.shade_leather_panel(r, RAMP_OXBLOOD, stitched=False)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0, thickness=2)
        sheet.fill_rect(r, 0, 6, 8, 10, RAMP_COPPER[2])
        sheet.hline(r, 6, RAMP_COPPER[0], 1, 7)
        sheet.hline(r, 9, RAMP_GUNMETAL[4])
        if f == "north":
            sheet.fill_rect(r, 3, 3, 5, 5, RAMP_BRASS[0])
        if is_t2:
            sheet.hline(r, 5, C_EMBER_HI if f == "north" else C_EMBER_MID, 1, 7, emissive=True)

    rleg_cubes = [make_geo_cube_128([-4.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.22)]
    lleg_cubes = [make_geo_cube_128([0.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.22)]
    rboot_cubes = [make_geo_cube_128([-4.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.44)]
    lboot_cubes = [make_geo_cube_128([0.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.44)]

    return make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    ), sheet


# ---------------------------------------------------------------------------
# 16x16 DARK-OUTLINED ICONS
# ---------------------------------------------------------------------------
def make_electro_icons(tier_id: str, is_t2: bool):
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        for x in range(1, 15):
            pset(im, x, 11, RAMP_STORM_SILVER[0 if abs(x - 7) <= 1 else 2])
            pset(im, x, 10, RAMP_STORM_VIOLET[2] if 3 <= x <= 12 else RAMP_STORM_NAVY[3])
        for y, half in ((9, 4), (8, 4), (7, 3), (6, 3), (5, 2), (4, 2), (3, 1), (2, 1)):
            for x in range(8 - half, 8 + half):
                col = RAMP_STORM_VIOLET[2] if y == 9 else RAMP_STORM_NAVY[1 if x == 8 - half else (3 if x == 7 + half else 2)]
                pset(im, x, y, col)
        pset(im, 7, 9, C_LIGHT_HI)
        pset(im, 8, 9, C_LIGHT_CORE)
        pset(im, 7, 6, C_LIGHT_HI)
        pset(im, 8, 5, C_LIGHT_CORE if is_t2 else C_LIGHT_MID)
        if is_t2:
            put_sym(im, 3, 7, RAMP_STORM_SILVER[0])
            put_sym(im, 2, 6, C_LIGHT_HI)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y in (3, 4) and x == 3:
                    col = RAMP_STORM_VIOLET[1]
                elif y == 9:
                    col = RAMP_STORM_SILVER[2]
                else:
                    col = RAMP_STORM_NAVY[1 if x == 4 else (3 if x == 6 else 2)]
                put_sym(im, x, y, col)
        put_sym(im, 4, 5, RAMP_STORM_VIOLET[1])
        put_sym(im, 4, 6, RAMP_STORM_VIOLET[2])
        pset(im, 7, 6, C_LIGHT_CORE)
        pset(im, 8, 6, C_LIGHT_HI)
        pset(im, 7, 9, RAMP_STORM_SILVER[0])
        if is_t2:
            put_sym(im, 3, 2, C_LIGHT_HI)

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, RAMP_STORM_SILVER[1] if y == 2 else RAMP_STORM_VIOLET[2])
        for y in range(5, 14):
            for x in range(4, 7):
                col = RAMP_STORM_SILVER[1] if x == 5 and y % 3 == 0 else RAMP_STORM_NAVY[2 if x == 5 else 3]
                if y == 13:
                    col = RAMP_STORM_SILVER[2]
                put_sym(im, x, y, col)
        if is_t2:
            put_sym(im, 5, 8, C_LIGHT_HI)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                col = RAMP_STORM_SILVER[0 if x == 4 else 2] if y == 6 else (RAMP_STORM_SILVER[3] if y == 12 else RAMP_STORM_VIOLET[2])
                if is_t2 and y == 9 and x == 4:
                    col = C_LIGHT_CORE
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, RAMP_STORM_SILVER[1])
            put_sym(im, x, 12, RAMP_STORM_SILVER[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_pyro_icons(tier_id: str, is_t2: bool):
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        # TALL Victorian Steampunk Top Hat (y=2..11!)
        for x in range(2, 14):
            pset(im, x, 11, RAMP_COPPER[1 if 4 <= x <= 11 else 3])
        for y in range(2, 11):
            for x in range(4, 12):
                col = RAMP_CRIMSON[2] if y in (8, 9) else (RAMP_BRASS[1] if y in (2, 10) else RAMP_VELVET[1 if x == 5 else (3 if x == 10 else 2)])
                pset(im, x, y, col)
        pset(im, 3, 2, RAMP_BRASS[2])
        pset(im, 12, 2, RAMP_BRASS[2])
        for gx in (5, 9):
            pset(im, gx, 8, RAMP_BRASS[0])
            pset(im, gx + 1, 8, C_EMBER_CORE)
            pset(im, gx, 9, C_EMBER_HI)
            pset(im, gx + 1, 9, RAMP_BRASS[2])
        if is_t2:
            pset(im, 12, 6, RAMP_BRASS[1])
            pset(im, 12, 5, RAMP_BRASS[0])
            pset(im, 12, 4, C_EMBER_HI)

    def draw_chest(im: Image.Image):
        # Charcoal velvet frock-coat over royal-crimson waistcoat + brass buttons
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if x >= 6 and y < 9:
                    col = RAMP_CRIMSON[1 if x == 7 else 2]
                elif y == 9:
                    col = RAMP_OXBLOOD[2]
                else:
                    col = RAMP_VELVET[1 if x == 4 else (3 if x == 5 else 2)]
                put_sym(im, x, y, col)
        for by in (5, 7):
            put_sym(im, 5, by, RAMP_BRASS[0])
        pset(im, 7, 6, C_EMBER_CORE)
        pset(im, 8, 6, C_EMBER_HI)
        pset(im, 7, 9, RAMP_BRASS[0])
        if is_t2:
            put_sym(im, 3, 2, RAMP_BRASS[0])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, RAMP_BRASS[1] if y == 2 else RAMP_OXBLOOD[2])
        for y in range(5, 14):
            for x in range(4, 7):
                col = RAMP_CRIMSON[2] if x == 4 else (RAMP_GUNMETAL[1] if y in (8, 9) and x == 5 else RAMP_VELVET[2 if x == 5 else 3])
                if y == 13:
                    col = RAMP_BRASS[2]
                put_sym(im, x, y, col)
        if is_t2:
            put_sym(im, 5, 8, C_EMBER_HI)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                col = RAMP_BRASS[0 if x == 4 else 2] if y == 6 else (RAMP_GUNMETAL[4] if y == 12 else RAMP_OXBLOOD[2])
                if is_t2 and y == 9 and x == 4:
                    col = C_EMBER_CORE
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, RAMP_COPPER[1 if x == 3 else 2])
            put_sym(im, x, 12, RAMP_GUNMETAL[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def main():
    configs = [
        ("stormweaver", lambda: build_electromancer(False), lambda: make_electro_icons("stormweaver", False)),
        ("high_voltage_paragon", lambda: build_electromancer(True), lambda: make_electro_icons("high_voltage_paragon", True)),
        ("cinderweaver", lambda: build_pyromancer(False), lambda: make_pyro_icons("cinderweaver", False)),
        ("infernal_paragon", lambda: build_pyromancer(True), lambda: make_pyro_icons("infernal_paragon", True)),
    ]
    print("=== Built 4 Upgraded Native 128x128 Electro (Archmage) / Pyro (Victorian Steampunk) Sets ===")
    for name, builder, icon_fn in configs:
        bones, sheet = builder()
        stats = save_armor_set(name, bones, sheet, icon_fn(), has_emissive=True)
        print(
            f"  {stats['name']:22s} | cubes={stats['cubes']:3d} | "
            f"density=[{stats['min_density']:.2f}, {stats['max_density']:.2f}] px/u | "
            f"atlas={stats['used_rows']:3d}/128 rows ({stats['usage_pct']:.1f}%)"
        )


if __name__ == "__main__":
    main()
