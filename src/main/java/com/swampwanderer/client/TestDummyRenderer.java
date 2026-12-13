package com.swampwanderer.client;

import com.swampwanderer.entity.TestDummyEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders stationary test dummy mobs using the standard Steve player model.
 */
public class TestDummyRenderer extends MobRenderer<TestDummyEntity, PlayerModel<TestDummyEntity>> {
    private static final ResourceLocation STEVE_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");

    public TestDummyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(TestDummyEntity entity) {
        return STEVE_TEXTURE;
    }
}
