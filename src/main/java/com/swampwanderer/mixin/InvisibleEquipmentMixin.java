package com.swampwanderer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.client.InvisibilityRenderHelper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.layer.PatchedItemInHandLayer;
import yesman.epicfight.client.renderer.patched.layer.WearableItemLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Hides worn armor and held weapons when a player is invisible (both vanilla and Epic Fight renderers).
 */
public final class InvisibleEquipmentMixin {

    @Mixin(HumanoidArmorLayer.class)
    public static abstract class VanillaArmorMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {
        @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
        private void swampwanderer$hideArmor(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
            if (InvisibilityRenderHelper.shouldHideEquipment(entity)) {
                ci.cancel();
            }
        }
    }

    @Mixin(ItemInHandLayer.class)
    public static abstract class VanillaHandItemMixin<T extends LivingEntity> {
        @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
        private void swampwanderer$hideHeldItems(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
            if (InvisibilityRenderHelper.shouldHideEquipment(entity)) {
                ci.cancel();
            }
        }
    }

    @Mixin(value = WearableItemLayer.class, remap = false)
    public static abstract class EpicFightArmorMixin {
        @Inject(method = "renderLayer(Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I[Lyesman/epicfight/api/utils/math/OpenMatrix4f;FFFF)V", at = @At("HEAD"), cancellable = true)
        private void swampwanderer$hideEfArmor(LivingEntityPatch<?> patch, LivingEntity entity, HumanoidArmorLayer<?, ?, ?> vanillaLayer, PoseStack poseStack, MultiBufferSource buffer, int packedLight, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partialTicks, CallbackInfo ci) {
            if (InvisibilityRenderHelper.shouldHideEquipment(entity)) {
                ci.cancel();
            }
        }
    }

    @Mixin(value = PatchedItemInHandLayer.class, remap = false)
    public static abstract class EpicFightHandItemMixin {
        @Inject(method = "renderLayer(Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/layers/RenderLayer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I[Lyesman/epicfight/api/utils/math/OpenMatrix4f;FFFF)V", at = @At("HEAD"), cancellable = true)
        private void swampwanderer$hideEfHeldItems(LivingEntityPatch<?> patch, LivingEntity entity, RenderLayer<?, ?> vanillaLayer, PoseStack poseStack, MultiBufferSource buffer, int packedLight, OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partialTicks, CallbackInfo ci) {
            if (InvisibilityRenderHelper.shouldHideEquipment(entity)) {
                ci.cancel();
            }
        }
    }
}
