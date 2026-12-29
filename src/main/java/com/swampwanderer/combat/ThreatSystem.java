package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassActiveSkillsHandler;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.progression.ProgressionAttachments;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server-authoritative Threat / Aggro table (#13) tailored to Tank / DD / Healer / Assassin roles.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ThreatSystem {
    private static final Map<UUID, Map<UUID, Double>> THREAT = new ConcurrentHashMap<>();

    private ThreatSystem() {}

    public static void clearAllRuntimeState() {
        THREAT.clear();
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (!ccfg.threatEnabled || event.getNewDamage() <= 0.0f) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !(mob instanceof Enemy) || mob.level().isClientSide()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker) || !attacker.isAlive()) {
            return;
        }
        PlayerClassData cd = attacker.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        ClassStatCalculator.ComputedClassStats stats = ClassStatCalculator.compute(cd, ClassConfigManager.get());

        double mult = 1.0;
        if (cd.isSubclassActive(SubclassType.TANK)) {
            mult = ccfg.tankThreatMultiplier + stats.bossThreatBonus();
        } else if (cd.isSubclassActive(SubclassType.ASSASSIN)) {
            mult = Math.max(0.15, ccfg.assassinThreatMultiplier * (1.0 - stats.quietStepsReduction()));
        }
        addThreat(mob.getUUID(), attacker.getUUID(), event.getNewDamage() * mult);
    }

    public static void addHealThreat(ServerPlayer healer, LivingEntity healedAlly, float healAmount) {
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (!ccfg.threatEnabled || healer == null || healedAlly == null || healAmount <= 0.05f || healer.level().isClientSide()) {
            return;
        }
        double delta = healAmount * ccfg.healerThreatPerHp;
        UUID allyId = healedAlly.getUUID();
        List<Mob> nearby = healedAlly.level().getEntitiesOfClass(
            Mob.class,
            healedAlly.getBoundingBox().inflate(24.0),
            m -> m.isAlive() && m instanceof Enemy
        );
        for (Mob mob : nearby) {
            boolean engagedWithAlly = (mob.getTarget() != null && allyId.equals(mob.getTarget().getUUID()));
            if (!engagedWithAlly) {
                Map<UUID, Double> table = THREAT.get(mob.getUUID());
                engagedWithAlly = table != null && table.containsKey(allyId);
            }
            if (engagedWithAlly) {
                addThreat(mob.getUUID(), healer.getUUID(), delta);
            }
        }
    }

    public static void addTauntSpike(Mob mob, ServerPlayer tank) {
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (mob == null || tank == null) {
            return;
        }
        Map<UUID, Double> table = THREAT.computeIfAbsent(mob.getUUID(), k -> new ConcurrentHashMap<>());
        double max = 0.0;
        for (Double v : table.values()) {
            if (v > max) {
                max = v;
            }
        }
        table.put(tank.getUUID(), max + ccfg.tauntInstantThreatBonus);
    }

    public static void clearPlayerThreat(ServerPlayer player, double radius) {
        if (player == null || !player.isAlive() || !(player.level() instanceof ServerLevel)) {
            return;
        }
        UUID pid = player.getUUID();
        List<Mob> nearby = player.level().getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(radius),
            m -> m.isAlive() && m instanceof Enemy
        );
        for (Mob mob : nearby) {
            Map<UUID, Double> table = THREAT.get(mob.getUUID());
            if (table != null) {
                table.remove(pid);
                if (table.isEmpty()) {
                    THREAT.remove(mob.getUUID());
                }
            }
            if (mob.getTarget() != null && pid.equals(mob.getTarget().getUUID()) && !ClassActiveSkillsHandler.isMobTaunted(mob.getUUID())) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
            }
        }
    }

    private static void addThreat(UUID mobId, UUID playerId, double delta) {
        if (delta <= 0.01) {
            return;
        }
        Map<UUID, Double> table = THREAT.computeIfAbsent(mobId, k -> new ConcurrentHashMap<>());
        table.merge(playerId, delta, Double::sum);
    }

    public static int countHostilesTargeting(ServerPlayer player) {
        if (player == null || !player.isAlive() || !(player.level() instanceof ServerLevel)) {
            return 0;
        }
        UUID pid = player.getUUID();
        List<Mob> mobs = player.level().getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(32.0),
            m -> m.isAlive() && m instanceof Enemy && m.getTarget() != null && pid.equals(m.getTarget().getUUID())
        );
        return mobs.size();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (!ccfg.threatEnabled || THREAT.isEmpty() || server.getTickCount() % 10 != 0) {
            return;
        }
        double decayMult = Math.max(0.0, 1.0 - ccfg.threatDecayPerSecondRatio * 0.5);
        double hyst = Math.max(1.01, ccfg.threatSwitchHysteresis);

        Iterator<Map.Entry<UUID, Map<UUID, Double>>> mobIt = THREAT.entrySet().iterator();
        while (mobIt.hasNext()) {
            Map.Entry<UUID, Map<UUID, Double>> mobEntry = mobIt.next();
            UUID mobId = mobEntry.getKey();
            Map<UUID, Double> table = mobEntry.getValue();

            Mob mob = findMob(server, mobId);
            if (mob == null || !mob.isAlive()) {
                mobIt.remove();
                continue;
            }

            UUID topId = null;
            double topThreat = 0.0;
            ServerPlayer topPlayer = null;

            Iterator<Map.Entry<UUID, Double>> pIt = table.entrySet().iterator();
            while (pIt.hasNext()) {
                Map.Entry<UUID, Double> pe = pIt.next();
                ServerPlayer sp = server.getPlayerList().getPlayer(pe.getKey());
                if (sp == null || !sp.isAlive() || sp.isSpectator() || sp.level() != mob.level() || CoopDownedSystem.isDowned(sp.getUUID())) {
                    pIt.remove();
                    continue;
                }
                double next = pe.getValue() * decayMult;
                if (sp.isInvisible()) {
                    next *= 0.45;
                }
                if (next < 0.5) {
                    pIt.remove();
                    continue;
                }
                pe.setValue(next);
                if (sp.distanceToSqr(mob) <= 36.0 * 36.0 && next > topThreat) {
                    topThreat = next;
                    topId = sp.getUUID();
                    topPlayer = sp;
                }
            }

            if (table.isEmpty()) {
                mobIt.remove();
                continue;
            }

            if (topPlayer != null && !ClassActiveSkillsHandler.isMobTaunted(mobId)) {
                LivingEntity currentTarget = mob.getTarget();
                if (currentTarget == null || !currentTarget.isAlive()) {
                    mob.setTarget(topPlayer);
                } else if (!topId.equals(currentTarget.getUUID())) {
                    double currentThreat = table.getOrDefault(currentTarget.getUUID(), 0.0);
                    if (topThreat > currentThreat * hyst) {
                        mob.setTarget(topPlayer);
                    }
                }
            }
        }
    }

    private static Mob findMob(MinecraftServer server, UUID mobId) {
        for (ServerLevel sl : server.getAllLevels()) {
            Entity e = sl.getEntity(mobId);
            if (e instanceof Mob m) {
                return m;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        UUID id = event.getEntity().getUUID();
        THREAT.remove(id);
        if (event.getEntity() instanceof ServerPlayer) {
            for (Map<UUID, Double> table : THREAT.values()) {
                table.remove(id);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        for (Map<UUID, Double> table : THREAT.values()) {
            table.remove(id);
        }
    }
}
