---
description: Anti-monolith modularity, state cleanup, and dedicated-server safety rules for SwampWanderer
---

# Правила модульності та гігієни коду (`modularity.md`)

1. **Заборона монолітів і ліміти розміру файлів:**
   - **М'який ліміт:** `~500` рядків на один `.java` файл.
   - **Жорсткий ліміт:** `650` рядків. Створювати нові моноліти `>650` рядків заборонено.
   - Якщо файл наближається до `550–600` рядків — одразу розбивай його за відповідальністю в межах того ж пакета (package-private помічники + тонкий публічний фасад):
     - Мережа: `*Network` (фасад/реєстрація), `*Payloads` (записи пакетів), `*ServerHandlers` (серверна логіка).
     - Інтеграції (`compat/`): публічний фасад без сторонніх імпортів + package-private класи (`Ef*`, `Iss*`).
     - Клієнтські екрани/HUD (`client/`): оболонка `Screen` / `@EventBusSubscriber` + окремі `*View`, `*Panel`, `*InputController`.

2. **Життєвий цикл стану гравців (анти-витік пам'яті):**
   - Кожна статична `Map<UUID, ...>` зобов'язана мати метод очистки, який викликається у `PlayerLoggedOutEvent` (`ProgressionEvents.onPlayerLoggedOut`).
   - **Заборонено** зберігати посилання на `ServerPlayer`, `Entity` або `Level` як значення статичних мап між тіками — зберігай лише `UUID`, `int entityId` або `ResourceKey<Level>` і діставай гравця через `ServerLevel` / `PlayerList.getPlayer(uuid)`.

3. **Безпека виділеного сервера (`Dedicated Server`):**
   - Жодних top-level `net.minecraft.client.*` імпортів у спільних пакетах (`progression`, `combat`, `classes`, `event`, `entity`, `compat`, `block`, `reforge`).
   - Увесь клієнтський код живе в `com.swampwanderer.client` (або в класах із `@EventBusSubscriber(..., value = Dist.CLIENT)` / клієнтській секції `swampwanderer.mixins.json`).

4. **Ізоляція опціональних модів (`compat/`):**
   - Публічні фасади (`EpicFightSkillBridge`, `IronsSpellbooksCompat`) не повинні мати top-level імпортів `yesman.epicfight.*` або `io.redspace.*`.
   - Будь-який виклик іде через перевірку `ModList.get().isLoaded(...)` у package-private класи.

5. **Мережева валідація й тести:**
   - Кожен `playToServer` обробник перевіряє `null`, `Float.isFinite(...)`, ліміти довжини рядків, діапазони слотів та стан нокдауну (`CoopDownedSystem.isDowned`).
   - Нова нетривіальна математика (броня, класи, формули шкоди) та серіалізація конфігів покриваються швидкими JUnit 5 тестами у `swampwanderer_neoforge/src/test/java`.
