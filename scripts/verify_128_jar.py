import argparse
import hashlib
import io
import json
import os
import struct
import sys
import zipfile

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import EXIT_VERIFY_ERROR, ROOT, BuildLogger, resolve_configured_path
from validate_json_hook import validate_hooks_schema

log = BuildLogger("verify_128_jar")

ANIM_DISK = os.path.join(
    ROOT,
    "src",
    "main",
    "resources",
    "assets",
    "swampwanderer",
    "animations",
    "entity",
    "forgotten_swamp_wanderer.animation.json",
)

REQUIRED_CLASSES = (
    "com/swampwanderer/SwampWandererMod.class",
    "com/swampwanderer/SwampBalance.class",
    "com/swampwanderer/compat/EpicFightCompat.class",
    "com/swampwanderer/compat/EpicFightClientCompat.class",
    "com/swampwanderer/compat/EpicFightSkillBridge.class",
    "com/swampwanderer/client/ForgottenCrownMaskCurioRenderer.class",
    "com/swampwanderer/client/ProgressionScreen.class",
    "com/swampwanderer/block/LocationBarrierBlock.class",
    "com/swampwanderer/effect/QuenShieldEffect.class",
)

REQUIRED_64_TEXTURES = (
    "assets/swampwanderer/textures/entity/forgotten_swamp_wanderer.png",
)

REQUIRED_128_TEXTURES = (
    "assets/swampwanderer/textures/entity/explosive_bud.png",
    "assets/swampwanderer/textures/entity/queen_bee.png",
    "assets/swampwanderer/textures/item/forgotten_crown_mask.png",
    "assets/swampwanderer/textures/item/twin_bog_iron_fangs.png",
    "assets/swampwanderer/textures/item/lich_black_katana.png",
    "assets/swampwanderer/textures/item/lich_walker_revolver.png",
)

REQUIRED_64_GEOS = (
    "assets/swampwanderer/geo/entity/forgotten_swamp_wanderer.geo.json",
)

REQUIRED_128_GEOS = (
    "assets/swampwanderer/geo/entity/explosive_bud.geo.json",
    "assets/swampwanderer/geo/entity/queen_bee.geo.json",
    "assets/swampwanderer/geo/item/forgotten_crown_mask.geo.json",
    "assets/swampwanderer/geo/item/twin_bog_iron_fangs.geo.json",
    "assets/swampwanderer/geo/item/twin_bog_iron_fangs_offhand.geo.json",
    "assets/swampwanderer/geo/item/lich_black_katana.geo.json",
    "assets/swampwanderer/geo/item/lich_walker_revolver.geo.json",
)

REQUIRED_JSON_ASSETS = (
    "swampwanderer.mixins.json",
    "assets/swampwanderer/models/item/twin_bog_iron_fangs_3d.json",
    "assets/swampwanderer/models/item/twin_bog_iron_fangs_offhand.json",
    "assets/swampwanderer/item_skins/twin_bog_iron_fangs.json",
    "assets/swampwanderer/item_skins/twin_bog_iron_fangs_offhand.json",
    "assets/swampwanderer/animmodels/animations/biped/living/twin_fangs_idle.json",
    "assets/swampwanderer/animmodels/animations/biped/living/twin_fangs_walk.json",
    "assets/swampwanderer/animmodels/animations/biped/living/twin_fangs_run.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_auto1.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_auto2.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_auto3.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_auto4.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_dash.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/twin_fangs_airslash.json",
    "assets/swampwanderer/animmodels/animations/biped/living/data/twin_fangs_idle.json",
    "assets/swampwanderer/animmodels/animations/biped/living/data/twin_fangs_walk.json",
    "assets/swampwanderer/animmodels/animations/biped/living/data/twin_fangs_run.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_auto1.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_auto2.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_auto3.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_auto4.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_dash.json",
    "assets/swampwanderer/animmodels/animations/biped/combat/data/twin_fangs_airslash.json",
    "data/swampwanderer/capabilities/weapons/twin_bog_iron_fangs.json",
    "data/swampwanderer/capabilities/weapons/twin_bog_iron_fangs_offhand.json",
)


def png_size(data: bytes) -> tuple[int, int]:
    return struct.unpack(">II", data[16:24])


def check(cond: bool, msg: str) -> None:
    if not cond:
        log.fail(msg, EXIT_VERIFY_ERROR)


