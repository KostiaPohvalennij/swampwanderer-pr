package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.item.WeaponTransformConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Epic Fight renderer for Bloodsand Bastion that applies live WeaponTransformConfig (F7 dev menu) offsets.
 */
public class RenderBloodsandBastion extends RenderItemBase {
    public RenderBloodsandBastion(JsonElement jsonElement) {
        super(jsonElement);
    }

    @Override
    public void renderItemInHand(
        ItemStack stack,
        LivingEntityPatch<?> entitypatch,
        InteractionHand hand,
        OpenMatrix4f[] poses,
        MultiBufferSource buffer,
        PoseStack poseStack,
        int packedLight,
        float partialTicks
    ) {
        OpenMatrix4f mat = getCorrectionMatrix(entitypatch, hand, poses);
        poseStack.pushPose();
        MathUtils.mulStack(poseStack, mat);
        WeaponTransformConfig.WeaponPairTransform pair = WeaponTransformConfig.get().getWeapon("bloodsand_bastion");
        (hand == InteractionHand.MAIN_HAND ? pair.rightHand : pair.leftHand).apply(poseStack);
        itemRenderer.renderStatic(
            stack,
            hand == InteractionHand.MAIN_HAND ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            packedLight,
            OverlayTexture.NO_OVERLAY,
            poseStack,
            buffer,
            null,
            0
        );
        poseStack.popPose();
    }
}
