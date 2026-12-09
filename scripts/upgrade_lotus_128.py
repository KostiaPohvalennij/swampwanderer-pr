import json
import math
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from upgrade_textures_128 import clamp_rgb, hash2, lerp_c, make_canvas, write_png_rgba

RES = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")
TEX_PATH = os.path.join(RES, "textures", "entity", "explosive_bud.png")
GEO_PATH = os.path.join(RES, "geo", "entity", "explosive_bud.geo.json")


def paint_rect(img, ox, oy, w, h, fn):
    for y in range(h):
        for x in range(w):
            img[oy + y][ox + x] = fn(x, y, w, h)


def build_lotus_texture_128():
    """Paint a crisp 128x128 4x4 atlas (32x32 tiles) for explosive_bud."""
    img = make_canvas(128, 128, (0, 0, 0, 0))

    # (0, 0): Swamp mud & gnarled dark roots + mossy spots
    def tile_mud_roots(x, y, w, h):
        n = hash2(x, y, 101)
        gn = hash2(x // 2, y // 2, 102)
        cx, cy = x - 15.5, y - 15.5
        ang = math.atan2(cy, cx)
        rad = math.hypot(cx, cy)
        root_vein = abs(math.sin(ang * 4.0 + rad * 0.25))
        if root_vein > 0.82 and rad > 3.5:
            col = lerp_c((38, 25, 16), (62, 42, 26), n * 0.7)
        elif gn > 0.72:
            col = lerp_c((24, 48, 26), (42, 74, 38), n)
        else:
            col = lerp_c((22, 16, 12), (42, 31, 23), n * 0.6 + gn * 0.4)
        # Subtle outer moss border
        if x < 2 or y < 2 or x >= w - 2 or y >= h - 2:
            col = lerp_c(col, (34, 64, 32), 0.55)
        return col

    # (32, 0): Bog lilypad & calyx green leaf with radial veins & dark rim
    def tile_lilypad(x, y, w, h):
        n = hash2(x, y, 201)
        cx, cy = x - 15.5, y - 15.5
        d = math.hypot(cx, cy)
        ang = math.atan2(cy, cx)
        vein = abs(math.sin(ang * 6.0))
        border = min(x, y, w - 1 - x, h - 1 - y)
        if border < 2:
            return lerp_c((16, 40, 22), (24, 56, 30), n * 0.5)
        base = lerp_c((24, 62, 34), (44, 96, 50), max(0.0, 1.0 - d / 20.0) * 0.7 + n * 0.3)
        if vein > 0.88 and d > 2.5:
            base = lerp_c(base, (72, 134, 68), 0.55)
        return base

    # (64, 0): Outer Lotus Petal (deep plum base -> magenta mid -> rose-coral tip, crisp midrib)
    def tile_outer_petal(x, y, w, h):
        n = hash2(x, y, 301)
        t = 1.0 - (y / max(1, h - 1))  # 0 at bottom (base), 1 at top (tip)
        c_base = (48, 14, 40)
        c_mid = (132, 36, 92)
        c_tip = (232, 130, 172)
        col = lerp_c(c_base, c_mid, min(1.0, t * 1.5)) if t < 0.6 else lerp_c(c_mid, c_tip, (t - 0.6) / 0.4)
        # Central midrib ridge & subtle veins
        dx = abs(x - 15.5)
        if dx < 1.6:
            col = lerp_c(col, (248, 175, 204), 0.42)
        elif abs(math.sin((x - 15.5) * 0.75 - t * 2.0)) > 0.92:
            col = lerp_c(col, (82, 20, 60), 0.35)
        # Dark petal outline on left/right edges
        if x < 2 or x >= w - 2:
            col = lerp_c(col, (36, 10, 30), 0.55)
        return lerp_c(col, (col[0] + 18, col[1] + 10, col[2] + 14), n * 0.25)

    # (96, 0): Inner Lotus Petal (rich orchid -> soft rose -> warm cream-peach tip)
    def tile_inner_petal(x, y, w, h):
        n = hash2(x, y, 401)
        t = 1.0 - (y / max(1, h - 1))
        c_base = (118, 28, 76)
        c_mid = (218, 112, 166)
        c_tip = (255, 224, 202)
        col = lerp_c(c_base, c_mid, min(1.0, t * 1.6)) if t < 0.55 else lerp_c(c_mid, c_tip, (t - 0.55) / 0.45)
        dx = abs(x - 15.5)
        if dx < 1.4:
            col = lerp_c(col, (255, 240, 225), 0.45)
        if x < 2 or x >= w - 2:
            col = lerp_c(col, (86, 20, 56), 0.45)
        return lerp_c(col, (255, 232, 218), n * 0.15)

    # (0, 32): Glowing Amber-Gold Spore Core
    def tile_spore_core(x, y, w, h):
        n = hash2(x, y, 501)
        d = math.hypot(x - 15.5, y - 15.5) / 18.0
        col = lerp_c((255, 246, 192), (255, 168, 36), min(1.0, d * 1.1))
        if d > 0.72:
            col = lerp_c(col, (186, 62, 14), min(1.0, (d - 0.72) / 0.38))
        if (x + y) % 6 == 0:
            col = lerp_c(col, (255, 255, 230), 0.22 * n)
        return col

    # (32, 32): Explosion Flash Core
    def tile_fx_flash(x, y, w, h):
        n = hash2(x, y, 601)
        d = math.hypot(x - 15.5, y - 15.5) / 16.0
        col = lerp_c((255, 252, 226), (255, 184, 48), min(1.0, d))
        if d > 0.78:
            col = lerp_c(col, (224, 72, 22), min(1.0, (d - 0.78) / 0.35))
        return lerp_c(col, (255, 255, 255), n * 0.15)

    # (64, 32): Shockwave Ring
    def tile_fx_ring(x, y, w, h):
        n = hash2(x, y, 701)
        cy = abs(y - 15.5) / 15.5
        if cy < 0.32:
            return lerp_c((255, 236, 172), (255, 200, 96), n * 0.3)
        elif cy < 0.70:
            return lerp_c((248, 128, 32), (220, 68, 86), n * 0.4)
        return lerp_c((168, 28, 84), (112, 18, 56), n * 0.4)

    # (96, 32): Spore Shard Crystal
    def tile_fx_spore(x, y, w, h):
        n = hash2(x, y, 801)
        d = math.hypot(x - 15.5, y - 15.5) / 15.0
        return lerp_c((255, 232, 145), (218, 42, 112), min(1.0, d * 0.9 + n * 0.15))

    # (0, 64): Golden Stamens & Pollen Anthers
    def tile_stamen(x, y, w, h):
        n = hash2(x, y, 901)
        t = 1.0 - (y / max(1, h - 1))
        if t > 0.65:
            return lerp_c((255, 205, 58), (255, 246, 184), (t - 0.65) / 0.35)
        return lerp_c((118, 56, 16), (216, 128, 28), t / 0.65 + n * 0.12)

    # (32, 64): Dark Thorny Calyx Sepals / Bracts
    def tile_sepal(x, y, w, h):
        n = hash2(x, y, 951)
        t = 1.0 - (y / max(1, h - 1))
        dx = abs(x - 15.5)
        col = lerp_c((20, 44, 24), (48, 96, 46), t * 0.75 + n * 0.2)
        if dx < 1.5:
            col = lerp_c(col, (76, 132, 66), 0.45)
        if t > 0.8:
            col = lerp_c(col, (96, 36, 72), (t - 0.8) / 0.2 * 0.55)
        return col

    paint_rect(img, 0, 0, 32, 32, tile_mud_roots)
    paint_rect(img, 32, 0, 32, 32, tile_lilypad)
    paint_rect(img, 64, 0, 32, 32, tile_outer_petal)
    paint_rect(img, 96, 0, 32, 32, tile_inner_petal)
    paint_rect(img, 0, 32, 32, 32, tile_spore_core)
    paint_rect(img, 32, 32, 32, 32, tile_fx_flash)
    paint_rect(img, 64, 32, 32, 32, tile_fx_ring)
    paint_rect(img, 96, 32, 32, 32, tile_fx_spore)
    paint_rect(img, 0, 64, 32, 32, tile_stamen)
    paint_rect(img, 32, 64, 32, 32, tile_sepal)

    write_png_rgba(TEX_PATH, 128, 128, img)
    print(f"Wrote 128x128 texture: {TEX_PATH}")


def uv_box(u, v, su, sv):
    return {
        "north": {"uv": [u, v], "uv_size": [su, sv]},
        "east": {"uv": [u, v], "uv_size": [su, sv]},
        "south": {"uv": [u, v], "uv_size": [su, sv]},
        "west": {"uv": [u, v], "uv_size": [su, sv]},
        "up": {"uv": [u, v], "uv_size": [su, sv]},
        "down": {"uv": [u, v], "uv_size": [su, sv]},
    }


def make_cube(origin, size, tile_uv, pivot=None, rotation=None, inflate=0):
    u, v = tile_uv
    c = {
        "origin": [round(x, 3) for x in origin],
        "size": [round(x, 3) for x in size],
        "uv": uv_box(u + 2, v + 2, 28, 28),
    }
    if pivot is not None:
        c["pivot"] = [round(x, 3) for x in pivot]
    if rotation is not None and any(val != 0 for val in rotation):
        c["rotation"] = [round(x, 3) for x in rotation]
    if inflate:
        c["inflate"] = inflate
    return c


def make_petal_outer(pivot, rot, axis_dir):
    """
    Build a sculpted 5-part curved outer petal around `pivot` with base `rot`.
    axis_dir: 'n' (-Z outward), 's' (+Z outward), 'e' (-X outward), 'w' (+X outward)
    """
    px, py, pz = pivot
    UV_OUTER = (64, 0)
    UV_SEPAL = (32, 64)
    cubes = []

    if axis_dir in ("n", "s"):
        z_sign = -1 if axis_dir == "n" else 1
        # 1. Cupped petal base
        z_base = pz - 1.1 if axis_dir == "n" else pz + 0.3
        cubes.append(make_cube([-2.0, py, z_base], [4.0, 2.2, 0.8], UV_OUTER, pivot, rot))
        # 2. Wide flared mid body
        z_mid = pz - 1.25 if axis_dir == "n" else pz + 0.35
        cubes.append(make_cube([-2.3, py + 2.1, z_mid], [4.6, 2.8, 0.9], UV_OUTER, pivot, rot))
        # 3. Raised central midrib ridge
        z_rib = pz - 1.45 if axis_dir == "n" else pz + 0.85
        cubes.append(make_cube([-0.6, py + 1.4, z_rib], [1.2, 4.8, 0.6], UV_OUTER, pivot, rot))
        # 4. Inward-tapered upper blade
        z_up = pz - 1.05 if axis_dir == "n" else pz + 0.3
        cubes.append(make_cube([-1.65, py + 4.8, z_up], [3.3, 2.1, 0.75], UV_OUTER, pivot, rot))
        # 5. Pointed lotus tip
        z_tip = pz - 0.85 if axis_dir == "n" else pz + 0.25
        cubes.append(make_cube([-0.9, py + 6.8, z_tip], [1.8, 1.5, 0.6], UV_OUTER, pivot, rot))
        # 6. Outer thorny sepal brace at base
        z_sep = pz - 1.35 if axis_dir == "n" else pz + 0.85
        cubes.append(make_cube([-1.2, py - 0.1, z_sep], [2.4, 2.4, 0.5], UV_SEPAL, pivot, rot))
    else:
        x_base = px - 1.1 if axis_dir == "e" else px + 0.3
        cubes.append(make_cube([x_base, py, -2.0], [0.8, 2.2, 4.0], UV_OUTER, pivot, rot))
        x_mid = px - 1.25 if axis_dir == "e" else px + 0.35
        cubes.append(make_cube([x_mid, py + 2.1, -2.3], [0.9, 2.8, 4.6], UV_OUTER, pivot, rot))
        x_rib = px - 1.45 if axis_dir == "e" else px + 0.85
        cubes.append(make_cube([x_rib, py + 1.4, -0.6], [0.6, 4.8, 1.2], UV_OUTER, pivot, rot))
        x_up = px - 1.05 if axis_dir == "e" else px + 0.3
        cubes.append(make_cube([x_up, py + 4.8, -1.65], [0.75, 2.1, 3.3], UV_OUTER, pivot, rot))
        x_tip = px - 0.85 if axis_dir == "e" else px + 0.25
        cubes.append(make_cube([x_tip, py + 6.8, -0.9], [0.6, 1.5, 1.8], UV_OUTER, pivot, rot))
        x_sep = px - 1.35 if axis_dir == "e" else px + 0.85
        cubes.append(make_cube([x_sep, py - 0.1, -1.2], [0.5, 2.4, 2.4], UV_SEPAL, pivot, rot))

    return cubes


def make_petal_diag(pivot, cube_rot, is_north, scale=1.0, is_inner=False):
    """Build sculpted diagonal outer (ne/nw/se/sw) or inner (ne/nw/se/sw) petal."""
    px, py, pz = pivot
    UV = (96, 0) if is_inner else (64, 0)
    z_off = -0.5 if is_north else -0.25
    w1 = 2.8 * scale
    w2 = 3.2 * scale
    w3 = 2.2 * scale
    w4 = 1.15 * scale
    cubes = [
        make_cube([px - w1 / 2, py, pz + z_off], [w1, 2.1 * scale, 0.72], UV, pivot, cube_rot),
        make_cube([px - w2 / 2, py + 2.0 * scale, pz + z_off - (0.1 if is_north else -0.05)], [w2, 2.6 * scale, 0.75], UV, pivot, cube_rot),
        make_cube([px - 0.45, py + 1.1 * scale, pz + z_off - (0.25 if is_north else -0.25)], [0.9, 4.2 * scale, 0.5], UV, pivot, cube_rot),
        make_cube([px - w3 / 2, py + 4.5 * scale, pz + z_off + (0.05 if is_north else -0.05)], [w3, 1.8 * scale, 0.65], UV, pivot, cube_rot),
        make_cube([px - w4 / 2, py + 6.2 * scale, pz + z_off + (0.1 if is_north else -0.1)], [w4, 1.3 * scale, 0.55], UV, pivot, cube_rot),
    ]
    return cubes


def build_lotus_geo_128():
    UV_MUD = (0, 0)
    UV_PAD = (32, 0)
    UV_CORE = (0, 32)
    UV_FLASH = (32, 32)
    UV_RING = (64, 32)
    UV_SPORE = (96, 32)
    UV_STAMEN = (0, 64)
    UV_SEPAL = (32, 64)

    bones = []
    bones.append({"name": "root", "pivot": [0, 0, 0]})

    # 1. Detailed swamp mound, lilypad discs, gnarled roots, and outer sepals
    sprout_cubes = [
        make_cube([-8.2, 0.0, -8.2], [16.4, 0.85, 16.4], UV_MUD),
        make_cube([-6.4, 0.8, -6.4], [12.8, 0.65, 12.8], UV_MUD, [0, 1.1, 0], [0, 22.5, 0]),
        make_cube([-6.8, 1.35, -6.8], [13.6, 0.5, 13.6], UV_PAD),
        make_cube([-5.6, 1.85, -5.6], [11.2, 0.45, 11.2], UV_PAD, [0, 1.6, 0], [0, -45, 0]),
        # 4 gnarled corner roots gripping the mud
        make_cube([-7.8, 0.6, -1.1], [3.6, 1.2, 2.2], UV_MUD, [-5.0, 1.0, 0], [0, 45, 12]),
        make_cube([4.2, 0.6, -1.1], [3.6, 1.2, 2.2], UV_MUD, [5.0, 1.0, 0], [0, -45, -12]),
        make_cube([-7.8, 0.6, -1.1], [3.6, 1.2, 2.2], UV_MUD, [-5.0, 1.0, 0], [0, -45, 12]),
        make_cube([4.2, 0.6, -1.1], [3.6, 1.2, 2.2], UV_MUD, [5.0, 1.0, 0], [0, 45, -12]),
        # 4 low calyx sepal leaves around flower pedestal
        make_cube([-1.6, 1.9, -6.6], [3.2, 0.65, 2.6], UV_SEPAL, [0, 2.0, -4.2], [14, 0, 0]),
        make_cube([-1.6, 1.9, 4.0], [3.2, 0.65, 2.6], UV_SEPAL, [0, 2.0, 4.2], [-14, 0, 0]),
        make_cube([-6.6, 1.9, -1.6], [2.6, 0.65, 3.2], UV_SEPAL, [-4.2, 2.0, 0], [0, 0, -14]),
        make_cube([4.0, 1.9, -1.6], [2.6, 0.65, 3.2], UV_SEPAL, [4.2, 2.0, 0], [0, 0, 14]),
    ]
    bones.append({"name": "sprout_ground", "pivot": [0, 0, 0], "parent": "root", "cubes": sprout_cubes})

    bones.append({"name": "lotus_flower", "pivot": [0, 1, 0], "parent": "root"})

    # 2. Intricate multi-faceted bud_core + 6 surrounding golden stamens
    core_cubes = [
        make_cube([-1.8, 2.5, -1.8], [3.6, 1.2, 3.6], UV_SEPAL),
        make_cube([-1.65, 3.5, -1.65], [3.3, 3.2, 3.3], UV_CORE),
        make_cube([-1.35, 3.8, -1.35], [2.7, 2.8, 2.7], UV_CORE, [0, 5.2, 0], [0, 45, 0]),
        make_cube([-1.05, 6.5, -1.05], [2.1, 1.5, 2.1], UV_CORE, [0, 7.2, 0], [0, -45, 0]),
        make_cube([-0.55, 7.8, -0.55], [1.1, 1.0, 1.1], UV_CORE),
    ]
    # 6 golden stamen stalks around core
    for idx in range(6):
        ang = idx * 60.0
        rad = math.radians(ang)
        sx = math.cos(rad) * 1.9
        sz = math.sin(rad) * 1.9
        core_cubes.append(
            make_cube(
                [sx - 0.3, 3.6, sz - 0.3],
                [0.6, 3.0, 0.6],
                UV_STAMEN,
                [sx, 3.6, sz],
                [math.sin(rad) * 14, 0, -math.cos(rad) * 14],
            )
        )
    bones.append({"name": "bud_core", "pivot": [0, 5.5, 0], "parent": "lotus_flower", "cubes": core_cubes})

    # 3. 4 Cardinal Outer Petals
    bones.append({"name": "outer_n", "pivot": [0, 2.2, -4.4], "parent": "lotus_flower", "cubes": make_petal_outer([0, 2.2, -4.4], [-12, 0, 0], "n")})
    bones.append({"name": "outer_s", "pivot": [0, 2.2, 4.4], "parent": "lotus_flower", "cubes": make_petal_outer([0, 2.2, 4.4], [12, 0, 0], "s")})
    bones.append({"name": "outer_e", "pivot": [-4.4, 2.2, 0], "parent": "lotus_flower", "cubes": make_petal_outer([-4.4, 2.2, 0], [0, 0, 12], "e")})
    bones.append({"name": "outer_w", "pivot": [4.4, 2.2, 0], "parent": "lotus_flower", "cubes": make_petal_outer([4.4, 2.2, 0], [0, 0, -12], "w")})

    # 4. 4 Diagonal Inner Petals (matching exact bone pivots & rotations!)
    bones.append({"name": "inner_ne", "pivot": [-2.4, 2.8, -2.4], "parent": "lotus_flower", "rotation": [0, 45, 0], "cubes": make_petal_diag([-2.4, 2.8, -2.4], [-8, 0, 0], True, scale=0.92, is_inner=True)})
    bones.append({"name": "inner_nw", "pivot": [2.4, 2.8, -2.4], "parent": "lotus_flower", "rotation": [0, -45, 0], "cubes": make_petal_diag([2.4, 2.8, -2.4], [-8, 0, 0], True, scale=0.92, is_inner=True)})
    bones.append({"name": "inner_se", "pivot": [-2.4, 2.8, 2.4], "parent": "lotus_flower", "rotation": [0, -45, 0], "cubes": make_petal_diag([-2.4, 2.8, 2.4], [8, 0, 0], False, scale=0.92, is_inner=True)})
    bones.append({"name": "inner_sw", "pivot": [2.4, 2.8, 2.4], "parent": "lotus_flower", "rotation": [0, 45, 0], "cubes": make_petal_diag([2.4, 2.8, 2.4], [8, 0, 0], False, scale=0.92, is_inner=True)})

    # 5. 4 Diagonal Outer Petals (matching exact bone pivots & rotations!)
    bones.append({"name": "outer_ne", "pivot": [-3.8, 2.2, -3.8], "parent": "lotus_flower", "rotation": [0, 45, 0], "cubes": make_petal_diag([-3.8, 2.2, -3.8], [-12, 0, 0], True, scale=1.0, is_inner=False)})
    bones.append({"name": "outer_nw", "pivot": [3.8, 2.2, -3.8], "parent": "lotus_flower", "rotation": [0, -45, 0], "cubes": make_petal_diag([3.8, 2.2, -3.8], [-12, 0, 0], True, scale=1.0, is_inner=False)})
    bones.append({"name": "outer_se", "pivot": [-3.8, 2.2, 3.8], "parent": "lotus_flower", "rotation": [0, -45, 0], "cubes": make_petal_diag([-3.8, 2.2, 3.8], [12, 0, 0], False, scale=1.0, is_inner=False)})
    bones.append({"name": "outer_sw", "pivot": [3.8, 2.2, 3.8], "parent": "lotus_flower", "rotation": [0, 45, 0], "cubes": make_petal_diag([3.8, 2.2, 3.8], [12, 0, 0], False, scale=1.0, is_inner=False)})

    # 6. Explosion VFX bones (100% compatible with bud_explode!)
    bones.append({"name": "fx_blast", "pivot": [0, 6, 0], "parent": "root"})
    bones.append({
        "name": "fx_flash", "pivot": [0, 6, 0], "parent": "fx_blast",
        "cubes": [
            make_cube([-3.0, 3.0, -3.0], [6.0, 6.0, 6.0], UV_FLASH),
            make_cube([-2.6, 3.4, -2.6], [5.2, 5.2, 5.2], UV_FLASH, [0, 6, 0], [-45, -45, 0]),
        ],
    })
    ring_cubes = [
        make_cube([-4.6, 1.0, -6.2], [9.2, 0.8, 1.4], UV_RING),
        make_cube([-4.6, 1.0, 4.8], [9.2, 0.8, 1.4], UV_RING),
        make_cube([-6.2, 1.0, -4.6], [1.4, 0.8, 9.2], UV_RING),
        make_cube([4.8, 1.0, -4.6], [1.4, 0.8, 9.2], UV_RING),
        make_cube([-5.2, 1.0, -5.2], [2.4, 0.8, 1.4], UV_RING, [-4.0, 1.4, -4.5], [0, 45, 0]),
        make_cube([2.8, 1.0, -5.2], [2.4, 0.8, 1.4], UV_RING, [4.0, 1.4, -4.5], [0, -45, 0]),
        make_cube([-5.2, 1.0, 3.8], [2.4, 0.8, 1.4], UV_RING, [-4.0, 1.4, 4.5], [0, -45, 0]),
        make_cube([2.8, 1.0, 3.8], [2.4, 0.8, 1.4], UV_RING, [4.0, 1.4, 4.5], [0, 45, 0]),
    ]
    bones.append({"name": "fx_ring", "pivot": [0, 1.2, 0], "parent": "fx_blast", "cubes": ring_cubes})

    spore_rots = [[-25, -45, 0], [25, -45, 0], [0, -45, 25], [0, -45, -25]]
    for i, srot in enumerate(spore_rots, 1):
        bones.append({
            "name": f"fx_spore_{i}", "pivot": [0, 6, 0], "parent": "fx_blast",
            "cubes": [
                make_cube([-1.0, 5.0, -1.0], [2.0, 2.0, 2.0], UV_SPORE, [0, 6, 0], srot),
                make_cube([-0.6, 4.5, -0.6], [1.2, 3.0, 1.2], UV_SPORE, [0, 6, 0], srot),
            ],
        })

    LOTUS_SCALE = 1.65

    def _scale_vec(vec):
        return [round(v * LOTUS_SCALE, 3) for v in vec]

    for bone in bones:
        if "pivot" in bone:
            bone["pivot"] = _scale_vec(bone["pivot"])
        for cube in bone.get("cubes", []):
            cube["origin"] = _scale_vec(cube["origin"])
            cube["size"] = _scale_vec(cube["size"])
            if "pivot" in cube:
                cube["pivot"] = _scale_vec(cube["pivot"])
            if "inflate" in cube:
                cube["inflate"] = round(cube["inflate"] * LOTUS_SCALE, 3)

    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.explosive_bud",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": 4,
                    "visible_bounds_offset": [0, 1.2, 0],
                },
                "bones": bones,
            }
        ],
    }

    with open(GEO_PATH, "w", encoding="utf-8") as f:
        json.dump(geo, f, separators=(",", ":"))
    cube_total = sum(len(b.get("cubes", [])) for b in bones)
    print(f"Wrote 128x128 geo: {GEO_PATH} ({len(bones)} bones, {cube_total} cubes)")


if __name__ == "__main__":
    build_lotus_texture_128()
    build_lotus_geo_128()
