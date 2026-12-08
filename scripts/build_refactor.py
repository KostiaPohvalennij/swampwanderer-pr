import json
import os
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS_DIR = os.path.join(ROOT, "scripts")
CFG = json.load(open(os.path.join(SCRIPTS_DIR, "project_config.json"), encoding="utf-8"))

src_root = os.path.join(ROOT, "src", "main", "java")
out_dir = os.path.join(ROOT, "build", "classes")
if os.path.exists(out_dir):
    shutil.rmtree(out_dir)
os.makedirs(out_dir, exist_ok=True)

cp_file = os.path.join(SCRIPTS_DIR, "javac_classpath.txt")
cp_entries = [
    CFG["neoforge_client_jar"],
    CFG["neoforge_universal_jar"],
]
with open(cp_file, encoding="utf-8") as f:
    for line in f:
        p = line.strip()
        if p and p not in cp_entries:
            cp_entries.append(p)

missing_cp = [p for p in cp_entries if not os.path.isfile(p)]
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
