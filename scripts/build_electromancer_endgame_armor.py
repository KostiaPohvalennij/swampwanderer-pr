#!/usr/bin/env python3
"""
Builds GeckoLib armor models, 16x16-density (2x NEAREST -> 128x128) pixel-art textures,
emissive masks (*_e.png and *_glowmask.png), Blockbench .bbmodel projects,
16x16 item icons, item model JSONs, and a 3D multi-angle preview PNG for:
  - Tier 1: stormweaver (Endgame Base Electromancer)
  - Tier 2: high_voltage_paragon (Ultimate Endgame Electromancer)
"""

import json
import math
import os
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ARTIFACTS_DIR = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46"
)

# 5-stop hue-shifted pixel-art ramps inspired by Iron's Spells (electromancer.png)
C_TRANSPARENT = (0, 0, 0, 0)
RAMP_INDIGO = (
    (82, 103, 138, 255),  # 0: highlight / fold crest
    (63, 80, 110, 255),   # 1: light
    (46, 59, 84, 255),    # 2: base indigo cloth
    (33, 43, 63, 255),    # 3: fold shadow
    (22, 29, 43, 255),    # 4: deep AO crease
)
RAMP_GRAPHITE = (
    (72, 86, 110, 255),   # 0: highlight
    (54, 65, 86, 255),    # 1: light slate
    (39, 48, 65, 255),    # 2: base dark slate-indigo
    (28, 35, 48, 255),    # 3: shadow
    (18, 23, 32, 255),    # 4: deep AO crease
)
RAMP_IRON = (
    (104, 115, 133, 255), # 0: sharp steel specular
    (74, 82, 97, 255),    # 1: light steel
    (49, 55, 66, 255),    # 2: forged dark iron
    (32, 36, 45, 255),    # 3: iron shadow
    (19, 22, 28, 255),    # 4: deepest iron bevel
)
RAMP_COPPER = (
    (255, 211, 184, 255), # 0: hot copper glint (ISS-style)
    (232, 155, 99, 255),  # 1: bright copper
    (199, 118, 62, 255),  # 2: mid copper
    (143, 75, 36, 255),   # 3: tarnished copper shadow
    (79, 39, 18, 255),    # 4: oxidized bronze corner AO
)
RAMP_BRASS = (
    (255, 240, 189, 255), # 0: bright gold-brass specular
    (229, 184, 92, 255),  # 1: bright brass
    (191, 140, 52, 255),  # 2: weathered brass
    (135, 91, 30, 255),   # 3: antique bronze shadow
    (74, 47, 14, 255),    # 4: deep bronze corner AO
)
RAMP_LEATHER = (
    (143, 94, 56, 255),
    (110, 68, 38, 255),
    (82, 49, 26, 255),
    (56, 32, 16, 255),
    (36, 20, 10, 255),
)
C_CYAN_CORE = (232, 253, 255, 255)   # #E8FDFF (_e)
C_CYAN = (124, 238, 255, 255)        # #7CEEFF (_e)
C_CYAN_MID = (57, 200, 242, 255)     # #39C8F2 (_e)
C_RIM_CYAN_1 = (43, 105, 135, 255)   # baked bounce light near emissive
C_RIM_CYAN_2 = (29, 66, 89, 255)     # softer secondary bounce

# Compatibility aliases for icon palette defaults
C_INDIGO = RAMP_INDIGO[2]
C_INDIGO_DARK = RAMP_INDIGO[3]
C_INDIGO_LIGHT = RAMP_INDIGO[1]
C_IRON = RAMP_IRON[2]
C_IRON_DARK = RAMP_IRON[4]
C_IRON_LIGHT = RAMP_IRON[1]
C_COPPER = RAMP_COPPER[2]
C_COPPER_DARK = RAMP_COPPER[3]
C_COPPER_LIGHT = RAMP_COPPER[1]
C_BRASS = RAMP_BRASS[2]
C_BRASS_DARK = RAMP_BRASS[3]
C_BRASS_LIGHT = RAMP_BRASS[1]
C_LEATHER = RAMP_LEATHER[2]
C_LEATHER_DARK = RAMP_LEATHER[4]
C_CYAN_DIM = C_CYAN_MID


class TextureSheet64:
    """64x64 native pixel-art texture packer scaled 2x NEAREST to 128x128."""

    def __init__(self):
        self.base = Image.new("RGBA", (64, 64), C_TRANSPARENT)
        self.emissive = Image.new("RGBA", (64, 64), C_TRANSPARENT)
        self.occ = [[False] * 64 for _ in range(64)]

    def alloc_rect(self, w: int, h: int):
        """Finds first free (w x h) rectangle in 64x64 atlas and marks it occupied."""
        for y in range(64 - h + 1):
            for x in range(64 - w + 1):
                if all(not self.occ[yy][xx] for yy in range(y, y + h) for xx in range(x, x + w)):
                    for yy in range(y, y + h):
                        for xx in range(x, x + w):
                            self.occ[yy][xx] = True
                    return (x, y, w, h)
        raise AssertionError(f"64x64 atlas full: cannot place {w}x{h}")

    def alloc_box(self, w: int, h: int, d: int):
        """
        Allocates standard 6-face Minecraft box net in 64x64 atlas:
        Row 1: top (w x d) at (d, 0), bottom (w x d) at (d + w, 0)
        Row 2: east (d x h), north (w x h), west (d x h), south (w x h)
        """
        total_w = max(d + w * 2, d * 2 + w * 2)
        total_h = d + h
        ox, oy, _, _ = self.alloc_rect(total_w, total_h)
        return {
            "up": (ox + d, oy, w, d),
            "down": (ox + d + w, oy, w, d),
            "east": (ox, oy + d, d, h),
            "north": (ox + d, oy + d, w, h),
            "west": (ox + d + w, oy + d, d, h),
            "south": (ox + d + w + d, oy + d, w, h),
        }

    def fill_face(self, rect, color, emissive=False):
        x, y, w, h = rect
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.base.putpixel((xx, yy), color)
                if emissive:
                    self.emissive.putpixel((xx, yy), color)

    def set_px(self, rect, rx: int, ry: int, color, emissive=False):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            self.base.putpixel((x + rx, y + ry), color)
            if emissive:
                self.emissive.putpixel((x + rx, y + ry), color)

    def hline(self, rect, ry: int, color, x0=0, x1=None, emissive=False):
        x, y, w, h = rect
        if x1 is None:
            x1 = w
        for rx in range(max(0, x0), min(w, x1)):
            self.set_px(rect, rx, ry, color, emissive=emissive)

    def vline(self, rect, rx: int, color, y0=0, y1=None, emissive=False):
        x, y, w, h = rect
        if y1 is None:
            y1 = h
        for ry in range(max(0, y0), min(h, y1)):
            self.set_px(rect, rx, ry, color, emissive=emissive)

    def border_rect(self, rect, color, top=True, bottom=True, left=True, right=True):
        x, y, w, h = rect
        if top:
            self.hline(rect, 0, color)
        if bottom:
            self.hline(rect, h - 1, color)
        if left:
            self.vline(rect, 0, color)
        if right:
            self.vline(rect, w - 1, color)

    def paint_all_faces(self, uvs, color):
        for r in uvs.values():
            self.fill_face(r, color)

    def get_px(self, rect, rx: int, ry: int):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            return self.base.getpixel((x + rx, y + ry))
        return C_TRANSPARENT

    def is_em(self, rect, rx: int, ry: int) -> bool:
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            return self.emissive.getpixel((x + rx, y + ry))[3] > 0
        return False

    def shade_cloth_panel(self, rect, ramp, folds=True, ao_top=True, ao_bottom=False):
        """Paints readable cloth folds + subtle weave + top/bottom AO."""
        _, _, w, h = rect
        for ry in range(h):
            for rx in range(w):
                idx = 2
                if folds and w >= 4:
                    # Smooth vertical drapery crests without noisy speckling
                    mod = (rx + (ry // 3)) % 4
                    if mod == 1 and 0 < rx < w - 1:
                        idx = 1
                    elif mod == 3:
                        idx = 3
                if ao_top and ry == 0:
                    idx = min(4, idx + 1)
                if ao_bottom and ry >= h - 1:
                    idx = min(4, idx + 1)
                if rx in (0, w - 1) and w >= 5:
                    idx = min(4, idx + 1)
                self.set_px(rect, rx, ry, ramp[idx])

    def shade_metal_plate(self, rect, ramp, rivets=False):
        """Paints forged steel/iron bevel: top catchlight, mid body, dark underside."""
        _, _, w, h = rect
        for ry in range(h):
            for rx in range(w):
                if ry == 0:
                    idx = 1 if (rx == 0 or rx == w - 1) else 0
                elif ry == h - 1:
                    idx = 4
                elif rx == 0 or rx == w - 1:
                    idx = 3
                elif ry == 1 and w >= 4:
                    idx = 1
                else:
                    idx = 2
                self.set_px(rect, rx, ry, ramp[idx])
        if rivets and w >= 4 and h >= 4:
            for rx, ry in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
                self.set_px(rect, rx, ry, ramp[0])

    def paint_beveled_trim(self, rect, ramp, horizontal=True, pos=0, start=0, end=None, dark_ends=True):
        """Draws metallic trim with bright center catchlight and bronze shadow corners."""
        _, _, w, h = rect
        limit = (w if horizontal else h) if end is None else end
        span = max(1, limit - start)
        mid = start + span // 2
        for i in range(start, limit):
            if dark_ends and span >= 4 and (i == start or i == limit - 1):
                col = ramp[4]
            elif dark_ends and span >= 6 and (i == start + 1 or i == limit - 2):
                col = ramp[3]
            elif abs(i - mid) <= 0 and span >= 3:
                col = ramp[0]
            elif abs(i - mid) <= 1 and span >= 5:
                col = ramp[1]
            else:
                col = ramp[2]
            if horizontal:
                self.set_px(rect, i, pos, col)
            else:
                self.set_px(rect, pos, i, col)

    def apply_cyan_rimlight(self, rect, em_coords):
        """Bakes soft cyan bounce tint onto opaque non-emissive neighbors around glowing pixels."""
        _, _, w, h = rect
        for ex, ey in em_coords:
            for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, -1), (-1, 1), (1, 1)):
                nx, ny = ex + dx, ey + dy
                if not (0 <= nx < w and 0 <= ny < h) or self.is_em(rect, nx, ny):
                    continue
                cur = self.get_px(rect, nx, ny)
                if cur[3] < 200:
                    continue
                tint = C_RIM_CYAN_1 if abs(dx) + abs(dy) == 1 else C_RIM_CYAN_2
                if abs(dx) + abs(dy) == 2 and (cur == RAMP_BRASS[0] or cur == RAMP_COPPER[0]):
                    continue
                # Preserve bright metal specular silhouette while tinting dark plates
                blended = (
                    (cur[0] + tint[0] * 2) // 3,
                    (cur[1] + tint[1] * 2) // 3,
                    (cur[2] + tint[2] * 2) // 3,
                    255,
                )
                self.set_px(rect, nx, ny, blended)


