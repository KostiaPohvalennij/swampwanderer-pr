import argparse
import json
import math
import os
import random
import sys
from collections import deque

from PIL import Image

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import EXIT_VERIFY_ERROR, ROOT, BuildLogger

log = BuildLogger("build_lich_weapons")
RES = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")


def hex_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def lerp_c(c1, c2, t: float, a: int | None = None) -> tuple[int, int, int, int]:
    t = max(0.0, min(1.0, float(t)))
    out_a = c1[3] if a is None else a
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
        int(round(out_a)),
    )


def scale_rgb(c, factor: float, a: int | None = None) -> tuple[int, int, int, int]:
    out_a = c[3] if a is None else a
    return (
        max(0, min(255, int(round(c[0] * factor)))),
        max(0, min(255, int(round(c[1] * factor)))),
        max(0, min(255, int(round(c[2] * factor)))),
        out_a,
    )


def make_face_uv(u: float, v: float, su: float, sv: float) -> dict:
    return {"uv": [float(u), float(v)], "uv_size": [float(su), float(sv)]}


def box_faces(u0: int, v0: int, w: int, h: int, d: int) -> dict:
    w = max(1, int(w))
    h = max(1, int(h))
    d = max(1, int(d))
    return {
        "up": make_face_uv(u0 + d, v0, w, d),
        "down": make_face_uv(u0 + d + w, v0, w, d),
        "west": make_face_uv(u0, v0 + d, d, h),
        "north": make_face_uv(u0 + d, v0 + d, w, h),
        "east": make_face_uv(u0 + d + w, v0 + d, d, h),
        "south": make_face_uv(u0 + 2 * d + w, v0 + d, w, h),
    }


def shared_rect_faces(
    side_uv: tuple[int, int, int, int],
    edge_uv: tuple[int, int, int, int],
    cap_uv: tuple[int, int, int, int],
) -> dict:
    su, sv, sw, sh = side_uv
    eu, ev, ew, eh = edge_uv
    cu, cv, cw, ch = cap_uv
    return {
        "east": make_face_uv(su, sv, sw, sh),
        "west": make_face_uv(su, sv, sw, sh),
        "north": make_face_uv(eu, ev, ew, eh),
        "south": make_face_uv(eu, ev, ew, eh),
        "up": make_face_uv(cu, cv, cw, ch),
        "down": make_face_uv(cu, cv, cw, ch),
    }


