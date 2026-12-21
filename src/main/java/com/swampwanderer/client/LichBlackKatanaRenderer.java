package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.LichBlackKatanaItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public class LichBlackKatanaRenderer extends GeoItemRenderer<LichBlackKatanaItem> {
    private static final ResourceLocation RUNES_GLOW_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        SwampWandererMod.MODID,
        "textures/item/lich_black_katana_runes_glowmask.png"
    );

    public LichBlackKatanaRenderer() {
        super(new DefaultedItemGeoModel<>(
            ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_black_katana")
        ));
        addRenderLayer(new QuenRuneGlowLayer(this));
    }

    private static final class QuenRuneGlowLayer extends GeoRenderLayer<LichBlackKatanaItem> {
        private QuenRuneGlowLayer(LichBlackKatanaRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(
            PoseStack poseStack,
            LichBlackKatanaItem animatable,
            BakedGeoModel bakedModel,
            RenderType renderType,
            MultiBufferSource bufferSource,
            VertexConsumer buffer,
            float partialTick,
            int packedLight,
            int packedOverlay
        ) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !mc.player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
                return;
            }
            if (getRenderer() instanceof LichBlackKatanaRenderer katanaRenderer
                    && katanaRenderer.renderPerspective == ItemDisplayContext.GUI) {
                return;
            }
            RenderType glowType = RenderType.eyes(RUNES_GLOW_TEXTURE);
            getRenderer().reRender(
                bakedModel,
                poseStack,
                bufferSource,
                animatable,
                glowType,
                bufferSource.getBuffer(glowType),
                partialTick,
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                0xFFFFFFFF
            );
        }
    }
}
