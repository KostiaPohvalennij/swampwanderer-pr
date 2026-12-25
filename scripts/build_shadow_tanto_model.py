#!/usr/bin/env python3
"""Generate 3D Shadow Twin Tanto assets & Shadow Assassin humanoid shadow skin:
  - src/main/resources/assets/swampwanderer/textures/item/shadow_tanto.png       (64x64 RGBA)
  - src/main/resources/assets/swampwanderer/textures/item/shadow_tanto_e.png     (64x64 RGBA emissive violet rune)
  - src/main/resources/assets/swampwanderer/models/item/shadow_tanto.json        (MC 3D item model, reverse grip)
  - bbmodels/shadow_tanto.bbmodel                                                (Blockbench 5.0 project)
  - src/main/resources/assets/swampwanderer/textures/entity/shadow_assassin.png  (64x64 dark shadow humanoid skin)
  - <scratch_dir>/shadow_tanto_preview.png                                       (multi-angle textured 3D render)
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
PREVIEW_PATH = SCRATCH_DIR / "shadow_tanto_preview.png"

ALLOWED_ANGLES = {-45, -22.5, 0, 22.5, 45}
TEX_SIZE = 64

# Display transforms: standard forward grip (fist centered on silk handle, blade extending forward)
DISPLAY_TRANSFORMS = {
    "thirdperson_righthand": {"rotation": [6, 0, 0],      "translation": [0.0, 2.4, 0.8],  "scale": [0.92, 0.92, 0.92]},
    "thirdperson_lefthand":  {"rotation": [6, 0, 0],      "translation": [0.0, 2.4, 0.8],  "scale": [0.92, 0.92, 0.92]},
    "firstperson_righthand": {"rotation": [10, -15, -6],  "translation": [1.5, 2.5, -0.5], "scale": [0.85, 0.85, 0.85]},
    "firstperson_lefthand":  {"rotation": [10, 15, 6],    "translation": [1.5, 2.5, -0.5], "scale": [0.85, 0.85, 0.85]},
    "gui":    {"rotation": [15, -25, -45], "translation": [0.2, 0.2, 0.0], "scale": [0.78, 0.78, 0.78]},
    "ground": {"rotation": [0, 0, 0],      "translation": [0.0, 3.0, 0.0], "scale": [0.60, 0.60, 0.60]},
    "fixed":  {"rotation": [0, 90, -35],   "translation": [0.0, 0.0, 0.0], "scale": [0.82, 0.82, 0.82]},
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
    """64x64 pixel coords -> MC [0, 16] UV coords."""
    return [round(u1 / 4.0, 4), round(v1 / 4.0, 4), round(u2 / 4.0, 4), round(v2 / 4.0, 4)]


# Atlas layout (64x64):
#   (0,  0)-(32, 32): Blackened steel blade (hamon wave + violet edge tint)
#   (32, 0)-(64, 16): Dark gunmetal tsuba / habaki / pommel metal
#   (32,16)-(64, 32): Dark silk ito-wrapped tsuka handle with diamond pattern
#   (0, 32)-(32, 64): Emissive violet shadow-rune groove (also written to _e.png)
#   (32,32)-(64, 64): Subtle dark-violet core metal & accent bevels (non-emissive edge, glow center)
UV_BLADE = px_uv(0, 0, 32, 32)
UV_BLADE_EDGE = px_uv(0, 0, 10, 32)
UV_BLADE_SPINE = px_uv(22, 0, 32, 32)
UV_METAL = px_uv(32, 0, 64, 16)
UV_GRIP = px_uv(32, 16, 64, 32)
UV_RUNE = px_uv(0, 32, 32, 64)
UV_ACCENT = px_uv(32, 32, 64, 64)


def generate_tanto_textures():
    rng = random.Random(4207)
    tex = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    emi = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    tpx = tex.load()
    epx = emi.load()

    # 1) Blackened steel blade (0..31, 0..31) — bright razor edge on left, dark gunmetal spine on right
    c_edge = (176, 168, 208)
    c_hamon = (108, 96, 146)
    c_body = (38, 36, 52)
    c_spine = (22, 20, 30)
    for y in range(32):
        wave = 0.08 * math.sin(y * 0.72) + 0.04 * math.cos(y * 1.35)
        tip_bright = clamp((y - 20) / 14.0, 0.0, 0.35)
        for x in range(32):
            u = x / 31.0
            if u < 0.16 + wave * 0.3:
                rgb = lerp_rgb(c_edge, c_hamon, u / 0.22)[:3]
            elif u < 0.34 + wave:
                rgb = lerp_rgb(c_hamon, c_body, (u - 0.14) / 0.22)[:3]
            else:
                rgb = lerp_rgb(c_body, c_spine, (u - 0.34) / 0.66)[:3]
            rgb = lerp_rgb(rgb, (210, 200, 235), tip_bright * (1.0 - u * 0.7))[:3]
            tpx[x, y] = jitter(rgb, 5, rng)

    # 2) Gunmetal tsuba / habaki / kashira pommel (32..63, 0..15)
    for y in range(16):
        for x in range(32, 64):
            u = (x - 32) / 31.0
            v = y / 15.0
            rim = 1.0 if (x in (32, 63) or y in (0, 15)) else 0.0
            base = lerp_rgb((52, 48, 68), (28, 25, 38), v)[:3]
            if rim:
                base = lerp_rgb(base, (124, 96, 178), 0.55)[:3]
            elif (x + y) % 9 == 0:
                base = lerp_rgb(base, (88, 76, 118), 0.3)[:3]
            tpx[x, y] = jitter(base, 4, rng)

    # 3) Silk ito-wrapped tsuka handle (32..63, 16..31)
    for y in range(16, 32):
        for x in range(32, 64):
            lx = (x - 32) % 8
            ly = (y - 16) % 8
            # Crossed diagonal diamond wrap
            d = abs(lx - 3.5) + abs(ly - 3.5)
            if d < 2.2:
                # Samegawa (dark violet-grey ray skin underneath)
                rgb = jitter((64, 42, 92), 6, rng)
            elif d < 3.4:
                # Crisp dark cord border
                rgb = jitter((20, 16, 28), 3, rng)
            else:
                # Black-indigo silk wrap with slight highlight
                hi = 10 if (lx == 0 or ly == 0) else 0
                rgb = jitter((32 + hi, 26 + hi, 44 + hi), 4, rng)
            tpx[x, y] = rgb

    # 4) Emissive violet shadow-rune groove (0..31, 32..63)
    for y in range(32, 64):
        ly = y - 32
        for x in range(32):
            dist = abs(x - 15.5) / 15.5
            pulse = 0.5 + 0.5 * math.sin(ly * 0.55)
            core = clamp(1.0 - dist * 1.15, 0.0, 1.0)
            rgb = lerp_rgb((82, 28, 162), (222, 168, 255), core * 0.72 + pulse * 0.28)[:3]
            rgba = jitter(rgb, 5, rng)
            tpx[x, y] = rgba
            epx[x, y] = rgba

    # 5) Accent violet/obsidian metal (32..63, 32..63) — non-emissive trim
    for y in range(32, 64):
        for x in range(32, 64):
            u = (x - 32) / 31.0
            v = (y - 32) / 31.0
            rgb = lerp_rgb((42, 28, 66), (112, 66, 172), 0.3 + 0.5 * abs(u - 0.5) + 0.2 * (1.0 - v))[:3]
            tpx[x, y] = jitter(rgb, 5, rng)

    return tex, emi


def generate_shadow_assassin_skin():
    """64x64 humanoid shadow skin (dark obsidian body + subtle glowing violet eyes)."""
    rng = random.Random(9012)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def fill_rect(x0, y0, x1, y1, c_top, c_bot):
        h = max(1, y1 - y0 - 1)
        for y in range(y0, y1):
            t = (y - y0) / h
            base = lerp_rgb(c_top, c_bot, t)[:3]
            for x in range(x0, x1):
                px[x, y] = jitter(base, 4, rng)

    # Head base (0..31, 0..15)
    fill_rect(8, 0, 24, 8, (18, 15, 26), (12, 10, 18))
    fill_rect(0, 8, 32, 16, (16, 13, 24), (9, 8, 15))
    # Subtle glowing violet eyes on front face (x=8..15, y=8..15)
    px[9, 12] = (158, 86, 255, 255)
    px[10, 12] = (232, 198, 255, 255)
    px[13, 12] = (232, 198, 255, 255)
    px[14, 12] = (158, 86, 255, 255)
    # Soft faint under-eye shadow glow
    px[9, 13] = (64, 34, 108, 255)
    px[10, 13] = (88, 48, 146, 255)
    px[13, 13] = (88, 48, 146, 255)
    px[14, 13] = (64, 34, 108, 255)

    # Torso (16..39, 16..31)
    fill_rect(20, 16, 36, 20, (18, 15, 26), (14, 12, 20))
    fill_rect(16, 20, 40, 32, (16, 13, 24), (10, 9, 16))

    # Right Arm (40..55, 16..31) & Left Arm (32..47, 48..63)
    fill_rect(44, 16, 52, 20, (18, 15, 26), (14, 12, 20))
    fill_rect(40, 20, 56, 32, (15, 12, 22), (9, 8, 14))
    fill_rect(36, 48, 44, 52, (18, 15, 26), (14, 12, 20))
    fill_rect(32, 52, 48, 64, (15, 12, 22), (9, 8, 14))

    # Right Leg (0..15, 16..31) & Left Leg (16..31, 48..63)
    fill_rect(4, 16, 12, 20, (16, 13, 22), (12, 10, 18))
    fill_rect(0, 20, 16, 32, (14, 11, 20), (8, 7, 13))
    fill_rect(20, 48, 28, 52, (16, 13, 22), (12, 10, 18))
    fill_rect(16, 52, 32, 64, (14, 11, 20), (8, 7, 13))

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


def build_tanto_model():
    """Vertical sleek Shadow Tanto centered at (8.0, y, 8.0), blade pointing +Y."""
    mb = ModelBuilder()
    mb.add_group("pommel", (8.0, 2.0, 8.0))
    mb.add_group("hilt", (8.0, 5.5, 8.0))
    mb.add_group("tsuba", (8.0, 9.0, 8.0))
    mb.add_group("blade", (8.0, 15.0, 8.0))
    mb.add_group("rune", (8.0, 15.0, 8.0))

    # Pommel (kashira) & pointed butt-cap
    mb.box("pommel", "kashira_tip", (7.6, 0.8, 7.35), (8.4, 1.5, 8.65), {"all": UV_ACCENT})
    mb.box("pommel", "kashira_cap", (7.45, 1.5, 7.0), (8.55, 2.35, 9.0), {"all": UV_METAL})
    mb.box("pommel", "kashira_ring", (7.55, 2.35, 7.1), (8.45, 2.75, 8.9), {"all": UV_ACCENT})

    # Silk-wrapped grip (tsuka) — centered inside hand at y=2.75..8.55
    mb.box("hilt", "tsuka_core", (7.52, 2.75, 7.12), (8.48, 8.55, 8.88), {"all": UV_GRIP})
    mb.box("hilt", "tsuka_knot_a", (7.44, 4.0, 7.06), (8.56, 4.45, 8.94), {"all": UV_METAL})
    mb.box("hilt", "tsuka_knot_b", (7.44, 6.2, 7.06), (8.56, 6.65, 8.94), {"all": UV_METAL})
    mb.box("hilt", "fuchi_collar", (7.42, 8.25, 6.95), (8.58, 8.95, 9.05), {"all": UV_METAL})

    # Guard (tsuba) — compact oval octagonal tanto guard + violet inlay rim
    mb.box("tsuba", "tsuba_core", (6.85, 8.95, 6.25), (9.15, 9.5, 9.75), {"all": UV_METAL})
    mb.box("tsuba", "tsuba_front", (7.15, 8.92, 5.85), (8.85, 9.52, 10.15), {"all": UV_METAL})
    mb.box("tsuba", "tsuba_rim_n", (7.25, 9.02, 5.65), (8.75, 9.42, 5.95), {"all": UV_ACCENT})
    mb.box("tsuba", "tsuba_rim_s", (7.25, 9.02, 10.05), (8.75, 9.42, 10.35), {"all": UV_ACCENT})
    mb.box("tsuba", "habaki_base", (7.48, 9.5, 6.92), (8.52, 10.75, 9.08), {"all": UV_ACCENT})
    mb.box("tsuba", "habaki_top", (7.56, 10.75, 7.05), (8.44, 11.15, 8.95), {"all": UV_METAL})

    # Blade (nagasa) — razor edge facing -Z (north), dark spine facing +Z (south)
    blade_uv = {
        "east": UV_BLADE,
        "west": UV_BLADE,
        "north": UV_BLADE_EDGE,
        "south": UV_BLADE_SPINE,
        "up": UV_BLADE_EDGE,
        "down": UV_BLADE_SPINE,
    }
    mb.box("blade", "blade_seg1", (7.72, 11.15, 7.05), (8.28, 15.8, 8.85), blade_uv)
    mb.box("blade", "blade_edge1", (7.86, 11.15, 6.62), (8.14, 15.8, 7.12), {"all": UV_BLADE_EDGE})
    mb.box("blade", "blade_spine1", (7.66, 11.15, 8.65), (8.34, 15.8, 9.05), {"all": UV_BLADE_SPINE})

    mb.box("blade", "blade_seg2", (7.74, 15.75, 7.18), (8.26, 20.1, 8.75), blade_uv)
    mb.box("blade", "blade_edge2", (7.88, 15.75, 6.72), (8.12, 20.1, 7.25), {"all": UV_BLADE_EDGE})
    mb.box("blade", "blade_spine2", (7.69, 15.75, 8.58), (8.31, 20.1, 8.96), {"all": UV_BLADE_SPINE})

    # Slightly swept kisaki (angled tanto tip)
    mb.box("blade", "blade_tip_base", (7.78, 20.0, 7.20), (8.22, 22.8, 8.70), blade_uv)
    mb.box("blade", "blade_tip_edge", (7.90, 20.0, 6.95), (8.10, 22.65, 7.36), {"all": UV_BLADE_EDGE})
    mb.box("blade", "blade_tip_mid", (7.83, 22.6, 7.55), (8.17, 24.4, 8.62), blade_uv)
    mb.box("blade", "blade_tip_point", (7.90, 24.25, 7.90), (8.10, 25.55, 8.58),
           {"all": UV_BLADE_EDGE}, rot={"origin": (8.0, 24.3, 8.55), "axis": "x", "angle": 0})

    # Glowing violet shadow-rune groove (both sides, emissive)
    mb.box("rune", "rune_channel_l", (7.66, 11.75, 7.80), (7.76, 19.3, 8.22), {"all": UV_RUNE}, light=15, shade=False)
    mb.box("rune", "rune_channel_r", (8.24, 11.75, 7.80), (8.34, 19.3, 8.22), {"all": UV_RUNE}, light=15, shade=False)
    mb.box("rune", "rune_gem_guard_l", (7.38, 9.85, 7.72), (7.52, 10.45, 8.28), {"all": UV_RUNE}, light=14, shade=False)
    mb.box("rune", "rune_gem_guard_r", (8.48, 9.85, 7.72), (8.62, 10.45, 8.28), {"all": UV_RUNE}, light=14, shade=False)
    mb.box("rune", "rune_gem_pommel", (7.78, 1.0, 7.75), (8.22, 1.45, 8.25), {"all": UV_RUNE}, light=12, shade=False)

    return mb


def export_item_json(mb: ModelBuilder, out_path: Path):
    data = {
        "credit": "SwampWanderer build_shadow_tanto_model.py",
        "texture_size": [TEX_SIZE, TEX_SIZE],
        "textures": {
            "0": "swampwanderer:item/shadow_tanto",
            "particle": "swampwanderer:item/shadow_tanto",
        },
        "elements": mb.elements,
        "display": DISPLAY_TRANSFORMS,
        "groups": [
            {"name": g["name"], "origin": g["origin"], "children": g["children"]}
            for g in mb.groups.values()
        ],
    }
    out_path.write_text(json.dumps(data, indent=2), encoding="utf-8")


def export_bbmodel(mb: ModelBuilder, tex_path: Path, out_path: Path):
    tex_b64 = base64.b64encode(tex_path.read_bytes()).decode("ascii")
    tex_uuid = str(uuid.uuid5(uuid.NAMESPACE_DNS, "swampwanderer.shadow_tanto.tex"))
    bb_elements = []
    elem_uuids = []
    for i, el in enumerate(mb.elements):
        eu = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.shadow_tanto.el.{i}"))
        elem_uuids.append(eu)
        faces = {}
        for fn, fd in el["faces"].items():
            # BBModel uses pixel UVs [0..64]
            uv_px = [c * 4.0 for c in fd["uv"]]
            faces[fn] = {"uv": uv_px, "texture": 0}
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
        if "rotation" in el:
            axis = el["rotation"]["axis"]
            ang = el["rotation"]["angle"]
            obj["rotation"] = [
                ang if axis == "x" else 0,
                ang if axis == "y" else 0,
                ang if axis == "z" else 0,
            ]
        bb_elements.append(obj)

    outliner = []
    for g in mb.groups.values():
        gu = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"swampwanderer.shadow_tanto.grp.{g['name']}"))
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
        "name": "shadow_tanto",
        "model_identifier": "shadow_tanto",
        "resolution": {"width": TEX_SIZE, "height": TEX_SIZE},
        "elements": bb_elements,
        "outliner": outliner,
        "textures": [{
            "path": str(tex_path),
            "name": "shadow_tanto.png",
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


def rotate_point(p, origin, axis, angle_deg):
    a = math.radians(angle_deg)
    c, s = math.cos(a), math.sin(a)
    x, y, z = p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    elif axis == "z":
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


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
        px = p[0] - center_x
        py = p[1] - center_y
        pz = p[2] - 8.0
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
                tx = clamp(int(u * tw), 0, tw - 1)
                ty = clamp(int(v * th), 0, th - 1)
                col = tpx[tx, ty]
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
        rot = el.get("rotation")
        lv = el.get("neoforge_data", {}).get("block_light", 0)
        for fn, idxs, nrm in fdefs:
            fd = el["faces"].get(fn)
            if not fd:
                continue
            pts = [corners[i] for i in idxs]
            nn = nrm
            if rot and rot["angle"] != 0:
                pts = [rotate_point(p, rot["origin"], rot["axis"], rot["angle"]) for p in pts]
                nn = rotate_point(nrm, (0, 0, 0), rot["axis"], rot["angle"])
            rx = nn[0] * cy + nn[2] * sy
            rz = -nn[0] * sy + nn[2] * cy
            ry = nn[1] * cp - rz * sp
            rz2 = nn[1] * sp + rz * cp
            if rz2 < -0.05:
                continue
            fx = rx * cr - ry * sr
            fy = rx * sr + ry * cr
            dot = max(0.0, fx * lx + fy * ly + rz2 * lz)
            if dark:
                shade = (0.78 + 0.35 * (lv / 15.0)) if lv > 0 else (0.14 + 0.14 * dot)
            elif lv > 0:
                shade = 0.96 + 0.12 * dot
            else:
                shade = 0.52 + 0.58 * dot
            ppts = [proj(p) for p in pts]
            u0, v0, u1, v1 = fd["uv"]
            uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            rtri(ppts[0], ppts[1], ppts[2], uvs[0], uvs[1], uvs[2], shade)
            rtri(ppts[0], ppts[2], ppts[3], uvs[0], uvs[2], uvs[3], shade)


def render_preview(mb, tex, emi, skin):
    w, h = 1120, 620
    canvas = Image.new("RGB", (w, h), (18, 20, 30))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([14, 42, 740, h - 14], outline=(76, 58, 118), width=2)
    draw.rectangle([756, 42, w - 14, 320], fill=(10, 10, 18), outline=(76, 58, 118), width=2)
    draw.rectangle([756, 336, w - 14, h - 14], outline=(76, 58, 118), width=2)
    draw.text((18, 14), "SHADOW TWIN TANTO (64x64) + SHADOW ASSASSIN SKIN", fill=(214, 182, 255))
    draw.text((28, 50), "3/4 Hero                          Side Blade                     Front", fill=(165, 152, 198))
    draw.text((768, 50), "NIGHT GLOW (Emissive Violet Rune)", fill=(214, 148, 255))
    draw.text((768, 346), "Atlas _e.png & Shadow Skin (64x64)", fill=(165, 152, 198))

    z = [-1e9] * (w * h)
    render_view(canvas, z, mb, tex, 190, 325, 8.0, 13.0, 18.0, -55, 12, -16, (16, 44, 380, h - 16))
    render_view(canvas, z, mb, tex, 465, 325, 8.0, 13.0, 18.0, -90, 0, 0, (380, 44, 600, h - 16))
    render_view(canvas, z, mb, tex, 665, 325, 8.0, 13.0, 18.0, 0, 0, 0, (600, 44, 738, h - 16))
    zn = [-1e9] * (w * h)
    render_view(canvas, zn, mb, tex, 935, 190, 8.0, 14.5, 15.0, -68, 10, -25, (758, 68, w - 16, 318), dark=True)

    sw_t = tex.resize((96, 96), Image.NEAREST)
    sw_e = emi.resize((96, 96), Image.NEAREST)
    sw_s = skin.resize((96, 96), Image.NEAREST)
    canvas.paste(sw_t, (772, 380), sw_t)
    ebg = Image.new("RGB", (96, 96), (10, 10, 16))
    ebg.paste(sw_e, (0, 0), sw_e)
    canvas.paste(ebg, (882, 380))
    canvas.paste(sw_s, (992, 380), sw_s)
    draw.text((786, 484), "shadow_tanto", fill=(180, 170, 205))
    draw.text((902, 484), "emissive _e", fill=(214, 148, 255))
    draw.text((998, 484), "entity skin", fill=(180, 170, 205))
    draw.text((772, 520), "Zero floating voxels | Bounds [-16,32] OK", fill=(140, 210, 150))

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
        assert im.size == (TEX_SIZE, TEX_SIZE) and im.mode == "RGBA", f"Bad image {p}: {im.size} {im.mode}"
    raw = model_path.read_bytes()
    assert not raw.startswith(b"\xef\xbb\xbf"), f"BOM in {model_path}"
    mj = json.loads(raw.decode("utf-8"))
    els = mj["elements"]
    assert len(els) >= 15
    for el in els:
        for c in el["from"] + el["to"]:
            assert -16.0 <= c <= 32.0, f"OOB {c} in {el['name']}"
        for i in range(3):
            assert el["from"][i] <= el["to"][i], f"Inverted box {el['name']}"
        if "rotation" in el:
            assert el["rotation"]["angle"] in ALLOWED_ANGLES
        for fn, fd in el["faces"].items():
            for uvc in fd["uv"]:
                assert 0.0 <= uvc <= 16.0, f"Bad UV in {el['name']}.{fn}: {fd['uv']}"
    # Connectedness check (zero floating voxels)
    visited = {0}
    stack = [0]
    while stack:
        cur = stack.pop()
        for j, other in enumerate(els):
            if j not in visited and _boxes_touch(els[cur], other):
                visited.add(j)
                stack.append(j)
    assert len(visited) == len(els), f"Floating elements detected: {len(els) - len(visited)} disconnected"

    bb_raw = bb_path.read_bytes()
    assert not bb_raw.startswith(b"\xef\xbb\xbf"), f"BOM in {bb_path}"
    bb = json.loads(bb_raw.decode("utf-8"))
    assert bb["meta"]["format_version"] == "5.0"
    assert len(bb["elements"]) == len(els)
    print(f"OK: {len(els)} connected elements, 0 floating voxels, valid UVs/JSON/BBModel 5.0")


def main():
    ITEM_TEX_DIR.mkdir(parents=True, exist_ok=True)
    ENTITY_TEX_DIR.mkdir(parents=True, exist_ok=True)
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    BBMODEL_DIR.mkdir(parents=True, exist_ok=True)

    tex, emi = generate_tanto_textures()
    skin = generate_shadow_assassin_skin()

    tex_path = ITEM_TEX_DIR / "shadow_tanto.png"
    emi_path = ITEM_TEX_DIR / "shadow_tanto_e.png"
    skin_path = ENTITY_TEX_DIR / "shadow_assassin.png"
    model_path = MODEL_DIR / "shadow_tanto.json"
    bb_path = BBMODEL_DIR / "shadow_tanto.bbmodel"

    tex.save(tex_path, "PNG")
    emi.save(emi_path, "PNG")
    skin.save(skin_path, "PNG")

    mb = build_tanto_model()
    export_item_json(mb, model_path)
    export_bbmodel(mb, tex_path, bb_path)

    self_check(tex_path, emi_path, skin_path, model_path, bb_path)
    render_preview(mb, tex, emi, skin)


if __name__ == "__main__":
    main()
