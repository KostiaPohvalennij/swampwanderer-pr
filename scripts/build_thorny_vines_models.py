#!/usr/bin/env python3
"""Generate 64x64 HD textures, 3D Minecraft item models, Blockbench 5.0 .bbmodel
files, and a 3D preview PNG for SwampWanderer's dual boss blades:
  - the_yellow_thorn (Left Blade - yellow swamp flowers)
  - the_pink_thorn   (Right Blade - pink lotus flowers)

Pure Python + Pillow (no numpy).
"""

import base64
import json
import math
import os
import random
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "item"
MODEL_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "models" / "item"
BBMODEL_DIR = ROOT / "bbmodels"
ARTIFACT_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46")
PREVIEW_PATH = ARTIFACT_DIR / "thorny_vines_preview.png"

ALLOWED_ANGLES = {-45, -22.5, 0, 22.5, 45}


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


def generate_texture(variant: str) -> Image.Image:
    """Create a clean 64x64 RGBA atlas for either 'yellow' or 'pink' thorn blade."""
    rng = random.Random(101 if variant == "yellow" else 202)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    # Palette constants
    iron_base = (0x35, 0x2B, 0x24)      # #352B24 rusted bog iron
    iron_dark = (0x1D, 0x17, 0x14)      # deeper fuller / shadow
    iron_mid = (0x4B, 0x3F, 0x36)       # beveled iron midtone
    iron_edge = (0x78, 0x6E, 0x66)      # honed steel edge highlight
    iron_rust = (0x6B, 0x3A, 0x22)      # oxidized bog rust streak
    toxic_dark = (0x0E, 0x6E, 0x5C)     # dark toxic teal
    toxic_mid = (0x1A, 0xBC, 0x9C)      # #1ABC9C toxic-green tip
    toxic_hi = (0x6B, 0xF2, 0xD6)       # glowing tip edge

    bark_dark = (0x17, 0x0C, 0x07)      # deep bark fissure
    bark_base = (0x2B, 0x19, 0x10)      # #2B1910 knotted swamp wood
    bark_mid = (0x42, 0x28, 0x19)       # warm bark ridge
    bark_hi = (0x59, 0x38, 0x25)        # worn wood highlight

    vine_dark = (0x0F, 0x24, 0x0D)      # shadow vine
    vine_base = (0x1E, 0x3D, 0x19)      # #1E3D19 thorny vines
    vine_hi = (0x36, 0x61, 0x2B)        # lit vine ridge
    vine_brown = (0x33, 0x2E, 0x1B)     # woody stem grain

    if variant == "yellow":
        petal_deep = (0xB8, 0x82, 0x12)
        petal_mid = (0xF4, 0xD0, 0x3F)  # #F4D03F yellow blooms
        petal_hi = (0xFF, 0xF2, 0x9C)
        core_col = (0x8A, 0x45, 0x0A)
        bud_col = (0xD6, 0xA8, 0x22)
    else:
        petal_deep = (0xA8, 0x32, 0x5E)
        petal_mid = (0xFF, 0x7C, 0xA5)  # #FF7CA5 pink lotus blooms
        petal_hi = (0xFF, 0xCE, 0xDE)
        core_col = (0xC9, 0x2A, 0x61)
        bud_col = (0xD9, 0x5B, 0x88)

    # 1) Blade front/back: u=0..16, v=0..32 (v=0 is tip, v=31 is guard base)
    for v in range(32):
        # Toxic tip factor near top of blade (v in 0..7)
        toxic_t = clamp((7.5 - v) / 6.0, 0.0, 1.0)
        for u in range(16):
            dist_center = abs(u - 7.5) / 7.5  # 0 at center, 1 at outer edge
            if dist_center < 0.24:
                # Deep central fuller groove
                col = lerp_rgb(iron_dark, iron_base, dist_center / 0.24)
            elif dist_center < 0.70:
                # Main iron flat with subtle rust blotches
                col = lerp_rgb(iron_base, iron_mid, (dist_center - 0.24) / 0.46)
                if rng.random() < 0.14 and v > 6:
                    col = lerp_rgb(col, iron_rust, rng.uniform(0.25, 0.55))
            else:
                # Honed bevel cutting edge
                col = lerp_rgb(iron_mid, iron_edge, (dist_center - 0.70) / 0.30)

            # Diagonal subtle forge scratches
            if (u + v * 2) % 13 == 0 and v > 5 and dist_center > 0.25:
                col = lerp_rgb(col, iron_edge, 0.2)

            # Toxic green tip sheen
            if toxic_t > 0.0:
                target = toxic_hi if dist_center > 0.65 or v < 2 else (toxic_mid if dist_center > 0.2 else toxic_dark)
                blend = toxic_t * (0.95 if dist_center > 0.3 else 0.70)
                col = lerp_rgb(col, target, blend)

            px[u, v] = jitter(col, 6, rng)

    # 2) Blade edge/side strip: u=16..24, v=0..32
    for v in range(32):
        toxic_t = clamp((7.5 - v) / 6.0, 0.0, 1.0)
        for u in range(16, 24):
            e = abs(u - 19.5) / 3.5
            col = lerp_rgb(iron_edge, iron_mid, e)
            if rng.random() < 0.12 and v > 7:
                col = lerp_rgb(col, iron_rust, 0.4)
            if toxic_t > 0.0:
                col = lerp_rgb(col, toxic_hi if v < 3 else toxic_mid, toxic_t * 0.9)
            px[u, v] = jitter(col, 5, rng)

    # 3) Knotted wood handle bark: u=24..36, v=0..24 (STRICTLY NO GREEN)
    for v in range(24):
        for u in range(24, 36):
            # Vertical wavy bark grain
            wave = math.sin((v * 0.42) + (u * 0.9)) * 0.5 + 0.5
            fissure = ((u - 24 + int(math.sin(v * 0.35) * 1.3)) % 4 == 0)
            if fissure:
                col = bark_dark
            elif wave > 0.72:
                col = bark_hi
            elif wave > 0.38:
                col = bark_mid
            else:
                col = bark_base
            # Add occasional dark knot ring
            if ((u - 29) ** 2 + (v - 11) ** 2) <= 5 or ((u - 31) ** 2 + (v - 18) ** 2) <= 4:
                col = lerp_rgb(col, bark_dark, 0.55)
            px[u, v] = jitter(col, 6, rng)

    # 4) Root pommel & guard branch wood: u=36..48, v=0..16 (STRICTLY NO GREEN)
    for v in range(16):
        for u in range(36, 48):
            wave = math.sin(v * 0.55 + u * 0.65) * 0.5 + 0.5
            col = bark_dark if wave < 0.25 else (bark_base if wave < 0.58 else (bark_mid if wave < 0.85 else bark_hi))
            if (u + v) % 7 == 0:
                col = lerp_rgb(col, bark_dark, 0.35)
            px[u, v] = jitter(col, 5, rng)

    # 5) Thorny vine bark: u=48..64, v=0..16
    for v in range(16):
        for u in range(48, 64):
            stripe = math.sin((u + v * 1.1) * 0.75) * 0.5 + 0.5
            if stripe < 0.22:
                col = vine_dark
            elif stripe < 0.60:
                col = vine_base
            elif stripe < 0.86:
                col = vine_hi
            else:
                col = vine_brown
            px[u, v] = jitter(col, 6, rng)

    # 6) Thorn spikes: u=48..64, v=16..24
    for v in range(16, 24):
        t = (v - 16) / 7.0
        for u in range(48, 64):
            col = lerp_rgb((0x5C, 0x45, 0x35), vine_dark, t)
            px[u, v] = jitter(col, 5, rng)

    # 7) Flower petals: u=0..16, v=36..52 (soft radial petal texture)
    for v in range(36, 52):
        for u in range(16):
            dx = (u - 7.5) / 7.5
            dy = (v - 43.5) / 7.5
            r = math.sqrt(dx * dx + dy * dy)
            if r < 0.22:
                col = core_col
            elif r < 0.68:
                col = lerp_rgb(petal_deep, petal_mid, (r - 0.22) / 0.46)
            else:
                col = lerp_rgb(petal_mid, petal_hi, clamp((r - 0.68) / 0.35, 0.0, 1.0))
            px[u, v] = jitter(col, 5, rng)

    # 8) Flower core & buds: u=16..32, v=36..52
    for v in range(36, 52):
        for u in range(16, 32):
            dx = (u - 23.5) / 7.5
            dy = (v - 43.5) / 7.5
            r = math.sqrt(dx * dx + dy * dy)
            col = lerp_rgb(core_col, bud_col, clamp(r, 0.0, 1.0))
            px[u, v] = jitter(col, 6, rng)

    # 9) Small green calyx / swamp leaves: u=32..48, v=36..52
    for v in range(36, 52):
        for u in range(32, 48):
            vein = abs(u - 39.5) < 0.8 or ((v - 36) + abs(u - 39.5)) % 5 == 0
            col = vine_hi if vein else vine_base
            if v < 39 or v > 49:
                col = vine_dark
            px[u, v] = jitter(col, 5, rng)

    # 10) Guard iron collar / bolster: u=48..64, v=36..52
    for v in range(36, 52):
        for u in range(48, 64):
            edge = abs(u - 55.5) / 7.5
            col = lerp_rgb(iron_dark, iron_mid, edge)
            if v in (36, 37, 50, 51):
                col = lerp_rgb(col, iron_edge, 0.35)
            elif rng.random() < 0.14:
                col = lerp_rgb(col, iron_rust, 0.45)
            px[u, v] = jitter(col, 5, rng)

    return img


