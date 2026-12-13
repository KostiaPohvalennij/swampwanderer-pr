# Coordinate, UV & Rig Reference (`swampwanderer`)

## 1. GeckoLib `.geo.json` vs Blockbench `.bbmodel` Axes

`scripts/export_to_blockbench.py` converts Bedrock/GeckoLib entity geometry (`format_version: 1.12.0`) to Blockbench `5.0` free/modded format as follows:

| Property | GeckoLib (`.geo.json`) | Blockbench (`.bbmodel`) |
| :--- | :--- | :--- |
| **Cube bounds** | `origin: [ox, oy, oz]`, `size: [sx, sy, sz]` | `from: [-ox - sx, oy, oz]`, `to: [-ox, oy + sy, oz + sz]` |
| **Bone / Cube pivot** | `pivot: [px, py, pz]` | `origin: [-px, py, pz]` |
| **Rest / Anim rotation** | `[rx, ry, rz]` | `[-rx, -ry, rz]` |
| **Anim position** | `[dx, dy, dz]` | `[-dx, dy, dz]` |
| **Per-face UV** | `{"uv": [u, v], "uv_size": [su, sv]}` | `"uv": [u, v, u + su, v + sv]` |

- On `"north"` (`-Z` front face) in Blockbench: `u1` maps to the viewer's left (`+X` in Blockbench) and `u2` maps to the viewer's right (`-X` in Blockbench).
- On alpha-cutout wings (`queen_bee`): verify via 4-connected BFS flood-fill from the inner wing root (`x <= 3`) + single-pixel spur pruning (`neighbors <= 1`) so burned/ragged edges never leave detached floating pixels in mid-air.

## 2. Active `128×128` Models in `swampwanderer`

All 6 GeckoLib geometries are dynamically verified by `scripts/verify_128_jar.py` and `PreToolUse` / `Stop` hooks for `128×128` resolution and `[0, 128]` UV bounds:

| Asset ID | Geometry (`assets/swampwanderer/geo/`) | Texture (`assets/swampwanderer/textures/`) | Blockbench Project (`bbmodels/`) |
| :--- | :--- | :--- | :--- |
| **Forgotten Swamp Wanderer** | `entity/forgotten_swamp_wanderer.geo.json` | `entity/forgotten_swamp_wanderer.png` | `forgotten_swamp_wanderer_all_anims.bbmodel` |
| **Explosive Lotus Bud** | `entity/explosive_bud.geo.json` | `entity/explosive_bud.png` | `explosive_bud_all_anims.bbmodel` |
| **Queen Bee** | `entity/queen_bee.geo.json` | `entity/queen_bee.png` | `queen_bee_all_anims.bbmodel` |
| **Forgotten Crown Mask** | `item/forgotten_crown_mask.geo.json` | `item/forgotten_crown_mask.png` | — (Curios head attachment) |
| **Twin Bog-Iron Fangs (Main)** | `item/twin_bog_iron_fangs.geo.json` | `item/twin_bog_iron_fangs.png` | `twin_fangs_player_mannequin.bbmodel` |
| **Twin Bog-Iron Fangs (Offhand)** | `item/twin_bog_iron_fangs_offhand.geo.json` | `item/twin_bog_iron_fangs.png` | `twin_fangs_player_mannequin.bbmodel` |
