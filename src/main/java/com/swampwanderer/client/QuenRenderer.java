package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Renders a smooth translucent crimson Quen-style spherical barrier around players with QUEN_SHIELD.
 * Drawn directly via Tesselator in AFTER_PARTICLES (bypassing Iris's FullyBufferedMultiBufferSource
 * whose single-RenderType endBatch() is a no-op) so it renders immediately AFTER water and translucent blocks.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class QuenRenderer {
    private static final java.util.Map<Integer, double[]> HAND_OFFSETS = new java.util.concurrent.ConcurrentHashMap<>();

    private QuenRenderer() {}

    public static void setHandOffset(int entityId, double ox, double oz) {
        double[] slot = HAND_OFFSETS.computeIfAbsent(entityId, k -> new double[2]);
        slot[0] = ox;
        slot[1] = oz;
    }

    public static void resetClientState() {
        HAND_OFFSETS.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            renderPlantedTridents(event);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        boolean anyQuen = false;
        for (Player player : level.players()) {
            if (player.isAlive()
                && (player.hasEffect(SwampWandererMod.QUEN_SHIELD) || player.hasEffect(SwampWandererMod.VISCOUS_ARMOR))
                && !(player == mc.player && mc.options.getCameraType().isFirstPerson())) {
                anyQuen = true;
                break;
            }
        }
        if (!anyQuen) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        PoseStack poseStack = event.getPoseStack();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean hasVerts = false;

        for (Player player : level.players()) {
            boolean hasQuen = player.isAlive() && player.hasEffect(SwampWandererMod.QUEN_SHIELD);
            boolean hasViscous = player.isAlive() && player.hasEffect(SwampWandererMod.VISCOUS_ARMOR);
            if (!hasQuen && !hasViscous) {
                continue;
            }
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                continue;
            }

            float time = (player.tickCount + partialTick) * 0.045f;
            float pulse = 0.88f + 0.12f * Mth.sin(time * 2.5f);
            float baseRadius = hasViscous ? 2.08f : 1.48f;
            float radius = baseRadius + 0.03f * Mth.sin(time * 2.0f);

            Vec3 playerPos = player.getPosition(partialTick);
            double centerX = playerPos.x;
            double centerY = playerPos.y + (hasViscous ? 1.15 : player.getBbHeight() * 0.52);
            double centerZ = playerPos.z;

            poseStack.pushPose();
            poseStack.translate(centerX - camPos.x, centerY - camPos.y, centerZ - camPos.z);
            Matrix4f mat = poseStack.last().pose();

            double cx = camPos.x - centerX;
            double cy = camPos.y - centerY;
            double cz = camPos.z - centerZ;
            double cLen = Math.sqrt(cx * cx + cy * cy + cz * cz);
            float vx = cLen > 1e-4 ? (float) (cx / cLen) : 0.0f;
            float vy = cLen > 1e-4 ? (float) (cy / cLen) : 0.0f;
            float vz = cLen > 1e-4 ? (float) (cz / cLen) : 1.0f;

            int stacks = 18;
            int slices = 28;
            int r = hasViscous ? 42 : 185;
            int g = hasViscous ? 168 : 14;
            int b = hasViscous ? 255 : 18;

            for (int i = 0; i < stacks; i++) {
                float phi0 = (float) Math.PI * ((float) i / stacks - 0.5f);
                float phi1 = (float) Math.PI * ((float) (i + 1) / stacks - 0.5f);
                float y0 = radius * Mth.sin(phi0);
                float r0 = radius * Mth.cos(phi0);
                float y1 = radius * Mth.sin(phi1);
                float r1 = radius * Mth.cos(phi1);

                for (int j = 0; j < slices; j++) {
                    float theta0 = (float) (2.0 * Math.PI * j / slices);
                    float theta1 = (float) (2.0 * Math.PI * (j + 1) / slices);

                    float x00 = r0 * Mth.cos(theta0);
                    float z00 = r0 * Mth.sin(theta0);
                    float x01 = r0 * Mth.cos(theta1);
                    float z01 = r0 * Mth.sin(theta1);
                    float x10 = r1 * Mth.cos(theta0);
                    float z10 = r1 * Mth.sin(theta0);
                    float x11 = r1 * Mth.cos(theta1);
                    float z11 = r1 * Mth.sin(theta1);

                    addFresnelVertex(buf, mat, x00, y0, z00, vx, vy, vz, r, g, b, pulse);
                    addFresnelVertex(buf, mat, x10, y1, z10, vx, vy, vz, r, g, b, pulse);
                    addFresnelVertex(buf, mat, x11, y1, z11, vx, vy, vz, r, g, b, pulse);
                    addFresnelVertex(buf, mat, x01, y0, z01, vx, vy, vz, r, g, b, pulse);
                }
            }

            poseStack.popPose();
            hasVerts = true;
        }

        if (hasVerts) {
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    /**
     * Renders Bloodsand Bastion planted STRICTLY UPRIGHT (90 degrees to ground, pommel touching ground)
     * in world space for any player with Viscous Armor active.
     */
    private static void renderPlantedTridents(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        PoseStack poseStack = event.getPoseStack();
        var itemRenderer = mc.getItemRenderer();
        var buffers = mc.renderBuffers().bufferSource();
        ItemStack stack = null;
        boolean rendered = false;

        for (Player player : level.players()) {
            if (!player.isAlive() || !player.hasEffect(SwampWandererMod.VISCOUS_ARMOR)) {
                continue;
            }
            if (!(player.getMainHandItem().getItem() == SwampWandererMod.BLOODSAND_BASTION.get())) {
                continue;
            }
            if (stack == null) {
                stack = new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get());
            }

            Vec3 playerPos = player.getPosition(partialTick);
            float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot);
            // Snap strictly vertical (90 deg to ground) trident X/Z directly into the player's live hand bone
            double[] handOff = HAND_OFFSETS.get(player.getId());
            double tx;
            double tz;
            if (handOff != null) {
                tx = playerPos.x + handOff[0];
                tz = playerPos.z + handOff[1];
            } else {
                double rad = Math.toRadians(yaw);
                double fwdX = -Math.sin(rad);
                double fwdZ = Math.cos(rad);
                double rightX = -fwdZ;
                double rightZ = fwdX;
                tx = playerPos.x + fwdX * 0.42 + rightX * -0.26;
                tz = playerPos.z + fwdZ * 0.42 + rightZ * -0.26;
            }
            // Model bottom pommel is at y = -13.696 px (-1.356 blocks below model center (8,8,8))
            double ty = playerPos.y + 1.356;

            int light = mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
            poseStack.pushPose();
            poseStack.translate(tx - camPos.x, ty - camPos.y, tz - camPos.z);
            // ONLY rotate around Y so the trident stands strictly 90 degrees perpendicular to the ground
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
            itemRenderer.renderStatic(
                stack,
                ItemDisplayContext.NONE,
                light,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                buffers,
                level,
                player.getId()
            );
            poseStack.popPose();
            rendered = true;
        }
        if (rendered) {
            buffers.endBatch();
        }
    }

    private static void addFresnelVertex(
        BufferBuilder buf,
        Matrix4f mat,
        float x,
        float y,
        float z,
        float vx,
        float vy,
        float vz,
        int r,
        int g,
        int b,
        float pulse
    ) {
        float invLen = Mth.invSqrt(x * x + y * y + z * z);
        float nx = x * invLen;
        float ny = y * invLen;
        float nz = z * invLen;
        float ndotv = Math.abs(nx * vx + ny * vy + nz * vz);
        float rim = (float) Math.pow(1.0f - Mth.clamp(ndotv, 0.0f, 1.0f), 2.1);
        int a = Mth.clamp(Math.round((14.0f + 92.0f * rim) * pulse), 8, 128);
        buf.addVertex(mat, x, y, z).setColor(r, g, b, a);
    }
}
