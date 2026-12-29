package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.BloodsandBastionCombat;
import com.swampwanderer.item.BloodsandBastionItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side input & HUD handler for Bloodsand Bastion (Тризубець Славути):
 * - Plain RMB stays 100% untouched for Epic Fight block/guard.
 * - Hold Shift + RMB: keeps blue Viscous Armor shield active while physically held (plants trident in ground).
 * - Side mouse button 4 (WEAPON_ABILITY_KEY): hold to aim (BIPED_JAVELIN_AIM), release to throw (BIPED_JAVELIN_THROW);
 *   quick tap plays the fast throw animation and launches ONLY after windup completes.
 * - Renders a compact blue shield status indicator next to the hotbar.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class BloodsandBastionClientHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BloodsandBastionClientHandler.class);
    private static final Set<String> LOGGED_ERRORS = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> THROWN_OWNERS = ConcurrentHashMap.newKeySet();

    private static void logOnce(String key, String message, Throwable t) {
        if (LOGGED_ERRORS.add(key)) {
            LOGGER.warn(message, t);
        }
    }

    private static boolean holdingViscous = false;
    private static boolean aiming = false;
    private static long aimStartMs = 0L;
    private static long throwAnimUntilMs = 0L;
    private static int hookedPlayerEntityId = -1;

    public static void resetClientState() {
        THROWN_OWNERS.clear();
        holdingViscous = false;
        aiming = false;
        aimStartMs = 0L;
        throwAnimUntilMs = 0L;
        hookedPlayerEntityId = -1;
    }

    public static boolean isPlayerAimingOrThrowing(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getId() != entityId) {
            return false;
        }
        return aiming || System.currentTimeMillis() < throwAnimUntilMs;
    }

    public static boolean isPlayerHoldingAim(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return aiming && mc.player != null && mc.player.getId() == entityId;
    }

    public static boolean isLocalPlayerShielding() {
        Minecraft mc = Minecraft.getInstance();
        return holdingViscous && mc.player != null && isHoldingTrident(mc);
    }

    public static boolean isLocalPlayerAiming() {
        Minecraft mc = Minecraft.getInstance();
        return aiming && mc.player != null && isHoldingTrident(mc);
    }

    public static boolean isLocalPlayerControlsLocked() {
        return isLocalPlayerShielding() || isLocalPlayerAiming();
    }

    private static void stopActiveGuardAndHolding(Minecraft mc) {
        if (mc.player == null || !net.neoforged.fml.ModList.get().isLoaded("epicfight")) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            if (patch != null) {
                if (patch.isHoldingAny()) {
                    patch.resetHolding();
                }
                var guardSlot = patch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
                if (guardSlot != null && guardSlot.isActivated()) {
                    guardSlot.deactivate();
                }
            }
            yesman.epicfight.client.events.engine.ControlEngine.getInstance().releaseAllServedKeys();
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastionClient] Failed to stop active Epic Fight guard/holding state", t);
        }
    }

    private static void drainKey(net.minecraft.client.KeyMapping k) {
        while (k.consumeClick()) {}
        k.setDown(false);
    }

    private static void drainEfKey(net.minecraft.client.KeyMapping k) {
        while (k.consumeClick()) {}
        yesman.epicfight.client.events.engine.ControlEngine.makeUnpressed(k);
    }

    private static void consumeBlockedInputs(Minecraft mc, boolean shielding) {
        if (mc.player == null) return;
        // Block attack, use/block, offhand swap, drop, pick item (NEVER clear Shift during shield or WEAPON_ABILITY_KEY during aim)
        drainKey(mc.options.keyAttack);
        drainKey(mc.options.keyUse);
        drainKey(mc.options.keySwapOffhand);
        drainKey(mc.options.keyDrop);
        drainKey(mc.options.keyPickItem);
        while (GrabClientHandler.GRAB_KEY.consumeClick()) {}
        while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {}
        if (shielding) {
            drainKey(mc.options.keyJump);
            drainKey(mc.options.keySprint);
            drainKey(InventoryTabsHandler.WEAPON_ABILITY_KEY);
            mc.player.setSprinting(false);
        }
        if (net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
            try {
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.DODGE);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.GUARD);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.MOVER_SKILL);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.SWITCH_MODE);
                drainEfKey(yesman.epicfight.client.input.EpicFightKeyMappings.OPEN_EMOTE_WHEEL);
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
                if (patch != null) {
                    if (patch.isHoldingAny()) {
                        patch.resetHolding();
                    }
                    var guardSlot = patch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
                    if (guardSlot != null && guardSlot.isActivated()) {
                        guardSlot.deactivate();
                    }
                }
            } catch (Throwable t) {
                // Optional Epic Fight bridge; per-tick log-once
                logOnce("consumeBlockedInputs", "[BloodsandBastionClient] Failed to consume blocked Epic Fight inputs", t);
            }
        }
    }

    public static float getAimElapsedSec() {
        return aiming ? Math.max(0.0f, (System.currentTimeMillis() - aimStartMs) / 1000.0f) : 0.0f;
    }

    private static void ensureAimMotionHook(Minecraft mc, Object localPatchObj) {
        if (mc.player == null || localPatchObj == null) return;
        int id = mc.player.getId();
        if (hookedPlayerEntityId == id) return;
        try {
            var patch = (yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch) localPatchObj;
            var hookId = yesman.epicfight.api.event.IdentifierProvider.constant(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_aim")
            );
            patch.getEventListener().registerEvent(
                yesman.epicfight.api.client.event.EpicFightClientEventHooks.Entity.MODIFY_PLAYER_LIVING_MOTION_COMPOSITE,
                ev -> {
                    Minecraft client = Minecraft.getInstance();
                    if (aiming && client.player != null && isHoldingTrident(client)
                            && ev.getPlayerPatch().getOriginal() == client.player) {
                        ev.setMotion(yesman.epicfight.api.animation.LivingMotions.AIM);
                    }
                },
                hookId
            );
            hookedPlayerEntityId = id;
        } catch (Throwable t) {
            // Optional Epic Fight bridge; retried per tick until hooked
            logOnce("ensureAimMotionHook", "[BloodsandBastionClient] Failed to register Epic Fight aim composite motion hook", t);
        }
    }

    private static void resumeAimLayer(Minecraft mc) {
        if (!net.neoforged.fml.ModList.get().isLoaded("epicfight") || mc.player == null) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            if (patch != null) {
                var midLayer = patch.getClientAnimator().getCompositeLayer(yesman.epicfight.api.client.animation.Layer.Priority.MIDDLE);
                if (midLayer != null) {
                    midLayer.resume();
                }
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastionClient] Failed to resume Epic Fight aim composite layer", t);
        }
    }

    private static void startAimLayer(Minecraft mc) {
        if (!net.neoforged.fml.ModList.get().isLoaded("epicfight") || mc.player == null) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            var aimAcc = yesman.epicfight.gameasset.Animations.BIPED_JAVELIN_AIM;
            if (patch != null && aimAcc != null) {
                var anim = patch.getClientAnimator();
                var midLayer = anim.getCompositeLayer(yesman.epicfight.api.client.animation.Layer.Priority.MIDDLE);
                if (midLayer != null) {
                    midLayer.resume();
                }
                anim.playAnimationAt(
                    aimAcc,
                    0.06f,
                    yesman.epicfight.network.common.AbstractAnimatorControl.Layer.COMPOSITE_LAYER,
                    yesman.epicfight.network.common.AbstractAnimatorControl.Priority.MIDDLE
                );
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastionClient] Failed to start Epic Fight javelin aim layer", t);
        }
    }

    private static void stopAimLayer(Minecraft mc) {
        if (!net.neoforged.fml.ModList.get().isLoaded("epicfight") || mc.player == null) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            if (patch != null) {
                var midLayer = patch.getClientAnimator().getCompositeLayer(yesman.epicfight.api.client.animation.Layer.Priority.MIDDLE);
                if (midLayer != null) {
                    midLayer.resume();
                    midLayer.off(patch);
                }
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastionClient] Failed to stop Epic Fight aim composite layer", t);
        }
    }

    private static void resetClientGuardAnim(Minecraft mc) {
        if (!net.neoforged.fml.ModList.get().isLoaded("epicfight") || mc.player == null) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            if (patch == null) return;
            var anim = patch.getClientAnimator();
            if (yesman.epicfight.gameasset.Animations.SPEAR_GUARD != null) {
                anim.stopPlaying(yesman.epicfight.gameasset.Animations.SPEAR_GUARD);
            }
            anim.resetCompositeMotion();
            anim.resetMotion(true);
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastionClient] Failed to reset Epic Fight client guard animation", t);
        }
    }

    private BloodsandBastionClientHandler() {}

    public static boolean isTridentThrown(int entityId) {
        return THROWN_OWNERS.contains(entityId);
    }

    public static void handleThrownPacket(int entityId, boolean thrown) {
        if (thrown) {
            THROWN_OWNERS.add(entityId);
        } else {
            THROWN_OWNERS.remove(entityId);
        }
    }

    private static boolean isHoldingTrident(Minecraft mc) {
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof BloodsandBastionItem;
    }

    private static boolean isPhysicalRmbDown(Minecraft mc) {
        return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    private static boolean isThrowKeyDown(Minecraft mc) {
        var key = InventoryTabsHandler.WEAPON_ABILITY_KEY.getKey();
        if (key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), key.getValue()) == GLFW.GLFW_PRESS;
        }
        return InventoryTabsHandler.WEAPON_ABILITY_KEY.isDown();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && isLocalPlayerControlsLocked()) {
            consumeBlockedInputs(mc, isLocalPlayerShielding());
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            THROWN_OWNERS.clear();
            holdingViscous = false;
            aiming = false;
            hookedPlayerEntityId = -1;
            return;
        }
        if (mc.screen != null || !isHoldingTrident(mc) || GrabClientHandler.isLocalPlayerHolding()) {
            if (holdingViscous) {
                holdingViscous = false;
                resetClientGuardAnim(mc);
                PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_STOP));
            }
            if (aiming) {
                aiming = false;
                stopAimLayer(mc);
            }
            return;
        }

        // Ensure Epic Fight GuardSkill allows blocking with SPEAR (Bloodsand Bastion)
        if (net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
                if (patch != null) {
                    BloodsandBastionCombat.ensureSpearGuardEnabled(patch);
                    ensureAimMotionHook(mc, patch);
                }
            } catch (Throwable t) {
                // Optional Epic Fight bridge; per-tick log-once
                logOnce("clientTickEnsureGuard", "[BloodsandBastionClient] Failed to ensure Epic Fight spear guard/aim hook on client tick", t);
            }
        }

        boolean rmbDown = isPhysicalRmbDown(mc);
        boolean shiftDown = mc.options.keyShift.isDown();
        boolean throwKeyDown = isThrowKeyDown(mc);

        // 1) Shift + RMB hold -> Viscous Armor shield
        if (holdingViscous) {
            if (!rmbDown || !shiftDown) {
                holdingViscous = false;
                resetClientGuardAnim(mc);
                PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_STOP));
            } else {
                consumeBlockedInputs(mc, true);
            }
            return;
        }

        // 2) Mouse 4 hold/release -> Native Epic Fight LivingMotions.AIM (via MODIFY_PLAYER_LIVING_MOTION_COMPOSITE)
        if (aiming) {
            // Keep player body & server look vector aligned with over-the-shoulder camera while aiming
            ShoulderCameraAimHelper.alignPlayerToCamera(mc);
            if (!throwKeyDown) {
                long heldMs = System.currentTimeMillis() - aimStartMs;
                aiming = false;
                resumeAimLayer(mc);
                throwAnimUntilMs = System.currentTimeMillis() + 620L;
                byte act = (heldMs >= 220L)
                    ? BloodsandBastionCombat.ACTION_THROW_RELEASE
                    : BloodsandBastionCombat.ACTION_THROW_FAST;
                PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(act));
            } else if (net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                // javelin_aim_mid.json runs on COMPOSITE_LAYER / Priority.MIDDLE (duration ~0.283s, isRepeat=false).
                // Call midLayer.pause() at >= 0.18s (2 ticks before end) so Layer.update() NEVER advances to isEnd()
                // and NEVER turns off the layer — keeping the arm raised continuously while Mouse 4 is held!
                try {
                    var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                        mc.player,
                        yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                    );
                    if (patch != null) {
                        var midLayer = patch.getClientAnimator().getCompositeLayer(yesman.epicfight.api.client.animation.Layer.Priority.MIDDLE);
                        if (midLayer != null) {
                            var ap = midLayer.animationPlayer;
                            var real = ap.getRealAnimation();
                            var aimAcc = yesman.epicfight.gameasset.Animations.BIPED_JAVELIN_AIM;
                            var aimAnim = aimAcc != null ? aimAcc.get() : null;
                            boolean isAim = !midLayer.isOff() && (real == aimAcc
                                || (aimAnim != null && real != null && (
                                    real.get() == aimAnim.lookForward
                                    || real.get() == aimAnim.lookUp
                                    || real.get() == aimAnim.lookDown
                                    || real.get() == aimAnim.lying
                                )));
                            if (aimAnim != null) {
                                if (!isAim) {
                                    midLayer.resume();
                                    patch.getClientAnimator().playAnimationAt(
                                        aimAcc,
                                        0.06f,
                                        yesman.epicfight.network.common.AbstractAnimatorControl.Layer.COMPOSITE_LAYER,
                                        yesman.epicfight.network.common.AbstractAnimatorControl.Priority.MIDDLE
                                    );
                                } else {
                                    float total = aimAnim.getTotalTime();
                                    float triggerAt = Math.min(0.22f, Math.max(0.10f, total - 0.02f));
                                    float holdAt = Math.max(0.10f, total - 0.005f);
                                    if (ap.getElapsedTime() >= triggerAt) {
                                        ap.setElapsedTime(holdAt, holdAt);
                                        midLayer.pause();
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    // Optional Epic Fight bridge; per-tick log-once
                    logOnce("clientTickHoldAim", "[BloodsandBastionClient] Failed to hold Epic Fight javelin aim layer on client tick", t);
                }
            }
            consumeBlockedInputs(mc, false);
            return;
        }

        if (rmbDown && shiftDown) {
            holdingViscous = true;
            stopActiveGuardAndHolding(mc);
            consumeBlockedInputs(mc, true);
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_START));
        } else if (throwKeyDown && !isTridentThrown(mc.player.getId())) {
            aiming = true;
            aimStartMs = System.currentTimeMillis();
            ShoulderCameraAimHelper.alignPlayerToCamera(mc);
            stopActiveGuardAndHolding(mc);
            consumeBlockedInputs(mc, false);
            startAimLayer(mc);
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_AIM_START));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !isHoldingTrident(mc) || GrabClientHandler.isLocalPlayerHolding()) {
            return;
        }
        if (isLocalPlayerAiming()) {
            var throwKey = InventoryTabsHandler.WEAPON_ABILITY_KEY.getKey();
            boolean isThrowMouse = throwKey.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE
                && event.getButton() == throwKey.getValue();
            if (!isThrowMouse && event.getAction() == GLFW.GLFW_PRESS) {
                event.setCanceled(true);
            }
            return;
        }
        if (isLocalPlayerShielding()) {
            boolean isRmbRelease = event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                && event.getAction() == GLFW.GLFW_RELEASE;
            if (!isRmbRelease && event.getAction() == GLFW.GLFW_PRESS) {
                event.setCanceled(true);
            }
            return;
        }
        // Only intercept Shift + RMB for Viscous Armor; plain RMB passes straight through to Epic Fight block!
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                && event.getAction() == GLFW.GLFW_PRESS
                && mc.options.keyShift.isDown()) {
            event.setCanceled(true);
            holdingViscous = true;
            stopActiveGuardAndHolding(mc);
            consumeBlockedInputs(mc, true);
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_START));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (isLocalPlayerControlsLocked()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (isLocalPlayerShielding()) {
            event.getInput().jumping = false;
        }
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || !isHoldingTrident(mc)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Compact blue shield indicator right next to the hotbar
        int bx = sw / 2 - 118;
        int by = sh - 20;
        int w = 22;
        int h = 16;
        boolean shieldActive = holdingViscous || mc.player.hasEffect(SwampWandererMod.VISCOUS_ARMOR);
        int bg = shieldActive ? 0xDD0D2D4A : 0xAA0C1018;
        int border = shieldActive ? 0xFF4CC6FF : 0xFF2B6FA0;

        g.fill(bx, by, bx + w, by + h, bg);
        g.renderOutline(bx, by, w, h, border);
        int cx = bx + w / 2;
        int cy = by + 3;
        int fillCol = shieldActive ? 0xFF5CE0FF : (aiming ? 0xFFFFD066 : 0x883A8FD6);
        g.fill(cx - 4, cy, cx + 4, cy + 6, fillCol);
        g.fill(cx - 3, cy + 6, cx + 3, cy + 8, fillCol);
        g.fill(cx - 1, cy + 8, cx + 1, cy + 10, fillCol);
    }
}
