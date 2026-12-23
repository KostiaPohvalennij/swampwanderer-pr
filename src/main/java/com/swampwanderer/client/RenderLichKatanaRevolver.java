package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Renders Lich's Black Katana in the right hand and Lich Walker's Revolver in the left hand
 * from a single mainhand item.
 */
public class RenderLichKatanaRevolver extends RenderItemBase {
    private final ItemStack offhandRevolver = new ItemStack(SwampWandererMod.LICH_WALKER_REVOLVER.get());

    public RenderLichKatanaRevolver(JsonElement jsonElement) {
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
        if (hand != InteractionHand.MAIN_HAND) {
            return;
        }
        LivingEntity holder = entitypatch.getOriginal();

        OpenMatrix4f mainMat = getCorrectionMatrix(entitypatch, InteractionHand.MAIN_HAND, poses);
        poseStack.pushPose();
        MathUtils.mulStack(poseStack, mainMat);
        com.swampwanderer.item.WeaponTransformConfig.get().getWeapon("lich_black_katana").rightHand.apply(poseStack);
        AnimationEditorRuntime.applyWeaponOverride(poseStack, "lich_black_katana", entitypatch);
        AnimationEditorRuntime.captureViewportWeapon(InteractionHand.MAIN_HAND, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, poseStack);
        itemRenderer.renderStatic(
            stack,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
            packedLight,
            OverlayTexture.NO_OVERLAY,
            poseStack,
            buffer,
            null,
            0
        );
        poseStack.popPose();

        if (holder == null || holder.getOffhandItem().isEmpty()) {
            OpenMatrix4f offMat = getCorrectionMatrix(entitypatch, InteractionHand.OFF_HAND, poses);
            poseStack.pushPose();
            MathUtils.mulStack(poseStack, offMat);
            com.swampwanderer.item.WeaponTransformConfig.get().getWeapon("lich_walker_revolver").leftHand.apply(poseStack);
            AnimationEditorRuntime.applyWeaponOverride(poseStack, "lich_black_katana", InteractionHand.OFF_HAND, entitypatch);
            AnimationEditorRuntime.captureViewportWeapon(InteractionHand.OFF_HAND, this.offhandRevolver, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, poseStack);
            itemRenderer.renderStatic(
                this.offhandRevolver,
                ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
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
}
