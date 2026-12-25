# Аудит локалізації (`LOCALIZATION.md`)

> Звіт перелічує захардкоджені тексти в `swampwanderer_neoforge/src/main/java` (`597` рядків із кирилицею у `41` файлі), згруповані за призначенням із готовими ключами та перекладами для `uk_ua.json` і `en_us.json`. Код і мовні файли **не змінювались**. Припущення позначені `[Припущення]`.
> Новий `DummyDamageHudOverlay` / `DummyDamageMeter` уже повністю локалізований через `Component.translatable`.

## 1. Бойові повідомлення, предмети та підказки подій

| Файл:рядок | Ключ | `uk_ua` | `en_us` |
|---|---|---|---|
| `ClassActiveSkillsHandler.java:143` | `message.swampwanderer.class.no_special_35` | `Немає активної класової навички (35 р.).` | `No active class skill (Lv. 35).` |
| `ClassActiveSkillsHandler.java:172` | `message.swampwanderer.class.no_final_50` | `Немає активної фінальної навички (50 р.).` | `No active final skill (Lv. 50).` |
| `ClassActiveSkillsHandler.java:181` | `message.swampwanderer.class.on_cooldown` | `%s на перезарядці: %s с` | `%s on cooldown: %s s` |
| `ClassActiveSkillsHandler.java:218` | `message.swampwanderer.class.rage_active` | `Лють! (%s с: шв.атаки +%s%%, вхідна +%s%%)` | `Rage! (%s s: atk speed +%s%%, incoming +%s%%)` |
| `ClassActiveSkillsHandler.java:247` | `message.swampwanderer.class.taunt_active` | `Виклик! Спровоковано ворогів: %s (%s с)` | `Taunt! Enemies provoked: %s (%s s)` |
| `ClassActiveSkillsHandler.java:263` | `message.swampwanderer.class.bastion_active` | `Бастіон активний! (%s с: -%s%% шкоди союзникам за спиною)` | `Bastion active! (%s s: -%s%% dmg to allies behind)` |
| `ClassActiveSkillsHandler.java:280` | `message.swampwanderer.class.overload_active` | `Перевантаження! (%s с: без КД стихій, мана ×%s)` | `Overload! (%s s: no elemental CD, mana ×%s)` |
| `ClassActiveSkillsHandler.java:305` | `message.swampwanderer.class.no_downed_ally` | `Немає союзника у вікні спасіння поруч!` | `No downed ally nearby to revive!` |
| `ClassActiveSkillsHandler.java:317` | `message.swampwanderer.class.revived_caster` | `Ви підняли союзника %s!` | `You revived ally %s!` |
| `ClassActiveSkillsHandler.java:318` | `message.swampwanderer.class.revived_target` | `Хілер підняв вас (Друге дихання)!` | `A Healer revived you (Second Wind)!` |
| `ClassActiveSkillsHandler.java:331` | `message.swampwanderer.class.stone_active` | `Філософський камінь! (%s с: зілля на всю команду)` | `Philosopher's Stone! (%s s: potions share to team)` |
| `ClassActiveSkillsHandler.java:459` | `message.swampwanderer.class.not_today` | `Не зараз! (3 с невразливості)` | `Not Today! (3s invulnerability)` |
| `ClassActiveSkillsHandler.java:482` | `message.swampwanderer.class.downed_victim` | `Ви при смерті! Хілер має 6 с (N), щоб підняти вас.` | `You are downed! A Healer has 6s (N) to revive you.` |
| `ClassActiveSkillsHandler.java:483` | `message.swampwanderer.class.downed_healer` | `Союзник %s падає! Натисни N для підйому!` | `Ally %s is downed! Press N to revive!` |
| `ClassDuelistHandler.java:412` | `message.swampwanderer.duelist.blade_dance_cd` | `Танець клинка на перезарядці: %s с` | `Blade Dance on cooldown: %s s` |
| `ClassDuelistHandler.java:433` | `message.swampwanderer.duelist.blade_dance_active` | `Танець клинка! (%s с, КД %s с)` | `Blade Dance! (%s s, CD %s s)` |
| `ClassDuelistHandler.java:447` | `message.swampwanderer.bm.arcane_blade_cd` | `Арканний клинок на перезарядці: %s с` | `Arcane Blade on cooldown: %s s` |
| `ClassDuelistHandler.java:468` | `message.swampwanderer.bm.arcane_blade_active` | `Арканний клинок! (%s с, КД %s с)` | `Arcane Blade! (%s s, CD %s s)` |
| `ClassCommands.java:38` | `command.swampwanderer.class.reloaded` | `Конфіг класів перезавантажено (swampwanderer-classes.json).` | `Class config reloaded (swampwanderer-classes.json).` |
| `ClassCommands.java:52` | `command.swampwanderer.class.points_set` | `Вільні очки прокачки встановлено на %s.` | `Skill points set to %s.` |
| `ClassCommands.java:73` | `command.swampwanderer.class.level_set` | `RPG-рівень встановлено на %s (кап %s).` | `RPG level set to %s (cap %s).` |
| `EpicFightSkillBridge.java:722` | `message.swampwanderer.enderstep.no_mana` | `Недостатньо мани для Ендерстепу!` | `Not enough mana for Enderstep!` |
| `InventoryTabsHandler.java:483` | `message.swampwanderer.enderstep.no_mana` | *(дубль ключа вище)* | *(duplicate of key above)* |
| `InventoryTabsHandler.java:717` | `hud.swampwanderer.lich_step.distance` | `Ривок: %s бл.` | `Dash: %s blocks` |
| `IronsSpellbooksCompat.java:524-526` | `message.swampwanderer.spell.learned` | `Вивчено заклинання: %s! Тепер його можна прокачувати.` | `Learned spell: %s! You can now upgrade it.` |
| `IronsSpellbooksCompat.java:548` | `message.swampwanderer.spell.root_only_fangs` | `Заклинання коренів доступне лише через Парні Іржаві Болотні Ікла.` | `Root spell is only available via Twin Bog-Iron Fangs.` |
| `LichKatanaCombat.java:328` | `message.swampwanderer.revolver.no_mana` | `Недостатньо мани для зарядженого пострілу (%s / %s%%)!` | `Not enough mana for charged shot (%s / %s%%)!` |
| `ProgressionEvents.java:651` | `message.swampwanderer.quen.no_mana` | `Недостатньо мани для щита Квен (мін. 10)!` | `Not enough mana for Quen shield (min. 10)!` |
| `DurabilityEvents.java:34` | `message.swampwanderer.item_nearly_broken` | `Предмет зношений (1 міцність) — полагодьте його!` | `Item is worn out (1 durability) — repair it!` |
| `TestDummyEntity.java:187` | `entity.swampwanderer.test_dummy.name` | `Болванка: %s/%s HP` | `Dummy: %s/%s HP` |

