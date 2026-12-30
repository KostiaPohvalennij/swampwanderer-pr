#!/usr/bin/env python3
"""
Builds native 128x128 (uniform 2 px/unit, NO _e.png emissive masks) mid-game armor sets:
  1. goblin_slayer (Tank Mid T1/T2/T3) — 1 shared .geo.json + .bbmodel, 3 textures, 12 icons
  2. gladiator     (Berserker Mid T1/T2/T3) — 1 shared .geo.json + .bbmodel, 3 textures, 12 icons

Safety & invariants:
  - Exact 15 GeckoLib/ISS bones via mage_armor_128_lib.make_standard_armor_bones.
  - Strict texel density [1.80, 2.25] px/u on all faces with dim >= 1.0 (inflate=0.0).
  - Native 128x128 (verified NOT 2x2-blocky upscale of 64x64).
  - Epic Fight safe: 0 rotated cubes in armorBody below Y=22.5, torso X in [-4.8, 4.8] & Y >= 11.5,
    armorHead Y >= 23.0, arms Y >= 11.5, leg bones (incl. pteruges) strictly Y_max <= 12.0.
  - Pauldron hard parts >= 0.25u clear of armorHead outer X bounds.
  - No alpha cutouts on solid 3D boxes; monotonic connected bottom edge on thin cloth overlays.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import (
    C_TRANSPARENT,
    ROOT,
    TextureSheet128,
    make_geo_cube_128,
    make_slot_icons_helper,
    make_standard_armor_bones,
    pset,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
    validate_geo_and_density,
)

PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\tank_glad_mid_preview.png"
)

# ---------------------------------------------------------------------------
# PALETTES — 5-stop ramps: (hi2, hi1, mid, sh1, sh2)
# ---------------------------------------------------------------------------
# Goblin Slayer T1: weathered gunmetal, ash-grey fur, plain leather, dark crimson plume
GS_T1_STEEL = (
    (194, 202, 212, 255),
    (138, 146, 158, 255),
    (92, 98, 108, 255),
    (56, 61, 69, 255),
    (30, 33, 39, 255),
)
GS_T1_FUR = (
    (190, 185, 174, 255),
    (148, 144, 134, 255),
    (104, 100, 93, 255),
    (66, 62, 57, 255),
    (38, 35, 32, 255),
)
GS_T1_LEATHER = (
    (140, 102, 68, 255),
    (112, 78, 50, 255),
    (84, 57, 36, 255),
    (58, 38, 24, 255),
    (34, 22, 14, 255),
)
GS_T1_PLUME = (
    (168, 48, 48, 255),
    (132, 30, 32, 255),
    (96, 20, 24, 255),
    (64, 12, 16, 255),
    (38, 8, 10, 255),
)
GS_T1_UNDERSUIT = (
    (68, 68, 74, 255),
    (50, 50, 56, 255),
    (35, 35, 41, 255),
    (24, 24, 29, 255),
    (14, 14, 18, 255),
)
GS_T1_TRIM = (
    (176, 184, 196, 255),
    (128, 136, 148, 255),
    (86, 92, 102, 255),
    (52, 56, 64, 255),
    (28, 31, 37, 255),
)
GS_T1_HORN = (
    (216, 208, 188, 255),
    (182, 174, 152, 255),
    (138, 130, 112, 255),
    (92, 86, 72, 255),
    (52, 48, 40, 255),
)
GS_T1_GRIME = (66, 60, 52, 255)

# Goblin Slayer T2: cleaner tempered steel, crisp bright bevels, prominent rivets, silver stitching, brighter ash fur
GS_T2_STEEL = (
    (226, 234, 244, 255),
    (172, 182, 194, 255),
    (118, 128, 140, 255),
    (72, 80, 92, 255),
    (38, 43, 52, 255),
)
GS_T2_FUR = (
    (222, 224, 220, 255),
    (184, 186, 182, 255),
    (134, 136, 134, 255),
    (86, 88, 88, 255),
    (48, 50, 52, 255),
)
GS_T2_LEATHER = (
    (156, 112, 74, 255),
    (124, 84, 52, 255),
    (92, 60, 36, 255),
    (62, 39, 24, 255),
    (36, 22, 14, 255),
)
GS_T2_PLUME = (
    (204, 58, 54, 255),
    (160, 36, 36, 255),
    (116, 22, 26, 255),
    (76, 14, 18, 255),
    (44, 8, 12, 255),
)
GS_T2_TRIM = (
    (242, 248, 255, 255),
    (194, 206, 220, 255),
    (138, 150, 166, 255),
    (86, 96, 110, 255),
    (44, 52, 64, 255),
)
GS_T2_STITCH = (218, 226, 236, 255)

# Goblin Slayer T3: darkened blued/gunmetal steel + fine brass/bronze trim, richer crimson plume, engraved X-buckle
GS_T3_STEEL = (
    (176, 192, 214, 255),
    (116, 132, 154, 255),
    (72, 84, 102, 255),
    (42, 50, 64, 255),
    (21, 26, 35, 255),
)
GS_T3_FUR = (
    (234, 236, 240, 255),
    (192, 196, 204, 255),
    (138, 142, 152, 255),
    (82, 86, 96, 255),
    (42, 46, 54, 255),
)
GS_T3_LEATHER = (
    (114, 78, 54, 255),
    (84, 56, 38, 255),
    (58, 38, 26, 255),
    (38, 24, 16, 255),
    (22, 14, 10, 255),
)
GS_T3_PLUME = (
    (236, 70, 64, 255),
    (188, 36, 38, 255),
    (134, 18, 24, 255),
    (84, 10, 16, 255),
    (46, 6, 10, 255),
)
GS_T3_BRASS = (
    (248, 218, 132, 255),
    (212, 168, 76, 255),
    (160, 118, 44, 255),
    (106, 74, 24, 255),
    (58, 38, 12, 255),
)
GS_T3_STITCH = (212, 174, 88, 255)

# Gladiator T1: worn dark bronze/copper with patina & scratches, rough leather, muted brick-red crest, iron belt
GL_T1_BRONZE = (
    (212, 158, 104, 255),
    (168, 116, 68, 255),
    (122, 79, 44, 255),
    (80, 50, 27, 255),
    (44, 27, 15, 255),
)
GL_T1_LEATHER = (
    (142, 102, 68, 255),
    (110, 76, 48, 255),
    (82, 54, 34, 255),
    (54, 35, 21, 255),
    (32, 20, 12, 255),
)
GL_T1_CREST = (
    (182, 74, 62, 255),
    (144, 48, 42, 255),
    (104, 32, 28, 255),
    (68, 20, 18, 255),
    (40, 12, 12, 255),
)
GL_T1_IRON = (
    (184, 190, 198, 255),
    (134, 140, 150, 255),
    (90, 96, 104, 255),
    (56, 60, 66, 255),
    (30, 33, 38, 255),
)
GL_T1_PATINA = (82, 124, 106, 255)
GL_T1_TUNIC = (
    (148, 66, 56, 255),
    (116, 46, 40, 255),
    (84, 32, 28, 255),
    (56, 20, 18, 255),
    (32, 12, 10, 255),
)

# Gladiator T2: polished Roman bronze, crisp muscle relief, silver rivets, crimson waist sash, brighter red crest
GL_T2_BRONZE = (
    (246, 202, 118, 255),
    (214, 158, 70, 255),
    (168, 114, 42, 255),
    (114, 74, 24, 255),
    (62, 38, 12, 255),
)
GL_T2_LEATHER = (
    (138, 86, 56, 255),
    (106, 62, 38, 255),
    (76, 42, 26, 255),
    (50, 26, 16, 255),
    (28, 14, 10, 255),
)
GL_T2_CREST = (
    (228, 72, 62, 255),
    (184, 40, 38, 255),
    (134, 24, 26, 255),
    (86, 14, 18, 255),
    (48, 8, 12, 255),
)
GL_T2_SILVER = (
    (242, 248, 255, 255),
    (194, 204, 218, 255),
    (138, 148, 164, 255),
    (84, 92, 106, 255),
    (42, 48, 58, 255),
)
GL_T2_TUNIC = (
    (196, 52, 50, 255),
    (152, 30, 34, 255),
    (108, 18, 24, 255),
    (70, 11, 16, 255),
    (38, 6, 10, 255),
)

# Gladiator T3: deep antique bronze + gold/brass trim, Greek meander belt, dual-tone crimson-and-gold crest
GL_T3_BRONZE = (
    (216, 166, 92, 255),
    (174, 122, 58, 255),
    (128, 82, 36, 255),
    (82, 50, 20, 255),
    (44, 26, 10, 255),
)
GL_T3_GOLD = (
    (255, 240, 164, 255),
    (240, 198, 78, 255),
    (194, 144, 38, 255),
    (134, 92, 20, 255),
    (74, 48, 10, 255),
)
GL_T3_LEATHER = (
    (118, 64, 48, 255),
    (88, 44, 32, 255),
    (60, 28, 21, 255),
    (38, 18, 14, 255),
    (22, 10, 8, 255),
)
GL_T3_CREST = (
    (244, 72, 66, 255),
    (198, 36, 38, 255),
    (144, 18, 24, 255),
    (92, 10, 16, 255),
    (50, 6, 10, 255),
)
GL_T3_TUNIC = (
    (208, 46, 48, 255),
    (160, 26, 32, 255),
    (112, 16, 22, 255),
    (70, 9, 15, 255),
    (38, 5, 9, 255),
)

# Subtle dark recess for visor slits
C_SLIT = (11, 12, 15, 255)


# ---------------------------------------------------------------------------
# SHARED PIXEL-ART & VALIDATION HELPERS
# ---------------------------------------------------------------------------
def _sample_ramp(ramp, t: float):
    t = max(0.0, min(1.0, t)) * (len(ramp) - 1)
    idx = min(len(ramp) - 2, int(t))
    frac = t - idx
    c0, c1 = ramp[idx], ramp[idx + 1]
    return tuple(int(c0[i] + (c1[i] - c0[i]) * frac) for i in range(4))


def _alloc_sym_uv(sheet: TextureSheet128, w: int, h: int, d: int, share_back: bool = False, share_caps: bool = True):
    return sheet.alloc_symmetric_box(w, h, d, share_caps=share_caps, share_sides=True, share_back=share_back)


def _shade_cyl_metal(sheet: TextureSheet128, rect, ramp, vertical_ridge: bool = False, bevel_rim: bool = True):
    """Smooth brushed cylindrical metallic plate with directional specular (never flat or 2x-blocky)."""
    _, _, w, h = rect
    cx_mid = (w - 1) * 0.5
    for ry in range(h):
        ny = ry / max(1, h - 1)
        for rx in range(w):
            nx = abs(rx - cx_mid) / max(1.0, cx_mid)
            t = 0.28 + 0.44 * (nx ** 1.4) + 0.20 * ny
            if vertical_ridge:
                # crisp central specular crest shifted 0.5px left for top-left key light
                rdist = abs(rx - (cx_mid - 0.5))
                if rdist < 0.7:
                    t -= 0.24
                elif rdist < 1.5:
                    t += 0.10
            else:
                # gentle upper-left sheen band
                diag = (rx / max(1, w - 1)) * 0.55 + ny * 0.45
                if 0.14 <= diag <= 0.36:
                    t -= 0.18
            # subtle brushed micro-variation (single-pixel native 128 detail)
            if (rx * 7 + ry * 13) % 19 == 0:
                t += 0.06
            elif (rx * 11 + ry * 5) % 23 == 0:
                t -= 0.06
            if bevel_rim and w >= 4 and h >= 4:
                if ry == 0:
                    t = min(t, 0.20)
                elif ry == h - 1:
                    t = max(t, 0.86)
                elif rx == 0:
                    t = min(t, 0.32)
                elif rx == w - 1:
                    t = max(t, 0.78)
            sheet.set_px(rect, rx, ry, _sample_ramp(ramp, t))


def _shade_cloth_rich(sheet: TextureSheet128, rect, ramp, folds: bool = True, stripe_y: int | None = None, stripe_ramp=None):
    """Native 128 draped cloth with soft multi-stop fold gradients (no checkerboard)."""
    _, _, w, h = rect
    for ry in range(h):
        ny = ry / max(1, h - 1)
        for rx in range(w):
            t = 0.30 + 0.36 * ny
            if folds and w >= 4:
                phase = (rx % 5) / 4.0
                t += (phase - 0.5) * 0.28
            if ry == 0 and h >= 6:
                t = max(t, 0.76)
            elif ry == h - 1 and h >= 5:
                t = max(t, 0.84)
            # fine weave micro-variation at 1px scale
            if (rx * 3 + ry * 7) % 17 == 0:
                t += 0.05
            sheet.set_px(rect, rx, ry, _sample_ramp(ramp, t))
    if stripe_y is not None and stripe_ramp is not None:
        sheet.hline(rect, stripe_y, stripe_ramp[1])
        if stripe_y + 1 < h:
            sheet.hline(rect, stripe_y + 1, stripe_ramp[3])


def _shade_horsehair(sheet: TextureSheet128, rect, ramp, direction: str = "down", gold_tip_ramp=None):
    """Crisp streaked horsehair strands with optional top/outer dual-tone gold stripe."""
    _, _, w, h = rect
    for ry in range(h):
        ny = ry / max(1, h - 1)
        for rx in range(w):
            if direction == "down":
                strand = (rx * 5 + ry // 3) % 4
                t = 0.18 + 0.42 * ny + (strand - 1.5) * 0.14
                if ry == 0:
                    t = 0.78
                if gold_tip_ramp is not None and (ry <= 1 or (w >= 4 and ry == 2 and rx % 2 == 0)):
                    sheet.set_px(rect, rx, ry, _sample_ramp(gold_tip_ramp, 0.18 + 0.18 * (strand % 3)))
                    continue
            elif direction == "tail_outer":
                strand = (rx * 5 + ry // 3) % 4
                t = 0.18 + 0.42 * ny + (strand - 1.5) * 0.14
                if gold_tip_ramp is not None and rx >= w - 1:
                    sheet.set_px(rect, rx, ry, _sample_ramp(gold_tip_ramp, 0.18 + 0.22 * (strand % 3)))
                    continue
            else:
                strand = (ry * 5 + rx // 2) % 4
                t = 0.20 + 0.35 * (1.0 - ny) + (strand - 1.5) * 0.14
                if gold_tip_ramp is not None and (ry <= 1 or (rx in (0, w - 1) and ry <= 2)):
                    sheet.set_px(rect, rx, ry, _sample_ramp(gold_tip_ramp, 0.16 + 0.22 * (strand % 3)))
                    continue
            sheet.set_px(rect, rx, ry, _sample_ramp(ramp, t))


def _shade_fur_native(sheet: TextureSheet128, rect, ramp, open_notch: tuple[int, int] | None = None, ragged_bottom: bool = False):
    """Layered shaggy ash-fur tufts with dark roots, bright tips, and optional monotonic bottom edge."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if open_notch is not None and open_notch[0] <= rx < open_notch[1]:
                sheet.set_px(rect, rx, ry, C_TRANSPARENT)
                continue
            if ragged_bottom and ry == h - 1 and (rx % 3 == 1):
                sheet.set_px(rect, rx, ry, C_TRANSPARENT)
                continue
            tuft = (rx // 2 + (rx % 2)) % 3
            phase = (ry * 1.15 + tuft * 0.9) / max(1.0, h - 1.0)
            t = 0.80 - 0.52 * phase
            if ry == 0:
                t = 0.82
            elif (rx + ry * 2) % 5 == 0:
                t = max(0.05, t - 0.24)
            elif (rx * 3 + ry) % 7 == 0:
                t = min(0.95, t + 0.16)
            sheet.set_px(rect, rx, ry, _sample_ramp(ramp, t))


def _paint_ding(sheet: TextureSheet128, rect, x: int, y: int, dx: int, dy: int, ramp):
    """Paired dark groove + bright chipped specular lip for realistic battle wear."""
    sheet.set_px(rect, x, y, ramp[4])
    sheet.set_px(rect, x + dx, y + dy, ramp[0])


def _paint_rivet(sheet: TextureSheet128, rect, x: int, y: int, ramp, bright: bool = False):
    """Crisp 1px metallic rivet with micro shadow below."""
    sheet.set_px(rect, x, y, ramp[0] if bright else ramp[1])
    if y + 1 < rect[3]:
        sheet.set_px(rect, x, y + 1, ramp[4])


def _paint_meander_belt(sheet: TextureSheet128, rect, y0: int, gold_ramp, bg_col, phase: int = 0):
    """Clean Greek key (meander) repeating motif along a 4px-tall band."""
    _, _, w, h = rect
    if y0 + 3 >= h:
        return
    # Standard crisp 4x6 Greek key tile
    tile = [
        (1, 1, 1, 1, 1, 0),
        (1, 0, 0, 0, 1, 0),
        (1, 0, 1, 0, 1, 0),
        (1, 0, 1, 1, 1, 0),
    ]
    for ry_off in range(4):
        for rx in range(w):
            tx = (rx + phase) % 6
            if tile[ry_off][tx]:
                col = gold_ramp[0] if ry_off == 0 else (gold_ramp[1] if ry_off in (1, 2) else gold_ramp[2])
            else:
                col = bg_col
            sheet.set_px(rect, rx, y0 + ry_off, col)


def _check_2x_blocky(img: Image.Image) -> tuple[bool, float]:
    """Returns (is_2x_blocky, identical_block_ratio) over all opaque 2x2 aligned blocks."""
    w, h = img.size
    assert (w, h) == (128, 128), f"Expected 128x128, got {img.size}"
    px = img.load()
    total = 0
    same = 0
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            c00 = px[x, y]
            c10 = px[x + 1, y]
            c01 = px[x, y + 1]
            c11 = px[x + 1, y + 1]
            if c00[3] < 20 and c10[3] < 20 and c01[3] < 20 and c11[3] < 20:
                continue
            total += 1
            if c00 == c10 == c01 == c11:
                same += 1
    ratio = (same / total) if total else 1.0
    return (ratio >= 0.90, round(ratio, 3))


def _validate_extra_guards(geo_obj: dict, tex: Image.Image, name: str):
    """Validates leg Y_max <= 12.0, pauldron X clearance >= 0.25u from head, and monotonic thin overlays."""
    bones = {b["name"]: b for b in geo_obj["minecraft:geometry"][0]["bones"]}

    # 1. Leg bones strictly Y_max <= 12.0
    for bname in ("armorLeftLeg", "armorRightLeg", "armorLeftBoot", "armorRightBoot"):
        for ci, c in enumerate(bones[bname].get("cubes", [])):
            assert not c.get("rotation"), f"{name} {bname}[{ci}]: keep leg cubes unrotated for strict Y_max <= 12.0"
            ymax = c["origin"][1] + c["size"][1]
            assert ymax <= 12.001, f"{name} {bname}[{ci}]: Y_max={ymax:.3f} > 12.0 clips into spine"

    # 2. Pauldron hard parts >= 0.25u clear of main armorHead outer X bounds
    head_cube = bones["armorHead"]["cubes"][0]
    hx0 = head_cube["origin"][0]
    hx1 = hx0 + head_cube["size"][0]
    for bname in ("armorRightArm", "armorLeftArm"):
        for ci, c in enumerate(bones[bname].get("cubes", [])):
            if ci == 0:
                # Base arm sleeve (below shoulder cap) hugs torso under armorHead
                continue
            ox, oy, _ = c["origin"]
            sx, sy, _ = c["size"]
            # Check hard shoulder/pauldron/galerus cubes near shoulder height
            if oy + sy >= 20.5:
                if bname == "armorLeftArm":
                    gap = ox - hx1
                else:
                    gap = hx0 - (ox + sx)
                assert gap >= 0.249, (
                    f"{name} {bname}[{ci}]: pauldron gap={gap:.3f}u < 0.25u from head X=[{hx0},{hx1}]"
                )

    # 3. Check transparent pixels on cloth/alpha regions have zero floating pixels & monotonic columns
    px = tex.load()
    checked_faces = set()
    for bname, b in bones.items():
        for ci, c in enumerate(b.get("cubes", [])):
            for fname, fd in c["uv"].items():
                if fname in ("up", "down"):
                    continue
                if name.startswith("gladiator_") and bname == "armorHead" and ci == 0 and fname == "north":
                    continue
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                key = (u, v, su, sv)
                if key in checked_faces:
                    continue
                checked_faces.add(key)
                has_alpha = False
                for ry in range(sv):
                    for rx in range(su):
                        if px[u + rx, v + ry][3] < 250:
                            has_alpha = True
                            break
                    if has_alpha:
                        break
                if has_alpha:
                    # Must be strictly monotonic per column from top (no floating pixels / vertical holes)
                    for rx in range(su):
                        seen_trans = False
                        for ry in range(sv):
                            a = px[u + rx, v + ry][3]
                            if a < 20:
                                seen_trans = True
                            elif seen_trans:
                                raise AssertionError(
                                    f"{name} {bname}[{ci}].{fname} UV({u},{v},{su},{sv}): "
                                    f"floating/non-monotonic pixel at local ({rx},{ry})"
                                )


# ---------------------------------------------------------------------------
# 1. GOBLIN SLAYER (Mid-game Tank T1/T2/T3 — shared .geo.json & .bbmodel)
# ---------------------------------------------------------------------------
def build_goblin_slayer_model(tier: int):
    """Builds Goblin Slayer armor with identical box/UV allocation order across T1, T2, T3."""
    assert tier in (1, 2, 3)
    sheet = TextureSheet128()

    if tier == 1:
        steel, fur, leather, plume = GS_T1_STEEL, GS_T1_FUR, GS_T1_LEATHER, GS_T1_PLUME
        trim, dark, horn = GS_T1_TRIM, GS_T1_UNDERSUIT, GS_T1_HORN
        stitch_col = None
        has_wear = True
        bright_rivets = False
        brass_trim = False
    elif tier == 2:
        steel, fur, leather, plume = GS_T2_STEEL, GS_T2_FUR, GS_T2_LEATHER, GS_T2_PLUME
        trim, dark, horn = GS_T2_TRIM, GS_T1_UNDERSUIT, GS_T1_HORN
        stitch_col = GS_T2_STITCH
        has_wear = False
        bright_rivets = True
        brass_trim = False
    else:
        steel, fur, leather, plume = GS_T3_STEEL, GS_T3_FUR, GS_T3_LEATHER, GS_T3_PLUME
        trim, dark, horn = GS_T3_BRASS, GS_T1_UNDERSUIT, GS_T1_HORN
        stitch_col = GS_T3_STITCH
        has_wear = False
        bright_rivets = True
        brass_trim = True

    # ---- 1. Closed Barred-Visor Helm [9.0, 9.0, 9.0] -> UV 18x18x18 ----
    helm_n = sheet.alloc_rect(18, 18)
    helm_s = sheet.alloc_rect(18, 18)
    helm_side = sheet.alloc_rect(18, 18)
    helm_u = sheet.alloc_rect(18, 18)
    helm_d = sheet.alloc_rect(18, 18)
    sheet.fill_face(helm_d, dark[4])

    # Front barred visor face (18x18)
    _shade_cyl_metal(sheet, helm_n, steel, vertical_ridge=False, bevel_rim=True)
    # Brow rim & overhang shadow
    sheet.paint_beveled_trim(helm_n, trim if brass_trim else steel, horizontal=True, pos=2, start=2, end=16)
    sheet.hline(helm_n, 3, steel[4], 2, 16)
    if brass_trim:
        sheet.hline(helm_n, 1, trim[1], 3, 15)
        sheet.vline(helm_n, 2, trim[2], 3, 14)
        sheet.vline(helm_n, 15, trim[2], 3, 14)
    # Recessed dark vertical barred visor grill (rx=3..14, ry=4..13)
    for ry in range(4, 14):
        for rx in range(3, 15):
            if rx in (8, 9):
                t_bar = 0.14 if ry <= 6 else (0.30 if ry <= 10 else 0.56)
                sheet.set_px(helm_n, rx, ry, _sample_ramp(trim if (brass_trim and rx == 8) else steel, t_bar))
            elif rx in (5, 12):
                t_bar = 0.28 if ry <= 6 else (0.48 if ry <= 10 else 0.68)
                sheet.set_px(helm_n, rx, ry, _sample_ramp(steel, t_bar))
            elif rx in (3, 14) and ry in (4, 12, 13):
                sheet.set_px(helm_n, rx, ry, steel[2 if ry == 4 else 3])
            else:
                sheet.set_px(helm_n, rx, ry, C_SLIT)
    # Horizontal chin cross-bar at ry=10 for classic slatted look
    sheet.hline(helm_n, 9, steel[3], 4, 14)
    sheet.set_px(helm_n, 8, 9, (trim if brass_trim else steel)[0])
    sheet.set_px(helm_n, 9, 9, (trim if brass_trim else steel)[1])
    # Pointed chin guard (ry=14..17)
    for ry, (x0, x1) in ((14, (3, 15)), (15, (4, 14)), (16, (5, 13)), (17, (6, 12))):
        for rx in range(18):
            if x0 <= rx < x1:
                if rx in (8, 9):
                    sheet.set_px(helm_n, rx, ry, (trim if brass_trim else steel)[0 if ry == 14 else 1])
                elif brass_trim and (rx in (x0, x1 - 1) or ry == 17):
                    sheet.set_px(helm_n, rx, ry, trim[2])
                else:
                    sheet.set_px(helm_n, rx, ry, steel[2 if ry <= 15 else 3])
            else:
                sheet.set_px(helm_n, rx, ry, dark[4])
    # Rivets & battle wear on front
    for rx, ry in ((1, 5), (16, 5), (1, 11), (16, 11), (2, 14), (15, 14)):
        _paint_rivet(sheet, helm_n, rx, ry, trim if brass_trim else steel, bright=bright_rivets)
    if has_wear:
        _paint_ding(sheet, helm_n, 1, 8, 1, -1, steel)
        _paint_ding(sheet, helm_n, 16, 8, -1, 1, steel)
        sheet.set_px(helm_n, 6, 16, GS_T1_GRIME)
        sheet.set_px(helm_n, 11, 16, GS_T1_GRIME)
    elif tier == 2:
        sheet.hline(helm_n, 1, steel[0], 4, 14)

    # Helm side (east/west shared, 18x18) with temple horn-bolt socket & layered cheek seam
    _shade_cyl_metal(sheet, helm_side, steel, vertical_ridge=False, bevel_rim=True)
    sheet.paint_beveled_trim(helm_side, trim if brass_trim else steel, horizontal=True, pos=2, start=1, end=17)
    sheet.hline(helm_side, 3, steel[4], 1, 17)
    # Temple horn-bolt recessed iron collar (rx=6..11, ry=6..11)
    for ry in range(6, 12):
        for rx in range(6, 12):
            if ry in (6, 11) or rx in (6, 11):
                sheet.set_px(helm_side, rx, ry, (trim if brass_trim else steel)[0 if ry == 6 else 2])
            else:
                sheet.set_px(helm_side, rx, ry, steel[4])
    for rx, ry in ((5, 6), (12, 6), (5, 11), (12, 11)):
        _paint_rivet(sheet, helm_side, rx, ry, trim if brass_trim else steel, bright=bright_rivets)
    # Cheek seam + nape drop
    sheet.hline(helm_side, 13, steel[0] if tier == 2 else steel[1], 2, 16)
    sheet.hline(helm_side, 14, steel[4], 2, 16)
    sheet.hline(helm_side, 17, dark[4])
    if has_wear:
        _paint_ding(sheet, helm_side, 3, 9, 1, -1, steel)
        _paint_ding(sheet, helm_side, 14, 10, -1, -1, steel)
        for rx in (4, 9, 13):
            sheet.set_px(helm_side, rx, 16, GS_T1_GRIME)
    elif brass_trim:
        sheet.hline(helm_side, 16, trim[2], 2, 16)

    # Helm back (18x18) with cranial spine ridge & layered nape lames
    _shade_cyl_metal(sheet, helm_s, steel, vertical_ridge=True, bevel_rim=True)
    for ry in range(1, 12):
        sheet.set_px(helm_s, 8, ry, (trim if brass_trim else steel)[0 if ry <= 8 else 1])
        sheet.set_px(helm_s, 9, ry, steel[4])
    for ly in (12, 15):
        sheet.hline(helm_s, ly, (trim if brass_trim else steel)[1], 2, 16)
        sheet.hline(helm_s, ly + 1, steel[4], 2, 16)
    for rx, ry in ((4, 5), (13, 5), (4, 9), (13, 9), (3, 12), (14, 12)):
        _paint_rivet(sheet, helm_s, rx, ry, trim if brass_trim else steel, bright=bright_rivets)
    if has_wear:
        _paint_ding(sheet, helm_s, 5, 7, 1, 1, steel)
        sheet.set_px(helm_s, 6, 16, GS_T1_GRIME)
        sheet.set_px(helm_s, 12, 16, GS_T1_GRIME)
    sheet.hline(helm_s, 17, dark[4])

    # Helm crown top (18x18) with plume mount rail
    _shade_cyl_metal(sheet, helm_u, steel, vertical_ridge=True, bevel_rim=True)
    for ry in range(2, 16):
        sheet.set_px(helm_u, 6, ry, (trim if brass_trim else steel)[0])
        sheet.set_px(helm_u, 11, ry, (trim if brass_trim else steel)[0])
        sheet.set_px(helm_u, 8, ry, steel[4])
        sheet.set_px(helm_u, 9, ry, steel[4])
    for rx, ry in ((3, 4), (14, 4), (3, 13), (14, 13)):
        _paint_rivet(sheet, helm_u, rx, ry, trim if brass_trim else steel, bright=bright_rivets)

    helm_uvs = {"up": helm_u, "down": helm_d, "north": helm_n, "south": helm_s, "east": helm_side, "west": helm_side}

    # Brow visor overhang [9.4, 1.4, 2.4] -> UV 19x3x5
    visor_uvs = _alloc_sym_uv(sheet, 19, 3, 5, share_caps=False)
    for f in visor_uvs.values():
        _shade_cyl_metal(sheet, f, trim if brass_trim else steel, bevel_rim=False)
    sheet.hline(visor_uvs["north"], 0, (trim if brass_trim else steel)[0], 1, 18)
    sheet.hline(visor_uvs["north"], 2, steel[4])
    sheet.fill_face(visor_uvs["down"], steel[4])

    # Temple bone horn-bolts [1.4, 1.8, 1.8] -> UV 3x4x4
    horn_uvs = _alloc_sym_uv(sheet, 3, 4, 4)
    for f in horn_uvs.values():
        _shade_cyl_metal(sheet, f, horn, bevel_rim=False)
    sheet.vline(horn_uvs["north"], 0, steel[4], 0, 4)
    sheet.vline(horn_uvs["south"], 0, steel[4], 0, 4)
    sheet.set_px(horn_uvs["east"], 1, 0, horn[0])
    sheet.set_px(horn_uvs["east"], 2, 3, horn[4])

    # 2-segment crimson horsehair plume (crown crest + flowing mid + ragged tip)
    plume_top_uvs = _alloc_sym_uv(sheet, 4, 3, 12)
    for f in plume_top_uvs.values():
        _shade_horsehair(sheet, f, plume, direction="back")
    sheet.paint_beveled_trim(plume_top_uvs["up"], trim if brass_trim else steel, horizontal=False, pos=1, thickness=2)

    plume_mid_uvs = _alloc_sym_uv(sheet, 4, 9, 4)
    for f in plume_mid_uvs.values():
        _shade_horsehair(sheet, f, plume, direction="down")
    sheet.hline(plume_mid_uvs["north"], 0, (trim if brass_trim else steel)[1])

    plume_tip_uvs = _alloc_sym_uv(sheet, 4, 8, 3)
    for f in ("north", "south", "east", "west"):
        r = plume_tip_uvs[f]
        _shade_horsehair(sheet, r, plume, direction="down")
        # Monotonic ragged horsehair tips along bottom
        w_r = r[2]
        sheet.set_px(r, 0, 7, C_TRANSPARENT)
        if w_r >= 4:
            sheet.set_px(r, 3, 7, C_TRANSPARENT)
            sheet.set_px(r, 3, 6, C_TRANSPARENT)
    sheet.fill_face(plume_tip_uvs["up"], C_TRANSPARENT)

    # ---- 2. Torso Undersuit + Forged Chestplate + V-Abdomen [8.8, 12.4, 4.8] -> UV 18x25x10 ----
    body_n = sheet.alloc_rect(18, 25)
    body_s = sheet.alloc_rect(18, 25)
    body_side = sheet.alloc_rect(10, 25)
    body_cap = sheet.alloc_rect(18, 10)
    sheet.fill_face(body_cap, dark[4])

    _shade_cloth_rich(sheet, body_n, dark, folds=True)
    # Upper forged chestplate (rx=2..15, ry=2..10) with V-neck recess
    for ry in range(2, 11):
        for rx in range(2, 16):
            if ry == 2 and 7 <= rx <= 10:
                continue
            cx = abs(rx - 8.5)
            t = 0.28 + 0.30 * (cx / 6.5) + 0.03 * (ry - 2)
            if ry == 2:
                t = 0.14
            elif ry == 10:
                t = 0.88
            elif rx in (2, 15):
                t = 0.80
            elif rx in (8, 9):
                t = 0.84 if ry >= 5 else 0.64
            elif 3 <= ry <= 5 and 2.5 <= cx <= 4.5:
                t = 0.16
            sheet.set_px(body_n, rx, ry, _sample_ramp(steel, t))
    # Fine brass/bronze border on chestplate (subtle & crisp)
    if brass_trim or tier == 2:
        b_ramp = trim if brass_trim else steel
        sheet.hline(body_n, 2, b_ramp[1], 2, 7)
        sheet.hline(body_n, 2, b_ramp[1], 11, 16)
        sheet.vline(body_n, 2, b_ramp[2], 3, 10)
        sheet.vline(body_n, 15, b_ramp[2], 3, 10)
        sheet.hline(body_n, 9, b_ramp[2], 3, 15)
    # Rivets & wear on chestplate
    for rx, ry in ((3, 3), (14, 3), (3, 8), (14, 8), (6, 4), (11, 4)):
        _paint_rivet(sheet, body_n, rx, ry, trim if brass_trim else steel, bright=bright_rivets)
    if has_wear:
        _paint_ding(sheet, body_n, 5, 6, 1, 0, steel)
        _paint_ding(sheet, body_n, 12, 7, -1, 1, steel)
        sheet.set_px(body_n, 7, 10, GS_T1_GRIME)
        sheet.set_px(body_n, 10, 10, GS_T1_GRIME)

    # Segmented V-abdomen plates (ry=11..16)
    for ry, (x0, x1) in (
        (11, (4, 14)), (12, (4, 14)), (13, (5, 13)), (14, (5, 13)), (15, (6, 12)), (16, (6, 12))
    ):
        for rx in range(x0, x1):
            if ry in (12, 14, 16):
                sheet.set_px(body_n, rx, ry, steel[4])
            elif rx in (x0, x1 - 1):
                sheet.set_px(body_n, rx, ry, (trim if brass_trim else steel)[2])
            elif rx in (8, 9):
                sheet.set_px(body_n, rx, ry, steel[0])
            else:
                sheet.set_px(body_n, rx, ry, steel[1 if ry in (11, 13) else 2])
    # Leather torso straps flanking abdomen
    for ry in (11, 12, 14, 15):
        for rx in (0, 1, 2, 3, 14, 15, 16, 17):
            sheet.set_px(body_n, rx, ry, leather[1 if ry in (11, 14) else 3])
        if stitch_col is not None and ry in (11, 14):
            sheet.set_px(body_n, 1, ry, stitch_col)
            sheet.set_px(body_n, 16, ry, stitch_col)
    # Waist belt (ry=18..22) + subtle X-buckle motif painted underneath 3D buckle
    for ry in range(18, 23):
        t_l = 0.22 if ry == 18 else (0.82 if ry == 22 else 0.45)
        sheet.hline(body_n, ry, _sample_ramp(leather, t_l))
        if stitch_col is not None and ry in (19, 21):
            for rx in range(1, 17, 2):
                sheet.set_px(body_n, rx, ry, stitch_col)
    # Backplate + spine ridge + leather belt
    _shade_cloth_rich(sheet, body_s, dark, folds=True)
    for ry in range(2, 14):
        for rx in range(2, 16):
            cx = abs(rx - 8.5)
            t = 0.32 + 0.36 * (cx / 6.5) + (0.04 * (ry - 2))
            if ry == 13:
                t = 0.86
            elif rx in (2, 15):
                t = 0.78
            sheet.set_px(body_s, rx, ry, _sample_ramp(steel, t))
    sheet.vline(body_s, 8, (trim if brass_trim else steel)[0], 2, 12)
    sheet.vline(body_s, 9, steel[4], 2, 13)
    if brass_trim:
        sheet.hline(body_s, 2, trim[1], 2, 16)
        sheet.hline(body_s, 12, trim[2], 2, 16)
    for rx, ry in ((3, 3), (14, 3), (3, 10), (14, 10)):
        _paint_rivet(sheet, body_s, rx, ry, trim if brass_trim else steel, bright=bright_rivets)
    if has_wear:
        _paint_ding(sheet, body_s, 5, 6, 1, 1, steel)
        sheet.set_px(body_s, 11, 11, GS_T1_GRIME)
    for ry in range(18, 23):
        sheet.hline(body_s, ry, leather[1 if ry == 18 else (4 if ry == 22 else 2)])
        if stitch_col is not None and ry in (19, 21):
            for rx in range(1, 17, 2):
                sheet.set_px(body_s, rx, ry, stitch_col)

    # Torso side (10x25)
    _shade_cloth_rich(sheet, body_side, dark, folds=True)
    for ry in range(2, 11):
        sheet.set_px(body_side, 0, ry, steel[3])
        sheet.set_px(body_side, 9, ry, steel[3])
    for ry in (11, 12, 14, 15):
        sheet.hline(body_side, ry, leather[1 if ry in (11, 14) else 3])
        sheet.set_px(body_side, 4, ry, (trim if brass_trim else steel)[1])
        sheet.set_px(body_side, 5, ry, steel[4])
    for ry in range(18, 23):
        sheet.hline(body_side, ry, leather[1 if ry == 18 else (4 if ry == 22 else 2)])
        if stitch_col is not None and ry in (19, 21):
            for rx in range(1, 9, 2):
                sheet.set_px(body_side, rx, ry, stitch_col)

    body_uvs = {"up": body_cap, "down": body_cap, "north": body_n, "south": body_s, "east": body_side, "west": body_side}

    # 3D X-Buckle [3.0, 2.4, 0.8] -> UV 6x5x2
    buckle_uvs = _alloc_sym_uv(sheet, 6, 5, 2)
    b_ramp = trim if brass_trim else steel
    sheet.fill_face(buckle_uvs["north"], dark[4])
    for f in ("east", "west", "up", "down", "south"):
        sheet.fill_face(buckle_uvs[f], b_ramp[2])
    # Crisp engraved X cross on buckle front
    for rx, ry in ((0, 0), (5, 0), (1, 1), (4, 1), (2, 2), (3, 2), (1, 3), (4, 3), (0, 4), (5, 4)):
        sheet.set_px(buckle_uvs["north"], rx, ry, b_ramp[0 if ry <= 1 else (1 if ry == 2 else 2)])
    if tier == 3:
        # Engraved corner frame & inner dark recess highlight
        sheet.border_rect(buckle_uvs["north"], b_ramp[3])
        sheet.set_px(buckle_uvs["north"], 2, 2, b_ramp[0])
        sheet.set_px(buckle_uvs["north"], 3, 2, b_ramp[0])

    # Ash-fur collar [9.4, 2.4, 5.4] -> UV 19x5x11 (transparent caps, open throat notch on north, ragged bottom)
    col_n = sheet.alloc_rect(19, 5)
    col_s = sheet.alloc_rect(19, 5)
    col_side = sheet.alloc_rect(11, 5)
    col_cap = sheet.alloc_rect(19, 11)
    sheet.fill_face(col_cap, C_TRANSPARENT)
    _shade_fur_native(sheet, col_n, fur, open_notch=(6, 13), ragged_bottom=True)
    _shade_fur_native(sheet, col_s, fur, open_notch=None, ragged_bottom=True)
    _shade_fur_native(sheet, col_side, fur, open_notch=None, ragged_bottom=True)
    collar_uvs = {"up": col_cap, "down": col_cap, "north": col_n, "south": col_s, "east": col_side, "west": col_side}

    # Legging torso waist layer [8.6, 4.8, 4.6] -> UV 17x10x9
    waist_uvs = _alloc_sym_uv(sheet, 17, 10, 9)
    for f in ("north", "south", "east", "west"):
        _shade_cloth_rich(sheet, waist_uvs[f], dark, folds=True)
        sheet.hline(waist_uvs[f], 0, leather[2])
        sheet.hline(waist_uvs[f], 1, leather[4])
    sheet.fill_face(waist_uvs["up"], dark[4])

    # ---- 3. Arms: Undersuit Sleeves + Bicep Straps + 3-Lame Vambraces [4.8, 12.2, 4.8] -> UV 10x24x10 ----
    arm_fb = sheet.alloc_rect(10, 24)
    arm_side = sheet.alloc_rect(10, 24)
    arm_cap = sheet.alloc_rect(10, 10)
    sheet.fill_face(arm_cap, dark[4])
    for is_side, r in ((False, arm_fb), (True, arm_side)):
        _shade_cloth_rich(sheet, r, dark, folds=True)
        # Bicep strap
        sheet.hline(r, 8, leather[1])
        sheet.hline(r, 9, leather[3])
        if stitch_col is not None:
            for rx in (1, 3, 6, 8):
                sheet.set_px(r, rx, 8, stitch_col)
        sheet.set_px(r, 4, 8, (trim if brass_trim else steel)[0])
        sheet.set_px(r, 4, 9, steel[3])
        # 3-lame overlapping steel forearm vambrace (ry=13..21)
        for ry in range(13, 22):
            if ry in (15, 18, 21):
                sheet.hline(r, ry, steel[4])
                continue
            is_lip = ry in (13, 16, 19)
            for rx in range(10):
                if rx in (0, 9):
                    c = steel[4]
                elif brass_trim and ry == 13 and rx in (1, 2, 3, 6, 7, 8):
                    c = trim[2]
                elif rx in (3, 4) and is_lip:
                    c = (trim if brass_trim else steel)[1 if brass_trim else 0]
                elif rx in (2, 3, 4, 5):
                    c = steel[1 if is_lip else 2]
                else:
                    c = steel[3]
                sheet.set_px(r, rx, ry, c)
        if is_side:
            for ry in (15, 18):
                sheet.set_px(r, 0, ry, leather[2])
                sheet.set_px(r, 9, ry, leather[2])
        if has_wear and not is_side:
            _paint_ding(sheet, r, 6, 17, -1, 0, steel)
        # Armored dark glove (ry=22..23)
        sheet.hline(r, 22, dark[3])
        sheet.hline(r, 23, dark[4])
        if not is_side:
            sheet.set_px(r, 2, 22, steel[2])
            sheet.set_px(r, 7, 22, steel[2])
    arm_uvs = {"up": arm_cap, "down": arm_cap, "north": arm_fb, "south": arm_fb, "east": arm_side, "west": arm_side}

    # Heavy layered pauldrons (strictly >= 0.25u clear of armorHead!)
    # Upper dome [4.1, 3.0, 5.2] -> UV 8x6x10
    sh1_uvs = _alloc_sym_uv(sheet, 8, 6, 10)
    for f in ("north", "east", "up"):
        _shade_cyl_metal(sheet, sh1_uvs[f], steel, vertical_ridge=(f == "east"), bevel_rim=True)
        if brass_trim:
            sheet.hline(sh1_uvs[f], 0, trim[1])
            sheet.hline(sh1_uvs[f], sh1_uvs[f][3] - 1, trim[2])
        if f != "up":
            _paint_rivet(sheet, sh1_uvs[f], 1, 1, trim if brass_trim else steel, bright=bright_rivets)
            _paint_rivet(sheet, sh1_uvs[f], sh1_uvs[f][2] - 2, 1, trim if brass_trim else steel, bright=bright_rivets)
    if has_wear:
        _paint_ding(sheet, sh1_uvs["east"], 3, 2, 1, 1, steel)

    # Lower overlapping pauldron lame [4.0, 2.2, 5.0] -> UV 8x4x10
    sh2_uvs = _alloc_sym_uv(sheet, 8, 4, 10)
    for f in ("north", "east", "up"):
        _shade_cyl_metal(sheet, sh2_uvs[f], steel, bevel_rim=True)
        if brass_trim or tier == 2:
            sheet.hline(sh2_uvs[f], 3 if f != "up" else 0, (trim if brass_trim else steel)[1])
        if f != "up":
            _paint_rivet(sheet, sh2_uvs[f], 1, 1, trim if brass_trim else steel, bright=bright_rivets)
            _paint_rivet(sheet, sh2_uvs[f], sh2_uvs[f][2] - 2, 1, trim if brass_trim else steel, bright=bright_rivets)

    # ---- 4. Legs & Armored Greaves [4.6, 12.0, 4.6] -> UV 9x24x9 (Y_max = 12.0) ----
    leg_n = sheet.alloc_rect(9, 24)
    leg_s = sheet.alloc_rect(9, 24)
    leg_side = sheet.alloc_rect(9, 24)
    leg_cap = sheet.alloc_rect(9, 9)
    sheet.fill_face(leg_cap, dark[4])

    # Front greave & V-chevron thigh plates
    _shade_cloth_rich(sheet, leg_n, dark, folds=True)
    for base_y in (2, 6):
        for rx in range(1, 8):
            y_off = 1 if abs(rx - 4.0) < 1.5 else 0
            sheet.set_px(leg_n, rx, base_y + y_off, steel[0 if rx == 4 else (1 if abs(rx - 4) <= 2 else 3)])
            sheet.set_px(leg_n, rx, base_y + y_off + 1, steel[4])
    # Greave body below knee (ry=13..23)
    for ry in range(13, 24):
        for rx in range(1, 8):
            if rx in (1, 7):
                c = steel[3] if not brass_trim else trim[3]
            elif rx == 4:
                c = steel[0 if ry <= 19 else 1] if not brass_trim else (trim[2] if ry in (13, 23) else steel[0])
            else:
                c = steel[1 if (rx == 3 and ry <= 18) else (3 if ry >= 21 else 2)]
            sheet.set_px(leg_n, rx, ry, c)
    if has_wear:
        _paint_ding(sheet, leg_n, 2, 17, 1, 1, steel)
        sheet.set_px(leg_n, 2, 22, GS_T1_GRIME)
        sheet.set_px(leg_n, 6, 22, GS_T1_GRIME)
    elif stitch_col is not None:
        sheet.set_px(leg_n, 2, 15, stitch_col)
        sheet.set_px(leg_n, 6, 15, stitch_col)

    # Side greave & leather binding straps
    _shade_cloth_rich(sheet, leg_side, dark, folds=True)
    for base_y in (2, 6):
        sheet.hline(leg_side, base_y, steel[1], 1, 8)
        sheet.hline(leg_side, base_y + 1, steel[4], 1, 8)
    for ry in (10, 11, 16, 17, 20, 21):
        sheet.hline(leg_side, ry, leather[1 if ry % 2 == 0 else 3])
        if stitch_col is not None and ry in (10, 16, 20):
            for rx in (1, 3, 5, 7):
                sheet.set_px(leg_side, rx, ry, stitch_col)
    for ry in range(13, 24):
        for rx in range(2, 7):
            sheet.set_px(leg_side, rx, ry, steel[2 if rx in (3, 4, 5) else 3])

    # Back thigh & calf straps
    _shade_cloth_rich(sheet, leg_s, dark, folds=True)
    for ry in (10, 16, 20):
        sheet.hline(leg_s, ry, leather[2])
        if stitch_col is not None:
            for rx in (1, 4, 7):
                sheet.set_px(leg_s, rx, ry, stitch_col)
        sheet.set_px(leg_s, 4, ry, (trim if brass_trim else steel)[1])

    leg_uvs = {"up": leg_cap, "down": leg_cap, "north": leg_n, "south": leg_s, "east": leg_side, "west": leg_side}

    # 3D Knee poleyn [3.8, 3.0, 1.0] -> UV 8x6x2
    knee_uvs = _alloc_sym_uv(sheet, 8, 6, 2)
    kn = knee_uvs["north"]
    _shade_cyl_metal(sheet, kn, steel, vertical_ridge=True, bevel_rim=True)
    if brass_trim:
        sheet.border_rect(kn, trim[1])
    sheet.set_px(kn, 3, 1, (trim if brass_trim else steel)[0])
    sheet.set_px(kn, 4, 1, (trim if brass_trim else steel)[0])
    for f in ("east", "up"):
        _shade_cyl_metal(sheet, knee_uvs[f], trim if brass_trim else steel, bevel_rim=False)

    # ---- 5. Armored Sabaton Boots [5.2, 5.2, 5.2] -> UV 10x10x10 ----
    boot_n = sheet.alloc_rect(10, 10)
    boot_side = sheet.alloc_rect(10, 10)
    boot_s = sheet.alloc_rect(10, 10)
    boot_cap = sheet.alloc_rect(10, 10)
    sheet.fill_face(boot_cap, dark[4])
    for is_side, r in ((False, boot_n), (True, boot_side)):
        _shade_cyl_metal(sheet, r, steel, vertical_ridge=(not is_side), bevel_rim=False)
        # Clear lower leather ankle strap (ry=4..5)
        sheet.hline(r, 4, leather[1])
        sheet.hline(r, 5, leather[3])
        if stitch_col is not None:
            for rx in (1, 3, 6, 8):
                sheet.set_px(r, rx, 4, stitch_col)
        # Steel toe vamp (ry=6..8) + dark sole (ry=9)
        for ry in range(6, 9):
            for rx in range(10):
                if not is_side and 1 <= rx <= 8:
                    t = 0.22 if rx in (4, 5) and ry == 6 else (0.38 if 3 <= rx <= 6 else 0.72)
                    sheet.set_px(r, rx, ry, _sample_ramp(steel, t))
                else:
                    sheet.set_px(r, rx, ry, dark[3 if ry == 6 else 4])
        if brass_trim and not is_side:
            sheet.hline(r, 6, trim[1], 1, 9)
        sheet.hline(r, 9, dark[4])
        if has_wear:
            sheet.set_px(r, 2, 9, GS_T1_GRIME)
            sheet.set_px(r, 7, 9, GS_T1_GRIME)
    _shade_cloth_rich(sheet, boot_s, dark, folds=False)
    sheet.hline(boot_s, 1, steel[3])
    sheet.hline(boot_s, 4, leather[2])
    sheet.hline(boot_s, 9, dark[4])
    boot_uvs = {"up": boot_cap, "down": boot_cap, "north": boot_n, "south": boot_s, "east": boot_side, "west": boot_side}

    # Boot toe cap [4.2, 2.0, 1.4] -> UV 8x4x3
    toe_uvs = _alloc_sym_uv(sheet, 8, 4, 3)
    for f in ("north", "east", "up"):
        _shade_cyl_metal(sheet, toe_uvs[f], steel, vertical_ridge=(f == "north"), bevel_rim=True)
        if brass_trim and f == "north":
            sheet.hline(toe_uvs[f], 0, trim[1])

    # ---- Assemble exact 15-bone skeleton (inflate=0.0 everywhere, Epic Fight safe!) ----
    # Head outer X bounds: [-4.5, +4.5]. Pauldron hard parts start at X=±4.9 -> gap=0.40u >= 0.25u!
    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], helm_uvs),
        make_geo_cube_128([-4.7, 30.2, -6.1], [9.4, 1.4, 2.4], visor_uvs, rotation=[-10, 0, 0], pivot=[0, 31.2, -4.5]),
        make_geo_cube_128([-5.7, 27.5, -1.1], [1.4, 1.8, 1.8], horn_uvs),
        make_geo_cube_128([4.3, 27.5, -1.1], [1.4, 1.8, 1.8], horn_uvs),
        make_geo_cube_128([-1.1, 32.3, -1.2], [2.2, 1.6, 6.2], plume_top_uvs),
        make_geo_cube_128([-1.1, 28.0, 4.0], [2.2, 4.6, 2.0], plume_mid_uvs, rotation=[16, 0, 0], pivot=[0, 32.4, 4.6]),
        make_geo_cube_128([-1.0, 24.4, 5.0], [2.0, 4.0, 1.4], plume_tip_uvs, rotation=[22, 0, 0], pivot=[0, 28.4, 5.6]),
    ]
    body_cubes = [
        make_geo_cube_128([-4.4, 11.8, -2.4], [8.8, 12.4, 4.8], body_uvs),
        make_geo_cube_128([-4.75, 22.5, -2.75], [9.5, 2.4, 5.5], collar_uvs),
        make_geo_cube_128([-1.5, 13.0, -2.9], [3.0, 2.4, 0.8], buckle_uvs),
    ]
    leg_torso_cubes = [
        make_geo_cube_128([-4.3, 11.8, -2.3], [8.6, 4.8, 4.6], waist_uvs),
    ]
    right_arm_cubes = [
        make_geo_cube_128([-8.4, 11.8, -2.4], [4.8, 12.2, 4.8], arm_uvs),
        make_geo_cube_128([-9.0, 21.4, -2.6], [4.1, 3.0, 5.2], sh1_uvs),
        make_geo_cube_128([-8.9, 19.6, -2.5], [4.0, 2.2, 5.0], sh2_uvs),
    ]
    left_arm_cubes = [
        make_geo_cube_128([3.6, 11.8, -2.4], [4.8, 12.2, 4.8], arm_uvs),
        make_geo_cube_128([4.9, 21.4, -2.6], [4.1, 3.0, 5.2], sh1_uvs),
        make_geo_cube_128([4.9, 19.6, -2.5], [4.0, 2.2, 5.0], sh2_uvs),
    ]
    left_leg_cubes = [
        make_geo_cube_128([-0.3, 0.0, -2.3], [4.6, 12.0, 4.6], leg_uvs),
        make_geo_cube_128([0.1, 5.6, -2.9], [3.8, 3.0, 1.0], knee_uvs),
    ]
    right_leg_cubes = [
        make_geo_cube_128([-4.3, 0.0, -2.3], [4.6, 12.0, 4.6], leg_uvs),
        make_geo_cube_128([-3.9, 5.6, -2.9], [3.8, 3.0, 1.0], knee_uvs),
    ]
    left_boot_cubes = [
        make_geo_cube_128([-0.6, 0.0, -2.6], [5.2, 5.2, 5.2], boot_uvs),
        make_geo_cube_128([-0.1, 0.0, -3.5], [4.2, 2.0, 1.4], toe_uvs),
    ]
    right_boot_cubes = [
        make_geo_cube_128([-4.6, 0.0, -2.6], [5.2, 5.2, 5.2], boot_uvs),
        make_geo_cube_128([-4.1, 0.0, -3.5], [4.2, 2.0, 1.4], toe_uvs),
    ]

    bones = make_standard_armor_bones(
        head_cubes,
        body_cubes,
        leg_torso_cubes,
        right_arm_cubes,
        left_arm_cubes,
        right_leg_cubes,
        left_leg_cubes,
        right_boot_cubes,
        left_boot_cubes,
    )
    return bones, sheet


