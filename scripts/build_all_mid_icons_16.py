#!/usr/bin/env python3
"""
Generates 104 crisp, sculpted 16x16 RGBA armor item icons for all 26 starter &
mid-game armor sets in vanilla-Minecraft / Iron's Spellbooks proportions with
flared-shoulder chestplates (clean armpit notch), iconic curved helmets/hoods,
tapered leggings, taller angled boots, and 4-5 stop directional shading.

NO corner tier pips: tier progression (T1 -> T2 -> T3) comes purely from palette
richness, metallic rim contrast, and crisp signature trim.

Overwrites the legacy PNGs in:
  src/main/resources/assets/swampwanderer/textures/item/
and saves a zoomed 4x nearest-neighbor contact sheet (with blight_shroud_t1/t2
at the top as the visual benchmark) to:
  C:/Users/Max/.gemini/antigravity/brain/cb4c24de-d64f-4f3f-9beb-8558773ef328/all_mid_icons_16_preview.png
"""

from __future__ import annotations

import sys
from pathlib import Path
from PIL import Image, ImageDraw

SCRIPTS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPTS_DIR))

from mage_armor_128_lib import ROOT, make_slot_icons_helper, pset
from build_warrior_wayfarer_shadow_128 import (
    SHADOW_PALETTES,
    WF_BRASS,
    WF_GAMBESON,
    WF_IRON,
    WF_LEATHER,
    WF_TROUSERS,
)
from build_warrior_tank_glad_mid_128 import (
    GL_T1_BRONZE,
    GL_T1_CREST,
    GL_T1_IRON,
    GL_T1_LEATHER,
    GL_T1_TUNIC,
    GL_T2_BRONZE,
    GL_T2_CREST,
    GL_T2_LEATHER,
    GL_T2_SILVER,
    GL_T2_TUNIC,
    GL_T3_BRONZE,
    GL_T3_CREST,
    GL_T3_GOLD,
    GL_T3_LEATHER,
    GL_T3_TUNIC,
    GS_T1_FUR,
    GS_T1_HORN,
    GS_T1_LEATHER,
    GS_T1_PLUME,
    GS_T1_STEEL,
    GS_T1_TRIM,
    GS_T1_UNDERSUIT,
    GS_T2_FUR,
    GS_T2_LEATHER,
    GS_T2_PLUME,
    GS_T2_STEEL,
    GS_T2_TRIM,
    GS_T3_BRASS,
    GS_T3_FUR,
    GS_T3_LEATHER,
    GS_T3_PLUME,
    GS_T3_STEEL,
)
from build_mage_apprentice_cryo_mid_128 import (
    AP_BLUE,
    AP_BRASS,
    AP_LEATHER,
    AP_LINEN,
    AP_SLATE,
    CRYO_PALETTES,
)
from build_mage_pyro_electro_mid_128 import ELECTRO_PALETTES, PYRO_PALETTES
from build_mage_alch_healer_mid_128 import HEALER_PALETTES, PLAGUE_PALETTES

ITEM_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\all_mid_icons_16_preview.png"
)

C_FACE = (10, 9, 12, 255)
C_FACE_RIM = (22, 19, 26, 255)
C_SLIT = (9, 10, 14, 255)
C_SOLE = (22, 18, 18, 255)


def stop(ramp, idx: int):
    return ramp[max(0, min(len(ramp) - 1, idx))]


def put_sym(im: Image.Image, x: int, y: int, col):
    pset(im, x, y, col)
    pset(im, 15 - x, y, col)


def put_dir(im: Image.Image, x: int, y: int, ramp, left_idx: int, right_idx: int | None = None):
    """Symmetric placement with top-left directional lighting (left side brighter)."""
    if right_idx is None:
        right_idx = left_idx + 1
    pset(im, x, y, stop(ramp, left_idx))
    pset(im, 15 - x, y, stop(ramp, right_idx))


def _dir_idx(x: int, base: int) -> int:
    """Shifts shade index brighter on viewer-left (x<7) and darker on viewer-right (x>8)."""
    if x <= 4:
        return base
    if x <= 6:
        return base
    if x <= 8:
        return base + 1 if x == 8 else base
    if x <= 11:
        return base + 1
    return base + 2


# ===========================================================================
# SHARED SCULPTED SILHOUETTE HELPERS
# ===========================================================================
def draw_chest_shell(
    im: Image.Image,
    body_ramp,
    sleeve_ramp=None,
    is_robe: bool = False,
    belt_ramp=None,
    belt_y: int = 9,
    buckle_ramp=None,
    neck_depth: int = 2,
    taper_hem: bool = True,
    hem_trim_ramp=None,
    robe_split: bool = False,
):
    """
    Flared-shoulder 16x16 chestplate silhouette (x=1..14, y=2..13):
      - Neck cutout: x=6..9 at y=2, x=7..8 at y=3 (when neck_depth>=2)
      - Shoulders & sleeves: x=2..13 (y=2), x=1..14 (y=3..7), cuff at y=8 (y=8..9 for robes)
      - Armpit notch: x=3 & x=12 strictly transparent at y=8..9 separating sleeves from torso
      - Tapered torso: x=4..11 (y=4..13), flared robe skirt x=3..12 at y=12..13 if is_robe
    """
    sr = sleeve_ramp if sleeve_ramp is not None else body_ramp

    for y in range(2, 14):
        for x in range(1, 15):
            # Neck cutout
            if y == 2 and 6 <= x <= 9:
                continue
            if y == 3 and neck_depth >= 2 and 7 <= x <= 8:
                continue
            # Rounded top shoulder caps
            if y == 2 and x in (1, 14):
                continue

            is_sleeve = x <= 3 or x >= 12
            if y >= 8:
                if is_robe:
                    if y == 8 and x in (3, 12):
                        continue
                    if y == 9 and x in (3, 12):
                        continue
                    if y in (10, 11) and is_sleeve:
                        continue
                    if y >= 12 and x in (1, 2, 13, 14):
                        continue
                    if y >= 12 and robe_split and x in (7, 8) and y == 13:
                        continue
                else:
                    # Armored cuirass: cuff ends cleanly at y=8 with armpit notch at x=3,12
                    if y == 8 and x in (3, 12):
                        continue
                    if y >= 9 and is_sleeve:
                        continue
                    if y == 13 and taper_hem and x in (4, 11):
                        continue

            # Determine base directional shading stop (4-5 stops)
            is_left_side = x < 8
            if y == 8 and is_sleeve:
                # Sleeve cuff
                idx = 1 if is_left_side else 3
                if x in (1, 14):
                    idx += 1
                pset(im, x, y, stop(sr, idx))
            elif y == 9 and is_robe and is_sleeve:
                idx = 2 if is_left_side else 4
                pset(im, x, y, stop(sr, idx))
            elif is_sleeve and y <= 7:
                # Curved pauldron / shoulder sleeve shading
                if y == 2:
                    idx = 0 if x in (3, 4) else (1 if x in (2, 5, 10, 11) else 2)
                elif y == 3:
                    idx = 0 if x in (2, 3) else (1 if x in (1, 12) else 2)
                elif y <= 5:
                    idx = 1 if x in (2, 3) else (2 if x in (1, 12, 13) else 3)
                else:
                    idx = 2 if x in (2, 3) else (3 if x in (1, 12, 13) else 4)
                pset(im, x, y, stop(sr, idx))
            elif y == 12 and is_robe and x in (3, 12):
                # Flared skirt outer edge
                pset(im, x, y, stop(body_ramp, 2 if x == 3 else 4))
            elif y == 13 and is_robe and x in (3, 12):
                pset(im, x, y, stop(body_ramp, 3 if x == 3 else 4))
            else:
                # Cylindrical torso shading + top-left bevel
                dist_edge = min(x - 4, 11 - x)
                if y <= 4:
                    idx = 0 if (x in (5, 6) and y == 3) else (1 if x <= 7 else 2)
                elif y <= 6:
                    idx = 1 if x in (5, 6) else (2 if x in (4, 7, 8, 9) else 3)
                elif y <= 8:
                    idx = 2 if x in (5, 6, 7) else (3 if x in (4, 8, 9, 10) else 4)
                elif y <= 10:
                    idx = 2 if x in (5, 6) else 3
                else:
                    idx = 2 if x in (5, 6) else (3 if x <= 9 else 4)
                # Subtle crease shadow where torso meets sleeves
                if dist_edge == 0 and y in (4, 5, 6, 7):
                    idx += 1
                pset(im, x, y, stop(body_ramp, idx))

    # Waist belt & buckle
    if belt_ramp is not None:
        for x in range(4, 12):
            idx = 1 if x in (4, 5, 6) else (2 if x in (7, 8, 9) else 3)
            pset(im, x, belt_y, stop(belt_ramp, idx))
        if buckle_ramp is not None:
            pset(im, 7, belt_y, stop(buckle_ramp, 0))
            pset(im, 8, belt_y, stop(buckle_ramp, 2))

    # Optional crisp hem border along bottom edge of robe
    if hem_trim_ramp is not None:
        hx0, hx1 = (3, 13) if is_robe else (5, 11)
        for x in range(hx0, hx1):
            if robe_split and x in (7, 8):
                continue
            pset(im, x, 13, stop(hem_trim_ramp, 0 if x in (6, 7, 8, 9) else (1 if x < 8 else 2)))


