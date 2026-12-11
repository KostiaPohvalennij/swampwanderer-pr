package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/**
 * Renders a smooth, larger translucent red Quen-style spherical barrier around players with QUEN_SHIELD.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class QuenRenderer {
    private static final ResourceLocation WHITE_TEX =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/misc/white.png");

    private QuenRenderer() {}

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        if (player == null || !player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float time = (player.tickCount + event.getPartialTick()) * 0.045f;
        float pulse = 0.88f + 0.12f * Mth.sin(time * 2.5f);
        float radius = 1.48f + 0.03f * Mth.sin(time * 2.0f);

        poseStack.pushPose();
        poseStack.translate(0.0f, player.getBbHeight() * 0.52f, 0.0f);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
        Matrix4f mat = poseStack.last().pose();

        int stacks = 18;
        int slices = 28;
        int alpha = Math.round(72 * pulse);
        int r = 230;
        int g = 48;
        int b = 42;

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

                addVertex(vc, mat, x00, y0, z00, r, g, b, alpha);
                addVertex(vc, mat, x10, y1, z10, r, g, b, alpha);
                addVertex(vc, mat, x11, y1, z11, r, g, b, alpha);
                addVertex(vc, mat, x01, y0, z01, r, g, b, alpha);
            }
        }

        poseStack.popPose();
    }

    private static void addVertex(
        VertexConsumer vc,
        Matrix4f mat,
        float x,
        float y,
        float z,
        int r,
        int g,
        int b,
        int a
    ) {
        float invLen = Mth.invSqrt(x * x + y * y + z * z);
        vc.addVertex(mat, x, y, z)
            .setColor(r, g, b, a)
            .setUv(0.5f, 0.5f)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(0x00F000F0)
            .setNormal(x * invLen, y * invLen, z * invLen);
    }
}
