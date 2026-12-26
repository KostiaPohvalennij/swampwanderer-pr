package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * Shadow Assassin mid-game humanoid miniboss wearing Shadow Assassin Tier I armor
 * and dual Shadow Twin Tanto blades. Combat/hitboxes run through Epic Fight's
 * HumanoidMobPatch + SHADOW_TANTO_COLLIDER when Epic Fight is loaded (vanilla fallback otherwise).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class ShadowAssassinEntity extends Monster {
    private final ServerBossEvent bossEvent = new ServerBossEvent(
        this.getDisplayName(),
        BossEvent.BossBarColor.PURPLE,
        BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int blindSpotCd = 80;
    private int smokeTicks = 0;
    private boolean ambushReady = false;

    private int shadowStepCd = 60;
    private int stepTelegraphTicks = 0;

    // Vanilla fallback flurry state (unused when Epic Fight handles combat)
    private int flurryCd = 45;
    private int flurryHitsLeft = 0;
    private int flurryTickDelay = 0;

    public ShadowAssassinEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 45;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 200.0)
            .add(Attributes.MOVEMENT_SPEED, 0.34)
            .add(Attributes.ATTACK_DAMAGE, 9.0)
            .add(Attributes.FOLLOW_RANGE, 32.0)
            .add(Attributes.ARMOR, 6.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.35);
    }

    private static boolean isEpicFightLoaded() {
        return ModList.get().isLoaded("epicfight");
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private void playEfAnim(int kind) {
        if (isEpicFightLoaded()) {
            com.swampwanderer.compat.EpicFightCompat.playShadowAssassinAnim(this, kind);
        }
    }

    public void ensureShadowGearEquipped() {
        if (this.getMainHandItem().isEmpty()) {
            this.equipShadowGear();
        }
    }

    private void equipShadowGear() {
        this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SwampWandererMod.SHADOW_ASSASSIN_T1_HELMET.get()));
        this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SwampWandererMod.SHADOW_ASSASSIN_T1_CHESTPLATE.get()));
        this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SwampWandererMod.SHADOW_ASSASSIN_T1_LEGGINGS.get()));
        this.setItemSlot(EquipmentSlot.FEET, new ItemStack(SwampWandererMod.SHADOW_ASSASSIN_T1_BOOTS.get()));
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(SwampWandererMod.SHADOW_TANTO.get()));
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(SwampWandererMod.SHADOW_TANTO.get()));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0f);
        }
    }

    /**
     * Consumes the active Blind Spot ambush buff once, playing smoke/crit VFX & SFX.
     * Used by LivingDamageEvent.Pre so both Epic Fight collider hits and vanilla hits get +25%.
     */
    public boolean consumeAmbushBonus(LivingEntity target) {
        if (!this.ambushReady) {
            return false;
        }
        this.ambushReady = false;
        this.smokeTicks = 0;
        this.removeEffect(MobEffects.INVISIBILITY);
        if (this.level() instanceof ServerLevel sl && target != null) {
            sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 16, 0.4, 0.4, 0.4, 0.12);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.9, this.getZ(), 12, 0.5, 0.5, 0.5, 0.03);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.0f, 1.2f);
        }
        return true;
    }

    @SubscribeEvent
    public static void onAmbushDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getSource().getEntity() instanceof ShadowAssassinEntity sa && sa.consumeAmbushBonus(event.getEntity())) {
            event.setNewDamage(event.getNewDamage() * 1.25f);
        }
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(
        ServerLevelAccessor level,
        DifficultyInstance difficulty,
        MobSpawnType spawnType,
        @Nullable SpawnGroupData spawnGroupData
    ) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.equipShadowGear();
        return data;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (this.hasCustomName()) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide && this.isAlive()) {
            if (this.isInvisible()) {
                this.level().addParticle(ParticleTypes.SMOKE,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.6,
                    this.getY() + 0.3 + this.random.nextDouble() * 1.2,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.6,
                    0.0, 0.02, 0.0);
            } else if (this.random.nextInt(4) == 0) {
                this.level().addParticle(ParticleTypes.PORTAL,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.5,
                    this.getY() + 0.2 + this.random.nextDouble() * 1.4,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.5,
                    0.0, 0.0, 0.0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / Math.max(1.0f, this.getMaxHealth()));
        this.ensureShadowGearEquipped();
        if (this.blindSpotCd > 0) this.blindSpotCd--;
        if (this.shadowStepCd > 0) this.shadowStepCd--;
        if (this.flurryCd > 0) this.flurryCd--;

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || !(this.level() instanceof ServerLevel sl)) {
            this.stepTelegraphTicks = 0;
            this.flurryHitsLeft = 0;
            return;
        }

        double dist = this.distanceTo(target);
        boolean efLoaded = isEpicFightLoaded();

        // 1) Active Blind Spot smoke window
        if (this.smokeTicks > 0) {
            this.smokeTicks--;
            if (this.smokeTicks == 0) {
                this.removeEffect(MobEffects.INVISIBILITY);
                if (this.ambushReady && dist <= 2.6) {
                    if (efLoaded) {
                        this.playEfAnim(0);
                    } else {
                        performVanillaAmbushStrike(sl, target);
                    }
                } else {
                    this.ambushReady = false;
                }
            }
        }

        // 2) Active Shadow Step telegraph -> teleport behind target
        if (this.stepTelegraphTicks > 0) {
            this.stepTelegraphTicks--;
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 6, 0.4, 0.6, 0.4, 0.3);
            sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0, this.getZ(), 2, 0.3, 0.4, 0.3, 0.05);
            if (this.stepTelegraphTicks == 0) {
                executeShadowStep(sl, target, efLoaded);
            }
            return;
        }

        // 3) Vanilla fallback flurry (Epic Fight uses HUMANOID_TWOHAND_DAGGER combo AI directly)
        if (!efLoaded && this.flurryHitsLeft > 0) {
            if (this.flurryTickDelay > 0) {
                this.flurryTickDelay--;
            } else {
                this.flurryTickDelay = 5;
                InteractionHand hand = (this.flurryHitsLeft % 2 == 1) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                this.swing(hand, true);
                if (dist <= 2.6) {
                    this.getLookControl().setLookAt(target, 30.0f, 30.0f);
                    float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
                    target.invulnerableTime = 0;
                    target.hurt(this.damageSources().mobAttack(this), baseDmg * 0.65f);
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                    sl.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 5, 0.25, 0.25, 0.25, 0.03);
                }
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.85f, 1.35f);
                this.flurryHitsLeft--;
            }
            return;
        }

        // Trigger move 1: Blind Spot («Сліпа зона»)
        if (this.blindSpotCd <= 0 && this.smokeTicks <= 0 && dist <= 16.0) {
            this.blindSpotCd = 200;
            this.smokeTicks = 50;
            this.ambushReady = true;
            this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 50, 0, false, false, false));
            this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false, false));
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.9, this.getZ(), 24, 0.7, 0.6, 0.7, 0.03);
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.8, this.getZ(), 10, 0.5, 0.5, 0.5, 0.02);
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 16, 0.6, 0.6, 0.6, 0.4);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.8f, 0.65f);
            return;
        }

        // Trigger move 2: Shadow Step (behind target)
        if (this.shadowStepCd <= 0 && this.smokeTicks <= 0 && dist >= 5.0 && dist <= 18.0) {
            this.shadowStepCd = 130;
            this.stepTelegraphTicks = 12;
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.55f, 0.75f);
            return;
        }

        // Trigger move 3: Vanilla fallback flurry
        if (!efLoaded && this.flurryCd <= 0 && this.smokeTicks <= 0 && dist <= 2.3) {
            this.flurryCd = 90;
            this.flurryHitsLeft = 3;
            this.flurryTickDelay = 0;
        }
    }

    private void executeShadowStep(ServerLevel sl, LivingEntity target, boolean efLoaded) {
        Vec3 look = target.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(1.0, 0.0, 0.0);
        } else {
            flat = flat.normalize();
        }
        Vec3 destBase = target.position().subtract(flat.scale(1.4));
        Vec3 oldPos = this.position();
        for (int dy = -1; dy <= 2; dy++) {
            double cx = destBase.x;
            double cy = destBase.y + dy;
            double cz = destBase.z;
            if (sl.noCollision(this, this.getBoundingBox().move(cx - oldPos.x, cy - oldPos.y, cz - oldPos.z))) {
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, oldPos.x, oldPos.y + 0.9, oldPos.z, 12, 0.4, 0.5, 0.4, 0.02);
                this.teleportTo(cx, cy, cz);
                this.getLookControl().setLookAt(target, 180.0f, 30.0f);
                this.setYRot((float) (Math.atan2(target.getZ() - cz, target.getX() - cx) * (180.0 / Math.PI)) - 90.0f);
                this.yHeadRot = this.getYRot();
                sl.sendParticles(ParticleTypes.PORTAL, cx, cy + 1.0, cz, 20, 0.5, 0.6, 0.5, 0.4);
                sl.playSound(null, cx, cy, cz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.85f, 1.15f);
                if (efLoaded) {
                    this.playEfAnim(0);
                } else {
                    this.swing(InteractionHand.MAIN_HAND, true);
                    if (this.distanceTo(target) <= 2.3) {
                        float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
                        target.hurt(this.damageSources().mobAttack(this), baseDmg * 1.1f);
                        sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
                    }
                }
                return;
            }
        }
    }

    private void performVanillaAmbushStrike(ServerLevel sl, LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND, true);
        float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        // LivingDamageEvent.Pre applies the 1.25x ambush bonus and VFX/SFX
        target.hurt(this.damageSources().mobAttack(this), baseDmg);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        // LivingDamageEvent.Pre automatically consumes ambushReady for +25% damage
        return super.doHurtTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && this.ambushReady && this.smokeTicks > 0 && this.random.nextFloat() < 0.35f) {
            this.removeEffect(MobEffects.INVISIBILITY);
            this.smokeTicks = 0;
            this.ambushReady = false;
        }
        return hurt;
    }
}