def tex_uv(u1, v1, u2, v2):
    """Convert 64x64 pixel coords into Minecraft's [0, 16] item UV space."""
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


class ModelBuilder:
    def __init__(self, name: str):
        self.name = name
        self.elements = []
        self.groups = {}  # group_name -> list of element indices

    def add_box(
        self,
        group: str,
        x1, y1, z1, x2, y2, z2,
        uv_front, uv_side=None, uv_top=None,
        rot_angle=0, rot_axis="z", rot_origin=None,
        label=None,
    ):
        fx1, fx2 = min(x1, x2), max(x1, x2)
        fy1, fy2 = min(y1, y2), max(y1, y2)
        fz1, fz2 = min(z1, z2), max(z1, z2)
        if uv_side is None:
            uv_side = uv_front
        if uv_top is None:
            uv_top = uv_side

        faces = {
            "north": {"uv": uv_front, "texture": "#0"},
            "south": {"uv": uv_front, "texture": "#0"},
            "east":  {"uv": uv_side,  "texture": "#0"},
            "west":  {"uv": uv_side,  "texture": "#0"},
            "up":    {"uv": uv_top,   "texture": "#0"},
            "down":  {"uv": uv_top,   "texture": "#0"},
        }
        elem = {
            "name": label or f"{group}_{len(self.elements)}",
            "from": [round(fx1, 3), round(fy1, 3), round(fz1, 3)],
            "to":   [round(fx2, 3), round(fy2, 3), round(fz2, 3)],
            "faces": faces,
        }
        if rot_angle != 0:
            if rot_origin is None:
                rot_origin = [(fx1 + fx2) / 2.0, (fy1 + fy2) / 2.0, (fz1 + fz2) / 2.0]
            elem["rotation"] = {
                "origin": [round(rot_origin[0], 3), round(rot_origin[1], 3), round(rot_origin[2], 3)],
                "axis": rot_axis,
                "angle": rot_angle,
            }
        idx = len(self.elements)
        self.elements.append(elem)
        self.groups.setdefault(group, []).append(idx)
        return elem

    def add_flower(self, group: str, cx, cy, cz, scale=1.0, tilt_axis="z", tilt_angle=0, face_axis="z"):
        """Add a crisp multi-voxel swamp flower cluster (petals + core + calyx)."""
        uv_petal = tex_uv(2, 38, 14, 50)
        uv_core = tex_uv(18, 38, 30, 50)
        uv_leaf = tex_uv(34, 38, 46, 50)
        p = 0.62 * scale
        t = 0.28 * scale
        origin = [cx, cy, cz]

        if face_axis == "z":
            # Back green calyx
            self.add_box(group, cx - p * 0.85, cy - p * 0.85, cz - t * 1.15,
                         cx + p * 0.85, cy + p * 0.85, cz - t * 0.35,
                         uv_leaf, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="calyx")
            # Cross petals (vertical + horizontal)
            self.add_box(group, cx - p * 0.55, cy - p * 1.55, cz - t * 0.45,
                         cx + p * 0.55, cy + p * 1.55, cz + t * 0.45,
                         uv_petal, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="petal_v")
            self.add_box(group, cx - p * 1.55, cy - p * 0.55, cz - t * 0.40,
                         cx + p * 1.55, cy + p * 0.55, cz + t * 0.50,
                         uv_petal, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="petal_h")
            # Diagonal inner petal layer rotated 45 deg
            self.add_box(group, cx - p * 0.95, cy - p * 0.95, cz - t * 0.25,
                         cx + p * 0.95, cy + p * 0.95, cz + t * 0.55,
                         uv_petal, rot_angle=45, rot_axis="z", rot_origin=origin, label="petal_d")
            # Center core / stamen
            self.add_box(group, cx - p * 0.45, cy - p * 0.45, cz + t * 0.25,
                         cx + p * 0.45, cy + p * 0.45, cz + t * 1.05,
                         uv_core, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="core")
        else:
            # Side-facing bud/blossom along X axis
            self.add_box(group, cx - t * 0.45, cy - p * 1.2, cz - p * 0.5,
                         cx + t * 0.45, cy + p * 1.2, cz + p * 0.5,
                         uv_petal, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="side_petal_v")
            self.add_box(group, cx - t * 0.4, cy - p * 0.5, cz - p * 1.2,
                         cx + t * 0.5, cy + p * 0.5, cz + p * 1.2,
                         uv_petal, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="side_petal_h")
            self.add_box(group, cx - t * 0.85, cy - p * 0.4, cz - p * 0.4,
                         cx + t * 0.85, cy + p * 0.4, cz + p * 0.4,
                         uv_core, rot_angle=tilt_angle, rot_axis=tilt_axis, rot_origin=origin, label="side_core")


