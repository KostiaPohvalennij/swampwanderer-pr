#!/usr/bin/env python3
"""
Builds GeckoLib armor models, 5-stop pixel-art textures (64x64 -> 128x128 NEAREST),
emissive masks (*_e.png for Late T1 & Late T2), Blockbench .bbmodel projects, 16x16 icons,
item model JSONs, and a 6-row multi-angle preview PNG for:
  - Tank:      goblin_slayer (Mid T1-T3, NO glow), ironclad_bastion (Late T1), dreadnought_paragon (Late T2)
  - Berserker: gladiator (Mid T1-T3, NO glow), bloodsand_champion (Late T1), crimson_paragon (Late T2)
"""

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import (
    ARTIFACTS_DIR,
    C_TRANSPARENT,
    RAMP_BRASS,
    RAMP_IRON,
    RAMP_LEATHER,
    ROOT,
    TextureSheet64,
    make_geo_cube,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo,
)
from build_pyro_cryo_endgame_armor import (
    RAMP_CRIMSON,
    apply_rimlight,
)
from build_healer_alchemist_warrior_armor import RAMP_WORN_STEEL

# Dedicated 5-stop palettes (hi2 -> hi1 -> mid -> sh1 -> sh2)
RAMP_SILVER_STEEL = (
    (226, 236, 245, 255),  # #E2ECF5
    (188, 201, 214, 255),  # #BCC9D6
    (126, 143, 159, 255),  # #7E8F9F
    (75, 90, 107, 255),    # #4B5A6B
    (36, 48, 61, 255),     # #24303D
)
RAMP_FORGED_STEEL = (
    (206, 214, 224, 255),  # #CED6E0 — sparse razor-sharp specular edge/scratch highlight
    (146, 154, 165, 255),  # #929AA5 — lit metallic bevel plane
    (96, 103, 113, 255),   # #606771 — primary weathered gunmetal body
    (58, 63, 71, 255),     # #3A3F47 — deep metallic shade / bevel shadow
    (31, 34, 40, 255),     # #1F2228 — dark seam AO / recess
)
RAMP_ASH_FUR = (
    (196, 192, 182, 255),  # #C4C0B6 — weathered off-white fur tip
    (154, 150, 142, 255),  # #9A968E — ash-grey fur mid
    (108, 104, 98, 255),   # #6C6862 — shaded fur tuft
    (68, 64, 60, 255),     # #44403C — deep fur root shadow
    (42, 39, 36, 255),     # #2A2724 — root AO
)
C_SOOT_GRIME = (68, 63, 57, 255)
RAMP_COBALT = (
    (84, 134, 222, 255),   # #5486DE
    (55, 98, 184, 255),    # #3762B8
    (36, 67, 138, 255),    # #24438A
    (24, 46, 99, 255),     # #182E63
    (16, 29, 64, 255),     # #101D40
)
RAMP_FUR = (
    (184, 175, 164, 255),  # #B8AFA4
    (155, 145, 134, 255),  # #9B9186
    (122, 112, 102, 255),  # #7A7066
    (92, 83, 74, 255),     # #5C534A
    (62, 55, 49, 255),     # #3E3731
)
RAMP_ROMAN_BRONZE = (
    (244, 203, 120, 255),  # #F4CB78
    (217, 164, 78, 255),   # #D9A44E
    (176, 123, 50, 255),   # #B07B32
    (126, 83, 30, 255),    # #7E531E
    (75, 49, 19, 255),     # #4B3113
)
RAMP_AURAMITE = (
    (255, 242, 178, 255),  # #FFF2B2
    (242, 201, 76, 255),   # #F2C94C
    (199, 147, 37, 255),   # #C79325
    (142, 95, 20, 255),    # #8E5F14
    (84, 53, 10, 255),     # #54350A
)
RAMP_IVORY = (
    (245, 239, 224, 255),  # #F5EFE0
    (221, 212, 192, 255),  # #DDD4C0
    (182, 172, 150, 255),  # #B6AC96
    (132, 123, 104, 255),  # #847B68
    (82, 76, 63, 255),     # #524C3F
)
RAMP_LAUREL = (
    (88, 152, 96, 255),    # #589860
    (60, 122, 70, 255),    # #3C7A46
    (40, 90, 50, 255),     # #285A32
    (26, 62, 34, 255),     # #1A3E22
    (18, 43, 24, 255),     # #122B18
)

# Solar-gold Warhammer 40K Emperor / Dante emissives + emerald Death Mask optics
C_SOLAR_CORE = (255, 251, 224, 255)  # #FFFBE0 (_e)
C_SOLAR_HI = (255, 213, 79, 255)     # #FFD54F (_e)
C_SOLAR_MID = (255, 152, 0, 255)     # #FF9800 (_e)
C_RIM_SOLAR_1 = (146, 102, 28, 255)
C_RIM_SOLAR_2 = (92, 62, 16, 255)
C_EMERALD_CORE = (210, 255, 225, 255)
C_EMERALD_HI = (48, 230, 115, 255)
C_RIM_EMERALD_1 = (32, 96, 58, 255)
C_RIM_EMERALD_2 = (20, 58, 36, 255)

# Knight Artorias (Dark Souls) palettes & Abyssal emissives
RAMP_ARTORIAS_STEEL = (
    (220, 228, 236, 255),
    (174, 185, 198, 255),
    (117, 130, 146, 255),
    (72, 83, 98, 255),
    (37, 44, 54, 255),
)
RAMP_ARTORIAS_BLUE = (
    (86, 130, 216, 255),
    (54, 94, 179, 255),
    (34, 64, 135, 255),
    (22, 42, 94, 255),
    (13, 25, 59, 255),
)
C_ART_T1_CORE = (215, 238, 255, 255)
C_ART_T1_HI = (92, 162, 255, 255)
C_RIM_ART_1 = (40, 72, 116, 255)
C_RIM_ART_2 = (24, 44, 74, 255)
C_ABYSS_CORE = (236, 204, 255, 255)
C_ABYSS_HI = (164, 76, 255, 255)
C_ABYSS_MID = (94, 32, 176, 255)
C_RIM_ABYSS_1 = (68, 32, 102, 255)
C_RIM_ABYSS_2 = (38, 18, 62, 255)

# Alcides (Fate/strange Fake) palettes: dark-crimson muscular skin, dark shroud, Nemean gold pelt
RAMP_ALCIDES_SKIN = (
    (184, 59, 53, 255),    # #B83B35
    (150, 40, 36, 255),    # #962824
    (115, 27, 25, 255),    # #731B19
    (82, 17, 17, 255),     # #521111
    (50, 9, 10, 255),      # #32090A
)
RAMP_ALCIDES_SHROUD = (
    (62, 60, 66, 255),     # #3E3C42
    (44, 42, 48, 255),     # #2C2A30
    (31, 29, 35, 255),     # #1F1D23
    (21, 20, 25, 255),     # #151419
    (12, 11, 14, 255),     # #0C0B0E
)
RAMP_ALCIDES_HAIR = (
    (45, 37, 34, 255),     # #2D2522
    (33, 27, 25, 255),     # #211B19
    (23, 18, 17, 255),     # #171211
    (16, 12, 11, 255),     # #100C0B
    (9, 7, 7, 255),        # #090707
)
RAMP_ALCIDES_PELT = (
    (230, 196, 90, 255),   # #E6C45A
    (201, 157, 54, 255),   # #C99D36
    (158, 116, 34, 255),   # #9E7422
    (112, 79, 20, 255),    # #704F14
    (69, 46, 10, 255),     # #452E0A
)
C_ALCIDES_SCAR_CORE = (255, 250, 245, 255)
C_ALCIDES_SCAR_HI = (232, 210, 215, 255)

# Warm Arena-Ember Berserker emissives + bounce rimlight
C_EMBER_CORE = (255, 240, 194, 255)  # #FFF0C2 (_e)
C_EMBER_HI = (255, 106, 43, 255)     # #FF6A2B (_e)
C_EMBER_RED = (217, 38, 28, 255)     # #D9261C (_e)
C_RIM_EMBER_1 = (128, 42, 22, 255)
C_RIM_EMBER_2 = (78, 24, 14, 255)


def alloc_symmetric_box(sheet: TextureSheet64, w: int, h: int, d: int):
    """Packs a box using shared caps/side rects when large props would crowd the 64x64 atlas."""
    fb = sheet.alloc_rect(w, h)
    side = sheet.alloc_rect(d, h)
    top = sheet.alloc_rect(w, d)
    return {"up": top, "down": top, "north": fb, "south": fb, "east": side, "west": side}


