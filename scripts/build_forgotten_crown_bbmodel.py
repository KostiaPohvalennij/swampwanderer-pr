#!/usr/bin/env python3
"""Generate The Forgotten Crown (forgotten_crown) — PHASE 1: SCULPTED SILHOUETTE + WARM 64x64 BARK + RECESSED EYES.
Stage 1 Modeling, Texturing & 19-Bone Rig ONLY (NO flora clutter in Phase 1, NO animations, NO Java/mod writes):
  - <artifact_dir>/scratch/forgotten_crown.geo.json  (Bedrock 1.12.0, 64x64, exact 19 bones)
  - bbmodels/forgotten_crown.png                     (64x64 warm chestnut-umber hand-crafted plank bark)
  - bbmodels/forgotten_crown_e.png                   (64x64 emissive eye slit + subtle mid-face tear mask)

Phase 1 Focus (per 2-phase gate):
  - ~3.53 blocks tall to flat horizontal stump top (Y = 56.4)
  - Warm weathered chestnut-umber plank/crack bark (#755840 -> #634833 -> #4E3726 -> #362418 -> #21150E)
  - Smooth 3-tier sculpted V-taper torso (chest -> mid-ribcage -> waist -> pelvis, zero 90-deg box shelf)
  - Squat heavy stump head, flat browless forehead, mouthless, recessed 3D sockets + narrow red eyes & thin 1-2px tears
  - Sweeping 2-tier bark pauldrons + inner collar, bowed heavy arms + 2-segment curved claw-fists, athletic legs + splaying root feet

Pure Python + Pillow (no numpy).
"""

import json
import math
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ARTIFACT_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46")
SCRATCH_GEO = ARTIFACT_DIR / "scratch" / "forgotten_crown.geo.json"
BBMODEL_DIR = ROOT / "bbmodels"
TEX_PATH = BBMODEL_DIR / "forgotten_crown.png"
EMI_PATH = BBMODEL_DIR / "forgotten_crown_e.png"

TEX_W = 64
TEX_H = 64

# ── Strictly non-overlapping 64x64 UV Atlas (Phase 1 active rects + Phase 2 flora slots reserved) ──
UV = {
    "FACE_BARK":   (0,  0,  16, 16),
    "HEAD_TOP":    (16, 0,  14, 14),
    "BARK_TORSO":  (30, 0,  22, 24),
    "EYE_GLOW":    (52, 0,  4,  8),
    "SOCKET_DK":   (56, 0,  4,  8),

    "PAULDRON":    (0,  16, 18, 12),

    "BARK_BACK":   (0,  28, 24, 24),
    "BARK_LIMB":   (24, 28, 16, 24),
    "BARK_DARK":   (40, 28, 14, 14),

    "TRANS":       (63, 63, 1,  1),
}

REQUIRED_BONES = [
    "root",
    "body_lower",
    "leg_left", "shin_left", "foot_left",
    "leg_right", "shin_right", "foot_right",
    "torso",
    "chest",
    "head",
    "moss_shoulder_left", "moss_shoulder_right",
    "arm_left", "forearm_left", "hand_left",
    "arm_right", "forearm_right", "hand_right",
]


def hex_rgba(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def lerp_c(c1, c2, t, a=None):
    t = max(0.0, min(1.0, float(t)))
    out_a = c1[3] if (a is None and len(c1) > 3) else (255 if a is None else a)
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
        int(round(out_a)),
    )


def fuv(name, fx0=0.0, fy0=0.0, fx1=1.0, fy1=1.0, flip_u=False):
    x, y, w, h = UV[name]
    u0, u1 = x + w * fx0, x + w * fx1
    v0, v1 = y + h * fy0, y + h * fy1
    if flip_u:
        return {"uv": [round(u1, 3), round(v0, 3)], "uv_size": [round(u0 - u1, 3), round(v1 - v0, 3)]}
    return {"uv": [round(u0, 3), round(v0, 3)], "uv_size": [round(u1 - u0, 3), round(v1 - v0, 3)]}


