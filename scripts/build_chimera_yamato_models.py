#!/usr/bin/env python3
"""Generate 64x64 HD textures, 3D Minecraft item models (with NeoForge emissive
lightning arcs), Blockbench 5.0 .bbmodel files, and a 3D preview PNG for:
  - chimera_yamato      (Two-Handed Lightning Odachi-Katana, DMC4 style)
  - chimera_yamato_saya (Matching Black Lacquered Scabbard with white sageo)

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
PREVIEW_PATH = ARTIFACT_DIR / "chimera_yamato_preview.png"
FRAMES_PREVIEW_PATH = ARTIFACT_DIR / "chimera_yamato_lightning_frames.png"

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


def tex_uv(u1, v1, u2, v2):
    """Convert 64x64 pixel coords into Minecraft's [0, 16] item UV space."""
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


def generate_yamato_texture() -> Image.Image:
    """64x64 RGBA atlas for Chimera Rider's Yamato."""
    rng = random.Random(404)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    steel_spine = (0x4D, 0x56, 0x56)     # #4D5656 dark spine
    steel_mid = (0x90, 0x94, 0x97)       # #909497 forged blade body
    steel_hamon = (0xEB, 0xF5, 0xFB)     # #EBF5FB bright hamon cutting edge
    steel_dark = (0x2E, 0x35, 0x38)

    ray_dark = (0x17, 0x20, 0x2A)        # #17202A dark ray-skin
    ray_node = (0x28, 0x35, 0x44)
    ito_white = (0xFF, 0xFF, 0xFF)       # #FFFFFF white tsuka-ito
    ito_shade = (0xD0, 0xD3, 0xD4)       # #D0D3D4 wrap fold shadow
    ito_crease = (0x99, 0xA3, 0xA4)

    bronze_hi = (0xF4, 0xD0, 0x3F)
    bronze_mid = (0xD4, 0xAC, 0x0D)      # #D4AC0D antique bronze
    bronze_dark = (0x9A, 0x7D, 0x0A)     # #9A7D0A recessed relief
    bronze_deep = (0x5C, 0x47, 0x06)

    elec_core = (0xE0, 0xFC, 0xFF)       # white-cyan hot core
    elec_bright = (0x00, 0xE5, 0xFF)     # #00E5FF electric cyan
    elec_blue = (0x29, 0xB6, 0xF6)       # #29B6F6 outer arc blue

    # 1) Blade flat (side profile): u=0..16, v=0..40
    for v in range(40):
        hamon_wave = math.sin(v * 0.65) * 1.3 + math.sin(v * 1.45) * 0.6
        hamon_x = 10.2 + hamon_wave
        for u in range(16):
            if u < 4:
                col = lerp_rgb(steel_dark, steel_spine, u / 4.0)
            elif u < hamon_x:
                t = (u - 4.0) / max(1.0, hamon_x - 4.0)
                col = lerp_rgb(steel_spine, steel_mid, t)
                if (u + v) % 9 == 0:
                    col = lerp_rgb(col, steel_hamon, 0.12)
            else:
                dist = (u - hamon_x) / max(1.0, 15.5 - hamon_x)
                col = lerp_rgb(steel_hamon, (0xFF, 0xFF, 0xFF), dist * 0.35)
                if u - hamon_x < 1.2:
                    col = lerp_rgb(col, elec_bright, 0.14)
            px[u, v] = jitter(col, 4, rng)

    # 2) Blade spine & edge strip: u=16..24, v=0..40
    for v in range(40):
        for u in range(16, 24):
            if u < 20:
                col = lerp_rgb(steel_dark, steel_spine, (u - 16) / 3.0)
            else:
                col = lerp_rgb(steel_mid, steel_hamon, (u - 20) / 3.0)
            px[u, v] = jitter(col, 4, rng)

    # 3) Tsuka handle (white diamond tsuka-ito over dark ray-skin): u=24..40, v=0..32
    for v in range(32):
        for u in range(24, 40):
            lu = u - 24
            lv = v % 8
            dx = abs(lu - 7.5) / 4.5
            dy = abs(lv - 3.5) / 3.2
            if dx + dy < 0.78:
                col = ray_node if ((lu + v) % 2 == 0 and rng.random() < 0.45) else ray_dark
            elif dx + dy < 0.96:
                col = ito_crease
            else:
                col = ito_shade if ((lu + lv) % 4 == 0) else ito_white
            px[u, v] = jitter(col, 3, rng)

    # 4) Antique bronze tsuba with relief-carved chimera/geometric motif: u=40..56, v=0..16
    for v in range(16):
        for u in range(40, 56):
            cx, cy = u - 47.5, v - 7.5
            r = math.sqrt(cx * cx + cy * cy)
            ang = math.atan2(cy, cx)
            if r > 6.6:
                col = bronze_hi if (int((ang + math.pi) * 6) % 2 == 0) else bronze_mid
            elif r > 5.0:
                col = bronze_mid if (math.sin(ang * 8.0) > 0.15) else bronze_deep
            elif r > 2.4:
                col = bronze_dark if ((u + v) % 3 == 0) else bronze_mid
            else:
                col = bronze_deep
            px[u, v] = jitter(col, 5, rng)

    # 5) Antique bronze fittings (kashira / fuchi / habaki): u=40..56, v=16..32
    for v in range(16, 32):
        for u in range(40, 56):
            band = (v - 16) in (0, 1, 14, 15)
            engraved = ((u - 40) % 4 == 0 and 4 <= (v - 16) <= 11)
            if band:
                col = bronze_hi
            elif engraved:
                col = bronze_deep
            else:
                col = lerp_rgb(bronze_dark, bronze_mid, abs((u - 47.5) / 7.5))
            px[u, v] = jitter(col, 4, rng)

    # 6) Emissive electric cyan/blue lightning arcs: u=0..24, v=44..64
    for v in range(44, 64):
        for u in range(24):
            center = abs((v - 53.5) / 9.5)
            if center < 0.25:
                col = elec_core
            elif center < 0.65:
                col = elec_bright
            else:
                col = elec_blue
            if (u * 3 + v) % 7 == 0:
                col = elec_core
            px[u, v] = jitter(col, 5, rng)

    # 7) White cord tassel / sageo accent: u=24..40, v=44..64
    for v in range(44, 64):
        for u in range(24, 40):
            col = ito_shade if ((u + v) % 3 == 0) else ito_white
            px[u, v] = jitter(col, 3, rng)

    return img


