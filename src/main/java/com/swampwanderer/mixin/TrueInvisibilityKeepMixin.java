package com.swampwanderer.mixin;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.SpecializationType;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents Assassin's unlocked Invisibility Mastery from being stripped when attacking.
 */
@Mixin(targets = "io.redspace.ironsspellbooks.effect.TrueInvisibilityEffect", remap = false)
public abstract class TrueInvisibilityKeepMixin {

    @Inject(method = "onDealDamage", at = @At("HEAD"), cancellable = true)
    private static void swampwanderer$keepInvisibilityOnAttack(LivingIncomingDamageEvent event, CallbackInfo ci) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            if (SpecializationType.hasFullInvisibilityUnlocked(data)) {
                ci.cancel();
            }
        }
    }
}
