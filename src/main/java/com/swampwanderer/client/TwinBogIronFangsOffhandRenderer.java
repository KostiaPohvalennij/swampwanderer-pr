package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class TwinBogIronFangsOffhandRenderer extends GeoItemRenderer<TwinBogIronFangsOffhandItem> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath("swampwanderer", "geo/item/twin_bog_iron_fangs_offhand.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/item/twin_bog_iron_fangs.png");
    private static final ResourceLocation ANIM = ResourceLocation.fromNamespaceAndPath("swampwanderer", "animations/item/twin_bog_iron_fangs.animation.json");

    public TwinBogIronFangsOffhandRenderer() {
        super((GeoModel) new GeoModel<TwinBogIronFangsOffhandItem>() {
            @Override
            public ResourceLocation getModelResource(TwinBogIronFangsOffhandItem animatable) {
                return MODEL;
            }

            @Override
            public ResourceLocation getTextureResource(TwinBogIronFangsOffhandItem animatable) {
                return TEXTURE;
            }

            @Override
            public ResourceLocation getAnimationResource(TwinBogIronFangsOffhandItem animatable) {
                return ANIM;
            }
        });
    }

    @Override
    public void renderByItem(
        ItemStack stack,
        ItemDisplayContext transformType,
        PoseStack poseStack,
        MultiBufferSource bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        if (TwinBogIronFangsRenderer.shouldHideHeldBlade(transformType, true)) {
            return;
        }
        super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
    }
}
