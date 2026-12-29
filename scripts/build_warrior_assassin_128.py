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
    (42, 60, 48, 255),
    (30, 45, 36, 255),
    (21, 33, 26, 255),
    (14, 23, 18, 255),
    (9, 15, 12, 255),
    (5, 9, 7, 255),
)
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
    (52, 58, 64, 255),
    (39, 44, 49, 255),
    (29, 33, 38, 255),
    (21, 24, 28, 255),
    (14, 16, 19, 255),
    (9, 11, 13, 255),
)
RAMP_TROUSERS_T2 = (
    (38, 43, 48, 255),
    (28, 32, 36, 255),
    (20, 23, 27, 255),
    (14, 16, 19, 255),
    (10, 11, 14, 255),
    (6, 7, 9, 255),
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


def shade_quilted_trousers(sheet: TextureSheet128, rect, ramp, seed: int = 53):
    """Dark charcoal padded/quilted diamond-weave trousers (matches approved concept)."""
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            diag_a = (rx + ry) % 4
            diag_b = (rx - ry) % 4
            if diag_a == 0 or diag_b == 0:
                tone = 4.35
            elif diag_a == 2 and diag_b == 2:
                tone = 1.65 + v * 1.25
            else:
                tone = 2.75 + v * 1.35
            hv = _hash2(rx, ry, seed)
            if hv < 24:
                tone += 0.35
            if ry == 0 or ry == h - 1:
                tone = 5.0
            elif rx == 0 or rx == w - 1:
                tone += 0.6
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def paint_inner_shadow_face(sheet: TextureSheet128, rect, is_t2: bool):
    """Pitch-black void shadow inside gothic hood + sharp vertical glowing crimson eye streaks."""
    sheet.fill_face(rect, (9, 8, 10, 255))
    # Subtle deep charcoal vignette around inner rim so face reads as recessed shadow
    for ry in range(16):
        for rx in range(16):
            if rx in (0, 15) or ry in (0, 1, 15):
                sheet.set_px(rect, rx, ry, (16, 15, 18, 255))
    em = []
    streak_end = 13 if is_t2 else 11
    for ex in (5, 10):
        # Sharp cross-flared brow glint & bright core
        side_x = ex + (1 if ex == 5 else -1)
        outer_x = ex + (-1 if ex == 5 else 1)
        sheet.set_px(rect, ex, 4, C_BLIGHT_DARK)
        sheet.set_px(rect, ex, 5, C_BLIGHT_HI if is_t2 else C_BLIGHT_MID, emissive=True)
        sheet.set_px(rect, outer_x, 6, C_BLIGHT_MID, emissive=is_t2)
        sheet.set_px(rect, side_x, 6, C_BLIGHT_HI if is_t2 else C_BLIGHT_MID, emissive=True)
        sheet.set_px(rect, ex, 6, C_BLIGHT_CORE, emissive=True)
        sheet.set_px(rect, ex, 7, C_BLIGHT_CORE if is_t2 else C_BLIGHT_HI, emissive=True)
        em.extend([(ex, 5), (side_x, 6), (ex, 6), (ex, 7)])
        if is_t2:
            em.append((outer_x, 6))
        # Vertical downward tapering crimson blight streak
        for sy in range(8, streak_end):
            if is_t2 and sy == 8:
                col = C_BLIGHT_HI
            elif sy < streak_end - 2:
                col = C_BLIGHT_HI if is_t2 else C_BLIGHT_MID
            elif sy == streak_end - 2:
                col = C_BLIGHT_MID
            else:
                col = C_BLIGHT_DARK
            is_em = sy < streak_end - 1 or is_t2
            sheet.set_px(rect, ex, sy, col, emissive=is_em)
            if is_em:
                em.append((ex, sy))
    sheet.apply_rimlight(rect, em, C_RIM_BLIGHT_1, C_RIM_BLIGHT_2)


def paint_gothic_outer_hood_front(sheet: TextureSheet128, rect, cloth, is_t2: bool):
    """Sculpted gothic pointed-arch hood face with organic gathers, double bevel & stitched trim."""
    shade_draped_cloth(sheet, rect, cloth, mode="hood_front", ao_top=True, ao_bottom=False, seed=11)
    stitch_col = C_STITCH_T2 if is_t2 else C_STITCH_T1
    for ry in range(16):
        if ry < 2:
            continue
        elif ry == 2:
            cut_x0, cut_x1 = 7, 9
        elif ry == 3:
            cut_x0, cut_x1 = 5, 11
        elif ry == 4:
            cut_x0, cut_x1 = 4, 12
        elif ry == 5:
            cut_x0, cut_x1 = 3, 13
        else:
            cut_x0, cut_x1 = 2, 14
        for rx in range(cut_x0, cut_x1):
            sheet.set_px(rect, rx, ry, C_TRANSPARENT)

        # Inner metallic/stitched arch trim (shaded bottom-to-top for real 3D bevel!)
        for ex in (cut_x0 - 1, cut_x1):
            if 0 <= ex < 16:
                if is_t2:
                    col = RAMP_STEEL[1] if ry <= 5 else (RAMP_STEEL[2] if ry <= 10 else RAMP_STEEL[3])
                else:
                    col = cloth[0] if (ry % 2 == 0 and ry <= 6) else cloth[4]
                sheet.set_px(rect, ex, ry, col)
        # Subtle shadow recess 1px outside the trim + occasional stitch accent
        for sx in (cut_x0 - 2, cut_x1 + 1):
            if 0 <= sx < 16:
                sheet.set_px(rect, sx, ry, stitch_col if (is_t2 and ry % 3 == 0) else cloth[5])

    # Crisp pointed hood apex highlight above arch peak
    sheet.set_px(rect, 7, 0, cloth[0])
    sheet.set_px(rect, 8, 0, cloth[1])
    sheet.set_px(rect, 7, 1, RAMP_STEEL[1] if is_t2 else cloth[1])
    sheet.set_px(rect, 8, 1, RAMP_STEEL[2] if is_t2 else cloth[4])
    if is_t2:
        sheet.set_px(rect, 6, 1, RAMP_STEEL[3])
        sheet.set_px(rect, 9, 1, RAMP_STEEL[3])
    # Sculpted dark crease framing the left/right hood folds
    for ry in range(7, 15):
        sheet.set_px(rect, 0, ry, cloth[5] if ry % 2 == 0 else cloth[4])
        sheet.set_px(rect, 15, ry, cloth[5] if ry % 2 == 0 else cloth[4])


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

    # Shared transparent 18x16 region sliced per down/inner face so density stays exact ~2 px/unit
    tx, ty, _, _ = sheet.alloc_rect(18, 16)
    sheet.fill_face((tx, ty, 18, 16), C_TRANSPARENT)
    clear_16x16 = (tx, ty, 16, 16)
    clear_18x10 = (tx, ty, 18, 10)

    # --- 1. HEAD: 2-Layer Pointed Gothic Arched Hood + Rear Peak ---
    in_face = sheet.alloc_rect(16, 16)
    paint_inner_shadow_face(sheet, in_face, is_t2)
    in_void = sheet.alloc_rect(16, 16)
    sheet.fill_face(in_void, (10, 9, 11, 255))
    inner_head_uvs = {
        "up": in_void, "down": clear_16x16,
        "north": in_face, "south": in_void, "east": in_void, "west": in_void,
    }

    hood_uvs = sheet.alloc_symmetric_box(16, 16, 16, share_caps=False, share_sides=True, share_back=False)
    hood_uvs["down"] = clear_16x16
    paint_gothic_outer_hood_front(sheet, hood_uvs["north"], cloth, is_t2)
    stitch_col = C_STITCH_T2 if is_t2 else C_STITCH_T1
    hu = hood_uvs["up"]
    shade_draped_cloth(sheet, hu, cloth, mode="crown", ao_top=True, ao_bottom=True, seed=13)
    # Sculpted stitched center ridge pulling toward rear peak
    for ry in range(1, 15):
        sheet.set_px(hu, 7, ry, cloth[0] if ry % 2 == 0 else cloth[1])
        sheet.set_px(hu, 8, ry, cloth[5] if ry % 2 == 0 else stitch_col)
    if is_t2:
        sheet.hline(hu, 0, RAMP_STEEL[2], 3, 13)
        sheet.hline(hu, 0, RAMP_STEEL[0], 6, 10)
    hs = hood_uvs["south"]
    shade_draped_cloth(sheet, hs, cloth, mode="hood_back", ao_top=True, ao_bottom=True, seed=17)
    # Subtle sculpted center hood seam (no harsh arrow/chevron lines)
    for ry in range(1, 14):
        sheet.set_px(hs, 7, ry, cloth[5])
        sheet.set_px(hs, 8, ry, cloth[1] if ry % 2 == 0 else cloth[2])
    he = hood_uvs["east"]
    shade_draped_cloth(sheet, he, cloth, mode="hood_side", ao_top=True, ao_bottom=True, seed=23)
    # Diagonal stitched trim along front cheek edge & lower temple hem
    for ry in range(2, 16):
        if is_t2:
            sheet.set_px(he, 0, ry, RAMP_STEEL[2] if ry < 10 else RAMP_STEEL[3])
            sheet.set_px(he, 1, ry, cloth[5] if ry % 2 == 0 else stitch_col)
        else:
            sheet.set_px(he, 0, ry, cloth[5] if ry % 2 == 1 else stitch_col)
    sheet.hline(he, 15, RAMP_STEEL[3] if is_t2 else cloth[5], 0, 16)
    sheet.hline(he, 14, cloth[4], 1, 15)

    # Rear hood peak (axis-aligned, >= Y=23.0)
    peak_uvs = sheet.alloc_symmetric_box(15, 4, 4, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_draped_cloth(sheet, peak_uvs[f], cloth, mode="crown", ao_top=False, ao_bottom=True, seed=29)
        if f in ("up", "north") and is_t2:
            sheet.hline(peak_uvs[f], 0, RAMP_STEEL[2], 3, 12)
            sheet.set_px(peak_uvs[f], 7, 0, RAMP_STEEL[0])

    head_cubes = [
        make_geo_cube_128([-4.0, 24.0, -4.0], [8.0, 8.0, 8.0], inner_head_uvs, inflate=0.52),
        make_geo_cube_128([-4.0, 24.0, -4.0], [8.0, 8.0, 8.0], hood_uvs, inflate=0.95),
        make_geo_cube_128([-3.8, 29.8, 4.4], [7.6, 2.2, 2.2], peak_uvs),
    ]

    # --- 2. BODY: Warm Dark Espresso Leather Tunic + Sweeping Triangular Shawl (rotation=None!) ---
    tunic_uvs = sheet.alloc_symmetric_box(16, 24, 8, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(tunic_uvs["up"], leather[5])
    for f in ("north", "south", "east"):
        r = tunic_uvs[f]
        shade_mottled_leather(sheet, r, leather, stitched=(f != "east"), seed=37 if f == "north" else 41)
        if f in ("north", "south"):
            # Vertical stitched leather doublet darts
            for ry in range(10, 17):
                sheet.set_px(r, 7, ry, leather[5])
                sheet.set_px(r, 8, ry, leather[1] if ry % 2 == 0 else leather[3])
            # Overlapping diagonal chest straps with subtle worn bevel & iron studs
            for ry in range(10, 17):
                sx = ry - 8
                for lx in (sx, 15 - sx):
                    sheet.set_px(r, lx, ry, leather[5])
                    if 0 <= lx + (1 if lx < 8 else -1) < 16:
                        sheet.set_px(r, lx + (1 if lx < 8 else -1), ry, leather[2])
                if ry in (12, 15):
                    sheet.set_px(r, sx + 1, ry, RAMP_STEEL[2])
                    sheet.set_px(r, 14 - sx, ry, RAMP_STEEL[2])
            # Small stitched leather side pouch on back belt line
            if f == "south":
                sheet.fill_rect(r, 2, 20, 6, 23, leather[4])
                sheet.hline(r, 20, leather[1], 2, 6)
                sheet.set_px(r, 3, 21, RAMP_STEEL[1])
        # Multi-layered forged gunmetal-slate belt with loops, rivets & beveled buckle
        sheet.fill_rect(r, 0, 17, r[2], 20, RAMP_STEEL[4])
        sheet.hline(r, 17, RAMP_STEEL[1 if is_t2 else 2], 1, r[2] - 1)
        sheet.hline(r, 18, RAMP_STEEL[3], 1, r[2] - 1)
        sheet.hline(r, 19, RAMP_STEEL[5])
        if f == "north":
            # Belt loops & tiny corner rivets
            for lx in (3, 12):
                sheet.vline(r, lx, leather[5], 17, 20)
                sheet.set_px(r, lx, 17, RAMP_STEEL[1])
            # Ornate beveled steel frame buckle with dark center & prong
            sheet.fill_rect(r, 6, 17, 10, 20, RAMP_STEEL[2])
            sheet.hline(r, 17, RAMP_STEEL[0], 6, 10)
            sheet.vline(r, 6, RAMP_STEEL[0], 17, 20)
            sheet.vline(r, 9, RAMP_STEEL[4], 17, 20)
            sheet.fill_rect(r, 7, 18, 9, 19, RAMP_STEEL[5])
            sheet.set_px(r, 7, 18, RAMP_STEEL[0])
            # Short leather belt tail hanging slightly off-center
            sheet.vline(r, 10, leather[5], 20, 23)
            sheet.set_px(r, 10, 22, RAMP_STEEL[2])
        elif f == "south":
            for lx in (3, 7, 8, 12):
                sheet.set_px(r, lx, 18, RAMP_STEEL[1] if lx in (3, 12) else RAMP_STEEL[2])
        else:
            sheet.set_px(r, 3, 18, RAMP_STEEL[1])
            sheet.set_px(r, 4, 18, RAMP_STEEL[4])

    # Sweeping triangular shawl (axis-aligned, transparent V-cutout on front & back!)
    shawl_uvs = sheet.alloc_symmetric_box(18, 24, 10, share_caps=False, share_sides=True, share_back=False)
    shawl_uvs["down"] = clear_18x10
    shade_draped_cloth(sheet, shawl_uvs["up"], cloth, mode="crown", ao_top=True, ao_bottom=True, seed=43)

    for f in ("north", "south"):
        r = shawl_uvs[f]
        shade_draped_cloth(sheet, r, cloth, mode="shawl_v", ao_top=True, ao_bottom=False, seed=47 if f == "north" else 51)
        # Sharp triangular V-point descending diagonally from shoulders (y=7) to center tip (y=19)
        for ry in range(24):
            for rx in range(18):
                cx = abs(rx - 8.5)
                if ry < 7:
                    keep = True
                    is_edge = (ry == 6 and cx >= 7.5)
                    is_inner = (ry == 5 and cx >= 7.0)
                else:
                    max_half = max(-1.0, 8.5 - (ry - 6) * 0.72)
                    keep = cx <= max_half
                    is_edge = keep and (cx >= max_half - 1.1)
                    is_inner = keep and not is_edge and (cx >= max_half - 2.15)
                if not keep:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif is_edge:
                    if is_t2:
                        sheet.set_px(r, rx, ry, RAMP_STEEL[1 if ry >= 14 else (2 if ry >= 8 else 3)])
                    else:
                        sheet.set_px(r, rx, ry, cloth[5] if (rx + ry) % 2 == 0 else stitch_col)
                elif is_inner:
                    sheet.set_px(r, rx, ry, cloth[5] if not is_t2 else cloth[4])
        if f == "north":
            paint_crimson_cross_sigil(sheet, r, 8, 9, is_t2)
        else:
            paint_back_diamond_sigil(sheet, r, 8, 9, is_t2)

    # Side shoulders of shawl drape down slightly then open cleanly over waist
    se = shawl_uvs["east"]
    shade_draped_cloth(sheet, se, cloth, mode="hood_side", ao_top=True, ao_bottom=False, seed=59)
    for ry in range(24):
        for rx in range(10):
            if ry >= 7:
                sheet.set_px(se, rx, ry, C_TRANSPARENT)
            elif ry == 6:
                sheet.set_px(se, rx, ry, RAMP_STEEL[1] if is_t2 else stitch_col)
            elif ry == 5:
                sheet.set_px(se, rx, ry, cloth[5])

    body_cubes = [
        make_geo_cube_128([-4.0, 12.0, -2.0], [8.0, 12.0, 4.0], tunic_uvs, inflate=0.40),
        make_geo_cube_128([-4.6, 12.0, -2.6], [9.2, 12.0, 5.2], shawl_uvs, inflate=0.20),
    ]

    waist_uvs = sheet.alloc_symmetric_box(16, 8, 8, share_caps=True, share_sides=True, share_back=True)
    waist_uvs["up"] = (tx, ty, 16, 8)
    for f in ("north", "east"):
        r = waist_uvs[f]
        shade_mottled_leather(sheet, r, leather, stitched=True, seed=61)
        sheet.hline(r, 0, RAMP_STEEL[2])
        sheet.hline(r, 1, RAMP_STEEL[4])
        sheet.hline(r, 7, cloth[5])
    leg_torso_cubes = [
        make_geo_cube_128([-4.0, 11.5, -2.0], [8.0, 4.0, 4.0], waist_uvs, inflate=0.32),
    ]

    # --- 3. ARMS: Dark Espresso Sleeves + Smooth Spikeless Right Pauldron + Left Forearm Guard ---
    arm_uvs = sheet.alloc_symmetric_box(8, 24, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], cloth[5])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_mottled_leather(sheet, r, leather, stitched=False, seed=67 if f == "north" else 71)
        # Upper draped cloth sleeve blend
        for ry in range(6):
            for rx in range(8):
                sheet.set_px(r, rx, ry, cloth[4 if ry == 5 else (3 if (rx + ry) % 3 == 0 else 2)])
        # Elbow fold seam & stitch ticks
        sheet.hline(r, 9, leather[5])
        for rx in (1, 3, 5):
            sheet.set_px(r, rx, 10, leather[1])
        # Articulated gunmetal-slate forearm strap cuff with buckle
        sheet.fill_rect(r, 0, 12, 8, 15, RAMP_STEEL[4])
        sheet.hline(r, 12, RAMP_STEEL[0 if is_t2 else 1], 1, 7)
        sheet.hline(r, 13, RAMP_STEEL[3], 1, 7)
        sheet.hline(r, 14, RAMP_STEEL[5])
        sheet.set_px(r, 3, 13, RAMP_STEEL[0])
        # Wrapped fingerless leather gauntlet
        sheet.fill_rect(r, 0, 18, 8, 22, trousers[4])
        sheet.hline(r, 18, leather[1], 1, 7)
        sheet.hline(r, 20, trousers[2], 1, 7)
        # Exposed fingerless hand at very bottom (matching concept!)
        sheet.fill_rect(r, 0, 22, 8, 24, trousers[5])
        if f == "north":
            sheet.fill_rect(r, 2, 22, 6, 24, C_SKIN_GLOVE)
            sheet.set_px(r, 2, 23, C_SKIN_SHADOW)
            sheet.set_px(r, 5, 23, C_SKIN_SHADOW)

    sh_cap_uvs = sheet.alloc_symmetric_box(10, 10, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_draped_cloth(sheet, sh_cap_uvs[f], cloth, mode="hood_side", ao_top=False, ao_bottom=True, seed=73)
        sheet.hline(sh_cap_uvs[f], 8, cloth[5])
        if is_t2:
            sheet.hline(sh_cap_uvs[f], 9, RAMP_STEEL[1], 0, 10)
            sheet.set_px(sh_cap_uvs[f], 5, 9, RAMP_STEEL[0])

    # Forged curved stepped dark-steel lamellar pauldron (NO spikes!)
    def make_smooth_plate_uvs(w_px: int, h_px: int, d_px: int, crimson_seam: bool = False, seed: int = 81):
        pu = sheet.alloc_symmetric_box(w_px, h_px, d_px, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            shade_forged_steel(
                sheet,
                pu[f],
                RAMP_STEEL,
                rivets=(f == "east" and pu[f][2] >= 7 and pu[f][3] >= 5),
                ridge=(f == "east" and d_px >= 9),
                scratches=False,
                seed=seed + (0 if f == "east" else 3),
            )
            sheet.hline(pu[f], 0, RAMP_STEEL[1 if is_t2 else 2], 0, max(1, pu[f][2] - 1))
            sheet.hline(pu[f], pu[f][3] - 1, RAMP_STEEL[5])
        if crimson_seam:
            se_p = pu["east"]
            if d_px >= 9:
                for rx in range(2, d_px - 2):
                    col = C_BLIGHT_HI if (is_t2 and rx in (4, 5, 6)) else C_BLIGHT_MID
                    sheet.set_px(se_p, rx, h_px - 1, col, emissive=True)
        return pu

    p1_uvs = make_smooth_plate_uvs(2, 6, 11, crimson_seam=is_t2, seed=83)
    p2_uvs = make_smooth_plate_uvs(2, 5, 11, crimson_seam=is_t2, seed=89)
    p3_uvs = make_smooth_plate_uvs(2, 5, 11, crimson_seam=False, seed=97)

    rarm_cubes = [
        make_geo_cube_128([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.36),
        make_geo_cube_128([-8.4, 19.6, -2.4], [4.8, 4.8, 4.8], sh_cap_uvs),
        # 3 clean axis-aligned curved lamellar plates (NO spikes!)
        make_geo_cube_128([-9.2, 21.0, -2.8], [1.1, 3.0, 5.6], p1_uvs),
        make_geo_cube_128([-8.7, 18.8, -2.8], [1.1, 2.6, 5.6], p2_uvs),
        make_geo_cube_128([-8.2, 16.8, -2.7], [1.0, 2.4, 5.4], p3_uvs),
    ]
    if is_t2:
        # 4th sleek rounded top cap plate (NO spike!)
        p4_uvs = make_smooth_plate_uvs(8, 2, 11, crimson_seam=True, seed=101)
        rarm_cubes.append(make_geo_cube_128([-8.8, 23.4, -2.7], [3.8, 1.1, 5.4], p4_uvs))

    # Left forearm elongated blade-guard bracer (recessed dark frame, raised blade ridge, T2 rune)
    bracer_uvs = sheet.alloc_symmetric_box(4, 16, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_forged_steel(sheet, bracer_uvs[f], RAMP_STEEL, rivets=(f == "east"), ridge=(f == "east"), scratches=(f == "east"), seed=107)
        sheet.border_rect(bracer_uvs[f], RAMP_STEEL[0 if is_t2 else 1], top=True, bottom=False, left=True, right=True)
    be = bracer_uvs["east"]
    # Recessed dark inner panel + vertical blade spine + mounting leather straps
    sheet.fill_rect(be, 2, 2, 8, 14, RAMP_STEEL[4])
    sheet.border_rect(be, RAMP_STEEL[5], top=False, bottom=False, left=True, right=True)
    sheet.vline(be, 4, RAMP_STEEL[2], 2, 14)
    sheet.vline(be, 5, RAMP_STEEL[0 if is_t2 else 1], 2, 14)
    for sy in (2, 13):
        sheet.hline(be, sy, leather[4], 1, 9)
        sheet.set_px(be, 2, sy, RAMP_STEEL[1])
        sheet.set_px(be, 7, sy, RAMP_STEEL[1])
    if is_t2:
        # Sharp glowing crimson diamond/rune on outer face (matches concept!)
        for rx, ry, col in (
            (4, 5, C_BLIGHT_MID), (5, 5, C_BLIGHT_MID),
            (3, 6, C_BLIGHT_MID), (4, 6, C_BLIGHT_CORE), (5, 6, C_BLIGHT_HI), (6, 6, C_BLIGHT_MID),
            (4, 7, C_BLIGHT_HI), (5, 7, C_BLIGHT_MID),
            (4, 9, C_BLIGHT_MID), (5, 10, C_BLIGHT_DARK),
        ):
            sheet.set_px(be, rx, ry, col, emissive=(col != C_BLIGHT_DARK))

    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.36),
        make_geo_cube_128([3.6, 19.6, -2.4], [4.8, 4.8, 4.8], sh_cap_uvs),
        make_geo_cube_128([6.5, 11.8, -2.4], [1.8, 8.0, 4.8], bracer_uvs),
    ]

    # --- 4. LEGS & BOOTS: Charcoal Quilted Trousers + Ragged Thigh Coat-Tails + Articulated Greaves ---
    leg_uvs = sheet.alloc_symmetric_box(8, 20, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(leg_uvs["up"], trousers[5])
    for f in ("north", "east"):
        shade_quilted_trousers(sheet, leg_uvs[f], trousers, seed=113 if f == "north" else 127)

    # Flared ragged thigh coat-tails (V-slit front/back & jagged bottom, silver edge on T2)
    tasset_uvs = sheet.alloc_symmetric_box(9, 14, 9, share_caps=False, share_sides=True, share_back=False)
    tasset_uvs["up"] = (tx, ty, 9, 9)
    tasset_uvs["down"] = (tx, ty, 9, 9)
    for f in ("north", "south"):
        r = tasset_uvs[f]
        shade_draped_cloth(sheet, r, cloth, mode="tasset", ao_top=True, ao_bottom=False, seed=131 if f == "north" else 137)
        for ry in range(14):
            for rx in range(9):
                cut = False
                edge = False
                if rx < (ry * 0.45):
                    cut = True
                elif ry >= 12 and rx in (4, 6, 8) and ry == 13:
                    cut = True
                elif rx <= (ry * 0.45) + 1.0 or ry == 13:
                    edge = True
                if cut:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif edge:
                    sheet.set_px(r, rx, ry, RAMP_STEEL[1 if is_t2 else 3] if is_t2 else (cloth[5] if (rx + ry) % 2 == 0 else stitch_col))
    te = tasset_uvs["east"]
    shade_draped_cloth(sheet, te, cloth, mode="tasset", ao_top=True, ao_bottom=False, seed=139)
    for rx in range(9):
        if rx in (2, 5, 8):
            sheet.set_px(te, rx, 13, C_TRANSPARENT)
        elif is_t2:
            sheet.set_px(te, rx, 13, RAMP_STEEL[1])
        else:
            sheet.set_px(te, rx, 13, stitch_col if rx % 2 == 0 else cloth[5])

    # Sleek dark-forged shin greaves (clean curved plates, NOT noisy stripes!)
    boot_uvs = sheet.alloc_symmetric_box(8, 12, 8, share_caps=True, share_sides=True, share_back=True)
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
        shade_forged_steel(sheet, r, boot_steel, rivets=False, ridge=(f == "north"), scratches=False, seed=149 if f == "north" else 151)
        # Clean top cuff rim + 2 articulated plate overlaps
        sheet.hline(r, 0, boot_steel[1 if is_t2 else 2], 1, 7)
        sheet.hline(r, 1, boot_steel[3], 1, 7)
        sheet.hline(r, 4, boot_steel[5])
        sheet.hline(r, 5, boot_steel[2], 1, 7)
        sheet.hline(r, 8, boot_steel[5])
        if f == "north":
            # Soft curved vertical shin spine (no stark white bars!)
            sheet.vline(r, 3, boot_steel[1], 1, 8)
            sheet.vline(r, 4, boot_steel[0], 2, 7)
            sheet.set_px(r, 1, 2, boot_steel[1])
            sheet.set_px(r, 6, 2, boot_steel[1])
        else:
            # Side leather buckle strap securing greave
            sheet.hline(r, 3, leather[4], 1, 7)
            sheet.set_px(r, 3, 3, boot_steel[0])
            sheet.hline(r, 7, leather[4], 1, 7)
            sheet.set_px(r, 3, 7, boot_steel[1])
        # Armored dark toe-cap + heavy sole
        sheet.fill_rect(r, 0, 9, 8, 10, boot_steel[3])
        sheet.hline(r, 9, boot_steel[1], 2, 6)
        sheet.fill_rect(r, 0, 10, 8, 12, trousers[5])
        sheet.hline(r, 11, (7, 8, 10, 255))

    rleg_cubes = [
        make_geo_cube_128([-4.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.32),
        make_geo_cube_128([-4.3, 7.2, -2.3], [4.6, 7.2, 4.6], tasset_uvs, rotation=[0, 0, 2.5], pivot=[-2.0, 14.0, 0.0]),
    ]
    lleg_cubes = [
        make_geo_cube_128([0.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.32),
        make_geo_cube_128([-0.3, 7.2, -2.3], [4.6, 7.2, 4.6], tasset_uvs, rotation=[0, 0, -2.5], pivot=[2.0, 14.0, 0.0]),
    ]
    rboot_cubes = [make_geo_cube_128([-4.0, 0.0, -2.0], [4.0, 6.0, 4.0], boot_uvs, inflate=0.50)]
    lboot_cubes = [make_geo_cube_128([0.0, 0.0, -2.0], [4.0, 6.0, 4.0], boot_uvs, inflate=0.50)]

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
        # Smooth layered right pauldron accent (no spikes!)
        pset(im, 3, 3, RAMP_STEEL[1])
        pset(im, 3, 4, RAMP_STEEL[2])
        if is_t2:
            pset(im, 3, 5, C_BLIGHT_HI)
            pset(im, 12, 6, C_BLIGHT_MID)
        # Crimson cross on triangular shawl
        pset(im, 7, 5, C_BLIGHT_CORE if is_t2 else C_BLIGHT_HI)
        pset(im, 8, 5, C_BLIGHT_CORE if is_t2 else C_BLIGHT_HI)
        pset(im, 7, 6, C_BLIGHT_HI)
        pset(im, 8, 6, C_BLIGHT_HI)
        pset(im, 6, 6, C_BLIGHT_MID)
        pset(im, 9, 6, C_BLIGHT_MID)
        pset(im, 7, 7, C_BLIGHT_MID)
        pset(im, 8, 7, C_BLIGHT_MID)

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
