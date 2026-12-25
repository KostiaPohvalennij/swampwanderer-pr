#!/usr/bin/env python3
"""
Generates sculpted, dark-outlined 16x16 pixel-art item icons (68 PNGs) for all 17 added armor sets
in the style of blight_shroud_t1 / blight_shroud_t2 (Assassin armor), plus a side-by-side contact sheet preview.
"""

import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import (
    ARTIFACTS_DIR,
    C_CYAN,
    C_CYAN_CORE,
    C_TRANSPARENT,
    RAMP_BRASS,
    RAMP_COPPER,
    RAMP_GRAPHITE,
    RAMP_INDIGO,
    RAMP_IRON,
    RAMP_LEATHER,
    ROOT,
)
from build_pyro_cryo_endgame_armor import (
    C_FROST_CORE,
    C_FROST_HI,
    RAMP_ASH,
    RAMP_FUR,
    RAMP_GLACIER,
    RAMP_OBSIDIAN_IRON,
    RAMP_SILVER,
)
from build_healer_alchemist_warrior_armor import (
    C_SUN_CORE,
    C_SUN_HI,
    C_VENOM_CORE,
    C_VENOM_HI,
    RAMP_DARK_PLUM,
    RAMP_GOLD,
    RAMP_MOSS,
    RAMP_PLUM,
    RAMP_WORN_STEEL,
)
from build_tank_berserk_armor import (
    C_ALCIDES_SCAR_CORE,
    C_ALCIDES_SCAR_HI,
    C_EMBER_CORE,
    C_EMBER_HI,
    C_EMBER_RED,
    C_SOLAR_CORE,
    C_SOLAR_HI,
    RAMP_ALCIDES_HAIR,
    RAMP_ALCIDES_PELT,
    RAMP_ALCIDES_SHROUD,
    RAMP_ALCIDES_SKIN,
    RAMP_ASH_FUR,
    RAMP_AURAMITE,
    RAMP_CRIMSON,
    RAMP_FORGED_STEEL,
    RAMP_IVORY,
    RAMP_LAUREL,
    RAMP_ROMAN_BRONZE,
    RAMP_SILVER_STEEL,
)

C_OUTLINE = (14, 15, 20, 255)
C_VOID = (12, 12, 16, 255)
C_SKIN_SHADOW = (48, 34, 28, 255)
ITEM_TEX_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/item"


def pset(img: Image.Image, x: int, y: int, col):
    if 0 <= x < 16 and 0 <= y < 16:
        img.putpixel((x, y), col)


def pget(img: Image.Image, x: int, y: int):
    if 0 <= x < 16 and 0 <= y < 16:
        return img.getpixel((x, y))
    return (0, 0, 0, 0)


def apply_dark_outline(img: Image.Image, outline_col=C_OUTLINE) -> Image.Image:
    """Adds a crisp 1px dark silhouette outline around all opaque pixels (blight_shroud style)."""
    out = img.copy()
    src = img.load()
    dst = out.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and src[nx, ny][3] > 0:
                        dst[x, y] = outline_col
                        break
    return out


def ramp_shade(ramp, u_norm: float, v_norm: float):
    """Picks 5-stop ramp shade biased toward top-left highlight (u_norm, v_norm in 0..1)."""
    lum = 0.55 * v_norm + 0.45 * u_norm
    idx = 0 if lum < 0.22 else (1 if lum < 0.45 else (2 if lum < 0.70 else (3 if lum < 0.88 else 4)))
    return ramp[idx]


# ------------------------------------------------------------------------------
# SCULPTED HEADPIECE TEMPLATES (all leave 1px border for outline)
# ------------------------------------------------------------------------------
def draw_hood_icon(cloth_ramp, trim_ramp, eye_col, core_col=None, tail_col=None,
                   fur=False, crown_prongs=False, halo=False, beak=False, tier2_conduit=False):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    # Sculpted Assassin hood dome (rows 4..11) + sweeping hood point on left (x=1..3)
    for y in range(4, 12):
        x0 = 2 if y == 4 else (1 if y in (5, 6) else 3)
        x1 = 12 if y <= 4 else 13
        for x in range(x0, x1):
            col = ramp_shade(cloth_ramp, (x - 1) / 12.0, (y - 4) / 7.0)
            if fur and y in (4, 5) and x in (4, 5, 10, 11):
                col = RAMP_FUR[0 if y == 4 else 2]
            elif trim_ramp is not None and y == 4 and 5 <= x <= 10:
                col = trim_ramp[0 if x in (6, 7) else 2]
            pset(img, x, y, col)
    # Sweeping Assassin tail tip highlight
    pset(img, 2, 5, tail_col if tail_col else cloth_ramp[1])
    # Dark interior face cavity (rows 6..10, x=5..11)
    for y in range(6, 11):
        for x in range(5, 12):
            if y == 6 and x in (5, 11):
                continue
            pset(img, x, y, C_VOID if y <= 7 else C_SKIN_SHADOW)
    # Vertical hood cheek fold + Fur / Collar sides
    for y in range(7, 12):
        pset(img, 4, y, RAMP_FUR[1 if y < 10 else 3] if fur else (trim_ramp[1] if trim_ramp else cloth_ramp[2]))
        pset(img, 12, y, RAMP_FUR[2 if y < 10 else 4] if fur else (trim_ramp[2] if trim_ramp else cloth_ramp[3]))
    # Eyes / Goggles
    if eye_col is not None:
        ec0, ec1 = eye_col
        if beak:
            # Alchemist glowing goggle lenses
            for lx in (6, 9):
                pset(img, lx, 7, ec0)
                pset(img, lx + 1, 7, ec1)
                pset(img, lx, 8, ec1)
                pset(img, lx + 1, 8, ec0)
        else:
            pset(img, 6, 8, ec0)
            pset(img, 7, 8, ec1)
            pset(img, 9, 8, ec1)
            pset(img, 10, 8, ec0)
    # Forehead gem / Cryo crown diadem / Celestial halo / Plague beak
    if core_col is not None:
        pset(img, 8, 5, core_col)
    if crown_prongs:
        for px in (4, 5, 11, 12):
            pset(img, px, 2 if px in (5, 11) else 3, trim_ramp[0])
            pset(img, px, 3, core_col if core_col else trim_ramp[1])
    if halo:
        for hx in range(4, 13):
            pset(img, hx, 2, C_SUN_CORE if hx in (7, 8, 9) else C_SUN_HI)
    if beak:
        # Protruding curved plague doctor beak (cols 7..9, rows 9..13)
        for by, bx0, bx1 in ((9, 7, 10), (10, 7, 10), (11, 8, 10), (12, 9, 10)):
            for bx in range(bx0, bx1):
                pset(img, bx, by, RAMP_IRON[1 if bx == bx0 else 3])
        pset(img, 8, 9, RAMP_BRASS[0])
    if tier2_conduit and core_col is not None:
        pset(img, 3, 9, core_col)
        pset(img, 13, 9, core_col)
    return apply_dark_outline(img)


