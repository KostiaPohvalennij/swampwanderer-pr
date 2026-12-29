package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassAllyHelper;
import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Two-phase cooperative downed state (#15):
 * - Phase 1 (0..15s): kneeling on the ground; ANY nearby ally can hold RMB for 3s to revive.
 * - Phase 2 (15..30s): if a living ally Healer with HEALER_F50 ready is in range/dimension,
 *   the victim lies down (SWIMMING pose) for 15 extra seconds so the Healer can resurrect them.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class CoopDownedSystem {
    public static final byte PHASE_NONE = 0;
    public static final byte PHASE_KNEELING = 1;
    public static final byte PHASE_LYING = 2;

    private static final class DownedState {
        byte phase;
        long phaseEndTick;
        UUID rescuerId;
        int reviveHoldTicks;

        DownedState(byte phase, long phaseEndTick) {
            this.phase = phase;
            this.phaseEndTick = phaseEndTick;
        }
    }

    private static final Map<UUID, DownedState> DOWNED = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> ACTIVE_REVIVERS = new ConcurrentHashMap<>();

    private CoopDownedSystem() {}

    public static void clearAllRuntimeState() {
        DOWNED.clear();
        ACTIVE_REVIVERS.clear();
    }

    public static boolean isDowned(UUID playerId) {
        return playerId != null && DOWNED.containsKey(playerId);
    }

    public static byte getDownedPhase(UUID playerId) {
        DownedState st = playerId != null ? DOWNED.get(playerId) : null;
        return st != null ? st.phase : PHASE_NONE;
    }

    public static int getDownedTicksLeft(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        DownedState st = DOWNED.get(player.getUUID());
        if (st == null) {
            return 0;
        }
        return (int) Math.max(0L, st.phaseEndTick - player.level().getGameTime());
    }

    public static boolean tryEnterDowned(ServerPlayer victim, LivingDeathEvent event) {
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (!ccfg.coopDownedEnabled || victim == null || event == null) {
            return false;
        }
        if (event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return false;
        }
        UUID id = victim.getUUID();
        if (DOWNED.containsKey(id) || PvpDuelSystem.isInDuel(id)) {
            return false;
        }
        double r2 = ccfg.downedAllySearchRadius * ccfg.downedAllySearchRadius;
        boolean hasNearbyAlly = false;
        for (ServerPlayer cand : victim.serverLevel().getPlayers(p -> p != victim && p.isAlive() && !p.isSpectator())) {
            if (!DOWNED.containsKey(cand.getUUID())
                && cand.distanceToSqr(victim) <= r2
                && ClassAllyHelper.isAlly(victim, cand)) {
                hasNearbyAlly = true;
                break;
            }
        }
        if (!hasNearbyAlly) {
            return false;
        }

        long now = victim.level().getGameTime();
        int durTicks = Math.max(60, ccfg.downedPhase1Ticks);
        DOWNED.put(id, new DownedState(PHASE_KNEELING, now + durTicks));

        event.setCanceled(true);
        victim.setHealth(1.0f);
        victim.setForcedPose(Pose.CROUCHING);
        victim.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, durTicks + 10, 0, false, true, true));
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durTicks + 10, 5, false, false, false));

        broadcastDowned(victim, PHASE_KNEELING, durTicks, 0.0f);
        victim.displayClientMessage(Component.translatable("message.swampwanderer.downed.phase1_self", durTicks / 20), true);

        for (ServerPlayer ally : victim.serverLevel().getPlayers(p -> p != victim && p.isAlive())) {
            if (ally.distanceToSqr(victim) <= r2 && ClassAllyHelper.isAlly(victim, ally)) {
                ally.sendSystemMessage(Component.translatable("message.swampwanderer.downed.phase1_ally", victim.getScoreboardName(), durTicks / 20));
            }
        }
        return true;
    }

    public static void handleReviveHoldInput(ServerPlayer rescuer, int targetEntityId, boolean holding) {
        if (rescuer == null) {
            return;
        }
        UUID rescuerId = rescuer.getUUID();
        if (!holding) {
            UUID prevTarget = ACTIVE_REVIVERS.remove(rescuerId);
            if (prevTarget != null) {
                DownedState st = DOWNED.get(prevTarget);
                if (st != null && rescuerId.equals(st.rescuerId)) {
                    st.rescuerId = null;
                    st.reviveHoldTicks = 0;
                    ServerPlayer victim = rescuer.serverLevel().getServer().getPlayerList().getPlayer(prevTarget);
                    if (victim != null) {
                        broadcastDowned(victim, st.phase, (int) Math.max(0L, st.phaseEndTick - victim.level().getGameTime()), 0.0f);
                    }
                }
            }
            return;
        }

        if (!rescuer.isAlive() || rescuer.isSpectator() || DOWNED.containsKey(rescuerId)) {
            return;
        }
        Entity ent = rescuer.serverLevel().getEntity(targetEntityId);
        if (!(ent instanceof ServerPlayer target) || target == rescuer) {
            return;
        }
        DownedState st = DOWNED.get(target.getUUID());
        if (st == null || !ClassAllyHelper.isAlly(rescuer, target)) {
            return;
        }
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        double maxDist = ccfg.allyReviveRange + 0.75;
        if (rescuer.distanceToSqr(target) > maxDist * maxDist) {
            return;
        }
        if (st.phase == PHASE_LYING && !isHealerReviveReady(rescuer, rescuer.level().getGameTime())) {
            rescuer.displayClientMessage(Component.translatable("message.swampwanderer.downed.need_healer"), true);
            return;
        }
        ACTIVE_REVIVERS.put(rescuerId, target.getUUID());
        if (st.rescuerId == null || !st.rescuerId.equals(rescuerId)) {
            st.rescuerId = rescuerId;
            st.reviveHoldTicks = 0;
        }
    }

    public static boolean tryHealerInstantRevive(ServerPlayer healer, PlayerClassData cd, ClassConfig cfg, long now) {
        ClassStatCalculator.ComputedClassStats hStats = ClassStatCalculator.compute(cd, cfg);
        double rad = cfg.specialFinal.reviveRadius * (1.0 + hStats.supportRadiusBonus());
        ServerPlayer target = null;
        double bestD2 = rad * rad;
        for (ServerPlayer cand : healer.serverLevel().getPlayers(p -> p != healer && p.isAlive())) {
            if (DOWNED.containsKey(cand.getUUID()) && ClassAllyHelper.isAlly(healer, cand)) {
                double d2 = healer.distanceToSqr(cand);
                if (d2 <= bestD2) {
                    bestD2 = d2;
                    target = cand;
                }
            }
        }
        if (target == null) {
            healer.displayClientMessage(Component.translatable("message.swampwanderer.downed.no_ally_near"), true);
            return false;
        }
        finishRevive(target, healer, (float) cfg.specialFinal.reviveHpRatio, true);
        long cdTicks = Math.max(20L, Math.round(cfg.specialFinal.reviveCooldownSec * 20.0));
        cd.setSkillCooldownEndTick(ClassPerk.HEALER_F50.id(), now + cdTicks);
        ProgressionNetwork.syncTo(healer);
        return true;
    }

    private static boolean isHealerReviveReady(ServerPlayer player, long now) {
        if (player == null || !player.isAlive() || player.isSpectator() || DOWNED.containsKey(player.getUUID())) {
            return false;
        }
        PlayerClassData cd = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        return ClassStatCalculator.isFinalActive(cd, ClassPerk.HEALER_F50)
            && !cd.isSkillOnCooldown(ClassPerk.HEALER_F50.id(), now);
    }

    private static void finishRevive(ServerPlayer target, ServerPlayer rescuer, float hpRatio, boolean healerPerk) {
        DOWNED.remove(target.getUUID());
        ACTIVE_REVIVERS.entrySet().removeIf(e -> target.getUUID().equals(e.getValue()));

        target.setForcedPose(null);
        target.removeEffect(SwampWandererMod.ROOT_STUN);
        target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        target.setHealth(Math.max(1.0f, target.getMaxHealth() * Math.max(0.15f, Math.min(1.0f, hpRatio))));

        broadcastDowned(target, PHASE_NONE, 0, 0.0f);

        ServerLevel srv = target.serverLevel();
        if (healerPerk) {
            srv.playSound(null, target.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.15f);
            srv.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + 1.0, target.getZ(), 32, 0.5, 0.7, 0.5, 0.25);
        } else {
            srv.playSound(null, target.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.1f);
            srv.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1.0, target.getZ(), 10, 0.4, 0.5, 0.4, 0.08);
        }
        rescuer.displayClientMessage(Component.translatable("message.swampwanderer.downed.revived_ally", target.getScoreboardName()), true);
        target.displayClientMessage(Component.translatable("message.swampwanderer.downed.revived_self", rescuer.getScoreboardName()), true);
    }

    private static void killDowned(ServerPlayer victim) {
        DOWNED.remove(victim.getUUID());
        ACTIVE_REVIVERS.entrySet().removeIf(e -> victim.getUUID().equals(e.getValue()));
        victim.setForcedPose(null);
        broadcastDowned(victim, PHASE_NONE, 0, 0.0f);
        if (victim.isAlive()) {
            victim.hurt(victim.damageSources().genericKill(), Float.MAX_VALUE);
        }
    }

    private static void broadcastDowned(ServerPlayer victim, byte phase, int ticksLeft, float progress) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            victim,
            new ProgressionNetwork.DownedStatePayload(victim.getId(), phase, Math.max(0, ticksLeft), progress)
        );
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        DownedState st = DOWNED.get(id);
        if (st == null) {
            return;
        }
        long now = player.level().getGameTime();
        CombatCoreConfig ccfg = CombatCoreConfig.get();

        // Keep pose locked & prevent movement
        player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
        Pose desired = (st.phase == PHASE_LYING) ? Pose.SWIMMING : Pose.CROUCHING;
        if (player.getForcedPose() != desired) {
            player.setForcedPose(desired);
        }

        // Advance active revive hold if valid
        float reviveProgress = 0.0f;
        if (st.rescuerId != null) {
            ServerPlayer rescuer = player.serverLevel().getServer().getPlayerList().getPlayer(st.rescuerId);
            double maxDist = ccfg.allyReviveRange + 0.75;
            boolean valid = rescuer != null
                && rescuer.isAlive()
                && !rescuer.isSpectator()
                && rescuer.level() == player.level()
                && !DOWNED.containsKey(rescuer.getUUID())
                && id.equals(ACTIVE_REVIVERS.get(rescuer.getUUID()))
                && rescuer.distanceToSqr(player) <= maxDist * maxDist
                && ClassAllyHelper.isAlly(rescuer, player)
                && (st.phase == PHASE_KNEELING || isHealerReviveReady(rescuer, now));

            if (valid) {
                int needed = (st.phase == PHASE_LYING) ? Math.max(20, ccfg.allyReviveHoldTicks / 2) : Math.max(20, ccfg.allyReviveHoldTicks);
                st.reviveHoldTicks++;
                reviveProgress = Math.min(1.0f, (float) st.reviveHoldTicks / needed);
                if (st.reviveHoldTicks >= needed) {
                    if (st.phase == PHASE_LYING) {
                        ClassConfig cfg = ClassConfigManager.get();
                        PlayerClassData hCd = rescuer.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
                        finishRevive(player, rescuer, (float) cfg.specialFinal.reviveHpRatio, true);
                        hCd.setSkillCooldownEndTick(ClassPerk.HEALER_F50.id(), now + Math.max(20L, Math.round(cfg.specialFinal.reviveCooldownSec * 20.0)));
                        ProgressionNetwork.syncTo(rescuer);
                    } else {
                        finishRevive(player, rescuer, (float) ccfg.allyReviveHpRatio, false);
                    }
                    return;
                }
                if (st.reviveHoldTicks % 5 == 0) {
                    int pct = Math.round(reviveProgress * 100.0f);
                    rescuer.displayClientMessage(Component.translatable("message.swampwanderer.downed.reviving_pct", pct), true);
                }
            } else {
                st.rescuerId = null;
                st.reviveHoldTicks = 0;
            }
        }

        long ticksLeft = st.phaseEndTick - now;
        if (ticksLeft <= 0L) {
            if (st.phase == PHASE_KNEELING) {
                double r2 = ccfg.downedAllySearchRadius * ccfg.downedAllySearchRadius;
                boolean hasReadyHealer = false;
                for (ServerPlayer cand : player.serverLevel().getPlayers(p -> p != player && p.isAlive())) {
                    if (cand.distanceToSqr(player) <= r2
                        && ClassAllyHelper.isAlly(player, cand)
                        && isHealerReviveReady(cand, now)) {
                        hasReadyHealer = true;
                        cand.sendSystemMessage(Component.translatable("message.swampwanderer.downed.phase2_healer", player.getScoreboardName(), ccfg.downedPhase2ExtraTicks / 20));
                    }
                }
                if (hasReadyHealer) {
                    int extra = Math.max(60, ccfg.downedPhase2ExtraTicks);
                    st.phase = PHASE_LYING;
                    st.phaseEndTick = now + extra;
                    st.rescuerId = null;
                    st.reviveHoldTicks = 0;
                    player.setForcedPose(Pose.SWIMMING);
                    player.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, extra + 10, 0, false, true, true));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, extra + 10, 5, false, false, false));
                    player.displayClientMessage(Component.translatable("message.swampwanderer.downed.phase2_self", extra / 20), true);
                    broadcastDowned(player, PHASE_LYING, extra, 0.0f);
                    return;
                }
            }
            killDowned(player);
            return;
        }

        if (now % 5L == 0L) {
            broadcastDowned(player, st.phase, (int) ticksLeft, reviveProgress);
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide() && isDowned(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getEntity().level().isClientSide() && isDowned(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().level().isClientSide() && isDowned(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().level().isClientSide() && isDowned(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    public static void onPlayerLoggedOut(ServerPlayer sp) {
        if (sp == null) {
            return;
        }
        UUID id = sp.getUUID();
        UUID prevTarget = ACTIVE_REVIVERS.remove(id);
        if (prevTarget != null) {
            DownedState st = DOWNED.get(prevTarget);
            if (st != null && id.equals(st.rescuerId)) {
                st.rescuerId = null;
                st.reviveHoldTicks = 0;
                ServerPlayer victim = sp.serverLevel().getServer().getPlayerList().getPlayer(prevTarget);
                if (victim != null) {
                    broadcastDowned(victim, st.phase, (int) Math.max(0L, st.phaseEndTick - victim.level().getGameTime()), 0.0f);
                }
            }
        }
        ACTIVE_REVIVERS.values().removeIf(id::equals);
        if (DOWNED.containsKey(id)) {
            killDowned(sp);
        }
    }
}
