package com.swampwanderer.entity.boss;

import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BossTwinComboHandler {
    private final ForgottenSwampWandererEntity boss;
    private final BossSkillScheduler scheduler;

    public int bossComboStacks = 0;
    public int bossComboDecayTicks = 0;

    public BossTwinComboHandler(ForgottenSwampWandererEntity boss, BossSkillScheduler scheduler) {
        this.boss = boss;
        this.scheduler = scheduler;
    }

    public void tickComboDecay() {
        if (this.bossComboDecayTicks > 0) {
            --this.bossComboDecayTicks;
            if (this.bossComboDecayTicks == 0) {
                this.bossComboStacks = 0;
            }
        }
    }

    public float applyPhase2DaggerHit(LivingEntity target, float baseDamage) {
        float multiplier = 1.0f + 0.1f * (float) this.bossComboStacks;
        this.bossComboStacks = Math.min(5, this.bossComboStacks + 1);
        this.bossComboDecayTicks = 40;
        target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
        if (this.boss.level() instanceof ServerLevel sl) {
            int count = 4 + this.bossComboStacks * 3;
            for (int i = 0; i < count; ++i) {
                double ox = (sl.random.nextDouble() - 0.5) * 1.1;
                double oy = sl.random.nextDouble() * (double) target.getBbHeight() * 0.8 + 0.2;
                double oz = (sl.random.nextDouble() - 0.5) * 1.1;
                sl.sendParticles(
                    i % 2 == 0 ? ForgottenSwampWandererEntity.CRIMSON_GLINT : ForgottenSwampWandererEntity.AMBER_GLINT,
                    target.getX() + ox, target.getY() + oy, target.getZ() + oz,
                    1, 0.0, 0.04, 0.0, 0.02
                );
            }
        }
        return baseDamage * multiplier;
    }

    public void handleTick(BossSkill skill, LivingEntity target) {
        int remaining = this.boss.getActiveAbilityTicks();
        int elapsed = skill.durationTicks - remaining;

        if (target != null && remaining > 3) {
            this.boss.faceTargetDirectly(target);
        }
        if (skill == BossSkill.TWIN_COMBO_3 && remaining >= 2) {
            Vec3 forward = BossCombatUtils.getHorizontalForward(this.boss, target);
            this.boss.setDeltaMovement(forward.x * 0.28, this.boss.getDeltaMovement().y, forward.z * 0.28);
            this.boss.hurtMarked = true;
        }

        int afterTick = this.boss.decrementActiveAbilityTicks();
        int nowElapsed = elapsed + 1;

        switch (skill) {
            case TWIN_COMBO_1 -> {
                if (nowElapsed == skill.impactElapsedTicks) {
                    Vec3 forward = BossCombatUtils.getHorizontalForward(this.boss, target);
                    this.boss.setDeltaMovement(forward.x * 0.38, this.boss.getDeltaMovement().y, forward.z * 0.38);
                    this.boss.hurtMarked = true;
                    this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, 0.95f);
                    this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 1.1f, 0.95f);
                    if (this.boss.level() instanceof ServerLevel sl) {
                        Vec3 p = this.boss.position().add(forward.scale(1.8));
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, this.boss.getY() + 1.3, p.z, 2, 0.5, 0.15, 0.5, 0.0);
                        sl.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, this.boss.getY() + 1.3, p.z, 10, 0.7, 0.2, 0.7, 0.08);
                    }
                    this.hitFrontalArc(forward, 4.0, 0.5, 16.0f, true, 0, 0, 0.0);
                }
                if (afterTick == 0) {
                    this.chainOrEndTwinCombo(target, BossSkill.TWIN_COMBO_2, 5.0);
                }
            }
            case TWIN_COMBO_2 -> {
                if (nowElapsed == skill.impactElapsedTicks) {
                    Vec3 forward = BossCombatUtils.getHorizontalForward(this.boss, target);
                    this.boss.setDeltaMovement(forward.x * 0.38, this.boss.getDeltaMovement().y, forward.z * 0.38);
                    this.boss.hurtMarked = true;
                    this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, 1.05f);
                    this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 1.1f, 1.05f);
                    if (this.boss.level() instanceof ServerLevel sl) {
                        Vec3 p = this.boss.position().add(forward.scale(1.8));
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, this.boss.getY() + 1.5, p.z, 2, 0.4, 0.4, 0.4, 0.0);
                        sl.sendParticles(ForgottenSwampWandererEntity.SAKURA_PETAL, p.x, this.boss.getY() + 1.4, p.z, 10, 0.5, 0.5, 0.5, 0.06);
                        sl.sendParticles(ForgottenSwampWandererEntity.BOG_SPORE, p.x, this.boss.getY() + 1.4, p.z, 6, 0.4, 0.4, 0.4, 0.05);
                    }
                    this.hitFrontalArc(forward, 4.0, 0.5, 17.6f, true, 40, 0, 0.0);
                }
                if (afterTick == 0) {
                    this.chainOrEndTwinCombo(target, BossSkill.TWIN_COMBO_3, 5.5);
                }
            }
            case TWIN_COMBO_3 -> {
                if (nowElapsed == 4 || nowElapsed == 8) {
                    this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 1.15f);
                    this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 1.2f, 1.15f);
                    if (this.boss.level() instanceof ServerLevel sl) {
                        for (int i = 0; i < 16; ++i) {
                            double angle = Math.PI * 2 * (double) i / 16.0;
                            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.boss.getX() + Math.cos(angle) * 2.5, this.boss.getY() + 1.3, this.boss.getZ() + Math.sin(angle) * 2.5, 1, 0.0, 0.0, 0.0, 0.0);
                            sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.boss.getX() + Math.cos(angle) * 2.8, this.boss.getY() + 1.3, this.boss.getZ() + Math.sin(angle) * 2.8, 2, 0.2, 0.2, 0.2, 0.06);
                        }
                    }
                    AABB box = this.boss.getBoundingBox().inflate(3.8, 1.2, 3.8);
                    for (LivingEntity hit : this.boss.level().getEntitiesOfClass(LivingEntity.class, box)) {
                        if (hit == this.boss
                            || hit instanceof ForgottenSwampWandererEntity
                            || (hit instanceof net.minecraft.world.entity.player.Player p
                                && (p.isCreative() || p.isSpectator() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID())))
                            || !(this.boss.distanceToSqr(hit) <= 14.44)) {
                            continue;
                        }
                        float dmg = nowElapsed == 4
                            ? this.applyPhase2DaggerHit(hit, 12.0f)
                            : 12.0f * (1.0f + 0.1f * (float) Math.max(0, this.bossComboStacks - 1));
                        hit.hurt(this.boss.damageSources().mobAttack(this.boss), dmg);
                    }
                }
                if (afterTick == 0) {
                    if (target != null && target.isAlive() && this.boss.distanceToSqr(target) <= 30.25) {
                        this.boss.startSkill(BossSkill.TWIN_COMBO_4);
                    } else {
                        this.boss.clearCurrentSkill();
                        this.scheduler.dualSlashCd = 20;
                    }
                }
            }
            case TWIN_COMBO_4 -> {
                if (nowElapsed == skill.impactElapsedTicks) {
                    Vec3 forward = BossCombatUtils.getHorizontalForward(this.boss, target);
                    this.boss.setDeltaMovement(forward.x * 0.42, 0.16, forward.z * 0.42);
                    this.boss.hurtMarked = true;
                    this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 1.3f);
                    this.boss.playSound(SoundEvents.TRIDENT_THROW.value(), 1.3f, 1.3f);
                    if (this.boss.level() instanceof ServerLevel sl) {
                        Vec3 p = this.boss.position().add(forward.scale(2.0));
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, this.boss.getY() + 1.2, p.z, 3, 0.5, 0.3, 0.5, 0.0);
                        sl.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, this.boss.getY() + 1.2, p.z, 18, 0.8, 0.4, 0.8, 0.1);
                    }
                    this.bossComboStacks = Math.max(this.bossComboStacks, 3);
                    this.hitFrontalArc(forward, 4.2, 0.5, 25.0f, true, 60, 1, 1.1);
                }
                if (afterTick == 0) {
                    this.boss.clearCurrentSkill();
                    this.boss.abilityTargetOverride = null;
                    this.scheduler.dualSlashCd = 20;
                }
            }
            default -> {
            }
        }
    }

    public void hitFrontalArc(Vec3 forward, double range, double minDot, float damage, boolean applyDaggerStacks, int poisonTicks, int poisonAmp, double knockback) {
        AABB box = this.boss.getBoundingBox().inflate(range, 1.2, range);
        for (LivingEntity hit : this.boss.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this.boss
                || hit instanceof ForgottenSwampWandererEntity
                || (hit instanceof net.minecraft.world.entity.player.Player p
                    && (p.isCreative() || p.isSpectator() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID())))) {
                continue;
            }
            Vec3 toTarget = new Vec3(hit.getX() - this.boss.getX(), 0.0, hit.getZ() - this.boss.getZ());
            double dist = toTarget.length();
            if (dist > range || (dist >= 0.5 && forward.dot(toTarget.scale(1.0 / dist)) < minDot)) {
                continue;
            }
            float finalDmg = applyDaggerStacks ? this.applyPhase2DaggerHit(hit, damage) : damage;
            hit.hurt(this.boss.damageSources().mobAttack(this.boss), finalDmg);
            if (poisonTicks > 0) {
                hit.addEffect(new MobEffectInstance(MobEffects.POISON, poisonTicks, poisonAmp));
            }
            if (knockback > 0.0) {
                BossCombatUtils.applyClampedKnockback(hit, this.boss.getX(), this.boss.getZ(), knockback);
            }
        }
    }

    private void chainOrEndTwinCombo(LivingEntity target, BossSkill nextSkill, double maxRange) {
        if (target != null && target.isAlive()) {
            double distSqr = this.boss.distanceToSqr(target);
            if (distSqr > 25.0
                && this.scheduler.skillCooldownTicks <= 0
                && this.scheduler.animationLockTicks <= 0
                && this.scheduler.isReady(BossSkill.IMPALE_RAM)) {
                this.boss.startSkill(BossSkill.IMPALE_RAM);
                return;
            }
            if (distSqr <= maxRange * maxRange) {
                this.boss.startSkill(nextSkill);
                return;
            }
        }
        this.boss.clearCurrentSkill();
        this.boss.abilityTargetOverride = null;
        this.scheduler.dualSlashCd = 20;
    }
}