def draw_legs_shell(
    im: Image.Image,
    leg_ramp,
    belt_ramp,
    buckle_ramp,
    inner_shadow_ramp=None,
):
    """
    Sculpted leggings (x=3..12, y=2..14):
      - Beveled waistband belt (y=2..3, x=3..12) + center buckle (x=7..8)
      - Flared pelvis/thighs (y=4..7: x=3..6 and x=9..12) with center seam shadow
      - Tapered calves (y=8..14: x=3..5 and x=10..12) opening clean transparent gap at x=7..8
    """
    inr = inner_shadow_ramp if inner_shadow_ramp is not None else leg_ramp

    # Waist belt & pelvis (y=2..4)
    for x in range(3, 13):
        b_idx = 0 if x in (4, 5) else (1 if x in (3, 6, 7) else (2 if x <= 10 else 3))
        pset(im, x, 2, stop(belt_ramp, b_idx))
        pset(im, x, 3, stop(belt_ramp, min(b_idx + 1, 4)))
        p_idx = 1 if x in (4, 5, 6) else (2 if x in (3, 7, 8, 9) else 3)
        if x in (7, 8):
            pset(im, x, 4, stop(inr, 3 if x == 7 else 4))
        else:
            pset(im, x, 4, stop(leg_ramp, p_idx))

    # Buckle
    pset(im, 7, 2, stop(buckle_ramp, 0))
    pset(im, 8, 2, stop(buckle_ramp, 1))
    pset(im, 7, 3, stop(buckle_ramp, 1))
    pset(im, 8, 3, stop(buckle_ramp, 3))

    # Thighs (y=5..7) -> 4px each leg (x=3..6, x=9..12); x=7..8 becomes crisp outline crease
    for y in range(5, 8):
        for lx in range(3, 7):
            # Left leg (viewer left): bright ridge at x=4
            idx = 1 if lx == 4 else (2 if lx == 3 else (2 if lx == 5 else 3))
            if y == 5 and lx == 4:
                idx = 0
            pset(im, lx, y, stop(leg_ramp, idx))
            # Right leg (viewer right): bright ridge at x=11, slightly darker
            rx = 15 - lx
            ridx = 1 if rx == 11 else (2 if rx == 10 else (3 if rx == 12 else 4))
            pset(im, rx, y, stop(leg_ramp, ridx))

    # Calves / shins (y=8..14) -> 3px each leg (x=3..5, x=10..12); clean 2px transparent gap at x=7..8
    for y in range(8, 15):
        for lx in range(3, 6):
            idx = 1 if lx == 4 else (2 if lx == 3 else 3)
            if y in (8, 9) and lx == 4:
                idx = 0
            elif y >= 12:
                idx += 1
            pset(im, lx, y, stop(leg_ramp, idx))

            rx = 15 - lx
            ridx = 2 if rx == 11 else (3 if rx == 10 else 4)
            if y in (8, 9) and rx == 11:
                ridx = 1
            elif y >= 12:
                ridx += 1
            pset(im, rx, y, stop(leg_ramp, ridx))


def draw_boots_shell(
    im: Image.Image,
    boot_ramp,
    cuff_ramp=None,
    toe_ramp=None,
    sole_col=None,
):
    """
    Taller sculpted outward-pointing boots (x=1..5 & 10..14, y=5..13):
      - Flared cuff collar (y=5..6, x=2..5 / 10..13)
      - Cylindrical greave/shin shaft (y=7..9, x=3..5 / 10..12)
      - Angled instep (y=10, x=2..5 / 10..13)
      - Rounded toe-cap (y=11..12, x=1..5 / 10..14)
      - Grounded dark sole (y=13, x=1..5 / 10..14)
      - Crisp 2px transparent gap down center (x=7..8)
    """
    cr = cuff_ramp if cuff_ramp is not None else boot_ramp
    tr = toe_ramp if toe_ramp is not None else boot_ramp
    sc = sole_col if sole_col is not None else stop(boot_ramp, 4)

    # Cuff (y=5..6)
    for lx in range(2, 6):
        pset(im, lx, 5, stop(cr, 0 if lx in (2, 3) else (1 if lx == 4 else 2)))
        pset(im, lx, 6, stop(cr, 1 if lx == 3 else (2 if lx == 2 else 3)))
        rx = 15 - lx
        pset(im, rx, 5, stop(cr, 1 if rx in (11, 12) else 2))
        pset(im, rx, 6, stop(cr, 2 if rx in (11, 12) else 3))

    # Greave / shaft (y=7..9)
    for y in range(7, 10):
        for lx in range(3, 6):
            idx = 1 if lx == 4 else (2 if lx == 3 else 3)
            if y == 7 and lx == 4:
                idx = 0
            pset(im, lx, y, stop(boot_ramp, idx))
            rx = 15 - lx
            ridx = 1 if (rx == 11 and y == 7) else (2 if rx == 11 else (3 if rx == 12 else 4))
            pset(im, rx, y, stop(boot_ramp, ridx))

    # Sloped instep (y=10)
    for lx in range(2, 6):
        pset(im, lx, 10, stop(boot_ramp, 0 if lx == 2 else (1 if lx == 3 else (2 if lx == 4 else 3))))
        rx = 15 - lx
        pset(im, rx, 10, stop(boot_ramp, 1 if rx == 12 else (2 if rx == 13 else 3)))

    # Toe-cap (y=11..12)
    for lx in range(1, 6):
        pset(im, lx, 11, stop(tr, 0 if lx in (1, 2) else (1 if lx == 3 else (2 if lx == 4 else 3))))
        pset(im, lx, 12, stop(tr, 1 if lx == 2 else (2 if lx in (1, 3, 4) else 3)))
        rx = 15 - lx
        pset(im, rx, 11, stop(tr, 1 if rx in (12, 13) else (2 if rx in (11, 14) else 3)))
        pset(im, rx, 12, stop(tr, 2 if rx in (12, 13) else (3 if rx in (11, 14) else 4)))

    # Dark sole (y=13)
    for lx in range(1, 6):
        pset(im, lx, 13, sc)
        pset(im, 15 - lx, 13, sc)


def draw_pointed_hood_shell(
    im: Image.Image,
    cloth_ramp,
    trim_ramp=None,
    lining_ramp=None,
    point_top: bool = True,
    flare_wings: bool = False,
    cheek_flare: bool = True,
    mask_ramp=None,
):
    """
    Sculpted pointed/rounded cloth hood (x=2..13, y=1..13) with 3D inner shadow,
    curved face arch (never a flat square!), and flared mantle/collar drape.
    """
    lr = lining_ramp if lining_ramp is not None else cloth_ramp

    for y in range(1, 14):
        for x in range(2, 14):
            # Crown contour
            if y == 1:
                if not point_top or x not in (7, 8):
                    continue
            elif y == 2:
                if point_top and x not in (6, 7, 8, 9):
                    continue
                if not point_top and x not in (5, 6, 7, 8, 9, 10):
                    continue
            elif y == 3:
                if x in (2, 3, 12, 13):
                    continue
            elif y == 4:
                if x in (2, 13):
                    continue
            elif y in (5, 6, 7, 8, 9):
                if not cheek_flare and x in (2, 13):
                    continue
                if y in (5, 6) and x in (2, 13):
                    continue
            elif y in (10, 11):
                pass
            elif y == 12:
                if x in (2, 13):
                    continue
            elif y == 13:
                if x not in (5, 6, 7, 8, 9, 10):
                    continue

            # Face opening: sleek Gothic cowl arch (never a round donut/O oval!)
            in_face = (
                (y == 6 and 6 <= x <= 9)
                or (y == 7 and 5 <= x <= 10)
                or (y == 8 and 5 <= x <= 10)
                or (y == 9 and 5 <= x <= 10)
                or (y == 10 and 5 <= x <= 10)
            )
            if in_face:
                if mask_ramp is not None and y == 10:
                    pset(im, x, y, stop(mask_ramp, 1 if x <= 7 else 2))
                elif y == 6 and x in (6, 9):
                    pset(im, x, y, C_FACE_RIM)
                elif y == 10 and x in (5, 10):
                    pset(im, x, y, C_FACE_RIM)
                else:
                    pset(im, x, y, C_FACE)
                continue

            # Lower scarf/cowl dip
            if y == 11 and 5 <= x <= 10:
                if mask_ramp is not None:
                    pset(im, x, y, stop(mask_ramp, 1 if x in (6, 7) else (2 if x <= 8 else 3)))
                else:
                    pset(im, x, y, stop(lr, 2 if x <= 7 else 3))
                continue
            if y in (12, 13) and 5 <= x <= 10:
                idx = 1 if (y == 12 and x in (6, 7)) else (2 if x <= 8 else 3)
                if y == 13:
                    idx += 1
                pset(im, x, y, stop(lr, idx))
                continue

            # Hood outer 5-stop directional lighting
            is_left = x < 8
            if y <= 3:
                idx = 0 if (x in (6, 7) and y <= 2) else (1 if is_left else 2)
            elif y <= 5:
                idx = 0 if (x in (5, 6) and y == 4) else (1 if is_left else 2)
                if x in (11, 12):
                    idx = 3
            elif y <= 9:
                idx = 1 if x in (3, 4) else (2 if x in (2, 11, 12) else 3)
                if x == 13:
                    idx = 4
            else:
                idx = 2 if is_left else 3
                if x in (2, 13):
                    idx += 1
            pset(im, x, y, stop(cloth_ramp, idx))

    # Optional curved inner arch trim (follows rounded face recess, not a box!)
    if trim_ramp is not None:
        arch = (
            (6, 5, 0), (7, 5, 0), (8, 5, 1), (9, 5, 1),
            (5, 6, 0), (10, 6, 2),
            (4, 7, 0), (11, 7, 2),
            (4, 8, 1), (11, 8, 2),
            (4, 9, 1), (11, 9, 3),
            (5, 10, 2), (10, 10, 3),
        )
        for tx, ty, tidx in arch:
            pset(im, tx, ty, stop(trim_ramp, tidx))

    # Optional high flared collar wings (e.g. Electromancer)
    if flare_wings:
        for wx, wy, idx in (
            (1, 7, 0), (1, 8, 1), (1, 9, 2), (1, 10, 3),
            (2, 8, 1), (2, 9, 2), (2, 10, 3), (2, 11, 4),
            (14, 7, 1), (14, 8, 2), (14, 9, 3), (14, 10, 4),
            (13, 8, 2), (13, 9, 3), (13, 10, 4), (13, 11, 4),
        ):
            pset(im, wx, wy, stop(cloth_ramp, idx))


