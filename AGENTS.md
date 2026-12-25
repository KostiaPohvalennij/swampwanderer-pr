# Workspace Rules — `swampwanderer`

Базові правила для кореня проєкту `swampwanderer` (завжди активні `always_on`). Додаткові правила за масками файлів — у `.agents/rules/*.md`.

## Стек
- **Minecraft:** `1.21.1`, **NeoForge:** `21.1.268+`, **Java:** `21`.
- **Обов'язкові залежності:** `GeckoLib 4.9.6`, `Curios 9.6.1`.
- **Опціональні інтеграції (`ModList.get().isLoaded(...)`):** `Epic Fight 21.17.3.1`, `Weapons of Miracles 2.0.178`, `Iron's Spells 'n Spellbooks 3.16.4` (`irons_lib 2.4.0`), `JEI 19.64+`, `FTB Teams` (через рефлексію в `ClassAllyHelper`).

## Два профілі збірки та верифікації
- **Gradle (`vst`):** у `swampwanderer_neoforge/` запускай `.\gradlew.bat build --no-daemon` → артефакт `build\libs\swampwanderer-neoforge-1.21.1-1.0.0.jar`, деплой у 4 шляхи (`PrismLauncher`, `staging/client`, `staging/server`, `mods_cache`), перевірка з кореня `vst`: `py scripts/verify_pack.py`. Деталі — `.agents/skills/build-and-deploy/SKILL.md`.
- **Прямий `javac` (профіль Макса):** `python scripts/build_all.py --help` (`--skip-zip`, `--verify-only`) через `scripts/project_config.json`.

## Архітектурні інваріанти
- **Dedicated Server Safety:** жодних клієнтських імпортів (`net.minecraft.client.*`, `com.swampwanderer.client.*`) у common/server пакетах (`classes`, `combat`, `compat`, `entity`, `item`, `progression`, `reforge`). Усі бойові та рухові `playToServer` пакети мають перевіряти `isAlive()`, `!isSpectator()`, `!CoopDownedSystem.isDowned(...)` і `!BloodsandBastionCombat.isPlayerControlsLocked(...)`.
- **`WeaponAbilitySystem`:** уся шкода, мана, кулдауни та ефекти здібностей зброї (Катани Ліча, Револьвера, Ямато, Тризубця, Болотних Ікл, Посоха-Вулика, проків броні) проходять через `WeaponAbilitySystem`, щоб класи та перки автоматично їх ігнорували. Не додавай перевірки конкретної зброї в код класів.
- **Союзники:** завжди використовуй `ClassAllyHelper.isAlly(...)` (враховує ванільні команди, приручених мобів, `FTB Teams` і активні дуелі `PvpDuelSystem`).
- **UI та локалізація:** кольори бери лише з `InventoryThemeConfig` (без хардкоду hex у нових екранах); видимі гравцю рядки додавай через `Component.translatable(...)` з паритетом у `assets/swampwanderer/lang/uk_ua.json` та `en_us.json` (зараз `604 / 604` ключів). Перевіряй різні GUI Scale.
- **Epic Fight `21.17.3.1`:** ніколи не викликай `resetLivingAnimations()` (стирає `compositeLivingAnimations` зброї); для запису в `Pose` використовуй `pose.putJointData(...)`; не змінюй вбудовані файли `epicfight:*` і `wom:*`.
- **Обробка помилок:** не залишай порожніх `catch (Exception/Throwable)` — логуй із контекстом (у коді щотіку/щокадру — лише один раз).

## Shell, UTF-8 і хуки
- **Windows PowerShell 5.1:** розділяй команди через `;` (не `&&` / `||`). Не пиши `.json`, `.toml`, `.md`, `.cfg`, `.bbmodel` через `Set-Content -Encoding UTF8` / `Out-File -Encoding UTF8` (додає UTF-8 BOM `EF BB BF`). Використовуй `write_file`/`edit_file` або Python з `encoding="utf-8"`.
- **Хуки (`.agents/hooks.json`, `scripts/log_utils.py`):** зобов'язані завершуватись з `exit 0` і писати у `stdout` лише JSON (`PreToolUse`, `PostToolUse`, `Stop`); діагностика йде в `stderr` і `build/logs/`.
- **Куди дивитись далі:** [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/ROADMAP.md](docs/ROADMAP.md) · [docs/MODPACK_MODS.md](docs/MODPACK_MODS.md) · [docs/reports/](docs/reports/).
