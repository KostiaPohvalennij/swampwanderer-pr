# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- **Система класів і перків (`com.swampwanderer.classes`, `swampwanderer-classes.json` v13):**
  - Замінено стару `SpecializationType` на конфіг-керовану систему: базові класи (*Воїн*, *Маг*, *Дуелянт*, *Бойовий маг*, *Мультиклас*) та підкласи (*Асасин*, *Берсерк*, *Танк*, *Маг стихій*, *Хілер*, *Алхімік*).
  - Додано `ClassTraitPanel`, `ClassUniqueAbilityRegistry`, `ClassActiveSkillsHandler` (`C` / `N`), дзеркальні перки Дуелянта й Бойового мага (`ClassDuelistHandler`), анти-абуз перемикання класів через синергію ваги броні.
- **Універсальна `WeaponAbilitySystem` та зброя босів:**
  - `WeaponAbilitySystem` + `WeaponAbilityDamageSource` ізолюють шкоду, ману, КД і ефекти здібностей зброї від класових бонусів і перків.
  - **Lich Black Katana & Lich Walker Revolver** (`LichKatanaCombat`, `ShadowStepAirFix`): комбо, продовження Shadow Step на утриманні (5% мани/с, `Alt+Scroll`), Квен, бекстаб, револьвер (6 патронів, заряджений постріл 25% мани, перезарядка після спустошення барабана).
  - **Chimera Yamato** (`ChimeraYamatoCombat`, `JudgementCutEntity`, `LightningSlashProjectileEntity`, `ELECTROSHOCK`).
  - **Bloodsand Bastion** (`BloodsandBastionCombat`, `SlimeTridentProjectileEntity`, `VISCOUS_ARMOR`): `SPEAR_GUARD`, купол Квена, прицілювання/кидок із притягуванням.
  - **Hive Crook** (`HiveCrookItem`, `HiveCrookRadialScreen`): посох хілера з радіальним колесом 4 заклинань Iron's Spells.
  - **Grab Gauntlet** (`GrabCombatSystem`, `GrabConfig`, dev-меню `F9`).
- **3D-броня класів, вага та перековка:**
  - Додано 17 комплектів 3D-броні (`geo/armor/`), `ArmorBalanceConfig` та `ArmorWeightSystem` (`light`/`medium`/`heavy`).
  - Додано систему перековки (`com.swampwanderer.reforge`: `ReforgeModifier`, `ReforgeStoneItem`, `RecombobulatorItem`, `ReforgeSlotExpanderItem`) та незламну міцність зі штрафом `-50%` на `1` міцності (`ItemStackNoBreakMixin`, `DurabilityEvents`, зняття «Too Expensive!» на ковадлі).
- **Roadmap Фази 1–5 (`docs/ROADMAP.md`):**
  - **Фаза 1:** Dedicated Server Safety Pack, уніфікація під `WeaponAbilitySystem`, видалення `puffish_skills`.
  - **Фаза 2:** `PostureCombatSystem` (постава/оглушення, `Perfect Guard / Parry`, `Guard Break`, `Riposte`, `Perfect Dodge`), заряджений важкий удар Берсерка (`BerserkHeavyAttackSystem`, `G`), `Hitstop` / тряска камери.
  - **Фаза 3:** додаткове колесо вибору заклинань для посохів Iron's Spells, фоліанти-каталізатори (`GrimoireBuffConfig`), AoE-пасивка Алхіміка на зілля зцілення, модульний каркас `ElementalReactionSystem`.
  - **Фаза 4:** `ThreatSystem`, двофазний нокдаун `CoopDownedSystem`, стартова підсвітка Хілера, дуелі 1v1 (`PvpDuelSystem`, `/duel`) та глобальний PvP-множник шкоди.
  - **Фаза 5:** `SwampHudOverlay` (Party HUD, панель проків/КД, підказки клавіш), `HudLayoutEditorScreen`, `SwampClientSettingsScreen` (`O`), `DummyDamageMeter` + `DummyDamageHudOverlay` + `FloatingDamageRenderer`.
- **UI та 3D-моделі:**
  - Переробка інвентаря (`SharedBagGrid`, `MagicSlotsGrid`), магія у стилі Відьмака (`4×3` слоти, `+15%` бонус за 3 однакові школи), оновлені іконки, `InventoryThemeConfig`.
  - `Queen Bee` (`128×128`) та `Lich Gunslinger v3` (`bbmodels/lich_gunslinger_v3/`, `256×256`, `glowmask` філактерія, кістка `hood` порожня під наступне завдання).
- **Аудити та документація:** 5 звітів у `docs/reports/` (`PROJECT_STATE`, `SAVE_SAFETY`, `MULTIPLAYER`, `LOCALIZATION`, `PERFORMANCE`) та повністю переписані `AGENTS.md`, `README.md`, `docs/ARCHITECTURE.md`, `docs/MODPACK_MODS.md`.

### Removed
- Вирізано меню 3D-редактора анімацій (`AnimationEditorScreen`, `ViewportSilhouetteRenderer`).
- Видалено дублікат дерева прокачки `puffish_skills` із модпаку.

## [1.0.0] - 2026-12-07

### Added
- **Forgotten Swamp Wanderer** boss entity with two phases, threat-weighted skill scheduling, custom GeckoLib `128×128` model/animations, and `/bossarena` command.
- **Twin Bog-Iron Fangs** dual-wielded weapon with 5-stack combo scaling, armor shred, and optional **Epic Fight 21.17.3.1** preset (`swampwanderer:twin_fangs`).
- **Forgotten Crown Mask** Curios head item with `EpicFightClientCompat` animated `Head` joint alignment.
- Architecture documentation (`docs/ARCHITECTURE.md`), MIT `LICENSE`, and `.gitattributes`.
- Pre-deployment JAR verification gate (`verify_128_jar.py --jar-only`), `.bak` backup before modpack ZIP updates, and `PreToolUse` JSON syntax gate (`validate_json_hook.py`).

### Fixed
- Prevented unintended boss despawning (`removeWhenFarAway = false`, `requiresCustomPersistence = true`, and `setPersistenceRequired()` in `/bossarena spawn`).
- Restricted Twin Bog-Iron Fangs combo scaling in `WeaponEvents` to direct melee hits (`source.isDirect() && source.getDirectEntity() == player`).
- Closed offhand duplication vector across `containerMenu.getCarried()` and external container slots.
- Tightened dependency version bounds in `neoforge.mods.toml` (`neoforge >= 21.1.268`, `geckolib [4.9,5)`, `epicfight [21.17,22)`).
- Localized weapon tooltips, combo/warning messages, `/bossarena` command responses, `root_stun` effect, and projectile/bud entity names (`en_us`, `uk_ua`).
- Deduplicated `scripts/javac_classpath.txt` (removed stale Forge 1.20.1 / installer JARs and older duplicate artifacts).
