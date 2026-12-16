package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.LichBlackKatanaItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class LichBlackKatanaRenderer extends GeoItemRenderer<LichBlackKatanaItem> {
    public LichBlackKatanaRenderer() {
        super(new DefaultedItemGeoModel<>(
            ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_black_katana")
        ));
    }
}
