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

# Display transforms calibrated for a tall vertical druid crook staff (+X arch -> -90 deg Y faces forward)
DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {"rotation": [8, -90, 0], "translation": [0.0, -1.5, 1.2], "scale": [0.95, 0.95, 0.95]},
    "thirdperson_lefthand":  {"rotation": [8, 90, 0],  "translation": [0.0, -1.5, 1.2], "scale": [0.95, 0.95, 0.95]},
    "firstperson_righthand": {"rotation": [12, -90, -6], "translation": [1.5, 1.5, -1.2], "scale": [0.85, 0.85, 0.85]},
    "firstperson_lefthand":  {"rotation": [12, 90, 6],   "translation": [1.5, 1.5, -1.2], "scale": [0.85, 0.85, 0.85]},
    "gui":    {"rotation": [10, -22, -32], "translation": [0.8, -0.5, 0.0], "scale": [0.40, 0.40, 0.40]},
    "ground": {"rotation": [0, 0, 0],      "translation": [0.0, 3.0, 0.0],  "scale": [0.42, 0.42, 0.42]},
    "fixed":  {"rotation": [0, 0, -28],    "translation": [0.5, -0.2, 0.0], "scale": [0.48, 0.48, 0.48]},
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
# Top half (v: 0..32): strictly NON-EMISSIVE wood, sprouts, iron chain
UV_WOOD_BARK   = px_uv(0, 0, 12, 32)    # Weathered gnarled bark (shaft lower/upper)
UV_WOOD_GRIP   = px_uv(12, 0, 24, 32)   # Smooth clean grip wood (middle section)
UV_WOOD_CROOK  = px_uv(24, 0, 36, 16)   # Curved crook arch grain (warmer highlights)
UV_WOOD_END    = px_uv(24, 16, 32, 24)  # Wood cut end-grain
UV_LEAF_DARK   = px_uv(24, 24, 32, 32)  # Leaf sprout shaded
UV_LEAF_BRIGHT = px_uv(32, 24, 40, 32)  # Leaf sprout sunlit
UV_CHAIN_IRON  = px_uv(36, 0, 48, 12)   # Dark forged iron chain
UV_CHAIN_EDGE  = px_uv(36, 12, 48, 24)  # Iron chain highlight bevels
UV_HIVE_TRIM   = px_uv(48, 0, 64, 16)   # Aged beeswax/bronze cap rim (non-emissive)
UV_HIVE_HOLE   = px_uv(48, 16, 64, 32)  # Dark recessed entrance hole (strictly non-emissive)

# Bottom half (v: 32..64): EMISSIVE honey lantern & drips (copied to hive_crook_e.png)
UV_HIVE_FRONT     = px_uv(0, 32, 16, 48)   # Front golden hive layered rings
UV_HIVE_SIDE      = px_uv(16, 32, 32, 48)  # Side/back golden hive layered rings
UV_HIVE_CAP       = px_uv(32, 32, 48, 48)  # Top/bottom golden skep cap bands
UV_HIVE_GLOW_BAND = px_uv(48, 32, 64, 48)  # Warm glowing honey rib seams
UV_HONEY_DRIP     = px_uv(0, 48, 16, 64)   # Dripping honey vertical gradient
UV_HONEY_DROP     = px_uv(16, 48, 32, 64)  # Detached falling honey droplet
UV_HIVE_INNER     = px_uv(32, 48, 48, 64)  # Deep warm inner glow rim
UV_HIVE_WAX_SHADE = px_uv(48, 48, 64, 64)  # Soft amber beeswax shadow band

# Pixel rects that receive emissive mask values: (x0, y0, x1, y1, alpha_mult)
EMISSIVE_RECTS = [
    (0, 32, 16, 48, 0.72),   # Hive front rings (soft glow)
    (16, 32, 32, 48, 0.68),  # Hive side/back rings
    (32, 32, 48, 48, 0.45),  # Hive cap (subtle warm rim)
    (48, 32, 64, 48, 0.92),  # Glowing honey rib seams
    (0, 48, 16, 64, 0.95),   # Volumetric honey drips
    (16, 48, 32, 64, 1.00),  # Falling honey droplet
    (32, 48, 48, 64, 0.85),  # Warm inner amber glow
    (48, 48, 64, 64, 0.32),  # Amber shadow bands (soft falloff)
]