def paint_chainmail(sheet: TextureSheet64, rect, ramp):
    """Checkerboard metallic ring texture with soft top/bottom ambient occlusion."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if ry == 0 or ry == h - 1:
                c = ramp[4] if (rx + ry) % 2 == 0 else ramp[3]
            elif ry <= 2 and (rx + ry) % 2 == 0:
                c = ramp[1] if (rx + ry * 2) % 4 == 0 else ramp[2]
            else:
                c = ramp[2] if (rx + ry) % 2 == 0 else ramp[4]
            sheet.set_px(rect, rx, ry, c)


def paint_barred_visor_face(sheet: TextureSheet64, rect, metal_ramp, bar_ramp, eye_col=None, eye_em=False, accent_ramp=None):
    """Paints Goblin Slayer / Murmillo closed barred-visor face (dark T-slit + lower grill)."""
    sheet.shade_metal_plate(rect, metal_ramp, rivets=True)
    if accent_ramp is not None:
        sheet.paint_beveled_trim(rect, accent_ramp, horizontal=True, pos=0)
    for ry in (3, 4):
        for rx in range(1, 7):
            if rx in (3, 4):
                sheet.set_px(rect, rx, ry, bar_ramp[1 if ry == 3 else 3])
            else:
                if eye_col is not None and ry == 3 and rx in (1, 2, 5, 6):
                    c = eye_col[0] if rx in (2, 5) else eye_col[1]
                    sheet.set_px(rect, rx, ry, c, emissive=eye_em)
                else:
                    sheet.set_px(rect, rx, ry, (14, 14, 16, 255))
    for ry in (6, 7):
        for rx in (1, 3, 5, 6):
            sheet.set_px(rect, rx, ry, metal_ramp[4])
        for rx in (2, 4):
            sheet.set_px(rect, rx, ry, bar_ramp[2])


def paint_spartan_visor_face(sheet: TextureSheet64, rect, metal_ramp, trim_ramp, eye_col=None, eye_em=False):
    """Paints Corinthian Spartan helmet face: brow rim, dark T/Y visor slit, long nasal bar, curved cheek-guards."""
    sheet.shade_metal_plate(rect, metal_ramp, rivets=True)
    sheet.paint_beveled_trim(rect, trim_ramp, horizontal=True, pos=0)
    sheet.hline(rect, 2, metal_ramp[0], 1, 7)
    # Recessed dark T/Y eye opening + long nasal guard + lower vertical breath slit
    dark = (14, 14, 16, 255)
    for rx in (1, 2, 5, 6):
        if eye_col is not None:
            sheet.set_px(rect, rx, 3, eye_col[0] if rx in (2, 5) else eye_col[1], emissive=eye_em)
        else:
            sheet.set_px(rect, rx, 3, dark)
    for rx in (2, 5):
        sheet.set_px(rect, rx, 4, dark)
    for ry in (6, 7):
        sheet.set_px(rect, 3, ry, dark)
        sheet.set_px(rect, 4, ry, dark)
    # Long nasal guard + curved cheek-plates
    for ry in range(2, 6):
        sheet.set_px(rect, 3, ry, trim_ramp[0] if ry == 2 else metal_ramp[1])
        sheet.set_px(rect, 4, ry, trim_ramp[1] if ry == 2 else metal_ramp[2])
    sheet.paint_beveled_trim(rect, trim_ramp, horizontal=True, pos=7, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(rect, trim_ramp, horizontal=True, pos=7, start=5, end=8, dark_ends=False)
    if eye_col is not None and eye_em:
        apply_rimlight(sheet, rect, [(1, 3), (2, 3), (5, 3), (6, 3)], C_RIM_EMBER_1, C_RIM_EMBER_2, (metal_ramp[0],))


def paint_death_mask_face(sheet: TextureSheet64, rect, gold_ramp, laurel_ramp, eye_em=False):
    """Death Mask of Sanguinius: furrowed brow, solemn closed/slit lids, screaming agony mouth, jaw respirators."""
    sheet.shade_metal_plate(rect, gold_ramp, rivets=False)
    # Dark emerald-green laurel wreath across brow & temples (rows 0..1)
    for ry in (0, 1):
        for rx in (0, 1, 2, 5, 6, 7):
            sheet.set_px(rect, rx, ry, laurel_ramp[0 if (rx + ry) % 2 == 0 else 2])
    # Forehead crimson ruby Blood Drop gem
    for rx in (3, 4):
        sheet.set_px(rect, rx, 0, gold_ramp[1])
        sheet.set_px(rect, rx, 1, C_EMBER_HI if eye_em else RAMP_CRIMSON[1], emissive=eye_em)
    # Furrowed angry golden brow (row 2)
    sheet.set_px(rect, 1, 2, gold_ramp[1])
    sheet.set_px(rect, 6, 2, gold_ramp[1])
    for rx in (2, 3, 4, 5):
        sheet.set_px(rect, rx, 2, gold_ramp[4])
    # Solemn narrow recessed eyelids/slits (row 3 — NO cartoon black/white eye squares)
    recess = (30, 18, 8, 255)
    sheet.set_px(rect, 1, 3, recess)
    sheet.set_px(rect, 6, 3, recess)
    sheet.set_px(rect, 2, 3, C_SOLAR_MID if eye_em else gold_ramp[2], emissive=eye_em)
    sheet.set_px(rect, 5, 3, C_SOLAR_MID if eye_em else gold_ramp[2], emissive=eye_em)
    # Sculpted golden nose bridge & high cheekbones
    sheet.set_px(rect, 3, 3, gold_ramp[1])
    sheet.set_px(rect, 4, 3, gold_ramp[2])
    sheet.set_px(rect, 3, 4, gold_ramp[0])
    sheet.set_px(rect, 4, 4, gold_ramp[1])
    sheet.set_px(rect, 1, 4, gold_ramp[0])
    sheet.set_px(rect, 6, 4, gold_ramp[0])
    # Crimson blood-tear streaks weeping down under both eyes (rows 4..5)
    sheet.set_px(rect, 2, 4, RAMP_CRIMSON[1])
    sheet.set_px(rect, 5, 4, RAMP_CRIMSON[1])
    # Compact 1px-tall death-agony mouth cavity at row 6 (row 5 stays golden upper lip)
    cavity = (16, 10, 8, 255)
    sheet.set_px(rect, 3, 5, gold_ramp[2])
    sheet.set_px(rect, 4, 5, gold_ramp[3])
    sheet.set_px(rect, 2, 5, RAMP_CRIMSON[2])
    sheet.set_px(rect, 5, 5, RAMP_CRIMSON[3])
    sheet.set_px(rect, 3, 6, cavity)
    sheet.set_px(rect, 4, 6, cavity)
    sheet.set_px(rect, 2, 6, gold_ramp[2])
    sheet.set_px(rect, 5, 6, gold_ramp[2])
    sheet.set_px(rect, 1, 5, gold_ramp[3])
    sheet.set_px(rect, 6, 5, gold_ramp[3])
    # Dark gunmetal adrenal respirator tubes at lower jaw corners (cols 0, 7, rows 5..7)
    for ry in (5, 6, 7):
        sheet.set_px(rect, 0, ry, RAMP_IRON[2 if ry == 6 else 4])
        sheet.set_px(rect, 7, ry, RAMP_IRON[2 if ry == 6 else 4])
    sheet.set_px(rect, 2, 7, gold_ramp[3])
    sheet.set_px(rect, 5, 7, gold_ramp[3])
    sheet.set_px(rect, 3, 7, gold_ramp[0])
    sheet.set_px(rect, 4, 7, gold_ramp[1])


def paint_muscle_cuirass(sheet: TextureSheet64, rect, metal_ramp, accent_ramp=None, blood_drop=False, drop_em=False):
    """Sculpted pectoral + 6-pack abdominal cuirass with optional large white-winged crimson Blood Drop."""
    sheet.shade_metal_plate(rect, metal_ramp, rivets=True)
    trim_r = accent_ramp if accent_ramp is not None else metal_ramp
    sheet.paint_beveled_trim(rect, trim_r, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(rect, 1, 1, trim_r[0])
    sheet.set_px(rect, 6, 1, trim_r[0])
    # Sculpted pectorals (rows 1..3) + pec under-shadow (row 4)
    for rx in (1, 2, 5, 6):
        sheet.set_px(rect, rx, 1, metal_ramp[0])
        sheet.set_px(rect, rx, 2, metal_ramp[1])
        sheet.set_px(rect, rx, 3, metal_ramp[3])
        sheet.set_px(rect, rx, 4, metal_ramp[4])
    # 6-pack abdominal blocks (rows 5..7)
    for ry in (5, 6, 7):
        sheet.set_px(rect, 3, ry, metal_ramp[3])
        sheet.set_px(rect, 4, ry, metal_ramp[4])
        for rx in (1, 2, 5, 6):
            sheet.set_px(rect, rx, ry, metal_ramp[0 if ry in (5, 7) and rx in (2, 5) else (1 if ry in (5, 7) else 3)])
    if blood_drop:
        # Large bright white feathered wings spanning full upper chest + central crimson Blood Drop
        for rx, ry in (
            (0, 1), (1, 1), (2, 1), (5, 1), (6, 1), (7, 1),
            (0, 2), (1, 2), (2, 2), (5, 2), (6, 2), (7, 2),
            (1, 3), (2, 3), (5, 3), (6, 3),
        ):
            sheet.set_px(rect, rx, ry, RAMP_IVORY[0 if (rx + ry) % 2 == 0 else 1])
        for rx, ry, col in (
            (3, 1, C_EMBER_HI if drop_em else RAMP_CRIMSON[1]),
            (4, 1, C_EMBER_HI if drop_em else RAMP_CRIMSON[2]),
            (3, 2, C_EMBER_CORE if drop_em else RAMP_CRIMSON[0]),
            (4, 2, C_EMBER_HI if drop_em else RAMP_CRIMSON[1]),
            (3, 3, C_EMBER_RED if drop_em else RAMP_CRIMSON[2]),
            (4, 3, C_EMBER_RED if drop_em else RAMP_CRIMSON[3]),
        ):
            sheet.set_px(rect, rx, ry, col, emissive=drop_em)
        if drop_em:
            apply_rimlight(sheet, rect, [(3, 2), (4, 2), (3, 3), (4, 3)], C_RIM_SOLAR_1, C_RIM_SOLAR_2, (RAMP_IVORY[0],))


def paint_alcides_shroud_face(sheet: TextureSheet64, rect, shroud_ramp, pelt_ramp, chain_ramp, is_t2: bool):
    """High-res 16x16 shortened full-face Alcides shroud mask down to the chin: crisp 2px eye slit, gold hem, zero mouth."""
    _, _, rw, rh = rect
    sheet.shade_cloth_panel(rect, shroud_ramp, folds=True, ao_top=True, ao_bottom=True)
    # Crisp 2px golden shroud border along the lower mask edge
    sheet.paint_beveled_trim(rect, pelt_ramp, horizontal=True, pos=rh - 1, dark_ends=False)
    sheet.paint_beveled_trim(rect, pelt_ramp, horizontal=True, pos=rh - 2, start=1, end=rw - 1, dark_ends=False)
    sheet.set_px(rect, 0, rh - 3, pelt_ramp[2])
    sheet.set_px(rect, rw - 1, rh - 3, pelt_ramp[2])
    # Subtle dark cloth diagonal fold across cheek/nose
    for i in range(4, 12):
        sheet.set_px(rect, i, min(rh - 3, 2 + i // 2), shroud_ramp[1])
        sheet.set_px(rect, i, min(rh - 3, 3 + i // 2), shroud_ramp[4])
    # Enlarged 2px-tall narrowed eye slit across ry=6..7 (dark overhang at ry=5)
    recess = (9, 7, 9, 255)
    shadow_skin = (46, 12, 12, 255)
    sheet.hline(rect, 5, shroud_ramp[4], 2, rw - 2)
    for rx in range(2, 14):
        for ry in (6, 7):
            sheet.set_px(rect, rx, ry, recess)
    sheet.set_px(rect, 7, 6, shroud_ramp[4])
    sheet.set_px(rect, 8, 6, shroud_ramp[4])
    for rx in (6, 9):
        sheet.set_px(rect, rx, 7, shadow_skin)
    if is_t2:
        for ex, sx in ((4, 3), (11, 12)):
            sheet.set_px(rect, ex, 7, C_EMBER_CORE, emissive=True)
            sheet.set_px(rect, ex, 6, C_EMBER_HI, emissive=True)
            sheet.set_px(rect, sx, 7, C_EMBER_HI, emissive=True)
            sheet.set_px(rect, sx + (2 if ex == 4 else -2), 7, C_EMBER_HI, emissive=True)
    # Right-jaw vertical shadow + metallic buckle where 3D drop chain meets bottom hem
    for ry in range(8, 13):
        sheet.set_px(rect, rw - 2, ry, chain_ramp[0 if ry % 2 == 0 else 3])
        sheet.set_px(rect, rw - 3, ry, (10, 9, 12, 255))


def paint_goblin_slayer_visor_16x16(sheet: TextureSheet64, rect, steel, dark):
    """High-res 16x16 forged-steel barred visor: cylindrical metallic sheen, rivets, battle dings, grime."""
    recess = (11, 12, 15, 255)
    for ry in range(16):
        for rx in range(16):
            # Cylindrical horizontal curvature + vertical bevel
            cx = abs(rx - 7.5)
            if cx >= 6.0:
                idx = 4 if ry >= 10 else 3
            elif cx >= 4.0:
                idx = 3 if ry >= 11 else 2
            elif ry <= 2:
                idx = 1 if cx < 2.5 else 2
            else:
                idx = 1 if cx < 1.8 and ry <= 8 else 2
            sheet.set_px(rect, rx, ry, steel[idx])
    # Brow bevel & deep overhang shadow under 3D visor
    sheet.hline(rect, 2, steel[0], 3, 13)
    sheet.hline(rect, 3, steel[4], 2, 14)
    # Cheek bevels, rivets & paired battle dings (dark groove + bright chipped lip)
    for ry in range(4, 13):
        sheet.set_px(rect, 2, ry, steel[1] if ry <= 8 else steel[2])
        sheet.set_px(rect, 13, ry, steel[1] if ry <= 8 else steel[2])
    for rx, ry in ((1, 5), (14, 5), (2, 11), (13, 11)):
        sheet.set_px(rect, rx, ry, steel[0])
        sheet.set_px(rect, rx, ry + 1, steel[4])
    for gx, gy, sx, sy in ((1, 8, 2, 7), (14, 8, 13, 9), (1, 12, 2, 12)):
        sheet.set_px(rect, gx, gy, steel[4])
        sheet.set_px(rect, sx, sy, steel[0])
    # Vertical barred visor grill (rx=3..12, ry=4..12) with per-bar metallic sheen
    for ry in range(4, 13):
        bar_idx = 0 if ry <= 5 else (1 if ry <= 9 else (2 if ry <= 11 else 3))
        sheet.set_px(rect, 7, ry, steel[bar_idx])
        sheet.set_px(rect, 8, ry, steel[min(4, bar_idx + 1)])
        sheet.set_px(rect, 5, ry, steel[min(4, bar_idx + 1)])
        sheet.set_px(rect, 10, ry, steel[min(4, bar_idx + 1)])
        for rx in (4, 6, 9, 11):
            sheet.set_px(rect, rx, ry, recess)
        if 5 <= ry <= 10:
            sheet.set_px(rect, 3, ry, recess)
            sheet.set_px(rect, 12, ry, recess)
    # Tapered pointed chin guard + soot grime at lower jaw + dark throat corners
    for ry, (x0, x1) in ((13, (3, 13)), (14, (4, 12)), (15, (5, 11))):
        for rx in range(16):
            if x0 <= rx < x1:
                if ry == 15 and rx in (5, 10):
                    sheet.set_px(rect, rx, ry, C_SOOT_GRIME)
                elif 6 <= rx <= 9:
                    sheet.set_px(rect, rx, ry, steel[0 if ry == 13 and rx in (7, 8) else (1 if ry == 13 else (2 if ry == 14 else 3))])
                else:
                    sheet.set_px(rect, rx, ry, steel[3 if ry <= 14 else 4])
            else:
                sheet.set_px(rect, rx, ry, dark[4])


# ==============================================================================
# TANK LINE: GOBLIN SLAYER (0) / IRONCLAD BASTION (1) / DREADNOUGHT PARAGON (2)
# ==============================================================================
def build_goblin_slayer_model():
    """Goblin Slayer mid-game Tank: forged gunmetal steel, 16x16 visor, 8x24 high-res legs, ash fur, black undersuit."""
    sheet = TextureSheet64()
    steel = RAMP_FORGED_STEEL
    dark = RAMP_ALCIDES_SHROUD
    fur_hi = RAMP_ASH_FUR
    leather = RAMP_LEATHER
    crimson = RAMP_CRIMSON
    brass = RAMP_BRASS

    # 1. Closed Helm: matching 16x16 forged-steel faces (front visor, side sockets, back nape-guard, top ridge)
    helm_north = sheet.alloc_rect(16, 16)
    paint_goblin_slayer_visor_16x16(sheet, helm_north, steel, dark)

    helm_side = sheet.alloc_rect(16, 16)
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            if ry == 15:
                c = dark[4]
            elif cx >= 6.2:
                c = steel[4] if ry >= 11 else steel[3]
            elif ry <= 1:
                c = steel[1] if cx < 4.5 else steel[2]
            elif ry <= 10:
                c = steel[1] if (cx < 3.5 and ry <= 6) else steel[2]
            else:
                c = steel[3]
            sheet.set_px(helm_side, rx, ry, c)
    # Continuous brow rim & deep seam + brow rivets
    sheet.hline(helm_side, 2, steel[0], 1, 15)
    sheet.hline(helm_side, 3, steel[4], 1, 15)
    for rx in (3, 8, 12):
        sheet.set_px(helm_side, rx, 1, steel[0])
    # Sculpted steel socket collar around 3D temple horn-bolt (rx=5..10, ry=5..9)
    for ry in range(5, 10):
        for rx in range(5, 11):
            if ry in (5, 9) or rx in (5, 10):
                sheet.set_px(helm_side, rx, ry, steel[0] if ry == 5 else steel[1])
            else:
                sheet.set_px(helm_side, rx, ry, steel[4])
    for rx, ry in ((4, 5), (11, 5), (4, 9), (11, 9)):
        sheet.set_px(helm_side, rx, ry, steel[0])
    # Angled cheek-guard plate seam + battle dings + lower soot grime
    sheet.hline(helm_side, 11, steel[1], 2, 14)
    sheet.hline(helm_side, 12, steel[4], 2, 14)
    sheet.set_px(helm_side, 2, 7, steel[4])
    sheet.set_px(helm_side, 3, 6, steel[0])
    sheet.set_px(helm_side, 12, 8, steel[4])
    sheet.set_px(helm_side, 13, 7, steel[0])
    for rx in (3, 7, 12):
        sheet.set_px(helm_side, rx, 14, C_SOOT_GRIME)

    helm_south = sheet.alloc_rect(16, 16)
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            if ry == 15:
                c = dark[4]
            elif cx >= 6.0:
                c = steel[4] if ry >= 11 else steel[3]
            elif ry <= 2:
                c = steel[1] if cx < 3.5 else steel[2]
            elif ry <= 10:
                c = steel[1] if cx < 2.8 and ry <= 7 else steel[2]
            else:
                c = steel[3]
            sheet.set_px(helm_south, rx, ry, c)
    sheet.hline(helm_south, 2, steel[1], 1, 15)
    sheet.hline(helm_south, 3, steel[4], 1, 15)
    # Central riveted cranial spine ridge
    for ry in range(1, 11):
        sheet.set_px(helm_south, 7, ry, steel[0] if ry <= 7 else steel[1])
        sheet.set_px(helm_south, 8, ry, steel[4])
    for rx, ry in ((5, 5), (10, 5), (5, 9), (10, 9)):
        sheet.set_px(helm_south, rx, ry, steel[0])
    # Layered rear nape-guard lames (ry=11..14) + rivets + grime
    sheet.hline(helm_south, 11, steel[1], 2, 14)
    sheet.hline(helm_south, 12, steel[4], 2, 14)
    sheet.hline(helm_south, 13, steel[1], 2, 14)
    sheet.hline(helm_south, 14, steel[4], 2, 14)
    for rx, ry in ((3, 11), (12, 11), (3, 13), (12, 13)):
        sheet.set_px(helm_south, rx, ry, steel[0])
    for rx in (5, 10):
        sheet.set_px(helm_south, rx, 14, C_SOOT_GRIME)
    sheet.set_px(helm_south, 3, 6, steel[4])
    sheet.set_px(helm_south, 4, 7, steel[0])
    sheet.set_px(helm_south, 12, 7, steel[4])
    sheet.set_px(helm_south, 11, 8, steel[0])

    helm_up = sheet.alloc_rect(16, 16)
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            if cx >= 6.0 or ry in (0, 15):
                c = steel[3]
            elif cx < 2.0:
                c = steel[4] if cx < 1.0 else steel[3]
            else:
                c = steel[1] if 2.0 <= cx <= 3.5 and 3 <= ry <= 12 else steel[2]
            sheet.set_px(helm_up, rx, ry, c)
    # Plume-mount bevel rails + crown seams + rivets + scratches
    for ry in range(1, 15):
        sheet.set_px(helm_up, 5, ry, steel[0] if 3 <= ry <= 12 else steel[1])
        sheet.set_px(helm_up, 10, ry, steel[0] if 3 <= ry <= 12 else steel[1])
    sheet.hline(helm_up, 3, steel[4], 2, 14)
    sheet.hline(helm_up, 4, steel[1], 2, 14)
    sheet.hline(helm_up, 12, steel[4], 2, 14)
    sheet.hline(helm_up, 11, steel[1], 2, 14)
    for rx, ry in ((3, 4), (12, 4), (3, 11), (12, 11)):
        sheet.set_px(helm_up, rx, ry, steel[0])
    sheet.set_px(helm_up, 3, 7, steel[4])
    sheet.set_px(helm_up, 4, 8, steel[0])
    sheet.set_px(helm_up, 12, 6, steel[4])
    sheet.set_px(helm_up, 11, 7, steel[0])

    helm_down = sheet.alloc_rect(1, 1)
    sheet.fill_face(helm_down, C_TRANSPARENT)
    helm_uvs = {
        "up": helm_up,
        "down": helm_down,
        "north": helm_north,
        "south": helm_south,
        "east": helm_side,
        "west": helm_side,
    }

    # 3D Brow Visor Overhang: forged gunmetal + razor leading bevel
    visor_uvs = alloc_symmetric_box(sheet, 9, 1, 2)
    for f in visor_uvs.values():
        sheet.shade_metal_plate(f, steel, rivets=False)
    sheet.hline(visor_uvs["north"], 0, steel[0], 1, 8)
    sheet.fill_face(visor_uvs["down"], steel[4])

    # 2 Side Temple Horn-Bolts (weathered bone + dark iron base ring)
    horn_uvs = alloc_symmetric_box(sheet, 1, 2, 2)
    for f in horn_uvs.values():
        sheet.shade_metal_plate(f, fur_hi, rivets=False)
    sheet.vline(horn_uvs["north"], 0, steel[4], 0, 2)
    sheet.set_px(horn_uvs["east"], 0, 0, fur_hi[0])
    sheet.set_px(horn_uvs["east"], 1, 1, fur_hi[2])

    # Longer 2-segment ragged crimson horsehair plume
    plume_top_uvs = alloc_symmetric_box(sheet, 2, 2, 5)
    for f in plume_top_uvs.values():
        sheet.shade_cloth_panel(f, crimson, folds=False, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(plume_top_uvs["up"], steel, horizontal=False, pos=0)
    plume_mid_uvs = alloc_symmetric_box(sheet, 2, 4, 2)
    for f in plume_mid_uvs.values():
        sheet.shade_cloth_panel(f, crimson, folds=True, ao_top=True, ao_bottom=True)
    plume_tip_uvs = alloc_symmetric_box(sheet, 2, 4, 1)
    for f in plume_tip_uvs.values():
        sheet.shade_cloth_panel(f, crimson, folds=True, ao_top=False, ao_bottom=True)
    sheet.set_px(plume_tip_uvs["north"], 0, 3, C_TRANSPARENT)

    # 2. Chest: Black Undersuit + 16x24 Forged Gunmetal Cuirass + 8x24 Sides + Ash Fur Collar
    dark_cap = sheet.alloc_rect(1, 1)
    sheet.fill_face(dark_cap, dark[4])

    # High-res 16x24 Front Cuirass: black undersuit, forged-steel chestplate, bevelled V-abs, X-buckle belt
    fn = sheet.alloc_rect(16, 24)
    sheet.shade_cloth_panel(fn, dark, folds=True, ao_top=True, ao_bottom=True)
    # Upper forged gunmetal chestplate (ry=2..8) with V-neck cutout & anisotropic metallic sheen
    for ry in range(2, 9):
        for rx in range(2, 14):
            if ry == 2 and 6 <= rx <= 9:
                continue
            cx = abs(rx - 7.5)
            if ry == 2:
                c = steel[0] if cx >= 2.5 else steel[1]
            elif ry == 8:
                c = C_SOOT_GRIME if cx < 3.5 else steel[4]
            elif rx in (2, 13):
                c = steel[4]
            elif rx in (7, 8):
                c = steel[4] if ry >= 4 else steel[3]
            elif 3 <= ry <= 4 and 2.5 <= cx <= 4.2:
                c = steel[1]
            elif ry == 3 and rx in (4, 11):
                c = steel[0]
            elif ry in (5, 6) and cx < 4.5:
                c = steel[2]
            else:
                c = steel[3]
            sheet.set_px(fn, rx, ry, c)
    # Corner rivets & paired dark+bright battle scratches
    for rx, ry in ((3, 3), (12, 3), (3, 7), (12, 7)):
        sheet.set_px(fn, rx, ry, steel[0])
    sheet.set_px(fn, 5, 5, steel[4])
    sheet.set_px(fn, 6, 5, steel[0])
    sheet.set_px(fn, 10, 6, steel[4])
    sheet.set_px(fn, 11, 7, steel[0])
    # Segmented lower abdominal V-plates (ry=9..13) with top specular lip & dark seam
    for ry, (x0, x1) in ((9, (4, 12)), (10, (4, 12)), (11, (5, 11)), (12, (5, 11)), (13, (6, 10))):
        for rx in range(x0, x1):
            if ry in (10, 12):
                sheet.set_px(fn, rx, ry, steel[4])
            elif rx in (x0, x1 - 1):
                sheet.set_px(fn, rx, ry, steel[3])
            elif ry in (9, 11) and rx in (7, 8):
                sheet.set_px(fn, rx, ry, steel[0])
            elif ry in (9, 11):
                sheet.set_px(fn, rx, ry, steel[1])
            else:
                sheet.set_px(fn, rx, ry, steel[2])
    # Stitched brown leather waist straps + throwing knife hilts
    for ry in (9, 10, 12, 13):
        for rx in (0, 1, 2, 13, 14, 15):
            sheet.set_px(fn, rx, ry, leather[1 if ry in (9, 12) else 3])
        sheet.set_px(fn, 1, ry, steel[1] if ry in (9, 12) else leather[4])
        sheet.set_px(fn, 14, ry, steel[1] if ry in (9, 12) else leather[4])
    for rx, ry in ((4, 13), (4, 14), (11, 13), (11, 14)):
        sheet.set_px(fn, rx, ry, steel[0] if ry == 13 else dark[0])
    # Leather belt (ry=16..19) + bevelled forged-steel X-buckle + detailed pouches
    for ry in range(16, 20):
        sheet.hline(fn, ry, leather[1 if ry == 16 else (4 if ry == 19 else 2)])
    for ry in range(16, 20):
        for rx in range(6, 10):
            sheet.set_px(fn, rx, ry, dark[4])
    for rx, ry in ((6, 16), (9, 16), (7, 17), (8, 17), (7, 18), (8, 18), (6, 19), (9, 19)):
        sheet.set_px(fn, rx, ry, steel[0 if ry == 17 else (1 if ry <= 18 else 2)])
    for rx in (1, 2, 3, 12, 13, 14):
        for ry in range(17, 21):
            sheet.set_px(fn, rx, ry, leather[0 if ry == 17 else (4 if ry == 20 else 2)])
    sheet.set_px(fn, 2, 18, brass[0])
    sheet.set_px(fn, 13, 18, brass[0])

    # 8x24 Torso Sides: charcoal undersuit, steel plate side bevels, thin straps & sculpted hip pouch
    body_side = sheet.alloc_rect(8, 24)
    sheet.shade_cloth_panel(body_side, dark, folds=True, ao_top=True, ao_bottom=True)
    for ry in range(2, 9):
        sheet.set_px(body_side, 0, ry, steel[3 if ry <= 6 else 4])
        sheet.set_px(body_side, 7, ry, steel[3 if ry <= 6 else 4])
    sheet.set_px(body_side, 0, 3, steel[0])
    sheet.set_px(body_side, 7, 3, steel[1])
    for ry in (9, 10, 12, 13):
        sheet.hline(body_side, ry, leather[1 if ry in (9, 12) else 3])
        sheet.set_px(body_side, 3, ry, steel[1] if ry in (9, 12) else dark[4])
        sheet.set_px(body_side, 4, ry, steel[2] if ry in (9, 12) else dark[4])
    for ry in range(16, 20):
        sheet.hline(body_side, ry, leather[1 if ry == 16 else (4 if ry == 19 else 2)])
    for ry in range(17, 22):
        for rx in range(2, 6):
            sheet.set_px(body_side, rx, ry, leather[0 if ry == 17 else (4 if ry == 21 else 2)])
    sheet.set_px(body_side, 3, 19, brass[0])
    sheet.set_px(body_side, 4, 19, brass[1])

    # Backplate (forged gunmetal + spine ridge + corner rivets + grime) + belt
    fs = sheet.alloc_rect(8, 12)
    sheet.shade_cloth_panel(fs, dark, folds=True, ao_top=True, ao_bottom=True)
    for ry in range(1, 7):
        for rx in range(1, 7):
            if rx in (1, 6) or ry == 6:
                c = steel[3 if ry < 6 else 4]
            elif rx in (2, 5) and ry in (2, 3):
                c = steel[1]
            else:
                c = steel[2]
            sheet.set_px(fs, rx, ry, c)
    sheet.vline(fs, 3, steel[0], 1, 5)
    sheet.vline(fs, 4, steel[4], 1, 6)
    sheet.set_px(fs, 1, 1, steel[0])
    sheet.set_px(fs, 6, 1, steel[0])
    sheet.set_px(fs, 2, 5, C_SOOT_GRIME)
    sheet.set_px(fs, 5, 5, steel[4])
    sheet.hline(fs, 8, leather[1])
    sheet.hline(fs, 9, leather[3])
    body_uvs = {"up": dark_cap, "down": helm_down, "north": fn, "south": fs, "east": body_side, "west": body_side}

    # Muted Ash-Grey Fur Collar (shaggy tuft shading + dark root AO + open throat notch)
    collar_fb = sheet.alloc_rect(10, 3)
    collar_side = sheet.alloc_rect(6, 3)
    collar_north = sheet.alloc_rect(10, 3)
    for r in (collar_fb, collar_side, collar_north):
        w_r = r[2]
        for ry in range(3):
            for rx in range(w_r):
                if ry == 2 and (rx + ry) % 2 == 0:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == 0:
                    sheet.set_px(r, rx, ry, fur_hi[3 if rx % 3 == 0 else 2])
                elif ry == 1:
                    sheet.set_px(r, rx, ry, fur_hi[0 if (rx + 1) % 4 == 0 else (1 if rx % 2 == 0 else 2)])
                else:
                    sheet.set_px(r, rx, ry, fur_hi[1 if rx % 3 == 1 else 2])
    for rx in range(3, 7):
        for ry in range(3):
            sheet.set_px(collar_north, rx, ry, C_TRANSPARENT)
    collar_uvs = {"up": helm_down, "down": helm_down, "north": collar_north, "south": collar_fb, "east": collar_side, "west": collar_side}

    # 3. Arms: 8x24 High-Res Sleeves, Bicep Strap & 3-Lame Steel Vambraces + 8x8 Forged Pauldrons
    arm_fb = sheet.alloc_rect(8, 24)
    arm_side = sheet.alloc_rect(8, 24)
    for is_side, r in ((False, arm_fb), (True, arm_side)):
        sheet.shade_cloth_panel(r, dark, folds=True, ao_top=True, ao_bottom=True)
        # Crisp thin leather bicep strap + neat 1x2 buckle
        sheet.hline(r, 8, leather[1])
        sheet.hline(r, 9, leather[3])
        sheet.set_px(r, 3, 8, steel[0])
        sheet.set_px(r, 3, 9, steel[2])
        # 3-lame overlapping forged-steel forearm vambrace (ry=14..21)
        for ry in range(14, 22):
            if ry in (16, 19, 21):
                sheet.hline(r, ry, steel[4])
                continue
            is_lip = ry in (14, 17, 20)
            for rx in range(8):
                if rx in (0, 7):
                    c = steel[4]
                elif rx in (1, 6):
                    c = steel[3]
                elif rx in (2, 3) and is_lip:
                    c = steel[0]
                elif rx in (2, 3, 4):
                    c = steel[1 if is_lip or rx == 3 else 2]
                else:
                    c = steel[2]
                sheet.set_px(r, rx, ry, c)
        if is_side:
            for ry in (16, 19):
                sheet.set_px(r, 0, ry, leather[2])
                sheet.set_px(r, 7, ry, leather[2])
            sheet.set_px(r, 4, 18, steel[0])
            sheet.set_px(r, 5, 17, steel[4])
        # Dark leather combat gloves (ry=22..23)
        sheet.hline(r, 22, dark[3])
        sheet.hline(r, 23, dark[4])
        if not is_side:
            sheet.set_px(r, 2, 22, steel[3])
            sheet.set_px(r, 5, 22, steel[3])
    arm_uvs = {"up": dark_cap, "down": dark_cap, "north": arm_fb, "south": arm_fb, "east": arm_side, "west": arm_side}

    # 8x8 2-tier forged-steel pauldrons (cylindrical gradient, rivets, overlap seam, soot grime)
    sh_side = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            if ry == 4:
                c = steel[4]
            elif ry == 7:
                c = dark[4]
            elif rx in (0, 7):
                c = steel[4] if ry >= 5 else steel[3]
            elif ry == 0:
                c = steel[0] if 2 <= rx <= 5 else steel[1]
            elif ry in (1, 2):
                c = steel[1] if 2 <= rx <= 4 else steel[2]
            elif ry == 3:
                c = steel[2] if 1 <= rx <= 6 else steel[3]
            elif ry == 5:
                c = steel[1] if 2 <= rx <= 5 else steel[2]
            else:
                c = C_SOOT_GRIME if rx in (2, 5) else steel[3]
            sheet.set_px(sh_side, rx, ry, c)
    for rx, ry in ((1, 1), (6, 1), (1, 5), (6, 5)):
        sheet.set_px(sh_side, rx, ry, steel[0])
    sh_side_scratch = ((2, 3, steel[4]), (3, 2, steel[0]))
    for sx, sy, sc in sh_side_scratch:
        sheet.set_px(sh_side, sx, sy, sc)

    sh_up = sheet.alloc_rect(8, 8)
    for ry in range(8):
        for rx in range(8):
            if rx in (0, 7) or ry in (0, 7):
                c = steel[3]
            elif 2 <= rx <= 5 and 2 <= ry <= 4:
                c = steel[1]
            else:
                c = steel[2]
            sheet.set_px(sh_up, rx, ry, c)
    sheet.set_px(sh_up, 1, 1, steel[0])
    sheet.set_px(sh_up, 6, 1, steel[0])
    sheet.set_px(sh_up, 2, 5, steel[4])
    sheet.set_px(sh_up, 3, 6, steel[0])
    sh_uvs = {"up": sh_up, "down": sh_up, "north": sh_side, "south": sh_side, "east": sh_side, "west": sh_side}

    # 4. Legs: High-res 8x24 Front & Side Faces + 4x12 Back
    ln = sheet.alloc_rect(8, 24)
    sheet.shade_cloth_panel(ln, dark, folds=True, ao_top=True, ao_bottom=True)
    # 2 V-shaped thigh chevron lames (ry=2..3 and ry=5..6)
    for base_y in (2, 5):
        for rx in range(1, 7):
            cx = abs(rx - 3.5)
            y_off = 1 if cx < 1.5 else 0
            sheet.set_px(ln, rx, base_y + y_off, steel[0 if cx < 1.0 else (1 if cx < 2.0 else 3)])
            sheet.set_px(ln, rx, base_y + y_off + 1, steel[4])
    # Faceted diamond knee poleyn (ry=8..13)
    for ry, (x0, x1) in ((8, (2, 6)), (9, (1, 7)), (10, (1, 7)), (11, (1, 7)), (12, (2, 6)), (13, (2, 6))):
        for rx in range(x0, x1):
            if ry in (8, 13) or rx in (x0, x1 - 1):
                c = steel[4] if ry == 13 else steel[3]
            elif rx == 3:
                c = steel[0] if ry in (9, 10) else steel[1]
            elif rx == 4:
                c = steel[1] if ry in (9, 10) else steel[2]
            else:
                c = steel[2]
            sheet.set_px(ln, rx, ry, c)
    sheet.set_px(ln, 3, 12, C_SOOT_GRIME)
    # Tall anatomical shin greave (ry=14..23) with sharp center ridge & scuffing
    for ry in range(14, 24):
        for rx in range(1, 7):
            if rx in (1, 6):
                c = steel[4]
            elif rx == 3:
                c = steel[0 if ry <= 19 else 1]
            elif rx == 4:
                c = steel[1 if ry <= 19 else 2]
            else:
                c = steel[3 if ry >= 21 else 2]
            sheet.set_px(ln, rx, ry, c)
    sheet.set_px(ln, 2, 17, steel[4])
    sheet.set_px(ln, 3, 18, steel[0])
    sheet.set_px(ln, 2, 22, C_SOOT_GRIME)
    sheet.set_px(ln, 5, 22, C_SOOT_GRIME)

    # 8x24 Leg Sides: matching thigh chevron wraps, curved knee-wing + straps, tapered shin greaves
    leg_side = sheet.alloc_rect(8, 24)
    sheet.shade_cloth_panel(leg_side, dark, folds=True, ao_top=True, ao_bottom=True)
    for base_y in (2, 5):
        for rx in range(1, 7):
            sheet.set_px(leg_side, rx, base_y, steel[1 if 2 <= rx <= 5 else 3])
            sheet.set_px(leg_side, rx, base_y + 1, steel[4])
    # Curved side knee-wing (rx=2..5, ry=9..12) + thin leather knee straps
    for ry in (10, 11):
        for rx in (0, 1, 6, 7):
            sheet.set_px(leg_side, rx, ry, leather[2 if ry == 10 else 3])
    for ry in range(9, 13):
        for rx in range(2, 6):
            sheet.set_px(leg_side, rx, ry, steel[1 if ry == 9 else (4 if ry == 12 else 2)])
    sheet.set_px(leg_side, 3, 10, steel[0])
    # Tapered shin greave side wrap (ry=14..23) + thin rear straps & buckles
    for ry in range(14, 24):
        for rx in range(1, 7):
            if rx in (1, 6):
                c = steel[4]
            elif rx in (3, 4) and ry <= 20:
                c = steel[2]
            else:
                c = steel[3]
            sheet.set_px(leg_side, rx, ry, c)
    for ry in (17, 21):
        sheet.set_px(leg_side, 0, ry, leather[2])
        sheet.set_px(leg_side, 7, ry, leather[2])
        sheet.set_px(leg_side, 1, ry, steel[1])
        sheet.set_px(leg_side, 6, ry, steel[1])
    sheet.set_px(leg_side, 3, 22, C_SOOT_GRIME)

    leg_south = sheet.alloc_rect(4, 12)
    sheet.shade_cloth_panel(leg_south, dark, folds=True, ao_top=True, ao_bottom=True)
    sheet.hline(leg_south, 5, leather[2])
    sheet.set_px(leg_south, 1, 5, steel[1])
    sheet.hline(leg_south, 9, leather[3])
    sheet.set_px(leg_south, 2, 9, steel[1])
    leg_uvs = {"up": dark_cap, "down": dark_cap, "north": ln, "south": leg_south, "east": leg_side, "west": leg_side}

    # 5. 8x10 High-Res Sabatons (Steel Ankle Guard + Thin Strap/Buckle + Scuffed Steel Toe Cap)
    boot_north = sheet.alloc_rect(8, 10)
    boot_side = sheet.alloc_rect(8, 10)
    for is_side, r in ((False, boot_north), (True, boot_side)):
        sheet.shade_cloth_panel(r, dark, folds=False, ao_top=False, ao_bottom=True)
        for ry in range(0, 4):
            if ry == 3:
                sheet.hline(r, ry, steel[4])
                continue
            for rx in range(8):
                if rx in (0, 7):
                    c = steel[4]
                elif not is_side and rx in (3, 4):
                    c = steel[0 if ry == 0 else 1]
                elif is_side and ry == 0 and 2 <= rx <= 5:
                    c = steel[1]
                else:
                    c = steel[2 if ry <= 1 else 3]
                sheet.set_px(r, rx, ry, c)
        # Thin leather ankle strap (ry=4..5) with tiny buckle on sides
        sheet.hline(r, 4, leather[2])
        sheet.hline(r, 5, leather[3])
        if is_side:
            sheet.set_px(r, 3, 4, steel[0])
            sheet.set_px(r, 3, 5, steel[2])
        # Boot vamp (ry=6..8) + steel toe cap on front + heavy sole (ry=9)
        for ry in range(6, 9):
            if not is_side:
                for rx in range(1, 7):
                    c = steel[0] if (rx in (3, 4) and ry == 6) else (steel[1] if rx in (3, 4) else (steel[3] if rx in (1, 6) else steel[2]))
                    sheet.set_px(r, rx, ry, c)
            else:
                sheet.hline(r, ry, dark[3 if ry == 6 else 4])
        sheet.hline(r, 9, dark[4])
        sheet.set_px(r, 2, 9, C_SOOT_GRIME)
        sheet.set_px(r, 5, 9, C_SOOT_GRIME)

    boot_south = sheet.alloc_rect(4, 5)
    sheet.shade_cloth_panel(boot_south, dark, folds=False, ao_top=False, ao_bottom=True)
    sheet.hline(boot_south, 1, leather[2])
    sheet.hline(boot_south, 4, dark[4])
    boot_uvs = {"up": dark_cap, "down": dark_cap, "north": boot_north, "south": boot_south, "east": boot_side, "west": boot_side}

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    sheet.shade_cloth_panel(waist_uvs["north"], dark, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_uvs["east"], dark, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    sheet.hline(waist_uvs["north"], 0, leather[2])
    sheet.hline(waist_uvs["east"], 0, leather[2])

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.60),
            make_geo_cube([-4.4, 30.2, -5.6], [8.8, 1.4, 2.2], visor_uvs, rotation=[14, 0, 0], pivot=[0, 31.2, -4.4]),
            make_geo_cube([-5.5, 27.6, -1.2], [1.2, 1.6, 1.6], horn_uvs),
            make_geo_cube([4.3, 27.6, -1.2], [1.2, 1.6, 1.6], horn_uvs),
            make_geo_cube([-1.0, 32.0, -1.0], [2.0, 1.6, 5.2], plume_top_uvs),
            make_geo_cube([-1.2, 28.0, 4.0], [2.4, 4.4, 1.8], plume_mid_uvs, rotation=[18, 0, 0], pivot=[0, 32.2, 4.2]),
            make_geo_cube([-1.0, 24.4, 5.1], [2.0, 3.8, 1.2], plume_tip_uvs, rotation=[26, 0, 0], pivot=[0, 28.2, 5.2]),
        ]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.56),
            make_geo_cube([-4.9, 22.4, -2.9], [9.8, 2.4, 5.8], collar_uvs, inflate=0.25),
        ]},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [
            make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.48),
            make_geo_cube([-8.4, 20.6, -2.1], [4.2, 3.8, 4.2], sh_uvs, inflate=0.52),
        ]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [
            make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.48),
            make_geo_cube([4.2, 20.6, -2.1], [4.2, 3.8, 4.2], sh_uvs, inflate=0.52),
        ]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.48),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.76),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.48),
        ]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.76),
        ]},
    ]
    return bones, sheet


def build_tank_model(tier_stage: int):
    """0 = Goblin Slayer (Mid), 1 = Sanguinary Guard (Late T1), 2 = Commander Dante (Late T2)."""
    if tier_stage == 0:
        return build_goblin_slayer_model()

    sheet = TextureSheet64()
    is_t2 = tier_stage == 2
    gold = RAMP_AURAMITE
    ivory = RAMP_IVORY
    crimson = RAMP_CRIMSON
    black = RAMP_IRON

    # 1. Closed Golden Death Mask of Sanguinius with detailed laurel crown, side ear-vox & rear vents
    helm_uvs = sheet.alloc_box(8, 8, 8)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    # Top crown: sculpted golden dome, central cranial ridge, panel seams & outer temple laurel leaves
    hu = helm_uvs["up"]
    sheet.shade_metal_plate(hu, gold, rivets=True)
    for ry in range(1, 7):
        sheet.set_px(hu, 2, ry, gold[3])
        sheet.set_px(hu, 5, ry, gold[3])
        sheet.set_px(hu, 3, ry, gold[0])
        sheet.set_px(hu, 4, ry, gold[1])
    for ry in (1, 2, 3, 4):
        sheet.set_px(hu, 0, ry, RAMP_LAUREL[0 if ry % 2 == 0 else 2])
        sheet.set_px(hu, 7, ry, RAMP_LAUREL[0 if ry % 2 == 0 else 2])

    # Side plates (east/west): tapered laurel wreath, baroque cranial seam, ear-vox pod & neck-seal
    for f in ("east", "west"):
        hr = helm_uvs[f]
        sheet.shade_metal_plate(hr, gold, rivets=False)
        for rx in range(8):
            sheet.set_px(hr, rx, 0, RAMP_LAUREL[0 if rx % 2 == 0 else 2] if 1 <= rx <= 6 else gold[2])
            sheet.set_px(hr, rx, 1, RAMP_LAUREL[1 if rx % 2 == 1 else 3] if 1 <= rx <= 5 else gold[1])
        sheet.hline(hr, 2, gold[0], 1, 7)
        sheet.hline(hr, 3, gold[4], 1, 7)
        # Circular ear-vox pod centered at (3..4, 4..5)
        for ry in (4, 5):
            sheet.set_px(hr, 2, ry, gold[0])
            sheet.set_px(hr, 5, ry, gold[0])
            sheet.set_px(hr, 3, ry, black[3 if ry == 4 else 4])
            sheet.set_px(hr, 4, ry, black[4])
        sheet.set_px(hr, 1, 6, gold[0])
        sheet.set_px(hr, 6, 6, gold[0])
        sheet.paint_beveled_trim(hr, black, horizontal=True, pos=7, dark_ends=False)

    # Back plate (south): laurel tie-knot, central cranial spine, cooling vents & neck-seal
    hs = helm_uvs["south"]
    sheet.shade_metal_plate(hs, gold, rivets=False)
    for rx in (0, 1, 2, 5, 6, 7):
        sheet.set_px(hs, rx, 0, RAMP_LAUREL[0 if rx % 2 == 0 else 2])
        sheet.set_px(hs, rx, 1, RAMP_LAUREL[1 if rx % 2 == 1 else 3] if rx in (1, 2, 5, 6) else gold[2])
    sheet.set_px(hs, 3, 0, gold[0])
    sheet.set_px(hs, 4, 0, gold[0])
    sheet.set_px(hs, 3, 1, crimson[1])
    sheet.set_px(hs, 4, 1, crimson[2])
    for ry in range(2, 7):
        sheet.set_px(hs, 3, ry, gold[0])
        sheet.set_px(hs, 4, ry, gold[1])
    for ry in (3, 4, 5):
        for rx in (1, 2, 5, 6):
            sheet.set_px(hs, rx, ry, black[4] if ry % 2 == 1 else gold[3])
    sheet.set_px(hs, 1, 6, gold[0])
    sheet.set_px(hs, 6, 6, gold[0])
    sheet.paint_beveled_trim(hs, black, horizontal=True, pos=7, dark_ends=False)

    paint_death_mask_face(sheet, helm_uvs["north"], gold, RAMP_LAUREL, eye_em=is_t2)

    # 2. Chest: Solid Gold Muscle Cuirass + Large White Winged Blood Drop + White Winged Skull Buckle + Central Crimson Tabard
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in ("south", "east", "west"):
        sheet.shade_metal_plate(body_uvs[f], gold, rivets=True)
    sheet.fill_face(body_uvs["up"], gold[4])
    sheet.fill_face(body_uvs["down"], C_TRANSPARENT)

    fn, fs = body_uvs["north"], body_uvs["south"]
    paint_muscle_cuirass(sheet, fn, gold, gold, blood_drop=True, drop_em=is_t2)
    # White Winged Skull Belt Buckle (rows 8..9) + red blood-drop hip charms (rx=0, 7)
    for f in ("north", "south", "east", "west"):
        sheet.hline(body_uvs[f], 8, black[4])
        sheet.hline(body_uvs[f], 9, gold[3])
        sheet.hline(body_uvs[f], 10, gold[4])
    for rx in (1, 2, 5, 6):
        sheet.set_px(fn, rx, 8, ivory[0])
        sheet.set_px(fn, rx, 9, ivory[1])
    sheet.set_px(fn, 3, 8, ivory[0])
    sheet.set_px(fn, 4, 8, ivory[0])
    sheet.set_px(fn, 3, 9, black[4])
    sheet.set_px(fn, 4, 9, ivory[1])
    sheet.set_px(fn, 0, 9, crimson[1])
    sheet.set_px(fn, 7, 9, crimson[1])

    sheet.paint_beveled_trim(fs, gold, horizontal=True, pos=0, start=1, end=7)
    if is_t2:
        # Sculpted golden back cuirass: shoulder blades, central spine seam, rivets, crimson blood-drop accent
        for rx in (1, 2, 5, 6):
            sheet.set_px(fs, rx, 1, gold[0])
            sheet.set_px(fs, rx, 2, gold[1])
            sheet.set_px(fs, rx, 3, gold[2])
            sheet.set_px(fs, rx, 4, gold[3])
        sheet.set_px(fs, 3, 1, gold[3])
        sheet.set_px(fs, 4, 1, gold[4])
        sheet.set_px(fs, 3, 2, crimson[1])
        sheet.set_px(fs, 4, 2, crimson[2])
        sheet.set_px(fs, 3, 3, crimson[0])
        sheet.set_px(fs, 4, 3, crimson[1])
        sheet.set_px(fs, 3, 4, crimson[2])
        sheet.set_px(fs, 4, 4, crimson[3])
        for ry in (5, 6, 7):
            sheet.set_px(fs, 3, ry, gold[3])
            sheet.set_px(fs, 4, ry, gold[4])
        for rx in (2, 5):
            sheet.set_px(fs, rx, 5, gold[0])
            sheet.set_px(fs, rx, 6, gold[1])
        for rx in (1, 6):
            sheet.set_px(fs, rx, 5, gold[2])
            sheet.set_px(fs, rx, 6, gold[2])
        sheet.hline(fs, 7, gold[4], 1, 7)
    else:
        for ry in range(1, 7):
            sheet.set_px(fs, 2, ry, gold[0])
            sheet.set_px(fs, 5, ry, gold[0])

    # 3. Solid Gold Power Arms with Black Ribbed Joints + Asymmetric Iconic Dante Pauldrons
    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.shade_metal_plate(r, gold, rivets=True)
        sheet.hline(r, 4, black[4])
        sheet.hline(r, 5, black[3])
        sheet.hline(r, 8, black[4])
        sheet.hline(r, 9, gold[0])
        sheet.hline(r, 11, gold[4])
    sheet.fill_face(arm_uvs["up"], gold[4])
    sheet.fill_face(arm_uvs["down"], gold[4])

    # Right Pauldron: Crimson Dome + Black Outer Trim + White Skull + White "DANTE" Parchment Banner
    sh_r_uvs = alloc_symmetric_box(sheet, 4, 4, 4)
    for f in sh_r_uvs.values():
        sheet.shade_cloth_panel(f, crimson, folds=False, ao_top=False, ao_bottom=True)
    sheet.border_rect(sh_r_uvs["up"], black[4])
    for f in ("north", "south", "east", "west"):
        r = sh_r_uvs[f]
        sheet.paint_beveled_trim(r, black, horizontal=True, pos=0)
        sheet.paint_beveled_trim(r, black, horizontal=True, pos=3)
        sheet.set_px(r, 0, 1, black[4])
        sheet.set_px(r, 3, 1, black[4])
        sheet.set_px(r, 1, 1, ivory[0])
        sheet.set_px(r, 2, 1, ivory[1])
        sheet.hline(r, 2, ivory[0])  # "DANTE" white scroll banner
        sheet.set_px(r, 1, 2, black[4])

    # Left Pauldron: Black-trimmed Gold Pauldron + Large Sculpted White Angelic Wing
    sh_l_uvs = alloc_symmetric_box(sheet, 4, 4, 4)
    for f in sh_l_uvs.values():
        sheet.shade_metal_plate(f, gold, rivets=False)
    sheet.fill_face(sh_l_uvs["up"], ivory[0])
    sheet.border_rect(sh_l_uvs["up"], black[4])
    for f in ("north", "south", "east", "west"):
        r = sh_l_uvs[f]
        sheet.paint_beveled_trim(r, black, horizontal=True, pos=0)
        sheet.paint_beveled_trim(r, black, horizontal=True, pos=3)
        sheet.set_px(r, 1, 1, ivory[0])
        sheet.set_px(r, 2, 1, ivory[0])
        sheet.set_px(r, 1, 2, ivory[1])
        sheet.set_px(r, 2, 2, ivory[0])

    # 4. Solid Gold Power Greaves with High-Detail 3D Sculpted Kneepads & Ruby Belt Buckle
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_metal_plate(f, gold, rivets=True)
    for f in ("east", "west", "south"):
        sheet.hline(leg_uvs[f], 5, black[4])

    knee_uvs = alloc_symmetric_box(sheet, 6, 6, 2)
    kn = knee_uvs["north"]
    for ry in range(6):
        for rx in range(6):
            if rx in (0, 5) or ry in (0, 5):
                sheet.set_px(kn, rx, ry, black[4])
            elif rx == 1 or ry == 1:
                sheet.set_px(kn, rx, ry, gold[0])
            elif rx == 4 and ry == 4:
                sheet.set_px(kn, rx, ry, gold[3])
            elif rx == 4 or ry == 4:
                sheet.set_px(kn, rx, ry, gold[2])
            else:
                sheet.set_px(kn, rx, ry, gold[1])
    # Sculpted bevel highlights & central 2x2 crimson Blood Drop gem (glows on T2)
    sheet.set_px(kn, 1, 1, gold[0])
    sheet.set_px(kn, 4, 1, gold[1])
    sheet.set_px(kn, 1, 4, gold[1])
    sheet.set_px(kn, 4, 4, gold[3])
    gem_hi = C_EMBER_CORE if is_t2 else crimson[0]
    gem_mid = C_EMBER_HI if is_t2 else crimson[1]
    sheet.set_px(kn, 2, 2, gem_hi, emissive=is_t2)
    sheet.set_px(kn, 3, 2, gem_mid, emissive=is_t2)
    sheet.set_px(kn, 2, 3, gem_mid, emissive=is_t2)
    sheet.set_px(kn, 3, 3, crimson[2] if not is_t2 else C_EMBER_RED, emissive=is_t2)
    for f in ("east", "west"):
        sheet.shade_metal_plate(knee_uvs[f], gold, rivets=False)
        sheet.vline(knee_uvs[f], 1, black[4])
    sheet.fill_face(knee_uvs["up"], gold[0])
    sheet.fill_face(knee_uvs["down"], black[4])

    buckle_uvs = alloc_symmetric_box(sheet, 6, 4, 1)
    bn = buckle_uvs["north"]
    for ry in range(4):
        for rx in range(6):
            if rx in (0, 5) and ry in (0, 3):
                sheet.set_px(bn, rx, ry, black[4])
            elif ry == 0 or rx in (0, 5):
                sheet.set_px(bn, rx, ry, gold[0])
            elif ry == 3:
                sheet.set_px(bn, rx, ry, gold[2])
            else:
                sheet.set_px(bn, rx, ry, gold[1])
    sheet.set_px(bn, 2, 1, gem_hi, emissive=is_t2)
    sheet.set_px(bn, 3, 1, gem_mid, emissive=is_t2)
    sheet.set_px(bn, 2, 2, gem_mid, emissive=is_t2)
    sheet.set_px(bn, 3, 2, gem_mid, emissive=is_t2)
    sheet.fill_face(buckle_uvs["up"], gold[0])
    sheet.fill_face(buckle_uvs["down"], gold[3])
    sheet.fill_face(buckle_uvs["east"], gold[2])
    sheet.fill_face(buckle_uvs["west"], gold[2])

    # High-resolution 8x10 armored sabatons + sculpted 3D toe-cap
    boot_uvs = alloc_symmetric_box(sheet, 8, 10, 8)
    boot_uvs["north"] = sheet.alloc_rect(8, 10)
    sheet.fill_face(boot_uvs["up"], gold[4])
    sheet.fill_face(boot_uvs["down"], black[4])
    for f in ("north", "south", "east"):
        r = boot_uvs[f]
        for ry in range(10):
            for rx in range(8):
                if ry == 0:
                    c = black[4]
                elif ry == 1:
                    c = gold[0] if rx in (1, 6) else black[3]
                elif ry == 9:
                    c = black[4] if rx % 2 == 0 else black[3]
                elif ry == 5 and (f != "north" or rx in (0, 1, 6, 7)):
                    c = black[4]
                elif ry == 4 and f == "north" and rx in (2, 5):
                    c = black[4]
                else:
                    dist = abs(rx - 3.5)
                    if dist < 1.0:
                        c = gold[0] if ry in (2, 3, 6, 7) else gold[1]
                    elif dist < 2.0:
                        c = gold[1] if ry < 7 else gold[2]
                    elif dist < 3.0:
                        c = gold[2]
                    else:
                        c = gold[3] if ry < 8 else gold[4]
                sheet.set_px(r, rx, ry, c)
    # Front crimson gem/stud on sabaton shin plate
    bn_ft = boot_uvs["north"]
    sheet.set_px(bn_ft, 3, 3, gem_hi, emissive=is_t2)
    sheet.set_px(bn_ft, 4, 3, gem_mid, emissive=is_t2)
    sheet.set_px(bn_ft, 3, 4, gem_mid, emissive=is_t2)
    sheet.set_px(bn_ft, 4, 4, crimson[2] if not is_t2 else C_EMBER_RED, emissive=is_t2)

    toe_uvs = alloc_symmetric_box(sheet, 6, 4, 2)
    tn = toe_uvs["north"]
    for ry in range(4):
        for rx in range(6):
            if ry == 3:
                c = black[4]
            elif rx in (0, 5):
                c = gold[3] if ry > 0 else gold[2]
            elif ry == 0:
                c = gold[0] if rx in (2, 3) else gold[1]
            elif rx in (2, 3):
                c = gold[0] if ry == 1 else gold[1]
            else:
                c = gold[1] if ry == 1 else gold[2]
            sheet.set_px(tn, rx, ry, c)
    sheet.fill_face(toe_uvs["up"], gold[0])
    sheet.fill_face(toe_uvs["down"], black[4])
    sheet.fill_face(toe_uvs["east"], gold[2])
    sheet.fill_face(toe_uvs["west"], gold[2])

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    waist_uvs["north"] = sheet.alloc_rect(8, 5)
    for f in ("north", "south", "east"):
        sheet.shade_metal_plate(waist_uvs[f], black, rivets=False)
        sheet.hline(waist_uvs[f], 0, gold[1])
        sheet.hline(waist_uvs[f], 4, gold[3])
    wn = waist_uvs["north"]
    # Sculpted golden front buckle with 2x2 crimson ruby gem (glows on T2)
    for ry in (1, 2, 3):
        for rx in range(2, 6):
            sheet.set_px(wn, rx, ry, gold[0 if ry == 1 or rx in (2, 5) else 1])
    gem_hi = C_EMBER_CORE if is_t2 else crimson[0]
    gem_mid = C_EMBER_HI if is_t2 else crimson[1]
    sheet.set_px(wn, 3, 1, gem_hi, emissive=is_t2)
    sheet.set_px(wn, 4, 1, gem_mid, emissive=is_t2)
    sheet.set_px(wn, 3, 2, gem_mid, emissive=is_t2)
    sheet.set_px(wn, 4, 2, gem_mid, emissive=is_t2)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(waist_uvs["down"], C_TRANSPARENT)

    gorget_fb = sheet.alloc_rect(9, 2)
    gorget_side = sheet.alloc_rect(5, 2)
    gorget_cap = sheet.alloc_rect(9, 5)
    sheet.fill_face(gorget_cap, C_TRANSPARENT)
    sheet.shade_metal_plate(gorget_fb, gold)
    sheet.shade_metal_plate(gorget_side, gold)
    sheet.paint_beveled_trim(gorget_fb, gold, horizontal=True, pos=0)
    sheet.paint_beveled_trim(gorget_side, gold, horizontal=True, pos=0)
    gorget_north = sheet.alloc_rect(9, 2)
    sheet.fill_face(gorget_north, C_TRANSPARENT)
    collar_uvs = {"up": gorget_cap, "down": gorget_cap, "north": gorget_north, "south": gorget_fb, "east": gorget_side, "west": gorget_side}

    # Adrenal Respirator Tubes on lower jaw cheeks (dark ribbed gunmetal per Sanguinius mask)
    resp_uvs = alloc_symmetric_box(sheet, 1, 2, 2)
    for f in resp_uvs.values():
        sheet.shade_metal_plate(f, black, rivets=False)
    sheet.hline(resp_uvs["east"], 0, black[2])
    sheet.hline(resp_uvs["east"], 1, black[4])

    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.62),
        make_geo_cube([-4.9, 24.1, -3.5], [1.0, 2.2, 2.2], resp_uvs),
        make_geo_cube([3.9, 24.1, -3.5], [1.0, 2.2, 2.2], resp_uvs),
    ]
    if not is_t2:
        crest_uvs = alloc_symmetric_box(sheet, 2, 2, 7)
        for f in crest_uvs.values():
            sheet.shade_metal_plate(f, gold, rivets=False)
        sheet.hline(crest_uvs["east"], 1, crimson[1])
        sheet.paint_beveled_trim(crest_uvs["up"], ivory, horizontal=False, pos=0)
        head_cubes.append(make_geo_cube([-1, 32.3, -3.5], [2, 2.2, 7], crest_uvs))
    else:
        # Commander Dante Arched Iron Halo with 5 radiating golden sun-spikes behind/above crown
        halo_uvs = alloc_symmetric_box(sheet, 1, 3, 1)
        for f in halo_uvs.values():
            sheet.fill_face(f, gold[1])
        sheet.fill_face(halo_uvs["up"], C_SOLAR_CORE, emissive=True)
        sheet.set_px(halo_uvs["north"], 0, 0, C_SOLAR_CORE, emissive=True)
        sheet.set_px(halo_uvs["north"], 0, 1, C_SOLAR_HI, emissive=True)
        head_cubes.extend([
            make_geo_cube([-4.8, 30.8, 1.2], [1.0, 2.8, 1.0], halo_uvs),
            make_geo_cube([3.8, 30.8, 1.2], [1.0, 2.8, 1.0], halo_uvs),
            make_geo_cube([-4.0, 33.4, 1.2], [8.0, 1.1, 1.0], halo_uvs),
            make_geo_cube([-5.4, 32.8, 1.2], [1.2, 1.6, 1.0], halo_uvs),
            make_geo_cube([-3.2, 34.4, 1.2], [1.1, 2.0, 1.0], halo_uvs),
            make_geo_cube([-0.6, 34.6, 1.2], [1.2, 2.5, 1.0], halo_uvs),
            make_geo_cube([2.1, 34.4, 1.2], [1.1, 2.0, 1.0], halo_uvs),
            make_geo_cube([4.2, 32.8, 1.2], [1.2, 1.6, 1.0], halo_uvs),
        ])

    body_cubes = [
        make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.58),
        make_geo_cube([-4.6, 22.8, -2.6], [9.2, 2.2, 5.2], collar_uvs, inflate=0.28),
        make_geo_cube([-1.6, 11.75, -2.82], [3.2, 1.9, 0.55], buckle_uvs),
    ]
    right_arm_cubes = [
        make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.48),
        make_geo_cube([-8.5, 20.3, -2.1], [4.2, 4.2, 4.2], sh_r_uvs, inflate=0.68),
    ]
    left_arm_cubes = [
        make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.48),
        make_geo_cube([4.3, 20.3, -2.1], [4.2, 4.2, 4.2], sh_l_uvs, inflate=0.68),
    ]
    left_boot_cubes = [
        make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.78),
        make_geo_cube([0.1, 0.0, -3.15], [3.8, 2.2, 0.65], toe_uvs),
    ]
    right_boot_cubes = [
        make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.78),
        make_geo_cube([-3.9, 0.0, -3.15], [3.8, 2.2, 0.65], toe_uvs),
    ]

    if is_t2:
        # 2-tier Asymmetric Dante Pauldrons (Right: crimson/black + scroll, Left: black + white wing)
        flange_r_uvs = alloc_symmetric_box(sheet, 5, 2, 5)
        for f in flange_r_uvs.values():
            sheet.shade_cloth_panel(f, crimson, folds=False, ao_top=False, ao_bottom=True)
        sheet.border_rect(flange_r_uvs["up"], black[4])
        sheet.paint_beveled_trim(flange_r_uvs["north"], black, horizontal=True, pos=0)
        sheet.hline(flange_r_uvs["north"], 1, ivory[0])

        flange_l_uvs = alloc_symmetric_box(sheet, 5, 2, 5)
        for f in flange_l_uvs.values():
            sheet.shade_metal_plate(f, ivory, rivets=False)
        sheet.border_rect(flange_l_uvs["up"], black[4])
        sheet.paint_beveled_trim(flange_l_uvs["north"], black, horizontal=True, pos=0)

        right_arm_cubes.append(make_geo_cube([-9.0, 23.0, -2.5], [4.8, 2.2, 5.0], flange_r_uvs))
        left_arm_cubes.append(make_geo_cube([4.2, 23.0, -2.5], [4.8, 2.2, 5.0], flange_l_uvs))

        conduit_uvs = alloc_symmetric_box(sheet, 1, 3, 2)
        sheet.paint_all_faces(conduit_uvs, gold[4])
        sheet.set_px(conduit_uvs["east"], 0, 1, C_SOLAR_HI, emissive=True)
        sheet.set_px(conduit_uvs["east"], 1, 1, C_SOLAR_CORE, emissive=True)
        sheet.set_px(conduit_uvs["north"], 0, 1, C_SOLAR_HI, emissive=True)
        sheet.fill_face(conduit_uvs["up"], gold[0])
        left_boot_cubes.append(make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs))
        right_boot_cubes.append(make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs))

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": body_cubes},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.48),
            make_geo_cube([0.3, 6.0, -2.8], [3.4, 2.6, 0.75], knee_uvs),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.48),
            make_geo_cube([-3.7, 6.0, -2.8], [3.4, 2.6, 0.75], knee_uvs),
        ]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


# ==============================================================================
# BERSERKER LINE:
#   gladiator (0, Mid): Spartan Helm + Sculpted Bronze Muscle Cuirass + Manica/Galerus
#   bloodsand_champion (1, Late T1): Alcides (Shortened Full-Face Shroud + Chains + Crimson Scarred Chest)
#   crimson_paragon (2, Late T2): Avenger Alcides (Nemean Golden Lion Pelt Mantle + Double Chains + Glowing Scar & Eyes)
# ==============================================================================
def build_alcides_model(is_t2: bool):
    """Fate/strange Fake Alcides (T1 = Chain-Bound Shroud, T2 = Nemean Lion Pelt & Emissive Scar/Eyes)."""
    sheet = TextureSheet64()
    skin = RAMP_ALCIDES_SKIN
    shroud = RAMP_ALCIDES_SHROUD
    hair = RAMP_ALCIDES_HAIR
    pelt = RAMP_ALCIDES_PELT
    chain = RAMP_SILVER_STEEL

    # 1. Shortened Full-Face Shroud (16x16 high-res front face for razor-narrow slit) + hair & hollow forged chains
    helm_uvs = sheet.alloc_box(8, 8, 8)
    hu = helm_uvs["up"]
    sheet.shade_cloth_panel(hu, shroud, folds=True, ao_top=True, ao_bottom=True)
    for ry in range(8):
        for rx in range(8):
            if rx in (0, 7) or ry in (0, 7):
                sheet.set_px(hu, rx, ry, shroud[4])
            elif (rx + ry) % 4 == 1:
                sheet.set_px(hu, rx, ry, shroud[1])
            elif (rx + ry) % 4 == 3:
                sheet.set_px(hu, rx, ry, shroud[3])
    # Subtle center-back cloth seam & dark overhang along front edge
    sheet.vline(hu, 3, shroud[3], 1, 7)
    sheet.vline(hu, 4, shroud[4], 1, 7)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    helm_uvs["north"] = sheet.alloc_rect(16, 16)
    paint_alcides_shroud_face(sheet, helm_uvs["north"], shroud, pelt, chain, is_t2)

    # Back: upper dark shroud cowl + long dark hair strands down neck
    hs = helm_uvs["south"]
    sheet.shade_cloth_panel(hs, hair, folds=True, ao_top=True, ao_bottom=True)
    for ry in (0, 1, 2):
        sheet.hline(hs, ry, shroud[1 if ry == 1 else 2])
    sheet.paint_beveled_trim(hs, pelt, horizontal=True, pos=3, dark_ends=False)
    for rx in (1, 3, 5, 6):
        sheet.vline(hs, rx, hair[0 if rx in (1, 5) else 1], 4, 8)

    # Sides: shroud covering front cheek/ear + flowing hair toward back + golden shroud edge
    for f, shroud_cols in (("east", (4, 5, 6, 7)), ("west", (0, 1, 2, 3))):
        r = helm_uvs[f]
        sheet.shade_cloth_panel(r, hair, folds=True, ao_top=True, ao_bottom=True)
        for ry in range(8):
            for rx in range(8):
                if ry <= 2 or rx in shroud_cols:
                    sheet.set_px(r, rx, ry, shroud[2 if (rx + ry) % 3 else 1])
            if ry == 7:
                for rx in shroud_cols:
                    sheet.set_px(r, rx, 7, pelt[1])

    # 2x UV-density hollow interlocking forged steel chains (oval links with transparent centers)
    chain_empty = sheet.alloc_rect(1, 1)
    sheet.fill_face(chain_empty, C_TRANSPARENT)

    chain_fb = sheet.alloc_rect(18, 3)
    for rx in range(18):
        m = rx % 4
        if m == 0:
            cols = (chain[0], chain[1], chain[2])
        elif m == 1:
            cols = (chain[1], C_TRANSPARENT, chain[3])
        elif m == 2:
            cols = (chain[2], chain[3], chain[4])
        else:
            cols = (C_TRANSPARENT, chain[0], C_TRANSPARENT)
        for ry, col in enumerate(cols):
            sheet.set_px(chain_fb, rx, ry, col)
    head_chain_uvs = {
        "up": chain_empty, "down": chain_empty,
        "north": chain_fb, "south": chain_fb, "east": chain_fb, "west": chain_fb,
    }
    neck_chain_uvs = head_chain_uvs

    drop_fb = sheet.alloc_rect(3, 12)
    for ry in range(12):
        m = ry % 4
        if m == 0:
            cols = (chain[0], chain[1], chain[2])
        elif m == 1:
            cols = (chain[1], C_TRANSPARENT, chain[3])
        elif m == 2:
            cols = (chain[2], chain[3], chain[4])
        else:
            cols = (C_TRANSPARENT, chain[0], C_TRANSPARENT)
        for rx, col in enumerate(cols):
            sheet.set_px(drop_fb, rx, ry, col)
    mask_drop_chain_uvs = {
        "up": chain_empty, "down": chain_empty,
        "north": drop_fb, "south": drop_fb, "east": drop_fb, "west": drop_fb,
    }

    hair_lock_uvs = alloc_symmetric_box(sheet, 6, 5, 1)
    for f in hair_lock_uvs.values():
        sheet.shade_cloth_panel(f, hair, folds=True, ao_top=True, ao_bottom=True)
    for rx in (0, 2, 5):
        sheet.set_px(hair_lock_uvs["north"], rx, 4, C_TRANSPARENT)

    # 2. Muscular Dark-Crimson Torso (16x24 front for smooth muscle gradient + lean X-scar) & Gold-Trimmed Hakama
    def skin_grad(t: float):
        t = max(0.0, min(1.0, t)) * 4.0
        idx = min(3, int(t))
        frac = t - idx
        c0, c1 = skin[idx], skin[idx + 1]
        return tuple(int(c0[i] + (c1[i] - c0[i]) * frac) for i in range(4))

    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in ("east", "west"):
        r = body_uvs[f]
        for ry in range(8):
            for rx in range(4):
                edge = 0.28 if rx in (0, 3) else 0.0
                sheet.set_px(r, rx, ry, skin_grad(0.32 + 0.04 * ry + edge))
        for ry in range(8, 12):
            sheet.hline(r, ry, shroud[1 if ry == 9 else (4 if ry == 11 else 2)])
        sheet.paint_beveled_trim(r, pelt, horizontal=True, pos=8, dark_ends=False)
    sheet.fill_face(body_uvs["up"], skin[4])
    sheet.fill_face(body_uvs["down"], C_TRANSPARENT)

    # Sculpted muscular back (traps, shoulder blades, spine crease, lats gradient)
    fs = body_uvs["south"]
    for ry in range(8):
        for rx in range(8):
            cx = abs(rx - 3.5)
            spine = 0.36 if cx < 0.8 else (0.12 if 1.2 < cx < 2.6 else 0.28)
            depth = 0.16 + 0.055 * ry + spine - (0.14 if 1 <= ry <= 3 and 1.2 < cx < 2.8 else 0.0)
            sheet.set_px(fs, rx, ry, skin_grad(depth))
    for ry in range(8, 12):
        sheet.hline(fs, ry, shroud[1 if ry == 9 else (4 if ry == 11 else 2)])
    sheet.paint_beveled_trim(fs, pelt, horizontal=True, pos=8, dark_ends=False)

    # High-res 16x24 front torso: collarbones, broad rounded pecs, 6-pack abs, oblique gradient, lean white X-scar
    fn = sheet.alloc_rect(16, 24)
    body_uvs["north"] = fn
    for ry in range(16):
        for rx in range(16):
            cx = abs(rx - 7.5)
            nx = cx / 7.5
            # Smooth vertical & cylindrical base gradient
            base = 0.26 + 0.24 * (nx ** 1.6) + 0.015 * ry
            # Collarbone & neck shadow (ry=0..1)
            if ry <= 1:
                if cx < 2.0:
                    base += 0.30
                elif ry == 1 and 2.2 <= cx <= 5.5:
                    base -= 0.16
            # Sculpted pectorals (ry=2..6) + under-pec crease (ry=6..7)
            elif 2 <= ry <= 6:
                pec_dx = (cx - 3.6) / 3.2
                pec_dy = (ry - 3.4) / 2.2
                pec_dome = max(0.0, 1.0 - (pec_dx * pec_dx + pec_dy * pec_dy))
                base -= 0.34 * pec_dome
                if ry == 6 and cx < 6.0:
                    base += 0.28
            # Sculpted 6-pack abs (ry=7..14)
            elif 7 <= ry <= 14:
                if ry == 7:
                    base += 0.22
                elif cx <= 4.3:
                    ab_dx = (cx - 2.2) / 1.8
                    block_row = (ry - 8) % 2.4
                    ab_dy = abs(block_row - 0.8) / 1.1
                    ab_dome = max(0.0, 1.0 - (ab_dx * ab_dx + ab_dy * ab_dy * 0.7))
                    base -= 0.30 * ab_dome
                    if ry in (9, 11, 13):
                        base += 0.22
                else:
                    # Oblique side ribs shading
                    base += 0.14 + (0.12 if ry % 2 == 0 else -0.04)
            if ry == 15:
                base += 0.24
            # Sternum cleft & linea alba midline shadow
            if cx < 0.8 and 1 <= ry <= 14:
                base += 0.34
            sheet.set_px(fn, rx, ry, skin_grad(base))

    # Full-torso branching Fate/strange Fake Alcides starburst tattoo (3-tone organic depth, rx=1..14, ry=0..15)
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
        (7, 3), (8, 3), (5, 4), (6, 4), (7, 4), (8, 4), (9, 4), (10, 4),
        (4, 4), (11, 4), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5),
        (6, 6), (7, 6), (8, 6), (9, 6), (6, 7), (7, 7), (8, 7), (9, 7),
        (5, 8), (6, 8), (7, 8), (8, 8), (9, 8), (10, 8),
        (7, 9), (8, 9),
    )
    for sx, sy in scar_soft_px:
        sheet.set_px(fn, sx, sy, scar_soft, emissive=False)
    for sx, sy in scar_mid_px:
        sheet.set_px(fn, sx, sy, scar_mid, emissive=is_t2)
    for sx, sy in scar_core_px:
        sheet.set_px(fn, sx, sy, scar_core, emissive=is_t2)

    # Gold belt & dark pleated hakama waist sash (rows 16..23)
    for ry in range(18, 24):
        for rx in range(16):
            fold = 1 if (rx + ry // 2) % 4 == 1 else (3 if (rx + ry // 2) % 4 == 3 else 2)
            sheet.set_px(fn, rx, ry, shroud[4 if ry >= 22 else fold])
    sheet.paint_beveled_trim(fn, pelt, horizontal=True, pos=16, dark_ends=False)
    sheet.paint_beveled_trim(fn, pelt, horizontal=True, pos=17, start=1, end=15, dark_ends=False)
    # Silver hip chain clasp on waist sash
    for rx, ry, ci in ((10, 18, 0), (11, 18, 1), (11, 19, 0), (12, 19, 2), (11, 20, 1), (12, 20, 3)):
        sheet.set_px(fn, rx, ry, chain[ci], emissive=(not is_t2 and ci == 0))

    # 3. Muscular Dark-Crimson Arms (deltoid/bicep gradient shading) + Black Combat Bands & Dark Gauntlets
    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        for ry in range(8):
            for rx in range(4):
                cyl = 0.28 if rx in (0, 3) else 0.0
                # Deltoid cap (ry=0..2), crease (ry=3), bicep ridge (ry=4..6), forearm crease (ry=7)
                if ry <= 2:
                    m_depth = 0.14 + 0.08 * ry + cyl
                elif ry == 3:
                    m_depth = 0.58 + cyl * 0.6
                elif ry <= 6:
                    m_depth = 0.20 + 0.07 * (ry - 4) + cyl
                else:
                    m_depth = 0.48 + cyl * 0.7
                if f in ("south", "west"):
                    m_depth += 0.12
                sheet.set_px(r, rx, ry, skin_grad(m_depth))
        sheet.hline(r, 3, shroud[4])
        sheet.hline(r, 6, shroud[4])
        for ry in range(8, 12):
            sheet.hline(r, ry, shroud[1 if ry == 8 else (4 if ry == 11 else 3)])
        sheet.set_px(r, 1, 8, pelt[1])
        sheet.set_px(r, 2, 8, pelt[2])
    sheet.fill_face(arm_uvs["up"], skin[3])
    sheet.fill_face(arm_uvs["down"], shroud[4])

    # 4. Dark Flowing Hakama Trousers + High-Detail 3D Silver Chain Rings on Thighs (reusing neck_chain_uvs)
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(leg_uvs[f], shroud, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(leg_uvs["up"], shroud[4])
    sheet.fill_face(leg_uvs["down"], shroud[4])

    # High-resolution 8x10 dark combat boots with gold cuff (chain ring is 3D neck_chain_uvs)
    boot_uvs = alloc_symmetric_box(sheet, 8, 10, 8)
    boot_uvs["north"] = sheet.alloc_rect(8, 10)
    sheet.fill_face(boot_uvs["up"], shroud[4])
    sheet.fill_face(boot_uvs["down"], shroud[4])
    for f in ("north", "south", "east"):
        r = boot_uvs[f]
        for ry in range(10):
            for rx in range(8):
                if ry == 0:
                    c = pelt[0] if rx in (2, 3, 4, 5) else pelt[1]
                elif ry == 1:
                    c = pelt[2] if rx in (0, 7) else pelt[1]
                elif ry == 2 or ry == 9:
                    c = shroud[4]
                elif f == "north" and ry in (6, 7, 8):
                    # Subtle armored dark toe-cap bevel on front
                    dist = abs(rx - 3.5)
                    c = shroud[1] if (ry == 6 and dist < 2.0) else (shroud[2] if dist < 2.0 else shroud[3])
                else:
                    # Subtle vertical leather pleats
                    c = shroud[2] if (rx % 3 == 1 and ry < 8) else (shroud[3] if ry < 8 else shroud[4])
                sheet.set_px(r, rx, ry, c)
        if f == "north":
            sheet.set_px(r, 3, 3, pelt[1])
            sheet.set_px(r, 4, 3, pelt[2])

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    waist_uvs["north"] = sheet.alloc_rect(8, 5)
    for f in ("north", "south", "east"):
        r = waist_uvs[f]
        sheet.shade_cloth_panel(r, shroud, folds=True, ao_top=True, ao_bottom=True)
        sheet.hline(r, 0, pelt[0])
        sheet.hline(r, 1, pelt[1])
    # Silver chain clasp on front golden belt sash
    wn = waist_uvs["north"]
    sheet.set_px(wn, 3, 1, chain[0])
    sheet.set_px(wn, 4, 1, chain[2])
    sheet.set_px(wn, 3, 2, chain[1])
    sheet.set_px(wn, 4, 2, chain[3])
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)

    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.60),
        make_geo_cube([-4.72, 30.55, -4.72], [9.44, 1.25, 9.44], head_chain_uvs),
        make_geo_cube([-4.65, 23.25, -2.65], [9.3, 1.25, 5.3], neck_chain_uvs),
        make_geo_cube([3.75, 24.2, -4.55], [0.95, 5.4, 0.95], mask_drop_chain_uvs, rotation=[0, 0, -8], pivot=[4.2, 29.4, -4.1]),
        make_geo_cube([-3.0, 20.5, 4.1], [6.0, 5.0, 1.2], hair_lock_uvs),
    ]
    body_cubes = [
        make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.50),
    ]
    left_arm_cubes = [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46)]
    right_arm_cubes = [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46)]

    if is_t2:
        # Second angled brow chain strictly above the ry=7 eye slit (y=28.0..28.6)
        head_cubes.append(
            make_geo_cube([-4.72, 29.35, -4.72], [9.44, 1.15, 9.44], head_chain_uvs, rotation=[0, 0, -4], pivot=[0, 29.9, 0])
        )
        pelt_back_uvs = alloc_symmetric_box(sheet, 5, 10, 1)
        for f in pelt_back_uvs.values():
            sheet.shade_cloth_panel(f, pelt, folds=True, ao_top=False, ao_bottom=True)
        sheet.hline(pelt_back_uvs["north"], 0, pelt[0])
        sheet.hline(pelt_back_uvs["north"], 1, pelt[0])
        sheet.set_px(pelt_back_uvs["north"], 1, 9, C_TRANSPARENT)
        sheet.set_px(pelt_back_uvs["north"], 3, 9, C_TRANSPARENT)
        body_cubes.append(
            make_geo_cube([0.2, 13.0, 2.3], [4.6, 10.2, 1.2], pelt_back_uvs, rotation=[0, 0, 12], pivot=[2.5, 22.5, 2.9]),
        )

        pelt_sh_uvs = alloc_symmetric_box(sheet, 5, 5, 5)
        for f in pelt_sh_uvs.values():
            sheet.shade_cloth_panel(f, pelt, folds=True, ao_top=False, ao_bottom=True)
        sheet.border_rect(pelt_sh_uvs["up"], pelt[0])
        for f in ("north", "south", "east", "west"):
            sheet.paint_beveled_trim(pelt_sh_uvs[f], pelt, horizontal=True, pos=0)
            sheet.set_px(pelt_sh_uvs[f], 0, 4, pelt[3])
            sheet.set_px(pelt_sh_uvs[f], 4, 4, C_TRANSPARENT)
        left_arm_cubes.extend([
            make_geo_cube([3.8, 19.6, -2.5], [5.0, 5.0, 5.0], pelt_sh_uvs),
            make_geo_cube([3.7, 14.5, -2.3], [4.6, 1.0, 4.6], neck_chain_uvs),
        ])

    left_leg_cubes = [
        make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
    ]
    right_leg_cubes = [
        make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
    ]
    if is_t2:
        left_leg_cubes.extend([
            make_geo_cube([-0.56, 9.1, -2.56], [5.12, 1.0, 5.12], neck_chain_uvs, rotation=[0, 0, 6], pivot=[2.0, 9.6, 0.0]),
            make_geo_cube([-0.56, 7.2, -2.56], [5.12, 1.0, 5.12], neck_chain_uvs, rotation=[0, 0, -5], pivot=[2.0, 7.7, 0.0]),
        ])
        right_leg_cubes.append(
            make_geo_cube([-4.56, 8.0, -2.56], [5.12, 1.0, 5.12], neck_chain_uvs, rotation=[0, 0, -5], pivot=[-2.0, 8.5, 0.0]),
        )
    else:
        left_leg_cubes.append(
            make_geo_cube([-0.56, 8.2, -2.56], [5.12, 1.0, 5.12], neck_chain_uvs, rotation=[0, 0, 5], pivot=[2.0, 8.7, 0.0]),
        )

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": body_cubes},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_leg_cubes},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
            make_geo_cube([-0.78, 1.9, -2.78], [5.56, 0.85, 5.56], neck_chain_uvs),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_leg_cubes},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
            make_geo_cube([-4.78, 1.9, -2.78], [5.56, 0.85, 5.56], neck_chain_uvs),
        ]},
    ]
    return bones, sheet


def build_berserker_model(tier_stage: int):
    """0 = Mid Gladiator (Spartan helm + Bronze Muscle Cuirass with abs), 1/2 = Alcides (Fate/strange Fake)."""
    if tier_stage >= 1:
        return build_alcides_model(tier_stage == 2)

    sheet = TextureSheet64()
    cloth = RAMP_CRIMSON
    leather = RAMP_LEATHER
    bronze = RAMP_ROMAN_BRONZE
    trim = RAMP_ROMAN_BRONZE

    # 1. Bronze Corinthian Spartan Helmet (NO Murmillo brim, dark T/Y visor)
    helm_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_metal_plate(helm_uvs[f], bronze, rivets=True)
        sheet.paint_beveled_trim(helm_uvs[f], trim, horizontal=True, pos=7)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    paint_spartan_visor_face(sheet, helm_uvs["north"], bronze, trim, eye_col=None, eye_em=False)

    plume_uvs = alloc_symmetric_box(sheet, 2, 3, 9)
    for f in plume_uvs.values():
        sheet.shade_cloth_panel(f, cloth, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(plume_uvs["up"], cloth, horizontal=False, pos=0)
    sheet.hline(plume_uvs["east"], 2, trim[1])
    plume_tail_uvs = alloc_symmetric_box(sheet, 2, 4, 2)
    for f in plume_tail_uvs.values():
        sheet.shade_cloth_panel(f, cloth, folds=True, ao_top=True, ao_bottom=True)

    # 2. Sculpted Bronze Muscle Cuirass (Lorica Musculata with chest & 6-pack abs)
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_metal_plate(body_uvs[f], bronze, rivets=True)
    sheet.fill_face(body_uvs["up"], bronze[4])
    sheet.fill_face(body_uvs["down"], C_TRANSPARENT)
    fn, fs = body_uvs["north"], body_uvs["south"]
    paint_muscle_cuirass(sheet, fn, bronze, trim, blood_drop=False)
    sheet.paint_beveled_trim(fs, trim, horizontal=True, pos=0, start=1, end=7)
    sheet.vline(fs, 3, bronze[4], 1, 7)
    sheet.vline(fs, 4, bronze[3], 1, 7)

    # Wide gladiator balteus belt (rows 8..11)
    for f in ("north", "south", "east", "west"):
        r = body_uvs[f]
        sheet.paint_beveled_trim(r, trim, horizontal=True, pos=8, dark_ends=False)
        sheet.hline(r, 9, leather[2])
        sheet.hline(r, 10, leather[3])
        sheet.paint_beveled_trim(r, trim, horizontal=True, pos=11, dark_ends=False)
    for ry in (8, 9, 10, 11):
        for rx in (3, 4):
            sheet.set_px(fn, rx, ry, trim[0 if ry in (9, 10) else 2])

    # Short waist-only Pteruges skirt
    pteruges_uvs = sheet.alloc_box(8, 6, 4)
    sheet.fill_face(pteruges_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(pteruges_uvs["down"], C_TRANSPARENT)
    for f in ("north", "south", "east", "west"):
        r = pteruges_uvs[f]
        w_r = r[2]
        sheet.paint_beveled_trim(r, leather, horizontal=True, pos=0, dark_ends=False)
        for ry in range(1, 6):
            for rx in range(w_r):
                is_gap = (w_r == 8 and rx in (2, 5) and ry >= 3) or (w_r == 4 and rx == 2 and ry >= 4)
                if is_gap:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == 5:
                    sheet.set_px(r, rx, ry, trim[1 if rx % 2 == 0 else 2])
                elif (rx + (1 if f in ("east", "west") else 0)) % 2 == 0:
                    sheet.set_px(r, rx, ry, cloth[1 if ry <= 2 else 2])
                else:
                    sheet.set_px(r, rx, ry, leather[2 if ry <= 3 else 3])

    # 3. Asymmetric Arms: Right = segmented bronze manica + tall galerus; Left = bare arm + wrist bracer
    right_arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = right_arm_uvs[f]
        sheet.shade_cloth_panel(r, leather, folds=True, ao_top=True, ao_bottom=True)
        for row in (1, 3, 5, 7, 9):
            sheet.paint_beveled_trim(r, bronze, horizontal=True, pos=row, dark_ends=False)
            sheet.hline(r, row + 1, bronze[4])
    sheet.fill_face(right_arm_uvs["up"], leather[4])
    sheet.fill_face(right_arm_uvs["down"], leather[4])

    sh_right_uvs = alloc_symmetric_box(sheet, 4, 4, 4)
    for f in sh_right_uvs.values():
        sheet.shade_metal_plate(f, bronze, rivets=True)
    sheet.border_rect(sh_right_uvs["up"], cloth[1])

    gal_side = sheet.alloc_rect(4, 5)
    gal_edge = sheet.alloc_rect(2, 5)
    gal_cap = sheet.alloc_rect(2, 4)
    sheet.shade_metal_plate(gal_side, bronze, rivets=True)
    sheet.shade_metal_plate(gal_edge, trim, rivets=False)
    sheet.fill_face(gal_cap, trim[1])
    sheet.border_rect(gal_side, trim[0])
    galerus_uvs = {"up": gal_cap, "down": gal_cap, "north": gal_edge, "south": gal_edge, "east": gal_side, "west": gal_side}

    left_arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in left_arm_uvs.values():
        sheet.fill_face(f, C_TRANSPARENT)
    for f in ("north", "south", "east", "west"):
        r = left_arm_uvs[f]
        sheet.paint_beveled_trim(r, trim, horizontal=True, pos=8, dark_ends=False)
        sheet.hline(r, 9, leather[2])
        sheet.hline(r, 10, leather[3])
        sheet.paint_beveled_trim(r, trim, horizontal=True, pos=11, dark_ends=False)

    # 4. Legs & Caligae: crimson tunic wrap + bare thighs + bronze Ocreae shin greaves
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.fill_face(f, C_TRANSPARENT)
    for f in ("north", "south", "east", "west"):
        r = leg_uvs[f]
        sheet.hline(r, 0, cloth[2])
        sheet.hline(r, 1, leather[2])
        if f != "south":
            sheet.paint_beveled_trim(r, trim, horizontal=True, pos=6, dark_ends=False)
            for ry in range(7, 12):
                sheet.hline(r, ry, bronze[1 if ry == 8 else (3 if ry == 11 else 2)])
            sheet.set_px(r, 1, 7, bronze[0])
            sheet.set_px(r, 2, 7, bronze[0])
        else:
            sheet.hline(r, 7, leather[2])
            sheet.hline(r, 10, leather[3])

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(boot_uvs["down"], leather[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.paint_beveled_trim(r, trim, horizontal=True, pos=0, dark_ends=False)
        sheet.hline(r, 1, leather[2])
        sheet.set_px(r, 1, 2, leather[1])
        sheet.set_px(r, 2, 2, leather[3])
        sheet.set_px(r, 0, 2, trim[2])
        sheet.set_px(r, 3, 2, trim[2])
        sheet.hline(r, 3, leather[2])
        sheet.hline(r, 4, trim[4])

    waist_uvs = alloc_symmetric_box(sheet, 8, 4, 4)
    sheet.shade_cloth_panel(waist_uvs["north"], cloth, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_uvs["east"], cloth, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_uvs["north"], trim, horizontal=True, pos=0)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.60),
            make_geo_cube([-1, 32.3, -4.5], [2, 2.4, 9], plume_uvs),
            make_geo_cube([-1, 28.4, 4.1], [2, 4.2, 1.8], plume_tail_uvs),
        ]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
            make_geo_cube([-4, 7.5, -2], [8, 6.0, 4], pteruges_uvs, inflate=0.68),
        ]},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 4, 4], waist_uvs, inflate=0.44),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [
            make_geo_cube([-8, 12, -2], [4, 12, 4], right_arm_uvs, inflate=0.46),
            make_geo_cube([-8.3, 20.5, -2], [4, 4, 4], sh_right_uvs, inflate=0.60),
            make_geo_cube([-8.8, 22.0, -2.2], [1.4, 5.2, 4.4], galerus_uvs),
        ]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [
            make_geo_cube([4, 12, -2], [4, 12, 4], left_arm_uvs, inflate=0.46),
        ]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
        ]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
        ]},
    ]
    return bones, sheet


def make_warrior_icons(icon_id: str, model_ids: list[str], is_berserk: bool, tier_stage: int):
    is_mid = tier_stage == 0
    is_t2 = tier_stage == 2

    if is_berserk:
        if is_mid:
            iramp, tramp, cramp = RAMP_ROMAN_BRONZE, RAMP_ROMAN_BRONZE, RAMP_CRIMSON
            glow_core, glow_hi = C_TRANSPARENT, C_TRANSPARENT
        else:
            iramp = RAMP_IRON if is_t2 else RAMP_ARTORIAS_STEEL
            tramp, cramp = RAMP_ARTORIAS_STEEL, RAMP_ARTORIAS_BLUE
            glow_core, glow_hi = (C_ABYSS_CORE, C_ABYSS_HI) if is_t2 else (C_ART_T1_CORE, C_ART_T1_HI)
    elif is_mid:
        iramp = RAMP_WORN_STEEL
        tramp = RAMP_WORN_STEEL
        cramp = RAMP_CRIMSON
        glow_core, glow_hi = C_TRANSPARENT, C_TRANSPARENT
    else:
        iramp = RAMP_AURAMITE
        tramp = RAMP_IVORY
        cramp = RAMP_CRIMSON
        glow_core, glow_hi = C_SOLAR_CORE, C_SOLAR_HI

    out_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    out_dir.mkdir(parents=True, exist_ok=True)
    model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    model_dir.mkdir(parents=True, exist_ok=True)

    def put_sym(img, x, y, col):
        img.putpixel((x, y), col)
        img.putpixel((15 - x, y), col)

    # 1. Helmet Icon
    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    if is_berserk:
        if is_mid:
            # Spartan bronze helm + crimson crest
            for x in (7, 8):
                helm.putpixel((x, 1), cramp[0])
                helm.putpixel((x, 2), cramp[1])
                helm.putpixel((x, 3), tramp[1])
            for y in range(4, 12):
                for x in range(4, 8):
                    col = iramp[1 if y <= 5 else (3 if y >= 10 else 2)]
                    if y == 4 or (y == 11 and x in (4, 5)):
                        col = tramp[1]
                    elif (y == 6 and x in (5, 6)) or (y in (7, 9, 10, 11) and x == 7 and (y != 8)) or (y == 7 and x == 6):
                        col = (16, 16, 18, 255)
                    elif x == 7 and y in (5, 6, 8):
                        col = iramp[0]
                    put_sym(helm, x, y, col)
        else:
            # Pointed Knight Artorias Wolf Helm + Royal-Blue Plume
            for x in (6, 7, 8, 9):
                helm.putpixel((x, 2), iramp[1])
                helm.putpixel((x, 3), tramp[0])
            for x in (7, 8):
                helm.putpixel((x, 1), cramp[0])
                helm.putpixel((x, 2), cramp[1])
            for y in range(4, 12):
                for x in range(4, 8):
                    col = iramp[1 if y <= 5 else (3 if y >= 10 else 2)]
                    if y == 4 or (y == 11 and x in (4, 5)):
                        col = tramp[0]
                    elif y == 6 and x in (5, 6):
                        col = glow_core if x == 6 else glow_hi
                    elif x == 7 and y in (5, 6, 7, 8):
                        col = tramp[0]
                    put_sym(helm, x, y, col)
    elif is_mid:
        helm.putpixel((7, 2), RAMP_CRIMSON[1])
        helm.putpixel((8, 2), RAMP_CRIMSON[2])
        helm.putpixel((7, 3), iramp[1])
        helm.putpixel((8, 3), iramp[1])
        for y in range(4, 12):
            for x in range(4, 8):
                col = iramp[1 if y <= 5 else (3 if y >= 10 else 2)]
                if y == 4:
                    col = tramp[1]
                elif y == 11 and x in (4, 5):
                    col = RAMP_LEATHER[3]
                elif y == 6 and x in (5, 6):
                    col = (16, 16, 18, 255)
                elif y in (9, 10) and x in (5, 6):
                    col = tramp[3] if x == 5 else (16, 16, 18, 255)
                put_sym(helm, x, y, col)
    else:
        # Sanguinary Guard / Commander Dante Closed Golden Death Mask (green laurel + red drop + arched Iron Halo on T2)
        if is_t2:
            for hx, hy in ((2, 3), (4, 2), (7, 1), (8, 1), (11, 2), (13, 3)):
                helm.putpixel((hx, hy), C_SOLAR_CORE if hy <= 2 else C_SOLAR_HI)
        else:
            helm.putpixel((7, 2), iramp[0])
            helm.putpixel((8, 2), cramp[1])
            helm.putpixel((7, 3), cramp[1])
            helm.putpixel((8, 3), iramp[0])
        for y in range(4, 12):
            for x in range(4, 8):
                col = iramp[0 if y in (4, 5) else (3 if y >= 10 else 1)]
                if y == 4 and x in (4, 5, 6):
                    col = RAMP_LAUREL[1 if x == 5 else 2]
                elif y == 4 and x == 7:
                    col = C_EMBER_HI if is_t2 else cramp[1]
                elif y == 6 and x in (5, 6):
                    col = (glow_core if x == 6 else glow_hi) if is_t2 else iramp[4]
                elif x == 7 and y in (5, 6, 7):
                    col = iramp[0]
                elif y == 10 and x == 7:
                    col = iramp[3]
                put_sym(helm, x, y, col)
    helm.save(out_dir / f"{icon_id}_helmet.png")

    # 2. Chestplate Icon
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    if is_berserk:
        if is_mid:
            # Sculpted bronze muscle cuirass + asymmetric right galerus/manica + pteruges
            for y in range(1, 5):
                chest.putpixel((2, y), tramp[0 if y == 1 else 2])
                chest.putpixel((3, y), iramp[1 if y <= 2 else 2])
            for y in range(5, 10):
                chest.putpixel((2, y), iramp[2])
                chest.putpixel((3, y), RAMP_LEATHER[3])
            for y in range(3, 14):
                for x in range(4, 8):
                    col = iramp[0 if y in (4, 5) and x in (5, 6) else (3 if y == 6 else 1)]
                    if y == 9:
                        col = RAMP_LEATHER[2]
                    elif y >= 10:
                        col = C_TRANSPARENT if x == 6 and y >= 11 else cramp[2]
                    put_sym(chest, x, y, col)
            chest.putpixel((7, 9), tramp[0])
            chest.putpixel((8, 9), tramp[1])
        else:
            # Artorias chestplate + royal-blue surcoat (T2 has abyss-corrupted dark left shoulder/arm)
            for y in range(2, 5):
                for x in range(2, 6):
                    chest.putpixel((x, y), iramp[1 if y == 3 else 2])
                    chest.putpixel((15 - x, y), (RAMP_IRON[2] if is_t2 else iramp[2]))
            for y in range(5, 10):
                for x in range(2, 4):
                    chest.putpixel((x, y), iramp[3])
                    chest.putpixel((15 - x, y), glow_hi if (is_t2 and y == 7) else iramp[3])
            for y in range(3, 14):
                for x in range(4, 8):
                    col = iramp[2] if y <= 8 else (RAMP_LEATHER[2] if y == 9 else (C_TRANSPARENT if is_t2 and x == 6 and y >= 12 else cramp[2]))
                    if x == 5 and y in (4, 6):
                        col = tramp[0]
                    elif y == 5 and x == 7:
                        col = glow_core
                    put_sym(chest, x, y, col)
    else:
        # Tank cuirass (Goblin Slayer vs Commander Dante: asymmetric red/white-wing pauldrons, white chest wings, central red tabard)
        for y in range(2, 5):
            for x in range(2, 6):
                if not is_mid:
                    chest.putpixel((x, y), RAMP_IRON[4] if y == 2 else (RAMP_IVORY[0] if x == 3 and y == 3 else cramp[2]))
                    chest.putpixel((15 - x, y), RAMP_IRON[4] if y == 2 else RAMP_IVORY[0])
                else:
                    put_sym(chest, x, y, tramp[0] if y == 2 else iramp[1 if y == 3 else 2])
        for y in range(5, 10):
            for x in range(2, 4):
                put_sym(chest, x, y, iramp[2] if is_mid else iramp[1])
        for y in range(3, 14):
            for x in range(4, 8):
                col = iramp[2]
                if is_mid and y == 3 and x in (5, 6):
                    col = RAMP_FUR[1]
                elif not is_mid and y in (4, 5) and x in (5, 6):
                    col = RAMP_IVORY[0]
                elif not is_mid and x == 7 and y in (4, 5):
                    col = C_EMBER_CORE if (is_t2 and y == 4) else (C_EMBER_HI if is_t2 else cramp[1])
                elif y == 9:
                    col = RAMP_LEATHER[2] if is_mid else RAMP_IVORY[0]
                elif y >= 10:
                    col = (C_TRANSPARENT if x in (4, 5) else cramp[2]) if not is_mid else (C_TRANSPARENT if x == 7 else iramp[3])
                put_sym(chest, x, y, col)
        if is_mid:
            for i in range(5):
                chest.putpixel((5 + i, 4 + i), RAMP_LEATHER[1])
        chest.putpixel((7, 9), RAMP_BRASS[0] if is_mid else RAMP_IVORY[0])
        chest.putpixel((8, 9), RAMP_BRASS[1] if is_mid else RAMP_IVORY[1])
    chest.save(out_dir / f"{icon_id}_chestplate.png")

    # 3. Leggings Icon
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(4, 8):
            col = (cramp[2] if y >= 3 else RAMP_LEATHER[2]) if (is_berserk and is_mid) else (tramp[0] if (y == 2 and not is_mid and not is_berserk) else (cramp[2] if (y >= 3 and x >= 6 and not is_mid and not is_berserk) else iramp[2]))
            put_sym(legs, x, y, col)
    for y in range(5, 14):
        for x in range(4, 7):
            if is_berserk and is_mid and y in (5, 6, 7):
                col = C_TRANSPARENT
            elif is_mid and y in (6, 7):
                col = iramp[0] if x == 5 else iramp[2]
            else:
                col = iramp[0 if (not is_berserk and not is_mid and y in (6, 7)) else (1 if x == 5 else 3)]
            put_sym(legs, x, y, col)
    legs.save(out_dir / f"{icon_id}_leggings.png")

    # 4. Boots Icon
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(6, 13):
        for x in range(3, 6):
            if y == 6:
                col = tramp[1] if is_berserk else (RAMP_IRON[4] if not is_mid else cramp[1])
            elif y == 12:
                col = RAMP_IRON[4] if (not is_berserk and not is_mid) else iramp[4]
            elif is_t2 and x == 3 and y in (9, 10):
                col = (C_SOLAR_CORE if y == 9 else C_SOLAR_HI) if not is_berserk else (glow_core if y == 9 else glow_hi)
            elif is_berserk and is_mid:
                col = RAMP_LEATHER[2 if (x + y) % 2 == 0 else 3] if y >= 8 else iramp[2]
            else:
                col = iramp[1 if x == 4 and y in (9, 10) else 2]
            put_sym(boots, x, y, col)
    for x in range(2, 6):
        put_sym(boots, x, 11, RAMP_LEATHER[2] if (is_berserk and is_mid) else iramp[2])
        put_sym(boots, x, 12, RAMP_IRON[4] if (not is_berserk and not is_mid) else iramp[4])
    boots.save(out_dir / f"{icon_id}_boots.png")

    for mid in model_ids:
        for slot in ("helmet", "chestplate", "leggings", "boots"):
            m_json = {"parent": "minecraft:item/generated", "textures": {"layer0": f"swampwanderer:item/{icon_id}_{slot}"}}
            with open(model_dir / f"{mid}_{slot}.json", "w", encoding="utf-8") as f:
                json.dump(m_json, f, indent=2)
    return (helm, chest, legs, boots)


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    geo_dir.mkdir(parents=True, exist_ok=True)
    tex_dir.mkdir(parents=True, exist_ok=True)
    bb_dir.mkdir(parents=True, exist_ok=True)

    sets = [
        ("goblin_slayer", lambda: build_tank_model(0), False, 0, False, ["goblin_slayer_t1", "goblin_slayer_t2", "goblin_slayer_t3"]),
        ("ironclad_bastion", lambda: build_tank_model(1), False, 1, True, ["ironclad_bastion"]),
        ("dreadnought_paragon", lambda: build_tank_model(2), False, 2, True, ["dreadnought_paragon"]),
        ("gladiator", lambda: build_berserker_model(0), True, 0, False, ["gladiator_t1", "gladiator_t2", "gladiator_t3"]),
        ("bloodsand_champion", lambda: build_berserker_model(1), True, 1, True, ["bloodsand_champion"]),
        ("crimson_paragon", lambda: build_berserker_model(2), True, 2, True, ["crimson_paragon"]),
    ]

    preview = Image.new("RGBA", (1320, 2770), (19, 28, 44, 255))
    draw = ImageDraw.Draw(preview)

    for row_idx, (name, builder, is_berserk, stage, has_emissive, item_prefixes) in enumerate(sets):
        bones, sheet = builder()
        tex_128 = sheet.base.resize((128, 128), Image.Resampling.NEAREST)
        em_128 = sheet.emissive.resize((128, 128), Image.Resampling.NEAREST)

        geo_obj = to_geckolib_json(bones)
        validate_geo(geo_obj, name)

        with open(geo_dir / f"{name}.geo.json", "w", encoding="utf-8") as f:
            json.dump(geo_obj, f, indent=2)

        tex_128.save(tex_dir / f"{name}.png")
        if has_emissive:
            em_128.save(tex_dir / f"{name}_e.png")

        bb_obj = to_bbmodel_json(name, bones, tex_128)
        with open(bb_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
            json.dump(bb_obj, f, indent=2)

        icons = make_warrior_icons(name, item_prefixes, is_berserk, stage)

        y_off = 30 + row_idx * 455
        draw.text((25, y_off - 16), f"{name.upper()} - Front / 3-4 / Back / Atlas / Icons", fill=(229, 184, 92, 255))
        for col_idx, (yaw, pitch) in enumerate([(180, -6), (142, -12), (0, -6)]):
            r_img = render_model_preview(bones, tex_128, em_128, yaw, pitch, out_w=300, out_h=420)
            preview.alpha_composite(r_img, (25 + col_idx * 305, y_off + 8))
        preview.alpha_composite(tex_128.resize((160, 160), Image.Resampling.NEAREST), (955, y_off + 20))
        em_bg = Image.new("RGBA", (160, 160), (12, 16, 24, 255))
        em_bg.alpha_composite(em_128.resize((160, 160), Image.Resampling.NEAREST))
        preview.alpha_composite(em_bg, (955, y_off + 195))
        for idx, ic in enumerate(icons):
            ix = 1135 + (idx % 2) * 80
            iy = y_off + 40 + (idx // 2) * 80
            preview.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (ix, iy))
        used_rows = max((y + 1 for y in range(64) if any(sheet.occ[y])), default=0)
        print(f"OK {name}: {sum(len(b.get('cubes', [])) for b in bones)} cubes, atlas max row={used_rows}/64")

    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    preview_path = ARTIFACTS_DIR / "tank_berserk_armor_preview.png"
    preview.save(preview_path)
    print(f"Saved preview -> {preview_path}")


if __name__ == "__main__":
    main()
