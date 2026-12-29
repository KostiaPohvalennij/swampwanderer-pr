package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.JudgementCutEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders the DMC5-inspired Lightning Judgement Cut dome:
 * rapidly spinning intersecting electric slash planes that compress and burst outward.
 */
public class JudgementCutRenderer extends EntityRenderer<JudgementCutEntity> {
    private static final ResourceLocation TEX_SLASH =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/lightning_slash/lightning_slash.png");
    private static final ResourceLocation TEX_LARGE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/lightning_slash/lightning_slash_large.png");

    private static final float[][] PLANE_ANGLES = {
        {  0f,   0f,   0f},
        { 58f,  24f,  15f},
        {-52f,  70f, -20f},
        { 32f, 128f,  45f},
        {-74f, 160f,  60f},
        { 18f,  45f, -72f},
        {-36f, -65f,  84f},
    };

    public JudgementCutRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(
        JudgementCutEntity entity,
        float entityYaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource buffer,
        int packedLight
    ) {
        float age = entity.tickCount + partialTick;
        float det = (float) JudgementCutEntity.DETONATE_TICK;
        float total = (float) JudgementCutEntity.TOTAL_TICKS;

        float radius;
        float alpha;
        if (age < det) {
            float p = Mth.clamp(age / det, 0.0f, 1.0f);
            radius = 1.65f + (float) Math.sin(p * Math.PI) * 0.45f;
            alpha = 0.72f + 0.28f * (float) Math.abs(Math.sin(age * 1.3f));
        } else {
            float p = Mth.clamp((age - det) / Math.max(1.0f, total - det), 0.0f, 1.0f);
            radius = 1.85f + p * 1.65f;
            alpha = 1.0f - p;
        }
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        if (a <= 4) {
            return;
        }

        poseStack.pushPose();
        // Two sequential passes so non-fixed BufferSource never interleaves/closes an active VertexConsumer
        for (int pass = 0; pass < 2; pass++) {
            boolean brightPass = (pass == 0);
            VertexConsumer vc = buffer.getBuffer(
                RenderType.entityTranslucentEmissive(brightPass ? TEX_SLASH : TEX_LARGE)
            );
            for (int i = 0; i < PLANE_ANGLES.length; i++) {
                boolean bright = (i % 2 == 0);
                if (bright != brightPass) {
                    continue;
                }
                float[] ang = PLANE_ANGLES[i];
                float spin = age * (28.0f + i * 9.0f) * (bright ? 1.0f : -1.0f);
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees(ang[1] + spin));
                poseStack.mulPose(Axis.XP.rotationDegrees(ang[0] + spin * 0.35f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(ang[2] + spin * 0.5f));
                int r = bright ? 210 : 75;
                int g = bright ? 245 : 195;
                int b = 255;
                float half = radius * (bright ? 1.0f : 0.90f);
                drawPlane(poseStack, vc, half, r, g, b, a);
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    private static void drawPlane(PoseStack poseStack, VertexConsumer vc, float half, int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        vc.addVertex(m, -half, 0.0f, -half).setColor(r, g, b, a).setUv(0.0f, 1.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vc.addVertex(m, half, 0.0f, -half).setColor(r, g, b, a).setUv(1.0f, 1.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vc.addVertex(m, half, 0.0f, half).setColor(r, g, b, a).setUv(1.0f, 0.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vc.addVertex(m, -half, 0.0f, half).setColor(r, g, b, a).setUv(0.0f, 0.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    @Override
    public ResourceLocation getTextureLocation(JudgementCutEntity entity) {
        return TEX_SLASH;
    }
}
