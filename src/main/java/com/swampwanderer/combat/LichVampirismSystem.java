package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Lich Katana Vampirism strike system:
 * - Press Z to arm the next melee attack (1.5x slower swing via -33.33% attack speed).
 * - Hold Z + Mouse Wheel to choose heal tier: 10% / 20% / 30% / 40% / 50% of max HP.
 * - On melee hit: restores selected % of max HP.
 * - On miss (swing finishes without landing a hit): drains progressive HP penalty
 *   (-15% / -30% / -50% / -75% of max HP, min 1 HP; at 50% tier leaves exactly 1 HP).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class LichVampirismSystem {
    public static final byte ACTION_TOGGLE = 0;
    public static final byte ACTION_SET_TIER = 1;
    public static final byte ACTION_SWING_START = 2;

    public static final double[] HEAL_PCTS = { 0.10, 0.20, 0.30, 0.40, 0.50 };
    public static final double[] MISS_PENALTY_PCTS = { 0.15, 0.30, 0.50, 0.75, 1.00 };

    private static final ResourceLocation SLOW_ATTACK_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_vampirism_slow");
    // -1/3 attack speed => speed becomes 2/3 => swing duration is exactly 1.5x slower
    private static final double SLOW_ATTACK_DELTA = -1.0 / 3.0;

    private static final class VampirismState {
        int tier = 0;
        boolean armed = false;
        boolean swingInProgress = false;
        boolean swingHit = false;
        long swingEndTick = 0L;
    }

    private static final Map<UUID, VampirismState> STATES = new ConcurrentHashMap<>();

    private LichVampirismSystem() {}

    public static int clampTier(int tier) {
        return Mth.clamp(tier, 0, HEAL_PCTS.length - 1);
    }

    public static int getHealPercent(int tier) {
        return (int) Math.round(HEAL_PCTS[clampTier(tier)] * 100.0);
    }

    public static int getMissPenaltyPercent(int tier) {
        return (int) Math.round(MISS_PENALTY_PCTS[clampTier(tier)] * 100.0);
    }

    /**
     * Computes remaining HP after a missed Vampirism strike.
     * Tiers 0..3 subtract 15%/30%/50%/75% of maxHp (clamped to min 1.0 HP).
     * Tier 4 (50% heal) always drops the player to exactly 1.0 HP.
     */
    public static float computeMissRemainingHp(float currentHp, float maxHp, int tier) {
        int idx = clampTier(tier);
        if (idx >= MISS_PENALTY_PCTS.length - 1) {
            return Math.min(currentHp, 1.0f);
        }
        float drain = (float) (Math.max(1.0f, maxHp) * MISS_PENALTY_PCTS[idx]);
        return Math.max(1.0f, currentHp - drain);
    }

    private static boolean isHoldingLichKatana(ServerPlayer player) {
        return player != null && player.getMainHandItem().getItem() instanceof LichBlackKatanaItem;
    }

    private static VampirismState state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), k -> new VampirismState());
    }

    private static void sync(ServerPlayer player, VampirismState st) {
        PacketDistributor.sendToPlayer(
            player,
            new ProgressionNetwork.LichVampirismSyncPayload(st.armed, st.swingInProgress, st.tier)
        );
    }

    private static void setSlowModifier(ServerPlayer player, boolean active) {
        AttributeInstance inst = player.getAttribute(Attributes.ATTACK_SPEED);
        if (inst == null) return;
        inst.removeModifier(SLOW_ATTACK_MOD_ID);
        if (active) {
            inst.addTransientModifier(new AttributeModifier(
                SLOW_ATTACK_MOD_ID, SLOW_ATTACK_DELTA, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
            ));
        }
    }

    public static void handleAction(ServerPlayer player, byte action, int tier) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        VampirismState st = state(player);
        int clamped = clampTier(tier);
        switch (action) {
            case ACTION_SET_TIER -> {
                if (!st.swingInProgress) {
                    st.tier = clamped;
                    sync(player, st);
                }
            }
            case ACTION_TOGGLE -> {
                if (!isHoldingLichKatana(player) || st.swingInProgress) {
                    return;
                }
                st.tier = clamped;
                st.armed = !st.armed;
                setSlowModifier(player, st.armed);
                if (st.armed && player.level() instanceof ServerLevel sl) {
                    sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.55f, 0.8f);
                    sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                        player.getX(), player.getY() + 1.0, player.getZ(), 14, 0.35, 0.45, 0.35, 0.04);
                }
                sync(player, st);
            }
            case ACTION_SWING_START -> onKatanaAttackStarted(player);
            default -> {}
        }
    }

    public static void onKatanaAttackStarted(ServerPlayer player) {
        if (player == null || !isHoldingLichKatana(player)) {
            return;
        }
        VampirismState st = STATES.get(player.getUUID());
        if (st == null || !st.armed || st.swingInProgress) {
            return;
        }
        st.armed = false;
        st.swingInProgress = true;
        st.swingHit = false;
        double spd = Math.max(0.4, player.getAttributeValue(Attributes.ATTACK_SPEED));
        int windowTicks = Mth.clamp((int) Math.round((20.0 / spd) * 1.2), 14, 34);
        st.swingEndTick = player.level().getGameTime() + windowTicks;
        sync(player, st);
    }

    private static void applyMissPenalty(ServerPlayer player, VampirismState st) {
        int tier = st.tier;
        st.armed = false;
        st.swingInProgress = false;
        st.swingHit = false;
        setSlowModifier(player, false);

        if (!player.isCreative() && !player.isSpectator()) {
            float newHp = computeMissRemainingHp(player.getHealth(), player.getMaxHealth(), tier);
            player.setHealth(newHp);
        }
        if (player.level() instanceof ServerLevel sl) {
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.9f, 0.75f);
            sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.3, 0.4, 0.3, 0.1);
        }
        sync(player, st);
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0.0f) {
            return;
        }
        DamageSource src = event.getSource();
        if (!(src.getEntity() instanceof ServerPlayer player)
                || event.getEntity() == player
                || !src.isDirect()
                || src.getDirectEntity() != player
                || WeaponAbilitySystem.isWeaponAbility(src)
                || !isHoldingLichKatana(player)) {
            return;
        }
        VampirismState st = STATES.get(player.getUUID());
        if (st == null || (!st.swingInProgress && !st.armed)) {
            return;
        }
        int tier = st.tier;
        st.swingHit = true;
        st.armed = false;
        st.swingInProgress = false;
        setSlowModifier(player, false);

        float healAmount = (float) (player.getMaxHealth() * HEAL_PCTS[clampTier(tier)]);
        player.heal(healAmount);
        if (player.level() instanceof ServerLevel sl) {
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.9f, 1.3f);
            sl.sendParticles(ParticleTypes.HEART,
                player.getX(), player.getY() + 1.2, player.getZ(), 6, 0.35, 0.35, 0.35, 0.05);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                event.getEntity().getX(), event.getEntity().getY() + 1.0, event.getEntity().getZ(),
                18, 0.35, 0.45, 0.35, 0.06);
        }
        ProgressionNetwork.sendCombatFeel(player, PostureCombatSystem.KIND_RIPOSTE, 0.55f, 3);
        sync(player, st);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        VampirismState st = STATES.get(player.getUUID());
        if (st == null || (!st.armed && !st.swingInProgress)) {
            return;
        }
        if (!isHoldingLichKatana(player)) {
            if (st.swingInProgress && !st.swingHit) {
                applyMissPenalty(player, st);
            } else {
                st.armed = false;
                setSlowModifier(player, false);
                sync(player, st);
            }
            return;
        }
        if (st.swingInProgress && player.level().getGameTime() >= st.swingEndTick) {
            if (!st.swingHit) {
                applyMissPenalty(player, st);
            } else {
                st.swingInProgress = false;
                setSlowModifier(player, false);
                sync(player, st);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            setSlowModifier(sp, false);
            STATES.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            setSlowModifier(sp, false);
            STATES.remove(sp.getUUID());
        }
    }
}
