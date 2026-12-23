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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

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
    private static final Set<Integer> THROWN_OWNERS = ConcurrentHashMap.newKeySet();

    private static boolean holdingViscous = false;
    private static boolean aiming = false;
    private static long aimStartMs = 0L;
    private static long throwAnimUntilMs = 0L;
    private static int hookedPlayerEntityId = -1;

    public static boolean isPlayerAimingOrThrowing(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getId() != entityId) {
            return false;
        }
        return aiming || System.currentTimeMillis() < throwAnimUntilMs;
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
        } catch (Throwable ignored) {}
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
        } catch (Throwable ignored) {}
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
            anim.resetLivingAnimations();
        } catch (Throwable ignored) {}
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
                resumeAimLayer(mc);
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
            } catch (Throwable ignored) {}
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
            }
            return;
        }

        // 2) Mouse 4 hold/release -> Native Epic Fight LivingMotions.AIM (via MODIFY_PLAYER_LIVING_MOTION_COMPOSITE)
        if (aiming) {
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
                            boolean isAim = real == aimAcc
                                || (aimAnim != null && real != null && (
                                    real.get() == aimAnim.lookForward
                                    || real.get() == aimAnim.lookUp
                                    || real.get() == aimAnim.lookDown
                                    || real.get() == aimAnim.lying
                                ));
                            if (isAim && aimAnim != null) {
                                float total = aimAnim.getTotalTime();
                                float triggerAt = Math.min(0.18f, total * 0.65f);
                                float holdAt = Math.max(0.10f, total - 0.04f);
                                if (ap.getElapsedTime() >= triggerAt) {
                                    ap.setElapsedTime(holdAt, holdAt);
                                    midLayer.pause();
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            return;
        }

        if (rmbDown && shiftDown) {
            holdingViscous = true;
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_START));
        } else if (throwKeyDown && !isTridentThrown(mc.player.getId())) {
            aiming = true;
            aimStartMs = System.currentTimeMillis();
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_AIM_START));
        }
    }

    @SubscribeEvent
    public static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !isHoldingTrident(mc) || GrabClientHandler.isLocalPlayerHolding()) {
            return;
        }
        // Only intercept Shift + RMB for Viscous Armor; plain RMB passes straight through to Epic Fight block!
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                && event.getAction() == GLFW.GLFW_PRESS
                && mc.options.keyShift.isDown()) {
            event.setCanceled(true);
            holdingViscous = true;
            PacketDistributor.sendToServer(new ProgressionNetwork.BloodsandActionPayload(BloodsandBastionCombat.ACTION_VISCOUS_START));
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
