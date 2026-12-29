package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.ChimeraYamatoCombat;
import com.swampwanderer.item.ChimeraYamatoItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side handler & HUD for Chimera Rider's Yamato (Катана Дімки):
 * - Hold side mouse button 4 (WEAPON_ABILITY_KEY) to slowly infuse mana into 3 electric charges.
 * - While charges >= 1, launches ONE Lightning Slash blade per swing animation at mid-swing (no click spam).
 * - Press side mouse button 5 (BACKSTAB_STRIKE_KEY) for Judgement Cut (consumes 1 charge, 35 dmg, 20 blocks).
 * - Draws a compact 3-arc blue ring tightly hugging the crosshair.
 * - Renders crackling electric lightning arcs around entities afflicted with Electroshock.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ChimeraYamatoClientHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChimeraYamatoClientHandler.class);
    private static boolean loggedEpicFightSwingError = false;
    private static int clientCharges = 0;
    private static float clientProgress = 0.0f;
    private static boolean clientCharging = false;
    private static boolean wasHoldingChargeBtn = false;

    // Animation-synced swing tracking (prevents click-spam lightning blades)
    private static Object lastEfAttackInstance = null;
    private static boolean firedForCurrentEfAttack = false;
    private static int lastVanillaSwingTime = 0;
    private static boolean firedForCurrentVanillaSwing = false;

    // Tracked Electroshock visual timers (entityId -> remaining ticks)
    private static final Map<Integer, Integer> SHOCKED_ENTITIES = new ConcurrentHashMap<>();
    private static final Random SCRATCH_RNG = new Random();

    private ChimeraYamatoClientHandler() {}

    public static void resetClientState() {
        clientCharges = 0;
        clientProgress = 0.0f;
        clientCharging = false;
        wasHoldingChargeBtn = false;
        lastEfAttackInstance = null;
        firedForCurrentEfAttack = false;
        lastVanillaSwingTime = 0;
        firedForCurrentVanillaSwing = false;
        SHOCKED_ENTITIES.clear();
    }

    public static int getClientCharges() {
        return clientCharges;
    }

    public static float getClientProgress() {
        return clientProgress;
    }

    public static void handleStatePacket(int charges, float progress, boolean charging) {
        clientCharges = Math.max(0, Math.min(ChimeraYamatoCombat.MAX_CHARGES, charges));
        clientProgress = Math.max(0.0f, Math.min(1.0f, progress));
        clientCharging = charging;
    }

    public static void handleElectroshockPacket(int entityId, int durationTicks) {
        if (durationTicks > 0) {
            SHOCKED_ENTITIES.put(entityId, durationTicks);
        } else {
            SHOCKED_ENTITIES.remove(entityId);
        }
    }

    private static boolean isHoldingYamato(Minecraft mc) {
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof ChimeraYamatoItem;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            resetClientState();
            return;
        }

        // Tick down Electroshock VFX timers
        SHOCKED_ENTITIES.replaceAll((id, ticks) -> ticks - 1);
        SHOCKED_ENTITIES.entrySet().removeIf(e -> e.getValue() <= 0);

        boolean holding = isHoldingYamato(mc) && mc.screen == null && !GrabClientHandler.isLocalPlayerHolding();
        boolean chargeDown = holding && InventoryTabsHandler.WEAPON_ABILITY_KEY.isDown();
        if (chargeDown != wasHoldingChargeBtn) {
            wasHoldingChargeBtn = chargeDown;
            PacketDistributor.sendToServer(new ProgressionNetwork.YamatoActionPayload(
                chargeDown ? ChimeraYamatoCombat.ACTION_CHARGE_START : ChimeraYamatoCombat.ACTION_CHARGE_STOP
            ));
        }

        if (!holding) {
            lastEfAttackInstance = null;
            firedForCurrentEfAttack = false;
            return;
        }

        while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {
            ShoulderCameraAimHelper.alignPlayerToCamera(mc);
            PacketDistributor.sendToServer(new ProgressionNetwork.YamatoActionPayload(
                ChimeraYamatoCombat.ACTION_JUDGEMENT_CUT
            ));
        }

        // Launch Lightning Slash synced strictly to mid-swing / apex of the actual attack animation
        if (clientCharges > 0) {
            boolean firedViaEf = false;
            if (ModList.get().isLoaded("epicfight")) {
                firedViaEf = checkEpicFightSwing(mc);
            }
            if (!firedViaEf) {
                checkVanillaSwing(mc);
            }
        } else {
            lastEfAttackInstance = null;
            firedForCurrentEfAttack = false;
        }
    }

    private static boolean checkEpicFightSwing(Minecraft mc) {
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            if (patch == null || !patch.isEpicFightMode()) {
                return false;
            }
            var ap = patch.getClientAnimator().baseLayer.animationPlayer;
            var animAcc = ap.getRealAnimation();
            if (animAcc == null || ap.isEnd()) {
                lastEfAttackInstance = null;
                firedForCurrentEfAttack = false;
                return true;
            }
            var animObj = animAcc.get();
            if (!(animObj instanceof yesman.epicfight.api.animation.types.AttackAnimation)) {
                lastEfAttackInstance = null;
                firedForCurrentEfAttack = false;
                return true;
            }
            // Detect when a new attack animation starts (same clip played again resets elapsedTime)
            if (animAcc != lastEfAttackInstance) {
                lastEfAttackInstance = animAcc;
                firedForCurrentEfAttack = false;
            } else if (ap.getElapsedTime() < 0.08f) {
                firedForCurrentEfAttack = false;
            }
            float total = Math.max(0.05f, animObj.getTotalTime());
            float progress = ap.getElapsedTime() / total;
            if (!firedForCurrentEfAttack && progress >= 0.42f) {
                firedForCurrentEfAttack = true;
                ShoulderCameraAimHelper.alignPlayerToCamera(mc);
                PacketDistributor.sendToServer(new ProgressionNetwork.YamatoActionPayload(
                    ChimeraYamatoCombat.ACTION_SWING_SLASH
                ));
            }
            return true;
        } catch (Throwable t) {
            // Optional Epic Fight bridge: fall back to vanilla swing detection if EF internals differ
            if (!loggedEpicFightSwingError) {
                loggedEpicFightSwingError = true;
                LOGGER.warn("[ChimeraYamatoClient] Failed to inspect Epic Fight swing animation, falling back to vanilla swing", t);
            }
            return false;
        }
    }

    private static void checkVanillaSwing(Minecraft mc) {
        int st = mc.player.swingTime;
        if (st == 0) {
            firedForCurrentVanillaSwing = false;
        } else if (st < lastVanillaSwingTime) {
            firedForCurrentVanillaSwing = false;
        } else if (!firedForCurrentVanillaSwing && st >= 3) {
            firedForCurrentVanillaSwing = true;
            ShoulderCameraAimHelper.alignPlayerToCamera(mc);
            PacketDistributor.sendToServer(new ProgressionNetwork.YamatoActionPayload(
                ChimeraYamatoCombat.ACTION_SWING_SLASH
            ));
        }
        lastVanillaSwingTime = st;
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || !isHoldingYamato(mc)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        float cx = g.guiWidth() * 0.5f;
        float cy = g.guiHeight() * 0.5f;
        // Compact, subtle 3-arc ring hugging the crosshair closely
        float innerR = 6.5f;
        float outerR = 7.9f;
        float gapDeg = 20.0f;
        float segSpan = (360.0f - gapDeg * 3.0f) / 3.0f;

        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (int i = 0; i < 3; i++) {
            float startDeg = -90.0f + gapDeg * 0.5f + i * (segSpan + gapDeg);
            // Subtle dark backing arc
            drawArc(mat, cx, cy, innerR, outerR, startDeg, startDeg + segSpan, 0x440A1828);

            if (i < clientCharges) {
                drawArc(mat, cx, cy, innerR, outerR, startDeg, startDeg + segSpan, 0xBB36BFFF);
                drawArc(mat, cx, cy, innerR + 0.35f, outerR - 0.35f, startDeg + 2.0f, startDeg + segSpan - 2.0f, 0x88CCF4FF);
            } else if (i == clientCharges && clientProgress > 0.005f) {
                float endDeg = startDeg + segSpan * clientProgress;
                int col = clientCharging ? 0xCC5CE0FF : 0x882E9CE6;
                drawArc(mat, cx, cy, innerR, outerR, startDeg, endDeg, col);
            }
        }
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        boolean drawChargingPlayer = clientCharging
            && (mc.player.getMainHandItem().getItem() instanceof ChimeraYamatoItem);
        if (SHOCKED_ENTITIES.isEmpty() && !drawChargingPlayer) {
            return;
        }

        PoseStack ps = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        // 1) Render fine blue lightning arcs tightly over every shocked mob (works for BOTH vanilla & Epic Fight!)
        for (Map.Entry<Integer, Integer> e : SHOCKED_ENTITIES.entrySet()) {
            if (e.getValue() <= 0) continue;
            var ent = mc.level.getEntity(e.getKey());
            if (ent instanceof LivingEntity le && le.isAlive()) {
                boolean remoteCharging = le instanceof net.minecraft.world.entity.player.Player
                    && le.getMainHandItem().getItem() instanceof ChimeraYamatoItem;
                emitBodyLightning(ps, buf, camPos, le, partialTick,
                    remoteCharging ? 6 : 9, remoteCharging ? 0.016f : 0.022f, remoteCharging ? 220 : 255);
                any = true;
            }
        }
        // 2) Render delicate blue lightning arcs tightly over the player while charging Chimera Yamato
        if (drawChargingPlayer && !mc.options.getCameraType().isFirstPerson()) {
            emitBodyLightning(ps, buf, camPos, mc.player, partialTick, 6, 0.016f, 220);
            any = true;
        }

        if (any) {
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } else {
            // Drain unused buffer cleanly if nothing was emitted
            buf.build();
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void emitBodyLightning(PoseStack ps, BufferBuilder buf, Vec3 camPos, LivingEntity entity, float partialTick, int arcs, float halfWidth, int alpha) {
        double ex = net.minecraft.util.Mth.lerp(partialTick, entity.xo, entity.getX()) - camPos.x;
        double ey = net.minecraft.util.Mth.lerp(partialTick, entity.yo, entity.getY()) - camPos.y;
        double ez = net.minecraft.util.Mth.lerp(partialTick, entity.zo, entity.getZ()) - camPos.z;

        float w = Math.max(0.32f, entity.getBbWidth() * 0.62f);
        float h = Math.max(0.9f, entity.getBbHeight());
        long seed = (entity.getId() * 31L) ^ ((entity.tickCount / 2) * 1315423911L);
        Random rng = SCRATCH_RNG;
        rng.setSeed(seed);
        Matrix4f mat = ps.last().pose();

        int segs = 5;
        for (int a = 0; a < arcs; a++) {
            float ang0 = rng.nextFloat() * (float) (Math.PI * 2.0);
            float sweep = (rng.nextBoolean() ? 1.0f : -1.0f) * (0.65f + rng.nextFloat() * 0.85f);
            float y0 = h * (0.08f + rng.nextFloat() * 0.65f);
            float y1 = Math.min(h - 0.04f, Math.max(0.06f, y0 + (rng.nextBoolean() ? 1.0f : -1.0f) * (0.28f + rng.nextFloat() * 0.36f)));

            double px = 0, py = 0, pz = 0;
            for (int s = 0; s <= segs; s++) {
                float t = s / (float) segs;
                float ang = ang0 + sweep * t;
                float r = w + 0.06f + (rng.nextFloat() - 0.5f) * 0.14f;
                double cx = ex + Math.cos(ang) * r;
                double cy = ey + y0 + (y1 - y0) * t + (rng.nextFloat() - 0.5f) * 0.09f;
                double cz = ez + Math.sin(ang) * r;
                if (s > 0) {
                    // Build camera-facing ribbon perpendicular to segment & view ray
                    double dx = cx - px, dy = cy - py, dz = cz - pz;
                    double mx = (cx + px) * 0.5, my = (cy + py) * 0.5, mz = (cz + pz) * 0.5;
                    // Perpendicular = segDir x viewDir (since camera is at origin)
                    double sx = dy * mz - dz * my;
                    double sy = dz * mx - dx * mz;
                    double sz = dx * my - dy * mx;
                    double slen = Math.sqrt(sx * sx + sy * sy + sz * sz);
                    if (slen > 1.0E-4) {
                        sx /= slen; sy /= slen; sz /= slen;
                        // Outer vivid electric blue glow
                        double ow = halfWidth;
                        emitQuad(buf, mat, px, py, pz, cx, cy, cz, sx * ow, sy * ow, sz * ow, 22, 138, 255, (int) (alpha * 0.85f));
                        // Inner bright cyan-white core
                        double iw = halfWidth * 0.42f;
                        emitQuad(buf, mat, px, py, pz, cx, cy, cz, sx * iw, sy * iw, sz * iw, 165, 232, 255, alpha);
                    }
                }
                px = cx; py = cy; pz = cz;
            }
        }
    }

    private static void emitQuad(BufferBuilder buf, Matrix4f mat, double ax, double ay, double az, double bx, double by, double bz, double ox, double oy, double oz, int r, int g, int b, int a) {
        buf.addVertex(mat, (float) (ax - ox), (float) (ay - oy), (float) (az - oz)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (ax + ox), (float) (ay + oy), (float) (az + oz)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (bx + ox), (float) (by + oy), (float) (bz + oz)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (bx - ox), (float) (by - oy), (float) (bz - oz)).setColor(r, g, b, a);
    }

    private static void drawArc(Matrix4f mat, float cx, float cy, float rIn, float rOut, float startDeg, float endDeg, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int steps = Math.max(4, Math.round((endDeg - startDeg) / 5.0f));
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int s = 0; s <= steps; s++) {
            double rad = Math.toRadians(startDeg + (endDeg - startDeg) * (s / (float) steps));
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            buf.addVertex(mat, cx + cos * rOut, cy + sin * rOut, 0.0f).setColor(r, g, b, a);
            buf.addVertex(mat, cx + cos * rIn, cy + sin * rIn, 0.0f).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }
}
