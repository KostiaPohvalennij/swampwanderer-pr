package com.swampwanderer.classes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Pure calculator computing active class + subclass base stats, debuffs,
 * multiclass ratios, AND all 58 passive perks strictly from ClassConfig.
 */
public final class ClassStatCalculator {
    private ClassStatCalculator() {}

    public record ComputedClassStats(
        // Attribute modifiers
        double maxHealthMult,
        double staminaMult,
        double staminaRegenMult,
        double meleeDamageMult,
        double attackSpeedMult,
        double armorMult,
        double armorNegation,
        double impactMult,
        double stunArmorMult,
        double knockbackResist,
        double moveSpeedMult,
        double maxManaMult,
        double manaRegenMult,
        double spellPowerMult,
        double elementalAttackPowerBonus,
        double elementalAttackCooldownBonus,
        double nonAttackSpellPowerMult,
        double fireSpellPowerMult,
        double iceSpellPowerMult,
        double lightningSpellPowerMult,
        double natureSpellPowerMult,
        double natureCooldownReduction,
        double cooldownReduction,
        double castTimeReduction,
        // Combat / event modifiers (base + perks)
        double critChanceBonus,
        double backstabDamageBonus,
        double incomingStunTimeMult,
        double incomingKnockbackMult,
        double twoHandedDamageBonus,
        double lowHpMaxDamageBonus,
        double berserkLowHp40Bonus,
        double incomingDamageMult,
        double healingBonus,
        double buffDurationBonus,
        double outgoingOffensiveDamageMult,
        double potionDurationBonus,
        double poisonDebuffPowerBonus,
        double directOffensiveSpellMult,
        // Stage 3 perk modifiers
        double spellManaCostReduction,
        double quietStepsReduction,
        double bleedChance,
        double poisonChance,
        double dodgeStaminaReduction,
        double lifestealRatio,
        double stunChance,
        double ccResist,
        double attackStaminaReduction,
        double blockStaminaReduction,
        double blockDamageReduction,
        double oocRegenBonus,
        double bossThreatBonus,
        double debuffResist,
        double elemAoeBonus,
        double elemSingleBonus,
        double elemAttackCdReduction,
        double elemComboBonus,
        double shieldBonus,
        double supportRadiusBonus,
        double healSpellCdReduction,
        double healSpellCostReduction,
        double cleanseOnHealChance,
        double allyRegenPerSec,
        double bossDebuffBonus,
        double splashRadiusBonus,
        double savePotionChance,
        double drinkSpeedBonus,
        double teamPotionBuffBonus,
        double poisonResist,
        // Active scaling summary (for UI)
        double warriorBaseScale,
        double mageBaseScale,
        double warriorSubScale,
        double mageSubScale,
        boolean debuffsActive,
        // Data-driven extra attribute modifiers from classTraits ("attr:<ns>:<path>")
        Map<ResourceLocation, Double> dynamicAttributeMods
    ) {
        public static ComputedClassStats zero() {
            return new ComputedClassStats(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 1.0, 1.0, 0, 0, 0, 1.0, 0, 0, 1.0, 0, 0, 1.0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, false, Map.of()
            );
        }
    }

    private static final class TraitAccum {
        double maxHealthMult;
        double staminaMult;
        double staminaRegenMult;
        double meleeDamageMult;
        double attackSpeedMult;
        double armorMult;
        double armorNegation;
        double impactMult;
        double stunArmorMult;
        double knockbackResist;
        double moveSpeedMult;
        double maxManaMult;
        double manaRegenMult;
        double spellPowerMult;
        double elementalAttackPowerBonus;
        double elementalAttackCooldownBonus;
        double nonAttackSpellPowerMult = 1.0;
        double fireSpellPowerMult;
        double iceSpellPowerMult;
        double lightningSpellPowerMult;
        double natureSpellPowerMult;
        double natureCooldownReduction;
        double cooldownReduction;
        double castTimeReduction;
        double critChanceBonus;
        double backstabDamageBonus;
        double incomingStunTimeMult = 1.0;
        double incomingKnockbackMult = 1.0;
        double twoHandedDamageBonus;
        double lowHpMaxDamageBonus;
        double incomingDamageMult = 1.0;
        double healingBonus;
        double buffDurationBonus;
        double outgoingOffensiveDamageMult = 1.0;
        double potionDurationBonus;
        double poisonDebuffPowerBonus;
        double directOffensiveSpellMult = 1.0;
        final Map<ResourceLocation, Double> dynamicAttributeMods = new LinkedHashMap<>();
    }