def build_blade_model(variant: str) -> ModelBuilder:
    """Construct the straight needle-blade, knotted wood handle (NO greenery!),
    floral root crossguard, and spiraling thorny vines from guard upward."""
    is_yellow = (variant == "yellow")
    mb = ModelBuilder("the_yellow_thorn" if is_yellow else "the_pink_thorn")
    cx, cz = 8.0, 8.0

    uv_bark_a = tex_uv(24, 0, 36, 24)
    uv_bark_b = tex_uv(26, 4, 34, 20)
    uv_root = tex_uv(36, 0, 48, 16)
    uv_vine = tex_uv(48, 0, 64, 16)
    uv_thorn = tex_uv(48, 16, 64, 24)
    uv_leaf = tex_uv(34, 38, 46, 50)
    uv_bud = tex_uv(18, 38, 30, 50)
    uv_collar = tex_uv(48, 36, 64, 52)

    # ── 1. KNOTTED NATURAL SWAMP WOOD HANDLE (y = -4.0 .. 4.0) — ZERO GREENERY ──
    # Thickening gradually from guard junction down to root pommel
    mb.add_box("handle", cx - 0.72, -1.6, cz - 0.68, cx + 0.72, 3.8, cz + 0.68,
               uv_bark_a, uv_bark_b, uv_root, label="grip_core")
    mb.add_box("handle", cx - 0.90, -3.4, cz - 0.86, cx + 0.90, -1.2, cz + 0.86,
               uv_bark_a, uv_root, uv_root, label="grip_flare")
    # Organic gnarled wood knots / ridges wrapping the bare bark handle
    handle_knots = [
        (-0.88, -0.4, -0.78, 0.88, 0.5, 0.78, 0),
        (-0.92, 0.9, -0.72, 0.82, 1.8, 0.82, 22.5),
        (-0.80, 2.0, -0.82, 0.88, 2.9, 0.74, -22.5),
        (-0.62, -1.3, -0.92, 0.78, -0.3, 0.88, 0),
        (-0.95, 1.4, -0.58, -0.40, 2.3, 0.58, 0),
        (0.42, -0.1, -0.55, 0.96, 0.75, 0.55, 0),
        (-0.55, 2.9, -0.88, 0.55, 3.65, 0.88, 0),
    ]
    for i, (dx1, y1, dz1, dx2, y2, dz2, ang) in enumerate(handle_knots):
        mb.add_box("handle", cx + dx1, y1, cz + dz1, cx + dx2, y2, cz + dz2,
                   uv_bark_b, uv_root, uv_root, rot_angle=ang, rot_axis="y",
                   rot_origin=[cx, (y1 + y2) / 2, cz], label=f"bark_knot_{i}")

    # Branched root pommel flaring downward (pure dark roots, NO green!)
    pommel_roots = [
        (-1.60, -5.3, -0.38, -0.35, -2.7, 0.38, 22.5, "z", [cx - 0.55, -2.9, cz]),
        (0.35, -5.45, -0.38, 1.62, -2.7, 0.38, -22.5, "z", [cx + 0.55, -2.9, cz]),
        (-0.38, -5.1, -1.55, 0.38, -2.7, -0.35, -22.5, "x", [cx, -2.9, cz - 0.55]),
        (-0.38, -5.2, 0.35, 0.38, -2.7, 1.56, 22.5, "x", [cx, -2.9, cz + 0.55]),
        (-0.36, -6.15, -0.36, 0.36, -3.2, 0.36, 0, "z", None),
        (-2.35, -5.95, -0.24, -1.15, -4.75, 0.24, 45, "z", [cx - 1.30, -4.85, cz]),
        (1.12, -6.05, -0.24, 2.38, -4.75, 0.24, -45, "z", [cx + 1.30, -4.85, cz]),
    ]
    for i, (dx1, y1, dz1, dx2, y2, dz2, ang, axis, orig) in enumerate(pommel_roots):
        mb.add_box("pommel", cx + dx1, y1, cz + dz1, cx + dx2, y2, cz + dz2,
                   uv_root, uv_bark_a, uv_bark_b, rot_angle=ang, rot_axis=axis,
                   rot_origin=orig, label=f"root_tendril_{i}")

    # ── 2. IRON BOLSTER & BRANCHED WOOD CROSSGUARD (y = 3.6 .. 5.8) ──
    mb.add_box("guard", cx - 1.35, 3.65, cz - 0.92, cx + 1.35, 4.95, cz + 0.92,
               uv_collar, uv_collar, uv_collar, label="iron_bolster")
    mb.add_box("guard", cx - 3.65, 3.95, cz - 0.62, cx + 3.65, 5.10, cz + 0.62,
               uv_root, uv_bark_a, uv_bark_b, label="guard_bar")
    # Swept root arms left & right
    mb.add_box("guard", cx - 5.25, 4.35, cz - 0.45, cx - 2.95, 5.25, cz + 0.45,
               uv_root, rot_angle=22.5, rot_axis="z", rot_origin=[cx - 3.2, 4.65, cz], label="guard_arm_l")
    mb.add_box("guard", cx + 2.95, 4.35, cz - 0.45, cx + 5.25, 5.25, cz + 0.45,
               uv_root, rot_angle=-22.5, rot_axis="z", rot_origin=[cx + 3.2, 4.65, cz], label="guard_arm_r")
    # Lower curled guard twigs
    mb.add_box("guard", cx - 4.45, 3.05, cz - 0.35, cx - 2.65, 3.85, cz + 0.35,
               uv_root, rot_angle=-22.5, rot_axis="z", rot_origin=[cx - 2.8, 3.85, cz], label="guard_curl_l")
    mb.add_box("guard", cx + 2.65, 3.05, cz - 0.35, cx + 4.45, 3.85, cz + 0.35,
               uv_root, rot_angle=22.5, rot_axis="z", rot_origin=[cx + 2.8, 3.85, cz], label="guard_curl_r")
    # Small green vine collar strictly ABOVE the handle at the guard junction
    mb.add_box("vines", cx - 1.50, 4.65, cz - 0.98, cx + 1.50, 5.35, cz + 0.98,
               uv_vine, label="guard_vine_collar")
    # Sleek upward leaf accents on guard arms
    mb.add_box("flowers", cx - 4.3, 5.15, cz - 0.14, cx - 2.9, 6.25, cz + 0.14,
               uv_leaf, rot_angle=22.5, rot_axis="z", rot_origin=[cx - 3.4, 5.2, cz], label="guard_leaf_l")
    mb.add_box("flowers", cx + 2.9, 5.15, cz - 0.14, cx + 4.3, 6.25, cz + 0.14,
               uv_leaf, rot_angle=-22.5, rot_axis="z", rot_origin=[cx + 3.4, 5.2, cz], label="guard_leaf_r")
    mb.add_box("flowers", cx - 2.1, 5.65, cz - 0.14, cx - 1.0, 6.85, cz + 0.14,
               uv_leaf, rot_angle=45, rot_axis="z", rot_origin=[cx - 1.3, 5.65, cz], label="guard_leaf_il")
    mb.add_box("flowers", cx + 1.0, 5.65, cz - 0.14, cx + 2.1, 6.85, cz + 0.14,
               uv_leaf, rot_angle=-45, rot_axis="z", rot_origin=[cx + 1.3, 5.65, cz], label="guard_leaf_ir")

    # ── 3. STRAIGHT NEEDLE-BLADE (y = 4.9 .. 28.0) with fuller & toxic tip ──
    # Segments: (y1, y2, half_width, half_thick, v1_64, v2_64)
    blade_segments = [
        (4.9,  9.5,  1.28, 0.42, 24, 32),   # ricasso / wide base
        (9.5,  14.5, 1.12, 0.38, 17, 24),   # lower blade
        (14.5, 19.5, 0.98, 0.34, 11, 17),   # mid blade
        (19.5, 23.0, 0.84, 0.30, 7,  11),   # upper taper
        (23.0, 25.0, 0.68, 0.26, 4,  7),    # toxic transition
        (25.0, 26.6, 0.48, 0.21, 2,  4),    # toxic needle taper
        (26.6, 28.0, 0.24, 0.16, 0,  2),    # sharp toxic point
    ]
    for i, (y1, y2, hw, ht, v1, v2) in enumerate(blade_segments):
        uv_f = tex_uv(1, v1, 15, v2)
        uv_s = tex_uv(16, v1, 24, v2)
        uv_t = tex_uv(18, max(0, v1), 22, min(32, v1 + 2))
        mb.add_box("blade", cx - hw, y1, cz - ht, cx + hw, y2, cz + ht,
                   uv_f, uv_s, uv_t, label=f"blade_seg_{i}")
        # Raised iron edge bevels for crisp fuller groove depth (lower 5 segments)
        if i <= 3:
            ridge_hw = hw * 0.42
            mb.add_box("blade", cx - hw, y1, cz - ht * 1.18, cx - ridge_hw, y2, cz + ht * 1.18,
                       tex_uv(11, v1, 15, v2), uv_s, uv_t, label=f"blade_bevel_l_{i}")
            mb.add_box("blade", cx + ridge_hw, y1, cz - ht * 1.18, cx + hw, y2, cz + ht * 1.18,
                       tex_uv(1, v1, 5, v2), uv_s, uv_t, label=f"blade_bevel_r_{i}")

    # Subtle blade serration teeth along rusted edges (asymmetric for lived-in boss drop look)
    serrations = [
        (-1.58, 10.6, -1.08, 11.15, 22.5),
        (1.02,  12.6, 1.54,  13.15, -22.5),
        (-1.38, 15.8, -0.92, 16.35, 22.5),
        (0.88,  17.9, 1.32,  18.42, -22.5),
        (-1.16, 20.6, -0.76, 21.10, 22.5),
    ]
    for i, (dx1, y1, dx2, y2, ang) in enumerate(serrations):
        sx = dx1 if is_yellow else -dx2
        ex = dx2 if is_yellow else -dx1
        sang = ang if is_yellow else -ang
        mb.add_box("blade", cx + sx, y1, cz - 0.16, cx + ex, y2, cz + 0.16,
                   tex_uv(16, 12, 24, 18), rot_angle=sang, rot_axis="z",
                   rot_origin=[cx + (sx + ex) / 2, (y1 + y2) / 2, cz], label=f"serration_{i}")

    # ── 4. SPIRALING THORNY VINES (STRICTLY FROM y = 5.0 UPWARD TO y = 21.6) ──
    # Two intertwined helices; mirrored phase between yellow (left) & pink (right) blade
    phase_sign = 1.0 if is_yellow else -1.0
    num_steps = 22
    y_start, y_end = 5.1, 21.6
    for strand in range(2):
        base_phase = strand * math.pi
        for s in range(num_steps):
            t = s / float(num_steps)
            y = lerp(y_start, y_end, t)
            # Blade width shrinks along y so vine hugs it tightly
            radius_x = lerp(1.56, 1.02, t)
            radius_z = lerp(0.76, 0.56, t)
            angle = base_phase + phase_sign * t * math.pi * 3.1
            vx = cx + math.cos(angle) * radius_x
            vz = cz + math.sin(angle) * radius_z
            r_box = lerp(0.30, 0.21, t)
            tilt = 22.5 if (math.cos(angle) * phase_sign > 0) else -22.5
            mb.add_box("vines", vx - r_box, y - 0.44, vz - r_box,
                       vx + r_box, y + 0.56, vz + r_box,
                       uv_vine, rot_angle=tilt, rot_axis="z",
                       rot_origin=[vx, y, vz], label=f"vine_s{strand}_{s}")

            # Small projecting thorns every ~4 steps
            if (s + strand * 2) % 4 == 1 and t < 0.92:
                tx_dir = 1.0 if vx >= cx else -1.0
                mb.add_box("vines",
                           vx + (0.05 if tx_dir > 0 else -0.82), y - 0.14, vz - 0.13,
                           vx + (0.82 if tx_dir > 0 else -0.05), y + 0.18, vz + 0.13,
                           uv_thorn, rot_angle=(22.5 * tx_dir), rot_axis="z",
                           rot_origin=[vx, y, vz], label=f"thorn_s{strand}_{s}")

    # ── 5. DENSE FLORAL CLUSTERS (GUARD + LOWER THIRD OF BLADE, y = 4.0..12.2) ──
    # Main centerpiece blossoms front & back on crossguard
    mb.add_flower("flowers", cx + (0.12 if is_yellow else -0.12), 4.78, cz + 0.96, scale=1.08, face_axis="z")
    mb.add_flower("flowers", cx + (-0.12 if is_yellow else 0.12), 4.78, cz - 0.96, scale=0.98, face_axis="z")

    # Guard wing blooms (left & right)
    mb.add_flower("flowers", cx - 2.95, 5.25, cz + 0.48, scale=0.72, tilt_angle=22.5, face_axis="z")
    mb.add_flower("flowers", cx + 3.00, 5.10, cz - 0.46, scale=0.72, tilt_angle=-22.5, face_axis="z")
    mb.add_flower("flowers", cx + (4.30 if is_yellow else -4.30), 5.32, cz + 0.08, scale=0.55, face_axis="x")
    mb.add_flower("flowers", cx + (-2.05 if is_yellow else 2.05), 4.10, cz + 0.62, scale=0.50, face_axis="z")

    # Lower-third blade blossoms clinging to the vines
    lower_blooms = [
        (1.42 * phase_sign,  7.4,  0.68, 0.68),
        (-1.35 * phase_sign, 9.2, -0.62, 0.62),
        (1.22 * phase_sign,  11.1, 0.58, 0.54),
    ]
    for dx, by, dz, sc in lower_blooms:
        mb.add_flower("flowers", cx + dx, by, cz + dz, scale=sc, face_axis="z")

    # Unopened buds on the guard & lower vine
    buds = [
        (-2.15, 6.25, 0.58, 0.36),
        (2.10,  6.00, -0.58, 0.36),
        (-1.85 * phase_sign, 8.2, 0.55, 0.32),
        (1.55 * phase_sign,  12.4, -0.45, 0.28),
        (3.85,  4.05, 0.42, 0.30),
        (-3.85, 4.10, -0.42, 0.30),
    ]
    for i, (dx, by, dz, r) in enumerate(buds):
        mb.add_box("flowers", cx + dx - r, by - r, cz + dz - r,
                   cx + dx + r, by + r * 1.35, cz + dz + r,
                   uv_bud, uv_bud, uv_bud, label=f"bud_{i}")

    return mb


DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {
        "rotation": [0, -90, 0],
        "translation": [0, 2.5, 0.8],
        "scale": [0.78, 0.78, 0.78],
    },
    "thirdperson_lefthand": {
        "rotation": [0, 90, 0],
        "translation": [0, 2.5, 0.8],
        "scale": [0.78, 0.78, 0.78],
    },
    "firstperson_righthand": {
        "rotation": [6, -90, 12],
        "translation": [1.5, 2.2, 0.8],
        "scale": [0.72, 0.72, 0.72],
    },
    "firstperson_lefthand": {
        "rotation": [6, 90, -12],
        "translation": [1.5, 2.2, 0.8],
        "scale": [0.72, 0.72, 0.72],
    },
    "gui": {
        "rotation": [0, 0, -45],
        "translation": [1.2, -1.6, 0],
        "scale": [0.58, 0.58, 0.58],
    },
    "ground": {
        "rotation": [0, 0, 90],
        "translation": [0, 2.0, 0],
        "scale": [0.55, 0.55, 0.55],
    },
    "fixed": {
        "rotation": [0, 0, -45],
        "translation": [1.2, -1.5, 0],
        "scale": [0.62, 0.62, 0.62],
    },
}


def validate_model(mb: ModelBuilder, model_json: dict, tex_img: Image.Image):
    assert tex_img.size == (64, 64), f"Expected 64x64 texture, got {tex_img.size}"
    assert tex_img.mode == "RGBA", f"Expected RGBA texture, got {tex_img.mode}"
    assert len(model_json["elements"]) > 0, "Model has no elements"

    for elem in model_json["elements"]:
        for coord in elem["from"] + elem["to"]:
            assert -16.0 <= coord <= 32.0, f"Element {elem['name']} coord out of [-16, 32]: {coord}"
        if "rotation" in elem:
            ang = elem["rotation"]["angle"]
            assert ang in ALLOWED_ANGLES, f"Invalid rotation angle {ang} on {elem['name']}"
        for face_name, face_data in elem["faces"].items():
            uv = face_data["uv"]
            assert len(uv) == 4, f"Bad UV length on {elem['name']}.{face_name}"
            for u in uv:
                assert 0.0 <= u <= 16.0, f"UV out of [0, 16] on {elem['name']}.{face_name}: {uv}"


