package com.swampwanderer.compat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.progression.ProgressionNetwork;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.List;

@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class LichKatanaCombat {
    public static final int MAX_AMMO = 6;
    public static final String ABILITY_REVOLVER_NORMAL = "lich_katana:revolver_normal";
    public static final String ABILITY_REVOLVER_CHARGED = "lich_katana:revolver_charged";
    public static final String ABILITY_REVOLVER_RELOAD = "lich_katana:revolver_reload";
    public static final String ABILITY_BACKSTAB = "lich_katana:backstab";
    public static final String ABILITY_QUEN = "lich_katana:quen";
    public static final String ABILITY_STEP = "lich_katana:step";
    public static final String ABILITY_SHADOW_STEP = "lich_katana:shadow_step";

    private static final int BACKSTAB_COOLDOWN_TICKS = 60;
    private static final String TAG_AMMO = "swampwanderer_revolver_ammo";
    private static final String TAG_RELOAD_DAMAGE = "swampwanderer_revolver_reload_dmg";
    private static final String TAG_BACKSTAB_EXEC_TICK = "swampwanderer_backstab_exec_tick";
    private static final String TAG_BACKSTAB_STRIKE_TICK = "swampwanderer_backstab_strike_tick";
    private static final String TAG_BACKSTAB_TARGET_UUID = "swampwanderer_backstab_target_uuid";
    private static final String TAG_BACKSTAB_LOCK_X = "swampwanderer_backstab_lock_x";
    private static final String TAG_BACKSTAB_LOCK_Y = "swampwanderer_backstab_lock_y";
    private static final String TAG_BACKSTAB_LOCK_Z = "swampwanderer_backstab_lock_z";

    private static final ResourceLocation ELDRITCH_BLAST_SOUND =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "eldritch_blast");
    private static final ResourceLocation WOM_TIME_TRAVEL_SOUND =
        ResourceLocation.fromNamespaceAndPath("wom", "time_travel");

    private LichKatanaCombat() {}

    public static boolean isTimeTravelActive(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        var tag = player.getPersistentData();
        return tag.contains(TAG_BACKSTAB_EXEC_TICK) || tag.contains(TAG_BACKSTAB_STRIKE_TICK);
    }

    private static int getBackstabMaxCooldownTicks() {
        return Math.max(1, com.swampwanderer.item.WeaponBalanceConfig.get().backstabCooldownTicks);
    }

    private static boolean isValidCombatTarget(ServerPlayer player, LivingEntity target) {
        if (target == null || target == player || !target.isAlive() || !target.isPickable() || target.isSpectator()) {
            return false;
        }
        if (target instanceof net.minecraft.world.entity.player.Player p && p.isCreative()) {
            return false;
        }
        return !com.swampwanderer.classes.ClassAllyHelper.isAlly(player, target);
    }

    public static void interruptKatanaAttack(ServerPlayer player) {
        if (player == null || !EpicFightSkillBridge.isLoaded()) {
            return;
        }
        EfBridge.interruptKatanaAttack(player);
    }

    public static void cancelAllKatanaActions(ServerPlayer player, boolean includeDodges) {
        if (player == null) {
            return;
        }
        var tag = player.getPersistentData();
        boolean wasTimeTravel = isTimeTravelActive(player);
        if (wasTimeTravel) {
            tag.remove(TAG_BACKSTAB_EXEC_TICK);
            tag.remove(TAG_BACKSTAB_STRIKE_TICK);
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            tag.remove(TAG_BACKSTAB_LOCK_X);
            tag.remove(TAG_BACKSTAB_LOCK_Y);
            tag.remove(TAG_BACKSTAB_LOCK_Z);
            player.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);
            int rem = WeaponAbilitySystem.getRemainingCooldownTicks(player, ABILITY_BACKSTAB);
            PacketDistributor.sendToPlayer(
                player,
                new ProgressionNetwork.BackstabStatePayload(rem, getBackstabMaxCooldownTicks(), false)
            );
        }
        tag.putBoolean("swampwanderer_revolver_stance", false);
        tag.putBoolean("swampwanderer_quen_guard_held", false);
        if (player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
            com.swampwanderer.progression.ProgressionEvents.deactivateQuen(player, false);
        }
        if (EpicFightSkillBridge.isLoaded()) {
            EfBridge.cancelAnimationsAndResetCombo(player, includeDodges);
        }
    }

    public static int getAmmo(ServerPlayer player) {
        var tag = player.getPersistentData();
        if (!tag.contains(TAG_AMMO)) {
            tag.putInt(TAG_AMMO, MAX_AMMO);
            return MAX_AMMO;
        }
        return Mth.clamp(tag.getInt(TAG_AMMO), 0, MAX_AMMO);
    }

    public static float getReloadProgress(ServerPlayer player) {
        if (getAmmo(player) > 0) {
            return 0.0f;
        }
        float required = (float) Math.max(1.0, com.swampwanderer.item.WeaponBalanceConfig.get().revolverReloadDamage);
        return Mth.clamp(player.getPersistentData().getFloat(TAG_RELOAD_DAMAGE) / required, 0.0f, 1.0f);
    }

    public static void syncAmmo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ProgressionNetwork.RevolverAmmoSyncPayload(getAmmo(player), getReloadProgress(player)));
    }

    public static void setAmmo(ServerPlayer player, int ammo) {
        int clamped = Mth.clamp(ammo, 0, MAX_AMMO);
        var tag = player.getPersistentData();
        tag.putInt(TAG_AMMO, clamped);
        tag.putFloat(TAG_RELOAD_DAMAGE, 0.0f);
        syncAmmo(player);
    }

    private static void reloadRevolver(ServerPlayer player) {
        player.getPersistentData().putFloat(TAG_RELOAD_DAMAGE, 0.0f);
        setAmmo(player, MAX_AMMO);
        if (player.getMainHandItem().getItem() instanceof LichBlackKatanaItem) {
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 0.4f, 1.75f
            );
            player.level().playSound(
                null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.25f, 1.8f
            );
        }
    }

    public static void onPerfectParry(ServerPlayer player) {
        if (player != null
                && player.getMainHandItem().getItem() instanceof LichBlackKatanaItem
                && getAmmo(player) < MAX_AMMO) {
            reloadRevolver(player);
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.getEntity() == player
                || event.getNewDamage() <= 0.0f) {
            return;
        }
        if (!(player.getMainHandItem().getItem() instanceof LichBlackKatanaItem) || getAmmo(player) > 0) {
            return;
        }
        float countedDmg = WeaponAbilitySystem.computeReloadDamage(
            player, ABILITY_REVOLVER_RELOAD, event.getSource(), event.getNewDamage()
        );
        if (countedDmg <= 0.0f) {
            return;
        }
        var tag = player.getPersistentData();
        float total = tag.getFloat(TAG_RELOAD_DAMAGE) + countedDmg;
        float required = (float) Math.max(1.0, com.swampwanderer.item.WeaponBalanceConfig.get().revolverReloadDamage);
        if (total >= required) {
            reloadRevolver(player);
        } else {
            tag.putFloat(TAG_RELOAD_DAMAGE, total);
            syncAmmo(player);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer victim) {
            cancelAllKatanaActions(victim, false);
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.getEntity() == player) {
            return;
        }
        if (!(player.getMainHandItem().getItem() instanceof LichBlackKatanaItem) || getAmmo(player) > 0) {
            return;
        }
        if (!WeaponAbilitySystem.canTriggerReloadOnKill(player, ABILITY_REVOLVER_RELOAD, event.getSource())) {
            return;
        }
        reloadRevolver(player);
    }

    public static void tickPlayer(ServerPlayer player) {
        var tag = player.getPersistentData();
        long now = player.level().getGameTime();
        if (!(player.getMainHandItem().getItem() instanceof LichBlackKatanaItem)) {
            if (isTimeTravelActive(player)
                    || tag.getBoolean("swampwanderer_revolver_stance")
                    || tag.getBoolean("swampwanderer_quen_guard_held")
                    || player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
                cancelAllKatanaActions(player, false);
            }
        }
        if (player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
            boolean stillGuarding = player.getMainHandItem().getItem() instanceof LichBlackKatanaItem
                && tag.getBoolean("swampwanderer_quen_guard_held");
            if (!stillGuarding) {
                com.swampwanderer.progression.ProgressionEvents.deactivateQuen(player, false);
            } else if (player.tickCount % 2 == 0) {
                // 10 mana per second (1.0 mana every 2 ticks)
                if (!WeaponAbilitySystem.tryConsumeMana(player, ABILITY_QUEN, 1.0f)) {
                    com.swampwanderer.progression.ProgressionEvents.deactivateQuen(player, true);
                }
            }
        }
        boolean locked = tag.contains(TAG_BACKSTAB_EXEC_TICK);
        if (locked) {
            long execTick = tag.getLong(TAG_BACKSTAB_EXEC_TICK);
            if (now >= execTick) {
                executePendingBackstab(player);
                locked = false;
            } else {
                // Freeze player movement until Time Travel vanish finishes
                player.setDeltaMovement(Vec3.ZERO);
                player.hurtMarked = true;
                double lx = tag.getDouble(TAG_BACKSTAB_LOCK_X);
                double ly = tag.getDouble(TAG_BACKSTAB_LOCK_Y);
                double lz = tag.getDouble(TAG_BACKSTAB_LOCK_Z);
                if (player.distanceToSqr(lx, ly, lz) > 0.01) {
                    player.teleportTo(lx, ly, lz);
                }
            }
        }
        if (tag.contains(TAG_BACKSTAB_STRIKE_TICK) && now >= tag.getLong(TAG_BACKSTAB_STRIKE_TICK)) {
            executeDelayedBackstabStrike(player);
        }
        int remainingCd = WeaponAbilitySystem.getRemainingCooldownTicks(player, ABILITY_BACKSTAB);
        boolean holdingKatana = player.getMainHandItem().getItem() instanceof LichBlackKatanaItem;
        if (locked || remainingCd > 0 || (holdingKatana && player.tickCount % 20 == 0)) {
            PacketDistributor.sendToPlayer(
                player,
                new ProgressionNetwork.BackstabStatePayload(remainingCd, getBackstabMaxCooldownTicks(), locked)
            );
        }
        if (player.tickCount == 1 || (player.tickCount % 40 == 0 && holdingKatana)) {
            syncAmmo(player);
        }
    }

    public static void handleRevolverShoot(ServerPlayer player, boolean charged, float yaw, float pitch) {
        if (!(player.getMainHandItem().getItem() instanceof LichBlackKatanaItem)
                || player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel sl)) {
            return;
        }
        String abilityId = charged ? ABILITY_REVOLVER_CHARGED : ABILITY_REVOLVER_NORMAL;
        if (WeaponAbilitySystem.isOnCooldown(player, abilityId)) {
            return;
        }
        int ammo = getAmmo(player);
        int cost = charged ? 2 : 1;
        if (ammo < cost) {
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.45f, 1.6f);
            return;
        }
        var wc = com.swampwanderer.item.WeaponBalanceConfig.get();
        if (charged) {
            float maxMana = IronsSpellbooksCompat.getMaxMana(player);
            double pct = Mth.clamp(wc.revolverChargedManaPct, 0.0, 1.0);
            float manaCost = (float) Math.max(1.0, Math.round(maxMana * pct));
            if (!WeaponAbilitySystem.tryConsumeMana(player, abilityId, manaCost)) {
                player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal(
                        "Недостатньо мани для зарядженого пострілу (" + Math.round(manaCost) + " / " + Math.round(pct * 100.0) + "%)!"
                    ).withStyle(net.minecraft.ChatFormatting.RED),
                    true
                );
                sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.45f, 1.4f);
                return;
            }
        }

        WeaponAbilitySystem.startCooldown(player, abilityId, charged ? wc.revolverChargedCooldownTicks : wc.revolverNormalCooldownTicks);
        setAmmo(player, ammo - cost);

        float safeYaw = Float.isFinite(yaw) ? yaw : player.getYRot();
        float safePitch = Mth.clamp(Float.isFinite(pitch) ? pitch : player.getXRot(), -90.0f, 90.0f);
        Vec3 look = Vec3.directionFromRotation(safePitch, safeYaw).normalize();
        Vec3 eye = player.getEyePosition();
        // Left-hand muzzle offset slightly to the left of the player's camera
        Vec3 right = new Vec3(-look.z, 0.0, look.x);
        if (right.lengthSqr() > 1e-4) {
            right = right.normalize();
        }
        Vec3 muzzle = eye.add(look.scale(0.9)).subtract(right.scale(0.32)).add(0.0, -0.18, 0.0);

        double range = wc.revolverRange;
        Vec3 blockTarget = eye.add(look.scale(range));
        HitResult blockHit = sl.clip(new ClipContext(eye, blockTarget, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 endPos = blockHit.getType() == HitResult.Type.MISS ? blockTarget : blockHit.getLocation();
        double maxDist = eye.distanceTo(endPos);

        if (charged) {
            // Piercing Red Eldritch Blast along the beam
            AABB searchBox = new AABB(eye, endPos).inflate(1.25);
            List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> isValidCombatTarget(player, e));
            for (LivingEntity target : targets) {
                AABB inflated = target.getBoundingBox().inflate(0.65);
                if (inflated.clip(eye, endPos).isPresent() || inflated.contains(eye)) {
                    target.invulnerableTime = 0;
                    WeaponAbilitySystem.dealDamage(
                        player, target, abilityId,
                        player.damageSources().indirectMagic(player, player),
                        (float) wc.revolverChargedDamage
                    );
                    WeaponAbilitySystem.applyEffect(
                        player, target, abilityId,
                        new net.minecraft.world.effect.MobEffectInstance(
                            com.swampwanderer.SwampWandererMod.ROOT_STUN, wc.revolverChargedStunTicks, 0, false, true, true
                        )
                    );
                }
            }
            SoundEvent blastSound = BuiltInRegistries.SOUND_EVENT.get(ELDRITCH_BLAST_SOUND);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                blastSound != null ? blastSound : SoundEvents.WITHER_SHOOT,
                SoundSource.PLAYERS, 0.85f, 1.05f);
        } else {
            // Single-target normal revolver shot
            AABB searchBox = player.getBoundingBox().expandTowards(look.scale(maxDist)).inflate(1.0);
            EntityHitResult entHit = ProjectileUtil.getEntityHitResult(
                player, eye, endPos, searchBox,
                e -> e instanceof LivingEntity le && isValidCombatTarget(player, le),
                maxDist * maxDist
            );
            if (entHit != null && entHit.getEntity() instanceof LivingEntity target) {
                endPos = entHit.getLocation();
                target.invulnerableTime = 0;
                WeaponAbilitySystem.dealDamage(
                    player, target, abilityId,
                    player.damageSources().playerAttack(player),
                    (float) wc.revolverNormalDamage
                );
                sl.sendParticles(ParticleTypes.CRIT, endPos.x, endPos.y, endPos.z, 6, 0.12, 0.12, 0.12, 0.1);
            }
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.75f, 1.55f);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.25f, 1.9f);
        }

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player,
            new ProgressionNetwork.RevolverShotVfxPayload(
                charged, muzzle.x, muzzle.y, muzzle.z, endPos.x, endPos.y, endPos.z
            )
        );
    }

    public static void handleBackstabStrike(ServerPlayer player, float yaw, float pitch) {
        if (!(player.getMainHandItem().getItem() instanceof LichBlackKatanaItem)
                || player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel sl)) {
            return;
        }
        long now = sl.getGameTime();
        if (WeaponAbilitySystem.isOnCooldown(player, ABILITY_BACKSTAB)) {
            return;
        }

        float safeYaw = Float.isFinite(yaw) ? yaw : player.getYRot();
        float safePitch = Mth.clamp(Float.isFinite(pitch) ? pitch : player.getXRot(), -90.0f, 90.0f);
        Vec3 eye = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(safePitch, safeYaw).normalize();
        double maxRange = com.swampwanderer.item.WeaponBalanceConfig.get().backstabRange;

        List<LivingEntity> candidates = sl.getEntitiesOfClass(
            LivingEntity.class,
            player.getBoundingBox().inflate(maxRange),
            e -> isValidCombatTarget(player, e) && player.hasLineOfSight(e)
        );
        LivingEntity target = candidates.stream()
            .filter(e -> {
                Vec3 toTarget = e.getEyePosition().subtract(eye);
                double dist = toTarget.length();
                return dist <= maxRange && dist > 0.3 && toTarget.normalize().dot(look) >= 0.88;
            })
            .max(Comparator.comparingDouble(e -> e.getEyePosition().subtract(eye).normalize().dot(look)))
            .orElse(null);

        if (target == null) {
            return;
        }

        var tag = player.getPersistentData();
        if (tag.contains(TAG_BACKSTAB_EXEC_TICK) || tag.contains(TAG_BACKSTAB_STRIKE_TICK)) {
            return;
        }
        int backstabCd = com.swampwanderer.item.WeaponBalanceConfig.get().backstabCooldownTicks;
        WeaponAbilitySystem.startCooldown(player, ABILITY_BACKSTAB, backstabCd);
        tag.putLong(TAG_BACKSTAB_EXEC_TICK, now + 20L); // 1.0s vanish before reappear & strike
        tag.putUUID(TAG_BACKSTAB_TARGET_UUID, target.getUUID());
        tag.putDouble(TAG_BACKSTAB_LOCK_X, player.getX());
        tag.putDouble(TAG_BACKSTAB_LOCK_Y, player.getY());
        tag.putDouble(TAG_BACKSTAB_LOCK_Z, player.getZ());
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        PacketDistributor.sendToPlayer(
            player,
            new ProgressionNetwork.BackstabStatePayload(backstabCd, backstabCd, true)
        );

        double originX = player.getX();
        double originY = player.getY() + 1.0;
        double originZ = player.getZ();

        // Vanish: hide player for 1s and spawn short Black Hole Rift (disappears right after vanish)
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.INVISIBILITY, 22, 0, false, false, false
        ));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player,
            new ProgressionNetwork.BlackHoleRiftVfxPayload(false, originX, originY, originZ, 12)
        );

        SoundEvent ttSound = BuiltInRegistries.SOUND_EVENT.get(WOM_TIME_TRAVEL_SOUND);
        sl.playSound(null, originX, originY, originZ,
            ttSound != null ? ttSound : SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.0f);
    }

    private static void executePendingBackstab(ServerPlayer player) {
        var tag = player.getPersistentData();
        tag.remove(TAG_BACKSTAB_EXEC_TICK);
        tag.remove(TAG_BACKSTAB_LOCK_X);
        tag.remove(TAG_BACKSTAB_LOCK_Y);
        tag.remove(TAG_BACKSTAB_LOCK_Z);
        int rem = WeaponAbilitySystem.getRemainingCooldownTicks(player, ABILITY_BACKSTAB);
        PacketDistributor.sendToPlayer(
            player,
            new ProgressionNetwork.BackstabStatePayload(rem, getBackstabMaxCooldownTicks(), false)
        );
        if (!tag.hasUUID(TAG_BACKSTAB_TARGET_UUID) || !(player.level() instanceof ServerLevel sl)) {
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            player.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);
            return;
        }
        Entity ent = sl.getEntity(tag.getUUID(TAG_BACKSTAB_TARGET_UUID));
        player.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);

        if (!(ent instanceof LivingEntity target) || !isValidCombatTarget(player, target)) {
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            return;
        }

        // Compute position behind target's back
        Vec3 targetForward = Vec3.directionFromRotation(0.0f, target.getYRot()).normalize();
        Vec3 behindPos = target.position().subtract(targetForward.scale(1.65));
        if (!sl.noCollision(player, player.getBoundingBox().move(behindPos.subtract(player.position())))) {
            Vec3 closer = target.position().subtract(targetForward.scale(1.05));
            if (sl.noCollision(player, player.getBoundingBox().move(closer.subtract(player.position())))) {
                behindPos = closer;
            } else {
                behindPos = target.position();
            }
        }
        if (com.swampwanderer.block.LocationBarrierBlock.crossesBarrier(sl, player.getX(), player.getZ(), behindPos.x, behindPos.z)) {
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            return;
        }

        player.teleportTo(behindPos.x, behindPos.y, behindPos.z);

        // Short reappear Black Hole Rift that vanishes almost immediately after player appears
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player,
            new ProgressionNetwork.BlackHoleRiftVfxPayload(true, behindPos.x, behindPos.y + 1.0, behindPos.z, 9)
        );

        // Face the target's back
        Vec3 toTarget = target.position().subtract(behindPos);
        float faceYaw = (float) (Mth.atan2(toTarget.z, toTarget.x) * (180.0 / Math.PI)) - 90.0f;
        player.setYRot(faceYaw);
        player.setYHeadRot(faceYaw);

        if (EpicFightSkillBridge.isLoaded()) {
            EfBridge.setModelYaw(player, faceYaw);
        }

        // Strike immediately on the next tick after teleportation completes (1 tick = 0.05s)
        tag.putLong(TAG_BACKSTAB_STRIKE_TICK, sl.getGameTime() + 1L);
    }

    private static void executeDelayedBackstabStrike(ServerPlayer player) {
        var tag = player.getPersistentData();
        tag.remove(TAG_BACKSTAB_STRIKE_TICK);
        if (!tag.hasUUID(TAG_BACKSTAB_TARGET_UUID) || !(player.level() instanceof ServerLevel sl)) {
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            return;
        }
        Entity ent = sl.getEntity(tag.getUUID(TAG_BACKSTAB_TARGET_UUID));
        tag.remove(TAG_BACKSTAB_TARGET_UUID);

        if (EpicFightSkillBridge.isLoaded()) {
            EfBridge.playBackstabSlash(player);
        }

        if (!(ent instanceof LivingEntity target) || !isValidCombatTarget(player, target)) {
            return;
        }
        // If target dodged away (> 4.5 blocks) during the 0.5s reaction window, slash whiffs
        if (player.distanceToSqr(target) > 4.5 * 4.5) {
            return;
        }

        target.invulnerableTime = 0;
        WeaponAbilitySystem.dealDamage(
            player, target, ABILITY_BACKSTAB,
            player.damageSources().playerAttack(player),
            (float) com.swampwanderer.item.WeaponBalanceConfig.get().backstabDamage
        );
        ProgressionNetwork.sendCritFeedback(player, true, 2.0f);
        sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.3, 0.3, 0.3, 0.15);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.95f);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var tag = player.getPersistentData();
            tag.remove(TAG_BACKSTAB_EXEC_TICK);
            tag.remove(TAG_BACKSTAB_STRIKE_TICK);
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            tag.remove(TAG_BACKSTAB_LOCK_X);
            tag.remove(TAG_BACKSTAB_LOCK_Y);
            tag.remove(TAG_BACKSTAB_LOCK_Z);
            tag.remove("swampwanderer_quen_guard_held");
            tag.remove("swampwanderer_quen_start_tick");
            tag.remove("swampwanderer_revolver_stance");
            if (player.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
                player.removeEffect(SwampWandererMod.QUEN_SHIELD);
                player.getData(com.swampwanderer.progression.ProgressionAttachments.PLAYER_PROGRESSION).setQuenShieldHp(0.0f);
            }
        }
    }

    private static final class EfBridge {
        private static boolean isKatanaAttackAnimation(
            yesman.epicfight.api.asset.AssetAccessor<? extends yesman.epicfight.api.animation.types.DynamicAnimation> anim
        ) {
            if (anim == null) {
                return false;
            }
            return anim == EpicFightCompat.LICH_KATANA_AUTO1
                || anim == EpicFightCompat.LICH_KATANA_AUTO2
                || anim == EpicFightCompat.LICH_KATANA_AUTO3
                || anim == EpicFightCompat.LICH_KATANA_DASH
                || anim == EpicFightCompat.LICH_KATANA_AIRSLASH
                || anim.get() instanceof yesman.epicfight.api.animation.types.AttackAnimation;
        }

        static void interruptKatanaAttack(ServerPlayer player) {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) {
                return;
            }
            var animPlayer = patch.getServerAnimator().animationPlayer;
            if (!animPlayer.isEnd()) {
                var realAnim = animPlayer.getRealAnimation();
                if (isKatanaAttackAnimation(realAnim)) {
                    patch.stopPlaying(realAnim);
                    patch.updateEntityState();
                }
            }
        }

        static void cancelAnimationsAndResetCombo(ServerPlayer player, boolean includeDodges) {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) {
                return;
            }
            var animPlayer = patch.getServerAnimator().animationPlayer;
            if (!animPlayer.isEnd()) {
                var realAnim = animPlayer.getRealAnimation();
                boolean shouldStop = isKatanaAttackAnimation(realAnim)
                    || realAnim == EpicFightCompat.LICH_KATANA_GUARD
                    || realAnim == EpicFightCompat.LICH_REVOLVER_AIMING;
                if (!shouldStop && includeDodges && realAnim != null && realAnim.registryName() != null) {
                    String path = realAnim.registryName().getPath();
                    shouldStop = path.contains("shadow_step") || path.contains("step");
                }
                if (shouldStop) {
                    patch.stopPlaying(realAnim);
                    patch.updateEntityState();
                }
            }
            var basicSlot = patch.getSkill(yesman.epicfight.skill.SkillSlots.COMBO_ATTACKS);
            if (basicSlot != null && basicSlot.getDataManager().hasData(yesman.epicfight.registry.entries.EpicFightSkillDataKeys.COMBO_COUNTER)) {
                basicSlot.getDataManager().setData(yesman.epicfight.registry.entries.EpicFightSkillDataKeys.COMBO_COUNTER, 0);
            }
        }

        static void setModelYaw(ServerPlayer player, float faceYaw) {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch != null) {
                patch.setModelYRot(faceYaw, true);
            }
        }

        static void playBackstabSlash(ServerPlayer player) {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch != null && EpicFightCompat.LICH_KATANA_AUTO2 != null) {
                patch.playAnimationSynchronized(EpicFightCompat.LICH_KATANA_AUTO2, 0.0f);
            }
        }
    }
}