def box_uv(all_uv, north=None, south=None, east=None, west=None, up=None, down=None):
    # south NEVER falls back to north (prevents face/eyes leaking onto back!)
    return {
        "north": north if north is not None else all_uv,
        "south": south if south is not None else all_uv,
        "east":  east  if east  is not None else all_uv,
        "west":  west  if west  is not None else (east if east is not None else all_uv),
        "up":    up    if up    is not None else all_uv,
        "down":  down  if down  is not None else (up if up is not None else all_uv),
    }


def check_uv_overlaps():
    items = list(UV.items())
    for i in range(len(items)):
        n1, (x1, y1, w1, h1) = items[i]
        assert 0 <= x1 and 0 <= y1 and x1 + w1 <= TEX_W and y1 + h1 <= TEX_H, f"UV OOB: {n1}"
        for j in range(i + 1, len(items)):
            n2, (x2, y2, w2, h2) = items[j]
            ox = min(x1 + w1, x2 + w2) - max(x1, x2)
            oy = min(y1 + h1, y2 + h2) - max(y1, y2)
            assert not (ox > 0 and oy > 0), f"UV overlap: {n1} {UV[n1]} vs {n2} {UV[n2]}"


def build_textures():
    """Phase 1 hand-crafted warm chestnut-umber bog bark + narrow glowing eyes (NO flora clutter yet!)."""
    img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    px = img.load()
    epx = emi.load()

    # Warm weathered chestnut-umber palette matched directly to concept sheet
    B0 = hex_rgba("#21150E")  # deep vertical bark split AO
    B1 = hex_rgba("#362418")  # shaded bark groove
    B2 = hex_rgba("#4E3726")  # core warm bog wood
    B3 = hex_rgba("#634833")  # warm mid-light wood plank
    B4 = hex_rgba("#755840")  # sunlit weathered ridge highlight
    BARK = [B0, B1, B2, B3, B4]

    SOCK  = hex_rgba("#120806")  # deep recessed eye cavity
    E_HOT = hex_rgba("#FF6050")  # glowing red slit core
    E_RED = hex_rgba("#FF1A1A")  # primary blazing red eye slit
    E_DK  = hex_rgba("#B80F14")  # crimson edge rim
    E_T1  = hex_rgba("#7D1418")  # thin upper weeping tint
    E_T2  = hex_rgba("#4B1514")  # faded mid-face tear tint

    def put_grid(name, rows, pal, emit_chars=None):
        x0, y0, w, h = UV[name]
        assert len(rows) == h, f"Height mismatch for {name}: {len(rows)} vs {h}"
        for ly, row in enumerate(rows):
            assert len(row) == w, f"Width mismatch for {name} row {ly}: {len(row)} vs {w}"
            for lx, ch in enumerate(row):
                c = pal[ch]
                px[x0 + lx, y0 + ly] = c
                if emit_chars and ch in emit_chars and c[3] > 0:
                    epx[x0 + lx, y0 + ly] = emit_chars[ch]

    def paint_warm_plank_bark(name, splits, plank_widths=(3, 4, 3), dark_bias=0.0, horiz_seams=()):
        """Hand-crafted crisp vertical weathered bark planks with organic wood fissures and bevels."""
        x0, y0, w, h = UV[name]
        # Map each column to a bark plank id & offset within that plank
        plank_id = [0] * w
        plank_off = [0] * w
        cur_id, cur_off, pi = 0, 0, 0
        for lx in range(w):
            plank_id[lx] = cur_id
            plank_off[lx] = cur_off
            cur_off += 1
            if cur_off >= plank_widths[pi % len(plank_widths)]:
                cur_id += 1
                cur_off = 0
                pi += 1

        for ly in range(h):
            for lx in range(w):
                pid = plank_id[lx]
                poff = plank_off[lx]
                pw = plank_widths[pid % len(plank_widths)]
                # Subtle organic bark grain wave
                wave = math.sin((ly * 0.42) + pid * 1.7) * 0.55 + math.cos(lx * 1.1 + ly * 0.18) * 0.35
                # Center of each plank catches warm light; plank edges darken naturally
                edge_shade = -0.85 if poff == pw - 1 else (0.45 if poff == 1 else 0.10)
                if poff == 0:
                    edge_shade = -0.55
                # Occasional subtle wood knot / grain step
                knot = 0.5 if ((lx * 3 + ly) % 11 == 0) else (-0.4 if (lx + ly * 2) % 13 == 0 else 0.0)
                val = 2.45 + edge_shade + wave * 0.65 + knot - dark_bias

                # Explicit deep dark vertical fissures with slight organic wiggle
                for sx in splits:
                    wiggle = 0.35 * math.sin(ly * 0.55 + sx)
                    dist = abs(lx - (sx + wiggle))
                    if dist < 0.48:
                        val = 0.1 if (ly % 6 != 0) else 0.8
                    elif dist < 1.10:
                        val = min(val, 1.55)

                # Optional horizontal bark cracks / plate seams
                for sy in horiz_seams:
                    if ly == sy:
                        val = min(val, 0.4 if (lx % 5 != 0) else 1.2)
                    elif ly == sy + 1:
                        val = max(val, 3.1)

                idx = max(0, min(4, int(round(val))))
                c = BARK[idx]
                if ly == 0:
                    c = lerp_c(c, B0, 0.25)
                elif ly == h - 1:
                    c = lerp_c(c, B0, 0.30)
                px[x0 + lx, y0 + ly] = c

    # 1. FACE_BARK (16x16) — Warm vertical carved bog-wood face:
    #    - Strictly flat vertical browless forehead above eyes
    #    - Strictly continuous mouthless bark lower face
    #    - Deep carved vertical fissures + THIN 1-2px crimson weeping streaks ending mid-face!
    paint_warm_plank_bark("FACE_BARK", splits=(2.0, 4.0, 7.5, 11.0, 13.5), plank_widths=(3, 4, 2, 4, 3), dark_bias=0.10)
    fx0, fy0, _, _ = UV["FACE_BARK"]
    # Warm center nose ridge highlight down cols 7..8
    for ly in range(2, 13):
        px[fx0 + 7, fy0 + ly] = B3 if ly % 3 != 0 else B2
        px[fx0 + 8, fy0 + ly] = B3 if ly % 4 == 1 else B2

    # Dark socket walls aligned at cols 3..5 & 10..12, rows 5..9
    # Beneath sockets: THIN 1-2px crimson tear streaks nestled inside the bark grooves (rows 10..12 only!)
    for eye_c, center_off in ((3, 1), (10, 1)):
        for ly in range(5, 10):
            for lx in range(eye_c, eye_c + 3):
                px[fx0 + lx, fy0 + ly] = SOCK
        # Thin 1-2px tapering crimson weeping streak (NOT chunky 3x3 blocks!)
        cx = fx0 + eye_c + center_off
        px[cx,     fy0 + 10] = E_DK
        px[cx - 1, fy0 + 10] = E_T2
        px[cx,     fy0 + 11] = E_T1
        px[cx,     fy0 + 12] = E_T2
        # Subtle glow strictly on the thin tear streak (no halo on cheeks)
        epx[cx, fy0 + 10] = (230, 22, 22, 95)
        epx[cx, fy0 + 11] = (200, 18, 18, 52)
        epx[cx, fy0 + 12] = (170, 16, 16, 24)

    # 2. HEAD_TOP (14x14) — Warm flat cut tree-stump wood rings
    htx, hty, htw, hth = UV["HEAD_TOP"]
    for ly in range(hth):
        for lx in range(htw):
            d = max(abs(lx - 6.5), abs(ly - 6.5))
            if d < 1.6:
                c = B3
            elif d < 2.8:
                c = B2
            elif d < 4.2:
                c = B4 if (lx + ly) % 3 == 0 else B3
            elif d < 5.5:
                c = B1
            else:
                c = B0
            px[htx + lx, hty + ly] = c

    # 3. EYE_GLOW (4x8) — Narrow hooded-top blazing red eye slit tapering cleanly downward
    put_grid("EYE_GLOW", [
        "dRRd",
        "RHHR",
        "dHRd",
        "dHRd",
        ".RR.",
        ".dr.",
        ".r..",
        "....",
    ], {".": SOCK, "d": E_DK, "r": E_T1, "R": E_RED, "H": E_HOT},
        emit_chars={"d": (200, 16, 18, 220), "r": (140, 16, 16, 145), "R": (255, 26, 26, 255), "H": (255, 96, 80, 255)})

    put_grid("SOCKET_DK", ["ssss"] * 8, {"s": SOCK})

    # 4. BARK_TORSO (22x24), BARK_BACK (24x24), PAULDRON (18x12), BARK_LIMB (16x24), BARK_DARK (14x14)
    paint_warm_plank_bark("BARK_TORSO", splits=(4.0, 10.5, 17.0), plank_widths=(4, 3, 4, 3, 4, 4))
    paint_warm_plank_bark("BARK_BACK",  splits=(5.0, 11.5, 18.0), plank_widths=(4, 3, 4, 4, 3, 4))
    paint_warm_plank_bark("PAULDRON",   splits=(4.5, 10.0, 14.5), plank_widths=(4, 3, 4, 3, 4), horiz_seams=(5, 10))
    paint_warm_plank_bark("BARK_LIMB",  splits=(4.0, 11.5),       plank_widths=(3, 4, 3, 3, 3))
    paint_warm_plank_bark("BARK_DARK",  splits=(3.5, 9.5),        plank_widths=(3, 4, 3, 4), dark_bias=0.75)

    return img, emi