def paint_weathered_metal(
    px,
    x0: int,
    y0: int,
    w: int,
    h: int,
    base_hi,
    base_dark,
    edge_wear,
    rng: random.Random,
    vertical_grad: bool = True,
    ao_border: bool = True,
    scratches: int = 6,
    rust_tint=None,
):
    if rust_tint is None:
        rust_tint = hex_rgba("#3B241C")
    for dy in range(h):
        for dx in range(w):
            t = (dy / max(1, h - 1)) if vertical_grad else (dx / max(1, w - 1))
            n = (rng.random() - 0.5) * 0.16
            c = lerp_c(base_hi, base_dark, min(1.0, max(0.0, t + n)))
            # Subtle mottled oxidation / aged patina patches
            if rng.random() < 0.14:
                c = lerp_c(c, rust_tint, 0.25 + rng.random() * 0.2)
            if ao_border and w >= 4 and h >= 4:
                if dx == 0 or dy == h - 1:
                    c = scale_rgb(c, 0.72)
                elif dy == 0 or dx == w - 1:
                    if rng.random() < 0.65:
                        c = lerp_c(c, edge_wear, 0.52)
                    else:
                        c = scale_rgb(c, 1.18)
            px[x0 + dx, y0 + dy] = c

    for _ in range(scratches):
        if w < 3 or h < 3:
            break
        sx = rng.randint(1, w - 2)
        sy = rng.randint(1, h - 2)
        length = rng.randint(2, max(3, min(8, max(w, h) // 3)))
        dir_x = rng.choice((-1, 0, 1))
        dir_y = 1 if dir_x == 0 else rng.choice((-1, 1))
        for step in range(length):
            cx, cy = sx + dir_x * step, sy + dir_y * step
            if 0 <= cx < w and 0 <= cy < h:
                px[x0 + cx, y0 + cy] = lerp_c(px[x0 + cx, y0 + cy], edge_wear, 0.62)
                if cy + 1 < h:
                    px[x0 + cx, y0 + cy + 1] = scale_rgb(px[x0 + cx, y0 + cy + 1], 0.66)


def paint_tarnished_brass(
    px,
    x0: int,
    y0: int,
    w: int,
    h: int,
    rng: random.Random,
    ao_border: bool = True,
    heavy_age: bool = False,
):
    brass_hi = hex_rgba("#C49D4C") if not heavy_age else hex_rgba("#B58E40")
    brass_mid = hex_rgba("#8A682B") if not heavy_age else hex_rgba("#7A5922")
    brass_sh = hex_rgba("#473212")
    patina = hex_rgba("#3D422F")
    soot = hex_rgba("#241B14")
    for dy in range(h):
        for dx in range(w):
            t = dy / max(1, h - 1)
            c = lerp_c(brass_hi, brass_mid, min(1.0, t * 1.15))
            if t > 0.60:
                c = lerp_c(c, brass_sh, (t - 0.60) / 0.40)
            n = (rng.random() - 0.5) * 0.18
            c = scale_rgb(c, 1.0 + n)
            if rng.random() < (0.22 if heavy_age else 0.14):
                c = lerp_c(c, patina if rng.random() < 0.55 else soot, 0.44)
            if ao_border and w >= 3 and h >= 3:
                if dx == 0 or dy == h - 1:
                    c = lerp_c(c, brass_sh, 0.72)
                elif dy == 0:
                    c = scale_rgb(c, 1.18)
            px[x0 + dx, y0 + dy] = c


def prune_floating_alpha_pixels(px, x0: int, y0: int, w: int, h: int) -> None:
    opaque = set()
    for dy in range(h):
        for dx in range(w):
            if px[x0 + dx, y0 + dy][3] > 0:
                opaque.add((dx, dy))
    if not opaque:
        return
    visited = set()
    largest = set()
    for node in opaque:
        if node in visited:
            continue
        comp = set()
        q = deque([node])
        visited.add(node)
        while q:
            cx, cy = q.popleft()
            comp.add((cx, cy))
            for nx, ny in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                if (nx, ny) in opaque and (nx, ny) not in visited:
                    visited.add((nx, ny))
                    q.append((nx, ny))
        if len(comp) > len(largest):
            largest = comp
    for dx, dy in opaque - largest:
        px[x0 + dx, y0 + dy] = (0, 0, 0, 0)


# ==============================================================================
# 1. LICH BLACK KATANA (Clean De-Noised Obsidian Blade, Crisp Tsuka-Ito Wrap & RED Runes)
# ==============================================================================

def build_katana_texture(out_path: str) -> None:
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    px = img.load()

    # Clean, noise-free palette matching the revolver's refined hand-painted style
    obs_spine = hex_rgba("#0B0D13")
    obs_flat = hex_rgba("#151922")
    obs_ridge = hex_rgba("#272E3C")
    hamon_wave = hex_rgba("#384050")
    hamon_edge = hex_rgba("#586278")

    # Authentic Japanese Tsuka-Ito black silk braid over crimson-red rayskin (samegawa) diamonds!
    ito_deep = hex_rgba("#0C0E13")
    ito_base = hex_rgba("#171A22")
    ito_hi = hex_rgba("#272C37")
    same_core = hex_rgba("#CF2633")   # Crisp crimson-red rayskin center highlight
    same_hi = hex_rgba("#B41D29")     # Rich blood-crimson rayskin
    same_mid = hex_rgba("#8C141E")    # Deep aged crimson rayskin tone
    same_ao = hex_rgba("#520A11")     # Recessed dark-crimson shadow under overlapping black braid

    gold_hi = hex_rgba("#C8A456")
    gold_mid = hex_rgba("#947334")
    gold_sh = hex_rgba("#543E19")
    lacquer_blk = hex_rgba("#11141C")
    lacquer_mid = hex_rgba("#1A1F2B")

    rune_red_core = hex_rgba("#FF4854")
    rune_red_mid = hex_rgba("#D11D2C")
    rune_red_glow = hex_rgba("#4F0B13")

    # --- Region A: High-Res 1:1 Square-Pixel Tsuka-Ito Diamond Wrap [104..127, 0..89] (ZERO noise!) ---
    # Broad side face [112..127, 0..89] (16x90, 10 crisp 9px cells matching 1.68x9.50 handle aspect 1:1!)
    for dy in range(90):
        sec_idx = dy // 9
        sy = dy % 9  # 0..8, diamond equator at sy = 4.0
        yc = (sy - 4.0) if sy >= 4 else (sy + 5.0)  # relative to X-crossing center at sy = 8.5 / -0.5
        if sy >= 4:
            yc_cross = sy - 8.5
            cross_parity = sec_idx % 2
        else:
            yc_cross = sy + 0.5
            cross_parity = (sec_idx - 1) % 2

        for dx in range(16):
            ax = abs(dx - 7.5)
            ay = abs(sy - 4.0)
            # Crisp 10x5 horizontal lozenge (2 - 6 - 10 - 6 - 2 px silhouette, just like real katana photo!)
            d_diamond = (ax / 4.6) + (ay / 2.6)

            if d_diamond <= 1.0:
                # Inside crimson-red rayskin (samegawa) diamond: smooth & rich, zero checkerboard noise
                if d_diamond >= 0.77:
                    # Clean recessed shadow right under the overlapping black silk ribbon
                    c = same_ao if sy <= 3 else lerp_c(same_ao, same_mid, 0.45)
                elif ax <= 1.6 and ay <= 1.0:
                    c = same_core
                else:
                    t_in = d_diamond / 0.77
                    c = lerp_c(same_hi, same_mid, t_in * 0.75)
            else:
                # Smooth matte-black X-crossed tsuka-ito silk ribbons (hineri-maki, zero dither!)
                xc = dx - 7.5
                # Distance to the two crossing diagonal silk ribbons (+/- ~30 deg)
                da = abs(yc_cross - 0.54 * xc)
                db = abs(yc_cross + 0.54 * xc)
                d_over = da if cross_parity == 0 else db
                d_under = db if cross_parity == 0 else da

                if d_diamond <= 1.23:
                    # Crisp folded inner edge of silk ribbon framing the white diamond
                    c = ito_deep
                elif abs(d_over - 1.55) < 0.42 and d_under < 1.65:
                    # Crisp 1px overlap crease where the under-ribbon tucks beneath the over-ribbon
                    c = ito_deep
                else:
                    d_band = d_over if d_over <= 1.55 else min(d_over, d_under)
                    crown = max(0.0, 1.0 - (d_band / 1.55) ** 1.6)
                    c = lerp_c(ito_base, ito_hi, crown * 0.82)

                # Smooth cylindrical edge rounding toward front/rear spine of handle
                if ax >= 5.5:
                    edge_t = (ax - 5.5) / 2.0
                    c = lerp_c(c, ito_deep, edge_t * 0.60)
            px[112 + dx, dy] = c

    # Narrow front/rear rounded handle spine [108..111, 0..89] (4x90, aligned to 9px diamond pitch!)
    for dy in range(90):
        sy = dy % 9
        for dx in range(4):
            edge_curve = abs((dx - 1.5) / 1.5)
            if sy == 4:
                c = ito_deep
            else:
                fold_crown = 1.0 - abs(((sy - 4) % 9) - 4.5) / 4.5
                c = lerp_c(ito_base, ito_hi, (1.0 - edge_curve * 0.70) * (0.45 + 0.45 * fold_crown))
            px[108 + dx, dy] = c

    # --- Region B: Smooth Noise-Free Antique Gold Fittings (Fuchi, Kashira, Habaki, Rim) [26..55, 0..31] ---
    for dy in range(32):
        for dx in range(26, 56):
            u_local = (dx - 26) % 12
            cyl = abs((u_local - 5.5) / 5.5)
            v_t = (dy % 16) / 15.0
            c = lerp_c(gold_hi, gold_mid, cyl * 0.50 + v_t * 0.32)
            if v_t > 0.75:
                c = lerp_c(c, gold_sh, (v_t - 0.75) / 0.25 * 0.65)
            if (dy % 16) == 0:
                c = lerp_c(c, gold_hi, 0.45)
            elif (dy % 16) == 15:
                c = lerp_c(c, gold_sh, 0.60)
            px[dx, dy] = c

    # Smooth satin Habaki collar [26..43, 16..31] — clean metallic sheen + subtle machi notch line (no diagonal stripe noise!)
    for dy in range(17, 30):
        v_hab = (dy - 17) / 12.0
        for dx in range(27, 43):
            u_hab = (dx - 27) / 15.0
            sheen = math.exp(-((u_hab - 0.35) / 0.28) ** 2) * 0.45
            c = lerp_c(gold_mid, gold_hi, sheen + (1.0 - v_hab) * 0.22)
            if dy == 17:
                c = lerp_c(c, gold_hi, 0.40)
            elif dy == 29:
                c = lerp_c(c, gold_sh, 0.55)
            elif dx == 37:
                c = lerp_c(c, gold_sh, 0.35)
            px[dx, dy] = c

    # --- Region C: Clean Noise-Free DMC5 Double-Lobed Horned Yamato Tsuba [60..107, 0..63] ---
    tx0, ty0, tw, th = 60, 0, 48, 64
    for dy in range(th):
        ny = (dy - (th - 1) / 2.0) / ((th - 1) / 2.0)
        ay = abs(ny)
        for dx in range(tw):
            nx = (dx - (tw - 1) / 2.0) / ((tw - 1) / 2.0)
            ax = abs(nx)

            in_body = False
            on_rim = False
            max_y_lobe = 0.78 * math.sqrt(max(0.0, 1.0 - (ax / 0.92) ** 2.4))
            if 0.16 <= ax <= 0.62:
                horn_peak = 0.96 * math.exp(-((ax - 0.27) / 0.16) ** 2)
                max_y = max(max_y_lobe, horn_peak)
            elif ax < 0.16:
                max_y = 0.50 + (ax / 0.16) * 0.44
            else:
                max_y = max_y_lobe

            if ax <= 0.92 and ay <= max_y:
                in_body = True
                if ax >= 0.82 or ay >= max_y - 0.095 or (ax < 0.22 and ay >= max_y - 0.11):
                    on_rim = True

            if not in_body:
                continue

            if ax <= 0.13 and ay <= 0.36:
                if ax >= 0.09 or ay >= 0.31:
                    px[tx0 + dx, ty0 + dy] = lerp_c(gold_hi, gold_sh, (dy / th) * 0.65)
                else:
                    px[tx0 + dx, ty0 + dy] = obs_spine
                continue

            oval_d = ((ax - 0.36) / 0.135) ** 2 + (ay / 0.24) ** 2
            if oval_d < 0.68:
                continue
            elif oval_d <= 1.08:
                px[tx0 + dx, ty0 + dy] = lerp_c(gold_hi, gold_mid, 0.25 + 0.5 * (dy / th))
                continue

            if on_rim:
                shade = 0.18 + 0.58 * (dy / th)
                px[tx0 + dx, ty0 + dy] = lerp_c(gold_hi, gold_sh, min(1.0, max(0.0, shade)))
            else:
                rad_t = min(1.0, math.hypot(ax, ay) / 0.85)
                px[tx0 + dx, ty0 + dy] = lerp_c(lacquer_mid, lacquer_blk, rad_t * 0.85)

    trefoil_centers = [
        (0.46, 0.48), (0.64, 0.38), (0.72, 0.14), (0.58, 0.60), (0.34, 0.66),
    ]
    for cx_n, cy_n in trefoil_centers:
        for sx_sign in (-1, 1):
            for sy_sign in (-1, 1):
                px_c = int(round((tw - 1) / 2.0 + sx_sign * cx_n * ((tw - 1) / 2.0)))
                py_c = int(round((th - 1) / 2.0 + sy_sign * cy_n * ((th - 1) / 2.0)))
                for ox, oy in ((0, -1), (-1, 1), (1, 1)):
                    gx, gy = tx0 + px_c + ox, ty0 + py_c + oy
                    if tx0 <= gx < tx0 + tw and ty0 <= gy < ty0 + th and px[gx, gy][3] > 0:
                        px[gx, gy] = gold_hi if oy == -1 else gold_mid

    prune_floating_alpha_pixels(px, tx0, ty0, tw, th)

    # --- Region D: Sleek Clean Obsidian Blade + Smooth Wavy Hamon + Crisp RED Runes [0..63, 52..127] ---
    for sec_idx, sx0 in enumerate((0, 16, 32)):
        for dy in range(52, 128):
            y_rel = dy - 52
            # Smooth rhythmic Japanese gunome-midare wavy hamon line (like user's photo, in dark obsidian-gunmetal!)
            wave = abs(math.sin((y_rel + sec_idx * 25) * 0.36)) * 1.35
            hamon_split = 11.4 + wave
            for dx in range(16):
                gx = sx0 + dx
                if dx < 6:
                    # Smooth dark spine flat (shinogi-ji)
                    c = lerp_c(obs_spine, obs_flat, dx / 5.0)
                elif dx == 6:
                    # Crisp continuous shinogi ridge line!
                    c = obs_ridge
                elif dx < hamon_split - 0.65:
                    # Smooth lower blade bevel (ji)
                    t = (dx - 6) / max(1.0, hamon_split - 6.0)
                    c = lerp_c(obs_flat, hex_rgba("#1E2430"), t * 0.85)
                elif dx < hamon_split + 0.55:
                    # Soft misty habuchi / hamon transition wave
                    c = hamon_wave
                else:
                    # Clean razor-sharp dark gunmetal cutting edge
                    edge_t = (dx - hamon_split) / max(1.0, 15.0 - hamon_split)
                    c = lerp_c(hamon_wave, hamon_edge, min(1.0, edge_t * 0.95))
                px[gx, dy] = c

    # Crisp Connected RED Lich Kanji/Runes along lower blade flat [1..5, 92..122] (sharp 1px strokes, no blurry halo!)
    rune_glyphs = [
        # Glyph 1: Crowned blade-gate kanji
        [(0, 0), (1, 0), (2, 0), (3, 0), (4, 0), (2, 1), (0, 2), (1, 2), (2, 2), (3, 2), (4, 2), (1, 3), (3, 3), (1, 4), (3, 4), (0, 5), (3, 5)],
        # Glyph 2: Soul-seal sigil
        [(1, 0), (2, 0), (3, 0), (2, 1), (0, 2), (1, 2), (2, 2), (3, 2), (4, 2), (2, 3), (1, 4), (2, 4), (3, 4), (2, 5)],
        # Glyph 3: Cursed crescent-cross rune
        [(0, 0), (1, 0), (2, 0), (3, 0), (1, 1), (3, 1), (1, 2), (2, 2), (3, 2), (2, 3), (2, 4), (1, 5), (2, 5), (3, 5)],
        # Glyph 4: Eclipse fang rune
        [(0, 0), (2, 0), (4, 0), (1, 1), (2, 1), (3, 1), (2, 2), (0, 3), (1, 3), (2, 3), (3, 3), (4, 3), (2, 4), (1, 5), (3, 5)],
    ]
    for g_idx, glyph in enumerate(rune_glyphs):
        gy0 = 92 + g_idx * 8
        glyph_set = set(glyph)
        for rx, ry in glyph:
            gx, gy = 1 + rx, gy0 + ry + 1
            if (rx, ry + 1) not in glyph_set and 0 <= gx < 16 and 52 <= gy < 128:
                px[gx, gy] = lerp_c(px[gx, gy], rune_red_glow, 0.85)
        for rx, ry in glyph:
            gx, gy = 1 + rx, gy0 + ry
            if 0 <= gx < 16 and 52 <= gy < 128:
                px[gx, gy] = rune_red_core if ry in (0, 2) else rune_red_mid

    # Clean noise-free spine [48..55, 52..127] & edge [56..59, 52..127] strips
    for dy in range(52, 128):
        for dx in range(8):
            curve = abs((dx - 3.5) / 3.5)
            px[48 + dx, dy] = lerp_c(obs_flat, obs_spine, curve * 0.85)
        for dx in range(4):
            curve = abs((dx - 1.5) / 1.5)
            px[56 + dx, dy] = lerp_c(hamon_edge, hamon_wave, curve * 0.85)

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    img.save(out_path, "PNG")


def build_katana_geo(out_path: str) -> None:
    bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {
            "name": "hilt",
            "parent": "root",
            "pivot": [0, 0, 0],
            "cubes": [
                # Smooth oval-contoured tsuka handle: 1:1 square-pixel 16x90 diamond wrap + subtle rounded front/rear braid edges
                {
                    "origin": [-0.54, -5.80, -0.84],
                    "size": [1.08, 9.50, 1.68],
                    "pivot": [0, 0, 0],
                    "uv": {
                        "west": make_face_uv(112, 0, 16, 90),
                        "east": make_face_uv(128, 0, -16, 90),
                        "north": make_face_uv(108, 0, 4, 90),
                        "south": make_face_uv(108, 0, 4, 90),
                        "up": make_face_uv(108, 0, 4, 4),
                        "down": make_face_uv(108, 0, 4, 4),
                    },
                },
                {
                    "origin": [-0.40, -5.80, -0.92],
                    "size": [0.80, 9.50, 0.08],
                    "pivot": [0, 0, 0],
                    "uv": {
                        "west": make_face_uv(112, 0, 1, 90),
                        "east": make_face_uv(113, 0, -1, 90),
                        "north": make_face_uv(108, 0, 4, 90),
                        "south": make_face_uv(108, 0, 4, 90),
                        "up": make_face_uv(108, 0, 4, 2),
                        "down": make_face_uv(108, 0, 4, 2),
                    },
                },
                {
                    "origin": [-0.40, -5.80, 0.84],
                    "size": [0.80, 9.50, 0.08],
                    "pivot": [0, 0, 0],
                    "uv": {
                        "west": make_face_uv(127, 0, 1, 90),
                        "east": make_face_uv(128, 0, -1, 90),
                        "north": make_face_uv(108, 0, 4, 90),
                        "south": make_face_uv(108, 0, 4, 90),
                        "up": make_face_uv(108, 0, 4, 2),
                        "down": make_face_uv(108, 0, 4, 2),
                    },
                },
                # Smooth antique-gold Fuchi collar (top of handle)
                {
                    "origin": [-0.66, 3.65, -1.04],
                    "size": [1.32, 0.80, 2.08],
                    "pivot": [0, 4.0, 0],
                    "uv": box_faces(26, 0, 4, 4, 6),
                },
                # Smooth solid antique-gold Kashira pommel cap (bottom of handle)
                {
                    "origin": [-0.68, -6.72, -1.06],
                    "size": [1.36, 0.96, 2.12],
                    "pivot": [0, -6.2, 0],
                    "uv": box_faces(26, 0, 4, 4, 6),
                },
                {
                    "origin": [-0.50, -7.02, -0.82],
                    "size": [1.00, 0.34, 1.64],
                    "pivot": [0, -6.9, 0],
                    "uv": box_faces(26, 2, 4, 2, 5),
                },
            ],
        },
        {
            "name": "tsuba",
            "parent": "root",
            "pivot": [0, 4.6, 0],
            "cubes": [
                {
                    "origin": [-2.35, 4.45, -3.15],
                    "size": [4.7, 0.34, 6.3],
                    "pivot": [0, 4.6, 0],
                    "uv": {
                        "up": make_face_uv(60, 0, 48, 64),
                        "down": make_face_uv(60, 64, 48, -64),
                        "east": make_face_uv(120, 120, 4, 2),
                        "west": make_face_uv(120, 120, 4, 2),
                        "north": make_face_uv(120, 120, 4, 2),
                        "south": make_face_uv(120, 120, 4, 2),
                    },
                },
                {
                    "origin": [1.62, 4.46, -1.55],
                    "size": [0.36, 0.32, 3.10],
                    "pivot": [1.80, 4.62, 0],
                    "uv": box_faces(28, 2, 2, 2, 8),
                },
                {
                    "origin": [-1.98, 4.46, -1.55],
                    "size": [0.36, 0.32, 3.10],
                    "pivot": [-1.80, 4.62, 0],
                    "uv": box_faces(28, 2, 2, 2, 8),
                },
                {
                    "origin": [-0.72, 4.35, -1.2],
                    "size": [1.44, 0.55, 2.4],
                    "pivot": [0, 4.6, 0],
                    "uv": box_faces(26, 4, 3, 2, 5),
                },
                {
                    "origin": [0.45, 4.42, -3.05],
                    "size": [0.42, 0.4, 1.25],
                    "pivot": [0.65, 4.62, -2.4],
                    "rotation": [0, 14, 0],
                    "uv": box_faces(42, 2, 2, 2, 4),
                },
                {
                    "origin": [-0.87, 4.42, -3.05],
                    "size": [0.42, 0.4, 1.25],
                    "pivot": [-0.65, 4.62, -2.4],
                    "rotation": [0, -14, 0],
                    "uv": box_faces(42, 2, 2, 2, 4),
                },
                {
                    "origin": [0.45, 4.42, 1.8],
                    "size": [0.42, 0.4, 1.25],
                    "pivot": [0.65, 4.62, 2.4],
                    "rotation": [0, -14, 0],
                    "uv": box_faces(42, 2, 2, 2, 4),
                },
                {
                    "origin": [-0.87, 4.42, 1.8],
                    "size": [0.42, 0.4, 1.25],
                    "pivot": [-0.65, 4.62, 2.4],
                    "rotation": [0, 14, 0],
                    "uv": box_faces(42, 2, 2, 2, 4),
                },
            ],
        },
        {
            "name": "blade_base",
            "parent": "root",
            "pivot": [0, 4.8, 0],
            "cubes": [
                {
                    "origin": [-0.48, 4.85, -1.02],
                    "size": [0.96, 1.55, 2.04],
                    "pivot": [0, 5.5, 0],
                    "uv": shared_rect_faces((27, 17, 14, 12), (30, 17, 6, 12), (30, 17, 6, 12)),
                },
                {
                    "origin": [-0.30, 6.3, -0.18],
                    "size": [0.60, 13.8, 1.05],
                    "pivot": [0, 6.3, 0],
                    "uv": {
                        "east": make_face_uv(0, 52, 10, 76),
                        "west": make_face_uv(10, 52, -10, 76),
                        "south": make_face_uv(48, 52, 6, 76),
                        "north": make_face_uv(48, 52, 6, 76),
                        "up": make_face_uv(48, 52, 6, 8),
                        "down": make_face_uv(48, 52, 6, 8),
                    },
                },
                {
                    "origin": [-0.15, 6.3, -0.96],
                    "size": [0.30, 13.8, 0.84],
                    "pivot": [0, 6.3, 0],
                    "uv": {
                        "east": make_face_uv(8, 52, 8, 76),
                        "west": make_face_uv(16, 52, -8, 76),
                        "north": make_face_uv(56, 52, 4, 76),
                        "south": make_face_uv(50, 52, 4, 76),
                        "up": make_face_uv(56, 52, 4, 6),
                        "down": make_face_uv(56, 52, 4, 6),
                    },
                },
            ],
        },
        {
            "name": "blade_mid",
            "parent": "blade_base",
            "pivot": [0, 19.9, 0.0],
            "rotation": [-2.3, 0, 0],
            "cubes": [
                {
                    "origin": [-0.26, 19.8, -0.14],
                    "size": [0.52, 13.8, 0.96],
                    "pivot": [0, 19.9, 0],
                    "uv": {
                        "east": make_face_uv(16, 52, 10, 76),
                        "west": make_face_uv(26, 52, -10, 76),
                        "south": make_face_uv(48, 52, 5, 76),
                        "north": make_face_uv(48, 52, 5, 76),
                        "up": make_face_uv(48, 52, 5, 8),
                        "down": make_face_uv(48, 52, 5, 8),
                    },
                },
                {
                    "origin": [-0.13, 19.8, -0.88],
                    "size": [0.26, 13.8, 0.78],
                    "pivot": [0, 19.9, 0],
                    "uv": {
                        "east": make_face_uv(24, 52, 8, 76),
                        "west": make_face_uv(32, 52, -8, 76),
                        "north": make_face_uv(56, 52, 4, 76),
                        "south": make_face_uv(50, 52, 4, 76),
                        "up": make_face_uv(56, 52, 4, 6),
                        "down": make_face_uv(56, 52, 4, 6),
                    },
                },
            ],
        },
        {
            "name": "blade_tip",
            "parent": "blade_mid",
            "pivot": [0, 33.4, 0.0],
            "rotation": [-3.0, 0, 0],
            "cubes": [
                {
                    "origin": [-0.22, 33.3, -0.10],
                    "size": [0.44, 11.2, 0.86],
                    "pivot": [0, 33.4, 0],
                    "uv": {
                        "east": make_face_uv(32, 52, 10, 68),
                        "west": make_face_uv(42, 52, -10, 68),
                        "south": make_face_uv(48, 52, 4, 68),
                        "north": make_face_uv(48, 52, 4, 68),
                        "up": make_face_uv(48, 52, 4, 6),
                        "down": make_face_uv(48, 52, 4, 6),
                    },
                },
                {
                    "origin": [-0.11, 33.3, -0.78],
                    "size": [0.22, 11.2, 0.72],
                    "pivot": [0, 33.4, 0],
                    "uv": {
                        "east": make_face_uv(40, 52, 8, 68),
                        "west": make_face_uv(48, 52, -8, 68),
                        "north": make_face_uv(56, 52, 3, 68),
                        "south": make_face_uv(50, 52, 3, 68),
                        "up": make_face_uv(56, 52, 3, 6),
                        "down": make_face_uv(56, 52, 3, 6),
                    },
                },
                {
                    "origin": [-0.18, 44.3, -0.46],
                    "size": [0.36, 1.35, 1.20],
                    "pivot": [0, 44.4, 0.3],
                    "uv": {
                        "east": make_face_uv(35, 52, 13, 10),
                        "west": make_face_uv(48, 52, -13, 10),
                        "south": make_face_uv(48, 52, 4, 10),
                        "north": make_face_uv(56, 52, 3, 10),
                        "up": make_face_uv(48, 52, 4, 6),
                        "down": make_face_uv(48, 52, 4, 6),
                    },
                },
                {
                    "origin": [-0.14, 45.55, -0.14],
                    "size": [0.28, 1.15, 0.86],
                    "pivot": [0, 45.6, 0.3],
                    "uv": {
                        "east": make_face_uv(37, 52, 11, 8),
                        "west": make_face_uv(48, 52, -11, 8),
                        "south": make_face_uv(48, 52, 3, 8),
                        "north": make_face_uv(56, 52, 3, 8),
                        "up": make_face_uv(48, 52, 3, 5),
                        "down": make_face_uv(48, 52, 3, 5),
                    },
                },
                {
                    "origin": [-0.10, 46.6, 0.20],
                    "size": [0.20, 0.95, 0.50],
                    "pivot": [0, 46.6, 0.45],
                    "uv": {
                        "east": make_face_uv(40, 52, 8, 6),
                        "west": make_face_uv(48, 52, -8, 6),
                        "south": make_face_uv(48, 52, 3, 6),
                        "north": make_face_uv(56, 52, 3, 6),
                        "up": make_face_uv(56, 52, 3, 4),
                        "down": make_face_uv(56, 52, 3, 4),
                    },
                },
            ],
        },
    ]

    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.lich_black_katana",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 4.0,
                    "visible_bounds_height": 5.0,
                    "visible_bounds_offset": [0, 1.5, 0],
                },
                "bones": bones,
            }
        ],
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(geo, f, indent=2)


