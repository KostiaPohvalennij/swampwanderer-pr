package com.swampwanderer.progression;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.ClassWeaponTags;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

/**
 * Data-driven weapon mastery evaluated via Minecraft item tags (ClassWeaponTags).
 * Own weapon: +matchDamageBonus (+10%), +matchCritBonus (+3%).
 * Foreign combat weapon: mismatchDamagePenalty (-10%), +0% crit.
 */
public final class WeaponMastery {
    private WeaponMastery() {}

    public enum MasteryStatus {
        MATCH,
        MISMATCH,
        NEUTRAL
    }

    public record MasteryResult(
        MasteryStatus status,
        float damageMultiplier,
        double bonusCritChance
    ) {
        public static final MasteryResult NEUTRAL = new MasteryResult(MasteryStatus.NEUTRAL, 1.0f, 0.0);
    }

    public static MasteryResult evaluate(
        PlayerProgressionData data,
        ItemStack mainHand,
        ItemStack offHand
    ) {
        if (data == null) {
            return MasteryResult.NEUTRAL;
        }
        return evaluate(data.getClassData(), ClassConfigManager.get(), mainHand, offHand);
    }

    public static MasteryResult evaluate(
        PlayerClassData classData,
        ClassConfig cfg,
        ItemStack mainHand,
        ItemStack offHand
    ) {
        if (classData == null || cfg == null) {
            return MasteryResult.NEUTRAL;
        }
        TagKey<Item> requiredTag = resolveRequiredTag(classData);
        if (requiredTag == null) {
            return MasteryResult.NEUTRAL;
        }

        boolean mainMatch = matches(mainHand, requiredTag);
        boolean offMatch = matches(offHand, requiredTag);
        if (mainMatch || offMatch) {
            return new MasteryResult(
                MasteryStatus.MATCH,
                (float) Math.max(0.1, 1.0 + cfg.weaponMastery.matchDamageBonus),
                cfg.weaponMastery.matchCritBonus
            );
        }

        boolean mainCombat = isCombatWeapon(mainHand);
        if (mainCombat) {
            return new MasteryResult(
                MasteryStatus.MISMATCH,
                (float) Math.max(0.1, 1.0 + cfg.weaponMastery.mismatchDamagePenalty),
                0.0
            );
        }
        return MasteryResult.NEUTRAL;
    }

    public static TagKey<Item> resolveRequiredTag(PlayerClassData classData) {
        ClassType center = classData.getCenterClass();
        if (center == null) {
            return null;
        }
        if (center.isMulticlass()) {
            return ClassWeaponTags.DUELIST_BATTLEMAGE;
        }
        if (center == ClassType.WARRIOR) {
            SubclassType war = classData.getActiveWarriorSubclass();
            if (war == SubclassType.ASSASSIN) return ClassWeaponTags.ASSASSIN;
            if (war == SubclassType.BERSERK) return ClassWeaponTags.BERSERK;
            if (war == SubclassType.TANK) return ClassWeaponTags.TANK;
            return null;
        }
        if (center == ClassType.MAGE) {
            SubclassType mage = classData.getActiveMageSubclass();
            if (mage != null) return ClassWeaponTags.MAGE;
            return null;
        }
        return null;
    }

    public static boolean matches(ItemStack stack, TagKey<Item> tag) {
        return stack != null && !stack.isEmpty() && stack.is(tag);
    }

    public static boolean isCombatWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(ClassWeaponTags.COMBAT_WEAPONS)) {
            return true;
        }
        Item item = stack.getItem();
        if (item instanceof SwordItem
            || item instanceof AxeItem
            || item instanceof TridentItem
            || item instanceof MaceItem
            || item instanceof BowItem
            || item instanceof CrossbowItem) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (id != null && "irons_spellbooks".equals(id.getNamespace())) {
            String path = id.getPath();
            return path.contains("staff") || path.contains("spell_book") || path.contains("spellbook");
        }
        return false;
    }
}
