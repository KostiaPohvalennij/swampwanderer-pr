package com.swampwanderer.classes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * All numeric class balance values, scaling ratios, weapon mastery bonuses,
 * multiclass debuff placeholders, and Iron's Spellbooks category lists.
 * Serialized to config/swampwanderer-classes.json and synced to clients as JSON.
 */
public class ClassConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final int CURRENT_SCHEMA_VERSION = 13;

    public int schemaVersion = CURRENT_SCHEMA_VERSION;
    public int maxRpgLevel = 60;
    public int skillPointsPerLevel = 2;
    public double critChanceCapPercent = 75.0;
    public double baseCritMultiplier = 2.0;

    public int baseUnlockLevel = 10;
    public int subclassUnlockLevel = 20;
    public int multiclassUnlockLevel = 20;
    public int specialPerkUnlockLevel = 35;
    public int finalPerkUnlockLevel = 50;

    public Ratios ratios = new Ratios();
    public WeaponMasteryCfg weaponMastery = new WeaponMasteryCfg();
    public WarriorCfg warrior = new WarriorCfg();
    public MageCfg mage = new MageCfg();
    public AssassinCfg assassin = new AssassinCfg();
    public BerserkCfg berserk = new BerserkCfg();
    public TankCfg tank = new TankCfg();
    public ElementalMageCfg elementalMage = new ElementalMageCfg();
    public HealerCfg healer = new HealerCfg();
    public AlchemistCfg alchemist = new AlchemistCfg();
    public MonkCfg monk = new MonkCfg();
    public MulticlassDebuffsCfg multiclassDebuffs = new MulticlassDebuffsCfg();
    public SpellCategoriesCfg spellCategories = new SpellCategoriesCfg();
    public PerksCfg perks = new PerksCfg();
    public SpecialFinalCfg specialFinal = new SpecialFinalCfg();
    public DuelistPerksCfg duelistPerks = new DuelistPerksCfg();
    public BattleMagePerksCfg battleMagePerks = new BattleMagePerksCfg();
    public Map<String, List<ClassTraitEntry>> classTraits = defaultClassTraits();
    public Map<String, WeaponAbilityExceptionCfg> weaponAbilityExceptions = new LinkedHashMap<>();

    public static class WeaponAbilityExceptionCfg {
        public boolean allowClassDamageModifiers = false;
        public boolean allowClassResourceModifiers = false;
        public boolean allowClassCooldownModifiers = false;
        public boolean allowClassPerkTriggers = false;
        public boolean allowClassEffectModifiers = false;
    }

    public static class BattleMagePerksCfg {
        public int passivePointCost = 1;
        public double conduitSpellBonus = 0.20;
        public double conduitBaseCdSec = 6.0;
        public double conduitWeaponRef = 16.0;
        public double conduitMinCdSec = 6.0;
        public double conduitWindowSec = 8.0;
        public int sharpenSpellsRequired = 3;
        public int sharpenMeleeCharges = 3;
        public double sharpenMeleeBonus = 0.10;
        public double sharpenDecaySec = 10.0;
        public double resonanceBonusPerStack = 0.02;
        public int resonanceMaxStacks = 5;
        public double resonanceDecaySec = 6.0;
        public double retreatCooldownReduceSec = 1.0;
        public double retreatIcdSec = 5.0;
        public double arcaneBladeDurationSec = 8.0;
        public int arcaneBladeEveryNSpells = 3;
        public double arcaneBladeEchoPowerRatio = 0.30;
        public int arcaneBladeEchoDelayTicks = 5;
        public double arcaneBladeCdPerWeaponDmg = 1.875;
        public double arcaneBladeMinCdSec = 20.0;
        public double arcaneBladeMaxCdSec = 60.0;
    }

    public static class DuelistPerksCfg {
        public int passivePointCost = 1;
        public double alternationDamageBonus = 0.20;
        public double alternationBaseCdSec = 6.0;
        public double alternationWeaponRef = 16.0;
        public double alternationMinCdSec = 6.0;
        public double alternationWindowSec = 8.0;
        public int focusHitsRequired = 3;
        public double focusManaReduction = 0.25;
        public double focusDecaySec = 10.0;
        public double rhythmMaxBonus = 0.10;
        public int rhythmMaxStacks = 5;
        public double rhythmDecaySec = 6.0;
        public double blitzCooldownReduceSec = 1.0;
        public double blitzIcdSec = 5.0;
        public double blitzCloseRange = 4.0;
        public int parryWindowBonusTicks = 2;
        public double bladeDanceDurationSec = 8.0;
        public int bladeDanceEveryNHits = 3;
        public double bladeDanceBonusDamageRatio = 0.30;
        public double bladeDanceCdPerWeaponDmg = 1.875;
        public double bladeDanceMinCdSec = 20.0;
        public double bladeDanceMaxCdSec = 60.0;
    }
    public List<ClassUniqueAbilityEntry> uniqueAbilities = defaultUniqueAbilities();

    public static class ClassTraitEntry {
        public String stat = "";
        public double value = 0.0;
        public boolean debuff = false;
        public String label = "";

        public ClassTraitEntry() {}

        public ClassTraitEntry(String stat, double value, boolean debuff, String label) {
            this.stat = stat;
            this.value = value;
            this.debuff = debuff;
            this.label = label;
        }
    }

    public static class ClassUniqueAbilityEntry {
        public String id = "";
        public String ownerClass = "";
        public boolean inheritInSubclasses = true;
        public String name = "";
        public String description = "";
        public boolean enabled = false;

        public ClassUniqueAbilityEntry() {}

        public ClassUniqueAbilityEntry(
            String id,
            String ownerClass,
            boolean inheritInSubclasses,
            String name,
            String description,
            boolean enabled
        ) {
            this.id = id;
            this.ownerClass = ownerClass;
            this.inheritInSubclasses = inheritInSubclasses;
            this.name = name;
            this.description = description;
            this.enabled = enabled;
        }
    }

    public static Map<String, List<ClassTraitEntry>> defaultClassTraits() {
        Map<String, List<ClassTraitEntry>> map = new LinkedHashMap<>();
        map.put("warrior", new ArrayList<>(List.of(
            new ClassTraitEntry("max_health", 0.20, false, "HP"),
            new ClassTraitEntry("stamina", 0.20, false, "Витривалість"),
            new ClassTraitEntry("melee_damage", 0.10, false, "Шкода ближн."),
            new ClassTraitEntry("spell_power", -0.20, true, "Сила заклинань")
        )));
        map.put("mage", new ArrayList<>(List.of(
            new ClassTraitEntry("max_mana", 0.30, false, "Мана"),
            new ClassTraitEntry("mana_regen", 0.20, false, "Реген мани"),
            new ClassTraitEntry("spell_power", 0.10, false, "Сила заклинань"),
            new ClassTraitEntry("melee_damage", -0.20, true, "Шкода ближн.")
        )));
        map.put("assassin", new ArrayList<>(List.of(
            new ClassTraitEntry("move_speed", 0.10, false, "Швидкість руху"),
            new ClassTraitEntry("crit_chance", 8.0, false, "Шанс криту"),
            new ClassTraitEntry("backstab_damage", 0.20, false, "Удар у спину"),
            new ClassTraitEntry("stun_resistance", -0.30, true, "Стійкість до оглушення"),
            new ClassTraitEntry("incoming_knockback", 0.30, true, "Відкидання від ударів")
        )));
        map.put("berserk", new ArrayList<>(List.of(
            new ClassTraitEntry("two_handed_damage", 0.15, false, "Шкода дворучною"),
            new ClassTraitEntry("low_hp_max_damage", 0.20, false, "При низькому HP"),
            new ClassTraitEntry("incoming_damage", 0.10, true, "Отримана шкода")
        )));
        map.put("tank", new ArrayList<>(List.of(
            new ClassTraitEntry("max_health", 0.20, false, "HP"),
            new ClassTraitEntry("armor", 0.15, false, "Броня"),
            new ClassTraitEntry("knockback_resist", 0.30, false, "Стійкість до відкидання"),
            new ClassTraitEntry("move_speed", -0.12, true, "Швидкість руху")
        )));
        map.put("elemental_mage", new ArrayList<>(List.of(
            new ClassTraitEntry("elemental_attack_power", 0.20, false, "Сила стих. атакуючих"),
            new ClassTraitEntry("elemental_attack_cooldown", 0.10, false, "КД стих. атакуючих"),
            new ClassTraitEntry("non_attack_spell_power", -0.10, true, "Сила неатакуючих чар")
        )));
        map.put("healer", new ArrayList<>(List.of(
            new ClassTraitEntry("healing_power", 0.25, false, "Сила лікування"),
            new ClassTraitEntry("buff_duration", 0.20, false, "Тривалість бафів"),
            new ClassTraitEntry("offensive_damage", -0.15, true, "Атакувальна шкода (зброя й атакуючі чари)")
        )));
        map.put("alchemist", new ArrayList<>(List.of(
            new ClassTraitEntry("potion_duration", 0.30, false, "Тривалість зілль"),
            new ClassTraitEntry("poison_debuff_power", 0.20, false, "Сила отрут і дебафів"),
            new ClassTraitEntry("nature_spell_power", 0.15, false, "Сила школи Nature"),
            new ClassTraitEntry("nature_cooldown", 0.10, false, "КД школи Nature"),
            new ClassTraitEntry("direct_offensive_spell_power", -0.15, true, "Прямі атакуючі чари (крім Nature)")
        )));
        return map;
    }

    public static List<ClassUniqueAbilityEntry> defaultUniqueAbilities() {
        return new ArrayList<>(List.of(
            new ClassUniqueAbilityEntry(
                "warrior:grab",
                "warrior",
                true,
                "Захват",
                "Унікальна здібність Воїна (у розробці)",
                false
            )
        ));
    }

    public List<ClassTraitEntry> getTraitsFor(String classOrSubId) {
        if (classOrSubId == null || classOrSubId.isBlank() || classTraits == null) {
            return List.of();
        }
        List<ClassTraitEntry> list = classTraits.get(classOrSubId.trim().toLowerCase(Locale.ROOT));
        return list != null ? list : List.of();
    }

    public static class Ratios {
        public double baseSolo = 1.0;
        public double baseWithSubclass = 0.50;
        public double subclassPure = 1.0;
        public double duelistWarrior = 0.60;
        public double duelistMage = 0.40;
        public double battleMageWarrior = 0.40;
        public double battleMageMage = 0.60;
    }

    public static class WeaponMasteryCfg {
        public double matchDamageBonus = 0.10;
        public double matchCritBonus = 3.0;
        public double mismatchDamagePenalty = -0.10;
    }

    public static class BaseClassTraitsCfg {
        public boolean inheritInSubclasses = true;
        public List<String> strengths = new ArrayList<>();
        public List<String> weaknesses = new ArrayList<>();
        public Map<String, Double> modifiers = new LinkedHashMap<>();
    }

    public static class WarriorCfg {
        public double hpBonus = 0.20;
        public double staminaBonus = 0.20;
        public double meleeDamageBonus = 0.10;
        public BaseClassTraitsCfg traits = new BaseClassTraitsCfg();
    }

    public static class MageCfg {
        public double manaBonus = 0.30;
        public double manaRegenBonus = 0.20;
        public double spellPowerBonus = 0.10;
        public BaseClassTraitsCfg traits = new BaseClassTraitsCfg();
    }

    public static class AssassinCfg {
        public double moveSpeedBonus = 0.10;
        public double critChanceBonus = 8.0;
        public double backstabDamageBonus = 0.20;
        // Дебаф "Легка статура"
        public double stunResistanceDebuff = -0.30;
        public double incomingKnockbackDebuff = 0.30;
    }

    public static class BerserkCfg {
        public double twoHandedDamageBonus = 0.15;
        public double lowHpMaxDamageBonus = 0.20;
        public double lowHpStartThreshold = 0.60;
        public double lowHpFullThreshold = 0.20;
        public double incomingDamageDebuff = 0.10;
    }

    public static class TankCfg {
        public double hpBonus = 0.20;
        public double armorBonus = 0.15;
        public double knockbackResistBonus = 0.30;
        public double moveSpeedDebuff = -0.12;
    }

    public static class ElementalMageCfg {
        public double elementalAttackPowerBonus = 0.20;
        public double elementalAttackCooldownBonus = 0.10;
        public double nonAttackSpellPowerDebuff = -0.10;
    }

    public static class HealerCfg {
        public double healingBonus = 0.25;
        public double buffDurationBonus = 0.20;
        public double offensiveDamageDebuff = -0.15;
    }

    public static class AlchemistCfg {
        public double potionDurationBonus = 0.30;
        public double poisonDebuffPowerBonus = 0.20;
        public double natureSpellPowerBonus = 0.15;
        public double natureCooldownBonus = 0.10;
        public double directOffensiveSpellDebuff = -0.15;
    }

    public static class MulticlassDebuffEntry {
        public double hpDelta = 0.0;
        public double damageDelta = 0.0;
        public double spellPowerDelta = 0.0;
        public double incomingDamageDelta = 0.0;
        public double moveSpeedDelta = 0.0;
        public double manaDelta = 0.0;
        public double staminaDelta = 0.0;
    }

    public static class MonkCfg {
        public double faithDamagePer10Max = 0.04;
        public double faithGainPerHitMin = 3.0;
        public double faithGainPerHitMax = 5.0;
        public double faithGainPerDodgeParryMin = 10.0;
        public double faithGainPerDodgeParryMax = 15.0;
        public double nonMonkWeaponMaxFaithPenalty = 0.50;
        public int outOfCombatDelayTicks = 120;
        public double outOfCombatDecayPerSec = 4.0;
        public double meleeMasterBonusPerRank = 0.08;
        // false = additive (1 + faith + meleeMaster); true = multiplicative ((1 + faith) * (1 + meleeMaster))
        public boolean multiplicativeFaithAndMeleeMaster = false;
        public double pillarOfFaithMaxPerRank = 20.0;
        public double pillarOfFaithRank5DecayReduction = 0.30;
        public double pilgrimSetMaxFaithBonus = 45.0;
        public double pilgrimSetFaithBuffMult = 0.10;
        public double asceticBeadsFaithGenBonusPct = 0.10;
        public double crackedBellDodgeFaithBonus = 5.0;
    }

    public static class MulticlassDebuffsCfg {
        public MulticlassDebuffEntry duelist = new MulticlassDebuffEntry();
        public MulticlassDebuffEntry battleMage = new MulticlassDebuffEntry();
    }

    public static class SpellCategoriesCfg {
        public List<String> elementalSchools = new ArrayList<>(List.of(
            "fire", "ice", "lightning"
        ));
        public List<String> aoeSpells = new ArrayList<>(List.of(
            "irons_spellbooks:fireball",
            "irons_spellbooks:blaze_storm",
            "irons_spellbooks:magma_bomb",
            "irons_spellbooks:scorch",
            "irons_spellbooks:cone_of_cold",
            "irons_spellbooks:frostwave",
            "irons_spellbooks:icicle",
            "irons_spellbooks:chain_lightning",
            "irons_spellbooks:ball_lightning",
            "irons_spellbooks:thunderstorm",
            "irons_spellbooks:shockwave",
            "irons_spellbooks:earthquake",
            "irons_spellbooks:acid_orb",
            "irons_spellbooks:poison_splash",
            "irons_spellbooks:poison_breath",
            "irons_spellbooks:starfall",
            "irons_spellbooks:black_hole",
            "irons_spellbooks:blood_needles",
            "irons_spellbooks:devour",
            "irons_spellbooks:sonic_boom",
            "irons_spellbooks:eldritch_blast",
            "irons_spellbooks:fang_strike",
            "irons_spellbooks:fire_breath",
            "irons_spellbooks:dragon_breath",
            "irons_spellbooks:flaming_barrage",
            "irons_spellbooks:gust",
            "irons_spellbooks:holy_ray",
            "irons_spellbooks:sunbeam",
            "irons_spellbooks:wither_skull"
        ));
        public List<String> healingSpells = new ArrayList<>(List.of(
            "irons_spellbooks:heal",
            "irons_spellbooks:blessing_of_life",
            "irons_spellbooks:healing_circle",
            "irons_spellbooks:greater_heal",
            "irons_spellbooks:wisp"
        ));
        public List<String> poisonDebuffSpells = new ArrayList<>(List.of(
            "irons_spellbooks:poison_arrow",
            "irons_spellbooks:poison_breath",
            "irons_spellbooks:poison_splash",
            "irons_spellbooks:acid_orb",
            "irons_spellbooks:blight",
            "irons_spellbooks:wither_skull",
            "irons_spellbooks:root",
            "irons_spellbooks:slow",
            "irons_spellbooks:firefly_swarm",
            "irons_spellbooks:blood_slash",
            "irons_spellbooks:devour",
            "irons_spellbooks:sacrifice"
        ));
        /**
         * Explicit overrides for direct offensive spells. If empty, any damaging spell
         * not listed in poisonDebuffSpells/healingSpells is treated as direct offensive.
         */
        public List<String> directOffensiveSpells = new ArrayList<>();
    }

    public static class PerksCfg {
        public int passiveMaxRank = 3;
        public int passivePointCost = 1;
        public int specialPointCost = 3;
        public int finalPointCost = 5;

        // Base Warrior (per rank, ratios)
        public double warriorHp = 0.03;
        public double warriorStamina = 0.04;
        public double warriorMelee = 0.02;
        public double warriorArmor = 0.03;
        public double warriorStaminaRegen = 0.04;

        // Base Mage (per rank, ratios)
        public double mageMana = 0.05;
        public double mageManaRegen = 0.05;
        public double mageSpellPower = 0.02;
        public double mageCooldown = 0.02;
        public double mageManaCost = 0.02;

        // Assassin (per rank; crit is percentage points, rest ratios)
        public double assassinCrit = 2.0;
        public double assassinBackstabDmg = 0.04;
        public double assassinAtkSpd = 0.03;
        public double assassinMoveSpd = 0.02;
        public double assassinQuietSteps = 0.20;
        public double assassinBleed = 0.05;
        public double assassinPoison = 0.05;
        public double assassinDodgeCost = 0.05;

        // Berserk
        public double berserkTwoHand = 0.03;
        public double berserkImpact = 0.05;
        public double berserkLowHp = 0.04;
        public double berserkLifesteal = 0.01;
        public double berserkArmorPen = 0.04;
        public double berserkStun = 0.05;
        public double berserkCcResist = 0.05;
        public double berserkAtkStamina = 0.04;

        // Tank
        public double tankHp = 0.04;
        public double tankArmor = 0.04;
        public double tankKnockback = 0.08;
        public double tankBlockCost = 0.06;
        public double tankBlockDr = 0.03;
        public double tankOocRegen = 0.08;
        public double tankBossThreat = 0.10;
        public double tankDebuffResist = 0.05;

        // Elemental Mage
        public double elemFire = 0.04;
        public double elemIce = 0.04;
        public double elemLightning = 0.04;
        public double elemAoe = 0.04;
        public double elemSingle = 0.03;
        public double elemAttackCd = 0.03;
        public double elemCastTime = 0.04;
        public double elemCombo = 0.05;

        // Healer (allyRegen is flat HP/sec per rank)
        public double healerHeal = 0.05;
        public double healerShield = 0.05;
        public double healerBuffDur = 0.06;
        public double healerRadius = 0.08;
        public double healerHealCd = 0.03;
        public double healerHealCost = 0.04;
        public double healerCleanse = 0.08;
        public double healerAllyRegen = 0.2;

        // Alchemist
        public double alchPotionDur = 0.08;
        public double alchPoisonPow = 0.05;
        public double alchBossDebuff = 0.04;
        public double alchSplashRad = 0.08;
        public double alchSavePotion = 0.05;
        public double alchDrinkSpd = 0.08;
        public double alchTeamBuff = 0.05;
        public double alchPoisonRes = 0.10;
    }

    public static class SpecialFinalCfg {
        // Berserk 35: "Лють"
        public double rageDurationSec = 8.0;
        public double rageAttackSpeedBonus = 0.25;
        public double rageIncomingDamageDebuff = 0.15;
        public double rageCooldownSec = 60.0;

        // Berserk 50: "Не зараз"
        public double notTodayInvulnSec = 3.0;
        public double notTodayCooldownSec = 180.0;

        // Tank 35: "Виклик"
        public double tauntRadius = 10.0;
        public double tauntDurationSec = 6.0;
        public double tauntCooldownSec = 30.0;

        // Tank 50: "Бастіон"
        public double bastionDurationSec = 6.0;
        public double bastionRadius = 8.0;
        public double bastionAllyDamageReduction = 0.40;
        public double bastionCooldownSec = 120.0;

        // Elemental Mage 35: "Стихійний вибух"
        public double resonanceWindowSec = 5.0;
        public double resonanceExplosionRatio = 0.30;
        public double resonanceRadius = 3.5;

        // Elemental Mage 50: "Перевантаження"
        public double overloadDurationSec = 10.0;
        public double overloadManaMultiplier = 1.5;
        public double overloadCooldownSec = 180.0;

        // Healer 35: "Надлишковий щит"
        public double overhealShieldMaxHpRatio = 0.15;
        public double overhealShieldDurationSec = 10.0;

        // Healer 50: "Друге дихання"
        public double reviveWindowSec = 6.0;
        public double reviveRadius = 12.0;
        public double reviveHpRatio = 0.30;
        public double reviveCooldownSec = 300.0;

        // Alchemist 35: "Токсична хмара"
        public double alchCloudDurationSec = 5.0;
        public double alchCloudBaseRadius = 3.0;

        // Alchemist 50: "Філософський камінь"
        public double stoneDurationSec = 15.0;
        public double stoneCooldownSec = 180.0;
    }

    public static ClassConfig defaults() {
        ClassConfig cfg = new ClassConfig();
        cfg.sanitize();
        return cfg;
    }

    public void sanitize() {
        if (ratios == null) ratios = new Ratios();
        if (weaponMastery == null) weaponMastery = new WeaponMasteryCfg();
        if (warrior == null) warrior = new WarriorCfg();
        if (warrior.traits == null) warrior.traits = new BaseClassTraitsCfg();
        if (warrior.traits.strengths == null) warrior.traits.strengths = new ArrayList<>();
        if (warrior.traits.weaknesses == null) warrior.traits.weaknesses = new ArrayList<>();
        if (warrior.traits.modifiers == null) warrior.traits.modifiers = new LinkedHashMap<>();
        if (mage == null) mage = new MageCfg();
        if (mage.traits == null) mage.traits = new BaseClassTraitsCfg();
        if (mage.traits.strengths == null) mage.traits.strengths = new ArrayList<>();
        if (mage.traits.weaknesses == null) mage.traits.weaknesses = new ArrayList<>();
        if (mage.traits.modifiers == null) mage.traits.modifiers = new LinkedHashMap<>();
        if (assassin == null) assassin = new AssassinCfg();
        if (berserk == null) berserk = new BerserkCfg();
        berserk.lowHpStartThreshold = Math.max(0.05, Math.min(1.0, berserk.lowHpStartThreshold));
        berserk.lowHpFullThreshold = Math.max(0.0, Math.min(berserk.lowHpStartThreshold - 0.01, berserk.lowHpFullThreshold));
        if (tank == null) tank = new TankCfg();
        if (elementalMage == null) elementalMage = new ElementalMageCfg();
        if (healer == null) healer = new HealerCfg();
        if (alchemist == null) alchemist = new AlchemistCfg();
        if (monk == null) monk = new MonkCfg();
        monk.faithDamagePer10Max = Math.max(0.0, monk.faithDamagePer10Max);
        monk.nonMonkWeaponMaxFaithPenalty = Math.max(0.0, Math.min(1.0, monk.nonMonkWeaponMaxFaithPenalty));
        monk.outOfCombatDelayTicks = Math.max(0, monk.outOfCombatDelayTicks);
        monk.outOfCombatDecayPerSec = Math.max(0.0, monk.outOfCombatDecayPerSec);
        monk.meleeMasterBonusPerRank = Math.max(0.0, monk.meleeMasterBonusPerRank);
        if (monk.faithGainPerHitMax < monk.faithGainPerHitMin) monk.faithGainPerHitMax = monk.faithGainPerHitMin;
        if (monk.faithGainPerDodgeParryMax < monk.faithGainPerDodgeParryMin) monk.faithGainPerDodgeParryMax = monk.faithGainPerDodgeParryMin;
        if (multiclassDebuffs == null) multiclassDebuffs = new MulticlassDebuffsCfg();
        if (multiclassDebuffs.duelist == null) multiclassDebuffs.duelist = new MulticlassDebuffEntry();
        if (multiclassDebuffs.battleMage == null) multiclassDebuffs.battleMage = new MulticlassDebuffEntry();
        if (spellCategories == null) spellCategories = new SpellCategoriesCfg();
        if (spellCategories.elementalSchools == null) spellCategories.elementalSchools = new ArrayList<>();
        if (spellCategories.aoeSpells == null) spellCategories.aoeSpells = new ArrayList<>();
        if (spellCategories.healingSpells == null) spellCategories.healingSpells = new ArrayList<>();
        if (spellCategories.poisonDebuffSpells == null) spellCategories.poisonDebuffSpells = new ArrayList<>();
        if (spellCategories.directOffensiveSpells == null) spellCategories.directOffensiveSpells = new ArrayList<>();
        if (perks == null) perks = new PerksCfg();
        if (specialFinal == null) specialFinal = new SpecialFinalCfg();
        if (duelistPerks == null) duelistPerks = new DuelistPerksCfg();
        duelistPerks.passivePointCost = Math.max(1, duelistPerks.passivePointCost);
        duelistPerks.alternationWeaponRef = Math.max(1.0, duelistPerks.alternationWeaponRef);
        duelistPerks.alternationMinCdSec = Math.max(0.0, duelistPerks.alternationMinCdSec);
        duelistPerks.focusHitsRequired = Math.max(1, duelistPerks.focusHitsRequired);
        duelistPerks.rhythmMaxStacks = Math.max(1, duelistPerks.rhythmMaxStacks);
        duelistPerks.bladeDanceEveryNHits = Math.max(1, duelistPerks.bladeDanceEveryNHits);
        duelistPerks.bladeDanceMaxCdSec = Math.max(duelistPerks.bladeDanceMinCdSec, duelistPerks.bladeDanceMaxCdSec);
        if (battleMagePerks == null) battleMagePerks = new BattleMagePerksCfg();
        battleMagePerks.passivePointCost = Math.max(1, battleMagePerks.passivePointCost);
        battleMagePerks.conduitWeaponRef = Math.max(1.0, battleMagePerks.conduitWeaponRef);
        battleMagePerks.conduitMinCdSec = Math.max(0.0, battleMagePerks.conduitMinCdSec);
        battleMagePerks.sharpenSpellsRequired = Math.max(1, battleMagePerks.sharpenSpellsRequired);
        battleMagePerks.sharpenMeleeCharges = Math.max(1, battleMagePerks.sharpenMeleeCharges);
        battleMagePerks.resonanceMaxStacks = Math.max(1, battleMagePerks.resonanceMaxStacks);
        battleMagePerks.arcaneBladeEveryNSpells = Math.max(1, battleMagePerks.arcaneBladeEveryNSpells);
        battleMagePerks.arcaneBladeEchoDelayTicks = Math.max(1, battleMagePerks.arcaneBladeEchoDelayTicks);
        battleMagePerks.arcaneBladeMaxCdSec = Math.max(battleMagePerks.arcaneBladeMinCdSec, battleMagePerks.arcaneBladeMaxCdSec);
        if (classTraits == null) classTraits = new LinkedHashMap<>();
        Map<String, List<ClassTraitEntry>> defTraits = defaultClassTraits();
        for (Map.Entry<String, List<ClassTraitEntry>> entry : defTraits.entrySet()) {
            List<ClassTraitEntry> existing = classTraits.get(entry.getKey());
            if (existing == null) {
                classTraits.put(entry.getKey(), entry.getValue());
            } else {
                existing.removeIf(t -> t == null || t.stat == null || t.stat.isBlank());
            }
        }
        if (uniqueAbilities == null) {
            uniqueAbilities = defaultUniqueAbilities();
        } else {
            uniqueAbilities.removeIf(a -> a == null || a.id == null || a.id.isBlank());
        }
        if (weaponAbilityExceptions == null) {
            weaponAbilityExceptions = new LinkedHashMap<>();
        } else {
            weaponAbilityExceptions.entrySet().removeIf(e -> e.getKey() == null || e.getKey().isBlank() || e.getValue() == null);
        }
        maxRpgLevel = Math.max(1, Math.min(500, maxRpgLevel));
        skillPointsPerLevel = Math.max(0, Math.min(20, skillPointsPerLevel));
        critChanceCapPercent = Math.max(10.0, Math.min(100.0, critChanceCapPercent));
        baseCritMultiplier = Math.max(1.0, Math.min(10.0, baseCritMultiplier));
        baseUnlockLevel = Math.max(1, baseUnlockLevel);
        subclassUnlockLevel = Math.max(1, subclassUnlockLevel);
        multiclassUnlockLevel = Math.max(1, multiclassUnlockLevel);
        specialPerkUnlockLevel = Math.max(1, specialPerkUnlockLevel);
        finalPerkUnlockLevel = Math.max(1, finalPerkUnlockLevel);
    }

    public WeaponAbilityExceptionCfg getWeaponAbilityException(String abilityId) {
        if (weaponAbilityExceptions == null || abilityId == null || abilityId.isBlank()) {
            return null;
        }
        WeaponAbilityExceptionCfg exact = weaponAbilityExceptions.get(abilityId);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, WeaponAbilityExceptionCfg> entry : weaponAbilityExceptions.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(abilityId)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public boolean isElementalSchool(String schoolPath) {
        if (schoolPath == null || schoolPath.isBlank()) {
            return false;
        }
        String norm = schoolPath.trim().toLowerCase(Locale.ROOT);
        for (String s : spellCategories.elementalSchools) {
            if (s != null && s.trim().toLowerCase(Locale.ROOT).equals(norm)) {
                return true;
            }
        }
        return false;
    }

    public boolean isAoESpell(ResourceLocation spellId) {
        return matchesSpellList(spellCategories.aoeSpells, spellId);
    }

    public boolean isHealingSpell(ResourceLocation spellId) {
        return matchesSpellList(spellCategories.healingSpells, spellId);
    }

    public boolean isPoisonDebuffSpell(ResourceLocation spellId) {
        return matchesSpellList(spellCategories.poisonDebuffSpells, spellId);
    }

    public boolean isDirectOffensiveSpell(ResourceLocation spellId) {
        if (spellId == null) {
            return false;
        }
        if (!spellCategories.directOffensiveSpells.isEmpty()) {
            return matchesSpellList(spellCategories.directOffensiveSpells, spellId);
        }
        return !isPoisonDebuffSpell(spellId) && !isHealingSpell(spellId);
    }

    private static boolean matchesSpellList(List<String> list, ResourceLocation id) {
        if (list == null || id == null) {
            return false;
        }
        String full = id.toString().toLowerCase(Locale.ROOT);
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String entry : list) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String norm = entry.trim().toLowerCase(Locale.ROOT);
            if (norm.equals(full) || (!norm.contains(":") && norm.equals(path))) {
                return true;
            }
        }
        return false;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static ClassConfig fromJson(String json) {
        if (json == null || json.isBlank()) {
            return defaults();
        }
        ClassConfig parsed = GSON.fromJson(json, ClassConfig.class);
        if (parsed == null) {
            return defaults();
        }
        parsed.sanitize();
        return parsed;
    }
}