def build_katana_anim(out_path: str) -> None:
    anim = {
        "format_version": "1.8.0",
        "animations": {
            "animation.lich_black_katana.idle_sway": {
                "loop": True,
                "animation_length": 3.0,
                "bones": {
                    "root": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                            "1.5": {"vector": [2.5, 0, -1.8], "easing": "easeInOutSine"},
                            "3.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        }
                    }
                },
            },
            "animation.lich_black_katana.draw_slash": {
                "loop": False,
                "animation_length": 0.75,
                "bones": {
                    "root": {
                        "rotation": {
                            "0.0": {"vector": [-42, 28, -35]},
                            "0.18": {"vector": [-55, 36, -45]},
                            "0.34": {"vector": [68, -42, 52]},
                            "0.75": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        },
                        "position": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.18": {"vector": [-1.2, -0.5, 1.5]},
                            "0.34": {"vector": [1.8, 0.4, -2.6]},
                            "0.75": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        },
                    }
                },
            },
            "animation.lich_black_katana.heavy_combo": {
                "loop": False,
                "animation_length": 1.2,
                "bones": {
                    "root": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.28": {"vector": [-75, 12, -20]},
                            "0.48": {"vector": [82, -14, 18]},
                            "0.76": {"vector": [25, 65, -72]},
                            "1.2": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        }
                    }
                },
            },
        },
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(anim, f, indent=2)


# ==============================================================================
# 2. CONCEPT-ACCURATE LICH WALKER REVOLVER (Clean Octagon Barrel, 6-Chamber Fluted Drum, Curved Grip)
# ==============================================================================

