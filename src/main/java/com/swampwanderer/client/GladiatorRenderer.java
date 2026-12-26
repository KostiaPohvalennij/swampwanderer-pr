package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.GladiatorEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders the Gladiator miniboss wearing the real Gladiator T1 3D armor set
 * and dual Gladiator Twin Hatchets.
 */
public class GladiatorRenderer extends HumanoidMobRenderer<GladiatorEntity, HumanoidModel<GladiatorEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/gladiator.png");

    public GladiatorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        this.addLayer(new HumanoidArmorLayer<>(
            this,
            new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
            ctx.getModelManager()
        ));
    }

    @Override
    public ResourceLocation getTextureLocation(GladiatorEntity entity) {
        return TEXTURE;
    }
}
