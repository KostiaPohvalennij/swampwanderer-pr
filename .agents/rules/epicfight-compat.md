---
trigger: glob
description: Enforces optional runtime isolation for Epic Fight, Weapons of Miracles, Iron's Spellbooks, JEI, and FTB Teams, protects third-party animations, and documents Epic Fight 21.17.3.1 pitfalls.
globs: "**/*Compat*.java, **/*SkillBridge*.java, **/*JeiPlugin*.java, **/*CurioRenderer*.java, **/*Combat*.java, **/SwampWandererMod.java, **/capabilities/**/*.json, **/animmodels/**/*.json, **/item_skins/**/*.json"
---

# Optional Mod Compatibility & Epic Fight Invariants

1. **Ізоляція опціональних залежностей:** `epicfight`, `wom`, `irons_spellbooks`, `jei` та `ftbteams` мають залишатись опціональними (Dedicated Server не повинен падати без них).
   - Прямі звернення до класів Epic Fight / WoM ізолюй у `EpicFightCompat`, `EpicFightClientCompat` та `EpicFightSkillBridge` під `ModList.get().isLoaded("epicfight")`.
   - Інтеграцію заклять, посохів і фоліантів ізолюй у `IronsSpellbooksCompat` (`IronsSpellbooksCompat.isLoaded()`), GUI-зони інвентарю для JEI — у `SwampJeiPlugin`, перевірку `FTB Teams` — через рефлексію у `ClassAllyHelper`.
2. **Недоторканність чужих анімацій:** Ніколи не змінюй і не перевизначай вбудовані файли `epicfight:*` або `wom:*`. Усі кастомні анімації, шари (`data/`), `item_skins` та пресети мають жити виключно під простором імен `swampwanderer`.
3. **Критичні нюанси Epic Fight `21.17.3.1`:**
   - **НІКОЛИ не викликай `anim.resetLivingAnimations()`** — це стирає `compositeLivingAnimations` зброї (`AIM`, `BLOCK`, `IDLE`) до перезабору предмета. Використовуй `resetCompositeMotion()` + `resetMotion(true)`.
   - **`Pose.orElseEmpty(jointName)`** не вставляє новий `JointTransform` у мапу — для запису використовуй `pose.get(name)` + `pose.putJointData(name, jt)`.
   - Уся шкода/мана/КД/ефекти здібностей зброї проходять через `WeaponAbilitySystem`, щоб класові бонуси та перки автоматично їх ігнорували.
