package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightCompat;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionCorePayloads.ActivateQuenPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.GodOfWarDodgePayload;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-side combat input for Lich Katana (revolver stance, Quen guard, backstab, step distance)
 * and God-of-War / Shadow Step / Enderstep dodge routing.
 */
final class LichKatanaClientInput {
    private static long lastDodgeTapMs = 0L;
    private static int lichStepDistance = 3;
    private static boolean wasDodgeDownLich = false;
    private static boolean lastSentShadowStepHold = false;
    private static float lastShadowStepMoveYaw = Float.NaN;
    private static boolean lichRevolverStanceHeld = false;
    private static boolean wasHoldingLichKatana = false;
    private static boolean clientQuenGuardHeld = false;

    private LichKatanaClientInput() {}

    static void resetClientState() {
        lastDodgeTapMs = 0L;
        lichStepDistance = 3;
        wasDodgeDownLich = false;
        lastSentShadowStepHold = false;
        lastShadowStepMoveYaw = Float.NaN;
        lichRevolverStanceHeld = false;
        wasHoldingLichKatana = false;
        clientQuenGuardHeld = false;
    }

    static int lichStepDistance() {
        return lichStepDistance;
    }

    static float getShadowStepMoveYaw(float fallback) {
        return Float.isNaN(lastShadowStepMoveYaw) ? fallback : lastShadowStepMoveYaw;
    }

    static void setShadowStepMoveYaw(float yaw) {
        lastShadowStepMoveYaw = yaw;
    }

    static boolean isLichRevolverStanceHeld() {
        return lichRevolverStanceHeld;
    }

    static float computeRawCameraMoveYaw(Minecraft mc, float fallbackIfNoKeys) {
        int fwdKey = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        int leftKey = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        if (fwdKey == 0 && leftKey == 0) {
            return fallbackIfNoKeys;
        }
        float offset = (float) Math.toDegrees(Math.atan2(-leftKey, fwdKey));
        return Mth.wrapDegrees(getAimYaw(mc) + offset);
    }

    static float getAimYaw(Minecraft mc) {
        if (ShoulderSurfingCompat.isShoulderSurfingActive()) {
            return ShoulderSurfingCompat.getCameraYaw(mc.player.getYRot());
        }
        if (!EpicFightSkillBridge.isLoaded()) {
            return mc.player.getYRot();
        }
        return EfCameraPart.getAimYaw(mc);
    }

    private static float getAimPitch(Minecraft mc) {
        if (ShoulderSurfingCompat.isShoulderSurfingActive()) {
            return ShoulderSurfingCompat.getCameraPitch(mc.player.getXRot());
        }
        if (!EpicFightSkillBridge.isLoaded()) {
            return mc.player.getXRot();
        }
        return EfCameraPart.getAimPitch(mc);
    }

    private static final class EfCameraPart {
        static float getAimYaw(Minecraft mc) {
            var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
            return cam.isTPSMode() ? cam.getCameraYRot() : mc.player.getYRot();
        }

        static float getAimPitch(Minecraft mc) {
            var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
            return cam.isTPSMode() ? cam.getCameraXRot() : mc.player.getXRot();
        }

        static boolean isDodgeDown() {
            return yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.isDown();
        }

        static boolean isGuardDown() {
            return yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown();
        }

        static void drainAttackAndGuardClicks() {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
        }
    }

