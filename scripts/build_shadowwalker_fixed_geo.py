#!/usr/bin/env python3
"""
Builds assets/swampwanderer/geo/armor/shadowwalker_fixed.geo.json (128x128 per-face UV)
from Iron's Spellbooks' shadowwalker_armor.geo.json (96x96 box UV) with bumped inflates
so skin never clips through the Assassin armor legs, arms, waist, or torso.

Also fills the 2 transparent bottom rows of blight_shroud_t1.png / blight_shroud_t2.png
leg textures (v=78..79, v=94..95) from the adjacent trouser row so legs never show gaps.
"""

import json
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ISS_JAR = Path(
    "C:/Users/Max/AppData/Roaming/PrismLauncher/instances/vst_modpack (3)/minecraft/mods/irons_spellbooks-1.21.1-3.16.4.jar"
)
OUT_GEO = ROOT / "src/main/resources/assets/swampwanderer/geo/armor/shadowwalker_fixed.geo.json"

# Per-bone, per-cube-index inflate overrides to clear 2nd skin layer & animated knee/elbow bends.
INFLATE_OVERRIDES = {
    ("armorBody", 0): 0.48,
    ("armorBody", 1): 0.58,
    ("armorBody", 2): 0.80,
    ("armorLeggingTorsoLayer", 0): 0.44,
    ("armorRightArm", 0): 0.46,
    ("armorLeftArm", 0): 0.46,
    ("armorLeftArm", 1): 0.14,
    ("armorLeftLeg", 0): 0.46,
    ("armorLeftLeg", 1): 0.14,
    ("armorRightLeg", 0): 0.46,
    ("armorRightLeg", 1): 0.14,
    ("armorLeftBoot", 0): 0.18,
    ("armorRightBoot", 0): 0.18,
}


def box_uv_to_per_face_128(uv, size, mirror, src_w, src_h):
    """
    Converts Bedrock box UV [u, v] on (src_w x src_h) into per-face dict UV scaled to 128x128.
    Follows Bedrock/GeckoLib box UV unfolding (including mirror=True left/right swap + X flip).
    """
    u, v = float(uv[0]), float(uv[1])
    dx, dy, dz = float(size[0]), float(size[1]), float(size[2])
    sx = 128.0 / src_w
    sy = 128.0 / src_h

    def rect(x, y, w, h, flip_u=False):
        if flip_u:
            return {
                "uv": [round((x + w) * sx, 4), round(y * sy, 4)],
                "uv_size": [round(-w * sx, 4), round(h * sy, 4)],
            }
        return {
            "uv": [round(x * sx, 4), round(y * sy, 4)],
            "uv_size": [round(w * sx, 4), round(h * sy, 4)],
        }

    if not mirror:
        return {
            "east":  rect(u,             v + dz, dz, dy),
            "north": rect(u + dz,        v + dz, dx, dy),
            "west":  rect(u + dz + dx,   v + dz, dz, dy),
            "south": rect(u + 2*dz + dx, v + dz, dx, dy),
            "up":    rect(u + dz,        v,      dx, dz),
            "down":  rect(u + dz + dx,   v,      dx, dz),
        }
    return {
        "west":  rect(u,             v + dz, dz, dy, flip_u=True),
        "north": rect(u + dz,        v + dz, dx, dy, flip_u=True),
        "east":  rect(u + dz + dx,   v + dz, dz, dy, flip_u=True),
        "south": rect(u + 2*dz + dx, v + dz, dx, dy, flip_u=True),
        "up":    rect(u + dz,        v,      dx, dz, flip_u=True),
        "down":  rect(u + dz + dx,   v,      dx, dz, flip_u=True),
    }


def clamp_face_uv(face):
    u, v = face["uv"]
    su, sv = face["uv_size"]
    u0 = max(0.0, min(128.0, u))
    v0 = max(0.0, min(128.0, v))
    u1 = max(0.0, min(128.0, u + su))
    v1 = max(0.0, min(128.0, v + sv))
    face["uv"] = [round(u0, 4), round(v0, 4)]
    face["uv_size"] = [round(u1 - u0, 4), round(v1 - v0, 4)]
    return face


def patch_blight_leg_alpha():
    for fname in ("blight_shroud_t1.png", "blight_shroud_t2.png"):
        path = ROOT / "src/main/resources/assets/swampwanderer/textures/models/armor" / fname
        img = Image.open(path).convert("RGBA")
        px = img.load()
        changed = 0
        # R_leg (0,64): rows 78..79 transparent; L_leg (0,80): rows 94..95 transparent
        for base_v in (64, 80):
            src_y = base_v + 13
            for dy in (14, 15):
                y = base_v + dy
                for x in range(16):
                    if px[x, y][3] < 128:
                        fill = px[x, src_y]
                        if fill[3] >= 128:
                            px[x, y] = fill
                            changed += 1
        if changed:
            img.save(path)
        print(f"Patched {fname}: filled {changed} bottom-leg transparent pixels")


def main():
    with zipfile.ZipFile(ISS_JAR, "r") as z:
        src = json.loads(z.read("assets/irons_spellbooks/geo/shadowwalker_armor.geo.json").decode("utf-8"))

    geo = src["minecraft:geometry"][0]
    desc = geo["description"]
    src_w = float(desc["texture_width"])
    src_h = float(desc["texture_height"])
    desc["identifier"] = "geometry.swampwanderer.shadowwalker_fixed"
    desc["texture_width"] = 128
    desc["texture_height"] = 128

    for bone in geo["bones"]:
        bname = bone["name"]
        cubes = bone.get("cubes", [])
        for idx, cube in enumerate(cubes):
            key = (bname, idx)
            if key in INFLATE_OVERRIDES:
                cube["inflate"] = INFLATE_OVERRIDES[key]
            uv = cube.get("uv")
            if isinstance(uv, list):
                mirror = bool(cube.pop("mirror", False))
                per_face = box_uv_to_per_face_128(uv, cube["size"], mirror, src_w, src_h)
                cube["uv"] = {k: clamp_face_uv(v) for k, v in per_face.items()}
            elif isinstance(uv, dict):
                sx = 128.0 / src_w
                sy = 128.0 / src_h
                for fname, fobj in uv.items():
                    fu, fv = fobj["uv"]
                    fsu, fsv = fobj["uv_size"]
                    fobj["uv"] = [fu * sx, fv * sy]
                    fobj["uv_size"] = [fsu * sx, fsv * sy]
                    clamp_face_uv(fobj)

    OUT_GEO.parent.mkdir(parents=True, exist_ok=True)
    with open(OUT_GEO, "w", encoding="utf-8", newline="\n") as f:
        json.dump(src, f, indent=2)
    print(f"Wrote {OUT_GEO} ({len(geo['bones'])} bones, 128x128 per-face UV)")

    patch_blight_leg_alpha()


if __name__ == "__main__":
    main()