def make_geo_cube(origin, size, uvs_64, inflate=0.0, rotation=None, pivot=None):
    """Creates a GeckoLib cube dict with 2x-scaled UVs in [0, 128]."""
    uv_dict = {}
    for face, (u, v, su, sv) in uvs_64.items():
        uv_dict[face] = {
            "uv": [u * 2, v * 2],
            "uv_size": [su * 2, sv * 2],
        }
    cube = {
        "origin": list(origin),
        "size": list(size),
        "uv": uv_dict,
    }
    if inflate != 0.0:
        cube["inflate"] = inflate
    if rotation is not None:
        cube["rotation"] = list(rotation)
    if pivot is not None:
        cube["pivot"] = list(pivot)
    return cube


def paint_caster_micro_decor(sheet: TextureSheet64, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, trim_ramp, accent_col, gem_col=None, emissive=False):
    """Enriches 64x64 pixel-art detail on robes, belts, cuffs, pauldrons, and boots without painting over alpha cutouts."""
    def set_opaque(rect, rx, ry, col, em=False):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h and sheet.base.getpixel((x + rx, y + ry))[3] > 0:
            sheet.set_px(rect, rx, ry, col, emissive=em)

    # Collar clasp & belt stitching rivets
    fn = body_uvs["north"]
    for rx in (1, 6):
        set_opaque(fn, rx, 0, trim_ramp[0])
        set_opaque(fn, rx, 8, trim_ramp[0])
    for rx in (2, 5):
        set_opaque(fn, rx, 9, RAMP_LEATHER[4])
    if gem_col is not None:
        set_opaque(fn, 3, 8, gem_col, em=emissive)

    # Robe hem embroidery & studwork along opaque border columns/rows
    cn, cs = coat_uvs["north"], coat_uvs["south"]
    for ry in (2, 5, 8, 10):
        for rx in (0, 7):
            set_opaque(cn, rx, ry, accent_col)
    for rx in (0, 2, 5, 7):
        set_opaque(cn, rx, 11, trim_ramp[0])
        set_opaque(cs, rx, 11, trim_ramp[0])
    for f in ("east", "west"):
        for rx in (0, 3):
            set_opaque(coat_uvs[f], rx, 11, trim_ramp[0])
            set_opaque(coat_uvs[f], rx, 9, accent_col)

    # Cuff rune stitches, pauldron rivets, boot toe/strap studs
    for f in ("north", "south", "east", "west"):
        set_opaque(arm_uvs[f], 1, 7, trim_ramp[0])
        set_opaque(arm_uvs[f], 2, 7, accent_col)
        set_opaque(arm_uvs[f], 1, 10, trim_ramp[0])
        set_opaque(sh_uvs[f], 1, 1, trim_ramp[0])
        set_opaque(sh_uvs[f], 2, 1, trim_ramp[0])
        set_opaque(boot_uvs[f], 1, 3, trim_ramp[0])
        set_opaque(boot_uvs[f], 2, 3, trim_ramp[1])


def build_caster_3d_extras(sheet: TextureSheet64, trim_ramp, pouch_ramp, gem_core, gem_hi, emissive=False, is_alchemist=False):
    """Builds compact 3D chest amulet/brooch + hip grimoire pouch or twin potion vials fitting cleanly inside 64x64."""
    amu_fb = sheet.alloc_rect(3, 2)
    amu_side = sheet.alloc_rect(1, 2)
    amu_cap = sheet.alloc_rect(3, 1)
    sheet.shade_metal_plate(amu_fb, trim_ramp, rivets=False)
    sheet.fill_face(amu_side, trim_ramp[3])
    sheet.fill_face(amu_cap, trim_ramp[0])
    sheet.set_px(amu_fb, 1, 0, gem_core, emissive=emissive)
    sheet.set_px(amu_fb, 1, 1, gem_hi, emissive=emissive)
    amu_uvs = {"up": amu_cap, "down": amu_cap, "north": amu_fb, "south": amu_fb, "east": amu_side, "west": amu_side}
    cubes = [make_geo_cube([-1.5, 19.2, -2.65], [3.0, 2.2, 0.7], amu_uvs)]

    if is_alchemist:
        v_fb = sheet.alloc_rect(1, 3)
        v_cap = sheet.alloc_rect(1, 1)
        sheet.fill_face(v_cap, RAMP_BRASS[1])
        sheet.set_px(v_fb, 0, 0, RAMP_BRASS[0])
        sheet.set_px(v_fb, 0, 1, gem_core, emissive=emissive)
        sheet.set_px(v_fb, 0, 2, gem_hi, emissive=emissive)
        vial_uvs = {"up": v_cap, "down": v_cap, "north": v_fb, "south": v_fb, "east": v_fb, "west": v_fb}
        cubes.append(make_geo_cube([-3.7, 11.4, -3.1], [1.2, 2.6, 1.0], vial_uvs))
        cubes.append(make_geo_cube([2.5, 11.4, -3.1], [1.2, 2.6, 1.0], vial_uvs))
    else:
        pch_fb = sheet.alloc_rect(2, 3)
        pch_side = sheet.alloc_rect(1, 3)
        pch_cap = sheet.alloc_rect(2, 1)
        sheet.shade_cloth_panel(pch_fb, pouch_ramp, folds=False, ao_top=True, ao_bottom=True)
        sheet.paint_beveled_trim(pch_fb, trim_ramp, horizontal=True, pos=0, dark_ends=False)
        sheet.set_px(pch_fb, 0, 1, trim_ramp[0])
        sheet.fill_face(pch_side, pouch_ramp[3])
        sheet.fill_face(pch_cap, trim_ramp[1])
        pch_uvs = {"up": pch_cap, "down": pch_cap, "north": pch_fb, "south": pch_fb, "east": pch_side, "west": pch_side}
        cubes.append(make_geo_cube([2.0, 11.2, -3.1], [2.0, 2.8, 0.9], pch_uvs))
    return cubes


