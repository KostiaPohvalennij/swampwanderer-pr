package com.swampwanderer.mixin;

import com.swampwanderer.client.GrabClientHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * High-impact Epic Fight-style grab & punch animation with smooth partialTick interpolation:
 * - Holding arm stays extended straight forward pinning the enemy.
 * - Full torso coil + high shoulder-level windup -> explosive snap haymaker to the head
 *   -> short impact hold (weight/hitstop feel) -> smooth recovery.
 * - Mirrored cleanly depending on grab side (Doom glory-kill style).
 */
@Mixin(HumanoidModel.class)
public abstract class GrabArmPoseMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightArm;

    private static float easeOutCubic(float t) {
        float u = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - u * u * u;
    }

    private static float easeInOutCubic(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        return t < 0.5f ? 4.0f * t * t * t : 1.0f - (float) Math.pow(-2.0f * t + 2.0f, 3) * 0.5f;
    }

    @Inject(
        method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
        at = @At("TAIL")
    )
    private void swampwanderer$grabAndPunchPose(
        T entity,
        float limbSwing,
        float limbSwingAmount,
        float ageInTicks,
        float netHeadYaw,
        float headPitch,
        CallbackInfo ci
    ) {
        if (entity == null || !GrabClientHandler.isEntityHoldingTarget(entity.getId())) {
            return;
        }

        // Suppress vanilla swing animation completely so it never fights the custom pose
        entity.swingTime = 0;

        boolean strikeRight = GrabClientHandler.isStrikeRightHand(entity.getId());
        ModelPart holdArm = strikeRight ? this.leftArm : this.rightArm;
        ModelPart strikeArm = strikeRight ? this.rightArm : this.leftArm;
        float mirror = strikeRight ? 1.0f : -1.0f;

        com.swampwanderer.combat.GrabConfig cfg = com.swampwanderer.combat.GrabConfig.get();

        // Holding arm locked straight forward pinning the enemy
        holdArm.xRot = cfg.holdArmX;
        holdArm.yRot = cfg.holdArmY * mirror;
        holdArm.zRot = 0.0f;

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float p = GrabClientHandler.getPunchProgress(entity.getId(), partialTick);
        if (p < 0.0f) {
            // Ready coiled stance: striking arm cocked back and raised near shoulder
            strikeArm.xRot = -1.10f;
            strikeArm.yRot = -0.25f * mirror;
            strikeArm.zRot = 0.16f * mirror;
            this.body.yRot = -0.10f * mirror;
            this.body.xRot = 0.05f;
            return;
        }

        float armX, armY, armZ, bodyY, bodyX;
        if (p < 0.34f) {
            // Phase 1: Pull fist straight back & high behind shoulder while coiling torso far back (NO sideways slap)
            float t = easeOutCubic(p / 0.34f);
            armX = Mth.lerp(t, -1.10f, cfg.windupArmX);
            armY = Mth.lerp(t, -0.12f, cfg.windupArmY) * mirror;
            armZ = Mth.lerp(t, 0.05f, 0.08f) * mirror;
            bodyY = 0.0f;
            bodyX = 0.0f;
        } else if (p < 0.44f) {
            // Phase 2: Brief coiled hold at peak windup so the heavy punch reads clearly
            armX = cfg.windupArmX;
            armY = cfg.windupArmY * mirror;
            armZ = 0.08f * mirror;
            bodyY = 0.0f;
            bodyX = 0.0f;
        } else if (p < 0.54f) {
            // Phase 3: Explosive straight piston punch driven by full shoulder/torso whip
            float t = easeOutCubic((p - 0.44f) / 0.10f);
            armX = Mth.lerp(t, cfg.windupArmX, cfg.strikeArmX);
            armY = Mth.lerp(t, cfg.windupArmY, cfg.strikeArmY) * mirror;
            armZ = Mth.lerp(t, 0.08f, 0.0f) * mirror;
            bodyY = 0.0f;
            bodyX = 0.0f;
        } else if (p < 0.70f) {
            // Phase 4: Impact hold (weight/hitstop buried into the enemy's head)
            armX = cfg.strikeArmX;
            armY = cfg.strikeArmY * mirror;
            armZ = 0.0f;
            bodyY = 0.0f;
            bodyX = 0.0f;
        } else {
            // Phase 5: Smooth recovery back to ready coiled stance
            float t = easeInOutCubic((p - 0.70f) / 0.30f);
            armX = Mth.lerp(t, cfg.strikeArmX, -1.10f);
            armY = Mth.lerp(t, cfg.strikeArmY, -0.12f) * mirror;
            armZ = Mth.lerp(t, 0.0f, 0.05f) * mirror;
            bodyY = 0.0f;
            bodyX = 0.0f;
        }

        strikeArm.xRot = armX;
        strikeArm.yRot = armY;
        strikeArm.zRot = armZ;
    }
}
