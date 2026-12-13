# Workspace Rules — `swampwanderer`

Ці базові правила діють для кореня проєкту `swampwanderer` (без YAML frontmatter — завжди активні `always_on`). Вузькі правила за масками файлів підвантажуються автоматично з пласкої теки `.agents/rules/*.md`.

## Основні інваріанти
- **Стек:** Minecraft `1.21.1`, NeoForge `21.1.268+`, Java 21, GeckoLib `4.9.6` (`128×128`), опціонально Epic Fight `21.17.3.1`, Weapons of Miracles `2.0.178`, Iron's Spellbooks `3.16.4`, JEI `19.64+`.
- **Скіли (`Agent Skills`):**
  - Компіляція Java (з compile-time `accesstransformer.cfg`), пакування, верифікація JAR і деплой у PrismLauncher / ZIP — лише через скіл `build-and-deploy` (`.agents/skills/build-and-deploy/SKILL.md`, точка входу `python scripts/build_all.py --help`).
  - Моделювання `128×128` 3D-сутностей/зброї, розфарбовування UV та експорт `.bbmodel` — через скіл `geckolib-blockbench-pipeline` (`.agents/skills/geckolib-blockbench-pipeline/SKILL.md`, точка входу `python scripts/export_to_blockbench.py --help`).
- **Shell (Windows PowerShell 5.1):** Розділяй команди через `;` (ніколи не використовуй `&&` або `||`). Ніколи не записуй `.json`, `.toml`, `.md`, `.cfg` чи `.bbmodel` через `Set-Content -Encoding UTF8` або `Out-File -Encoding UTF8` — у PowerShell 5.1 це додає UTF-8 BOM (`EF BB BF`) і блокується `PreToolUse`-хуком. Використовуй `write_file`/`edit_file` або Python з `encoding="utf-8"`.
- **Контракт хуків та логування (`.agents/hooks.json`, `scripts/log_utils.py`):**
  - Хуки зобов'язані завершуватись з `exit 0` і писати в `stdout` **виключно** JSON-відповідь (`PreToolUse`, `PostToolUse`, `Stop`), оскільки ненульовий код виходу або сторонній текст у `stdout` викликає *fail-open* (`allow`).
  - Уся діагностика хуків і помилки збірки пишуться строго у `stderr` та ротовані логи в gitignored-теці `build/logs/` (`hooks.jsonl` і `build.log`).
- **Перевірка кастомізацій:** В Antigravity CLI перевіряй активні скіли й хуки командами `/skills` (`/skills reload`) та `/hooks`; в Antigravity App — у `Settings > Projects > swampwanderer > Customizations`.
