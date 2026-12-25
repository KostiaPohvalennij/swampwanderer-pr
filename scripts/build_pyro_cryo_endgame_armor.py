#!/usr/bin/env python3
"""
Builds GeckoLib armor models, 5-stop Iron's Spells pixel-art textures (64x64 -> 128x128 NEAREST),
emissive masks (*_e.png), Blockbench .bbmodel projects, 16x16 item icons, item model JSONs,
and a 4-row multi-angle preview PNG for:
  - Pyromancer: cinderweaver (Late T1), infernal_paragon (Late T2)
  - Cryomancer: frostweaver (Late T1), glacial_paragon (Late T2)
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
    RAMP_LEATHER,
    ROOT,
    TextureSheet64,
    build_caster_3d_extras,
    make_geo_cube,
    paint_caster_micro_decor,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo,
)

# --- 5-stop hue-shifted palettes calibrated against ISS pyromancer.png & cryomancer.png ---
RAMP_ASH = (
    (82, 73, 75, 255),    # #52494B highlight
    (62, 54, 56, 255),    # #3E3638 light
    (43, 37, 39, 255),    # #2B2527 base charred obsidian cloth
    (30, 25, 27, 255),    # #1E191B shadow
    (19, 16, 18, 255),    # #131012 deep AO
)
RAMP_CRIMSON = (
    (181, 53, 58, 255),   # #B5353A highlight
    (143, 31, 36, 255),   # #8F1F24 light crimson
    (107, 18, 23, 255),   # #6B1217 base crimson
    (74, 11, 15, 255),    # #4A0B0F shadow
    (46, 6, 8, 255),      # #2E0608 deep crease
)
RAMP_OBSIDIAN_IRON = (
    (104, 102, 107, 255), # #68666B steel edge
    (76, 74, 80, 255),    # #4C4A50 light
    (50, 48, 54, 255),    # #323036 forged dark obsidian-iron
    (33, 31, 36, 255),    # #211F24 shadow
    (20, 18, 22, 255),    # #141216 deep bevel
)
C_EMBER_CORE = (255, 247, 194, 255)  # #FFF7C2 (_e)
C_EMBER_HI = (255, 170, 51, 255)     # #FFAA33 (_e)
C_EMBER_MID = (232, 84, 30, 255)     # #E8541E (_e)
C_RIM_EMBER_1 = (110, 44, 26, 255)   # #6E2C1A warm bounce
C_RIM_EMBER_2 = (71, 28, 18, 255)    # #471C12 far warm bounce

RAMP_GLACIER = (
    (86, 117, 143, 255),  # #56758F highlight
    (63, 90, 115, 255),   # #3F5A73 light glacial slate
    (43, 65, 87, 255),    # #2B4157 base glacial navy
    (30, 46, 63, 255),    # #1E2E3F shadow
    (19, 30, 41, 255),    # #131E29 deep AO
)
RAMP_FUR = (
    (248, 251, 248, 255), # #F8FBF8 snow highlight
    (218, 232, 226, 255), # #DAE8E2 light fur
    (181, 204, 196, 255), # #B5CCC4 mid winter fur
    (136, 166, 160, 255), # #88A6A0 fur shadow
    (94, 122, 120, 255),  # #5E7A78 deep fur crease
)
RAMP_SILVER = (
    (239, 246, 252, 255), # #EFF6FC bright silver glint
    (196, 215, 230, 255), # #C4D7E6 light silver
    (143, 168, 189, 255), # #8FA8BD forged frost-steel
    (93, 115, 135, 255),  # #5D7387 shadow
    (52, 67, 82, 255),    # #344352 deep bevel
)
C_FROST_CORE = (242, 254, 255, 255)  # #F2FEFF (_e)
C_FROST_HI = (148, 238, 255, 255)    # #94EEFF (_e)
C_FROST_MID = (74, 199, 240, 255)    # #4AC7F0 (_e)
C_RIM_FROST_1 = (46, 105, 133, 255)  # #2E6985 cool bounce
C_RIM_FROST_2 = (29, 68, 89, 255)    # #1D4459 far cool bounce


def apply_rimlight(sheet: TextureSheet64, rect, em_coords, rim1, rim2, skip_glint=()):
    _, _, w, h = rect
    for ex, ey in em_coords:
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, -1), (-1, 1), (1, 1)):
            nx, ny = ex + dx, ey + dy
            if not (0 <= nx < w and 0 <= ny < h) or sheet.is_em(rect, nx, ny):
                continue
            cur = sheet.get_px(rect, nx, ny)
            if cur[3] < 200:
                continue
            tint = rim1 if abs(dx) + abs(dy) == 1 else rim2
            if abs(dx) + abs(dy) == 2 and cur in skip_glint:
                continue
            sheet.set_px(rect, nx, ny, ((cur[0] + tint[0] * 2) // 3, (cur[1] + tint[1] * 2) // 3, (cur[2] + tint[2] * 2) // 3, 255))


def shade_fur_strip(sheet: TextureSheet64, rect, horizontal=True, pos=0, start=0, end=None):
    _, _, w, h = rect
    limit = (w if horizontal else h) if end is None else end
    for i in range(start, limit):
        col = RAMP_FUR[0] if i % 3 == 1 else (RAMP_FUR[2] if i % 3 == 0 else RAMP_FUR[1])
        if horizontal:
            sheet.set_px(rect, i, pos, col)
        else:
            sheet.set_px(rect, pos, i, col)


# ==============================================================================
# 1. PYROMANCER T1: CINDERWEAVER
# ==============================================================================
def build_cinderweaver_model():
    sheet = TextureSheet64()

    # Charred wizard brim (15x1x15) with radial AO + bronze rivets + beveled gold/bronze rim
    brim_top = sheet.alloc_rect(15, 15)
    brim_edge = sheet.alloc_rect(15, 1)
    brim_uvs = {"up": brim_top, "down": brim_top, "north": brim_edge, "south": brim_edge, "east": brim_edge, "west": brim_edge}
    sheet.shade_cloth_panel(brim_top, RAMP_ASH, folds=False, ao_top=False, ao_bottom=False)
    for j in range(15):
        for i in range(15):
            if 3 <= i <= 11 and 3 <= j <= 11:
                sheet.set_px(brim_top, i, j, RAMP_ASH[4])
            elif 2 <= i <= 12 and 2 <= j <= 12:
                sheet.set_px(brim_top, i, j, RAMP_ASH[3])
            elif i in (1, 13) or j in (1, 13):
                sheet.set_px(brim_top, i, j, RAMP_CRIMSON[3] if (i + j) % 2 == 0 else RAMP_ASH[2])
            if i in (0, 14) or j in (0, 14):
                mid_dist = min(abs(i - 7), abs(j - 7))
                if i in (0, 14) and j in (0, 14):
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[4])
                elif mid_dist <= 1:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[0])
                else:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[2])
    for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)):
        sheet.set_px(brim_top, cx, cy, RAMP_BRASS[0])
    sheet.paint_beveled_trim(brim_edge, RAMP_BRASS, horizontal=True, pos=0)

    def alloc_hat_tier(w: int, h: int, unique_front: bool = False):
        cap = sheet.alloc_rect(w, w)
        front = sheet.alloc_rect(w, h)
        side = sheet.alloc_rect(w, h) if unique_front else front
        sheet.shade_cloth_panel(cap, RAMP_ASH, folds=False, ao_top=False)
        for ix in (0, w - 1):
            sheet.vline(cap, ix, RAMP_ASH[3])
        sheet.shade_cloth_panel(front, RAMP_ASH, folds=True, ao_top=True)
        if side is not front:
            sheet.shade_cloth_panel(side, RAMP_ASH, folds=True, ao_top=True)
        return {"up": cap, "down": cap, "north": front, "south": side, "east": side, "west": side}

    hat_t1_uvs = alloc_hat_tier(9, 4, unique_front=True)
    sheet.hline(hat_t1_uvs["north"], 1, RAMP_ASH[4])
    sheet.hline(hat_t1_uvs["south"], 1, RAMP_ASH[4])
    sheet.paint_beveled_trim(hat_t1_uvs["north"], RAMP_CRIMSON, horizontal=True, pos=2)
    sheet.paint_beveled_trim(hat_t1_uvs["north"], RAMP_BRASS, horizontal=True, pos=3)
    sheet.paint_beveled_trim(hat_t1_uvs["south"], RAMP_CRIMSON, horizontal=True, pos=2)
    sheet.hline(hat_t1_uvs["south"], 3, RAMP_BRASS[3])
    # Gold clasp framing ONLY glowing ember gem on Cinderweaver
    for rx in range(3, 6):
        for ry in range(1, 4):
            c = RAMP_BRASS[4] if (ry == 3 and rx in (3, 5)) else (RAMP_BRASS[0] if ry == 1 and rx in (3, 5) else RAMP_BRASS[2])
            sheet.set_px(hat_t1_uvs["north"], rx, ry, c)
    sheet.set_px(hat_t1_uvs["north"], 4, 2, C_EMBER_CORE, emissive=True)
    sheet.set_px(hat_t1_uvs["north"], 4, 1, C_EMBER_HI, emissive=True)
    sheet.set_px(hat_t1_uvs["north"], 4, 3, C_EMBER_MID, emissive=True)
    apply_rimlight(sheet, hat_t1_uvs["north"], ((4, 1), (4, 2), (4, 3)), C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))

    hat_spire_cap = sheet.alloc_rect(5, 5)
    hat_spire_front = sheet.alloc_rect(5, 8)
    hat_spire_side = sheet.alloc_rect(5, 8)
    sheet.shade_cloth_panel(hat_spire_cap, RAMP_ASH, folds=False, ao_top=False)
    sheet.shade_cloth_panel(hat_spire_front, RAMP_ASH, folds=True, ao_top=True)
    sheet.shade_cloth_panel(hat_spire_side, RAMP_ASH, folds=True, ao_top=True)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_BRASS, horizontal=True, pos=7)
    for ry, col in ((2, C_EMBER_MID), (3, C_EMBER_CORE), (4, C_EMBER_HI), (5, C_EMBER_MID)):
        sheet.set_px(hat_spire_front, 2, ry, col, emissive=True)
    apply_rimlight(sheet, hat_spire_front, ((2, 2), (2, 3), (2, 4), (2, 5)), C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))
    hat_spire_uvs = {"up": hat_spire_cap, "down": hat_spire_cap, "north": hat_spire_front, "south": hat_spire_side, "east": hat_spire_side, "west": hat_spire_side}

    hat_tip_cap = sheet.alloc_rect(3, 3)
    hat_tip_side = sheet.alloc_rect(3, 4)
    sheet.shade_cloth_panel(hat_tip_cap, RAMP_ASH, folds=False, ao_top=False)
    sheet.set_px(hat_tip_cap, 1, 1, RAMP_BRASS[0])
    sheet.shade_cloth_panel(hat_tip_side, RAMP_ASH, folds=True, ao_top=True)
    sheet.set_px(hat_tip_side, 1, 0, RAMP_ASH[0])
    sheet.set_px(hat_tip_side, 1, 1, C_EMBER_HI, emissive=True)
    hat_tip_uvs = {"up": hat_tip_cap, "down": hat_tip_cap, "north": hat_tip_side, "south": hat_tip_side, "east": hat_tip_side, "west": hat_tip_side}

    # Crimson inner tunic + vertical gold fire runes + leather belt
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 1, RAMP_BRASS[1])
    sheet.vline(fn, 3, RAMP_CRIMSON[4], 2, 8)
    sheet.vline(fn, 4, RAMP_CRIMSON[3], 2, 8)
    for ry in (2, 4, 6):
        sheet.set_px(fn, 2, ry, RAMP_BRASS[0] if ry == 2 else RAMP_BRASS[1])
        sheet.set_px(fn, 5, ry, RAMP_BRASS[0] if ry == 2 else RAMP_BRASS[1])
    for ry in (3, 5):
        sheet.set_px(fn, 1, ry, RAMP_BRASS[2])
        sheet.set_px(fn, 6, ry, RAMP_BRASS[2])
    sheet.hline(fn, 7, RAMP_CRIMSON[4])
    sheet.hline(fn, 10, RAMP_CRIMSON[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 8, RAMP_BRASS[1])
    sheet.set_px(fn, 3, 9, RAMP_BRASS[3])
    sheet.set_px(fn, 4, 9, RAMP_BRASS[4])
    fs = body_uvs["south"]
    sheet.paint_beveled_trim(fs, RAMP_BRASS, horizontal=True, pos=0, start=2, end=6)
    # Glowing fiery ember rune sigil visible through coat's open back window (cols 1..6, rows 0..7)
    for rx, ry, col in (
        (3, 2, C_EMBER_HI), (4, 2, C_EMBER_CORE),
        (2, 3, C_EMBER_MID), (3, 3, C_EMBER_CORE), (4, 3, C_EMBER_HI), (5, 3, C_EMBER_MID),
        (3, 4, C_EMBER_CORE), (4, 4, C_EMBER_CORE),
        (2, 5, C_EMBER_MID), (3, 5, C_EMBER_HI), (5, 5, C_EMBER_MID),
        (3, 6, C_EMBER_MID), (4, 6, C_EMBER_HI),
    ):
        sheet.set_px(fs, rx, ry, col, emissive=True)
    apply_rimlight(sheet, fs, ((3, 2), (4, 2), (3, 3), (4, 3), (3, 4), (4, 4), (3, 5), (3, 6), (4, 6)), C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))
    sheet.hline(fs, 7, RAMP_CRIMSON[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    # Charred ash outer coat (8x13x4, stops cleanly at Y=10.5)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_BRASS[0] if ry == 1 else (RAMP_BRASS[3] if ry in (8, 9) else RAMP_BRASS[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        col = RAMP_BRASS[1] if ry == 10 else RAMP_BRASS[3]
        sheet.set_px(cn, 2, ry, col)
        sheet.set_px(cn, 5, ry, col)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_ASH[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
        sheet.set_px(cs, 5, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_BRASS, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_CRIMSON[3])
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=9)
        sheet.hline(r, 10, RAMP_OBSIDIAN_IRON[1])
        sheet.hline(r, 11, RAMP_OBSIDIAN_IRON[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_OBSIDIAN_IRON, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_BRASS[3])
    sheet.set_px(sh_uvs["up"], 1, 0, RAMP_BRASS[1])
    sheet.set_px(sh_uvs["up"], 2, 0, RAMP_BRASS[1])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_CRIMSON, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_CRIMSON, horizontal=False, pos=1, start=2, end=10)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_CRIMSON, horizontal=False, pos=2, start=2, end=10)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_ASH[4])
    sheet.fill_face(boot_uvs["down"], RAMP_OBSIDIAN_IRON[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_OBSIDIAN_IRON, rivets=False)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_CRIMSON[3])
        sheet.hline(r, 2, RAMP_OBSIDIAN_IRON[1])
        sheet.set_px(r, 1, 2, RAMP_OBSIDIAN_IRON[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_BRASS, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_BRASS, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_BRASS, RAMP_CRIMSON[0], C_EMBER_HI, emissive=True)
    cinder_extras = build_caster_3d_extras(sheet, RAMP_BRASS, RAMP_LEATHER, C_EMBER_CORE, C_EMBER_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-8.0, 29.0, -8.0], [16, 1, 16], brim_uvs, rotation=[5, 0, 0], pivot=[0, 29.6, 0]),
                make_geo_cube([-4.75, 29.25, -4.75], [9.5, 4.75, 9.5], hat_t1_uvs),
                make_geo_cube([-2.6, 33.4, -2.6], [5.2, 7.6, 5.2], hat_spire_uvs, rotation=[-17.5, 0, 0], pivot=[0, 33.4, -2.0]),
                make_geo_cube([-1.4, 39.6, 0.7], [2.8, 3.6, 2.8], hat_tip_uvs, rotation=[-32, 0, 0], pivot=[0, 39.6, 2.1]),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.68),
            ] + cinder_extras,
        },
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
    ]
    return bones, sheet


# ==============================================================================
# 2. PYROMANCER T2: INFERNAL PARAGON
# ==============================================================================
def build_infernal_paragon_model():
    sheet = TextureSheet64()

    brim_top = sheet.alloc_rect(15, 15)
    brim_edge = sheet.alloc_rect(15, 1)
    brim_uvs = {"up": brim_top, "down": brim_top, "north": brim_edge, "south": brim_edge, "east": brim_edge, "west": brim_edge}
    sheet.shade_metal_plate(brim_top, RAMP_OBSIDIAN_IRON, rivets=False)
    for j in range(15):
        for i in range(15):
            if 3 <= i <= 11 and 3 <= j <= 11:
                sheet.set_px(brim_top, i, j, RAMP_OBSIDIAN_IRON[4])
            elif 2 <= i <= 12 and 2 <= j <= 12:
                sheet.set_px(brim_top, i, j, RAMP_CRIMSON[4])
            if i in (0, 14) or j in (0, 14):
                mid_dist = min(abs(i - 7), abs(j - 7))
                if i in (0, 14) and j in (0, 14):
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[4])
                elif mid_dist <= 1:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[0])
                else:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[2])
    for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)):
        sheet.set_px(brim_top, cx, cy, RAMP_BRASS[0])
    sheet.paint_beveled_trim(brim_edge, RAMP_BRASS, horizontal=True, pos=0)

    hat_low_top = sheet.alloc_rect(9, 9)
    hat_low_front = sheet.alloc_rect(9, 4)
    hat_low_side = sheet.alloc_rect(9, 4)
    sheet.shade_metal_plate(hat_low_top, RAMP_OBSIDIAN_IRON)
    sheet.shade_cloth_panel(hat_low_front, RAMP_ASH, folds=True, ao_top=True)
    sheet.shade_cloth_panel(hat_low_side, RAMP_ASH, folds=True, ao_top=True)
    sheet.paint_beveled_trim(hat_low_front, RAMP_CRIMSON, horizontal=True, pos=2)
    sheet.paint_beveled_trim(hat_low_front, RAMP_BRASS, horizontal=True, pos=3)
    sheet.paint_beveled_trim(hat_low_side, RAMP_CRIMSON, horizontal=True, pos=2)
    sheet.hline(hat_low_side, 3, RAMP_BRASS[3])
    for rx in range(3, 6):
        for ry in range(1, 4):
            c = RAMP_BRASS[4] if (ry == 3 and rx in (3, 5)) else (RAMP_BRASS[0] if ry == 1 and rx in (3, 5) else RAMP_BRASS[2])
            sheet.set_px(hat_low_front, rx, ry, c)
    sheet.set_px(hat_low_front, 4, 2, C_EMBER_CORE, emissive=True)
    sheet.set_px(hat_low_front, 4, 1, C_EMBER_HI, emissive=True)
    apply_rimlight(sheet, hat_low_front, ((4, 1), (4, 2)), C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))
    hat_low_uvs = {"up": hat_low_top, "down": hat_low_top, "north": hat_low_front, "south": hat_low_side, "east": hat_low_side, "west": hat_low_side}

    # Tall pointed Iron's Spellbooks-style wizard spire + curved tip (replaces flat top-hat)
    hat_spire_cap = sheet.alloc_rect(6, 6)
    hat_spire_front = sheet.alloc_rect(6, 8)
    hat_spire_side = sheet.alloc_rect(6, 8)
    sheet.shade_cloth_panel(hat_spire_cap, RAMP_ASH, folds=False, ao_top=False)
    sheet.shade_cloth_panel(hat_spire_front, RAMP_ASH, folds=True, ao_top=False, ao_bottom=True)
    sheet.shade_cloth_panel(hat_spire_side, RAMP_ASH, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=False, pos=0, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=False, pos=5, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_CRIMSON, horizontal=False, pos=0, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_CRIMSON, horizontal=False, pos=5, start=0, end=7)
    for ry, col in ((1, C_EMBER_MID), (2, C_EMBER_HI), (3, C_EMBER_CORE), (4, C_EMBER_CORE), (5, C_EMBER_HI)):
        sheet.set_px(hat_spire_front, 2, ry, col, emissive=True)
        sheet.set_px(hat_spire_front, 3, ry, C_EMBER_HI if ry != 3 else C_EMBER_CORE, emissive=True)
    apply_rimlight(sheet, hat_spire_front, ((2, 2), (3, 2), (2, 3), (3, 3), (2, 4), (3, 4)), C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))
    hat_spire_uvs = {"up": hat_spire_cap, "down": hat_spire_cap, "north": hat_spire_front, "south": hat_spire_side, "east": hat_spire_side, "west": hat_spire_side}

    hat_tip_cap = sheet.alloc_rect(3, 3)
    hat_tip_side = sheet.alloc_rect(3, 4)
    sheet.fill_face(hat_tip_cap, RAMP_BRASS[0])
    sheet.shade_cloth_panel(hat_tip_side, RAMP_ASH, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(hat_tip_side, RAMP_BRASS, horizontal=True, pos=0)
    sheet.set_px(hat_tip_side, 1, 1, C_EMBER_CORE, emissive=True)
    sheet.set_px(hat_tip_side, 1, 2, C_EMBER_HI, emissive=True)
    hat_tip_uvs = {"up": hat_tip_cap, "down": hat_tip_cap, "north": hat_tip_side, "south": hat_tip_side, "east": hat_tip_side, "west": hat_tip_side}

    # Flat 2D high-res glowing solar-ember diamond rune decal (only south face visible, zero 3D box edges)
    sig_fb = sheet.alloc_rect(8, 8)
    sig_empty = sheet.alloc_rect(1, 1)
    sheet.fill_face(sig_empty, C_TRANSPARENT)
    for sy in range(8):
        for sx in range(8):
            dist = abs(sx - 3.5) + abs(sy - 3.5)
            if dist > 4.6:
                sheet.set_px(sig_fb, sx, sy, C_TRANSPARENT)
            elif dist >= 3.2:
                sheet.set_px(sig_fb, sx, sy, RAMP_BRASS[0] if sy < 4 else RAMP_BRASS[2])
            elif dist >= 2.0:
                sheet.set_px(sig_fb, sx, sy, C_EMBER_HI if (sx + sy) % 2 == 0 else C_EMBER_CORE, emissive=True)
            elif sx in (3, 4) and sy in (3, 4):
                sheet.set_px(sig_fb, sx, sy, C_EMBER_CORE, emissive=True)
            else:
                sheet.set_px(sig_fb, sx, sy, C_TRANSPARENT)
    back_sigil_uvs = {"up": sig_empty, "down": sig_empty, "north": sig_empty, "south": sig_fb, "east": sig_empty, "west": sig_empty}

    prong_uvs = sheet.alloc_box(1, 3, 1)
    sheet.paint_all_faces(prong_uvs, RAMP_BRASS[3])
    sheet.fill_face(prong_uvs["up"], C_EMBER_HI, emissive=True)
    for f in ("north", "south", "east", "west"):
        sheet.set_px(prong_uvs[f], 0, 0, RAMP_BRASS[0])
        sheet.set_px(prong_uvs[f], 0, 1, RAMP_BRASS[2])
        sheet.set_px(prong_uvs[f], 0, 2, RAMP_BRASS[4])

    # Molten Obsidian Chestplate + 3 glowing magma furnace ribs + back crossed gold harness
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_metal_plate(f, RAMP_OBSIDIAN_IRON)
    fn = body_uvs["north"]
    sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, C_EMBER_CORE, emissive=True)
    sheet.set_px(fn, 4, 1, C_EMBER_CORE, emissive=True)
    for ry in range(2, 7):
        sheet.set_px(fn, 3, ry, RAMP_BRASS[4] if ry % 2 else RAMP_BRASS[3])
        sheet.set_px(fn, 4, ry, RAMP_BRASS[3] if ry % 2 else RAMP_BRASS[2])
    em_chest = [(3, 1), (4, 1)]
    for ry in (2, 4, 6):
        sheet.set_px(fn, 1, ry, C_EMBER_HI, emissive=True)
        sheet.set_px(fn, 2, ry, C_EMBER_CORE, emissive=True)
        sheet.set_px(fn, 5, ry, C_EMBER_CORE, emissive=True)
        sheet.set_px(fn, 6, ry, C_EMBER_HI, emissive=True)
        em_chest.extend([(1, ry), (2, ry), (5, ry), (6, ry)])
    apply_rimlight(sheet, fn, em_chest, C_RIM_EMBER_1, C_RIM_EMBER_2, (RAMP_BRASS[0],))
    for ry in (3, 5):
        sheet.set_px(fn, 0, ry, RAMP_BRASS[3])
        sheet.set_px(fn, 7, ry, RAMP_BRASS[3])
    sheet.hline(fn, 7, RAMP_OBSIDIAN_IRON[4])
    sheet.hline(fn, 10, RAMP_CRIMSON[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 8, RAMP_BRASS[1])
    sheet.set_px(fn, 3, 9, RAMP_BRASS[3])
    sheet.set_px(fn, 4, 9, RAMP_BRASS[4])
    fs = body_uvs["south"]
    sheet.shade_cloth_panel(fs, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(fs, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    for ry in range(1, 8):
        x_a = 1 + (ry - 1) * 5 // 6
        x_b = 6 - (ry - 1) * 5 // 6
        if ry + 1 < 8:
            sheet.set_px(fs, x_a, ry + 1, RAMP_CRIMSON[4])
            sheet.set_px(fs, x_b, ry + 1, RAMP_CRIMSON[4])
        col = RAMP_BRASS[0] if ry in (3, 4) else (RAMP_BRASS[1] if ry in (2, 5) else RAMP_BRASS[3])
        sheet.set_px(fs, x_a, ry, col)
        sheet.set_px(fs, x_b, ry, col)
    sheet.set_px(fs, 3, 3, RAMP_BRASS[0])
    sheet.set_px(fs, 4, 3, RAMP_BRASS[1])
    sheet.set_px(fs, 3, 4, C_EMBER_MID, emissive=True)
    sheet.set_px(fs, 4, 4, RAMP_BRASS[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_BRASS[0] if ry == 1 else (RAMP_BRASS[3] if ry in (8, 9) else RAMP_BRASS[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        col = RAMP_BRASS[1] if ry == 10 else RAMP_BRASS[3]
        sheet.set_px(cn, 2, ry, col)
        sheet.set_px(cn, 5, ry, col)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_ASH[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
        sheet.set_px(cs, 5, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_BRASS, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    collar_uvs = sheet.alloc_box(9, 2, 5)
    for f in ("south", "east", "west"):
        sheet.shade_metal_plate(collar_uvs[f], RAMP_OBSIDIAN_IRON)
        sheet.paint_beveled_trim(collar_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(collar_uvs[f], 1, RAMP_CRIMSON[3])
    sheet.fill_face(collar_uvs["north"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 7, RAMP_ASH[4])
        sheet.paint_beveled_trim(r, RAMP_CRIMSON, horizontal=True, pos=8)
        sheet.hline(r, 9, RAMP_OBSIDIAN_IRON[1])
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=10)
        sheet.hline(r, 11, RAMP_OBSIDIAN_IRON[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_OBSIDIAN_IRON, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_BRASS[3])
    sheet.set_px(sh_uvs["up"], 1, 0, RAMP_BRASS[0])
    sheet.set_px(sh_uvs["up"], 2, 0, RAMP_BRASS[0])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_CRIMSON, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_ASH, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_BRASS, horizontal=False, pos=1, start=2, end=9)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_BRASS, horizontal=False, pos=2, start=2, end=9)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_ASH[4])
    sheet.fill_face(boot_uvs["down"], RAMP_OBSIDIAN_IRON[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_OBSIDIAN_IRON)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_CRIMSON[4])
        sheet.hline(r, 2, RAMP_OBSIDIAN_IRON[1])
        sheet.set_px(r, 1, 2, RAMP_OBSIDIAN_IRON[0])
    sheet.set_px(boot_uvs["east"], 1, 2, C_RIM_EMBER_1)
    sheet.set_px(boot_uvs["east"], 2, 2, C_RIM_EMBER_1)
    sheet.set_px(boot_uvs["west"], 1, 2, C_RIM_EMBER_1)
    sheet.set_px(boot_uvs["west"], 2, 2, C_RIM_EMBER_1)

    conduit_uvs = sheet.alloc_box(1, 3, 2)
    sheet.paint_all_faces(conduit_uvs, RAMP_BRASS[4])
    for f in ("east", "west"):
        r = conduit_uvs[f]
        sheet.set_px(r, 0, 1, C_EMBER_HI, emissive=True)
        sheet.set_px(r, 1, 1, C_EMBER_CORE, emissive=True)
        apply_rimlight(sheet, r, ((0, 1), (1, 1)), C_RIM_EMBER_1, C_RIM_EMBER_2)
    sheet.set_px(conduit_uvs["north"], 0, 1, C_EMBER_HI, emissive=True)
    sheet.set_px(conduit_uvs["south"], 0, 1, C_EMBER_HI, emissive=True)
    sheet.fill_face(conduit_uvs["up"], RAMP_BRASS[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_CRIMSON, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_BRASS, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_BRASS, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_BRASS, RAMP_CRIMSON[0], C_EMBER_CORE, emissive=True)
    infernal_extras = build_caster_3d_extras(sheet, RAMP_BRASS, RAMP_CRIMSON, C_EMBER_CORE, C_EMBER_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-8.0, 29.0, -8.0], [16, 1, 16], brim_uvs, rotation=[5, 0, 0], pivot=[0, 29.6, 0]),
                make_geo_cube([-4.75, 29.25, -4.75], [9.5, 4.75, 9.5], hat_low_uvs),
                make_geo_cube([-2.75, 33.4, -2.75], [5.5, 8.0, 5.5], hat_spire_uvs, rotation=[-17.5, 0, 0], pivot=[0, 33.4, -2.0]),
                make_geo_cube([-1.5, 40.0, 0.85], [3.0, 4.0, 3.0], hat_tip_uvs, rotation=[-32, 0, 0], pivot=[0, 40.0, 2.3]),
                # Stepped flame-gold prongs attached flush to lower crown
                make_geo_cube([-4.9, 32.2, -4.9], [1, 2.5, 1], prong_uvs),
                make_geo_cube([-4.2, 34.4, -4.9], [1, 2.0, 1], prong_uvs),
                make_geo_cube([3.9, 32.2, -4.9], [1, 2.5, 1], prong_uvs),
                make_geo_cube([3.2, 34.4, -4.9], [1, 2.0, 1], prong_uvs),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.70),
                make_geo_cube([-4.5, 23, -2.5], [9, 2, 5], collar_uvs, inflate=0.25),
                make_geo_cube([-2.5, 16.0, 2.58], [5.0, 5.0, 0.05], back_sigil_uvs),
            ] + infernal_extras,
        },
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
    ]
    return bones, sheet


# ==============================================================================
# 3. CRYOMANCER T1: FROSTWEAVER (Deep White-Fur Winter Hood!)
# ==============================================================================
def build_frostweaver_model():
    sheet = TextureSheet64()

    # Deep fur-lined hood (8x8x8) with OPEN TRANSPARENT FACE WINDOW on north!
    hood_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_cloth_panel(hood_uvs[f], RAMP_GLACIER, folds=True, ao_top=False, ao_bottom=True)
    sheet.fill_face(hood_uvs["down"], C_TRANSPARENT)
    # Fur lining along front edges of sides & top
    shade_fur_strip(sheet, hood_uvs["up"], horizontal=True, pos=7)
    shade_fur_strip(sheet, hood_uvs["east"], horizontal=False, pos=7)
    shade_fur_strip(sheet, hood_uvs["west"], horizontal=False, pos=0)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_SILVER, horizontal=True, pos=7)
    # Front (north): snow-white fur cowl framing a fully transparent 6x6 face opening (rx=1..6, ry=2..7)!
    hn = hood_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    shade_fur_strip(sheet, hn, horizontal=True, pos=0)
    shade_fur_strip(sheet, hn, horizontal=True, pos=1)
    shade_fur_strip(sheet, hn, horizontal=False, pos=0, start=1, end=8)
    shade_fur_strip(sheet, hn, horizontal=False, pos=7, start=1, end=8)
    # Silver brow clasp + ONLY glowing ice crystal on Frostweaver
    sheet.set_px(hn, 2, 0, RAMP_SILVER[3])
    sheet.set_px(hn, 5, 0, RAMP_SILVER[3])
    sheet.set_px(hn, 3, 0, RAMP_SILVER[0])
    sheet.set_px(hn, 4, 0, RAMP_SILVER[1])
    sheet.set_px(hn, 3, 1, C_FROST_CORE, emissive=True)
    sheet.set_px(hn, 4, 1, C_FROST_HI, emissive=True)
    apply_rimlight(sheet, hn, ((3, 1), (4, 1)), C_RIM_FROST_1, C_RIM_FROST_2, (RAMP_SILVER[0],))

    # Trailing winter hood tail behind head (7x3x3)
    tail_uvs = sheet.alloc_box(7, 3, 3)
    for f in tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=False, ao_bottom=True)
    shade_fur_strip(sheet, tail_uvs["south"], horizontal=True, pos=2)

    # Glacier tunic + silver frost runes + leather belt with silver buckle
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    shade_fur_strip(sheet, fn, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, RAMP_SILVER[0])
    sheet.set_px(fn, 4, 1, RAMP_SILVER[1])
    sheet.vline(fn, 3, RAMP_GLACIER[4], 2, 8)
    sheet.vline(fn, 4, RAMP_GLACIER[3], 2, 8)
    for ry in (2, 4, 6):
        sheet.set_px(fn, 2, ry, RAMP_SILVER[0] if ry == 2 else RAMP_SILVER[1])
        sheet.set_px(fn, 5, ry, RAMP_SILVER[0] if ry == 2 else RAMP_SILVER[1])
    for ry in (3, 5):
        sheet.set_px(fn, 1, ry, RAMP_SILVER[2])
        sheet.set_px(fn, 6, ry, RAMP_SILVER[2])
    sheet.hline(fn, 7, RAMP_GLACIER[4])
    sheet.hline(fn, 10, RAMP_GLACIER[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_SILVER[0])
    sheet.set_px(fn, 4, 8, RAMP_SILVER[1])
    sheet.set_px(fn, 3, 9, RAMP_SILVER[3])
    sheet.set_px(fn, 4, 9, RAMP_SILVER[4])
    fs = body_uvs["south"]
    shade_fur_strip(sheet, fs, horizontal=True, pos=0, start=1, end=7)
    for ry in (2, 4, 6):
        sheet.set_px(fs, 2, ry, RAMP_SILVER[1])
        sheet.set_px(fs, 5, ry, RAMP_SILVER[1])
    for ry in (3, 5):
        sheet.set_px(fs, 1, ry, RAMP_SILVER[3])
        sheet.set_px(fs, 6, ry, RAMP_SILVER[3])
    sheet.hline(fs, 7, RAMP_GLACIER[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    # Fur-trimmed winter coat (8x13x4)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    shade_fur_strip(sheet, cn, horizontal=False, pos=1, start=0, end=10)
    shade_fur_strip(sheet, cn, horizontal=False, pos=6, start=0, end=10)
    shade_fur_strip(sheet, cn, horizontal=False, pos=2, start=10, end=13)
    shade_fur_strip(sheet, cn, horizontal=False, pos=5, start=10, end=13)
    shade_fur_strip(sheet, cn, horizontal=True, pos=12, start=0, end=3)
    shade_fur_strip(sheet, cn, horizontal=True, pos=12, start=5, end=8)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_GLACIER[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_FUR[1])
        sheet.set_px(cs, 5, ry, RAMP_FUR[1])
    shade_fur_strip(sheet, cs, horizontal=True, pos=12, start=0, end=3)
    shade_fur_strip(sheet, cs, horizontal=True, pos=12, start=5, end=8)
    for f in ("east", "west"):
        shade_fur_strip(sheet, coat_uvs[f], horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_GLACIER[4])
        shade_fur_strip(sheet, r, horizontal=True, pos=9)
        sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=10)
        sheet.hline(r, 11, RAMP_SILVER[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_SILVER, rivets=(f == sh_uvs["up"]))
    for f in ("north", "south", "east", "west"):
        shade_fur_strip(sheet, sh_uvs[f], horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_SILVER, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_SILVER, horizontal=False, pos=1, start=2, end=10)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_SILVER, horizontal=False, pos=2, start=2, end=10)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_GLACIER[4])
    sheet.fill_face(boot_uvs["down"], RAMP_SILVER[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_SILVER)
        shade_fur_strip(sheet, r, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_GLACIER[3])
        sheet.hline(r, 2, RAMP_SILVER[1])
        sheet.set_px(r, 1, 2, RAMP_SILVER[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_SILVER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_SILVER, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_SILVER, RAMP_FUR[0], C_FROST_HI, emissive=True)
    frost_extras = build_caster_3d_extras(sheet, RAMP_SILVER, RAMP_GLACIER, C_FROST_CORE, C_FROST_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.62),
                make_geo_cube([-3.5, 29.2, 3.8], [7, 3, 3], tail_uvs, inflate=0.2),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.68),
            ] + frost_extras,
        },
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
    ]
    return bones, sheet


# ==============================================================================
# 4. CRYOMANCER T2: GLACIAL PARAGON (Crowned Fur Hood + Ice Diadem!)
# ==============================================================================
def build_glacial_paragon_model():
    sheet = TextureSheet64()

    hood_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_metal_plate(hood_uvs[f], RAMP_GLACIER)
    sheet.fill_face(hood_uvs["down"], C_TRANSPARENT)
    shade_fur_strip(sheet, hood_uvs["up"], horizontal=True, pos=7)
    sheet.paint_beveled_trim(hood_uvs["up"], RAMP_SILVER, horizontal=True, pos=0)
    shade_fur_strip(sheet, hood_uvs["east"], horizontal=False, pos=7)
    shade_fur_strip(sheet, hood_uvs["west"], horizontal=False, pos=0)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_SILVER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_SILVER, horizontal=True, pos=7)
    # Open face window (north rows 2..7, cols 1..6 transparent) framed by white fur + silver brow + frost gem
    hn = hood_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.paint_beveled_trim(hn, RAMP_SILVER, horizontal=True, pos=0)
    shade_fur_strip(sheet, hn, horizontal=True, pos=1)
    shade_fur_strip(sheet, hn, horizontal=False, pos=0, start=1, end=8)
    shade_fur_strip(sheet, hn, horizontal=False, pos=7, start=1, end=8)
    sheet.set_px(hn, 3, 0, C_FROST_CORE, emissive=True)
    sheet.set_px(hn, 4, 0, C_FROST_CORE, emissive=True)
    sheet.set_px(hn, 3, 1, C_FROST_HI, emissive=True)
    sheet.set_px(hn, 4, 1, C_FROST_HI, emissive=True)
    apply_rimlight(sheet, hn, ((3, 0), (4, 0), (3, 1), (4, 1)), C_RIM_FROST_1, C_RIM_FROST_2, (RAMP_SILVER[0],))

    tail_uvs = sheet.alloc_box(7, 3, 3)
    for f in tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(tail_uvs["up"], RAMP_SILVER, horizontal=True, pos=0)
    shade_fur_strip(sheet, tail_uvs["south"], horizontal=True, pos=2)

    # Ice-silver diadem prongs rising cleanly from hood brow
    prong_uvs = sheet.alloc_box(1, 3, 1)
    sheet.paint_all_faces(prong_uvs, RAMP_SILVER[3])
    sheet.fill_face(prong_uvs["up"], C_FROST_CORE, emissive=True)
    for f in ("north", "south", "east", "west"):
        sheet.set_px(prong_uvs[f], 0, 0, C_FROST_HI, emissive=True)
        sheet.set_px(prong_uvs[f], 0, 1, RAMP_SILVER[1])
        sheet.set_px(prong_uvs[f], 0, 2, RAMP_SILVER[4])

    # Forged Frost-Steel Chestplate + 3 glowing glacial veins + crossed silver back harness
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_metal_plate(f, RAMP_SILVER)
    fn = body_uvs["north"]
    sheet.shade_metal_plate(fn, RAMP_GLACIER)
    sheet.paint_beveled_trim(fn, RAMP_SILVER, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, C_FROST_CORE, emissive=True)
    sheet.set_px(fn, 4, 1, C_FROST_CORE, emissive=True)
    for ry in range(2, 7):
        sheet.set_px(fn, 3, ry, RAMP_SILVER[4] if ry % 2 else RAMP_SILVER[2])
        sheet.set_px(fn, 4, ry, RAMP_SILVER[2] if ry % 2 else RAMP_SILVER[1])
    em_chest = [(3, 1), (4, 1)]
    for ry in (2, 4, 6):
        sheet.set_px(fn, 1, ry, C_FROST_HI, emissive=True)
        sheet.set_px(fn, 2, ry, C_FROST_CORE, emissive=True)
        sheet.set_px(fn, 5, ry, C_FROST_CORE, emissive=True)
        sheet.set_px(fn, 6, ry, C_FROST_HI, emissive=True)
        em_chest.extend([(1, ry), (2, ry), (5, ry), (6, ry)])
    apply_rimlight(sheet, fn, em_chest, C_RIM_FROST_1, C_RIM_FROST_2, (RAMP_SILVER[0],))
    for ry in (3, 5):
        sheet.set_px(fn, 0, ry, RAMP_SILVER[2])
        sheet.set_px(fn, 7, ry, RAMP_SILVER[2])
    sheet.hline(fn, 7, RAMP_GLACIER[4])
    sheet.hline(fn, 10, RAMP_GLACIER[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_SILVER[0])
    sheet.set_px(fn, 4, 8, RAMP_SILVER[1])
    sheet.set_px(fn, 3, 9, RAMP_SILVER[3])
    sheet.set_px(fn, 4, 9, RAMP_SILVER[4])
    fs = body_uvs["south"]
    sheet.shade_cloth_panel(fs, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(fs, RAMP_SILVER, horizontal=True, pos=0, start=1, end=7)
    for ry in range(1, 8):
        x_a = 1 + (ry - 1) * 5 // 6
        x_b = 6 - (ry - 1) * 5 // 6
        if ry + 1 < 8:
            sheet.set_px(fs, x_a, ry + 1, RAMP_GLACIER[4])
            sheet.set_px(fs, x_b, ry + 1, RAMP_GLACIER[4])
        col = RAMP_SILVER[0] if ry in (3, 4) else (RAMP_SILVER[1] if ry in (2, 5) else RAMP_SILVER[3])
        sheet.set_px(fs, x_a, ry, col)
        sheet.set_px(fs, x_b, ry, col)
    sheet.set_px(fs, 3, 3, RAMP_SILVER[0])
    sheet.set_px(fs, 4, 3, RAMP_SILVER[1])
    sheet.set_px(fs, 3, 4, C_FROST_MID, emissive=True)
    sheet.set_px(fs, 4, 4, RAMP_SILVER[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_SILVER[0] if ry == 1 else (RAMP_FUR[1] if ry % 2 == 0 else RAMP_SILVER[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        col = RAMP_SILVER[1] if ry == 10 else RAMP_SILVER[3]
        sheet.set_px(cn, 2, ry, col)
        sheet.set_px(cn, 5, ry, col)
    shade_fur_strip(sheet, cn, horizontal=True, pos=12, start=0, end=3)
    shade_fur_strip(sheet, cn, horizontal=True, pos=12, start=5, end=8)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_GLACIER[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_SILVER[1] if ry < 12 else RAMP_SILVER[4])
        sheet.set_px(cs, 5, ry, RAMP_SILVER[1] if ry < 12 else RAMP_SILVER[4])
    shade_fur_strip(sheet, cs, horizontal=True, pos=12, start=0, end=3)
    shade_fur_strip(sheet, cs, horizontal=True, pos=12, start=5, end=8)
    for f in ("east", "west"):
        shade_fur_strip(sheet, coat_uvs[f], horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    collar_uvs = sheet.alloc_box(9, 2, 5)
    for f in ("south", "east", "west"):
        shade_fur_strip(sheet, collar_uvs[f], horizontal=True, pos=0)
        sheet.paint_beveled_trim(collar_uvs[f], RAMP_SILVER, horizontal=True, pos=1)
    sheet.fill_face(collar_uvs["north"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 7, RAMP_GLACIER[4])
        shade_fur_strip(sheet, r, horizontal=True, pos=8)
        sheet.hline(r, 9, RAMP_SILVER[2])
        sheet.paint_beveled_trim(r, RAMP_SILVER, horizontal=True, pos=10)
        sheet.hline(r, 11, RAMP_SILVER[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_SILVER, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_GLACIER[2])
    sheet.set_px(sh_uvs["up"], 1, 0, RAMP_SILVER[0])
    sheet.set_px(sh_uvs["up"], 2, 0, RAMP_SILVER[0])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_SILVER, horizontal=True, pos=0)
        shade_fur_strip(sheet, sh_uvs[f], horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_SILVER, horizontal=False, pos=1, start=2, end=9)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_SILVER, horizontal=False, pos=2, start=2, end=9)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_GLACIER[4])
    sheet.fill_face(boot_uvs["down"], RAMP_SILVER[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_SILVER)
        shade_fur_strip(sheet, r, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_GLACIER[3])
        sheet.hline(r, 2, RAMP_SILVER[1])
        sheet.set_px(r, 1, 2, RAMP_SILVER[0])
    sheet.set_px(boot_uvs["east"], 1, 2, C_RIM_FROST_1)
    sheet.set_px(boot_uvs["east"], 2, 2, C_RIM_FROST_1)
    sheet.set_px(boot_uvs["west"], 1, 2, C_RIM_FROST_1)
    sheet.set_px(boot_uvs["west"], 2, 2, C_RIM_FROST_1)

    conduit_uvs = sheet.alloc_box(1, 3, 2)
    sheet.paint_all_faces(conduit_uvs, RAMP_SILVER[4])
    for f in ("east", "west"):
        r = conduit_uvs[f]
        sheet.set_px(r, 0, 1, C_FROST_HI, emissive=True)
        sheet.set_px(r, 1, 1, C_FROST_CORE, emissive=True)
        apply_rimlight(sheet, r, ((0, 1), (1, 1)), C_RIM_FROST_1, C_RIM_FROST_2)
    sheet.set_px(conduit_uvs["north"], 0, 1, C_FROST_HI, emissive=True)
    sheet.set_px(conduit_uvs["south"], 0, 1, C_FROST_HI, emissive=True)
    sheet.fill_face(conduit_uvs["up"], RAMP_SILVER[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_GLACIER, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_SILVER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_SILVER, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_SILVER, RAMP_FUR[0], C_FROST_CORE, emissive=True)
    glacial_extras = build_caster_3d_extras(sheet, RAMP_SILVER, RAMP_GLACIER, C_FROST_CORE, C_FROST_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.65),
                make_geo_cube([-3.5, 29.2, 3.8], [7, 3, 3], tail_uvs, inflate=0.22),
                # Zero-rotation stepped ice-silver diadem prongs rising from hood brow
                make_geo_cube([-4.2, 31.8, -4.4], [1, 2.5, 1], prong_uvs),
                make_geo_cube([-3.4, 34.0, -4.4], [1, 2.0, 1], prong_uvs),
                make_geo_cube([3.2, 31.8, -4.4], [1, 2.5, 1], prong_uvs),
                make_geo_cube([2.4, 34.0, -4.4], [1, 2.0, 1], prong_uvs),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.70),
                make_geo_cube([-4.5, 23, -2.5], [9, 2, 5], collar_uvs, inflate=0.25),
            ] + glacial_extras,
        },
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
    ]
    return bones, sheet


def make_elemental_icons(tier_id: str, element: str, is_t2: bool):
    """Generates 4 crisp 16x16 icons matching each set's silhouette (hat vs hood) & 5-stop palette."""
    is_pyro = element == "pyro"
    cramp = RAMP_ASH if is_pyro else RAMP_GLACIER
    inner = RAMP_CRIMSON if is_pyro else RAMP_FUR
    tramp = RAMP_BRASS if is_pyro else RAMP_SILVER
    iramp = RAMP_OBSIDIAN_IRON if is_pyro else RAMP_SILVER
    em_core = C_EMBER_CORE if is_pyro else C_FROST_CORE
    em_hi = C_EMBER_HI if is_pyro else C_FROST_HI
    em_rim = C_RIM_EMBER_1 if is_pyro else C_RIM_FROST_1

    out_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    out_dir.mkdir(parents=True, exist_ok=True)
    model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    model_dir.mkdir(parents=True, exist_ok=True)

    def put_sym(img, x, y, col):
        img.putpixel((x, y), col)
        img.putpixel((15 - x, y), col)

    # 1. Helmet (Hat for Pyro, Fur Hood for Cryo)
    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    if is_pyro:
        if is_t2:
            for x in range(5, 8):
                put_sym(helm, x, 3, tramp[0] if x == 5 else tramp[2])
                for y in range(4, 9):
                    put_sym(helm, x, y, (tramp[1] if y < 6 else tramp[3]) if x == 5 else cramp[1 if (x == 6 and y < 7) else 2])
            for y in range(4, 9):
                put_sym(helm, 3 if y in (4, 5) else 4, y, em_hi if y == 4 else (tramp[1] if y == 5 else tramp[3]))
            for x in range(4, 8):
                put_sym(helm, x, 9, inner[1] if x < 6 else tramp[1])
                put_sym(helm, x, 10, tramp[4] if x == 4 else tramp[2])
            helm.putpixel((7, 9), em_core)
            helm.putpixel((8, 9), em_core)
            helm.putpixel((7, 10), em_hi)
            helm.putpixel((8, 10), em_hi)
            for x in range(1, 8):
                put_sym(helm, x, 11, tramp[1] if x <= 2 else iramp[2])
                put_sym(helm, x, 12, tramp[4] if x <= 2 else iramp[4])
        else:
            helm.putpixel((9, 2), cramp[0])
            helm.putpixel((8, 3), cramp[1])
            helm.putpixel((9, 3), cramp[2])
            for y in range(4, 6):
                for x in range(6, 10):
                    helm.putpixel((x, y), cramp[1] if x == 6 else (cramp[3] if x == 9 else cramp[2]))
            for y in range(6, 9):
                for x in range(5, 11):
                    helm.putpixel((x, y), cramp[1] if x in (5, 6) else (cramp[4] if x == 10 else cramp[2]))
            for x in range(4, 12):
                helm.putpixel((x, 9), inner[1] if x not in (7, 8) else tramp[0])
                helm.putpixel((x, 10), tramp[4] if x in (4, 11) else tramp[2])
            helm.putpixel((7, 9), em_core)
            helm.putpixel((8, 9), em_core)
            helm.putpixel((7, 10), em_hi)
            helm.putpixel((8, 10), em_hi)
            for x in range(1, 8):
                put_sym(helm, x, 11, tramp[1] if x == 1 else (cramp[1] if x <= 3 else cramp[3]))
                put_sym(helm, x, 12, tramp[4] if x <= 2 else cramp[4])
    else:
        # Cryo Deep Winter Fur Hood (+ Ice Diadem Prongs on T2)
        if is_t2:
            put_sym(helm, 4, 2, em_core)
            put_sym(helm, 4, 3, em_hi)
            put_sym(helm, 3, 4, tramp[1])
            put_sym(helm, 3, 5, tramp[3])
        for x in range(4, 8):
            put_sym(helm, x, 3, tramp[1] if is_t2 else cramp[1])
            put_sym(helm, x, 4, RAMP_FUR[0] if x >= 6 else RAMP_FUR[1])
        for y in range(5, 13):
            put_sym(helm, 3, y, cramp[2 if y < 10 else 3])
            put_sym(helm, 4, y, RAMP_FUR[1 if y % 2 else 0])
            if y >= 11:
                put_sym(helm, 5, y, RAMP_FUR[2])
                put_sym(helm, 6, y, cramp[3])
                put_sym(helm, 7, y, cramp[4])
        helm.putpixel((7, 4), em_core)
        helm.putpixel((8, 4), em_core)
        helm.putpixel((7, 5), em_hi)
        helm.putpixel((8, 5), em_hi)
    helm.save(out_dir / f"{tier_id}_helmet.png")

    # 2. Chestplate (Robes)
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(2, 6):
            if y == 2:
                col = tramp[0] if x in (3, 4) else tramp[3]
            elif x == 2:
                col = tramp[3]
            else:
                col = iramp[1 if y == 3 else 2]
            put_sym(chest, x, y, col)
    for y in range(5, 10):
        for x in range(2, 4):
            put_sym(chest, x, y, (RAMP_FUR[1] if (not is_pyro and y == 9) else tramp[2]) if y == 9 else (cramp[3] if x == 2 else cramp[2]))
    for y in range(3, 14):
        for x in range(4, 8):
            col = inner[2] if (is_pyro and not is_t2 and x >= 5 and y < 9) else cramp[2]
            if x == 4 and y >= 4:
                col = RAMP_FUR[1] if (not is_pyro and not is_t2) else (tramp[1] if y < 8 else tramp[3])
            elif is_t2 and x in (5, 6) and y in (5, 7):
                col = em_core if x == 6 else em_hi
            elif is_t2 and x == 5 and y in (4, 6):
                col = em_rim
            elif not is_t2 and x == 5 and y in (4, 6):
                col = tramp[0 if y == 4 else 1]
            elif y == 8:
                col = cramp[4]
            elif y == 9:
                col = RAMP_LEATHER[2]
            elif y >= 11 and x == 7:
                col = C_TRANSPARENT
            elif y >= 11 and x == 6:
                col = RAMP_FUR[1] if not is_pyro else (tramp[2] if y < 13 else tramp[4])
            put_sym(chest, x, y, col)
    chest.putpixel((7, 9), tramp[0])
    chest.putpixel((8, 9), tramp[1])
    chest.save(out_dir / f"{tier_id}_chestplate.png")

    # 3. Leggings
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(4, 8):
            put_sym(legs, x, y, tramp[1 if x >= 6 else 3] if y == 2 else cramp[2])
    for y in range(5, 14):
        for x in range(4, 7):
            if x == 4 and y < 12:
                col = tramp[2 if y % 3 else 0]
            elif x == 5:
                col = cramp[1 if y < 9 else 2]
            else:
                col = cramp[3]
            if y == 13:
                col = tramp[4]
            put_sym(legs, x, y, col)
    legs.save(out_dir / f"{tier_id}_leggings.png")

    # 4. Boots
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(6, 13):
        for x in range(3, 6):
            if y == 6:
                col = RAMP_FUR[1] if not is_pyro else tramp[1 if x == 4 else 3]
            elif y == 7:
                col = cramp[3]
            elif y == 12:
                col = iramp[4]
            elif is_t2 and x == 3 and y in (9, 10):
                col = em_core if y == 9 else em_hi
            elif is_t2 and x == 4 and y in (9, 10):
                col = em_rim
            elif y in (9, 10):
                col = iramp[1 if x == 4 else 2]
            else:
                col = iramp[2]
            put_sym(boots, x, y, col)
    for x in range(2, 6):
        put_sym(boots, x, 11, tramp[2] if x == 2 else iramp[1 if x == 3 else 2])
        put_sym(boots, x, 12, iramp[4])
    boots.save(out_dir / f"{tier_id}_boots.png")

    for slot in ("helmet", "chestplate", "leggings", "boots"):
        m_json = {"parent": "minecraft:item/generated", "textures": {"layer0": f"swampwanderer:item/{tier_id}_{slot}"}}
        with open(model_dir / f"{tier_id}_{slot}.json", "w", encoding="utf-8") as f:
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
        ("cinderweaver", build_cinderweaver_model, "pyro", False),
        ("infernal_paragon", build_infernal_paragon_model, "pyro", True),
        ("frostweaver", build_frostweaver_model, "cryo", False),
        ("glacial_paragon", build_glacial_paragon_model, "cryo", True),
    ]

    preview = Image.new("RGBA", (1320, 1860), (19, 28, 44, 255))
    draw = ImageDraw.Draw(preview)

    for row_idx, (name, builder, elem, is_t2) in enumerate(sets):
        bones, sheet = builder()
        tex_128 = sheet.base.resize((128, 128), Image.Resampling.NEAREST)
        em_128 = sheet.emissive.resize((128, 128), Image.Resampling.NEAREST)

        geo_obj = to_geckolib_json(bones)
        validate_geo(geo_obj, name)

        with open(geo_dir / f"{name}.geo.json", "w", encoding="utf-8") as f:
            json.dump(geo_obj, f, indent=2)

        tex_128.save(tex_dir / f"{name}.png")
        em_128.save(tex_dir / f"{name}_e.png")

        bb_obj = to_bbmodel_json(name, bones, tex_128)
        with open(bb_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
            json.dump(bb_obj, f, indent=2)

        icons = make_elemental_icons(name, elem, is_t2)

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
    preview_path = ARTIFACTS_DIR / "pyro_cryo_endgame_preview.png"
    preview.save(preview_path)
    print(f"Saved preview -> {preview_path}")


if __name__ == "__main__":
    main()
