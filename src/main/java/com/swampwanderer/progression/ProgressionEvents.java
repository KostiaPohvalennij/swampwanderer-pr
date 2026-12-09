package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightSkillBridge;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Loads progression config on startup and reapplies stats/skills across player lifecycle events.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ProgressionEvents {
    private ProgressionEvents() {}

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ProgressionConfigManager.load();
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EpicFightSkillBridge.tickCoexistingSkills(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        EpicFightSkillBridge.clearPlayerAuxContainers(event.getEntity().getUUID());
    }
}