def export_bbmodel(mb: ModelBuilder, tex_path: Path, out_path: Path):
    """Export a Blockbench 5.0 java_block .bbmodel with embedded base64 64x64 PNG."""
    raw_png = tex_path.read_bytes()
    b64_png = "data:image/png;base64," + base64.b64encode(raw_png).decode("ascii")
    tex_uuid = str(uuid.uuid4())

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

        # Convert [0, 16] MC UV to [0, 64] Blockbench UV space
        bb_faces = {}
        for fn, fd in elem["faces"].items():
            uv64 = [round(c * 4.0, 2) for c in fd["uv"]]
            bb_faces[fn] = {"uv": uv64, "texture": 0}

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
            "origin": [8, 4, 8],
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
        "resolution": {"width": 64, "height": 64},
        "elements": bb_elements,
        "outliner": outliner,
        "textures": [
            {
                "path": str(tex_path),
                "name": f"{mb.name}.png",
                "folder": "item",
                "namespace": "swampwanderer",
                "id": "0",
                "width": 64,
                "height": 64,
                "uv_width": 64,
                "uv_height": 64,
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
                "uuid": tex_uuid,
                "source": b64_png,
            }
        ],
        "display": DISPLAY_TRANSFORMS,
    }
    out_path.write_text(json.dumps(bb_data, indent=2), encoding="utf-8")


