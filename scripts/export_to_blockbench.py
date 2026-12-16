import argparse
import base64
import json
import os
import struct
import sys
import uuid

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import EXIT_VERIFY_ERROR, ROOT, BuildLogger

log = BuildLogger("export_to_blockbench")


def det_uuid(seed: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, seed))


def png_size(data: bytes):
    return struct.unpack(">II", data[16:24])


def build_bbmodel(name: str, geo_path: str, tex_path: str, anim_path: str, out_path: str):
    geo_root = json.load(open(geo_path, "r", encoding="utf-8"))
    geo = geo_root["minecraft:geometry"][0]
    desc = geo["description"]
    tw = int(desc.get("texture_width", 64))
    th = int(desc.get("texture_height", 64))

    with open(tex_path, "rb") as tf:
        tex_bytes = tf.read()
    img_w, img_h = png_size(tex_bytes)
    tex_b64 = "data:image/png;base64," + base64.b64encode(tex_bytes).decode("ascii")
    tex_uuid = det_uuid(f"{name}:tex:0")

    elements = []
    groups = []
    outliner_nodes = {}
    children_map = {}

    for bone in geo["bones"]:
        bname = bone["name"]
        buuid = det_uuid(f"{name}:bone:{bname}")
        pivot = bone.get("pivot", [0, 0, 0])
        rot = bone.get("rotation", [0, 0, 0])

        groups.append({
            "name": bname,
            "uuid": buuid,
            "origin": [-pivot[0], pivot[1], pivot[2]],
            "rotation": [-rot[0], -rot[1], rot[2]],
            "export": True,
            "locked": False,
            "visibility": True,
            "isOpen": False,
        })

        node_children = []
        for idx, cube in enumerate(bone.get("cubes", [])):
            cuuid = det_uuid(f"{name}:cube:{bname}:{idx}")
            ox, oy, oz = cube["origin"]
            sx, sy, sz = cube["size"]
            cpivot = cube.get("pivot", [0, 0, 0])
            crot = cube.get("rotation", [0, 0, 0])
            inflate = cube.get("inflate", 0)

            faces = {}
            uv_map = cube.get("uv", {})
            for face_name in ("north", "east", "south", "west", "up", "down"):
                if isinstance(uv_map, dict) and face_name in uv_map:
                    fd = uv_map[face_name]
                    u, v = fd["uv"]
                    su, sv = fd["uv_size"]
                    faces[face_name] = {
                        "uv": [u, v, u + su, v + sv],
                        "texture": 0,
                    }
                else:
                    faces[face_name] = {"uv": [0, 0, 0, 0], "texture": 0}

            el = {
                "name": f"{bname}_cube_{idx}",
                "box_uv": False,
                "rescale": False,
                "locked": False,
                "from": [-ox - sx, oy, oz],
                "to": [-ox, oy + sy, oz + sz],
                "autouv": 0,
                "color": 0,
                "origin": [-cpivot[0], cpivot[1], cpivot[2]],
                "faces": faces,
                "type": "cube",
                "uuid": cuuid,
            }
            if any(v != 0 for v in crot):
                el["rotation"] = [-crot[0], -crot[1], crot[2]]
            if inflate:
                el["inflate"] = inflate
            elements.append(el)
            node_children.append(cuuid)

        outliner_nodes[buuid] = {
            "uuid": buuid,
            "isOpen": False,
            "children": node_children,
        }
        parent_name = bone.get("parent")
        children_map.setdefault(parent_name, []).append(buuid)

    # Wire parent-child bone hierarchy
    bone_uuid_by_name = {g["name"]: g["uuid"] for g in groups}
    for parent_name, child_uuids in children_map.items():
        if parent_name and parent_name in bone_uuid_by_name:
            puuid = bone_uuid_by_name[parent_name]
            outliner_nodes[puuid]["children"].extend(
                outliner_nodes[cu] for cu in child_uuids
            )

    root_outliner = [
        outliner_nodes[cu] for cu in children_map.get(None, [])
    ]

    # Convert animations
    anim_json = json.load(open(anim_path, "r", encoding="utf-8"))
    bb_animations = []
    for aname, adata in anim_json.get("animations", {}).items():
        loop_val = adata.get("loop")
        if loop_val is True:
            bb_loop = "loop"
        elif loop_val == "hold_on_last_frame":
            bb_loop = "hold"
        else:
            bb_loop = "once"

        animators = {}
        for bname, channels in adata.get("bones", {}).items():
            if bname not in bone_uuid_by_name:
                continue
            buuid = bone_uuid_by_name[bname]
            keyframes = []
            for ch_name in ("position", "rotation", "scale"):
                ch_data = channels.get(ch_name)
                if not isinstance(ch_data, dict):
                    continue
                for t_str, kf_val in sorted(ch_data.items(), key=lambda kv: float(kv[0])):
                    t_num = float(t_str)
                    if isinstance(kf_val, dict):
                        vec = kf_val.get("vector", [0, 0, 0])
                        easing = kf_val.get("easing", "linear")
                    elif isinstance(kf_val, list):
                        vec = kf_val
                        easing = "linear"
                    else:
                        continue

                    x, y, z = vec[0], vec[1], vec[2]
                    if ch_name == "rotation":
                        bx, by, bz = -x, -y, z
                    elif ch_name == "position":
                        bx, by, bz = -x, y, z
                    else:
                        bx, by, bz = x, y, z

                    interp = "catmullrom" if easing == "easeInOutSine" else "linear"
                    kf_obj = {
                        "channel": ch_name,
                        "data_points": [{"x": str(bx), "y": str(by), "z": str(bz)}],
                        "uuid": det_uuid(f"{name}:kf:{aname}:{bname}:{ch_name}:{t_str}"),
                        "time": t_num,
                        "color": -1,
                        "interpolation": interp,
                    }
                    if ch_name == "scale":
                        kf_obj["uniform"] = (bx == by == bz)
                    keyframes.append(kf_obj)

            animators[buuid] = {
                "name": bname,
                "type": "bone",
                "rotation_global": False,
                "quaternion_interpolation": False,
                "keyframes": keyframes,
            }

        bb_animations.append({
            "uuid": det_uuid(f"{name}:anim:{aname}"),
            "name": aname,
            "loop": bb_loop,
            "override": False,
            "length": float(adata.get("animation_length", 1.0)),
            "snapping": 24,
            "selected": False,
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": animators,
        })

    bbmodel = {
        "meta": {
            "format_version": "5.0",
            "model_format": "free",
            "box_uv": False,
        },
        "name": name,
        "model_identifier": desc.get("identifier", f"geometry.{name}").replace("geometry.", ""),
        "visible_box": [
            desc.get("visible_bounds_width", 3),
            desc.get("visible_bounds_height", 3),
            0,
        ],
        "resolution": {"width": tw, "height": th},
        "elements": elements,
        "groups": groups,
        "outliner": root_outliner,
        "textures": [
            {
                "path": tex_path,
                "name": os.path.basename(tex_path),
                "folder": "",
                "namespace": "",
                "id": "0",
                "group": "",
                "width": img_w,
                "height": img_h,
                "uv_width": tw,
                "uv_height": th,
                "particle": False,
                "use_as_default": True,
                "layers_enabled": False,
                "sync_to_project": "",
                "render_mode": "default",
                "render_sides": "double" if name in ("queen_bee", "lich_black_katana") else "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "internal": True,
                "saved": True,
                "uuid": tex_uuid,
                "source": tex_b64,
            }
        ],
        "animations": bb_animations,
    }

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(bbmodel, f, separators=(",", ":"))
    log.info(f"Exported {out_path}: {len(groups)} bones, {len(elements)} cubes, {len(bb_animations)} animations ({tw}x{th})")