    private static void applyTraits(
        TraitAccum acc,
        List<ClassConfig.ClassTraitEntry> traits,
        double bonusScale,
        double debuffScale
    ) {
        if (traits == null || traits.isEmpty()) {
            return;
        }
        for (ClassConfig.ClassTraitEntry entry : traits) {
            if (entry == null || entry.stat == null || entry.stat.isBlank()) {
                continue;
            }
            double scale = entry.debuff ? debuffScale : bonusScale;
            if (scale <= 0.0) {
                continue;
            }
            String stat = entry.stat.trim().toLowerCase(Locale.ROOT);
            double v = entry.value * scale;
            if (Math.abs(v) < 1.0E-9) {
                continue;
            }
            if (stat.startsWith("attr:")) {
                ResourceLocation attrId = ResourceLocation.tryParse(stat.substring(5).trim());
                if (attrId != null) {
                    acc.dynamicAttributeMods.merge(attrId, v, Double::sum);
                }
                continue;
            }
            switch (stat) {
                case "max_health", "hp" -> acc.maxHealthMult += v;
                case "stamina" -> acc.staminaMult += v;
                case "stamina_regen" -> acc.staminaRegenMult += v;
                case "melee_damage" -> acc.meleeDamageMult += v;
                case "attack_speed" -> acc.attackSpeedMult += v;
                case "armor" -> acc.armorMult += v;
                case "armor_negation" -> acc.armorNegation += v;
                case "impact" -> acc.impactMult += v;
                case "stun_resistance", "stun_armor" -> {
                    acc.stunArmorMult += v;
                    if (v < 0.0) {
                        acc.incomingStunTimeMult *= (1.0 + Math.abs(v));
                    }
                }
                case "incoming_knockback" -> acc.incomingKnockbackMult *= Math.max(0.05, 1.0 + v);
                case "knockback_resist" -> acc.knockbackResist += v;
                case "move_speed" -> acc.moveSpeedMult += v;
                case "max_mana", "mana" -> acc.maxManaMult += v;
                case "mana_regen" -> acc.manaRegenMult += v;
                case "spell_power" -> acc.spellPowerMult += v;
                case "elemental_attack_power" -> acc.elementalAttackPowerBonus += v;
                case "elemental_attack_cooldown" -> acc.elementalAttackCooldownBonus += v;
                case "non_attack_spell_power" -> acc.nonAttackSpellPowerMult *= Math.max(0.1, 1.0 + v);
                case "fire_spell_power" -> acc.fireSpellPowerMult += v;
                case "ice_spell_power" -> acc.iceSpellPowerMult += v;
                case "lightning_spell_power" -> acc.lightningSpellPowerMult += v;
                case "nature_spell_power" -> acc.natureSpellPowerMult += v;
                case "nature_cooldown" -> acc.natureCooldownReduction += v;
                case "cooldown_reduction" -> acc.cooldownReduction += v;
                case "cast_time_reduction" -> acc.castTimeReduction += v;
                case "crit_chance" -> acc.critChanceBonus += v;
                case "backstab_damage" -> acc.backstabDamageBonus += v;
                case "two_handed_damage" -> acc.twoHandedDamageBonus += v;
                case "low_hp_max_damage" -> acc.lowHpMaxDamageBonus += v;
                case "incoming_damage" -> acc.incomingDamageMult *= Math.max(0.1, 1.0 + v);
                case "healing_power", "healing" -> acc.healingBonus += v;
                case "buff_duration" -> acc.buffDurationBonus += v;
                case "offensive_damage" -> acc.outgoingOffensiveDamageMult *= Math.max(0.1, 1.0 + v);
                case "potion_duration" -> acc.potionDurationBonus += v;
                case "poison_debuff_power" -> acc.poisonDebuffPowerBonus += v;
                case "direct_offensive_spell_power" -> acc.directOffensiveSpellMult *= Math.max(0.1, 1.0 + v);
                default -> {}
            }
        }
    }

    public static boolean isSpecialActive(PlayerClassData data, ClassPerk specialPerk) {
        if (data == null || specialPerk == null || specialPerk.kind() != ClassPerk.Kind.SPECIAL_35) {
            return false;
        }
        SubclassType sub = SubclassType.byId(specialPerk.treeId());
        return sub != null && data.isSubclassActive(sub) && data.getPerkRank(specialPerk.id()) >= 1;
    }

    public static double getSpecialScale(PlayerClassData data, ClassConfig cfg, ClassPerk specialPerk) {
        if (!isSpecialActive(data, specialPerk)) {
            return 0.0;
        }
        return getTreeScale(data, cfg, specialPerk.treeId());
    }

    public static boolean isFinalActive(PlayerClassData data, ClassPerk finalPerk) {
        if (data == null || finalPerk == null || finalPerk.kind() != ClassPerk.Kind.FINAL_50) {
            return false;
        }
        ClassType center = data.getCenterClass();
        if (center == null) {
            return false;
        }
        if ("duelist".equals(finalPerk.treeId())) {
            return center == ClassType.DUELIST && data.getPerkRank(finalPerk.id()) >= 1;
        }
        if ("battle_mage".equals(finalPerk.treeId())) {
            return center == ClassType.BATTLE_MAGE && data.getPerkRank(finalPerk.id()) >= 1;
        }
        if (center.isMulticlass()) {
            return false;
        }
        SubclassType sub = SubclassType.byId(finalPerk.treeId());
        return sub != null && data.isSubclassActive(sub) && data.getPerkRank(finalPerk.id()) >= 1;
    }

