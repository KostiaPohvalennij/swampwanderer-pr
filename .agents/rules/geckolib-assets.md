---
trigger: glob
description: Protects 128x128 GeckoLib entity/item textures, [0, 128] UV bounds, Blockbench X-axis mapping, and animation rig integrity.
globs: "**/*.geo.json, **/*.animation.json, **/*.bbmodel, **/textures/entity/*.png, **/textures/item/*.png, **/build_queen_bee_model.py, **/upgrade_lotus_128.py, **/upgrade_textures_128.py, **/export_to_blockbench.py"
---

# GeckoLib 128×128 & Blockbench Asset Invariants

1. **Стандарт `128×128`:** Усі 6 GeckoLib-геометрій проєкту (`forgotten_swamp_wanderer`, `explosive_bud`, `queen_bee`, `forgotten_crown_mask`, `twin_bog_iron_fangs`, `twin_bog_iron_fangs_offhand`) та їхні PNG-текстури зобов'язані мати `texture_width: 128`, `texture_height: 128` і координати UV строго в межах `[0, 128]` (контролюється `PreToolUse` та `Stop` хуками).
2. **Цілісність ригу та відсутність артефактів:** Корінь `root` завжди у `[0, 0, 0]` на рівні підлоги, півоти — у центрах суглобів, декоративні шари (вінок, пояс, наручі, манжети) мають `inflate` проти z-fighting, а alpha-cutout деталі (крила `queen_bee`) не повинні мати відірваних висячих пікселів. Не змінюй імена кісток або півоти вже анімованих моделей без синхронного оновлення `.animation.json`.
3. **Експорт та верифікація:** Для моделювання й експорту `.bbmodel` користуйся скілом `geckolib-blockbench-pipeline` (`python scripts/export_to_blockbench.py --help`), а після змін ресурсів перевіряй JAR через `python scripts/build_all.py --skip-zip`.
