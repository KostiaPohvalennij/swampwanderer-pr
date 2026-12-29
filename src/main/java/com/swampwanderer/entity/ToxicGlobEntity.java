/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.core.particles.ParticleTypes
 *  net.minecraft.network.syncher.SynchedEntityData$Builder
 *  net.minecraft.world.effect.MobEffectInstance
 *  net.minecraft.world.effect.MobEffects
 *  net.minecraft.world.entity.AreaEffectCloud
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EntityType
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.projectile.ThrowableProjectile
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.phys.EntityHitResult
 *  net.minecraft.world.phys.HitResult
 *  net.minecraft.world.phys.Vec3
 */
package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ToxicGlobEntity
extends ThrowableProjectile {
    private LivingEntity homingTarget = null;
    private boolean homingLocked = false;
    private float impactDamage = 15.0f;
    private int poisonTicks = 100;
    private int poisonAmp = 1;

    public void setHomingTarget(LivingEntity target) {
        this.homingTarget = target;
    }

    public void setPokeStats(float damage, int poisonTicks, int poisonAmp) {
        this.impactDamage = damage;
        this.poisonTicks = poisonTicks;
        this.poisonAmp = poisonAmp;
    }

    public ToxicGlobEntity(EntityType<? extends ToxicGlobEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public ToxicGlobEntity(Level level, LivingEntity owner) {
        super((EntityType)SwampWandererMod.TOXIC_GLOB.get(), owner, level);
        this.setNoGravity(true);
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
                this.setDeltaMovement(steered);
                this.hurtMarked = true;
            }
        }
        super.tick();
        if (this.isNoGravity() && speed > 1.0E-4 && this.getDeltaMovement().lengthSqr() > 1.0E-6) {
            this.setDeltaMovement(this.getDeltaMovement().normalize().scale(speed));
        }
        if (!this.level().isClientSide && this.tickCount > 60) {
            this.discard();
        }
        if (this.level().isClientSide) {
            this.level().addParticle((ParticleOptions)ParticleTypes.ITEM_SLIME, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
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
                return;
            }
            target.hurt(this.damageSources().mobProjectile((Entity)this, (entity2 = this.getOwner()) instanceof LivingEntity ? (l = (LivingEntity)entity2) : null), this.impactDamage);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, this.poisonTicks, this.poisonAmp));
        }
    }

    protected void onHit(HitResult result) {
        EntityHitResult ehr;
        if (result instanceof EntityHitResult && ((ehr = (EntityHitResult)result).getEntity() == this.getOwner() || ehr.getEntity() instanceof ForgottenSwampWandererEntity)) {
            return;
        }
        super.onHit(result);
        if (!this.level().isClientSide) {
            AreaEffectCloud cloud = new AreaEffectCloud(this.level(), this.getX(), this.getY(), this.getZ());
            Entity entity = this.getOwner();
            if (entity instanceof LivingEntity) {
                LivingEntity owner = (LivingEntity)entity;
                cloud.setOwner(owner);
            }
            cloud.setRadius(3.5f);
            cloud.setDuration(100);
            cloud.setRadiusPerTick(-0.01f);
            cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
            cloud.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0));
            this.level().addFreshEntity((Entity)cloud);
            this.discard();
        }
    }
}