# ===========================================================================
# 1. WAYFARER WARRIOR (Starter Warrior — 1 set)
# ===========================================================================
def make_wayfarer_warrior_icons():
    def draw_helm(im: Image.Image):
        # Sculpted domed iron cap helm with flared rim, leather chinstrap & nasal strip
        for y in range(2, 13):
            for x in range(2, 14):
                if y == 2 and not (5 <= x <= 10):
                    continue
                if y == 3 and not (4 <= x <= 11):
                    continue
                if y in (4, 5) and x in (2, 13):
                    continue
                if y == 6:
                    # Flared iron rim brow
                    pset(im, x, y, stop(WF_IRON, 0 if x in (3, 4, 5, 6) else (1 if x <= 9 else 2)))
                    continue
                if y >= 7:
                    if x in (2, 13):
                        continue
                    if 5 <= x <= 10 and 7 <= y <= 10:
                        pset(im, x, y, C_FACE if y >= 8 else C_FACE_RIM)
                    elif y == 11 and 4 <= x <= 11:
                        # Leather chin strap
                        pset(im, x, y, stop(WF_LEATHER, 1 if x <= 6 else (2 if x <= 9 else 3)))
                    elif y == 12:
                        if 5 <= x <= 10:
                            pset(im, x, y, stop(WF_LEATHER, 3 if x <= 7 else 4))
                    else:
                        # Leather cheek-guards
                        pset(im, x, y, stop(WF_LEATHER, 1 if (x in (3, 4) and y <= 8) else (2 if x <= 4 else 3)))
                    continue
                # Iron dome with strong top-left directional highlight
                if y == 2:
                    idx = 0 if x in (5, 6, 7) else (1 if x <= 9 else 2)
                elif y == 3:
                    idx = 0 if x in (5, 6) else (1 if x in (4, 7, 8) else 2)
                elif y == 4:
                    idx = 0 if x == 5 else (1 if x in (3, 4, 6, 7) else (2 if x <= 10 else 3))
                else:
                    idx = 1 if x <= 6 else (2 if x <= 10 else 3)
                pset(im, x, y, stop(WF_IRON, idx))
        # Nasal iron strip dropping into dark face recess
        for ny, idx in ((6, 0), (7, 1), (8, 1), (9, 2)):
            pset(im, 7, ny, stop(WF_IRON, idx))
            pset(im, 8, ny, stop(WF_IRON, idx + 1))
        # Rivets on flared rim
        pset(im, 3, 6, WF_BRASS[0])
        pset(im, 12, 6, WF_BRASS[2])
        pset(im, 4, 9, WF_BRASS[1])
        pset(im, 11, 9, WF_BRASS[3])

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            WF_GAMBESON,
            sleeve_ramp=WF_GAMBESON,
            is_robe=False,
            belt_ramp=WF_LEATHER,
            belt_y=9,
            buckle_ramp=WF_BRASS,
            neck_depth=2,
            taper_hem=True,
        )
        # Worn iron pauldrons capping shoulders
        for x, y, idx in (
            (2, 2, 1), (3, 2, 0), (4, 2, 0), (5, 2, 1),
            (1, 3, 2), (2, 3, 0), (3, 3, 1), (4, 3, 2),
            (2, 4, 1), (3, 4, 2),
            (10, 2, 1), (11, 2, 1), (12, 2, 2), (13, 2, 3),
            (11, 3, 2), (12, 3, 2), (13, 3, 3), (14, 3, 4),
            (12, 4, 2), (13, 4, 3),
        ):
            pset(im, x, y, stop(WF_IRON, idx))
        # Quilting diagonal seams on lower tunic
        for y in (5, 6, 7, 11):
            for x in range(5, 11):
                if (x + y) % 3 == 0:
                    pset(im, x, y, stop(WF_GAMBESON, 3 if x <= 7 else 4))
        # Crisp leather baldric sweeping diagonally across chest
        for i, (bx, by) in enumerate(((4, 3), (5, 4), (6, 5), (7, 6), (8, 7), (9, 8), (10, 9))):
            pset(im, bx, by, stop(WF_LEATHER, 1 if i < 4 else 2))
            if bx + 1 <= 11 and by >= 4 and by <= 8:
                pset(im, bx + 1, by, stop(WF_LEATHER, 3))
        # Reinforce brass buckle on top of baldric end
        pset(im, 7, 9, WF_BRASS[0])
        pset(im, 8, 9, WF_BRASS[2])
        # Subtle worn leather cuffs on sleeves
        pset(im, 1, 8, WF_LEATHER[2])
        pset(im, 2, 8, WF_LEATHER[1])
        pset(im, 13, 8, WF_LEATHER[2])
        pset(im, 14, 8, WF_LEATHER[3])

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, WF_TROUSERS, WF_LEATHER, WF_BRASS, WF_GAMBESON)
        # Quilted gambeson hip skirts (tassets) over upper thighs
        for lx in range(3, 7):
            pset(im, lx, 4, stop(WF_GAMBESON, 1 if lx <= 4 else 2))
            pset(im, lx, 5, stop(WF_GAMBESON, 2 if lx <= 5 else 3))
            rx = 15 - lx
            pset(im, rx, 4, stop(WF_GAMBESON, 2 if rx <= 11 else 3))
            pset(im, rx, 5, stop(WF_GAMBESON, 3 if rx <= 11 else 4))
        # Leather knee-pads + strap
        for lx in range(3, 6):
            pset(im, lx, 8, stop(WF_LEATHER, 1 if lx == 4 else 2))
            pset(im, lx, 9, stop(WF_LEATHER, 2 if lx == 4 else 3))
            rx = 15 - lx
            pset(im, rx, 8, stop(WF_LEATHER, 2 if rx == 11 else 3))
            pset(im, rx, 9, stop(WF_LEATHER, 3))

    def draw_boots(im: Image.Image):
        draw_boots_shell(im, WF_LEATHER, cuff_ramp=WF_LEATHER, toe_ramp=WF_IRON, sole_col=C_SOLE)
        # Cuff strap + brass rivet
        put_dir(im, 3, 6, WF_LEATHER, 2, 3)
        pset(im, 4, 8, WF_BRASS[1])
        pset(im, 11, 8, WF_BRASS[3])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "wayfarer_warrior")


# ===========================================================================
# 2. SHADOW ASSASSIN T1/T2/T3 (Mid-game Assassin — 3 sets)
# ===========================================================================
def make_shadow_assassin_icons(tier: int):
    pal = SHADOW_PALETTES[tier]
    cloth = pal["cloth"]
    lining = pal["lining"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]
    blade = pal["knife_blade"]
    hilt = pal["knife_hilt"]

    def draw_helm(im: Image.Image):
        draw_pointed_hood_shell(
            im,
            cloth_ramp=cloth,
            trim_ramp=None,
            lining_ramp=lining if tier >= 2 else cloth,
            point_top=True,
            flare_wings=False,
            cheek_flare=True,
            mask_ramp=cloth,
        )
        # Deep inner shadow + sleek T2 silver / T3 amethyst curved arch accent
        if tier >= 2:
            for tx, ty, col in (
                (6, 5, trim_hi), (7, 5, trim_hi), (8, 5, trim_mid), (9, 5, trim_mid),
                (5, 6, trim_hi), (10, 6, trim_mid),
                (4, 7, trim_mid), (11, 7, trim_mid),
                (4, 8, trim_mid), (11, 8, lining[2]),
            ):
                pset(im, tx, ty, col)
        if tier == 3:
            pset(im, 7, 4, trim_hi)
            pset(im, 6, 10, lining[1])
            pset(im, 9, 10, lining[2])
            pset(im, 4, 9, lining[1])
            pset(im, 11, 9, lining[2])
        # Sharpen lower cowl mask up cleanly at corners so opening reads like a sleek assassin slit
        pset(im, 5, 9, stop(cloth, 1))
        pset(im, 10, 9, stop(cloth, 2))
        pset(im, 5, 10, stop(cloth, 2))
        pset(im, 10, 10, stop(cloth, 3))
        pset(im, 6, 6, stop(cloth, 2))
        pset(im, 9, 6, stop(cloth, 3))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            leather,
            sleeve_ramp=cloth,
            is_robe=False,
            belt_ramp=leather,
            belt_y=9,
            buckle_ramp=(trim_hi, trim_hi, trim_mid, trim_mid, leather[4]) if tier >= 2 else metal,
            neck_depth=2,
            taper_hem=True,
        )
        # Asymmetric draped shawl across upper chest
        for sx, sy in (
            (5, 3), (6, 3), (9, 3), (10, 3), (11, 3),
            (4, 4), (5, 4), (6, 4), (7, 4), (8, 4), (9, 4), (10, 4), (11, 4),
            (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (11, 5),
            (7, 6), (8, 6), (9, 6), (10, 6),
            (8, 7), (9, 7), (10, 7),
        ):
            pset(im, sx, sy, stop(cloth, 1 if sy <= 4 else (2 if sx <= 8 else 3)))
        # Connected shawl hem (T2 silver / T3 amethyst)
        if tier >= 2:
            hem = trim_mid if tier == 2 else lining[1]
            for tx, ty in ((5, 4), (6, 5), (7, 6), (8, 7), (9, 7), (10, 7)):
                pset(im, tx, ty, hem)
        # Viewer-left asymmetric steel pauldron (character's right shoulder)
        for px, py, idx in (
            (2, 2, 1), (3, 2, 0), (4, 2, 0), (5, 2, 1),
            (1, 3, 2), (2, 3, 0), (3, 3, 1), (4, 3, 2), (5, 3, 2),
            (1, 4, 3), (2, 4, 1), (3, 4, 2), (4, 4, 3),
            (2, 5, 2), (3, 5, 3),
        ):
            pset(im, px, py, stop(metal, idx))
        if tier == 3:
            pset(im, 3, 2, trim_hi)
            pset(im, 2, 3, trim_hi)
            pset(im, 3, 4, lining[1])
            pset(im, 12, 3, lining[1])
            # Twin hip dagger sheaths tucked neatly at outer waist edges
            pset(im, 4, 10, hilt)
            pset(im, 4, 11, blade)
            pset(im, 4, 12, metal[3])
            pset(im, 11, 10, hilt)
            pset(im, 11, 11, blade)
            pset(im, 11, 12, metal[3])
        # Sleek wrist wraps
        for wx, wy in ((1, 8), (2, 8), (13, 8), (14, 8)):
            pset(im, wx, wy, trim_mid if (tier >= 2 and wx in (2, 13)) else metal[2])

    def draw_legs(im: Image.Image):
        draw_legs_shell(
            im,
            cloth,
            leather,
            (trim_hi, trim_hi, trim_mid, trim_mid, leather[4]) if tier >= 2 else metal,
            lining if tier >= 2 else cloth,
        )
        # Diagonal thigh straps & kneepads
        for lx in range(3, 6):
            pset(im, lx, 8, stop(metal, 1 if lx == 4 else 2))
            pset(im, 15 - lx, 8, stop(metal, 2 if lx == 4 else 3))
        if tier >= 2:
            pset(im, 4, 8, trim_hi)
            pset(im, 11, 8, trim_mid)
            put_dir(im, 3, 12, lining, 1, 2)
        if tier == 3:
            pset(im, 4, 6, trim_hi)
            pset(im, 11, 6, trim_mid)
            put_dir(im, 4, 13, lining, 0, 1)

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            cloth,
            cuff_ramp=lining if tier == 3 else (metal if tier == 2 else cloth),
            toe_ramp=metal,
            sole_col=C_SOLE,
        )
        if tier >= 2:
            pset(im, 3, 5, trim_hi)
            pset(im, 12, 5, trim_mid)
        if tier == 3:
            pset(im, 4, 8, lining[1])
            pset(im, 11, 8, lining[2])

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"shadow_assassin_t{tier}")


