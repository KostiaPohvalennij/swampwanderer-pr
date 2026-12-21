package com.swampwanderer.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Prevents any damageable item from breaking/vanishing (Elytra-style minimum 1 durability).
 */
@Mixin(ItemStack.class)
public abstract class ItemStackNoBreakMixin {
    @Shadow
    public abstract int getMaxDamage();

    @Shadow
    public abstract void setDamageValue(int damage);

    @Inject(
        method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"
        ),
        cancellable = true
    )
    private void swampwanderer$preventItemBreak(
        int amount,
        ServerLevel level,
        LivingEntity entity,
        Consumer<Item> onBreak,
        CallbackInfo ci
    ) {
        int maxDamage = this.getMaxDamage();
        if (maxDamage > 1) {
            this.setDamageValue(maxDamage - 1);
            ci.cancel();
        }
    }
}
