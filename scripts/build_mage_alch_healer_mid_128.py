#!/usr/bin/env python3
"""
Builds native 128x128 (uniform ~2 px/unit) mid-game armor assets (NO emissive _e.png masks):
  1. plague_alchemist (T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons)
  2. sanctuary_healer (T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons)

Reuses scripts/mage_armor_128_lib.py without modifying it.
Renders a multi-angle preview PNG (front / side / back + enlarged 16x16 icons + 128x128 atlas)
to the caller's artifact directory.
"""

from __future__ import annotations

import json
import math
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
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\mage_alch_healer_mid_preview.png"
)


# ---------------------------------------------------------------------------
# Deterministic micro-shading helpers (clean 128x128 texture, zero 2x blockiness)
# ---------------------------------------------------------------------------
def _hash2(x: int, y: int, seed: int = 0) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def _clamp_ramp(ramp, val: float):
    idx = int(round(val))
    return ramp[max(0, min(len(ramp) - 1, idx))]


def shade_cloth(
    sheet: TextureSheet128,
    rect,
    ramp,
    mode: str = "vertical",
    ao_top: bool = True,
    ao_bottom: bool = True,
    seed: int = 7,
):
    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            tone = 1.65 + v * 1.95
            if mode == "crown":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.6 - v * 1.4) * math.pi) * 0.65
                tone = 1.35 + v * 1.45 + dx * 0.65 - fold
            elif mode == "hood_side":
                diag = u * 1.6 - v * 1.15
                fold = math.sin(diag * math.pi * 1.45) * 0.75
                tone = 1.40 + v * 1.40 + u * 0.45 - fold
            elif mode == "hood_back":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.2 - v * 1.4) * math.pi) * 0.75
                tone = 1.45 + v * 1.55 + dx * 0.45 - fold
            elif mode == "robe":
                drape = math.sin((u * 3.0 + math.sin(v * math.pi) * 0.16) * math.pi) * 0.68
                tone = 1.55 + v * 1.65 - drape
            elif mode == "radial":
                dx = (rx - cx) / max(1.0, cx)
                dy = (ry - (h - 1) * 0.5) / max(1.0, (h - 1) * 0.5)
                dist = math.sqrt(dx * dx + dy * dy)
                tone = 1.2 + dist * 2.2
            else:
                wave = math.sin((u * 2.2 + math.sin(v * math.pi) * 0.22) * math.pi) * 0.58
                tone -= wave

            hv = _hash2(rx, ry, seed)
            if hv < 28:
                tone += 0.36
            elif hv > 228:
                tone -= 0.34
            if ry % 2 == 1 and w >= 6 and hv < 80:
                tone += 0.16

            if ao_top and h >= 6 and ry == 0:
                tone = max(tone, len(ramp) - 1.5)
            if ao_bottom and h >= 6 and ry == h - 1:
                tone = max(tone, len(ramp) - 1.3)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def shade_leather(sheet: TextureSheet128, rect, ramp, stitched: bool = True, seed: int = 19):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            sheen = math.sin((u * 0.85 + v * 0.65) * math.pi) * 0.78
            crease = math.sin((v * 2.8 + u * 0.6) * math.pi) * 0.32
            tone = 2.35 + v * 1.35 - sheen + crease
            hv = _hash2(rx, ry, seed)
            if hv < 30:
                tone += 0.48
            elif hv > 226:
                tone -= 0.42
            if w >= 5 and h >= 5:
                if rx == 0 or rx == w - 1 or ry == h - 1:
                    tone = len(ramp) - 1
                elif ry == 0:
                    tone = max(tone, len(ramp) - 2)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))
    if stitched and w >= 7 and h >= 8:
        for ry in range(2, h - 2, 3):
            sheet.set_px(rect, 1, ry, ramp[0])
            sheet.set_px(rect, w - 2, ry, ramp[0])


def shade_metal(sheet: TextureSheet128, rect, ramp, ridge: bool = False, seed: int = 31):
    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            band = math.sin(((u * 0.9 + v * 1.05) - 0.1) * math.pi * 1.5)
            tone = 2.6 - band * 1.25 + (v - 0.38) * 0.85
            if ridge and w >= 4:
                dist_c = abs(rx - cx) / max(1.0, cx)
                tone = 1.0 + dist_c * 2.5 + v * 0.7
            hv = _hash2(rx, ry, seed)
            if hv < 32:
                tone += 0.45
            elif hv > 224:
                tone -= 0.45
            if w >= 3 and h >= 3:
                if ry == h - 1 or rx == w - 1:
                    tone = len(ramp) - 1
                elif ry == 0:
                    tone = min(tone, 0.7 if u < 0.75 else 1.8)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def mirror_rect_from(sheet: TextureSheet128, src_rect, dst_rect):
    """Copies src_rect horizontally mirrored into dst_rect (keeps east/west front edge aligned to -Z)."""
    _, _, w, h = src_rect
    assert dst_rect[2] == w and dst_rect[3] == h
    for ry in range(h):
        for rx in range(w):
            sheet.set_px(dst_rect, w - 1 - rx, ry, sheet.get_px(src_rect, rx, ry))


def paint_vial(sheet: TextureSheet128, rect, cork_ramp, glass_hi, liquid_ramp):
    """Paints a crisp non-emissive glass potion vial onto a 2x6 (or wider) rect."""
    _, _, w, h = rect
    for ry in range(h):
        for rx in range(w):
            if ry == 0:
                col = cork_ramp[0 if rx == 0 else 2]
            elif ry == 1:
                col = glass_hi if rx == 0 else liquid_ramp[3]
            elif ry == h - 1:
                col = liquid_ramp[3]
            else:
                if rx == 0 and ry == 2:
                    col = glass_hi
                elif rx == 0:
                    col = liquid_ramp[0]
                elif rx == w - 1:
                    col = liquid_ramp[2 if ry < h - 2 else 3]
                else:
                    col = liquid_ramp[1]
            sheet.set_px(rect, rx, ry, col)


def is_2x_blocky(img: Image.Image) -> tuple[bool, float]:
    w, h = img.size
    assert (w, h) == (128, 128)
    px = img.load()
    total = 0
    same = 0
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            c00, c10, c01, c11 = px[x, y], px[x + 1, y], px[x, y + 1], px[x + 1, y + 1]
            if c00[3] < 16 and c10[3] < 16 and c01[3] < 16 and c11[3] < 16:
                continue
            total += 1
            if c00 == c10 == c01 == c11:
                same += 1
    frac = same / max(1, total)
    return (frac >= 0.98, frac)


def validate_strict_guardrails(geo_obj: dict, name: str, head_core_max_x: float, shoulder_min_abs_x: float):
    stats = validate_geo_and_density(geo_obj, name, min_density=1.80, max_density=2.25)
    g0 = geo_obj["minecraft:geometry"][0]
    leg_ymax = 0.0
    for b in g0["bones"]:
        bname = b["name"]
        if bname in ("armorLeftLeg", "armorRightLeg", "armorLeftBoot", "armorRightBoot"):
            for ci, c in enumerate(b.get("cubes", [])):
                ymax = c["origin"][1] + c["size"][1] + c.get("inflate", 0.0)
                leg_ymax = max(leg_ymax, ymax)
                assert ymax <= 12.001, f"{name} {bname}[{ci}]: Y_max={ymax:.3f} > 12.0!"
    clearance = shoulder_min_abs_x - head_core_max_x
    assert clearance >= 0.25, (
        f"{name}: shoulder clearance {clearance:.3f}u < 0.25u "
        f"(shoulder |X|={shoulder_min_abs_x:.3f}, head |X|={head_core_max_x:.3f})"
    )
    stats["leg_ymax"] = round(leg_ymax, 3)
    stats["shoulder_clearance"] = round(clearance, 3)
    return stats


def write_icon_and_model(name: str, slot: str, icon: Image.Image):
    item_tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    item_model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    item_tex_dir.mkdir(parents=True, exist_ok=True)
    item_model_dir.mkdir(parents=True, exist_ok=True)
    assert icon.size == (16, 16)
    icon.save(item_tex_dir / f"{name}_{slot}.png")
    m_json = {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"swampwanderer:item/{name}_{slot}"},
    }
    with open(item_model_dir / f"{name}_{slot}.json", "w", encoding="utf-8") as f:
        json.dump(m_json, f, indent=2)


