/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.core.particles.BlockParticleOption
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.core.particles.ParticleTypes
 *  net.minecraft.resources.ResourceLocation
 *  net.minecraft.server.level.ServerLevel
 *  net.minecraft.world.effect.MobEffect
 *  net.minecraft.world.effect.MobEffectCategory
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation
 *  net.minecraft.world.entity.ai.attributes.Attributes
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.level.block.Blocks
 *  net.minecraft.world.phys.Vec3
 */
package com.swampwanderer.effect;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class RootStunEffect
extends MobEffect {
    private static final ResourceLocation ROOT_STUN_SPEED_ID = ResourceLocation.fromNamespaceAndPath((String)"swampwanderer", (String)"root_stun_speed");
    private static final BlockParticleOption ROOT_BLOCK_PARTICLE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState());

    public RootStunEffect() {
        super(MobEffectCategory.HARMFUL, 2373148);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, ROOT_STUN_SPEED_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        Vec3 dm = entity.getDeltaMovement();
        if (Math.abs(dm.x) > 1.0E-4 || Math.abs(dm.z) > 1.0E-4 || dm.y > 1.0E-4) {
            entity.setDeltaMovement(0.0, dm.y <= 0.0 ? dm.y : 0.0, 0.0);
            entity.hurtMarked = true;
        }
        Level level = entity.level();
        if (level instanceof ServerLevel sl && entity.tickCount % 4 == 0) {
            for (int i = 0; i < 4; ++i) {
                double ang = (double)entity.tickCount * 0.45 + Math.PI * 2 * (double)i / 4.0;
                double r = 0.55;
                double px = entity.getX() + Math.cos(ang) * r;
                double pz = entity.getZ() + Math.sin(ang) * r;
                double py = entity.getY() + 0.2 + (double)((entity.tickCount + i * 3) % 14) * 0.1;
                sl.sendParticles((ParticleOptions)(i % 2 == 0 ? ParticleTypes.SPORE_BLOSSOM_AIR : ROOT_BLOCK_PARTICLE), px, py, pz, 1, 0.05, 0.02, 0.05, 0.01);
            }
        }
        return true;
    }
}

