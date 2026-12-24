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


def paint_artorias_visor_face(sheet: TextureSheet64, rect, steel_ramp, eye_col, rim1, rim2):
    """Pointed wolf-knight Artorias face with intricate silver filigree and narrow recessed visor."""
    sheet.shade_metal_plate(rect, steel_ramp, rivets=False)
    sheet.paint_beveled_trim(rect, steel_ramp, horizontal=True, pos=0)
    # Intricate filigree brow engravings
    for px, py in ((1, 1), (2, 0), (5, 0), (6, 1), (1, 5), (6, 5), (2, 6), (5, 6)):
        sheet.set_px(rect, px, py, steel_ramp[0])
    # Narrow angled dark visor slit with glowing eyes
    for rx in (1, 2, 5, 6):
        sheet.set_px(rect, rx, 3, eye_col[0] if rx in (2, 5) else eye_col[1], emissive=True)
        sheet.set_px(rect, rx, 4, (14, 14, 18, 255))
    apply_rimlight(sheet, rect, [(1, 3), (2, 3), (5, 3), (6, 3)], rim1, rim2, (steel_ramp[0],))
    # Steep central wolf-snout ridge + tapered lower jaw
    for ry in range(1, 8):
        sheet.set_px(rect, 3, ry, steel_ramp[0 if ry in (2, 3, 5) else 1])
        sheet.set_px(rect, 4, ry, steel_ramp[1 if ry in (2, 3, 5) else 2])
    sheet.set_px(rect, 0, 6, steel_ramp[4])
    sheet.set_px(rect, 7, 6, steel_ramp[4])
    sheet.set_px(rect, 0, 7, steel_ramp[4])
    sheet.set_px(rect, 7, 7, steel_ramp[4])


