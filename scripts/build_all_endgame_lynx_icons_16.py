#!/usr/bin/env python3
"""
Generates 76 sculpted, non-boxy 16x16 RGBA armor item icons for all 19 Endgame + Lynx sets
with vanilla-Minecraft / Iron's Spellbooks silhouettes, 4-5 stop directional shading, and
a crisp 1px dark C_OUTLINE via make_slot_icons_helper (NO corner tier pips).

Does NOT touch blight_shroud_t1 or blight_shroud_t2, Java files, .geo.json files, or armor textures.
"""

from __future__ import annotations

import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import C_OUTLINE, ROOT, make_slot_icons_helper, pset

ITEM_TEX_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\all_endgame_lynx_icons_16_preview.png"
)
SLOTS = ("helmet", "chestplate", "leggings", "boots")
C_VOID = (12, 11, 15, 255)


def put_sym(im: Image.Image, x: int, y: int, col):
    pset(im, x, y, col)
    pset(im, 15 - x, y, col)


def _shade_lr(x: int, left_stop: int, mid_stop: int, right_stop: int) -> int:
    """Subtle top-left key light bias: left side gets brighter stop than right side."""
    if x <= 6:
        return left_stop
    if x <= 9:
        return mid_stop
    return right_stop


def _draw_mask(im: Image.Image, rows: dict[int, tuple[tuple[int, int], ...]], color_fn):
    """Fills pixels inside horizontal span ranges for each row using color_fn(x, y)."""
    for y, spans in rows.items():
        for x0, x1 in spans:
            for x in range(x0, x1 + 1):
                col = color_fn(x, y)
                if col is not None:
                    pset(im, x, y, col)


# ==============================================================================
# SCULPTED SILHOUETTE HELPERS (strictly inside x=1..14, y=1..14 for 1px outline)
# ==============================================================================

# 1. Plate Chestplate: broad flared pauldrons, neck cutout (x=6..9, y=2..3),
#    clean armpit notch (x=3 & x=12 transparent at y=8..9), tapered waist & curved hem.
PLATE_CHEST_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((2, 5), (10, 13)),
    3: ((1, 5), (10, 14)),
    4: ((1, 14),),
    5: ((1, 14),),
    6: ((1, 14),),
    7: ((1, 14),),
    8: ((1, 2), (4, 11), (13, 14)),
    9: ((1, 2), (4, 11), (13, 14)),
    10: ((4, 11),),
    11: ((4, 11),),
    12: ((4, 11),),
    13: ((5, 10),),
}

# 2. Flared Mage Robe / Coat: same broad shoulders + neck cutout + armpit notch,
#    narrowed belted waist, flaring out at the lower coat hem with split center slit.
ROBE_CHEST_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((2, 5), (10, 13)),
    3: ((1, 5), (10, 14)),
    4: ((1, 14),),
    5: ((1, 14),),
    6: ((1, 14),),
    7: ((1, 14),),
    8: ((1, 2), (4, 11), (13, 14)),
    9: ((1, 2), (4, 11), (13, 14)),
    10: ((4, 11),),
    11: ((3, 12),),
    12: ((3, 12),),
    13: ((3, 6), (9, 12)),
}

# 3. Agile Battlemage Surcoat / Harness: slightly sleeker pauldron arc, armpit notch,
#    split pointed battle tails at y=13.
SURCOAT_CHEST_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((3, 5), (10, 12)),
    3: ((1, 5), (10, 14)),
    4: ((1, 14),),
    5: ((1, 14),),
    6: ((1, 14),),
    7: ((1, 14),),
    8: ((1, 2), (4, 11), (13, 14)),
    9: ((1, 2), (4, 11), (13, 14)),
    10: ((4, 11),),
    11: ((4, 11),),
    12: ((4, 6), (9, 11)),
    13: ((4, 5), (10, 11)),
}

# 4. Sculpted Peaked Fantasy Cowl / Hood (tapered peak, sleek straight sides, draped shoulders)
HOOD_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((6, 9),),
    3: ((5, 10),),
    4: ((4, 11),),
    5: ((3, 12),),
    6: ((3, 12),),
    7: ((3, 12),),
    8: ((3, 12),),
    9: ((3, 12),),
    10: ((2, 13),),
    11: ((2, 13),),
    12: ((3, 12),),
    13: ((5, 10),),
}

# 5. Sculpted Knight Helm (beveled crown, angled cheeks, tapered gorget chin)
KNIGHT_HELM_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((6, 9),),
    3: ((4, 11),),
    4: ((3, 12),),
    5: ((3, 12),),
    6: ((3, 12),),
    7: ((3, 12),),
    8: ((3, 12),),
    9: ((3, 12),),
    10: ((4, 11),),
    11: ((4, 11),),
    12: ((5, 10),),
    13: ((6, 9),),
}

# 6. Sculpted Leggings (4px-wide cylindrical thighs tapering cleanly at ankle, gap x=7..8)
LEG_ROWS: dict[int, tuple[tuple[int, int], ...]] = {
    2: ((3, 12),),
    3: ((3, 12),),
    4: ((3, 12),),
    5: ((3, 6), (9, 12)),
    6: ((3, 6), (9, 12)),
    7: ((3, 6), (9, 12)),
    8: ((3, 6), (9, 12)),
    9: ((3, 6), (9, 12)),
    10: ((3, 6), (9, 12)),
    11: ((3, 6), (9, 12)),
    12: ((3, 6), (9, 12)),
    13: ((4, 6), (9, 11)),
}


def _draw_sculpted_hood(im: Image.Image, cloth, trim_col=None, inner_col=C_VOID, trim_hi=None):
    """Peaked, softly draped 4-stop shaded fantasy cowl with deep recessed face cavity."""
    def color_fn(x, y):
        # Deep arched face void (narrower & taller than a circle for authentic cowl read)
        if (5 <= x <= 10 and 6 <= y <= 10) or (6 <= x <= 9 and y == 5):
            return inner_col
        # Crisp facing trim ring hugging hood opening
        if trim_col is not None and (
            (y == 4 and 5 <= x <= 10)
            or (y == 5 and x in (4, 5, 10, 11))
            or (6 <= y <= 10 and x in (4, 11))
            or (y == 11 and 4 <= x <= 11)
        ):
            if trim_hi is not None and (y == 4 or (x <= 5 and y <= 7)):
                return trim_hi
            return trim_col
        # Top-left directional 4-stop cloth folds
        if y == 2:
            return cloth[0 if x <= 7 else 1]
        if y == 3:
            return cloth[0 if x <= 6 else (1 if x <= 9 else 2)]
        if x in (2, 13):
            return cloth[1 if x == 2 else 3]
        if y >= 12:
            return cloth[3 if x >= 8 else 2]
        if x <= 4:
            return cloth[1 if y <= 8 else 2]
        if x >= 11:
            return cloth[3]
        return cloth[2]

    _draw_mask(im, HOOD_ROWS, color_fn)


def _draw_sculpted_legs(im: Image.Image, waist_fn, leg_fn):
    """Beveled waist belt + hip tassets + 4px cylindrical shaded legs with crisp gap x=7..8."""
    def color_fn(x, y):
        # Mirror x to 3..6 space for symmetric detail while preserving light bias
        lx = x if x <= 7 else 15 - x
        is_right = x >= 8
        if y <= 4:
            return waist_fn(lx, y, is_right)
        return leg_fn(lx, y, is_right)

    _draw_mask(im, LEG_ROWS, color_fn)


def _draw_sculpted_boots(
    im: Image.Image,
    cuff_fn,
    shaft_fn,
    toe_fn,
    sole_col,
    heavy: bool = False,
):
    """Taller sculpted boots (y=5..13) with flared cuff, curved shin/ankle, angled toe-cap & dark sole."""
    # Flared cuff y=5..6
    for y in (5, 6):
        for x in range(3, 7):
            pset(im, x, y, cuff_fn(x, y, False))
            pset(im, 15 - x, y, cuff_fn(x, y, True))
    # Greave shaft y=7..9 (heavy plate keeps x=3..6; agile boots curve inward at x=4..6)
    shaft_x0 = 3 if heavy else 4
    for y in (7, 8, 9):
        for x in range(shaft_x0, 7):
            pset(im, x, y, shaft_fn(x, y, False))
            pset(im, 15 - x, y, shaft_fn(x, y, True))
    # Instep curve y=10 (x=3..6)
    for x in range(3, 7):
        pset(im, x, 10, shaft_fn(x, 10, False))
        pset(im, 15 - x, 10, shaft_fn(x, 10, True))
    # Sloped vamp y=11 (x=2..6)
    for x in range(2, 7):
        pset(im, x, 11, toe_fn(x, 11, False))
        pset(im, 15 - x, 11, toe_fn(x, 11, True))
    # Rounded toe-cap y=12 (x=1..6)
    for x in range(1, 7):
        pset(im, x, 12, toe_fn(x, 12, False))
        pset(im, 15 - x, 12, toe_fn(x, 12, True))
    # Dark grounded sole y=13 (x=1..6)
    for x in range(1, 7):
        pset(im, x, 13, sole_col)
        pset(im, 15 - x, 13, sole_col)


def _cyl_leg_stop(lx: int, is_right: bool) -> int:
    """Cylindrical 4-stop ramp index for 4px-wide leg (lx in 3..6), lit from top-left."""
    if not is_right:
        return {3: 2, 4: 0, 5: 1, 6: 3}[lx]
    return {3: 3, 4: 2, 5: 1, 6: 3}[lx]


def _chest_bevel_stop(x: int, y: int) -> int:
    """Directional top-left specular bevel stop (0..4) for flared chestplates."""
    # Pauldron tops
    if y == 2:
        return 0 if x <= 5 else 1
    if y == 3:
        if x in (1, 14):
            return 2 if x == 1 else 3
        return 0 if x <= 5 else 1
    # Sleeves (x=1..2 and x=13..14)
    if x <= 2:
        return 1 if y <= 5 else (2 if y <= 7 else 3)
    if x >= 13:
        return 2 if y <= 5 else (3 if y <= 7 else 4)
    # Torso core (x=4..11)
    if y == 4:
        return 0 if x <= 6 else 1
    if y in (5, 6):
        if x in (4, 5):
            return 1
        if x in (6, 7):
            return 0 if y == 5 else 1
        if x in (8, 9):
            return 1 if y == 5 else 2
        return 2 if y == 5 else 3
    if y == 7:
        return 2 if x <= 7 else 3
    if y == 8:
        return 2 if x <= 6 else 3
    if y >= 10:
        return 2 if x <= 6 else 3
    return 2


def _add_collar_shadow(im: Image.Image, col):
    """Subtle recessed V/U throat shadow at y=3, x=6..9 inside neck cutout."""
    for x in (6, 9):
        pset(im, x, 3, col)
    pset(im, 7, 3, C_VOID)
    pset(im, 8, 3, C_VOID)


