# Forgotten Swamp Wanderer (`swampwanderer`)

Мод для **Minecraft 1.21.1 (NeoForge 21.1.268+)** з босом **Forgotten Swamp Wanderer**, парними клинками **Twin Bog-Iron Fangs**, маскою **Forgotten Crown Mask** (Curios) та опціональною інтеграцією з **Epic Fight 21.17.3.1** (повністю сумісною з **Weapons of Miracles 2.0.178**).

---

## Структура проєкту

```text
swampwanderer/
├── AGENTS.md                         # Базові інваріанти робочого простору Antigravity
├── README.md                         # Документація проєкту
├── LICENSE                           # Ліцензія MIT
├── CHANGELOG.md                      # Історія змін
├── docs/
│   └── ARCHITECTURE.md               # Архітектура боса та пайплайн збірки/деплою (Mermaid)
├── .agents/
│   ├── hooks.json                    # PreToolUse-блокування невалідного JSON
│   ├── rules/
│   │   ├── epicfight-compat.md       # Glob-правило для сумісності з Epic Fight
│   │   └── geckolib-assets.md        # Glob-правило для 128×128 моделей та UV
│   └── skills/
│       └── build-and-deploy/
│           ├── SKILL.md              # Скіл збірки, верифікації та деплою
│           └── references/deploy-targets.md
├── bbmodels/                         # Вихідні проєкти Blockbench (.bbmodel)
├── scripts/                          # Автономні Python-скрипти збірки, пакування та перевірки
│   ├── project_config.json           # Централізована конфігурація шляхів
│   ├── javac_classpath.txt           # Очищений classpath залежностей
│   ├── build_all.py                  # Єдина точка входу: build → package → verify → deploy
│   ├── build_refactor.py             # Компіляція Java-джерел у build/classes
│   ├── package_refactor.py           # Пакування JAR + синхронізація у модпак і ZIP (з .bak)
│   ├── verify_128_jar.py             # Перевірка класів, 128×128 PNG, меж UV і JSON
│   ├── upgrade_textures_128.py       # Генератор текстур 128×128 і UV-ремапер
│   ├── generate_twin_fangs_anims.py  # Legacy-генератор процедурних анімацій EF (захищений --force)
│   └── validate_json_hook.py         # PreToolUse-скрипт перевірки синтаксису JSON
└── src/main/
    ├── java/com/swampwanderer/       # Вихідний код моду (NeoForge + GeckoLib + Curios + EF compat)
    └── resources/                    # Стандартний макет META-INF/, assets/, data/
```

---

## Основні модулі та механіки

### 1. Бос: Forgotten Swamp Wanderer
- **`BossSkill`** — декларативний реєстр атак і скілів (`CLAW_SWIPE`, `TWIN_COMBO_1..4`, `AOE_SWEEP`, `PETAL_NOVA`, `TOXIC_SPIT`, `ROOT_LASH`, `SAKURA_BLOOM`, `IMPALE_RAM`, `PHASE2_TRANSITION`).
- **`BossSkillScheduler`**, **`BossAbilityExecutor`**, **`BossTwinComboHandler`**, **`BossCombatUtils`** — планувальник кулдаунів, виконання скілів, спавн снарядів і 3D-пуп'янків `ExplosiveBudEntity`.
- **Візуал:** GeckoLib-модель [forgotten_swamp_wanderer.geo.json](src/main/resources/assets/swampwanderer/geo/entity/forgotten_swamp_wanderer.geo.json) та текстура `128×128` [forgotten_swamp_wanderer.png](src/main/resources/assets/swampwanderer/textures/entity/forgotten_swamp_wanderer.png).

### 2. Парна зброя: Twin Bog-Iron Fangs
- **Комбо та баланс ([SwampBalance.java](src/main/java/com/swampwanderer/SwampBalance.java), [WeaponEvents.java](src/main/java/com/swampwanderer/event/WeaponEvents.java)):** `+15%` за прямий melee-удар, максимум `+75%` (5 стеків), вікно комбо 60 тіків, автоматичне екіпірування лівого клинка.
- **Epic Fight ([EpicFightCompat.java](src/main/java/com/swampwanderer/compat/EpicFightCompat.java)):** реєструється лише під `ModList.get().isLoaded("epicfight")`, не змінюючи чужі анімації; власний пресет `swampwanderer:twin_fangs` із портованими з боса парними анімаціями, подовженим `MultiOBBCollider`, `data/*.json` масками/шлейфами, `item_skins` (`1.65`-блокова довжина) та текстурою `128×128` [twin_bog_iron_fangs.png](src/main/resources/assets/swampwanderer/textures/item/twin_bog_iron_fangs.png).

### 3. Маска: Forgotten Crown Mask (Curios)
- Окрема геометрія `bleeding_eyes_mask` (`128×128`) у [forgotten_crown_mask.geo.json](src/main/resources/assets/swampwanderer/geo/item/forgotten_crown_mask.geo.json) із коректним Z-виступом перед волоссям гравця.
- **`ForgottenCrownMaskCurioRenderer`** + **`EpicFightClientCompat`**: у бойовому режимі Epic Fight прив'язується до анімованого суглоба `Head` замість `Root`.

---

## Збірка, деплой та перевірка

Детальний ранбук та діагностика описані у скілі [build-and-deploy](.agents/skills/build-and-deploy/SKILL.md), а архітектурні діаграми — у [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

```powershell
python scripts/build_all.py
```

---

## Походження коду та відомі обмеження
- **Походження коду:** частина вихідних Java-файлів була відновлена через декомпілятор `CFR 0.152` і поступово рефакториться.
- **Збірка без Gradle:** проєкт компілюється через `javac` із курованим [javac_classpath.txt](scripts/javac_classpath.txt) і локальними шляхами з [project_config.json](scripts/project_config.json), тому для збірки на іншій машині потрібне відповідне середовище PrismLauncher або міграція на ModDevGradle.
- **Тести:** автоматизовані unit- або GameTest-тести наразі відсутні; перевірка якості виконується статичним валідатором JAR (`verify_128_jar.py`) та ручним тестуванням у клієнті.
