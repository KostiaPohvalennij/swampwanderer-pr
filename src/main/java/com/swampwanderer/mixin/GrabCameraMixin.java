package com.swampwanderer.mixin;

import com.swampwanderer.client.GrabClientHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cinematic side-profile camera during Grab matching the reference frame:
 * target stands on the left side of the screen, holder stands on the right
 * delivering the high shoulder-level punch.
 */
@Mixin(Camera.class)
public abstract class GrabCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void swampwanderer$sideGrabCamera(
        BlockGetter level,
        Entity focusedEntity,
        boolean thirdPerson,
        boolean inverseView,
        float partialTick,
        CallbackInfo ci
    ) {
        if (!GrabClientHandler.isLocalPlayerHolding()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || focusedEntity != mc.player) {
            return;
        }
        Entity targetEnt = mc.level.getEntity(GrabClientHandler.getLocalTargetId());
        if (!(targetEnt instanceof LivingEntity target)) {
            return;
        }

        com.swampwanderer.combat.GrabConfig cfg = com.swampwanderer.combat.GrabConfig.get();

        // Midpoint between player and grabbed enemy at chest/shoulder height (frame center)
        Vec3 pPos = mc.player.getPosition(partialTick).add(0.0, cfg.midHeight, 0.0);
        Vec3 tPos = target.getPosition(partialTick).add(0.0, Math.min(target.getBbHeight() * 0.72, cfg.midHeight), 0.0);
        Vec3 mid = pPos.add(tPos).scale(0.5);

        // In MC coords: RIGHT = (-cos(yaw), 0, -sin(yaw)) -> sideSign = -1.0f; LEFT = (+cos, 0, +sin) -> sideSign = +1.0f.
        // Place camera on the SAME side as the striking arm so the punch is always right in the foreground.
        boolean strikeRight = GrabClientHandler.isStrikeRightHand(mc.player.getId());
        float sideSign = strikeRight ? -1.0f : 1.0f;
        float yaw = GrabClientHandler.getLockedCameraYaw(mc.player.getYRot());

        // Enforce head/gaze lock every render frame so mouse movement cannot turn the player's head away from the enemy
        double eyeDx = target.getX() - mc.player.getX();
        double eyeDz = target.getZ() - mc.player.getZ();
        double eyeDy = target.getEyeY() - mc.player.getEyeY();
        float facePitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(eyeDy, Math.max(0.1, Math.hypot(eyeDx, eyeDz)))), -40.0f, 40.0f);
        mc.player.setYRot(yaw);
        mc.player.setYHeadRot(yaw);
        mc.player.setYBodyRot(yaw);
        mc.player.setXRot(facePitch);
        mc.player.yRotO = yaw;
        mc.player.yHeadRotO = yaw;
        mc.player.yBodyRotO = yaw;
        mc.player.xRotO = facePitch;

        // Instant per-frame head-turn reaction matching Enemy_Head keyframes from epicfight_player_grab_rig.bbmodel
        // t=0.000..0.458 -> (0,0), t=0.625..0.792 -> (yaw +/-35.83 deg, pitch -6.5 deg), t=1.000 -> (0,0)
        float punchP = GrabClientHandler.getPunchProgress(mc.player.getId(), partialTick);
        float baseTargetYaw = (float) (Math.toDegrees(Math.atan2(mc.player.getZ() - target.getZ(), mc.player.getX() - target.getX())) - 90.0);
        if (punchP >= 0.5f) {
            float snapDir = strikeRight ? 1.0f : -1.0f;
            float snapFactor;
            if (punchP < 0.62f) {
                snapFactor = (punchP - 0.5f) / (0.62f - 0.5f);
            } else if (punchP < 0.78f) {
                snapFactor = 1.0f;
            } else {
                snapFactor = Math.max(0.0f, 1.0f - (punchP - 0.78f) / (1.0f - 0.78f));
            }
            float snapHeadYaw = baseTargetYaw + 35.83f * snapDir * snapFactor;
            float snapHeadPitch = -6.5f * snapFactor;
            target.setYHeadRot(snapHeadYaw);
            target.yHeadRotO = snapHeadYaw;
            target.setXRot(snapHeadPitch);
            target.xRotO = snapHeadPitch;
        } else {
            target.setYHeadRot(baseTargetYaw);
            target.yHeadRotO = baseTargetYaw;
            target.setXRot(0.0f);
            target.xRotO = 0.0f;
        }
        float yawRad = (float) Math.toRadians(yaw);
        double fwdX = -Mth.sin(yawRad);
        double fwdZ = Mth.cos(yawRad);
        double sideX = Mth.cos(yawRad) * sideSign;
        double sideZ = Mth.sin(yawRad) * sideSign;

        double camX = mid.x - fwdX * cfg.backShift + sideX * cfg.sideOffset;
        double camY = mid.y + cfg.camHeightOffset;
        double camZ = mid.z - fwdZ * cfg.backShift + sideZ * cfg.sideOffset;

        Vec3 desiredCam = new Vec3(camX, camY, camZ);
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(
            mid, desiredCam,
            net.minecraft.world.level.ClipContext.Block.VISUAL,
            net.minecraft.world.level.ClipContext.Fluid.NONE,
            mc.player
        ));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            Vec3 toCam = desiredCam.subtract(mid);
            double len = toCam.length();
            if (len > 0.25) {
                double safeDist = Math.max(0.25, hit.getLocation().distanceTo(mid) - 0.18);
                Vec3 clipped = mid.add(toCam.scale(safeDist / len));
                camX = clipped.x;
                camY = clipped.y;
                camZ = clipped.z;
            }
        }

        double dx = mid.x - camX;
        double dy = mid.y - camY;
        double dz = mid.z - camZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float camYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f + cfg.lookYawOffset * sideSign;
        float camPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz)) + cfg.lookPitchOffset;

        this.detached = true;
        this.setPosition(camX, camY, camZ);
        this.setRotation(camYaw, camPitch);
    }
}
