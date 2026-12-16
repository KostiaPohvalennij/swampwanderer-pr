package com.swampwanderer.mixin;

import com.swampwanderer.reforge.ReforgeComponent;
import com.swampwanderer.reforge.ReforgeHelper;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders the flipped bottom-up rarity gradient glow behind items in the HUD hotbar.
 */
@Mixin(Gui.class)
public class HotbarSlotGlowMixin {
    @Inject(method = "renderSlot", at = @At("HEAD"))
    private void swampwanderer$renderHotbarRarityGlow(
        GuiGraphics guiGraphics,
        int x,
        int y,
        DeltaTracker deltaTracker,
        Player player,
        ItemStack stack,
        int seed,
        CallbackInfo ci
    ) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(stack);
        if (comp == null) {
            return;
        }
        int rgb = comp.effectiveRarity().color() & 0x00FFFFFF;
        guiGraphics.fillGradient(
            x,
            y + 4,
            x + 16,
            y + 16,
            0x00000000 | rgb,
            0x66000000 | rgb
        );
    }
}
