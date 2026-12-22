package com.swampwanderer.client;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderKatana;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

/**
 * Wraps Epic Fight's RenderKatana to expose whether Chimera Yamato is currently sheathed
 * so the item model swaps to chimera_yamato_sheathed (no lightning poking through the saya).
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
            super.renderItemInHand(stack, entitypatch, hand, poses, buffer, poseStack, packedLight, partialTicks);
        } finally {
            RENDERING_SHEATHED = prev;
        }
    }
}
