# Архітектура моду `SwampWanderer` (NeoForge 1.21.1)

> Актуально станом на **2026-12-26** (`228` Java-файлів у `src/main/java` + JUnit 5 тести у `src/test/java`). Діє правило модульності [`.agents/rules/modularity.md`](../.agents/rules/modularity.md): м'який ліміт `~500` рядків, жорсткий ліміт `650` рядків для нових і роздроблених модулів.

---

## 1. Карта пакетів (`com.swampwanderer.*`)

| Пакет | Призначення | Ключові класи |
|---|---|---|
| `progression` | RPG-рівень, пасивні/активні/магічні ранги, додаткова сумка, мережа | `PlayerProgressionData`, `ProgressionConfig`, `ProgressionEvents`, `ProgressionNetwork` + `ProgressionCorePayloads` + `ProgressionCombatHudPayloads` + `ProgressionServerHandlers` |
| `classes` | Конфіг-керована система класів, підкласів, мультикласів і 58+ перків (`schemaVersion = 13`) | `ClassConfig`, `ClassStatCalculator`, `ClassCombatCoreHandler`, `ClassDuelistHandler`, `ClassActiveSkillsHandler`, `ClassAttributeApplier`, `ClassAllyHelper` |
| `combat` | Sekiro-постура, ідеальний блок/ухилення, універсальні здібності зброї, нокдаун, агро, PvP-дуелі, DPS-болванка | `WeaponAbilitySystem`, `PostureCombatSystem`, `BerserkHeavyAttackSystem`, `ArmorWeightSystem`, `CoopDownedSystem`, `ThreatSystem`, `PvpDuelSystem`, `DummyDamageMeter`, `GrabCombatSystem` |
| `compat` | Ізольовані містки до Epic Fight, Iron's Spellbooks, Shoulder Surfing та JEI | `EpicFightSkillBridge` (`EfCombatHooks`, `EfActiveSkills`, `EfDodgeAndStep`), `EpicFightCompat`, `IronsSpellbooksCompat` (`IssCombatHooks`, `IssManaAndSpells`, `IssProgressionAndStaff`), `LichKatanaCombat` |
| `entity` / `entity.boss` | Боси, мінібоси, снаряди зброї та тренувальна болванка | `ForgottenSwampWandererEntity`, `ShadowAssassinEntity`, `GladiatorEntity`, `LichGunslingerEntity`, `TestDummyEntity`, снаряди боса та зброї |
| `item` | Зброя босів, 17 комплектів 3D GeckoLib-броні, зілля/камені | `LichBlackKatanaItem`, `ChimeraYamatoItem`, `BloodsandBastionItem`, `TwinBogIronFangsItem`, `HiveCrookItem`, `*ArmorItem` |
| `reforge` | Рідкість предметів, камені перековки, рекомбобулятор, розширювач слотів | `ReforgeHelper`, `ReforgeModifier`, `ReforgeEvents`, `ItemRarity` |
| `event` | Гіперболічна формула броні та магічного опору, події зброї | `ArmorDefenseHandler`, `WeaponEvents` |
| `block` | Кольорові бар'єри локацій з колізією для гравців | `LocationBarrierBlock`, `LocationBarrierBlockEntity` |
| `client` | Екрани прокачки й налаштувань, 3-панельний FTB-інвентар, HUD, рендерери зброї/босів/VFX | `ProgressionScreen` (+ 7 view/controller класів), `InventoryTabsHandler` (+ 5 модулів), `SwampHudOverlay`, `HudLayoutEditorScreen`, `SwampClientSettingsScreen`, GeckoLib-рендерери |
| `mixin` | Точкові серверні (`7`) та клієнтські (`17`) міксини | `SpellPowerClassMixin`, `ItemStackNoBreakMixin`, `LocationBarrierCollisionMixin`, `ArmorRenderFixMixin`, `InvisibleEquipmentMixin` |

---

## 2. Ключові модульні розбиття (анти-моноліт)