## 2. Інвентар, магічні слоти, екран прокачки та теми

| Файл:рядок | Ключ | `uk_ua` | `en_us` |
|---|---|---|---|
| `InventoryTabsHandler.java:1198` | `ui.swampwanderer.inv.level` | `Рів. %s` | `Lv. %s` |
| `InventoryTabsHandler.java:1199` | `ui.swampwanderer.inv.points` | `Очки: %s` | `Points: %s` |
| `InventoryTabsHandler.java:1201` | `ui.swampwanderer.inv.xp` | `Досвід: %s/%s` | `XP: %s/%s` |
| `InventoryTabsHandler.java:1268` | `ui.swampwanderer.inv.magic_slots` | `Магічні слоти (%s/%s)` | `Spell Slots (%s/%s)` |
| `InventoryTabsHandler.java:1273` | `ui.swampwanderer.inv.hotbar` | `Хотбар` | `Hotbar` |
| `InventoryTabsHandler.java:1393` | `ui.swampwanderer.inv.section.primary` | `Основні` | `Primary` |
| `InventoryTabsHandler.java:1395` | `ui.swampwanderer.inv.stamina` | `Витрив.: %s` | `Stamina: %s` |
| `InventoryTabsHandler.java:1397` | `ui.swampwanderer.inv.mana` | `Мана: %s/%s` | `Mana: %s/%s` |
| `InventoryTabsHandler.java:1402` | `ui.swampwanderer.inv.section.defense` | `Захист` | `Defense` |
| `InventoryTabsHandler.java:1403` | `ui.swampwanderer.inv.armor` | `Броня: %s (%s)` | `Armor: %s (%s)` |
| `InventoryTabsHandler.java:1405` | `ui.swampwanderer.inv.magic_resist` | `Маг. опір: %s` | `Magic Resist: %s` |
| `InventoryTabsHandler.java:1410` | `ui.swampwanderer.inv.section.attack` | `Атака` | `Attack` |
| `InventoryTabsHandler.java:1411` | `ui.swampwanderer.inv.dmg_spd` | `Шкода: %s  Шв.: %s` | `Dmg: %s  Spd: %s` |
| `InventoryTabsHandler.java:1419` | `ui.swampwanderer.inv.crit_capped` | `Крит: %s%% (макс. %s%%)` | `Crit: %s%% (max %s%%)` |
| `InventoryTabsHandler.java:1420` | `ui.swampwanderer.inv.crit` | `Крит: %s%%` | `Crit: %s%%` |
| `InventoryTabsHandler.java:1423` | `ui.swampwanderer.inv.spell_power` | `Сила магії: %s%%` | `Spell Power: %s%%` |
| `InventoryTabsHandler.java:1428` | `ui.swampwanderer.inv.section.carry` | `Вантажність` | `Carry Capacity` |
| `InventoryTabsHandler.java:1429` | `ui.swampwanderer.inv.slots` | `Слоти: %s/%s (макс. %s)` | `Slots: %s/%s (max %s)` |
| `InventoryTabsHandler.java:1509` | `ui.swampwanderer.curio.visible` | `Відображення: Увімк. (ПКМ — сховати)` | `Display: On (RMB — hide)` |
| `InventoryTabsHandler.java:1509` | `ui.swampwanderer.curio.hidden` | `Відображення: Приховано (ПКМ — показати)` | `Display: Hidden (RMB — show)` |
| `InventoryTabsHandler.java:1524` | `ui.swampwanderer.magic.slot_hint_filled` | `ЛКМ — обрати · ПКМ — зняти` | `LMB — select · RMB — unequip` |
| `InventoryTabsHandler.java:1525` | `ui.swampwanderer.magic.slot_hint_empty` | `Призначається у Прокачка → Магія` | `Assign in Progression → Magic` |
| `MagicSlotsGrid.java:264-266` | `ui.swampwanderer.magic.group_bonus_inline` | `Бонус групи %s: +%s%% до %s%s` | `Group %s Bonus: +%s%% to %s%s` |
| `MagicSlotsGrid.java:283` | `ui.swampwanderer.magic.group_active` | `Група %s · Бонус активний` | `Group %s · Bonus Active` |
| `MagicSlotsGrid.java:284` | `ui.swampwanderer.magic.group_school` | `Школа: %s` | `School: %s` |
| `MagicSlotsGrid.java:285` | `ui.swampwanderer.magic.group_bonus` | `Бонус: +%s%% сили заклинань` | `Bonus: +%s%% spell power` |
| `MagicSlotsGrid.java:288` | `ui.swampwanderer.magic.group_total` | `Усього для школи: +%s%%` | `School total: +%s%%` |
| `MagicSlotsGrid.java:291` | `ui.swampwanderer.magic.group_title` | `Група %s` | `Group %s` |
| `MagicSlotsGrid.java:293` | `ui.swampwanderer.magic.group_hint` | `3 заклинання однієї школи дають +%s%% сили цієї школи` | `3 spells of the same school grant +%s%% school spell power` |
| `MagicSlotsGrid.java:350` | `ui.swampwanderer.magic.level` | `Рівень: %s/%s` | `Level: %s/%s` |
| `MagicSlotsGrid.java:351` | `ui.swampwanderer.magic.mana_cd` | `Мана: %s  ·  Кулдаун: %s с` | `Mana: %s  ·  Cooldown: %s s` |
| `MagicSlotsGrid.java:371` | `ui.swampwanderer.magic.slot_locked` | `Магічний слот #%s (Заблоковано)` | `Spell Slot #%s (Locked)` |
| `MagicSlotsGrid.java:372` | `ui.swampwanderer.magic.slot_locked_hint` | `Відкривається у Прокачка → Пасивні → Слоти заклинань` | `Unlocks in Progression → Passives → Spell Slots` |
| `MagicSlotsGrid.java:377` | `ui.swampwanderer.magic.slot_empty` | `Порожній магічний слот #%s` | `Empty Spell Slot #%s` |
| `ProgressionScreen.java:574` | `ui.swampwanderer.dodge.button` | `Ухилення` | `Dodge` |
| `ProgressionScreen.java:580` | `ui.swampwanderer.dodge.tooltip` | `Перемкнути тип ухилення для мультикласу:\n• Степ/Кувирок (2 етапи, витрачає стаміну)\n• Ендерстеп (1 натискання, витрачає ману)` | `Toggle dodge style for multiclass:\n• Step/Roll (2-stage, uses stamina)\n• Enderstep (1-press, uses mana)` |
| `ProgressionScreen.java:955` | `ui.swampwanderer.class.back` | `← До класів` | `← Back to Classes` |
| `ProgressionScreen.java:980` | `ui.swampwanderer.class.pick_center` | `Оберіть клас для центру (ПКМ — скас.)` | `Pick center class (RMB — cancel)` |
| `ProgressionScreen.java:981` | `ui.swampwanderer.class.pick_warrior` | `Оберіть підклас Воїна (ПКМ — скас.)` | `Pick Warrior subclass (RMB — cancel)` |
| `ProgressionScreen.java:982` | `ui.swampwanderer.class.pick_mage` | `Оберіть підклас Мага (ПКМ — скас.)` | `Pick Mage subclass (RMB — cancel)` |
| `ProgressionScreen.java:983` | `ui.swampwanderer.class.pick_default` | `Оберіть клас` | `Pick class` |
| `ProgressionScreen.java:1047-1050` | `ui.swampwanderer.class.slot_warrior_*` | `Слот Воїна (заблоковано)` / `Збережено: %s (неактивний)` / `Оберіть Воїна / Мультиклас` / `Воїн: %s\nЛКМ: обрати слот для вставки • ПКМ: зняти` / `Слот підкласу Воїна\nЛКМ: обрати слот для вставки` | `Warrior Slot (locked)` / `Stored: %s (inactive)` / `Select Warrior / Multiclass` / `Warrior: %s\nLMB: select slot • RMB: remove` / `Warrior Subclass Slot\nLMB: select slot` |
| `ProgressionScreen.java:1082-1083` | `ui.swampwanderer.class.slot_center_*` | `Мультиклас: %s` / `Клас: %s` / `Центральний слот\nЛКМ: обрати слот для вставки` | `Multiclass: %s` / `Class: %s` / `Center Slot\nLMB: select slot` |
| `ProgressionScreen.java:1113-1116` | `ui.swampwanderer.class.slot_mage_*` | `Слот Мага (заблоковано)` / `Маг: %s\nЛКМ: обрати слот для вставки • ПКМ: зняти` / `Слот підкласу Мага\nЛКМ: обрати слот для вставки` | `Mage Slot (locked)` / `Mage: %s\nLMB: select slot • RMB: remove` / `Mage Subclass Slot\nLMB: select slot` |
| `ProgressionScreen.java:1607` | `ui.swampwanderer.magic.grid_hint` | `ЛКМ — обрати · Shift+ЛКМ — покращити · 2×ЛКМ — у слот/зняти` | `LMB — select · Shift+LMB — upgrade · 2×LMB — equip/unequip` |
| `ProgressionScreen.java:1610,1641,2906` | `ui.swampwanderer.magic.not_learned` | `Ще не вивчено` | `Not learned yet` |
| `ProgressionScreen.java:1611` | `ui.swampwanderer.magic.need_scroll` | `Потрібен сувій заклинання Iron's Spells` | `Requires an Iron's Spells scroll` |
| `ProgressionScreen.java:1661-1662` | `ui.swampwanderer.magic.slot_hint_*` | `ЛКМ — призначити/обрати · ПКМ — зняти` / `ЛКМ — призначити обране заклинання` | `LMB — assign/select · RMB — unequip` / `LMB — assign selected spell` |
| `ProgressionScreen.java:1702` | `ui.swampwanderer.magic.action_hint` | `Shift+ЛКМ: покр. · 2×ЛКМ: слот · ПКМ: зняти` | `Shift+LMB: upgrade · 2×LMB: equip · RMB: unequip` |
| `ProgressionScreen.java:1767,1770` | `ui.swampwanderer.actives.*` | `Активні навички` / `Поки що немає активних навичок` | `Active Skills` / `No active skills yet` |
| `ProgressionScreen.java:1857` | `ui.swampwanderer.skills.count` | `Навичок: %s` | `Skills: %s` |
| `ProgressionScreen.java:2384-2385` | `ui.swampwanderer.class.kind.*` | `Мультиклас` / `Базовий клас` / `Підклас Воїна` / `Підклас Мага` | `Multiclass` / `Base Class` / `Warrior Subclass` / `Mage Subclass` |
| `ProgressionScreen.java:2391-2393` | `ui.swampwanderer.class.status.*` | `Статус: Активний` / `Слот заблоковано` / `Потрібен Рів. %s+` / `Статус: Доступно` | `Status: Active` / `Slot locked` / `Requires Lv. %s+` / `Status: Available` |
| `ProgressionScreen.java:2402,2404` | `ui.swampwanderer.class.ratio.*` | `Воїн: %s%% • Маг: %s%% (без бази/дебафів)` / `База: %s%% • Підклас: %s%%` | `Warrior: %s%% • Mage: %s%% (no base/debuffs)` / `Base: %s%% • Subclass: %s%%` |
| `ProgressionScreen.java:2431-2436` | `ui.swampwanderer.perk.*` | `Ранг: %s/%s • Ціна: %s очк.` / `Рів. %s+` / `Активний (%s%%)` / `Неактивне дерево (збережеться)` | `Rank: %s/%s • Cost: %s pts` / `Lv. %s+` / `Active (%s%%)` / `Inactive tree (preserved)` |
| `ProgressionScreen.java:2447-2473` | `ui.swampwanderer.perk.detail.*` | `Поточне: +%s` / `(база +%s)` / `Наступне: +%s` / `Вимога: спочатку вивчіть «%s».` / `Неактивний у мультикласі (куплений ранг збережеться).` / `Перезарядка: %s с` | `Current: +%s` / `(base +%s)` / `Next: +%s` / `Requirement: learn «%s» first.` / `Inactive in multiclass (rank preserved).` / `Cooldown: %s s` |
| `ProgressionScreen.java:2825-2826` | `ui.swampwanderer.dodge.state_*` | `✦ Ухил.: Ендерстеп (Мана)` / `✦ Ухил.: Степ/Кувирок (Стам.)` | `✦ Dodge: Enderstep (Mana)` / `✦ Dodge: Step/Roll (Stam.)` |
| `ProgressionScreen.java:2930` | `ui.swampwanderer.magic.invis_locked` | `🔒 Асасин (Перк 8)` | `🔒 Assassin (Perk 8)` |
| `ProgressionScreen.java:2962-2967` | `ui.swampwanderer.btn.*` | `⏳ Етап 4` / `✓ Макс.` / `🔒 Потр. 35р.` / `🔒 Рів. %s+` / `🔒 %s очк.` / `▲ Покращити (%s очк.)` | `⏳ Stage 4` / `✓ Max` / `🔒 Req. Lv.35` / `🔒 Lv. %s+` / `🔒 %s pts` / `▲ Upgrade (%s pts)` |
| `InventoryThemeScreen.java:26-31` | `ui.swampwanderer.theme.preset.*` | `Чорно-золота`, `Багряна`, `Смарагдова`, `Крижана`, `Фіолетова`, `Графітова` | `Black & Gold`, `Crimson`, `Emerald`, `Ice`, `Violet`, `Graphite` |
| `InventoryThemeScreen.java:34` | `ui.swampwanderer.theme.target.*` | `Панель`, `Кнопки`, `Рамка`, `Акцент`, `Слоти`, `Текст` | `Panel`, `Buttons`, `Border`, `Accent`, `Slots`, `Text` |
| `InventoryThemeScreen.java:47,147,159` | `ui.swampwanderer.theme.*` | `Кольорова гама інвентаря` / `Застосувати` / `Скасувати` | `Inventory Color Theme` / `Apply` / `Cancel` |
| `ArmorCreativeTabHelper.java:31-52,262` | `ui.swampwanderer.armor_filter.*` | `Фільтр броні`, `Всі класи`, `Воїн`, `Маг`, `Асасин`, `Алхімік`, `Хілер`, `Піромант`, `Електромант`, `Кріомант`, `Всі тири`, `Початк.`, `Лейт T1`, `Лейт T2` | `Armor Filter`, `All Classes`, `Warrior`, `Mage`, `Assassin`, `Alchemist`, `Healer`, `Pyromancer`, `Electromancer`, `Cryomancer`, `All Tiers`, `Starter`, `Late T1`, `Late T2` |