# ==============================================================================
# TANK LINE: GOBLIN SLAYER (0) / IRONCLAD BASTION (1) / DREADNOUGHT PARAGON (2)
# ==============================================================================
def build_goblin_slayer_model():
    """Canonical detailed Goblin Slayer mid-game Tank: weathered steel + chainmail + leather + fur collar + short crimson tail."""
    sheet = TextureSheet64()
    steel = RAMP_WORN_STEEL
    leather = RAMP_LEATHER
    brass = RAMP_BRASS

    # 1. Closed Barbute Helm with riveted brow, barred T-visor, leather neck rim, battle scratches
    helm_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_metal_plate(helm_uvs[f], steel, rivets=True)
        sheet.hline(helm_uvs[f], 1, steel[3])
        sheet.set_px(helm_uvs[f], 1, 1, steel[0])
        sheet.set_px(helm_uvs[f], 6, 1, steel[0])
        sheet.paint_beveled_trim(helm_uvs[f], leather, horizontal=True, pos=7, dark_ends=False)
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    # Scratches & dent highlights on top & sides
    sheet.set_px(helm_uvs["up"], 2, 2, steel[0])
    sheet.set_px(helm_uvs["up"], 3, 3, steel[0])
    sheet.set_px(helm_uvs["east"], 3, 4, steel[0])
    sheet.set_px(helm_uvs["west"], 4, 3, steel[0])
    hn = helm_uvs["north"]
    paint_barred_visor_face(sheet, hn, steel, steel, eye_col=None, eye_em=False)
    sheet.hline(hn, 2, steel[0], 1, 7)

    # Short crimson horsehair plume tail (top mount + rear dangling ponytail)
    plume_top_uvs = alloc_symmetric_box(sheet, 2, 2, 5)
    for f in plume_top_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_CRIMSON, folds=False, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(plume_top_uvs["up"], brass, horizontal=False, pos=0)
    plume_tail_uvs = alloc_symmetric_box(sheet, 2, 3, 2)
    for f in plume_tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)

    # 2. Chest: weathered steel breastplate layered over dark chainmail + diagonal leather baldric + belt & pouches
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in ("north", "south", "east", "west"):
        paint_chainmail(sheet, body_uvs[f], steel)
    sheet.fill_face(body_uvs["up"], steel[4])
    sheet.fill_face(body_uvs["down"], C_TRANSPARENT)

    # Raised steel breastplate & backplate (rows 1..7)
    for f in ("north", "south"):
        r = body_uvs[f]
        for ry in range(1, 7):
            for rx in range(1, 7):
                if rx in (1, 6):
                    c = steel[3]
                elif ry in (1, 2) and rx in (2, 3):
                    c = steel[1]
                elif ry == 6:
                    c = steel[4]
                else:
                    c = steel[2]
                sheet.set_px(r, rx, ry, c)
        sheet.vline(r, 3, steel[0], 2, 6)
        sheet.vline(r, 4, steel[2], 2, 6)
        # Shoulder/chest rivets
        sheet.set_px(r, 1, 1, steel[0])
        sheet.set_px(r, 6, 1, steel[0])

    # Diagonal brown leather baldric strap across front & back + brass buckle
    fn, fs = body_uvs["north"], body_uvs["south"]
    for ry in range(0, 8):
        fx = min(6, 1 + ry * 5 // 7)
        sheet.set_px(fn, fx, ry, leather[1 if ry % 2 == 0 else 2])
        if fx + 1 <= 6:
            sheet.set_px(fn, fx + 1, ry, leather[3])
        bx = max(1, 6 - ry * 5 // 7)
        sheet.set_px(fs, bx, ry, leather[2])
        if bx - 1 >= 1:
            sheet.set_px(fs, bx - 1, ry, leather[3])
    sheet.set_px(fn, 4, 3, brass[1])  # baldric chest clasp

    # Double leather belt (rows 8..10) + brass center buckle + 2 side pouches
    for f in ("north", "south", "east", "west"):
        r = body_uvs[f]
        sheet.paint_beveled_trim(r, leather, horizontal=True, pos=8, dark_ends=False)
        sheet.hline(r, 9, leather[3])
        sheet.hline(r, 10, leather[4])
    sheet.set_px(fn, 3, 8, brass[0])
    sheet.set_px(fn, 4, 8, brass[1])
    sheet.set_px(fn, 3, 9, brass[2])
    sheet.set_px(fn, 4, 9, brass[3])
    for f in ("east", "west"):
        r = body_uvs[f]
        for ry in (8, 9, 10):
            sheet.set_px(r, 1, ry, leather[1 if ry == 8 else 2])
            sheet.set_px(r, 2, ry, leather[2 if ry == 8 else 3])
        sheet.set_px(r, 1, 9, brass[1])  # pouch clasp stud

    # Fur & leather collar around shoulders/neck
    collar_fb = sheet.alloc_rect(9, 2)
    collar_side = sheet.alloc_rect(5, 2)
    collar_cap = sheet.alloc_rect(9, 5)
    sheet.fill_face(collar_cap, C_TRANSPARENT)
    sheet.shade_cloth_panel(collar_fb, RAMP_FUR, folds=True, ao_top=False, ao_bottom=True)
    sheet.shade_cloth_panel(collar_side, RAMP_FUR, folds=True, ao_top=False, ao_bottom=True)
    collar_north = sheet.alloc_rect(9, 2)
    sheet.shade_cloth_panel(collar_north, RAMP_FUR, folds=True, ao_top=False, ao_bottom=True)
    for rx in range(2, 7):
        sheet.set_px(collar_north, rx, 0, C_TRANSPARENT)
        sheet.set_px(collar_north, rx, 1, C_TRANSPARENT)
    collar_uvs = {"up": collar_cap, "down": collar_cap, "north": collar_north, "south": collar_fb, "east": collar_side, "west": collar_side}

    # Segmented steel tassets & belt skirts over chainmail (coat_uvs 8x13x4)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        paint_chainmail(sheet, coat_uvs[f], steel)
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 8 or (ry >= 9 and 2 <= rx <= 5):
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for side_cols in ((0, 1), (6, 7)):
        for rx in side_cols:
            sheet.set_px(cn, rx, 9, leather[2])
            sheet.set_px(cn, rx, 10, steel[1])
            sheet.set_px(cn, rx, 11, leather[3])
            sheet.set_px(cn, rx, 12, steel[2])
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(8):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    for ry in (9, 11):
        sheet.hline(cs, ry, steel[2])
        sheet.hline(coat_uvs["east"], ry, steel[2])
        sheet.hline(coat_uvs["west"], ry, steel[2])
    for ry in (8, 10):
        sheet.hline(cs, ry, leather[3])
        sheet.hline(coat_uvs["east"], ry, leather[3])
        sheet.hline(coat_uvs["west"], ry, leather[3])

    # 3. Arms: chainmail sleeves + steel rerebrace + strapped steel gauntlets
    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        paint_chainmail(sheet, r, steel)
        sheet.hline(r, 4, leather[2])
        sheet.hline(r, 5, steel[1])
        sheet.hline(r, 6, leather[3])
        for ry in range(7, 12):
            sheet.hline(r, ry, steel[1 if ry == 8 else (4 if ry == 11 else 2)])
        sheet.set_px(r, 1, 9, steel[0])
        sheet.set_px(r, 2, 9, steel[0])
    sheet.fill_face(arm_uvs["up"], steel[4])
    sheet.fill_face(arm_uvs["down"], steel[4])

    # Asymmetric worn pauldrons (Left taller shield pauldron vs Right compact pauldron)
    sh_l_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_l_uvs.values():
        sheet.shade_metal_plate(f, steel, rivets=True)
    for f in ("north", "south", "east", "west"):
        sheet.hline(sh_l_uvs[f], 2, leather[2])
        sheet.hline(sh_l_uvs[f], 3, steel[1])
    sheet.border_rect(sh_l_uvs["up"], steel[0])

    sh_r_uvs = alloc_symmetric_box(sheet, 4, 3, 4)
    for f in sh_r_uvs.values():
        sheet.shade_metal_plate(f, steel, rivets=True)
    sheet.hline(sh_r_uvs["north"], 2, leather[2])
    sheet.border_rect(sh_r_uvs["up"], steel[0])

    # 4. Legs: chainmail/leather trousers + riveted steel poleyn knee-guards
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = leg_uvs[f]
        paint_chainmail(sheet, r, steel)
        if f != "south":
            for ry in range(4, 7):
                sheet.hline(r, ry, steel[1 if ry == 5 else 2])
            sheet.set_px(r, 1, 5, steel[0])
        else:
            sheet.hline(r, 5, leather[3])  # leather knee strap behind leg
        sheet.hline(r, 2, leather[3])
    sheet.fill_face(leg_uvs["up"], steel[4])
    sheet.fill_face(leg_uvs["down"], steel[4])

    # 5. Iron sabatons with leather ankle straps
    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], steel[4])
    sheet.fill_face(boot_uvs["down"], steel[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, steel, rivets=True)
        sheet.hline(r, 0, steel[1])
        sheet.hline(r, 1, leather[2])
        sheet.hline(r, 3, steel[0] if f == "north" else steel[2])
        sheet.hline(r, 4, steel[4])

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    paint_chainmail(sheet, waist_uvs["north"], steel)
    paint_chainmail(sheet, waist_uvs["east"], steel)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)
    sheet.hline(waist_uvs["north"], 0, leather[2])
    sheet.hline(waist_uvs["east"], 0, leather[2])

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.60),
            make_geo_cube([-1, 32.2, -1.5], [2, 1.4, 5.5], plume_top_uvs),
            make_geo_cube([-1, 29.4, 3.8], [2, 3.2, 1.5], plume_tail_uvs),
        ]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.56),
            make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.72),
            make_geo_cube([-4.4, 22.8, -2.4], [8.8, 1.8, 4.8], collar_uvs, inflate=0.25),
        ]},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.40),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [
            make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.42),
            make_geo_cube([-8.3, 21.0, -2], [4, 3.5, 4], sh_r_uvs, inflate=0.52),
        ]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [
            make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.42),
            make_geo_cube([4.3, 20.4, -2], [4, 4.5, 4], sh_l_uvs, inflate=0.60),
        ]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.38),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.76),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.38),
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
    for ry in range(1, 7):
        sheet.set_px(fs, 2, ry, gold[0])
        sheet.set_px(fs, 5, ry, gold[0])

    # Rich Pleated Crimson Tabard Banner (dedicated 3D angled panels so it never clips into walking legs)
    tabard_uvs = alloc_symmetric_box(sheet, 4, 7, 1)
    sheet.fill_face(tabard_uvs["up"], crimson[3])
    sheet.fill_face(tabard_uvs["down"], gold[1])
    sheet.fill_face(tabard_uvs["east"], gold[0])
    sheet.fill_face(tabard_uvs["west"], gold[0])
    tb = tabard_uvs["north"]
    for ry in range(7):
        sheet.set_px(tb, 0, ry, gold[0] if ry % 2 == 0 else gold[1])
        sheet.set_px(tb, 3, ry, gold[0] if ry % 2 == 0 else gold[1])
        sheet.set_px(tb, 1, ry, crimson[1 if ry <= 3 else 2])
        sheet.set_px(tb, 2, ry, crimson[2 if ry <= 3 else 3])
    sheet.hline(tb, 6, gold[0], 0, 4)
    # Crisp black Blood Drop emblems near lower hem
    sheet.set_px(tb, 1, 4, black[4])
    sheet.set_px(tb, 1, 5, black[4])
    sheet.set_px(tb, 2, 5, black[4])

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

    # 4. Solid Gold Power Greaves & Sculpted Gold Sabatons (black joint seams, NO red cuffs)
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_metal_plate(f, gold, rivets=True)
    for f in ("north", "east", "west"):
        r = leg_uvs[f]
        sheet.hline(r, 4, gold[0])
        sheet.hline(r, 5, gold[1])
        sheet.hline(r, 6, gold[4])
    sheet.hline(leg_uvs["south"], 5, black[4])

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], gold[4])
    sheet.fill_face(boot_uvs["down"], black[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, gold, rivets=False)
        sheet.hline(r, 0, black[4])
        sheet.hline(r, 2, gold[0])
        sheet.hline(r, 4, black[4])

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    for f in waist_uvs.values():
        sheet.fill_face(f, C_TRANSPARENT)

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
        make_geo_cube([-2.0, 6.4, -3.45], [4.0, 6.0, 0.5], tabard_uvs, rotation=[-16, 0, 0], pivot=[0, 12.4, -3.2]),
        make_geo_cube([-2.0, 6.4, 2.95], [4.0, 6.0, 0.5], tabard_uvs, rotation=[12, 0, 0], pivot=[0, 12.4, 3.1]),
        make_geo_cube([-4.6, 22.8, -2.6], [9.2, 2.2, 5.2], collar_uvs, inflate=0.28),
    ]
    right_arm_cubes = [
        make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.42),
        make_geo_cube([-8.5, 20.3, -2.1], [4.2, 4.2, 4.2], sh_r_uvs, inflate=0.68),
    ]
    left_arm_cubes = [
        make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.42),
        make_geo_cube([4.3, 20.3, -2.1], [4.2, 4.2, 4.2], sh_l_uvs, inflate=0.68),
    ]
    left_boot_cubes = [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.78)]
    right_boot_cubes = [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.78)]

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

        # Commander Dante Jump-Pack: Twin Golden Thrusters + Parchment Core + Tall Upright White Wing Vanes
        pod_uvs = alloc_symmetric_box(sheet, 3, 7, 3)
        for f in pod_uvs.values():
            sheet.shade_metal_plate(f, gold, rivets=True)
        sheet.paint_beveled_trim(pod_uvs["up"], black, horizontal=True, pos=0)
        sheet.hline(pod_uvs["north"], 0, crimson[1], 1, 2)
        sheet.hline(pod_uvs["north"], 6, black[4])
        sheet.set_px(pod_uvs["north"], 1, 6, C_SOLAR_HI, emissive=True)

        core_uvs = alloc_symmetric_box(sheet, 4, 6, 2)
        for f in core_uvs.values():
            sheet.shade_metal_plate(f, gold, rivets=True)
        sheet.hline(core_uvs["north"], 1, ivory[0])
        sheet.hline(core_uvs["north"], 2, ivory[1])

        vane_uvs = alloc_symmetric_box(sheet, 2, 7, 1)
        for f in vane_uvs.values():
            sheet.shade_metal_plate(f, ivory, rivets=False)
        sheet.vline(vane_uvs["north"], 0, gold[1])
        sheet.set_px(vane_uvs["north"], 1, 0, C_SOLAR_HI, emissive=True)

        body_cubes.extend([
            make_geo_cube([-5.0, 14.5, 2.3], [3.2, 7.5, 2.6], pod_uvs),
            make_geo_cube([1.8, 14.5, 2.3], [3.2, 7.5, 2.6], pod_uvs),
            make_geo_cube([-2.2, 16.0, 2.2], [4.4, 6.0, 2.0], core_uvs),
            make_geo_cube([-4.6, 22.0, 3.0], [2.4, 6.8, 1.2], vane_uvs),
            make_geo_cube([2.2, 22.0, 3.0], [2.4, 6.8, 1.2], vane_uvs),
        ])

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
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.40),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": right_arm_cubes},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": left_arm_cubes},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.38),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.38),
        ]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


