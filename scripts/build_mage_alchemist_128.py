#!/usr/bin/env python3
"""
Builds native 128x128 (uniform 2 px/unit) Endgame Alchemist plague-doctor armor sets:
  - venomweaver    (Alchemist Late T1)
  - plague_paragon (Alchemist Late T2)

Outputs ONLY via save_armor_set(...) from scripts/mage_armor_128_lib.py:
  - src/main/resources/assets/swampwanderer/geo/armor/{name}.geo.json
  - src/main/resources/assets/swampwanderer/textures/models/armor/{name}.png
  - src/main/resources/assets/swampwanderer/textures/models/armor/{name}_e.png
  - bbmodels/{name}.bbmodel
  - src/main/resources/assets/swampwanderer/textures/item/{name}_{slot}.png
  - src/main/resources/assets/swampwanderer/models/item/{name}_{slot}.json
"""

from __future__ import annotations

import sys
from pathlib import Path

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
    validate_geo_and_density,
)

# ==============================================================================
# 5-STOP HUE-SHIFTED PALETTES (Plague-Doctor Alchemist)
# [0]=highlight, [1]=light, [2]=mid, [3]=shadow, [4]=deepest AO
# ==============================================================================
RAMP_MOSS = (
    (92, 108, 90, 255),    # #5C6C5A
    (68, 82, 68, 255),     # #445244
    (47, 58, 49, 255),     # #2F3A31
    (31, 40, 34, 255),     # #1F2822
    (18, 25, 22, 255),     # #121916
)

RAMP_PLUM = (
    (124, 78, 120, 255),   # #7C4E78
    (94, 56, 94, 255),     # #5E385E
    (67, 37, 68, 255),     # #432544
    (44, 23, 47, 255),     # #2C172F
    (26, 13, 29, 255),     # #1A0D1D
)

RAMP_LEATHER = (
    (134, 92, 58, 255),    # #865C3A
    (102, 66, 40, 255),    # #664228
    (72, 45, 27, 255),     # #482D1B
    (48, 29, 18, 255),     # #301D12
    (29, 17, 11, 255),     # #1D110B
)

RAMP_HIDE = (
    (92, 74, 62, 255),     # #5C4A3E
    (69, 53, 45, 255),     # #45352D
    (49, 37, 32, 255),     # #312520
    (33, 24, 22, 255),     # #211816
    (20, 14, 13, 255),     # #140E0D
)

RAMP_BRASS = (
    (232, 206, 128, 255),  # #E8CE80
    (194, 158, 76, 255),   # #C29E4C
    (148, 112, 46, 255),   # #94702E
    (100, 72, 29, 255),    # #64481D
    (58, 40, 16, 255),     # #3A2810
)

RAMP_IRON = (
    (144, 160, 156, 255),  # #90A09C
    (102, 118, 116, 255),  # #667674
    (68, 80, 80, 255),     # #445050
    (44, 52, 54, 255),     # #2C3436
    (26, 31, 33, 255),     # #1A1F21
)

# Glass, cork & emissive potion liquids
C_GLASS_HI = (208, 240, 218, 255)
C_GLASS_MID = (116, 164, 132, 255)
C_GLASS_DARK = (44, 72, 54, 255)
C_CORK_HI = (176, 132, 86, 255)
C_CORK_MID = (132, 94, 56, 255)
C_CORK_DARK = (86, 58, 34, 255)

C_VENOM_CORE = (224, 255, 230, 255)
C_VENOM_HI = (104, 248, 126, 255)
C_VENOM_MID = (38, 192, 82, 255)
C_VENOM_DEEP = (18, 118, 50, 255)

C_AMBER_CORE = (255, 246, 196, 255)
C_AMBER_HI = (248, 186, 62, 255)
C_AMBER_MID = (198, 118, 26, 255)
C_AMBER_DARK = (112, 58, 14, 255)

C_RIM_VENOM_1 = (42, 128, 68, 255)
C_RIM_VENOM_2 = (24, 74, 42, 255)
C_RIM_AMBER_1 = (136, 92, 34, 255)
C_RIM_AMBER_2 = (82, 52, 20, 255)


# ==============================================================================
# HELPER FUNCTIONS (2 px/unit exact sizing + craft shading painters)
# ==============================================================================
def uv_dim(size_val: float) -> int:
    """Returns exact 2 px/unit UV dim; clamps thin trims (< 1.0) into [1, 3]."""
    raw = round(float(size_val) * 2.0)
    if size_val < 1.0:
        return max(1, min(3, raw))
    return max(2, raw)


def alloc_cube(
    sheet: TextureSheet128,
    size: list[float] | tuple[float, float, float],
    symmetric: bool = False,
    share_caps: bool = True,
    share_sides: bool = True,
    share_back: bool = False,
):
    w, h, d = (uv_dim(size[0]), uv_dim(size[1]), uv_dim(size[2]))
    if symmetric:
        return sheet.alloc_symmetric_box(w, h, d, share_caps=share_caps, share_sides=share_sides, share_back=share_back)
    return sheet.alloc_box(w, h, d)


def add_box(
    sheet: TextureSheet128,
    origin,
    size,
    inflate: float = 0.0,
    rotation=None,
    pivot=None,
    symmetric: bool = False,
    share_caps: bool = True,
    share_sides: bool = True,
    share_back: bool = False,
):
    uvs = alloc_cube(sheet, size, symmetric=symmetric, share_caps=share_caps, share_sides=share_sides, share_back=share_back)
    return make_geo_cube_128(origin, size, uvs, inflate=inflate, rotation=rotation, pivot=pivot), uvs


def paint_stitched_hide(sheet: TextureSheet128, rect, ridge_pos: int | None = None, vents: bool = False):
    """Dark plague-mask leather with clean central stitch ridge and optional side vents."""
    _, _, w, h = rect
    sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=(w >= 5 and h >= 5))
    if ridge_pos is not None and 0 <= ridge_pos < w:
        for ry in range(h):
            col = RAMP_HIDE[0] if (ry % 2 == 0) else RAMP_HIDE[3]
            sheet.set_px(rect, ridge_pos, ry, col)
    if vents and w >= 4 and h >= 3:
        for rx in range(1, w - 1, 2):
            sheet.set_px(rect, rx, h - 2, RAMP_HIDE[4])
            if rx + 1 < w:
                sheet.set_px(rect, rx + 1, h - 2, RAMP_BRASS[3])


def paint_goggle_face(sheet: TextureSheet128, rect, is_t2: bool = False):
    """Round tarnished brass goggle housing with glowing emerald meniscus lens."""
    _, _, w, h = rect
    rim_ramp = RAMP_BRASS
    sheet.fill_face(rect, RAMP_HIDE[4])
    # Outer brass bezel ring
    for ry in range(h):
        for rx in range(w):
            is_corner = (rx in (0, w - 1)) and (ry in (0, h - 1))
            if is_corner:
                sheet.set_px(rect, rx, ry, rim_ramp[4])
            elif rx == 0 or ry == 0:
                sheet.set_px(rect, rx, ry, rim_ramp[0 if (rx == 0 and ry <= 1) else 1])
            elif rx == w - 1 or ry == h - 1:
                sheet.set_px(rect, rx, ry, rim_ramp[3 if (rx == w - 1 and ry < h - 1) else 4])
            else:
                # Glowing emerald lens interior with specular reflection glint
                if rx == 1 and ry == 1:
                    col = C_VENOM_CORE
                elif ry == 1 or rx == 1:
                    col = C_VENOM_HI
                elif is_t2 and rx == w // 2 and ry == h // 2:
                    col = C_VENOM_CORE
                else:
                    col = C_VENOM_MID
                sheet.set_px(rect, rx, ry, col, emissive=True)
    # T2 gets subtle iron/brass corner glint on housing
    if is_t2 and w >= 5 and h >= 5:
        sheet.set_px(rect, 0, 0, RAMP_IRON[0])
        sheet.set_px(rect, w - 1, 0, RAMP_IRON[1])


def paint_vial_face(sheet: TextureSheet128, rect, venom: bool = True, fill_ratio: float = 0.72):
    """Glass potion vial with cork stopper, specular glass line, and glowing meniscus."""
    _, _, w, h = rect
    em_core = C_VENOM_CORE if venom else C_AMBER_CORE
    em_hi = C_VENOM_HI if venom else C_AMBER_HI
    em_mid = C_VENOM_MID if venom else C_AMBER_MID
    em_deep = C_VENOM_DEEP if venom else C_AMBER_DARK
    liquid_top = max(1, int(round(h * (1.0 - fill_ratio))))
    for ry in range(h):
        for rx in range(w):
            if ry == 0:
                sheet.set_px(rect, rx, ry, C_CORK_HI if rx == 0 else C_CORK_DARK)
            elif ry < liquid_top:
                sheet.set_px(rect, rx, ry, C_GLASS_HI if rx == 0 else C_GLASS_DARK)
            elif ry == h - 1:
                sheet.set_px(rect, rx, ry, RAMP_BRASS[3] if rx == w - 1 else RAMP_BRASS[2])
            elif ry == liquid_top:
                sheet.set_px(rect, rx, ry, em_core if rx == 0 else em_hi, emissive=True)
            else:
                if rx == 0 and (ry % 2 == 1):
                    sheet.set_px(rect, rx, ry, em_core, emissive=True)
                elif rx == 0:
                    sheet.set_px(rect, rx, ry, em_hi, emissive=True)
                elif rx == w - 1:
                    sheet.set_px(rect, rx, ry, em_deep, emissive=True)
                else:
                    sheet.set_px(rect, rx, ry, em_mid, emissive=True)


