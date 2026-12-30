#!/usr/bin/env python3
"""
Builds native 128x128 HD player-skin textures for the 3 humanoid mini-bosses:
  - src/main/resources/assets/swampwanderer/textures/entity/gladiator.png
  - src/main/resources/assets/swampwanderer/textures/entity/goblin_slayer.png
  - src/main/resources/assets/swampwanderer/textures/entity/shadow_assassin.png

Each mini-boss already equips its reworked Tier 1 mid-game 128x128 armor
(gladiator_t1_*, goblin_slayer_t1_*, shadow_assassin_t1_*). These skins match
the T1 armor palettes underneath and paint vivid branching purple corruption
cracks across every exposed skin area (faces, necks, bare arms, knees, hands).

Also renders a multi-angle bare + T1-armored preview PNG for visual inspection.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import ROOT

ARTIFACTS_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328")
OUT_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/entity"
ARMOR_GEO_DIR = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
ARMOR_TEX_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"

C_TRANSPARENT = (0, 0, 0, 0)

# Purple corruption fissure palette (deep void -> bruised plum -> vivid violet -> bright magenta core)
C_CRACK_VOID = (28, 11, 46, 255)      # #1C0B2E
C_CRACK_HALO = (76, 29, 110, 255)     # #4C1D6E
C_CRACK_MID = (142, 62, 214, 255)     # #8E3ED6
C_CRACK_HI = (186, 98, 250, 255)      # #BA62FA
C_CRACK_CORE = (232, 121, 249, 255)   # #E879F9

# Skin palettes
SKIN_TAN = (
    (194, 146, 108, 255),  # hi
    (168, 121, 86, 255),   # lit
    (140, 96, 67, 255),    # mid
    (108, 72, 49, 255),    # sh1
    (76, 48, 33, 255),     # sh2
)
SKIN_PALE = (
    (216, 186, 162, 255),
    (192, 160, 136, 255),
    (162, 131, 109, 255),
    (128, 100, 82, 255),
    (92, 70, 58, 255),
)
SKIN_ASH = (
    (168, 158, 174, 255),
    (140, 130, 148, 255),
    (112, 102, 120, 255),
    (82, 74, 90, 255),
    (54, 48, 62, 255),
)

# Matching T1 armor undersuit palettes
GL_T1_LEATHER = (
    (126, 86, 56, 255),
    (98, 64, 41, 255),
    (72, 45, 29, 255),
    (49, 30, 20, 255),
    (30, 18, 12, 255),
)
GL_T1_TUNIC = (
    (126, 56, 46, 255),
    (98, 41, 34, 255),
    (72, 29, 24, 255),
    (48, 19, 16, 255),
    (28, 11, 10, 255),
)
GL_T1_HAIR = (
    (74, 52, 38, 255),
    (54, 37, 27, 255),
    (38, 25, 18, 255),
    (24, 16, 12, 255),
    (14, 9, 7, 255),
)
GS_T1_DARK = (
    (66, 68, 76, 255),
    (48, 50, 58, 255),
    (34, 36, 42, 255),
    (22, 24, 29, 255),
    (13, 14, 18, 255),
)
GS_T1_LEATHER = (
    (108, 76, 52, 255),
    (84, 58, 39, 255),
    (62, 42, 28, 255),
    (42, 28, 19, 255),
    (26, 17, 12, 255),
)
SA_T1_CLOTH = (
    (78, 82, 88, 255),
    (58, 61, 68, 255),
    (42, 44, 50, 255),
    (28, 30, 35, 255),
    (17, 18, 22, 255),
)
SA_T1_LEATHER = (
    (106, 74, 52, 255),
    (82, 56, 39, 255),
    (60, 40, 28, 255),
    (41, 27, 19, 255),
    (25, 16, 11, 255),
)


# Standard MC 64x64 player skin UV boxes scaled 2x -> native 128x128
def _box_rects(ox: int, oy: int, w: int, h: int, d: int) -> dict[str, tuple[int, int, int, int]]:
    return {
        "up": (ox + d, oy, w, d),
        "down": (ox + d + w, oy, w, d),
        "right": (ox, oy + d, d, h),     # entity right (-X)
        "front": (ox + d, oy + d, w, h), # face (-Z)
        "left": (ox + d + w, oy + d, d, h),  # entity left (+X)
        "back": (ox + d + w + d, oy + d, w, h),  # back (+Z)
    }


HEAD_UV = _box_rects(0, 0, 16, 16, 16)
BODY_UV = _box_rects(32, 32, 16, 24, 8)
RARM_UV = _box_rects(80, 32, 8, 24, 8)
LARM_UV = _box_rects(64, 96, 8, 24, 8)
RLEG_UV = _box_rects(0, 32, 8, 24, 8)
LLEG_UV = _box_rects(32, 96, 8, 24, 8)


def _pset(px, rect, rx: int, ry: int, col):
    x, y, w, h = rect
    if 0 <= rx < w and 0 <= ry < h:
        px[x + rx, y + ry] = col


def _pget(px, rect, rx: int, ry: int):
    x, y, w, h = rect
    if 0 <= rx < w and 0 <= ry < h:
        return px[x + rx, y + ry]
    return C_TRANSPARENT


def _blend(c0, c1, t: float):
    t = max(0.0, min(1.0, t))
    return (
        int(c0[0] + (c1[0] - c0[0]) * t),
        int(c0[1] + (c1[1] - c0[1]) * t),
        int(c0[2] + (c1[2] - c0[2]) * t),
        255,
    )


def _sample(ramp, t: float):
    t = max(0.0, min(1.0, t)) * (len(ramp) - 1)
    i = min(len(ramp) - 2, int(t))
    return _blend(ramp[i], ramp[i + 1], t - i)


def shade_skin_rect(px, rect, ramp, muscle: bool = False):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = abs((rx / max(1, w - 1)) - 0.5) * 2.0
            t = 0.20 + 0.34 * v + 0.32 * (u ** 1.6)
            if muscle and h >= 20:
                if ry in (6, 12):
                    t += 0.14
                elif 2 <= ry <= 5 and u < 0.45:
                    t -= 0.12
                elif 8 <= ry <= 11 and u < 0.40:
                    t -= 0.10
            if (rx + ry * 3) % 11 == 0:
                t += 0.04
            _pset(px, rect, rx, ry, _sample(ramp, t))


def shade_cloth_rect(px, rect, ramp, quilted: bool = False):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            u = abs((rx / max(1, w - 1)) - 0.5) * 2.0
            t = 0.28 + 0.32 * v + 0.24 * u
            if quilted and (rx + ry) % 4 == 0:
                t += 0.16
            elif quilted and (rx - ry) % 4 == 0:
                t += 0.10
            elif rx % 4 == 0:
                t += 0.10
            elif rx % 4 == 2:
                t -= 0.06
            if ry == 0 or ry == h - 1:
                t += 0.16
            _pset(px, rect, rx, ry, _sample(ramp, t))


def shade_leather_rect(px, rect, ramp):
    _, _, w, h = rect
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            if rx in (0, w - 1) or ry in (0, h - 1):
                t = 0.85
            elif (rx == 1 or rx == w - 2) and ry % 3 == 1:
                t = 0.18
            else:
                t = 0.30 + 0.35 * v + (0.06 if (rx + ry) % 5 == 0 else 0.0)
            _pset(px, rect, rx, ry, _sample(ramp, t))


def paint_purple_cracks(px, rect, polylines: list[list[tuple[int, int]]], core_every: int = 2):
    """
    Paints bruised plum halo -> dark void edge -> vivid violet/magenta energy core
    along jagged branching paths inside `rect`.
    """
    _, _, w, h = rect
    pts: list[tuple[int, int]] = []
    pt_set: set[tuple[int, int]] = set()
    for poly in polylines:
        for i in range(len(poly) - 1):
            x0, y0 = poly[i]
            x1, y1 = poly[i + 1]
            steps = max(abs(x1 - x0), abs(y1 - y0), 1)
            for s in range(steps + 1):
                cx = round(x0 + (x1 - x0) * s / steps)
                cy = round(y0 + (y1 - y0) * s / steps)
                if 0 <= cx < w and 0 <= cy < h and (cx, cy) not in pt_set:
                    pts.append((cx, cy))
                    pt_set.add((cx, cy))

    # 1. Soft bruised plum halo around crack path
    for cx, cy in pts:
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in pt_set:
                cur = _pget(px, rect, nx, ny)
                if cur[3] > 200:
                    _pset(px, rect, nx, ny, _blend(cur, C_CRACK_HALO, 0.45))

    # 2. Dark void edge flanking core + vivid violet/magenta fissure line
    for i, (cx, cy) in enumerate(pts):
        if i % (core_every + 1) == 0:
            col = C_CRACK_CORE
        elif i % 2 == 0:
            col = C_CRACK_HI
        else:
            col = C_CRACK_MID
        _pset(px, rect, cx, cy, col)
        # Occasional 1px dark void shadow pixel directly below-right for etched depth
        if i % 3 == 1:
            nx, ny = cx + 1, cy + 1
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in pt_set:
                cur = _pget(px, rect, nx, ny)
                if cur[3] > 200:
                    _pset(px, rect, nx, ny, _blend(cur, C_CRACK_VOID, 0.65))


def paint_head_base(px, skin_ramp, hair_ramp=None, stubble=False, eye_core=None, eye_glow=None):
    for f, r in HEAD_UV.items():
        shade_skin_rect(px, r, skin_ramp)
    if hair_ramp is not None:
        shade_cloth_rect(px, HEAD_UV["up"], hair_ramp)
        shade_cloth_rect(px, HEAD_UV["back"], hair_ramp)
        for f in ("left", "right"):
            r = HEAD_UV[f]
            for ry in range(7):
                for rx in range(16):
                    _pset(px, r, rx, ry, _sample(hair_ramp, 0.25 + 0.08 * ry))
            for ry in range(7, 16):
                cols = range(8, 16) if f == "right" else range(0, 8)
                for rx in cols:
                    _pset(px, r, rx, ry, _sample(hair_ramp, 0.35 + 0.04 * ry))
    # Front face details (16x16; vanilla MC eyes at py=4 -> ry=8..9)
    hf = HEAD_UV["front"]
    if hair_ramp is not None:
        for ry in range(4):
            for rx in range(16):
                _pset(px, hf, rx, ry, _sample(hair_ramp, 0.30 + 0.12 * ry))
    # Brow shadow (ry=6..7)
    for rx in range(2, 7):
        _pset(px, hf, rx, 7, skin_ramp[4])
    for rx in range(9, 14):
        _pset(px, hf, rx, 7, skin_ramp[4])
    # Eye sockets & fierce eyes (ry=8..9 aligned 1:1 with vanilla py=4!)
    for ex0 in (2, 10):
        for ry in (8, 9):
            for rx in range(ex0, ex0 + 4):
                _pset(px, hf, rx, ry, (24, 14, 28, 255))
        if eye_core is not None:
            _pset(px, hf, ex0 + 1, 8, eye_glow)
            _pset(px, hf, ex0 + 2, 8, eye_core)
            _pset(px, hf, ex0 + 1, 9, eye_glow)
            _pset(px, hf, ex0 + 2, 9, eye_glow)
    # Subtle nose bridge highlight & shadow
    for ry in (8, 9, 10):
        _pset(px, hf, 7, ry, skin_ramp[0])
        _pset(px, hf, 8, ry, skin_ramp[2])
    _pset(px, hf, 7, 11, skin_ramp[4])
    _pset(px, hf, 8, 11, skin_ramp[4])
    # Stubble & grim mouth (ry=12..15)
    if stubble:
        for ry in range(12, 16):
            for rx in range(2, 14):
                if (rx + ry * 2) % 3 == 0:
                    _pset(px, hf, rx, ry, _blend(skin_ramp[3], (42, 28, 22, 255), 0.5))
    for rx in range(5, 11):
        _pset(px, hf, rx, 13, (46, 22, 24, 255))
        _pset(px, hf, rx, 14, skin_ramp[4])


# ---------------------------------------------------------------------------
# 1. GLADIATOR (wears gladiator_t1 — transparent T-visor, bare right arm, knees!)
# ---------------------------------------------------------------------------
def build_gladiator_skin() -> Image.Image:
    im = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    px = im.load()

    paint_head_base(
        px,
        SKIN_TAN,
        hair_ramp=GL_T1_HAIR,
        stubble=True,
        eye_core=(255, 224, 130, 255),
        eye_glow=(216, 108, 255, 255),
    )
    # Vivid purple corruption cracks visible right through the transparent Spartan T-visor!
    paint_purple_cracks(px, HEAD_UV["front"], [
        [(2, 9), (4, 10), (5, 12), (4, 14), (3, 15)],
        [(5, 12), (6, 13)],
        [(13, 9), (12, 11), (11, 13), (12, 15)],
        [(12, 11), (14, 10)],
        [(6, 13), (8, 15), (10, 15)],
        [(4, 4), (5, 6), (4, 8)],
    ])
    paint_purple_cracks(px, HEAD_UV["right"], [[(11, 9), (13, 12), (14, 14)]])
    paint_purple_cracks(px, HEAD_UV["left"], [[(3, 9), (2, 12), (1, 14)]])

    # Torso: bare bronze-tanned chest/neck peeking under V-cuirass + crimson arena tunic shorts
    for f, r in BODY_UV.items():
        shade_cloth_rect(px, r, GL_T1_TUNIC)
    # Upper exposed tanned chest & throat
    for f in ("front", "back"):
        r = BODY_UV[f]
        for ry in range(0, 6):
            for rx in range(2, 14):
                _pset(px, r, rx, ry, _sample(SKIN_TAN, 0.25 + 0.08 * ry))
        for ry in range(18, 24):
            for rx in range(16):
                _pset(px, r, rx, ry, _sample(GL_T1_LEATHER, 0.30 + 0.08 * (ry - 18)))
    paint_purple_cracks(px, BODY_UV["front"], [[(5, 0), (6, 2), (8, 3), (9, 5)], [(8, 3), (11, 2)]])

    # RIGHT ARM = FULLY BARE between gladiator_t1 shoulder strap (y=21.8..24) & wrist bracer (y=12..17)!
    for f, r in RARM_UV.items():
        shade_skin_rect(px, r, SKIN_TAN, muscle=True)
    # Prominent branching purple cracks across shoulder, bicep, forearm & knuckles
    paint_purple_cracks(px, RARM_UV["front"], [
        [(2, 2), (4, 6), (3, 10), (5, 13), (4, 16)],
        [(4, 6), (6, 8), (6, 10)],
        [(3, 10), (1, 12)],
        [(2, 19), (4, 21), (6, 22)],
    ])
    paint_purple_cracks(px, RARM_UV["right"], [
        [(3, 1), (4, 5), (2, 9), (5, 13), (3, 17)],
        [(4, 5), (6, 7)],
        [(2, 9), (1, 12)],
        [(4, 19), (5, 22)],
    ])
    paint_purple_cracks(px, RARM_UV["back"], [
        [(5, 3), (3, 7), (4, 11), (2, 15)],
        [(3, 7), (6, 9)],
        [(3, 20), (5, 22)],
    ])
    paint_purple_cracks(px, RARM_UV["left"], [
        [(3, 4), (4, 8), (3, 12)],
    ])

    # LEFT ARM = dark leather sleeve under manica + bare knuckles/hand
    for f, r in LARM_UV.items():
        shade_leather_rect(px, r, GL_T1_LEATHER)
        for ry in range(19, 24):
            for rx in range(8):
                _pset(px, r, rx, ry, _sample(SKIN_TAN, 0.25 + 0.10 * (ry - 19)))
    paint_purple_cracks(px, LARM_UV["front"], [[(2, 20), (4, 21), (6, 23)]])
    paint_purple_cracks(px, LARM_UV["left"], [[(2, 20), (5, 22)]])

    # LEGS = crimson tunic upper, EXPOSED tanned thighs/knees (ry=7..14), leather sandal base
    for lr in (RLEG_UV, LLEG_UV):
        for f, r in lr.items():
            shade_skin_rect(px, r, SKIN_TAN)
            # Upper crimson/leather subligaculum
            for ry in range(0, 6):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(GL_T1_TUNIC, 0.30 + 0.08 * ry))
            # Lower sandal leather wraps
            for ry in range(18, 24):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(GL_T1_LEATHER, 0.32 + 0.08 * (ry - 18)))
    paint_purple_cracks(px, RLEG_UV["front"], [[(2, 6), (3, 9), (5, 11), (4, 15)], [(3, 9), (1, 11)]])
    paint_purple_cracks(px, LLEG_UV["front"], [[(5, 6), (4, 10), (2, 13), (3, 16)], [(4, 10), (6, 12)]])
    paint_purple_cracks(px, RLEG_UV["right"], [[(3, 7), (4, 11), (2, 14)]])
    paint_purple_cracks(px, LLEG_UV["left"], [[(4, 7), (3, 11), (5, 14)]])
    paint_purple_cracks(px, RLEG_UV["back"], [[(4, 7), (3, 11), (5, 14)]])
    paint_purple_cracks(px, LLEG_UV["back"], [[(3, 8), (5, 12), (4, 15)]])

    return im


# ---------------------------------------------------------------------------
# 2. GOBLIN SLAYER (wears goblin_slayer_t1 — barred visor, ash-fur neck, hands!)
# ---------------------------------------------------------------------------
def build_goblin_slayer_skin() -> Image.Image:
    im = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    px = im.load()

    paint_head_base(
        px,
        SKIN_PALE,
        hair_ramp=GS_T1_DARK,
        stubble=False,
        eye_core=(245, 195, 255, 255),
        eye_glow=(178, 72, 245, 255),
    )
    paint_purple_cracks(px, HEAD_UV["front"], [
        [(3, 9), (4, 11), (3, 14)],
        [(4, 11), (6, 12)],
        [(12, 9), (11, 11), (13, 13), (12, 15)],
        [(11, 11), (9, 12)],
        [(7, 13), (8, 15)],
    ])
    paint_purple_cracks(px, HEAD_UV["down"], [[(5, 3), (7, 8), (9, 12)], [(7, 8), (11, 9)]])

    # Undersuit: dark charcoal quilted gambeson + leather belt matching goblin_slayer_t1
    for f, r in BODY_UV.items():
        shade_cloth_rect(px, r, GS_T1_DARK, quilted=True)
    # Exposed neck/throat V-notch visible inside fur collar
    for ry in range(0, 5):
        span = 4 - ry // 2
        for rx in range(8 - span, 8 + span):
            _pset(px, BODY_UV["front"], rx, ry, _sample(SKIN_PALE, 0.25 + 0.12 * ry))
    paint_purple_cracks(px, BODY_UV["front"], [[(6, 0), (7, 2), (8, 4)], [(9, 1), (8, 3)]])
    for ry in range(18, 22):
        for f in ("front", "back", "left", "right"):
            for rx in range(BODY_UV[f][2]):
                _pset(px, BODY_UV[f], rx, ry, _sample(GS_T1_LEATHER, 0.28 + 0.14 * (ry - 18)))

    # Arms: dark quilted undersuit + EXPOSED pale cracked hands/fingers at wrists (ry=19..23)
    for arm_uv, side_f in ((RARM_UV, "right"), (LARM_UV, "left")):
        for f, r in arm_uv.items():
            shade_cloth_rect(px, r, GS_T1_DARK, quilted=True)
            for ry in range(19, 24):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(SKIN_PALE, 0.28 + 0.10 * (ry - 19)))
        paint_purple_cracks(px, arm_uv["front"], [[(2, 19), (4, 21), (3, 23)], [(5, 20), (4, 22)]])
        paint_purple_cracks(px, arm_uv[side_f], [[(2, 20), (4, 21), (6, 23)]])
        paint_purple_cracks(px, arm_uv["back"], [[(3, 19), (5, 22)]])

    # Legs: dark charcoal undersuit + leather straps
    for lr in (RLEG_UV, LLEG_UV):
        for f, r in lr.items():
            shade_cloth_rect(px, r, GS_T1_DARK, quilted=True)
            for ry in (10, 11, 18, 19):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(GS_T1_LEATHER, 0.30 + 0.20 * (ry % 2)))
    return im


# ---------------------------------------------------------------------------
# 3. SHADOW ASSASSIN (wears shadow_assassin_t1 — deep hood, pale ash cracked skin)
# ---------------------------------------------------------------------------
def build_shadow_assassin_skin() -> Image.Image:
    im = Image.new("RGBA", (128, 128), C_TRANSPARENT)
    px = im.load()

    paint_head_base(
        px,
        SKIN_ASH,
        hair_ramp=SA_T1_CLOTH,
        stubble=False,
        eye_core=(245, 210, 255, 255),
        eye_glow=(170, 62, 250, 255),
    )
    # Corrupted violet veins fanning out from both eyes across ash-pale face
    paint_purple_cracks(px, HEAD_UV["front"], [
        [(3, 10), (2, 12), (4, 15)],
        [(3, 10), (5, 11), (6, 14)],
        [(12, 10), (13, 12), (11, 15)],
        [(12, 10), (10, 11), (9, 14)],
        [(5, 5), (7, 7), (9, 5)],
    ])
    paint_purple_cracks(px, HEAD_UV["right"], [[(11, 10), (14, 13)]])
    paint_purple_cracks(px, HEAD_UV["left"], [[(4, 10), (1, 13)]])

    # Undersuit: charcoal stealth cloth + worn espresso leather straps
    for f, r in BODY_UV.items():
        shade_cloth_rect(px, r, SA_T1_CLOTH)
    for ry in range(0, 4):
        for rx in range(5, 11):
            _pset(px, BODY_UV["front"], rx, ry, _sample(SKIN_ASH, 0.30 + 0.14 * ry))
    paint_purple_cracks(px, BODY_UV["front"], [[(6, 0), (8, 2), (7, 3)], [(9, 1), (8, 3)]])
    for ry in range(17, 21):
        for f in ("front", "back", "left", "right"):
            for rx in range(BODY_UV[f][2]):
                _pset(px, BODY_UV[f], rx, ry, _sample(SA_T1_LEATHER, 0.30 + 0.14 * (ry - 17)))

    # Arms: stealth cloth + EXPOSED pale-ash cracked hands/wrists
    for arm_uv, side_f in ((RARM_UV, "right"), (LARM_UV, "left")):
        for f, r in arm_uv.items():
            shade_cloth_rect(px, r, SA_T1_CLOTH)
            for ry in range(19, 24):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(SKIN_ASH, 0.30 + 0.10 * (ry - 19)))
        paint_purple_cracks(px, arm_uv["front"], [[(2, 19), (4, 21), (5, 23)], [(4, 21), (2, 23)]])
        paint_purple_cracks(px, arm_uv[side_f], [[(2, 20), (5, 22)]])
        paint_purple_cracks(px, arm_uv["back"], [[(3, 19), (4, 22)]])

    # Legs: charcoal cloth + dark leather wraps
    for lr in (RLEG_UV, LLEG_UV):
        for f, r in lr.items():
            shade_cloth_rect(px, r, SA_T1_CLOTH)
            for ry in range(14, 24):
                for rx in range(8):
                    _pset(px, r, rx, ry, _sample(SA_T1_LEATHER, 0.35 + 0.05 * (ry - 14)))
    return im


# ---------------------------------------------------------------------------
# Multi-angle orthographic preview (bare skin + wearing real 128x128 T1 armor!)
# ---------------------------------------------------------------------------
def _blit_box(canvas: Image.Image, skin: Image.Image, uv_map: dict, origin, size, view: str, cx: int, cy: int, scale: int):
    """Draws a single axis-aligned box face onto `canvas` for 'front', 'side', or 'back'."""
    ox, oy, oz = origin
    sx, sy, sz = size
    # MC world: +Y up, -Z front, +X entity-left, -X entity-right
    if view == "front":
        fname = "front"
        x0 = int(round(cx + ox * scale))
        y0 = int(round(cy - (oy + sy) * scale))
        pw, ph = max(1, int(round(sx * scale))), max(1, int(round(sy * scale)))
        flip_x = False
    elif view == "back":
        fname = "back"
        x0 = int(round(cx - (ox + sx) * scale))
        y0 = int(round(cy - (oy + sy) * scale))
        pw, ph = max(1, int(round(sx * scale))), max(1, int(round(sy * scale)))
        flip_x = False
    else:  # side (looking from -X entity right, front=-Z on right side)
        fname = "right"
        x0 = int(round(cx + oz * scale))
        y0 = int(round(cy - (oy + sy) * scale))
        pw, ph = max(1, int(round(sz * scale))), max(1, int(round(sy * scale)))
        flip_x = True

    u, v, su, sv = uv_map[fname]
    crop = skin.crop((u, v, u + su, v + sv))
    if flip_x:
        crop = crop.transpose(Image.FLIP_LEFT_RIGHT)
    crop = crop.resize((pw, ph), Image.NEAREST)
    canvas.alpha_composite(crop, (x0, y0))


def _render_composite_view(skin: Image.Image, armor_geo: dict | None, armor_tex: Image.Image | None, view: str, scale: int = 5) -> Image.Image:
    W, H = 140, 210
    cx, cy = W // 2, 185
    im = Image.new("RGBA", (W, H), (26, 28, 34, 255))

    # Draw bare player body cubes using painter's order for current view
    # (MC coords: X=[-8..8], Y=[0..32], Z=[-4..4])
    body_parts = [
        ((-4, 24, -4), (8, 8, 8), HEAD_UV),
        ((-4, 12, -2), (8, 12, 4), BODY_UV),
        ((4, 12, -2), (4, 12, 4), LARM_UV),
        ((0, 0, -2), (4, 12, 4), LLEG_UV),
        ((-4, 0, -2), (4, 12, 4), RLEG_UV),
        ((-8, 12, -2), (4, 12, 4), RARM_UV),
    ]
    for orig, sz, uv in body_parts:
        _blit_box(im, skin, uv, orig, sz, view, cx, cy, scale)

    # Layer actual 128x128 T1 armor cubes on top using exact z-order depth sort
    if armor_geo is not None and armor_tex is not None:
        g0 = armor_geo["minecraft:geometry"][0]
        cubes = []
        for b in g0["bones"]:
            for c in b.get("cubes", []):
                ox, oy, oz = c["origin"]
                sx, sy, sz = c["size"]
                inf = c.get("inflate", 0.0)
                if view == "front":
                    depth = -(oz + sz * 0.5)
                    fname = "north"
                    x0 = int(round(cx + (ox - inf) * scale))
                    pw = max(1, int(round((sx + 2 * inf) * scale)))
                    flip_x = False
                elif view == "back":
                    depth = oz + sz * 0.5
                    fname = "south"
                    x0 = int(round(cx - (ox + sx + inf) * scale))
                    pw = max(1, int(round((sx + 2 * inf) * scale)))
                    flip_x = False
                else:
                    depth = -(ox + sx * 0.5)
                    fname = "east"
                    x0 = int(round(cx + (oz - inf) * scale))
                    pw = max(1, int(round((sz + 2 * inf) * scale)))
                    flip_x = True
                y0 = int(round(cy - (oy + sy + inf) * scale))
                ph = max(1, int(round((sy + 2 * inf) * scale)))
                if fname not in c["uv"]:
                    continue
                u, v = c["uv"][fname]["uv"]
                su, sv = c["uv"][fname]["uv_size"]
                cubes.append((depth, x0, y0, pw, ph, u, v, su, sv, flip_x))
        cubes.sort(key=lambda t: t[0])
        for _, x0, y0, pw, ph, u, v, su, sv, flip_x in cubes:
            crop = armor_tex.crop((int(u), int(v), int(u + su), int(v + sv)))
            if flip_x:
                crop = crop.transpose(Image.FLIP_LEFT_RIGHT)
            crop = crop.resize((pw, ph), Image.NEAREST)
            im.alpha_composite(crop, (x0, y0))
    return im


def check_not_2x_blocky(im: Image.Image, label: str) -> float:
    px = im.load()
    tot = 0
    same = 0
    for y in range(0, 128, 2):
        for x in range(0, 128, 2):
            c0 = px[x, y]
            if c0[3] > 0:
                tot += 1
                if px[x + 1, y] == c0 and px[x, y + 1] == c0 and px[x + 1, y + 1] == c0:
                    same += 1
    ratio = same / max(1, tot)
    assert ratio < 0.75, f"{label}: looks 2x blocky ({ratio:.2%})"
    return ratio


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    specs = [
        ("gladiator", "gladiator", "gladiator_t1", build_gladiator_skin),
        ("goblin_slayer", "goblin_slayer", "goblin_slayer_t1", build_goblin_slayer_skin),
        ("shadow_assassin", "shadow_assassin", "shadow_assassin_t1", build_shadow_assassin_skin),
    ]

    row_h = 240
    sheet_w = 140 * 6 + 40 * 7 + 160
    sheet_h = 44 + row_h * len(specs)
    sheet = Image.new("RGBA", (sheet_w, sheet_h), (18, 20, 25, 255))
    draw = ImageDraw.Draw(sheet)
    draw.text((20, 14), "MINI-BOSS 128x128 SKINS (PURPLE CORRUPTION CRACKS) - BARE SKIN vs WEARING REAL T1 ARMOR", fill=(235, 225, 255, 255))

    for ri, (name, geo_name, tex_name, builder) in enumerate(specs):
        skin = builder()
        assert skin.size == (128, 128) and skin.mode == "RGBA"
        ratio = check_not_2x_blocky(skin, name)
        out_path = OUT_DIR / f"{name}.png"
        skin.save(out_path)
        print(f"OK {out_path.name}: 128x128 RGBA, 2x_blocky=False (identical_2x2={ratio:.1%})")

        armor_geo = json.loads((ARMOR_GEO_DIR / f"{geo_name}.geo.json").read_text(encoding="utf-8"))
        armor_tex = Image.open(ARMOR_TEX_DIR / f"{tex_name}.png").convert("RGBA")

        y = 44 + ri * row_h
        draw.text((20, y + 4), f"{name.upper()} (wears {tex_name})", fill=(210, 190, 255, 255))
        panels = [
            ("BARE FRONT", _render_composite_view(skin, None, None, "front")),
            ("BARE SIDE", _render_composite_view(skin, None, None, "side")),
            ("BARE BACK", _render_composite_view(skin, None, None, "back")),
            ("ARMOR FRONT", _render_composite_view(skin, armor_geo, armor_tex, "front")),
            ("ARMOR SIDE", _render_composite_view(skin, armor_geo, armor_tex, "side")),
            ("ARMOR BACK", _render_composite_view(skin, armor_geo, armor_tex, "back")),
        ]
        x = 20
        for label, pimg in panels:
            sheet.alpha_composite(pimg, (x, y + 20))
            draw.text((x + 36, y + 220), label, fill=(170, 176, 190, 255))
            x += 156

        # Skin atlas thumbnail
        atlas = skin.resize((128, 128), Image.NEAREST)
        sheet.alpha_composite(atlas, (x + 10, y + 52))
        draw.text((x + 32, y + 188), "128x128 SKIN", fill=(170, 176, 190, 255))

    prev_path = ARTIFACTS_DIR / "miniboss_skins_128_preview.png"
    sheet.save(prev_path)
    print(f"Saved preview -> {prev_path}")


if __name__ == "__main__":
    main()
