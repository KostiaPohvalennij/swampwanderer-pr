# Архітектура `swampwanderer`

## 1. Бойовий цикл боса (`ForgottenSwampWandererEntity`)

Логіка боса розділена між сутністю (`ForgottenSwampWandererEntity`), декларативним реєстром скілів (`BossSkill`), планувальником загрози й кулдаунів (`BossSkillScheduler`), виконавцем (`BossAbilityExecutor`) та обробником серії парних ударів другої фази (`BossTwinComboHandler`).

```mermaid
flowchart TD
    Tick["customServerAiStep()"] --> Threat["scheduler.updateThreatTable()"]
    Threat --> PhaseCheck{"HP <= 50% і Phase 1?"}
    PhaseCheck -->|Так| P2["triggerPhase2Transition()"]
    PhaseCheck -->|Ні| Bud["tickIndependentPhase2Bud() -> ExplosiveBudEntity (128x128)"]
    Bud --> Lock{"phase2Transition / recovery / animationLock?"}
    Lock -->|Так| Active["abilityExecutor.handleActiveSkillTick()"]
    Lock -->|Ні| Punish{"rangedPunishIcd <= 0 і ціль далеко?"}
    Punish -->|Так| RP["triggerRangedPunish()"]
    Punish -->|Ні| Select["scheduler.selectNextWeightedSkill()"]
    Select -->|Скіл обрано| Start["startSkill(chosen) -> syncAnim(ANIM_SEQ)"]
    Select -->|Кулдаун| Chase["Переслідування + rangedPokeCooldown"]
```

---

## 2. Система RPG-прогресії та ізоляція опціональних модів

Усі інтеграції зі сторонніми модами підключаються умовно через перевірку `ModList.get().isLoaded(...)`, зберігаючи чисту межу між серверними даними (`PlayerProgressionData`) та клієнтським UI.

```mermaid
flowchart LR
    Data["PlayerProgressionData (NeoForge Attachment)"] --> Net["ProgressionNetwork (Validated Payloads)"]
    Net --> UI["ProgressionScreen + Black-Gold InventoryTabsHandler"]
    Data --> Specs["SpecializationType (4 Base + 6 Subclasses) & PassiveStat"]
    Data --> Quen["QuenShieldEffect + GoW / Ender Step Dodge"]
    Specs --> EF{"ModList: epicfight?"}
    EF -->|Так| EFB["EpicFightCompat + EpicFightSkillBridge (EF & WoM Skills)"]
    Specs --> ISS{"ModList: irons_spellbooks?"}
    ISS -->|Так| ISSB["IronsSpellbooksCompat (Scroll Unlocks + SpellRadialScreen)"]
    UI --> JEI{"ModList: jei?"}
    JEI -->|Так| JEIB["SwampJeiPlugin (GUI Exclusion Zones)"]
```

---

## 3. Пайплайн збірки, compile-time AT, верифікації та деплою

Скрипт `build_all.py` використовує спільний модуль логування `log_utils.py` (`stderr` для помилок, `build/logs/build.log` для історії запусків) і типізовані коди виходу (`1 = compile`, `2 = verify`, `3 = deploy`). Верифікація JAR завжди виконується **до** копіювання у PrismLauncher та архів розповсюдження.

```mermaid
flowchart LR
    AT["build_refactor.py: prepare_compile_at_dir (build/at_classes)"] --> Javac["javac -> build/classes (EXIT 1 on fail)"]
    Javac --> PkgLocal["package_refactor.py --no-deploy (atomic .tmp -> root JAR)"]
    PkgLocal --> VerifyPre["verify_128_jar.py --jar-only (all 6 128x128 geos/PNGs, JSONs, BOM, hooks.json)"]
    VerifyPre -->|PASS| Deploy["package_refactor.py --deploy-only (.bak + PrismLauncher + ZIP, EXIT 3 on fail)"]
    Deploy --> VerifyPost["verify_128_jar.py --check-zip (SHA-256 parity)"]
    VerifyPre -->|"FAIL (EXIT 2)"| Abort["Стоп: PrismLauncher і ZIP не змінено"]
```

---

## 4. Контур верифікації та життєвих хуків Google Antigravity

Конфігурація `.agents/hooks.json` та диспетчер `scripts/validate_json_hook.py` працюють поза циклом міркувань моделі, гарантуючи `exit 0` і суворий JSON у `stdout` (діагностика пишеться тільки у `stderr` та `build/logs/hooks.jsonl`).

```mermaid
flowchart TD
    Pre["PreToolUse Hook"] --> PreCheck{"write_file / edit_file / run_command?"}
    PreCheck -->|"Невалідний JSON / BOM / схема hooks.json / UV поза 0..128"| Deny["stdout: decision=deny (exit 0) + log hooks.jsonl"]
    PreCheck -->|"PowerShell -Encoding UTF8 або regen anims без --force"| Deny
    PreCheck -->|"Помилка читання існуючого файлу"| Ask["stdout: decision=ask (без тихого fail-open)"]
    PreCheck -->|Валідно| Exec["Виконання інструменту Antigravity"]
    Exec --> Post["PostToolUse Hook: логування error / non-zero exit у hooks.jsonl"]
    Post --> StopEvt["Stop Hook (коли terminationReason == NO_TOOL_CALL і fullyIdle)"]
    StopEvt --> LoopGuard{"continuationActive == true?"}
    LoopGuard -->|Так| AllowStop["stdout: decision=allow (захист від циклу)"]
    LoopGuard -->|Ні| FastAudit["Швидка перевірка (<0.2с) hooks.json та змінених JSON / .geo.json"]
    FastAudit -->|Помилка| Cont["stdout: decision=continue + reason"]
    FastAudit -->|Чисто| AllowStop
```
