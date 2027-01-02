package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.TestDummyEntity;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-authoritative per-player damage meter for TestDummyEntity.
 * Tracks last hit + crit, total damage, combat duration, overall & rolling 5s DPS,
 * max hit, and breakdown across normal hits, spells, weapon abilities, and other (DoT).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class DummyDamageMeter {
    private static final long COMBAT_TIMEOUT_TICKS = 100L;   // 5.0 seconds
    private static final long ROLLING_WINDOW_TICKS = 100L;   // 5.0 seconds
    private static final long LIVE_SYNC_INTERVAL_TICKS = 5L; // 0.25 seconds

    private static final Map<UUID, CombatSession> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> DUMMY_LAST_ATTACKER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECENT_CRIT_TICK = new ConcurrentHashMap<>();
    private static final Set<UUID> DEV_DPS_ENABLED = ConcurrentHashMap.newKeySet();

    private record HitSample(long tick, float amount) {}

    private enum DamageCategory {
        NORMAL,
        SPELL,
        WEAPON_ABILITY,
        OTHER
    }

    private static final class CombatSession {
        final UUID dummyId;
        final long startTick;
        long lastHitTick;
        long lastSyncTick;
        float totalDamage;
        float lastHit;
        boolean lastHitCrit;
        float maxHit;
        boolean maxHitCrit;
        float normalDamage;
        float spellDamage;
        float weaponAbilityDamage;
        float otherDamage;
        Component weaponName;
        final Deque<HitSample> recentHits = new ArrayDeque<>();

        CombatSession(UUID dummyId, long now) {
            this.dummyId = dummyId;
            this.startTick = now;
            this.lastHitTick = now;
            this.lastSyncTick = now;
        }
    }

    private DummyDamageMeter() {}

    public static void clearAllRuntimeState() {
        SESSIONS.clear();
        DUMMY_LAST_ATTACKER.clear();
        RECENT_CRIT_TICK.clear();
        DEV_DPS_ENABLED.clear();
    }

    public static void setDevDpsEnabled(ServerPlayer player, boolean enabled) {
        if (player == null) {
            return;
        }
        if (enabled) {
            DEV_DPS_ENABLED.add(player.getUUID());
        } else {
            DEV_DPS_ENABLED.remove(player.getUUID());
            SESSIONS.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, ProgressionNetwork.DummyStatsPayload.inactive());
        }
    }

    public static boolean isDevDpsEnabled(ServerPlayer player) {
        return player != null && DEV_DPS_ENABLED.contains(player.getUUID());
    }

    public static void manualReset(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SESSIONS.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player, ProgressionNetwork.DummyStatsPayload.inactive());
        player.displayClientMessage(Component.translatable("message.swampwanderer.dummy.reset"), true);
    }

    public static boolean wasRecentCrit(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Long critTick = RECENT_CRIT_TICK.get(player.getUUID());
        return critTick != null && (player.level().getGameTime() - critTick) <= 1L;
    }

    public static void recordPlayerCrit(ServerPlayer player) {
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        UUID id = player.getUUID();
        RECENT_CRIT_TICK.put(id, now);
        // Handle crits signaled right after hurt() (e.g., Backstab)
        CombatSession session = SESSIONS.get(id);
        if (session != null && session.lastHitTick == now && !session.lastHitCrit) {
            session.lastHitCrit = true;
            if (Math.abs(session.lastHit - session.maxHit) < 1.0E-4f) {
                session.maxHitCrit = true;
            }
            sendSnapshot(player, session, now);
        }
    }

    public static void recordHit(TestDummyEntity dummy, DamageSource source, float actualTaken) {
        if (dummy == null || dummy.level().isClientSide() || actualTaken <= 0.0f || source == null) {
            return;
        }
        long now = dummy.level().getGameTime();
        ServerPlayer attacker = resolveAttacker(dummy, source, now);
        if (attacker == null) {
            return;
        }

        UUID playerId = attacker.getUUID();
        UUID dummyId = dummy.getUUID();
        recordDamage(attacker, dummyId, source, actualTaken, now, true);
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (DEV_DPS_ENABLED.isEmpty() || event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof TestDummyEntity || event.getNewDamage() <= 0.0f) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && DEV_DPS_ENABLED.contains(attacker.getUUID())) {
            recordDamage(attacker, event.getEntity().getUUID(), event.getSource(), event.getNewDamage(), event.getEntity().level().getGameTime(), false);
        }
    }

    private static void recordDamage(
        ServerPlayer attacker,
        UUID targetId,
        DamageSource source,
        float actualTaken,
        long now,
        boolean finishOnTargetSwitch
    ) {
        UUID playerId = attacker.getUUID();
        CombatSession session = SESSIONS.get(playerId);
        if (finishOnTargetSwitch && session != null && !session.dummyId.equals(targetId)) {
            SESSIONS.remove(playerId);
            finishSession(attacker, session);
            session = null;
        }
        if (session == null) {
            session = new CombatSession(targetId, now);
            SESSIONS.put(playerId, session);
        }

        DamageCategory cat = classifyDamage(source);
        boolean isCrit = false;
        if (cat == DamageCategory.NORMAL || cat == DamageCategory.WEAPON_ABILITY) {
            Long critTick = RECENT_CRIT_TICK.get(playerId);
            if (critTick != null && (now - critTick) <= 1L) {
                isCrit = true;
                RECENT_CRIT_TICK.remove(playerId);
            }
        }

        session.lastHitTick = now;
        session.lastHit = actualTaken;
        session.lastHitCrit = isCrit;
        session.totalDamage += actualTaken;
        if (actualTaken > session.maxHit) {
            session.maxHit = actualTaken;
            session.maxHitCrit = isCrit;
        } else if (isCrit && Math.abs(actualTaken - session.maxHit) < 1.0E-4f) {
            session.maxHitCrit = true;
        }

        switch (cat) {
            case NORMAL -> session.normalDamage += actualTaken;
            case SPELL -> session.spellDamage += actualTaken;
            case WEAPON_ABILITY -> session.weaponAbilityDamage += actualTaken;
            case OTHER -> session.otherDamage += actualTaken;
        }

        pruneRecentHits(session, now);
        session.recentHits.addLast(new HitSample(now, actualTaken));

        if (session.weaponName == null || cat == DamageCategory.NORMAL || cat == DamageCategory.WEAPON_ABILITY) {
            ItemStack main = attacker.getMainHandItem();
            session.weaponName = main.isEmpty()
                ? Component.translatable("hud.swampwanderer.dummy.bare_hand")
                : main.getHoverName().copy();
        }

        sendSnapshot(attacker, session, now);
    }

    public static void resetForPlayer(ServerPlayer player, TestDummyEntity dummy, boolean fullHeal) {
        if (player == null) {
            return;
        }
        CombatSession session = SESSIONS.remove(player.getUUID());
        if (session != null && session.totalDamage > 0.0f) {
            sendChatSummary(player, session);
            PacketDistributor.sendToPlayer(player, ProgressionNetwork.DummyStatsPayload.inactive());
        } else {
            PacketDistributor.sendToPlayer(player, ProgressionNetwork.DummyStatsPayload.inactive());
            if (!fullHeal) {
                player.displayClientMessage(Component.translatable("message.swampwanderer.dummy.reset"), true);
            }
        }
        if (fullHeal) {
            player.displayClientMessage(Component.translatable("message.swampwanderer.dummy.healed"), true);
        }
    }

    public static void onDummyRemoved(TestDummyEntity dummy) {
        if (dummy == null) {
            return;
        }
        UUID dummyId = dummy.getUUID();
        DUMMY_LAST_ATTACKER.remove(dummyId);
        if (SESSIONS.isEmpty() || !(dummy.level() instanceof ServerLevel sl)) {
            return;
        }
        for (Map.Entry<UUID, CombatSession> entry : new ArrayList<>(SESSIONS.entrySet())) {
            if (dummyId.equals(entry.getValue().dummyId)) {
                CombatSession removed = SESSIONS.remove(entry.getKey());
                if (removed != null) {
                    ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(entry.getKey());
                    if (sp != null) {
                        finishSession(sp, removed);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        var playerList = event.getServer().getPlayerList();
        for (Map.Entry<UUID, CombatSession> entry : new ArrayList<>(SESSIONS.entrySet())) {
            UUID playerId = entry.getKey();
            CombatSession session = entry.getValue();
            ServerPlayer sp = playerList.getPlayer(playerId);
            if (sp == null) {
                SESSIONS.remove(playerId, session);
                continue;
            }
            long now = sp.level().getGameTime();
            if (now - session.lastHitTick >= COMBAT_TIMEOUT_TICKS) {
                if (SESSIONS.remove(playerId, session)) {
                    finishSession(sp, session);
                }
            } else if (now - session.lastSyncTick >= LIVE_SYNC_INTERVAL_TICKS) {
                sendSnapshot(sp, session, now);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        SESSIONS.remove(id);
        RECENT_CRIT_TICK.remove(id);
        DEV_DPS_ENABLED.remove(id);
    }

    private static ServerPlayer resolveAttacker(TestDummyEntity dummy, DamageSource source, long now) {
        if (source.getEntity() instanceof ServerPlayer sp) {
            DUMMY_LAST_ATTACKER.put(dummy.getUUID(), sp.getUUID());
            return sp;
        }
        if (source.getEntity() == null && dummy.level() instanceof ServerLevel sl) {
            UUID lastId = DUMMY_LAST_ATTACKER.get(dummy.getUUID());
            if (lastId == null) {
                return null;
            }
            CombatSession active = SESSIONS.get(lastId);
            if (active == null || !dummy.getUUID().equals(active.dummyId) || now - active.lastHitTick >= COMBAT_TIMEOUT_TICKS) {
                return null;
            }
            return sl.getServer().getPlayerList().getPlayer(lastId);
        }
        return null;
    }

    private static DamageCategory classifyDamage(DamageSource source) {
        if (WeaponAbilitySystem.isWeaponAbility(source)) {
            return DamageCategory.WEAPON_ABILITY;
        }
        if (isSpellDamageSource(source)) {
            return DamageCategory.SPELL;
        }
        if (isOtherDotDamage(source)) {
            return DamageCategory.OTHER;
        }
        return DamageCategory.NORMAL;
    }

    private static boolean isSpellDamageSource(DamageSource source) {
        return com.swampwanderer.combat.WeaponAbilitySystem.isSpellDamageSource(source);
    }

    private static boolean isOtherDotDamage(DamageSource source) {
        return source.getEntity() == null
            || source.is(DamageTypes.MAGIC)
            || source.is(DamageTypes.INDIRECT_MAGIC)
            || source.is(DamageTypes.WITHER)
            || source.is(DamageTypes.ON_FIRE)
            || source.is(DamageTypes.IN_FIRE)
            || source.is(DamageTypes.LAVA)
            || source.is(DamageTypes.HOT_FLOOR)
            || source.is(DamageTypes.GENERIC)
            || source.getDirectEntity() instanceof AreaEffectCloud;
    }

    private static void pruneRecentHits(CombatSession s, long now) {
        long minTick = now - ROLLING_WINDOW_TICKS;
        while (!s.recentHits.isEmpty() && s.recentHits.peekFirst().tick() < minTick) {
            s.recentHits.pollFirst();
        }
    }

    private static void sendSnapshot(ServerPlayer player, CombatSession s, long now) {
        pruneRecentHits(s, now);
        float durationSec = Math.max(0.0f, (now - s.startTick) / 20.0f);
        float totalDps = s.totalDamage / Math.max(1.0f, durationSec);
        float sum5s = 0.0f;
        for (HitSample sample : s.recentHits) {
            sum5s += sample.amount();
        }
        float windowSec = Math.max(1.0f, Math.min(5.0f, durationSec));
        float dps5s = sum5s / windowSec;
        s.lastSyncTick = now;

        PacketDistributor.sendToPlayer(player, new ProgressionNetwork.DummyStatsPayload(
            true,
            s.lastHit,
            s.lastHitCrit,
            s.totalDamage,
            durationSec,
            totalDps,
            dps5s,
            s.maxHit,
            s.maxHitCrit,
            s.normalDamage,
            s.spellDamage,
            s.weaponAbilityDamage,
            s.otherDamage
        ));
    }

    private static void finishSession(ServerPlayer player, CombatSession s) {
        if (s.totalDamage > 0.0f) {
            sendChatSummary(player, s);
        }
        PacketDistributor.sendToPlayer(player, ProgressionNetwork.DummyStatsPayload.inactive());
    }

    private static void sendChatSummary(ServerPlayer player, CombatSession s) {
        // Measure up to lastHitTick so the 8s inactivity timeout does not deflate final combat DPS
        float combatSec = Math.max(0.0f, (s.lastHitTick - s.startTick) / 20.0f);
        float avgDps = s.totalDamage / Math.max(1.0f, combatSec);
        Component weapon = s.weaponName != null
            ? s.weaponName
            : Component.translatable("hud.swampwanderer.dummy.bare_hand");
        player.sendSystemMessage(Component.translatable(
            "message.swampwanderer.dummy.summary_main",
            weapon,
            fmt(s.totalDamage),
            fmt(combatSec),
            fmt(avgDps),
            fmt(s.maxHit)
        ));
        player.sendSystemMessage(Component.translatable(
            "message.swampwanderer.dummy.summary_breakdown",
            fmt(s.normalDamage),
            fmt(s.spellDamage),
            fmt(s.weaponAbilityDamage),
            fmt(s.otherDamage)
        ));
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
