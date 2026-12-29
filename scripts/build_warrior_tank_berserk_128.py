#!/usr/bin/env python3
"""
Builds 4 native 128x128 (uniform 2 px/unit) Late-game Warrior subclass armor sets:
  - Tank (Commander Dante / Sanguinary Guard):
      ironclad_bastion    (Late T1 — Antique Burnished-Gold NMM, screaming Death Mask,
                           winged ivory blood-drop aquila, 3D gorget/knees/toes/respirators,
                           golden crown crest, compact back jump-pack/reliquary)
      dreadnought_paragon (Late T2 — Commander Dante arched Iron Halo + 5 radiating sunburst
                           spikes, glowing solar blood-drop, asymmetric 2-tier pauldrons,
                           3D ankle power conduits)
  - Berserker (Fate/strange Fake Alcides / Avenger Alcides):
      bloodsand_champion  (Late T1 — Dark shroud with glowing fiery eyes, 3D hollow forged
                           steel chains, smooth muscular crimson torso + branching white
                           starburst tattoo, draped hakama sash with diamond clasp)
      crimson_paragon     (Late T2 — Flowing non-checkerboard golden Nemean Lion Pelt mantle
                           & diagonally ragged axis-aligned rear pelt cape, glowing pearl
                           starburst tattoo, double 3D hollow forged chains)

Epic Fight safe: 15 exact ISS/GeckoLib bones, ZERO rotated cubes in armorBody below Y=22.5,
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
# TANK PALETTES (Deep High-Contrast Antique Burnished Gold, Black Steel, Ivory, Crimson)
# ---------------------------------------------------------------------------
RAMP_ANTIQUE_GOLD = (
    (255, 248, 212, 255),  # razor specular highlight
    (232, 192, 86, 255),   # warm lit gold
    (178, 128, 34, 255),   # rich antique gold mid
    (108, 70, 16, 255),    # deep burnished bronze shadow
    (46, 28, 8, 255),      # dark umber recess AO
)
RAMP_BLACK_IRON = (
    (148, 158, 172, 255),
    (96, 104, 116, 255),
    (54, 59, 68, 255),
    (30, 33, 40, 255),
    (15, 17, 22, 255),
)
RAMP_IVORY = (
    (250, 246, 236, 255),
    (224, 216, 198, 255),
    (178, 168, 148, 255),
    (124, 115, 98, 255),
    (72, 66, 54, 255),
)
RAMP_CRIMSON = (
    (220, 56, 62, 255),
    (174, 30, 38, 255),
    (122, 18, 26, 255),
    (76, 10, 18, 255),
    (42, 6, 12, 255),
)
RAMP_LAUREL = (
    (96, 164, 104, 255),
    (64, 126, 74, 255),
    (40, 90, 50, 255),
    (26, 60, 34, 255),
    (16, 40, 22, 255),
)
C_SOLAR_CORE = (255, 252, 228, 255)
C_SOLAR_HI = (255, 214, 92, 255)
C_SOLAR_MID = (242, 148, 28, 255)
C_RIM_SOLAR_1 = (132, 92, 26, 255)
C_RIM_SOLAR_2 = (78, 52, 14, 255)

# ---------------------------------------------------------------------------
# BERSERKER PALETTES (Alcides Shroud, Crimson Skin, Forged Chain, Nemean Pelt)
# ---------------------------------------------------------------------------
RAMP_ALCIDES_SKIN = (
    (194, 66, 60, 255),
    (154, 42, 38, 255),
    (116, 28, 26, 255),
    (80, 18, 18, 255),
    (46, 9, 10, 255),
)
RAMP_ALCIDES_SHROUD = (
    (62, 60, 68, 255),
    (44, 42, 50, 255),
    (30, 28, 36, 255),
    (20, 19, 25, 255),
    (11, 10, 14, 255),
)
RAMP_ALCIDES_HAIR = (
    (46, 38, 35, 255),
    (33, 27, 25, 255),
    (22, 18, 17, 255),
    (14, 11, 11, 255),
    (8, 6, 6, 255),
)
RAMP_ALCIDES_PELT = (
    (246, 216, 118, 255),
    (212, 168, 62, 255),
    (164, 120, 34, 255),
    (112, 78, 20, 255),
    (62, 42, 10, 255),
)
RAMP_SILVER_CHAIN = (
    (234, 242, 250, 255),
    (184, 198, 214, 255),
    (122, 138, 156, 255),
    (70, 82, 98, 255),
    (34, 42, 54, 255),
)
C_ALCIDES_SCAR_CORE = (255, 250, 246, 255)
C_ALCIDES_SCAR_HI = (234, 212, 218, 255)
C_EMBER_CORE = (255, 242, 196, 255)
C_EMBER_HI = (255, 108, 42, 255)
C_EMBER_RED = (218, 36, 28, 255)
C_RIM_EMBER_1 = (128, 42, 22, 255)
C_RIM_EMBER_2 = (78, 24, 14, 255)


# ---------------------------------------------------------------------------
# SMOOTH GRADIENT SHADERS (NMM Gold, Crimson Muscle, Flowing Fur, Hollow Chains)
# ---------------------------------------------------------------------------
def _sample_ramp(ramp, t: float):
    t = max(0.0, min(1.0, t)) * (len(ramp) - 1)
    idx = min(len(ramp) - 2, int(t))
    frac = t - idx
    c0, c1 = ramp[idx], ramp[idx + 1]
    return tuple(int(c0[i] + (c1[i] - c0[i]) * frac) for i in range(4))


def gold_grad(t: float):
    return _sample_ramp(RAMP_ANTIQUE_GOLD, t)


def skin_grad(t: float):
    return _sample_ramp(RAMP_ALCIDES_SKIN, t)


def shade_forged_gold(sheet: TextureSheet128, rect, light_bias: float = 0.0, engraved: bool = True, rivets: bool = False):
    """Hand-forged baroque antique gold with subtle hammered patina, micro-scratches & dark bevels."""
    _, _, w, h = rect
    mx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = (rx - mx) / max(1.0, mx)
            # Base forged bronze-gold volume
            t = 0.24 + 0.36 * v + 0.30 * abs(u + 0.2) + light_bias
            # Deterministic hammered patina + fine directional micro-grain (kills smooth plastic look)
            h_hash = ((rx * 37 + ry * 17) ^ (rx * 13 - ry * 29)) & 15
            if h_hash in (0, 1):
                t += 0.13
            elif h_hash == 2:
                t -= 0.11
            elif h_hash == 15 and w >= 6 and (rx + ry) % 3 == 0:
                t -= 0.08  # faint brushed battle scratch
            if w >= 5 and h >= 5:
                if rx == w - 1 or ry == h - 1:
                    t = 0.92
                elif rx == 0 or ry == 0:
                    t = 0.10 if (rx == 0 and ry == 0) else 0.22
                elif engraved and w >= 8 and h >= 8 and (rx in (1, w - 2) or ry in (1, h - 2)):
                    t += 0.22  # recessed gothic groove
            sheet.set_px(rect, rx, ry, gold_grad(t))
    if rivets and w >= 8 and h >= 8:
        for cx, cy in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)):
            sheet.set_px(rect, cx, cy, RAMP_ANTIQUE_GOLD[0])
            if cy + 1 < h - 1:
                sheet.set_px(rect, cx, cy + 1, RAMP_ANTIQUE_GOLD[4])


def shade_hammered_plate(sheet: TextureSheet128, rect, ramp, diagonal_sheen: bool = True):
    """Hand-forged dark blackened-steel / obsidian plate with subtle patina & beveled seam."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if w >= 4 and h >= 4 and (rx == w - 1 or ry == h - 1):
                idx = 4
            elif w >= 4 and h >= 4 and (rx == 0 or ry == 0):
                idx = 1 if (rx + ry < (w + h) * 0.45) else 2
            else:
                d = (rx + ry) / max(1.0, (w + h - 2))
                idx = 1 if (diagonal_sheen and 0.24 <= d <= 0.40) else (3 if d > 0.68 else 2)
                pat = ((rx * 29 + ry * 11) ^ (rx * 7)) & 7
                if pat == 0 and idx < 4:
                    idx += 1
                elif pat == 7 and idx > 1:
                    idx -= 1
            sheet.set_px(rect, rx, ry, ramp[idx])


def paint_winged_drop_heraldry(sheet: TextureSheet128, rect, cx: int, cy: int, emissive: bool = False):
    """Crisp sculpted ivory-gold winged blood-drop emblem for pauldrons & heraldic plates."""
    # Mini sweeping wings
    for dx, dy, col in (
        (-3, -1, RAMP_IVORY[0]), (-2, -1, RAMP_IVORY[0]), (-2, 0, RAMP_IVORY[1]), (-1, 0, RAMP_IVORY[2]),
        (3, -1, RAMP_IVORY[0]), (2, -1, RAMP_IVORY[0]), (2, 0, RAMP_IVORY[1]), (1, 0, RAMP_IVORY[2]),
        (-3, 0, RAMP_ANTIQUE_GOLD[1]), (3, 0, RAMP_ANTIQUE_GOLD[1]),
    ):
        sheet.set_px(rect, cx + dx, cy + dy, col)
    # Center faceted crimson blood-drop
    sheet.set_px(rect, cx, cy - 1, RAMP_CRIMSON[0])
    sheet.set_px(rect, cx, cy, C_SOLAR_CORE if emissive else RAMP_CRIMSON[0], emissive=emissive)
    sheet.set_px(rect, cx, cy + 1, RAMP_CRIMSON[2])