# ===========================================================================
# 1. PLAGUE ALCHEMIST (Mid-game Alchemist T1 / T2 / T3 — SHARED GEO + BBMODEL)
# ===========================================================================
PLAGUE_PALETTES = {
    1: {
        # Weathered dark-moss cloth, rough brown leather, dull iron buckles, grey-bone beak
        "coat": (
            (92, 108, 84, 255),
            (72, 86, 66, 255),
            (54, 66, 50, 255),
            (38, 48, 36, 255),
            (25, 32, 24, 255),
            (15, 20, 15, 255),
        ),
        "hat": (
            (72, 74, 68, 255),
            (56, 58, 52, 255),
            (42, 44, 39, 255),
            (30, 31, 28, 255),
            (20, 21, 19, 255),
            (12, 13, 12, 255),
        ),
        "leather": (
            (124, 90, 62, 255),
            (98, 69, 46, 255),
            (74, 51, 34, 255),
            (54, 36, 24, 255),
            (36, 24, 15, 255),
            (22, 14, 9, 255),
        ),
        "beak": (
            (182, 178, 166, 255),
            (148, 144, 133, 255),
            (116, 112, 103, 255),
            (84, 80, 74, 255),
            (54, 51, 47, 255),
            (32, 30, 28, 255),
        ),
        "metal": (
            (152, 156, 160, 255),
            (118, 122, 126, 255),
            (86, 90, 94, 255),
            (58, 62, 65, 255),
            (36, 39, 42, 255),
        ),
        "lens": (
            (114, 148, 138, 255),
            (62, 92, 86, 255),
            (30, 50, 48, 255),
            (14, 24, 24, 255),
        ),
        "vial": (
            (182, 224, 174, 255),
            (126, 176, 118, 255),
            (84, 132, 80, 255),
            (52, 86, 52, 255),
            (28, 48, 28, 255),
        ),
        "glass_hi": (212, 226, 218, 255),
        "trim_hi": (146, 150, 154, 255),
        "trim_mid": (94, 98, 102, 255),
    },
    2: {
        # Richer emerald-moss coat, brass/copper goggle rims & buckles, clearer potion vials
        "coat": (
            (84, 128, 92, 255),
            (60, 98, 70, 255),
            (42, 72, 52, 255),
            (28, 50, 36, 255),
            (18, 34, 25, 255),
            (11, 20, 15, 255),
        ),
        "hat": (
            (66, 78, 70, 255),
            (48, 58, 52, 255),
            (34, 42, 38, 255),
            (24, 30, 27, 255),
            (15, 20, 18, 255),
            (9, 12, 11, 255),
        ),
        "leather": (
            (138, 92, 58, 255),
            (108, 69, 42, 255),
            (82, 51, 30, 255),
            (58, 35, 20, 255),
            (38, 22, 13, 255),
            (22, 13, 8, 255),
        ),
        "beak": (
            (204, 198, 180, 255),
            (168, 162, 146, 255),
            (132, 126, 112, 255),
            (94, 89, 78, 255),
            (60, 56, 50, 255),
            (34, 32, 29, 255),
        ),
        "metal": (
            (218, 170, 108, 255),
            (178, 126, 70, 255),
            (136, 90, 46, 255),
            (92, 58, 28, 255),
            (54, 32, 16, 255),
        ),
        "lens": (
            (138, 196, 176, 255),
            (66, 126, 112, 255),
            (28, 68, 62, 255),
            (12, 32, 30, 255),
        ),
        "vial": (
            (196, 236, 206, 255),
            (114, 196, 134, 255),
            (68, 148, 92, 255),
            (38, 96, 58, 255),
            (20, 56, 34, 255),
        ),
        "glass_hi": (228, 244, 238, 255),
        "trim_hi": (212, 164, 102, 255),
        "trim_mid": (146, 98, 52, 255),
    },
    3: {
        # Dark moss-plum coat + brass-gold trim on hat & beak, vibrant non-emissive green vials
        "coat": (
            (84, 116, 98, 255),
            (60, 84, 74, 255),
            (46, 52, 62, 255),
            (36, 34, 48, 255),
            (24, 22, 34, 255),
            (14, 13, 21, 255),
        ),
        "hat": (
            (72, 66, 78, 255),
            (52, 46, 58, 255),
            (36, 32, 42, 255),
            (24, 21, 30, 255),
            (16, 13, 20, 255),
            (10, 8, 13, 255),
        ),
        "leather": (
            (118, 72, 66, 255),
            (92, 52, 48, 255),
            (68, 36, 34, 255),
            (48, 24, 24, 255),
            (31, 15, 16, 255),
            (18, 9, 10, 255),
        ),
        "beak": (
            (218, 210, 192, 255),
            (182, 174, 156, 255),
            (142, 134, 118, 255),
            (100, 94, 82, 255),
            (64, 59, 51, 255),
            (36, 33, 28, 255),
        ),
        "metal": (
            (238, 208, 128, 255),
            (204, 164, 82, 255),
            (158, 120, 52, 255),
            (108, 78, 30, 255),
            (64, 44, 16, 255),
        ),
        "lens": (
            (168, 224, 184, 255),
            (74, 158, 114, 255),
            (32, 86, 62, 255),
            (14, 40, 30, 255),
        ),
        "vial": (
            (212, 248, 196, 255),
            (116, 218, 112, 255),
            (64, 170, 74, 255),
            (34, 110, 48, 255),
            (18, 62, 28, 255),
        ),
        "glass_hi": (238, 250, 240, 255),
        "trim_hi": (236, 202, 116, 255),
        "trim_mid": (166, 128, 56, 255),
    },
}


