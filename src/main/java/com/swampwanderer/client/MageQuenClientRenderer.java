package com.swampwanderer.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.progression.ProgressionCorePayloads.ActivateMageQuenPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Client keybind + Witcher-3-style basic Quen VFX renderer:
 * - Keybind H activates basic Mage Quen ward
 * - Spawns custom golden energy sparks & crackling micro-arcs orbiting closely around the body
 * - Renders additive 3D crawling lightning arcs & thin tilted aura ribbons wrapping the body silhouette
 *   (no solid sphere — visually distinct from Lich Katana's active Quen bubble)
 */
public final class MageQuenClientRenderer {
    public static final KeyMapping MAGE_QUEN_KEY = new KeyMapping(
        "key.swampwanderer.mage_quen",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_H,
        "key.categories.swampwanderer"
    );

    private MageQuenClientRenderer() {}

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        private ModEvents() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(MAGE_QUEN_KEY);
        }
    }

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {}

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) {
                return;
            }
            if (mc.screen == null) {
                while (MAGE_QUEN_KEY.consumeClick()) {
                    PacketDistributor.sendToServer(new ActivateMageQuenPayload());
                }
            }
            spawnAmbientBodyParticles(mc, mc.level);
        }

        @SubscribeEvent
        public static void onRenderLevelStage(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            if (level == null) {
                return;
            }

            boolean anyWard = false;
            for (Player player : level.players()) {
                if (player.isAlive()
                        && player.hasEffect(SwampWandererMod.MAGE_QUEN_WARD)
                        && !(player == mc.player && mc.options.getCameraType().isFirstPerson())) {
                    anyWard = true;
                    break;
                }
            }
            if (!anyWard) {
                return;
            }

            Vec3 camPos = event.getCamera().getPosition();
            float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
            PoseStack poseStack = event.getPoseStack();

            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasVerts = false;

            for (Player player : level.players()) {
                if (!player.isAlive() || !player.hasEffect(SwampWandererMod.MAGE_QUEN_WARD)) {
                    continue;
                }
                if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                    continue;
                }
                renderBodyQuenArcs(buf, poseStack, player, camPos, partialTick);
                hasVerts = true;
            }

            if (hasVerts) {
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }

            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void spawnAmbientBodyParticles(Minecraft mc, ClientLevel level) {
        var spark = SwampWandererMod.QUEN_SPARK.get();
        var arc = SwampWandererMod.QUEN_ARC.get();
        long time = level.getGameTime();

        for (Player player : level.players()) {
            if (!player.isAlive() || !player.hasEffect(SwampWandererMod.MAGE_QUEN_WARD)) {
                continue;
            }
            boolean localFp = player == mc.player && mc.options.getCameraType().isFirstPerson();
            double h = player.getBbHeight();

            // Subtle orbiting golden sparks close to the torso
            if ((time + player.getId()) % 3 == 0) {
                double ang = (time * 0.26 + player.getId() * 1.7 + level.random.nextDouble() * 0.6) % (Math.PI * 2.0);
                double r = localFp ? 0.50 : (0.35 + level.random.nextDouble() * 0.10);
                double yOff = localFp
                    ? (0.32 + level.random.nextDouble() * 0.45)
                    : (0.28 + level.random.nextDouble() * (h * 0.56));
                double px = player.getX() + Math.cos(ang) * r;
                double py = player.getY() + yOff;
                double pz = player.getZ() + Math.sin(ang) * r;
                double vx = -Math.sin(ang) * 0.026 + player.getDeltaMovement().x * 0.35;
                double vy = 0.014 + level.random.nextDouble() * 0.012;
                double vz = Math.cos(ang) * 0.026 + player.getDeltaMovement().z * 0.35;
                level.addParticle(spark, px, py, pz, vx, vy, vz);
            }

            // Occasional small crackling micro-arcs near the torso
            if (!localFp && (time + player.getId() * 3L) % 6 == 0) {
                double ang = level.random.nextDouble() * Math.PI * 2.0;
                double r = 0.34 + level.random.nextDouble() * 0.09;
                double yOff = 0.34 + level.random.nextDouble() * (h * 0.48);
                double px = player.getX() + Math.cos(ang) * r;
                double py = player.getY() + yOff;
                double pz = player.getZ() + Math.sin(ang) * r;
                level.addParticle(
                    arc, px, py, pz,
                    -Math.sin(ang) * 0.012,
                    (level.random.nextDouble() - 0.4) * 0.014,
                    Math.cos(ang) * 0.012
                );
            }
        }
    }

    private static void renderBodyQuenArcs(
        BufferBuilder buf, PoseStack poseStack, Player player, Vec3 camPos, float partialTick
    ) {
        Vec3 pos = player.getPosition(partialTick);
        float h = player.getBbHeight();
        float t = player.tickCount + partialTick;
        int crackleStep = (player.tickCount / 2) + player.getId() * 17;

        poseStack.pushPose();
        poseStack.translate(pos.x - camPos.x, pos.y - camPos.y, pos.z - camPos.z);
        Matrix4f mat = poseStack.last().pose();
        Vec3 localCam = camPos.subtract(pos);

        // 3 compact orbiting golden Witcher-Quen ribbons hugging the torso (visible, never cluttered)
        final int arcCount = 3;
        final int segments = 8;
        Vec3[] pts = new Vec3[segments + 1];

        for (int a = 0; a < arcCount; a++) {
            float dir = (a % 2 == 0) ? 1.0f : -1.0f;
            float baseAngle = t * (0.075f + a * 0.014f) * dir + a * 2.0944f;
            float yCenter = h * (0.36f + a * 0.16f + 0.04f * Mth.sin(t * 0.09f + a * 1.9f));
            float ySpan = h * 0.22f * dir;
            float sweep = (0.95f + 0.18f * a) * dir;
            float flicker = 0.76f + 0.24f * Mth.sin(t * 0.55f + a * 2.2f);

            for (int i = 0; i <= segments; i++) {
                float u = (float) i / (float) segments;
                float y = Mth.clamp(yCenter + (u - 0.5f) * ySpan, 0.20f, h * 0.88f);
                float profile = 0.37f + 0.06f * Mth.sin((y / h) * (float) Math.PI);
                float angle = baseAngle + u * sweep;

                float env = Mth.sin(u * (float) Math.PI);
                float j1 = hashSigned(crackleStep, a * 31 + i * 7) * 0.036f * env;
                float j2 = hashSigned(crackleStep + 13, a * 19 + i * 11) * 0.028f * env;
                float rad = profile + j1;
                pts[i] = new Vec3(Mth.cos(angle) * rad, y + j2, Mth.sin(angle) * rad);
            }

            // Slim warm amber-gold halo + crisp bright core
            emitRibbon(buf, mat, localCam, pts, 0.018f, 245, 162, 26, 0.44f * flicker);
            emitRibbon(buf, mat, localCam, pts, 0.0065f, 255, 248, 205, 0.94f * flicker);
        }

        poseStack.popPose();
    }

    private static void emitRibbon(
        BufferBuilder buf, Matrix4f mat, Vec3 localCam, Vec3[] pts,
        float halfWidth, int r, int g, int b, float maxAlpha
    ) {
        int last = pts.length - 1;
        for (int i = 0; i < last; i++) {
            Vec3 p0 = pts[i];
            Vec3 p1 = pts[i + 1];
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1.0e-7) {
                continue;
            }
            Vec3 mid = p0.add(p1).scale(0.5);
            Vec3 toCam = localCam.subtract(mid);
            Vec3 side = seg.cross(toCam);
            double sl = side.length();
            if (sl < 1.0e-6) {
                continue;
            }
            side = side.scale(halfWidth / sl);

            float u0 = (float) i / (float) last;
            float u1 = (float) (i + 1) / (float) last;
            int a0 = Mth.clamp(Math.round(255.0f * maxAlpha * Mth.sin(u0 * (float) Math.PI)), 0, 255);
            int a1 = Mth.clamp(Math.round(255.0f * maxAlpha * Mth.sin(u1 * (float) Math.PI)), 0, 255);
            if (a0 == 0 && a1 == 0) {
                continue;
            }

            buf.addVertex(mat, (float) (p0.x - side.x), (float) (p0.y - side.y), (float) (p0.z - side.z)).setColor(r, g, b, a0);
            buf.addVertex(mat, (float) (p0.x + side.x), (float) (p0.y + side.y), (float) (p0.z + side.z)).setColor(r, g, b, a0);
            buf.addVertex(mat, (float) (p1.x + side.x), (float) (p1.y + side.y), (float) (p1.z + side.z)).setColor(r, g, b, a1);
            buf.addVertex(mat, (float) (p1.x - side.x), (float) (p1.y - side.y), (float) (p1.z - side.z)).setColor(r, g, b, a1);
        }
    }

    private static float hashSigned(int seed, int salt) {
        int h = seed * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return ((h & 0xFFFF) / 32767.5f) - 1.0f;
    }
}