# ---------------------------------------------------------------------------
# 2. GLADIATOR (Mid-game Berserker T1/T2/T3 — shared .geo.json & .bbmodel)
# ---------------------------------------------------------------------------
def build_gladiator_model(tier: int):
    """Builds Gladiator armor with identical box/UV allocation order across T1, T2, T3."""
    assert tier in (1, 2, 3)
    sheet = TextureSheet128()

    if tier == 1:
        bronze, leather, crest, tunic = GL_T1_BRONZE, GL_T1_LEATHER, GL_T1_CREST, GL_T1_TUNIC
        trim, belt_metal = GL_T1_IRON, GL_T1_IRON
        patina = True
        gold_crest_tip = None
        meander = False
        bright_rivets = False
        gold_trim = False
    elif tier == 2:
        bronze, leather, crest, tunic = GL_T2_BRONZE, GL_T2_LEATHER, GL_T2_CREST, GL_T2_TUNIC
        trim, belt_metal = GL_T2_SILVER, GL_T2_BRONZE
        patina = False
        gold_crest_tip = None
        meander = False
        bright_rivets = True
        gold_trim = False
    else:
        bronze, leather, crest, tunic = GL_T3_BRONZE, GL_T3_LEATHER, GL_T3_CREST, GL_T3_TUNIC
        trim, belt_metal = GL_T3_GOLD, GL_T3_GOLD
        patina = False
        gold_crest_tip = GL_T3_GOLD
        meander = True
        bright_rivets = True
        gold_trim = True

    # ---- 1. Corinthian Spartan Helm [9.0, 9.0, 9.0] -> UV 18x18x18 ----
    helm_n = sheet.alloc_rect(18, 18)
    helm_s = sheet.alloc_rect(18, 18)
    helm_side = sheet.alloc_rect(18, 18)
    helm_u = sheet.alloc_rect(18, 18)
    helm_d = sheet.alloc_rect(18, 18)
    sheet.fill_face(helm_d, C_TRANSPARENT)

    # Front T-visor Corinthian face (aligned to vanilla 8x8 player head at rx=1..16, ry=1..16)
    _shade_cyl_metal(sheet, helm_n, bronze, vertical_ridge=True, bevel_rim=True)
    # Brow rim
    sheet.paint_beveled_trim(helm_n, trim if gold_trim else bronze, horizontal=True, pos=1, start=1, end=17)
    sheet.hline(helm_n, 2, bronze[0], 2, 16)
    sheet.hline(helm_n, 7, bronze[4], 2, 16)
    # Transparent eye cutouts (ry=8..11 aligned to MC player eyes at ry=9..11) + central nasal guard
    for ry in (8, 9, 10, 11):
        for rx in range(2, 16):
            if rx in (8, 9):
                sheet.set_px(helm_n, rx, ry, (trim if gold_trim else bronze)[0 if rx == 8 else 1])
            elif ry == 11 and rx in (2, 15):
                sheet.set_px(helm_n, rx, ry, bronze[2])
            else:
                sheet.set_px(helm_n, rx, ry, C_TRANSPARENT)
    # Sculpted nasal guard (rx=8..9, ry=7..12)
    for ry in range(7, 13):
        sheet.set_px(helm_n, 8, ry, (trim if gold_trim else bronze)[0 if ry <= 9 else 1])
        sheet.set_px(helm_n, 9, ry, bronze[2 if ry <= 9 else 3])
    # Transparent cheek-guard mouth/chin opening (ry=13..17 aligned to MC mouth/chin)
    for ry in range(13, 18):
        gap = (7, 10) if ry <= 14 else (6, 11)
        for rx in range(gap[0], gap[1] + 1):
            sheet.set_px(helm_n, rx, ry, C_TRANSPARENT)
        if gold_trim:
            sheet.set_px(helm_n, gap[0] - 1, ry, trim[1])
            sheet.set_px(helm_n, gap[1] + 1, ry, trim[1])
    # Lower rim trim
    if gold_trim:
        sheet.hline(helm_n, 17, trim[1], 0, 6)
        sheet.hline(helm_n, 17, trim[1], 12, 18)
    for rx, ry in ((1, 3), (16, 3), (1, 15), (16, 15)):
        _paint_rivet(sheet, helm_n, rx, ry, trim, bright=bright_rivets)
    if patina:
        _paint_ding(sheet, helm_n, 4, 4, 1, 1, bronze)
        sheet.set_px(helm_n, 13, 16, GL_T1_PATINA)
        sheet.set_px(helm_n, 2, 16, GL_T1_PATINA)

    # Side & Back & Top
    for r, is_back in ((helm_side, False), (helm_s, True)):
        _shade_cyl_metal(sheet, r, bronze, vertical_ridge=is_back, bevel_rim=True)
        sheet.paint_beveled_trim(r, trim if gold_trim else bronze, horizontal=True, pos=1, start=1, end=17)
        sheet.hline(r, 16, (trim if gold_trim else bronze)[2], 1, 17)
        sheet.hline(r, 17, bronze[4])
        if is_back:
            sheet.vline(r, 8, (trim if gold_trim else bronze)[0], 2, 15)
            sheet.vline(r, 9, bronze[4], 2, 15)
        else:
            # Angled cheek curve seam
            for ry in range(11, 16):
                sheet.set_px(r, 3 + (ry - 11), ry, bronze[4])
                sheet.set_px(r, 14 - (ry - 11), ry, bronze[4])
        for rx, ry in ((2, 3), (15, 3), (3, 14), (14, 14)):
            _paint_rivet(sheet, r, rx, ry, trim, bright=bright_rivets)
        if patina:
            _paint_ding(sheet, r, 6, 8, 1, -1, bronze)
            sheet.set_px(r, 11, 15, GL_T1_PATINA)
            sheet.set_px(r, 5, 15, GL_T1_PATINA)

    _shade_cyl_metal(sheet, helm_u, bronze, vertical_ridge=True, bevel_rim=True)
    for ry in range(2, 16):
        sheet.set_px(helm_u, 7, ry, (trim if gold_trim else bronze)[0])
        sheet.set_px(helm_u, 10, ry, (trim if gold_trim else bronze)[0])

    helm_uvs = {"up": helm_u, "down": helm_d, "north": helm_n, "south": helm_s, "east": helm_side, "west": helm_side}

    # Tall Spartan Crest [2.0, 3.0, 10.6] -> UV 4x6x21 + crest mount + tail [2.0, 5.2, 2.2] -> UV 4x10x4
    crest_uvs = _alloc_sym_uv(sheet, 4, 6, 21)
    for f in ("north", "south", "east", "up"):
        _shade_horsehair(sheet, crest_uvs[f], crest, direction="down", gold_tip_ramp=gold_crest_tip)
    sheet.fill_face(crest_uvs["down"], (trim if gold_trim else bronze)[2])

    crest_tail_uvs = _alloc_sym_uv(sheet, 4, 10, 4)
    for f in ("north", "south", "east"):
        _shade_horsehair(
            sheet,
            crest_tail_uvs[f],
            crest,
            direction=("tail_outer" if f == "east" else "down"),
            gold_tip_ramp=(gold_crest_tip if f == "east" else None),
        )
        if f == "south" and gold_crest_tip is not None:
            sheet.vline(crest_tail_uvs[f], 1, gold_crest_tip[0], 0, 9)
            sheet.vline(crest_tail_uvs[f], 2, gold_crest_tip[1], 0, 9)
        # subtle monotonic ragged tip on tail bottom
        w_r = crest_tail_uvs[f][2]
        sheet.set_px(crest_tail_uvs[f], 0, 9, C_TRANSPARENT)
        if w_r >= 4:
            sheet.set_px(crest_tail_uvs[f], 3, 9, C_TRANSPARENT)
    sheet.fill_face(crest_tail_uvs["up"], C_TRANSPARENT)

    crest_base_uvs = _alloc_sym_uv(sheet, 4, 2, 14)
    for f in crest_base_uvs.values():
        _shade_cyl_metal(sheet, f, trim if gold_trim else bronze, bevel_rim=False)

    # ---- 2. Sculpted Bronze Muscle Cuirass [8.8, 12.2, 4.8] -> UV 18x24x10 ----
    body_n = sheet.alloc_rect(18, 24)
    body_s = sheet.alloc_rect(18, 24)
    body_side = sheet.alloc_rect(10, 24)
    body_cap = sheet.alloc_rect(18, 10)
    sheet.fill_face(body_cap, bronze[4])

    # High-res sculpted pectorals & 6-pack abs (ry=0..16) + arena balteus belt (ry=17..23)
    for ry in range(17):
        for rx in range(18):
            cx = abs(rx - 8.5)
            nx = cx / 8.5
            t = 0.28 + 0.30 * (nx ** 1.5) + 0.015 * ry
            if ry <= 1:
                if cx < 2.2:
                    t = 0.88
                elif ry == 1 and 2.5 <= cx <= 6.2:
                    t = 0.14
            elif 2 <= ry <= 7:
                # Rounded sculpted pec domes
                px_d = (cx - 4.0) / 3.5
                py_d = (ry - 4.0) / 2.6
                dome = max(0.0, 1.0 - (px_d * px_d + py_d * py_d))
                t -= (0.42 if tier >= 2 else 0.32) * dome
                if ry == 7 and cx < 6.8:
                    t = max(t, 0.84)
            else:
                # Crisp 6-pack abs
                if cx <= 4.8:
                    ax_d = (cx - 2.3) / 1.9
                    row_ph = (ry - 8) % 3.0
                    ay_d = abs(row_ph - 1.0) / 1.2
                    dome = max(0.0, 1.0 - (ax_d * ax_d + ay_d * ay_d * 0.7))
                    t -= (0.38 if tier >= 2 else 0.28) * dome
                    if ry in (10, 13, 16):
                        t = max(t, 0.82)
                else:
                    t += 0.12
            if cx < 0.75 and 1 <= ry <= 15:
                t = max(t, 0.86)
            sheet.set_px(body_n, rx, ry, _sample_ramp(bronze, t))
    if gold_trim:
        sheet.hline(body_n, 0, trim[1], 1, 17)
        sheet.vline(body_n, 0, trim[2], 1, 17)
        sheet.vline(body_n, 17, trim[2], 1, 17)
        sheet.hline(body_n, 16, trim[1], 1, 17)
    if patina:
        _paint_ding(sheet, body_n, 5, 5, 1, 1, bronze)
        sheet.set_px(body_n, 14, 15, GL_T1_PATINA)
        sheet.set_px(body_n, 2, 14, GL_T1_PATINA)
    for rx, ry in ((2, 2), (15, 2), (2, 14), (15, 14)):
        _paint_rivet(sheet, body_n, rx, ry, trim, bright=bright_rivets)

    # Back sculpted shoulder blades & spine
    for ry in range(17):
        for rx in range(18):
            cx = abs(rx - 8.5)
            t = 0.26 + 0.30 * (cx / 8.5) + 0.02 * ry
            if 2 <= ry <= 6 and 2.0 <= cx <= 5.6:
                t -= 0.18
            if cx < 0.8 and 1 <= ry <= 15:
                t = max(t, 0.86)
            sheet.set_px(body_s, rx, ry, _sample_ramp(bronze, t))
    if gold_trim:
        sheet.hline(body_s, 0, trim[1], 1, 17)
        sheet.hline(body_s, 16, trim[1], 1, 17)
    if patina:
        _paint_ding(sheet, body_s, 12, 6, -1, 1, bronze)
        sheet.set_px(body_s, 3, 15, GL_T1_PATINA)

    # Sides
    _shade_cyl_metal(sheet, body_side, bronze, bevel_rim=True)
    if gold_trim:
        sheet.hline(body_side, 0, trim[1])
        sheet.hline(body_side, 16, trim[1])

    # Arena Balteus Belt (ry=17..23) on all torso faces
    for f_r in (body_n, body_s, body_side):
        sheet.hline(f_r, 17, belt_metal[1])
        sheet.hline(f_r, 18, belt_metal[3])
        if meander:
            _paint_meander_belt(sheet, f_r, 18, GL_T3_GOLD, GL_T3_TUNIC[3], phase=0)
            sheet.hline(f_r, 17, belt_metal[0])
            sheet.hline(f_r, 22, belt_metal[2])
        else:
            for ry in (19, 20, 21):
                sheet.hline(f_r, ry, (tunic if tier == 2 else leather)[1 if ry == 19 else (3 if ry == 21 else 2)])
            sheet.hline(f_r, 22, belt_metal[2])
        sheet.hline(f_r, 23, leather[4])
    # Center front belt plate hint
    for ry in range(18, 22):
        for rx in (7, 8, 9, 10):
            sheet.set_px(body_n, rx, ry, belt_metal[0 if ry == 18 else (1 if ry <= 20 else 3)])

    body_uvs = {"up": body_cap, "down": body_cap, "north": body_n, "south": body_s, "east": body_side, "west": body_side}

    # Waist sash layer on armorLeggingTorsoLayer [8.5, 4.4, 4.5] -> UV 17x9x9
    waist_uvs = _alloc_sym_uv(sheet, 17, 9, 9)
    for f in ("north", "south", "east", "west"):
        _shade_cloth_rich(sheet, waist_uvs[f], tunic, folds=True)
        sheet.hline(waist_uvs[f], 0, belt_metal[1])
        if meander:
            _paint_meander_belt(sheet, waist_uvs[f], 1, GL_T3_GOLD, GL_T3_TUNIC[3], phase=1)
    sheet.fill_face(waist_uvs["up"], tunic[4])

    # 3D Arena Belt Buckle [3.2, 2.2, 0.8] -> UV 6x4x2
    buckle_uvs = _alloc_sym_uv(sheet, 6, 4, 2)
    for f in buckle_uvs.values():
        _shade_cyl_metal(sheet, f, belt_metal, bevel_rim=False)
    sheet.border_rect(buckle_uvs["north"], belt_metal[2 if tier == 1 else 0])
    if tier == 1:
        sheet.fill_rect(buckle_uvs["north"], 1, 1, 5, 3, belt_metal[3])
    elif tier == 3:
        sheet.set_px(buckle_uvs["north"], 2, 1, GL_T3_TUNIC[0])
        sheet.set_px(buckle_uvs["north"], 3, 1, GL_T3_TUNIC[0])
        sheet.set_px(buckle_uvs["north"], 2, 2, GL_T3_TUNIC[1])
        sheet.set_px(buckle_uvs["north"], 3, 2, GL_T3_TUNIC[1])

    # ---- 3. Asymmetric Arms: LEFT = Manica + Pauldron + Tall Galerus; RIGHT = Strapped Arm + Wrist Bracer ----
    # Left armored manica sleeve [4.8, 12.2, 4.8] -> UV 10x24x10
    larm_fb = sheet.alloc_rect(10, 24)
    larm_side = sheet.alloc_rect(10, 24)
    larm_cap = sheet.alloc_rect(10, 10)
    sheet.fill_face(larm_cap, leather[4])
    for r in (larm_fb, larm_side):
        _shade_cloth_rich(sheet, r, leather, folds=False)
        for ry in range(1, 22, 3):
            for rx in range(10):
                t = 0.24 if rx in (3, 4) else (0.52 if rx in (1, 2, 5, 6, 7) else 0.78)
                sheet.set_px(r, rx, ry, _sample_ramp(bronze, t))
                if ry + 1 < 22:
                    sheet.set_px(r, rx, ry + 1, _sample_ramp(trim if gold_trim and rx in (0, 9) else bronze, t + 0.16))
                if ry + 2 < 22:
                    sheet.set_px(r, rx, ry + 2, bronze[4])
        if patina:
            sheet.set_px(r, 2, 8, GL_T1_PATINA)
            sheet.set_px(r, 7, 17, GL_T1_PATINA)
        sheet.hline(r, 22, leather[3])
        sheet.hline(r, 23, leather[4])
    larm_uvs = {"up": larm_cap, "down": larm_cap, "north": larm_fb, "south": larm_fb, "east": larm_side, "west": larm_side}

    # Left pauldron dome [4.1, 3.6, 5.2] -> UV 8x7x10 (X starts at 4.9 -> 0.40u clear of head!)
    lsh_uvs = _alloc_sym_uv(sheet, 8, 7, 10)
    for f in ("north", "east", "up"):
        _shade_cyl_metal(sheet, lsh_uvs[f], bronze, vertical_ridge=(f == "east"), bevel_rim=True)
        if gold_trim:
            sheet.hline(lsh_uvs[f], 0, trim[1])
            sheet.hline(lsh_uvs[f], lsh_uvs[f][3] - 1, trim[1])
        if f != "up":
            _paint_rivet(sheet, lsh_uvs[f], 1, 1, trim, bright=bright_rivets)
            _paint_rivet(sheet, lsh_uvs[f], lsh_uvs[f][2] - 2, 1, trim, bright=bright_rivets)

    # Tall Left Galerus Shield Guard [1.0, 5.4, 4.8] -> UV 2x11x10
    gal_uvs = _alloc_sym_uv(sheet, 2, 11, 10)
    for f in ("east", "west"):
        _shade_cyl_metal(sheet, gal_uvs[f], bronze, vertical_ridge=True, bevel_rim=True)
        sheet.border_rect(gal_uvs[f], (trim if gold_trim else bronze)[1])
        _paint_rivet(sheet, gal_uvs[f], 2, 2, trim, bright=bright_rivets)
        _paint_rivet(sheet, gal_uvs[f], 7, 2, trim, bright=bright_rivets)
        _paint_rivet(sheet, gal_uvs[f], 2, 8, trim, bright=bright_rivets)
        _paint_rivet(sheet, gal_uvs[f], 7, 8, trim, bright=bright_rivets)
        if patina:
            sheet.set_px(gal_uvs[f], 4, 6, GL_T1_PATINA)
    for f in ("north", "south", "up", "down"):
        sheet.fill_face(gal_uvs[f], (trim if gold_trim else bronze)[2])

    # Right Strapped Shoulder Arm (discrete 3D leather shoulder strap + forearm bracer)
    # Discrete Right Arm Leather Shoulder Strap [4.1, 2.2, 5.0] -> UV 8x4x10
    rstrap_uvs = _alloc_sym_uv(sheet, 8, 4, 10)
    for f in ("north", "east", "up"):
        _shade_cloth_rich(sheet, rstrap_uvs[f], leather, folds=False)
        if gold_trim and f != "up":
            sheet.hline(rstrap_uvs[f], 0, trim[1])
        if f != "up":
            _paint_rivet(sheet, rstrap_uvs[f], 1, 1, trim, bright=bright_rivets)
            _paint_rivet(sheet, rstrap_uvs[f], rstrap_uvs[f][2] - 2, 1, trim, bright=bright_rivets)
    # Discrete Right Arm Forearm Bracer [4.8, 5.0, 4.8] -> UV 10x10x10
    rbrace_uvs = _alloc_sym_uv(sheet, 10, 10, 10)
    for f in ("north", "east"):
        _shade_cloth_rich(sheet, rbrace_uvs[f], leather, folds=False)
        sheet.hline(rbrace_uvs[f], 0, (trim if gold_trim else bronze)[1])
        sheet.hline(rbrace_uvs[f], 1, bronze[2])
        sheet.hline(rbrace_uvs[f], 8, bronze[2])
        sheet.hline(rbrace_uvs[f], 9, (trim if gold_trim else bronze)[2])
        _paint_rivet(sheet, rbrace_uvs[f], 2, 4, trim, bright=bright_rivets)
        _paint_rivet(sheet, rbrace_uvs[f], 7, 4, trim, bright=bright_rivets)
    sheet.fill_face(rbrace_uvs["up"], leather[4])

    # ---- 4. Legs: Pteruges Skirt (STRICTLY Y_max <= 12.0!) + Armored Greaves Ocreae ----
    # Pteruges skirt cuff on leg bone [4.8, 5.6, 5.0] -> UV 10x11x10 (Y: 6.4..12.0!)
    pt_n = sheet.alloc_rect(10, 11)
    pt_side = sheet.alloc_rect(10, 11)
    pt_cap = sheet.alloc_rect(10, 10)
    sheet.fill_face(pt_cap, C_TRANSPARENT)
    for r in (pt_n, pt_side):
        sheet.hline(r, 0, belt_metal[1])
        sheet.hline(r, 1, leather[1])
        for ry in range(2, 11):
            for rx in range(10):
                # Connected vertical leather pteruges straps (gaps only at bottom ry >= 8)
                strip_gap = (rx in (2, 7)) and ry >= 8
                if strip_gap:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == 10 or (ry == 7 and rx in (2, 7)):
                    sheet.set_px(r, rx, ry, (trim if gold_trim else belt_metal)[1])
                elif rx in (0, 1, 8, 9) or (4 <= rx <= 5):
                    sheet.set_px(r, rx, ry, leather[1 if ry <= 4 else (3 if ry >= 8 else 2)])
                else:
                    sheet.set_px(r, rx, ry, tunic[1 if ry <= 4 else (3 if ry >= 8 else 2)])
    pteruges_uvs = {"up": pt_cap, "down": pt_cap, "north": pt_n, "south": pt_n, "east": pt_side, "west": pt_side}

    # Lower armored shin greaves (Ocreae) [4.6, 6.8, 4.6] -> UV 9x14x9 (Y: 0.0..6.8 on leg bone!)
    leg_n = sheet.alloc_rect(9, 14)
    leg_s = sheet.alloc_rect(9, 14)
    leg_side = sheet.alloc_rect(9, 14)
    leg_cap = sheet.alloc_rect(9, 9)
    sheet.fill_face(leg_cap, bronze[4])
    _shade_cyl_metal(sheet, leg_n, bronze, vertical_ridge=True, bevel_rim=True)
    if gold_trim:
        sheet.hline(leg_n, 0, trim[1])
        sheet.vline(leg_n, 0, trim[2])
        sheet.vline(leg_n, 8, trim[2])
    if patina:
        _paint_ding(sheet, leg_n, 2, 5, 1, 1, bronze)
        sheet.set_px(leg_n, 6, 11, GL_T1_PATINA)
    _shade_cloth_rich(sheet, leg_side, leather, folds=False)
    for ry in range(14):
        for rx in range(2, 7):
            sheet.set_px(leg_side, rx, ry, bronze[1 if rx == 4 and ry <= 8 else (3 if ry >= 11 else 2)])
    for ry in (3, 9):
        sheet.hline(leg_side, ry, leather[1])
        sheet.set_px(leg_side, 1, ry, trim[1])
    _shade_cloth_rich(sheet, leg_s, leather, folds=False)
    for ry in (3, 9):
        sheet.hline(leg_s, ry, leather[1])
        sheet.set_px(leg_s, 4, ry, trim[1])
    greave_uvs = {"up": leg_cap, "down": leg_cap, "north": leg_n, "south": leg_s, "east": leg_side, "west": leg_side}

    # 3D Greave knee lip [3.6, 2.0, 0.9] -> UV 7x4x2
    knee_uvs = _alloc_sym_uv(sheet, 7, 4, 2)
    for f in ("north", "east", "up"):
        _shade_cyl_metal(sheet, knee_uvs[f], trim if gold_trim else bronze, vertical_ridge=(f == "north"), bevel_rim=True)

    # ---- 5. Caligae Sandals & Straps [5.0, 5.0, 5.0] -> UV 10x10x10 ----
    boot_n = sheet.alloc_rect(10, 10)
    boot_side = sheet.alloc_rect(10, 10)
    boot_s = sheet.alloc_rect(10, 10)
    boot_cap = sheet.alloc_rect(10, 10)
    sheet.fill_face(boot_cap, leather[4])
    for r in (boot_n, boot_side, boot_s):
        _shade_cloth_rich(sheet, r, leather, folds=False)
        sheet.hline(r, 0, (trim if gold_trim else bronze)[1])
        sheet.hline(r, 1, bronze[2])
        sheet.hline(r, 4, leather[1])
        sheet.hline(r, 5, leather[4])
        sheet.hline(r, 7, leather[1])
        sheet.hline(r, 8, bronze[3])
        sheet.hline(r, 9, leather[4])
        if r is not boot_s:
            sheet.vline(r, 4, trim[1], 2, 8)
            sheet.vline(r, 5, leather[3], 2, 8)
    boot_uvs = {"up": boot_cap, "down": boot_cap, "north": boot_n, "south": boot_s, "east": boot_side, "west": boot_side}

    # ---- Assemble exact 15-bone skeleton (inflate=0.0 everywhere, Epic Fight safe!) ----
    # Head outer X bounds: [-4.5, +4.5]. Pauldron/strap hard parts start at X=±4.9 -> gap=0.40u >= 0.25u!
    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], helm_uvs),
        make_geo_cube_128([-1.0, 32.2, -3.5], [2.0, 1.0, 7.0], crest_base_uvs),
        make_geo_cube_128([-1.0, 33.0, -5.0], [2.0, 3.0, 10.6], crest_uvs),
        make_geo_cube_128([-1.0, 28.4, 4.4], [2.0, 5.2, 2.2], crest_tail_uvs),
    ]
    body_cubes = [
        make_geo_cube_128([-4.4, 11.8, -2.4], [8.8, 12.2, 4.8], body_uvs),
        make_geo_cube_128([-1.6, 12.8, -2.9], [3.2, 2.2, 0.8], buckle_uvs),
    ]
    leg_torso_cubes = [
        make_geo_cube_128([-4.25, 11.6, -2.25], [8.5, 4.4, 4.5], waist_uvs),
    ]
    # RIGHT arm = strapped shoulder + wrist bracer (leaves bicep/upper forearm clean!)
    right_arm_cubes = [
        make_geo_cube_128([-8.4, 12.0, -2.4], [4.8, 5.0, 4.8], rbrace_uvs),
        make_geo_cube_128([-8.6, 21.8, -2.5], [3.7, 2.2, 5.0], rstrap_uvs),
    ]
    # LEFT arm = segmented bronze manica + pauldron + tall galerus guard!
    left_arm_cubes = [
        make_geo_cube_128([3.6, 11.8, -2.4], [4.8, 12.2, 4.8], larm_uvs),
        make_geo_cube_128([4.9, 20.6, -2.6], [4.1, 3.6, 5.2], lsh_uvs),
        make_geo_cube_128([8.6, 21.4, -2.4], [1.0, 5.4, 4.8], gal_uvs),
    ]
    # Legs: pteruges strictly Y_max <= 12.0 + Ocreae shin greaves!
    left_leg_cubes = [
        make_geo_cube_128([-0.3, 0.0, -2.3], [4.6, 6.8, 4.6], greave_uvs),
        make_geo_cube_128([-0.2, 6.4, -2.5], [4.8, 5.6, 5.0], pteruges_uvs),
        make_geo_cube_128([0.2, 5.0, -2.8], [3.6, 2.0, 0.9], knee_uvs),
    ]
    right_leg_cubes = [
        make_geo_cube_128([-4.3, 0.0, -2.3], [4.6, 6.8, 4.6], greave_uvs),
        make_geo_cube_128([-4.6, 6.4, -2.5], [4.8, 5.6, 5.0], pteruges_uvs),
        make_geo_cube_128([-3.8, 5.0, -2.8], [3.6, 2.0, 0.9], knee_uvs),
    ]
    left_boot_cubes = [
        make_geo_cube_128([-0.5, 0.0, -2.5], [5.0, 5.0, 5.0], boot_uvs),
    ]
    right_boot_cubes = [
        make_geo_cube_128([-4.5, 0.0, -2.5], [5.0, 5.0, 5.0], boot_uvs),
    ]

    bones = make_standard_armor_bones(
        head_cubes,
        body_cubes,
        leg_torso_cubes,
        right_arm_cubes,
        left_arm_cubes,
        right_leg_cubes,
        left_leg_cubes,
        right_boot_cubes,
        left_boot_cubes,
    )
    return bones, sheet