def paint_venom_tank_wall(sheet: TextureSheet128, rect, fill_ratio: float = 0.80, cage_rows=()):
    """Pressurized alchemical glass cylinder wall with liquid meniscus, bubbles & glass gleam."""
    _, _, w, h = rect
    liquid_top = max(1, int(round(h * (1.0 - fill_ratio))))
    em_coords = []
    for ry in range(h):
        for rx in range(w):
            if ry in cage_rows:
                col = RAMP_BRASS[0] if rx == 0 else (RAMP_BRASS[1] if rx == 1 else (RAMP_BRASS[3] if rx == w - 1 else RAMP_BRASS[2]))
                sheet.set_px(rect, rx, ry, col)
                continue
            if ry < liquid_top:
                # Empty headspace inside pressurized glass
                if rx == 0:
                    sheet.set_px(rect, rx, ry, C_GLASS_HI)
                elif rx == w - 1:
                    sheet.set_px(rect, rx, ry, C_GLASS_DARK)
                else:
                    sheet.set_px(rect, rx, ry, C_GLASS_MID)
            elif ry == liquid_top:
                # Bright glowing meniscus line
                col = C_VENOM_CORE if rx <= 1 else C_VENOM_HI
                sheet.set_px(rect, rx, ry, col, emissive=True)
                em_coords.append((rx, ry))
            else:
                # Glowing venom column with rising bubbles and vertical glass specular
                bubble = (rx == 1 and ry in (liquid_top + 3, liquid_top + 7)) or (rx == max(0, w - 2) and ry in (liquid_top + 5, liquid_top + 10))
                if bubble:
                    col = C_VENOM_CORE
                elif rx == 0:
                    col = C_VENOM_HI
                elif rx == w - 1:
                    col = C_VENOM_DEEP
                elif ry == h - 1:
                    col = C_VENOM_DEEP
                else:
                    col = C_VENOM_MID
                sheet.set_px(rect, rx, ry, col, emissive=True)
                em_coords.append((rx, ry))
    # Subtle glass rim glint on top edge
    if h >= 4 and w >= 3:
        sheet.set_px(rect, 0, 0, C_GLASS_HI)
    return em_coords