## 3. Класи, підкласи, панель ознак (`ClassTraitPanel`) і `ClassStatCalculator`

| Файл:рядок | Ключ | `uk_ua` | `en_us` |
|---|---|---|---|
| `ClassType.java:9-12`, `ProgressionTreeLayout.java:225-228` | `class.swampwanderer.warrior` / `mage` / `duelist` / `battle_mage` | `Воїн`, `Маг`, `Дуелянт`, `Бойовий маг` | `Warrior`, `Mage`, `Duelist`, `Battle Mage` |
| `SubclassType.java:9-14`, `ProgressionTreeLayout.java:229-234` | `subclass.swampwanderer.assassin` / `berserk` / `tank` / `elemental_mage` / `healer` / `alchemist` | `Асасин`, `Берсерк`, `Танк`, `Маг стихій`, `Хілер`, `Алхімік` | `Assassin`, `Berserk`, `Tank`, `Elemental Mage`, `Healer`, `Alchemist` |
| `ClassTraitPanel.java:89,95` | `ui.swampwanderer.traits.unique*` | `Унікальна здібність:` / `• %s (у розробці)` | `Unique Ability:` / `• %s (in development)` |
| `ClassTraitPanel.java:119-128` | `ui.swampwanderer.traits.multiclass*` | `Мультиклас:` / `+ Воїн-підклас %s%%` / `+ Маг-підклас %s%%` / `Без бази й дебафів підкласів` | `Multiclass:` / `+ Warrior subclass %s%%` / `+ Mage subclass %s%%` / `No base traits or subclass debuffs` |
| `ClassTraitPanel.java:132-133,248-249` | `ui.swampwanderer.traits.hint_*` | `ЛКМ по слоту → вставити` / `ПКМ по вузлу → дерево перків` | `LMB on slot → equip` / `RMB on node → perk tree` |
| `ClassTraitPanel.java:148,153,196,219,224` | `ui.swampwanderer.traits.*` | `Бонуси (%s%%):` / `Дебаф (%s%%):` / `Дебаф «Легка статура»:` / `Дебаф:` / `Не діє у мультикласі` | `Bonuses (%s%%):` / `Debuff (%s%%):` / `Debuff "Light Frame":` / `Debuff:` / `Disabled in multiclass` |
| `ClassTraitPanel.java:210,216,234,237` | `ui.swampwanderer.traits.parent_*` | `(разом HP %s)` / `+ Від %s (%s%%): ` / `- Від %s (%s%%): ` / `(разом у ближн. бою %s)` | `(total HP %s)` / `+ From %s (%s%%): ` / `- From %s (%s%%): ` / `(total melee %s)` |
| `ClassConfig.java:158-213`, `ClassConfigManager.java:96` | `class_trait.swampwanderer.*` | `Витривалість`, `Шкода ближн.`, `Сила заклинань`, `Мана`, `Реген мани`, `Швидкість руху`, `Шанс криту`, `Удар у спину`, `Стійкість до оглушення`, `Відкидання від ударів`, `Шкода дворучною`, `При низькому HP`, `Отримана шкода`, `Броня`, `Стійкість до відкидання`, `Сила стих. атакуючих`, `КД стих. атакуючих`, `Сила неатакуючих чар`, `Сила лікування`, `Тривалість бафів`, `Атакувальна шкода (зброя й атакуючі чари)`, `Тривалість зілль`, `Сила отрут і дебафів`, `Сила школи Nature`, `КД школи Nature`, `Прямі атакуючі чари (крім Nature)`, `Захват`, `Унікальна здібність Воїна (у розробці)` | `Stamina`, `Melee Damage`, `Spell Power`, `Mana`, `Mana Regen`, `Move Speed`, `Crit Chance`, `Backstab Damage`, `Stun Resistance`, `Incoming Knockback`, `Two-Handed Damage`, `Low HP Damage`, `Incoming Damage`, `Armor`, `Knockback Resist`, `Elemental Attack Power`, `Elemental Attack CD`, `Non-Attack Spell Power`, `Healing Power`, `Buff Duration`, `Offensive Damage (weapons & attack spells)`, `Potion Duration`, `Poison & Debuff Power`, `Nature Spell Power`, `Nature Cooldown`, `Direct Attack Spells (excl. Nature)`, `Grab`, `Unique Warrior ability (in development)` |
| `ClassStatCalculator.java:631-692` | `stat.swampwanderer.class.*` | `Клас не обрано`, `Активних бонусів немає`, `Пробиття броні: +%s%%`, `Шанс криту: %s%%`, `Аура HP: +%s HP/с`, та підписи статів (витривалість, шкода, броня, мана, крит, лікування, зілля, Nature тощо — ~36 повторюваних назв із `ClassConfig.java`). | `No class selected`, `No active bonuses`, `Armor Pen: +%s%%`, `Crit Chance: %s%%`, `HP Aura: +%s HP/s`, etc. |

