package com.swampwanderer.compat;

import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.progression.ProgressionNetwork;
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
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

import java.util.Comparator;
import java.util.List;

public final class LichKatanaCombat {
    public static final int MAX_AMMO = 6;
    private static final int BACKSTAB_COOLDOWN_TICKS = 60;
    private static final String TAG_AMMO = "swampwanderer_revolver_ammo";
    private static final String TAG_RELOAD_TICKS = "swampwanderer_revolver_reload_ticks";
    private static final String TAG_NORMAL_SHOT_CD = "swampwanderer_revolver_normal_cd_tick";
    private static final String TAG_CHARGED_SHOT_CD = "swampwanderer_revolver_charged_cd_tick";
    private static final String TAG_BACKSTAB_CD = "swampwanderer_backstab_cd_tick";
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

    private static boolean isKatanaAttackAnimation(yesman.epicfight.api.asset.AssetAccessor<? extends yesman.epicfight.api.animation.types.DynamicAnimation> anim) {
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

    public static void interruptKatanaAttack(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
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
            long rem = Math.max(0L, tag.getLong(TAG_BACKSTAB_CD) - player.level().getGameTime());
            PacketDistributor.sendToPlayer(
                player,
                new ProgressionNetwork.BackstabStatePayload((int) rem, BACKSTAB_COOLDOWN_TICKS, false)
            );
        }
        tag.putBoolean("swampwanderer_revolver_stance", false);
        tag.putBoolean("swampwanderer_quen_guard_held", false);
        if (player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
            player.removeEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD);
            player.getData(com.swampwanderer.progression.ProgressionAttachments.PLAYER_PROGRESSION).setQuenShieldHp(0.0f);
        }
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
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
    }

    public static int getAmmo(ServerPlayer player) {
        var tag = player.getPersistentData();
        if (!tag.contains(TAG_AMMO)) {
            tag.putInt(TAG_AMMO, MAX_AMMO);
            return MAX_AMMO;
        }
        return Mth.clamp(tag.getInt(TAG_AMMO), 0, MAX_AMMO);
    }

    public static void setAmmo(ServerPlayer player, int ammo) {
        int clamped = Mth.clamp(ammo, 0, MAX_AMMO);
        player.getPersistentData().putInt(TAG_AMMO, clamped);
        PacketDistributor.sendToPlayer(player, new ProgressionNetwork.RevolverAmmoSyncPayload(clamped));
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
                player.removeEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD);
                player.getData(com.swampwanderer.progression.ProgressionAttachments.PLAYER_PROGRESSION).setQuenShieldHp(0.0f);
            } else if (player.tickCount % 2 == 0) {
                // 10 mana per second (1.0 mana every 2 ticks)
                if (!IronsSpellbooksCompat.consumeMana(player, 1.0f)) {
                    player.removeEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD);
                    player.getData(com.swampwanderer.progression.ProgressionAttachments.PLAYER_PROGRESSION).setQuenShieldHp(0.0f);
                    EpicFightSkillBridge.playGuardBreak(player);
                    player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.4f);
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
        long cdUntil = tag.getLong(TAG_BACKSTAB_CD);
        int remainingCd = (int) Math.max(0L, cdUntil - now);
        if (locked || remainingCd > 0 || player.tickCount % 20 == 0) {
            PacketDistributor.sendToPlayer(
                player,
                new ProgressionNetwork.BackstabStatePayload(remainingCd, BACKSTAB_COOLDOWN_TICKS, locked)
            );
        }
        if (player.tickCount == 1 || (player.tickCount % 40 == 0 && player.getMainHandItem().getItem() instanceof LichBlackKatanaItem)) {
            PacketDistributor.sendToPlayer(player, new ProgressionNetwork.RevolverAmmoSyncPayload(getAmmo(player)));
        }
        int ammo = getAmmo(player);
        if (ammo >= MAX_AMMO) {
            tag.putInt(TAG_RELOAD_TICKS, 0);
            return;
        }
        int reloadTicks = tag.getInt(TAG_RELOAD_TICKS) + 1;
        if (reloadTicks >= 40) {
            tag.putInt(TAG_RELOAD_TICKS, 0);
            setAmmo(player, MAX_AMMO);
            if (player.getMainHandItem().getItem() instanceof LichBlackKatanaItem) {
                player.level().playSound(
                    null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 0.35f, 1.75f
                );
            }
        } else {
            tag.putInt(TAG_RELOAD_TICKS, reloadTicks);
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
        var tag = player.getPersistentData();
        long now = sl.getGameTime();
        String cdTag = charged ? TAG_CHARGED_SHOT_CD : TAG_NORMAL_SHOT_CD;
        if (now < tag.getLong(cdTag)) {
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
        if (charged && !IronsSpellbooksCompat.consumeMana(player, (float) wc.revolverChargedManaCost)) {
            player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("Недостатньо мани для зарядженого пострілу (" + (int) wc.revolverChargedManaCost + ")!")
                    .withStyle(net.minecraft.ChatFormatting.RED),
                true
            );
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.45f, 1.4f);
            return;
        }

        tag.putLong(cdTag, now + (charged ? wc.revolverChargedCooldownTicks : wc.revolverNormalCooldownTicks));
        setAmmo(player, ammo - cost);
        tag.putInt(TAG_RELOAD_TICKS, 0);

        Vec3 look = Vec3.directionFromRotation(pitch, yaw).normalize();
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
                e -> e != player && e.isAlive() && e.isPickable());
            for (LivingEntity target : targets) {
                AABB inflated = target.getBoundingBox().inflate(0.65);
                if (inflated.clip(eye, endPos).isPresent() || inflated.contains(eye)) {
                    target.invulnerableTime = 0;
                    target.hurt(player.damageSources().indirectMagic(player, player), (float) wc.revolverChargedDamage);
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        com.swampwanderer.SwampWandererMod.ROOT_STUN, wc.revolverChargedStunTicks, 0, false, true, true
                    ));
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
                e -> e instanceof LivingEntity && e.isAlive() && e.isPickable(),
                maxDist * maxDist
            );
            if (entHit != null && entHit.getEntity() instanceof LivingEntity target) {
                endPos = entHit.getLocation();
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), (float) wc.revolverNormalDamage);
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
        long cdUntil = player.getPersistentData().getLong(TAG_BACKSTAB_CD);
        if (now < cdUntil) {
            return;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(pitch, yaw).normalize();
        double maxRange = com.swampwanderer.item.WeaponBalanceConfig.get().backstabRange;

        List<LivingEntity> candidates = sl.getEntitiesOfClass(
            LivingEntity.class,
            player.getBoundingBox().inflate(maxRange),
            e -> e != player && e.isAlive() && e.isPickable() && player.hasLineOfSight(e)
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
        tag.putLong(TAG_BACKSTAB_CD, now + backstabCd);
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
        long rem = Math.max(0L, tag.getLong(TAG_BACKSTAB_CD) - player.level().getGameTime());
        PacketDistributor.sendToPlayer(
            player,
            new ProgressionNetwork.BackstabStatePayload((int) rem, BACKSTAB_COOLDOWN_TICKS, false)
        );
        if (!tag.hasUUID(TAG_BACKSTAB_TARGET_UUID) || !(player.level() instanceof ServerLevel sl)) {
            tag.remove(TAG_BACKSTAB_TARGET_UUID);
            player.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);
            return;
        }
        Entity ent = sl.getEntity(tag.getUUID(TAG_BACKSTAB_TARGET_UUID));
        player.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);

        if (!(ent instanceof LivingEntity target) || !target.isAlive()) {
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

        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
            patch.setModelYRot(faceYaw, true);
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

        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
            // Left-to-right horizontal katana slash (no left arm motion)
            if (EpicFightCompat.LICH_KATANA_AUTO2 != null) {
                patch.playAnimationSynchronized(EpicFightCompat.LICH_KATANA_AUTO2, 0.0f);
            }
        }

        if (!(ent instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        // If target dodged away (> 4.5 blocks) during the 0.5s reaction window, slash whiffs
        if (player.distanceToSqr(target) > 4.5 * 4.5) {
            return;
        }

        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), (float) com.swampwanderer.item.WeaponBalanceConfig.get().backstabDamage);
        ProgressionNetwork.sendCritFeedback(player, true, 2.0f);
        sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.3, 0.3, 0.3, 0.15);
        sl.playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.95f);
    }
}
