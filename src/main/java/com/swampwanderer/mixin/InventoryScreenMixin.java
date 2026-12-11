package com.swampwanderer.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla white InventoryScreen background, duplicate 3D player model,
 * and "Crafting" label so InventoryTabsHandler can render a clean dark FTB layout.
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true)
    private void swampwanderer$cancelVanillaBg(GuiGraphics g, float partialTick, int mouseX, int mouseY, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void swampwanderer$cancelVanillaLabels(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        ci.cancel();
    }
}
