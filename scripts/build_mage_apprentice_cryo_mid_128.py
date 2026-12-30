#!/usr/bin/env python3
"""
Builds native 128x128 (uniform ~2 px/unit) Mage armor assets (NO emissive _e.png masks):
  1. apprentice_mage (Starter Mage: 1 geo, 1 bbmodel, 1 texture, 4 icons)
  2. cryomancer      (Mid-game Ice Mage T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons)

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
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\mage_apprentice_cryo_mid_preview.png"
)


# ---------------------------------------------------------------------------
# TEXTURE & VALIDATION HELPERS (deterministic organic grain, non-blocky)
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
            tone = 1.65 + v * 2.05
            if mode == "hood_top":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.6 - v * 1.4) * math.pi) * 0.60
                tone = 1.35 + (1.0 - v) * 0.9 + dx * 0.85 - fold
            elif mode == "hood_back":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.4 - v * 1.7) * math.pi) * 0.78
                tone = 1.55 + v * 1.55 + dx * 0.55 - fold
            elif mode == "hood_side":
                diag = u * 1.6 - v * 1.15
                fold = math.sin(diag * math.pi * 1.55) * 0.72
                tone = 1.50 + v * 1.45 + (1.0 - u) * 0.50 - fold
            elif mode == "hat_cone":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((v * 2.6 + dx * 1.1) * math.pi) * 0.55
                tone = 1.45 + v * 1.65 + dx * 0.70 - fold
            elif mode == "brim_top":
                d_edge = min(rx, w - 1 - rx, ry, h - 1 - ry) / max(1.0, min(w, h) * 0.5)
                fold = math.sin((u * 3.0 + v * 2.0) * math.pi) * 0.28
                tone = 1.6 + (1.0 - d_edge) * 1.35 + v * 0.45 - fold
            elif mode == "mantle":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 3.2 - v * 1.1) * math.pi) * 0.62
                tone = 1.35 + v * 1.65 + dx * 0.35 - fold
            elif mode == "quilted":
                d1 = (rx + ry) % 6
                d2 = (rx - ry) % 6
                tone = 1.75 + v * 1.45
                if d1 == 0 or d2 == 0:
                    tone += 0.62
                elif d1 == 1 or d2 == 1:
                    tone -= 0.28
                elif d1 == 3 and d2 == 3:
                    tone -= 0.22
            else:
                wave = math.sin((u * 2.3 + math.sin(v * math.pi) * 0.22) * math.pi) * 0.62
                tone -= wave

            hv = _hash2(rx, ry, seed)
            if hv < 30:
                tone += 0.42
            elif hv > 226:
                tone -= 0.38
            if ry % 2 == 1 and w >= 6 and hv < 90:
                tone += 0.16

            if ao_top and h >= 6 and ry == 0:
                tone = max(tone, len(ramp) - 1.5)
            if ao_bottom and h >= 6 and ry == h - 1:
                tone = max(tone, len(ramp) - 1.2)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def shade_fur(
    sheet: TextureSheet128,
    rect,
    ramp,
    direction: str = "down",
    rx0: int = 0,
    ry0: int = 0,
    rx1: int | None = None,
    ry1: int | None = None,
    seed: int = 53,
):
    _, _, w, h = rect
    x1 = w if rx1 is None else min(w, rx1)
    y1 = h if ry1 is None else min(h, ry1)
    for ry in range(max(0, ry0), y1):
        v = (ry - ry0) / max(1, y1 - ry0 - 1)
        for rx in range(max(0, rx0), x1):
            u = (rx - rx0) / max(1, x1 - rx0 - 1)
            hv = _hash2(rx, ry, seed)
            if direction == "down":
                tuft = ((rx + (seed & 3)) // 2) % 3
                wave = math.sin((rx * 1.15 + tuft * 0.9) * math.pi * 0.48) * 0.85
                tone = 1.9 - v * 0.55 + wave * 0.65
                if ry == ry0:
                    tone = max(tone, 3.6)
                elif ry == y1 - 1:
                    tone = 0.7 if (rx + tuft) % 2 == 0 else 2.2
            elif direction == "right":
                tuft = ((ry + (seed & 3)) // 2) % 3
                wave = math.sin((ry * 1.15 + tuft * 0.9) * math.pi * 0.48) * 0.85
                tone = 1.9 - u * 0.55 + wave * 0.65
                if rx == rx0:
                    tone = max(tone, 3.6)
                elif rx == x1 - 1:
                    tone = 0.7 if (ry + tuft) % 2 == 0 else 2.2
            elif direction == "left":
                tuft = ((ry + (seed & 3)) // 2) % 3
                wave = math.sin((ry * 1.15 + tuft * 0.9) * math.pi * 0.48) * 0.85
                tone = 1.9 - (1.0 - u) * 0.55 + wave * 0.65
                if rx == x1 - 1:
                    tone = max(tone, 3.6)
                elif rx == rx0:
                    tone = 0.7 if (ry + tuft) % 2 == 0 else 2.2
            else:
                tuft = ((rx + ry) // 2) % 3
                tone = 1.6 + math.sin((u * 3.0 + tuft * 0.7) * math.pi) * 0.75
            if hv < 36:
                tone += 0.75
            elif hv > 220:
                tone -= 0.70
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))


def shade_leather(sheet: TextureSheet128, rect, ramp, stitched: bool = True, seed: int = 19):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            sheen = math.sin((u * 0.9 + v * 0.65) * math.pi) * 0.75
            crease = math.sin((v * 2.8 + u * 0.65) * math.pi) * 0.30
            tone = 2.3 + v * 1.4 - sheen + crease
            hv = _hash2(rx, ry, seed)
            if hv < 30:
                tone += 0.48
            elif hv > 226:
                tone -= 0.44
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


def mirror_rect_h(sheet: TextureSheet128, src_rect, dst_rect):
    """Copies src_rect horizontally mirrored into dst_rect (same size) so east/west front edges match."""
    _, _, w, h = src_rect
    assert (dst_rect[2], dst_rect[3]) == (w, h)
    for ry in range(h):
        for rx in range(w):
            sheet.set_px(dst_rect, w - 1 - rx, ry, sheet.get_px(src_rect, rx, ry))


def is_2x_blocky(img: Image.Image) -> tuple[bool, float]:
    w, h = img.size
    assert (w, h) == (128, 128)
    px = img.load()
    total = 0
    same = 0
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            c00 = px[x, y]
            c10 = px[x + 1, y]
            c01 = px[x, y + 1]
            c11 = px[x + 1, y + 1]
            if c00[3] < 16 and c10[3] < 16 and c01[3] < 16 and c11[3] < 16:
                continue
            total += 1
            if c00 == c10 == c01 == c11:
                same += 1
    frac = same / max(1, total)
    return (frac >= 0.98, frac)


def validate_strict_guardrails(geo_obj: dict, name: str, head_base_max_x: float, shoulder_min_abs_x: float | None = None):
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
        if bname == "armorBody":
            for ci, c in enumerate(b.get("cubes", [])):
                if c.get("rotation") and c["origin"][1] < 22.5:
                    raise AssertionError(f"{name} armorBody[{ci}]: rotated cube below Y=22.5!")
    stats["leg_ymax"] = round(leg_ymax, 3)
    if shoulder_min_abs_x is not None:
        clr = shoulder_min_abs_x - head_base_max_x
        assert clr >= 0.25, f"{name}: shoulder clearance {clr:.3f}u < 0.25u"
        stats["shoulder_clearance"] = round(clr, 3)
    else:
        stats["shoulder_clearance"] = None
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
# 1. APPRENTICE MAGE (Starter Mage — Iron's Spellbooks wandering_magician)
# ===========================================================================
AP_BLUE = (
    (112, 134, 166, 255),  # 0: sunlit slate-blue highlight
    (84, 106, 138, 255),   # 1: lit slate blue
    (62, 80, 108, 255),    # 2: base slate blue
    (44, 58, 82, 255),     # 3: shadow
    (30, 40, 58, 255),     # 4: deep fold
    (19, 26, 40, 255),     # 5: AO seam
)
AP_SLATE = (
    (96, 106, 124, 255),
    (72, 80, 96, 255),
    (52, 59, 72, 255),
    (36, 42, 52, 255),
    (24, 28, 36, 255),
    (15, 18, 24, 255),
)
AP_LINEN = (
    (226, 218, 198, 255),
    (196, 186, 164, 255),
    (160, 150, 130, 255),
    (122, 114, 98, 255),
    (84, 78, 66, 255),
)
AP_LEATHER = (
    (154, 108, 68, 255),
    (124, 84, 52, 255),
    (96, 64, 38, 255),
    (70, 45, 26, 255),
    (48, 30, 17, 255),
    (30, 18, 10, 255),
)
AP_BRASS = (
    (226, 192, 114, 255),
    (186, 148, 76, 255),
    (140, 106, 50, 255),
    (96, 70, 30, 255),
    (54, 38, 16, 255),
)
AP_STITCH = (178, 154, 118, 255)


def build_apprentice_mage():
    sheet = TextureSheet128()

    # Shared transparent pool for open bottom caps (helm_d)
    tx, ty, _, _ = sheet.alloc_rect(18, 18)
    sheet.fill_face((tx, ty, 18, 18), C_TRANSPARENT)
    clear_18x18 = (tx, ty, 18, 18)

    # --- HEAD: Pointed slate-blue wizard hat with wide brim & OPEN player face below ---
    # Standard 9x9x9 (18x18 UV) base cap aligned to Minecraft 8x8 head (rx=1..16, ry=1..16).
    # Below the wide brim (Y < 29.4 -> ry >= 6), ALL faces are transparent so the player's
    # entire face, eyes (ry=8..11), mouth/chin (ry=12..17) and hair stay open like a classic hat!
    helm_uvs = sheet.alloc_symmetric_box(18, 18, 18, share_caps=False, share_sides=True, share_back=False)
    helm_uvs["down"] = clear_18x18

    shade_cloth(sheet, helm_uvs["up"], AP_BLUE, mode="hood_top", ao_top=False, ao_bottom=False, seed=11)
    for f in ("north", "south", "east"):
        r = helm_uvs[f]
        sheet.fill_face(r, C_TRANSPARENT)
        # Only paint the upper hat-crown band above the brim (ry=0..5)
        shade_cloth(sheet, (r[0], r[1], 18, 6), AP_BLUE, mode="hat_cone", ao_top=True, ao_bottom=False, seed=13)
        # Brown leather hat band right at top of brow above brim
        sheet.fill_rect(r, 0, 3, 18, 6, AP_LEATHER[3])
        sheet.hline(r, 3, AP_LEATHER[1], 0, 18)
        sheet.hline(r, 5, AP_LEATHER[5], 0, 18)
        if f == "north":
            sheet.fill_rect(r, 7, 3, 11, 6, AP_BRASS[2])
            sheet.hline(r, 3, AP_BRASS[0], 7, 11)
            sheet.set_px(r, 8, 4, AP_LEATHER[5])
            sheet.set_px(r, 9, 4, AP_LEATHER[5])
        # Guarantee open transparent window across rx=1..16, ry=6..17 (and side temples)
        sheet.fill_rect(r, 0, 6, 18, 18, C_TRANSPARENT)

    # Wide wizard hat brim (14.0 x 0.85 x 14.0 -> 28x2x28)
    brim_uvs = sheet.alloc_symmetric_box(28, 2, 28, share_caps=False, share_sides=True, share_back=True)
    bu = brim_uvs["up"]
    shade_cloth(sheet, bu, AP_BLUE, mode="brim_top", ao_top=False, ao_bottom=False, seed=17)
    sheet.border_rect(bu, AP_BLUE[4])
    # Stitched warm thread inset around outer brim
    for i in range(2, 26, 2):
        sheet.set_px(bu, i, 2, AP_STITCH)
        sheet.set_px(bu, i, 25, AP_STITCH)
        sheet.set_px(bu, 2, i, AP_STITCH)
        sheet.set_px(bu, 25, i, AP_STITCH)
    # Dark inner shadow ring under the crown base
    sheet.fill_rect(bu, 5, 5, 23, 23, AP_BLUE[4])
    sheet.border_rect(bu, AP_BLUE[5])
    # Subtle darker underside of brim
    bd = brim_uvs["down"]
    shade_cloth(sheet, bd, AP_BLUE, mode="brim_top", ao_top=False, ao_bottom=False, seed=19)
    for ry in range(28):
        for rx in range(28):
            cur = sheet.get_px(bd, rx, ry)
            sheet.set_px(bd, rx, ry, (max(0, cur[0] - 18), max(0, cur[1] - 20), max(0, cur[2] - 24), 255))
    sheet.border_rect(bd, AP_BLUE[5])
    for f in ("north", "east"):
        r = brim_uvs[f]
        sheet.hline(r, 0, AP_BLUE[1], 1, 27)
        sheet.set_px(r, 0, 0, AP_BLUE[3])
        sheet.set_px(r, 27, 0, AP_BLUE[3])
        sheet.hline(r, 1, AP_BLUE[4])
        for rx in range(2, 26, 4):
            sheet.set_px(r, rx, 0, AP_STITCH)

    # Lower wizard hat crown with brown leather band & brass buckle (sits cleanly above brim)
    crown1_uvs = sheet.alloc_symmetric_box(19, 7, 19, share_caps=True, share_sides=True, share_back=False)
    shade_cloth(sheet, crown1_uvs["up"], AP_BLUE, mode="hood_top", ao_top=False, ao_bottom=False, seed=23)
    for f in ("north", "south", "east"):
        r = crown1_uvs[f]
        shade_cloth(sheet, r, AP_BLUE, mode="hat_cone", ao_top=False, ao_bottom=True, seed=29 if f == "north" else 31)
        # Prominent brown leather hat band
        shade_leather(sheet, (r[0], r[1] + 4, 19, 3), AP_LEATHER, stitched=False, seed=37)
        sheet.hline(r, 4, AP_LEATHER[1], 1, 18)
        sheet.hline(r, 6, AP_LEATHER[5])
        if f == "north":
            # Aged brass hat buckle
            sheet.fill_rect(r, 7, 4, 12, 7, AP_BRASS[2])
            sheet.hline(r, 4, AP_BRASS[0], 7, 12)
            sheet.vline(r, 7, AP_BRASS[0], 4, 7)
            sheet.fill_rect(r, 8, 5, 11, 6, AP_LEATHER[5])
            sheet.set_px(r, 9, 5, AP_BRASS[0])
        else:
            for rx in range(2, 17, 5):
                sheet.set_px(r, rx, 5, AP_STITCH)

    # Mid angled crown segment
    crown2_uvs = sheet.alloc_symmetric_box(14, 7, 14, share_caps=True, share_sides=True, share_back=True)
    shade_cloth(sheet, crown2_uvs["up"], AP_BLUE, mode="hood_top", ao_top=False, ao_bottom=False, seed=41)
    for f in ("north", "east"):
        r = crown2_uvs[f]
        shade_cloth(sheet, r, AP_BLUE, mode="hat_cone", ao_top=False, ao_bottom=True, seed=43)
        # Subtle worn patch stitch on side
        if f == "east":
            sheet.hline(r, 3, AP_STITCH, 2, 5)
            sheet.set_px(r, 3, 2, AP_STITCH)

    # Upper bent cone segment
    crown3_uvs = sheet.alloc_symmetric_box(9, 7, 9, share_caps=True, share_sides=True, share_back=True)
    shade_cloth(sheet, crown3_uvs["up"], AP_BLUE, mode="hood_top", ao_top=False, ao_bottom=False, seed=47)
    for f in ("north", "east"):
        shade_cloth(sheet, crown3_uvs[f], AP_BLUE, mode="hat_cone", ao_top=False, ao_bottom=False, seed=53)

    # Flopped pointed hat tip
    tip_uvs = sheet.alloc_symmetric_box(5, 6, 5, share_caps=True, share_sides=True, share_back=True)
    shade_cloth(sheet, tip_uvs["up"], AP_BLUE, mode="hood_top", ao_top=False, ao_bottom=False, seed=59)
    for f in ("north", "east"):
        shade_cloth(sheet, tip_uvs[f], AP_BLUE, mode="hat_cone", ao_top=False, ao_bottom=False, seed=61)
        sheet.hline(tip_uvs[f], 0, AP_BLUE[0], 1, 4)

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], helm_uvs),
        make_geo_cube_128([-7.0, 29.4, -7.0], [14.0, 0.85, 14.0], brim_uvs),
        make_geo_cube_128([-4.8, 30.15, -4.8], [9.6, 3.3, 9.6], crown1_uvs),
        make_geo_cube_128([-3.5, 32.75, -3.1], [7.0, 3.5, 7.0], crown2_uvs, rotation=[-14, 0, 0], pivot=[0, 32.75, 0.4]),
        make_geo_cube_128([-2.3, 35.5, -1.2], [4.6, 3.5, 4.6], crown3_uvs, rotation=[-28, 0, 0], pivot=[0, 35.5, 1.1]),
        make_geo_cube_128([-1.2, 38.0, 0.4], [2.4, 3.0, 2.4], tip_uvs, rotation=[-44, 0, 0], pivot=[0, 38.0, 1.6]),
    ]

    # --- BODY: Humble travel-worn slate-blue tunic + soft mantle + leather belt & pouch ---
    body_uvs = sheet.alloc_symmetric_box(17, 25, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(body_uvs["up"], AP_BLUE[4])
    for f in ("north", "south", "east"):
        r = body_uvs[f]
        bw = r[2]
        shade_cloth(sheet, r, AP_BLUE, mode="vertical", ao_top=True, ao_bottom=True, seed=67 if f == "north" else 71)
        if f == "north":
            # Humble linen undershirt V-neck collar
            for ry in range(0, 6):
                span = max(0, 3 - ry // 2)
                sheet.fill_rect(r, 8 - span, ry, 9 + span, ry + 1, AP_LINEN[1 if ry < 3 else 2])
            # Center front coat seam with dark slate edging & aged brass toggles
            sheet.vline(r, 7, AP_SLATE[4], 5, 25)
            sheet.vline(r, 8, AP_SLATE[5], 5, 25)
            sheet.vline(r, 9, AP_BLUE[0], 5, 24)
            for ty in (8, 12, 16):
                sheet.set_px(r, 7, ty, AP_LEATHER[3])
                sheet.set_px(r, 8, ty, AP_BRASS[1])
                sheet.set_px(r, 9, ty, AP_LEATHER[3])
            # Subtle shoulder satchel strap peeking below mantle
            for step in range(9):
                sx = 1 + step
                sy = 8 + step
                if sx < bw and sy < 21:
                    sheet.set_px(r, sx, sy, AP_LEATHER[2])
                    if sx + 1 < bw:
                        sheet.set_px(r, sx + 1, sy, AP_LEATHER[4])
        elif f == "south":
            # Back center fold & simple cross-strap
            sheet.vline(r, 8, AP_BLUE[5], 0, 25)
            sheet.vline(r, 9, AP_BLUE[1], 1, 24)
            for step in range(9):
                sx = 14 - step
                sy = 8 + step
                if 0 <= sx < bw and sy < 21:
                    sheet.set_px(r, sx, sy, AP_LEATHER[3])
                    if sx + 1 < bw:
                        sheet.set_px(r, sx + 1, sy, AP_LEATHER[4])
        # Simple dark stitched bottom band
        sheet.hline(r, 23, AP_SLATE[4])
        sheet.hline(r, 24, AP_SLATE[5])

    # Soft humble shoulder mantle / capelet (X in [-4.75, 4.75], NO rotations!)
    mantle_uvs = sheet.alloc_symmetric_box(19, 7, 11, share_caps=True, share_sides=True, share_back=False)
    shade_cloth(sheet, mantle_uvs["up"], AP_SLATE, mode="mantle", ao_top=False, ao_bottom=False, seed=73)
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, AP_BLUE[5])  # neck opening
    for f in ("north", "south", "east"):
        r = mantle_uvs[f]
        shade_cloth(sheet, r, AP_SLATE, mode="mantle", ao_top=True, ao_bottom=True, seed=79 if f == "north" else 83)
        # Warm stitched bottom edge trim
        sheet.hline(r, 5, AP_BLUE[1], 0, r[2])
        sheet.hline(r, 6, AP_SLATE[5], 0, r[2])
        for rx in range(1, r[2] - 1, 3):
            sheet.set_px(r, rx, 5, AP_STITCH)
        if f == "north":
            # Open front V revealing linen shirt underneath
            sheet.fill_rect(r, 8, 0, 11, 4, AP_LINEN[1])
            sheet.vline(r, 9, AP_LINEN[3], 0, 4)
            # Small leather cord & aged brass clasp brooch
            sheet.hline(r, 3, AP_LEATHER[3], 6, 13)
            sheet.fill_rect(r, 8, 2, 11, 5, AP_BRASS[2])
            sheet.set_px(r, 8, 2, AP_BRASS[0])
            sheet.set_px(r, 9, 3, AP_BRASS[0])
            sheet.set_px(r, 10, 4, AP_BRASS[4])
            # Open lower split
            sheet.vline(r, 9, AP_BLUE[4], 5, 7)

    # Travel-worn brown leather belt
    belt_uvs = sheet.alloc_symmetric_box(19, 4, 10, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(belt_uvs["up"], AP_LEATHER[4])
    for f in ("north", "south", "east"):
        r = belt_uvs[f]
        shade_leather(sheet, r, AP_LEATHER, stitched=False, seed=89)
        sheet.hline(r, 0, AP_LEATHER[1], 1, r[2] - 1)
        sheet.hline(r, 3, AP_LEATHER[5])
        if f == "north":
            sheet.fill_rect(r, 7, 0, 12, 4, AP_BRASS[2])
            sheet.hline(r, 0, AP_BRASS[0], 7, 12)
            sheet.vline(r, 7, AP_BRASS[0], 0, 4)
            sheet.fill_rect(r, 8, 1, 11, 3, AP_LEATHER[5])
            sheet.set_px(r, 9, 1, AP_BRASS[0])
        elif f == "east":
            sheet.set_px(r, 4, 1, AP_BRASS[2])

    # Front hip leather travel pouch (X in [2.0, 4.2], Y in [11.6, 13.9])
    pouch_uvs = sheet.alloc_symmetric_box(4, 5, 2, share_caps=True, share_sides=True, share_back=True)
    shade_leather(sheet, pouch_uvs["up"], AP_LEATHER, stitched=False, seed=97)
    shade_leather(sheet, pouch_uvs["east"], AP_LEATHER, stitched=False, seed=101)
    pn = pouch_uvs["north"]
    shade_leather(sheet, pn, AP_LEATHER, stitched=False, seed=103)
    sheet.hline(pn, 1, AP_LEATHER[5])
    sheet.hline(pn, 0, AP_LEATHER[1], 1, 3)
    sheet.set_px(pn, 1, 2, AP_BRASS[0])
    sheet.set_px(pn, 2, 2, AP_BRASS[2])

    # Small back leather scroll/herb pouch (oz=2.3 >= 2.0, oy=11.6 >= 6.5)
    bpouch_uvs = sheet.alloc_symmetric_box(6, 4, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, bpouch_uvs[f], AP_LEATHER, stitched=False, seed=107)
    sheet.hline(bpouch_uvs["north"], 1, AP_LEATHER[5])
    sheet.set_px(bpouch_uvs["north"], 2, 2, AP_BRASS[1])
    sheet.set_px(bpouch_uvs["north"], 3, 2, AP_BRASS[1])

    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.6, 4.7], body_uvs),
        make_geo_cube_128([-4.75, 20.6, -2.65], [9.5, 3.6, 5.3], mantle_uvs),
        make_geo_cube_128([-4.65, 12.6, -2.6], [9.3, 1.9, 5.2], belt_uvs),
        make_geo_cube_128([2.0, 11.6, -3.3], [2.2, 2.3, 1.0], pouch_uvs),
        make_geo_cube_128([-3.8, 11.6, 2.3], [2.8, 2.2, 1.1], bpouch_uvs),
    ]

    # --- LEGGING TORSO LAYER: Humble tunic skirt lap (oy=11.1 >= 11.0) ---
    skirt_uvs = sheet.alloc_symmetric_box(18, 7, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(skirt_uvs["up"], AP_BLUE[4])
    for f in ("north", "east"):
        r = skirt_uvs[f]
        shade_cloth(sheet, r, AP_BLUE, mode="vertical", ao_top=True, ao_bottom=True, seed=109)
        sheet.hline(r, 0, AP_LEATHER[4])
        sheet.hline(r, 5, AP_SLATE[3])
        sheet.hline(r, 6, AP_SLATE[5])
        if f == "north":
            sheet.vline(r, 8, AP_SLATE[5], 1, 7)
            sheet.vline(r, 9, AP_BLUE[1], 1, 6)
            for rx in (2, 5, 12, 15):
                sheet.set_px(r, rx, 5, AP_STITCH)
    leg_torso_cubes = [make_geo_cube_128([-4.45, 11.1, -2.45], [8.9, 3.6, 4.9], skirt_uvs)]

    # --- ARMS: Simple robe sleeves + folded flared cuffs + leather wrist straps ---
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], AP_BLUE[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, AP_BLUE, mode="vertical", ao_top=True, ao_bottom=True, seed=113 if f == "north" else 127)
        # Subtle elbow patch stitch
        sheet.fill_rect(r, 1, 10, 8, 13, AP_SLATE[3])
        sheet.hline(r, 10, AP_STITCH, 2, 7)
        # Simple leather wrist wrap
        sheet.fill_rect(r, 0, 20, 9, 23, AP_LEATHER[3])
        sheet.hline(r, 20, AP_LEATHER[1], 1, 8)
        sheet.hline(r, 22, AP_LEATHER[5])
        if f == "east":
            sheet.set_px(r, 4, 21, AP_BRASS[1])
        # Open dark cuff base
        sheet.fill_rect(r, 0, 23, 9, 25, AP_SLATE[4])

    cuff_uvs = sheet.alloc_symmetric_box(10, 4, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(cuff_uvs["up"], AP_SLATE[4])
    for f in ("north", "east"):
        r = cuff_uvs[f]
        shade_cloth(sheet, r, AP_SLATE, mode="vertical", ao_top=False, ao_bottom=True, seed=131)
        sheet.hline(r, 0, AP_BLUE[1], 1, 9)
        sheet.hline(r, 3, AP_SLATE[5])
        for rx in (1, 4, 7):
            sheet.set_px(r, rx, 1, AP_STITCH)

    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.6, 4.6], arm_uvs),
        make_geo_cube_128([-8.5, 12.4, -2.5], [5.0, 2.0, 5.0], cuff_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.6, 4.6], arm_uvs),
        make_geo_cube_128([3.5, 12.4, -2.5], [5.0, 2.0, 5.0], cuff_uvs),
    ]

    # --- LEGS: Split lower apprentice robe panels over dark slate trousers (Y_max = 12.0!) ---
    leg_uvs = sheet.alloc_symmetric_box(9, 20, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], AP_BLUE[4])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, AP_BLUE, mode="vertical", ao_top=True, ao_bottom=True, seed=137 if f == "north" else 139)
        if f == "north":
            # Humble stitched robe edge revealing dark slate trouser at bottom
            sheet.fill_rect(r, 0, 14, 9, 20, AP_SLATE[3])
            shade_cloth(sheet, (r[0], r[1], 9, 14), AP_BLUE, mode="vertical", ao_top=True, ao_bottom=False, seed=149)
            # Soft seam shading along inner/outer edges so the two robe panels read distinctly
            sheet.vline(r, 0, AP_BLUE[4], 1, 13)
            sheet.vline(r, 8, AP_BLUE[4], 1, 13)
            sheet.hline(r, 12, AP_SLATE[2], 0, 9)
            sheet.hline(r, 13, AP_BLUE[5], 0, 9)
            for rx in (1, 4, 7):
                sheet.set_px(r, rx, 12, AP_STITCH)
        elif f == "south":
            sheet.fill_rect(r, 0, 15, 9, 20, AP_SLATE[3])
            sheet.vline(r, 0, AP_BLUE[4], 1, 14)
            sheet.vline(r, 8, AP_BLUE[4], 1, 14)
            sheet.hline(r, 14, AP_BLUE[5])
            for rx in (2, 6):
                sheet.set_px(r, rx, 13, AP_STITCH)
        else:
            sheet.fill_rect(r, 0, 15, 9, 20, AP_SLATE[4])
            sheet.hline(r, 14, AP_BLUE[5])
    rleg_cubes = [make_geo_cube_128([-4.3, 1.8, -2.35], [4.3, 10.2, 4.7], leg_uvs)]
    lleg_cubes = [make_geo_cube_128([0.0, 1.8, -2.35], [4.3, 10.2, 4.7], leg_uvs)]

    # --- BOOTS: Simple folded-cuff brown leather travel boots (Y_max = 6.2 <= 12.0) ---
    boot_uvs = sheet.alloc_symmetric_box(9, 12, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], AP_LEATHER[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        bw = r[2]
        shade_leather(sheet, r, AP_LEATHER, stitched=False, seed=151 if f == "north" else 157)
        # Folded leather top cuff
        sheet.fill_rect(r, 0, 0, bw, 3, AP_LEATHER[1])
        sheet.hline(r, 0, AP_LEATHER[0], 1, bw - 1)
        sheet.hline(r, 2, AP_LEATHER[5])
        # Simple ankle strap & tiny brass stud
        sheet.hline(r, 6, AP_LEATHER[5])
        sheet.hline(r, 7, AP_LEATHER[2], 1, bw - 1)
        if f == "east":
            sheet.set_px(r, 5, 7, AP_BRASS[1])
        # Dark sturdy sole
        sheet.fill_rect(r, 0, 10, bw, 12, AP_LEATHER[5])
        sheet.hline(r, 11, (20, 13, 8, 255))

    rboot_cubes = [make_geo_cube_128([-4.4, 0.0, -2.45], [4.4, 6.2, 4.9], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([0.0, 0.0, -2.45], [4.4, 6.2, 4.9], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_apprentice_icons():
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        # Classic pointed slate-blue wizard hat with wide brim & brown leather band
        for y in range(2, 9):
            half = min(3, (y - 1) // 2 + 1)
            x_off = 1 if y <= 3 else 0  # subtle crooked tip
            for x in range(8 - half + x_off, 8 + half + x_off):
                if 0 <= x < 16:
                    if y in (7, 8):
                        col = AP_LEATHER[2 if x in (7, 8) else 3]
                    else:
                        col = AP_BLUE[0 if (x == 7 and y <= 4) else (1 if x <= 7 else 3)]
                    pset(im, x, y, col)
        pset(im, 7, 7, AP_BRASS[0])
        pset(im, 8, 7, AP_BRASS[1])
        # Wide brim
        for x in range(2, 14):
            pset(im, x, 9, AP_BLUE[1 if 4 <= x <= 11 else 2])
            pset(im, x, 10, AP_BLUE[4 if x in (2, 13) else 3])
        pset(im, 4, 9, AP_STITCH)
        pset(im, 11, 9, AP_STITCH)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 11 and x == 3:
                    continue
                if y <= 5:
                    col = AP_SLATE[1 if x <= 5 else 2]  # soft mantle
                elif y == 9:
                    col = AP_LEATHER[2]
                else:
                    col = AP_BLUE[1 if x in (5, 6) else 2]
                put_sym(im, x, y, col)
        # Linen V-neck + brass mantle clasp
        pset(im, 7, 3, AP_LINEN[1])
        pset(im, 8, 3, AP_LINEN[1])
        pset(im, 7, 4, AP_BRASS[0])
        pset(im, 8, 4, AP_BRASS[1])
        # Subtle satchel leather strap across chest
        pset(im, 5, 6, AP_LEATHER[2])
        pset(im, 6, 7, AP_LEATHER[2])
        pset(im, 7, 8, AP_LEATHER[3])
        # Belt buckle & side pouch
        pset(im, 7, 9, AP_BRASS[0])
        pset(im, 8, 9, AP_BRASS[2])
        pset(im, 10, 10, AP_LEATHER[1])
        pset(im, 11, 10, AP_LEATHER[3])
        pset(im, 10, 11, AP_BRASS[1])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, AP_LEATHER[2] if y == 2 else AP_BLUE[2])
        pset(im, 7, 2, AP_BRASS[1])
        pset(im, 8, 2, AP_BRASS[2])
        for y in range(5, 14):
            for x in range(4, 7):
                if y >= 11:
                    col = AP_SLATE[2 if x == 5 else 3]
                elif y == 10:
                    col = AP_STITCH if x == 5 else AP_BLUE[4]
                else:
                    col = AP_BLUE[1 if x == 5 else 3]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    col = AP_LEATHER[0 if x == 4 else 1]
                elif y == 9 and x == 5:
                    col = AP_BRASS[1]
                else:
                    col = AP_LEATHER[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, AP_LEATHER[4])
            put_sym(im, x, 12, AP_LEATHER[5])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "apprentice_mage")


# ===========================================================================
# 2. CRYOMANCER (Mid-game Ice Mage T1/T2/T3 — SHARED GEO + BBMODEL!)
# ===========================================================================
CRYO_PALETTES = {
    1: {
        # T1: muted steel-blue cloth, grey-ash fur, plain leather straps
        "cloth": (
            (108, 128, 150, 255),
            (84, 102, 122, 255),
            (62, 78, 96, 255),
            (44, 57, 72, 255),
            (30, 40, 52, 255),
            (19, 26, 36, 255),
        ),
        "mantle": (
            (92, 110, 130, 255),
            (72, 88, 106, 255),
            (52, 66, 82, 255),
            (36, 46, 60, 255),
            (24, 32, 42, 255),
            (15, 20, 28, 255),
        ),
        "fur": (
            (196, 200, 206, 255),
            (164, 170, 178, 255),
            (132, 138, 148, 255),
            (98, 104, 114, 255),
            (68, 72, 80, 255),
        ),
        "leather": (
            (132, 98, 74, 255),
            (102, 74, 54, 255),
            (76, 54, 39, 255),
            (54, 38, 27, 255),
            (36, 25, 18, 255),
            (22, 15, 10, 255),
        ),
        "metal": (
            (164, 172, 182, 255),
            (126, 134, 144, 255),
            (92, 99, 110, 255),
            (64, 70, 78, 255),
            (40, 44, 52, 255),
        ),
        "trim_hi": (118, 136, 154, 255),
        "trim_mid": (82, 98, 116, 255),
        "hem_dark": (36, 46, 60, 255),
    },
    2: {
        # T2: crisp glacier-blue cloth, pale ash-white fur, silver buckles & frost hem trim
        "cloth": (
            (114, 160, 198, 255),
            (84, 128, 168, 255),
            (58, 96, 134, 255),
            (40, 70, 102, 255),
            (26, 48, 74, 255),
            (16, 32, 52, 255),
        ),
        "mantle": (
            (96, 138, 176, 255),
            (70, 108, 146, 255),
            (48, 80, 114, 255),
            (32, 56, 84, 255),
            (20, 38, 60, 255),
            (12, 24, 40, 255),
        ),
        "fur": (
            (232, 238, 244, 255),
            (200, 210, 220, 255),
            (164, 176, 190, 255),
            (122, 136, 152, 255),
            (82, 94, 110, 255),
        ),
        "leather": (
            (116, 102, 104, 255),
            (88, 76, 80, 255),
            (64, 54, 60, 255),
            (44, 37, 44, 255),
            (28, 24, 30, 255),
            (18, 14, 20, 255),
        ),
        "metal": (
            (220, 232, 244, 255),
            (176, 192, 210, 255),
            (128, 144, 166, 255),
            (84, 98, 118, 255),
            (48, 58, 74, 255),
        ),
        "trim_hi": (176, 222, 244, 255),
        "trim_mid": (108, 168, 208, 255),
        "hem_dark": (24, 46, 70, 255),
    },
    3: {
        # T3: deep sapphire-ice cloth, snow-white fur, fine silver-ice engraving on belt & hems
        "cloth": (
            (92, 138, 196, 255),
            (64, 104, 162, 255),
            (42, 74, 126, 255),
            (28, 52, 94, 255),
            (18, 34, 66, 255),
            (10, 22, 46, 255),
        ),
        "mantle": (
            (74, 114, 168, 255),
            (52, 86, 136, 255),
            (34, 60, 104, 255),
            (22, 42, 76, 255),
            (14, 28, 52, 255),
            (8, 18, 36, 255),
        ),
        "fur": (
            (250, 252, 255, 255),
            (224, 234, 246, 255),
            (188, 204, 222, 255),
            (142, 160, 184, 255),
            (96, 114, 138, 255),
        ),
        "leather": (
            (98, 98, 116, 255),
            (72, 72, 90, 255),
            (52, 52, 68, 255),
            (34, 34, 48, 255),
            (22, 22, 34, 255),
            (12, 12, 22, 255),
        ),
        "metal": (
            (242, 250, 255, 255),
            (196, 218, 240, 255),
            (142, 170, 202, 255),
            (90, 116, 148, 255),
            (50, 68, 94, 255),
        ),
        "trim_hi": (214, 240, 255, 255),
        "trim_mid": (124, 188, 232, 255),
        "hem_dark": (14, 30, 56, 255),
    },
}


def build_cryomancer_model(tier: int):
    pal = CRYO_PALETTES[tier]
    cloth = pal["cloth"]
    mantle = pal["mantle"]
    fur = pal["fur"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]
    hem_dark = pal["hem_dark"]

    sheet = TextureSheet128()

    # Shared transparent pool for open caps (helm_d)
    tx, ty, _, _ = sheet.alloc_rect(18, 18)
    sheet.fill_face((tx, ty, 18, 18), C_TRANSPARENT)
    clear_18x18 = (tx, ty, 18, 18)

    # --- HEAD: Fur-trimmed winter hood with OPEN transparent 8x8 player face window ---
    # CRITICAL: share_sides=False so east (u=17 = -Z front) and west (u=0 = -Z front)
    # BOTH place the fluffy fur hood trim cleanly along the front face edge!
    helm_uvs = sheet.alloc_symmetric_box(18, 18, 18, share_caps=False, share_sides=False, share_back=False)
    helm_uvs["down"] = clear_18x18

    # Up face: ry=0 is +Z back, ry=17 is -Z front!
    hu = helm_uvs["up"]
    shade_cloth(sheet, hu, cloth, mode="hood_top", ao_top=False, ao_bottom=False, seed=11)
    shade_fur(sheet, hu, fur, direction="down", rx0=0, ry0=14, rx1=18, ry1=18, seed=13)
    if tier >= 2:
        sheet.hline(hu, 13, trim_hi if tier == 3 else trim_mid, 1, 17)

    # North face: open player face window aligned to MC 8x8 head (rx=1..16, ry=1..16)
    # Showing forehead, eyes (ry=8..11) and mouth/chin (ry=12..17) with NO tactical brow strap!
    hn = helm_uvs["north"]
    sheet.fill_face(hn, C_TRANSPARENT)
    # Cozy hood outer border: top fur overhang (ry=0..2) + thin side fur lining on outer pixels (rx=0, rx=17)
    shade_fur(sheet, hn, fur, direction="down", rx0=0, ry0=0, rx1=18, ry1=3, seed=17)
    # Soft curved upper corners leaving rx=1..16 wide open from ry=4..17 (and center from ry=3..17)
    sheet.set_px(hn, 0, 3, fur[2])
    sheet.set_px(hn, 1, 3, fur[1])
    sheet.set_px(hn, 16, 3, fur[1])
    sheet.set_px(hn, 17, 3, fur[2])
    # Outer vertical fur framing edges (ONLY rx=0 and rx=17 so standard 8x8 face rx=1..16 is 100% open!)
    shade_fur(sheet, hn, fur, direction="right", rx0=0, ry0=2, rx1=1, ry1=18, seed=19)
    shade_fur(sheet, hn, fur, direction="left", rx0=17, ry0=2, rx1=18, ry1=18, seed=23)
    # Subtle inner cloth shadow along very top pixel rim ry=0
    if tier >= 2:
        sheet.hline(hn, 0, trim_hi if tier == 3 else trim_mid, 2, 16)
    # Explicitly clear the entire 8x8 standard head opening (rx=1..16, ry=4..17, plus ry=3 center)
    sheet.fill_rect(hn, 1, 4, 17, 18, C_TRANSPARENT)
    sheet.fill_rect(hn, 2, 3, 16, 4, C_TRANSPARENT)

    # East face: u=0 is +Z BACK, u=17 is -Z FRONT!
    he = helm_uvs["east"]
    shade_cloth(sheet, he, cloth, mode="hood_side", ao_top=True, ao_bottom=True, seed=29)
    # Thick fluffy fur hood trim along the FRONT edge (rx=14..18)
    shade_fur(sheet, he, fur, direction="right", rx0=14, ry0=0, rx1=18, ry1=18, seed=31)
    if tier >= 2:
        sheet.vline(he, 13, trim_hi if tier == 3 else trim_mid, 1, 17)
        if tier == 3:
            for ry in range(2, 16, 3):
                sheet.set_px(he, 12, ry, trim_mid)
    # Mirror horizontally into West face so u=0 (-Z front) gets the exact same fur trim!
    mirror_rect_h(sheet, he, helm_uvs["west"])

    # South face (back of hood): draped cloth folds with soft hood center seam
    hs = helm_uvs["south"]
    shade_cloth(sheet, hs, cloth, mode="hood_back", ao_top=True, ao_bottom=True, seed=37)
    sheet.vline(hs, 8, cloth[5], 1, 17)
    sheet.vline(hs, 9, cloth[1], 1, 16)
    if tier == 3:
        # Fine continuous vertical silver-ice seam edging (no dotted eye-like spots!)
        sheet.vline(hs, 7, trim_mid, 2, 16)
        sheet.vline(hs, 10, trim_mid, 2, 16)
        sheet.hline(hs, 16, trim_hi, 3, 15)

    # Soft protruding front fur hood brim overhang (above forehead Y=31.4..32.8)
    peak_uvs = sheet.alloc_symmetric_box(19, 3, 4, share_caps=True, share_sides=True, share_back=False)
    for f in ("up", "north", "south", "east"):
        shade_fur(sheet, peak_uvs[f], fur, direction="down", seed=41 if f == "north" else 43)

    # Pointed draped winter hood tail at back of head (classic Cryomancer silhouette!)
    hmid_uvs = sheet.alloc_symmetric_box(13, 10, 6, share_caps=True, share_sides=True, share_back=False)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, hmid_uvs[f], cloth, mode="hood_back", ao_top=False, ao_bottom=True, seed=47)
    if tier >= 2:
        sheet.hline(hmid_uvs["south"], 8, trim_hi if tier == 3 else trim_mid, 1, 12)

    htip_uvs = sheet.alloc_symmetric_box(8, 6, 4, share_caps=True, share_sides=True, share_back=False)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, htip_uvs[f], cloth, mode="hood_back", ao_top=False, ao_bottom=False, seed=53)
    if tier == 3:
        sheet.hline(htip_uvs["south"], 4, trim_hi, 1, 7)

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], helm_uvs),
        make_geo_cube_128([-4.75, 31.3, -4.75], [9.5, 1.4, 2.2], peak_uvs),
        make_geo_cube_128([-3.2, 26.8, 3.2], [6.4, 5.0, 2.8], hmid_uvs, rotation=[-18, 0, 0], pivot=[0, 31.6, 4.2]),
        make_geo_cube_128([-2.0, 24.4, 4.2], [3.8, 3.2, 2.2], htip_uvs, rotation=[-30, 0, 0], pivot=[0, 27.6, 5.0]),
    ]

    # --- BODY: Insulated winter robe + fur-trimmed mantle + fur collar + leather belt ---
    body_uvs = sheet.alloc_symmetric_box(17, 25, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(body_uvs["up"], cloth[4])
    for f in ("north", "south", "east"):
        r = body_uvs[f]
        bw = r[2]
        shade_cloth(sheet, r, cloth, mode="quilted", ao_top=True, ao_bottom=True, seed=59 if f == "north" else 61)
        if f == "north":
            # Vertical overlapping winter coat front seam
            sheet.vline(r, 7, cloth[5], 4, 25)
            sheet.vline(r, 8, hem_dark, 4, 25)
            sheet.vline(r, 9, cloth[0], 5, 24)
            # Small fur-lined center trim stripe on T2/T3
            if tier == 1:
                for ty in (10, 14, 18):
                    sheet.set_px(r, 8, ty, metal[1])
            elif tier == 2:
                sheet.vline(r, 6, trim_mid, 7, 24)
                sheet.vline(r, 10, trim_mid, 7, 24)
                for ty in (10, 14, 18):
                    sheet.set_px(r, 8, ty, metal[0])
            else:
                sheet.vline(r, 6, trim_hi, 7, 24)
                sheet.vline(r, 10, trim_hi, 7, 24)
                for ty in range(8, 24, 3):
                    sheet.set_px(r, 5, ty, trim_mid)
                    sheet.set_px(r, 11, ty, trim_mid)
                for ty in (10, 14, 18):
                    sheet.set_px(r, 8, ty, metal[0])
        elif f == "south":
            sheet.vline(r, 8, cloth[5], 0, 25)
            sheet.vline(r, 9, cloth[1], 1, 24)
            if tier == 3:
                for ry in range(10, 24, 4):
                    sheet.set_px(r, 7, ry, trim_mid)
                    sheet.set_px(r, 10, ry, trim_mid)
        # Subtle hem trim on lower torso
        sheet.hline(r, 23, trim_hi if tier == 3 else (trim_mid if tier == 2 else hem_dark))
        sheet.hline(r, 24, hem_dark)

    # Insulated winter mantle/capelet with fluffy fur lower trim (X in [-4.75, 4.75])
    mantle_uvs = sheet.alloc_symmetric_box(19, 9, 11, share_caps=True, share_sides=True, share_back=False)
    shade_cloth(sheet, mantle_uvs["up"], mantle, mode="mantle", ao_top=False, ao_bottom=False, seed=67)
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, cloth[5])
    for f in ("north", "south", "east"):
        r = mantle_uvs[f]
        mw = r[2]
        shade_cloth(sheet, r, mantle, mode="mantle", ao_top=True, ao_bottom=False, seed=71 if f == "north" else 73)
        # Fluffy fur trim along entire lower edge of mantle
        shade_fur(sheet, r, fur, direction="down", rx0=0, ry0=5, rx1=mw, ry1=9, seed=79)
        if tier >= 2:
            sheet.hline(r, 4, trim_hi if tier == 3 else trim_mid, 0, mw)
            if tier == 3:
                for rx in range(2, mw - 2, 3):
                    sheet.set_px(r, rx, 3, trim_mid)
                    sheet.set_px(r, rx + 1, 4, metal[0])
        if f == "north":
            # Mantle center clasp (pewter T1 / brushed silver T2 / ornate silver-ice T3)
            sheet.vline(r, 9, cloth[5], 3, 9)
            sheet.fill_rect(r, 7, 1, 12, 4, metal[2])
            sheet.hline(r, 1, metal[0], 7, 12)
            sheet.set_px(r, 9, 2, metal[0] if tier >= 2 else metal[1])
            if tier == 3:
                sheet.set_px(r, 8, 2, trim_hi)
                sheet.set_px(r, 10, 2, trim_hi)

    # Cozy thick fur neck collar right below hood (X in [-4.65, 4.65])
    collar_uvs = sheet.alloc_symmetric_box(19, 3, 12, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_fur(sheet, collar_uvs[f], fur, direction="down", seed=83 if f == "north" else 89)

    # Sturdy winter leather belt (plain T1 / silver buckle T2 / fine silver-ice engraving T3)
    belt_uvs = sheet.alloc_symmetric_box(19, 4, 11, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(belt_uvs["up"], leather[4])
    for f in ("north", "south", "east"):
        r = belt_uvs[f]
        bw = r[2]
        shade_leather(sheet, r, leather, stitched=False, seed=97)
        sheet.hline(r, 0, leather[1], 1, bw - 1)
        sheet.hline(r, 3, leather[5])
        if tier == 3:
            # Fine continuous silver-ice engraved belt trim (subtle, never polka-dotted!)
            sheet.hline(r, 1, trim_mid, 1, bw - 1)
            sheet.hline(r, 2, leather[3], 1, bw - 1)
            for rx in (2, 5, 13, 16):
                if rx < bw - 1:
                    sheet.set_px(r, rx, 2, trim_hi)
        if f == "north":
            sheet.fill_rect(r, 7, 0, 12, 4, metal[2])
            sheet.hline(r, 0, metal[0], 7, 12)
            sheet.vline(r, 7, metal[0], 0, 4)
            sheet.fill_rect(r, 8, 1, 11, 3, leather[5])
            sheet.set_px(r, 9, 1, trim_hi if tier == 3 else metal[0])
        elif f == "east":
            sheet.set_px(r, 5, 1, metal[0] if tier >= 2 else metal[2])
        elif f == "south" and tier >= 2:
            sheet.set_px(r, 9, 1, metal[1])
            sheet.set_px(r, 9, 2, metal[3])

    # Small winter back belt pouch (oz=2.4 >= 2.0, oy=11.6 >= 6.5)
    bpouch_uvs = sheet.alloc_symmetric_box(6, 4, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, bpouch_uvs[f], leather, stitched=False, seed=101)
    sheet.hline(bpouch_uvs["north"], 1, leather[5])
    sheet.set_px(bpouch_uvs["north"], 2, 2, metal[0] if tier >= 2 else metal[1])
    sheet.set_px(bpouch_uvs["north"], 3, 2, metal[1] if tier >= 2 else metal[2])

    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.6, 4.7], body_uvs),
        make_geo_cube_128([-4.75, 19.6, -2.8], [9.5, 4.5, 5.6], mantle_uvs),
        make_geo_cube_128([-4.65, 22.8, -2.9], [9.3, 1.6, 5.8], collar_uvs),
        make_geo_cube_128([-4.65, 12.6, -2.65], [9.3, 2.0, 5.3], belt_uvs),
        make_geo_cube_128([1.0, 11.6, 2.4], [3.0, 2.2, 1.1], bpouch_uvs),
    ]

    # --- LEGGING TORSO LAYER: Waist robe flap (oy=11.1 >= 11.0) ---
    skirt_uvs = sheet.alloc_symmetric_box(18, 7, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(skirt_uvs["up"], cloth[4])
    for f in ("north", "east"):
        r = skirt_uvs[f]
        shade_cloth(sheet, r, cloth, mode="vertical", ao_top=True, ao_bottom=True, seed=103)
        sheet.hline(r, 0, leather[4])
        if tier >= 2:
            sheet.hline(r, 5, trim_hi if tier == 3 else trim_mid)
        sheet.hline(r, 6, hem_dark)
        if f == "north":
            sheet.vline(r, 8, cloth[5], 1, 7)
            sheet.vline(r, 9, cloth[0], 1, 6)
            if tier == 3:
                sheet.vline(r, 7, trim_hi, 1, 6)
                sheet.vline(r, 10, trim_hi, 1, 6)
    leg_torso_cubes = [make_geo_cube_128([-4.45, 11.1, -2.45], [8.9, 3.6, 4.9], skirt_uvs)]

    # --- ARMS: Insulated winter sleeves + fluffy fur cuffs + soft fur shoulder tufts ---
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], cloth[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, cloth, mode="quilted", ao_top=True, ao_bottom=True, seed=107 if f == "north" else 109)
        if tier >= 2:
            sheet.hline(r, 10, trim_hi if tier == 3 else trim_mid, 0, 9)
            sheet.hline(r, 11, cloth[5])
            if tier == 3:
                for rx in range(1, 8, 2):
                    sheet.set_px(r, rx, 9, trim_mid)
        # Insulated leather winter gloves
        sheet.fill_rect(r, 0, 20, 9, 25, leather[3])
        sheet.hline(r, 20, leather[1], 1, 8)
        sheet.hline(r, 24, leather[5])

    fcuff_uvs = sheet.alloc_symmetric_box(10, 5, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_fur(sheet, fcuff_uvs[f], fur, direction="down", seed=113 if f == "north" else 127)

    # Soft low-profile fur shoulder drape (|X_min| = 5.15 -> 0.65u clear of head base 4.50, 0.40u clear of fur peak 4.75!)
    shfur_uvs = sheet.alloc_symmetric_box(7, 3, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_fur(sheet, shfur_uvs[f], fur, direction="down", seed=131 if f == "north" else 137)

    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.6, 4.6], arm_uvs),
        make_geo_cube_128([-8.6, 12.4, -2.6], [5.0, 2.3, 5.2], fcuff_uvs),
        make_geo_cube_128([-8.65, 22.7, -2.6], [3.5, 1.6, 5.2], shfur_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.6, 4.6], arm_uvs),
        make_geo_cube_128([3.6, 12.4, -2.6], [5.0, 2.3, 5.2], fcuff_uvs),
        make_geo_cube_128([5.15, 22.7, -2.6], [3.5, 1.6, 5.2], shfur_uvs),
    ]

    # --- LEGS: Lower winter robe panels over insulated trousers (Y_max = 12.0!) ---
    leg_uvs = sheet.alloc_symmetric_box(9, 20, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], cloth[4])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, cloth, mode="vertical", ao_top=True, ao_bottom=True, seed=139 if f == "north" else 149)
        # Soft vertical edge shading so the two split robe panels separate cleanly
        if f in ("north", "south"):
            sheet.vline(r, 0, cloth[4], 1, 14)
            sheet.vline(r, 8, cloth[4], 1, 14)
        # Robe skirt hem down to ry=14, insulated dark trouser showing ry=15..19
        sheet.fill_rect(r, 0, 15, 9, 20, hem_dark)
        if tier == 1:
            sheet.hline(r, 13, mantle[3])
            sheet.hline(r, 14, cloth[5])
        elif tier == 2:
            # Crisp frost hem trim
            sheet.hline(r, 12, trim_mid)
            sheet.hline(r, 13, trim_hi)
            sheet.hline(r, 14, cloth[5])
        else:
            # Fine continuous silver-ice engraved hem trim
            sheet.hline(r, 11, trim_mid)
            sheet.hline(r, 12, trim_hi)
            sheet.hline(r, 13, mantle[4])
            for rx in (1, 4, 7):
                sheet.set_px(r, rx, 13, metal[0])
            sheet.hline(r, 14, cloth[5])
        if f == "north" and tier == 3:
            sheet.vline(r, 4, trim_mid, 2, 10)

    rleg_cubes = [make_geo_cube_128([-4.3, 1.8, -2.35], [4.3, 10.2, 4.7], leg_uvs)]
    lleg_cubes = [make_geo_cube_128([0.0, 1.8, -2.35], [4.3, 10.2, 4.7], leg_uvs)]

    # --- BOOTS: Fur-trimmed winter boots (Y_max = 6.4 <= 12.0) ---
    boot_uvs = sheet.alloc_symmetric_box(9, 13, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], leather[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        bw = r[2]
        shade_leather(sheet, r, leather, stitched=False, seed=151 if f == "north" else 157)
        # Fluffy fur top boot cuff
        shade_fur(sheet, r, fur, direction="down", rx0=0, ry0=0, rx1=bw, ry1=4, seed=163)
        if tier >= 2:
            sheet.hline(r, 4, trim_hi if tier == 3 else trim_mid, 1, bw - 1)
        # Leather winter strap & buckle
        sheet.hline(r, 7, leather[5])
        sheet.hline(r, 8, leather[1], 1, bw - 1)
        if f == "east":
            sheet.set_px(r, 5, 8, metal[0] if tier >= 2 else metal[2])
        # Heavy dark winter sole
        sheet.fill_rect(r, 0, 11, bw, 13, leather[5])
        sheet.hline(r, 12, (12, 14, 18, 255))

    rboot_cubes = [make_geo_cube_128([-4.4, 0.0, -2.45], [4.4, 6.4, 4.9], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([0.0, 0.0, -2.45], [4.4, 6.4, 4.9], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_cryomancer_icons(tier: int):
    pal = CRYO_PALETTES[tier]
    cloth = pal["cloth"]
    mantle = pal["mantle"]
    fur = pal["fur"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]

    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        # Fur-trimmed winter hood with OPEN face window!
        for y in range(2, 13):
            for x in range(3, 13):
                if y == 2 and (x <= 5 or x >= 10):
                    continue
                if y == 3 and (x <= 4 or x >= 11):
                    continue
                if 6 <= y <= 11 and 5 <= x <= 10:
                    continue  # open transparent face window!
                if y == 5 and 5 <= x <= 10:
                    col = fur[0 if (x % 2 == 0) else 1]
                elif y >= 6 and x in (4, 11):
                    col = fur[1 if y % 2 == 0 else 2]
                elif y == 12 and x in (4, 11):
                    col = fur[2]
                elif y == 12 and 5 <= x <= 10:
                    continue
                else:
                    col = cloth[1 if y <= 5 else 2]
                pset(im, x, y, col)
        if tier >= 2:
            pset(im, 6, 4, trim_hi if tier == 3 else trim_mid)
            pset(im, 9, 4, trim_hi if tier == 3 else trim_mid)
        if tier == 3:
            pset(im, 7, 3, trim_hi)
            pset(im, 8, 3, trim_hi)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 11 and x == 3:
                    continue
                if y == 3 and x >= 5:
                    col = fur[0 if x % 2 == 0 else 1]  # cozy fur collar
                elif y == 6:
                    col = fur[1 if x % 2 == 0 else 2]  # mantle fur trim
                elif y <= 5:
                    col = mantle[1 if x <= 5 else 2]
                elif y == 9:
                    col = leather[2]
                else:
                    col = cloth[1 if x in (5, 6) else 2]
                put_sym(im, x, y, col)
        # Fur sleeve cuffs
        pset(im, 3, 9, fur[1])
        pset(im, 12, 9, fur[1])
        # Mantle clasp + belt buckle
        pset(im, 7, 4, metal[0])
        pset(im, 8, 4, metal[1])
        pset(im, 7, 9, metal[0])
        pset(im, 8, 9, trim_hi if tier == 3 else metal[2])
        if tier >= 2:
            pset(im, 6, 11, trim_hi if tier == 3 else trim_mid)
            pset(im, 9, 11, trim_hi if tier == 3 else trim_mid)

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, leather[2] if y == 2 else cloth[2])
        pset(im, 7, 2, metal[0])
        pset(im, 8, 2, trim_hi if tier == 3 else metal[2])
        for y in range(5, 14):
            for x in range(4, 7):
                if y == 11 and tier >= 2:
                    col = trim_hi if tier == 3 else trim_mid
                elif y >= 12:
                    col = pal["hem_dark"]
                else:
                    col = cloth[1 if x == 5 else 3]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                if y in (6, 7):
                    col = fur[0 if (y == 6 and x == 4) else 1]
                elif y == 10 and x == 5:
                    col = metal[0]
                else:
                    col = leather[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, leather[4])
            put_sym(im, x, 12, leather[5])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"cryomancer_t{tier}")


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    for d in (geo_dir, tex_dir, bb_dir):
        d.mkdir(parents=True, exist_ok=True)

    blank_em = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    preview_rows = []

    # --- 1. apprentice_mage ---
    ap_bones, ap_sheet = build_apprentice_mage()
    ap_geo = to_geckolib_json(ap_bones)
    ap_stats = validate_strict_guardrails(ap_geo, "apprentice_mage", head_base_max_x=4.50, shoulder_min_abs_x=None)
    ap_blocky, ap_same = is_2x_blocky(ap_sheet.base)
    assert not ap_blocky, f"apprentice_mage texture looks 2x blocky ({ap_same:.3f})"

    with open(geo_dir / "apprentice_mage.geo.json", "w", encoding="utf-8") as f:
        json.dump(ap_geo, f, indent=2)
    ap_sheet.base.save(tex_dir / "apprentice_mage.png")
    with open(bb_dir / "apprentice_mage.bbmodel", "w", encoding="utf-8") as f:
        json.dump(to_bbmodel_json("apprentice_mage", ap_bones, ap_sheet.base), f, indent=2)

    ap_icons = make_apprentice_icons()
    for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), ap_icons):
        write_icon_and_model("apprentice_mage", slot, ic)

    print(
        f"OK apprentice_mage  | cubes={ap_stats['cubes']} | "
        f"density=[{ap_stats['min_density']:.2f}, {ap_stats['max_density']:.2f}] px/u | "
        f"atlas={ap_sheet.used_rows()}/128 ({ap_sheet.usage_pct():.1f}%) | "
        f"leg_ymax={ap_stats['leg_ymax']} | "
        f"2x_blocky={ap_blocky} (same2x2={ap_same:.2%})"
    )
    preview_rows.append(("APPRENTICE MAGE (Starter)", ap_bones, ap_sheet.base, ap_icons))

    # --- 2. cryomancer T1/T2/T3 (1 shared geo + bbmodel, 3 textures, 12 icons) ---
    cr_geo_ref = None
    cr_bones_ref = None
    for tier in (1, 2, 3):
        name = f"cryomancer_t{tier}"
        bones, sheet = build_cryomancer_model(tier)
        geo = to_geckolib_json(bones)
        stats = validate_strict_guardrails(geo, name, head_base_max_x=4.75, shoulder_min_abs_x=5.15)
        blocky, same_frac = is_2x_blocky(sheet.base)
        assert not blocky, f"{name} texture looks 2x blocky ({same_frac:.3f})"

        if cr_geo_ref is None:
            cr_geo_ref = geo
            cr_bones_ref = bones
            with open(geo_dir / "cryomancer.geo.json", "w", encoding="utf-8") as f:
                json.dump(geo, f, indent=2)
            with open(bb_dir / "cryomancer.bbmodel", "w", encoding="utf-8") as f:
                json.dump(to_bbmodel_json("cryomancer", bones, sheet.base), f, indent=2)
        else:
            assert geo == cr_geo_ref, f"{name}: geometry/UV mismatch with cryomancer_t1!"

        sheet.base.save(tex_dir / f"{name}.png")
        icons = make_cryomancer_icons(tier)
        for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), icons):
            write_icon_and_model(name, slot, ic)

        print(
            f"OK {name:16s} | cubes={stats['cubes']} | "
            f"density=[{stats['min_density']:.2f}, {stats['max_density']:.2f}] px/u | "
            f"atlas={sheet.used_rows()}/128 ({sheet.usage_pct():.1f}%) | "
            f"leg_ymax={stats['leg_ymax']} | s_clr={stats['shoulder_clearance']}u | "
            f"2x_blocky={blocky} (same2x2={same_frac:.2%})"
        )
        preview_rows.append((f"CRYOMANCER T{tier} (shared geo)", cr_bones_ref, sheet.base, icons))

    # --- Render clean multi-angle preview PNG ---
    row_h = 468
    canvas = Image.new("RGBA", (1300, 40 + row_h * len(preview_rows)), (24, 26, 32, 255))
    draw = ImageDraw.Draw(canvas)

    for idx, (label, bones, tex, icons) in enumerate(preview_rows):
        y0 = 24 + idx * row_h
        draw.rectangle([16, y0, 1284, y0 + row_h - 14], fill=(32, 35, 43, 255), outline=(58, 63, 76, 255))
        draw.text((30, y0 + 10), f"{label}  -  Front / Side / Back / 16x16 Icons / 128x128 Atlas", fill=(224, 212, 180, 255))

        for c_idx, (yaw, pitch, cap) in enumerate([(180, -5, "FRONT"), (90, -5, "SIDE"), (0, -5, "BACK")]):
            r_img = render_model_preview(bones, tex, blank_em, yaw, pitch, out_w=250, out_h=415)
            px = 28 + c_idx * 258
            py = y0 + 24
            canvas.alpha_composite(r_img, (px, py))
            draw.text((px + 106, py + 412), cap, fill=(160, 168, 184, 255))

        ic_x0 = 820
        ic_y0 = y0 + 132
        draw.text((ic_x0 + 26, ic_y0 - 20), "ICONS (4x)", fill=(168, 176, 192, 255))
        for i_idx, ic in enumerate(icons):
            gx = ic_x0 + (i_idx % 2) * 80
            gy = ic_y0 + (i_idx // 2) * 80
            draw.rectangle([gx - 4, gy - 4, gx + 68, gy + 68], fill=(44, 48, 58, 255), outline=(72, 78, 92, 255))
            canvas.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (gx, gy))

        ax, ay = 1020, y0 + 114
        draw.rectangle([ax - 2, ay - 2, ax + 234, ay + 234], fill=(16, 18, 22, 255), outline=(72, 78, 92, 255))
        canvas.alpha_composite(tex.resize((232, 232), Image.Resampling.NEAREST), (ax, ay))
        draw.text((ax + 70, ay - 20), "128x128 ATLAS", fill=(168, 176, 192, 255))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH)
    print(f"Saved preview -> {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
