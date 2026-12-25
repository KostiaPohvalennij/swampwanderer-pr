package com.swampwanderer.classes;

import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.ProgressionConfigManager;
import com.swampwanderer.progression.ProgressionNetwork;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;

/**
 * Deterministic server-side application of class attribute modifiers and
 * anti-abuse class switching (preserves exact HP%/Mana%, strips temp effects/shields, never resets cooldowns).
 */
public final class ClassAttributeApplier {
    private static final String MOD_PREFIX = "class_";

    private static final List<ResourceLocation> ALL_CLASS_MODIFIER_IDS = List.of(
        id("class_max_health_mult"),
        id("class_stamina_mult"),
        id("class_stamina_regen_mult"),
        id("class_melee_damage_mult"),
        id("class_attack_speed_mult"),
        id("class_armor_mult"),
        id("class_armor_negation"),
        id("class_impact_mult"),
        id("class_offhand_impact_mult"),
        id("class_stun_armor_mult"),
        id("class_knockback_res"),
        id("class_move_speed_mult"),
        id("class_max_mana_mult"),
        id("class_mana_regen_mult"),
        id("class_spell_power_mult"),
        id("class_elemental_spell_power_mult"),
        id("class_fire_spell_power_mult"),
        id("class_ice_spell_power_mult"),
        id("class_lightning_spell_power_mult"),
        id("class_nature_spell_power_mult"),
        id("class_cooldown_reduction"),
        id("class_cast_time_reduction"),
        id("class_shield_absorption"),
        id("class_rage_atk_spd"),
        id("class_duelist_rhythm_spd"),
        id("class_bm_resonance_sp"),
        // Legacy SpecializationType modifier IDs cleaned on every reapply
        id("spec_max_health_mult"),
        id("spec_attack_damage"),
        id("spec_attack_speed"),
        id("spec_armor_mult"),
        id("spec_knockback_res"),
        id("spec_move_speed"),
        id("spec_max_mana_mult"),
        id("spec_spell_power_mult"),
        id("spec_mana_regen_mult"),
        id("spec_cast_time"),
        id("spec_spell_cooldown"),
        id("spec_spell_resist"),
        id("spec_max_stamina_mult"),
        id("spec_stamina_regen_mult"),
        id("spec_bloodlust_dmg"),
        id("spec_bloodlust_spd")
    );

    private static final List<ResourceLocation> TARGET_ATTRIBUTES = List.of(
        ResourceLocation.withDefaultNamespace("generic.max_health"),
        ResourceLocation.withDefaultNamespace("generic.attack_damage"),
        ResourceLocation.withDefaultNamespace("generic.attack_speed"),
        ResourceLocation.withDefaultNamespace("generic.armor"),
        ResourceLocation.withDefaultNamespace("generic.knockback_resistance"),
        ResourceLocation.withDefaultNamespace("generic.movement_speed"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "armor_negation"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "stun_armor"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "impact"),
        ResourceLocation.fromNamespaceAndPath("epicfight", "offhand_impact"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_resist"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "fire_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "ice_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "lightning_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "nature_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "ender_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "holy_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "blood_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "evocation_spell_power"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "eldritch_spell_power")
    );

