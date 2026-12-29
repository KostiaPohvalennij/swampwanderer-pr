#!/usr/bin/env python3
"""
Shared native 128x128 (uniform 2 px/unit) armor atlas, shading, GeckoLib/Blockbench export,
strict texel-density validator, and 16x16 icon helpers for the 10 Endgame Mage Subclass sets.

Does NOT modify any legacy generator scripts (build_electromancer_endgame_armor.py, etc.),
so warrior/battlemage generators remain untouched.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import (
    C_TRANSPARENT,
    ROOT,
    render_model_preview,
    to_bbmodel_json,
    to_geckolib_json,
)
from build_armor_icons import C_OUTLINE, apply_dark_outline, pset, ramp_shade

ATLAS_SIZE = 128
EXPECTED_ARMOR_BONES = {
    "bipedHead",
    "armorHead",
    "bipedBody",
    "armorBody",
    "armorLeggingTorsoLayer",
    "bipedRightArm",
    "armorRightArm",
    "bipedLeftArm",
    "armorLeftArm",
    "bipedLeftLeg",
    "armorLeftLeg",
    "armorLeftBoot",
    "bipedRightLeg",
    "armorRightLeg",
    "armorRightBoot",
}


class TextureSheet128:
    """Native 128x128 RGBA + emissive atlas with fast rectangle packing and clean 2 px/unit shaders."""

    def __init__(self, size: int = ATLAS_SIZE):
        self.size = size
        self.base = Image.new("RGBA", (size, size), C_TRANSPARENT)
        self.emissive = Image.new("RGBA", (size, size), C_TRANSPARENT)
        self.occ = [bytearray(size) for _ in range(size)]
        self._base_px = self.base.load()
        self._em_px = self.emissive.load()

    def alloc_rect(self, w: int, h: int) -> tuple[int, int, int, int]:
        w = int(w)
        h = int(h)
        if w <= 0 or h <= 0 or w > self.size or h > self.size:
            raise ValueError(f"Invalid rect size {w}x{h} for {self.size}x{self.size} atlas")
        needle = b"\x00" * w
        limit_y = self.size - h + 1
        occ = self.occ
        for y in range(limit_y):
            row0 = occ[y]
            x = row0.find(needle)
            while x != -1:
                ok = True
                for yy in range(y + 1, y + h):
                    if any(occ[yy][x : x + w]):
                        ok = False
                        break
                if ok:
                    ones = b"\x01" * w
                    for yy in range(y, y + h):
                        occ[yy][x : x + w] = ones
                    return (x, y, w, h)
                x = row0.find(needle, x + 1)
        raise AssertionError(f"128x128 atlas full: cannot place {w}x{h} (used_rows={self.used_rows()}/{self.size})")

    def alloc_box(self, w: int, h: int, d: int) -> dict[str, tuple[int, int, int, int]]:
        """Allocates 6 unique faces for a box with UV pixel dims (w, h, d)."""
        w, h, d = int(w), int(h), int(d)
        # Allocate individually for tightest packing when atlas gets busy
        up = self.alloc_rect(w, d)
        down = self.alloc_rect(w, d)
        north = self.alloc_rect(w, h)
        south = self.alloc_rect(w, h)
        east = self.alloc_rect(d, h)
        west = self.alloc_rect(d, h)
        return {
            "up": up,
            "down": down,
            "north": north,
            "south": south,
            "east": east,
            "west": west,
        }

    def alloc_symmetric_box(
        self,
        w: int,
        h: int,
        d: int,
        share_caps: bool = True,
        share_sides: bool = True,
        share_back: bool = False,
    ) -> dict[str, tuple[int, int, int, int]]:
        """Allocates a box sharing selected symmetric faces to conserve atlas space cleanly."""
        w, h, d = int(w), int(h), int(d)
        up = self.alloc_rect(w, d)
        down = up if share_caps else self.alloc_rect(w, d)
        north = self.alloc_rect(w, h)
        south = north if share_back else self.alloc_rect(w, h)
        east = self.alloc_rect(d, h)
        west = east if share_sides else self.alloc_rect(d, h)
        return {
            "up": up,
            "down": down,
            "north": north,
            "south": south,
            "east": east,
            "west": west,
        }

    def used_rows(self) -> int:
        return max((y + 1 for y in range(self.size) if any(self.occ[y])), default=0)

    def usage_pct(self) -> float:
        used = sum(sum(row) for row in self.occ)
        return 100.0 * used / float(self.size * self.size)

    def get_px(self, rect, rx: int, ry: int):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            return self._base_px[x + rx, y + ry]
        return C_TRANSPARENT

    def is_em(self, rect, rx: int, ry: int) -> bool:
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            return self._em_px[x + rx, y + ry][3] > 20
        return False

    def set_px(self, rect, rx: int, ry: int, color, emissive: bool = False):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            self._base_px[x + rx, y + ry] = color
            if emissive:
                self._em_px[x + rx, y + ry] = color

    def clear_em_px(self, rect, rx: int, ry: int):
        x, y, w, h = rect
        if 0 <= rx < w and 0 <= ry < h:
            self._em_px[x + rx, y + ry] = C_TRANSPARENT

    def fill_face(self, rect, color, emissive: bool = False):
        x, y, w, h = rect
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self._base_px[xx, yy] = color
                if emissive:
                    self._em_px[xx, yy] = color

    def fill_rect(self, rect, rx0: int, ry0: int, rx1: int, ry1: int, color, emissive: bool = False):
        x, y, w, h = rect
        for ry in range(max(0, ry0), min(h, ry1)):
            for rx in range(max(0, rx0), min(w, rx1)):
                self._base_px[x + rx, y + ry] = color
                if emissive:
                    self._em_px[x + rx, y + ry] = color

    def hline(self, rect, ry: int, color, x0: int = 0, x1: int | None = None, emissive: bool = False):
        _, _, w, h = rect
        if not (0 <= ry < h):
            return
        if x1 is None:
            x1 = w
        for rx in range(max(0, x0), min(w, x1)):
            self.set_px(rect, rx, ry, color, emissive=emissive)

    def vline(self, rect, rx: int, color, y0: int = 0, y1: int | None = None, emissive: bool = False):
        _, _, w, h = rect
        if not (0 <= rx < w):
            return
        if y1 is None:
            y1 = h
        for ry in range(max(0, y0), min(h, y1)):
            self.set_px(rect, rx, ry, color, emissive=emissive)

    def border_rect(self, rect, color, top=True, bottom=True, left=True, right=True):
        _, _, w, h = rect
        if top:
            self.hline(rect, 0, color)
        if bottom:
            self.hline(rect, h - 1, color)
        if left:
            self.vline(rect, 0, color)
        if right:
            self.vline(rect, w - 1, color)

    def shade_cloth_panel(self, rect, ramp, folds: bool = True, ao_top: bool = True, ao_bottom: bool = True):
        """Clean draped cloth with gentle vertical folds and soft seam AO (zero noisy speckles)."""
        _, _, w, h = rect
        for ry in range(h):
            v = ry / max(1, h - 1)
            for rx in range(w):
                idx = 2
                if ao_top and h >= 6 and ry == 0:
                    idx = 4
                elif ao_top and h >= 10 and ry == 1:
                    idx = 3
                elif ao_bottom and h >= 6 and ry == h - 1:
                    idx = 4
                elif ao_bottom and h >= 10 and ry == h - 2:
                    idx = 3
                else:
                    if v < 0.25:
                        idx = 1
                    elif v > 0.78:
                        idx = 3
                    if folds and w >= 6:
                        mod = rx % 4
                        if mod == 0 and idx < 4:
                            idx += 1
                        elif mod == 2 and idx > 0:
                            idx -= 1
                self.set_px(rect, rx, ry, ramp[idx])

    def shade_metal_plate(self, rect, ramp, rivets: bool = True, bevel: bool = True):
        """Forged metal plate with directional bevels, crisp specular corner, and subtle corner rivets."""
        _, _, w, h = rect
        for ry in range(h):
            for rx in range(w):
                if bevel and (ry == h - 1 or rx == w - 1) and w >= 3 and h >= 3:
                    col = ramp[4]
                elif bevel and (ry == 0 or rx == 0) and w >= 3 and h >= 3:
                    col = ramp[0] if (rx == 0 and ry == 0) else ramp[1]
                elif ry + rx < (w + h) * 0.35:
                    col = ramp[1]
                elif ry + rx > (w + h) * 0.72:
                    col = ramp[3]
                else:
                    col = ramp[2]
                self.set_px(rect, rx, ry, col)
        if rivets and w >= 6 and h >= 6:
            for cx, cy in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
                self.set_px(rect, cx, cy, ramp[0])
                if cy + 1 < h - 1:
                    self.set_px(rect, cx, cy + 1, ramp[4])

    def shade_leather_panel(self, rect, ramp, stitched: bool = True):
        """Oiled leather panel with dark edges, warm center sheen, and optional edge stitching."""
        _, _, w, h = rect
        for ry in range(h):
            v = ry / max(1, h - 1)
            for rx in range(w):
                u = rx / max(1, w - 1)
                if rx in (0, w - 1) or ry in (0, h - 1):
                    idx = 4 if (w >= 4 and h >= 4) else 3
                elif 0.18 <= u <= 0.72 and 0.15 <= v <= 0.55:
                    idx = 1 if (rx + ry) % 5 != 0 else 2
                elif v > 0.78 or u > 0.82:
                    idx = 3
                else:
                    idx = 2
                self.set_px(rect, rx, ry, ramp[idx])
        if stitched and w >= 6 and h >= 8:
            for ry in range(2, h - 2, 3):
                self.set_px(rect, 1, ry, ramp[0])
                self.set_px(rect, w - 2, ry, ramp[0])

    def shade_fur_panel(self, rect, ramp, direction: str = "down"):
        """Layered fluffy fur tufts with clean dark roots and light tips (non-noisy)."""
        _, _, w, h = rect
        for ry in range(h):
            for rx in range(w):
                if direction == "down":
                    tuft = (rx // 2) % 3
                    phase = ry + tuft
                    if ry == 0:
                        idx = 4
                    elif ry == h - 1:
                        idx = 0 if (rx % 2 == 0) else 2
                    elif phase % 4 == 0:
                        idx = 3
                    elif phase % 4 == 1:
                        idx = 2
                    elif phase % 4 == 2:
                        idx = 1
                    else:
                        idx = 0
                else:
                    tuft = (ry // 2) % 3
                    phase = rx + tuft
                    if phase % 4 == 0:
                        idx = 3
                    elif phase % 4 == 1:
                        idx = 2
                    elif phase % 4 == 2:
                        idx = 1
                    else:
                        idx = 0
                self.set_px(rect, rx, ry, ramp[idx])

    def paint_beveled_trim(self, rect, ramp, horizontal: bool = True, pos: int = 0, start: int = 0, end: int | None = None, thickness: int = 1, dark_ends: bool = True):
        """Paints a 1-2 px metallic trim band with tapered highlights and shaded ends."""
        _, _, w, h = rect
        limit = (w if horizontal else h) if end is None else end
        span = max(1, limit - start)
        mid = start + span * 0.5
        for t in range(thickness):
            p = pos + t
            for i in range(start, limit):
                if dark_ends and span >= 6 and (i == start or i == limit - 1):
                    col = ramp[4]
                elif t == 1:
                    col = ramp[3] if abs(i - mid) > span * 0.25 else ramp[2]
                elif abs(i - mid) <= max(1.0, span * 0.14):
                    col = ramp[0]
                elif abs(i - mid) <= span * 0.30:
                    col = ramp[1]
                else:
                    col = ramp[2]
                if horizontal:
                    self.set_px(rect, i, p, col)
                else:
                    self.set_px(rect, p, i, col)

    def apply_rimlight(self, rect, em_coords, rim1, rim2, skip_cols=()):
        """Soft baked bounce light around glowing pixels."""
        _, _, w, h = rect
        for ex, ey in em_coords:
            for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, -1), (-1, 1), (1, 1)):
                nx, ny = ex + dx, ey + dy
                if not (0 <= nx < w and 0 <= ny < h) or self.is_em(rect, nx, ny):
                    continue
                cur = self.get_px(rect, nx, ny)
                if cur[3] < 200 or cur in skip_cols:
                    continue
                tint = rim1 if abs(dx) + abs(dy) == 1 else rim2
                self.set_px(
                    rect,
                    nx,
                    ny,
                    (
                        (cur[0] + tint[0] * 2) // 3,
                        (cur[1] + tint[1] * 2) // 3,
                        (cur[2] + tint[2] * 2) // 3,
                        255,
                    ),
                )


def make_geo_cube_128(origin, size, uvs_128, inflate: float = 0.0, rotation=None, pivot=None) -> dict:
    """Creates a GeckoLib cube dict with direct native [0, 128] UVs (no 2x scaling)."""
    uv_dict = {}
    for face, (u, v, su, sv) in uvs_128.items():
        uv_dict[face] = {
            "uv": [int(u), int(v)],
            "uv_size": [int(su), int(sv)],
        }
    cube: dict = {
        "origin": [round(float(x), 3) for x in origin],
        "size": [round(float(x), 3) for x in size],
        "uv": uv_dict,
    }
    if inflate != 0.0:
        cube["inflate"] = round(float(inflate), 3)
    if rotation is not None:
        cube["rotation"] = [round(float(x), 2) for x in rotation]
    if pivot is not None:
        cube["pivot"] = [round(float(x), 3) for x in pivot]
    return cube


def make_standard_armor_bones(
    head: list[dict],
    body: list[dict],
    leg_torso: list[dict],
    rarm: list[dict],
    larm: list[dict],
    rleg: list[dict],
    lleg: list[dict],
    rboot: list[dict],
    lboot: list[dict],
) -> list[dict]:
    """Builds the exact 15-bone GeckoLib/ISS armor skeleton."""
    return [
        {"name": "bipedHead", "pivot": [0, 24, 0]},
        {"name": "armorHead", "parent": "bipedHead", "pivot": [0, 24, 0], "cubes": head},
        {"name": "bipedBody", "pivot": [0, 24, 0]},
        {"name": "armorBody", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": body},
        {"name": "armorLeggingTorsoLayer", "parent": "bipedBody", "pivot": [0, 24, 0], "cubes": leg_torso},
        {"name": "bipedRightArm", "pivot": [-5, 22, 0]},
        {"name": "armorRightArm", "parent": "bipedRightArm", "pivot": [-5, 22, 0], "cubes": rarm},
        {"name": "bipedLeftArm", "pivot": [5, 22, 0]},
        {"name": "armorLeftArm", "parent": "bipedLeftArm", "pivot": [5, 22, 0], "cubes": larm},
        {"name": "bipedLeftLeg", "pivot": [2, 12, 0]},
        {"name": "armorLeftLeg", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": lleg},
        {"name": "armorLeftBoot", "parent": "bipedLeftLeg", "pivot": [2, 12, 0], "cubes": lboot},
        {"name": "bipedRightLeg", "pivot": [-2, 12, 0]},
        {"name": "armorRightLeg", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": rleg},
        {"name": "armorRightBoot", "parent": "bipedRightLeg", "pivot": [-2, 12, 0], "cubes": rboot},
    ]


def validate_geo_and_density(geo_obj: dict, name: str, min_density: float = 1.65, max_density: float = 2.35) -> dict:
    """Validates 128x128 bounds, 15-bone skeleton, and uniform 2 px/unit texel density on every face."""
    g0 = geo_obj["minecraft:geometry"][0]
    desc = g0["description"]
    assert (desc["texture_width"], desc["texture_height"]) == (128, 128), f"{name}: texture must be 128x128"
    found_bones = {b["name"] for b in g0["bones"]}
    assert found_bones == EXPECTED_ARMOR_BONES, f"{name}: bone mismatch {EXPECTED_ARMOR_BONES ^ found_bones}"

    cube_count = 0
    densities = []
    for b in g0["bones"]:
        bname = b["name"]
        for ci, c in enumerate(b.get("cubes", [])):
            cube_count += 1
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            # Epic Fight ChestPartTransformer rig/physics bounds (prevents leg clipping, shearing & stretched tris)
            if bname == "armorBody":
                if c.get("rotation") and oy < 22.5:
                    raise AssertionError(
                        f"{name} armorBody[{ci}]: rotated cube y={oy} < 22.5 causes Epic Fight stretched-triangle glitch"
                    )
                if oz < 2.0:
                    assert oy >= 11.5, f"{name} armorBody[{ci}]: below-waist cube y={oy} clips legs (move to leg bones)"
                    assert ox >= -4.8 and ox + sx <= 4.8, (
                        f"{name} armorBody[{ci}]: torso cube X=[{ox},{ox+sx}] penetrates arms (keep in [-4.8, 4.8])"
                    )
                else:
                    assert oy >= 6.5, (
                        f"{name} armorBody[{ci}]: back cube y={oy} too low (keep >= 6.5 for short cloaks)"
                    )
                    assert ox >= -7.0 and ox + sx <= 7.0, (
                        f"{name} armorBody[{ci}]: back rig X=[{ox},{ox+sx}] too wide (keep in [-7.0, 7.0])"
                    )
            elif bname == "armorHead":
                assert oy >= 23.0, f"{name} armorHead[{ci}]: y={oy} clips chest on head pitch (keep >= 23.0)"
            elif bname in ("armorRightArm", "armorLeftArm"):
                assert oy >= 11.5, f"{name} {bname}[{ci}]: y={oy} hangs below hand (keep >= 11.5)"
            elif bname == "armorLeggingTorsoLayer":
                assert oy >= 11.0, f"{name} armorLeggingTorsoLayer[{ci}]: y={oy} too low (keep >= 11.0)"
            for fname, fd in c["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                assert 0 <= u and u + su <= 128 and su >= 0, f"{name} {b['name']}[{ci}].{fname} U out of bounds: {u}+{su}"
                assert 0 <= v and v + sv <= 128 and sv >= 0, f"{name} {b['name']}[{ci}].{fname} V out of bounds: {v}+{sv}"
                if fname in ("north", "south"):
                    dims = (sx, sy)
                elif fname in ("east", "west"):
                    dims = (sz, sy)
                else:
                    dims = (sx, sz)
                for dim, uv_dim, axis_label in ((dims[0], su, "u"), (dims[1], sv, "v")):
                    if dim >= 1.0:
                        ratio = uv_dim / dim
                        densities.append(ratio)
                        assert min_density <= ratio <= max_density, (
                            f"{name} {b['name']}[{ci}].{fname} ({axis_label}): "
                            f"density={ratio:.2f} px/unit (uv={uv_dim}, size={dim}) outside [{min_density}, {max_density}]"
                        )
                    elif dim > 0.0:
                        assert 1 <= uv_dim <= 3, (
                            f"{name} {b['name']}[{ci}].{fname} ({axis_label}): "
                            f"thin trim uv={uv_dim} for size={dim} must be in [1, 3]"
                        )
    return {
        "name": name,
        "cubes": cube_count,
        "min_density": round(min(densities), 2) if densities else 0.0,
        "max_density": round(max(densities), 2) if densities else 0.0,
    }


def make_slot_icons_helper(
    helm_draw,
    chest_draw,
    legs_draw,
    boots_draw,
    tier_id: str,
) -> tuple[Image.Image, Image.Image, Image.Image, Image.Image]:
    """Draws 4 16x16 icons with crisp dark 1px silhouette outline (blight_shroud style)."""
    icons = []
    for fn in (helm_draw, chest_draw, legs_draw, boots_draw):
        im = Image.new("RGBA", (16, 16), C_TRANSPARENT)
        fn(im)
        icons.append(apply_dark_outline(im, C_OUTLINE))
    return tuple(icons)  # type: ignore[return-value]


def save_armor_set(
    name: str,
    bones: list[dict],
    sheet: TextureSheet128,
    icons: tuple[Image.Image, Image.Image, Image.Image, Image.Image],
    has_emissive: bool = True,
) -> dict:
    """Validates and writes .geo.json, .png, _e.png, .bbmodel, 4x 16x16 icons, and 4x item model JSONs."""
    geo_dir = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
    tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
    bb_dir = ROOT / "bbmodels"
    item_tex_dir = ROOT / "src/main/resources/assets/swampwanderer/textures/item"
    item_model_dir = ROOT / "src/main/resources/assets/swampwanderer/models/item"
    for d in (geo_dir, tex_dir, bb_dir, item_tex_dir, item_model_dir):
        d.mkdir(parents=True, exist_ok=True)

    geo_obj = to_geckolib_json(bones)
    stats = validate_geo_and_density(geo_obj, name)

    with open(geo_dir / f"{name}.geo.json", "w", encoding="utf-8") as f:
        json.dump(geo_obj, f, indent=2)

    sheet.base.save(tex_dir / f"{name}.png")
    if has_emissive:
        sheet.emissive.save(tex_dir / f"{name}_e.png")

    bb_obj = to_bbmodel_json(name, bones, sheet.base)
    with open(bb_dir / f"{name}.bbmodel", "w", encoding="utf-8") as f:
        json.dump(bb_obj, f, indent=2)

    for slot, icon in zip(("helmet", "chestplate", "leggings", "boots"), icons):
        assert icon.size == (16, 16), f"{name}_{slot} icon must be 16x16, got {icon.size}"
        icon.save(item_tex_dir / f"{name}_{slot}.png")
        m_json = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"swampwanderer:item/{name}_{slot}"},
        }
        with open(item_model_dir / f"{name}_{slot}.json", "w", encoding="utf-8") as f:
            json.dump(m_json, f, indent=2)

    stats["used_rows"] = sheet.used_rows()
    stats["usage_pct"] = round(sheet.usage_pct(), 1)
    return stats


def _self_test():
    sheet = TextureSheet128()
    ramp = (
        (220, 220, 230, 255),
        (170, 175, 190, 255),
        (110, 118, 136, 255),
        (68, 74, 90, 255),
        (36, 40, 52, 255),
    )
    head_uv = sheet.alloc_box(16, 16, 16)
    body_uv = sheet.alloc_box(16, 24, 8)
    leg_t_uv = sheet.alloc_box(16, 8, 8)
    arm_uv = sheet.alloc_symmetric_box(8, 24, 8)
    leg_uv = sheet.alloc_symmetric_box(8, 20, 8)
    boot_uv = sheet.alloc_symmetric_box(8, 10, 8)
    trim_uv = sheet.alloc_symmetric_box(18, 2, 18)
    for f in head_uv.values():
        sheet.shade_cloth_panel(f, ramp)
    for f in body_uv.values():
        sheet.shade_metal_plate(f, ramp)
    for f in trim_uv.values():
        sheet.paint_beveled_trim(f, ramp)
    bones = make_standard_armor_bones(
        [
            make_geo_cube_128([-4, 24, -4], [8, 8, 8], head_uv, inflate=0.5),
            make_geo_cube_128([-4.5, 29, -4.5], [9, 0.8, 9], trim_uv, inflate=0.0),
        ],
        [make_geo_cube_128([-4, 12, -2], [8, 12, 4], body_uv, inflate=0.35)],
        [make_geo_cube_128([-4, 11, -2], [8, 4, 4], leg_t_uv, inflate=0.25)],
        [make_geo_cube_128([-8, 12, -2], [4, 12, 4], arm_uv, inflate=0.3)],
        [make_geo_cube_128([4, 12, -2], [4, 12, 4], arm_uv, inflate=0.3)],
        [make_geo_cube_128([-4, 2, -2], [4, 10, 4], leg_uv, inflate=0.2)],
        [make_geo_cube_128([0, 2, -2], [4, 10, 4], leg_uv, inflate=0.2)],
        [make_geo_cube_128([-4, 0, -2], [4, 5, 4], boot_uv, inflate=0.45)],
        [make_geo_cube_128([0, 0, -2], [4, 5, 4], boot_uv, inflate=0.45)],
    )
    geo = to_geckolib_json(bones)
    res = validate_geo_and_density(geo, "self_test")
    assert res["cubes"] == 10
    assert 1.9 <= res["min_density"] <= 2.1
    assert 1.9 <= res["max_density"] <= 2.1
    print(f"SELF_TEST OK: {res}, used_rows={sheet.used_rows()}/128, usage={sheet.usage_pct():.1f}%")


if __name__ == "__main__":
    _self_test()