def build_revolver_texture(out_path: str) -> None:
    rng = random.Random(71891)
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    px = img.load()

    # Exact matte blued-steel palette from concept art (clean diagonal shading + crisp edge bevels)
    steel_top = hex_rgba("#38404F")
    steel_mid = hex_rgba("#242A35")
    steel_low = hex_rgba("#161A22")
    steel_deep = hex_rgba("#0D0F15")
    steel_bevel = hex_rgba("#586378")
    soot_blk = hex_rgba("#07080B")

    gold_hi = hex_rgba("#C8A456")
    gold_mid = hex_rgba("#947334")
    gold_sh = hex_rgba("#543E19")

    # Crimson / Red Lich rune on each of the 6 cylinder chambers
    red_core = hex_rgba("#FF4854")
    red_mid = hex_rgba("#D61E2E")
    red_glow = hex_rgba("#5C0E17")

    wood_hi = hex_rgba("#4A1E20")
    wood_mid = hex_rgba("#2E1113")
    wood_dark = hex_rgba("#18080A")
    bone_hi = hex_rgba("#D6CCB6")
    bone_sh = hex_rgba("#91856F")

    # --- Region 1: CLEAN Dark Cylinder-Matched Octagonal Barrel & Loading Lever [0..63, 0..25] ---
    # Matched 1:1 to the deep dark blued-obsidian shading of the cylinder chambers!
    cyl_face_hi = hex_rgba("#2B313D")
    cyl_face_mid = hex_rgba("#1B1F28")
    for band_idx, (y0, c_center) in enumerate(((0, cyl_face_hi), (8, hex_rgba("#242934")), (16, cyl_face_mid))):
        for dy in range(8):
            facet_curve = abs((dy - 3.5) / 3.5)
            for dx in range(48):
                diag = math.sin((dx * 0.20 + dy * 0.30)) * 0.08
                c = lerp_c(c_center, steel_deep, min(1.0, max(0.0, facet_curve * 0.80 + diag)))
                if dx < 6:
                    c = lerp_c(c, soot_blk, (1.0 - dx / 6.0) * 0.38)
                if dy == 0:
                    c = lerp_c(c, hex_rgba("#3E4656"), 0.38)
                elif dy == 7:
                    c = lerp_c(c, soot_blk, 0.45)
                px[dx, y0 + dy] = c

    # Transpose vertical barrel strip [114..127, 64..111] so UP/DOWN barrel faces match cylinder tone 1:1
    for dz in range(48):
        for dw in range(8):
            px[114 + dw, 64 + dz] = px[dz, dw]

    # Clean octagonal muzzle face with round dark bore [50..61, 0..11] (12x12)
    for dy in range(12):
        for dx in range(12):
            dist = math.hypot(dx - 5.5, dy - 5.5)
            if dist < 2.8:
                px[50 + dx, dy] = soot_blk
            elif dist < 3.8:
                px[50 + dx, dy] = hex_rgba("#3E4656")
            else:
                px[50 + dx, dy] = lerp_c(cyl_face_hi, steel_deep, dy / 11.0)

    # --- Region 2: Stepped Barrel Lug Housing Matched to Dark Cylinder Steel [0..39, 28..55] (40x28) ---
    lx0, ly0, lw, lh = 0, 28, 40, 28
    for dy in range(lh):
        v_curve = abs((dy - (lh - 1) * 0.42) / (lh * 0.58))
        for dx in range(lw):
            c = lerp_c(hex_rgba("#252A35"), steel_deep, min(1.0, v_curve * 0.78))
            px[lx0 + dx, ly0 + dy] = c

    # Crisp 1px antique-gold border + delicate corner scrollwork matching concept 1:1
    for dx in range(lw):
        px[lx0 + dx, ly0] = gold_hi
        px[lx0 + dx, ly0 + lh - 1] = gold_sh
    for dy in range(lh):
        px[lx0, ly0 + dy] = lerp_c(gold_hi, gold_mid, dy / lh)
        px[lx0 + lw - 1, ly0 + dy] = lerp_c(gold_hi, gold_mid, dy / lh)

    corner_offsets = [(1, 1), (2, 1), (1, 2), (3, 2), (2, 3), (4, 1), (1, 4), (3, 3)]
    for ox, oy in corner_offsets:
        for sx_pos in (ox, lw - 1 - ox):
            for sy_pos in (oy, lh - 1 - oy):
                px[lx0 + sx_pos, ly0 + sy_pos] = lerp_c(gold_hi, gold_mid, sy_pos / lh)

    # Clean sculpted Golden Crowned Skull matching concept (dark eye sockets, crisp teeth, aged gold shading)
    crown_art = [
        " #   #   # ",
        " ## ### ## ",
        " ######### ",
    ]
    skull_art = [
        "  #######  ",
        " ######### ",
        " ##..#..## ",
        " ##..#..## ",
        "  ###.###  ",
        "   #####   ",
        "   #.#.#   ",
    ]
    for r_idx, row in enumerate(crown_art):
        for c_idx, ch in enumerate(row):
            if ch == "#":
                px[lx0 + 9 + c_idx, ly0 + 6 + r_idx] = lerp_c(gold_hi, gold_mid, r_idx * 0.3)
    for r_idx, row in enumerate(skull_art):
        for c_idx, ch in enumerate(row):
            gx, gy = lx0 + 9 + c_idx, ly0 + 10 + r_idx
            if ch == "#":
                px[gx, gy] = lerp_c(gold_hi, gold_sh, (r_idx / 7.0) * 0.65)
            elif ch == ".":
                px[gx, gy] = soot_blk

    # Clean dark-steel lug top/chamfer/front/wedge faces matched to cylinder [42..63, 28..55]
    for dy in range(28):
        for dx in range(22):
            c = lerp_c(hex_rgba("#272C37"), steel_deep, (dy / 27.0) * 0.88)
            if dx in (0, 21):
                c = gold_mid  # Gold front/back edge trim on top of lug!
            px[42 + dx, 28 + dy] = c

    # --- Region 3: 6-Chamber Fluted Cylinder Outer Panels [64..127, 0..57] ---
    # Vertical chamber panel [100..111, 26..57] (12px wide x 32px along Z: top=front/-Z, bottom=rear/+Z)
    # Used directly on the 'up' (+Y outward) face of all 6 rotated chambers so orientation is 100% uniform!
    vx0, vy0, vw, vh = 100, 26, 12, 32
    for dz in range(vh):
        for dw in range(vw):
            # Rounded cylindrical chamber shading across width dw=0..11
            cyl_curve = abs((dw - 5.5) / 5.5)
            c = lerp_c(steel_top, steel_deep, cyl_curve * 0.72)
            if dz < 3:
                c = lerp_c(c, soot_blk, (1.0 - dz / 3.0) * 0.45)
            # Subtle recessed rectangular panel border on front half (dz=3..17, dw=2..9)
            if 3 <= dz <= 17 and 2 <= dw <= 9:
                if dz in (3, 17) or dw in (2, 9):
                    c = scale_rgb(c, 0.72)
            px[vx0 + dw, vy0 + dz] = c

    # Single clean horizontal/vertical S-scrollwork inside recessed panel (dz=5..15, dw=3..8), matching concept!
    s_scroll = [
        (5, 5), (6, 5), (7, 6), (7, 7), (6, 8), (5, 9), (5, 10),
        (6, 11), (6, 12), (5, 13), (4, 14), (5, 15), (6, 15),
        (4, 6), (7, 14),
    ]
    for sw_x, sz_y in s_scroll:
        px[vx0 + sw_x, vy0 + sz_y] = lerp_c(gold_hi, gold_mid, (sz_y - 5) / 11.0)

    # Dark rectangular cylinder locking stop-notch (dz=19..21, dw=4..7)
    for sz_y in range(19, 22):
        for sw_x in range(4, 8):
            px[vx0 + sw_x, vy0 + sz_y] = soot_blk
    for sw_x in range(4, 8):
        px[vx0 + sw_x, vy0 + 22] = steel_bevel

    # Crisp GLOWING RED LICH RUNE on rear section of chamber (dz=24..29, dw=3..8)
    rune_halo_v = [
        (4, 23), (5, 23), (6, 23), (7, 23),
        (3, 24), (8, 24), (3, 25), (8, 25), (3, 26), (8, 26),
        (4, 27), (8, 27), (6, 28), (8, 28), (4, 29), (5, 29), (6, 29),
    ]
    rune_mid_v = [
        (4, 24), (5, 24), (6, 24), (7, 24),
        (4, 25), (7, 25),
        (5, 26), (7, 26),
        (7, 27),
        (6, 28), (5, 28),
    ]
    rune_core_v = [(5, 24), (6, 24), (7, 25), (5, 26), (7, 26)]
    for rx, ry in rune_halo_v:
        px[vx0 + rx, vy0 + ry] = lerp_c(px[vx0 + rx, vy0 + ry], red_glow, 0.82)
    for rx, ry in rune_mid_v:
        px[vx0 + rx, vy0 + ry] = red_mid
    for rx, ry in rune_core_v:
        px[vx0 + rx, vy0 + ry] = red_core

    # Dark fluted core groove metal [64..95, 0..15]
    for dy in range(16):
        for dx in range(32):
            px[64 + dx, dy] = lerp_c(steel_low, soot_blk, 0.45 + 0.35 * (dy / 15.0))

    # Individual chamber front face with deep round bore [98..109, 0..11] (12x12)
    for dy in range(12):
        for dx in range(12):
            d = math.hypot(dx - 5.5, dy - 5.5)
            if d < 3.1:
                px[98 + dx, dy] = soot_blk
            elif d < 4.2:
                px[98 + dx, dy] = steel_bevel
            else:
                px[98 + dx, dy] = lerp_c(steel_mid, steel_deep, dy / 11.0)

    # --- Region 4: Dark Cylinder-Matched Receiver, Spherical Recoil Dome & Lever Yoke [0..63, 58..89] ---
    # Upper sub-band [0..47, 58..73] (16px tall, sampled directly by dome, lever yoke & sight): deep cylinder-matched gradient!
    for dy in range(16):
        for dx in range(48):
            c = lerp_c(hex_rgba("#282D38"), steel_deep, (dy / 15.0) * 0.90)
            if dy == 0:
                c = lerp_c(c, hex_rgba("#3E4656"), 0.35)
            px[dx, 58 + dy] = c
    # Lower sub-band [0..47, 74..89] (receiver bar under cylinder): deep dark obsidian-blued steel!
    for dy in range(16):
        for dx in range(48):
            c = lerp_c(hex_rgba("#232833"), steel_deep, (dy / 15.0) * 0.88)
            if dy == 0:
                c = lerp_c(c, hex_rgba("#3B4252"), 0.35)
            px[dx, 74 + dy] = c

    # Receiver side panel [0..35, 74..87]: crisp bottom gold trim + small rear corner gold flourish + dark screw dots
    for dx in range(36):
        px[dx, 86] = gold_hi
        px[dx, 87] = gold_mid
    for ox, oy in ((32, 84), (33, 84), (34, 83), (34, 85), (33, 85)):
        px[ox, oy] = gold_hi
    for sx, sy in ((20, 81), (24, 81), (32, 77)):
        px[sx, sy] = soot_blk
        px[sx + 1, sy] = hex_rgba("#3E4656")

    # Clean Antique Brass / Tarnished Gold Block [64..99, 60..89]
    paint_tarnished_brass(px, 64, 60, 36, 30, rng, heavy_age=False)

    # Dedicated High-Res Sculpted Brass Backstrap Strip [78..89, 92..127] (12x36, 1:1 texels!)
    bx0, by0, bw, bh = 78, 92, 12, 36
    for dy in range(bh):
        for dx in range(bw):
            curve = abs((dx - 5.5) / 5.5)
            c = lerp_c(gold_hi, gold_sh, curve * 0.72 + (dy / bh) * 0.18)
            if dx in (0, bw - 1):
                c = scale_rgb(c, 0.65)
            if dx in (5, 6) and 10 <= dy <= 31 and (dy % 5 != 0):
                c = lerp_c(c, gold_sh, 0.45)
            elif dx in (4, 7) and 12 <= dy <= 29 and (dy % 5 == 2):
                c = lerp_c(c, gold_hi, 0.5)
            px[bx0 + dx, by0 + dy] = c
    for sy in range(3, 7):
        for sx in range(4, 8):
            d = math.hypot(sx - 5.5, sy - 4.5)
            if d < 1.5:
                px[bx0 + sx, by0 + sy] = soot_blk
            elif d < 2.3:
                px[bx0 + sx, by0 + sy] = gold_sh

    # Matching Narrow Cylindrical Brass Frontstrap Strip [92..103, 92..127] (12x36, exact same width & polish as backstrap!)
    fx_s, fy_s = 92, 92
    for dy in range(bh):
        for dx in range(bw):
            curve = abs((dx - 5.5) / 5.5)
            c = lerp_c(gold_hi, gold_sh, curve * 0.70 + (dy / bh) * 0.16)
            if dx in (0, bw - 1):
                c = scale_rgb(c, 0.65)
            elif dx in (5, 6):
                c = scale_rgb(c, 1.08)
            px[fx_s + dx, fy_s + dy] = c

    # Deep Obsidian Recessed Hammer-Slot AO Block [42..53, 92..107] (pitch-black channel so dark hammer still separates cleanly!)
    for dy in range(92, 108):
        for dx in range(42, 54):
            px[dx, dy] = soot_blk

    # Dark Blued-Steel Hammer Palette in the same dark family as the cylinder (NO bright silver!),
    # separated from the dome by a subtle honed steel bevel outline & knurled spur [54..76, 92..123]!
    ham_hi = hex_rgba("#3A4150")
    ham_mid = hex_rgba("#272C37")
    ham_low = hex_rgba("#141820")
    ham_edge = hex_rgba("#586275")
    for dy in range(24):
        for dx in range(10):
            c = lerp_c(ham_hi, ham_low, (dy / 23.0) * 0.72 + (dx / 9.0) * 0.22)
            if dx in (0, 9) or dy in (0, 23):
                c = lerp_c(c, ham_edge, 0.65)
            px[54 + dx, 92 + dy] = c
    px[58, 107] = gold_hi
    px[59, 107] = gold_mid
    px[58, 108] = gold_sh
    px[59, 108] = soot_blk

    # Checkered / Knurled Hammer Rear & Spur Strip [64..75, 92..115] (12x24) in dark cylinder-matched steel!
    hx0, hy0 = 64, 92
    for dy in range(24):
        for dx in range(12):
            curve = abs((dx - 5.5) / 5.5)
            c = lerp_c(ham_hi, ham_low, curve * 0.75)
            if 2 <= dy <= 12 and 2 <= dx <= 9:
                c = ham_edge if ((dx + dy) % 2 == 0) else soot_blk
            elif dx in (0, 11):
                c = soot_blk
            elif dx in (1, 10):
                c = ham_edge
            px[hx0 + dx, hy0 + dy] = c

    # Crisp Slotted Dark-Steel Hinge Screw Head for Under-Barrel Loading Lever [42..49, 110..117] (8x8)
    for dy in range(8):
        for dx in range(8):
            d = math.hypot(dx - 3.5, dy - 3.5)
            if dy in (3, 4) and 1 <= dx <= 6:
                px[42 + dx, 110 + dy] = soot_blk
            elif d < 3.2:
                px[42 + dx, 110 + dy] = lerp_c(ham_edge, ham_low, dy / 7.0)
            else:
                px[42 + dx, 110 + dy] = steel_deep

    # --- Region 5: Smooth Curved Dark-Mahogany Wood Grip + Clean Pale-Bone 4-Pointed Star [0..39, 92..127] ---
    gx0, gy0, gw, gh = 0, 92, 36, 36
    for dy in range(gh):
        for dx in range(gw):
            # Smooth flowing wood grain following grip curve (NO clutter screw circle!)
            grain = math.sin(dx * 0.48 + dy * 0.16) * 0.5 + 0.5
            c = lerp_c(wood_hi, wood_mid, grain * 0.72 + (dy / gh) * 0.22)
            if dx < 2 or dx > gw - 3 or dy > gh - 3:
                c = lerp_c(c, wood_dark, 0.55)
            px[gx0 + dx, gy0 + dy] = c

    # Clean pale-bone 4-pointed diamond star inlay on lower grip [centered at (20, 25)]
    star_cx, star_cy = 20, 25
    for dy in range(-5, 6):
        for dx in range(-5, 6):
            if (abs(dx) == 0 and abs(dy) <= 4) or (abs(dy) == 0 and abs(dx) <= 4) or (abs(dx) + abs(dy) <= 2):
                c = bone_hi if (dx <= 0 and dy <= 0) else bone_sh
                px[gx0 + star_cx + dx, gy0 + star_cy + dy] = c

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    img.save(out_path, "PNG")


