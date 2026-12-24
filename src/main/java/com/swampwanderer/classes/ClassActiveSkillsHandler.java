package com.swampwanderer.classes;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Server-authoritative runtime handler for all 12 Special (Lv 35) & Final (Lv 50) class perks.
 * Cooldowns are stored in PlayerClassData (bound to player, NEVER reset on class switch).
 * Active temporary states (buffs, taunts, shields, bastion, overload, stone) are stripped immediately on switch.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ClassActiveSkillsHandler {
    public static final byte SLOT_SPECIAL_35 = 0;
    public static final byte SLOT_FINAL_50 = 1;

    private static final ResourceLocation RAGE_ATK_SPD_ID =
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "class_rage_atk_spd");

    private record TauntEntry(UUID tankId, long endTick) {}
    private record DownedEntry(long endTick, UUID healerId) {}

    private static final Map<UUID, Long> RAGE_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> RAGE_INCOMING_DEBUFF = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NOT_TODAY_INVULN_END = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> TAUNT_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, TauntEntry> TAUNTED_MOBS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BASTION_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> OVERLOAD_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> OVERHEAL_SHIELD_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> OVERHEAL_SHIELD_AMOUNT = new ConcurrentHashMap<>();
    private static final Map<UUID, DownedEntry> DOWNED_PLAYERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> STONE_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_RESONANCE_SCHOOL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RESONANCE_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> RESONANCE_GUARD = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ClassActiveSkillsHandler() {}

    /**
     * Clears ALL temporary runtime buffs/states/shields belonging to this player on class switch/death/logout.
     * NEVER clears PlayerClassData.skillCooldownEndTicks!
     */
    public static void clearActiveRuntimeStates(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        RAGE_END_TICK.remove(id);
        RAGE_INCOMING_DEBUFF.remove(id);
        AttributeInstance atkSpd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpd != null) {
            atkSpd.removeModifier(RAGE_ATK_SPD_ID);
        }
        NOT_TODAY_INVULN_END.remove(id);
        TAUNT_END_TICK.remove(id);
        TAUNTED_MOBS.entrySet().removeIf(e -> id.equals(e.getValue().tankId()));
        BASTION_END_TICK.remove(id);
        OVERLOAD_END_TICK.remove(id);
        STONE_END_TICK.remove(id);
        LAST_RESONANCE_SCHOOL.remove(id);
        LAST_RESONANCE_TICK.remove(id);

        Float shield = OVERHEAL_SHIELD_AMOUNT.remove(id);
        OVERHEAL_SHIELD_END_TICK.remove(id);
        if (shield != null && shield > 0.0f) {
            player.setAbsorptionAmount(Math.max(0.0f, player.getAbsorptionAmount() - shield));
        }
        ClassDuelistHandler.clearStates(player);
    }

    public static boolean isOverloadActive(ServerPlayer player) {
        if (player == null) return false;
        Long end = OVERLOAD_END_TICK.get(player.getUUID());
        return end != null && player.level().getGameTime() <= end;
    }

    public static boolean isPhilosopherStoneActive(ServerPlayer player) {
        if (player == null) return false;
        Long end = STONE_END_TICK.get(player.getUUID());
        return end != null && player.level().getGameTime() <= end;
    }

    public static void handleActivate(ServerPlayer player, byte slot) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        PlayerClassData cd = data.getClassData();
        ClassConfig cfg = ClassConfigManager.get();
        long now = player.level().getGameTime();

        if (slot == SLOT_SPECIAL_35) {
            if (ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.BERSERK_S35) > 0.0) {
                tryActivateRage(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.TANK_S35) > 0.0) {
                tryActivateTaunt(player, cd, cfg, now);
                return;
            }
            player.displayClientMessage(Component.literal("Немає активної класової навички (35 р.).").withStyle(ChatFormatting.GRAY), true);
            return;
        }

        if (slot == SLOT_FINAL_50) {
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.TANK_F50)) {
                tryActivateBastion(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.ELEM_F50)) {
                tryActivateOverload(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.HEALER_F50)) {
                tryActivateRevive(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.ALCH_F50)) {
                tryActivatePhilosopherStone(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.DUELIST_F50)) {
                ClassDuelistHandler.tryActivateBladeDance(player, cd, cfg, now);
                return;
            }
            if (ClassStatCalculator.isFinalActive(cd, ClassPerk.BM_F50)) {
                ClassDuelistHandler.tryActivateArcaneBlade(player, cd, cfg, now);
                return;
            }
            player.displayClientMessage(Component.literal("Немає активної фінальної навички (50 р.).").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static boolean checkCooldown(ServerPlayer player, PlayerClassData cd, ClassPerk perk, long now) {
        long end = cd.getSkillCooldownEndTick(perk.id());
        if (end > now) {
            double left = (end - now) / 20.0;
            player.displayClientMessage(
                Component.literal(String.format(Locale.ROOT, "%s на перезарядці: %.1f с", perk.title(), left))
                    .withStyle(ChatFormatting.RED),
                true
            );
            return false;
        }
        return true;
    }

    private static void setCooldown(ServerPlayer player, PlayerClassData cd, ClassPerk perk, long now, double seconds) {
        long ticks = Math.max(20L, Math.round(seconds * 20.0));
        cd.setSkillCooldownEndTick(perk.id(), now + ticks);
        ProgressionNetwork.syncTo(player);
    }

    // ── BERSERK 35: "Лють" ──
    private static void tryActivateRage(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(player, cd, ClassPerk.BERSERK_S35, now)) return;
        double scale = ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.BERSERK_S35);
        long durTicks = Math.max(20L, Math.round(cfg.specialFinal.rageDurationSec * scale * 20.0));
        double atkSpdBonus = cfg.specialFinal.rageAttackSpeedBonus * scale;
        double inDmgDebuff = cfg.specialFinal.rageIncomingDamageDebuff * scale;

        RAGE_END_TICK.put(player.getUUID(), now + durTicks);
        RAGE_INCOMING_DEBUFF.put(player.getUUID(), inDmgDebuff);
        AttributeInstance atkSpd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpd != null) {
            atkSpd.removeModifier(RAGE_ATK_SPD_ID);
            atkSpd.addTransientModifier(new AttributeModifier(
                RAGE_ATK_SPD_ID, atkSpdBonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE
            ));
        }
        setCooldown(player, cd, ClassPerk.BERSERK_S35, now, cfg.specialFinal.rageCooldownSec);
        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.7f, 1.35f);
        srv.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.5, 0.6, 0.5, 0.08);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Лють! (%.1f с: шв.атаки +%d%%, вхідна +%d%%)",
                durTicks / 20.0, (int) Math.round(atkSpdBonus * 100), (int) Math.round(inDmgDebuff * 100)))
                .withStyle(ChatFormatting.GOLD),
            true
        );
    }

    // ── TANK 35: "Виклик" ──
    private static void tryActivateTaunt(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(player, cd, ClassPerk.TANK_S35, now)) return;
        double scale = ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.TANK_S35);
        double rad = cfg.specialFinal.tauntRadius * scale;
        long durTicks = Math.max(20L, Math.round(cfg.specialFinal.tauntDurationSec * scale * 20.0));
        long end = now + durTicks;

        TAUNT_END_TICK.put(player.getUUID(), end);
        List<Mob> mobs = player.level().getEntitiesOfClass(
            Mob.class, player.getBoundingBox().inflate(rad),
            m -> m.isAlive() && m instanceof Enemy
        );
        for (Mob mob : mobs) {
            mob.setTarget(player);
            TAUNTED_MOBS.put(mob.getUUID(), new TauntEntry(player.getUUID(), end));
        }
        setCooldown(player, cd, ClassPerk.TANK_S35, now, cfg.specialFinal.tauntCooldownSec);
        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.IRON_GOLEM_HURT, SoundSource.PLAYERS, 1.0f, 0.6f);
        srv.sendParticles(ParticleTypes.ANGRY_VILLAGER, player.getX(), player.getY() + 1.5, player.getZ(), 12, 1.2, 0.4, 1.2, 0.05);
        player.displayClientMessage(
            Component.literal("Виклик! Спровоковано ворогів: " + mobs.size() + " (" + String.format(Locale.ROOT, "%.1f с", durTicks / 20.0) + ")")
                .withStyle(ChatFormatting.YELLOW),
            true
        );
    }

    // ── TANK 50: "Бастіон" ──
    private static void tryActivateBastion(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(player, cd, ClassPerk.TANK_F50, now)) return;
        long durTicks = Math.max(20L, Math.round(cfg.specialFinal.bastionDurationSec * 20.0));
        BASTION_END_TICK.put(player.getUUID(), now + durTicks);
        setCooldown(player, cd, ClassPerk.TANK_F50, now, cfg.specialFinal.bastionCooldownSec);
        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.1f, 0.7f);
        srv.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.8, 0.6, 0.8, 0.05);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Бастіон активний! (%.0f с: -%d%% шкоди союзникам за спиною)",
                cfg.specialFinal.bastionDurationSec, (int) Math.round(cfg.specialFinal.bastionAllyDamageReduction * 100)))
                .withStyle(ChatFormatting.AQUA),
            true
        );
    }

    // ── ELEMENTAL MAGE 50: "Перевантаження" ──
    private static void tryActivateOverload(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(player, cd, ClassPerk.ELEM_F50, now)) return;
        long durTicks = Math.max(20L, Math.round(cfg.specialFinal.overloadDurationSec * 20.0));
        OVERLOAD_END_TICK.put(player.getUUID(), now + durTicks);
        setCooldown(player, cd, ClassPerk.ELEM_F50, now, cfg.specialFinal.overloadCooldownSec);
        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.4f);
        srv.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.2, player.getZ(), 28, 0.6, 0.7, 0.6, 0.15);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Перевантаження! (%.0f с: без КД стихій, мана ×%.1f)",
                cfg.specialFinal.overloadDurationSec, cfg.specialFinal.overloadManaMultiplier))
                .withStyle(ChatFormatting.LIGHT_PURPLE),
            true
        );
    }

    // ── HEALER 50: "Друге дихання" (revive downed ally within window) ──
    private static void tryActivateRevive(ServerPlayer healer, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(healer, cd, ClassPerk.HEALER_F50, now)) return;
        ClassStatCalculator.ComputedClassStats stats = ClassStatCalculator.compute(cd, cfg);
        double rad = cfg.specialFinal.reviveRadius * (1.0 + stats.supportRadiusBonus());
        ServerPlayer target = null;
        double bestD2 = rad * rad;
        for (ServerPlayer cand : healer.serverLevel().getPlayers(p -> p != healer && p.isAlive())) {
            DownedEntry entry = DOWNED_PLAYERS.get(cand.getUUID());
            if (entry != null && entry.endTick() >= now && ClassAllyHelper.isAlly(healer, cand)) {
                double d2 = healer.distanceToSqr(cand);
                if (d2 <= bestD2) {
                    bestD2 = d2;
                    target = cand;
                }
            }
        }
        if (target == null) {
            healer.displayClientMessage(Component.literal("Немає союзника у вікні спасіння поруч!").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        DOWNED_PLAYERS.remove(target.getUUID());
        target.removeEffect(SwampWandererMod.ROOT_STUN);
        target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        target.setHealth(Math.max(1.0f, target.getMaxHealth() * (float) cfg.specialFinal.reviveHpRatio));
        setCooldown(healer, cd, ClassPerk.HEALER_F50, now, cfg.specialFinal.reviveCooldownSec);

        ServerLevel srv = target.serverLevel();
        srv.playSound(null, target.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.15f);
        srv.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + 1.0, target.getZ(), 32, 0.5, 0.7, 0.5, 0.25);
        healer.displayClientMessage(Component.literal("Ви підняли союзника " + target.getScoreboardName() + "!").withStyle(ChatFormatting.GREEN), true);
        target.displayClientMessage(Component.literal("Хілер підняв вас (Друге дихання)!").withStyle(ChatFormatting.GREEN), true);
    }

    // ── ALCHEMIST 50: "Філософський камінь" ──
    private static void tryActivatePhilosopherStone(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        if (!checkCooldown(player, cd, ClassPerk.ALCH_F50, now)) return;
        long durTicks = Math.max(20L, Math.round(cfg.specialFinal.stoneDurationSec * 20.0));
        STONE_END_TICK.put(player.getUUID(), now + durTicks);
        setCooldown(player, cd, ClassPerk.ALCH_F50, now, cfg.specialFinal.stoneCooldownSec);
        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0f, 1.25f);
        srv.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.6, 0.7, 0.6, 0.08);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Філософський камінь! (%.0f с: зілля на всю команду)",
                cfg.specialFinal.stoneDurationSec))
                .withStyle(ChatFormatting.GOLD),
            true
        );
    }

    // ── ELEMENTAL MAGE 35: "Стихійний вибух" (called from ClassCombatCoreHandler.modifySpellDamage) ──
    public static void handleElementalResonance(ServerPlayer caster, LivingEntity target, String schoolPath, float secondSpellDmg) {
        if (Boolean.TRUE.equals(RESONANCE_GUARD.get()) || caster == null || target == null || schoolPath == null || secondSpellDmg <= 0.0f) {
            return;
        }
        ClassConfig cfg = ClassConfigManager.get();
        if (!cfg.isElementalSchool(schoolPath)) {
            return;
        }
        PlayerClassData cd = caster.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        double scale = ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.ELEM_S35);
        long now = caster.level().getGameTime();
        String prevSchool = LAST_RESONANCE_SCHOOL.get(caster.getUUID());
        Long prevTick = LAST_RESONANCE_TICK.get(caster.getUUID());
        long windowTicks = Math.round(cfg.specialFinal.resonanceWindowSec * 20.0);

        LAST_RESONANCE_SCHOOL.put(caster.getUUID(), schoolPath);
        LAST_RESONANCE_TICK.put(caster.getUUID(), now);

        if (scale <= 0.0 || prevSchool == null || prevSchool.equalsIgnoreCase(schoolPath)
            || prevTick == null || (now - prevTick) > windowTicks) {
            return;
        }
        float boomDmg = (float) (secondSpellDmg * cfg.specialFinal.resonanceExplosionRatio * scale);
        double rad = cfg.specialFinal.resonanceRadius;
        LAST_RESONANCE_SCHOOL.remove(caster.getUUID());
        LAST_RESONANCE_TICK.remove(caster.getUUID());

        RESONANCE_GUARD.set(Boolean.TRUE);
        try {
            List<LivingEntity> victims = target.level().getEntitiesOfClass(
                LivingEntity.class, target.getBoundingBox().inflate(rad),
                e -> e != caster && e.isAlive() && !ClassAllyHelper.isAlly(caster, e)
            );
            WeaponAbilitySystem.runAsClassProc(caster, () -> {
                for (LivingEntity v : victims) {
                    v.hurt(caster.damageSources().indirectMagic(caster, caster), boomDmg);
                }
            });
            if (target.level() instanceof ServerLevel srv) {
                srv.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 2, 0.3, 0.3, 0.3, 0.0);
                srv.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 18, 0.7, 0.5, 0.7, 0.2);
                srv.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.75f, 1.35f);
            }
        } finally {
            RESONANCE_GUARD.set(Boolean.FALSE);
        }
    }

    // ── HEALER 35: "Надлишковий щит" (called from ClassCombatCoreHandler.onLivingHeal) ──
    public static void handleOverhealShield(ServerPlayer healer, LivingEntity target, float healAmount) {
        if (healer == null || target == null || healAmount <= 0.0f) {
            return;
        }
        ClassConfig cfg = ClassConfigManager.get();
        PlayerClassData cd = healer.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        double scale = ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.HEALER_S35);
        if (scale <= 0.0) {
            return;
        }
        float overheal = (target.getHealth() + healAmount) - target.getMaxHealth();
        if (overheal <= 0.05f) {
            return;
        }
        ClassStatCalculator.ComputedClassStats hStats = ClassStatCalculator.compute(cd, cfg);
        float cap = target.getMaxHealth() * (float) (cfg.specialFinal.overhealShieldMaxHpRatio * scale * (1.0 + hStats.shieldBonus()));
        float prevTracked = OVERHEAL_SHIELD_AMOUNT.getOrDefault(target.getUUID(), 0.0f);
        float nextTracked = Math.min(cap, prevTracked + overheal);
        float delta = nextTracked - prevTracked;
        if (delta > 0.01f) {
            OVERHEAL_SHIELD_AMOUNT.put(target.getUUID(), nextTracked);
            OVERHEAL_SHIELD_END_TICK.put(target.getUUID(), target.level().getGameTime() + Math.round(cfg.specialFinal.overhealShieldDurationSec * 20.0));
            target.setAbsorptionAmount(target.getAbsorptionAmount() + delta);
        }
    }

    // ── ALCHEMIST 35: "Токсична хмара" (called from ClassCombatCoreHandler.onProjectileImpact) ──
    public static void handleAlchemistCloud(ServerPlayer owner, ThrownPotion potion, PotionContents contents) {
        if (owner == null || potion == null || contents == null) {
            return;
        }
        ClassConfig cfg = ClassConfigManager.get();
        PlayerClassData cd = owner.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        double scale = ClassStatCalculator.getSpecialScale(cd, cfg, ClassPerk.ALCH_S35);
        if (scale <= 0.0) {
            return;
        }
        ClassStatCalculator.ComputedClassStats stats = ClassStatCalculator.compute(cd, cfg);
        AreaEffectCloud cloud = new AreaEffectCloud(potion.level(), potion.getX(), potion.getY(), potion.getZ());
        cloud.setOwner(owner);
        cloud.setRadius((float) (cfg.specialFinal.alchCloudBaseRadius * (1.0 + stats.splashRadiusBonus())));
        cloud.setRadiusOnUse(-0.1f);
        cloud.setWaitTime(5);
        cloud.setDuration((int) Math.max(20, Math.round(cfg.specialFinal.alchCloudDurationSec * scale * 20.0)));
        cloud.setPotionContents(contents);
        cloud.getPersistentData().putBoolean("swampwanderer_rad_scaled", true);
        potion.level().addFreshEntity(cloud);
    }

    // ── Events: Death (Berserk 50 & Healer 50), Incoming Damage, Taunt Lock, Tick Cleanup ──
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        if (event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return;
        }
        long now = player.level().getGameTime();
        ClassConfig cfg = ClassConfigManager.get();
        PlayerClassData cd = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();

        // Berserk 50: "Не зараз"
        if (ClassStatCalculator.isFinalActive(cd, ClassPerk.BERSERK_F50) && !cd.isSkillOnCooldown(ClassPerk.BERSERK_F50.id(), now)) {
            event.setCanceled(true);
            player.setHealth(1.0f);
            NOT_TODAY_INVULN_END.put(player.getUUID(), now + Math.round(cfg.specialFinal.notTodayInvulnSec * 20.0));
            setCooldown(player, cd, ClassPerk.BERSERK_F50, now, cfg.specialFinal.notTodayCooldownSec);
            ServerLevel srv = player.serverLevel();
            srv.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 0.8f);
            srv.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 32, 0.6, 0.7, 0.6, 0.15);
            player.displayClientMessage(Component.literal("Не зараз! (3 с невразливості)").withStyle(ChatFormatting.DARK_RED), true);
            return;
        }

        // Healer 50: "Друге дихання" (6s downed window so nearby pure Healer can press N)
        if (!DOWNED_PLAYERS.containsKey(player.getUUID())) {
            for (ServerPlayer healer : player.serverLevel().getPlayers(p -> p != player && p.isAlive())) {
                PlayerClassData hCd = healer.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
                if (!ClassStatCalculator.isFinalActive(hCd, ClassPerk.HEALER_F50) || hCd.isSkillOnCooldown(ClassPerk.HEALER_F50.id(), now)) {
                    continue;
                }
                if (!ClassAllyHelper.isAlly(healer, player)) {
                    continue;
                }
                ClassStatCalculator.ComputedClassStats hStats = ClassStatCalculator.compute(hCd, cfg);
                double rad = cfg.specialFinal.reviveRadius * (1.0 + hStats.supportRadiusBonus());
                if (healer.distanceToSqr(player) <= rad * rad) {
                    event.setCanceled(true);
                    player.setHealth(1.0f);
                    long winTicks = Math.max(20L, Math.round(cfg.specialFinal.reviveWindowSec * 20.0));
                    DOWNED_PLAYERS.put(player.getUUID(), new DownedEntry(now + winTicks, healer.getUUID()));
                    player.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, (int) winTicks, 0, false, true, true));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, (int) winTicks, 5, false, false, false));
                    player.displayClientMessage(Component.literal("Ви при смерті! Хілер має 6 с (N), щоб підняти вас.").withStyle(ChatFormatting.RED), true);
                    healer.displayClientMessage(Component.literal("Союзник " + player.getScoreboardName() + " падає! Натисни N для підйому!").withStyle(ChatFormatting.GOLD), true);
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0f) {
            return;
        }
        LivingEntity victim = event.getEntity();
        long now = victim.level().getGameTime();

        if (victim instanceof ServerPlayer sp) {
            // Downed immunity during Healer 50 revive window
            DownedEntry down = DOWNED_PLAYERS.get(sp.getUUID());
            if (down != null && down.endTick() >= now && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
                return;
            }
            // Berserk 50 invulnerability
            Long invulnEnd = NOT_TODAY_INVULN_END.get(sp.getUUID());
            if (invulnEnd != null && now <= invulnEnd && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
                return;
            }
            // Berserk 35 incoming damage debuff
            Long rageEnd = RAGE_END_TICK.get(sp.getUUID());
            if (rageEnd != null && now <= rageEnd) {
                double debuff = RAGE_INCOMING_DEBUFF.getOrDefault(sp.getUUID(), 0.0);
                if (debuff > 0.001) {
                    event.setAmount(event.getAmount() * (float) (1.0 + debuff));
                }
            }
        }

        // Tank 50: "Бастіон" (-40% incoming damage for allies behind the Tank)
        if (victim.level() instanceof ServerLevel srv) {
            ClassConfig cfg = ClassConfigManager.get();
            for (ServerPlayer tank : srv.getPlayers(p -> p != victim && p.isAlive())) {
                Long end = BASTION_END_TICK.get(tank.getUUID());
                if (end == null || now > end) continue;
                if (tank.distanceToSqr(victim) > cfg.specialFinal.bastionRadius * cfg.specialFinal.bastionRadius) continue;
                if (!ClassAllyHelper.isAlly(tank, victim)) continue;
                Vec3 toAlly = new Vec3(victim.getX() - tank.getX(), 0.0, victim.getZ() - tank.getZ());
                Vec3 look = Vec3.directionFromRotation(0.0f, tank.getYRot());
                if (toAlly.lengthSqr() > 1.0E-4 && toAlly.normalize().dot(look.normalize()) < 0.25) {
                    event.setAmount(event.getAmount() * (float) Math.max(0.1, 1.0 - cfg.specialFinal.bastionAllyDamageReduction));
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        TauntEntry entry = TAUNTED_MOBS.get(mob.getUUID());
        if (entry == null) {
            return;
        }
        long now = mob.level().getGameTime();
        if (now > entry.endTick()) {
            TAUNTED_MOBS.remove(mob.getUUID());
            return;
        }
        if (event.getNewAboutToBeSetTarget() != null && entry.tankId().equals(event.getNewAboutToBeSetTarget().getUUID())) {
            return;
        }
        if (mob.level() instanceof ServerLevel srv) {
            ServerPlayer tank = srv.getServer().getPlayerList().getPlayer(entry.tankId());
            if (tank != null && tank.isAlive() && tank.distanceToSqr(mob) <= 1024.0) {
                event.setCanceled(true);
                mob.setTarget(tank);
            } else {
                TAUNTED_MOBS.remove(mob.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();

        Long rageEnd = RAGE_END_TICK.get(id);
        if (rageEnd != null && now > rageEnd) {
            RAGE_END_TICK.remove(id);
            RAGE_INCOMING_DEBUFF.remove(id);
            AttributeInstance atkSpd = player.getAttribute(Attributes.ATTACK_SPEED);
            if (atkSpd != null) atkSpd.removeModifier(RAGE_ATK_SPD_ID);
        }

        Long invulnEnd = NOT_TODAY_INVULN_END.get(id);
        if (invulnEnd != null && now > invulnEnd) {
            NOT_TODAY_INVULN_END.remove(id);
        }

        Long bastionEnd = BASTION_END_TICK.get(id);
        if (bastionEnd != null) {
            if (now > bastionEnd) {
                BASTION_END_TICK.remove(id);
            } else if (now % 6L == 0L) {
                Vec3 back = Vec3.directionFromRotation(0.0f, player.getYRot()).scale(-1.1);
                player.serverLevel().sendParticles(
                    ParticleTypes.END_ROD,
                    player.getX() + back.x, player.getY() + 1.0, player.getZ() + back.z,
                    2, 0.4, 0.4, 0.4, 0.01
                );
            }
        }

        Long ovEnd = OVERLOAD_END_TICK.get(id);
        if (ovEnd != null && now > ovEnd) {
            OVERLOAD_END_TICK.remove(id);
        }

        Long stEnd = STONE_END_TICK.get(id);
        if (stEnd != null && now > stEnd) {
            STONE_END_TICK.remove(id);
        }

        Long shEnd = OVERHEAL_SHIELD_END_TICK.get(id);
        if (shEnd != null && now > shEnd) {
            OVERHEAL_SHIELD_END_TICK.remove(id);
            Float amt = OVERHEAL_SHIELD_AMOUNT.remove(id);
            if (amt != null && amt > 0.0f) {
                player.setAbsorptionAmount(Math.max(0.0f, player.getAbsorptionAmount() - amt));
            }
        }

        DownedEntry down = DOWNED_PLAYERS.get(id);
        if (down != null && now > down.endTick()) {
            DOWNED_PLAYERS.remove(id);
            if (player.isAlive()) {
                player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            }
        }

        if (now % 40L == 0L) {
            Iterator<Map.Entry<UUID, TauntEntry>> it = TAUNTED_MOBS.entrySet().iterator();
            while (it.hasNext()) {
                if (now > it.next().getValue().endTick()) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            clearActiveRuntimeStates(sp);
            DOWNED_PLAYERS.remove(sp.getUUID());
        }
    }
}
