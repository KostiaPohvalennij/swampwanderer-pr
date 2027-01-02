package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Server-authoritative basic Quen Sign for Mages (Witcher-style):
 * press keybind -> wraps player in custom golden energy arcs & sparks -> absorbs 1 full hit and shatters.
 * Completely independent from Lich Katana's active spherical Quen shield.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class MageQuenSystem {
    public static final String ABILITY_ID = "mage_quen";
    public static final float MANA_COST_RATIO = 0.50f;
    public static final int DURATION_TICKS = 20 * 20;
    public static final long COOLDOWN_TICKS = 20L * 10;
    public static final long SHATTER_GRACE_TICKS = 4L;

    private static final Map<UUID, Long> COOLDOWN_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SHATTER_GRACE_END = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_HIT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_HIT_SRC = new ConcurrentHashMap<>();

    private MageQuenSystem() {}

    public static boolean canUseMageQuen(PlayerClassData classData, boolean creative) {
        if (creative) {
            return true;
        }
        if (classData == null) {
            return false;
        }
        ClassType center = classData.getCenterClass();
        return center != null && center.allowsMageSlot();
    }

    public static float computeManaCost(float maxMana) {
        return Math.max(1.0f, maxMana * MANA_COST_RATIO);
    }

    public static long remainingCooldownTicks(long cooldownEndTick, long nowTick) {
        return Math.max(0L, cooldownEndTick - nowTick);
    }

    public static void activate(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        if (!canUseMageQuen(data.getClassData(), player.isCreative())) {
            player.displayClientMessage(
                Component.translatable("message.swampwanderer.mage_quen.class_required").withStyle(ChatFormatting.RED),
                true
            );
            return;
        }
        if (player.hasEffect(SwampWandererMod.MAGE_QUEN_WARD) || player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
            return;
        }

        long now = player.level().getGameTime();
        long remCd = remainingCooldownTicks(COOLDOWN_END_TICK.getOrDefault(player.getUUID(), 0L), now);
        if (remCd > 0L && !player.isCreative()) {
            player.displayClientMessage(
                Component.translatable(
                    "message.swampwanderer.mage_quen.cooldown",
                    String.format(Locale.ROOT, "%.1f", remCd / 20.0)
                ).withStyle(ChatFormatting.RED),
                true
            );
            return;
        }

        float manaCost = computeManaCost(IronsSpellbooksCompat.getMaxMana(player));
        if (!player.isCreative() && !WeaponAbilitySystem.tryConsumeMana(player, ABILITY_ID, manaCost)) {
            player.displayClientMessage(
                Component.translatable("message.swampwanderer.mage_quen.no_mana", Math.round(manaCost))
                    .withStyle(ChatFormatting.AQUA),
                true
            );
            return;
        }

        COOLDOWN_END_TICK.put(player.getUUID(), now + COOLDOWN_TICKS);
        SHATTER_GRACE_END.remove(player.getUUID());
        // visible=false hides vanilla potion swirl bubbles; custom particles & 3D arcs handle all visuals
        player.addEffect(new MobEffectInstance(
            SwampWandererMod.MAGE_QUEN_WARD, DURATION_TICKS, 0, false, false, true
        ));

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.75f, 1.35f);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.15f);
        spawnActivationBurst(level, player);

        player.displayClientMessage(
            Component.translatable("message.swampwanderer.mage_quen.activated").withStyle(ChatFormatting.GOLD),
            true
        );
    }

    /**
     * Intercepts a single incoming hit, negating all damage and shattering the ward with custom particles.
     * Deduplicates per (gameTime, DamageSource identity) and applies a 4-tick shatter grace window
     * so Epic Fight TAKE_DAMAGE_INCOME + NeoForge LivingIncomingDamageEvent never leak the same hit.
     */
    public static boolean handleIncomingDamage(ServerPlayer player, DamageSource source, float dmg) {
        if (player == null || dmg <= 0.0f) {
            return false;
        }
        if (source != null && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        int srcHash = System.identityHashCode(source);

        // Same-hit dedupe or brief shatter grace against simultaneous multi-component damage from the absorbed blow
        if (LAST_HIT_TICK.getOrDefault(id, -1L) == now && LAST_HIT_SRC.getOrDefault(id, 0) == srcHash) {
            return true;
        }
        if (now <= SHATTER_GRACE_END.getOrDefault(id, -1L)) {
            return true;
        }
        if (!player.hasEffect(SwampWandererMod.MAGE_QUEN_WARD)) {
            return false;
        }

        LAST_HIT_TICK.put(id, now);
        LAST_HIT_SRC.put(id, srcHash);
        SHATTER_GRACE_END.put(id, now + SHATTER_GRACE_TICKS);
        player.removeEffect(SwampWandererMod.MAGE_QUEN_WARD);

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0f, 1.25f);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.55f, 1.55f);
        spawnShatterBurst(level, player);
        return true;
    }

    private static void spawnActivationBurst(ServerLevel level, ServerPlayer player) {
        double cx = player.getX();
        double cy = player.getY() + player.getBbHeight() * 0.52;
        double cz = player.getZ();
        var spark = SwampWandererMod.QUEN_SPARK.get();
        var arc = SwampWandererMod.QUEN_ARC.get();
        for (int i = 0; i < 16; i++) {
            double ang = (Math.PI * 2.0 * i) / 16.0;
            double r = 0.52;
            double py = player.getY() + 0.25 + (i % 4) * 0.36;
            level.sendParticles(spark, cx + Math.cos(ang) * r, py, cz + Math.sin(ang) * r, 1, 0.04, 0.06, 0.04, 0.02);
        }
        level.sendParticles(arc, cx, cy, cz, 8, 0.36, 0.52, 0.36, 0.02);
    }

    private static void spawnShatterBurst(ServerLevel level, ServerPlayer player) {
        double cx = player.getX();
        double cy = player.getY() + player.getBbHeight() * 0.52;
        double cz = player.getZ();
        var shard = SwampWandererMod.QUEN_SHARD.get();
        var spark = SwampWandererMod.QUEN_SPARK.get();
        var arc = SwampWandererMod.QUEN_ARC.get();
        for (int i = 0; i < 14; i++) {
            double ang = (Math.PI * 2.0 * i) / 14.0;
            double vx = Math.cos(ang) * 0.22;
            double vz = Math.sin(ang) * 0.22;
            double vy = 0.05 + ((i % 3) - 1) * 0.09;
            level.sendParticles(shard, cx + vx * 1.4, cy + vy, cz + vz * 1.4, 0, vx, vy, vz, 1.0);
        }
        level.sendParticles(spark, cx, cy, cz, 20, 0.42, 0.55, 0.42, 0.14);
        level.sendParticles(arc, cx, cy, cz, 10, 0.45, 0.55, 0.45, 0.06);
    }

    private static void clearPlayer(UUID id) {
        COOLDOWN_END_TICK.remove(id);
        SHATTER_GRACE_END.remove(id);
        LAST_HIT_TICK.remove(id);
        LAST_HIT_SRC.remove(id);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayer(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            clearPlayer(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        COOLDOWN_END_TICK.clear();
        SHATTER_GRACE_END.clear();
        LAST_HIT_TICK.clear();
        LAST_HIT_SRC.clear();
    }
}
