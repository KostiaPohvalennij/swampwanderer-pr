---
name: geckolib-blockbench-pipeline
description: >-
  Builds, refines, exports, and verifies 128x128 GeckoLib entity and item models (.geo.json, .png, .animation.json)
  and Blockbench 5.0 projects (.bbmodel) in SwampWanderer using a 4-stage concept-to-3D pipeline. Use when creating
  or editing 3D boss, mob, or weapon models, painting 128x128 UV textures, or exporting .bbmodel files.
  Don't use for compiling Java sources or deploying the mod JAR to PrismLauncher (use the build-and-deploy skill instead).
---

# GeckoLib 128×128 & Blockbench Modeling Pipeline

Use this skill whenever creating, modifying, texturing, or exporting 3D models (`*.geo.json`), `128×128` textures (`*.png`), animations (`*.animation.json`), or Blockbench files (`bbmodels/*.bbmodel`).

## 4-Stage Modeling Protocol

Never generate a complex model in a single pass. Stop for visual inspection between stages when creating a new boss, mob, or weapon:

1. **Stage 1 — Orthographic Concept & Blueprint:** Establish total height in Minecraft blocks (`1 block = 16 units`, player = `28.8`, bosses = `32–64`), bone hierarchy (`root` strictly at `[0, 0, 0]` on ground level, pivots in joint centers), and a 5–7 color HEX palette.
2. **Stage 2 — Silhouette Blockout:** Place 10–15 primary cubes symmetrically around `X = 0` with `0.5–1.0` joint overlap (`inflate: 0.05–0.28` on layered armor/belts/cuffs to prevent z-fighting) and verify front/side/3-4 proportions.
3. **Stage 3 — Secondary Forms & Organic Curves:** Build horns, skirts, wings, and cloth layers from angled child groups (`10°–40°`), verifying zero clipping across animation keyframes.
4. **Stage 4 — Native `128×128` Texturing:** Paint top-down lighting gradients (`up` +15%, `down` -25%), 1–2px baked ambient occlusion in seams, crisp edge highlights, and verify zero floating stray pixels on alpha-cutout wings/foliage.

## Black-Box Scripts (`--help` First)

Run helper scripts with `--help` first instead of reading their full source into context:

```powershell
python scripts/export_to_blockbench.py --help
```

- **Export a specific model or all models to `bbmodels/*.bbmodel`:**
  ```powershell
  python scripts/export_to_blockbench.py --model queen_bee
  python scripts/export_to_blockbench.py --model all
  ```
- **Regenerate procedural boss/bud models:**
  - `python scripts/build_queen_bee_model.py` (`queen_bee.geo.json`, `queen_bee.png`, `queen_bee.animation.json`)
  - `python scripts/upgrade_lotus_128.py` (`explosive_bud` `128×128`)

## Critical Blockbench & UV Guardrails

1. **X-Axis Inversion on Export:** `export_to_blockbench.py` converts GeckoLib `+X` (`origin: [ox, oy, oz]`, `size: [sx, sy, sz]`) to Blockbench `from: [-ox - sx, oy, oz], to: [-ox, oy + sy, oz + sz]`. Always render verification previews directly from the exported `.bbmodel` coordinates so left/right and wing `u = 0..1` root-to-tip directions match Blockbench 1:1.
2. **Blockbench Live Reload Caveat:** Blockbench automatically hot-reloads external `.png` edits onto an already-open tab, **not** `.bbmodel` cube geometry or UV-size changes. Whenever cube dimensions or UVs change, instruct the user to **re-open the `.bbmodel` file** in Blockbench.
3. **Strict `[0, 128]` UV Bounds & Zero BOM:** `.agents/hooks.json` (`PreToolUse` and `Stop`) automatically blocks any `.geo.json` write whose `texture_width/height != 128` or whose face UVs fall outside `[0, 128]`.

## Reference (Read on Demand)

- Coordinate conversion formulas, rig standards, and catalog of all `128×128` project models: [coordinate-and-uv-guide.md](./references/coordinate-and-uv-guide.md)
