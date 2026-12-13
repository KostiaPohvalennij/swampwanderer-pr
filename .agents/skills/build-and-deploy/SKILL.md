---
name: build-and-deploy
description: >-
  Compiles SwampWanderer Java 21 sources with compile-time AccessTransformers, packages the NeoForge 1.21.1 JAR,
  verifies all 128x128 GeckoLib textures/UVs/JSONs before deployment, deploys to PrismLauncher and vst_modpack (3).zip,
  and verifies SHA-256 parity. Use when compiling Java code, validating the packaged JAR, or deploying to the modpack.
  Don't use for 3D modeling, UV texture painting, or .bbmodel export without building the JAR (use the
  geckolib-blockbench-pipeline skill instead), and don't use for general Minecraft gameplay questions or editing
  third-party mod JARs.
---

# Build & Deploy Workflow (`swampwanderer`)

Use this skill whenever compiling `src/main/java/`, validating `src/main/resources/`, or deploying the packaged NeoForge `1.21.1` mod JAR.

## Black-Box CLI Execution

Treat the pipeline scripts in `scripts/` as black-box tools — run `--help` first rather than reading their full Python source into context:

```powershell
python scripts/build_all.py --help
```

### Common Commands (Windows PowerShell 5.1 — separate commands with `;`, never `&&`)

1. **Fast local build, pre-deploy check, and PrismLauncher deploy (skipping large ZIP rewrite):**
   ```powershell
   python scripts/build_all.py --skip-zip
   ```
2. **Full release build, pre-deploy check, PrismLauncher + distribution ZIP deploy, and SHA-256 parity check:**
   ```powershell
   python scripts/build_all.py
   ```
3. **Verify existing JAR and synced targets without recompiling:**
   ```powershell
   python scripts/build_all.py --verify-only
   ```

*(Note: Epic Fight dual-blade animations are ported from the boss rig; `generate_twin_fangs_anims.py` is blocked both in CLI and via `PreToolUse` hook unless `--force` is explicitly passed after user confirmation.)*

## Success Criteria

Verify all four checkpoints in command output (and `build/logs/build.log` if diagnosing):
1. `JAVAC_EXIT: 0` (`build_refactor.py` applies `META-INF/accesstransformer.cfg` into `build/at_classes` for compile-time visibility).
2. Pre-deploy `OK JAR ... -> sha256=..., geos=6` (`verify_128_jar.py --jar-only` passes before any target is touched).
3. `Synced -> ...` across configured PrismLauncher targets (and `.bak` + `Synced ZIP -> ...` when `--skip-zip` is omitted).
4. Post-deploy `OK JAR` with identical SHA-256 hash across root JAR, PrismLauncher, and ZIP entry.

## Decision Tree & Error Recovery

| Exit Code | Failure Stage | Action |
| :--- | :--- | :--- |
| **`1`** (`EXIT_COMPILE_ERROR`) | `javac` or classpath / AT setup | Inspect `stderr` or `build/logs/build.log`. Fix Java syntax/type error in `src/main/java/` or missing JAR path in `scripts/javac_classpath.txt`. Deployment was not started. |
| **`2`** (`EXIT_VERIFY_ERROR`) | `verify_128_jar.py` or `hooks.json` schema | Inspect `stderr`: fix UV out of `[0, 128]`, non-`128×128` PNG, UTF-8 BOM (`EF BB BF`), invalid JSON, or missing required class. Deployment was blocked before touching PrismLauncher. |
| **`3`** (`EXIT_DEPLOY_ERROR`) | Packaging or target copy / ZIP sync | Close running Minecraft/PrismLauncher file locks and retry, or restore `vst_modpack (3).zip` from `vst_modpack (3).zip.bak`. |

## References (Read on Demand)

- Deployment paths, PrismLauncher modpack dependencies, and compile-time AT layout: [deploy-targets.md](./references/deploy-targets.md)
- Detailed exit codes, log file locations (`build/logs/`), and recovery runbook: [error-codes.md](./references/error-codes.md)
