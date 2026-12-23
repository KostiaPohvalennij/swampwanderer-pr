package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.VineFangProjectileEntity;
import net.minecraft.client.Minecraft;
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
 * Renders both Twin Bog-Iron Fangs (right + left hand) from a single mainhand item,
 * matching Nightfall's single-item dual-dagger rendering.
 */
public class RenderTwinFangs extends RenderItemBase {
    private final ItemStack offhandFang = new ItemStack(SwampWandererMod.TWIN_BOG_IRON_FANGS_OFFHAND.get());

    public RenderTwinFangs(JsonElement jsonElement) {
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
        boolean hideRight = false;
        boolean hideLeft = false;
        if (holder != null && Minecraft.getInstance().level != null) {
            for (VineFangProjectileEntity p : Minecraft.getInstance().level.getEntitiesOfClass(
                    VineFangProjectileEntity.class, holder.getBoundingBox().inflate(48.0))) {
                if (p.getOwnerId() == holder.getId()) {
                    if (p.isLeftHand()) hideLeft = true;
                    else hideRight = true;
                }
            }
        }

        if (!hideRight) {
            OpenMatrix4f mainMat = getCorrectionMatrix(entitypatch, InteractionHand.MAIN_HAND, poses);
            poseStack.pushPose();
            MathUtils.mulStack(poseStack, mainMat);
            com.swampwanderer.item.WeaponTransformConfig.get().getWeapon("twin_bog_iron_fangs").rightHand.apply(poseStack);
            AnimationEditorRuntime.applyWeaponOverride(poseStack, "twin_bog_iron_fangs", entitypatch);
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
        }

        if (!hideLeft && (holder == null || holder.getOffhandItem().isEmpty())) {
            OpenMatrix4f offMat = getCorrectionMatrix(entitypatch, InteractionHand.OFF_HAND, poses);
            poseStack.pushPose();
            MathUtils.mulStack(poseStack, offMat);
            com.swampwanderer.item.WeaponTransformConfig.get().getWeapon("twin_bog_iron_fangs").leftHand.apply(poseStack);
            AnimationEditorRuntime.applyWeaponOverride(poseStack, "twin_bog_iron_fangs", InteractionHand.OFF_HAND, entitypatch);
            AnimationEditorRuntime.captureViewportWeapon(InteractionHand.OFF_HAND, this.offhandFang, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, poseStack);
            itemRenderer.renderStatic(
                this.offhandFang,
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
