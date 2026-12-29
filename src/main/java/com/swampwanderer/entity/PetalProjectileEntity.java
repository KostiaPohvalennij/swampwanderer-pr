/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.core.particles.DustParticleOptions
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.network.syncher.SynchedEntityData$Builder
 *  net.minecraft.world.effect.MobEffectInstance
 *  net.minecraft.world.effect.MobEffects
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EntityType
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.player.Player
 *  net.minecraft.world.entity.projectile.ThrowableProjectile
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.phys.EntityHitResult
 *  net.minecraft.world.phys.HitResult
 *  net.minecraft.world.phys.HitResult$Type
 *  net.minecraft.world.phys.Vec3
 *  org.joml.Vector3f
 */
package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import java.util.Comparator;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class PetalProjectileEntity
extends ThrowableProjectile {
    private static final DustParticleOptions PETAL_DUST = new DustParticleOptions(new Vector3f(0.56f, 0.26f, 0.35f), 0.9f);
    private static final String TAG_LAST_P1_PETAL_HIT = "swampwanderer_last_p1_petal_hit";
    private float damage = 17.0f;
    private boolean phase2Slow = false;
    private int maxLifeTicks = 25;
    private boolean homingLocked = false;
    private int poisonTicksOverride = -1;
    private int poisonAmpOverride = -1;

    public void setPoisonOverride(int ticks, int amp) {
        this.poisonTicksOverride = ticks;
        this.poisonAmpOverride = amp;
    }

    public PetalProjectileEntity(EntityType<? extends PetalProjectileEntity> type, Level level) {
        super(type, level);
    }

    public PetalProjectileEntity(Level level, LivingEntity owner, float damage, boolean phase2Slow, int maxLifeTicks) {
        super((EntityType)SwampWandererMod.PETAL_PROJECTILE.get(), owner, level);
        this.setNoGravity(true);
        this.damage = damage;
        this.phase2Slow = phase2Slow;
        this.maxLifeTicks = maxLifeTicks;
    }

    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public void tick() {
        Vec3 preVel = this.getDeltaMovement();
        double speed = preVel.length();
        if (!this.level().isClientSide && !this.homingLocked) {
            if (this.tickCount > 14 || speed < 1.0E-4) {
                this.homingLocked = true;
            } else if ((this.tickCount + this.getId()) % 3 == 0) {
                Vec3 heading = preVel.scale(1.0 / speed);
                Player nearest = null;
                double bestD2 = 256.0;
                for (Player p : this.level().getEntitiesOfClass(
                        Player.class,
                        this.getBoundingBox().inflate(16.0),
                        p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
                            && !com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID()))) {
                    double d2 = this.distanceToSqr(p);
                    if (d2 > bestD2) {
                        continue;
                    }
                    Vec3 toP = p.getBoundingBox().getCenter().subtract(this.position());
                    double lenSq = toP.lengthSqr();
                    if (lenSq > 1.0E-4 && heading.dot(toP.scale(1.0 / Math.sqrt(lenSq))) >= 0.76604444) {
                        bestD2 = d2;
                        nearest = p;
                    }
                }
                if (nearest != null) {
                    Vec3 desired = nearest.getBoundingBox().getCenter().subtract(this.position()).normalize();
                    Vec3 newDir = ForgottenSwampWandererEntity.clampTurnDirection(heading, desired, 0.049, 0.76604444);
                    if (newDir != null) {
                        this.setDeltaMovement(newDir.scale(speed));
                        this.hurtMarked = true;
                    }
                }
            }
        }
        super.tick();
        if (this.isNoGravity() && speed > 1.0E-4 && this.getDeltaMovement().lengthSqr() > 1.0E-6) {
            this.setDeltaMovement(this.getDeltaMovement().normalize().scale(speed));
        }
        if (this.level().isClientSide) {
            this.level().addParticle((ParticleOptions)PETAL_DUST, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
        }
        if (!this.level().isClientSide && this.tickCount > this.maxLifeTicks) {
            this.discard();
        }
    }

    protected void onHitEntity(EntityHitResult result) {
        Entity entity;
        if (result.getEntity() == this.getOwner() || result.getEntity() instanceof ForgottenSwampWandererEntity) {
            return;
        }
        super.onHitEntity(result);
        if (!this.level().isClientSide && (entity = result.getEntity()) instanceof LivingEntity) {
            LivingEntity l;
            Entity entity2;
            LivingEntity target = (LivingEntity)entity;
            if (target instanceof Player p && (p.isCreative() || p.isSpectator() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID()))) {
                this.discard();
                return;
            }
            if (!this.phase2Slow) {
                long lastHit;
                long now = target.level().getGameTime();
                if (now - (lastHit = target.getPersistentData().getLong(TAG_LAST_P1_PETAL_HIT)) < 5L) {
                    this.discard();
                    return;
                }
                target.getPersistentData().putLong(TAG_LAST_P1_PETAL_HIT, now);
            }
            target.hurt(this.damageSources().mobProjectile((Entity)this, (entity2 = this.getOwner()) instanceof LivingEntity ? (l = (LivingEntity)entity2) : null), this.damage);
            if (this.poisonTicksOverride > 0) {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, this.poisonTicksOverride, this.poisonAmpOverride));
            } else if (this.phase2Slow) {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            }
            this.discard();
        }
    }

    protected void onHit(HitResult result) {
        EntityHitResult ehr;
        if (result instanceof EntityHitResult && ((ehr = (EntityHitResult)result).getEntity() == this.getOwner() || ehr.getEntity() instanceof ForgottenSwampWandererEntity)) {
            return;
        }
        super.onHit(result);
        if (!this.level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
            this.discard();
        }
    }
}

