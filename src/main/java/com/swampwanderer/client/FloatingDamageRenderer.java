package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.CombatHudSyncSystem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Floating world-space damage & heal numbers (#16) tinted strictly from InventoryThemeConfig.
 * Toggleable via ClientHudConfig.showDamageNumbers (#39).
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class FloatingDamageRenderer {
    private static final int MAX_NUMBERS = 64;
    private static final int LIFETIME_TICKS = 26;
    private static final Random RNG = new Random();

    private static final class FloatingNum {
        double x;
        double y;
        double z;
        final double vx;
        final double vy;
        final double vz;
        final String text;
        final int color;
        final float baseScale;
        int age;

        FloatingNum(double x, double y, double z, double vx, double vy, double vz, String text, int color, float baseScale) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.text = text;
            this.color = color;
            this.baseScale = baseScale;
        }
    }

    private static final List<FloatingNum> NUMBERS = new ArrayList<>();

    private FloatingDamageRenderer() {}

    public static void handleDamageNumber(ProgressionNetwork.DamageNumberPayload payload) {
        if (!ClientHudConfig.get().showDamageNumbers) {
            return;
        }
        String formatted = payload.amount() >= 100.0f
            ? String.valueOf(Math.round(payload.amount()))
            : String.format(Locale.ROOT, "%.1f", payload.amount());
        String text = switch (payload.category()) {
            case CombatHudSyncSystem.DMG_CAT_HEAL -> "+" + formatted;
            default -> payload.crit() ? formatted + "!" : formatted;
        };
        int color = switch (payload.category()) {
            case CombatHudSyncSystem.DMG_CAT_SPELL -> InventoryThemeConfig.manaText();
            case CombatHudSyncSystem.DMG_CAT_WEAPON_ABILITY -> InventoryThemeConfig.statusWarning();
            case CombatHudSyncSystem.DMG_CAT_OTHER -> InventoryThemeConfig.staminaText();
            case CombatHudSyncSystem.DMG_CAT_HEAL -> InventoryThemeConfig.statusPositive();
            default -> payload.crit() ? InventoryThemeConfig.accent() : InventoryThemeConfig.textBright();
        };
        float scale = payload.crit() ? 0.036f : 0.025f;
        double ox = (RNG.nextDouble() - 0.5) * 0.45;
        double oz = (RNG.nextDouble() - 0.5) * 0.45;
        double vx = (RNG.nextDouble() - 0.5) * 0.018;
        double vz = (RNG.nextDouble() - 0.5) * 0.018;

        synchronized (NUMBERS) {
            if (NUMBERS.size() >= MAX_NUMBERS) {
                NUMBERS.remove(0);
            }
            NUMBERS.add(new FloatingNum(payload.x() + ox, payload.y(), payload.z() + oz, vx, 0.042, vz, text, color, scale));
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (NUMBERS) {
            NUMBERS.clear();
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        synchronized (NUMBERS) {
            if (NUMBERS.isEmpty()) {
                return;
            }
            Iterator<FloatingNum> it = NUMBERS.iterator();
            while (it.hasNext()) {
                FloatingNum n = it.next();
                n.age++;
                n.x += n.vx;
                n.y += n.vy * (1.0 - (double) n.age / (LIFETIME_TICKS * 1.4));
                n.z += n.vz;
                if (n.age >= LIFETIME_TICKS) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ClientHudConfig.get().showDamageNumbers) {
            return;
        }
        List<FloatingNum> snap;
        synchronized (NUMBERS) {
            if (NUMBERS.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(NUMBERS);
        }
        Minecraft mc = Minecraft.getInstance();
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();
        Font font = mc.font;
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        for (FloatingNum n : snap) {
            float lifeFrac = (float) n.age / LIFETIME_TICKS;
            int alpha = Math.max(12, Math.round((1.0f - lifeFrac * lifeFrac) * 255.0f));
            int argb = (alpha << 24) | (n.color & 0x00FFFFFF);

            ps.pushPose();
            ps.translate(n.x - camPos.x, n.y - camPos.y, n.z - camPos.z);
            ps.mulPose(cam.rotation());
            ps.scale(n.baseScale, -n.baseScale, n.baseScale);
            Matrix4f mat = ps.last().pose();
            float tx = -font.width(n.text) * 0.5f;
            font.drawInBatch(
                n.text, tx, 0.0f, argb, false, mat, buffers,
                Font.DisplayMode.SEE_THROUGH, 0, 0xF000F0
            );
            ps.popPose();
        }
        buffers.endBatch();
    }
}
