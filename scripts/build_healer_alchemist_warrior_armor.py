#!/usr/bin/env python3
"""
Builds GeckoLib armor models, 5-stop Iron's Spells pixel-art textures (64x64 -> 128x128 NEAREST),
emissive masks (*_e.png for Healer/Alchemist), Blockbench .bbmodel projects, 16x16 item icons,
item model JSONs, and a 5-row multi-angle preview PNG for:
  - Healer:    dawnweaver (Late T1), celestial_paragon (Late T2)
  - Alchemist: venomweaver (Late T1), plague_paragon (Late T2)
  - Warrior:   wayfarer_warrior (Starter — humble travel-worn gambeson & open iron cap, NO glow)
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
    build_caster_3d_extras,
    make_geo_cube,
    paint_caster_micro_decor,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo,
)
from build_pyro_cryo_endgame_armor import apply_rimlight

# --- 5-stop hue-shifted palettes ---
# Healer (ISS priest.png inspired: ivory pearl, royal plum, radiant gold)
RAMP_IVORY = (
    (250, 248, 246, 255), # #FAF8F6
    (232, 227, 224, 255), # #E8E3E0
    (207, 199, 196, 255), # #CFC7C4
    (168, 158, 158, 255), # #A89E9E
    (122, 112, 117, 255), # #7A7075
)
RAMP_PLUM = (
    (158, 104, 136, 255), # #9E6888
    (125, 77, 107, 255),  # #7D4D6B
    (94, 54, 80, 255),    # #5E3650
    (66, 35, 56, 255),    # #422338
    (41, 20, 35, 255),    # #291423
)
RAMP_GOLD = (
    (255, 244, 184, 255), # #FFF4B8
    (242, 201, 76, 255),  # #F2C94C
    (212, 155, 39, 255),  # #D49B27
    (150, 102, 21, 255),  # #966615
    (84, 53, 9, 255),     # #543509
)
C_SUN_CORE = (255, 252, 224, 255)   # #FFFCE0 (_e)
C_SUN_HI = (255, 225, 105, 255)     # #FFE169 (_e)
C_SUN_MID = (245, 183, 39, 255)     # #F5B727 (_e)
C_RIM_SUN_1 = (122, 99, 41, 255)
C_RIM_SUN_2 = (79, 63, 27, 255)

# Alchemist (ISS plagued.png inspired: dark moss, deep alchemical plum, emerald venom)
RAMP_MOSS = (
    (78, 92, 81, 255),    # #4E5C51
    (58, 70, 61, 255),    # #3A463D
    (40, 49, 42, 255),    # #28312A
    (27, 34, 29, 255),    # #1B221D
    (17, 22, 18, 255),    # #111612
)
RAMP_DARK_PLUM = (
    (102, 69, 105, 255),  # #664569
    (76, 50, 79, 255),    # #4C324F
    (54, 33, 56, 255),    # #362138
    (36, 21, 38, 255),    # #241526
    (22, 12, 23, 255),    # #160C17
)
C_VENOM_CORE = (227, 255, 230, 255) # #E3FFE6 (_e)
C_VENOM_HI = (107, 245, 122, 255)   # #6BF57A (_e)
C_VENOM_MID = (40, 184, 78, 255)    # #28B84E (_e)
C_RIM_VENOM_1 = (30, 92, 50, 255)
C_RIM_VENOM_2 = (19, 59, 33, 255)
C_VIAL_GLASS = (168, 196, 120, 255)

# Starter Warrior (Wayfarer: humble travel-worn gambeson + muted iron, NO glow)
RAMP_GAMBESON = (
    (107, 115, 102, 255), # #6B7366
    (81, 89, 77, 255),    # #51594D
    (59, 66, 56, 255),    # #3B4238
    (40, 46, 38, 255),    # #282E26
    (25, 29, 24, 255),    # #191D18
)
RAMP_WORN_STEEL = (
    (156, 164, 176, 255), # #9CA4B0
    (118, 126, 138, 255), # #767E8A
    (82, 88, 99, 255),    # #525863
    (54, 59, 68, 255),    # #363B44
    (32, 35, 41, 255),    # #202329
)


# ==============================================================================
# 1. HEALER T1: DAWNWEAVER (Ivory & Plum Hood + Golden Circlet)
# ==============================================================================
def build_dawnweaver_model():
    sheet = TextureSheet64()

    hood_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_cloth_panel(hood_uvs[f], RAMP_IVORY, folds=True, ao_top=False, ao_bottom=True)
    sheet.fill_face(hood_uvs["down"], C_TRANSPARENT)
    sheet.paint_beveled_trim(hood_uvs["up"], RAMP_GOLD, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hood_uvs["east"], RAMP_GOLD, horizontal=False, pos=7)
    sheet.paint_beveled_trim(hood_uvs["west"], RAMP_GOLD, horizontal=False, pos=0)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_GOLD, horizontal=True, pos=7)
    # Open transparent face window (rx=1..6, ry=2..7) framed by ivory cowl + golden circlet + sunlit gem
    hn = hood_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.paint_beveled_trim(hn, RAMP_GOLD, horizontal=True, pos=0)
    sheet.hline(hn, 1, RAMP_IVORY[1])
    sheet.vline(hn, 0, RAMP_IVORY[2], 1, 8)
    sheet.vline(hn, 7, RAMP_IVORY[2], 1, 8)
    sheet.set_px(hn, 0, 7, RAMP_GOLD[2])
    sheet.set_px(hn, 7, 7, RAMP_GOLD[2])
    sheet.set_px(hn, 3, 0, RAMP_GOLD[0])
    sheet.set_px(hn, 4, 0, RAMP_GOLD[0])
    sheet.set_px(hn, 3, 1, C_SUN_CORE, emissive=True)
    sheet.set_px(hn, 4, 1, C_SUN_HI, emissive=True)
    apply_rimlight(sheet, hn, ((3, 1), (4, 1)), C_RIM_SUN_1, C_RIM_SUN_2, (RAMP_GOLD[0],))

    tail_uvs = sheet.alloc_box(7, 3, 3)
    for f in tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_IVORY, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(tail_uvs["south"], RAMP_GOLD, horizontal=True, pos=2)

    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    sheet.paint_beveled_trim(fn, RAMP_GOLD, horizontal=True, pos=0, start=1, end=7)
    for ry in range(1, 8):
        sheet.set_px(fn, 3, ry, RAMP_PLUM[1 if ry % 2 else 2])
        sheet.set_px(fn, 4, ry, RAMP_PLUM[2 if ry % 2 else 3])
    for ry in (2, 4, 6):
        sheet.set_px(fn, 2, ry, RAMP_GOLD[0 if ry == 2 else 1])
        sheet.set_px(fn, 5, ry, RAMP_GOLD[0 if ry == 2 else 1])
    sheet.hline(fn, 7, RAMP_IVORY[4])
    sheet.hline(fn, 10, RAMP_IVORY[4])
    sheet.paint_beveled_trim(fn, RAMP_PLUM, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_PLUM[4])
    sheet.set_px(fn, 3, 8, RAMP_GOLD[0])
    sheet.set_px(fn, 4, 8, RAMP_GOLD[1])
    sheet.set_px(fn, 3, 9, RAMP_GOLD[3])
    sheet.set_px(fn, 4, 9, RAMP_GOLD[4])
    fs = body_uvs["south"]
    sheet.paint_beveled_trim(fs, RAMP_GOLD, horizontal=True, pos=0, start=2, end=6)
    for ry in range(1, 8):
        sheet.set_px(fs, 3, ry, RAMP_PLUM[2])
        sheet.set_px(fs, 4, ry, RAMP_PLUM[3])
    sheet.hline(fs, 8, RAMP_PLUM[2])
    sheet.hline(fs, 9, RAMP_PLUM[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_PLUM[2])
        sheet.hline(body_uvs[f], 9, RAMP_PLUM[4])

    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_GOLD[0] if ry == 1 else (RAMP_GOLD[3] if ry in (8, 9) else RAMP_GOLD[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        sheet.set_px(cn, 2, ry, RAMP_GOLD[1 if ry == 10 else 3])
        sheet.set_px(cn, 5, ry, RAMP_GOLD[1 if ry == 10 else 3])
    sheet.paint_beveled_trim(cn, RAMP_GOLD, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_GOLD, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_PLUM[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_GOLD[2])
        sheet.set_px(cs, 5, ry, RAMP_GOLD[2])
    sheet.paint_beveled_trim(cs, RAMP_GOLD, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_GOLD, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_GOLD, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_PLUM[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_PLUM[2])
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=9)
        sheet.hline(r, 10, RAMP_IVORY[2])
        sheet.hline(r, 11, RAMP_GOLD[3])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IVORY, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_GOLD[2])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_GOLD, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_PLUM, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_GOLD, horizontal=False, pos=1, start=2, end=10)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_GOLD, horizontal=False, pos=2, start=2, end=10)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_PLUM[4])
    sheet.fill_face(boot_uvs["down"], RAMP_IVORY[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_IVORY)
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_PLUM[3])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_GOLD, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_GOLD, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_GOLD, RAMP_PLUM[0], C_SUN_HI, emissive=True)
    dawn_extras = build_caster_3d_extras(sheet, RAMP_GOLD, RAMP_PLUM, C_SUN_CORE, C_SUN_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.60),
            make_geo_cube([-3.5, 29.2, 3.8], [7, 3, 3], tail_uvs, inflate=0.2),
        ]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
            make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.68),
        ] + dawn_extras},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.38)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]},
    ]
    return bones, sheet


# ==============================================================================
# 2. HEALER T2: CELESTIAL PARAGON (Crowned Ivory Hood + Golden Halo Arch!)
# ==============================================================================
def build_celestial_paragon_model():
    sheet = TextureSheet64()

    hood_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_cloth_panel(hood_uvs[f], RAMP_IVORY, folds=True, ao_top=False, ao_bottom=True)
    sheet.fill_face(hood_uvs["down"], C_TRANSPARENT)
    sheet.paint_beveled_trim(hood_uvs["up"], RAMP_GOLD, horizontal=True, pos=0)
    sheet.paint_beveled_trim(hood_uvs["up"], RAMP_GOLD, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hood_uvs["east"], RAMP_GOLD, horizontal=False, pos=7)
    sheet.paint_beveled_trim(hood_uvs["west"], RAMP_GOLD, horizontal=False, pos=0)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_GOLD, horizontal=True, pos=7)
    hn = hood_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.paint_beveled_trim(hn, RAMP_GOLD, horizontal=True, pos=0)
    sheet.hline(hn, 1, RAMP_IVORY[1])
    sheet.vline(hn, 0, RAMP_GOLD[2], 1, 8)
    sheet.vline(hn, 7, RAMP_GOLD[2], 1, 8)
    sheet.set_px(hn, 3, 0, C_SUN_CORE, emissive=True)
    sheet.set_px(hn, 4, 0, C_SUN_CORE, emissive=True)
    sheet.set_px(hn, 3, 1, C_SUN_HI, emissive=True)
    sheet.set_px(hn, 4, 1, C_SUN_HI, emissive=True)
    apply_rimlight(sheet, hn, ((3, 0), (4, 0), (3, 1), (4, 1)), C_RIM_SUN_1, C_RIM_SUN_2, (RAMP_GOLD[0],))

    tail_uvs = sheet.alloc_box(7, 3, 3)
    for f in tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_IVORY, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(tail_uvs["up"], RAMP_GOLD, horizontal=True, pos=0)
    sheet.paint_beveled_trim(tail_uvs["south"], RAMP_GOLD, horizontal=True, pos=2)

    # Floating golden halo crown ring (shared compact rects to keep 64x64 atlas tight)
    halo_fb = sheet.alloc_rect(8, 1)
    halo_side = sheet.alloc_rect(6, 1)
    sheet.paint_beveled_trim(halo_fb, RAMP_GOLD, horizontal=True, pos=0)
    sheet.set_px(halo_fb, 3, 0, C_SUN_CORE, emissive=True)
    sheet.set_px(halo_fb, 4, 0, C_SUN_CORE, emissive=True)
    sheet.paint_beveled_trim(halo_side, RAMP_GOLD, horizontal=True, pos=0)
    sheet.set_px(halo_side, 2, 0, C_SUN_HI, emissive=True)
    sheet.set_px(halo_side, 3, 0, C_SUN_HI, emissive=True)
    halo_uvs = {"up": halo_fb, "down": halo_fb, "north": halo_fb, "south": halo_fb, "east": halo_fb, "west": halo_fb}
    halo_side_uvs = {"up": halo_side, "down": halo_side, "north": halo_side, "south": halo_side, "east": halo_side, "west": halo_side}

    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IVORY)
    fn = body_uvs["north"]
    sheet.paint_beveled_trim(fn, RAMP_GOLD, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, C_SUN_CORE, emissive=True)
    sheet.set_px(fn, 4, 1, C_SUN_CORE, emissive=True)
    for ry in range(2, 7):
        sheet.set_px(fn, 3, ry, RAMP_GOLD[3] if ry % 2 else RAMP_GOLD[1])
        sheet.set_px(fn, 4, ry, RAMP_GOLD[1] if ry % 2 else RAMP_GOLD[0])
    em_chest = [(3, 1), (4, 1)]
    for ry in (2, 4, 6):
        sheet.set_px(fn, 1, ry, C_SUN_HI, emissive=True)
        sheet.set_px(fn, 2, ry, C_SUN_CORE, emissive=True)
        sheet.set_px(fn, 5, ry, C_SUN_CORE, emissive=True)
        sheet.set_px(fn, 6, ry, C_SUN_HI, emissive=True)
        em_chest.extend([(1, ry), (2, ry), (5, ry), (6, ry)])
    apply_rimlight(sheet, fn, em_chest, C_RIM_SUN_1, C_RIM_SUN_2, (RAMP_GOLD[0],))
    sheet.hline(fn, 7, RAMP_IVORY[4])
    sheet.hline(fn, 10, RAMP_PLUM[4])
    sheet.paint_beveled_trim(fn, RAMP_PLUM, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_PLUM[4])
    sheet.set_px(fn, 3, 8, RAMP_GOLD[0])
    sheet.set_px(fn, 4, 8, RAMP_GOLD[1])
    sheet.set_px(fn, 3, 9, RAMP_GOLD[3])
    sheet.set_px(fn, 4, 9, RAMP_GOLD[4])
    fs = body_uvs["south"]
    sheet.shade_cloth_panel(fs, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(fs, RAMP_GOLD, horizontal=True, pos=0, start=1, end=7)
    for ry in range(1, 8):
        x_a = 1 + (ry - 1) * 5 // 6
        x_b = 6 - (ry - 1) * 5 // 6
        if ry + 1 < 8:
            sheet.set_px(fs, x_a, ry + 1, RAMP_PLUM[4])
            sheet.set_px(fs, x_b, ry + 1, RAMP_PLUM[4])
        col = RAMP_GOLD[0] if ry in (3, 4) else RAMP_GOLD[2]
        sheet.set_px(fs, x_a, ry, col)
        sheet.set_px(fs, x_b, ry, col)
    sheet.set_px(fs, 3, 3, C_SUN_CORE, emissive=True)
    sheet.set_px(fs, 4, 3, RAMP_GOLD[0])
    sheet.hline(fs, 8, RAMP_PLUM[3])
    sheet.hline(fs, 9, RAMP_PLUM[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_PLUM[3])
        sheet.hline(body_uvs[f], 9, RAMP_PLUM[4])

    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_GOLD[0] if ry == 1 else (RAMP_GOLD[3] if ry in (8, 9) else RAMP_GOLD[1])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        sheet.set_px(cn, 2, ry, RAMP_GOLD[1])
        sheet.set_px(cn, 5, ry, RAMP_GOLD[1])
    sheet.paint_beveled_trim(cn, RAMP_GOLD, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_GOLD, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_PLUM[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_GOLD[1])
        sheet.set_px(cs, 5, ry, RAMP_GOLD[1])
    sheet.paint_beveled_trim(cs, RAMP_GOLD, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_GOLD, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_GOLD, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_PLUM[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    collar_uvs = sheet.alloc_box(9, 2, 5)
    for f in ("south", "east", "west"):
        sheet.paint_beveled_trim(collar_uvs[f], RAMP_GOLD, horizontal=True, pos=0)
        sheet.hline(collar_uvs[f], 1, RAMP_PLUM[3])
    sheet.fill_face(collar_uvs["north"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_IVORY, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 7, RAMP_PLUM[3])
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=8)
        sheet.hline(r, 9, RAMP_IVORY[1])
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=10)
        sheet.hline(r, 11, RAMP_GOLD[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_GOLD, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_IVORY[1])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_GOLD, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_PLUM, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_GOLD, horizontal=False, pos=1, start=2, end=9)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_GOLD, horizontal=False, pos=2, start=2, end=9)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_PLUM[4])
    sheet.fill_face(boot_uvs["down"], RAMP_GOLD[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_IVORY)
        sheet.paint_beveled_trim(r, RAMP_GOLD, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_PLUM[3])

    conduit_uvs = sheet.alloc_box(1, 3, 2)
    sheet.paint_all_faces(conduit_uvs, RAMP_GOLD[4])
    for f in ("east", "west"):
        r = conduit_uvs[f]
        sheet.set_px(r, 0, 1, C_SUN_HI, emissive=True)
        sheet.set_px(r, 1, 1, C_SUN_CORE, emissive=True)
    sheet.set_px(conduit_uvs["north"], 0, 1, C_SUN_HI, emissive=True)
    sheet.set_px(conduit_uvs["south"], 0, 1, C_SUN_HI, emissive=True)
    sheet.fill_face(conduit_uvs["up"], RAMP_GOLD[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_GOLD, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_GOLD, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_GOLD, RAMP_PLUM[0], C_SUN_CORE, emissive=True)
    celestial_extras = build_caster_3d_extras(sheet, RAMP_GOLD, RAMP_PLUM, C_SUN_CORE, C_SUN_HI, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.64),
            make_geo_cube([-3.5, 29.2, 3.8], [7, 3, 3], tail_uvs, inflate=0.22),
            make_geo_cube([-4, 34.4, -4], [8, 1, 1], halo_uvs),
            make_geo_cube([-4, 34.4, 3], [8, 1, 1], halo_uvs),
            make_geo_cube([-4, 34.4, -3], [1, 1, 6], halo_side_uvs),
            make_geo_cube([3, 34.4, -3], [1, 1, 6], halo_side_uvs),
        ]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [
            make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
            make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.70),
            make_geo_cube([-4.5, 23, -2.5], [9, 2, 5], collar_uvs, inflate=0.25),
        ] + celestial_extras},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.38)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72), make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs)]},
    ]
    return bones, sheet


# ==============================================================================
# 3 & 4. ALCHEMIST: VENOMWEAVER (T1) & PLAGUE PARAGON (T2) (Plague Doctor Beak!)
# ==============================================================================
def build_alchemist_model(is_t2: bool):
    sheet = TextureSheet64()

    hood_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_cloth_panel(hood_uvs[f], RAMP_MOSS, folds=True, ao_top=False, ao_bottom=True)
    sheet.fill_face(hood_uvs["down"], C_TRANSPARENT)
    sheet.paint_beveled_trim(hood_uvs["up"], RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hood_uvs["south"], RAMP_BRASS, horizontal=True, pos=7)
    hn = hood_uvs["north"]
    sheet.shade_metal_plate(hn, RAMP_IRON)
    sheet.paint_beveled_trim(hn, RAMP_BRASS, horizontal=True, pos=0)
    sheet.vline(hn, 0, RAMP_MOSS[3], 1, 8)
    sheet.vline(hn, 7, RAMP_MOSS[3], 1, 8)
    em_eyes = []
    for gx in (1, 5):
        sheet.set_px(hn, gx, 2, RAMP_BRASS[2])
        sheet.set_px(hn, gx + 1, 2, RAMP_BRASS[1])
        sheet.set_px(hn, gx, 3, C_VENOM_HI, emissive=True)
        sheet.set_px(hn, gx + 1, 3, C_VENOM_CORE, emissive=True)
        sheet.set_px(hn, gx, 4, C_VENOM_MID, emissive=True)
        sheet.set_px(hn, gx + 1, 4, C_VENOM_HI, emissive=True)
        em_eyes.extend([(gx, 3), (gx + 1, 3), (gx, 4), (gx + 1, 4)])
    apply_rimlight(sheet, hn, em_eyes, C_RIM_VENOM_1, C_RIM_VENOM_2, (RAMP_BRASS[0],))

    tail_uvs = sheet.alloc_box(7, 3, 3)
    for f in tail_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_MOSS, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(tail_uvs["south"], RAMP_BRASS, horizontal=True, pos=2)

    beak_uvs = sheet.alloc_box(3, 3, 3)
    for f in beak_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IRON)
    sheet.paint_beveled_trim(beak_uvs["up"], RAMP_BRASS, horizontal=False, pos=1)
    sheet.hline(beak_uvs["east"], 1, RAMP_BRASS[2])
    sheet.hline(beak_uvs["west"], 1, RAMP_BRASS[2])
    if is_t2:
        sheet.set_px(beak_uvs["east"], 1, 2, C_VENOM_HI, emissive=True)
        sheet.set_px(beak_uvs["west"], 1, 2, C_VENOM_HI, emissive=True)

    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_DARK_PLUM, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    if is_t2:
        sheet.shade_metal_plate(fn, RAMP_IRON)
        sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
        sheet.set_px(fn, 3, 1, C_VENOM_CORE, emissive=True)
        sheet.set_px(fn, 4, 1, C_VENOM_CORE, emissive=True)
        for ry in range(2, 7):
            sheet.set_px(fn, 3, ry, RAMP_BRASS[4] if ry % 2 else RAMP_BRASS[3])
            sheet.set_px(fn, 4, ry, RAMP_BRASS[3] if ry % 2 else RAMP_BRASS[2])
        em_chest = [(3, 1), (4, 1)]
        for ry in (2, 4, 6):
            sheet.set_px(fn, 1, ry, C_VENOM_HI, emissive=True)
            sheet.set_px(fn, 2, ry, C_VENOM_CORE, emissive=True)
            sheet.set_px(fn, 5, ry, C_VENOM_CORE, emissive=True)
            sheet.set_px(fn, 6, ry, C_VENOM_HI, emissive=True)
            em_chest.extend([(1, ry), (2, ry), (5, ry), (6, ry)])
        apply_rimlight(sheet, fn, em_chest, C_RIM_VENOM_1, C_RIM_VENOM_2, (RAMP_BRASS[0],))
    else:
        sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
        sheet.vline(fn, 3, RAMP_DARK_PLUM[4], 1, 8)
        sheet.vline(fn, 4, RAMP_DARK_PLUM[3], 1, 8)
        for ry in (2, 4, 6):
            sheet.set_px(fn, 2, ry, RAMP_BRASS[1])
            sheet.set_px(fn, 5, ry, RAMP_BRASS[1])
    sheet.hline(fn, 7, RAMP_DARK_PLUM[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 1, 8, C_VIAL_GLASS)
    sheet.set_px(fn, 1, 9, C_VENOM_MID)
    sheet.set_px(fn, 6, 8, C_VIAL_GLASS)
    sheet.set_px(fn, 6, 9, C_VENOM_MID)
    sheet.set_px(fn, 3, 8, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 8, RAMP_BRASS[1])
    sheet.set_px(fn, 3, 9, RAMP_BRASS[3])
    sheet.set_px(fn, 4, 9, RAMP_BRASS[4])
    fs = body_uvs["south"]
    sheet.paint_beveled_trim(fs, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    if is_t2:
        for ry in range(1, 8):
            x_a = 1 + (ry - 1) * 5 // 6
            x_b = 6 - (ry - 1) * 5 // 6
            col = RAMP_BRASS[0] if ry in (3, 4) else RAMP_BRASS[2]
            sheet.set_px(fs, x_a, ry, col)
            sheet.set_px(fs, x_b, ry, col)
        sheet.set_px(fs, 3, 3, C_VENOM_HI, emissive=True)
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_BRASS[1] if ry == 1 else RAMP_BRASS[2]
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        sheet.set_px(cn, 2, ry, RAMP_BRASS[2])
        sheet.set_px(cn, 5, ry, RAMP_BRASS[2])
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_BRASS[2])
        sheet.set_px(cs, 5, ry, RAMP_BRASS[2])
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_BRASS, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_LEATHER[2])
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=9)
        sheet.hline(r, 10, RAMP_IRON[1])
        sheet.hline(r, 11, RAMP_IRON[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IRON, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_BRASS[3])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_DARK_PLUM, horizontal=True, pos=3)

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_MOSS, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_BRASS, horizontal=False, pos=1, start=2, end=10)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_BRASS, horizontal=False, pos=2, start=2, end=10)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_MOSS[4])
    sheet.fill_face(boot_uvs["down"], RAMP_IRON[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_IRON)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_LEATHER[3])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_DARK_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_DARK_PLUM, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_BRASS, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_BRASS, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_BRASS, RAMP_MOSS[0], C_VENOM_HI, emissive=True)
    alch_extras = build_caster_3d_extras(sheet, RAMP_BRASS, RAMP_LEATHER, C_VENOM_CORE, C_VENOM_HI, emissive=True, is_alchemist=True)

    head_cubes = [
        make_geo_cube([-4, 24, -4], [8, 8, 8], hood_uvs, inflate=0.62),
        make_geo_cube([-3.5, 29.2, 3.8], [7, 3, 3], tail_uvs, inflate=0.2),
        make_geo_cube([-1.5, 25.0, -7.2], [3, 2.5, 3.2], beak_uvs),
    ]
    body_cubes = [
        make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
        make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.68),
    ] + alch_extras
    left_boot_cubes = [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]
    right_boot_cubes = [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72)]

    if is_t2:
        conduit_uvs = sheet.alloc_box(1, 3, 2)
        sheet.paint_all_faces(conduit_uvs, RAMP_BRASS[4])
        for f in ("east", "west"):
            r = conduit_uvs[f]
            sheet.set_px(r, 0, 1, C_VENOM_HI, emissive=True)
            sheet.set_px(r, 1, 1, C_VENOM_CORE, emissive=True)
        sheet.set_px(conduit_uvs["north"], 0, 1, C_VENOM_HI, emissive=True)
        sheet.set_px(conduit_uvs["south"], 0, 1, C_VENOM_HI, emissive=True)
        sheet.fill_face(conduit_uvs["up"], RAMP_BRASS[0])
        head_cubes.append(make_geo_cube([-4.8, 24.5, -4.8], [1, 2, 2], conduit_uvs))
        head_cubes.append(make_geo_cube([3.8, 24.5, -4.8], [1, 2, 2], conduit_uvs))
        left_boot_cubes.append(make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs))
        right_boot_cubes.append(make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs))

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head_cubes},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": body_cubes},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.38)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.54)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.54)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": left_boot_cubes},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": right_boot_cubes},
    ]
    return bones, sheet


# ==============================================================================
# 5. STARTER WARRIOR: WAYFARER WARRIOR (Humble travel-worn iron & leather, NO glow)
# ==============================================================================
def build_wayfarer_warrior_model():
    sheet = TextureSheet64()

    helm_uvs = sheet.alloc_box(8, 8, 8)
    for f in ("up", "south", "east", "west"):
        sheet.shade_metal_plate(helm_uvs[f], RAMP_WORN_STEEL)
        sheet.hline(helm_uvs[f], 6, RAMP_LEATHER[2])
        sheet.hline(helm_uvs[f], 7, RAMP_LEATHER[4])
    sheet.fill_face(helm_uvs["down"], C_TRANSPARENT)
    hn = helm_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.paint_beveled_trim(hn, RAMP_WORN_STEEL, horizontal=True, pos=0)
    sheet.hline(hn, 1, RAMP_WORN_STEEL[2])
    sheet.set_px(hn, 3, 1, RAMP_WORN_STEEL[0])
    sheet.set_px(hn, 4, 1, RAMP_WORN_STEEL[0])
    sheet.vline(hn, 0, RAMP_LEATHER[2], 2, 7)
    sheet.vline(hn, 7, RAMP_LEATHER[2], 2, 7)
    sheet.set_px(hn, 0, 7, RAMP_WORN_STEEL[3])
    sheet.set_px(hn, 7, 7, RAMP_WORN_STEEL[3])

    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GAMBESON, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    for ry in range(1, 7):
        for rx in range(1, 7):
            idx = 0 if (ry == 1 and rx in (2, 3)) else (1 if ry <= 2 else (3 if ry == 6 or rx in (1, 6) else 2))
            sheet.set_px(fn, rx, ry, RAMP_WORN_STEEL[idx])
    for i in range(6):
        sheet.set_px(fn, 1 + i, 1 + i, RAMP_LEATHER[1 if i < 3 else 2])
    sheet.hline(fn, 7, RAMP_GAMBESON[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_WORN_STEEL[0])
    sheet.set_px(fn, 4, 8, RAMP_WORN_STEEL[1])
    sheet.set_px(fn, 3, 9, RAMP_WORN_STEEL[3])
    sheet.set_px(fn, 4, 9, RAMP_WORN_STEEL[4])
    fs = body_uvs["south"]
    for i in range(6):
        sheet.set_px(fs, 6 - i, 1 + i, RAMP_LEATHER[2])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GAMBESON, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_LEATHER[1])
        sheet.hline(r, 9, RAMP_LEATHER[2])
        sheet.hline(r, 10, RAMP_LEATHER[3])
        sheet.hline(r, 11, RAMP_WORN_STEEL[3])

    sh_uvs = sheet.alloc_box(4, 3, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_WORN_STEEL)
    for f in ("north", "south", "east", "west"):
        sheet.hline(sh_uvs[f], 2, RAMP_LEATHER[3])

    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GAMBESON, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        sheet.hline(leg_uvs[f], 5, RAMP_LEATHER[3])

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_GAMBESON[4])
    sheet.fill_face(boot_uvs["down"], RAMP_LEATHER[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_LEATHER)
        sheet.hline(r, 0, RAMP_LEATHER[0])
        sheet.hline(r, 3, RAMP_WORN_STEEL[2])
        sheet.hline(r, 4, RAMP_WORN_STEEL[4])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_GAMBESON, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_GAMBESON, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.hline(waist_fb, 0, RAMP_LEATHER[2])
    sheet.hline(waist_side, 0, RAMP_LEATHER[2])
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 24, -4], [8, 8, 8], helm_uvs, inflate=0.55)]},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52)]},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": [make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.38)]},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": [make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([-8.1, 21.3, -2], [4, 3, 4], sh_uvs, inflate=0.48)]},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": [make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.38), make_geo_cube([4.1, 21.3, -2], [4, 3, 4], sh_uvs, inflate=0.48)]},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": [make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70)]},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.35)]},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": [make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.70)]},
    ]
    return bones, sheet


def make_role_icons(tier_id: str, role: str, is_t2: bool):
    """Generates 4 crisp 16x16 icons for Healer, Alchemist, or Starter Warrior."""
    if role == "healer":
        cramp, inner, tramp, iramp = RAMP_IVORY, RAMP_PLUM, RAMP_GOLD, RAMP_IVORY
        em_core, em_hi, em_rim = C_SUN_CORE, C_SUN_HI, C_RIM_SUN_1
    elif role == "alchemist":
        cramp, inner, tramp, iramp = RAMP_MOSS, RAMP_DARK_PLUM, RAMP_BRASS, RAMP_IRON
        em_core, em_hi, em_rim = C_VENOM_CORE, C_VENOM_HI, C_RIM_VENOM_1
    else:
        cramp, inner, tramp, iramp = RAMP_GAMBESON, RAMP_LEATHER, RAMP_WORN_STEEL, RAMP_WORN_STEEL
        em_core, em_hi, em_rim = RAMP_WORN_STEEL[0], RAMP_WORN_STEEL[1], RAMP_WORN_STEEL[3]

    out_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    out_dir.mkdir(parents=True, exist_ok=True)
    model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    model_dir.mkdir(parents=True, exist_ok=True)

    def put_sym(img, x, y, col):
        img.putpixel((x, y), col)
        img.putpixel((15 - x, y), col)

    helm = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    if role == "healer":
        if is_t2:
            for x in range(4, 8):
                put_sym(helm, x, 2, em_core if x >= 6 else tramp[1])
        for x in range(4, 8):
            put_sym(helm, x, 4, tramp[0] if x >= 6 else tramp[2])
            put_sym(helm, x, 5, cramp[0])
        for y in range(6, 13):
            put_sym(helm, 3, y, cramp[2])
            put_sym(helm, 4, y, tramp[1] if y < 9 else cramp[1])
        helm.putpixel((7, 5), em_core)
        helm.putpixel((8, 5), em_core)
    elif role == "alchemist":
        for x in range(4, 8):
            put_sym(helm, x, 3, cramp[1])
            put_sym(helm, x, 4, tramp[2] if x == 4 else cramp[2])
        for y in range(5, 12):
            for x in range(3, 8):
                put_sym(helm, x, y, cramp[3] if x == 3 else iramp[2])
        put_sym(helm, 5, 7, em_core)
        put_sym(helm, 6, 7, em_hi)
        for y in range(9, 13):
            helm.putpixel((7, y), tramp[1] if y == 9 else iramp[1])
            helm.putpixel((8, y), tramp[2] if y == 9 else iramp[3])
    else:
        for x in range(4, 8):
            put_sym(helm, x, 4, iramp[0] if x == 6 else iramp[1])
            put_sym(helm, x, 5, iramp[1] if x >= 5 else iramp[2])
            put_sym(helm, x, 6, iramp[2])
        for y in range(7, 12):
            put_sym(helm, 3, y, RAMP_LEATHER[2])
            put_sym(helm, 4, y, RAMP_LEATHER[3] if y < 10 else iramp[3])
    helm.save(out_dir / f"{tier_id}_helmet.png")

    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(2, 6):
            col = tramp[0] if (y == 2 and x in (3, 4)) else (iramp[1 if y == 3 else 2])
            put_sym(chest, x, y, col)
    for y in range(5, 10):
        for x in range(2, 4):
            put_sym(chest, x, y, (tramp[2] if y == 9 else cramp[2]))
    for y in range(3, 14):
        for x in range(4, 8):
            col = cramp[2]
            if role == "warrior":
                if 5 <= x <= 7 and 4 <= y <= 8:
                    col = iramp[1 if y <= 5 else 2]
                elif y == 9:
                    col = RAMP_LEATHER[2]
            else:
                if x == 4 and y >= 4:
                    col = tramp[1] if y < 8 else tramp[3]
                elif is_t2 and x in (5, 6) and y in (5, 7):
                    col = em_core if x == 6 else em_hi
                elif is_t2 and x == 5 and y in (4, 6):
                    col = em_rim
                elif not is_t2 and x == 7 and 4 <= y <= 8:
                    col = inner[2]
                elif y == 9:
                    col = inner[2] if role == "healer" else RAMP_LEATHER[2]
                elif y >= 11 and x == 7:
                    col = C_TRANSPARENT
                elif y >= 11 and x == 6:
                    col = tramp[2]
            put_sym(chest, x, y, col)
    chest.putpixel((7, 9), tramp[0])
    chest.putpixel((8, 9), tramp[1])
    chest.save(out_dir / f"{tier_id}_chestplate.png")

    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    leg_base = inner if role == "healer" else cramp
    for y in range(2, 5):
        for x in range(4, 8):
            put_sym(legs, x, y, tramp[1] if y == 2 else leg_base[2])
    for y in range(5, 14):
        for x in range(4, 7):
            col = tramp[2] if (x == 4 and role != "warrior" and y < 12) else (leg_base[1] if x == 5 else leg_base[3])
            put_sym(legs, x, y, col)
    legs.save(out_dir / f"{tier_id}_leggings.png")

    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    b_ramp = RAMP_LEATHER if role == "warrior" else iramp
    for y in range(6, 13):
        for x in range(3, 6):
            if y == 6:
                col = tramp[1] if role != "warrior" else RAMP_LEATHER[0]
            elif y == 12:
                col = b_ramp[4]
            elif is_t2 and x == 3 and y in (9, 10):
                col = em_core if y == 9 else em_hi
            else:
                col = b_ramp[1 if x == 4 and y in (9, 10) else 2]
            put_sym(boots, x, y, col)
    for x in range(2, 6):
        put_sym(boots, x, 11, tramp[2] if x == 2 else b_ramp[2])
        put_sym(boots, x, 12, b_ramp[4])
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
        ("dawnweaver", build_dawnweaver_model, "healer", False, True),
        ("celestial_paragon", build_celestial_paragon_model, "healer", True, True),
        ("venomweaver", lambda: build_alchemist_model(False), "alchemist", False, True),
        ("plague_paragon", lambda: build_alchemist_model(True), "alchemist", True, True),
        ("wayfarer_warrior", build_wayfarer_warrior_model, "warrior", False, False),
    ]

    preview = Image.new("RGBA", (1320, 2315), (19, 28, 44, 255))
    draw = ImageDraw.Draw(preview)

    for row_idx, (name, builder, role, is_t2, has_emissive) in enumerate(sets):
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

        icons = make_role_icons(name, role, is_t2)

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
    preview_path = ARTIFACTS_DIR / "healer_alchemist_warrior_preview.png"
    preview.save(preview_path)
    print(f"Saved preview -> {preview_path}")


if __name__ == "__main__":
    main()
