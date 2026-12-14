import contextlib
import io
import json
import os
import re
import shlex
import struct
import sys
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from unittest import mock

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

import build_refactor
import log_utils
import package_refactor
import validate_json_hook

ROOT = Path(log_utils.ROOT)
_FMT_PLACEHOLDER_RE = re.compile(
    r"%(?:\d+\$)?[-#+0,(]*(?:\d+)?(?:\.\d+)?[sSdfoxXeEgGaAcCbBhH]"
)


def extract_format_placeholders(text: str) -> list[str]:
    """Extract Java/Minecraft format placeholders while ignoring '%%' and literal percentages like '10%'."""
    return _FMT_PLACEHOLDER_RE.findall(text.replace("%%", ""))


def build_synthetic_class(fields: list[tuple[int, str, str]]) -> tuple[bytes, dict[str, int]]:
    """Build a minimal JVM .class binary with constant pool, class header, and fields; return (bytes, flag_offsets)."""
    utf8_strings: list[str] = []
    str_to_idx: dict[str, int] = {}

    def add_utf8(val: str) -> int:
        if val not in str_to_idx:
            utf8_strings.append(val)
            str_to_idx[val] = len(utf8_strings)
        return str_to_idx[val]

    this_name_idx = add_utf8("com/example/Synthetic")
    super_name_idx = add_utf8("java/lang/Object")
    field_specs = [(flags, add_utf8(name), add_utf8(desc), name) for flags, name, desc in fields]

    this_class_idx = len(utf8_strings) + 1
    super_class_idx = len(utf8_strings) + 2
    cp_count = super_class_idx + 1

    buf = bytearray()
    buf.extend(struct.pack(">IHHH", 0xCAFEBABE, 0, 65, cp_count))
    for s in utf8_strings:
        raw = s.encode("utf-8")
        buf.extend(struct.pack(">BH", 1, len(raw)))
        buf.extend(raw)
    buf.extend(struct.pack(">BH", 7, this_name_idx))
    buf.extend(struct.pack(">BH", 7, super_name_idx))

    # access_flags (ACC_PUBLIC), this_class, super_class, interfaces_count=0
    buf.extend(struct.pack(">HHHH", 0x0021, this_class_idx, super_class_idx, 0))
    buf.extend(struct.pack(">H", len(field_specs)))

    flag_offsets: dict[str, int] = {}
    for flags, name_idx, desc_idx, name in field_specs:
        flag_offsets[name] = len(buf)
        buf.extend(struct.pack(">HHHH", flags, name_idx, desc_idx, 0))

    # methods_count=0, attributes_count=0
    buf.extend(struct.pack(">HH", 0, 0))
    return bytes(buf), flag_offsets


def run_pre_tool_use(payload: dict) -> dict:
    stdout_buf = io.StringIO()
    with contextlib.redirect_stdout(stdout_buf), mock.patch.object(validate_json_hook, "log_hook_event"):
        validate_json_hook.handle_pre_tool_use(payload)
    return json.loads(stdout_buf.getvalue().strip())