def build_plague_alchemist_model(tier: int):
    """Allocates EVERY box in identical order across T1/T2/T3 so 1 shared .geo.json fits all 3 PNGs."""
    pal = PLAGUE_PALETTES[tier]
    coat = pal["coat"]
    hat = pal["hat"]
    leather = pal["leather"]
    beak = pal["beak"]
    metal = pal["metal"]
    lens = pal["lens"]
    vial = pal["vial"]
    glass_hi = pal["glass_hi"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]
    sheet = TextureSheet128()

    # Allocate largest boxes FIRST for clean, dense 128x128 packing
    # 1. Wide-brimmed hat brim (30x2x30, shared caps/sides/back)
    brim_uvs = sheet.alloc_symmetric_box(30, 2, 30, share_caps=True, share_sides=True, share_back=True)
    shade_cloth(sheet, brim_uvs["up"], hat, mode="radial", ao_top=False, ao_bottom=False, seed=11)
    # Dark outer edge shadow + subtle inner crown seam
    sheet.border_rect(brim_uvs["up"], hat[5])
    if tier == 3:
        sheet.border_rect(brim_uvs["up"], trim_mid)
        for i in range(1, 29, 2):
            sheet.set_px(brim_uvs["up"], i, 1, trim_hi)
            sheet.set_px(brim_uvs["up"], i, 28, trim_hi)
            sheet.set_px(brim_uvs["up"], 1, i, trim_hi)
            sheet.set_px(brim_uvs["up"], 28, i, trim_hi)
    elif tier == 2:
        for i in range(2, 28):
            sheet.set_px(brim_uvs["up"], i, 1, trim_mid)
            sheet.set_px(brim_uvs["up"], i, 28, trim_mid)
    # Hat crown recess shadow
    for ry in range(6, 24):
        for rx in range(6, 24):
            sheet.set_px(brim_uvs["up"], rx, ry, hat[5])
    for f in ("north", "east"):
        r = brim_uvs[f]
        shade_cloth(sheet, r, hat, mode="vertical", ao_top=False, ao_bottom=False, seed=13)
        sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else hat[1]), 1, 29)
        sheet.hline(r, 1, hat[5])

    # 2. Hat crown (20x8x20, share_caps=True, share_sides=False, share_back=False)
    crown_uvs = sheet.alloc_symmetric_box(20, 8, 20, share_caps=True, share_sides=False, share_back=False)
    shade_cloth(sheet, crown_uvs["up"], hat, mode="crown", ao_top=True, ao_bottom=True, seed=17)
    for f in ("north", "south", "east"):
        r = crown_uvs[f]
        shade_cloth(sheet, r, hat, mode="crown", ao_top=True, ao_bottom=True, seed=19 if f == "north" else 23)
        # Stitched leather hatband along bottom of crown (ry=5..7)
        sheet.fill_rect(r, 0, 5, 20, 8, leather[3])
        sheet.hline(r, 5, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1]), 0, 20)
        sheet.hline(r, 7, leather[5])
        if f == "north":
            # Front brass/iron/gold hatband buckle
            sheet.fill_rect(r, 7, 4, 13, 8, metal[2])
            sheet.hline(r, 4, metal[0], 7, 13)
            sheet.vline(r, 7, metal[0], 4, 8)
            sheet.fill_rect(r, 8, 5, 12, 7, leather[5])
            sheet.set_px(r, 9, 6, metal[0])
            if tier == 3:
                sheet.set_px(r, 6, 6, vial[1])
                sheet.set_px(r, 13, 6, vial[1])
    mirror_rect_from(sheet, crown_uvs["east"], crown_uvs["west"])

    # 3. Closed plague mask + dark hood head core (18x18x18, ALL faces allocated separately so east/west stay -Z aligned)
    helm_uvs = sheet.alloc_box(18, 18, 18)
    sheet.fill_face(helm_uvs["up"], hat[4])
    sheet.fill_face(helm_uvs["down"], leather[5])

    # North face: CLOSED plague-doctor leather cowl + bone mask + round dark-glass goggles!
    hn = helm_uvs["north"]
    shade_leather(sheet, hn, leather, stitched=False, seed=29)
    # Dark cowl wrapping forehead/cheeks
    sheet.fill_rect(hn, 0, 0, 18, 5, hat[3])
    sheet.hline(hn, 0, hat[5])
    sheet.hline(hn, 4, leather[4])
    # Bone plague-mask face shield (lower-center oval)
    for ry in range(4, 17):
        half = 6 if ry <= 10 else (5 if ry <= 13 else 4)
        for rx in range(9 - half, 9 + half):
            tone = 1.6 + (ry - 4) * 0.16 + abs(rx - 8.5) * 0.24
            if rx == 9 - half or rx == 9 + half - 1 or ry == 16:
                tone = 4.6
            sheet.set_px(hn, rx, ry, _clamp_ramp(beak, tone))
    # Subtle center mask seam & brass-gold trim on T3
    for ry in range(5, 16):
        sheet.set_px(hn, 8, ry, trim_mid if tier == 3 else beak[4])
        sheet.set_px(hn, 9, ry, trim_hi if (tier == 3 and ry < 10) else beak[0])
    # Round dark-glass plague goggles (left & right eyes: centers ~(5, 8) and ~(12, 8))
    for cx, cy in ((5, 8), (12, 8)):
        for dy in range(-3, 4):
            for dx in range(-3, 4):
                d2 = dx * dx + dy * dy
                px, py = cx + dx, cy + dy
                if d2 <= 4:
                    # Dark tinted glass (NON-EMISSIVE!) with crisp diagonal specular glint
                    if (dx, dy) in ((-1, -1), (-1, 0)):
                        col = lens[0]
                    elif d2 <= 1:
                        col = lens[1]
                    elif dy <= 0:
                        col = lens[2]
                    else:
                        col = lens[3]
                    sheet.set_px(hn, px, py, col)
                elif d2 <= 8:
                    # Riveted iron / brass / gold goggle rim
                    col = metal[0] if (dx + dy <= -1) else (metal[1] if dx + dy <= 1 else metal[3])
                    sheet.set_px(hn, px, py, col)
    # Dark leather bridge connecting the goggles
    sheet.fill_rect(hn, 7, 7, 11, 9, metal[2])
    sheet.hline(hn, 7, metal[0], 8, 10)
    # Lower mask chin strap rivets
    for rx in (3, 14):
        sheet.set_px(hn, rx, 13, metal[1])
        sheet.set_px(hn, rx, 14, metal[3])

    # East side (u=0 = +Z back, u=17 = -Z front): dark hood back + leather goggle strap + side edge of mask
    he = helm_uvs["east"]
    shade_cloth(sheet, he, hat, mode="hood_side", ao_top=True, ao_bottom=True, seed=31)
    # Leather goggle strap wrapping around head
    sheet.fill_rect(he, 0, 7, 18, 10, leather[4])
    sheet.hline(he, 7, leather[1], 0, 17)
    sheet.hline(he, 9, leather[5])
    # Side brass/iron adjustment buckle
    sheet.fill_rect(he, 7, 6, 10, 11, metal[2])
    sheet.hline(he, 6, metal[0], 7, 10)
    sheet.fill_rect(he, 8, 7, 9, 10, leather[5])
    # Pale bone mask wrap hugging the FRONT edge (u=14..17)
    for ry in range(5, 17):
        for rx in range(14, 18):
            sheet.set_px(he, rx, ry, beak[1 if rx == 17 else (2 if rx == 16 else 4)])
    # Small goggle rim side protrusion right at u=16..17, ry=6..11
    sheet.fill_rect(he, 16, 6, 18, 11, metal[2])
    sheet.vline(he, 17, metal[0], 6, 10)
    sheet.vline(he, 16, metal[4], 6, 11)
    mirror_rect_from(sheet, he, helm_uvs["west"])

    # South back: draped leather/cloth hood back + goggle strap clasp
    hs = helm_uvs["south"]
    shade_cloth(sheet, hs, hat, mode="hood_back", ao_top=True, ao_bottom=True, seed=37)
    sheet.fill_rect(hs, 0, 7, 18, 10, leather[4])
    sheet.hline(hs, 7, leather[1], 1, 17)
    sheet.fill_rect(hs, 7, 6, 11, 11, metal[2])
    sheet.hline(hs, 6, metal[0], 7, 11)
    sheet.fill_rect(hs, 8, 8, 10, 9, leather[5])
    if tier == 3:
        sheet.hline(hs, 16, trim_mid, 1, 17)
        sheet.hline(hs, 15, trim_hi, 3, 15)

    # 4. Coat torso (17x26x9, share_back=False)
    coat_uvs = sheet.alloc_symmetric_box(17, 26, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(coat_uvs["up"], hat[5])
    for f in ("north", "south", "east"):
        r = coat_uvs[f]
        cw = r[2]
        shade_cloth(sheet, r, coat, mode="robe", ao_top=True, ao_bottom=True, seed=41 if f == "north" else 43)
        if f == "north":
            # High-necked dark leather alchemist apron / coat front panel
            for ry in range(6, 26):
                for rx in range(4, 13):
                    sheet.set_px(r, rx, ry, leather[3 if rx in (4, 12) else 2])
            # Center buttoned placket & stitching
            sheet.vline(r, 8, leather[5], 0, 26)
            for ry in range(6, 24, 3):
                sheet.set_px(r, 7, ry, metal[0])
                sheet.set_px(r, 9, ry, metal[2])
            # Diagonal leather bandolier strap with tiny corked glass vials (non-emissive!)
            for ry in range(4, 19):
                bx = 1 + int(ry * 0.8)
                for dx in (0, 1):
                    if 0 <= bx + dx < cw:
                        sheet.set_px(r, bx + dx, ry, leather[4 if dx == 0 else 1])
            for vx, vy in ((5, 9), (8, 12), (11, 15)):
                sheet.set_px(r, vx, vy, leather[0])
                sheet.set_px(r, vx, vy + 1, glass_hi)
                sheet.set_px(r, vx, vy + 2, vial[1])
                sheet.set_px(r, vx, vy + 3, vial[3])
            # Tier coat trim lines
            if tier >= 2:
                sheet.vline(r, 4, trim_mid if tier == 2 else trim_hi, 8, 25)
                sheet.vline(r, 12, trim_mid if tier == 2 else trim_hi, 8, 25)
            if tier == 3:
                sheet.vline(r, 5, hat[4], 8, 25)
                sheet.vline(r, 11, hat[4], 8, 25)
        elif f == "south":
            # Tailored rear seam & cross-back bandolier strap
            sheet.vline(r, 8, coat[5], 0, 26)
            for ry in range(4, 19):
                bx = 14 - int(ry * 0.8)
                for dx in (0, 1):
                    if 0 <= bx + dx < cw:
                        sheet.set_px(r, bx + dx, ry, leather[4 if dx == 0 else 1])
            if tier == 3:
                sheet.vline(r, 7, trim_mid, 9, 25)
                sheet.vline(r, 9, trim_mid, 9, 25)
        # Waist belt shadow under 3D belt
        sheet.hline(r, 18, coat[5])
        sheet.hline(r, 23, coat[5])

    # 5. Short plague-doctor leather shoulder mantle (19x8x11, share_back=False)
    mantle_uvs = sheet.alloc_symmetric_box(19, 8, 11, share_caps=True, share_sides=True, share_back=False)
    shade_leather(sheet, mantle_uvs["up"], leather, stitched=False, seed=47)
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, hat[5])
    for f in ("north", "south", "east"):
        r = mantle_uvs[f]
        mw = r[2]
        shade_leather(sheet, r, leather, stitched=(f != "east"), seed=53 if f == "north" else 59)
        # Scalloped darker hem edge + tier trim
        sheet.hline(r, 7, leather[5])
        sheet.hline(r, 6, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1]), 1, mw - 1)
        if f == "north":
            # Front throat clasp with twin metal plates
            sheet.fill_rect(r, 7, 2, 12, 5, metal[2])
            sheet.hline(r, 2, metal[0], 7, 12)
            sheet.fill_rect(r, 8, 3, 11, 4, leather[5])
            sheet.set_px(r, 9, 3, metal[0])
            # Slight collar V shadow
            sheet.fill_rect(r, 7, 0, 12, 2, hat[5])
        elif f == "south" and tier >= 2:
            sheet.set_px(r, 9, 4, trim_hi if tier == 3 else trim_mid)
            sheet.set_px(r, 8, 5, trim_mid)
            sheet.set_px(r, 10, 5, trim_mid)

    # 6. Legging coat waist skirt (18x8x10, sym)
    skirt_uvs = sheet.alloc_symmetric_box(18, 8, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(skirt_uvs["up"], coat[5])
    for f in ("north", "east"):
        r = skirt_uvs[f]
        shade_cloth(sheet, r, coat, mode="robe", ao_top=True, ao_bottom=True, seed=61)
        sheet.hline(r, 0, leather[5])
        if f == "north":
            sheet.vline(r, 8, leather[5], 0, 8)
            sheet.vline(r, 9, leather[3], 0, 8)
            if tier >= 2:
                sheet.vline(r, 7, trim_mid if tier == 2 else trim_hi, 1, 8)
                sheet.vline(r, 10, trim_mid if tier == 2 else trim_hi, 1, 8)
        sheet.hline(r, 7, trim_hi if tier == 3 else (trim_mid if tier == 2 else coat[5]))

    # 7. Leather utility belt (18x4x10, share_back=False)
    belt_uvs = sheet.alloc_symmetric_box(18, 4, 10, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(belt_uvs["up"], leather[5])
    for f in ("north", "south", "east"):
        r = belt_uvs[f]
        bw = r[2]
        shade_leather(sheet, r, leather, stitched=False, seed=67)
        sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1]), 0, bw)
        sheet.hline(r, 3, leather[5])
        if f == "north":
            sheet.fill_rect(r, 6, 0, 12, 4, metal[2])
            sheet.hline(r, 0, metal[0], 6, 12)
            sheet.vline(r, 6, metal[0], 0, 4)
            sheet.fill_rect(r, 7, 1, 11, 3, leather[5])
            sheet.set_px(r, 8, 2, metal[0])
            sheet.set_px(r, 9, 2, metal[1])
        elif f == "east":
            sheet.set_px(r, 4, 1, metal[1])
            sheet.set_px(r, 5, 2, metal[3])

    # 8. Alchemist arms (9x25x9, sym)
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], coat[4])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, coat, mode="vertical", ao_top=True, ao_bottom=True, seed=71 if f == "north" else 73)
        # Elbow leather patch band
        sheet.fill_rect(r, 0, 9, 9, 12, leather[3])
        sheet.hline(r, 9, leather[1], 1, 8)
        sheet.hline(r, 11, leather[5])
        # Heavy leather alchemist gauntlet covering lower arm & hand (ry=15..25)
        shade_leather(sheet, (r[0], r[1] + 15, 9, 10), leather, stitched=(f == "east"), seed=79)
        sheet.hline(r, 15, trim_hi if tier == 3 else (metal[1] if tier >= 2 else leather[1]))
        sheet.hline(r, 24, leather[5])
        sheet.set_px(r, 4, 18, metal[1])
        sheet.set_px(r, 4, 21, metal[2])

    # 9. Flared gauntlet cuffs (10x5x10, sym)
    cuff_uvs = sheet.alloc_symmetric_box(10, 5, 10, share_caps=True, share_sides=True, share_back=True)
    shade_leather(sheet, cuff_uvs["up"], leather, stitched=False, seed=83)
    for f in ("north", "east"):
        r = cuff_uvs[f]
        shade_leather(sheet, r, leather, stitched=False, seed=89)
        sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[0]), 0, 10)
        sheet.hline(r, 4, leather[5])
        sheet.set_px(r, 5, 2, metal[1])

    # 10. Small shoulder mantle caps (7x7x10, sym)
    sh_uvs = sheet.alloc_symmetric_box(7, 7, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, sh_uvs[f], leather, stitched=(f == "east"), seed=97)
        sheet.hline(sh_uvs[f], sh_uvs[f][3] - 1, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[5]))
        if f == "east":
            sheet.set_px(sh_uvs[f], 5, 2, metal[0])

    # 11. Legs: Lower coat panels over dark trousers (9x21x9, share_back=False, Y_max = 12.0!)
    leg_uvs = sheet.alloc_symmetric_box(9, 21, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], coat[5])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, coat, mode="robe", ao_top=True, ao_bottom=True, seed=101 if f == "north" else 103)
        if f == "north":
            # Open-front coat parting showing darker trousers underneath
            sheet.fill_rect(r, 0, 2, 2, 21, hat[4])
            sheet.vline(r, 2, trim_mid if tier >= 2 else leather[4], 1, 20)
        elif f == "east":
            sheet.vline(r, 4, leather[4], 0, 21)
        # Decorative lower coat hem border
        sheet.fill_rect(r, 0, 17, 9, 21, leather[4])
        sheet.hline(r, 17, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1]), 0, 9)
        sheet.hline(r, 20, coat[5])

    # 12. Outer flared coat skirt panels on legs (2x16x10, sym, Y_max = 12.0!)
    flap_uvs = sheet.alloc_symmetric_box(2, 16, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = flap_uvs[f]
        shade_cloth(sheet, r, coat, mode="robe", ao_top=True, ao_bottom=True, seed=107)
        sheet.hline(r, r[3] - 1, leather[5])
        if f == "east":
            sheet.hline(r, r[3] - 2, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[2]), 1, 9)
            sheet.vline(r, 8, leather[3], 0, 14)

    # 13. Sturdy buckled alchemist boots (10x12x10, sym, Y_max = 6.0 <= 12.0)
    boot_uvs = sheet.alloc_symmetric_box(10, 12, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], leather[5])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_leather(sheet, r, leather, stitched=False, seed=109 if f == "north" else 113)
        # Folded leather top cuff
        sheet.fill_rect(r, 0, 0, 10, 3, leather[2])
        sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[0]), 1, 9)
        sheet.hline(r, 2, leather[5])
        # Ankle buckle strap
        sheet.fill_rect(r, 0, 6, 10, 8, leather[4])
        sheet.hline(r, 6, metal[2] if f == "north" else leather[1], 1, 9)
        sheet.set_px(r, 5 if f == "north" else 4, 6, metal[0])
        sheet.set_px(r, 5 if f == "north" else 4, 7, metal[3])
        # Heavy dark sole & toe cap
        sheet.fill_rect(r, 0, 10, 10, 12, hat[5])
        sheet.hline(r, 9, leather[4])

    # 14. 3D Plague Beak: base (6x5x6) + tapered tip (4x4x4)
    beak_base_uvs = sheet.alloc_symmetric_box(6, 5, 6, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = beak_base_uvs[f]
        shade_metal(sheet, r, beak, ridge=(f in ("up", "north")), seed=127)
        if f == "up" and tier == 3:
            sheet.vline(r, 2, trim_hi, 0, 6)
            sheet.vline(r, 3, trim_mid, 0, 6)
        elif f == "east":
            sheet.hline(r, 4, beak[5])
            sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else beak[0]), 0, 6)

    beak_tip_uvs = sheet.alloc_symmetric_box(4, 4, 4, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = beak_tip_uvs[f]
        shade_metal(sheet, r, beak, ridge=True, seed=131)
        if f == "north":
            # Dark nostril vents near tip base
            sheet.set_px(r, 1, 2, beak[5])
            sheet.set_px(r, 2, 2, beak[5])
        if tier == 3 and f in ("up", "north"):
            sheet.hline(r, 0, trim_hi, 0, 4)

    # 15. Rear leather alchemist satchel/kit pouch on belt (10x6x3, sym; paint buckle on BOTH north & south)
    pouch_uvs = sheet.alloc_symmetric_box(10, 6, 3, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, pouch_uvs[f], leather, stitched=(f == "north"), seed=137)
    sheet.hline(pouch_uvs["north"], 1, leather[5])
    sheet.fill_rect(pouch_uvs["north"], 4, 2, 6, 4, metal[1])
    sheet.set_px(pouch_uvs["north"], 4, 2, metal[0])

    # 16. 3D glass potion vials on front belt (2x6x2, sym, NON-EMISSIVE!)
    vial_uvs = sheet.alloc_symmetric_box(2, 6, 2, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(vial_uvs["up"], leather[1])
    for f in ("north", "east"):
        paint_vial(sheet, vial_uvs[f], leather, glass_hi, vial)

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], helm_uvs),
        make_geo_cube_128([-1.5, 24.6, -7.2], [3.0, 2.4, 2.8], beak_base_uvs),
        make_geo_cube_128([-0.95, 23.9, -9.3], [1.9, 1.8, 2.2], beak_tip_uvs),
        make_geo_cube_128([-7.5, 29.8, -7.5], [15.0, 0.75, 15.0], brim_uvs),
        make_geo_cube_128([-4.9, 30.5, -4.9], [9.8, 4.2, 9.8], crown_uvs),
    ]
    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.8, 4.7], coat_uvs),
        make_geo_cube_128([-4.75, 20.6, -2.75], [9.5, 3.8, 5.5], mantle_uvs),
        make_geo_cube_128([-4.6, 12.6, -2.6], [9.2, 2.0, 5.2], belt_uvs),
        make_geo_cube_128([-3.5, 11.6, -3.45], [1.0, 2.8, 1.0], vial_uvs),
        make_geo_cube_128([2.5, 11.6, -3.45], [1.0, 2.8, 1.0], vial_uvs),
        make_geo_cube_128([-2.5, 11.7, 2.2], [5.0, 2.8, 1.4], pouch_uvs),
    ]
    leg_torso_cubes = [
        make_geo_cube_128([-4.45, 11.1, -2.45], [8.9, 3.8, 4.9], skirt_uvs),
    ]
    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([-8.55, 14.0, -2.55], [4.9, 2.5, 5.1], cuff_uvs),
        make_geo_cube_128([-8.6, 20.8, -2.55], [3.4, 3.6, 5.1], sh_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([3.65, 14.0, -2.55], [4.9, 2.5, 5.1], cuff_uvs),
        make_geo_cube_128([5.2, 20.8, -2.55], [3.4, 3.6, 5.1], sh_uvs),
    ]
    rleg_cubes = [
        make_geo_cube_128([-4.35, 1.5, -2.35], [4.6, 10.5, 4.7], leg_uvs),
        make_geo_cube_128([-4.75, 4.2, -2.45], [0.8, 7.8, 4.9], flap_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([-0.25, 1.5, -2.35], [4.6, 10.5, 4.7], leg_uvs),
        make_geo_cube_128([3.95, 4.2, -2.45], [0.8, 7.8, 4.9], flap_uvs),
    ]
    rboot_cubes = [make_geo_cube_128([-4.5, 0.0, -2.5], [5.0, 6.0, 5.0], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.5, 0.0, -2.5], [5.0, 6.0, 5.0], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_plague_icons(tier: int):
    pal = PLAGUE_PALETTES[tier]
    coat = pal["coat"]
    hat = pal["hat"]
    leather = pal["leather"]
    beak = pal["beak"]
    metal = pal["metal"]
    lens = pal["lens"]
    vial = pal["vial"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]

    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        # Wide-brimmed plague-doctor hat crown
        for y in range(2, 6):
            for x in range(5, 11):
                col = leather[2] if y == 5 else hat[1 if y == 2 else 2]
                pset(im, x, y, col)
        pset(im, 7, 5, metal[0])
        pset(im, 8, 5, metal[2])
        # Wide brim
        for x in range(2, 14):
            pset(im, x, 6, trim_hi if (tier == 3 and x % 2 == 0) else (trim_mid if tier == 2 else hat[3]))
        # Closed plague mask + goggles + beak
        for y in range(7, 13):
            for x in range(4, 12):
                if y == 12 and x in (4, 11):
                    continue
                col = beak[1 if x in (7, 8) else 2] if (5 <= x <= 10 and y >= 8) else leather[3]
                pset(im, x, y, col)
        # Round goggles
        for gx in (5, 9):
            pset(im, gx, 8, metal[1])
            pset(im, gx + 1, 8, metal[0])
            pset(im, gx, 9, lens[0])
            pset(im, gx + 1, 9, lens[2])
        # Pointed beak silhouette protruding downward
        for y in range(10, 14):
            pset(im, 7, y, beak[0 if y <= 11 else 1])
            pset(im, 8, y, beak[2 if y <= 11 else 3])
        pset(im, 7, 14, trim_hi if tier == 3 else beak[3])

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y <= 5:
                    col = leather[2 if y == 4 else 3]  # shoulder mantle
                elif y == 9:
                    col = leather[4]
                elif x >= 6:
                    col = leather[2 if x == 6 else 3]  # apron
                else:
                    col = coat[1 if x == 4 else 2]
                put_sym(im, x, y, col)
        # Belt clasp & 2 green potion vials
        pset(im, 7, 9, metal[0])
        pset(im, 8, 9, metal[2])
        for vx in (5, 10):
            pset(im, vx, 9, leather[1])
            pset(im, vx, 10, vial[0])
            pset(im, vx, 11, vial[2])
        if tier >= 2:
            put_sym(im, 5, 6, trim_mid if tier == 2 else trim_hi)
            put_sym(im, 5, 7, trim_mid if tier == 2 else trim_hi)
        if tier == 3:
            put_sym(im, 3, 5, trim_hi)

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, leather[3] if y == 2 else coat[2])
        pset(im, 7, 2, metal[0])
        pset(im, 8, 2, metal[2])
        for y in range(5, 14):
            for x in range(4, 7):
                if y == 13:
                    col = trim_hi if tier == 3 else leather[3]
                elif y == 12:
                    col = leather[4]
                else:
                    col = coat[1 if x == 4 else (2 if x == 5 else 3)]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    col = trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1])
                elif y == 9 and x == 4:
                    col = metal[0]
                else:
                    col = leather[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, leather[4])
            put_sym(im, x, 12, hat[5])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"plague_alchemist_t{tier}")


