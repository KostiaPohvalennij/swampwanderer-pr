import json
import math
import os
import sys
import zipfile

if "--force" not in sys.argv:
    print(
        "ABORTED: Twin Fangs Epic Fight animations are now ported from the boss dual-blade rig (PR #1).\n"
        "Pass '--force' directly to scripts/generate_twin_fangs_anims.py only if you intentionally want "
        "to overwrite them with legacy procedural animations."
    )
    sys.exit(1)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CFG = json.load(open(os.path.join(ROOT, "scripts", "project_config.json"), encoding="utf-8"))
EF_JAR = CFG["epicfight_jar"]
OUT_BASE = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer", "animmodels", "animations", "biped")
os.makedirs(os.path.join(OUT_BASE, "living"), exist_ok=True)
os.makedirs(os.path.join(OUT_BASE, "combat"), exist_ok=True)

def mat_to_rt(m):
    tx, ty, tz = m[3], m[7], m[11]
    r00, r01, r02 = m[0], m[1], m[2]
    r10, r11, r12 = m[4], m[5], m[6]
    r20, r21, r22 = m[8], m[9], m[10]
    tr = r00 + r11 + r22
    if tr > 0:
        s = math.sqrt(tr + 1.0) * 2
        w, x, y, z = 0.25 * s, (r21 - r12) / s, (r02 - r20) / s, (r10 - r01) / s
    elif r00 > r11 and r00 > r22:
        s = math.sqrt(1.0 + r00 - r11 - r22) * 2
        w, x, y, z = (r21 - r12) / s, 0.25 * s, (r01 + r10) / s, (r02 + r20) / s
    elif r11 > r22:
        s = math.sqrt(1.0 + r11 - r00 - r22) * 2
        w, x, y, z = (r02 - r20) / s, (r01 + r10) / s, 0.25 * s, (r12 + r21) / s
    else:
        s = math.sqrt(1.0 + r22 - r00 - r11) * 2
        w, x, y, z = (r10 - r01) / s, (r02 + r20) / s, (r12 + r21) / s, 0.25 * s
    n = math.sqrt(w*w + x*x + y*y + z*z) or 1.0
    return (w/n, x/n, y/n, z/n), (tx, ty, tz)

def rt_to_mat(q, t):
    w, x, y, z = q
    xx, yy, zz = x*x, y*y, z*z
    xy, xz, yz = x*y, x*z, y*z
    wx, wy, wz = w*x, w*y, w*z
    return [
        round(1 - 2*(yy + zz), 6), round(2*(xy - wz), 6), round(2*(xz + wy), 6), round(t[0], 6),
        round(2*(xy + wz), 6), round(1 - 2*(xx + zz), 6), round(2*(yz - wx), 6), round(t[1], 6),
        round(2*(xz - wy), 6), round(2*(yz + wx), 6), round(1 - 2*(xx + yy), 6), round(t[2], 6),
        0.0, 0.0, 0.0, 1.0
    ]

def slerp(q1, q2, u):
    dot = sum(a*b for a, b in zip(q1, q2))
    if dot < 0.0:
        q2 = tuple(-b for b in q2)
        dot = -dot
    if dot > 0.9995:
        res = tuple(a + u*(b - a) for a, b in zip(q1, q2))
        n = math.sqrt(sum(c*c for c in res)) or 1.0
        return tuple(c/n for c in res)
    theta_0 = math.acos(max(-1.0, min(1.0, dot)))
    theta = theta_0 * u
    s0 = math.cos(theta) - dot * math.sin(theta) / math.sin(theta_0)
    s1 = math.sin(theta) / math.sin(theta_0)
    return tuple(s0*a + s1*b for a, b in zip(q1, q2))

def sample_joint(joint_data, t):
    times = joint_data["time"]
    mats = joint_data["transform"]
    if t <= times[0]:
        return mat_to_rt(mats[0])
    if t >= times[-1]:
        return mat_to_rt(mats[-1])
    for i in range(len(times) - 1):
        if times[i] <= t <= times[i+1]:
            span = times[i+1] - times[i]
            u = (t - times[i]) / span if span > 1e-6 else 0.0
            q1, t1 = mat_to_rt(mats[i])
            q2, t2 = mat_to_rt(mats[i+1])
            q = slerp(q1, q2, u)
            pos = tuple(t1[k] + u*(t2[k] - t1[k]) for k in range(3))
            return q, pos
    return mat_to_rt(mats[-1])

