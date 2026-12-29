/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.core.particles.DustParticleOptions
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.core.particles.ParticleTypes
 *  net.minecraft.network.syncher.SynchedEntityData$Builder
 *  net.minecraft.server.level.ServerLevel
 *  net.minecraft.world.effect.MobEffectInstance
 *  net.minecraft.world.effect.MobEffects
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EntityType
 *  net.minecraft.world.entity.LivingEntity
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
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class RootLashProjectileEntity
extends ThrowableProjectile {
    private static final DustParticleOptions ROOT_DUST = new DustParticleOptions(new Vector3f(0.14f, 0.21f, 0.11f), 1.1f);
    private float damage = 12.0f;
    private LivingEntity homingTarget = null;
    private boolean homingLocked = false;

    public void setHomingTarget(LivingEntity target) {
        this.homingTarget = target;
    }

    public RootLashProjectileEntity(EntityType<? extends RootLashProjectileEntity> type, Level level) {
        super(type, level);
    }

    public RootLashProjectileEntity(Level level, LivingEntity owner, float damage) {
        super((EntityType)SwampWandererMod.ROOT_LASH.get(), owner, level);
        this.setNoGravity(true);
        this.damage = damage;
    }

    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public void tick() {
        Vec3 preVel = this.getDeltaMovement();
        double speed = preVel.length();
        if (!this.level().isClientSide && !this.homingLocked) {
            Vec3 steered = ForgottenSwampWandererEntity.steerSoftHoming(preVel, this.position(), this.homingTarget, this.tickCount, 18, 0.06981316953897476);
            if (steered == null) {
                this.homingLocked = true;
            } else {
                preVel = steered;
                this.setDeltaMovement(steered);
                this.hurtMarked = true;
            }
        }
        super.tick();
        if (this.isNoGravity() && speed > 1.0E-4 && this.getDeltaMovement().lengthSqr() > 1.0E-6) {
            this.setDeltaMovement(this.getDeltaMovement().normalize().scale(speed));
        }
        if (this.level().isClientSide) {
            this.level().addParticle((ParticleOptions)ROOT_DUST, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle((ParticleOptions)ParticleTypes.COMPOSTER, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
        }
        if (!this.level().isClientSide && this.tickCount > 50) {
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
            if (target instanceof net.minecraft.world.entity.player.Player p
                    && (p.isCreative() || p.isSpectator() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID()))) {
                this.discard();
                return;
            }
            target.hurt(this.damageSources().mobProjectile((Entity)this, (entity2 = this.getOwner()) instanceof LivingEntity ? (l = (LivingEntity)entity2) : null), this.damage);
            target.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, 25, 0));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 6));
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 25, 4));
            Vec3 dm = target.getDeltaMovement();
            target.setDeltaMovement(0.0, Math.min(dm.y, 0.0), 0.0);
            target.hurtMarked = true;
            Level level = this.level();
            if (level instanceof ServerLevel) {
                ServerLevel sl = (ServerLevel)level;
                for (int i = 0; i < 16; ++i) {
                    double ang = Math.PI * 2 * (double)i / 16.0;
                    sl.sendParticles((ParticleOptions)ROOT_DUST, target.getX() + Math.cos(ang) * 0.5, target.getY() + 0.25, target.getZ() + Math.sin(ang) * 0.5, 1, 0.0, 0.05, 0.0, 0.01);
                    sl.sendParticles((ParticleOptions)ParticleTypes.COMPOSTER, target.getX() + Math.cos(ang) * 0.45, target.getY() + 0.4, target.getZ() + Math.sin(ang) * 0.45, 1, 0.0, 0.02, 0.0, 0.01);
                }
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

