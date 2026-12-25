# Безпека збережень, втрата й дублювання (`SAVE_SAFETY.md`)

> Звіт ґрунтується на фактах із коду `swampwanderer_neoforge/src/main/java` (без змін у коді й без оцінки балансу). Припущення позначені `[Припущення]`.

## 1. Додаткові слоти (`extraBag` — `27` слотів)

### 1.1. [ВИСОКО] Недосяжність слотів ванільного інвентаря `27..35` у `ACTION_DEPOSIT_VANILLA`
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L1467-L1502)
- **Факт:** у `handleExtraBagAction` перевірка `if (extraSlot < 0 || extraSlot >= PlayerProgressionData.EXTRA_BAG_SIZE)` (`EXTRA_BAG_SIZE = 27`) стоїть **до** гілки `if (action == ExtraBagActionPayload.ACTION_DEPOSIT_VANILLA)`, яка трактує `extraSlot` як індекс ванільного інвентаря `0..35`.
- **Наслідок:** Shift+ЛКМ по слотах ванільного інвентаря `27..35` мовчки ігнорується (немає втрати предметів, але є зламане перенесення).

### 1.2. [ВИСОКО] Тимчасова «заморозка» предметів при скиданні або зменшенні `CARRY_CAPACITY`
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L1394-L1422), [PlayerProgressionData.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/PlayerProgressionData.java#L347-L372)
- **Факт:** `DevActionPayload.RESET_OWN_RANKS` (або зменшення бонусу `CARRY_CAPACITY` у конфігу) обнуляє/зменшує `unlocked`, але не викидає предмети, які вже лежать у `extraBag[unlocked..26]`. У `handleExtraBagClick` забрати предмет із `extraSlot >= unlocked` дозволено (`if (extraSlot >= unlocked && !carried.isEmpty()) return;`), проте `ACTION_DROP_ONE/STACK/SWAP_*` блокуються на `L1503` (`if (extraSlot >= unlocked) return;`), а клієнтський UI показує лише `unlocked` слотів.
- **Наслідок:** предмети залишаються невидимими й недосяжними у NBT гравця, доки він знову не прокачає `CARRY_CAPACITY` або не помре з `keepInventory=false`.

### 1.3. [ВИСОКО] Смерть із `extraBag` та взаємодія зі сторонніми модами
- **Файли:** [ProgressionAttachments.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionAttachments.java#L17-L21), [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L670-L692)
- **Факт:** `PLAYER_PROGRESSION` зареєстровано з `.copyOnDeath()`. У `LivingDropsEvent` (коли `RULE_KEEPINVENTORY == false`) кожен предмет із `extraBag[0..26]` копіюється в `event.getDrops()` і **негайно** замінюється на `ItemStack.EMPTY`.
- **Ризик втрати `[Припущення]`:**
  - Якщо інший мод (наприклад, надгробки / смерть у безодні / захист інвентаря) скасує `LivingDropsEvent` без збереження/спавну `event.getDrops()`, предмети з `extraBag` **зникнуть назавжди**, бо з `PlayerProgressionData` вони вже стерті.
  - Якщо інший мод реалізує власний `keepInventory` без ванільного геймрулу `RULE_KEEPINVENTORY`, `extraBag` усе одно випаде.

### 1.4. [СЕРЕДНЬО] Мутація `ItemEntity` та запис у `extraBag` ще у фазі `ItemEntityPickupEvent.Pre`
- **Файли:** [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L754-L834)
- **Факт:** коли ванільний інвентар повний, `onItemPickupPre` одразу переносить стек у `extraBag`, зменшує/видаляє `itemEntity` і викликає `event.setCanPickup(TriState.FALSE)`.
- **Ризик `[Припущення]`:** за нормальної роботи NeoForge `discard()` не дає іншим модам підібрати предмет повторно, але якщо слухач із вищим/нижчим пріоритетом уже відклав логіку підбору або читає `event.getItemEntity().getItem()` у `Post`, можливі розбіжності обліку/дублювання з модами-магнітами чи логерами.
- Також `SOUL_XP_SHARD` (`L763-L782`) поглинається й знищується без перевірки `hasPickUpDelay()` чи `event.canPickup() == TriState.FALSE` (у `L784` ця перевірка стоїть уже **після** блоку осколків).

### 1.5. [НИЗЬКО] Нестандартна кнопка миші в `handleExtraBagClick`
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L1429-L1462)
- **Факт:** код коректно копіює/зменшує `carried` і `slotStack`, тож прямого дюпу при `button == 0/1` не виявлено. Проте перевірка `if (button == 1)` залишає будь-які інші значення `button` (2, 3, 99) у гілці «взяти/покласти весь стек».
- Також у `L1426-L1427` при `shiftDown` використовується `player.getInventory().add(slotStack)` (мутує `slotStack` in-place), після чого залишок пишеться назад — коректно, але без `player.getInventory().setChanged()` (замість цього покладається на `broadcastChanges()`).

### 1.6. [НИЗЬКО] Приховані умови `provider != null` при серіалізації `extraBag`
- **Файли:** [PlayerProgressionData.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/PlayerProgressionData.java#L531-L546), [PlayerProgressionData.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/PlayerProgressionData.java#L676-L688)
- **Факт:** у `deserializeNBT` `extraBag` **спочатку повністю очищається** (`L676-L678`), і лише потім завантажується під умовою `if (provider != null && ...)`.
- **Наслідок:** будь-який майбутній виклик `deserializeNBT(null, tag)` мовчки зітре всі `27` слотів `extraBag`.

## 2. Смерть, респавн та `getPersistentData()`

### 2.1. [СЕРЕДНЬО] Дані у `player.getPersistentData()` скидаються після смерті
- **Файли:** [LichKatanaCombat.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/compat/LichKatanaCombat.java#L48-L60), [WeaponAbilitySystem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/combat/WeaponAbilitySystem.java#L34), [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L132)
- **Факт:** у NeoForge 1.21.1 теги напряму в `player.getPersistentData()` (поза підтегом `PlayerPersisted`) не переносяться на нову сутність гравця після смерті або повернення з Енду.
- **Наслідок:** після смерті/респавну скидаються:
  - `swampwanderer_revolver_ammo` (при наступному `getAmmo` автоматично відновлюється до `MAX_AMMO = 6`);
  - `swampwanderer_revolver_reload_dmg` (прогрес перезарядки втрачається);
  - `swampwanderer_wa_cd_*` (кулдауни всіх здібностей зброї обнуляються);
  - `swampwanderer_bloodthirsty_*` (стаки/таймер).

### 2.2. [ВИСОКО] Експлойт уникнення смерті через вихід/рестарт під час вікна Хілера Lv 50
- **Файли:** [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L72), [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L461-L485), [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L618-L624), [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L637-L642)
- **Факт:** коли смертельний удар перехоплює пасивка Хілера Lv 50 («Друге дихання»), подія смерті скасовується, гравцю ставиться `1.0f HP`, і запис додається у RAM-мапу `DOWNED_PLAYERS`. Якщо за `6 с` не підняли — гравця вбиває `onPlayerTick`. Але при `onPlayerLoggedOut` (`L640`) запис просто видаляється (`DOWNED_PLAYERS.remove(...)`), і при рестарті RAM-мапа теж порожня.
- **Наслідок:** гравець у стані «при смерті» може вийти й зайти назад (або пережити рестарт) і залишитись живим із `1 HP` замість смерті.

### 2.3. [ІНФО] Прогресія та респавн
- **Файли:** [ProgressionAttachments.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionAttachments.java#L20), [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L88-L97)
- **Факт:** `PLAYER_PROGRESSION` має `.copyOnDeath()`, тому RPG-рівень, досвід, очки, ранги, магія, класи й `skillCooldownEndTicks` зберігаються після смерті. У `onPlayerRespawn` атрибути перераховуються й відновлюються повне HP та мана.

## 3. Перезахід і рестарт / краш сервера

### 3.1. [СЕРЕДНЬО] Вічні золоті серця від надлишкового щита Хілера Lv 35 після рестарту
- **Файли:** [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L70-L71), [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L401-L409), [ClassActiveSkillsHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassActiveSkillsHandler.java#L609-L616)
- **Факт:** таймер зняття щита (`OVERHEAL_SHIELD_END_TICK`, `OVERHEAL_SHIELD_AMOUNT`) зберігається лише в RAM, тоді як `target.setAbsorptionAmount(...)` пишеться у ванільний NBT сутності.
- **Наслідок:** при краші або рестарті сервера під час дії щита `AbsorptionAmount` не знімається автоматично (залишається до першого отримання шкоди або смерті).

### 3.2. [ВИСОКО] Моб назавжди лишається з `NoAI: 1b` після крашу/рестарту під час захвату
- **Файли:** [GrabCombatSystem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/combat/GrabCombatSystem.java#L58-L95)
- **Факт:** сесія захвату (`SESSIONS`) та початковий прапорець `targetWasNoAi` живуть тільки в RAM.
- **Наслідок:** якщо сервер аварійно зупиниться або перезапуститься, поки гравець тримає моба (чи боса), метод `release` не виконається — моб залишиться замороженим із `NoAI: 1b` у сейві світу.

### 3.3. [СЕРЕДНЬО] Неочищений стан Backstab при перезаході
- **Файли:** [LichKatanaCombat.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/compat/LichKatanaCombat.java#L274-L294)
- **Факт:** `TAG_BACKSTAB_EXEC_TICK`, `TAG_BACKSTAB_STRIKE_TICK`, `TAG_BACKSTAB_TARGET_UUID` та координати блокування пишуться в `persistentData`, а обробник `PlayerLoggedOutEvent` у `LichKatanaCombat` відсутній.
- **Наслідок:** якщо гравець вийде під час 1-секундного зникнення й зайде пізніше (коли `now >= execTick`), на першому ж тіку виконається `executePendingBackstab` — гравця може миттєво телепортувати до цілі (якщо вона ще завантажена/жива) або зняти ефект невидимості.

### 3.4. [НИЗЬКО] Втрата зарядів Ямато при перезаході/рестарті
- **Файли:** [ChimeraYamatoCombat.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/combat/ChimeraYamatoCombat.java#L50-L58)
- **Факт:** `STATES` (заряди `0..3` і прогрес) зберігається лише в RAM.
- **Наслідок:** при перезаході або рестарті накопичені заряди зникають без повернення витраченої мани. `[Припущення]` Можливо, навмисно як тимчасовий бойовий ресурс.

### 3.5. [ІНФО] Кулдауни класових навичок зберігаються надійно
- **Файли:** [PlayerClassData.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/PlayerClassData.java#L190-L196)
- **Факт:** `skillCooldownEndTicks` серіалізується в NBT як абсолютний `gameTime`, переживає смерть, зміну класу й рестарт сервера.

## 4. Зміна класу та Curios

### 4.1. [ІНФО] Зміна класу не губить очки, ранги й кулдауни
- **Файли:** [ClassAttributeApplier.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassAttributeApplier.java#L240-L295)
- **Факт:** `switchClassWithAntiAbuse` зберігає `perkRanks` і `skillCooldownEndTicks`, відновлює % HP та % мани (не лікує й не додає ману), прибирає модифікатори й тимчасові стани з `ClassActiveSkillsHandler.clearActiveRuntimeStates`.
- **Нюанс:** `activeClassTempEffects` (`PlayerClassData.java:198-202`) вичищається в `switchClassWithAntiAbuse`, але за фактом більшість сторонніх тимчасових ефектів (наприклад, бафи від зілль Алхіміка) у нього не реєструються.

### 4.2. [НИЗЬКО] `handleCurioSwap`
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L1533-L1578)
- **Факт:** перевіряє `isAlive()`, `!isSpectator()`, `containerMenu == inventoryMenu`, `canEquip()`, `canUnequip()`, `CuriosApi.isStackValid()`, а при свопі вимагає `carried.getCount() == 1`. Прямого способу дублювати предмет у коді не знайдено.
- **Нюанс:** `handleCurioSwap` викликає `player.containerMenu.broadcastChanges()`, не роблячи явного `syncTo(player)` або додаткової валідації `button` (у `L1499` своп лише при `button == 0`, що безпечно).
