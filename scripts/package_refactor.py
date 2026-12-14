import argparse
import hashlib
import json
import os
import shutil
import sys
import zipfile

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import EXIT_DEPLOY_ERROR, ROOT, BuildLogger, resolve_configured_path

log = BuildLogger("package_refactor")


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_cfg() -> dict:
    cfg_path = os.path.join(SCRIPT_DIR, "project_config.json")
    try:
        with open(cfg_path, encoding="utf-8") as f:
            return json.load(f)
    except Exception as ex:
        log.fail(f"Could not read {cfg_path}: {ex}", EXIT_DEPLOY_ERROR)


def build_root_jar(jar_path: str) -> bytes:
    classes_dir = os.path.join(ROOT, "build", "classes")
    res_dir = os.path.join(ROOT, "src", "main", "resources")
    tmp_jar = jar_path + ".tmp"

    if not os.path.isdir(classes_dir):
        log.fail("Missing build/classes — run build_refactor.py first.", EXIT_DEPLOY_ERROR)
    if not os.path.isdir(res_dir):
        log.fail("Missing src/main/resources.", EXIT_DEPLOY_ERROR)

    entries = {}
    for base_dir in (res_dir, classes_dir):
        for r, _, fs in os.walk(base_dir):
            for fn in fs:
                full = os.path.join(r, fn)
                arc = os.path.relpath(full, base_dir).replace("\\", "/")
                with open(full, "rb") as f:
                    entries[arc] = f.read()

    try:
        with zipfile.ZipFile(tmp_jar, "w", compression=zipfile.ZIP_DEFLATED) as zout:
            for arc in sorted(entries):
                zout.writestr(arc, entries[arc])
        shutil.move(tmp_jar, jar_path)
    finally:
        if os.path.exists(tmp_jar):
            try:
                os.remove(tmp_jar)
            except OSError:
                pass

    with open(jar_path, "rb") as f:
        jar_bytes = f.read()
    log.info(f"Packaged {jar_path}: {sha256_hex(jar_bytes)[:12]} ({len(jar_bytes)} bytes, {len(entries)} entries)")
    return jar_bytes


def deploy_jar(cfg: dict, jar_path: str, jar_bytes: bytes, skip_zip: bool) -> None:
    expected_sha = sha256_hex(jar_bytes)
    synced_count = 0

    for raw_dst in cfg.get("deploy_targets", []):
        dst = str(resolve_configured_path(raw_dst))
        parent = os.path.dirname(dst)
        if not os.path.isdir(parent):
            log.warn(f"Deploy target directory missing, skipped: {dst}")
            continue
        shutil.copy2(jar_path, dst)
        with open(dst, "rb") as f:
            b = f.read()
        actual_sha = sha256_hex(b)
        if actual_sha != expected_sha:
            log.fail(f"SHA-256 mismatch after copying to {dst}: expected {expected_sha}, got {actual_sha}", EXIT_DEPLOY_ERROR)
        log.info(f"  Synced -> {dst}: {actual_sha[:12]} ({len(b)} bytes)")
        synced_count += 1

    raw_zip = cfg.get("modpack_zip")
    zip_path = str(resolve_configured_path(raw_zip)) if raw_zip else None
    zip_entry = cfg.get("modpack_zip_entry")
    if not skip_zip and zip_path:
        if not os.path.exists(zip_path):
            log.warn(f"Modpack ZIP missing, skipped: {zip_path}")
        else:
            bak_path = zip_path + ".bak"
            shutil.copy2(zip_path, bak_path)
            log.info(f"  Backup -> {bak_path}")

            tmp_zip = zip_path + ".tmp"
            replaced = False
            try:
                with zipfile.ZipFile(zip_path, "r") as zin, zipfile.ZipFile(tmp_zip, "w", compression=zipfile.ZIP_DEFLATED) as zout:
                    for item in zin.infolist():
                        if item.filename == zip_entry:
                            zout.writestr(zip_entry, jar_bytes)
                            replaced = True
                        else:
                            zout.writestr(item, zin.read(item.filename))
                    if not replaced:
                        zout.writestr(zip_entry, jar_bytes)
                shutil.move(tmp_zip, zip_path)
            finally:
                if os.path.exists(tmp_zip):
                    try:
                        os.remove(tmp_zip)
                    except OSError:
                        pass

            with zipfile.ZipFile(zip_path, "r") as z:
                zb = z.read(zip_entry)
            actual_sha = sha256_hex(zb)
            if actual_sha != expected_sha:
                log.fail(
                    f"SHA-256 mismatch in {zip_path} ({zip_entry}): expected {expected_sha}, got {actual_sha}",
                    EXIT_DEPLOY_ERROR,
                )
            log.info(f"  Synced ZIP -> {zip_path}: {actual_sha[:12]} ({len(zb)} bytes)")
            synced_count += 1

    if synced_count == 0:
        log.fail("No deployment targets existed or succeeded; check deploy_targets and modpack_zip.", EXIT_DEPLOY_ERROR)


def main() -> None:
    parser = argparse.ArgumentParser(description="Package SwampWanderer NeoForge JAR and sync deployment targets.")
    parser.add_argument("--skip-zip", action="store_true", help="Skip updating modpack distribution ZIP")
    parser.add_argument("--no-deploy", action="store_true", help="Only build the root JAR without deploying")
    parser.add_argument("--deploy-only", action="store_true", help="Deploy existing root JAR without rebuilding it")
    args = parser.parse_args()

    if args.no_deploy and args.deploy_only:
        log.fail("--no-deploy and --deploy-only cannot be used together.", EXIT_DEPLOY_ERROR)

    cfg = load_cfg()
    jar_path = os.path.join(ROOT, cfg["mod_jar"])

    try:
        if args.deploy_only:
            if not os.path.isfile(jar_path):
                log.fail(f"Missing root JAR for --deploy-only: {jar_path}", EXIT_DEPLOY_ERROR)
            with open(jar_path, "rb") as f:
                jar_bytes = f.read()
            deploy_jar(cfg, jar_path, jar_bytes, args.skip_zip)
            return

        jar_bytes = build_root_jar(jar_path)
        if not args.no_deploy:
            deploy_jar(cfg, jar_path, jar_bytes, args.skip_zip)
    except SystemExit:
        raise
    except Exception as ex:
        log.fail(f"Packaging/deployment failed: {ex}", EXIT_DEPLOY_ERROR)


if __name__ == "__main__":
    main()