def generate_saya_texture() -> Image.Image:
    """64x64 RGBA atlas for Chimera Yamato Saya (black lacquer, bronze fittings, white sageo)."""
    rng = random.Random(505)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    lacquer_base = (0x11, 0x16, 0x1B)    # #11161B lacquered black wood
    lacquer_deep = (0x09, 0x0C, 0x10)
    lacquer_gloss = (0x26, 0x31, 0x3D)

    bronze_hi = (0xF4, 0xD0, 0x3F)
    bronze_mid = (0xD4, 0xAC, 0x0D)
    bronze_dark = (0x9A, 0x7D, 0x0A)
    bronze_deep = (0x5C, 0x47, 0x06)

    sageo_white = (0xFF, 0xFF, 0xFF)
    sageo_shade = (0xD0, 0xD3, 0xD4)
    sageo_crease = (0xA6, 0xAC, 0xAF)

    # 1) Lacquered black wood body: u=0..24, v=0..48
    for v in range(48):
        for u in range(24):
            if u in (5, 6, 17, 18):
                col = lacquer_gloss
            elif u in (0, 1, 11, 12, 22, 23):
                col = lacquer_deep
            else:
                col = lacquer_base
            px[u, v] = jitter(col, 3, rng)

    # 2) Bronze koiguchi & kojiri fittings: u=24..44, v=0..24
    for v in range(24):
        for u in range(24, 44):
            rim = v in (0, 1, 22, 23)
            carve = ((u - 24) % 4 == 0 and 5 <= v <= 18)
            if rim:
                col = bronze_hi
            elif carve:
                col = bronze_deep
            else:
                col = lerp_rgb(bronze_dark, bronze_mid, abs((u - 33.5) / 10.0))
            px[u, v] = jitter(col, 4, rng)

    # 3) Traditional white sageo cord wrap: u=24..48, v=24..48
    for v in range(24, 48):
        for u in range(24, 48):
            diag = (u + v) % 4
            if diag == 0:
                col = sageo_crease
            elif diag == 1:
                col = sageo_shade
            else:
                col = sageo_white
            px[u, v] = jitter(col, 3, rng)

    return img


