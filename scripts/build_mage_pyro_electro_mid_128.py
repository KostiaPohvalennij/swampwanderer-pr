#!/usr/bin/env python3
"""
Builds native 128x128 (uniform ~2 px/unit) Mid-game Mage armor assets (NO _e.png emissives):
  1. pyromancer    (T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons, 12 item JSONs)
  2. electromancer (T1/T2/T3: 1 SHARED geo + bbmodel, 3 textures, 12 icons, 12 item JSONs)

Classic Iron's Spellbooks silhouettes with open transparent 8x8 player face windows.
Reuses scripts/mage_armor_128_lib.py without modifying it.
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
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\mage_pyro_electro_mid_preview.png"
)

# ---------------------------------------------------------------------------
# TEXTURE HELPERS: deterministic organic cloth, velvet, leather, metal, trims
# ---------------------------------------------------------------------------
def _hash2(x: int, y: int, seed: int = 0) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def _clamp_ramp(ramp, val: float):
    idx = int(round(val))
    return ramp[max(0, min(len(ramp) - 1, idx))]


def copy_rect_hflip(sheet: TextureSheet128, src_rect, dst_rect):
    """Copies src_rect horizontally mirrored into dst_rect (east <-> west front-edge alignment)."""
    _, _, sw, sh = src_rect
    _, _, dw, dh = dst_rect
    assert (sw, sh) == (dw, dh), f"mirror size mismatch {sw}x{sh} vs {dw}x{dh}"
    for ry in range(sh):
        for rx in range(sw):
            sheet.set_px(dst_rect, dw - 1 - rx, ry, sheet.get_px(src_rect, rx, ry))


def shade_cloth(
    sheet: TextureSheet128,
    rect,
    ramp,
    mode: str = "vertical",
    ao_top: bool = True,
    ao_bottom: bool = True,
    seed: int = 7,
    velvet: bool = False,
):
    _, _, w, h = rect
    cx = (w - 1) * 0.5
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            tone = 1.65 + v * 1.85
            if mode == "crown":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.8 - v * 1.6) * math.pi) * 0.65
                tone = 1.35 + v * 1.35 + dx * 0.65 - fold
            elif mode == "hood_front":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.2 + v * 1.5) * math.pi) * 0.65
                tone = 1.3 + v * 1.5 + dx * 0.55 - fold
            elif mode == "hood_side":
                diag = u * 1.7 - v * 1.2
                fold = math.sin(diag * math.pi * 1.45) * 0.72
                tone = 1.4 + v * 1.4 + u * 0.45 - fold
            elif mode == "hood_back":
                dx = abs(rx - cx) / max(1.0, cx)
                fold = math.sin((dx * 2.4 - v * 1.5) * math.pi) * 0.75
                tone = 1.5 + v * 1.6 + dx * 0.45 - fold
            elif mode == "mantle":
                dx = abs(rx - cx) / max(1.0, cx)
                wave = math.sin((dx * 2.6 + v * 1.3) * math.pi) * 0.70
                tone = 1.3 + v * 1.65 + dx * 0.40 - wave
            elif mode == "sleeve":
                wave = math.sin((u * 2.3 + v * 0.7) * math.pi) * 0.65
                crease = math.sin(v * math.pi * 3.0) * 0.25 if h >= 14 else 0.0
                tone = 1.55 + v * 1.75 - wave + crease
            else:
                wave = math.sin((u * 2.1 + math.sin(v * math.pi) * 0.3) * math.pi) * 0.62
                tone = 1.6 + v * 1.9 - wave

            if velvet:
                # Subtle soft center-lit sheen for T2/T3 velvet/silk
                dx = abs(rx - cx) / max(1.0, cx)
                if dx < 0.45 and 0.15 < v < 0.68:
                    tone -= 0.42
                elif dx > 0.80:
                    tone += 0.35

            hv = _hash2(rx, ry, seed)
            if hv < 28:
                tone += 0.40
            elif hv > 228:
                tone -= 0.36
            if ry % 2 == 1 and w >= 6 and hv < 92:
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
            sheen = math.sin((u * 0.9 + v * 0.65) * math.pi) * 0.78
            crease = math.sin((v * 2.8 + u * 0.7) * math.pi) * 0.32
            tone = 2.3 + v * 1.4 - sheen + crease
            hv = _hash2(rx, ry, seed)
            if hv < 32:
                tone += 0.50
            elif hv > 224:
                tone -= 0.44
            if w >= 5 and h >= 5:
                if rx == 0 or rx == w - 1 or ry == h - 1:
                    tone = len(ramp) - 1
                elif ry == 0:
                    tone = max(tone, len(ramp) - 2)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))
    if stitched and w >= 7 and h >= 6:
        for ry in range(1, h - 1, 2):
            sheet.set_px(rect, 1, ry, ramp[0])
            sheet.set_px(rect, w - 2, ry, ramp[0])


def shade_metal(sheet: TextureSheet128, rect, ramp, rivets: bool = True, bevel: bool = True, seed: int = 31):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = rx / max(1, w - 1)
            band = math.sin(((u * 0.85 + v * 1.05) - 0.1) * math.pi * 1.5)
            tone = 2.6 - band * 1.3 + (v - 0.35) * 0.85
            hv = _hash2(rx, ry, seed)
            if hv < 30:
                tone += 0.45
            elif hv > 226:
                tone -= 0.42
            if bevel and w >= 3 and h >= 3:
                if ry == h - 1 or rx == w - 1:
                    tone = len(ramp) - 1
                elif ry == 0:
                    tone = min(tone, 0.6 if u < 0.72 else 2.0)
                elif rx == 0:
                    tone = min(tone, 1.2 if v < 0.68 else 2.6)
            sheet.set_px(rect, rx, ry, _clamp_ramp(ramp, tone))
    if rivets and w >= 6 and h >= 5:
        for rx, ry in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
            sheet.set_px(rect, rx, ry, ramp[0])
            if ry + 1 < h:
                sheet.set_px(rect, rx, ry + 1, ramp[-1])


def draw_trim_h(sheet: TextureSheet128, rect, ry: int, ramp, x0: int = 0, x1: int | None = None):
    _, _, w, h = rect
    if not (0 <= ry < h):
        return
    if x1 is None:
        x1 = w
    span = max(1, x1 - x0)
    mid = x0 + (span - 1) * 0.5
    for rx in range(max(0, x0), min(w, x1)):
        d = abs(rx - mid) / max(1.0, span * 0.5)
        if span >= 8 and (rx == x0 or rx == x1 - 1):
            col = ramp[-1]
        elif d < 0.25:
            col = ramp[0]
        elif d < 0.58:
            col = ramp[1]
        else:
            col = ramp[2]
        sheet.set_px(rect, rx, ry, col)


def draw_trim_v(sheet: TextureSheet128, rect, rx: int, ramp, y0: int = 0, y1: int | None = None):
    _, _, w, h = rect
    if not (0 <= rx < w):
        return
    if y1 is None:
        y1 = h
    for ry in range(max(0, y0), min(h, y1)):
        phase = ry % 4
        col = ramp[0] if phase == 0 else (ramp[1] if phase in (1, 3) else ramp[2])
        sheet.set_px(rect, rx, ry, col)


def draw_flame_hem(sheet: TextureSheet128, rect, ramp_gold, ramp_dark, y_base: int, x0: int = 0, x1: int | None = None, step: int = 4):
    """Paints refined fiery-gold brocade ember filigree along a garment hem (non-emissive)."""
    _, _, w, h = rect
    if x1 is None:
        x1 = w
    for rx in range(max(0, x0), min(w, x1)):
        ph = (rx - x0) % step
        if ph == 0:
            sheet.set_px(rect, rx, y_base, ramp_gold[1])
            if y_base - 1 >= 0:
                sheet.set_px(rect, rx, y_base - 1, ramp_gold[2])
        elif ph == step // 2:
            sheet.set_px(rect, rx, y_base, ramp_gold[0])
        else:
            sheet.set_px(rect, rx, y_base, ramp_gold[3])
        if y_base + 1 < h:
            sheet.set_px(rect, rx, y_base + 1, ramp_gold[-1])


def draw_zigzag_h(sheet: TextureSheet128, rect, y_mid: int, ramp, x0: int = 0, x1: int | None = None, amp: int = 1, period: int = 4):
    """Paints delicate 1px horizontal lightning zigzag embroidery."""
    _, _, w, h = rect
    if x1 is None:
        x1 = w
    for rx in range(max(0, x0), min(w, x1)):
        ph = (rx - x0) % period
        if ph == 0:
            dy = -amp
            col = ramp[0]
        elif ph == period // 2:
            dy = amp
            col = ramp[2]
        else:
            dy = 0
            col = ramp[1]
        ry = y_mid + dy
        if 0 <= ry < h:
            sheet.set_px(rect, rx, ry, col)


def alloc_distinct_box(sheet: TextureSheet128, w: int, h: int, d: int, skip_down: bool = False, clear_rect=None):
    """Allocates 6 faces (separate east & west so side trims stay front-aligned)."""
    up = sheet.alloc_rect(w, d)
    down = clear_rect if (skip_down and clear_rect is not None) else sheet.alloc_rect(w, d)
    north = sheet.alloc_rect(w, h)
    south = sheet.alloc_rect(w, h)
    east = sheet.alloc_rect(d, h)
    west = sheet.alloc_rect(d, h)
    return {"up": up, "down": down, "north": north, "south": south, "east": east, "west": west}


def alloc_sym_caps_box(sheet: TextureSheet128, w: int, h: int, d: int, share_back: bool = False):
    """Allocates box sharing up/down caps, keeping distinct east/west for exact front-edge orientation."""
    up = sheet.alloc_rect(w, d)
    down = up
    north = sheet.alloc_rect(w, h)
    south = north if share_back else sheet.alloc_rect(w, h)
    east = sheet.alloc_rect(d, h)
    west = sheet.alloc_rect(d, h)
    return {"up": up, "down": down, "north": north, "south": south, "east": east, "west": west}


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


def validate_strict_guardrails(geo_obj: dict, name: str, head_max_x: float, pauldron_min_abs_x: float) -> dict:
    stats = validate_geo_and_density(geo_obj, name, min_density=1.80, max_density=2.25)
    g0 = geo_obj["minecraft:geometry"][0]
    leg_ymax = 0.0
    body_rot_below_225 = 0
    for b in g0["bones"]:
        bname = b["name"]
        for ci, c in enumerate(b.get("cubes", [])):
            if bname == "armorBody" and c.get("rotation") and c["origin"][1] < 22.5:
                body_rot_below_225 += 1
            if bname in ("armorLeftLeg", "armorRightLeg", "armorLeftBoot", "armorRightBoot"):
                ymax = c["origin"][1] + c["size"][1] + c.get("inflate", 0.0)
                leg_ymax = max(leg_ymax, ymax)
                assert ymax <= 12.001, f"{name} {bname}[{ci}]: Y_max={ymax:.3f} > 12.0!"
    assert body_rot_below_225 == 0, f"{name}: found rotated armorBody cube below Y=22.5"
    clearance = pauldron_min_abs_x - head_max_x
    assert clearance >= 0.25, (
        f"{name}: shoulder clearance {clearance:.3f}u < 0.25u "
        f"(shoulder |X|={pauldron_min_abs_x:.3f}, head |X|={head_max_x:.3f})"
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


# ---------------------------------------------------------------------------
# 1. PYROMANCER PALETTES (T1/T2/T3 — subtle, crisp progression, NO emissives)
# ---------------------------------------------------------------------------
PYRO_PALETTES = {
    1: {
        # Muted brick-crimson / charcoal cloth, plain leather, dark bronze clasp
        "robe": (
            (150, 66, 56, 255),
            (126, 50, 42, 255),
            (100, 38, 34, 255),
            (74, 28, 26, 255),
            (50, 19, 19, 255),
            (32, 12, 13, 255),
        ),
        "charcoal": (
            (84, 78, 76, 255),
            (66, 61, 60, 255),
            (50, 46, 46, 255),
            (37, 34, 34, 255),
            (25, 22, 23, 255),
            (16, 14, 15, 255),
        ),
        "leather": (
            (116, 80, 56, 255),
            (92, 62, 42, 255),
            (70, 46, 31, 255),
            (50, 32, 21, 255),
            (33, 20, 13, 255),
        ),
        "trim": (
            (168, 128, 84, 255),
            (136, 98, 60, 255),
            (104, 72, 42, 255),
            (74, 50, 28, 255),
            (46, 30, 16, 255),
        ),
        "boot_metal": (
            (112, 102, 96, 255),
            (86, 78, 74, 255),
            (64, 58, 55, 255),
            (44, 39, 38, 255),
            (28, 24, 24, 255),
        ),
        "accent": (176, 92, 54, 255),
        "velvet": False,
    },
    2: {
        # Rich crimson velvet, crisp bronze-gold trim & rivets, runic belt stitching
        "robe": (
            (182, 52, 52, 255),
            (150, 36, 39, 255),
            (118, 24, 29, 255),
            (86, 16, 22, 255),
            (58, 11, 16, 255),
            (36, 7, 11, 255),
        ),
        "charcoal": (
            (76, 68, 70, 255),
            (58, 52, 54, 255),
            (42, 38, 40, 255),
            (30, 27, 29, 255),
            (20, 17, 20, 255),
            (12, 10, 13, 255),
        ),
        "leather": (
            (132, 78, 50, 255),
            (104, 58, 36, 255),
            (78, 42, 26, 255),
            (55, 28, 17, 255),
            (35, 17, 10, 255),
        ),
        "trim": (
            (238, 198, 116, 255),
            (206, 158, 76, 255),
            (164, 118, 48, 255),
            (118, 80, 30, 255),
            (72, 46, 16, 255),
        ),
        "boot_metal": (
            (184, 146, 98, 255),
            (142, 106, 68, 255),
            (102, 74, 46, 255),
            (68, 48, 29, 255),
            (42, 28, 16, 255),
        ),
        "accent": (236, 148, 62, 255),
        "velvet": True,
    },
    3: {
        # Deep carmine-obsidian cloth + fine fiery-gold pattern along hood, mantle & hems
        "robe": (
            (156, 36, 48, 255),
            (122, 22, 35, 255),
            (90, 14, 26, 255),
            (62, 9, 19, 255),
            (40, 6, 13, 255),
            (24, 4, 9, 255),
        ),
        "charcoal": (
            (64, 56, 64, 255),
            (48, 41, 49, 255),
            (34, 29, 36, 255),
            (23, 20, 26, 255),
            (15, 12, 18, 255),
            (9, 8, 12, 255),
        ),
        "leather": (
            (114, 58, 44, 255),
            (88, 42, 32, 255),
            (64, 29, 22, 255),
            (44, 19, 14, 255),
            (28, 12, 9, 255),
        ),
        "trim": (
            (255, 228, 128, 255),
            (244, 178, 62, 255),
            (204, 120, 34, 255),
            (148, 74, 20, 255),
            (90, 42, 12, 255),
        ),
        "boot_metal": (
            (234, 182, 92, 255),
            (186, 132, 54, 255),
            (134, 86, 32, 255),
            (86, 52, 18, 255),
            (50, 28, 10, 255),
        ),
        "accent": (255, 118, 38, 255),
        "velvet": True,
    },
}


# ---------------------------------------------------------------------------
# 2. ELECTROMANCER PALETTES (T1/T2/T3 — pure fantasy storm mage, NO steampunk!)
# ---------------------------------------------------------------------------
ELECTRO_PALETTES = {
    1: {
        # Dark slate/blue-grey cloth, plain iron buckles, subtle blue trim
        "robe": (
            (108, 122, 146, 255),
            (86, 98, 120, 255),
            (66, 76, 96, 255),
            (49, 57, 74, 255),
            (34, 40, 54, 255),
            (22, 26, 37, 255),
        ),
        "lining": (
            (82, 94, 116, 255),
            (64, 74, 94, 255),
            (48, 56, 72, 255),
            (35, 41, 55, 255),
            (24, 28, 39, 255),
            (15, 18, 26, 255),
        ),
        "sash": (
            (114, 136, 168, 255),
            (88, 108, 138, 255),
            (66, 82, 110, 255),
            (48, 60, 84, 255),
            (32, 40, 58, 255),
        ),
        "trim": (
            (158, 174, 198, 255),
            (126, 140, 164, 255),
            (94, 106, 128, 255),
            (66, 75, 92, 255),
            (42, 48, 62, 255),
        ),
        "gold": (
            (158, 174, 198, 255),
            (126, 140, 164, 255),
            (94, 106, 128, 255),
            (66, 75, 92, 255),
            (42, 48, 62, 255),
        ),
        "boots": (
            (78, 86, 104, 255),
            (60, 67, 82, 255),
            (44, 50, 63, 255),
            (31, 36, 46, 255),
            (20, 23, 31, 255),
        ),
        "accent": (118, 162, 212, 255),
        "velvet": False,
    },
    2: {
        # Deep storm-indigo cloth, brighter silver zigzag embroidery, light-steel trim
        "robe": (
            (86, 108, 164, 255),
            (64, 82, 132, 255),
            (46, 60, 104, 255),
            (32, 42, 76, 255),
            (21, 28, 54, 255),
            (13, 18, 36, 255),
        ),
        "lining": (
            (92, 92, 144, 255),
            (70, 70, 114, 255),
            (50, 50, 88, 255),
            (35, 35, 64, 255),
            (22, 22, 44, 255),
            (14, 14, 30, 255),
        ),
        "sash": (
            (136, 162, 212, 255),
            (102, 128, 178, 255),
            (72, 94, 140, 255),
            (50, 66, 104, 255),
            (32, 44, 72, 255),
        ),
        "trim": (
            (232, 240, 252, 255),
            (190, 204, 226, 255),
            (142, 158, 184, 255),
            (98, 112, 138, 255),
            (60, 70, 92, 255),
        ),
        "gold": (
            (212, 224, 242, 255),
            (168, 184, 208, 255),
            (122, 138, 164, 255),
            (82, 94, 118, 255),
            (50, 58, 76, 255),
        ),
        "boots": (
            (68, 78, 106, 255),
            (50, 58, 82, 255),
            (36, 42, 62, 255),
            (24, 29, 44, 255),
            (15, 19, 30, 255),
        ),
        "accent": (148, 208, 248, 255),
        "velvet": True,
    },
    3: {
        # Dark violet-navy robe + crisp silver-and-gold storm ornament on hood, collar & belt
        "robe": (
            (84, 76, 142, 255),
            (60, 54, 108, 255),
            (42, 37, 82, 255),
            (28, 25, 60, 255),
            (18, 16, 42, 255),
            (11, 10, 28, 255),
        ),
        "lining": (
            (68, 82, 138, 255),
            (48, 60, 108, 255),
            (34, 42, 82, 255),
            (22, 28, 58, 255),
            (14, 18, 40, 255),
            (9, 12, 27, 255),
        ),
        "sash": (
            (116, 98, 178, 255),
            (88, 70, 144, 255),
            (64, 48, 112, 255),
            (44, 32, 80, 255),
            (28, 20, 54, 255),
        ),
        "trim": (
            (240, 246, 255, 255),
            (198, 212, 236, 255),
            (148, 166, 198, 255),
            (98, 116, 148, 255),
            (58, 70, 96, 255),
        ),
        "gold": (
            (252, 232, 162, 255),
            (224, 188, 96, 255),
            (180, 140, 58, 255),
            (128, 94, 34, 255),
            (76, 54, 18, 255),
        ),
        "boots": (
            (58, 58, 88, 255),
            (42, 42, 68, 255),
            (30, 30, 50, 255),
            (20, 20, 35, 255),
            (12, 12, 23, 255),
        ),
        "accent": (176, 222, 255, 255),
        "velvet": True,
    },
}


# ---------------------------------------------------------------------------
# BUILD PYROMANCER (SHARED GEO ACROSS T1/T2/T3)
# ---------------------------------------------------------------------------
def build_pyromancer_model(tier: int):
    pal = PYRO_PALETTES[tier]
    robe = pal["robe"]
    charc = pal["charcoal"]
    leather = pal["leather"]
    trim = pal["trim"]
    bmetal = pal["boot_metal"]
    accent = pal["accent"]
    velv = pal["velvet"]
    sheet = TextureSheet128()

    # Clear transparent pool for open hood bottom & hidden caps
    clear_18 = sheet.alloc_rect(18, 18)
    sheet.fill_face(clear_18, C_TRANSPARENT)

    # --- 1. HEAD: hooded cowl with open transparent 8x8 player face window ---
    hood_uvs = alloc_distinct_box(sheet, 18, 18, 18, skip_down=True, clear_rect=clear_18)
    hn, hs, hu, he, hw = hood_uvs["north"], hood_uvs["south"], hood_uvs["up"], hood_uvs["east"], hood_uvs["west"]

    shade_cloth(sheet, hu, robe, mode="crown", seed=11, velvet=velv)
    draw_trim_v(sheet, hu, 8, trim if tier == 3 else robe[:3], 1, 17)
    draw_trim_v(sheet, hu, 9, charc[:3] if tier == 1 else trim, 1, 17)

    shade_cloth(sheet, hs, robe, mode="hood_back", seed=13, velvet=velv)
    if tier >= 2:
        draw_trim_h(sheet, hs, 16, trim, 1, 17)
    if tier == 3:
        draw_flame_hem(sheet, hs, trim, robe, 15, 2, 16, step=4)

    # East side (u=0 = +Z back, u=17 = -Z front!)
    shade_cloth(sheet, he, robe, mode="hood_side", seed=17, velvet=velv)
    # Front-edge hood rim sits at u=16..17 on east!
    for ry in range(18):
        if tier == 1:
            sheet.set_px(he, 17, ry, charc[4] if ry >= 5 else robe[0])
            sheet.set_px(he, 16, ry, robe[4])
        elif tier == 2:
            sheet.set_px(he, 17, ry, trim[1 if ry < 10 else 2])
            sheet.set_px(he, 16, ry, charc[4])
        else:
            sheet.set_px(he, 17, ry, trim[0 if ry % 3 == 0 else 1])
            sheet.set_px(he, 16, ry, accent if ry % 4 == 1 else trim[3])
    if tier >= 2:
        draw_trim_h(sheet, he, 16, trim, 0, 16)
    copy_rect_hflip(sheet, he, hw)  # West side: u=0 is -Z front!

    # North face: OPEN TRANSPARENT PLAYER FACE WINDOW aligned to 8x8 MC head (rx=1..16, ry=1..16)
    # Shows eyes (ry=8..11) and mouth/chin (ry=12..17) cleanly unobstructed!
    shade_cloth(sheet, hn, robe, mode="hood_front", ao_bottom=False, seed=19, velvet=velv)
    for ry in range(18):
        if ry <= 2:
            continue
        elif ry == 3:
            c0, c1 = 7, 11
        elif ry == 4:
            c0, c1 = 5, 13
        elif ry == 5:
            c0, c1 = 4, 14
        elif ry == 6:
            c0, c1 = 3, 15
        else:  # ry=7..17 (full eyes ry=8..11 + mouth/chin ry=12..17 open!)
            c0, c1 = 2, 16
        for rx in range(c0, c1):
            sheet.set_px(hn, rx, ry, C_TRANSPARENT)
        # Crisp framing arch border (1-2 px)
        for ex in (c0 - 1, c1):
            if 0 <= ex < 18:
                if tier == 1:
                    col = robe[0] if ry <= 6 else robe[4]
                elif tier == 2:
                    col = trim[0] if ry <= 6 else trim[2]
                else:
                    col = trim[0] if ry % 3 == 0 else trim[1]
                sheet.set_px(hn, ex, ry, col)
        for sx in (c0 - 2, c1 + 1):
            if 0 <= sx < 18:
                if tier == 3 and ry >= 4:
                    sheet.set_px(hn, sx, ry, accent if ry % 4 == 1 else robe[4])
                else:
                    sheet.set_px(hn, sx, ry, charc[4])
    # Top cowl peak dot/clasp
    sheet.set_px(hn, 8, 1, trim[0] if tier >= 2 else robe[0])
    sheet.set_px(hn, 9, 1, trim[1] if tier >= 2 else robe[1])
    sheet.set_px(hn, 8, 2, trim[1] if tier >= 2 else charc[3])
    sheet.set_px(hn, 9, 2, trim[2] if tier >= 2 else charc[4])
    if tier == 3:
        sheet.set_px(hn, 7, 2, trim[2])
        sheet.set_px(hn, 10, 2, trim[2])
        sheet.set_px(hn, 8, 0, trim[0])
        sheet.set_px(hn, 9, 0, trim[0])

    # Hood crown ridge (adds loft)
    crown_uvs = alloc_sym_caps_box(sheet, 18, 2, 17)
    shade_cloth(sheet, crown_uvs["up"], robe, mode="crown", ao_top=False, ao_bottom=False, seed=23, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, crown_uvs[f], robe, ao_top=False, ao_bottom=False, seed=23, velvet=velv)
        if tier >= 2:
            draw_trim_h(sheet, crown_uvs[f], 0, trim)
    copy_rect_hflip(sheet, crown_uvs["east"], crown_uvs["west"])

    # Hood brow overhang (narrowed softly so front hood arch curves cleanly above eyes!)
    brow_uvs = alloc_sym_caps_box(sheet, 14, 2, 1)
    shade_cloth(sheet, brow_uvs["north"], robe, ao_top=False, ao_bottom=False, seed=27, velvet=velv)
    shade_cloth(sheet, brow_uvs["south"], charc, ao_top=False, ao_bottom=False, seed=27)
    shade_cloth(sheet, brow_uvs["up"], robe, ao_top=False, ao_bottom=False, seed=27, velvet=velv)
    if tier >= 2:
        draw_trim_h(sheet, brow_uvs["north"], 1, trim, 2, 12)
    if tier == 3:
        sheet.set_px(brow_uvs["north"], 6, 0, trim[0])
        sheet.set_px(brow_uvs["north"], 7, 0, trim[0])
    sheet.fill_face(brow_uvs["east"], trim[2] if tier >= 2 else robe[3])
    copy_rect_hflip(sheet, brow_uvs["east"], brow_uvs["west"])

    # Pointed hood tail step 1 & step 2 (classic pointed pyromancer cowl!)
    tail1_uvs = alloc_sym_caps_box(sheet, 14, 8, 4)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, tail1_uvs[f], robe, mode="hood_back", seed=29, velvet=velv)
    if tier == 3:
        draw_trim_h(sheet, tail1_uvs["south"], 6, trim, 1, 13)
        draw_trim_v(sheet, tail1_uvs["south"], 6, trim, 1, 6)
        draw_trim_v(sheet, tail1_uvs["south"], 7, trim, 1, 6)
    elif tier == 2:
        draw_trim_h(sheet, tail1_uvs["south"], 6, trim, 2, 12)
    copy_rect_hflip(sheet, tail1_uvs["east"], tail1_uvs["west"])

    tail2_uvs = alloc_sym_caps_box(sheet, 8, 6, 4)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, tail2_uvs[f], robe, mode="hood_back", seed=31, velvet=velv)
    if tier >= 2:
        draw_trim_h(sheet, tail2_uvs["south"], 4, trim, 1, 7)
    if tier == 3:
        sheet.set_px(tail2_uvs["south"], 3, 2, trim[0])
        sheet.set_px(tail2_uvs["south"], 4, 2, trim[0])
    copy_rect_hflip(sheet, tail2_uvs["east"], tail2_uvs["west"])

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], hood_uvs),
        make_geo_cube_128([-4.5, 32.0, -4.0], [9.0, 1.0, 8.5], crown_uvs),
        make_geo_cube_128([-3.5, 31.5, -5.0], [7.0, 1.0, 0.5], brow_uvs),
        make_geo_cube_128([-3.5, 28.5, 4.0], [7.0, 4.0, 2.0], tail1_uvs, rotation=[-16, 0, 0], pivot=[0, 31.5, 4.0]),
        make_geo_cube_128([-2.0, 26.5, 5.5], [4.0, 3.0, 2.0], tail2_uvs, rotation=[-28, 0, 0], pivot=[0, 29.0, 5.5]),
    ]

    # --- 2. BODY: crimson-charcoal robe, shoulder mantle/capelet, wide clasped belt ---
    torso_uvs = alloc_distinct_box(sheet, 17, 24, 9)
    shade_cloth(sheet, torso_uvs["up"], charc, ao_top=False, ao_bottom=False, seed=37)
    shade_cloth(sheet, torso_uvs["down"], charc, ao_top=False, ao_bottom=False, seed=37)
    tn, ts, te, tw = torso_uvs["north"], torso_uvs["south"], torso_uvs["east"], torso_uvs["west"]
    shade_cloth(sheet, tn, robe, mode="vertical", seed=41, velvet=velv)
    # Deep charcoal inner tunic V-front opening
    for ry in range(0, 24):
        half = max(2, 4 - ry // 3) if ry < 9 else 2
        cx0, cx1 = 8 - half, 9 + half
        for rx in range(cx0, cx1):
            sheet.set_px(tn, rx, ry, charc[2 if (rx in (8, 9) and ry > 4) else 3])
        # Border lining flanking the inner tunic
        if cx0 - 1 >= 0:
            sheet.set_px(tn, cx0 - 1, ry, trim[1 if tier >= 2 else 3] if ry % 2 == 0 or tier >= 2 else robe[4])
        if cx1 < 17:
            sheet.set_px(tn, cx1, ry, trim[1 if tier >= 2 else 3] if ry % 2 == 0 or tier >= 2 else robe[4])
    if tier == 3:
        # Subtle fiery gold V-chevrons down inner tunic
        for ry in range(6, 17, 3):
            sheet.set_px(tn, 8, ry, trim[0])
            sheet.set_px(tn, 7, ry - 1, trim[2])
            sheet.set_px(tn, 9, ry - 1, trim[2])

    shade_cloth(sheet, ts, robe, mode="vertical", seed=43, velvet=velv)
    draw_trim_v(sheet, ts, 8, charc[:3] if tier == 1 else trim, 1, 22)
    shade_cloth(sheet, te, robe, mode="vertical", seed=47, velvet=velv)
    if tier >= 2:
        draw_trim_v(sheet, te, 8, trim, 1, 23)  # u=8 = -Z front seam
    copy_rect_hflip(sheet, te, tw)

    # Shoulder mantle / short capelet drape on upper torso (X in [-4.75, 4.75], Y in [20.0, 24.0])
    mantle_uvs = alloc_distinct_box(sheet, 19, 8, 11)
    shade_cloth(sheet, mantle_uvs["up"], robe, mode="mantle", ao_top=False, ao_bottom=False, seed=53, velvet=velv)
    shade_cloth(sheet, mantle_uvs["down"], charc, ao_top=False, ao_bottom=False, seed=53)
    # Dark neck hole shadow on mantle top
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, charc[4])
    for f in ("north", "south", "east"):
        shade_cloth(sheet, mantle_uvs[f], robe, mode="mantle", seed=59, velvet=velv)
        # Layered hem trim at bottom
        draw_trim_h(sheet, mantle_uvs[f], 7, trim if tier >= 2 else leather)
        if tier == 2:
            # Crisp bronze-gold rivets along mantle
            _, _, mw, _ = mantle_uvs[f]
            for rx in (2, mw - 3):
                sheet.set_px(mantle_uvs[f], rx, 5, trim[0])
                sheet.set_px(mantle_uvs[f], rx, 6, trim[4])
        elif tier == 3:
            draw_flame_hem(sheet, mantle_uvs[f], trim, robe, 6, 1, mantle_uvs[f][2] - 1, step=4)
    # Subtle notch split at center front of mantle
    sheet.fill_rect(mantle_uvs["north"], 8, 4, 11, 8, charc[4])
    sheet.set_px(mantle_uvs["north"], 7, 5, trim[1 if tier >= 2 else 3])
    sheet.set_px(mantle_uvs["north"], 11, 5, trim[1 if tier >= 2 else 3])
    copy_rect_hflip(sheet, mantle_uvs["east"], mantle_uvs["west"])

    # Clasp medallion holding mantle at front chest
    mclasp_uvs = alloc_sym_caps_box(sheet, 6, 4, 1, share_back=True)
    shade_metal(sheet, mclasp_uvs["north"], trim, rivets=False, seed=61)
    sheet.fill_rect(mclasp_uvs["north"], 2, 1, 4, 3, accent if tier >= 2 else robe[2])
    sheet.fill_face(mclasp_uvs["up"], trim[0])
    sheet.fill_face(mclasp_uvs["east"], trim[3])
    copy_rect_hflip(sheet, mclasp_uvs["east"], mclasp_uvs["west"])

    # Back capelet (2 stepped vertical panels, continuous seam, oz=2.5 >= 2.0, oy >= 9.0 >= 6.5)
    cape_u_uvs = alloc_sym_caps_box(sheet, 18, 18, 2)
    shade_cloth(sheet, cape_u_uvs["south"], robe, mode="mantle", ao_bottom=False, seed=67, velvet=velv)
    shade_cloth(sheet, cape_u_uvs["north"], charc, mode="vertical", ao_bottom=False, seed=67)
    shade_cloth(sheet, cape_u_uvs["up"], robe, ao_top=False, ao_bottom=False, seed=67, velvet=velv)
    shade_cloth(sheet, cape_u_uvs["east"], robe, ao_top=False, ao_bottom=False, seed=67, velvet=velv)
    if tier >= 2:
        draw_trim_v(sheet, cape_u_uvs["south"], 1, trim, 1, 18)
        draw_trim_v(sheet, cape_u_uvs["south"], 16, trim, 1, 18)
    if tier == 3:
        # Subtle ember-gold geometric spine emblem on upper back cape
        for ry in (5, 9, 13):
            sheet.set_px(cape_u_uvs["south"], 8, ry, trim[0])
            sheet.set_px(cape_u_uvs["south"], 9, ry, trim[0])
            sheet.set_px(cape_u_uvs["south"], 7, ry + 1, trim[2])
            sheet.set_px(cape_u_uvs["south"], 10, ry + 1, trim[2])
    copy_rect_hflip(sheet, cape_u_uvs["east"], cape_u_uvs["west"])

    cape_l_uvs = alloc_sym_caps_box(sheet, 16, 11, 2)
    shade_cloth(sheet, cape_l_uvs["south"], robe, mode="vertical", ao_top=False, seed=71, velvet=velv)
    shade_cloth(sheet, cape_l_uvs["north"], charc, mode="vertical", ao_top=False, seed=71)
    shade_cloth(sheet, cape_l_uvs["up"], robe, ao_top=False, ao_bottom=False, seed=71, velvet=velv)
    shade_cloth(sheet, cape_l_uvs["east"], robe, ao_top=False, ao_bottom=False, seed=71, velvet=velv)
    if tier == 1:
        draw_trim_h(sheet, cape_l_uvs["south"], 9, charc, 0, 16)
    elif tier == 2:
        draw_trim_h(sheet, cape_l_uvs["south"], 9, trim, 0, 16)
        draw_trim_v(sheet, cape_l_uvs["south"], 1, trim, 0, 9)
        draw_trim_v(sheet, cape_l_uvs["south"], 14, trim, 0, 9)
    else:
        draw_flame_hem(sheet, cape_l_uvs["south"], trim, robe, 9, 1, 15, step=4)
        draw_trim_v(sheet, cape_l_uvs["south"], 1, trim, 0, 8)
        draw_trim_v(sheet, cape_l_uvs["south"], 14, trim, 0, 8)
    copy_rect_hflip(sheet, cape_l_uvs["east"], cape_l_uvs["west"])

    # Wide clasped belt (y=12.0..15.0)
    belt_uvs = alloc_sym_caps_box(sheet, 18, 6, 10)
    shade_leather(sheet, belt_uvs["up"], leather, stitched=False, seed=73)
    for f in ("north", "south", "east"):
        shade_leather(sheet, belt_uvs[f], leather, stitched=True, seed=79)
        if tier == 2:
            # Runic belt stitching in warm pale gold
            draw_trim_h(sheet, belt_uvs[f], 0, trim)
            draw_trim_h(sheet, belt_uvs[f], 5, trim)
            for rx in range(2, belt_uvs[f][2] - 2, 3):
                sheet.set_px(belt_uvs[f], rx, 2, trim[0])
                sheet.set_px(belt_uvs[f], rx, 3, trim[2])
        elif tier == 3:
            draw_trim_h(sheet, belt_uvs[f], 0, trim)
            draw_trim_h(sheet, belt_uvs[f], 5, trim)
            draw_zigzag_h(sheet, belt_uvs[f], 3, trim, 1, belt_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, belt_uvs["east"], belt_uvs["west"])

    buckle_uvs = alloc_sym_caps_box(sheet, 6, 6, 1, share_back=True)
    shade_metal(sheet, buckle_uvs["north"], trim, rivets=(tier >= 2), seed=83)
    sheet.fill_rect(buckle_uvs["north"], 2, 2, 4, 4, accent if tier == 3 else leather[3])
    sheet.fill_face(buckle_uvs["up"], trim[0])
    sheet.fill_face(buckle_uvs["east"], trim[3])
    copy_rect_hflip(sheet, buckle_uvs["east"], buckle_uvs["west"])

    body_cubes = [
        make_geo_cube_128([-4.25, 12.0, -2.25], [8.5, 12.0, 4.5], torso_uvs),
        make_geo_cube_128([-4.75, 20.0, -2.75], [9.5, 4.0, 5.5], mantle_uvs),
        make_geo_cube_128([-1.5, 20.0, -3.25], [3.0, 2.0, 0.5], mclasp_uvs),
        make_geo_cube_128([-4.5, 14.5, 2.5], [9.0, 9.0, 1.0], cape_u_uvs),
        make_geo_cube_128([-4.0, 9.0, 2.5], [8.0, 5.5, 1.0], cape_l_uvs),
        make_geo_cube_128([-4.5, 12.0, -2.5], [9.0, 3.0, 5.0], belt_uvs),
        make_geo_cube_128([-1.5, 12.0, -3.0], [3.0, 3.0, 0.5], buckle_uvs),
    ]

    # --- 3. LEGGING TORSO LAYER (waistband oy=11.0 >= 11.0) ---
    lt_uvs = alloc_sym_caps_box(sheet, 17, 6, 9)
    shade_cloth(sheet, lt_uvs["up"], charc, ao_top=False, ao_bottom=False, seed=89)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, lt_uvs[f], robe, ao_top=True, ao_bottom=False, seed=91, velvet=velv)
        if tier >= 2:
            draw_trim_h(sheet, lt_uvs[f], 5, trim)
    copy_rect_hflip(sheet, lt_uvs["east"], lt_uvs["west"])
    leg_torso_cubes = [
        make_geo_cube_128([-4.25, 11.0, -2.25], [8.5, 3.0, 4.5], lt_uvs),
    ]

    # --- 4. ARMS: draped sleeves + forearm cuffs + raised shoulder mantle caps (clearance 0.50u) ---
    sl_uvs = alloc_sym_caps_box(sheet, 9, 24, 10)
    shade_cloth(sheet, sl_uvs["up"], robe, mode="mantle", ao_top=False, ao_bottom=False, seed=97, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, sl_uvs[f], robe, mode="sleeve", seed=101, velvet=velv)
        draw_trim_h(sheet, sl_uvs[f], 21, trim if tier >= 2 else charc)
        if tier == 3:
            draw_flame_hem(sheet, sl_uvs[f], trim, robe, 20, 1, sl_uvs[f][2] - 1, step=4)
    copy_rect_hflip(sheet, sl_uvs["east"], sl_uvs["west"])
    sl_uvs_l = dict(sl_uvs)

    cuff_uvs = alloc_sym_caps_box(sheet, 10, 7, 11)
    shade_leather(sheet, cuff_uvs["up"], leather, stitched=False, seed=103)
    for f in ("north", "south", "east"):
        shade_leather(sheet, cuff_uvs[f], leather, stitched=True, seed=107)
        if tier >= 2:
            draw_trim_h(sheet, cuff_uvs[f], 0, trim)
            draw_trim_h(sheet, cuff_uvs[f], 6, trim)
            sheet.set_px(cuff_uvs[f], 2, 3, trim[0])
            sheet.set_px(cuff_uvs[f], cuff_uvs[f][2] - 3, 3, trim[0])
        if tier == 3:
            draw_zigzag_h(sheet, cuff_uvs[f], 3, trim, 1, cuff_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, cuff_uvs["east"], cuff_uvs["west"])

    scap_uvs = alloc_sym_caps_box(sheet, 8, 8, 11)
    shade_cloth(sheet, scap_uvs["up"], robe, mode="mantle", seed=109, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, scap_uvs[f], robe, mode="mantle", seed=113, velvet=velv)
        draw_trim_h(sheet, scap_uvs[f], 7, trim if tier >= 2 else leather)
        if tier == 2:
            sheet.set_px(scap_uvs[f], scap_uvs[f][2] // 2, 4, trim[0])
            sheet.set_px(scap_uvs[f], scap_uvs[f][2] // 2, 5, trim[3])
        elif tier == 3:
            draw_flame_hem(sheet, scap_uvs[f], trim, robe, 6, 1, scap_uvs[f][2] - 1, step=4)
    copy_rect_hflip(sheet, scap_uvs["east"], scap_uvs["west"])

    # R arm outer edge X=-9.0..-5.0 (clearance 0.50u from head X=+-4.5)
    rarm_cubes = [
        make_geo_cube_128([-8.5, 12.0, -2.5], [4.5, 12.0, 5.0], sl_uvs),
        make_geo_cube_128([-9.0, 13.0, -2.75], [5.0, 3.5, 5.5], cuff_uvs),
        make_geo_cube_128([-9.0, 20.5, -2.75], [4.0, 4.0, 5.5], scap_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.5], [4.5, 12.0, 5.0], sl_uvs_l),
        make_geo_cube_128([4.0, 13.0, -2.75], [5.0, 3.5, 5.5], cuff_uvs),
        make_geo_cube_128([5.0, 20.5, -2.75], [4.0, 4.0, 5.5], scap_uvs),
    ]

    # --- 5. LEGS: lower robe panels (Y_max = 12.0 STRICTLY!) ---
    leg_r_uvs = alloc_sym_caps_box(sheet, 9, 18, 10)
    shade_cloth(sheet, leg_r_uvs["up"], charc, ao_top=False, ao_bottom=False, seed=127)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, leg_r_uvs[f], robe, mode="vertical", seed=131, velvet=velv)
        # Hem trim near bottom of robe panel
        draw_trim_h(sheet, leg_r_uvs[f], 16, trim if tier >= 2 else charc)
        if tier == 3:
            draw_flame_hem(sheet, leg_r_uvs[f], trim, robe, 15, 0, leg_r_uvs[f][2], step=4)
    # Dark inner slit edge on Right leg's inner border (north u=8, south u=0)
    sheet.vline(leg_r_uvs["north"], 8, charc[4], 0, 17)
    sheet.vline(leg_r_uvs["south"], 0, charc[4], 0, 17)
    copy_rect_hflip(sheet, leg_r_uvs["east"], leg_r_uvs["west"])

    leg_l_n = sheet.alloc_rect(9, 18)
    leg_l_s = sheet.alloc_rect(9, 18)
    copy_rect_hflip(sheet, leg_r_uvs["north"], leg_l_n)
    copy_rect_hflip(sheet, leg_r_uvs["south"], leg_l_s)
    leg_l_uvs = {
        "up": leg_r_uvs["up"], "down": leg_r_uvs["down"],
        "north": leg_l_n, "south": leg_l_s,
        "east": leg_r_uvs["east"], "west": leg_r_uvs["west"],
    }

    # Front waist tabard flaps (Y_max = 12.0!)
    tab_r_uvs = alloc_sym_caps_box(sheet, 5, 16, 1, share_back=True)
    shade_cloth(sheet, tab_r_uvs["north"], robe, mode="vertical", seed=137, velvet=velv)
    sheet.vline(tab_r_uvs["north"], 0, trim[1 if tier >= 2 else 3], 0, 15)
    sheet.vline(tab_r_uvs["north"], 4, charc[4], 0, 16)
    draw_trim_h(sheet, tab_r_uvs["north"], 14, trim if tier >= 2 else charc)
    if tier >= 2:
        for ry in (3, 7, 11):
            sheet.set_px(tab_r_uvs["north"], 2, ry, trim[0])
            if tier == 3:
                sheet.set_px(tab_r_uvs["north"], 2, ry + 1, accent)
    sheet.fill_face(tab_r_uvs["up"], robe[3])
    sheet.fill_face(tab_r_uvs["east"], trim[3] if tier >= 2 else robe[4])
    copy_rect_hflip(sheet, tab_r_uvs["east"], tab_r_uvs["west"])

    tab_l_n = sheet.alloc_rect(5, 16)
    copy_rect_hflip(sheet, tab_r_uvs["north"], tab_l_n)
    tab_l_uvs = {
        "up": tab_r_uvs["up"], "down": tab_r_uvs["down"],
        "north": tab_l_n, "south": tab_l_n,
        "east": tab_r_uvs["east"], "west": tab_r_uvs["west"],
    }

    rleg_cubes = [
        make_geo_cube_128([-4.5, 3.0, -2.5], [4.5, 9.0, 5.0], leg_r_uvs),
        make_geo_cube_128([-2.5, 4.0, -3.0], [2.5, 8.0, 0.5], tab_r_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([0.0, 3.0, -2.5], [4.5, 9.0, 5.0], leg_l_uvs),
        make_geo_cube_128([0.0, 4.0, -3.0], [2.5, 8.0, 0.5], tab_l_uvs),
    ]

    # --- 6. BOOTS: leather-metal boots (Y_max <= 12.0!) ---
    boot_uvs = alloc_sym_caps_box(sheet, 9, 11, 10)
    shade_leather(sheet, boot_uvs["up"], leather, stitched=False, seed=139)
    for f in ("north", "south", "east"):
        shade_leather(sheet, boot_uvs[f], leather, stitched=True, seed=149)
        draw_trim_h(sheet, boot_uvs[f], 10, bmetal)
    copy_rect_hflip(sheet, boot_uvs["east"], boot_uvs["west"])

    bcuff_uvs = alloc_sym_caps_box(sheet, 9, 4, 11)
    shade_metal(sheet, bcuff_uvs["up"], bmetal, rivets=False, seed=151)
    for f in ("north", "south", "east"):
        shade_metal(sheet, bcuff_uvs[f], bmetal, rivets=False, seed=157)
        if tier >= 2:
            draw_trim_h(sheet, bcuff_uvs[f], 0, trim)
    copy_rect_hflip(sheet, bcuff_uvs["east"], bcuff_uvs["west"])

    toe_uvs = alloc_sym_caps_box(sheet, 9, 4, 1, share_back=True)
    shade_metal(sheet, toe_uvs["north"], bmetal, rivets=False, seed=163)
    if tier == 3:
        draw_trim_h(sheet, toe_uvs["north"], 0, trim, 1, 8)
    sheet.fill_face(toe_uvs["up"], bmetal[1])
    sheet.fill_face(toe_uvs["east"], bmetal[3])
    copy_rect_hflip(sheet, toe_uvs["east"], toe_uvs["west"])

    rboot_cubes = [
        make_geo_cube_128([-4.5, 0.0, -2.5], [4.5, 5.5, 5.0], boot_uvs),
        make_geo_cube_128([-4.75, 4.0, -2.75], [4.75, 2.0, 5.5], bcuff_uvs),
        make_geo_cube_128([-4.5, 0.0, -3.0], [4.5, 2.0, 0.5], toe_uvs),
    ]
    lboot_cubes = [
        make_geo_cube_128([0.0, 0.0, -2.5], [4.5, 5.5, 5.0], boot_uvs),
        make_geo_cube_128([0.0, 4.0, -2.75], [4.75, 2.0, 5.5], bcuff_uvs),
        make_geo_cube_128([0.0, 0.0, -3.0], [4.5, 2.0, 0.5], toe_uvs),
    ]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


# ---------------------------------------------------------------------------
# BUILD ELECTROMANCER (SHARED GEO ACROSS T1/T2/T3 — pure storm mage, NOT steampunk!)
# ---------------------------------------------------------------------------
def build_electromancer_model(tier: int):
    pal = ELECTRO_PALETTES[tier]
    robe = pal["robe"]
    lining = pal["lining"]
    sash = pal["sash"]
    trim = pal["trim"]
    gold = pal["gold"]
    boots = pal["boots"]
    accent = pal["accent"]
    velv = pal["velvet"]
    sheet = TextureSheet128()

    clear_18 = sheet.alloc_rect(18, 18)
    sheet.fill_face(clear_18, C_TRANSPARENT)

    # --- 1. HEAD: hooded cowl with open transparent 8x8 player face window ---
    hood_uvs = alloc_distinct_box(sheet, 18, 18, 18, skip_down=True, clear_rect=clear_18)
    hn, hs, hu, he, hw = hood_uvs["north"], hood_uvs["south"], hood_uvs["up"], hood_uvs["east"], hood_uvs["west"]

    shade_cloth(sheet, hu, robe, mode="crown", seed=211, velvet=velv)
    draw_trim_v(sheet, hu, 8, trim if tier >= 2 else sash[:3], 1, 17)
    draw_trim_v(sheet, hu, 9, gold if tier == 3 else (trim if tier == 2 else robe[:3]), 1, 17)

    shade_cloth(sheet, hs, robe, mode="hood_back", seed=223, velvet=velv)
    if tier >= 2:
        draw_trim_h(sheet, hs, 16, trim, 1, 17)
    if tier == 3:
        draw_zigzag_h(sheet, hs, 14, gold, 2, 16, amp=1, period=4)

    # East side: u=0 = +Z back, u=17 = -Z front!
    shade_cloth(sheet, he, robe, mode="hood_side", seed=227, velvet=velv)
    for ry in range(18):
        if tier == 1:
            sheet.set_px(he, 17, ry, trim[2] if ry < 8 else robe[4])
            sheet.set_px(he, 16, ry, lining[4])
        elif tier == 2:
            sheet.set_px(he, 17, ry, trim[0 if ry % 3 == 0 else 1])
            sheet.set_px(he, 16, ry, sash[1] if ry % 4 == 1 else lining[4])
        else:
            sheet.set_px(he, 17, ry, gold[0 if ry % 2 == 0 else 1])
            sheet.set_px(he, 16, ry, trim[1 if ry % 3 == 0 else 2])
    if tier >= 2:
        draw_zigzag_h(sheet, he, 15, trim if tier == 2 else gold, 1, 15, amp=1, period=4)
    copy_rect_hflip(sheet, he, hw)

    # Open transparent face window aligned to standard MC 8x8 head (rx=1..16, ry=1..16)
    shade_cloth(sheet, hn, robe, mode="hood_front", ao_bottom=False, seed=229, velvet=velv)
    for ry in range(18):
        if ry <= 2:
            continue
        elif ry == 3:
            c0, c1 = 7, 11
        elif ry == 4:
            c0, c1 = 5, 13
        elif ry == 5:
            c0, c1 = 4, 14
        elif ry == 6:
            c0, c1 = 3, 15
        else:  # ry=7..17 (full eyes ry=8..11 & mouth/chin ry=12..17 open!)
            c0, c1 = 2, 16
        for rx in range(c0, c1):
            sheet.set_px(hn, rx, ry, C_TRANSPARENT)
        for ex in (c0 - 1, c1):
            if 0 <= ex < 18:
                if tier == 1:
                    col = trim[1] if ry <= 6 else trim[3]
                elif tier == 2:
                    col = trim[0] if ry % 3 == 0 else trim[1]
                else:
                    col = gold[0] if ry % 2 == 0 else trim[1]
                sheet.set_px(hn, ex, ry, col)
        for sx in (c0 - 2, c1 + 1):
            if 0 <= sx < 18:
                sheet.set_px(hn, sx, ry, lining[4] if tier == 1 else (sash[1] if (tier == 2 and ry % 4 == 0) else lining[3]))
    # Crisp storm diamond motif on brow apex
    sheet.set_px(hn, 8, 1, gold[0] if tier == 3 else trim[0])
    sheet.set_px(hn, 9, 1, gold[0] if tier == 3 else trim[0])
    sheet.set_px(hn, 8, 2, trim[1])
    sheet.set_px(hn, 9, 2, trim[1])
    if tier == 3:
        sheet.set_px(hn, 7, 2, gold[1])
        sheet.set_px(hn, 10, 2, gold[1])
        sheet.set_px(hn, 8, 0, gold[0])
        sheet.set_px(hn, 9, 0, gold[0])

    crown_uvs = alloc_sym_caps_box(sheet, 18, 2, 18)
    shade_cloth(sheet, crown_uvs["up"], robe, mode="crown", ao_top=False, ao_bottom=False, seed=233, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, crown_uvs[f], robe, ao_top=False, ao_bottom=False, seed=233, velvet=velv)
        if tier >= 2:
            draw_trim_h(sheet, crown_uvs[f], 0, gold if tier == 3 else trim)
    copy_rect_hflip(sheet, crown_uvs["east"], crown_uvs["west"])

    # Angular caster brow peak (above eyes, zero occlusion!)
    peak_uvs = alloc_sym_caps_box(sheet, 8, 3, 1)
    shade_cloth(sheet, peak_uvs["north"], robe, ao_top=False, ao_bottom=False, seed=239, velvet=velv)
    sheet.hline(peak_uvs["north"], 2, gold[0] if tier == 3 else trim[0], 1, 7)
    sheet.set_px(peak_uvs["north"], 3, 1, accent if tier >= 2 else trim[1])
    sheet.set_px(peak_uvs["north"], 4, 1, accent if tier >= 2 else trim[1])
    shade_cloth(sheet, peak_uvs["south"], lining, ao_top=False, ao_bottom=False, seed=239)
    sheet.fill_face(peak_uvs["up"], robe[1])
    sheet.fill_face(peak_uvs["east"], trim[2])
    copy_rect_hflip(sheet, peak_uvs["east"], peak_uvs["west"])

    tail1_uvs = alloc_sym_caps_box(sheet, 14, 8, 4)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, tail1_uvs[f], robe, mode="hood_back", seed=241, velvet=velv)
    if tier >= 2:
        draw_trim_h(sheet, tail1_uvs["south"], 6, gold if tier == 3 else trim, 1, 13)
    copy_rect_hflip(sheet, tail1_uvs["east"], tail1_uvs["west"])

    tail2_uvs = alloc_sym_caps_box(sheet, 8, 6, 4)
    for f in ("up", "north", "south", "east"):
        shade_cloth(sheet, tail2_uvs[f], robe, mode="hood_back", seed=251, velvet=velv)
    if tier == 3:
        sheet.set_px(tail2_uvs["south"], 3, 2, gold[0])
        sheet.set_px(tail2_uvs["south"], 4, 2, gold[0])
    copy_rect_hflip(sheet, tail2_uvs["east"], tail2_uvs["west"])

    head_cubes = [
        make_geo_cube_128([-4.5, 23.5, -4.5], [9.0, 9.0, 9.0], hood_uvs),
        make_geo_cube_128([-4.5, 32.0, -4.5], [9.0, 1.0, 9.0], crown_uvs),
        make_geo_cube_128([-2.0, 31.0, -5.0], [4.0, 1.5, 0.5], peak_uvs),
        make_geo_cube_128([-3.5, 28.5, 4.0], [7.0, 4.0, 2.0], tail1_uvs, rotation=[-14, 0, 0], pivot=[0, 31.5, 4.0]),
        make_geo_cube_128([-2.0, 26.5, 5.5], [4.0, 3.0, 2.0], tail2_uvs, rotation=[-26, 0, 0], pivot=[0, 29.0, 5.5]),
    ]

    # --- 2. BODY: deep-indigo/slate robe, flared high collar/mantle, diagonal sash & silver clasps ---
    torso_uvs = alloc_distinct_box(sheet, 17, 24, 9)
    shade_cloth(sheet, torso_uvs["up"], lining, ao_top=False, ao_bottom=False, seed=257)
    shade_cloth(sheet, torso_uvs["down"], lining, ao_top=False, ao_bottom=False, seed=257)
    tn, ts, te, tw = torso_uvs["north"], torso_uvs["south"], torso_uvs["east"], torso_uvs["west"]
    shade_cloth(sheet, tn, robe, mode="vertical", seed=263, velvet=velv)
    shade_cloth(sheet, ts, robe, mode="vertical", seed=269, velvet=velv)
    shade_cloth(sheet, te, robe, mode="vertical", seed=271, velvet=velv)

    # Diagonal storm sash sweeping across front chest (top-right rx=14 -> bottom-left rx=2) & back
    for ry in range(24):
        cx = int(round(13.5 - ry * 0.48))
        for dx in range(-2, 3):
            rx = cx + dx
            if 0 <= rx < 17:
                if dx in (-2, 2):
                    col = trim[1 if tier >= 2 else 3] if tier >= 2 or ry % 2 == 0 else sash[3]
                elif dx == 0 and tier == 3 and ry % 3 == 0:
                    col = gold[0]
                elif dx == 0 and tier == 2 and ry % 4 == 0:
                    col = trim[0]
                else:
                    col = sash[1 if dx == -1 else 2]
                sheet.set_px(tn, rx, ry, col)
        # Matching diagonal back sash
        bx = 16 - cx
        for dx in range(-2, 3):
            rx = bx + dx
            if 0 <= rx < 17:
                if dx in (-2, 2):
                    col = trim[1 if tier >= 2 else 3] if tier >= 2 else sash[3]
                else:
                    col = sash[2]
                sheet.set_px(ts, rx, ry, col)

    # Inner collar shadow at top front
    sheet.fill_rect(tn, 6, 0, 11, 5, lining[4])
    if tier >= 2:
        draw_trim_v(sheet, te, 8, trim, 1, 23)
    copy_rect_hflip(sheet, te, tw)

    # Flared shoulder mantle (angular swept caster mantle)
    mantle_uvs = alloc_distinct_box(sheet, 19, 7, 11)
    shade_cloth(sheet, mantle_uvs["up"], robe, mode="mantle", ao_top=False, ao_bottom=False, seed=277, velvet=velv)
    sheet.fill_rect(mantle_uvs["up"], 5, 2, 14, 9, lining[4])
    shade_cloth(sheet, mantle_uvs["down"], lining, ao_top=False, ao_bottom=False, seed=277)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, mantle_uvs[f], lining, mode="mantle", seed=281, velvet=velv)
        draw_trim_h(sheet, mantle_uvs[f], 6, gold if tier == 3 else trim)
        if tier == 2:
            draw_zigzag_h(sheet, mantle_uvs[f], 3, trim, 1, mantle_uvs[f][2] - 1, amp=1, period=4)
        elif tier == 3:
            draw_zigzag_h(sheet, mantle_uvs[f], 3, trim, 1, mantle_uvs[f][2] - 1, amp=1, period=4)
            for rx in range(2, mantle_uvs[f][2] - 2, 4):
                sheet.set_px(mantle_uvs[f], rx, 1, gold[0])
    sheet.fill_rect(mantle_uvs["north"], 8, 2, 11, 7, lining[4])
    copy_rect_hflip(sheet, mantle_uvs["east"], mantle_uvs["west"])

    # High flared BACK collar (oy=22.5 >= 22.5, oz=2.25 >= 2.0 — iconic ISS electromancer silhouette!)
    collar_b_uvs = alloc_sym_caps_box(sheet, 18, 9, 2)
    for f in ("north", "south", "up", "east"):
        shade_cloth(sheet, collar_b_uvs[f], lining if f == "north" else robe, mode="mantle", seed=283, velvet=velv)
    draw_trim_h(sheet, collar_b_uvs["north"], 0, gold if tier == 3 else trim)
    draw_trim_h(sheet, collar_b_uvs["south"], 0, gold if tier == 3 else trim)
    if tier >= 2:
        draw_trim_v(sheet, collar_b_uvs["south"], 1, trim, 1, 8)
        draw_trim_v(sheet, collar_b_uvs["south"], 16, trim, 1, 8)
    if tier == 3:
        draw_zigzag_h(sheet, collar_b_uvs["north"], 4, gold, 2, 16, amp=1, period=4)
        draw_zigzag_h(sheet, collar_b_uvs["south"], 4, gold, 2, 16, amp=1, period=4)
    copy_rect_hflip(sheet, collar_b_uvs["east"], collar_b_uvs["west"])

    # Flared collar side wings (widened slightly to peek crisply beside hood in FRONT view!)
    cwing_uvs = alloc_sym_caps_box(sheet, 4, 10, 2)
    for f in ("north", "south", "up", "east"):
        shade_cloth(sheet, cwing_uvs[f], robe, ao_top=False, ao_bottom=False, seed=293, velvet=velv)
    draw_trim_h(sheet, cwing_uvs["north"], 0, gold if tier == 3 else trim)
    draw_trim_h(sheet, cwing_uvs["south"], 0, gold if tier == 3 else trim)
    if tier >= 2:
        draw_trim_v(sheet, cwing_uvs["north"], 0, gold if tier == 3 else trim, 0, 9)
        draw_trim_v(sheet, cwing_uvs["south"], 3, gold if tier == 3 else trim, 0, 9)
    copy_rect_hflip(sheet, cwing_uvs["east"], cwing_uvs["west"])

    # Silver mantle brooch/clasp
    brooch_uvs = alloc_sym_caps_box(sheet, 6, 5, 1, share_back=True)
    shade_metal(sheet, brooch_uvs["north"], trim, rivets=False, seed=307)
    sheet.fill_rect(brooch_uvs["north"], 2, 1, 4, 4, accent if tier >= 2 else sash[0])
    if tier == 3:
        sheet.set_px(brooch_uvs["north"], 0, 2, gold[0])
        sheet.set_px(brooch_uvs["north"], 5, 2, gold[0])
    sheet.fill_face(brooch_uvs["up"], trim[0])
    sheet.fill_face(brooch_uvs["east"], trim[3])
    copy_rect_hflip(sheet, brooch_uvs["east"], brooch_uvs["west"])

    # Storm coat back panels (continuous seam, oz=2.5 >= 2.0, oy >= 8.0 >= 6.5)
    bcoat_u_uvs = alloc_sym_caps_box(sheet, 17, 17, 2)
    shade_cloth(sheet, bcoat_u_uvs["south"], robe, mode="mantle", ao_bottom=False, seed=311, velvet=velv)
    shade_cloth(sheet, bcoat_u_uvs["north"], lining, mode="vertical", ao_bottom=False, seed=311)
    shade_cloth(sheet, bcoat_u_uvs["up"], robe, ao_top=False, ao_bottom=False, seed=311, velvet=velv)
    shade_cloth(sheet, bcoat_u_uvs["east"], robe, ao_top=False, ao_bottom=False, seed=311, velvet=velv)
    if tier >= 2:
        draw_trim_v(sheet, bcoat_u_uvs["south"], 1, trim, 1, 17)
        draw_trim_v(sheet, bcoat_u_uvs["south"], 15, trim, 1, 17)
    if tier == 3:
        # Crisp lightning-diamond spine motif on upper back coat
        for ry in (4, 8, 12):
            sheet.set_px(bcoat_u_uvs["south"], 8, ry, gold[0])
            sheet.set_px(bcoat_u_uvs["south"], 7, ry + 1, trim[0])
            sheet.set_px(bcoat_u_uvs["south"], 9, ry + 1, trim[0])
    copy_rect_hflip(sheet, bcoat_u_uvs["east"], bcoat_u_uvs["west"])

    bcoat_l_uvs = alloc_sym_caps_box(sheet, 16, 13, 2)
    shade_cloth(sheet, bcoat_l_uvs["south"], robe, mode="vertical", ao_top=False, seed=313, velvet=velv)
    shade_cloth(sheet, bcoat_l_uvs["north"], lining, mode="vertical", ao_top=False, seed=313)
    shade_cloth(sheet, bcoat_l_uvs["up"], robe, ao_top=False, ao_bottom=False, seed=313, velvet=velv)
    shade_cloth(sheet, bcoat_l_uvs["east"], robe, ao_top=False, ao_bottom=False, seed=313, velvet=velv)
    draw_trim_h(sheet, bcoat_l_uvs["south"], 11, gold if tier == 3 else trim)
    if tier >= 2:
        draw_zigzag_h(sheet, bcoat_l_uvs["south"], 8, trim, 2, 14, amp=1, period=4)
    copy_rect_hflip(sheet, bcoat_l_uvs["east"], bcoat_l_uvs["west"])

    # Belt + silver storm clasp
    belt_uvs = alloc_sym_caps_box(sheet, 18, 6, 10)
    shade_cloth(sheet, belt_uvs["up"], sash, ao_top=False, ao_bottom=False, seed=317)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, belt_uvs[f], sash, ao_top=True, ao_bottom=True, seed=331)
        draw_trim_h(sheet, belt_uvs[f], 0, gold if tier == 3 else trim)
        draw_trim_h(sheet, belt_uvs[f], 5, gold if tier == 3 else trim)
        if tier == 3:
            draw_zigzag_h(sheet, belt_uvs[f], 3, trim, 1, belt_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, belt_uvs["east"], belt_uvs["west"])

    buckle_uvs = alloc_sym_caps_box(sheet, 6, 6, 1, share_back=True)
    shade_metal(sheet, buckle_uvs["north"], gold if tier == 3 else trim, rivets=(tier >= 2), seed=337)
    sheet.fill_rect(buckle_uvs["north"], 2, 2, 4, 4, accent if tier >= 2 else sash[0])
    sheet.fill_face(buckle_uvs["up"], trim[0])
    sheet.fill_face(buckle_uvs["east"], trim[3])
    copy_rect_hflip(sheet, buckle_uvs["east"], buckle_uvs["west"])

    body_cubes = [
        make_geo_cube_128([-4.25, 12.0, -2.25], [8.5, 12.0, 4.5], torso_uvs),
        make_geo_cube_128([-4.75, 20.5, -2.75], [9.5, 3.5, 5.5], mantle_uvs),
        make_geo_cube_128([-4.5, 22.5, 2.25], [9.0, 4.5, 1.0], collar_b_uvs, rotation=[-16, 0, 0], pivot=[0, 23.0, 2.25]),
        make_geo_cube_128([-6.5, 22.5, 2.0], [2.0, 5.0, 1.0], cwing_uvs, rotation=[-14, 20, -16], pivot=[-4.5, 22.5, 2.0]),
        make_geo_cube_128([4.5, 22.5, 2.0], [2.0, 5.0, 1.0], cwing_uvs, rotation=[-14, -20, 16], pivot=[4.5, 22.5, 2.0]),
        make_geo_cube_128([-1.5, 19.5, -3.25], [3.0, 2.5, 0.5], brooch_uvs),
        make_geo_cube_128([-4.25, 14.5, 2.5], [8.5, 8.5, 1.0], bcoat_u_uvs),
        make_geo_cube_128([-4.0, 8.0, 2.5], [8.0, 6.5, 1.0], bcoat_l_uvs),
        make_geo_cube_128([-4.5, 12.0, -2.5], [9.0, 3.0, 5.0], belt_uvs),
        make_geo_cube_128([-1.5, 12.0, -3.0], [3.0, 3.0, 0.5], buckle_uvs),
    ]

    # --- 3. LEGGING TORSO LAYER (oy=11.0 >= 11.0) ---
    lt_uvs = alloc_sym_caps_box(sheet, 17, 6, 9)
    shade_cloth(sheet, lt_uvs["up"], lining, ao_top=False, ao_bottom=False, seed=347)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, lt_uvs[f], robe, ao_top=True, ao_bottom=False, seed=349, velvet=velv)
        if tier >= 2:
            draw_trim_h(sheet, lt_uvs[f], 5, gold if tier == 3 else trim)
    copy_rect_hflip(sheet, lt_uvs["east"], lt_uvs["west"])
    leg_torso_cubes = [
        make_geo_cube_128([-4.25, 11.0, -2.25], [8.5, 3.0, 4.5], lt_uvs),
    ]

    # --- 4. ARMS: slate/indigo sleeves + refined single silver zigzag band + layered cuffs ---
    sl_uvs = alloc_sym_caps_box(sheet, 9, 24, 10)
    shade_cloth(sheet, sl_uvs["up"], robe, mode="mantle", ao_top=False, ao_bottom=False, seed=353, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, sl_uvs[f], robe, mode="sleeve", seed=359, velvet=velv)
        draw_trim_h(sheet, sl_uvs[f], 21, gold if tier == 3 else trim)
        if tier >= 2:
            # Refined single mid-sleeve zigzag embroidery (no busy barber-pole stripes!)
            draw_zigzag_h(sheet, sl_uvs[f], 11, trim, 1, sl_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, sl_uvs["east"], sl_uvs["west"])

    cuff_uvs = alloc_sym_caps_box(sheet, 10, 8, 11)
    shade_cloth(sheet, cuff_uvs["up"], lining, ao_top=False, ao_bottom=False, seed=367)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, cuff_uvs[f], lining, mode="sleeve", seed=373, velvet=velv)
        draw_trim_h(sheet, cuff_uvs[f], 0, trim)
        draw_trim_h(sheet, cuff_uvs[f], 7, gold if tier == 3 else trim)
        if tier == 3:
            draw_zigzag_h(sheet, cuff_uvs[f], 3, gold, 1, cuff_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, cuff_uvs["east"], cuff_uvs["west"])

    # Angular storm shoulder cuff/mantle pad (inner X = +-5.0 -> 0.50u clearance from head X=+-4.5!)
    scap_uvs = alloc_sym_caps_box(sheet, 8, 7, 11)
    shade_cloth(sheet, scap_uvs["up"], lining, mode="mantle", seed=379, velvet=velv)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, scap_uvs[f], lining, mode="mantle", seed=383, velvet=velv)
        draw_trim_h(sheet, scap_uvs[f], 6, gold if tier == 3 else trim)
        if tier >= 2:
            draw_zigzag_h(sheet, scap_uvs[f], 3, trim, 1, scap_uvs[f][2] - 1, amp=1, period=4)
    copy_rect_hflip(sheet, scap_uvs["east"], scap_uvs["west"])

    rarm_cubes = [
        make_geo_cube_128([-8.5, 12.0, -2.5], [4.5, 12.0, 5.0], sl_uvs),
        make_geo_cube_128([-9.0, 12.5, -2.75], [5.0, 4.0, 5.5], cuff_uvs),
        make_geo_cube_128([-9.25, 21.0, -2.75], [4.25, 3.5, 5.5], scap_uvs),
    ]
    larm_cubes = [
        make_geo_cube_128([4.0, 12.0, -2.5], [4.5, 12.0, 5.0], sl_uvs),
        make_geo_cube_128([4.0, 12.5, -2.75], [5.0, 4.0, 5.5], cuff_uvs),
        make_geo_cube_128([5.0, 21.0, -2.75], [4.25, 3.5, 5.5], scap_uvs),
    ]

    # --- 5. LEGS: lower robe panels (Y_max = 12.0 STRICTLY!) ---
    leg_r_uvs = alloc_sym_caps_box(sheet, 9, 18, 10)
    shade_cloth(sheet, leg_r_uvs["up"], lining, ao_top=False, ao_bottom=False, seed=389)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, leg_r_uvs[f], robe, mode="vertical", seed=397, velvet=velv)
        draw_trim_h(sheet, leg_r_uvs[f], 16, gold if tier == 3 else trim)
        if tier >= 2:
            draw_zigzag_h(sheet, leg_r_uvs[f], 13, trim, 0, leg_r_uvs[f][2], amp=1, period=4)
    sheet.vline(leg_r_uvs["north"], 8, lining[4], 0, 17)
    sheet.vline(leg_r_uvs["south"], 0, lining[4], 0, 17)
    copy_rect_hflip(sheet, leg_r_uvs["east"], leg_r_uvs["west"])

    leg_l_n = sheet.alloc_rect(9, 18)
    leg_l_s = sheet.alloc_rect(9, 18)
    copy_rect_hflip(sheet, leg_r_uvs["north"], leg_l_n)
    copy_rect_hflip(sheet, leg_r_uvs["south"], leg_l_s)
    leg_l_uvs = {
        "up": leg_r_uvs["up"], "down": leg_r_uvs["down"],
        "north": leg_l_n, "south": leg_l_s,
        "east": leg_r_uvs["east"], "west": leg_r_uvs["west"],
    }

    # Outer-biased sleek robe sash panels (Y_max = 12.0)
    tab_r_uvs = alloc_sym_caps_box(sheet, 6, 16, 1, share_back=True)
    shade_cloth(sheet, tab_r_uvs["north"], sash, mode="vertical", seed=401, velvet=velv)
    draw_trim_v(sheet, tab_r_uvs["north"], 0, gold if tier == 3 else trim, 0, 15)
    sheet.vline(tab_r_uvs["north"], 5, trim[1 if tier >= 2 else 3], 0, 15)
    draw_trim_h(sheet, tab_r_uvs["north"], 14, gold if tier == 3 else trim)
    if tier >= 2:
        draw_zigzag_h(sheet, tab_r_uvs["north"], 8, trim, 1, 5, amp=1, period=4)
    sheet.fill_face(tab_r_uvs["up"], sash[2])
    sheet.fill_face(tab_r_uvs["east"], trim[2])
    copy_rect_hflip(sheet, tab_r_uvs["east"], tab_r_uvs["west"])

    tab_l_n = sheet.alloc_rect(6, 16)
    copy_rect_hflip(sheet, tab_r_uvs["north"], tab_l_n)
    tab_l_uvs = {
        "up": tab_r_uvs["up"], "down": tab_r_uvs["down"],
        "north": tab_l_n, "south": tab_l_n,
        "east": tab_r_uvs["east"], "west": tab_r_uvs["west"],
    }

    rleg_cubes = [
        make_geo_cube_128([-4.5, 3.0, -2.5], [4.5, 9.0, 5.0], leg_r_uvs),
        make_geo_cube_128([-4.5, 4.0, -3.0], [3.0, 8.0, 0.5], tab_r_uvs),
    ]
    lleg_cubes = [
        make_geo_cube_128([0.0, 3.0, -2.5], [4.5, 9.0, 5.0], leg_l_uvs),
        make_geo_cube_128([1.5, 4.0, -3.0], [3.0, 8.0, 0.5], tab_l_uvs),
    ]

    # --- 6. BOOTS: cuffed dark-slate storm boots + silver shin clasps (Y_max <= 12.0!) ---
    boot_uvs = alloc_sym_caps_box(sheet, 9, 12, 10)
    shade_cloth(sheet, boot_uvs["up"], boots, ao_top=False, ao_bottom=False, seed=409)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, boot_uvs[f], boots, ao_top=False, ao_bottom=True, seed=419)
        draw_trim_h(sheet, boot_uvs[f], 11, trim)
    copy_rect_hflip(sheet, boot_uvs["east"], boot_uvs["west"])

    bcuff_uvs = alloc_sym_caps_box(sheet, 9, 4, 11)
    shade_cloth(sheet, bcuff_uvs["up"], lining, ao_top=False, ao_bottom=False, seed=421)
    for f in ("north", "south", "east"):
        shade_cloth(sheet, bcuff_uvs[f], lining, ao_top=False, ao_bottom=False, seed=431)
        draw_trim_h(sheet, bcuff_uvs[f], 0, gold if tier == 3 else trim)
        if tier >= 2:
            draw_trim_h(sheet, bcuff_uvs[f], 3, trim)
    copy_rect_hflip(sheet, bcuff_uvs["east"], bcuff_uvs["west"])

    shin_uvs = alloc_sym_caps_box(sheet, 5, 8, 1, share_back=True)
    shade_metal(sheet, shin_uvs["north"], gold if tier == 3 else trim, rivets=False, seed=433)
    sheet.fill_rect(shin_uvs["north"], 1, 2, 4, 6, boots[2])
    if tier >= 2:
        sheet.set_px(shin_uvs["north"], 2, 3, accent)
        sheet.set_px(shin_uvs["north"], 2, 4, trim[0])
    sheet.fill_face(shin_uvs["up"], trim[0])
    sheet.fill_face(shin_uvs["east"], trim[3])
    copy_rect_hflip(sheet, shin_uvs["east"], shin_uvs["west"])

    rboot_cubes = [
        make_geo_cube_128([-4.5, 0.0, -2.5], [4.5, 6.0, 5.0], boot_uvs),
        make_geo_cube_128([-4.75, 4.5, -2.75], [4.75, 2.0, 5.5], bcuff_uvs),
        make_geo_cube_128([-3.0, 0.5, -3.0], [2.5, 4.0, 0.5], shin_uvs),
    ]
    lboot_cubes = [
        make_geo_cube_128([0.0, 0.0, -2.5], [4.5, 6.0, 5.0], boot_uvs),
        make_geo_cube_128([0.0, 4.5, -2.75], [4.75, 2.0, 5.5], bcuff_uvs),
        make_geo_cube_128([0.5, 0.5, -3.0], [2.5, 4.0, 0.5], shin_uvs),
    ]

    bones = make_standard_armor_bones(
        head_cubes, body_cubes, leg_torso_cubes,
        rarm_cubes, larm_cubes, rleg_cubes, lleg_cubes, rboot_cubes, lboot_cubes,
    )
    return bones, sheet


# ---------------------------------------------------------------------------
# 16x16 ITEM ICONS (crisp dark outline, matching each tier's exact palette)
# ---------------------------------------------------------------------------
def _put_sym(im: Image.Image, x: int, y: int, col):
    pset(im, x, y, col)
    pset(im, 15 - x, y, col)


def make_pyromancer_icons(tier: int):
    pal = PYRO_PALETTES[tier]
    robe = pal["robe"]
    charc = pal["charcoal"]
    leather = pal["leather"]
    trim = pal["trim"]
    bmetal = pal["boot_metal"]
    accent = pal["accent"]

    def draw_helm(im: Image.Image):
        # Classic pointed mage hood with open face void
        for y in range(2, 13):
            if y == 2:
                xs = (7,)
            elif y == 3:
                xs = (5, 6, 7)
            elif y == 4:
                xs = (4, 5, 6, 7)
            elif y <= 6:
                xs = (3, 4, 5, 6, 7)
            else:
                xs = (2, 3, 4, 5, 6, 7)
            for x in xs:
                if y >= 7 and x >= 5:
                    continue  # open face cutout
                if y == 6 and x >= 6:
                    continue
                if x == xs[0]:
                    col = trim[0 if tier == 3 else 1] if (tier >= 2 and y >= 4) else robe[1]
                elif (y >= 6 and x == 4) or (y == 5 and x == 5):
                    col = trim[0] if tier >= 2 else robe[0]
                elif y >= 10:
                    col = robe[4]
                else:
                    col = robe[2]
                _put_sym(im, x, y, col)
        # Hood peak & mantle base tip
        _put_sym(im, 7, 3, trim[0] if tier >= 2 else robe[0])
        for x in range(2, 8):
            _put_sym(im, x, 13, trim[1 if tier >= 2 else 3])
        if tier == 3:
            _put_sym(im, 4, 12, accent)
            _put_sym(im, 7, 2, trim[0])

    def draw_chest(im: Image.Image):
        # Robe torso + shoulder capelet + wide clasped belt
        for y in range(2, 14):
            if y <= 4:
                x0 = 2
            elif y <= 9:
                x0 = 2 if y <= 7 else 4
            else:
                x0 = 4
            for x in range(x0, 8):
                if y == 2 and x >= 6:
                    col = charc[4]
                elif y in (3, 4, 5) and x >= 7:
                    col = charc[3]
                elif y == 5 and x <= 5:
                    col = trim[1 if tier >= 2 else 3]
                elif y in (10, 11):
                    col = leather[2 if y == 10 else 3]
                elif y == 13:
                    col = trim[1 if tier >= 2 else 3]
                elif x == 2 and y <= 7:
                    col = robe[1]
                elif y == 7 and x <= 3:
                    col = leather[2]
                else:
                    col = robe[2 if y < 9 else 3]
                _put_sym(im, x, y, col)
        # Mantle clasp & belt buckle
        pset(im, 7, 5, trim[0] if tier >= 2 else trim[2])
        pset(im, 8, 5, accent if tier == 3 else (trim[1] if tier >= 2 else trim[3]))
        pset(im, 7, 10, trim[0])
        pset(im, 8, 10, accent if tier == 3 else trim[1])
        pset(im, 7, 11, trim[2])
        pset(im, 8, 11, trim[3])
        if tier == 3:
            _put_sym(im, 5, 12, accent)
            _put_sym(im, 6, 4, trim[0])

    def draw_legs(im: Image.Image):
        # Split mage lower robe skirt with front tabard
        for y in range(2, 5):
            for x in range(4, 8):
                _put_sym(im, x, y, leather[2] if y == 2 else leather[3])
        pset(im, 7, 2, trim[0])
        pset(im, 8, 2, trim[1])
        for y in range(5, 14):
            for x in range(3, 8):
                if y >= 10 and x == 7:
                    continue  # subtle center robe slit
                if y == 13:
                    col = trim[1 if tier >= 2 else 3]
                elif y == 12 and tier == 3 and x % 2 == 1:
                    col = accent
                elif x == 6:
                    col = trim[1 if tier >= 2 else 3]
                elif x == 3:
                    col = robe[4]
                else:
                    col = robe[2 if y < 10 else 3]
                _put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(5, 13):
            for x in range(3, 6):
                if y in (5, 6):
                    col = bmetal[1 if y == 5 else 2]
                    if tier >= 2 and y == 5:
                        col = trim[0 if tier == 3 else 1]
                elif y >= 11:
                    col = bmetal[2 if y == 11 else 3]
                else:
                    col = leather[2 if x == 4 else 3]
                _put_sym(im, x, y, col)
        for x in range(2, 6):
            _put_sym(im, x, 11, bmetal[1 if tier >= 2 else 2])
            _put_sym(im, x, 12, bmetal[4])
        if tier == 3:
            _put_sym(im, 3, 10, trim[1])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"pyromancer_t{tier}")


def make_electromancer_icons(tier: int):
    pal = ELECTRO_PALETTES[tier]
    robe = pal["robe"]
    lining = pal["lining"]
    sash = pal["sash"]
    trim = pal["trim"]
    gold = pal["gold"]
    boots = pal["boots"]
    accent = pal["accent"]

    def draw_helm(im: Image.Image):
        for y in range(2, 13):
            if y == 2:
                xs = (7,)
            elif y == 3:
                xs = (5, 6, 7)
            elif y == 4:
                xs = (4, 5, 6, 7)
            elif y <= 6:
                xs = (3, 4, 5, 6, 7)
            else:
                xs = (2, 3, 4, 5, 6, 7)
            for x in xs:
                if y >= 7 and x >= 5:
                    continue
                if y == 6 and x >= 6:
                    continue
                if y >= 7 and x == 4:
                    col = gold[0] if tier == 3 else (trim[0] if tier == 2 else trim[2])
                elif y == 6 and x == 5:
                    col = gold[0] if tier == 3 else trim[0]
                elif x == xs[0]:
                    col = trim[1 if tier >= 2 else 3]
                else:
                    col = robe[2 if y < 10 else 3]
                _put_sym(im, x, y, col)
        # Flared collar tips at bottom of icon
        _put_sym(im, 2, 12, gold[1] if tier == 3 else trim[1])
        _put_sym(im, 3, 13, gold[0] if tier == 3 else trim[1])
        _put_sym(im, 7, 3, gold[0] if tier == 3 else trim[0])
        if tier == 3:
            _put_sym(im, 7, 2, gold[0])

    def draw_chest(im: Image.Image):
        # Robe with flared high collar wings & diagonal sash
        for y in range(2, 14):
            if y == 2:
                x0 = 4
            elif y <= 7:
                x0 = 2
            else:
                x0 = 4
            for x in range(x0, 8):
                if y == 2:
                    col = gold[0] if tier == 3 else trim[1]
                elif y == 3 and x <= 5:
                    col = lining[2]
                elif y == 3 and x >= 6:
                    col = lining[4]
                elif y in (10, 11):
                    col = sash[1 if y == 10 else 2]
                elif y == 13:
                    col = gold[1] if tier == 3 else trim[1]
                elif x == 2 and y in (5, 6):
                    col = trim[0 if tier >= 2 else 2]
                else:
                    col = robe[2 if y < 9 else 3]
                _put_sym(im, x, y, col)
        # Diagonal sash across chest
        for i in range(6):
            pset(im, 10 - i, 4 + i, sash[0 if tier >= 2 else 1])
            if 9 - i >= 4:
                pset(im, 9 - i, 4 + i, trim[0] if (tier >= 2 and i % 2 == 0) else sash[2])
        # Silver/gold brooch & belt clasp
        pset(im, 7, 5, trim[0])
        pset(im, 8, 5, accent if tier >= 2 else trim[1])
        pset(im, 7, 10, gold[0] if tier == 3 else trim[0])
        pset(im, 8, 10, accent if tier >= 2 else trim[1])
        pset(im, 7, 11, gold[2] if tier == 3 else trim[2])
        pset(im, 8, 11, gold[2] if tier == 3 else trim[2])

    def draw_legs(im: Image.Image):
        for y in range(2, 5):
            for x in range(4, 8):
                _put_sym(im, x, y, sash[1] if y == 2 else sash[2])
        pset(im, 7, 2, gold[0] if tier == 3 else trim[0])
        pset(im, 8, 2, gold[1] if tier == 3 else trim[1])
        for y in range(5, 14):
            for x in range(3, 8):
                if y >= 10 and x == 7:
                    continue
                if y == 13:
                    col = gold[1] if tier == 3 else trim[1]
                elif x == 4 and tier >= 2:
                    col = trim[0] if y % 2 == 1 else sash[1]
                elif x == 3:
                    col = lining[3]
                else:
                    col = robe[2 if y < 10 else 3]
                _put_sym(im, x, y, col)

    def draw_boots(im: Image.Image):
        for y in range(5, 13):
            for x in range(3, 6):
                if y == 5:
                    col = gold[0] if tier == 3 else trim[0]
                elif y == 6:
                    col = lining[2]
                elif y in (9, 10) and x == 4:
                    col = trim[0] if tier >= 2 else trim[2]
                elif y >= 11:
                    col = boots[3]
                else:
                    col = boots[2 if x == 4 else 3]
                _put_sym(im, x, y, col)
        for x in range(2, 6):
            _put_sym(im, x, 11, boots[2])
            _put_sym(im, x, 12, trim[2] if x == 2 else boots[4])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"electromancer_t{tier}")


# ---------------------------------------------------------------------------
# PREVIEW-ONLY MANNEQUIN HEAD (verifies open 8x8 face window alignment!)
# ---------------------------------------------------------------------------
def _make_preview_mannequin_head(tex_128: Image.Image):
    """Creates a temporary preview-only player head cube inside the hood (never exported!)."""
    im = tex_128.copy()
    px = im.load()
    # Paint a tiny 8x8 skin/face patch at unused corner? Better: put mannequin head in its own tiny overlay atlas
    m_tex = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    m_px = m_tex.load()
    skin = (204, 162, 132, 255)
    skin_d = (182, 138, 108, 255)
    hair = (72, 48, 34, 255)
    eye_w = (238, 240, 244, 255)
    eye_c = (68, 92, 132, 255)
    mouth = (146, 98, 78, 255)
    # 16x16 face at (0, 0)
    for ry in range(16):
        for rx in range(16):
            if ry < 4:
                col = hair
            elif ry < 6 and (rx < 2 or rx >= 14):
                col = hair
            elif 8 <= ry <= 9 and 2 <= rx <= 5:
                col = eye_w if rx < 4 else eye_c
            elif 8 <= ry <= 9 and 10 <= rx <= 13:
                col = eye_c if rx < 12 else eye_w
            elif 12 <= ry <= 13 and 6 <= rx <= 9:
                col = mouth
            elif 10 <= ry <= 11 and 7 <= rx <= 8:
                col = skin_d
            else:
                col = skin
            m_px[rx, ry] = col
    # Plain hair/skin side patch at (16, 0)
    for ry in range(16):
        for rx in range(16, 32):
            m_px[rx, ry] = hair if ry < 6 else skin_d
    uv = {
        "north": {"uv": [0, 0], "uv_size": [16, 16]},
        "south": {"uv": [16, 0], "uv_size": [16, 16]},
        "east": {"uv": [16, 0], "uv_size": [16, 16]},
        "west": {"uv": [16, 0], "uv_size": [16, 16]},
        "up": {"uv": [16, 0], "uv_size": [16, 16]},
        "down": {"uv": [16, 0], "uv_size": [16, 16]},
    }
    head_bone = [{"name": "previewHead", "pivot": [0, 24, 0], "cubes": [{"origin": [-4, 24, -4], "size": [8, 8, 8], "uv": uv}]}]
    return head_bone, m_tex


def _composite_preview_with_head(bones, tex_128, blank_em, yaw, pitch, out_w=240, out_h=400):
    """Depth-correct preview combining armor + temporary 8x8 MC player head (never exported!)."""
    # Place preview-only 16x16 face patch in bottom-right unused region (108..128, 108..128)
    comb = tex_128.copy()
    px = comb.load()
    skin = (204, 162, 132, 255)
    skin_d = (182, 138, 108, 255)
    hair = (72, 48, 34, 255)
    eye_w = (242, 244, 248, 255)
    eye_c = (64, 96, 142, 255)
    mouth = (140, 92, 72, 255)
    # 16x16 front face at (112, 112)
    for ry in range(16):
        for rx in range(16):
            if ry < 4:
                col = hair
            elif ry < 6 and (rx < 2 or rx >= 14):
                col = hair
            elif 8 <= ry <= 9 and 2 <= rx <= 5:
                col = eye_w if rx < 4 else eye_c
            elif 8 <= ry <= 9 and 10 <= rx <= 13:
                col = eye_c if rx < 12 else eye_w
            elif 12 <= ry <= 13 and 6 <= rx <= 9:
                col = mouth
            elif 10 <= ry <= 11 and 7 <= rx <= 8:
                col = skin_d
            else:
                col = skin
            px[112 + rx, 112 + ry] = col
    # 4x4 side/hair patch at (108, 124)
    for ry in range(4):
        for rx in range(4):
            px[108 + rx, 124 + ry] = hair
    uv = {
        "north": {"uv": [112, 112], "uv_size": [16, 16]},
        "south": {"uv": [108, 124], "uv_size": [4, 4]},
        "east": {"uv": [108, 124], "uv_size": [4, 4]},
        "west": {"uv": [108, 124], "uv_size": [4, 4]},
        "up": {"uv": [108, 124], "uv_size": [4, 4]},
        "down": {"uv": [108, 124], "uv_size": [4, 4]},
    }
    head_bone = [{"name": "previewHead", "pivot": [0, 24, 0], "cubes": [{"origin": [-4, 24, -4], "size": [8, 8, 8], "uv": uv}]}]
    return render_model_preview(bones + head_bone, comb, blank_em, yaw, pitch, out_w=out_w, out_h=out_h)


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    for d in (geo_dir, tex_dir, bb_dir):
        d.mkdir(parents=True, exist_ok=True)

    blank_em = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    preview_rows = []

    line_specs = [
        ("pyromancer", "PYROMANCER", build_pyromancer_model, make_pyromancer_icons, 4.5, 5.0),
        ("electromancer", "ELECTROMANCER", build_electromancer_model, make_electromancer_icons, 4.5, 5.0),
    ]

    for line_id, label_prefix, builder_fn, icon_fn, head_max_x, shoulder_min_x in line_specs:
        geo_ref = None
        bones_ref = None
        for tier in (1, 2, 3):
            name = f"{line_id}_t{tier}"
            bones, sheet = builder_fn(tier)
            geo = to_geckolib_json(bones)
            stats = validate_strict_guardrails(geo, name, head_max_x=head_max_x, pauldron_min_abs_x=shoulder_min_x)
            blocky, same_frac = is_2x_blocky(sheet.base)
            assert not blocky, f"{name} texture looks 2x blocky ({same_frac:.3f})"

            if geo_ref is None:
                geo_ref = geo
                bones_ref = bones
                with open(geo_dir / f"{line_id}.geo.json", "w", encoding="utf-8") as f:
                    json.dump(geo, f, indent=2)
                with open(bb_dir / f"{line_id}.bbmodel", "w", encoding="utf-8") as f:
                    json.dump(to_bbmodel_json(line_id, bones, sheet.base), f, indent=2)
            else:
                assert geo == geo_ref, f"{name}: shared geometry/UV mismatch with {line_id}_t1!"

            sheet.base.save(tex_dir / f"{name}.png")
            icons = icon_fn(tier)
            for slot, ic in zip(("helmet", "chestplate", "leggings", "boots"), icons):
                write_icon_and_model(name, slot, ic)

            # Confirm NO _e.png written
            assert not (tex_dir / f"{name}_e.png").exists(), f"Unexpected emissive file {name}_e.png!"

            print(
                f"OK {name:18s} | cubes={stats['cubes']} | "
                f"density=[{stats['min_density']:.2f}, {stats['max_density']:.2f}] px/u | "
                f"atlas={sheet.used_rows()}/128 ({sheet.usage_pct():.1f}%) | "
                f"leg_ymax={stats['leg_ymax']} | s_clr={stats['shoulder_clearance']}u | "
                f"2x_blocky={blocky} (same2x2={same_frac:.2%})"
            )
            preview_rows.append((f"{label_prefix} T{tier} (shared geo)", bones_ref, sheet.base, icons))

    # Render multi-angle preview PNG (6 rows: pyro T1-3 + electro T1-3)
    row_h = 446
    canvas = Image.new("RGBA", (1300, 36 + row_h * len(preview_rows)), (24, 26, 32, 255))
    draw = ImageDraw.Draw(canvas)

    for idx, (label, bones, tex, icons) in enumerate(preview_rows):
        y0 = 20 + idx * row_h
        draw.rectangle([16, y0, 1284, y0 + row_h - 14], fill=(32, 35, 43, 255), outline=(58, 63, 76, 255))
        draw.text(
            (30, y0 + 10),
            f"{label}  -  Front (w/ 8x8 head check) / Side / Back / 16x16 Icons / 128x128 Atlas",
            fill=(224, 212, 180, 255),
        )

        for c_idx, (yaw, pitch, cap) in enumerate([(180, -5, "FRONT"), (90, -5, "SIDE"), (0, -5, "BACK")]):
            r_img = _composite_preview_with_head(bones, tex, blank_em, yaw, pitch, out_w=246, out_h=396)
            px = 28 + c_idx * 256
            py = y0 + 24
            canvas.alpha_composite(r_img, (px, py))
            draw.text((px + 102, py + 394), cap, fill=(160, 168, 184, 255))

        # 4 enlarged 16x16 icons (2x2 grid at 64x64)
        ic_x0 = 816
        ic_y0 = y0 + 122
        draw.text((ic_x0 + 26, ic_y0 - 20), "ICONS (4x)", fill=(168, 176, 192, 255))
        for i_idx, ic in enumerate(icons):
            gx = ic_x0 + (i_idx % 2) * 80
            gy = ic_y0 + (i_idx // 2) * 80
            draw.rectangle([gx - 4, gy - 4, gx + 68, gy + 68], fill=(44, 48, 58, 255), outline=(72, 78, 92, 255))
            canvas.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (gx, gy))

        # 128x128 atlas thumbnail (232x232)
        ax, ay = 1020, y0 + 102
        draw.rectangle([ax - 2, ay - 2, ax + 234, ay + 234], fill=(16, 18, 22, 255), outline=(72, 78, 92, 255))
        canvas.alpha_composite(tex.resize((232, 232), Image.Resampling.NEAREST), (ax, ay))
        draw.text((ax + 70, ay - 20), "128x128 ATLAS", fill=(168, 176, 192, 255))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH)
    print(f"Saved preview -> {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
