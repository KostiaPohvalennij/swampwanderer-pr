package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.entity.VineFangProjectileEntity;
import com.swampwanderer.item.TwinBogIronFangsItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class TwinBogIronFangsRenderer extends GeoItemRenderer<TwinBogIronFangsItem> {
    public TwinBogIronFangsRenderer() {
        super((GeoModel) new DefaultedItemGeoModel(ResourceLocation.fromNamespaceAndPath("swampwanderer", "twin_bog_iron_fangs")));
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
        if (shouldHideHeldBlade(transformType, false)) {
            return;
        }
        super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
    }

    static boolean shouldHideHeldBlade(ItemDisplayContext ctx, boolean leftHand) {
        if (ctx != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
            && ctx != ItemDisplayContext.FIRST_PERSON_LEFT_HAND
            && ctx != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
            && ctx != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        int ownerId = mc.player.getId();
        for (VineFangProjectileEntity p : mc.level.getEntitiesOfClass(
                VineFangProjectileEntity.class, mc.player.getBoundingBox().inflate(48.0))) {
            if (p.getOwnerId() == ownerId && p.isLeftHand() == leftHand) {
                return true;
            }
        }
        return false;
    }
}