def build_revolver_geo(out_path: str) -> None:
    # Build the 6 individual fluted cylinder chambers rotated at 0, 60, 120, 180, 240, 300 deg!
    cylinder_cubes = [
        # Recessed dark fluted central drum core (creates true 3D flutes between the 6 chambers!)
        {
            "origin": [-0.88, 2.57, -5.52],
            "size": [1.76, 1.76, 3.86],
            "pivot": [0, 3.45, -3.55],
            "uv": box_faces(64, 0, 6, 6, 10),
        },
        {
            "origin": [-0.88, 2.57, -5.50],
            "size": [1.76, 1.76, 3.82],
            "pivot": [0, 3.45, -3.55],
            "rotation": [0, 0, 45],
            "uv": box_faces(64, 0, 6, 6, 10),
        },
        # Smooth convex octagonal antique-gold rear cylinder ring spacer (zero star corners!)
        {
            "origin": [-0.52, 2.20, -1.62],
            "size": [1.04, 2.50, 0.18],
            "pivot": [0, 3.45, -1.53],
            "uv": box_faces(66, 62, 4, 8, 2),
        },
        {
            "origin": [-1.25, 2.93, -1.61],
            "size": [2.50, 1.04, 0.17],
            "pivot": [0, 3.45, -1.53],
            "uv": box_faces(66, 62, 8, 4, 2),
        },
        {
            "origin": [-0.52, 2.20, -1.60],
            "size": [1.04, 2.50, 0.16],
            "pivot": [0, 3.45, -1.53],
            "rotation": [0, 0, 45],
            "uv": box_faces(66, 62, 4, 8, 2),
        },
        {
            "origin": [-1.25, 2.93, -1.59],
            "size": [2.50, 1.04, 0.15],
            "pivot": [0, 3.45, -1.53],
            "rotation": [0, 0, 45],
            "uv": box_faces(66, 62, 8, 4, 2),
        },
    ]

    for idx, angle in enumerate(range(0, 360, 60)):
        z_off = idx * 0.004  # Micro Z-offset prevents any coplanar end-face shimmer
        # Rounded chamber lobe sitting at top (+Y) of pivot [0, 3.45, -3.55], rotated by `angle` around Z:
        # Outer back ('up' face) sits at radius 3.45 + 1.38 = 4.83 (R = 1.38) and maps to our 12x32 chamber panel!
        chamber_main = {
            "origin": [-0.46, 3.93, -5.58 + z_off],
            "size": [0.92, 0.90, 3.96],
            "pivot": [0, 3.45, -3.55],
            "uv": {
                "up": make_face_uv(100, 26, 12, 32),
                "down": make_face_uv(64, 0, 12, 16),
                "west": make_face_uv(64, 2, 24, 6),
                "east": make_face_uv(64, 2, 24, 6),
                "north": make_face_uv(98, 0, 12, 12),
                "south": make_face_uv(66, 2, 8, 8),
            },
        }
        chamber_cheek = {
            "origin": [-0.58, 3.86, -5.57 + z_off],
            "size": [1.16, 0.68, 3.94],
            "pivot": [0, 3.45, -3.55],
            "uv": {
                "up": make_face_uv(100, 26, 12, 32),
                "down": make_face_uv(64, 0, 12, 16),
                "west": make_face_uv(64, 2, 24, 5),
                "east": make_face_uv(64, 2, 24, 5),
                "north": make_face_uv(99, 1, 10, 10),
                "south": make_face_uv(66, 2, 8, 6),
            },
        }
        if angle != 0:
            chamber_main["rotation"] = [0, 0, angle]
            chamber_cheek["rotation"] = [0, 0, angle]
        cylinder_cubes.append(chamber_main)
        cylinder_cubes.append(chamber_cheek)

    bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {
            # Root of Curved Colt Grip: Sculpted Golden Top Shoulder ("Hump") behind recoil shield
            "name": "grip",
            "parent": "root",
            "pivot": [0, 1.55, 0.70],
            "cubes": [
                {
                    "origin": [-0.44, 0.94, 0.48],
                    "size": [0.88, 1.28, 1.32],
                    "pivot": [0, 1.58, 1.05],
                    "rotation": [12, 0, 0],
                    "uv": {
                        "south": make_face_uv(78, 92, 12, 8),
                        "up": make_face_uv(78, 92, 12, 10),
                        "down": make_face_uv(68, 64, 8, 8),
                        "west": make_face_uv(66, 62, 10, 6),
                        "east": make_face_uv(66, 62, 10, 6),
                        "north": make_face_uv(68, 64, 8, 6),
                    },
                },
                {
                    "origin": [-0.74, 0.93, 0.48],
                    "size": [1.48, 1.22, 1.14],
                    "pivot": [0, 1.58, 1.05],
                    "rotation": [12, 0, 0],
                    "uv": box_faces(66, 62, 6, 4, 5),
                },
                {
                    "origin": [-0.89, 0.92, 0.48],
                    "size": [1.78, 1.16, 0.94],
                    "pivot": [0, 1.58, 1.05],
                    "rotation": [12, 0, 0],
                    "uv": box_faces(66, 62, 6, 4, 4),
                },
            ],
        },
        {
            # 4-Bone Hierarchical Curved Colt Arch (52 -> 36 -> 21 -> 8 deg along common rest axis Z=1.25!)
            # Front gold strip (frontstrap) now matches rear gold strip (backstrap) thickness 1:1 (0.86..0.92) with oval wood cheeks!
            "name": "grip_arch_1",
            "parent": "grip",
            "pivot": [0, 1.48, 1.25],
            "rotation": [52, 0, 0],
            "cubes": [
                {
                    "origin": [-0.90, -0.38, 0.62],
                    "size": [1.80, 2.08, 1.42],
                    "pivot": [0, 1.48, 1.25],
                    "uv": shared_rect_faces((2, 93, 16, 10), (4, 93, 10, 10), (4, 93, 10, 10)),
                },
                # Rear oval wood cheeks
                {
                    "origin": [0.42, -0.38, 1.98],
                    "size": [0.36, 2.06, 0.26],
                    "pivot": [0, 1.48, 1.25],
                    "uv": shared_rect_faces((2, 93, 5, 10), (2, 93, 5, 10), (2, 93, 5, 4)),
                },
                {
                    "origin": [-0.78, -0.38, 1.98],
                    "size": [0.36, 2.06, 0.26],
                    "pivot": [0, 1.48, 1.25],
                    "uv": shared_rect_faces((2, 93, 5, 10), (2, 93, 5, 10), (2, 93, 5, 4)),
                },
                # Front oval wood cheeks flanking narrow frontstrap!
                {
                    "origin": [0.42, -0.38, 0.44],
                    "size": [0.36, 2.02, 0.24],
                    "pivot": [0, 1.48, 1.25],
                    "uv": shared_rect_faces((2, 93, 5, 10), (2, 93, 5, 10), (2, 93, 5, 4)),
                },
                {
                    "origin": [-0.78, -0.38, 0.44],
                    "size": [0.36, 2.02, 0.24],
                    "pivot": [0, 1.48, 1.25],
                    "uv": shared_rect_faces((2, 93, 5, 10), (2, 93, 5, 10), (2, 93, 5, 4)),
                },
                # Narrow front gold strip (exact same 0.86 width as rear backstrap!)
                {
                    "origin": [-0.43, -0.38, 0.36],
                    "size": [0.86, 2.02, 0.30],
                    "pivot": [0, 1.48, 1.25],
                    "uv": {
                        "north": make_face_uv(92, 97, 12, 8),
                        "south": make_face_uv(92, 97, 12, 8),
                        "west": make_face_uv(92, 97, 3, 8),
                        "east": make_face_uv(101, 97, 3, 8),
                        "up": make_face_uv(92, 97, 12, 3),
                        "down": make_face_uv(92, 103, 12, 3),
                    },
                },
                # Narrow rear gold strip (backstrap, width 0.86)
                {
                    "origin": [-0.43, -0.38, 2.04],
                    "size": [0.86, 2.08, 0.32],
                    "pivot": [0, 1.48, 1.25],
                    "uv": {
                        "south": make_face_uv(78, 97, 12, 8),
                        "north": make_face_uv(78, 97, 12, 8),
                        "west": make_face_uv(78, 97, 3, 8),
                        "east": make_face_uv(87, 97, 3, 8),
                        "up": make_face_uv(78, 97, 12, 3),
                        "down": make_face_uv(78, 103, 12, 3),
                    },
                },
            ],
        },
        {
            # Arch Segment 2: seamless outer curve overlap (top = -0.02)
            "name": "grip_arch_2",
            "parent": "grip_arch_1",
            "pivot": [0, -0.35, 1.25],
            "rotation": [-16, 0, 0],
            "cubes": [
                {
                    "origin": [-0.93, -2.18, 0.49],
                    "size": [1.86, 2.16, 1.68],
                    "pivot": [0, -0.35, 1.25],
                    "uv": shared_rect_faces((3, 98, 18, 10), (4, 98, 10, 10), (4, 98, 10, 12)),
                },
                {
                    "origin": [0.43, -2.18, 2.10],
                    "size": [0.38, 2.15, 0.28],
                    "pivot": [0, -0.35, 1.25],
                    "uv": shared_rect_faces((2, 96, 5, 10), (2, 96, 5, 10), (2, 96, 5, 4)),
                },
                {
                    "origin": [-0.81, -2.18, 2.10],
                    "size": [0.38, 2.15, 0.28],
                    "pivot": [0, -0.35, 1.25],
                    "uv": shared_rect_faces((2, 96, 5, 10), (2, 96, 5, 10), (2, 96, 5, 4)),
                },
                {
                    "origin": [0.43, -2.18, 0.31],
                    "size": [0.38, 2.02, 0.24],
                    "pivot": [0, -0.35, 1.25],
                    "uv": shared_rect_faces((2, 96, 5, 10), (2, 96, 5, 10), (2, 96, 5, 4)),
                },
                {
                    "origin": [-0.81, -2.18, 0.31],
                    "size": [0.38, 2.02, 0.24],
                    "pivot": [0, -0.35, 1.25],
                    "uv": shared_rect_faces((2, 96, 5, 10), (2, 96, 5, 10), (2, 96, 5, 4)),
                },
                # Narrow front gold strip (width 0.88 == rear backstrap!)
                {
                    "origin": [-0.44, -2.18, 0.23],
                    "size": [0.88, 2.02, 0.30],
                    "pivot": [0, -0.35, 1.25],
                    "uv": {
                        "north": make_face_uv(92, 104, 12, 8),
                        "south": make_face_uv(92, 104, 12, 8),
                        "west": make_face_uv(92, 104, 3, 8),
                        "east": make_face_uv(101, 104, 3, 8),
                        "up": make_face_uv(92, 104, 12, 3),
                        "down": make_face_uv(92, 110, 12, 3),
                    },
                },
                {
                    "origin": [-0.44, -2.18, 2.16],
                    "size": [0.88, 2.16, 0.34],
                    "pivot": [0, -0.35, 1.25],
                    "uv": {
                        "south": make_face_uv(78, 104, 12, 8),
                        "north": make_face_uv(78, 104, 12, 8),
                        "west": make_face_uv(78, 104, 3, 8),
                        "east": make_face_uv(87, 104, 3, 8),
                        "up": make_face_uv(78, 104, 12, 3),
                        "down": make_face_uv(78, 110, 12, 3),
                    },
                },
            ],
        },
        {
            # Arch Segment 3: seamless outer curve overlap
            "name": "grip_arch_3",
            "parent": "grip_arch_2",
            "pivot": [0, -2.15, 1.25],
            "rotation": [-15, 0, 0],
            "cubes": [
                {
                    "origin": [-0.96, -3.98, 0.33],
                    "size": [1.92, 2.18, 1.96],
                    "pivot": [0, -2.15, 1.25],
                    "uv": shared_rect_faces((4, 103, 20, 10), (4, 103, 10, 10), (4, 103, 10, 14)),
                },
                {
                    "origin": [0.44, -3.98, 2.22],
                    "size": [0.40, 2.17, 0.30],
                    "pivot": [0, -2.15, 1.25],
                    "uv": shared_rect_faces((2, 98, 6, 10), (2, 98, 6, 10), (2, 98, 6, 4)),
                },
                {
                    "origin": [-0.84, -3.98, 2.22],
                    "size": [0.40, 2.17, 0.30],
                    "pivot": [0, -2.15, 1.25],
                    "uv": shared_rect_faces((2, 98, 6, 10), (2, 98, 6, 10), (2, 98, 6, 4)),
                },
                {
                    "origin": [0.44, -3.98, 0.14],
                    "size": [0.40, 2.02, 0.25],
                    "pivot": [0, -2.15, 1.25],
                    "uv": shared_rect_faces((2, 98, 6, 10), (2, 98, 6, 10), (2, 98, 6, 4)),
                },
                {
                    "origin": [-0.84, -3.98, 0.14],
                    "size": [0.40, 2.02, 0.25],
                    "pivot": [0, -2.15, 1.25],
                    "uv": shared_rect_faces((2, 98, 6, 10), (2, 98, 6, 10), (2, 98, 6, 4)),
                },
                # Narrow front gold strip (width 0.90 == rear backstrap!)
                {
                    "origin": [-0.45, -3.98, 0.06],
                    "size": [0.90, 2.02, 0.31],
                    "pivot": [0, -2.15, 1.25],
                    "uv": {
                        "north": make_face_uv(92, 112, 12, 8),
                        "south": make_face_uv(92, 112, 12, 8),
                        "west": make_face_uv(92, 112, 3, 8),
                        "east": make_face_uv(101, 112, 3, 8),
                        "up": make_face_uv(92, 112, 12, 3),
                        "down": make_face_uv(92, 118, 12, 3),
                    },
                },
                {
                    "origin": [-0.45, -3.98, 2.28],
                    "size": [0.90, 2.18, 0.36],
                    "pivot": [0, -2.15, 1.25],
                    "uv": {
                        "south": make_face_uv(78, 112, 12, 8),
                        "north": make_face_uv(78, 112, 12, 8),
                        "west": make_face_uv(78, 112, 3, 8),
                        "east": make_face_uv(87, 112, 3, 8),
                        "up": make_face_uv(78, 112, 12, 3),
                        "down": make_face_uv(78, 118, 12, 3),
                    },
                },
            ],
        },
        {
            # Arch Segment 4: flared lower bell with pale-bone 4-pointed star & continuous narrow 0.92 gold strip wrapping bottom!
            "name": "grip_arch_4",
            "parent": "grip_arch_3",
            "pivot": [0, -3.95, 1.25],
            "rotation": [-13, 0, 0],
            "cubes": [
                # Wood grip sides extend cleanly all the way to the bottom on left & right of the narrow 0.92 gold strip!
                {
                    "origin": [-0.99, -6.62, 0.09],
                    "size": [1.98, 3.01, 2.34],
                    "pivot": [0, -3.95, 1.25],
                    "uv": shared_rect_faces((6, 109, 26, 18), (2, 94, 12, 16), (2, 94, 12, 16)),
                },
                {
                    "origin": [0.46, -6.62, 2.36],
                    "size": [0.41, 3.00, 0.32],
                    "pivot": [0, -3.95, 1.25],
                    "uv": shared_rect_faces((2, 94, 6, 16), (2, 94, 6, 16), (2, 94, 6, 4)),
                },
                {
                    "origin": [-0.87, -6.62, 2.36],
                    "size": [0.41, 3.00, 0.32],
                    "pivot": [0, -3.95, 1.25],
                    "uv": shared_rect_faces((2, 94, 6, 16), (2, 94, 6, 16), (2, 94, 6, 4)),
                },
                {
                    "origin": [0.46, -6.62, -0.10],
                    "size": [0.41, 2.85, 0.26],
                    "pivot": [0, -3.95, 1.25],
                    "uv": shared_rect_faces((2, 94, 6, 16), (2, 94, 6, 16), (2, 94, 6, 4)),
                },
                {
                    "origin": [-0.87, -6.62, -0.10],
                    "size": [0.41, 2.85, 0.26],
                    "pivot": [0, -3.95, 1.25],
                    "uv": shared_rect_faces((2, 94, 6, 16), (2, 94, 6, 16), (2, 94, 6, 4)),
                },
                # Narrow front gold strip (width 0.92)
                {
                    "origin": [-0.46, -6.62, -0.18],
                    "size": [0.92, 2.84, 0.32],
                    "pivot": [0, -3.95, 1.25],
                    "uv": {
                        "north": make_face_uv(92, 119, 12, 9),
                        "south": make_face_uv(92, 119, 12, 9),
                        "west": make_face_uv(92, 119, 3, 9),
                        "east": make_face_uv(101, 119, 3, 9),
                        "up": make_face_uv(92, 119, 12, 3),
                        "down": make_face_uv(92, 125, 12, 3),
                    },
                },
                # Narrow rear gold strip (width 0.92)
                {
                    "origin": [-0.46, -6.62, 2.42],
                    "size": [0.92, 3.00, 0.38],
                    "pivot": [0, -3.95, 1.25],
                    "uv": {
                        "south": make_face_uv(78, 119, 12, 9),
                        "north": make_face_uv(78, 119, 12, 9),
                        "west": make_face_uv(78, 119, 3, 9),
                        "east": make_face_uv(87, 119, 3, 9),
                        "up": make_face_uv(78, 119, 12, 3),
                        "down": make_face_uv(78, 125, 12, 3),
                    },
                },
                # Single Continuous Narrow Bottom Gold Strip (width 0.92 == front & rear strips!) flanked by dark wood cheeks!
                {
                    "origin": [-0.46, -6.68, -0.18],
                    "size": [0.92, 0.22, 2.98],
                    "pivot": [0, -3.95, 1.25],
                    "uv": {
                        "down": make_face_uv(92, 96, 12, 28),
                        "up": make_face_uv(92, 96, 12, 28),
                        "north": make_face_uv(92, 124, 12, 3),
                        "south": make_face_uv(78, 124, 12, 3),
                        "west": make_face_uv(92, 100, 3, 24),
                        "east": make_face_uv(101, 100, 3, 24),
                    },
                },
            ],
        },
        {
            # Open-top receiver + Smooth Spherical/Domed Recoil Shield + Clean Squared-Oval Brass Trigger Guard
            "name": "frame",
            "parent": "root",
            "pivot": [0, 2.0, -1.5],
            "cubes": [
                # Lower open-top receiver bar
                {
                    "origin": [-0.96, 1.32, -5.85],
                    "size": [1.92, 0.96, 6.55],
                    "pivot": [0, 1.8, -2.5],
                    "uv": {
                        "west": make_face_uv(0, 74, 36, 14),
                        "east": make_face_uv(36, 74, -36, 14),
                        "up": make_face_uv(4, 60, 10, 24),
                        "down": make_face_uv(66, 64, 8, 20),
                        "north": make_face_uv(4, 60, 10, 8),
                        "south": make_face_uv(4, 60, 10, 8),
                    },
                },
                # Cylinder arbor axle
                {
                    "origin": [-0.34, 3.11, -6.0],
                    "size": [0.68, 0.68, 4.8],
                    "pivot": [0, 3.45, -3.5],
                    "uv": box_faces(10, 60, 3, 3, 10),
                },
                # 1) True 4-Ring Concentric Hemispherical Recoil Dome (R = 1.30 -> 1.18 -> 0.98 -> 0.74 around [0, 3.44]!)
                # Ring A (front ring Z: -1.44..-1.04, R = 1.30, 2R = 2.60, facet = 1.08)
                {
                    "origin": [-0.54, 2.14, -1.44],
                    "size": [1.08, 2.60, 0.42],
                    "pivot": [0, 3.44, -1.23],
                    "uv": box_faces(2, 58, 5, 9, 2),
                },
                {
                    "origin": [-1.30, 2.90, -1.43],
                    "size": [2.60, 1.08, 0.41],
                    "pivot": [0, 3.44, -1.23],
                    "uv": box_faces(2, 60, 9, 5, 2),
                },
                {
                    "origin": [-0.54, 2.14, -1.42],
                    "size": [1.08, 2.60, 0.40],
                    "pivot": [0, 3.44, -1.23],
                    "rotation": [0, 0, 45],
                    "uv": box_faces(4, 58, 5, 9, 2),
                },
                {
                    "origin": [-1.30, 2.90, -1.41],
                    "size": [2.60, 1.08, 0.39],
                    "pivot": [0, 3.44, -1.23],
                    "rotation": [0, 0, 45],
                    "uv": box_faces(4, 60, 9, 5, 2),
                },
                # Pitch-dark recessed hammer-slot floor & side walls (AO #0B0D13 so polished hammer contrasts sharply!)
                {
                    "origin": [-0.32, 2.28, -1.06],
                    "size": [0.64, 1.02, 1.14],
                    "pivot": [0, 2.78, -0.50],
                    "uv": box_faces(42, 92, 3, 4, 4),
                },
                # Ring B (mid-front dome Z: -1.08..-0.66, R = 1.18, inner slot face is 'east' for ox>0 and 'west' for ox<0 after X-flip!)
                {
                    "origin": [0.30, 2.40, -1.08],
                    "size": [0.88, 2.04, 0.44],
                    "pivot": [0, 3.42, -0.86],
                    "uv": {**box_faces(4, 59, 4, 7, 2), "east": make_face_uv(42, 92, 3, 7)},
                },
                {
                    "origin": [-1.18, 2.40, -1.08],
                    "size": [0.88, 2.04, 0.44],
                    "pivot": [0, 3.42, -0.86],
                    "uv": {**box_faces(4, 59, 4, 7, 2), "west": make_face_uv(42, 92, 3, 7)},
                },
                {
                    "origin": [0.30, 2.86, -1.07],
                    "size": [0.88, 1.12, 0.42],
                    "pivot": [0, 3.42, -0.86],
                    "rotation": [0, 0, 36],
                    "uv": box_faces(4, 59, 4, 4, 2),
                },
                {
                    "origin": [-1.18, 2.86, -1.07],
                    "size": [0.88, 1.12, 0.42],
                    "pivot": [0, 3.42, -0.86],
                    "rotation": [0, 0, -36],
                    "uv": box_faces(4, 59, 4, 4, 2),
                },
                {
                    "origin": [0.30, 2.86, -1.06],
                    "size": [0.88, 1.12, 0.40],
                    "pivot": [0, 3.42, -0.86],
                    "rotation": [0, 0, -36],
                    "uv": box_faces(6, 61, 4, 4, 2),
                },
                {
                    "origin": [-1.18, 2.86, -1.06],
                    "size": [0.88, 1.12, 0.40],
                    "pivot": [0, 3.42, -0.86],
                    "rotation": [0, 0, 36],
                    "uv": box_faces(6, 61, 4, 4, 2),
                },
                # Ring C (mid-rear spherical dome Z: -0.70..-0.28, R = 1.00, full rounded side C-arc!)
                {
                    "origin": [0.30, 2.52, -0.70],
                    "size": [0.70, 1.80, 0.44],
                    "pivot": [0, 3.42, -0.48],
                    "uv": {**box_faces(6, 60, 3, 6, 2), "east": make_face_uv(42, 92, 3, 6)},
                },
                {
                    "origin": [-1.00, 2.52, -0.70],
                    "size": [0.70, 1.80, 0.44],
                    "pivot": [0, 3.42, -0.48],
                    "uv": {**box_faces(6, 60, 3, 6, 2), "west": make_face_uv(42, 92, 3, 6)},
                },
                {
                    "origin": [0.30, 2.96, -0.69],
                    "size": [0.70, 0.92, 0.42],
                    "pivot": [0, 3.42, -0.48],
                    "rotation": [0, 0, 34],
                    "uv": box_faces(6, 60, 3, 4, 2),
                },
                {
                    "origin": [-1.00, 2.96, -0.69],
                    "size": [0.70, 0.92, 0.42],
                    "pivot": [0, 3.42, -0.48],
                    "rotation": [0, 0, -34],
                    "uv": box_faces(6, 60, 3, 4, 2),
                },
                {
                    "origin": [0.30, 2.96, -0.68],
                    "size": [0.70, 0.92, 0.40],
                    "pivot": [0, 3.42, -0.48],
                    "rotation": [0, 0, -34],
                    "uv": box_faces(8, 62, 3, 4, 2),
                },
                {
                    "origin": [-1.00, 2.96, -0.68],
                    "size": [0.70, 0.92, 0.40],
                    "pivot": [0, 3.42, -0.48],
                    "rotation": [0, 0, 34],
                    "uv": box_faces(8, 62, 3, 4, 2),
                },
                # Ring D (rear spherical dome cap Z: -0.32..+0.08, R = 0.76, smooth curved hemisphere back!)
                {
                    "origin": [0.30, 2.74, -0.32],
                    "size": [0.46, 1.36, 0.40],
                    "pivot": [0, 3.42, -0.12],
                    "uv": {**box_faces(8, 61, 2, 5, 2), "east": make_face_uv(42, 92, 3, 5)},
                },
                {
                    "origin": [-0.76, 2.74, -0.32],
                    "size": [0.46, 1.36, 0.40],
                    "pivot": [0, 3.42, -0.12],
                    "uv": {**box_faces(8, 61, 2, 5, 2), "west": make_face_uv(42, 92, 3, 5)},
                },
                {
                    "origin": [0.28, 3.04, -0.31],
                    "size": [0.48, 0.76, 0.38],
                    "pivot": [0, 3.42, -0.12],
                    "rotation": [0, 0, 28],
                    "uv": box_faces(8, 61, 2, 3, 2),
                },
                {
                    "origin": [-0.76, 3.04, -0.31],
                    "size": [0.48, 0.76, 0.38],
                    "pivot": [0, 3.42, -0.12],
                    "rotation": [0, 0, -28],
                    "uv": box_faces(8, 61, 2, 3, 2),
                },
                # Rounded lower neck transition connecting bottom of spherical dome smoothly down into receiver & grip tang!
                {
                    "origin": [0.30, 2.22, -0.95],
                    "size": [0.64, 0.65, 1.25],
                    "pivot": [0.62, 2.55, -0.32],
                    "rotation": [0, 10, 0],
                    "uv": {**box_faces(10, 63, 3, 3, 5), "east": make_face_uv(42, 92, 5, 3)},
                },
                {
                    "origin": [-0.94, 2.22, -0.95],
                    "size": [0.64, 0.65, 1.25],
                    "pivot": [-0.62, 2.55, -0.32],
                    "rotation": [0, -10, 0],
                    "uv": {**box_faces(10, 63, 3, 3, 5), "west": make_face_uv(42, 92, 5, 3)},
                },
                # Sleek distinct upper top-strap / rear-sight hood shelf above the dome (matches concept's flat top step!)
                {
                    "origin": [0.28, 4.46, -1.42],
                    "size": [0.38, 0.34, 1.10],
                    "pivot": [0.47, 4.63, -0.87],
                    "uv": {**box_faces(2, 58, 2, 2, 4), "east": make_face_uv(42, 92, 4, 2)},
                },
                {
                    "origin": [-0.66, 4.46, -1.42],
                    "size": [0.38, 0.34, 1.10],
                    "pivot": [-0.47, 4.63, -0.87],
                    "uv": {**box_faces(2, 58, 2, 2, 4), "west": make_face_uv(42, 92, 4, 2)},
                },
                # Brass lower trigger-guard strap & sleek beveled front/rear transition under receiver
                {
                    "origin": [-0.88, 1.06, -3.72],
                    "size": [1.76, 0.30, 4.42],
                    "pivot": [0, 1.2, -1.5],
                    "uv": box_faces(66, 64, 4, 2, 10),
                },
                {
                    # Angled front ramp of brass strap tapering smoothly UPWARD into receiver
                    "origin": [-0.84, 1.06, -4.04],
                    "size": [1.68, 0.24, 0.36],
                    "pivot": [0, 1.06, -3.72],
                    "rotation": [-28, 0, 0],
                    "uv": box_faces(66, 64, 4, 2, 2),
                },
                {
                    # Flush rear bolster collar connecting trigger-guard plate to grip hump
                    "origin": [-0.90, 0.96, -0.68],
                    "size": [1.80, 0.40, 1.38],
                    "pivot": [0, 1.16, 0.0],
                    "uv": box_faces(66, 68, 4, 2, 4),
                },
                # Sculpted 5-Segment Colt Walker Squared-Oval Brass Trigger Guard (seamless miters, zero protruding corners!)
                # 1) Front leg (subtle 4.4 deg backward slant)
                {
                    "origin": [-0.36, -0.09, -3.135],
                    "size": [0.72, 1.24, 0.26],
                    "pivot": [0, 0.53, -3.005],
                    "rotation": [4.4, 0, 0],
                    "uv": box_faces(74, 64, 2, 4, 2),
                },
                # 2) Rounded 45-deg front-bottom corner
                {
                    "origin": [-0.35, -0.45, -2.95],
                    "size": [0.70, 0.50, 0.26],
                    "pivot": [0, -0.20, -2.82],
                    "rotation": [45, 0, 0],
                    "uv": box_faces(74, 66, 2, 2, 2),
                },
                # 3) Sleek bottom horizontal bow bar (tucked flush between front & rear curves!)
                {
                    "origin": [-0.36, -0.47, -2.72],
                    "size": [0.72, 0.26, 1.68],
                    "pivot": [0, -0.34, -1.88],
                    "uv": box_faces(74, 72, 2, 2, 6),
                },
                # 4) Swept 52-deg rear-bottom curve
                {
                    "origin": [-0.35, -0.48, -1.01],
                    "size": [0.70, 0.62, 0.26],
                    "pivot": [0, -0.17, -0.88],
                    "rotation": [-52, 0, 0],
                    "uv": box_faces(74, 66, 2, 2, 2),
                },
                # 5) Swept rear leg merging cleanly into brass bolster
                {
                    "origin": [-0.36, -0.08, -0.61],
                    "size": [0.72, 1.28, 0.26],
                    "pivot": [0, 0.56, -0.48],
                    "rotation": [-20, 0, 0],
                    "uv": box_faces(74, 64, 2, 4, 2),
                },
            ],
        },
        {
            # 3-Segment Sculpted Crescent Blued-Steel Trigger centered inside the guard with clear breathing room!
            "name": "trigger",
            "parent": "frame",
            "pivot": [0, 1.12, -1.20],
            "cubes": [
                # Upper stem dropping gently back into finger space
                {
                    "origin": [-0.14, 0.52, -1.33],
                    "size": [0.28, 0.66, 0.26],
                    "pivot": [0, 1.12, -1.20],
                    "rotation": [8, 0, 0],
                    "uv": box_faces(20, 60, 2, 3, 2),
                },
                # Mid curved belly starting to hook forward
                {
                    "origin": [-0.13, 0.15, -1.25],
                    "size": [0.26, 0.44, 0.24],
                    "pivot": [0, 0.53, -1.12],
                    "rotation": [-14, 0, 0],
                    "uv": box_faces(20, 62, 2, 3, 2),
                },
                # Tapered crescent tip hooking forward smoothly above the bottom bar
                {
                    "origin": [-0.11, -0.14, -1.27],
                    "size": [0.22, 0.34, 0.20],
                    "pivot": [0, 0.16, -1.18],
                    "rotation": [-38, 0, 0],
                    "uv": box_faces(22, 62, 2, 2, 2),
                },
            ],
        },
        {
            # Distinct Contrasting Polished-Steel Hammer (width 0.44 inside 0.60 dark slot -> 0.08 gap per side + clear side silhouette!)
            "name": "hammer",
            "parent": "frame",
            "pivot": [0, 3.20, 0.05],
            "cubes": [
                # Lower & mid hammer body emerging clearly out the back of the dark recoil dome!
                {
                    "origin": [-0.22, 2.98, -0.38],
                    "size": [0.44, 1.66, 0.94],
                    "pivot": [0, 3.20, 0.05],
                    "rotation": [8, 0, 0],
                    "uv": {
                        "south": make_face_uv(64, 102, 12, 14),
                        "north": make_face_uv(54, 92, 10, 18),
                        "west": make_face_uv(54, 92, 10, 22),
                        "east": make_face_uv(64, 92, -10, 22),
                        "up": make_face_uv(64, 92, 12, 8),
                        "down": make_face_uv(54, 106, 10, 8),
                    },
                },
                # Forward striking nose reaching toward percussion cap
                {
                    "origin": [-0.19, 4.28, -0.92],
                    "size": [0.38, 0.36, 0.64],
                    "pivot": [0, 4.46, -0.35],
                    "rotation": [-8, 0, 0],
                    "uv": {
                        "west": make_face_uv(54, 92, 10, 6),
                        "east": make_face_uv(64, 92, -10, 6),
                        "up": make_face_uv(54, 92, 10, 10),
                        "down": make_face_uv(54, 106, 10, 6),
                        "north": make_face_uv(54, 92, 10, 6),
                        "south": make_face_uv(54, 92, 10, 6),
                    },
                },
                # Left & right V-notch rear sight ears on top of hammer crown
                {
                    "origin": [0.07, 4.60, -0.30],
                    "size": [0.15, 0.22, 0.38],
                    "pivot": [0.14, 4.70, -0.1],
                    "uv": box_faces(55, 93, 2, 2, 2),
                },
                {
                    "origin": [-0.22, 4.60, -0.30],
                    "size": [0.15, 0.22, 0.38],
                    "pivot": [-0.14, 4.70, -0.1],
                    "uv": box_faces(55, 93, 2, 2, 2),
                },
                # Contrasting checkered curved thumb spur sweeping backward & upward
                {
                    "origin": [-0.21, 4.46, 0.14],
                    "size": [0.42, 0.34, 1.14],
                    "pivot": [0, 4.60, 0.20],
                    "rotation": [22, 0, 0],
                    "uv": {
                        "up": make_face_uv(64, 92, 12, 12),
                        "south": make_face_uv(64, 94, 12, 6),
                        "down": make_face_uv(54, 100, 10, 10),
                        "west": make_face_uv(54, 92, 10, 5),
                        "east": make_face_uv(64, 92, -10, 5),
                        "north": make_face_uv(54, 92, 10, 5),
                    },
                },
                {
                    "origin": [-0.19, 4.86, 0.96],
                    "size": [0.38, 0.62, 0.30],
                    "pivot": [0, 4.90, 1.08],
                    "rotation": [-18, 0, 0],
                    "uv": {
                        "south": make_face_uv(64, 92, 12, 10),
                        "north": make_face_uv(64, 92, 12, 10),
                        "west": make_face_uv(54, 92, 5, 10),
                        "east": make_face_uv(59, 92, -5, 10),
                        "up": make_face_uv(54, 92, 10, 4),
                        "down": make_face_uv(54, 106, 10, 4),
                    },
                },
            ],
        },
        {
            "name": "cylinder",
            "parent": "frame",
            "pivot": [0, 3.45, -3.55],
            "cubes": cylinder_cubes,
        },
        {
            # Concept-Accurate Stepped Barrel Lug (beveled top roof, rear L-step down to frame) + CLEAN Blued Octagon Barrel
            "name": "barrel",
            "parent": "frame",
            "pivot": [0, 3.45, -5.85],
            "cubes": [
                # Main side-walled lug housing with Crowned Skull & 1px gold trim
                {
                    "origin": [-1.10, 2.02, -9.85],
                    "size": [2.20, 2.42, 4.00],
                    "pivot": [0, 3.25, -7.85],
                    "uv": {
                        "east": make_face_uv(40, 28, -40, 28),
                        "west": make_face_uv(0, 28, 40, 28),
                        "up": make_face_uv(42, 28, 22, 16),
                        "down": make_face_uv(44, 36, 18, 16),
                        "north": make_face_uv(43, 30, 20, 20),
                        "south": make_face_uv(43, 30, 20, 20),
                    },
                },
                # Beveled octagonal-roof top of barrel lug (matches concept's angled top facets with gold front/rear trim!)
                {
                    "origin": [-0.62, 4.38, -9.84],
                    "size": [1.24, 0.36, 3.98],
                    "pivot": [0, 4.56, -7.85],
                    "uv": {
                        "up": make_face_uv(42, 28, 22, 12),
                        "down": make_face_uv(44, 34, 18, 12),
                        "west": make_face_uv(42, 28, 22, 4),
                        "east": make_face_uv(64, 28, -22, 4),
                        "north": make_face_uv(43, 30, 12, 4),
                        "south": make_face_uv(43, 30, 12, 4),
                    },
                },
                {
                    "origin": [0.35, 4.18, -9.83],
                    "size": [0.72, 0.36, 3.96],
                    "pivot": [0.62, 4.54, -7.85],
                    "rotation": [0, 0, -28],
                    "uv": {
                        "up": make_face_uv(42, 28, 22, 8),
                        "down": make_face_uv(44, 34, 18, 8),
                        "west": make_face_uv(42, 28, 22, 4),
                        "east": make_face_uv(64, 28, -22, 4),
                        "north": make_face_uv(44, 30, 8, 4),
                        "south": make_face_uv(44, 30, 8, 4),
                    },
                },
                {
                    "origin": [-1.07, 4.18, -9.83],
                    "size": [0.72, 0.36, 3.96],
                    "pivot": [-0.62, 4.54, -7.85],
                    "rotation": [0, 0, 28],
                    "uv": {
                        "up": make_face_uv(42, 28, 22, 8),
                        "down": make_face_uv(44, 34, 18, 8),
                        "west": make_face_uv(42, 28, 22, 4),
                        "east": make_face_uv(64, 28, -22, 4),
                        "north": make_face_uv(44, 30, 8, 4),
                        "south": make_face_uv(44, 30, 8, 4),
                    },
                },
                # Rear downward L-step of lug meeting lower frame (with gold border trim!)
                {
                    "origin": [-1.02, 1.32, -7.05],
                    "size": [2.04, 0.74, 1.20],
                    "pivot": [0, 1.70, -6.45],
                    "uv": {
                        "west": make_face_uv(28, 46, 12, 10),
                        "east": make_face_uv(40, 46, -12, 10),
                        "north": make_face_uv(44, 36, 14, 8),
                        "south": make_face_uv(42, 30, 22, 8),
                        "up": make_face_uv(44, 36, 14, 10),
                        "down": make_face_uv(66, 64, 10, 8),
                    },
                },
                # Clean dark-steel transverse barrel wedge + tiny dark retaining screw above it
                {
                    "origin": [-1.22, 2.52, -7.20],
                    "size": [2.44, 0.36, 0.78],
                    "pivot": [0, 2.70, -6.81],
                    "uv": box_faces(12, 60, 4, 2, 3),
                },
                {
                    "origin": [-1.15, 3.02, -6.96],
                    "size": [2.30, 0.24, 0.24],
                    "pivot": [0, 3.14, -6.84],
                    "uv": box_faces(18, 64, 3, 2, 2),
                },
                # CLEAN Matte-Blued Convex Octagonal Barrel (Z: -19.0 .. -9.85 — ZERO gold bands, ZERO barrel text!)
                {
                    "origin": [-0.33, 2.88, -19.00],
                    "size": [0.66, 1.60, 9.18],
                    "pivot": [0, 3.68, -14.4],
                    "uv": {
                        "up": make_face_uv(114, 64, 8, 48),
                        "down": make_face_uv(114, 112, 8, -48),
                        "west": make_face_uv(0, 0, 48, 8),
                        "east": make_face_uv(48, 0, -48, 8),
                        "north": make_face_uv(54, 0, 4, 12),
                        "south": make_face_uv(10, 2, 4, 10),
                    },
                },
                {
                    "origin": [-0.80, 3.35, -18.99],
                    "size": [1.60, 0.66, 9.16],
                    "pivot": [0, 3.68, -14.4],
                    "uv": {
                        "west": make_face_uv(0, 8, 48, 8),
                        "east": make_face_uv(48, 8, -48, 8),
                        "up": make_face_uv(114, 64, 8, 48),
                        "down": make_face_uv(114, 112, 8, -48),
                        "north": make_face_uv(50, 4, 12, 4),
                        "south": make_face_uv(10, 4, 10, 4),
                    },
                },
                {
                    "origin": [-0.33, 2.88, -18.98],
                    "size": [0.66, 1.60, 9.14],
                    "pivot": [0, 3.68, -14.4],
                    "rotation": [0, 0, 45],
                    "uv": {
                        "up": make_face_uv(114, 64, 8, 48),
                        "down": make_face_uv(114, 112, 8, -48),
                        "west": make_face_uv(0, 0, 48, 8),
                        "east": make_face_uv(48, 0, -48, 8),
                        "north": make_face_uv(54, 3, 4, 6),
                        "south": make_face_uv(12, 4, 4, 6),
                    },
                },
                {
                    "origin": [-0.80, 3.35, -18.97],
                    "size": [1.60, 0.66, 9.12],
                    "pivot": [0, 3.68, -14.4],
                    "rotation": [0, 0, 45],
                    "uv": {
                        "west": make_face_uv(0, 8, 48, 8),
                        "east": make_face_uv(48, 8, -48, 8),
                        "up": make_face_uv(114, 64, 8, 48),
                        "down": make_face_uv(114, 112, 8, -48),
                        "north": make_face_uv(53, 4, 6, 4),
                        "south": make_face_uv(12, 4, 6, 4),
                    },
                },
                # All-blued-steel trapezoidal front blade sight (NO yellow sight!)
                {
                    "origin": [-0.13, 4.44, -18.45],
                    "size": [0.26, 0.42, 0.82],
                    "pivot": [0, 4.50, -18.0],
                    "uv": box_faces(8, 58, 2, 2, 3),
                },
                {
                    "origin": [-0.12, 4.40, -18.62],
                    "size": [0.24, 0.44, 0.42],
                    "pivot": [0, 4.44, -18.45],
                    "rotation": [28, 0, 0],
                    "uv": box_faces(8, 58, 2, 2, 2),
                },
            ],
        },
        {
            # Smooth Rounded-Bottom Under-Barrel Pivot Yoke (NO sharp downward V-spike!) + Crisp Slotted Screw Pin!
            "name": "loading_lever",
            "parent": "barrel",
            "pivot": [0, 2.0, -10.5],
            "cubes": [
                {
                    "origin": [-0.46, 1.56, -11.45],
                    "size": [0.92, 1.48, 1.60],
                    "pivot": [0, 2.2, -10.65],
                    "uv": box_faces(10, 60, 3, 5, 5),
                },
                # Smooth flat-bottomed rounded lower ear (front bevel + flat bottom + rear bevel instead of sharp 45-deg spike!)
                {
                    "origin": [-0.44, 1.24, -11.02],
                    "size": [0.88, 0.38, 0.74],
                    "pivot": [0, 1.43, -10.65],
                    "uv": box_faces(10, 62, 3, 2, 3),
                },
                {
                    "origin": [-0.43, 1.28, -11.34],
                    "size": [0.86, 0.36, 0.46],
                    "pivot": [0, 1.28, -11.00],
                    "rotation": [-34, 0, 0],
                    "uv": box_faces(10, 62, 3, 2, 2),
                },
                {
                    "origin": [-0.43, 1.28, -10.42],
                    "size": [0.86, 0.36, 0.46],
                    "pivot": [0, 1.28, -10.30],
                    "rotation": [34, 0, 0],
                    "uv": box_faces(10, 62, 3, 2, 2),
                },
                # Crisp slotted steel hinge screw head on both sides!
                {
                    "origin": [-0.54, 1.44, -10.86],
                    "size": [1.08, 0.38, 0.38],
                    "pivot": [0, 1.63, -10.67],
                    "uv": {
                        "west": make_face_uv(42, 110, 8, 8),
                        "east": make_face_uv(42, 110, 8, 8),
                        "north": make_face_uv(54, 92, 4, 4),
                        "south": make_face_uv(54, 92, 4, 4),
                        "up": make_face_uv(54, 92, 4, 4),
                        "down": make_face_uv(54, 92, 4, 4),
                    },
                },
                {
                    "origin": [-0.36, 1.65, -9.88],
                    "size": [0.72, 0.72, 2.85],
                    "pivot": [0, 2.01, -8.45],
                    "uv": {
                        "west": make_face_uv(8, 16, 20, 6),
                        "east": make_face_uv(28, 16, -20, 6),
                        "up": make_face_uv(114, 70, 6, 20),
                        "down": make_face_uv(114, 70, 6, 20),
                        "north": make_face_uv(12, 16, 6, 6),
                        "south": make_face_uv(12, 16, 6, 6),
                    },
                },
                {
                    "origin": [-0.34, 2.34, -18.55],
                    "size": [0.68, 0.54, 7.25],
                    "pivot": [0, 2.61, -14.9],
                    "uv": {
                        "west": make_face_uv(0, 16, 38, 6),
                        "east": make_face_uv(38, 16, -38, 6),
                        "up": make_face_uv(114, 66, 6, 38),
                        "down": make_face_uv(114, 66, 6, 38),
                        "north": make_face_uv(6, 16, 6, 6),
                        "south": make_face_uv(6, 16, 6, 6),
                    },
                },
                {
                    "origin": [-0.22, 2.68, -18.35],
                    "size": [0.44, 0.34, 0.55],
                    "pivot": [0, 2.85, -18.08],
                    "uv": box_faces(12, 60, 2, 2, 2),
                },
            ],
        },
        {
            "name": "muzzle_anchor",
            "parent": "barrel",
            "pivot": [0, 3.68, -19.1],
        },
    ]

    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.lich_walker_revolver",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 3.0,
                    "visible_bounds_height": 3.0,
                    "visible_bounds_offset": [0, 0.5, 0],
                },
                "bones": bones,
            }
        ],
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(geo, f, indent=2)


