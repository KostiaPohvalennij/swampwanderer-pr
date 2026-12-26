package com.swampwanderer.client;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class InvisibilityRenderHelper {
    private static final ResourceLocation TRUE_INVISIBILITY_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "true_invisibility");
    private static volatile Optional<Holder.Reference<MobEffect>> cachedTrueInvisHolder;

    private InvisibilityRenderHelper() {}

    public static boolean shouldHideEquipment(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        if (player.isInvisible() || player.hasEffect(MobEffects.INVISIBILITY)) {
            return true;
        }
        Optional<Holder.Reference<MobEffect>> holder = cachedTrueInvisHolder;
        if (holder == null) {
            holder = BuiltInRegistries.MOB_EFFECT.getHolder(TRUE_INVISIBILITY_ID);
            cachedTrueInvisHolder = holder;
        }
        return holder.map(player::hasEffect).orElse(false);
    }
}