# ===========================================================================
# 3. GOBLIN SLAYER T1/T2/T3 (Tank Mid — 3 sets)
# ===========================================================================
GS_TIERS = {
    1: (GS_T1_STEEL, GS_T1_FUR, GS_T1_LEATHER, GS_T1_PLUME, GS_T1_TRIM, GS_T1_UNDERSUIT),
    2: (GS_T2_STEEL, GS_T2_FUR, GS_T2_LEATHER, GS_T2_PLUME, GS_T2_TRIM, GS_T1_UNDERSUIT),
    3: (GS_T3_STEEL, GS_T3_FUR, GS_T3_LEATHER, GS_T3_PLUME, GS_T3_BRASS, GS_T1_UNDERSUIT),
}


def make_goblin_slayer_icons(tier: int):
    steel, fur, leather, plume, trim, under = GS_TIERS[tier]

    def draw_helm(im: Image.Image):
        # Sweeping full curved crimson plume crest (y=1..3)
        for px, py, idx in (
            (5, 1, 1), (6, 1, 0), (7, 1, 0), (8, 1, 0), (9, 1, 1), (10, 1, 2), (11, 1, 3),
            (4, 2, 2), (5, 2, 1), (6, 2, 0), (7, 2, 1), (8, 2, 1), (9, 2, 2), (10, 2, 2), (11, 2, 3), (12, 2, 3),
            (6, 3, 2), (7, 3, 1), (8, 3, 2), (9, 3, 3),
        ):
            pset(im, px, py, stop(plume, idx))
        # Sculpted barred-visor basinet dome (y=3..13)
        for y in range(3, 14):
            for x in range(3, 13):
                if y == 3 and not (5 <= x <= 10):
                    continue
                if y == 4 and not (4 <= x <= 11):
                    continue
                if y == 12 and not (4 <= x <= 11):
                    continue
                if y == 13 and not (5 <= x <= 10):
                    continue
                if 7 <= y <= 10 and 4 <= x <= 11:
                    # Barred visor slit with vertical steel bars + central nasal bar
                    if x in (5, 10):
                        pset(im, x, y, stop(steel, 1 if x == 5 else 2))
                    elif x in (7, 8):
                        r = trim if (tier == 3 and y == 7) else steel
                        pset(im, x, y, stop(r, 0 if x == 7 else 2))
                    else:
                        pset(im, x, y, C_SLIT)
                    continue
                if y == 6:
                    # Overhanging brow ridge
                    r = trim if tier == 3 else steel
                    pset(im, x, y, stop(r, 0 if x <= 6 else (1 if x <= 9 else 2)))
                elif y == 11:
                    r = trim if (tier == 3 and 5 <= x <= 10) else steel
                    pset(im, x, y, stop(r, 2 if x <= 7 else 3))
                elif y >= 12:
                    pset(im, x, y, stop(steel, 3 if x <= 7 else 4))
                elif y == 4:
                    pset(im, x, y, stop(steel, 0 if x <= 7 else (1 if x <= 9 else 2)))
                elif y == 5:
                    pset(im, x, y, stop(steel, 0 if x in (4, 5) else (1 if x <= 8 else (2 if x <= 10 else 3))))
                else:
                    pset(im, x, y, stop(steel, 1 if x == 3 else 3))
        # Iconic twin bone horn-bolts jutting from temples
        for hx, hy, idx in (
            (2, 5, 0), (1, 5, 1), (2, 6, 2),
            (13, 5, 1), (14, 5, 2), (13, 6, 3),
        ):
            pset(im, hx, hy, stop(GS_T1_HORN, idx))
        if tier >= 2:
            pset(im, 7, 3, stop(trim, 0))
            pset(im, 8, 3, stop(trim, 2))
            pset(im, 3, 6, stop(trim, 0))
            pset(im, 12, 6, stop(trim, 2))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            steel,
            sleeve_ramp=steel,
            is_robe=False,
            belt_ramp=leather,
            belt_y=9,
            buckle_ramp=trim if tier >= 2 else steel,
            neck_depth=2,
            taper_hem=True,
        )
        # Sculpted fluffy ash-fur shoulder mantle collar
        for x, y, idx in (
            (2, 2, 0), (3, 2, 0), (4, 2, 1), (5, 2, 0), (10, 2, 1), (11, 2, 1), (12, 2, 2), (13, 2, 2),
            (2, 3, 1), (3, 3, 0), (4, 3, 1), (5, 3, 2), (6, 3, 1), (9, 3, 2), (10, 3, 1), (11, 3, 2), (12, 3, 3), (13, 3, 3),
            (3, 4, 2), (4, 4, 1), (5, 4, 2), (6, 4, 3), (9, 4, 3), (10, 4, 2), (11, 4, 2), (12, 4, 3),
            (5, 5, 2), (10, 5, 3),
        ):
            pset(im, x, y, stop(fur, idx))
        # Central forged cuirass ridge
        for y in range(4, 9):
            pset(im, 7, y, stop(steel, 0))
            pset(im, 8, y, stop(steel, 2))
        # X-shaped leather chest straps anchoring belt
        for sx, sy, idx in ((5, 7, 1), (6, 8, 1), (9, 8, 2), (10, 7, 2), (6, 10, 2), (9, 10, 3)):
            pset(im, sx, sy, stop(leather, idx))
        # Tier metallic rim highlights
        if tier == 3:
            for x, y in ((4, 6), (4, 7), (11, 6), (11, 7), (5, 11), (10, 11), (6, 12), (9, 12)):
                pset(im, x, y, stop(trim, 0 if x < 8 else 2))
            pset(im, 1, 8, stop(trim, 1))
            pset(im, 14, 8, stop(trim, 3))
        elif tier == 2:
            pset(im, 4, 6, stop(trim, 0))
            pset(im, 11, 6, stop(trim, 2))
            pset(im, 5, 12, stop(trim, 1))
            pset(im, 10, 12, stop(trim, 2))

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, steel, leather, trim if tier >= 2 else steel, under)
        # Heavy forged kneepads + T3 brass trim
        for lx in range(3, 6):
            r = trim if (tier == 3 and lx == 4) else steel
            pset(im, lx, 8, stop(r, 0 if lx == 4 else 1))
            pset(im, lx, 9, stop(steel, 2))
            rx = 15 - lx
            pset(im, rx, 8, stop(r, 1 if rx == 11 else 2))
            pset(im, rx, 9, stop(steel, 3))
        if tier >= 2:
            put_dir(im, 4, 13, trim, 0, 2)

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            steel,
            cuff_ramp=trim if tier == 3 else steel,
            toe_ramp=steel,
            sole_col=C_SOLE,
        )
        # Leather ankle strap
        for lx in range(3, 6):
            pset(im, lx, 8, stop(leather, 1 if lx == 4 else 2))
            pset(im, 15 - lx, 8, stop(leather, 2 if lx == 4 else 3))
        if tier == 3:
            put_dir(im, 2, 11, trim, 0, 2)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"goblin_slayer_t{tier}")