def verify_jar_stream(source_label: str, raw_bytes: bytes) -> str:
    with zipfile.ZipFile(io.BytesIO(raw_bytes), "r") as z:
        names = set(z.namelist())
        check("META-INF/accesstransformer.cfg" in names, f"MISSING META-INF/accesstransformer.cfg in {source_label}")
        check("META-INF/neoforge.mods.toml" in names, f"MISSING META-INF/neoforge.mods.toml in {source_label}")

        for c in REQUIRED_CLASSES:
            check(c in names, f"MISSING class in {source_label}: {c}")

        for p in REQUIRED_64_TEXTURES:
            check(p in names, f"MISSING texture in {source_label}: {p}")
            sz = png_size(z.read(p))
            check(sz == (64, 64), f"{p} size is {sz}, expected (64, 64)")

        for p in REQUIRED_128_TEXTURES:
            check(p in names, f"MISSING texture in {source_label}: {p}")
            sz = png_size(z.read(p))
            check(sz == (128, 128), f"{p} size is {sz}, expected (128, 128)")

        for req_geo in REQUIRED_64_GEOS + REQUIRED_128_GEOS:
            check(req_geo in names, f"MISSING geo in {source_label}: {req_geo}")

        # Dynamically verify EVERY GeckoLib .geo.json packaged under assets/swampwanderer/geo/
        geo_entries = sorted(n for n in names if n.startswith("assets/swampwanderer/geo/") and n.endswith(".geo.json"))
        for gp in geo_entries:
            expected_sz = 64 if gp in REQUIRED_64_GEOS else 128
            g = json.loads(z.read(gp).decode("utf-8"))["minecraft:geometry"][0]
            tw, th = g["description"]["texture_width"], g["description"]["texture_height"]
            check((tw, th) == (expected_sz, expected_sz), f"{gp} tex {tw}x{th}, expected {expected_sz}x{expected_sz}")
            for b in g["bones"]:
                for c in b.get("cubes", []):
                    for fd in c["uv"].values():
                        u, v = fd["uv"]
                        su, sv = fd["uv_size"]
                        check(0 <= min(u, u + su) <= max(u, u + su) <= expected_sz, f"{gp} U out of [0, {expected_sz}]: {u}, {su}")
                        check(0 <= min(v, v + sv) <= max(v, v + sv) <= expected_sz, f"{gp} V out of [0, {expected_sz}]: {v}, {sv}")

        for jp in REQUIRED_JSON_ASSETS:
            check(jp in names, f"MISSING json in {source_label}: {jp}")

        # Validate every single JSON entry in the JAR for zero UTF-8 BOM and valid RFC 8259 syntax
        for n in sorted(names):
            if n.endswith(".json"):
                raw_json = z.read(n)
                check(not raw_json.startswith(b"\xef\xbb\xbf"), f"UTF-8 BOM found in JAR JSON entry {source_label}!{n}")
                try:
                    json.loads(raw_json.decode("utf-8"))
                except Exception as ex:
                    log.fail(f"Invalid JSON in {source_label}!{n}: {ex}", EXIT_VERIFY_ERROR)

        anim_jar = z.read("assets/swampwanderer/animations/entity/forgotten_swamp_wanderer.animation.json")
        with open(ANIM_DISK, "rb") as af:
            check(anim_jar == af.read(), f"Boss animation drifted in {source_label}!")

        class_cnt = sum(1 for n in names if n.startswith("com/swampwanderer/") and n.endswith(".class"))
        sha = hashlib.sha256(raw_bytes).hexdigest()
        log.info(f"OK JAR {source_label} -> sha256={sha[:12]}, classes={class_cnt}, geos={len(geo_entries)}, entries={len(names)}")
        return sha


def verify_jar(path: str) -> str:
    check(os.path.isfile(path), f"Missing JAR: {path}")
    with open(path, "rb") as jf:
        return verify_jar_stream(path, jf.read())


def main() -> None:
    parser = argparse.ArgumentParser(description="Verify SwampWanderer 128x128 assets, classes, JSONs, hooks.json, and SHA-256 parity.")
    parser.add_argument("--jar-only", action="store_true", help="Verify only the root JAR before deployment")
    parser.add_argument("--check-zip", action="store_true", help="Also verify the JAR embedded in modpack_zip")
    args = parser.parse_args()

    cfg_path = os.path.join(SCRIPT_DIR, "project_config.json")
    try:
        with open(cfg_path, encoding="utf-8") as cf:
            cfg = json.load(cf)
    except Exception as ex:
        log.fail(f"Failed to read {cfg_path}: {ex}", EXIT_VERIFY_ERROR)

    hooks_cfg = os.path.join(ROOT, ".agents", "hooks.json")
    if os.path.isfile(hooks_cfg):
        with open(hooks_cfg, "rb") as hf:
            raw_hooks = hf.read()
        check(not raw_hooks.startswith(b"\xef\xbb\xbf"), "UTF-8 BOM found in .agents/hooks.json!")
        try:
            parsed_hooks = json.loads(raw_hooks.decode("utf-8"))
        except Exception as ex:
            log.fail(f"Invalid JSON in .agents/hooks.json: {ex}", EXIT_VERIFY_ERROR)
        schema_err = validate_hooks_schema(parsed_hooks, ".agents/hooks.json")
        check(schema_err is None, f"Invalid hook schema: {schema_err}")

    jar_path = os.path.join(ROOT, cfg["mod_jar"])
    try:
        root_sha = verify_jar(jar_path)
        if args.jar_only:
            return

        for raw_dst in cfg.get("deploy_targets", []):
            dst = str(resolve_configured_path(raw_dst))
            if os.path.exists(dst):
                dst_sha = verify_jar(dst)
                check(dst_sha == root_sha, f"SHA-256 mismatch for {dst}: {dst_sha} != {root_sha}")

        raw_zip = cfg.get("modpack_zip")
        zip_path = str(resolve_configured_path(raw_zip)) if raw_zip else None
        zip_entry = cfg.get("modpack_zip_entry")
        if args.check_zip and zip_path and os.path.exists(zip_path):
            with zipfile.ZipFile(zip_path, "r") as z:
                check(zip_entry in z.namelist(), f"Missing {zip_entry} inside {zip_path}")
                zip_jar_bytes = z.read(zip_entry)
            zip_sha = verify_jar_stream(f"{zip_path}!{zip_entry}", zip_jar_bytes)
            check(zip_sha == root_sha, f"SHA-256 mismatch inside {zip_path}: {zip_sha} != {root_sha}")
    except SystemExit:
        raise
    except Exception as ex:
        log.fail(f"JAR verification failed: {ex}", EXIT_VERIFY_ERROR)


if __name__ == "__main__":
    main()