    public static double getTreeScale(PlayerClassData data, ClassConfig cfg, String treeId) {
        if (data == null || cfg == null || treeId == null || data.getCenterClass() == null) {
            return 0.0;
        }
        ClassType center = data.getCenterClass();
        SubclassType activeWar = data.getActiveWarriorSubclass();
        SubclassType activeMage = data.getActiveMageSubclass();
        return switch (center) {
            case WARRIOR -> {
                if ("warrior".equals(treeId)) {
                    yield activeWar != null ? cfg.ratios.baseWithSubclass : cfg.ratios.baseSolo;
                }
                yield (activeWar != null && activeWar.id().equals(treeId)) ? cfg.ratios.subclassPure : 0.0;
            }
            case MAGE -> {
                if ("mage".equals(treeId)) {
                    yield activeMage != null ? cfg.ratios.baseWithSubclass : cfg.ratios.baseSolo;
                }
                yield (activeMage != null && activeMage.id().equals(treeId)) ? cfg.ratios.subclassPure : 0.0;
            }
            case DUELIST -> {
                if ("duelist".equals(treeId)) yield 1.0;
                if (activeWar != null && activeWar.id().equals(treeId)) yield cfg.ratios.duelistWarrior;
                if (activeMage != null && activeMage.id().equals(treeId)) yield cfg.ratios.duelistMage;
                yield 0.0;
            }
            case BATTLE_MAGE -> {
                if ("battle_mage".equals(treeId)) yield 1.0;
                if (activeWar != null && activeWar.id().equals(treeId)) yield cfg.ratios.battleMageWarrior;
                if (activeMage != null && activeMage.id().equals(treeId)) yield cfg.ratios.battleMageMage;
                yield 0.0;
            }
        };
    }

    private static double perkVal(PlayerClassData data, ClassConfig cfg, ClassPerk perk, double scale) {
        if (scale <= 0.0) {
            return 0.0;
        }
        int rank = Math.min(perk.maxRank(), data.getPerkRank(perk.id()));
        if (rank <= 0) {
            return 0.0;
        }
        return rank * perk.valuePerRank(cfg) * scale;
    }