# ===========================================================================
# 4. GLADIATOR T1/T2/T3 (Berserker Mid — 3 sets)
# ===========================================================================
GL_TIERS = {
    1: (GL_T1_BRONZE, GL_T1_CREST, GL_T1_LEATHER, GL_T1_TUNIC, GL_T1_IRON),
    2: (GL_T2_BRONZE, GL_T2_CREST, GL_T2_LEATHER, GL_T2_TUNIC, GL_T2_SILVER),
    3: (GL_T3_BRONZE, GL_T3_CREST, GL_T3_LEATHER, GL_T3_TUNIC, GL_T3_GOLD),
}


def make_gladiator_icons(tier: int):
    bronze, crest, leather, tunic, trim = GL_TIERS[tier]

    def draw_helm(im: Image.Image):
        # Tall curved Spartan horsehair crest (y=1..3); T3 dual-tone crimson + gold!
        for x in range(4, 12):
            if x in (4, 11):
                col1 = stop(trim, 0 if x == 4 else 1) if tier == 3 else stop(crest, 1 if x == 4 else 2)
                pset(im, x, 2, col1)
            else:
                if tier == 3 and x in (5, 10):
                    pset(im, x, 1, stop(trim, 0 if x == 5 else 1))
                    pset(im, x, 2, stop(trim, 1 if x == 5 else 2))
                else:
                    pset(im, x, 1, stop(crest, 0 if x <= 7 else 1))
                    pset(im, x, 2, stop(crest, 1 if x <= 7 else 2))
        for x in range(6, 10):
            pset(im, x, 3, stop(trim if tier >= 2 else bronze, 0 if x <= 7 else 2))
        # Corinthian sculpted bronze helm with flared cheek-guards & deep T-visor
        for y in range(4, 14):
            for x in range(2, 14):
                if y == 4 and not (5 <= x <= 10):
                    continue
                if y == 5 and not (4 <= x <= 11):
                    continue
                if y == 6 and not (3 <= x <= 12):
                    continue
                if y == 7 and x in (2, 13):
                    continue
                if y in (8, 9, 10) and x in (2, 13):
                    if y == 8:
                        continue
                if y == 11 and x in (2, 13):
                    pass
                if y == 12 and x in (2, 13):
                    continue
                if y == 13 and x not in (4, 5, 10, 11):
                    continue
                # Deep T-visor slit
                if y == 7 and 5 <= x <= 10:
                    pset(im, x, y, C_SLIT)
                    continue
                if 8 <= y <= 12 and x in (7, 8):
                    pset(im, x, y, C_SLIT)
                    continue
                # Subtle cheek gap notch at y=12..13 center
                if y == 12 and x in (6, 9):
                    pset(im, x, y, stop(bronze, 3))
                    continue
                # Gold brow band on T3
                if y == 6 and tier == 3 and 4 <= x <= 11:
                    pset(im, x, y, stop(trim, 0 if x <= 7 else (1 if x <= 9 else 2)))
                    continue
                # 4-5 stop directional bronze shading
                if y == 4:
                    idx = 0 if x <= 7 else 1
                elif y == 5:
                    idx = 0 if x in (5, 6) else (1 if x <= 9 else 2)
                elif y == 6:
                    idx = 0 if x in (4, 5) else (1 if x <= 8 else (2 if x <= 10 else 3))
                elif y <= 9:
                    idx = 1 if x <= 5 else (2 if x in (6, 9, 10) else 3)
                else:
                    idx = 2 if x <= 6 else (3 if x <= 11 else 4)
                pset(im, x, y, stop(bronze, idx))
        if tier >= 2:
            pset(im, 4, 9, stop(trim, 0))
            pset(im, 11, 9, stop(trim, 2))
            pset(im, 7, 6, stop(trim, 0))
            pset(im, 8, 6, stop(trim, 1))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            bronze,
            sleeve_ramp=leather,
            is_robe=False,
            belt_ramp=trim if tier == 3 else leather,
            belt_y=9,
            buckle_ramp=trim,
            neck_depth=2,
            taper_hem=True,
        )
        # Sculpted bronze muscle cuirass pecs & ab line
        for px, py, idx in (
            (5, 5, 0), (6, 5, 0), (9, 5, 1), (10, 5, 2),
            (5, 6, 1), (6, 6, 2), (9, 6, 2), (10, 6, 3),
            (7, 7, 3), (8, 7, 4),
            (7, 8, 2), (8, 8, 3),
        ):
            pset(im, px, py, stop(bronze, idx))
        # Crimson arena tunic skirt below belt
        for y in (10, 11, 12):
            for x in range(4, 12):
                if y == 12 and x in (4, 11):
                    pset(im, x, y, stop(bronze, 2 if x == 4 else 3))
                else:
                    pset(im, x, y, stop(tunic, 0 if (x in (5, 6) and y == 10) else (1 if x <= 7 else (2 if x <= 9 else 3))))
        # Prominent viewer-right bronze galerus pauldron (arena shoulder guard)
        for gx, gy, idx in (
            (10, 2, 0), (11, 2, 0), (12, 2, 1), (13, 2, 2),
            (11, 3, 0), (12, 3, 1), (13, 3, 2), (14, 3, 3),
            (11, 4, 1), (12, 4, 1), (13, 4, 2), (14, 4, 3),
            (12, 5, 2), (13, 5, 3),
        ):
            pset(im, gx, gy, stop(bronze, idx))
        if tier == 3:
            pset(im, 10, 2, stop(trim, 0))
            pset(im, 11, 2, stop(trim, 0))
            pset(im, 12, 2, stop(trim, 1))
            pset(im, 4, 2, stop(trim, 0))
            pset(im, 5, 2, stop(trim, 1))
        # Diagonal leather strap anchoring galerus
        for sx, sy in ((5, 3), (6, 4), (7, 5), (8, 6), (9, 7), (10, 8)):
            pset(im, sx, sy, stop(leather, 1 if sy <= 5 else 2))

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, bronze, leather, trim, tunic)
        # Layered crimson/leather pteruges skirt over thighs
        for y in (4, 5, 6, 7):
            for x in range(3, 13):
                if y >= 5 and x in (7, 8):
                    continue
                if x in (4, 11):
                    pset(im, x, y, stop(tunic, 0 if (x == 4 and y <= 5) else (1 if x == 4 else 2)))
                else:
                    r = trim if (tier == 3 and y == 7) else leather
                    pset(im, x, y, stop(r, 1 if x < 8 else 3))

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            bronze,
            cuff_ramp=trim if tier == 3 else bronze,
            toe_ramp=bronze,
            sole_col=C_SOLE,
        )
        # Gladiator shin straps
        for y in (7, 9):
            put_dir(im, 3, y, leather, 1, 2)
            put_dir(im, 4, y, leather, 2, 3)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"gladiator_t{tier}")


# ===========================================================================
# 5. APPRENTICE MAGE (Starter Mage — 1 set)
# ===========================================================================
def make_apprentice_mage_icons():
    def draw_helm(im: Image.Image):
        # Sculpted crooked pointed slate-blue wizard hat with curved wide brim
        for hx, hy, idx in (
            (10, 1, 0), (11, 1, 2),
            (8, 2, 0), (9, 2, 1), (10, 2, 2), (11, 2, 3),
            (6, 3, 0), (7, 3, 1), (8, 3, 2), (9, 3, 3),
            (5, 4, 0), (6, 4, 1), (7, 4, 2), (8, 4, 2), (9, 4, 3),
            (5, 5, 0), (6, 5, 1), (7, 5, 2), (8, 5, 3), (9, 5, 3), (10, 5, 4),
            (4, 6, 0), (5, 6, 1), (6, 6, 2), (7, 6, 2), (8, 6, 3), (9, 6, 3), (10, 6, 4), (11, 6, 4),
            (4, 7, 1), (5, 7, 2), (6, 7, 2), (7, 7, 3), (8, 7, 3), (9, 7, 4), (10, 7, 4), (11, 7, 4),
        ):
            pset(im, hx, hy, stop(AP_BLUE, idx))
        # Leather hatband + gleaming brass buckle
        for x in range(4, 12):
            pset(im, x, 8, stop(AP_LEATHER, 1 if x <= 6 else (2 if x <= 9 else 3)))
        pset(im, 7, 8, AP_BRASS[0])
        pset(im, 8, 8, AP_BRASS[2])
        # Wide sweeping curved brim (x=1..14)
        for x in range(1, 15):
            if x in (1, 14):
                pset(im, x, 9, stop(AP_BLUE, 1 if x == 1 else 3))
            else:
                pset(im, x, 9, stop(AP_BLUE, 0 if x <= 4 else (1 if x <= 7 else (2 if x <= 10 else 3))))
                pset(im, x, 10, stop(AP_BLUE, 1 if x <= 4 else (2 if x <= 8 else (3 if x <= 11 else 4))))
        for x in range(4, 12):
            pset(im, x, 11, stop(AP_SLATE, 3 if x <= 7 else 4))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            AP_BLUE,
            sleeve_ramp=AP_BLUE,
            is_robe=True,
            belt_ramp=AP_LEATHER,
            belt_y=9,
            buckle_ramp=AP_BRASS,
            neck_depth=2,
            hem_trim_ramp=AP_SLATE,
            robe_split=True,
        )
        # Linen inner collar lining peeking out at V-neck
        for x, y, idx in ((6, 3, 0), (9, 3, 1), (7, 4, 1), (8, 4, 2)):
            pset(im, x, y, stop(AP_LINEN, idx))
        # Center robe lapel seam
        for y in range(5, 9):
            pset(im, 7, y, AP_SLATE[1])
            pset(im, 8, y, AP_SLATE[3])
        # Small leather pouch on right hip
        pset(im, 10, 10, AP_BRASS[0])
        pset(im, 11, 10, AP_LEATHER[1])
        pset(im, 10, 11, AP_LEATHER[2])
        pset(im, 11, 11, AP_LEATHER[3])

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, AP_BLUE, AP_LEATHER, AP_BRASS, AP_SLATE)
        # Crisp linen inner stripe peeking down skirt legs
        for y in range(5, 13):
            pset(im, 5, y, stop(AP_LINEN, 1 if y <= 8 else 2))
            pset(im, 10, y, stop(AP_LINEN, 2 if y <= 8 else 3))

    def draw_boots(im: Image.Image):
        draw_boots_shell(im, AP_LEATHER, cuff_ramp=AP_LEATHER, toe_ramp=AP_LEATHER, sole_col=C_SOLE)
        # Rolled lighter cuff highlight
        put_dir(im, 2, 5, AP_LEATHER, 0, 1)
        put_dir(im, 3, 5, AP_LEATHER, 0, 1)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "apprentice_mage")


