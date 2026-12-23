package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.item.WeaponTransformConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.ex_cap.data.Moveset;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderKatana;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCapability;

/**
 * Wraps Epic Fight's RenderKatana to:
 * 1) expose whether Chimera Yamato is currently sheathed (model swap to hide lightning),
 * 2) apply live WeaponTransformConfig (F7 dev menu) offsets to the blade only.
 */
public class RenderChimeraYamato extends RenderKatana {
    public static boolean RENDERING_SHEATHED = false;

    public RenderChimeraYamato(JsonElement jsonElement) {
        super(jsonElement);
    }

    public static boolean isEntitySheathed(LivingEntityPatch<?> entitypatch, InteractionHand hand) {
        if (entitypatch == null) {
            return false;
        }
        CapabilityItem cap = entitypatch.getHoldingItemCapability(hand);
        return cap != null && cap.getStyle(entitypatch) == CapabilityItem.Styles.SHEATH;
    }

    public static boolean isLivingSheathed(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
        return patch != null && isEntitySheathed(patch, InteractionHand.MAIN_HAND);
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
        boolean prev = RENDERING_SHEATHED;
        RENDERING_SHEATHED = isEntitySheathed(entitypatch, hand);
        try {
            InteractionHand oppHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            OpenMatrix4f bladeMat = getCorrectionMatrix(entitypatch, hand, poses);
            poseStack.pushPose();
            MathUtils.mulStack(poseStack, bladeMat);
            WeaponTransformConfig.WeaponPairTransform pair = WeaponTransformConfig.get().getWeapon("chimera_yamato");
            (hand == InteractionHand.MAIN_HAND ? pair.rightHand : pair.leftHand).apply(poseStack);
            AnimationEditorRuntime.applyWeaponOverride(poseStack, "chimera_yamato", entitypatch);
            AnimationEditorRuntime.captureViewportWeapon(hand, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, poseStack);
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

            CapabilityItem cap = entitypatch.getHoldingItemCapability(hand);
            if (cap instanceof WeaponCapability wc) {
                Moveset moveset = wc.getCurrentSet(entitypatch);
                if (moveset != null && moveset.shouldRenderSheath().test(entitypatch)) {
                    OpenMatrix4f sheathMat = getCorrectionMatrix(entitypatch, oppHand, poses);
                    poseStack.pushPose();
                    MathUtils.mulStack(poseStack, sheathMat);
                    itemRenderer.renderStatic(
                        this.getSheathStack(),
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
            }
        } finally {
            RENDERING_SHEATHED = prev;
        }
    }
}