def mk_cube(origin, size, uv, inflate=0.0, rotation=None, pivot=None):
    c = {
        "origin": [round(v, 3) for v in origin],
        "size":   [round(v, 3) for v in size],
        "uv":     uv,
    }
    if inflate != 0.0:
        c["inflate"] = round(inflate, 3)
    if rotation is not None:
        c["rotation"] = [round(v, 3) for v in rotation]
    if pivot is not None:
        c["pivot"] = [round(v, 3) for v in pivot]
    return c


def build_geo():
    """Phase 1 sculpted 19-bone treant-golem silhouette (~3.53 blocks tall, smooth V-taper, curved fists, athletic stance)."""
    bones = []

    def add_bone(name, parent, pivot, cubes=None, rotation=None):
        b = {"name": name, "pivot": [round(v, 3) for v in pivot]}
        if parent is not None:
            b["parent"] = parent
        if rotation is not None:
            b["rotation"] = [round(v, 3) for v in rotation]
        if cubes:
            b["cubes"] = cubes
        bones.append(b)

    add_bone("root", None, [0, 0, 0])

    # ── PELVIS & WIDE-STANCE ATHLETIC LEGS WITH SPLAYING ROOT FEET (NO ROOT PILE!) ──
    add_bone("body_lower", "root", [0, 21.5, 0], cubes=[
        mk_cube([-6.8, 19.6, -4.3], [13.6, 4.8, 8.6],
                box_uv(all_uv=fuv("BARK_TORSO", fy0=0.55, fy1=0.90),
                       south=fuv("BARK_BACK", fy0=0.55, fy1=0.90))),
    ])

    for side, sgn in (("left", 1), ("right", -1)):
        lx = 5.6 * sgn
        add_bone(f"leg_{side}", "body_lower", [lx, 21.5, 0.0], rotation=[-6, 0, -3 * sgn], cubes=[
            mk_cube([lx - 2.9, 11.2, -3.0], [5.8, 10.6, 6.0],
                    box_uv(all_uv=fuv("BARK_LIMB", fx0=0.0, fx1=0.75, fy0=0.0, fy1=0.55),
                           south=fuv("BARK_BACK", fx0=0.1, fx1=0.6, fy0=0.2, fy1=0.7))),
        ])
        add_bone(f"shin_{side}", f"leg_{side}", [lx, 11.5, 0.0], rotation=[7, 0, 3 * sgn], cubes=[
            mk_cube([lx - 2.7, 2.5, -2.9], [5.4, 9.4, 5.8],
                    box_uv(all_uv=fuv("BARK_LIMB", fx0=0.2, fx1=0.95, fy0=0.45, fy1=1.0),
                           south=fuv("BARK_BACK", fx0=0.4, fx1=0.9, fy0=0.4, fy1=0.9))),
            # Sculpted knee wood plate
            mk_cube([lx - 2.5, 9.5, -3.3], [5.0, 2.6, 0.9], box_uv(all_uv=fuv("BARK_DARK"))),
        ])
        add_bone(f"foot_{side}", f"shin_{side}", [lx, 3.0, 0.0], rotation=[-1, 0, 0], cubes=[
            # Chunky ankle + wide-splaying 3-toe root foot & heel spur planted squarely at Y = 0
            mk_cube([lx - 2.9, 0.0, -3.1], [5.8, 3.2, 6.2], box_uv(all_uv=fuv("BARK_DARK"))),
            mk_cube([lx - 2.8, 0.0, -6.2], [1.8, 2.0, 3.5], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[0, 22, 0], pivot=[lx - 1.9, 1.0, -3.1]),
            mk_cube([lx - 0.9, 0.0, -6.6], [1.8, 2.2, 3.8], box_uv(all_uv=fuv("BARK_DARK"))),
            mk_cube([lx + 1.0, 0.0, -6.1], [1.8, 1.9, 3.4], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[0, -22, 0], pivot=[lx + 1.9, 1.0, -3.1]),
            mk_cube([lx - 1.4, 0.0, 2.8], [2.8, 2.0, 2.1], box_uv(all_uv=fuv("BARK_DARK"))),
        ])

    # ── SMOOTH 3-TIER V-TAPERED TORSO & HUNCHED CHEST (ZERO 90-DEG BOX SHELF!) ──
    add_bone("torso", "body_lower", [0, 23.0, 0.0], cubes=[
        # Lower trunk waist (12.6 x 7.6 x 8.4)
        mk_cube([-6.3, 23.0, -4.2], [12.6, 7.6, 8.4],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.1, fx1=0.9, fy0=0.50, fy1=0.98),
                       south=fuv("BARK_BACK", fx0=0.1, fx1=0.9, fy0=0.50, fy1=0.98))),
        # Mid-ribcage smooth transition tier (15.2 x 5.2 x 9.6 -> eliminates chest shelf!)
        mk_cube([-7.6, 29.0, -4.8], [15.2, 5.2, 9.6],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.05, fx1=0.95, fy0=0.30, fy1=0.65),
                       south=fuv("BARK_BACK", fx0=0.05, fx1=0.95, fy0=0.30, fy1=0.65))),
        # Angled lateral bark ribs bridging waist smoothly into wide upper chest
        mk_cube([-7.4, 24.4, -4.3], [1.8, 9.2, 8.2],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.0, fx1=0.35, fy0=0.3, fy1=0.9)),
                rotation=[0, 0, -11], pivot=[-6.3, 24.4, -0.2]),
        mk_cube([5.6, 24.4, -4.3], [1.8, 9.2, 8.2],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.65, fx1=1.0, fy0=0.3, fy1=0.9)),
                rotation=[0, 0, 11], pivot=[6.3, 24.4, -0.2]),
    ])

    add_bone("chest", "torso", [0, 32.5, -0.4], rotation=[6, 0, 0], cubes=[
        # Broad upper chest (17.6 x 11.8 x 10.8) merging seamlessly from mid-ribcage 15.2!
        mk_cube([-8.8, 33.4, -5.6], [17.6, 11.8, 10.8],
                box_uv(all_uv=fuv("BARK_TORSO", fy0=0.0, fy1=0.65),
                       north=fuv("BARK_TORSO", fy0=0.0, fy1=0.65),
                       south=fuv("BARK_BACK", fy0=0.0, fy1=0.65),
                       east=fuv("BARK_TORSO", fx0=0.0, fx1=0.55, fy0=0.0, fy1=0.65),
                       west=fuv("BARK_TORSO", fx0=0.45, fx1=1.0, fy0=0.0, fy1=0.65),
                       up=fuv("HEAD_TOP"))),
        # Muscular angled front pectoral bark bevels (organic split chest volume)
        mk_cube([-8.2, 34.8, -6.1], [6.2, 8.8, 0.7],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.05, fx1=0.45, fy0=0.05, fy1=0.55)),
                rotation=[0, -6, -4], pivot=[-8.2, 39.0, -5.7]),
        mk_cube([2.0, 34.8, -6.1], [6.2, 8.8, 0.7],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.55, fx1=0.95, fy0=0.05, fy1=0.55)),
                rotation=[0, 6, 4], pivot=[8.2, 39.0, -5.7]),
        # Sculpted upper-back hump
        mk_cube([-7.2, 36.4, 4.4], [14.4, 8.2, 1.8],
                box_uv(all_uv=fuv("BARK_BACK", fy0=0.0, fy1=0.60), south=fuv("BARK_BACK", fy0=0.0, fy1=0.60))),
    ])

    # ── SQUAT HEAVY STUMP HEAD (Y=45.2..56.4 = 3.53 blocks, flat horizontal top, counter-rotated -6 deg) ──
    head_cubes = [
        # Core stump head behind the 0.65-deep flat vertical face
        mk_cube([-5.2, 45.2, -6.75], [10.4, 11.2, 9.35],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.1, fx1=0.85, fy0=0.0, fy1=0.75),
                       north=fuv("SOCKET_DK"),
                       south=fuv("BARK_BACK", fx0=0.1, fx1=0.85, fy0=0.0, fy1=0.75),
                       west=fuv("BARK_TORSO", fx0=0.1, fx1=0.85, fy0=0.0, fy1=0.75, flip_u=True),
                       up=fuv("HEAD_TOP"),
                       down=fuv("BARK_DARK"))),
        # Completely flat browless, mouthless vertical front bark layer split around 2 narrow eye openings
        # Eye socket openings: X = [-3.25..-1.3] & [+1.3..+3.25] (1.95 wide), Y = [49.4..53.0] (3.6 tall)
        mk_cube([-5.2, 53.0, -7.40], [10.4, 3.4, 0.65],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.1, fx1=0.25, fy0=0.0, fy1=0.25),
                       north=fuv("FACE_BARK", fy0=0.0, fy1=3.4/11.2),
                       up=fuv("HEAD_TOP", fy0=0.0, fy1=0.15),
                       down=fuv("SOCKET_DK"))),
        mk_cube([-5.2, 45.2, -7.40], [10.4, 4.2, 0.65],
                box_uv(all_uv=fuv("BARK_TORSO", fx0=0.1, fx1=0.25, fy0=0.45, fy1=0.75),
                       north=fuv("FACE_BARK", fy0=7.0/11.2, fy1=1.0),
                       up=fuv("SOCKET_DK"),
                       down=fuv("BARK_DARK"))),
        mk_cube([-1.3, 49.4, -7.40], [2.6, 3.6, 0.65],
                box_uv(all_uv=fuv("SOCKET_DK"),
                       north=fuv("FACE_BARK", fx0=3.9/10.4, fx1=6.5/10.4, fy0=3.4/11.2, fy1=7.0/11.2))),
        mk_cube([3.25, 49.4, -7.40], [1.95, 3.6, 0.65],
                box_uv(all_uv=fuv("SOCKET_DK"),
                       east=fuv("BARK_TORSO", fx0=0.23, fx1=0.33, fy0=0.25, fy1=0.45),
                       north=fuv("FACE_BARK", fx0=8.45/10.4, fx1=1.0, fy0=3.4/11.2, fy1=7.0/11.2))),
        mk_cube([-5.2, 49.4, -7.40], [1.95, 3.6, 0.65],
                box_uv(all_uv=fuv("SOCKET_DK"),
                       west=fuv("BARK_TORSO", fx0=0.23, fx1=0.33, fy0=0.25, fy1=0.45),
                       north=fuv("FACE_BARK", fx0=0.0, fx1=1.95/10.4, fy0=3.4/11.2, fy1=7.0/11.2))),
        # Narrow hooded-top glowing red eyes recessed inside the dark 3D sockets!
        mk_cube([1.70, 49.55, -6.92], [1.15, 3.20, 0.20], box_uv(all_uv=fuv("EYE_GLOW"))),
        mk_cube([-2.85, 49.55, -6.92], [1.15, 3.20, 0.20], box_uv(all_uv=fuv("EYE_GLOW"))),
    ]
    add_bone("head", "chest", [0, 45.2, -2.5], rotation=[-6, 0, 0], cubes=head_cubes)

    # ── SWEEPING 2-TIER WEATHERED BARK PAULDRONS + INNER COLLAR PLATE ──
    for side, sgn in (("left", 1), ("right", -1)):
        px_col = 5.4 * sgn
        ox_col = px_col if sgn > 0 else px_col - 4.4
        px1 = 8.0 * sgn
        ox1 = px1 if sgn > 0 else px1 - 7.8
        ox2 = (px1 + 2.2 * sgn) if sgn > 0 else (px1 - 2.2 - 6.8)
        add_bone(f"moss_shoulder_{side}", "chest", [10.4 * sgn, 44.2, -0.4], cubes=[
            # Inner trapezius collar bevel connecting smoothly to upper chest
            mk_cube([ox_col, 44.0, -4.8], [4.4, 2.0, 9.2], box_uv(all_uv=fuv("PAULDRON", fy0=0.0, fy1=0.7)),
                    rotation=[0, 0, -6 * sgn], pivot=[px_col, 45.2, -0.2]),
            # 2 broad smoothly sloped weathered bark shoulder plates
            mk_cube([ox1, 42.4, -5.8], [7.8, 2.9, 10.6], box_uv(all_uv=fuv("PAULDRON")),
                    rotation=[0, 0, -14 * sgn], pivot=[px1, 45.0, -0.4]),
            mk_cube([ox2, 39.6, -5.2], [6.8, 2.6, 9.4], box_uv(all_uv=fuv("PAULDRON")),
                    rotation=[0, 0, -24 * sgn], pivot=[px1 + 2.2 * sgn, 42.2, -0.4]),
        ])

    # ── BOWED HEAVY ARMS & 2-SEGMENT CURVED WOODEN CLAW-FISTS (STRICTLY NO WEAPONS!) ──
    for side, sgn in (("left", 1), ("right", -1)):
        ax = 12.6 * sgn
        add_bone(f"arm_{side}", "chest", [ax, 41.2, -0.4], rotation=[0, 0, -12 * sgn], cubes=[
            mk_cube([ax - 3.2, 29.0, -3.4], [6.4, 12.6, 6.4],
                    box_uv(all_uv=fuv("BARK_LIMB", fx0=0.0, fx1=0.75, fy0=0.0, fy1=0.55),
                           south=fuv("BARK_BACK", fx0=0.1, fx1=0.6, fy0=0.0, fy1=0.5))),
            # Gnarled elbow wood ridge
            mk_cube([ax - 3.4, 28.0, -3.2], [6.8, 2.8, 6.0], box_uv(all_uv=fuv("BARK_DARK"))),
        ])
        add_bone(f"forearm_{side}", f"arm_{side}", [ax, 29.2, -0.4], rotation=[-18, 0, 8 * sgn], cubes=[
            mk_cube([ax - 3.1, 18.6, -3.4], [6.2, 11.0, 6.2],
                    box_uv(all_uv=fuv("BARK_LIMB", fx0=0.25, fx1=1.0, fy0=0.45, fy1=1.0),
                           south=fuv("BARK_BACK", fx0=0.4, fx1=0.9, fy0=0.45, fy1=0.95))),
        ])
        add_bone(f"hand_{side}", f"forearm_{side}", [ax, 19.0, -0.4], rotation=[-8, 0, 8 * sgn], cubes=[
            # Heavy sculpted golem palm block
            mk_cube([ax - 3.0, 14.4, -3.2], [6.0, 4.6, 5.4], box_uv(all_uv=fuv("BARK_DARK"))),
            # 2-segment curved blocky wooden claw-fingers (upper knuckles 18 deg + curled inward tips 46 deg)
            # Finger 1 (outer)
            mk_cube([ax - 2.9, 12.2, -3.0], [1.85, 2.4, 2.2], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[18, 0, 0], pivot=[ax - 2.0, 14.4, -2.0]),
            mk_cube([ax - 2.8, 10.4, -2.2], [1.70, 2.2, 1.9], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[46, 0, 0], pivot=[ax - 2.0, 12.4, -1.3]),
            # Finger 2 (center)
            mk_cube([ax - 0.9, 12.0, -3.2], [1.90, 2.6, 2.3], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[18, 0, 0], pivot=[ax, 14.4, -2.1]),
            mk_cube([ax - 0.85, 10.1, -2.3], [1.75, 2.3, 2.0], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[46, 0, 0], pivot=[ax, 12.2, -1.3]),
            # Finger 3 (inner)
            mk_cube([ax + 1.1, 12.3, -3.0], [1.85, 2.3, 2.2], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[18, 0, 0], pivot=[ax + 2.0, 14.4, -2.0]),
            mk_cube([ax + 1.15, 10.5, -2.2], [1.70, 2.1, 1.9], box_uv(all_uv=fuv("BARK_DARK")),
                    rotation=[46, 0, 0], pivot=[ax + 2.0, 12.5, -1.3]),
            # Distinct separated inward-angled thumb
            mk_cube([ax + (-3.8 if sgn > 0 else 2.0), 12.8, -4.0], [1.8, 3.2, 2.0],
                    box_uv(all_uv=fuv("BARK_DARK")), rotation=[22, 0, 22 * sgn],
                    pivot=[ax - 2.8 * sgn, 15.2, -3.0]),
        ])

    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.forgotten_crown",
                "texture_width": TEX_W,
                "texture_height": TEX_H,
                "visible_bounds_width": 4.6,
                "visible_bounds_height": 4.8,
                "visible_bounds_offset": [0, 2.0, 0],
            },
            "bones": bones,
        }],
    }


