package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.combat.PostureCombatSystem;
import com.swampwanderer.progression.ProgressionNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client-side Phase 2 visuals:
 * - Camera trauma shake & hitstop/flash pulse (#43)
 * - Sekiro-style Posture & Guard-Break HUD bar (#1, #32)
 * - Berserk Charged Heavy keybind (G) and charge bar (#33)
 * Uses strictly InventoryThemeConfig colors.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class CombatFeelClientHandler {
    public static final KeyMapping BERSERK_HEAVY_KEY = new KeyMapping(
        "key.swampwanderer.berserk_heavy",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_G,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CLIENT_SETTINGS_KEY = new KeyMapping(
        "key.swampwanderer.client_settings",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_O,
        "key.categories.swampwanderer"
    );

    @EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModBusEvents {
        private ModBusEvents() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(BERSERK_HEAVY_KEY);
            event.register(CLIENT_SETTINGS_KEY);
        }
    }

    private static float shakeTrauma = 0.0f;
    private static int hitstopTicks = 0;
    private static float flashAlpha = 0.0f;
    private static int flashKind = 0;

    private static final ResourceLocation POSTURE_BAR_TEX =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_posture_bar.png");

    // Posture bar state
    private static int postureEntityId = -1;
    private static float postureValue = 0.0f;
    private static float postureMax = 100.0f;
    private static boolean postureStaggered = false;
    private static boolean postureGuardBroken = false;
    private static long lastPostureUpdateMs = 0L;

    // Berserk charged heavy state
    private static boolean berserkKeyWasDown = false;
    private static boolean berserkCharging = false;
    private static float berserkProgress = 0.0f;

    private CombatFeelClientHandler() {}

    public static void handleCombatFeelPacket(ProgressionNetwork.CombatFeelPayload payload) {
        if (!ImpactfulClientCompat.triggerCombatFeel(payload.kind(), payload.shake())) {
            shakeTrauma = Math.min(1.0f, Math.max(shakeTrauma, payload.shake()));
        }
        hitstopTicks = Math.max(hitstopTicks, payload.hitstopTicks());
        flashKind = payload.kind();
        flashAlpha = 0.32f;
    }

    public static void handlePosturePacket(ProgressionNetwork.PostureSyncPayload payload) {
        postureEntityId = payload.entityId();
        postureValue = payload.posture();
        postureMax = Math.max(1.0f, payload.maxPosture());
        postureStaggered = payload.staggered();
        postureGuardBroken = payload.guardBroken();
        lastPostureUpdateMs = System.currentTimeMillis();
    }

    public static void handleBerserkChargePacket(ProgressionNetwork.BerserkChargeStatePayload payload) {
        berserkCharging = payload.charging();
        berserkProgress = payload.progress();
    }

    public static void resetClientState() {
        shakeTrauma = 0.0f;
        hitstopTicks = 0;
        flashAlpha = 0.0f;
        flashKind = 0;
        postureEntityId = -1;
        postureValue = 0.0f;
        postureMax = 100.0f;
        postureStaggered = false;
        postureGuardBroken = false;
        lastPostureUpdateMs = 0L;
        berserkKeyWasDown = false;
        berserkCharging = false;
        berserkProgress = 0.0f;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (hitstopTicks > 0) {
            hitstopTicks--;
        }
        shakeTrauma = Math.max(0.0f, shakeTrauma - 0.075f);
        flashAlpha = Math.max(0.0f, flashAlpha - 0.045f);

        if (mc.player == null) {
            berserkKeyWasDown = false;
            berserkCharging = false;
            return;
        }
        while (CLIENT_SETTINGS_KEY.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new SwampClientSettingsScreen());
            }
        }
        boolean isBerserk = ProgressionClientState.getClassData().isSubclassActive(SubclassType.BERSERK);
        boolean down = mc.screen == null && isBerserk && BERSERK_HEAVY_KEY.isDown();
        if (down != berserkKeyWasDown) {
            berserkKeyWasDown = down;
            PacketDistributor.sendToServer(new ProgressionNetwork.BerserkHeavyPayload(down));
            if (!down) {
                berserkCharging = false;
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakeTrauma <= 0.005f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) {
            return;
        }
        float intensity = shakeTrauma * shakeTrauma * 3.4f;
        double t = (mc.player.tickCount + event.getPartialTick()) * 2.7;
        event.setYaw(event.getYaw() + (float) Math.sin(t * 1.9) * intensity);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 2.3) * intensity * 0.85f);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 3.1) * intensity * 0.45f);
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Subtle screen-edge combat pulse on parry / riposte / break (#43)
        ClientHudConfig hudCfg = ClientHudConfig.get();
        if (hudCfg.screenFlashEnabled && flashAlpha > 0.01f) {
            int baseColor = switch (flashKind) {
                case PostureCombatSystem.KIND_PERFECT_GUARD, PostureCombatSystem.KIND_POSTURE_BREAK, PostureCombatSystem.KIND_RIPOSTE -> InventoryThemeConfig.accent();
                case PostureCombatSystem.KIND_PERFECT_DODGE -> InventoryThemeConfig.manaText();
                default -> InventoryThemeConfig.statusNegative();
            };
            int a = Math.min(90, Math.round(flashAlpha * 255.0f));
            int argb = (a << 24) | (baseColor & 0x00FFFFFF);
            g.fill(0, 0, sw, 2, argb);
            g.fill(0, sh - 2, sw, sh, argb);
            g.fill(0, 0, 2, sh, argb);
            g.fill(sw - 2, 0, sw, sh, argb);
        }

        // Berserk Charged Heavy bar (#33)
        if (berserkCharging) {
            int barW = 76;
            int barH = 5;
            int x = (sw - barW) / 2;
            int y = sh / 2 + 26;
            float frac = Mth.clamp(berserkProgress, 0.0f, 1.0f);
            int fillCol = frac >= 1.0f ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning();
            g.fill(x - 1, y - 1, x + barW + 1, y + barH + 1, InventoryThemeConfig.slotBorder());
            g.fill(x, y, x + barW, y + barH, InventoryThemeConfig.panelAlt());
            g.fill(x, y, x + Math.round(barW * frac), y + barH, fillCol);
            Component lbl = Component.translatable(frac >= 1.0f ? "hud.swampwanderer.berserk.ready" : "hud.swampwanderer.berserk.charging");
            g.drawCenteredString(mc.font, lbl, sw / 2, y + 7, fillCol);
        }

        // Minimalist themed Posture bar (#1, #32)
        long ageMs = System.currentTimeMillis() - lastPostureUpdateMs;
        if (hudCfg.layout(ClientHudConfig.W_POSTURE).enabled
            && !(mc.screen instanceof HudLayoutEditorScreen)
            && postureEntityId != -1 && ageMs < 4000L
            && (postureValue > 0.5f || postureStaggered || postureGuardBroken)) {
            int barW = 112;
            int barH = 8;
            int trackHalfW = 54; // track spans x = 2..109 (108px wide, center = 56)
            int mid = barW / 2;
            float scale = Mth.clamp(hudCfg.layout(ClientHudConfig.W_POSTURE).scale, 0.6f, 1.6f);
            int[] pos = hudCfg.resolvePos(ClientHudConfig.W_POSTURE, sw, sh, Math.round(barW * scale), Math.round(barH * scale));
            float frac = postureStaggered ? 1.0f : Mth.clamp(postureValue / postureMax, 0.0f, 1.0f);
            int fillCol = postureGuardBroken
                ? InventoryThemeConfig.statusNegative()
                : (postureStaggered ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning());

            g.pose().pushPose();
            g.pose().translate(pos[0], pos[1], 0);
            g.pose().scale(scale, scale, 1.0f);

            RenderSystem.enableBlend();
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            // 1) Minimalist frame & empty track (top half: v=0..7)
            g.blit(POSTURE_BAR_TEX, 0, 0, 0, 0, barW, barH, 112, 16);

            // 2) Clean fill strip expanding outward from center (bottom half: v=10..13)
            float r = ((fillCol >> 16) & 0xFF) / 255.0f;
            float gr = ((fillCol >> 8) & 0xFF) / 255.0f;
            float b = (fillCol & 0xFF) / 255.0f;
            float pulse = postureStaggered
                ? (0.82f + 0.18f * (float) Math.sin(System.currentTimeMillis() * 0.015))
                : 1.0f;
            g.setColor(r * pulse, gr * pulse, b * pulse, 1.0f);

            int fillHalf = Math.round(trackHalfW * frac);
            if (fillHalf > 0) {
                int sx = mid - fillHalf;
                g.blit(POSTURE_BAR_TEX, sx, 2, sx, 10, fillHalf * 2, 4, 112, 16);
            }
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);

            if (postureStaggered) {
                g.drawCenteredString(mc.font, Component.translatable("hud.swampwanderer.posture.staggered"), mid, -10, InventoryThemeConfig.accent());
            } else if (postureGuardBroken) {
                g.drawCenteredString(mc.font, Component.translatable("hud.swampwanderer.posture.guard_broken"), mid, -10, InventoryThemeConfig.statusNegative());
            }
            g.pose().popPose();
        }

        // MGR-style QTE Grab keycap prompt just above hotbar when a staggered target is in grab range
        if (postureStaggered && postureEntityId != -1 && ageMs < 4000L
                && mc.level != null && !GrabClientHandler.isLocalPlayerHolding()) {
            net.minecraft.world.entity.Entity target = mc.level.getEntity(postureEntityId);
            double maxDist = com.swampwanderer.combat.GrabCombatSystem.GRAB_RANGE + 0.6;
            if (target != null && target.isAlive() && target != mc.player
                    && mc.player.distanceToSqr(target) <= maxDist * maxDist) {
                String keyName = GrabClientHandler.GRAB_KEY.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
                long nowMs = System.currentTimeMillis();
                float wave = 0.5f + 0.5f * (float) Math.sin(nowMs * 0.014);
                int cx = sw / 2;
                int cy = sh - 56;
                int keyW = Math.max(22, Math.round(mc.font.width(keyName) * 1.4f) + 12);
                int halfW = keyW / 2;
                int halfH = 11;

                int accent = InventoryThemeConfig.accent();
                int glowAlpha = Math.round(70 + 100 * wave);
                int glowCol = InventoryThemeConfig.withAlpha(accent, glowAlpha);
                int bgCol = InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelAlt(), 0xE6);
                int innerBr = InventoryThemeConfig.withAlpha(InventoryThemeConfig.textBright(), 0xCC);

                // Pulsing outer QTE targeting brackets converging onto the keycap (MGR Zandatsu feel)
                int bOff = 3 + Math.round((1.0f - wave) * 4.0f);
                int bLen = 6;
                int bx1 = cx - halfW - bOff;
                int bx2 = cx + halfW + bOff;
                int by1 = cy - halfH - bOff;
                int by2 = cy + halfH + bOff;
                // Top-left & top-right corners
                g.fill(bx1, by1, bx1 + bLen, by1 + 2, accent);
                g.fill(bx1, by1, bx1 + 2, by1 + bLen, accent);
                g.fill(bx2 - bLen, by1, bx2, by1 + 2, accent);
                g.fill(bx2 - 2, by1, bx2, by1 + bLen, accent);
                // Bottom-left & bottom-right corners
                g.fill(bx1, by2 - 2, bx1 + bLen, by2, accent);
                g.fill(bx1, by2 - bLen, bx1 + 2, by2, accent);
                g.fill(bx2 - bLen, by2 - 2, bx2, by2, accent);
                g.fill(bx2 - 2, by2 - bLen, bx2, by2, accent);

                // Subtle accent aura + sharp keycap body
                g.fill(cx - halfW - 1, cy - halfH - 1, cx + halfW + 1, cy + halfH + 1, glowCol);
                g.fill(cx - halfW, cy - halfH, cx + halfW, cy + halfH, bgCol);
                // Crisp beveled border
                g.fill(cx - halfW, cy - halfH, cx + halfW, cy - halfH + 1, innerBr);
                g.fill(cx - halfW, cy + halfH - 1, cx + halfW, cy + halfH, accent);
                g.fill(cx - halfW, cy - halfH, cx - halfW + 1, cy + halfH, accent);
                g.fill(cx + halfW - 1, cy - halfH, cx + halfW, cy + halfH, accent);
                // Side slash accents
                g.fill(cx - halfW - 6, cy - 1, cx - halfW - 2, cy + 1, glowCol);
                g.fill(cx + halfW + 2, cy - 1, cx + halfW + 6, cy + 1, glowCol);

                // Bold scaled key letter centered inside keycap
                g.pose().pushPose();
                g.pose().translate(cx, cy, 0);
                g.pose().scale(1.35f, 1.35f, 1.0f);
                g.drawCenteredString(mc.font, keyName, 0, -4, InventoryThemeConfig.textBright());
                g.pose().popPose();
            }
        }
    }
}