### `ClassPerk.java` (`16–113` — `80` перків: назви та описи)

Рекомендований формат ключів: `perk.swampwanderer.<id>.title` / `.short` / `.desc` (де `<id>` — заміна `:` на `.`, напр. `warrior:hp` → `perk.swampwanderer.warrior.hp.title`).

| Файл:рядок (`id`) | `uk_ua` (назва — опис) | `en_us` (title — description) |
|---|---|---|
| `L16` `warrior:hp` | Загартування тіла — Збільшує максимальне HP. | Body Tempering — Increases max HP. |
| `L17` `warrior:stamina` | Витривалість бійця — Збільшує запас витривалості. | Fighter's Endurance — Increases max stamina. |
| `L18` `warrior:melee_dmg` | Поставлений удар — Збільшує шкоду ближнього бою. | Trained Strike — Increases melee damage. |
| `L19` `warrior:armor` | Захисна стійка — Збільшує загальну броню. | Guard Stance — Increases total armor. |
| `L20` `warrior:stamina_regen` | Друге дихання — Прискорює відновлення витривалості. | Second Wind — Increases stamina regeneration. |
| `L23` `mage:mana` | Резервуар мани — Збільшує максимальний запас мани. | Mana Reservoir — Increases max mana. |
| `L24` `mage:mana_regen` | Магічний потік — Прискорює регенерацію мани. | Arcane Flow — Increases mana regeneration. |
| `L25` `mage:spell_power` | Арканна міць — Збільшує силу заклинань. | Arcane Might — Increases spell power. |
| `L26` `mage:cooldown` | Швидкий відкат — Скорочує перезарядку заклинань. | Quick Recovery — Reduces spell cooldowns. |
| `L27` `mage:mana_cost` | Ощадливий каст — Зменшує витрату мани на заклинання. | Efficient Cast — Reduces spell mana cost. |
| `L30` `assassin:crit` | Влучність тіні — Підвищує шанс критичного удару. | Shadow Precision — Increases crit chance. |
| `L31` `assassin:backstab` | Удар у спину — Збільшує шкоду при ударі в спину. | Backstab — Increases damage from behind. |
| `L32` `assassin:atk_spd` | Швидкі леза — Підвищує швидкість атаки. | Swift Blades — Increases attack speed. |
| `L33` `assassin:move_spd` | Легка хода — Підвищує швидкість пересування. | Light Step — Increases movement speed. |
| `L34` `assassin:quiet_steps` | Безшумний крок — Зменшує гучність кроків та вібрацій. | Silent Steps — Reduces footstep noise and vibrations. |
| `L35` `assassin:bleed` | Глибокі порізи — Шанс накласти кровотечу (4 с). | Deep Cuts — Chance to inflict bleeding (4s). |
| `L36` `assassin:poison` | Отруєні клинки — Шанс отруїти ціль ударом. | Poisoned Blades — Chance to poison target on hit. |
| `L37` `assassin:dodge_cost` | Тіньовий ривок — Зменшує вартість витривалості на ухиляння. | Shadow Dash — Reduces dodge stamina cost. |
| `L38` `assassin:special_invis` | Майстер невидимості — Дозволяє качати Невидимість з 3 до 6 рівня. | Master of Invisibility — Raises Invisibility cap from 3 to 6. |
| `L39` `assassin:final_silence` | Абсолютна тиша — Кроків не чути зовсім (лише чистий Асасин). | Absolute Silence — Completely silent footsteps (pure Assassin). |
| `L42` `berserk:two_hand` | Важкий розмах — Збільшує шкоду дворучною зброєю. | Heavy Swing — Increases two-handed weapon damage. |
| `L43` `berserk:impact` | Нищівний удар — Збільшує силу удару (Impact Epic Fight). | Crushing Blow — Increases Epic Fight Impact. |
| `L44` `berserk:low_hp` | Кровава завзятість — Додаткова шкода при HP нижче 40%. | Blood Resolve — Extra damage below 40% HP. |
| `L45` `berserk:lifesteal` | Спрага крові — Відновлює HP від завданої шкоди. | Bloodthirst — Restores HP from damage dealt. |
| `L46` `berserk:armor_pen` | Пробиття сталі — Збільшує пробиття броні (Epic Fight). | Steel Breaker — Increases Epic Fight armor negation. |
| `L47` `berserk:stun` | Оглушливий удар — Шанс оглушити ворога ударом. | Stunning Blow — Chance to stun enemy on hit. |
| `L48` `berserk:cc_resist` | Незламна воля — Зменшує тривалість станів і контролю. | Unbreakable Will — Reduces stun/CC duration. |
| `L49` `berserk:atk_stamina` | Нестримний натиск — Зменшує витрату витривалості на атаки. | Relentless Assault — Reduces attack stamina cost. |
| `L50` `berserk:special_rage` | Лють — Активно (C): 8 с, шв. атаки +25%, вхідна шкода +15%, КД 60 с. | Rage — Active (C): 8s, atk speed +25%, incoming +15%, CD 60s. |
| `L51` `berserk:final_not_today` | Не зараз — Смертельний удар лишає 1 HP і 3 с невразливості, КД 3 хв. | Not Today — Lethal hit leaves 1 HP and 3s invuln, CD 3m. |
| `L54` `tank:hp` | Бастіон плоті — Збільшує максимальне HP. | Bastion of Flesh — Increases max HP. |
| `L55` `tank:armor` | Залізна шкура — Збільшує загальну броню. | Iron Skin — Increases total armor. |
| `L56` `tank:knockback` | Скеля — Стійкість до відкидання. | Rock — Knockback resistance. |
| `L57` `tank:block_cost` | Економний блок — Зменшує витрату витривалості на блок. | Efficient Block — Reduces block stamina cost. |
| `L58` `tank:block_dr` | Стіна щитів — Зменшує отриману шкоду під час блоку. | Shield Wall — Reduces damage taken while blocking. |
| `L59` `tank:ooc_regen` | Перепочинок — Регенерація HP поза боєм (6 с+). | Respite — Out-of-combat HP regen (6s+). |
| `L60` `tank:boss_threat` | Грізна присутність — Збільшує загрозу/переагр босів і мобів. | Menacing Presence — Increases boss/mob threat pull. |
| `L61` `tank:debuff_resist` | Стійкість духу — Скорочує тривалість негативних ефектів. | Stalwart Spirit — Reduces harmful effect duration. |
| `L62` `tank:special_taunt` | Виклик — Активно (C): вороги в 10 бл. атакують танка 6 с, КД 30 с. | Taunt — Active (C): enemies within 10m target you for 6s, CD 30s. |
| `L63` `tank:final_bastion` | Бастіон — Активно (N): 6 с союзники за спиною отримують -40% шкоди, КД 120 с. | Bastion — Active (N): 6s allies behind take -40% dmg, CD 120s. |
| `L66` `elemental_mage:fire` | Влада полум'я — Збільшує силу заклинань вогню. | Flame Mastery — Increases fire spell power. |
| `L67` `elemental_mage:ice` | Подих зими — Збільшує силу заклинань льоду. | Winter's Breath — Increases ice spell power. |
| `L68` `elemental_mage:lightning` | Серце бурі — Збільшує силу заклинань блискавки. | Storm Heart — Increases lightning spell power. |
| `L69` `elemental_mage:aoe` | Катаклізм площі — Збільшує шкоду AoE заклинань. | Area Cataclysm — Increases AoE spell damage. |
| `L70` `elemental_mage:single` | Точковий промінь — Збільшує шкоду заклинань по одній цілі. | Focused Beam — Increases single-target spell damage. |
| `L71` `elemental_mage:attack_cd` | Ритм стихій — Скорочує КД атакуючих заклинань. | Elemental Rhythm — Reduces attack spell cooldowns. |
| `L72` `elemental_mage:cast_time` | Швидкі слова — Прискорює час читання заклинань. | Quick Incantation — Reduces spell cast time. |
| `L73` `elemental_mage:combo` | Комбо стихій — Додаткова шкода при зміні стихії за 6 с. | Elemental Combo — Bonus dmg switching elements within 6s. |
| `L74` `elemental_mage:special_resonance` | Стихійний вибух — Дві різні стихії за 5 с → вибух на 30% шкоди 2-го заклинання. | Elemental Burst — 2 elements in 5s → 30% dmg explosion. |
| `L75` `elemental_mage:final_overload` | Перевантаження — Активно (N): 10 с без КД стихій, мана ×1.5, КД 180 с. | Overload — Active (N): 10s no elemental CD, mana ×1.5, CD 180s. |
| `L78` `healer:heal` | Благодатні руки — Підсилює все лікування. | Blessed Hands — Increases all healing. |
| `L79` `healer:shield` | Світлий покров — Підсилює щити поглинання (Absorption). | Radiant Aegis — Strengthens Absorption shields. |
| `L80` `healer:buff_dur` | Стійкі чари — Подовжує тривалість позитивних ефектів. | Lasting Wards — Extends beneficial effect duration. |
| `L81` `healer:radius` | Широка аура — Збільшує радіус підтримки та хмар лікування. | Wide Aura — Increases support and healing cloud radius. |
| `L82` `healer:heal_cd` | Невпинна опіка — Скорочує КД лікувальних заклинань. | Constant Care — Reduces healing spell cooldowns. |
| `L83` `healer:heal_cost` | Лагідна мана — Зменшує вартість мани лікування. | Gentle Mana — Reduces healing spell mana cost. |
| `L84` `healer:cleanse` | Очищення — Шанс зняти 1 дебаф разом із хілом. | Cleanse — Chance to remove 1 debuff when healing. |
| `L85` `healer:ally_regen` | Аура життя — Пасивна регенерація союзників поруч. | Aura of Life — Passive regen for nearby allies. |
| `L86` `healer:special_overheal` | Надлишковий щит — Надлишок лікування стає щитом до 15% HP. | Overheal Shield — Excess healing becomes shield up to 15% HP. |
| `L87` `healer:final_revive` | Друге дихання — Активно (N): підняти союзника у вікні спасіння з 30% HP, КД 5 хв. | Second Breath — Active (N): revive downed ally at 30% HP, CD 5m. |
| `L90` `alchemist:potion_dur` | Концентрація — Подовжує тривалість зілль. | Concentration — Extends potion duration. |
| `L91` `alchemist:poison_pow` | Їдка формула — Підсилює отрути й дебафи. | Caustic Formula — Strengthens poisons and debuffs. |
| `L92` `alchemist:boss_debuff` | Вразливість титана — Підсилює дебафи й шкоду по босах під дебафом. | Titan's Bane — Bonus debuffs and dmg vs debuffed bosses. |
| `L93` `alchemist:splash_rad` | Широкий вибух — Збільшує радіус кидкових зілль. | Wide Splash — Increases splash potion radius. |
| `L94` `alchemist:save_potion` | Економний алхімік — Шанс не витратити зілля при використанні. | Frugal Alchemist — Chance not to consume a potion. |
| `L95` `alchemist:drink_spd` | Швидкий ковток — Прискорює вживання зілль. | Quick Sip — Faster potion drinking. |
| `L96` `alchemist:team_buff` | Спільна колба — Передає частку бафів зілля союзникам поруч. | Shared Flask — Shares potion buffs with nearby allies. |
| `L97` `alchemist:poison_res` | Імунна кров — Зменшує шкоду та тривалість отрути. | Immune Blood — Reduces poison damage and duration. |
| `L98` `alchemist:special_cloud` | Токсична хмара — Кидкові зілля лишають хмару на 5 с. | Toxic Cloud — Splash potions leave a 5s cloud. |
| `L99` `alchemist:final_stone` | Філософський камінь — Активно (N): 15 с зілля діє на всю команду, КД 180 с. | Philosopher's Stone — Active (N): 15s team-wide potions, CD 180s. |
| `L102` `duelist:alternation` | Чергування — Після заклинання наступний звичайний удар +20%. КД = 6 с × (баз. шкода / 16), мін. 6 с. | Alternation — After a spell, next normal hit +20%. CD = max(6s, 6s × baseDmg / 16). |
| `L103` `duelist:focus` | Зосередження — Після 3 звичайних влучань наступне заклинання коштує -25% мани. | Focus — After 3 normal hits, next spell costs -25% mana. |
| `L104` `duelist:rhythm` | Ритм — Звичайні влучання підвищують шв. атаки до +10%. Скидається від шкоди. | Rhythm — Normal hits stack attack speed up to +10%. Resets on taking damage. |
| `L105` `duelist:blitz` | Бліц — Ухиляння впритул скорочує КД заклинань Iron's на 1 с (раз на 5 с). | Blitz — Close-range dodge reduces Iron's spell CDs by 1s (5s ICD). |
| `L106` `duelist:final_blade_dance` | Танець клинка — Активно (N): 8 с кожен 3-й звич. удар додає +30% шкоди школою останнього закл. | Blade Dance — Active (N): 8s every 3rd hit adds +30% dmg of last spell's school. |
| `L109` `battle_mage:conduit` | Провідник — Після звич. удару наступне заклинання +20% сили. КД = 6 с × (баз. шкода / 16), мін. 6 с. | Conduit — After a normal hit, next spell +20% power. CD = max(6s, 6s × baseDmg / 16). |
| `L110` `battle_mage:sharpen` | Заточка — Після 3 заклинань наступні 3 звич. удари +10% шкоди. | Sharpen — After 3 spells, next 3 normal hits deal +10% dmg. |
| `L111` `battle_mage:resonance` | Резонанс — +2% сили магії за кожне заклинання поспіль (макс. +10%). Скидається від шкоди. | Resonance — +2% spell power per consecutive spell (max +10%). Resets on damage. |
| `L112` `battle_mage:retreat` | Відступ — Звич. удар скорочує КД заклинань Iron's на 1 с (раз на 5 с). | Retreat — Normal hit reduces Iron's spell CDs by 1s (5s ICD). |
| `L113` `battle_mage:final_arcane_blade` | Арканний клинок — Активно (N): 8 с кожне 3-тє атакуюче закл. повторюється з 30% сили без мани. | Arcane Blade — Active (N): 8s every 3rd attack spell echoes at 30% power for free. |

