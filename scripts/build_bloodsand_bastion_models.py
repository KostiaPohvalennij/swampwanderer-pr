#!/usr/bin/env python3
"""Generate Stage 1 assets for Bloodsand Bastion (bloodsand_bastion) — Heavy Two-Handed Gladiator Trident:
  - src/main/resources/assets/swampwanderer/textures/item/bloodsand_bastion.png  (64x64 HD RGBA)
  - src/main/resources/assets/swampwanderer/models/item/bloodsand_bastion.json   (Minecraft 3D item model)
  - bbmodels/bloodsand_bastion.bbmodel                                           (Blockbench 5.0 project)
  - <artifact_dir>/bloodsand_bastion_preview.png                                 (Multi-angle textured 3D render)

Pure Python + Pillow (no numpy).
"""

import base64
import json
import math
import random
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "item"
MODEL_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "models" / "item"
BBMODEL_DIR = ROOT / "bbmodels"
ARTIFACT_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46")
PREVIEW_PATH = ARTIFACT_DIR / "bloodsand_bastion_preview.png"

ALLOWED_ANGLES = {-45, -22.5, 0, 22.5, 45}
TEX_SIZE = 64

# Calibrated for vertical +Y 3D voxel polearm & Epic Fight spear pose (compensated for 0.85x geometry normalization)
DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {"rotation": [10, 0, 0], "translation": [0, -1.5, 1.0], "scale": [1.06, 1.06, 1.06]},
    "thirdperson_lefthand": {"rotation": [10, 0, 0], "translation": [0, -1.5, 1.0], "scale": [1.06, 1.06, 1.06]},
    "firstperson_righthand": {"rotation": [20, 15, 0], "translation": [1.2, 1.8, -1.0], "scale": [1.00, 1.00, 1.00]},
    "firstperson_lefthand": {"rotation": [20, 15, 0], "translation": [1.2, 1.8, -1.0], "scale": [1.00, 1.00, 1.00]},
    "gui": {"rotation": [0, 0, -45], "translation": [0.0, -0.3, 0], "scale": [0.43, 0.43, 0.43]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3.0, 0], "scale": [0.45, 0.45, 0.45]},
    "fixed": {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.52, 0.52, 0.52]},
}


def clamp(v, lo, hi):
    return lo if v < lo else (hi if v > hi else v)


def lerp(a, b, t):
    return a + (b - a) * t


def lerp_rgb(c1, c2, t):
    t = clamp(t, 0.0, 1.0)
    return (
        int(round(lerp(c1[0], c2[0], t))),
        int(round(lerp(c1[1], c2[1], t))),
        int(round(lerp(c1[2], c2[2], t))),
        255,
    )


def jitter(rgb, delta, rng):
    d = rng.randint(-delta, delta)
    return (
        clamp(rgb[0] + d, 0, 255),
        clamp(rgb[1] + d, 0, 255),
        clamp(rgb[2] + d, 0, 255),
        255,
    )


def hex_rgb(h: str):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def px_uv(u1, v1, u2, v2):
    """Convert 64x64 pixel coordinates to Minecraft [0, 16] UV coordinates (1 px = 0.25 UV)."""
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


# ── Atlas Regions (64x64 RGBA, strictly non-overlapping) ──
UV_SPEAR_BODY = px_uv(0, 0, 12, 32)       # Central spear face (wide forged iron)
UV_SPEAR_RIDGE = px_uv(12, 0, 16, 32)     # Raised central ridge (bright steel bevel)
UV_SPEAR_EDGE = px_uv(16, 0, 20, 32)      # Blade side bevels & cutting edge

UV_PRONG_FACE = px_uv(20, 0, 30, 32)      # Outer prongs heavy dark iron face
UV_PRONG_SIDE = px_uv(30, 0, 36, 32)      # Outer prongs beveled edge & hooks

UV_BRONZE_PLATE = px_uv(36, 0, 52, 12)    # Parry-bar & clamp bronze with rivets
UV_BRONZE_BAND = px_uv(52, 0, 64, 12)     # Shaft banding rings & caps
UV_BRONZE_RIVET = px_uv(36, 12, 48, 20)   # Protruding rivet studs & trim
UV_BRONZE_DARK = px_uv(48, 12, 64, 20)    # Recessed antique bronze sides/undersides

UV_RIBBON_COLLAR = px_uv(36, 20, 50, 28)  # Heavily wrapped crimson cloth collar
UV_RIBBON_TAIL = px_uv(50, 20, 64, 36)    # Fluttering tattered gladiator ribbon
UV_RIBBON_DARK = px_uv(36, 28, 50, 36)    # Fold shadows / back layer cloth

UV_WOOD_SHAFT = px_uv(0, 32, 12, 64)      # Dark weathered hardwood shaft (vertical grain)
UV_WOOD_END = px_uv(12, 32, 20, 40)       # End-grain wood cap
UV_WOOD_DARK = px_uv(12, 40, 20, 64)      # Recessed hardwood shadow grain

UV_LEATHER_GRIP = px_uv(20, 32, 36, 64)   # Two-handed diagonal leather-bound grip

UV_POMMEL_CORE = px_uv(36, 36, 52, 52)    # Dark iron mace counterweight body
UV_POMMEL_TRIM = px_uv(52, 36, 64, 52)    # Antique bronze ribs & flange
UV_POMMEL_SPIKE = px_uv(36, 52, 52, 64)   # Blunt forged iron counterweight spike
UV_POMMEL_STUD = px_uv(52, 52, 64, 64)    # Heavy mace studs (iron/bronze)


