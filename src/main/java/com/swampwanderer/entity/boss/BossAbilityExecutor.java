package com.swampwanderer.entity.boss;

import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import com.swampwanderer.entity.PetalProjectileEntity;
import com.swampwanderer.entity.RootLashProjectileEntity;
import com.swampwanderer.entity.ToxicGlobEntity;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

public class BossAbilityExecutor {
    private final ForgottenSwampWandererEntity boss;
    private final BossSkillScheduler scheduler;
    private final BossTwinComboHandler comboHandler;

    public BossAbilityExecutor(ForgottenSwampWandererEntity boss, BossSkillScheduler scheduler, BossTwinComboHandler comboHandler) {
        this.boss = boss;
        this.scheduler = scheduler;
        this.comboHandler = comboHandler;
    }

    public void handleActiveSkillTick(LivingEntity primaryTarget) {
        BossSkill skill = this.boss.getCurrentSkill();
        if (skill == null) {
            this.boss.clearCurrentSkill();
            return;
        }
        LivingEntity target = this.boss.abilityTargetOverride != null && this.boss.abilityTargetOverride.isAlive()
            ? this.boss.abilityTargetOverride
            : primaryTarget;

        if (skill == BossSkill.IMPALE_RAM) {
            this.tickImpaleRam(skill, target);
            return;
        }
        if (skill.isTwinCombo()) {
            this.comboHandler.handleTick(skill, target);
            return;
        }

        int remaining = this.boss.getActiveAbilityTicks();
        int elapsed = skill.durationTicks - remaining;

        if (target != null && elapsed < skill.impactElapsedTicks) {
            this.boss.faceTargetDirectly(target);
        }
        if (target != null && target.isAlive() && skill.isMobileCast() && this.boss.distanceToSqr(target) > 64.0) {
            this.boss.getNavigation().moveTo(target, 0.85);
        }
        if (!this.boss.abilityExecuted) {
            this.playTelegraphTick(skill, elapsed, target);
        }

        int afterTick = this.boss.decrementActiveAbilityTicks();
        int nowElapsed = elapsed + 1;

        if (!this.boss.abilityExecuted && nowElapsed >= skill.impactElapsedTicks) {
            this.boss.abilityExecuted = true;
            this.executeSkillImpact(skill, target);
        }
        if (afterTick == 0) {
            this.boss.clearCurrentSkill();
            this.boss.abilityTargetOverride = null;
            this.boss.sakuraPreviewTarget = null;
        }
    }

