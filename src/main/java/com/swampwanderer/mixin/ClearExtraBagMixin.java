package com.swampwanderer.mixin;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Extends Inventory.clearOrCountMatchingItems (/clear, including filtered, limited, and count-only
 * maxCount == 0 forms) to cover progression bonus inventory slots (extraBag) and sync to client.
 * Intentionally does NOT touch clearContent() so player clone/respawn never wipes extraBag.
 */
@Mixin(Inventory.class)
public abstract class ClearExtraBagMixin {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "clearOrCountMatchingItems", at = @At("RETURN"), cancellable = true)
    private void swampwanderer$clearOrCountExtraBag(
        Predicate<ItemStack> predicate,
        int maxCount,
        Container craftSlots,
        CallbackInfoReturnable<Integer> cir
    ) {
        if (!(this.player instanceof ServerPlayer sp)) {
            return;
        }
        int already = cir.getReturnValue();
        if (maxCount > 0 && already >= maxCount) {
            return;
        }
        PlayerProgressionData data = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        boolean dryRun = (maxCount == 0);
        boolean limited = (maxCount > 0);
        int remaining = limited ? (maxCount - already) : Integer.MAX_VALUE;
        int added = 0;
        boolean modified = false;

        for (int i = 0; i < PlayerProgressionData.EXTRA_BAG_SIZE; i++) {
            ItemStack stack = data.getExtraBagStack(i);
            if (stack.isEmpty() || !predicate.test(stack)) {
                continue;
            }
            if (dryRun) {
                added += stack.getCount();
                continue;
            }
            int toRemove = limited ? Math.min(stack.getCount(), remaining) : stack.getCount();
            if (toRemove <= 0) {
                break;
            }
            if (toRemove >= stack.getCount()) {
                data.setExtraBagStack(i, ItemStack.EMPTY);
            } else {
                ItemStack copy = stack.copy();
                copy.shrink(toRemove);
                data.setExtraBagStack(i, copy);
            }
            added += toRemove;
            modified = true;
            if (limited) {
                remaining -= toRemove;
                if (remaining <= 0) {
                    break;
                }
            }
        }

        if (added > 0) {
            cir.setReturnValue(already + added);
        }
        if (modified) {
            ProgressionNetwork.syncTo(sp);
        }
    }
}
