import json
import math
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CFG = json.load(open(os.path.join(ROOT, "scripts", "project_config.json"), encoding="utf-8"))
BB_PATH = os.path.join(ROOT, "bbmodels", "twin_fangs_player_mannequin.bbmodel")
OUT_BASE = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer", "animmodels", "animations", "biped")

# Change-of-basis from Blockbench (+X left, +Y up, +Z forward)
# to Epic Fight world (+X right, +Y forward, +Z up):
# X_ef = -X_bb, Y_ef = +Z_bb, Z_ef = +Y_bb  (det(P) = +1, proper rotation)
P = [
    [-1.0, 0.0, 0.0],
    [0.0, 0.0, 1.0],
    [0.0, 1.0, 0.0],
]

TARGETS = {
    "twin_fangs_idle": os.path.join(OUT_BASE, "living", "twin_fangs_idle.json"),
    "twin_fangs_walk": os.path.join(OUT_BASE, "living", "twin_fangs_walk.json"),
    "twin_fangs_run": os.path.join(OUT_BASE, "living", "twin_fangs_run.json"),
    "twin_fangs_auto1": os.path.join(OUT_BASE, "combat", "twin_fangs_auto1.json"),
    "twin_fangs_auto2": os.path.join(OUT_BASE, "combat", "twin_fangs_auto2.json"),
    "twin_fangs_auto3": os.path.join(OUT_BASE, "combat", "twin_fangs_auto3.json"),
    "twin_fangs_auto4": os.path.join(OUT_BASE, "combat", "twin_fangs_auto4.json"),
    "twin_fangs_dash": os.path.join(OUT_BASE, "combat", "twin_fangs_dash.json"),
    "twin_fangs_airslash": os.path.join(OUT_BASE, "combat", "twin_fangs_airslash.json"),
}

# Forward locomotion curves (seconds -> forward displacement in blocks along facing direction).
# Emitted into the Epic Fight "Coord" track (ActionAnimationProperty.COORD) so the player steps/lunges
# smoothly during every attack just like Epic Fight's built-in dagger/dual-dagger movesets.
COORD_FORWARD_CURVES = {
    "twin_fangs_auto1": [(0.0, 0.0), (0.10, 0.28), (0.24, 0.85), (0.70, 0.85)],
    "twin_fangs_auto2": [(0.0, 0.0), (0.10, 0.28), (0.24, 0.85), (0.70, 0.85)],
    "twin_fangs_auto3": [(0.0, 0.0), (0.12, 0.35), (0.28, 1.00), (0.78, 1.00)],
    "twin_fangs_auto4": [(0.0, 0.0), (0.16, 0.35), (0.34, 1.25), (0.90, 1.25)],
    "twin_fangs_dash": [(0.0, 0.0), (0.10, 0.85), (0.26, 2.15), (0.75, 2.15)],
}


def lerp_scalar(pts, t: float) -> float:
    if t <= pts[0][0]:
        return pts[0][1]
    if t >= pts[-1][0]:
        return pts[-1][1]
    for i in range(len(pts) - 1):
        t0, v0 = pts[i]
        t1, v1 = pts[i + 1]
        if t0 <= t <= t1:
            if abs(t1 - t0) < 1e-9:
                return v1
            return v0 + (v1 - v0) * ((t - t0) / (t1 - t0))
    return pts[-1][1]