    private void tickImpaleRam(BossSkill skill, LivingEntity target) {
        int remaining = this.boss.getActiveAbilityTicks();
        int elapsed = skill.durationTicks - remaining;

        if (elapsed < 16) {
            // Wind-up crouch & aim (0.0s .. 0.80s)
            if (elapsed == 0) {
                this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 0.6f);
                this.boss.playSound(SoundEvents.WOOD_BREAK, 1.3f, 0.7f);
            }
            if (!this.boss.defensiveDash && elapsed < 11 && target != null) {
                this.boss.faceTargetDirectly(target);
                Vec3 delta = target.position().subtract(this.boss.position());
                Vec3 flat = new Vec3(delta.x, 0.0, delta.z);
                this.boss.ramDir = flat.lengthSqr() > 0.001 ? flat.normalize() : this.boss.getLookAngle();
            }
            if (this.boss.level() instanceof ServerLevel sl) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), this.boss.getX(), this.boss.getY() + 0.15, this.boss.getZ(), 4, 0.45, 0.1, 0.45, 0.06);
                sl.sendParticles(ForgottenSwampWandererEntity.CRIMSON_GLINT, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 3, 0.4, 0.2, 0.4, 0.02);
                sl.sendParticles(ForgottenSwampWandererEntity.AMBER_GLINT, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 3, 0.4, 0.2, 0.4, 0.02);
            }
        } else if (elapsed < 31) {
            // High-speed impale dash (0.80s .. 1.55s)
            if (elapsed < 18 && this.boss.impaledTarget == null && target != null && target.isAlive()) {
                Vec3 pred = target.position().add(target.getDeltaMovement().multiply(3.0, 0.0, 3.0));
                Vec3 flat = new Vec3(pred.x - this.boss.getX(), 0.0, pred.z - this.boss.getZ());
                if (flat.lengthSqr() > 0.01) {
                    Vec3 clamped = BossCombatUtils.clampTurnDirection(this.boss.ramDir, flat.normalize(), 0.05235987715423107, 0.70710678);
                    if (clamped != null) {
                        this.boss.ramDir = clamped;
                    }
                }
            }
            // Stop dash cleanly before phasing into solid arena walls or dragging the player into solid stone
            AABB wallProbe = this.boss.getBoundingBox()
                .move(this.boss.ramDir.x * 1.15, 0.25, this.boss.ramDir.z * 1.15)
                .deflate(0.15, 0.25, 0.15);
            if (!this.boss.level().noCollision(this.boss, wallProbe)) {
                this.boss.noPhysics = false;
                this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
                this.boss.hurtMarked = true;
                this.boss.impaledTarget = null;
            } else {
                this.boss.noPhysics = true;
                this.boss.setDeltaMovement(this.boss.ramDir.x * 1.15, 0.0, this.boss.ramDir.z * 1.15);
                this.boss.hurtMarked = true;
                if (this.boss.ramDir.horizontalDistanceSqr() > 1.0E-4) {
                    float ramYaw = (float) (Mth.atan2(this.boss.ramDir.z, this.boss.ramDir.x) * 57.29577951308232) - 90.0f;
                    this.boss.setYRot(ramYaw);
                    this.boss.yBodyRot = ramYaw;
                    this.boss.yHeadRot = ramYaw;
                }
                if (this.boss.impaledTarget == null) {
                    AABB box = this.boss.getBoundingBox().inflate(1.2, 0.5, 1.2);
                    for (LivingEntity hit : this.boss.level().getEntitiesOfClass(LivingEntity.class, box)) {
                        if (hit == this.boss || hit instanceof ForgottenSwampWandererEntity || !hit.isAlive() || hit.isSpectator()) {
                            continue;
                        }
                        if (hit instanceof net.minecraft.world.entity.player.Player p
                                && (p.isCreative() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID()))) {
                            continue;
                        }
                        this.boss.impaledTarget = hit;
                        float dmg = this.comboHandler.applyPhase2DaggerHit(hit, 25.0f);
                        hit.hurt(this.boss.damageSources().mobAttack(this.boss), dmg);
                        break;
                    }
                }
                if (this.boss.impaledTarget != null && this.boss.impaledTarget.isAlive()) {
                    Vec3 dragPos = this.boss.position().add(this.boss.ramDir.scale(1.4));
                    AABB targetProbe = this.boss.impaledTarget.getBoundingBox().move(
                        dragPos.x - this.boss.impaledTarget.getX(),
                        this.boss.getY() - this.boss.impaledTarget.getY() + 0.1,
                        dragPos.z - this.boss.impaledTarget.getZ()
                    );
                    if (this.boss.level().noCollision(this.boss.impaledTarget, targetProbe)) {
                        this.boss.impaledTarget.teleportTo(dragPos.x, this.boss.getY(), dragPos.z);
                        this.boss.impaledTarget.setDeltaMovement(this.boss.ramDir.x * 1.0, 0.0, this.boss.ramDir.z * 1.0);
                        this.boss.impaledTarget.hurtMarked = true;
                    } else {
                        this.boss.impaledTarget = null;
                    }
                }
            }
        } else {
            // Deceleration & release (1.55s .. 1.95s)
            this.boss.noPhysics = false;
            this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
            if (this.boss.impaledTarget != null) {
                if (this.boss.impaledTarget.isAlive()) {
                    this.boss.impaledTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 4));
                    BossCombatUtils.applyClampedKnockback(this.boss.impaledTarget, this.boss.getX(), this.boss.getZ(), 0.9);
                }
                this.boss.impaledTarget = null;
            }
        }

        int afterTick = this.boss.decrementActiveAbilityTicks();
        if (afterTick == 0) {
            this.boss.noPhysics = false;
            this.boss.setDeltaMovement(0.0, 0.0, 0.0);
            this.boss.impaledTarget = null;
            this.boss.abilityTargetOverride = null;
            this.boss.clearCurrentSkill();
            this.scheduler.dualSlashCd = 20;
        }
    }

    private void playTelegraphTick(BossSkill skill, int elapsed, LivingEntity target) {
        if (!(this.boss.level() instanceof ServerLevel sl)) {
            return;
        }
        boolean firstTick = elapsed == 0;
        switch (skill) {
            case AOE_SWEEP -> {
                if (firstTick) {
                    this.boss.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.4f, 0.55f);
                }
                double progress = Math.min(1.0, (double) elapsed / (double) skill.impactElapsedTicks);
                double radius = 6.0 - 4.8 * progress;
                for (int i = 0; i < 16; ++i) {
                    double angle = Math.PI * 2 * (double) i / 16.0 + (double) this.boss.tickCount * 0.12;
                    double px = this.boss.getX() + Math.cos(angle) * radius;
                    double pz = this.boss.getZ() + Math.sin(angle) * radius;
                    sl.sendParticles(ForgottenSwampWandererEntity.BOG_SPORE, px, this.boss.getY() + 0.2, pz, 1, -Math.cos(angle) * 0.15, 0.02, -Math.sin(angle) * 0.15, 0.04);
                    if (i % 2 == 0) {
                        sl.sendParticles(ParticleTypes.COMPOSTER, px, this.boss.getY() + 0.15, pz, 1, 0.0, 0.02, 0.0, 0.01);
                    }
                }
            }
            case PETAL_NOVA -> {
                if (firstTick) {
                    this.boss.playSound(SoundEvents.PHANTOM_FLAP, 1.4f, 1.4f);
                    this.boss.playSound(SoundEvents.CHERRY_LEAVES_BREAK, 1.4f, 1.1f);
                }
                for (int i = 0; i < 10; ++i) {
                    double angle = (double) this.boss.tickCount * 0.45 + Math.PI * 2 * (double) i / 10.0;
                    double radius = 1.6 + Math.sin((double) this.boss.tickCount * 0.3) * 0.25;
                    double py = this.boss.getY() + 1.0 + (double) (i % 3) * 0.45;
                    sl.sendParticles(i % 2 == 0 ? ParticleTypes.CHERRY_LEAVES : ForgottenSwampWandererEntity.SAKURA_PETAL, this.boss.getX() + Math.cos(angle) * radius, py, this.boss.getZ() + Math.sin(angle) * radius, 1, -Math.sin(angle) * 0.08, 0.03, Math.cos(angle) * 0.08, 0.02);
                }
            }
            case ROOT_LASH -> {
                if (firstTick) {
                    this.boss.playSound(SoundEvents.MANGROVE_ROOTS_PLACE, 1.5f, 0.7f);
                    this.boss.playSound(SoundEvents.WOOD_BREAK, 1.2f, 0.65f);
                }
                Vec3 look = this.boss.getLookAngle();
                Vec3 origin = new Vec3(this.boss.getX(), this.boss.getEyeY() - 0.35, this.boss.getZ()).add(look.scale(1.3));
                for (int i = 0; i < 6; ++i) {
                    double angle = (double) this.boss.tickCount * 0.5 + Math.PI * 2 * (double) i / 6.0;
                    sl.sendParticles(i % 2 == 0 ? ForgottenSwampWandererEntity.ROOT_BROWN : ParticleTypes.COMPOSTER, origin.x + Math.cos(angle) * 0.45, origin.y + Math.sin(angle) * 0.45, origin.z + Math.sin(angle) * 0.45, 1, 0.0, 0.01, 0.0, 0.01);
                }
            }
            case SAKURA_BLOOM -> {
                if (firstTick) {
                    this.boss.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 0.55f);
                }
                LivingEntity focus = this.boss.sakuraPreviewTarget != null && this.boss.sakuraPreviewTarget.isAlive()
                    ? this.boss.sakuraPreviewTarget
                    : target;
                if (focus == null) return;
                for (int i = 0; i < 10; ++i) {
                    double angle = (double) this.boss.tickCount * 0.35 + Math.PI * 2 * (double) i / 10.0;
                    double px = focus.getX() + Math.cos(angle) * 1.1;
                    double pz = focus.getZ() + Math.sin(angle) * 1.1;
                    double py = focus.getY() + (double) focus.getBbHeight() + 0.35;
                    sl.sendParticles(i % 2 == 0 ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.WITCH, px, py, pz, 1, 0.0, 0.02, 0.0, 0.01);
                    sl.sendParticles(ForgottenSwampWandererEntity.SAKURA_PETAL, px, focus.getY() + 0.9, pz, 1, 0.0, 0.02, 0.0, 0.01);
                }
            }
            default -> {
            }
        }
    }

    private void executeSkillImpact(BossSkill skill, LivingEntity target) {
        switch (skill) {
            case AOE_SWEEP -> {
                this.boss.playSound(SoundEvents.MUD_BREAK, 1.6f, 0.6f);
                this.boss.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
                if (this.boss.level() instanceof ServerLevel sl) {
                    for (int i = 0; i < 40; ++i) {
                        double angle = Math.PI * 2 * (double) i / 40.0;
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.boss.getX() + Math.cos(angle) * 3.8, this.boss.getY() + 1.1, this.boss.getZ() + Math.sin(angle) * 3.8, 1, 0.0, 0.0, 0.0, 0.0);
                        sl.sendParticles(ParticleTypes.COMPOSTER, this.boss.getX() + Math.cos(angle) * 5.8, this.boss.getY() + 0.5, this.boss.getZ() + Math.sin(angle) * 5.8, 2, 0.2, 0.2, 0.2, 0.02);
                        sl.sendParticles(ForgottenSwampWandererEntity.BOG_SPORE, this.boss.getX() + Math.cos(angle) * 2.5, this.boss.getY() + 0.7, this.boss.getZ() + Math.sin(angle) * 2.5, 2, Math.cos(angle) * 0.4, 0.15, Math.sin(angle) * 0.4, 0.08);
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), this.boss.getX() + Math.cos(angle) * 3.0, this.boss.getY() + 0.3, this.boss.getZ() + Math.sin(angle) * 3.0, 2, 0.25, 0.2, 0.25, 0.1);
                    }
                }
                AABB box = this.boss.getBoundingBox().inflate(5.3, 1.0, 5.3);
                for (LivingEntity hit : this.boss.level().getEntitiesOfClass(LivingEntity.class, box)) {
                    double dist;
                    if (hit == this.boss || hit instanceof ForgottenSwampWandererEntity || !hit.isAlive() || hit.isSpectator()
                            || (hit instanceof net.minecraft.world.entity.player.Player p
                                && (p.isCreative() || com.swampwanderer.combat.CoopDownedSystem.isDowned(p.getUUID())))
                            || (dist = Math.sqrt(this.boss.distanceToSqr(hit))) > 6.0) {
                        continue;
                    }
                    float dmg = (float) Math.max(17.0, 27.0 - 10.0 * (dist / 6.0));
                    if (hit.hurt(this.boss.damageSources().mobAttack(this.boss), dmg)) {
                        hit.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1));
                        BossCombatUtils.applyClampedKnockback(hit, this.boss.getX(), this.boss.getZ(), 1.4);
                    }
                }
            }
            case PETAL_NOVA -> {
                double spawnY = target != null
                    ? Mth.clamp(target.getY() + 1.0, this.boss.getY() + 0.6, this.boss.getY() + 1.8)
                    : this.boss.getY() + 1.1;
                if (this.boss.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.boss.getX(), spawnY, this.boss.getZ(), 42, 2.0, 0.5, 2.0, 0.14);
                }
                for (int i = 0; i < 28; ++i) {
                    double angle = Math.PI * 2 * (double) i / 28.0;
                    PetalProjectileEntity petal = new PetalProjectileEntity(this.boss.level(), this.boss, 21.0f, true, 13);
                    petal.setPos(this.boss.getX(), spawnY, this.boss.getZ());
                    petal.shoot(Math.cos(angle), 0.0, Math.sin(angle), 1.625f, 0.04f);
                    this.boss.level().addFreshEntity(petal);
                }
            }
            case CLAW_SWIPE -> {
                if (target != null) {
                    float atk = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
                    this.performMeleeCleave(target, atk, 3.8, false);
                }
            }
            case ROOT_LASH -> {
                if (target == null) return;
                float rootDmg = this.boss.isPhase2() ? 20.0f : 17.0f;
                double spawnY = this.boss.getY() + 1.45;
                List<Player> players = this.boss.getValidPlayersInRange(22.0);
                players.sort(Comparator.<Player>comparingDouble(p -> this.scheduler.threatMap.getOrDefault(p.getUUID(), 0.0))
                    .reversed()
                    .thenComparingDouble(this.boss::distanceToSqr));
                int count = Math.min(3, players.size());
                if (count == 0) {
                    RootLashProjectileEntity proj = new RootLashProjectileEntity(this.boss.level(), this.boss, rootDmg);
                    proj.setPos(this.boss.getX(), spawnY, this.boss.getZ());
                    Vec3 aim = BossCombatUtils.predictTargetPos(target, proj.position(), 1.6, 0.75).subtract(proj.position()).normalize();
                    proj.shoot(aim.x, aim.y, aim.z, 1.6f, 0.15f);
                    proj.setHomingTarget(target);
                    this.boss.level().addFreshEntity(proj);
                } else {
                    for (int i = 0; i < count; ++i) {
                        Player p = players.get(i);
                        RootLashProjectileEntity proj = new RootLashProjectileEntity(this.boss.level(), this.boss, rootDmg);
                        proj.setPos(this.boss.getX(), spawnY, this.boss.getZ());
                        Vec3 aim = BossCombatUtils.predictTargetPos(p, proj.position(), 1.6, 0.75).subtract(proj.position()).normalize();
                        proj.shoot(aim.x, aim.y, aim.z, 1.6f, 0.15f);
                        proj.setHomingTarget(p);
                        this.boss.level().addFreshEntity(proj);
                    }
                }
            }
            case TOXIC_SPIT -> {
                if (target == null) return;
                double spawnY = this.boss.getY() + 1.45;
                List<Player> players = this.boss.getValidPlayersInRange(24.0);
                if (players.isEmpty()) {
                    ToxicGlobEntity glob = new ToxicGlobEntity(this.boss.level(), this.boss);
                    glob.setPos(this.boss.getX(), spawnY, this.boss.getZ());
                    Vec3 aim = BossCombatUtils.predictTargetPos(target, glob.position(), 1.5, 0.75).subtract(glob.position()).normalize();
                    glob.shoot(aim.x, aim.y, aim.z, 1.5f, 0.2f);
                    glob.setHomingTarget(target);
                    this.boss.level().addFreshEntity(glob);
                } else {
                    for (Player shotTarget : players) {
                        ToxicGlobEntity glob = new ToxicGlobEntity(this.boss.level(), this.boss);
                        glob.setPos(this.boss.getX(), spawnY, this.boss.getZ());
                        Vec3 aim = BossCombatUtils.predictTargetPos(shotTarget, glob.position(), 1.5, 0.75).subtract(glob.position()).normalize();
                        glob.shoot(aim.x, aim.y, aim.z, 1.5f, 0.2f);
                        glob.setHomingTarget(shotTarget);
                        this.boss.level().addFreshEntity(glob);
                    }
                }
                this.boss.playSound(SoundEvents.LLAMA_SPIT, 1.2f, 0.75f);
                this.scheduler.rangedPokeCooldown = Math.max(this.scheduler.rangedPokeCooldown, 40);
            }
            case SAKURA_BLOOM -> {
                if (this.boss.sakuraTicksRemaining > 0 || target == null) return;
                Player chosen = this.boss.sakuraPreviewTarget != null
                    && this.boss.sakuraPreviewTarget.isAlive()
                    && !this.boss.sakuraPreviewTarget.isCreative()
                    && !this.boss.sakuraPreviewTarget.isSpectator()
                    ? this.boss.sakuraPreviewTarget
                    : this.findValidSakuraTarget(target);
                if (chosen == null) return;
                this.boss.sakuraTarget = chosen;
                this.boss.sakuraTicksRemaining = 40;
                chosen.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
                if (this.boss.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CHERRY_LEAVES, chosen.getX(), chosen.getY() + (double) chosen.getBbHeight() + 0.2, chosen.getZ(), 18, 0.6, 0.3, 0.6, 0.05);
                }
                this.boss.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, 1.2f);
                this.boss.playSound(SoundEvents.CHERRY_LEAVES_PLACE, 1.5f, 0.8f);
            }
            default -> {
            }
        }
    }

    public void performMeleeCleave(LivingEntity target, float damage, double range, boolean phase2Dagger) {
        Vec3 forward = BossCombatUtils.getHorizontalForward(this.boss, target);
        this.boss.setDeltaMovement(forward.x * 0.42, this.boss.getDeltaMovement().y, forward.z * 0.42);
        this.boss.hurtMarked = true;
        if (this.boss.level() instanceof ServerLevel sl) {
            Vec3 p = this.boss.position().add(forward.scale(1.8));
            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, this.boss.getY() + 1.3, p.z, 2, 0.4, 0.2, 0.4, 0.0);
            if (phase2Dagger) {
                sl.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, this.boss.getY() + 1.3, p.z, 12, 0.7, 0.4, 0.7, 0.08);
            }
        }
        this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, phase2Dagger ? 1.15f : 0.85f);
        AABB box = this.boss.getBoundingBox().inflate(range, 1.2, range);
        for (LivingEntity hit : this.boss.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this.boss || hit instanceof ForgottenSwampWandererEntity) continue;
            Vec3 toTarget = new Vec3(hit.getX() - this.boss.getX(), 0.0, hit.getZ() - this.boss.getZ());
            double dist = toTarget.length();
            if (dist > range || (dist >= 0.5 && forward.dot(toTarget.scale(1.0 / dist)) < 0.5)) continue;
            if (phase2Dagger) {
                float dmg = this.comboHandler.applyPhase2DaggerHit(hit, damage);
                hit.hurt(this.boss.damageSources().mobAttack(this.boss), dmg);
            } else {
                hit.hurt(this.boss.damageSources().mobAttack(this.boss), damage);
                BossCombatUtils.applyClampedKnockback(hit, this.boss.getX(), this.boss.getZ(), 0.85);
            }
        }
    }

    public void fireRangedPoke(LivingEntity target) {
        double spawnY = this.boss.getY() + 1.45;
        Vec3 origin = new Vec3(this.boss.getX(), spawnY, this.boss.getZ());
        if (!this.boss.isPhase2()) {
            ToxicGlobEntity glob = new ToxicGlobEntity(this.boss.level(), this.boss);
            glob.setPokeStats(12.0f, 40, 0);
            glob.setPos(origin.x, origin.y, origin.z);
            Vec3 aim = BossCombatUtils.predictTargetPos(target, origin, 1.75, 0.75).subtract(origin).normalize();
            glob.shoot(aim.x, aim.y, aim.z, 1.75f, 0.25f);
            glob.setHomingTarget(target);
            this.boss.level().addFreshEntity(glob);
            this.boss.playSound(SoundEvents.LLAMA_SPIT, 1.1f, 0.8f);
        } else {
            Vec3 aim = BossCombatUtils.predictTargetPos(target, origin, 1.65, 0.75).subtract(origin).normalize();
            for (int i = -1; i <= 1; ++i) {
                PetalProjectileEntity petal = new PetalProjectileEntity(this.boss.level(), this.boss, 12.0f, false, 16);
                petal.setPoisonOverride(40, 0);
                petal.setPos(origin.x, origin.y, origin.z);
                Vec3 spread = aim.yRot((float) i * 0.16f);
                petal.shoot(spread.x, spread.y, spread.z, 1.65f, 0.06f);
                this.boss.level().addFreshEntity(petal);
            }
            this.boss.playSound(SoundEvents.CHERRY_LEAVES_BREAK, 1.1f, 1.3f);
        }
    }

    public Player findRangedPunishTarget() {
        for (Player player : this.boss.getValidPlayersInRange(28.0)) {
            if (this.boss.distanceToSqr(player) > 64.0 && player.isUsingItem()) {
                UseAnim anim = player.getUseItem().getUseAnimation();
                if (anim == UseAnim.EAT || anim == UseAnim.DRINK || anim == UseAnim.BOW || anim == UseAnim.CROSSBOW) {
                    return player;
                }
            }
        }
        return null;
    }

    public void triggerRangedPunish(Player player) {
        if (this.scheduler.animationLockTicks > 0 || this.scheduler.skillCooldownTicks > 0) return;
        double distSqr = this.boss.distanceToSqr(player);
        if (!this.boss.isPhase2()) {
            BossSkill skill = null;
            if (this.scheduler.isReady(BossSkill.ROOT_LASH) && this.scheduler.lastUsedSkill != BossSkill.ROOT_LASH) {
                skill = BossSkill.ROOT_LASH;
            } else if (this.scheduler.isReady(BossSkill.TOXIC_SPIT) && this.scheduler.lastUsedSkill != BossSkill.TOXIC_SPIT) {
                skill = BossSkill.TOXIC_SPIT;
            } else if (this.scheduler.isReady(BossSkill.ROOT_LASH)) {
                skill = BossSkill.ROOT_LASH;
            } else if (this.scheduler.isReady(BossSkill.TOXIC_SPIT)) {
                skill = BossSkill.TOXIC_SPIT;
            }
            if (skill != null) {
                this.scheduler.rangedPunishIcd = 100;
                this.boss.startSkill(skill);
                this.boss.abilityTargetOverride = player;
            }
        } else if (distSqr > 25.0 && distSqr <= 196.0 && this.scheduler.isReady(BossSkill.IMPALE_RAM) && this.scheduler.lastUsedSkill != BossSkill.IMPALE_RAM && this.boss.getRandom().nextFloat() < 0.45f) {
            this.scheduler.rangedPunishIcd = 100;
            this.boss.startSkill(BossSkill.IMPALE_RAM);
            this.boss.abilityTargetOverride = player;
        } else if (this.boss.sakuraTicksRemaining <= 0 && this.scheduler.isReady(BossSkill.SAKURA_BLOOM) && this.scheduler.lastUsedSkill != BossSkill.SAKURA_BLOOM && distSqr <= 256.0) {
            this.scheduler.rangedPunishIcd = 100;
            this.boss.startSkill(BossSkill.SAKURA_BLOOM);
            this.boss.abilityTargetOverride = player;
            this.boss.sakuraPreviewTarget = player;
        } else if (this.scheduler.isReady(BossSkill.ROOT_LASH)) {
            this.scheduler.rangedPunishIcd = 100;
            this.boss.startSkill(BossSkill.ROOT_LASH);
            this.boss.abilityTargetOverride = player;
        }
    }

    public Player findValidSakuraTarget(LivingEntity target) {
        List<Player> players = this.boss.getValidPlayersInRange(24.0);
        if (players.isEmpty()) return null;
        if (target instanceof Player p && players.contains(p)) {
            return this.scheduler.pickOffTargetPlayer(players, p);
        }
        return players.get(this.boss.getRandom().nextInt(players.size()));
    }

    public void triggerSporeOverloadCounterPulse() {
        this.boss.playSound(SoundEvents.PUFFER_FISH_BLOW_OUT, 1.4f, 0.85f);
        this.boss.playSound(SoundEvents.SLIME_SQUISH, 1.4f, 0.85f);
        if (this.boss.level() instanceof ServerLevel sl) {
            double py = this.boss.getY() + 1.35;
            for (int i = 0; i < 28; ++i) {
                double angle = Math.PI * 2 * (double) i / 28.0;
                double px = this.boss.getX() + Math.cos(angle) * 2.2;
                double pz = this.boss.getZ() + Math.sin(angle) * 2.2;
                sl.sendParticles(ForgottenSwampWandererEntity.BOG_SPORE, px, py, pz, 2, Math.cos(angle) * 0.35, 0.1, Math.sin(angle) * 0.35, 0.08);
                sl.sendParticles(i % 2 == 0 ? ForgottenSwampWandererEntity.SAKURA_PETAL : ParticleTypes.CHERRY_LEAVES, px, py, pz, 2, Math.cos(angle) * 0.3, 0.12, Math.sin(angle) * 0.3, 0.08);
            }
        }
        for (Player player : this.boss.getValidPlayersInRange(3.5)) {
            player.hurt(this.boss.damageSources().magic(), 12.0f);
            player.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
            double dx = this.boss.getX() - player.getX();
            double dz = this.boss.getZ() - player.getZ();
            if (dx * dx + dz * dz < 1.0E-4) {
                dx = 1.0;
                dz = 0.0;
            }
            player.knockback(0.75, dx, dz);
            Vec3 vel = player.getDeltaMovement();
            player.setDeltaMovement(vel.x, Math.min(vel.y, 0.45), vel.z);
            player.hurtMarked = true;
        }
    }

    public void triggerComboBreaker(Player player) {
        if (this.scheduler.animationLockTicks > 0) return;
        this.boss.rollingDamageTaken = 0.0;
        this.boss.rollingDamageTimer = 0;
        this.scheduler.recoveryTicks = 0;
        if (this.scheduler.skillCooldownTicks > 0) {
            if (!this.boss.isPhase2() && this.scheduler.clawSwipeCd <= 0) {
                this.boss.startSkill(BossSkill.CLAW_SWIPE);
                this.scheduler.clawSwipeCd = 36;
            } else if (this.boss.isPhase2() && this.scheduler.dualSlashCd <= 0) {
                this.boss.startSkill(BossSkill.TWIN_COMBO_1);
            }
            return;
        }
        double distSqr = this.boss.distanceToSqr(player);
        if (!this.boss.isPhase2()) {
            if (this.scheduler.isReady(BossSkill.AOE_SWEEP) && distSqr <= 36.0) {
                this.boss.startSkill(BossSkill.AOE_SWEEP);
            } else if (this.scheduler.clawSwipeCd <= 0) {
                this.boss.startSkill(BossSkill.CLAW_SWIPE);
                this.scheduler.clawSwipeCd = 36;
            }
        } else {
            if (this.scheduler.isReady(BossSkill.AOE_SWEEP) && distSqr <= 36.0 && this.boss.getRandom().nextInt(3) == 0) {
                this.boss.startSkill(BossSkill.AOE_SWEEP);
            } else if (this.scheduler.isReady(BossSkill.PETAL_NOVA) && this.boss.getRandom().nextBoolean()) {
                this.boss.startSkill(BossSkill.PETAL_NOVA);
            } else if (this.scheduler.isReady(BossSkill.IMPALE_RAM) && distSqr > 25.0) {
                this.boss.startSkill(BossSkill.IMPALE_RAM);
                this.boss.defensiveDash = true;
                Vec3 delta = this.boss.position().subtract(player.position());
                Vec3 flat = new Vec3(delta.x, 0.0, delta.z);
                Vec3 dir = flat.lengthSqr() > 0.001 ? flat.normalize() : this.boss.getLookAngle().scale(-1.0);
                float yaw = (this.boss.getRandom().nextBoolean() ? 1.0f : -1.0f) * 0.6f;
                this.boss.ramDir = dir.yRot(yaw).normalize();
            } else if (this.scheduler.dualSlashCd <= 0) {
                this.boss.startSkill(BossSkill.TWIN_COMBO_1);
            }
        }
    }
}
