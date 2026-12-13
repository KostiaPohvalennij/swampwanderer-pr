package com.swampwanderer.progression;

import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Holds the server-authoritative progression configuration and applies updates across online players.
 */
public final class ProgressionConfigManager {
    private static final ProgressionConfig ACTIVE_CONFIG = new ProgressionConfig();

    private ProgressionConfigManager() {}

    public static ProgressionConfig get() {
        return ACTIVE_CONFIG;
    }

    public static void load() {
        ACTIVE_CONFIG.loadFromDisk();
    }

    public static void applyAndSyncAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        ACTIVE_CONFIG.saveToDisk();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            applyToPlayer(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    public static void applyToPlayer(ServerPlayer player) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        data.applyAttributes(player, ACTIVE_CONFIG);
        EpicFightSkillBridge.applyConfigToPlayer(player, ACTIVE_CONFIG);
        IronsSpellbooksCompat.applyConfigToPlayer(player, ACTIVE_CONFIG);
        IronsSpellbooksCompat.syncMana(player);
    }
}
