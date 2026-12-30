#!/usr/bin/env python3
"""
Idempotently unifies the rear hood tail cube across all 12 non-Lynx hooded armor
.geo.json models to the Iron's Spellbooks Shadowwalker sloped hood silhouette,
AND allocates + paints a dedicated borderless 18x9 matching cloth patch on every
texture belonging to each geo so the hood and sloped tail look seamless (zero
black inner-lining bleed, zero gold/silver trim lines across the tail).
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mage_armor_128_lib import (
    C_TRANSPARENT,
    ROOT,
    render_model_preview,
    to_bbmodel_json,
    validate_geo_and_density,
)

GEO_DIR = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
TEX_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
BB_DIR = ROOT / "bbmodels"
BB_ARMOR_DIR = ROOT / "bbmodels/armor"
PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\hood_unify_preview.png"
)

TARGET_GEOS = [
    "shadow_assassin",
    "blight_shroud_t1",
    "blight_shroud_t2",
    "cryomancer",
    "electromancer",
    "pyromancer",
    "sanctuary_healer",
    "frostweaver",
    "glacial_paragon",
    "venomweaver",
    "bloodsand_champion",
    "crimson_paragon",
]

PREVIEW_SETS = [
    "grandmaster_lynx",
    "shadow_assassin",
    "blight_shroud_t1",
    "pyromancer",
    "cryomancer",
    "frostweaver",
    "bloodsand_champion",
]


def _hash2(x: int, y: int, seed: int = 17) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def _lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def _scale_col(c, factor: float):
    return (
        max(0, min(255, int(round(c[0] * factor)))),
        max(0, min(255, int(round(c[1] * factor)))),
        max(0, min(255, int(round(c[2] * factor)))),
        255,
    )


def _list_textures(name: str) -> list[Path]:
    found = []
    for p in (
        TEX_DIR / f"{name}.png",
        TEX_DIR / f"{name}_t1.png",
        TEX_DIR / f"{name}_t2.png",
        TEX_DIR / f"{name}_t3.png",
    ):
        if p.exists():
            found.append(p)
    if not found:
        raise FileNotFoundError(f"No armor texture found for {name}")
    return found


def _pick_emissive(name: str) -> Path | None:
    em = TEX_DIR / f"{name}_e.png"
    return em if em.exists() else None


def _build_occ(bones: list[dict]) -> list[list[int]]:
    occ = [[0] * 128 for _ in range(128)]
    for b in bones:
        for c in b.get("cubes", []):
            for fd in c.get("uv", {}).values():
                u, v = int(fd["uv"][0]), int(fd["uv"][1])
                su, sv = int(fd["uv_size"][0]), int(fd["uv_size"][1])
                for yy in range(max(0, v), min(128, v + sv)):
                    for xx in range(max(0, u), min(128, u + su)):
                        occ[yy][xx] = 1
    return occ


def _find_free_rect(occ: list[list[int]], w: int, h: int) -> tuple[int, int]:
    for y in range(128 - h, -1, -1):
        for x in range(128 - w + 1):
            if all(occ[yy][xx] == 0 for yy in range(y, y + h) for xx in range(x, x + w)):
                return (x, y)
    raise AssertionError(f"No free {w}x{h} rect found in 128x128 atlas")


def _sample_cloth_ramp(im: Image.Image, outer_cube: dict) -> list[tuple[int, int, int, int]]:
    """Samples clean interior hood cloth from outer cube east & up faces, dropping trim outliers."""
    px = im.load()
    samples = []
    for fname in ("east", "up"):
        fd = outer_cube["uv"].get(fname)
        if not fd:
            continue
        u, v = int(fd["uv"][0]), int(fd["uv"][1])
        su, sv = int(fd["uv_size"][0]), int(fd["uv_size"][1])
        ix = min(3, max(0, (su - 4) // 2))
        iy = min(3, max(0, (sv - 4) // 2))
        for yy in range(v + iy, v + sv - iy):
            for xx in range(u + ix, u + su - ix):
                if 0 <= xx < 128 and 0 <= yy < 128:
                    c = px[xx, yy]
                    if c[3] > 200:
                        samples.append(c)

    if len(samples) < 12:
        samples = [(48, 52, 62, 255)]
    samples.sort(key=_lum)
    lo = int(len(samples) * 0.10)
    hi = max(lo + 1, int(len(samples) * 0.75))
    core = samples[lo:hi]
    base = core[len(core) // 2]
    # Clean 4-stop borderless cloth ramp derived from true hood cloth median
    return [
        _scale_col(base, 1.12),
        base,
        _scale_col(base, 0.90),
        _scale_col(base, 0.80),
    ]


def _paint_seamless_patch(tex_path: Path, tx: int, ty: int, w: int, h: int, outer_cube: dict, seed: int):
    im = Image.open(tex_path).convert("RGBA")
    ramp = _sample_cloth_ramp(im, outer_cube)
    px = im.load()
    for ry in range(h):
        v = ry / max(1, h - 1)
        for rx in range(w):
            g = _hash2(rx, ry, seed) % 100
            if v < 0.30:
                idx = 1 if g > 20 else 0
            elif v < 0.75:
                idx = 1 if (rx % 5 != 0 and g > 15) else 2
            else:
                idx = 2 if g > 25 else 3
            if g < 10 and idx < 3:
                idx += 1
            elif g > 92 and idx > 0:
                idx -= 1
            px[tx + rx, ty + ry] = ramp[idx]
    im.save(tex_path)


def _clear_emissive_patch(em_path: Path, tx: int, ty: int, w: int, h: int):
    im = Image.open(em_path).convert("RGBA")
    px = im.load()
    for yy in range(ty, ty + h):
        for xx in range(tx, tx + w):
            px[xx, yy] = C_TRANSPARENT
    im.save(em_path)


def _clean_hood_back_stripes(tex_path: Path, outer_cube: dict, seed: int):
    """Repaints non-front regions of outer hood cube (south, up back, east/west back) as seamless cloth."""
    im = Image.open(tex_path).convert("RGBA")
    ramp = _sample_cloth_ramp(im, outer_cube)
    px = im.load()
    uvs = outer_cube["uv"]

    def _fill_region(fname: str, x0: int, y0: int, x1: int, y1: int, fseed: int):
        fd = uvs.get(fname)
        if not fd:
            return
        u, v = int(fd["uv"][0]), int(fd["uv"][1])
        su, sv = int(fd["uv_size"][0]), int(fd["uv_size"][1])
        for ry in range(max(0, y0), min(sv, y1)):
            tv = ry / max(1, sv - 1)
            for rx in range(max(0, x0), min(su, x1)):
                g = _hash2(rx, ry, fseed) % 100
                if tv < 0.30:
                    idx = 1 if g > 20 else 0
                elif tv < 0.75:
                    idx = 1 if (rx % 5 != 0 and g > 15) else 2
                else:
                    idx = 2 if g > 25 else 3
                if g < 10 and idx < 3:
                    idx += 1
                elif g > 92 and idx > 0:
                    idx -= 1
                px[u + rx, v + ry] = ramp[idx]

    # Ground-truth GeckoLib front-edge orientation (leaves front 2px near face untouched):
    #   up:   front = ry=sv-2..sv-1 (bottom)
    #   east: front = rx=su-2..su-1 (right)
    #   west: front = rx=0..1       (left)
    if "south" in uvs:
        fd = uvs["south"]
        _fill_region("south", 0, 0, int(fd["uv_size"][0]), int(fd["uv_size"][1]), seed + 1)
    if "up" in uvs:
        fd = uvs["up"]
        _fill_region("up", 0, 0, int(fd["uv_size"][0]), max(0, int(fd["uv_size"][1]) - 2), seed + 3)
    if "east" in uvs:
        fd = uvs["east"]
        _fill_region("east", 0, 0, max(0, int(fd["uv_size"][0]) - 2), int(fd["uv_size"][1]), seed + 5)
    if "west" in uvs:
        fd = uvs["west"]
        _fill_region("west", 2, 0, int(fd["uv_size"][0]), int(fd["uv_size"][1]), seed + 7)
    im.save(tex_path)


def _unify_geo(name: str) -> str:
    geo_path = GEO_DIR / f"{name}.geo.json"
    geo_obj = json.loads(geo_path.read_text(encoding="utf-8"))
    bones = geo_obj["minecraft:geometry"][0]["bones"]
    head_bone = next(b for b in bones if b["name"] == "armorHead")
    cubes = head_bone["cubes"]

    # Determine full-head outer hood shell bounds (ignores brim/tail/mask attachments)
    shell_cubes = [
        c for c in cubes
        if c["size"][0] >= 7.8 and c["size"][1] >= 7.8 and c["size"][2] >= 7.8
        and c.get("rotation") is None
    ]
    assert shell_cubes, f"{name}: no full-head shell cube found in armorHead"
    outer = max(shell_cubes, key=lambda c: c["size"][0] * c["size"][1] * c["size"][2])
    outer_sx = float(outer["size"][0])
    outer_y_top = float(outer["origin"][1]) + float(outer["size"][1])
    outer_z_back = float(outer["origin"][2]) + float(outer["size"][2])

    # Remove old rear tail cube(s) (idempotent: also strips previously unified tail cube)
    kept = []
    removed = 0
    prev_uv = None
    for c in cubes:
        ox, oy, oz = c["origin"]
        sx, sy, sz = c["size"]
        is_old_tail = (oz >= 2.5 and sy <= 5.5 and sx <= 8.0)
        is_unified_tail = (
            c.get("rotation") == [-22.0, 0.0, 0.0]
            and oz >= 1.5
            and abs(sy - 3.7) < 0.05
            and (abs(sz - 3.7) < 0.05 or abs(sz - 4.5) < 0.05)
        )
        if is_old_tail or is_unified_tail:
            removed += 1
            if is_unified_tail and c["uv"]["up"]["uv_size"][1] == 9:
                prev_uv = (int(c["uv"]["up"]["uv"][0]), int(c["uv"]["up"]["uv"][1]))
        elif name in ("pyromancer", "electromancer") and oz <= -4.0 and sz >= 8.0 and sy <= 1.2:
            # Drop full-wrap top/back stripe cap; keep front brow peak at Z=-5.0
            continue
        else:
            if name == "sanctuary_healer" and ox <= -4.7 and oz <= -4.7 and sz >= 8.0 and sy <= 1.2:
                # Shorten wrap-around headband into a front-only brow band near the face
                c = dict(c)
                c["size"] = [c["size"][0], c["size"][1], 1.8]
                c["uv"] = {fk: dict(fv) for fk, fv in c["uv"].items()}
                for fk in ("east", "west"):
                    c["uv"][fk]["uv_size"] = [4, c["uv"][fk]["uv_size"][1]]
                for fk in ("up", "down"):
                    c["uv"][fk]["uv_size"] = [c["uv"][fk]["uv_size"][0], 4]
            kept.append(c)

    assert removed >= 1, f"{name}: expected at least 1 rear hood tail cube to replace, got 0"
    head_bone["cubes"] = kept

    # Reuse prior dedicated 18x9 rect ONLY if it does not overlap any existing cube UV!
    occ = _build_occ(bones)
    if prev_uv is not None:
        px0, py0 = prev_uv
        if (
            0 <= px0 and px0 + 18 <= 128 and 0 <= py0 and py0 + 9 <= 128
            and all(occ[yy][xx] == 0 for yy in range(py0, py0 + 9) for xx in range(px0, px0 + 18))
        ):
            tx, ty = px0, py0
        else:
            tx, ty = _find_free_rect(occ, 18, 9)
    else:
        tx, ty = _find_free_rect(occ, 18, 9)

    tw = round(outer_sx - 0.04, 3)
    th = 3.7
    td = 4.5
    uv_w = min(18, max(14, int(round(tw * 2.0))))
    tail_uv = {
        "north": {"uv": [tx, ty], "uv_size": [uv_w, 7]},
        "south": {"uv": [tx, ty], "uv_size": [uv_w, 7]},
        "east": {"uv": [tx, ty], "uv_size": [9, 7]},
        "west": {"uv": [tx, ty], "uv_size": [9, 7]},
        "up": {"uv": [tx, ty], "uv_size": [uv_w, 9]},
        "down": {"uv": [tx, ty], "uv_size": [uv_w, 9]},
    }
    tail_cube = {
        "origin": [round(-tw / 2.0, 3), round(outer_y_top - th - 0.30, 3), round(outer_z_back - 2.15, 3)],
        "size": [tw, th, td],
        "pivot": [0.0, round(outer_y_top - 3.58, 3), round(outer_z_back - 0.08, 3)],
        "rotation": [-22.0, 0.0, 0.0],
        "uv": tail_uv,
    }
    kept.append(tail_cube)

    stats = validate_geo_and_density(geo_obj, name)
    with open(geo_path, "w", encoding="utf-8") as f:
        json.dump(geo_obj, f, indent=2)

    tex_paths = _list_textures(name)
    for ti, tp in enumerate(tex_paths):
        _paint_seamless_patch(tp, tx, ty, 18, 9, outer, seed=211 + ti * 13)
        if name in ("pyromancer", "electromancer", "sanctuary_healer"):
            _clean_hood_back_stripes(tp, outer, seed=311 + ti * 17)
    em_path = _pick_emissive(name)
    if em_path is not None:
        _clear_emissive_patch(em_path, tx, ty, 18, 9)

    bb_im = Image.open(tex_paths[0]).convert("RGBA")
    bb_obj = to_bbmodel_json(name, bones, bb_im)
    with open(BB_DIR / f"{name}.bbmodel", "w", encoding="utf-8") as f:
        json.dump(bb_obj, f, indent=2)
    bb_armor_path = BB_ARMOR_DIR / f"{name}.bbmodel"
    if bb_armor_path.exists():
        with open(bb_armor_path, "w", encoding="utf-8") as f:
            json.dump(bb_obj, f, indent=2)

    return (
        f"[OK] {name:20s} patch=({tx},{ty}) texs={len(tex_paths)} cubes={stats['cubes']:2d} "
        f"density=[{stats['min_density']}, {stats['max_density']}]"
    )


def _save_preview():
    cols = [("side", 90.0, 6.0), ("3/4", 35.0, 10.0), ("back (front)", 180.0, 8.0)]
    cw, ch = 260, 320
    lw = 175
    canvas = Image.new(
        "RGBA",
        (lw + len(cols) * cw + 16, 30 + len(PREVIEW_SETS) * ch + 16),
        (28, 31, 38, 255),
    )
    dr = ImageDraw.Draw(canvas)
    for ci, (clabel, _, _) in enumerate(cols):
        dr.text((lw + ci * cw + 90, 9), clabel.upper(), fill=(210, 218, 232, 255))

    for ri, name in enumerate(PREVIEW_SETS):
        geo_obj = json.loads((GEO_DIR / f"{name}.geo.json").read_text(encoding="utf-8"))
        bones = geo_obj["minecraft:geometry"][0]["bones"]
        tex_p = _list_textures(name)[0]
        tex_im = Image.open(tex_p).convert("RGBA")
        em_p = _pick_emissive(name)
        em_im = Image.open(em_p).convert("RGBA") if em_p else Image.new("RGBA", (128, 128), C_TRANSPARENT)
        y0 = 30 + ri * ch
        dr.text((12, y0 + ch // 2 - 6), name, fill=(238, 224, 186, 255))
        for ci, (_, yaw, pitch) in enumerate(cols):
            ren = render_model_preview(bones, tex_im, em_im, yaw, pitch, out_w=cw, out_h=ch)
            canvas.alpha_composite(ren, (lw + ci * cw, y0))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH)
    print(f"[OK] Preview saved: {PREVIEW_PATH}")


def main():
    for name in TARGET_GEOS:
        print(_unify_geo(name))
    _save_preview()


if __name__ == "__main__":
    main()
