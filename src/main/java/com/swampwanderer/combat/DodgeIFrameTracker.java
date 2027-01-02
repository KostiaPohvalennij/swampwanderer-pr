package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Controls invulnerability frames (i-frames) for steps and rolls:
 * - Grants i-frames ONLY for the first few ticks (default 3 ticks = 0.15s; +light armor bonus).
 * - Requires a dodge-free recovery period (default 30 ticks = 1.5s) before i-frames recharge.
 * - Any dodge/roll spammed during recovery gets 0 i-frames AND resets the recovery timer.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class DodgeIFrameTracker {
    public static final class DodgeState {
        public long lastDodgeTick = Long.MIN_VALUE / 4;
        public long invulnUntilExclusive = Long.MIN_VALUE / 4;
    }

    private static final Map<UUID, DodgeState> STATES = new ConcurrentHashMap<>();

    private DodgeIFrameTracker() {}

    /**
     * Pure state transition for testing and runtime use.
     * Returns true if fresh i-frames were granted on this dodge.
     */
    public static boolean recordDodge(DodgeState st, long now, int baseIFrames, int recoveryTicks) {
        if (now == st.lastDodgeTick) {
            return now < st.invulnUntilExclusive;
        }
        boolean recovered = (now - st.lastDodgeTick) >= Math.max(1, recoveryTicks);
        st.lastDodgeTick = now;
        if (recovered) {
            st.invulnUntilExclusive = now + Math.max(1, baseIFrames);
            return true;
        }
        // Spam dodge: never grant/extend i-frames, and lastDodgeTick above resets recovery timer
        return false;
    }

    public static boolean isInvulnerable(DodgeState st, long now) {
        return st != null && now < st.invulnUntilExclusive;
    }

    public static boolean onDodgeStarted(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        int iFrames = Math.max(1, cfg.dodgeBaseIFrameTicks) + Math.max(0, ArmorWeightSystem.getExtraDodgeIFrames(player));
        int recovery = Math.max(1, cfg.dodgeIFrameRecoveryTicks);
        long now = player.level().getGameTime();
        DodgeState st = STATES.computeIfAbsent(player.getUUID(), k -> new DodgeState());
        boolean granted = recordDodge(st, now, iFrames, recovery);
        player.getPersistentData().putLong("swampwanderer_last_dodge_tick", now);
        player.getPersistentData().putLong("swampwanderer_dodge_invuln_until", granted ? (st.invulnUntilExclusive - 1L) : 0L);
        return granted;
    }

    public static boolean hasActiveIFrames(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        return isInvulnerable(STATES.get(player.getUUID()), player.level().getGameTime());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            STATES.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            STATES.remove(sp.getUUID());
        }
    }
}
