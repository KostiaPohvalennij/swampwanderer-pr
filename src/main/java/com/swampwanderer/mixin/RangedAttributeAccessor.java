package com.swampwanderer.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Allows uncapping vanilla Attributes.ARMOR and Attributes.ARMOR_TOUGHNESS during FMLLoadCompleteEvent.
 */
@Mixin(RangedAttribute.class)
public interface RangedAttributeAccessor {
    @Mutable
    @Accessor("maxValue")
    void swampwanderer$setMaxValue(double maxValue);
}