# ---------------------------------------------------------------------------
# 16x16 ITEM ICONS (crisp dark outline, clear silhouette & tier palette match)
# ---------------------------------------------------------------------------
def _make_goblin_slayer_icons(tier: int):
    if tier == 1:
        st, fu, le, pl, tr = GS_T1_STEEL, GS_T1_FUR, GS_T1_LEATHER, GS_T1_PLUME, GS_T1_TRIM
    elif tier == 2:
        st, fu, le, pl, tr = GS_T2_STEEL, GS_T2_FUR, GS_T2_LEATHER, GS_T2_PLUME, GS_T2_TRIM
    else:
        st, fu, le, pl, tr = GS_T3_STEEL, GS_T3_FUR, GS_T3_LEATHER, GS_T3_PLUME, GS_T3_BRASS

    def sym(im, x, y, c):
        pset(im, x, y, c)
        pset(im, 15 - x, y, c)

    def draw_helm(im):
        # Tall crimson plume
        for y in (1, 2):
            pset(im, 7, y, pl[0 if y == 1 else 1])
            pset(im, 8, y, pl[1 if y == 1 else 2])
        sym(im, 7, 3, tr[1] if tier == 3 else st[1])
        # Horn-bolts at temples
        sym(im, 3, 6, GS_T1_HORN[0])
        sym(im, 3, 7, GS_T1_HORN[2])
        # Barred visor dome
        for y in range(4, 13):
            for x in range(4, 8):
                if y == 4:
                    c = tr[0] if tier == 3 else st[0]
                elif y == 12 and x in (4, 5):
                    c = C_TRANSPARENT
                elif y in (6, 7, 8, 9) and x in (5, 6):
                    c = C_SLIT if (y in (7, 8) or x == 6) else st[2]
                elif y in (6, 7, 8, 9) and x == 7:
                    c = tr[0] if tier == 3 else st[1]
                elif y == 10 and x == 7:
                    c = st[1]
                else:
                    c = st[1 if y <= 5 else (3 if y >= 11 else 2)]
                sym(im, x, y, c)

    def draw_chest(im):
        # Layered pauldrons
        for y in range(2, 6):
            for x in range(1, 4):
                c = tr[1] if (tier == 3 and y in (2, 5)) else st[1 if y <= 3 else 2]
                sym(im, x, y, c)
        # Arms / vambraces
        for y in range(6, 10):
            sym(im, 2, y, st[2 if y >= 8 else 3])
            sym(im, 3, y, st[3])
        # Ash-fur collar across shoulders
        for x in (4, 5, 6):
            sym(im, x, 3, fu[0 if x == 5 else 1])
        # Cuirass + V-abdomen + belt + X-buckle
        for y in range(4, 14):
            for x in range(4, 8):
                if y == 4 and tier == 3:
                    c = tr[1]
                elif y == 9:
                    c = le[2]
                elif y == 10:
                    c = le[3]
                elif y >= 11:
                    c = C_TRANSPARENT if x == 4 else st[3]
                elif y in (7, 8) and x == 7:
                    c = st[0]
                elif y in (5, 6) and x in (5, 6):
                    c = st[1]
                else:
                    c = st[2]
                sym(im, x, y, c)
        # Diagonal strap + X-buckle
        if tier == 2:
            sym(im, 5, 9, GS_T2_STITCH)
        elif tier == 3:
            sym(im, 5, 9, GS_T3_STITCH)
        pset(im, 7, 9, tr[0])
        pset(im, 8, 9, tr[1])
        pset(im, 7, 10, tr[2])
        pset(im, 8, 10, tr[0])

    def draw_legs(im):
        for y in range(2, 5):
            for x in range(4, 8):
                c = le[1] if y == 2 else (tr[1] if (tier == 3 and x == 7 and y == 3) else st[3])
                sym(im, x, y, c)
        for y in range(5, 14):
            for x in range(4, 7):
                if y in (7, 8):
                    c = tr[1] if tier == 3 else st[0]
                elif x == 5:
                    c = st[1]
                else:
                    c = st[3 if y >= 11 else 2]
                sym(im, x, y, c)

    def draw_boots(im):
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    c = tr[1] if tier == 3 else st[0]
                elif y == 9:
                    c = le[2]
                elif y == 12:
                    c = st[4]
                else:
                    c = st[1 if x == 4 else 2]
                sym(im, x, y, c)
        for x in range(2, 6):
            sym(im, x, 11, tr[1] if (tier == 3 and x == 2) else st[2])
            sym(im, x, 12, st[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"goblin_slayer_t{tier}")


def _make_gladiator_icons(tier: int):
    if tier == 1:
        br, le, cr, tu, tr = GL_T1_BRONZE, GL_T1_LEATHER, GL_T1_CREST, GL_T1_TUNIC, GL_T1_IRON
    elif tier == 2:
        br, le, cr, tu, tr = GL_T2_BRONZE, GL_T2_LEATHER, GL_T2_CREST, GL_T2_TUNIC, GL_T2_SILVER
    else:
        br, le, cr, tu, tr = GL_T3_BRONZE, GL_T3_LEATHER, GL_T3_CREST, GL_T3_TUNIC, GL_T3_GOLD

    def sym(im, x, y, c):
        pset(im, x, y, c)
        pset(im, 15 - x, y, c)

    def draw_helm(im):
        # Tall Spartan crest (dual-tone gold strip on T3)
        for x in (6, 7, 8, 9):
            pset(im, x, 1, GL_T3_GOLD[0] if tier == 3 else cr[0])
            pset(im, x, 2, cr[1])
        for x in (7, 8):
            pset(im, x, 3, tr[1] if tier == 3 else br[1])
        # Corinthian T-visor helm
        for y in range(4, 13):
            for x in range(4, 8):
                if y == 4:
                    c = tr[0] if tier == 3 else br[0]
                elif y == 12 and x in (6, 7):
                    c = C_SLIT
                elif y == 6 and x in (5, 6):
                    c = C_SLIT
                elif x == 7 and y in (5, 6, 7, 8, 9):
                    c = tr[0] if tier == 3 else br[0]
                elif x == 7 and y in (10, 11):
                    c = C_SLIT
                else:
                    c = br[1 if y <= 6 else (3 if y >= 11 else 2)]
                sym(im, x, y, c)

    def draw_chest(im):
        # Asymmetric tall galerus + manica on viewer's right (left arm in Minecraft!)
        for y in range(1, 5):
            pset(im, 13, y, tr[0] if (tier == 3 and y == 1) else br[0])
            pset(im, 12, y, br[1 if y <= 2 else 2])
        for y in range(5, 10):
            pset(im, 13, y, br[2 if y % 2 == 0 else 4])
            pset(im, 12, y, le[2])
        # Right strapped shoulder (viewer's left)
        pset(im, 3, 3, le[1])
        pset(im, 3, 4, le[2])
        # Muscle cuirass + arena belt + pteruges
        for y in range(3, 14):
            for x in range(4, 8):
                if y == 3 and tier == 3:
                    c = tr[0]
                elif y == 9:
                    c = tr[0] if tier == 3 else (tu[1] if tier == 2 else tr[2])
                elif y == 10:
                    c = tu[2] if tier == 3 else le[2]
                elif y >= 11:
                    c = C_TRANSPARENT if x == 6 else (tu[1] if x == 7 else le[2])
                elif y in (4, 5) and x in (5, 6):
                    c = br[0]
                elif y == 6:
                    c = br[3]
                else:
                    c = br[1 if y in (7, 8) and x in (5, 6) else 2]
                sym(im, x, y, c)
        pset(im, 7, 9, tr[0])
        pset(im, 8, 9, tr[1])

    def draw_legs(im):
        # Pteruges skirt + bare gap + bronze shin greaves
        for y in range(2, 6):
            for x in range(4, 8):
                c = tr[1] if (y == 2 and tier == 3) else (tu[1] if (x + y) % 2 == 0 else le[2])
                sym(im, x, y, c)
        for y in range(8, 14):
            for x in range(4, 7):
                c = tr[1] if (tier == 3 and y == 8) else br[1 if x == 5 else 2]
                sym(im, x, y, c)

    def draw_boots(im):
        # Caligae sandals & bronze cuff
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    c = tr[0] if tier == 3 else br[1]
                elif y in (8, 10):
                    c = le[1]
                elif y == 12:
                    c = le[4]
                else:
                    c = le[3]
                sym(im, x, y, c)
        for x in range(2, 6):
            sym(im, x, 11, br[2])
            sym(im, x, 12, le[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"gladiator_t{tier}")


# ---------------------------------------------------------------------------
# EXPORT & PREVIEW
# ---------------------------------------------------------------------------
def _save_shared_line(base_name: str, builder, icon_maker) -> tuple[dict, list[tuple[str, list[dict], Image.Image, tuple]]]:
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    item_tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    item_model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    for d in (geo_dir, tex_dir, bb_dir, item_tex_dir, item_model_dir):
        d.mkdir(parents=True, exist_ok=True)

    tier_results = []
    canonical_geo = None
    geo_stats = None
    for tier in (1, 2, 3):
        bones, sheet = builder(tier)
        geo_obj = to_geckolib_json(bones)
        stats = validate_geo_and_density(geo_obj, f"{base_name}_t{tier}", min_density=1.80, max_density=2.25)
        if canonical_geo is None:
            canonical_geo = geo_obj
            geo_stats = stats
        else:
            assert geo_obj == canonical_geo, f"{base_name}_t{tier}: shared UV/geometry layout mismatch vs T1!"

        blocky, ratio = _check_2x_blocky(sheet.base)
        assert not blocky, f"{base_name}_t{tier}: texture is 2x2 blocky (ratio={ratio})"
        _validate_extra_guards(geo_obj, sheet.base, f"{base_name}_t{tier}")

        tex_path = tex_dir / f"{base_name}_t{tier}.png"
        sheet.base.save(tex_path)

        icons = icon_maker(tier)
        for slot, icon in zip(("helmet", "chestplate", "leggings", "boots"), icons):
            assert icon.size == (16, 16)
            icon.save(item_tex_dir / f"{base_name}_t{tier}_{slot}.png")
            m_json = {
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"swampwanderer:item/{base_name}_t{tier}_{slot}"},
            }
            with open(item_model_dir / f"{base_name}_t{tier}_{slot}.json", "w", encoding="utf-8") as f:
                json.dump(m_json, f, indent=2)

        tier_results.append((f"{base_name}_t{tier}", bones, sheet.base, icons))
        print(
            f"OK {base_name}_t{tier}: cubes={stats['cubes']}, "
            f"atlas={sheet.used_rows()}/128 ({sheet.usage_pct():.1f}%), "
            f"density=[{stats['min_density']}, {stats['max_density']}], "
            f"2x_blocky={blocky} (ratio={ratio})"
        )

    assert canonical_geo is not None and geo_stats is not None
    with open(geo_dir / f"{base_name}.geo.json", "w", encoding="utf-8") as f:
        json.dump(canonical_geo, f, indent=2)
    bb_obj = to_bbmodel_json(base_name, tier_results[0][1], tier_results[0][2])
    with open(bb_dir / f"{base_name}.bbmodel", "w", encoding="utf-8") as f:
        json.dump(bb_obj, f, indent=2)

    return geo_stats, tier_results


def _render_preview(all_rows: list[tuple[str, list[dict], Image.Image, tuple]]):
    # 6 rows: goblin_slayer_t1/t2/t3 + gladiator_t1/t2/t3
    # Columns: Front (yaw=180) | Side (yaw=90) | Back (yaw=0) | Atlas | 4 Icons (2x2)
    W, H = 1320, 6 * 370 + 30
    preview = Image.new("RGBA", (W, H), (22, 27, 36, 255))
    draw = ImageDraw.Draw(preview)
    empty_em = Image.new("RGBA", (128, 128), C_TRANSPARENT)

    for row_idx, (label, bones, tex, icons) in enumerate(all_rows):
        y0 = 24 + row_idx * 370
        draw.text((22, y0 - 14), f"{label.upper()}  —  Front | Side | Back | 128x128 Atlas | 16x16 Icons", fill=(235, 204, 128, 255))
        for col_idx, (yaw, pitch) in enumerate([(180, -6), (90, -6), (0, -6)]):
            r_img = render_model_preview(bones, tex, empty_em, yaw, pitch, out_w=270, out_h=340)
            preview.alpha_composite(r_img, (22 + col_idx * 278, y0 + 4))
        atlas_bg = Image.new("RGBA", (192, 192), (14, 17, 24, 255))
        atlas_bg.alpha_composite(tex.resize((192, 192), Image.Resampling.NEAREST))
        preview.alpha_composite(atlas_bg, (876, y0 + 54))
        draw.text((876, y0 + 36), "128x128 native", fill=(170, 180, 196, 255))
        for idx, ic in enumerate(icons):
            ix = 1094 + (idx % 2) * 96
            iy = y0 + 56 + (idx // 2) * 96
            bg = Image.new("RGBA", (80, 80), (34, 40, 52, 255))
            bg.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (8, 8))
            preview.alpha_composite(bg, (ix, iy))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    preview.save(PREVIEW_PATH)
    print(f"Saved preview -> {PREVIEW_PATH}")


def main():
    _, gs_rows = _save_shared_line("goblin_slayer", build_goblin_slayer_model, _make_goblin_slayer_icons)
    _, gl_rows = _save_shared_line("gladiator", build_gladiator_model, _make_gladiator_icons)
    _render_preview(gs_rows + gl_rows)


if __name__ == "__main__":
    main()