# ===========================================================================
# 6. CRYOMANCER T1/T2/T3 (Mid-game Ice Mage — 3 sets)
# ===========================================================================
def make_cryomancer_icons(tier: int):
    pal = CRYO_PALETTES[tier]
    cloth = pal["cloth"]
    mantle = pal["mantle"]
    fur = pal["fur"]
    leather = pal["leather"]
    metal = pal["metal"]
    trim_hi = pal["trim_hi"]
    trim_mid = pal["trim_mid"]

    def draw_helm(im: Image.Image):
        # Sculpted sloped winter hood with thick scalloped fur rim (NO oval donut ring!)
        draw_pointed_hood_shell(
            im,
            cloth_ramp=cloth,
            trim_ramp=None,
            lining_ramp=mantle,
            point_top=True,
            flare_wings=False,
            cheek_flare=True,
        )
        # Re-open slightly wider sloped brow & scalloped fur fringe parting cleanly at throat
        fur_pts = (
            # Top arched fur brow (tucked slightly down into hood peak)
            (5, 5, 0), (6, 5, 0), (7, 5, 1), (8, 5, 0), (9, 5, 1), (10, 5, 2),
            (6, 4, 0), (7, 4, 0), (8, 4, 1), (9, 4, 1),
            # Fluffy outward-flared cheek tufts (asymmetric texture stops)
            (3, 6, 0), (4, 6, 0), (5, 6, 2), (10, 6, 2), (11, 6, 1), (12, 6, 2),
            (2, 7, 1), (3, 7, 0), (4, 7, 1), (11, 7, 1), (12, 7, 2), (13, 7, 3),
            (2, 8, 1), (3, 8, 1), (4, 8, 0), (11, 8, 2), (12, 8, 2), (13, 8, 3),
            (3, 9, 0), (4, 9, 1), (11, 9, 2), (12, 9, 3),
            # Lower mantle fur tufts framing open throat scarf
            (3, 10, 1), (4, 10, 0), (5, 10, 2), (10, 10, 2), (11, 10, 2), (12, 10, 3),
            (4, 11, 1), (5, 11, 2), (10, 11, 2), (11, 11, 3),
        )
        for fx, fy, idx in fur_pts:
            pset(im, fx, fy, stop(fur, idx))
        # Dark recessed collar V at throat so fur reads as an open winter hood
        pset(im, 6, 11, stop(mantle, 2))
        pset(im, 7, 11, stop(mantle, 3))
        pset(im, 8, 11, stop(mantle, 3))
        pset(im, 9, 11, stop(mantle, 4))
        pset(im, 7, 12, trim_hi if tier >= 2 else trim_mid)
        pset(im, 8, 12, trim_mid)
        if tier >= 2:
            pset(im, 7, 3, stop(metal, 0))
            pset(im, 8, 3, stop(metal, 1))
        if tier == 3:
            pset(im, 5, 6, trim_hi)
            pset(im, 10, 6, trim_mid)
            put_dir(im, 4, 12, metal, 0, 2)

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            cloth,
            sleeve_ramp=mantle,
            is_robe=True,
            belt_ramp=leather,
            belt_y=9,
            buckle_ramp=metal,
            neck_depth=2,
            hem_trim_ramp=(trim_hi, trim_hi, trim_mid, trim_mid) if tier >= 2 else None,
            robe_split=True,
        )
        # Fluffy scalloped fur mantle collar across shoulders
        for x, y, idx in (
            (2, 2, 0), (3, 2, 0), (4, 2, 1), (5, 2, 0), (10, 2, 0), (11, 2, 1), (12, 2, 1), (13, 2, 2),
            (2, 3, 1), (3, 3, 0), (4, 3, 1), (5, 3, 0), (6, 3, 1), (9, 3, 1), (10, 3, 2), (11, 3, 1), (12, 3, 2), (13, 3, 3),
            (3, 4, 2), (4, 4, 1), (5, 4, 2), (6, 4, 1), (9, 4, 2), (10, 4, 1), (11, 4, 2), (12, 4, 3),
        ):
            pset(im, x, y, stop(fur, idx))
        # Fluffy fur cuffs on draped sleeves
        for wx, wy, idx in ((1, 8, 0), (2, 8, 1), (1, 9, 1), (2, 9, 2), (13, 8, 1), (14, 8, 2), (13, 9, 2), (14, 9, 3)):
            pset(im, wx, wy, stop(fur, idx))
        # Crisp center frost vertical sash
        for y in range(5, 13):
            if y == 9:
                continue
            pset(im, 7, y, trim_hi if tier >= 2 else trim_mid)
            pset(im, 8, y, trim_mid)

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, cloth, leather, metal, mantle)
        for y in range(5, 13):
            pset(im, 5, y, trim_hi if tier == 3 else trim_mid)
            pset(im, 10, y, trim_mid)
        # Fur-trimmed lower cuffs
        for lx in range(3, 6):
            pset(im, lx, 14, stop(fur, 0 if lx % 2 == 1 else 1))
            pset(im, 15 - lx, 14, stop(fur, 1 if lx % 2 == 1 else 2))

    def draw_boots(im: Image.Image):
        draw_boots_shell(im, cloth, cuff_ramp=fur, toe_ramp=metal, sole_col=C_SOLE)
        if tier == 3:
            put_dir(im, 2, 11, (trim_hi, trim_hi, trim_mid, trim_mid), 0, 2)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"cryomancer_t{tier}")


# ===========================================================================
# 7. PYROMANCER T1/T2/T3 (Mid-game Fire Mage — 3 sets)
# ===========================================================================
def make_pyromancer_icons(tier: int):
    pal = PYRO_PALETTES[tier]
    robe = pal["robe"]
    charc = pal["charcoal"]
    leather = pal["leather"]
    trim = pal["trim"]
    bmetal = pal["boot_metal"]
    accent = pal["accent"]

    def draw_helm(im: Image.Image):
        draw_pointed_hood_shell(
            im,
            cloth_ramp=robe,
            trim_ramp=trim if tier >= 2 else charc,
            lining_ramp=charc,
            point_top=True,
            flare_wings=False,
            cheek_flare=True,
        )
        # Flared dark charcoal shoulder mantle corners
        for wx, wy, idx in ((2, 11, 1), (3, 12, 2), (13, 11, 2), (12, 12, 3)):
            pset(im, wx, wy, stop(charc, idx))
        if tier >= 2:
            pset(im, 7, 4, stop(trim, 0))
            pset(im, 8, 4, accent if tier == 3 else stop(trim, 1))
        if tier == 3:
            pset(im, 6, 5, stop(trim, 0))
            pset(im, 9, 5, stop(trim, 0))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            robe,
            sleeve_ramp=charc,
            is_robe=True,
            belt_ramp=leather,
            belt_y=9,
            buckle_ramp=trim,
            neck_depth=2,
            hem_trim_ramp=trim if tier >= 2 else charc,
            robe_split=True,
        )
        # Angled charcoal capelet over upper shoulders & chest
        for cx, cy in (
            (2, 2), (3, 2), (4, 2), (5, 2), (10, 2), (11, 2), (12, 2), (13, 2),
            (1, 3), (2, 3), (3, 3), (4, 3), (5, 3), (6, 3), (9, 3), (10, 3), (11, 3), (12, 3), (13, 3), (14, 3),
            (2, 4), (3, 4), (4, 4), (5, 4), (10, 4), (11, 4), (12, 4), (13, 4),
            (4, 5), (5, 5), (10, 5), (11, 5),
        ):
            pset(im, cx, cy, stop(charc, 0 if (cy == 2 and cx <= 5) else (1 if cx <= 7 else (2 if cx <= 11 else 3))))
        # Gold/bronze trim edging capelet
        tr = trim if tier >= 2 else robe
        for tx, ty in ((4, 5), (5, 5), (6, 4), (9, 4), (10, 5), (11, 5)):
            pset(im, tx, ty, stop(tr, 0 if tx <= 6 else 2))
        # Glowing vertical center stole strip
        for y in range(5, 13):
            if y == 9:
                continue
            pset(im, 7, y, accent if (tier == 3 and y >= 11) else stop(tr, 0))
            pset(im, 8, y, stop(tr, 2))
        if tier == 3:
            put_dir(im, 1, 8, trim, 0, 2)
            put_dir(im, 2, 9, trim, 1, 2)

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, robe, leather, trim, charc)
        for y in range(5, 13):
            pset(im, 5, y, stop(charc, 1 if y <= 8 else 2))
            pset(im, 10, y, stop(charc, 2 if y <= 8 else 3))
        for lx in range(3, 6):
            pset(im, lx, 14, accent if (tier == 3 and lx == 4) else stop(trim, 1))
            pset(im, 15 - lx, 14, accent if (tier == 3 and lx == 4) else stop(trim, 2))

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            charc,
            cuff_ramp=trim if tier >= 2 else robe,
            toe_ramp=bmetal,
            sole_col=C_SOLE,
        )
        put_dir(im, 3, 6, robe, 1, 2)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"pyromancer_t{tier}")


