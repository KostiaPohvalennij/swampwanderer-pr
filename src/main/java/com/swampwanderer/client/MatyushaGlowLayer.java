package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.MatyushaEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Emissive eyes/glowmask layer for Matyusha, matched by Epic Fight's PatchedEyesLayer.
 */
public class MatyushaGlowLayer<E extends MatyushaEntity> extends EyesLayer<E, HumanoidModel<E>> {
    public static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(
        SwampWandererMod.MODID, "textures/entity/matyusha_glowmask.png"
    );

    public MatyushaGlowLayer(RenderLayerParent<E, HumanoidModel<E>> parent) {
        super(parent);
    }

    @Override
    public RenderType renderType() {
        return RenderType.eyes(GLOW);
    }
}
