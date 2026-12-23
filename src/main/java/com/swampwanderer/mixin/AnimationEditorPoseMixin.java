package com.swampwanderer.mixin;

import com.swampwanderer.client.AnimationEditorRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.client.animation.ClientAnimator;

/**
 * Applies live bone rotation overrides from the Dev Animation Editor (both in editor preview
 * and during real gameplay for any animation with saved keyframes).
 */
@Mixin(value = ClientAnimator.class, remap = false)
public abstract class AnimationEditorPoseMixin extends Animator {
    protected AnimationEditorPoseMixin(yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch<?> entitypatch) {
        super(entitypatch);
    }

    @Inject(method = "getPose(FZ)Lyesman/epicfight/api/animation/Pose;", at = @At("RETURN"), require = 0)
    private void swampwanderer$applyAnimEditorBones(float partialTicks, boolean useLayer, CallbackInfoReturnable<Pose> cir) {
        Pose pose = cir.getReturnValue();
        if (pose != null && this.entitypatch != null) {
            AnimationEditorRuntime.applyBoneOverrides(this.entitypatch, pose);
        }
    }
}