def generate_lightning_strip() -> Image.Image:
    """32x256 RGBA animated sprite strip (8 frames of 32x32) with crisp cutout crackling
    electric cyan/white bolts traveling upward along the curved odachi blade."""
    frames = 8
    size = 32
    img = Image.new("RGBA", (size, size * frames), (0, 0, 0, 0))
    px = img.load()

    col_core = (0xFF, 0xFF, 0xFF, 255)
    col_cyan = (0x00, 0xE5, 0xFF, 255)
    col_blue = (0x29, 0xB6, 0xF6, 255)

    def put(x, y_local, frame_idx, col):
        if 0 <= x < size and 0 <= y_local < size:
            px[x, frame_idx * size + y_local] = col

    def draw_bolt(frame_idx, x0, y0, x1, y1, rng, bright=True):
        steps = max(abs(x1 - x0), abs(y1 - y0), 1)
        for s in range(steps + 1):
            t = s / float(steps)
            bx = int(round(lerp(x0, x1, t)))
            by = int(round(lerp(y0, y1, t)))
            # Outer blue/cyan aura pixels first (only on empty pixels)
            for ox, oy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
                nx, ny = bx + ox, by + oy
                if 0 <= nx < size and 0 <= ny < size and px[nx, frame_idx * size + ny][3] == 0:
                    put(nx, ny, frame_idx, col_cyan if bright else col_blue)
            put(bx, by, frame_idx, col_core if bright else col_cyan)

    for f in range(frames):
        rng = random.Random(700 + f * 37)
        # Main upward-surging jagged bolt (scrolls upward smoothly by 4px/frame)
        phase = f * 4
        nodes_main = []
        for k in range(7):
            ny = (31 - ((k * 5 + phase) % 32))
            nx = clamp(int(16 + math.sin((k + f * 0.85) * 1.65) * 9.5 + rng.randint(-3, 3)), 3, 28)
            nodes_main.append((ny, nx))
        nodes_main.sort(key=lambda p: p[0])

        for i in range(len(nodes_main) - 1):
            y0, x0 = nodes_main[i]
            y1, x1 = nodes_main[i + 1]
            if abs(y1 - y0) <= 10:
                draw_bolt(f, x0, y0, x1, y1, rng, bright=True)
                # Occasional jagged fork off the main bolt
                if (i + f) % 2 == 0:
                    fx = clamp(x0 + rng.choice([-6, -5, 5, 6]), 1, 30)
                    fy = clamp(y0 + rng.choice([-4, -3, 3, 4]), 1, 30)
                    draw_bolt(f, x0, y0, fx, fy, rng, bright=False)

        # Secondary counter-weaving arc on opposite edge
        nodes_sec = []
        for k in range(5):
            ny = (31 - ((k * 6 + phase + 12) % 32))
            nx = clamp(int(16 - math.sin((k + f * 0.9) * 1.4) * 10.5 + rng.randint(-2, 2)), 2, 29)
            nodes_sec.append((ny, nx))
        nodes_sec.sort(key=lambda p: p[0])
        for i in range(len(nodes_sec) - 1):
            y0, x0 = nodes_sec[i]
            y1, x1 = nodes_sec[i + 1]
            if abs(y1 - y0) <= 10:
                draw_bolt(f, x0, y0, x1, y1, rng, bright=(i % 2 == 0))

        # Crisp scattered floating sparks
        for _ in range(7):
            sx = rng.randint(2, 29)
            sy = rng.randint(1, 30)
            put(sx, sy, f, col_core if rng.random() < 0.45 else col_cyan)

    return img