def paint_brass_cap(sheet: TextureSheet128, rect, has_stud: bool = False):
    sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=False, bevel=True)
    _, _, w, h = rect
    if has_stud and w >= 3 and h >= 3:
        sheet.set_px(rect, w // 2, h // 2, C_VENOM_HI, emissive=True)


def paint_buckle(sheet: TextureSheet128, rect, x0: int, y0: int, bw: int = 4, bh: int = 3):
    for dy in range(bh):
        for dx in range(bw):
            edge = dx in (0, bw - 1) or dy in (0, bh - 1)
            if edge:
                col = RAMP_BRASS[0] if (dx == 0 and dy == 0) else (RAMP_BRASS[4] if (dx == bw - 1 or dy == bh - 1) else RAMP_BRASS[1])
            else:
                col = RAMP_LEATHER[4]
            sheet.set_px(rect, x0 + dx, y0 + dy, col)
    if bw >= 3 and bh >= 3:
        sheet.set_px(rect, x0 + bw // 2, y0 + bh // 2, RAMP_BRASS[0])


def paint_plague_hood_faces(sheet: TextureSheet128, hood_uvs, is_t2: bool = False):
    """Paints the 6 unique faces of the main apothecary hood/cowl shell."""
    # Top: arched leather hood seam with moss cloth sides
    hu = hood_uvs["up"]
    sheet.shade_leather_panel(hu, RAMP_HIDE, stitched=False)
    for rx in range(2, 14):
        sheet.set_px(hu, rx, 7, RAMP_HIDE[0] if rx % 2 == 0 else RAMP_HIDE[4])
        sheet.set_px(hu, rx, 8, RAMP_HIDE[4])
    sheet.paint_beveled_trim(hu, RAMP_BRASS if is_t2 else RAMP_PLUM, horizontal=True, pos=15, start=1, end=15)

    # Bottom: shadowed neck opening
    sheet.fill_face(hood_uvs["down"], RAMP_HIDE[4])

    # Back (+Z south): dark moss-olive cloth panel with plum trim & brass clasp
    hs = hood_uvs["south"]
    sheet.shade_cloth_panel(hs, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_rect(hs, 0, 0, 16, 4, RAMP_HIDE[3])
    sheet.paint_beveled_trim(hs, RAMP_PLUM, horizontal=True, pos=13, start=0, end=16, thickness=2)
    sheet.paint_beveled_trim(hs, RAMP_BRASS, horizontal=True, pos=15, start=1, end=15, thickness=1)
    # Central stitched back hood seam
    for ry in range(1, 14):
        sheet.set_px(hs, 7, ry, RAMP_HIDE[4])
        sheet.set_px(hs, 8, ry, RAMP_HIDE[0] if ry % 3 == 0 else RAMP_MOSS[3])
    if is_t2:
        paint_buckle(sheet, hs, 6, 6, 4, 3)

    # Sides (east / west): oiled hide hood edge + moss cloth temple + plum nape band + rivets
    for fname in ("east", "west"):
        sf = hood_uvs[fname]
        sheet.shade_cloth_panel(sf, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
        # Front leather hood rim framing mask
        front_edge = 0 if fname == "west" else 11
        if fname == "west":
            sheet.fill_rect(sf, 0, 0, 5, 16, RAMP_HIDE[2])
            sheet.vline(sf, 0, RAMP_HIDE[0])
            sheet.vline(sf, 4, RAMP_HIDE[4])
            for ry in range(2, 14, 3):
                sheet.set_px(sf, 2, ry, RAMP_BRASS[1] if is_t2 else RAMP_LEATHER[0])
        else:
            sheet.fill_rect(sf, 11, 0, 16, 16, RAMP_HIDE[2])
            sheet.vline(sf, 15, RAMP_HIDE[0])
            sheet.vline(sf, 11, RAMP_HIDE[4])
            for ry in range(2, 14, 3):
                sheet.set_px(sf, 13, ry, RAMP_BRASS[1] if is_t2 else RAMP_LEATHER[0])
        sheet.paint_beveled_trim(sf, RAMP_PLUM, horizontal=True, pos=13, start=0, end=16, thickness=2)
        sheet.paint_beveled_trim(sf, RAMP_BRASS, horizontal=True, pos=15, start=0, end=16, thickness=1)
        if is_t2:
            # Side iron/brass reinforcement band
            sheet.paint_beveled_trim(sf, RAMP_IRON, horizontal=True, pos=5, start=1, end=15, thickness=1)
        _ = front_edge

    # Front (-Z north): shadowed plague-doctor mask face with stitched cheek panels & recessed eye glow
    hn = hood_uvs["north"]
    sheet.fill_face(hn, RAMP_HIDE[4])
    sheet.shade_leather_panel(hn, RAMP_HIDE, stitched=False)
    # Recessed eye socket shadow bands behind goggles
    sheet.fill_rect(hn, 1, 5, 7, 10, RAMP_HIDE[4])
    sheet.fill_rect(hn, 9, 5, 15, 10, RAMP_HIDE[4])
    # Subtle inner mask glow behind the 3D goggle cubes
    em_pts = []
    for gx0 in (2, 10):
        sheet.fill_rect(hn, gx0, 6, gx0 + 4, 9, C_VENOM_DEEP, emissive=True)
        sheet.fill_rect(hn, gx0 + 1, 7, gx0 + 3, 8, C_VENOM_MID, emissive=True)
        em_pts.extend([(gx0 + 1, 7), (gx0 + 2, 7)])
    # Center stitched nasal bridge + brass forehead clasp
    for ry in range(1, 15):
        sheet.set_px(hn, 7, ry, RAMP_HIDE[4])
        sheet.set_px(hn, 8, ry, RAMP_BRASS[2] if (is_t2 and ry <= 9) else (RAMP_HIDE[0] if ry % 2 == 0 else RAMP_HIDE[3]))
    # Diagonal stitched mask seams flanking the beak mount
    for i in range(4):
        sheet.set_px(hn, 4 - i, 11 + i, RAMP_LEATHER[0] if i % 2 == 0 else RAMP_HIDE[4])
        sheet.set_px(hn, 11 + i, 11 + i, RAMP_LEATHER[0] if i % 2 == 0 else RAMP_HIDE[4])
    # Brow trim across forehead
    sheet.paint_beveled_trim(hn, RAMP_BRASS, horizontal=True, pos=2, start=1, end=15, thickness=1)
    if is_t2:
        sheet.set_px(hn, 7, 2, C_VENOM_HI, emissive=True)
        sheet.set_px(hn, 8, 2, C_VENOM_CORE, emissive=True)
        em_pts.extend([(7, 2), (8, 2)])
    # Lower chin plum/brass trim
    sheet.paint_beveled_trim(hn, RAMP_PLUM, horizontal=True, pos=14, start=1, end=15, thickness=1)
    sheet.paint_beveled_trim(hn, RAMP_BRASS, horizontal=True, pos=15, start=2, end=14, thickness=1)
    sheet.apply_rimlight(hn, em_pts, C_RIM_VENOM_1, C_RIM_VENOM_2)


def paint_torso_shell(sheet: TextureSheet128, body_uvs, is_t2: bool = False):
    """Heavy oiled-leather apothecary apron over dark moss-plum coat + back harness + emerald bounce."""
    # Up / down
    sheet.shade_cloth_panel(body_uvs["up"], RAMP_MOSS, folds=False)
    sheet.fill_rect(body_uvs["up"], 5, 0, 11, 8, RAMP_HIDE[4])
    sheet.fill_face(body_uvs["down"], RAMP_MOSS[4])

    # Front (-Z north): dark moss-plum robe + heavy stitched oiled-leather apothecary apron
    bn = body_uvs["north"]
    sheet.shade_cloth_panel(bn, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    # Deep plum collar V-lining under mantle
    for i in range(4):
        sheet.fill_rect(bn, 4 + i, i, 12 - i, i + 1, RAMP_PLUM[1 if i < 2 else 2])
    # Heavy leather apron panel (x=2..14, y=4..23)
    sheet.fill_rect(bn, 2, 4, 14, 24, RAMP_LEATHER[2])
    for ry in range(4, 24):
        for rx in range(2, 14):
            if rx in (2, 13) or ry == 4 or ry == 23:
                col = RAMP_LEATHER[4]
            elif rx == 7 or rx == 8:
                col = RAMP_LEATHER[3] if ry % 2 == 0 else RAMP_LEATHER[4]
            elif 4 <= rx <= 11 and 6 <= ry <= 14:
                col = RAMP_LEATHER[1] if (rx + ry) % 4 != 0 else RAMP_LEATHER[2]
            elif ry >= 18:
                col = RAMP_LEATHER[3]
            else:
                col = RAMP_LEATHER[2]
            sheet.set_px(bn, rx, ry, col)
    # Contrast apron edge stitching
    for ry in range(6, 22, 3):
        sheet.set_px(bn, 3, ry, RAMP_LEATHER[0])
        sheet.set_px(bn, 12, ry, RAMP_LEATHER[0])
    # Brass apron chest rivets & center fastener
    for cx, cy in ((3, 5), (12, 5), (3, 18), (12, 18)):
        sheet.set_px(bn, cx, cy, RAMP_BRASS[0])
        sheet.set_px(bn, cx, cy + 1, RAMP_BRASS[4])
    sheet.paint_beveled_trim(bn, RAMP_BRASS, horizontal=True, pos=4, start=2, end=14, thickness=1)
    # Plum flanking coat edges + brass piping on T2
    sheet.vline(bn, 0, RAMP_PLUM[2], 0, 24)
    sheet.vline(bn, 1, RAMP_PLUM[1], 0, 24)
    sheet.vline(bn, 14, RAMP_PLUM[1], 0, 24)
    sheet.vline(bn, 15, RAMP_PLUM[3], 0, 24)
    if is_t2:
        sheet.paint_beveled_trim(bn, RAMP_BRASS, horizontal=False, pos=1, start=1, end=23, thickness=1)
        sheet.paint_beveled_trim(bn, RAMP_BRASS, horizontal=False, pos=14, start=1, end=23, thickness=1)
        # Chest emerald condenser seal
        sheet.fill_rect(bn, 6, 8, 10, 12, RAMP_IRON[3])
        sheet.fill_rect(bn, 7, 9, 9, 11, C_VENOM_HI, emissive=True)
        sheet.set_px(bn, 7, 9, C_VENOM_CORE, emissive=True)
        sheet.apply_rimlight(bn, [(7, 9), (8, 9), (7, 10), (8, 10)], C_RIM_VENOM_1, C_RIM_VENOM_2)
    # Diagonal bandolier shadow baked cleanly onto apron behind 3D strap
    for i in range(14):
        sx = 1 + i
        sy = 2 + i
        if 0 <= sx < 16 and 0 <= sy < 24:
            sheet.set_px(bn, sx, sy, RAMP_HIDE[4])
            if sy + 1 < 24:
                sheet.set_px(bn, sx, sy + 1, RAMP_HIDE[3])
    # Belt backing shadow at y=19..22
    sheet.fill_rect(bn, 0, 19, 16, 22, RAMP_HIDE[4])
    paint_buckle(sheet, bn, 6, 19, 4, 3)

    # Back (+Z south): moss coat, plum spine seam, leather harness cross-straps + tank glow bounce
    bs = body_uvs["south"]
    sheet.shade_cloth_panel(bs, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_rect(bs, 6, 0, 10, 24, RAMP_PLUM[2])
    sheet.vline(bs, 6, RAMP_PLUM[3])
    sheet.vline(bs, 9, RAMP_PLUM[3])
    # Leather X-harness supporting the venom tank rig
    for i in range(16):
        sheet.set_px(bs, i, 2 + i, RAMP_LEATHER[3])
        sheet.set_px(bs, 15 - i, 2 + i, RAMP_LEATHER[3])
        if 3 + i < 24:
            sheet.set_px(bs, i, 3 + i, RAMP_LEATHER[4])
            sheet.set_px(bs, 15 - i, 3 + i, RAMP_LEATHER[4])
    # Soft emerald ambient bounce light behind the twin tanks
    back_em_zone = [(rx, ry) for rx in (4, 5, 10, 11) for ry in range(6, 17, 2)]
    sheet.apply_rimlight(bs, back_em_zone, C_RIM_VENOM_1, C_RIM_VENOM_2)
    sheet.paint_beveled_trim(bs, RAMP_BRASS, horizontal=True, pos=22, start=0, end=16, thickness=1)
    if is_t2:
        sheet.paint_beveled_trim(bs, RAMP_IRON, horizontal=True, pos=5, start=2, end=14, thickness=1)
        sheet.paint_beveled_trim(bs, RAMP_IRON, horizontal=True, pos=17, start=2, end=14, thickness=1)

    # Sides (east / west): plum gusset with side leather apron tie straps
    for fname in ("east", "west"):
        sf = body_uvs[fname]
        sheet.shade_cloth_panel(sf, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
        for ry in (7, 13, 19):
            sheet.fill_rect(sf, 0, ry, 8, ry + 2, RAMP_LEATHER[3])
            sheet.set_px(sf, 3, ry, RAMP_BRASS[1])
            sheet.set_px(sf, 4, ry, RAMP_BRASS[3])


def paint_sleeve_faces(sheet: TextureSheet128, sleeve_uvs, is_t2: bool = False):
    """Dark moss & plum alchemist sleeve with rolled elbow strap and leather forearm."""
    sheet.shade_cloth_panel(sleeve_uvs["up"], RAMP_MOSS, folds=False)
    sheet.fill_face(sleeve_uvs["down"], RAMP_HIDE[4])
    for fname in ("north", "south", "east", "west"):
        sf = sleeve_uvs[fname]
        sheet.shade_cloth_panel(sf, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
        # Subtle plum upper-arm stripe
        sheet.fill_rect(sf, 0, 5, 8, 8, RAMP_PLUM[2])
        sheet.paint_beveled_trim(sf, RAMP_PLUM, horizontal=True, pos=5, start=0, end=8, thickness=1)
        # Elbow leather binding strap
        sheet.fill_rect(sf, 0, 11, 8, 13, RAMP_LEATHER[3])
        sheet.set_px(sf, 3, 11, RAMP_BRASS[1])
        sheet.set_px(sf, 4, 12, RAMP_BRASS[4])
        # Lower forearm transitions cleanly into oiled leather beneath gauntlet cuff
        sheet.fill_rect(sf, 0, 15, 8, 24, RAMP_LEATHER[2])
        sheet.shade_leather_panel((sf[0], sf[1] + 15, 8, 9), RAMP_LEATHER, stitched=True)
        if is_t2 and fname in ("east", "west"):
            sheet.paint_beveled_trim(sf, RAMP_BRASS, horizontal=True, pos=13, start=0, end=8, thickness=1)


def paint_leg_faces(sheet: TextureSheet128, leg_uvs, is_t2: bool = False):
    """Dark moss trousers with plum piping, oiled leather thigh straps, and brass buckle."""
    sheet.shade_cloth_panel(leg_uvs["up"], RAMP_MOSS, folds=False)
    sheet.fill_face(leg_uvs["down"], RAMP_LEATHER[4])
    for fname in ("north", "south", "east", "west"):
        sf = leg_uvs[fname]
        sheet.shade_cloth_panel(sf, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
        # Plum side/center seam
        sheet.vline(sf, 0, RAMP_PLUM[2])
        if fname == "north":
            # Thigh leather guard strap
            sheet.fill_rect(sf, 0, 5, 8, 8, RAMP_LEATHER[3])
            paint_buckle(sheet, sf, 2, 5, 4, 3)
            # Knee pad leather reinforcement
            sheet.fill_rect(sf, 1, 10, 7, 15, RAMP_HIDE[2])
            sheet.border_rect((sf[0] + 1, sf[1] + 10, 6, 5), RAMP_BRASS[2] if is_t2 else RAMP_HIDE[4])
            if is_t2:
                sheet.set_px(sf, 2, 11, RAMP_BRASS[0])
                sheet.set_px(sf, 5, 11, RAMP_BRASS[0])
        elif fname == "south":
            sheet.fill_rect(sf, 0, 5, 8, 8, RAMP_LEATHER[4])
            sheet.paint_beveled_trim(sf, RAMP_PLUM, horizontal=True, pos=17, start=0, end=8, thickness=1)
        else:
            sheet.fill_rect(sf, 0, 5, 8, 8, RAMP_LEATHER[3])
            sheet.set_px(sf, 3, 6, RAMP_BRASS[1])
            if is_t2:
                sheet.vline(sf, 4, RAMP_BRASS[2], 10, 19)


def paint_boot_faces(sheet: TextureSheet128, boot_uvs, is_t2: bool = False):
    """Heavy buckled leather apothecary boots with sole & optional T2 emerald seam glint."""
    sheet.shade_leather_panel(boot_uvs["up"], RAMP_LEATHER, stitched=False)
    sheet.fill_face(boot_uvs["down"], RAMP_HIDE[4])
    for fname in ("north", "south", "east", "west"):
        sf = boot_uvs[fname]
        sheet.shade_leather_panel(sf, RAMP_LEATHER, stitched=False)
        # Heavy acid-proof rubber/iron sole (bottom 2 rows)
        sheet.fill_rect(sf, 0, 8, 8, 10, RAMP_HIDE[4])
        sheet.hline(sf, 8, RAMP_IRON[3] if is_t2 else RAMP_HIDE[3])
        # Ankle leather buckle strap
        sheet.fill_rect(sf, 0, 3, 8, 5, RAMP_HIDE[3])
        if fname in ("north", "east", "west"):
            sheet.set_px(sf, 3, 3, RAMP_BRASS[0])
            sheet.set_px(sf, 4, 3, RAMP_BRASS[2])
            sheet.set_px(sf, 3, 4, RAMP_BRASS[3])
        if is_t2 and fname in ("east", "west"):
            # Emerald alchemical seam glint running down outer boot channel
            for ry in range(1, 7):
                col = C_VENOM_CORE if ry == 2 else (C_VENOM_HI if ry in (3, 4) else C_VENOM_MID)
                sheet.set_px(sf, 6, ry, col, emissive=True)
            sheet.apply_rimlight(sf, [(6, ry) for ry in range(1, 7)], C_RIM_VENOM_1, C_RIM_VENOM_2)


# ==============================================================================
# BUILDER 1: VENOMWEAVER (Alchemist Late T1)
# ==============================================================================
def build_venomweaver_model():
    sheet = TextureSheet128()
    head, body, leg_torso, rarm, larm, rleg, lleg, rboot, lboot = [], [], [], [], [], [], [], [], []

    # ---- HEAD: Apothecary hood, stitched leather plague beak, round brass emerald goggles ----
    c_hood, uv_hood = add_box(sheet, [-4, 24, -4], [8, 8, 8], inflate=0.52)
    paint_plague_hood_faces(sheet, uv_hood, is_t2=False)
    head.append(c_hood)

    # Low sculpted brow ridge / hood brim
    c_brim, uv_brim = add_box(sheet, [-4.7, 30.8, -5.1], [9.4, 1.0, 10.2], inflate=0.05, symmetric=True)
    for fname, rect in uv_brim.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=1, start=0, end=rect[2], thickness=1)
    head.append(c_brim)

    # Hood rear fold draping slightly behind neck (+Z) — sculpted pointed apothecary cowl
    c_tail, uv_tail = add_box(sheet, [-2.4, 26.8, 3.8], [4.8, 3.8, 2.5], symmetric=True, share_caps=False)
    for fname, rect in uv_tail.items():
        sheet.shade_cloth_panel(rect, RAMP_MOSS, folds=True)
        if fname in ("south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_PLUM, horizontal=True, pos=rect[3] - 1, thickness=1)
    head.append(c_tail)
    c_tail2, uv_tail2 = add_box(sheet, [-1.4, 25.4, 5.2], [2.8, 2.4, 1.8], symmetric=True, share_caps=False)
    for fname, rect in uv_tail2.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname == "south" else RAMP_MOSS, folds=False)
        if fname in ("south", "east"):
            sheet.set_px(rect, rect[2] // 2, rect[3] - 1, RAMP_BRASS[2])
    head.append(c_tail2)

    # Neck scarf / plum-moss collar under chin & beak
    c_scarf, uv_scarf = add_box(sheet, [-4.5, 23.2, -4.5], [9.0, 1.5, 9.0], symmetric=True)
    for fname, rect in uv_scarf.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM, folds=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_MOSS, horizontal=True, pos=0, thickness=1)
    head.append(c_scarf)

    # Round brass goggles with glowing emerald lenses (shared UV between left & right)
    c_gr, uv_gog = add_box(sheet, [-3.3, 27.3, -5.25], [2.6, 2.5, 1.1], symmetric=True)
    paint_goggle_face(sheet, uv_gog["north"], is_t2=False)
    sheet.shade_metal_plate(uv_gog["east"], RAMP_BRASS, rivets=False, bevel=True)
    sheet.shade_metal_plate(uv_gog["up"], RAMP_BRASS, rivets=False, bevel=True)
    sheet.fill_face(uv_gog["south"], RAMP_BRASS[4])
    head.append(c_gr)
    head.append(make_geo_cube_128([0.7, 27.3, -5.25], [2.6, 2.5, 1.1], uv_gog))

    # Sculpted 3-segment curved leather plague beak (sleek continuous downward taper)
    c_bk1, uv_bk1 = add_box(sheet, [-1.85, 25.0, -6.6], [3.7, 2.7, 2.6], symmetric=True, share_caps=False, share_back=True)
    for fname in ("up", "down", "north", "south"):
        paint_stitched_hide(sheet, uv_bk1[fname], ridge_pos=uv_bk1[fname][2] // 2)
    paint_stitched_hide(sheet, uv_bk1["east"], vents=True)
    sheet.paint_beveled_trim(uv_bk1["up"], RAMP_BRASS, horizontal=False, pos=uv_bk1["up"][2] // 2, thickness=1)
    head.append(c_bk1)

    c_bk2, uv_bk2 = add_box(sheet, [-1.35, 24.55, -8.7], [2.7, 2.25, 2.7], symmetric=True, share_caps=False, share_back=True)
    for fname in ("up", "down", "north", "south"):
        paint_stitched_hide(sheet, uv_bk2[fname], ridge_pos=uv_bk2[fname][2] // 2)
    paint_stitched_hide(sheet, uv_bk2["east"], vents=True)
    # Brass binding ring around mid-beak
    sheet.paint_beveled_trim(uv_bk2["east"], RAMP_BRASS, horizontal=False, pos=1, thickness=1)
    sheet.paint_beveled_trim(uv_bk2["up"], RAMP_BRASS, horizontal=True, pos=1, thickness=1)
    head.append(c_bk2)

    c_bk3, uv_bk3 = add_box(sheet, [-0.85, 24.1, -10.5], [1.7, 1.75, 2.4], symmetric=True, share_caps=False, share_back=True)
    for fname, rect in uv_bk3.items():
        paint_stitched_hide(sheet, rect)
    sheet.set_px(uv_bk3["north"], 1, 1, RAMP_BRASS[0])
    sheet.set_px(uv_bk3["east"], 1, 1, RAMP_BRASS[1])
    head.append(c_bk3)

    # ---- BODY: Apron coat, high mantle, diagonal bandolier + 3 vials, belt, satchel, hip flasks, BACK TANKS ----
    c_body, uv_body = add_box(sheet, [-4, 12, -2], [8, 12, 4], inflate=0.36)
    paint_torso_shell(sheet, uv_body, is_t2=False)
    body.append(c_body)

    # High draped apothecary mantle / shoulder cowl (kept inside torso X bounds)
    c_mantle, uv_mantle = add_box(sheet, [-4.6, 21.6, -2.9], [9.2, 2.6, 5.8], symmetric=True)
    for fname, rect in uv_mantle.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname in ("north", "south") else RAMP_MOSS, folds=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    body.append(c_mantle)

    # Thick utility belt around waist (satchel & flasks painted crisply into torso shell)
    c_belt, uv_belt = add_box(sheet, [-4.5, 12.6, -2.55], [9.0, 1.8, 5.1], symmetric=True)
    for fname, rect in uv_belt.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=False)
        if fname == "north":
            paint_buckle(sheet, rect, 7, 0, 4, 4)
        elif fname == "south":
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=1, start=2, end=16, thickness=1)
    body.append(c_belt)

    # ---- SIGNATURE BACK (+Z): Larger Unified Twin Venom Tanks right above belt ----
    c_tk_l, uv_tk = add_box(sheet, [-3.2, 15.4, 2.3], [2.6, 7.0, 2.4], symmetric=True, share_caps=False, share_back=False)
    for fname in ("north", "south", "east"):
        r = uv_tk[fname]
        paint_venom_tank_wall(sheet, r, fill_ratio=0.80, cage_rows=(1, 6, 11))
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=r[3] - 1, thickness=1)
    paint_brass_cap(sheet, uv_tk["up"], has_stud=True)
    paint_brass_cap(sheet, uv_tk["down"], has_stud=False)
    body.append(c_tk_l)
    body.append(make_geo_cube_128([0.6, 15.4, 2.3], [2.6, 7.0, 2.4], uv_tk))

    # ---- LEGGING TORSO LAYER ----
    c_lt, uv_lt = add_box(sheet, [-4, 11.2, -2], [8, 3.6, 4], inflate=0.28, symmetric=True)
    for fname, rect in uv_lt.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname in ("north", "south") else RAMP_MOSS, folds=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    leg_torso.append(c_lt)

    # ---- ARMS (Asymmetric surgeon's pauldron on Right, lighter flap on Left) ----
    c_ra, uv_arm = add_box(sheet, [-8, 12, -2], [4, 12, 4], inflate=0.30, symmetric=True)
    paint_sleeve_faces(sheet, uv_arm, is_t2=False)
    rarm.append(c_ra)
    larm.append(make_geo_cube_128([4, 12, -2], [4, 12, 4], uv_arm, inflate=0.30))

    # Right Arm heavy 2-tier oiled leather surgeon's pauldron
    c_rp1, uv_rp1 = add_box(sheet, [-8.75, 20.4, -2.6], [5.1, 3.9, 5.2], symmetric=True, share_caps=False, share_back=True)
    for fname, rect in uv_rp1.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    rarm.append(c_rp1)

    c_rp2, uv_rp2 = add_box(sheet, [-9.05, 18.0, -2.4], [4.7, 2.6, 4.8], symmetric=True, share_back=True)
    for fname, rect in uv_rp2.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=False)
        if fname in ("north", "east"):
            sheet.set_px(rect, rect[2] // 2, 2, RAMP_BRASS[0])
    rarm.append(c_rp2)

    # Left Arm lighter stitched shoulder flap
    c_lp1, uv_lp1 = add_box(sheet, [3.65, 21.3, -2.5], [4.9, 2.9, 5.0], symmetric=True, share_back=True)
    for fname, rect in uv_lp1.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname == "up" else RAMP_LEATHER, folds=False)
        if fname in ("north", "east"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    larm.append(c_lp1)

    # Flared chemical-proof cuffed gauntlets (shared between arms)
    c_rg, uv_gnt = add_box(sheet, [-8.5, 11.9, -2.5], [5.0, 4.7, 5.0], symmetric=True, share_back=True)
    for fname, rect in uv_gnt.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE if fname == "down" else RAMP_LEATHER, stitched=(fname != "down"))
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
            sheet.fill_rect(rect, 0, 1, rect[2], 3, RAMP_PLUM[2])
    rarm.append(c_rg)
    larm.append(make_geo_cube_128([3.5, 11.9, -2.5], [5.0, 4.7, 5.0], uv_gnt))

    # Forearm reagent vial strapped to outer right gauntlet + leather strap on left forearm
    c_rv, uv_rv = add_box(sheet, [-9.15, 13.4, -0.5], [1.0, 2.5, 1.0], symmetric=True, share_back=True)
    for fname in ("north", "east"):
        paint_vial_face(sheet, uv_rv[fname], venom=True, fill_ratio=0.76)
    sheet.fill_face(uv_rv["up"], C_CORK_HI)
    sheet.fill_face(uv_rv["down"], RAMP_BRASS[3])
    rarm.append(c_rv)
    c_lstrap, uv_lstrap = add_box(sheet, [3.4, 15.6, -2.6], [5.2, 0.9, 5.2], symmetric=True, share_back=True)
    for fname, rect in uv_lstrap.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=False)
    larm.append(c_lstrap)

    # ---- LEGS & COAT-TAILS ----
    c_rl, uv_leg = add_box(sheet, [-4, 2, -2], [4, 10, 4], inflate=0.25, symmetric=True)
    paint_leg_faces(sheet, uv_leg, is_t2=False)
    rleg.append(c_rl)
    lleg.append(make_geo_cube_128([0, 2, -2], [4, 10, 4], uv_leg, inflate=0.25))

    # Protective front knee-apron splash flaps
    c_af_r, uv_af = add_box(sheet, [-4.15, 5.2, -2.75], [4.0, 7.2, 0.7], symmetric=True, share_back=True)
    for fname, rect in uv_af.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=True)
        if fname == "north":
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 2, start=1, end=rect[2] - 1, thickness=1)
    rleg.append(c_af_r)
    lleg.append(make_geo_cube_128([0.15, 5.2, -2.75], [4.0, 7.2, 0.7], uv_af))

    # Back split moss/plum coat tails
    c_ct_r, uv_ct = add_box(sheet, [-4.05, 4.6, 2.2], [3.9, 7.8, 0.7], symmetric=True, share_back=True)
    for fname, rect in uv_ct.items():
        sheet.shade_cloth_panel(rect, RAMP_MOSS, folds=True)
        if fname in ("north", "south"):
            sheet.paint_beveled_trim(rect, RAMP_PLUM, horizontal=True, pos=rect[3] - 2, thickness=2)
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    rleg.append(c_ct_r)
    lleg.append(make_geo_cube_128([0.15, 4.6, 2.2], [3.9, 7.8, 0.7], uv_ct))

    # ---- BOOTS: Heavy buckled leather + flared cuff + tarnished brass toe caps ----
    c_rb, uv_boot = add_box(sheet, [-4, 0, -2], [4, 5, 4], inflate=0.45, symmetric=True)
    paint_boot_faces(sheet, uv_boot, is_t2=False)
    rboot.append(c_rb)
    lboot.append(make_geo_cube_128([0, 0, -2], [4, 5, 4], uv_boot, inflate=0.45))

    c_rc, uv_bc = add_box(sheet, [-4.45, 4.5, -2.45], [4.9, 1.2, 4.9], symmetric=True, share_back=True)
    for fname, rect in uv_bc.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
    rboot.append(c_rc)
    lboot.append(make_geo_cube_128([-0.45, 4.5, -2.45], [4.9, 1.2, 4.9], uv_bc))

    c_rt, uv_toe = add_box(sheet, [-4.2, 0.0, -2.95], [4.4, 1.8, 1.0], symmetric=True, share_back=True)
    for fname, rect in uv_toe.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=(fname == "north"))
    rboot.append(c_rt)
    lboot.append(make_geo_cube_128([-0.2, 0.0, -2.95], [4.4, 1.8, 1.0], uv_toe))

    bones = make_standard_armor_bones(head, body, leg_torso, rarm, larm, rleg, lleg, rboot, lboot)
    return bones, sheet


# ==============================================================================
# BUILDER 2: PLAGUE PARAGON (Alchemist Late T2)
# ==============================================================================
def build_plague_paragon_model():
    sheet = TextureSheet128()
    head, body, leg_torso, rarm, larm, rleg, lleg, rboot, lboot = [], [], [], [], [], [], [], [], []

    # ---- HEAD: Taller field-surgeon hat + riveted cowl + LONGER brass beak + TWIN RESPIRATOR CANISTERS ----
    c_hood, uv_hood = add_box(sheet, [-4, 24, -4], [8, 8, 8], inflate=0.52)
    paint_plague_hood_faces(sheet, uv_hood, is_t2=True)
    head.append(c_hood)

    # Wide rimmed field-surgeon hat brim (wider & bolder than T1)
    c_brim, uv_brim = add_box(sheet, [-6.0, 31.0, -6.0], [12.0, 1.0, 12.0], symmetric=True)
    for fname, rect in uv_brim.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=1, thickness=1)
        elif fname == "up":
            sheet.border_rect(rect, RAMP_BRASS[2])
            sheet.border_rect((rect[0] + 1, rect[1] + 1, rect[2] - 2, rect[3] - 2), RAMP_PLUM[2])
    head.append(c_brim)

    # Taller rimmed field-surgeon hat crown with brass & plum band
    c_crown, uv_crown = add_box(sheet, [-4.3, 31.9, -4.3], [8.6, 3.2, 8.6], symmetric=True, share_caps=False)
    for fname, rect in uv_crown.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE if fname != "up" else RAMP_LEATHER, stitched=False)
        if fname in ("north", "south", "east", "west"):
            sheet.fill_rect(rect, 0, rect[3] - 2, rect[2], rect[3], RAMP_PLUM[2])
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
            if fname == "north":
                paint_buckle(sheet, rect, 6, 3, 4, 3)
                sheet.set_px(rect, 8, 4, C_VENOM_CORE, emissive=True)
    head.append(c_crown)

    # Reinforced cowl scarf framing neck & mask base
    c_scarf, uv_scarf = add_box(sheet, [-4.65, 23.1, -4.65], [9.3, 1.6, 9.3], symmetric=True)
    for fname, rect in uv_scarf.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM, folds=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=1, thickness=1)
    head.append(c_scarf)

    # Heavier brass/iron goggles with glowing emerald lenses
    c_gr, uv_gog = add_box(sheet, [-3.4, 27.2, -5.45], [2.7, 2.6, 1.2], symmetric=True)
    paint_goggle_face(sheet, uv_gog["north"], is_t2=True)
    sheet.shade_metal_plate(uv_gog["east"], RAMP_IRON, rivets=False, bevel=True)
    sheet.shade_metal_plate(uv_gog["up"], RAMP_BRASS, rivets=False, bevel=True)
    sheet.fill_face(uv_gog["south"], RAMP_IRON[4])
    head.append(c_gr)
    head.append(make_geo_cube_128([0.7, 27.2, -5.45], [2.7, 2.6, 1.2], uv_gog))

    # Longer 4-segment reinforced brass-and-leather plague beak (sleek continuous curve to -12.1!)
    c_bk1, uv_bk1 = add_box(sheet, [-1.95, 24.9, -6.8], [3.9, 2.8, 2.8], symmetric=True, share_caps=False, share_back=True)
    for fname in ("up", "down", "north", "south"):
        paint_stitched_hide(sheet, uv_bk1[fname], ridge_pos=uv_bk1[fname][2] // 2)
    paint_stitched_hide(sheet, uv_bk1["east"], vents=True)
    sheet.paint_beveled_trim(uv_bk1["up"], RAMP_BRASS, horizontal=False, pos=uv_bk1["up"][2] // 2, thickness=1)
    head.append(c_bk1)

    c_bk2, uv_bk2 = add_box(sheet, [-1.45, 24.5, -8.9], [2.9, 2.35, 2.7], symmetric=True, share_caps=False, share_back=True)
    for fname in ("up", "down", "north", "south"):
        paint_stitched_hide(sheet, uv_bk2[fname], ridge_pos=uv_bk2[fname][2] // 2)
    paint_stitched_hide(sheet, uv_bk2["east"], vents=True)
    sheet.paint_beveled_trim(uv_bk2["east"], RAMP_BRASS, horizontal=False, pos=1, thickness=1)
    sheet.paint_beveled_trim(uv_bk2["up"], RAMP_BRASS, horizontal=False, pos=uv_bk2["up"][2] // 2, thickness=1)
    head.append(c_bk2)

    c_bk3, uv_bk3 = add_box(sheet, [-1.0, 24.1, -10.7], [2.0, 1.9, 2.4], symmetric=True, share_caps=False, share_back=True)
    for fname, rect in uv_bk3.items():
        paint_stitched_hide(sheet, rect)
    sheet.paint_beveled_trim(uv_bk3["east"], RAMP_IRON, horizontal=False, pos=2, thickness=1)
    sheet.paint_beveled_trim(uv_bk3["up"], RAMP_BRASS, horizontal=False, pos=uv_bk3["up"][2] // 2, thickness=1)
    head.append(c_bk3)

    c_bk4, uv_bk4 = add_box(sheet, [-0.6, 23.75, -12.2], [1.2, 1.4, 2.0], symmetric=True, share_caps=False, share_back=True)
    for fname, rect in uv_bk4.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=False)
    sheet.set_px(uv_bk4["north"], 1, 1, RAMP_BRASS[0])
    head.append(c_bk4)

    # SIGNATURE T2 HEAD: Twin side cylindrical respirator filter canisters with brass caps & emerald LEDs
    c_res_r, uv_res = add_box(sheet, [-5.6, 24.4, -5.85], [1.9, 1.9, 2.8], symmetric=True, share_caps=False, share_back=False)
    # Front cap with glowing emerald status dot + intake vents
    rn = uv_res["north"]
    sheet.shade_metal_plate(rn, RAMP_BRASS, rivets=False)
    sheet.set_px(rn, 1, 1, C_VENOM_CORE, emissive=True)
    sheet.set_px(rn, 2, 1, C_VENOM_HI, emissive=True)
    sheet.set_px(rn, 1, 2, RAMP_IRON[4])
    sheet.set_px(rn, 2, 2, RAMP_IRON[4])
    # Cylinder body grooved metal + rear cap
    for fname in ("east", "up", "down"):
        sr = uv_res[fname]
        sheet.shade_metal_plate(sr, RAMP_IRON, rivets=False)
        sheet.paint_beveled_trim(sr, RAMP_BRASS, horizontal=False, pos=0, thickness=1)
        sheet.paint_beveled_trim(sr, RAMP_BRASS, horizontal=False, pos=sr[2] - 1, thickness=1)
    sheet.shade_metal_plate(uv_res["south"], RAMP_BRASS, rivets=False)
    head.append(c_res_r)
    head.append(make_geo_cube_128([3.7, 24.4, -5.85], [1.9, 1.9, 2.8], uv_res))

    # ---- BODY: Reinforced apron, broader mantle, 4-vial bandolier, BIG TWIN-TANK CONDENSER RIG ----
    c_body, uv_body = add_box(sheet, [-4, 12, -2], [8, 12, 4], inflate=0.36)
    paint_torso_shell(sheet, uv_body, is_t2=True)
    body.append(c_body)

    # Broader T2 layered mantle with riveted brass corners (kept inside torso X bounds)
    c_mantle, uv_mantle = add_box(sheet, [-4.75, 21.5, -3.1], [9.5, 2.9, 6.2], symmetric=True)
    for fname, rect in uv_mantle.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname in ("north", "south") else RAMP_MOSS, folds=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
            sheet.set_px(rect, 1, 1, RAMP_BRASS[0])
            sheet.set_px(rect, rect[2] - 2, 1, RAMP_BRASS[0])
    body.append(c_mantle)

    # Reinforced utility belt around waist (satchel & flasks painted crisply into torso shell)
    c_belt, uv_belt = add_box(sheet, [-4.55, 12.5, -2.6], [9.1, 1.9, 5.2], symmetric=True)
    for fname, rect in uv_belt.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=False)
        if fname == "north":
            paint_buckle(sheet, rect, 7, 0, 5, 4)
            sheet.set_px(rect, 9, 1, C_VENOM_HI, emissive=True)
        elif fname == "south":
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=1, thickness=1)
    body.append(c_belt)

    # ---- SIGNATURE T2 BACK (+Z): Larger Unified Twin Venom Tanks + Central Condenser right above belt ----
    c_tk_l, uv_tk = add_box(sheet, [-3.7, 15.0, 2.3], [2.8, 7.6, 2.6], symmetric=True, share_caps=False, share_back=False)
    for fname in ("north", "south", "east"):
        r = uv_tk[fname]
        paint_venom_tank_wall(sheet, r, fill_ratio=0.84, cage_rows=(1, 5, 10, 13))
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=r[3] - 1, thickness=1)
    paint_brass_cap(sheet, uv_tk["up"], has_stud=True)
    paint_brass_cap(sheet, uv_tk["down"], has_stud=False)
    body.append(c_tk_l)
    body.append(make_geo_cube_128([0.9, 15.0, 2.3], [2.8, 7.6, 2.6], uv_tk))

    # Central brass condenser chamber with glowing emerald pressure gauge window
    c_cond, uv_cond = add_box(sheet, [-0.95, 15.8, 2.3], [1.9, 6.2, 2.0], symmetric=True, share_back=False)
    for fname, rect in uv_cond.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=False)
    cs = uv_cond["south"]
    sheet.fill_rect(cs, 1, 2, 3, 10, RAMP_IRON[4])
    sheet.fill_rect(cs, 1, 3, 3, 9, C_VENOM_HI, emissive=True)
    sheet.set_px(cs, 1, 4, C_VENOM_CORE, emissive=True)
    body.append(c_cond)

    # ---- LEGGING TORSO LAYER ----
    c_lt, uv_lt = add_box(sheet, [-4, 11.2, -2], [8, 3.6, 4], inflate=0.28, symmetric=True)
    for fname, rect in uv_lt.items():
        sheet.shade_cloth_panel(rect, RAMP_PLUM if fname in ("north", "south") else RAMP_MOSS, folds=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    leg_torso.append(c_lt)

    # ---- ARMS (Heavy 3-tier asymmetric right surgeon's pauldron + twin forearm ampoules) ----
    c_ra, uv_arm = add_box(sheet, [-8, 12, -2], [4, 12, 4], inflate=0.30, symmetric=True)
    paint_sleeve_faces(sheet, uv_arm, is_t2=True)
    rarm.append(c_ra)
    larm.append(make_geo_cube_128([4, 12, -2], [4, 12, 4], uv_arm, inflate=0.30))

    # Right Arm 3-tier riveted pauldron
    c_rp1, uv_rp1 = add_box(sheet, [-8.95, 20.6, -2.75], [5.4, 3.9, 5.5], symmetric=True, share_caps=False, share_back=True)
    for fname, rect in uv_rp1.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=True)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
            if fname == "east":
                sheet.set_px(rect, rect[2] // 2, rect[3] // 2, C_VENOM_CORE, emissive=True)
    rarm.append(c_rp1)

    c_rp2, uv_rp2 = add_box(sheet, [-9.3, 18.2, -2.55], [4.9, 2.6, 5.1], symmetric=True, share_back=True)
    for fname, rect in uv_rp2.items():
        sheet.shade_metal_plate(rect, RAMP_IRON, rivets=(fname in ("north", "east")))
        if fname in ("north", "east"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    rarm.append(c_rp2)

    c_rp3, uv_rp3 = add_box(sheet, [-9.1, 16.4, -2.2], [4.5, 1.9, 4.4], symmetric=True, share_back=True)
    for fname, rect in uv_rp3.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE, stitched=False)
    rarm.append(c_rp3)

    # Left Arm reinforced brass-riveted shoulder mantle plate
    c_lp1, uv_lp1 = add_box(sheet, [3.55, 20.9, -2.65], [5.1, 3.4, 5.3], symmetric=True, share_back=True)
    for fname, rect in uv_lp1.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER if fname != "up" else RAMP_PLUM, stitched=True)
        if fname in ("north", "east"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    larm.append(c_lp1)

    # Flared cuffed gauntlets (shared)
    c_rg, uv_gnt = add_box(sheet, [-8.55, 11.9, -2.55], [5.1, 4.9, 5.1], symmetric=True, share_back=True)
    for fname, rect in uv_gnt.items():
        sheet.shade_leather_panel(rect, RAMP_HIDE if fname == "down" else RAMP_LEATHER, stitched=(fname != "down"))
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
            sheet.fill_rect(rect, 0, 1, rect[2], 3, RAMP_IRON[3])
    rarm.append(c_rg)
    larm.append(make_geo_cube_128([3.45, 11.9, -2.55], [5.1, 4.9, 5.1], uv_gnt))

    # Twin glowing venom ampoules strapped to outer right forearm
    c_amp1, uv_amp = add_box(sheet, [-9.3, 13.3, -1.25], [1.0, 2.7, 1.0], symmetric=True, share_back=True)
    for fname in ("north", "east"):
        paint_vial_face(sheet, uv_amp[fname], venom=True, fill_ratio=0.80)
    sheet.fill_face(uv_amp["up"], C_CORK_HI)
    sheet.fill_face(uv_amp["down"], RAMP_BRASS[3])
    rarm.append(c_amp1)
    rarm.append(make_geo_cube_128([-9.3, 13.3, 0.25], [1.0, 2.7, 1.0], uv_amp))
    c_lstrap, uv_lstrap = add_box(sheet, [3.35, 15.6, -2.65], [5.3, 1.0, 5.3], symmetric=True, share_back=True)
    for fname, rect in uv_lstrap.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=False)
    larm.append(c_lstrap)

    # ---- LEGS & LONGER ARMORED COAT-TAILS ----
    c_rl, uv_leg = add_box(sheet, [-4, 2, -2], [4, 10, 4], inflate=0.25, symmetric=True)
    paint_leg_faces(sheet, uv_leg, is_t2=True)
    rleg.append(c_rl)
    lleg.append(make_geo_cube_128([0, 2, -2], [4, 10, 4], uv_leg, inflate=0.25))

    # Longer protective front knee-apron flaps with brass corner guards
    c_af_r, uv_af = add_box(sheet, [-4.2, 4.4, -2.8], [4.1, 8.2, 0.8], symmetric=True, share_back=True)
    for fname, rect in uv_af.items():
        sheet.shade_leather_panel(rect, RAMP_LEATHER, stitched=True)
        if fname == "north":
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 2, start=0, end=rect[2], thickness=2)
            sheet.fill_rect(rect, 2, 10, 6, 13, RAMP_IRON[2])
            sheet.hline(rect, 10, RAMP_IRON[0], 2, 6)
            sheet.hline(rect, 12, RAMP_IRON[4], 2, 6)
            sheet.set_px(rect, 2, 11, RAMP_BRASS[0])
            sheet.set_px(rect, 5, 11, RAMP_BRASS[1])
    rleg.append(c_af_r)
    lleg.append(make_geo_cube_128([0.1, 4.4, -2.8], [4.1, 8.2, 0.8], uv_af))

    # Longer back split plum & moss coat tails with brass weighted hems
    c_ct_r, uv_ct = add_box(sheet, [-4.1, 3.6, 2.25], [4.0, 9.0, 0.8], symmetric=True, share_back=True)
    for fname, rect in uv_ct.items():
        sheet.shade_cloth_panel(rect, RAMP_MOSS, folds=True)
        if fname in ("north", "south"):
            sheet.paint_beveled_trim(rect, RAMP_PLUM, horizontal=True, pos=rect[3] - 3, thickness=2)
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    rleg.append(c_ct_r)
    lleg.append(make_geo_cube_128([0.1, 3.6, 2.25], [4.0, 9.0, 0.8], uv_ct))

    # ---- BOOTS: Taller brass-rimmed heavy boots + emerald seam glint ----
    c_rb, uv_boot = add_box(sheet, [-4, 0, -2], [4, 5, 4], inflate=0.45, symmetric=True)
    paint_boot_faces(sheet, uv_boot, is_t2=True)
    rboot.append(c_rb)
    lboot.append(make_geo_cube_128([0, 0, -2], [4, 5, 4], uv_boot, inflate=0.45))

    c_rc, uv_bc = add_box(sheet, [-4.5, 4.4, -2.5], [5.0, 1.5, 5.0], symmetric=True, share_back=True)
    for fname, rect in uv_bc.items():
        sheet.shade_metal_plate(rect, RAMP_IRON, rivets=False)
        if fname in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=0, thickness=1)
            sheet.paint_beveled_trim(rect, RAMP_BRASS, horizontal=True, pos=rect[3] - 1, thickness=1)
    rboot.append(c_rc)
    lboot.append(make_geo_cube_128([-0.5, 4.4, -2.5], [5.0, 1.5, 5.0], uv_bc))

    c_rt, uv_toe = add_box(sheet, [-4.25, 0.0, -3.05], [4.5, 2.0, 1.1], symmetric=True, share_back=True)
    for fname, rect in uv_toe.items():
        sheet.shade_metal_plate(rect, RAMP_BRASS, rivets=(fname == "north"))
        if fname == "north":
            sheet.set_px(rect, 4, 1, C_VENOM_HI, emissive=True)
    rboot.append(c_rt)
    lboot.append(make_geo_cube_128([-0.25, 0.0, -3.05], [4.5, 2.0, 1.1], uv_toe))

    bones = make_standard_armor_bones(head, body, leg_torso, rarm, larm, rleg, lleg, rboot, lboot)
    return bones, sheet


