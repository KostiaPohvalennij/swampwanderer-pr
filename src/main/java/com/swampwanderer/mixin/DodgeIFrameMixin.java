package com.swampwanderer.mixin;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.DodgeIFrameTracker;
import com.swampwanderer.compat.LichKatanaCombat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import yesman.epicfight.api.animation.types.DodgeAnimation;
import yesman.epicfight.api.utils.AttackResult;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Caps Epic Fight's full-duration DodgeAnimation invulnerability to only the first few ticks
 * managed by DodgeIFrameTracker, and denies i-frames on spammed rolls/steps.
 */
@Mixin(value = LivingEntityPatch.class, remap = false)
public abstract class DodgeIFrameMixin {

    @Inject(method = "tryHurt", at = @At("RETURN"), cancellable = true)
    private void swampwanderer$capDodgeAnimationIFrames(
        DamageSource damageSource, float amount, CallbackInfoReturnable<AttackResult> cir
    ) {
        AttackResult res = cir.getReturnValue();
        if (res == null || res.resultType != AttackResult.ResultType.MISSED) {
            return;
        }
        LivingEntityPatch<?> self = (LivingEntityPatch<?>) (Object) this;
        if (!(self.getOriginal() instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.isCreative() || sp.isSpectator() || sp.getAbilities().invulnerable
                || sp.hasEffect(SwampWandererMod.QUEN_SHIELD)
                || LichKatanaCombat.isTimeTravelActive(sp)
                || sp.level().getGameTime() <= sp.getPersistentData().getLong("swampwanderer_lich_step_invuln_until")) {
            return;
        }
        var animAcc = self.getServerAnimator().animationPlayer.getAnimation();
        if (animAcc == null || !(animAcc.get() instanceof DodgeAnimation)) {
            return;
        }
        // Keep full invulnerability for teleport / shadow dodges (Shadow Step, Ender Step)
        var animId = animAcc.registryName();
        if (animId != null) {
            String path = animId.getPath();
            if (path.contains("shadow_step") || path.contains("ender_step") || path.contains("enderstep")) {
                return;
            }
        }
        if (!DodgeIFrameTracker.hasActiveIFrames(sp)) {
            cir.setReturnValue(AttackResult.success(amount));
        }
    }
}