    private static boolean interruptClientKatanaAttack(Minecraft mc, boolean includeGuardAndAim) {
        if (mc.player == null || !EpicFightSkillBridge.isLoaded()) {
            return false;
        }
        yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
            yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
        if (localPatch == null) {
            return false;
        }
        var animator = localPatch.getClientAnimator();
        List<yesman.epicfight.api.asset.AssetAccessor<? extends yesman.epicfight.api.animation.types.StaticAnimation>> toStop = new ArrayList<>();
        for (var layer : animator.getAllLayers()) {
            var ap = layer.animationPlayer;
            if (ap == null || ap.isEnd()) {
                continue;
            }
            var realAnim = ap.getRealAnimation();
            if (realAnim == null) {
                continue;
            }
            boolean isAttack = realAnim == EpicFightCompat.LICH_KATANA_AUTO1
                || realAnim == EpicFightCompat.LICH_KATANA_AUTO2
                || realAnim == EpicFightCompat.LICH_KATANA_AUTO3
                || realAnim == EpicFightCompat.LICH_KATANA_DASH
                || realAnim == EpicFightCompat.LICH_KATANA_AIRSLASH
                || realAnim.get() instanceof yesman.epicfight.api.animation.types.AttackAnimation;
            boolean isGuardOrAim = includeGuardAndAim && (
                realAnim == EpicFightCompat.LICH_KATANA_GUARD
                || realAnim == EpicFightCompat.LICH_REVOLVER_AIMING
            );
            if (isAttack || isGuardOrAim) {
                toStop.add(realAnim);
            }
        }
        if (toStop.isEmpty()) {
            return false;
        }
        for (var anim : toStop) {
            localPatch.stopPlaying(anim);
        }
        localPatch.updateEntityState();
        return true;
    }

    private static float[] getCrosshairShotAngles(Minecraft mc) {
        float fallbackYaw = getAimYaw(mc);
        float fallbackPitch = getAimPitch(mc);
        if (mc.level == null || mc.player == null) {
            return new float[]{fallbackYaw, fallbackPitch};
        }
        var mainCam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = mainCam.getPosition();
        Vec3 camLook = Vec3.directionFromRotation(fallbackPitch, fallbackYaw).normalize();
        double range = 54.0;
        Vec3 camEnd = camPos.add(camLook.scale(range));

        var blockHit = mc.level.clip(new ClipContext(
            camPos, camEnd,
            ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,
            mc.player
        ));
        Vec3 targetPoint = blockHit.getType() == HitResult.Type.MISS
            ? camEnd
            : blockHit.getLocation();
        double bestDistSq = camPos.distanceToSqr(targetPoint);

        var searchBox = new AABB(camPos, targetPoint).inflate(1.0);
        var entHit = ProjectileUtil.getEntityHitResult(
            mc.player, camPos, targetPoint, searchBox,
            e -> e instanceof LivingEntity && e.isAlive() && e.isPickable(),
            bestDistSq
        );
        if (entHit != null) {
            targetPoint = entHit.getLocation();
        }

        Vec3 eye = mc.player.getEyePosition();
        Vec3 toTarget = targetPoint.subtract(eye);
        double horiz = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
        if (horiz < 1e-4 && Math.abs(toTarget.y) < 1e-4) {
            return new float[]{fallbackYaw, fallbackPitch};
        }
        float yaw = (float) (Mth.atan2(toTarget.z, toTarget.x) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) (-Mth.atan2(toTarget.y, horiz) * (180.0 / Math.PI));
        return new float[]{yaw, pitch};
    }

