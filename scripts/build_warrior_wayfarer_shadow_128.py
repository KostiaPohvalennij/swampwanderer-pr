#!/usr/bin/env python3
"""
Builds native 128x128 (uniform ~2 px/unit) armor assets (NO emissive _e.png masks):
  1. wayfarer_warrior (Starter Warrior: 1 geo, 1 bbmodel, 1 texture, 4 icons)
  2. shadow_assassin  (Mid-game Assassin T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons)

Reuses scripts/mage_armor_128_lib.py without modifying it.
Writes a clean multi-angle preview PNG (front / side / back + enlarged 16x16 icons)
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
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\wayfarer_shadow_mid_preview.png"
)

# ---------------------------------------------------------------------------
# HELPERS: deterministic grain, organic cloth, leather, forged metal, checks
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
            tone = 1.7 + v * 2.0
            if mode == "crown":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.9 - v * 1.7) * math.pi) * 0.65
                tone = 1.45 + v * 1.45 + dx * 0.6 - fold
            elif mode == "hood_front":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.3 + v * 1.6) * math.pi) * 0.70
                tone = 1.35 + v * 1.55 + dx * 0.5 - fold
            elif mode == "hood_side":
                diag = u * 1.6 - v * 1.2
                fold = math.sin(diag * math.pi * 1.5) * 0.80
                tone = 1.45 + v * 1.45 + u * 0.5 - fold
            elif mode == "hood_back":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.4 - v * 1.5) * math.pi) * 0.80
                tone = 1.6 + v * 1.65 + dx * 0.45 - fold
            elif mode == "shawl":
                diag = u * 1.8 + (1.0 - v) * 0.9
                fold = math.sin(diag * math.pi * 1.6) * 0.80
                tone = 1.45 + v * 1.5 - fold
            elif mode == "quilted":
                # Subtle diamond gambeson quilting
                d1 = (rx + ry) % 6
                d2 = (rx - ry) % 6
                tone = 1.7 + v * 1.6
                if d1 == 0 or d2 == 0:
                    tone += 1.55
                elif d1 == 1 or d2 == 1:
                    tone -= 0.55
                elif d1 == 3 and d2 == 3:
                    tone -= 0.35
            else:
                wave = math.sin((u * 2.1 + math.sin(v * math.pi) * 0.25) * math.pi) * 0.60
                tone -= wave

            hv = _hash2(rx, ry, seed)
            if hv < 28:
                tone += 0.42
            elif hv > 228:
                tone -= 0.38
            if ry % 2 == 1 and w >= 6 and hv < 88:
                tone += 0.18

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
            sheen = math.sin((u * 0.9 + v * 0.65) * math.pi) * 0.80
            crease = math.sin((v * 2.9 + u * 0.7) * math.pi) * 0.35
            tone = 2.4 + v * 1.4 - sheen + crease
            hv = _hash2(rx, ry, seed)
            if hv < 32:
                tone += 0.52
            elif hv > 224:
                tone -= 0.46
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


def shade_metal(
    sheet: TextureSheet128,
    rect,
    ramp,
    rivets: bool = True,
    ridge: bool = False,
    scratches: bool = True,
    seed: int = 31,
):
    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            band = math.sin(((u * 0.85 + v * 1.1) - 0.12) * math.pi * 1.55)
            tone = 2.9 - band * 1.35 + (v - 0.38) * 0.95
            if ridge and w >= 5:
                dist_c = abs(rx - cx) / max(1.0, cx)
                tone = 1.05 + dist_c * 2.8 + v * 0.75 - max(0.0, 0.32 - abs(v - 0.28)) * 1.4
                if abs(rx - cx) < 0.75:
                    tone -= 0.65
            hv = _hash2(rx, ry, seed)
            if hv < 36:
                tone += 0.60
            elif hv > 220:
                tone -= 0.56
            if w >= 3 and h >= 3:
                if ry == h - 1 or rx == w - 1:
                    tone = len(ramp) - 1
                elif ry == 0:
                    tone = min(tone, 0.6 if u < 0.72 else 2.0)
                elif rx == 0:
                    tone = min(tone, 1.2 if v < 0.68 else 2.8)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))

    if scratches and w >= 9 and h >= 6:
        sx0 = 2 + (seed % max(1, w - 5))
        sy0 = 2 + ((seed // 3) % max(1, h - 4))
        for step in range(min(3, w - sx0 - 1, h - sy0 - 1)):
            sheet.set_px(rect, sx0 + step, sy0 + step, ramp[1])
            if sy0 + step + 1 < h - 1:
                sheet.set_px(rect, sx0 + step, sy0 + step + 1, ramp[len(ramp) - 1])

    if rivets and w >= 6 and h >= 6:
        for rx, ry in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
            sheet.set_px(rect, rx, ry, ramp[0])
            if ry + 1 < h:
                sheet.set_px(rect, rx, ry + 1, ramp[len(ramp) - 1])


def is_2x_blocky(img: Image.Image) -> tuple[bool, float]:
    """Returns (is_blocky, identical_2x2_fraction). True if >= 98% of opaque 2x2 blocks are uniform."""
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


def validate_strict_guardrails(geo_obj: dict, name: str, head_max_x: float, pauldron_min_abs_x: float):
    """Extra guardrails: leg Y_max <= 12.0 and pauldron clearance >= 0.25u from armorHead."""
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
    clearance = pauldron_min_abs_x - head_max_x
    assert clearance >= 0.25, (
        f"{name}: pauldron clearance {clearance:.3f}u < 0.25u "
        f"(pauldron |X|={pauldron_min_abs_x:.3f}, head |X|={head_max_x:.3f})"
    )
    stats["leg_ymax"] = round(leg_ymax, 3)
    stats["pauldron_clearance"] = round(clearance, 3)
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
# 1. WAYFARER WARRIOR (Starter Warrior)
# ===========================================================================
WF_IRON = (
    (194, 200, 206, 255),  # 0: glint
    (152, 158, 166, 255),  # 1: bright steel
    (112, 118, 126, 255),  # 2: weathered iron
    (78, 82, 88, 255),     # 3: mid-dark iron
    (48, 52, 57, 255),     # 4: shaded iron
    (26, 28, 32, 255),     # 5: deep seam
)
WF_GAMBESON = (
    (116, 122, 100, 255),  # 0: highlight
    (94, 100, 81, 255),    # 1: lit olive-grey
    (74, 79, 64, 255),     # 2: base olive-grey
    (56, 60, 48, 255),     # 3: shadow
    (38, 41, 33, 255),     # 4: crease
    (24, 26, 21, 255),     # 5: deep AO
)
WF_LEATHER = (
    (142, 100, 66, 255),   # 0: worn edge highlight
    (114, 78, 49, 255),    # 1: warm brown
    (88, 59, 36, 255),     # 2: saddle leather
    (64, 42, 26, 255),     # 3: dark brown
    (44, 28, 17, 255),     # 4: shadow
    (27, 17, 10, 255),     # 5: deep seam
)
WF_BRASS = (
    (218, 184, 110, 255),
    (176, 140, 74, 255),
    (132, 100, 48, 255),
    (88, 64, 28, 255),
    (50, 36, 16, 255),
)
WF_TROUSERS = (
    (92, 95, 92, 255),
    (72, 75, 73, 255),
    (54, 57, 56, 255),
    (38, 41, 41, 255),
    (25, 27, 28, 255),
    (16, 17, 18, 255),
)


def build_wayfarer_warrior():
    sheet = TextureSheet128()

    # Shared transparent pool for open caps (down/up) so densities stay ~2.0 px/u
    tx, ty, _, _ = sheet.alloc_rect(19, 19)
    sheet.fill_face((tx, ty, 19, 19), C_TRANSPARENT)
    clear_19x19 = (tx, ty, 19, 19)
    clear_18x11 = (tx, ty, 18, 11)

    # --- HEAD: Open travel-worn iron helm/cap with leather chin/rim strap (X in [-4.9, 4.9]) ---
    helm_uvs = sheet.alloc_symmetric_box(19, 18, 19, share_caps=False, share_sides=True, share_back=False)
    helm_uvs["down"] = clear_19x19

    # Up dome: hammered forged iron with subtle ridge seam
    shade_metal(sheet, helm_uvs["up"], WF_IRON, rivets=False, ridge=True, scratches=True, seed=11)
    sheet.vline(helm_uvs["up"], 9, WF_IRON[0], 1, 18)
    sheet.vline(helm_uvs["up"], 10, WF_IRON[4], 1, 18)

    # North face: open face window framed by iron brow + leather cheek/chin strap
    hn = helm_uvs["north"]
    shade_metal(sheet, hn, WF_IRON, rivets=False, ridge=True, scratches=True, seed=13)
    # Brow rim band & rivets (ry=4..5)
    sheet.fill_rect(hn, 0, 5, 19, 6, WF_LEATHER[3])
    sheet.hline(hn, 5, WF_LEATHER[1], 1, 18)
    for rx in (3, 7, 11, 15):
        sheet.set_px(hn, rx, 3, WF_BRASS[1])
        sheet.set_px(hn, rx, 4, WF_IRON[5])
    # Huge open face window (transparent!) leaving solid connected iron/leather frame
    for ry in range(6, 16):
        cut0, cut1 = (2, 17) if ry >= 8 else (3, 16)
        for rx in range(cut0, cut1):
            sheet.set_px(hn, rx, ry, C_TRANSPARENT)
    # Side leather cheek straps running cleanly into chin strap (ry=6..17)
    for ry in range(6, 18):
        for rx in (0, 1):
            sheet.set_px(hn, rx, ry, WF_LEATHER[2 if rx == 1 else 4])
        for rx in (17, 18):
            sheet.set_px(hn, rx, ry, WF_LEATHER[2 if rx == 17 else 4])
    # Subtle inner brow corner bevels at ry=6..7
    sheet.set_px(hn, 2, 6, WF_IRON[4])
    sheet.set_px(hn, 16, 6, WF_IRON[4])
    sheet.set_px(hn, 2, 7, WF_IRON[5])
    sheet.set_px(hn, 16, 7, WF_IRON[5])
    # Chin strap (ry=16..17) with small brass buckle
    sheet.fill_rect(hn, 0, 16, 19, 18, WF_LEATHER[3])
    sheet.hline(hn, 16, WF_LEATHER[1], 1, 18)
    sheet.hline(hn, 17, WF_LEATHER[5])
    sheet.fill_rect(hn, 2, 16, 5, 18, WF_BRASS[2])
    sheet.set_px(hn, 2, 16, WF_BRASS[0])
    sheet.set_px(hn, 3, 17, WF_LEATHER[5])

    # East/West side: iron dome + leather rim band + cheek strap (u=0 is +Z BACK, u=18 is -Z FRONT!)
    he = helm_uvs["east"]
    shade_metal(sheet, he, WF_IRON, rivets=False, scratches=True, seed=17)
    # Brow leather band across upper rim
    sheet.fill_rect(he, 0, 5, 19, 7, WF_LEATHER[3])
    sheet.hline(he, 5, WF_LEATHER[1], 1, 18)
    sheet.hline(he, 6, WF_LEATHER[5])
    # Solid weathered iron nape guard across rear/side (rx=0..14) with lower riveted rim
    sheet.fill_rect(he, 0, 13, 15, 15, WF_LEATHER[3])
    sheet.hline(he, 13, WF_LEATHER[1], 0, 15)
    sheet.hline(he, 14, WF_LEATHER[5], 0, 15)
    sheet.set_px(he, 5, 14, WF_BRASS[1])
    sheet.fill_rect(he, 0, 15, 15, 18, WF_GAMBESON[4])
    sheet.hline(he, 17, WF_GAMBESON[5], 0, 15)
    # Leather cheek strap running down the FRONT edge (rx=15..18) into chin strap!
    for ry in range(7, 18):
        for rx in range(15, 19):
            sheet.set_px(he, rx, ry, WF_LEATHER[2 if rx in (16, 17) else 4])
        if ry == 11:
            sheet.set_px(he, 16, ry, WF_BRASS[1])
    sheet.fill_rect(he, 14, 15, 19, 18, WF_LEATHER[3])
    sheet.hline(he, 16, WF_LEATHER[1], 15, 19)
    sheet.hline(he, 17, WF_LEATHER[5], 14, 19)

    # South back: full weathered iron nape guard with riveted leather trim
    hs = helm_uvs["south"]
    shade_metal(sheet, hs, WF_IRON, rivets=True, ridge=True, scratches=True, seed=23)
    sheet.fill_rect(hs, 0, 5, 19, 7, WF_LEATHER[3])
    sheet.hline(hs, 5, WF_LEATHER[1], 1, 18)
    sheet.fill_rect(hs, 0, 13, 19, 15, WF_LEATHER[3])
    sheet.hline(hs, 13, WF_LEATHER[1], 1, 18)
    for rx in (3, 9, 15):
        sheet.set_px(hs, rx, 14, WF_BRASS[1])
    sheet.fill_rect(hs, 0, 15, 19, 18, WF_GAMBESON[4])
    sheet.hline(hs, 17, WF_GAMBESON[5])

    # Modest kettle-helm brim band (X in [-4.9, 4.9], Y in [28.7, 29.6])
    brim_uvs = sheet.alloc_symmetric_box(20, 2, 20, share_caps=True, share_sides=True, share_back=True)
    shade_metal(sheet, brim_uvs["up"], WF_IRON, rivets=False, scratches=True, seed=29)
    sheet.border_rect(brim_uvs["up"], WF_IRON[4])
    # Subtle dark recessed inner edge so top looks hollowed cleanly around the cap
    for ry in range(1, 19):
        for rx in range(1, 19):
            if 1 < rx < 18 and 1 < ry < 18:
                sheet.set_px(brim_uvs["up"], rx, ry, WF_IRON[5])
    for f in ("north", "east"):
        r = brim_uvs[f]
        shade_metal(sheet, r, WF_IRON, rivets=False, scratches=False, seed=31)
        sheet.hline(r, 0, WF_IRON[0], 1, r[2] - 1)
        sheet.hline(r, 1, WF_IRON[4])

    # Low iron helm brow ridge comb
    comb_uvs = sheet.alloc_symmetric_box(3, 2, 17, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_metal(sheet, comb_uvs[f], WF_IRON, rivets=False, ridge=(f == "up"), scratches=False, seed=37)

    head_cubes = [
        make_geo_cube_128([-4.65, 23.4, -4.65], [9.3, 9.2, 9.3], helm_uvs),
        make_geo_cube_128([-4.9, 28.65, -4.9], [9.8, 0.85, 9.8], brim_uvs),
        make_geo_cube_128([-0.75, 32.25, -4.3], [1.5, 0.8, 8.6], comb_uvs),
    ]

    # --- BODY: Quilted olive-grey gambeson + forged iron chest plate + diagonal leather baldric ---
    gamb_uvs = sheet.alloc_symmetric_box(17, 26, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(gamb_uvs["up"], WF_GAMBESON[4])
    for f in ("north", "south", "east"):
        r = gamb_uvs[f]
        gw = r[2]
        shade_cloth(sheet, r, WF_GAMBESON, mode="quilted", ao_top=True, ao_bottom=True, seed=41 if f == "north" else 43)
        # Waist belt baked across gambeson base
        sheet.fill_rect(r, 0, 19, gw, 22, WF_LEATHER[3])
        sheet.hline(r, 19, WF_LEATHER[1], 1, gw - 1)
        sheet.hline(r, 21, WF_LEATHER[5])
        if f == "north":
            sheet.fill_rect(r, 7, 19, 10, 22, WF_BRASS[2])
            sheet.hline(r, 19, WF_BRASS[0], 7, 10)
            sheet.set_px(r, 8, 20, WF_LEATHER[5])
        elif f == "south":
            for rx in (3, 13):
                sheet.fill_rect(r, rx, 19, rx + 2, 22, WF_LEATHER[4])
                sheet.set_px(r, rx, 20, WF_BRASS[2])
        # Diagonal leather baldric continuation on lower torso
        if f == "north":
            for step in range(8):
                bx = 9 + step
                by = 12 + step
                for dx in (0, 1, 2):
                    if 0 <= bx + dx < gw and 0 <= by < 22:
                        sheet.set_px(r, bx + dx, by, WF_LEATHER[1 if dx == 1 else 3])
        elif f == "south":
            for step in range(8):
                bx = 8 - step
                by = 12 + step
                for dx in (0, 1, 2):
                    if 0 <= bx + dx < gw and 0 <= by < 22:
                        sheet.set_px(r, bx + dx, by, WF_LEATHER[2 if dx == 1 else 4])

    # Forged iron chest cuirass overlay (Y in [15.8, 24.0])
    cuirass_uvs = sheet.alloc_symmetric_box(18, 16, 11, share_caps=False, share_sides=True, share_back=False)
    cuirass_uvs["down"] = clear_18x11
    shade_metal(sheet, cuirass_uvs["up"], WF_IRON, rivets=False, scratches=False, seed=47)
    # Dark gambeson collar opening on top face
    sheet.fill_rect(cuirass_uvs["up"], 4, 2, 14, 9, WF_GAMBESON[4])
    sheet.border_rect(cuirass_uvs["up"], WF_LEATHER[4])

    for f in ("north", "south"):
        r = cuirass_uvs[f]
        shade_metal(sheet, r, WF_IRON, rivets=True, ridge=True, scratches=True, seed=53 if f == "north" else 59)
        # Neckline gambeson & leather rim
        sheet.fill_rect(r, 5, 0, 13, 2, WF_GAMBESON[3])
        sheet.hline(r, 2, WF_LEATHER[3], 5, 13)
        sheet.hline(r, 1, WF_LEATHER[1], 6, 12)
        # Forged waist flare border
        sheet.hline(r, 14, WF_IRON[1], 1, 17)
        sheet.hline(r, 15, WF_IRON[5])
        # Diagonal leather baldric strap sweeping across breastplate/backplate
        for ry in range(16):
            if f == "north":
                bx = 1 + ry  # top-left (right shoulder) down to bottom-right (left hip)
            else:
                bx = 14 - ry  # wraps continuously across the back
            for dx in (0, 1, 2):
                px = bx + dx
                if 0 <= px < 18:
                    col = WF_LEATHER[0] if (dx == 1 and ry % 3 == 0) else (WF_LEATHER[2] if dx == 1 else WF_LEATHER[4])
                    sheet.set_px(r, px, ry, col)
        # Aged brass baldric clasp/buckle
        if f == "north":
            sheet.fill_rect(r, 7, 7, 11, 10, WF_BRASS[2])
            sheet.hline(r, 7, WF_BRASS[0], 7, 11)
            sheet.vline(r, 7, WF_BRASS[0], 7, 10)
            sheet.fill_rect(r, 8, 8, 10, 9, WF_LEATHER[5])
            sheet.set_px(r, 8, 8, WF_BRASS[0])
        else:
            sheet.fill_rect(r, 7, 7, 10, 10, WF_BRASS[3])
            sheet.set_px(r, 8, 8, WF_BRASS[1])

    # East/West side of cuirass: buckled leather side straps over olive gambeson
    ce = cuirass_uvs["east"]
    shade_cloth(sheet, ce, WF_GAMBESON, mode="quilted", ao_top=True, ao_bottom=True, seed=61)
    for sy in (5, 11):
        sheet.fill_rect(ce, 0, sy, 11, sy + 2, WF_LEATHER[3])
        sheet.hline(ce, sy, WF_LEATHER[1], 1, 10)
        sheet.set_px(ce, 5, sy, WF_BRASS[1])
        sheet.set_px(ce, 5, sy + 1, WF_BRASS[3])
    sheet.fill_rect(ce, 0, 0, 11, 2, WF_IRON[3])

    # Raised belt band with brass buckle
    belt_uvs = sheet.alloc_symmetric_box(19, 4, 10, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(belt_uvs["up"], WF_LEATHER[4])
    for f in ("north", "south", "east"):
        r = belt_uvs[f]
        bw = r[2]
        shade_leather(sheet, r, WF_LEATHER, stitched=False, seed=67)
        sheet.hline(r, 0, WF_LEATHER[1], 1, bw - 1)
        sheet.hline(r, 3, WF_LEATHER[5])
        if f == "north":
            sheet.fill_rect(r, 7, 0, 12, 4, WF_BRASS[2])
            sheet.hline(r, 0, WF_BRASS[0], 7, 12)
            sheet.vline(r, 7, WF_BRASS[0], 0, 4)
            sheet.vline(r, 11, WF_BRASS[4], 0, 4)
            sheet.fill_rect(r, 8, 1, 11, 3, WF_LEATHER[5])
            sheet.set_px(r, 9, 1, WF_BRASS[0])
        elif f == "south":
            # Modest traveler belt pouch on back
            sheet.fill_rect(r, 2, 0, 7, 4, WF_LEATHER[2])
            sheet.hline(r, 0, WF_LEATHER[0], 2, 7)
            sheet.set_px(r, 4, 2, WF_BRASS[1])
            sheet.set_px(r, 14, 1, WF_BRASS[2])
        else:
            sheet.set_px(r, 5, 1, WF_BRASS[1])

    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.8, 4.7], gamb_uvs),
        make_geo_cube_128([-4.6, 15.8, -2.65], [9.2, 8.2, 5.3], cuirass_uvs),
        make_geo_cube_128([-4.65, 12.5, -2.6], [9.3, 1.9, 5.2], belt_uvs),
    ]

    # --- LEGGING TORSO LAYER: Gambeson lower skirt lap (Y in [11.2, 15.6]) ---
    skirt_uvs = sheet.alloc_symmetric_box(18, 9, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(skirt_uvs["up"], WF_GAMBESON[4])
    for f in ("north", "east"):
        r = skirt_uvs[f]
        shade_cloth(sheet, r, WF_GAMBESON, mode="quilted", ao_top=True, ao_bottom=True, seed=71)
        sheet.hline(r, 0, WF_LEATHER[4])
        sheet.hline(r, 8, WF_LEATHER[3])
        if f == "north":
            sheet.vline(r, 8, WF_GAMBESON[5], 1, 9)
            sheet.vline(r, 9, WF_GAMBESON[1], 1, 8)
    leg_torso_cubes = [
        make_geo_cube_128([-4.45, 11.2, -2.45], [8.9, 4.4, 4.9], skirt_uvs),
    ]

    # --- ARMS: Quilted gambeson sleeves + leather bracers + simple forged steel pauldrons ---
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], WF_GAMBESON[3])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, WF_GAMBESON, mode="quilted", ao_top=True, ao_bottom=True, seed=73 if f == "north" else 79)
        # Elbow pad seam
        sheet.fill_rect(r, 0, 10, 9, 13, WF_LEATHER[3])
        sheet.hline(r, 10, WF_LEATHER[1], 1, 8)
        sheet.hline(r, 12, WF_LEATHER[5])
        # Laced leather bracer on forearm
        shade_leather(sheet, (r[0], r[1] + 13, 9, 8), WF_LEATHER, stitched=True, seed=83)
        sheet.hline(r, 13, WF_IRON[2], 1, 8)
        sheet.hline(r, 14, WF_IRON[4])
        sheet.set_px(r, 4, 16, WF_BRASS[1])
        sheet.set_px(r, 4, 18, WF_BRASS[2])
        # Traveler leather glove wrap
        sheet.fill_rect(r, 0, 21, 9, 25, WF_LEATHER[4])
        sheet.hline(r, 21, WF_LEATHER[1], 1, 8)
        sheet.hline(r, 24, WF_LEATHER[5])

    # Simple forged steel pauldrons (X_min/max >= 5.25 -> >= 0.35u clear of head brim 4.90!)
    p_cap_uvs = sheet.alloc_symmetric_box(7, 8, 11, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_metal(sheet, p_cap_uvs[f], WF_IRON, rivets=(f == "east"), ridge=(f == "east"), scratches=True, seed=89)
        sheet.hline(p_cap_uvs[f], p_cap_uvs[f][3] - 1, WF_LEATHER[4])
        if f == "east":
            sheet.hline(p_cap_uvs[f], 0, WF_IRON[0], 1, 10)
            sheet.set_px(p_cap_uvs[f], 5, 3, WF_BRASS[1])

    p_lame_uvs = sheet.alloc_symmetric_box(2, 5, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_metal(sheet, p_lame_uvs[f], WF_IRON, rivets=False, scratches=False, seed=97)
        sheet.hline(p_lame_uvs[f], 0, WF_IRON[1])
        sheet.hline(p_lame_uvs[f], p_lame_uvs[f][3] - 1, WF_IRON[5])

    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([-8.8, 20.6, -2.65], [3.55, 3.85, 5.3], p_cap_uvs),
        make_geo_cube_128([-9.0, 18.6, -2.45], [1.0, 2.5, 4.9], p_lame_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([5.25, 20.6, -2.65], [3.55, 3.85, 5.3], p_cap_uvs),
        make_geo_cube_128([8.0, 18.6, -2.45], [1.0, 2.5, 4.9], p_lame_uvs),
    ]

    # --- LEGS: Sturdy trousers + leather thigh strap + modest iron knee cop (Y_max <= 12.0!) ---
    leg_uvs = sheet.alloc_symmetric_box(9, 21, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], WF_TROUSERS[4])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, WF_TROUSERS, mode="vertical", ao_top=True, ao_bottom=True, seed=101 if f == "north" else 103)
        # Leather thigh strap
        sheet.fill_rect(r, 0, 4, 9, 6, WF_LEATHER[3])
        sheet.hline(r, 4, WF_LEATHER[1], 1, 8)
        if f == "east":
            sheet.set_px(r, 4, 5, WF_BRASS[1])
        # Modest iron knee cop on front
        if f == "north":
            shade_metal(sheet, (r[0] + 1, r[1] + 9, 7, 5), WF_IRON, rivets=False, ridge=True, scratches=False, seed=107)
            sheet.hline(r, 8, WF_LEATHER[4], 1, 8)
            sheet.hline(r, 14, WF_LEATHER[4], 1, 8)
        elif f == "south":
            sheet.hline(r, 10, WF_LEATHER[4], 1, 8)
            sheet.hline(r, 12, WF_LEATHER[4], 1, 8)
        else:
            sheet.hline(r, 11, WF_LEATHER[3], 1, 8)
            sheet.set_px(r, 4, 11, WF_BRASS[2])
        # Tucked cuff
        sheet.fill_rect(r, 0, 19, 9, 21, WF_LEATHER[4])

    # Small side hip tasset (Y in [7.8, 12.0], zero inner thigh overlap)
    tas_uvs = sheet.alloc_symmetric_box(2, 8, 9, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, tas_uvs[f], WF_LEATHER, stitched=(f == "east"), seed=109)
        if f == "east":
            sheet.hline(tas_uvs[f], 0, WF_IRON[2])
            sheet.hline(tas_uvs[f], 7, WF_IRON[3])
            sheet.set_px(tas_uvs[f], 4, 3, WF_BRASS[1])

    rleg_cubes = [
        make_geo_cube_128([-4.3, 1.6, -2.3], [4.6, 10.4, 4.6], leg_uvs),
        make_geo_cube_128([-4.8, 7.8, -2.2], [0.9, 4.2, 4.4], tas_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([-0.3, 1.6, -2.3], [4.6, 10.4, 4.6], leg_uvs),
        make_geo_cube_128([3.9, 7.8, -2.2], [0.9, 4.2, 4.4], tas_uvs),
    ]

    # --- BOOTS: Sturdy leather-and-iron boots (Y_max = 6.2 <= 12.0) ---
    boot_uvs = sheet.alloc_symmetric_box(10, 12, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], WF_LEATHER[4])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_leather(sheet, r, WF_LEATHER, stitched=False, seed=113 if f == "north" else 127)
        # Folded leather top cuff
        sheet.fill_rect(r, 0, 0, 10, 3, WF_LEATHER[2])
        sheet.hline(r, 0, WF_LEATHER[0], 1, 9)
        sheet.hline(r, 2, WF_LEATHER[5])
        if f == "north":
            # Modest forged iron shin & toe plate
            shade_metal(sheet, (r[0] + 1, r[1] + 4, 8, 5), WF_IRON, rivets=False, ridge=True, scratches=False, seed=131)
            sheet.fill_rect(r, 0, 9, 10, 11, WF_IRON[3])
            sheet.hline(r, 9, WF_IRON[1], 1, 9)
        else:
            sheet.hline(r, 5, WF_IRON[3], 1, 9)
            sheet.set_px(r, 5, 5, WF_BRASS[1])
            sheet.fill_rect(r, 0, 9, 10, 11, WF_LEATHER[4])
        # Thick iron-shod sole
        sheet.fill_rect(r, 0, 10, 10, 12, WF_IRON[4])
        sheet.hline(r, 11, WF_IRON[5])

    rboot_cubes = [make_geo_cube_128([-4.5, 0.0, -2.5], [5.0, 6.2, 5.0], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.5, 0.0, -2.5], [5.0, 6.2, 5.0], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_wayfarer_icons():
    def put_sym(im: Image.Image, x: int, y: int, col):
        pset(im, x, y, col)
        pset(im, 15 - x, y, col)

    def draw_helm(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 13):
                if y == 3 and (x <= 4 or x >= 11):
                    continue
                if 7 <= y <= 11 and 5 <= x <= 10:
                    continue  # open face window
                if y == 6:
                    col = WF_LEATHER[2] if x % 2 == 0 else WF_LEATHER[3]
                elif y == 12:
                    col = WF_BRASS[1] if x in (5, 6) else WF_LEATHER[3]
                elif y >= 7 and x in (4, 11):
                    col = WF_LEATHER[2]
                else:
                    col = WF_IRON[0 if (x in (7, 8) and y <= 5) else (1 if y <= 5 else 2)]
                pset(im, x, y, col)
        # Kettle brim tips
        for x in (2, 13):
            pset(im, x, 6, WF_IRON[1])
            pset(im, x, 7, WF_IRON[4])

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y <= 5 and x in (3, 4):
                    col = WF_IRON[1 if x == 3 else 2]  # steel pauldron
                elif y <= 9 and x >= 5:
                    col = WF_IRON[1 if (y == 4 or x == 5) else (2 if x == 6 else 3)]
                elif y == 10:
                    col = WF_LEATHER[2]
                else:
                    col = WF_GAMBESON[1 if x % 2 == 0 else 2]
                put_sym(im, x, y, col)
        # Diagonal leather baldric + brass clasp across iron chestplate
        for s in range(6):
            pset(im, 5 + s, 4 + s, WF_LEATHER[1 if s % 2 == 0 else 2])
            if 5 + s + 1 <= 10:
                pset(im, 5 + s + 1, 4 + s, WF_LEATHER[3])
        pset(im, 7, 7, WF_BRASS[0])
        pset(im, 8, 7, WF_BRASS[1])
        pset(im, 7, 10, WF_BRASS[1])
        pset(im, 8, 10, WF_BRASS[2])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, WF_LEATHER[2] if y == 2 else WF_GAMBESON[2])
        pset(im, 7, 2, WF_BRASS[1])
        pset(im, 8, 2, WF_BRASS[1])
        for y in range(5, 14):
            for x in range(4, 7):
                if y in (8, 9) and x == 5:
                    col = WF_IRON[1 if y == 8 else 2]
                else:
                    col = WF_TROUSERS[2 if x == 5 else 3]
                put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(6, 13):
            for x in range(3, 6):
                if y == 6:
                    col = WF_LEATHER[1]
                elif y in (9, 10) and x in (4, 5):
                    col = WF_IRON[1 if y == 9 else 2]
                else:
                    col = WF_LEATHER[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, WF_IRON[2])
            put_sym(im, x, 12, WF_IRON[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "wayfarer_warrior")


# ===========================================================================
# 2. SHADOW ASSASSIN (Mid-game T1 / T2 / T3 — SHARED GEO + BBMODEL!)
# ===========================================================================
SHADOW_PALETTES = {
    1: {
        "cloth": (
            (88, 92, 100, 255),
            (68, 72, 79, 255),
            (52, 55, 61, 255),
            (38, 41, 46, 255),
            (26, 28, 32, 255),
            (16, 17, 20, 255),
        ),
        "lining": (
            (102, 108, 120, 255),
            (80, 86, 98, 255),
            (60, 65, 75, 255),
            (42, 46, 54, 255),
            (27, 30, 36, 255),
        ),
        "leather": (
            (126, 88, 62, 255),
            (98, 67, 47, 255),
            (74, 50, 35, 255),
            (54, 36, 25, 255),
            (36, 23, 16, 255),
            (22, 14, 10, 255),
        ),
        "metal": (
            (148, 154, 162, 255),
            (114, 120, 128, 255),
            (84, 89, 96, 255),
            (58, 62, 68, 255),
            (36, 39, 44, 255),
            (20, 22, 26, 255),
        ),
        "trim_hi": (118, 124, 134, 255),
        "trim_mid": (82, 87, 96, 255),
        "knife_blade": (150, 156, 164, 255),
        "knife_hilt": (82, 56, 38, 255),
    },
    2: {
        "cloth": (
            (86, 84, 118, 255),
            (66, 64, 94, 255),
            (48, 47, 72, 255),
            (34, 33, 52, 255),
            (22, 21, 35, 255),
            (14, 13, 22, 255),
        ),
        "lining": (
            (108, 106, 146, 255),
            (82, 80, 116, 255),
            (58, 56, 86, 255),
            (38, 37, 60, 255),
            (24, 23, 40, 255),
        ),
        "leather": (
            (106, 72, 60, 255),
            (82, 54, 45, 255),
            (60, 39, 33, 255),
            (42, 27, 23, 255),
            (28, 18, 15, 255),
            (16, 10, 9, 255),
        ),
        "metal": (
            (196, 206, 220, 255),
            (150, 162, 178, 255),
            (106, 118, 134, 255),
            (70, 80, 94, 255),
            (42, 49, 60, 255),
            (22, 27, 34, 255),
        ),
        "trim_hi": (204, 214, 228, 255),
        "trim_mid": (132, 144, 162, 255),
        "knife_blade": (190, 200, 214, 255),
        "knife_hilt": (68, 62, 92, 255),
    },
    3: {
        "cloth": (
            (58, 56, 70, 255),
            (42, 40, 52, 255),
            (29, 28, 38, 255),
            (20, 19, 27, 255),
            (13, 12, 18, 255),
            (8, 7, 11, 255),
        ),
        "lining": (
            (138, 86, 158, 255),
            (106, 62, 122, 255),
            (76, 42, 90, 255),
            (50, 26, 62, 255),
            (30, 15, 38, 255),
        ),
        "leather": (
            (86, 56, 66, 255),
            (64, 41, 50, 255),
            (46, 29, 36, 255),
            (31, 19, 25, 255),
            (20, 12, 16, 255),
            (11, 7, 9, 255),
        ),
        "metal": (
            (218, 214, 232, 255),
            (168, 164, 188, 255),
            (118, 114, 138, 255),
            (76, 72, 94, 255),
            (44, 42, 58, 255),
            (22, 20, 30, 255),
        ),
        "trim_hi": (222, 190, 242, 255),
        "trim_mid": (152, 112, 184, 255),
        "knife_blade": (222, 224, 238, 255),
        "knife_hilt": (118, 68, 136, 255),
    },
}


def build_shadow_assassin_model(tier: int):
    """Allocates EVERY box in identical order for tiers 1/2/3 so 1 shared .geo.json fits all 3 PNGs."""
    pal = SHADOW_PALETTES[tier]
    cloth = pal["cloth"]
    lining = pal["lining"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]
    sheet = TextureSheet128()

    # Shared transparent pool for open overlay caps
    tx, ty, _, _ = sheet.alloc_rect(20, 20)
    sheet.fill_face((tx, ty, 20, 20), C_TRANSPARENT)
    clear_20x20 = (tx, ty, 20, 20)
    clear_18x18 = (tx, ty, 18, 18)
    clear_19x11 = (tx, ty, 19, 11)

    # --- 1. HEAD: 2-layer pointed cloth hood + deep shadowed face + subtle lower mask (NO glowing eyes!) ---
    in_face = sheet.alloc_rect(18, 18)
    in_void = sheet.alloc_rect(18, 18)
    sheet.fill_face(in_void, cloth[5])
    # Deep shadowed face void with very subtle tonal depth (no glow, no bright eyes)
    sheet.fill_face(in_face, (10, 9, 12, 255))
    for ry in range(18):
        for rx in range(18):
            if rx in (0, 17) or ry in (0, 1):
                sheet.set_px(in_face, rx, ry, (18, 17, 22, 255))
            elif 4 <= ry <= 8 and 3 <= rx <= 14:
                # Faint brow-shadow contour only
                if ry == 5 and (4 <= rx <= 7 or 10 <= rx <= 13):
                    sheet.set_px(in_face, rx, ry, (15, 14, 19, 255))
    # Subtle barely-visible non-emissive dark crimson eyes peeking from the hood darkness
    if tier == 1:
        eye_core, eye_edge, eye_dim = (118, 32, 36, 255), (62, 18, 22, 255), (30, 11, 14, 255)
    elif tier == 2:
        eye_core, eye_edge, eye_dim = (138, 36, 42, 255), (72, 20, 25, 255), (34, 12, 15, 255)
    else:
        eye_core, eye_edge, eye_dim = (158, 42, 48, 255), (84, 22, 28, 255), (40, 13, 17, 255)
    for ex0 in (3, 12):
        sheet.set_px(in_face, ex0, 6, eye_edge)
        sheet.set_px(in_face, ex0 + 1, 6, eye_core)
        sheet.set_px(in_face, ex0 + 2, 6, eye_edge)
        sheet.set_px(in_face, ex0, 7, eye_dim)
        sheet.set_px(in_face, ex0 + 1, 7, eye_edge)
        sheet.set_px(in_face, ex0 + 2, 7, eye_dim)
    # Subtle lower cloth mask / collar wrapping nose/mouth/chin (ry=9..17)
    shade_cloth(sheet, (in_face[0], in_face[1] + 9, 18, 9), lining, mode="hood_front", ao_top=False, ao_bottom=True, seed=11)
    # Curved slight peak over bridge of nose
    sheet.fill_rect(in_face, 6, 8, 12, 9, lining[1])
    sheet.hline(in_face, 8, lining[0], 7, 11)
    sheet.hline(in_face, 12, lining[4], 1, 17)
    sheet.hline(in_face, 15, lining[4], 2, 16)
    if tier == 2:
        sheet.hline(in_face, 9, trim_mid, 2, 16)
    elif tier == 3:
        sheet.hline(in_face, 9, trim_hi, 3, 15)
        sheet.set_px(in_face, 8, 8, trim_hi)
        sheet.set_px(in_face, 9, 8, trim_hi)

    inner_head_uvs = {
        "up": in_void, "down": clear_18x18,
        "north": in_face, "south": in_void, "east": in_void, "west": in_void,
    }

    hood_uvs = sheet.alloc_symmetric_box(20, 20, 20, share_caps=False, share_sides=True, share_back=False)
    hood_uvs["down"] = clear_20x20

    # Outer hood north: smooth pointed cloth arch opening (NO horns, NO bars, NO zippers!)
    hn = hood_uvs["north"]
    shade_cloth(sheet, hn, cloth, mode="hood_front", ao_top=True, ao_bottom=False, seed=13)
    for ry in range(20):
        if ry < 2:
            continue
        elif ry == 2:
            c0, c1 = 9, 11
        elif ry == 3:
            c0, c1 = 7, 13
        elif ry == 4:
            c0, c1 = 5, 15
        elif ry == 5:
            c0, c1 = 4, 16
        elif ry == 6:
            c0, c1 = 3, 17
        else:
            c0, c1 = 2, 18
        for rx in range(c0, c1):
            sheet.set_px(hn, rx, ry, C_TRANSPARENT)
        for ex in (c0 - 1, c1):
            if 0 <= ex < 20:
                if tier == 1:
                    col = cloth[0] if ry <= 7 else cloth[4]
                elif tier == 2:
                    col = trim_hi if ry <= 8 else trim_mid
                else:
                    col = trim_hi if ry <= 9 else lining[0]
                sheet.set_px(hn, ex, ry, col)
        for sx in (c0 - 2, c1 + 1):
            if 0 <= sx < 20:
                if tier == 3 and ry >= 3:
                    sheet.set_px(hn, sx, ry, lining[2])
                elif tier == 2 and ry >= 3:
                    sheet.set_px(hn, sx, ry, cloth[3])
                else:
                    sheet.set_px(hn, sx, ry, cloth[5])
    sheet.set_px(hn, 9, 0, cloth[0])
    sheet.set_px(hn, 10, 0, cloth[1])
    sheet.set_px(hn, 9, 1, trim_hi if tier >= 2 else cloth[1])
    sheet.set_px(hn, 10, 1, trim_mid if tier >= 2 else cloth[3])

    hu = hood_uvs["up"]
    shade_cloth(sheet, hu, cloth, mode="crown", ao_top=True, ao_bottom=True, seed=17)
    for ry in range(1, 19):
        sheet.set_px(hu, 9, ry, trim_mid if tier == 3 else cloth[1])
        sheet.set_px(hu, 10, ry, cloth[5])

    hs = hood_uvs["south"]
    shade_cloth(sheet, hs, cloth, mode="hood_back", ao_top=True, ao_bottom=True, seed=19)
    for ry in range(1, 18):
        sheet.set_px(hs, 9, ry, cloth[5])
        sheet.set_px(hs, 10, ry, trim_mid if (tier >= 2 and ry % 4 == 0) else cloth[1])

    # East/West side: u=18..19 is FRONT (-Z) arch edge!
    he = hood_uvs["east"]
    shade_cloth(sheet, he, cloth, mode="hood_side", ao_top=True, ao_bottom=True, seed=23)
    if tier >= 2:
        for ry in range(1, 19):
            sheet.set_px(he, 18, ry, trim_hi if (tier == 3 or ry <= 9) else trim_mid)
            sheet.set_px(he, 17, ry, lining[2] if tier == 3 else cloth[4])

    # Compact rear pointed cloth hood fold (oy >= 23.0)
    peak_uvs = sheet.alloc_symmetric_box(12, 5, 5, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_cloth(sheet, peak_uvs[f], cloth, mode="crown", ao_top=False, ao_bottom=True, seed=29)
        if tier == 3:
            sheet.hline(peak_uvs[f], 0, lining[3], 1, peak_uvs[f][2] - 1)

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], inner_head_uvs),
        make_geo_cube_128([-4.9, 23.1, -4.9], [9.8, 9.8, 9.8], hood_uvs),
        make_geo_cube_128([-3.0, 28.8, 4.5], [6.0, 2.4, 2.4], peak_uvs),
    ]

    # --- 2. BODY: Fitted leather tunic + short asymmetric shoulder shawl ---
    tunic_uvs = sheet.alloc_symmetric_box(17, 26, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(tunic_uvs["up"], leather[5])
    for f in ("north", "south", "east"):
        r = tunic_uvs[f]
        tw = r[2]
        shade_leather(sheet, r, leather, stitched=(f != "east"), seed=37 if f == "north" else 41)
        if f in ("north", "south"):
            # Fitted center lacing seam
            for ry in range(10, 19):
                sheet.set_px(r, 8, ry, leather[5])
                if ry % 2 == 0:
                    sheet.set_px(r, 7, ry, trim_mid if tier >= 2 else leather[1])
                    sheet.set_px(r, 9, ry, trim_mid if tier >= 2 else leather[1])
            # Cross-chest stealth strap
            for ry in range(6, 19):
                sx = ry - 4 if f == "north" else 16 - ry
                if 0 <= sx < tw:
                    sheet.set_px(r, sx, ry, leather[5])
                if 0 <= sx + 1 < tw:
                    sheet.set_px(r, sx + 1, ry, metal[2] if (tier >= 2 and ry in (10, 14)) else leather[1])
            if f == "north" and tier == 3:
                # Deep plum/violet inner tunic gusset hint
                for ry in range(13, 18):
                    sheet.set_px(r, 8, ry, lining[2 if ry % 2 == 0 else 1])
        # Waist belt band (ry=19..22)
        sheet.fill_rect(r, 0, 19, tw, 22, leather[4])
        sheet.hline(r, 19, trim_hi if tier == 3 else (metal[1] if tier == 2 else leather[1]), 1, tw - 1)
        sheet.hline(r, 21, leather[5])
        if f == "north":
            sheet.fill_rect(r, 6, 19, 11, 22, metal[2])
            sheet.hline(r, 19, metal[0], 6, 11)
            sheet.fill_rect(r, 7, 20, 10, 21, metal[5])
            sheet.set_px(r, 8, 20, trim_hi if tier == 3 else metal[1])
            # Subtle tucked throwing dagger hilts peeking along waist
            if tier == 3:
                for dx in (2, 4, 12, 14):
                    sheet.vline(r, dx, pal["knife_hilt"], 17, 21)
                    sheet.set_px(r, dx, 16, trim_hi)
                    sheet.set_px(r, dx, 22, pal["knife_blade"])
                    sheet.set_px(r, dx, 23, metal[2])
            elif tier == 2:
                for dx in (3, 13):
                    sheet.vline(r, dx, pal["knife_hilt"], 18, 21)
                    sheet.set_px(r, dx, 17, metal[0])
            else:
                sheet.set_px(r, 3, 20, metal[1])
                sheet.set_px(r, 13, 20, metal[1])
        elif f == "south":
            # Back belt pouch studs & engraved knife hints on T3
            for rx in (4, 12):
                sheet.fill_rect(r, rx, 19, rx + 2, 22, leather[3])
                sheet.set_px(r, rx, 20, trim_hi if tier == 3 else metal[2])
            if tier == 3:
                for dx in (7, 9):
                    sheet.vline(r, dx, pal["knife_hilt"], 17, 20)
                    sheet.set_px(r, dx, 16, trim_hi)
                    sheet.set_px(r, dx, 21, pal["knife_blade"])
        else:
            sheet.set_px(r, 4, 20, metal[1])

    # Short asymmetric shoulder shawl (19x25x11, monotonic connected bottom edge, down transparent)
    shawl_uvs = sheet.alloc_symmetric_box(19, 25, 11, share_caps=False, share_sides=True, share_back=False)
    shawl_uvs["down"] = clear_19x11
    shade_cloth(sheet, shawl_uvs["up"], cloth, mode="crown", ao_top=True, ao_bottom=True, seed=43)
    if tier >= 2:
        sheet.hline(shawl_uvs["up"], 0, trim_mid if tier == 2 else trim_hi, 2, 17)

    # Deeper drape on left side (rx=12..18), swept shorter on right side (rx=0..5) to clear pauldron!
    prof_front = (5, 6, 7, 8, 9, 10, 11, 13, 14, 14, 13, 13, 12, 11, 11, 10, 9, 8, 7)
    prof_back = (5, 6, 7, 8, 9, 10, 11, 12, 12, 12, 12, 11, 10, 10, 9, 8, 8, 7, 6)

    for f in ("north", "south"):
        r = shawl_uvs[f]
        shade_cloth(sheet, r, cloth, mode="shawl", ao_top=True, ao_bottom=False, seed=47 if f == "north" else 51)
        prof = prof_front if f == "north" else prof_back
        for ry in range(25):
            for rx in range(19):
                by = prof[rx]
                if ry > by:
                    sheet.set_px(r, rx, ry, C_TRANSPARENT)
                elif ry == by:
                    if tier == 1:
                        sheet.set_px(r, rx, ry, trim_mid if rx % 3 == 0 else cloth[5])
                    elif tier == 2:
                        sheet.set_px(r, rx, ry, trim_hi if 5 <= rx <= 13 else trim_mid)
                    else:
                        sheet.set_px(r, rx, ry, trim_hi if 5 <= rx <= 13 else trim_mid)
                elif ry == by - 1 and ry >= 5:
                    if tier == 3:
                        sheet.set_px(r, rx, ry, lining[1 if 6 <= rx <= 12 else 2])
                    elif tier == 2:
                        sheet.set_px(r, rx, ry, cloth[3])
                    else:
                        sheet.set_px(r, rx, ry, cloth[5])
        if f == "north":
            # Subtle clasp pin securing shawl near upper collar
            sheet.set_px(r, 8, 3, metal[1 if tier == 1 else 0])
            sheet.set_px(r, 9, 3, trim_hi if tier == 3 else metal[2])
            if tier == 3:
                sheet.set_px(r, 8, 4, lining[0])
                sheet.set_px(r, 9, 4, lining[1])

    se = shawl_uvs["east"]
    shade_cloth(sheet, se, cloth, mode="hood_side", ao_top=True, ao_bottom=False, seed=53)
    se_prof = (6, 6, 7, 7, 7, 7, 6, 6, 6, 5, 5)
    for ry in range(25):
        for rx in range(11):
            by = se_prof[rx]
            if ry > by:
                sheet.set_px(se, rx, ry, C_TRANSPARENT)
            elif ry == by:
                sheet.set_px(se, rx, ry, trim_hi if tier == 3 else (trim_mid if tier == 2 else cloth[5]))
            elif ry == by - 1:
                sheet.set_px(se, rx, ry, lining[2] if tier == 3 else cloth[5])

    body_cubes = [
        make_geo_cube_128([-4.35, 11.6, -2.35], [8.7, 12.8, 4.7], tunic_uvs),
        make_geo_cube_128([-4.75, 11.8, -2.75], [9.5, 12.4, 5.5], shawl_uvs),
    ]

    # --- 3. LEGGING TORSO LAYER: Waist sash + pouches / tucked throwing knife sheath (oy >= 11.0) ---
    # Height capped to Y in [11.2, 13.0] so tunic belt buckle & waist knives stay 100% visible!
    waist_uvs = sheet.alloc_symmetric_box(18, 4, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(waist_uvs["up"], leather[5])
    for f in ("north", "east"):
        r = waist_uvs[f]
        shade_leather(sheet, r, leather, stitched=False, seed=59)
        sheet.hline(r, 0, metal[2 if tier >= 2 else 3])
        sheet.hline(r, 3, trim_mid if tier == 3 else cloth[5])
        if tier == 3:
            sheet.hline(r, 2, lining[2])

    pouch_l_uvs = sheet.alloc_symmetric_box(4, 5, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, pouch_l_uvs[f], leather, stitched=False, seed=61)
        if f == "north":
            sheet.hline(pouch_l_uvs[f], 0, leather[0])
            sheet.set_px(pouch_l_uvs[f], 2, 2, trim_hi if tier == 3 else metal[1])

    pouch_r_uvs = sheet.alloc_symmetric_box(4, 4, 2, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_leather(sheet, pouch_r_uvs[f], leather, stitched=False, seed=67)
        if f == "north":
            if tier == 3:
                # Two crisp engraved throwing knives tucked cleanly in dark sheath!
                sheet.vline(pouch_r_uvs[f], 1, pal["knife_blade"], 0, 3)
                sheet.vline(pouch_r_uvs[f], 2, metal[4], 0, 4)
                sheet.set_px(pouch_r_uvs[f], 1, 0, trim_hi)
                sheet.set_px(pouch_r_uvs[f], 3, 1, pal["knife_blade"])
                sheet.set_px(pouch_r_uvs[f], 3, 0, pal["knife_hilt"])
            elif tier == 2:
                sheet.hline(pouch_r_uvs[f], 0, metal[1])
                sheet.set_px(pouch_r_uvs[f], 1, 1, pal["knife_blade"])
                sheet.set_px(pouch_r_uvs[f], 2, 1, metal[0])
            else:
                sheet.hline(pouch_r_uvs[f], 0, leather[1])
                sheet.set_px(pouch_r_uvs[f], 1, 2, metal[2])

    leg_torso_cubes = [
        make_geo_cube_128([-4.4, 11.2, -2.4], [8.8, 1.85, 4.8], waist_uvs),
        make_geo_cube_128([2.2, 11.3, -2.9], [2.1, 2.3, 1.0], pouch_l_uvs),
        make_geo_cube_128([-4.3, 11.3, -2.85], [1.8, 2.2, 0.9], pouch_r_uvs),
    ]

    # --- 4. ARMS: Sleek cloth sleeves + forearm wraps + SINGLE compact right steel shoulder pad ---
    arm_uvs = sheet.alloc_symmetric_box(9, 25, 9, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(arm_uvs["up"], cloth[4])
    for f in ("north", "east"):
        r = arm_uvs[f]
        shade_cloth(sheet, r, cloth, mode="vertical", ao_top=True, ao_bottom=True, seed=71 if f == "north" else 73)
        # Fitted leather forearm wraps / tempered steel bracer accents (T2/T3)
        shade_leather(sheet, (r[0], r[1] + 12, 9, 9), leather, stitched=True, seed=79)
        if tier >= 2:
            # Sleek tempered steel / silver-amethyst forearm guard plate
            shade_metal(sheet, (r[0] + 1, r[1] + 13, 7, 6), metal, rivets=False, ridge=True, scratches=False, seed=83)
            if tier == 3:
                sheet.hline(r, 13, trim_hi, 1, 8)
                sheet.hline(r, 18, lining[1], 1, 8)
        else:
            sheet.hline(r, 14, leather[0], 1, 8)
            sheet.hline(r, 17, leather[0], 1, 8)
            sheet.set_px(r, 4, 15, metal[2])
        # Stealth gloves
        sheet.fill_rect(r, 0, 21, 9, 25, cloth[5])
        sheet.hline(r, 21, lining[2 if tier == 3 else 3], 1, 8)
        sheet.hline(r, 22, leather[3], 1, 8)

    # Compact steel shoulder pad (RIGHT shoulder ONLY, X_max = -5.30 -> 0.40u clear of head 4.90!)
    pad_uvs = sheet.alloc_symmetric_box(7, 6, 10, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_metal(sheet, pad_uvs[f], metal, rivets=(f == "east"), ridge=(f == "east"), scratches=(tier == 1), seed=89)
        if tier >= 2:
            sheet.hline(pad_uvs[f], 0, metal[0] if tier == 2 else trim_hi, 0, pad_uvs[f][2])
        if tier == 3:
            sheet.hline(pad_uvs[f], pad_uvs[f][3] - 1, lining[1])
        else:
            sheet.hline(pad_uvs[f], pad_uvs[f][3] - 1, metal[5])

    lip_uvs = sheet.alloc_symmetric_box(2, 3, 9, share_caps=True, share_sides=True, share_back=True)
    for f in ("up", "north", "east"):
        shade_metal(sheet, lip_uvs[f], metal, rivets=False, scratches=False, seed=97)
        if tier == 3:
            sheet.hline(lip_uvs[f], 0, trim_hi)
        else:
            sheet.hline(lip_uvs[f], 0, metal[1])

    rarm_cubes = [
        make_geo_cube_128([-8.3, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
        make_geo_cube_128([-8.75, 21.0, -2.55], [3.45, 3.1, 5.1], pad_uvs),
        make_geo_cube_128([-8.95, 19.7, -2.35], [0.9, 1.6, 4.7], lip_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([3.7, 11.6, -2.3], [4.6, 12.7, 4.6], arm_uvs),
    ]

    # --- 5. LEGS: Fitted leggings (Y_max = 12.0, clean agile silhouette — NO bulky coat-tails!) ---
    leg_uvs = sheet.alloc_symmetric_box(9, 21, 9, share_caps=True, share_sides=True, share_back=False)
    sheet.fill_face(leg_uvs["up"], cloth[5])
    for f in ("north", "south", "east"):
        r = leg_uvs[f]
        shade_cloth(sheet, r, cloth, mode="vertical", ao_top=True, ao_bottom=True, seed=101 if f == "north" else 103)
        # Subtle side seam
        if f == "east":
            for ry in range(1, 20):
                sheet.set_px(r, 4, ry, trim_mid if (tier >= 2 and ry % 3 == 0) else cloth[5])
        # Leather thigh strap
        sheet.fill_rect(r, 0, 4, 9, 6, leather[3])
        sheet.hline(r, 4, leather[1], 1, 8)
        if f == "east":
            sheet.set_px(r, 4, 5, trim_hi if tier == 3 else metal[1])
        # Fitted knee wrap / patch
        if f == "north":
            sheet.fill_rect(r, 1, 9, 8, 13, leather[3])
            sheet.hline(r, 9, metal[1] if tier >= 2 else leather[1], 1, 8)
            sheet.hline(r, 12, leather[5])
            if tier == 3:
                sheet.set_px(r, 4, 10, trim_hi)
        elif f == "south":
            sheet.hline(r, 10, cloth[5], 1, 8)
        # Tucked top line above tall boot
        sheet.fill_rect(r, 0, 18, 9, 21, cloth[5])

    rleg_cubes = [make_geo_cube_128([-4.3, 1.6, -2.3], [4.6, 10.4, 4.6], leg_uvs)]
    lleg_cubes = [make_geo_cube_128([-0.3, 1.6, -2.3], [4.6, 10.4, 4.6], leg_uvs)]

    # --- 6. BOOTS: Tall leather boots (Y_max = 7.6 <= 12.0) ---
    boot_uvs = sheet.alloc_symmetric_box(10, 15, 10, share_caps=True, share_sides=True, share_back=True)
    sheet.fill_face(boot_uvs["up"], leather[5])
    for f in ("north", "east"):
        r = boot_uvs[f]
        shade_leather(sheet, r, leather, stitched=False, seed=109 if f == "north" else 113)
        # Folded cuff with tier trim
        sheet.fill_rect(r, 0, 0, 10, 3, leather[2])
        sheet.hline(r, 0, trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[0]), 1, 9)
        sheet.hline(r, 2, leather[5])
        # Strapped tall shin bands
        for sy in (5, 9):
            sheet.hline(r, sy, leather[5])
            sheet.hline(r, sy + 1, leather[1], 1, 9)
            if f == "east":
                sheet.set_px(r, 5, sy + 1, metal[1] if tier >= 2 else metal[2])
        if f == "north" and tier >= 2:
            # Sleek vertical shin plate highlight on T2/T3
            shade_metal(sheet, (r[0] + 2, r[1] + 4, 6, 7), metal, rivets=False, ridge=True, scratches=False, seed=127)
            if tier == 3:
                sheet.hline(r, 4, trim_hi, 2, 8)
        # Reinforced boot toe & sole
        sheet.fill_rect(r, 0, 12, 10, 15, cloth[5])
        sheet.hline(r, 12, metal[2] if f == "north" else leather[4], 1, 9)
        sheet.hline(r, 14, (8, 8, 10, 255))

    rboot_cubes = [make_geo_cube_128([-4.45, 0.0, -2.45], [4.9, 7.6, 4.9], boot_uvs)]
    lboot_cubes = [make_geo_cube_128([-0.45, 0.0, -2.45], [4.9, 7.6, 4.9], boot_uvs)]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


def make_shadow_icons(tier: int):
    pal = SHADOW_PALETTES[tier]
    cloth = pal["cloth"]
    lining = pal["lining"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]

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
                if 5 <= y <= 8 and 5 <= x <= 10:
                    col = (12, 11, 15, 255)  # shadowed face (NO glowing eyes!)
                elif 9 <= y <= 11 and 5 <= x <= 10:
                    col = lining[1 if y == 9 else 2]  # subtle lower mask
                elif tier >= 2 and y >= 4 and x in (4, 11):
                    col = trim_hi if (tier == 3 or y % 2 == 0) else trim_mid
                else:
                    col = cloth[1 if y < 6 else 2]
                pset(im, x, y, col)
        if tier == 3:
            pset(im, 7, 9, trim_hi)
            pset(im, 8, 9, trim_hi)

    def draw_chest(im: Image.Image):
        for y in range(3, 13):
            for x in range(3, 8):
                if y >= 10 and x == 3:
                    continue
                if y <= 7 and (8 - x) <= (10 - y):
                    col = cloth[1 if x == 6 else 2]
                elif y == 9:
                    col = leather[3]
                else:
                    col = leather[2]
                put_sym(im, x, y, col)
        # Asymmetric drape: slightly longer shawl tip on viewer's right (left shoulder)
        pset(im, 10, 8, cloth[2])
        pset(im, 9, 8, cloth[2])
        # Single compact steel shoulder pad on RIGHT shoulder ONLY (viewer's left)
        pset(im, 3, 3, metal[0 if tier >= 2 else 1])
        pset(im, 3, 4, metal[2])
        pset(im, 4, 3, metal[1])
        pset(im, 12, 3, cloth[2])
        pset(im, 12, 4, cloth[3])
        if tier >= 2:
            pset(im, 5, 7, trim_mid)
            pset(im, 6, 8, trim_hi if tier == 3 else trim_mid)
            pset(im, 9, 8, trim_hi if tier == 3 else trim_mid)
            pset(im, 10, 7, trim_mid)
        if tier == 3:
            pset(im, 7, 6, lining[1])
            pset(im, 8, 6, lining[1])
            pset(im, 6, 10, pal["knife_blade"])
            pset(im, 9, 10, pal["knife_blade"])
        pset(im, 7, 9, metal[1])
        pset(im, 8, 9, trim_hi if tier == 3 else metal[2])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                put_sym(im, x, y, leather[2] if y == 2 else leather[3])
        pset(im, 7, 2, metal[1] if tier >= 2 else metal[2])
        pset(im, 8, 2, trim_hi if tier == 3 else metal[2])
        for y in range(5, 14):
            for x in range(4, 7):
                if y in (8, 9) and x == 5:
                    col = leather[2] if tier == 1 else metal[2]
                else:
                    col = cloth[2 if x == 5 else 3]
                put_sym(im, x, y, col)
        if tier == 3:
            pset(im, 4, 5, lining[1])
            pset(im, 11, 5, lining[1])

    def draw_boots(im: Image.Image):
        for y in range(5, 13):
            for x in range(3, 6):
                if y == 5:
                    col = trim_hi if tier == 3 else (trim_mid if tier == 2 else leather[1])
                elif y in (8, 9, 10) and x == 4 and tier >= 2:
                    col = metal[1 if y == 8 else 2]
                else:
                    col = leather[2 if x == 4 else 3]
                put_sym(im, x, y, col)
        for x in range(2, 6):
            put_sym(im, x, 11, leather[4])
            put_sym(im, x, 12, cloth[5])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"shadow_assassin_t{tier}")


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    for d in (geo_dir, tex_dir, bb_dir):
        d.mkdir(parents=True, exist_ok=True)

    blank_em = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    preview_rows = []

    # --- 1. wayfarer_warrior ---
    wf_bones, wf_sheet = build_wayfarer_warrior()
    wf_geo = to_geckolib_json(wf_bones)
    wf_stats = validate_strict_guardrails(wf_geo, "wayfarer_warrior", head_max_x=4.90, pauldron_min_abs_x=5.25)
    wf_blocky, wf_same_frac = is_2x_blocky(wf_sheet.base)
    assert not wf_blocky, f"wayfarer_warrior texture looks 2x blocky ({wf_same_frac:.3f})"

    with open(geo_dir / "wayfarer_warrior.geo.json", "w", encoding="utf-8") as f:
        json.dump(wf_geo, f, indent=2)
    wf_sheet.base.save(tex_dir / "wayfarer_warrior.png")
    with open(bb_dir / "wayfarer_warrior.bbmodel", "w", encoding="utf-8") as f:
        json.dump(to_bbmodel_json("wayfarer_warrior", wf_bones, wf_sheet.base), f, indent=2)

    wf_icons = make_wayfarer_icons()
    for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), wf_icons):
        write_icon_and_model("wayfarer_warrior", slot, ic)

    print(
        f"OK wayfarer_warrior | cubes={wf_stats['cubes']} | "
        f"density=[{wf_stats['min_density']:.2f}, {wf_stats['max_density']:.2f}] px/u | "
        f"atlas={wf_sheet.used_rows()}/128 ({wf_sheet.usage_pct():.1f}%) | "
        f"leg_ymax={wf_stats['leg_ymax']} | p_clr={wf_stats['pauldron_clearance']}u | "
        f"2x_blocky={wf_blocky} (same2x2={wf_same_frac:.2%})"
    )
    preview_rows.append(("WAYFARER WARRIOR (Starter)", wf_bones, wf_sheet.base, wf_icons))

    # --- 2. shadow_assassin (1 shared geo + bbmodel, 3 textures, 12 icons) ---
    sa_geo_ref = None
    sa_bones_ref = None
    for tier in (1, 2, 3):
        name = f"shadow_assassin_t{tier}"
        bones, sheet = build_shadow_assassin_model(tier)
        geo = to_geckolib_json(bones)
        stats = validate_strict_guardrails(geo, name, head_max_x=4.90, pauldron_min_abs_x=5.30)
        blocky, same_frac = is_2x_blocky(sheet.base)
        assert not blocky, f"{name} texture looks 2x blocky ({same_frac:.3f})"

        if sa_geo_ref is None:
            sa_geo_ref = geo
            sa_bones_ref = bones
            with open(geo_dir / "shadow_assassin.geo.json", "w", encoding="utf-8") as f:
                json.dump(geo, f, indent=2)
            with open(bb_dir / "shadow_assassin.bbmodel", "w", encoding="utf-8") as f:
                json.dump(to_bbmodel_json("shadow_assassin", bones, sheet.base), f, indent=2)
        else:
            # Verify 1:1 shared UV/bone identity across T1/T2/T3
            assert geo == sa_geo_ref, f"{name}: geometry/UV mismatch with shadow_assassin_t1!"

        sheet.base.save(tex_dir / f"{name}.png")
        icons = make_shadow_icons(tier)
        for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), icons):
            write_icon_and_model(name, slot, ic)

        print(
            f"OK {name:18s} | cubes={stats['cubes']} | "
            f"density=[{stats['min_density']:.2f}, {stats['max_density']:.2f}] px/u | "
            f"atlas={sheet.used_rows()}/128 ({sheet.usage_pct():.1f}%) | "
            f"leg_ymax={stats['leg_ymax']} | p_clr={stats['pauldron_clearance']}u | "
            f"2x_blocky={blocky} (same2x2={same_frac:.2%})"
        )
        preview_rows.append((f"SHADOW ASSASSIN T{tier} (shared geo)", sa_bones_ref, sheet.base, icons))

    # --- Render clean multi-angle preview PNG ---
    # 4 rows: Front (180), Side-Right/Pauldron (90), Back (0), Enlarged 16x16 icons, Atlas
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

        # 4 enlarged 16x16 icons (2x2 grid at 64x64)
        ic_x0 = 820
        ic_y0 = y0 + 132
        draw.text((ic_x0 + 26, ic_y0 - 20), "ICONS (4x)", fill=(168, 176, 192, 255))
        for i_idx, ic in enumerate(icons):
            gx = ic_x0 + (i_idx % 2) * 80
            gy = ic_y0 + (i_idx // 2) * 80
            draw.rectangle([gx - 4, gy - 4, gx + 68, gy + 68], fill=(44, 48, 58, 255), outline=(72, 78, 92, 255))
            canvas.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (gx, gy))

        # 128x128 atlas thumbnail (232x232)
        ax, ay = 1020, y0 + 114
        draw.rectangle([ax - 2, ay - 2, ax + 234, ay + 234], fill=(16, 18, 22, 255), outline=(72, 78, 92, 255))
        canvas.alpha_composite(tex.resize((232, 232), Image.Resampling.NEAREST), (ax, ay))
        draw.text((ax + 70, ay - 20), "128x128 ATLAS", fill=(168, 176, 192, 255))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH)
    print(f"Saved preview -> {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
