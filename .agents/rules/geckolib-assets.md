---
trigger: glob
description: Protects GeckoLib entity/item/armor textures, UV bounds matching texture_width/texture_height (128x128 or 256x256), Blockbench X-axis mapping, and animation rig integrity.
globs: "**/*.geo.json, **/*.animation.json, **/*.bbmodel, **/textures/entity/*.png, **/textures/item/*.png, **/textures/models/armor/*.png, **/export_to_blockbench.py"
---

# GeckoLib & Blockbench Asset Invariants

1. **Динамічний стандарт розмірів текстур:**
   - Стандартні предмети, 3D-броня (`17` сетів у `geo/armor/`) та звичайні сутності (`forgotten_swamp_wanderer`, `explosive_bud`, `queen_bee`, `forgotten_crown_mask`, `twin_bog_iron_fangs`, `lich_black_katana`, `lich_walker_revolver`) — `128×128`.
   - Високодеталізовані боси (напр. `lich_gunslinger_v3`) можуть використовувати `256×256`.
   - Координати UV у `*.geo.json` зобов'язані відповідати реальному розміру PNG (`[0, texture_width]` × `[0, texture_height]`). Не обмежуй `256×256` моделі правилом `128×128`.
2. **Цілісність ригу та відсутність артефактів:** Корінь `root` завжди у `[0, 0, 0]` на рівні підлоги, півоти — у центрах суглобів, декоративні шари (вінок, пояс, наручі, манжети) мають `inflate` проти z-fighting. Не змінюй імена кісток або півоти вже анімованих моделей без синхронного оновлення `.animation.json`.
3. **Робота з Blockbench MCP:** дотримуйся правила одного кроку (зроби скріншоти на світло-сірому тлі `#C2C6CC` і зупинись до підтвердження), зберігай попередні варіанти в окремі групи, не перезаписуй старі референс-файли.
4. **Перевірка після змін ресурсів:** `.\gradlew.bat build --no-daemon` + `py scripts/verify_pack.py` (у `vst`) або `python scripts/build_all.py --skip-zip` (у `javac`-профілі Макса).
