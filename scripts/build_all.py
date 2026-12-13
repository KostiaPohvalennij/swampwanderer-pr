import argparse
import os
import subprocess
import sys
import time

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import ROOT, BuildLogger

log = BuildLogger("build_all")


def run_step(script_name: str, extra_args: list[str] | None = None) -> None:
    cmd = [sys.executable, os.path.join(SCRIPT_DIR, script_name)]
    if extra_args:
        cmd.extend(extra_args)
    label = f"{script_name} {' '.join(extra_args or [])}".strip()
    log.info(f"=== Running {label} ===")
    t0 = time.perf_counter()
    res = subprocess.run(cmd, cwd=ROOT)
    dt = time.perf_counter() - t0
    if res.returncode != 0:
        log.fail(f"Step '{label}' failed after {dt:.2f}s with exit code {res.returncode}.", res.returncode)
    log.info(f"=== Completed {label} ({dt:.2f}s) ===")


def main() -> None:
    parser = argparse.ArgumentParser(
        description=(
            "Single entry-point build, verification, and deployment pipeline for SwampWanderer. "
            "Exit codes: 0=OK, 1=Compile error, 2=Verification error, 3=Deploy/packaging error."
        )
    )
    parser.add_argument("--regen-textures", action="store_true", help="Regenerate 128x128 textures & remap UVs before compiling")
    parser.add_argument("--regen-anims", action="store_true", help="Run legacy procedural Epic Fight animation script (guarded unless --force)")
    parser.add_argument("--skip-zip", action="store_true", help="Skip rewriting vst_modpack (3).zip during fast PrismLauncher testing")
    parser.add_argument("--verify-only", action="store_true", help="Verify existing root JAR and synced targets without recompiling")
    args = parser.parse_args()

    t_start = time.perf_counter()
    if args.verify_only:
        run_step("verify_128_jar.py", [] if args.skip_zip else ["--check-zip"])
        log.info(f"Verification finished cleanly in {time.perf_counter() - t_start:.2f}s.")
        return

    if args.regen_textures:
        run_step("upgrade_textures_128.py")
    if args.regen_anims:
        run_step("generate_twin_fangs_anims.py")

    run_step("build_refactor.py")
    run_step("package_refactor.py", ["--no-deploy"])
    run_step("verify_128_jar.py", ["--jar-only"])

    deploy_args = ["--deploy-only"]
    if args.skip_zip:
        deploy_args.append("--skip-zip")
    run_step("package_refactor.py", deploy_args)
    run_step("verify_128_jar.py", [] if args.skip_zip else ["--check-zip"])
    log.info(f"Full pipeline finished cleanly in {time.perf_counter() - t_start:.2f}s.")


if __name__ == "__main__":
    main()