def build_stormweaver_model():
    sheet = TextureSheet64()

    # --- 1. HAT BRIM (15 x 1 x 15) --- indigo folds + radial AO + ISS-style corner rivets + copper bevel
    brim_top = sheet.alloc_rect(15, 15)
    brim_edge = sheet.alloc_rect(15, 1)
    brim_uvs = {
        "up": brim_top,
        "down": brim_top,
        "north": brim_edge,
        "south": brim_edge,
        "east": brim_edge,
        "west": brim_edge,
    }
    sheet.shade_cloth_panel(brim_top, RAMP_INDIGO, folds=False, ao_top=False, ao_bottom=False)
    for j in range(15):
        for i in range(15):
            # Radial AO shadow ring directly under crown base
            if 3 <= i <= 11 and 3 <= j <= 11:
                sheet.set_px(brim_top, i, j, RAMP_INDIGO[4])
            elif 2 <= i <= 12 and 2 <= j <= 12:
                sheet.set_px(brim_top, i, j, RAMP_INDIGO[3])
            elif i in (1, 13) or j in (1, 13):
                sheet.set_px(brim_top, i, j, RAMP_INDIGO[1] if (i + j) % 2 == 0 else RAMP_INDIGO[2])
            # Copper beveled outer frame
            if i in (0, 14) or j in (0, 14):
                edge_dist = min(i, 14 - i, j, 14 - j)
                mid_dist = min(abs(i - 7), abs(j - 7))
                if (i in (0, 14) and j in (0, 14)):
                    sheet.set_px(brim_top, i, j, RAMP_COPPER[4])
                elif mid_dist <= 1 and (i in (0, 14) or j in (0, 14)):
                    sheet.set_px(brim_top, i, j, RAMP_COPPER[0])
                elif edge_dist == 0:
                    sheet.set_px(brim_top, i, j, RAMP_COPPER[2])
    # 4 corner metallic rivets with bright glint (signature ISS electromancer detail)
    for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)):
        sheet.set_px(brim_top, cx, cy, RAMP_COPPER[0])
    sheet.paint_beveled_trim(brim_edge, RAMP_COPPER, horizontal=True, pos=0, dark_ends=True)

    # 4-tier zero-rotation stepped pointed wizard hat (readable indigo drapery + AO + beveled band)
    def alloc_hat_tier(w: int, h: int, has_unique_front: bool = False):
        cap = sheet.alloc_rect(w, w)
        front = sheet.alloc_rect(w, h)
        side = sheet.alloc_rect(w, h) if has_unique_front else front
        sheet.shade_cloth_panel(cap, RAMP_INDIGO, folds=False, ao_top=False)
        for ix in (0, w - 1):
            sheet.vline(cap, ix, RAMP_INDIGO[3])
        sheet.shade_cloth_panel(front, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=False)
        if side is not front:
            sheet.shade_cloth_panel(side, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=False)
        return {"up": cap, "down": cap, "north": front, "south": side, "east": side, "west": side}

    hat_t1_uvs = alloc_hat_tier(9, 4, has_unique_front=True)
    # Beveled copper hatband with AO seam above & glowing cyan diamond buckle
    sheet.hline(hat_t1_uvs["north"], 1, RAMP_INDIGO[4])
    sheet.hline(hat_t1_uvs["south"], 1, RAMP_INDIGO[4])
    sheet.paint_beveled_trim(hat_t1_uvs["north"], RAMP_COPPER, horizontal=True, pos=2)
    sheet.paint_beveled_trim(hat_t1_uvs["north"], RAMP_COPPER, horizontal=True, pos=3, dark_ends=True)
    for rx in range(9):
        if sheet.get_px(hat_t1_uvs["north"], rx, 3) == RAMP_COPPER[0]:
            sheet.set_px(hat_t1_uvs["north"], rx, 3, RAMP_COPPER[2])
    sheet.paint_beveled_trim(hat_t1_uvs["south"], RAMP_COPPER, horizontal=True, pos=2)
    sheet.hline(hat_t1_uvs["south"], 3, RAMP_COPPER[3])
    # Copper buckle bezel + cyan crystal core + baked rim-light
    for rx in range(3, 6):
        for ry in range(1, 4):
            c = RAMP_COPPER[4] if (ry == 3 and rx in (3, 5)) else (RAMP_COPPER[0] if ry == 1 and rx in (3, 5) else RAMP_COPPER[2])
            sheet.set_px(hat_t1_uvs["north"], rx, ry, c)
    sheet.set_px(hat_t1_uvs["north"], 4, 2, C_CYAN_CORE, emissive=True)
    sheet.set_px(hat_t1_uvs["north"], 4, 1, C_CYAN, emissive=True)
    sheet.set_px(hat_t1_uvs["north"], 4, 3, C_CYAN_MID, emissive=True)
    sheet.apply_cyan_rimlight(hat_t1_uvs["north"], ((4, 1), (4, 2), (4, 3)))

    hat_spire_cap = sheet.alloc_rect(5, 5)
    hat_spire_front = sheet.alloc_rect(5, 8)
    hat_spire_side = sheet.alloc_rect(5, 8)
    sheet.shade_cloth_panel(hat_spire_cap, RAMP_INDIGO, folds=False, ao_top=False)
    sheet.shade_cloth_panel(hat_spire_front, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=False)
    sheet.shade_cloth_panel(hat_spire_side, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=False)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_COPPER, horizontal=True, pos=7, dark_ends=True)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_COPPER, horizontal=True, pos=7, dark_ends=True)
    # Glowing cyan lightning rune stripe up the front of the tilted spire
    for ry, col in ((2, C_CYAN), (3, C_CYAN_CORE), (4, C_CYAN), (5, C_CYAN_MID)):
        sheet.set_px(hat_spire_front, 2, ry, col, emissive=True)
    sheet.apply_cyan_rimlight(hat_spire_front, ((2, 2), (2, 3), (2, 4), (2, 5)))
    hat_spire_uvs = {"up": hat_spire_cap, "down": hat_spire_cap, "north": hat_spire_front, "south": hat_spire_side, "east": hat_spire_side, "west": hat_spire_side}

    hat_tip_cap = sheet.alloc_rect(3, 3)
    hat_tip_side = sheet.alloc_rect(3, 4)
    sheet.shade_cloth_panel(hat_tip_cap, RAMP_INDIGO, folds=False, ao_top=False)
    sheet.set_px(hat_tip_cap, 1, 1, RAMP_COPPER[0])
    sheet.shade_cloth_panel(hat_tip_side, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=False)
    sheet.set_px(hat_tip_side, 1, 0, RAMP_INDIGO[0])
    sheet.set_px(hat_tip_side, 1, 1, C_CYAN_MID, emissive=True)
    hat_tip_uvs = {"up": hat_tip_cap, "down": hat_tip_cap, "north": hat_tip_side, "south": hat_tip_side, "east": hat_tip_side, "west": hat_tip_side}

    # --- 2. BODY TUNIC & BELT (8 x 12 x 4) ---
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    fn = body_uvs["north"]
    # V-neck fold & collar shadow + copper trim
    sheet.paint_beveled_trim(fn, RAMP_COPPER, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, RAMP_COPPER[0])
    sheet.set_px(fn, 4, 1, RAMP_COPPER[1])
    sheet.vline(fn, 3, RAMP_INDIGO[4], 2, 8)
    sheet.vline(fn, 4, RAMP_INDIGO[3], 2, 8)
    # Symmetrical weathered copper runes with top catchlights
    for ry in (2, 4, 6):
        sheet.set_px(fn, 2, ry, RAMP_COPPER[0] if ry == 2 else RAMP_COPPER[1])
        sheet.set_px(fn, 5, ry, RAMP_COPPER[0] if ry == 2 else RAMP_COPPER[1])
    for ry in (3, 5):
        sheet.set_px(fn, 1, ry, RAMP_COPPER[2])
        sheet.set_px(fn, 6, ry, RAMP_COPPER[2])
    # AO shadow above & below leather belt
    sheet.hline(fn, 7, RAMP_INDIGO[4])
    sheet.hline(fn, 10, RAMP_INDIGO[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    # Raised brass/copper buckle
    sheet.set_px(fn, 3, 8, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 8, RAMP_BRASS[1])
    sheet.set_px(fn, 3, 9, RAMP_BRASS[3])
    sheet.set_px(fn, 4, 9, RAMP_BRASS[4])
    fs = body_uvs["south"]
    sheet.paint_beveled_trim(fs, RAMP_COPPER, horizontal=True, pos=0, start=2, end=6)
    # Glowing cyan lightning rune sigil visible through coat's open back window (cols 1..6, rows 0..7)
    for rx, ry, col in (
        (3, 2, C_CYAN), (4, 2, C_CYAN_CORE),
        (2, 3, C_CYAN_MID), (3, 3, C_CYAN_CORE), (5, 3, C_CYAN_MID),
        (3, 4, C_CYAN_CORE), (4, 4, C_CYAN_CORE),
        (2, 5, C_CYAN_MID), (4, 5, C_CYAN_CORE), (5, 5, C_CYAN_MID),
        (3, 6, C_CYAN_MID), (4, 6, C_CYAN),
    ):
        sheet.set_px(fs, rx, ry, col, emissive=True)
    sheet.apply_cyan_rimlight(fs, ((3, 2), (4, 2), (3, 3), (3, 4), (4, 4), (4, 5), (4, 6)))
    sheet.hline(fs, 7, RAMP_INDIGO[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    # Outer Coat Split Tails (8 x 13 x 4)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_COPPER[0] if ry == 1 else (RAMP_COPPER[3] if ry in (8, 9) else RAMP_COPPER[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        col = RAMP_COPPER[1] if ry == 10 else RAMP_COPPER[3]
        sheet.set_px(cn, 2, ry, col)
        sheet.set_px(cn, 5, ry, col)
    sheet.paint_beveled_trim(cn, RAMP_COPPER, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_COPPER, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_INDIGO[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_COPPER[2] if ry < 12 else RAMP_COPPER[4])
        sheet.set_px(cs, 5, ry, RAMP_COPPER[2] if ry < 12 else RAMP_COPPER[4])
    sheet.paint_beveled_trim(cs, RAMP_COPPER, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_COPPER, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_COPPER, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    # --- 3. SLEEVES & FORGED IRON PAULDRONS ---
    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in ("up", "down", "north", "south", "east", "west"):
        sheet.shade_cloth_panel(arm_uvs[f], RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 8, RAMP_INDIGO[4])  # sleeve crease above cuff
        sheet.paint_beveled_trim(r, RAMP_COPPER, horizontal=True, pos=9)
        sheet.hline(r, 10, RAMP_IRON[1])
        sheet.hline(r, 11, RAMP_IRON[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IRON, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_COPPER[3])
    sheet.set_px(sh_uvs["up"], 0, 0, RAMP_COPPER[4])
    sheet.set_px(sh_uvs["up"], 3, 0, RAMP_COPPER[4])
    sheet.set_px(sh_uvs["up"], 1, 0, RAMP_COPPER[1])
    sheet.set_px(sh_uvs["up"], 2, 0, RAMP_COPPER[1])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_COPPER, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_COPPER, horizontal=True, pos=3)

    # --- 4. LEGGINGS (4 x 12 x 4) + BOOTS (4 x 5 x 4) ---
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_COPPER, horizontal=False, pos=1, start=2, end=10)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_COPPER, horizontal=False, pos=2, start=2, end=10)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_INDIGO[4])
    sheet.fill_face(boot_uvs["down"], RAMP_IRON[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_IRON, rivets=False)
        sheet.paint_beveled_trim(r, RAMP_COPPER, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_INDIGO[3])
        sheet.hline(r, 2, RAMP_IRON[1])
        sheet.set_px(r, 1, 2, RAMP_IRON[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_INDIGO, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_COPPER, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_COPPER, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_COPPER, RAMP_BRASS[0], C_CYAN)
    storm_extras = build_caster_3d_extras(sheet, RAMP_COPPER, RAMP_LEATHER, C_CYAN_CORE, C_CYAN, emissive=True)

    # Build exact Iron's Spells bone hierarchy (zero detached rotations)
    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-8.0, 29.0, -8.0], [16, 1, 16], brim_uvs, rotation=[5, 0, 0], pivot=[0, 29.6, 0]),
                make_geo_cube([-4.75, 29.25, -4.75], [9.5, 4.75, 9.5], hat_t1_uvs),
                make_geo_cube([-2.6, 33.4, -2.6], [5.2, 7.6, 5.2], hat_spire_uvs, rotation=[-17.5, 0, 0], pivot=[0, 33.4, -2.0]),
                make_geo_cube([-1.4, 39.6, 0.7], [2.8, 3.6, 2.8], hat_tip_uvs, rotation=[-32, 0, 0], pivot=[0, 39.6, 2.1]),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.68),
            ] + storm_extras,
        },
        {
            "name": "armorLeggingTorsoLayer",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
            ],
        },
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {
            "name": "armorRightArm",
            "parent": "bipedRightArm",
            "pivot": [-5, 22, 0],
            "cubes": [
                make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46),
                make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52),
            ],
        },
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {
            "name": "armorLeftArm",
            "parent": "bipedLeftArm",
            "pivot": [5, 22, 0],
            "cubes": [
                make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46),
                make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.52),
            ],
        },
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {
            "name": "armorLeftLeg",
            "parent": "bipedLeftLeg",
            "pivot": [2, 12, 0],
            "cubes": [
                make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
            ],
        },
        {
            "name": "armorLeftBoot",
            "parent": "bipedLeftLeg",
            "pivot": [2, 12, 0],
            "cubes": [
                make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72),
            ],
        },
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {
            "name": "armorRightLeg",
            "parent": "bipedRightLeg",
            "pivot": [-2, 12, 0],
            "cubes": [
                make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
            ],
        },
        {
            "name": "armorRightBoot",
            "parent": "bipedRightLeg",
            "pivot": [-2, 12, 0],
            "cubes": [
                make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72),
            ],
        },
    ]
    return bones, sheet


