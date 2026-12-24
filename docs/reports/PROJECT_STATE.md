# Стан проєкту SwampWanderer (`PROJECT_STATE.md`)

> Згенеровано на основі коду у `swampwanderer_neoforge/src/main/java` (без оцінки балансу). Припущення позначені `[Припущення]`.

## 1. Стек і розмір кодової бази
- **Платформа:** NeoForge `1.21.1`, Epic Fight `21.17.3.1`, Iron's Spellbooks, Curios, GeckoLib, JEI.
- **Код:** `170` Java-файлів у `15` пакетах (~`47 600` рядків), включно з `client/` (`55` файлів, `16 590` р.), `classes/` (`17` файлів, `5 333` р.), `progression/` (`9` файлів, `4 590` р.), `compat/` (`7` файлів, `3 628` р.), `item/` (`21` файл, `3 370` р.), `entity/` + `entity/boss/` (`16` файлів, `3 738` р.), `combat/` (`7` файлів, `2 181` р.), `reforge/` (`9` файлів, `1 421` р.), `event/` (`6` файлів, `882` р.), `mixin/` (`13` файлів, `720` р.).
- **Міксини (`swampwanderer.mixins.json`):** `6` спільних (`LocationBarrierCollisionMixin`, `EnderStepFixMixin`, `RangedAttributeAccessor`, `TrueInvisibilityKeepMixin`, `SpellPowerClassMixin`, `ItemStackNoBreakMixin`) та `10` клієнтських (`InventoryScreenMixin`, `CreativeArmorTabMixin`, `ReforgeSlotGlowMixin`, `HotbarSlotGlowMixin`, `GrabArmPoseMixin`, `GrabCameraMixin`, `4` підкласи `InvisibleEquipmentMixin`).
- **Конфіги:** `swampwanderer-classes.json` (`schemaVersion = 13`), `ProgressionConfig`, `WeaponBalanceConfig`, `ArmorBalanceConfig`, `WeaponTransformConfig`, `GrabConfig`, `InventoryThemeConfig`.

## 2. Що реалізовано

### Прогресія та UI
- `ProgressionAttachments` (`PLAYER_PROGRESSION` з `.copyOnDeath()`), `PlayerProgressionData` (RPG-рівень, досвід, очки, пасивні/активні/магічні ранги, `12` магічних слотів, `extraBag` на `27` слотів).
- `InventoryTabsHandler`, `SharedBagGrid`, `MagicSlotsGrid`, `ProgressionScreen`, `InventoryThemeConfig` + `InventoryThemeScreen` (усі кольори через систему тем у нових екранах).
- `SpellRadialScreen` та `HiveCrookRadialScreen` для радіального вибору заклинань.
- `ProgressionLocalization` для підміни перекладів на клієнті.

### Класова система (`classes/`, schema v13)
- `2` базові класи (`Воїн`, `Маг`), `6` підкласів (`Асасин`, `Берсерк`, `Танк`, `Маг стихій`, `Хілер`, `Алхімік`), `2` мультикласи (`Дуелянт`, `Бойовий маг`).
- `58` пасивних/спеціальних/фінальних перків (`ClassPerk`, `ClassActiveSkillsHandler`) + `5` перків Дуелянта і `5` дзеркальних перків Бойового мага (`ClassDuelistHandler`).
- Списки характеристик у конфігу (`ClassConfig.classTraits`), динамічні модифікатори атрибутів (`ClassAttributeApplier`), антиабуз перемикання класу (`switchClassWithAntiAbuse`).
- Синергія груп магічних слотів `I–IV` (`IronsSpellbooksCompat.applySlotGroupSynergyBonuses`).
- `ClassUniqueAbilityRegistry` для унікальних класових здібностей.
- `SpellPowerClassMixin` для масштабування сили заклинань за роллю/школою.
- `ClassAllyHelper` (підтримка FTB Teams через рефлексію), `ClassClientSoundHandler` (тихі кроки Асасина).

