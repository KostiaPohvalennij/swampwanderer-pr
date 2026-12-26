import json
import os
import re
import subprocess
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from log_utils import ROOT, log_hook_event

VALID_HOOK_EVENTS = {
    "SessionStart",
    "PreToolUse",
    "PostToolUse",
    "PreInvocation",
    "PostInvocation",
    "Stop",
}
GROUPED_HOOK_EVENTS = {"PreToolUse", "PostToolUse"}
FLAT_HOOK_EVENTS = {"SessionStart", "PreInvocation", "PostInvocation", "Stop"}
RETIRED_TOOL_NAMES = ("view_file", "write_to_file", "replace_file_content")
MANIFEST_NAMES = {"skills.json", "rules.json", "agents.json", "plugins.json"}

_PS_UTF8_BOM_RE = re.compile(
    r"\b(?:Set-Content|Out-File)\b[^\r\n;]*?-Encoding\s+['\"]?UTF8['\"]?(?!\w)",
    re.IGNORECASE,
)
_PS_SENSITIVE_EXT_RE = re.compile(r"\.(?:json|toml|md|cfg|bbmodel)\b|\.agents[\\/]", re.IGNORECASE)


def emit(obj: dict) -> None:
    sys.stdout.write(json.dumps(obj, ensure_ascii=False) + "\n")
    sys.stdout.flush()


def resolve_workspace_root(payload: dict) -> str:
    cwd = payload.get("cwd")
    if isinstance(cwd, str) and cwd.strip():
        return cwd.strip()
    wps = payload.get("workspacePaths")
    if isinstance(wps, list) and wps and isinstance(wps[0], str) and wps[0].strip():
        return wps[0].strip()
    return ROOT


def resolve_target_path(raw_path: str, payload: dict) -> str:
    if os.path.isabs(raw_path):
        return os.path.normpath(raw_path)
    return os.path.normpath(os.path.join(resolve_workspace_root(payload), raw_path))


def validate_hooks_schema(parsed, label: str) -> str | None:
    if not isinstance(parsed, dict):
        return f"{label} root must be a JSON object mapping hook names to event configs."
    for hook_name, spec in parsed.items():
        if not isinstance(spec, dict):
            return f"{label}: hook '{hook_name}' must map to a JSON object."
        for key, val in spec.items():
            if key == "enabled":
                if not isinstance(val, bool):
                    return f"{label}: '{hook_name}.enabled' must be a boolean."
                continue
            if key not in VALID_HOOK_EVENTS:
                return f"{label}: unknown hook event '{key}' in '{hook_name}'. Allowed: {sorted(VALID_HOOK_EVENTS)}."
            if not isinstance(val, list):
                return f"{label}: '{hook_name}.{key}' must be a JSON array."
            if key in GROUPED_HOOK_EVENTS:
                for idx, grp in enumerate(val):
                    if not isinstance(grp, dict) or "matcher" not in grp or "hooks" not in grp:
                        return f"{label}: '{hook_name}.{key}[{idx}]' must contain 'matcher' and 'hooks'."
                    matcher = grp.get("matcher")
                    if not isinstance(matcher, str):
                        return f"{label}: '{hook_name}.{key}[{idx}].matcher' must be a string."
                    for retired in RETIRED_TOOL_NAMES:
                        if re.search(rf"\b{retired}\b", matcher):
                            return (
                                f"{label}: '{hook_name}.{key}[{idx}].matcher' uses retired tool name '{retired}'; "
                                "use active names (read_file, write_file, edit_file)."
                            )
                    handlers = grp.get("hooks")
                    if not isinstance(handlers, list) or not handlers:
                        return f"{label}: '{hook_name}.{key}[{idx}].hooks' must be a non-empty array."
                    for h_idx, h in enumerate(handlers):
                        if not isinstance(h, dict) or not isinstance(h.get("command"), str) or not h["command"].strip():
                            return f"{label}: '{hook_name}.{key}[{idx}].hooks[{h_idx}]' requires a non-empty 'command'."
            elif key in FLAT_HOOK_EVENTS:
                for h_idx, h in enumerate(val):
                    if not isinstance(h, dict) or "hooks" in h:
                        return f"{label}: '{hook_name}.{key}[{h_idx}]' uses flat handler structure (no 'matcher'/'hooks' wrapper)."
                    if not isinstance(h.get("command"), str) or not h["command"].strip():
                        return f"{label}: '{hook_name}.{key}[{h_idx}]' requires a non-empty 'command'."
    return None