def build_paragon_model():
    sheet = TextureSheet64()

    # Forged brim + radial AO + ISS corner rivets + beveled weathered brass rim
    brim_top = sheet.alloc_rect(15, 15)
    brim_edge = sheet.alloc_rect(15, 1)
    brim_uvs = {
        "up": brim_top,
        "down": brim_top,
        "north": brim_edge,
        "south": brim_edge,
        "east": brim_edge,
        "west": brim_edge,
    }
    sheet.shade_metal_plate(brim_top, RAMP_IRON, rivets=False)
    for j in range(15):
        for i in range(15):
            if 3 <= i <= 11 and 3 <= j <= 11:
                sheet.set_px(brim_top, i, j, RAMP_IRON[4])
            elif 2 <= i <= 12 and 2 <= j <= 12:
                sheet.set_px(brim_top, i, j, RAMP_IRON[3])
            if i in (0, 14) or j in (0, 14):
                mid_dist = min(abs(i - 7), abs(j - 7))
                if i in (0, 14) and j in (0, 14):
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[4])
                elif mid_dist <= 1:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[0])
                else:
                    sheet.set_px(brim_top, i, j, RAMP_BRASS[2])
    for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)):
        sheet.set_px(brim_top, cx, cy, RAMP_BRASS[0])
    sheet.paint_beveled_trim(brim_edge, RAMP_BRASS, horizontal=True, pos=0, dark_ends=True)

    # Flat-top structured crown: lower (9x4x9) + upper (8x5x8)
    hat_low_top = sheet.alloc_rect(9, 9)
    hat_low_front = sheet.alloc_rect(9, 4)
    hat_low_side = sheet.alloc_rect(9, 4)
    sheet.shade_metal_plate(hat_low_top, RAMP_IRON, rivets=False)
    sheet.shade_cloth_panel(hat_low_front, RAMP_GRAPHITE, folds=True, ao_top=True)
    sheet.shade_cloth_panel(hat_low_side, RAMP_GRAPHITE, folds=True, ao_top=True)
    sheet.paint_beveled_trim(hat_low_front, RAMP_COPPER, horizontal=True, pos=2)
    sheet.paint_beveled_trim(hat_low_front, RAMP_BRASS, horizontal=True, pos=3)
    sheet.paint_beveled_trim(hat_low_side, RAMP_COPPER, horizontal=True, pos=2)
    sheet.hline(hat_low_side, 3, RAMP_BRASS[3])
    # Glowing cyan core buckle in front + bounce rim-light on brass housing
    for rx in range(3, 6):
        for ry in range(1, 4):
            c = RAMP_BRASS[4] if (ry == 3 and rx in (3, 5)) else (RAMP_BRASS[0] if ry == 1 and rx in (3, 5) else RAMP_BRASS[2])
            sheet.set_px(hat_low_front, rx, ry, c)
    sheet.set_px(hat_low_front, 4, 2, C_CYAN_CORE, emissive=True)
    sheet.set_px(hat_low_front, 4, 1, C_CYAN, emissive=True)
    sheet.apply_cyan_rimlight(hat_low_front, ((4, 1), (4, 2)))

    hat_low_uvs = {
        "up": hat_low_top,
        "down": hat_low_top,
        "north": hat_low_front,
        "south": hat_low_side,
        "east": hat_low_side,
        "west": hat_low_side,
    }

    # Tall pointed Iron's Spellbooks-style wizard spire + curved tip (replaces flat top-hat)
    hat_spire_cap = sheet.alloc_rect(6, 6)
    hat_spire_front = sheet.alloc_rect(6, 8)
    hat_spire_side = sheet.alloc_rect(6, 8)
    sheet.shade_cloth_panel(hat_spire_cap, RAMP_GRAPHITE, folds=False, ao_top=False)
    sheet.shade_cloth_panel(hat_spire_front, RAMP_GRAPHITE, folds=True, ao_top=False, ao_bottom=True)
    sheet.shade_cloth_panel(hat_spire_side, RAMP_GRAPHITE, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_BRASS, horizontal=True, pos=7)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=False, pos=0, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_front, RAMP_BRASS, horizontal=False, pos=5, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_COPPER, horizontal=False, pos=0, start=0, end=7)
    sheet.paint_beveled_trim(hat_spire_side, RAMP_COPPER, horizontal=False, pos=5, start=0, end=7)
    for ry, col in ((1, C_CYAN_MID), (2, C_CYAN), (3, C_CYAN_CORE), (4, C_CYAN_CORE), (5, C_CYAN)):
        sheet.set_px(hat_spire_front, 2, ry, col, emissive=True)
        sheet.set_px(hat_spire_front, 3, ry, C_CYAN if ry != 3 else C_CYAN_CORE, emissive=True)
    sheet.apply_cyan_rimlight(hat_spire_front, ((2, 2), (3, 2), (2, 3), (3, 3), (2, 4), (3, 4)))
    hat_spire_uvs = {"up": hat_spire_cap, "down": hat_spire_cap, "north": hat_spire_front, "south": hat_spire_side, "east": hat_spire_side, "west": hat_spire_side}

    hat_tip_cap = sheet.alloc_rect(3, 3)
    hat_tip_side = sheet.alloc_rect(3, 4)
    sheet.fill_face(hat_tip_cap, RAMP_BRASS[0])
    sheet.shade_cloth_panel(hat_tip_side, RAMP_GRAPHITE, folds=True, ao_top=False, ao_bottom=True)
    sheet.paint_beveled_trim(hat_tip_side, RAMP_BRASS, horizontal=True, pos=0)
    sheet.set_px(hat_tip_side, 1, 1, C_CYAN_CORE, emissive=True)
    sheet.set_px(hat_tip_side, 1, 2, C_CYAN, emissive=True)
    hat_tip_uvs = {"up": hat_tip_cap, "down": hat_tip_cap, "north": hat_tip_side, "south": hat_tip_side, "east": hat_tip_side, "west": hat_tip_side}

    # Flat 2D high-res glowing cyan diamond rune decal (only south face visible, zero 3D box edges)
    sig_fb = sheet.alloc_rect(8, 8)
    sig_empty = sheet.alloc_rect(1, 1)
    sheet.fill_face(sig_empty, C_TRANSPARENT)
    for sy in range(8):
        for sx in range(8):
            dist = abs(sx - 3.5) + abs(sy - 3.5)
            if dist > 4.6:
                sheet.set_px(sig_fb, sx, sy, C_TRANSPARENT)
            elif dist >= 3.2:
                sheet.set_px(sig_fb, sx, sy, RAMP_BRASS[0] if sy < 4 else RAMP_BRASS[2])
            elif dist >= 2.0:
                sheet.set_px(sig_fb, sx, sy, C_CYAN if (sx + sy) % 2 == 0 else C_CYAN_CORE, emissive=True)
            elif sx in (3, 4) and sy in (3, 4):
                sheet.set_px(sig_fb, sx, sy, C_CYAN_CORE, emissive=True)
            else:
                sheet.set_px(sig_fb, sx, sy, C_TRANSPARENT)
    back_sigil_uvs = {"up": sig_empty, "down": sig_empty, "north": sig_empty, "south": sig_fb, "east": sig_empty, "west": sig_empty}

    # Brass lightning conductor prongs (1x3x1, bright specular top -> dark bronze base)
    prong_uvs = sheet.alloc_box(1, 3, 1)
    sheet.paint_all_faces(prong_uvs, RAMP_BRASS[3])
    sheet.fill_face(prong_uvs["up"], RAMP_BRASS[0])
    for f in ("north", "south", "east", "west"):
        sheet.set_px(prong_uvs[f], 0, 0, RAMP_BRASS[0])
        sheet.set_px(prong_uvs[f], 0, 1, RAMP_BRASS[2])
        sheet.set_px(prong_uvs[f], 0, 2, RAMP_BRASS[4])

    # --- 2. CHESTPLATE & BACK HARNESS (8 x 12 x 4) ---
    body_uvs = sheet.alloc_box(8, 12, 4)
    for f in body_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IRON, rivets=False)
    fn = body_uvs["north"]
    sheet.paint_beveled_trim(fn, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    sheet.set_px(fn, 3, 1, C_CYAN_CORE, emissive=True)
    sheet.set_px(fn, 4, 1, C_CYAN_CORE, emissive=True)
    # Sculpted dark iron chest spine + 3 hot cyan glowing ribs + baked rim-light
    for ry in range(2, 7):
        sheet.set_px(fn, 3, ry, RAMP_BRASS[4] if ry % 2 else RAMP_BRASS[3])
        sheet.set_px(fn, 4, ry, RAMP_BRASS[3] if ry % 2 else RAMP_BRASS[2])
    em_chest = [(3, 1), (4, 1)]
    for ry in (2, 4, 6):
        sheet.set_px(fn, 1, ry, C_CYAN, emissive=True)
        sheet.set_px(fn, 2, ry, C_CYAN_CORE, emissive=True)
        sheet.set_px(fn, 5, ry, C_CYAN_CORE, emissive=True)
        sheet.set_px(fn, 6, ry, C_CYAN, emissive=True)
        em_chest.extend([(1, ry), (2, ry), (5, ry), (6, ry)])
    sheet.apply_cyan_rimlight(fn, em_chest)
    for ry in (3, 5):
        sheet.set_px(fn, 0, ry, RAMP_BRASS[3])
        sheet.set_px(fn, 7, ry, RAMP_BRASS[3])
    # AO shadow above & below leather belt + bright brass buckle
    sheet.hline(fn, 7, RAMP_IRON[4])
    sheet.hline(fn, 10, RAMP_GRAPHITE[4])
    sheet.paint_beveled_trim(fn, RAMP_LEATHER, horizontal=True, pos=8, dark_ends=False)
    sheet.hline(fn, 9, RAMP_LEATHER[4])
    sheet.set_px(fn, 3, 8, RAMP_BRASS[0])
    sheet.set_px(fn, 4, 8, RAMP_BRASS[1])
    sheet.set_px(fn, 3, 9, RAMP_BRASS[3])
    sheet.set_px(fn, 4, 9, RAMP_BRASS[4])
    # Back crossed brass X-harness with AO drop-shadows underneath straps
    fs = body_uvs["south"]
    sheet.shade_cloth_panel(fs, RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(fs, RAMP_BRASS, horizontal=True, pos=0, start=1, end=7)
    for ry in range(1, 8):
        x_a = 1 + (ry - 1) * 5 // 6
        x_b = 6 - (ry - 1) * 5 // 6
        # AO shadow pixel below each strap
        if ry + 1 < 8:
            sheet.set_px(fs, x_a, ry + 1, RAMP_GRAPHITE[4])
            sheet.set_px(fs, x_b, ry + 1, RAMP_GRAPHITE[4])
        col = RAMP_BRASS[0] if ry in (3, 4) else (RAMP_BRASS[1] if ry in (2, 5) else RAMP_BRASS[3])
        sheet.set_px(fs, x_a, ry, col)
        sheet.set_px(fs, x_b, ry, col)
    sheet.set_px(fs, 3, 3, RAMP_BRASS[0])
    sheet.set_px(fs, 4, 3, RAMP_BRASS[1])
    sheet.set_px(fs, 3, 4, RAMP_COPPER[2])
    sheet.set_px(fs, 4, 4, RAMP_BRASS[4])
    sheet.hline(fs, 8, RAMP_LEATHER[2])
    sheet.hline(fs, 9, RAMP_LEATHER[4])
    for f in ("east", "west"):
        sheet.hline(body_uvs[f], 8, RAMP_LEATHER[2])
        sheet.hline(body_uvs[f], 9, RAMP_LEATHER[4])

    # Coat (8 x 13 x 4)
    coat_uvs = sheet.alloc_box(8, 13, 4)
    for f in ("north", "south", "east", "west"):
        sheet.shade_cloth_panel(coat_uvs[f], RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    cn = coat_uvs["north"]
    for ry in range(13):
        for rx in range(8):
            if ry <= 9 and 1 <= rx <= 6:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
            elif ry >= 10 and 2 <= rx <= 5:
                sheet.set_px(cn, rx, ry, C_TRANSPARENT)
    for ry in range(0, 10):
        col = RAMP_BRASS[0] if ry == 1 else (RAMP_BRASS[3] if ry in (8, 9) else RAMP_BRASS[2])
        sheet.set_px(cn, 1, ry, col)
        sheet.set_px(cn, 6, ry, col)
    for ry in range(10, 13):
        col = RAMP_BRASS[1] if ry == 10 else RAMP_BRASS[3]
        sheet.set_px(cn, 2, ry, col)
        sheet.set_px(cn, 5, ry, col)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cn, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    cs = coat_uvs["south"]
    for ry in range(0, 8):
        for rx in range(1, 7):
            sheet.set_px(cs, rx, ry, C_TRANSPARENT)
    sheet.hline(cs, 8, RAMP_LEATHER[4], 1, 7)
    sheet.hline(cs, 9, RAMP_GRAPHITE[4], 1, 7)
    for ry in range(10, 13):
        sheet.set_px(cs, 3, ry, C_TRANSPARENT)
        sheet.set_px(cs, 4, ry, C_TRANSPARENT)
        sheet.set_px(cs, 2, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
        sheet.set_px(cs, 5, ry, RAMP_BRASS[2] if ry < 12 else RAMP_BRASS[4])
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=0, end=3, dark_ends=False)
    sheet.paint_beveled_trim(cs, RAMP_BRASS, horizontal=True, pos=12, start=5, end=8, dark_ends=False)
    for f in ("east", "west"):
        sheet.paint_beveled_trim(coat_uvs[f], RAMP_BRASS, horizontal=True, pos=12)
        sheet.hline(coat_uvs[f], 8, RAMP_LEATHER[4])
    sheet.fill_face(coat_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(coat_uvs["down"], C_TRANSPARENT)

    collar_uvs = sheet.alloc_box(9, 2, 5)
    for f in ("south", "east", "west"):
        sheet.shade_metal_plate(collar_uvs[f], RAMP_IRON, rivets=False)
        sheet.paint_beveled_trim(collar_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(collar_uvs[f], 1, RAMP_COPPER[4])
    sheet.fill_face(collar_uvs["north"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["up"], C_TRANSPARENT)
    sheet.fill_face(collar_uvs["down"], C_TRANSPARENT)

    # --- 3. SLEEK SLEEVES, BRACERS & REINFORCED IRON PAULDRONS ---
    arm_uvs = sheet.alloc_box(4, 12, 4)
    for f in arm_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    for f in ("north", "south", "east", "west"):
        r = arm_uvs[f]
        sheet.hline(r, 7, RAMP_GRAPHITE[4])
        sheet.paint_beveled_trim(r, RAMP_COPPER, horizontal=True, pos=8)
        sheet.hline(r, 9, RAMP_IRON[1])
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=10)
        sheet.hline(r, 11, RAMP_IRON[4])

    sh_uvs = sheet.alloc_box(4, 4, 4)
    for f in sh_uvs.values():
        sheet.shade_metal_plate(f, RAMP_IRON, rivets=(f == sh_uvs["up"]))
    sheet.border_rect(sh_uvs["up"], RAMP_BRASS[3])
    sheet.set_px(sh_uvs["up"], 0, 0, RAMP_BRASS[4])
    sheet.set_px(sh_uvs["up"], 3, 0, RAMP_BRASS[4])
    sheet.set_px(sh_uvs["up"], 1, 0, RAMP_BRASS[0])
    sheet.set_px(sh_uvs["up"], 2, 0, RAMP_BRASS[0])
    for f in ("north", "south", "east", "west"):
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_BRASS, horizontal=True, pos=0)
        sheet.paint_beveled_trim(sh_uvs[f], RAMP_COPPER, horizontal=True, pos=3)

    # --- 4. LEGGINGS + BOOTS WITH SNUG SIDE CYAN CONDUIT NODES ---
    leg_uvs = sheet.alloc_box(4, 12, 4)
    for f in leg_uvs.values():
        sheet.shade_cloth_panel(f, RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    sheet.paint_beveled_trim(leg_uvs["west"], RAMP_BRASS, horizontal=False, pos=1, start=2, end=9)
    sheet.paint_beveled_trim(leg_uvs["east"], RAMP_BRASS, horizontal=False, pos=2, start=2, end=9)

    boot_uvs = sheet.alloc_box(4, 5, 4)
    sheet.fill_face(boot_uvs["up"], RAMP_GRAPHITE[4])
    sheet.fill_face(boot_uvs["down"], RAMP_IRON[4])
    for f in ("north", "south", "east", "west"):
        r = boot_uvs[f]
        sheet.shade_metal_plate(r, RAMP_IRON, rivets=False)
        sheet.paint_beveled_trim(r, RAMP_BRASS, horizontal=True, pos=0)
        sheet.hline(r, 1, RAMP_IRON[3])
        sheet.hline(r, 2, RAMP_IRON[1])
        sheet.set_px(r, 1, 2, RAMP_IRON[0])
    # Subtle baked cyan bounce on outer boot sides next to conduit pod
    sheet.set_px(boot_uvs["east"], 1, 2, C_RIM_CYAN_1)
    sheet.set_px(boot_uvs["east"], 2, 2, C_RIM_CYAN_1)
    sheet.set_px(boot_uvs["west"], 1, 2, C_RIM_CYAN_1)
    sheet.set_px(boot_uvs["west"], 2, 2, C_RIM_CYAN_1)

    conduit_uvs = sheet.alloc_box(1, 3, 2)
    sheet.paint_all_faces(conduit_uvs, RAMP_COPPER[4])
    for f in ("east", "west"):
        r = conduit_uvs[f]
        sheet.set_px(r, 0, 1, C_CYAN, emissive=True)
        sheet.set_px(r, 1, 1, C_CYAN_CORE, emissive=True)
        sheet.apply_cyan_rimlight(r, ((0, 1), (1, 1)))
    sheet.set_px(conduit_uvs["north"], 0, 1, C_CYAN, emissive=True)
    sheet.set_px(conduit_uvs["south"], 0, 1, C_CYAN, emissive=True)
    sheet.fill_face(conduit_uvs["up"], RAMP_BRASS[0])

    waist_fb = sheet.alloc_rect(8, 5)
    waist_side = sheet.alloc_rect(4, 5)
    waist_cap = sheet.alloc_rect(8, 4)
    sheet.shade_cloth_panel(waist_fb, RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    sheet.shade_cloth_panel(waist_side, RAMP_GRAPHITE, folds=True, ao_top=True, ao_bottom=True)
    sheet.fill_face(waist_cap, C_TRANSPARENT)
    sheet.paint_beveled_trim(waist_fb, RAMP_BRASS, horizontal=True, pos=0)
    sheet.paint_beveled_trim(waist_side, RAMP_BRASS, horizontal=True, pos=0)
    waist_uvs = {"up": waist_cap, "down": waist_cap, "north": waist_fb, "south": waist_fb, "east": waist_side, "west": waist_side}

    paint_caster_micro_decor(sheet, body_uvs, coat_uvs, arm_uvs, sh_uvs, boot_uvs, RAMP_BRASS, RAMP_COPPER[0], C_CYAN_CORE, emissive=True)
    paragon_extras = build_caster_3d_extras(sheet, RAMP_BRASS, RAMP_LEATHER, C_CYAN_CORE, C_CYAN, emissive=True)

    bones = [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {
            "name": "armorHead",
            "parent": "bipedHead",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-8.0, 29.0, -8.0], [16, 1, 16], brim_uvs, rotation=[5, 0, 0], pivot=[0, 29.6, 0]),
                make_geo_cube([-4.75, 29.25, -4.75], [9.5, 4.75, 9.5], hat_low_uvs),
                make_geo_cube([-2.75, 33.4, -2.75], [5.5, 8.0, 5.5], hat_spire_uvs, rotation=[-17.5, 0, 0], pivot=[0, 33.4, -2.0]),
                make_geo_cube([-1.5, 40.0, 0.85], [3.0, 4.0, 3.0], hat_tip_uvs, rotation=[-32, 0, 0], pivot=[0, 40.0, 2.3]),
                # Stepped brass lightning-conductor prongs attached flush to lower crown
                make_geo_cube([-4.9, 32.2, -4.9], [1, 2.5, 1], prong_uvs),
                make_geo_cube([-4.2, 34.4, -4.9], [1, 2.0, 1], prong_uvs),
                make_geo_cube([3.9, 32.2, -4.9], [1, 2.5, 1], prong_uvs),
                make_geo_cube([3.2, 34.4, -4.9], [1, 2.0, 1], prong_uvs),
            ],
        },
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {
            "name": "armorBody",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 12, 4], body_uvs, inflate=0.52),
                make_geo_cube([-4, 10.5, -2], [8, 13.5, 4], coat_uvs, inflate=0.70),
                make_geo_cube([-4.5, 23, -2.5], [9, 2, 5], collar_uvs, inflate=0.25),
                make_geo_cube([-2.5, 16.0, 2.58], [5.0, 5.0, 0.05], back_sigil_uvs),
            ] + paragon_extras,
        },
        {
            "name": "armorLeggingTorsoLayer",
            "parent": "bipedBody",
            "pivot": [0, 24, 0],
            "cubes": [
                make_geo_cube([-4, 12, -2], [8, 5, 4], waist_uvs, inflate=0.44),
            ],
        },
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {
            "name": "armorRightArm",
            "parent": "bipedRightArm",
            "pivot": [-5, 22, 0],
            "cubes": [
                make_geo_cube([-8, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46),
                make_geo_cube([-8.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55),
            ],
        },
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {
            "name": "armorLeftArm",
            "parent": "bipedLeftArm",
            "pivot": [5, 22, 0],
            "cubes": [
                make_geo_cube([4, 12, -2], [4, 12, 4], arm_uvs, inflate=0.46),
                make_geo_cube([4.2, 20.5, -2], [4, 4, 4], sh_uvs, inflate=0.55),
            ],
        },
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {
            "name": "armorLeftLeg",
            "parent": "bipedLeftLeg",
            "pivot": [2, 12, 0],
            "cubes": [
                make_geo_cube([0, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
            ],
        },
        {
            "name": "armorLeftBoot",
            "parent": "bipedLeftLeg",
            "pivot": [2, 12, 0],
            "cubes": [
                make_geo_cube([0, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72),
                make_geo_cube([4.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs),
            ],
        },
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {
            "name": "armorRightLeg",
            "parent": "bipedRightLeg",
            "pivot": [-2, 12, 0],
            "cubes": [
                make_geo_cube([-4, 0, -2], [4, 12, 4], leg_uvs, inflate=0.46),
            ],
        },
        {
            "name": "armorRightBoot",
            "parent": "bipedRightLeg",
            "pivot": [-2, 12, 0],
            "cubes": [
                make_geo_cube([-4, 0, -2], [4, 5, 4], boot_uvs, inflate=0.72),
                make_geo_cube([-5.1, 1.0, -1.0], [1, 2.5, 2], conduit_uvs),
            ],
        },
    ]
    return bones, sheet


def to_geckolib_json(bones):
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.unknown",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": 5.5,
                    "visible_bounds_offset": [0, 2.25, 0],
                },
                "bones": bones,
            }
        ],
    }


def to_bbmodel_json(name: str, bones, tex_128: Image.Image):
    import base64
    import io

    buf = io.BytesIO()
    tex_128.save(buf, format="PNG")
    b64 = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")
    tex_uuid = str(uuid.uuid4())

    elements = []
    outliner = []
    bone_map = {}

    for b in bones:
        b_uuid = str(uuid.uuid4())
        children = []
        for idx, c in enumerate(b.get("cubes", [])):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            inf = c.get("inflate", 0.0)
            c_uuid = str(uuid.uuid4())
            faces = {}
            for fname, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                faces[fname] = {"uv": [u, v, u + su, v + sv], "texture": 0}
            el = {
                "name": f"{b['name']}_{idx}",
                "box_uv": False,
                "rescale": False,
                "locked": False,
                "from": [ox, oy, oz],
                "to": [ox + sx, oy + sy, oz + sz],
                "inflate": inf,
                "origin": c.get("pivot", b["pivot"]),
                "rotation": c.get("rotation", [0, 0, 0]),
                "faces": faces,
                "type": "cube",
                "uuid": c_uuid,
            }
            elements.append(el)
            children.append(c_uuid)
        grp = {
            "name": b["name"],
            "origin": b["pivot"],
            "rotation": [0, 0, 0],
            "color": 0,
            "uuid": b_uuid,
            "export": True,
            "mirror_uv": False,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "children": children,
        }
        bone_map[b["name"]] = (grp, b.get("parent"))

    for b in bones:
        grp, parent_name = bone_map[b["name"]]
        if parent_name and parent_name in bone_map:
            bone_map[parent_name][0]["children"].append(grp)
        else:
            outliner.append(grp)

    return {
        "meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": False},
        "name": name,
        "model_identifier": "",
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": 128, "height": 128},
        "elements": elements,
        "outliner": outliner,
        "textures": [
            {
                "path": f"{name}.png",
                "name": f"{name}.png",
                "folder": "",
                "namespace": "",
                "id": "0",
                "width": 128,
                "height": 128,
                "uv_width": 128,
                "uv_height": 128,
                "particle": False,
                "layers_enabled": False,
                "render_mode": "default",
                "render_sides": "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "saved": True,
                "uuid": tex_uuid,
                "source": b64,
            }
        ],
    }


def make_icons(tier_id: str, is_paragon: bool):
    """Creates crisp 16x16 vanilla-style pixel-art item icons with 5-stop shading."""
    cramp = RAMP_GRAPHITE if is_paragon else RAMP_INDIGO
    tramp = RAMP_BRASS if is_paragon else RAMP_COPPER
    iramp = RAMP_IRON

    out_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    out_dir.mkdir(parents=True, exist_ok=True)
    model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    model_dir.mkdir(parents=True, exist_ok=True)

    def put_sym(img, x, y, col):
        img.putpixel((x, y), col)
        img.putpixel((15 - x, y), col)

    # 1. Helmet (Hat)
    hat = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    if is_paragon:
        for x in range(5, 8):
            put_sym(hat, x, 3, tramp[0] if x == 5 else tramp[2])
            for y in range(4, 9):
                if x == 5:
                    col = tramp[1] if y < 6 else tramp[3]
                else:
                    col = cramp[1 if (x == 6 and y < 7) else 2]
                put_sym(hat, x, y, col)
        for y in range(4, 9):
            px = 3 if y in (4, 5) else 4
            put_sym(hat, px, y, tramp[0] if y == 4 else (tramp[1] if y == 5 else tramp[3]))
        for x in range(4, 8):
            put_sym(hat, x, 9, tramp[1] if x >= 6 else tramp[3])
            put_sym(hat, x, 10, tramp[4] if x == 4 else tramp[2])
        hat.putpixel((7, 9), C_CYAN_CORE)
        hat.putpixel((8, 9), C_CYAN_CORE)
        hat.putpixel((7, 10), C_CYAN)
        hat.putpixel((8, 10), C_CYAN)
        for x in range(1, 8):
            put_sym(hat, x, 11, tramp[1] if x <= 2 else iramp[2])
            put_sym(hat, x, 12, tramp[4] if x <= 2 else iramp[4])
    else:
        hat.putpixel((9, 2), cramp[0])
        hat.putpixel((8, 3), cramp[1])
        hat.putpixel((9, 3), cramp[2])
        for y in range(4, 6):
            for x in range(6, 10):
                hat.putpixel((x, y), cramp[1] if x == 6 else (cramp[3] if x == 9 else cramp[2]))
        for y in range(6, 9):
            for x in range(5, 11):
                hat.putpixel((x, y), cramp[1] if x in (5, 6) else (cramp[4] if x == 10 else cramp[2]))
        for x in range(4, 12):
            hat.putpixel((x, 9), tramp[0] if x in (7, 8) else (tramp[3] if x in (4, 11) else tramp[2]))
            hat.putpixel((x, 10), tramp[4] if x in (4, 11) else tramp[3])
        hat.putpixel((7, 9), C_CYAN_CORE)
        hat.putpixel((8, 9), C_CYAN_CORE)
        hat.putpixel((7, 10), C_CYAN)
        hat.putpixel((8, 10), C_CYAN_MID)
        for x in range(1, 8):
            put_sym(hat, x, 11, tramp[1] if x == 1 else (cramp[1] if x <= 3 else cramp[3]))
            put_sym(hat, x, 12, tramp[4] if x <= 2 else cramp[4])
    hat.save(out_dir / f"{tier_id}_helmet.png")

    # 2. Chestplate (Robes)
    chest = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(2, 6):
            if y == 2:
                col = tramp[0] if x in (3, 4) else tramp[3]
            elif x == 2:
                col = tramp[3]
            else:
                col = iramp[1 if y == 3 else 2]
            put_sym(chest, x, y, col)
    for y in range(5, 10):
        for x in range(2, 4):
            put_sym(chest, x, y, tramp[2] if y == 9 else (cramp[3] if x == 2 else cramp[2]))
    for y in range(3, 14):
        for x in range(4, 8):
            col = cramp[2]
            if x == 4 and y >= 4:
                col = tramp[1] if y < 8 else tramp[3]
            elif is_paragon and x in (5, 6) and y in (5, 7):
                col = C_CYAN_CORE if x == 6 else C_CYAN
            elif is_paragon and x == 5 and y in (4, 6):
                col = C_RIM_CYAN_1
            elif not is_paragon and x == 5 and y in (4, 6):
                col = tramp[0 if y == 4 else 1]
            elif not is_paragon and x == 7 and y in (4, 5, 6):
                col = cramp[3]
            elif y == 8:
                col = cramp[4]
            elif y == 9:
                col = RAMP_LEATHER[2]
            elif y >= 11 and x == 7:
                col = C_TRANSPARENT
            elif y >= 11 and x == 6:
                col = tramp[2] if y < 13 else tramp[4]
            put_sym(chest, x, y, col)
    chest.putpixel((7, 9), tramp[0])
    chest.putpixel((8, 9), tramp[1])
    chest.save(out_dir / f"{tier_id}_chestplate.png")

    # 3. Leggings
    legs = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(2, 5):
        for x in range(4, 8):
            put_sym(legs, x, y, tramp[1 if x >= 6 else 3] if y == 2 else cramp[2])
    for y in range(5, 14):
        for x in range(4, 7):
            if x == 4 and y < 12:
                col = tramp[2 if y % 3 else 0]
            elif x == 5:
                col = cramp[1 if y < 9 else 2]
            else:
                col = cramp[3]
            if y == 13:
                col = tramp[4]
            put_sym(legs, x, y, col)
    legs.save(out_dir / f"{tier_id}_leggings.png")

    # 4. Boots
    boots = Image.new("RGBA", (16, 16), C_TRANSPARENT)
    for y in range(6, 13):
        for x in range(3, 6):
            if y == 6:
                col = tramp[1 if x == 4 else 3]
            elif y == 7:
                col = cramp[3]
            elif y == 12:
                col = iramp[4]
            elif is_paragon and x == 3 and y in (9, 10):
                col = C_CYAN_CORE if y == 9 else C_CYAN
            elif is_paragon and x == 4 and y in (9, 10):
                col = C_RIM_CYAN_1
            elif y in (9, 10):
                col = iramp[1 if x == 4 else 2]
            else:
                col = iramp[2]
            put_sym(boots, x, y, col)
    for x in range(2, 6):
        put_sym(boots, x, 11, tramp[2] if x == 2 else iramp[1 if x == 3 else 2])
        put_sym(boots, x, 12, iramp[4])
    boots.save(out_dir / f"{tier_id}_boots.png")

    for slot in ("helmet", "chestplate", "leggings", "boots"):
        m_json = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"swampwanderer:item/{tier_id}_{slot}"},
        }
        with open(model_dir / f"{tier_id}_{slot}.json", "w", encoding="utf-8") as f:
            json.dump(m_json, f, indent=2)
    return (hat, chest, legs, boots)