# ==============================================================================
# 5-STOP HUE-SHIFTED PALETTES (matching the actual 128x128 armor models)
# ==============================================================================

# Warrior — Tank (Knight Steel + Antique Gold + Crimson + Ivory + Laurel)
R_STEEL = (
    (232, 238, 246, 255),
    (184, 194, 208, 255),
    (124, 134, 150, 255),
    (74, 82, 96, 255),
    (36, 40, 50, 255),
)
R_ANTIQUE_GOLD = (
    (255, 246, 204, 255),
    (234, 192, 84, 255),
    (180, 128, 34, 255),
    (112, 72, 16, 255),
    (50, 30, 10, 255),
)
R_CRIMSON = (
    (228, 66, 70, 255),
    (178, 32, 42, 255),
    (124, 18, 26, 255),
    (76, 10, 18, 255),
    (42, 6, 12, 255),
)
R_IVORY = (
    (254, 250, 242, 255),
    (228, 220, 202, 255),
    (184, 174, 152, 255),
    (132, 120, 100, 255),
    (76, 68, 56, 255),
)
R_LAUREL = (
    (114, 188, 118, 255),
    (68, 136, 78, 255),
    (40, 92, 50, 255),
    (24, 58, 32, 255),
    (14, 36, 20, 255),
)
R_BLACK_IRON = (
    (148, 156, 170, 255),
    (94, 102, 116, 255),
    (52, 56, 66, 255),
    (30, 33, 40, 255),
    (15, 17, 22, 255),
)
C_BLOOD_CORE = (255, 200, 194, 255)
C_BLOOD_HI = (244, 62, 66, 255)

# Warrior — Berserker (Alcides shroud + crimson scarred torso + silver chain + Nemean pelt)
R_SHROUD = (
    (84, 82, 96, 255),
    (58, 56, 68, 255),
    (38, 36, 46, 255),
    (24, 22, 30, 255),
    (14, 13, 18, 255),
)
R_SCAR_SKIN = (
    (204, 72, 64, 255),
    (162, 46, 42, 255),
    (120, 28, 26, 255),
    (82, 18, 18, 255),
    (46, 10, 10, 255),
)
R_PELT = (
    (250, 224, 128, 255),
    (218, 174, 66, 255),
    (168, 122, 34, 255),
    (112, 78, 20, 255),
    (62, 42, 10, 255),
)
R_CHAIN = (
    (238, 246, 255, 255),
    (188, 202, 218, 255),
    (124, 140, 158, 255),
    (72, 84, 100, 255),
    (36, 44, 56, 255),
)
C_SCAR_CORE = (255, 250, 246, 255)
C_SCAR_HI = (232, 206, 212, 255)
C_EMBER_EYE_CORE = (255, 242, 192, 255)
C_EMBER_EYE_HI = (255, 112, 42, 255)
C_EMBER_EYE_MID = (212, 42, 28, 255)

# Mage — Cryomancer
R_FROST_NAVY = (
    (92, 132, 188, 255),
    (60, 92, 144, 255),
    (36, 58, 98, 255),
    (22, 36, 66, 255),
    (13, 21, 40, 255),
)
R_FROST_BLUE = (
    (126, 178, 226, 255),
    (78, 132, 192, 255),
    (46, 88, 144, 255),
    (26, 54, 96, 255),
    (14, 30, 58, 255),
)
R_FUR = (
    (250, 253, 255, 255),
    (220, 230, 244, 255),
    (178, 192, 214, 255),
    (132, 149, 172, 255),
    (84, 100, 124, 255),
)
R_SILVER = (
    (238, 244, 254, 255),
    (190, 204, 224, 255),
    (136, 152, 176, 255),
    (88, 102, 124, 255),
    (48, 58, 74, 255),
)
C_ICE_CORE = (238, 254, 255, 255)
C_ICE_HI = (132, 228, 255, 255)
C_ICE_MID = (56, 174, 238, 255)

# Mage — Healer (Ivory + Royal Plum + Gold + Sun)
R_PLUM = (
    (166, 82, 134, 255),
    (126, 52, 100, 255),
    (88, 32, 72, 255),
    (56, 19, 48, 255),
    (34, 10, 30, 255),
)
R_SUN_GOLD = (
    (255, 246, 192, 255),
    (242, 204, 98, 255),
    (204, 150, 46, 255),
    (148, 100, 24, 255),
    (90, 56, 12, 255),
)
C_SUN_CORE = (255, 252, 226, 255)
C_SUN_HI = (255, 214, 88, 255)

# Mage — Electromancer (Storm Indigo + Violet-Navy + Silver + Cyan)
R_STORM_INDIGO = (
    (84, 108, 166, 255),
    (54, 72, 120, 255),
    (32, 46, 82, 255),
    (19, 28, 52, 255),
    (11, 16, 32, 255),
)
R_STORM_DARK = (
    (92, 72, 148, 255),
    (58, 42, 102, 255),
    (32, 24, 62, 255),
    (18, 14, 38, 255),
    (10, 8, 24, 255),
)
R_VIOLET_TRIM = (
    (142, 108, 208, 255),
    (102, 72, 160, 255),
    (68, 46, 116, 255),
    (42, 26, 76, 255),
    (24, 14, 46, 255),
)
C_ZAP_CORE = (242, 254, 255, 255)
C_ZAP_HI = (118, 236, 255, 255)
C_ZAP_MID = (48, 186, 244, 255)

# Mage — Pyromancer (Charcoal velvet + Crimson + Brass + Copper + Magma)
R_VELVET = (
    (92, 84, 98, 255),
    (64, 58, 70, 255),
    (42, 38, 48, 255),
    (26, 23, 30, 255),
    (15, 13, 19, 255),
)
R_BRASS = (
    (255, 240, 188, 255),
    (232, 186, 86, 255),
    (182, 134, 44, 255),
    (128, 84, 26, 255),
    (68, 44, 14, 255),
)
R_COPPER = (
    (246, 202, 160, 255),
    (216, 138, 78, 255),
    (174, 98, 46, 255),
    (122, 62, 28, 255),
    (66, 32, 14, 255),
)
R_OXBLOOD = (
    (132, 76, 60, 255),
    (94, 50, 38, 255),
    (62, 32, 24, 255),
    (40, 20, 15, 255),
    (24, 12, 9, 255),
)
C_MAGMA_CORE = (255, 248, 194, 255)
C_MAGMA_HI = (255, 168, 44, 255)
C_MAGMA_MID = (224, 76, 24, 255)

# Mage — Alchemist (Dark Moss + Deep Plum + Leather + Brass + Venom)
R_MOSS = (
    (106, 128, 102, 255),
    (74, 94, 74, 255),
    (48, 64, 50, 255),
    (32, 42, 35, 255),
    (19, 26, 22, 255),
)
R_ALCH_PLUM = (
    (136, 84, 132, 255),
    (100, 60, 100, 255),
    (68, 38, 68, 255),
    (44, 24, 46, 255),
    (26, 14, 28, 255),
)
R_LEATHER = (
    (148, 104, 66, 255),
    (110, 72, 44, 255),
    (74, 48, 28, 255),
    (48, 30, 18, 255),
    (29, 18, 11, 255),
)
R_MASK_BONE = (
    (226, 218, 198, 255),
    (184, 174, 154, 255),
    (136, 126, 108, 255),
    (90, 82, 72, 255),
    (54, 48, 42, 255),
)
C_VENOM_CORE = (226, 255, 232, 255)
C_VENOM_HI = (96, 244, 122, 255)
C_VENOM_MID = (36, 182, 76, 255)

# Battlemage — Lynx T1..T3 (Crimson-Slate Vanguard, Steel -> Silver -> Gold progression)
R_SLATE = (
    (114, 124, 144, 255),
    (80, 88, 106, 255),
    (54, 60, 76, 255),
    (34, 38, 50, 255),
    (19, 22, 29, 255),
)
R_SLATE_DARK = (
    (86, 92, 110, 255),
    (58, 62, 76, 255),
    (36, 40, 52, 255),
    (22, 24, 34, 255),
    (12, 13, 19, 255),
)
R_SCARLET = (
    (238, 96, 72, 255),
    (198, 54, 40, 255),
    (148, 32, 26, 255),
    (98, 20, 18, 255),
    (56, 11, 10, 255),
)

# Battlemage — Mastercrafted & Grandmaster Lynx (PURE BLACK & WHITE + PURPLE ARCANE, 0 RED!)
R_OBSIDIAN = (
    (84, 86, 104, 255),
    (56, 58, 74, 255),
    (34, 36, 48, 255),
    (20, 21, 30, 255),
    (11, 11, 16, 255),
)
R_PLATINUM = (
    (252, 252, 255, 255),
    (224, 226, 236, 255),
    (178, 180, 194, 255),
    (126, 128, 144, 255),
    (74, 76, 90, 255),
)
R_ARCANE = (
    (226, 186, 255, 255),
    (178, 110, 248, 255),
    (126, 62, 204, 255),
    (78, 34, 142, 255),
    (44, 18, 84, 255),
)
C_ARCANE_CORE = (246, 230, 255, 255)
C_ARCANE_HI = (198, 128, 255, 255)


# ==============================================================================
# 1. WARRIOR ENDGAME (4 sets = 16 icons)
# ==============================================================================

