# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- **Custom Progression & Stats System (`com.swampwanderer.progression`, `com.swampwanderer.client`, `EpicFightSkillBridge`)**:
  - Full-screen FTB Quests-inspired progression UI integrated into the player inventory tabs (`Інвентар` / `Пасивні` / `Активні`) and keybind (`key.swampwanderer.progression`).
  - **Passive Stats** (`HEALTH`, `STAMINA`, `MANA`) in 3 vertical columns with progressive late-level scaling (`ProgressionConfig`, `PassiveStat`), separate passive/active point pools, and Iron's Spellbooks / Epic Fight attribute support.
  - **Active Combat Skills** (`EpicFightSkillBridge`) covering **Epic Fight** and **Weapons of Miracles** across `Dodge`, `Guard`, `Mover`, and `Identity` (`34` skills total).
  - **Interactive Tree Editor** (`✎`) for drag-and-drop node positioning, parent linking, right-click context menu, per-skill availability modes (`LEARNABLE`, `STARTER_LEARNED`, `ALWAYS_ACTIVE`, `DISABLED`), `coexist` toggle, and custom incompatibility pairs.
  - **Dev Configuration Screen** (`ProgressionDevScreen`) and `/swampprogression` command (`ProgressionCommand`) persisted to `config/swampwanderer-progression.json`.
  - Bundled Ukrainian localization (`uk_ua.json`) for SwampWanderer UI/tooltips, Epic Fight, and Weapons of Miracles skills, plus `en_us.json` parity.
  - Documented modpack dependency changes in `docs/MODPACK_MODS.md` (`WeaponsOfMiracles-2.0.178`, `Controlling-19.0.7`, `Searchables-1.0.2`, removal of `epicfight-skilltree`).

### Fixed
- Guarded `EpicFightClientCompat` against null joint poses and singular `OpenMatrix4f` matrices to prevent client render crashes.

### Changed
- Rebalanced **Forgotten Swamp Wanderer** skill cooldowns, post-Phase-2 transition window (`20 → 60` ticks), `SAKURA_BLOOM` restriction to Phase 2, and cooldown-aware `triggerRangedPunish` / `triggerComboBreaker` (PR #1 by `@KostiaPohvalennij`).
- Rebalanced **Explosive Lotus Bud** (`ExplosiveBudEntity`): reduced detonation magic damage (`35 → 25`) and fuse duration (`120 → 100` ticks) (PR #1).
- Ported boss dual-blade animations (`idle_phase2`, `walk_phase1`, `run_phase2`, `twin_combo_1..4`) onto the Epic Fight player biped rig, added extended `MultiOBBCollider`, `OFF_HAND` `auto2`, dual-hand `auto3` phase, and updated weapon grip transforms and trail bounds (PR #1).
- Protected ported Epic Fight animations in `scripts/generate_twin_fangs_anims.py` against accidental overwrite without `--force`.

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