def mm3(A, B):
    return [[sum(A[i][k] * B[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def mt3(A):
    return [[A[j][i] for j in range(3)] for i in range(3)]


def mm4(A, B):
    C = [0.0] * 16
    for r in range(4):
        for c in range(4):
            C[r * 4 + c] = sum(A[r * 4 + k] * B[k * 4 + c] for k in range(4))
    return C


def rot3(m4):
    return [[m4[0], m4[1], m4[2]], [m4[4], m4[5], m4[6]], [m4[8], m4[9], m4[10]]]


def euler_zyx(rx, ry, rz):
    cx, sx = math.cos(math.radians(rx)), math.sin(math.radians(rx))
    cy, sy = math.cos(math.radians(ry)), math.sin(math.radians(ry))
    cz, sz = math.cos(math.radians(rz)), math.sin(math.radians(rz))
    Rx = [[1.0, 0.0, 0.0], [0.0, cx, -sx], [0.0, sx, cx]]
    Ry = [[cy, 0.0, sy], [0.0, 1.0, 0.0], [-sy, 0.0, cy]]
    Rz = [[cz, -sz, 0.0], [sz, cz, 0.0], [0.0, 0.0, 1.0]]
    return mm3(Rz, mm3(Ry, Rx))


def lerp_channel(kfs, channel: str, t: float, default=(0.0, 0.0, 0.0)):
    pts = []
    for k in kfs:
        if k.get("channel") == channel:
            dp = k["data_points"][0]
            pts.append((float(k["time"]), (float(dp["x"]), float(dp["y"]), float(dp["z"]))))
    if not pts:
        return default
    pts.sort(key=lambda x: x[0])
    if t <= pts[0][0]:
        return pts[0][1]
    if t >= pts[-1][0]:
        return pts[-1][1]
    for i in range(len(pts) - 1):
        t0, v0 = pts[i]
        t1, v1 = pts[i + 1]
        if t0 <= t <= t1:
            if abs(t1 - t0) < 1e-9:
                return v1
            u = (t - t0) / (t1 - t0)
            return (
                v0[0] + (v1[0] - v0[0]) * u,
                v0[1] + (v1[1] - v0[1]) * u,
                v0[2] + (v1[2] - v0[2]) * u,
            )
    return pts[-1][1]


def load_biped_bind():
    with zipfile.ZipFile(CFG["epicfight_jar"], "r") as z:
        biped = json.loads(z.read("assets/epicfight/animmodels/entity/biped.json").decode("utf-8"))
    bind_local = {}
    parents = {}
    joint_order = []

    def walk(node, parent=None):
        name = node["name"]
        joint_order.append(name)
        parents[name] = parent
        bind_local[name] = list(node["transform"])
        for ch in node.get("children", []):
            walk(ch, name)

    walk(biped["armature"]["hierarchy"][0])

    bind_world = {}

    def get_bw(name):
        if name in bind_world:
            return bind_world[name]
        p = parents[name]
        bind_world[name] = mm4(get_bw(p), bind_local[name]) if p else bind_local[name]
        return bind_world[name]

    for n in joint_order:
        get_bw(n)

    return joint_order, parents, bind_local, bind_world


def convert_animation(bb_anim, joint_order, parents, bind_local, bind_world):
    length = float(bb_anim["length"])
    kfs_by_joint = {}
    for v in bb_anim.get("animators", {}).values():
        kfs_by_joint[v["name"]] = v.get("keyframes", [])

    # Collect uniform 60fps sample times plus exact keyframe timestamps for smooth interpolation
    sample_times = set()
    fps = 30.0
    steps = max(1, int(round(length * fps)))
    for i in range(steps + 1):
        sample_times.add(round(min(length, i / fps), 4))
    for kfs in kfs_by_joint.values():
        for k in kfs:
            sample_times.add(round(float(k["time"]), 4))
    sample_times.add(0.0)
    sample_times.add(round(length, 4))
    times = sorted(sample_times)

    out_joints = []
    for jname in joint_order:
        kfs = kfs_by_joint.get(jname, [])
        p = parents[jname]
        Wp = rot3(bind_world[p]) if p else [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]]
        Bl = rot3(bind_local[jname])

        if not kfs:
            out_joints.append({
                "name": jname,
                "time": [0.0, round(length, 4)],
                "transform": [
                    [round(v, 6) for v in bind_local[jname]],
                    [round(v, 6) for v in bind_local[jname]],
                ],
            })
            continue

        transforms = []
        for t in times:
            rx, ry, rz = lerp_channel(kfs, "rotation", t, (0.0, 0.0, 0.0))
            px, py, pz = lerp_channel(kfs, "position", t, (0.0, 0.0, 0.0))
            R_ef = mm3(P, mm3(euler_zyx(rx, ry, rz), P))
            R_new = mm3(mt3(Wp), mm3(R_ef, mm3(Wp, Bl)))

            m4 = list(bind_local[jname])
            for r in range(3):
                for c in range(3):
                    m4[r * 4 + c] = R_new[r][c]
            if jname == "Root":
                m4[3] += -px / 16.0
                m4[7] += pz / 16.0
                m4[11] += py / 16.0
            transforms.append([round(v, 6) for v in m4])

        out_joints.append({
            "name": jname,
            "time": times,
            "transform": transforms,
        })

    # Append "Coord" AFTER all armature joints so JsonAssetLoader's initial
    # convertToMinecraftCoord flag stays true while loading Root..Elbow_L.
    coord_curve = COORD_FORWARD_CURVES.get(bb_anim["name"])
    if coord_curve:
        coord_times = sorted(set([round(float(t), 4) for t, _ in coord_curve] + times))
        coord_transforms = []
        for t in coord_times:
            fwd = round(lerp_scalar(coord_curve, t), 6)
            coord_transforms.append([
                1.0, 0.0, 0.0, 0.0,
                0.0, 0.0, -1.0, fwd,
                0.0, 1.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 1.0,
            ])
        out_joints.append({
            "name": "Coord",
            "time": coord_times,
            "transform": coord_transforms,
        })

    return {"animation": out_joints}


def main():
    joint_order, parents, bind_local, bind_world = load_biped_bind()
    bb = json.load(open(BB_PATH, "r", encoding="utf-8"))
    by_name = {a["name"]: a for a in bb.get("animations", [])}

    for aname, out_path in TARGETS.items():
        if aname not in by_name:
            raise RuntimeError(f"Missing animation '{aname}' in {BB_PATH}")
        ef_data = convert_animation(by_name[aname], joint_order, parents, bind_local, bind_world)
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(ef_data, f, separators=(",", ":"))
        print(f"Converted {aname} -> {out_path} ({len(ef_data['animation'][0]['time'])} frames)")


if __name__ == "__main__":
    main()