# ==============================================================================
# 8 DISTINCT SCULPTED 16x16 ITEM ICONS (dark-outlined via make_slot_icons_helper)
# ==============================================================================
def _draw_alch_helmet(img, is_t2: bool):
    # Hood dome / taller brimmed surgeon hat on T2
    if is_t2:
        # Wide rimmed surgeon hat crown (rows 1..4)
        for y in range(1, 5):
            for x in range(4, 12):
                pset(img, x, y, ramp_shade(RAMP_HIDE, (x - 4) / 7.0, (y - 1) / 3.0))
        # Plum + brass hat band
        for x in range(4, 12):
            pset(img, x, 4, RAMP_BRASS[1 if 6 <= x <= 9 else 2])
            pset(img, x, 3, RAMP_PLUM[2])
        pset(img, 7, 4, C_VENOM_CORE)
        # Wide hat brim (row 5)
        for x in range(1, 15):
            pset(img, x, 5, RAMP_HIDE[1 if x < 5 else (2 if x < 11 else 3)])
        pset(img, 2, 5, RAMP_BRASS[2])
        pset(img, 13, 5, RAMP_BRASS[3])
    else:
        # Rounded leather apothecary hood (rows 2..6)
        for y in range(2, 7):
            x0 = 4 if y == 2 else (3 if y == 3 else 2)
            x1 = 11 if y == 2 else 12
            for x in range(x0, x1):
                pset(img, x, y, ramp_shade(RAMP_HIDE, (x - 2) / 10.0, (y - 2) / 5.0))
        for x in range(3, 12):
            pset(img, x, 5, RAMP_PLUM[2])
            pset(img, x, 6, RAMP_BRASS[2 if 5 <= x <= 9 else 3])

    # Mask head body (rows 6..12, x=3..10)
    for y in range(6 if is_t2 else 7, 13):
        for x in range(3, 10):
            pset(img, x, y, ramp_shade(RAMP_MOSS if x < 6 else RAMP_HIDE, (x - 3) / 7.0, (y - 6) / 6.0))
    # Lower plum scarf
    for x in range(3, 9):
        pset(img, x, 13, RAMP_PLUM[2 if x < 6 else 3])
        pset(img, x, 12, RAMP_BRASS[2 if x == 5 else 3])

    # Round glowing emerald brass goggle lens
    for (gx, gy, col) in (
        (6, 7, RAMP_BRASS[0]), (7, 7, RAMP_BRASS[1]), (8, 7, RAMP_BRASS[2]),
        (6, 8, RAMP_BRASS[1]), (7, 8, C_VENOM_CORE), (8, 8, C_VENOM_HI),
        (6, 9, RAMP_BRASS[2]), (7, 9, C_VENOM_MID),  (8, 9, RAMP_BRASS[3]),
    ):
        pset(img, gx, gy, col)

    # Sculpted curved plague beak pointing down-right
    beak_pts = [
        (9, 8, RAMP_HIDE[1]), (10, 8, RAMP_HIDE[2]),
        (9, 9, RAMP_HIDE[2]), (10, 9, RAMP_HIDE[1]), (11, 9, RAMP_HIDE[2]),
        (10, 10, RAMP_HIDE[3]), (11, 10, RAMP_HIDE[2]), (12, 10, RAMP_BRASS[2] if is_t2 else RAMP_HIDE[3]),
        (12, 11, RAMP_BRASS[1] if is_t2 else RAMP_HIDE[4]), (13, 11, RAMP_BRASS[0] if is_t2 else RAMP_HIDE[4]),
    ]
    for bx, by, col in beak_pts:
        pset(img, bx, by, col)
    if is_t2:
        pset(img, 14, 12, RAMP_BRASS[2])
        pset(img, 11, 9, RAMP_BRASS[0])
        # Side respirator canister with emerald dot
        for rx, ry, col in (
            (5, 10, RAMP_IRON[1]), (6, 10, RAMP_BRASS[1]),
            (5, 11, RAMP_IRON[3]), (6, 11, C_VENOM_HI),
        ):
            pset(img, rx, ry, col)


