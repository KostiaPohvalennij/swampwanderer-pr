package com.swampwanderer.mixin;

import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Prevents AnvilScreen from rendering "Too Expensive!" instead of the real level cost.
 */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenNoTooExpensiveMixin {
    @ModifyConstant(method = "renderLabels", constant = @Constant(intValue = 40))
    private int swampwanderer$removeAnvilScreenCostCap(int constant) {
        return Integer.MAX_VALUE;
    }
}
