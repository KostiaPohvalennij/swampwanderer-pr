package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassCombatCoreHandler;
import com.swampwanderer.classes.ClassDuelistHandler;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Sekiro-style Posture / Stagger, Perfect Guard / Parry, Guard Counter,
 * Guard Break, and Perfect Dodge (#1, #2, #32, #3, #43).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class PostureCombatSystem {
    public static final byte KIND_PERFECT_GUARD = 1;
    public static final byte KIND_GUARD_BREAK = 2;
    public static final byte KIND_POSTURE_BREAK = 3;
    public static final byte KIND_RIPOSTE = 4;
    public static final byte KIND_PERFECT_DODGE = 5;
    public static final byte KIND_BERSERK_HEAVY = 6;
    public static final byte KIND_BACKSTAB = 7;

    private static final class PostureState {
        final int entityId;
        float posture;
        float maxPosture;
        long lastHitTick;
        long staggerStartTick;
        long staggeredUntilTick;
        long guardBrokenUntilTick;
        long externalStunUntilTick;
        long guardCounterUntilTick;
        long perfectDodgeUntilTick;
        long guardStartTick;
        boolean wasGuarding;
        boolean syncedStaggerActive;
        boolean syncedGuardBrokenActive;
        long lastPerfectGuardTick = -100L;
        long lastPerfectDodgeTick = -100L;
        UUID lastAttackerUuid;

        PostureState(int entityId, float maxPosture, long now) {
            this.entityId = entityId;
            this.maxPosture = maxPosture;
            this.lastHitTick = now;
        }
    }

    private static final Map<UUID, PostureState> STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PENDING_GUARD_COUNTER_BONUS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> INTERNAL_STUN = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private PostureCombatSystem() {}

    public static boolean isApplyingInternalStun() {
        return Boolean.TRUE.equals(INTERNAL_STUN.get());
    }

    public static void runAsInternalStun(Runnable action) {
        boolean prev = Boolean.TRUE.equals(INTERNAL_STUN.get());
        INTERNAL_STUN.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            INTERNAL_STUN.set(prev);
        }
    }

    public static float computeMaxPosture(LivingEntity target) {
        CombatCoreConfig cfg = CombatCoreConfig.get();
        if (target == null) {
            return (float) cfg.minMaxPosture;
        }
        if (target instanceof Player) {
            return (float) Math.max(cfg.minMaxPosture, cfg.playerMaxPosture * ArmorWeightSystem.getPostureStabilityMult(target));
        }
        boolean isBoss = target instanceof WitherBoss
            || target instanceof EnderDragon
            || target instanceof ForgottenSwampWandererEntity
            || target.getMaxHealth() >= 150.0f;
        double mult = isBoss ? cfg.bossPosturePerHp : cfg.mobPosturePerHp;
        return (float) Math.max(cfg.minMaxPosture, target.getMaxHealth() * mult);
    }

    private static PostureState getOrCreate(LivingEntity target) {
        long now = target.level().getGameTime();
        float max = computeMaxPosture(target);
        PostureState st = STATES.computeIfAbsent(target.getUUID(), k -> new PostureState(target.getId(), max, now));
        st.maxPosture = max;
        return st;
    }

    public static void clearAllRuntimeState() {
        STATES.clear();
        PENDING_GUARD_COUNTER_BONUS.clear();
    }

    public static boolean isStaggered(LivingEntity target) {
        if (target == null) return false;
        PostureState st = STATES.get(target.getUUID());
        return st != null && target.level().getGameTime() < st.staggeredUntilTick;
    }

    public static boolean isFinisherAvailable(LivingEntity target) {
        return CombatCoreConfig.get().finishersEnabled && isStaggered(target);
    }

    public static void clearStagger(LivingEntity target, ServerPlayer actor) {
        if (target == null) return;
        PostureState st = STATES.get(target.getUUID());
        if (st == null) return;
        st.staggeredUntilTick = 0L;
        st.posture = 0.0f;
        syncPosture(target, st, actor);
    }

    public static boolean isGuardBroken(LivingEntity target) {
        if (target == null) return false;
        PostureState st = STATES.get(target.getUUID());
        return st != null && target.level().getGameTime() < st.guardBrokenUntilTick;
    }

    public static boolean justPerfectGuarded(ServerPlayer player) {
        if (player == null) return false;
        PostureState st = STATES.get(player.getUUID());
        return st != null && (player.level().getGameTime() - st.lastPerfectGuardTick) <= 2L;
    }

    public static int getGuardCounterTicksLeft(ServerPlayer player) {
        if (player == null) return 0;
        PostureState st = STATES.get(player.getUUID());
        return st == null ? 0 : (int) Math.max(0L, st.guardCounterUntilTick - player.level().getGameTime());
    }

    public static int getPerfectDodgeTicksLeft(ServerPlayer player) {
        if (player == null) return 0;
        PostureState st = STATES.get(player.getUUID());
        return st == null ? 0 : (int) Math.max(0L, st.perfectDodgeUntilTick - player.level().getGameTime());
    }

    private static void syncPosture(LivingEntity target, PostureState st, ServerPlayer attacker) {
        long now = target.level().getGameTime();
        boolean staggered = now < st.staggeredUntilTick;
        boolean broken = now < st.guardBrokenUntilTick;
        st.syncedStaggerActive = staggered;
        st.syncedGuardBrokenActive = broken;
        ProgressionNetwork.PostureSyncPayload payload = new ProgressionNetwork.PostureSyncPayload(
            target.getId(), st.posture, st.maxPosture, staggered, broken
        );
        if (attacker != null) {
            PacketDistributor.sendToPlayer(attacker, payload);
        }
        if (target instanceof ServerPlayer tp && tp != attacker) {
            PacketDistributor.sendToPlayer(tp, payload);
        }
    }

    public static final int STUN_SEVERITY_SHORT = 1;
    public static final int STUN_SEVERITY_MEDIUM = 2;
    public static final int STUN_SEVERITY_HEAVY = 3;

    public static float computeStunPostureDamage(float maxPosture, int severity, CombatCoreConfig cfg) {
        if (maxPosture <= 0.0f || severity <= 0 || cfg == null) {
            return 0.0f;
        }
        double ratio = switch (severity) {
            case STUN_SEVERITY_SHORT -> cfg.stunShortPostureRatio;
            case STUN_SEVERITY_MEDIUM -> cfg.stunMediumPostureRatio;
            default -> cfg.stunHeavyPostureRatio;
        };
        if (ratio <= 0.0) {
            return 0.0f;
        }
        return (float) Math.max(cfg.stunMinPostureDamage, maxPosture * ratio);
    }

    public static boolean isUnarmedOrGauntlet(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return true;
        }
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.contains("gauntlet")
            || path.contains("glove")
            || path.contains("knuckle")
            || path.contains("fist")
            || path.contains("caestus")
            || path.contains("cestus");
    }

    public static void onNormalBlock(ServerPlayer defender, DamageSource source) {
        if (defender == null || !defender.isAlive() || source == null) {
            return;
        }
        if (source.getEntity() instanceof LivingEntity attacker && attacker != defender && attacker.isAlive()) {
            CombatCoreConfig cfg = CombatCoreConfig.get();
            float blockPosture = (float) Math.max(
                cfg.normalBlockMinPostureDamage,
                computeMaxPosture(attacker) * cfg.normalBlockPostureRatio
            );
            addPostureDamage(attacker, defender, blockPosture);
        }
    }

    public static void onExternalStunApplied(LivingEntity target, int severity, float stunSeconds) {
        if (target == null || !target.isAlive() || target.level().isClientSide || severity <= 0) {
            return;
        }
        if (isApplyingInternalStun() || isStaggered(target)) {
            return;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = target.level().getGameTime();
        PostureState st = getOrCreate(target);
        long durTicks = Math.max(10L, Math.round(Math.max(0.5f, stunSeconds) * 20.0f));
        st.externalStunUntilTick = Math.max(st.externalStunUntilTick, now + durTicks);

        ServerPlayer attacker = null;
        if (target.getLastHurtByMob() instanceof ServerPlayer sp) {
            attacker = sp;
        } else if (st.lastAttackerUuid != null && target.level() instanceof ServerLevel sl) {
            attacker = sl.getServer().getPlayerList().getPlayer(st.lastAttackerUuid);
        }
        float stunPosture = computeStunPostureDamage(st.maxPosture, severity, cfg);
        addPostureDamageInternal(target, attacker, stunPosture, false);
    }

    public static void addPostureDamage(LivingEntity target, ServerPlayer attacker, float rawAmount) {
        addPostureDamageInternal(target, attacker, rawAmount, true);
    }

    private static void addPostureDamageInternal(
        LivingEntity target, ServerPlayer attacker, float rawAmount, boolean applyStunBonus
    ) {
        if (target == null || !target.isAlive() || rawAmount <= 0.0f) {
            return;
        }
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return;
        }
        long now = target.level().getGameTime();
        PostureState st = getOrCreate(target);
        if (now < st.staggeredUntilTick) {
            return;
        }
        float effective = rawAmount;
        if (applyStunBonus && now < st.externalStunUntilTick) {
            effective *= (float) Math.max(1.0, CombatCoreConfig.get().stunnedIncomingPostureMult);
        }
        st.posture = Math.min(st.maxPosture, st.posture + effective);
        st.lastHitTick = now;
        if (attacker != null) {
            st.lastAttackerUuid = attacker.getUUID();
        }
        if (st.posture >= st.maxPosture) {
            triggerPostureBreak(target, attacker);
        } else {
            syncPosture(target, st, attacker);
        }
    }

    public static void triggerPostureBreak(LivingEntity target, ServerPlayer attacker) {
        if (target == null || !target.isAlive()) return;
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = target.level().getGameTime();
        PostureState st = getOrCreate(target);
        st.posture = 0.0f;
        st.staggerStartTick = now;
        int dur = Math.max(20, cfg.staggerDurationTicks);
        st.staggeredUntilTick = now + dur;
        st.lastHitTick = now;

        if (target instanceof Mob mob) mob.getNavigation().stop();
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        runAsInternalStun(() -> EpicFightSkillBridge.applyNeutralizeStun(target, dur / 20.0f));

        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(), 18, 0.35, 0.35, 0.35, 0.18);
            sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(), 10, 0.25, 0.25, 0.25, 0.12);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.9f, 1.45f);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.35f);
        }

        st.syncedStaggerActive = true;
        st.syncedGuardBrokenActive = false;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            target, new ProgressionNetwork.PostureSyncPayload(target.getId(), st.maxPosture, st.maxPosture, true, false));
        ProgressionNetwork.sendCombatFeel(attacker, KIND_POSTURE_BREAK, 0.65f, 3);
        if (target instanceof ServerPlayer tp && tp != attacker) ProgressionNetwork.sendCombatFeel(tp, KIND_POSTURE_BREAK, 0.65f, 3);
    }

    public static void triggerGuardBreak(LivingEntity victim, ServerPlayer attacker) {
        if (victim == null || !victim.isAlive()) return;
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = victim.level().getGameTime();
        PostureState st = getOrCreate(victim);
        st.posture = 0.0f;
        int dur = Math.max(15, cfg.guardBreakDurationTicks);
        st.guardBrokenUntilTick = now + dur;
        st.lastHitTick = now;

        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 3, false, true, true));
        runAsInternalStun(() -> EpicFightSkillBridge.applyNeutralizeStun(victim, dur / 20.0f));

        if (victim.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.7, victim.getZ(), 16, 0.35, 0.35, 0.35, 0.15);
            sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1.0f, 0.9f);
        }
        if (victim instanceof ServerPlayer vp) {
            vp.displayClientMessage(Component.translatable("message.swampwanderer.combat.guard_break").withStyle(ChatFormatting.RED), true);
            ProgressionNetwork.sendCombatFeel(vp, KIND_GUARD_BREAK, 0.85f, 3);
        }
        if (attacker != null && attacker != victim) ProgressionNetwork.sendCombatFeel(attacker, KIND_GUARD_BREAK, 0.45f, 2);
        syncPosture(victim, st, attacker);
    }

    public static boolean tryHandlePerfectGuard(ServerPlayer defender, DamageSource source, float incomingDamage) {
        if (defender == null || !defender.isAlive() || source == null || incomingDamage <= 0.0f) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)
            || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            || source.is(DamageTypes.STARVE)
            || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return false;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = defender.level().getGameTime();
        PostureState st = getOrCreate(defender);
        if (now - st.lastPerfectGuardTick < 4L) {
            return false;
        }
        // Guard pressed on the exact tick of impact before PlayerTickEvent.Post ran: treat as frame-0 parry
        if (!st.wasGuarding) {
            if (defender.isBlocking() || EpicFightSkillBridge.isHoldingGuard(defender)) {
                st.wasGuarding = true;
                st.guardStartTick = now;
            } else {
                return false;
            }
        }
        int windowTicks = cfg.perfectGuardWindowTicks + ClassDuelistHandler.getExtraParryWindowTicks(defender);
        if ((now - st.guardStartTick) > windowTicks) {
            return false;
        }
        triggerPerfectParryEffects(defender, source);
        return true;
    }

    public static void triggerPerfectParryEffects(ServerPlayer defender, DamageSource source) {
        if (defender == null || !defender.isAlive() || source == null) {
            return;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = defender.level().getGameTime();
        PostureState st = getOrCreate(defender);
        if (now - st.lastPerfectGuardTick < 4L) {
            return;
        }
        st.lastPerfectGuardTick = now;
        st.guardCounterUntilTick = now + cfg.guardCounterWindowTicks;
        EpicFightSkillBridge.onLichKatanaPerfectParry(defender);

        Entity direct = source.getDirectEntity();
        Entity offender = source.getEntity();
        if (direct instanceof Projectile proj) {
            Vec3 look = defender.getLookAngle().normalize();
            double spd = Math.max(1.25, proj.getDeltaMovement().length());
            proj.setOwner(defender);
            proj.setDeltaMovement(look.scale(spd));
            proj.hurtMarked = true;
        } else if (offender instanceof LivingEntity attacker && attacker != defender) {
            float parryPosture = (float) Math.max(
                cfg.parryMinPostureDamage,
                computeMaxPosture(attacker) * cfg.parryPostureRatio
            );
            addPostureDamage(attacker, defender, parryPosture);
            if (!isStaggered(attacker)) {
                // Clear 0.9s micro-stun opening after Perfect Parry (no potion effects)
                PostureState atkSt = getOrCreate(attacker);
                atkSt.externalStunUntilTick = Math.max(atkSt.externalStunUntilTick, now + 18L);
                if (attacker instanceof Mob mob) mob.getNavigation().stop();
                Vec3 push = attacker.position().subtract(defender.position());
                double horiz = Math.hypot(push.x, push.z);
                if (horiz > 1e-4) {
                    attacker.setDeltaMovement(push.x / horiz * 0.26, Math.min(attacker.getDeltaMovement().y, 0.05), push.z / horiz * 0.26);
                    attacker.hurtMarked = true;
                }
                runAsInternalStun(() -> EpicFightSkillBridge.applyLongStun(attacker, 0.9f));
            }
        }

        if (defender.level() instanceof ServerLevel sl) {
            Vec3 sparkPos = defender.getEyePosition().add(defender.getLookAngle().normalize().scale(0.85)).add(0.0, -0.25, 0.0);
            sl.sendParticles(ParticleTypes.FLASH, sparkPos.x, sparkPos.y, sparkPos.z, 1, 0.0, 0.0, 0.0, 0.0);
            sl.sendParticles(ParticleTypes.CRIT, sparkPos.x, sparkPos.y, sparkPos.z, 22, 0.22, 0.22, 0.22, 0.22);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sparkPos.x, sparkPos.y, sparkPos.z, 14, 0.24, 0.24, 0.24, 0.16);
            sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.95f, 1.65f);
            sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.55f);
        }
        defender.displayClientMessage(Component.translatable("message.swampwanderer.combat.perfect_guard").withStyle(ChatFormatting.GOLD), true);
        ProgressionNetwork.sendCombatFeel(defender, KIND_PERFECT_GUARD, 0.62f, 4);
        com.swampwanderer.classes.MonkFaithSystem.onMonkDodgeOrParry(defender, false);
    }

    public static void onPerfectDodge(ServerPlayer player, float staminaRefund, boolean useMana) {
        if (player == null || !player.isAlive()) return;
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = player.level().getGameTime();
        PostureState st = getOrCreate(player);
        if (now - st.lastPerfectDodgeTick < 8L) return;
        st.lastPerfectDodgeTick = now;
        st.perfectDodgeUntilTick = now + cfg.perfectDodgeWindowTicks;

        if (useMana && IronsSpellbooksCompat.isLoaded()) {
            IronsSpellbooksCompat.setMana(player, Math.min(IronsSpellbooksCompat.getMaxMana(player),
                IronsSpellbooksCompat.getMana(player) + (float) cfg.perfectDodgeManaRefund));
        } else {
            EpicFightSkillBridge.addStamina(player, staminaRefund);
        }
        ClassDuelistHandler.onPlayerDodge(player);
        com.swampwanderer.classes.MonkFaithSystem.onMonkDodgeOrParry(player, true);

        if (player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.9, player.getZ(), 10, 0.3, 0.4, 0.3, 0.12);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.9f);
        }
        player.displayClientMessage(Component.translatable("message.swampwanderer.combat.perfect_dodge").withStyle(ChatFormatting.AQUA), true);
        ProgressionNetwork.sendCombatFeel(player, KIND_PERFECT_DODGE, 0.22f, 1);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !sp.isAlive()) {
            return;
        }
        boolean guarding = sp.isBlocking() || EpicFightSkillBridge.isHoldingGuard(sp);
        PostureState st = STATES.get(sp.getUUID());
        if (guarding) {
            if (st == null) {
                st = getOrCreate(sp);
            }
            if (!st.wasGuarding) {
                st.wasGuarding = true;
                st.guardStartTick = sp.level().getGameTime();
            }
        } else if (st != null && st.wasGuarding) {
            st.wasGuarding = false;
        }
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        DamageSource src = event.getSource();
        if (src.getEntity() instanceof ServerPlayer atk
                && (atk.hasEffect(SwampWandererMod.ROOT_STUN) || isStaggered(atk) || GrabCombatSystem.isGrabbed(atk))) {
            event.setCanceled(true);
            return;
        }
        LivingEntity victim = event.getEntity();
        CombatCoreConfig cfg = CombatCoreConfig.get();
        long now = victim.level().getGameTime();

        // Vanilla shield Perfect Guard fallback
        if (victim instanceof ServerPlayer defender && defender.isBlocking() && !EpicFightSkillBridge.isHoldingGuard(defender)) {
            if (tryHandlePerfectGuard(defender, src, event.getAmount())) {
                event.setCanceled(true);
                return;
            }
        }
        if (isGuardBroken(victim)) event.setAmount(event.getAmount() * (float) (1.0 + cfg.guardBreakVulnerabilityBonus));
        if (src.getEntity() instanceof ServerPlayer sp
                && src.isDirect()
                && src.getDirectEntity() == sp
                && !WeaponAbilitySystem.isWeaponAbility(src)) {
            PostureState victimState = STATES.get(victim.getUUID());
            if (victimState != null && now < victimState.staggeredUntilTick) {
                // Riposte!
                float mult = (float) cfg.riposteDamageMultiplier;
                event.setAmount(event.getAmount() * mult);
                victimState.staggeredUntilTick = 0L;
                victimState.posture = 0.0f;
                ProgressionNetwork.sendCritFeedback(sp, false, mult);
                ProgressionNetwork.sendCombatFeel(sp, KIND_RIPOSTE, 0.75f, 3);
                sp.displayClientMessage(
                    Component.translatable("message.swampwanderer.combat.riposte").withStyle(ChatFormatting.GOLD),
                    true
                );
                if (victim.level() instanceof ServerLevel sl) {
                    sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                        SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.75f);
                    sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(), 20, 0.35, 0.35, 0.35, 0.2);
                }
                syncPosture(victim, victimState, sp);
            } else {
                PostureState atkState = STATES.get(sp.getUUID());
                if (atkState != null && now < atkState.guardCounterUntilTick) {
                    atkState.guardCounterUntilTick = 0L;
                    event.setAmount(event.getAmount() * (float) (1.0 + cfg.guardCounterDamageBonus));
                    PENDING_GUARD_COUNTER_BONUS.put(sp.getUUID(), now);
                    if (victim.level() instanceof ServerLevel sl) {
                        sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                            SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.6f, 1.55f);
                    }
                }
                if (atkState != null && now < atkState.perfectDodgeUntilTick) {
                    atkState.perfectDodgeUntilTick = 0L;
                    event.setAmount(event.getAmount() * (float) (1.0 + cfg.perfectDodgeDamageBonus));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0.0f) {
            return;
        }
        DamageSource src = event.getSource();
        if (!(src.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (!src.isDirect() || src.getDirectEntity() != sp || WeaponAbilitySystem.isWeaponAbility(src)) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target == sp || !target.isAlive() || com.swampwanderer.classes.ClassAllyHelper.isAlly(sp, target)) {
            return;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        float targetMaxPosture = computeMaxPosture(target);
        double postureDmg;
        if (isUnarmedOrGauntlet(sp.getMainHandItem())) {
            postureDmg = Math.max(cfg.unarmedMinPostureDamage, targetMaxPosture * cfg.unarmedPostureRatio);
        } else {
            boolean twoHanded = sp.getMainHandItem().is(com.swampwanderer.classes.ClassWeaponTags.BERSERK);
            postureDmg = event.getNewDamage() * cfg.meleePostureFactor;
            if (twoHanded) {
                postureDmg *= cfg.twoHandedPostureMultiplier;
            }
            // Hard cap per weapon hit so high-damage boss weapons cannot 1-shot posture
            double capRatio = cfg.meleeMaxPostureRatioPerHit * (twoHanded ? cfg.twoHandedPostureMultiplier : 1.0);
            postureDmg = Math.min(postureDmg, targetMaxPosture * capRatio);
        }
        var st = ClassCombatCoreHandler.getStats(sp);
        postureDmg *= (1.0 + Math.max(0.0, st.impactMult()));
        Long gcTick = PENDING_GUARD_COUNTER_BONUS.remove(sp.getUUID());
        if (gcTick != null && (target.level().getGameTime() - gcTick) <= 2L) {
            postureDmg *= (1.0 + cfg.guardCounterPostureBonus);
        }
        addPostureDamage(target, sp, (float) postureDmg);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (STATES.isEmpty() || server.getTickCount() % 5 != 0) {
            return;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        Iterator<Map.Entry<UUID, PostureState>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PostureState> entry = it.next();
            PostureState st = entry.getValue();
            ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
            if (owner != null) {
                long now = owner.level().getGameTime();
                boolean statusExpired = (st.syncedStaggerActive && now >= st.staggeredUntilTick)
                    || (st.syncedGuardBrokenActive && now >= st.guardBrokenUntilTick);
                if (st.posture > 0.0f && now >= st.staggeredUntilTick && (now - st.lastHitTick) >= cfg.postureDecayDelayTicks) {
                    float decay = (float) (st.maxPosture * cfg.postureDecayPerSecondRatio * 0.25);
                    st.posture = Math.max(0.0f, st.posture - decay);
                    syncPosture(owner, st, null);
                } else if (statusExpired) {
                    syncPosture(owner, st, null);
                }
                continue;
            }
            LivingEntity found = null;
            for (ServerLevel sl : server.getAllLevels()) {
                Entity e = sl.getEntity(entry.getKey());
                if (e instanceof LivingEntity le && le.isAlive()) {
                    found = le;
                    break;
                }
            }
            if (found == null) {
                it.remove();
                continue;
            }
            long now = found.level().getGameTime();
            // Keep stagger status & effects synced with Epic Fight's actual kneel animation
            if (now < st.staggeredUntilTick
                    && now >= st.staggerStartTick + 10L
                    && EpicFightSkillBridge.isLoaded()
                    && !EpicFightSkillBridge.isStunned(found)) {
                st.staggeredUntilTick = 0L;
            }
            boolean statusExpired = (st.syncedStaggerActive && now >= st.staggeredUntilTick)
                || (st.syncedGuardBrokenActive && now >= st.guardBrokenUntilTick);
            boolean decayed = false;
            if (st.posture > 0.0f && now >= st.staggeredUntilTick && (now - st.lastHitTick) >= cfg.postureDecayDelayTicks) {
                float decay = (float) (st.maxPosture * cfg.postureDecayPerSecondRatio * 0.25);
                st.posture = Math.max(0.0f, st.posture - decay);
                decayed = true;
            }
            if (statusExpired || decayed) {
                ServerPlayer atk = st.lastAttackerUuid != null ? server.getPlayerList().getPlayer(st.lastAttackerUuid) : null;
                syncPosture(found, st, atk);
            }
            if (st.posture <= 0.0f
                    && now >= st.staggeredUntilTick
                    && now >= st.guardBrokenUntilTick
                    && now >= st.externalStunUntilTick) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        STATES.remove(event.getEntity().getUUID());
        PENDING_GUARD_COUNTER_BONUS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        STATES.remove(id);
        PENDING_GUARD_COUNTER_BONUS.remove(id);
    }
}
