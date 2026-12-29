package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.item.WeaponTransformConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import com.mojang.math.Axis;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Epic Fight renderer for Bloodsand Bastion:
 * - Applies live WeaponTransformConfig (F7 dev menu) offsets during normal combat.
 * - Flips the trident 180 deg along X during aiming and throwing so the 3-prong blade points strictly forward.
 * - During Viscous Armor, records the live MAIN_HAND bone offset so QuenRenderer plants the trident vertically.
 */
public class RenderBloodsandBastion extends RenderItemBase {
    private static final Logger LOGGER = LoggerFactory.getLogger(RenderBloodsandBastion.class);
    private static boolean loggedHandOffsetError = false;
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
        var original = entitypatch.getOriginal();
        if (original != null && BloodsandBastionClientHandler.isTridentThrown(original.getId())) {
            // Hide trident from hand while it is flying out on the slime tether
            return;
        }
        OpenMatrix4f mat = getCorrectionMatrix(entitypatch, hand, poses);
        poseStack.pushPose();
        MathUtils.mulStack(poseStack, mat);
        // When Viscous Armor shield is active, record the live MAIN_HAND bone offset in world space so
        // QuenRenderer plants the trident strictly upright (90 deg to ground) RIGHT THROUGH the player's hand!
        if (original != null && original.hasEffect(com.swampwanderer.SwampWandererMod.VISCOUS_ARMOR) && hand == InteractionHand.MAIN_HAND) {
            try {
                OpenMatrix4f modelMat = entitypatch.getModelMatrix(partialTicks);
                OpenMatrix4f worldHandMat = OpenMatrix4f.mul(modelMat, mat, null);
                // Negate X/Z to account for Epic Fight's 180-deg Y model matrix convention (was behind player's back)
                QuenRenderer.setHandOffset(original.getId(), -worldHandMat.m30, -worldHandMat.m32);
            } catch (Throwable t) {
                // Per-frame render guard: log once
                if (!loggedHandOffsetError) {
                    loggedHandOffsetError = true;
                    LOGGER.warn("[RenderBloodsandBastion] Failed to compute world hand matrix offset for Viscous Armor trident", t);
                }
            }
            poseStack.popPose();
            return;
        }
        WeaponTransformConfig.WeaponPairTransform pair = WeaponTransformConfig.get().getWeapon("bloodsand_bastion");
        (hand == InteractionHand.MAIN_HAND ? pair.rightHand : pair.leftHand).apply(poseStack);
        // Flip 180 deg during aim & throw so the 3-prong blade points forward
        if (original != null && hand == InteractionHand.MAIN_HAND
                && BloodsandBastionClientHandler.isPlayerAimingOrThrowing(original.getId())) {
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
        }
        ItemDisplayContext displayCtx = hand == InteractionHand.MAIN_HAND
            ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
            : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        itemRenderer.renderStatic(
            stack,
            displayCtx,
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
