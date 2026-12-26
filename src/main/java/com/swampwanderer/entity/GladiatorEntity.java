package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
 * Gladiator mid-game Berserker humanoid miniboss wearing Gladiator Tier I armor
 * and dual Gladiator Twin Hatchets. Combat/hitboxes run through Epic Fight's
 * HumanoidMobPatch + HUMANOID_DUAL_SWORD + GLADIATOR_HATCHETS_COLLIDER.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class GladiatorEntity extends Monster {
    private static final EntityDataAccessor<Boolean> DATA_FURY =
        SynchedEntityData.defineId(GladiatorEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossEvent = new ServerBossEvent(
        this.getDisplayName(),
        BossEvent.BossBarColor.RED,
        BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int furyCd = 80;
    private int furyTicks = 0;

    private int chargeCd = 70;
    private int chargeTelegraphTicks = 0;

    public GladiatorEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 50;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FURY, false);
    }

    public boolean isFuryActive() {
        return this.entityData.get(DATA_FURY);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 240.0)
            .add(Attributes.MOVEMENT_SPEED, 0.31)
            .add(Attributes.ATTACK_DAMAGE, 10.5)
            .add(Attributes.FOLLOW_RANGE, 32.0)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.50);
    }

    private static boolean isEpicFightLoaded() {
        return ModList.get().isLoaded("epicfight");
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.12, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private void playEfAnim(int kind) {
        if (isEpicFightLoaded()) {
            com.swampwanderer.compat.EpicFightCompat.playGladiatorAnim(this, kind);
        }
    }

    private static ItemStack modItem(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, path)));
    }

    public void ensureGladiatorGearEquipped() {
        if (this.getMainHandItem().isEmpty()) {
            this.equipGladiatorGear();
        }
    }

    private void equipGladiatorGear() {
        this.setItemSlot(EquipmentSlot.HEAD, modItem("gladiator_t1_helmet"));
        this.setItemSlot(EquipmentSlot.CHEST, modItem("gladiator_t1_chestplate"));
        this.setItemSlot(EquipmentSlot.LEGS, modItem("gladiator_t1_leggings"));
        this.setItemSlot(EquipmentSlot.FEET, modItem("gladiator_t1_boots"));
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(SwampWandererMod.GLADIATOR_HATCHETS.get()));
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(SwampWandererMod.GLADIATOR_HATCHETS.get()));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0f);
        }
    }

    @SubscribeEvent
    public static void onFuryDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getSource().getEntity() instanceof GladiatorEntity atk && atk.furyTicks > 0) {
            event.setNewDamage(event.getNewDamage() * 1.15f);
        }
        if (event.getEntity() instanceof GladiatorEntity vic && vic.furyTicks > 0) {
            event.setNewDamage(event.getNewDamage() * 1.10f);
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
        this.equipGladiatorGear();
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
        if (this.level().isClientSide && this.isAlive() && this.isFuryActive()) {
            if (this.random.nextInt(2) == 0) {
                this.level().addParticle(ParticleTypes.FLAME,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.7,
                    this.getY() + 0.3 + this.random.nextDouble() * 1.4,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.7,
                    0.0, 0.03, 0.0);
            }
            if (this.random.nextInt(5) == 0) {
                this.level().addParticle(ParticleTypes.CRIT,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.6,
                    this.getY() + 0.6 + this.random.nextDouble() * 1.0,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.6,
                    0.0, 0.05, 0.0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.bossEvent.setProgress(this.getHealth() / Math.max(1.0f, this.getMaxHealth()));
        this.ensureGladiatorGearEquipped();
        if (this.furyCd > 0) this.furyCd--;
        if (this.chargeCd > 0) this.chargeCd--;

        if (this.furyTicks > 0) {
            this.furyTicks--;
            if (this.furyTicks == 0) {
                this.entityData.set(DATA_FURY, false);
            }
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || !(this.level() instanceof ServerLevel sl)) {
            this.chargeTelegraphTicks = 0;
            return;
        }

        double dist = this.distanceTo(target);
        boolean efLoaded = isEpicFightLoaded();

        // Active Arena Charge telegraph -> lunge + SWORD_DUAL_DASH
        if (this.chargeTelegraphTicks > 0) {
            this.chargeTelegraphTicks--;
            this.getLookControl().setLookAt(target, 30.0f, 30.0f);
            sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.6, this.getZ(), 5, 0.4, 0.4, 0.4, 0.04);
            sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.4, this.getZ(), 4, 0.35, 0.2, 0.35, 0.02);
            if (this.chargeTelegraphTicks == 0) {
                executeArenaCharge(sl, target, efLoaded);
            }
            return;
        }

        // Move 1: Fury Flurry («Шквал Люті») — +15% outgoing dmg, +10% incoming dmg, Speed I for 5s
        if (this.furyCd <= 0 && this.furyTicks <= 0 && dist <= 14.0) {
            this.furyCd = 240;
            this.furyTicks = 100;
            this.entityData.set(DATA_FURY, true);
            this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0, false, false, false));
            sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.65, 0.65, 0.65, 0.06);
            sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.0, this.getZ(), 16, 0.55, 0.55, 0.55, 0.12);
            sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.9, this.getZ(), 6, 0.4, 0.4, 0.4, 0.04);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.85f, 1.15f);
            return;
        }

        // Move 2: Arena Charge («Ривок Арени»)
        if (this.chargeCd <= 0 && dist >= 4.5 && dist <= 15.0) {
            this.chargeCd = 150;
            this.chargeTelegraphTicks = 12;
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 0.9f, 0.75f);
        }
    }

    private void executeArenaCharge(ServerLevel sl, LivingEntity target, boolean efLoaded) {
        Vec3 diff = target.position().subtract(this.position());
        Vec3 flat = new Vec3(diff.x, 0.0, diff.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(1.0, 0.0, 0.0);
        } else {
            flat = flat.normalize();
        }
        this.setYRot((float) (Math.atan2(flat.z, flat.x) * (180.0 / Math.PI)) - 90.0f);
        this.yHeadRot = this.getYRot();
        this.setDeltaMovement(flat.scale(1.15).add(0.0, 0.22, 0.0));
        this.hurtMarked = true;
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.3, this.getZ(), 10, 0.4, 0.2, 0.4, 0.03);
        sl.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.95f, 0.85f);
        if (efLoaded) {
            this.playEfAnim(0);
        } else {
            this.swing(InteractionHand.MAIN_HAND, true);
            if (this.distanceTo(target) <= 2.8) {
                float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
                target.hurt(this.damageSources().mobAttack(this), baseDmg * 1.15f);
            }
        }
    }
}