### Універсальна система «Здібність зброї» (`combat/`)
- `WeaponAbilityDamageSource` (обгортка над `DamageSource` з `abilityId`).
- `WeaponAbilitySystem`: стек контексту, `dealDamage`, `applyEffect`, `tryConsumeMana`/`tryDrainAllMana`, кулдауни `swampwanderer_wa_cd_*`, тегування снарядів/AoE (`EntityJoinLevelEvent`), трекінг класових проків і множників для перезарядки.
- `ClassConfig.weaponAbilityExceptions` (за замовчуванням усі `false` — класові бонуси/перки не діють на здібності зброї).
- Універсальні гейти в `ClassCombatCoreHandler`, `ClassDuelistHandler`, `ClassActiveSkillsHandler`, `ProgressionEvents`, `EpicFightSkillBridge`, `IronsSpellbooksCompat`.

### Зброя та бойові механіки
- **Катана Ліча (`LichBlackKatanaItem`, `LichKatanaCombat`, `ShadowStepAirFix`, Квен):** повністю переведена на `WeaponAbilitySystem` (`revolver_normal`, `revolver_charged`, `revolver_reload`, `backstab`, `quen`, `step`, `shadow_step`).
- **Тризубець Славути (`BloodsandBastionItem`, `BloodsandBastionCombat`, `BloodsandBastionClientHandler`, `SlimeTridentProjectileEntity`, `QuenRenderer`):** блок `SPEAR_GUARD`, В'язка Броня (`Shift + ПКМ`), прицілювання/кидок (`M4`) зі слизовим поводком.
- **Ямато Хімери (`ChimeraYamatoItem`, `ChimeraYamatoCombat`, `ChimeraYamatoClientHandler`, `LightningSlashProjectileEntity`, `JudgementCutEntity`):** заряд мани (`3` заряди), хвилі блискавок, Електрошок, Judgement Cut.
- **Посох-Вулик (`HiveCrookItem`, `HiveCrookRadialScreen`):** каст 4 заклинань Iron's Spellbooks через радіальне коло.
- **Парні Болотні Ікла (`TwinBogIronFangsItem`, `TwinBogIronFangsOffhandItem`, `VineFangProjectileEntity`, `WeaponEvents`):** дуал-рендер, комбо, кидок із корінням.
- **Захват (`GrabCombatSystem`, `GrabClientHandler`, `GrabConfig`, `GrabDevScreen`, `GrabArmPoseMixin`, `GrabCameraMixin`).**
- **Болванка (`TestDummyEntity`, `DummyDamageMeter`, `DummyDamageHudOverlay`):** віртуальне HP (`1000/2000/3000`), серверний лічильник шкоди, DPS (за бій і за `5 с`), розбивка по `4` категоріях, скид через `8 с` або `ПКМ`/`Shift+ПКМ`, підсумок у чат із назвою зброї.

### Броня, перековка, бос, оточення
- **Броня:** `WayfarerWarriorArmorItem`, `ApprenticeMageArmorItem`, `ShadowAssassinArmorItem`, `BlightShroudArmorItem`, `ClassGeoArmorItem`, `ElementalMageArmorItem`, `ArmorDefenseHandler` (гіперболічне зменшення шкоди).
- **Перековка (`reforge/`):** `ItemRarity`, `ReforgeModifier`, `ReforgeHelper`, `ReforgeEvents`, `ReforgeStoneItem`, `RecombobulatorItem`, `ReforgeSlotExpanderItem`, `ReforgeSmithingRecipe`.
- **Бос і світ:** `ForgottenSwampWandererEntity` + `entity/boss/*` (`BossArenaCommand`, `ExplosiveBudEntity`, `PetalProjectileEntity`, `RootLashProjectileEntity`, `SinkingMireZoneEntity`, `ToxicGlobEntity`), `LocationBarrierBlock` + `LocationBarrierRenderer` + `LocationBarrierColorScreen`.

### Діагностика й логування
- У `9` файлах (`BloodsandBastionClientHandler`, `ChimeraYamatoClientHandler`, `GrabClientHandler`, `InventoryThemeConfig`, `RenderBloodsandBastion`, `ShoulderSurfingCompat`, `BloodsandBastionCombat`, `GrabCombatSystem`, `GrabConfig`) у `33` порожніх `catch`-блоках додано SLF4J-логування (`logOnce` для щотікових/щокадрових шляхів).