## 4. Броня, зброя (`tooltip`) та перековка (`reforge/`)

| Файл:рядок | Ключ | `uk_ua` | `en_us` |
|---|---|---|---|
| `ApprenticeMageArmorItem.java:162` | `tooltip.swampwanderer.armor.apprentice_mage` | `Клас: Маг (Початкова легка броня)` | `Class: Mage (Starter Light Armor)` |
| `WayfarerWarriorArmorItem.java:152-157` | `tooltip.swampwanderer.armor.wayfarer.*` | `Стартове спорядження Воїна (Укріплене залізо)` / `Клас: Воїн (Середня броня)` / `Бонус сету (4/4): +8% швидкості регенерації стаміни` | `Warrior starter gear (Reinforced Iron)` / `Class: Warrior (Medium Armor)` / `Set Bonus (4/4): +8% stamina regen speed` |
| `ShadowAssassinArmorItem.java:186-194` | `tooltip.swampwanderer.armor.assassin.*` | `Рівень покращення: %s / III` / `Клас: Асасин (Легка броня)` / `Бонус сету (4/4): -%s%% стаміни на dodge, +%s%% шанс криту` | `Upgrade Tier: %s / III` / `Class: Assassin (Light Armor)` / `Set Bonus (4/4): -%s%% dodge stamina, +%s%% crit chance` |
| `BlightShroudArmorItem.java:247-269` | `tooltip.swampwanderer.armor.blight.*` | `Рівень пробудження: I / II (Викувано з Болотяного сплаву й коріння Вінця)` / `II / II (Пробуджено силою Філактерії Ліча)` / `«Болотна стійкість»: імунітет до Отрути, води/сповільнення та коріння` / `«Жнива Скверни»: крит накладає роз'їдання на 4 с (-12% ефективної броні)` | `Awakening Tier: I / II (Forged from Bog Alloy and Crown roots)` / `II / II (Awakened by Lich Phylactery)` / `"Swamp Resilience": immunity to Poison, water/slowness and roots` / `"Blight Harvest": crits apply corrosion for 4s (-12% effective armor)` |
| `ClassGeoArmorItem.java:48,55,251,259` | `tooltip.swampwanderer.armor.class_geo.*` | `Клас: Алхімік (Легка броня)` / `Клас: Хілер (Легка броня)` / `Опір отруті/гнилі (4/4): -%s%% тривалості` / ` + імунітет до своїх хмар` | `Class: Alchemist (Light Armor)` / `Class: Healer (Light Armor)` / `Poison/Wither resist (4/4): -%s%% duration` / ` + immunity to own clouds` |
| `ElementalMageArmorItem.java:49,57,65,244` | `tooltip.swampwanderer.armor.elemental.*` | `Клас: Маг Стихій — Вогонь / Блискавка / Лід (Легка броня)` | `Class: Elemental Mage — Fire / Lightning / Ice (Light Armor)` |
| `GrabGauntletItem.java:44-57` | `tooltip.swampwanderer.grab_gauntlet.*` | `Креативний артефакт`, `100% шанс захвату без умов [X]`, `Нескінченний час утримання`, `Режим тесту: БЕЗ УРОНУ`, `Режим бою: З УРОНОМ`, `Удар: [ЛКМ] · Відпустити: [X]` | `Creative artifact`, `100% grab chance unconditionally [X]`, `Infinite hold duration`, `Test mode: NO DAMAGE`, `Combat mode: WITH DAMAGE`, `Strike: [LMB] · Release: [X]` |
| `HiveCrookItem.java:175` | `tooltip.swampwanderer.hive_crook.controls` | `M4: Коло заклинань • M5: Каст` | `M4: Spell Wheel • M5: Cast` |
| `RecombobulatorItem.java:18-20` | `tooltip.swampwanderer.recombobulator.*` | `Підвищує рідкість спорядження на +1 щабель` / `Лише 1 раз на предмет (Mythic — тільки з Legendary)` / `Використовуйте на Ковальському столі або Ковадлі` | `Raises gear rarity by +1 tier` / `Once per item (Mythic — from Legendary only)` / `Use on Smithing Table or Anvil` |
| `ReforgeSlotExpanderItem.java:18-20` | `tooltip.swampwanderer.slot_expander.*` | `Збільшує кількість слотів перековки на +1` / `Не займає слот перековки (макс. 3 слоти)` / `Застосовується на Ковальському столі` | `Increases reforge slots by +1` / `Does not consume a reforge slot (max 3)` / `Applied on a Smithing Table` |
| `ReforgeEvents.java:311-338` | `tooltip.swampwanderer.reforge.*` | `Рідкість: ` / ` ✦ Рекомбульовано` / `Слоти перековки: ` / `Перековка: ` / `Захист персонажа: -%s%% фіз. | -%s%% маг. урону` | `Rarity: ` / ` ✦ Recombobulated` / `Reforge Slots: ` / `Reforge: ` / `Character Defense: -%s%% phys | -%s%% magic dmg` |
| `ReforgeHelper.java:235-238` | `reforge.swampwanderer.catalyst.*` | `Злитки (залізо/золото/мідь)`, `Діамант`, `Незерит / Діамант`, `Осколок душі / Незерит` | `Ingots (iron/gold/copper)`, `Diamond`, `Netherite / Diamond`, `Soul Shard / Netherite` |
| `ReforgeModifier.java:28-104` | `reforge.swampwanderer.<id>.name` | `Загартований`, `Арканний`, `Стійкий`, `Рівноважний`, `Рваний`, `Тіньовий`, `Тіньовий (Просунутий)`, `Лютий`, `Кривавий`, `Титановий`, `Бастіон`, `Мудрий`, `Катаклізмічний`, `Стрімкий`, `Благословенний`, `Чумний`, `Токсичний` | `Tempered`, `Arcane`, `Sturdy`, `Balanced`, `Serrated`, `Shadowed`, `Shadowed (Advanced)`, `Fierce`, `Bloodthirsty`, `Titanic`, `Bastion`, `Wise`, `Cataclysmic`, `Quickened`, `Blessed`, `Blighted`, `Venomous` |
| `ReforgeModifier.java:216-242` | `reforge.swampwanderer.stat.*` | `+%s%% Фіз. урону`, `+%s Урону зброї`, `+%s%% Швидкості атаки`, `+%s%% Крит-шансу`, `+%s%% Сили заклинань`, `+%s%% Макс. мани`, `+%s%% Швидкості касту`, `+%s%% Урону по дебафах`, `+%s%% Швидкості руху`, `+%s%% Опору відкиданню`, `+%s%% Макс. HP`, `+%s%% Броні`, `+%s%% Опору магії`, `+%s%% Сили хілу`, `%s%% Вампіризму`, а також описи пасивок (`Глибокі порізи`, `Жага бою`, `Сет 4/4` тощо). | `+%s%% Phys dmg`, `+%s Weapon dmg`, `+%s%% Atk speed`, `+%s%% Crit chance`, `+%s%% Spell power`, `+%s%% Max mana`, `+%s%% Cast speed`, `+%s%% Dmg vs debuffed`, `+%s%% Move speed`, `+%s%% Knockback resist`, `+%s%% Max HP`, `+%s%% Armor`, `+%s%% Spell resist`, `+%s%% Heal power`, `%s%% Lifesteal`, plus passive descriptions. |
| `ReforgeStoneItem.java:29-78` | `tooltip.swampwanderer.reforge_stone.*` | `Камінь перековки: `, `Рекомендований клас: `, `Слот: Броня / Зброя / Фоліант`, `Бафи (Rare ×1.0):`, `На Mythic (×2.5):`, `Дебаф: `, `Утримуйте [Shift] для деталей (бафи і дебафи)`, назви рекомендованих класів і 3 дебафи. | `Reforge Stone: `, `Recommended Class: `, `Slot: Armor / Weapon / Tome`, `Buffs (Rare ×1.0):`, `On Mythic (×2.5):`, `Debuff: `, `Hold [Shift] for details (buffs & debuffs)`, class labels & 3 debuffs. |

