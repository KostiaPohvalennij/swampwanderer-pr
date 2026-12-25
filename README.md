# Forgotten Swamp Wanderer (`swampwanderer`)

RPG-мод для **Minecraft 1.21.1 (NeoForge 21.1.268+)** з кастомними босами й зброєю, 3D-бронею класів, системою перековки, конфіг-керованими класами та перками, бойовим ядром у стилі Sekiro, кооперативним нокдауном, інтеграцією *Epic Fight*, *Weapons of Miracles* і *Iron's Spells 'n Spellbooks*, а також переробленим чорно-золотим UI.

> Поточний обсяг коду: **191 Java-файл (~51 006 рядків)**, **25 GeckoLib-геометрій** (`armor/`, `entity/`, `item/`), **604 ключі локалізації** (`uk_ua` / `en_us`).

---

## Основні модулі

### 1. Боси, 3D-моделі та полігон
- **Forgotten Swamp Wanderer (`ForgottenSwampWandererEntity`):** двофазний бос (`BossSkill`, `BossSkillScheduler`, `BossAbilityExecutor`, `BossTwinComboHandler`) із пуп'янками лотоса (`ExplosiveBudEntity`).
- **Queen Bee (`queen_bee.geo.json`):** `128×128` GeckoLib-модель боса.
- **Lich Gunslinger v3 (`bbmodels/lich_gunslinger_v3/`):** `256×256` модель боса (`246` кубів, `29` кісток, `glowmask` філактерія; кістка `hood` тимчасово порожня під окреме завдання).
- **Test Dummy (`TestDummyEntity` + `DummyDamageMeter`):** манекен для тестів із серверним підрахунком урону (останній удар/крит, сума, тривалість, DPS загальний і за 5 с, макс. удар, розбивка по типах шкоди), налаштуванням броні (`/swampclass dummyarmor`) і спливаючими цифрами.

### 2. Зброя босів і `WeaponAbilitySystem`
- **Lich Black Katana & Lich Walker Revolver (`LichKatanaCombat`):** комбо катани, **Shadow Step** з продовженням на утриманні (5% мани/с, регулювання дистанції `Alt+Scroll`), **Квен** (10 мани/с), бекстаб `Time Travel`, револьвер із 6 патронами, звичайним і зарядженим (25% мани, пробиття + `ROOT_STUN`) пострілом та перезарядкою після спустошення барабана (100 шкоди або вбивство).
- **Chimera Yamato (`ChimeraYamatoCombat`):** заряди, `Judgement Cut`, `Lightning Slash`, ефект `ELECTROSHOCK`.
- **Bloodsand Bastion (`BloodsandBastionCombat`):** рідний `SPEAR_GUARD` на `ПКМ`, **В'язка Броня** (синій купол Квена) на `Shift+ПКМ`, прицілювання й кидок зі слизовим поводком і притягуванням на `Mouse 4`.
- **Twin Bog-Iron Fangs (`TwinBogIronFangsItem`, `VineFangProjectileEntity`):** парні клинки з комбо-стеками, зрізом броні, гачком-лозою та коренями (`Mouse 4`).
- **Hive Crook (`HiveCrookItem`, `HiveCrookRadialScreen`):** посох хілера з радіальним меню заклинань Iron's Spells (*Blessing of Life*, *Healing Circle*, *Fortify*, *Firefly Swarm*).
- **Grab Gauntlet (`GrabCombatSystem`):** система захвату (заготовка під подальші анімації, dev-меню `F9`).
- **Уніфікація (`WeaponAbilitySystem` + `WeaponAbilityDamageSource`):** спільна точка для шкоди, мани, КД, тегування сутностей та винятків у конфігу — класові бонуси/перки за замовчуванням ігнорують здібності зброї.

### 3. Класи, підкласи та перки (`com.swampwanderer.classes`)
- Замінює стару систему спеціалізацій; усі числа, бонуси/дебафи та винятки описуються в `config/swampwanderer-classes.json` (`schema v13`).
- **Базові класи:** *Воїн*, *Маг*, *Дуелянт*, *Бойовий маг* (із власними дзеркальними перками на 50% / тригерах зброї та магії), *Мультиклас*.
- **Підкласи:** *Асасин*, *Берсерк*, *Танк* (група Воїна); *Маг стихій*, *Хілер*, *Алхімік* (група Мага).
- Відображення через спільний `ClassTraitPanel`, перемикання слотів з анти-абузом через синергію ваги броні, активні скіли на `C` (Lv 35) і `N` (Lv 50).

