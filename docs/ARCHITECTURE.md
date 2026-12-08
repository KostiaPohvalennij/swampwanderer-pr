# Архітектура `swampwanderer`

## 1. Бойовий цикл боса (`ForgottenSwampWandererEntity`)

Логіка боса розділена між сутністю (`ForgottenSwampWandererEntity`), декларативним реєстром скілів (`BossSkill`), планувальником (`BossSkillScheduler`), виконавцем (`BossAbilityExecutor`) та обробником серії ударів другої фази (`BossTwinComboHandler`).

```mermaid
flowchart TD
    Tick["customServerAiStep()"] --> Threat["scheduler.updateThreatTable()"]
    Threat --> PhaseCheck{"HP <= 50% і Phase 1?"}
    PhaseCheck -->|Так| P2["triggerPhase2Transition() (56 ticks, invulnerable)"]
    PhaseCheck -->|Ні| Bud["tickIndependentPhase2Bud() (кожні 200 тіків)"]
    Bud --> Lock{"phase2Transition / recovery / animationLock?"}
    Lock -->|Так| Active["abilityExecutor.handleActiveSkillTick()"]
    Lock -->|Ні| Punish{"rangedPunishIcd <= 0 і ціль далеко?"}
    Punish -->|Так| RP["triggerRangedPunish()"]
    Punish -->|Ні| Select["scheduler.selectNextWeightedSkill()"]
    Select -->|Скіл обрано| Start["startSkill(chosen) → syncAnim(ANIM_SEQ)"]
    Select -->|Кулдаун| Chase["Переслідування + rangedPokeCooldown"]
```

> [!NOTE]
> Поточна реалізація `tickIndependentPhase2Bud()` активна в обох фазах (не лише в Phase 2), а `ExplosiveBudEntity.detonate()` вибухає через 100 тіків (5 с) і завдає 25 магічної шкоди в радіусі 50 блоків незалежно від перешкод. Скіл `SAKURA_BLOOM` доступний лише в Phase 2.

---

## 2. Пайплайн збірки, верифікації та деплою

Верифікація JAR відбувається **до** копіювання у модпаки та архів розповсюдження.

```mermaid
flowchart LR
    Gen["Опціонально: regen textures / anims"] --> Build["build_refactor.py (javac → build/classes)"]
    Build --> PkgLocal["package_refactor.py --no-deploy (root JAR)"]
    PkgLocal --> VerifyPre["verify_128_jar.py --jar-only"]
    VerifyPre -->|PASS| Deploy["package_refactor.py --deploy-only (.bak + 4 targets + ZIP)"]
    Deploy --> VerifyPost["verify_128_jar.py (SHA-256 parity)"]
    VerifyPre -->|FAIL| Abort["Стоп: модпаки не змінено"]
```
