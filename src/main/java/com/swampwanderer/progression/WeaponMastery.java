package com.swampwanderer.progression;

import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.CapabilityItem.WeaponCategories;
import yesman.epicfight.world.capabilities.item.WeaponCategory;

/**
 * Global Rule 3: Weapon Mastery.
 * Using a specialization's profile weapon grants +10% outgoing damage and +3% crit chance.
 * Using a combat weapon belonging to another class applies -10% damage and +0% crit.
 */
public final class WeaponMastery {
    private WeaponMastery() {}

    public static final float MATCH_DAMAGE_MULT = 1.10f;
    public static final float MISMATCH_DAMAGE_MULT = 0.90f;
    public static final double MATCH_CRIT_BONUS = 3.0;

    public enum WeaponProfile {
        DAGGER,
        LIGHT_BLADE,
        HEAVY_WEAPON,
        POLEARM_SHIELD,
        STAFF_CATALYST,
        RANGED,
        NONE
    }

    public enum MasteryStatus {
        MATCH,
        MISMATCH,
        NEUTRAL
    }

    public record MasteryResult(
        MasteryStatus status,
        WeaponProfile activeProfile,
        float damageMultiplier,
        double bonusCritChance
    ) {
        public static final MasteryResult NEUTRAL = new MasteryResult(MasteryStatus.NEUTRAL, WeaponProfile.NONE, 1.0f, 0.0);
    }

    public static MasteryResult evaluate(
        PlayerProgressionData data,
        ItemStack mainHand,
        ItemStack offHand
    ) {
        SpecializationType.BaseClass base = data.getBaseClass();
        SpecializationType.Subclass mageSub = data.getActiveMageSubclass();
        SpecializationType.Subclass warSub = data.getActiveWarriorSubclass();
        java.util.EnumSet<WeaponProfile> allowed = java.util.EnumSet.noneOf(WeaponProfile.class);
        if (mageSub != null) allowed.addAll(mageSub.profileWeapons());
        if (warSub != null) allowed.addAll(warSub.profileWeapons());
        if (allowed.isEmpty() && base != null && base.isHybridMulticlass()) {
            allowed.addAll(base.profileWeapons());
        }
        if (allowed.isEmpty()) {
            return MasteryResult.NEUTRAL;
        }
        WeaponProfile mainProfile = classify(mainHand);
        WeaponProfile offProfile = classify(offHand);
        if (base == SpecializationType.BaseClass.DUELIST && warSub == null && offHand != null && offHand.getItem() instanceof ShieldItem) {
            return new MasteryResult(MasteryStatus.MISMATCH, WeaponProfile.POLEARM_SHIELD, MISMATCH_DAMAGE_MULT, 0.0);
        }
        if (mainProfile != WeaponProfile.NONE && allowed.contains(mainProfile)) {
            return new MasteryResult(MasteryStatus.MATCH, mainProfile, MATCH_DAMAGE_MULT, MATCH_CRIT_BONUS);
        }
        if (offProfile != WeaponProfile.NONE && allowed.contains(offProfile)) {
            return new MasteryResult(MasteryStatus.MATCH, offProfile, MATCH_DAMAGE_MULT, MATCH_CRIT_BONUS);
        }
        if (mainProfile != WeaponProfile.NONE) {
            return new MasteryResult(MasteryStatus.MISMATCH, mainProfile, MISMATCH_DAMAGE_MULT, 0.0);
        }
        if (offProfile != WeaponProfile.NONE) {
            return new MasteryResult(MasteryStatus.MISMATCH, offProfile, MISMATCH_DAMAGE_MULT, 0.0);
        }
        return MasteryResult.NEUTRAL;
    }

