package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * Custom fullbright Witcher-style Quen particles (zero vanilla textures/particles):
 * - QUEN_SPARK: golden-amber orbiting energy sparks
 * - QUEN_ARC: crackling jagged micro-lightning arcs along the body
 * - QUEN_SHARD: rotating runic golden shards bursting outward on hit absorption
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MageQuenParticles {
    private static final int FULL_BRIGHT = 15728880;

    private MageQuenParticles() {}

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SwampWandererMod.QUEN_SPARK.get(), QuenSparkParticle.Provider::new);
        event.registerSpriteSet(SwampWandererMod.QUEN_ARC.get(), QuenArcParticle.Provider::new);
        event.registerSpriteSet(SwampWandererMod.QUEN_SHARD.get(), QuenShardParticle.Provider::new);
    }

    private static final class QuenSparkParticle extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final float spinSpeed;

        private QuenSparkParticle(
            ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites
        ) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.045f + level.random.nextFloat() * 0.030f;
            this.lifetime = 9 + level.random.nextInt(6);
            this.gravity = -0.015f;
            this.hasPhysics = false;
            this.roll = level.random.nextFloat() * (float) (Math.PI * 2.0);
            this.oRoll = this.roll;
            this.spinSpeed = (level.random.nextBoolean() ? 1.0f : -1.0f) * (0.14f + level.random.nextFloat() * 0.14f);
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            this.oRoll = this.roll;
            this.roll += this.spinSpeed;
            super.tick();
            this.xd *= 0.94;
            this.zd *= 0.94;
            this.setSpriteFromAge(this.sprites);
            float frac = (float) this.age / (float) this.lifetime;
            this.alpha = frac < 0.2f ? frac / 0.2f : Math.max(0.0f, 1.0f - (frac - 0.2f) / 0.8f);
        }

        @Override
        public int getLightColor(float partialTick) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        public static final class Provider implements ParticleProvider<SimpleParticleType> {
            private final SpriteSet sprites;

            public Provider(SpriteSet sprites) {
                this.sprites = sprites;
            }

            @Override
            public Particle createParticle(
                SimpleParticleType type, ClientLevel level,
                double x, double y, double z, double vx, double vy, double vz
            ) {
                return new QuenSparkParticle(level, x, y, z, vx, vy, vz, this.sprites);
            }
        }
    }

    private static final class QuenArcParticle extends TextureSheetParticle {
        private final SpriteSet sprites;

        private QuenArcParticle(
            ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites
        ) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.095f + level.random.nextFloat() * 0.055f;
            this.lifetime = 4 + level.random.nextInt(4);
            this.gravity = 0.0f;
            this.hasPhysics = false;
            this.roll = level.random.nextFloat() * (float) (Math.PI * 2.0);
            this.oRoll = this.roll;
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            this.oRoll = this.roll;
            super.tick();
            this.setSpriteFromAge(this.sprites);
            float frac = (float) this.age / (float) this.lifetime;
            this.alpha = Math.max(0.0f, (1.0f - frac) * 0.95f);
        }

        @Override
        public int getLightColor(float partialTick) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        public static final class Provider implements ParticleProvider<SimpleParticleType> {
            private final SpriteSet sprites;

            public Provider(SpriteSet sprites) {
                this.sprites = sprites;
            }

            @Override
            public Particle createParticle(
                SimpleParticleType type, ClientLevel level,
                double x, double y, double z, double vx, double vy, double vz
            ) {
                return new QuenArcParticle(level, x, y, z, vx, vy, vz, this.sprites);
            }
        }
    }

    private static final class QuenShardParticle extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final float spinSpeed;

        private QuenShardParticle(
            ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites
        ) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.095f + level.random.nextFloat() * 0.055f;
            this.lifetime = 12 + level.random.nextInt(7);
            this.gravity = 0.08f;
            this.hasPhysics = false;
            this.roll = level.random.nextFloat() * (float) (Math.PI * 2.0);
            this.oRoll = this.roll;
            this.spinSpeed = (level.random.nextBoolean() ? 1.0f : -1.0f) * (0.22f + level.random.nextFloat() * 0.22f);
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            this.oRoll = this.roll;
            this.roll += this.spinSpeed;
            super.tick();
            this.xd *= 0.91;
            this.zd *= 0.91;
            this.setSpriteFromAge(this.sprites);
            float frac = (float) this.age / (float) this.lifetime;
            this.alpha = Math.max(0.0f, 1.0f - frac * frac);
            this.quadSize *= 0.985f;
        }

        @Override
        public int getLightColor(float partialTick) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        public static final class Provider implements ParticleProvider<SimpleParticleType> {
            private final SpriteSet sprites;

            public Provider(SpriteSet sprites) {
                this.sprites = sprites;
            }

            @Override
            public Particle createParticle(
                SimpleParticleType type, ClientLevel level,
                double x, double y, double z, double vx, double vy, double vz
            ) {
                return new QuenShardParticle(level, x, y, z, vx, vy, vz, this.sprites);
            }
        }
    }
}
