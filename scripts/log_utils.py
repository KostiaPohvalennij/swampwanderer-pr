import datetime
import json
import os
from pathlib import Path
import sys

EXIT_OK = 0
EXIT_COMPILE_ERROR = 1
EXIT_VERIFY_ERROR = 2
EXIT_DEPLOY_ERROR = 3

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOG_DIR = os.path.join(ROOT, "build", "logs")
HOOK_LOG_PATH = os.path.join(LOG_DIR, "hooks.jsonl")
BUILD_LOG_PATH = os.path.join(LOG_DIR, "build.log")

_HOOK_MAX_BYTES = 1_048_576   # 1 MiB
_BUILD_MAX_BYTES = 2_097_152  # 2 MiB


def resolve_configured_path(raw: str) -> Path:
    """Expand env/user vars and remap legacy C:/Users/Max prefixes if absent on this host."""
    expanded = os.path.expanduser(os.path.expandvars(raw.strip()))
    norm = expanded.replace("\\", "/")
    lower = norm.lower()
    legacy_prefix = "c:/users/max"
    if (lower == legacy_prefix or lower.startswith(legacy_prefix + "/")) and not Path("C:/Users/Max").exists():
        suffix = norm[len(legacy_prefix):].lstrip("/")
        return (Path.home() / suffix) if suffix else Path.home()
    return Path(expanded)


def _utc_iso() -> str:
    return datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="milliseconds")


def _rotate_if_needed(path: str, max_bytes: int) -> None:
    try:
        if os.path.isfile(path) and os.path.getsize(path) >= max_bytes:
            backup = path + ".1"
            if os.path.exists(backup):
                os.remove(backup)
            os.replace(path, backup)
    except OSError:
        pass


def _append_line(path: str, line: str, max_bytes: int) -> None:
    try:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        _rotate_if_needed(path, max_bytes)
        with open(path, "a", encoding="utf-8") as f:
            f.write(line + "\n")
    except OSError:
        # Never crash a hook or build step if a log file is temporarily locked on Windows.
        pass


def log_hook_event(
    level: str,
    event_name: str,
    decision: str,
    reason: str = "",
    payload: dict | None = None,
    extra: dict | None = None,
) -> None:
    """
    Logs lifecycle hook telemetry to build/logs/hooks.jsonl and diagnostics strictly to stderr.
    NEVER writes to stdout (stdout is reserved exclusively for Antigravity JSON contracts).
    """
    log_all = os.environ.get("AGY_HOOK_LOG_ALL") == "1"
    important = level in ("DENY", "ASK", "WARN", "ERROR", "STOP_CONTINUE")
    if not (important or log_all):
        return

    payload = payload or {}
    call = payload.get("toolCall") if isinstance(payload.get("toolCall"), dict) else {}
    record = {
        "ts": _utc_iso(),
        "level": level,
        "hookEventName": event_name,
        "decision": decision,
        "tool": call.get("name", ""),
        "toolCallId": call.get("id", ""),
        "stepIdx": payload.get("stepIdx"),
        "conversationId": payload.get("conversationId", ""),
        "rootConversationId": payload.get("rootConversationId", ""),
        "reason": reason,
    }
    if extra:
        record.update(extra)

    _append_line(HOOK_LOG_PATH, json.dumps(record, ensure_ascii=False), _HOOK_MAX_BYTES)

    if important:
        tool_tag = f" tool={record['tool']}" if record["tool"] else ""
        msg = f"[hook:{event_name}:{level}]{tool_tag} decision={decision}"
        if reason:
            msg += f" | {reason}"
        try:
            sys.stderr.write(msg + "\n")
            sys.stderr.flush()
        except OSError:
            pass


class BuildLogger:
    """Unified logger for build-and-deploy scripts: info -> stdout, warn/error -> stderr, all -> build.log."""

    def __init__(self, component: str):
        self.component = component

    def _record(self, level: str, msg: str) -> None:
        _append_line(BUILD_LOG_PATH, f"{_utc_iso()} [{level}] [{self.component}] {msg}", _BUILD_MAX_BYTES)

    def info(self, msg: str) -> None:
        self._record("INFO", msg)
        print(msg, flush=True)

    def warn(self, msg: str) -> None:
        self._record("WARN", msg)
        print(f"WARN [{self.component}]: {msg}", file=sys.stderr, flush=True)

    def error(self, msg: str) -> None:
        self._record("ERROR", msg)
        print(f"ERROR [{self.component}]: {msg}", file=sys.stderr, flush=True)

    def fail(self, msg: str, exit_code: int) -> None:
        self.error(msg)
        sys.exit(exit_code)
