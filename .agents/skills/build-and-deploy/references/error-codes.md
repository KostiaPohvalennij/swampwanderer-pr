# Error Codes, Logging & Recovery Runbook

All build, verification, and hook scripts use `scripts/log_utils.py` to separate structured `stdout` output from `stderr` diagnostics and persist rotating local logs inside `build/logs/` (ignored by Git).

## Log File Locations
- **`build/logs/build.log`** (rotates at `2 MiB` to `build.log.1`): Timestamped `[INFO]`, `[WARN]`, and `[ERROR]` records with step durations across `build_all.py`, `build_refactor.py`, `package_refactor.py`, `verify_128_jar.py`, and `export_to_blockbench.py`.
- **`build/logs/hooks.jsonl`** (rotates at `1 MiB` to `hooks.jsonl.1`): Structured JSONL audit trail for Antigravity lifecycle hooks (`PreToolUse`, `PostToolUse`, `Stop`). By default records `DENY`, `ASK`, `WARN`, `ERROR`, `STOP_CONTINUE`, and failed tool executions; set `AGY_HOOK_LOG_ALL=1` to record every `ALLOW` event as well.

## Deterministic Exit Codes

| Code | Constant | Emitted By | Typical Cause & Deterministic Fix |
| :--- | :--- | :--- | :--- |
| **`0`** | `EXIT_OK` | All scripts | Step succeeded cleanly. |
| **`1`** | `EXIT_COMPILE_ERROR` | `build_refactor.py` | Java compilation failed, `neoforge_client_jar` missing, or a mod dependency JAR in `scripts/javac_classpath.txt` was upgraded/renamed in PrismLauncher (`mods/`). Update the exact JAR filename in `scripts/javac_classpath.txt` or fix the reported Java error. |
| **`2`** | `EXIT_VERIFY_ERROR` | `verify_128_jar.py`, `export_to_blockbench.py` | Missing required `.class`, `.geo.json` UV outside `[0, 128]`, `.png` not `128×128`, UTF-8 BOM (`EF BB BF`) inside a JSON file, invalid `.agents/hooks.json` schema, or post-deploy SHA-256 mismatch. Fix the reported asset/JSON without loosening `verify_128_jar.py` checks. |
| **`3`** | `EXIT_DEPLOY_ERROR` | `package_refactor.py` | File lock on PrismLauncher `mods/*.jar` or `vst_modpack (3).zip` (for example, Minecraft client is currently running). Ask the user to close the running client or run `python scripts/build_all.py --skip-zip` if only the ZIP archive is locked. To roll back the ZIP archive, replace `vst_modpack (3).zip` with `vst_modpack (3).zip.bak`. |