# ===========================================================================
# 8. ELECTROMANCER T1/T2/T3 (Mid-game Storm Mage — 3 sets)
# ===========================================================================
def make_electromancer_icons(tier: int):
    pal = ELECTRO_PALETTES[tier]
    robe = pal["robe"]
    lining = pal["lining"]
    sash = pal["sash"]
    trim = pal["trim"]
    gold = pal["gold"]
    boots = pal["boots"]
    accent = pal["accent"]

    def draw_helm(im: Image.Image):
        draw_pointed_hood_shell(
            im,
            cloth_ramp=robe,
            trim_ramp=trim if tier >= 2 else sash,
            lining_ramp=lining,
            point_top=True,
            flare_wings=True,
            cheek_flare=True,
        )
        # Highlighted wing tips (gold on T3, cyan-silver on T1/T2)
        wr = gold if tier == 3 else trim
        pset(im, 1, 7, stop(wr, 0))
        pset(im, 14, 7, stop(wr, 2))
        if tier == 3:
            pset(im, 7, 4, stop(gold, 0))
            pset(im, 8, 4, stop(gold, 1))
        elif tier == 2:
            pset(im, 7, 4, stop(trim, 0))
            pset(im, 8, 4, accent)

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            robe,
            sleeve_ramp=robe,
            is_robe=True,
            belt_ramp=lining,
            belt_y=9,
            buckle_ramp=gold if tier == 3 else trim,
            neck_depth=2,
            hem_trim_ramp=gold if tier == 3 else trim,
            robe_split=True,
        )
        # High flared collar peaks rising at neck edges
        pset(im, 5, 2, stop(gold if tier == 3 else trim, 0))
        pset(im, 10, 2, stop(gold if tier == 3 else trim, 2))
        # Diagonal storm sash across torso
        for i, (sx, sy) in enumerate(((4, 3), (5, 4), (6, 5), (7, 6), (8, 7), (9, 8), (10, 9))):
            pset(im, sx, sy, stop(sash, 0 if i < 3 else 1))
            if sx + 1 <= 11 and 4 <= sy <= 8:
                er = gold if tier == 3 else trim
                pset(im, sx + 1, sy, stop(er, 0 if i < 3 else 1))
        # Lightning trim cuffs
        put_dir(im, 1, 9, trim if tier <= 2 else gold, 0, 2)
        put_dir(im, 2, 9, trim, 1, 2)

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, robe, lining, gold if tier == 3 else trim, lining)
        # Crisp zigzag storm trim down each leg
        tr = trim if tier >= 2 else sash
        for y, dx in ((6, 0), (7, 0), (8, 1), (9, 1), (10, 0), (11, 0), (12, 1)):
            pset(im, 4 + dx, y, stop(tr, 0))
            pset(im, 11 - dx, y, stop(tr, 1))
        if tier == 3:
            put_dir(im, 4, 14, gold, 0, 2)

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            boots,
            cuff_ramp=gold if tier == 3 else trim,
            toe_ramp=boots,
            sole_col=C_SOLE,
        )
        put_dir(im, 3, 6, sash, 0, 1)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"electromancer_t{tier}")


# ===========================================================================
# 9. PLAGUE ALCHEMIST T1/T2/T3 (Mid-game Alchemist — 3 sets)
# ===========================================================================
def make_plague_alchemist_icons(tier: int):
    pal = PLAGUE_PALETTES[tier]
    coat = pal["coat"]
    hat = pal["hat"]
    leather = pal["leather"]
    beak = pal["beak"]
    metal = pal["metal"]
    lens = pal["lens"]
    vial = pal["vial"]
    glass_hi = pal["glass_hi"]

    def draw_helm(im: Image.Image):
        # Tapered wide-brimmed plague-doctor hat (y=1..6)
        for y in range(1, 5):
            for x in range(5, 11):
                if y == 1 and x in (5, 10):
                    continue
                if y == 4:
                    pset(im, x, y, stop(leather, 1 if x <= 7 else 2))
                else:
                    pset(im, x, y, stop(hat, 0 if (x in (6, 7) and y <= 2) else (1 if x <= 7 else 2)))
        # Brass buckle on hatband
        pset(im, 7, 4, stop(metal, 0))
        pset(im, 8, 4, stop(metal, 2))
        # Wide sweeping curved hat brim (x=1..14)
        for x in range(1, 15):
            pset(im, x, 5, stop(hat, 0 if x <= 4 else (1 if x <= 7 else (2 if x <= 11 else 3))))
        for x in range(1, 15):
            if x in (1, 14):
                pset(im, x, 6, stop(hat, 2 if x == 1 else 4))
            elif x in (2, 3, 12, 13):
                pset(im, x, 6, stop(hat, 3 if x <= 3 else 4))
        # Sculpted bone plague mask behind goggles (y=6..10)
        for y in range(6, 10):
            for x in range(4, 12):
                if y == 9 and x in (4, 11):
                    continue
                pset(im, x, y, stop(beak, 0 if (x <= 6 and y == 6) else (1 if x <= 7 else (2 if x <= 10 else 3))))
        # Crisp rimmed teal-glass goggles
        for gx, is_l in ((4, True), (9, False)):
            pset(im, gx, 6, stop(metal, 0 if is_l else 1))
            pset(im, gx + 1, 6, stop(metal, 1 if is_l else 2))
            pset(im, gx + 2, 6, stop(metal, 2 if is_l else 3))
            pset(im, gx, 7, stop(metal, 1))
            pset(im, gx + 1, 7, lens[0])
            pset(im, gx + 2, 7, lens[2])
            pset(im, gx, 8, stop(metal, 2))
            pset(im, gx + 1, 8, lens[1])
            pset(im, gx + 2, 8, stop(metal, 3))
        # Specular glass dot on each goggle lens
        pset(im, 5, 7, glass_hi)
        pset(im, 10, 7, glass_hi)
        # Sculpted 3D curved bone beak extending sharply downward (y=8..13)
        for by, bx0, bx1, l_idx, r_idx in (
            (8, 7, 9, 0, 2),
            (9, 6, 10, 0, 3),
            (10, 6, 10, 1, 4),
            (11, 7, 9, 1, 4),
            (12, 7, 9, 2, 4),
            (13, 7, 8, 2, 4),
        ):
            for bx in range(bx0, bx1):
                col = stop(beak, l_idx if bx <= 7 else r_idx)
                pset(im, bx, by, col)
        if tier == 3:
            pset(im, 7, 13, stop(metal, 0))
            pset(im, 8, 13, stop(metal, 2))
            pset(im, 7, 12, stop(metal, 1))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            coat,
            sleeve_ramp=leather,
            is_robe=True,
            belt_ramp=leather,
            belt_y=9,
            buckle_ramp=metal,
            neck_depth=2,
            hem_trim_ramp=leather if tier <= 2 else metal,
            robe_split=True,
        )
        # Leather shoulder capelet
        for cx, cy in (
            (2, 2), (3, 2), (4, 2), (5, 2), (10, 2), (11, 2), (12, 2), (13, 2),
            (2, 3), (3, 3), (4, 3), (5, 3), (10, 3), (11, 3), (12, 3), (13, 3),
            (3, 4), (4, 4), (11, 4), (12, 4),
        ):
            pset(im, cx, cy, stop(leather, 0 if (cy == 2 and cx <= 4) else (1 if cx <= 7 else (2 if cx <= 11 else 3))))
        # Diagonal bandolier
        for i, (bx, by) in enumerate(((4, 3), (5, 4), (6, 5), (7, 6), (8, 7), (9, 8), (10, 9))):
            pset(im, bx, by, stop(leather, 0 if i < 3 else 1))
        # Crisp glowing green potion vials tucked into bandolier
        for vx, vy in ((5, 5), (9, 6)):
            pset(im, vx, vy, stop(leather, 0))      # cork
            pset(im, vx, vy + 1, glass_hi)          # glass neck
            pset(im, vx, vy + 2, stop(vial, 0 if tier == 3 else 1))
            pset(im, vx, vy + 3, stop(vial, 2))
            pset(im, vx + 1, vy + 1, stop(coat, 4))
            pset(im, vx + 1, vy + 2, stop(coat, 4))
        if tier == 3:
            put_dir(im, 4, 2, metal, 0, 2)

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, coat, leather, metal, coat)
        # Side hip vial pop
        pset(im, 3, 4, stop(vial, 0 if tier == 3 else 1))
        pset(im, 3, 5, stop(vial, 2))
        # Leather lower boot-gaits
        for lx in range(3, 6):
            pset(im, lx, 12, stop(leather, 1 if lx == 4 else 2))
            pset(im, lx, 13, stop(leather, 2 if lx == 4 else 3))
            pset(im, 15 - lx, 12, stop(leather, 2 if lx == 4 else 3))
            pset(im, 15 - lx, 13, stop(leather, 3))

    def draw_boots(im: Image.Image):
        draw_boots_shell(im, leather, cuff_ramp=leather, toe_ramp=leather, sole_col=C_SOLE)
        # Brass buckle strap
        pset(im, 4, 7, stop(metal, 0))
        pset(im, 11, 7, stop(metal, 2))

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"plague_alchemist_t{tier}")