# ── Software 3D Preview Renderer (pure Python + PIL painter's algorithm) ──

def rotate_point(pt, origin, axis, angle_deg):
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    x, y, z = pt[0] - origin[0], pt[1] - origin[1], pt[2] - origin[2]
    if axis == "x":
        ny = y * c - z * s
        nz = y * s + z * c
        return (x + origin[0], ny + origin[1], nz + origin[2])
    elif axis == "y":
        nx = x * c + z * s
        nz = -x * s + z * c
        return (nx + origin[0], y + origin[1], nz + origin[2])
    else:
        nx = x * c - y * s
        ny = x * s + y * c
        return (nx + origin[0], ny + origin[1], z + origin[2])


def sample_uv_color(tex: Image.Image, uv_16):
    """Average color of a UV rect in the 64x64 texture for clean flat-shaded preview."""
    u1, v1, u2, v2 = [clamp(int(round(c * 4.0)), 0, 63) for c in uv_16]
    if u2 < u1:
        u1, u2 = u2, u1
    if v2 < v1:
        v1, v2 = v2, v1
    crop = tex.crop((u1, v1, max(u1 + 1, u2), max(v1 + 1, v2)))
    pixels = list(crop.getdata())
    if not pixels:
        return (128, 128, 128)
    r = sum(p[0] for p in pixels) // len(pixels)
    g = sum(p[1] for p in pixels) // len(pixels)
    b = sum(p[2] for p in pixels) // len(pixels)
    return (r, g, b)


