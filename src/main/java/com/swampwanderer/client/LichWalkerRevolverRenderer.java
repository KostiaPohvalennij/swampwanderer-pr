package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.LichWalkerRevolverItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class LichWalkerRevolverRenderer extends GeoItemRenderer<LichWalkerRevolverItem> {
    public LichWalkerRevolverRenderer() {
        super(new DefaultedItemGeoModel<>(
            ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_walker_revolver")
        ));
    }
}