def make_ironclad_bastion():
    """Forged silver-steel great-knight helm with angled T-visor, crimson/gold crest & flared pauldrons."""
    def draw_helm(im: Image.Image):
        def helm_col(x, y):
            # Central vertical specular ridge / nasal bevel
            if x == 7:
                return R_STEEL[0 if y <= 9 else 1]
            if x == 8:
                return R_STEEL[1 if y <= 9 else 2]
            # Crown dome highlight (top-left lit)
            if y <= 4:
                return R_STEEL[_shade_lr(x, 0, 1, 2)]
            # Beveled cheekplates
            if x in (3, 12):
                return R_STEEL[2 if x == 3 and y <= 8 else 3]
            if y >= 12:
                return R_STEEL[3 if x >= 8 else 2]
            if y in (8, 9) and x in (4, 5, 10, 11):
                return R_STEEL[1 if x <= 5 else 2]
            return R_STEEL[2 if x <= 7 else 3]

        _draw_mask(im, KNIGHT_HELM_ROWS, helm_col)
        # Tall crimson & gold knight crest fin curving over crown (y=1..4)
        pset(im, 7, 1, R_CRIMSON[0])
        pset(im, 8, 1, R_CRIMSON[1])
        pset(im, 7, 2, R_CRIMSON[1])
        pset(im, 8, 2, R_CRIMSON[2])
        pset(im, 7, 3, R_ANTIQUE_GOLD[0])
        pset(im, 8, 3, R_ANTIQUE_GOLD[1])
        # Angled antique-gold & crimson brow band peaking downward at nasal
        pset(im, 3, 5, R_CRIMSON[2])
        pset(im, 4, 5, R_ANTIQUE_GOLD[1])
        pset(im, 5, 5, R_ANTIQUE_GOLD[0])
        pset(im, 6, 5, R_ANTIQUE_GOLD[0])
        pset(im, 9, 5, R_ANTIQUE_GOLD[1])
        pset(im, 10, 5, R_ANTIQUE_GOLD[2])
        pset(im, 11, 5, R_ANTIQUE_GOLD[2])
        pset(im, 12, 5, R_CRIMSON[3])
        pset(im, 6, 6, R_ANTIQUE_GOLD[1])
        pset(im, 7, 6, R_ANTIQUE_GOLD[0])
        pset(im, 8, 6, R_ANTIQUE_GOLD[1])
        pset(im, 9, 6, R_ANTIQUE_GOLD[2])
        # Deep angled dark T-visor slit with subtle fiery crimson eyes
        for x in (4, 5, 6, 9, 10, 11):
            pset(im, x, 7, C_VOID)
        pset(im, 5, 7, R_CRIMSON[2])
        pset(im, 6, 7, C_BLOOD_HI)
        pset(im, 9, 7, C_BLOOD_HI)
        pset(im, 10, 7, R_CRIMSON[2])
        # Vertical dark center breathing slit & beveled ridge highlight
        for y in (8, 9, 10):
            pset(im, 7, y, C_VOID)
            pset(im, 8, y, R_STEEL[4])
        # Clean angled breather slit & cheek bevel (no freckle dots)
        put_sym(im, 5, 9, R_STEEL[4])
        put_sym(im, 4, 10, R_STEEL[3])
        put_sym(im, 11, 10, R_STEEL[4])
        # Gold-trimmed beveled chin/gorget edge
        pset(im, 5, 12, R_ANTIQUE_GOLD[1])
        pset(im, 6, 12, R_ANTIQUE_GOLD[0])
        pset(im, 9, 12, R_ANTIQUE_GOLD[2])
        pset(im, 10, 12, R_ANTIQUE_GOLD[3])
        pset(im, 7, 13, R_CRIMSON[2])
        pset(im, 8, 13, R_CRIMSON[3])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Layered flared pauldrons with antique-gold rims & crimson trim
            if y == 2:
                return R_ANTIQUE_GOLD[0 if x <= 5 else 1] if x in (2, 5, 10, 13) else R_STEEL[0 if x <= 5 else 1]
            if y == 3 and x in (1, 14):
                return R_ANTIQUE_GOLD[1 if x == 1 else 2]
            if y in (4, 5) and x in (1, 2, 13, 14):
                return R_CRIMSON[1 if x <= 2 else 2] if (y == 5 and x in (2, 13)) else R_STEEL[0 if x <= 2 else 2]
            if y == 6 and x in (1, 2, 13, 14):
                return R_ANTIQUE_GOLD[1 if x <= 2 else 2]
            if y in (7, 8) and x in (1, 2, 13, 14):
                return R_STEEL[2 if x <= 2 else 3]
            if y == 9 and x in (1, 2, 13, 14):
                return R_ANTIQUE_GOLD[2 if x <= 2 else 3]
            # Waist belt & crimson tabard drop
            if y == 9:
                return R_ANTIQUE_GOLD[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            if y >= 10:
                if x in (6, 7, 8, 9):
                    return R_CRIMSON[1 if (x in (6, 7) and y < 13) else (2 if y < 13 else 3)]
                return R_STEEL[2 if x <= 5 else 3]
            # Sculpted pectoral bevel crease at y=7
            if y == 7:
                return R_STEEL[3 if x in (5, 6, 9, 10) else 2]
            # Central vertical steel/gold ridge
            if x == 7:
                return R_ANTIQUE_GOLD[0] if y <= 6 else R_STEEL[1]
            if x == 8:
                return R_ANTIQUE_GOLD[1] if y <= 6 else R_STEEL[2]
            return R_STEEL[_chest_bevel_stop(x, y)]

        _draw_mask(im, PLATE_CHEST_ROWS, body)
        # Crimson gambeson inner collar framing neck cutout
        for x in (5, 10):
            pset(im, x, 3, R_CRIMSON[1 if x == 5 else 2])
        for x in (6, 7, 8, 9):
            pset(im, x, 3, R_CRIMSON[2 if x <= 7 else 3])
        pset(im, 7, 4, R_CRIMSON[2])
        pset(im, 8, 4, R_CRIMSON[3])
        # Center chest blood-ruby brooch
        pset(im, 7, 5, C_BLOOD_CORE)
        pset(im, 8, 5, C_BLOOD_HI)
        pset(im, 7, 6, C_BLOOD_HI)
        pset(im, 8, 6, R_CRIMSON[1])
        # Crisp bright left pectoral highlight bevel
        pset(im, 5, 4, R_STEEL[0])
        pset(im, 5, 5, R_STEEL[0])
        # Belt buckle & gold tabard hem
        pset(im, 7, 9, C_BLOOD_HI)
        pset(im, 8, 9, R_ANTIQUE_GOLD[0])
        pset(im, 6, 13, R_ANTIQUE_GOLD[1])
        pset(im, 7, 13, R_ANTIQUE_GOLD[0])
        pset(im, 8, 13, R_ANTIQUE_GOLD[1])
        pset(im, 9, 13, R_ANTIQUE_GOLD[2])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                if lx == 7:
                    return R_ANTIQUE_GOLD[0 if not is_right else 1]
                return R_ANTIQUE_GOLD[1 if not is_right else 2]
            if lx >= 6:
                return R_CRIMSON[1 if not is_right else 2]
            return R_STEEL[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if y == 8:
                return R_ANTIQUE_GOLD[0 if (lx == 4 and not is_right) else (1 if not is_right else 2)]
            if y == 9 and lx in (4, 5):
                return R_STEEL[0 if not is_right else 2]
            if y == 13:
                return R_CRIMSON[2 if not is_right else 3]
            return R_STEEL[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: (
                R_CRIMSON[1 if not r else 2] if y == 5
                else R_ANTIQUE_GOLD[0 if (x == 4 and not r) else (1 if not r else 2)]
            ),
            lambda x, y, r: (
                R_ANTIQUE_GOLD[1 if not r else 2] if y == 9
                else R_STEEL[(0 if x == 4 else (1 if x == 3 else 2)) if not r else (1 if x == 4 else 3)]
            ),
            lambda x, y, r: (
                R_ANTIQUE_GOLD[0 if (x == 1 and not r) else (1 if not r else 2)] if x <= 2
                else R_STEEL[0 if (x == 4 and not r) else (1 if not r else 2)]
            ),
            R_BLACK_IRON[4],
            heavy=True,
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "ironclad_bastion")


def make_dreadnought_paragon():
    """Antique-gold Death Mask with separated floating arched Iron Halo, laurel, blood-drop & winged chest."""
    def draw_helm(im: Image.Image):
        # Separated floating arched Iron Halo (crisp dark moat around crown!)
        for x in (5, 6, 7, 8, 9, 10):
            pset(im, x, 1, C_BLOOD_CORE if x in (7, 8) else R_ANTIQUE_GOLD[0])
        pset(im, 3, 2, R_ANTIQUE_GOLD[1])
        pset(im, 12, 2, R_ANTIQUE_GOLD[2])
        pset(im, 2, 3, R_BLACK_IRON[1])
        pset(im, 13, 3, R_BLACK_IRON[2])
        pset(im, 1, 4, R_ANTIQUE_GOLD[2])
        pset(im, 14, 4, R_ANTIQUE_GOLD[3])
        pset(im, 1, 5, R_BLACK_IRON[2])
        pset(im, 14, 5, R_BLACK_IRON[3])

        # Sculpted regal classical Death Mask (starts at y=4 for crisp halo separation!)
        mask_rows: dict[int, tuple[tuple[int, int], ...]] = {
            3: ((6, 9),),
            4: ((4, 11),),
            5: ((3, 12),),
            6: ((3, 12),),
            7: ((3, 12),),
            8: ((3, 12),),
            9: ((3, 12),),
            10: ((4, 11),),
            11: ((4, 11),),
            12: ((5, 10),),
            13: ((6, 9),),
        }

        def mask_col(x, y):
            # Chiseled central nose bridge (lit left, shadowed right)
            if x == 7 and 5 <= y <= 8:
                return R_ANTIQUE_GOLD[0]
            if x == 8 and 5 <= y <= 8:
                return R_ANTIQUE_GOLD[2]
            if x in (3, 12):
                return R_ANTIQUE_GOLD[2 if (x == 3 and y <= 7) else 3]
            if y == 3:
                return R_ANTIQUE_GOLD[1 if x <= 7 else 2]
            if y == 4:
                return R_ANTIQUE_GOLD[0 if x <= 7 else 1]
            # Sculpted high cheekbones beneath eyes
            if y == 8 and x in (4, 5, 10, 11):
                return R_ANTIQUE_GOLD[0 if x <= 5 else 2]
            if y == 9:
                return R_ANTIQUE_GOLD[1 if x <= 6 else (3 if x in (7, 8) else 2)]
            if y >= 12:
                return R_ANTIQUE_GOLD[2 if x <= 7 else 3]
            return R_ANTIQUE_GOLD[1 if x <= 7 else 2]

        _draw_mask(im, mask_rows, mask_col)
        # Emerald laurel wreath sweeping cleanly along upper temples
        pset(im, 4, 4, R_LAUREL[0])
        pset(im, 5, 4, R_LAUREL[1])
        pset(im, 10, 4, R_LAUREL[1])
        pset(im, 11, 4, R_LAUREL[2])
        pset(im, 3, 5, R_LAUREL[1])
        pset(im, 4, 5, R_LAUREL[0])
        pset(im, 11, 5, R_LAUREL[1])
        pset(im, 12, 5, R_LAUREL[2])
        # Glowing crimson Blood-Drop brow gem
        pset(im, 7, 3, C_BLOOD_CORE)
        pset(im, 8, 3, C_BLOOD_HI)
        pset(im, 7, 4, C_BLOOD_HI)
        pset(im, 8, 4, R_CRIMSON[1])
        pset(im, 7, 5, R_CRIMSON[1])
        pset(im, 8, 5, R_CRIMSON[2])
        # Stern angular recessed eye sockets (angled inward — fierce, NOT cartoon!)
        pset(im, 4, 6, R_ANTIQUE_GOLD[3])
        pset(im, 5, 6, R_ANTIQUE_GOLD[4])
        pset(im, 6, 6, R_ANTIQUE_GOLD[4])
        pset(im, 9, 6, R_ANTIQUE_GOLD[4])
        pset(im, 10, 6, R_ANTIQUE_GOLD[4])
        pset(im, 11, 6, R_ANTIQUE_GOLD[3])
        pset(im, 4, 7, R_ANTIQUE_GOLD[4])
        pset(im, 5, 7, C_VOID)
        pset(im, 6, 7, C_BLOOD_HI)
        pset(im, 9, 7, C_BLOOD_HI)
        pset(im, 10, 7, C_VOID)
        pset(im, 11, 7, R_ANTIQUE_GOLD[4])
        # Subtle chiseled philtrum / stern thin mask mouth line
        for x in (6, 7, 8, 9):
            pset(im, x, 10, R_ANTIQUE_GOLD[4])
        pset(im, 5, 11, R_ANTIQUE_GOLD[3])
        pset(im, 10, 11, R_ANTIQUE_GOLD[3])
        pset(im, 7, 12, R_ANTIQUE_GOLD[0])
        pset(im, 8, 12, R_ANTIQUE_GOLD[2])
        pset(im, 7, 13, R_CRIMSON[1])
        pset(im, 8, 13, R_CRIMSON[2])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Flared gold + crimson pauldrons with ivory wingtips at crown
            if y == 2:
                return R_IVORY[0 if x <= 5 else 1] if x in (2, 13) else R_ANTIQUE_GOLD[0 if x <= 5 else 1]
            if y == 3 and x in (1, 14):
                return R_IVORY[0 if x == 1 else 1]
            if y in (4, 5) and x in (1, 2, 13, 14):
                return R_CRIMSON[0 if x <= 2 else 2] if (y == 5 and x in (1, 14)) else R_ANTIQUE_GOLD[0 if x <= 2 else 2]
            if y == 6 and x in (1, 2, 13, 14):
                return R_CRIMSON[1 if x <= 2 else 2]
            if y in (7, 8) and x in (1, 2, 13, 14):
                return R_ANTIQUE_GOLD[1 if x <= 2 else 3]
            if y == 9 and x in (1, 2, 13, 14):
                return R_CRIMSON[2 if x <= 2 else 3]
            # Sculpted crimson waist belt & gold buckle
            if y == 9:
                return R_ANTIQUE_GOLD[0 if x in (7, 8) else 1] if x in (6, 7, 8, 9) else R_CRIMSON[1 if x <= 5 else 2]
            # Crimson & ivory tabard lower skirt
            if y >= 10:
                if x in (6, 7, 8, 9):
                    return R_IVORY[1 if x <= 7 else 2] if y == 13 else R_CRIMSON[1 if x <= 7 else 2]
                return R_ANTIQUE_GOLD[1 if x <= 5 else 3]
            # Sculpted gold pectoral/ab ribs
            if y == 8 and x in (5, 10):
                return R_ANTIQUE_GOLD[3]
            return R_ANTIQUE_GOLD[_chest_bevel_stop(x, y)]

        _draw_mask(im, PLATE_CHEST_ROWS, body)
        # Emerald laurel neck collar
        put_sym(im, 5, 3, R_LAUREL[1])
        put_sym(im, 6, 3, R_LAUREL[0])
        pset(im, 7, 3, R_CRIMSON[3])
        pset(im, 8, 3, R_CRIMSON[3])
        # Bright white-feathered winged crimson Blood-Drop spanning upper chest!
        for wx, wy, st in (
            (3, 4, 0), (4, 4, 0), (5, 4, 0), (6, 5, 1),
            (4, 5, 0), (5, 5, 1), (5, 6, 1),
        ):
            put_sym(im, wx, wy, R_IVORY[st])
        # Central crimson Blood-Drop gem
        pset(im, 7, 4, C_BLOOD_CORE)
        pset(im, 8, 4, C_BLOOD_HI)
        pset(im, 7, 5, C_BLOOD_HI)
        pset(im, 8, 5, R_CRIMSON[1])
        pset(im, 7, 6, R_CRIMSON[1])
        pset(im, 8, 6, R_CRIMSON[2])
        pset(im, 7, 7, R_CRIMSON[2])
        pset(im, 8, 7, R_CRIMSON[3])
        # Belt centerpiece blood jewel
        pset(im, 7, 9, C_BLOOD_HI)
        pset(im, 8, 9, R_ANTIQUE_GOLD[0])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_ANTIQUE_GOLD[0 if (lx == 7 and not is_right) else (1 if not is_right else 2)]
            if lx >= 6:
                return R_IVORY[0 if not is_right else 1]
            return R_CRIMSON[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if y == 8:
                return C_BLOOD_HI if lx == 4 else R_ANTIQUE_GOLD[0 if not is_right else 1]
            if y == 9 and lx == 5:
                return R_CRIMSON[1 if not is_right else 2]
            if y == 13:
                return R_CRIMSON[1 if not is_right else 2]
            return R_ANTIQUE_GOLD[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: (
                R_CRIMSON[1 if not r else 2] if y == 5
                else R_ANTIQUE_GOLD[0 if (x == 4 and not r) else (1 if not r else 2)]
            ),
            lambda x, y, r: (
                C_BLOOD_HI if (y == 8 and x == 4)
                else R_ANTIQUE_GOLD[(0 if x == 4 else (1 if x == 3 else 2)) if not r else (1 if x == 4 else 3)]
            ),
            lambda x, y, r: R_ANTIQUE_GOLD[0 if (x <= 2 and not r) else (1 if not r else 2)],
            R_BLACK_IRON[4],
            heavy=True,
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "dreadnought_paragon")


def make_bloodsand_champion():
    """Sleek dark Alcides shroud + crimson scarred muscular torso + diagonal silver chain."""
    def draw_helm(im: Image.Image):
        _draw_sculpted_hood(im, R_SHROUD, trim_col=R_SHROUD[3], trim_hi=R_SHROUD[1])
        # Subtle flowing side-hair/cowl contour draping lower neck
        put_sym(im, 2, 10, R_SHROUD[2])
        put_sym(im, 3, 12, R_SHROUD[2])
        # Forged silver brow chain glint
        pset(im, 5, 4, R_CHAIN[2])
        pset(im, 6, 4, R_CHAIN[1])
        pset(im, 9, 4, R_CHAIN[1])
        pset(im, 10, 4, R_CHAIN[2])
        # Fierce slanted ember eyes
        pset(im, 6, 7, C_EMBER_EYE_CORE)
        pset(im, 9, 7, C_EMBER_EYE_CORE)
        pset(im, 5, 7, C_EMBER_EYE_MID)
        pset(im, 10, 7, C_EMBER_EYE_MID)
        pset(im, 6, 8, C_EMBER_EYE_HI)
        pset(im, 9, 8, C_EMBER_EYE_HI)
        # Bronze-gold throat rim
        for x in range(5, 11):
            pset(im, x, 12, R_PELT[3 if x in (5, 10) else 2])
        for x in range(6, 10):
            pset(im, x, 13, R_SHROUD[3])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Dark shroud draped over shoulders & outer sleeves
            if y == 2:
                return R_SHROUD[1 if x <= 5 else 2]
            if x <= 2 or x >= 13:
                return R_SHROUD[1 if (x <= 2 and y <= 5) else (2 if y <= 7 else 3)]
            if y == 3 and x in (3, 4, 11, 12):
                return R_SHROUD[1 if x <= 4 else 2]
            # Bronze-gold sash waist belt & dark hakama skirt
            if y == 9:
                return R_PELT[1 if x in (7, 8) else (2 if x <= 6 else 3)]
            if y >= 10:
                return R_SHROUD[1 if x in (5, 10) else (2 if x <= 7 else 3)]
            # Muscular crimson torso with center sternum shadow & pec curve
            if y == 7 and x in (5, 6, 9, 10):
                return R_SCAR_SKIN[3]
            if x in (7, 8) and y >= 6:
                return R_SCAR_SKIN[2]
            return R_SCAR_SKIN[0 if (x in (5, 6) and y == 4) else (1 if x <= 7 else 2)]

        _draw_mask(im, SURCOAT_CHEST_ROWS, body)
        _add_collar_shadow(im, R_SHROUD[2])
        # Branching white starburst scar on chest
        pset(im, 7, 5, C_SCAR_CORE)
        pset(im, 8, 5, C_SCAR_CORE)
        pset(im, 7, 6, C_SCAR_HI)
        pset(im, 8, 6, C_SCAR_HI)
        # Bold diagonal forged silver chain crossing torso
        for i, (cx, cy) in enumerate(((2, 3), (3, 4), (4, 5), (5, 6), (6, 7), (7, 8), (8, 9))):
            pset(im, cx, cy, R_CHAIN[0 if i % 2 == 0 else 1])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_PELT[1 if not is_right else 2]
            if y == 3 and lx == 7:
                return R_CHAIN[0]
            return R_SHROUD[2 if not is_right else 3]

        def leg(lx, y, is_right):
            if y == 7 and lx == 4:
                return R_CHAIN[0 if not is_right else 1]
            if y == 13:
                return R_SHROUD[1 if not is_right else 2]
            return R_SHROUD[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_SCAR_SKIN[2 if not r else 3] if y == 5 else R_SHROUD[1 if not r else 2],
            lambda x, y, r: R_CHAIN[1 if not r else 2] if y == 8 else R_SHROUD[1 if (x == 4 and not r) else 2],
            lambda x, y, r: R_SHROUD[1 if (x <= 3 and not r) else 2],
            R_SHROUD[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "bloodsand_champion")


def make_crimson_paragon():
    """Alcides shroud with blazing ember eyes + golden Nemean lion pelt mantle + double silver chains."""
    def draw_helm(im: Image.Image):
        _draw_sculpted_hood(im, R_SHROUD, trim_col=R_PELT[2], trim_hi=R_PELT[0])
        put_sym(im, 2, 11, R_PELT[3])
        put_sym(im, 3, 12, R_PELT[2])
        # Golden lion-mane crest glint & silver brow chain
        pset(im, 7, 2, R_PELT[0])
        pset(im, 8, 2, R_PELT[1])
        pset(im, 5, 4, R_CHAIN[0])
        pset(im, 6, 4, R_CHAIN[1])
        pset(im, 9, 4, R_CHAIN[1])
        pset(im, 10, 4, R_CHAIN[0])
        # Blazing fierce slanted ember eyes
        pset(im, 5, 6, C_EMBER_EYE_HI)
        pset(im, 10, 6, C_EMBER_EYE_HI)
        pset(im, 6, 7, C_EMBER_EYE_CORE)
        pset(im, 9, 7, C_EMBER_EYE_CORE)
        pset(im, 5, 7, C_EMBER_EYE_HI)
        pset(im, 10, 7, C_EMBER_EYE_HI)
        pset(im, 6, 8, C_EMBER_EYE_MID)
        pset(im, 9, 8, C_EMBER_EYE_MID)
        # Layered golden Nemean pelt fur rim across throat
        for x in range(4, 12):
            pset(im, x, 12, R_PELT[0 if x in (5, 7, 10) else 2])
        for x in range(5, 11):
            pset(im, x, 13, R_PELT[2 if x in (6, 9) else 3])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Golden Nemean lion pelt draped richly across BOTH shoulders & left/right sleeves
            if y == 2:
                return R_PELT[0 if x <= 5 else 1]
            if y == 3 and (x <= 5 or x >= 10):
                return R_PELT[0 if x in (2, 3, 11) else 1]
            if y == 4 and (x <= 4 or x >= 11):
                return R_PELT[0 if x in (1, 2, 12) else 1]
            if y in (5, 6) and (x <= 2 or x >= 13):
                return R_PELT[1 if (x <= 2 or y == 5) else 2]
            if y in (7, 8, 9) and (x <= 2 or x >= 13):
                return R_SHROUD[2 if x <= 2 else 3]
            if y == 9:
                return R_PELT[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            if y >= 10:
                return R_SHROUD[1 if x in (5, 10) else (2 if x <= 7 else 3)]
            if y == 7 and x in (5, 6, 9, 10):
                return R_SCAR_SKIN[3]
            return R_SCAR_SKIN[0 if (x in (5, 6) and y == 4) else (1 if x <= 7 else 2)]

        _draw_mask(im, SURCOAT_CHEST_ROWS, body)
        _add_collar_shadow(im, R_PELT[3])
        # Branching white starburst scar on crimson chest
        pset(im, 7, 5, C_SCAR_CORE)
        pset(im, 8, 5, C_SCAR_CORE)
        pset(im, 7, 6, C_SCAR_HI)
        pset(im, 8, 6, C_SCAR_HI)
        # Bold crossed double forged silver chains framing chest
        for i, (cx, cy) in enumerate(((3, 4), (4, 5), (5, 6), (6, 7), (7, 8))):
            pset(im, cx, cy, R_CHAIN[0 if i % 2 == 0 else 1])
            pset(im, 15 - cx, cy, R_CHAIN[0 if i % 2 == 0 else 1])
        pset(im, 7, 9, R_CHAIN[0])
        pset(im, 8, 9, R_CHAIN[0])
        # Pelt mane tip hanging softly down right sleeve
        pset(im, 13, 6, R_PELT[0])
        pset(im, 14, 7, R_PELT[1])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_PELT[0 if (lx == 7 and not is_right) else 1]
            if y == 3 and lx == 7:
                return R_CHAIN[0]
            return R_SHROUD[2 if not is_right else 3]

        def leg(lx, y, is_right):
            if y in (6, 9) and lx == 4:
                return R_CHAIN[0 if not is_right else 1]
            if y == 13:
                return R_PELT[0 if not is_right else 1]
            return R_SHROUD[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_PELT[0 if (y == 5 and not r) else 1],
            lambda x, y, r: R_CHAIN[0 if not r else 1] if y == 8 else R_SHROUD[1 if (x == 4 and not r) else 2],
            lambda x, y, r: R_PELT[1 if x <= 2 else 2] if y == 12 else R_SHROUD[1 if not r else 2],
            R_SHROUD[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, "crimson_paragon")


# ==============================================================================
# 2. MAGE ENDGAME (10 sets = 40 icons)
# ==============================================================================

def make_cryo_set(tier_id: str, is_t2: bool):
    """frostweaver (T1) / glacial_paragon (T2): peaked fur-lined cryo cowl + flared winter mage robe."""
    cloth = R_FROST_BLUE if is_t2 else R_FROST_NAVY

    def draw_helm(im: Image.Image):
        _draw_sculpted_hood(im, cloth, trim_col=R_FUR[1], trim_hi=R_FUR[0])
        # Fluffed snow-white fur cheek tufts flaring slightly wider
        put_sym(im, 2, 10, R_FUR[1 if is_t2 else 2])
        put_sym(im, 3, 12, R_FUR[1])
        for x in range(5, 11):
            pset(im, x, 12, R_FUR[0 if x in (6, 9) else 1])
        # Ice-glow eyes inside deep hood shadow
        pset(im, 6, 7, C_ICE_CORE if is_t2 else C_ICE_HI)
        pset(im, 9, 7, C_ICE_CORE if is_t2 else C_ICE_HI)
        if is_t2:
            # Regal 3-point frosted ice & gold crown crowning the hood peak
            pset(im, 4, 2, R_SILVER[0])
            pset(im, 4, 3, C_ICE_HI)
            pset(im, 7, 1, C_ICE_CORE)
            pset(im, 8, 1, C_ICE_HI)
            pset(im, 7, 2, R_ANTIQUE_GOLD[0])
            pset(im, 8, 2, R_ANTIQUE_GOLD[1])
            pset(im, 11, 2, R_SILVER[0])
            pset(im, 11, 3, C_ICE_HI)
            pset(im, 6, 8, C_ICE_MID)
            pset(im, 9, 8, C_ICE_MID)
            pset(im, 7, 12, R_ANTIQUE_GOLD[0])
            pset(im, 8, 12, R_ANTIQUE_GOLD[1])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Thick sculpted snow-white wolf-fur shoulder mantle
            if y == 2:
                return R_FUR[0 if x <= 5 else 1]
            if y == 3 and (x <= 5 or x >= 10):
                return R_FUR[0 if x <= 4 else 1]
            if y == 4 and (x <= 4 or x >= 11):
                return R_FUR[1 if x <= 4 else 2]
            if y == 8 and (x <= 2 or x >= 13):
                return R_FUR[1 if x <= 2 else 2]
            # Waist belt
            if y == 9:
                if x in (7, 8):
                    return R_ANTIQUE_GOLD[0] if is_t2 else R_SILVER[0]
                return R_SILVER[1 if x <= 6 else 2]
            # Flared fur-trimmed lower robe hem
            if y == 13:
                return R_FUR[0 if is_t2 else 1]
            # Central vertical silver trim panel
            if x in (7, 8) and y >= 5:
                return R_SILVER[1 if x == 7 else 2]
            return cloth[_chest_bevel_stop(x, y)]

        _draw_mask(im, ROBE_CHEST_ROWS, body)
        _add_collar_shadow(im, cloth[3])
        # Faceted glowing ice-crystal brooch
        pset(im, 7, 5, C_ICE_CORE)
        pset(im, 8, 5, C_ICE_HI)
        pset(im, 7, 6, C_ICE_HI)
        pset(im, 8, 6, C_ICE_MID)
        if is_t2:
            put_sym(im, 2, 2, R_ANTIQUE_GOLD[0])
            put_sym(im, 3, 3, C_ICE_HI)
            pset(im, 7, 7, C_ICE_MID)
            pset(im, 8, 7, C_ICE_MID)
            put_sym(im, 4, 12, C_ICE_HI)

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                if is_t2 and lx == 7:
                    return R_ANTIQUE_GOLD[0]
                return R_SILVER[0 if (lx == 7 or not is_right) else 2]
            return cloth[2 if not is_right else 3]

        def leg(lx, y, is_right):
            if y == 8 and lx == 4:
                return C_ICE_CORE if is_t2 else C_ICE_HI
            if y == 13:
                return R_FUR[0 if is_t2 else 1]
            return cloth[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_FUR[0 if (y == 5 and not r) else 1],
            lambda x, y, r: (
                C_ICE_HI if (is_t2 and y == 8 and x == 4)
                else cloth[(0 if x == 4 else 2) if not r else 2]
            ),
            lambda x, y, r: (C_ICE_HI if (is_t2 and x <= 2) else R_SILVER[1 if not r else 2]),
            cloth[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_healer_set(tier_id: str, is_t2: bool):
    """dawnweaver (T1) / celestial_paragon (T2): draped ivory & plum priestly hood + halo on T2."""
    def draw_helm(im: Image.Image):
        if is_t2:
            # Separated floating arched Sun Halo crowning the hood
            for x in (5, 6, 7, 8, 9, 10):
                pset(im, x, 1, C_SUN_CORE if x in (7, 8) else R_SUN_GOLD[0])
            pset(im, 3, 2, R_SUN_GOLD[1])
            pset(im, 12, 2, R_SUN_GOLD[2])
            pset(im, 2, 3, R_SUN_GOLD[2])
            pset(im, 13, 3, R_SUN_GOLD[2])
            # Lower hood crown cleanly to keep crisp transparent gap at y=2
            hood = {k: v for k, v in HOOD_ROWS.items() if k >= 3}
            hood[3] = ((6, 9),)
        else:
            hood = HOOD_ROWS

        def hood_col(x, y):
            if (5 <= x <= 10 and 6 <= y <= 10) or (6 <= x <= 9 and y == 5):
                return C_VOID
            if (y == 5 and x in (5, 10)) or (6 <= y <= 10 and x in (5, 10)):
                return R_PLUM[3]
            if (y == 4 and 5 <= x <= 10) or (y == 5 and x in (4, 11)) or (6 <= y <= 11 and x in (4, 11)):
                return R_SUN_GOLD[0 if (y <= 5 and x <= 8) else 2]
            if y <= 4:
                return R_IVORY[0 if x <= 7 else 1]
            if x <= 3:
                return R_IVORY[1 if y <= 9 else 2]
            if x >= 12:
                return R_IVORY[2 if y <= 9 else 3]
            return R_IVORY[2]

        _draw_mask(im, hood, hood_col)
        # Antique-gold priestly brow circlet + sun gem
        for x in range(5, 11):
            pset(im, x, 5 if is_t2 else 4, R_SUN_GOLD[0 if x in (7, 8) else 2])
        pset(im, 7, 5 if is_t2 else 4, C_SUN_CORE if is_t2 else C_SUN_HI)
        pset(im, 8, 5 if is_t2 else 4, C_SUN_HI)
        # Draped plum/gold collar stole at bottom
        for x in range(5, 11):
            pset(im, x, 12, R_PLUM[1 if x in (6, 7, 8, 9) else 2])
        pset(im, 7, 13, R_SUN_GOLD[0])
        pset(im, 8, 13, R_SUN_GOLD[1])
        if is_t2:
            pset(im, 6, 8, C_SUN_CORE)
            pset(im, 9, 8, C_SUN_CORE)

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Flared ivory priestly mantle with gold-trimmed epaulettes
            if y == 2:
                return R_SUN_GOLD[0 if x <= 5 else 1]
            if y == 3 and x in (1, 14):
                return R_SUN_GOLD[1]
            if y == 9 and x in (1, 2, 13, 14):
                return R_SUN_GOLD[1 if x <= 2 else 2]
            if y == 9:
                return R_SUN_GOLD[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            # Royal plum shoulder mantle / center stole & ivory flared robe
            if y in (4, 5, 6) and x in (5, 6, 9, 10):
                return R_PLUM[1 if x <= 6 else 2]
            if y >= 10 and x in (6, 7, 8, 9):
                return R_PLUM[1 if x <= 7 else 2]
            if y == 13:
                return R_SUN_GOLD[0 if (is_t2 and x in (6, 9)) else 1]
            return R_IVORY[_chest_bevel_stop(x, y)]

        _draw_mask(im, ROBE_CHEST_ROWS, body)
        _add_collar_shadow(im, R_PLUM[3])
        # Luminous gold stole & sun cross emblem
        for y in (4, 5, 6, 7, 8):
            pset(im, 7, y, R_SUN_GOLD[0 if y in (5, 6) else 1])
            pset(im, 8, y, R_SUN_GOLD[1 if y in (5, 6) else 2])
        put_sym(im, 6, 5, R_SUN_GOLD[0])
        if is_t2:
            pset(im, 7, 5, C_SUN_CORE)
            pset(im, 8, 5, C_SUN_HI)
            pset(im, 7, 9, C_SUN_CORE)
            put_sym(im, 2, 4, R_SUN_GOLD[0])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_SUN_GOLD[0 if (lx == 7 and not is_right) else 1]
            return R_PLUM[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if lx == 6:
                return R_PLUM[1 if not is_right else 2]
            if y == 13:
                return C_SUN_HI if is_t2 else R_SUN_GOLD[1]
            if y == 8 and lx == 4 and is_t2:
                return R_SUN_GOLD[0]
            return R_IVORY[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_PLUM[1 if not r else 2] if y == 5 else R_SUN_GOLD[0 if not r else 1],
            lambda x, y, r: (
                C_SUN_HI if (is_t2 and y == 8 and x == 4)
                else R_IVORY[0 if (x == 4 and not r) else (1 if not r else 2)]
            ),
            lambda x, y, r: R_SUN_GOLD[0 if (is_t2 and x <= 2) else (1 if not r else 2)],
            R_SUN_GOLD[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_electro_set(tier_id: str, is_t2: bool):
    """stormweaver (T1) / high_voltage_paragon (T2): sculpted bent pointed lightning hat + flared storm coat."""
    robe = R_STORM_DARK if is_t2 else R_STORM_INDIGO

    def draw_helm(im: Image.Image):
        # Sweeping bent pointed wizard hat (iconic curved spire leaning slightly right!)
        hat_rows: dict[int, tuple[tuple[int, int], ...]] = {
            1: ((9, 11),),
            2: ((7, 10),),
            3: ((6, 9),),
            4: ((5, 10),),
            5: ((5, 10),),
            6: ((4, 11),),
            7: ((3, 12),),
            8: ((1, 14),),
            9: ((2, 13),),
            10: ((4, 11),),
            11: ((5, 10),),
            12: ((6, 9),),
        }

        def hat_col(x, y):
            if y >= 10:
                return C_VOID
            if y == 9:
                return robe[3]
            if y == 8:
                if x in (1, 14):
                    return C_ZAP_HI if is_t2 else R_SILVER[1]
                return robe[1 if x in (3, 4, 5) else 2]
            if y == 7:
                return R_SILVER[0 if x <= 7 else 2]
            if y <= 3:
                return robe[0 if x <= 8 else 2]
            return robe[1 if x <= 6 else (2 if x <= 9 else 3)]

        _draw_mask(im, hat_rows, hat_col)
        # Glowing cyan storm crystal hatband brooch
        pset(im, 7, 7, C_ZAP_CORE)
        pset(im, 8, 7, C_ZAP_HI)
        if is_t2:
            # Electric lightning runes crackling on spire & sweeping brim + glowing eyes
            pset(im, 10, 1, C_ZAP_CORE)
            pset(im, 7, 3, C_ZAP_HI)
            pset(im, 6, 4, C_ZAP_CORE)
            pset(im, 6, 10, C_ZAP_CORE)
            pset(im, 9, 10, C_ZAP_CORE)
        else:
            pset(im, 7, 8, C_ZAP_HI)

    def draw_chest(im: Image.Image):
        def body(x, y):
            if y == 2:
                return R_SILVER[0 if x <= 5 else 1] if x in (2, 3, 12, 13) else robe[0]
            if y == 3 and x in (1, 14):
                return C_ZAP_HI if is_t2 else R_SILVER[1]
            if y == 8 and (x <= 2 or x >= 13):
                return R_VIOLET_TRIM[1 if x <= 2 else 2]
            if y == 9:
                return R_SILVER[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            if y <= 7 and x in (6, 9):
                return R_VIOLET_TRIM[0 if x == 6 else 2]
            if y == 13:
                return R_SILVER[1 if x <= 6 else 2]
            return robe[_chest_bevel_stop(x, y)]

        _draw_mask(im, ROBE_CHEST_ROWS, body)
        _add_collar_shadow(im, robe[3])
        # Glowing faceted storm crystal brooch
        pset(im, 7, 5, C_ZAP_CORE)
        pset(im, 8, 5, C_ZAP_HI)
        pset(im, 7, 6, C_ZAP_HI)
        pset(im, 8, 6, C_ZAP_MID)
        if is_t2:
            put_sym(im, 4, 4, C_ZAP_HI)
            pset(im, 7, 9, C_ZAP_CORE)
            pset(im, 8, 9, C_ZAP_HI)

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_SILVER[0 if (lx == 7 and not is_right) else 1]
            return R_VIOLET_TRIM[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if is_t2 and lx == 4 and y in (7, 8, 9):
                return C_ZAP_CORE if y == 8 else C_ZAP_MID
            if not is_t2 and lx == 4 and y == 8:
                return C_ZAP_HI
            if y == 13:
                return R_SILVER[1 if not is_right else 2]
            return robe[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_SILVER[0 if (y == 5 and not r) else 1],
            lambda x, y, r: (
                C_ZAP_HI if (is_t2 and y in (8, 9) and x == 4)
                else robe[0 if (x == 4 and not r) else 2]
            ),
            lambda x, y, r: (C_ZAP_HI if (is_t2 and x == 1) else R_SILVER[1 if not r else 2]),
            robe[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_pyro_set(tier_id: str, is_t2: bool):
    """cinderweaver (T1) / infernal_paragon (T2): steampunk ember-brass wizard hat + crimson/charcoal coat."""
    def draw_helm(im: Image.Image):
        hat_rows: dict[int, tuple[tuple[int, int], ...]] = {
            1: ((6, 7),),
            2: ((5, 8),),
            3: ((5, 9),),
            4: ((4, 10),),
            5: ((4, 10),),
            6: ((4, 11),),
            7: ((3, 12),),
            8: ((1, 14),),
            9: ((2, 13),),
            10: ((4, 11),),
            11: ((5, 10),),
            12: ((6, 9),),
        }

        def hat_col(x, y):
            if y >= 10:
                return C_VOID
            if y == 9:
                return R_BRASS[2] if x in (2, 13) else R_VELVET[3]
            if y == 8:
                return R_BRASS[0 if x == 1 else 1] if x in (1, 14) else R_VELVET[1 if x <= 6 else 2]
            if y == 7:
                return R_CRIMSON[0 if x <= 7 else 2]
            return R_VELVET[0 if (x <= 6 and y <= 4) else (1 if x <= 6 else (2 if x <= 9 else 3))]

        _draw_mask(im, hat_rows, hat_col)
        if is_t2:
            # Iconic steampunk brass goggles with glowing magma lenses perched ON hatband!
            for gx in (5, 9):
                pset(im, gx, 6, R_BRASS[0])
                pset(im, gx + 1, 6, C_MAGMA_CORE)
                pset(im, gx, 7, C_MAGMA_HI)
                pset(im, gx + 1, 7, R_BRASS[1])
            # Tiny brass steam pipe vent on right side crown
            pset(im, 11, 5, R_BRASS[1])
            pset(im, 12, 4, R_BRASS[0])
            pset(im, 12, 3, C_MAGMA_HI)
            pset(im, 6, 10, C_MAGMA_CORE)
            pset(im, 9, 10, C_MAGMA_CORE)
        else:
            pset(im, 7, 7, R_BRASS[0])
            pset(im, 8, 7, C_MAGMA_HI)
            pset(im, 6, 10, C_MAGMA_MID)
            pset(im, 9, 10, C_MAGMA_MID)

    def draw_chest(im: Image.Image):
        def body(x, y):
            if y == 2:
                return R_BRASS[0 if x <= 5 else 1] if (is_t2 or x in (2, 13)) else R_VELVET[0]
            if y == 3 and x in (1, 14):
                return R_BRASS[0 if x == 1 else 2]
            if y == 8 and (x <= 2 or x >= 13):
                return R_BRASS[1 if x <= 2 else 2]
            if y == 9:
                return R_BRASS[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            # Crimson Victorian waistcoat panels framing magma core
            if 4 <= y <= 8 and x in (5, 6, 7, 8, 9, 10):
                return R_CRIMSON[1 if x <= 7 else 2]
            if y >= 10 and x in (6, 7, 8, 9):
                return R_CRIMSON[2 if x <= 7 else 3]
            if y == 13:
                return R_BRASS[1 if x <= 6 else 2]
            return R_VELVET[_chest_bevel_stop(x, y)]

        _draw_mask(im, ROBE_CHEST_ROWS, body)
        _add_collar_shadow(im, R_CRIMSON[3])
        # Brass waistcoat buttons & octagonal glowing ember/magma core
        put_sym(im, 5, 5, R_BRASS[0])
        put_sym(im, 5, 7, R_BRASS[1])
        pset(im, 7, 5, C_MAGMA_CORE if is_t2 else R_BRASS[0])
        pset(im, 8, 5, C_MAGMA_HI if is_t2 else R_BRASS[1])
        pset(im, 7, 6, C_MAGMA_CORE)
        pset(im, 8, 6, C_MAGMA_HI)
        if is_t2:
            pset(im, 7, 7, C_MAGMA_MID)
            pset(im, 8, 7, C_MAGMA_MID)
            put_sym(im, 2, 4, R_COPPER[0])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_BRASS[0 if (lx == 7 and not is_right) else 1]
            return R_OXBLOOD[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if lx == 3:
                return R_CRIMSON[1 if not is_right else 2]
            if is_t2 and y == 8 and lx == 4:
                return C_MAGMA_HI
            if y == 13:
                return R_BRASS[1 if not is_right else 2]
            return R_VELVET[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_BRASS[0 if (y == 5 and not r) else 1],
            lambda x, y, r: (
                C_MAGMA_CORE if (is_t2 and y == 8 and x == 4)
                else R_OXBLOOD[1 if (x == 4 and not r) else 2]
            ),
            lambda x, y, r: R_COPPER[0 if (x <= 2 and not r) else (1 if not r else 2)],
            R_VELVET[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_alchemist_set(tier_id: str, is_t2: bool):
    """venomweaver (T1) / plague_paragon (T2): wide plague hat + curved bone/brass beak + green vials."""
    def draw_helm(im: Image.Image):
        # Sweeping plague-doctor hat crown & angled brim (y=2..5)
        for x in (4, 5, 6, 7, 8, 9, 10):
            pset(im, x, 2, R_MOSS[0 if x <= 6 else 2])
        for x in (3, 4, 5, 6, 7, 8, 9, 10, 11):
            pset(im, x, 3, R_MOSS[1 if x <= 6 else 2])
        for x in (3, 4, 5, 6, 7, 8, 9, 10, 11):
            band = R_BRASS if is_t2 else R_ALCH_PLUM
            pset(im, x, 4, band[0 if x in (5, 6) else 2])
        for x in range(1, 14):
            pset(im, x, 5, R_MOSS[2 if x in (1, 13) else 3])
        # Hooded dark head + sculpted bone plague mask
        for y in range(6, 12):
            for x in range(3, 10):
                if y == 11 and x in (3, 9):
                    continue
                if x <= 5:
                    pset(im, x, y, R_MOSS[2] if y < 10 else R_ALCH_PLUM[3])
                else:
                    pset(im, x, y, R_MASK_BONE[0 if (y <= 7 and x == 6) else (1 if y <= 9 else 2)])
        # Long dramatic curved plague-doctor beak extending right
        pset(im, 10, 8, R_MASK_BONE[0])
        pset(im, 11, 8, R_MASK_BONE[1])
        pset(im, 10, 9, R_MASK_BONE[1])
        pset(im, 11, 9, R_BRASS[0] if is_t2 else R_MASK_BONE[2])
        pset(im, 12, 9, R_BRASS[1] if is_t2 else R_MASK_BONE[2])
        pset(im, 12, 10, R_BRASS[2] if is_t2 else R_MASK_BONE[3])
        pset(im, 13, 10, R_BRASS[2] if is_t2 else R_MASK_BONE[3])
        pset(im, 14, 11, R_BRASS[3] if is_t2 else R_MASK_BONE[4])
        # Crisp circular emerald glass lens eye
        pset(im, 7, 7, C_VENOM_CORE if is_t2 else R_BRASS[1])
        pset(im, 8, 7, C_VENOM_HI if is_t2 else C_VENOM_MID)
        pset(im, 7, 8, C_VENOM_MID if is_t2 else R_MASK_BONE[2])
        # Layered plum/moss throat scarf collar
        for x in range(4, 10):
            pset(im, x, 12, R_BRASS[1] if (is_t2 and x == 7) else R_ALCH_PLUM[1 if x <= 6 else 2])
        for x in range(5, 9):
            pset(im, x, 13, R_MOSS[3])

    def draw_chest(im: Image.Image):
        def body(x, y):
            if y == 2:
                return R_BRASS[0 if x <= 5 else 1] if is_t2 else R_LEATHER[0 if x <= 5 else 1]
            if y == 3 and x in (1, 14):
                return R_BRASS[1] if is_t2 else R_LEATHER[1]
            if y == 8 and (x <= 2 or x >= 13):
                return R_LEATHER[1 if x <= 2 else 2]
            if y == 9:
                return R_BRASS[0 if x in (7, 8) else (1 if x <= 6 else 2)]
            if x in (7, 8) and y <= 8:
                return R_ALCH_PLUM[1 if (is_t2 and x == 7) else 2]
            if y == 13:
                return R_BRASS[1 if is_t2 else 3]
            return R_MOSS[_chest_bevel_stop(x, y)]

        _draw_mask(im, ROBE_CHEST_ROWS, body)
        _add_collar_shadow(im, R_ALCH_PLUM[3])
        # Diagonal leather bandolier holding crisp glowing green venom vials!
        for cx, cy in ((4, 4), (5, 5), (6, 6), (8, 7), (9, 8)):
            pset(im, cx, cy, R_LEATHER[1])
        pset(im, 5, 6, C_VENOM_CORE if is_t2 else C_VENOM_HI)
        pset(im, 5, 7, C_VENOM_MID)
        pset(im, 9, 5, C_VENOM_CORE if is_t2 else C_VENOM_HI)
        pset(im, 9, 6, C_VENOM_MID)
        if is_t2:
            put_sym(im, 3, 3, R_BRASS[0])
            pset(im, 7, 5, R_BRASS[0])
            pset(im, 8, 5, R_BRASS[1])
            put_sym(im, 4, 11, C_VENOM_HI)

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_BRASS[0 if (lx == 7 and not is_right) else 1]
            return R_LEATHER[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if lx == 6:
                return R_ALCH_PLUM[1 if not is_right else 2]
            if y == 8 and lx == 4 and is_t2:
                return R_BRASS[0]
            if y == 13:
                return R_BRASS[1 if is_t2 else 3]
            return R_MOSS[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)
        # Signature glowing green hip vial on left thigh
        pset(im, 4, 6, C_VENOM_CORE if is_t2 else C_VENOM_HI)
        pset(im, 4, 7, C_VENOM_MID)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_BRASS[0 if (is_t2 and not r) else 2],
            lambda x, y, r: (
                C_VENOM_HI if (is_t2 and y in (8, 9) and x == 4)
                else R_LEATHER[0 if (x == 4 and not r) else 2]
            ),
            lambda x, y, r: R_BRASS[1 if not r else 2],
            R_MOSS[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


# ==============================================================================
# 3. BATTLEMAGE LYNX (5 sets = 20 icons)
# ==============================================================================

def make_lynx_vanguard(tier_id: str, tier: int):
    """lynx_t1 / lynx_t2 / lynx_t3: flared hooded battlemage with crimson shawl (steel -> silver -> gold)."""
    hood = R_SLATE if tier == 1 else R_SLATE_DARK
    if tier == 1:
        trim, trim_idx = R_STEEL, 2
    elif tier == 2:
        trim, trim_idx = R_SILVER, 1
    else:
        trim, trim_idx = R_ANTIQUE_GOLD, 0

    def draw_helm(im: Image.Image):
        _draw_sculpted_hood(
            im,
            hood,
            trim_col=(trim[trim_idx] if tier >= 2 else hood[3]),
            trim_hi=(trim[0] if tier >= 2 else hood[1]),
        )
        # Metallic brow accent progressing T1 -> T2 -> T3
        if tier == 1:
            pset(im, 6, 4, R_STEEL[1])
            pset(im, 7, 4, R_STEEL[1])
            pset(im, 8, 4, R_STEEL[2])
            pset(im, 9, 4, R_STEEL[2])
        elif tier == 2:
            for x in (5, 6, 7, 8, 9, 10):
                pset(im, x, 4, R_SILVER[0 if x <= 7 else 2])
        else:
            for x in (5, 6, 7, 8, 9, 10):
                pset(im, x, 4, R_ANTIQUE_GOLD[0 if x in (6, 7, 8) else 1])
            pset(im, 7, 2, R_ANTIQUE_GOLD[0])
            pset(im, 8, 2, R_ANTIQUE_GOLD[1])
            # Fierce warm visor eyes on T3
            pset(im, 6, 7, R_ANTIQUE_GOLD[0])
            pset(im, 9, 7, R_ANTIQUE_GOLD[0])
        # Layered crimson vanguard scarf wrapping lower face & throat
        for x in range(4, 12):
            pset(im, x, 11, R_SCARLET[0 if x in (5, 6, 7) else 2])
        for x in range(5, 11):
            pset(im, x, 12, R_SCARLET[1 if x <= 7 else 3])
        pset(im, 7, 13, R_SCARLET[2])
        pset(im, 8, 13, R_SCARLET[3])

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Layered pauldron edge progression
            if y == 2:
                return trim[trim_idx] if tier >= 2 else R_STEEL[1]
            if y == 3 and x in (1, 14):
                return trim[trim_idx] if tier >= 2 else R_STEEL[2]
            if y == 9:
                return trim[trim_idx if x in (7, 8) else 2]
            if y == 8 and (x <= 2 or x >= 13):
                return trim[trim_idx] if tier >= 2 else hood[3]
            if y >= 10:
                return hood[1 if x in (5, 10) else (2 if x <= 7 else 3)]
            return hood[_chest_bevel_stop(x, y)]

        _draw_mask(im, SURCOAT_CHEST_ROWS, body)
        # Flared crimson vanguard collar shawl draping across chest shoulders
        for x in range(3, 13):
            if x not in (7, 8):
                pset(im, x, 3, R_SCARLET[0 if x <= 6 else 2])
        for x in range(4, 12):
            pset(im, x, 4, R_SCARLET[1 if x <= 6 else 2])
        for x in range(6, 10):
            pset(im, x, 5, R_SCARLET[2 if x <= 7 else 3])
        _add_collar_shadow(im, R_SCARLET[3])
        if tier >= 2:
            put_sym(im, 2, 2, trim[0])
            put_sym(im, 1, 3, trim[trim_idx])
            pset(im, 7, 5, trim[0])
            pset(im, 8, 5, trim[1])
            pset(im, 7, 6, trim[1])
            pset(im, 8, 6, trim[2])
        if tier == 3:
            put_sym(im, 5, 11, R_ANTIQUE_GOLD[0])
            put_sym(im, 4, 13, R_ANTIQUE_GOLD[1])

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return trim[trim_idx if lx == 7 else 2]
            return R_SCARLET[1 if not is_right else 2]

        def leg(lx, y, is_right):
            if y == 8 and lx == 4:
                return trim[trim_idx]
            if y == 13:
                return trim[0 if (tier == 3 and not is_right) else (1 if tier >= 2 else 3)]
            return hood[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: (
                R_SCARLET[1 if not r else 2] if (tier == 1 and y == 5)
                else trim[trim_idx if (y == 5 and not r) else 2]
            ),
            lambda x, y, r: hood[0 if (x == 4 and not r) else 2],
            lambda x, y, r: trim[trim_idx if (x <= 2 and not r) else 2],
            hood[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


def make_lynx_arcane(tier_id: str, is_gm: bool):
    """mastercrafted_lynx / grandmaster_lynx: PURE BLACK, WHITE & PURPLE ARCANE (0 red pixels!)."""
    def draw_helm(im: Image.Image):
        _draw_sculpted_hood(
            im,
            R_PLATINUM,
            trim_col=(R_ARCANE[1] if is_gm else R_OBSIDIAN[2]),
            trim_hi=(C_ARCANE_HI if is_gm else R_OBSIDIAN[1]),
        )
        # Sleek obsidian shadow trim hugging outer lower draped cowl
        put_sym(im, 2, 10, R_OBSIDIAN[1])
        put_sym(im, 2, 11, R_OBSIDIAN[2])
        put_sym(im, 3, 12, R_OBSIDIAN[2])
        # Regal obsidian collar V-wrap at chin
        for x in range(5, 11):
            pset(im, x, 12, R_OBSIDIAN[1 if x in (6, 9) else 2])
        pset(im, 7, 13, R_ARCANE[1 if is_gm else 2])
        pset(im, 8, 13, R_ARCANE[2 if is_gm else 3])
        if is_gm:
            # Dramatic pointed grandmaster crown spire & glowing violet crest
            pset(im, 7, 1, R_PLATINUM[0])
            pset(im, 8, 1, R_PLATINUM[1])
            pset(im, 7, 3, C_ARCANE_CORE)
            pset(im, 8, 3, C_ARCANE_HI)
            pset(im, 6, 4, R_ARCANE[1])
            pset(im, 9, 4, R_ARCANE[1])
            pset(im, 6, 7, C_ARCANE_CORE)
            pset(im, 9, 7, C_ARCANE_CORE)
            pset(im, 6, 8, R_ARCANE[1])
            pset(im, 9, 8, R_ARCANE[1])
        else:
            pset(im, 7, 4, R_ARCANE[1])
            pset(im, 8, 4, R_ARCANE[2])
            pset(im, 6, 7, C_ARCANE_HI)
            pset(im, 9, 7, C_ARCANE_HI)

    def draw_chest(im: Image.Image):
        def body(x, y):
            # Flared white-platinum high-collar mantle & pointed outer shoulder wings
            if y == 2:
                return R_PLATINUM[0 if x <= 5 else 1]
            if y == 3 and (x <= 5 or x >= 10):
                return R_PLATINUM[0 if x <= 4 else 1]
            if y == 4 and (x <= 4 or x >= 11):
                return R_PLATINUM[0 if x <= 2 else 1]
            if y in (5, 6) and (x <= 2 or x >= 13):
                return R_PLATINUM[1 if x <= 2 else 2]
            if y == 7 and (x <= 2 or x >= 13):
                return R_OBSIDIAN[1 if x <= 2 else 2]
            if y in (8, 9) and (x <= 2 or x >= 13):
                return R_ARCANE[1 if is_gm else 2] if y == 9 else R_PLATINUM[1 if x <= 2 else 2]
            # Platinum belt with glowing arcane diamond buckle
            if y == 9:
                return R_ARCANE[0 if is_gm else 1] if x in (7, 8) else R_PLATINUM[0 if x <= 6 else 1]
            # Split pointed duelist coat tails (platinum edges, obsidian core)
            if y >= 10:
                return R_PLATINUM[1 if x in (4, 5, 10, 11) else 2] if (y >= 12 or x in (4, 11)) else R_OBSIDIAN[2]
            # Tapered white lapels framing sleek obsidian torso
            if y == 5 and x in (5, 10):
                return R_PLATINUM[1 if x == 5 else 2]
            return R_OBSIDIAN[_chest_bevel_stop(x, y)]

        _draw_mask(im, SURCOAT_CHEST_ROWS, body)
        _add_collar_shadow(im, R_OBSIDIAN[3])
        # Signature purple arcane diamond chest emblem
        pset(im, 7, 5, C_ARCANE_CORE if is_gm else C_ARCANE_HI)
        pset(im, 8, 5, C_ARCANE_HI if is_gm else R_ARCANE[1])
        pset(im, 7, 6, R_ARCANE[1])
        pset(im, 8, 6, R_ARCANE[2])
        if is_gm:
            pset(im, 7, 7, R_ARCANE[2])
            pset(im, 8, 7, R_ARCANE[2])
            put_sym(im, 1, 4, C_ARCANE_HI)
            pset(im, 7, 9, C_ARCANE_CORE)
            pset(im, 8, 9, C_ARCANE_HI)

    def draw_legs(im: Image.Image):
        def waist(lx, y, is_right):
            if y == 2:
                return R_PLATINUM[0 if (lx == 7 and not is_right) else 1]
            return R_ARCANE[1 if is_gm else 2] if lx == 7 else R_OBSIDIAN[2]

        def leg(lx, y, is_right):
            if y == 8 and lx == 4:
                return C_ARCANE_CORE if is_gm else C_ARCANE_HI
            if y == 13:
                return R_PLATINUM[1 if not is_right else 2]
            if lx == 3 and y <= 7:
                return R_PLATINUM[0 if (is_gm and not is_right) else 1]
            return R_OBSIDIAN[_cyl_leg_stop(lx, is_right)]

        _draw_sculpted_legs(im, waist, leg)

    def draw_boots(im: Image.Image):
        _draw_sculpted_boots(
            im,
            lambda x, y, r: R_PLATINUM[0 if (is_gm and not r) else 1],
            lambda x, y, r: (
                C_ARCANE_HI if (y == 8 and x == 4)
                else R_OBSIDIAN[1 if (x == 4 and not r) else 2]
            ),
            lambda x, y, r: R_PLATINUM[0 if (x <= 2 and not r) else 2],
            R_OBSIDIAN[4],
        )

    return make_slot_icons_helper(draw_helm, draw_chest, draw_legs, draw_boots, tier_id)


# ==============================================================================
# BUILD ALL 19 SETS (76 ICONS) + CONTACT SHEET PREVIEW + VERIFICATION
# ==============================================================================

def build_all_sets() -> list[tuple[str, tuple[Image.Image, Image.Image, Image.Image, Image.Image]]]:
    return [
        # Warrior Endgame (4)
        ("ironclad_bastion", make_ironclad_bastion()),
        ("dreadnought_paragon", make_dreadnought_paragon()),
        ("bloodsand_champion", make_bloodsand_champion()),
        ("crimson_paragon", make_crimson_paragon()),
        # Mage Endgame (10)
        ("frostweaver", make_cryo_set("frostweaver", False)),
        ("glacial_paragon", make_cryo_set("glacial_paragon", True)),
        ("dawnweaver", make_healer_set("dawnweaver", False)),
        ("celestial_paragon", make_healer_set("celestial_paragon", True)),
        ("stormweaver", make_electro_set("stormweaver", False)),
        ("high_voltage_paragon", make_electro_set("high_voltage_paragon", True)),
        ("cinderweaver", make_pyro_set("cinderweaver", False)),
        ("infernal_paragon", make_pyro_set("infernal_paragon", True)),
        ("venomweaver", make_alchemist_set("venomweaver", False)),
        ("plague_paragon", make_alchemist_set("plague_paragon", True)),
        # Battlemage Lynx (5)
        ("lynx_t1", make_lynx_vanguard("lynx_t1", 1)),
        ("lynx_t2", make_lynx_vanguard("lynx_t2", 2)),
        ("lynx_t3", make_lynx_vanguard("lynx_t3", 3)),
        ("mastercrafted_lynx", make_lynx_arcane("mastercrafted_lynx", False)),
        ("grandmaster_lynx", make_lynx_arcane("grandmaster_lynx", True)),
    ]


def count_red_pixels(im: Image.Image) -> int:
    """Counts opaque reddish pixels (guards mastercrafted_lynx & grandmaster_lynx = 0 red)."""
    n = 0
    for r, g, b, a in im.get_flattened_data():
        if a > 0 and r > g + 35 and r > b + 35:
            n += 1
    return n


def save_preview(all_sets: list[tuple[str, tuple[Image.Image, ...]]]):
    bench = []
    for bname in ("blight_shroud_t1", "blight_shroud_t2"):
        imgs = tuple(Image.open(ITEM_TEX_DIR / f"{bname}_{sl}.png").convert("RGBA") for sl in SLOTS)
        bench.append((f"{bname} [REF]", imgs))

    rows = bench + all_sets
    scale = 4
    cell = 16 * scale
    pad = 6
    label_w = 190
    w = label_w + len(SLOTS) * (cell + pad) + pad
    h = 26 + len(rows) * (cell + pad) + pad + 10

    cv = Image.new("RGBA", (w, h), (32, 34, 40, 255))
    dr = ImageDraw.Draw(cv)
    for c, sl in enumerate(SLOTS):
        dr.text((label_w + c * (cell + pad) + 6, 8), sl, fill=(180, 186, 200, 255))

    y = 26
    for r, (name, imgs) in enumerate(rows):
        if r == 2:
            dr.line([(8, y + 3), (w - 8, y + 3)], fill=(120, 128, 148, 255), width=2)
            y += 10
        color = (255, 224, 140, 255) if r < 2 else (232, 234, 242, 255)
        dr.text((8, y + cell // 2 - 6), name, fill=color)
        for c, im in enumerate(imgs):
            x = label_w + c * (cell + pad)
            dr.rectangle([x - 1, y - 1, x + cell, y + cell], fill=(54, 58, 68, 255))
            cv.alpha_composite(im.resize((cell, cell), Image.NEAREST), (x, y))
        y += cell + pad

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    cv.save(PREVIEW_PATH)


def main():
    ITEM_TEX_DIR.mkdir(parents=True, exist_ok=True)
    all_sets = build_all_sets()
    count = 0
    arcane_red_px = 0
    for name, icons in all_sets:
        assert not name.startswith("blight_shroud"), "Refusing to touch blight_shroud icons!"
        for sl, icon in zip(SLOTS, icons):
            assert icon.size == (16, 16) and icon.mode == "RGBA", f"{name}_{sl}: bad size/mode {icon.size}/{icon.mode}"
            if name in ("mastercrafted_lynx", "grandmaster_lynx"):
                arcane_red_px += count_red_pixels(icon)
            out_path = ITEM_TEX_DIR / f"{name}_{sl}.png"
            icon.save(out_path)
            count += 1
        # Silhouette sanity check on chestplate: must have flared shoulders & neck cutout
        chest_px = icons[1].load()
        assert chest_px[7, 2] == C_OUTLINE or chest_px[7, 2][3] == 0, f"{name}_chestplate missing neck cutout"
        assert chest_px[1, 5][3] > 0 and chest_px[14, 5][3] > 0, f"{name}_chestplate missing flared shoulders"
    assert arcane_red_px == 0, f"Found {arcane_red_px} red pixels in arcane lynx sets!"
    save_preview(all_sets)
    print(f"[OK] Saved {count}/{len(all_sets) * 4} icons (16x16 RGBA) across {len(all_sets)} sets.")
    print(f"[OK] arcane_lynx_red_px={arcane_red_px}")
    print(f"[OK] Preview: {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