def _draw_alch_chestplate(img, is_t2: bool):
    # Back tank valve pipes peeking over shoulders
    if is_t2:
        for px, col_top in ((4, C_VENOM_CORE), (11, C_VENOM_CORE)):
            pset(img, px, 1, col_top)
            pset(img, px, 2, RAMP_BRASS[0])
            pset(img, px, 3, RAMP_BRASS[2])
            pset(img, px + (1 if px == 4 else -1), 2, C_VENOM_HI)
    else:
        pset(img, 11, 2, RAMP_BRASS[1])
        pset(img, 11, 3, C_VENOM_HI)

    # Shoulders & asymmetric surgeon's pauldron (left of icon = right arm)
    for y in range(3, 7):
        for x in range(2, 14):
            if y == 3 and x in (2, 6, 7, 8, 9, 13):
                continue
            if x <= 4:
                col = ramp_shade(RAMP_IRON if (is_t2 and y == 6) else RAMP_LEATHER, x / 5.0, (y - 3) / 3.0)
            elif x >= 11:
                col = ramp_shade(RAMP_PLUM if y == 4 else RAMP_LEATHER, (x - 10) / 4.0, (y - 3) / 3.0)
            else:
                col = RAMP_PLUM[1 if y == 4 else 2]
            pset(img, x, y, col)
    # Shoulder brass trim
    for x in (2, 3, 4):
        pset(img, x, 6, RAMP_BRASS[0 if x == 2 else 2])
    if is_t2:
        pset(img, 3, 5, C_VENOM_HI)

    # Torso coat & oiled leather apothecary apron
    for y in range(6, 14):
        for x in range(4, 12):
            if x in (4, 11):
                col = RAMP_PLUM[2 if y < 10 else 3]
            else:
                col = ramp_shade(RAMP_LEATHER, (x - 4) / 7.0, (y - 6) / 7.0)
            pset(img, x, y, col)
    # Diagonal bandolier holding glowing miniature potion vials
    for i in range(6):
        bx = 5 + i
        by = 6 + i
        pset(img, bx, by, RAMP_HIDE[4])
    pset(img, 5, 7, C_VENOM_CORE)
    pset(img, 7, 8, C_AMBER_HI)
    pset(img, 9, 10, C_VENOM_HI)
    if is_t2:
        pset(img, 10, 11, C_VENOM_CORE)
        # Central emerald condenser clasp
        pset(img, 7, 6, RAMP_IRON[2])
        pset(img, 8, 6, C_VENOM_HI)
    # Utility belt + brass buckle
    for x in range(4, 12):
        pset(img, x, 12, RAMP_HIDE[3])
    pset(img, 7, 12, RAMP_BRASS[0])
    pset(img, 8, 12, RAMP_BRASS[2])
    # Hem trim
    for x in range(4, 12):
        pset(img, x, 13, RAMP_BRASS[2 if 6 <= x <= 9 else 3])


