package com.swampwanderer.progression;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;

/**
 * Full Class & Progression Design Document implementation (11-page spec):
 * - Base Cores (Warrior, Mage): 5 progressive nodes (levels 1-5), 50% inheritance on transition at Lv 5+.
 * - 6 Subclasses (Assassin, Berserk, Tank, Elemental Mage, Healer, Alchemist): 6 progressive nodes each.
 * - 2 Hybrid Multiclasses (Duelist, Battle Mage): 6 progressive nodes + 3-node Cross-Access Bridge at 0.5x.
 */
public final class SpecializationType {
    private SpecializationType() {}

    public static final int SUBCLASS_UNLOCK_LEVEL = 5;
    public static final double BASE_INHERITANCE_RATIO = 0.50;
    public static final double HYBRID_SUBCLASS_RATIO = 0.80;
    public static final float FIXED_CRIT_MULTIPLIER = 2.0f;
    public static final ResourceLocation INVISIBILITY_SPELL_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "invisibility");

    public static boolean hasFullInvisibilityUnlocked(PlayerProgressionData data) {
        return data != null && data.isSubclassActive(Subclass.ASSASSIN) && data.getSubclassRank(Subclass.ASSASSIN) >= 8;
    }

    public static int getEffectiveMagicMaxLevel(PlayerProgressionData data, ResourceLocation spellId, int ruleMaxLevel) {
        if (INVISIBILITY_SPELL_ID.equals(spellId) && !hasFullInvisibilityUnlocked(data)) {
            return Math.max(1, ruleMaxLevel / 2);
        }
        return ruleMaxLevel;
    }

    public static final List<ResourceLocation> ALL_SPEC_MODIFIER_IDS = List.of(
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_max_health_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_attack_damage"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_attack_speed"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_armor_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_knockback_res"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_move_speed"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_max_mana_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_spell_power_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_mana_regen_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_cast_time"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_spell_cooldown"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_spell_resist"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_max_stamina_mult"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_stamina_regen_mult")
    );

    public record StatProfile(
        double maxHealthMult,
        double attackDamageMult,
        double attackSpeedMult,
        double armorMult,
        double knockbackRes,
        double moveSpeedMult,
        double maxManaMult,
        double spellPowerMult,
        double manaRegenMult,
        double castTimeReduction,
        double spellCooldownReduction,
        double spellResist,
        double maxStaminaMult,
        double staminaRegenMult,
        double dodgeStaminaCostDelta,
        double guardStaminaCostDelta,
        double extraCritChance,
        double backstabCritChance,
        double toxicBladeBonus,
        double aoeIncomingDamageMult,
        double incomingPhysicalDamageMult,
        double lowHpIncomingDamageMult,
        double incomingCritDamageReduction,
        double incomingHealDelta,
        double outgoingHealBonus,
        double debuffDurationSelfReduction,
        double buffPotionDurationBonus,
        double enemyDebuffDurationBonus,
        double poisonAcidResist,
        double crowdVulnerability,
        double stepSoundReduction,
        double instantKillChance,
        int bloodlustMaxStacks,
        boolean hyperarmor,
        boolean parryWeakness,
        boolean elementalResonance,
        boolean supportAura,
        boolean frugalBrewer,
        boolean catalyst,
        boolean duelistTempo,
        boolean duelistFlexStance,
        boolean duelistAbsoluteRhythm,
        boolean battleMageArcaneFlow,
        boolean battleMageCloseCast,
        boolean battleMageResonance,
        boolean invisibilityMastery,
        boolean phantomStrikes
    ) {
        public static StatProfile zero() {
            return new StatProfile(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, false, false, false, false, false, false, false, false, false, false, false, false, false, false
            );
        }

        public StatProfile scaled(double f) {
            return new StatProfile(
                maxHealthMult * f,
                attackDamageMult * f,
                attackSpeedMult * f,
                armorMult * f,
                knockbackRes * f,
                moveSpeedMult * f,
                maxManaMult * f,
                spellPowerMult * f,
                manaRegenMult * f,
                castTimeReduction * f,
                spellCooldownReduction * f,
                spellResist * f,
                maxStaminaMult * f,
                staminaRegenMult * f,
                dodgeStaminaCostDelta * f,
                guardStaminaCostDelta * f,
                extraCritChance * f,
                backstabCritChance * f,
                toxicBladeBonus * f,
                aoeIncomingDamageMult * f,
                incomingPhysicalDamageMult * f,
                lowHpIncomingDamageMult * f,
                incomingCritDamageReduction * f,
                incomingHealDelta * f,
                outgoingHealBonus * f,
                debuffDurationSelfReduction * f,
                buffPotionDurationBonus * f,
                enemyDebuffDurationBonus * f,
                poisonAcidResist * f,
                crowdVulnerability * f,
                stepSoundReduction * f,
                instantKillChance * f,
                f >= 0.99 ? bloodlustMaxStacks : Math.round((float) (bloodlustMaxStacks * f)),
                hyperarmor,
                parryWeakness,
                elementalResonance,
                supportAura,
                frugalBrewer,
                catalyst,
                duelistTempo,
                duelistFlexStance,
                duelistAbsoluteRhythm,
                battleMageArcaneFlow,
                battleMageCloseCast,
                battleMageResonance,
                invisibilityMastery,
                phantomStrikes
            );
        }

        public StatProfile plus(StatProfile o) {
            return new StatProfile(
                maxHealthMult + o.maxHealthMult,
                attackDamageMult + o.attackDamageMult,
                attackSpeedMult + o.attackSpeedMult,
                armorMult + o.armorMult,
                knockbackRes + o.knockbackRes,
                moveSpeedMult + o.moveSpeedMult,
                maxManaMult + o.maxManaMult,
                spellPowerMult + o.spellPowerMult,
                manaRegenMult + o.manaRegenMult,
                castTimeReduction + o.castTimeReduction,
                spellCooldownReduction + o.spellCooldownReduction,
                spellResist + o.spellResist,
                maxStaminaMult + o.maxStaminaMult,
                staminaRegenMult + o.staminaRegenMult,
                dodgeStaminaCostDelta + o.dodgeStaminaCostDelta,
                guardStaminaCostDelta + o.guardStaminaCostDelta,
                extraCritChance + o.extraCritChance,
                backstabCritChance + o.backstabCritChance,
                toxicBladeBonus + o.toxicBladeBonus,
                aoeIncomingDamageMult + o.aoeIncomingDamageMult,
                incomingPhysicalDamageMult + o.incomingPhysicalDamageMult,
                lowHpIncomingDamageMult + o.lowHpIncomingDamageMult,
                incomingCritDamageReduction + o.incomingCritDamageReduction,
                incomingHealDelta + o.incomingHealDelta,
                outgoingHealBonus + o.outgoingHealBonus,
                debuffDurationSelfReduction + o.debuffDurationSelfReduction,
                buffPotionDurationBonus + o.buffPotionDurationBonus,
                enemyDebuffDurationBonus + o.enemyDebuffDurationBonus,
                poisonAcidResist + o.poisonAcidResist,
                crowdVulnerability + o.crowdVulnerability,
                Math.min(1.0, stepSoundReduction + o.stepSoundReduction),
                instantKillChance + o.instantKillChance,
                Math.max(bloodlustMaxStacks, o.bloodlustMaxStacks),
                hyperarmor || o.hyperarmor,
                parryWeakness || o.parryWeakness,
                elementalResonance || o.elementalResonance,
                supportAura || o.supportAura,
                frugalBrewer || o.frugalBrewer,
                catalyst || o.catalyst,
                duelistTempo || o.duelistTempo,
                duelistFlexStance || o.duelistFlexStance,
                duelistAbsoluteRhythm || o.duelistAbsoluteRhythm,
                battleMageArcaneFlow || o.battleMageArcaneFlow,
                battleMageCloseCast || o.battleMageCloseCast,
                battleMageResonance || o.battleMageResonance,
                invisibilityMastery || o.invisibilityMastery,
                phantomStrikes || o.phantomStrikes
            );
        }
    }

    public static class Builder {
        private double maxHealthMult, attackDamageMult, attackSpeedMult, armorMult, knockbackRes, moveSpeedMult;
        private double maxManaMult, spellPowerMult, manaRegenMult, castTimeReduction, spellCooldownReduction, spellResist;
        private double maxStaminaMult, staminaRegenMult, dodgeStaminaCostDelta, guardStaminaCostDelta;
        private double extraCritChance, backstabCritChance, toxicBladeBonus;
        private double aoeIncomingDamageMult, incomingPhysicalDamageMult, lowHpIncomingDamageMult;
        private double incomingCritDamageReduction, incomingHealDelta, outgoingHealBonus;
        private double debuffDurationSelfReduction, buffPotionDurationBonus, enemyDebuffDurationBonus;
        private double poisonAcidResist, crowdVulnerability, stepSoundReduction, instantKillChance;
        private int bloodlustMaxStacks;
        private boolean hyperarmor, parryWeakness, elementalResonance, supportAura, frugalBrewer, catalyst;
        private boolean duelistTempo, duelistFlexStance, duelistAbsoluteRhythm;
        private boolean battleMageArcaneFlow, battleMageCloseCast, battleMageResonance;
        private boolean invisibilityMastery, phantomStrikes;

        public Builder hp(double v) { maxHealthMult = v; return this; }
        public Builder atkDmg(double v) { attackDamageMult = v; return this; }
        public Builder atkSpd(double v) { attackSpeedMult = v; return this; }
        public Builder armor(double v) { armorMult = v; return this; }
        public Builder kbRes(double v) { knockbackRes = v; return this; }
        public Builder speed(double v) { moveSpeedMult = v; return this; }
        public Builder mana(double v) { maxManaMult = v; return this; }
        public Builder spellPow(double v) { spellPowerMult = v; return this; }
        public Builder manaRegen(double v) { manaRegenMult = v; return this; }
        public Builder castRed(double v) { castTimeReduction = v; return this; }
        public Builder cdr(double v) { spellCooldownReduction = v; return this; }
        public Builder spellRes(double v) { spellResist = v; return this; }
        public Builder stam(double v) { maxStaminaMult = v; return this; }
        public Builder stamRegen(double v) { staminaRegenMult = v; return this; }
        public Builder dodgeCost(double v) { dodgeStaminaCostDelta = v; return this; }
        public Builder guardCost(double v) { guardStaminaCostDelta = v; return this; }
        public Builder crit(double v) { extraCritChance = v; return this; }
        public Builder backstab(double v) { backstabCritChance = v; return this; }
        public Builder toxic(double v) { toxicBladeBonus = v; return this; }
        public Builder aoeIn(double v) { aoeIncomingDamageMult = v; return this; }
        public Builder physIn(double v) { incomingPhysicalDamageMult = v; return this; }
        public Builder lowHpIn(double v) { lowHpIncomingDamageMult = v; return this; }
        public Builder critInRed(double v) { incomingCritDamageReduction = v; return this; }
        public Builder healIn(double v) { incomingHealDelta = v; return this; }
        public Builder healOut(double v) { outgoingHealBonus = v; return this; }
        public Builder debuffSelfRed(double v) { debuffDurationSelfReduction = v; return this; }
        public Builder buffDur(double v) { buffPotionDurationBonus = v; return this; }
        public Builder debuffDur(double v) { enemyDebuffDurationBonus = v; return this; }
        public Builder poisonRes(double v) { poisonAcidResist = v; return this; }
        public Builder crowd(double v) { crowdVulnerability = v; return this; }
        public Builder stepSound(double v) { stepSoundReduction = v; return this; }
        public Builder instantKill(double v) { instantKillChance = v; return this; }
        public Builder bloodlust(int s) { bloodlustMaxStacks = s; return this; }
        public Builder hyperarmor() { hyperarmor = true; return this; }
        public Builder parryWeakness() { parryWeakness = true; return this; }
        public Builder elementalRes() { elementalResonance = true; return this; }
        public Builder supportAura() { supportAura = true; return this; }
        public Builder frugalBrewer() { frugalBrewer = true; return this; }
        public Builder catalyst() { catalyst = true; return this; }
        public Builder duelistTempo() { duelistTempo = true; return this; }
        public Builder flexStance() { duelistFlexStance = true; return this; }
        public Builder absoluteRhythm() { duelistAbsoluteRhythm = true; return this; }
        public Builder arcaneFlow() { battleMageArcaneFlow = true; return this; }
        public Builder closeCast() { battleMageCloseCast = true; return this; }
        public Builder battleMageResonance() { battleMageResonance = true; return this; }
        public Builder invisMastery() { invisibilityMastery = true; return this; }
        public Builder phantomStrikes() { phantomStrikes = true; return this; }

        public StatProfile build() {
            return new StatProfile(
                maxHealthMult, attackDamageMult, attackSpeedMult, armorMult, knockbackRes, moveSpeedMult,
                maxManaMult, spellPowerMult, manaRegenMult, castTimeReduction, spellCooldownReduction, spellResist,
                maxStaminaMult, staminaRegenMult, dodgeStaminaCostDelta, guardStaminaCostDelta,
                extraCritChance, backstabCritChance, toxicBladeBonus,
                aoeIncomingDamageMult, incomingPhysicalDamageMult, lowHpIncomingDamageMult,
                incomingCritDamageReduction, incomingHealDelta, outgoingHealBonus,
                debuffDurationSelfReduction, buffPotionDurationBonus, enemyDebuffDurationBonus,
                poisonAcidResist, crowdVulnerability, stepSoundReduction, instantKillChance, bloodlustMaxStacks,
                hyperarmor, parryWeakness, elementalResonance, supportAura, frugalBrewer, catalyst,
                duelistTempo, duelistFlexStance, duelistAbsoluteRhythm,
                battleMageArcaneFlow, battleMageCloseCast, battleMageResonance,
                invisibilityMastery, phantomStrikes
            );
        }
    }

    public static Builder b() { return new Builder(); }

    public enum BaseClass {
        MAGE("mage", 0xFF4A8FD9, -58, 0, false, EnumSet.noneOf(WeaponMastery.WeaponProfile.class)),
        WARRIOR("warrior", 0xFF8C929E, 58, 0, false, EnumSet.noneOf(WeaponMastery.WeaponProfile.class)),
        DUELIST("duelist", 0xFF9E2B3B, 14, -52, true, EnumSet.of(WeaponMastery.WeaponProfile.LIGHT_BLADE)),
        BATTLE_MAGE("battle_mage", 0xFFC94444, -14, 52, true, EnumSet.of(WeaponMastery.WeaponProfile.LIGHT_BLADE, WeaponMastery.WeaponProfile.STAFF_CATALYST));

        private final String id;
        private final int ringColor;
        private final int layoutX;
        private final int layoutY;
        private final boolean hybridMulticlass;
        private final Set<WeaponMastery.WeaponProfile> profileWeapons;

        BaseClass(String id, int ringColor, int layoutX, int layoutY, boolean hybridMulticlass, Set<WeaponMastery.WeaponProfile> profileWeapons) {
            this.id = id;
            this.ringColor = ringColor;
            this.layoutX = layoutX;
            this.layoutY = layoutY;
            this.hybridMulticlass = hybridMulticlass;
            this.profileWeapons = Set.copyOf(profileWeapons);
        }

        public String id() { return id; }
        public int ringColor() { return ringColor; }
        public int layoutX() { return layoutX; }
        public int layoutY() { return layoutY; }
        public boolean isHybridMulticlass() { return hybridMulticlass; }
        public int maxRank() { return hybridMulticlass ? 6 : 5; }
        public Set<WeaponMastery.WeaponProfile> profileWeapons() { return profileWeapons; }
        public String titleKey() { return "spec.swampwanderer.base." + id; }
        public String descKey() { return "spec.swampwanderer.base." + id + ".desc"; }

        public static BaseClass byId(String id) {
            if (id == null || id.isEmpty()) return null;
            for (BaseClass c : values()) {
                if (c.id.equals(id)) return c;
            }
            return null;
        }
    }

    public enum Subclass {
        ALCHEMIST("alchemist", true, 0xFFB8B2E0, 0xFF4A8FD9, -172, -82,
            EnumSet.of(WeaponMastery.WeaponProfile.DAGGER, WeaponMastery.WeaponProfile.LIGHT_BLADE)),
        HEALER("healer", true, 0xFF43A868, 0xFF4A8FD9, -190, 0,
            EnumSet.of(WeaponMastery.WeaponProfile.STAFF_CATALYST)),
        ELEMENTAL_MAGE("elemental_mage", true, 0xFFD97B34, 0xFF4A8FD9, -172, 82,
            EnumSet.of(WeaponMastery.WeaponProfile.STAFF_CATALYST)),
        ASSASSIN("assassin", false, 0xFF822929, 0xFF8C929E, 172, -82,
            EnumSet.of(WeaponMastery.WeaponProfile.DAGGER)),
        BERSERK("berserk", false, 0xFFC43D3D, 0xFF8C929E, 190, 0,
            EnumSet.of(WeaponMastery.WeaponProfile.HEAVY_WEAPON)),
        TANK("tank", false, 0xFF8C939E, 0xFF8C929E, 172, 82,
            EnumSet.of(WeaponMastery.WeaponProfile.POLEARM_SHIELD));

        private final String id;
        private final boolean mageGroup;
        private final int fillColor;
        private final int borderColor;
        private final int layoutX;
        private final int layoutY;
        private final Set<WeaponMastery.WeaponProfile> profileWeapons;

        Subclass(String id, boolean mageGroup, int fillColor, int borderColor, int layoutX, int layoutY, Set<WeaponMastery.WeaponProfile> profileWeapons) {
            this.id = id;
            this.mageGroup = mageGroup;
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            this.layoutX = layoutX;
            this.layoutY = layoutY;
            this.profileWeapons = Set.copyOf(profileWeapons);
        }

        public String id() { return id; }
        public boolean isMageGroup() { return mageGroup; }
        public int fillColor() { return fillColor; }
        public int borderColor() { return borderColor; }
        public int layoutX() { return layoutX; }
        public int layoutY() { return layoutY; }
        public int maxRank() { return this == ASSASSIN ? 10 : 6; }
        public Set<WeaponMastery.WeaponProfile> profileWeapons() { return profileWeapons; }
        public String titleKey() { return "spec.swampwanderer.sub." + id; }
        public String descKey() { return "spec.swampwanderer.sub." + id + ".desc"; }

        public static Subclass byId(String id) {
            if (id == null || id.isEmpty()) return null;
            for (Subclass s : values()) {
                if (s.id.equals(id)) return s;
            }
            return null;
        }
    }

    public static boolean canUnlockSubclass(int rpgLevel) {
        return rpgLevel >= SUBCLASS_UNLOCK_LEVEL;
    }

    public static boolean isCompatible(BaseClass base, Subclass sub) {
        if (base == null || sub == null) return true;
        return sub.isMageGroup() ? (base != BaseClass.WARRIOR) : (base != BaseClass.MAGE);
    }

    public static StatProfile basePerkDelta(BaseClass base, int rank) {
        if (base == null || rank <= 0 || rank > base.maxRank()) return StatProfile.zero();
        return switch (base) {
            case WARRIOR -> switch (rank) {
                case 1 -> b().stam(0.10).atkDmg(0.06).build();
                case 2 -> b().stam(0.10).stamRegen(0.075).build();
                case 3 -> b().atkDmg(0.06).kbRes(0.10).build();
                case 4 -> b().guardCost(-0.15).stamRegen(0.075).build();
                default -> b().kbRes(0.10).build();
            };
            case MAGE -> switch (rank) {
                case 1 -> b().mana(0.10).manaRegen(0.05).spellPow(0.05).build();
                case 2 -> b().mana(0.10).manaRegen(0.05).cdr(0.05).build();
                case 3 -> b().manaRegen(0.05).spellPow(0.05).spellRes(0.05).build();
                case 4 -> b().mana(0.10).spellPow(0.05).cdr(0.05).castRed(0.05).build();
                default -> b().manaRegen(0.05).spellRes(0.05).castRed(0.05).build();
            };
            case DUELIST -> switch (rank) {
                case 1 -> b().crit(10.0).atkSpd(0.10).build();
                case 2 -> b().duelistTempo().build();
                case 3 -> StatProfile.zero();
                case 4 -> b().crit(5.0).build();
                case 5 -> b().flexStance().build();
                default -> b().absoluteRhythm().build();
            };
            case BATTLE_MAGE -> switch (rank) {
                case 1 -> b().mana(0.15).manaRegen(0.10).spellPow(0.10).atkDmg(0.05).crit(8.0).build();
                case 2 -> b().arcaneFlow().build();
                case 3 -> StatProfile.zero();
                case 4 -> b().closeCast().kbRes(0.10).build();
                case 5 -> b().crit(4.0).build();
                default -> b().battleMageResonance().build();
            };
        };
    }

    public static StatProfile baseBuffsAtRank(BaseClass base, int rank) {
        if (base == null || rank <= 0) return StatProfile.zero();
        int r = Math.min(base.maxRank(), rank);
        StatProfile total = StatProfile.zero();
        for (int i = 1; i <= r; i++) {
            total = total.plus(basePerkDelta(base, i));
        }
        return total;
    }

    public static StatProfile baseDebuffsAtRank(BaseClass base, int rank) {
        if (base == null) return StatProfile.zero();
        return switch (base) {
            case WARRIOR -> b().mana(-0.25).manaRegen(-0.20).spellPow(-0.15).build();
            case MAGE -> b().atkDmg(-0.20).stam(-0.15).guardCost(0.25).build();
            case DUELIST, BATTLE_MAGE -> StatProfile.zero();
        };
    }

    public static StatProfile subclassPerkDelta(Subclass sub, int rank) {
        if (sub == null || rank <= 0 || rank > sub.maxRank()) return StatProfile.zero();
        return switch (sub) {
            case ASSASSIN -> switch (rank) {
                case 1 -> b().hp(0.05).crit(5.0).backstab(20.0).speed(0.05).dodgeCost(-0.30).stepSound(0.50).build();
                case 2 -> b().crit(5.0).speed(0.05).build();
                case 3 -> b().hp(0.05).backstab(10.0).build();
                case 4 -> b().toxic(0.25).build();
                case 5 -> b().hp(0.05).crit(5.0).speed(0.05).build();
                case 6 -> b().crit(5.0).backstab(10.0).toxic(0.10).build();
                case 7 -> b().stepSound(0.50).build();
                case 8 -> b().invisMastery().build();
                case 9 -> b().phantomStrikes().build();
                default -> b().instantKill(0.01).build();
            };
            case BERSERK -> switch (rank) {
                case 1 -> b().hp(0.10).crit(2.5).bloodlust(5).build();
                case 2 -> b().hp(0.05).crit(2.5).build();
                case 3 -> b().bloodlust(8).hyperarmor().build();
                case 4 -> b().hp(0.05).crit(2.5).build();
                case 5 -> b().hp(0.05).crit(2.5).build();
                default -> b().bloodlust(10).crit(2.5).build();
            };
            case TANK -> switch (rank) {
                case 1 -> b().hp(0.15).armor(0.10).kbRes(0.40).build();
                case 2 -> b().hp(0.05).armor(0.05).crit(2.5).build();
                case 3 -> b().guardCost(-0.25).parryWeakness().build();
                case 4 -> b().hp(0.10).spellRes(0.15).crit(2.5).build();
                case 5 -> b().hp(0.10).crit(2.5).build();
                default -> b().armor(0.10).crit(2.5).critInRed(0.25).build();
            };
            case ELEMENTAL_MAGE -> switch (rank) {
                case 1 -> b().spellPow(0.10).crit(5.0).castRed(0.10).build();
                case 2 -> b().spellPow(0.05).crit(5.0).build();
                case 3 -> b().elementalRes().build();
                case 4 -> b().spellPow(0.05).build();
                case 5 -> b().crit(5.0).build();
                default -> b().spellPow(0.05).build();
            };
            case HEALER -> switch (rank) {
                case 1 -> b().healOut(0.15).debuffSelfRed(0.15).build();
                case 2 -> b().healOut(0.05).debuffSelfRed(0.10).build();
                case 3 -> b().supportAura().build();
                case 4 -> b().healOut(0.10).build();
                case 5 -> b().debuffSelfRed(0.10).build();
                default -> b().healOut(0.05).build();
            };
            case ALCHEMIST -> switch (rank) {
                case 1 -> b().buffDur(0.20).debuffDur(0.15).debuffSelfRed(0.15).build();
                case 2 -> b().buffDur(0.10).poisonRes(0.25).build();
                case 3 -> b().frugalBrewer().build();
                case 4 -> b().debuffDur(0.20).build();
                case 5 -> b().buffDur(0.10).debuffSelfRed(0.20).build();
                default -> b().catalyst().build();
            };
        };
    }

    public static StatProfile subclassBuffsAtRank(Subclass sub, int rank) {
        if (sub == null || rank <= 0) return StatProfile.zero();
        int r = Math.min(sub.maxRank(), rank);
        StatProfile total = StatProfile.zero();
        for (int i = 1; i <= r; i++) {
            total = total.plus(subclassPerkDelta(sub, i));
        }
        return total;
    }

    public static StatProfile subclassDebuffs(Subclass sub) {
        if (sub == null) return StatProfile.zero();
        return switch (sub) {
            case ASSASSIN -> b().guardCost(1.00).aoeIn(0.20).build();
            case BERSERK -> b().healIn(-0.15).lowHpIn(0.15).dodgeCost(0.15).build();
            case TANK -> b().speed(-0.10).dodgeCost(0.25).atkDmg(-0.25).spellPow(-0.25).build();
            case ELEMENTAL_MAGE -> b().physIn(0.20).atkDmg(-0.35).build();
            case HEALER -> b().atkDmg(-0.30).spellPow(-0.30).stamRegen(-0.15).build();
            case ALCHEMIST -> b().atkDmg(-0.20).spellPow(-0.20).mana(-0.15).build();
        };
    }

    public static StatProfile computeCombinedProfile(PlayerProgressionData data) {
        BaseClass base = data.getBaseClass();
        Subclass mageSub = data.getActiveMageSubclass();
        Subclass warSub = data.getActiveWarriorSubclass();
        boolean anySub = mageSub != null || warSub != null;
        StatProfile total = StatProfile.zero();

        if (base != null) {
            double retention = anySub ? BASE_INHERITANCE_RATIO : 1.0;
            total = total
                .plus(baseBuffsAtRank(base, data.getBaseClassRank(base)).scaled(retention))
                .plus(baseDebuffsAtRank(base, data.getBaseClassRank(base)));
        }
        double subScale = (base != null && base.isHybridMulticlass()) ? HYBRID_SUBCLASS_RATIO : 1.0;
        if (mageSub != null) {
            total = total
                .plus(subclassBuffsAtRank(mageSub, data.getSubclassRank(mageSub)).scaled(subScale))
                .plus(subclassDebuffs(mageSub));
        }
        if (warSub != null) {
            total = total
                .plus(subclassBuffsAtRank(warSub, data.getSubclassRank(warSub)).scaled(subScale))
                .plus(subclassDebuffs(warSub));
        }
        return total;
    }

    public static double getExtraCritChance(PlayerProgressionData data) {
        return computeCombinedProfile(data).extraCritChance();
    }

    public static float getGuardStaminaCostMultiplier(PlayerProgressionData data) {
        double delta = computeCombinedProfile(data).guardStaminaCostDelta();
        return (float) Math.max(0.20, 1.0 + delta);
    }

    public static float getDodgeStaminaCostMultiplier(PlayerProgressionData data) {
        double delta = computeCombinedProfile(data).dodgeStaminaCostDelta();
        return (float) Math.max(0.20, 1.0 + delta);
    }

    public static void applyAttributes(Player player, PlayerProgressionData data) {
        removeAllModifiers(player);
        if (data.getBaseClass() == null && data.getActiveMageSubclass() == null && data.getActiveWarriorSubclass() == null) return;
        StatProfile total = computeCombinedProfile(data);

        applyMod(player, ResourceLocation.withDefaultNamespace("generic.max_health"), "spec_max_health_mult", total.maxHealthMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_damage"), "spec_attack_damage", total.attackDamageMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_speed"), "spec_attack_speed", total.attackSpeedMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.armor"), "spec_armor_mult", total.armorMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.knockback_resistance"), "spec_knockback_res", total.knockbackRes(), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.movement_speed"), "spec_move_speed", total.moveSpeedMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"), "spec_max_mana_mult", Math.max(-0.95, total.maxManaMult()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"), "spec_spell_power_mult", Math.max(-0.95, total.spellPowerMult()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"), "spec_mana_regen_mult", Math.max(-0.95, total.manaRegenMult()), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction"), "spec_cast_time", total.castTimeReduction(), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction"), "spec_spell_cooldown", total.spellCooldownReduction(), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_resist"), "spec_spell_resist", total.spellResist(), AttributeModifier.Operation.ADD_VALUE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"), "spec_max_stamina_mult", total.maxStaminaMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen"), "spec_stamina_regen_mult", total.staminaRegenMult(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void removeAllModifiers(Player player) {
        List<ResourceLocation> attrs = List.of(
            ResourceLocation.withDefaultNamespace("generic.max_health"),
            ResourceLocation.withDefaultNamespace("generic.attack_damage"),
            ResourceLocation.withDefaultNamespace("generic.attack_speed"),
            ResourceLocation.withDefaultNamespace("generic.armor"),
            ResourceLocation.withDefaultNamespace("generic.knockback_resistance"),
            ResourceLocation.withDefaultNamespace("generic.movement_speed"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_resist"),
            ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"),
            ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen")
        );
        for (ResourceLocation attrId : attrs) {
            BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                AttributeInstance inst = player.getAttribute(holder);
                if (inst != null) {
                    for (ResourceLocation modId : ALL_SPEC_MODIFIER_IDS) {
                        inst.removeModifier(modId);
                    }
                }
            });
        }
    }

    private static void applyMod(Player player, ResourceLocation attrId, String modName, double value, AttributeModifier.Operation op) {
        if (Math.abs(value) < 1.0E-5) return;
        BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst != null) {
                inst.addTransientModifier(new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("swampwanderer", modName), value, op
                ));
            }
        });
    }
}
