package com.swampwanderer.mixin;

import com.swampwanderer.reforge.ReforgeComponent;
import com.swampwanderer.reforge.ReforgeHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders a subtle vertical top-to-bottom rarity gradient glow behind reforgable gear in container slots.
 */
@Mixin(AbstractContainerScreen.class)
public class ReforgeSlotGlowMixin {
    @Inject(method = "renderSlot", at = @At("HEAD"))
    private void swampwanderer$renderRarityGlow(GuiGraphics guiGraphics, Slot slot, CallbackInfo ci) {
        if (slot == null || !slot.hasItem() || slot.x < -1000 || slot.y < -1000) {
            return;
        }
        ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(slot.getItem());
        if (comp == null) {
            return;
        }
        int rgb = comp.effectiveRarity().color() & 0x00FFFFFF;
        guiGraphics.fillGradient(
            slot.x,
            slot.y + 4,
            slot.x + 16,
            slot.y + 16,
            0x00000000 | rgb,
            0x66000000 | rgb
        );
    }
}