# ===========================================================================
# 2. SANCTUARY HEALER (Mid-game Healer T1 / T2 / T3 — SHARED GEO + BBMODEL)
# ===========================================================================
HEALER_PALETTES = {
    1: {
        # Humble warm cream-linen cloth, muted dusty-plum stole, simple brass buckle
        "robe": (
            (236, 224, 200, 255),
            (214, 200, 174, 255),
            (186, 170, 146, 255),
            (150, 136, 116, 255),
            (110, 98, 84, 255),
            (72, 64, 54, 255),
        ),
        "plum": (
            (136, 108, 126, 255),
            (110, 84, 102, 255),
            (86, 64, 80, 255),
            (62, 46, 58, 255),
            (44, 31, 40, 255),
            (26, 18, 24, 255),
        ),
        "gold": (
            (214, 186, 118, 255),
            (178, 146, 82, 255),
            (138, 108, 54, 255),
            (96, 72, 34, 255),
            (58, 42, 18, 255),
        ),
        "leather": (
            (142, 104, 78, 255),
            (112, 80, 58, 255),
            (84, 58, 42, 255),
            (60, 40, 28, 255),
            (38, 25, 17, 255),
            (22, 14, 10, 255),
        ),
    },
    2: {
        # Crisp pearl-white robes, rich royal purple stole, clean gold trim
        "robe": (
            (244, 244, 242, 255),
            (224, 224, 220, 255),
            (196, 196, 194, 255),
            (160, 160, 162, 255),
            (118, 118, 124, 255),
            (76, 76, 84, 255),
        ),
        "plum": (
            (146, 86, 172, 255),
            (118, 64, 142, 255),
            (90, 46, 112, 255),
            (64, 30, 82, 255),
            (42, 18, 56, 255),
            (24, 10, 34, 255),
        ),
        "gold": (
            (244, 214, 122, 255),
            (214, 174, 76, 255),
            (170, 128, 46, 255),
            (118, 84, 26, 255),
            (70, 48, 14, 255),
        ),
        "leather": (
            (126, 86, 82, 255),
            (98, 64, 62, 255),
            (74, 46, 46, 255),
            (52, 31, 32, 255),
            (34, 19, 20, 255),
            (20, 11, 12, 255),
        ),
    },
    3: {
        # Luminous warm ivory-white + deep royal plum + detailed gold cross/ornament embroidery
        "robe": (
            (255, 252, 244, 255),
            (248, 243, 228, 255),
            (232, 224, 206, 255),
            (196, 186, 168, 255),
            (148, 138, 124, 255),
            (96, 88, 82, 255),
        ),
        "plum": (
            (138, 66, 148, 255),
            (108, 44, 118, 255),
            (80, 28, 90, 255),
            (56, 18, 64, 255),
            (36, 11, 44, 255),
            (20, 6, 26, 255),
        ),
        "gold": (
            (254, 232, 148, 255),
            (232, 192, 86, 255),
            (188, 142, 48, 255),
            (132, 92, 26, 255),
            (78, 52, 14, 255),
        ),
        "leather": (
            (116, 72, 84, 255),
            (88, 52, 64, 255),
            (64, 36, 46, 255),
            (44, 24, 32, 255),
            (28, 15, 20, 255),
            (16, 8, 12, 255),
        ),
    },
}