def main():
    parser = argparse.ArgumentParser(
        description="Convert GeckoLib 128x128 .geo.json + .png + .animation.json assets into Blockbench 5.0 .bbmodel files."
    )
    parser.add_argument(
        "--model",
        choices=(
            "all",
            "forgotten_swamp_wanderer",
            "explosive_bud",
            "queen_bee",
            "lich_black_katana",
            "lich_walker_revolver",
        ),
        default="all",
        help="Export a single entity/item model or all models (default: all)",
    )
    args = parser.parse_args()

    res = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")
    bb_dir = os.path.join(ROOT, "bbmodels")
    specs = [
        (
            "forgotten_swamp_wanderer",
            os.path.join(res, "geo", "entity", "forgotten_swamp_wanderer.geo.json"),
            os.path.join(res, "textures", "entity", "forgotten_swamp_wanderer.png"),
            os.path.join(res, "animations", "entity", "forgotten_swamp_wanderer.animation.json"),
            os.path.join(bb_dir, "forgotten_swamp_wanderer_all_anims.bbmodel"),
        ),
        (
            "explosive_bud",
            os.path.join(res, "geo", "entity", "explosive_bud.geo.json"),
            os.path.join(res, "textures", "entity", "explosive_bud.png"),
            os.path.join(res, "animations", "entity", "explosive_bud.animation.json"),
            os.path.join(bb_dir, "explosive_bud_all_anims.bbmodel"),
        ),
        (
            "queen_bee",
            os.path.join(res, "geo", "entity", "queen_bee.geo.json"),
            os.path.join(res, "textures", "entity", "queen_bee.png"),
            os.path.join(res, "animations", "entity", "queen_bee.animation.json"),
            os.path.join(bb_dir, "queen_bee_all_anims.bbmodel"),
        ),
        (
            "lich_black_katana",
            os.path.join(res, "geo", "item", "lich_black_katana.geo.json"),
            os.path.join(res, "textures", "item", "lich_black_katana.png"),
            os.path.join(res, "animations", "item", "lich_black_katana.animation.json"),
            os.path.join(bb_dir, "lich_black_katana.bbmodel"),
        ),
        (
            "lich_walker_revolver",
            os.path.join(res, "geo", "item", "lich_walker_revolver.geo.json"),
            os.path.join(res, "textures", "item", "lich_walker_revolver.png"),
            os.path.join(res, "animations", "item", "lich_walker_revolver.animation.json"),
            os.path.join(bb_dir, "lich_walker_revolver.bbmodel"),
        ),
    ]
    try:
        for mname, geo_p, tex_p, anim_p, out_p in specs:
            if args.model not in ("all", mname):
                continue
            if not os.path.exists(geo_p):
                if args.model == mname:
                    log.fail(f"Missing geometry file: {geo_p}", EXIT_VERIFY_ERROR)
                continue
            build_bbmodel(name=mname, geo_path=geo_p, tex_path=tex_p, anim_path=anim_p, out_path=out_p)
    except SystemExit:
        raise
    except Exception as ex:
        log.fail(f"Blockbench .bbmodel export failed: {ex}", EXIT_VERIFY_ERROR)


if __name__ == "__main__":
    main()
