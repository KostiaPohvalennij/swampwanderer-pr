---
name: build-and-deploy
description: Compiles Swamp Wanderer Java sources, optionally regenerates 128x128 textures or Epic Fight animations, packages the NeoForge 1.21.1 JAR, verifies it before deployment, deploys to PrismLauncher and vst_modpack (3).zip, and verifies synced targets. Do NOT use for general Minecraft gameplay questions or editing external mods like Weapons of Miracles.
---

# Build & Deploy Workflow (`swampwanderer`)

Use this skill when modifying `src/main/java/`, `src/main/resources/`, or `scripts/` inside `swampwanderer`.

## Prerequisites
- **Java 21 JDK** (`javac` available in `PATH`).
- **Python 3.10+** available as `python`.
- **Local libraries & targets** configured in [project_config.json](./../../../scripts/project_config.json) and [javac_classpath.txt](./../../../scripts/javac_classpath.txt) (PrismLauncher NeoForge `21.1.268` + GeckoLib + Curios + Epic Fight JARs).

## Quick Runbook
1. **Standard full build, pre-deploy verification, deploy, and post-deploy check:**
   ```powershell
   python scripts/build_all.py
   ```
   Optional flags:
   - `--regen-textures` — regenerate `128×128` textures via [upgrade_textures_128.py](./../../../scripts/upgrade_textures_128.py)
   - `--skip-zip` — skip rewriting `vst_modpack (3).zip` during rapid local testing in PrismLauncher
   - *(Note: Epic Fight dual-blade animations are ported from the boss rig; legacy `--regen-anims` is guarded and requires `--force` directly on `generate_twin_fangs_anims.py`.)*
2. **Verify `JAVAC_EXIT: 0`**, pre-deploy `verify_128_jar.py --jar-only` pass, identical SHA-256 across all deployment targets, and final `verify_128_jar.py` pass.

## Decision Tree / Troubleshooting
- **`javac` fails (`JAVAC_EXIT != 0`)**: fix compilation error in `src/main/java/` or check missing dependency in `scripts/javac_classpath.txt`. Deployment does not run.
- **`verify_128_jar.py --jar-only` fails**: fix UV bounds `[0, 128]`, PNG dimensions, or invalid JSON in `src/main/resources/`. Deployment is blocked automatically.
- **Deploy target directory missing**: `package_refactor.py --deploy-only` logs a warning for missing directories and raises `RuntimeError` if any copied target fails SHA-256 verification.

## Rollback
- Before modifying `vst_modpack (3).zip`, `package_refactor.py` automatically creates `<modpack_zip>.bak`. To roll back the distribution archive, replace `vst_modpack (3).zip` with `vst_modpack (3).zip.bak`.

## Reference
- Deployment paths, modpack targets, and asset layout: [deploy-targets.md](./references/deploy-targets.md)