def shade_flowing_pelt(sheet: TextureSheet128, rect, ramp, taper_bottom: bool = False):
    """Smooth flowing golden lion-mane fur/cloth (NO checkerboard!)."""
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            # Soft vertical wave locks with bright ridge highlights and dark troughs
            lock = (rx + (ry // 3)) % 5
            base = 0.16 + 0.42 * v
            if lock == 0:
                t = base + 0.28
            elif lock == 1:
                t = base + 0.08
            elif lock == 2:
                t = base - 0.16
            elif lock == 3:
                t = base - 0.06
            else:
                t = base + 0.14
            if ry == 0:
                t -= 0.18
            elif ry == h - 1:
                t += 0.24
            if taper_bottom and ry == h - 1 and (rx % 3 == 1):
                sheet.set_px(rect, rx, ry, C_TRANSPARENT)
            else:
                sheet.set_px(rect, rx, ry, _sample_ramp(ramp, t))


def paint_hollow_chain_strip(sheet: TextureSheet128, rect, horizontal: bool = True):
    """Crisp hollow oval interlocking steel chain links with transparent centers (native 2 px/unit)."""
    _, _, w, h = rect
    c = RAMP_SILVER_CHAIN
    if horizontal:
        for rx in range(w):
            m = rx % 4
            if h >= 3:
                if m == 0:
                    cols = (c[0], c[1], c[3])
                elif m == 1:
                    cols = (c[1], C_TRANSPARENT, c[4])
                elif m == 2:
                    cols = (c[2], c[3], c[4])
                else:
                    cols = (C_TRANSPARENT, c[0], C_TRANSPARENT)
                for ry, col in enumerate(cols[:h]):
                    sheet.set_px(rect, rx, ry, col)
            else:
                # Compact 2px-tall link strip
                if m == 0:
                    sheet.set_px(rect, rx, 0, c[0])
                    sheet.set_px(rect, rx, 1, c[3])
                elif m == 1:
                    sheet.set_px(rect, rx, 0, c[1])
                    sheet.set_px(rect, rx, 1, C_TRANSPARENT)
                elif m == 2:
                    sheet.set_px(rect, rx, 0, c[2])
                    sheet.set_px(rect, rx, 1, c[4])
                else:
                    sheet.set_px(rect, rx, 0, C_TRANSPARENT)
                    sheet.set_px(rect, rx, 1, c[1])
    else:
        for ry in range(h):
            m = ry % 4
            if m == 0:
                sheet.set_px(rect, 0, ry, c[0])
                if w >= 2:
                    sheet.set_px(rect, 1, ry, c[2])
            elif m == 1:
                sheet.set_px(rect, 0, ry, c[1])
                if w >= 2:
                    sheet.set_px(rect, 1, ry, C_TRANSPARENT)
            elif m == 2:
                sheet.set_px(rect, 0, ry, c[3])
                if w >= 2:
                    sheet.set_px(rect, 1, ry, c[4])
            else:
                sheet.set_px(rect, 0, ry, C_TRANSPARENT)
                if w >= 2:
                    sheet.set_px(rect, 1, ry, c[0])


def paint_blood_drop_gem(sheet: TextureSheet128, rect, cx: int, cy: int, emissive: bool = True):
    """Crisp faceted crimson blood-drop gem framed in burnished gold bezel."""
    sheet.set_px(rect, cx, cy - 2, RAMP_ANTIQUE_GOLD[0])
    sheet.set_px(rect, cx - 1, cy - 1, RAMP_ANTIQUE_GOLD[1])
    sheet.set_px(rect, cx + 1, cy - 1, RAMP_ANTIQUE_GOLD[2])
    sheet.set_px(rect, cx, cy - 1, RAMP_CRIMSON[0])
    sheet.set_px(rect, cx - 1, cy, RAMP_CRIMSON[0])
    sheet.set_px(rect, cx, cy, C_SOLAR_CORE if emissive else RAMP_CRIMSON[0], emissive=emissive)
    sheet.set_px(rect, cx + 1, cy, RAMP_CRIMSON[1])
    sheet.set_px(rect, cx - 1, cy + 1, RAMP_CRIMSON[2])
    sheet.set_px(rect, cx, cy + 1, C_SOLAR_HI if emissive else RAMP_CRIMSON[1], emissive=emissive)
    sheet.set_px(rect, cx + 1, cy + 1, RAMP_CRIMSON[3])
    sheet.set_px(rect, cx, cy + 2, RAMP_ANTIQUE_GOLD[4])
    if emissive:
        sheet.apply_rimlight(rect, [(cx, cy), (cx, cy + 1)], C_RIM_SOLAR_1, C_RIM_SOLAR_2, skip_cols=(RAMP_ANTIQUE_GOLD[0],))


def paint_laurel_band(sheet: TextureSheet128, rect, y0: int):
    """Soft overlapping dark-emerald laurel wreath with subtle muted gold berries (no white barcode)."""
    _, _, w, _ = rect
    for rx in range(w):
        leaf = rx % 5
        if leaf == 0:
            sheet.set_px(rect, rx, y0, RAMP_LAUREL[1])
            sheet.set_px(rect, rx, y0 + 1, RAMP_LAUREL[3])
        elif leaf == 1:
            sheet.set_px(rect, rx, y0, RAMP_LAUREL[2])
            sheet.set_px(rect, rx, y0 + 1, RAMP_LAUREL[4])
        elif leaf == 2:
            sheet.set_px(rect, rx, y0, RAMP_LAUREL[1])
            sheet.set_px(rect, rx, y0 + 1, RAMP_LAUREL[2])
        elif leaf == 3:
            sheet.set_px(rect, rx, y0, RAMP_ANTIQUE_GOLD[2])
            sheet.set_px(rect, rx, y0 + 1, RAMP_LAUREL[3])
        else:
            sheet.set_px(rect, rx, y0, RAMP_LAUREL[3])
            sheet.set_px(rect, rx, y0 + 1, RAMP_LAUREL[4])


# ===========================================================================
# 1. TANK (ironclad_bastion T1 / dreadnought_paragon T2)
#    Commander Dante / Sanguinary Guard — Antique Burnished Gold NMM & Screaming Death Mask
# ===========================================================================
def build_tank(is_t2: bool):
    sheet = TextureSheet128()

    # --- Head: Regal Greco-Roman Sculpted Golden Death Mask (16x16 native!) ---
    helm_uvs = sheet.alloc_symmetric_box(16, 16, 16, share_caps=False, share_sides=True, share_back=False)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)

    hu = helm_uvs["up"]
    shade_forged_gold(sheet, hu, light_bias=-0.04, engraved=True, rivets=True)
    for ry in range(1, 15):
        sheet.set_px(hu, 7, ry, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(hu, 8, ry, RAMP_ANTIQUE_GOLD[2])
        sheet.set_px(hu, 4, ry, RAMP_ANTIQUE_GOLD[4])
        sheet.set_px(hu, 11, ry, RAMP_ANTIQUE_GOLD[4])
    for ry in range(2, 12):
        sheet.set_px(hu, 1, ry, RAMP_LAUREL[0 if ry % 2 == 0 else 2])
        sheet.set_px(hu, 14, ry, RAMP_LAUREL[0 if ry % 2 == 0 else 2])

    he = helm_uvs["east"]
    shade_forged_gold(sheet, he, light_bias=0.04, engraved=True, rivets=False)
    paint_laurel_band(sheet, he, 1)
    sheet.hline(he, 3, RAMP_ANTIQUE_GOLD[0], 1, 15)
    sheet.hline(he, 4, RAMP_ANTIQUE_GOLD[4], 1, 15)
    # Sculpted circular ear-vox pod with fine gold bezel
    sheet.fill_rect(he, 6, 7, 10, 11, RAMP_ANTIQUE_GOLD[1])
    sheet.fill_rect(he, 7, 8, 9, 10, RAMP_BLACK_IRON[4])
    sheet.set_px(he, 7, 8, RAMP_BLACK_IRON[1])
    sheet.hline(he, 12, RAMP_CRIMSON[3], 2, 14)
    sheet.paint_beveled_trim(he, RAMP_BLACK_IRON, horizontal=True, pos=14, thickness=2, dark_ends=False)

    hs = helm_uvs["south"]
    shade_forged_gold(sheet, hs, light_bias=0.08, engraved=True, rivets=True)
    paint_laurel_band(sheet, hs, 1)
    sheet.fill_rect(hs, 6, 0, 10, 3, RAMP_CRIMSON[2])
    sheet.vline(hs, 7, RAMP_ANTIQUE_GOLD[0], 4, 13)
    sheet.vline(hs, 8, RAMP_ANTIQUE_GOLD[4], 4, 13)
    for vy in (6, 8, 10):
        sheet.hline(hs, vy, RAMP_BLACK_IRON[4], 3, 6)
        sheet.hline(hs, vy, RAMP_BLACK_IRON[4], 10, 13)
    sheet.paint_beveled_trim(hs, RAMP_BLACK_IRON, horizontal=True, pos=14, thickness=2, dark_ends=False)

    # Tragic horror / death-agony Death Mask of Sanguinius (raised inner brows, haunted wide eyes, silent gasp!)
    hn = helm_uvs["north"]
    for ry in range(16):
        v = ry / 15.0
        for rx in range(16):
            cx = abs(rx - 7.5)
            # Subtle warm forged-gold dome + gaunt sunken cheeks below cheekbones
            t = 0.20 + 0.34 * ((cx / 7.5) ** 1.65) + 0.24 * v
            if 2 <= ry <= 4 and cx <= 4.0:
                t -= 0.14  # forehead highlight
            elif 8 <= ry <= 9 and 2.5 <= cx <= 5.0:
                t -= 0.18  # high sculpted cheekbones
            elif 10 <= ry <= 13 and 2.8 <= cx <= 5.4:
                t += 0.28  # gaunt sunken hollows beneath cheekbones
            elif 12 <= ry <= 14 and cx >= 5.5:
                t += 0.22  # soft rounded jaw taper
            h_hash = ((rx * 31 + ry * 19) ^ (rx * 11)) & 15
            if h_hash == 0:
                t += 0.08
            elif h_hash == 1:
                t -= 0.06
            sheet.set_px(hn, rx, ry, gold_grad(t))

    # Temple-only laurel framing (leaves center forehead x=5..10 pure sculpted gold!)
    for lx, ly, col in (
        (0, 0, RAMP_LAUREL[2]), (1, 0, RAMP_LAUREL[1]), (2, 0, RAMP_LAUREL[2]), (3, 0, RAMP_ANTIQUE_GOLD[2]), (4, 0, RAMP_LAUREL[3]),
        (0, 1, RAMP_LAUREL[3]), (1, 1, RAMP_LAUREL[2]), (2, 1, RAMP_LAUREL[3]), (3, 1, RAMP_LAUREL[4]),
        (0, 2, RAMP_LAUREL[4]), (1, 2, RAMP_LAUREL[3]),
        (15, 0, RAMP_LAUREL[2]), (14, 0, RAMP_LAUREL[1]), (13, 0, RAMP_LAUREL[2]), (12, 0, RAMP_ANTIQUE_GOLD[2]), (11, 0, RAMP_LAUREL[3]),
        (15, 1, RAMP_LAUREL[3]), (14, 1, RAMP_LAUREL[2]), (13, 1, RAMP_LAUREL[3]), (12, 1, RAMP_LAUREL[4]),
        (15, 2, RAMP_LAUREL[4]), (14, 2, RAMP_LAUREL[3]),
    ):
        sheet.set_px(hn, lx, ly, col)

    # Cohesive faceted blood-ruby forehead crystal (no stray yellow/white pixels)
    sheet.set_px(hn, 7, 0, RAMP_ANTIQUE_GOLD[1])
    sheet.set_px(hn, 8, 0, RAMP_ANTIQUE_GOLD[2])
    sheet.set_px(hn, 7, 1, (255, 168, 174, 255))
    sheet.set_px(hn, 8, 1, RAMP_CRIMSON[0])
    sheet.set_px(hn, 6, 2, RAMP_CRIMSON[0])
    sheet.set_px(hn, 7, 2, (255, 96, 104, 255), emissive=is_t2)
    sheet.set_px(hn, 8, 2, RAMP_CRIMSON[1])
    sheet.set_px(hn, 9, 2, RAMP_CRIMSON[2])
    sheet.set_px(hn, 6, 3, RAMP_CRIMSON[2])
    sheet.set_px(hn, 7, 3, RAMP_CRIMSON[0], emissive=is_t2)
    sheet.set_px(hn, 8, 3, RAMP_CRIMSON[2])
    sheet.set_px(hn, 9, 3, RAMP_CRIMSON[3])
    sheet.set_px(hn, 7, 4, RAMP_CRIMSON[3])
    sheet.set_px(hn, 8, 4, RAMP_CRIMSON[4])

    # Subtle tragic / \ brows (muted warm gold, soft inner underside)
    for bx, by in ((1, 6), (2, 5), (3, 5), (4, 4), (5, 4), (10, 4), (11, 4), (12, 5), (13, 5), (14, 6)):
        sheet.set_px(hn, bx, by, RAMP_ANTIQUE_GOLD[1])
        if bx in (4, 5, 10, 11):
            sheet.set_px(hn, bx, by + 1, RAMP_ANTIQUE_GOLD[3])

    # Slightly larger 5x3 rounded almond hollow obsidian-black eye openings
    C_EYE_VOID = (14, 10, 12, 255)
    for ex, ey in (
        (3, 6), (4, 6), (5, 6), (2, 7), (3, 7), (4, 7), (5, 7), (6, 7), (2, 8), (3, 8), (4, 8), (5, 8),
        (10, 6), (11, 6), (12, 6), (9, 7), (10, 7), (11, 7), (12, 7), (13, 7), (10, 8), (11, 8), (12, 8), (13, 8),
    ):
        sheet.set_px(hn, ex, ey, C_EYE_VOID)
    C_EYE_CORE = (250, 56, 60, 255) if is_t2 else (195, 30, 38, 255)
    C_EYE_HALO = (176, 22, 32, 255) if is_t2 else (132, 16, 24, 255)
    for ex, ey in ((4, 7), (11, 7)):
        sheet.set_px(hn, ex, ey, C_EYE_CORE, emissive=True)
    for ex, ey in ((3, 7), (5, 7), (4, 8), (10, 7), (12, 7), (11, 8)):
        sheet.set_px(hn, ex, ey, C_EYE_HALO, emissive=is_t2)

    # Rounded oval tragic mouth (soft warm upper lip + bronze corner bevels)
    sheet.hline(hn, 10, RAMP_ANTIQUE_GOLD[1], 6, 10)
    sheet.fill_rect(hn, 6, 11, 10, 14, (14, 9, 9, 255))
    sheet.fill_rect(hn, 5, 12, 11, 13, (14, 9, 9, 255))
    for cx, cy in ((5, 11), (10, 11), (5, 13), (10, 13)):
        sheet.set_px(hn, cx, cy, RAMP_ANTIQUE_GOLD[3])
    sheet.hline(hn, 14, RAMP_ANTIQUE_GOLD[2], 6, 10)
    sheet.hline(hn, 15, RAMP_BLACK_IRON[4], 3, 13)

    # 3D Adrenal Respirator Tubes on lower jaw cheeks
    resp_uvs = sheet.alloc_symmetric_box(2, 4, 4, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_hammered_plate(sheet, resp_uvs[f], RAMP_BLACK_IRON, diagonal_sheen=False)
    sheet.hline(resp_uvs["east"], 1, RAMP_BLACK_IRON[1])
    sheet.hline(resp_uvs["east"], 3, RAMP_BLACK_IRON[4])

    head_cubes = [
        make_geo_cube_128([-4.0, 24.0, -4.0], [8.0, 8.0, 8.0], helm_uvs, inflate=0.52),
        make_geo_cube_128([-4.95, 24.1, -3.5], [1.0, 2.2, 2.2], resp_uvs),
        make_geo_cube_128([3.95, 24.1, -3.5], [1.0, 2.2, 2.2], resp_uvs),
    ]
    if not is_t2:
        crest_uvs = sheet.alloc_symmetric_box(4, 4, 14, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            shade_forged_gold(sheet, crest_uvs[f], engraved=False)
        sheet.hline(crest_uvs["east"], 2, RAMP_CRIMSON[1])
        sheet.paint_beveled_trim(crest_uvs["up"], RAMP_IVORY, horizontal=False, pos=1, thickness=2)
        head_cubes.append(make_geo_cube_128([-1.0, 32.3, -3.5], [2.0, 2.2, 7.0], crest_uvs))
    else:
        # T2 Commander Dante's Arched Iron Halo (forged antique gold + inner glowing solar runes)
        halo_post_uvs = sheet.alloc_symmetric_box(2, 6, 2, share_caps=True, share_sides=True, share_back=True)
        halo_bar_uvs = sheet.alloc_symmetric_box(16, 2, 2, share_caps=True, share_sides=True, share_back=True)
        halo_sp_s_uvs = sheet.alloc_symmetric_box(2, 3, 2, share_caps=True, share_sides=True, share_back=True)
        halo_sp_m_uvs = sheet.alloc_symmetric_box(2, 4, 2, share_caps=True, share_sides=True, share_back=True)
        halo_sp_l_uvs = sheet.alloc_symmetric_box(2, 5, 2, share_caps=True, share_sides=True, share_back=True)
        for uv_set in (halo_post_uvs, halo_bar_uvs, halo_sp_s_uvs, halo_sp_m_uvs, halo_sp_l_uvs):
            for f in ("up", "north", "east"):
                shade_forged_gold(sheet, uv_set[f], light_bias=-0.06, engraved=False)
        # Fine glowing inner solar runes instead of blocky white tips
        for rx in (3, 7, 8, 12):
            sheet.set_px(halo_bar_uvs["north"], rx, 0, C_SOLAR_HI, emissive=True)
        for sp in (halo_sp_s_uvs, halo_sp_m_uvs, halo_sp_l_uvs):
            sheet.set_px(sp["north"], 0, 1, C_SOLAR_HI, emissive=True)
            sheet.set_px(sp["north"], 1, 0, C_SOLAR_CORE, emissive=True)
        head_cubes.extend([
            make_geo_cube_128([-4.9, 30.2, 1.2], [1.0, 3.0, 1.0], halo_post_uvs),
            make_geo_cube_128([3.9, 30.2, 1.2], [1.0, 3.0, 1.0], halo_post_uvs),
            make_geo_cube_128([-4.0, 33.1, 1.2], [8.0, 1.1, 1.0], halo_bar_uvs),
            make_geo_cube_128([-5.5, 32.5, 1.2], [1.1, 1.6, 1.0], halo_sp_s_uvs),
            make_geo_cube_128([-3.2, 34.1, 1.2], [1.1, 2.0, 1.0], halo_sp_m_uvs),
            make_geo_cube_128([-0.6, 34.1, 1.2], [1.2, 2.5, 1.0], halo_sp_l_uvs),
            make_geo_cube_128([2.1, 34.1, 1.2], [1.1, 2.0, 1.0], halo_sp_m_uvs),
            make_geo_cube_128([4.4, 32.5, 1.2], [1.1, 1.6, 1.0], halo_sp_s_uvs),
        ])

    # --- Body: Hand-Forged Baroque Antique Gold Cuirass + Winged Aquila + Purity Seal ---
    body_uvs = sheet.alloc_symmetric_box(16, 24, 8, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(body_uvs["up"], RAMP_ANTIQUE_GOLD[4])
    for f in ("south", "east"):
        shade_forged_gold(sheet, body_uvs[f], engraved=True, rivets=(f == "south"))

    fn = body_uvs["north"]
    for ry in range(24):
        for rx in range(16):
            cx = abs(rx - 7.5)
            nx = cx / 7.5
            base = 0.28 + 0.34 * (nx ** 1.5) + 0.015 * ry
            if 2 <= ry <= 8:
                pdx = (cx - 3.6) / 3.4
                pdy = (ry - 4.5) / 2.6
                dome = max(0.0, 1.0 - (pdx * pdx + pdy * pdy))
                base -= 0.32 * dome
                if ry == 8 and cx < 6.4:
                    base += 0.32
            elif 9 <= ry <= 16:
                if cx <= 4.5:
                    adx = (cx - 2.2) / 1.9
                    row = (ry - 9) % 2.6
                    ady = abs(row - 0.9) / 1.15
                    dome = max(0.0, 1.0 - (adx * adx + ady * ady * 0.7))
                    base -= 0.24 * dome
                    if ry in (11, 14):
                        base += 0.28
                else:
                    base += 0.18
            if cx < 0.75 and 2 <= ry <= 16:
                base += 0.34
            # Hammered patina & micro-scratches on cuirass
            h_hash = ((rx * 37 + ry * 17) ^ (rx * 13 - ry * 29)) & 15
            if h_hash in (0, 1):
                base += 0.11
            elif h_hash == 2:
                base -= 0.09
            sheet.set_px(fn, rx, ry, gold_grad(base))
    # Corner cuirass rivets & fine engraved side borders
    for cx, cy in ((1, 2), (14, 2), (1, 15), (14, 15)):
        sheet.set_px(fn, cx, cy, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(fn, cx, cy + 1, RAMP_ANTIQUE_GOLD[4])
    sheet.vline(fn, 0, RAMP_ANTIQUE_GOLD[4], 1, 17)
    sheet.vline(fn, 15, RAMP_ANTIQUE_GOLD[4], 1, 17)

    # Sweeping Winged Ivory Blood-Drop Aquila across chest
    wing_pts = (
        (1, 3), (2, 3), (3, 3), (4, 4), (5, 4), (6, 5),
        (1, 4), (2, 4), (3, 4), (4, 5), (5, 5),
        (2, 5), (3, 5), (4, 6), (5, 6),
        (3, 6), (4, 7),
    )
    for wx, wy in wing_pts:
        col = RAMP_IVORY[0] if wy <= 4 else (RAMP_IVORY[1] if wy == 5 else RAMP_IVORY[2])
        sheet.set_px(fn, wx, wy, col)
        sheet.set_px(fn, 15 - wx, wy, col)
        if wy + 1 < 9:
            sheet.set_px(fn, wx, wy + 1, RAMP_ANTIQUE_GOLD[4])
            sheet.set_px(fn, 15 - wx, wy + 1, RAMP_ANTIQUE_GOLD[4])
    paint_blood_drop_gem(sheet, fn, 7, 6, emissive=is_t2)

    # Crimson purity seal hanging on right lower ribs
    sheet.set_px(fn, 12, 12, RAMP_CRIMSON[0])
    sheet.set_px(fn, 12, 13, RAMP_CRIMSON[2])
    sheet.set_px(fn, 12, 14, RAMP_IVORY[1])
    sheet.set_px(fn, 12, 15, RAMP_IVORY[2])

    # Ornate heavy belt with gold link plates
    sheet.fill_rect(fn, 0, 17, 16, 20, RAMP_BLACK_IRON[3])
    sheet.paint_beveled_trim(fn, RAMP_ANTIQUE_GOLD, horizontal=True, pos=17, thickness=1)
    sheet.paint_beveled_trim(fn, RAMP_ANTIQUE_GOLD, horizontal=True, pos=19, thickness=1)
    for bx in (2, 4, 11, 13):
        sheet.set_px(fn, bx, 18, RAMP_ANTIQUE_GOLD[1])
    # Crimson-ivory tabard peaking neatly below belt
    sheet.fill_rect(fn, 5, 20, 11, 24, RAMP_IVORY[1])
    sheet.vline(fn, 5, RAMP_ANTIQUE_GOLD[2], 20, 24)
    sheet.vline(fn, 10, RAMP_ANTIQUE_GOLD[3], 20, 24)
    sheet.vline(fn, 7, RAMP_CRIMSON[1], 20, 24)
    sheet.vline(fn, 8, RAMP_CRIMSON[2], 20, 24)

    fs = body_uvs["south"]
    sheet.vline(fs, 7, RAMP_ANTIQUE_GOLD[0], 2, 17)
    sheet.vline(fs, 8, RAMP_ANTIQUE_GOLD[4], 2, 17)
    sheet.fill_rect(fs, 0, 17, 16, 20, RAMP_BLACK_IRON[3])
    sheet.paint_beveled_trim(fs, RAMP_ANTIQUE_GOLD, horizontal=True, pos=17, thickness=1)

    # 3D High Gorget Collar (open front so Death Mask chin is visible!)
    gorget_fb = sheet.alloc_rect(18, 4)
    gorget_side = sheet.alloc_rect(10, 4)
    gorget_cap = sheet.alloc_rect(18, 10)
    gorget_north = sheet.alloc_rect(18, 4)
    sheet.fill_face(gorget_north, C_TRANSPARENT)
    for r in (gorget_fb, gorget_side):
        shade_forged_gold(sheet, r, engraved=False)
        sheet.paint_beveled_trim(r, RAMP_ANTIQUE_GOLD, horizontal=True, pos=0, thickness=1)
    sheet.fill_face(gorget_cap, RAMP_BLACK_IRON[4])
    collar_uvs = {"up": gorget_cap, "down": gorget_cap, "north": gorget_north, "south": gorget_fb, "east": gorget_side, "west": gorget_side}

    # 3D Winged Belt Buckle
    buckle_uvs = sheet.alloc_symmetric_box(6, 4, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "east", "north"):
        shade_forged_gold(sheet, buckle_uvs[f], light_bias=-0.08, engraved=False)
    sheet.set_px(buckle_uvs["north"], 1, 1, RAMP_IVORY[0])
    sheet.set_px(buckle_uvs["north"], 4, 1, RAMP_IVORY[0])
    sheet.set_px(buckle_uvs["north"], 2, 1, C_SOLAR_CORE if is_t2 else RAMP_CRIMSON[0], emissive=is_t2)
    sheet.set_px(buckle_uvs["north"], 3, 1, RAMP_CRIMSON[1])

    # Compact 1-cube axis-aligned back jump-pack / reliquary (rotation=None — Epic Fight safe!)
    pack_uvs = sheet.alloc_symmetric_box(12, 14, 4, share_caps=True, share_sides=True, share_back=False)
    for f in ("north", "east", "up"):
        shade_hammered_plate(sheet, pack_uvs[f], RAMP_BLACK_IRON)
    sheet.paint_beveled_trim(pack_uvs["up"], RAMP_ANTIQUE_GOLD, horizontal=True, pos=0, thickness=1)
    ps = pack_uvs["south"]
    shade_hammered_plate(sheet, ps, RAMP_BLACK_IRON)
    sheet.border_rect(ps, RAMP_ANTIQUE_GOLD[2])
    sheet.fill_rect(ps, 3, 3, 9, 11, RAMP_ANTIQUE_GOLD[2])
    sheet.fill_rect(ps, 4, 4, 8, 10, RAMP_BLACK_IRON[4])
    paint_blood_drop_gem(sheet, ps, 5, 7, emissive=True)
    if is_t2:
        for vy in (4, 6, 8, 10):
            sheet.set_px(ps, 1, vy, C_SOLAR_HI, emissive=True)
            sheet.set_px(ps, 10, vy, C_SOLAR_HI, emissive=True)

    body_cubes = [
        make_geo_cube_128([-4.0, 12.0, -2.0], [8.0, 12.0, 4.0], body_uvs, inflate=0.45),
        make_geo_cube_128([-4.6, 22.8, -2.6], [9.2, 2.0, 5.2], collar_uvs),
        make_geo_cube_128([-1.6, 11.75, -2.85], [3.2, 1.9, 0.55], buckle_uvs),
        make_geo_cube_128([-3.0, 15.0, 2.25], [6.0, 7.0, 1.8], pack_uvs),
    ]

    waist_uvs = sheet.alloc_symmetric_box(16, 8, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    for f in ("north", "east"):
        sheet.shade_cloth_panel(waist_uvs[f], RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(waist_uvs[f], RAMP_ANTIQUE_GOLD, horizontal=True, pos=0, thickness=1)
        sheet.hline(waist_uvs[f], 7, RAMP_ANTIQUE_GOLD[2])
    leg_torso_cubes = [
        make_geo_cube_128([-4.0, 11.5, -2.0], [8.0, 4.0, 4.0], waist_uvs, inflate=0.34),
    ]

    # --- Arms: Forged Articulated Vambraces + Baroque Gothic Pauldrons + Detailed T2 Flanges ---
    arm_uvs = sheet.alloc_symmetric_box(8, 24, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], RAMP_BLACK_IRON[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_forged_gold(sheet, r, engraved=True, rivets=False)
        # Articulated blackened-steel elbow ribbing
        sheet.fill_rect(r, 0, 8, 8, 12, RAMP_BLACK_IRON[3])
        sheet.hline(r, 9, RAMP_BLACK_IRON[1], 1, 7)
        sheet.hline(r, 11, RAMP_BLACK_IRON[4])
        # Overlapping forged forearm vambrace (NO flat white rubber wristbands!)
        sheet.paint_beveled_trim(r, RAMP_ANTIQUE_GOLD, horizontal=True, pos=12, thickness=1)
        sheet.hline(r, 15, RAMP_ANTIQUE_GOLD[4])
        sheet.set_px(r, 1, 14, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(r, 6, 14, RAMP_ANTIQUE_GOLD[0])
        # Small crimson-gold cuff trim & blackened armored gauntlet
        sheet.hline(r, 17, RAMP_CRIMSON[2], 1, 7)
        sheet.paint_beveled_trim(r, RAMP_ANTIQUE_GOLD, horizontal=True, pos=18, thickness=1)
        shade_hammered_plate(sheet, (r[0], r[1] + 19, 8, 5), RAMP_BLACK_IRON, diagonal_sheen=False)
        sheet.hline(r, 20, RAMP_ANTIQUE_GOLD[1], 1, 7)
        sheet.set_px(r, 2, 22, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(r, 5, 22, RAMP_ANTIQUE_GOLD[0])

    # Clean Majestic Forged-Gold Pauldrons (uncluttered Dante dome + side blood-drop recess)
    paul_uvs = sheet.alloc_symmetric_box(11, 8, 11, share_caps=True, share_sides=True, share_back=True)
    pu = paul_uvs["up"]
    shade_forged_gold(sheet, pu, light_bias=-0.04, engraved=True, rivets=False)
    sheet.fill_rect(pu, 3, 3, 8, 8, RAMP_CRIMSON[2])
    sheet.border_rect((pu[0] + 3, pu[1] + 3, 5, 5), RAMP_ANTIQUE_GOLD[4])

    pn = paul_uvs["north"]
    shade_forged_gold(sheet, pn, light_bias=-0.02, engraved=True, rivets=False)
    sheet.border_rect((pn[0] + 1, pn[1] + 1, 9, 5), RAMP_ANTIQUE_GOLD[4])
    sheet.set_px(pn, 2, 2, RAMP_ANTIQUE_GOLD[0])
    sheet.set_px(pn, 8, 2, RAMP_ANTIQUE_GOLD[0])
    sheet.hline(pn, 6, RAMP_CRIMSON[2], 1, 10)
    sheet.hline(pn, 7, RAMP_ANTIQUE_GOLD[4], 0, 11)

    pe = paul_uvs["east"]
    shade_forged_gold(sheet, pe, light_bias=0.0, engraved=True, rivets=False)
    sheet.fill_rect(pe, 3, 2, 8, 6, RAMP_BLACK_IRON[4])
    sheet.border_rect((pe[0] + 2, pe[1] + 1, 7, 5), RAMP_ANTIQUE_GOLD[4])
    # Bold simple crimson blood-drop emblem on outer side
    sheet.set_px(pe, 5, 2, RAMP_CRIMSON[0])
    sheet.set_px(pe, 4, 3, RAMP_CRIMSON[1])
    sheet.set_px(pe, 5, 3, C_SOLAR_CORE if is_t2 else RAMP_CRIMSON[0], emissive=is_t2)
    sheet.set_px(pe, 6, 3, RAMP_CRIMSON[2])
    sheet.set_px(pe, 5, 4, C_SOLAR_HI if is_t2 else RAMP_CRIMSON[1], emissive=is_t2)
    sheet.hline(pe, 6, RAMP_CRIMSON[2], 1, 10)
    sheet.hline(pe, 7, RAMP_ANTIQUE_GOLD[4], 0, 11)

    rarm_cubes = [
        make_geo_cube_128([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.32),
        make_geo_cube_128([-8.6, 20.5, -2.6], [5.2, 4.2, 5.2], paul_uvs, inflate=0.22),
    ]
    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.32),
        make_geo_cube_128([3.4, 20.5, -2.6], [5.2, 4.2, 5.2], paul_uvs, inflate=0.22),
    ]
    if is_t2:
        # Clean forged gold-rimmed asymmetric Dante pauldron flanges (no noisy double borders)
        fl_r = sheet.alloc_symmetric_box(10, 4, 10, share_caps=True, share_sides=True, share_back=True)
        shade_hammered_plate(sheet, fl_r["up"], RAMP_CRIMSON, diagonal_sheen=True)
        sheet.border_rect(fl_r["up"], RAMP_ANTIQUE_GOLD[1])
        sheet.set_px(fl_r["up"], 4, 4, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(fl_r["up"], 5, 5, RAMP_ANTIQUE_GOLD[2])
        for f in ("north", "east"):
            shade_hammered_plate(sheet, fl_r[f], RAMP_CRIMSON, diagonal_sheen=False)
            sheet.border_rect(fl_r[f], RAMP_ANTIQUE_GOLD[1])
            sheet.set_px(fl_r[f], 4, 1, RAMP_ANTIQUE_GOLD[0])
            sheet.set_px(fl_r[f], 5, 1, RAMP_ANTIQUE_GOLD[2])

        fl_l = sheet.alloc_symmetric_box(10, 4, 10, share_caps=True, share_sides=True, share_back=True)
        shade_hammered_plate(sheet, fl_l["up"], RAMP_IVORY, diagonal_sheen=True)
        sheet.border_rect(fl_l["up"], RAMP_ANTIQUE_GOLD[1])
        sheet.set_px(fl_l["up"], 4, 4, RAMP_ANTIQUE_GOLD[0])
        sheet.set_px(fl_l["up"], 5, 5, RAMP_ANTIQUE_GOLD[2])
        for f in ("north", "east"):
            shade_hammered_plate(sheet, fl_l[f], RAMP_IVORY, diagonal_sheen=False)
            sheet.border_rect(fl_l[f], RAMP_ANTIQUE_GOLD[1])
            sheet.set_px(fl_l[f], 4, 1, RAMP_ANTIQUE_GOLD[0])
            sheet.set_px(fl_l[f], 5, 1, RAMP_ANTIQUE_GOLD[2])
        rarm_cubes.append(make_geo_cube_128([-9.1, 23.0, -2.5], [4.9, 2.0, 5.0], fl_r))
        larm_cubes.append(make_geo_cube_128([4.2, 23.0, -2.5], [4.9, 2.0, 5.0], fl_l))

    # --- Legs & Boots: Forged Baroque Gold Greaves + Scrollwork Kneeguards + Riveted Sabatons ---
    leg_uvs = sheet.alloc_symmetric_box(8, 20, 8, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], RAMP_BLACK_IRON[4])
    for f in ("north", "east", "south"):
        r = leg_uvs[f]
        shade_forged_gold(sheet, r, engraved=True, rivets=False)
        # Overlapping thigh plate seam & gothic shin trim
        sheet.hline(r, 4, RAMP_ANTIQUE_GOLD[4], 1, 7)
        sheet.fill_rect(r, 0, 8, 8, 12, RAMP_BLACK_IRON[3])
        sheet.hline(r, 9, RAMP_BLACK_IRON[1], 1, 7)
        sheet.hline(r, 15, RAMP_BLACK_IRON[4])
        if f == "north":
            sheet.vline(r, 3, RAMP_ANTIQUE_GOLD[0], 13, 19)
            sheet.vline(r, 4, RAMP_ANTIQUE_GOLD[4], 13, 19)

    # 3D forged kneeguards with gold scrollwork around blood-drop gem
    knee_uvs = sheet.alloc_symmetric_box(7, 5, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "east", "north"):
        shade_forged_gold(sheet, knee_uvs[f], light_bias=-0.06, engraved=False)
    kn = knee_uvs["north"]
    sheet.border_rect(kn, RAMP_ANTIQUE_GOLD[4])
    sheet.hline(kn, 0, RAMP_ANTIQUE_GOLD[0], 1, 6)
    sheet.set_px(kn, 1, 2, RAMP_ANTIQUE_GOLD[0])
    sheet.set_px(kn, 5, 2, RAMP_ANTIQUE_GOLD[0])
    sheet.set_px(kn, 3, 1, RAMP_CRIMSON[0])
    sheet.set_px(kn, 3, 2, C_SOLAR_CORE if is_t2 else RAMP_CRIMSON[1], emissive=is_t2)
    sheet.set_px(kn, 3, 3, RAMP_CRIMSON[2])

    boot_uvs = sheet.alloc_symmetric_box(8, 10, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], RAMP_ANTIQUE_GOLD[3])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_forged_gold(sheet, r, engraved=False, rivets=True)
        sheet.paint_beveled_trim(r, RAMP_BLACK_IRON, horizontal=True, pos=0, thickness=2)
        sheet.hline(r, 2, RAMP_CRIMSON[2], 1, 7)
        sheet.fill_rect(r, 0, 8, 8, 10, RAMP_BLACK_IRON[4])

    # 3D riveted armored toe plates
    toe_uvs = sheet.alloc_symmetric_box(8, 4, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "east", "north"):
        shade_forged_gold(sheet, toe_uvs[f], light_bias=-0.05, engraved=False)
    sheet.hline(toe_uvs["north"], 0, RAMP_ANTIQUE_GOLD[0], 1, 7)
    sheet.set_px(toe_uvs["north"], 1, 1, RAMP_ANTIQUE_GOLD[0])
    sheet.set_px(toe_uvs["north"], 6, 1, RAMP_ANTIQUE_GOLD[0])
    sheet.hline(toe_uvs["north"], 3, RAMP_BLACK_IRON[4])

    rleg_cubes = [
        make_geo_cube_128([-4.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.28),
        make_geo_cube_128([-3.7, 6.0, -2.85], [3.4, 2.6, 0.75], knee_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([0.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.28),
        make_geo_cube_128([0.3, 6.0, -2.85], [3.4, 2.6, 0.75], knee_uvs),
    ]
    rboot_cubes = [
        make_geo_cube_128([-4.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.48),
        make_geo_cube_128([-3.9, 0.0, -3.15], [3.8, 2.2, 0.65], toe_uvs),
    ]
    lboot_cubes = [
        make_geo_cube_128([0.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.48),
        make_geo_cube_128([0.1, 0.0, -3.15], [3.8, 2.2, 0.65], toe_uvs),
    ]
    if is_t2:
        cond_uvs = sheet.alloc_symmetric_box(2, 5, 4, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            sheet.fill_face(cond_uvs[f], RAMP_ANTIQUE_GOLD[4])
        sheet.set_px(cond_uvs["east"], 1, 2, C_SOLAR_HI, emissive=True)
        sheet.set_px(cond_uvs["east"], 2, 2, C_SOLAR_CORE, emissive=True)
        rboot_cubes.append(make_geo_cube_128([-5.1, 1.0, -1.0], [1.0, 2.5, 2.0], cond_uvs))
        lboot_cubes.append(make_geo_cube_128([4.1, 1.0, -1.0], [1.0, 2.5, 2.0], cond_uvs))

    return make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    ), sheet


# ===========================================================================
# 2. BERSERKER (bloodsand_champion T1 / crimson_paragon T2)
#    Fate/strange Fake Alcides — Muscular Crimson Torso, Branching Starburst Tattoo,
#    3D Hollow Forged Steel Chains, Flowing Non-Checkerboard Nemean Lion Pelt
# ===========================================================================
def build_berserker(is_t2: bool):
    sheet = TextureSheet128()

    # --- Head: Dark Shroud (16x16 native!) + Flowing Hair + 3D Hollow Interlocking Chains ---
    helm_uvs = sheet.alloc_symmetric_box(16, 16, 16, share_caps=False, share_sides=True, share_back=False)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)

    hu = helm_uvs["up"]
    sheet.shade_cloth_panel(hu, RAMP_ALCIDES_SHROUD, folds=True, ao_top=True, ao_bottom=True)
    sheet.vline(hu, 7, RAMP_ALCIDES_SHROUD[4], 1, 15)
    sheet.vline(hu, 8, RAMP_ALCIDES_SHROUD[4], 1, 15)

    hs = helm_uvs["south"]
    sheet.shade_cloth_panel(hs, RAMP_ALCIDES_HAIR, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_rect(hs, 0, 0, 16, 5, RAMP_ALCIDES_SHROUD[2])
    sheet.paint_beveled_trim(hs, RAMP_ALCIDES_PELT, horizontal=True, pos=5, thickness=1, dark_ends=False)
    for rx in (2, 5, 8, 11, 13):
        sheet.vline(hs, rx, RAMP_ALCIDES_HAIR[0], 7, 16)

    he = helm_uvs["east"]
    sheet.shade_cloth_panel(he, RAMP_ALCIDES_HAIR, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_rect(he, 0, 0, 8, 16, RAMP_ALCIDES_SHROUD[2])
    sheet.fill_rect(he, 0, 0, 16, 5, RAMP_ALCIDES_SHROUD[2])
    sheet.paint_beveled_trim(he, RAMP_ALCIDES_PELT, horizontal=True, pos=14, start=0, end=8, thickness=1, dark_ends=False)

    hn = helm_uvs["north"]
    sheet.shade_cloth_panel(hn, RAMP_ALCIDES_SHROUD, folds=True, ao_top=True, ao_bottom=True)
    # Razor-narrow darkened eye slit with piercing fiery glow
    sheet.fill_rect(hn, 2, 6, 14, 9, (10, 6, 8, 255))
    em_eyes = []
    for ex, ey, col in (
        (4, 7, C_EMBER_RED), (5, 7, C_EMBER_HI), (6, 7, C_EMBER_CORE),
        (5, 8, C_EMBER_RED),
        (11, 7, C_EMBER_RED), (10, 7, C_EMBER_HI), (9, 7, C_EMBER_CORE),
        (10, 8, C_EMBER_RED),
    ):
        sheet.set_px(hn, ex, ey, col, emissive=True)
        em_eyes.append((ex, ey))
    sheet.apply_rimlight(hn, em_eyes, C_RIM_EMBER_1, C_RIM_EMBER_2)
    sheet.paint_beveled_trim(hn, RAMP_ALCIDES_PELT, horizontal=True, pos=14, thickness=2, dark_ends=False)

    # 3D Hollow Interlocking Forged Steel Chains (transparent link centers!)
    # Shared transparent 19x19 region sliced per ring so every cap matches exact 2 px/unit density
    cx_t, cy_t, _, _ = sheet.alloc_rect(19, 19)
    sheet.fill_face((cx_t, cy_t, 19, 19), C_TRANSPARENT)
    cap_brow = (cx_t, cy_t, 19, 19)
    cap_neck = (cx_t, cy_t, 18, 11)
    cap_ring = (cx_t, cy_t, 10, 10)
    cap_boot = (cx_t, cy_t, 11, 11)
    cap_drop = (cx_t, cy_t, 2, 2)

    brow_chain_fb = sheet.alloc_rect(19, 3)
    paint_hollow_chain_strip(sheet, brow_chain_fb, horizontal=True)
    brow_chain_uvs = {
        "up": cap_brow, "down": cap_brow,
        "north": brow_chain_fb, "south": brow_chain_fb, "east": brow_chain_fb, "west": brow_chain_fb,
    }

    neck_chain_fb = sheet.alloc_rect(18, 3)
    neck_chain_side = sheet.alloc_rect(11, 3)
    paint_hollow_chain_strip(sheet, neck_chain_fb, horizontal=True)
    paint_hollow_chain_strip(sheet, neck_chain_side, horizontal=True)
    neck_chain_uvs = {
        "up": cap_neck, "down": cap_neck,
        "north": neck_chain_fb, "south": neck_chain_fb, "east": neck_chain_side, "west": neck_chain_side,
    }

    ring_chain_fb = sheet.alloc_rect(10, 2)
    paint_hollow_chain_strip(sheet, ring_chain_fb, horizontal=True)
    ring_chain_uvs = {
        "up": cap_ring, "down": cap_ring,
        "north": ring_chain_fb, "south": ring_chain_fb, "east": ring_chain_fb, "west": ring_chain_fb,
    }

    drop_chain_fb = sheet.alloc_rect(2, 11)
    paint_hollow_chain_strip(sheet, drop_chain_fb, horizontal=False)
    drop_chain_uvs = {
        "up": cap_drop, "down": cap_drop,
        "north": drop_chain_fb, "south": drop_chain_fb, "east": drop_chain_fb, "west": drop_chain_fb,
    }

    # 3D back hair lock (kept strictly >= Y=23.0 for Epic Fight safety)
    hair_uvs = sheet.alloc_symmetric_box(12, 7, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "east", "north"):
        sheet.shade_cloth_panel(hair_uvs[f], RAMP_ALCIDES_HAIR, folds=True, ao_top=True, ao_bottom=True)
    for rx in (1, 4, 7, 10):
        sheet.set_px(hair_uvs["north"], rx, 6, C_TRANSPARENT)

    head_cubes = [
        make_geo_cube_128([-4.0, 24.0, -4.0], [8.0, 8.0, 8.0], helm_uvs, inflate=0.52),
        make_geo_cube_128([-4.72, 30.50, -4.72], [9.44, 1.40, 9.44], brow_chain_uvs),
        make_geo_cube_128([-4.65, 23.20, -2.65], [9.3, 1.40, 5.3], neck_chain_uvs),
        make_geo_cube_128([3.85, 24.2, -4.92], [0.95, 5.4, 0.95], drop_chain_uvs, rotation=[0, 0, -8], pivot=[4.3, 29.4, -4.45]),
        make_geo_cube_128([-3.0, 23.0, 4.1], [6.0, 3.6, 1.0], hair_uvs),
    ]
    if is_t2:
        # 2nd angled brow chain expanded outward (+0.12u) so it never Z-fights with the 1st brow chain
        head_cubes.append(
            make_geo_cube_128([-4.84, 29.05, -4.84], [9.68, 1.35, 9.68], brow_chain_uvs, rotation=[0, 0, -4], pivot=[0, 29.7, 0])
        )

    # --- Body: Smooth Muscular Crimson Torso + Iconic Branching Starburst Tattoo ---
    body_uvs = sheet.alloc_symmetric_box(16, 24, 8, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(body_uvs["up"], RAMP_ALCIDES_SKIN[4])

    for f in ("east",):
        r = body_uvs[f]
        for ry in range(16):
            for rx in range(8):
                edge = 0.28 if rx in (0, 7) else 0.0
                # Sculpted serrated rib / oblique muscle ridges on flanks
                rib = 0.0
                if 5 <= ry <= 14:
                    rib = -0.22 if ((ry - 5) % 3 == 0 and 1 <= rx <= 6) else (0.18 if ((ry - 5) % 3 == 2) else 0.0)
                elif ry <= 4:
                    rib = -0.14 if (2 <= rx <= 5) else 0.10
                sheet.set_px(r, rx, ry, skin_grad(0.30 + 0.022 * ry + edge + rib))
        # Subtle battle scar & dark-blood vein creases on flank
        for sx, sy in ((2, 4), (3, 5), (4, 6), (5, 7)):
            sheet.set_px(r, sx, sy, (186, 102, 100, 255))
        sheet.set_px(r, 1, 9, RAMP_ALCIDES_SKIN[4])
        sheet.set_px(r, 2, 10, RAMP_ALCIDES_SKIN[4])
        for ry in range(16, 24):
            sheet.hline(r, ry, RAMP_ALCIDES_SHROUD[1 if ry == 18 else (4 if ry >= 22 else 2)])
        sheet.paint_beveled_trim(r, RAMP_ALCIDES_PELT, horizontal=True, pos=16, dark_ends=False)

    # Sculpted muscular back (stronger scapula, latissimus, spine cleft + curse tendrils + harness strap)
    fs = body_uvs["south"]
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            nx = cx / 7.5
            base = 0.24 + 0.26 * (nx ** 1.5) + 0.022 * ry
            # Spine cleft shadow down center
            if cx < 1.1:
                base += 0.34
            # Shoulder blade (scapula) domes
            elif 1 <= ry <= 7 and 2.0 <= cx <= 6.2:
                sdx = (cx - 4.0) / 2.2
                sdy = (ry - 3.8) / 2.8
                dome = max(0.0, 1.0 - (sdx * sdx + sdy * sdy))
                base -= 0.34 * dome
            # Lower latissimus & waist taper
            elif 8 <= ry <= 14 and 2.2 <= cx <= 5.8:
                ldx = (cx - 4.0) / 2.0
                ldy = (ry - 10.5) / 3.2
                dome = max(0.0, 1.0 - (ldx * ldx + ldy * ldy))
                base -= 0.22 * dome
            if ry == 15:
                base += 0.22
            sheet.set_px(fs, rx, ry, skin_grad(base))
    # Subtle branching curse-scar tendrils & diagonal flank scars on upper back
    b_scar_soft = (188, 108, 108, 255)
    b_scar_mid = C_ALCIDES_SCAR_HI if is_t2 else (222, 198, 196, 255)
    for sx, sy in ((2, 1), (3, 2), (4, 3), (13, 1), (12, 2), (11, 3), (3, 4), (12, 4), (5, 5), (10, 5)):
        sheet.set_px(fs, sx, sy, b_scar_mid if (sx in (3, 12) and sy <= 2) else b_scar_soft, emissive=(is_t2 and sx in (3, 12) and sy <= 2))
    # Dark vein/muscle striation accents on shoulders/flanks
    for vx, vy in ((2, 6), (3, 7), (13, 6), (12, 7), (4, 11), (11, 11)):
        sheet.set_px(fs, vx, vy, RAMP_ALCIDES_SKIN[4])
    # Thin diagonal dark-steel/leather harness strap anchoring left-shoulder pelt to right hip
    for ry in range(0, 16):
        hx = int(round(14.0 - ry * 0.80))
        if 0 <= hx < 16:
            sheet.set_px(fs, hx, ry, RAMP_ALCIDES_SHROUD[3 if ry % 3 != 0 else 1])
            if hx - 1 >= 0:
                sheet.set_px(fs, hx - 1, ry, RAMP_SILVER_CHAIN[2] if ry % 4 == 0 else RAMP_ALCIDES_SHROUD[4])
    for ry in range(16, 24):
        fold = 1 if (ry // 2) % 2 == 0 else 2
        sheet.hline(fs, ry, RAMP_ALCIDES_SHROUD[4 if ry >= 22 else fold])
    sheet.paint_beveled_trim(fs, RAMP_ALCIDES_PELT, horizontal=True, pos=16, dark_ends=False)
    sheet.paint_beveled_trim(fs, RAMP_ALCIDES_PELT, horizontal=True, pos=17, start=2, end=14, dark_ends=False)

    # Smooth muscular 16x24 front torso (sharper collarbones, pecs, 6-pack abs, oblique ribs)
    fn = body_uvs["north"]
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            nx = cx / 7.5
            base = 0.28 + 0.26 * (nx ** 1.55) + 0.015 * ry
            if ry <= 1:
                if cx < 2.2:
                    base += 0.34
                elif ry == 1 and 2.2 <= cx <= 5.8:
                    base -= 0.22
            elif 2 <= ry <= 6:
                pec_dx = (cx - 3.6) / 3.2
                pec_dy = (ry - 3.4) / 2.2
                pec_dome = max(0.0, 1.0 - (pec_dx * pec_dx + pec_dy * pec_dy))
                base -= 0.38 * pec_dome
                if ry == 6 and cx < 6.2:
                    base += 0.34
            elif 7 <= ry <= 14:
                if ry == 7:
                    base += 0.26
                elif cx <= 4.3:
                    ab_dx = (cx - 2.2) / 1.8
                    block_row = (ry - 8) % 2.4
                    ab_dy = abs(block_row - 0.8) / 1.1
                    ab_dome = max(0.0, 1.0 - (ab_dx * ab_dx + ab_dy * ab_dy * 0.7))
                    base -= 0.35 * ab_dome
                    if ry in (9, 11, 13):
                        base += 0.28
                else:
                    base += 0.16 + (0.16 if ry % 2 == 0 else -0.06)
            if ry == 15:
                base += 0.28
            if cx < 0.85 and 1 <= ry <= 14:
                base += 0.38
            sheet.set_px(fn, rx, ry, skin_grad(base))

    # Full-torso branching Fate/strange Fake Alcides starburst tattoo (broken central cleft + crisp veins)
    scar_core = C_ALCIDES_SCAR_CORE if is_t2 else RAMP_IVORY[0]
    scar_mid = C_ALCIDES_SCAR_HI if is_t2 else (226, 204, 200, 255)
    scar_soft = (192, 118, 116, 255)
    scar_soft_px = (
        (7, 0), (8, 0), (6, 2), (9, 2), (5, 3), (10, 3),
        (1, 2), (14, 2), (0, 3), (15, 3), (1, 5), (14, 5),
        (3, 8), (12, 8), (2, 10), (13, 10), (0, 13), (15, 13),
        (3, 14), (12, 14), (7, 12), (9, 13), (11, 15),
    )
    scar_mid_px = (
        (7, 1), (8, 1), (7, 2), (8, 2),
        (2, 2), (13, 2), (2, 3), (3, 3), (4, 3), (11, 3), (12, 3), (13, 3),
        (1, 4), (2, 4), (3, 4), (12, 4), (13, 4), (14, 4),
        (5, 6), (10, 6), (4, 9), (11, 9), (3, 10), (12, 10),
        (2, 11), (13, 11), (1, 12), (14, 12), (1, 13), (14, 13),
        (5, 10), (5, 11), (4, 12), (4, 13), (10, 10), (10, 11), (11, 12), (11, 13),
        (8, 10), (8, 11), (9, 11), (9, 12), (10, 13), (10, 14),
    )
    scar_core_px = (
        (7, 3), (8, 3), (4, 4), (5, 4), (6, 4), (9, 4), (10, 4), (11, 4),
        (5, 5), (6, 5), (9, 5), (10, 5),
        (6, 6), (9, 6), (6, 7), (7, 7), (9, 7),
        (5, 8), (6, 8), (9, 8), (10, 8),
        (7, 9), (8, 9),
    )
    for sx, sy in scar_soft_px:
        sheet.set_px(fn, sx, sy, scar_soft, emissive=False)
    for sx, sy in scar_mid_px:
        sheet.set_px(fn, sx, sy, scar_mid, emissive=is_t2)
    for sx, sy in scar_core_px:
        sheet.set_px(fn, sx, sy, scar_core, emissive=is_t2)
    # Break solid central white blob with crisp sternum cleft veins
    sheet.set_px(fn, 7, 5, scar_soft, emissive=False)
    sheet.set_px(fn, 8, 5, RAMP_ALCIDES_SKIN[3], emissive=False)
    sheet.set_px(fn, 7, 6, RAMP_ALCIDES_SKIN[3], emissive=False)
    sheet.set_px(fn, 8, 6, scar_soft, emissive=False)
    # Battle scars & subtle vein creases on outer shoulders/flanks
    for vx, vy in ((1, 7), (2, 8), (14, 7), (13, 8), (1, 11), (14, 11)):
        sheet.set_px(fn, vx, vy, RAMP_ALCIDES_SKIN[4])
    for sx, sy in ((2, 5), (13, 5)):
        sheet.set_px(fn, sx, sy, (186, 104, 102, 255))

    # Gold belt, sculpted diamond clasp, diagonal sash trim & hanging silver chain (y=16..23)
    for ry in range(18, 24):
        for rx in range(16):
            fold = 1 if (rx + ry // 2) % 4 == 1 else (3 if (rx + ry // 2) % 4 == 3 else 2)
            sheet.set_px(fn, rx, ry, RAMP_ALCIDES_SHROUD[4 if ry >= 22 else fold])
    sheet.paint_beveled_trim(fn, RAMP_ALCIDES_PELT, horizontal=True, pos=16, dark_ends=False)
    sheet.paint_beveled_trim(fn, RAMP_ALCIDES_PELT, horizontal=True, pos=17, start=1, end=15, dark_ends=False)
    # Subtle diagonal golden trim lines on pleated waist sash (Reference Image 2)
    for step in range(4):
        sheet.set_px(fn, 2 + step, 19 + step, RAMP_ALCIDES_PELT[2 if step % 2 == 0 else 1])
        sheet.set_px(fn, 13 - step, 19 + step, RAMP_ALCIDES_PELT[2 if step % 2 == 0 else 1])
    # Sculpted diamond golden buckle/clasp at center (x=6..9, y=16..19)
    sheet.fill_rect(fn, 6, 16, 10, 20, RAMP_ALCIDES_PELT[3])
    for rx, ry, col in (
        (7, 16, RAMP_ALCIDES_PELT[0]), (8, 16, RAMP_ALCIDES_PELT[1]),
        (6, 17, RAMP_ALCIDES_PELT[1]), (7, 17, RAMP_ALCIDES_PELT[0]), (8, 17, RAMP_ALCIDES_PELT[2]), (9, 17, RAMP_ALCIDES_PELT[4]),
        (6, 18, RAMP_ALCIDES_PELT[2]), (7, 18, RAMP_ALCIDES_SHROUD[4]), (8, 18, RAMP_ALCIDES_SHROUD[4]), (9, 18, RAMP_ALCIDES_PELT[4]),
        (7, 19, RAMP_ALCIDES_PELT[2]), (8, 19, RAMP_ALCIDES_PELT[4]),
    ):
        sheet.set_px(fn, rx, ry, col)
    # Crisp hanging silver chain below clasp
    sheet.set_px(fn, 7, 20, RAMP_SILVER_CHAIN[0])
    sheet.set_px(fn, 8, 20, RAMP_SILVER_CHAIN[3])
    sheet.set_px(fn, 8, 21, RAMP_SILVER_CHAIN[0])
    sheet.set_px(fn, 7, 22, RAMP_SILVER_CHAIN[1])
    sheet.set_px(fn, 8, 23, RAMP_SILVER_CHAIN[2])

    body_cubes = [
        make_geo_cube_128([-4.0, 12.0, -2.0], [8.0, 12.0, 4.0], body_uvs, inflate=0.38),
    ]
    if is_t2:
        # Diagonally draped rear Nemean Lion Pelt cape (axis-aligned, rotation=None — Epic Fight safe!)
        pelt_back_uvs = sheet.alloc_symmetric_box(9, 20, 2, share_caps=True, share_sides=True, share_back=True)
        for f in ("north", "south"):
            r = pelt_back_uvs[f]
            shade_flowing_pelt(sheet, r, RAMP_ALCIDES_PELT, taper_bottom=True)
            # Paint diagonal ragged edge cut via transparency so it drapes diagonally without rotating the cube!
            for ry in range(20):
                cut_left = int(ry * 0.25)
                for rx in range(cut_left):
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
        sheet.fill_face(pelt_back_uvs["up"], RAMP_ALCIDES_PELT[0])
        sheet.fill_face(pelt_back_uvs["east"], RAMP_ALCIDES_PELT[2])
        body_cubes.append(make_geo_cube_128([0.2, 13.0, 2.3], [4.6, 10.2, 1.0], pelt_back_uvs))

    # Pleated dark hakama waist sash with golden border (armorLeggingTorsoLayer)
    waist_uvs = sheet.alloc_symmetric_box(16, 10, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    for f in ("north", "east"):
        r = waist_uvs[f]
        sheet.shade_cloth_panel(r, RAMP_ALCIDES_SHROUD, folds=True, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(r, RAMP_ALCIDES_PELT, horizontal=True, pos=0, thickness=2, dark_ends=False)
        sheet.hline(r, 9, RAMP_ALCIDES_PELT[2])
    wn = waist_uvs["north"]
    sheet.set_px(wn, 7, 2, RAMP_SILVER_CHAIN[0])
    sheet.set_px(wn, 8, 2, RAMP_SILVER_CHAIN[2])
    sheet.set_px(wn, 7, 3, RAMP_SILVER_CHAIN[1])
    sheet.set_px(wn, 8, 3, RAMP_SILVER_CHAIN[3])
    leg_torso_cubes = [
        make_geo_cube_128([-4.0, 11.2, -2.0], [8.0, 4.8, 4.0], waist_uvs, inflate=0.35),
    ]

    # --- Arms: Sculpted Muscular Deltoid/Bicep/Tricep + Golden Armlet + Leather Elbow Wrap ---
    arm_uvs = sheet.alloc_symmetric_box(8, 24, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], RAMP_ALCIDES_SKIN[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        for ry in range(16):
            for rx in range(8):
                nx = abs(rx - 3.5) / 3.5
                cyl = 0.30 * (nx ** 1.45)
                # Deltoid dome (y=0..5), bicep/tricep dome (y=8..10), forearm muscle (y=14..15)
                if ry <= 5:
                    dy = (ry - 2.2) / 3.0
                    dome = max(0.0, 1.0 - (nx * nx * 0.75 + dy * dy))
                    m_depth = 0.28 + cyl - 0.34 * dome
                    if ry in (2, 4) and rx in (2, 5):
                        m_depth += 0.14  # subtle muscle striation
                elif ry <= 10:
                    dy = (ry - 9.0) / 2.2
                    dome = max(0.0, 1.0 - (nx * nx * 0.8 + dy * dy))
                    m_depth = 0.30 + cyl - 0.36 * dome
                else:
                    m_depth = 0.34 + cyl + (0.10 if rx in (2, 5) else -0.06)
                sheet.set_px(r, rx, ry, skin_grad(m_depth))
        # Subtle diagonal battle scar & vein on upper arm/bicep
        if f == "east":
            for sx, sy in ((2, 2), (3, 3), (4, 4)):
                sheet.set_px(r, sx, sy, (186, 102, 100, 255))
            sheet.set_px(r, 5, 9, RAMP_ALCIDES_SKIN[4])
        else:
            sheet.set_px(r, 2, 9, RAMP_ALCIDES_SKIN[4])
            sheet.set_px(r, 3, 10, RAMP_ALCIDES_SKIN[4])
        # Golden-bronze upper-bicep armlet (Reference Image 2) + shadow crease below
        sheet.paint_beveled_trim(r, RAMP_ALCIDES_PELT, horizontal=True, pos=6, thickness=2, dark_ends=False)
        sheet.hline(r, 8, RAMP_ALCIDES_SKIN[4])
        # Textured dark leather elbow wrap with subtle stitching (replaces flat black line)
        sheet.fill_rect(r, 0, 11, 8, 14, RAMP_ALCIDES_SHROUD[3])
        sheet.hline(r, 11, RAMP_ALCIDES_SHROUD[1], 1, 7)
        sheet.hline(r, 13, RAMP_ALCIDES_SHROUD[4])
        for sx in (2, 5):
            sheet.set_px(r, sx, 12, RAMP_ALCIDES_PELT[3])
        sheet.fill_rect(r, 0, 16, 8, 24, RAMP_ALCIDES_SHROUD[2])
        sheet.shade_cloth_panel((r[0], r[1] + 16, 8, 8), RAMP_ALCIDES_SHROUD, folds=False, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(r, RAMP_ALCIDES_PELT, horizontal=True, pos=16, thickness=1, dark_ends=False)

    rarm_cubes = [make_geo_cube_128([-8.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.30)]
    larm_cubes = [make_geo_cube_128([4.0, 12.0, -2.0], [4.0, 12.0, 4.0], arm_uvs, inflate=0.30)]

    if is_t2:
        # Flowing golden Nemean Lion Pelt mantle on left shoulder (ZERO checkerboard!)
        pelt_sh_uvs = sheet.alloc_symmetric_box(10, 10, 10, share_caps=True, share_sides=True, share_back=True)
        for f in ("up", "north", "east"):
            shade_flowing_pelt(sheet, pelt_sh_uvs[f], RAMP_ALCIDES_PELT, taper_bottom=(f != "up"))
        sheet.border_rect(pelt_sh_uvs["up"], RAMP_ALCIDES_PELT[0])
        larm_cubes.extend([
            make_geo_cube_128([3.8, 19.6, -2.5], [5.0, 5.0, 5.0], pelt_sh_uvs),
            # Expanded +0.18u radially outside larm inflate=0.30 to eliminate forearm Z-fighting
            make_geo_cube_128([3.52, 14.5, -2.48], [4.96, 1.0, 4.96], ring_chain_uvs),
        ])

    # --- Legs & Boots: Smooth Dark Pleated Hakama Trousers + 3D Hollow Steel Chain Rings ---
    leg_uvs = sheet.alloc_symmetric_box(8, 20, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(leg_uvs["up"], RAMP_ALCIDES_SHROUD[4])
    for f in ("north", "east"):
        sheet.shade_cloth_panel(leg_uvs[f], RAMP_ALCIDES_SHROUD, folds=True, ao_top=True, ao_bottom=True)

    boot_uvs = sheet.alloc_symmetric_box(8, 10, 8, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], RAMP_ALCIDES_SHROUD[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        for ry in range(10):
            for rx in range(8):
                if ry == 0:
                    c = RAMP_ALCIDES_PELT[0] if rx in (2, 3, 4, 5) else RAMP_ALCIDES_PELT[1]
                elif ry == 1:
                    c = RAMP_ALCIDES_PELT[2] if rx in (0, 7) else RAMP_ALCIDES_PELT[1]
                elif ry == 2 or ry == 9:
                    c = RAMP_ALCIDES_SHROUD[4]
                elif f == "north" and ry in (6, 7, 8):
                    dist = abs(rx - 3.5)
                    c = RAMP_ALCIDES_SHROUD[1] if (ry == 6 and dist < 2.0) else (RAMP_ALCIDES_SHROUD[2] if dist < 2.0 else RAMP_ALCIDES_SHROUD[3])
                else:
                    c = RAMP_ALCIDES_SHROUD[2] if (rx % 3 == 1 and ry < 8) else (RAMP_ALCIDES_SHROUD[3] if ry < 8 else RAMP_ALCIDES_SHROUD[4])
                sheet.set_px(r, rx, ry, c)
        if f == "north":
            sheet.set_px(r, 3, 3, RAMP_ALCIDES_PELT[1])
            sheet.set_px(r, 4, 3, RAMP_ALCIDES_PELT[2])

    boot_chain_fb = sheet.alloc_rect(11, 2)
    paint_hollow_chain_strip(sheet, boot_chain_fb, horizontal=True)
    boot_chain_uvs = {
        "up": cap_boot, "down": cap_boot,
        "north": boot_chain_fb, "south": boot_chain_fb, "east": boot_chain_fb, "west": boot_chain_fb,
    }

    rleg_cubes = [make_geo_cube_128([-4.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.28)]
    lleg_cubes = [make_geo_cube_128([0.0, 2.0, -2.0], [4.0, 10.0, 4.0], leg_uvs, inflate=0.28)]
    if is_t2:
        lleg_cubes.extend([
            make_geo_cube_128([-0.56, 9.1, -2.56], [5.12, 1.0, 5.12], ring_chain_uvs, rotation=[0, 0, 6], pivot=[2.0, 9.6, 0.0]),
            # Slightly larger radius (+0.08u) so the two angled thigh rings never Z-fight
            make_geo_cube_128([-0.64, 7.1, -2.64], [5.28, 1.0, 5.28], ring_chain_uvs, rotation=[0, 0, -5], pivot=[2.0, 7.6, 0.0]),
        ])
        rleg_cubes.append(
            make_geo_cube_128([-4.56, 8.0, -2.56], [5.12, 1.0, 5.12], ring_chain_uvs, rotation=[0, 0, -5], pivot=[-2.0, 8.5, 0.0]),
        )
    else:
        lleg_cubes.append(
            make_geo_cube_128([-0.56, 8.2, -2.56], [5.12, 1.0, 5.12], ring_chain_uvs, rotation=[0, 0, 5], pivot=[2.0, 8.7, 0.0]),
        )

    rboot_cubes = [
        make_geo_cube_128([-4.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.45),
        make_geo_cube_128([-4.78, 1.9, -2.78], [5.56, 0.85, 5.56], boot_chain_uvs),
    ]
    lboot_cubes = [
        make_geo_cube_128([0.0, 0.0, -2.0], [4.0, 5.0, 4.0], boot_uvs, inflate=0.45),
        make_geo_cube_128([-0.78, 1.9, -2.78], [5.56, 0.85, 5.56], boot_chain_uvs),
    ]

    return make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    ), sheet


# ---------------------------------------------------------------------------
# 16x16 INVENTORY ICONS (Tank & Berserker)
# ---------------------------------------------------------------------------
def make_tank_icons(tier_id: str, is_t2: bool):
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        if is_t2:
            for rx in (4, 6, 8, 10):
                pset(im, rx, 2, C_SOLAR_CORE)
                pset(im, rx, 3, RAMP_ANTIQUE_GOLD[1])
        for y in range(4, 13):
            for x in range(4, 12):
                if y == 4:
                    col = RAMP_LAUREL[0 if x % 2 == 0 else 2]
                elif y == 7 and x in (5, 6, 9, 10):
                    col = C_SOLAR_CORE if x in (6, 9) else C_SOLAR_HI
                elif y in (10, 11) and x in (7, 8):
                    col = (18, 12, 10, 255)
                else:
                    col = RAMP_ANTIQUE_GOLD[1 if x in (5, 6) else (3 if x >= 10 else 2)]
                pset(im, x, y, col)
        pset(im, 7, 5, RAMP_CRIMSON[0])
        pset(im, 8, 5, RAMP_CRIMSON[1])

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if x == 3 and y <= 6:
                    col = RAMP_BLACK_IRON[1 if y == 3 else 2]
                elif y == 9:
                    col = RAMP_BLACK_IRON[3]
                elif y == 5 and x in (5, 6):
                    col = RAMP_IVORY[0]
                elif y >= 10 and x >= 6:
                    col = RAMP_IVORY[1]
                else:
                    col = RAMP_ANTIQUE_GOLD[1 if x == 6 else (3 if x == 4 else 2)]
                put_sym(im, x, y, col)
        pset(im, 7, 5, C_SOLAR_CORE if is_t2 else RAMP_CRIMSON[0])
        pset(im, 8, 5, C_SOLAR_HI if is_t2 else RAMP_CRIMSON[1])
        pset(im, 7, 6, RAMP_CRIMSON[1])
        pset(im, 8, 6, RAMP_CRIMSON[2])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, RAMP_ANTIQUE_GOLD[1] if y == 2 else RAMP_IVORY[1])
        for y in range(5, 14):
            for x in range(4, 7):
                col = RAMP_ANTIQUE_GOLD[0 if x == 5 else 2] if 8 <= y <= 10 else RAMP_ANTIQUE_GOLD[2 if x == 5 else 3]
                if y == 13:
                    col = RAMP_BLACK_IRON[3]
                put_sym(im, x, y, col)
        put_sym(im, 5, 9, C_SOLAR_HI if is_t2 else RAMP_CRIMSON[1])

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                col = RAMP_BLACK_IRON[2] if y == 6 else (RAMP_BLACK_IRON[4] if y == 12 else RAMP_ANTIQUE_GOLD[2])
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, RAMP_ANTIQUE_GOLD[1])
            put_sym(im, x, 12, RAMP_BLACK_IRON[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_berserker_icons(tier_id: str, is_t2: bool):
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        for y in range(3, 13):
            for x in range(4, 12):
                if y == 4:
                    col = RAMP_SILVER_CHAIN[0 if x % 2 == 0 else 3]
                elif y == 7 and x in (5, 6, 9, 10):
                    col = C_EMBER_CORE if x in (6, 9) else C_EMBER_HI
                elif y == 12:
                    col = RAMP_ALCIDES_PELT[1]
                else:
                    col = RAMP_ALCIDES_SHROUD[1 if y < 6 else 2]
                pset(im, x, y, col)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y == 9:
                    col = RAMP_ALCIDES_PELT[1]
                else:
                    col = RAMP_ALCIDES_SKIN[1 if x == 6 else (3 if x == 4 else 2)]
                put_sym(im, x, y, col)
        if is_t2:
            for y in (2, 3, 4, 5):
                for x in (11, 12, 13):
                    pset(im, x, y, RAMP_ALCIDES_PELT[0 if x == 12 else 2])
        pset(im, 7, 5, C_ALCIDES_SCAR_CORE)
        pset(im, 8, 5, C_ALCIDES_SCAR_HI)
        pset(im, 6, 6, C_ALCIDES_SCAR_HI)
        pset(im, 9, 6, C_ALCIDES_SCAR_HI)
        pset(im, 7, 9, RAMP_SILVER_CHAIN[0])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, RAMP_ALCIDES_PELT[1] if y == 2 else RAMP_ALCIDES_SHROUD[2])
        for y in range(5, 14):
            for x in range(4, 7):
                col = RAMP_SILVER_CHAIN[0 if x == 5 else 3] if y == 7 or (is_t2 and y == 10) else RAMP_ALCIDES_SHROUD[2]
                if y == 13:
                    col = RAMP_ALCIDES_PELT[2]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                col = RAMP_ALCIDES_PELT[1] if y == 6 else (RAMP_SILVER_CHAIN[1 if x == 4 else 3] if y == 9 else RAMP_ALCIDES_SHROUD[2])
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, RAMP_ALCIDES_SHROUD[1])
            put_sym(im, x, 12, RAMP_ALCIDES_HAIR[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def main():
    configs = [
        ("ironclad_bastion", lambda: build_tank(False), lambda: make_tank_icons("ironclad_bastion", False)),
        ("dreadnought_paragon", lambda: build_tank(True), lambda: make_tank_icons("dreadnought_paragon", True)),
        ("bloodsand_champion", lambda: build_berserker(False), lambda: make_berserker_icons("bloodsand_champion", False)),
        ("crimson_paragon", lambda: build_berserker(True), lambda: make_berserker_icons("crimson_paragon", True)),
    ]
    print("=== Built 4 Overhauled Native 128x128 Tank (Dante) & Berserker (Alcides) Sets ===")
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
