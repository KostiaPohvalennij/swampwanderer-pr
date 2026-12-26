#!/usr/bin/env python3
"""Generate concept-faithful Stage 2/3/4 Forgotten Swamp Wanderer 64x64 GeckoLib model + Blockbench 5.0 .bbmodel:
  - src/main/resources/assets/swampwanderer/geo/entity/forgotten_swamp_wanderer.geo.json
  - src/main/resources/assets/swampwanderer/textures/entity/forgotten_swamp_wanderer.png          (64x64 RGBA)
  - src/main/resources/assets/swampwanderer/textures/entity/forgotten_swamp_wanderer_glowmask.png (64x64 RGBA)
  - bbmodels/forgotten_swamp_wanderer.bbmodel                                                     (Blockbench 5.0)
  - <scratch_dir>/forgotten_swamp_wanderer_preview.png                                            (multi-angle render)

Key fixes vs v2:
  - Organic interlocking bark plates, dark fissures, cracks & wood knots (zero straight sine pinstripes)
  - Voxel-proportional UVs (~1.15 texels/unit) with per-cube offsets for crisp Minecraft pixel-art bark
  - Glowing crimson heart-root moved into `torso` (idle animation scales `chest_roots` to [0,0,0]!)
  - A-frame arms & legs (outward shoulder angle, wide-set knees, vertical shins, 5-way splayed buttress roots)
  - Slimmer, sharper, wider dead-wood antlers (1.0-1.7 thick)
  - `dagger_rose` & `dagger_amber` empty locators kept at rot=(0,0,0); PoseStack in ForgottenSwampWandererRenderer.java orients real Twin Bog-Iron Fangs
"""

import base64
import json
import math
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
GEO_PATH = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "geo" / "entity" / "forgotten_swamp_wanderer.geo.json"
TEX_PATH = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "entity" / "forgotten_swamp_wanderer.png"
GLOW_PATH = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "entity" / "forgotten_swamp_wanderer_glowmask.png"
BBMODEL_PATH = ROOT / "bbmodels" / "forgotten_swamp_wanderer.bbmodel"
SCRATCH_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\scratch")
PREVIEW_PATH = SCRATCH_DIR / "forgotten_swamp_wanderer_preview.png"

TEX = 64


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


def tri_lerp_rgb(c_lo, c_mid, c_hi, t, a=255):
    t = clamp(t, 0.0, 1.0)
    if t < 0.5:
        return lerp_rgb(c_lo, c_mid, t * 2.0, a)
    return lerp_rgb(c_mid, c_hi, (t - 0.5) * 2.0, a)


def _hash2(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) ^ 0x5BF03635
    n = (n ^ (n >> 13)) * 1274126177
    return ((n ^ (n >> 16)) & 0xFF) / 255.0


# 64x64 Texture Atlas Layout
UV_BARK = (0, 0, 24, 32)
UV_MASK = (24, 0, 44, 24)
UV_MOSS = (44, 0, 64, 24)
UV_HEART = (0, 32, 16, 48)
UV_RIB = (16, 32, 32, 48)
UV_FUNGI = (32, 32, 48, 48)
UV_MOSS_FRINGE = (48, 32, 64, 48)
UV_MOSS_FRINGE_ALT = (0, 48, 16, 64)
UV_MOSS_TRIM = (16, 48, 32, 64)
UV_ROOT_DARK = (32, 48, 48, 64)
UV_ANTLER = (48, 48, 64, 64)
UV_CLEAR = (48, 46, 50, 48)  # 2x2 guaranteed alpha=0 corner inside UV_MOSS_FRINGE