def build_revolver_anim(out_path: str) -> None:
    anim = {
        "format_version": "1.8.0",
        "animations": {
            "animation.lich_walker_revolver.idle": {
                "loop": True,
                "animation_length": 3.0,
                "bones": {
                    "root": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                            "1.5": {"vector": [-1.8, 0, 1.0], "easing": "easeInOutSine"},
                            "3.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        }
                    }
                },
            },
            "animation.lich_walker_revolver.shoot_recoil": {
                "loop": False,
                "animation_length": 0.65,
                "bones": {
                    "hammer": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.12": {"vector": [36, 0, 0]},
                            "0.18": {"vector": [-14, 0, 0]},
                            "0.55": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        }
                    },
                    "trigger": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.14": {"vector": [18, 0, 0]},
                            "0.40": {"vector": [0, 0, 0]},
                        }
                    },
                    "cylinder": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.15": {"vector": [0, 0, 60]},
                            "0.65": {"vector": [0, 0, 60]},
                        }
                    },
                    "root": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.18": {"vector": [0, 0, 0]},
                            "0.24": {"vector": [-24, 0, 0]},
                            "0.65": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        },
                        "position": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.18": {"vector": [0, 0, 0]},
                            "0.24": {"vector": [0, 0.5, 1.4]},
                            "0.65": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        },
                    },
                },
            },
            "animation.lich_walker_revolver.reload_lever": {
                "loop": False,
                "animation_length": 1.4,
                "bones": {
                    "hammer": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.2": {"vector": [18, 0, 0]},
                            "1.2": {"vector": [18, 0, 0]},
                            "1.4": {"vector": [0, 0, 0]},
                        }
                    },
                    "cylinder": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.5": {"vector": [0, 0, 180], "easing": "easeInOutSine"},
                            "1.1": {"vector": [0, 0, 360], "easing": "easeInOutSine"},
                            "1.4": {"vector": [0, 0, 360]},
                        }
                    },
                    "loading_lever": {
                        "rotation": {
                            "0.0": {"vector": [0, 0, 0]},
                            "0.35": {"vector": [48, 0, 0], "easing": "easeInOutSine"},
                            "0.65": {"vector": [10, 0, 0], "easing": "easeInOutSine"},
                            "0.95": {"vector": [48, 0, 0], "easing": "easeInOutSine"},
                            "1.3": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
                        }
                    },
                },
            },
        },
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(anim, f, indent=2)


