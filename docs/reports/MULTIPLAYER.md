# Виділений сервер, мультиплеєр і довіра до пакетів (`MULTIPLAYER.md`)

> Звіт ґрунтується на фактах із коду `swampwanderer_neoforge/src/main/java` (без змін у коді й без оцінки балансу). Припущення позначені `[Припущення]`.

## 1. Ризики крашу виділеного сервера (клієнтські класи поза `client/`)

На виділеному сервері класи `net.minecraft.client.*`, `com.mojang.blaze3d.*` і `com.swampwanderer.client.*` відсутні. Прямий імпорт або неізольований виклик призводить до `NoClassDefFoundError` / `ClassNotFoundException`.

| Ризик | Файл і рядки | Що саме знайдено |
|---|---|---|
| **ВИСОКО** | [ReforgeStoneItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/reforge/ReforgeStoneItem.java#L5) (`L5`, `L37`) | Прямий top-level `import net.minecraft.client.gui.screens.Screen;` і виклик `Screen.hasShiftDown()` у спільному `Item` класі (`appendHoverText`). |
| **ВИСОКО** | [ClassGeoArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/ClassGeoArmorItem.java#L6-L7) (`L6-L7`, `L256`), [BlightShroudArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/BlightShroudArmorItem.java#L7-L8), [ShadowAssassinArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/ShadowAssassinArmorItem.java#L6-L7), [WayfarerWarriorArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/WayfarerWarriorArmorItem.java#L5), [ApprenticeMageArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/ApprenticeMageArmorItem.java#L6), [ElementalMageArmorItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/ElementalMageArmorItem.java#L6) | Прямі імпорти `net.minecraft.client.Minecraft` та/або `net.minecraft.client.model.HumanoidModel` у спільних `ArmorItem` класах; у `appendHoverText` викликається `Minecraft.getInstance()`. `[Припущення]` Серверний мод або команда пошуку/серіалізації тултіпів (наприклад, при читанні описів на сервері) впаде. |
| **ВИСОКО** | [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L501) (`L501`, `L526`) | Пряме звернення до `com.swampwanderer.client.ProgressionClientState.getData()` без внутрішнього `ClientOnly` класу або перевірки `FMLEnvironment.dist.isClient()`. |
| **СЕРЕДНЬО** | [ReforgeEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/reforge/ReforgeEvents.java#L332) | Прямий виклик `net.minecraft.client.Minecraft.getInstance().player` усередині `ItemTooltipEvent` у класі, зареєстрованому на спільному `GAME` bus без `Dist.CLIENT`. |
| **СЕРЕДНЬО** | [EpicFightCompat.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/compat/EpicFightCompat.java#L165-L193) | Прямі виклики `Minecraft.getInstance()`, `ShoulderSurfingCompat`, `InventoryTabsHandler` у спільному класі (`getAimPitch`, `getAimYaw`, тощо). |
| **СЕРЕДНЬО** | [WeaponTransformConfig.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/WeaponTransformConfig.java#L5) (`L5`, `L49`) | `import com.mojang.blaze3d.vertex.PoseStack;` у спільному пакеті `item/` — впаде, якщо будь-який серверний код звернеться до класу. |
| **НИЗЬКО** | [LocationBarrierBlock.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/block/LocationBarrierBlock.java#L5) | Top-level імпорт `LocationBarrierColorScreen` (виклик ізольований у `ClientOnly`, але імпорт у спільному `Block`-класі небезпечний при рефакторингу). |
| **НИЗЬКО** | [SwampJeiPlugin.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/compat/SwampJeiPlugin.java#L4-L11) | Клієнтські імпорти (`InventoryTabsHandler`, `InventoryScreen`, `Rect2i`) — безпечно лише доти, доки JEI викликає плагін тільки на клієнті `[Припущення]`. |

*(У `ProgressionNetwork.java` та `ShadowStepAirFix.java` клієнтські виклики вже загорнуті у `FMLEnvironment.dist.isClient()` / `ClientPart`, у `ChimeraYamatoItem.java` — у `ClientSheathCheck`.)*

## 2. Баги й десинхронізація при 2+ гравцях

### 2.1. [ВИСОКО] `WeaponBalanceConfig` і `ArmorBalanceConfig` не синхронізуються клієнтам
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L1307-L1315)
- **Факт:** `SyncPayload` передає тільки `dataTag`, `ProgressionConfig` і `classConfigJson`.
- **Наслідок:** якщо сервер змінив конфіги зброї чи броні, клієнти бачать локальні значення зі свого диска (інші підказки/цифри).

### 2.2. [СЕРЕДНЬО] Чужі гравці відображають твій стан Ямато
- **Файли:** [ChimeraYamatoItem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/item/ChimeraYamatoItem.java#L140-L162)
- **Факт:** `inventoryTick` для будь-якого `LivingEntity holder` перевіряє `ChimeraYamatoClientHandler.getClientCharges()` (статичний стан **локального** гравця).
- **Наслідок:** інший гравець із Ямато використовує кількість зарядів локального клієнта, а не власну.

### 2.3. [СЕРЕДНЬО] `TwinBogIronFangsRenderer` ховає клинки чужих гравців за ID локального гравця
- **Файли:** [TwinBogIronFangsRenderer.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/client/TwinBogIronFangsRenderer.java#L35-L54)
- **Факт:** `shouldHideHeldBlade` перевіряє `p.getOwnerId() == mc.player.getId()` і для `FIRST_PERSON_*`, і для `THIRD_PERSON_*`.
- **Наслідок:** коли ти кидаєш свій клинок, він зникає в руках інших гравців у твоєму полі зору (і не зникає в руках гравця, який кинув свій).

### 2.4. [СЕРЕДНЬО] Хибна атрибуція бафів Хілера в команді
- **Файли:** [ClassCombatCoreHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassCombatCoreHandler.java#L835-L875)
- **Факт:** `resolveBuffCaster` у випадку відсутності `effectSource` шукає будь-якого гравця в радіусі `16` блоків (`bestDistSq = 256.0`), який кастував non-attack заклинання протягом останніх `2` тіків.
- **Наслідок:** якщо поруч стоїть Хілер і щойно кастував баф, будь-який інший баф без `effectSource` (від іншого гравця, їжі, маяка чи зілля) отримає бонуси Хілера до тривалості та щитів.

### 2.5. [СЕРЕДНЬО] Колізія лікування двох Хілерів по одній цілі
- **Файли:** [ClassCombatCoreHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassCombatCoreHandler.java#L56-L58), [ClassCombatCoreHandler.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/classes/ClassCombatCoreHandler.java#L82-L91)
- **Факт:** `RECENT_SPELL_HEAL_TICK` / `BONUS` / `CASTER` зберігаються в мапах по `target.getUUID()` одним записом.
- **Наслідок:** якщо два Хілери лікують одного союзника протягом `2` тіків, другий перезапише бонус і автора першого лікування.

### 2.6. [СЕРЕДНЬО] Непотокобезпечні мапи та відсутнє очищення
- **Файли:** [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L64-L66), [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L837-L841)
- **Факт:** `CRIT_EVENT_TICK`, `BLOODLUST_STATE`, `DUELIST_HIT_COUNT` — звичайні `HashMap` (не `ConcurrentHashMap`); `CRIT_EVENT_TICK` не очищається в `onPlayerLoggedOut`.

### 2.7. [СЕРЕДНЬО] Захват іншого гравця (`PvP`)
- **Файли:** [GrabCombatSystem.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/combat/GrabCombatSystem.java#L178-L209)
- **Факт:** `findGrabTarget` шукає будь-який `LivingEntity` (`e != player && e.isAlive() && !e.isSpectator()`) — **без** виключення `Player` (або перевірки PvP/FTB Teams).
- **Наслідок:** у мультиплеєрі гравець може захопити іншого гравця. `[Припущення]` Поведінка клієнта жертви під час утримання може конфліктувати з її камерою/вводом.

## 3. Аудит пакетів `playToServer` (довіра сервера до клієнта)

У [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L614-L993) зареєстровано **26** `playToServer` пакетів.

### 3.1. [КРИТИЧНО] `GodOfWarDodgePayload(isDoubleTap, CompoundTag args)` (`L748-L757`)
- **Файли:** [ProgressionNetwork.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionNetwork.java#L748-L757), [ProgressionEvents.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/progression/ProgressionEvents.java#L257-L262), [EpicFightSkillBridge.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/compat/EpicFightSkillBridge.java#L843-L938)
- **Факти:**
  1. `swampwanderer_last_dodge_tick = now` ставиться **до** перевірки, чи ухиляння реально відбулося та чи вистачає витривалості → спам пакета дає **постійний імунітет до `SONIC_BOOM` Вардена**.
  2. Сервер приймає довільний `CompoundTag args`: `faceYaw` і `moveYaw` не перевіряються на `Float.isFinite(...)` (на відміну від `yRot`).
  3. Прапорець `hasShadowStepHold` / `shadowStepHold` записується без перевірки, чи гравець взагалі у `shadow_step`.
  4. `step` телепортує гравця до `4` блоків у напрямку клієнтського `yRot` (є перевірка `sl.noCollision`, але немає перевірки реального напрямку руху).

### 3.2. [ВИСОКО] `RevolverShootPayload(charged, yaw, pitch)` (`L772-L782`) і `KatanaBackstabPayload(yaw, pitch)` (`L783-L793`)
- **Факти:** сервер використовує клієнтські `yaw` і `pitch` напряму без перевірки `Float.isFinite(...)` і без обмеження відхилення від реального `player.getYRot()` / `player.getXRot()`.
- **Наслідок:** модифікований клієнт може стріляти або телепортуватися за спину цілі в будь-якому напрямку (`360°`).

### 3.3. [ВИСОКО] `YamatoActionPayload(ACTION_SWING_SLASH)` (`L952-L958`)
- **Файли:** [ChimeraYamatoCombat.java](file:///c:/Users/POHLAVA2008/Desktop/vst/swampwanderer_neoforge/src/main/java/com/swampwanderer/combat/ChimeraYamatoCombat.java#L94-L116)
- **Факт:** сервер перевіряє лише `isHoldingYamato`, `charges > 0` та кулдаун `6` тіків — **не** перевіряє, чи гравець реально виконав атаку/замах.
- **Наслідок:** спам пакета дозволяє безкінечно випускати `LightningSlashProjectileEntity` кожні `6` тіків без удару.

### 3.4. [СЕРЕДНЬО] `DetachVineFangPayload` (`L696-L709`)
- **Факт:** на кожен отриманий пакет без rate-limit викликається `serverPlayer.level().getEntitiesOfClass(VineFangProjectileEntity.class, inflate(48.0))` (куб `96×96×96`).
- **Наслідок:** спам пакета створює зайве навантаження на серверний потік.

### 3.5. [СЕРЕДНЬО] `SwitchClassSlotPayload` (`L869-L925`)
- **Факт:** немає кулдауну на перемикання класів і немає перевірки, чи гравець у бою (хоча є `switchClassWithAntiAbuse` для HP/мани).
- **Наслідок:** гравець може перемикати класи миттєво в будь-який момент бою (наприклад, перед ударом/хілом).

### 3.6. [СЕРЕДНЬО] `SetDodgeStylePayload` (`L710-L720`)
- **Факт:** сервер безумовно зберігає `data.setMulticlassEnderstep(payload.enderstep())`, не перевіряючи, чи відкритий у гравця мультиклас.

### 3.7. [СЕРЕДНЬО] `QuenGuardStatePayload` (`L794-L810`) і `RevolverStancePayload` (`L758-L771`)
- **Факт:** сервер довіряє булевому прапорцю від клієнта (`blocking` / `active`), хоча перевіряє наявність `LichBlackKatanaItem` у головній руці.

### 3.8. [НИЗЬКО / Захищено] Решта пакетів
- `SaveDevConfigPayload` (`L632`), `DevActionPayload` (`L642`): перевіряється `canUseDevMenu` (`hasPermissions(2)` або singleplayer+creative).
- `SetLocationBarrierColorPayload` (`L811`): перевіряється `canConfigure`, `isLoaded(pos)` і дистанція `<= 64` бл.
- `UpgradePassivePayload` (`L614`), `UpgradeClassPerkPayload` (`L827`), `ActiveSkillActionPayload` (`L623`), `EquipBuiltInSpellPayload` (`L651`): перевіряються очки, ліміти рівнів і пререквізити на сервері.
- `ExtraBagClickPayload` / `ExtraBagActionPayload` / `CurioSwapPayload`: перевіряються `isAlive()`, `!isSpectator()`, `containerMenu == inventoryMenu` (баг індексу `27..35` див. у `SAVE_SAFETY.md`).
- `BloodsandActionPayload` (`L986`), `GrabActionPayload` (`L926`), `ActivateQuenPayload` (`L669`), `CastBuiltInSpellPayload` (`L660`), `CastWeaponAbilityPayload` (`L678`), `CastHiveCrookSpellPayload` (`L687`), `ActivateClassSkillPayload` (`L860`): валідують предмет/ресурси/кулдауни на сервері.