# ===========================================================================
# 10. SANCTUARY HEALER T1/T2/T3 (Mid-game Healer — 3 sets)
# ===========================================================================
def make_sanctuary_healer_icons(tier: int):
    pal = HEALER_PALETTES[tier]
    robe = pal["robe"]
    plum = pal["plum"]
    gold = pal["gold"]
    leather = pal["leather"]

    def draw_helm(im: Image.Image):
        # Light ivory priestly hood with pointed crown, flared cheek drape & plum inner lining
        draw_pointed_hood_shell(
            im,
            cloth_ramp=robe,
            trim_ramp=None,
            lining_ramp=plum,
            point_top=True,
            flare_wings=False,
            cheek_flare=True,
        )
        # Rich royal plum inner arch framing the deep face shadow & flowing into collar
        for px, py, idx in (
            (5, 6, 1), (10, 6, 2),
            (4, 7, 0 if tier >= 2 else 1), (11, 7, 2),
            (4, 8, 1), (11, 8, 2),
            (4, 9, 1), (11, 9, 3),
            (4, 10, 1), (11, 10, 3),
            (5, 11, 1 if tier >= 2 else 2), (6, 11, 1), (7, 11, 1), (8, 11, 2), (9, 11, 2), (10, 11, 3),
        ):
            pset(im, px, py, stop(plum, idx))
        # Curved gold brow circlet / diadem
        for cx, cy, idx in (
            (5, 5, 1), (6, 5, 0), (7, 5, 0), (8, 5, 0), (9, 5, 1), (10, 5, 2),
        ):
            pset(im, cx, cy, stop(gold, idx))
        if tier >= 2:
            pset(im, 7, 4, stop(gold, 0))
            pset(im, 8, 4, stop(gold, 1))
        if tier == 3:
            pset(im, 4, 5, stop(gold, 0))
            pset(im, 11, 5, stop(gold, 2))
            pset(im, 6, 4, stop(gold, 1))
            pset(im, 9, 4, stop(gold, 2))

    def draw_chest(im: Image.Image):
        draw_chest_shell(
            im,
            robe,
            sleeve_ramp=robe,
            is_robe=True,
            belt_ramp=gold if tier >= 2 else leather,
            belt_y=9,
            buckle_ramp=gold,
            neck_depth=2,
            hem_trim_ramp=gold,
            robe_split=True,
        )
        # Central royal plum stole descending down chest & skirt
        for y in range(4, 13):
            if y == 9:
                continue
            pset(im, 6, y, stop(plum, 0 if y <= 7 else 1))
            pset(im, 7, y, stop(plum, 1 if y <= 7 else 2))
            pset(im, 8, y, stop(plum, 1 if y <= 7 else 2))
            pset(im, 9, y, stop(plum, 2 if y <= 7 else 3))
        # Crisp sunlit gold cross emblem on chest stole
        for cy in range(5, 9):
            pset(im, 7, cy, stop(gold, 0))
            pset(im, 8, cy, stop(gold, 1))
        pset(im, 6, 6, stop(gold, 0))
        pset(im, 9, 6, stop(gold, 1))
        # Gold trim on draped sleeve cuffs
        put_dir(im, 1, 8, gold, 0, 2)
        put_dir(im, 2, 8, gold, 1, 2)
        if tier == 3:
            put_dir(im, 3, 2, gold, 0, 2)
            put_dir(im, 4, 2, gold, 0, 1)

    def draw_legs(im: Image.Image):
        draw_legs_shell(im, robe, gold if tier >= 2 else leather, gold, plum)
        for y in range(5, 13):
            pset(im, 5, y, stop(plum, 0 if tier >= 2 else 1))
            pset(im, 10, y, stop(plum, 1 if tier >= 2 else 2))
        for lx in range(3, 6):
            pset(im, lx, 14, stop(gold, 0 if lx == 4 else 1))
            pset(im, 15 - lx, 14, stop(gold, 1 if lx == 4 else 2))

    def draw_boots(im: Image.Image):
        draw_boots_shell(
            im,
            robe,
            cuff_ramp=gold if tier >= 2 else plum,
            toe_ramp=robe,
            sole_col=gold[3] if tier == 3 else leather[3],
        )
        put_dir(im, 3, 6, plum, 0, 2)

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, f"sanctuary_healer_t{tier}")


# ===========================================================================
# BUILD ALL 26 SETS + BENCHMARK CONTACT SHEET
# ===========================================================================
def build_all():
    sets = [
        ("wayfarer_warrior", make_wayfarer_warrior_icons),
        ("shadow_assassin_t1", lambda: make_shadow_assassin_icons(1)),
        ("shadow_assassin_t2", lambda: make_shadow_assassin_icons(2)),
        ("shadow_assassin_t3", lambda: make_shadow_assassin_icons(3)),
        ("goblin_slayer_t1", lambda: make_goblin_slayer_icons(1)),
        ("goblin_slayer_t2", lambda: make_goblin_slayer_icons(2)),
        ("goblin_slayer_t3", lambda: make_goblin_slayer_icons(3)),
        ("gladiator_t1", lambda: make_gladiator_icons(1)),
        ("gladiator_t2", lambda: make_gladiator_icons(2)),
        ("gladiator_t3", lambda: make_gladiator_icons(3)),
        ("apprentice_mage", make_apprentice_mage_icons),
        ("cryomancer_t1", lambda: make_cryomancer_icons(1)),
        ("cryomancer_t2", lambda: make_cryomancer_icons(2)),
        ("cryomancer_t3", lambda: make_cryomancer_icons(3)),
        ("pyromancer_t1", lambda: make_pyromancer_icons(1)),
        ("pyromancer_t2", lambda: make_pyromancer_icons(2)),
        ("pyromancer_t3", lambda: make_pyromancer_icons(3)),
        ("electromancer_t1", lambda: make_electromancer_icons(1)),
        ("electromancer_t2", lambda: make_electromancer_icons(2)),
        ("electromancer_t3", lambda: make_electromancer_icons(3)),
        ("plague_alchemist_t1", lambda: make_plague_alchemist_icons(1)),
        ("plague_alchemist_t2", lambda: make_plague_alchemist_icons(2)),
        ("plague_alchemist_t3", lambda: make_plague_alchemist_icons(3)),
        ("sanctuary_healer_t1", lambda: make_sanctuary_healer_icons(1)),
        ("sanctuary_healer_t2", lambda: make_sanctuary_healer_icons(2)),
        ("sanctuary_healer_t3", lambda: make_sanctuary_healer_icons(3)),
    ]

    ITEM_DIR.mkdir(parents=True, exist_ok=True)
    saved: list[tuple[str, list[Image.Image]]] = []
    count = 0
    for set_id, fn in sets:
        icons = fn()
        imgs = []
        for slot, im in zip(("helmet", "chestplate", "leggings", "boots"), icons):
            assert im.size == (16, 16), f"{set_id}_{slot}: expected 16x16, got {im.size}"
            assert im.mode == "RGBA", f"{set_id}_{slot}: expected RGBA, got {im.mode}"
            bbox = im.getbbox()
            assert bbox is not None, f"{set_id}_{slot}: empty icon!"
            im.save(ITEM_DIR / f"{set_id}_{slot}.png")
            imgs.append(im)
            count += 1
        saved.append((set_id, imgs))

    # Build 4x nearest-neighbor contact sheet with blight_shroud_t1/t2 benchmark at top
    bench_rows = []
    for bid in ("blight_shroud_t1", "blight_shroud_t2"):
        bimgs = [
            Image.open(ITEM_DIR / f"{bid}_{s}.png").convert("RGBA")
            for s in ("helmet", "chestplate", "leggings", "boots")
        ]
        bench_rows.append((f"BENCH: {bid}", bimgs))

    scale = 4
    icon_px = 16 * scale  # 64
    gap = 6
    label_w = 185
    cell_w = label_w + 4 * (icon_px + gap) + 12
    row_h = icon_px + 10
    cols = 2
    all_rows = saved
    bench_h = 28 + row_h + 12
    body_rows = (len(all_rows) + cols - 1) // cols
    sheet_w = cols * cell_w + 24
    sheet_h = bench_h + 24 + body_rows * row_h + 16

    sheet = Image.new("RGBA", (sheet_w, sheet_h), (28, 30, 36, 255))
    draw = ImageDraw.Draw(sheet)

    def paste_row(x0: int, y0: int, label: str, imgs: list[Image.Image], bg=(42, 45, 54, 255), text_col=(230, 232, 238, 255)):
        draw.rectangle([x0, y0, x0 + cell_w - 8, y0 + icon_px + 4], fill=bg)
        draw.text((x0 + 8, y0 + 26), label, fill=text_col)
        for i, im in enumerate(imgs):
            sx = x0 + label_w + i * (icon_px + gap)
            sy = y0 + 2
            draw.rectangle([sx - 1, sy - 1, sx + icon_px, sy + icon_px], fill=(56, 60, 72, 255), outline=(80, 86, 102, 255))
            up = im.resize((icon_px, icon_px), Image.Resampling.NEAREST)
            sheet.alpha_composite(up, (sx, sy))

    draw.text((16, 8), "BENCHMARK (blight_shroud_t1 / t2)  -  4x nearest, 16x16 RGBA", fill=(255, 220, 140, 255))
    for i, (label, imgs) in enumerate(bench_rows):
        paste_row(12 + i * cell_w, 28, label, imgs, bg=(54, 48, 42, 255), text_col=(255, 226, 170, 255))

    y_start = bench_h + 2
    draw.text((16, y_start), "GENERATED 26 SETS (104 icons)  -  10 Warrior (40) + 16 Mage (64)", fill=(180, 220, 255, 255))
    for idx, (label, imgs) in enumerate(all_rows):
        col_i = idx % cols
        row_i = idx // cols
        x0 = 12 + col_i * cell_w
        y0 = y_start + 22 + row_i * row_h
        paste_row(x0, y0, label, imgs)

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(PREVIEW_PATH)
    print(f"OK: {count}/{len(sets) * 4} icons saved (16x16 RGBA) to {ITEM_DIR}")
    print(f"PREVIEW: {PREVIEW_PATH} ({sheet.size[0]}x{sheet.size[1]})")


if __name__ == "__main__":
    build_all()