def validate_discovery_manifest_schema(parsed, label: str) -> str | None:
    if not isinstance(parsed, dict):
        return f"{label} root must be a JSON object."
    allowed_top = {"entries", "inherits", "exclude"}
    unknown = set(parsed.keys()) - allowed_top
    if unknown:
        return f"{label}: unknown top-level keys {sorted(unknown)}. Allowed: {sorted(allowed_top)}."
    for list_key in ("entries", "inherits"):
        items = parsed.get(list_key)
        if items is None:
            continue
        if not isinstance(items, list):
            return f"{label}: '{list_key}' must be an array."
        for idx, item in enumerate(items):
            if not isinstance(item, dict) or not isinstance(item.get("path"), str) or not item["path"].strip():
                return f"{label}: '{list_key}[{idx}]' requires a non-empty string 'path'."
            if item["path"].startswith("~"):
                return f"{label}: '{list_key}[{idx}].path' starts with '~', which Antigravity manifests do not expand; use relative or absolute path."
            for filt_key in ("include_only", "exclude"):
                flt = item.get(filt_key)
                if flt is not None:
                    if not isinstance(flt, list) or any(not isinstance(x, str) for x in flt):
                        return f"{label}: '{list_key}[{idx}].{filt_key}' must be an array of strings."
                    if any("*" in x for x in flt):
                        return f"{label}: wildcards ('*') are not supported in '{list_key}[{idx}].{filt_key}'."
    top_ex = parsed.get("exclude")
    if top_ex is not None:
        if not isinstance(top_ex, list) or any(not isinstance(x, str) for x in top_ex):
            return f"{label}: 'exclude' must be an array of strings."
        if any("*" in x for x in top_ex):
            return f"{label}: wildcards ('*') are not supported in 'exclude'."
    return None


GEOS_64_ALLOWLIST = (
    "/assets/swampwanderer/geo/entity/forgotten_swamp_wanderer.geo.json",
)


def validate_geckolib_128_uv(parsed, label: str, expected_sz: int = 128) -> str | None:
    if not isinstance(parsed, dict):
        return f"{label}: geometry root must be a JSON object."
    geos = parsed.get("minecraft:geometry")
    if not isinstance(geos, list) or not geos:
        return None
    g0 = geos[0] if isinstance(geos[0], dict) else {}
    desc = g0.get("description") if isinstance(g0.get("description"), dict) else {}
    tw, th = desc.get("texture_width"), desc.get("texture_height")
    if (tw, th) != (expected_sz, expected_sz):
        return f"{label}: expected texture_width/height {expected_sz}x{expected_sz}, got {tw}x{th}."
    for bone in g0.get("bones") or []:
        if not isinstance(bone, dict):
            continue
        for cube in bone.get("cubes") or []:
            if not isinstance(cube, dict):
                continue
            uv_obj = cube.get("uv")
            if isinstance(uv_obj, dict):
                for face_name, fd in uv_obj.items():
                    if not isinstance(fd, dict) or "uv" not in fd or "uv_size" not in fd:
                        continue
                    u, v = fd["uv"]
                    su, sv = fd["uv_size"]
                    if not (0 <= min(u, u + su) <= max(u, u + su) <= expected_sz):
                        return f"{label}: bone '{bone.get('name')}' face '{face_name}' U out of [0, {expected_sz}]: uv={u}, size={su}."
                    if not (0 <= min(v, v + sv) <= max(v, v + sv) <= expected_sz):
                        return f"{label}: bone '{bone.get('name')}' face '{face_name}' V out of [0, {expected_sz}]: uv={v}, size={sv}."
    return None


def validate_json_content(text: str, resolved_path: str, display_path: str) -> str | None:
    if text.startswith("\ufeff"):
        return f"UTF-8 BOM (EF BB BF) is forbidden in {display_path}; save as UTF-8 without BOM."
    try:
        parsed = json.loads(text)
    except json.JSONDecodeError as ex:
        return f"Invalid JSON in {display_path}: {ex}"

    norm = resolved_path.replace("\\", "/").lower()
    base = os.path.basename(norm)
    if norm.endswith("/.agents/hooks.json") or norm == ".agents/hooks.json":
        return validate_hooks_schema(parsed, display_path)
    if "/.agents/" in norm and base in MANIFEST_NAMES:
        return validate_discovery_manifest_schema(parsed, display_path)
    if norm.endswith(".geo.json") and "/assets/swampwanderer/geo/" in norm:
        expected_sz = 64 if any(norm.endswith(s) for s in GEOS_64_ALLOWLIST) else 128
        return validate_geckolib_128_uv(parsed, display_path, expected_sz=expected_sz)
    return None


def read_existing_utf8(resolved_path: str) -> tuple[str | None, str | None]:
    if not os.path.exists(resolved_path):
        return None, None
    try:
        with open(resolved_path, "rb") as f:
            raw = f.read()
    except OSError as ex:
        return None, f"Could not read existing file '{resolved_path}': {ex}"
    if raw.startswith(b"\xef\xbb\xbf"):
        return "\ufeff" + raw[3:].decode("utf-8", errors="replace"), None
    try:
        return raw.decode("utf-8"), None
    except UnicodeDecodeError as ex:
        return None, f"Existing file '{resolved_path}' is not valid UTF-8: {ex}"