def _draw_alch_leggings(img, is_t2: bool):
    # Wide apothecary belt
    for x in range(3, 13):
        pset(img, x, 2, RAMP_BRASS[1 if is_t2 else 2] if x in (6, 7, 8, 9) else RAMP_LEATHER[3])
        pset(img, x, 3, RAMP_HIDE[3])
    pset(img, 7, 2, RAMP_BRASS[0])
    pset(img, 8, 2, C_VENOM_HI if is_t2 else RAMP_BRASS[2])

    # Split coat-tails / trousers + protective leather thigh apron flaps
    for y in range(4, 14):
        for x in range(3, 13):
            if y >= 6 and x in (7, 8):
                continue
            if y < 10 and x in (4, 5, 10, 11):
                col = ramp_shade(RAMP_LEATHER, (x - 3) / 9.0, (y - 4) / 9.0)
            else:
                col = ramp_shade(RAMP_MOSS, (x - 3) / 9.0, (y - 4) / 9.0)
            pset(img, x, y, col)
    # Plum inner seam + brass knee plates on T2
    for y in range(6, 13):
        pset(img, 6, y, RAMP_PLUM[2])
        pset(img, 9, y, RAMP_PLUM[3])
    for x in (3, 4, 5, 10, 11, 12):
        pset(img, x, 13, RAMP_BRASS[2 if x in (4, 11) else 3])
    if is_t2:
        for kx in (4, 5, 10, 11):
            pset(img, kx, 9, RAMP_IRON[1])
            pset(img, kx, 10, RAMP_BRASS[1])
    # Dangling emerald hip potion flask on left hip
    pset(img, 3, 5, C_CORK_HI)
    pset(img, 3, 6, C_VENOM_CORE)
    pset(img, 3, 7, C_VENOM_MID)