def generate_textures():
    """Create crisp 64x64 pixel-art atlas + matching emissive mask."""
    rng = random.Random(427)
    img = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    px = img.load()
    epx = emi.load()

    # Palette tuned directly to concept sheet (warmer chestnut bark + higher-contrast golden skep)
    bark_hi   = hex_rgb("#7C543E")
    bark_warm = hex_rgb("#644231")
    bark_mid  = hex_rgb("#483024")
    bark_dark = hex_rgb("#362218")
    bark_deep = hex_rgb("#22130D")

    grip_hi   = hex_rgb("#78513B")
    grip_mid  = hex_rgb("#54382A")
    grip_dark = hex_rgb("#3A251B")

    leaf_hi   = hex_rgb("#72B436")
    leaf_mid  = hex_rgb("#4D7C21")
    leaf_dark = hex_rgb("#3B6419")
    leaf_deep = hex_rgb("#264412")

    iron_hi   = hex_rgb("#63697A")
    iron_mid  = hex_rgb("#3A3E47")
    iron_dark = hex_rgb("#262830")
    iron_deep = hex_rgb("#16171E")

    hive_bright = hex_rgb("#FFF078")
    hive_hi     = hex_rgb("#F1C40F")
    hive_gold   = hex_rgb("#E5A93B")
    hive_org    = hex_rgb("#E08B19")
    hive_amb    = hex_rgb("#D35400")
    hive_deep   = hex_rgb("#A84708")

    hole_mid  = hex_rgb("#241207")
    hole_dark = hex_rgb("#140903")
    hole_deep = hex_rgb("#0B0502")

    # 1) Weathered Bark (0..12, 0..32) - warm chestnut with crisp dark voxel borders
    for v in range(32):
        for u in range(12):
            ridge = math.sin(u * 1.15 + math.sin(v * 0.42) * 1.0)
            base = lerp_rgb(bark_mid, bark_warm, 0.5 + 0.45 * ridge)
            if (u in (2, 7) and v % 7 < 5) or (u == 9 and 5 <= v <= 17):
                base = lerp_rgb(base, bark_dark, 0.72)
            if u in (4, 5, 8) and (v + u) % 5 in (0, 1):
                base = lerp_rgb(base, bark_hi, 0.62)
            if (u - 6) ** 2 + (v - 14) ** 2 <= 3:
                base = lerp_rgb(base, bark_deep if (u, v) == (6, 14) else bark_hi, 0.55)
            # Crisp dark pixel-art edge outline
            if u in (0, 11):
                base = bark_deep
            elif v in (0, 31):
                base = lerp_rgb(base, bark_deep, 0.65)
            px[u, v] = jitter(base, 4, rng)

    # 2) Clean Grip Wood (12..24, 0..32) - smooth worn chestnut hardwood with dark edges
    for v in range(32):
        for u in range(12, 24):
            lu = u - 12
            grain = math.sin(lu * 0.85 + v * 0.14)
            base = lerp_rgb(grip_dark, grip_mid, 0.55 + 0.40 * grain)
            if lu in (4, 5, 6) and 4 <= v <= 27:
                base = lerp_rgb(base, grip_hi, 0.36)
            if lu in (0, 11):
                base = bark_deep
            elif v in (0, 31):
                base = lerp_rgb(base, bark_deep, 0.55)
            px[u, v] = jitter(base, 3, rng)

    # 3) Crook Arch Wood (24..36, 0..16) - warm upper highlights & crisp dark outlines
    for v in range(16):
        for u in range(24, 36):
            lu = u - 24
            grain = math.sin(v * 0.95 + lu * 0.38)
            base = lerp_rgb(bark_mid, bark_warm, 0.55 + 0.40 * grain)
            if v <= 4:
                base = lerp_rgb(base, bark_hi, 0.58)
            elif v >= 12:
                base = lerp_rgb(base, bark_dark, 0.62)
            if lu in (0, 11) or v in (0, 15):
                base = bark_deep
            px[u, v] = jitter(base, 4, rng)

    # 4) Wood End-Grain (24..32, 16..24)
    for v in range(16, 24):
        for u in range(24, 32):
            dx = (u - 27.5)
            dy = (v - 19.5)
            d = math.sqrt(dx * dx + dy * dy)
            ring = 0.5 + 0.5 * math.sin(d * 2.2)
            col = lerp_rgb(bark_dark, bark_warm, ring * 0.85)
            if u in (24, 31) or v in (16, 23):
                col = bark_deep
            px[u, v] = jitter(col, 3, rng)

    # 5) Leaf Sprouts (24..32, 24..32 dark & 32..40, 24..32 bright)
    for v in range(24, 32):
        for u in range(24, 32):
            lu, lv = u - 24, v - 24
            vein = abs(lu - 3.5) < 0.7 or (lu + lv) % 5 == 0
            col = lerp_rgb(leaf_deep, leaf_dark, 0.60 if not vein else 0.95)
            if lv <= 1:
                col = lerp_rgb(col, leaf_mid, 0.55)
            if lu in (0, 7) or lv in (0, 7):
                col = lerp_rgb(col, leaf_deep, 0.55)
            px[u, v] = jitter(col, 4, rng)
    for v in range(24, 32):
        for u in range(32, 40):
            lu, lv = u - 32, v - 24
            vein = abs(lu - 3.5) < 0.7
            col = lerp_rgb(leaf_dark, leaf_mid, 0.65 + (0.28 if lv <= 2 else 0.0))
            if vein:
                col = lerp_rgb(col, leaf_hi, 0.68)
            if lu in (0, 7) or lv in (0, 7):
                col = lerp_rgb(col, leaf_deep, 0.50)
            px[u, v] = jitter(col, 4, rng)

    # 6) Dark Chain Iron (36..48, 0..12 & 36..48, 12..24) - crisp metallic bevel highlights
    for v in range(12):
        for u in range(36, 48):
            lu = u - 36
            if lu in (0, 11) or v in (0, 11):
                col = iron_deep
            elif lu in (1, 2) or v in (1, 2):
                col = iron_hi
            elif lu in (9, 10) or v in (9, 10):
                col = iron_dark
            else:
                col = iron_mid
            px[u, v] = jitter(col, 3, rng)
    for v in range(12, 24):
        for u in range(36, 48):
            lu, lv = u - 36, v - 12
            if lu in (0, 11) or lv in (0, 11):
                col = iron_deep
            elif lu in (2, 3, 4):
                col = lerp_rgb(iron_mid, iron_hi, 0.78)
            else:
                col = lerp_rgb(iron_dark, iron_mid, 0.55)
            px[u, v] = jitter(col, 3, rng)

    # 7) Non-emissive dark iron/amber cap trim (48..64, 0..16)
    for v in range(16):
        for u in range(48, 64):
            lu = u - 48
            col = lerp_rgb(iron_dark, bark_dark, 0.45)
            if v in (0, 15) or lu in (0, 15):
                col = iron_deep
            elif v in (4, 5) or lu in (3, 4):
                col = lerp_rgb(col, iron_hi, 0.42)
            px[u, v] = jitter(col, 3, rng)

    # 8) Dark Beehive Entrance Hole (48..64, 16..32) - STRICTLY NON-EMISSIVE
    for v in range(16, 32):
        for u in range(48, 64):
            lu, lv = u - 48, v - 16
            d = max(abs(lu - 7.5), abs(lv - 7.5)) / 7.5
            col = lerp_rgb(hole_deep, hole_mid, d * d * 0.65)
            if d > 0.88:
                col = lerp_rgb(col, hive_deep, 0.35)
            px[u, v] = jitter(col, 2, rng)

    # 9) Hive Front Rings (0..16, 32..48) - crisp 2px alternating golden-honey skep stripes
    for v in range(32, 48):
        lv = v - 32
        stripe = (lv // 2) % 4  # 2px clean crisp bands matching concept sheet
        for u in range(16):
            cx_glow = 1.0 - abs(u - 7.5) / 8.5  # warmer glow toward center
            if stripe == 0:
                col = lerp_rgb(hive_amb, hive_org, 0.35 + 0.35 * cx_glow)
            elif stripe == 1:
                col = lerp_rgb(hive_gold, hive_hi, 0.35 + 0.45 * cx_glow)
            elif stripe == 2:
                col = lerp_rgb(hive_hi, hive_bright, 0.30 + 0.55 * cx_glow)
            else:
                col = lerp_rgb(hive_org, hive_gold, 0.35 + 0.40 * cx_glow)
            # Subtle warm amber corner shading for crisp cubic read
            if u in (0, 15):
                col = lerp_rgb(col, hive_deep, 0.55)
            elif u in (1, 14):
                col = lerp_rgb(col, hive_amb, 0.32)
            px[u, v] = jitter(col, 3, rng)

    # 10) Hive Side/Back Rings (16..32, 32..48) - matching crisp 2px horizontal stripes
    for v in range(32, 48):
        lv = v - 32
        stripe = (lv // 2) % 4
        for u in range(16, 32):
            lu = u - 16
            cx_glow = 1.0 - abs(lu - 7.5) / 8.5
            if stripe == 0:
                col = lerp_rgb(hive_deep, hive_amb, 0.45 + 0.35 * cx_glow)
            elif stripe == 1:
                col = lerp_rgb(hive_org, hive_gold, 0.40 + 0.40 * cx_glow)
            elif stripe == 2:
                col = lerp_rgb(hive_gold, hive_hi, 0.35 + 0.45 * cx_glow)
            else:
                col = lerp_rgb(hive_amb, hive_org, 0.45 + 0.35 * cx_glow)
            if lu in (0, 15):
                col = lerp_rgb(col, hive_deep, 0.58)
            px[u, v] = jitter(col, 3, rng)

    # 11) Hive Cap (32..48, 32..48) - concentric warm golden top/bottom
    for v in range(32, 48):
        for u in range(32, 48):
            lu, lv = u - 32, v - 32
            d = max(abs(lu - 7.5), abs(lv - 7.5))
            if d >= 6.5:
                col = lerp_rgb(hive_amb, hive_org, 0.35)
            elif d >= 4.0:
                col = lerp_rgb(hive_gold, hive_hi, 0.45)
            else:
                col = lerp_rgb(hive_hi, hive_bright, 0.55)
            px[u, v] = jitter(col, 3, rng)

    # 12) Glowing Honey Seam (48..64, 32..48)
    for v in range(32, 48):
        lv = v - 32
        for u in range(48, 64):
            lu = u - 48
            t = 0.5 + 0.5 * math.sin(lu * 0.65 + lv * 0.4)
            col = lerp_rgb(hive_hi, hive_bright, 0.45 + 0.45 * t)
            px[u, v] = jitter(col, 3, rng)

    # 13) Volumetric Honey Drips (0..16, 48..64) - rich orange-amber root -> glowing yellow tip
    for v in range(48, 64):
        t = (v - 48) / 15.0
        for u in range(16):
            if t < 0.28:
                col = lerp_rgb(hive_amb, hive_org, t / 0.28)
            elif t < 0.68:
                col = lerp_rgb(hive_org, hive_hi, (t - 0.28) / 0.40)
            else:
                col = lerp_rgb(hive_hi, hive_bright, (t - 0.68) / 0.32)
            if u in (0, 15) and t < 0.78:
                col = lerp_rgb(col, hive_amb, 0.48)
            if 5 <= u <= 10 and t > 0.52:
                col = lerp_rgb(col, hive_bright, 0.42)
            px[u, v] = jitter(col, 3, rng)

    # 14) Falling Honey Droplet (16..32, 48..64) - luminous yellow-gold cube
    for v in range(48, 64):
        for u in range(16, 32):
            lu, lv = u - 16, v - 48
            d = max(abs(lu - 7.5), abs(lv - 7.5)) / 7.5
            if d > 0.86:
                col = lerp_rgb(hive_org, hive_hi, 0.45)
            elif d > 0.45:
                col = lerp_rgb(hive_hi, hive_bright, 0.55)
            else:
                col = hive_bright
            px[u, v] = jitter(col, 2, rng)

    # 15) Warm Inner Glow Rim (32..48, 48..64)
    for v in range(48, 64):
        for u in range(32, 48):
            lu, lv = u - 32, v - 48
            col = lerp_rgb(hive_org, hive_hi, 0.45 + 0.45 * ((lu + lv) % 4) / 3.0)
            px[u, v] = jitter(col, 3, rng)

    # 16) Amber Beeswax Shadow Band (48..64, 48..64)
    for v in range(48, 64):
        for u in range(48, 64):
            lv = v - 48
            col = lerp_rgb(hive_deep, hive_amb, 0.50 + 0.35 * ((lv % 4) / 3.0))
            px[u, v] = jitter(col, 3, rng)

    # Build emissive mask hive_crook_e.png strictly from glowing honey rects
    for x0, y0, x1, y1, strength in EMISSIVE_RECTS:
        for v in range(y0, y1):
            for u in range(x0, x1):
                r, g, b, a = px[u, v]
                if a == 0:
                    continue
                # Soft luminance weighting so bright golden bands glow strongest
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                scale = clamp(strength * (0.55 + 0.65 * lum), 0.15, 1.0)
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

    # ── 1) SHAFT (y = -11.0 .. +20.0) — slender weathered staff, subtle step jogs, clean grip ──
    mb.add_box("shaft", "shaft_base",
               5.65, -11.0, 7.36, 6.95, -6.2, 8.64,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.62, 1.0, 1.0),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.62, 1.0, 1.0),
               uv_cap=UV_WOOD_END)
    mb.add_box("shaft", "shaft_lower_jog",
               5.95, -6.3, 7.38, 7.25, -1.0, 8.62,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.25, 1.0, 0.68),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.25, 1.0, 0.68),
               uv_cap=UV_WOOD_END)

    # Clean uninterrupted two-handed grip zone (y = -1.0 .. +11.6, ZERO branches/leaves)
    mb.add_box("shaft", "shaft_grip_clean",
               6.15, -1.0, 7.38, 7.45, 11.6, 8.62,
               uv_front=UV_WOOD_GRIP,
               uv_side=UV_WOOD_GRIP,
               uv_cap=UV_WOOD_END)

    # Upper neck with subtle natural step jog rising toward the crook shoulder
    mb.add_box("shaft", "shaft_upper_1",
               5.90, 11.4, 7.38, 7.20, 16.0, 8.62,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.30, 1.0, 0.72),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.30, 1.0, 0.72),
               uv_cap=UV_WOOD_END)
    mb.add_box("shaft", "shaft_upper_2",
               5.65, 15.8, 7.36, 6.95, 20.2, 8.64,
               uv_front=sub_uv(UV_WOOD_BARK, 0.0, 0.04, 1.0, 0.44),
               uv_side=sub_uv(UV_WOOD_BARK, 0.0, 0.04, 1.0, 0.44),
               uv_cap=UV_WOOD_END)

    # ── 2) CROOK ARCH — slender angular spiral shepherd's crook matching concept sheet ──
    crook_segs = [
        # (name, x1, y1, z1, x2, y2, z2)
        ("crook_rise",       5.35, 20.0, 7.36, 6.72, 24.4, 8.64),
        ("crook_shoulder",   5.90, 24.1, 7.36, 8.20, 26.2, 8.64),
        ("crook_top_beam",   7.85, 26.0, 7.36, 13.45, 27.4, 8.64),
        ("crook_drop_corner",12.95, 24.8, 7.36, 15.10, 26.9, 8.64),
        ("crook_drop_leg",   14.15, 22.0, 7.38, 15.60, 25.1, 8.62),
        ("crook_curl_bot",   12.00, 21.1, 7.40, 14.90, 22.5, 8.60),
        ("crook_curl_in",    11.15, 22.0, 7.42, 12.60, 23.6, 8.58),
        ("crook_curl_tip",   11.65, 23.2, 7.45, 13.10, 24.45, 8.55),
    ]
    for name, x1, y1, z1, x2, y2, z2 in crook_segs:
        mb.add_box("crook", name, x1, y1, z1, x2, y2, z2,
                   uv_front=UV_WOOD_CROOK,
                   uv_side=sub_uv(UV_WOOD_CROOK, 0.1, 0.1, 0.9, 0.9),
                   uv_cap=UV_WOOD_END)

    # ── 3) SPROUTS — axis-aligned stepped pixel-art green sprouts matching concept ──
    # Tiny neck nub leaf peeking left below crook bend
    mb.add_box("sprouts", "sprout_neck_nub",
               4.85, 18.85, 7.68, 5.70, 19.65, 8.32,
               uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)

    # Main stepped 3-voxel green sprout rising up-left from upper-left shoulder
    mb.add_box("sprouts", "sprout_l_base",
               4.65, 23.40, 7.68, 5.45, 24.30, 8.32,
               uv_front=UV_LEAF_DARK, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)
    mb.add_box("sprouts", "sprout_l_mid",
               3.95, 24.15, 7.66, 4.82, 25.05, 8.34,
               uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)
    mb.add_box("sprouts", "sprout_l_tip",
               3.25, 24.90, 7.68, 4.10, 25.75, 8.32,
               uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)

    # Tiny 2-voxel crown sprout peeking up on top-left of the crook arch
    mb.add_box("sprouts", "sprout_top_base",
               7.20, 26.15, 7.68, 7.95, 27.15, 8.32,
               uv_front=UV_LEAF_DARK, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)
    mb.add_box("sprouts", "sprout_top_tip",
               6.65, 27.05, 7.68, 7.45, 27.95, 8.32,
               uv_front=UV_LEAF_BRIGHT, uv_side=UV_LEAF_DARK, uv_cap=UV_LEAF_BRIGHT)

    # ── 4) SLIM OPEN IRON CHAIN (tight wrap on crook -> clean open link -> hive loop) ──
    hx = 12.90  # Hanging centerline centered cleanly inside crook curl
    # Thin dark iron clamp wrapping tightly around crook_curl_bot (x=12.0..14.9, y=21.1..22.5)
    mb.add_box("chain", "chain_collar_f",
               hx - 0.36, 20.95, 8.58, hx + 0.36, 22.66, 8.84,
               uv_front=UV_CHAIN_IRON, uv_side=UV_CHAIN_EDGE, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_collar_b",
               hx - 0.36, 20.95, 7.16, hx + 0.36, 22.66, 7.42,
               uv_front=UV_CHAIN_IRON, uv_side=UV_CHAIN_EDGE, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_collar_t",
               hx - 0.36, 22.44, 7.16, hx + 0.36, 22.72, 8.84,
               uv_all=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_collar_bot",
               hx - 0.36, 20.88, 7.16, hx + 0.36, 21.14, 8.84,
               uv_all=UV_CHAIN_IRON)

    # Slim open rectangular iron link (Z-Y plane, clearly hollow in 3/4 view)
    mb.add_box("chain", "chain_link_n",
               hx - 0.22, 18.85, 7.38, hx + 0.22, 20.96, 7.66,
               uv_front=UV_CHAIN_EDGE, uv_side=UV_CHAIN_IRON, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_link_s",
               hx - 0.22, 18.85, 8.34, hx + 0.22, 20.96, 8.62,
               uv_front=UV_CHAIN_EDGE, uv_side=UV_CHAIN_IRON, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_link_bot",
               hx - 0.22, 18.70, 7.38, hx + 0.22, 19.00, 8.62,
               uv_all=UV_CHAIN_IRON)

    # Small slim iron bail loop anchored into top cap of beehive lantern
    mb.add_box("chain", "chain_bail_l",
               hx - 0.56, 17.55, 7.78, hx - 0.28, 19.12, 8.22,
               uv_front=UV_CHAIN_IRON, uv_side=UV_CHAIN_EDGE, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_bail_r",
               hx + 0.28, 17.55, 7.78, hx + 0.56, 19.12, 8.22,
               uv_front=UV_CHAIN_IRON, uv_side=UV_CHAIN_EDGE, uv_cap=UV_CHAIN_EDGE)
    mb.add_box("chain", "chain_bail_top",
               hx - 0.56, 18.86, 7.78, hx + 0.56, 19.16, 8.22,
               uv_all=UV_CHAIN_EDGE)
    # Compact dark iron anchor collar on hive roof
    mb.add_box("chain", "hive_top_iron_ring",
               hx - 0.68, 17.42, 7.32, hx + 0.68, 17.78, 8.68,
               uv_front=UV_HIVE_TRIM, uv_side=UV_HIVE_TRIM, uv_cap=UV_CHAIN_IRON)

    # ── 5) CLEAN CUBIC GLOWING BEEHIVE LANTERN (y = 11.75 .. 17.50, NO lumpy ribs, NO bees) ──
    # Neat stepped top cap
    mb.add_box("lantern_hive", "hive_cap_top",
               hx - 1.32, 16.70, 6.68, hx + 1.32, 17.48, 9.32,
               uv_front=sub_uv(UV_HIVE_SIDE, 0.08, 0.0, 0.92, 0.25),
               uv_side=sub_uv(UV_HIVE_SIDE, 0.08, 0.0, 0.92, 0.25),
               uv_cap=UV_HIVE_CAP,
               emissive_light=13)

    # Clean flat-sided main cubic skep body (horizontal woven stripes come crisply from 64x64 texture!)
    mb.add_box("lantern_hive", "hive_belly_core",
               hx - 2.30, 12.65, 5.70, hx + 2.30, 16.72, 9.68,
               uv_front=UV_HIVE_FRONT,
               uv_side=UV_HIVE_SIDE,
               uv_cap=UV_HIVE_CAP,
               emissive_light=14)

    # Recessed dark entrance interior (tall arched hive doorway, STRICTLY non-emissive)
    mb.add_box("lantern_hive", "hive_entrance_dark",
               hx - 0.62, 13.75, 9.65, hx + 0.62, 15.65, 9.86,
               uv_all=UV_HIVE_HOLE)

    # Front golden wall framing left/right/top/bottom of the doorway cleanly flush with main cube
    mb.add_box("lantern_hive", "hive_front_left",
               hx - 2.30, 12.65, 9.66, hx - 0.60, 16.72, 10.30,
               uv_front=sub_uv(UV_HIVE_FRONT, 0.0, 0.0, 0.37, 1.0),
               uv_side=sub_uv(UV_HIVE_SIDE, 0.0, 0.0, 0.16, 1.0),
               uv_cap=UV_HIVE_CAP,
               emissive_light=14)
    mb.add_box("lantern_hive", "hive_front_right",
               hx + 0.60, 12.65, 9.66, hx + 2.30, 16.72, 10.30,
               uv_front=sub_uv(UV_HIVE_FRONT, 0.63, 0.0, 1.0, 1.0),
               uv_side=sub_uv(UV_HIVE_SIDE, 0.84, 0.0, 1.0, 1.0),
               uv_cap=UV_HIVE_CAP,
               emissive_light=14)
    mb.add_box("lantern_hive", "hive_front_top",
               hx - 0.62, 15.60, 9.66, hx + 0.62, 16.72, 10.30,
               uv_front=sub_uv(UV_HIVE_FRONT, 0.37, 0.0, 0.63, 0.28),
               uv_side=UV_HIVE_INNER, uv_cap=UV_HIVE_CAP,
               emissive_light=14)
    mb.add_box("lantern_hive", "hive_front_bot",
               hx - 0.62, 12.65, 9.66, hx + 0.62, 13.78, 10.30,
               uv_front=sub_uv(UV_HIVE_FRONT, 0.37, 0.72, 0.63, 1.0),
               uv_side=UV_HIVE_INNER, uv_cap=UV_HIVE_INNER,
               emissive_light=14)

    # Single clean tapered lower base step
    mb.add_box("lantern_hive", "hive_cap_bot",
               hx - 1.70, 11.75, 6.30, hx + 1.70, 12.68, 9.70,
               uv_front=sub_uv(UV_HIVE_FRONT, 0.08, 0.74, 0.92, 1.0),
               uv_side=sub_uv(UV_HIVE_SIDE, 0.08, 0.74, 0.92, 1.0),
               uv_cap=UV_HIVE_WAX_SHADE,
               emissive_light=14)

    # ── 6) VOLUMETRIC HONEY DRIPS + CENTERED FALLING DROPLET (max glow = 15) ──
    # Left front chunky honey drip
    mb.add_box("honey_drips", "drip_lf_top",
               hx - 1.25, 10.45, 8.20, hx - 0.58, 11.82, 8.88,
               uv_front=sub_uv(UV_HONEY_DRIP, 0.08, 0.0, 0.92, 0.62),
               uv_side=sub_uv(UV_HONEY_DRIP, 0.08, 0.0, 0.92, 0.62),
               uv_cap=UV_HIVE_GLOW_BAND,
               emissive_light=15)
    mb.add_box("honey_drips", "drip_lf_tip",
               hx - 1.18, 9.85, 8.27, hx - 0.65, 10.50, 8.81,
               uv_front=sub_uv(UV_HONEY_DRIP, 0.14, 0.58, 0.86, 1.0),
               uv_side=sub_uv(UV_HONEY_DRIP, 0.14, 0.58, 0.86, 1.0),
               uv_cap=UV_HONEY_DROP,
               emissive_light=15)

    # Right front chunky honey drip (slightly longer)
    mb.add_box("honey_drips", "drip_rf_top",
               hx + 0.58, 10.15, 8.15, hx + 1.25, 11.82, 8.83,
               uv_front=sub_uv(UV_HONEY_DRIP, 0.08, 0.0, 0.92, 0.62),
               uv_side=sub_uv(UV_HONEY_DRIP, 0.08, 0.0, 0.92, 0.62),
               uv_cap=UV_HIVE_GLOW_BAND,
               emissive_light=15)
    mb.add_box("honey_drips", "drip_rf_tip",
               hx + 0.65, 9.45, 8.22, hx + 1.18, 10.20, 8.76,
               uv_front=sub_uv(UV_HONEY_DRIP, 0.14, 0.58, 0.86, 1.0),
               uv_side=sub_uv(UV_HONEY_DRIP, 0.14, 0.58, 0.86, 1.0),
               uv_cap=UV_HONEY_DROP,
               emissive_light=15)

    # Smaller center-mid honey nub hanging between the two main drips
    mb.add_box("honey_drips", "drip_center_nub",
               hx - 0.34, 10.95, 7.65, hx + 0.34, 11.82, 8.35,
               uv_front=sub_uv(UV_HONEY_DRIP, 0.12, 0.0, 0.88, 0.78),
               uv_side=sub_uv(UV_HONEY_DRIP, 0.12, 0.0, 0.88, 0.78),
               uv_cap=UV_HONEY_DROP,
               emissive_light=15)

    # Crisp floating bright-yellow honey droplet cube centered straight beneath the hive
    mb.add_box("honey_drips", "drip_falling_cube",
               hx - 0.36, 8.10, 7.64, hx + 0.36, 8.82, 8.36,
               uv_all=UV_HONEY_DROP,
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

    draw.text((22, 14), "THE HIVE-CROOK - BEE QUEEN STAFF (64x64 HD VOXEL MODEL & EMISSIVE MASK)", fill=(242, 224, 155))
    draw.text((22, 31), "3/4 Hero View (Concept Angle)             Front Ortho                 Side Profile", fill=(150, 175, 202))
    draw.text((886, 56), "CLOSE-UP: Crook + Chain + Beehive Lantern (No Bees)", fill=(242, 208, 120))
    draw.text((886, 389), "NIGHT GLOW (Emissive)", fill=(248, 210, 88))
    draw.text((1107, 389), "64x64 Atlas + _e.png", fill=(165, 195, 220))

    zbuf = [-1e9] * (w * h)

    # 1) Hero 3/4 view matching concept layout
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=245, cy_px=404, center_x=9.6, center_y=9.2, scale=14.6,
                         yaw_deg=-24, pitch_deg=10, roll_deg=-14,
                         clip_box=(18, 50, 485, h - 18))

    # 2) Front orthographic view
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=595, cy_px=404, center_x=9.6, center_y=9.2, scale=14.8,
                         yaw_deg=0, pitch_deg=0, roll_deg=0,
                         clip_box=(485, 50, 735, h - 18))

    # 3) Side profile (verifies shaft/chain/hive alignment & recessed entrance)
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=798, cy_px=404, center_x=9.6, center_y=9.2, scale=14.8,
                         yaw_deg=-90, pitch_deg=0, roll_deg=0,
                         clip_box=(735, 50, 858, h - 18))

    # 4) Close-up: Crook curl, sprouts, chain links, glowing beehive entrance & dripping honey
    render_textured_view(canvas, zbuf, mb, tex,
                         cx_px=1092, cy_px=222, center_x=10.0, center_y=18.2, scale=12.6,
                         yaw_deg=-22, pitch_deg=10, roll_deg=0,
                         clip_box=(878, 76, w - 18, 363))

    # 5) Night / Dark-mode emissive preview (simulates NeoForge block_light 12-15)
    zbuf_night = [-1e9] * (w * h)
    render_textured_view(canvas, zbuf_night, mb, tex,
                         cx_px=982, cy_px=575, center_x=10.8, center_y=15.0, scale=11.0,
                         yaw_deg=-20, pitch_deg=10, roll_deg=0,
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

    # GUI hotbar slot preview (uses DISPLAY_TRANSFORMS["gui"] angles)
    draw.rectangle([1114, 558, 1206, 650], fill=(32, 38, 48), outline=(120, 140, 165), width=2)
    zbuf_gui = [-1e9] * (w * h)
    render_textured_view(canvas, zbuf_gui, mb, tex,
                         cx_px=1162, cy_px=606, center_x=9.6, center_y=9.2, scale=1.78,
                         yaw_deg=-22, pitch_deg=10, roll_deg=-32,
                         clip_box=(1116, 560, 1204, 648))
    draw.text((1218, 588), "GUI Slot", fill=(185, 205, 225))
    draw.text((1218, 606), "3D Display", fill=(140, 165, 190))
    draw.text((1114, 672), "No bees - clean grip", fill=(195, 175, 145))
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
    assert emissive_elems >= 10, f"Expected glowing honey elements, got {emissive_elems}"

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