def self_check(geo: dict, tex: Image.Image, emi: Image.Image):
    check_uv_overlaps()
    assert tex.size == (TEX_W, TEX_H) and tex.mode == "RGBA"
    assert emi.size == (TEX_W, TEX_H) and emi.mode == "RGBA"

    tpx, epx = tex.load(), emi.load()
    emi_count = 0
    for y in range(TEX_H):
        for x in range(TEX_W):
            if epx[x, y][3] > 0:
                assert tpx[x, y][3] > 0, f"Emissive pixel at transparent texel ({x},{y})"
                emi_count += 1
    assert emi_count >= 20, f"Emissive mask unexpectedly sparse: {emi_count}"

    bones = geo["minecraft:geometry"][0]["bones"]
    names = [b["name"] for b in bones]
    assert set(names) == set(REQUIRED_BONES), (
        f"Bone mismatch! missing={set(REQUIRED_BONES) - set(names)}, extra={set(names) - set(REQUIRED_BONES)}"
    )
    assert len(names) == len(set(names)), "Duplicate bone name!"
    name_set = set(names)
    cube_count = 0
    for b in bones:
        if "parent" in b:
            assert b["parent"] in name_set, f"Missing parent {b['parent']} for {b['name']}"
        for c in b.get("cubes", []):
            cube_count += 1
            for fn, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                assert 0.0 <= min(u, u + su) <= max(u, u + su) <= TEX_W, f"U OOB: {b['name']}.{fn} {fd}"
                assert 0.0 <= min(v, v + sv) <= max(v, v + sv) <= TEX_H, f"V OOB: {b['name']}.{fn} {fd}"

    raw_geo = SCRATCH_GEO.read_bytes()
    assert not raw_geo.startswith(b"\xef\xbb\xbf"), "UTF-8 BOM detected!"
    json.loads(raw_geo.decode("utf-8"))

    print(f"Bones: {len(bones)}, Cubes: {cube_count}, Emissive px: {emi_count}")
    print("ALL SELF-CHECKS PASSED.")


def main():
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)
    SCRATCH_GEO.parent.mkdir(parents=True, exist_ok=True)

    tex, emi = build_textures()
    tex.save(TEX_PATH, "PNG")
    emi.save(EMI_PATH, "PNG")

    geo = build_geo()
    SCRATCH_GEO.write_text(json.dumps(geo, indent=2), encoding="utf-8")

    self_check(geo, tex, emi)
    print(f"WROTE: {SCRATCH_GEO}")
    print(f"WROTE: {TEX_PATH}")
    print(f"WROTE: {EMI_PATH}")


if __name__ == "__main__":
    main()