# ==============================================================================
# BERSERKER LINE:
#   gladiator (0, Mid): Spartan Helm + Sculpted Bronze Muscle Cuirass + Manica/Galerus
#   bloodsand_champion (1, Late T1): Prime Knight Artorias (Engraved Silver Steel + Royal Blue)
#   crimson_paragon (2, Late T2): Abysswalker Artorias (Abyss-Corrupted Left Arm + Tattered Blue Cape)
# ==============================================================================
def build_artorias_model(is_t2: bool):
    """Dark Souls Knight Artorias (T1 = Prime Knight, T2 = Abysswalker)."""
    sheet = TextureSheet64()
    steel = RAMP_IRON if is_t2 else RAMP_ARTORIAS_STEEL
    filigree = RAMP_ARTORIAS_STEEL
    blue = RAMP_ARTORIAS_BLUE
    eye_col = (C_ABYSS_CORE, C_ABYSS_HI) if is_t2 else (C_ART_T1_CORE, C_ART_T1_HI)
    rim1, rim2 = (C_RIM_ABYSS_1, C_RIM_ABYSS_2) if is_t2 else (C_RIM_ART_1, C_RIM_ART_2)

    # 1. Pointed Wolf-Knight Helm with intricate filigree & cascading royal-blue plume
    helm_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_metal_plate(helm_uvs[f], steel, rivets=False)
        sheet.paint_beveled_trim(helm_uvs[f], filigree, horizontal=True, pos=7)
        sheet.set_px(helm_uvs[f], 2, 2, filigree[0])
        sheet.set_px(helm_uvs[f], 5, 2, filigree[0])
        sheet.set_px(helm_uvs[f], 3, 4, filigree[1])
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    paint_artorias_visor_face(sheet, helm_uvs["north"], steel, eye_col, rim1, rim2)

    crown_uvs = alloc_symmetric_box(sheet, 5, 2, 7)
    for f in crown_uvs.values():
        sheet.shade_metal_plate(f, steel, rivets=False)
    sheet.paint_beveled_trim(crown_uvs["north"], filigree, horizontal=True, pos=0)
    sheet.paint_beveled_trim(crown_uvs["up"], filigree, horizontal=False, pos=2)

    plume_uvs = alloc_symmetric_box(sheet, 2, 2, 6)
    for f in plume_uvs.values():
        sheet.shade_cloth_panel(f, blue, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(plume_uvs["up"], blue, horizontal=False, pos=0)
    plume_tail_uvs = alloc_symmetric_box(sheet, 2, 5, 2)
    for f in plume_tail_uvs.values():
        sheet.shade_cloth_panel(f, blue, folds=True, ao_top=True, ao_bottom=True)
    if is_t2:
        sheet.set_px(plume_tail_uvs["north"], 1, 3, C_ABYSS_HI, emissive=True)
        sheet.set_px(plume_tail_uvs["north"], 0, 4, C_ABYSS_CORE, emissive=True)

    # 2. Engraved Artorias Cuirass over Dark Chainmail + Royal-Blue Surcoat (Tattered on T2)
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in ("north", "south", "east", "west"):
        paint_chainmail(sheet, body_uvs[f], steel)
    sheet.fill_face(body_uvs["up"], steel[4])
    sheet.fill_face(body_uvs["down"], C_TRANSPARENT)

    fn, fs = body_uvs["north"], body_uvs["south"]
    for r in (fn, fs):
        sheet.shade_metal_plate(r, steel, rivets=False)
        sheet.paint_beveled_trim(r, filigree, horizontal=True, pos=0, start=1, end=7)
        # Silver filigree spiral scrollwork on breastplate & backplate
        for px, py in ((1, 2), (2, 1), (5, 1), (6, 2), (2, 4), (5, 4), (1, 6), (6, 6)):
            sheet.set_px(r, px, py, filigree[0])
        sheet.vline(r, 3, filigree[1], 1, 7)
        sheet.vline(r, 4, filigree[2], 1, 7)
    if is_t2:
        # Glowing Abyssal chest scar & diagonal corrupted fissure
        for px, py, col in ((2, 3, C_ABYSS_HI), (3, 4, C_ABYSS_CORE), (4, 5, C_ABYSS_HI), (5, 6, C_ABYSS_MID)):
            sheet.set_px(fn, px, py, col, emissive=True)
        apply_rimlight(sheet, fn, [(2, 3), (3, 4), (4, 5), (5, 6)], C_RIM_ABYSS_1, C_RIM_ABYSS_2, (filigree[0],))
        sheet.set_px(fs, 3, 3, C_ABYSS_HI, emissive=True)
    else:
        sheet.set_px(fn, 3, 2, C_ART_T1_CORE, emissive=True)
        sheet.set_px(fn, 4, 2, C_ART_T1_HI, emissive=True)
        apply_rimlight(sheet, fn, [(3, 2), (4, 2)], C_RIM_ART_1, C_RIM_ART_2, (filigree[0],))

    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(body_uvs[f], RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, filigree[0])
    sheet.set_px(fn, 4, 8, filigree[1])

    # Royal-blue Artorias surcoat / tattered Abysswalker cloth (coat_uvs 8x13x4)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], blue, folds=True, ao_top=True, ao_bottom=True)
    cn, cs = coat_uvs["north"], coat_uvs["south"]
    for ry in range(13):
        for rx in range(8):
            if (ry <= 8 and 1 <= rx <= 6) or (ry >= 9 and 2 <= rx <= 5):
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 9):
        sheet.set_px(cn, 1, ry, filigree[0])
        sheet.set_px(cn, 6, ry, filigree[0])
    if is_t2:
        # Jagged tattered bottom hem + abyssal stains on T2 Abysswalker
        for rx, cut_y in ((0, 12), (1, 11), (2, 12), (5, 11), (6, 12), (7, 10)):
            for ry in range(cut_y, 13):
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
        for rx in (1, 4, 6):
            sheet.set_px(cn, rx, 10, C_ABYSS_MID, emissive=True)
        for ry in range(0, 8):
            for rx in range(1, 7):
                sheet.set_px(cs, rx, ry, C_TRANSPARENT)
        for rx, cut_y in ((1, 11), (3, 12), (6, 10)):
            for ry in range(cut_y, 13):
                sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    else:
        sheet.paint_beveled_trim(cn, filigree, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
        sheet.paint_beveled_trim(cn, filigree, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
        for ry in range(0, 8):
            for rx in range(1, 7):
                sheet.set_px(cs, rx, ry, C_TRANSPARENT)
        sheet.paint_beveled_trim(cs, filigree, horizontal=True, pos=12)
        for f in ("east", "west"):
            sheet.paint_beveled_trim(coat_uvs[f], filigree, horizontal=True, pos=12)
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    # 3. Arms: Chainmail + Engraved Gauntlets + Ornate Wolf Pauldrons (Left arm Abyss-corrupted on T2)
    right_arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = right_arm_uvs[f]
        paint_chainmail(sheet, r, steel)
        for ry in range(7, 12):
            sheet.hline(r, ry, steel[1 if ry == 8 else (4 if ry == 11 else 2)])
        sheet.set_px(r, 1, 9, filigree[0])
    sheet.fill_face(right_arm_uvs["up"], steel[4])
    sheet.fill_face(right_arm_uvs["down"], steel[4])

    if is_t2:
        left_arm_uvs = sheet.alloc_box(4, 12, 4)
        for f in ("north", "south", "east", "west"):
            r = left_arm_uvs[f]
            paint_chainmail(sheet, r, RAMP_IRON)
            for ry in range(6, 12):
                sheet.hline(r, ry, RAMP_IRON[2 if ry % 2 == 0 else 4])
            sheet.set_px(r, 1, 5, C_ABYSS_HI, emissive=True)
            sheet.set_px(r, 2, 7, C_ABYSS_CORE, emissive=True)
            sheet.set_px(r, 1, 9, C_ABYSS_HI, emissive=True)
        sheet.fill_face(left_arm_uvs["up"], RAMP_IRON[4])
        sheet.fill_face(left_arm_uvs["down"], RAMP_IRON[4])
    else:
        left_arm_uvs = right_arm_uvs

    sh_r_uvs = alloc_symmetric_box(sheet, 4, 4, 4)
    for f in sh_r_uvs.values():
        sheet.shade_metal_plate(f, steel, rivets=True)
        sheet.set_px(f, 1, 1, filigree[0])
        sheet.set_px(f, 2, 2, filigree[0])
    sheet.border_rect(sh_r_uvs["up"], filigree[0])

    if is_t2:
        sh_l_uvs = alloc_symmetric_box(sheet, 4, 4, 4)
        for f in sh_l_uvs.values():
            sheet.shade_metal_plate(f, RAMP_IRON, rivets=True)
            sheet.set_px(f, 1, 1, C_ABYSS_HI, emissive=True)
            sheet.set_px(f, 2, 2, C_ABYSS_CORE, emissive=True)
        sheet.border_rect(sh_l_uvs["up"], C_ABYSS_MID)
    else:
        sh_l_uvs = sh_r_uvs

    # 4. Slim engraved Wolf-Knight Greaves & Sabatons
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("north", "south", "east", "west"):
        r = leg_uvs[f]
        paint_chainmail(sheet, r, steel)
        for ry in range(4, 12):
            sheet.hline(r, ry, steel[1 if ry in (5, 8) else 2])
        sheet.set_px(r, 1, 6, filigree[0])
        if is_t2 and f != "south":
            sheet.set_px(r, 2, 8, C_ABYSS_HI, emissive=True)
    sheet.fill_face(leg_uvs["up"], steel[4])
    sheet.fill_face(leg_uvs["down"], steel[4])

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], steel[4])
    sheet.fill_face(boot_uvs["down"], steel[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, steel, rivets=True)
        sheet.paint_beveled_trim(r, filigree, horizontal=True, pos=0)
        if is_t2 and f == "north":
            sheet.set_px(r, 1, 2, C_ABYSS_HI, emissive=True)
            sheet.set_px(r, 2, 2, C_ABYSS_CORE, emissive=True)

    waist_uvs = alloc_symmetric_box(sheet, 8, 5, 4)
    sheet.shade_cloth_panel(waist_uvs["north"], blue, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_uvs["east"], blue, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_uvs["up"], C_TRANSPARENT)

    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.60),
        make_geo_cube([-2.5, 32.1, -4.4], [5, 1.8, 7.5], crown_uvs),
        make_geo_cube([-1, 32.8, -1.0], [2, 1.8, 6.0], plume_uvs),
        make_geo_cube([-1, 28.0, 4.4], [2, 5.2, 1.6], plume_tail_uvs),
    ]
    body_cubes = [
        make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
        make_geo_cube([-4, 10.2, -2], [8, 13.8, 4], coat_uvs, inflate=0.68),
    ]
    if is_t2:
        head_cubes.append(make_geo_cube([-1, 23.0, 4.8], [2, 5.4, 1.4], plume_tail_uvs))
        # Tattered asymmetric royal-blue Abysswalker cape on back
        cape_fb = sheet.alloc_rect(8, 13)
        cape_side = sheet.alloc_rect(1, 13)
        cape_cap = sheet.alloc_rect(8, 1)
        sheet.shade_cloth_panel(cape_fb, blue, folds=True, ao_top=True, ao_bottom=True)
        for rx, cut_y in ((0, 11), (3, 12), (4, 12), (7, 10)):
            for ry in range(cut_y, 13):
                sheet.set_px(cape_fb, rx, ry, C_TRANSPARENT)
        sheet.set_px(cape_fb, 2, 9, C_ABYSS_MID, emissive=True)
        sheet.set_px(cape_fb, 5, 10, C_ABYSS_HI, emissive=True)
        sheet.shade_cloth_panel(cape_side, blue, folds=False, ao_top=True, ao_bottom=True)
        sheet.fill_face(cape_cap, blue[2])
        cape_uvs = {"up": cape_cap, "down": cape_cap, "north": cape_fb, "south": cape_fb, "east": cape_side, "west": cape_side}
        body_cubes.append(make_geo_cube([-4.2, 9.5, 2.5], [8.4, 13.0, 1.0], cape_uvs))

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": body_cubes},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.38),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [
            make_geo_cube([-8, 12, -2], [4, 12, 4], right_arm_uvs, inflate=0.42),
            make_geo_cube([-8.5, 20.3, -2.1], [4.2, 4.4, 4.2], sh_r_uvs, inflate=0.60),
        ]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [
            make_geo_cube([4, 12, -2], [4, 12, 4], left_arm_uvs, inflate=0.42),
            make_geo_cube([4.3, 20.3, -2.1], [4.2, 4.4, 4.2], sh_l_uvs, inflate=0.60),
        ]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35),
        ]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
        ]},
    ]
    return bones, sheet


def build_berserker_model(tier_stage: int):
    """0 = Mid Gladiator (Spartan helm + Bronze Muscle Cuirass with abs), 1/2 = Artorias."""
    if tier_stage >= 1:
        return build_artorias_model(tier_stage == 2)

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
            make_geo_cube([-4, 12, -2], [8, 4, 4], waist_uvs, inflate=0.38),
        ]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [
            make_geo_cube([-8, 12, -2], [4, 12, 4], right_arm_uvs, inflate=0.44),
            make_geo_cube([-8.3, 20.5, -2], [4, 4, 4], sh_right_uvs, inflate=0.60),
            make_geo_cube([-8.8, 22.0, -2.2], [1.4, 5.2, 4.4], galerus_uvs),
        ]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [
            make_geo_cube([4, 12, -2], [4, 12, 4], left_arm_uvs, inflate=0.38),
        ]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35),
        ]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [
            make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70),
        ]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [
            make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35),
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
        if not is_mid and is_t2:
            for wx in (1, 14):
                chest.putpixel((wx, 1), RAMP_IVORY[0])
                chest.putpixel((wx, 2), C_SOLAR_CORE)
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
