package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassActiveSkillsHandler;
import com.swampwanderer.progression.ProgressionCombatHudPayloads.ActivateClassSkillPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Registers and handles the 2 conflict-free active class perk keybindings:
 * - C: Special Class Skill (Lv 35) — Berserk "Лють", Tank "Виклик"
 * - N: Final Class Skill (Lv 50) — Tank "Бастіон", Elem Mage "Перевантаження", Healer "Друге дихання", Alchemist "Філософський камінь"
 */
public final class ClassClientKeyHandler {
    public static final KeyMapping CLASS_SPECIAL_KEY = new KeyMapping(
        "key.swampwanderer.class_special",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_C,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CLASS_FINAL_KEY = new KeyMapping(
        "key.swampwanderer.class_final",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_N,
        "key.categories.swampwanderer"
    );

    private ClassClientKeyHandler() {}

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        private ModEvents() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(CLASS_SPECIAL_KEY);
            event.register(CLASS_FINAL_KEY);
        }
    }

    @EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {}

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            while (CLASS_SPECIAL_KEY.consumeClick()) {
                PacketDistributor.sendToServer(new ActivateClassSkillPayload(ClassActiveSkillsHandler.SLOT_SPECIAL_35));
            }
            while (CLASS_FINAL_KEY.consumeClick()) {
                PacketDistributor.sendToServer(new ActivateClassSkillPayload(ClassActiveSkillsHandler.SLOT_FINAL_50));
            }
        }
    }
}