    static void onMovementInput(MovementInputUpdateEvent event) {
        if (LichShadowVfxRenderer.isBackstabLocked()) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        }
    }

    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.hasEffect(SwampWandererMod.QUEN_SHIELD) && event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (lichRevolverStanceHeld && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !EpicFightSkillBridge.isLoaded()) {
            return;
        }
        if (GrabClientHandler.isLocalPlayerHolding()) {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {}
            while (InventoryTabsHandler.WEAPON_ABILITY_KEY.consumeClick()) {}
            return;
        }
        if (BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {}
            if (BloodsandBastionClientHandler.isLocalPlayerShielding()) {
                while (InventoryTabsHandler.WEAPON_ABILITY_KEY.consumeClick()) {}
            }
            return;
        }
        if (lichRevolverStanceHeld) {
            boolean attackPressed = false;
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {
                attackPressed = true;
            }
            while (mc.options.keyAttack.consumeClick()) {
                attackPressed = true;
            }
            if (attackPressed) {
                float[] angles = getCrosshairShotAngles(mc);
                PacketDistributor.sendToServer(new ProgressionNetwork.RevolverShootPayload(false, angles[0], angles[1]));
            }
            boolean guardPressed = false;
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {
                guardPressed = true;
            }
            while (mc.options.keyUse.consumeClick()) {
                guardPressed = true;
            }
            if (guardPressed) {
                float[] angles = getCrosshairShotAngles(mc);
                PacketDistributor.sendToServer(new ProgressionNetwork.RevolverShootPayload(true, angles[0], angles[1]));
            }
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
        }
        boolean holdingLichKatana = mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem;
        boolean quenActive = mc.player.hasEffect(SwampWandererMod.QUEN_SHIELD);
        if (holdingLichKatana && !lichRevolverStanceHeld && !quenActive
                && (mc.options.keyUse.isDown() || yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown())) {
            if (interruptClientKatanaAttack(mc, false)) {
                if (!clientQuenGuardHeld) {
                    clientQuenGuardHeld = true;
                    PacketDistributor.sendToServer(new ProgressionNetwork.QuenGuardStatePayload(true));
                }
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                    yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                        mc.player,
                        yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                    );
                if (localPatch != null) {
                    var guardSlot = localPatch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
                    if (guardSlot != null && guardSlot.hasSkill()) {
                        guardSlot.sendCastRequest(localPatch, yesman.epicfight.client.events.engine.ControlEngine.getInstance());
                    }
                }
            }
        }
        if (quenActive) {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()
                    || mc.options.keyAttack.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {}
            while (InventoryTabsHandler.WEAPON_ABILITY_KEY.consumeClick()) {}
            return;
        }
        if (holdingLichKatana) {
            boolean blocking = !lichRevolverStanceHeld
                && (mc.options.keyUse.isDown() || yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown());
            while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {
                if (blocking) {
                    PacketDistributor.sendToServer(new ActivateQuenPayload());
                } else {
                    PacketDistributor.sendToServer(new ProgressionNetwork.KatanaBackstabPayload(getAimYaw(mc), getAimPitch(mc)));
                }
            }
        }
        if (!holdingLichKatana && ProgressionClientState.shouldUseEnderstepDodge()) {
            if (IronsSpellbooksCompat.getClientMana() < 20) {
                while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {
                    mc.player.displayClientMessage(
                        Component.literal("Недостатньо мани для Ендерстепу!").withStyle(ChatFormatting.AQUA),
                        true
                    );
                }
            }
            return;
        }
        boolean dodgeDownNow = yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.isDown();
        if (holdingLichKatana) {
            var lp = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            boolean inShadow = false;
            if (lp != null) {
                var act = lp.getClientAnimator().baseLayer.animationPlayer.getAnimation();
                inShadow = act != null && act.registryName() != null && act.registryName().getPath().contains("shadow_step");
            }
            if (inShadow && mc.options.keyShift.isDown()) {
                lastSentShadowStepHold = false;
                var v = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(v.x * 0.2, 0.0, v.z * 0.2);
                CompoundTag cancelArgs = new CompoundTag();
                cancelArgs.putBoolean("cancelShadowStep", true);
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, cancelArgs));
            } else {
                boolean wantHold = inShadow && dodgeDownNow;
                if (wantHold != lastSentShadowStepHold) {
                    lastSentShadowStepHold = wantHold;
                    CompoundTag holdArgs = new CompoundTag();
                    holdArgs.putBoolean("hasShadowStepHold", true);
                    holdArgs.putBoolean("shadowStepHold", wantHold);
                    PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, holdArgs));
                }
            }
        } else if (lastSentShadowStepHold) {
            lastSentShadowStepHold = false;
            CompoundTag holdArgs = new CompoundTag();
            holdArgs.putBoolean("hasShadowStepHold", true);
            holdArgs.putBoolean("shadowStepHold", false);
            PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, holdArgs));
        }
        boolean justPressedDodge = dodgeDownNow && !wasDodgeDownLich;
        wasDodgeDownLich = dodgeDownNow;

        while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {
            if (holdingLichKatana && !justPressedDodge && dodgeDownNow) {
                continue;
            }
            justPressedDodge = false;
            yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
            long now = System.currentTimeMillis();
            if (holdingLichKatana && localPatch != null) {
                var activeAnim = localPatch.getClientAnimator().baseLayer.animationPlayer.getAnimation();
                if (activeAnim != null && activeAnim.registryName() != null
                    && activeAnim.registryName().getPath().contains("shadow_step")) {
                    continue;
                }
            }
            boolean isDoubleTap = (now - lastDodgeTapMs) <= 380L;
            lastDodgeTapMs = isDoubleTap ? 0L : now;
            if (isDoubleTap) {
                SoundManager sm = mc.getSoundManager();
                for (ResourceLocation soundId : EpicFightSkillBridge.getDodgeSoundIds()) {
                    sm.stop(soundId, SoundSource.PLAYERS);
                }
            }
            CompoundTag args = new CompoundTag();
            if (localPatch != null) {
                yesman.epicfight.skill.SkillContainer dodgeSlot = localPatch.getSkill(yesman.epicfight.skill.SkillSlots.DODGE);
                ResourceLocation targetId;
                if (holdingLichKatana) {
                    targetId = isDoubleTap
                        ? ResourceLocation.fromNamespaceAndPath("wom", "shadow_step")
                        : ResourceLocation.fromNamespaceAndPath("epicfight", "step");
                } else if (isDoubleTap) {
                    ResourceLocation preciseRollId = ResourceLocation.fromNamespaceAndPath("wom", "precise_roll");
                    ActiveRule preciseRule = ProgressionClientState.getConfig().getActiveRule(preciseRollId);
                    yesman.epicfight.skill.Skill preciseSkill =
                        yesman.epicfight.registry.EpicFightRegistries.SKILL.get(preciseRollId);
                    boolean preciseEnabled = preciseSkill != null
                        && preciseRule.mode() != SkillAvailability.DISABLED
                        && (preciseRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                            || preciseRule.mode() == SkillAvailability.STARTER_LEARNED
                            || ProgressionClientState.getActiveRank(preciseRollId) > 0
                            || ProgressionClientState.getData().getLearnedMirror().contains(preciseRollId)
                            || localPatch.getPlayerSkills().hasLearned(preciseSkill));
                    targetId = preciseEnabled
                        ? preciseRollId
                        : ResourceLocation.fromNamespaceAndPath("epicfight", "roll");
                } else {
                    targetId = ResourceLocation.fromNamespaceAndPath("epicfight", "step");
                }
                yesman.epicfight.skill.Skill gatherSkill = yesman.epicfight.registry.EpicFightRegistries.SKILL.get(targetId);
                if (gatherSkill == null && dodgeSlot != null && dodgeSlot.hasSkill()) {
                    gatherSkill = dodgeSlot.getSkill();
                }
                if (holdingLichKatana && isDoubleTap) {
                    int fwdKey = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
                    int leftKey = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
                    float camYaw = getAimYaw(mc);
                    float moveYaw = computeRawCameraMoveYaw(mc, camYaw);
                    lastShadowStepMoveYaw = moveYaw;
                    boolean goBackwardAnim = (fwdKey < 0 && leftKey == 0);
                    float modelYaw = goBackwardAnim ? Mth.wrapDegrees(moveYaw + 180.0f) : moveYaw;
                    args.putInt("direction", goBackwardAnim ? 1 : 0);
                    args.putFloat("yRot", modelYaw);
                    args.putFloat("faceYaw", modelYaw);
                    args.putFloat("moveYaw", moveYaw);
                } else if (dodgeSlot != null && gatherSkill != null) {
                    gatherSkill.gatherArguments(
                        dodgeSlot,
                        yesman.epicfight.client.events.engine.ControlEngine.getInstance(),
                        args
                    );
                    if (ShoulderSurfingCompat.isShoulderSurfingActive()
                            && args.contains("yRot", Tag.TAG_ANY_NUMERIC)) {
                        float efForward = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance().getForwardYRot();
                        float ssForward = ShoulderSurfingCompat.getCameraYaw(efForward);
                        float adjusted = Mth.wrapDegrees(args.getFloat("yRot") + (ssForward - efForward));
                        args.putFloat("yRot", adjusted);
                    }
                    if (ResourceLocation.fromNamespaceAndPath("wom", "precise_roll").equals(targetId)
                            && (args.getInt("direction") == 2 || args.getInt("direction") == 3)) {
                        args.putFloat("yRot", getAimYaw(mc));
                    }
                }
            }
            if (holdingLichKatana && !isDoubleTap) {
                args.putInt("stepDist", lichStepDistance);
                args.putFloat("faceYaw", getAimYaw(mc));
            }
            PacketDistributor.sendToServer(new GodOfWarDodgePayload(isDoubleTap, args));
        }
    }

    static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (!(mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem)) {
            return;
        }
        if (!EpicFightSkillBridge.isLoaded() || !EfCameraPart.isDodgeDown()) {
            return;
        }
        double dy = event.getScrollDeltaY();
        if (dy == 0.0) {
            return;
        }
        int next = Mth.clamp(lichStepDistance + (dy > 0 ? 1 : -1), 1, 4);
        if (next != lichStepDistance) {
            lichStepDistance = next;
        }
        mc.player.displayClientMessage(
            Component.literal("Ривок: " + lichStepDistance + " бл.").withStyle(ChatFormatting.DARK_PURPLE),
            true
        );
        event.setCanceled(true);
    }

    static void tickLichStanceAndGuard(Minecraft mc) {
        boolean holdingLich = mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem;
        if (!holdingLich && wasHoldingLichKatana) {
            if (LichShadowVfxRenderer.isBackstabLocked()) {
                LichShadowVfxRenderer.setBackstabState(0, 60, false);
            }
            interruptClientKatanaAttack(mc, true);
        }
        wasHoldingLichKatana = holdingLich;
        boolean holdingBlock = mc.screen == null
            && holdingLich
            && !lichRevolverStanceHeld
            && (mc.options.keyUse.isDown() || (EpicFightSkillBridge.isLoaded() && EfCameraPart.isGuardDown()));
        if (holdingBlock != clientQuenGuardHeld) {
            clientQuenGuardHeld = holdingBlock;
            PacketDistributor.sendToServer(new ProgressionNetwork.QuenGuardStatePayload(holdingBlock));
        }
        boolean shouldHoldRevolver = mc.screen == null
            && holdingLich
            && InventoryTabsHandler.WEAPON_ABILITY_KEY.isDown()
            && !holdingBlock
            && !mc.player.hasEffect(SwampWandererMod.QUEN_SHIELD);
        if (shouldHoldRevolver != lichRevolverStanceHeld) {
            lichRevolverStanceHeld = shouldHoldRevolver;
            if (shouldHoldRevolver) {
                interruptClientKatanaAttack(mc, false);
                if (EpicFightSkillBridge.isLoaded()) {
                    EfCameraPart.drainAttackAndGuardClicks();
                }
                while (mc.options.keyAttack.consumeClick()) {}
                while (mc.options.keyUse.consumeClick()) {}
            }
            PacketDistributor.sendToServer(new ProgressionNetwork.RevolverStancePayload(shouldHoldRevolver));
        }
        if (lichRevolverStanceHeld && EpicFightSkillBridge.isLoaded()) {
            ShoulderSurfingCompat.lockToCrosshair();
            var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
            if (!ShoulderSurfingCompat.isShoulderSurfingActive() && cam.isTPSMode()) {
                cam.setCouplingState(true);
                cam.alignPlayerLookToCameraRotation(true, false, false);
            }
            float aimYaw = getAimYaw(mc);
            float aimPitch = getAimPitch(mc);
            float bodyYaw = aimYaw + 45.0f;
            mc.player.setXRot(aimPitch);
            mc.player.setYHeadRot(aimYaw);
            mc.player.setYBodyRot(bodyYaw);
            yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
            if (localPatch != null) {
                localPatch.setModelYRot(bodyYaw, true);
            }
        }
    }
}
