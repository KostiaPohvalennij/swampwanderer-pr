package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Stationary high-HP target dummy for testing damage, crits, and combos.
 * Uses a virtual HP pool because vanilla Attributes.MAX_HEALTH is capped at 1024.
 */
public class TestDummyEntity extends PathfinderMob {
    private static final String TAG_VIRTUAL_HP = "VirtualHp";
    private float virtualHp = -1.0f;

    public TestDummyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes(double maxHp) {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, Math.min(1000.0, maxHp))
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.ARMOR, 0.0);
    }

    public float getTargetMaxHp() {
        EntityType<?> type = this.getType();
        if (type == SwampWandererMod.TEST_DUMMY_3000.get()) {
            return 3000.0f;
        }
        if (type == SwampWandererMod.TEST_DUMMY_2000.get()) {
            return 2000.0f;
        }
        return 1000.0f;
    }

    private void ensureInitialized() {
        if (this.virtualHp < 0.0f) {
            this.virtualHp = this.getTargetMaxHp();
        }
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!this.level().isClientSide) {
            ensureInitialized();
            syncRealHealthToVirtual();
            updateHpLabel();
        }
    }

    @Override
    protected void actuallyHurt(DamageSource source, float damageAmount) {
        if (this.isInvulnerableTo(source)) {
            return;
        }
        ensureInitialized();
        float realMax = this.getMaxHealth();
        float actualTaken;
        if (damageAmount < realMax - 1.0f) {
            this.setHealth(realMax);
            super.actuallyHurt(source, damageAmount);
            actualTaken = Math.max(0.0f, realMax - this.getHealth());
        } else {
            // Single hit >= 1000: let NeoForge damage hooks run with a safe cap, then apply full damage to virtualHp.
            this.setHealth(realMax);
            super.actuallyHurt(source, 0.0f);
            actualTaken = Math.max(0.0f, damageAmount);
        }
        this.virtualHp = Math.max(0.0f, this.virtualHp - actualTaken);
        if (this.virtualHp <= 0.0f) {
            this.setHealth(0.0f);
        } else {
            syncRealHealthToVirtual();
        }
        updateHpLabel();
        if (!this.level().isClientSide && actualTaken > 0.0f) {
            com.swampwanderer.combat.DummyDamageMeter.recordHit(this, source, actualTaken);
        }
    }

    @Override
    public void heal(float healAmount) {
        if (healAmount <= 0.0f || this.level().isClientSide) {
            return;
        }
        ensureInitialized();
        float targetMax = this.getTargetMaxHp();
        this.virtualHp = Math.min(targetMax, this.virtualHp + healAmount);
        syncRealHealthToVirtual();
        updateHpLabel();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return super.mobInteract(player, hand);
        }
        if (!this.level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (player.isShiftKeyDown()) {
                this.virtualHp = this.getTargetMaxHp();
                this.setHealth(this.getMaxHealth());
                updateHpLabel();
                com.swampwanderer.combat.DummyDamageMeter.resetForPlayer(sp, this, true);
                return InteractionResult.SUCCESS;
            }
            com.swampwanderer.combat.DummyDamageMeter.resetForPlayer(sp, this, false);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide) {
            com.swampwanderer.combat.DummyDamageMeter.onDummyRemoved(this);
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ensureInitialized();
        tag.putFloat(TAG_VIRTUAL_HP, this.virtualHp);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_VIRTUAL_HP)) {
            this.virtualHp = Math.max(0.0f, Math.min(this.getTargetMaxHp(), tag.getFloat(TAG_VIRTUAL_HP)));
        } else {
            this.virtualHp = this.getTargetMaxHp();
        }
        if (!this.level().isClientSide) {
            syncRealHealthToVirtual();
            updateHpLabel();
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    private void syncRealHealthToVirtual() {
        float targetMax = this.getTargetMaxHp();
        float ratio = Math.max(0.0f, Math.min(1.0f, this.virtualHp / targetMax));
        if (this.virtualHp > 0.0f) {
            this.setHealth(Math.max(1.0f, ratio * this.getMaxHealth()));
        }
    }

    private void updateHpLabel() {
        ensureInitialized();
        int cur = Math.max(0, Math.round(this.virtualHp));
        int max = Math.round(this.getTargetMaxHp());
        this.setCustomName(Component.literal("Болванка: " + cur + "/" + max + " HP"));
    }
}