def simulate_edits(existing: str, edits: list) -> tuple[str, list[str], str | None]:
    """Locate every {Target, Replacement} span against existing text, reject overlaps, and splice in one pass."""
    spans: list[tuple[int, int, str]] = []
    missing: list[str] = []
    for ed in edits:
        if not isinstance(ed, dict):
            continue
        target = ed.get("Target")
        replacement = ed.get("Replacement")
        if not isinstance(target, str) or not isinstance(replacement, str):
            continue
        if target == "":
            missing.append(target)
            continue
        start = 0
        found = False
        while True:
            idx = existing.find(target, start)
            if idx == -1:
                break
            found = True
            spans.append((idx, idx + len(target), replacement))
            start = idx + len(target)
        if not found:
            missing.append(target)

    if not spans:
        return existing, missing, None

    spans.sort(key=lambda sp: (sp[0], sp[1]))
    for idx in range(1, len(spans)):
        prev_start, prev_end, _ = spans[idx - 1]
        cur_start, cur_end, _ = spans[idx]
        if cur_start < prev_end:
            return (
                existing,
                missing,
                f"Overlapping edit spans [{prev_start}:{prev_end}] and [{cur_start}:{cur_end}].",
            )

    parts: list[str] = []
    cursor = 0
    for start, end, replacement in spans:
        parts.append(existing[cursor:start])
        parts.append(replacement)
        cursor = end
    parts.append(existing[cursor:])
    return "".join(parts), missing, None


def handle_pre_tool_use(payload: dict) -> None:
    call = payload.get("toolCall") if isinstance(payload.get("toolCall"), dict) else {}
    name = call.get("name") or ""
    args = call.get("args") if isinstance(call.get("args"), dict) else {}

    if name == "run_command":
        cmd = str(args.get("CommandLine") or "")
        if _PS_UTF8_BOM_RE.search(cmd) and _PS_SENSITIVE_EXT_RE.search(cmd):
            reason = (
                "Blocked PowerShell '-Encoding UTF8' write to config/JSON/Markdown: Windows PowerShell 5.1 "
                "prepends UTF-8 BOM (EF BB BF). Use write_file/edit_file or Python encoding='utf-8'."
            )
            log_hook_event("DENY", "PreToolUse", "deny", reason, payload, {"command": cmd[:200]})
            emit({"decision": "deny", "reason": reason})
            return

        log_hook_event("ALLOW", "PreToolUse", "allow", "", payload)
        emit({"decision": "allow"})
        return

    if name not in ("write_file", "edit_file"):
        log_hook_event("ALLOW", "PreToolUse", "allow", "", payload)
        emit({"decision": "allow"})
        return

    raw_path = str(args.get("Path") or args.get("path") or "").strip()
    if not raw_path or not raw_path.lower().endswith((".json", ".bbmodel")):
        log_hook_event("ALLOW", "PreToolUse", "allow", "", payload)
        emit({"decision": "allow"})
        return

    resolved_path = resolve_target_path(raw_path, payload)

    if name == "write_file":
        content = args.get("Content")
        if not isinstance(content, str):
            log_hook_event("ALLOW", "PreToolUse", "allow", "", payload)
            emit({"decision": "allow"})
            return
        if args.get("Append"):
            existing, read_err = read_existing_utf8(resolved_path)
            if read_err:
                log_hook_event("ASK", "PreToolUse", "ask", read_err, payload, {"path": raw_path})
                emit({"decision": "ask", "reason": read_err})
                return
            text = (existing or "") + content
        else:
            text = content
    else:  # edit_file
        existing, read_err = read_existing_utf8(resolved_path)
        if read_err:
            log_hook_event("ASK", "PreToolUse", "ask", read_err, payload, {"path": raw_path})
            emit({"decision": "ask", "reason": read_err})
            return
        if existing is None:
            log_hook_event("WARN", "PreToolUse", "allow", f"Target JSON file does not exist yet: {raw_path}", payload)
            emit({"decision": "allow"})
            return
        edits = args.get("Edits")
        if edits is None:
            target = args.get("Target")
            replacement = args.get("Replacement")
            if not isinstance(target, str) or not isinstance(replacement, str):
                log_hook_event("ALLOW", "PreToolUse", "allow", "", payload)
                emit({"decision": "allow"})
                return
            edits = [{"Target": target, "Replacement": replacement}]
        elif not isinstance(edits, list):
            reason = f"Invalid 'Edits' argument type for {raw_path}: expected array."
            log_hook_event("DENY", "PreToolUse", "deny", reason, payload, {"path": raw_path})
            emit({"decision": "deny", "reason": reason})
            return

        text, missing, overlap_err = simulate_edits(existing, edits)
        if overlap_err:
            reason = f"Invalid 'Edits' for {raw_path}: {overlap_err}"
            log_hook_event("DENY", "PreToolUse", "deny", reason, payload, {"path": raw_path})
            emit({"decision": "deny", "reason": reason})
            return
        if missing:
            log_hook_event("WARN", "PreToolUse", "allow", f"Edit target not found in {raw_path}; deferring to edit_file error.", payload)

    err = validate_json_content(text, resolved_path, raw_path)
    if err:
        log_hook_event("DENY", "PreToolUse", "deny", err, payload, {"path": raw_path})
        emit({"decision": "deny", "reason": err})
        return

    log_hook_event("ALLOW", "PreToolUse", "allow", "", payload, {"path": raw_path})
    emit({"decision": "allow"})


