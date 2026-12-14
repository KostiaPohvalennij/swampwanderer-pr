package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Assassin stealth, footstep/vibration suppression, mob visibility/aggro forgetting,
 * backstab stun, Phantom Strikes, and safe Invisibility duration doubling.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class AssassinStealthEvents {
    private static final String TAG_BACKSTAB_UNTIL = "swampwanderer_backstab_until";
    private static final String TAG_STUN_NOAI_UNTIL = "swampwanderer_stun_noai_until";
    private static final String TAG_PHANTOM_HITS = "swampwanderer_phantom_hits";
    private static final String TAG_PHANTOM_EXPIRY = "swampwanderer_phantom_expiry";
    private static final String TAG_UNSEEN_TICKS = "swampwanderer_unseen_ticks";

    private AssassinStealthEvents() {}

    @SubscribeEvent
    public static void onMobEffectAdded(MobEffectEvent.Added event) {
        if (SpecializationPerkEvents.isApplyingScaledEffect()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player
            && !player.level().isClientSide()
            && event.getEffectInstance().is(MobEffects.INVISIBILITY)) {
            PlayerProgressionData data = ProgressionEvents.getData(player);
            if (!SpecializationType.hasFullInvisibilityUnlocked(data)) {
                return;
            }
            MobEffectInstance cur = event.getEffectInstance();
            if (cur.isInfiniteDuration() || cur.getDuration() <= 0) {
                return;
            }
            int doubledDuration = Math.min(20 * 60 * 60, cur.getDuration() * 2);
            if (doubledDuration > cur.getDuration()) {
                // Mutate new instance in place via update() to avoid recursive addEffect() doubling.
                cur.update(new MobEffectInstance(
                    cur.getEffect(),
                    doubledDuration,
                    cur.getAmplifier(),
                    cur.isAmbient(),
                    cur.isVisible(),
                    cur.showIcon()
                ));
            }
        }
    }

    @SubscribeEvent
    public static void onPlaySoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (event.getEntity() instanceof Player player && event.getSound() != null) {
            String path = event.getSound().value().getLocation().getPath();
            if (path.contains(".step") || path.endsWith("_step")) {
                PlayerProgressionData data = getProgressionData(player);
                if (data == null) {
                    return;
                }
                double red = SpecializationType.computeCombinedProfile(data).stepSoundReduction();
                if (red >= 0.99) {
                    event.setCanceled(true);
                } else if (red > 0.001) {
                    event.setNewVolume(event.getNewVolume() * (float) Math.max(0.0, 1.0 - red));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        if (event.getCause() instanceof Player player) {
            boolean isMovementVibration = event.getVanillaEvent().is(GameEvent.STEP)
                || event.getVanillaEvent().is(GameEvent.HIT_GROUND)
                || event.getVanillaEvent().is(GameEvent.SPLASH)
                || event.getVanillaEvent().is(GameEvent.SWIM);
            if (!isMovementVibration) {
                return;
            }
            PlayerProgressionData data = getProgressionData(player);
            if (data == null) {
                return;
            }
            double red = SpecializationType.computeCombinedProfile(data).stepSoundReduction();
            if (red >= 0.99 || (red > 0.001 && player.getRandom().nextDouble() < red)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide()) {
            PlayerProgressionData data = ProgressionEvents.getData(player);
            double red = SpecializationType.computeCombinedProfile(data).stepSoundReduction();
            if (red > 0.001) {
                double visMult = Math.max(0.18, 1.0 - red * 0.82);
                event.modifyVisibility(visMult);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        PlayerProgressionData data = ProgressionEvents.getData(player);
        double red = SpecializationType.computeCombinedProfile(data).stepSoundReduction();
        if (red <= 0.001) {
            return;
        }
        LivingEntity mob = event.getEntity();
        if (mob.getPersistentData().getLong(TAG_BACKSTAB_UNTIL) > mob.level().getGameTime()) {
            if (mob instanceof Warden warden) {
                warden.clearAnger(player);
            }
            event.setCanceled(true);
            return;
        }
        if (mob.getLastHurtByMob() == player) {
            return;
        }
        double distSqr = mob.distanceToSqr(player);
        if (mob instanceof Warden warden) {
            double maxWardenDist = 24.0 * Math.max(0.0, 1.0 - red);
            if (red >= 0.99 || distSqr > maxWardenDist * maxWardenDist) {
                warden.clearAnger(player);
                event.setCanceled(true);
                return;
            }
        }
        double closeRange = Math.max(2.5, 6.5 - red * 4.0);
        if (distSqr > closeRange * closeRange && ProgressionEvents.isBehindTarget(player, mob)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        long stunUntil = mob.getPersistentData().getLong(TAG_STUN_NOAI_UNTIL);
        if (stunUntil > 0L) {
            if (mob.level().getGameTime() < stunUntil) {
                if (!mob.isNoAi()) {
                    mob.setNoAi(true);
                }
                return;
            } else {
                mob.setNoAi(false);
                mob.getPersistentData().remove(TAG_STUN_NOAI_UNTIL);
            }
        }
        if (mob.hasEffect(SwampWandererMod.ROOT_STUN)) {
            mob.getNavigation().stop();
        }
        if (mob.getPersistentData().getLong(TAG_BACKSTAB_UNTIL) > mob.level().getGameTime()) {
            if (mob.getTarget() instanceof Player p && mob instanceof Warden warden) {
                warden.clearAnger(p);
            }
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            return;
        }
        if (mob.getTarget() instanceof Player player) {
            PlayerProgressionData data = ProgressionEvents.getData(player);
            double red = SpecializationType.computeCombinedProfile(data).stepSoundReduction();
            if (red > 0.001) {
                if (mob instanceof Warden warden) {
                    int ticks = warden.getPersistentData().getInt(TAG_UNSEEN_TICKS) + 1;
                    warden.getPersistentData().putInt(TAG_UNSEEN_TICKS, ticks);
                    int forgetTicks = (int) Math.round(25.0 + Math.max(0.0, 1.0 - red) * 75.0);
                    double maxWardenDist = 24.0 * Math.max(0.0, 1.0 - red);
                    boolean outOfEarshot = warden.distanceToSqr(player) > maxWardenDist * maxWardenDist;
                    if ((ticks >= forgetTicks || outOfEarshot) && warden.getLastHurtByMob() != player) {
                        warden.clearAnger(player);
                        warden.setTarget(null);
                        warden.getPersistentData().putInt(TAG_UNSEEN_TICKS, 0);
                    }
                } else if (!mob.hasLineOfSight(player)) {
                    int ticks = mob.getPersistentData().getInt(TAG_UNSEEN_TICKS) + 1;
                    mob.getPersistentData().putInt(TAG_UNSEEN_TICKS, ticks);
                    if (ticks >= 80) {
                        mob.setTarget(null);
                        mob.setLastHurtByMob(null);
                        mob.getPersistentData().putInt(TAG_UNSEEN_TICKS, 0);
                    }
                } else {
                    mob.getPersistentData().putInt(TAG_UNSEEN_TICKS, 0);
                }
            }
        } else if (mob.getPersistentData().contains(TAG_UNSEEN_TICKS)) {
            mob.getPersistentData().remove(TAG_UNSEEN_TICKS);
        }
    }

    static void onBackstabCrit(ServerPlayer attacker, LivingEntity target) {
        if (target == null) {
            return;
        }
        applyBackstabStun(target);
        if (target instanceof Mob hitMob) {
            hitMob.getPersistentData().putLong(TAG_BACKSTAB_UNTIL, hitMob.level().getGameTime() + 55L);
            if (hitMob instanceof Warden warden) {
                clearWardenMemory(warden, attacker);
            }
        }
    }

    static void handleStealthOnAttack(
        ServerPlayer attacker,
        LivingEntity target,
        SpecializationType.StatProfile atkProf,
        boolean hitFromBehind,
        boolean didBackstabCrit
    ) {
        if (!(target instanceof Mob hitMob)) {
            return;
        }
        boolean phantomStealthApplied = false;
        if (atkProf.phantomStrikes()) {
            long gameTime = hitMob.level().getGameTime();
            var pd = hitMob.getPersistentData();
            int hits = pd.getLong(TAG_PHANTOM_EXPIRY) < gameTime ? 0 : pd.getInt(TAG_PHANTOM_HITS);
            if (hitMob.getTarget() != attacker && hits < 3) {
                pd.putInt(TAG_PHANTOM_HITS, hits + 1);
                pd.putLong(TAG_PHANTOM_EXPIRY, gameTime + 200L);
                pd.putLong(TAG_BACKSTAB_UNTIL, gameTime + 60L);
                hitMob.setTarget(null);
                hitMob.setLastHurtByMob(null);
                if (hitMob instanceof Warden warden) {
                    clearWardenMemory(warden, attacker);
                }
                phantomStealthApplied = true;
            }
        }
        if (!phantomStealthApplied && hitFromBehind
            && (atkProf.backstabCritChance() > 0.0 || atkProf.stepSoundReduction() > 0.001)) {
            long delay = didBackstabCrit ? 55L : 25L;
            hitMob.getPersistentData().putLong(TAG_BACKSTAB_UNTIL, hitMob.level().getGameTime() + delay);
            hitMob.setTarget(null);
            hitMob.setLastHurtByMob(null);
            if (hitMob instanceof Warden warden) {
                clearWardenMemory(warden, attacker);
                if (!didBackstabCrit) {
                    double rx = warden.getX() + (warden.getRandom().nextDouble() - 0.5) * 8.0;
                    double rz = warden.getZ() + (warden.getRandom().nextDouble() - 0.5) * 8.0;
                    warden.getNavigation().moveTo(rx, warden.getY(), rz, 0.75);
                }
            }
        }
    }

    private static void applyBackstabStun(LivingEntity target) {
        target.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, 35, 0, false, true, true));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 35, 4, false, false, false));
        if (target instanceof Mob mob) {
            mob.getPersistentData().putLong(TAG_STUN_NOAI_UNTIL, mob.level().getGameTime() + 35L);
            mob.setNoAi(true);
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            mob.getNavigation().stop();
            if (mob instanceof Warden warden) {
                clearWardenMemory(warden, null);
            }
        }
    }

    private static void clearWardenMemory(Warden warden, LivingEntity attacker) {
        if (attacker != null) {
            warden.clearAnger(attacker);
        }
        warden.setTarget(null);
        warden.setLastHurtByMob(null);
        var brain = warden.getBrain();
        brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        brain.eraseMemory(MemoryModuleType.ROAR_TARGET);
        brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        brain.eraseMemory(MemoryModuleType.NEAREST_ATTACKABLE);
    }

    private static PlayerProgressionData getProgressionData(Player player) {
        if (player.level().isClientSide()) {
            return FMLEnvironment.dist.isClient() ? ClientOnly.getData() : null;
        }
        return ProgressionEvents.getData(player);
    }

    private static final class ClientOnly {
        private static PlayerProgressionData getData() {
            return com.swampwanderer.client.ProgressionClientState.getData();
        }
    }
}
