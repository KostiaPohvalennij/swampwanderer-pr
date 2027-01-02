#!/usr/bin/env python3
"""
Native 128x128 (uniform ~2.0 px/unit, inflate=0.0) GeckoLib armor generator
for the late-game Monk light armor set: "Pilgrim's Attire" (Одяг Паломника).
Matches the approved concept: open-front sloped charcoal hood with golden-ash
front trim, layered monastic robe-cloak & mantle, dark leather + golden-ash sash
with cloth tabard strips, wrapped sleeves + opaque palms, calf cross-bindings,
and wrapped leather sandals.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import (
    C_TRANSPARENT,
    ROOT,
    TextureSheet128,
    make_geo_cube_128,
    make_standard_armor_bones,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo_and_density,
)

# 5-stop palettes (hi2 -> hi1 -> mid -> sh1 -> sh2)
RAMP_ASH = (
    (92, 88, 86, 255),
    (70, 66, 65, 255),
    (52, 49, 48, 255),
    (37, 34, 34, 255),
    (24, 22, 22, 255),
)
RAMP_CHARCOAL = (
    (68, 65, 63, 255),
    (52, 49, 48, 255),
    (38, 36, 35, 255),
    (26, 24, 24, 255),
    (16, 15, 15, 255),
)
RAMP_LINEN = (
    (194, 184, 162, 255),
    (160, 150, 130, 255),
    (124, 115, 99, 255),
    (90, 82, 70, 255),
    (60, 54, 46, 255),
)
RAMP_LEATHER = (
    (132, 94, 62, 255),
    (102, 70, 44, 255),
    (76, 51, 32, 255),
    (52, 34, 21, 255),
    (32, 20, 12, 255),
)
RAMP_GOLD_ASH = (
    (216, 192, 126, 255),
    (184, 160, 98, 255),
    (148, 126, 74, 255),
    (108, 90, 52, 255),
    (72, 58, 32, 255),
)


def _hash2(x: int, y: int, seed: int) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFFFFFFFF


def paint_cloth(sheet: TextureSheet128, rect, ramp, seed: int = 11, vertical_folds: bool = True):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            g = _hash2(rx, ry, seed) % 100
            idx = 1 if v < 0.18 else (2 if v < 0.72 else 3)
            if vertical_folds and rx % 5 == 0 and idx < 4:
                idx += 1
            if g < 12 and idx < 4:
                idx += 1
            elif g > 92 and idx > 1:
                idx -= 1
            sheet.set_px(rect, rx, ry, ramp[idx])


def mirror_face(sheet: TextureSheet128, dst, src):
    _, _, w, h = src
    for ry in range(h):
        for rx in range(w):
            sheet.set_px(dst, w - 1 - rx, ry, sheet.get_px(src, rx, ry))


def paint_wrapped_arm(sheet: TextureSheet128, faces, seed: int = 23):
    for key in ("north", "south", "east", "west"):
        r = faces[key]
        _, _, w, h = r
        paint_cloth(sheet, r, RAMP_CHARCOAL, seed=seed + hash(key) % 17, vertical_folds=False)
        for ry in range(h):
            if ry in (0, 1):
                for rx in range(w):
                    sheet.set_px(r, rx, ry, RAMP_ASH[2 if rx % 2 else 1])
            elif ry == 2:
                for rx in range(w):
                    sheet.set_px(r, rx, ry, RAMP_GOLD_ASH[2])
            elif ry in (6, 9, 12, 15, 18, 20):
                for rx in range(w):
                    sheet.set_px(r, rx, ry, RAMP_LEATHER[1 if ry % 2 == 0 else 2])
            elif ry in (7, 13, 19):
                for rx in range(w):
                    sheet.set_px(r, rx, ry, RAMP_LINEN[2 if (rx + ry) % 3 else 1])
            elif ry >= h - 3:
                # Opaque wrapped palm / knuckle guard band
                for rx in range(w):
                    sheet.set_px(r, rx, ry, RAMP_LEATHER[3 if ry == h - 1 else 2])
    sheet.fill_face(faces["up"], RAMP_ASH[1])
    sheet.fill_face(faces["down"], RAMP_CHARCOAL[4])


def paint_wrapped_leg(sheet: TextureSheet128, faces, seed: int = 41):
    for key in ("north", "south", "east", "west"):
        r = faces[key]
        _, _, w, h = r
        paint_cloth(sheet, r, RAMP_CHARCOAL, seed=seed + hash(key) % 19)
        # Diagonal cross-binding leather straps on calves
        for ry in range(2, h):
            for rx in range(w):
                if (rx + ry) % 6 == 0 or (w - 1 - rx + ry) % 6 == 0:
                    sheet.set_px(r, rx, ry, RAMP_LEATHER[2])
                elif ry in (4, 5) and key == "north":
                    sheet.set_px(r, rx, ry, RAMP_LINEN[2])
        # Subtle gold-ash hem at top
        if key == "north":
            for rx in range(w):
                sheet.set_px(r, rx, 0, RAMP_GOLD_ASH[3])
    sheet.fill_face(faces["up"], RAMP_CHARCOAL[2])
    sheet.fill_face(faces["down"], RAMP_CHARCOAL[4])


def paint_sandal_boot(sheet: TextureSheet128, faces, seed: int = 53):
    for key in ("north", "south", "east", "west"):
        r = faces[key]
        _, _, w, h = r
        paint_cloth(sheet, r, RAMP_LINEN, seed=seed, vertical_folds=False)
        for ry in range(h):
            for rx in range(w):
                if ry >= h - 2:
                    sheet.set_px(r, rx, ry, RAMP_LEATHER[3 if ry == h - 1 else 2])
                elif ry in (1, 4):
                    sheet.set_px(r, rx, ry, RAMP_LEATHER[1 if key == "north" else 2])
                elif ry == 2 and (rx + ry) % 3 == 0:
                    sheet.set_px(r, rx, ry, RAMP_GOLD_ASH[2])
    sheet.fill_face(faces["up"], RAMP_LINEN[2])
    sheet.fill_face(faces["down"], RAMP_LEATHER[4])


def build_pilgrim_attire():
    sheet = TextureSheet128(128)
    bone_map = {
        k: {"cubes": []}
        for k in (
            "armorHead", "armorBody", "armorLeggingTorsoLayer",
            "armorRightArm", "armorLeftArm", "armorRightLeg",
            "armorLeftLeg", "armorRightBoot", "armorLeftBoot",
        )
    }

    # --- 1. HEAD: Unified open-front sloped Shadowwalker hood (18x18x18) ---
    hood_faces = sheet.alloc_symmetric_box(18, 18, 18, share_caps=False, share_sides=False, share_back=False)
    hn, hs = hood_faces["north"], hood_faces["south"]
    heast, hwest = hood_faces["east"], hood_faces["west"]
    hup, hdown = hood_faces["up"], hood_faces["down"]

    for r, sd in ((hs, 31), (hwest, 37), (hup, 41)):
        paint_cloth(sheet, r, RAMP_ASH, seed=sd)
    # Soft hood folds
    for i in range(2, 16):
        sheet.set_px(hwest, i, min(16, 3 + i // 2), RAMP_ASH[1])
        sheet.set_px(hwest, i, min(17, 4 + i // 2), RAMP_ASH[4])
    for rx in (4, 13):
        for ry in range(1, 15):
            sheet.set_px(hup, rx, ry, RAMP_ASH[1])
            sheet.set_px(hup, rx + (1 if rx < 9 else -1), ry, RAMP_ASH[4])
    # Ground-truth GeckoLib front-edge trim orientation (front=-Z):
    # up: bottom (ry=16..17), west: left (rx=0..1), east: right (rx=16..17)
    for rx in range(18):
        sheet.set_px(hup, rx, 17, RAMP_GOLD_ASH[1 if rx % 2 == 0 else 2])
        sheet.set_px(hup, rx, 16, RAMP_GOLD_ASH[3])
    for ry in range(18):
        sheet.set_px(hwest, 0, ry, RAMP_GOLD_ASH[1 if ry % 2 == 0 else 2])
        sheet.set_px(hwest, 1, ry, RAMP_GOLD_ASH[3])
    mirror_face(sheet, heast, hwest)

    # Open transparent face window
    sheet.fill_face(hn, C_TRANSPARENT)
    sheet.fill_face(hdown, C_TRANSPARENT)
    for ry in range(3):
        for rx in range(18):
            if ry == 0:
                c = RAMP_GOLD_ASH[0 if 4 <= rx <= 13 else 2]
            elif ry == 1:
                c = RAMP_GOLD_ASH[2] if rx in (0, 1, 16, 17) else RAMP_ASH[1]
            else:
                c = RAMP_ASH[2] if rx in (0, 1, 16, 17) else (RAMP_GOLD_ASH[2] if rx in (2, 15) else RAMP_ASH[4])
            sheet.set_px(hn, rx, ry, c)
    for ry in range(3, 18):
        sheet.set_px(hn, 0, ry, RAMP_ASH[2])
        sheet.set_px(hn, 1, ry, RAMP_GOLD_ASH[2])
        sheet.set_px(hn, 16, ry, RAMP_GOLD_ASH[2])
        sheet.set_px(hn, 17, ry, RAMP_ASH[2])

    bone_map["armorHead"]["cubes"].append(
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], hood_faces, inflate=0.0)
    )

    # Sloped back hood tail (embedded cleanly into back wall, zero gap)
    tail_faces = sheet.alloc_symmetric_box(16, 8, 9, share_caps=True, share_sides=True, share_back=False)
    for key in ("north", "south", "east", "west", "up", "down"):
        paint_cloth(sheet, tail_faces[key], RAMP_ASH, seed=71)
    bone_map["armorHead"]["cubes"].append(
        make_geo_cube_128(
            [-4.0, 28.5, 2.35],
            [8.0, 4.0, 4.5],
            tail_faces,
            inflate=0.0,
            pivot=[0.0, 32.5, 4.5],
            rotation=[-22.0, 0.0, 0.0],
        )
    )

    # --- 2. BODY: Monastic robe-cloak tunic + shoulder mantle + sash ---
    torso_faces = sheet.alloc_symmetric_box(18, 25, 10, share_caps=False, share_sides=True, share_back=False)
    for key in ("north", "south", "east", "west"):
        paint_cloth(sheet, torso_faces[key], RAMP_CHARCOAL, seed=101 + len(key))
    # Front linen vest & golden-ash center trim + leather/gold sash
    tn = torso_faces["north"]
    for ry in range(2, 16):
        for rx in range(6, 12):
            sheet.set_px(tn, rx, ry, RAMP_LINEN[2 if (rx + ry) % 3 else 3])
        sheet.set_px(tn, 5, ry, RAMP_GOLD_ASH[2])
        sheet.set_px(tn, 12, ry, RAMP_GOLD_ASH[2])
    # Diagonal robe lapel
    for ry in range(1, 14):
        cx = 5 + ry // 2
        if 0 <= cx < 18:
            sheet.set_px(tn, cx, ry, RAMP_ASH[1])
            if cx + 1 < 18:
                sheet.set_px(tn, cx + 1, ry, RAMP_GOLD_ASH[2])
    # Sash belt (both front & back)
    for r in (tn, torso_faces["south"], torso_faces["east"]):
        _, _, rw, _ = r
        for ry in range(16, 20):
            for rx in range(rw):
                sheet.set_px(r, rx, ry, RAMP_GOLD_ASH[2] if ry == 16 else RAMP_LEATHER[2 if ry == 18 else 1])
    # Hanging front sash knot
    for ry in range(18, 25):
        sheet.set_px(tn, 10, ry, RAMP_GOLD_ASH[2])
        sheet.set_px(tn, 11, ry, RAMP_GOLD_ASH[1])
    # Back gold-ash vertical stripe
    for ry in range(2, 24):
        sheet.set_px(torso_faces["south"], 8, ry, RAMP_GOLD_ASH[3])
        sheet.set_px(torso_faces["south"], 9, ry, RAMP_GOLD_ASH[2])
    sheet.fill_face(torso_faces["up"], RAMP_ASH[2])
    sheet.fill_face(torso_faces["down"], RAMP_CHARCOAL[4])
    bone_map["armorBody"]["cubes"].append(
        make_geo_cube_128([-4.5, 11.75, -2.5], [9.0, 12.5, 5.0], torso_faces, inflate=0.0)
    )

    # Layered shoulder mantle (light cowl over chest/back, no bulky pauldrons)
    mantle_faces = sheet.alloc_symmetric_box(19, 7, 12, share_caps=False, share_sides=True, share_back=False)
    for key in ("north", "south", "east", "west", "up", "down"):
        paint_cloth(sheet, mantle_faces[key], RAMP_ASH, seed=131)
    for key in ("north", "south", "east"):
        r = mantle_faces[key]
        _, _, rw, rh = r
        for rx in range(rw):
            sheet.set_px(r, rx, rh - 1, RAMP_GOLD_ASH[2])
    bone_map["armorBody"]["cubes"].append(
        make_geo_cube_128([-4.75, 21.0, -3.0], [9.5, 3.5, 6.0], mantle_faces, inflate=0.0)
    )

    # Front & back lower robe tabard/waist skirt (kept >= 11.0 to avoid leg clipping)
    tabard_faces = sheet.alloc_symmetric_box(16, 6, 10, share_caps=True, share_sides=True, share_back=False)
    for key in ("north", "south"):
        r = tabard_faces[key]
        paint_cloth(sheet, r, RAMP_ASH, seed=149)
        for ry in range(6):
            sheet.set_px(r, 0, ry, RAMP_GOLD_ASH[2])
            sheet.set_px(r, 15, ry, RAMP_GOLD_ASH[2])
        for rx in range(16):
            sheet.set_px(r, rx, 5, RAMP_GOLD_ASH[2])
    paint_cloth(sheet, tabard_faces["east"], RAMP_CHARCOAL, seed=151)
    sheet.fill_face(tabard_faces["up"], RAMP_CHARCOAL[3])
    bone_map["armorLeggingTorsoLayer"]["cubes"].append(
        make_geo_cube_128([-4.0, 11.0, -2.55], [8.0, 3.0, 5.1], tabard_faces, inflate=0.0)
    )

    # --- 3. ARMS (slim wrapped sleeves + opaque palms) ---
    r_arm_faces = sheet.alloc_symmetric_box(9, 22, 9, share_caps=False, share_sides=False, share_back=False)
    paint_wrapped_arm(sheet, r_arm_faces, seed=201)
    bone_map["armorRightArm"]["cubes"].append(
        make_geo_cube_128([-8.25, 12.6, -2.25], [4.5, 11.0, 4.5], r_arm_faces, inflate=0.0)
    )
    bone_map["armorLeftArm"]["cubes"].append(
        make_geo_cube_128([3.75, 12.6, -2.25], [4.5, 11.0, 4.5], r_arm_faces, inflate=0.0)
    )

    # --- 4. LEGS (wrapped trousers with calf cross-bindings) ---
    leg_faces = sheet.alloc_symmetric_box(9, 20, 9, share_caps=False, share_sides=True, share_back=False)
    paint_wrapped_leg(sheet, leg_faces, seed=301)
    bone_map["armorRightLeg"]["cubes"].append(
        make_geo_cube_128([-4.25, 2.5, -2.25], [4.5, 10.0, 4.5], leg_faces, inflate=0.0)
    )
    bone_map["armorLeftLeg"]["cubes"].append(
        make_geo_cube_128([-0.25, 2.5, -2.25], [4.5, 10.0, 4.5], leg_faces, inflate=0.0)
    )

    # --- 5. BOOTS (wrapped linen foot bindings + leather sandals) ---
    boot_faces = sheet.alloc_symmetric_box(9, 8, 10, share_caps=False, share_sides=True, share_back=False)
    paint_sandal_boot(sheet, boot_faces, seed=401)
    bone_map["armorRightBoot"]["cubes"].append(
        make_geo_cube_128([-4.25, -0.1, -2.5], [4.5, 4.0, 5.0], boot_faces, inflate=0.0)
    )
    bone_map["armorLeftBoot"]["cubes"].append(
        make_geo_cube_128([-0.25, -0.1, -2.5], [4.5, 4.0, 5.0], boot_faces, inflate=0.0)
    )

    bones = make_standard_armor_bones(
        bone_map["armorHead"]["cubes"],
        bone_map["armorBody"]["cubes"],
        bone_map["armorLeggingTorsoLayer"]["cubes"],
        bone_map["armorRightArm"]["cubes"],
        bone_map["armorLeftArm"]["cubes"],
        bone_map["armorRightLeg"]["cubes"],
        bone_map["armorLeftLeg"]["cubes"],
        bone_map["armorRightBoot"]["cubes"],
        bone_map["armorLeftBoot"]["cubes"],
    )
    geo = to_geckolib_json(bones)
    validate_geo_and_density(geo, "pilgrim_attire")

    geo_path = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "geo" / "armor" / "pilgrim_attire.geo.json"
    tex_path = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "models" / "armor" / "pilgrim_attire.png"
    bb_path = ROOT / "blockbench" / "pilgrim_attire.bbmodel"
    geo_path.parent.mkdir(parents=True, exist_ok=True)
    tex_path.parent.mkdir(parents=True, exist_ok=True)
    bb_path.parent.mkdir(parents=True, exist_ok=True)

    geo_path.write_text(json.dumps(geo, indent=2), encoding="utf-8")
    sheet.base.save(tex_path)
    bb = to_bbmodel_json("pilgrim_attire", bones, sheet.base)
    bb_path.write_text(json.dumps(bb, indent=2), encoding="utf-8")
    print(f"wrote {geo_path}, {tex_path} (atlas usage {sheet.usage_pct():.1f}%), {bb_path}")


def _outline(img: Image.Image) -> Image.Image:
    px = img.load()
    out = img.copy()
    opx = out.load()
    for y in range(16):
        for x in range(16):
            if px[x, y][3] == 0:
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and px[nx, ny][3] > 0:
                        opx[x, y] = (20, 18, 22, 255)
                        break
    return out


def build_icons():
    out_dir = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "item"
    out_dir.mkdir(parents=True, exist_ok=True)

    # Helmet (open hood)
    h = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    p = h.load()
    for y in range(3, 13):
        x0 = 4 if y < 5 else 3
        x1 = 11 if y < 5 else 12
        for x in range(x0, x1 + 1):
            if 5 <= y <= 11 and 5 <= x <= 10:
                p[x, y] = (14, 12, 16, 255)
            elif (y == 4 and 5 <= x <= 10) or (5 <= y <= 11 and x in (4, 11)):
                p[x, y] = RAMP_GOLD_ASH[1 if y < 8 else 2]
            else:
                p[x, y] = RAMP_ASH[1 if y < 6 else 2]
    _outline(h).save(out_dir / "pilgrim_attire_helmet.png")

    # Chestplate (robe-cloak + sash)
    c = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    p = c.load()
    for y in range(3, 14):
        for x in range(4, 12):
            if y == 3 and x in (6, 7, 8, 9):
                continue
            if y in (9, 10):
                p[x, y] = RAMP_GOLD_ASH[2] if y == 9 else RAMP_LEATHER[1]
            elif y in (4, 5):
                p[x, y] = RAMP_ASH[1] if x in (5, 10) else RAMP_GOLD_ASH[2]
            elif 6 <= x <= 9 and 4 <= y <= 8:
                p[x, y] = RAMP_LINEN[2]
            else:
                p[x, y] = RAMP_CHARCOAL[1 if x < 8 else 2]
    for y in range(4, 10):
        p[2, y] = p[3, y] = RAMP_CHARCOAL[2]
        p[12, y] = p[13, y] = RAMP_CHARCOAL[2]
        if y in (6, 8):
            p[2, y] = p[3, y] = p[12, y] = p[13, y] = RAMP_LEATHER[2]
    _outline(c).save(out_dir / "pilgrim_attire_chestplate.png")

    # Leggings (wrapped trousers)
    l = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    p = l.load()
    for x in range(4, 12):
        p[x, 3] = RAMP_GOLD_ASH[2]
        p[x, 4] = RAMP_CHARCOAL[1]
    for y in range(5, 13):
        for x in (4, 5, 6, 9, 10, 11):
            if (x + y) % 4 == 0:
                p[x, y] = RAMP_LEATHER[2]
            elif y == 7:
                p[x, y] = RAMP_LINEN[2]
            else:
                p[x, y] = RAMP_CHARCOAL[1 if x in (4, 9) else 2]
    _outline(l).save(out_dir / "pilgrim_attire_leggings.png")

    # Boots (wrapped sandals)
    b = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    p = b.load()
    for x0 in (3, 9):
        for y in range(6, 13):
            for x in range(x0, x0 + 4):
                if y >= 11:
                    p[x, y] = RAMP_LEATHER[3]
                elif y in (7, 9):
                    p[x, y] = RAMP_LEATHER[1]
                else:
                    p[x, y] = RAMP_LINEN[1 if x == x0 else 2]
    _outline(b).save(out_dir / "pilgrim_attire_boots.png")
    print(f"wrote 4 pilgrim_attire 16x16 icons in {out_dir}")


if __name__ == "__main__":
    build_pilgrim_attire()
    build_icons()
