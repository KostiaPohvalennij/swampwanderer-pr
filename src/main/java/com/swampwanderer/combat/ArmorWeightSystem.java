package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassAttributeApplier;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;

/**
 * Armor weight classification (light/medium/heavy) and soft Class-Gear Affinity (#34, #14).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ArmorWeightSystem {
    public enum WeightClass {
        LIGHT,
        MEDIUM,
        HEAVY
    }

    public static final TagKey<Item> TAG_LIGHT = TagKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "light_armor")
    );
    public static final TagKey<Item> TAG_MEDIUM = TagKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "medium_armor")
    );
    public static final TagKey<Item> TAG_HEAVY = TagKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "heavy_armor")
    );

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private ArmorWeightSystem() {}

    public static WeightClass classifyPiece(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.is(TAG_HEAVY)) {
            return WeightClass.HEAVY;
        }
        if (stack.is(TAG_MEDIUM)) {
            return WeightClass.MEDIUM;
        }
        if (stack.is(TAG_LIGHT)) {
            return WeightClass.LIGHT;
        }
        if (stack.getItem() instanceof ArmorItem armor) {
            int def = armor.getDefense();
            if (def >= 6) {
                return WeightClass.HEAVY;
            }
            if (def >= 4) {
                return WeightClass.MEDIUM;
            }
            return WeightClass.LIGHT;
        }
        return null;
    }

    public static WeightClass getWeightClass(LivingEntity entity) {
        if (entity == null) {
            return WeightClass.LIGHT;
        }
        int totalScore = 0;
        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            WeightClass wc = classifyPiece(entity.getItemBySlot(slot));
            if (wc != null) {
                totalScore += wc.ordinal();
                count++;
            }
        }
        if (count < 2) {
            return WeightClass.LIGHT;
        }
        double avg = totalScore / (double) count;
        if (avg >= 1.45) {
            return WeightClass.HEAVY;
        }
        if (avg >= 0.65) {
            return WeightClass.MEDIUM;
        }
        return WeightClass.LIGHT;
    }

    public static double getDodgeStaminaMult(LivingEntity entity) {
        CombatCoreConfig cfg = CombatCoreConfig.get();
        return switch (getWeightClass(entity)) {
            case LIGHT -> cfg.lightDodgeStaminaMult;
            case HEAVY -> cfg.heavyDodgeStaminaMult;
            case MEDIUM -> 1.0;
        };
    }

    public static double getBlockStaminaMult(LivingEntity entity) {
        CombatCoreConfig cfg = CombatCoreConfig.get();
        return getWeightClass(entity) == WeightClass.HEAVY ? cfg.heavyBlockStaminaMult : 1.0;
    }

    public static int getExtraDodgeIFrames(LivingEntity entity) {
        CombatCoreConfig cfg = CombatCoreConfig.get();
        return getWeightClass(entity) == WeightClass.LIGHT ? Math.max(0, cfg.lightExtraDodgeIFrames) : 0;
    }

    public static double getPostureStabilityMult(LivingEntity entity) {
        CombatCoreConfig cfg = CombatCoreConfig.get();
        return switch (getWeightClass(entity)) {
            case LIGHT -> cfg.lightPostureStabilityMult;
            case HEAVY -> cfg.heavyPostureStabilityMult;
            case MEDIUM -> 1.0;
        };
    }

    public static Set<WeightClass> getPreferredWeights(PlayerClassData classData) {
        if (classData == null || classData.getCenterClass() == null) {
            return EnumSet.allOf(WeightClass.class);
        }
        ClassType center = classData.getCenterClass();
        if (center.isMulticlass()) {
            return EnumSet.of(WeightClass.LIGHT, WeightClass.MEDIUM);
        }
        SubclassType warSub = classData.getActiveWarriorSubclass();
        if (warSub != null) {
            return switch (warSub) {
                case TANK -> EnumSet.of(WeightClass.HEAVY);
                case BERSERK -> EnumSet.of(WeightClass.MEDIUM, WeightClass.HEAVY);
                case ASSASSIN -> EnumSet.of(WeightClass.LIGHT);
                default -> EnumSet.of(WeightClass.MEDIUM, WeightClass.HEAVY);
            };
        }
        SubclassType mageSub = classData.getActiveMageSubclass();
        if (mageSub != null || center == ClassType.MAGE) {
            return EnumSet.of(WeightClass.LIGHT);
        }
        return EnumSet.of(WeightClass.MEDIUM, WeightClass.HEAVY);
    }

    /**
     * Soft class-gear affinity (#14): wearing armor matching the active class yields 1.0,
     * while off-class armor scales positive class attribute bonuses down toward minClassGearAffinity.
     * Players wearing fewer than 2 armor pieces are treated as neutral (1.0) for early-game fairness.
     */
    public static double computeClassGearAffinity(Player player, PlayerClassData classData) {
        if (player == null || classData == null || classData.getCenterClass() == null) {
            return 1.0;
        }
        int equipped = 0;
        int matching = 0;
        Set<WeightClass> preferred = getPreferredWeights(classData);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            WeightClass wc = classifyPiece(player.getItemBySlot(slot));
            if (wc != null) {
                equipped++;
                if (preferred.contains(wc)) {
                    matching++;
                }
            }
        }
        if (equipped < 2) {
            return 1.0;
        }
        double minAff = Mth.clamp(CombatCoreConfig.get().minClassGearAffinity, 0.25, 1.0);
        double ratio = matching / (double) equipped;
        return minAff + (1.0 - minAff) * ratio;
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSlot().isArmor()) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        if (data.getClassData().getCenterClass() == null) {
            return;
        }
        float prevMax = Math.max(1.0f, player.getMaxHealth());
        float hpRatio = Mth.clamp(player.getHealth() / prevMax, 0.0f, 1.0f);
        ClassAttributeApplier.applyAttributes(player, data.getClassData(), ClassConfigManager.get());
        float newMax = Math.max(1.0f, player.getMaxHealth());
        if (player.isAlive()) {
            player.setHealth(Mth.clamp(hpRatio * newMax, 1.0f, newMax));
        }
    }
}
