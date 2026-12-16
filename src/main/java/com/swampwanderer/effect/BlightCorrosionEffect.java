package com.swampwanderer.effect;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Blight Harvest corrosion debuff: reduces target's effective armor by 12% for 4 seconds (non-stacking).
 */
public class BlightCorrosionEffect extends MobEffect {
    public static final ResourceLocation ARMOR_SHRED_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "blight_corrosion_armor_shred");

    public BlightCorrosionEffect() {
        super(MobEffectCategory.HARMFUL, 0x4A7A4A);
        this.addAttributeModifier(
            Attributes.ARMOR,
            ARMOR_SHRED_ID,
            -0.12,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }
}
