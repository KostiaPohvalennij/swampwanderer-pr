package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.ProgressionScreen.Tab;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Adds progression tabs to Survival/Curios Inventory screens and binds a direct hotkey.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class InventoryTabsHandler {
    private static final String CURIOS_SCREEN_CLASS = "top.theillusivec4.curios.client.gui.CuriosScreen";

    public static final KeyMapping OPEN_PROGRESSION_KEY = new KeyMapping(
        "key.swampwanderer.progression",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_J,
        "key.categories.swampwanderer"
    );

    private InventoryTabsHandler() {}

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PROGRESSION_KEY);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        while (OPEN_PROGRESSION_KEY.consumeClick()) {
            if (mc.screen instanceof ProgressionScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new ProgressionScreen(Tab.PASSIVE));
            }
        }
    }

    @SubscribeEvent
    public static void onScreenInitPost(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof InventoryScreen || CURIOS_SCREEN_CLASS.equals(screen.getClass().getName())) {
            AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
            Minecraft mc = Minecraft.getInstance();
            event.addListener(new InventoryTabWidget(
                container::getGuiLeft,
                container::getGuiTop,
                2,
                -20,
                56,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.inventory"),
                true,
                0xFFB89B62,
                () -> {}
            ));
            event.addListener(new InventoryTabWidget(
                container::getGuiLeft,
                container::getGuiTop,
                60,
                -20,
                56,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.passive"),
                false,
                0xFFE05A5A,
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
            event.addListener(new InventoryTabWidget(
                container::getGuiLeft,
                container::getGuiTop,
                118,
                -20,
                56,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.active"),
                false,
                0xFF53C9A3,
                () -> mc.setScreen(new ProgressionScreen(Tab.ACTIVE))
            ));
        } else if (screen instanceof CreativeModeInventoryScreen creative) {
            Minecraft mc = Minecraft.getInstance();
            event.addListener(new InventoryTabWidget(
                () -> creative.getGuiLeft() + creative.getXSize(),
                creative::getGuiTop,
                4,
                4,
                68,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.progression_short"),
                false,
                0xFFC8A252,
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
        }
    }
}