    public static MasteryResult evaluate(
        SpecializationType.BaseClass base,
        SpecializationType.Subclass sub,
        ItemStack mainHand,
        ItemStack offHand
    ) {
        Set<WeaponProfile> allowed = Set.of();
        if (sub != null && (base == null || SpecializationType.isCompatible(base, sub))) {
            allowed = sub.profileWeapons();
        } else if (base != null && base.isHybridMulticlass()) {
            allowed = base.profileWeapons();
        }
        if (allowed.isEmpty()) {
            return MasteryResult.NEUTRAL;
        }

        WeaponProfile mainProfile = classify(mainHand);
        WeaponProfile offProfile = classify(offHand);

        // Duelist forbids shields in offhand
        if (base == SpecializationType.BaseClass.DUELIST && sub == null && offHand != null && offHand.getItem() instanceof ShieldItem) {
            return new MasteryResult(MasteryStatus.MISMATCH, WeaponProfile.POLEARM_SHIELD, MISMATCH_DAMAGE_MULT, 0.0);
        }

        if (mainProfile != WeaponProfile.NONE && allowed.contains(mainProfile)) {
            return new MasteryResult(MasteryStatus.MATCH, mainProfile, MATCH_DAMAGE_MULT, MATCH_CRIT_BONUS);
        }
        if (offProfile != WeaponProfile.NONE && allowed.contains(offProfile)) {
            return new MasteryResult(MasteryStatus.MATCH, offProfile, MATCH_DAMAGE_MULT, MATCH_CRIT_BONUS);
        }
        if (mainProfile != WeaponProfile.NONE) {
            return new MasteryResult(MasteryStatus.MISMATCH, mainProfile, MISMATCH_DAMAGE_MULT, 0.0);
        }
        if (offProfile != WeaponProfile.NONE) {
            return new MasteryResult(MasteryStatus.MISMATCH, offProfile, MISMATCH_DAMAGE_MULT, 0.0);
        }
        return MasteryResult.NEUTRAL;
    }

    public static WeaponProfile classify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return WeaponProfile.NONE;
        }
        Item item = stack.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String ns = id != null ? id.getNamespace().toLowerCase(Locale.ROOT) : "";
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";

        if ("irons_spellbooks".equals(ns)
            && (path.contains("staff") || path.contains("wand") || path.contains("spell_book")
                || path.contains("spellbook") || path.contains("grimoire") || path.contains("codex"))) {
            return WeaponProfile.STAFF_CATALYST;
        }
        if (path.contains("staff") || path.contains("wand") || path.contains("grimoire") || path.contains("spellbook")) {
            return WeaponProfile.STAFF_CATALYST;
        }
        if (path.contains("twin_bog_iron_fangs") || path.contains("dagger") || path.contains("knife")
            || path.contains("claw") || path.contains("sai") || path.contains("kama")
            || item instanceof ThrowablePotionItem) {
            return WeaponProfile.DAGGER;
        }

        try {
            CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(stack);
            if (cap != null) {
                WeaponCategory cat = cap.getWeaponCategory();
                if (cat == WeaponCategories.DAGGER || cat == WeaponCategories.FIST) {
                    return WeaponProfile.DAGGER;
                }
                if (cat == WeaponCategories.SWORD || cat == WeaponCategories.UCHIGATANA) {
                    return WeaponProfile.LIGHT_BLADE;
                }
                if (cat == WeaponCategories.GREATSWORD || cat == WeaponCategories.AXE
                    || cat == WeaponCategories.TACHI || cat == WeaponCategories.LONGSWORD) {
                    return WeaponProfile.HEAVY_WEAPON;
                }
                if (cat == WeaponCategories.SPEAR || cat == WeaponCategories.TRIDENT || cat == WeaponCategories.SHIELD) {
                    return WeaponProfile.POLEARM_SHIELD;
                }
            }
        } catch (Throwable ignored) {
        }

        if (path.contains("greatsword") || path.contains("battleaxe") || path.contains("warhammer")
            || path.contains("hammer") || path.contains("mace") || path.contains("halberd")
            || item instanceof AxeItem || item instanceof MaceItem) {
            return path.contains("halberd") ? WeaponProfile.POLEARM_SHIELD : WeaponProfile.HEAVY_WEAPON;
        }
        if (path.contains("spear") || path.contains("lance") || path.contains("pike")
            || item instanceof TridentItem || item instanceof ShieldItem) {
            return WeaponProfile.POLEARM_SHIELD;
        }
        if (item instanceof BowItem || item instanceof CrossbowItem) {
            return WeaponProfile.RANGED;
        }
        if (item instanceof SwordItem || path.contains("katana") || path.contains("rapier")
            || path.contains("saber") || path.contains("tachi")) {
            return WeaponProfile.LIGHT_BLADE;
        }
        return WeaponProfile.NONE;
    }
}
