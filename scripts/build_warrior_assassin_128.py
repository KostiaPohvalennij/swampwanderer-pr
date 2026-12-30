#!/usr/bin/env python3
"""
Builds 2 native 128x128 (uniform 2 px/unit) Late-game Assassin armor sets
based directly on the iconic Iron's Spellbooks Shadowwalker silhouette & approved concept:
  - blight_shroud_t1 ("Покрови Скверни I"):
      2-layer gothic arched hood + rear peak, vertical crimson eye streaks,
      sweeping triangular shawl with crimson cross sigil over warm dark espresso tunic,
      3-plate smooth spikeless curved right pauldron, left forearm blade-guard,
      flared ragged thigh coat-tails & tall dark-steel shin boots.
  - blight_shroud_t2 ("Покрови Скверни II [Awakened]"):
      DARKER forest-obsidian & espresso fabric palette, crisp silver-slate edge trim
      along gothic hood arch, shawl V-hem & thigh coat-tails, 4th rounded top pauldron
      cap plate (NO spikes!) with glowing crimson inner seams, crimson rune on left bracer,
      brighter & longer vertical crimson eye streaks (_e.png).

Epic Fight safe: 15 exact ISS/GeckoLib bones, ZERO rotated cubes in armorBody,
all head cubes >= Y=23.0, native 128x128 [1.65, 2.35] px/unit UVs.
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
# PALETTES (6-stop rich ramps: T1 vs DARKER T2 + High-Contrast Forged Steel)
# ---------------------------------------------------------------------------
RAMP_CLOTH_T1 = (
    (60, 84, 66, 255),
    (44, 64, 50, 255),
    (32, 49, 38, 255),
    (22, 35, 27, 255),
    (15, 24, 19, 255),
    (9, 15, 12, 255),
)
RAMP_CLOTH_T2 = (
    (34, 36, 42, 255),
    (25, 27, 32, 255),
    (18, 19, 24, 255),
    (12, 13, 17, 255),
    (8, 9, 12, 255),
    (5, 5, 7, 255),
)
# Lore accent ramps: T1 swamp vines, T2 weathered Lich ash-bone & tarnished gold
RAMP_VINE = (
    (102, 146, 66, 255),
    (74, 114, 48, 255),
    (50, 82, 34, 255),
    (30, 52, 22, 255),
)
RAMP_ASH_BONE = (
    (234, 226, 208, 255),  # warm aged ivory crest highlight
    (194, 184, 166, 255),  # lit bone surface
    (144, 136, 122, 255),  # mid weathered bone
    (88, 82, 74, 255),     # deep bone shadow
    (36, 33, 31, 255),     # crevice / AO outline
)
RAMP_LICH_GOLD = (
    (204, 170, 86, 255),
    (158, 124, 52, 255),
    (104, 78, 30, 255),
    (58, 42, 16, 255),
)
C_CRIMSON_LINING = (124, 20, 28, 255)
C_CRIMSON_LINING_DARK = (78, 12, 18, 255)
RAMP_LEATHER_T1 = (
    (102, 72, 54, 255),
    (80, 55, 41, 255),
    (60, 41, 31, 255),
    (43, 29, 22, 255),
    (29, 19, 15, 255),
    (17, 11, 9, 255),
)
RAMP_LEATHER_T2 = (
    (78, 55, 42, 255),
    (58, 40, 31, 255),
    (42, 29, 22, 255),
    (29, 20, 15, 255),
    (19, 13, 10, 255),
    (11, 7, 6, 255),
)
RAMP_TROUSERS_T1 = (
    (70, 77, 85, 255),
    (54, 60, 67, 255),
    (41, 46, 52, 255),
    (30, 34, 39, 255),
    (20, 23, 27, 255),
    (12, 14, 17, 255),
)
RAMP_TROUSERS_T2 = (
    (54, 60, 68, 255),
    (41, 46, 53, 255),
    (30, 34, 40, 255),
    (21, 24, 29, 255),
    (14, 16, 20, 255),
    (9, 10, 13, 255),
)
# Forged blackened gunmetal NMM (restrained dark-fantasy steel, zero blinding white glare)
RAMP_STEEL = (
    (170, 184, 198, 255),  # 0: rare specular corner glint
    (124, 138, 152, 255),  # 1: bright bevel / silver-slate edge
    (82, 95, 108, 255),    # 2: lit brushed gunmetal
    (52, 61, 71, 255),     # 3: mid hammered steel
    (31, 37, 45, 255),     # 4: shaded iron
    (15, 19, 24, 255),     # 5: deep seam / occlusion
)
C_STITCH_T1 = (58, 68, 62, 255)
C_STITCH_T2 = (86, 98, 108, 255)
C_BLIGHT_CORE = (255, 160, 142, 255)
C_BLIGHT_HI = (238, 42, 48, 255)
C_BLIGHT_MID = (172, 20, 30, 255)
C_BLIGHT_DARK = (98, 12, 20, 255)
C_RIM_BLIGHT_1 = (84, 16, 22, 255)
C_RIM_BLIGHT_2 = (46, 10, 14, 255)
C_SKIN_GLOVE = (170, 128, 104, 255)
C_SKIN_SHADOW = (128, 92, 74, 255)


def paint_swamp_vines(sheet: TextureSheet128, rect, points, leaves=()):
    """Paints organic creeping mossy swamp vines + tiny leaves onto T1 armor."""
    for idx, (vx, vy) in enumerate(points):
        cur = sheet.get_px(rect, vx, vy)
        if cur[3] < 200:
            continue
        col = RAMP_VINE[1 if idx % 3 == 0 else (2 if idx % 3 == 1 else 3)]
        sheet.set_px(rect, vx, vy, col)
    for lx, ly in leaves:
        cur = sheet.get_px(rect, lx, ly)
        if cur[3] >= 200:
            sheet.set_px(rect, lx, ly, RAMP_VINE[0])


def paint_ash_bone_rib(sheet: TextureSheet128, uvs, horizontal: bool = True):
    """Sculpted weathered ash-bone 3D rib bar with rounded shading, leather straps & gold studs."""
    b = RAMP_ASH_BONE
    strap = (42, 28, 20, 255)
    for fname, rect in uvs.items():
        _, _, w, h = rect
        for ry in range(h):
            for rx in range(w):
                if horizontal and fname in ("up", "north", "south"):
                    col = b[0] if (ry == 0 and 1 <= rx < w - 1) else (b[1] if rx % 2 == 0 else b[2])
                    if rx == 0 or rx == w - 1:
                        col = b[3]
                    if fname == "north" and rx == w // 2:
                        col = RAMP_LICH_GOLD[1] if ry == 0 else strap
                elif not horizontal and fname in ("east", "west"):
                    col = b[0] if ry == 0 else (b[1] if ry < h - 3 else (b[2] if ry < h - 1 else b[3]))
                    if ry in (2, h - 3):
                        col = RAMP_LICH_GOLD[1] if rx == 1 else strap
                    elif ry == 3 or ry == h - 2:
                        col = b[4]
                else:
                    col = b[1] if (rx == 0 and ry == 0) else (b[4] if ry == h - 1 else b[2])
                sheet.set_px(rect, rx, ry, col)


def _hash2(x: int, y: int, seed: int = 0) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def _clamp_ramp(ramp, val: float):
    idx = int(round(val))
    return ramp[max(0, min(len(ramp) - 1, idx))]


def shade_draped_cloth(
    sheet: TextureSheet128,
    rect,
    ramp,
    mode: str = "vertical",
    ao_top: bool = True,
    ao_bottom: bool = True,
    seed: int = 7,
):
    """Organic sculpted cloth folds with diagonal tension, AO creases, and fine woven grain."""
    import math

    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            # Base top-down lighting gradient (brighter upper planes, deeper lower AO)
            tone = 1.6 + v * 2.1
            if mode == "crown":
                # Hood top: ridge sweeps backward from front peak to back corners
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 3.1 - v * 1.9) * math.pi) * 0.72
                tone = 1.4 + v * 1.5 + dx * 0.65 - fold
                if dx < 0.14:
                    tone -= 0.75
            elif mode == "hood_front":
                # Tension radiating outward/upward from pointed gothic arch peak
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.4 + v * 1.7) * math.pi) * 0.75
                tone = 1.3 + v * 1.6 + dx * 0.55 - fold
            elif mode == "hood_side":
                # Diagonal cowl drapery sweeping from upper-front arch down toward nape
                diag = u * 1.65 - v * 1.25
                fold = math.sin(diag * math.pi * 1.55) * 0.85
                fold2 = math.sin((u * 2.6 + v * 0.9) * math.pi) * 0.30
                tone = 1.4 + v * 1.55 + u * 0.55 - fold + fold2
            elif mode == "hood_back":
                # V-shaped folds fanning downward from rear peak seam
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.5 - v * 1.55) * math.pi) * 0.85
                tone = 1.6 + v * 1.75 + dx * 0.45 - fold
                if v > 0.72:
                    tone += (v - 0.72) * 2.2
            elif mode == "shawl_v":
                # Sweeping diagonal drapery following the triangular V-cutout
                dx = abs(rx - cx) / max(1.0, cx)
                diag = dx * 1.5 + (1.0 - v) * 0.9
                fold = math.sin(diag * math.pi * 1.65) * 0.85
                sub = math.sin((dx * 3.0 - v * 1.1) * math.pi) * 0.28
                tone = 1.45 + v * 1.55 + dx * 0.4 - fold + sub
            elif mode == "tasset":
                # Flared thigh coat-tail folds fanning diagonally downward from hip
                diag = u * 2.1 - v * 0.95
                fold = math.sin(diag * math.pi * 1.35) * 0.85
                tone = 1.55 + v * 1.75 - fold
            else:
                # Subtle organic vertical folds (never rigid rx % 5 stripes)
                wave = math.sin((u * 2.2 + math.sin(v * math.pi) * 0.28) * math.pi) * 0.65
                tone -= wave

            # Fine woven cloth micro-grain (low amplitude, avoids noise/checkerboard)
            h_val = _hash2(rx, ry, seed)
            if h_val < 22:
                tone += 0.45
            elif h_val > 234:
                tone -= 0.40
            # Subtle horizontal weft texture every 2 rows
            if ry % 2 == 1 and w >= 8 and h_val < 96:
                tone += 0.22

            if ao_top and h >= 6 and ry == 0:
                tone = max(tone, 4.35)
            elif ao_top and h >= 10 and ry == 1:
                tone += 0.45
            if ao_bottom and h >= 6 and ry == h - 1:
                tone = max(tone, 4.55)
            elif ao_bottom and h >= 10 and ry == h - 2:
                tone += 0.50

            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def shade_forged_steel(
    sheet: TextureSheet128,
    rect,
    ramp=RAMP_STEEL,
    rivets: bool = True,
    ridge: bool = False,
    scratches: bool = True,
    seed: int = 31,
):
    """High-contrast blackened gunmetal NMM with hammered patina, battle scratches, bevels & rivets."""
    import math

    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            # Anisotropic NMM diagonal specular band (not a flat uniform slab!)
            band = math.sin(((u * 0.85 + v * 1.15) - 0.12) * math.pi * 1.65)
            tone = 3.15 - band * 1.35 + (v - 0.4) * 0.9

            if ridge and w >= 5:
                # Curved central ridge highlight for greaves / forearm blade-guards
                dist_c = abs(rx - cx) / max(1.0, cx)
                tone = 1.15 + dist_c * 2.95 + v * 0.85 - max(0.0, 0.32 - abs(v - 0.28)) * 1.9
                if abs(rx - cx) < 0.7:
                    tone -= 0.75

            # Subtle hammered micro-patina
            hv = _hash2(rx, ry, seed)
            if hv < 34:
                tone += 0.65
            elif hv > 224:
                tone -= 0.60

            # Crisp bevel framing
            if w >= 3 and h >= 3:
                if ry == h - 1 or rx == w - 1:
                    tone = 4.95
                elif ry == 0:
                    tone = min(tone, 0.55 if u < 0.72 else 2.2)
                elif rx == 0:
                    tone = min(tone, 1.35 if v < 0.68 else 3.2)
                elif ry == 1 and 1 <= rx < w - 1:
                    tone -= 0.45

            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))

    # Diagonal battle scratches (only on larger plates so small faces stay clean)
    if scratches and w >= 10 and h >= 7:
        sx0 = 2 + (seed % max(1, w - 5))
        sy0 = 2 + ((seed // 3) % max(1, h - 4))
        for step in range(min(3, w - sx0 - 1, h - sy0 - 1)):
            sheet.set_px(rect, sx0 + step, sy0 + step, ramp[1])
            if sy0 + step + 1 < h - 1:
                sheet.set_px(rect, sx0 + step, sy0 + step + 1, ramp[5])

    # Tiny forged rivets with shadow underneath
    if rivets and w >= 5 and h >= 5:
        pts = [(1, 1), (w - 2, 1)]
        if h >= 7:
            pts.extend([(1, h - 2), (w - 2, h - 2)])
        for rx, ry in pts:
            sheet.set_px(rect, rx, ry, ramp[1])
            if ry + 1 < h:
                sheet.set_px(rect, rx, ry + 1, ramp[5])


def shade_mottled_leather(sheet: TextureSheet128, rect, ramp, stitched: bool = True, seed: int = 19):
    """Rich worn espresso leather with soft oiled creases, dark stitched borders & subtle grain."""
    import math

    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            sheen = math.sin((u * 0.9 + v * 0.65) * math.pi) * 0.85
            crease = math.sin((v * 3.1 + u * 0.8) * math.pi) * 0.40
            tone = 2.6 + v * 1.4 - sheen + crease
            hv = _hash2(rx, ry, seed)
            if hv < 28:
                tone += 0.55
            elif hv > 228:
                tone -= 0.50
            if w >= 5 and h >= 5:
                if rx == 0 or rx == w - 1 or ry == h - 1:
                    tone = 5.0
                elif ry == 0:
                    tone = max(tone, 4.1)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))
    if stitched and w >= 7 and h >= 8:
        for ry in range(2, h - 2, 3):
            sheet.set_px(rect, 1, ry, ramp[0])
            sheet.set_px(rect, w - 2, ry, ramp[0])


def shade_assassin_trousers(sheet: TextureSheet128, rect, trousers, leather, is_t2: bool, face: str, seed: int = 53):
    """Tailored charcoal-slate assassin trousers (native 9x21, 2 px/u) with strap, knee wrap & cuff."""
    import math

    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            dist_c = abs(rx - cx) / max(1.0, cx)
            fold = math.sin((rx * 0.85 + math.sin(v * math.pi) * 0.5) * 1.15) * 0.45
            tone = 1.65 + dist_c * 1.55 + v * 0.85 - fold
            hv = _hash2(rx, ry, seed)
            if hv < 20:
                tone += 0.35
            elif hv > 236:
                tone -= 0.30
            if ry == 0:
                tone = 5.0
            elif rx == 0 or rx == w - 1:
                tone = max(tone, 3.85)
            sheet.set_px(rect, rx, ry, _clamp_ramp(trousers, tone))

    # Subtle stitched side seam on outer trouser panel
    if face == "east":
        for ry in range(1, h - 2):
            sheet.set_px(rect, w // 2, ry, trousers[5] if ry % 2 == 0 else trousers[0])

    # Dark espresso leather thigh strap (y=4..6) linking legs visually to chest tunic
    sheet.hline(rect, 4, trousers[5])
    sheet.fill_rect(rect, 0, 5, w, 6, leather[2 if face == "north" else 3])
    sheet.hline(rect, 5, leather[1], 1, w - 1)
    sheet.hline(rect, 6, leather[5])
    if face == "east":
        sheet.fill_rect(rect, 2, 4, w - 2, 7, RAMP_STEEL[4])
        sheet.hline(rect, 4, RAMP_STEEL[1 if is_t2 else 2], 2, w - 2)
        sheet.fill_rect(rect, 3, 5, w - 3, 6, RAMP_STEEL[5])
        sheet.set_px(rect, 3, 5, RAMP_STEEL[0])
    elif face == "north":
        sheet.set_px(rect, 2, 5, RAMP_STEEL[2])
        sheet.set_px(rect, w - 3, 5, RAMP_STEEL[2])

    # Supple stitched dark-espresso leather knee wrap vs clean rear crease (agile look)
    ky = 11 if h >= 21 else 10
    if face == "north":
        sheet.hline(rect, ky, trousers[5])
        sheet.fill_rect(rect, 1, ky + 1, w - 1, ky + 5, leather[3])
        sheet.hline(rect, ky + 1, leather[1], 1, w - 1)
        sheet.hline(rect, ky + 2, leather[2], 2, w - 2)
        sheet.hline(rect, ky + 3, leather[4], 1, w - 1)
        sheet.hline(rect, ky + 4, leather[5], 1, w - 1)
        sheet.hline(rect, ky + 5, trousers[5])
        if is_t2:
            sheet.set_px(rect, 2, ky + 2, RAMP_STEEL[2])
            sheet.set_px(rect, w - 3, ky + 2, RAMP_STEEL[2])
    elif face == "south":
        sheet.hline(rect, ky + 1, leather[4])
        sheet.hline(rect, ky + 2, leather[2], 1, w - 1)
        sheet.hline(rect, ky + 3, trousers[5])
        sheet.hline(rect, ky + 4, trousers[4], 1, w - 1)
    else:
        sheet.hline(rect, ky + 1, leather[5])
        sheet.hline(rect, ky + 2, leather[2], 1, w - 1)
        sheet.hline(rect, ky + 3, leather[4])
        sheet.set_px(rect, w // 2 - 1, ky + 2, RAMP_STEEL[1])
        sheet.set_px(rect, w // 2, ky + 2, RAMP_STEEL[4])

    # Tucked leather cuff above the shin boots
    sheet.hline(rect, h - 3, trousers[5])
    sheet.fill_rect(rect, 0, h - 2, w, h, leather[4])
    sheet.hline(rect, h - 2, leather[2], 1, w - 1)
    sheet.hline(rect, h - 1, leather[5])


def paint_inner_shadow_face(sheet: TextureSheet128, rect, is_t2: bool):
    """Pitch-black void shadow (18x18, 2 px/u) + rounded glowing crimson eyes & dimmer twin tears."""
    _, _, w, h = rect
    sheet.fill_face(rect, (9, 8, 10, 255))
    for ry in range(h):
        for rx in range(w):
            if rx in (0, w - 1) or ry in (0, 1, h - 1):
                sheet.set_px(rect, rx, ry, (16, 15, 18, 255))
    em = []
    outer_end = 15 if is_t2 else 13
    inner_end = 13 if is_t2 else 12
    c_streak_fade = (62, 10, 16, 255)
    # Rounded glowing eye/pupil orbs centered at (6, 7) and (11, 7) inside 18x18 void
    eye_hi = C_BLIGHT_HI
    eye_corner = C_BLIGHT_MID if is_t2 else C_BLIGHT_DARK
    for cx in (5, 12):
        for ex, ey, col in (
            (cx, 7, C_BLIGHT_CORE),
            (cx, 6, eye_hi),
            (cx - 1, 7, eye_hi),
            (cx + 1, 7, eye_hi),
            (cx, 8, eye_hi),
        ):
            sheet.set_px(rect, ex, ey, col, emissive=True)
            em.append((ex, ey))
    sheet.apply_rimlight(rect, em, C_RIM_BLIGHT_1, C_RIM_BLIGHT_2)
    for cx in (5, 12):
        for ex, ey in ((cx - 1, 6), (cx + 1, 6), (cx - 1, 8), (cx + 1, 8)):
            sheet.set_px(rect, ex, ey, eye_corner, emissive=False)
    for outer_x, inner_x in ((4, 6), (13, 11)):
        for sy in range(9, outer_end):
            col = C_BLIGHT_MID if sy == 9 else (C_BLIGHT_DARK if sy < outer_end - 2 else c_streak_fade)
            sheet.set_px(rect, outer_x, sy, col, emissive=False)
        for sy in range(9, inner_end):
            col = C_BLIGHT_MID if sy == 9 else (C_BLIGHT_DARK if sy < inner_end - 1 else c_streak_fade)
            sheet.set_px(rect, inner_x, sy, col, emissive=False)


def paint_gothic_outer_hood_front(sheet: TextureSheet128, rect, cloth, is_t2: bool):
    """Sculpted gothic pointed-arch hood face (20x20, 2 px/u) with double bevel & stitched trim."""
    _, _, w, h = rect
    shade_draped_cloth(sheet, rect, cloth, mode="hood_front", ao_top=True, ao_bottom=False, seed=11)
    stitch_col = C_STITCH_T2 if is_t2 else C_STITCH_T1
    for ry in range(h):
        if ry < 2:
            continue
        elif ry == 2:
            cut_x0, cut_x1 = 9, 11
        elif ry == 3:
            cut_x0, cut_x1 = 7, 13
        elif ry == 4:
            cut_x0, cut_x1 = 5, 15
        elif ry == 5:
            cut_x0, cut_x1 = 4, 16
        elif ry == 6:
            cut_x0, cut_x1 = 3, 17
        else:
            cut_x0, cut_x1 = 2, 18
        for rx in range(cut_x0, cut_x1):
            sheet.set_px(rect, rx, ry, C_TRANSPARENT)

        for ex in (cut_x0 - 1, cut_x1):
            if 0 <= ex < w:
                if is_t2:
                    col = RAMP_STEEL[1] if ry <= 6 else (RAMP_STEEL[2] if ry <= 12 else RAMP_STEEL[3])
                else:
                    col = cloth[0] if (ry % 2 == 0 and ry <= 7) else cloth[4]
                sheet.set_px(rect, ex, ry, col)
        for sx in (cut_x0 - 2, cut_x1 + 1):
            if 0 <= sx < w:
                sheet.set_px(rect, sx, ry, stitch_col if (is_t2 and ry % 3 == 0) else cloth[5])

    sheet.set_px(rect, 9, 0, cloth[0])
    sheet.set_px(rect, 10, 0, cloth[1])
    sheet.set_px(rect, 9, 1, RAMP_STEEL[1] if is_t2 else cloth[1])
    sheet.set_px(rect, 10, 1, RAMP_STEEL[2] if is_t2 else cloth[4])
    if is_t2:
        sheet.set_px(rect, 8, 1, RAMP_STEEL[3])
        sheet.set_px(rect, 11, 1, RAMP_STEEL[3])
    for ry in range(8, h - 1):
        sheet.set_px(rect, 0, ry, cloth[5] if ry % 2 == 0 else cloth[4])
        sheet.set_px(rect, w - 1, ry, cloth[5] if ry % 2 == 0 else cloth[4])


def paint_crimson_cross_sigil(sheet: TextureSheet128, rect, cx: int, cy: int, is_t2: bool):
    """Sharp dagger-cross crimson blight sigil with subtle recessed dark bevel on the shawl."""
    em = []
    # Subtle recessed dark frame beneath sigil so crimson glow pops cleanly
    for dy in range(-4, 6):
        for ox in (-1, 0, 1, 2):
            px, py = cx + ox, cy + dy
            if 0 <= px < rect[2] and 0 <= py < rect[3]:
                cur = sheet.get_px(rect, px, py)
                if cur[3] > 200 and cur not in (RAMP_STEEL[0], RAMP_STEEL[1]):
                    sheet.set_px(rect, px, py, (cur[0] // 2, cur[1] // 2, cur[2] // 2, 255))
    # Vertical tapering dagger blade
    for dy in (-3, -2, -1, 0, 1, 2, 3, 4):
        if dy == 0:
            col = C_BLIGHT_CORE
        elif abs(dy) <= 1:
            col = C_BLIGHT_HI
        elif dy == 2:
            col = C_BLIGHT_HI if is_t2 else C_BLIGHT_MID
        elif dy == -2 or dy == 3:
            col = C_BLIGHT_MID
        else:
            col = C_BLIGHT_MID if is_t2 else C_BLIGHT_DARK
        is_em = (col != C_BLIGHT_DARK)
        # Taper top & bottom tips slightly for crisp gothic dagger feel
        xs = (0, 1) if -2 <= dy <= 3 else (0, 1)
        for ox in xs:
            sheet.set_px(rect, cx + ox, cy + dy, col, emissive=is_em)
            if is_em:
                em.append((cx + ox, cy + dy))
    # Horizontal crossbar
    for dx in (-2, -1, 2, 3):
        col = C_BLIGHT_CORE if (is_t2 and dx in (-1, 2)) else (C_BLIGHT_HI if abs(dx) == 1 or dx == 2 else C_BLIGHT_MID)
        sheet.set_px(rect, cx + dx, cy, col, emissive=True)
        em.append((cx + dx, cy))
    if is_t2:
        # Subtle metallic pin accents at cross corners
        for dx, dy in ((-1, -1), (2, -1), (-1, 1), (2, 1)):
            sheet.set_px(rect, cx + dx, cy + dy, C_BLIGHT_MID, emissive=True)
            em.append((cx + dx, cy + dy))
    sheet.apply_rimlight(rect, em, C_RIM_BLIGHT_1, C_RIM_BLIGHT_2, skip_cols=(RAMP_STEEL[0], RAMP_STEEL[1], RAMP_STEEL[2]))


def paint_back_diamond_sigil(sheet: TextureSheet128, rect, cx: int, cy: int, is_t2: bool):
    """Crisp gothic diamond/dagger emblem on the back shawl (replaces the flat red smudge)."""
    if not is_t2:
        # T1: restrained dark-silver stitched diamond seam matching the low-key hunter vibe
        for dx, dy in ((0, -2), (1, -2), (-1, -1), (2, -1), (-2, 0), (3, 0), (-1, 1), (2, 1), (0, 2), (1, 2), (0, 3), (1, 3)):
            sheet.set_px(rect, cx + dx, cy + dy, C_STITCH_T1)
        return
    em = []
    # Subtle dark stitched diamond frame
    for dx, dy in ((0, -3), (1, -3), (-1, -2), (2, -2), (-2, -1), (3, -1), (-2, 1), (3, 1), (-1, 2), (2, 2), (0, 3), (1, 3)):
        sheet.set_px(rect, cx + dx, cy + dy, RAMP_STEEL[3])
    # Glowing crimson core diamond + downward blade
    for dx, dy, col in (
        (0, -2, C_BLIGHT_MID), (1, -2, C_BLIGHT_MID),
        (-1, -1, C_BLIGHT_MID), (0, -1, C_BLIGHT_HI), (1, -1, C_BLIGHT_HI), (2, -1, C_BLIGHT_MID),
        (-1, 0, C_BLIGHT_HI), (0, 0, C_BLIGHT_CORE), (1, 0, C_BLIGHT_CORE), (2, 0, C_BLIGHT_HI),
        (0, 1, C_BLIGHT_HI), (1, 1, C_BLIGHT_HI),
        (0, 2, C_BLIGHT_MID), (1, 2, C_BLIGHT_MID),
        (0, 3, C_BLIGHT_DARK), (1, 3, C_BLIGHT_DARK),
    ):
        is_em = (col != C_BLIGHT_DARK)
        sheet.set_px(rect, cx + dx, cy + dy, col, emissive=is_em)
        if is_em:
            em.append((cx + dx, cy + dy))
    sheet.apply_rimlight(rect, em, C_RIM_BLIGHT_1, C_RIM_BLIGHT_2, skip_cols=(RAMP_STEEL[0], RAMP_STEEL[1], RAMP_STEEL[2], RAMP_STEEL[3]))


def build_blight_shroud(is_t2: bool):
    sheet = TextureSheet128()
    cloth = RAMP_CLOTH_T2 if is_t2 else RAMP_CLOTH_T1
    leather = RAMP_LEATHER_T2 if is_t2 else RAMP_LEATHER_T1
    trousers = RAMP_TROUSERS_T2 if is_t2 else RAMP_TROUSERS_T1

    # Shared transparent 20x20 region sliced per down/inner face so effective density stays ~2.0 px/u
    tx, ty, _, _ = sheet.alloc_rect(20, 20)
    sheet.fill_face((tx, ty, 20, 20), C_TRANSPARENT)
    clear_20x20 = (tx, ty, 20, 20)
    clear_18x18 = (tx, ty, 18, 18)
    clear_19x11 = (tx, ty, 19, 11)
    clear_17x9 = (tx, ty, 17, 9)

    # --- 1. HEAD: 2-Layer Pointed Gothic Arched Hood (inflate=0.0, uniform ~2.0 px/u!) ---
    in_face = sheet.alloc_rect(18, 18)
    paint_inner_shadow_face(sheet, in_face, is_t2)
    in_void = sheet.alloc_rect(18, 18)
    sheet.fill_face(in_void, (10, 9, 11, 255))
    inner_head_uvs = {
        "up": in_void, "down": clear_18x18,
        "north": in_face, "south": in_void, "east": in_void, "west": in_void,
    }

    hood_uvs = sheet.alloc_symmetric_box(20, 20, 20, share_caps=False, share_sides=True, share_back=False)
    hood_uvs["down"] = clear_20x20
    paint_gothic_outer_hood_front(sheet, hood_uvs["north"], cloth, is_t2)
    stitch_col = C_STITCH_T2 if is_t2 else C_STITCH_T1
    hu = hood_uvs["up"]
    shade_draped_cloth(sheet, hu, cloth, mode="crown", ao_top=True, ao_bottom=True, seed=13)
    for ry in range(1, 19):
        sheet.set_px(hu, 9, ry, cloth[1] if ry % 2 == 0 else cloth[2])
        sheet.set_px(hu, 10, ry, cloth[5] if ry % 2 == 0 else cloth[4])
    hs = hood_uvs["south"]
    shade_draped_cloth(sheet, hs, cloth, mode="hood_back", ao_top=True, ao_bottom=True, seed=17)
    for ry in range(1, 18):
        sheet.set_px(hs, 9, ry, cloth[5])
        sheet.set_px(hs, 10, ry, cloth[1] if ry % 2 == 0 else cloth[2])
    he = hood_uvs["east"]
    shade_draped_cloth(sheet, he, cloth, mode="hood_side", ao_top=True, ao_bottom=True, seed=23)

    # Rear hood peak (axis-aligned, >= Y=23.0 — pure draped cloth, no iron bar!)
    peak_uvs = sheet.alloc_symmetric_box(15, 4, 4, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_draped_cloth(sheet, peak_uvs[f], cloth, mode="crown", ao_top=False, ao_bottom=True, seed=29)

    head_cubes = [
        make_geo_cube_128([-4.52, 23.48, -4.52], [9.04, 9.04, 9.04], inner_head_uvs),
        make_geo_cube_128([-4.95, 23.05, -4.95], [9.9, 9.9, 9.9], hood_uvs),
        make_geo_cube_128([-3.8, 29.8, 4.4], [7.6, 2.2, 2.2], peak_uvs),
    ]

    # --- 2. BODY: Warm Dark Espresso Leather Tunic + Sweeping Triangular Shawl (inflate=0.0, ~2.0 px/u!) ---
    tunic_uvs = sheet.alloc_symmetric_box(18, 26, 10, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(tunic_uvs["up"], leather[5])
    for f in ("north", "south", "east"):
        r = tunic_uvs[f]
        tw = r[2]
        shade_mottled_leather(sheet, r, leather, stitched=(f != "east"), seed=37 if f == "north" else 41)
        if f in ("north", "south"):
            for ry in range(11, 18):
                sheet.set_px(r, 8, ry, leather[5])
                sheet.set_px(r, 9, ry, leather[1] if ry % 2 == 0 else leather[3])
            for ry in range(11, 18):
                sx = ry - 9
                for lx in (sx, tw - 1 - sx):
                    sheet.set_px(r, lx, ry, leather[5])
                    if 0 <= lx + (1 if lx < tw // 2 else -1) < tw:
                        sheet.set_px(r, lx + (1 if lx < tw // 2 else -1), ry, leather[2])
                if ry in (13, 16):
                    sheet.set_px(r, sx + 1, ry, RAMP_STEEL[2])
                    sheet.set_px(r, tw - 2 - sx, ry, RAMP_STEEL[2])
            if f == "north" and not is_t2:
                paint_swamp_vines(
                    sheet, r,
                    ((1, 9), (2, 10), (2, 11), (3, 12), (3, 13), (2, 14), (3, 15), (4, 16), (4, 17)),
                    leaves=((1, 11), (4, 12), (1, 14), (5, 16)),
                )
            elif f == "south" and is_t2:
                for vy in range(14, 24):
                    sheet.set_px(r, 6, vy, RAMP_ASH_BONE[4])
                    sheet.set_px(r, 11, vy, RAMP_ASH_BONE[4])
                for vy in (14, 16, 18, 21, 23):
                    sheet.set_px(r, 7, vy, RAMP_ASH_BONE[3])
                    sheet.set_px(r, 8, vy, RAMP_ASH_BONE[0])
                    sheet.set_px(r, 9, vy, RAMP_ASH_BONE[1])
                    sheet.set_px(r, 10, vy, RAMP_ASH_BONE[3])
                    if vy + 1 < 24:
                        sheet.set_px(r, 7, vy + 1, RAMP_ASH_BONE[4])
                        sheet.set_px(r, 8, vy + 1, RAMP_ASH_BONE[4])
                        sheet.set_px(r, 9, vy + 1, RAMP_ASH_BONE[4])
                        sheet.set_px(r, 10, vy + 1, RAMP_ASH_BONE[4])
            if f == "south":
                sheet.fill_rect(r, 2, 21, 6, 24, leather[4])
                sheet.hline(r, 21, leather[1], 2, 6)
                sheet.set_px(r, 3, 22, RAMP_LICH_GOLD[1] if is_t2 else RAMP_STEEL[1])
        # Multi-layered forged belt (y=18..21)
        sheet.fill_rect(r, 0, 18, tw, 21, RAMP_STEEL[4])
        sheet.hline(r, 18, RAMP_LICH_GOLD[1] if is_t2 else RAMP_STEEL[2], 1, tw - 1)
        sheet.hline(r, 19, RAMP_STEEL[3], 1, tw - 1)
        sheet.hline(r, 20, RAMP_STEEL[5])
        if f == "north":
            for lx in (3, 14):
                sheet.vline(r, lx, leather[5], 18, 21)
                sheet.set_px(r, lx, 18, RAMP_ASH_BONE[1] if is_t2 else RAMP_STEEL[1])
            if is_t2:
                sheet.fill_rect(r, 6, 18, 12, 21, RAMP_LICH_GOLD[2])
                sheet.hline(r, 18, RAMP_ASH_BONE[0], 6, 12)
                sheet.hline(r, 20, RAMP_ASH_BONE[2], 6, 12)
                sheet.set_px(r, 6, 19, RAMP_ASH_BONE[1])
                sheet.set_px(r, 11, 19, RAMP_ASH_BONE[1])
                sheet.set_px(r, 8, 19, C_BLIGHT_HI, emissive=True)
                sheet.set_px(r, 9, 19, C_BLIGHT_CORE, emissive=True)
            else:
                sheet.fill_rect(r, 7, 18, 11, 21, RAMP_STEEL[2])
                sheet.hline(r, 18, RAMP_STEEL[0], 7, 11)
                sheet.vline(r, 7, RAMP_STEEL[0], 18, 21)
                sheet.vline(r, 10, RAMP_STEEL[4], 18, 21)
                sheet.fill_rect(r, 8, 19, 10, 20, RAMP_STEEL[5])
                sheet.set_px(r, 8, 19, RAMP_STEEL[0])
            sheet.vline(r, 11, leather[5], 21, 24)
            sheet.set_px(r, 11, 23, RAMP_ASH_BONE[1] if is_t2 else RAMP_STEEL[2])
        elif f == "south":
            for lx in (3, 8, 9, 14):
                if is_t2 and lx in (8, 9):
                    sheet.set_px(r, lx, 18, RAMP_LICH_GOLD[0])
                    sheet.set_px(r, lx, 19, RAMP_ASH_BONE[0] if lx == 8 else RAMP_ASH_BONE[1])
                    sheet.set_px(r, lx, 20, RAMP_LICH_GOLD[2])
                else:
                    sheet.set_px(r, lx, 19, RAMP_STEEL[1] if lx in (3, 14) else RAMP_STEEL[2])
        else:
            sheet.set_px(r, 4, 19, RAMP_STEEL[1])
            sheet.set_px(r, 5, 19, RAMP_STEEL[4])

    # Sweeping triangular shawl (19x25x11, inflate=0.0, monotonic connected edges — ZERO floating px!)
    shawl_uvs = sheet.alloc_symmetric_box(19, 25, 11, share_caps=False, share_sides=True, share_back=False)
    shawl_uvs["down"] = clear_19x11
    shade_draped_cloth(sheet, shawl_uvs["up"], cloth, mode="crown", ao_top=True, ao_bottom=True, seed=43)

    shawl_front_t2 = (6, 7, 8, 10, 11, 13, 14, 16, 17, 17, 17, 16, 14, 13, 11, 10, 8, 7, 6)
    shawl_back_t2 = (6, 7, 8, 9, 10, 11, 12, 13, 14, 14, 14, 13, 12, 11, 10, 9, 8, 7, 6)
    shawl_t1 = (6, 7, 8, 10, 12, 13, 15, 16, 17, 18, 17, 16, 15, 13, 12, 10, 8, 7, 6)

    for f in ("north", "south"):
        r = shawl_uvs[f]
        shade_draped_cloth(sheet, r, cloth, mode="shawl_v", ao_top=True, ao_bottom=False, seed=47 if f == "north" else 51)
        prof = shawl_t1 if not is_t2 else (shawl_front_t2 if f == "north" else shawl_back_t2)
        for ry in range(25):
            for rx in range(19):
                by = prof[rx]
                if ry > by:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == by:
                    if is_t2:
                        sheet.set_px(r, rx, ry, C_CRIMSON_LINING if rx % 2 == 0 else C_CRIMSON_LINING_DARK)
                    else:
                        sheet.set_px(r, rx, ry, cloth[5] if (rx + ry) % 2 == 0 else stitch_col)
                elif ry == by - 1 and ry >= 6:
                    sheet.set_px(r, rx, ry, cloth[5])
        if f == "north":
            if is_t2:
                sheet.hline(r, 4, cloth[5], 6, 13)
                for bx, col in (
                    (6, RAMP_ASH_BONE[2]), (7, RAMP_ASH_BONE[0]),
                    (8, RAMP_LICH_GOLD[0]),
                    (9, RAMP_ASH_BONE[0]), (10, RAMP_ASH_BONE[1]),
                    (11, RAMP_LICH_GOLD[1]),
                    (12, RAMP_ASH_BONE[0]), (13, RAMP_ASH_BONE[2]),
                ):
                    sheet.set_px(r, bx, 2, col)
                for bx, col in (
                    (6, RAMP_ASH_BONE[4]), (7, RAMP_ASH_BONE[2]),
                    (8, RAMP_LICH_GOLD[2]),
                    (9, RAMP_ASH_BONE[2]), (10, RAMP_ASH_BONE[3]),
                    (11, RAMP_LICH_GOLD[2]),
                    (12, RAMP_ASH_BONE[2]), (13, RAMP_ASH_BONE[4]),
                ):
                    sheet.set_px(r, bx, 3, col)
                sheet.set_px(r, 6, 1, RAMP_ASH_BONE[1])
                sheet.set_px(r, 13, 1, RAMP_ASH_BONE[1])
                paint_crimson_cross_sigil(sheet, r, 9, 10, is_t2)
            else:
                for ry in range(4, 17):
                    sheet.set_px(r, 9, ry, cloth[5])
                    sheet.set_px(r, 10, ry, cloth[1] if ry % 2 == 0 else cloth[3])
                paint_swamp_vines(
                    sheet, r,
                    ((1, 2), (2, 3), (3, 4), (3, 5), (4, 6), (5, 7), (4, 8), (5, 9), (6, 10)),
                    leaves=((0, 3), (3, 3), (2, 6), (5, 6), (4, 9), (7, 10)),
                )
        else:
            paint_back_diamond_sigil(sheet, r, 9, 8, is_t2)

    se = shawl_uvs["east"]
    shade_draped_cloth(sheet, se, cloth, mode="hood_side", ao_top=True, ao_bottom=False, seed=59)
    se_prof = (6, 5, 6, 6, 5, 6, 6, 5, 6, 6, 5) if is_t2 else (6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6)
    for ry in range(25):
        for rx in range(11):
            by = se_prof[rx]
            if ry > by:
                sheet.set_px(se, rx, ry, C_TRANSPARENT)
            elif ry == by:
                sheet.set_px(se, rx, ry, C_CRIMSON_LINING if is_t2 else stitch_col)
            elif ry == by - 1:
                sheet.set_px(se, rx, ry, cloth[5])

    body_cubes = [
        make_geo_cube_128([-4.4, 11.6, -2.4], [8.8, 12.8, 4.8], tunic_uvs),
        make_geo_cube_128([-4.8, 11.8, -2.8], [9.6, 12.4, 5.6], shawl_uvs),
    ]

    waist_uvs = sheet.alloc_symmetric_box(17, 9, 9, share_caps=True, share_sides=True, share_back=True)
    waist_uvs["up"] = clear_17x9
    for f in ("north", "east"):
        r = waist_uvs[f]
        shade_mottled_leather(sheet, r, leather, stitched=True, seed=61)
        sheet.hline(r, 0, RAMP_STEEL[2])
        sheet.hline(r, 1, RAMP_STEEL[4])
        sheet.hline(r, 8, cloth[5])
    leg_torso_cubes = [
        make_geo_cube_128([-4.32, 11.18, -2.32], [8.64, 4.64, 4.64], waist_uvs),
    ]

    # --- 3. ARMS: Dark Espresso Sleeves (9x25x9, inflate=0.0, ~1.96 px/u!) ---
    def _paint_sleeve(rect_uvs, with_vines: bool = False):
        sheet.fill_face(rect_uvs["up"], cloth[5])
        for f in ("north", "east"):
            r = rect_uvs[f]
            sw, sh = r[2], r[3]
            shade_mottled_leather(sheet, r, leather, stitched=False, seed=(77 if with_vines else 67) if f == "north" else 71)
            for ry in range(6):
                for rx in range(sw):
                    sheet.set_px(r, rx, ry, cloth[4 if ry == 5 else (3 if (rx + ry) % 3 == 0 else 2)])
            sheet.hline(r, 9, leather[5])
            for rx in (1, 3, 5, 7):
                sheet.set_px(r, rx, 10, leather[1])
            sheet.fill_rect(r, 0, 12, sw, 15, leather[4])
            sheet.hline(r, 12, RAMP_STEEL[2 if is_t2 else 3], 1, sw - 1)
            sheet.hline(r, 13, leather[2], 1, sw - 1)
            sheet.hline(r, 14, leather[5])
            sheet.set_px(r, 4, 13, RAMP_STEEL[1])
            sheet.fill_rect(r, 0, 19, sw, 23, trousers[4])
            sheet.hline(r, 19, leather[1], 1, sw - 1)
            sheet.hline(r, 21, trousers[2], 1, sw - 1)
            sheet.fill_rect(r, 0, 23, sw, sh, trousers[5])
            if f == "north":
                sheet.fill_rect(r, 2, 23, sw - 2, sh, C_SKIN_GLOVE)
                sheet.set_px(r, 2, sh - 1, C_SKIN_SHADOW)
                sheet.set_px(r, sw - 3, sh - 1, C_SKIN_SHADOW)
            if with_vines:
                paint_swamp_vines(
                    sheet, r,
                    ((1, 4), (2, 5), (3, 6), (4, 7), (4, 8), (5, 9), (5, 10), (4, 11), (3, 12), (2, 13)),
                    leaves=((2, 4), (5, 7), (3, 9), (6, 11), (2, 14)),
                )

    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    _paint_sleeve(arm_uvs, with_vines=False)

    sh_cap_uvs = sheet.alloc_symmetric_box(10, 10, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_draped_cloth(sheet, sh_cap_uvs[f], cloth, mode="hood_side", ao_top=False, ao_bottom=True, seed=73)
        sheet.hline(sh_cap_uvs[f], 8, cloth[5])
        if is_t2:
            sheet.hline(sh_cap_uvs[f], 9, RAMP_STEEL[1], 0, 10)
            sheet.set_px(sh_cap_uvs[f], 5, 9, RAMP_STEEL[0])

    rarm_uvs = arm_uvs
    rsh_cap_uvs = sh_cap_uvs
    if not is_t2:
        rarm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
        _paint_sleeve(rarm_uvs, with_vines=True)
        rsh_cap_uvs = sheet.alloc_symmetric_box(10, 10, 10, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            shade_draped_cloth(sheet, rsh_cap_uvs[f], cloth, mode="hood_side", ao_top=False, ao_bottom=True, seed=75)
            sheet.hline(rsh_cap_uvs[f], 8, cloth[5])
            paint_swamp_vines(
                sheet, rsh_cap_uvs[f],
                ((2, 1), (3, 2), (4, 3), (4, 4), (5, 5), (6, 6), (6, 7)),
                leaves=((1, 2), (5, 2), (3, 5), (7, 6)),
            )

    # Lightweight right-shoulder lamellar plates / T2 Lich-Skull trophy pauldron
    def make_smooth_plate_uvs(w_px: int, h_px: int, d_px: int, seed: int = 81, gold_edge: bool = False):
        pu = sheet.alloc_symmetric_box(w_px, h_px, d_px, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            shade_forged_steel(
                sheet,
                pu[f],
                RAMP_STEEL,
                rivets=(f == "east" and pu[f][2] >= 7 and pu[f][3] >= 5),
                ridge=(f == "east" and d_px >= 8),
                scratches=False,
                seed=seed + (0 if f == "east" else 3),
            )
            sheet.hline(pu[f], 0, RAMP_LICH_GOLD[1] if gold_edge else RAMP_STEEL[1 if is_t2 else 2], 0, max(1, pu[f][2] - 1))
            sheet.hline(pu[f], pu[f][3] - 1, RAMP_LICH_GOLD[2] if gold_edge else RAMP_STEEL[5])
        return pu

    if is_t2:
        p_crown_uvs = make_smooth_plate_uvs(6, 2, 9, seed=79, gold_edge=True)
        p_mid_uvs = make_smooth_plate_uvs(2, 6, 10, seed=83, gold_edge=True)
        p_low_uvs = make_smooth_plate_uvs(2, 5, 8, seed=89, gold_edge=True)
        rib_top_uvs = sheet.alloc_symmetric_box(7, 1, 2, share_caps=True, share_sides=True, share_back=True)
        rib_side_uvs = sheet.alloc_symmetric_box(2, 7, 2, share_caps=True, share_sides=True, share_back=True)
        rib_side_mid_uvs = sheet.alloc_symmetric_box(2, 8, 2, share_caps=True, share_sides=True, share_back=True)
        paint_ash_bone_rib(sheet, rib_top_uvs, horizontal=True)
        paint_ash_bone_rib(sheet, rib_side_uvs, horizontal=False)
        paint_ash_bone_rib(sheet, rib_side_mid_uvs, horizontal=False)

        rarm_cubes = [
            make_geo_cube_128([-8.36, 11.64, -2.36], [4.72, 12.72, 4.72], arm_uvs),
            # Stepped blackened-steel & tarnished-gold dome base (X_max <= -5.20!)
            make_geo_cube_128([-8.4, 24.1, -2.3], [3.2, 0.85, 4.6], p_crown_uvs),
            make_geo_cube_128([-9.0, 21.4, -2.5], [1.2, 2.9, 5.0], p_mid_uvs),
            make_geo_cube_128([-8.7, 19.2, -2.1], [1.0, 2.3, 4.2], p_low_uvs),
            # 3 physical 3D curved ash-bone ribs (thickness=0.90 for clean 2.22 px/u density!)
            make_geo_cube_128([-9.0, 24.55, -1.8], [3.6, 0.55, 0.9], rib_top_uvs),
            make_geo_cube_128([-9.1, 24.65, -0.45], [3.7, 0.55, 0.9], rib_top_uvs),
            make_geo_cube_128([-9.0, 24.55, 0.9], [3.6, 0.55, 0.9], rib_top_uvs),
            make_geo_cube_128([-9.60, 21.1, -1.8], [0.90, 3.6, 0.9], rib_side_uvs),
            make_geo_cube_128([-9.75, 20.6, -0.45], [0.90, 4.2, 0.9], rib_side_mid_uvs),
            make_geo_cube_128([-9.60, 21.1, 0.9], [0.90, 3.6, 0.9], rib_side_uvs),
        ]
    else:
        p1_uvs = make_smooth_plate_uvs(2, 5, 10, seed=83)
        paint_swamp_vines(
            sheet, p1_uvs["east"],
            ((2, 0), (3, 1), (4, 2), (5, 2), (6, 3), (7, 4)),
            leaves=((1, 1), (5, 1), (6, 4)),
        )
        rarm_cubes = [
            make_geo_cube_128([-8.36, 11.64, -2.36], [4.72, 12.72, 4.72], rarm_uvs),
            make_geo_cube_128([-8.4, 19.6, -2.4], [4.8, 4.8, 4.8], rsh_cap_uvs),
            # T1: 1 sleek compact steel plate with creeping mossy swamp vine
            make_geo_cube_128([-8.8, 21.0, -2.4], [0.9, 2.4, 4.8], p1_uvs),
        ]

    larm_cubes = [
        make_geo_cube_128([3.64, 11.64, -2.36], [4.72, 12.72, 4.72], arm_uvs),
        make_geo_cube_128([3.6, 19.6, -2.4], [4.8, 4.8, 4.8], sh_cap_uvs),
    ]

    # --- 4. LEGS & BOOTS: Uniform ~2.0 px/u (inflate=0.0, leg Y_max=12.00 — ZERO hip poke!) ---
    leg_uvs = sheet.alloc_symmetric_box(9, 21, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], trousers[5])
    for f in ("north", "south", "east"):
        shade_assassin_trousers(
            sheet,
            leg_uvs[f],
            trousers,
            leather,
            is_t2,
            face=f,
            seed=113 if f == "north" else (127 if f == "east" else 129),
        )

    # Short flared ragged thigh coat-tails (Y ∈ [6.2, 12.0] strictly below hip pivot — zero spine clipping!)
    tasset_uvs = sheet.alloc_symmetric_box(9, 12, 9, share_caps=False, share_sides=True, share_back=False)
    tasset_uvs["up"] = (tx, ty, 9, 9)
    tasset_uvs["down"] = (tx, ty, 9, 9)
    tas_bot_t2 = (0, 2, 4, 6, 9, 11, 10, 11, 9)
    tas_bot_t1 = (0, 2, 4, 6, 10, 11, 10, 11, 10)
    for f in ("north", "south"):
        r = tasset_uvs[f]
        shade_draped_cloth(sheet, r, cloth, mode="tasset", ao_top=True, ao_bottom=False, seed=131 if f == "north" else 137)
        t_prof = tas_bot_t2 if is_t2 else tas_bot_t1
        for ry in range(12):
            for rx in range(9):
                by = t_prof[rx]
                if rx < (ry * 0.45) or ry > by:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == by or rx <= (ry * 0.45) + 1.0:
                    sheet.set_px(r, rx, ry, (C_CRIMSON_LINING if (rx + ry) % 2 == 0 else C_CRIMSON_LINING_DARK) if is_t2 else (cloth[0] if ry >= 8 else stitch_col))
                elif ry >= 7 and rx >= 5 and (rx + ry) % 3 == 0:
                    sheet.set_px(r, rx, ry, cloth[0])
    te = tasset_uvs["east"]
    shade_draped_cloth(sheet, te, cloth, mode="tasset", ao_top=True, ao_bottom=False, seed=139)
    te_prof = (11, 10, 9, 11, 10, 9, 11, 10, 9) if is_t2 else (11, 11, 10, 11, 11, 10, 11, 11, 10)
    for ry in range(12):
        for rx in range(9):
            by = te_prof[rx]
            if ry > by:
                sheet.set_px(te, rx, ry, C_TRANSPARENT)
            elif ry == by:
                sheet.set_px(te, rx, ry, (C_CRIMSON_LINING if rx % 2 == 0 else C_CRIMSON_LINING_DARK) if is_t2 else (cloth[0] if rx % 2 == 0 else stitch_col))

    # Agile strapped leather boots (10x13x10, inflate=0.0 -> exact 2.00 px/u!)
    boot_uvs = sheet.alloc_symmetric_box(10, 13, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], trousers[5])
    boot_steel = (
        (118, 130, 142, 255),  # 0: subtle shin ridge glint
        (86, 98, 110, 255),    # 1: bevel highlight
        (58, 67, 77, 255),     # 2: lit gunmetal
        (40, 47, 55, 255),     # 3: mid iron
        (24, 29, 35, 255),     # 4: deep steel
        (13, 16, 20, 255),     # 5: seam / occlusion
    )
    for f in ("north", "east"):
        r = boot_uvs[f]
        bw = r[2]
        shade_mottled_leather(sheet, r, leather, stitched=False, seed=149 if f == "north" else 151)
        sheet.hline(r, 0, leather[1], 1, bw - 1)
        sheet.hline(r, 3, leather[5])
        sheet.hline(r, 8, leather[5])
        if f == "north":
            shade_forged_steel(sheet, (r[0] + 1, r[1] + 4, 8, 6), boot_steel, rivets=False, ridge=True, scratches=False, seed=157)
            if is_t2:
                sheet.hline(r, 4, RAMP_ASH_BONE[1], 1, 9)
                sheet.vline(r, 1, RAMP_ASH_BONE[2], 4, 10)
                sheet.vline(r, 8, RAMP_ASH_BONE[2], 4, 10)
                sheet.vline(r, 4, RAMP_ASH_BONE[1], 5, 9)
                sheet.vline(r, 5, boot_steel[0], 5, 9)
            else:
                sheet.hline(r, 4, boot_steel[2], 1, 9)
                sheet.vline(r, 4, boot_steel[1], 4, 10)
                sheet.vline(r, 5, boot_steel[0], 5, 9)
            sheet.hline(r, 9, boot_steel[5], 1, 9)
            sheet.fill_rect(r, 0, 10, bw, 11, boot_steel[3])
            sheet.hline(r, 10, boot_steel[1], 2, bw - 2)
        else:
            sheet.hline(r, 2, trousers[4], 1, bw - 1)
            sheet.set_px(r, 4, 2, boot_steel[1])
            sheet.hline(r, 6, trousers[4], 1, bw - 1)
            sheet.set_px(r, 4, 6, boot_steel[1])
            sheet.hline(r, 10, leather[4])
        sheet.fill_rect(r, 0, 11, bw, 13, trousers[5])
        sheet.hline(r, 12, (7, 8, 10, 255))

    rleg_cubes = [
        make_geo_cube_128([-4.32, 1.68, -2.32], [4.64, 10.32, 4.64], leg_uvs),
        make_geo_cube_128([-4.3, 6.2, -2.3], [4.6, 5.8, 4.6], tasset_uvs, rotation=[0, 0, 2.5], pivot=[-2.0, 12.0, 0.0]),
    ]
    lleg_cubes = [
        make_geo_cube_128([-0.32, 1.68, -2.32], [4.64, 10.32, 4.64], leg_uvs),
        make_geo_cube_128([-0.3, 6.2, -2.3], [4.6, 5.8, 4.6], tasset_uvs, rotation=[0, 0, -2.5], pivot=[2.0, 12.0, 0.0]),
    ]
    rboot_cubes = [make_geo_cube_128([-4.5, 0.0, -2.5], [5.0, 6.5, 5.0], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.5, 0.0, -2.5], [5.0, 6.5, 5.0], boot_uvs)]

    return make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    ), sheet


def make_blight_icons(tier_id: str, is_t2: bool):
    cloth = RAMP_CLOTH_T2 if is_t2 else RAMP_CLOTH_T1
    leather = RAMP_LEATHER_T2 if is_t2 else RAMP_LEATHER_T1
    trousers = RAMP_TROUSERS_T2 if is_t2 else RAMP_TROUSERS_T1

    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        for y in range(2, 13):
            for x in range(3, 13):
                if y == 2 and (x <= 5 or x >= 10):
                    continue
                if y == 3 and (x <= 4 or x >= 11):
                    continue
                if 5 <= y <= 11 and 5 <= x <= 10:
                    col = (10, 9, 11, 255)
                elif is_t2 and y >= 4 and x in (4, 11):
                    col = RAMP_STEEL[1]
                else:
                    col = cloth[1 if y < 6 else 2]
                pset(im, x, y, col)
        for sx in (6, 9):
            pset(im, sx, 6, C_BLIGHT_CORE if is_t2 else C_BLIGHT_HI)
            pset(im, sx, 7, C_BLIGHT_HI)
            pset(im, sx, 8, C_BLIGHT_MID)
            if is_t2:
                pset(im, sx, 9, C_BLIGHT_DARK)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y <= 7 and (8 - x) <= (9 - y):
                    col = cloth[1 if x == 6 else 2]
                elif y == 9:
                    col = RAMP_STEEL[2]
                else:
                    col = leather[2]
                put_sym(im, x, y, col)
        # Pauldron accent: T1 steel+vine / T2 pale ash-bone Lich skull!
        if is_t2:
            pset(im, 3, 3, RAMP_ASH_BONE[0])
            pset(im, 3, 4, RAMP_ASH_BONE[2])
            pset(im, 3, 5, RAMP_LICH_GOLD[1])
            # Ash-bone collar clasp & buckle highlight
            pset(im, 7, 3, RAMP_ASH_BONE[1])
            pset(im, 8, 3, RAMP_ASH_BONE[1])
            pset(im, 7, 9, RAMP_LICH_GOLD[0])
            pset(im, 8, 9, C_BLIGHT_HI)
            # Crimson cross on triangular shawl (T2 only!)
            pset(im, 7, 5, C_BLIGHT_CORE)
            pset(im, 8, 5, C_BLIGHT_CORE)
            pset(im, 7, 6, C_BLIGHT_HI)
            pset(im, 8, 6, C_BLIGHT_HI)
            pset(im, 6, 6, C_BLIGHT_MID)
            pset(im, 9, 6, C_BLIGHT_MID)
            pset(im, 7, 7, C_BLIGHT_MID)
            pset(im, 8, 7, C_BLIGHT_MID)
        else:
            pset(im, 3, 3, RAMP_STEEL[1])
            pset(im, 4, 4, RAMP_VINE[0])
            pset(im, 4, 5, RAMP_VINE[1])
            pset(im, 5, 6, RAMP_VINE[0])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, RAMP_STEEL[2] if y == 2 else leather[2])
        for y in range(5, 14):
            for x in range(4, 7):
                if x == 4 and y <= 11:
                    col = RAMP_STEEL[1] if (is_t2 and y == 11) else cloth[2]
                else:
                    col = trousers[2 if x == 5 else 3]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                col = RAMP_STEEL[1 if is_t2 else 2] if y == 6 else RAMP_STEEL[3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, RAMP_STEEL[2])
            put_sym(im, x, 12, trousers[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def main():
    configs = [
        ("blight_shroud_t1", lambda: build_blight_shroud(False), lambda: make_blight_icons("blight_shroud_t1", False)),
        ("blight_shroud_t2", lambda: build_blight_shroud(True), lambda: make_blight_icons("blight_shroud_t2", True)),
    ]
    print("=== Built 2 Shadowwalker-Based Native 128x128 Assassin (Blight Shroud) Sets ===")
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
