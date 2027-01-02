package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.MatyushaEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Vanilla base renderer for Matyusha (no armor layer).
 * Supplies base texture and MatyushaGlowLayer to Epic Fight's PHumanoidRenderer.
 */
public class MatyushaRenderer extends HumanoidMobRenderer<MatyushaEntity, HumanoidModel<MatyushaEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/entity/matyusha.png");

    public MatyushaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.65f);
        this.addLayer(new MatyushaGlowLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(MatyushaEntity entity) {
        return TEXTURE;
    }
}