def render_model_view(draw: ImageDraw.ImageDraw, mb: ModelBuilder, tex: Image.Image,
                      cx_px, cy_px, scale, yaw_deg, pitch_deg):
    light_dir = (0.42, 0.65, 0.63)
    ll = math.sqrt(sum(c * c for c in light_dir))
    light_dir = tuple(c / ll for c in light_dir)

    yaw = math.radians(yaw_deg)
    pitch = math.radians(pitch_deg)
    cyaw, syaw = math.cos(yaw), math.sin(yaw)
    cpit, spit = math.cos(pitch), math.sin(pitch)

    def proj(p):
        x, y, z = p[0] - 8.0, p[1] - 11.2, p[2] - 8.0
        rx = x * cyaw + z * syaw
        rz = -x * syaw + z * cyaw
        ry = y * cpit - rz * spit
        rz2 = y * spit + rz * cpit
        return (cx_px + rx * scale, cy_px - ry * scale, rz2)

    quads = []
    face_defs = [
        ("north", [(0,0,0), (0,1,0), (1,1,0), (1,0,0)], (0, 0, -1)),
        ("south", [(0,0,1), (1,0,1), (1,1,1), (0,1,1)], (0, 0, 1)),
        ("west",  [(0,0,0), (0,0,1), (0,1,1), (0,1,0)], (-1, 0, 0)),
        ("east",  [(1,0,0), (1,1,0), (1,1,1), (1,0,1)], (1, 0, 0)),
        ("down",  [(0,0,0), (1,0,0), (1,0,1), (0,0,1)], (0, -1, 0)),
        ("up",    [(0,1,0), (0,1,1), (1,1,1), (1,1,0)], (0, 1, 0)),
    ]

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
            pts = [corners[k] for k in idxs]
            nn = nrm
            if rot and rot["angle"] != 0:
                pts = [rotate_point(p, rot["origin"], rot["axis"], rot["angle"]) for p in pts]
                nn = rotate_point(nrm, (0, 0, 0), rot["axis"], rot["angle"])
            ppts = [proj(p) for p in pts]
            avg_z = sum(p[2] for p in ppts) / 4.0
            dot = max(0.0, nn[0] * light_dir[0] + nn[1] * light_dir[1] + nn[2] * light_dir[2])
            shade = 0.56 + 0.48 * dot
            base_rgb = sample_uv_color(tex, elem["faces"][fname]["uv"])
            col = (
                clamp(int(base_rgb[0] * shade), 0, 255),
                clamp(int(base_rgb[1] * shade), 0, 255),
                clamp(int(base_rgb[2] * shade), 0, 255),
            )
            quads.append((avg_z, [(p[0], p[1]) for p in ppts], col))

    quads.sort(key=lambda q: q[0])
    for _, poly, col in quads:
        draw.polygon(poly, fill=col)


