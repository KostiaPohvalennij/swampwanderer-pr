---
name: build-and-deploy
description: >-
  Compile the SwampWanderer NeoForge 1.21.1 mod JAR, verify modpack and asset integrity,
  and deploy to PrismLauncher, staging archives, or distribution ZIPs. Supports both the Gradle
  workflow (vst workspace) and the direct javac workflow (scripts/build_all.py).
  Don't use for 3D modeling or .bbmodel export without building (use geckolib-blockbench-pipeline instead).
---

# Build & Deploy Workflow (`swampwanderer`)

Проєкт підтримує **два рівноправні профілі збірки** (обидва на **Java 21**, **Minecraft 1.21.1**, **NeoForge 21.1.268+**, **GeckoLib 4.9.6**).

---

## Профіль 1: Gradle + `vst` Modpack (основний для `vst`)

1. **Компіляція JAR** (у `swampwanderer_neoforge/`):
   ```powershell
   .\gradlew.bat build --no-daemon
   ```
   Артефакт: `swampwanderer_neoforge\build\libs\swampwanderer-neoforge-1.21.1-1.0.0.jar`.

2. **Деплой у 4 обов'язкові шляхи** (перейменований як `swampwanderer-1.0.0.jar`):
   - `PrismLauncher\instances\Suffering on Vodni\minecraft\mods\swampwanderer-1.0.0.jar`
   - `staging\client\mods\swampwanderer-1.0.0.jar`
   - `staging\server\mods\swampwanderer-1.0.0.jar`
   - `mods_cache\swampwanderer-1.0.0.jar`

3. **Верифікація модпаку** (з кореня `vst`):
   ```powershell
   py scripts/verify_pack.py
   ```
   Очікуваний результат: `ALL VERIFICATION CHECKS PASSED.` (`errors=0`, `duplicates=0`, `missing_deps=0`, `invalid=0`).

4. **Перепакування архівів (за потреби):** `python scripts/build_pack.py` → `dist/vst-client-universal.zip`, `dist/vst-server-universal.zip`.

---

## Профіль 2: Прямий `javac` (`scripts/build_all.py`, локальні шляхи в `scripts/project_config.json`)

Використовуй лише якщо працюєш у середовищі без Gradle (напр. профіль Макса).

```powershell
python scripts/build_all.py --help
python scripts/build_all.py --skip-zip
python scripts/build_all.py --verify-only
```

| Exit Code | Етап | Дія |
| :--- | :--- | :--- |
| **`1`** | `javac` / AT setup | Перевір `stderr` і `build/logs/build.log`, виправ помилки Java або `scripts/javac_classpath.txt`. |
| **`2`** | Верифікація | Перевір UV в межах `[0, texture_width]` × `[0, texture_height]`, валідність JSON та відсутність UTF-8 BOM. |
| **`3`** | Деплой | Закрий запущений Minecraft / PrismLauncher (файловий лок) і повтори. |

*(Нагадування PowerShell 5.1: розділяй команди `;`, ніколи `&&` / `||`, не використовуй `Set-Content`/`Out-File -Encoding UTF8`.)*
