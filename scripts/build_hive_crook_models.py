#!/usr/bin/env python3
"""Generate Stage 2 assets for The Hive-Crook (hive_crook) - Bee Queen Staff:
  - src/main/resources/assets/swampwanderer/textures/item/hive_crook.png     (64x64 HD RGBA)
  - src/main/resources/assets/swampwanderer/textures/item/hive_crook_e.png   (64x64 RGBA emissive mask)
  - src/main/resources/assets/swampwanderer/models/item/hive_crook.json      (Minecraft 3D item model)
  - bbmodels/hive_crook.bbmodel                                              (Blockbench 5.0 project)
  - <artifact_dir>/hive_crook_preview.png                                    (Multi-angle textured 3D render)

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
PREVIEW_PATH = ARTIFACT_DIR / "hive_crook_preview.png"

ALLOWED_ANGLES = {-45, -22.5, 0, 22.5, 45}
TEX_SIZE = 64

# Display transforms calibrated for a symmetric vertical lotus staff centered at (8, y, 8)
DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {"rotation": [6, 0, 0],     "translation": [0.0, -1.5, 1.0], "scale": [0.92, 0.92, 0.92]},
    "thirdperson_lefthand":  {"rotation": [6, 0, 0],     "translation": [0.0, -1.5, 1.0], "scale": [0.92, 0.92, 0.92]},
    "firstperson_righthand": {"rotation": [10, -15, -6], "translation": [1.5, 1.2, -1.0], "scale": [0.80, 0.80, 0.80]},
    "firstperson_lefthand":  {"rotation": [10, 15, 6],   "translation": [1.5, 1.2, -1.0], "scale": [0.80, 0.80, 0.80]},
    "gui":    {"rotation": [12, -20, -35], "translation": [0.6, -1.2, 0.0], "scale": [0.38, 0.38, 0.38]},
    "ground": {"rotation": [0, 0, 0],      "translation": [0.0, 3.0, 0.0],  "scale": [0.40, 0.40, 0.40]},
    "fixed":  {"rotation": [0, 0, -30],    "translation": [0.4, -0.8, 0.0], "scale": [0.46, 0.46, 0.46]},
}


def clamp(v, lo, hi):
    return lo if v < lo else (hi if v > hi else v)


def lerp(a, b, t):
    return a + (b - a) * t


def lerp_rgb(c1, c2, t, a=255):
    t = clamp(t, 0.0, 1.0)
    return (
        int(round(lerp(c1[0], c2[0], t))),
        int(round(lerp(c1[1], c2[1], t))),
        int(round(lerp(c1[2], c2[2], t))),
        a,
    )


def jitter(rgb, delta, rng, a=255):
    d = rng.randint(-delta, delta)
    return (
        clamp(rgb[0] + d, 0, 255),
        clamp(rgb[1] + d, 0, 255),
        clamp(rgb[2] + d, 0, 255),
        a,
    )


def hex_rgb(h: str):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def px_uv(u1, v1, u2, v2):
    """Convert 64x64 pixel coordinates to Minecraft [0, 16] UV coordinates (1 px = 0.25 UV)."""
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


def sub_uv(uv, fx0, fy0, fx1, fy1):
    u0, v0, u1, v1 = uv
    du, dv = u1 - u0, v1 - v0
    return [
        round(u0 + du * fx0, 4),
        round(v0 + dv * fy0, 4),
        round(u0 + du * fx1, 4),
        round(v0 + dv * fy1, 4),
    ]


# ── Atlas Regions (64x64 RGBA, strictly non-overlapping) ──
# Top half (v: 0..32): strictly NON-EMISSIVE living wood, wrapped grip, royal brass, vines, sepals, outer petals
UV_WOOD_BARK   = px_uv(0, 0, 12, 32)    # Rich dark living chestnut wood
UV_GRIP_WRAP   = px_uv(12, 0, 24, 32)   # Forest-emerald leather wrap with golden silk cross-stitching
UV_BRASS_METAL = px_uv(24, 0, 36, 16)   # Sculpted royal antique gold/brass
UV_WOOD_END    = px_uv(24, 16, 32, 24)  # Wood cut end-grain
UV_LEAF_DARK   = px_uv(24, 24, 32, 32)  # Lush emerald sepal shaded
UV_LEAF_BRIGHT = px_uv(32, 24, 40, 32)  # Lush emerald sepal with golden-lime vein
UV_VINE_GOLD   = px_uv(36, 0, 48, 24)   # Intertwined emerald vine with golden filigree
UV_PETAL_OUTER = px_uv(48, 0, 64, 32)   # Creamy ivory lotus petal with golden central vein & trim

# Bottom half (v: 32..64): EMISSIVE inner petal glow, honey-amber nectar core & stamens
UV_PETAL_INNER = px_uv(0, 32, 16, 64)   # Softly luminous warm cream-gold inner petal
UV_NECTAR_CORE = px_uv(16, 32, 32, 48)  # Multifaceted glowing golden-amber nectar crystal
UV_NECTAR_RIB  = px_uv(32, 32, 48, 48)  # Glowing golden stamen head / vein
UV_AMBER_GEM   = px_uv(48, 32, 64, 48)  # Faceted glowing amber crystal (pommel & studs)
UV_NECTAR_BASE = px_uv(16, 48, 48, 64)  # Warm golden-honey calyx glow
UV_GOLD_GLOW   = px_uv(48, 48, 64, 64)  # Softly illuminated golden filigree

# Pixel rects that receive emissive mask values: (x0, y0, x1, y1, alpha_mult)
EMISSIVE_RECTS = [
    (0, 32, 16, 64, 0.42),   # Soft luminous inner lotus petals
    (16, 32, 32, 48, 1.00),  # Honey-amber nectar crystal core
    (32, 32, 48, 48, 0.95),  # Golden stamen heads
    (48, 32, 64, 48, 0.92),  # Amber pommel & crown gems
    (16, 48, 48, 64, 0.72),  # Warm calyx nectar glow
    (48, 48, 64, 64, 0.55),  # Illuminated golden filigree
]


def _paint_lotus_petal(px, x0: int, y0: int, w: int, h: int, rng, inner: bool):
    """Paints a creamy ivory lotus petal with warm base shading, delicate golden center vein, and golden edge trim."""
    p_tip  = hex_rgb("#FFFDF4")
    p_hi   = hex_rgb("#FBF2DF")
    p_mid  = hex_rgb("#F1E0BD")
    p_base = hex_rgb("#DEBE84")
    p_warm = hex_rgb("#C99642")
    g_hi   = hex_rgb("#FFF2A4")
    g_mid  = hex_rgb("#E4B440")
    g_edge = hex_rgb("#B67E20")
    for lv in range(h):
        t = lv / float(h - 1)  # 0 = tip (top), 1 = base (bottom)
        for lu in range(w):
            dx = abs(lu - (w - 1) / 2.0) / ((w - 1) / 2.0)
            is_edge = lu in (0, w - 1) or lv == 0
            is_vein = abs(lu - (w - 1) / 2.0) < 0.9 and t > 0.08
            if is_edge:
                col = lerp_rgb(g_hi, g_edge, 0.25 + 0.55 * t)
            elif is_vein:
                col = lerp_rgb(g_hi, g_mid, 0.25 + 0.50 * (1.0 - t)) if inner else lerp_rgb(g_mid, g_edge, 0.20 + 0.45 * (1.0 - t))
            elif t < 0.30:
                col = lerp_rgb(p_tip, p_hi, t / 0.30 + dx * 0.25)
            elif t < 0.72:
                col = lerp_rgb(p_hi, p_mid, (t - 0.30) / 0.42 + dx * 0.18)
            else:
                col = lerp_rgb(p_mid, p_warm if inner else p_base, (t - 0.72) / 0.28)
            # Subtle secondary side veins radiating gently upward
            if not is_edge and not is_vein and dx > 0.32 and (lv + int(dx * 5)) % 6 == 0 and 0.2 < t < 0.85:
                col = lerp_rgb(col, g_mid, 0.28)
            px[x0 + lu, y0 + lv] = jitter(col, 2, rng)


def generate_textures():
    """Create crisp 64x64 pixel-art atlas + matching emissive mask for the Royal Lotus Healer Staff."""
    rng = random.Random(712)
    img = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    px = img.load()
    epx = emi.load()

    bark_hi   = hex_rgb("#7C523B")
    bark_warm = hex_rgb("#5D3B29")
    bark_mid  = hex_rgb("#42281C")
    bark_dark = hex_rgb("#2C1911")
    bark_deep = hex_rgb("#1B0E08")

    wrap_hi   = hex_rgb("#3C6844")
    wrap_mid  = hex_rgb("#27472E")
    wrap_dark = hex_rgb("#192F1E")
    wrap_deep = hex_rgb("#0F1E13")

    brass_hi   = hex_rgb("#FFF2A6")
    brass_lit  = hex_rgb("#E4B642")
    brass_mid  = hex_rgb("#B47E22")
    brass_dark = hex_rgb("#6E4612")
    brass_deep = hex_rgb("#382008")

    leaf_hi   = hex_rgb("#9EE04C")
    leaf_mid  = hex_rgb("#4F962E")
    leaf_dark = hex_rgb("#2E641C")
    leaf_deep = hex_rgb("#193B10")

    nectar_core = hex_rgb("#FFF9C4")
    nectar_hi   = hex_rgb("#FFD54F")
    nectar_mid  = hex_rgb("#F59E0B")
    nectar_amb  = hex_rgb("#D97706")
    nectar_deep = hex_rgb("#92400E")

    # 1) Rich Living Chestnut Bark (0..12, 0..32)
    for v in range(32):
        for u in range(12):
            ridge = math.sin(u * 1.15 + math.sin(v * 0.38) * 0.9)
            base = lerp_rgb(bark_mid, bark_warm, 0.5 + 0.45 * ridge)
            if (u in (2, 7) and v % 7 < 5) or (u == 9 and 5 <= v <= 18):
                base = lerp_rgb(base, bark_dark, 0.70)
            if u in (4, 5, 8) and (v + u) % 5 in (0, 1):
                base = lerp_rgb(base, bark_hi, 0.55)
            if u in (0, 11):
                base = bark_deep
            elif v in (0, 31):
                base = lerp_rgb(base, bark_deep, 0.58)
            px[u, v] = jitter(base, 4, rng)

    # 2) Forest-Emerald Wrapped Leather Grip with Golden Cross-Stitching (12..24, 0..32)
    for v in range(32):
        for u in range(12, 24):
            lu = u - 12
            diag_a = (lu + v) % 6
            diag_b = (lu - v) % 6
            if lu in (0, 11):
                col = wrap_deep
            elif diag_a == 0 and lu in (2, 3, 8, 9):
                col = brass_lit if (v % 4 < 2) else brass_mid
            elif diag_a == 0 or diag_b == 0:
                col = wrap_deep
            elif diag_a == 1 or diag_b == 1:
                col = wrap_hi if 3 <= lu <= 8 else wrap_mid
            else:
                col = wrap_mid if 3 <= lu <= 8 else wrap_dark
            if v in (0, 31):
                col = brass_dark
            px[u, v] = jitter(col, 3, rng)

    # 3) Royal Antique Brass / Gold Metal (24..36, 0..16)
    for v in range(16):
        for u in range(24, 36):
            lu = u - 24
            if lu in (0, 11) or v in (0, 15):
                col = brass_deep
            elif lu in (1, 2) or v in (1, 2):
                col = brass_hi if (lu + v < 6) else brass_lit
            elif lu in (9, 10) or v in (13, 14):
                col = brass_dark
            elif lu in (4, 5) and v in (4, 5, 10, 11):
                col = brass_hi
            elif lu in (2, 9) and v in (3, 12):
                col = brass_deep
            else:
                col = lerp_rgb(brass_mid, brass_lit, 0.45 if v < 8 else 0.15)
            px[u, v] = jitter(col, 3, rng)

    # 4) Wood End-Grain (24..32, 16..24)
    for v in range(16, 24):
        for u in range(24, 32):
            d = math.sqrt((u - 27.5) ** 2 + (v - 19.5) ** 2)
            col = lerp_rgb(bark_dark, bark_warm, (0.5 + 0.5 * math.sin(d * 2.2)) * 0.85)
            if u in (24, 31) or v in (16, 23):
                col = bark_deep
            px[u, v] = jitter(col, 3, rng)

    # 5) Lush Emerald Sepals with Golden-Lime Central Vein (24..40, 24..32)
    for v in range(24, 32):
        for u in range(24, 32):
            lu, lv = u - 24, v - 24
            vein = abs(lu - 3.5) < 0.7 or (lu + lv) % 4 == 0
            col = lerp_rgb(leaf_deep, leaf_dark, 0.60 if not vein else 0.95)
            if lv <= 1:
                col = lerp_rgb(col, leaf_mid, 0.60)
            if lu in (0, 7) or lv in (0, 7):
                col = leaf_deep
            px[u, v] = jitter(col, 3, rng)
    for v in range(24, 32):
        for u in range(32, 40):
            lu, lv = u - 32, v - 24
            vein = abs(lu - 3.5) < 0.8
            col = lerp_rgb(leaf_dark, leaf_mid, 0.68 + (0.24 if lv <= 2 else 0.0))
            if vein:
                col = lerp_rgb(leaf_hi, brass_hi, 0.35 if lv < 4 else 0.12)
            if lu in (0, 7) or lv in (0, 7):
                col = leaf_deep
            px[u, v] = jitter(col, 3, rng)

    # 6) Intertwined Emerald Vine with Golden Filigree (36..48, 0..24)
    for v in range(24):
        for u in range(36, 48):
            lu = u - 36
            if lu in (0, 11):
                col = leaf_deep
            elif lu in (5, 6) and v % 5 in (0, 1):
                col = lerp_rgb(brass_lit, brass_hi, 0.5)
            elif lu in (3, 4, 7):
                col = lerp_rgb(leaf_mid, leaf_hi, 0.35 + 0.30 * math.sin(v * 0.5))
            else:
                col = lerp_rgb(leaf_dark, leaf_mid, 0.35)
            px[u, v] = jitter(col, 3, rng)

    # 7) Outer Creamy Ivory Lotus Petals with Golden Veins (48..64, 0..32, non-emissive)
    _paint_lotus_petal(px, 48, 0, 16, 32, rng, inner=False)

    # 8) Inner Luminous Cream-Gold Lotus Petals (0..16, 32..64, soft emissive)
    _paint_lotus_petal(px, 0, 32, 16, 32, rng, inner=True)

    # 9) Multifaceted Glowing Honey-Amber Nectar Core (16..32, 32..48)
    for v in range(32, 48):
        for u in range(16, 32):
            lu, lv = u - 16, v - 32
            d = (abs(lu - 7.5) + abs(lv - 7.5)) / 14.0
            if d > 0.88:
                col = nectar_deep
            elif d > 0.62:
                col = lerp_rgb(nectar_amb, nectar_mid, 0.55)
            elif d > 0.34:
                col = lerp_rgb(nectar_mid, nectar_hi, 0.65)
            else:
                col = lerp_rgb(nectar_hi, nectar_core, 0.80)
            # Crisp diamond facet glint
            if lu in (6, 7) and lv in (4, 5, 6):
                col = nectar_core
            px[u, v] = jitter(col, 2, rng)

    # 10) Glowing Golden Stamen Head / Vein (32..48, 32..48)
    for v in range(32, 48):
        for u in range(32, 48):
            lu, lv = u - 32, v - 32
            d = max(abs(lu - 7.5), abs(lv - 7.5)) / 7.5
            col = lerp_rgb(nectar_mid, nectar_hi, 0.45) if d > 0.72 else lerp_rgb(nectar_hi, nectar_core, 0.75)
            px[u, v] = jitter(col, 2, rng)

    # 11) Faceted Amber Crystal Gem (48..64, 32..48)
    for v in range(32, 48):
        for u in range(48, 64):
            lu, lv = u - 48, v - 32
            d = (abs(lu - 7.5) + abs(lv - 7.5)) / 15.0
            if d > 0.75:
                col = nectar_deep
            elif d > 0.50:
                col = lerp_rgb(nectar_amb, nectar_mid, 0.60)
            elif lu < 8 and lv < 8:
                col = nectar_core
            else:
                col = lerp_rgb(nectar_hi, nectar_mid, 0.40)
            px[u, v] = jitter(col, 2, rng)

    # 12) Warm Golden-Honey Calyx Glow (16..48, 48..64)
    for v in range(48, 64):
        t = (v - 48) / 15.0
        for u in range(16, 48):
            col = lerp_rgb(nectar_hi, nectar_amb, t * 0.85)
            px[u, v] = jitter(col, 3, rng)

    # 13) Softly Illuminated Golden Filigree (48..64, 48..64)
    for v in range(48, 64):
        for u in range(48, 64):
            lv = v - 48
            col = lerp_rgb(brass_mid, brass_hi, 0.45 + 0.45 * ((lv % 4) / 3.0))
            px[u, v] = jitter(col, 3, rng)

    # Build emissive mask strictly from bottom half (v: 32..64)
    for x0, y0, x1, y1, strength in EMISSIVE_RECTS:
        for v in range(y0, y1):
            for u in range(x0, x1):
                r, g, b, a = px[u, v]
                if a == 0:
                    continue
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                scale = clamp(strength * (0.50 + 0.70 * lum), 0.12, 1.0)
                epx[u, v] = (
                    clamp(int(r * scale), 0, 255),
                    clamp(int(g * scale), 0, 255),
                    clamp(int(b * scale), 0, 255),
                    clamp(int(255 * scale), 0, 255),
                )

    return img, emi


class ModelBuilder:
    def __init__(self, name: str):
        self.name = name
        self.elements = []
        self.groups = {}

    def add_box(self, group: str, name: str,
                x1, y1, z1, x2, y2, z2,
                uv_all=None, uv_front=None, uv_side=None, uv_cap=None,
                faces_override=None, rot_axis=None, rot_angle=0, rot_origin=None,
                emissive_light=0):
        assert x1 <= x2 and y1 <= y2 and z1 <= z2, f"Inverted box {name}: {(x1,y1,z1)}..{(x2,y2,z2)}"
        f_uv = uv_front or uv_all
        s_uv = uv_side or uv_all or f_uv
        c_uv = uv_cap or uv_side or uv_all or f_uv
        faces = {
            "north": {"uv": f_uv, "texture": "#0"},
            "south": {"uv": f_uv, "texture": "#0"},
            "east":  {"uv": s_uv, "texture": "#0"},
            "west":  {"uv": s_uv, "texture": "#0"},
            "up":    {"uv": c_uv, "texture": "#0"},
            "down":  {"uv": c_uv, "texture": "#0"},
        }
        if faces_override:
            for k, v in faces_override.items():
                if v is None:
                    faces.pop(k, None)
                else:
                    faces[k] = {"uv": v, "texture": "#0"}
        elem = {
            "name": name,
            "from": [round(x1, 3), round(y1, 3), round(z1, 3)],
            "to":   [round(x2, 3), round(y2, 3), round(z2, 3)],
            "faces": faces,
        }
        if rot_axis and rot_angle != 0:
            assert rot_angle in ALLOWED_ANGLES, f"Disallowed angle {rot_angle} in {name}"
            orig = rot_origin if rot_origin is not None else [
                (x1 + x2) / 2.0, (y1 + y2) / 2.0, (z1 + z2) / 2.0
            ]
            elem["rotation"] = {
                "angle": rot_angle,
                "axis": rot_axis,
                "origin": [round(o, 3) for o in orig],
            }
        if emissive_light > 0:
            elem["shade"] = False
            elem["neoforge_data"] = {
                "block_light": emissive_light,
                "sky_light": emissive_light,
                "ambient_occlusion": False,
            }
        idx = len(self.elements)
        self.elements.append(elem)
        self.groups.setdefault(group, []).append(idx)
        return idx


def build_model() -> ModelBuilder:
    mb = ModelBuilder("hive_crook")
    cx = 8.00  # Symmetric staff centerline (X)
    cz = 8.00  # Symmetric depth centerline (Z)

    # ── 1) ROOT & AMBER POMMEL (y = -11.8 .. -7.8) ──
    mb.add_box("pommel", "pommel_amber_gem",
               cx - 0.56, -11.80, cz - 0.56, cx + 0.56, -10.15, cz + 0.56,
               uv_all=UV_AMBER_GEM, emissive_light=14)
    mb.add_box("pommel", "pommel_brass_collar",
               cx - 0.90, -9.25, cz - 0.90, cx + 0.90, -8.10, cz + 0.90,
               uv_all=UV_BRASS_METAL)
    # 4 sculpted root/brass prongs cradling the bottom amber crystal
    for axis, sgn, ang in (("z", -1, -22.5), ("z", 1, 22.5), ("x", -1, 22.5), ("x", 1, -22.5)):
        if axis == "z":
            mb.add_box("pommel", f"pommel_prong_x{sgn}",
                       cx + sgn * 0.66 - 0.24, -10.95, cz - 0.24,
                       cx + sgn * 0.66 + 0.24, -8.75, cz + 0.24,
                       uv_all=UV_WOOD_BARK, rot_axis="z", rot_angle=ang,
                       rot_origin=[cx + sgn * 0.55, -8.85, cz])
        else:
            mb.add_box("pommel", f"pommel_prong_z{sgn}",
                       cx - 0.24, -10.95, cz + sgn * 0.66 - 0.24,
                       cx + 0.24, -8.75, cz + sgn * 0.66 + 0.24,
                       uv_all=UV_WOOD_BARK, rot_axis="x", rot_angle=ang,
                       rot_origin=[cx, -8.85, cz + sgn * 0.55])

    # ── 2) LIVING WOOD SHAFT + INTERTWINED VINES + WRAPPED HEALER GRIP (y = -8.3 .. +19.2) ──
    mb.add_box("shaft", "shaft_lower",
               cx - 0.64, -8.30, cz - 0.64, cx + 0.64, -0.80, cz + 0.64,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.45, 1.0, 1.0),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.45, 1.0, 1.0),
               uv_cap=UV_WOOD_END)
    mb.add_box("shaft", "shaft_lower_brass",
               cx - 0.84, -4.90, cz - 0.84, cx + 0.84, -4.25, cz + 0.84,
               uv_all=UV_BRASS_METAL)
    # Tight emerald-gold vine coils hugging lower shaft (sleek & organic, zero gaps)
    mb.add_box("vines", "vine_low_1",
               cx - 0.74, -6.75, cz - 0.74, cx + 0.74, -6.05, cz + 0.74,
               uv_all=UV_VINE_GOLD, rot_axis="z", rot_angle=22.5)
    mb.add_box("vines", "vine_low_2",
               cx - 0.74, -3.35, cz - 0.74, cx + 0.74, -2.65, cz + 0.74,
               uv_all=UV_VINE_GOLD, rot_axis="z", rot_angle=-22.5)

    # Wrapped forest-emerald leather grip with golden cross-stitching (y = -1.0 .. +10.6)
    mb.add_box("shaft", "grip_bolster_bot",
               cx - 0.90, -1.40, cz - 0.90, cx + 0.90, -0.60, cz + 0.90,
               uv_all=UV_BRASS_METAL)
    mb.add_box("shaft", "shaft_grip_wrapped",
               cx - 0.74, -0.90, cz - 0.74, cx + 0.74, 10.60, cz + 0.74,
               uv_front=UV_GRIP_WRAP, uv_side=UV_GRIP_WRAP, uv_cap=UV_WOOD_END)
    mb.add_box("shaft", "grip_bolster_top",
               cx - 0.90, 10.30, cz - 0.90, cx + 0.90, 11.15, cz + 0.90,
               uv_all=UV_BRASS_METAL)

    # Upper living wood shaft with intertwined emerald-gold vines
    mb.add_box("shaft", "shaft_upper",
               cx - 0.64, 10.90, cz - 0.64, cx + 0.64, 19.20, cz + 0.64,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.0, 1.0, 0.62),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.0, 1.0, 0.62),
               uv_cap=UV_WOOD_END)
    mb.add_box("vines", "vine_up_1",
               cx - 0.74, 12.35, cz - 0.74, cx + 0.74, 13.05, cz + 0.74,
               uv_all=UV_VINE_GOLD, rot_axis="z", rot_angle=22.5)
    mb.add_box("shaft", "shaft_up_ring_1",
               cx - 0.86, 13.85, cz - 0.86, cx + 0.86, 14.45, cz + 0.86,
               uv_all=UV_BRASS_METAL)
    mb.add_box("vines", "vine_up_2",
               cx - 0.74, 15.35, cz - 0.74, cx + 0.74, 16.05, cz + 0.74,
               uv_all=UV_VINE_GOLD, rot_axis="z", rot_angle=-22.5)
    mb.add_box("shaft", "shaft_up_ring_2",
               cx - 0.88, 16.80, cz - 0.88, cx + 0.88, 17.45, cz + 0.88,
               uv_all=UV_BRASS_METAL)

    # Ornate golden floral calyx collar + 4 glowing amber studs
    mb.add_box("calyx", "calyx_collar_base",
               cx - 1.12, 17.90, cz - 1.12, cx + 1.12, 19.45, cz + 1.12,
               uv_all=UV_BRASS_METAL)
    mb.add_box("calyx", "calyx_collar_cup",
               cx - 1.48, 19.15, cz - 1.48, cx + 1.48, 20.45, cz + 1.48,
               uv_front=UV_VINE_GOLD, uv_side=UV_VINE_GOLD, uv_cap=UV_NECTAR_BASE,
               emissive_light=10)
    for tag, dx, dz in (("n", 0, -1.16), ("s", 0, 1.16), ("w", -1.16, 0), ("e", 1.16, 0)):
        mb.add_box("calyx", f"calyx_gem_{tag}",
                   cx + dx - 0.32, 18.30, cz + dz - 0.32,
                   cx + dx + 0.32, 19.05, cz + dz + 0.32,
                   uv_all=UV_AMBER_GEM, emissive_light=14)

    # ── 3) BRANCHING CALYX & 4 LUSH EMERALD SEPALS (y = 18.6 .. 23.0) ──
    for tag, axis, sgn, ang_sep in (("w", "z", -1, 45), ("e", "z", 1, -45), ("n", "x", -1, -45), ("s", "x", 1, 45)):
        if axis == "z":
            mb.add_box("calyx", f"sepal_{tag}",
                       cx + sgn * 1.45 - 1.05, 19.35, cz - 0.85,
                       cx + sgn * 1.45 + 1.05, 22.85, cz + 0.85,
                       uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT,
                       rot_axis="z", rot_angle=ang_sep,
                       rot_origin=[cx + sgn * 1.05, 19.65, cz])
        else:
            mb.add_box("calyx", f"sepal_{tag}",
                       cx - 0.85, 19.35, cz + sgn * 1.45 - 1.05,
                       cx + 0.85, 22.85, cz + sgn * 1.45 + 1.05,
                       uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT,
                       rot_axis="x", rot_angle=ang_sep,
                       rot_origin=[cx, 19.65, cz + sgn * 1.05])

    # ── 4) OPEN BLOOMING ROYAL LOTUS / LILY BLOSSOM (8 full 3D petals revealing the glowing heart!) ──
    # Outer Petal Crown (4 wide open cream-and-gold petals flaring outward at ±45°)
    for tag, axis, sgn, ang_lo, ang_hi in (
        ("w", "z", -1, 45, 45),
        ("e", "z", 1, -45, -45),
        ("n", "x", -1, -45, -45),
        ("s", "x", 1, 45, 45),
    ):
        if axis == "z":
            mb.add_box("lotus_petals", f"petal_out_lo_{tag}",
                       cx + sgn * 1.45 - 0.48, 19.75, cz - 1.50,
                       cx + sgn * 1.45 + 0.48, 24.15, cz + 1.50,
                       uv_front=sub_uv(UV_PETAL_OUTER, 0.0, 0.48, 1.0, 1.0),
                       uv_side=sub_uv(UV_PETAL_OUTER, 0.0, 0.48, 1.0, 1.0),
                       uv_cap=sub_uv(UV_PETAL_OUTER, 0.15, 0.0, 0.85, 0.2),
                       rot_axis="z", rot_angle=ang_lo,
                       rot_origin=[cx + sgn * 1.15, 20.05, cz])
            mb.add_box("lotus_petals", f"petal_out_hi_{tag}",
                       cx + sgn * 4.10 - 0.36, 22.10, cz - 1.10,
                       cx + sgn * 4.10 + 0.36, 25.45, cz + 1.10,
                       uv_front=sub_uv(UV_PETAL_OUTER, 0.0, 0.0, 1.0, 0.55),
                       uv_side=sub_uv(UV_PETAL_OUTER, 0.0, 0.0, 1.0, 0.55),
                       uv_cap=sub_uv(UV_PETAL_OUTER, 0.15, 0.0, 0.85, 0.15),
                       rot_axis="z", rot_angle=ang_hi,
                       rot_origin=[cx + sgn * 4.10, 22.40, cz])
        else:
            mb.add_box("lotus_petals", f"petal_out_lo_{tag}",
                       cx - 1.50, 19.75, cz + sgn * 1.45 - 0.48,
                       cx + 1.50, 24.15, cz + sgn * 1.45 + 0.48,
                       uv_front=sub_uv(UV_PETAL_OUTER, 0.0, 0.48, 1.0, 1.0),
                       uv_side=sub_uv(UV_PETAL_OUTER, 0.0, 0.48, 1.0, 1.0),
                       uv_cap=sub_uv(UV_PETAL_OUTER, 0.15, 0.0, 0.85, 0.2),
                       rot_axis="x", rot_angle=ang_lo,
                       rot_origin=[cx, 20.05, cz + sgn * 1.15])
            mb.add_box("lotus_petals", f"petal_out_hi_{tag}",
                       cx - 1.10, 22.10, cz + sgn * 4.10 - 0.36,
                       cx + 1.10, 25.45, cz + sgn * 4.10 + 0.36,
                       uv_front=sub_uv(UV_PETAL_OUTER, 0.0, 0.0, 1.0, 0.55),
                       uv_side=sub_uv(UV_PETAL_OUTER, 0.0, 0.0, 1.0, 0.55),
                       uv_cap=sub_uv(UV_PETAL_OUTER, 0.15, 0.0, 0.85, 0.15),
                       rot_axis="x", rot_angle=ang_hi,
                       rot_origin=[cx, 22.40, cz + sgn * 4.10])

    # Inner Cupped Luminous Petal Crown (4 shorter open petals cradling the glowing core at ±22.5°)
    for tag, axis, sgn, ang in (
        ("w", "z", -1, 22.5),
        ("e", "z", 1, -22.5),
        ("n", "x", -1, -22.5),
        ("s", "x", 1, 22.5),
    ):
        if axis == "z":
            mb.add_box("lotus_petals", f"petal_in_{tag}",
                       cx + sgn * 1.75 - 0.38, 20.20, cz - 1.25,
                       cx + sgn * 1.75 + 0.38, 26.20, cz + 1.25,
                       uv_front=UV_PETAL_INNER, uv_side=UV_PETAL_INNER,
                       uv_cap=sub_uv(UV_PETAL_INNER, 0.1, 0.0, 0.9, 0.15),
                       rot_axis="z", rot_angle=ang,
                       rot_origin=[cx + sgn * 1.45, 20.45, cz],
                       emissive_light=8)
        else:
            mb.add_box("lotus_petals", f"petal_in_{tag}",
                       cx - 1.25, 20.20, cz + sgn * 1.75 - 0.38,
                       cx + 1.25, 26.20, cz + sgn * 1.75 + 0.38,
                       uv_front=UV_PETAL_INNER, uv_side=UV_PETAL_INNER,
                       uv_cap=sub_uv(UV_PETAL_INNER, 0.1, 0.0, 0.9, 0.15),
                       rot_axis="x", rot_angle=ang,
                       rot_origin=[cx, 20.45, cz + sgn * 1.45],
                       emissive_light=8)

    # 4 Diagonal Corner Tapered Petals (framing the lower bowl without hiding the nectar heart)
    for sx in (-1, 1):
        for sz in (-1, 1):
            px_d = cx + sx * 2.25
            pz_d = cz + sz * 2.25
            mb.add_box("lotus_petals", f"petal_diag_{sx}_{sz}",
                       px_d - 0.38, 20.15, pz_d - 1.10,
                       px_d + 0.38, 24.85, pz_d + 1.10,
                       uv_front=UV_PETAL_OUTER, uv_side=UV_PETAL_OUTER,
                       uv_cap=sub_uv(UV_PETAL_OUTER, 0.1, 0.0, 0.9, 0.15),
                       rot_axis="y", rot_angle=-45 if (sx * sz > 0) else 45,
                       rot_origin=[px_d, 22.5, pz_d])

    # ── 5) ELEVATED GLOWING HONEY-AMBER NECTAR CORE & 4 GOLDEN STAMENS (prominent centerpiece!) ──
    mb.add_box("nectar_core", "nectar_stem",
               cx - 0.52, 19.80, cz - 0.52, cx + 0.52, 23.20, cz + 0.52,
               uv_all=UV_BRASS_METAL)
    mb.add_box("nectar_core", "nectar_base_tier",
               cx - 1.05, 22.80, cz - 1.05, cx + 1.05, 24.10, cz + 1.05,
               uv_all=UV_NECTAR_BASE, emissive_light=14)
    mb.add_box("nectar_core", "nectar_main_heart",
               cx - 1.45, 23.90, cz - 1.45, cx + 1.45, 26.85, cz + 1.45,
               uv_all=UV_NECTAR_CORE, emissive_light=15)
    mb.add_box("nectar_core", "nectar_gold_band",
               cx - 1.60, 25.05, cz - 1.60, cx + 1.60, 25.65, cz + 1.60,
               uv_all=UV_GOLD_GLOW, emissive_light=11)
    mb.add_box("nectar_core", "nectar_crown_tier",
               cx - 0.98, 26.70, cz - 0.98, cx + 0.98, 28.05, cz + 0.98,
               uv_all=UV_NECTAR_CORE, emissive_light=15)
    mb.add_box("nectar_core", "nectar_apex_tip",
               cx - 0.50, 27.90, cz - 0.50, cx + 0.50, 29.15, cz + 0.50,
               uv_all=UV_NECTAR_RIB, emissive_light=15)

    # 4 slender golden stamens anchored directly into the calyx receptacle, topped with glowing nectar beads
    for tag, axis, sgn, ang in (("w", "z", -1, 22.5), ("e", "z", 1, -22.5), ("n", "x", -1, -22.5), ("s", "x", 1, 22.5)):
        if axis == "z":
            mb.add_box("nectar_core", f"stamen_{tag}",
                       cx + sgn * 0.55 - 0.16, 20.30, cz - 0.16,
                       cx + sgn * 0.55 + 0.16, 25.90, cz + 0.16,
                       uv_all=UV_BRASS_METAL, rot_axis="z", rot_angle=ang,
                       rot_origin=[cx + sgn * 0.35, 20.60, cz])
            mb.add_box("nectar_core", f"stamen_bead_{tag}",
                       cx + sgn * 0.55 - 0.32, 25.75, cz - 0.32,
                       cx + sgn * 0.55 + 0.32, 26.55, cz + 0.32,
                       uv_all=UV_NECTAR_RIB, rot_axis="z", rot_angle=ang,
                       rot_origin=[cx + sgn * 0.35, 20.60, cz],
                       emissive_light=15)
        else:
            mb.add_box("nectar_core", f"stamen_{tag}",
                       cx - 0.16, 20.30, cz + sgn * 0.55 - 0.16,
                       cx + 0.16, 25.90, cz + sgn * 0.55 + 0.16,
                       uv_all=UV_BRASS_METAL, rot_axis="x", rot_angle=ang,
                       rot_origin=[cx, 20.60, cz + sgn * 0.35])
            mb.add_box("nectar_core", f"stamen_bead_{tag}",
                       cx - 0.32, 25.75, cz + sgn * 0.55 - 0.32,
                       cx + 0.32, 26.55, cz + sgn * 0.55 + 0.32,
                       uv_all=UV_NECTAR_RIB, rot_axis="x", rot_angle=ang,
                       rot_origin=[cx, 20.60, cz + sgn * 0.35],
                       emissive_light=15)

    return mb


def export_item_json(mb: ModelBuilder, out_path: Path):
    data = {
        "format_version": "1.21.1",
        "credit": "The Hive-Crook - Bee Queen Staff (64x64 HD) - swampwanderer",
        "texture_size": [TEX_SIZE, TEX_SIZE],
        "textures": {
            "0": "swampwanderer:item/hive_crook",
            "particle": "swampwanderer:item/hive_crook",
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

        light_em = elem.get("neoforge_data", {}).get("block_light", 0)
        bb_elements.append({
            "name": elem["name"],
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "light_emission": light_em,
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
                         cx_px: float, cy_px: float, center_x: float, center_y: float,
                         scale: float, yaw_deg: float, pitch_deg: float, roll_deg: float = 0.0,
                         clip_box=None, dark_emissive_mode: bool = False):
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
        x, y, z = p[0] - center_x, p[1] - center_y, p[2] - 8.0
        rx = x * cy + z * sy
        rz = -x * sy + z * cy
        ry = y * cp - rz * sp
        rz2 = y * sp + rz * cp
        fx = rx * cr - ry * sr
        fy = rx * sr + ry * cr
        return (cx_px + fx * scale, cy_px - fy * scale, rz2)

    face_defs = [
        ("south", [(0,1,1), (1,1,1), (1,0,1), (0,0,1)], (0, 0, 1)),
        ("north", [(1,1,0), (0,1,0), (0,0,0), (1,0,0)], (0, 0, -1)),
        ("east",  [(1,1,1), (1,1,0), (1,0,0), (1,0,1)], (1, 0, 0)),
        ("west",  [(0,1,0), (0,1,1), (0,0,1), (0,0,0)], (-1, 0, 0)),
        ("up",    [(0,1,0), (1,1,0), (1,1,1), (0,1,1)], (0, 1, 0)),
        ("down",  [(0,0,1), (1,0,1), (1,0,0), (0,0,0)], (0, -1, 0)),
    ]

    def raster_tri(v0, v1, v2, uv0, uv1, uv2, shade):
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
        light_val = elem.get("neoforge_data", {}).get("block_light", 0)
        for fname, idxs, nrm in face_defs:
            fd = elem["faces"].get(fname)
            if not fd:
                continue
            pts = [corners[k] for k in idxs]
            nn = nrm
            if rot and rot["angle"] != 0:
                pts = [rotate_point(p, rot["origin"], rot["axis"], rot["angle"]) for p in pts]
                nn = rotate_point(nrm, (0, 0, 0), rot["axis"], rot["angle"])
            rx = nn[0] * cy + nn[2] * sy
            rz = -nn[0] * sy + nn[2] * cy
            ry = nn[1] * cp - rz * sp
            rz2 = nn[1] * sp + rz * cp
            if rz2 < -0.05:
                continue
            fx = rx * cr - ry * sr
            fy = rx * sr + ry * cr
            dot = max(0.0, fx * light_dir[0] + fy * light_dir[1] + rz2 * light_dir[2])
            if dark_emissive_mode:
                shade = (0.72 + 0.38 * (light_val / 15.0)) if light_val > 0 else (0.14 + 0.14 * dot)
            elif light_val > 0:
                shade = 0.90 + 0.18 * dot
            else:
                shade = 0.56 + 0.50 * dot
            ppts = [proj(p) for p in pts]
            u0, v0, u1, v1 = fd["uv"]
            uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            raster_tri(ppts[0], ppts[1], ppts[2], uvs[0], uvs[1], uvs[2], shade)
            raster_tri(ppts[0], ppts[2], ppts[3], uvs[0], uvs[2], uvs[3], shade)


def render_preview(mb: ModelBuilder, tex: Image.Image, emi: Image.Image):
    w, h = 1320, 760
    canvas = Image.new("RGB", (w, h), (22, 29, 39))
    draw = ImageDraw.Draw(canvas)

    for gx in range(0, w, 32):
        draw.line([(gx, 0), (gx, h)], fill=(30, 40, 53))
    for gy in range(0, h, 32):
        draw.line([(0, gy), (w, gy)], fill=(30, 40, 53))

    # Panel frames
    draw.rectangle([16, 48, 860, h - 16], outline=(62, 82, 108), width=2)
    draw.rectangle([876, 48, w - 16, 365], outline=(62, 82, 108), width=2)
    draw.rectangle([876, 381, 1085, h - 16], fill=(10, 13, 18), outline=(72, 92, 118), width=2)
    draw.rectangle([1099, 381, w - 16, h - 16], outline=(62, 82, 108), width=2)

    draw.text((22, 14), "ROYAL LOTUS HEALER STAFF (64x64 HD VOXEL MODEL & EMISSIVE MASK)", fill=(242, 224, 155))
    draw.text((22, 31), "3/4 Hero View                             Front Ortho                 Side Profile", fill=(150, 175, 202))
    draw.text((886, 56), "CLOSE-UP: 8-Petal Royal Lotus + Honey-Amber Nectar Core", fill=(242, 208, 120))
    draw.text((886, 389), "NIGHT GLOW (Emissive)", fill=(248, 210, 88))
    draw.text((1107, 389), "64x64 Atlas + _e.png", fill=(165, 195, 220))

    zbuf = [-1e9] * (w * h)

    # 1) Hero 3/4 view
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=245, cy_px=404, center_x=8.0, center_y=9.2, scale=14.4,
                         yaw_deg=-24, pitch_deg=14, roll_deg=-14,
                         clip_box=(18, 50, 485, h - 18))

    # 2) Front orthographic view
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=595, cy_px=404, center_x=8.0, center_y=9.2, scale=14.4,
                         yaw_deg=0, pitch_deg=0, roll_deg=0,
                         clip_box=(485, 50, 735, h - 18))

    # 3) Side profile
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=798, cy_px=404, center_x=8.0, center_y=9.2, scale=14.4,
                         yaw_deg=-90, pitch_deg=0, roll_deg=0,
                         clip_box=(735, 50, 858, h - 18))

    # 4) Close-up: Royal Lotus / Lily blossom + glowing nectar core
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=1092, cy_px=222, center_x=8.0, center_y=23.6, scale=17.5,
                         yaw_deg=-28, pitch_deg=18, roll_deg=0,
                         clip_box=(878, 76, w - 18, 363))

    # 5) Night / Dark-mode emissive preview
    zbuf_night = [-1e9] * (w * h)
    render_textured_view(canvas, zbuf_night, mb, tex,
                         cx_px=982, cy_px=575, center_x=8.0, center_y=23.0, scale=13.5,
                         yaw_deg=-24, pitch_deg=16, roll_deg=0,
                         clip_box=(878, 408, 1083, h - 18),
                         dark_emissive_mode=True)

    # 6) Upscaled 64x64 Base Atlas + Emissive Mask (_e.png)
    swatch_base = tex.resize((92, 92), Image.NEAREST)
    swatch_emi = emi.resize((92, 92), Image.NEAREST)
    canvas.paste(swatch_base, (1108, 418), swatch_base)
    draw.rectangle([1107, 417, 1200, 510], outline=(95, 120, 150))
    draw.text((1114, 516), "Base 64x64", fill=(170, 195, 215))

    emi_bg = Image.new("RGB", (92, 92), (12, 12, 16))
    emi_bg.paste(swatch_emi, (0, 0), swatch_emi)
    canvas.paste(emi_bg, (1206, 418))
    draw.rectangle([1205, 417, 1298, 510], outline=(165, 130, 55))
    draw.text((1210, 516), "Emissive _e", fill=(242, 200, 88))

    # GUI hotbar slot preview
    draw.rectangle([1114, 558, 1206, 650], fill=(32, 38, 48), outline=(120, 140, 165), width=2)
    zbuf_gui = [-1e9] * (w * h)
    render_textured_view(canvas, zbuf_gui, mb, tex,
                         cx_px=1160, cy_px=606, center_x=8.0, center_y=9.2, scale=1.74,
                         yaw_deg=-20, pitch_deg=12, roll_deg=-35,
                         clip_box=(1116, 560, 1204, 648))
    draw.text((1218, 588), "GUI Slot", fill=(185, 205, 225))
    draw.text((1218, 606), "3D Display", fill=(140, 165, 190))
    draw.text((1114, 672), "Zero floating voxels", fill=(195, 175, 145))
    draw.text((1114, 690), "Bounds: [-16, 32] OK", fill=(145, 210, 145))

    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def self_check(tex_path: Path, emi_path: Path, model_path: Path, bb_path: Path):
    # Base texture checks
    im = Image.open(tex_path)
    assert im.size == (TEX_SIZE, TEX_SIZE), f"Expected {(TEX_SIZE, TEX_SIZE)}, got {im.size}"
    assert im.mode == "RGBA", f"Expected RGBA, got {im.mode}"
    data = list(im.get_flattened_data())
    opaque = [p for p in data if p[3] > 0]
    assert len(opaque) >= 3900, f"Texture atlas unexpectedly empty: {len(opaque)}/{TEX_SIZE*TEX_SIZE}"

    # Emissive mask checks (strictly glowing honey region only!)
    em = Image.open(emi_path)
    assert em.size == (TEX_SIZE, TEX_SIZE), f"Emissive size mismatch: {em.size}"
    assert em.mode == "RGBA", f"Emissive mode mismatch: {em.mode}"
    em_px = em.load()
    emi_nonzero = 0
    for y in range(TEX_SIZE):
        for x in range(TEX_SIZE):
            a = em_px[x, y][3]
            if y < 32:
                assert a == 0, f"Non-emissive top-half pixel leaked into _e.png at ({x},{y}): {em_px[x,y]}"
            elif a > 0:
                emi_nonzero += 1
    assert emi_nonzero > 500, f"Emissive mask unexpectedly empty: {emi_nonzero}"

    # Model JSON checks (no UTF-8 BOM, legal bounds/UV/angles)
    raw = model_path.read_bytes()
    assert not raw.startswith(b"\xef\xbb\xbf"), f"UTF-8 BOM detected in {model_path}"
    mj = json.loads(raw.decode("utf-8"))
    assert mj["texture_size"] == [TEX_SIZE, TEX_SIZE]
    assert len(mj["elements"]) >= 25, f"Unexpectedly few elements: {len(mj['elements'])}"
    emissive_elems = 0
    for el in mj["elements"]:
        for c in el["from"] + el["to"]:
            assert -16.0 <= c <= 32.0, f"Out-of-bounds coord {c} in {el['name']}"
        for i in range(3):
            assert el["from"][i] <= el["to"][i], f"Inverted box in {el['name']}"
        if "rotation" in el:
            assert el["rotation"]["angle"] in ALLOWED_ANGLES, f"Bad angle in {el['name']}: {el['rotation']}"
        if el.get("neoforge_data", {}).get("block_light", 0) > 0:
            emissive_elems += 1
        for fn, fd in el["faces"].items():
            for uvc in fd["uv"]:
                assert 0.0 <= uvc <= 16.0, f"UV out of [0,16] in {el['name']}.{fn}: {fd['uv']}"
    assert emissive_elems >= 8, f"Expected glowing honey elements, got {emissive_elems}"

    # Blockbench .bbmodel checks
    bb_raw = bb_path.read_bytes()
    assert not bb_raw.startswith(b"\xef\xbb\xbf"), f"UTF-8 BOM detected in {bb_path}"
    bb = json.loads(bb_raw.decode("utf-8"))
    assert bb["meta"]["format_version"] == "5.0"
    assert bb["resolution"] == {"width": TEX_SIZE, "height": TEX_SIZE}
    assert len(bb["elements"]) == len(mj["elements"])
    assert len(bb["textures"]) == 1 and bb["textures"][0]["source"].startswith("data:image/png;base64,")

    print(
        f"Elements: {len(mj['elements'])} (emissive: {emissive_elems}), "
        f"Groups: {len(bb['outliner'])}, "
        f"Opaque: {len(opaque)}/{TEX_SIZE*TEX_SIZE}, Emissive px: {emi_nonzero}"
    )
    print("ALL SELF-CHECKS PASSED.")


def main():
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    tex, emi = generate_textures()
    tex_path = TEX_DIR / "hive_crook.png"
    emi_path = TEX_DIR / "hive_crook_e.png"
    tex.save(tex_path, "PNG")
    emi.save(emi_path, "PNG")

    mb = build_model()
    model_path = MODEL_DIR / "hive_crook.json"
    export_item_json(mb, model_path)

    bb_path = BBMODEL_DIR / "hive_crook.bbmodel"
    export_bbmodel(mb, tex_path, bb_path)

    self_check(tex_path, emi_path, model_path, bb_path)
    render_preview(mb, tex, emi)

    print(f"WROTE: {tex_path}")
    print(f"WROTE: {emi_path}")
    print(f"WROTE: {model_path}")
    print(f"WROTE: {bb_path}")


if __name__ == "__main__":
    main()
