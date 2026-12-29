/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.core.particles.DustParticleOptions
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.core.particles.ParticleTypes
 *  net.minecraft.server.level.ServerLevel
 *  net.minecraft.sounds.SoundEvent
 *  net.minecraft.sounds.SoundEvents
 *  net.minecraft.world.damagesource.DamageSource
 *  net.minecraft.world.effect.MobEffectInstance
 *  net.minecraft.world.effect.MobEffects
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EntityType
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.PathfinderMob
 *  net.minecraft.world.entity.ai.attributes.AttributeSupplier$Builder
 *  net.minecraft.world.entity.ai.attributes.Attributes
 *  net.minecraft.world.entity.player.Player
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.phys.AABB
 *  org.joml.Vector3f
 */
package com.swampwanderer.entity;

import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class ExplosiveBudEntity
extends PathfinderMob
implements GeoEntity {
    private static final DustParticleOptions PETAL_ROSE = new DustParticleOptions(new Vector3f(0.65f, 0.22f, 0.35f), 1.4f);
    private static final DustParticleOptions PETAL_GLOW = new DustParticleOptions(new Vector3f(0.95f, 0.45f, 0.25f), 1.5f);
    private static final RawAnimation ANIM_BUD_SPAWN = RawAnimation.begin().thenPlay("bud_spawn");
    private static final RawAnimation ANIM_BUD_EXPLODE = RawAnimation.begin().thenPlayAndHold("bud_explode");
    private static final RawAnimation ANIM_BUD_BLOOM = RawAnimation.begin().thenPlayAndHold("bud_bloom_charge");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ExplosiveBudEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setGlowingTag(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    public boolean isPushable() {
        return false;
    }

    public void tick() {
        int beepInterval;
        super.tick();
        if (this.level().isClientSide || !this.isAlive()) {
            return;
        }
        ServerLevel sl = (ServerLevel)this.level();
        int t = this.tickCount;
        float progress = (float)t / 100.0f;
        int particleCount = 3 + (int)(progress * 10.0f);
        sl.sendParticles((ParticleOptions)(t % 2 == 0 ? PETAL_ROSE : PETAL_GLOW), this.getX(), this.getY() + 0.6 + (double)progress * 0.4, this.getZ(), particleCount, 0.35 + (double)progress * 0.5, 0.35 + (double)progress * 0.4, 0.35 + (double)progress * 0.5, 0.02);
        beepInterval = t < 50 ? 20 : (t < 80 ? 10 : 5);
        if (t % beepInterval == 0) {
            this.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.8f + progress * 1.1f);
        }
        if (t >= 100) {
            this.detonate(sl);
        }
    }

    private void detonate(ServerLevel sl) {
        this.playSound((SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 0.7f);
        sl.sendParticles((ParticleOptions)ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0, this.getZ(), 2, 0.5, 0.5, 0.5, 0.0);
        sl.sendParticles((ParticleOptions)PETAL_GLOW, this.getX(), this.getY() + 1.0, this.getZ(), 60, 4.0, 2.0, 4.0, 0.15);
        AABB box = this.getBoundingBox().inflate(50.0, 20.0, 50.0);
        List<Player> players = this.level().getEntitiesOfClass(
            Player.class, box,
            p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
                && !com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID())
                && p.distanceToSqr((Entity)this) <= 2500.0
        );
        for (Player p2 : players) {
            p2.hurt(this.damageSources().magic(), 25.0f);
            p2.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
            ForgottenSwampWandererEntity.applyClampedKnockback((LivingEntity)p2, this.getX(), this.getZ(), 1.4);
        }
        this.discard();
    }

    public void die(DamageSource cause) {
        super.die(cause);
        Level level = this.level();
        if (level instanceof ServerLevel) {
            ServerLevel sl = (ServerLevel)level;
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1.3f);
            sl.sendParticles((ParticleOptions)PETAL_ROSE, this.getX(), this.getY() + 0.8, this.getZ(), 30, 0.8, 0.6, 0.8, 0.08);
        }
        this.discard();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "bud_controller", 2, state -> {
            int t = this.tickCount;
            if (t < 12) {
                state.setControllerSpeed(1.0f);
                return state.setAndContinue(ANIM_BUD_SPAWN);
            }
            if (t >= 87) {
                state.setControllerSpeed(1.0f);
                return state.setAndContinue(ANIM_BUD_EXPLODE);
            }
            state.setControllerSpeed(0.38f);
            return state.setAndContinue(ANIM_BUD_BLOOM);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}

