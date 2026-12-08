import json
import math
import os
import uuid
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CFG = json.load(open(os.path.join(ROOT, "scripts", "project_config.json"), encoding="utf-8"))
BB_PATH = os.path.join(ROOT, "bbmodels", "twin_fangs_player_mannequin.bbmodel")


def det_uuid(seed: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, seed))


def make_kf(anim_name: str, joint_name: str, channel: str, time: float, vec, interp="catmullrom"):
    return {
        "channel": channel,
        "data_points": [{"x": str(round(vec[0], 3)), "y": str(round(vec[1], 3)), "z": str(round(vec[2], 3))}],
        "uuid": det_uuid(f"{anim_name}:{joint_name}:{channel}:{time}"),
        "time": round(time, 4),
        "color": -1,
        "interpolation": interp,
    }


def build_anim(name: str, length: float, loop: str, joint_tracks: dict, animators_meta: dict):
    """
    joint_tracks: {joint_name: [(time, pos_or_None, rot_or_None), ...]}
    """
    animators = {}
    for jname, j_uuid in animators_meta.items():
        kfs = []
        for t, pos, rot in joint_tracks.get(jname, []):
            if pos is not None:
                kfs.append(make_kf(name, jname, "position", t, pos))
            if rot is not None:
                kfs.append(make_kf(name, jname, "rotation", t, rot))
        if not kfs:
            kfs.append(make_kf(name, jname, "rotation", 0.0, (0, 0, 0)))
            kfs.append(make_kf(name, jname, "rotation", length, (0, 0, 0)))
        animators[j_uuid] = {
            "name": jname,
            "type": "bone",
            "rotation_global": False,
            "quaternion_interpolation": False,
            "keyframes": kfs,
        }
    return {
        "uuid": det_uuid(f"anim:{name}"),
        "name": name,
        "loop": loop,
        "override": False,
        "length": length,
        "snapping": 24,
        "selected": False,
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": animators,
    }


# Note on Blockbench mannequin axes (+X left, +Y up, +Z forward):
# - Torso/Chest/Head/Root: +rx leans FORWARD, -rx leans BACKWARD; +ry turns LEFT, -ry turns RIGHT
# - Arm_R/Arm_L / Hand_R/Hand_L (hang down -Y): -rx swings FORWARD/UP, +rx swings BACKWARD
#   - Arm_R (-X side): -rz swings OUTWARD (right), +rz swings INWARD (across chest)
#   - Arm_L (+X side): +rz swings OUTWARD (left),  -rz swings INWARD (across chest)
# - Thigh_R/L: -rx swings leg FORWARD, +rx swings leg BACKWARD
# - Leg_R/L (knee): +rx bends knee BACKWARD (natural knee bend)
# - Tool_R/L: at (0,0,0) blade is perpendicular to forearm; +rx tilts blade tip DOWN/FORWARD, -rx tilts UP