def draw_hat_icon(cloth_ramp, metal_ramp, trim_ramp, gem_core, gem_hi, is_t2=False):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    # Crown: bent witch-wizard tip (T1) or structured flat-top conduit crown (T2)
    if is_t2:
        for y in range(3, 10):
            for x in range(4, 12):
                pset(img, x, y, ramp_shade(cloth_ramp, (x - 4) / 7.0, (y - 3) / 6.0))
        for x in range(4, 12):
            pset(img, x, 3, trim_ramp[0 if x in (6, 7, 8) else 2])
        # Stepped conductor prongs on front brow
        for px in (4, 11):
            pset(img, px, 4, trim_ramp[0])
            pset(img, px, 5, trim_ramp[1])
        pset(img, 5, 2, trim_ramp[0])
        pset(img, 10, 2, trim_ramp[0])
    else:
        for x in (6, 7):
            pset(img, x, 2, cloth_ramp[1])
        for y in range(3, 10):
            shift = 1 if y <= 4 else 0
            x0 = max(4, 6 - (y - 3) // 2 + shift)
            x1 = min(12, 10 + (y - 3) // 3 + shift)
            for x in range(x0, x1):
                pset(img, x, y, ramp_shade(cloth_ramp, (x - 4) / 8.0, (y - 3) / 6.0))
    # Hat band + sweeping curved brim (y=10..12)
    for x in range(4, 12):
        pset(img, x, 9, trim_ramp[1 if x % 2 == 0 else 2])
    for y in (10, 11):
        x0, x1 = (2, 14) if y == 10 else (1, 15)
        for x in range(x0, x1):
            pset(img, x, y, trim_ramp[0 if x in (3, 4, 11, 12) and y == 10 else 2] if x in (1, 2, 13, 14) or y == 11 else cloth_ramp[3])
    pset(img, 7, 11, C_VOID)
    pset(img, 8, 11, C_VOID)
    # Glowing gem buckle
    pset(img, 7, 8, gem_core)
    pset(img, 8, 8, gem_core)
    pset(img, 7, 9, gem_hi)
    pset(img, 8, 9, gem_hi)
    return apply_dark_outline(img)


def draw_barbute_or_cap_helm(steel_ramp, trim_ramp, plume_ramp=None, is_wayfarer=False):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    # Rounded helmet dome
    for y in range(3, 12):
        x0 = 5 if y == 3 else (4 if y <= 10 else 5)
        x1 = 11 if y == 3 else (12 if y <= 10 else 11)
        for x in range(x0, x1):
            pset(img, x, y, ramp_shade(steel_ramp, (x - 4) / 7.0, (y - 3) / 8.0))
    if is_wayfarer:
        # Open iron cap showing shadowed face below brow
        for y in range(7, 12):
            for x in range(5, 11):
                pset(img, x, y, C_VOID if y <= 8 else C_SKIN_SHADOW)
        for y in range(6, 10):
            pset(img, 7, y, steel_ramp[0])
            pset(img, 8, y, steel_ramp[2])
        for x in range(4, 12):
            pset(img, x, 6, trim_ramp[1])
    else:
        # Goblin Slayer: brow overhang, vertical barred visor slits, temple horn-bolts & flowing crimson plume
        if plume_ramp:
            for px, py in ((7, 2), (8, 2), (9, 2), (10, 2), (11, 3), (12, 3)):
                pset(img, px, py, plume_ramp[1 if py == 2 else 2])
        for x in range(4, 12):
            pset(img, x, 5, steel_ramp[0] if x in (5, 6, 9, 10) else steel_ramp[3])
        pset(img, 3, 7, RAMP_ASH_FUR[0])
        pset(img, 12, 7, RAMP_ASH_FUR[0])
        for y in range(6, 11):
            for x in (5, 7, 8, 10):
                pset(img, x, y, C_VOID)
            for x in (6, 9):
                pset(img, x, y, steel_ramp[1 if y <= 8 else 2])
        for x in range(5, 11):
            pset(img, x, 11, steel_ramp[2 if x in (7, 8) else 3])
    return apply_dark_outline(img)


def draw_dante_mask_icon(is_t2: bool):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    gold = RAMP_AURAMITE
    if is_t2:
        # Arched Iron Halo spikes behind crown
        for hx, hy in ((3, 3), (4, 2), (7, 1), (8, 1), (11, 2), (12, 3), (2, 5), (13, 5)):
            pset(img, hx, hy, C_SOLAR_CORE if hy <= 2 else C_SOLAR_HI)
    else:
        for y in (2, 3):
            pset(img, 7, y, gold[0])
            pset(img, 8, y, RAMP_CRIMSON[1])
    # Sculpted Golden Death Mask
    for y in range(4, 13):
        x0 = 5 if y in (4, 12) else 4
        x1 = 11 if y in (4, 12) else 12
        for x in range(x0, x1):
            pset(img, x, y, ramp_shade(gold, (x - 4) / 7.0, (y - 4) / 8.0))
    # Dark green laurel wreath & crimson forehead blood drop
    for y in (4, 5):
        for x in (4, 5, 6, 9, 10, 11):
            if pget(img, x, y)[3] > 0:
                pset(img, x, y, RAMP_LAUREL[0 if (x + y) % 2 == 0 else 2])
    pset(img, 7, 5, C_EMBER_HI if is_t2 else RAMP_CRIMSON[1])
    pset(img, 8, 5, C_EMBER_RED if is_t2 else RAMP_CRIMSON[0])
    # Furrowed brow + narrow slits + blood tears + compact mouth + steel jaw tubes
    for x in (5, 6, 9, 10):
        pset(img, x, 6, gold[4])
        pset(img, x, 7, (30, 18, 8, 255))
    pset(img, 6, 7, C_SOLAR_HI if is_t2 else gold[2])
    pset(img, 9, 7, C_SOLAR_HI if is_t2 else gold[2])
    for x in (6, 9):
        pset(img, x, 8, RAMP_CRIMSON[1])
        pset(img, x, 9, RAMP_CRIMSON[2])
    pset(img, 7, 10, (16, 10, 8, 255))
    pset(img, 8, 10, (16, 10, 8, 255))
    for y in (9, 10, 11):
        pset(img, 3, y, RAMP_IRON[2 if y == 10 else 4])
        pset(img, 12, y, RAMP_IRON[2 if y == 10 else 4])
    return apply_dark_outline(img)


def draw_alcides_helm_icon(is_t2=False):
    """Shortened full-face dark shroud down to chin, gold hem, diagonal steel chain, T2 glowing eyes."""
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    # Flowing dark hair strands peeking along outer edges (x=3, 12, y=6..12)
    for y in range(6, 13):
        pset(img, 3, y, RAMP_ALCIDES_HAIR[1 if y <= 9 else 2])
        pset(img, 12, y, RAMP_ALCIDES_HAIR[2 if y <= 9 else 3])
    # Full-face dark shroud down to chin
    for y in range(3, 13):
        x0 = 5 if y == 3 else 4
        x1 = 11 if y == 3 else 12
        for x in range(x0, x1):
            pset(img, x, y, ramp_shade(RAMP_ALCIDES_SHROUD, (x - 4) / 7.0, (y - 3) / 9.0))
    # Golden shroud hem along the lower edge (y=12) + T2 chain/gold crest hint
    for x in range(4, 12):
        pset(img, x, 12, RAMP_ALCIDES_PELT[1 if x in (6, 7, 8, 9) else 2])
    # Recessed eye slit + T2 glowing eyes
    for x in (5, 6, 9, 10):
        pset(img, x, 7, C_VOID)
    if is_t2:
        pset(img, 5, 7, C_EMBER_HI)
        pset(img, 6, 7, C_EMBER_CORE)
        pset(img, 9, 7, C_EMBER_CORE)
        pset(img, 10, 7, C_EMBER_HI)
    # Diagonal bound steel chain across shroud with crisp dark contrast shadow & right-jaw drop links
    for cx, cy, ci in ((4, 5, 0), (5, 5, 2), (6, 6, 0), (7, 6, 4), (8, 5, 0), (9, 5, 2), (10, 6, 0), (11, 6, 4)):
        if cy + 1 < 12 and not (cy + 1 == 7 and cx in (5, 6, 9, 10)):
            pset(img, cx, cy + 1, C_VOID)
        pset(img, cx, cy, RAMP_SILVER_STEEL[ci])
    for cx, cy, ci in ((10, 7, 1), (10, 8, 3), (9, 9, 0), (10, 10, 2)):
        pset(img, cx, cy, RAMP_SILVER_STEEL[ci])
    if is_t2:
        for cx, cy, ci in ((4, 9, 0), (5, 9, 2), (10, 9, 0), (11, 9, 2)):
            pset(img, cx, cy, RAMP_SILVER_STEEL[ci])
    return apply_dark_outline(img)


def draw_spartan_helm(metal_ramp, trim_ramp, plume_ramp):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for px in range(5, 10):
        pset(img, px, 2, plume_ramp[0 if px in (6, 7) else 2])
        pset(img, px, 3, plume_ramp[1])
    for y in range(4, 13):
        x0 = 5 if y == 4 else 4
        x1 = 11 if y == 4 else 12
        for x in range(x0, x1):
            pset(img, x, y, ramp_shade(metal_ramp, (x - 4) / 7.0, (y - 4) / 8.0))
    for x in (5, 6, 9, 10):
        pset(img, x, 7, C_VOID)
    for y in range(8, 13):
        pset(img, 7, y, C_VOID if y >= 10 else metal_ramp[0])
        pset(img, 8, y, C_VOID if y >= 10 else metal_ramp[2])
    pset(img, 6, 8, C_VOID)
    pset(img, 9, 8, C_VOID)
    return apply_dark_outline(img)


# ------------------------------------------------------------------------------
# SCULPTED CHESTPLATE, LEGGINGS, AND BOOTS TEMPLATES (blight_shroud silhouette)
# ------------------------------------------------------------------------------
def draw_sculpted_chest(body_ramp, shoulder_ramp, trim_ramp, skirt_ramp,
                        core_col=None, core_hi=None, chest_style="robe", is_t2=False):
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    # 1. Sculpted rounded shoulders + tapered armored sleeves (x=1..3 & 12..14, y=2..9)
    for y in range(2, 10):
        x0 = 2 if y == 2 else (1 if y <= 6 else 2)
        for x in range(x0, 4):
            c_l = ramp_shade(shoulder_ramp, (x - 1) / 3.0, (y - 2) / 7.0)
            c_r = ramp_shade(shoulder_ramp, 1.0 - (x - 1) / 3.0, (y - 2) / 7.0)
            if y == 2 and chest_style not in ("dante", "gladiator", "alcides"):
                c_l = trim_ramp[0]
                c_r = trim_ramp[1]
            pset(img, x, y, c_l)
            pset(img, 15 - x, y, c_r)
        if y >= 6 and chest_style == "goblin_slayer":
            # Black undersuit sleeves with forged-steel forearm vambraces
            for x in (2, 3):
                c_arm = RAMP_FORGED_STEEL[1 if y in (7, 8) else 2] if 7 <= y <= 9 else RAMP_ALCIDES_SHROUD[3 if y < 7 else 4]
                pset(img, x, y, c_arm)
                pset(img, 15 - x, y, c_arm)
        elif y >= 6:
            # Forearm sleeves / gauntlets darken subtly
            for x in (2, 3):
                pset(img, x, y, body_ramp[2 if y < 8 else 3])
                pset(img, 15 - x, y, body_ramp[3 if y < 8 else 4])

    # 2. Main sculpted torso + tapered skirt/tabard (x=4..11, y=2..14)
    for y in range(2, 15):
        if y == 2:
            x0, x1 = 4, 12
        elif y <= 12:
            x0, x1 = 4, 12
        elif y == 13:
            x0, x1 = 5, 11
        else:
            x0, x1 = 6, 10
        for x in range(x0, x1):
            if y == 2 and 6 <= x <= 9:
                continue  # U-neck collar cutout
            r_use = skirt_ramp if y >= 10 else body_ramp
            pset(img, x, y, ramp_shade(r_use, (x - 4) / 7.0, (y - 2) / 12.0))

    # Belt (y=9..10) + buckle + chest style focal details
    for x in range(4, 12):
        pset(img, x, 9, RAMP_LEATHER[2 if x in (5, 6) else 3])
    pset(img, 7, 9, trim_ramp[0])
    pset(img, 8, 9, trim_ramp[1])

    if chest_style == "dante":
        # Asymmetric Pauldrons: screen-left (right arm) RED + black trim + white scroll; screen-right BLACK + WHITE wing
        for y in range(2, 6):
            for x in range(1, 4):
                pset(img, x, y, RAMP_IRON[4] if (y == 2 or x == 1) else (RAMP_IVORY[0] if y == 4 else RAMP_CRIMSON[1]))
                pset(img, 15 - x, y, RAMP_IRON[4] if (y == 2 or x == 1) else RAMP_IVORY[0])
        # Solid gold arms with black elbow joints
        for y in range(6, 10):
            for x in (2, 3):
                c = RAMP_IRON[4] if y == 7 else body_ramp[1 if x == 2 else 3]
                pset(img, x, y, c)
                pset(img, 15 - x, y, c)
        # Large white chest wings + ruby Blood Drop + winged skull belt + central crimson tabard
        for rx in (4, 5, 10, 11):
            pset(img, rx, 4, RAMP_IVORY[0])
            pset(img, rx, 5, RAMP_IVORY[1])
        for rx in (6, 9):
            pset(img, rx, 4, RAMP_IVORY[0])
        pset(img, 7, 4, core_col if is_t2 else RAMP_CRIMSON[1])
        pset(img, 8, 4, core_hi if is_t2 else RAMP_CRIMSON[0])
        pset(img, 7, 5, core_hi if is_t2 else RAMP_CRIMSON[2])
        pset(img, 8, 5, core_hi if is_t2 else RAMP_CRIMSON[2])
        for rx in (5, 6, 7, 8, 9, 10):
            pset(img, rx, 9, RAMP_IVORY[0 if rx in (7, 8) else 1])
        for y in range(10, 15):
            for rx in (4, 5, 10, 11):
                if pget(img, rx, y)[3] > 0:
                    pset(img, rx, y, C_TRANSPARENT)
            for rx in (6, 7, 8, 9):
                pset(img, rx, y, RAMP_CRIMSON[1 if y <= 11 else 2])
    elif chest_style == "gladiator":
        # Sculpted bronze abs + right high galerus shield (screen-left) & bare left arm (screen-right)
        for y in (1, 2):
            pset(img, 2, y, trim_ramp[0])
            pset(img, 3, y, trim_ramp[1])
        for y in range(3, 9):
            pset(img, 13, y, C_TRANSPARENT)
            pset(img, 14, y, C_TRANSPARENT)
            pset(img, 12, y, C_SKIN_SHADOW if y < 7 else RAMP_LEATHER[2])
        for x in (5, 6, 9, 10):
            pset(img, x, 4, body_ramp[0])
            pset(img, x, 6, body_ramp[0])
            pset(img, x, 7, body_ramp[3])
        pset(img, 7, 13, C_TRANSPARENT)
        pset(img, 8, 13, C_TRANSPARENT)
    elif chest_style == "alcides":
        # Dark-crimson muscular chest with white X-scar, black arm bands, gold-trimmed dark hakama waist
        for y in (4, 6):
            for x in (2, 3):
                pset(img, x, y, RAMP_ALCIDES_SHROUD[4])
                pset(img, 15 - x, y, RAMP_ALCIDES_SHROUD[4])
        for y in range(7, 10):
            for x in (2, 3):
                pset(img, x, y, RAMP_ALCIDES_SHROUD[2 if y == 7 else 3])
                pset(img, 15 - x, y, RAMP_ALCIDES_SHROUD[2 if y == 7 else 3])
        if is_t2:
            # Golden Nemean Lion Pelt draped over left shoulder (screen-right)
            for y in range(2, 6):
                for x in (11, 12, 13, 14):
                    if (x <= 13 or y <= 4) and (x >= 12 or y <= 3):
                        pset(img, x, y, RAMP_ALCIDES_PELT[0 if y == 2 else (1 if y <= 4 else 2)])
            pset(img, 12, 7, RAMP_SILVER_STEEL[0])
            pset(img, 13, 7, RAMP_SILVER_STEEL[2])
        # Prominent pale/glowing X-scar across chest
        scar_hi = C_ALCIDES_SCAR_CORE if is_t2 else RAMP_IVORY[0]
        scar_lo = C_ALCIDES_SCAR_HI if is_t2 else RAMP_IVORY[1]
        for px, py, sc in (
            (5, 3, scar_lo), (10, 3, scar_lo),
            (6, 4, scar_hi), (9, 4, scar_hi),
            (7, 5, scar_hi), (8, 5, scar_hi),
            (7, 6, scar_hi), (8, 6, scar_lo),
            (6, 7, scar_hi), (9, 7, scar_hi),
            (5, 8, scar_lo), (10, 8, scar_lo),
        ):
            pset(img, px, py, sc)
        # Gold-trimmed waist belt + silver hip clasp
        for x in range(4, 12):
            pset(img, x, 9, RAMP_ALCIDES_PELT[1 if x in (4, 11) else 2])
        pset(img, 9, 9, RAMP_SILVER_STEEL[0])
        pset(img, 10, 9, RAMP_SILVER_STEEL[1])
        for x in (4, 11):
            for y in range(10, 14):
                pset(img, x, y, RAMP_ALCIDES_PELT[2])
    elif chest_style == "goblin_slayer":
        # Ash fur mantle collar, forged gunmetal chestplate over black undersuit, X-buckle belt
        for x in (4, 5, 6, 9, 10, 11):
            pset(img, x, 3, RAMP_ASH_FUR[0 if x in (5, 6, 9, 10) else 1])
        for y in range(4, 9):
            for x in (5, 6, 9, 10):
                pset(img, x, y, RAMP_FORGED_STEEL[0 if y == 4 and x in (6, 9) else (1 if y <= 5 else (2 if y <= 7 else 3))])
        for y in range(9, 15):
            for x in range(4, 12):
                if pget(img, x, y)[3] > 0:
                    pset(img, x, y, RAMP_ALCIDES_SHROUD[2 if y <= 11 else 3])
        for x in range(4, 12):
            pset(img, x, 9, RAMP_LEATHER[2])
        for x, y in ((7, 9), (8, 9), (7, 10), (8, 10)):
            pset(img, x, y, RAMP_FORGED_STEEL[0 if y == 9 else 2])
    elif chest_style == "wayfarer":
        # Diagonal leather baldric strap across chest + metal collar
        for i in range(5):
            pset(img, 5 + i, 3 + i, RAMP_LEATHER[1])
    elif chest_style == "alchemist":
        # Leather apron center + glowing chest core + twin glowing green belt potion vials
        for y in range(4, 9):
            for x in (6, 7, 8, 9):
                pset(img, x, y, RAMP_LEATHER[2 if x in (6, 7) else 3])
        pset(img, 7, 5, core_col)
        pset(img, 8, 5, core_hi)
        for vx in (4, 11):
            pset(img, vx, 9, RAMP_BRASS[0])
            pset(img, vx, 10, core_col)
            pset(img, vx, 11, core_hi)
    else:
        # Mage / Elemental / Healer robes: vertical rune seams, glowing T1 brooch or T2 3-rib core + hip pouch
        for y in range(4, 13):
            pset(img, 5, y, trim_ramp[0 if y in (4, 6, 12) else 2])
            pset(img, 10, y, trim_ramp[0 if y in (4, 6, 12) else 2])
        if is_t2 and core_col is not None:
            for ry in (4, 6, 8):
                pset(img, 6, ry, core_hi)
                pset(img, 7, ry, core_col)
                pset(img, 8, ry, core_col)
                pset(img, 9, ry, core_hi)
            for ry in (4, 5, 6, 7):
                pset(img, 7, ry, RAMP_LEATHER[2])
        elif core_col is not None:
            pset(img, 7, 5, core_col)
            pset(img, 8, 5, core_hi)
        # Belt grimoire / reliquary pouch highlight on hip
        pset(img, 10, 10, RAMP_LEATHER[1])
        pset(img, 10, 11, trim_ramp[0])
        if chest_style == "robe_split":
            for y in range(11, 15):
                pset(img, 7, y, C_TRANSPARENT)
                pset(img, 8, y, C_TRANSPARENT)

    return apply_dark_outline(img)


def draw_sculpted_legs(leg_ramp, trim_ramp, waist_ramp=None, glow_col=None, split_belt=True):
    """Exact blight_shroud-inspired contoured waist + diagonally strapped trousers/greaves."""
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    wr = waist_ramp if waist_ramp else trim_ramp
    # Upper waist/hips (y=2..6, x=3..12 rounded)
    for y in range(2, 7):
        x0, x1 = (4, 12) if y == 2 else (3, 13)
        for x in range(x0, x1):
            col = ramp_shade(wr if y <= 3 else leg_ramp, (x - 3) / 9.0, (y - 2) / 10.0)
            if y == 4 and x in (4, 11):
                col = trim_ramp[1]
            elif y == 5 and x in (5, 10):
                col = trim_ramp[0]
            pset(img, x, y, col)
    # Waist buckle
    pset(img, 7, 2, trim_ramp[0])
    pset(img, 8, 2, trim_ramp[1])
    if glow_col is not None:
        pset(img, 7, 3, glow_col)
        pset(img, 8, 3, glow_col)
        pset(img, 4, 6, glow_col)
        pset(img, 11, 6, glow_col)
    # Legs (y=7..12, x=3..6 & 9..12)
    for y in range(7, 13):
        for x in range(3, 7):
            c_l = ramp_shade(leg_ramp, (x - 3) / 3.0, y / 12.0)
            c_r = ramp_shade(leg_ramp, 1.0 - (x - 3) / 3.0, y / 12.0)
            if x == 3:
                c_l = trim_ramp[2]
                c_r = trim_ramp[2]
            pset(img, x, y, c_l)
            pset(img, 15 - x, y, c_r)
    if split_belt:
        pset(img, 7, 6, C_TRANSPARENT)
        pset(img, 8, 6, C_TRANSPARENT)
    return apply_dark_outline(img)


def draw_sculpted_boots(boot_ramp, trim_ramp, cuff_ramp=None, glow_col=None):
    """Exact blight_shroud-inspired curved protruding twin boots with cuff & toe specular."""
    img = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    cr = cuff_ramp if cuff_ramp else trim_ramp
    # Left & Right sculpted boot shafts (y=4..8) -> curved outward toes (y=9..11)
    for y in range(4, 12):
        # Left boot x span; Right boot mirrors across 15 - x
        if y <= 7:
            x0, x1 = 4, 7
        elif y == 8:
            x0, x1 = 3, 7
        elif y <= 10:
            x0, x1 = 2, 7
        else:
            x0, x1 = 2, 6
        for x in range(x0, x1):
            if y == 4:
                c = cr[0 if x == 5 else 2]
            elif y == 5:
                c = trim_ramp[1]
            else:
                c = ramp_shade(boot_ramp, (x - 2) / 4.0, (y - 4) / 7.0)
            pset(img, x, y, c)
            pset(img, 15 - x, y, c)
        # Toe highlight & sole shadow
        if y == 9:
            pset(img, 3, y, boot_ramp[0])
            pset(img, 12, y, boot_ramp[0])
        elif y == 11:
            for x in range(x0, x1):
                pset(img, x, y, boot_ramp[4])
                pset(img, 15 - x, y, boot_ramp[4])
    if glow_col is not None:
        pset(img, 5, 9, glow_col)
        pset(img, 10, 9, glow_col)
        pset(img, 5, 6, glow_col)
        pset(img, 10, 6, glow_col)
    return apply_dark_outline(img)


# ------------------------------------------------------------------------------
# ALL 17 ARMOR SETS REGISTRY
# ------------------------------------------------------------------------------
def build_all_sets():
    sets = []

    def add(set_id, helm, chest, legs, boots):
        sets.append((set_id, helm, chest, legs, boots))

    # 1-2. Electromancer
    add(
        "stormweaver",
        draw_hat_icon(RAMP_INDIGO, RAMP_IRON, RAMP_COPPER, C_CYAN_CORE, C_CYAN, is_t2=False),
        draw_sculpted_chest(RAMP_INDIGO, RAMP_IRON, RAMP_COPPER, RAMP_INDIGO, C_CYAN_CORE, C_CYAN, "robe_split", False),
        draw_sculpted_legs(RAMP_INDIGO, RAMP_COPPER),
        draw_sculpted_boots(RAMP_IRON, RAMP_COPPER, RAMP_INDIGO),
    )
    add(
        "high_voltage_paragon",
        draw_hat_icon(RAMP_GRAPHITE, RAMP_IRON, RAMP_BRASS, C_CYAN_CORE, C_CYAN, is_t2=True),
        draw_sculpted_chest(RAMP_GRAPHITE, RAMP_IRON, RAMP_BRASS, RAMP_GRAPHITE, C_CYAN_CORE, C_CYAN, "robe_split", True),
        draw_sculpted_legs(RAMP_GRAPHITE, RAMP_BRASS, glow_col=C_CYAN),
        draw_sculpted_boots(RAMP_IRON, RAMP_BRASS, RAMP_GRAPHITE, glow_col=C_CYAN_CORE),
    )

    # 3-4. Pyromancer
    add(
        "cinderweaver",
        draw_hat_icon(RAMP_ASH, RAMP_OBSIDIAN_IRON, RAMP_BRASS, C_EMBER_CORE, C_EMBER_HI, is_t2=False),
        draw_sculpted_chest(RAMP_ASH, RAMP_OBSIDIAN_IRON, RAMP_BRASS, RAMP_CRIMSON, C_EMBER_CORE, C_EMBER_HI, "robe_split", False),
        draw_sculpted_legs(RAMP_ASH, RAMP_CRIMSON, RAMP_BRASS),
        draw_sculpted_boots(RAMP_OBSIDIAN_IRON, RAMP_BRASS, RAMP_CRIMSON),
    )
    add(
        "infernal_paragon",
        draw_hat_icon(RAMP_ASH, RAMP_OBSIDIAN_IRON, RAMP_BRASS, C_EMBER_CORE, C_EMBER_HI, is_t2=True),
        draw_sculpted_chest(RAMP_ASH, RAMP_OBSIDIAN_IRON, RAMP_BRASS, RAMP_CRIMSON, C_EMBER_CORE, C_EMBER_HI, "robe_split", True),
        draw_sculpted_legs(RAMP_ASH, RAMP_BRASS, RAMP_CRIMSON, glow_col=C_EMBER_HI),
        draw_sculpted_boots(RAMP_OBSIDIAN_IRON, RAMP_BRASS, RAMP_CRIMSON, glow_col=C_EMBER_CORE),
    )

    # 5-6. Cryomancer
    add(
        "frostweaver",
        draw_hood_icon(RAMP_GLACIER, RAMP_SILVER, (C_FROST_CORE, C_FROST_HI), C_FROST_HI, fur=True),
        draw_sculpted_chest(RAMP_GLACIER, RAMP_SILVER, RAMP_FUR, RAMP_GLACIER, C_FROST_CORE, C_FROST_HI, "robe_split", False),
        draw_sculpted_legs(RAMP_GLACIER, RAMP_SILVER),
        draw_sculpted_boots(RAMP_SILVER, RAMP_SILVER, RAMP_FUR),
    )
    add(
        "glacial_paragon",
        draw_hood_icon(RAMP_GLACIER, RAMP_SILVER, (C_FROST_CORE, C_FROST_HI), C_FROST_CORE, fur=True, crown_prongs=True, tier2_conduit=True),
        draw_sculpted_chest(RAMP_GLACIER, RAMP_SILVER, RAMP_FUR, RAMP_GLACIER, C_FROST_CORE, C_FROST_HI, "robe_split", True),
        draw_sculpted_legs(RAMP_GLACIER, RAMP_SILVER, glow_col=C_FROST_CORE),
        draw_sculpted_boots(RAMP_SILVER, RAMP_SILVER, RAMP_FUR, glow_col=C_FROST_CORE),
    )

    # 7-8. Healer
    add(
        "dawnweaver",
        draw_hood_icon(RAMP_IVORY, RAMP_GOLD, (C_SUN_CORE, C_SUN_HI), C_SUN_HI),
        draw_sculpted_chest(RAMP_IVORY, RAMP_GOLD, RAMP_GOLD, RAMP_PLUM, C_SUN_CORE, C_SUN_HI, "robe_split", False),
        draw_sculpted_legs(RAMP_PLUM, RAMP_GOLD),
        draw_sculpted_boots(RAMP_IVORY, RAMP_GOLD, RAMP_PLUM),
    )
    add(
        "celestial_paragon",
        draw_hood_icon(RAMP_IVORY, RAMP_GOLD, (C_SUN_CORE, C_SUN_HI), C_SUN_CORE, halo=True),
        draw_sculpted_chest(RAMP_IVORY, RAMP_GOLD, RAMP_GOLD, RAMP_PLUM, C_SUN_CORE, C_SUN_HI, "robe_split", True),
        draw_sculpted_legs(RAMP_PLUM, RAMP_GOLD, glow_col=C_SUN_CORE),
        draw_sculpted_boots(RAMP_IVORY, RAMP_GOLD, RAMP_PLUM, glow_col=C_SUN_CORE),
    )

    # 9-10. Alchemist
    add(
        "venomweaver",
        draw_hood_icon(RAMP_MOSS, RAMP_BRASS, (C_VENOM_CORE, C_VENOM_HI), C_VENOM_HI, beak=True),
        draw_sculpted_chest(RAMP_MOSS, RAMP_IRON, RAMP_BRASS, RAMP_DARK_PLUM, C_VENOM_CORE, C_VENOM_HI, "alchemist", False),
        draw_sculpted_legs(RAMP_MOSS, RAMP_BRASS, RAMP_DARK_PLUM),
        draw_sculpted_boots(RAMP_IRON, RAMP_BRASS, RAMP_LEATHER),
    )
    add(
        "plague_paragon",
        draw_hood_icon(RAMP_MOSS, RAMP_BRASS, (C_VENOM_CORE, C_VENOM_HI), C_VENOM_CORE, beak=True, tier2_conduit=True),
        draw_sculpted_chest(RAMP_MOSS, RAMP_IRON, RAMP_BRASS, RAMP_DARK_PLUM, C_VENOM_CORE, C_VENOM_HI, "alchemist", False),
        draw_sculpted_legs(RAMP_MOSS, RAMP_BRASS, RAMP_DARK_PLUM, glow_col=C_VENOM_HI),
        draw_sculpted_boots(RAMP_IRON, RAMP_BRASS, RAMP_LEATHER, glow_col=C_VENOM_CORE),
    )

    # 11. Starter Warrior
    add(
        "wayfarer_warrior",
        draw_barbute_or_cap_helm(RAMP_WORN_STEEL, RAMP_LEATHER, is_wayfarer=True),
        draw_sculpted_chest(RAMP_MOSS, RAMP_WORN_STEEL, RAMP_WORN_STEEL, RAMP_MOSS, chest_style="wayfarer"),
        draw_sculpted_legs(RAMP_MOSS, RAMP_LEATHER, split_belt=False),
        draw_sculpted_boots(RAMP_LEATHER, RAMP_WORN_STEEL),
    )

    # 12-14. Tank: Goblin Slayer + Sanguinary Guard + Commander Dante
    add(
        "goblin_slayer",
        draw_barbute_or_cap_helm(RAMP_FORGED_STEEL, RAMP_FORGED_STEEL, RAMP_CRIMSON),
        draw_sculpted_chest(RAMP_FORGED_STEEL, RAMP_FORGED_STEEL, RAMP_FORGED_STEEL, RAMP_ALCIDES_SHROUD, chest_style="goblin_slayer"),
        draw_sculpted_legs(RAMP_ALCIDES_SHROUD, RAMP_FORGED_STEEL, RAMP_ALCIDES_SHROUD, split_belt=False),
        draw_sculpted_boots(RAMP_ALCIDES_SHROUD, RAMP_FORGED_STEEL, RAMP_FORGED_STEEL),
    )
    add(
        "ironclad_bastion",
        draw_dante_mask_icon(is_t2=False),
        draw_sculpted_chest(RAMP_AURAMITE, RAMP_CRIMSON, RAMP_AURAMITE, RAMP_AURAMITE, C_EMBER_RED, C_EMBER_HI, "dante", False),
        draw_sculpted_legs(RAMP_AURAMITE, RAMP_IRON, RAMP_CRIMSON, split_belt=False),
        draw_sculpted_boots(RAMP_AURAMITE, RAMP_IRON, RAMP_IRON),
    )
    add(
        "dreadnought_paragon",
        draw_dante_mask_icon(is_t2=True),
        draw_sculpted_chest(RAMP_AURAMITE, RAMP_CRIMSON, RAMP_AURAMITE, RAMP_AURAMITE, C_EMBER_CORE, C_EMBER_HI, "dante", True),
        draw_sculpted_legs(RAMP_AURAMITE, RAMP_IRON, RAMP_CRIMSON, glow_col=C_SOLAR_HI, split_belt=False),
        draw_sculpted_boots(RAMP_AURAMITE, RAMP_IRON, RAMP_IRON, glow_col=C_SOLAR_CORE),
    )

    # 15-17. Berserker: Gladiator + Alcides T1 (Chain-Bound Shroud) + Alcides T2 (Nemean Lion Pelt)
    add(
        "gladiator",
        draw_spartan_helm(RAMP_ROMAN_BRONZE, RAMP_ROMAN_BRONZE, RAMP_CRIMSON),
        draw_sculpted_chest(RAMP_ROMAN_BRONZE, RAMP_ROMAN_BRONZE, RAMP_ROMAN_BRONZE, RAMP_CRIMSON, chest_style="gladiator"),
        draw_sculpted_legs(RAMP_ROMAN_BRONZE, RAMP_LEATHER, RAMP_CRIMSON),
        draw_sculpted_boots(RAMP_LEATHER, RAMP_ROMAN_BRONZE, RAMP_ROMAN_BRONZE),
    )
    add(
        "bloodsand_champion",
        draw_alcides_helm_icon(is_t2=False),
        draw_sculpted_chest(RAMP_ALCIDES_SKIN, RAMP_ALCIDES_SKIN, RAMP_ALCIDES_PELT, RAMP_ALCIDES_SHROUD, C_ALCIDES_SCAR_CORE, C_ALCIDES_SCAR_HI, "alcides", False),
        draw_sculpted_legs(RAMP_ALCIDES_SHROUD, RAMP_ALCIDES_PELT, RAMP_ALCIDES_SHROUD),
        draw_sculpted_boots(RAMP_ALCIDES_SHROUD, RAMP_ALCIDES_PELT, RAMP_SILVER_STEEL),
    )
    add(
        "crimson_paragon",
        draw_alcides_helm_icon(is_t2=True),
        draw_sculpted_chest(RAMP_ALCIDES_SKIN, RAMP_ALCIDES_SKIN, RAMP_ALCIDES_PELT, RAMP_ALCIDES_SHROUD, C_ALCIDES_SCAR_CORE, C_ALCIDES_SCAR_HI, "alcides", True),
        draw_sculpted_legs(RAMP_ALCIDES_SHROUD, RAMP_ALCIDES_PELT, RAMP_ALCIDES_SHROUD, glow_col=RAMP_ALCIDES_PELT[0]),
        draw_sculpted_boots(RAMP_ALCIDES_SHROUD, RAMP_ALCIDES_PELT, RAMP_SILVER_STEEL, glow_col=RAMP_SILVER_STEEL[0]),
    )

    return sets


def main():
    ITEM_TEX_DIR.mkdir(parents=True, exist_ok=True)
    sets = build_all_sets()

    # Load blight_shroud_t2 as top reference row on preview sheet
    ref_icons = []
    for slot in ("helmet", "chestplate", "leggings", "boots"):
        ref_path = ITEM_TEX_DIR / f"blight_shroud_t2_{slot}.png"
        ref_icons.append(Image.open(ref_path).convert("RGBA") if ref_path.exists() else Image.new("RGBA", (16, 16), C_TRANSPARENT))

    rows = [("BLIGHT_SHROUD_T2 (REF)", *ref_icons)] + sets
    sheet_h = 20 + len(rows) * 78
    preview = Image.new("RGBA", (620, sheet_h), (48, 48, 52, 255))
    draw = ImageDraw.Draw(preview)

    for idx, (name, helm, chest, legs, boots) in enumerate(rows):
        y = 14 + idx * 78
        if idx > 0:
            for slot, im in (("helmet", helm), ("chestplate", chest), ("leggings", legs), ("boots", boots)):
                im.save(ITEM_TEX_DIR / f"{name}_{slot}.png")
        draw.text((14, y + 26), name.upper(), fill=(235, 225, 195, 255))
        for j, im in enumerate((helm, chest, legs, boots)):
            sx = 230 + j * 88
            # Minecraft inventory slot background box
            draw.rectangle((sx, y, sx + 71, y + 71), fill=(139, 139, 139, 255), outline=(55, 55, 55, 255), width=2)
            preview.alpha_composite(im.resize((64, 64), Image.Resampling.NEAREST), (sx + 4, y + 4))

    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    out_preview = ARTIFACTS_DIR / "armor_icons_preview.png"
    preview.save(out_preview)
    print(f"OK generated {len(sets) * 4} icons across {len(sets)} sets -> {out_preview}")


if __name__ == "__main__":
    main()