def verify_generated_assets(geo_path: str, tex_path: str, anim_path: str) -> None:
    for p in (geo_path, anim_path):
        with open(p, "rb") as f:
            raw = f.read()
        if raw.startswith(b"\xef\xbb\xbf"):
            log.fail(f"UTF-8 BOM detected in {p}", EXIT_VERIFY_ERROR)
        json.loads(raw.decode("utf-8"))

    with Image.open(tex_path) as im:
        if im.size != (128, 128):
            log.fail(f"{tex_path} size is {im.size}, expected (128, 128)", EXIT_VERIFY_ERROR)

    parsed = json.load(open(geo_path, "r", encoding="utf-8"))
    g0 = parsed["minecraft:geometry"][0]
    desc = g0["description"]
    if (desc["texture_width"], desc["texture_height"]) != (128, 128):
        log.fail(f"{geo_path} texture_width/height must be 128x128", EXIT_VERIFY_ERROR)

    cube_count = 0
    for bone in g0["bones"]:
        for cube in bone.get("cubes", []):
            cube_count += 1
            for fname, fd in cube["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                if not (0 <= min(u, u + su) <= max(u, u + su) <= 128):
                    log.fail(f"{geo_path} bone '{bone['name']}' face '{fname}' U out of [0,128]: {u}, {su}", EXIT_VERIFY_ERROR)
                if not (0 <= min(v, v + sv) <= max(v, v + sv) <= 128):
                    log.fail(f"{geo_path} bone '{bone['name']}' face '{fname}' V out of [0,128]: {v}, {sv}", EXIT_VERIFY_ERROR)
    log.info(f"Verified {os.path.basename(geo_path)}: {len(g0['bones'])} bones, {cube_count} cubes, 128x128 UVs OK")


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Generate 128x128 GeckoLib .geo.json, weathered .png textures, and .animation.json for Lich DMC weapons."
    )
    parser.add_argument(
        "--weapon",
        choices=("all", "lich_black_katana", "lich_walker_revolver"),
        default="all",
        help="Which Lich weapon to generate (default: all)",
    )
    args = parser.parse_args()

    if args.weapon in ("all", "lich_black_katana"):
        k_geo = os.path.join(RES, "geo", "item", "lich_black_katana.geo.json")
        k_tex = os.path.join(RES, "textures", "item", "lich_black_katana.png")
        k_anim = os.path.join(RES, "animations", "item", "lich_black_katana.animation.json")
        build_katana_texture(k_tex)
        build_katana_geo(k_geo)
        build_katana_anim(k_anim)
        verify_generated_assets(k_geo, k_tex, k_anim)

    if args.weapon in ("all", "lich_walker_revolver"):
        r_geo = os.path.join(RES, "geo", "item", "lich_walker_revolver.geo.json")
        r_tex = os.path.join(RES, "textures", "item", "lich_walker_revolver.png")
        r_anim = os.path.join(RES, "animations", "item", "lich_walker_revolver.animation.json")
        build_revolver_texture(r_tex)
        build_revolver_geo(r_geo)
        build_revolver_anim(r_anim)
        verify_generated_assets(r_geo, r_tex, r_anim)


if __name__ == "__main__":
    main()
