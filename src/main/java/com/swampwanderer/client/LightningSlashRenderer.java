package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.LightningSlashProjectileEntity;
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
 * Renders LightningSlashProjectileEntity with the same dual fanned crescent geometry
 * as Iron's Spellbooks BloodSlashRenderer, recolored into emissive electric blue/white lightning.
 */
public class LightningSlashRenderer extends EntityRenderer<LightningSlashProjectileEntity> {
    private static final ResourceLocation TEX_SLASH =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/lightning_slash/lightning_slash.png");
    private static final ResourceLocation TEX_LARGE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/lightning_slash/lightning_slash_large.png");

    public LightningSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(
        LightningSlashProjectileEntity entity,
        float entityYaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource buffer,
        int packedLight
    ) {
        float age = entity.tickCount + partialTick;
        float lifeFrac = Mth.clamp(age / (float) LightningSlashProjectileEntity.MAX_LIFE_TICKS, 0.0f, 1.0f);
        float alpha = Mth.clamp(1.0f - Math.max(0.0f, (lifeFrac - 0.55f) / 0.45f), 0.0f, 1.0f);
        float scale = 1.25f + lifeFrac * 0.65f;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
        poseStack.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getRoll()));

        int a = (int) (alpha * 255.0f);
        // Primary fanned crescent (mirrors BloodSlashRenderer -15 Y / -10 Z)
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-15.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-10.0f));
        drawQuad(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEX_SLASH)), scale, 220, 245, 255, a);
        poseStack.popPose();

        // Secondary opposing fanned crescent (+15 Y / +10 Z)
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(15.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f));
        drawQuad(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEX_LARGE)), scale * 0.92f, 95, 200, 255, (int) (a * 0.85f));
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void drawQuad(PoseStack poseStack, VertexConsumer vc, float half, int r, int g, int b, int a) {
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
    public ResourceLocation getTextureLocation(LightningSlashProjectileEntity entity) {
        return TEX_SLASH;
    }
}