def resample_clean(anim_list, fps=30.0, loop=False, time_scale=1.0):
    orig_dur = max(max(j["time"]) for j in anim_list if j.get("time"))
    new_dur = orig_dur * time_scale
    steps = max(4, int(round(new_dur * fps)))
    dt = new_dur / steps
    sample_times = [round(i * dt, 4) for i in range(steps + 1)]
    out = []
    for j in anim_list:
        new_mats = []
        for idx, t in enumerate(sample_times):
            if loop and idx == len(sample_times) - 1:
                q, pos = sample_joint(j, 0.0)
            else:
                q, pos = sample_joint(j, t / time_scale)
            new_mats.append(rt_to_mat(q, pos))
        out.append({"name": j["name"], "time": sample_times, "transform": new_mats})
    return out

def main():
    with zipfile.ZipFile(EF_JAR, "r") as z:
        hold_dual = json.loads(z.read("assets/epicfight/animmodels/animations/biped/living/hold_dual.json"))["animation"]
        walk_base = json.loads(z.read("assets/epicfight/animmodels/animations/biped/living/walk.json"))["animation"]
        run_dual = json.loads(z.read("assets/epicfight/animmodels/animations/biped/living/run_dual.json"))["animation"]
        auto1 = json.loads(z.read("assets/epicfight/animmodels/animations/biped/combat/sword_dual_auto1.json"))["animation"]
        auto2 = json.loads(z.read("assets/epicfight/animmodels/animations/biped/combat/sword_dual_auto2.json"))["animation"]
        auto3 = json.loads(z.read("assets/epicfight/animmodels/animations/biped/combat/sword_dual_auto3.json"))["animation"]
        airslash = json.loads(z.read("assets/epicfight/animmodels/animations/biped/combat/sword_dual_airslash.json"))["animation"]

    hold_map = {j["name"]: j for j in hold_dual}
    hold_dur = max(max(j["time"]) for j in hold_dual)
    walk_dur = max(max(j["time"]) for j in walk_base)
    arm_joints = {"Shoulder_R", "Arm_R", "Hand_R", "Tool_R", "Elbow_R", "Shoulder_L", "Arm_L", "Hand_L", "Tool_L", "Elbow_L"}
    walk_dual = []
    for j in walk_base:
        if j["name"] in arm_joints and j["name"] in hold_map:
            hj = hold_map[j["name"]]
            times = [round(i * (walk_dur / 24.0), 4) for i in range(25)]
            mats = []
            for t in times:
                ht = (0.5 - 0.5 * math.cos(2.0 * math.pi * (t / walk_dur))) * min(0.4, hold_dur * 0.15)
                q, pos = sample_joint(hj, ht)
                mats.append(rt_to_mat(q, pos))
            walk_dual.append({"name": j["name"], "time": times, "transform": mats})
        else:
            walk_dual.append(j)

    outputs = {
        "living/twin_fangs_idle.json": resample_clean(hold_dual, fps=30.0, loop=True, time_scale=1.0),
        "living/twin_fangs_walk.json": resample_clean(walk_dual, fps=30.0, loop=True, time_scale=1.0),
        "living/twin_fangs_run.json": resample_clean(run_dual, fps=30.0, loop=True, time_scale=1.0),
        "combat/twin_fangs_auto1.json": resample_clean(auto1, fps=35.0, loop=False, time_scale=1.12),
        "combat/twin_fangs_auto2.json": resample_clean(auto2, fps=35.0, loop=False, time_scale=1.12),
        "combat/twin_fangs_auto3.json": resample_clean(auto3, fps=35.0, loop=False, time_scale=1.15),
        "combat/twin_fangs_airslash.json": resample_clean(airslash, fps=35.0, loop=False, time_scale=1.10),
    }

    for rel, anim_list in outputs.items():
        p = os.path.join(OUT_BASE, rel.replace("/", os.sep))
        with open(p, "w", encoding="utf-8") as fp:
            json.dump({"animation": anim_list}, fp, separators=(",", ":"))
        dur = max(max(j["time"]) for j in anim_list)
        print(f"Wrote {rel}: joints={len(anim_list)}, frames={len(anim_list[0]['time'])}, dur={dur:.4f}s")

if __name__ == "__main__":
    main()
