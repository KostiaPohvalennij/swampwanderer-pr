package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.GrabGauntletItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Interactive Grab + Punch combat system:
 * - Requires GrabGauntletItem equipped in Curios hands slot for 100% grab chance.
 * - Two-level timer:
 *   1) totalTicksLeft (5.0s = 100 ticks) — hard cap, NEVER reset by punches.
 *   2) windowTicksLeft (1.5s = 30 ticks) — reset on every successful punch.
 * - Reuses Epic Fight animations:
 *   Player punches: FIST_AUTO1 / FIST_AUTO2 / FIST_AUTO3
 *   Target reactions: BIPED_HIT_SHORT / BIPED_HIT_LONG
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class GrabCombatSystem {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrabCombatSystem.class);
    public static final int MAX_GRAB_TICKS = 100;      // 5.0 seconds hard cap
    public static final int PUNCH_WINDOW_TICKS = 30;   // 1.5 seconds per-punch window
    public static final int PUNCH_COOLDOWN_TICKS = 12; // ~0.7s between punches matching 1.0s clip cadence
    public static final double GRAB_RANGE = 3.4;
    public static final double HOLD_DISTANCE = 1.15;   // Calibrated so zombie-extended left arm meets target without clipping
    public static final float PUNCH_DAMAGE = 6.0f;

    public static final byte ACTION_TOGGLE_GRAB = 0;
    public static final String ABILITY_GRAB_PUNCH = "grab:punch";

    public static final byte ACTION_PUNCH = 1;
    public static final byte ACTION_RELEASE = 2;

    private static final String TAG_GRAB_PREV_NOAI = "swampwanderer_grab_prev_noai";

    private static final class GrabSession {
        final UUID holderUuid;
        final int holderId;
        final UUID targetUuid;
        final int targetId;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> targetDim;
        final boolean targetWasNoAi;
        final boolean holderWasEpicFightMode;
        final boolean strikeRightHand;
        final boolean infinite;
        final boolean noDamage;
        final float lockedYaw;
        int totalTicksLeft;
        int windowTicksLeft;
        int punchCooldown;
        int punchCount;
        int impactTicks;
        boolean pendingHeavy;
        int holdReturnTicks;

        GrabSession(
            ServerPlayer holder,
            LivingEntity target,
            boolean targetWasNoAi,
            boolean holderWasEpicFightMode,
            boolean strikeRightHand,
            boolean infinite,
            boolean noDamage,
            float lockedYaw
        ) {
            this.holderUuid = holder.getUUID();
            this.holderId = holder.getId();
            this.targetUuid = target.getUUID();
            this.targetId = target.getId();
            this.targetDim = target.level().dimension();
            this.targetWasNoAi = targetWasNoAi;
            this.holderWasEpicFightMode = holderWasEpicFightMode;
            this.strikeRightHand = strikeRightHand;
            this.infinite = infinite;
            this.noDamage = noDamage;
            this.lockedYaw = lockedYaw;
            this.totalTicksLeft = GrabConfig.get().getMaxGrabTicks();
            this.windowTicksLeft = GrabConfig.get().getPunchWindowTicks();
            this.punchCooldown = 0;
            this.punchCount = 0;
        }
    }

    private static final Map<UUID, GrabSession> SESSIONS = new ConcurrentHashMap<>();

    private GrabCombatSystem() {}

    public static boolean isHolding(ServerPlayer player) {
        return player != null && SESSIONS.containsKey(player.getUUID());
    }

    public static boolean isGrabbed(LivingEntity entity) {
        if (entity == null) return false;
        UUID id = entity.getUUID();
        for (GrabSession s : SESSIONS.values()) {
            if (s.targetUuid.equals(id)) {
                return true;
            }
        }
        return false;
    }

    public static void handleAction(ServerPlayer player, byte action) {
        if (player == null || !player.isAlive() || player.isSpectator() || isGrabbed(player)) {
            return;
        }
        switch (action) {
            case ACTION_TOGGLE_GRAB -> toggleOrStartGrab(player);
            case ACTION_PUNCH -> performPunch(player);
            case ACTION_RELEASE -> release(player, false);
            default -> {}
        }
    }

    private static void toggleOrStartGrab(ServerPlayer player) {
        if (SESSIONS.containsKey(player.getUUID())) {
            release(player, false);
            return;
        }
        // Grab is available by default; wearing a creative gauntlet grants 100% chance,
        // infinite hold duration, and optional zero-damage testing mode.
        boolean creativeGauntlet = GrabGauntletItem.isEquipped(player);
        boolean noDamage = GrabGauntletItem.isNoDamageEquipped(player);
        LivingEntity target = findGrabTarget(player);
        if (target == null) {
            return;
        }
        // Avoid double-grabbing the same target
        for (GrabSession existing : SESSIONS.values()) {
            if (existing.targetUuid.equals(target.getUUID())) {
                return;
            }
        }
        // Consuming posture stagger cleanly when grabbing a staggered enemy
        if (PostureCombatSystem.isStaggered(target)) {
            PostureCombatSystem.clearStagger(target, player);
        }
        boolean wasNoAi = false;
        if (target instanceof Mob mob) {
            wasNoAi = mob.isNoAi();
            mob.getPersistentData().putBoolean(TAG_GRAB_PREV_NOAI, wasNoAi);
            mob.setNoAi(true);
            mob.setTarget(null);
        }
        // Directional grab detection (Doom glory-kill style):
        // Determine whether the target is more to the player's right or left side.
        // In MC coords, forward = (-sin(yaw), 0, cos(yaw)), right = (-cos(yaw), 0, -sin(yaw)).
        float yawRad = (float) Math.toRadians(player.getYRot());
        double rightX = -Mth.cos(yawRad);
        double rightZ = -Mth.sin(yawRad);
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        double sideDot = dx * rightX + dz * rightZ;
        // Target more to the RIGHT -> grab with right hand, strike with left hand (strikeRightHand = false)
        // Target more to the LEFT / center -> grab with left hand, strike with right hand (strikeRightHand = true)
        boolean strikeRightHand = sideDot <= 0.0;

        // Play native baked Epic Fight holding animation matching Blockbench 1-to-1
        boolean wasEf = startHolderGrabAnimation(player, strikeRightHand);

        float lockedYaw = player.getYRot();
        GrabSession session = new GrabSession(player, target, wasNoAi, wasEf, strikeRightHand, creativeGauntlet, noDamage, lockedYaw);
        SESSIONS.put(player.getUUID(), session);
        snapTargetToHoldPosition(player, target, lockedYaw);

        // Initial stagger animation on grabbed target
        playTargetHitAnimation(target, false);
        player.level().playSound(null, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
            SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.9f, 0.75f);

        broadcastState(player, session, true, false);
    }

    private static LivingEntity findGrabTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().expandTowards(look.scale(GRAB_RANGE)).inflate(1.2);

        List<LivingEntity> candidates = player.level().getEntitiesOfClass(
            LivingEntity.class,
            box,
            e -> e != player
                && e.isAlive()
                && !e.isSpectator()
                && !(e instanceof net.minecraft.world.entity.player.Player p && p.isCreative())
                && !com.swampwanderer.classes.ClassAllyHelper.isAlly(player, e)
                && !BloodsandBastionCombat.isUnpullable(e)
                && e.getMaxHealth() < 150.0f
                && !com.swampwanderer.block.LocationBarrierBlock.crossesBarrier(player.level(), player.getX(), player.getZ(), e.getX(), e.getZ())
        );
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : candidates) {
            Vec3 center = e.position().add(0.0, e.getBbHeight() * 0.55, 0.0);
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist > GRAB_RANGE + 0.6 || dist < 0.05) {
                continue;
            }
            double dot = to.normalize().dot(look);
            if (dot < 0.45) {
                continue;
            }
            double score = dist - dot * 1.1;
            if (PostureCombatSystem.isStaggered(e)) {
                score -= 2.0; // Prioritize staggered targets for quick grab finishers
            }
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private static void performPunch(ServerPlayer player) {
        GrabSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.punchCooldown > 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity ent = level.getEntity(session.targetId);
        if (!(ent instanceof LivingEntity target) || !target.isAlive()) {
            release(player, false);
            return;
        }

        // Reset ONLY the punch window (add 10 ticks so the 1.5s window counts from fist contact at t=0.5s).
        session.windowTicksLeft = GrabConfig.get().getPunchWindowTicks() + 6;
        session.punchCooldown = PUNCH_COOLDOWN_TICKS;
        int hitIdx = session.punchCount++;
        boolean heavy = (hitIdx % 3 == 2);

        // Play native baked Epic Fight punch animation (exact 1.0s clip from Blockbench)
        playHolderPunchAnimation(player, session.strikeRightHand);

        // Schedule damage, crunch sound, and particles at t = 0.300s (6 ticks) — exact Blockbench impact frame!
        session.impactTicks = 6;
        session.pendingHeavy = heavy;
        session.holdReturnTicks = 12;

        broadcastState(player, session, true, true);
    }

    private static void applyScheduledPunchImpact(ServerPlayer player, GrabSession session, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        boolean heavy = session.pendingHeavy;
        if (!session.noDamage) {
            Vec3 savedPos = target.position();
            float baseDmg = GrabConfig.get().punchDamage;
            WeaponAbilitySystem.dealDamage(
                player, target, ABILITY_GRAB_PUNCH,
                player.damageSources().playerAttack(player), heavy ? baseDmg * 1.35f : baseDmg
            );
            if (target.isAlive()) {
                target.setPos(savedPos.x, savedPos.y, savedPos.z);
                target.setDeltaMovement(Vec3.ZERO);
                target.hurtMarked = true;
            }
        }

        double px = target.getX();
        double py = target.getY() + target.getBbHeight() * 0.78;
        double pz = target.getZ();
        level.playSound(null, px, py, pz,
            heavy ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG,
            SoundSource.PLAYERS, 1.0f, heavy ? 0.78f : 0.92f);
        level.sendParticles(ParticleTypes.CRIT, px, py, pz, heavy ? 14 : 8, 0.22, 0.22, 0.22, 0.12);
        level.sendParticles(ParticleTypes.CLOUD, px, py, pz, 4, 0.16, 0.12, 0.16, 0.04);
    }

    private static void snapTargetToHoldPosition(ServerPlayer player, LivingEntity target, float lockedYaw) {
        float yawRad = (float) Math.toRadians(lockedYaw);
        double fx = -Mth.sin(yawRad);
        double fz = Mth.cos(yawRad);
        double holdDist = GrabConfig.get().holdDistance;
        double tx = player.getX() + fx * holdDist;
        double tz = player.getZ() + fz * holdDist;
        double ty = player.getY();

        // Freeze holder horizontal movement during grab and keep facing the target's eyes
        Vec3 pVel = player.getDeltaMovement();
        player.setDeltaMovement(0.0, Math.min(0.0, pVel.y), 0.0);
        player.hurtMarked = true;
        player.setYRot(lockedYaw);
        player.setYHeadRot(lockedYaw);
        player.setYBodyRot(lockedYaw);
        double eyeDy = (target.getEyeY()) - player.getEyeY();
        float facePitch = (float) -Math.toDegrees(Math.atan2(eyeDy, Math.max(0.1, holdDist)));
        player.setXRot(Mth.clamp(facePitch, -40.0f, 40.0f));

        target.setDeltaMovement(Vec3.ZERO);
        target.teleportTo(tx, ty, tz);
        target.hurtMarked = true;
        target.fallDistance = 0.0f;

        // Face target directly at player
        float faceYaw = (float) (Mth.atan2(player.getZ() - tz, player.getX() - tx) * (180.0 / Math.PI)) - 90.0f;
        target.setYRot(faceYaw);
        target.setYHeadRot(faceYaw);
        target.setYBodyRot(faceYaw);
    }

    private static LivingEntity findSessionTarget(net.minecraft.server.MinecraftServer server, GrabSession session) {
        if (server == null || session == null) {
            return null;
        }
        ServerLevel dimLevel = server.getLevel(session.targetDim);
        if (dimLevel != null) {
            Entity byUuid = dimLevel.getEntity(session.targetUuid);
            if (byUuid instanceof LivingEntity le) {
                return le;
            }
            Entity byId = dimLevel.getEntity(session.targetId);
            if (byId instanceof LivingEntity le && le.getUUID().equals(session.targetUuid)) {
                return le;
            }
        }
        for (ServerLevel sl : server.getAllLevels()) {
            Entity byUuid = sl.getEntity(session.targetUuid);
            if (byUuid instanceof LivingEntity le) {
                return le;
            }
        }
        return null;
    }

    private static void releaseSession(net.minecraft.server.MinecraftServer server, UUID holderUuid, boolean pushAway) {
        GrabSession session = SESSIONS.remove(holderUuid);
        if (session == null || server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(holderUuid);
        LivingEntity target = findSessionTarget(server, session);
        if (target != null) {
            if (target instanceof Mob mob) {
                mob.setNoAi(session.targetWasNoAi);
                mob.getPersistentData().remove(TAG_GRAB_PREV_NOAI);
            }
            if (pushAway && player != null && target.isAlive() && target.level() == player.level()) {
                Vec3 push = player.getLookAngle().normalize().scale(0.45);
                target.setDeltaMovement(push.x, 0.18, push.z);
                target.hurtMarked = true;
            }
        }
        if (player != null) {
            stopHolderGrabAnimation(player, session.holderWasEpicFightMode);
            broadcastState(player, session, false, false);
        } else if (target != null) {
            var payload = new ProgressionNetwork.GrabStatePayload(
                session.holderId, session.targetId, false, 0, 0, false, session.strikeRightHand
            );
            PacketDistributor.sendToPlayersTrackingEntity(target, payload);
        }
    }

    private static void release(ServerPlayer player, boolean pushAway) {
        if (player != null) {
            releaseSession(player.getServer(), player.getUUID(), pushAway);
        }
    }

    private static void broadcastState(ServerPlayer holder, GrabSession session, boolean active, boolean punched) {
        int sendTotal = session.infinite ? -1 : session.totalTicksLeft;
        int sendWindow = session.infinite ? -1 : session.windowTicksLeft;
        var payload = new ProgressionNetwork.GrabStatePayload(
            session.holderId,
            session.targetId,
            active,
            sendTotal,
            sendWindow,
            punched,
            session.strikeRightHand
        );
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(holder, payload);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        var server = event.getServer();
        List<UUID> toRelease = new ArrayList<>();
        List<UUID> toReleaseNoPush = new ArrayList<>();

        for (Map.Entry<UUID, GrabSession> entry : SESSIONS.entrySet()) {
            GrabSession s = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(s.holderUuid);
            if (player == null || !player.isAlive() || player.isSpectator()) {
                toReleaseNoPush.add(s.holderUuid);
                continue;
            }
            Entity ent = player.serverLevel().getEntity(s.targetId);
            if (!(ent instanceof LivingEntity target) || !target.isAlive() || target.level() != player.level()) {
                toReleaseNoPush.add(s.holderUuid);
                continue;
            }

            if (!s.infinite) {
                s.totalTicksLeft--;
                s.windowTicksLeft--;
            }
            if (s.punchCooldown > 0) {
                s.punchCooldown--;
            }
            if (s.impactTicks > 0) {
                s.impactTicks--;
                if (s.impactTicks == 0) {
                    applyScheduledPunchImpact(player, s, target);
                    if (!target.isAlive()) {
                        toReleaseNoPush.add(s.holderUuid);
                        continue;
                    }
                }
            }
            if (s.holdReturnTicks > 0) {
                s.holdReturnTicks--;
                if (s.holdReturnTicks == 0) {
                    playHolderHoldAnimation(player, s.strikeRightHand);
                }
            }

            if (!s.infinite && (s.totalTicksLeft <= 0 || s.windowTicksLeft <= 0)) {
                toRelease.add(s.holderUuid);
                continue;
            }

            snapTargetToHoldPosition(player, target, s.lockedYaw);
            // Sync every 4 ticks to keep client HUD timers crisp without spamming packets
            if (!s.infinite && s.totalTicksLeft % 4 == 0) {
                broadcastState(player, s, true, false);
            }
        }

        for (UUID id : toReleaseNoPush) {
            releaseSession(server, id, false);
        }
        for (UUID id : toRelease) {
            releaseSession(server, id, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            release(sp, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            release(sp, false);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        var server = event.getServer();
        for (UUID id : new ArrayList<>(SESSIONS.keySet())) {
            releaseSession(server, id, false);
        }
        SESSIONS.clear();
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        var pd = mob.getPersistentData();
        if (!pd.contains(TAG_GRAB_PREV_NOAI)) {
            return;
        }
        UUID mobId = mob.getUUID();
        boolean activelyHeld = false;
        for (GrabSession s : SESSIONS.values()) {
            if (mobId.equals(s.targetUuid)) {
                activelyHeld = true;
                break;
            }
        }
        if (!activelyHeld) {
            mob.setNoAi(pd.getBoolean(TAG_GRAB_PREV_NOAI));
            pd.remove(TAG_GRAB_PREV_NOAI);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer sp) {
            GrabSession session = SESSIONS.get(sp.getUUID());
            if (session != null && session.noDamage) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof ServerPlayer sp && SESSIONS.containsKey(sp.getUUID())) {
            release(sp, false);
            return;
        }
        UUID deadId = dead.getUUID();
        for (GrabSession s : new ArrayList<>(SESSIONS.values())) {
            if (s.targetUuid.equals(deadId) && dead.getServer() != null) {
                releaseSession(dead.getServer(), s.holderUuid, false);
            }
        }
    }

    private static boolean startHolderGrabAnimation(ServerPlayer player, boolean strikeRightHand) {
        if (!ModList.get().isLoaded("epicfight")) {
            return false;
        }
        return EpicFightGrabBridge.startGrabStance(player, strikeRightHand);
    }

    private static void playHolderHoldAnimation(ServerPlayer player, boolean strikeRightHand) {
        if (ModList.get().isLoaded("epicfight")) {
            EpicFightGrabBridge.playHold(player, strikeRightHand);
        }
    }

    private static void playHolderPunchAnimation(ServerPlayer player, boolean strikeRightHand) {
        if (ModList.get().isLoaded("epicfight")) {
            EpicFightGrabBridge.playPunch(player, strikeRightHand);
        }
    }

    private static void stopHolderGrabAnimation(ServerPlayer player, boolean restoreVanilla) {
        if (!ModList.get().isLoaded("epicfight")) {
            return;
        }
        EpicFightGrabBridge.stopGrabStance(player, restoreVanilla);
    }

    private static void playTargetHitAnimation(LivingEntity target, boolean heavy) {
        if (!ModList.get().isLoaded("epicfight")) {
            return;
        }
        EpicFightGrabBridge.playHitReaction(target, heavy);
    }

    /**
     * Isolated Epic Fight bridge so the mod never hard-crashes if Epic Fight classes aren't loaded.
     */
    private static final class EpicFightGrabBridge {
        static boolean startGrabStance(ServerPlayer player, boolean strikeRightHand) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                if (patch == null) {
                    return false;
                }
                boolean wasVanilla = !patch.isEpicFightMode();
                if (wasVanilla) {
                    patch.toEpicFightMode(true);
                }
                playHold(player, strikeRightHand);
                return wasVanilla;
            } catch (Throwable t) {
                // Optional Epic Fight runtime combat bridge
                LOGGER.warn("[GrabCombat] Failed to start Epic Fight grab stance for {}", player.getScoreboardName(), t);
            }
            return false;
        }

        static void playHold(ServerPlayer player, boolean strikeRightHand) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                if (patch == null) return;
                var anim = strikeRightHand
                    ? com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_RIGHT
                    : com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_LEFT;
                if (anim != null) {
                    patch.playAnimationSynchronized(anim, 0.04f);
                }
            } catch (Throwable t) {
                // Optional Epic Fight runtime combat bridge
                LOGGER.warn("[GrabCombat] Failed to play Epic Fight grab hold animation for {}", player.getScoreboardName(), t);
            }
        }

        static void playPunch(ServerPlayer player, boolean strikeRightHand) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                if (patch == null) return;
                var anim = strikeRightHand
                    ? com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_RIGHT
                    : com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_LEFT;
                if (anim != null) {
                    patch.playAnimationSynchronized(anim, 0.02f);
                }
            } catch (Throwable t) {
                // Optional Epic Fight runtime combat bridge
                LOGGER.warn("[GrabCombat] Failed to play Epic Fight grab punch animation for {}", player.getScoreboardName(), t);
            }
        }

        static void stopGrabStance(ServerPlayer player, boolean restoreVanilla) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                if (patch == null) {
                    return;
                }
                if (com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_RIGHT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_RIGHT);
                if (com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_LEFT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_HOLD_LEFT);
                if (com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_RIGHT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_RIGHT);
                if (com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_LEFT != null) patch.getAnimator().stopPlaying(com.swampwanderer.compat.EpicFightCompat.GRAB_PUNCH_LEFT);
                if (yesman.epicfight.gameasset.Animations.BIPED_IDLE != null) {
                    patch.playAnimationSynchronized(yesman.epicfight.gameasset.Animations.BIPED_IDLE, 0.12f);
                }
                if (restoreVanilla && patch.isEpicFightMode()) {
                    patch.toVanillaMode(true);
                }
            } catch (Throwable t) {
                // Optional Epic Fight runtime combat bridge
                LOGGER.warn("[GrabCombat] Failed to stop Epic Fight grab stance for {}", player.getScoreboardName(), t);
            }
        }

        static void playHitReaction(LivingEntity target, boolean heavy) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    target, yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
                if (patch == null) {
                    return;
                }
                var anim = heavy
                    ? yesman.epicfight.gameasset.Animations.BIPED_HIT_LONG
                    : yesman.epicfight.gameasset.Animations.BIPED_HIT_SHORT;
                if (anim != null) {
                    patch.playAnimationSynchronized(anim, 0.0f);
                }
            } catch (Throwable t) {
                // Optional Epic Fight runtime combat bridge
                LOGGER.warn("[GrabCombat] Failed to play Epic Fight hit reaction on {}", target.getType(), t);
            }
        }
    }
}