def get_animations_spec():
    specs = []

    # 1. twin_fangs_idle (2.4s, loop) — low predator ready stance, blades angled forward-outward
    specs.append(("twin_fangs_idle", 2.4, "loop", {
        "Root": [(0.0, (0, -0.75, 0), (3, 0, 0)), (0.6, (0, -1.05, 0), (4, 0, 0)), (1.2, (0, -0.75, 0), (3, 0, 0)), (1.8, (0, -1.05, 0), (4, 0, 0)), (2.4, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (9, 0, 0)), (0.6, None, (11, -2, 1)), (1.2, None, (9, 0, 0)), (1.8, None, (11, 2, -1)), (2.4, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.6, None, (5, -2, 0)), (1.2, None, (4, 0, 0)), (1.8, None, (5, 2, 0)), (2.4, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.6, None, (-12, 2, 0)), (1.2, None, (-10, 0, 0)), (1.8, None, (-12, -2, 0)), (2.4, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (1.2, None, (0, 0, -5)), (2.4, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (1.2, None, (0, 0, 5)), (2.4, None, (0, 0, 4))],
        "Arm_R": [(0.0, None, (-22, -8, -14)), (0.6, None, (-18, -8, -16)), (1.2, None, (-22, -8, -14)), (1.8, None, (-26, -8, -12)), (2.4, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.6, None, (-42, 0, 6)), (1.2, None, (-38, 0, 6)), (1.8, None, (-35, 0, 6)), (2.4, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (1.2, None, (30, 0, 0)), (2.4, None, (28, 0, 0))],
        "Arm_L": [(0.0, None, (-22, 8, 14)), (0.6, None, (-26, 8, 12)), (1.2, None, (-22, 8, 14)), (1.8, None, (-18, 8, 16)), (2.4, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.6, None, (-35, 0, -6)), (1.2, None, (-38, 0, -6)), (1.8, None, (-42, 0, -6)), (2.4, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (1.2, None, (30, 0, 0)), (2.4, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-20, -4, -6)), (1.2, None, (-24, -4, -6)), (2.4, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (32, 0, 0)), (1.2, None, (36, 0, 0)), (2.4, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-20, 4, 6)), (1.2, None, (-24, 4, 6)), (2.4, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (32, 0, 0)), (1.2, None, (36, 0, 0)), (2.4, None, (32, 0, 0))],
    }))

    # 2. twin_fangs_walk (1.0s, loop) — predatory forward walk
    specs.append(("twin_fangs_walk", 1.0, "loop", {
        "Root": [(0.0, (0, -0.5, 0), (4, 0, 0)), (0.25, (0, -0.2, 0), (4, 0, 0)), (0.5, (0, -0.5, 0), (4, 0, 0)), (0.75, (0, -0.2, 0), (4, 0, 0)), (1.0, (0, -0.5, 0), (4, 0, 0))],
        "Torso": [(0.0, None, (10, 4, 0)), (0.25, None, (11, 0, 0)), (0.5, None, (10, -4, 0)), (0.75, None, (11, 0, 0)), (1.0, None, (10, 4, 0))],
        "Chest": [(0.0, None, (4, 3, 0)), (0.5, None, (4, -3, 0)), (1.0, None, (4, 3, 0))],
        "Head": [(0.0, None, (-12, -3, 0)), (0.5, None, (-12, 3, 0)), (1.0, None, (-12, -3, 0))],
        "Shoulder_R": [(0.0, None, (0, 4, -5)), (0.5, None, (0, -4, -5)), (1.0, None, (0, 4, -5))],
        "Shoulder_L": [(0.0, None, (0, 4, 5)), (0.5, None, (0, -4, 5)), (1.0, None, (0, 4, 5))],
        "Arm_R": [(0.0, None, (-10, 0, -14)), (0.5, None, (-28, 0, -14)), (1.0, None, (-10, 0, -14))],
        "Hand_R": [(0.0, None, (-32, 0, 4)), (0.5, None, (-42, 0, 4)), (1.0, None, (-32, 0, 4))],
        "Tool_R": [(0.0, None, (26, 0, 0)), (1.0, None, (26, 0, 0))],
        "Arm_L": [(0.0, None, (-28, 0, 14)), (0.5, None, (-10, 0, 14)), (1.0, None, (-28, 0, 14))],
        "Hand_L": [(0.0, None, (-42, 0, -4)), (0.5, None, (-32, 0, -4)), (1.0, None, (-42, 0, -4))],
        "Tool_L": [(0.0, None, (26, 0, 0)), (1.0, None, (26, 0, 0))],
        "Thigh_R": [(0.0, None, (-32, 0, -4)), (0.25, None, (0, 0, -4)), (0.5, None, (24, 0, -4)), (0.75, None, (-10, 0, -4)), (1.0, None, (-32, 0, -4))],
        "Leg_R": [(0.0, None, (12, 0, 0)), (0.25, None, (16, 0, 0)), (0.5, None, (28, 0, 0)), (0.75, None, (42, 0, 0)), (1.0, None, (12, 0, 0))],
        "Thigh_L": [(0.0, None, (24, 0, 4)), (0.25, None, (-10, 0, 4)), (0.5, None, (-32, 0, 4)), (0.75, None, (0, 0, 4)), (1.0, None, (24, 0, 4))],
        "Leg_L": [(0.0, None, (28, 0, 0)), (0.25, None, (42, 0, 0)), (0.5, None, (12, 0, 0)), (0.75, None, (16, 0, 0)), (1.0, None, (28, 0, 0))],
    }))

    # 3. twin_fangs_run (0.68s, loop) — aggressive forward sprint, blades swept back-outward
    specs.append(("twin_fangs_run", 0.68, "loop", {
        "Root": [(0.0, (0, -1.1, 0), (8, -4, 2)), (0.17, (0, -0.3, 0), (6, 0, 0)), (0.34, (0, -1.1, 0), (8, 4, -2)), (0.51, (0, -0.3, 0), (6, 0, 0)), (0.68, (0, -1.1, 0), (8, -4, 2))],
        "Torso": [(0.0, None, (16, 6, -2)), (0.17, None, (14, 0, 0)), (0.34, None, (16, -6, 2)), (0.51, None, (14, 0, 0)), (0.68, None, (16, 6, -2))],
        "Chest": [(0.0, None, (6, 4, 0)), (0.34, None, (6, -4, 0)), (0.68, None, (6, 4, 0))],
        "Head": [(0.0, None, (-20, -4, 0)), (0.34, None, (-20, 4, 0)), (0.68, None, (-20, -4, 0))],
        "Shoulder_R": [(0.0, None, (6, -6, -8)), (0.34, None, (6, 4, -8)), (0.68, None, (6, -6, -8))],
        "Shoulder_L": [(0.0, None, (6, -4, 8)), (0.34, None, (6, 6, 8)), (0.68, None, (6, -4, 8))],
        "Arm_R": [(0.0, None, (38, 8, -18)), (0.34, None, (28, 8, -16)), (0.68, None, (38, 8, -18))],
        "Hand_R": [(0.0, None, (-22, 0, 0)), (0.34, None, (-28, 0, 0)), (0.68, None, (-22, 0, 0))],
        "Tool_R": [(0.0, None, (72, 0, 0)), (0.68, None, (72, 0, 0))],
        "Arm_L": [(0.0, None, (28, -8, 16)), (0.34, None, (38, -8, 18)), (0.68, None, (28, -8, 16))],
        "Hand_L": [(0.0, None, (-28, 0, 0)), (0.34, None, (-22, 0, 0)), (0.68, None, (-28, 0, 0))],
        "Tool_L": [(0.0, None, (72, 0, 0)), (0.68, None, (72, 0, 0))],
        "Thigh_R": [(0.0, None, (28, 0, -5)), (0.17, None, (-24, 0, -5)), (0.34, None, (-54, 0, -5)), (0.51, None, (-8, 0, -5)), (0.68, None, (28, 0, -5))],
        "Leg_R": [(0.0, None, (46, 0, 0)), (0.17, None, (58, 0, 0)), (0.34, None, (16, 0, 0)), (0.51, None, (26, 0, 0)), (0.68, None, (46, 0, 0))],
        "Thigh_L": [(0.0, None, (-54, 0, 5)), (0.17, None, (-8, 0, 5)), (0.34, None, (28, 0, 5)), (0.51, None, (-24, 0, 5)), (0.68, None, (-54, 0, 5))],
        "Leg_L": [(0.0, None, (16, 0, 0)), (0.17, None, (26, 0, 0)), (0.34, None, (46, 0, 0)), (0.51, None, (58, 0, 0)), (0.68, None, (16, 0, 0))],
    }))

    # 4. twin_fangs_auto1 (0.70s, once) — Right wide diagonal slash + forward left-foot lunge
    specs.append(("twin_fangs_auto1", 0.70, "once", {
        "Root": [(0.0, (0, -0.75, 0), (3, 0, 0)), (0.10, (0, -0.9, -0.2), (2, -14, 0)), (0.22, (0, -0.85, 0.9), (7, 20, 0)), (0.34, (0, -0.8, 0.6), (5, 14, 0)), (0.70, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (9, 0, 0)), (0.10, None, (6, -20, 4)), (0.22, None, (16, 26, -6)), (0.34, None, (13, 18, -4)), (0.70, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.10, None, (2, -16, 4)), (0.22, None, (9, 20, -4)), (0.34, None, (6, 12, -2)), (0.70, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.10, None, (-6, 22, 0)), (0.22, None, (-14, -28, 0)), (0.70, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (0.10, None, (-8, 12, -12)), (0.22, None, (6, -14, 4)), (0.70, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (0.10, None, (0, -6, 8)), (0.22, None, (6, 10, 10)), (0.70, None, (0, 0, 4))],
        # Arm_R winds high-right-up (-112, -18, -42) -> slashes across chest to front-low-left (-36, 38, 34)
        "Arm_R": [(0.0, None, (-22, -8, -14)), (0.10, None, (-112, -18, -42)), (0.22, None, (-36, 38, 34)), (0.34, None, (-30, 30, 24)), (0.70, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.10, None, (-54, 0, 0)), (0.22, None, (-14, 0, 12)), (0.34, None, (-20, 0, 10)), (0.70, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (0.10, None, (12, 0, -14)), (0.22, None, (42, -14, 24)), (0.34, None, (36, -10, 16)), (0.70, None, (28, 0, 0))],
        # Offhand balances backward during right slash
        "Arm_L": [(0.0, None, (-22, 8, 14)), (0.10, None, (-34, 12, 20)), (0.22, None, (18, -12, 26)), (0.34, None, (10, -8, 20)), (0.70, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.22, None, (-24, 0, -6)), (0.70, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (0.22, None, (48, 0, 0)), (0.70, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-20, -4, -6)), (0.10, None, (-26, -6, -6)), (0.22, None, (18, 6, -6)), (0.34, None, (10, 4, -6)), (0.70, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (32, 0, 0)), (0.22, None, (24, 0, 0)), (0.70, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-20, 4, 6)), (0.10, None, (-12, 4, 6)), (0.22, None, (-42, 8, 8)), (0.34, None, (-34, 6, 6)), (0.70, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (32, 0, 0)), (0.22, None, (44, 0, 0)), (0.70, None, (32, 0, 0))],
    }))

    # 5. twin_fangs_auto2 (0.70s, once) — Left wide diagonal counter-slash + forward right-foot step
    specs.append(("twin_fangs_auto2", 0.70, "once", {
        "Root": [(0.0, (0, -0.75, 0), (3, 0, 0)), (0.10, (0, -0.9, -0.2), (2, 14, 0)), (0.22, (0, -0.85, 0.9), (7, -20, 0)), (0.34, (0, -0.8, 0.6), (5, -14, 0)), (0.70, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (9, 0, 0)), (0.10, None, (6, 20, -4)), (0.22, None, (16, -26, 6)), (0.34, None, (13, -18, 4)), (0.70, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.10, None, (2, 16, -4)), (0.22, None, (9, -20, 4)), (0.34, None, (6, -12, 2)), (0.70, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.10, None, (-6, -22, 0)), (0.22, None, (-14, 28, 0)), (0.70, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (0.10, None, (0, 6, -8)), (0.22, None, (6, -10, -10)), (0.70, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (0.10, None, (-8, -12, 12)), (0.22, None, (6, 14, -4)), (0.70, None, (0, 0, 4))],
        "Arm_R": [(0.0, None, (-22, -8, -14)), (0.10, None, (-34, -12, -20)), (0.22, None, (18, 12, -26)), (0.34, None, (10, 8, -20)), (0.70, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.22, None, (-24, 0, 6)), (0.70, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (0.22, None, (48, 0, 0)), (0.70, None, (28, 0, 0))],
        # Arm_L winds high-left-up (-112, 18, 42) -> slashes across chest to front-low-right (-36, -38, -34)
        "Arm_L": [(0.0, None, (-22, 8, 14)), (0.10, None, (-112, 18, 42)), (0.22, None, (-36, -38, -34)), (0.34, None, (-30, -30, -24)), (0.70, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.10, None, (-54, 0, 0)), (0.22, None, (-14, 0, -12)), (0.34, None, (-20, 0, -10)), (0.70, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (0.10, None, (12, 0, 14)), (0.22, None, (42, 14, -24)), (0.34, None, (36, 10, -16)), (0.70, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-20, -4, -6)), (0.10, None, (-12, -4, -6)), (0.22, None, (-42, -8, -8)), (0.34, None, (-34, -6, -6)), (0.70, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (32, 0, 0)), (0.22, None, (44, 0, 0)), (0.70, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-20, 4, 6)), (0.10, None, (-26, 6, 6)), (0.22, None, (18, -6, 6)), (0.34, None, (10, -4, 6)), (0.70, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (32, 0, 0)), (0.22, None, (24, 0, 0)), (0.70, None, (32, 0, 0))],
    }))

    # 6. twin_fangs_auto3 (0.78s, once) — Dual X-cross slash + decisive forward step
    specs.append(("twin_fangs_auto3", 0.78, "once", {
        "Root": [(0.0, (0, -0.75, 0), (3, 0, 0)), (0.12, (0, -1.0, -0.3), (8, 0, 0)), (0.26, (0, -0.7, 1.1), (4, 0, 0)), (0.40, (0, -0.75, 0.8), (4, 0, 0)), (0.78, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (9, 0, 0)), (0.12, None, (16, 0, 0)), (0.26, None, (2, 0, 0)), (0.40, None, (5, 0, 0)), (0.78, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.12, None, (8, 0, 0)), (0.26, None, (-6, 0, 0)), (0.78, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.12, None, (-18, 0, 0)), (0.26, None, (0, 0, 0)), (0.78, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (0.12, None, (4, -10, 4)), (0.26, None, (-6, 14, -14)), (0.78, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (0.12, None, (4, 10, -4)), (0.26, None, (-6, -14, 14)), (0.78, None, (0, 0, 4))],
        # Arms cross in front (-68, 22, +28) then whip wide forward-outward (-34, 24, -68)
        "Arm_R": [(0.0, None, (-22, -8, -14)), (0.12, None, (-68, 22, 26)), (0.26, None, (-34, 24, -68)), (0.40, None, (-30, 16, -50)), (0.78, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.12, None, (-48, 0, 10)), (0.26, None, (-14, 0, -8)), (0.40, None, (-20, 0, -6)), (0.78, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (0.12, None, (22, 18, 12)), (0.26, None, (36, 18, -14)), (0.78, None, (28, 0, 0))],
        "Arm_L": [(0.0, None, (-22, 8, 14)), (0.12, None, (-68, -22, -26)), (0.26, None, (-34, -24, 68)), (0.40, None, (-30, -16, 50)), (0.78, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.12, None, (-48, 0, -10)), (0.26, None, (-14, 0, 8)), (0.40, None, (-20, 0, 6)), (0.78, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (0.12, None, (22, -18, -12)), (0.26, None, (36, -18, 14)), (0.78, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-20, -4, -6)), (0.12, None, (-28, -4, -8)), (0.26, None, (14, -6, -8)), (0.78, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (32, 0, 0)), (0.12, None, (44, 0, 0)), (0.26, None, (26, 0, 0)), (0.78, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-20, 4, 6)), (0.12, None, (-20, 4, 6)), (0.26, None, (-42, 6, 10)), (0.78, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (32, 0, 0)), (0.12, None, (40, 0, 0)), (0.26, None, (48, 0, 0)), (0.78, None, (32, 0, 0))],
    }))

    # 7. twin_fangs_auto4 (0.90s, once) — Dual Overhead Slam Finisher + forward lunge step
    specs.append(("twin_fangs_auto4", 0.90, "once", {
        "Root": [(0.0, (0, -0.75, 0), (3, 0, 0)), (0.16, (0, -0.4, -0.4), (-4, 0, 0)), (0.32, (0, -1.25, 1.4), (10, 0, 0)), (0.50, (0, -1.1, 1.0), (8, 0, 0)), (0.90, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (9, 0, 0)), (0.16, None, (-10, 0, 0)), (0.32, None, (22, 0, 0)), (0.50, None, (18, 0, 0)), (0.90, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.16, None, (-8, 0, 0)), (0.32, None, (10, 0, 0)), (0.90, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.16, None, (8, 0, 0)), (0.32, None, (-22, 0, 0)), (0.90, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (0.16, None, (-14, 0, -10)), (0.32, None, (10, 0, -4)), (0.90, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (0.16, None, (-14, 0, 10)), (0.32, None, (10, 0, 4)), (0.90, None, (0, 0, 4))],
        # Raise both arms high overhead (-142) -> smash forward-down (-18)
        "Arm_R": [(0.0, None, (-22, -8, -14)), (0.16, None, (-142, 6, -18)), (0.32, None, (-18, -6, -10)), (0.50, None, (-22, -6, -12)), (0.90, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.16, None, (-28, 0, 0)), (0.32, None, (-10, 0, 4)), (0.90, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (0.16, None, (8, 0, 0)), (0.32, None, (42, 0, 0)), (0.90, None, (28, 0, 0))],
        "Arm_L": [(0.0, None, (-22, 8, 14)), (0.16, None, (-142, -6, 18)), (0.32, None, (-18, 6, 10)), (0.50, None, (-22, 6, 12)), (0.90, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.16, None, (-28, 0, 0)), (0.32, None, (-10, 0, -4)), (0.90, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (0.16, None, (8, 0, 0)), (0.32, None, (42, 0, 0)), (0.90, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-20, -4, -6)), (0.16, None, (-10, -4, -6)), (0.32, None, (-48, -4, -8)), (0.90, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (32, 0, 0)), (0.16, None, (16, 0, 0)), (0.32, None, (54, 0, 0)), (0.90, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-20, 4, 6)), (0.16, None, (-10, 4, 6)), (0.32, None, (18, 4, 8)), (0.90, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (32, 0, 0)), (0.16, None, (16, 0, 0)), (0.32, None, (36, 0, 0)), (0.90, None, (32, 0, 0))],
    }))

    # 8. twin_fangs_dash (0.75s, once) — Forward sprint lunge + wide dual thrust
    specs.append(("twin_fangs_dash", 0.75, "once", {
        "Root": [(0.0, (0, -0.9, 0), (7, 0, 0)), (0.10, (0, -1.1, 0.3), (10, 0, 0)), (0.26, (0, -0.85, 1.5), (8, 0, 0)), (0.42, (0, -0.85, 1.0), (6, 0, 0)), (0.75, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (14, 0, 0)), (0.10, None, (20, 0, 0)), (0.26, None, (10, 0, 0)), (0.75, None, (9, 0, 0))],
        "Chest": [(0.0, None, (5, 0, 0)), (0.10, None, (8, 0, 0)), (0.26, None, (2, 0, 0)), (0.75, None, (4, 0, 0))],
        "Head": [(0.0, None, (-16, 0, 0)), (0.10, None, (-24, 0, 0)), (0.26, None, (-10, 0, 0)), (0.75, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -6)), (0.10, None, (6, 0, -10)), (0.26, None, (-4, 10, -12)), (0.75, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 6)), (0.10, None, (6, 0, 10)), (0.26, None, (-4, -10, 12)), (0.75, None, (0, 0, 4))],
        # Sweep from back-wide (+32, 0, -34) forward to twin crossed thrust (-72, 26, 20)
        "Arm_R": [(0.0, None, (24, 0, -24)), (0.10, None, (36, 0, -36)), (0.26, None, (-72, 26, 20)), (0.42, None, (-58, 18, 12)), (0.75, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-20, 0, 0)), (0.10, None, (-26, 0, 0)), (0.26, None, (-12, 0, 8)), (0.75, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (56, 0, 0)), (0.10, None, (64, 0, 0)), (0.26, None, (42, 14, -8)), (0.75, None, (28, 0, 0))],
        "Arm_L": [(0.0, None, (24, 0, 24)), (0.10, None, (36, 0, 36)), (0.26, None, (-72, -26, -20)), (0.42, None, (-58, -18, -12)), (0.75, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-20, 0, 0)), (0.10, None, (-26, 0, 0)), (0.26, None, (-12, 0, -8)), (0.75, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (56, 0, 0)), (0.10, None, (64, 0, 0)), (0.26, None, (42, -14, 8)), (0.75, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (22, 0, -5)), (0.10, None, (34, 0, -6)), (0.26, None, (-44, 0, -6)), (0.75, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (36, 0, 0)), (0.10, None, (44, 0, 0)), (0.26, None, (24, 0, 0)), (0.75, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-36, 0, 5)), (0.10, None, (-46, 0, 6)), (0.26, None, (24, 0, 6)), (0.75, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (28, 0, 0)), (0.26, None, (46, 0, 0)), (0.75, None, (32, 0, 0))],
    }))

    # 9. twin_fangs_airslash (0.70s, once) — Overhead jump arc slash with both blades
    specs.append(("twin_fangs_airslash", 0.70, "once", {
        "Root": [(0.0, (0, -0.5, 0), (2, 0, 0)), (0.12, (0, -0.2, 0), (-8, 0, 0)), (0.26, (0, -0.9, 0.7), (14, 0, 0)), (0.40, (0, -0.8, 0.4), (10, 0, 0)), (0.70, (0, -0.75, 0), (3, 0, 0))],
        "Torso": [(0.0, None, (8, 0, 0)), (0.12, None, (-12, 0, 0)), (0.26, None, (22, 0, 0)), (0.40, None, (16, 0, 0)), (0.70, None, (9, 0, 0))],
        "Chest": [(0.0, None, (4, 0, 0)), (0.12, None, (-8, 0, 0)), (0.26, None, (10, 0, 0)), (0.70, None, (4, 0, 0))],
        "Head": [(0.0, None, (-10, 0, 0)), (0.12, None, (8, 0, 0)), (0.26, None, (-22, 0, 0)), (0.70, None, (-10, 0, 0))],
        "Shoulder_R": [(0.0, None, (0, 0, -4)), (0.12, None, (-12, 0, -10)), (0.26, None, (10, 0, -6)), (0.70, None, (0, 0, -4))],
        "Shoulder_L": [(0.0, None, (0, 0, 4)), (0.12, None, (-12, 0, 10)), (0.26, None, (10, 0, 6)), (0.70, None, (0, 0, 4))],
        "Arm_R": [(0.0, None, (-24, -8, -14)), (0.12, None, (-136, 0, -22)), (0.26, None, (-14, 12, -8)), (0.40, None, (-20, 8, -10)), (0.70, None, (-22, -8, -14))],
        "Hand_R": [(0.0, None, (-38, 0, 6)), (0.12, None, (-30, 0, 0)), (0.26, None, (-12, 0, 6)), (0.70, None, (-38, 0, 6))],
        "Tool_R": [(0.0, None, (28, 0, 0)), (0.12, None, (10, 0, 0)), (0.26, None, (38, 0, 0)), (0.70, None, (28, 0, 0))],
        "Arm_L": [(0.0, None, (-24, 8, 14)), (0.12, None, (-136, 0, 22)), (0.26, None, (-14, -12, 8)), (0.40, None, (-20, -8, 10)), (0.70, None, (-22, 8, 14))],
        "Hand_L": [(0.0, None, (-38, 0, -6)), (0.12, None, (-30, 0, 0)), (0.26, None, (-12, 0, -6)), (0.70, None, (-38, 0, -6))],
        "Tool_L": [(0.0, None, (28, 0, 0)), (0.12, None, (10, 0, 0)), (0.26, None, (38, 0, 0)), (0.70, None, (28, 0, 0))],
        "Thigh_R": [(0.0, None, (-24, 0, -6)), (0.12, None, (-36, 0, -8)), (0.26, None, (-10, 0, -6)), (0.70, None, (-20, -4, -6))],
        "Leg_R": [(0.0, None, (42, 0, 0)), (0.12, None, (62, 0, 0)), (0.26, None, (22, 0, 0)), (0.70, None, (32, 0, 0))],
        "Thigh_L": [(0.0, None, (-16, 0, 6)), (0.12, None, (-22, 0, 8)), (0.26, None, (-34, 0, 6)), (0.70, None, (-20, 4, 6))],
        "Leg_L": [(0.0, None, (28, 0, 0)), (0.12, None, (48, 0, 0)), (0.26, None, (54, 0, 0)), (0.70, None, (32, 0, 0))],
    }))

    return specs


def main():
    bb = json.load(open(BB_PATH, "r", encoding="utf-8"))

    # Collect existing 16 biped bone UUIDs from first animation
    first_anim = bb["animations"][0]
    animators_meta = {v["name"]: k for k, v in first_anim["animators"].items()}

    # Fix visual orientation of held blade props inside the mannequin outliner
    # so Blockbench preview matches Epic Fight's RenderItemBase (-Z_tool forward) 1:1
    def fix_props(nodes):
        for n in nodes:
            if isinstance(n, dict):
                if n.get("name") in ("dagger_rose", "dagger_amber"):
                    n["rotation"] = [90, 0, 0]
                fix_props(n.get("children", []))

    fix_props(bb.get("outliner", []))

    bb["animations"] = [
        build_anim(name, length, loop, tracks, animators_meta)
        for name, length, loop, tracks in get_animations_spec()
    ]

    with open(BB_PATH, "w", encoding="utf-8") as f:
        json.dump(bb, f, separators=(",", ":"))
    print(f"Updated {BB_PATH} with {len(bb['animations'])} animations: {[a['name'] for a in bb['animations']]}")


if __name__ == "__main__":
    main()
