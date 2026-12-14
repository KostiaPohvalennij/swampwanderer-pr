package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.event.BossEvents;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Class and subclass perk mechanics: Duelist, Battle Mage, Berserk, Tank, Healer, Alchemist,
 * Bloodlust, Catalyst, Toxic Blade, Instant Kill, and potion/effect duration scaling.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class SpecializationPerkEvents {
    private static final Map<UUID, int[]> BLOODLUST_STATE = new HashMap<>();
    private static final Map<UUID, Integer> DUELIST_HIT_COUNT = new HashMap<>();
    private static final Map<UUID, LastHit> LAST_HIT_INFO = new HashMap<>();
    private static final List<PendingEffectResize> PENDING_EFFECT_RESIZES = new ArrayList<>();
    private static final ThreadLocal<Boolean> APPLYING_SCALED_EFFECT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final ResourceLocation BLOODLUST_DMG_ID = ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_bloodlust_dmg");
    private static final ResourceLocation BLOODLUST_SPD_ID = ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_bloodlust_spd");
    private static final ResourceLocation CLOSE_CAST_MOD_ID = ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_battle_mage_close_cast");
    private static final ResourceLocation CAST_TIME_ATTR_ID = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction");

    private static final String TAG_SUPPORT_AURA_UNTIL = "swampwanderer_support_aura_until";
    private static final String TAG_HEALER_POTION_UNTIL = "swampwanderer_healer_potion_until";
    private static final String TAG_HEALER_POTION_BONUS = "swampwanderer_healer_potion_bonus";
    private static final String TAG_LAST_ATTACKER = "swampwanderer_last_attacker";
    private static final String TAG_LAST_ATTACKER_TICK = "swampwanderer_last_attacker_tick";

    private record LastHit(long gameTime, boolean isLight) {}

    private record PendingEffectResize(
        LivingEntity target,
        Holder<MobEffect> effect,
        int duration,
        int amplifier,
        boolean ambient,
        boolean visible,
        boolean showIcon
    ) {}

    private SpecializationPerkEvents() {}

    static boolean isApplyingScaledEffect() {
        return APPLYING_SCALED_EFFECT.get();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PlayerProgressionData data = ProgressionEvents.getData(player);
        SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(data);

        int[] bl = BLOODLUST_STATE.get(player.getUUID());
        if (bl != null && bl[0] > 0 && player.tickCount > bl[1]) {
            BLOODLUST_STATE.remove(player.getUUID());
            clearBloodlustModifiers(player);
        }

        if (player.tickCount % 20 == 0 && prof.supportAura()) {
            long expiry = player.level().getGameTime() + 30L;
            for (LivingEntity ally : player.level().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(8.0),
                e -> e != player && e.isAlive() && !(e instanceof Enemy)
                    && (e instanceof Player || (e instanceof OwnableEntity own && player.getUUID().equals(own.getOwnerUUID())))
            )) {
                ally.getPersistentData().putLong(TAG_SUPPORT_AURA_UNTIL, expiry);
            }
        }

        if (player.tickCount % 5 == 0) {
            boolean shouldGrantCloseCast = prof.battleMageCloseCast() && !player.level().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(5.0),
                e -> e != player && e.isAlive() && e instanceof Enemy
            ).isEmpty();
            updateCloseCastModifier(player, shouldGrantCloseCast);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING_EFFECT_RESIZES.isEmpty()) {
            return;
        }
        List<PendingEffectResize> batch = new ArrayList<>(PENDING_EFFECT_RESIZES);
        PENDING_EFFECT_RESIZES.clear();
        APPLYING_SCALED_EFFECT.set(Boolean.TRUE);
        try {
            for (PendingEffectResize req : batch) {
                LivingEntity target = req.target();
                if (target == null || !target.isAlive() || target.isRemoved()) {
                    continue;
                }
                if (target.hasEffect(req.effect())) {
                    target.removeEffect(req.effect());
                }
                target.addEffect(new MobEffectInstance(
                    req.effect(),
                    req.duration(),
                    req.amplifier(),
                    req.ambient(),
                    req.visible(),
                    req.showIcon()
                ));
            }
        } finally {
            APPLYING_SCALED_EFFECT.set(Boolean.FALSE);
        }
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        float mult = 1.0f;
        if (entity instanceof ServerPlayer player) {
            SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player));
            if (Math.abs(prof.incomingHealDelta()) > 0.001) {
                mult *= (float) Math.max(0.0, 1.0 + prof.incomingHealDelta());
            }
            if (prof.outgoingHealBonus() > 0.001) {
                mult *= (float) (1.0 + prof.outgoingHealBonus());
            }
        } else {
            long now = entity.level().getGameTime();
            if (entity.getPersistentData().getLong(TAG_HEALER_POTION_UNTIL) >= now) {
                float bonus = entity.getPersistentData().getFloat(TAG_HEALER_POTION_BONUS);
                if (bonus > 0.0f) {
                    mult *= (1.0f + bonus);
                }
            }
        }
        if (hasActiveSupportAura(entity)) {
            mult *= 1.10f;
        }
        if (mult != 1.0f) {
            event.setAmount(Math.max(0.0f, event.getAmount() * mult));
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getProjectile() instanceof ThrownPotion thrown
            && !thrown.level().isClientSide()
            && thrown.getOwner() instanceof ServerPlayer thrower) {
            double outBonus = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(thrower)).outgoingHealBonus();
            if (outBonus <= 0.001) {
                return;
            }
            long expiry = thrown.level().getGameTime() + 4L;
            for (LivingEntity near : thrown.level().getEntitiesOfClass(
                LivingEntity.class, thrown.getBoundingBox().inflate(4.5), LivingEntity::isAlive
            )) {
                near.getPersistentData().putLong(TAG_HEALER_POTION_UNTIL, expiry);
                near.getPersistentData().putFloat(TAG_HEALER_POTION_BONUS, (float) outBonus);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && attacker != event.getEntity()) {
            PlayerProgressionData atkData = ProgressionEvents.getData(attacker);
            SpecializationType.StatProfile atkProf = SpecializationType.computeCombinedProfile(atkData);
            WeaponMastery.MasteryResult mastery = WeaponMastery.evaluate(
                atkData, attacker.getMainHandItem(), attacker.getOffhandItem()
            );

            float dmgMult = 1.0f;
            if (atkProf.toxicBladeBonus() > 0.0 && (event.getEntity().hasEffect(MobEffects.POISON)
                || event.getEntity().hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                || event.getEntity().hasEffect(MobEffects.WEAKNESS)
                || IronsSpellbooksCompat.isRooted(event.getEntity()))) {
                dmgMult *= (float) (1.0 + atkProf.toxicBladeBonus());
            }
            if (attacker.hasEffect(MobEffects.INVISIBILITY)
                && SpecializationType.hasFullInvisibilityUnlocked(atkData)) {
                dmgMult *= 1.25f;
            }
            if (atkProf.catalyst()) {
                long debuffs = event.getEntity().getActiveEffects().stream()
                    .filter(eff -> eff.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                    .count();
                if (debuffs >= 2) {
                    dmgMult *= 1.10f;
                }
            }
            if (dmgMult != 1.0f) {
                event.setAmount(event.getAmount() * dmgMult);
            }

            if (atkProf.enemyDebuffDurationBonus() > 0.0) {
                event.getEntity().getPersistentData().putUUID(TAG_LAST_ATTACKER, attacker.getUUID());
                event.getEntity().getPersistentData().putLong(TAG_LAST_ATTACKER_TICK, attacker.level().getGameTime());
            }

            if (event.getSource().getDirectEntity() == attacker && event.getAmount() > 0.0f) {
                if (atkProf.bloodlustMaxStacks() > 0) {
                    int[] bl = BLOODLUST_STATE.computeIfAbsent(attacker.getUUID(), id -> new int[2]);
                    bl[0] = Math.min(atkProf.bloodlustMaxStacks(), bl[0] + 1);
                    bl[1] = attacker.tickCount + 80;
                    applyBloodlustModifiers(attacker, bl[0]);
                }
                if (atkProf.duelistTempo() && mastery.status() == WeaponMastery.MasteryStatus.MATCH) {
                    int hits = DUELIST_HIT_COUNT.getOrDefault(attacker.getUUID(), 0) + 1;
                    if (hits >= 3) {
                        hits = 0;
                        IronsSpellbooksCompat.restoreManaFraction(attacker, 0.10f);
                    }
                    DUELIST_HIT_COUNT.put(attacker.getUUID(), hits);
                }
                if (atkProf.battleMageArcaneFlow()) {
                    IronsSpellbooksCompat.restoreManaFraction(attacker, 0.08f);
                    IronsSpellbooksCompat.reduceActiveCooldowns(attacker, 10);
                }
                if (atkProf.instantKillChance() > 0.0 && !ProgressionEvents.isBossEntity(event.getEntity())
                    && attacker.getRandom().nextDouble() < atkProf.instantKillChance()) {
                    event.setAmount(event.getEntity().getMaxHealth() * 10.0f + 1000.0f);
                    if (event.getEntity().level() instanceof ServerLevel srv) {
                        srv.sendParticles(
                            ParticleTypes.SOUL_FIRE_FLAME,
                            event.getEntity().getX(),
                            event.getEntity().getY() + event.getEntity().getBbHeight() * 0.5,
                            event.getEntity().getZ(),
                            18, 0.35, 0.45, 0.35, 0.05
                        );
                        srv.playSound(
                            null,
                            event.getEntity().getX(),
                            event.getEntity().getY(),
                            event.getEntity().getZ(),
                            SoundEvents.WITHER_HURT,
                            SoundSource.PLAYERS,
                            0.9f,
                            1.35f
                        );
                    }
                    attacker.displayClientMessage(
                        Component.literal("☠ Миттєве вбивство!").withStyle(ChatFormatting.DARK_RED),
                        true
                    );
                }
            }
        }

        if (event.getEntity() instanceof ServerPlayer defender) {
            SpecializationType.StatProfile defProf = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(defender));
            DamageSource source = event.getSource();
            float inMult = 1.0f;

            if (defProf.aoeIncomingDamageMult() > 0.0 && source.is(DamageTypeTags.IS_EXPLOSION)) {
                inMult *= (float) (1.0 + defProf.aoeIncomingDamageMult());
            }
            if (defProf.incomingPhysicalDamageMult() > 0.0 && !source.is(DamageTypeTags.BYPASSES_ARMOR)
                && source.getDirectEntity() != null) {
                inMult *= (float) (1.0 + defProf.incomingPhysicalDamageMult());
            }
            if (defProf.lowHpIncomingDamageMult() > 0.0 && defender.getHealth() / Math.max(1.0f, defender.getMaxHealth()) < 0.40f) {
                inMult *= (float) (1.0 + defProf.lowHpIncomingDamageMult());
            }
            if (defProf.crowdVulnerability() > 0.0 || defProf.duelistFlexStance()) {
                int nearby = defender.level().getEntitiesOfClass(
                    LivingEntity.class, defender.getBoundingBox().inflate(4.0),
                    e -> e != defender && e.isAlive() && e instanceof Enemy
                ).size();
                if (nearby >= 3) {
                    if (defProf.duelistFlexStance()) {
                        if (defProf.crowdVulnerability() > 0.10) {
                            inMult *= 1.10f;
                        } else if (defProf.crowdVulnerability() <= 0.001) {
                            inMult *= 0.90f;
                        } else {
                            inMult *= (float) (1.0 + defProf.crowdVulnerability());
                        }
                    } else if (defProf.crowdVulnerability() > 0.0) {
                        inMult *= (float) (1.0 + defProf.crowdVulnerability());
                    }
                }
            }
            if (defProf.poisonAcidResist() > 0.0 && isPoisonOrMagicSource(source)) {
                inMult *= (float) Math.max(0.10, 1.0 - defProf.poisonAcidResist());
            }
            if (defProf.incomingCritDamageReduction() > 0.0
                && source.getEntity() instanceof LivingEntity
                && !(source.getEntity() instanceof Player)
                && event.getAmount() > defender.getMaxHealth() * 0.35f) {
                inMult *= (float) Math.max(0.25, 1.0 - defProf.incomingCritDamageReduction());
            }
            if (defProf.parryWeakness() && defender.isBlocking()
                && source.getEntity() instanceof LivingEntity atkMob) {
                atkMob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
            }
            if (inMult != 1.0f) {
                event.setAmount(event.getAmount() * inMult);
            }

            float finalAmount = event.getAmount();
            boolean isLight = finalAmount <= 4.0f || finalAmount < defender.getMaxHealth() * 0.15f;
            LAST_HIT_INFO.put(defender.getUUID(), new LastHit(defender.level().getGameTime(), isLight));
        }
    }

    @SubscribeEvent
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide() || !event.getBlocked()) {
            return;
        }
        SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player));
        if (prof.duelistAbsoluteRhythm()) {
            IronsSpellbooksCompat.reduceActiveCooldowns(player, 30);
        }
    }

    @SubscribeEvent
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player));
        if (!prof.hyperarmor()) {
            return;
        }
        LastHit hit = LAST_HIT_INFO.get(player.getUUID());
        if (hit != null && player.level().getGameTime() - hit.gameTime() <= 2L && hit.isLight()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMobEffectAdded(MobEffectEvent.Added event) {
        if (APPLYING_SCALED_EFFECT.get()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst.isInfiniteDuration() || inst.getDuration() <= 1) {
            return;
        }
        MobEffectCategory category = inst.getEffect().value().getCategory();

        if (entity instanceof ServerPlayer player && category == MobEffectCategory.BENEFICIAL) {
            double buffBonus = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player)).buffPotionDurationBonus();
            if (buffBonus > 0.001) {
                int scaled = Math.max(1, (int) Math.round(inst.getDuration() * (1.0 + buffBonus)));
                if (scaled > inst.getDuration()) {
                    inst.update(new MobEffectInstance(
                        inst.getEffect(),
                        scaled,
                        inst.getAmplifier(),
                        inst.isAmbient(),
                        inst.isVisible(),
                        inst.showIcon()
                    ));
                }
            }
            return;
        }

        if (category == MobEffectCategory.HARMFUL) {
            ServerPlayer sourcePlayer = resolveEffectAttacker(event, entity);
            if (sourcePlayer != null && sourcePlayer != entity) {
                double enemyBonus = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(sourcePlayer)).enemyDebuffDurationBonus();
                if (enemyBonus > 0.001) {
                    int scaled = Math.max(1, (int) Math.round(inst.getDuration() * (1.0 + enemyBonus)));
                    if (scaled > inst.getDuration()) {
                        inst.update(new MobEffectInstance(
                            inst.getEffect(),
                            scaled,
                            inst.getAmplifier(),
                            inst.isAmbient(),
                            inst.isVisible(),
                            inst.showIcon()
                        ));
                    }
                }
            }

            double selfReduction = 0.0;
            if (entity instanceof ServerPlayer defender) {
                selfReduction += SpecializationType.computeCombinedProfile(ProgressionEvents.getData(defender)).debuffDurationSelfReduction();
            }
            if (hasActiveSupportAura(entity)) {
                selfReduction += 0.15;
            }
            if (selfReduction > 0.001) {
                double factor = Math.max(0.10, 1.0 - selfReduction);
                int scaled = Math.max(1, (int) Math.round(inst.getDuration() * factor));
                MobEffectInstance oldInst = event.getOldEffectInstance();
                int oldDur = (oldInst != null && oldInst.getAmplifier() == inst.getAmplifier()) ? oldInst.getDuration() : 0;
                int targetDur = Math.max(oldDur, scaled);
                if (targetDur < inst.getDuration() && (oldInst == null || oldInst.getAmplifier() <= inst.getAmplifier())) {
                    PENDING_EFFECT_RESIZES.add(new PendingEffectResize(
                        entity,
                        inst.getEffect(),
                        targetDur,
                        inst.getAmplifier(),
                        inst.isAmbient(),
                        inst.isVisible(),
                        inst.showIcon()
                    ));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide() || player.getAbilities().instabuild) {
            return;
        }
        ItemStack stack = event.getItem();
        if (stack.getItem() instanceof PotionItem && !(stack.getItem() instanceof ThrowablePotionItem)) {
            SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player));
            if (prof.frugalBrewer() && player.getRandom().nextFloat() < 0.25f) {
                event.setResultStack(stack.copy());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() || event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.getAbilities().instabuild || BossEvents.isRootStunned(player)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof ThrowablePotionItem && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            SpecializationType.StatProfile prof = SpecializationType.computeCombinedProfile(ProgressionEvents.getData(player));
            if (prof.frugalBrewer() && player.getRandom().nextFloat() < 0.25f) {
                // ThrowablePotionItem.use() consumes 1 after this event; growing by 1 preserves the stack.
                stack.grow(1);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        BLOODLUST_STATE.remove(uuid);
        DUELIST_HIT_COUNT.remove(uuid);
        LAST_HIT_INFO.remove(uuid);
        if (event.getEntity() instanceof ServerPlayer player) {
            clearBloodlustModifiers(player);
            updateCloseCastModifier(player, false);
        }
        Iterator<PendingEffectResize> it = PENDING_EFFECT_RESIZES.iterator();
        while (it.hasNext()) {
            if (it.next().target().getUUID().equals(uuid)) {
                it.remove();
            }
        }
    }

    private static boolean hasActiveSupportAura(LivingEntity entity) {
        return entity.getPersistentData().getLong(TAG_SUPPORT_AURA_UNTIL) >= entity.level().getGameTime();
    }

    private static boolean isPoisonOrMagicSource(DamageSource source) {
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) {
            return true;
        }
        String msgId = source.getMsgId();
        return msgId != null && (msgId.contains("poison") || msgId.contains("acid"));
    }

    private static ServerPlayer resolveEffectAttacker(MobEffectEvent.Added event, LivingEntity target) {
        Entity src = event.getEffectSource();
        if (src instanceof ServerPlayer sp) {
            return sp;
        }
        if (src instanceof Projectile proj && proj.getOwner() instanceof ServerPlayer sp) {
            return sp;
        }
        if (src instanceof AreaEffectCloud cloud && cloud.getOwner() instanceof ServerPlayer sp) {
            return sp;
        }
        if (src == null && target.getPersistentData().hasUUID(TAG_LAST_ATTACKER)) {
            long hitTick = target.getPersistentData().getLong(TAG_LAST_ATTACKER_TICK);
            if (target.level().getGameTime() - hitTick <= 2L) {
                MinecraftServer server = target.getServer();
                if (server != null) {
                    return server.getPlayerList().getPlayer(target.getPersistentData().getUUID(TAG_LAST_ATTACKER));
                }
            }
        }
        return null;
    }

    private static void updateCloseCastModifier(ServerPlayer player, boolean grant) {
        BuiltInRegistries.ATTRIBUTE.getHolder(CAST_TIME_ATTR_ID).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst == null) {
                return;
            }
            boolean hasMod = inst.hasModifier(CLOSE_CAST_MOD_ID);
            if (grant && !hasMod) {
                inst.addTransientModifier(new AttributeModifier(
                    CLOSE_CAST_MOD_ID, 0.15, AttributeModifier.Operation.ADD_VALUE
                ));
            } else if (!grant && hasMod) {
                inst.removeModifier(CLOSE_CAST_MOD_ID);
            }
        });
    }

    private static void applyBloodlustModifiers(ServerPlayer player, int stacks) {
        clearBloodlustModifiers(player);
        AttributeInstance dmg = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null) {
            dmg.addTransientModifier(new AttributeModifier(BLOODLUST_DMG_ID, 0.015 * stacks, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        AttributeInstance spd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (spd != null) {
            spd.addTransientModifier(new AttributeModifier(BLOODLUST_SPD_ID, 0.01 * stacks, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    private static void clearBloodlustModifiers(ServerPlayer player) {
        AttributeInstance dmg = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null) dmg.removeModifier(BLOODLUST_DMG_ID);
        AttributeInstance spd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (spd != null) spd.removeModifier(BLOODLUST_SPD_ID);
    }
}
