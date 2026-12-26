#!/usr/bin/env python3
"""Generate 3D Gladiator Twin Hatchets assets & Gladiator warrior skin:
  - src/main/resources/assets/swampwanderer/textures/item/gladiator_hatchets.png    (64x64 RGBA)
  - src/main/resources/assets/swampwanderer/textures/item/gladiator_hatchets_e.png  (64x64 RGBA emissive ember notches)
  - src/main/resources/assets/swampwanderer/models/item/gladiator_hatchets.json     (MC 3D item model, forward grip)
  - bbmodels/gladiator_hatchets.bbmodel                                             (Blockbench 5.0 project)
  - src/main/resources/assets/swampwanderer/textures/entity/gladiator.png           (64x64 battle-scarred warrior skin)
  - <scratch_dir>/gladiator_hatchets_preview.png                                    (multi-angle textured 3D render)
"""

import base64
import json
import math
import random
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ITEM_TEX_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "item"
ENTITY_TEX_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "textures" / "entity"
MODEL_DIR = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "models" / "item"
BBMODEL_DIR = ROOT / "bbmodels"
SCRATCH_DIR = Path(r"C:\Users\Max\.gemini\antigravity\brain\cb4c24de-d64f-4f3f-9beb-8558773ef328\scratch")
PREVIEW_PATH = SCRATCH_DIR / "gladiator_hatchets_preview.png"

ALLOWED_ANGLES = {-45, -22.5, 0, 22.5, 45}
TEX_SIZE = 64

# Standard forward grip (fist centered on leather haft, axe blade facing -Z forward)
DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {"rotation": [8, 0, 0],     "translation": [0.0, 2.2, 0.8],  "scale": [0.92, 0.92, 0.92]},
    "thirdperson_lefthand":  {"rotation": [8, 0, 0],     "translation": [0.0, 2.2, 0.8],  "scale": [0.92, 0.92, 0.92]},
    "firstperson_righthand": {"rotation": [12, -16, -6], "translation": [1.5, 2.4, -0.5], "scale": [0.82, 0.82, 0.82]},
    "firstperson_lefthand":  {"rotation": [12, 16, 6],   "translation": [1.5, 2.4, -0.5], "scale": [0.82, 0.82, 0.82]},
    "gui":    {"rotation": [14, -22, -40], "translation": [0.4, -0.6, 0.0], "scale": [0.68, 0.68, 0.68]},
    "ground": {"rotation": [0, 0, 0],      "translation": [0.0, 3.0, 0.0],  "scale": [0.58, 0.58, 0.58]},
    "fixed":  {"rotation": [0, 90, -35],   "translation": [0.0, 0.0, 0.0],  "scale": [0.76, 0.76, 0.76]},
}


def clamp(v, lo, hi):
    return lo if v < lo else (hi if v > hi else v)


def lerp(a, b, t):
    return a + (b - a) * t


def lerp_rgb(c1, c2, t, a=255):
    t = clamp(t, 0.0, 1.0)
    return (
        int(round(lerp(c1[0], c2[0], t))),
        int(round(lerp(c1[1], c2[1], t))),
        int(round(lerp(c1[2], c2[2], t))),
        a,
    )


def jitter(rgb, delta, rng, a=255):
    d = rng.randint(-delta, delta)
    return (clamp(rgb[0] + d, 0, 255), clamp(rgb[1] + d, 0, 255), clamp(rgb[2] + d, 0, 255), a)


def px_uv(u1, v1, u2, v2):
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


# Atlas layout (64x64):
#   (0,  0)-(32, 32): Forged dark iron bearded axe blade with bright honed edge
#   (32, 0)-(64, 16): Aged arena bronze / gold collar & rivets
#   (32,16)-(64, 32): Crimson leather-wrapped oak grip with dark cord cross-wrap
#   (0, 32)-(32, 64): Emissive molten ember-red runes / heated edge notches (_e.png)
#   (32,32)-(64, 64): Dark seasoned oak wood haft
UV_STEEL = px_uv(0, 0, 32, 32)
UV_EDGE = px_uv(0, 0, 10, 32)
UV_SPINE = px_uv(20, 0, 32, 32)
UV_BRONZE = px_uv(32, 0, 64, 16)
UV_GRIP = px_uv(32, 16, 64, 32)
UV_EMBER = px_uv(0, 32, 32, 64)
UV_WOOD = px_uv(32, 32, 64, 64)


