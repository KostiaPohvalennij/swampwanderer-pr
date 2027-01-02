package com.swampwanderer.compat;

import com.swampwanderer.entity.MatyushaEntity;
import net.minecraft.world.InteractionHand;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.model.armature.HumanoidArmature;
import yesman.epicfight.world.capabilities.entitypatch.Factions;
import yesman.epicfight.world.capabilities.entitypatch.HumanoidMobPatch;
import yesman.epicfight.world.entity.ai.goal.AnimatedAttackGoal;
import yesman.epicfight.world.entity.ai.goal.CombatBehaviors;

/**
 * Epic Fight biped-compatible patch for Matyusha using the custom matyusha.json armature.
 * Zero client imports — safe on dedicated server.
 */
public class MatyushaEpicFightPatch extends HumanoidMobPatch<MatyushaEntity> {
    public static final Armatures.ArmatureAccessor<HumanoidArmature> MATYUSHA_ARMATURE =
        Armatures.ArmatureAccessor.create("swampwanderer", "entity/matyusha", HumanoidArmature::new);

    private static final CombatBehaviors.Builder<HumanoidMobPatch<?>> MATYUSHA_BEHAVIORS =
        CombatBehaviors.<HumanoidMobPatch<?>>builder()
            .newBehaviorSeries(
                CombatBehaviors.BehaviorSeries.<HumanoidMobPatch<?>>builder()
                    .weight(100.0F)
                    .cooldown(14)
                    .canBeInterrupted(false)
                    .nextBehavior(CombatBehaviors.Behavior.<HumanoidMobPatch<?>>builder()
                        .animationBehavior(Animations.FIST_AUTO1)
                        .withinEyeHeight()
                        .withinDistance(0.0, 3.0))
                    .nextBehavior(CombatBehaviors.Behavior.<HumanoidMobPatch<?>>builder()
                        .animationBehavior(Animations.FIST_AUTO2)
                        .withinEyeHeight()
                        .withinDistance(0.0, 3.0))
                    .nextBehavior(CombatBehaviors.Behavior.<HumanoidMobPatch<?>>builder()
                        .animationBehavior(Animations.FIST_AUTO3)
                        .withinEyeHeight()
                        .withinDistance(0.0, 3.2))
            );

    public MatyushaEpicFightPatch(MatyushaEntity original) {
        super(original, Factions.NEUTRAL);
    }

    @Override
    public void initAnimator(Animator animator) {
        this.commonAggresiveMobAnimatorInit(animator);
        this.setParentJointOfHand(InteractionHand.MAIN_HAND, this.getArmature().toolR);
        this.setParentJointOfHand(InteractionHand.OFF_HAND, this.getArmature().toolL);
    }

    @Override
    public void setAIAsInfantry(boolean isRanged) {
        this.original.goalSelector.addGoal(0, new AnimatedAttackGoal<>(this, MATYUSHA_BEHAVIORS.build(this)));
    }

    @Override
    public void updateMotion(boolean considerInaction) {
        this.commonAggressiveMobUpdateMotion(considerInaction);
    }
}