class ModelBuilder:
    def __init__(self, name: str):
        self.name = name
        self.elements = []
        self.groups = {}

    def add_box(
        self,
        group: str,
        x1, y1, z1, x2, y2, z2,
        uv_front, uv_side=None, uv_top=None,
        rot_angle=0, rot_axis="x", rot_origin=None,
        emissive=False,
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
            "north": {"uv": uv_side,  "texture": "#0"},
            "south": {"uv": uv_side,  "texture": "#0"},
            "east":  {"uv": uv_front, "texture": "#0"},
            "west":  {"uv": uv_front, "texture": "#0"},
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
        if emissive:
            elem["shade"] = False
            elem["neoforge_data"] = {
                "block_light": 15,
                "sky_light": 15,
                "ambient_occlusion": False,
            }

        idx = len(self.elements)
        self.elements.append(elem)
        self.groups.setdefault(group, []).append(idx)
        return elem

    def add_ribbon(
        self,
        group: str,
        x1, y1, z1, x2, y2, z2,
        faces_dict: dict,
        label=None,
    ):
        """Add an emissive cutout lightning ribbon with explicit face subset (no z-fighting slivers)."""
        fx1, fx2 = min(x1, x2), max(x1, x2)
        fy1, fy2 = min(y1, y2), max(y1, y2)
        fz1, fz2 = min(z1, z2), max(z1, z2)
        elem = {
            "name": label or f"{group}_{len(self.elements)}",
            "from": [round(fx1, 3), round(fy1, 3), round(fz1, 3)],
            "to":   [round(fx2, 3), round(fy2, 3), round(fz2, 3)],
            "shade": False,
            "neoforge_data": {
                "block_light": 15,
                "sky_light": 15,
                "ambient_occlusion": False,
            },
            "faces": faces_dict,
        }
        idx = len(self.elements)
        self.elements.append(elem)
        self.groups.setdefault(group, []).append(idx)
        return elem


def blade_curve_z(y: float) -> float:
    """Smooth katana sori curvature along -Z as Y rises from guard (3.5) to tip (27.6)."""
    if y <= 3.5:
        return 8.0
    t = clamp((y - 3.5) / 24.1, 0.0, 1.0)
    return 8.0 - 1.85 * (t ** 1.75)


def build_yamato_model() -> ModelBuilder:
    """Two-handed DMC4 lightning odachi-katana (~36.5 voxel units total)."""
    mb = ModelBuilder("chimera_yamato")
    cx, cz = 8.0, 8.0

    uv_blade_edge = tex_uv(16, 0, 24, 40)
    uv_tsuka = tex_uv(24, 0, 40, 32)
    uv_tsuba = tex_uv(40, 0, 56, 16)
    uv_bronze = tex_uv(40, 16, 56, 32)
    uv_elec = tex_uv(0, 44, 24, 64)
    uv_cord = tex_uv(24, 44, 40, 64)

    # ── 1. ELONGATED TWO-HANDED TSUKA (y = -8.0 .. +2.0, 10 units) ──
    mb.add_box("tsuka", cx - 0.56, -7.8, cz - 0.80, cx + 0.56, 1.5, cz + 0.80,
               uv_tsuka, uv_tsuka, uv_bronze, label="tsuka_core")
    for i in range(6):
        wy = -7.0 + i * 1.45
        mb.add_box("tsuka", cx - 0.62, wy, cz - 0.85, cx + 0.62, wy + 0.62, cz + 0.85,
                   tex_uv(24, (i * 4) % 24, 40, ((i * 4) % 24) + 8),
                   tex_uv(24, 0, 40, 8), uv_cord, label=f"tsuka_ito_band_{i}")

    mb.add_box("tsuka", cx - 0.68, -8.65, cz - 0.92, cx + 0.68, -7.75, cz + 0.92,
               uv_bronze, uv_bronze, uv_bronze, label="kashira_pommel")
    mb.add_box("tsuka", cx - 0.24, -9.15, cz - 0.24, cx + 0.24, -8.60, cz + 0.24,
               uv_bronze, label="kashira_ring")
    mb.add_box("tsuka", cx - 0.20, -10.10, cz - 0.55, cx + 0.20, -8.95, cz - 0.15,
               uv_cord, rot_angle=22.5, rot_axis="x", rot_origin=[cx, -8.95, cz - 0.25], label="pommel_tassel_a")
    mb.add_box("tsuka", cx - 0.18, -9.95, cz + 0.10, cx + 0.18, -8.95, cz + 0.48,
               uv_cord, rot_angle=-22.5, rot_axis="x", rot_origin=[cx, -8.95, cz + 0.20], label="pommel_tassel_b")

    mb.add_box("tsuka", cx - 0.68, 1.40, cz - 0.92, cx + 0.68, 2.08, cz + 0.92,
               uv_bronze, uv_bronze, uv_bronze, label="fuchi_collar")

    # ── 2. ANTIQUE BRONZE TSUBA & HABAKI ──
    mb.add_box("tsuba", cx - 1.55, 2.05, cz - 1.95, cx + 1.55, 2.55, cz + 1.95,
               uv_bronze, uv_bronze, uv_tsuba, label="tsuba_core")
    mb.add_box("tsuba", cx - 1.95, 2.08, cz - 1.45, cx + 1.95, 2.52, cz + 1.45,
               uv_bronze, uv_bronze, uv_tsuba, label="tsuba_width")
    mb.add_box("tsuba", cx - 1.45, 2.06, cz - 1.65, cx + 1.45, 2.54, cz + 1.65,
               uv_bronze, uv_bronze, uv_tsuba, rot_angle=45, rot_axis="y",
               rot_origin=[cx, 2.30, cz], label="tsuba_oct")
    mb.add_box("tsuba", cx - 0.55, 1.96, cz - 2.08, cx + 0.55, 2.64, cz - 1.75,
               uv_bronze, label="tsuba_crest_n")
    mb.add_box("tsuba", cx - 0.55, 1.96, cz + 1.75, cx + 0.55, 2.64, cz + 2.08,
               uv_bronze, label="tsuba_crest_s")
    mb.add_box("tsuba", cx - 0.42, 2.55, cz - 0.82, cx + 0.42, 3.65, cz + 0.82,
               uv_bronze, uv_bronze, uv_bronze, label="habaki")

    # ── 3. EXTRA-LONG CURVED ODACHI BLADE (y = 3.5 .. 27.6) ──
    num_seg = 12
    y_min, y_max = 3.5, 25.4
    for i in range(num_seg):
        t0 = i / float(num_seg)
        t1 = (i + 1) / float(num_seg)
        y0 = lerp(y_min, y_max, t0)
        y1 = lerp(y_min, y_max, t1)
        zc = blade_curve_z((y0 + y1) / 2.0)
        half_w = lerp(0.76, 0.58, t0)
        half_t = lerp(0.24, 0.16, t0)
        v1 = int(lerp(36, 4, t1))
        v2 = int(lerp(40, 8, t0))
        mb.add_box("blade", cx - half_t, y0 - 0.08, zc - half_w,
                   cx + half_t, y1 + 0.08, zc + half_w * 0.55,
                   tex_uv(0, v1, 11, v2), tex_uv(16, v1, 20, v2), uv_blade_edge,
                   label=f"blade_body_{i}")
        mb.add_box("blade", cx - half_t * 0.52, y0 - 0.08, zc + half_w * 0.45,
                   cx + half_t * 0.52, y1 + 0.08, zc + half_w * 1.05,
                   tex_uv(10, v1, 16, v2), tex_uv(20, v1, 24, v2), uv_blade_edge,
                   label=f"blade_hamon_{i}")

    z_tip1 = blade_curve_z(25.9)
    z_tip2 = blade_curve_z(27.0)
    mb.add_box("blade", cx - 0.14, 25.3, z_tip1 - 0.52, cx + 0.14, 26.5, z_tip1 + 0.45,
               tex_uv(2, 2, 16, 6), tex_uv(20, 2, 24, 6), uv_blade_edge, label="kissaki_base")
    mb.add_box("blade", cx - 0.10, 26.4, z_tip2 - 0.44, cx + 0.10, 27.6, z_tip2 + 0.18,
               tex_uv(6, 0, 16, 3), tex_uv(20, 0, 24, 3), uv_blade_edge,
               rot_angle=-22.5, rot_axis="x", rot_origin=[cx, 26.4, z_tip2 - 0.30], label="kissaki_point")

    # ── 4. ANIMATED EMISSIVE LIGHTNING RIBBONS (#1 = 8-frame .png.mcmeta strip) ──
    # Curved cutout energy planes hugging both sides + edge/spine of the odachi blade
    num_rib = 6
    for i in range(num_rib):
        t0 = i / float(num_rib)
        t1 = (i + 1) / float(num_rib)
        y0 = lerp(3.7, 27.1, t0)
        y1 = lerp(3.7, 27.1, t1)
        zc = blade_curve_z((y0 + y1) / 2.0)
        half_w = lerp(0.76, 0.48, t0)
        half_t = lerp(0.24, 0.14, t0)

        # Alternate horizontal mirror across segments so lightning arcs weave continuously
        uv_side = [0, 0, 16, 16] if (i % 2 == 0) else [16, 0, 0, 16]
        uv_cross = [16, 0, 0, 16] if (i % 2 == 0) else [0, 0, 16, 16]

        # Left (-X) and Right (+X) side crackling planes spanning slightly past spine & hamon
        side_faces = {
            "east": {"uv": uv_side, "texture": "#1"},
            "west": {"uv": uv_side, "texture": "#1"},
        }
        mb.add_ribbon("lightning",
                      cx - half_t - 0.14, y0, zc - half_w - 0.62,
                      cx - half_t - 0.12, y1, zc + half_w + 0.62,
                      side_faces, label=f"lightning_side_l_{i}")
        mb.add_ribbon("lightning",
                      cx + half_t + 0.12, y0, zc - half_w - 0.62,
                      cx + half_t + 0.14, y1, zc + half_w + 0.62,
                      side_faces, label=f"lightning_side_r_{i}")

        # Perpendicular spine/edge cross-ribbon for 3D volume from edge-on angles
        cross_faces = {
            "north": {"uv": uv_cross, "texture": "#1"},
            "south": {"uv": uv_cross, "texture": "#1"},
        }
        mb.add_ribbon("lightning",
                      cx - 0.62, y0, zc - 0.01,
                      cx + 0.62, y1, zc + 0.01,
                      cross_faces, label=f"lightning_cross_{i}")

    return mb


def build_saya_model() -> ModelBuilder:
    """Matching black lacquered scabbard (chimera_yamato_saya) with bronze fittings & white sageo."""
    mb = ModelBuilder("chimera_yamato_saya")
    cx = 8.0

    uv_lacquer = tex_uv(0, 0, 24, 48)
    uv_bronze = tex_uv(24, 0, 44, 24)
    uv_sageo = tex_uv(24, 24, 48, 48)

    z0 = blade_curve_z(2.8)
    mb.add_box("fittings", cx - 0.62, 2.2, z0 - 1.15, cx + 0.62, 3.55, z0 + 1.15,
               uv_bronze, uv_bronze, uv_bronze, label="koiguchi")

    num_seg = 12
    for i in range(num_seg):
        t0 = i / float(num_seg)
        t1 = (i + 1) / float(num_seg)
        y0 = lerp(3.5, 27.0, t0)
        y1 = lerp(3.5, 27.0, t1)
        zc = blade_curve_z((y0 + y1) / 2.0)
        hw = lerp(1.18, 0.98, t0)
        ht = lerp(0.66, 0.56, t0)
        mb.add_box("saya_body", cx - ht, y0 - 0.08, zc - hw,
                   cx + ht, y1 + 0.08, zc + hw,
                   uv_lacquer, uv_lacquer, uv_lacquer, label=f"saya_seg_{i}")

    z_end = blade_curve_z(27.5)
    mb.add_box("fittings", cx - 0.54, 26.9, z_end - 0.92, cx + 0.54, 28.35, z_end + 0.92,
               uv_bronze, uv_bronze, uv_bronze, label="kojiri")

    z_sg = blade_curve_z(8.0)
    for i in range(4):
        sy = 6.3 + i * 0.82
        mb.add_box("sageo", cx - 0.66, sy, z_sg - 1.16, cx + 0.66, sy + 0.55, z_sg + 1.16,
                   uv_sageo, uv_sageo, uv_sageo, label=f"sageo_wrap_{i}")
    mb.add_box("sageo", cx + 0.55, 7.2, z_sg - 0.55, cx + 1.18, 8.6, z_sg + 0.55,
               uv_sageo, uv_sageo, uv_sageo, label="sageo_knot")
    mb.add_box("sageo", cx + 0.68, 4.4, z_sg - 0.38, cx + 1.06, 7.4, z_sg + 0.06,
               uv_sageo, rot_angle=22.5, rot_axis="x", rot_origin=[cx + 0.85, 7.2, z_sg], label="sageo_tail_a")
    mb.add_box("sageo", cx + 0.68, 4.8, z_sg + 0.06, cx + 1.06, 7.4, z_sg + 0.46,
               uv_sageo, rot_angle=-22.5, rot_axis="x", rot_origin=[cx + 0.85, 7.2, z_sg], label="sageo_tail_b")

    return mb


# Calibrated to match Epic Fight's uchigatana & uchigatana_sheath exact 3D hand vectors
# with rotY = 180 so the curved cutting edge (hamon) faces DOWN / FORWARD.
YAMATO_DISPLAY = {
    "thirdperson_righthand": {
        "rotation": [-10, 180, 0],
        "translation": [0, 6.25, -0.15],
        "scale": [0.85, 0.85, 0.85],
    },
    "thirdperson_lefthand": {
        "rotation": [-10, 180, 0],
        "translation": [0, 6.25, -0.15],
        "scale": [0.85, 0.85, 0.85],
    },
    "firstperson_righthand": {
        "rotation": [20, 180, 0],
        "translation": [1.13, 3.6, -0.9],
        "scale": [0.85, 0.85, 0.85],
    },
    "firstperson_lefthand": {
        "rotation": [20, 180, 0],
        "translation": [1.13, 3.6, -0.9],
        "scale": [0.85, 0.85, 0.85],
    },
    "gui": {
        "rotation": [90, 45, -90],
        "translation": [-0.2, -0.5, 0],
        "scale": [0.50, 0.50, 0.50],
    },
    "ground": {
        "rotation": [0, 0, 90],
        "translation": [0, 2.0, 0],
        "scale": [0.55, 0.55, 0.55],
    },
    "fixed": {
        "rotation": [90, 45, -90],
        "translation": [-0.2, -0.5, 0],
        "scale": [0.55, 0.55, 0.55],
    },
}

SAYA_DISPLAY = {
    "thirdperson_righthand": {
        "rotation": [-171.0, 180, 0],
        "translation": [-0.11, -3.50, -0.18],
        "scale": [0.85, 0.85, 0.85],
    },
    "thirdperson_lefthand": {
        "rotation": [-171.0, 180, 0],
        "translation": [-0.11, -3.50, -0.18],
        "scale": [0.85, 0.85, 0.85],
    },
    "gui": {
        "rotation": [90, 45, -90],
        "translation": [-0.2, -0.5, 0],
        "scale": [0.50, 0.50, 0.50],
    },
    "fixed": {
        "rotation": [90, 45, -90],
        "translation": [-0.2, -0.5, 0],
        "scale": [0.55, 0.55, 0.55],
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


def export_bbmodel(mb: ModelBuilder, tex_path: Path, display: dict, out_path: Path, extra_tex_path: Path = None):
    """Export Blockbench 5.0 java_block .bbmodel with embedded base64 PNG texture(s)."""
    raw_png = tex_path.read_bytes()
    b64_png = "data:image/png;base64," + base64.b64encode(raw_png).decode("ascii")
    tex_uuid = str(uuid.uuid4())

    bb_textures = [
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
    ]
    if extra_tex_path is not None:
        raw_extra = extra_tex_path.read_bytes()
        b64_extra = "data:image/png;base64," + base64.b64encode(raw_extra).decode("ascii")
        bb_textures.append({
            "path": str(extra_tex_path),
            "name": extra_tex_path.name,
            "folder": "item",
            "namespace": "swampwanderer",
            "id": "1",
            "width": 32,
            "height": 256,
            "uv_width": 32,
            "uv_height": 32,
            "particle": False,
            "layers_enabled": False,
            "sync_to_project": "",
            "render_mode": "default",
            "render_sides": "auto",
            "frame_time": 2,
            "frame_order_type": "loop",
            "frame_order": "",
            "frame_interpolate": False,
            "visible": True,
            "internal": True,
            "saved": True,
            "uuid": str(uuid.uuid4()),
            "source": b64_extra,
        })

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
            tex_idx = 1 if fd["texture"] == "#1" else 0
            uv_scale = 2.0 if tex_idx == 1 else 4.0
            bb_faces[fn] = {"uv": [round(c * uv_scale, 2) for c in fd["uv"]], "texture": tex_idx}

        is_emissive = "neoforge_data" in elem
        bb_elements.append({
            "name": elem["name"],
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "light_emission": 15 if is_emissive else 0,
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
            "origin": [8, 2, 8],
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
        "textures": bb_textures,
        "display": display,
    }
    out_path.write_text(json.dumps(bb_data, indent=2), encoding="utf-8")


# ── Software 3D Preview Renderer ──

def rotate_point(pt, origin, axis, angle_deg):
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    x, y, z = pt[0] - origin[0], pt[1] - origin[1], pt[2] - origin[2]
    if axis == "x":
        return (x + origin[0], y * c - z * s + origin[1], y * s + z * c + origin[2])
    elif axis == "y":
        return (x * c + z * s + origin[0], y + origin[1], -x * s + z * c + origin[2])
    else:
        return (x * c - y * s + origin[0], x * s + y * c + origin[1], z + origin[2])


def sample_uv_color(tex: Image.Image, uv_16):
    u1, v1, u2, v2 = [clamp(int(round(c * 4.0)), 0, 63) for c in uv_16]
    if u2 < u1:
        u1, u2 = u2, u1
    if v2 < v1:
        v1, v2 = v2, v1
    crop = tex.crop((u1, v1, max(u1 + 1, u2), max(v1 + 1, v2)))
    pixels = list(crop.get_flattened_data())
    if not pixels:
        return (128, 128, 128)
    return (
        sum(p[0] for p in pixels) // len(pixels),
        sum(p[1] for p in pixels) // len(pixels),
        sum(p[2] for p in pixels) // len(pixels),
    )


def render_model_view(draw: ImageDraw.ImageDraw, mb: ModelBuilder, tex: Image.Image,
                      cx_px, cy_px, scale, yaw_deg, pitch_deg):
    light_dir = (0.45, 0.62, 0.64)
    ll = math.sqrt(sum(c * c for c in light_dir))
    light_dir = tuple(c / ll for c in light_dir)

    yaw, pitch = math.radians(yaw_deg), math.radians(pitch_deg)
    cyaw, syaw = math.cos(yaw), math.sin(yaw)
    cpit, spit = math.cos(pitch), math.sin(pitch)

    def proj(p):
        x, y, z = p[0] - 8.0, p[1] - 9.2, p[2] - 8.0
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
        is_emissive = "neoforge_data" in elem
        for fname, idxs, nrm in face_defs:
            if fname not in elem["faces"]:
                continue
            pts = [corners[k] for k in idxs]
            nn = nrm
            if rot and rot["angle"] != 0:
                pts = [rotate_point(p, rot["origin"], rot["axis"], rot["angle"]) for p in pts]
                nn = rotate_point(nrm, (0, 0, 0), rot["axis"], rot["angle"])
            ppts = [proj(p) for p in pts]
            avg_z = sum(p[2] for p in ppts) / 4.0
            if elem["faces"][fname]["texture"] == "#1":
                # Skip solid fill for transparent cutout animated lightning in flat preview
                continue
            base_rgb = sample_uv_color(tex, elem["faces"][fname]["uv"])
            if is_emissive:
                col = base_rgb
            else:
                dot = max(0.0, nn[0] * light_dir[0] + nn[1] * light_dir[1] + nn[2] * light_dir[2])
                shade = 0.56 + 0.48 * dot
                col = (
                    clamp(int(base_rgb[0] * shade), 0, 255),
                    clamp(int(base_rgb[1] * shade), 0, 255),
                    clamp(int(base_rgb[2] * shade), 0, 255),
                )
            quads.append((avg_z, [(p[0], p[1]) for p in ppts], col))

    quads.sort(key=lambda q: q[0])
    for _, poly, col in quads:
        draw.polygon(poly, fill=col)


def render_preview(yamato_pair, saya_pair):
    w, h = 1120, 640
    canvas = Image.new("RGB", (w, h), (18, 22, 29))
    draw = ImageDraw.Draw(canvas)

    for gx in range(0, w, 32):
        draw.line([(gx, 0), (gx, h)], fill=(26, 32, 42))
    for gy in range(0, h, 32):
        draw.line([(0, gy), (w, gy)], fill=(26, 32, 42))
    draw.line([(w // 2, 0), (w // 2, h)], fill=(58, 72, 92), width=2)

    specs = [
        ("CHIMERA RIDER'S YAMATO (64x64 HD + Emissive Lightning)", yamato_pair),
        ("CHIMERA YAMATO SAYA (Black Lacquer Scabbard + White Sageo)", saya_pair),
    ]
    for idx, (title, (mb, tex)) in enumerate(specs):
        ox = idx * (w // 2)
        draw.text((ox + 18, 16), title, fill=(230, 244, 255))
        draw.text((ox + 18, 36), "Side Profile             3/4 Isometric           Edge View", fill=(140, 165, 190))
        render_model_view(draw, mb, tex, ox + 108, 330, 12.6, yaw_deg=90, pitch_deg=0)
        render_model_view(draw, mb, tex, ox + 295, 330, 12.6, yaw_deg=56, pitch_deg=16)
        render_model_view(draw, mb, tex, ox + 462, 330, 12.6, yaw_deg=0, pitch_deg=0)

        swatch = tex.resize((96, 96), Image.NEAREST)
        canvas.paste(swatch, (ox + 18, h - 114), swatch)
        draw.rectangle([ox + 17, h - 115, ox + 114, h - 17], outline=(80, 105, 130))
        draw.text((ox + 124, h - 48), "64x64 Atlas", fill=(140, 165, 190))

    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def render_lightning_frames_preview(strip: Image.Image):
    """Render all 8 frames of the 32x256 animated lightning strip side-by-side."""
    scale = 4
    fw = 32 * scale
    pad = 12
    w = 8 * (fw + pad) + pad
    h = fw + 48
    canvas = Image.new("RGB", (w, h), (16, 20, 28))
    draw = ImageDraw.Draw(canvas)
    draw.text((pad, 10), "CHIMERA YAMATO — 8-Frame Animated Cutout Lightning (.png.mcmeta, frametime=2 / 10 FPS)", fill=(200, 240, 255))
    for f in range(8):
        x0 = pad + f * (fw + pad)
        y0 = 32
        draw.rectangle([x0 - 1, y0 - 1, x0 + fw, y0 + fw], fill=(28, 34, 44), outline=(60, 80, 105))
        frame_img = strip.crop((0, f * 32, 32, (f + 1) * 32)).resize((fw, fw), Image.NEAREST)
        canvas.paste(frame_img, (x0, y0), frame_img)
        draw.text((x0 + 4, y0 + fw - 14), f"F{f+1}", fill=(160, 220, 255))
    ARTIFACT_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(FRAMES_PREVIEW_PATH, "PNG")
    print(f"FRAMES_PREVIEW: {FRAMES_PREVIEW_PATH}")


def main():
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    # Generate 8-frame animated lightning strip + .png.mcmeta
    lightning_strip = generate_lightning_strip()
    assert lightning_strip.size == (32, 256), f"Expected 32x256 lightning strip, got {lightning_strip.size}"
    assert lightning_strip.height % lightning_strip.width == 0
    lightning_tex_path = TEX_DIR / "chimera_yamato_lightning.png"
    lightning_strip.save(lightning_tex_path, "PNG")

    mcmeta_obj = {"animation": {"frametime": 2, "interpolate": False}}
    mcmeta_path = TEX_DIR / "chimera_yamato_lightning.png.mcmeta"
    mcmeta_path.write_text(json.dumps(mcmeta_obj, indent=2), encoding="utf-8")
    parsed_mcmeta = json.loads(mcmeta_path.read_text(encoding="utf-8"))
    assert parsed_mcmeta["animation"]["frametime"] == 2
    render_lightning_frames_preview(lightning_strip)

    pairs = []
    for item_id, tex_fn, model_fn, disp, has_lightning in [
        ("chimera_yamato", generate_yamato_texture, build_yamato_model, YAMATO_DISPLAY, True),
        ("chimera_yamato_saya", generate_saya_texture, build_saya_model, SAYA_DISPLAY, False),
    ]:
        tex = tex_fn()
        tex_path = TEX_DIR / f"{item_id}.png"
        tex.save(tex_path, "PNG")

        mb = model_fn()
        textures_map = {
            "0": f"swampwanderer:item/{item_id}",
            "particle": f"swampwanderer:item/{item_id}",
        }
        model_json = {
            "credit": "Generated by scripts/build_chimera_yamato_models.py",
            "texture_size": [64, 64],
            "textures": textures_map,
            "elements": mb.elements,
            "display": disp,
        }
        if has_lightning:
            textures_map["1"] = "swampwanderer:item/chimera_yamato_lightning"
            model_json["render_type"] = "minecraft:cutout"
            model_json["overrides"] = [
                {
                    "predicate": {"swampwanderer:sheathed": 1.0},
                    "model": f"swampwanderer:item/{item_id}_sheathed",
                }
            ]

            hidden_indices = set(mb.groups.get("lightning", [])) | set(mb.groups.get("blade", []))
            sheathed_elements = [e for idx, e in enumerate(mb.elements) if idx not in hidden_indices]
            sheathed_json = {
                "credit": "Generated by scripts/build_chimera_yamato_models.py (sheathed, hilt & tsuba only)",
                "texture_size": [64, 64],
                "textures": {
                    "0": f"swampwanderer:item/{item_id}",
                    "particle": f"swampwanderer:item/{item_id}",
                },
                "elements": sheathed_elements,
                "display": disp,
            }
            validate_model(mb, sheathed_json, tex)
            sheathed_path = MODEL_DIR / f"{item_id}_sheathed.json"
            sheathed_path.write_text(json.dumps(sheathed_json, indent=2), encoding="utf-8")
            print(f"OK {item_id}_sheathed: {len(sheathed_elements)} cubes -> {sheathed_path.name}")

        validate_model(mb, model_json, tex)

        model_path = MODEL_DIR / f"{item_id}.json"
        model_path.write_text(json.dumps(model_json, indent=2), encoding="utf-8")

        bb_path = BBMODEL_DIR / f"{item_id}.bbmodel"
        export_bbmodel(mb, tex_path, disp, bb_path, extra_tex_path=lightning_tex_path if has_lightning else None)

        print(f"OK {item_id}: {len(mb.elements)} cubes -> {tex_path.name}, {model_path.name}, {bb_path.name}")
        pairs.append((mb, tex))

    render_preview(pairs[0], pairs[1])
    print("ALL SELF-CHECKS PASSED.")


if __name__ == "__main__":
    main()