def generate_hatchet_textures():
    rng = random.Random(7331)
    tex = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    tpx = tex.load()
    epx = emi.load()

    # 1) Forged dark iron blade (bright honed steel edge on left)
    c_edge = (205, 198, 190)
    c_mid = (96, 90, 88)
    c_body = (48, 44, 44)
    c_dark = (28, 25, 26)
    for y in range(32):
        for x in range(32):
            u = x / 31.0
            nick = 0.04 * math.sin(y * 1.1)
            if u < 0.16 + nick:
                rgb = lerp_rgb(c_edge, c_mid, u / 0.22)[:3]
            elif u < 0.36 + nick:
                rgb = lerp_rgb(c_mid, c_body, (u - 0.14) / 0.24)[:3]
            else:
                rgb = lerp_rgb(c_body, c_dark, (u - 0.36) / 0.64)[:3]
            if (x * 7 + y * 13) % 29 == 0:
                rgb = lerp_rgb(rgb, (130, 122, 118), 0.25)[:3]
            tpx[x, y] = jitter(rgb, 5, rng)

    # 2) Arena bronze / gold collar & rivets
    for y in range(16):
        for x in range(32, 64):
            v = y / 15.0
            rim = 1.0 if (x in (32, 63) or y in (0, 15)) else 0.0
            rgb = lerp_rgb((196, 150, 68), (112, 74, 30), v)[:3]
            if rim:
                rgb = lerp_rgb(rgb, (242, 206, 118), 0.5)[:3]
            elif (x - 32) % 8 in (3, 4) and y in (6, 7, 8):
                rgb = lerp_rgb(rgb, (240, 200, 112), 0.55)[:3]
            tpx[x, y] = jitter(rgb, 5, rng)

    # 3) Crimson leather-wrapped handle
    for y in range(16, 32):
        for x in range(32, 64):
            ly = (y - 16) % 6
            lx = (x - 32) % 8
            if ly == 0 or (lx + ly) % 6 == 0:
                rgb = jitter((48, 18, 16), 4, rng)
            else:
                hi = 14 if ly == 2 else 0
                rgb = jitter((134 + hi, 34 + hi // 3, 28 + hi // 3), 5, rng)
            tpx[x, y] = rgb

    # 4) Emissive molten ember-red fury notches
    for y in range(32, 64):
        ly = y - 32
        for x in range(32):
            dist = abs(x - 15.5) / 15.5
            pulse = 0.5 + 0.5 * math.sin(ly * 0.55)
            core = clamp(1.0 - dist * 1.1, 0.0, 1.0)
            rgb = lerp_rgb((148, 22, 16), (255, 166, 62), core * 0.72 + pulse * 0.28)[:3]
            rgba = jitter(rgb, 5, rng)
            tpx[x, y] = rgba
            epx[x, y] = rgba

    # 5) Seasoned dark oak wood haft
    for y in range(32, 64):
        for x in range(32, 64):
            grain = math.sin((x - 32) * 0.85 + math.sin(y * 0.25) * 1.6)
            base = lerp_rgb((72, 46, 28), (42, 26, 16), (grain + 1.0) * 0.5)[:3]
            tpx[x, y] = jitter(base, 4, rng)

    return tex, emi


def generate_gladiator_skin():
    """64x64 battle-scarred tanned bronze warrior skin matching Gladiator T1 armor."""
    rng = random.Random(5512)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def fill_rect(x0, y0, x1, y1, c_top, c_bot):
        h = max(1, y1 - y0 - 1)
        for y in range(y0, y1):
            t = (y - y0) / h
            base = lerp_rgb(c_top, c_bot, t)[:3]
            for x in range(x0, x1):
                px[x, y] = jitter(base, 4, rng)

    skin_hi = (168, 122, 88)
    skin_lo = (128, 86, 58)
    hair = (42, 28, 22)

    # Head
    fill_rect(8, 0, 24, 8, hair, (32, 22, 18))
    fill_rect(0, 8, 32, 16, skin_hi, skin_lo)
    fill_rect(0, 8, 32, 10, hair, (36, 24, 18))
    # Fierce ember eyes + brow scar
    px[9, 12] = (232, 92, 34, 255)
    px[10, 12] = (255, 206, 108, 255)
    px[13, 12] = (255, 206, 108, 255)
    px[14, 12] = (232, 92, 34, 255)
    px[10, 11] = (92, 42, 36, 255)
    px[10, 13] = (108, 52, 42, 255)
    # Dark beard shadow
    fill_rect(8, 14, 16, 16, (58, 38, 28), (38, 24, 18))

    # Torso (under chestplate)
    fill_rect(20, 16, 36, 20, skin_hi, skin_lo)
    fill_rect(16, 20, 40, 32, skin_lo, (96, 64, 44))

    # Right arm & Left arm (left arm is visibly bare on Gladiator armor)
    fill_rect(44, 16, 52, 20, skin_hi, skin_lo)
    fill_rect(40, 20, 56, 32, skin_hi, skin_lo)
    fill_rect(36, 48, 44, 52, skin_hi, skin_lo)
    fill_rect(32, 52, 48, 64, skin_hi, skin_lo)
    # Leather forearm wraps on bare left arm
    fill_rect(32, 58, 48, 62, (98, 52, 32), (68, 34, 22))
    fill_rect(32, 59, 48, 60, (162, 122, 52), (132, 96, 38))
    # Battle scar across bicep
    px[37, 54] = (118, 56, 46, 255)
    px[38, 55] = (108, 48, 40, 255)

    # Legs (partially exposed below gladiator skirt/greaves)
    fill_rect(4, 16, 12, 20, skin_hi, skin_lo)
    fill_rect(0, 20, 16, 32, skin_hi, skin_lo)
    fill_rect(20, 48, 28, 52, skin_hi, skin_lo)
    fill_rect(16, 52, 32, 64, skin_hi, skin_lo)
    # Calf leather straps
    fill_rect(0, 26, 16, 28, (76, 42, 26), (56, 30, 18))
    fill_rect(16, 58, 32, 60, (76, 42, 26), (56, 30, 18))

    return img


class ModelBuilder:
    def __init__(self):
        self.elements = []
        self.groups = {}

    def add_group(self, name, origin=(8, 8, 8)):
        self.groups[name] = {"name": name, "origin": list(origin), "children": []}

    def box(self, group, name, frm, to, uv_map, rot=None, light=0, shade=True):
        faces = {}
        for fn in ("north", "south", "east", "west", "up", "down"):
            uv = uv_map.get(fn, uv_map.get("all"))
            if uv is not None:
                faces[fn] = {"uv": list(uv), "texture": "#0"}
        el = {
            "name": name,
            "from": [round(float(v), 4) for v in frm],
            "to": [round(float(v), 4) for v in to],
            "shade": shade,
            "faces": faces,
        }
        if rot is not None:
            el["rotation"] = {
                "origin": [round(float(v), 4) for v in rot["origin"]],
                "axis": rot["axis"],
                "angle": rot["angle"],
            }
        if light > 0:
            el["neoforge_data"] = {"block_light": light, "sky_light": light}
        idx = len(self.elements)
        self.elements.append(el)
        self.groups[group]["children"].append(idx)
        return el


def build_hatchet_model():
    """Chunky Gladiator bearded battle-hatchet centered at (8.0, y, 8.0), blade facing -Z."""
    mb = ModelBuilder()
    mb.add_group("pommel", (8.0, 2.0, 8.0))
    mb.add_group("haft", (8.0, 8.5, 8.0))
    mb.add_group("collar", (8.0, 15.5, 8.0))
    mb.add_group("blade", (8.0, 17.5, 8.0))
    mb.add_group("ember", (8.0, 17.5, 8.0))

    # Pommel spike & bronze butt-cap
    mb.box("pommel", "pommel_spike", (7.45, 0.8, 7.45), (8.55, 1.55, 8.55), {"all": UV_STEEL})
    mb.box("pommel", "pommel_cap", (7.1, 1.55, 7.05), (8.9, 2.55, 8.95), {"all": UV_BRONZE})
    mb.box("pommel", "pommel_ring", (7.22, 2.55, 7.18), (8.78, 3.05, 8.82), {"all": UV_STEEL})

    # Crimson-wrapped oak haft (grip centered at y=3.0..9.2)
    mb.box("haft", "grip_wrap", (7.32, 3.05, 7.22), (8.68, 9.25, 8.78), {"all": UV_GRIP})
    mb.box("haft", "grip_band_low", (7.22, 4.4, 7.14), (8.78, 4.95, 8.86), {"all": UV_BRONZE})
    mb.box("haft", "grip_band_mid", (7.22, 7.5, 7.14), (8.78, 8.05, 8.86), {"all": UV_BRONZE})
    mb.box("haft", "shaft_upper", (7.36, 9.25, 7.26), (8.64, 15.2, 8.74), {"all": UV_WOOD})

    # Bronze axe-head socket & top finial spike
    mb.box("collar", "socket_lower", (7.05, 14.8, 6.75), (8.95, 15.65, 9.25), {"all": UV_BRONZE})
    mb.box("collar", "socket_core", (7.0, 15.65, 6.65), (9.0, 19.35, 9.35), {"all": UV_STEEL})
    mb.box("collar", "socket_upper", (7.05, 19.35, 6.75), (8.95, 20.1, 9.25), {"all": UV_BRONZE})
    mb.box("collar", "top_spike_base", (7.4, 20.1, 7.25), (8.6, 21.45, 8.75), {"all": UV_STEEL})
    mb.box("collar", "top_spike_tip", (7.6, 21.45, 7.55), (8.4, 22.85, 8.45), {"all": UV_EDGE})

    # Rear counterweight spike / hammer poll (+Z south)
    mb.box("blade", "rear_poll_base", (7.32, 16.4, 9.35), (8.68, 18.6, 10.65), {"all": UV_BRONZE})
    mb.box("blade", "rear_poll_spike", (7.55, 16.85, 10.65), (8.45, 18.15, 12.15), {"all": UV_STEEL})

    # Bearded front axe blade (-Z north)
    blade_uv = {
        "east": UV_STEEL,
        "west": UV_STEEL,
        "north": UV_EDGE,
        "south": UV_SPINE,
        "up": UV_SPINE,
        "down": UV_SPINE,
    }
    mb.box("blade", "axe_neck", (7.38, 15.9, 4.95), (8.62, 19.1, 6.65), blade_uv)
    mb.box("blade", "axe_cheek", (7.55, 14.5, 3.35), (8.45, 20.35, 5.05), blade_uv)
    mb.box("blade", "axe_beard", (7.62, 12.85, 3.55), (8.38, 14.55, 4.75), blade_uv)
    # Razor cutting edge arc
    mb.box("blade", "edge_mid", (7.78, 14.1, 2.45), (8.22, 20.55, 3.45), {"all": UV_EDGE})
    mb.box("blade", "edge_horn_top", (7.82, 19.9, 2.85), (8.18, 21.55, 3.95), {"all": UV_EDGE})
    mb.box("blade", "edge_beard_tip", (7.82, 12.15, 2.95), (8.18, 14.15, 3.85), {"all": UV_EDGE})
    # Bronze cheek braces
    mb.box("blade", "brace_l", (7.32, 16.55, 4.35), (7.58, 18.45, 6.75), {"all": UV_BRONZE})
    mb.box("blade", "brace_r", (8.42, 16.55, 4.35), (8.68, 18.45, 6.75), {"all": UV_BRONZE})

    # Glowing molten ember notches (both sides, emissive)
    mb.box("ember", "ember_rune_l", (7.48, 15.3, 3.85), (7.58, 19.4, 4.25), {"all": UV_EMBER}, light=15, shade=False)
    mb.box("ember", "ember_rune_r", (8.42, 15.3, 3.85), (8.52, 19.4, 4.25), {"all": UV_EMBER}, light=15, shade=False)
    mb.box("ember", "ember_core_l", (6.92, 17.05, 7.55), (7.05, 17.95, 8.45), {"all": UV_EMBER}, light=14, shade=False)
    mb.box("ember", "ember_core_r", (8.95, 17.05, 7.55), (9.08, 17.95, 8.45), {"all": UV_EMBER}, light=14, shade=False)
    mb.box("ember", "ember_pommel", (7.65, 1.0, 7.65), (8.35, 1.55, 8.35), {"all": UV_EMBER}, light=12, shade=False)

    return mb


def export_item_json(mb, out_path):
    data = {
        "credit": "SwampWanderer build_gladiator_hatchets_model.py",
        "texture_size": [TEX_SIZE, TEX_SIZE],
        "textures": {
            "0": "swampwanderer:item/gladiator_hatchets",
            "particle": "swampwanderer:item/gladiator_hatchets",
        },
        "elements": mb.elements,
        "display": DISPLAY_TRANSFORMS,
        "groups": [
            {"name": g["name"], "origin": g["origin"], "children": g["children"]}
            for g in mb.groups.values()
        ],
    }
    out_path.write_text(json.dumps(data, indent=2), encoding="utf-8")


def export_bbmodel(mb, tex_path, out_path):
    tex_b64 = base64.b64encode(tex_path.read_bytes()).decode("ascii")
    tex_uuid = str(uuid.uuid5(uuid.NAMESPACE_DNS, "swampwanderer.gladiator_hatchets.tex"))
    bb_elements = []
    elem_uuids = []
    for i, el in enumerate(mb.elements):
        eu = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.gladiator_hatchets.el.{i}"))
        elem_uuids.append(eu)
        faces = {fn: {"uv": [c * 4.0 for c in fd["uv"]], "texture": 0} for fn, fd in el["faces"].items()}
        obj = {
            "name": el["name"],
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "from": el["from"],
            "to": el["to"],
            "origin": el["rotation"]["origin"] if "rotation" in el else [8, 8, 8],
            "color": i % 8,
            "faces": faces,
            "type": "cube",
            "uuid": eu,
        }
        bb_elements.append(obj)

    outliner = []
    for g in mb.groups.values():
        gu = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.gladiator_hatchets.grp.{g['name']}"))
        outliner.append({
            "name": g["name"],
            "origin": g["origin"],
            "color": 0,
            "uuid": gu,
            "export": True,
            "isOpen": True,
            "children": [elem_uuids[idx] for idx in g["children"]],
        })

    bb = {
        "meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False},
        "name": "gladiator_hatchets",
        "model_identifier": "gladiator_hatchets",
        "resolution": {"width": TEX_SIZE, "height": TEX_SIZE},
        "elements": bb_elements,
        "outliner": outliner,
        "textures": [{
            "path": str(tex_path),
            "name": "gladiator_hatchets.png",
            "folder": "",
            "namespace": "swampwanderer",
            "id": "0",
            "particle": True,
            "render_mode": "default",
            "visible": True,
            "mode": "bitmap",
            "saved": True,
            "uuid": tex_uuid,
            "source": f"data:image/png;base64,{tex_b64}",
        }],
    }
    out_path.write_text(json.dumps(bb, indent=2), encoding="utf-8")


def render_view(canvas, zbuf, mb, tex, cx_px, cy_px, center_x, center_y, scale, yaw_deg, pitch_deg, roll_deg, clip_box, dark=False):
    tw, th = tex.size
    tpx = tex.load()
    w, h = canvas.size
    out = canvas.load()
    cy, sy = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
    cp, sp = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))
    cr, sr = math.cos(math.radians(roll_deg)), math.sin(math.radians(roll_deg))
    lx, ly, lz = 0.42, 0.52, 0.74
    ll = math.sqrt(lx * lx + ly * ly + lz * lz)
    lx, ly, lz = lx / ll, ly / ll, lz / ll
    x0c, y0c, x1c, y1c = clip_box

    def proj(p):
        px, py, pz = p[0] - center_x, p[1] - center_y, p[2] - 8.0
        rx = px * cy + pz * sy
        rz = -px * sy + pz * cy
        ry = py * cp - rz * sp
        rz2 = py * sp + rz * cp
        fx = rx * cr - ry * sr
        fy = rx * sr + ry * cr
        return (cx_px + fx * scale, cy_px - fy * scale, rz2)

    def rtri(a, b, c, ua, ub, uc, shade):
        minx = max(x0c, int(math.floor(min(a[0], b[0], c[0]))))
        maxx = min(x1c, int(math.ceil(max(a[0], b[0], c[0]))))
        miny = max(y0c, int(math.floor(min(a[1], b[1], c[1]))))
        maxy = min(y1c, int(math.ceil(max(a[1], b[1], c[1]))))
        den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
        if abs(den) < 1e-6:
            return
        for y in range(miny, maxy + 1):
            for x in range(minx, maxx + 1):
                w1 = ((b[1] - c[1]) * (x - c[0]) + (c[0] - b[0]) * (y - c[1])) / den
                w2 = ((c[1] - a[1]) * (x - c[0]) + (a[0] - c[0]) * (y - c[1])) / den
                w3 = 1.0 - w1 - w2
                if w1 < -1e-4 or w2 < -1e-4 or w3 < -1e-4:
                    continue
                z = w1 * a[2] + w2 * b[2] + w3 * c[2]
                idx = y * w + x
                if z <= zbuf[idx]:
                    continue
                u = (w1 * ua[0] + w2 * ub[0] + w3 * uc[0]) / 16.0
                v = (w1 * ua[1] + w2 * ub[1] + w3 * uc[1]) / 16.0
                col = tpx[clamp(int(u * tw), 0, tw - 1), clamp(int(v * th), 0, th - 1)]
                if col[3] < 128:
                    continue
                zbuf[idx] = z
                out[x, y] = (
                    clamp(int(col[0] * shade), 0, 255),
                    clamp(int(col[1] * shade), 0, 255),
                    clamp(int(col[2] * shade), 0, 255),
                )

    fdefs = [
        ("north", (0, 1, 5, 4), (0, 0, -1)),
        ("south", (3, 2, 6, 7), (0, 0, 1)),
        ("west",  (3, 0, 4, 7), (-1, 0, 0)),
        ("east",  (1, 2, 6, 5), (1, 0, 0)),
        ("up",    (4, 5, 6, 7), (0, 1, 0)),
        ("down",  (3, 2, 1, 0), (0, -1, 0)),
    ]
    for el in mb.elements:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        corners = [
            (x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1),
            (x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1),
        ]
        lv = el.get("neoforge_data", {}).get("block_light", 0)
        for fn, idxs, nrm in fdefs:
            fd = el["faces"].get(fn)
            if not fd:
                continue
            rx = nrm[0] * cy + nrm[2] * sy
            rz = -nrm[0] * sy + nrm[2] * cy
            ry = nrm[1] * cp - rz * sp
            rz2 = nrm[1] * sp + rz * cp
            if rz2 < -0.05:
                continue
            fx, fy = rx * cr - ry * sr, rx * sr + ry * cr
            dot = max(0.0, fx * lx + fy * ly + rz2 * lz)
            if dark:
                shade = (0.78 + 0.35 * (lv / 15.0)) if lv > 0 else (0.14 + 0.14 * dot)
            elif lv > 0:
                shade = 0.96 + 0.12 * dot
            else:
                shade = 0.52 + 0.58 * dot
            ppts = [proj(corners[i]) for i in idxs]
            u0, v0, u1, v1 = fd["uv"]
            uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            rtri(ppts[0], ppts[1], ppts[2], uvs[0], uvs[1], uvs[2], shade)
            rtri(ppts[0], ppts[2], ppts[3], uvs[0], uvs[2], uvs[3], shade)


