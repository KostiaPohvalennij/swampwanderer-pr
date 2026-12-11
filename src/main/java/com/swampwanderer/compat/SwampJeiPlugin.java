package com.swampwanderer.compat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.InventoryTabsHandler;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

/**
 * Hides the JEI overlay on the default Inventory tab while keeping it visible on the Crafting tab
 * and all workstation screens (Crafting Table, Furnace, Anvil, etc.).
 */
@JeiPlugin
public class SwampJeiPlugin implements IModPlugin {
    private static final ResourceLocation ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(InventoryScreen.class, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(InventoryScreen screen) {
                if (!InventoryTabsHandler.isCraftingMode()) {
                    return List.of(new Rect2i(0, 0, screen.width, screen.height));
                }
                return List.of();
            }
        });
    }
}