class ValidateJsonHookTests(unittest.TestCase):
    def test_edits_non_overlapping_splice_against_original_text(self) -> None:
        existing = '{"a": "b_token", "b": "b_token"}'
        # Edit 1 introduces "c_token"; Edit 2 targets "b_token".
        # Sequential replacement would corrupt or mis-order; span splicing must use original offsets only.
        edits = [
            {"Target": '"a": "b_token"', "Replacement": '"a": "c_token"'},
            {"Target": '"b": "b_token"', "Replacement": '"b": "d_token"'},
        ]
        result, missing, overlap_err = validate_json_hook.simulate_edits(existing, edits)
        self.assertIsNone(overlap_err)
        self.assertEqual(missing, [])
        self.assertEqual(result, '{"a": "c_token", "b": "d_token"}')

        # Also verify an edit whose Replacement contains a later edit's Target does NOT get re-replaced.
        edits_chain = [
            {"Target": '"a": "b_token"', "Replacement": '"a": "x", "b": "b_token"'},
            {"Target": '"b": "b_token"', "Replacement": '"b": "y"'},
        ]
        chained, missing2, overlap2 = validate_json_hook.simulate_edits(existing, edits_chain)
        self.assertIsNone(overlap2)
        self.assertEqual(missing2, [])
        self.assertEqual(chained, '{"a": "x", "b": "b_token", "b": "y"}')

    def test_edits_multiple_occurrences_and_overlap_rejection(self) -> None:
        existing = '{"x": 1, "y": 1}'
        result, missing, overlap_err = validate_json_hook.simulate_edits(
            existing, [{"Target": "1", "Replacement": "2"}]
        )
        self.assertIsNone(overlap_err)
        self.assertEqual(missing, [])
        self.assertEqual(result, '{"x": 2, "y": 2}')

        _, _, overlap_err2 = validate_json_hook.simulate_edits(
            existing,
            [
                {"Target": '"x": 1', "Replacement": '"x": 2'},
                {"Target": '1, "y"', "Replacement": '9, "y"'},
            ],
        )
        self.assertIsNotNone(overlap_err2)

    def test_utf8_bom_rejected_on_json_write(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            target = os.path.join(tmpdir, "sample.json")
            decision = run_pre_tool_use(
                {
                    "hookEventName": "PreToolUse",
                    "cwd": tmpdir,
                    "toolCall": {
                        "name": "write_file",
                        "args": {"Path": target, "Content": '\ufeff{"ok": true}'},
                    },
                }
            )
        self.assertEqual(decision.get("decision"), "deny")
        self.assertIn("BOM", decision.get("reason", ""))

    def test_geckolib_128_uv_bounds(self) -> None:
        valid_geo = {
            "format_version": "1.12.0",
            "minecraft:geometry": [
                {
                    "description": {"identifier": "geometry.test", "texture_width": 128, "texture_height": 128},
                    "bones": [
                        {
                            "name": "body",
                            "cubes": [
                                {
                                    "uv": {
                                        "north": {"uv": [0, 0], "uv_size": [64, 64]},
                                        "south": {"uv": [64, 64], "uv_size": [64, 64]},
                                    }
                                }
                            ],
                        }
                    ],
                }
            ],
        }
        geo_path = str(ROOT / "src/main/resources/assets/swampwanderer/geo/item/test.geo.json")
        self.assertIsNone(validate_json_hook.validate_json_content(json.dumps(valid_geo), geo_path, "test.geo.json"))

        bad_uv_geo = json.loads(json.dumps(valid_geo))
        bad_uv_geo["minecraft:geometry"][0]["bones"][0]["cubes"][0]["uv"]["north"] = {
            "uv": [120, 0],
            "uv_size": [16, 16],
        }
        err = validate_json_hook.validate_json_content(json.dumps(bad_uv_geo), geo_path, "test.geo.json")
        self.assertIsNotNone(err)
        self.assertIn("128", err)

        bad_dim_geo = json.loads(json.dumps(valid_geo))
        bad_dim_geo["minecraft:geometry"][0]["description"]["texture_width"] = 64
        err_dim = validate_json_hook.validate_json_content(json.dumps(bad_dim_geo), geo_path, "test.geo.json")
        self.assertIsNotNone(err_dim)
        self.assertIn("128x128", err_dim)

    def test_hooks_json_validity_and_script_paths(self) -> None:
        hooks_path = ROOT / ".agents" / "hooks.json"
        raw = hooks_path.read_bytes()
        self.assertFalse(raw.startswith(b"\xef\xbb\xbf"), ".agents/hooks.json must not have UTF-8 BOM")
        parsed = json.loads(raw.decode("utf-8"))
        self.assertIsNone(validate_json_hook.validate_hooks_schema(parsed, ".agents/hooks.json"))

        agents_dir = hooks_path.parent
        for hook_name, spec in parsed.items():
            for event_name, entries in spec.items():
                if event_name == "enabled":
                    continue
                handlers = []
                if event_name in validate_json_hook.GROUPED_HOOK_EVENTS:
                    for grp in entries:
                        handlers.extend(grp["hooks"])
                else:
                    handlers.extend(entries)
                for h in handlers:
                    self.assertGreaterEqual(
                        h.get("timeout", 0), 10, f"{hook_name}.{event_name} handler timeout must be >= 10"
                    )
                    tokens = shlex.split(h["command"], posix=False)
                    script_tokens = [t for t in tokens if t.lower().endswith(".py")]
                    self.assertTrue(script_tokens, f"No .py script referenced in {h['command']}")
                    for st in script_tokens:
                        resolved = (agents_dir / st).resolve()
                        self.assertTrue(resolved.is_file(), f"Missing hook script: {resolved}")

    def test_powershell_set_content_utf8_denied(self) -> None:
        decision = run_pre_tool_use(
            {
                "hookEventName": "PreToolUse",
                "toolCall": {
                    "name": "run_command",
                    "args": {"CommandLine": "Set-Content -Path foo.json -Value '{}' -Encoding UTF8"},
                },
            }
        )
        self.assertEqual(decision.get("decision"), "deny")

        allowed = run_pre_tool_use(
            {
                "hookEventName": "PreToolUse",
                "toolCall": {
                    "name": "run_command",
                    "args": {"CommandLine": "python scripts/test_checks.py"},
                },
            }
        )
        self.assertEqual(allowed.get("decision"), "allow")

    def test_main_exception_returns_ask_for_pre_tool_use(self) -> None:
        stdout_buf = io.StringIO()
        stdin_buf = io.StringIO('{"hookEventName": "PreToolUse"}')
        with (
            mock.patch.object(sys, "stdin", stdin_buf),
            mock.patch.object(validate_json_hook, "handle_pre_tool_use", side_effect=RuntimeError("boom")),
            mock.patch.object(validate_json_hook, "log_hook_event"),
            contextlib.redirect_stdout(stdout_buf),
        ):
            validate_json_hook.main()
        out = json.loads(stdout_buf.getvalue().strip())
        self.assertEqual(out.get("decision"), "ask")
        self.assertIn("boom", out.get("reason", ""))

    def test_stop_hook_filters_json_and_bbmodel_before_slicing_60(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            bad_bbmodel = Path(tmpdir) / "assets" / "late_model.bbmodel"
            bad_bbmodel.parent.mkdir(parents=True, exist_ok=True)
            bad_bbmodel.write_text("{broken json", encoding="utf-8")

            porcelain_lines = [f" M src/File{i}.java" for i in range(65)]
            porcelain_lines.append("?? assets/late_model.bbmodel")
            fake_proc = mock.Mock(returncode=0, stdout="\n".join(porcelain_lines) + "\n")

            stdout_buf = io.StringIO()
            with (
                mock.patch.object(validate_json_hook.subprocess, "run", return_value=fake_proc) as run_mock,
                mock.patch.object(validate_json_hook, "log_hook_event"),
                contextlib.redirect_stdout(stdout_buf),
            ):
                validate_json_hook.handle_stop(
                    {
                        "hookEventName": "Stop",
                        "cwd": tmpdir,
                        "continuationActive": False,
                        "fullyIdle": True,
                        "terminationReason": "NO_TOOL_CALL",
                    }
                )
            run_mock.assert_called_once()
            self.assertEqual(run_mock.call_args.args[0], ["git", "status", "--porcelain", "-uall"])
            out = json.loads(stdout_buf.getvalue().strip())
            self.assertEqual(out.get("decision"), "continue")
            self.assertIn("late_model.bbmodel", out.get("reason", ""))


class BuildAndPathTests(unittest.TestCase):
    def test_patch_class_field_flags(self) -> None:
        raw_cls, offsets = build_synthetic_class(
            [
                (0x0002, "x", "I"),          # ACC_PRIVATE
                (0x0014, "leftPos", "I"),    # ACC_PROTECTED | ACC_FINAL
                (0x0002, "untouched", "I"),  # ACC_PRIVATE
            ]
        )
        patched = build_refactor._patch_class_field_flags(
            raw_cls,
            {
                "x": (0x0016, 0x0001),
                "leftPos": (0x0006, 0x0001),
            },
        )
        self.assertEqual(struct.unpack_from(">H", patched, offsets["x"])[0], 0x0001)
        # ACC_FINAL (0x0010) preserved when clear_mask is 0x0006, ACC_PROTECTED cleared, ACC_PUBLIC set
        self.assertEqual(struct.unpack_from(">H", patched, offsets["leftPos"])[0], 0x0011)
        self.assertEqual(struct.unpack_from(">H", patched, offsets["untouched"])[0], 0x0002)

    def test_resolve_configured_path_remaps_when_legacy_missing(self) -> None:
        fake_home = Path("/tmp/test_home")
        orig_exists = Path.exists

        def fake_exists(self_path: Path) -> bool:
            if str(self_path).replace("\\", "/").lower() == "c:/users/max":
                return False
            return orig_exists(self_path)

        with mock.patch.object(Path, "home", return_value=fake_home), mock.patch.object(Path, "exists", fake_exists):
            resolved = log_utils.resolve_configured_path(r"C:\Users\Max\AppData\Roaming\PrismLauncher")
            self.assertEqual(resolved, fake_home / "AppData/Roaming/PrismLauncher")

            # Must not falsely remap C:/Users/Maxine
            unrelated = log_utils.resolve_configured_path("C:/Users/Maxine/file.jar")
            self.assertEqual(unrelated, Path("C:/Users/Maxine/file.jar"))

    def test_deploy_jar_fails_when_zero_targets_succeed(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            jar_path = os.path.join(tmpdir, "mod.jar")
            with open(jar_path, "wb") as f:
                f.write(b"fake-jar")
            cfg = {
                "deploy_targets": [os.path.join(tmpdir, "missing_dir", "mod.jar")],
                "modpack_zip": os.path.join(tmpdir, "missing.zip"),
                "modpack_zip_entry": "mods/mod.jar",
            }
            with mock.patch.object(package_refactor.log, "warn"), mock.patch.object(package_refactor.log, "error"):
                with self.assertRaises(SystemExit) as ctx:
                    package_refactor.deploy_jar(cfg, jar_path, b"fake-jar", skip_zip=False)
            self.assertEqual(ctx.exception.code, log_utils.EXIT_DEPLOY_ERROR)


class LangParityTests(unittest.TestCase):
    def test_placeholder_extractor_ignores_literal_percents(self) -> None:
        self.assertEqual(extract_format_placeholders("+10% Damage against Poisoned targets"), [])
        self.assertEqual(extract_format_placeholders("+10% faster and 100%% ready"), [])
        self.assertEqual(extract_format_placeholders("Hit %1$s for %2$d (%.1f%%)"), ["%1$s", "%2$d", "%.1f"])

    def test_en_us_and_uk_ua_key_and_placeholder_parity(self) -> None:
        lang_dir = ROOT / "src" / "main" / "resources" / "assets" / "swampwanderer" / "lang"
        en_raw = (lang_dir / "en_us.json").read_bytes()
        uk_raw = (lang_dir / "uk_ua.json").read_bytes()
        self.assertFalse(en_raw.startswith(b"\xef\xbb\xbf"), "en_us.json must not have UTF-8 BOM")
        self.assertFalse(uk_raw.startswith(b"\xef\xbb\xbf"), "uk_ua.json must not have UTF-8 BOM")

        en_data = json.loads(en_raw.decode("utf-8"))
        uk_data = json.loads(uk_raw.decode("utf-8"))
        self.assertIsInstance(en_data, dict)
        self.assertIsInstance(uk_data, dict)

        en_keys = set(en_data.keys())
        uk_keys = set(uk_data.keys())
        missing_in_uk = sorted(en_keys - uk_keys)
        extra_in_uk = sorted(uk_keys - en_keys)
        self.assertEqual(
            en_keys,
            uk_keys,
            f"Lang key mismatch. Missing in uk_ua: {missing_in_uk}; Extra in uk_ua: {extra_in_uk}",
        )

        mismatches = []
        for k in sorted(en_keys):
            en_ph = Counter(extract_format_placeholders(str(en_data[k])))
            uk_ph = Counter(extract_format_placeholders(str(uk_data[k])))
            if en_ph != uk_ph:
                mismatches.append((k, dict(en_ph), dict(uk_ph)))
        self.assertEqual(mismatches, [], f"Format placeholder mismatches: {mismatches}")


if __name__ == "__main__":
    unittest.main(verbosity=2)