def render_preview(mb, tex, emi, skin):
    w, h = 1120, 620
    canvas = Image.new("RGB", (w, h), (26, 20, 18))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([14, 42, 740, h - 14], outline=(140, 96, 56), width=2)
    draw.rectangle([756, 42, w - 14, 320], fill=(12, 8, 8), outline=(140, 96, 56), width=2)
    draw.rectangle([756, 336, w - 14, h - 14], outline=(140, 96, 56), width=2)
    draw.text((18, 14), "GLADIATOR TWIN HATCHETS (64x64) + GLADIATOR WARRIOR SKIN", fill=(242, 198, 128))
    draw.text((28, 50), "3/4 Hero                          Side Blade                     Front", fill=(198, 174, 148))
    draw.text((768, 50), "NIGHT GLOW (Emissive Ember Runes)", fill=(255, 148, 82))
    draw.text((768, 346), "Atlas _e.png & Gladiator Skin (64x64)", fill=(198, 174, 148))

    z = [-1e9] * (w * h)
    render_view(canvas, z, mb, tex, 190, 325, 8.0, 12.0, 19.0, -58, 14, -14, (16, 44, 380, h - 16))
    render_view(canvas, z, mb, tex, 470, 325, 8.0, 12.0, 19.0, -90, 0, 0, (380, 44, 600, h - 16))
    render_view(canvas, z, mb, tex, 668, 325, 8.0, 12.0, 19.0, 0, 0, 0, (600, 44, 738, h - 16))
    zn = [-1e9] * (w * h)
    render_view(canvas, zn, mb, tex, 935, 190, 8.0, 16.0, 18.0, -68, 12, -18, (758, 68, w - 16, 318), dark=True)

    sw_t = tex.resize((96, 96), Image.NEAREST)
    sw_e = emi.resize((96, 96), Image.NEAREST)
    sw_s = skin.resize((96, 96), Image.NEAREST)
    canvas.paste(sw_t, (772, 380), sw_t)
    ebg = Image.new("RGB", (96, 96), (12, 8, 8))
    ebg.paste(sw_e, (0, 0), sw_e)
    canvas.paste(ebg, (882, 380))
    canvas.paste(sw_s, (992, 380), sw_s)
    draw.text((776, 484), "hatchets.png", fill=(210, 185, 160))
    draw.text((898, 484), "emissive _e", fill=(255, 148, 82))
    draw.text((998, 484), "gladiator skin", fill=(210, 185, 160))
    draw.text((772, 520), "Zero floating voxels | Bounds [-16,32] OK", fill=(150, 215, 150))

    SCRATCH_DIR.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_PATH, "PNG")
    print(f"PREVIEW: {PREVIEW_PATH}")


