package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.item.HiveCrookItem;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Client event dispatcher & keymapping facade for the FTB Inventory/Crafting tabs,
 * Lich Katana / God-of-War dodge input, and symmetric HP/Mana/spell HUD bars.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class InventoryTabsHandler {
    public static final KeyMapping OPEN_PROGRESSION_KEY = new KeyMapping(
        "key.swampwanderer.progression",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_J,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping OPEN_WEAPON_POS_DEV_KEY = new KeyMapping(
        "key.swampwanderer.weapon_pos_dev",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F7,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping OPEN_DEV_CONFIG_KEY = new KeyMapping(
        "key.swampwanderer.dev_config",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F8,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping WEAPON_ABILITY_KEY = new KeyMapping(
        "key.swampwanderer.weapon_ability",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.MOUSE,
        GLFW.GLFW_MOUSE_BUTTON_4,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping BACKSTAB_STRIKE_KEY = new KeyMapping(
        "key.swampwanderer.katana_backstab",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.MOUSE,
        GLFW.GLFW_MOUSE_BUTTON_5,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CAST_BUILTIN_SPELL_KEY = new KeyMapping(
        "key.swampwanderer.cast_slot",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_V,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CYCLE_BUILTIN_SPELL_KEY = new KeyMapping(
        "key.swampwanderer.cycle_slot",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_B,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping[] SPELL_SLOT_KEYS = new KeyMapping[8];
    static {
        for (int i = 0; i < SPELL_SLOT_KEYS.length; i++) {
            SPELL_SLOT_KEYS[i] = new KeyMapping(
                "key.swampwanderer.spell_slot_" + (i + 1),
                KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(),
                "key.categories.swampwanderer"
            );
        }
    }

    static final ResourceLocation ATTR_EF_STAMINA =
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina");
    static final ResourceLocation ATTR_ISS_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");
    static final ResourceLocation ATTR_ISS_SPELL_POWER =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power");
    static final ResourceLocation ATTR_APOTHIC_LIFESTEAL =
        ResourceLocation.fromNamespaceAndPath("apothic_attributes", "life_steal");

    private static final Map<ResourceLocation, Optional<Holder.Reference<Attribute>>> ATTR_HOLDER_CACHE =
        new ConcurrentHashMap<>();
    private static Map<ResourceLocation, MagicSpellView> cachedSpellsById = Map.of();
    private static int selectedHiveCrookSpell = 0;

    private InventoryTabsHandler() {}

    static Optional<Holder.Reference<Attribute>> cachedAttr(ResourceLocation id) {
        return ATTR_HOLDER_CACHE.computeIfAbsent(id, BuiltInRegistries.ATTRIBUTE::getHolder);
    }

    static Map<ResourceLocation, MagicSpellView> getSpellsById() {
        if (cachedSpellsById.isEmpty() && IronsSpellbooksCompat.isLoaded()) {
            Map<ResourceLocation, MagicSpellView> map = new HashMap<>();
            for (MagicSpellView view : IronsSpellbooksCompat.listMagicSpells()) {
                map.put(view.id(), view);
            }
            cachedSpellsById = Map.copyOf(map);
        }
        return cachedSpellsById;
    }

    static boolean isHoldingHiveCrook(Minecraft mc) {
        return mc.player != null
            && (mc.player.getMainHandItem().getItem() instanceof HiveCrookItem
                || mc.player.getOffhandItem().getItem() instanceof HiveCrookItem);
    }

    static ItemStack getHeldGenericIronsStaff(Minecraft mc) {
        if (mc.player == null) {
            return ItemStack.EMPTY;
        }
        if (IronsSpellbooksCompat.isGenericIronsStaff(mc.player.getMainHandItem())) {
            return mc.player.getMainHandItem();
        }
        if (IronsSpellbooksCompat.isGenericIronsStaff(mc.player.getOffhandItem())) {
            return mc.player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    static String shortKeyLabel(KeyMapping km) {
        String keyLbl = km.getTranslatedKeyMessage().getString();
        if (keyLbl.length() > 4) {
            keyLbl = keyLbl.replace("Mouse Button ", "M").replace("Button ", "M");
        }
        if (keyLbl.length() > 5) {
            keyLbl = keyLbl.substring(0, 5);
        }
        return keyLbl;
    }

    public static byte getClientVineFangHiddenMask(int entityId) {
        return ClientWeaponAndSpellHotkeys.getClientVineFangHiddenMask(entityId);
    }

    public static float getShadowStepMoveYaw(float fallback) {
        return LichKatanaClientInput.getShadowStepMoveYaw(fallback);
    }

    public static void setShadowStepMoveYaw(float yaw) {
        LichKatanaClientInput.setShadowStepMoveYaw(yaw);
    }

    public static float computeRawCameraMoveYaw(Minecraft mc, float fallbackIfNoKeys) {
        return LichKatanaClientInput.computeRawCameraMoveYaw(mc, fallbackIfNoKeys);
    }

    public static boolean isCraftingMode() {
        return InventoryFtbLayoutPanel.craftingMode;
    }

    public static void setCraftingMode(boolean crafting) {
        InventoryFtbLayoutPanel.craftingMode = crafting;
    }

    public static int getSelectedHiveCrookSpell() {
        return selectedHiveCrookSpell;
    }

    public static void setSelectedHiveCrookSpell(int idx) {
        int n = IronsSpellbooksCompat.HIVE_CROOK_SPELLS.size();
        selectedHiveCrookSpell = (n > 0) ? Math.max(0, Math.min(n - 1, idx)) : 0;
    }

    public static boolean isLichRevolverStanceHeld() {
        return LichKatanaClientInput.isLichRevolverStanceHeld();
    }

    public static float getAimYaw(Minecraft mc) {
        return LichKatanaClientInput.getAimYaw(mc);
    }

    public static void notifyCritHit(boolean backstab, float multiplier) {
        HudBarsAndIndicatorsRenderer.notifyCritHit(backstab, multiplier);
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PROGRESSION_KEY);
        event.register(OPEN_WEAPON_POS_DEV_KEY);
        event.register(OPEN_DEV_CONFIG_KEY);
        event.register(WEAPON_ABILITY_KEY);
        event.register(BACKSTAB_STRIKE_KEY);
        event.register(CAST_BUILTIN_SPELL_KEY);
        event.register(CYCLE_BUILTIN_SPELL_KEY);
        for (KeyMapping km : SPELL_SLOT_KEYS) {
            event.register(km);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        LichKatanaClientInput.onMovementInput(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        LichKatanaClientInput.onInteractionKey(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        LichKatanaClientInput.onClientTickPre(event);
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        LichKatanaClientInput.onMouseScroll(event);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientWeaponAndSpellHotkeys.onClientTick(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenInitPost(ScreenEvent.Init.Post event) {
        InventoryFtbLayoutPanel.onScreenInitPost(event);
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        InventoryFtbLayoutPanel.onScreenRenderPre(event);
    }

    @SubscribeEvent
    public static void onContainerBackground(ContainerScreenEvent.Render.Background event) {
        InventoryFtbLayoutPanel.onContainerBackground(event);
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        InventoryStatsAndInteraction.onScreenRenderPost(event);
    }

    @SubscribeEvent
    public static void onScreenMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        InventoryStatsAndInteraction.onScreenMousePressed(event);
    }

    @SubscribeEvent
    public static void onScreenMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        InventoryStatsAndInteraction.onScreenMouseDragged(event);
    }

    @SubscribeEvent
    public static void onScreenMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        InventoryStatsAndInteraction.onScreenMouseReleased();
    }

    @SubscribeEvent
    public static void onScreenKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        InventoryStatsAndInteraction.onScreenKeyPressed(event);
    }

    @SubscribeEvent
    public static void onScreenMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        InventoryStatsAndInteraction.onScreenMouseScrolled(event);
    }

    @SubscribeEvent
    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        HudBarsAndIndicatorsRenderer.onRenderGuiPre(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        HudBarsAndIndicatorsRenderer.onRenderGuiLayerPre(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderChatLayerPre(RenderGuiLayerEvent.Pre event) {
        HudBarsAndIndicatorsRenderer.onRenderChatLayerPre(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiLayerPost(RenderGuiLayerEvent.Post event) {
        HudBarsAndIndicatorsRenderer.onRenderGuiLayerPost(event);
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        HudBarsAndIndicatorsRenderer.onRenderHud(event);
    }
}