def handle_post_tool_use(payload: dict) -> None:
    err = str(payload.get("error") or "").strip()
    result = str(payload.get("result") or "")
    non_zero_cmd = (
        "Command exited with code " in result
        and "Command exited with code 0." not in result
    )
    if err or non_zero_cmd:
        summary = err if err else result.splitlines()[0][:200]
        log_hook_event("WARN", "PostToolUse", "observed_error", summary, payload)
    else:
        log_hook_event("ALLOW", "PostToolUse", "ok", "", payload)
    emit({})


def handle_stop(payload: dict) -> None:
    # Prevent infinite continuation loops and skip non-normal / non-idle stops (official hooks.md contract).
    if (
        payload.get("continuationActive")
        or not payload.get("fullyIdle", True)
        or payload.get("terminationReason") != "NO_TOOL_CALL"
    ):
        log_hook_event("ALLOW", "Stop", "allow", "skipped (continuationActive/not idle/non-normal stop)", payload)
        emit({"decision": "allow"})
        return

    ws_root = resolve_workspace_root(payload)
    candidates = [os.path.join(ws_root, ".agents", "hooks.json")]

    try:
        proc = subprocess.run(
            ["git", "status", "--porcelain", "-uall"],
            cwd=ws_root,
            capture_output=True,
            text=True,
            timeout=2,
        )
        if proc.returncode == 0:
            changed_assets = []
            for line in proc.stdout.splitlines():
                if len(line) < 4:
                    continue
                rel = line[3:].strip().strip('"')
                if " -> " in rel:
                    rel = rel.split(" -> ", 1)[1].strip('"')
                if rel.lower().endswith((".json", ".bbmodel")) and not rel.lower().startswith(("build/", "archive/")):
                    changed_assets.append(os.path.join(ws_root, rel))
            candidates.extend(changed_assets[:60])
    except Exception as ex:
        log_hook_event("WARN", "Stop", "allow", f"git status skipped in Stop hook: {ex}", payload)

    seen = set()
    for fpath in candidates:
        norm_f = os.path.normpath(fpath)
        if norm_f in seen or not os.path.isfile(norm_f):
            continue
        seen.add(norm_f)
        txt, read_err = read_existing_utf8(norm_f)
        rel_disp = os.path.relpath(norm_f, ws_root).replace("\\", "/")
        problem = read_err or (validate_json_content(txt, norm_f, rel_disp) if txt is not None else None)
        if problem:
            reason = f"Pre-completion integrity check failed: {problem}"
            log_hook_event("STOP_CONTINUE", "Stop", "continue", reason, payload, {"path": rel_disp})
            emit({"decision": "continue", "reason": reason})
            return

    log_hook_event("ALLOW", "Stop", "allow", "", payload)
    emit({"decision": "allow"})


def main() -> None:
    event_name = "PreToolUse"
    payload = {}
    try:
        raw = sys.stdin.read().strip()
        if raw:
            parsed = json.loads(raw)
            if isinstance(parsed, dict):
                payload = parsed
                event_name = str(payload.get("hookEventName") or "PreToolUse")

        if event_name == "PreToolUse":
            handle_pre_tool_use(payload)
        elif event_name == "PostToolUse":
            handle_post_tool_use(payload)
        elif event_name == "Stop":
            handle_stop(payload)
        else:
            log_hook_event("ALLOW", event_name, "noop", "", payload)
            emit({})
    except Exception as ex:
        # Never exit non-zero or print raw tracebacks to stdout.
        log_hook_event("ERROR", event_name, "fallback_safe", f"Unhandled hook exception: {ex}", payload)
        if event_name == "PostToolUse":
            emit({})
        elif event_name == "PreToolUse":
            emit({"decision": "ask", "reason": f"Hook validation error (requires confirmation): {ex}"})
        elif event_name == "Stop":
            emit({"decision": "allow"})
        else:
            emit({})


if __name__ == "__main__":
    main()
