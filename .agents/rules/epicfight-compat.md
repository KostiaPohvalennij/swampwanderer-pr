---
trigger: glob
description: Enforces optional runtime isolation for Epic Fight, Weapons of Miracles, Iron's Spellbooks, and JEI integrations, and protects third-party animations.
globs: "**/*Compat*.java, **/*SkillBridge*.java, **/*JeiPlugin*.java, **/*CurioRenderer*.java, **/SwampWandererMod.java, **/capabilities/**/*.json, **/animmodels/**/*.json, **/item_skins/**/*.json"
---

# Optional Mod Compatibility & Epic Fight Invariants

1. **Ізоляція опціональних залежностей:** `epicfight`, `wom`, `irons_spellbooks` та `jei` мають залишатись опціональними у `META-INF/neoforge.mods.toml`.
   - Усі прямі звернення до класів Epic Fight / WoM ізолюй у `EpicFightCompat`, `EpicFightClientCompat` та `EpicFightSkillBridge` під перевіркою `ModList.get().isLoaded("epicfight")`.
   - Інтеграцію заклять і сувоїв ізолюй у `IronsSpellbooksCompat` (`IronsSpellbooksCompat.isLoaded()`), а GUI-зони інвентарю для JEI — у `SwampJeiPlugin`.
2. **Недоторканність чужих анімацій:** Ніколи не змінюй і не перевизначай вбудовані файли `epicfight:*` або `wom:*`. Усі кастомні анімації, шари (`data/`), `item_skins` та пресет `swampwanderer:twin_fangs` мають жити виключно під простором імен `swampwanderer`.
3. **Захист портованих анімацій і швидкість:** Парні анімації `twin_fangs_*` портовані з ригу боса (`generate_twin_fangs_anims.py` заблокований `PreToolUse`-хуком без `--force`). `BASIS_ATTACK_SPEED` (~2.35f) виступає дільником швидкості атаки гравця, а living-анімації вимагають відповідних `data/*.json` масок.
