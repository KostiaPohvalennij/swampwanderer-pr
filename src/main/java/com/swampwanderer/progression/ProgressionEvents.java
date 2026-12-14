package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import com.swampwanderer.item.SoulXpShardItem;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Core progression lifecycle events, Quen shield mechanics, melee crit/damage scaling,
 * Extra Bag death drops, and Soul XP Shard drops/pickup.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ProgressionEvents {
    private static final Map<UUID, Integer> CRIT_EVENT_TICK = new HashMap<>();

    private ProgressionEvents() {}

    public static PlayerProgressionData getData(Player player) {
        return player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
    }

    public static void saveAndSync(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ProgressionConfigManager.applyToPlayer(player);
        ProgressionNetwork.syncTo(player);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ProgressionConfigManager.load();
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            IronsSpellbooksCompat.unlockEldritchSpells(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            player.setHealth(player.getMaxHealth());
            IronsSpellbooksCompat.restoreFullMana(player);
            IronsSpellbooksCompat.unlockEldritchSpells(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ProgressionConfigManager.applyToPlayer(player);
            IronsSpellbooksCompat.unlockEldritchSpells(player);
            ProgressionNetwork.syncTo(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EpicFightSkillBridge.tickCoexistingSkills(player);
            PlayerProgressionData data = getData(player);
            if (data.getQuenCooldownTicks() > 0) {
                data.setQuenCooldownTicks(data.getQuenCooldownTicks() - 1);
            }
            if (data.getQuenShieldHp() > 0.0f && !player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
                data.setQuenShieldHp(0.0f);
            }
        }
    }

    @SubscribeEvent
    public static void onCriticalHit(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        CRIT_EVENT_TICK.put(player.getUUID(), player.tickCount);
        ProgressionConfig config = ProgressionConfigManager.get();
        PlayerProgressionData data = getData(player);
        ProgressionConfig.PassiveRule ccRule = config.getPassiveRule(PassiveStat.CRIT_CHANCE);
        WeaponMastery.MasteryResult mastery = WeaponMastery.evaluate(
            data, player.getMainHandItem(), player.getOffhandItem()
        );
        SpecializationType.StatProfile atkProf = SpecializationType.computeCombinedProfile(data);
        double backstab = (event.getTarget() instanceof LivingEntity target && isBehindTarget(player, target))
            ? atkProf.backstabCritChance()
            : 0.0;
        double weaponCrit = (player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
            || player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem) ? 5.0 : 0.0;
        double critChance = ccRule.cumulativeBonus(PassiveStat.CRIT_CHANCE, data.getPassiveRank(PassiveStat.CRIT_CHANCE))
            + atkProf.extraCritChance()
            + backstab
            + mastery.bonusCritChance()
            + weaponCrit;
        if (!event.isCriticalHit() && critChance > 0.0 && player.getRandom().nextDouble() * 100.0 < critChance) {
            event.setCriticalHit(true);
        }
        if (event.isCriticalHit()) {
            float mult = SpecializationType.FIXED_CRIT_MULTIPLIER;
            if (backstab > 0.0 && event.getTarget() instanceof LivingEntity target) {
                mult *= 1.35f;
                AssassinStealthEvents.onBackstabCrit(player, target);
            }
            if (event.getTarget() instanceof ServerPlayer defender) {
                double critRed = SpecializationType.computeCombinedProfile(getData(defender)).incomingCritDamageReduction();
                if (critRed > 0.0) {
                    mult = 1.0f + (mult - 1.0f) * (float) Math.max(0.1, 1.0 - critRed);
                }
            }
            event.setDamageMultiplier(mult);
            IronsSpellbooksCompat.triggerBattleMageResonance(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof Mob mobAttacker
            && (IronsSpellbooksCompat.isRooted(mobAttacker) || mobAttacker.hasEffect(SwampWandererMod.ROOT_STUN))) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypes.SONIC_BOOM) && event.getEntity() instanceof ServerPlayer targetPlayer) {
            long lastDodge = targetPlayer.getPersistentData().getLong("swampwanderer_last_dodge_tick");
            if (targetPlayer.level().getGameTime() - lastDodge <= 16L) {
                event.setCanceled(true);
                return;
            }
            if (event.getSource().getEntity() instanceof Warden w && w.getTarget() != targetPlayer) {
                event.setCanceled(true);
                return;
            }
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && attacker != event.getEntity()) {
            ProgressionConfig config = ProgressionConfigManager.get();
            PlayerProgressionData atkData = getData(attacker);
            SpecializationType.StatProfile atkProf = SpecializationType.computeCombinedProfile(atkData);
            WeaponMastery.MasteryResult mastery = WeaponMastery.evaluate(
                atkData, attacker.getMainHandItem(), attacker.getOffhandItem()
            );
            float dmgMult = mastery.damageMultiplier();
            if (dmgMult != 1.0f) {
                event.setAmount(event.getAmount() * dmgMult);
            }

            boolean hitFromBehind = isBehindTarget(attacker, event.getEntity());
            boolean didBackstabCrit = false;
            // Apply fixed 200% Crit for direct hits that bypassed Vanilla CriticalHitEvent (e.g. Epic Fight)
            if (event.getSource().getDirectEntity() == attacker) {
                Integer lastCritTick = CRIT_EVENT_TICK.get(attacker.getUUID());
                if (lastCritTick == null || lastCritTick != attacker.tickCount) {
                    ProgressionConfig.PassiveRule ccRule = config.getPassiveRule(PassiveStat.CRIT_CHANCE);
                    double backstab = hitFromBehind ? atkProf.backstabCritChance() : 0.0;
                    double weaponCrit = (attacker.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
                        || attacker.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem) ? 5.0 : 0.0;
                    double critChance = ccRule.cumulativeBonus(PassiveStat.CRIT_CHANCE, atkData.getPassiveRank(PassiveStat.CRIT_CHANCE))
                        + atkProf.extraCritChance()
                        + backstab
                        + mastery.bonusCritChance()
                        + weaponCrit;
                    if (critChance > 0.0 && attacker.getRandom().nextDouble() * 100.0 < critChance) {
                        float mult = SpecializationType.FIXED_CRIT_MULTIPLIER;
                        if (backstab > 0.0) {
                            mult *= 1.35f;
                            AssassinStealthEvents.onBackstabCrit(attacker, event.getEntity());
                            didBackstabCrit = true;
                        }
                        if (event.getEntity() instanceof ServerPlayer defender) {
                            double critRed = SpecializationType.computeCombinedProfile(getData(defender)).incomingCritDamageReduction();
                            if (critRed > 0.0) {
                                mult = 1.0f + (mult - 1.0f) * (float) Math.max(0.1, 1.0 - critRed);
                            }
                        }
                        event.setAmount(event.getAmount() * mult);
                        IronsSpellbooksCompat.triggerBattleMageResonance(attacker);
                        if (event.getEntity().level() instanceof ServerLevel srv) {
                            srv.sendParticles(
                                ParticleTypes.CRIT,
                                event.getEntity().getX(),
                                event.getEntity().getY() + event.getEntity().getBbHeight() * 0.5,
                                event.getEntity().getZ(),
                                10, 0.25, 0.25, 0.25, 0.1
                            );
                        }
                    }
                }
            }
            AssassinStealthEvents.handleStealthOnAttack(attacker, event.getEntity(), atkProf, hitFromBehind, didBackstabCrit);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingIncomingDamageQuen(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
            return;
        }
        PlayerProgressionData data = getData(player);
        float shield = data.getQuenShieldHp();
        if (shield <= 0.0f) {
            player.removeEffect(SwampWandererMod.QUEN_SHIELD);
            return;
        }
        float dmg = event.getAmount();
        if (dmg <= 0.0f) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (dmg < shield) {
            data.setQuenShieldHp(shield - dmg);
            event.setCanceled(true);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.3f);
            level.sendParticles(ParticleTypes.GLOW, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.4, 0.5, 0.4, 0.05);
        } else {
            data.setQuenShieldHp(0.0f);
            player.removeEffect(SwampWandererMod.QUEN_SHIELD);
            event.setAmount(Math.max(0.0f, dmg - shield));
            level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.4f);
            level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.6, 0.6, 0.6, 0.12);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.5))) {
                if (target != player && target instanceof Enemy) {
                    Vec3 push = target.position().subtract(player.position()).normalize().scale(0.85);
                    target.push(push.x, 0.35, push.z);
                    target.hurt(level.damageSources().magic(), 4.0f);
                }
            }
        }
    }

    public static void activateQuen(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PlayerProgressionData data = getData(player);
        int cd = data.getQuenCooldownTicks();
        if (cd > 0) {
            int sec = Math.max(1, (cd + 19) / 20);
            player.displayClientMessage(
                Component.translatable("message.swampwanderer.quen_cooldown", sec).withStyle(ChatFormatting.GOLD),
                true
            );
            return;
        }
        data.setQuenShieldHp(12.0f);
        data.setQuenCooldownTicks(300);
        player.addEffect(new MobEffectInstance(SwampWandererMod.QUEN_SHIELD, 20 * 30, 0, false, false, true));
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.1f);
        level.sendParticles(ParticleTypes.GLOW, player.getX(), player.getY() + 1.0, player.getZ(), 18, 0.5, 0.6, 0.5, 0.08);
        player.displayClientMessage(
            Component.translatable("message.swampwanderer.quen_activated").withStyle(ChatFormatting.YELLOW),
            true
        );
    }

    @SubscribeEvent
    public static void onPlayerDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
                return;
            }
            PlayerProgressionData data = getData(player);
            for (int i = 0; i < PlayerProgressionData.EXTRA_BAG_SIZE; i++) {
                ItemStack stack = data.getExtraBagStack(i);
                if (!stack.isEmpty()) {
                    ItemEntity drop = new ItemEntity(
                        player.level(),
                        player.getX(),
                        player.getY() + 0.5,
                        player.getZ(),
                        stack.copy()
                    );
                    drop.setPickUpDelay(40);
                    event.getDrops().add(drop);
                    data.setExtraBagStack(i, ItemStack.EMPTY);
                }
            }
            return;
        }

        if (event.getEntity() instanceof LivingEntity victim
            && event.getSource().getEntity() instanceof ServerPlayer) {
            int xp = Math.max(5, (int) Math.round(victim.getMaxHealth() * (victim.getMaxHealth() >= 100.0f ? 1.5 : 0.8)));
            ItemStack shard = new ItemStack(SwampWandererMod.SOUL_XP_SHARD.get(), 1);
            SoulXpShardItem.setXpAmount(shard, xp);
            ItemEntity orb = new ItemEntity(
                victim.level(),
                victim.getX(),
                victim.getY() + 0.4,
                victim.getZ(),
                shard
            );
            orb.setPickUpDelay(6);
            event.getDrops().add(orb);
        }
    }

    @SubscribeEvent
    public static void onItemPickupPre(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ItemEntity itemEntity = event.getItemEntity();
        ItemStack stack = itemEntity.getItem();
        if (!stack.is(SwampWandererMod.SOUL_XP_SHARD.get())) {
            return;
        }
        int totalXp = SoulXpShardItem.getXpAmount(stack) * Math.max(1, stack.getCount());
        PlayerProgressionData data = getData(player);
        int gained = data.addRpgXp(totalXp);
        itemEntity.discard();
        event.setCanPickup(TriState.FALSE);

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.35f);
        if (gained > 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.15f);
            player.displayClientMessage(
                Component.translatable("message.swampwanderer.rpg_level_up", data.getRpgLevel(), gained)
                    .withStyle(ChatFormatting.GOLD),
                true
            );
        }
        ProgressionNetwork.syncTo(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        CRIT_EVENT_TICK.remove(uuid);
        EpicFightSkillBridge.clearPlayerAuxContainers(uuid);
    }

    public static boolean isBossEntity(LivingEntity target) {
        return target instanceof ForgottenSwampWandererEntity
            || target instanceof net.minecraft.world.entity.boss.wither.WitherBoss
            || target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
            || target instanceof net.minecraft.world.entity.monster.ElderGuardian
            || target instanceof Warden
            || target.getType().is(Tags.EntityTypes.BOSSES);
    }

    public static boolean isBehindTarget(LivingEntity attacker, LivingEntity target) {
        Vec3 toTarget = new Vec3(target.getX() - attacker.getX(), 0.0, target.getZ() - attacker.getZ());
        Vec3 targetLook = Vec3.directionFromRotation(0.0f, target.getYRot());
        if (toTarget.lengthSqr() < 1.0E-5) return false;
        return toTarget.normalize().dot(targetLook.normalize()) > 0.5;
    }
}