## 3. Що в роботі / частково зроблено
- **Міграція решти зброї на `WeaponAbilitySystem`:** переведена катана Ліча та касти `castWeaponRootSpell`/`castHiveCrookSpell`. У `BloodsandBastionCombat`, `ChimeraYamatoCombat`, `SlimeTridentProjectileEntity`, `LightningSlashProjectileEntity`, `JudgementCutEntity`, `VineFangProjectileEntity`, `GrabCombatSystem` шкода ще йде повз `WeaponAbilitySystem.dealDamage`.
- **Порожні `catch` у класових/сумісних файлах:** не залоговані `7` блоків у `ClassAllyHelper` (`L61, L75`), `ClassClientSoundHandler` (`L67`), `EpicFightSkillBridge` (`L353`), `IronsSpellbooksCompat` (`L829, L836`), `ShadowStepAirFix` (`L129, L144`).
- **Локалізація:** значна частина рядків UI, перків, тултіпів броні/перековки та повідомлень досі вписана кирилицею в Java (`597` рядків у `41` файлі — див. `LOCALIZATION.md`).
- **Безпека виділеного сервера та збережень:** див. `MULTIPLAYER.md` і `SAVE_SAFETY.md` (виявлено прямі клієнтські імпорти, невалідовані пакети, `extraBag` `27..35` баг депозиту).
- **Git / PR:** локальні правки ще не запушені на GitHub (за `gemini.md` — PR #11 відкритий, пуш тільки за явною командою).

## 4. Що заплановано (за наявними заглушками в коді)
- Реалізація унікальної здібності Воїна `"warrior:grab"` (`ClassUniqueAbilityRegistry`, зараз `enabled: false`).
- Повна міграція іншої зброї босів на `WeaponAbilitySystem`.
- Перенесення решти захардкоджених рядків у `uk_ua.json` та `en_us.json`.
- Винесення клієнтських посилань із спільних класів (`ReforgeStoneItem`, `*ArmorItem`, `ReforgeEvents`, `ProgressionEvents`, `EpicFightCompat`, `WeaponTransformConfig`).
- Кешування `ClassStatCalculator.compute` і `ReforgeHelper.collectEquippedBonuses` (див. `PERFORMANCE.md`).

## 5. Відомі пастки
- **Epic Fight `ClientAnimator.resetLivingAnimations()`:** не викликати — стирає `compositeLivingAnimations` зброї (за `gemini.md`).
- **Epic Fight `Pose.orElseEmpty(joint)`:** не вставляє новий `JointTransform` у мапу (за `gemini.md`).
- **Рефлексія що тіку:** `BloodsandBastionCombat.ensureSpearGuardEnabled` викликає `getDeclaredField` на клієнті й сервері що тіку, поки тримаєш тризубець.
- **Несинхронізовані конфіги:** `WeaponBalanceConfig` і `ArmorBalanceConfig` не передаються сервером клієнту (у `SyncPayload` лише `ProgressionConfig` і `ClassConfig`).
- **Локальний стан у спільному коді:** `ChimeraYamatoItem` бере клієнтські заряди локального гравця; `TwinBogIronFangsRenderer` перевіряє `mc.player.getId()`.
- **Додаткові слоти `extraBag`:** у `ACTION_DEPOSIT_VANILLA` індекси `27..35` відхиляються перевіркою `extraSlot >= EXTRA_BAG_SIZE (27)`.
- **Клієнтські класи в спільних файлах:** `ReforgeStoneItem`, `*ArmorItem`, `ReforgeEvents`, `ProgressionEvents`, `EpicFightCompat`, `WeaponTransformConfig`.
- **`player.getPersistentData()`:** у NeoForge 1.21.1 дані поза `PlayerPersisted` втрачаються при смерті (патрони револьвера, прогрес перезарядки, `swampwanderer_wa_cd_*`).
- **Потік рендера:** `InventoryTabsHandler.onRenderHud` та рендерери `TwinFangs` виконують `getEntitiesOfClass` щокадрово.
- **Тимчасові стани в RAM:** `DOWNED_PLAYERS`, `OVERHEAL_SHIELD_AMOUNT`, `ACTIVE_GRABS` не переживають перезахід/рестарт (ризик уникнення смерті, вічного `AbsorptionAmount` або `NoAI: 1b` на мобі).
