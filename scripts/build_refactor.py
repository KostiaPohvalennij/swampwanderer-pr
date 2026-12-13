import json
import os
import shutil
import struct
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS_DIR = os.path.join(ROOT, "scripts")
CFG = json.load(open(os.path.join(SCRIPTS_DIR, "project_config.json"), encoding="utf-8"))


def _patch_class_field_flags(data: bytes, target_fields: dict) -> bytes:
    """
    Applies compile-time AccessTransformer field visibility/finality flags directly
    to a JVM .class byte buffer so javac matches NeoForge runtime AT behavior.
    """
    pos = 8  # skip magic(4) + minor(2) + major(2)
    cp_count = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    cp = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:  # Utf8
            ln = struct.unpack_from(">H", data, pos)[0]
            pos += 2
            cp[i] = data[pos : pos + ln].decode("utf-8", errors="replace")
            pos += ln
        elif tag in (3, 4):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag == 15:
            pos += 3
        else:
            raise ValueError(f"Unknown constant pool tag {tag} at {pos - 1}")
        i += 1

    pos += 6  # access_flags, this_class, super_class
    if_count = struct.unpack_from(">H", data, pos)[0]
    pos += 2 + if_count * 2
    fields_count = struct.unpack_from(">H", data, pos)[0]
    pos += 2

    buf = bytearray(data)
    for _ in range(fields_count):
        flag_pos = pos
        flags, name_idx, _desc_idx, attr_count = struct.unpack_from(">HHHH", data, pos)
        pos += 8
        fname = cp[name_idx]
        if fname in target_fields:
            clear_mask, set_mask = target_fields[fname]
            new_flags = (flags & ~clear_mask) | set_mask
            struct.pack_into(">H", buf, flag_pos, new_flags)
        for _ in range(attr_count):
            _aname_idx, alen = struct.unpack_from(">HI", data, pos)
            pos += 6 + alen
    return bytes(buf)


def prepare_compile_at_dir(at_dir: str, neoforge_client_jar: str) -> None:
    if os.path.exists(at_dir):
        shutil.rmtree(at_dir)
    os.makedirs(at_dir, exist_ok=True)

    # 1. Compile-time-only @Nullable stub if org.jetbrains:annotations is not in Prism libraries
    stub_src = os.path.join(at_dir, "org", "jetbrains", "annotations", "Nullable.java")
    os.makedirs(os.path.dirname(stub_src), exist_ok=True)
    with open(stub_src, "w", encoding="utf-8") as f:
        f.write(
            "package org.jetbrains.annotations;\n"
            "import java.lang.annotation.*;\n"
            "@Retention(RetentionPolicy.CLASS)\n"
            "@Target({ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER, ElementType.LOCAL_VARIABLE, ElementType.TYPE_USE})\n"
            "public @interface Nullable { String value() default \"\"; }\n"
        )
    subprocess.run(["javac", "-d", at_dir, stub_src], check=True)
    os.remove(stub_src)

    # 2. Apply META-INF/accesstransformer.cfg field flags to Slot & AbstractContainerScreen
    patches = {
        "net/minecraft/world/inventory/Slot.class": {
            "x": (0x0016, 0x0001),  # clear protected/private/final, set public
            "y": (0x0016, 0x0001),
        },
        "net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.class": {
            "imageWidth": (0x0006, 0x0001),
            "imageHeight": (0x0006, 0x0001),
            "leftPos": (0x0006, 0x0001),
            "topPos": (0x0006, 0x0001),
        },
    }
    with zipfile.ZipFile(neoforge_client_jar, "r") as zf:
        for rel, fpatches in patches.items():
            patched = _patch_class_field_flags(zf.read(rel), fpatches)
            out_cls = os.path.join(at_dir, rel.replace("/", os.sep))
            os.makedirs(os.path.dirname(out_cls), exist_ok=True)
            with open(out_cls, "wb") as out_f:
                out_f.write(patched)


src_root = os.path.join(ROOT, "src", "main", "java")
out_dir = os.path.join(ROOT, "build", "classes")
if os.path.exists(out_dir):
    shutil.rmtree(out_dir)
os.makedirs(out_dir, exist_ok=True)

at_dir = os.path.join(ROOT, "build", "at_classes")
prepare_compile_at_dir(at_dir, CFG["neoforge_client_jar"])

cp_file = os.path.join(SCRIPTS_DIR, "javac_classpath.txt")
cp_entries = [
    at_dir.replace("\\", "/"),
    CFG["neoforge_client_jar"],
    CFG["neoforge_universal_jar"],
]
with open(cp_file, encoding="utf-8") as f:
    for line in f:
        p = line.strip()
        if p and p not in cp_entries:
            cp_entries.append(p)

missing_cp = [p for p in cp_entries if not os.path.exists(p)]
if missing_cp:
    print("ERROR: Missing classpath JARs:", file=sys.stderr)
    for m in missing_cp:
        print(f"  - {m}", file=sys.stderr)
    sys.exit(1)

sources = []
for r, _, fs in os.walk(src_root):
    for fn in sorted(fs):
        if fn.endswith(".java"):
            sources.append(os.path.join(r, fn).replace("\\", "/"))
sources.sort()

args_path = os.path.join(ROOT, "build", "javac_args.txt")
args = [
    "-proc:none",
    "-encoding", "UTF-8",
    "-cp", f'"{";".join(cp_entries)}"',
    "-d", f'"{out_dir.replace(os.sep, "/")}"',
] + [f'"{s}"' for s in sources]

with open(args_path, "w", encoding="utf-8") as f:
    f.write("\n".join(args) + "\n")

res = subprocess.run(["javac", f"@{args_path}"], capture_output=True, text=True)
print("JAVAC_EXIT:", res.returncode)
if res.stdout:
    print("STDOUT:\n", res.stdout)
if res.stderr:
    print("STDERR:\n", res.stderr)

if res.returncode != 0:
    sys.exit(res.returncode)

classes = []
for r, _, fs in os.walk(out_dir):
    for fn in fs:
        if fn.endswith(".class"):
            classes.append(os.path.relpath(os.path.join(r, fn), out_dir))
print(f"Compiled {len(classes)} class files from {len(sources)} Java sources.")