def generate_texture() -> Image.Image:
    """Create crisp 64x64 pixel-art atlas strictly matching Bloodsand Bastion palette (NO foliage)."""
    rng = random.Random(713)
    img = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    px = img.load()

    # Palette from spec + concept sheet
    iron_hi = hex_rgb("#BDC3C7")
    iron_mid = hex_rgb("#7F8C8D")
    iron_low = hex_rgb("#616A6B")
    iron_dark = hex_rgb("#4D5656")
    prong_light = hex_rgb("#616A6B")
    prong_mid = hex_rgb("#4A5157")
    prong_dark = hex_rgb("#343A40")
    prong_deep = hex_rgb("#24292E")

    bronze_hi = hex_rgb("#E59866")
    bronze_bright = hex_rgb("#CFA048")
    bronze_mid = hex_rgb("#B98735")
    bronze_shade = hex_rgb("#956B24")
    bronze_dark = hex_rgb("#8A601E")
    bronze_deep = hex_rgb("#5A3E12")

    crim_hi = hex_rgb("#C70039")
    crim_mid = hex_rgb("#A60C36")
    crim_dark = hex_rgb("#7A0A31")
    crim_deep = hex_rgb("#4A041E")

    wood_hi = hex_rgb("#54362E")
    wood_mid = hex_rgb("#3E2723")
    wood_dark = hex_rgb("#2D1A12")
    wood_deep = hex_rgb("#22140D")

    leather_hi = hex_rgb("#7A5344")
    leather_mid = hex_rgb("#5D4037")
    leather_dark = hex_rgb("#3E2723")
    leather_seam = hex_rgb("#261510")

    def draw_rivet(x, y, hi=bronze_hi, mid=bronze_mid, dark=bronze_deep):
        if 0 <= x < 64 and 0 <= y < 64:
            px[x, y] = (*hi, 255)
        if 0 <= x + 1 < 64 and 0 <= y < 64:
            px[x + 1, y] = (*mid, 255)
        if 0 <= x < 64 and 0 <= y + 1 < 64:
            px[x, y + 1] = (*mid, 255)
        if 0 <= x + 1 < 64 and 0 <= y + 1 < 64:
            px[x + 1, y + 1] = (*dark, 255)

    # 1) Central Spear Body (u: 0..12, v: 0..32)
    for v in range(32):
        for u in range(12):
            dist = abs(u - 5.5) / 5.5  # 0 at center, 1 at outer cutting edge
            if dist > 0.80:
                col = lerp_rgb(iron_mid, iron_hi, 0.85)
            elif dist > 0.45:
                col = lerp_rgb(iron_low, iron_mid, (dist - 0.45) / 0.35)
            else:
                col = lerp_rgb(iron_dark, iron_low, dist / 0.45)
            # Battle scratches across blade
            if (v in (7, 8) and 2 <= u <= 9) or (v == 17 and 1 <= u <= 7) or (v == 24 and 4 <= u <= 10):
                if (u + v) % 3 == 0:
                    col = lerp_rgb(col, iron_hi, 0.45)
            # Forged dark border at base
            if v >= 29:
                col = lerp_rgb(col, prong_deep, 0.45)
            if v in (0, 1):
                col = lerp_rgb(col, iron_hi, 0.40)
            px[u, v] = jitter(col, 4, rng)

    # 2) Central Spear Ridge (u: 12..16, v: 0..32)
    for v in range(32):
        for u in range(12, 16):
            lu = u - 12
            if lu == 0:
                col = lerp_rgb(iron_hi, (235, 240, 243), 0.35)
            elif lu == 1:
                col = (*iron_hi, 255)
            elif lu == 2:
                col = (*iron_mid, 255)
            else:
                col = (*iron_dark, 255)
            if v in (10, 21) and lu in (1, 2):
                col = lerp_rgb(col, iron_dark, 0.45)
            if v < 4:
                col = lerp_rgb(col, (238, 244, 248), 0.35)
            px[u, v] = jitter(col, 3, rng)

    # 3) Central Spear Side Edge (u: 16..20, v: 0..32)
    for v in range(32):
        for u in range(16, 20):
            lu = u - 16
            t = lu / 3.0
            col = lerp_rgb(iron_dark, iron_hi, abs(t - 0.5) * 1.8)
            px[u, v] = jitter(col, 3, rng)

    # 4) Outer Prongs Heavy Dark Iron Face (u: 20..30, v: 0..32)
    for v in range(32):
        for u in range(20, 30):
            lu = u - 20
            if lu in (0, 9):
                col = (*prong_light, 255) if lu == 0 else (*prong_deep, 255)
            elif lu in (1, 8):
                col = lerp_rgb(prong_mid, iron_mid, 0.25) if lu == 1 else (*prong_dark, 255)
            else:
                # Chiseled dark steel interior
                t = (lu - 2) / 5.0
                col = lerp_rgb(prong_mid, prong_dark, t)
            if (lu == 4 and v % 8 == 3):
                # Rivet notch highlight
                col = (*prong_light, 255)
            elif (lu == 5 and v % 8 == 4):
                col = (*prong_deep, 255)
            # Subtle horizontal battle wear
            if v in (6, 15, 23) and 2 <= lu <= 7 and (u + v) % 2 == 0:
                col = lerp_rgb(col, iron_mid, 0.30)
            px[u, v] = jitter(col, 4, rng)

    # 5) Outer Prongs Side & Hook Bevel (u: 30..36, v: 0..32)
    for v in range(32):
        for u in range(30, 36):
            lu = u - 30
            if lu == 0:
                col = (*iron_mid, 255)
            elif lu in (1, 2):
                col = (*prong_light, 255)
            elif lu in (3, 4):
                col = (*prong_mid, 255)
            else:
                col = (*prong_deep, 255)
            px[u, v] = jitter(col, 3, rng)

    # 6) Antique Bronze Bar Plate (u: 36..52, v: 0..12) — clean beveled horizontal bar without inner seam dots
    for v in range(12):
        for u in range(36, 52):
            lu, lv = u - 36, v
            border = (lu in (0, 15) or lv in (0, 11))
            inner_hi = (lv == 1 and 1 <= lu <= 14) or (lu == 1 and 1 <= lv <= 10)
            inner_sh = (lv == 10 and 1 <= lu <= 14) or (lu == 14 and 1 <= lv <= 10)
            if border:
                col = (*bronze_deep, 255)
            elif inner_hi:
                col = lerp_rgb(bronze_bright, bronze_hi, 0.40)
            elif inner_sh:
                col = (*bronze_dark, 255)
            else:
                t = (lv * 0.85 + lu * 0.25) / 14.0
                col = lerp_rgb(bronze_bright, bronze_shade, t)
            px[u, v] = jitter(col, 3, rng)

    # 7) Bronze Banding Rings & Caps (u: 52..64, v: 0..12)
    for v in range(12):
        for u in range(52, 64):
            lu = u - 52
            if v in (0, 11):
                col = (*bronze_deep, 255)
            elif v in (1, 2):
                col = lerp_rgb(bronze_bright, bronze_hi, 0.40)
            elif v in (9, 10):
                col = (*bronze_dark, 255)
            else:
                t = lu / 11.0
                col = lerp_rgb(bronze_bright, bronze_mid, t)
            if lu in (0, 11):
                col = lerp_rgb(col, bronze_deep, 0.50)
            px[u, v] = jitter(col, 3, rng)
    draw_rivet(54, 5)
    draw_rivet(59, 5)

    # 8) Bronze Rivet Studs (u: 36..48, v: 12..20)
    for v in range(12, 20):
        for u in range(36, 48):
            lu, lv = u - 36, v - 12
            if lu in (0, 11) or lv in (0, 7):
                col = (*bronze_deep, 255)
            elif lu <= 3 and lv <= 2:
                col = (*bronze_hi, 255)
            elif lu >= 8 or lv >= 5:
                col = (*bronze_dark, 255)
            else:
                col = (*bronze_mid, 255)
            px[u, v] = jitter(col, 2, rng)

    # 9) Recessed Dark Bronze (u: 48..64, v: 12..20)
    for v in range(12, 20):
        for u in range(48, 64):
            lu, lv = u - 48, v - 12
            if lu in (0, 15) or lv in (0, 7):
                col = (*bronze_deep, 255)
            else:
                col = lerp_rgb(bronze_mid, bronze_dark, (lu + lv) / 22.0)
            px[u, v] = jitter(col, 3, rng)

    # 10) Crimson Cloth Collar (u: 36..50, v: 20..28) — diagonal wrapped bands
    for v in range(20, 28):
        for u in range(36, 50):
            lu, lv = u - 36, v - 20
            band = (lv + lu // 4) % 3
            if band == 0:
                col = lerp_rgb(crim_mid, crim_hi, 0.35 if lv < 4 else 0.1)
            elif band == 1:
                col = (*crim_dark, 255)
            else:
                col = (*crim_deep, 255)
            px[u, v] = jitter(col, 4, rng)

    # 11) Crimson Tattered Ribbon Tail (u: 50..64, v: 20..36)
    for v in range(20, 36):
        for u in range(50, 64):
            lu, lv = u - 50, v - 20
            wave = math.sin(lv * 0.55 + lu * 0.35)
            if lu in (0, 13):
                col = (*crim_deep, 255)
            elif wave > 0.35:
                col = lerp_rgb(crim_mid, crim_hi, 0.35)
            elif wave > -0.25:
                col = (*crim_mid, 255)
            else:
                col = (*crim_dark, 255)
            # Frayed weave wear at bottom edge
            if lv >= 13 and (lu + lv) % 2 == 0:
                col = lerp_rgb(col, crim_deep, 0.60)
            px[u, v] = jitter(col, 4, rng)

    # 12) Dark Crimson Fold Shadow (u: 36..50, v: 28..36)
    for v in range(28, 36):
        for u in range(36, 50):
            lu, lv = u - 36, v - 28
            col = lerp_rgb(crim_dark, crim_deep, ((lu * 2 + lv) % 5) / 5.0)
            px[u, v] = jitter(col, 3, rng)

    # 13) Dark Weathered Hardwood Shaft (u: 0..12, v: 32..64) — STRICTLY NO green/vines
    for v in range(32, 64):
        for u in range(12):
            grain = math.sin(u * 1.4 + math.sin(v * 0.28) * 1.6)
            if u in (0, 11):
                col = (*wood_deep, 255)
            elif grain > 0.45:
                col = (*wood_hi, 255)
            elif grain > -0.15:
                col = (*wood_mid, 255)
            else:
                col = (*wood_dark, 255)
            # Occasional dark bark knots / scuffs
            if (u == 4 and v in (39, 40, 52)) or (u == 8 and v in (46, 57, 58)):
                col = (*wood_deep, 255)
            px[u, v] = jitter(col, 3, rng)

    # 14) Wood End Grain (u: 12..20, v: 32..40)
    for v in range(32, 40):
        for u in range(12, 20):
            d = math.hypot(u - 15.5, v - 35.5)
            col = wood_mid if int(d) % 2 == 0 else wood_dark
            px[u, v] = jitter((*col, 255), 3, rng)

    # 15) Wood Dark Shadow Grain (u: 12..20, v: 40..64)
    for v in range(40, 64):
        for u in range(12, 20):
            col = wood_dark if (u + (v // 3)) % 2 == 0 else wood_deep
            px[u, v] = jitter((*col, 255), 2, rng)

    # 16) Two-Handed Leather-Bound Grip (u: 20..36, v: 32..64) — diagonal criss-cross wraps
    for v in range(32, 64):
        for u in range(20, 36):
            lu, lv = u - 20, v - 32
            diag = (lu + lv) % 6
            diag2 = (lu - lv) % 12
            if diag == 0:
                col = (*leather_seam, 255)
            elif diag == 1:
                col = (*leather_hi, 255)
            elif diag in (2, 3, 4):
                col = (*leather_mid, 255)
            else:
                col = (*leather_dark, 255)
            # Secondary overlapping strap shadow for rich wrapped leather look
            if diag2 == 0 and diag != 0:
                col = lerp_rgb(col, leather_seam, 0.50)
            if lu in (0, 15):
                col = lerp_rgb(col, leather_seam, 0.35)
            px[u, v] = jitter(col, 3, rng)

    # 17) Pommel Iron Core (u: 36..52, v: 36..52)
    for v in range(36, 52):
        for u in range(36, 52):
            lu, lv = u - 36, v - 36
            border = lu in (0, 15) or lv in (0, 15)
            if border:
                col = (*prong_deep, 255)
            elif lu <= 2 or lv <= 2:
                col = (*iron_mid, 255)
            elif lu >= 13 or lv >= 13:
                col = (*prong_deep, 255)
            else:
                col = lerp_rgb(prong_light, prong_dark, (lu + lv) / 28.0)
            px[u, v] = jitter(col, 4, rng)
    # Recessed iron rivet dots
    draw_rivet(42, 42, hi=iron_hi, mid=iron_mid, dark=prong_deep)

    # 18) Pommel Bronze Trim (u: 52..64, v: 36..52)
    for v in range(36, 52):
        for u in range(52, 64):
            lu, lv = u - 52, v - 36
            if lu in (0, 11) or lv in (0, 15):
                col = (*bronze_deep, 255)
            elif lu <= 2 or lv <= 2:
                col = (*bronze_hi, 255)
            else:
                col = lerp_rgb(bronze_bright, bronze_dark, (lu + lv) / 26.0)
            px[u, v] = jitter(col, 3, rng)

    # 19) Pommel Counterweight Spike (u: 36..52, v: 52..64)
    for v in range(52, 64):
        for u in range(36, 52):
            lu, lv = u - 36, v - 52
            if lu <= 3:
                col = (*iron_hi, 255)
            elif lu <= 7:
                col = (*prong_light, 255)
            elif lu <= 11:
                col = (*prong_mid, 255)
            else:
                col = (*prong_deep, 255)
            if lv == 11:
                col = lerp_rgb(col, prong_deep, 0.55)
            px[u, v] = jitter(col, 3, rng)

    # 20) Pommel Stud (u: 52..64, v: 52..64)
    for v in range(52, 64):
        for u in range(52, 64):
            lu, lv = u - 52, v - 52
            if lu in (0, 11) or lv in (0, 11):
                col = (*bronze_deep, 255)
            elif lu <= 4 and lv <= 4:
                col = (*bronze_hi, 255)
            elif lu >= 7 or lv >= 7:
                col = (*bronze_dark, 255)
            else:
                col = (*bronze_bright, 255)
            px[u, v] = jitter(col, 2, rng)

    return img


class ModelBuilder:
    def __init__(self, name: str):
        self.name = name
        self.elements = []
        self.groups = {}

    def add_box(self, group: str, name: str, x1, y1, z1, x2, y2, z2,
                uv_front=None, uv_side=None, uv_cap=None, uv_all=None,
                rot_axis=None, rot_angle=0, rot_origin=None):
        """Add a cube element with Minecraft UV mapping."""
        if uv_all is not None:
            uf = us = uc = uv_all
        else:
            uf = uv_front if uv_front is not None else UV_BRONZE_PLATE
            us = uv_side if uv_side is not None else uf
            uc = uv_cap if uv_cap is not None else us

        elem = {
            "name": name,
            "from": [round(x1, 3), round(y1, 3), round(z1, 3)],
            "to": [round(x2, 3), round(y2, 3), round(z2, 3)],
            "faces": {
                "north": {"uv": uf, "texture": "#0"},
                "south": {"uv": uf, "texture": "#0"},
                "east": {"uv": us, "texture": "#0"},
                "west": {"uv": us, "texture": "#0"},
                "up": {"uv": uc, "texture": "#0"},
                "down": {"uv": uc, "texture": "#0"},
            },
        }
        if rot_axis and rot_angle != 0:
            origin = rot_origin if rot_origin is not None else [
                round((x1 + x2) / 2.0, 3),
                round((y1 + y2) / 2.0, 3),
                round((z1 + z2) / 2.0, 3),
            ]
            elem["rotation"] = {
                "angle": rot_angle,
                "axis": rot_axis,
                "origin": [round(origin[0], 3), round(origin[1], 3), round(origin[2], 3)],
            }
        idx = len(self.elements)
        self.elements.append(elem)
        self.groups.setdefault(group, []).append(idx)
        return elem


def sub_uv(base_uv, u_frac0, v_frac0, u_frac1, v_frac1):
    """Slice a sub-rectangle out of a [u1, v1, u2, v2] UV box."""
    u1, v1, u2, v2 = base_uv
    du, dv = u2 - u1, v2 - v1
    return [
        round(u1 + du * u_frac0, 4),
        round(v1 + dv * v_frac0, 4),
        round(u1 + du * u_frac1, 4),
        round(v1 + dv * v_frac1, 4),
    ]


def normalize_model(mb: ModelBuilder, scale: float = 0.85, src_mid_y: float = 4.475, dst_mid_y: float = 8.0):
    """Uniformly scale geometry to fit extended polearm strictly inside Minecraft [-16, 32] bounds."""
    def map_pt(pt):
        return [
            round(8.0 + (pt[0] - 8.0) * scale, 3),
            round(dst_mid_y + (pt[1] - src_mid_y) * scale, 3),
            round(8.0 + (pt[2] - 8.0) * scale, 3),
        ]

    for el in mb.elements:
        el["from"] = map_pt(el["from"])
        el["to"] = map_pt(el["to"])
        if "rotation" in el:
            el["rotation"]["origin"] = map_pt(el["rotation"]["origin"])


def build_model() -> ModelBuilder:
    """Build Bloodsand Bastion 3D voxel trident (unscaled y=-21.05..+30.00 -> normalized y=-13.70..+29.70)."""
    mb = ModelBuilder("bloodsand_bastion")

    # ── 1) HEAVY COUNTERWEIGHT MACE POMMEL (unscaled y = -21.05 .. -17.25) ──
    mb.add_box("mace_pommel", "pommel_top_collar",
               6.95, -17.80, 6.95, 9.05, -17.25, 9.05,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)
    mb.add_box("mace_pommel", "pommel_core_iron",
               6.65, -19.60, 6.65, 9.35, -17.80, 9.35,
               uv_front=UV_POMMEL_CORE, uv_side=UV_POMMEL_CORE, uv_cap=UV_POMMEL_TRIM)
    # Chamfered bronze vertical corner ribs
    for sx, sz, tag in [(-1, -1, "nw"), (1, -1, "ne"), (-1, 1, "sw"), (1, 1, "se")]:
        cx = 8.0 + sx * 1.15
        cz = 8.0 + sz * 1.15
        mb.add_box("mace_pommel", f"pommel_rib_{tag}",
                   cx - 0.35, -19.70, cz - 0.35, cx + 0.35, -17.70, cz + 0.35,
                   uv_all=UV_POMMEL_TRIM)
    # Bottom bronze collar
    mb.add_box("mace_pommel", "pommel_bot_collar",
               7.0, -20.00, 7.0, 9.0, -19.60, 9.0,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)
    # Four protruding heavy bronze studs around the mace block
    mb.add_box("mace_pommel", "pommel_stud_south", 7.45, -19.25, 9.30, 8.55, -18.15, 9.75, uv_all=UV_POMMEL_STUD)
    mb.add_box("mace_pommel", "pommel_stud_north", 7.45, -19.25, 6.25, 8.55, -18.15, 6.70, uv_all=UV_POMMEL_STUD)
    mb.add_box("mace_pommel", "pommel_stud_east",  9.30, -19.25, 7.45, 9.75, -18.15, 8.55, uv_all=UV_POMMEL_STUD)
    mb.add_box("mace_pommel", "pommel_stud_west",  6.25, -19.25, 7.45, 6.70, -18.15, 8.55, uv_all=UV_POMMEL_STUD)
    # Blunt heavy counterweight spike
    mb.add_box("mace_pommel", "pommel_spike_base", 7.25, -20.50, 7.25, 8.75, -20.00, 8.75, uv_all=UV_POMMEL_SPIKE)
    mb.add_box("mace_pommel", "pommel_spike_tip",  7.60, -21.05, 7.60, 8.40, -20.50, 8.40, uv_all=UV_POMMEL_SPIKE)

    # ── 2) SHAFT, BRONZE BANDING RINGS & TWO-HANDED LEATHER GRIP (+30% more: y = -17.25 .. 12.65) ──
    # Ring 1 (just above pommel)
    mb.add_box("shaft_and_grip", "shaft_ring_1",
               6.95, -17.25, 6.95, 9.05, -16.45, 9.05,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)
    # Lower wood shaft (between pommel and grip, length 8.45 vs 6.10)
    mb.add_box("shaft_and_grip", "shaft_lower_wood",
               7.25, -16.45, 7.25, 8.75, -8.00, 8.75,
               uv_front=sub_uv(UV_WOOD_SHAFT, 0, 0, 1, 0.95),
               uv_side=sub_uv(UV_WOOD_SHAFT, 0, 0.05, 1, 1.0),
               uv_cap=UV_WOOD_END)
    # Ring 2 (lower grip guard ring)
    mb.add_box("shaft_and_grip", "shaft_ring_2",
               6.90, -8.00, 6.90, 9.10, -7.20, 9.10,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)
    # Two-handed rugged leather grip (length 10.45 vs 7.80, strictly NO vines/foliage)
    mb.add_box("shaft_and_grip", "leather_grip_main",
               7.10, -7.20, 7.10, 8.90, 3.25, 8.90,
               uv_front=UV_LEATHER_GRIP, uv_side=UV_LEATHER_GRIP, uv_cap=UV_WOOD_END)
    # Subtle relief leather band wraps for silhouette texture
    for idx, gy in enumerate([-6.15, -4.40, -2.65, -0.90, 0.85, 2.35]):
        mb.add_box("shaft_and_grip", f"leather_wrap_{idx}",
                   7.03, gy, 7.03, 8.97, gy + 0.42, 8.97,
                   uv_all=sub_uv(UV_LEATHER_GRIP, 0.0, (0.08 * idx) % 0.70, 1.0, (0.08 * idx) % 0.70 + 0.25))
    # Ring 3 (upper grip boundary ring)
    mb.add_box("shaft_and_grip", "shaft_ring_3",
               6.90, 3.25, 6.90, 9.10, 4.05, 9.10,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)
    # Upper wood shaft (between grip and collar, length 7.85 vs 5.50)
    mb.add_box("shaft_and_grip", "shaft_upper_wood",
               7.25, 4.05, 7.25, 8.75, 11.90, 8.75,
               uv_front=sub_uv(UV_WOOD_SHAFT, 0, 0.05, 1, 0.95),
               uv_side=sub_uv(UV_WOOD_SHAFT, 0, 0, 1, 0.90),
               uv_cap=UV_WOOD_END)
    # Ring 4 (just below crimson cloth collar)
    mb.add_box("shaft_and_grip", "shaft_ring_4",
               6.90, 11.90, 6.90, 9.10, 12.65, 9.10,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_BAND, uv_cap=UV_BRONZE_DARK)

    # ── 3) CRIMSON COLLAR & CHAMPION'S RIBBONS (y = 7.95 .. 14.55) ──
    mb.add_box("crimson_ribbon", "collar_wrap_lower",
               6.85, 12.65, 6.85, 9.15, 13.45, 9.15,
               uv_front=UV_RIBBON_COLLAR, uv_side=UV_RIBBON_COLLAR, uv_cap=UV_RIBBON_DARK)
    mb.add_box("crimson_ribbon", "collar_wrap_upper",
               6.78, 13.45, 6.78, 9.22, 14.55, 9.22,
               uv_front=UV_RIBBON_COLLAR, uv_side=UV_RIBBON_COLLAR, uv_cap=UV_RIBBON_DARK)
    # Diagonal cinch fold on collar front/back
    mb.add_box("crimson_ribbon", "collar_knot_right",
               8.95, 12.85, 7.10, 9.65, 14.05, 8.90,
               uv_all=UV_RIBBON_TAIL)

    # Main fluttering crimson ribbon (continuous connected cloth sweeping down-right)
    mb.add_box("crimson_ribbon", "ribbon_main_top",
               9.15, 11.60, 7.72, 10.35, 13.95, 8.48,
               uv_all=sub_uv(UV_RIBBON_TAIL, 0.0, 0.0, 0.78, 0.48),
               rot_axis="z", rot_angle=22.5, rot_origin=[9.35, 13.80, 8.10])
    mb.add_box("crimson_ribbon", "ribbon_main_mid",
               9.92, 9.75, 7.76, 11.02, 12.20, 8.44,
               uv_all=sub_uv(UV_RIBBON_TAIL, 0.08, 0.35, 0.85, 0.82),
               rot_axis="z", rot_angle=22.5, rot_origin=[10.12, 12.05, 8.10])
    # Split tattered ends joined directly to bottom of main_mid
    mb.add_box("crimson_ribbon", "ribbon_main_tip_a",
               10.65, 8.20, 7.82, 11.30, 10.20, 8.38,
               uv_all=sub_uv(UV_RIBBON_TAIL, 0.0, 0.65, 0.55, 1.0),
               rot_axis="z", rot_angle=22.5, rot_origin=[10.85, 10.05, 8.10])
    mb.add_box("crimson_ribbon", "ribbon_main_tip_b",
               10.05, 7.95, 7.74, 10.65, 10.10, 8.26,
               uv_all=sub_uv(UV_RIBBON_DARK, 0.1, 0.3, 0.8, 1.0),
               rot_axis="z", rot_angle=22.5, rot_origin=[10.20, 9.95, 8.00])

    # Secondary shorter ribbon layer (behind main ribbon, continuous curve)
    mb.add_box("crimson_ribbon", "ribbon_back_top",
               9.10, 11.50, 7.20, 10.05, 13.70, 7.74,
               uv_all=sub_uv(UV_RIBBON_DARK, 0.0, 0.0, 0.85, 0.65),
               rot_axis="z", rot_angle=22.5, rot_origin=[9.28, 13.55, 7.47])
    mb.add_box("crimson_ribbon", "ribbon_back_tail",
               9.95, 9.65, 7.24, 10.68, 11.85, 7.72,
               uv_all=sub_uv(UV_RIBBON_TAIL, 0.25, 0.45, 0.95, 1.0),
               rot_axis="z", rot_angle=22.5, rot_origin=[10.10, 11.75, 7.48])

    # Small trailing ribbon strip on front side hugging shaft
    mb.add_box("crimson_ribbon", "ribbon_inner_strip",
               8.95, 10.10, 8.28, 9.70, 13.15, 8.76,
               uv_all=sub_uv(UV_RIBBON_TAIL, 0.15, 0.15, 0.72, 0.90),
               rot_axis="z", rot_angle=0)
    mb.add_box("crimson_ribbon", "ribbon_inner_tip",
               9.10, 8.85, 8.32, 9.65, 10.25, 8.72,
               uv_all=sub_uv(UV_RIBBON_DARK, 0.1, 0.4, 0.7, 1.0),
               rot_axis="z", rot_angle=22.5, rot_origin=[9.28, 10.15, 8.52])

    # ── 4) WIDE CHUNKY PARRY-BAR / CROSSGUARD (y = 14.20 .. 16.65) ──
    # Main horizontal bronze crossbar
    mb.add_box("parry_guard", "guard_crossbar",
               3.30, 14.80, 7.05, 12.70, 16.30, 8.95,
               uv_front=UV_BRONZE_PLATE, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_BAND)
    # Chunky square end caps
    for side, x0, x1 in [("left", 2.20, 3.55), ("right", 12.45, 13.80)]:
        mb.add_box("parry_guard", f"guard_cap_{side}",
                   x0, 14.50, 6.80, x1, 16.60, 9.20,
                   uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_RIVET, uv_cap=UV_BRONZE_PLATE)
        # End cap front/back protruding rivets
        rx = (x0 + x1) / 2.0
        mb.add_box("parry_guard", f"guard_cap_rivet_s_{side}",
                   rx - 0.30, 15.25, 9.15, rx + 0.30, 15.85, 9.52, uv_all=UV_BRONZE_RIVET)
        mb.add_box("parry_guard", f"guard_cap_rivet_n_{side}",
                   rx - 0.30, 15.25, 6.48, rx + 0.30, 15.85, 6.85, uv_all=UV_BRONZE_RIVET)
    # Outer end-face studs
    mb.add_box("parry_guard", "guard_end_stud_left",  1.90, 15.15, 7.55, 2.25, 15.95, 8.45, uv_all=UV_BRONZE_RIVET)
    mb.add_box("parry_guard", "guard_end_stud_right", 13.75, 15.15, 7.55, 14.10, 15.95, 8.45, uv_all=UV_BRONZE_RIVET)
    # Raised central collar junction block
    mb.add_box("parry_guard", "guard_center_block",
               6.50, 14.45, 6.72, 9.50, 16.65, 9.28,
               uv_front=UV_BRONZE_PLATE, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_BAND)
    # Rivet studs along the crossbar arms
    for side, rx in [("l1", 4.6), ("l2", 5.8), ("r1", 10.2), ("r2", 11.4)]:
        mb.add_box("parry_guard", f"guard_rivet_s_{side}",
                   rx - 0.28, 15.27, 8.92, rx + 0.28, 15.83, 9.28, uv_all=UV_BRONZE_RIVET)
        mb.add_box("parry_guard", f"guard_rivet_n_{side}",
                   rx - 0.28, 15.27, 6.72, rx + 0.28, 15.83, 7.08, uv_all=UV_BRONZE_RIVET)
    # Lower rim collar directly hugging crimson wrap
    mb.add_box("parry_guard", "guard_lower_lip",
               6.75, 14.20, 6.90, 9.25, 14.50, 9.10,
               uv_all=UV_BRONZE_DARK)

    # ── 5) BRONZE STRUCTURAL CLAMP BRACKET (y = 16.45 .. 19.55) ──
    # Open rectangular bronze frame clamping central prong base (matches concept window detail!)
    mb.add_box("bronze_clamp", "clamp_left_pillar",
               6.30, 16.45, 6.78, 7.05, 19.35, 9.22,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_RIVET)
    mb.add_box("bronze_clamp", "clamp_right_pillar",
               8.95, 16.45, 6.78, 9.70, 19.35, 9.22,
               uv_front=UV_BRONZE_BAND, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_RIVET)
    mb.add_box("bronze_clamp", "clamp_top_bar",
               6.40, 18.75, 6.82, 9.60, 19.55, 9.18,
               uv_front=UV_BRONZE_PLATE, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_BAND)
    # Steel/dark-iron recessed backplate inside the clamp window
    mb.add_box("bronze_clamp", "clamp_inner_core",
               7.00, 16.55, 7.18, 9.00, 18.85, 8.82,
               uv_front=UV_PRONG_FACE, uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)
    # Outer yoke brackets clamping the base arms of the side prongs
    for side, x0, x1 in [("left", 4.55, 6.35), ("right", 9.65, 11.45)]:
        mb.add_box("bronze_clamp", f"clamp_yoke_{side}",
                   x0, 16.55, 7.05, x1, 17.85, 8.95,
                   uv_front=UV_BRONZE_PLATE, uv_side=UV_BRONZE_DARK, uv_cap=UV_BRONZE_BAND)
    # Corner rivets on clamp pillars
    for side, rx in [("l", 6.67), ("r", 9.33)]:
        mb.add_box("bronze_clamp", f"clamp_rivet_s_{side}",
                   rx - 0.25, 17.65, 9.18, rx + 0.25, 18.15, 9.48, uv_all=UV_BRONZE_RIVET)
        mb.add_box("bronze_clamp", f"clamp_rivet_n_{side}",
                   rx - 0.25, 17.65, 6.52, rx + 0.25, 18.15, 6.82, uv_all=UV_BRONZE_RIVET)

    # ── 6) TRIDENT HEAD (y = 16.95 .. 30.00) ──
    # 6A) Broad central double-edged spear prong with raised central ridge
    mb.add_box("trident_head", "center_tang",
               6.95, 19.50, 7.30, 9.05, 20.70, 8.70,
               uv_front=UV_SPEAR_BODY, uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)
    mb.add_box("trident_head", "center_shoulder",
               6.38, 20.00, 7.38, 9.62, 21.45, 8.62,
               uv_front=sub_uv(UV_SPEAR_BODY, 0, 0.72, 1, 0.95),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)
    mb.add_box("trident_head", "center_blade_main",
               6.48, 21.45, 7.38, 9.52, 25.60, 8.62,
               uv_front=sub_uv(UV_SPEAR_BODY, 0, 0.25, 1, 0.75),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)
    mb.add_box("trident_head", "center_blade_taper1",
               6.85, 25.60, 7.44, 9.15, 27.25, 8.56,
               uv_front=sub_uv(UV_SPEAR_BODY, 0.08, 0.12, 0.92, 0.35),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)
    mb.add_box("trident_head", "center_blade_taper2",
               7.22, 27.25, 7.50, 8.78, 28.75, 8.50,
               uv_front=sub_uv(UV_SPEAR_BODY, 0.16, 0.04, 0.84, 0.22),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)
    mb.add_box("trident_head", "center_blade_tip",
               7.60, 28.75, 7.60, 8.40, 30.00, 8.40,
               uv_front=sub_uv(UV_SPEAR_BODY, 0.25, 0.0, 0.75, 0.12),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_EDGE)

    # Raised central spear ridge (runs front & back for bold 3D bevel)
    mb.add_box("trident_head", "center_ridge_main",
               7.56, 19.50, 7.06, 8.44, 26.45, 8.94,
               uv_front=UV_SPEAR_RIDGE, uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_RIDGE)
    mb.add_box("trident_head", "center_ridge_upper",
               7.70, 26.45, 7.24, 8.30, 28.60, 8.76,
               uv_front=sub_uv(UV_SPEAR_RIDGE, 0, 0.0, 1, 0.35),
               uv_side=UV_SPEAR_EDGE, uv_cap=UV_SPEAR_RIDGE)

    # 6B) Two brutally thick outward-curved outer prongs with heavy backward-facing hooked barbs
    for side, sgn in [("left", -1), ("right", 1)]:
        # Helper maps symmetric offset dx outward from center x=8.0
        def x_box(dx_in, dx_out):
            a = 8.0 + sgn * dx_in
            b = 8.0 + sgn * dx_out
            return (min(a, b), max(a, b))

        # Horizontal base root emerging out of the bronze clamp yoke
        x0, x1 = x_box(1.40, 3.85)
        mb.add_box("trident_head", f"prong_root_{side}",
                   x0, 16.95, 7.26, x1, 18.55, 8.74,
                   uv_front=sub_uv(UV_PRONG_FACE, 0, 0.70, 1, 1.0),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Beefy stepped elbow curving up solidly into outer prong shaft
        x0, x1 = x_box(2.90, 4.90)
        mb.add_box("trident_head", f"prong_elbow_low_{side}",
                   x0, 17.35, 7.26, x1, 19.20, 8.74,
                   uv_front=sub_uv(UV_PRONG_FACE, 0, 0.56, 1, 0.88),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)
        x0, x1 = x_box(3.45, 5.38)
        mb.add_box("trident_head", f"prong_elbow_mid_{side}",
                   x0, 18.45, 7.28, x1, 20.25, 8.72,
                   uv_front=sub_uv(UV_PRONG_FACE, 0, 0.44, 1, 0.75),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Heavy vertical outer prong shaft
        x0, x1 = x_box(3.68, 5.42)
        mb.add_box("trident_head", f"prong_shaft_{side}",
                   x0, 19.80, 7.30, x1, 24.95, 8.70,
                   uv_front=sub_uv(UV_PRONG_FACE, 0, 0.14, 1, 0.72),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Chunky backward-facing outer hooked barb (solidly joined shoulder -> downward barb)
        x0, x1 = x_box(5.10, 6.28)
        mb.add_box("trident_head", f"prong_hook_shoulder_{side}",
                   x0, 22.90, 7.36, x1, 24.65, 8.64,
                   uv_front=sub_uv(UV_PRONG_FACE, 0.08, 0.18, 0.96, 0.48),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)
        x0, x1 = x_box(5.45, 6.45)
        mb.add_box("trident_head", f"prong_hook_tip_{side}",
                   x0, 21.85, 7.42, x1, 23.35, 8.58,
                   uv_front=sub_uv(UV_PRONG_SIDE, 0, 0.2, 1, 0.65),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)
        # Small outer spike on hook base to echo forged tooth contour
        x0, x1 = x_box(5.65, 6.32)
        mb.add_box("trident_head", f"prong_hook_point_{side}",
                   x0, 21.25, 7.50, x1, 21.95, 8.50,
                   uv_front=UV_PRONG_SIDE, uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Small inner tooth jutting slightly toward central spear
        x0, x1 = x_box(3.05, 3.85)
        mb.add_box("trident_head", f"prong_inner_tooth_{side}",
                   x0, 23.85, 7.44, x1, 24.90, 8.56,
                   uv_front=UV_PRONG_SIDE, uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Upper outer prong taper stepping slightly inward toward stout spear tip
        x0, x1 = x_box(3.52, 5.05)
        mb.add_box("trident_head", f"prong_upper_{side}",
                   x0, 24.75, 7.36, x1, 26.15, 8.64,
                   uv_front=sub_uv(UV_PRONG_FACE, 0.08, 0.06, 0.92, 0.28),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)
        x0, x1 = x_box(3.50, 4.48)
        mb.add_box("trident_head", f"prong_tip_{side}",
                   x0, 26.15, 7.44, x1, 27.30, 8.56,
                   uv_front=sub_uv(UV_PRONG_SIDE, 0, 0.0, 1, 0.22),
                   uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

        # Raised central iron spine ridge on front/back of outer prong
        x0, x1 = x_box(4.28, 4.86)
        mb.add_box("trident_head", f"prong_ridge_{side}",
                   x0, 19.95, 7.16, x1, 24.25, 8.84,
                   uv_front=UV_PRONG_SIDE, uv_side=UV_PRONG_SIDE, uv_cap=UV_PRONG_SIDE)

    normalize_model(mb, scale=0.85, src_mid_y=4.475, dst_mid_y=8.0)
    return mb


def export_item_json(mb: ModelBuilder, out_path: Path):
    data = {
        "format_version": "1.21.1",
        "credit": "Bloodsand Bastion (64x64 HD) — swampwanderer",
        "texture_size": [TEX_SIZE, TEX_SIZE],
        "textures": {
            "0": "swampwanderer:item/bloodsand_bastion",
            "particle": "swampwanderer:item/bloodsand_bastion",
        },
        "elements": mb.elements,
        "display": DISPLAY_TRANSFORMS,
    }
    out_path.write_text(json.dumps(data, indent=2), encoding="utf-8")


def export_bbmodel(mb: ModelBuilder, tex_path: Path, out_path: Path):
    b64_png = "data:image/png;base64," + base64.b64encode(tex_path.read_bytes()).decode("ascii")
    bb_textures = [{
        "path": str(tex_path),
        "name": f"{mb.name}.png",
        "folder": "item",
        "namespace": "swampwanderer",
        "id": "0",
        "width": TEX_SIZE,
        "height": TEX_SIZE,
        "uv_width": TEX_SIZE,
        "uv_height": TEX_SIZE,
        "particle": True,
        "layers_enabled": False,
        "sync_to_project": "",
        "render_mode": "default",
        "render_sides": "auto",
        "frame_time": 1,
        "frame_order_type": "loop",
        "frame_order": "",
        "frame_interpolate": False,
        "visible": True,
        "internal": True,
        "saved": True,
        "uuid": str(uuid.uuid4()),
        "source": b64_png,
    }]

    bb_elements = []
    elem_uuids = []
    for elem in mb.elements:
        eu = str(uuid.uuid4())
        elem_uuids.append(eu)
        rot = [0, 0, 0]
        origin = [
            round((elem["from"][0] + elem["to"][0]) / 2.0, 3),
            round((elem["from"][1] + elem["to"][1]) / 2.0, 3),
            round((elem["from"][2] + elem["to"][2]) / 2.0, 3),
        ]
        if "rotation" in elem:
            axis = elem["rotation"]["axis"]
            ang = elem["rotation"]["angle"]
            origin = elem["rotation"]["origin"]
            rot[{"x": 0, "y": 1, "z": 2}[axis]] = ang

        bb_faces = {}
        for fn, fd in elem["faces"].items():
            # Minecraft [0, 16] UV -> Blockbench 64x64 pixel UV (* 4.0)
            bb_faces[fn] = {"uv": [round(c * 4.0, 2) for c in fd["uv"]], "texture": 0}

        bb_elements.append({
            "name": elem["name"],
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "light_emission": 0,
            "render_order": "default",
            "allow_mirror_modeling": True,
            "from": elem["from"],
            "to": elem["to"],
            "autouv": 0,
            "color": 0,
            "origin": origin,
            "rotation": rot,
            "faces": bb_faces,
            "type": "cube",
            "uuid": eu,
        })

    outliner = []
    for grp_name, indices in mb.groups.items():
        outliner.append({
            "name": grp_name,
            "origin": [8, 8, 8],
            "color": 0,
            "uuid": str(uuid.uuid4()),
            "export": True,
            "mirror_uv": False,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
            "children": [elem_uuids[i] for i in indices],
        })

    bb_data = {
        "meta": {
            "format_version": "5.0",
            "model_format": "java_block",
            "box_uv": False,
        },
        "name": mb.name,
        "model_identifier": f"swampwanderer:item/{mb.name}",
        "visible_box": [2, 3, 0],
        "variable_placeholders": "",
        "resolution": {"width": TEX_SIZE, "height": TEX_SIZE},
        "elements": bb_elements,
        "outliner": outliner,
        "textures": bb_textures,
        "display": DISPLAY_TRANSFORMS,
    }
    out_path.write_text(json.dumps(bb_data, indent=2), encoding="utf-8")


# ── Textured Orthographic Z-Buffered Software 3D Preview Renderer ──

def rotate_point(pt, origin, axis, angle_deg):
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    x, y, z = pt[0] - origin[0], pt[1] - origin[1], pt[2] - origin[2]
    if axis == "x":
        return (x + origin[0], y * c - z * s + origin[1], y * s + z * c + origin[2])
    elif axis == "y":
        return (x * c + z * s + origin[0], y + origin[1], -x * s + z * c + origin[2])
    return (x * c - y * s + origin[0], x * s + y * c + origin[1], z + origin[2])


def render_textured_view(canvas: Image.Image, zbuf, mb: ModelBuilder, tex: Image.Image,
                         cx_px: float, cy_px: float, center_y: float, scale: float,
                         yaw_deg: float, pitch_deg: float, roll_deg: float = 0.0,
                         clip_box=None):
    """Orthographic textured z-buffered quad rasterizer (pure Python + Pillow)."""
    w, h = canvas.size
    out_px = canvas.load()
    tpx = tex.load()
    tw, th = tex.size

    x0_clip, y0_clip, x1_clip, y1_clip = clip_box if clip_box else (0, 0, w - 1, h - 1)

    light_dir = (0.42, 0.56, 0.71)
    ll = math.sqrt(sum(c * c for c in light_dir))
    light_dir = tuple(c / ll for c in light_dir)

    yaw, pitch, roll = math.radians(yaw_deg), math.radians(pitch_deg), math.radians(roll_deg)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)
    cr, sr = math.cos(roll), math.sin(roll)

    def proj(p):
        x, y, z = p[0] - 8.0, p[1] - center_y, p[2] - 8.0
        # Yaw around Y
        rx = x * cy + z * sy
        rz = -x * sy + z * cy
        # Pitch around X
        ry = y * cp - rz * sp
        rz2 = y * sp + rz * cp
        # Roll around Z (screen)
        fx = rx * cr - ry * sr
        fy = rx * sr + ry * cr
        return (cx_px + fx * scale, cy_px - fy * scale, rz2)

    # Corner order matches (u0,v1), (u1,v1), (u1,v0), (u0,v0) -> top-down texture coords
    face_defs = [
        ("south", [(0,1,1), (1,1,1), (1,0,1), (0,0,1)], (0, 0, 1)),
        ("north", [(1,1,0), (0,1,0), (0,0,0), (1,0,0)], (0, 0, -1)),
        ("east",  [(1,1,1), (1,1,0), (1,0,0), (1,0,1)], (1, 0, 0)),
        ("west",  [(0,1,0), (0,1,1), (0,0,1), (0,0,0)], (-1, 0, 0)),
        ("up",    [(0,1,0), (1,1,0), (1,1,1), (0,1,1)], (0, 1, 0)),
        ("down",  [(0,0,1), (1,0,1), (1,0,0), (0,0,0)], (0, -1, 0)),
    ]

    def raster_tri(v0, v1, v2, uv0, uv1, uv2, shade):
        # Bounding box
        minx = max(x0_clip, int(math.floor(min(v0[0], v1[0], v2[0]))))
        maxx = min(x1_clip, int(math.ceil(max(v0[0], v1[0], v2[0]))))
        miny = max(y0_clip, int(math.floor(min(v0[1], v1[1], v2[1]))))
        maxy = min(y1_clip, int(math.ceil(max(v0[1], v1[1], v2[1]))))
        if minx > maxx or miny > maxy:
            return
        denom = (v1[1] - v2[1]) * (v0[0] - v2[0]) + (v2[0] - v1[0]) * (v0[1] - v2[1])
        if abs(denom) < 1e-6:
            return
        inv_d = 1.0 / denom
        for py in range(miny, maxy + 1):
            row_off = py * w
            for px_i in range(minx, maxx + 1):
                w0 = ((v1[1] - v2[1]) * (px_i - v2[0]) + (v2[0] - v1[0]) * (py - v2[1])) * inv_d
                w1 = ((v2[1] - v0[1]) * (px_i - v2[0]) + (v0[0] - v2[0]) * (py - v2[1])) * inv_d
                w2 = 1.0 - w0 - w1
                if w0 < -1e-4 or w1 < -1e-4 or w2 < -1e-4:
                    continue
                z = w0 * v0[2] + w1 * v1[2] + w2 * v2[2]
                idx = row_off + px_i
                if z <= zbuf[idx]:
                    continue
                u = w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]
                v = w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]
                tx = clamp(int(u * tw / 16.0), 0, tw - 1)
                ty = clamp(int(v * th / 16.0), 0, th - 1)
                r, g, b, a = tpx[tx, ty]
                if a < 128:
                    continue
                zbuf[idx] = z
                out_px[px_i, py] = (
                    clamp(int(r * shade), 0, 255),
                    clamp(int(g * shade), 0, 255),
                    clamp(int(b * shade), 0, 255),
                )

    for elem in mb.elements:
        f, t = elem["from"], elem["to"]
        corners = {
            (0,0,0): (f[0], f[1], f[2]), (1,0,0): (t[0], f[1], f[2]),
            (0,1,0): (f[0], t[1], f[2]), (1,1,0): (t[0], t[1], f[2]),
            (0,0,1): (f[0], f[1], t[2]), (1,0,1): (t[0], f[1], t[2]),
            (0,1,1): (f[0], t[1], t[2]), (1,1,1): (t[0], t[1], t[2]),
        }
        rot = elem.get("rotation")
        for fname, idxs, nrm in face_defs:
            fd = elem["faces"].get(fname)
            if not fd:
                continue
            pts = [corners[k] for k in idxs]
            nn = nrm
            if rot and rot["angle"] != 0:
                pts = [rotate_point(p, rot["origin"], rot["axis"], rot["angle"]) for p in pts]
                nn = rotate_point(nrm, (0, 0, 0), rot["axis"], rot["angle"])
            # Rotate normal into camera space for shading
            rx = nn[0] * cy + nn[2] * sy
            rz = -nn[0] * sy + nn[2] * cy
            ry = nn[1] * cp - rz * sp
            rz2 = nn[1] * sp + rz * cp
            if rz2 < -0.05:
                continue  # Backface cull
            fx = rx * cr - ry * sr
            fy = rx * sr + ry * cr
            dot = max(0.0, fx * light_dir[0] + fy * light_dir[1] + rz2 * light_dir[2])
            shade = 0.54 + 0.52 * dot
            ppts = [proj(p) for p in pts]
            u0, v0, u1, v1 = fd["uv"]
            uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            raster_tri(ppts[0], ppts[1], ppts[2], uvs[0], uvs[1], uvs[2], shade)
            raster_tri(ppts[0], ppts[2], ppts[3], uvs[0], uvs[2], uvs[3], shade)


def render_preview(mb: ModelBuilder, tex: Image.Image):
    w, h = 1280, 740
    canvas = Image.new("RGB", (w, h), (22, 29, 39))
    draw = ImageDraw.Draw(canvas)

    # Blueprint grid matching concept sheet vibe
    for gx in range(0, w, 32):
        draw.line([(gx, 0), (gx, h)], fill=(30, 40, 53))
    for gy in range(0, h, 32):
        draw.line([(0, gy), (w, gy)], fill=(30, 40, 53))

    # Panel dividers
    draw.rectangle([16, 48, 860, h - 16], outline=(62, 82, 108), width=2)
    draw.rectangle([876, 48, w - 16, 360], outline=(62, 82, 108), width=2)
    draw.rectangle([876, 376, 1072, h - 16], outline=(62, 82, 108), width=2)
    draw.rectangle([1084, 376, w - 16, h - 16], outline=(62, 82, 108), width=2)

    draw.text((22, 16), "BLOODSAND BASTION - HEAVY TWO-HANDED GLADIATOR TRIDENT (64x64 HD VOXEL MODEL)", fill=(238, 244, 250))
    draw.text((22, 32), "3/4 Diagonal Isometric (Concept Angle)             Front View              Side Profile", fill=(150, 175, 202))
    draw.text((886, 56), "CLOSE-UP: Head + Parry-Bar + Ribbon", fill=(235, 212, 145))
    draw.text((886, 384), "CLOSE-UP: Pommel", fill=(235, 212, 145))
    draw.text((1092, 384), "64x64 Atlas", fill=(160, 190, 215))

    zbuf = [-1e9] * (w * h)

    # 1) Hero 3/4 diagonal isometric view (matches concept sheet layout)
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=255, cy_px=395, center_y=8.0, scale=13.6,
                         yaw_deg=-26, pitch_deg=14, roll_deg=-36,
                         clip_box=(18, 50, 500, h - 18))

    # 2) Full Front View (vertical)
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=595, cy_px=396, center_y=8.0, scale=14.0,
                         yaw_deg=0, pitch_deg=0, roll_deg=0,
                         clip_box=(500, 50, 720, h - 18))

    # 3) Full Side Profile (verifies ridge, guard & ribbon depth)
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=780, cy_px=396, center_y=8.0, scale=14.0,
                         yaw_deg=90, pitch_deg=0, roll_deg=0,
                         clip_box=(720, 50, 858, h - 18))

    # 4) Close-up: Trident Head + Bronze Clamp + Riveted Parry-Bar + Crimson Ribbons
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=1065, cy_px=222, center_y=19.8, scale=16.5,
                         yaw_deg=-18, pitch_deg=8, roll_deg=0,
                         clip_box=(878, 74, w - 18, 358))

    # 5) Close-up: Heavy Counterweight Mace Pommel
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=974, cy_px=565, center_y=-11.3, scale=36.0,
                         yaw_deg=-28, pitch_deg=18, roll_deg=-18,
                         clip_box=(878, 404, 1070, h - 18))

    # 6) Upscaled 64x64 Texture Atlas swatch (nearest neighbor, crisp pixels)
    swatch = tex.resize((160, 160), Image.NEAREST)
    canvas.paste(swatch, (1094, 420), swatch)
    draw.rectangle([1093, 419, 1254, 580], outline=(95, 120, 150))
    draw.text((1094, 594), "64x64 RGBA", fill=(160, 185, 210))
    draw.text((1094, 612), "No vines / no foliage", fill=(195, 165, 140))

    # Mini GUI hotbar diagonal icon preview inside atlas panel
    draw.rectangle([1094, 636, 1170, 712], fill=(32, 38, 48), outline=(110, 130, 155))
    zbuf_gui = [-1e9] * (w * h)
    render_textured_view(canvas, zbuf_gui, mb, tex,
                         cx_px=1132, cy_px=674, center_y=8.0, scale=1.40,
                         yaw_deg=0, pitch_deg=0, roll_deg=-45,
                         clip_box=(1095, 637, 1169, 711))
    draw.text((1178, 666), "GUI Icon", fill=(180, 200, 220))
    draw.text((1178, 682), "rot -45°", fill=(140, 165, 190))

    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def self_check(tex_path: Path, model_path: Path, bb_path: Path):
    # Texture checks
    im = Image.open(tex_path)
    assert im.size == (TEX_SIZE, TEX_SIZE), f"Expected {(TEX_SIZE, TEX_SIZE)}, got {im.size}"
    assert im.mode == "RGBA", f"Expected RGBA, got {im.mode}"
    data = list(im.get_flattened_data())
    opaque = [p for p in data if p[3] > 0]
    assert len(opaque) > (TEX_SIZE * TEX_SIZE) // 2, "Texture atlas is mostly empty!"
    # Ensure strictly NO bright/saturated green foliage pixels snuck in
    greenish = [p for p in opaque if p[1] > p[0] + 25 and p[1] > p[2] + 25]
    assert not greenish, f"Unexpected green foliage pixels found: {len(greenish)}"

    # Model JSON checks (no UTF-8 BOM)
    raw = model_path.read_bytes()
    assert not raw.startswith(b"\xef\xbb\xbf"), f"UTF-8 BOM detected in {model_path}"
    mj = json.loads(raw.decode("utf-8"))
    assert mj["texture_size"] == [TEX_SIZE, TEX_SIZE]
    assert len(mj["elements"]) >= 30, f"Unexpectedly few elements: {len(mj['elements'])}"
    for el in mj["elements"]:
        for c in el["from"] + el["to"]:
            assert -16.0 <= c <= 32.0, f"Out-of-bounds coord {c} in {el['name']}"
        for i in range(3):
            assert el["from"][i] <= el["to"][i], f"Inverted box in {el['name']}"
        if "rotation" in el:
            assert el["rotation"]["angle"] in ALLOWED_ANGLES, f"Bad angle in {el['name']}: {el['rotation']}"
        for fn, fd in el["faces"].items():
            for uvc in fd["uv"]:
                assert 0.0 <= uvc <= 16.0, f"UV out of [0,16] in {el['name']}.{fn}: {fd['uv']}"

    # Blockbench .bbmodel checks (no UTF-8 BOM)
    bb_raw = bb_path.read_bytes()
    assert not bb_raw.startswith(b"\xef\xbb\xbf"), f"UTF-8 BOM detected in {bb_path}"
    bb = json.loads(bb_raw.decode("utf-8"))
    assert bb["meta"]["format_version"] == "5.0"
    assert bb["resolution"] == {"width": TEX_SIZE, "height": TEX_SIZE}
    assert len(bb["elements"]) == len(mj["elements"])
    assert len(bb["textures"]) == 1 and bb["textures"][0]["source"].startswith("data:image/png;base64,")

    print(f"Elements: {len(mj['elements'])}, Groups: {len(bb['outliner'])}, Opaque pixels: {len(opaque)}/{TEX_SIZE*TEX_SIZE}")
    print("ALL SELF-CHECKS PASSED.")


def main():
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    tex = generate_texture()
    tex_path = TEX_DIR / "bloodsand_bastion.png"
    tex.save(tex_path, "PNG")

    mb = build_model()
    model_path = MODEL_DIR / "bloodsand_bastion.json"
    export_item_json(mb, model_path)

    bb_path = BBMODEL_DIR / "bloodsand_bastion.bbmodel"
    export_bbmodel(mb, tex_path, bb_path)

    self_check(tex_path, model_path, bb_path)
    render_preview(mb, tex)

    print(f"WROTE: {tex_path}")
    print(f"WROTE: {model_path}")
    print(f"WROTE: {bb_path}")


if __name__ == "__main__":
    main()