def _paint_organic_bark(px, x0, y0, w, h, c_lo, c_mid, c_hi, seed=11, moss_top=False):
    """Paint interlocking staggered tree-bark plates with irregular vertical/cross fissures and wood knots."""
    # Precompute staggered plate grid: irregular column widths 4..6, staggered row heights 5..9
    plate_id = [[0] * w for _ in range(h)]
    # Hand-crafted staggered fissures (organic branching cracks instead of parallel sine stripes!)
    col_breaks = []
    cx = 0
    while cx < w:
        step = 3 + int(_hash2(cx, seed, 1) * 3)  # 3, 4, or 5 px wide plates
        col_breaks.append(cx)
        cx += step
    for y in range(h):
        for x in range(w):
            # Subtle meandering drift per column break so cracks wobble like real oak bark
            best_col = 0
            for ci, bx in enumerate(col_breaks):
                drift = int(round((_hash2(ci, y // 4, seed + 3) - 0.5) * 1.8))
                if x >= bx + drift:
                    best_col = ci
            row_off = int(_hash2(best_col, seed, 5) * 7)
            row_id = (y + row_off) // 7
            plate_id[y][x] = best_col * 31 + row_id

    knots = [
        (int(w * 0.30), int(h * 0.38), 1.7),
        (int(w * 0.72), int(h * 0.72), 1.5),
    ]

    for y in range(h):
        for x in range(w):
            pid = plate_id[y][x]
            base = 0.34 + _hash2(pid, 1, seed + 7) * 0.34
            # Check neighbors to carve dark organic fissures & crisp sunlit left/top bevels
            is_v_crack = (x > 0 and plate_id[y][x - 1] != pid) or (x + 1 < w and plate_id[y][x + 1] != pid and _hash2(x, y, seed + 9) > 0.45)
            is_h_crack = (y > 0 and plate_id[y - 1][x] != pid and _hash2(x, y, seed + 13) > 0.32)
            is_hi_edge = (x > 0 and plate_id[y][x - 1] != pid and x + 1 < w and plate_id[y][x + 1] == pid)
            # Subtle internal dark bark flecks (softer, less noisy than v3)
            fleck = -0.11 if (_hash2(x, y, seed + 17) > 0.90) else 0.0
            lite = 0.10 if (_hash2(x, y, seed + 19) < 0.13) else 0.0
            t = base + fleck + lite + (_hash2(x, y, seed + 23) - 0.5) * 0.11
            if is_v_crack:
                t = 0.10 + _hash2(x, y, seed + 29) * 0.14
            elif is_h_crack:
                t = 0.16 + _hash2(x, y, seed + 31) * 0.16
            elif is_hi_edge:
                t = clamp(t + 0.18, 0.0, 1.0)
            # Subtle wood-knot rings
            for kx, ky, kr in knots:
                d = math.hypot(x - kx, (y - ky) * 0.82)
                if d < kr * 0.55:
                    t = 0.14
                elif d < kr:
                    t = clamp(t + 0.14, 0.0, 1.0)
            rgb = tri_lerp_rgb(c_lo, c_mid, c_hi, t)[:3]
            if moss_top:
                edge = 3.2 + math.sin(x * 0.85) * 1.6 + (_hash2(x, 0, seed + 41) - 0.5) * 2.2
                if y < edge:
                    mt = clamp(0.28 + (_hash2(x, y, seed + 43) - 0.5) * 0.52 + (edge - y) * 0.14, 0.0, 1.0)
                    rgb = tri_lerp_rgb((46, 66, 36), (78, 102, 54), (114, 136, 78), mt)[:3]
                elif y < edge + 1.2:
                    rgb = (int(rgb[0] * 0.72), int(rgb[1] * 0.76), int(rgb[2] * 0.68))
            px[x0 + x, y0 + y] = (rgb[0], rgb[1], rgb[2], 255)


def generate_textures():
    tex = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    glow = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    px = tex.load()
    gpx = glow.load()

    # 1) Soft warm weathered peat-oak bark (0..23, 0..31)
    _paint_organic_bark(px, 0, 0, 24, 32, (50, 39, 32), (92, 75, 60), (124, 104, 84), seed=11)

    # 2) Clean smooth carved oak mask face (24..43, 0..23) — 4 gentle vertical wood planks, minimal noise
    for y in range(24):
        vy = y / 23.0
        for x in range(24, 44):
            lx = x - 24
            plank_tone = (0.04, -0.02, 0.03, -0.03)[min(3, lx // 5)]
            grain = 0.08 * math.sin(lx * 1.15 + math.sin(y * 0.18) * 0.45)
            seam = -0.16 if lx in (5, 9, 10, 14) else 0.0
            edge_ao = 0.82 if (lx in (0, 19) or y in (0, 23)) else 1.0
            brow_ao = 0.84 if y == 6 else (0.92 if y == 5 else 1.0)
            micro = (_hash2(x + 17, y + 3) - 0.5) * 0.05
            t = clamp(0.56 + plank_tone + grain + seam + micro + (1.0 - vy) * 0.22, 0.0, 1.0)
            rgb = tri_lerp_rgb((62, 49, 40), (104, 86, 70), (134, 112, 92), t)[:3]
            s = edge_ao * brow_ao
            px[x, y] = (int(rgb[0] * s), int(rgb[1] * s), int(rgb[2] * s), 255)
    for y in range(11, 22):
        px[24 + 9, y] = (50, 38, 31, 255)
        px[24 + 10, y] = (44, 33, 27, 255)

    # Deep recessed sockets + vivid crimson glowing eyes + bold organic blood tears
    for eye_cx in (6, 13):
        for dy in range(7, 11):
            for dx in range(eye_cx - 1, eye_cx + 2):
                px[24 + dx, dy] = (14, 5, 7, 255)
        for dy in (8, 9):
            for dx in (eye_cx - 1, eye_cx + 1):
                col = (232, 28, 30, 255)
                px[24 + dx, dy] = col
                gpx[24 + dx, dy] = col
            core_col = (255, 92, 78, 255)
            px[24 + eye_cx, dy] = core_col
            gpx[24 + eye_cx, dy] = core_col
        tears = [
            (eye_cx, 11, (186, 18, 22, 255), True),
            (eye_cx, 12, (166, 16, 20, 255), True),
            (eye_cx, 13, (148, 15, 19, 255), False),
            (eye_cx, 14, (132, 14, 18, 255), False),
            (eye_cx, 15, (116, 13, 17, 255), False),
            (eye_cx, 16, (100, 12, 16, 255), False),
            (eye_cx, 17, (86, 11, 14, 255), False),
            (eye_cx, 18, (72, 11, 14, 255), False),
            (eye_cx, 19, (60, 10, 13, 255), False),
            (eye_cx - 1, 11, (138, 15, 19, 255), False),
            (eye_cx - 1, 12, (118, 14, 18, 255), False),
            (eye_cx - 1, 13, (98, 12, 16, 255), False),
            (eye_cx - 1, 14, (80, 11, 14, 255), False),
            (eye_cx - 1, 15, (66, 10, 13, 255), False),
            (eye_cx + 1, 11, (128, 14, 18, 255), False),
            (eye_cx + 1, 12, (108, 13, 17, 255), False),
            (eye_cx + 1, 13, (88, 12, 15, 255), False),
            (eye_cx + 1, 14, (74, 11, 14, 255), False),
        ]
        for tx, ty, col, do_glow in tears:
            px[24 + tx, ty] = col
            if do_glow:
                gpx[24 + tx, ty] = (165, 16, 20, 255)

    # 3) Rich clustered olive/moss-green pixel-art dither (44..63, 0..23)
    for y in range(24):
        for x in range(44, 64):
            lx = x - 44
            patch = _hash2(lx // 2, y // 2, 71)
            dot = _hash2(lx, y, 73)
            t = clamp(patch * 0.62 + dot * 0.38 - (y / 23.0) * 0.14, 0.0, 1.0)
            rgb = tri_lerp_rgb((46, 66, 36), (79, 105, 56), (116, 138, 80), t)[:3]
            px[x, y] = (rgb[0], rgb[1], rgb[2], 255)

    # 4) Deep moody radial crimson cavity glow (0..15, 32..47) — recessed behind ribs, softer emission!
    for y in range(32, 48):
        ly = (y - 32 - 7.5) / 7.5
        for x in range(16):
            lx = (x - 7.5) / 7.5
            r = math.sqrt(lx * lx + ly * ly)
            core = clamp(1.0 - r * 1.02, 0.0, 1.0)
            vein = -0.14 if (abs(math.sin((x - 1) * 0.8 + math.cos(y * 0.65) * 1.0)) > 0.93 and r > 0.25) else 0.0
            t = clamp(core * 1.12 + vein, 0.0, 1.0)
            rgb = tri_lerp_rgb((36, 6, 9), (168, 20, 22), (228, 48, 42), t)[:3]
            px[x, y] = (rgb[0], rgb[1], rgb[2], 255)
            ga_t = clamp((core - 0.14) * 1.12 + vein * 0.5, 0.0, 1.0)
            if ga_t > 0.10:
                gpx[x, y] = (
                    int(lerp(110, 228, ga_t)),
                    int(lerp(12, 46, ga_t)),
                    int(lerp(14, 40, ga_t)),
                    int(clamp(ga_t * 190, 0, 255)),
                )

    # 5) Warm weathered ribcage wood (16..31, 32..47) — pops cleanly against dark hollow chest cavity!
    _paint_organic_bark(px, 16, 32, 16, 16, (56, 44, 35), (94, 77, 62), (124, 104, 86), seed=53)

    # 6) Pale-tan / dusk-rose shelf mushroom (32..47, 32..47)
    for y in range(32, 48):
        vy = (y - 32) / 15.0
        for x in range(32, 48):
            lx = (x - 32) / 15.0
            ring = 0.18 * math.sin(math.hypot(lx - 0.5, vy - 0.15) * 12.0)
            rim = 0.26 if (vy < 0.20 or lx < 0.12 or lx > 0.88) else 0.0
            micro = (_hash2(x, y, 81) - 0.5) * 0.12
            t = clamp((1.0 - vy) * 0.56 + ring + rim + micro, 0.0, 1.0)
            rgb = tri_lerp_rgb((96, 66, 70), (140, 104, 106), (172, 136, 132), t)[:3]
            px[x, y] = (rgb[0], rgb[1], rgb[2], 255)

    # 7) Alpha-cutout ragged moss fringe A (48..63, 32..47) — bottom-left 2x2 transparent for UV_CLEAR
    heights_a = [6, 10, 14, 9, 6, 11, 15, 10, 7, 13, 9, 5, 11, 14, 8, 6]
    for lx in range(16):
        h_lim = heights_a[lx]
        for ly in range(16):
            if (lx < 2 and ly >= 14) or ly >= h_lim:
                px[48 + lx, 32 + ly] = (0, 0, 0, 0)
                continue
            tip = ly / max(1.0, h_lim - 1.0)
            patch = _hash2(lx // 2, ly // 2, 91)
            dot = _hash2(lx, ly, 93)
            t = clamp((1.0 - tip) * 0.34 + patch * 0.42 + dot * 0.24, 0.0, 1.0)
            rgb = tri_lerp_rgb((44, 62, 34), (78, 104, 56), (114, 136, 78), t)[:3]
            if ly == h_lim - 1:
                rgb = (int(rgb[0] * 0.78), int(rgb[1] * 0.80), int(rgb[2] * 0.74))
            px[48 + lx, 32 + ly] = (rgb[0], rgb[1], rgb[2], 255)

    # 8) Alpha-cutout ragged moss fringe B (0..15, 48..63)
    heights_b = [8, 13, 7, 14, 10, 6, 11, 14, 9, 6, 12, 15, 8, 11, 7, 9]
    for lx in range(16):
        h_lim = heights_b[lx]
        for ly in range(16):
            if ly >= h_lim:
                px[lx, 48 + ly] = (0, 0, 0, 0)
                continue
            tip = ly / max(1.0, h_lim - 1.0)
            patch = _hash2(lx // 2, ly // 2, 97)
            dot = _hash2(lx, ly, 99)
            t = clamp((1.0 - tip) * 0.34 + patch * 0.42 + dot * 0.24, 0.0, 1.0)
            rgb = tri_lerp_rgb((44, 62, 34), (78, 104, 56), (114, 136, 78), t)[:3]
            if ly == h_lim - 1:
                rgb = (int(rgb[0] * 0.78), int(rgb[1] * 0.80), int(rgb[2] * 0.74))
            px[lx, 48 + ly] = (rgb[0], rgb[1], rgb[2], 255)

    # 9) Organic mossy bark transition blend (16..31, 48..63)
    _paint_organic_bark(px, 16, 48, 16, 16, (42, 32, 26), (80, 65, 51), (114, 95, 76), seed=43, moss_top=True)

    # 10) Deeper weathered root-buttress bark (32..47, 48..63)
    _paint_organic_bark(px, 32, 48, 16, 16, (32, 25, 20), (59, 47, 38), (86, 70, 56), seed=61)

    # 11) Pale dead-branch antler wood (48..63, 48..63)
    _paint_organic_bark(px, 48, 48, 16, 16, (60, 49, 39), (94, 79, 64), (126, 108, 88), seed=79)

    return tex, glow


def make_uv(rect):
    u0, v0, u1, v1 = rect
    sz = [u1 - u0, v1 - v0]
    return {fn: {"uv": [u0, v0], "uv_size": sz} for fn in ("north", "east", "south", "west", "up", "down")}


def cube(origin, size, rect, inflate=0.0, rot=None, pivot=None, face_overrides=None):
    uv = make_uv(rect)
    if face_overrides:
        for fn, frect in face_overrides.items():
            u0, v0, u1, v1 = frect
            uv[fn] = {"uv": [u0, v0], "uv_size": [u1 - u0, v1 - v0]}
    c = {"origin": [round(float(v), 3) for v in origin], "size": [round(float(v), 3) for v in size], "uv": uv}
    if inflate:
        c["inflate"] = round(float(inflate), 3)
    if rot is not None:
        c["rotation"] = [round(float(v), 2) for v in rot]
    if pivot is not None:
        c["pivot"] = [round(float(v), 3) for v in pivot]
    return c


def cube_texel(origin, size, rect, inflate=0.0, rot=None, pivot=None, seed=0, face_overrides=None, density=1.15):
    """Voxel-proportional UV mapping (~1.15 texels/unit) with deterministic per-cube offsets for crisp 1:1 bark."""
    u0, v0, u1, v1 = rect
    tw, th = u1 - u0, v1 - v0
    sx, sy, sz = size
    dims = {
        "north": (sx, sy),
        "south": (sx, sy),
        "east":  (sz, sy),
        "west":  (sz, sy),
        "up":    (sx, sz),
        "down":  (sx, sz),
    }
    uv = {}
    for fi, fn in enumerate(("north", "east", "south", "west", "up", "down")):
        fw, fh = dims[fn]
        uw = max(2, min(tw, int(round(fw * density))))
        vh = max(2, min(th, int(round(fh * density))))
        ox = int(_hash2(seed, fi, 101) * max(0, tw - uw))
        # Keep top-anchored for UV_MOSS_TRIM so moss always hugs the top edge of thighs/knees/waist
        oy = 0 if rect == UV_MOSS_TRIM else int(_hash2(seed, fi, 103) * max(0, th - vh))
        uv[fn] = {"uv": [u0 + ox, v0 + oy], "uv_size": [uw, vh]}
    if face_overrides:
        for fn, frect in face_overrides.items():
            fu0, fv0, fu1, fv1 = frect
            uv[fn] = {"uv": [fu0, fv0], "uv_size": [fu1 - fu0, fv1 - fv0]}
    c = {"origin": [round(float(v), 3) for v in origin], "size": [round(float(v), 3) for v in size], "uv": uv}
    if inflate:
        c["inflate"] = round(float(inflate), 3)
    if rot is not None:
        c["rotation"] = [round(float(v), 2) for v in rot]
    if pivot is not None:
        c["pivot"] = [round(float(v), 3) for v in pivot]
    return c


def moss_drape_ns(origin, width, height, rect=UV_MOSS_FRINGE, rot=None, pivot=None):
    ox, oy, oz = origin
    return cube((ox, oy, oz), (width, height, 0.14), UV_CLEAR, rot=rot, pivot=pivot,
                face_overrides={"north": rect, "south": rect})


def moss_drape_ew(origin, depth, height, rect=UV_MOSS_FRINGE, rot=None, pivot=None):
    ox, oy, oz = origin
    return cube((ox, oy, oz), (0.14, height, depth), UV_CLEAR, rot=rot, pivot=pivot,
                face_overrides={"east": rect, "west": rect})


def build_bones():
    bones = []

    def add(name, parent=None, pivot=(0, 0, 0), cubes=None, rot=None):
        b = {"name": name, "pivot": [round(float(v), 3) for v in pivot]}
        if parent is not None:
            b["parent"] = parent
        if rot is not None:
            b["rotation"] = [round(float(v), 2) for v in rot]
        if cubes:
            b["cubes"] = cubes
        bones.append(b)

    add("root", None, (0, 0, 0))

    # Pelvis (y=24..29.6) — compact gnarled bark waist + subtle mossy rim (no green shorts!)
    add("pelvis", "root", (0, 26, 0), [
        cube_texel((-5.2, 24.0, -3.5), (10.4, 5.6, 7.0), UV_ROOT_DARK, seed=1),
        cube_texel((-5.8, 26.8, -3.7), (2.4, 2.8, 7.4), UV_MOSS_TRIM, seed=2),
        cube_texel((3.4, 26.8, -3.7), (2.4, 2.8, 7.4), UV_MOSS_TRIM, seed=3),
        moss_drape_ns((-5.8, 23.6, -3.86), 4.6, 3.6, UV_MOSS_FRINGE),
        moss_drape_ns((1.2, 23.6, -3.86), 4.6, 3.6, UV_MOSS_FRINGE_ALT),
        moss_drape_ns((-5.0, 23.0, 3.74), 10.0, 4.2, UV_MOSS_FRINGE),
    ])

    # Torso (y=29..49) — hollow dark chest cavity + deep subtle crimson glow + distinct step to raised shoulders!
    add("torso", "pelvis", (0, 29, 0), [
        # Deep recessed dark inner spine/back wall (z=1.6..5.4) + soft radial crimson glow recessed at z=0.6
        cube_texel((-5.8, 29.5, 1.6), (11.6, 17.5, 3.8), UV_ROOT_DARK, seed=10),
        cube((-3.6, 34.0, 0.6), (7.2, 8.0, 0.4), UV_HEART),
        # Tapered gnarled waist core
        cube_texel((-4.6, 29.0, -3.0), (9.2, 4.2, 4.8), UV_BARK, seed=11),
        cube_texel((-3.8, 32.0, -2.6), (7.6, 2.2, 3.2), UV_ROOT_DARK, seed=12),
        # Upper chest collarbone beam (narrower than raised arm pauldrons -> clear neck/shoulder step!)
        cube_texel((-7.8, 43.0, -4.4), (15.6, 5.0, 9.0), UV_BARK, seed=13),
        # Minimal mossy collar accents (only rear/outer edges, front stays warm bark!)
        cube_texel((-7.8, 46.8, 0.8), (4.6, 1.6, 4.0), UV_MOSS, inflate=0.04, seed=14),
        cube_texel((3.2, 46.8, 0.8), (4.6, 1.6, 4.0), UV_MOSS, inflate=0.04, seed=15),
        # Hunched upper back ridge
        cube_texel((-6.4, 41.2, 3.2), (12.8, 7.0, 3.4), UV_BARK, rot=(-12, 0, 0), pivot=(0, 45.0, 5.0), seed=16),
        cube_texel((-6.8, 45.6, 2.8), (13.6, 2.2, 4.0), UV_MOSS, rot=(-12, 0, 0), pivot=(0, 45.0, 5.0), seed=17),
        # Side trunk pillars framing the hollow chest
        cube_texel((-7.8, 32.6, -3.5), (2.8, 10.8, 6.0), UV_BARK, seed=18),
        cube_texel((5.0, 32.6, -3.5), (2.8, 10.8, 6.0), UV_BARK, seed=19),
        cube_texel((-8.8, 38.2, -2.6), (1.8, 6.0, 5.4), UV_BARK, rot=(0, 0, 10), pivot=(-7.8, 41.0, 0.2), seed=20),
        cube_texel((7.0, 38.2, -2.6), (1.8, 6.0, 5.4), UV_BARK, rot=(0, 0, -10), pivot=(7.8, 41.0, 0.2), seed=21),
        # Subtle back moss drapes (no giant green curtain across front chest!)
        moss_drape_ns((-7.6, 39.6, 5.18), 7.6, 6.8, UV_MOSS_FRINGE_ALT),
        moss_drape_ns((0.0, 39.6, 5.18), 7.6, 6.8, UV_MOSS_FRINGE),
    ])

    # Keep `chest_roots` EMPTY for animation compatibility (idle scales it to [0,0,0])
    add("chest_roots", "torso", (0, 38.2, -2.2))

    # Ribcage L/R — 4 longer horizontal curved rib pairs nearly meeting across the glowing crimson cavity!
    add("ribcage_left", "torso", (6.0, 37.5, -3.6), [
        cube_texel((0.7, 41.8, -4.9), (6.2, 1.35, 1.65), UV_RIB, rot=(0, -12, 6), pivot=(6.6, 42.5, -3.9), seed=30),
        cube_texel((0.8, 39.1, -5.0), (6.1, 1.35, 1.7), UV_RIB, rot=(0, -10, 2), pivot=(6.6, 39.8, -4.0), seed=31),
        cube_texel((0.9, 36.4, -4.9), (5.9, 1.3, 1.65), UV_RIB, rot=(0, -9, -2), pivot=(6.4, 37.1, -3.9), seed=32),
        cube_texel((1.1, 33.8, -4.7), (5.6, 1.25, 1.5), UV_RIB, rot=(0, -8, -5), pivot=(6.2, 34.4, -3.8), seed=33),
    ])
    add("ribcage_right", "torso", (-6.0, 37.5, -3.6), [
        cube_texel((-6.9, 41.8, -4.9), (6.2, 1.35, 1.65), UV_RIB, rot=(0, 12, -6), pivot=(-6.6, 42.5, -3.9), seed=34),
        cube_texel((-6.9, 39.1, -5.0), (6.1, 1.35, 1.7), UV_RIB, rot=(0, 10, -2), pivot=(-6.6, 39.8, -4.0), seed=35),
        cube_texel((-6.8, 36.4, -4.9), (5.9, 1.3, 1.65), UV_RIB, rot=(0, 9, 2), pivot=(-6.4, 37.1, -3.9), seed=36),
        cube_texel((-6.7, 33.8, -4.7), (5.6, 1.25, 1.5), UV_RIB, rot=(0, 8, 5), pivot=(-6.2, 34.4, -3.8), seed=37),
    ])

    # Organic shelf mushrooms on right shoulder top & back
    add("body_flowers", "torso", (0, 44, 0), [
        cube((-9.2, 48.9, -2.2), (2.4, 0.85, 2.2), UV_FUNGI),
        cube((-7.8, 49.6, -0.8), (1.7, 0.7, 1.6), UV_FUNGI),
        cube((-5.4, 41.2, 5.0), (3.4, 1.0, 2.6), UV_FUNGI),
        cube((-3.2, 39.8, 5.0), (2.2, 0.8, 1.9), UV_FUNGI),
        cube((2.6, 35.4, 4.8), (3.0, 0.9, 2.4), UV_FUNGI),
        cube((-6.4, 32.6, 4.1), (2.4, 0.8, 2.0), UV_FUNGI),
    ])

    # Neck & Carved Wooden Mask Head + Slimmer, Sharper, Wider Gnarled Dead-Wood Antlers
    add("neck_head", "torso", (0, 48.0, -1.5), [
        cube_texel((-3.2, 46.2, -3.5), (6.4, 3.8, 5.4), UV_ROOT_DARK, seed=40),
        cube_texel((-3.8, 47.2, 1.0), (7.6, 2.8, 3.0), UV_MOSS_TRIM, seed=41),
    ])

    head_cubes = [
        cube_texel((-4.6, 47.0, -6.2), (9.2, 11.2, 7.6), UV_BARK, seed=42),
        cube_texel((-5.0, 48.2, -5.0), (0.8, 9.2, 5.8), UV_ROOT_DARK, seed=43),
        cube_texel((4.2, 48.2, -5.0), (0.8, 9.2, 5.8), UV_ROOT_DARK, seed=44),
        cube_texel((-4.8, 56.8, -6.35), (9.6, 1.5, 2.0), UV_BARK, seed=45),
        cube_texel((-4.9, 53.6, -5.0), (9.8, 4.8, 7.0), UV_MOSS, inflate=0.05, seed=46, face_overrides={"north": UV_BARK}),
        moss_drape_ns((-4.6, 51.0, 2.06), 9.2, 4.6, UV_MOSS_FRINGE_ALT),
    ]

    # Wider asymmetric branching dead-wood antlers (54-64° outward sweep, sharp 0.85-1.5 twigs!)
    for sgn, h_boost, yaw_off, extra_spread in ((1.0, 1.0, 4.0, 4.0), (-1.0, 0.91, -5.0, 0.0)):
        def sx(x, w):
            return x if sgn > 0 else -(x + w)

        head_cubes += [
            # Tapered base emerging from temple
            cube_texel((sx(3.6, 1.5), 54.4, -2.2), (1.5, 5.4, 1.5), UV_ANTLER,
                       rot=(0, yaw_off, sgn * (42 + extra_spread * 0.4)), pivot=(sgn * 4.2, 55.0, -1.3), seed=50),
            # Wide sweeping primary limb (56-62°!)
            cube_texel((sx(6.0, 1.35), 57.2, -2.1), (1.35, 6.4 * h_boost, 1.35), UV_ANTLER,
                       rot=(-5, yaw_off, sgn * (58 + extra_spread)), pivot=(sgn * 6.4, 58.0, -1.3), seed=51),
            # Mid-crown upward curving main beam
            cube_texel((sx(9.4, 1.25), 59.0, -2.0), (1.25, 6.4 * h_boost, 1.25), UV_ANTLER,
                       rot=(4, 0, sgn * (28 + extra_spread * 0.5)), pivot=(sgn * 10.0, 59.5, -1.3), seed=52),
            # Sharp tall upper main tine
            cube_texel((sx(11.4, 1.05), 63.6, -1.9), (1.05, 5.2 * h_boost, 1.05), UV_ANTLER,
                       rot=(-8, 0, sgn * (-4 + extra_spread * 0.4)), pivot=(sgn * 12.0, 64.0, -1.3), seed=53),
            # Inner crown fork
            cube_texel((sx(7.8, 1.05), 60.6, -1.9), (1.05, 4.9 * h_boost, 1.05), UV_ANTLER,
                       rot=(12, 0, sgn * -36), pivot=(sgn * 8.6, 61.0, -1.3), seed=54),
            cube_texel((sx(5.8, 0.85), 63.6, -1.6), (0.85, 3.4 * h_boost, 0.85), UV_ANTLER,
                       rot=(14, 0, sgn * -16), pivot=(sgn * 6.3, 64.0, -1.1), seed=55),
            # Wide outer spur reaching outward like dead oak branches
            cube_texel((sx(10.2, 1.05), 59.8, -1.8), (1.05, 5.4 * h_boost, 1.05), UV_ANTLER,
                       rot=(-12, 0, sgn * 64), pivot=(sgn * 10.6, 60.2, -1.2), seed=56),
            cube_texel((sx(13.6, 0.85), 61.2, -2.1), (0.85, 3.4 * h_boost, 0.85), UV_ANTLER,
                       rot=(-18, 0, sgn * 30), pivot=(sgn * 14.0, 61.6, -1.6), seed=57),
            # Sharp brow tine forward
            cube_texel((sx(6.0, 0.95), 57.8, -3.2), (0.95, 4.2 * h_boost, 0.95), UV_ANTLER,
                       rot=(-42, 0, sgn * 42), pivot=(sgn * 6.5, 58.2, -2.2), seed=58),
            # Back balancing twig
            cube_texel((sx(8.2, 0.9), 59.4, -0.8), (0.9, 4.0 * h_boost, 0.9), UV_ANTLER,
                       rot=(34, 0, sgn * 30), pivot=(sgn * 8.6, 59.8, -1.0), seed=59),
            # High outer Y-tip twig
            cube_texel((sx(11.8, 0.85), 65.2, -1.8), (0.85, 3.5 * h_boost, 0.85), UV_ANTLER,
                       rot=(6, 0, sgn * 44), pivot=(sgn * 12.2, 65.6, -1.3), seed=60),
            # High inner Y-tip twig
            cube_texel((sx(10.6, 0.85), 66.0, -2.2), (0.85, 2.9 * h_boost, 0.85), UV_ANTLER,
                       rot=(-14, 0, sgn * -30), pivot=(sgn * 11.2, 66.4, -1.8), seed=61),
        ]

    add("head", "neck_head", (0, 48.0, -1.5), head_cubes)

    # North-only carved mask overlay bone
    add("bleeding_eyes_mask", "head", (0, 48.0, -1.5), [
        cube((-4.62, 47.02, -6.28), (9.24, 11.16, 0.08), UV_CLEAR, face_overrides={"north": UV_MASK}),
    ])

    # A-Frame gnarled arms angled outward from chunky mossy shoulder pauldrons!
    # Left arm (+X) — distinct raised mossy shoulder pauldron + spaced curved claws
    add("left_arm", "torso", (10.6, 45.2, 0.0), [
        cube_texel((8.0, 33.4, -3.2), (5.6, 13.0, 6.4), UV_BARK, seed=70),
        cube_texel((7.7, 43.2, -3.9), (6.8, 5.4, 7.8), UV_MOSS, inflate=0.14, seed=71),
        moss_drape_ew((14.62, 38.0, -3.9), 7.8, 6.4, UV_MOSS_FRINGE),
        moss_drape_ns((7.7, 38.2, -4.06), 6.8, 6.2, UV_MOSS_FRINGE_ALT),
        moss_drape_ns((7.7, 38.2, 3.92), 6.8, 6.2, UV_MOSS_FRINGE),
        cube_texel((13.2, 34.4, -1.8), (1.0, 7.8, 3.8), UV_ROOT_DARK, seed=72),
    ], rot=(0, 0, -9))
    add("left_forearm", "left_arm", (10.6, 34.0, 0.0), [
        cube_texel((8.2, 21.4, -3.0), (5.2, 13.0, 6.0), UV_BARK, seed=73),
        cube_texel((8.0, 32.2, -3.3), (5.6, 2.8, 6.6), UV_ROOT_DARK, seed=74),
        cube_texel((13.1, 23.0, -1.5), (0.9, 8.2, 3.2), UV_BARK, seed=75),
        cube((13.2, 29.2, -1.2), (2.4, 0.9, 2.2), UV_FUNGI),
        cube((13.2, 26.8, -2.0), (2.8, 1.0, 2.4), UV_FUNGI),
    ], rot=(-8, 0, 5))
    add("left_hand", "left_forearm", (10.6, 22.0, 0.0), [
        cube_texel((8.4, 17.2, -3.0), (4.8, 5.0, 6.0), UV_ROOT_DARK, seed=76),
        cube_texel((8.8, 18.2, -3.3), (4.0, 3.4, 0.8), UV_BARK, seed=77),
        cube_texel((9.5, 13.2, -3.8), (1.45, 4.4, 1.5), UV_BARK, rot=(-16, 0, 14), pivot=(10.2, 17.2, -3.0), seed=78),
        cube_texel((8.6, 9.2, -3.9), (1.25, 4.4, 1.35), UV_ANTLER, rot=(-18, 0, 38), pivot=(9.4, 13.4, -3.2), seed=79),
        cube_texel((11.0, 12.6, -0.85), (1.55, 5.0, 1.6), UV_BARK, rot=(-4, 0, 18), pivot=(11.7, 17.2, -0.1), seed=80),
        cube_texel((10.0, 8.4, -0.85), (1.35, 4.6, 1.4), UV_ANTLER, rot=(-6, 0, 40), pivot=(10.8, 12.8, -0.1), seed=81),
        cube_texel((11.8, 13.4, 2.1), (1.45, 4.2, 1.5), UV_BARK, rot=(14, 0, 16), pivot=(12.4, 17.2, 2.8), seed=82),
        cube_texel((10.9, 9.4, 2.2), (1.25, 4.2, 1.35), UV_ANTLER, rot=(16, 0, 38), pivot=(11.6, 13.4, 2.9), seed=83),
        cube_texel((7.7, 14.0, -4.0), (1.35, 3.8, 1.45), UV_BARK, rot=(-32, 0, -24), pivot=(8.6, 17.6, -3.1), seed=84),
        cube_texel((6.9, 11.4, -5.0), (1.15, 3.1, 1.25), UV_ANTLER, rot=(-16, 0, 14), pivot=(7.7, 14.2, -4.2), seed=85),
    ])
    add("left_hand_weapon_socket", "left_hand", (9.55, 16.5, -0.3))
    add("hand_dagger_rose", "left_hand_weapon_socket", (9.55, 16.5, -0.3))
    add("hand_handle_rose", "hand_dagger_rose", (9.55, 19.0, -0.3))
    add("hand_guard_rose", "hand_dagger_rose", (9.55, 24.0, -0.3))
    add("hand_blade_rose", "hand_dagger_rose", (9.55, 25.0, -0.3))

    # Right arm (-X) — distinct raised mossy shoulder pauldron + spaced curved claws
    add("right_arm", "torso", (-10.6, 45.2, 0.0), [
        cube_texel((-13.6, 33.4, -3.2), (5.6, 13.0, 6.4), UV_BARK, seed=86),
        cube_texel((-14.5, 43.2, -3.9), (6.8, 5.4, 7.8), UV_MOSS, inflate=0.14, seed=87),
        moss_drape_ew((-14.76, 38.0, -3.9), 7.8, 6.4, UV_MOSS_FRINGE_ALT),
        moss_drape_ns((-14.5, 38.2, -4.06), 6.8, 6.2, UV_MOSS_FRINGE),
        moss_drape_ns((-14.5, 38.2, 3.92), 6.8, 6.2, UV_MOSS_FRINGE_ALT),
        cube_texel((-14.2, 34.4, -1.8), (1.0, 7.8, 3.8), UV_ROOT_DARK, seed=88),
        cube((-15.4, 37.4, -0.6), (2.2, 0.85, 2.0), UV_FUNGI),
    ], rot=(0, 0, 9))
    add("right_forearm", "right_arm", (-10.6, 34.0, 0.0), [
        cube_texel((-13.4, 21.4, -3.0), (5.2, 13.0, 6.0), UV_BARK, seed=89),
        cube_texel((-13.6, 32.2, -3.3), (5.6, 2.8, 6.6), UV_ROOT_DARK, seed=90),
        cube_texel((-14.0, 23.0, -1.5), (0.9, 8.2, 3.2), UV_BARK, seed=91),
        cube((-15.5, 28.0, -1.6), (2.5, 0.95, 2.2), UV_FUNGI),
    ], rot=(-8, 0, -5))
    add("right_hand", "right_forearm", (-10.6, 22.0, 0.0), [
        cube_texel((-13.2, 17.2, -3.0), (4.8, 5.0, 6.0), UV_ROOT_DARK, seed=92),
        cube_texel((-12.8, 18.2, -3.3), (4.0, 3.4, 0.8), UV_BARK, seed=93),
        cube_texel((-10.95, 13.2, -3.8), (1.45, 4.4, 1.5), UV_BARK, rot=(-16, 0, -14), pivot=(-10.2, 17.2, -3.0), seed=94),
        cube_texel((-9.85, 9.2, -3.9), (1.25, 4.4, 1.35), UV_ANTLER, rot=(-18, 0, -38), pivot=(-9.4, 13.4, -3.2), seed=95),
        cube_texel((-12.55, 12.6, -0.85), (1.55, 5.0, 1.6), UV_BARK, rot=(-4, 0, -18), pivot=(-11.7, 17.2, -0.1), seed=96),
        cube_texel((-11.35, 8.4, -0.85), (1.35, 4.6, 1.4), UV_ANTLER, rot=(-6, 0, -40), pivot=(-10.8, 12.8, -0.1), seed=97),
        cube_texel((-13.25, 13.4, 2.1), (1.45, 4.2, 1.5), UV_BARK, rot=(14, 0, -16), pivot=(-12.4, 17.2, 2.8), seed=98),
        cube_texel((-12.15, 9.4, 2.2), (1.25, 4.2, 1.35), UV_ANTLER, rot=(16, 0, -38), pivot=(-11.6, 13.4, 2.9), seed=99),
        cube_texel((-9.05, 14.0, -4.0), (1.35, 3.8, 1.45), UV_BARK, rot=(-32, 0, 24), pivot=(-8.6, 17.6, -3.1), seed=100),
        cube_texel((-8.05, 11.4, -5.0), (1.15, 3.1, 1.25), UV_ANTLER, rot=(-16, 0, -14), pivot=(-7.7, 14.2, -4.2), seed=101),
    ])
    add("right_hand_weapon_socket", "right_hand", (-9.55, 16.5, -0.3))
    add("hand_dagger_amber", "right_hand_weapon_socket", (-9.55, 16.5, -0.3))
    add("hand_handle_amber", "hand_dagger_amber", (-9.55, 19.0, -0.3))
    add("hand_guard_amber", "hand_dagger_amber", (-9.55, 24.0, -0.3))
    add("hand_blade_amber", "hand_dagger_amber", (-9.55, 25.0, -0.3))

    # Empty dagger locator bones at rot=(0,0,0)!
    # ALL rotation/scale/translation lives in ForgottenSwampWandererRenderer.java (BlockAndItemGeoLayer)
    add("dagger_rose", "torso", (5.5, 48.4, -0.5))
    add("blade_rose", "dagger_rose", (5.5, 48.4, -0.5))
    add("guard_rose", "dagger_rose", (5.5, 48.4, -0.5))
    add("handle_rose", "dagger_rose", (5.5, 48.4, -0.5))

    add("dagger_amber", "torso", (4.4, 40.6, -4.6))
    add("blade_amber", "dagger_amber", (4.4, 40.6, -4.6))
    add("guard_amber", "dagger_amber", (4.4, 40.6, -4.6))
    add("handle_amber", "dagger_amber", (4.4, 40.6, -4.6))

    # A-Frame legs — warm bark thighs with moss only over top 3-4 units + crisp wooden knee joint!
    for side, sgn in (("left", 1.0), ("right", -1.0)):
        cx = sgn * 4.6
        fr = UV_MOSS_FRINGE if sgn > 0 else UV_MOSS_FRINGE_ALT
        fr2 = UV_MOSS_FRINGE_ALT if sgn > 0 else UV_MOSS_FRINGE
        add(f"{side}_leg", "pelvis", (cx, 24.5, 0.0), [
            cube_texel((cx - 2.9, 13.0, -3.1), (5.8, 12.6, 6.2), UV_BARK, seed=110 + int(sgn)),
            cube_texel((cx - 3.0, 21.8, -3.25), (6.0, 3.8, 6.5), UV_MOSS_TRIM, seed=112 + int(sgn)),
            moss_drape_ns((cx - 2.7, 19.6, -3.38), 5.4, 3.6, fr),
        ], rot=(0, 0, sgn * -13))
        add(f"{side}_shin", f"{side}_leg", (cx, 13.5, 0.0), [
            cube_texel((cx - 3.1, 2.2, -3.2), (6.2, 11.8, 6.4), UV_BARK, seed=114 + int(sgn)),
            # Crisp dark-wood knee joint block with small front/outer moss drip
            cube_texel((cx - 2.9, 10.6, -4.1), (5.8, 4.0, 1.8), UV_ROOT_DARK, seed=116 + int(sgn)),
            moss_drape_ns((cx - 2.6, 8.8, -4.22), 5.2, 3.4, fr2),
            moss_drape_ew((cx + sgn * 3.18 - (0.14 if sgn < 0 else 0.0), 9.4, -2.6), 5.2, 3.0, fr),
            cube_texel((cx + sgn * 2.8 - 0.9, 2.5, -1.8), (1.8, 7.8, 3.6), UV_ROOT_DARK, rot=(0, 0, sgn * -6), pivot=(cx + sgn * 2.8, 6.0, 0.0), seed=120 + int(sgn)),
        ], rot=(0, 0, sgn * 13))
        add(f"{side}_foot", f"{side}_shin", (cx, 3.0, 0.0), [
            cube_texel((cx - 3.8, 0.0, -3.8), (7.6, 3.8, 7.8), UV_ROOT_DARK, seed=122 + int(sgn)),
            # 1) Front-inner 2-segment buttress root
            cube_texel((cx - sgn * 1.4 - 1.1, 1.0, -6.2), (2.2, 2.6, 3.8), UV_ROOT_DARK,
                       rot=(26, sgn * 18, 0), pivot=(cx - sgn * 1.4, 3.0, -3.0), seed=124 + int(sgn)),
            cube_texel((cx - sgn * 2.2 - 0.9, 0.0, -9.2), (1.8, 1.8, 3.6), UV_ROOT_DARK,
                       rot=(8, sgn * 22, 0), pivot=(cx - sgn * 2.2, 0.9, -5.8), seed=126 + int(sgn)),
            # 2) Front-outer 2-segment buttress root
            cube_texel((cx + sgn * 2.2 - 1.1, 1.0, -6.6), (2.2, 2.6, 4.0), UV_ROOT_DARK,
                       rot=(26, sgn * -24, 0), pivot=(cx + sgn * 2.2, 3.0, -3.0), seed=128 + int(sgn)),
            cube_texel((cx + sgn * 3.4 - 0.9, 0.0, -9.8), (1.8, 1.8, 3.8), UV_ROOT_DARK,
                       rot=(8, sgn * -28, 0), pivot=(cx + sgn * 3.4, 0.9, -6.2), seed=130 + int(sgn)),
            # 3) Outer-side 2-segment buttress root
            cube_texel((cx + sgn * 4.4 - 1.8, 1.0, -1.6), (3.8, 2.6, 3.2), UV_ROOT_DARK,
                       rot=(0, 0, sgn * -28), pivot=(cx + sgn * 3.0, 3.0, 0.0), seed=132 + int(sgn)),
            cube_texel((cx + sgn * 7.2 - 1.7, 0.0, -1.2), (3.4, 1.8, 2.4), UV_ROOT_DARK,
                       rot=(0, 0, sgn * -10), pivot=(cx + sgn * 5.6, 0.9, 0.0), seed=134 + int(sgn)),
            # 4) Inner-brace root toe
            cube_texel((cx - sgn * 3.2 - 1.1, 0.0, -1.3), (2.2, 2.0, 2.6), UV_ROOT_DARK,
                       rot=(0, 0, sgn * 22), pivot=(cx - sgn * 2.5, 1.4, 0.0), seed=136 + int(sgn)),
            # 5) Rear-brace 2-segment buttress root
            cube_texel((cx - 1.4, 0.8, 3.2), (2.8, 2.6, 4.2), UV_ROOT_DARK,
                       rot=(-24, 0, 0), pivot=(cx, 3.0, 3.2), seed=138 + int(sgn)),
            cube_texel((cx - 1.2, 0.0, 6.2), (2.4, 1.8, 3.6), UV_ROOT_DARK,
                       rot=(-8, 0, 0), pivot=(cx, 0.9, 6.2), seed=140 + int(sgn)),
        ])

    add("death_root_pile", "root", (0, 0, 0), [
        cube_texel((-10, 0, -8), (20, 4, 16), UV_ROOT_DARK, seed=150),
        cube_texel((-8, 3.5, -6), (16, 3, 12), UV_MOSS, seed=151),
        cube_texel((-5, 6.0, -4), (10, 2.5, 8), UV_BARK, seed=152),
    ])

    return bones


def export_geo(bones):
    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.forgotten_swamp_wanderer",
                "texture_width": TEX,
                "texture_height": TEX,
                "visible_bounds_width": 5.4,
                "visible_bounds_height": 5.4,
                "visible_bounds_offset": [0, 2.3, 0],
            },
            "bones": bones,
        }],
    }
    GEO_PATH.write_text(json.dumps(geo, indent=2), encoding="utf-8")


def export_bbmodel(bones):
    tex_b64 = base64.b64encode(TEX_PATH.read_bytes()).decode("ascii")
    tex_uuid = str(uuid.uuid5(uuid.NAMESPACE_DNS, "swampwanderer.forgotten_swamp_wanderer.tex"))
    elements = []
    bone_map = {}
    root_groups = []
    el_idx = 0

    for b in bones:
        px, py, pz = b["pivot"]
        bb_origin = [-px, py, pz]
        grp = {
            "name": b["name"],
            "origin": bb_origin,
            "color": 0,
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.fsw.bone.{b['name']}")),
            "export": True,
            "isOpen": True,
            "children": [],
        }
        if "rotation" in b:
            rx, ry, rz = b["rotation"]
            grp["rotation"] = [-rx, -ry, rz]
        bone_map[b["name"]] = grp

        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            bb_from = [round(-(ox + sx), 3), round(oy, 3), round(oz, 3)]
            bb_to = [round(-ox, 3), round(oy + sy, 3), round(oz + sz, 3)]
            cp = c.get("pivot", b["pivot"])
            faces = {}
            for fn in ("north", "east", "south", "west", "up", "down"):
                fd = c["uv"][fn]
                u0, v0 = fd["uv"]
                du, dv = fd["uv_size"]
                faces[fn] = {"uv": [u0, v0, u0 + du, v0 + dv], "texture": 0}
            eu = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.fsw.el.{el_idx}"))
            obj = {
                "name": f"{b['name']}_{el_idx}",
                "box_uv": False,
                "rescale": False,
                "locked": False,
                "from": bb_from,
                "to": bb_to,
                "origin": [-cp[0], cp[1], cp[2]],
                "color": el_idx % 8,
                "faces": faces,
                "type": "cube",
                "uuid": eu,
            }
            if c.get("inflate"):
                obj["inflate"] = c["inflate"]
            if "rotation" in c:
                rx, ry, rz = c["rotation"]
                obj["rotation"] = [-rx, -ry, rz]
            elements.append(obj)
            grp["children"].append(eu)
            el_idx += 1

    for b in bones:
        grp = bone_map[b["name"]]
        p = b.get("parent")
        if p and p in bone_map:
            bone_map[p]["children"].append(grp)
        else:
            root_groups.append(grp)

    bb = {
        "meta": {"format_version": "5.0", "model_format": "geckolib_model", "box_uv": False},
        "name": "forgotten_swamp_wanderer",
        "model_identifier": "forgotten_swamp_wanderer",
        "resolution": {"width": TEX, "height": TEX},
        "elements": elements,
        "outliner": root_groups,
        "textures": [{
            "path": str(TEX_PATH),
            "name": "forgotten_swamp_wanderer.png",
            "folder": "",
            "namespace": "swampwanderer",
            "id": "0",
            "particle": True,
            "render_mode": "default",
            "visible": True,
            "mode": "bitmap",
            "saved": True,
            "uuid": tex_uuid,
            "source": f"data:image/png;base64,{tex_b64}",
        }],
    }
    BBMODEL_PATH.write_text(json.dumps(bb, indent=2), encoding="utf-8")


def rot_xyz(p, origin, rot):
    x, y, z = p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]
    rx, ry, rz = [math.radians(a) for a in rot]
    c, s = math.cos(rx), math.sin(rx)
    y, z = y * c - z * s, y * s + z * c
    c, s = math.cos(ry), math.sin(ry)
    x, z = x * c + z * s, -x * s + z * c
    c, s = math.cos(rz), math.sin(rz)
    x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


def render_preview(bones, tex, glow):
    w, h = 1400, 760
    canvas = Image.new("RGB", (w, h), (22, 24, 28))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([14, 42, 920, h - 14], outline=(78, 92, 68), width=2)
    draw.rectangle([936, 42, w - 14, 385], outline=(78, 92, 68), width=2)
    draw.rectangle([936, 401, 1170, h - 14], fill=(8, 10, 12), outline=(128, 44, 48), width=2)
    draw.rectangle([1184, 401, w - 14, h - 14], outline=(78, 92, 68), width=2)

    draw.text((20, 14), "FORGOTTEN SWAMP WANDERER v4 (DEEP GLOW + 4 LONG RIBS + RAISED SHOULDERS + COMPACT FANGS)", fill=(220, 232, 198))
    draw.text((30, 50), "3/4 Hero                          Front Ortho                   Side Profile            Back", fill=(166, 184, 152))
    draw.text((948, 50), "CLOSE-UP: Organic Mask + Antlers + Glowing Heart (+ exact hilt vectors)", fill=(230, 192, 182))
    draw.text((946, 410), "NIGHT GLOW (_glowmask)", fill=(242, 88, 84))
    draw.text((1194, 410), "64x64 Atlas + Glow", fill=(182, 198, 174))

    bmap = {b["name"]: b for b in bones}

    def chain_transforms(bname):
        chain = []
        cur = bname
        while cur:
            b = bmap[cur]
            if "rotation" in b:
                chain.append((b["pivot"], b["rotation"]))
            cur = b.get("parent")
        return chain

    tw, th = tex.size
    tpx = tex.load()
    gpx = glow.load()
    out = canvas.load()

    fdefs = [
        ("north", (0, 1, 5, 4), (0, 0, -1)),
        ("south", (3, 2, 6, 7), (0, 0, 1)),
        ("west",  (3, 0, 4, 7), (-1, 0, 0)),
        ("east",  (1, 2, 6, 5), (1, 0, 0)),
        ("up",    (4, 5, 6, 7), (0, 1, 0)),
        ("down",  (3, 2, 1, 0), (0, -1, 0)),
    ]

    # Exact GeckoLib BakedModelFactory$Builtin space: p_mc = (-x, y, z), r_mc = (-rx, -ry, +rz)
    def to_mc_p(p):
        return (-p[0], p[1], p[2])

    def to_mc_r(r):
        return (-r[0], -r[1], r[2])

    # Mirror EXACT PoseStack rotations from ForgottenSwampWandererRenderer.java in entity space:
    #   mulPose(ZP(rz)) then mulPose(XP(rx)) then mulPose(YP(ry)) on +Y hilt vector
    def pose_hilt_tip_mc(piv_json, rz_deg, rx_deg, ry_deg, length=8.5):
        piv = to_mc_p(piv_json)
        v = (0.0, length, 0.0)
        v = rot_xyz(v, (0, 0, 0), (0, ry_deg, 0))
        v = rot_xyz(v, (0, 0, 0), (rx_deg, 0, 0))
        v = rot_xyz(v, (0, 0, 0), (0, 0, rz_deg))
        return (piv[0] + v[0], piv[1] + v[1], piv[2] + v[2])

    preview_markers = [
        (to_mc_p((5.5, 48.4, -0.5)), pose_hilt_tip_mc((5.5, 48.4, -0.5), 34.0, 10.0, -15.0, 7.2), (226, 128, 158)),
        (to_mc_p((4.4, 40.6, -4.6)), pose_hilt_tip_mc((4.4, 40.6, -4.6), 40.0, -36.0, 22.0, 6.4), (240, 196, 72)),
    ]

    def draw_view(zbuf, cx_px, cy_px, cy_world, scale, yaw_deg, pitch_deg, clip_box, night=False):
        cy, sy = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
        cp, sp = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))
        x0c, y0c, x1c, y1c = clip_box
        lx, ly, lz = 0.42, 0.56, 0.72
        ll = math.sqrt(lx * lx + ly * ly + lz * lz)
        lx, ly, lz = lx / ll, ly / ll, lz / ll

        def proj(p_mc):
            px0, py0, pz0 = p_mc[0], p_mc[1] - cy_world, p_mc[2]
            rx = px0 * cy + pz0 * sy
            rz = -px0 * sy + pz0 * cy
            ry = py0 * cp - rz * sp
            rz2 = py0 * sp + rz * cp
            return (cx_px + rx * scale, cy_px - ry * scale, rz2)

        def rtri(a, b, c, ua, ub, uc, shade):
            minx = max(x0c, int(math.floor(min(a[0], b[0], c[0]))))
            maxx = min(x1c, int(math.ceil(max(a[0], b[0], c[0]))))
            miny = max(y0c, int(math.floor(min(a[1], b[1], c[1]))))
            maxy = min(y1c, int(math.ceil(max(a[1], b[1], c[1]))))
            den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
            if abs(den) < 1e-6:
                return
            for y in range(miny, maxy + 1):
                for x in range(minx, maxx + 1):
                    w1 = ((b[1] - c[1]) * (x - c[0]) + (c[0] - b[0]) * (y - c[1])) / den
                    w2 = ((c[1] - a[1]) * (x - c[0]) + (a[0] - c[0]) * (y - c[1])) / den
                    w3 = 1.0 - w1 - w2
                    if w1 < -1e-4 or w2 < -1e-4 or w3 < -1e-4:
                        continue
                    z = w1 * a[2] + w2 * b[2] + w3 * c[2]
                    idx = y * w + x
                    if z <= zbuf[idx]:
                        continue
                    u = (w1 * ua[0] + w2 * ub[0] + w3 * uc[0]) / TEX
                    v = (w1 * ua[1] + w2 * ub[1] + w3 * uc[1]) / TEX
                    tx = clamp(int(u * tw), 0, tw - 1)
                    ty = clamp(int(v * th), 0, th - 1)
                    col = tpx[tx, ty]
                    if col[3] < 128:
                        continue
                    gc = gpx[tx, ty]
                    zbuf[idx] = z
                    if night:
                        if gc[3] > 20:
                            out[x, y] = (gc[0], gc[1], gc[2])
                        else:
                            out[x, y] = (int(col[0] * 0.16), int(col[1] * 0.16), int(col[2] * 0.16))
                    else:
                        if gc[3] > 180:
                            out[x, y] = (gc[0], gc[1], gc[2])
                        else:
                            out[x, y] = (
                                clamp(int(col[0] * shade), 0, 255),
                                clamp(int(col[1] * shade), 0, 255),
                                clamp(int(col[2] * shade), 0, 255),
                            )

        for b in bones:
            if b["name"] == "death_root_pile":
                continue
            parent_chain = chain_transforms(b["name"])
            for c in b.get("cubes", []):
                ox, oy, oz = c["origin"]
                sx, sy0, sz = c["size"]
                inf = c.get("inflate", 0.0)
                x0, y0, z0 = ox - inf, oy - inf, oz - inf
                x1, y1, z1 = ox + sx + inf, oy + sy0 + inf, oz + sz + inf
                corners = [
                    (x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1),
                    (x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1),
                ]
                local_rot = (to_mc_p(c.get("pivot", b["pivot"])), to_mc_r(c["rotation"])) if "rotation" in c else None
                for fn, idxs, nrm in fdefs:
                    fd = c["uv"][fn]
                    pts = [to_mc_p(corners[i]) for i in idxs]
                    nn = (-nrm[0], nrm[1], nrm[2])
                    if local_rot:
                        pts = [rot_xyz(p, local_rot[0], local_rot[1]) for p in pts]
                        nn = rot_xyz(nn, (0, 0, 0), local_rot[1])
                    for pv, rv in parent_chain:
                        pts = [rot_xyz(p, to_mc_p(pv), to_mc_r(rv)) for p in pts]
                        nn = rot_xyz(nn, (0, 0, 0), to_mc_r(rv))
                    nx, ny, nz = nn[0], nn[1], nn[2]
                    rx = nx * cy + nz * sy
                    rz = -nx * sy + nz * cy
                    ry = ny * cp - rz * sp
                    rz2 = ny * sp + rz * cp
                    if rz2 < -0.08:
                        continue
                    dot = max(0.0, rx * lx + ry * ly + rz2 * lz)
                    shade = 0.62 + 0.48 * dot
                    ppts = [proj(p) for p in pts]
                    u0, v0 = fd["uv"]
                    du, dv = fd["uv_size"]
                    if fn in ("north", "south", "east", "west"):
                        uvs = [(u0, v0 + dv), (u0 + du, v0 + dv), (u0 + du, v0), (u0, v0)]
                    else:
                        uvs = [(u0, v0), (u0 + du, v0), (u0 + du, v0 + dv), (u0, v0 + dv)]
                    rtri(ppts[0], ppts[1], ppts[2], uvs[0], uvs[1], uvs[2], shade)
                    rtri(ppts[0], ppts[2], ppts[3], uvs[0], uvs[2], uvs[3], shade)

        if not night:
            for piv, tip, rgb in preview_markers:
                p0 = proj(piv)
                p1 = proj(tip)
                if x0c <= p0[0] <= x1c and y0c <= p0[1] <= y1c:
                    draw.line([(p0[0], p0[1]), (p1[0], p1[1])], fill=rgb, width=3)
                    draw.ellipse([p1[0] - 4, p1[1] - 4, p1[0] + 4, p1[1] + 4], fill=rgb)

    zb = [-1e9] * (w * h)
    draw_view(zb, 175, 420, 34.0, 8.0, 152, 10, (16, 44, 340, h - 16))
    draw_view(zb, 465, 420, 34.0, 8.0, 180, 0, (340, 44, 595, h - 16))
    draw_view(zb, 690, 420, 34.0, 8.0, 90, 0, (595, 44, 775, h - 16))
    draw_view(zb, 850, 420, 34.0, 6.8, 0, 0, (775, 44, 918, h - 16))
    draw_view(zb, 1158, 224, 48.0, 10.0, 160, 6, (938, 68, w - 16, 383))
    zbn = [-1e9] * (w * h)
    draw_view(zbn, 1052, 590, 44.0, 6.8, 164, 6, (938, 428, 1168, h - 16), night=True)

    sw_t = tex.resize((94, 94), Image.NEAREST)
    sw_g = glow.resize((94, 94), Image.NEAREST)
    canvas.paste(sw_t, (1192, 440), sw_t)
    gbg = Image.new("RGB", (94, 94), (10, 10, 12))
    gbg.paste(sw_g, (0, 0), sw_g)
    canvas.paste(gbg, (1292, 440))
    draw.text((1206, 540), "64x64 Base", fill=(176, 192, 168))
    draw.text((1302, 540), "Glowmask", fill=(238, 86, 82))
    draw.text((1194, 578), "Organic bark plates", fill=(208, 198, 178))
    draw.text((1194, 598), "Heart moved to torso!", fill=(238, 118, 114))
    draw.text((1194, 618), "A-frame arms & legs", fill=(168, 220, 168))
    draw.text((1194, 638), "Slimmer sharp antlers", fill=(208, 198, 178))
    draw.text((1194, 658), "Exact PoseStack pins", fill=(240, 196, 110))

    SCRATCH_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def self_check(bones):
    expected = {
        "root", "pelvis", "torso", "body_flowers", "neck_head", "head",
        "bleeding_eyes_mask", "ribcage_left", "ribcage_right", "chest_roots",
        "left_arm", "left_forearm", "left_hand", "left_hand_weapon_socket", "hand_dagger_rose",
        "right_arm", "right_forearm", "right_hand", "right_hand_weapon_socket", "hand_dagger_amber",
        "dagger_rose", "dagger_amber", "left_leg", "left_shin", "left_foot",
        "right_leg", "right_shin", "right_foot", "death_root_pile",
    }
    names = {b["name"] for b in bones}
    missing = expected - names
    assert not missing, f"Missing animated bones: {missing}"
    for b in bones:
        if b["name"].startswith(("hand_", "dagger_", "blade_", "guard_", "handle_")):
            assert not b.get("cubes"), f"Dagger locator bone must stay empty: {b['name']}"
        if b["name"] in ("dagger_rose", "dagger_amber"):
            assert "rotation" not in b, f"Dagger locator bone must stay at rot=(0,0,0): {b['name']}"
        if b["name"] == "chest_roots":
            assert not b.get("cubes"), "chest_roots must stay empty (idle animation scales it to [0,0,0])"
    raw = GEO_PATH.read_bytes()
    assert not raw.startswith(b"\xef\xbb\xbf")
    geo = json.loads(raw.decode("utf-8"))
    g = geo["minecraft:geometry"][0]
    assert g["description"]["texture_width"] == TEX and g["description"]["texture_height"] == TEX
    total_cubes = 0
    for b in g["bones"]:
        for c in b.get("cubes", []):
            total_cubes += 1
            for fn, fd in c["uv"].items():
                u, v = fd["uv"]
                du, dv = fd["uv_size"]
                assert 0 <= u <= TEX and 0 <= v <= TEX and 0 <= u + du <= TEX and 0 <= v + dv <= TEX, f"OOB UV {b['name']}.{fn}: {fd}"
    bb = json.loads(BBMODEL_PATH.read_text(encoding="utf-8"))
    assert bb["meta"]["format_version"] == "5.0"
    assert bb["resolution"] == {"width": TEX, "height": TEX}
    assert len(bb["elements"]) == total_cubes
    print(f"OK: {len(bones)} bones, {total_cubes} cubes, 64x64 UVs/Glowmask/BBModel 5.0 valid")


def main():
    tex, glow = generate_textures()
    TEX_PATH.parent.mkdir(parents=True, exist_ok=True)
    GEO_PATH.parent.mkdir(parents=True, exist_ok=True)
    BBMODEL_PATH.parent.mkdir(parents=True, exist_ok=True)
    tex.save(TEX_PATH, "PNG")
    glow.save(GLOW_PATH, "PNG")
    bones = build_bones()
    export_geo(bones)
    export_bbmodel(bones)
    self_check(bones)
    render_preview(bones, tex, glow)


if __name__ == "__main__":
    main()
