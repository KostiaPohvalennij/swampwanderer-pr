package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.LichVampirismSystem;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.progression.ProgressionNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client input & icon HUD for Lich Katana Vampirism:
 * - Short tap [Z]: toggles vampiric next melee strike (1.5x slower).
 * - Hold [Z] + Mouse Wheel: cycles heal tier (1..5 glowing crimson crystals = 10%..50%).
 * - Renders skull icon + 5 crimson crystals right next to the Lich Katana HUD icons (zero text).
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class LichVampirismClientHandler {
    private static final ResourceLocation[] VAMP_IDLE_TEX = new ResourceLocation[5];
    private static final ResourceLocation[] VAMP_ARMED_TEX = new ResourceLocation[5];
    static {
        for (int i = 0; i < 5; i++) {
            VAMP_IDLE_TEX[i] = ResourceLocation.fromNamespaceAndPath(
                SwampWandererMod.MODID, "textures/gui/hud_vampirism_" + (i + 1) + ".png");
            VAMP_ARMED_TEX[i] = ResourceLocation.fromNamespaceAndPath(
                SwampWandererMod.MODID, "textures/gui/hud_vampirism_armed_" + (i + 1) + ".png");
        }
    }

    public static final KeyMapping VAMPIRISM_KEY = new KeyMapping(
        "key.swampwanderer.lich_vampirism",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_Z,
        "key.categories.swampwanderer"
    );

    @EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModBusEvents {
        private ModBusEvents() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(VAMPIRISM_KEY);
        }
    }

    private static boolean clientArmed = false;
    private static boolean clientSwinging = false;
    private static int clientTier = 0;
    private static boolean keyWasDown = false;
    private static boolean scrolledWhileHeld = false;

    private LichVampirismClientHandler() {}

    public static void handleSyncPacket(boolean armed, boolean swinging, int tier) {
        clientArmed = armed;
        clientSwinging = swinging;
        clientTier = LichVampirismSystem.clampTier(tier);
    }

    private static boolean isHoldingKatana(Minecraft mc) {
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !isHoldingKatana(mc)) {
            return;
        }
        if (!VAMPIRISM_KEY.isDown()) {
            return;
        }
        double delta = event.getScrollDeltaY();
        if (Math.abs(delta) < 1e-4) {
            return;
        }
        event.setCanceled(true);
        scrolledWhileHeld = true;
        int next = LichVampirismSystem.clampTier(clientTier + (delta > 0 ? 1 : -1));
        if (next != clientTier) {
            clientTier = next;
            PacketDistributor.sendToServer(
                new ProgressionNetwork.LichVampirismActionPayload(LichVampirismSystem.ACTION_SET_TIER, clientTier)
            );
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f + clientTier * 0.1f));
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            keyWasDown = false;
            scrolledWhileHeld = false;
            return;
        }
        boolean down = VAMPIRISM_KEY.isDown();
        if (down && !keyWasDown) {
            keyWasDown = true;
            scrolledWhileHeld = false;
        } else if (!down && keyWasDown) {
            if (!scrolledWhileHeld && isHoldingKatana(mc) && !GrabClientHandler.isLocalPlayerHolding()) {
                PacketDistributor.sendToServer(
                    new ProgressionNetwork.LichVampirismActionPayload(LichVampirismSystem.ACTION_TOGGLE, clientTier)
                );
            }
            keyWasDown = false;
            scrolledWhileHeld = false;
        }
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || !clientArmed) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !isHoldingKatana(mc)) {
            return;
        }
        if (LichKatanaClientInput.isLichRevolverStanceHeld()) {
            return;
        }
        PacketDistributor.sendToServer(
            new ProgressionNetwork.LichVampirismActionPayload(LichVampirismSystem.ACTION_SWING_START, clientTier)
        );
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !isHoldingKatana(mc)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Positioned right next to Revolver Cylinder (24x24) and Time Travel icon (20x20)
        int vx = sw / 2 - 91 - 28 - 50;
        int vy = sh - 23;
        boolean active = clientArmed || clientSwinging;
        int tierIdx = LichVampirismSystem.clampTier(clientTier);

        RenderSystem.enableBlend();
        if (active) {
            float pulse = 0.85f + 0.15f * (float) Math.sin(System.currentTimeMillis() * 0.014);
            g.setColor(1.0f, pulse, pulse, 1.0f);
        } else {
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        ResourceLocation tex = active ? VAMP_ARMED_TEX[tierIdx] : VAMP_IDLE_TEX[tierIdx];
        g.blit(tex, vx, vy, 0, 0, 24, 24, 24, 24);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