def _draw_alch_boots(img, is_t2: bool):
    y_top = 4 if is_t2 else 5
    for side in (0, 1):
        ox = 2 if side == 0 else 8
        for y in range(y_top, 14):
            w = 5 if y >= 11 else 4
            for dx in range(w):
                x = ox + dx
                if y == y_top:
                    col = RAMP_IRON[1] if is_t2 else RAMP_BRASS[1]
                elif y == y_top + 1:
                    col = RAMP_BRASS[1 if dx < 2 else 3]
                elif y == 13:
                    col = RAMP_HIDE[4]
                elif y >= 11 and dx >= 2:
                    # Tarnished brass toe cap
                    col = RAMP_BRASS[0 if (y == 11 and dx == 2) else (1 if y == 11 else 2)]
                else:
                    col = ramp_shade(RAMP_LEATHER, dx / 4.0, (y - y_top) / 8.0)
                pset(img, x, y, col)
        # Side buckle
        pset(img, ox + 1, 8, RAMP_BRASS[0])
        pset(img, ox + 2, 8, RAMP_BRASS[3])
        if is_t2:
            # Glowing emerald seam glint
            pset(img, ox + 3, 7, C_VENOM_CORE)
            pset(img, ox + 3, 8, C_VENOM_HI)
            pset(img, ox + 3, 9, C_VENOM_MID)
            pset(img, ox + 4, 11, C_VENOM_HI)