### 4. Броня, перековка і міцність
- **17 комплектів 3D-броні (`geo/armor/`):** стартові та ендгейм-сети класів (*Wayfarer*, *Blight Shroud*, *Bloodsand Champion*, *Crimson/Dreadnought/Celestial/Glacial/High Voltage/Infernal/Plague Paragon*, *Cinder/Dawn/Frost/Storm/Venomweaver*, *Gladiator*, *Goblin Slayer*, *Ironclad Bastion*).
- **Вага броні (`ArmorWeightSystem`):** `light` / `medium` / `heavy` впливають на стаміну ухиляння/блоку, i-frames, стабільність постави й коефіцієнт сумісності «Клас ↔ Своя броня».
- **Перековка (`com.swampwanderer.reforge`):** модифікатори (`ReforgeModifier`), камені перековки, рекомбобулятор (`RecombobulatorItem`), розширювач слотів (`ReforgeSlotExpanderItem`).
- **Міцність (`ItemStackNoBreakMixin`, `DurabilityEvents`):** предмети не зникають на 1 міцності, але отримують `-50%` до позитивних статів; на ковадлі прибрано ліміт «Too Expensive!».

### 5. Бойове ядро, магія та кооператив (Фази 1–5 `ROADMAP.md`)
- **Sekiro-механіки (`PostureCombatSystem`, `BerserkHeavyAttackSystem`):** постава/оглушення (`stagger`), `Perfect Guard / Parry` (відбиття снарядів + `Guard Counter`), `Guard Break`, `Riposte`, `Perfect Dodge`, ексклюзивний заряджений важкий удар Берсерка (`G`), `Hitstop` і тряска камери.
- **Магія та каталізатори (`IronsSpellbooksCompat`, `GrimoireBuffConfig`):** 12 магічних слотів у стилі Відьмака (`4×3` групи; 3 слоти однієї школи дають `+15%` сили школи), додаткове колесо вибору заклинань для посохів Iron's Spells, фоліанти-каталізатори, пасивка Алхіміка на AoE-хіл союзників зіллям і модульний каркас елементальних реакцій (`ElementalReactionSystem`).
- **Кооператив і PvP:** серверна таблиця агро/загрози (`ThreatSystem`), двофазний нокдаун (`CoopDownedSystem`: `0–15 с` на колінах, `15–30 с` лежачи за наявності Хілера з `HEALER_F50`), стартова пасивка підсвітки Хілера, дуелі 1v1 (`/duel`, стоп на `1 HP`) і глобальний PvP-множник шкоди.

### 6. Інтерфейс, HUD та будівельний бар'єр
- **Інвентар і прогресія (`InventoryTabsHandler`, `ProgressionScreen`, `SharedBagGrid`, `MagicSlotsGrid`):** спільна сітка предметів із прокруткою, Curios-меню (індикатор видимості), тема кольорів `InventoryThemeConfig`.
- **HUD (`SwampHudOverlay`, `DummyDamageHudOverlay`, `FloatingDamageRenderer`, `HudLayoutEditorScreen`, `SwampClientSettingsScreen`):** рольовий Party HUD, панель проків і КД, контекстні підказки клавіш під зброю в руці, редактор позицій HUD (Drag & Drop) і єдине меню налаштувань (`O`).
- **Location Barrier (`LocationBarrierBlock`, `LocationBarrierCollisionMixin`):** невидимий бар'єр локацій із колізією по всій осі `Y` та налаштуванням кольору.

---

## Документація проєкту
- [AGENTS.md](AGENTS.md) — глобальні правила, інваріанти й обмеження.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — мапа пакетів, шпаргалка точок підключення, таблиця конфігів, клавіш і команд, Mermaid-схеми.
- [docs/MODPACK_MODS.md](docs/MODPACK_MODS.md) — склад модпаку (`50` спільних + `8` серверних + `23` клієнтських модів).
- [docs/ROADMAP.md](docs/ROADMAP.md) — актуальний роадмап (Фази 1–5 виконано, відкладене та бриф для 3D).
- [docs/reports/](docs/reports/) — технічні аудити (`PROJECT_STATE`, `SAVE_SAFETY`, `MULTIPLAYER`, `LOCALIZATION`, `PERFORMANCE`).
- [CHANGELOG.md](CHANGELOG.md) — історія змін.

## Збірка
- **Gradle (`vst`):** у `swampwanderer_neoforge/` виконай `.\gradlew.bat build --no-daemon`, скопіюй JAR у 4 цільові папки та перевір `py scripts/verify_pack.py`.
- **Прямий `javac` (профіль Макса):** `python scripts/build_all.py --skip-zip` або `python scripts/build_all.py` (повний реліз із ZIP). Деталі — [.agents/skills/build-and-deploy/SKILL.md](.agents/skills/build-and-deploy/SKILL.md).
