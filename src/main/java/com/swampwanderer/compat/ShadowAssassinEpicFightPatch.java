package com.swampwanderer.compat;

import com.swampwanderer.entity.ShadowAssassinEntity;
import net.minecraft.world.level.Level;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.Factions;
import yesman.epicfight.world.capabilities.entitypatch.HumanoidMobPatch;

/**
 * Epic Fight biped dual-dagger patch for the Shadow Assassin miniboss.
 * HumanoidMobPatch.setWeaponMotions() already maps DAGGER -> HUMANOID_TWOHAND_DAGGER (ImmutableMap).
 * Zero client imports — safe on dedicated server.
 */
public class ShadowAssassinEpicFightPatch extends HumanoidMobPatch<ShadowAssassinEntity> {
    public ShadowAssassinEpicFightPatch(ShadowAssassinEntity original) {
        super(original, Factions.NEUTRAL);
    }

    @Override
    public void onJoinWorld(ShadowAssassinEntity entity, Level level, boolean worldgen) {
        if (!level.isClientSide) {
            entity.ensureShadowGearEquipped();
        }
        super.onJoinWorld(entity, level, worldgen);
    }

    @Override
    public void initAnimator(Animator animator) {
        this.commonAggresiveMobAnimatorInit(animator);
        animator.addLivingAnimation(LivingMotions.IDLE, Animations.BIPED_HOLD_DUAL_WEAPON);
        animator.addLivingAnimation(LivingMotions.RUN, Animations.BIPED_RUN_DUAL);
        animator.addLivingAnimation(LivingMotions.CHASE, Animations.BIPED_RUN_DUAL);
        this.setParentJointOfHand(net.minecraft.world.InteractionHand.MAIN_HAND, this.getArmature().toolR);
        this.setParentJointOfHand(net.minecraft.world.InteractionHand.OFF_HAND, this.getArmature().toolL);
    }

    @Override
    public void updateMotion(boolean considerInaction) {
        this.commonAggressiveMobUpdateMotion(considerInaction);
    }

    public static void playSkillAnimation(ShadowAssassinEntity mob, int kind) {
        if (mob == null) {
            return;
        }
        ShadowAssassinEpicFightPatch patch =
            EpicFightCapabilities.getEntityPatch(mob, ShadowAssassinEpicFightPatch.class);
        if (patch == null) {
            return;
        }
        AnimationManager.AnimationAccessor<? extends StaticAnimation> anim = switch (kind) {
            case 0 -> Animations.DAGGER_DUAL_DASH;
            case 1 -> Animations.DAGGER_DUAL_AUTO3;
            default -> null;
        };
        if (anim != null) {
            patch.playAnimationSynchronized(anim, 0.0f);
        }
    }
}