def _boxes_touch(a, b, eps=0.05):
    for i in range(3):
        if a["to"][i] + eps < b["from"][i] or b["to"][i] + eps < a["from"][i]:
            return False
    return True


def self_check(tex_path, emi_path, skin_path, model_path, bb_path):
    for p in (tex_path, emi_path, skin_path):
        im = Image.open(p)
        assert im.size == (TEX_SIZE, TEX_SIZE) and im.mode == "RGBA"
    raw = model_path.read_bytes()
    assert not raw.startswith(b"\xef\xbb\xbf")
    mj = json.loads(raw.decode("utf-8"))
    els = mj["elements"]
    assert len(els) >= 18
    for el in els:
        for c in el["from"] + el["to"]:
            assert -16.0 <= c <= 32.0
        for i in range(3):
            assert el["from"][i] <= el["to"][i]
        for fn, fd in el["faces"].items():
            for uvc in fd["uv"]:
                assert 0.0 <= uvc <= 16.0
    visited = {0}
    stack = [0]
    while stack:
        cur = stack.pop()
        for j, other in enumerate(els):
            if j not in visited and _boxes_touch(els[cur], other):
                visited.add(j)
                stack.append(j)
    assert len(visited) == len(els), f"Floating elements detected: {len(els) - len(visited)}"
    bb_raw = bb_path.read_bytes()
    assert not bb_raw.startswith(b"\xef\xbb\xbf")
    bb = json.loads(bb_raw.decode("utf-8"))
    assert bb["meta"]["format_version"] == "5.0"
    assert len(bb["elements"]) == len(els)
    print(f"OK: {len(els)} connected elements, 0 floating voxels, valid UVs/JSON/BBModel 5.0")


def main():
    ITEM_TEX_DIR.mkdir(parents=True, exist_ok=True)
    ENTITY_TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    tex, emi = generate_hatchet_textures()
    skin = generate_gladiator_skin()

    tex_path = ITEM_TEX_DIR / "gladiator_hatchets.png"
    emi_path = ITEM_TEX_DIR / "gladiator_hatchets_e.png"
    skin_path = ENTITY_TEX_DIR / "gladiator.png"
    model_path = MODEL_DIR / "gladiator_hatchets.json"
    bb_path = BBMODEL_DIR / "gladiator_hatchets.bbmodel"

    tex.save(tex_path, "PNG")
    emi.save(emi_path, "PNG")
    skin.save(skin_path, "PNG")

    mb = build_hatchet_model()
    export_item_json(mb, model_path)
    export_bbmodel(mb, tex_path, bb_path)

    self_check(tex_path, emi_path, skin_path, model_path, bb_path)
    render_preview(mb, tex, emi, skin)


if __name__ == "__main__":
    main()
