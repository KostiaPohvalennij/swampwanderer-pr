# Архітектура `swampwanderer`

Актуальний інженерний довідник по кодовій базі **191 Java-файл (~51 006 рядків)**, NeoForge `1.21.1` / `21.1.268+`.

---

## 1. Мапа пакетів (`com.swampwanderer.*`)

| Пакет | Файлів | Відповідальність |
| :--- | ---: | :--- |
| *(корінь)* | 2 | `SwampWandererMod` (реєстрація блоків, предметів, сутностей, ефектів, частинок), `SwampBalance` |
| `block` | 2 | `LocationBarrierBlock`, `LocationBarrierBlockEntity` (бар'єр локацій по всій осі `Y`) |
| `classes` | 17 | `ClassType`, `SubclassType`, `ClassPerk`, `ClassConfig`, `ClassConfigManager`, `ClassStatCalculator`, `ClassAttributeApplier`, `ClassCombatCoreHandler`, `ClassActiveSkillsHandler`, `ClassDuelistHandler`, `ClassAllyHelper`, `ClassUniqueAbilityRegistry`, `ClassCommands`, `ClassRules`, `ClassWeaponTags`, `PlayerClassData`, `ClassClientSoundHandler` |
| `client` | 62 | `ProgressionScreen`, `InventoryTabsHandler`, `SharedBagGrid`, `MagicSlotsGrid`, `ClassTraitPanel`, `InventoryThemeConfig`, `ClientHudConfig`, `SwampHudOverlay`, `HudLayoutEditorScreen`, `SwampClientSettingsScreen`, `DummyDamageHudOverlay`, `FloatingDamageRenderer`, `HiveCrookRadialScreen`, `SpellRadialScreen`, рендерери зброї/броні/босів, dev-екрани (`F7`/`F8`/`F9`) |
| `combat` | 16 | `WeaponAbilitySystem`, `WeaponAbilityDamageSource`, `PostureCombatSystem`, `BerserkHeavyAttackSystem`, `ArmorWeightSystem`, `CoopDownedSystem`, `ThreatSystem`, `PvpDuelSystem`, `ElementalReactionSystem`, `CombatHudSyncSystem`, `CombatCoreConfig`, `DummyDamageMeter`, `BloodsandBastionCombat`, `ChimeraYamatoCombat`, `GrabCombatSystem`, `GrabConfig` |
| `command` | 1 | `ProgressionCommand` (`/progression`) |
| `compat` | 8 | `EpicFightCompat`, `EpicFightClientCompat`, `EpicFightSkillBridge`, `IronsSpellbooksCompat`, `GrimoireBuffConfig`, `LichKatanaCombat`, `ShadowStepAirFix`, `SwampJeiPlugin` |
| `effect` | 5 | `RootStunEffect`, `QuenShieldEffect`, `BlightCorrosionEffect`, `ElectroshockEffect`, `ViscousArmorEffect` |
| `entity` | 11 | `ForgottenSwampWandererEntity`, `ExplosiveBudEntity`, `TestDummyEntity`, `VineFangProjectileEntity`, `PetalProjectileEntity`, `RootLashProjectileEntity`, `ToxicGlobEntity`, `SinkingMireZoneEntity`, `LightningSlashProjectileEntity`, `JudgementCutEntity`, `SlimeTridentProjectileEntity` |
| `entity/boss` | 5 | `BossSkill`, `BossSkillScheduler`, `BossAbilityExecutor`, `BossTwinComboHandler`, `BossCombatUtils` |
| `event` | 6 | `DurabilityEvents`, `MaskEvents` та спільні обробники подій |
| `item` | 23 | Зброя босів, 17 комплектів 3D-броні класів, `SoulXpShardItem`, `LocationBarrierWandItem`, `WeaponBalanceConfig`, `WeaponTransformConfig`, `ArmorBalanceConfig` |
| `mixin` | 15 | Common: `LocationBarrierCollisionMixin`, `EnderStepFixMixin`, `RangedAttributeAccessor`, `TrueInvisibilityKeepMixin`, `SpellPowerClassMixin`, `ItemStackNoBreakMixin`, `AnvilMenuNoTooExpensiveMixin`; Client: `InventoryScreenMixin`, `CreativeArmorTabMixin`, `ReforgeSlotGlowMixin`, `HotbarSlotGlowMixin`, `GrabArmPoseMixin`, `GrabCameraMixin`, `InvisibleEquipmentMixin`, `AnvilScreenNoTooExpensiveMixin` |
| `progression` | 9 | `PlayerProgressionData`, `ProgressionAttachments`, `ProgressionConfig`, `ProgressionConfigManager`, `ProgressionEvents`, `ProgressionNetwork`, `PassiveStat`, `WeaponMastery`, `ActiveRule` |
| `reforge` | 9 | `ReforgeModifier`, `ReforgeHelper`, `ReforgeEvents`, `ReforgeStoneItem`, `RecombobulatorItem`, `ReforgeSlotExpanderItem` та допоміжні класи |

---

## 2. Шпаргалка: куди додавати нові фічі

| Задача | Які файли чіпати |
| :--- | :--- |
| **Нова зброя боса** | `item/<Name>Item.java` → `SwampWandererMod.java` (реєстрація) → `combat/<Name>Combat.java` (вся шкода/мана/КД через `WeaponAbilitySystem`) → `client/Render<Name>.java` + `geo/item/<name>.geo.json` → `WeaponBalanceConfig.java` / `WeaponTransformConfig.java` → `uk_ua.json` + `en_us.json` |
| **Новий бонус/дебаф або перк класу** | `classes/ClassConfig.java` (+ міграція `schemaVersion` у `ClassConfigManager.java`) → `classes/ClassPerk.java` → `classes/ClassStatCalculator.java` → застосування у `ClassCombatCoreHandler.java` / `ClassActiveSkillsHandler.java` / `ClassDuelistHandler.java` |
| **Новий комплект 3D-броні** | `item/<Name>ArmorItem.java` → `SwampWandererMod.java` → `geo/armor/<name>.geo.json` + текстури → `ArmorBalanceConfig.java` → теги ваги броні для `ArmorWeightSystem` (`light_armor` / `medium_armor` / `heavy_armor`) |
| **Новий мережевий пакет (`playToServer`)** | `progression/ProgressionNetwork.java` (record + `STREAM_CODEC` + реєстрація; обов'язкові перевірки `isAlive()`, `!isSpectator()`, `!CoopDownedSystem.isDowned(...)`, `!BloodsandBastionCombat.isPlayerControlsLocked(...)` для бою) → клієнтський виклик у `client/*` |
| **Новий JSON-конфіг** | Конфіг-клас із `FMLPaths.CONFIGDIR.get().resolve(...)` → завантаження на `ServerStartingEvent` → якщо читається на клієнті, синхронізація в `ProgressionNetwork.SyncPayload` |
| **Нова елементальна реакція** | Виклик `ElementalReactionSystem.registerReaction(...)` на ініціалізації (сам тригер `applyElement(...)` уже підключено в `IronsSpellbooksCompat` на `SpellDamageEvent`) |

---

## 3. Мапа JSON-конфігів (`config/`)

| Файл | Клас | Сторона | Синхронізація з клієнтом |
| :--- | :--- | :--- | :--- |
| `swampwanderer-progression.json` | `ProgressionConfig` | Server | Так (`SyncPayload`) |
| `swampwanderer-classes.json` | `ClassConfig` (`schema v13`) | Server | Так (`SyncPayload`) |
| `swampwanderer_combat.json` | `CombatCoreConfig` | Server | **Ні** *(поки читається локально у `SwampHudOverlay` для `healerCriticalHpRatio`)* |
| `swampwanderer_weapons.json` | `WeaponBalanceConfig` | Server | Ні |
| `swampwanderer_armor.json` | `ArmorBalanceConfig` | Server / Shared | Ні |
| `swampwanderer_grimoires.json` | `GrimoireBuffConfig` | Server / Shared | Ні |
| `swampwanderer_grab.json` | `GrabConfig` | Server / Shared | Dev-меню `F9` |
| `swampwanderer_weapon_transforms.json` | `WeaponTransformConfig` | Client / Shared | Dev-меню `F7` |
| `swampwanderer-theme.json` | `InventoryThemeConfig` | Client | Локально |
| `swampwanderer_hud.json` | `ClientHudConfig` | Client | Локально (`O`) |

---

## 4. Клавіші (`key.categories.swampwanderer`) та команди

| Клавіша | Константа | Дія |
| :--- | :--- | :--- |
| `J` | `OPEN_PROGRESSION_KEY` | Меню прогресії / класів / магії |
| `C` | `CLASS_SPECIAL_KEY` | Класовий активний скіл (Lv 35) |
| `N` | `CLASS_FINAL_KEY` | Класовий фінальний скіл (Lv 50) |
| `G` | `BERSERK_HEAVY_KEY` | Заряджений важкий удар Берсерка |
| `O` | `CLIENT_SETTINGS_KEY` | Налаштування HUD/звуку + редактор позицій HUD |
| `X` | `GRAB_KEY` | Захват (`GrabCombatSystem`) |
| `Mouse 4` | `WEAPON_ABILITY_KEY` | Здібність зброї (Тризубець, Ямато, Болотні Ікла, колесо посоха) |
| `Mouse 5` | `BACKSTAB_STRIKE_KEY` | Бекстаб катани Ліча / каст Посоха-Вулика |
| `V` | `CAST_BUILTIN_SPELL_KEY` | Каст вибраного вбудованого слота магії |
| `B` | `CYCLE_BUILTIN_SPELL_KEY` | Перемикання / колесо вбудованих заклинань |
| `Unbound` × 12 | `SPELL_SLOT_KEYS[0..11]` | Прямий каст слотів магії 1–12 |
| `F7` / `F8` / `F9` | `OPEN_*_DEV_KEY` | Dev-екрани позицій зброї / конфігу / захвату |

**Команди:** `/progression` (`points`, `add`, `set`) · `/swampclass` (`reload`, `points`, `level`, `dummyarmor`) · `/duel` (`<target>`, `accept`, `decline`, `cancel`) · `/bossarena`.

---

## 5. Ключові потоки даних

### 5.1. Бойовий цикл та ізоляція `WeaponAbilitySystem`

```mermaid
flowchart LR
    Input["Клієнт (ПКМ / Mouse 4 / Mouse 5 / G)"] --> Net["ProgressionNetwork (playToServer)"]
    Net --> Guard{"isAlive / !Downed / !ControlsLocked"}
    Guard -->|"Здібність зброї"| WAS["WeaponAbilitySystem (WeaponAbilityDamageSource)"]
    Guard -->|"Звичайний удар / магія"| Class["ClassCombatCoreHandler & ClassDuelistHandler"]
    WAS -->|"Ігнорує класові бонуси/перки за замовч."| Posture["PostureCombatSystem & DummyDamageMeter"]
    Class --> Posture
    Posture --> Threat["ThreatSystem & CombatHudSyncSystem"]
```

### 5.2. Прогресія, класи, опціональні моди та синхронізація

```mermaid
flowchart LR
    Data["PlayerProgressionData (Attachment)"] --> Sync["ProgressionNetwork (SyncPayload)"]
    Cfg["ProgressionConfig + ClassConfig (v13)"] --> Sync
    Sync --> UI["ProgressionScreen / InventoryTabsHandler / SwampHudOverlay"]
    Data --> EF{"ModList: epicfight?"}
    EF -->|"Так"| EFB["EpicFightCompat & EpicFightSkillBridge"]
    Data --> ISS{"ModList: irons_spellbooks?"}
    ISS -->|"Так"| ISSB["IronsSpellbooksCompat (4x3 синергія, посохи, фоліанти)"]
    UI --> JEI{"ModList: jei?"}
    JEI -->|"Так"| JEIB["SwampJeiPlugin"]
```

### 5.3. Два пайплайни збірки та хуки

```mermaid
flowchart TD
    Src["src/main/java + src/main/resources"] --> Mode{"Профіль розробника"}
    Mode -->|"Gradle (vst)"| Gradle["gradlew.bat build --no-daemon"]
    Gradle --> Deploy4["Копіювання в 4 папки + py scripts/verify_pack.py"]
    Mode -->|"javac (Макс)"| PyBuild["python scripts/build_all.py"]
    PyBuild --> VerifyPy["verify_128_jar.py -> PrismLauncher / ZIP"]
    Hooks[".agents/hooks.json (PreToolUse / PostToolUse / Stop)"] --> Logs["exit 0 + JSON stdout; логи в build/logs/"]
```

---

## 6. Відомі технічні обмеження (станом на 2026-12-26)
Детальний список знайдених проблем безпеки/синхронізації (бої в нокауті, втрата `WeaponAbilitySystem` на заклинаннях із часом касту, чужі нокаутовані у Party HUD, `LocationBarrierBlock` tick/dimension, відсутність `src/test`, хардкод кольорів у `ProgressionScreen`, кирилиця в Java) — у [docs/reports/](reports/).
