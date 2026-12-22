package com.swampwanderer.effect;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Custom Electroshock status effect applied after hitting a target with 3 Lightning Slash blades
 * from Chimera Rider's Yamato (1.5s = 30 ticks).
 */
public class ElectroshockEffect extends MobEffect {
    private static final ResourceLocation MOVE_SLOW_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "electroshock_slow");
    private static final ResourceLocation ATK_SLOW_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "electroshock_atk_slow");

    public ElectroshockEffect() {
        super(MobEffectCategory.HARMFUL, 0x3EC8FF);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, MOVE_SLOW_ID, -0.80, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.ATTACK_SPEED, ATK_SLOW_ID, -0.55, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        // Brief electric lock dampens horizontal movement while still allowing gravity
        Vec3 vel = entity.getDeltaMovement();
        if (Math.abs(vel.x) > 0.02 || Math.abs(vel.z) > 0.02) {
            entity.setDeltaMovement(vel.x * 0.25, vel.y, vel.z * 0.25);
        }
        if (entity.level() instanceof ServerLevel sl && entity.tickCount % 4 == 0) {
            double cx = entity.getX();
            double cy = entity.getY() + entity.getBbHeight() * 0.5;
            double cz = entity.getZ();
            com.swampwanderer.compat.IronsSpellbooksCompat.spawnSparkParticle(sl, cx, cy, cz, 0.18f, 0.65f, 1.0f);
            if (entity.tickCount % 8 == 0) {
                sl.playSound(
                    null,
                    cx, entity.getY(), cz,
                    SoundEvents.TRIDENT_THUNDER.value(),
                    SoundSource.PLAYERS,
                    0.18f,
                    2.0f
                );
            }
        }
        return true;
    }
}