1. **Мережевий шар (`progression/`):**
   - `ProgressionNetwork` імплементує інтерфейси `ProgressionCorePayloads` і `ProgressionCombatHudPayloads` (зворотна сумісність `ProgressionNetwork.*Payload`) і реєструє кодеки на каналі `"2"`.
   - Уся серверна обробка `playToServer` винесена в package-private `ProgressionServerHandlers` із валідацією `null`, `Float.isFinite`, довжин рядків та блокуванням дій під час нокдауну (`CoopDownedSystem.isDowned`).
2. **Опціональні моди (`compat/`):**
   - `EpicFightSkillBridge` та `IronsSpellbooksCompat` **не містять жодного top-level імпорту** `yesman.epicfight.*` чи `io.redspace.*`. Усі звернення йдуть у package-private `Ef*` / `Iss*` класи виключно після `ModList.get().isLoaded(...)`.
3. **Клієнтський інвентар, ввід і HUD (`client/`):**
   - `InventoryTabsHandler` лишається єдиною точкою `@EventBusSubscriber` та реєстрації `KeyMapping`, делегуючи логіку у `LichKatanaClientInput`, `ClientWeaponAndSpellHotkeys`, `InventoryFtbLayoutPanel`, `InventoryStatsAndInteraction` та `HudBarsAndIndicatorsRenderer`.
4. **Екран прокачки (`client/`):**
   - `ProgressionScreen` координує стан графа й камери, делегуючи UI та ввід у `ProgressionChromeAndWidgets`, `ProgressionClassTabView`, `ProgressionMagicTabView`, `ProgressionTreeCanvasView`, `ProgressionEditTreeController`, `ProgressionInspectorView` та `ProgressionInputController`.

---

## 3. Основні математичні інваріанти (покриті JUnit 5)

- **Гіперболічний захист (`ArmorDefenseHandler.computeHyperbolicDr`):**
  - Ванільна формула броні вимкнена; використовується `DR = min(0.90, stat / (stat + K))`.
  - Для гравців `K_PLAYER = 20.0`, для мобів і босів `K_MOB = 50.0` (подвійну базову броню на `GladiatorEntity` та `ShadowAssassinEntity` прибрано, щоб працювали лише характеристики одягненого сету).
- **Класові модифікатори (`ClassStatCalculator`):**
  - Атрибутні бонуси (`maxHealthMult`, `staminaMult`, `meleeDamageMult`, `spellPowerMult`, `moveSpeedMult`) повертаються як адитивні дельти `ADD_MULTIPLIED_BASE` від `0.0` (наприклад, Танк отримує `+0.10` бази Воїна `+ 0.20` підкласу `= +0.30` HP, а не мультиплікативно).
  - У мультикласі (`Дуелянт`, `Бойовий маг`) базові класи не дають ні бонусів, ні дебафів, а дебафи підкласів вимкнені.
- **Здібності зброї (`WeaponAbilitySystem`):**
  - Будь-яка дія всередині `WeaponAbilitySystem.run(player, abilityId, ...)` або шкода через `WeaponAbilityDamageSource` за замовчуванням ізольована від класових бонусів і перків (винятки — лише через `ClassConfig.weaponAbilityExceptions`).

---

## 4. Тестування та життєвий цикл пам'яті

- **Юніт-тести:** `swampwanderer_neoforge/src/test/java/com/swampwanderer/CoreMathAndConfigTest.java` запускається командою `.\gradlew.bat test --no-daemon` (ModDevGradle підключає залежності Minecraft/Gson через `addModdingDependenciesTo sourceSets.test`).
- **Очистка при виході гравця (`ProgressionEvents.onPlayerLoggedOut`):** викликає очистку `EpicFightSkillBridge`, `ClassCombatCoreHandler` (зберігає лише `UUID`, без сильних посилань на `ServerPlayer`), `ClassDuelistHandler`, `ProgressionNetwork.clearPlayerRateLimits`, `CoopDownedSystem`, `PostureCombatSystem`, `BerserkHeavyAttackSystem`, `PvpDuelSystem`, `CombatHudSyncSystem` і `GrabCombatSystem`.