    public static ComputedClassStats compute(PlayerClassData data, ClassConfig cfg) {
        if (data == null || cfg == null || data.getCenterClass() == null) {
            return ComputedClassStats.zero();
        }
        ComputedClassStats cached = data.getCachedStats(cfg);
        if (cached != null) {
            return cached;
        }
        int rev = data.getRevision();
        ClassType center = data.getCenterClass();
        SubclassType activeWar = data.getActiveWarriorSubclass();
        SubclassType activeMage = data.getActiveMageSubclass();

        double warBaseScale = 0.0;
        double mageBaseScale = 0.0;
        double warSubScale = 0.0;
        double mageSubScale = 0.0;
        boolean applyDebuffs = false;
        ClassConfig.MulticlassDebuffEntry mcDebuff = null;

        switch (center) {
            case WARRIOR -> {
                warBaseScale = activeWar != null ? cfg.ratios.baseWithSubclass : cfg.ratios.baseSolo;
                warSubScale = activeWar != null ? cfg.ratios.subclassPure : 0.0;
                applyDebuffs = true;
            }
            case MAGE -> {
                mageBaseScale = activeMage != null ? cfg.ratios.baseWithSubclass : cfg.ratios.baseSolo;
                mageSubScale = activeMage != null ? cfg.ratios.subclassPure : 0.0;
                applyDebuffs = true;
            }
            case DUELIST -> {
                warSubScale = activeWar != null ? cfg.ratios.duelistWarrior : 0.0;
                mageSubScale = activeMage != null ? cfg.ratios.duelistMage : 0.0;
                mcDebuff = cfg.multiclassDebuffs.duelist;
            }
            case BATTLE_MAGE -> {
                warSubScale = activeWar != null ? cfg.ratios.battleMageWarrior : 0.0;
                mageSubScale = activeMage != null ? cfg.ratios.battleMageMage : 0.0;
                mcDebuff = cfg.multiclassDebuffs.battleMage;
            }
        }

        double maxHealthMult = 0.0;
        double staminaMult = 0.0;
        double staminaRegenMult = 0.0;
        double meleeDamageMult = 0.0;
        double attackSpeedMult = 0.0;
        double armorMult = 0.0;
        double armorNegation = 0.0;
        double impactMult = 0.0;
        double stunArmorMult = 0.0;
        double knockbackResist = 0.0;
        double moveSpeedMult = 0.0;
        double maxManaMult = 0.0;
        double manaRegenMult = 0.0;
        double spellPowerMult = 0.0;
        double elementalAttackPowerBonus = 0.0;
        double elementalAttackCooldownBonus = 0.0;
        double nonAttackSpellPowerMult = 1.0;
        double fireSpellPowerMult = 0.0;
        double iceSpellPowerMult = 0.0;
        double lightningSpellPowerMult = 0.0;
        double natureSpellPowerMult = 0.0;
        double natureCooldownReduction = 0.0;
        double cooldownReduction = 0.0;
        double castTimeReduction = 0.0;

        double critChanceBonus = 0.0;
        double backstabDamageBonus = 0.0;
        double incomingStunTimeMult = 1.0;
        double incomingKnockbackMult = 1.0;
        double twoHandedDamageBonus = 0.0;
        double lowHpMaxDamageBonus = 0.0;
        double berserkLowHp40Bonus = 0.0;
        double incomingDamageMult = 1.0;
        double healingBonus = 0.0;
        double buffDurationBonus = 0.0;
        double outgoingOffensiveDamageMult = 1.0;
        double potionDurationBonus = 0.0;
        double poisonDebuffPowerBonus = 0.0;
        double directOffensiveSpellMult = 1.0;

        double spellManaCostReduction = 0.0;
        double quietStepsReduction = 0.0;
        double bleedChance = 0.0;
        double poisonChance = 0.0;
        double dodgeStaminaReduction = 0.0;
        double lifestealRatio = 0.0;
        double stunChance = 0.0;
        double ccResist = 0.0;
        double attackStaminaReduction = 0.0;
        double blockStaminaReduction = 0.0;
        double blockDamageReduction = 0.0;
        double oocRegenBonus = 0.0;
        double bossThreatBonus = 0.0;
        double debuffResist = 0.0;
        double elemAoeBonus = 0.0;
        double elemSingleBonus = 0.0;
        double elemAttackCdReduction = 0.0;
        double elemComboBonus = 0.0;
        double shieldBonus = 0.0;
        double supportRadiusBonus = 0.0;
        double healSpellCdReduction = 0.0;
        double healSpellCostReduction = 0.0;
        double cleanseOnHealChance = 0.0;
        double allyRegenPerSec = 0.0;
        double bossDebuffBonus = 0.0;
        double splashRadiusBonus = 0.0;
        double savePotionChance = 0.0;
        double drinkSpeedBonus = 0.0;
        double teamPotionBuffBonus = 0.0;
        double poisonResist = 0.0;

        TraitAccum acc = new TraitAccum();

        // ── Base Warrior data-driven traits (bonuses + debuff scale together; 0 in multiclass) + 5 passives ──
        if (warBaseScale > 0.0) {
            applyTraits(acc, cfg.getTraitsFor("warrior"), warBaseScale, warBaseScale);
            maxHealthMult += acc.maxHealthMult; acc.maxHealthMult = 0.0;
            staminaMult += acc.staminaMult; acc.staminaMult = 0.0;
            staminaRegenMult += acc.staminaRegenMult; acc.staminaRegenMult = 0.0;
            meleeDamageMult += acc.meleeDamageMult; acc.meleeDamageMult = 0.0;
            attackSpeedMult += acc.attackSpeedMult; acc.attackSpeedMult = 0.0;
            armorMult += acc.armorMult; acc.armorMult = 0.0;
            armorNegation += acc.armorNegation; acc.armorNegation = 0.0;
            impactMult += acc.impactMult; acc.impactMult = 0.0;
            stunArmorMult += acc.stunArmorMult; acc.stunArmorMult = 0.0;
            knockbackResist += acc.knockbackResist; acc.knockbackResist = 0.0;
            moveSpeedMult += acc.moveSpeedMult; acc.moveSpeedMult = 0.0;
            maxManaMult += acc.maxManaMult; acc.maxManaMult = 0.0;
            manaRegenMult += acc.manaRegenMult; acc.manaRegenMult = 0.0;
            spellPowerMult += acc.spellPowerMult; acc.spellPowerMult = 0.0;
            elementalAttackPowerBonus += acc.elementalAttackPowerBonus; acc.elementalAttackPowerBonus = 0.0;
            elementalAttackCooldownBonus += acc.elementalAttackCooldownBonus; acc.elementalAttackCooldownBonus = 0.0;
            nonAttackSpellPowerMult *= acc.nonAttackSpellPowerMult; acc.nonAttackSpellPowerMult = 1.0;
            fireSpellPowerMult += acc.fireSpellPowerMult; acc.fireSpellPowerMult = 0.0;
            iceSpellPowerMult += acc.iceSpellPowerMult; acc.iceSpellPowerMult = 0.0;
            lightningSpellPowerMult += acc.lightningSpellPowerMult; acc.lightningSpellPowerMult = 0.0;
            natureSpellPowerMult += acc.natureSpellPowerMult; acc.natureSpellPowerMult = 0.0;
            natureCooldownReduction += acc.natureCooldownReduction; acc.natureCooldownReduction = 0.0;
            cooldownReduction += acc.cooldownReduction; acc.cooldownReduction = 0.0;
            castTimeReduction += acc.castTimeReduction; acc.castTimeReduction = 0.0;
            critChanceBonus += acc.critChanceBonus; acc.critChanceBonus = 0.0;
            backstabDamageBonus += acc.backstabDamageBonus; acc.backstabDamageBonus = 0.0;
            incomingStunTimeMult *= acc.incomingStunTimeMult; acc.incomingStunTimeMult = 1.0;
            incomingKnockbackMult *= acc.incomingKnockbackMult; acc.incomingKnockbackMult = 1.0;
            twoHandedDamageBonus += acc.twoHandedDamageBonus; acc.twoHandedDamageBonus = 0.0;
            lowHpMaxDamageBonus += acc.lowHpMaxDamageBonus; acc.lowHpMaxDamageBonus = 0.0;
            incomingDamageMult *= acc.incomingDamageMult; acc.incomingDamageMult = 1.0;
            healingBonus += acc.healingBonus; acc.healingBonus = 0.0;
            buffDurationBonus += acc.buffDurationBonus; acc.buffDurationBonus = 0.0;
            outgoingOffensiveDamageMult *= acc.outgoingOffensiveDamageMult; acc.outgoingOffensiveDamageMult = 1.0;
            potionDurationBonus += acc.potionDurationBonus; acc.potionDurationBonus = 0.0;
            poisonDebuffPowerBonus += acc.poisonDebuffPowerBonus; acc.poisonDebuffPowerBonus = 0.0;
            directOffensiveSpellMult *= acc.directOffensiveSpellMult; acc.directOffensiveSpellMult = 1.0;

            maxHealthMult += perkVal(data, cfg, ClassPerk.WARRIOR_HP, warBaseScale);
            staminaMult += perkVal(data, cfg, ClassPerk.WARRIOR_STAMINA, warBaseScale);
            meleeDamageMult += perkVal(data, cfg, ClassPerk.WARRIOR_MELEE, warBaseScale);
            armorMult += perkVal(data, cfg, ClassPerk.WARRIOR_ARMOR, warBaseScale);
            staminaRegenMult += perkVal(data, cfg, ClassPerk.WARRIOR_STAMINA_REGEN, warBaseScale);
        }

        // ── Base Mage data-driven traits (bonuses + debuff scale together; 0 in multiclass) + 5 passives ──
        if (mageBaseScale > 0.0) {
            applyTraits(acc, cfg.getTraitsFor("mage"), mageBaseScale, mageBaseScale);

            maxManaMult += perkVal(data, cfg, ClassPerk.MAGE_MANA, mageBaseScale);
            manaRegenMult += perkVal(data, cfg, ClassPerk.MAGE_MANA_REGEN, mageBaseScale);
            spellPowerMult += perkVal(data, cfg, ClassPerk.MAGE_SPELL_POWER, mageBaseScale);
            cooldownReduction += perkVal(data, cfg, ClassPerk.MAGE_COOLDOWN, mageBaseScale);
            spellManaCostReduction += perkVal(data, cfg, ClassPerk.MAGE_MANA_COST, mageBaseScale);
        }

        // ── Warrior subclass data-driven traits + 8 passives ──
        if (activeWar != null && warSubScale > 0.0) {
            applyTraits(acc, cfg.getTraitsFor(activeWar.id()), warSubScale, applyDebuffs ? 1.0 : 0.0);
            switch (activeWar) {
                case ASSASSIN -> {
                    critChanceBonus += perkVal(data, cfg, ClassPerk.ASSASSIN_CRIT, warSubScale);
                    backstabDamageBonus += perkVal(data, cfg, ClassPerk.ASSASSIN_BACKSTAB, warSubScale);
                    attackSpeedMult += perkVal(data, cfg, ClassPerk.ASSASSIN_ATK_SPD, warSubScale);
                    moveSpeedMult += perkVal(data, cfg, ClassPerk.ASSASSIN_MOVE_SPD, warSubScale);
                    quietStepsReduction += perkVal(data, cfg, ClassPerk.ASSASSIN_QUIET_STEPS, warSubScale);
                    if (isFinalActive(data, ClassPerk.ASSASSIN_F50)) {
                        quietStepsReduction = 1.0;
                    }
                    bleedChance += perkVal(data, cfg, ClassPerk.ASSASSIN_BLEED, warSubScale);
                    poisonChance += perkVal(data, cfg, ClassPerk.ASSASSIN_POISON, warSubScale);
                    dodgeStaminaReduction += perkVal(data, cfg, ClassPerk.ASSASSIN_DODGE_COST, warSubScale);
                }
                case BERSERK -> {
                    twoHandedDamageBonus += perkVal(data, cfg, ClassPerk.BERSERK_TWO_HAND, warSubScale);
                    impactMult += perkVal(data, cfg, ClassPerk.BERSERK_IMPACT, warSubScale);
                    berserkLowHp40Bonus += perkVal(data, cfg, ClassPerk.BERSERK_LOW_HP, warSubScale);
                    lifestealRatio += perkVal(data, cfg, ClassPerk.BERSERK_LIFESTEAL, warSubScale);
                    armorNegation += perkVal(data, cfg, ClassPerk.BERSERK_ARMOR_PEN, warSubScale) * 100.0;
                    stunChance += perkVal(data, cfg, ClassPerk.BERSERK_STUN, warSubScale);
                    ccResist += perkVal(data, cfg, ClassPerk.BERSERK_CC_RESIST, warSubScale);
                    attackStaminaReduction += perkVal(data, cfg, ClassPerk.BERSERK_ATK_STAMINA, warSubScale);
                }
                case TANK -> {
                    maxHealthMult += perkVal(data, cfg, ClassPerk.TANK_HP, warSubScale);
                    armorMult += perkVal(data, cfg, ClassPerk.TANK_ARMOR, warSubScale);
                    knockbackResist += perkVal(data, cfg, ClassPerk.TANK_KNOCKBACK, warSubScale);
                    blockStaminaReduction += perkVal(data, cfg, ClassPerk.TANK_BLOCK_COST, warSubScale);
                    blockDamageReduction += perkVal(data, cfg, ClassPerk.TANK_BLOCK_DR, warSubScale);
                    oocRegenBonus += perkVal(data, cfg, ClassPerk.TANK_OOC_REGEN, warSubScale);
                    bossThreatBonus += perkVal(data, cfg, ClassPerk.TANK_BOSS_THREAT, warSubScale);
                    debuffResist += perkVal(data, cfg, ClassPerk.TANK_DEBUFF_RESIST, warSubScale);
                }
                default -> {}
            }
        }

        // ── Mage subclass data-driven traits + 8 passives ──
        if (activeMage != null && mageSubScale > 0.0) {
            applyTraits(acc, cfg.getTraitsFor(activeMage.id()), mageSubScale, applyDebuffs ? 1.0 : 0.0);
            switch (activeMage) {
                case ELEMENTAL_MAGE -> {
                    fireSpellPowerMult += perkVal(data, cfg, ClassPerk.ELEM_FIRE, mageSubScale);
                    iceSpellPowerMult += perkVal(data, cfg, ClassPerk.ELEM_ICE, mageSubScale);
                    lightningSpellPowerMult += perkVal(data, cfg, ClassPerk.ELEM_LIGHTNING, mageSubScale);
                    elemAoeBonus += perkVal(data, cfg, ClassPerk.ELEM_AOE, mageSubScale);
                    elemSingleBonus += perkVal(data, cfg, ClassPerk.ELEM_SINGLE, mageSubScale);
                    elemAttackCdReduction += perkVal(data, cfg, ClassPerk.ELEM_ATTACK_CD, mageSubScale);
                    castTimeReduction += perkVal(data, cfg, ClassPerk.ELEM_CAST_TIME, mageSubScale);
                    elemComboBonus += perkVal(data, cfg, ClassPerk.ELEM_COMBO, mageSubScale);
                }
                case HEALER -> {
                    healingBonus += perkVal(data, cfg, ClassPerk.HEALER_HEAL, mageSubScale);
                    shieldBonus += perkVal(data, cfg, ClassPerk.HEALER_SHIELD, mageSubScale);
                    buffDurationBonus += perkVal(data, cfg, ClassPerk.HEALER_BUFF_DUR, mageSubScale);
                    supportRadiusBonus += perkVal(data, cfg, ClassPerk.HEALER_RADIUS, mageSubScale);
                    healSpellCdReduction += perkVal(data, cfg, ClassPerk.HEALER_HEAL_CD, mageSubScale);
                    healSpellCostReduction += perkVal(data, cfg, ClassPerk.HEALER_HEAL_COST, mageSubScale);
                    cleanseOnHealChance += perkVal(data, cfg, ClassPerk.HEALER_CLEANSE, mageSubScale);
                    allyRegenPerSec += perkVal(data, cfg, ClassPerk.HEALER_ALLY_REGEN, mageSubScale);
                }
                case ALCHEMIST -> {
                    potionDurationBonus += perkVal(data, cfg, ClassPerk.ALCH_POTION_DUR, mageSubScale);
                    poisonDebuffPowerBonus += perkVal(data, cfg, ClassPerk.ALCH_POISON_POW, mageSubScale);
                    bossDebuffBonus += perkVal(data, cfg, ClassPerk.ALCH_BOSS_DEBUFF, mageSubScale);
                    splashRadiusBonus += perkVal(data, cfg, ClassPerk.ALCH_SPLASH_RAD, mageSubScale);
                    savePotionChance += perkVal(data, cfg, ClassPerk.ALCH_SAVE_POTION, mageSubScale);
                    drinkSpeedBonus += perkVal(data, cfg, ClassPerk.ALCH_DRINK_SPD, mageSubScale);
                    teamPotionBuffBonus += perkVal(data, cfg, ClassPerk.ALCH_TEAM_BUFF, mageSubScale);
                    poisonResist += perkVal(data, cfg, ClassPerk.ALCH_POISON_RES, mageSubScale);
                }
                default -> {}
            }
        }

        // Merge accumulated data-driven trait modifiers
        maxHealthMult += acc.maxHealthMult;
        staminaMult += acc.staminaMult;
        staminaRegenMult += acc.staminaRegenMult;
        meleeDamageMult += acc.meleeDamageMult;
        attackSpeedMult += acc.attackSpeedMult;
        armorMult += acc.armorMult;
        armorNegation += acc.armorNegation;
        impactMult += acc.impactMult;
        stunArmorMult += acc.stunArmorMult;
        knockbackResist += acc.knockbackResist;
        moveSpeedMult += acc.moveSpeedMult;
        maxManaMult += acc.maxManaMult;
        manaRegenMult += acc.manaRegenMult;
        spellPowerMult += acc.spellPowerMult;
        elementalAttackPowerBonus += acc.elementalAttackPowerBonus;
        elementalAttackCooldownBonus += acc.elementalAttackCooldownBonus;
        nonAttackSpellPowerMult *= acc.nonAttackSpellPowerMult;
        fireSpellPowerMult += acc.fireSpellPowerMult;
        iceSpellPowerMult += acc.iceSpellPowerMult;
        lightningSpellPowerMult += acc.lightningSpellPowerMult;
        natureSpellPowerMult += acc.natureSpellPowerMult;
        natureCooldownReduction += acc.natureCooldownReduction;
        cooldownReduction += acc.cooldownReduction;
        castTimeReduction += acc.castTimeReduction;
        critChanceBonus += acc.critChanceBonus;
        backstabDamageBonus += acc.backstabDamageBonus;
        incomingStunTimeMult *= acc.incomingStunTimeMult;
        incomingKnockbackMult *= acc.incomingKnockbackMult;
        twoHandedDamageBonus += acc.twoHandedDamageBonus;
        lowHpMaxDamageBonus += acc.lowHpMaxDamageBonus;
        incomingDamageMult *= acc.incomingDamageMult;
        healingBonus += acc.healingBonus;
        buffDurationBonus += acc.buffDurationBonus;
        outgoingOffensiveDamageMult *= acc.outgoingOffensiveDamageMult;
        potionDurationBonus += acc.potionDurationBonus;
        poisonDebuffPowerBonus += acc.poisonDebuffPowerBonus;
        directOffensiveSpellMult *= acc.directOffensiveSpellMult;

        // Optional manual multiclass debuffs from JSON config (0 by default)
        if (mcDebuff != null) {
            maxHealthMult += mcDebuff.hpDelta;
            meleeDamageMult += mcDebuff.damageDelta;
            spellPowerMult += mcDebuff.spellPowerDelta;
            incomingDamageMult *= Math.max(0.1, 1.0 + mcDebuff.incomingDamageDelta);
            moveSpeedMult += mcDebuff.moveSpeedDelta;
            maxManaMult += mcDebuff.manaDelta;
            staminaMult += mcDebuff.staminaDelta;
        }

        ComputedClassStats result = new ComputedClassStats(
            maxHealthMult, staminaMult, staminaRegenMult, meleeDamageMult, attackSpeedMult,
            armorMult, armorNegation, impactMult, stunArmorMult, knockbackResist, moveSpeedMult, maxManaMult, manaRegenMult,
            spellPowerMult, elementalAttackPowerBonus, elementalAttackCooldownBonus, nonAttackSpellPowerMult, fireSpellPowerMult, iceSpellPowerMult,
            lightningSpellPowerMult, natureSpellPowerMult, natureCooldownReduction, cooldownReduction, castTimeReduction,
            critChanceBonus, backstabDamageBonus, incomingStunTimeMult, incomingKnockbackMult, twoHandedDamageBonus,
            lowHpMaxDamageBonus, berserkLowHp40Bonus, incomingDamageMult, healingBonus,
            buffDurationBonus, outgoingOffensiveDamageMult, potionDurationBonus,
            poisonDebuffPowerBonus, directOffensiveSpellMult,
            spellManaCostReduction, quietStepsReduction, bleedChance, poisonChance,
            dodgeStaminaReduction, lifestealRatio, stunChance, ccResist,
            attackStaminaReduction, blockStaminaReduction, blockDamageReduction,
            oocRegenBonus, bossThreatBonus, debuffResist, elemAoeBonus, elemSingleBonus,
            elemAttackCdReduction, elemComboBonus, shieldBonus, supportRadiusBonus,
            healSpellCdReduction, healSpellCostReduction, cleanseOnHealChance, allyRegenPerSec,
            bossDebuffBonus, splashRadiusBonus, savePotionChance, drinkSpeedBonus,
            teamPotionBuffBonus, poisonResist,
            warBaseScale, mageBaseScale, warSubScale, mageSubScale, applyDebuffs,
            Map.copyOf(acc.dynamicAttributeMods)
        );
        data.putCachedStats(rev, cfg, result);
        return result;
    }

