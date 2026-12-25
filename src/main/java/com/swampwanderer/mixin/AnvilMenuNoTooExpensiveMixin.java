package com.swampwanderer.mixin;

import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Removes the vanilla 40-level "Too Expensive!" cap on Anvil operations.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilMenuNoTooExpensiveMixin {
    @ModifyConstant(method = "createResult", constant = @Constant(intValue = 40, ordinal = 2))
    private int swampwanderer$removeAnvilCostCap(int constant) {
        return Integer.MAX_VALUE;
    }
}
