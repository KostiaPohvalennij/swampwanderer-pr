package com.swampwanderer.classes;

import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

/**
 * Server-safe ally detection supporting vanilla teams, tamed pets, and optional FTB Teams via reflection.
 */
public final class ClassAllyHelper {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ClassAllyHelper.class);
    private static final java.util.Set<String> LOGGED_ERRORS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean ftbChecked = false;
    private static Method ftbApiMethod = null;
    private static Method ftbManagerMethod = null;
    private static Method ftbSameTeamMethod = null;

    private ClassAllyHelper() {}

    public static boolean isAlly(ServerPlayer source, LivingEntity candidate) {
        if (source == null || candidate == null || !candidate.isAlive()) {
            return false;
        }
        if (source == candidate) {
            return true;
        }
        if (candidate instanceof ServerPlayer otherSp
            && com.swampwanderer.combat.PvpDuelSystem.areInDuel(source.getUUID(), otherSp.getUUID())) {
            return false;
        }
        if (source.isAlliedTo(candidate)) {
            return true;
        }
        if (candidate instanceof TamableAnimal pet && pet.isTame() && pet.getOwner() != null) {
            if (pet.getOwner() == source) {
                return true;
            }
            if (pet.getOwner() instanceof ServerPlayer ownerPlayer) {
                return arePlayersInSameFtbTeam(source.getUUID(), ownerPlayer.getUUID());
            }
        }
        if (candidate instanceof Player other) {
            return arePlayersInSameFtbTeam(source.getUUID(), other.getUUID());
        }
        return false;
    }

    private static boolean arePlayersInSameFtbTeam(UUID a, UUID b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        if (!ftbChecked) {
            ftbChecked = true;
            try {
                Class<?> apiCls = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
                ftbApiMethod = apiCls.getMethod("api");
                Object api = ftbApiMethod.invoke(null);
                ftbManagerMethod = api.getClass().getMethod("getManager");
                Object manager = ftbManagerMethod.invoke(api);
                ftbSameTeamMethod = manager.getClass().getMethod("arePlayersInSameTeam", UUID.class, UUID.class);
            } catch (ClassNotFoundException e) {
                ftbApiMethod = null;
                ftbManagerMethod = null;
                ftbSameTeamMethod = null;
            } catch (Throwable t) {
                if (LOGGED_ERRORS.add("ftbInit")) {
                    LOGGER.warn("[ClassAllyHelper] Failed to bind FTB Teams reflection API", t);
                }
                ftbApiMethod = null;
                ftbManagerMethod = null;
                ftbSameTeamMethod = null;
            }
        }
        if (ftbApiMethod == null || ftbManagerMethod == null || ftbSameTeamMethod == null) {
            return false;
        }
        try {
            Object api = ftbApiMethod.invoke(null);
            Object manager = ftbManagerMethod.invoke(api);
            Object result = ftbSameTeamMethod.invoke(manager, a, b);
            return Boolean.TRUE.equals(result);
        } catch (Throwable t) {
            if (LOGGED_ERRORS.add("ftbQuery")) {
                LOGGER.warn("[ClassAllyHelper] Failed to query FTB Teams membership", t);
            }
            return false;
        }
    }
}
