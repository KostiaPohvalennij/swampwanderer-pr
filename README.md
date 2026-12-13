# Forgotten Swamp Wanderer (`swampwanderer`)

Мод для **Minecraft 1.21.1 (NeoForge 21.1.268+)** із двофазними босами (**Forgotten Swamp Wanderer**, `128×128` модель **Queen Bee**), парними клинками **Twin Bog-Iron Fangs** із vine-grapple механікою, маскою **Forgotten Crown Mask** (Curios), повноцінною системою **RPG-прогресії та спеціалізацій** (чорно-золотий інвентар, дерево скілів Epic Fight / WoM, магія Iron's Spellbooks, щит **Quen**, ухилення GoW / Ender Step) і будівельною системою **Location Barrier**.

---

## Структура проєкту

```text
swampwanderer/
├── AGENTS.md                         # Глобальні інваріанти робочого простору Antigravity (always_on)
├── README.md                         # Огляд моду, архітектури та Antigravity-контуру
├── LICENSE                           # Ліцензія MIT
├── CHANGELOG.md                      # Історія змін
├── docs/
│   ├── ARCHITECTURE.md               # Mermaid-схеми босів, RPG-прогресії, збірки та хуків
│   ├── MODPACK_MODS.md               # Супутні зміни модів у модпаку
│   └── concepts/                     # Ортографічні концепт-арти (turnaround sheets)
├── .agents/
│   ├── hooks.json                    # Життєві хуки: PreToolUse, PostToolUse та швидкий Stop-гейт
│   ├── rules/
│   │   ├── epicfight-compat.md       # Glob-правило ізоляції Epic Fight / WoM / Iron's Spellbooks / JEI
│   │   └── geckolib-assets.md        # Glob-правило для всіх 128×128 GeckoLib моделей та UV [0, 128]
│   └── skills/
│       ├── build-and-deploy/         # Скіл компіляції (з AT), верифікації 128×128 JAR і деплою
│       │   ├── SKILL.md
│       │   └── references/{deploy-targets.md, error-codes.md}
│       └── geckolib-blockbench-pipeline/ # Скіл 4-етапного 128×128 моделювання та експорту .bbmodel
│           ├── SKILL.md
│           └── references/coordinate-and-uv-guide.md
├── bbmodels/                         # Проєкти Blockbench 5.0 (.bbmodel) із текстурами та анімаціями
├── scripts/                          # Детерміновані CLI-скрипти (--help, коди 0/1/2/3, build/logs/)
│   ├── log_utils.py                  # Спільний логер (stderr + ротовані hooks.jsonl і build.log)
│   ├── validate_json_hook.py         # Диспетчер PreToolUse / PostToolUse / Stop хуків
│   ├── project_config.json           # Централізована конфігурація шляхів
│   ├── javac_classpath.txt           # Курований classpath залежностей PrismLauncher
│   ├── build_all.py                  # Єдина точка входу: build → package → verify → deploy
│   ├── build_refactor.py             # Компіляція Java 21 + compile-time AccessTransformers (build/at_classes)
│   ├── package_refactor.py           # Атомарне пакування JAR + деплой у PrismLauncher і ZIP (.bak)
│   ├── verify_128_jar.py             # Динамічна перевірка класів, 128×128 PNG/UV, JSON, BOM і SHA-256
│   ├── export_to_blockbench.py       # Конвертер GeckoLib (.geo.json + .png + .animation.json) → .bbmodel
│   ├── build_queen_bee_model.py      # Генератор 128×128 геометрії, текстури й анімацій боса Queen Bee
│   ├── upgrade_lotus_128.py          # Генератор 128×128 моделі Explosive Lotus Bud
│   ├── upgrade_textures_128.py       # Ремапер і апскейлер 128×128 текстур
│   └── generate_twin_fangs_anims.py  # Legacy-скрипт процедурних анімацій EF (заблокований без --force)
└── src/main/
    ├── java/com/swampwanderer/       # Код моду (bosses, progression, client UI, mixins, compat, blocks)
    └── resources/                    # META-INF/ (neoforge.mods.toml, accesstransformer.cfg), assets/, data/
```

---

## Основні модулі та механіки

### 1. Боси та 3D-сутності (`128×128` GeckoLib)
- **Forgotten Swamp Wanderer (`ForgottenSwampWandererEntity`):** двофазний бос із таблицею загрози, декларативним реєстром скілів (`BossSkill`), планувальником (`BossSkillScheduler`), серією парних ударів другої фази (`BossTwinComboHandler`), оновленою `128×128` маскою з кривавими сльозами та викликом збільшених `128×128` пуп'янків лотоса (`ExplosiveBudEntity`).
- **Queen Bee (`queen_bee.geo.json`, `queen_bee.png`, `queen_bee.animation.json`):** `128×128` модель нового боса (лісова німфа/королева бджіл із рогами-гілками, світящими стільниками-ліхтариками, опаленою правою парою крил та впорядкованою 3-шаровою спідницею без кліпінгу в анімаціях).
- **Test Dummies (`TestDummyEntity`):** спавн-манекени (`1000 / 2000 / 3000 HP`) для перевірки DPS, комбо та скілів.

### 2. Зброя та екіпірування
- **Twin Bog-Iron Fangs (`TwinBogIronFangsItem`, `VineFangProjectileEntity`):** парні клинки з комбо-множником до `+75%` (5 стеків), кидком лози-гарпуна з притягуванням/знерухомленням та власним мувсетом Epic Fight (`swampwanderer:twin_fangs`).
- **Forgotten Crown Mask (`ForgottenCrownMaskItem`):** `128×128` Curios-маска з синхронізацією до суглоба `Head` у бойовому режимі Epic Fight (`EpicFightClientCompat`).

### 3. RPG-прогресія, спеціалізації та бойові механіки
- **Black-Gold Inventory & Progression UI (`ProgressionScreen`, `InventoryTabsHandler`, `InventoryThemeScreen`):** кастомний повноекранний інтерфейс із вкладками інвентарю, темами оформлення, інтерактивним редактором дерева (`✎`), dev-меню (`ProgressionDevScreen`) і командою `/swampprogression`.
- **Сузір'я спеціалізацій (`SpecializationType`, `WeaponMastery`, `PassiveStat`):** `4` базові архетипи (*Warrior*, *Duelist*, *Mage*, *Battle Mage*) та `6` підкласів (*Berserk*, *Tank*, *Assassin*, *Alchemist*, *Elemental Mage*, *Healer*) із синергіями, стелс-реворком асасина та пасивними статами (`HEALTH`, `STAMINA`, `MANA`, `CARRY_CAPACITY`, `CRIT_CHANCE`, `SPELL_SLOTS`).
- **Магія, Quen та ухилення (`IronsSpellbooksCompat`, `SpellRadialScreen`, `QuenShieldEffect`, `QuenRenderer`):** відкриття заклять *Iron's Spellbooks* через сувої, радіальне меню вибору чарів, захисний щит **Quen** зі збереженням у NBT та класовий GoW / Ender Step dodge.

### 4. Будівельна система Location Barrier
- **Location Barrier (`LocationBarrierBlock`, `LocationBarrierWandItem`, `LocationBarrierCollisionMixin`):** невидимий/настроюваний за кольором бар'єр локацій із повною вертикальною колізією (`minBuildHeight..maxBuildHeight`) на рівні фізичного солвера `Entity.collectColliders`.

---

## Збірка, деплой та Antigravity Harness

Детальні ранбуки винесені в модульні скіли Antigravity:
- Збірка, верифікація JAR і деплой: [SKILL.md](.agents/skills/build-and-deploy/SKILL.md) (`python scripts/build_all.py --help`)
- 3D-моделювання `128×128` та експорт у Blockbench: [SKILL.md](.agents/skills/geckolib-blockbench-pipeline/SKILL.md) (`python scripts/export_to_blockbench.py --help`)
- Архітектурні схеми: [ARCHITECTURE.md](docs/ARCHITECTURE.md)

```powershell
# Швидка локальна збірка, перевірка 128x128 UV/JSON та деплой у PrismLauncher:
python scripts/build_all.py --skip-zip

# Повний релізний білд із оновленням vst_modpack (3).zip (створює .bak):
python scripts/build_all.py
```

### Життєві хуки та логування (`build/logs/`)
Конфігурація [.agents/hooks.json](.agents/hooks.json) та диспетчер [validate_json_hook.py](scripts/validate_json_hook.py) забезпечують детермінований захист за офіційним контрактом [Google Antigravity Hooks](https://antigravity.google/docs/hooks/):
- **`PreToolUse` (`write_file|edit_file`):** блокує невалідний JSON, UTF-8 BOM (`EF BB BF`), помилки схеми `.agents/hooks.json` / `.agents/*.json` та вихід UV за межі `[0, 128]` у `*.geo.json`.
- **`PreToolUse` (`run_command`):** блокує PowerShell `-Encoding UTF8` при записі у конфіги/JSON/Markdown та захищає портовані анімації Epic Fight від запуску `generate_twin_fangs_anims.py` без `--force`.
- **`PostToolUse` & `Stop`:** фіксують збої інструментів у `build/logs/hooks.jsonl` і виконують швидку (`<0.2 с`) фінальну перевірку змінених JSON/UV перед завершенням ходу агента (із захистом `continuationActive`).
- Локальні ротовані логи зберігаються в `build/logs/hooks.jsonl` та `build/logs/build.log` (ігноруються Git).