def render_model_preview(bones, tex_128: Image.Image, em_128: Image.Image, yaw_deg: float, pitch_deg: float, out_w=320, out_h=440):
    """Lightweight software orthographic voxel-face renderer with UV sampling + depth buffer."""
    img = Image.new("RGBA", (out_w, out_h), (0, 0, 0, 0))
    px = img.load()
    zbuf = [[-1e9] * out_w for _ in range(out_h)]

    tex_px = tex_128.load()
    em_px = em_128.load()

    cy = math.cos(math.radians(yaw_deg))
    sy = math.sin(math.radians(yaw_deg))
    cp = math.cos(math.radians(pitch_deg))
    sp = math.sin(math.radians(pitch_deg))

    def rot_vec(v, pivot, rot):
        rx, ry, rz = [math.radians(a) for a in rot]
        x, y, z = v[0] - pivot[0], v[1] - pivot[1], v[2] - pivot[2]
        # Z -> Y -> X (Bedrock/Blockbench Euler)
        if rx:
            c, s = math.cos(rx), math.sin(rx)
            y, z = y * c - z * s, y * s + z * c
        if ry:
            c, s = math.cos(ry), math.sin(ry)
            x, z = x * c + z * s, -x * s + z * c
        if rz:
            c, s = math.cos(rz), math.sin(rz)
            x, y = x * c - y * s, x * s + y * c
        return (x + pivot[0], y + pivot[1], z + pivot[2])

    def cam(v):
        # Center around Y=20
        x, y, z = v[0], v[1] - 20.0, v[2]
        # Camera yaw around Y, then pitch around X
        x1 = x * cy + z * sy
        z1 = -x * sy + z * cy
        y2 = y * cp - z1 * sp
        z2 = y * sp + z1 * cp
        scale = 8.4
        sx = out_w * 0.5 + x1 * scale
        sy_screen = out_h * 0.54 - y2 * scale
        return (sx, sy_screen, z2)

    # Light directional shade per face normal
    def raster_quad(pts3d, uv_box, is_em=False):
        pts2d = [cam(p) for p in pts3d]
        # Screen-space normal cull / face shade
        e1x, e1y = pts2d[1][0] - pts2d[0][0], pts2d[1][1] - pts2d[0][1]
        e2x, e2y = pts2d[2][0] - pts2d[0][0], pts2d[2][1] - pts2d[0][1]
        cross = e1x * e2y - e1y * e2x
        # Back-face check in screen Y-down coords (cross > 0 or < 0 depending on winding; draw double-sided with shade)
        u0, v0 = uv_box["uv"]
        su, sv = uv_box["uv_size"]
        if su == 0 or sv == 0:
            return
        # Approximate shading from 3d normal
        ux, uy, uz = pts3d[1][0] - pts3d[0][0], pts3d[1][1] - pts3d[0][1], pts3d[1][2] - pts3d[0][2]
        vx, vy, vz = pts3d[2][0] - pts3d[0][0], pts3d[2][1] - pts3d[0][1], pts3d[2][2] - pts3d[0][2]
        nx = uy * vz - uz * vy
        ny = uz * vx - ux * vz
        nz = ux * vy - uy * vx
        nlen = math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6
        nx, ny, nz = nx / nlen, ny / nlen, nz / nlen
        # Check facing towards camera (cam looks along +Z in cam space)
        c_n = rot_vec((nx, ny, nz), (0, 0, 0), (0, 0, 0))
        z_cam_n = (-nx * sy + nz * cy) * cp + ny * sp
        if z_cam_n < -0.05:
            pass  # still let thin double-sided coats draw if needed, or skip strictly backfacing
        light = max(0.62, min(1.08, 0.80 + 0.18 * ny + 0.12 * abs(nz) - 0.08 * nx))

        min_x = max(0, int(math.floor(min(p[0] for p in pts2d))))
        max_x = min(out_w - 1, int(math.ceil(max(p[0] for p in pts2d))))
        min_y = max(0, int(math.floor(min(p[1] for p in pts2d))))
        max_y = min(out_h - 1, int(math.ceil(max(p[1] for p in pts2d))))

        # Split quad into two tris (0,1,2) and (0,2,3)
        tris = [
            ((pts2d[0], pts2d[1], pts2d[2]), ((0, 0), (1, 0), (1, 1))),
            ((pts2d[0], pts2d[2], pts2d[3]), ((0, 0), (1, 1), (0, 1))),
        ]
        for (p0, p1, p2), (t0, t1, t2) in tris:
            denom = (p1[1] - p2[1]) * (p0[0] - p2[0]) + (p2[0] - p1[0]) * (p0[1] - p2[1])
            if abs(denom) < 1e-5:
                continue
            for py_i in range(min_y, max_y + 1):
                for px_i in range(min_x, max_x + 1):
                    w0 = ((p1[1] - p2[1]) * (px_i + 0.5 - p2[0]) + (p2[0] - p1[0]) * (py_i + 0.5 - p2[1])) / denom
                    w1 = ((p2[1] - p0[1]) * (px_i + 0.5 - p2[0]) + (p0[0] - p2[0]) * (py_i + 0.5 - p2[1])) / denom
                    w2 = 1.0 - w0 - w1
                    if w0 >= -0.001 and w1 >= -0.001 and w2 >= -0.001:
                        z_val = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
                        if z_val > zbuf[py_i][px_i]:
                            uu = w0 * t0[0] + w1 * t1[0] + w2 * t2[0]
                            vv = w0 * t0[1] + w1 * t1[1] + w2 * t2[1]
                            tx = min(127, max(0, int(u0 + uu * su)))
                            ty = min(127, max(0, int(v0 + vv * sv)))
                            ec = em_px[tx, ty]
                            bc = tex_px[tx, ty]
                            col = ec if (ec[3] > 20) else bc
                            if col[3] < 20:
                                continue
                            zbuf[py_i][px_i] = z_val
                            if ec[3] > 20:
                                px[px_i, py_i] = ec
                            else:
                                px[px_i, py_i] = (
                                    min(255, int(col[0] * light)),
                                    min(255, int(col[1] * light)),
                                    min(255, int(col[2] * light)),
                                    255,
                                )

    for b in bones:
        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy_, sz = c["size"]
            inf = c.get("inflate", 0.0)
            x0, y0, z0 = ox - inf, oy - inf, oz - inf
            x1, y1, z1 = ox + sx + inf, oy + sy_ + inf, oz + sz + inf
            rot = c.get("rotation")
            piv = c.get("pivot", b["pivot"])

            def V(x, y, z):
                return rot_vec((x, y, z), piv, rot) if rot else (x, y, z)

            # Standard Bedrock face vertex ordering matching UV top-left -> bottom-right
            faces = {
                "north": [V(x0, y1, z0), V(x1, y1, z0), V(x1, y0, z0), V(x0, y0, z0)],
                "south": [V(x1, y1, z1), V(x0, y1, z1), V(x0, y0, z1), V(x1, y0, z1)],
                "west": [V(x1, y1, z0), V(x1, y1, z1), V(x1, y0, z1), V(x1, y0, z0)],
                "east": [V(x0, y1, z1), V(x0, y1, z0), V(x0, y0, z0), V(x0, y0, z1)],
                "up": [V(x0, y1, z1), V(x1, y1, z1), V(x1, y1, z0), V(x0, y1, z0)],
                "down": [V(x0, y0, z0), V(x1, y0, z0), V(x1, y0, z1), V(x0, y0, z1)],
            }
            for fname, quad in faces.items():
                if fname in c["uv"]:
                    raster_quad(quad, c["uv"][fname])
    return img


