package com.swampwanderer.classes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Complete registry of all 58 passive class/subclass perks (3 ranks each, 1 pt/rank)
 * plus 12 preview nodes for Special (Lv 35) and Final (Lv 50) perks (Stage 4).
 */
public enum ClassPerk {
    // ── WARRIOR BASE (5) ──
    WARRIOR_HP("warrior:hp", "warrior", "Загартування тіла", "HP", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує максимальне HP."),
    WARRIOR_STAMINA("warrior:stamina", "warrior", "Витривалість бійця", "Стаміна", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує запас витривалості."),
    WARRIOR_MELEE("warrior:melee_dmg", "warrior", "Поставлений удар", "Шкода", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує шкоду ближнього бою."),
    WARRIOR_ARMOR("warrior:armor", "warrior", "Захисна стійка", "Броня", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує загальну броню."),
    WARRIOR_STAMINA_REGEN("warrior:stamina_regen", "warrior", "Друге дихання", "Рег.стам", Kind.PASSIVE, 3, 1, 10, true, "%", "Прискорює відновлення витривалості."),

    // ── MAGE BASE (5) ──
    MAGE_MANA("mage:mana", "mage", "Резервуар мани", "Мана", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує максимальний запас мани."),
    MAGE_MANA_REGEN("mage:mana_regen", "mage", "Магічний потік", "Рег.мани", Kind.PASSIVE, 3, 1, 10, true, "%", "Прискорює регенерацію мани."),
    MAGE_SPELL_POWER("mage:spell_power", "mage", "Арканна міць", "Сила маг.", Kind.PASSIVE, 3, 1, 10, true, "%", "Збільшує силу заклинань."),
    MAGE_COOLDOWN("mage:cooldown", "mage", "Швидкий відкат", "КД -", Kind.PASSIVE, 3, 1, 10, true, "%", "Скорочує перезарядку заклинань."),
    MAGE_MANA_COST("mage:mana_cost", "mage", "Ощадливий каст", "Варт. -", Kind.PASSIVE, 3, 1, 10, true, "%", "Зменшує витрату мани на заклинання."),

    // ── ASSASSIN (8 + 2) ──
    ASSASSIN_CRIT("assassin:crit", "assassin", "Влучність тіні", "Крит", Kind.PASSIVE, 3, 1, 20, true, "%", "Підвищує шанс критичного удару."),
    ASSASSIN_BACKSTAB("assassin:backstab", "assassin", "Удар у спину", "В спину", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує шкоду при ударі в спину."),
    ASSASSIN_ATK_SPD("assassin:atk_spd", "assassin", "Швидкі леза", "Шв.атаки", Kind.PASSIVE, 3, 1, 20, true, "%", "Підвищує швидкість атаки."),
    ASSASSIN_MOVE_SPD("assassin:move_spd", "assassin", "Легка хода", "Шв.руху", Kind.PASSIVE, 3, 1, 20, true, "%", "Підвищує швидкість пересування."),
    ASSASSIN_QUIET_STEPS("assassin:quiet_steps", "assassin", "Безшумний крок", "Тиша", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує гучність кроків та вібрацій."),
    ASSASSIN_BLEED("assassin:bleed", "assassin", "Глибокі порізи", "Кров", Kind.PASSIVE, 3, 1, 20, true, "%", "Шанс накласти кровотечу (4 с)."),
    ASSASSIN_POISON("assassin:poison", "assassin", "Отруєні клинки", "Отрута", Kind.PASSIVE, 3, 1, 20, true, "%", "Шанс отруїти ціль ударом."),
    ASSASSIN_DODGE_COST("assassin:dodge_cost", "assassin", "Тіньовий ривок", "Ухил. -", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує вартість витривалості на ухиляння."),
    ASSASSIN_S35(PlayerClassData.PERK_ASSASSIN_SPECIAL_INVIS, "assassin", "Майстер невидимості", "Інвіз 6", Kind.SPECIAL_35, 1, 3, 35, false, "", "Дозволяє качати Невидимість з 3 до 6 рівня."),
    ASSASSIN_F50("assassin:final_silence", "assassin", "Абсолютна тиша", "0 звуку", Kind.FINAL_50, 1, 5, 50, false, "", "Кроків не чути зовсім (лише чистий Асасин)."),

    // ── BERSERK (8 + 2) ──
    BERSERK_TWO_HAND("berserk:two_hand", "berserk", "Важкий розмах", "2H шкода", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує шкоду дворучною зброєю."),
    BERSERK_IMPACT("berserk:impact", "berserk", "Нищівний удар", "Сила уд.", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує силу удару (Impact Epic Fight)."),
    BERSERK_LOW_HP("berserk:low_hp", "berserk", "Кровава завзятість", "<40% HP", Kind.PASSIVE, 3, 1, 20, true, "%", "Додаткова шкода при HP нижче 40%."),
    BERSERK_LIFESTEAL("berserk:lifesteal", "berserk", "Спрага крові", "Вампір.", Kind.PASSIVE, 3, 1, 20, true, "%", "Відновлює HP від завданої шкоди."),
    BERSERK_ARMOR_PEN("berserk:armor_pen", "berserk", "Пробиття сталі", "Пробит.", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує пробиття броні (Epic Fight)."),
    BERSERK_STUN("berserk:stun", "berserk", "Оглушливий удар", "Стан", Kind.PASSIVE, 3, 1, 20, true, "%", "Шанс оглушити ворога ударом."),
    BERSERK_CC_RESIST("berserk:cc_resist", "berserk", "Незламна воля", "Опір CC", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує тривалість станів і контролю."),
    BERSERK_ATK_STAMINA("berserk:atk_stamina", "berserk", "Нестримний натиск", "Атака -", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує витрату витривалості на атаки."),
    BERSERK_S35("berserk:special_rage", "berserk", "Лють", "Лють", Kind.SPECIAL_35, 1, 3, 35, false, "", "Активно (C): 8 с, шв. атаки +25%, вхідна шкода +15%, КД 60 с."),
    BERSERK_F50("berserk:final_not_today", "berserk", "Не зараз", "1 HP", Kind.FINAL_50, 1, 5, 50, false, "", "Смертельний удар лишає 1 HP і 3 с невразливості, КД 3 хв."),

    // ── TANK (8 + 2) ──
    TANK_HP("tank:hp", "tank", "Бастіон плоті", "HP", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує максимальне HP."),
    TANK_ARMOR("tank:armor", "tank", "Залізна шкура", "Броня", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує загальну броню."),
    TANK_KNOCKBACK("tank:knockback", "tank", "Скеля", "Стійк.", Kind.PASSIVE, 3, 1, 20, true, "%", "Стійкість до відкидання."),
    TANK_BLOCK_COST("tank:block_cost", "tank", "Економний блок", "Блок -", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує витрату витривалості на блок."),
    TANK_BLOCK_DR("tank:block_dr", "tank", "Стіна щитів", "Блок DR", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує отриману шкоду під час блоку."),
    TANK_OOC_REGEN("tank:ooc_regen", "tank", "Перепочинок", "Рег.поза", Kind.PASSIVE, 3, 1, 20, true, "%", "Регенерація HP поза боєм (6 с+)."),
    TANK_BOSS_THREAT("tank:boss_threat", "tank", "Грізна присутність", "Загроза", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує загрозу/переагр босів і мобів."),
    TANK_DEBUFF_RESIST("tank:debuff_resist", "tank", "Стійкість духу", "Опір деб.", Kind.PASSIVE, 3, 1, 20, true, "%", "Скорочує тривалість негативних ефектів."),
    TANK_S35("tank:special_taunt", "tank", "Виклик", "Агро 10м", Kind.SPECIAL_35, 1, 3, 35, false, "", "Активно (C): вороги в 10 бл. атакують танка 6 с, КД 30 с."),
    TANK_F50("tank:final_bastion", "tank", "Бастіон", "Щит -40%", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): 6 с союзники за спиною отримують -40% шкоди, КД 120 с."),

    // ── ELEMENTAL MAGE (8 + 2) ──
    ELEM_FIRE("elemental_mage:fire", "elemental_mage", "Влада полум'я", "Вогонь", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує силу заклинань вогню."),
    ELEM_ICE("elemental_mage:ice", "elemental_mage", "Подих зими", "Лід", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує силу заклинань льоду."),
    ELEM_LIGHTNING("elemental_mage:lightning", "elemental_mage", "Серце бурі", "Блиск.", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує силу заклинань блискавки."),
    ELEM_AOE("elemental_mage:aoe", "elemental_mage", "Катаклізм площі", "AoE +", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує шкоду AoE заклинань."),
    ELEM_SINGLE("elemental_mage:single", "elemental_mage", "Точковий промінь", "Соло +", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує шкоду заклинань по одній цілі."),
    ELEM_ATTACK_CD("elemental_mage:attack_cd", "elemental_mage", "Ритм стихій", "КД ат. -", Kind.PASSIVE, 3, 1, 20, true, "%", "Скорочує КД атакуючих заклинань."),
    ELEM_CAST_TIME("elemental_mage:cast_time", "elemental_mage", "Швидкі слова", "Каст -", Kind.PASSIVE, 3, 1, 20, true, "%", "Прискорює час читання заклинань."),
    ELEM_COMBO("elemental_mage:combo", "elemental_mage", "Комбо стихій", "Комбо", Kind.PASSIVE, 3, 1, 20, true, "%", "Додаткова шкода при зміні стихії за 6 с."),
    ELEM_S35("elemental_mage:special_resonance", "elemental_mage", "Стихійний вибух", "Вибух 30%", Kind.SPECIAL_35, 1, 3, 35, false, "", "Дві різні стихії за 5 с → вибух на 30% шкоди 2-го заклинання."),
    ELEM_F50("elemental_mage:final_overload", "elemental_mage", "Перевантаження", "0 КД", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): 10 с без КД стихій, мана ×1.5, КД 180 с."),

    // ── HEALER (8 + 2) ──
    HEALER_HEAL("healer:heal", "healer", "Благодатні руки", "Хіл +", Kind.PASSIVE, 3, 1, 20, true, "%", "Підсилює все лікування."),
    HEALER_SHIELD("healer:shield", "healer", "Світлий покров", "Щити +", Kind.PASSIVE, 3, 1, 20, true, "%", "Підсилює щити поглинання (Absorption)."),
    HEALER_BUFF_DUR("healer:buff_dur", "healer", "Стійкі чари", "Бафи +", Kind.PASSIVE, 3, 1, 20, true, "%", "Подовжує тривалість позитивних ефектів."),
    HEALER_RADIUS("healer:radius", "healer", "Широка аура", "Радіус", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує радіус підтримки та хмар лікування."),
    HEALER_HEAL_CD("healer:heal_cd", "healer", "Невпинна опіка", "КД хіл -", Kind.PASSIVE, 3, 1, 20, true, "%", "Скорочує КД лікувальних заклинань."),
    HEALER_HEAL_COST("healer:heal_cost", "healer", "Лагідна мана", "Мана хіл-", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує вартість мани лікування."),
    HEALER_CLEANSE("healer:cleanse", "healer", "Очищення", "Зняття", Kind.PASSIVE, 3, 1, 20, true, "%", "Шанс зняти 1 дебаф разом із хілом."),
    HEALER_ALLY_REGEN("healer:ally_regen", "healer", "Аура життя", "Аура HP", Kind.PASSIVE, 3, 1, 20, false, " HP/с", "Пасивна регенерація союзників поруч."),
    HEALER_S35("healer:special_overheal", "healer", "Надлишковий щит", "Щит 15%", Kind.SPECIAL_35, 1, 3, 35, false, "", "Надлишок лікування стає щитом до 15% HP."),
    HEALER_F50("healer:final_revive", "healer", "Друге дихання", "Підйом", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): підняти союзника у вікні спасіння з 30% HP, КД 5 хв."),

    // ── ALCHEMIST (8 + 2) ──
    ALCH_POTION_DUR("alchemist:potion_dur", "alchemist", "Концентрація", "Трив.зіл.", Kind.PASSIVE, 3, 1, 20, true, "%", "Подовжує тривалість зілль."),
    ALCH_POISON_POW("alchemist:poison_pow", "alchemist", "Їдка формула", "Отрута +", Kind.PASSIVE, 3, 1, 20, true, "%", "Підсилює отрути й дебафи."),
    ALCH_BOSS_DEBUFF("alchemist:boss_debuff", "alchemist", "Вразливість титана", "По босу", Kind.PASSIVE, 3, 1, 20, true, "%", "Підсилює дебафи й шкоду по босах під дебафом."),
    ALCH_SPLASH_RAD("alchemist:splash_rad", "alchemist", "Широкий вибух", "Сплеш", Kind.PASSIVE, 3, 1, 20, true, "%", "Збільшує радіус кидкових зілль."),
    ALCH_SAVE_POTION("alchemist:save_potion", "alchemist", "Економний алхімік", "Зберегти", Kind.PASSIVE, 3, 1, 20, true, "%", "Шанс не витратити зілля при використанні."),
    ALCH_DRINK_SPD("alchemist:drink_spd", "alchemist", "Швидкий ковток", "Пиття +", Kind.PASSIVE, 3, 1, 20, true, "%", "Прискорює вживання зілль."),
    ALCH_TEAM_BUFF("alchemist:team_buff", "alchemist", "Спільна колба", "Команда", Kind.PASSIVE, 3, 1, 20, true, "%", "Передає частку бафів зілля союзникам поруч."),
    ALCH_POISON_RES("alchemist:poison_res", "alchemist", "Імунна кров", "Опір отр.", Kind.PASSIVE, 3, 1, 20, true, "%", "Зменшує шкоду та тривалість отрути."),
    ALCH_S35("alchemist:special_cloud", "alchemist", "Токсична хмара", "Хмара 5с", Kind.SPECIAL_35, 1, 3, 35, false, "", "Кидкові зілля лишають хмару на 5 с."),
    ALCH_F50("alchemist:final_stone", "alchemist", "Філософський камінь", "Команда 15с", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): 15 с зілля діє на всю команду, КД 180 с."),

    // ── DUELIST (4 + 1) ──
    DUELIST_ALTERNATION("duelist:alternation", "duelist", "Чергування", "Чергув.", Kind.PASSIVE, 1, 1, 20, true, "%", "Після заклинання наступний звичайний удар завдає +20% шкоди. КД = 6 с × (базова шкода зброї / 16), мін. 6 с."),
    DUELIST_FOCUS("duelist:focus", "duelist", "Зосередження", "Зосер.", Kind.PASSIVE, 1, 1, 20, true, "%", "Після 3 звичайних влучань наступне заклинання коштує на 25% менше мани."),
    DUELIST_RHYTHM("duelist:rhythm", "duelist", "Ритм", "Ритм", Kind.PASSIVE, 1, 1, 20, true, "%", "Звичайні влучання підвищують швидкість атаки до +10%. Скидається при отриманні шкоди."),
    DUELIST_BLITZ("duelist:blitz", "duelist", "Бліц", "Бліц", Kind.PASSIVE, 1, 1, 20, false, " с", "Ухиляння впритул до ворога скорочує кулдаун заклинань Iron's на 1 с (раз на 5 с)."),
    DUELIST_PARRY_WINDOW("duelist:parry_window", "duelist", "Відточений відбив", "Відбив +", Kind.PASSIVE, 1, 1, 20, false, " с", "Збільшує вікно ідеального парирування з 0.15 с до 0.25 с."),
    DUELIST_F50("duelist:final_blade_dance", "duelist", "Танець клинка", "Танець", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): 8 с кожен 3-й звичайний удар додає +30% шкоди школою останнього заклинання. КД = базова шкода зброї × 1.875 с (20–60 с)."),

    // ── BATTLE MAGE (4 + 1) ──
    BM_CONDUIT("battle_mage:conduit", "battle_mage", "Провідник", "Провід.", Kind.PASSIVE, 1, 1, 20, true, "%", "Після звичайного удару наступне заклинання отримує +20% сили. КД = 6 с × (базова шкода зброї / 16), мін. 6 с."),
    BM_SHARPEN("battle_mage:sharpen", "battle_mage", "Заточка", "Заточ.", Kind.PASSIVE, 1, 1, 20, true, "%", "Після 3 заклинань наступні 3 звичайні удари завдають +10% шкоди."),
    BM_RESONANCE("battle_mage:resonance", "battle_mage", "Резонанс", "Резон.", Kind.PASSIVE, 1, 1, 20, true, "%", "+2% сили магії за кожне заклинання поспіль (макс. +10%). Скидається при отриманні шкоди."),
    BM_RETREAT("battle_mage:retreat", "battle_mage", "Відступ", "Відступ", Kind.PASSIVE, 1, 1, 20, false, " с", "Звичайний удар скорочує кулдаун заклинань Iron's на 1 с (раз на 5 с)."),
    BM_F50("battle_mage:final_arcane_blade", "battle_mage", "Арканний клинок", "Клинок", Kind.FINAL_50, 1, 5, 50, false, "", "Активно (N): 8 с кожне 3-тє атакуюче заклинання повторюється з 30% сили без мани. КД = базова шкода зброї × 1.875 с (20–60 с)."),

    // ── MONK (2 passives, 5 ranks each) ──
    MONK_MELEE_MASTER("monk:melee_master", "monk", "Майстер ближнього бою", "Ближн. бій", Kind.PASSIVE, 5, 1, 20, true, "%", "Збільшує шкоду ударів голими руками, бинтами та кастетами."),
    MONK_PILLAR_OF_FAITH("monk:pillar_of_faith", "monk", "Стовп Віри", "Стовп Віри", Kind.PASSIVE, 5, 1, 20, false, "", "Збільшує максимальну Віру (+20 за рівень). На 5-му рівні прискорює відновлення Віри на 30%.");

    public enum Kind {
        PASSIVE,
        SPECIAL_35,
        FINAL_50
    }

    private static final Map<String, ClassPerk> BY_ID = new HashMap<>();
    private static final Map<String, List<ClassPerk>> BY_TREE = new HashMap<>();

    static {
        for (ClassPerk p : values()) {
            BY_ID.put(p.id, p);
            BY_TREE.computeIfAbsent(p.treeId, k -> new ArrayList<>()).add(p);
        }
    }

    private final String id;
    private final String treeId;
    private final String title;
    private final String shortLabel;
    private final Kind kind;
    private final int maxRank;
    private final int defaultPointCost;
    private final int requiredLevel;
    private final boolean percent;
    private final String unitSuffix;
    private final String description;

    ClassPerk(
        String id,
        String treeId,
        String title,
        String shortLabel,
        Kind kind,
        int maxRank,
        int defaultPointCost,
        int requiredLevel,
        boolean percent,
        String unitSuffix,
        String description
    ) {
        this.id = id;
        this.treeId = treeId;
        this.title = title;
        this.shortLabel = shortLabel;
        this.kind = kind;
        this.maxRank = maxRank;
        this.defaultPointCost = defaultPointCost;
        this.requiredLevel = requiredLevel;
        this.percent = percent;
        this.unitSuffix = unitSuffix;
        this.description = description;
    }

    public String id() { return id; }
    public String treeId() { return treeId; }
    public String title() { return title; }
    public String shortLabel() { return shortLabel; }
    public Kind kind() { return kind; }
    public int maxRank() { return maxRank; }
    public int requiredLevel() { return requiredLevel; }
    public boolean isPercent() { return percent; }
    public String unitSuffix() { return unitSuffix; }
    public String description() { return description; }

    public boolean isImplementedInCurrentStage() {
        return true;
    }

    public ClassPerk prerequisitePerk() {
        return switch (this) {
            case ASSASSIN_F50 -> ASSASSIN_S35;
            case BERSERK_F50 -> BERSERK_S35;
            case TANK_F50 -> TANK_S35;
            case ELEM_F50 -> ELEM_S35;
            case HEALER_F50 -> HEALER_S35;
            case ALCH_F50 -> ALCH_S35;
            default -> null;
        };
    }

    public int pointCost(ClassConfig cfg) {
        if (cfg == null) {
            return defaultPointCost;
        }
        if ("duelist".equals(treeId) && kind == Kind.PASSIVE && cfg.duelistPerks != null) {
            return Math.max(1, cfg.duelistPerks.passivePointCost);
        }
        if ("battle_mage".equals(treeId) && kind == Kind.PASSIVE && cfg.battleMagePerks != null) {
            return Math.max(1, cfg.battleMagePerks.passivePointCost);
        }
        if (cfg.perks == null) {
            return defaultPointCost;
        }
        return switch (kind) {
            case PASSIVE -> Math.max(1, cfg.perks.passivePointCost);
            case SPECIAL_35 -> Math.max(1, cfg.perks.specialPointCost);
            case FINAL_50 -> Math.max(1, cfg.perks.finalPointCost);
        };
    }

    public double valuePerRank(ClassConfig cfg) {
        if (cfg == null || cfg.perks == null) {
            return 0.0;
        }
        ClassConfig.PerksCfg p = cfg.perks;
        return switch (this) {
            case WARRIOR_HP -> p.warriorHp;
            case WARRIOR_STAMINA -> p.warriorStamina;
            case WARRIOR_MELEE -> p.warriorMelee;
            case WARRIOR_ARMOR -> p.warriorArmor;
            case WARRIOR_STAMINA_REGEN -> p.warriorStaminaRegen;

            case MAGE_MANA -> p.mageMana;
            case MAGE_MANA_REGEN -> p.mageManaRegen;
            case MAGE_SPELL_POWER -> p.mageSpellPower;
            case MAGE_COOLDOWN -> p.mageCooldown;
            case MAGE_MANA_COST -> p.mageManaCost;

            case ASSASSIN_CRIT -> p.assassinCrit;
            case ASSASSIN_BACKSTAB -> p.assassinBackstabDmg;
            case ASSASSIN_ATK_SPD -> p.assassinAtkSpd;
            case ASSASSIN_MOVE_SPD -> p.assassinMoveSpd;
            case ASSASSIN_QUIET_STEPS -> p.assassinQuietSteps;
            case ASSASSIN_BLEED -> p.assassinBleed;
            case ASSASSIN_POISON -> p.assassinPoison;
            case ASSASSIN_DODGE_COST -> p.assassinDodgeCost;

            case BERSERK_TWO_HAND -> p.berserkTwoHand;
            case BERSERK_IMPACT -> p.berserkImpact;
            case BERSERK_LOW_HP -> p.berserkLowHp;
            case BERSERK_LIFESTEAL -> p.berserkLifesteal;
            case BERSERK_ARMOR_PEN -> p.berserkArmorPen;
            case BERSERK_STUN -> p.berserkStun;
            case BERSERK_CC_RESIST -> p.berserkCcResist;
            case BERSERK_ATK_STAMINA -> p.berserkAtkStamina;

            case TANK_HP -> p.tankHp;
            case TANK_ARMOR -> p.tankArmor;
            case TANK_KNOCKBACK -> p.tankKnockback;
            case TANK_BLOCK_COST -> p.tankBlockCost;
            case TANK_BLOCK_DR -> p.tankBlockDr;
            case TANK_OOC_REGEN -> p.tankOocRegen;
            case TANK_BOSS_THREAT -> p.tankBossThreat;
            case TANK_DEBUFF_RESIST -> p.tankDebuffResist;

            case ELEM_FIRE -> p.elemFire;
            case ELEM_ICE -> p.elemIce;
            case ELEM_LIGHTNING -> p.elemLightning;
            case ELEM_AOE -> p.elemAoe;
            case ELEM_SINGLE -> p.elemSingle;
            case ELEM_ATTACK_CD -> p.elemAttackCd;
            case ELEM_CAST_TIME -> p.elemCastTime;
            case ELEM_COMBO -> p.elemCombo;

            case HEALER_HEAL -> p.healerHeal;
            case HEALER_SHIELD -> p.healerShield;
            case HEALER_BUFF_DUR -> p.healerBuffDur;
            case HEALER_RADIUS -> p.healerRadius;
            case HEALER_HEAL_CD -> p.healerHealCd;
            case HEALER_HEAL_COST -> p.healerHealCost;
            case HEALER_CLEANSE -> p.healerCleanse;
            case HEALER_ALLY_REGEN -> p.healerAllyRegen;

            case ALCH_POTION_DUR -> p.alchPotionDur;
            case ALCH_POISON_POW -> p.alchPoisonPow;
            case ALCH_BOSS_DEBUFF -> p.alchBossDebuff;
            case ALCH_SPLASH_RAD -> p.alchSplashRad;
            case ALCH_SAVE_POTION -> p.alchSavePotion;
            case ALCH_DRINK_SPD -> p.alchDrinkSpd;
            case ALCH_TEAM_BUFF -> p.alchTeamBuff;
            case ALCH_POISON_RES -> p.alchPoisonRes;

            case DUELIST_ALTERNATION -> cfg.duelistPerks != null ? cfg.duelistPerks.alternationDamageBonus : 0.20;
            case DUELIST_FOCUS -> cfg.duelistPerks != null ? cfg.duelistPerks.focusManaReduction : 0.25;
            case DUELIST_RHYTHM -> cfg.duelistPerks != null ? cfg.duelistPerks.rhythmMaxBonus : 0.10;
            case DUELIST_BLITZ -> cfg.duelistPerks != null ? cfg.duelistPerks.blitzCooldownReduceSec : 1.0;
            case DUELIST_PARRY_WINDOW -> (cfg.duelistPerks != null ? cfg.duelistPerks.parryWindowBonusTicks : 2) * 0.05;

            case BM_CONDUIT -> cfg.battleMagePerks != null ? cfg.battleMagePerks.conduitSpellBonus : 0.20;
            case BM_SHARPEN -> cfg.battleMagePerks != null ? cfg.battleMagePerks.sharpenMeleeBonus : 0.10;
            case BM_RESONANCE -> cfg.battleMagePerks != null
                ? cfg.battleMagePerks.resonanceBonusPerStack * cfg.battleMagePerks.resonanceMaxStacks
                : 0.10;
            case BM_RETREAT -> cfg.battleMagePerks != null ? cfg.battleMagePerks.retreatCooldownReduceSec : 1.0;

            case MONK_MELEE_MASTER -> cfg.monk != null ? cfg.monk.meleeMasterBonusPerRank : 0.08;
            case MONK_PILLAR_OF_FAITH -> cfg.monk != null ? cfg.monk.pillarOfFaithMaxPerRank : 10.0;

            default -> 0.0;
        };
    }

    public String formatValue(double rawVal) {
        if (kind != Kind.PASSIVE) {
            return "-";
        }
        if (percent) {
            double pct = rawVal * 100.0;
            if (Math.abs(pct - Math.rint(pct)) < 0.05) {
                return String.format(Locale.ROOT, "%.0f%s", pct, unitSuffix);
            }
            return String.format(Locale.ROOT, "%.1f%s", pct, unitSuffix);
        }
        if (Math.abs(rawVal - Math.rint(rawVal)) < 0.05) {
            return String.format(Locale.ROOT, "%.0f%s", rawVal, unitSuffix);
        }
        return String.format(Locale.ROOT, "%.2f%s", rawVal, unitSuffix);
    }

    public static ClassPerk byId(String id) {
        if (id == null) {
            return null;
        }
        return BY_ID.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public static List<ClassPerk> forTree(String treeId) {
        if (treeId == null) {
            return List.of();
        }
        List<ClassPerk> list = BY_TREE.get(treeId.trim().toLowerCase(Locale.ROOT));
        return list == null ? List.of() : Collections.unmodifiableList(list);
    }
}