def render_preview(builders_and_tex):
    w, h = 1120, 620
    canvas = Image.new("RGB", (w, h), (26, 31, 38))
    draw = ImageDraw.Draw(canvas)

    # Subtle blueprint grid background
    for gx in range(0, w, 32):
        draw.line([(gx, 0), (gx, h)], fill=(34, 41, 50))
    for gy in range(0, h, 32):
        draw.line([(0, gy), (w, gy)], fill=(34, 41, 50))

    draw.line([(w // 2, 0), (w // 2, h)], fill=(65, 78, 92), width=2)

    titles = [
        "THE YELLOW THORN (Left Blade) - 64x64 Voxel",
        "THE PINK THORN (Right Blade) - 64x64 Voxel",
    ]
    for idx, (mb, tex) in enumerate(builders_and_tex):
        ox = idx * (w // 2)
        draw.text((ox + 18, 16), titles[idx], fill=(235, 240, 245))
        draw.text((ox + 18, 36), "Front                  3/4 Isometric           Side", fill=(150, 165, 180))
        render_model_view(draw, mb, tex, ox + 98, 315, 13.8, yaw_deg=0, pitch_deg=0)
        render_model_view(draw, mb, tex, ox + 285, 315, 13.8, yaw_deg=34, pitch_deg=18)
        render_model_view(draw, mb, tex, ox + 462, 315, 13.8, yaw_deg=90, pitch_deg=0)

        # Mini 64x64 texture swatch at bottom corner
        swatch = tex.resize((96, 96), Image.NEAREST)
        canvas.paste(swatch, (ox + 18, h - 114), swatch)
        draw.rectangle([ox + 17, h - 115, ox + 114, h - 17], outline=(90, 105, 120))
        draw.text((ox + 124, h - 50), "64x64 Atlas", fill=(150, 165, 180))

    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def main():
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    results = []
    for variant, item_id in [("yellow", "the_yellow_thorn"), ("pink", "the_pink_thorn")]:
        tex = generate_texture(variant)
        tex_path = TEX_DIR / f"{item_id}.png"
        tex.save(tex_path, "PNG")

        mb = build_blade_model(variant)
        model_json = {
            "credit": "Generated by scripts/build_thorny_vines_models.py",
            "texture_size": [64, 64],
            "textures": {
                "0": f"swampwanderer:item/{item_id}",
                "particle": f"swampwanderer:item/{item_id}",
            },
            "elements": mb.elements,
            "display": DISPLAY_TRANSFORMS,
        }
        validate_model(mb, model_json, tex)

        model_path = MODEL_DIR / f"{item_id}.json"
        model_path.write_text(json.dumps(model_json, indent=2), encoding="utf-8")

        bb_path = BBMODEL_DIR / f"{item_id}.bbmodel"
        export_bbmodel(mb, tex_path, bb_path)

        print(f"OK {item_id}: {len(mb.elements)} cubes -> {tex_path.name}, {model_path.name}, {bb_path.name}")
        results.append((mb, tex))

    render_preview(results)
    print("ALL SELF-CHECKS PASSED.")


if __name__ == "__main__":
    main()