def validate_geo(geo_obj, name: str):
    g0 = geo_obj["minecraft:geometry"][0]
    desc = g0["description"]
    assert (desc["texture_width"], desc["texture_height"]) == (128, 128), f"{name}: must be 128x128"
    expected_bones = {
        "bipedHead", "armorHead", "bipedBody", "armorBody", "armorLeggingTorsoLayer",
        "bipedRightArm", "armorRightArm", "bipedLeftArm", "armorLeftArm",
        "bipedLeftLeg", "armorLeftLeg", "armorLeftBoot",
        "bipedRightLeg", "armorRightLeg", "armorRightBoot",
    }
    found_bones = {b["name"] for b in g0["bones"]}
    assert found_bones == expected_bones, f"{name}: missing/extra bones {expected_bones ^ found_bones}"
    for b in g0["bones"]:
        for c in b.get("cubes", []):
            for fname, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                assert 0 <= u <= u + su <= 128, f"{name} {b['name']}.{fname} U out of range: {u}+{su}"
                assert 0 <= v <= v + sv <= 128, f"{name} {b['name']}.{fname} V out of range: {v}+{sv}"


def main():
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    geo_dir.mkdir(parents=True, exist_ok=True)
    tex_dir.mkdir(parents=True, exist_ok=True)
    bb_dir.mkdir(parents=True, exist_ok=True)

    sets = [
        ("stormweaver", build_stormweaver_model, False),
        ("high_voltage_paragon", build_paragon_model, True),
    ]

    preview = Image.new("RGBA", (1320, 940), (19, 28, 44, 255))
    draw = ImageDraw.Draw(preview)

    for row_idx, (name, builder, is_paragon) in enumerate(sets):
        bones, sheet = builder()
        tex_128 = sheet.base.resize((128, 128), Image.Resampling.NEAREST)
        em_128 = sheet.emissive.resize((128, 128), Image.Resampling.NEAREST)

        geo_obj = to_geckolib_json(bones)
        validate_geo(geo_obj, name)

        with open(geo_dir / f"{name}.geo.json", "w", encoding="utf-8") as f:
            json.dump(geo_obj, f, indent=2)

        tex_128.save(tex_dir / f"{name}.png")
        em_128.save(tex_dir / f"{name}_e.png")

        bb_obj = to_bbmodel_json(name, bones, tex_128)
        with open(bb_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
            json.dump(bb_obj, f, indent=2)

        icons = make_icons(name, is_paragon)

        # Render Front (180), 3/4 Front (142, -12), Back (0)
        y_off = 30 + row_idx * 455
        draw.text((25, y_off - 16), f"{name.upper()} - Front / 3-4 / Back / Atlas / Icons", fill=(229, 184, 92, 255))
        for col_idx, (yaw, pitch) in enumerate([(180, -6), (142, -12), (0, -6)]):
            r_img = render_model_preview(bones, tex_128, em_128, yaw, pitch, out_w=300, out_h=420)
            preview.alpha_composite(r_img, (25 + col_idx * 305, y_off + 8))
        # Also show 128x128 texture sheet + emissive + 4x icons on right
        preview.alpha_composite(tex_128.resize((160, 160), Image.Resampling.NEAREST), (955, y_off + 20))
        em_bg = Image.new("RGBA", (160, 160), (12, 16, 24, 255))
        em_bg.alpha_composite(em_128.resize((160, 160), Image.Resampling.NEAREST))
        preview.alpha_composite(em_bg, (955, y_off + 195))
        for idx, ic in enumerate(icons):
            ix = 1135 + (idx % 2) * 80
            iy = y_off + 40 + (idx // 2) * 80
            preview.alpha_composite(ic.resize((64, 64), Image.Resampling.NEAREST), (ix, iy))
        used_rows = max((y + 1 for y in range(64) if any(sheet.occ[y])), default=0)
        print(f"OK {name}: {sum(len(b.get('cubes', [])) for b in bones)} cubes, atlas max row={used_rows}/64")

    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    preview_path = ARTIFACTS_DIR / "stormweaver_paragon_preview.png"
    preview.save(preview_path)
    print(f"Saved preview -> {preview_path}")


if __name__ == "__main__":
    main()
