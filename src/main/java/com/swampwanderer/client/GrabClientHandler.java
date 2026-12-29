package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.GrabCombatSystem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side handler for the interactive Grab + Punch system:
 * - Keybind [X] to grab / release.
 * - While holding a target, LMB (attack) triggers a punch instead of a normal swing.
 * - Tracks which entities are currently holding a target so GrabArmPoseMixin extends their left arm.
 * - Renders a clean dual-timer HUD (total grab time + 1.5s punch window).
 */
public final class GrabClientHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrabClientHandler.class);
    private static boolean loggedConsumeAttackError = false;
    public static final KeyMapping GRAB_KEY = new KeyMapping(
        "key.swampwanderer.grab",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_X,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping OPEN_GRAB_DEV_KEY = new KeyMapping(
        "key.swampwanderer.grab_dev",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F9,
        "key.categories.swampwanderer"
    );

    public static final int PUNCH_ANIM_TICKS = 12;
    private static final Map<Integer, Integer> HOLDER_TO_TARGET = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> HOLDER_PUNCH_TICKS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> HOLDER_STRIKE_RIGHT = new ConcurrentHashMap<>();
    private static int localTotalTicks = 0;
    private static int localWindowTicks = 0;
    private static boolean localInfinite = false;
    private static int localTargetId = -1;
    private static float lockedCamYaw = Float.NaN;

    private GrabClientHandler() {}

    public static void resetClientState() {
        HOLDER_TO_TARGET.clear();
        HOLDER_PUNCH_TICKS.clear();
        HOLDER_STRIKE_RIGHT.clear();
        localTotalTicks = 0;
        localWindowTicks = 0;
        localInfinite = false;
        localTargetId = -1;
        lockedCamYaw = Float.NaN;
    }

    public static boolean isEntityHoldingTarget(int entityId) {
        return HOLDER_TO_TARGET.containsKey(entityId);
    }

    public static boolean isStrikeRightHand(int entityId) {
        return HOLDER_STRIKE_RIGHT.getOrDefault(entityId, Boolean.TRUE);
    }

    /**
     * Returns smooth 0..1 progress of the high windup -> explosive head punch animation (0 if idle).
     */
    public static float getPunchProgress(int entityId, float partialTick) {
        int rem = HOLDER_PUNCH_TICKS.getOrDefault(entityId, 0);
        if (rem <= 0) {
            return -1.0f;
        }
        float total = Math.max(4.0f, (float) com.swampwanderer.combat.GrabConfig.get().punchAnimTicks);
        float smoothRem = Math.max(0.0f, rem - partialTick);
        return Math.max(0.0f, Math.min(1.0f, 1.0f - (smoothRem / total)));
    }

    public static boolean isLocalPlayerHolding() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && HOLDER_TO_TARGET.containsKey(mc.player.getId());
    }

    public static boolean isLocalPlayerGrabbed() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && HOLDER_TO_TARGET.containsValue(mc.player.getId());
    }

    private static boolean isLocalPlayerStunLocked(Minecraft mc) {
        return mc.player != null
            && (isLocalPlayerGrabbed() || mc.player.hasEffect(SwampWandererMod.ROOT_STUN));
    }

    public static int getLocalTargetId() {
        return localTargetId;
    }

    public static float getLockedCameraYaw(float fallback) {
        return Float.isNaN(lockedCamYaw) ? fallback : lockedCamYaw;
    }

    public static void handleStatePacket(int holderId, int targetId, boolean active, int totalTicksLeft, int windowTicksLeft, boolean punched, boolean strikeRightHand) {
        Minecraft mc = Minecraft.getInstance();
        if (active) {
            boolean wasHolding = mc.player != null && HOLDER_TO_TARGET.containsKey(holderId);
            HOLDER_TO_TARGET.put(holderId, targetId);
            HOLDER_STRIKE_RIGHT.put(holderId, strikeRightHand);
            if (punched) {
                HOLDER_PUNCH_TICKS.put(holderId, Math.max(4, com.swampwanderer.combat.GrabConfig.get().punchAnimTicks));
            }
            if (mc.player != null && mc.player.getId() == holderId) {
                if (!wasHolding || Float.isNaN(lockedCamYaw)) {
                    lockedCamYaw = mc.player.getYRot();
                }
                localTargetId = targetId;
                localInfinite = (totalTicksLeft < 0);
                localTotalTicks = localInfinite ? GrabCombatSystem.MAX_GRAB_TICKS : totalTicksLeft;
                localWindowTicks = localInfinite ? GrabCombatSystem.PUNCH_WINDOW_TICKS : windowTicksLeft;
            }
        } else {
            HOLDER_TO_TARGET.remove(holderId);
            HOLDER_PUNCH_TICKS.remove(holderId);
            HOLDER_STRIKE_RIGHT.remove(holderId);
            stopClientGrabStance(holderId);
            if (mc.player != null && mc.player.getId() == holderId) {
                localTargetId = -1;
                localInfinite = false;
                localTotalTicks = 0;
                localWindowTicks = 0;
                lockedCamYaw = Float.NaN;
            }
        }
    }

    private static void stopClientGrabStance(int holderId) {
        if (!net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Entity ent = mc.level.getEntity(holderId);
            if (ent instanceof LivingEntity le) {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    le, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
                if (patch != null) {
                    if (com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_RIGHT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_RIGHT);
                    if (com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_LEFT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_LEFT);
                    if (com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_RIGHT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_RIGHT);
                    if (com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_LEFT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_LEFT);
                }
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[GrabClient] Failed to stop Epic Fight grab animations for holder entity {}", holderId, t);
        }
    }

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(GRAB_KEY);
            event.register(OPEN_GRAB_DEV_KEY);
        }
    }

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class GameBus {
        @SubscribeEvent
        public static void onClientTickPre(ClientTickEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.screen != null) {
                return;
            }
            if (isLocalPlayerHolding() && net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                consumeEpicFightAttackDuringGrab();
            } else if (isLocalPlayerStunLocked(mc)) {
                while (mc.options.keyAttack.consumeClick()) {}
                while (mc.options.keyUse.consumeClick()) {}
                if (net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                    consumeAllEpicFightActions();
                }
            }
        }

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) {
                HOLDER_TO_TARGET.clear();
                HOLDER_PUNCH_TICKS.clear();
                HOLDER_STRIKE_RIGHT.clear();
                localTargetId = -1;
                localTotalTicks = 0;
                localWindowTicks = 0;
                lockedCamYaw = Float.NaN;
                return;
            }
            HOLDER_PUNCH_TICKS.replaceAll((id, ticks) -> Math.max(0, ticks - 1));
            HOLDER_PUNCH_TICKS.entrySet().removeIf(e -> e.getValue() <= 0);
            if ((mc.player.tickCount & 15) == 0 && !HOLDER_TO_TARGET.isEmpty()) {
                HOLDER_TO_TARGET.entrySet().removeIf(e -> {
                    boolean gone = mc.level.getEntity(e.getKey()) == null || mc.level.getEntity(e.getValue()) == null;
                    if (gone) {
                        HOLDER_STRIKE_RIGHT.remove(e.getKey());
                    }
                    return gone;
                });
            }
            if (isLocalPlayerHolding()) {
                while (mc.options.keyJump.consumeClick()) {}
                while (mc.options.keySprint.consumeClick()) {}
                while (mc.options.keySwapOffhand.consumeClick()) {}
                if (!localInfinite) {
                    if (localTotalTicks > 0) localTotalTicks--;
                    if (localWindowTicks > 0) localWindowTicks--;
                }
                // Lock player gaze straight into the grabbed enemy's eyes
                if (!Float.isNaN(lockedCamYaw)) {
                    float pitch = 0.0f;
                    Entity tgt = mc.level.getEntity(localTargetId);
                    if (tgt instanceof LivingEntity le) {
                        double dx = le.getX() - mc.player.getX();
                        double dz = le.getZ() - mc.player.getZ();
                        double dy = le.getEyeY() - mc.player.getEyeY();
                        double horiz = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
                        pitch = (float) Math.max(-40.0, Math.min(40.0, -Math.toDegrees(Math.atan2(dy, horiz))));
                    }
                    mc.player.setYRot(lockedCamYaw);
                    mc.player.setYHeadRot(lockedCamYaw);
                    mc.player.setYBodyRot(lockedCamYaw);
                    mc.player.setXRot(pitch);
                    mc.player.yRotO = lockedCamYaw;
                    mc.player.xRotO = pitch;
                }
            }
            if (mc.screen == null) {
                while (OPEN_GRAB_DEV_KEY.consumeClick()) {
                    mc.setScreen(new GrabDevScreen());
                }
                while (GRAB_KEY.consumeClick()) {
                    if (!BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
                        PacketDistributor.sendToServer(new ProgressionNetwork.GrabActionPayload(GrabCombatSystem.ACTION_TOGGLE_GRAB));
                    }
                }
                if (isLocalPlayerHolding() && net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                    consumeEpicFightAttackDuringGrab();
                }
            }
        }

        private static void consumeEpicFightAttackDuringGrab() {
            try {
                while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {
                    PacketDistributor.sendToServer(new ProgressionNetwork.GrabActionPayload(GrabCombatSystem.ACTION_PUNCH));
                }
                while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            } catch (Throwable t) {
                // Optional Epic Fight bridge; per-tick log-once
                if (!loggedConsumeAttackError) {
                    loggedConsumeAttackError = true;
                    LOGGER.warn("[GrabClient] Failed to consume Epic Fight key mappings during active grab", t);
                }
            }
        }

        private static void consumeAllEpicFightActions() {
            try {
                while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            } catch (Throwable t) {
                if (!loggedConsumeAttackError) {
                    loggedConsumeAttackError = true;
                    LOGGER.warn("[GrabClient] Failed to consume Epic Fight key mappings while stun-locked", t);
                }
            }
        }

        @SubscribeEvent
        public static void onMovementInput(MovementInputUpdateEvent event) {
            if (!isLocalPlayerHolding() && !isLocalPlayerGrabbed()) {
                return;
            }
            var input = event.getInput();
            input.forwardImpulse = 0.0f;
            input.leftImpulse = 0.0f;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
        }

        @SubscribeEvent
        public static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            if (isLocalPlayerStunLocked(mc)) {
                if (event.getAction() == GLFW.GLFW_PRESS) {
                    event.setCanceled(true);
                }
                return;
            }
            if (!isLocalPlayerHolding()) {
                return;
            }
            // Intercept bound Attack mouse button BEFORE Epic Fight reads raw mouse input
            if (mc.options.keyAttack.matchesMouse(event.getButton()) && event.getAction() == GLFW.GLFW_PRESS) {
                event.setCanceled(true);
                PacketDistributor.sendToServer(new ProgressionNetwork.GrabActionPayload(GrabCombatSystem.ACTION_PUNCH));
            }
        }

        @SubscribeEvent
        public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            if (isLocalPlayerStunLocked(mc)) {
                event.setCanceled(true);
                event.setSwingHand(false);
                return;
            }
            if (!event.isAttack() || !isLocalPlayerHolding()) {
                return;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
            PacketDistributor.sendToServer(new ProgressionNetwork.GrabActionPayload(GrabCombatSystem.ACTION_PUNCH));
        }
    }
}