    private ClassAttributeApplier() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("swampwanderer", path);
    }

    private static double scalePos(double val, double aff) {
        return val > 0.0 ? val * aff : val;
    }

    public static void applyAttributes(Player player, PlayerClassData classData, ClassConfig cfg) {
        removeAllModifiers(player);
        if (player == null || classData == null || cfg == null || classData.getCenterClass() == null) {
            return;
        }
        ClassStatCalculator.ComputedClassStats s = ClassStatCalculator.compute(classData, cfg);
        double aff = com.swampwanderer.combat.ArmorWeightSystem.computeClassGearAffinity(player, classData);

        applyMod(player, ResourceLocation.withDefaultNamespace("generic.max_health"),
            "max_health_mult", Math.max(-0.90, scalePos(s.maxHealthMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        double effectiveMeleeMult = scalePos(s.meleeDamageMult(), aff) + (s.outgoingOffensiveDamageMult() - 1.0);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_damage"),
            "melee_damage_mult", Math.max(-0.90, effectiveMeleeMult), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_speed"),
            "attack_speed_mult", Math.max(-0.70, scalePos(s.attackSpeedMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.armor"),
            "armor_mult", Math.max(-0.90, scalePos(s.armorMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.knockback_resistance"),
            "knockback_res", scalePos(s.knockbackResist(), aff), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.movement_speed"),
            "move_speed_mult", Math.max(-0.70, scalePos(s.moveSpeedMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"),
            "stamina_mult", Math.max(-0.90, scalePos(s.staminaMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen"),
            "stamina_regen_mult", Math.max(-0.90, scalePos(s.staminaRegenMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "armor_negation"),
            "armor_negation", scalePos(s.armorNegation(), aff), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "stun_armor"),
            "stun_armor_mult", Math.max(-0.90, scalePos(s.stunArmorMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "impact"),
            "impact_mult", scalePos(s.impactMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("epicfight", "offhand_impact"),
            "offhand_impact_mult", scalePos(s.impactMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"),
            "max_mana_mult", Math.max(-0.90, scalePos(s.maxManaMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"),
            "mana_regen_mult", Math.max(-0.90, scalePos(s.manaRegenMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"),
            "spell_power_mult", Math.max(-0.90, scalePos(s.spellPowerMult(), aff)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction"),
            "cooldown_reduction", scalePos(s.cooldownReduction(), aff), AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction"),
            "cast_time_reduction", scalePos(s.castTimeReduction(), aff), AttributeModifier.Operation.ADD_VALUE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "fire_spell_power"),
            "fire_spell_power_mult", scalePos(s.fireSpellPowerMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "ice_spell_power"),
            "ice_spell_power_mult", scalePos(s.iceSpellPowerMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "lightning_spell_power"),
            "lightning_spell_power_mult", scalePos(s.lightningSpellPowerMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "nature_spell_power"),
            "nature_spell_power_mult", scalePos(s.natureSpellPowerMult(), aff), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        if (s.dynamicAttributeMods() != null && !s.dynamicAttributeMods().isEmpty()) {
            for (java.util.Map.Entry<ResourceLocation, Double> entry : s.dynamicAttributeMods().entrySet()) {
                ResourceLocation attrId = entry.getKey();
                double val = entry.getValue();
                if (attrId == null || Math.abs(val) < 1.0E-5) {
                    continue;
                }
                String safeSuffix = "dyn_" + attrId.getNamespace().replaceAll("[^a-z0-9_]", "_")
                    + "_" + attrId.getPath().replaceAll("[^a-z0-9_]", "_");
                applyMod(player, attrId, safeSuffix, val, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            }
        }
    }

    public static void removeAllModifiers(Player player) {
        if (player == null) {
            return;
        }
        for (ResourceLocation attrId : TARGET_ATTRIBUTES) {
            BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                AttributeInstance inst = player.getAttribute(holder);
                if (inst != null) {
                    for (ResourceLocation modId : ALL_CLASS_MODIFIER_IDS) {
                        inst.removeModifier(modId);
                    }
                }
            });
        }
        // Clean any data-driven dynamic attribute modifiers added via classTraits ("attr:<ns>:<path>")
        BuiltInRegistries.ATTRIBUTE.holders().forEach(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst == null) {
                return;
            }
            java.util.List<ResourceLocation> toRemove = null;
            for (AttributeModifier mod : inst.getModifiers()) {
                ResourceLocation mid = mod.id();
                if (mid != null && "swampwanderer".equals(mid.getNamespace()) && mid.getPath().startsWith("class_dyn_")) {
                    if (toRemove == null) {
                        toRemove = new java.util.ArrayList<>();
                    }
                    toRemove.add(mid);
                }
            }
            if (toRemove != null) {
                for (ResourceLocation mid : toRemove) {
                    inst.removeModifier(mid);
                }
            }
        });
    }

    private static void applyMod(
        Player player,
        ResourceLocation attrId,
        String suffix,
        double value,
        AttributeModifier.Operation op
    ) {
        if (Math.abs(value) < 1.0E-5) {
            return;
        }
        BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst != null) {
                inst.addTransientModifier(new AttributeModifier(id(MOD_PREFIX + suffix), value, op));
            }
        });
    }

    /**
     * Mandatory anti-abuse class switch wrapper:
     * 1. Snapshots exact HP% and Mana%.
     * 2. Clears all temporary class effects, auras, and shields (never touches skillCooldownEndTicks!).
     * 3. Runs slotMutation.
     * 4. Reapplies all progression & class attributes cleanly.
     * 5. Restores exact HP% and Mana% so switching never heals or restores mana.
     * 6. Enforces Invisibility cap (removes true_invisibility if Lv 35 Assassin perk is no longer active).
     * 7. Syncs to client.
     */
    public static void switchClassWithAntiAbuse(ServerPlayer player, Runnable slotMutation) {
        if (player == null || slotMutation == null) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        PlayerClassData classData = data.getClassData();

        double oldMaxHp = Math.max(1.0, player.getMaxHealth());
        double hpRatio = Math.min(1.0, Math.max(0.0, player.getHealth() / oldMaxHp));

        double oldMaxMana = IronsSpellbooksCompat.getMaxMana(player);
        double manaRatio = oldMaxMana > 0.0
            ? Math.min(1.0, Math.max(0.0, IronsSpellbooksCompat.getMana(player) / oldMaxMana))
            : 0.0;

        // Strip tracked temporary class effects / auras / shields / runtime active states (keeps cooldowns intact)
        ClassActiveSkillsHandler.clearActiveRuntimeStates(player);
        Set<ResourceLocation> tempEffects = classData.drainTempEffects();
        for (ResourceLocation effId : tempEffects) {
            BuiltInRegistries.MOB_EFFECT.getHolder(effId).ifPresent(player::removeEffect);
        }
        BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.withDefaultNamespace("generic.max_absorption"))
            .ifPresent(holder -> {
                AttributeInstance inst = player.getAttribute(holder);
                if (inst != null) {
                    inst.removeModifier(id("class_shield_absorption"));
                }
            });

        // Apply requested slot change
        slotMutation.run();

        // Recompute attributes cleanly (no duplicates, no leaks)
        ProgressionConfigManager.applyToPlayer(player);

        // Restore exact HP percentage (never heal!)
        if (player.isAlive()) {
            float newMaxHp = Math.max(1.0f, player.getMaxHealth());
            float targetHp = (float) Math.max(0.5, Math.min(newMaxHp, hpRatio * newMaxHp));
            player.setHealth(targetHp);
        }

        // Restore exact Mana percentage (never restore mana!)
        float newMaxMana = Math.max(0.0f, IronsSpellbooksCompat.getMaxMana(player));
        float targetMana = (float) Math.max(0.0, Math.min(newMaxMana, manaRatio * newMaxMana));
        IronsSpellbooksCompat.setMana(player, targetMana);

        // Strip active True Invisibility if player lost the active Assassin Lv 35 perk
        if (!classData.hasActiveAssassinInvisibilityPerk()) {
            BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "true_invisibility"))
                .ifPresent(player::removeEffect);
        }

        ProgressionNetwork.syncTo(player);
    }
}