## 5. Dev-екрани (низький пріоритет — тільки для розробників)

- **`SwampDevConfigScreen.java`** (`83` рядки, `L37–L446`): назви слотів (`Сет 4/4`, `Шолом`, `Нагруд.`, `Поножі`, `Чоботи`), назви зброї/сетів, кнопки (`Конфіг моду`, `Позиції зброї`, `Зберегти`, `Скинути`, `Закрити`), підписи полів (`Урон катани`, `Швидк. атаки`, `Міцність`, тощо). Ключі: `screen.swampwanderer.dev_config.*`.
- **`GrabDevScreen.java`** (`30` рядків, `L46–L180`): `Захват (Dev)`, `Камера`, `Анімація`, `Розгорнути`/`Згорнути`, `Закрити`, `Зберегти`, `Скинути`, 20 підписів слайдерів та підказка `WASD: коло/зум · Q/E: висота`. Ключі: `screen.swampwanderer.grab_dev.*`.
- **`WeaponPositionDevScreen.java`** (`23` рядки, `L78–L341`): `Позиція зброї (Dev)`, `Права рука`, `Ліва рука`, `Синхронно обидва клинки (дзерк.)`, `Трансформація`, `3D-модель окремо`, `Гравець`. Ключі: `screen.swampwanderer.weapon_pos.*`.
- **`ProgressionDevScreen.java`** (`4` рядки, `L245–L322`): `Рівні`, `Значення по рівнях:`, `Скинути`, `Р%s:`. Ключі: `screen.swampwanderer.dev.*`.
- **`LocationBarrierColorScreen.java`** (`4` рядки, `L34–L124`): `Налаштування бар'єру локацій`, `Застосувати`, `Скасувати`, `До всіх з'єднаних: ТАК/НІ`. Ключі: `screen.swampwanderer.barrier_color.*`.