def build_sanctuary_healer_model(tier: int):
    """Allocates EVERY box in identical order across T1/T2/T3 so 1 shared .geo.json fits all 3 PNGs."""
    pal = HEALER_PALETTES[tier]
    robe = pal["robe"]
    plum = pal["plum"]
    gold = pal["gold"]
    leather = pal["leather"]
    sheet = TextureSheet128()

    # Shared transparent face pool for hood_d (down face stays 100% open!)
    tx, ty, _, _ = sheet.alloc_rect(18, 18)
    sheet.fill_face((tx, ty, 18, 18), C_TRANSPARENT)
    clear_18x18 = (tx, ty, 18, 18)

    # 1. Priestly hood (18x18x18, down=transparent, east/west SEPARATE for -Z front trim alignment!)
    hood_uvs = {
        "up": sheet.alloc_rect(18, 18),
        "down": clear_18x18,
        "north": sheet.alloc_rect(18, 18),
        "south": sheet.alloc_rect(18, 18),
        "east": sheet.alloc_rect(18, 18),
        "west": sheet.alloc_rect(18, 18),
    }
    shade_cloth(sheet, hood_uvs["up"], robe, mode="crown", ao_top=True, ao_bottom=True, seed=11)
    if tier >= 2:
        sheet.vline(hood_uvs["up"], 8, gold[1], 0, 18)
        sheet.vline(hood_uvs["up"], 9, plum[1], 0, 18)
    if tier == 3:
        sheet.hline(hood_uvs["up"], 16, gold[0], 2, 16)
        sheet.hline(hood_uvs["up"], 17, plum[2], 1, 17)

    # North face: OPEN TRANSPARENT window aligned to standard Minecraft 8x8 head!
    # For [9.0, 9.0, 9.0] cube (18x18), head sits at rx=1..16, ry=1..16 (eyes ~ry=8..11, mouth/chin ~ry=12..17).
    hn = hood_uvs["north"]
    shade_cloth(sheet, hn, robe, mode="crown", ao_top=True, ao_bottom=False, seed=13)
    for ry in range(18):
        if ry < 3:
            continue
        elif ry == 3:
            c0, c1 = 7, 11
        elif ry == 4:
            c0, c1 = 5, 13
        elif ry == 5:
            c0, c1 = 4, 14
        else:
            c0, c1 = 3, 15
        for rx in range(c0, c1):
            sheet.set_px(hn, rx, ry, C_TRANSPARENT)
        # Clean priestly inner hood trim framing the open face window
        for ex in (c0 - 1, c1):
            if 0 <= ex < 18:
                if tier == 1:
                    col = plum[1 if ry <= 7 else 2]
                elif tier == 2:
                    col = gold[0 if ry <= 8 else 1]
                else:
                    col = gold[0 if ry % 2 == 0 else 1]
                sheet.set_px(hn, ex, ry, col)
        for sx in (c0 - 2, c1 + 1):
            if 0 <= sx < 18:
                sheet.set_px(hn, sx, ry, plum[2 if tier >= 2 else 3])
    # Top arch cap trim pixels right above opening (ry=2)
    for rx in (7, 8, 9, 10):
        sheet.set_px(hn, rx, 2, gold[0] if tier >= 2 else plum[1])
    if tier == 3:
        sheet.set_px(hn, 8, 1, gold[0])
        sheet.set_px(hn, 9, 1, gold[0])

    # East side: u=0 = +Z back, u=17 = -Z front!
    he = hood_uvs["east"]
    shade_cloth(sheet, he, robe, mode="hood_side", ao_top=True, ao_bottom=True, seed=17)
    sheet.vline(he, 17, gold[0] if tier >= 2 else plum[1], 1, 18)
    sheet.vline(he, 16, plum[2 if tier >= 2 else 3], 1, 18)
    if tier == 3:
        for ry in range(3, 16, 3):
            sheet.set_px(he, 15, ry, gold[1])
    sheet.hline(he, 17, plum[3], 0, 16)
    mirror_rect_from(sheet, he, hood_uvs["west"])

    # South back: clean draped ivory hood with subtle plum & gold back embroidery
    hs = hood_uvs["south"]
    shade_cloth(sheet, hs, robe, mode="hood_back", ao_top=True, ao_bottom=True, seed=19)
    sheet.vline(hs, 8, plum[2], 1, 17)
    sheet.vline(hs, 9, plum[1], 1, 17)
    if tier >= 2:
        sheet.hline(hs, 16, gold[1], 1, 17)
    if tier == 3:
        for ry in range(4, 15, 2):
            sheet.set_px(hs, 8, ry, gold[0])
            sheet.set_px(hs, 9, ry, gold[1])

    # 2. Robe torso (17x26x9, share_back=False)
    robe_uvs = sheet.alloc_symmetric_box(17, 26, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(robe_uvs["up"], plum[4])
    for f in ("north", "south", "east"):
        r = robe_uvs[f]
        rw = r[2]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=True, seed=23 if f == "north" else 29)
        if f == "north":
            # Inner plum stole vertical bands flanking the center
            for ry in range(5, 26):
                for rx in (4, 5, 11, 12):
                    sheet.set_px(r, rx, ry, plum[2 if rx in (5, 11) else 3])
                if tier >= 2:
                    sheet.set_px(r, 3, ry, gold[1])
                    sheet.set_px(r, 13, ry, gold[1])
            # Center gold embroidered cross at chest (y=9..15)
            sheet.vline(r, 8, gold[0] if tier >= 2 else gold[2], 9, 16)
            sheet.hline(r, 11, gold[0] if tier >= 2 else gold[2], 6, 11)
            if tier == 3:
                sheet.set_px(r, 7, 10, gold[1])
                sheet.set_px(r, 9, 10, gold[1])
                sheet.set_px(r, 8, 8, gold[0])
        elif f == "south":
            # Clean plum center back panel
            for ry in range(6, 26):
                sheet.set_px(r, 8, ry, plum[2])
                if tier >= 2:
                    sheet.set_px(r, 7, ry, gold[2])
                    sheet.set_px(r, 9, ry, gold[2])
        sheet.hline(r, 18, robe[5])

    # 3. Sleek hood brow circlet / halo-band (19x2x19, sym)
    circlet_uvs = sheet.alloc_symmetric_box(19, 2, 19, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(circlet_uvs["up"], C_TRANSPARENT)
    sheet.border_rect(circlet_uvs["up"], gold[1] if tier >= 2 else plum[2])
    for f in ("north", "east"):
        r = circlet_uvs[f]
        sheet.fill_face(r, plum[3] if tier == 1 else gold[2])
        sheet.hline(r, 0, gold[0] if tier >= 2 else plum[1], 1, 18)
        sheet.hline(r, 1, gold[4] if tier >= 2 else plum[5])
        if f == "north":
            sheet.fill_rect(r, 8, 0, 11, 2, gold[0] if tier >= 2 else gold[2])
            if tier == 3:
                sheet.set_px(r, 9, 0, robe[0])

    # 4. Short priestly shoulder mantle / amice (19x7x11, share_back=False)
    mantle_uvs = sheet.alloc_symmetric_box(19, 7, 11, share_caps=True, share_sides=True, share_back=False)
    shade_cloth(sheet, mantle_uvs["up"], plum, mode="crown", ao_top=False, ao_bottom=False, seed=31)
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, robe[5])
    for f in ("north", "south", "east"):
        r = mantle_uvs[f]
        mw = r[2]
        shade_cloth(sheet, r, plum, mode="robe", ao_top=True, ao_bottom=False, seed=37 if f == "north" else 41)
        # Ivory collar edge + gold bottom trim
        sheet.hline(r, 0, robe[1], 1, mw - 1)
        sheet.hline(r, 6, plum[5])
        sheet.hline(r, 5, gold[0] if tier >= 2 else robe[1], 1, mw - 1)
        if f == "north":
            # Sanctuary clasp at throat
            sheet.fill_rect(r, 8, 1, 11, 5, gold[1] if tier >= 2 else gold[2])
            sheet.hline(r, 1, gold[0], 8, 11)
            sheet.set_px(r, 9, 3, robe[0] if tier == 3 else plum[4])
        elif f == "south" and tier == 3:
            # Embroidered rear mantle cross
            sheet.vline(r, 9, gold[0], 1, 5)
            sheet.hline(r, 3, gold[0], 7, 12)

    # 5. Legging torso sash lap (18x8x10, sym)
    skirt_uvs = sheet.alloc_symmetric_box(18, 8, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(skirt_uvs["up"], robe[5])
    for f in ("north", "east"):
        r = skirt_uvs[f]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=True, seed=43)
        sheet.hline(r, 0, plum[4])
        sheet.hline(r, 7, gold[1] if tier >= 2 else plum[2])
        if f == "north":
            sheet.fill_rect(r, 7, 0, 11, 8, plum[2])
            if tier >= 2:
                sheet.vline(r, 7, gold[1], 0, 8)
                sheet.vline(r, 10, gold[1], 0, 8)

    # 6. Flowing priestly sleeves (9x25x9, sym)
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], plum[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=True, seed=47 if f == "north" else 53)
        # Upper plum shoulder band
        sheet.fill_rect(r, 0, 0, 9, 4, plum[2])
        sheet.hline(r, 4, gold[1] if tier >= 2 else robe[2])
        # Lower plum & gold sleeve trim
        sheet.fill_rect(r, 0, 16, 9, 19, plum[2])
        sheet.hline(r, 16, gold[0] if tier >= 2 else robe[1])
        sheet.hline(r, 19, gold[2] if tier >= 2 else plum[4])
        # Soft cloth hand wraps (ry=20..25)
        shade_cloth(sheet, (r[0], r[1] + 20, 9, 5), leather, mode="vertical", ao_top=True, ao_bottom=True, seed=59)

    # 7. Flared bell cuffs (10x5x10, sym)
    cuff_uvs = sheet.alloc_symmetric_box(10, 5, 10, share_caps=True, share_sides=True, share_back=True)
    shade_cloth(sheet, cuff_uvs["up"], robe, mode="vertical", ao_top=False, ao_bottom=False, seed=61)
    for f in ("north", "east"):
        r = cuff_uvs[f]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=False, seed=67)
        sheet.fill_rect(r, 0, 3, 10, 5, plum[2])
        sheet.hline(r, 4, gold[0] if tier >= 2 else plum[4], 0, 10)
        if tier == 3:
            for rx in (1, 4, 7):
                sheet.set_px(r, rx, 2, gold[1])

    # 8. Soft shoulder mantle drape pads (7x6x10, sym)
    sh_uvs = sheet.alloc_symmetric_box(7, 6, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = sh_uvs[f]
        shade_cloth(sheet, r, plum, mode="robe", ao_top=False, ao_bottom=True, seed=71)
        sheet.hline(r, r[3] - 1, gold[0] if tier >= 2 else robe[1])
        if tier == 3 and f == "east":
            sheet.set_px(r, 4, 2, gold[0])
            sheet.set_px(r, 5, 2, gold[1])
            sheet.set_px(r, 4, 1, gold[1])
            sheet.set_px(r, 4, 3, gold[1])

    # 9. Clasped waist belt (18x4x10, share_back=False)
    belt_uvs = sheet.alloc_symmetric_box(18, 4, 10, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(belt_uvs["up"], plum[5])
    for f in ("north", "south", "east"):
        r = belt_uvs[f]
        bw = r[2]
        shade_cloth(sheet, r, plum, mode="vertical", ao_top=False, ao_bottom=False, seed=73)
        sheet.hline(r, 0, gold[0] if tier >= 2 else gold[2], 0, bw)
        sheet.hline(r, 3, gold[3] if tier >= 2 else plum[5], 0, bw)
        if f == "north":
            # Ornate brass/gold sanctuary buckle
            sheet.fill_rect(r, 6, 0, 12, 4, gold[1])
            sheet.hline(r, 0, gold[0], 6, 12)
            sheet.fill_rect(r, 7, 1, 11, 3, plum[4])
            sheet.set_px(r, 8, 1, gold[0])
            sheet.set_px(r, 9, 2, robe[0] if tier == 3 else gold[0])
        elif f == "south" and tier >= 2:
            sheet.fill_rect(r, 7, 1, 11, 3, gold[2])
            sheet.set_px(r, 8, 1, gold[0])

    # 10. Legs: Lower priestly robe panels (9x21x9, share_back=False, Y_max = 12.0!)
    leg_uvs = sheet.alloc_symmetric_box(9, 21, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], robe[5])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=True, seed=79 if f == "north" else 83)
        if f == "north":
            # Vertical plum stole edge continuing cleanly down inner front of robe
            sheet.fill_rect(r, 0, 0, 2, 20, plum[2])
            if tier >= 2:
                sheet.vline(r, 2, gold[1], 0, 19)
        elif f == "south":
            sheet.vline(r, 0, plum[3], 0, 19)
        # Layered plum & gold robe hem border
        sheet.fill_rect(r, 0, 17, 9, 21, plum[3])
        sheet.hline(r, 17, gold[0] if tier >= 2 else gold[2], 0, 9)
        sheet.hline(r, 20, plum[5])
        if tier == 3:
            for rx in (1, 4, 7):
                sheet.set_px(r, rx, 19, gold[0])

    # 11. Side robe drape gussets on legs (2x17x10, sym, Y_max = 12.0!)
    flap_uvs = sheet.alloc_symmetric_box(2, 17, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = flap_uvs[f]
        shade_cloth(sheet, r, robe, mode="robe", ao_top=True, ao_bottom=True, seed=89)
        sheet.hline(r, r[3] - 1, plum[5])
        sheet.hline(r, r[3] - 2, plum[2])
        sheet.hline(r, r[3] - 3, gold[0] if tier >= 2 else gold[2])

    # 12. Trimmed sanctuary boots (10x12x10, sym, Y_max = 5.8 <= 12.0)
    boot_uvs = sheet.alloc_symmetric_box(10, 12, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], leather[5])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_leather(sheet, r, leather, stitched=False, seed=97 if f == "north" else 101)
        # Ivory & plum top cuff with gold piping
        sheet.fill_rect(r, 0, 0, 10, 3, robe[1] if tier >= 2 else robe[2])
        sheet.hline(r, 0, gold[0] if tier >= 2 else plum[2], 0, 10)
        sheet.hline(r, 2, plum[3])
        if f == "north":
            sheet.set_px(r, 4, 5, gold[1])
            sheet.set_px(r, 5, 5, gold[0])
        # Dark sole
        sheet.fill_rect(r, 0, 10, 10, 12, leather[5])

    # 13. Raised 3D front omophorion/stole hanging flap (6x18x2, share_back=True, share_sides=True)
    # Cross sits cleanly on chest (ry=2..10); gold waist belt clasp aligns with 3D belt (ry=12..15)!
    front_stole_uvs = sheet.alloc_symmetric_box(6, 18, 2, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(front_stole_uvs["up"], plum[4])
    for f in ("north", "east"):
        r = front_stole_uvs[f]
        shade_cloth(sheet, r, plum, mode="vertical", ao_top=False, ao_bottom=True, seed=103)
        if f == "north":
            sheet.vline(r, 0, gold[1] if tier >= 2 else gold[2], 0, 17)
            sheet.vline(r, 5, gold[1] if tier >= 2 else gold[2], 0, 17)
            sheet.hline(r, 17, gold[0] if tier >= 2 else gold[2], 0, 6)
            # Sanctuary cross above belt
            sheet.vline(r, 2, gold[0] if tier >= 2 else gold[2], 2, 10)
            sheet.vline(r, 3, gold[1] if tier >= 2 else gold[3], 2, 10)
            sheet.hline(r, 4, gold[0] if tier >= 2 else gold[2], 1, 5)
            if tier == 3:
                sheet.set_px(r, 2, 1, robe[0])
                sheet.set_px(r, 3, 1, robe[0])
                sheet.set_px(r, 1, 6, gold[1])
                sheet.set_px(r, 4, 6, gold[1])
            # Integrated gold waist sash clasp matching 3D belt height (Y=12.6..14.6)
            sheet.fill_rect(r, 0, 12, 6, 16, gold[1] if tier >= 2 else gold[2])
            sheet.hline(r, 12, gold[0] if tier >= 2 else gold[1], 0, 6)
            sheet.hline(r, 15, gold[3], 0, 6)
            sheet.fill_rect(r, 1, 13, 5, 15, plum[4])
            sheet.set_px(r, 2, 13, gold[0])
            sheet.set_px(r, 3, 14, robe[0] if tier == 3 else gold[0])
        else:
            sheet.vline(r, 0, gold[2], 0, 17)
            sheet.fill_rect(r, 0, 12, 2, 16, gold[1] if tier >= 2 else gold[2])

    # 14. Raised 3D rear stole capelet tail (10x19x2, share_back=True, share_sides=True)
    back_stole_uvs = sheet.alloc_symmetric_box(10, 19, 2, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(back_stole_uvs["up"], plum[4])
    for f in ("north", "east"):
        r = back_stole_uvs[f]
        shade_cloth(sheet, r, plum, mode="robe", ao_top=False, ao_bottom=True, seed=107)
        if f == "north":
            sheet.vline(r, 0, gold[1] if tier >= 2 else plum[4], 0, 18)
            sheet.vline(r, 9, gold[1] if tier >= 2 else plum[4], 0, 18)
            sheet.hline(r, 17, gold[0] if tier >= 2 else gold[2], 0, 10)
            if tier >= 2:
                sheet.vline(r, 4, gold[0], 3, 12)
                sheet.vline(r, 5, gold[1], 3, 12)
                sheet.hline(r, 6, gold[0], 2, 8)
            if tier == 3:
                sheet.set_px(r, 2, 15, gold[0])
                sheet.set_px(r, 7, 15, gold[0])

    # 15. Rear priestly hood tail fold (12x6x4, sym)
    tail_uvs = sheet.alloc_symmetric_box(12, 6, 4, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        r = tail_uvs[f]
        shade_cloth(sheet, r, robe, mode="crown", ao_top=False, ao_bottom=True, seed=109)
        sheet.hline(r, r[3] - 1, gold[1] if tier >= 2 else plum[2])

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], hood_uvs),
        make_geo_cube_128([-4.75, 30.3, -4.75], [9.5, 0.85, 9.5], circlet_uvs),
        make_geo_cube_128([-3.0, 27.2, 4.4], [6.0, 2.8, 2.2], tail_uvs),
    ]
    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.8, 4.7], robe_uvs),
        make_geo_cube_128([-4.75, 20.6, -2.75], [9.5, 3.7, 5.5], mantle_uvs),
        make_geo_cube_128([-1.6, 11.6, -2.85], [3.2, 9.1, 0.7], front_stole_uvs),
        make_geo_cube_128([-2.6, 11.8, 2.3], [5.2, 9.6, 0.7], back_stole_uvs),
        make_geo_cube_128([-4.6, 12.6, -2.6], [9.2, 2.0, 5.2], belt_uvs),
    ]
    leg_torso_cubes = [
        make_geo_cube_128([-4.45, 11.1, -2.45], [8.9, 3.8, 4.9], skirt_uvs),
    ]
    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([-8.55, 14.0, -2.55], [4.9, 2.5, 5.1], cuff_uvs),
        make_geo_cube_128([-8.55, 21.0, -2.55], [3.4, 3.2, 5.1], sh_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([3.65, 14.0, -2.55], [4.9, 2.5, 5.1], cuff_uvs),
        make_geo_cube_128([5.15, 21.0, -2.55], [3.4, 3.2, 5.1], sh_uvs),
    ]
    rleg_cubes = [
        make_geo_cube_128([-4.35, 1.5, -2.35], [4.6, 10.5, 4.7], leg_uvs),
        make_geo_cube_128([-4.7, 3.5, -2.4], [0.8, 8.5, 4.8], flap_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([-0.25, 1.5, -2.35], [4.6, 10.5, 4.7], leg_uvs),
        make_geo_cube_128([3.9, 3.5, -2.4], [0.8, 8.5, 4.8], flap_uvs),
    ]
    rboot_cubes = [make_geo_cube_128([-4.5, 0.0, -2.5], [5.0, 5.8, 5.0], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.5, 0.0, -2.5], [5.0, 5.8, 5.0], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_healer_icons(tier: int):
    pal = HEALER_PALETTES[tier]
    robe = pal["robe"]
    plum = pal["plum"]
    gold = pal["gold"]
    leather = pal["leather"]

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
                if 6 <= y <= 12 and 5 <= x <= 10:
                    continue  # OPEN face window
                if y == 5 and 6 <= x <= 9:
                    col = gold[0] if tier >= 2 else plum[1]
                elif y >= 6 and x in (4, 11):
                    col = gold[0 if (tier == 3 or y % 2 == 0) else 1] if tier >= 2 else plum[2]
                else:
                    col = robe[0 if y <= 4 else 1]
                pset(im, x, y, col)
        if tier == 3:
            pset(im, 7, 3, gold[0])
            pset(im, 8, 3, gold[0])

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y <= 5:
                    col = plum[1 if y == 4 else 2]  # shoulder amice
                elif y == 9:
                    col = gold[1] if tier >= 2 else plum[3]
                elif x in (6, 7):
                    col = plum[2]  # central stole
                else:
                    col = robe[0 if x == 4 else 1]
                put_sym(im, x, y, col)
        # Sanctuary cross / clasp
        pset(im, 7, 6, gold[0])
        pset(im, 8, 6, gold[0])
        pset(im, 7, 7, gold[1])
        pset(im, 8, 7, gold[1])
        pset(im, 7, 9, gold[0])
        pset(im, 8, 9, gold[1])
        if tier >= 2:
            put_sym(im, 3, 5, gold[0])
        if tier == 3:
            pset(im, 7, 11, gold[0])
            pset(im, 8, 11, gold[0])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, gold[1] if (y == 2 and tier >= 2) else plum[2])
        pset(im, 7, 2, gold[0])
        pset(im, 8, 2, gold[0])
        for y in range(5, 14):
            for x in range(4, 7):
                if y == 13:
                    col = gold[0] if tier >= 2 else plum[3]
                elif y == 12:
                    col = plum[2]
                elif x == 6:
                    col = plum[2]
                else:
                    col = robe[0 if x == 4 else 1]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    col = gold[0] if tier >= 2 else plum[2]
                elif y == 7:
                    col = robe[1]
                else:
                    col = leather[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, leather[4])
            put_sym(im, x, 12, leather[5])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"sanctuary_healer_t{tier}")


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    for d in (geo_dir, tex_dir, bb_dir):
        d.mkdir(parents=True, exist_ok=True)

    blank_em = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    preview_rows = []

    line_specs = [
        ("plague_alchemist", "PLAGUE ALCHEMIST", build_plague_alchemist_model, make_plague_icons, 4.50, 5.20),
        ("sanctuary_healer", "SANCTUARY HEALER", build_sanctuary_healer_model, make_healer_icons, 4.50, 5.15),
    ]

    for base_name, title, builder, icon_builder, head_core_max_x, shoulder_min_abs_x in line_specs:
        geo_ref = None
        bones_ref = None
        for tier in (1, 2, 3):
            name = f"{base_name}_t{tier}"
            bones, sheet = builder(tier)
            geo = to_geckolib_json(bones)
            stats = validate_strict_guardrails(geo, name, head_core_max_x, shoulder_min_abs_x)
            blocky, same_frac = is_2x_blocky(sheet.base)
            assert not blocky, f"{name} texture looks 2x blocky ({same_frac:.3f})"

            if geo_ref is None:
                geo_ref = geo
                bones_ref = bones
                with open(geo_dir / f"{base_name}.geo.json", "w", encoding="utf-8") as f:
                    json.dump(geo, f, indent=2)
                with open(bb_dir / f"{base_name}.bbmodel", "w", encoding="utf-8") as f:
                    json.dump(to_bbmodel_json(base_name, bones, sheet.base), f, indent=2)
            else:
                assert geo == geo_ref, f"{name}: shared geometry/UV mismatch with {base_name}_t1!"

            sheet.base.save(tex_dir / f"{name}.png")
            icons = icon_builder(tier)
            for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), icons):
                write_icon_and_model(name, slot, ic)

            print(
                f"OK {name:20s} | cubes={stats['cubes']} | "
                f"density=[{stats['min_density']:.2f}, {stats['max_density']:.2f}] px/u | "
                f"atlas={sheet.used_rows()}/128 ({sheet.usage_pct():.1f}%) | "
                f"leg_ymax={stats['leg_ymax']} | s_clr={stats['shoulder_clearance']}u | "
                f"2x_blocky={blocky} (same2x2={same_frac:.2%})"
            )
            preview_rows.append((f"{title} T{tier} (shared geo)", bones_ref, sheet.base, icons))

    # Render clean multi-angle preview PNG (6 rows: plague T1-T3, healer T1-T3)
    row_h = 436
    canvas = Image.new("RGBA", (1300, 40 + row_h * len(preview_rows)), (24, 26, 32, 255))
    draw = ImageDraw.Draw(canvas)

    for idx, (label, bones, tex, icons) in enumerate(preview_rows):
        y0 = 22 + idx * row_h
        draw.rectangle([16, y0, 1284, y0 + row_h - 14], fill=(32, 35, 43, 255), outline=(58, 63, 76, 255))
        draw.text((30, y0 + 10), f"{label}  -  Front / Side / Back / 16x16 Icons / 128x128 Atlas", fill=(224, 212, 180, 255))

        for c_idx, (yaw, pitch, cap) in enumerate([(180, -6, "FRONT"), (90, -5, "SIDE"), (0, -6, "BACK")]):
            r_img = render_model_preview(bones, tex, blank_em, yaw, pitch, out_w=250, out_h=388)
            px = 28 + c_idx * 258
            py = y0 + 22
            canvas.alpha_composite(r_img, (px, py))
            draw.text((px + 106, py + 382), cap, fill=(160, 168, 184, 255))

        # 4 enlarged 16x16 icons (2x2 grid at 64x64)
        ic_x0 = 820
        ic_y0 = y0 + 124
        draw.text((ic_x0 + 26, ic_y0 - 20), "ICONS (4x)", fill=(168, 176, 192, 255))
        for i_idx, ic in enumerate(icons):
            gx = ic_x0 + (i_idx % 2) * 80
            gy = ic_y0 + (i_idx // 2) * 80
            draw.rectangle([gx - 4, gy - 4, gx + 68, gy + 68], fill=(44, 48, 58, 255), outline=(72, 78, 92, 255))
            canvas.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (gx, gy))

        # 128x128 atlas thumbnail (232x232)
        ax, ay = 1020, y0 + 104
        draw.rectangle([ax - 2, ay - 2, ax + 234, ay + 234], fill=(16, 18, 22, 255), outline=(72, 78, 92, 255))
        canvas.alpha_composite(tex.resize((232, 232), Image.Resampling.NEAREST), (ax, ay))
        draw.text((ax + 70, ay - 20), "128x128 ATLAS", fill=(168, 176, 192, 255))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH)
    print(f"Saved preview -> {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
