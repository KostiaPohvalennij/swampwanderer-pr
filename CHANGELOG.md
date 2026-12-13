# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- **Queen Bee Boss Model (`queen_bee.geo.json`, `queen_bee.png`, `queen_bee.animation.json`, `scripts/build_queen_bee_model.py`)**:
  - `128×128` Forest Dryad / Queen Bee boss rig (`26` bones, `70` cubes) with squarer `12×11` concept-matched face, tree-branch horns with glowing sparks and hanging honeycomb lanterns, fire-singed right wing pair (zero floating pixels), jaw-length bob haircut, seamless neck joint, harmonized woodland-emerald `128×128` textures, and non-clipping 3-layer A-line skirt animations.
- **RPG Specializations, Magic, Quen, Dodge & Location Barrier (PR #3–#5 by `@KostiaPohvalennij`)**:
  - **Black-Gold Inventory & Theme System** (`InventoryTabsHandler`, `InventoryThemeConfig`, `InventoryThemeScreen`, `InventoryScreenMixin`, `SwampJeiPlugin`).
  - **Specialization Constellation** (`SpecializationType`, `WeaponMastery`): `4` base classes (*Warrior*, *Duelist*, *Mage*, *Battle Mage*) and `6` subclasses (*Berserk*, *Tank*, *Assassin* 10-perk stealth rework, *Alchemist*, *Elemental Mage*, *Healer*) with synergy multipliers and `64×64` vector icons.
  - **Scroll-Unlocked Magic & Radial Menu** (`IronsSpellbooksCompat`, `SpellRadialScreen`) + **Quen Shield** (`QuenShieldEffect`, `QuenRenderer`, NBT persistence) + class-based **GoW / Ender Step Dodge**.
  - **Twin Fangs Vine Grapple & Test Dummies** (`VineFangProjectileEntity`, `TestDummyEntity`, `SoulXpShardItem`).
  - **Location Barrier System** (`LocationBarrierBlock`, `LocationBarrierWandItem`, `LocationBarrierCollisionMixin` full-Y column collision, `LocationBarrierColorScreen`).
- **Google Antigravity Harness, Skills, Hooks & Logging Compliance**:
  - Added shared logging and deterministic exit-code module (`scripts/log_utils.py` → `build/logs/hooks.jsonl`, `build/logs/build.log`, exit codes `0/1/2/3`).
  - Expanded `.agents/hooks.json` and `scripts/validate_json_hook.py` across `PreToolUse` (JSON/BOM/manifest schema/`[0,128]` UV validation + PowerShell `-Encoding UTF8` BOM blocker + animation overwrite guard), `PostToolUse` (tool failure telemetry), and a `<0.2s` `Stop` integrity gate with `continuationActive` loop protection.
  - Added focused `.agents/skills/geckolib-blockbench-pipeline/` skill and upgraded `.agents/skills/build-and-deploy/` with `--help` black-box CLIs, mutual negative triggers, compile-time AccessTransformer support (`build/at_classes`), and dynamic verification of all 6 `128×128` GeckoLib geometries in `verify_128_jar.py`.
- **Custom Progression & Stats System (`com.swampwanderer.progression`, `com.swampwanderer.client`, `EpicFightSkillBridge`, PR #2)**:
  - Full-screen FTB Quests-inspired progression UI, passive stats, active Epic Fight & Weapons of Miracles skill tree (`34` skills), interactive tree editor (`✎`), `/swampprogression` dev config, and Ukrainian/English localizations.

### Fixed
- Guarded `EpicFightClientCompat` against null joint poses and singular `OpenMatrix4f` matrices, and isolated client-only boss/UI handlers (`ClientBossEvents`, `SwampWandererClientEvents`) for dedicated-server safety (PR #2, PR #4).
- Upgraded `Lotus Explosive Bud` (`explosive_bud`) to `128×128` larger silhouette and refined `Forgotten Swamp Wanderer` weeping-blood bark mask gradient and extended skill telegraph timings.

### Changed
- Rebalanced **Forgotten Swamp Wanderer** skill cooldowns, Phase-2 transition window (`20 → 60` ticks), `SAKURA_BLOOM` Phase-2 restriction, and **Explosive Lotus Bud** damage (`35 → 25`) / fuse (`120 → 100` ticks) (PR #1).
- Ported boss dual-blade animations onto the Epic Fight player biped rig (`twin_fangs_*`) and guarded `scripts/generate_twin_fangs_anims.py` behind `--force` (PR #1).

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