def main():
    results = []

    vw_bones, vw_sheet = build_venomweaver_model()
    vw_icons = make_slot_icons_helper(
        lambda im: _draw_alch_helmet(im, is_t2=False),
        lambda im: _draw_alch_chestplate(im, is_t2=False),
        lambda im: _draw_alch_leggings(im, is_t2=False),
        lambda im: _draw_alch_boots(im, is_t2=False),
        "venomweaver",
    )
    results.append(save_armor_set("venomweaver", vw_bones, vw_sheet, vw_icons, has_emissive=True))

    pp_bones, pp_sheet = build_plague_paragon_model()
    pp_icons = make_slot_icons_helper(
        lambda im: _draw_alch_helmet(im, is_t2=True),
        lambda im: _draw_alch_chestplate(im, is_t2=True),
        lambda im: _draw_alch_leggings(im, is_t2=True),
        lambda im: _draw_alch_boots(im, is_t2=True),
        "plague_paragon",
    )
    results.append(save_armor_set("plague_paragon", pp_bones, pp_sheet, pp_icons, has_emissive=True))

    for r in results:
        print(
            f"[OK] {r['name']}: cubes={r['cubes']}, "
            f"density=[{r['min_density']}, {r['max_density']}] px/unit, "
            f"used_rows={r['used_rows']}/128, usage={r['usage_pct']}%"
        )


if __name__ == "__main__":
    main()
