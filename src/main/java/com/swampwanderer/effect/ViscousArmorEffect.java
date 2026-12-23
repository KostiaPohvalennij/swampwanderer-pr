package com.swampwanderer.effect;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Viscous Armor (В'язка Броня) active shield for Bloodsand Bastion (Тризубець Славути).
 * Renders as a blue recolored Quen spherical slime barrier around the player,
 * grants 60% damage reduction, full knockback immunity, and slows melee attackers.
 */
public class ViscousArmorEffect extends MobEffect {
    private static final ResourceLocation KB_IMMUNE_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "viscous_armor_kb_immune");

    public ViscousArmorEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x2EA8FF);
        this.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, KB_IMMUNE_ID, 1.0, AttributeModifier.Operation.ADD_VALUE);
    }
}