    public static List<String> buildSummaryLines(PlayerClassData data, ClassConfig cfg) {
        List<String> lines = new ArrayList<>();
        if (data == null || data.getCenterClass() == null) {
            lines.add("Клас не обрано");
            return lines;
        }
        ComputedClassStats s = compute(data, cfg);
        addPctLine(lines, "HP", s.maxHealthMult());
        addPctLine(lines, "Витривалість", s.staminaMult());
        addPctLine(lines, "Рег. стаміни", s.staminaRegenMult());
        addPctLine(lines, "Шкода ближн.", s.meleeDamageMult());
        addPctLine(lines, "Шв. атаки", s.attackSpeedMult());
        addPctLine(lines, "Броня", s.armorMult());
        if (Math.abs(s.armorNegation()) > 0.05) {
            lines.add(String.format(Locale.ROOT, "Пробиття броні: +%.0f%%", s.armorNegation()));
        }
        addPctLine(lines, "Стійк. відкид.", s.knockbackResist());
        addPctLine(lines, "Шв. руху", s.moveSpeedMult());
        addPctLine(lines, "Мана", s.maxManaMult());
        addPctLine(lines, "Реген мани", s.manaRegenMult());
        addPctLine(lines, "Сила магії", s.spellPowerMult());
        addPctLine(lines, "Стих. атакуючі чари", s.elementalAttackPowerBonus());
        addPctLine(lines, "КД стих. атакуючих", -s.elementalAttackCooldownBonus());
        if (Math.abs(s.nonAttackSpellPowerMult() - 1.0) > 0.001) {
            addPctLine(lines, "Неатакуючі чари", s.nonAttackSpellPowerMult() - 1.0);
        }
        addPctLine(lines, "Вогонь / Лід / Блиск.", Math.max(s.fireSpellPowerMult(), Math.max(s.iceSpellPowerMult(), s.lightningSpellPowerMult())));
        addPctLine(lines, "КД заклинань", -s.cooldownReduction());
        addPctLine(lines, "Час касту", -s.castTimeReduction());
        addPctLine(lines, "Вартість мани", -s.spellManaCostReduction());
        if (Math.abs(s.critChanceBonus()) > 0.01) {
            lines.add(String.format(Locale.ROOT, "Шанс криту: %+.1f%%", s.critChanceBonus()));
        }
        addPctLine(lines, "Удар у спину", s.backstabDamageBonus());
        addPctLine(lines, "Сила удару (Impact)", s.impactMult());
        addPctLine(lines, "Стійкість до оглуш.", s.stunArmorMult());
        if (Math.abs(s.incomingKnockbackMult() - 1.0) > 0.001) {
            addPctLine(lines, "Відкидання від ударів", s.incomingKnockbackMult() - 1.0);
        }
        addPctLine(lines, "Дворуч. зброя", s.twoHandedDamageBonus());
        addPctLine(lines, "Низьке HP (до)", s.lowHpMaxDamageBonus());
        addPctLine(lines, "HP < 40% шкода", s.berserkLowHp40Bonus());
        addPctLine(lines, "Вампіризм", s.lifestealRatio());
        addPctLine(lines, "Тиша кроків", s.quietStepsReduction());
        if (Math.abs(s.incomingDamageMult() - 1.0) > 0.001) {
            addPctLine(lines, "Вхідна шкода", s.incomingDamageMult() - 1.0);
        }
        addPctLine(lines, "Лікування", s.healingBonus());
        addPctLine(lines, "Щити", s.shieldBonus());
        addPctLine(lines, "Трив. бафів", s.buffDurationBonus());
        if (s.allyRegenPerSec() > 0.001) {
            lines.add(String.format(Locale.ROOT, "Аура HP: +%.2f HP/с", s.allyRegenPerSec()));
        }
        if (Math.abs(s.outgoingOffensiveDamageMult() - 1.0) > 0.001) {
            addPctLine(lines, "Власна шкода", s.outgoingOffensiveDamageMult() - 1.0);
        }
        addPctLine(lines, "Трив. зілль", s.potionDurationBonus());
        addPctLine(lines, "Отрута/дебафи", s.poisonDebuffPowerBonus());
        addPctLine(lines, "Сила Nature", s.natureSpellPowerMult());
        addPctLine(lines, "КД Nature", -s.natureCooldownReduction());
        if (Math.abs(s.directOffensiveSpellMult() - 1.0) > 0.001) {
            addPctLine(lines, "Прямі чари (крім Nature)", s.directOffensiveSpellMult() - 1.0);
        }
        if (lines.isEmpty()) {
            lines.add("Активних бонусів немає");
        }
        return lines;
    }

    private static void addPctLine(List<String> out, String label, double ratio) {
        if (Math.abs(ratio) > 0.0005) {
            int pct = (int) Math.round(ratio * 100.0);
            out.add(label + ": " + (pct >= 0 ? "+" : "") + pct + "%");
        }
    }
}
