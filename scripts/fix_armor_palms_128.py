#!/usr/bin/env python3
"""
Fixes flat / untextured arm bottom ('down') palm faces across all 31 armor
.geo.json models (47 armor texture sets).

- Separates the lowest wrist/hand cube's 'down' UV from 'up' by allocating a
  dedicated free su x sv rect in the 128x128 atlas (idempotent on re-runs).
- Open-cuff / bare-hand sets get a clean 1px sampled cuff rim + transparent
  interior so the player's real hand/palm shows through cleanly.
- Gloved / gauntleted sets get a sculpted leather/steel palm grip pad with
  cuff bevel, thumb-base highlight, recessed palm crease, and knuckle ridges.
- Clears the palm rect on *_e.png if present.
- Syncs bbmodels/<name>.bbmodel and renders a 6x labeled contact sheet.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_electromancer_endgame_armor import ROOT, to_bbmodel_json

GEO_DIR = ROOT / "src/main/resources/assets/swampwanderer/geo/armor"
TEX_DIR = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor"
BB_DIR = ROOT / "bbmodels"
PREVIEW_PATH = Path(
    r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\armor_palms_preview.png"
)

C_TRANSPARENT = (0, 0, 0, 0)

OPEN_CUFF_SETS: set[str] = set()

# Explicit dark-leather/gunmetal glove base colors so skin pixels on fingerless cuffs aren't sampled
PALM_OVERRIDE_BASE = {
    "blight_shroud_t1": (46, 36, 28, 255),
    "blight_shroud_t2": (36, 34, 40, 255),
}


def _lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def _scale_col(c, factor: float):
    return (
        max(0, min(255, int(round(c[0] * factor)))),
        max(0, min(255, int(round(c[1] * factor)))),
        max(0, min(255, int(round(c[2] * factor)))),
        255,
    )


def _blend(c0, c1, t: float):
    return (
        max(0, min(255, int(round(c0[0] + (c1[0] - c0[0]) * t)))),
        max(0, min(255, int(round(c0[1] + (c1[1] - c0[1]) * t)))),
        max(0, min(255, int(round(c0[2] + (c1[2] - c0[2]) * t)))),
        255,
    )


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
    # Prefer bottom-up packing so we stay tidy next to unused rows
    for y in range(128 - h, -1, -1):
        for x in range(128 - w + 1):
            ok = True
            for yy in range(y, y + h):
                row = occ[yy]
                for xx in range(x, x + w):
                    if row[xx]:
                        ok = False
                        break
                if not ok:
                    break
            if ok:
                for yy in range(y, y + h):
                    for xx in range(x, x + w):
                        occ[yy][xx] = 1
                return (x, y)
    raise AssertionError(f"No free {w}x{h} rect found in 128x128 atlas")


def _sample_cuff_palette(im: Image.Image, cube: dict):
    """Derives dark / base / mid / hi colors from the bottom 3 rows of the arm's north face."""
    nf = cube["uv"]["north"]
    u, v = int(nf["uv"][0]), int(nf["uv"][1])
    su, sv = int(nf["uv_size"][0]), int(nf["uv_size"][1])
    px = im.load()
    samples = []
    for y in range(max(0, v + sv - 3), min(128, v + sv)):
        for x in range(max(0, u), min(128, u + su)):
            c = px[x, y]
            if c[3] > 200:
                samples.append(c)
    if not samples:
        samples = [(78, 62, 52, 255)]
    samples.sort(key=_lum)
    base = samples[len(samples) // 2]
    # Keep dark cuffs readable instead of pure black slabs
    if _lum(base) < 38:
        base = (min(255, base[0] + 24), min(255, base[1] + 22), min(255, base[2] + 24), 255)
    # Derive a harmonious single-hue ramp from the median color (prevents mixed skin/gold/crimson striping)
    dark = _scale_col(base, 0.70)
    crease = _scale_col(base, 0.48)
    mid = (
        min(255, int(base[0] * 1.14) + 6),
        min(255, int(base[1] * 1.13) + 6),
        min(255, int(base[2] * 1.12) + 6),
        255,
    )
    hi = (
        min(255, int(base[0] * 1.32) + 14),
        min(255, int(base[1] * 1.30) + 13),
        min(255, int(base[2] * 1.28) + 12),
        255,
    )
    pad_hi = (
        min(255, int(base[0] * 1.22) + 10),
        min(255, int(base[1] * 1.20) + 9),
        min(255, int(base[2] * 1.18) + 9),
        255,
    )
    return dark, base, mid, hi, pad_hi, crease


def _paint_open_cuff_palm(im: Image.Image, u: int, v: int, su: int, sv: int, pal):
    dark, base, mid, hi, _, _ = pal
    px = im.load()
    for ry in range(sv):
        for rx in range(su):
            is_edge = rx in (0, su - 1) or ry in (0, sv - 1)
            if not is_edge:
                px[u + rx, v + ry] = C_TRANSPARENT
            elif ry == 0 or rx == 0:
                px[u + rx, v + ry] = hi if (rx == 0 and ry == 0) else mid
            elif ry == sv - 1 or rx == su - 1:
                px[u + rx, v + ry] = dark
            else:
                px[u + rx, v + ry] = base


def _paint_gloved_palm(im: Image.Image, u: int, v: int, su: int, sv: int, pal):
    dark, base, mid, hi, pad_hi, crease = pal
    px = im.load()
    for ry in range(sv):
        for rx in range(su):
            # 1. Outer cuff bevel rim
            if rx == 0 or rx == su - 1 or ry == 0 or ry == sv - 1:
                if ry == 0 and 1 <= rx < su - 1:
                    col = hi if (rx % 2 == 1) else mid  # subtle front finger-knuckle ridges
                elif rx == 0 and ry < sv - 1:
                    col = mid
                else:
                    col = dark
            # 2. Inner sculpted palm grip pad
            elif ry == 1:
                col = mid if (rx % 2 == 1) else base  # knuckle base shadow
            elif ry == max(2, sv // 2):
                # Dark recessed horizontal palm crease line
                col = crease if (1 <= rx <= su - 2) else base
            elif ry == max(2, sv // 2) + 1 and 2 <= rx <= su - 3:
                col = pad_hi  # subtle highlight below crease
            elif ry >= sv - 3 and rx <= max(2, su // 2):
                col = pad_hi if (rx == 1 or ry == sv - 2) else hi  # curved thumb-base pad
            elif 2 <= rx <= su - 3 and 2 <= ry <= sv - 2:
                col = mid if (rx + ry) % 3 != 0 else base
            else:
                col = base
            px[u + rx, v + ry] = col


def _target_textures_for_geo(geo_name: str) -> list[Path]:
    single = TEX_DIR / f"{geo_name}.png"
    if single.exists():
        return [single]
    return sorted(TEX_DIR.glob(f"{geo_name}_t[123].png"))


def main():
    geos = sorted(GEO_DIR.glob("*.geo.json"))
    assert len(geos) > 0, "No armor .geo.json files found"

    cards: list[tuple[str, str, Image.Image]] = []
    updated_geos = 0
    updated_texs = 0

    for gpath in geos:
        name = gpath.stem.replace(".geo", "")
        raw = gpath.read_bytes()
        assert not raw.startswith(b"\xef\xbb\xbf"), f"BOM in {gpath}"
        data = json.loads(raw.decode("utf-8"))
        bones = data["minecraft:geometry"][0]["bones"]
        bmap = {b["name"]: b for b in bones}

        r_cubes = bmap.get("armorRightArm", {}).get("cubes", [])
        l_cubes = bmap.get("armorLeftArm", {}).get("cubes", [])
        if not r_cubes or not l_cubes:
            continue

        r_low = min(r_cubes, key=lambda c: c["origin"][1])
        l_low = min(l_cubes, key=lambda c: c["origin"][1])
        su, sv = int(r_low["uv"]["down"]["uv_size"][0]), int(r_low["uv"]["down"]["uv_size"][1])
        su_l, sv_l = int(l_low["uv"]["down"]["uv_size"][0]), int(l_low["uv"]["down"]["uv_size"][1])

        # Allocate dedicated palm rect(s) if 'down' is still shared with 'up'
        occ = _build_occ(bones)
        r_down_shared = (r_low["uv"]["down"]["uv"] == r_low["uv"]["up"]["uv"])
        l_down_shared = (l_low["uv"]["down"]["uv"] == l_low["uv"]["up"]["uv"])

        if r_down_shared:
            px_r, py_r = _find_free_rect(occ, su, sv)
            r_low["uv"]["down"]["uv"] = [px_r, py_r]
        else:
            px_r, py_r = int(r_low["uv"]["down"]["uv"][0]), int(r_low["uv"]["down"]["uv"][1])

        if (su_l, sv_l) == (su, sv) and l_down_shared:
            l_low["uv"]["down"]["uv"] = [px_r, py_r]
            px_l, py_l = px_r, py_r
        elif l_down_shared:
            px_l, py_l = _find_free_rect(occ, su_l, sv_l)
            l_low["uv"]["down"]["uv"] = [px_l, py_l]
        else:
            px_l, py_l = int(l_low["uv"]["down"]["uv"][0]), int(l_low["uv"]["down"]["uv"][1])

        # Verify down != up on both arms
        assert r_low["uv"]["down"]["uv"] != r_low["uv"]["up"]["uv"], f"{name}: R down==up"
        assert l_low["uv"]["down"]["uv"] != l_low["uv"]["up"]["uv"], f"{name}: L down==up"

        with open(gpath, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2)
        updated_geos += 1

        is_open = name in OPEN_CUFF_SETS
        tpaths = _target_textures_for_geo(name)
        assert tpaths, f"No textures found for {name}"
        primary_im = None
        for tpath in tpaths:
            im = Image.open(tpath).convert("RGBA")
            if tpath.stem in PALM_OVERRIDE_BASE:
                b = PALM_OVERRIDE_BASE[tpath.stem]
                pal_r = (
                    _scale_col(b, 0.68),
                    b,
                    (min(255, int(b[0] * 1.18) + 8), min(255, int(b[1] * 1.16) + 7), min(255, int(b[2] * 1.15) + 7), 255),
                    (min(255, int(b[0] * 1.38) + 16), min(255, int(b[1] * 1.36) + 15), min(255, int(b[2] * 1.34) + 14), 255),
                    (min(255, int(b[0] * 1.26) + 11), min(255, int(b[1] * 1.24) + 10), min(255, int(b[2] * 1.22) + 10), 255),
                    _scale_col(b, 0.45),
                )
            else:
                pal_r = _sample_cuff_palette(im, r_low)
            if is_open:
                _paint_open_cuff_palm(im, px_r, py_r, su, sv, pal_r)
                if (px_l, py_l) != (px_r, py_r):
                    _paint_open_cuff_palm(im, px_l, py_l, su_l, sv_l, _sample_cuff_palette(im, l_low))
            else:
                _paint_gloved_palm(im, px_r, py_r, su, sv, pal_r)
                if (px_l, py_l) != (px_r, py_r):
                    _paint_gloved_palm(im, px_l, py_l, su_l, sv_l, pal_r if tpath.stem in PALM_OVERRIDE_BASE else _sample_cuff_palette(im, l_low))

            # Verify not flat 1-color and 100% opaque (no skin hand peeking through)
            crop = im.crop((px_r, py_r, px_r + su, py_r + sv))
            uniq = len({crop.getpixel((x, y)) for y in range(sv) for x in range(su)})
            assert uniq >= 2, f"{tpath.name}: palm is still flat 1 color!"
            trans_px = sum(1 for y in range(sv) for x in range(su) if crop.getpixel((x, y))[3] < 255)
            assert trans_px == 0, f"{tpath.name}: palm has {trans_px} transparent pixels!"
            if (px_l, py_l) != (px_r, py_r):
                crop_l = im.crop((px_l, py_l, px_l + su_l, py_l + sv_l))
                trans_l = sum(1 for y in range(sv_l) for x in range(su_l) if crop_l.getpixel((x, y))[3] < 255)
                assert trans_l == 0, f"{tpath.name}: left palm has {trans_l} transparent pixels!"

            im.save(tpath)
            if primary_im is None:
                primary_im = im.copy()

            # Clear newly allocated palm rect in emissive mask if present
            epath = TEX_DIR / f"{tpath.stem}_e.png"
            if epath.exists():
                eim = Image.open(epath).convert("RGBA")
                epx = eim.load()
                for yy in range(py_r, py_r + sv):
                    for xx in range(px_r, px_r + su):
                        epx[xx, yy] = C_TRANSPARENT
                if (px_l, py_l) != (px_r, py_r):
                    for yy in range(py_l, py_l + sv_l):
                        for xx in range(px_l, px_l + su_l):
                            epx[xx, yy] = C_TRANSPARENT
                eim.save(epath)

            cards.append((tpath.stem, "OPEN" if is_open else "GLOVE", crop))
            updated_texs += 1

        # Sync Blockbench project
        bb_path = BB_DIR / f"{name}.bbmodel"
        bb_obj = to_bbmodel_json(name, bones, primary_im)
        with open(bb_path, "w", encoding="utf-8") as f:
            json.dump(bb_obj, f, indent=2)

    # Render 6x zoomed contact sheet (6 columns)
    cols = 6
    rows = (len(cards) + cols - 1) // cols
    cell_w, cell_h = 152, 94
    sheet = Image.new("RGBA", (cols * cell_w + 24, rows * cell_h + 46), (22, 24, 30, 255))
    draw = ImageDraw.Draw(sheet)
    draw.text((16, 14), f"ARMOR PALMS ('down' UV) - {updated_geos} geos / {updated_texs} textures (6x nearest)", fill=(235, 232, 245, 255))

    for i, (tname, kind, crop) in enumerate(cards):
        r, c = divmod(i, cols)
        x = 12 + c * cell_w
        y = 40 + r * cell_h
        # Checkerboard backdrop behind palm so transparency reads clearly
        w6, h6 = crop.width * 6, crop.height * 6
        bx = x + (cell_w - w6) // 2
        by = y + 6
        for cy in range(0, h6, 6):
            for cx in range(0, w6, 6):
                bg = (52, 56, 66, 255) if ((cx // 6 + cy // 6) % 2 == 0) else (38, 41, 49, 255)
                draw.rectangle((bx + cx, by + cy, bx + cx + 5, by + cy + 5), fill=bg)
        sheet.alpha_composite(crop.resize((w6, h6), Image.NEAREST), (bx, by))
        draw.rectangle((bx - 1, by - 1, bx + w6, by + h6), outline=(88, 92, 108, 255))
        draw.text((x + 6, y + h6 + 10), f"{tname[:19]}", fill=(215, 218, 230, 255))
        draw.text((x + 6, y + h6 + 22), f"[{kind}] {crop.width}x{crop.height}", fill=(140, 210, 170, 255) if kind == "OPEN" else (210, 185, 140, 255))

    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(PREVIEW_PATH)
    print(f"OK: updated {updated_geos} geos, {updated_texs} textures, {updated_geos} bbmodels (0 BOM, 0 flat palms, 0 transparent palm px)")
    print(f"Preview -> {PREVIEW_PATH}")


if __name__ == "__main__":
    main()
