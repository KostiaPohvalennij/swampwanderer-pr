package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.compat.EpicFightClientCompat;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.entity.VineFangProjectileEntity;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import com.swampwanderer.progression.ProgressionNetwork.ActivateQuenPayload;
import com.swampwanderer.progression.ProgressionNetwork.CastBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.CastWeaponAbilityPayload;
import com.swampwanderer.progression.ProgressionNetwork.DetachVineFangPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client keybindings, input polling (dodge, Quen, weapon ability, built-in spells, vine fang),
 * and client-state cleanup on server disconnect.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class CombatKeyHandler {
    public static final KeyMapping OPEN_PROGRESSION_KEY = new KeyMapping(
        "key.swampwanderer.progression",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_J,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping QUEN_KEY = new KeyMapping(
        "key.swampwanderer.quen",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_G,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping WEAPON_ABILITY_KEY = new KeyMapping(
        "key.swampwanderer.weapon_ability",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.MOUSE,
        GLFW.GLFW_MOUSE_BUTTON_4,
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

    private CombatKeyHandler() {}

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PROGRESSION_KEY);
        event.register(QUEN_KEY);
        event.register(WEAPON_ABILITY_KEY);
        event.register(CAST_BUILTIN_SPELL_KEY);
        event.register(CYCLE_BUILTIN_SPELL_KEY);
        for (KeyMapping km : SPELL_SLOT_KEYS) {
            event.register(km);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !EpicFightSkillBridge.isLoaded()) {
            return;
        }
        EpicFightClientCompat.pollClientDodgeInput();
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
        while (QUEN_KEY.consumeClick()) {
            if (mc.screen == null) {
                PacketDistributor.sendToServer(new ActivateQuenPayload());
            }
        }
        if (mc.screen == null) {
            VineFangProjectileEntity.clientSteerZ =
                (mc.options.keyUp.isDown() ? 1.0f : 0.0f) - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
            VineFangProjectileEntity.clientSteerX =
                (mc.options.keyLeft.isDown() ? 1.0f : 0.0f) - (mc.options.keyRight.isDown() ? 1.0f : 0.0f);
        } else {
            VineFangProjectileEntity.clientSteerZ = 0.0f;
            VineFangProjectileEntity.clientSteerX = 0.0f;
        }
        if (mc.screen == null && mc.options.keyAttack.isDown()) {
            for (VineFangProjectileEntity p : mc.level.getEntitiesOfClass(
                    VineFangProjectileEntity.class, mc.player.getBoundingBox().inflate(48.0))) {
                if (p.getOwnerId() == mc.player.getId()) {
                    mc.player.stopUsingItem();
                    PacketDistributor.sendToServer(new DetachVineFangPayload());
                    break;
                }
            }
        }
        while (WEAPON_ABILITY_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && (mc.player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
                    || mc.player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem)) {
                PacketDistributor.sendToServer(new CastWeaponAbilityPayload());
            }
        }
        while (CYCLE_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && ProgressionClientState.getUnlockedSpellSlotCount() > 0) {
                mc.setScreen(new SpellRadialScreen(InventoryHudOverlay.getSpellsById()));
            }
        }
        while (CAST_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()) {
                int slot = ProgressionClientState.getSelectedSpellSlot();
                if (ProgressionClientState.getEquippedSpellInSlot(slot) != null) {
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(slot));
                }
            }
        }
        for (int i = 0; i < SPELL_SLOT_KEYS.length; i++) {
            while (SPELL_SLOT_KEYS[i].consumeClick()) {
                if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                    && i < ProgressionClientState.getUnlockedSpellSlotCount()
                    && ProgressionClientState.getEquippedSpellInSlot(i) != null) {
                    ProgressionClientState.setSelectedSpellSlotLocal(i);
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(i));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ProgressionClientState.reset();
        InventoryHudOverlay.resetCaches();
        InventoryTabsHandler.setCraftingMode(false);
    }
}
